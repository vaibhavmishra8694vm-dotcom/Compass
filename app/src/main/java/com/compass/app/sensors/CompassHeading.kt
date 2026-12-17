package com.compass.app.sensors

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.hardware.display.DisplayManager
import android.os.SystemClock
import android.view.Display
import android.view.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.compass.app.data.HeadingSmoothing
import com.compass.app.data.InterferenceSensitivity
import com.compass.app.data.VerticalMode
import com.compass.app.utils.AppErrorReporter
import com.compass.app.utils.DirectionUtils
import com.compass.app.utils.PermissionManager
import com.compass.app.utils.PermissionState
import com.compass.app.utils.SensorBias
import com.compass.app.utils.SkyDisplayRotation
import com.compass.app.utils.SkyQuaternion
import com.compass.app.utils.SkyQuaternionSmoother
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlin.math.abs
import kotlin.math.atan2

/**
 * Observes Android orientation sensors and emits adaptive time-smoothed magnetic headings in `[0, 360)`
 * along with smoothed magnetic field strength (uT) and debounced interference detection.
 *
 * Strategy:
 * 1. Prefer [Sensor.TYPE_ROTATION_VECTOR] at [SensorManager.SENSOR_DELAY_GAME] for fast heading
 *    response, while sampling [Sensor.TYPE_MAGNETIC_FIELD] at [SensorManager.SENSOR_DELAY_NORMAL]
 *    for battery-friendly ambient field magnitude (uT) and interference monitoring.
 * 2. Fall back to [Sensor.TYPE_ACCELEROMETER] + [Sensor.TYPE_MAGNETIC_FIELD] both at
 *    [SensorManager.SENSOR_DELAY_GAME] if rotation vector is unavailable on the device.
 * 3. Always unregisters listeners in [awaitClose] so sensors stop immediately when collection ends.
 */
class CompassHeadingMonitor(context: Context) {

    private val appContext = context.applicationContext
    private val sensorManager = runCatching {
        appContext.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
    }.getOrNull()
    private val displayManager = runCatching {
        appContext.getSystemService(Context.DISPLAY_SERVICE) as? DisplayManager
    }.getOrNull()

    private val _posture = MutableStateFlow(PhonePosture.FLAT)
    val posture: StateFlow<PhonePosture> = _posture.asStateFlow()

    fun observeHeading(
        stillAlphaFlow: StateFlow<Float>? = null,
        verticalModeFlow: StateFlow<VerticalMode>? = null,
        interferenceWarningEnabledFlow: StateFlow<Boolean>? = null,
        interferenceSensitivityFlow: StateFlow<InterferenceSensitivity>? = null,
        sensorBiasFlow: StateFlow<SensorBias>? = null,
        useCompassBiasFlow: StateFlow<Boolean>? = null,
    ): Flow<CompassSensorStatus> = callbackFlow {
        if (PermissionManager.getSensorPermissionState(appContext) != PermissionState.Granted ||
            !PermissionManager.canAccessCompassSensors(appContext)
        ) {
            trySend(CompassSensorStatus.NoSensor)
            close()
            return@callbackFlow
        }

        val manager = sensorManager
        if (manager == null) {
            trySend(CompassSensorStatus.NoSensor)
            close()
            return@callbackFlow
        }

        val rotationVectorSensor = runCatching { manager.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR) }.getOrNull()
        val accelerometerSensor = runCatching { manager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER) }.getOrNull()
        val magnetometerSensor = runCatching { manager.getDefaultSensor(Sensor.TYPE_MAGNETIC_FIELD) }.getOrNull()
        val gravitySensor = runCatching { manager.getDefaultSensor(Sensor.TYPE_GRAVITY) }.getOrNull()

        val useRotationVector = rotationVectorSensor != null
        val useFallbackPair = !useRotationVector && accelerometerSensor != null && magnetometerSensor != null

        if (!useRotationVector && !useFallbackPair) {
            trySend(CompassSensorStatus.NoSensor)
            close()
            return@callbackFlow
        }

        trySend(CompassSensorStatus.WaitingForSensor)

        var smoothedHeading: Float? = null
        var smoothedUprightHeading: Float? = null
        var smoothedFlatHeading: Float? = null
        var smoothedCameraPitchDeg = 0f
        var smoothedUprightPitchDeg = 0f
        var smoothedCameraRollDeg = 0f
        var smoothedUprightQuat: SkyQuaternion? = null
        val uprightQuatSmoother = SkyQuaternionSmoother()
        var currentSkyDisplayRotation = SkyDisplayRotation.ROTATION_0
        var lastHeadingTimestampNs: Long? = null
        var lastEmittedHeading: Float? = null
        var lastEmittedUprightHeading: Float? = null
        var lastEmittedUprightPitchDeg: Float? = null
        var lastEmittedRollDeg: Float? = null
        var lastEmittedAccuracy: SensorAccuracy? = null
        var lastEmittedInterference: Boolean? = null
        var lastEmittedFieldUt: Float? = null
        var lastEmitElapsedMs = 0L

        var smoothedFieldUt: Float? = null
        var isInterferenceActive = false
        var currentAccuracy = SensorAccuracy.MEDIUM
        val interferenceDebouncer = InterferenceDebouncer()
        val jitterWindow = FloatArray(JITTER_WINDOW_SIZE)
        var jitterCount = 0
        var jitterIndex = 0
        var latestJitterDeg = 0f

        val rotationVectorClamped = FloatArray(4)
        val rotationMatrix = FloatArray(9)
        val remappedMatrix = FloatArray(9)
        val orientationAngles = FloatArray(3)
        val gravityReading = FloatArray(3)
        val geomagneticReading = FloatArray(3)
        val correctedGeomagnetic = FloatArray(3)
        val postureGravity = FloatArray(3)
        var hasPostureGravity = false
        var hasGravity = false
        var hasGeomagnetic = false
        var hasRotationMatrix = false

        var lastEffectivePosture = resolveEffectivePosture(
            detectedPosture = _posture.value,
            verticalMode = verticalModeFlow?.value ?: VerticalMode.AUTO,
        )

        fun isCustomBiasHeadingActive(): Boolean {
            if (useCompassBiasFlow?.value != true) return false
            val bias = sensorBiasFlow?.value ?: return false
            return bias.isCalibrated &&
                bias.magnitudeUt.isFinite() &&
                bias.magnitudeUt < MAX_PLAUSIBLE_BIAS_UT &&
                magnetometerSensor != null &&
                (gravitySensor != null || accelerometerSensor != null)
        }

        fun applyMagnetometerBias(rawX: Float, rawY: Float, rawZ: Float) {
            val bias = sensorBiasFlow?.value
            if (useCompassBiasFlow?.value == true &&
                bias != null &&
                bias.isCalibrated &&
                bias.magnitudeUt.isFinite() &&
                bias.magnitudeUt < MAX_PLAUSIBLE_BIAS_UT
            ) {
                correctedGeomagnetic[0] = rawX - bias.xUt
                correctedGeomagnetic[1] = rawY - bias.yUt
                correctedGeomagnetic[2] = rawZ - bias.zUt
            } else {
                correctedGeomagnetic[0] = rawX
                correctedGeomagnetic[1] = rawY
                correctedGeomagnetic[2] = rawZ
            }
        }

        fun emitCurrentState(headingOverride: Float? = null) {
            val heading = headingOverride ?: lastEmittedHeading ?: smoothedHeading ?: return
            if (!heading.isFinite()) return
            val uprightHeading = smoothedUprightHeading ?: heading
            val flatHeading = smoothedFlatHeading ?: heading
            lastEmittedHeading = heading
            lastEmittedUprightHeading = uprightHeading
            lastEmittedUprightPitchDeg = smoothedUprightPitchDeg
            lastEmittedRollDeg = smoothedCameraRollDeg
            lastEmittedAccuracy = currentAccuracy
            lastEmittedInterference = isInterferenceActive
            lastEmittedFieldUt = smoothedFieldUt
            lastEmitElapsedMs = SystemClock.elapsedRealtime()
            val uncertaintyDeg = estimateHeadingUncertaintyDeg(
                accuracy = currentAccuracy,
                isMagneticInterference = isInterferenceActive,
                fieldMagnitudeUt = smoothedFieldUt,
                headingJitterDeg = latestJitterDeg,
            )
            trySend(
                CompassSensorStatus.Active(
                    headingDegrees = heading,
                    accuracy = currentAccuracy,
                    fieldMagnitudeUt = smoothedFieldUt,
                    isMagneticInterference = isInterferenceActive,
                    cameraPitchDegrees = smoothedCameraPitchDeg,
                    estimatedUncertaintyDeg = uncertaintyDeg,
                    uprightHeadingDegrees = uprightHeading,
                    uprightPitchDegrees = smoothedUprightPitchDeg,
                    flatHeadingDegrees = flatHeading,
                    cameraRollDegrees = smoothedCameraRollDeg,
                    uprightWorldQuaternion = smoothedUprightQuat,
                    displayRotation = currentSkyDisplayRotation,
                ),
            )
        }

        fun currentEffectivePosture(): PhonePosture = resolveEffectivePosture(
            detectedPosture = _posture.value,
            verticalMode = verticalModeFlow?.value ?: VerticalMode.AUTO,
        )

        fun emitHeadingDegrees(
            rawDegrees: Float,
            rawUprightDegrees: Float,
            rawFlatDegrees: Float,
            eventTimestampNs: Long,
            postureChanged: Boolean,
        ) {
            if (!rawDegrees.isFinite()) return
            val deltaTimeMs = lastHeadingTimestampNs?.let { prevNs ->
                ((eventTimestampNs - prevNs) / NS_PER_MS).coerceAtLeast(1L)
            } ?: DEFAULT_SAMPLE_INTERVAL_MS
            lastHeadingTimestampNs = eventTimestampNs

            jitterWindow[jitterIndex] = rawDegrees
            jitterIndex = (jitterIndex + 1) % JITTER_WINDOW_SIZE
            if (jitterCount < JITTER_WINDOW_SIZE) jitterCount++
            latestJitterDeg = computeCircularJitterDeg(jitterWindow, jitterCount)

            val stillAlpha = stillAlphaFlow?.value ?: DEFAULT_STILL_ALPHA
            val updatedHeading = DirectionUtils.applyAdaptiveCircularFilter(
                previous = smoothedHeading,
                target = rawDegrees,
                stillAlpha = stillAlpha,
                deltaTimeMs = deltaTimeMs,
            )
            smoothedHeading = updatedHeading

            if (rawUprightDegrees.isFinite()) {
                smoothedUprightHeading = DirectionUtils.applyAdaptiveCircularFilter(
                    previous = smoothedUprightHeading,
                    target = rawUprightDegrees,
                    stillAlpha = stillAlpha,
                    deltaTimeMs = deltaTimeMs,
                )
            }
            if (rawFlatDegrees.isFinite()) {
                smoothedFlatHeading = DirectionUtils.applyAdaptiveCircularFilter(
                    previous = smoothedFlatHeading,
                    target = rawFlatDegrees,
                    stillAlpha = stillAlpha,
                    deltaTimeMs = deltaTimeMs,
                )
            }

            // Skip tiny (< 0.3°) heading, pitch, and roll changes and throttle to ~60 fps
            val prevEmitted = lastEmittedHeading
            val deltaFromEmitted = prevEmitted?.let {
                abs(DirectionUtils.shortestAngleDelta(it, updatedHeading))
            }
            val currentUpright = smoothedUprightHeading ?: updatedHeading
            val uprightDeltaFromEmitted = lastEmittedUprightHeading?.let {
                abs(DirectionUtils.shortestAngleDelta(it, currentUpright))
            }
            val pitchDeltaFromEmitted = lastEmittedUprightPitchDeg?.let {
                abs(smoothedUprightPitchDeg - it)
            }
            val rollDeltaFromEmitted = lastEmittedRollDeg?.let {
                abs(DirectionUtils.shortestAngleDelta(it, smoothedCameraRollDeg))
            }
            val significantMotion = (deltaFromEmitted != null && deltaFromEmitted >= MIN_HEADING_EMIT_DELTA_DEG) ||
                (uprightDeltaFromEmitted != null && uprightDeltaFromEmitted >= MIN_HEADING_EMIT_DELTA_DEG) ||
                (pitchDeltaFromEmitted != null && pitchDeltaFromEmitted >= MIN_HEADING_EMIT_DELTA_DEG) ||
                (rollDeltaFromEmitted != null && rollDeltaFromEmitted >= MIN_HEADING_EMIT_DELTA_DEG)

            val metadataChanged = isInterferenceActive != lastEmittedInterference ||
                currentAccuracy != lastEmittedAccuracy
            val nowElapsedMs = SystemClock.elapsedRealtime()
            val frameReady = (nowElapsedMs - lastEmitElapsedMs) >= MIN_UI_EMIT_INTERVAL_MS
            if (postureChanged ||
                prevEmitted == null ||
                metadataChanged ||
                (frameReady && significantMotion)
            ) {
                emitCurrentState(headingOverride = updatedHeading)
            }
        }

        fun resolveHeadingSmoothing(stillAlpha: Float): HeadingSmoothing = when {
            stillAlpha >= HeadingSmoothing.LOW.stillAlpha - 0.01f -> HeadingSmoothing.LOW
            stillAlpha <= HeadingSmoothing.HIGH.stillAlpha + 0.01f -> HeadingSmoothing.HIGH
            else -> HeadingSmoothing.MEDIUM
        }

        fun remapAndComputeAzimuth(eventTimestampNs: Long) {
            val effectivePosture = currentEffectivePosture()
            val postureChanged = effectivePosture != lastEffectivePosture
            if (postureChanged) {
                lastEffectivePosture = effectivePosture
                smoothedHeading = null
                lastHeadingTimestampNs = null
            }

            val displayRotation = runCatching {
                displayManager?.getDisplay(Display.DEFAULT_DISPLAY)?.rotation
            }.getOrNull() ?: Surface.ROTATION_0
            val skyRot = androidDisplayRotationToSky(displayRotation)
            currentSkyDisplayRotation = skyRot

            val (rawHeadingDegrees, rawCameraPitchDeg) = computeHeadingAndPitchFromRotationMatrix(
                rotationMatrix = rotationMatrix,
                posture = effectivePosture,
                displayRotation = displayRotation,
                remappedBuffer = remappedMatrix,
                orientationBuffer = orientationAngles,
            )
            val (rawUprightHeading, rawUprightPitchFallback) = if (effectivePosture == PhonePosture.UPRIGHT) {
                rawHeadingDegrees to rawCameraPitchDeg
            } else {
                computeHeadingAndPitchFromRotationMatrix(
                    rotationMatrix = rotationMatrix,
                    posture = PhonePosture.UPRIGHT,
                    displayRotation = displayRotation,
                    remappedBuffer = remappedMatrix,
                    orientationBuffer = orientationAngles,
                )
            }
            val rawFlatHeading = if (effectivePosture == PhonePosture.FLAT) {
                rawHeadingDegrees
            } else {
                computeHeadingFromRotationMatrix(
                    rotationMatrix = rotationMatrix,
                    posture = PhonePosture.FLAT,
                    displayRotation = displayRotation,
                )
            }

            val stillAlpha = stillAlphaFlow?.value ?: DEFAULT_STILL_ALPHA
            val smoothedQuat = uprightQuatSmoother.update(
                target = SkyQuaternion.fromRotationMatrix(rotationMatrix),
                smoothing = resolveHeadingSmoothing(stillAlpha),
            )
            smoothedUprightQuat = smoothedQuat
            val uprightBasis = smoothedQuat.toCameraBasisEnu(skyRot)
            val exactPitchDeg = uprightBasis.forward.elevationDeg().toFloat()
            val exactRollDeg = Math.toDegrees(atan2(-uprightBasis.right.u, uprightBasis.up.u)).toFloat()

            if (rawCameraPitchDeg.isFinite()) {
                smoothedCameraPitchDeg += PITCH_LOW_PASS_ALPHA * (rawCameraPitchDeg - smoothedCameraPitchDeg)
            }
            if (exactPitchDeg.isFinite()) {
                smoothedUprightPitchDeg = exactPitchDeg.coerceIn(-89.9f, 89.9f)
            } else if (rawUprightPitchFallback.isFinite()) {
                smoothedUprightPitchDeg += PITCH_LOW_PASS_ALPHA * (rawUprightPitchFallback - smoothedUprightPitchDeg)
            }
            if (exactRollDeg.isFinite()) {
                smoothedCameraRollDeg = exactRollDeg.coerceIn(-180f, 180f)
            }

            emitHeadingDegrees(
                rawDegrees = rawHeadingDegrees,
                rawUprightDegrees = rawUprightHeading,
                rawFlatDegrees = rawFlatHeading,
                eventTimestampNs = eventTimestampNs,
                postureChanged = postureChanged,
            )
        }

        fun updatePostureFromGravity(gx: Float, gy: Float, gz: Float, eventTimestampNs: Long) {
            if (!gx.isFinite() || !gy.isFinite() || !gz.isFinite()) return
            val nextPosture = classifyPostureFromGravity(
                gx = gx,
                gy = gy,
                gz = gz,
                previousPosture = _posture.value,
            )
            if (nextPosture != _posture.value) {
                _posture.value = nextPosture
                if (hasRotationMatrix) {
                    remapAndComputeAzimuth(eventTimestampNs)
                }
            }
        }

        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                try {
                    val values = event.values
                    if (values == null || values.size < 3) return
                    when (event.sensor.type) {
                        Sensor.TYPE_ROTATION_VECTOR -> {
                            if (isCustomBiasHeadingActive()) return
                            // Some devices emit 5+ elements for TYPE_ROTATION_VECTOR; clamp to 4.
                            if (values.size > 4) {
                                System.arraycopy(values, 0, rotationVectorClamped, 0, 4)
                                SensorManager.getRotationMatrixFromVector(rotationMatrix, rotationVectorClamped)
                            } else {
                                SensorManager.getRotationMatrixFromVector(rotationMatrix, values)
                            }
                            hasRotationMatrix = true
                            remapAndComputeAzimuth(event.timestamp)
                        }
                        Sensor.TYPE_GRAVITY -> {
                            System.arraycopy(values, 0, gravityReading, 0, 3)
                            hasGravity = true
                            updatePostureFromGravity(
                                gx = values[0],
                                gy = values[1],
                                gz = values[2],
                                eventTimestampNs = event.timestamp,
                            )
                            if (isCustomBiasHeadingActive() && hasGeomagnetic &&
                                SensorManager.getRotationMatrix(rotationMatrix, null, gravityReading, correctedGeomagnetic)
                            ) {
                                hasRotationMatrix = true
                                remapAndComputeAzimuth(event.timestamp)
                            }
                        }
                        Sensor.TYPE_ACCELEROMETER -> {
                            if (gravitySensor == null) {
                                System.arraycopy(values, 0, gravityReading, 0, 3)
                                hasGravity = true
                                if (!hasPostureGravity) {
                                    System.arraycopy(values, 0, postureGravity, 0, 3)
                                    hasPostureGravity = true
                                } else {
                                    postureGravity[0] += POSTURE_ACCEL_LOW_PASS_ALPHA * (values[0] - postureGravity[0])
                                    postureGravity[1] += POSTURE_ACCEL_LOW_PASS_ALPHA * (values[1] - postureGravity[1])
                                    postureGravity[2] += POSTURE_ACCEL_LOW_PASS_ALPHA * (values[2] - postureGravity[2])
                                }
                                updatePostureFromGravity(
                                    gx = postureGravity[0],
                                    gy = postureGravity[1],
                                    gz = postureGravity[2],
                                    eventTimestampNs = event.timestamp,
                                )
                            } else if (!hasGravity) {
                                System.arraycopy(values, 0, gravityReading, 0, 3)
                                hasGravity = true
                            }

                            if ((!useRotationVector || isCustomBiasHeadingActive()) && hasGeomagnetic &&
                                SensorManager.getRotationMatrix(rotationMatrix, null, gravityReading, correctedGeomagnetic)
                            ) {
                                hasRotationMatrix = true
                                remapAndComputeAzimuth(event.timestamp)
                            }
                        }
                        Sensor.TYPE_MAGNETIC_FIELD -> {
                            System.arraycopy(values, 0, geomagneticReading, 0, 3)
                            applyMagnetometerBias(values[0], values[1], values[2])
                            hasGeomagnetic = true

                            val rawUt = computeFieldMagnitudeUt(
                                correctedGeomagnetic[0],
                                correctedGeomagnetic[1],
                                correctedGeomagnetic[2],
                            )
                            val filteredUt = smoothedFieldUt?.let {
                                it + FIELD_LOW_PASS_ALPHA * (rawUt - it)
                            } ?: rawUt
                            smoothedFieldUt = filteredUt
                            isInterferenceActive = interferenceDebouncer.update(
                                magnitudeUt = filteredUt,
                                nowMs = SystemClock.elapsedRealtime(),
                                sensitivity = interferenceSensitivityFlow?.value ?: InterferenceSensitivity.NORMAL,
                                enabled = interferenceWarningEnabledFlow?.value ?: true,
                            )

                            if ((!useRotationVector || isCustomBiasHeadingActive()) && hasGravity &&
                                SensorManager.getRotationMatrix(rotationMatrix, null, gravityReading, correctedGeomagnetic)
                            ) {
                                hasRotationMatrix = true
                                remapAndComputeAzimuth(event.timestamp)
                            } else {
                                val interferenceChanged = isInterferenceActive != lastEmittedInterference
                                val fieldChanged = lastEmittedFieldUt == null ||
                                    abs(filteredUt - (lastEmittedFieldUt ?: filteredUt)) >= MIN_FIELD_EMIT_DELTA_UT
                                if (interferenceChanged || fieldChanged) {
                                    emitCurrentState()
                                }
                            }
                        }
                    }
                } catch (err: Throwable) {
                    val detail = AppErrorReporter.recordError("CompassSensor", err)
                    if (lastEmittedHeading == null) {
                        trySend(CompassSensorStatus.Error(detail))
                    }
                }
            }

            override fun onAccuracyChanged(sensor: Sensor, accuracy: Int) {
                try {
                    if (sensor.type == Sensor.TYPE_ROTATION_VECTOR || sensor.type == Sensor.TYPE_MAGNETIC_FIELD) {
                        val mappedAccuracy = when (accuracy) {
                            SensorManager.SENSOR_STATUS_ACCURACY_HIGH -> SensorAccuracy.HIGH
                            SensorManager.SENSOR_STATUS_ACCURACY_MEDIUM -> SensorAccuracy.MEDIUM
                            SensorManager.SENSOR_STATUS_ACCURACY_LOW -> SensorAccuracy.LOW
                            else -> SensorAccuracy.UNRELIABLE
                        }
                        if (mappedAccuracy != currentAccuracy) {
                            currentAccuracy = mappedAccuracy
                            emitCurrentState()
                        }
                    }
                } catch (err: Throwable) {
                    AppErrorReporter.recordError("CompassAccuracy", err)
                }
            }
        }

        val registered = try {
            if (useRotationVector) {
                val rvOk = manager.registerListener(listener, rotationVectorSensor, SensorManager.SENSOR_DELAY_GAME)
                if (magnetometerSensor != null) {
                    runCatching {
                        manager.registerListener(listener, magnetometerSensor, SensorManager.SENSOR_DELAY_NORMAL)
                    }
                }
                if (gravitySensor != null) {
                    runCatching {
                        manager.registerListener(listener, gravitySensor, SensorManager.SENSOR_DELAY_UI)
                    }
                } else if (accelerometerSensor != null) {
                    runCatching {
                        manager.registerListener(listener, accelerometerSensor, SensorManager.SENSOR_DELAY_UI)
                    }
                }
                rvOk
            } else {
                val accOk = manager.registerListener(listener, accelerometerSensor, SensorManager.SENSOR_DELAY_GAME)
                val magOk = manager.registerListener(listener, magnetometerSensor, SensorManager.SENSOR_DELAY_GAME)
                if (gravitySensor != null) {
                    runCatching {
                        manager.registerListener(listener, gravitySensor, SensorManager.SENSOR_DELAY_UI)
                    }
                }
                accOk && magOk
            }
        } catch (err: Throwable) {
            AppErrorReporter.recordError("CompassSensorReg", err)
            false
        }

        if (!registered) {
            runCatching { manager.unregisterListener(listener) }
            trySend(CompassSensorStatus.Error("Unable to register orientation sensor listener."))
            close()
            return@callbackFlow
        }

        awaitClose {
            runCatching { manager.unregisterListener(listener) }
        }
    }

    private companion object {
        const val NS_PER_MS = 1_000_000L
        const val DEFAULT_STILL_ALPHA = 0.10f
        const val DEFAULT_SAMPLE_INTERVAL_MS = 20L
        const val MIN_UI_EMIT_INTERVAL_MS = 16L
        const val FIELD_LOW_PASS_ALPHA = 0.15f
        const val POSTURE_ACCEL_LOW_PASS_ALPHA = 0.15f
        const val PITCH_LOW_PASS_ALPHA = 0.20f
        const val MIN_HEADING_EMIT_DELTA_DEG = 0.3f
        const val MIN_FIELD_EMIT_DELTA_UT = 0.5f
        const val JITTER_WINDOW_SIZE = 12
        const val MAX_PLAUSIBLE_BIAS_UT = 200f
    }
}

/**
 * Reusable Compose hook (lifecycle-aware) that observes the shared device compass heading
 * and posture from [com.compass.app.core.heading.HeadingRepository]. Acquires a reference-counted
 * lease only while the lifecycle is at least [Lifecycle.State.STARTED] (screen visible) and
 * releases it automatically when backgrounded or navigated away.
 */
@Composable
fun rememberCompassHeading(
    smoothing: HeadingSmoothing = HeadingSmoothing.MEDIUM,
    verticalMode: VerticalMode = VerticalMode.AUTO,
    interferenceWarningEnabled: Boolean = true,
    interferenceSensitivity: InterferenceSensitivity = InterferenceSensitivity.NORMAL,
    sensorBias: SensorBias = SensorBias(),
    useCompassBias: Boolean = false,
): CompassHeadingState {
    val appContext = LocalContext.current.applicationContext
    val lifecycleOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    val headingRepository = remember(appContext) {
        com.compass.app.AppContainer.getInstance(appContext).headingRepository
    }

    androidx.compose.runtime.DisposableEffect(lifecycleOwner, headingRepository) {
        var lease: com.compass.app.core.heading.HeadingLease? = null
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> {
                    if (lease == null) {
                        lease = headingRepository.acquire()
                    }
                }
                Lifecycle.Event.ON_STOP -> {
                    lease?.close()
                    lease = null
                }
                else -> Unit
            }
        }
        if (lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) {
            lease = headingRepository.acquire()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            runCatching { lifecycleOwner.lifecycle.removeObserver(observer) }
            lease?.close()
            lease = null
        }
    }

    val sharedState = headingRepository.headingState.collectAsStateWithLifecycle(
        minActiveState = Lifecycle.State.STARTED,
    ).value
    val rawStatus = sharedState.sensorStatus
    val sensorStatus = if (rawStatus is CompassSensorStatus.Active) {
        val postureHeading = when (verticalMode) {
            VerticalMode.ALWAYS_VERTICAL -> rawStatus.uprightHeadingDegrees
            VerticalMode.ALWAYS_FLAT -> rawStatus.flatHeadingDegrees
            VerticalMode.AUTO -> rawStatus.headingDegrees
        }
        val posturePitch = when (verticalMode) {
            VerticalMode.ALWAYS_VERTICAL -> rawStatus.uprightPitchDegrees
            VerticalMode.ALWAYS_FLAT,
            VerticalMode.AUTO -> rawStatus.cameraPitchDegrees
        }
        rawStatus.copy(
            headingDegrees = postureHeading,
            cameraPitchDegrees = posturePitch,
            isMagneticInterference = if (interferenceWarningEnabled) rawStatus.isMagneticInterference else false,
        )
    } else {
        rawStatus
    }
    return CompassHeadingState(
        sensorStatus = sensorStatus,
        detectedPosture = sharedState.detectedPosture,
    )
}
