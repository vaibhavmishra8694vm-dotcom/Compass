package com.example.sensors

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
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
 * Lifecycle-aware magnetometer monitor using [Sensor.TYPE_MAGNETIC_FIELD] at
 * [SensorManager.SENSOR_DELAY_GAME]. Never logs sensor data and handles missing hardware safely.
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
        val magnetometer = runCatching {
            manager?.getDefaultSensor(Sensor.TYPE_MAGNETIC_FIELD)
        }.getOrNull()

        if (manager == null || magnetometer == null) {
            trySend(MetalSensorStatus.NoMagnetometer)
            close()
            return@callbackFlow
        }

        trySend(MetalSensorStatus.WaitingForSensor)
        var currentAccuracy = SensorAccuracy.MEDIUM
        var lastTimestampMs = 0L

        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                try {
                    val values = event.values
                    if (values == null || values.size < 3) return
                    val x = values[0]
                    val y = values[1]
                    val z = values[2]
                    if (!x.isFinite() || !y.isFinite() || !z.isFinite()) return

                    // Use monotonic millisecond timestamp derived from sensor event time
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
                            ),
                            accuracy = currentAccuracy,
                        ),
                    )
                } catch (err: Throwable) {
                    AppErrorReporter.recordError("MetalSensor", err)
                }
            }

            override fun onAccuracyChanged(sensor: Sensor, accuracy: Int) {
                try {
                    if (sensor.type == Sensor.TYPE_MAGNETIC_FIELD) {
                        currentAccuracy = mapSensorAccuracy(accuracy)
                    }
                } catch (err: Throwable) {
                    AppErrorReporter.recordError("MetalAccuracy", err)
                }
            }
        }

        val registered = try {
            manager.registerListener(listener, magnetometer, SensorManager.SENSOR_DELAY_GAME)
        } catch (err: Throwable) {
            AppErrorReporter.recordError("MetalSensorReg", err)
            false
        }

        if (!registered) {
            runCatching { manager.unregisterListener(listener) }
            trySend(MetalSensorStatus.NoMagnetometer)
            close()
            return@callbackFlow
        }

        awaitClose {
            runCatching { manager.unregisterListener(listener) }
        }
    }

    private fun mapSensorAccuracy(accuracy: Int): SensorAccuracy = when (accuracy) {
        SensorManager.SENSOR_STATUS_ACCURACY_HIGH -> SensorAccuracy.HIGH
        SensorManager.SENSOR_STATUS_ACCURACY_MEDIUM -> SensorAccuracy.MEDIUM
        SensorManager.SENSOR_STATUS_ACCURACY_LOW -> SensorAccuracy.LOW
        else -> SensorAccuracy.UNRELIABLE
    }
}

/**
 * Compose hook that collects [Sensor.TYPE_MAGNETIC_FIELD] at [SensorManager.SENSOR_DELAY_GAME]
 * strictly while the host lifecycle is at least [Lifecycle.State.STARTED].
 */
@Composable
fun rememberMetalDetectorSensorState(): State<MetalSensorStatus> {
    val appContext = LocalContext.current.applicationContext
    val flow = remember(appContext) {
        MetalDetectorSensorMonitor(appContext).observeMagnetometer()
    }
    return flow.collectAsStateWithLifecycle(
        initialValue = MetalSensorStatus.WaitingForSensor,
        minActiveState = Lifecycle.State.STARTED,
    )
}
