package com.example.sensors

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Build
import android.os.SystemClock
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.utils.AppErrorReporter
import com.example.utils.MagneticSample
import com.example.utils.PermissionManager
import com.example.utils.PermissionState
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlin.math.sqrt

/**
 * Raw magnetometer stream status for the Metal / EMF Detector screen.
 * Emits only while the screen is visible (lifecycle STARTED or RESUMED).
 */
sealed interface MetalSensorStatus {
    data object WaitingForSensor : MetalSensorStatus
    data object NoMagnetometer : MetalSensorStatus
    data class Active(
        val sample: MagneticSample,
        val accuracy: SensorAccuracy,
    ) : MetalSensorStatus
}

/**
 * Lifecycle-aware magnetometer monitor preferring [Sensor.TYPE_MAGNETIC_FIELD_UNCALIBRATED]
 * with fallback to [Sensor.TYPE_MAGNETIC_FIELD], plus optional [Sensor.TYPE_GYROSCOPE]
 * for tilt/rotation detection.
 */
class MetalDetectorSensorMonitor(context: Context) {
    private val appContext = context.applicationContext
    private val sensorManager = runCatching {
        appContext.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
    }.getOrNull()

    fun observeMagnetometer(): Flow<MetalSensorStatus> = callbackFlow {
        if (PermissionManager.getSensorPermissionState(appContext) != PermissionState.Granted) {
            trySend(MetalSensorStatus.NoMagnetometer)
            close()
            return@callbackFlow
        }

        val manager = sensorManager
        val uncalibratedMag = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            runCatching { manager?.getDefaultSensor(Sensor.TYPE_MAGNETIC_FIELD_UNCALIBRATED) }.getOrNull()
        } else {
            null
        }
        val calibratedMag = runCatching { manager?.getDefaultSensor(Sensor.TYPE_MAGNETIC_FIELD) }.getOrNull()
        val magnetometer = uncalibratedMag ?: calibratedMag

        if (manager == null || magnetometer == null) {
            trySend(MetalSensorStatus.NoMagnetometer)
            close()
            return@callbackFlow
        }

        val gyroscope = runCatching { manager.getDefaultSensor(Sensor.TYPE_GYROSCOPE) }.getOrNull()

        trySend(MetalSensorStatus.WaitingForSensor)

        var currentAccuracy = SensorAccuracy.MEDIUM
        var lastTimestampMs = 0L
        var latestAngularSpeed = 0f

        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                try {
                    val values = event.values ?: return
                    if (values.size < 3) return

                    when (event.sensor.type) {
                        Sensor.TYPE_GYROSCOPE -> {
                            val gx = values[0]
                            val gy = values[1]
                            val gz = values[2]
                            if (gx.isFinite() && gy.isFinite() && gz.isFinite()) {
                                latestAngularSpeed = sqrt(gx * gx + gy * gy + gz * gz)
                            }
                        }

                        Sensor.TYPE_MAGNETIC_FIELD_UNCALIBRATED,
                        Sensor.TYPE_MAGNETIC_FIELD -> {
                            val x = values[0]
                            val y = values[1]
                            val z = values[2]
                            if (!x.isFinite() || !y.isFinite() || !z.isFinite()) return

                            val rawTsMs = if (event.timestamp > 0L) {
                                event.timestamp / 1_000_000L
                            } else {
                                SystemClock.elapsedRealtime()
                            }
                            val monotonicMs = if (rawTsMs > lastTimestampMs) rawTsMs else lastTimestampMs + 1L
                            lastTimestampMs = monotonicMs

                            val mappedAccuracy = mapSensorAccuracy(event.accuracy)
                            currentAccuracy = mappedAccuracy

                            trySend(
                                MetalSensorStatus.Active(
                                    sample = MagneticSample(
                                        xUt = x,
                                        yUt = y,
                                        zUt = z,
                                        timestampMillis = monotonicMs,
                                        angularSpeedRadPerSec = latestAngularSpeed,
                                    ),
                                    accuracy = currentAccuracy,
                                ),
                            )
                        }
                    }
                } catch (err: Throwable) {
                    AppErrorReporter.recordError("MetalSensor", err)
                }
            }

            override fun onAccuracyChanged(sensor: Sensor, accuracy: Int) {
                try {
                    if (
                        sensor.type == Sensor.TYPE_MAGNETIC_FIELD ||
                        sensor.type == Sensor.TYPE_MAGNETIC_FIELD_UNCALIBRATED
                    ) {
                        currentAccuracy = mapSensorAccuracy(accuracy)
                    }
                } catch (err: Throwable) {
                    AppErrorReporter.recordError("MetalAccuracy", err)
                }
            }
        }

        val registered = registerWithFallbackRate(manager, listener, magnetometer)
        if (!registered) {
            runCatching { manager.unregisterListener(listener) }
            trySend(MetalSensorStatus.NoMagnetometer)
            close()
            return@callbackFlow
        }

        if (gyroscope != null) {
            runCatching {
                manager.registerListener(listener, gyroscope, SensorManager.SENSOR_DELAY_GAME)
            }
        }

        awaitClose {
            runCatching { manager.unregisterListener(listener) }
        }
    }

    private fun registerWithFallbackRate(
        manager: SensorManager,
        listener: SensorEventListener,
        sensor: Sensor,
    ): Boolean {
        val rates = listOf(
            SensorManager.SENSOR_DELAY_FASTEST,
            SensorManager.SENSOR_DELAY_GAME,
            SensorManager.SENSOR_DELAY_UI,
        )
        for (rate in rates) {
            val ok = try {
                manager.registerListener(listener, sensor, rate)
            } catch (err: Throwable) {
                AppErrorReporter.recordError("MetalSensorReg", err)
                false
            }
            if (ok) return true
        }
        return false
    }

    private fun mapSensorAccuracy(accuracy: Int): SensorAccuracy = when (accuracy) {
        SensorManager.SENSOR_STATUS_ACCURACY_HIGH -> SensorAccuracy.HIGH
        SensorManager.SENSOR_STATUS_ACCURACY_MEDIUM -> SensorAccuracy.MEDIUM
        SensorManager.SENSOR_STATUS_ACCURACY_LOW -> SensorAccuracy.LOW
        else -> SensorAccuracy.UNRELIABLE
    }
}

/**
 * Compose hook that collects magnetometer + gyroscope state strictly while the host
 * lifecycle is at least [Lifecycle.State.STARTED].
 */
@Composable
fun rememberMetalDetectorSensorState(): State<MetalSensorStatus> {
    val appContext = LocalContext.current.applicationContext
    val flow = remember(appContext) { MetalDetectorSensorMonitor(appContext).observeMagnetometer() }
    return flow.collectAsStateWithLifecycle(
        initialValue = MetalSensorStatus.WaitingForSensor,
        minActiveState = Lifecycle.State.STARTED,
    )
}
