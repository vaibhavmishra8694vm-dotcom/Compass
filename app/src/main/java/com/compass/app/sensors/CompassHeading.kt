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
import com.compass.app.utils.DeclinationUtils.ExpectedGeomagneticField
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
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.atan2
import kotlin.math.sqrt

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
        compassCalibrationFlow: StateFlow<CompassCalibrationRecord>? = null,
        expectedFieldFlow: StateFlow<ExpectedGeomagneticField?>? = null,
        calibrationResetSignal: StateFlow<Int>? = null,
        nowMsProvider: () -> Long = System::currentTimeMillis,
        onDiagnosticsUpdated: ((HeadingDiagnosticsSnapshot) -> Unit)? = null,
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
        val gyroscopeSensor = runCatching { manager.getDefaultSensor(Sensor.TYPE_GYROSCOPE) }.getOrNull()

        val useRotationVector = rotationVectorSensor != null
        val useFallbackPair = !useRotationVector && accelerometerSensor != null && magnetometerSensor != null

        if (!useRotationVector && !useFallbackPair) {
            trySend(CompassSensorStatus.NoSensor)
            close()
            return@callbackFlow
        }

        trySend(CompassSensorStatus.WaitingForSensor)

        val stateLock = Any()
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
        var lastEmittedDisturbanceLevel: DisturbanceLevel? = null
        var lastEmittedFieldUt: Float? = null
        var lastHeadingEmitElapsedMs = 0L

        var smoothedFieldUt: Float? = null
        var lastFieldSampleElapsedMs: Long? = null
        var isInterferenceActive = false
        var rvAccuracy: SensorAccuracy? = null
        var magAccuracy: SensorAccuracy? = null
        var gravityAccuracy: SensorAccuracy? = null
        var accelAccuracy: SensorAccuracy? = null
        var currentAccuracy = SensorAccuracy.MEDIUM
        val interferenceDebouncer = InterferenceDebouncer()
        val disturbanceTracker = DisturbanceHysteresisTracker(
            enterPersistMs = CalibrationHygieneConstants.DISTURBANCE_ENTER_PERSIST_MS,
            clearPersistMs = CalibrationHygieneConstants.DISTURBANCE_CLEAR_PERSIST_MS,
            warmupGraceMs = CalibrationHygieneConstants.DISTURBANCE_WARMUP_GRACE_MS,
        )
        disturbanceTracker.reset(SystemClock.elapsedRealtime(), clearDisplayed = true, applyWarmup = true)
        var lastDisplayRotationForTimers: Int? = null
        val jitterWindow = FloatArray(JITTER_WINDOW_SIZE)
        var jitterCount = 0
        var jitterIndex = 0
        var latestJitterDeg = 0f

        val rotationVectorClamped = FloatArray(4)
        val rotationMatrix = FloatArray(9)
        val rvMatrixCompare = FloatArray(9)
        val accelMagMatrixCompare = FloatArray(9)
        val compareRemappedMatrix = FloatArray(9)
        val compareOrientationAngles = FloatArray(3)
        val primaryRemappedMatrix = FloatArray(9)
        val primaryOrientationAngles = FloatArray(3)
        val uprightRemappedMatrix = FloatArray(9)
        val uprightOrientationAngles = FloatArray(3)
        val flatRemappedMatrix = FloatArray(9)
        val flatOrientationAngles = FloatArray(3)
        val gravityReading = FloatArray(3)
        val geomagneticReading = FloatArray(3)
        val correctedGeomagnetic = FloatArray(3)
        val postureGravity = FloatArray(3)
        var hasPostureGravity = false
        var hasGravity = false
        var hasGeomagnetic = false
        var hasRotationMatrix = false
        var hasRvSample = false
        var latestUnremappedYawDeg: Float? = null
        var latestRemappedHeadingDeg: Float? = null
        var latestRvHeadingDeg: Float? = null
        var latestAccelMagHeadingDeg: Float? = null
        var latestRvVsAccelMagDeltaDeg: Float? = null
        var latestMeasuredDipDeg: Float? = null
        var latestMeasuredHorizUt: Float? = null
        var latestTiltFromHorizontalDeg: Float? = null
        var latestAngularSpeedRadPerSec: Float? = null
        var steadySinceElapsedMs: Long? = null
        var lastQuatForAngularSpeed: SkyQuaternion? = null
        var lastQuatTimestampNs: Long? = null
        var latestRawDisturbance = DisturbanceAssessment()
        var latestDisplayedDisturbance = DisturbanceAssessment()
        var latestHysteresis = DisturbanceHysteresisSnapshot()

        var lastEffectivePosture = resolveEffectivePosture(
            detectedPosture = _posture.value,
            verticalMode = verticalModeFlow?.value ?: VerticalMode.AUTO,
        )

        fun resolveValidatedCustomBias(): SensorBias? {
            if (useCompassBiasFlow?.value != true) return null
            val expectedUt = expectedFieldFlow?.value?.totalIntensityUt
            val calRecord = compassCalibrationFlow?.value
            if (calRecord != null) {
                return if (isCompassBiasValidForUse(calRecord, nowMsProvider(), expectedUt)) {
                    calRecord.bias
                } else {
                    null
                }
            }
            val legacyBias = sensorBiasFlow?.value ?: return null
            return if (legacyBias.isCalibrated &&
                legacyBias.magnitudeUt.isFinite() &&
                legacyBias.magnitudeUt < CalibrationHygieneConstants.MAX_PLAUSIBLE_BIAS_UT
            ) {
                legacyBias
            } else {
                null
            }
        }

        fun isCustomBiasHeadingActive(): Boolean =
            resolveValidatedCustomBias() != null &&
                magnetometerSensor != null &&
                (gravitySensor != null || accelerometerSensor != null)

        fun recomputeAccuracy(): SensorAccuracy {
            val activeGravityAcc = if (gravitySensor != null && hasGravity) gravityAccuracy else accelAccuracy
            return if (useRotationVector && !isCustomBiasHeadingActive()) {
                combineSensorAccuracies(rvAccuracy, magAccuracy, activeGravityAcc)
            } else {
                combineSensorAccuracies(magAccuracy, activeGravityAcc)
            }
        }

        fun resetHeadingFilters() {
            smoothedHeading = null
            smoothedUprightHeading = null
            smoothedFlatHeading = null
            smoothedCameraPitchDeg = 0f
            smoothedUprightPitchDeg = 0f
            lastHeadingTimestampNs = null
            uprightQuatSmoother.reset()
            jitterCount = 0
            jitterIndex = 0
            latestJitterDeg = 0f
        }

        fun applyMagnetometerBias(rawX: Float, rawY: Float, rawZ: Float) {
            val bias = resolveValidatedCustomBias()
            if (bias != null) {
                correctedGeomagnetic[0] = rawX - bias.xUt
                correctedGeomagnetic[1] = rawY - bias.yUt
                correctedGeomagnetic[2] = rawZ - bias.zUt
            } else {
                correctedGeomagnetic[0] = rawX
                correctedGeomagnetic[1] = rawY
                correctedGeomagnetic[2] = rawZ
            }
        }

        fun buildAccSummary(): String {
            val parts = buildList {
                rvAccuracy?.let { add("RV:$it") }
                magAccuracy?.let { add("Mag:$it") }
                (if (gravitySensor != null && hasGravity) gravityAccuracy else accelAccuracy)
                    ?.let { add("Grav/Acc:$it") }
            }
            return if (parts.isEmpty()) "Waiting" else parts.joinToString(" · ")
        }

        fun updateAngularSpeedSample(omegaRadPerSec: Float, nowElapsedMs: Long) {
            if (!omegaRadPerSec.isFinite() || omegaRadPerSec < 0f) return
            latestAngularSpeedRadPerSec = omegaRadPerSec
            if (omegaRadPerSec < CalibrationHygieneConstants.DISTURBANCE_MAX_STEADY_ANGULAR_SPEED_RAD_S) {
                if (steadySinceElapsedMs == null) {
                    steadySinceElapsedMs = nowElapsedMs
                }
            } else {
                steadySinceElapsedMs = null
            }
        }

        fun refreshDisturbanceAssessment(effectivePosture: PhonePosture, displayRotation: Int) {
            val nowElapsedMs = SystemClock.elapsedRealtime()
            val prevRot = lastDisplayRotationForTimers
            if (prevRot != null && prevRot != displayRotation) {
                disturbanceTracker.resetTimers()
            }
            lastDisplayRotationForTimers = displayRotation

            val expected = expectedFieldFlow?.value
            // Use TYPE_GRAVITY when present; otherwise use the low-pass filtered accelerometer vector.
            val gx = if (gravitySensor != null && hasGravity) gravityReading[0] else if (hasPostureGravity) postureGravity[0] else gravityReading[0]
            val gy = if (gravitySensor != null && hasGravity) gravityReading[1] else if (hasPostureGravity) postureGravity[1] else gravityReading[1]
            val gz = if (gravitySensor != null && hasGravity) gravityReading[2] else if (hasPostureGravity) postureGravity[2] else gravityReading[2]
            val hasFilteredGravity = (gravitySensor != null && hasGravity) || hasPostureGravity || hasGravity

            latestTiltFromHorizontalDeg = if (hasFilteredGravity) {
                computeTiltFromHorizontalDeg(gx, gy, gz)
            } else {
                null
            }

            val dipAndHoriz = if (hasFilteredGravity && hasGeomagnetic) {
                computeMeasuredDipAndHorizontalUt(
                    correctedGeomagnetic[0],
                    correctedGeomagnetic[1],
                    correctedGeomagnetic[2],
                    gx,
                    gy,
                    gz,
                )
            } else {
                null
            }
            latestMeasuredDipDeg = dipAndHoriz?.first
            latestMeasuredHorizUt = dipAndHoriz?.second

            if (hasFilteredGravity && hasGeomagnetic &&
                SensorManager.getRotationMatrix(accelMagMatrixCompare, null, floatArrayOf(gx, gy, gz), correctedGeomagnetic) &&
                accelMagMatrixCompare.all { it.isFinite() }
            ) {
                latestAccelMagHeadingDeg = computeHeadingAndPitchFromRotationMatrix(
                    rotationMatrix = accelMagMatrixCompare,
                    posture = effectivePosture,
                    displayRotation = displayRotation,
                    remappedBuffer = compareRemappedMatrix,
                    orientationBuffer = compareOrientationAngles,
                ).first
            }

            if (useRotationVector && hasRvSample) {
                latestRvHeadingDeg = computeHeadingAndPitchFromRotationMatrix(
                    rotationMatrix = rvMatrixCompare,
                    posture = effectivePosture,
                    displayRotation = displayRotation,
                    remappedBuffer = compareRemappedMatrix,
                    orientationBuffer = compareOrientationAngles,
                ).first
            }

            latestRvVsAccelMagDeltaDeg = if (latestRvHeadingDeg != null && latestAccelMagHeadingDeg != null) {
                abs(DirectionUtils.shortestAngleDelta(latestRvHeadingDeg ?: 0f, latestAccelMagHeadingDeg ?: 0f))
            } else {
                null
            }

            val steadyDurationMs = steadySinceElapsedMs?.let { (nowElapsedMs - it).coerceAtLeast(0L) } ?: 0L
            latestRawDisturbance = evaluateMagneticDisturbance(
                measuredTotalUt = smoothedFieldUt,
                measuredDipDeg = latestMeasuredDipDeg,
                expectedField = expected,
                rvVsAccelMagDeltaDeg = latestRvVsAccelMagDeltaDeg,
                angularSpeedRadPerSec = latestAngularSpeedRadPerSec,
                tiltFromHorizontalDeg = latestTiltFromHorizontalDeg,
                steadyDurationMs = steadyDurationMs,
                rvHeadingDeg = latestRvHeadingDeg,
                accelMagHeadingDeg = latestAccelMagHeadingDeg,
            )
            latestHysteresis = disturbanceTracker.update(
                rawLevel = latestRawDisturbance.level,
                nowMs = nowElapsedMs,
            )
            val displayedLevel = latestHysteresis.displayedLevel
            latestDisplayedDisturbance = latestRawDisturbance.copy(
                level = displayedLevel,
                message = if (displayedLevel == DisturbanceLevel.STRONG) {
                    CalibrationHygieneConstants.DISTURBANCE_WARNING_TEXT
                } else {
                    null
                },
            )
        }

        fun emitCurrentState(
            headingOverride: Float? = null,
            updateHeadingThrottle: Boolean = false,
        ) {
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
            lastEmittedDisturbanceLevel = latestDisplayedDisturbance.level
            lastEmittedFieldUt = smoothedFieldUt
            if (updateHeadingThrottle) {
                lastHeadingEmitElapsedMs = SystemClock.elapsedRealtime()
            }
            val uncertaintyDeg = estimateHeadingUncertaintyDeg(
                accuracy = currentAccuracy,
                isMagneticInterference = isInterferenceActive,
                fieldMagnitudeUt = smoothedFieldUt,
                headingJitterDeg = latestJitterDeg,
                sensitivity = interferenceSensitivityFlow?.value ?: InterferenceSensitivity.NORMAL,
                isDisturbed = latestDisplayedDisturbance.isDisturbed,
                disturbanceLevel = latestDisplayedDisturbance.level,
            )
            onDiagnosticsUpdated?.let { publishDiag ->
                val expected = expectedFieldFlow?.value
                val rawMagTotal = if (hasGeomagnetic) {
                    computeFieldMagnitudeUt(geomagneticReading[0], geomagneticReading[1], geomagneticReading[2])
                } else {
                    null
                }
                val corrMagTotal = if (hasGeomagnetic) {
                    computeFieldMagnitudeUt(correctedGeomagnetic[0], correctedGeomagnetic[1], correctedGeomagnetic[2])
                } else {
                    null
                }
                val fieldDeltaPct = latestRawDisturbance.fieldDeltaRatio?.times(100f)
                val sourceLabel = when {
                    isCustomBiasHeadingActive() -> "Custom Bias Accel+Mag"
                    useRotationVector -> rotationVectorSensor?.name ?: "Rotation Vector"
                    else -> "Accel + Magnetometer"
                }
                publishDiag(
                    HeadingDiagnosticsSnapshot(
                        rawMagXUt = if (hasGeomagnetic) geomagneticReading[0] else null,
                        rawMagYUt = if (hasGeomagnetic) geomagneticReading[1] else null,
                        rawMagZUt = if (hasGeomagnetic) geomagneticReading[2] else null,
                        rawMagTotalUt = rawMagTotal,
                        correctedMagXUt = if (hasGeomagnetic) correctedGeomagnetic[0] else null,
                        correctedMagYUt = if (hasGeomagnetic) correctedGeomagnetic[1] else null,
                        correctedMagZUt = if (hasGeomagnetic) correctedGeomagnetic[2] else null,
                        correctedMagTotalUt = corrMagTotal,
                        measuredHorizontalUt = latestMeasuredHorizUt,
                        measuredDipDeg = latestMeasuredDipDeg,
                        expectedTotalUt = expected?.totalIntensityUt,
                        expectedHorizontalUt = expected?.horizontalStrengthUt,
                        expectedDipDeg = expected?.inclinationDipDeg,
                        expectedDeclinationDeg = expected?.declinationDeg,
                        fieldDeltaPercent = fieldDeltaPct,
                        dipDeltaDeg = latestRawDisturbance.dipDeltaDeg,
                        rawUnremappedYawDeg = latestUnremappedYawDeg,
                        remappedHeadingDeg = latestRemappedHeadingDeg,
                        tiltCompensatedAccelMagDeg = latestAccelMagHeadingDeg,
                        rotationVectorHeadingDeg = latestRvHeadingDeg,
                        rvVsAccelMagDeltaDeg = latestRvVsAccelMagDeltaDeg,
                        smoothedMagneticHeadingDeg = heading,
                        displayedHeadingDeg = heading,
                        activeOrientationSource = sourceLabel,
                        sensorAccuraciesSummary = buildAccSummary(),
                        displayRotation = currentSkyDisplayRotation,
                        detectedPosture = _posture.value,
                        effectivePosture = lastEffectivePosture,
                        customBiasActive = isCustomBiasHeadingActive(),
                        disturbance = latestDisplayedDisturbance,
                        rawDisturbance = latestRawDisturbance,
                        hysteresis = latestHysteresis,
                        headingUncertaintyDeg = uncertaintyDeg,
                        updatedAtMillis = nowMsProvider(),
                    ),
                )
            }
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
                    isDisturbed = latestDisplayedDisturbance.isDisturbed,
                    disturbanceLevel = latestDisplayedDisturbance.level,
                    disturbanceMessage = latestDisplayedDisturbance.message,
                    rvVsAccelMagDeltaDeg = latestRvVsAccelMagDeltaDeg,
                ),
            )
        }

        fun currentEffectivePosture(): PhonePosture = resolveEffectivePosture(
            detectedPosture = _posture.value,
            verticalMode = verticalModeFlow?.value ?: VerticalMode.AUTO,
        )

        fun emitHeadingDegrees(
            effectivePosture: PhonePosture,
            rawDegrees: Float,
            rawUprightDegrees: Float,
            rawFlatDegrees: Float,
            deltaTimeMs: Long,
            forceEmit: Boolean,
        ) {
            if (!rawDegrees.isFinite()) return

            jitterWindow[jitterIndex] = rawDegrees
            jitterIndex = (jitterIndex + 1) % JITTER_WINDOW_SIZE
            if (jitterCount < JITTER_WINDOW_SIZE) jitterCount++
            latestJitterDeg = computeCircularJitterDeg(jitterWindow, jitterCount)

            val stillAlpha = stillAlphaFlow?.value ?: DEFAULT_STILL_ALPHA
            val nextFlatHeading = if (rawFlatDegrees.isFinite()) {
                DirectionUtils.applyAdaptiveCircularFilter(
                    previous = smoothedFlatHeading,
                    target = rawFlatDegrees,
                    stillAlpha = stillAlpha,
                    deltaTimeMs = deltaTimeMs,
                )
            } else {
                smoothedFlatHeading
            }
            smoothedFlatHeading = nextFlatHeading

            val nextUprightHeading = if (rawUprightDegrees.isFinite()) {
                DirectionUtils.applyAdaptiveCircularFilter(
                    previous = smoothedUprightHeading,
                    target = rawUprightDegrees,
                    stillAlpha = stillAlpha,
                    deltaTimeMs = deltaTimeMs,
                )
            } else {
                smoothedUprightHeading
            }
            smoothedUprightHeading = nextUprightHeading

            val updatedHeading = when (effectivePosture) {
                PhonePosture.UPRIGHT -> nextUprightHeading
                PhonePosture.FLAT -> nextFlatHeading
            } ?: DirectionUtils.applyAdaptiveCircularFilter(
                previous = smoothedHeading,
                target = rawDegrees,
                stillAlpha = stillAlpha,
                deltaTimeMs = deltaTimeMs,
            )
            smoothedHeading = updatedHeading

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
                latestDisplayedDisturbance.level != lastEmittedDisturbanceLevel ||
                currentAccuracy != lastEmittedAccuracy
            val nowElapsedMs = SystemClock.elapsedRealtime()
            val frameReady = (nowElapsedMs - lastHeadingEmitElapsedMs) >= MIN_UI_EMIT_INTERVAL_MS
            if (forceEmit ||
                prevEmitted == null ||
                metadataChanged ||
                (frameReady && significantMotion)
            ) {
                emitCurrentState(
                    headingOverride = updatedHeading,
                    updateHeadingThrottle = true,
                )
            }
        }

        fun resolveHeadingSmoothing(stillAlpha: Float): HeadingSmoothing = when {
            stillAlpha >= HeadingSmoothing.LOW.stillAlpha - 0.01f -> HeadingSmoothing.LOW
            stillAlpha <= HeadingSmoothing.HIGH.stillAlpha + 0.01f -> HeadingSmoothing.HIGH
            else -> HeadingSmoothing.MEDIUM
        }

        fun remapAndComputeAzimuth(eventTimestampNs: Long, forceEmit: Boolean = false) {
            val effectivePosture = currentEffectivePosture()
            val postureChanged = effectivePosture != lastEffectivePosture
            val wasFirstSample = lastHeadingTimestampNs == null
            if (postureChanged) {
                lastEffectivePosture = effectivePosture
                resetHeadingFilters()
            }

            val deltaTimeMs = lastHeadingTimestampNs?.let { prevNs ->
                ((eventTimestampNs - prevNs) / NS_PER_MS).coerceAtLeast(1L)
            } ?: DEFAULT_SAMPLE_INTERVAL_MS
            lastHeadingTimestampNs = eventTimestampNs

            val displayRotation = runCatching {
                displayManager?.getDisplay(Display.DEFAULT_DISPLAY)?.rotation
            }.getOrNull() ?: Surface.ROTATION_0
            val skyRot = androidDisplayRotationToSky(displayRotation)
            currentSkyDisplayRotation = skyRot

            val (rawHeadingDegrees, rawCameraPitchDeg) = computeHeadingAndPitchFromRotationMatrix(
                rotationMatrix = rotationMatrix,
                posture = effectivePosture,
                displayRotation = displayRotation,
                remappedBuffer = primaryRemappedMatrix,
                orientationBuffer = primaryOrientationAngles,
            )
            latestUnremappedYawDeg = computeUnremappedYawDeg(rotationMatrix)
            latestRemappedHeadingDeg = rawHeadingDegrees
            refreshDisturbanceAssessment(effectivePosture = effectivePosture, displayRotation = displayRotation)

            val (rawUprightHeading, rawUprightPitchFallback) = if (effectivePosture == PhonePosture.UPRIGHT) {
                rawHeadingDegrees to rawCameraPitchDeg
            } else {
                computeHeadingAndPitchFromRotationMatrix(
                    rotationMatrix = rotationMatrix,
                    posture = PhonePosture.UPRIGHT,
                    displayRotation = displayRotation,
                    remappedBuffer = uprightRemappedMatrix,
                    orientationBuffer = uprightOrientationAngles,
                )
            }
            val rawFlatHeading = if (effectivePosture == PhonePosture.FLAT) {
                rawHeadingDegrees
            } else {
                computeHeadingAndPitchFromRotationMatrix(
                    rotationMatrix = rotationMatrix,
                    posture = PhonePosture.FLAT,
                    displayRotation = displayRotation,
                    remappedBuffer = flatRemappedMatrix,
                    orientationBuffer = flatOrientationAngles,
                ).first
            }

            val stillAlpha = stillAlphaFlow?.value ?: DEFAULT_STILL_ALPHA
            val smoothedQuat = uprightQuatSmoother.update(
                target = SkyQuaternion.fromRotationMatrix(rotationMatrix),
                smoothing = resolveHeadingSmoothing(stillAlpha),
                deltaTimeMs = deltaTimeMs,
            )
            smoothedUprightQuat = smoothedQuat
            val uprightBasis = smoothedQuat.toCameraBasisEnu(skyRot)
            val exactPitchDeg = uprightBasis.forward.elevationDeg().toFloat()
            val exactRollDeg = Math.toDegrees(atan2(-uprightBasis.right.u, uprightBasis.up.u)).toFloat()

            val pitchAlpha = (deltaTimeMs.toFloat() / (80f + deltaTimeMs.toFloat())).coerceIn(0.05f, 1f)
            if (rawCameraPitchDeg.isFinite()) {
                smoothedCameraPitchDeg = if (wasFirstSample || postureChanged) {
                    rawCameraPitchDeg.coerceIn(-MAX_CAMERA_PITCH_DEG, MAX_CAMERA_PITCH_DEG)
                } else {
                    (smoothedCameraPitchDeg + pitchAlpha * (rawCameraPitchDeg - smoothedCameraPitchDeg))
                        .coerceIn(-MAX_CAMERA_PITCH_DEG, MAX_CAMERA_PITCH_DEG)
                }
            }
            if (exactPitchDeg.isFinite()) {
                smoothedUprightPitchDeg = exactPitchDeg.coerceIn(-MAX_CAMERA_PITCH_DEG, MAX_CAMERA_PITCH_DEG)
            } else if (rawUprightPitchFallback.isFinite()) {
                smoothedUprightPitchDeg = if (wasFirstSample || postureChanged) {
                    rawUprightPitchFallback.coerceIn(-MAX_CAMERA_PITCH_DEG, MAX_CAMERA_PITCH_DEG)
                } else {
                    (smoothedUprightPitchDeg + pitchAlpha * (rawUprightPitchFallback - smoothedUprightPitchDeg))
                        .coerceIn(-MAX_CAMERA_PITCH_DEG, MAX_CAMERA_PITCH_DEG)
                }
            }
            if (exactRollDeg.isFinite()) {
                smoothedCameraRollDeg = exactRollDeg.coerceIn(-180f, 180f)
            }

            emitHeadingDegrees(
                effectivePosture = effectivePosture,
                rawDegrees = rawHeadingDegrees,
                rawUprightDegrees = rawUprightHeading,
                rawFlatDegrees = rawFlatHeading,
                deltaTimeMs = deltaTimeMs,
                forceEmit = forceEmit || postureChanged,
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
                    remapAndComputeAzimuth(eventTimestampNs, forceEmit = true)
                }
            }
        }

        fun updateMagneticDiagnosticsFromGeomagnetic(nowMs: Long): Float? {
            val rawUt = computeFieldMagnitudeUt(
                correctedGeomagnetic[0],
                correctedGeomagnetic[1],
                correctedGeomagnetic[2],
            )
            if (!rawUt.isFinite()) return null
            val dtMs = lastFieldSampleElapsedMs?.let { (nowMs - it).coerceAtLeast(1L) } ?: 200L
            lastFieldSampleElapsedMs = nowMs
            val filteredUt = smoothFieldMagnitudeUt(
                previousUt = smoothedFieldUt,
                sampleUt = rawUt,
                deltaTimeMs = dtMs,
                tauMs = CalibrationHygieneConstants.DISTURBANCE_FIELD_SMOOTH_TAU_MS,
            )
            if (!filteredUt.isFinite()) return null
            smoothedFieldUt = filteredUt
            isInterferenceActive = interferenceDebouncer.update(
                magnitudeUt = filteredUt,
                nowMs = nowMs,
                sensitivity = interferenceSensitivityFlow?.value ?: InterferenceSensitivity.NORMAL,
                enabled = interferenceWarningEnabledFlow?.value ?: true,
            )
            return filteredUt
        }

        verticalModeFlow?.let { modeFlow ->
            launch {
                var lastSeenMode = modeFlow.value
                modeFlow.collect { mode ->
                    if (mode != lastSeenMode) {
                        lastSeenMode = mode
                        synchronized(stateLock) {
                            lastEffectivePosture = resolveEffectivePosture(_posture.value, mode)
                            resetHeadingFilters()
                            if (hasRotationMatrix) {
                                remapAndComputeAzimuth(SystemClock.elapsedRealtimeNanos(), forceEmit = true)
                            }
                        }
                    }
                }
            }
        }

        fun onBiasConfigChanged() {
            synchronized(stateLock) {
                smoothedFieldUt = null
                lastFieldSampleElapsedMs = null
                interferenceDebouncer.reset()
                disturbanceTracker.reset(SystemClock.elapsedRealtime(), clearDisplayed = true, applyWarmup = true)
                resetHeadingFilters()
                currentAccuracy = recomputeAccuracy()
                if (hasGeomagnetic) {
                    applyMagnetometerBias(geomagneticReading[0], geomagneticReading[1], geomagneticReading[2])
                    updateMagneticDiagnosticsFromGeomagnetic(SystemClock.elapsedRealtime())
                    if (hasGravity && (!useRotationVector || isCustomBiasHeadingActive()) &&
                        SensorManager.getRotationMatrix(rotationMatrix, null, gravityReading, correctedGeomagnetic) &&
                        rotationMatrix.all { it.isFinite() }
                    ) {
                        hasRotationMatrix = true
                        remapAndComputeAzimuth(SystemClock.elapsedRealtimeNanos(), forceEmit = true)
                    } else if (hasRotationMatrix) {
                        remapAndComputeAzimuth(SystemClock.elapsedRealtimeNanos(), forceEmit = true)
                    } else {
                        emitCurrentState()
                    }
                } else if (hasRotationMatrix) {
                    remapAndComputeAzimuth(SystemClock.elapsedRealtimeNanos(), forceEmit = true)
                }
            }
        }

        useCompassBiasFlow?.let { flow ->
            launch {
                var lastSeen = flow.value
                flow.collect { enabled ->
                    if (enabled != lastSeen) {
                        lastSeen = enabled
                        onBiasConfigChanged()
                    }
                }
            }
        }

        sensorBiasFlow?.let { flow ->
            launch {
                var lastSeen = flow.value
                flow.collect { bias ->
                    if (bias != lastSeen) {
                        lastSeen = bias
                        if (useCompassBiasFlow?.value == true) {
                            onBiasConfigChanged()
                        }
                    }
                }
            }
        }

        compassCalibrationFlow?.let { flow ->
            launch {
                var lastSeen = flow.value
                flow.collect { record ->
                    if (record != lastSeen) {
                        lastSeen = record
                        if (useCompassBiasFlow?.value == true) {
                            onBiasConfigChanged()
                        }
                    }
                }
            }
        }

        calibrationResetSignal?.let { signalFlow ->
            launch {
                var lastSeen = signalFlow.value
                signalFlow.collect { signal ->
                    if (signal != lastSeen) {
                        lastSeen = signal
                        synchronized(stateLock) {
                            disturbanceTracker.reset(
                                nowMs = SystemClock.elapsedRealtime(),
                                clearDisplayed = true,
                                applyWarmup = true,
                            )
                            latestDisplayedDisturbance = latestRawDisturbance.copy(
                                level = DisturbanceLevel.NONE,
                                message = null,
                            )
                            emitCurrentState(updateHeadingThrottle = false)
                        }
                    }
                }
            }
        }

        expectedFieldFlow?.let { flow ->
            launch {
                var lastSeen = flow.value
                flow.collect { nextExpected ->
                    if (nextExpected != lastSeen) {
                        lastSeen = nextExpected
                        synchronized(stateLock) {
                            if (hasGeomagnetic) {
                                val displayRot = runCatching {
                                    displayManager?.getDisplay(Display.DEFAULT_DISPLAY)?.rotation
                                }.getOrNull() ?: Surface.ROTATION_0
                                val effPosture = currentEffectivePosture()
                                refreshDisturbanceAssessment(effPosture, displayRot)
                                emitCurrentState(updateHeadingThrottle = false)
                            }
                        }
                    }
                }
            }
        }

        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                try {
                    val values = event.values
                    if (values == null || values.size < 3) return
                    synchronized(stateLock) {
                        when (event.sensor.type) {
                            Sensor.TYPE_ROTATION_VECTOR -> {
                                val checkCount = minOf(values.size, 4)
                                for (i in 0 until checkCount) {
                                    if (!values[i].isFinite()) return
                                }
                                if (values.size > 4) {
                                    System.arraycopy(values, 0, rotationVectorClamped, 0, 4)
                                    SensorManager.getRotationMatrixFromVector(rvMatrixCompare, rotationVectorClamped)
                                } else {
                                    SensorManager.getRotationMatrixFromVector(rvMatrixCompare, values)
                                }
                                if (!rvMatrixCompare.all { it.isFinite() }) return
                                hasRvSample = true
                                if (gyroscopeSensor == null) {
                                    val currQuat = SkyQuaternion.fromRotationMatrix(rvMatrixCompare)
                                    val prevQuat = lastQuatForAngularSpeed
                                    val prevNs = lastQuatTimestampNs
                                    if (prevQuat != null && prevNs != null && event.timestamp > prevNs) {
                                        val dot = abs(
                                            prevQuat.x * currQuat.x +
                                                prevQuat.y * currQuat.y +
                                                prevQuat.z * currQuat.z +
                                                prevQuat.w * currQuat.w,
                                        ).coerceIn(0.0, 1.0)
                                        val angleRad = 2.0 * acos(dot)
                                        val dtSec = ((event.timestamp - prevNs) / 1_000_000_000.0).coerceAtLeast(0.001)
                                        val omega = (angleRad / dtSec).toFloat()
                                        if (omega.isFinite()) {
                                            updateAngularSpeedSample(omega, SystemClock.elapsedRealtime())
                                        }
                                    }
                                    lastQuatForAngularSpeed = currQuat
                                    lastQuatTimestampNs = event.timestamp
                                }
                                if (isCustomBiasHeadingActive()) return
                                System.arraycopy(rvMatrixCompare, 0, rotationMatrix, 0, 9)
                                hasRotationMatrix = true
                                remapAndComputeAzimuth(event.timestamp)
                            }
                            Sensor.TYPE_GYROSCOPE -> {
                                if (!values[0].isFinite() || !values[1].isFinite() || !values[2].isFinite()) return
                                val omega = sqrt(
                                    values[0] * values[0] +
                                        values[1] * values[1] +
                                        values[2] * values[2],
                                )
                                updateAngularSpeedSample(omega, SystemClock.elapsedRealtime())
                            }
                            Sensor.TYPE_GRAVITY -> {
                                if (!values[0].isFinite() || !values[1].isFinite() || !values[2].isFinite()) return
                                System.arraycopy(values, 0, gravityReading, 0, 3)
                                hasGravity = true
                                currentAccuracy = recomputeAccuracy()
                                updatePostureFromGravity(
                                    gx = values[0],
                                    gy = values[1],
                                    gz = values[2],
                                    eventTimestampNs = event.timestamp,
                                )
                                if (isCustomBiasHeadingActive() && hasGeomagnetic &&
                                    SensorManager.getRotationMatrix(rotationMatrix, null, gravityReading, correctedGeomagnetic) &&
                                    rotationMatrix.all { it.isFinite() }
                                ) {
                                    hasRotationMatrix = true
                                    remapAndComputeAzimuth(event.timestamp)
                                }
                            }
                            Sensor.TYPE_ACCELEROMETER -> {
                                if (!values[0].isFinite() || !values[1].isFinite() || !values[2].isFinite()) return
                                if (gravitySensor == null) {
                                    if (!hasPostureGravity) {
                                        System.arraycopy(values, 0, postureGravity, 0, 3)
                                        hasPostureGravity = true
                                    } else {
                                        postureGravity[0] += POSTURE_ACCEL_LOW_PASS_ALPHA * (values[0] - postureGravity[0])
                                        postureGravity[1] += POSTURE_ACCEL_LOW_PASS_ALPHA * (values[1] - postureGravity[1])
                                        postureGravity[2] += POSTURE_ACCEL_LOW_PASS_ALPHA * (values[2] - postureGravity[2])
                                    }
                                    System.arraycopy(postureGravity, 0, gravityReading, 0, 3)
                                    hasGravity = true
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
                                currentAccuracy = recomputeAccuracy()

                                if ((!useRotationVector || isCustomBiasHeadingActive()) && hasGeomagnetic &&
                                    SensorManager.getRotationMatrix(rotationMatrix, null, gravityReading, correctedGeomagnetic) &&
                                    rotationMatrix.all { it.isFinite() }
                                ) {
                                    hasRotationMatrix = true
                                    remapAndComputeAzimuth(event.timestamp)
                                }
                            }
                            Sensor.TYPE_MAGNETIC_FIELD -> {
                                if (!values[0].isFinite() || !values[1].isFinite() || !values[2].isFinite()) return
                                System.arraycopy(values, 0, geomagneticReading, 0, 3)
                                applyMagnetometerBias(values[0], values[1], values[2])
                                hasGeomagnetic = true

                                val filteredUt = updateMagneticDiagnosticsFromGeomagnetic(SystemClock.elapsedRealtime())
                                    ?: return

                                if ((!useRotationVector || isCustomBiasHeadingActive()) && hasGravity &&
                                    SensorManager.getRotationMatrix(rotationMatrix, null, gravityReading, correctedGeomagnetic) &&
                                    rotationMatrix.all { it.isFinite() }
                                ) {
                                    hasRotationMatrix = true
                                    remapAndComputeAzimuth(event.timestamp)
                                } else {
                                    val prevLevel = latestDisplayedDisturbance.level
                                    val prevRawLevel = latestRawDisturbance.level
                                    val displayRot = runCatching {
                                        displayManager?.getDisplay(Display.DEFAULT_DISPLAY)?.rotation
                                    }.getOrNull() ?: Surface.ROTATION_0
                                    refreshDisturbanceAssessment(currentEffectivePosture(), displayRot)
                                    val interferenceChanged = isInterferenceActive != lastEmittedInterference
                                    val disturbanceChanged = latestDisplayedDisturbance.level != prevLevel ||
                                        latestRawDisturbance.level != prevRawLevel
                                    val fieldChanged = lastEmittedFieldUt == null ||
                                        abs(filteredUt - (lastEmittedFieldUt ?: filteredUt)) >= MIN_FIELD_EMIT_DELTA_UT
                                    if (interferenceChanged || disturbanceChanged || fieldChanged) {
                                        emitCurrentState(updateHeadingThrottle = false)
                                    }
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
                    val mappedAccuracy = when (accuracy) {
                        SensorManager.SENSOR_STATUS_ACCURACY_HIGH -> SensorAccuracy.HIGH
                        SensorManager.SENSOR_STATUS_ACCURACY_MEDIUM -> SensorAccuracy.MEDIUM
                        SensorManager.SENSOR_STATUS_ACCURACY_LOW -> SensorAccuracy.LOW
                        else -> SensorAccuracy.UNRELIABLE
                    }
                    synchronized(stateLock) {
                        when (sensor.type) {
                            Sensor.TYPE_ROTATION_VECTOR -> rvAccuracy = mappedAccuracy
                            Sensor.TYPE_MAGNETIC_FIELD -> magAccuracy = mappedAccuracy
                            Sensor.TYPE_GRAVITY -> gravityAccuracy = mappedAccuracy
                            Sensor.TYPE_ACCELEROMETER -> accelAccuracy = mappedAccuracy
                            else -> return
                        }
                        val nextAccuracy = recomputeAccuracy()
                        if (nextAccuracy != currentAccuracy) {
                            currentAccuracy = nextAccuracy
                            disturbanceTracker.resetTimers()
                            emitCurrentState(updateHeadingThrottle = false)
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
                    val magDelay = if (isCustomBiasHeadingActive()) {
                        SensorManager.SENSOR_DELAY_GAME
                    } else {
                        SensorManager.SENSOR_DELAY_NORMAL
                    }
                    runCatching {
                        manager.registerListener(listener, magnetometerSensor, magDelay)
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
                if (gyroscopeSensor != null) {
                    runCatching {
                        manager.registerListener(listener, gyroscopeSensor, SensorManager.SENSOR_DELAY_UI)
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
                if (gyroscopeSensor != null) {
                    runCatching {
                        manager.registerListener(listener, gyroscopeSensor, SensorManager.SENSOR_DELAY_UI)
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

        // Also upgrade/downgrade magnetometer rate dynamically when custom-bias mode toggles.
        var lastMagFast = isCustomBiasHeadingActive()
        fun syncMagnetometerRate() {
            if (!useRotationVector || magnetometerSensor == null) return
            val wantFast = isCustomBiasHeadingActive()
            if (wantFast != lastMagFast) {
                lastMagFast = wantFast
                runCatching {
                    manager.unregisterListener(listener, magnetometerSensor)
                    manager.registerListener(
                        listener,
                        magnetometerSensor,
                        if (wantFast) SensorManager.SENSOR_DELAY_GAME else SensorManager.SENSOR_DELAY_NORMAL,
                    )
                }
            }
        }
        useCompassBiasFlow?.let { flow ->
            launch {
                flow.collect { synchronized(stateLock) { syncMagnetometerRate() } }
            }
        }
        compassCalibrationFlow?.let { flow ->
            launch {
                flow.collect { synchronized(stateLock) { syncMagnetometerRate() } }
            }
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
    val sensorStatus = projectSensorStatusForVerticalMode(
        rawStatus = rawStatus,
        verticalMode = verticalMode,
        interferenceWarningEnabled = interferenceWarningEnabled,
    )
    return CompassHeadingState(
        sensorStatus = sensorStatus,
        detectedPosture = sharedState.detectedPosture,
    )
}
