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
import com.compass.app.utils.EnuVec3
import com.compass.app.utils.SkyDisplayRotation
import com.compass.app.utils.SkyOrientationPipeline
import com.compass.app.utils.SkyQuaternion
import kotlin.math.asin
import kotlin.math.sqrt

private const val SKY_UI_EMIT_INTERVAL_NS = 16_000_000L // ~60 fps UI cap

@Immutable
data class SkyOrientationState(
    val azimuthDeg: Double = 0.0,
    val altitudeDeg: Double = 35.0,
    val rollDeg: Double = 0.0,
    val worldQuaternion: SkyQuaternion = SkyQuaternion.fromUprightLookAzAlt(0.0, 35.0),
    val displayRotation: Int = SkyDisplayRotation.ROTATION_0,
    val isYawFrozen: Boolean = false,
    val hasGameRotationSensor: Boolean = true,
    val isActive: Boolean = false,
)

/**
 * Builds a fallback 3x3 device-to-world ENU matrix from gravity vector + compass heading
 * only for legacy hardware lacking both `TYPE_GAME_ROTATION_VECTOR` and `TYPE_ROTATION_VECTOR`.
 */
private fun buildFallbackRotationMatrixFromGravity(
    gx: Double,
    gy: Double,
    gz: Double,
    compassAzDeg: Double,
    outMatrix: DoubleArray,
) {
    val norm = sqrt(gx * gx + gy * gy + gz * gz).coerceAtLeast(1e-4)
    val altDeg = Math.toDegrees(asin((-gz / norm).coerceIn(-1.0, 1.0))).coerceIn(-90.0, 90.0)
    val q = SkyQuaternion.fromUprightLookAzAlt(compassAzDeg, altDeg)
    q.toRotationMatrix(outMatrix)
}

/**
 * Observes `TYPE_GAME_ROTATION_VECTOR` (falling back to `TYPE_ROTATION_VECTOR`, and finally
 * gravity/accelerometer on legacy hardware) to produce a singularity-free 3D world-ENU
 * [SkyQuaternion] aligned to True North via [compassAzimuthDeg].
 *
 * - Never converts orientation through Euler angles for projection (zero zenith flip).
 * - Smooths orientation directly in quaternion space with shortest-path dot-product handling.
 * - Slowly tracks True-North yaw offset below 60° elevation and FREEZES it above 70° elevation
 *   so unstable zenith magnetometer readings never spin the sky.
 * - Releases sensors immediately when paused or disposed.
 */
@Composable
fun rememberSkyOrientation(
    enabled: Boolean,
    compassAzimuthDeg: Float?,
    smoothing: HeadingSmoothing,
): State<SkyOrientationState> {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val state = remember { mutableStateOf(SkyOrientationState()) }
    val pipeline = remember { SkyOrientationPipeline() }

    val latestAzimuthRef = remember { mutableStateOf(compassAzimuthDeg) }
    latestAzimuthRef.value = compassAzimuthDeg

    val latestSmoothingRef = remember { mutableStateOf(smoothing) }
    latestSmoothingRef.value = smoothing

    DisposableEffect(context, lifecycleOwner, enabled) {
        if (!enabled) {
            pipeline.reset()
            state.value = state.value.copy(isActive = false)
            return@DisposableEffect onDispose { }
        }

        val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
        val displayManager = context.getSystemService(Context.DISPLAY_SERVICE) as? DisplayManager
        val gameRotSensor = sensorManager?.getDefaultSensor(Sensor.TYPE_GAME_ROTATION_VECTOR)
        val rotVectorSensor = if (gameRotSensor == null) {
            sensorManager?.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
        } else {
            null
        }
        val fallbackGravity = if (gameRotSensor == null && rotVectorSensor == null) {
            sensorManager?.getDefaultSensor(Sensor.TYPE_GRAVITY)
                ?: sensorManager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        } else {
            null
        }

        val rotMatrixFloat = FloatArray(9)
        val rotMatrixDouble = DoubleArray(9)
        val clampedVector = FloatArray(4)
        var isRegistered = false
        var lastEmitNs = 0L

        fun currentDisplayRotation(): Int {
            return runCatching {
                when (displayManager?.getDisplay(Display.DEFAULT_DISPLAY)?.rotation) {
                    Surface.ROTATION_90 -> SkyDisplayRotation.ROTATION_90
                    Surface.ROTATION_180 -> SkyDisplayRotation.ROTATION_180
                    Surface.ROTATION_270 -> SkyDisplayRotation.ROTATION_270
                    else -> SkyDisplayRotation.ROTATION_0
                }
            }.getOrDefault(SkyDisplayRotation.ROTATION_0)
        }

        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                try {
                    val dispRot = currentDisplayRotation()
                    val trueCompassAz = latestAzimuthRef.value?.toDouble()

                    when (event.sensor.type) {
                        Sensor.TYPE_GAME_ROTATION_VECTOR,
                        Sensor.TYPE_ROTATION_VECTOR -> {
                            // Some OEM devices emit 5+ elements; clamp to 4 for getRotationMatrixFromVector.
                            val src = event.values
                            val vec = if (src.size > 4) {
                                clampedVector[0] = src[0]
                                clampedVector[1] = src[1]
                                clampedVector[2] = src[2]
                                clampedVector[3] = src[3]
                                clampedVector
                            } else {
                                src
                            }
                            SensorManager.getRotationMatrixFromVector(rotMatrixFloat, vec)
                            for (i in 0 until 9) {
                                rotMatrixDouble[i] = rotMatrixFloat[i].toDouble()
                            }
                        }
                        else -> {
                            val gx = event.values.getOrElse(0) { 0f }.toDouble()
                            val gy = event.values.getOrElse(1) { 0f }.toDouble()
                            val gz = event.values.getOrElse(2) { 0f }.toDouble()
                            buildFallbackRotationMatrixFromGravity(
                                gx = gx,
                                gy = gy,
                                gz = gz,
                                compassAzDeg = trueCompassAz ?: state.value.azimuthDeg,
                                outMatrix = rotMatrixDouble,
                            )
                        }
                    }

                    val out = pipeline.update(
                        rawRotationMatrix = rotMatrixDouble,
                        compassAzimuthDeg = trueCompassAz,
                        smoothing = latestSmoothingRef.value,
                        displayRotation = dispRot,
                    )

                    val nowNs = event.timestamp
                    if (lastEmitNs == 0L || nowNs - lastEmitNs >= SKY_UI_EMIT_INTERVAL_NS) {
                        lastEmitNs = nowNs
                        state.value = SkyOrientationState(
                            azimuthDeg = out.displayAzimuthDeg,
                            altitudeDeg = out.displayAltitudeDeg,
                            rollDeg = out.displayRollDeg,
                            worldQuaternion = out.worldQuaternion,
                            displayRotation = dispRot,
                            isYawFrozen = out.isYawFrozen,
                            hasGameRotationSensor = gameRotSensor != null || rotVectorSensor != null,
                            isActive = true,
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
            val targetSensor = gameRotSensor ?: rotVectorSensor ?: fallbackGravity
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
