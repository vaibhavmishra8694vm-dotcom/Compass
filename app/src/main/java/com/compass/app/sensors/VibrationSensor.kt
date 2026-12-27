package com.compass.app.sensors

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.SystemClock
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.State
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.compass.app.utils.AppErrorReporter
import com.compass.app.utils.PermissionManager
import com.compass.app.utils.PermissionState
import com.compass.app.utils.VibrationSample
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlin.math.sqrt

@Immutable
sealed interface VibrationSensorStatus {
    data object WaitingForSensor : VibrationSensorStatus
    data object NoAccelerometer : VibrationSensorStatus
    data class Active(
        val sample: VibrationSample,
        val hasGyroscope: Boolean,
        val measuredSampleRateHz: Float,
    ) : VibrationSensorStatus
}

/**
 * Lifecycle-aware high-rate accelerometer + gyroscope monitor for the Vibration Meter / Seismograph.
 *
 * - Uses raw [Sensor.TYPE_ACCELEROMETER] (never vendor `TYPE_LINEAR_ACCELERATION` which smooths
 *   out high-frequency vibration) requested at `5_000 µs` (~200 Hz) with fallbacks to
 *   [SensorManager.SENSOR_DELAY_FASTEST], [SensorManager.SENSOR_DELAY_GAME], and
 *   [SensorManager.SENSOR_DELAY_UI].
 * - Uses [Sensor.TYPE_GYROSCOPE] (when available) to provide real-time angular speed (`rad/s`)
 *   for handling/pickup rejection and surface-calibration gating.
 * - Uses hardware `event.timestamp` (nanoseconds) and a sliding timestamp window to compute the
 *   actual live sampling rate ($f_s$ in Hz).
 */
class VibrationSensorMonitor(context: Context) {
    private val appContext = context.applicationContext
    private val sensorManager = runCatching {
        appContext.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
    }.getOrNull()

    fun observeVibration(): Flow<VibrationSensorStatus> = callbackFlow {
        if (PermissionManager.getSensorPermissionState(appContext) != PermissionState.Granted) {
            trySend(VibrationSensorStatus.NoAccelerometer)
            close()
            return@callbackFlow
        }

        val manager = sensorManager
        val accelerometer = runCatching {
            manager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        }.getOrNull()

        if (manager == null || accelerometer == null) {
            trySend(VibrationSensorStatus.NoAccelerometer)
            close()
            return@callbackFlow
        }

        val gyroscope = runCatching {
            manager.getDefaultSensor(Sensor.TYPE_GYROSCOPE)
        }.getOrNull()

        trySend(VibrationSensorStatus.WaitingForSensor)

        var lastTimestampNs = 0L
        var latestAngularSpeed = 0f
        val hasGyro = gyroscope != null
        val timestampWindow = ArrayDeque<Long>()
        var measuredSampleRateHz = DEFAULT_SAMPLE_RATE_HZ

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

                        Sensor.TYPE_ACCELEROMETER -> {
                            val ax = values[0]
                            val ay = values[1]
                            val az = values[2]
                            if (!ax.isFinite() || !ay.isFinite() || !az.isFinite()) return

                            val rawTsNs = if (event.timestamp > 0L) {
                                event.timestamp
                            } else {
                                SystemClock.elapsedRealtimeNanos()
                            }
                            val isMonotonicRaw = rawTsNs > lastTimestampNs
                            val monotonicNs = if (isMonotonicRaw) {
                                rawTsNs
                            } else {
                                lastTimestampNs + 1_000_000L
                            }
                            lastTimestampNs = monotonicNs

                            if (isMonotonicRaw) {
                                timestampWindow.addLast(monotonicNs)
                                while (timestampWindow.size > 2 &&
                                    (monotonicNs - timestampWindow.first()) > FS_WINDOW_NS
                                ) {
                                    timestampWindow.removeFirst()
                                }
                                if (timestampWindow.size >= 5) {
                                    val spanSec = (timestampWindow.last() - timestampWindow.first()) / 1_000_000_000.0
                                    if (spanSec > 0.005) {
                                        measuredSampleRateHz = ((timestampWindow.size - 1) / spanSec)
                                            .toFloat()
                                            .coerceIn(10f, 1000f)
                                    }
                                }
                            }

                            trySend(
                                VibrationSensorStatus.Active(
                                    sample = VibrationSample(
                                        rawX = ax,
                                        rawY = ay,
                                        rawZ = az,
                                        timestampNs = monotonicNs,
                                        angularSpeedRadPerSec = latestAngularSpeed,
                                        measuredSampleRateHz = measuredSampleRateHz,
                                    ),
                                    hasGyroscope = hasGyro,
                                    measuredSampleRateHz = measuredSampleRateHz,
                                ),
                            )
                        }
                    }
                } catch (err: Throwable) {
                    AppErrorReporter.recordError("VibrationSensor", err)
                }
            }

            override fun onAccuracyChanged(sensor: Sensor, accuracy: Int) = Unit
        }

        val registered = registerAccelerometerWithFallback(manager, listener, accelerometer)
        if (!registered) {
            runCatching { manager.unregisterListener(listener) }
            trySend(VibrationSensorStatus.NoAccelerometer)
            close()
            return@callbackFlow
        }

        if (gyroscope != null) {
            runCatching {
                val gyroOk = manager.registerListener(listener, gyroscope, SensorManager.SENSOR_DELAY_GAME)
                if (!gyroOk) {
                    manager.registerListener(listener, gyroscope, SensorManager.SENSOR_DELAY_UI)
                }
            }
        }

        awaitClose {
            runCatching { manager.unregisterListener(listener) }
        }
    }

    private fun registerAccelerometerWithFallback(
        manager: SensorManager,
        listener: SensorEventListener,
        sensor: Sensor,
    ): Boolean {
        val rates = listOf(
            TARGET_SAMPLING_PERIOD_US,
            SensorManager.SENSOR_DELAY_FASTEST,
            SensorManager.SENSOR_DELAY_GAME,
            SensorManager.SENSOR_DELAY_UI,
        )
        for (rate in rates) {
            val ok = try {
                manager.registerListener(listener, sensor, rate)
            } catch (err: Throwable) {
                AppErrorReporter.recordError("VibrationSensorReg", err)
                false
            }
            if (ok) return true
        }
        return false
    }

    private companion object {
        const val TARGET_SAMPLING_PERIOD_US = 5_000 // ~200 Hz
        const val FS_WINDOW_NS = 1_000_000_000L
        const val DEFAULT_SAMPLE_RATE_HZ = 100f
    }
}

@Composable
fun rememberVibrationSensorState(): State<VibrationSensorStatus> {
    val appContext = LocalContext.current.applicationContext
    val flow = remember(appContext) { VibrationSensorMonitor(appContext).observeVibration() }
    return flow.collectAsStateWithLifecycle(
        initialValue = VibrationSensorStatus.WaitingForSensor,
        minActiveState = Lifecycle.State.STARTED,
    )
}
