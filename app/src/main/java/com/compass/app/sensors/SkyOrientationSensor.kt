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
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.compass.app.data.HeadingSmoothing
import com.compass.app.utils.AppErrorReporter
import com.compass.app.utils.DirectionUtils
import kotlin.math.abs
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.sqrt

private const val SKY_UI_EMIT_INTERVAL_NS = 16_000_000L // ~60 fps UI cap

@Immutable
data class SkyOrientationState(
    val azimuthDeg: Double = 0.0,
    val altitudeDeg: Double = 35.0,
    val rollDeg: Double = 0.0,
    val hasGameRotationSensor: Boolean = true,
    val isActive: Boolean = false
)

/**
 * Pure helper computing camera pitch (altitude, -90..+90 deg) and camera roll (-180..+180 deg)
 * when holding the device upright to point the back camera at the sky, adjusted for screen rotation.
 *
 * Uses `TYPE_GAME_ROTATION_VECTOR` (gyro + accelerometer, magnetometer-free) so local magnetic
 * interference cannot distort pitch/roll stability.
 */
fun computeSkyPitchAndRollFromRotationMatrix(
    rotationMatrix: FloatArray,
    displayRotation: Int = Surface.ROTATION_0,
    remappedBuffer: FloatArray = FloatArray(9)
): Pair<Double, Double> {
    val (axisX, axisY) = selectRemapAxes(
        posture = PhonePosture.UPRIGHT,
        displayRotation = displayRotation
    )
    remapCoordinateSystemPure(rotationMatrix, axisX, axisY, remappedBuffer)
    runCatching {
        SensorManager.remapCoordinateSystem(rotationMatrix, axisX, axisY, remappedBuffer)
    }

    // In remapped upright coordinates:
    //   +Y_new (col 1) = back-camera pointing direction -> remappedBuffer[7] is its Z (Up) component
    //   +X_new (col 0) = screen right -> remappedBuffer[6] is its Z (Up) component
    //   +Z_new (col 2) = screen top   -> remappedBuffer[8] is its Z (Up) component
    val forwardUp = remappedBuffer[7].coerceIn(-1f, 1f).toDouble()
    val altitudeDeg = Math.toDegrees(asin(forwardUp)).coerceIn(-89.0, 89.0)

    val rollRad = atan2(-remappedBuffer[6].toDouble(), remappedBuffer[8].toDouble())
    val rollDeg = Math.toDegrees(rollRad).coerceIn(-180.0, 180.0)
    return altitudeDeg to rollDeg
}

/**
 * Adaptive low-pass filter for Sky orientation: smooths micro-jitter when held steady,
 * responds briskly when panning across the sky.
 */
internal class AdaptiveSkyOrientationFilter {
    private var initialized = false
    private var azDeg = 0.0
    private var altDeg = 35.0
    private var rollDeg = 0.0

    fun reset() {
        initialized = false
    }

    fun update(
        targetAzDeg: Double,
        targetAltDeg: Double,
        targetRollDeg: Double,
        smoothing: HeadingSmoothing
    ): Triple<Double, Double, Double> {
        if (!initialized) {
            azDeg = DirectionUtils.normalizeAngle(targetAzDeg.toFloat()).toDouble()
            altDeg = targetAltDeg.coerceIn(-89.0, 89.0)
            rollDeg = targetRollDeg
            initialized = true
            return Triple(azDeg, altDeg, rollDeg)
        }

        val azDelta = shortestSignedDelta(azDeg, targetAzDeg)
        val altDelta = targetAltDeg - altDeg
        val rollDelta = shortestSignedDelta(rollDeg, targetRollDeg)

        val motionMag = sqrt(azDelta * azDelta + altDelta * altDelta)
        val baseAlpha = smoothing.stillAlpha.toDouble().coerceIn(0.04, 0.35)
        // Adaptive alpha ramps up cleanly for intentional panning
        val alpha = when {
            motionMag >= 15.0 -> 0.65
            motionMag >= 5.0 -> baseAlpha + (0.65 - baseAlpha) * ((motionMag - 5.0) / 10.0)
            else -> baseAlpha
        }

        azDeg = ((azDeg + azDelta * alpha) % 360.0 + 360.0) % 360.0
        altDeg = (altDeg + altDelta * alpha).coerceIn(-89.0, 89.0)
        // Dampen roll near zenith/nadir where roll becomes ill-conditioned
        val rollWeight = if (abs(altDeg) > 80.0) 0.02 else alpha * 0.65
        rollDeg = shortestSignedDelta(0.0, rollDeg + rollDelta * rollWeight)
        return Triple(azDeg, altDeg, rollDeg)
    }

    private fun shortestSignedDelta(fromDeg: Double, toDeg: Double): Double {
        var diff = (toDeg - fromDeg + 180.0) % 360.0
        if (diff < 0.0) diff += 360.0
        return diff - 180.0
    }
}

/**
 * Observes `TYPE_GAME_ROTATION_VECTOR` (for tilt/pitch and roll, falling back to gravity if absent)
 * and combines it with the existing True-North compass heading pipeline ([compassAzimuthDeg])
 * to deliver smooth Point-at-Sky orientation. Releases sensors immediately when paused/disposed.
 */
@Composable
fun rememberSkyOrientation(
    enabled: Boolean,
    compassAzimuthDeg: Float?,
    smoothing: HeadingSmoothing
): State<SkyOrientationState> {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val state = remember { mutableStateOf(SkyOrientationState()) }
    val filter = remember { AdaptiveSkyOrientationFilter() }
    val latestAzimuthRef = remember { mutableStateOf(compassAzimuthDeg) }
    latestAzimuthRef.value = compassAzimuthDeg

    val latestSmoothingRef = remember { mutableStateOf(smoothing) }
    latestSmoothingRef.value = smoothing

    DisposableEffect(context, lifecycleOwner, enabled) {
        if (!enabled) {
            filter.reset()
            state.value = state.value.copy(isActive = false)
            return@DisposableEffect onDispose { }
        }

        val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
        val displayManager = context.getSystemService(Context.DISPLAY_SERVICE) as? DisplayManager
        val gameRotSensor = sensorManager?.getDefaultSensor(Sensor.TYPE_GAME_ROTATION_VECTOR)
        val fallbackGravity = if (gameRotSensor == null) {
            sensorManager?.getDefaultSensor(Sensor.TYPE_GRAVITY)
                ?: sensorManager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        } else null

        val rotMatrix = FloatArray(9)
        val remapped = FloatArray(9)
        var isRegistered = false
        var lastEmitNs = 0L

        fun currentDisplayRotation(): Int {
            return runCatching {
                displayManager?.getDisplay(Display.DEFAULT_DISPLAY)?.rotation ?: Surface.ROTATION_0
            }.getOrDefault(Surface.ROTATION_0)
        }

        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                try {
                    val azTarget = latestAzimuthRef.value?.toDouble() ?: state.value.azimuthDeg
                    val (altTarget, rollTarget) = when (event.sensor.type) {
                        Sensor.TYPE_GAME_ROTATION_VECTOR -> {
                            SensorManager.getRotationMatrixFromVector(rotMatrix, event.values)
                            computeSkyPitchAndRollFromRotationMatrix(
                                rotationMatrix = rotMatrix,
                                displayRotation = currentDisplayRotation(),
                                remappedBuffer = remapped
                            )
                        }
                        else -> {
                            // Fallback gravity/accelerometer pitch estimate when held upright
                            val gx = event.values.getOrElse(0) { 0f }.toDouble()
                            val gy = event.values.getOrElse(1) { 0f }.toDouble()
                            val gz = event.values.getOrElse(2) { 0f }.toDouble()
                            val norm = sqrt(gx * gx + gy * gy + gz * gz).coerceAtLeast(1e-4)
                            val alt = Math.toDegrees(asin((-gz / norm).coerceIn(-1.0, 1.0))).coerceIn(-89.0, 89.0)
                            val roll = Math.toDegrees(atan2(-gx, gy)).coerceIn(-180.0, 180.0)
                            alt to roll
                        }
                    }
                    val (sAz, sAlt, sRoll) = filter.update(
                        targetAzDeg = azTarget,
                        targetAltDeg = altTarget,
                        targetRollDeg = rollTarget,
                        smoothing = latestSmoothingRef.value
                    )
                    val nowNs = event.timestamp
                    if (lastEmitNs == 0L || nowNs - lastEmitNs >= SKY_UI_EMIT_INTERVAL_NS) {
                        lastEmitNs = nowNs
                        state.value = SkyOrientationState(
                            azimuthDeg = sAz,
                            altitudeDeg = sAlt,
                            rollDeg = sRoll,
                            hasGameRotationSensor = gameRotSensor != null,
                            isActive = true
                        )
                    }
                } catch (err: Throwable) {
                    AppErrorReporter.recordError("SkyOrientationSensor", err)
                }
            }

            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
        }

        fun register() {
            if (isRegistered || sensorManager == null) return
            val targetSensor = gameRotSensor ?: fallbackGravity
            if (targetSensor != null) {
                try {
                    sensorManager.registerListener(listener, targetSensor, SensorManager.SENSOR_DELAY_GAME)
                    isRegistered = true
                } catch (err: Throwable) {
                    AppErrorReporter.recordError("SkyOrientationReg", err)
                }
            }
        }

        fun unregister() {
            if (!isRegistered || sensorManager == null) return
            try {
                sensorManager.unregisterListener(listener)
            } catch (err: Throwable) {
                AppErrorReporter.recordError("SkyOrientationUnreg", err)
            } finally {
                isRegistered = false
            }
        }

        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> register()
                Lifecycle.Event.ON_PAUSE -> unregister()
                else -> Unit
            }
        }

        lifecycleOwner.lifecycle.addObserver(observer)
        if (lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
            register()
        }

        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            unregister()
        }
    }

    return state
}
