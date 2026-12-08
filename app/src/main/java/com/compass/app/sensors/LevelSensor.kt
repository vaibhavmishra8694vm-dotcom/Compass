package com.compass.app.sensors

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.hardware.display.DisplayManager
import android.view.Display
import android.view.Surface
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
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.sqrt

/**
 * UI-ready state of the device bubble level sensor.
 */
@Immutable
sealed interface LevelSensorStatus {
    data object WaitingForSensor : LevelSensorStatus
    data class Active(
        val pitchDegrees: Float,
        val rollDegrees: Float,
    ) : LevelSensorStatus
    data object NoSensor : LevelSensorStatus
}

/**
 * Pure math helpers for converting a 3D gravity vector into pitch/roll degrees and checking
 * whether the device is level within tolerance.
 */
object LevelMath {

    /**
     * Computes pitch (front-back tilt) and roll (left-right tilt) in degrees from gravity (m/s²).
     * When the device lies flat face-up, both pitch and roll are 0°.
     */
    fun computePitchAndRoll(gx: Float, gy: Float, gz: Float): Pair<Float, Float> {
        val rollRad = atan2(gx.toDouble(), gz.toDouble())
        val pitchRad = atan2(-gy.toDouble(), sqrt((gx * gx + gz * gz).toDouble()))
        val pitchDeg = Math.toDegrees(pitchRad).toFloat()
        val rollDeg = Math.toDegrees(rollRad).toFloat()
        return pitchDeg to rollDeg
    }

    /**
     * Computes accelerometer zero-offset bias from two flat readings taken on the same surface
     * 180° apart in the horizontal plane. Rotating 180° negates the surface slope while keeping
     * the sensor's fixed zero-bias constant: `bias = (pos1 + pos2) / 2`.
     */
    fun computeTwoPositionBias(
        pitch1Deg: Float,
        roll1Deg: Float,
        pitch2Deg: Float,
        roll2Deg: Float,
    ): Pair<Float, Float> {
        if (!pitch1Deg.isFinite() || !roll1Deg.isFinite() || !pitch2Deg.isFinite() || !roll2Deg.isFinite()) {
            return 0f to 0f
        }
        val pitchBias = ((pitch1Deg + pitch2Deg) * 0.5f).coerceIn(-MAX_CALIBRATION_OFFSET_DEG, MAX_CALIBRATION_OFFSET_DEG)
        val rollBias = ((roll1Deg + roll2Deg) * 0.5f).coerceIn(-MAX_CALIBRATION_OFFSET_DEG, MAX_CALIBRATION_OFFSET_DEG)
        return pitchBias to rollBias
    }

    /**
     * Subtracts persisted two-position calibration offsets from raw pitch and roll readings.
     */
    fun applyCalibration(
        rawPitchDeg: Float,
        rawRollDeg: Float,
        pitchOffsetDeg: Float,
        rollOffsetDeg: Float,
    ): Pair<Float, Float> {
        val pOff = if (pitchOffsetDeg.isFinite()) pitchOffsetDeg else 0f
        val rOff = if (rollOffsetDeg.isFinite()) rollOffsetDeg else 0f
        return (rawPitchDeg - pOff) to (rawRollDeg - rOff)
    }

    /**
     * Returns true when both pitch and roll are within ±[toleranceDegrees].
     */
    fun isLevel(pitchDegrees: Float, rollDegrees: Float, toleranceDegrees: Float = 1f): Boolean =
        abs(pitchDegrees) <= toleranceDegrees && abs(rollDegrees) <= toleranceDegrees

    const val MAX_CALIBRATION_OFFSET_DEG = 15f
}

/**
 * Observes [Sensor.TYPE_GRAVITY] (falling back to [Sensor.TYPE_ACCELEROMETER] with a low-pass
 * filter) and emits pitch and roll angles in degrees.
 */
class LevelSensorMonitor(context: Context) {

    private val appContext = context.applicationContext
    private val sensorManager = runCatching {
        appContext.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
    }.getOrNull()
    private val displayManager = runCatching {
        appContext.getSystemService(Context.DISPLAY_SERVICE) as? DisplayManager
    }.getOrNull()

    fun observeLevel(): Flow<LevelSensorStatus> = callbackFlow {
        if (PermissionManager.getSensorPermissionState(appContext) != PermissionState.Granted ||
            !PermissionManager.canAccessLevelSensors(appContext)
        ) {
            trySend(LevelSensorStatus.NoSensor)
            close()
            return@callbackFlow
        }

        val manager = sensorManager
        if (manager == null) {
            trySend(LevelSensorStatus.NoSensor)
            close()
            return@callbackFlow
        }

        val gravitySensor = runCatching { manager.getDefaultSensor(Sensor.TYPE_GRAVITY) }.getOrNull()
        val accelerometerSensor = runCatching { manager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER) }.getOrNull()
        val activeSensor = gravitySensor ?: accelerometerSensor

        if (activeSensor == null) {
            trySend(LevelSensorStatus.NoSensor)
            close()
            return@callbackFlow
        }

        val isAccelerometerFallback = gravitySensor == null
        trySend(LevelSensorStatus.WaitingForSensor)

        var filteredX = 0f
        var filteredY = 0f
        var filteredZ = 0f
        var initialized = false

        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                try {
                    val values = event.values
                    if (values == null || values.size < 3) return
                    val rawX = values[0]
                    val rawY = values[1]
                    val rawZ = values[2]
                    if (!rawX.isFinite() || !rawY.isFinite() || !rawZ.isFinite()) return

                    if (isAccelerometerFallback) {
                        if (!initialized) {
                            filteredX = rawX
                            filteredY = rawY
                            filteredZ = rawZ
                            initialized = true
                        } else {
                            // Low-pass filter isolates gravity from high-frequency linear acceleration
                            filteredX += ACCEL_LOW_PASS_ALPHA * (rawX - filteredX)
                            filteredY += ACCEL_LOW_PASS_ALPHA * (rawY - filteredY)
                            filteredZ += ACCEL_LOW_PASS_ALPHA * (rawZ - filteredZ)
                        }
                    } else {
                        filteredX = rawX
                        filteredY = rawY
                        filteredZ = rawZ
                    }

                    // Remap horizontal axes according to current display rotation
                    val rotation = runCatching {
                        displayManager?.getDisplay(Display.DEFAULT_DISPLAY)?.rotation
                    }.getOrNull() ?: Surface.ROTATION_0
                    val (gx, gy) = when (rotation) {
                        Surface.ROTATION_90 -> -filteredY to filteredX
                        Surface.ROTATION_180 -> -filteredX to -filteredY
                        Surface.ROTATION_270 -> filteredY to -filteredX
                        else -> filteredX to filteredY
                    }

                    val (pitch, roll) = LevelMath.computePitchAndRoll(gx, gy, filteredZ)
                    if (pitch.isFinite() && roll.isFinite()) {
                        trySend(LevelSensorStatus.Active(pitchDegrees = pitch, rollDegrees = roll))
                    }
                } catch (err: Throwable) {
                    AppErrorReporter.recordError("LevelSensor", err)
                }
            }

            override fun onAccuracyChanged(sensor: Sensor, accuracy: Int) = Unit
        }

        val registered = try {
            manager.registerListener(listener, activeSensor, SensorManager.SENSOR_DELAY_UI)
        } catch (err: Throwable) {
            AppErrorReporter.recordError("LevelSensorReg", err)
            false
        }
        if (!registered) {
            runCatching { manager.unregisterListener(listener) }
            trySend(LevelSensorStatus.NoSensor)
            close()
            return@callbackFlow
        }

        awaitClose {
            runCatching { manager.unregisterListener(listener) }
        }
    }

    private companion object {
        const val ACCEL_LOW_PASS_ALPHA = 0.15f
    }
}

/**
 * Lifecycle-aware Compose hook for the bubble level sensor.
 * Registers only while composed and lifecycle-started, saving battery on other tabs/background.
 */
@Composable
fun rememberLevelState(): State<LevelSensorStatus> {
    val appContext = LocalContext.current.applicationContext
    val flow = remember(appContext) { LevelSensorMonitor(appContext).observeLevel() }
    return flow.collectAsStateWithLifecycle(
        initialValue = LevelSensorStatus.WaitingForSensor,
        minActiveState = Lifecycle.State.STARTED,
    )
}
