package com.compass.app.sensors

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.SystemClock
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.compass.app.utils.AppErrorReporter
import com.compass.app.utils.MagneticSample
import com.compass.app.utils.PermissionManager
import com.compass.app.utils.PermissionState
import com.compass.app.utils.SensorBias
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlin.math.sqrt

@Immutable
sealed interface MetalSensorStatus {
    data object WaitingForSensor : MetalSensorStatus
    data object NoMagnetometer : MetalSensorStatus
    data class Active(
        val sample: MagneticSample,
        val accuracy: SensorAccuracy,
        val recalibrationEventCount: Int = 0,
        val hasGyroscope: Boolean = true,
    ) : MetalSensorStatus
}

/**
 * Lifecycle-aware magnetometer monitor for the Metal / EMF Detector.
 *
 * - Uses [Sensor.TYPE_MAGNETIC_FIELD] requested at `10_000 µs` (~100 Hz) with fallback to
 *   [SensorManager.SENSOR_DELAY_GAME].
 * - Emits raw device-frame `(x, y, z)` readings so primary detection uses the rotation-invariant
 *   bias-corrected scalar magnitude `||B - bias||` and sphere-fit calibration works directly on raw data.
 * - Uses [Sensor.TYPE_GAME_ROTATION_VECTOR] (gyroscope-based, never corrupted by magnetometer
 *   anomalies) to compute world-frame `(worldX, worldY, worldZ)` strictly for the live X/Y/Z graph.
 * - Uses [Sensor.TYPE_GYROSCOPE] for angular speed gating (`rad/s`).
 * - Tracks accuracy drops and system recalibration transitions via [MetalSensorStatus.Active.recalibrationEventCount].
 */
class MetalDetectorSensorMonitor(context: Context) {
    private val appContext = context.applicationContext
    private val sensorManager = runCatching {
        appContext.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
    }.getOrNull()

    @Volatile
    private var currentBias: SensorBias = SensorBias()

    fun updateSensorBias(bias: SensorBias) {
        currentBias = bias
    }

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

        val gameRotationSensor = runCatching {
            manager.getDefaultSensor(Sensor.TYPE_GAME_ROTATION_VECTOR)
        }.getOrNull()
        val gyroscope = runCatching {
            manager.getDefaultSensor(Sensor.TYPE_GYROSCOPE)
        }.getOrNull()

        trySend(MetalSensorStatus.WaitingForSensor)

        var currentAccuracy: SensorAccuracy? = null
        var recalibrationEventCount = 0
        var lastTimestampMs = 0L
        var latestAngularSpeed = 0f
        val rotationMatrix = FloatArray(9)
        var hasRotationMatrix = false
        val hasGyro = gyroscope != null

        fun handleAccuracyTransition(newAccuracy: SensorAccuracy) {
            val prev = currentAccuracy
            if (prev != null && prev != newAccuracy) {
                val droppedToLow = (prev == SensorAccuracy.HIGH || prev == SensorAccuracy.MEDIUM) &&
                    (newAccuracy == SensorAccuracy.LOW || newAccuracy == SensorAccuracy.UNRELIABLE)
                val recoveredAfterRecalibration = (prev == SensorAccuracy.LOW || prev == SensorAccuracy.UNRELIABLE) &&
                    (newAccuracy == SensorAccuracy.MEDIUM || newAccuracy == SensorAccuracy.HIGH)
                if (droppedToLow || recoveredAfterRecalibration) {
                    recalibrationEventCount++
                }
            }
            currentAccuracy = newAccuracy
        }

        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                try {
                    val values = event.values ?: return
                    if (values.size < 3) return

                    when (event.sensor.type) {
                        Sensor.TYPE_GAME_ROTATION_VECTOR -> {
                            SensorManager.getRotationMatrixFromVector(rotationMatrix, values)
                            hasRotationMatrix = true
                        }

                        Sensor.TYPE_GYROSCOPE -> {
                            val gx = values[0]
                            val gy = values[1]
                            val gz = values[2]
                            if (gx.isFinite() && gy.isFinite() && gz.isFinite()) {
                                latestAngularSpeed = sqrt(gx * gx + gy * gy + gz * gz)
                            }
                        }

                        Sensor.TYPE_MAGNETIC_FIELD -> {
                            val bx = values[0]
                            val by = values[1]
                            val bz = values[2]
                            if (!bx.isFinite() || !by.isFinite() || !bz.isFinite()) return

                            val bias = currentBias
                            val cx = bx - bias.xUt
                            val cy = by - bias.yUt
                            val cz = bz - bias.zUt

                            // World-frame 3-axis vector computed strictly via gyroscope-based
                            // TYPE_GAME_ROTATION_VECTOR for the optional X/Y/Z graph overlay.
                            val worldX: Float
                            val worldY: Float
                            val worldZ: Float
                            if (hasRotationMatrix) {
                                worldX = rotationMatrix[0] * cx + rotationMatrix[1] * cy + rotationMatrix[2] * cz
                                worldY = rotationMatrix[3] * cx + rotationMatrix[4] * cy + rotationMatrix[5] * cz
                                worldZ = rotationMatrix[6] * cx + rotationMatrix[7] * cy + rotationMatrix[8] * cz
                            } else {
                                worldX = cx
                                worldY = cy
                                worldZ = cz
                            }

                            val rawTsMs = if (event.timestamp > 0L) {
                                event.timestamp / 1_000_000L
                            } else {
                                SystemClock.elapsedRealtime()
                            }
                            val monotonicMs = if (rawTsMs > lastTimestampMs) rawTsMs else lastTimestampMs + 1L
                            lastTimestampMs = monotonicMs

                            val mappedAccuracy = mapSensorAccuracy(event.accuracy)
                            handleAccuracyTransition(mappedAccuracy)

                            trySend(
                                MetalSensorStatus.Active(
                                    sample = MagneticSample(
                                        xUt = bx,
                                        yUt = by,
                                        zUt = bz,
                                        timestampMillis = monotonicMs,
                                        angularSpeedRadPerSec = latestAngularSpeed,
                                        worldXUt = worldX,
                                        worldYUt = worldY,
                                        worldZUt = worldZ,
                                    ),
                                    accuracy = mappedAccuracy,
                                    recalibrationEventCount = recalibrationEventCount,
                                    hasGyroscope = hasGyro,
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
                    if (sensor.type == Sensor.TYPE_MAGNETIC_FIELD) {
                        handleAccuracyTransition(mapSensorAccuracy(accuracy))
                    }
                } catch (err: Throwable) {
                    AppErrorReporter.recordError("MetalAccuracy", err)
                }
            }
        }

        val registered = registerMagnetometerWithFallbackRate(manager, listener, magnetometer)
        if (!registered) {
            runCatching { manager.unregisterListener(listener) }
            trySend(MetalSensorStatus.NoMagnetometer)
            close()
            return@callbackFlow
        }

        if (gameRotationSensor != null) {
            runCatching {
                manager.registerListener(listener, gameRotationSensor, SensorManager.SENSOR_DELAY_GAME)
            }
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

    private fun registerMagnetometerWithFallbackRate(
        manager: SensorManager,
        listener: SensorEventListener,
        sensor: Sensor,
    ): Boolean {
        val rates = listOf(
            MAGNETOMETER_SAMPLING_PERIOD_US,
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

    private companion object {
        const val MAGNETOMETER_SAMPLING_PERIOD_US = 10_000 // ~100 Hz
    }
}

@Composable
fun rememberMetalDetectorSensorState(
    sensorBias: SensorBias = SensorBias(),
): State<MetalSensorStatus> {
    val appContext = LocalContext.current.applicationContext
    val monitor = remember(appContext) { MetalDetectorSensorMonitor(appContext) }
    SideEffect {
        monitor.updateSensorBias(sensorBias)
    }
    val flow = remember(monitor) { monitor.observeMagnetometer() }
    return flow.collectAsStateWithLifecycle(
        initialValue = MetalSensorStatus.WaitingForSensor,
        minActiveState = Lifecycle.State.STARTED,
    )
}
