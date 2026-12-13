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
import com.compass.app.utils.SkyDisplayRotation
import com.compass.app.utils.SkyOrientationPipeline
import com.compass.app.utils.SkyQuaternion
import kotlin.math.abs
import kotlin.math.asin
import kotlin.math.sqrt

private const val SKY_UI_EMIT_INTERVAL_NS = 16_000_000L // ~60 fps UI cap
private const val SKY_MAG_REF_MAX_AGE_NS = 350_000_000L // 350 ms freshness window for 3D magnetic reference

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
 * only for legacy hardware lacking rotation vectors and magnetometer.
 */
private fun buildFallbackRotationMatrixFromGravity(
    gx: Double,
    gy: Double,
    gz: Double,
    compassAzDeg: Double,
    outMatrix: DoubleArray,
): Double {
    val norm = sqrt(gx * gx + gy * gy + gz * gz).coerceAtLeast(1e-4)
    val altDeg = Math.toDegrees(asin((-gz / norm).coerceIn(-1.0, 1.0))).coerceIn(-90.0, 90.0)
    val q = SkyQuaternion.fromUprightLookAzAlt(compassAzDeg, altDeg)
    q.toRotationMatrix(outMatrix)
    return altDeg
}

private fun fillRotationMatrixFromSensorVector(
    src: FloatArray,
    clampedBuf: FloatArray,
    outFloat: FloatArray,
    outDouble: DoubleArray,
) {
    // Some OEM devices emit 5+ elements; clamp to 4 for SensorManager.getRotationMatrixFromVector.
    val vec = if (src.size > 4) {
        clampedBuf[0] = src[0]
        clampedBuf[1] = src[1]
        clampedBuf[2] = src[2]
        clampedBuf[3] = src[3]
        clampedBuf
    } else {
        src
    }
    SensorManager.getRotationMatrixFromVector(outFloat, vec)
    for (i in 0 until 9) {
        outDouble[i] = outFloat[i].toDouble()
    }
}

/**
 * Observes `TYPE_GAME_ROTATION_VECTOR` (with a 3D `TYPE_ROTATION_VECTOR` or gravity+magnetometer
 * reference matrix for posture-independent True-North yaw alignment), falling back cleanly to
 * `TYPE_ROTATION_VECTOR`, gravity+magnetometer, or gravity-only on legacy hardware.
 *
 * - Never converts orientation through Euler angles for projection (zero zenith flip).
 * - Aligns `TYPE_GAME_ROTATION_VECTOR` to True North via 3D `R_mag * R_game^T` + [declinationDeg],
 *   eliminating the 180° flip caused by 2D posture-switching compass headings at ~55° elevation.
 * - Tapers yaw alignment between 60° and 70° elevation and FREEZES it above 70° elevation.
 * - Resets the pipeline on pause/unregister so re-registering `TYPE_GAME_ROTATION_VECTOR` with a
 *   new arbitrary yaw origin immediately re-locks cleanly.
 */
@Composable
fun rememberSkyOrientation(
    enabled: Boolean,
    compassAzimuthDeg: Float?,
    smoothing: HeadingSmoothing,
    declinationDeg: Double = 0.0,
): State<SkyOrientationState> {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val state = remember { mutableStateOf(SkyOrientationState()) }
    val pipeline = remember { SkyOrientationPipeline() }

    val latestAzimuthRef = remember { mutableStateOf(compassAzimuthDeg) }
    latestAzimuthRef.value = compassAzimuthDeg

    val latestSmoothingRef = remember { mutableStateOf(smoothing) }
    latestSmoothingRef.value = smoothing

    val latestDeclinationRef = remember { mutableStateOf(declinationDeg) }
    latestDeclinationRef.value = declinationDeg

    DisposableEffect(context, lifecycleOwner, enabled) {
        if (!enabled) {
            pipeline.reset()
            state.value = state.value.copy(isActive = false)
            return@DisposableEffect onDispose { }
        }

        val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
        val displayManager = context.getSystemService(Context.DISPLAY_SERVICE) as? DisplayManager
        val gameRotSensor = sensorManager?.getDefaultSensor(Sensor.TYPE_GAME_ROTATION_VECTOR)
        val rotVectorSensor = sensorManager?.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
        val gravitySensor = sensorManager?.getDefaultSensor(Sensor.TYPE_GRAVITY)
            ?: sensorManager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        val magSensor = sensorManager?.getDefaultSensor(Sensor.TYPE_MAGNETIC_FIELD)

        val useGamePrimary = gameRotSensor != null
        val useRotVecAsMagRef = useGamePrimary && rotVectorSensor != null
        val useGravMagAsMagRef = useGamePrimary && !useRotVecAsMagRef && gravitySensor != null && magSensor != null
        val has3dMagneticRef = useRotVecAsMagRef || useGravMagAsMagRef

        val useRotVecPrimary = !useGamePrimary && rotVectorSensor != null
        val useGravMagPrimary = !useGamePrimary && !useRotVecPrimary && gravitySensor != null && magSensor != null
        val useGravityOnlyFallback = !useGamePrimary && !useRotVecPrimary && !useGravMagPrimary && gravitySensor != null

        val rotMatrixFloat = FloatArray(9)
        val rotMatrixDouble = DoubleArray(9)
        val magRotMatrixFloat = FloatArray(9)
        val magRotMatrixDouble = DoubleArray(9)
        val clampedVector = FloatArray(4)
        val clampedMagVector = FloatArray(4)
        val gravityBuf = FloatArray(3)
        val magBuf = FloatArray(3)

        var isRegistered = false
        var hasMagRot = false
        var hasGravity = false
        var hasMag = false
        var lastMagRotTimestampNs = 0L
        var lastEmitNs = 0L
        var lastStableFallbackAzDeg = latestAzimuthRef.value?.toDouble() ?: state.value.azimuthDeg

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

        fun publishPipelineUpdate(
            primaryMatrix: DoubleArray,
            primaryIsMagneticAligned: Boolean,
            magRefMatrix: DoubleArray?,
            fallbackCompassAz: Double?,
            eventTimestampNs: Long,
        ) {
            val dispRot = currentDisplayRotation()
            val out = pipeline.update3D(
                primaryRotationMatrix = primaryMatrix,
                primaryIsMagneticAligned = primaryIsMagneticAligned,
                magneticReferenceMatrix = magRefMatrix,
                fallbackCompassAzimuthDeg = fallbackCompassAz,
                declinationDeg = latestDeclinationRef.value,
                smoothing = latestSmoothingRef.value,
                displayRotation = dispRot,
            )

            if (lastEmitNs == 0L || eventTimestampNs - lastEmitNs >= SKY_UI_EMIT_INTERVAL_NS) {
                lastEmitNs = eventTimestampNs
                state.value = SkyOrientationState(
                    azimuthDeg = out.displayAzimuthDeg,
                    altitudeDeg = out.displayAltitudeDeg,
                    rollDeg = out.displayRollDeg,
                    worldQuaternion = out.worldQuaternion,
                    displayRotation = dispRot,
                    isYawFrozen = out.isYawFrozen,
                    hasGameRotationSensor = useGamePrimary || useRotVecPrimary,
                    isActive = true,
                )
            }
        }

        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                try {
                    val values = event.values
                    if (values == null || values.size < 3) return
                    when (event.sensor.type) {
                        Sensor.TYPE_GAME_ROTATION_VECTOR -> {
                            if (!useGamePrimary) return
                            fillRotationMatrixFromSensorVector(values, clampedVector, rotMatrixFloat, rotMatrixDouble)
                            val magRef = if (hasMagRot && abs(event.timestamp - lastMagRotTimestampNs) <= SKY_MAG_REF_MAX_AGE_NS) {
                                magRotMatrixDouble
                            } else {
                                null
                            }
                            // Only fall back to 2D compass heading if the device has NO 3D magnetic reference sensor
                            val fallbackAz = if (!has3dMagneticRef) latestAzimuthRef.value?.toDouble() else null
                            publishPipelineUpdate(
                                primaryMatrix = rotMatrixDouble,
                                primaryIsMagneticAligned = false,
                                magRefMatrix = magRef,
                                fallbackCompassAz = fallbackAz,
                                eventTimestampNs = event.timestamp,
                            )
                        }
                        Sensor.TYPE_ROTATION_VECTOR -> {
                            if (useRotVecAsMagRef) {
                                fillRotationMatrixFromSensorVector(values, clampedMagVector, magRotMatrixFloat, magRotMatrixDouble)
                                hasMagRot = true
                                lastMagRotTimestampNs = event.timestamp
                            } else if (useRotVecPrimary) {
                                fillRotationMatrixFromSensorVector(values, clampedVector, rotMatrixFloat, rotMatrixDouble)
                                publishPipelineUpdate(
                                    primaryMatrix = rotMatrixDouble,
                                    primaryIsMagneticAligned = true,
                                    magRefMatrix = null,
                                    fallbackCompassAz = null,
                                    eventTimestampNs = event.timestamp,
                                )
                            }
                        }
                        Sensor.TYPE_GRAVITY,
                        Sensor.TYPE_ACCELEROMETER -> {
                            gravityBuf[0] = values[0]
                            gravityBuf[1] = values[1]
                            gravityBuf[2] = values[2]
                            hasGravity = true

                            if (useGravMagAsMagRef && hasMag) {
                                if (SensorManager.getRotationMatrix(magRotMatrixFloat, null, gravityBuf, magBuf)) {
                                    for (i in 0 until 9) magRotMatrixDouble[i] = magRotMatrixFloat[i].toDouble()
                                    hasMagRot = true
                                    lastMagRotTimestampNs = event.timestamp
                                }
                            } else if (useGravMagPrimary && hasMag) {
                                if (SensorManager.getRotationMatrix(rotMatrixFloat, null, gravityBuf, magBuf)) {
                                    for (i in 0 until 9) rotMatrixDouble[i] = rotMatrixFloat[i].toDouble()
                                    publishPipelineUpdate(
                                        primaryMatrix = rotMatrixDouble,
                                        primaryIsMagneticAligned = true,
                                        magRefMatrix = null,
                                        fallbackCompassAz = null,
                                        eventTimestampNs = event.timestamp,
                                    )
                                }
                            } else if (useGravityOnlyFallback) {
                                val gx = values[0].toDouble()
                                val gy = values[1].toDouble()
                                val gz = values[2].toDouble()
                                val norm = sqrt(gx * gx + gy * gy + gz * gz).coerceAtLeast(1e-4)
                                val altEst = abs(Math.toDegrees(asin((-gz / norm).coerceIn(-1.0, 1.0))))
                                // Freeze fallback 2D compass azimuth above 50° so flat/upright posture flip cannot spin view
                                if (altEst < 50.0) {
                                    latestAzimuthRef.value?.toDouble()?.let { lastStableFallbackAzDeg = it }
                                }
                                buildFallbackRotationMatrixFromGravity(
                                    gx = gx,
                                    gy = gy,
                                    gz = gz,
                                    compassAzDeg = lastStableFallbackAzDeg,
                                    outMatrix = rotMatrixDouble,
                                )
                                publishPipelineUpdate(
                                    primaryMatrix = rotMatrixDouble,
                                    primaryIsMagneticAligned = true,
                                    magRefMatrix = null,
                                    fallbackCompassAz = null,
                                    eventTimestampNs = event.timestamp,
                                )
                            }
                        }
                        Sensor.TYPE_MAGNETIC_FIELD -> {
                            magBuf[0] = values[0]
                            magBuf[1] = values[1]
                            magBuf[2] = values[2]
                            hasMag = true

                            if (useGravMagAsMagRef && hasGravity) {
                                if (SensorManager.getRotationMatrix(magRotMatrixFloat, null, gravityBuf, magBuf)) {
                                    for (i in 0 until 9) magRotMatrixDouble[i] = magRotMatrixFloat[i].toDouble()
                                    hasMagRot = true
                                    lastMagRotTimestampNs = event.timestamp
                                }
                            } else if (useGravMagPrimary && hasGravity) {
                                if (SensorManager.getRotationMatrix(rotMatrixFloat, null, gravityBuf, magBuf)) {
                                    for (i in 0 until 9) rotMatrixDouble[i] = rotMatrixFloat[i].toDouble()
                                    publishPipelineUpdate(
                                        primaryMatrix = rotMatrixDouble,
                                        primaryIsMagneticAligned = true,
                                        magRefMatrix = null,
                                        fallbackCompassAz = null,
                                        eventTimestampNs = event.timestamp,
                                    )
                                }
                            }
                        }
                    }
                } catch (err: Throwable) {
                    AppErrorReporter.recordError("SkyOrientationSensor", err)
                }
            }

            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
        }

        fun register() {
            if (isRegistered || sensorManager == null) return
            try {
                when {
                    useGamePrimary -> {
                        sensorManager.registerListener(listener, gameRotSensor, SensorManager.SENSOR_DELAY_GAME)
                        if (useRotVecAsMagRef) {
                            sensorManager.registerListener(listener, rotVectorSensor, SensorManager.SENSOR_DELAY_UI)
                        } else if (useGravMagAsMagRef) {
                            sensorManager.registerListener(listener, gravitySensor, SensorManager.SENSOR_DELAY_UI)
                            sensorManager.registerListener(listener, magSensor, SensorManager.SENSOR_DELAY_UI)
                        }
                        isRegistered = true
                    }
                    useRotVecPrimary -> {
                        sensorManager.registerListener(listener, rotVectorSensor, SensorManager.SENSOR_DELAY_GAME)
                        isRegistered = true
                    }
                    useGravMagPrimary -> {
                        sensorManager.registerListener(listener, gravitySensor, SensorManager.SENSOR_DELAY_GAME)
                        sensorManager.registerListener(listener, magSensor, SensorManager.SENSOR_DELAY_GAME)
                        isRegistered = true
                    }
                    useGravityOnlyFallback -> {
                        sensorManager.registerListener(listener, gravitySensor, SensorManager.SENSOR_DELAY_GAME)
                        isRegistered = true
                    }
                }
            } catch (err: Throwable) {
                AppErrorReporter.recordError("SkyOrientationReg", err)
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
                hasMagRot = false
                hasGravity = false
                hasMag = false
                lastMagRotTimestampNs = 0L
                lastEmitNs = 0L
                pipeline.reset()
                state.value = state.value.copy(isActive = false)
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
