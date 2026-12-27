package com.compass.app.sensors

import androidx.compose.runtime.Immutable
import com.compass.app.utils.DeclinationUtils.ExpectedGeomagneticField
import com.compass.app.utils.DirectionUtils
import com.compass.app.utils.SensorBias
import com.compass.app.utils.SkyDisplayRotation
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * Calibration hygiene bounds, magnetic disturbance detection, and diagnostic telemetry models.
 */
object CalibrationHygieneConstants {
    const val COMPASS_BIAS_MAX_AGE_MS: Long = 30L * 86_400_000L
    const val AR_ALIGNMENT_MAX_AGE_MS: Long = 24L * 3_600_000L
    const val AR_ALIGNMENT_MAX_ABS_DEG: Float = 15f
    const val MAX_COMPASS_FIT_RMS_UT: Float = 1.5f
    const val EXPECTED_FIELD_TOLERANCE_RATIO: Float = 0.15f
    const val MAX_PLAUSIBLE_BIAS_UT: Float = 200f

    // Disturbance detection rules
    const val DISTURBANCE_FIELD_DIFF_RATIO: Float = 0.35f
    const val DISTURBANCE_FIELD_STRONG_DIFF_RATIO: Float = 0.50f
    const val DISTURBANCE_MIN_FIELD_UT: Float = 20f
    const val DISTURBANCE_MAX_FIELD_UT: Float = 80f
    const val DISTURBANCE_FIELD_SMOOTH_TAU_MS: Float = 1_000f

    const val DISTURBANCE_DIP_THRESHOLD_DEG: Float = 20f
    const val DISTURBANCE_METHOD_THRESHOLD_DEG: Float = 15f
    const val DISTURBANCE_MAX_STEADY_ANGULAR_SPEED_RAD_S: Float = 0.3f
    const val DISTURBANCE_METHOD_MIN_STEADY_MS: Long = 1_000L
    const val DISTURBANCE_MAX_TILT_DEG: Float = 60f

    // Hysteresis, warmup, and banner dismissal
    const val DISTURBANCE_ENTER_PERSIST_MS: Long = 3_000L
    const val DISTURBANCE_CLEAR_PERSIST_MS: Long = 5_000L
    const val DISTURBANCE_WARMUP_GRACE_MS: Long = 3_000L
    const val DISTURBANCE_BANNER_DISMISS_MS: Long = 10L * 60_000L

    const val DISTURBANCE_WARNING_TEXT: String =
        "Heading may be unreliable here. Move away from metal or recalibrate."
}

/**
 * Severity level for magnetic disturbance detection.
 */
enum class DisturbanceLevel {
    NONE,
    MILD,
    STRONG,
}

/**
 * Dedicated Compass hard-iron bias calibration stored independently of Metal Detector bias.
 */
@Immutable
data class CompassCalibrationRecord(
    val bias: SensorBias = SensorBias(),
    val calibratedAtMillis: Long = 0L,
    val fitRmsUt: Float = 0f,
    val fittedRadiusUt: Float = 0f,
    val expectedFieldUt: Float? = null,
) {
    val isCalibrated: Boolean
        get() = bias.isCalibrated && calibratedAtMillis > 0L

    fun isExpired(nowMillis: Long): Boolean =
        calibratedAtMillis <= 0L || (nowMillis - calibratedAtMillis) > CalibrationHygieneConstants.COMPASS_BIAS_MAX_AGE_MS

    fun matchesExpectedField(expectedUt: Float?): Boolean {
        val referenceUt = expectedUt ?: expectedFieldUt ?: return true
        if (!referenceUt.isFinite() || referenceUt <= 0f) return true
        if (!fittedRadiusUt.isFinite() || fittedRadiusUt <= 0f) return true
        val relError = abs(fittedRadiusUt - referenceUt) / referenceUt
        return relError <= CalibrationHygieneConstants.EXPECTED_FIELD_TOLERANCE_RATIO
    }

    fun hasAcceptableFitQuality(): Boolean =
        fitRmsUt.isFinite() && fitRmsUt >= 0f && fitRmsUt < CalibrationHygieneConstants.MAX_COMPASS_FIT_RMS_UT
}

/**
 * Isolated AR / Sky alignment trim offset (±15° clamp, 24-hour expiry).
 * Opting into [applyToWholeCompass] forwards this offset into [HeadingRepository];
 * by default it stays local to AR / Sky visual alignment.
 */
@Immutable
data class ArAlignmentRecord(
    val offsetDeg: Float = 0f,
    val updatedAtMillis: Long = 0L,
    val applyToWholeCompass: Boolean = false,
) {
    val hasOffset: Boolean
        get() = updatedAtMillis > 0L && offsetDeg.isFinite() && abs(offsetDeg) >= 0.05f

    fun isExpired(nowMillis: Long): Boolean =
        updatedAtMillis <= 0L || (nowMillis - updatedAtMillis) > CalibrationHygieneConstants.AR_ALIGNMENT_MAX_AGE_MS
}

@Immutable
data class LevelCalibrationRecord(
    val pitchOffsetDeg: Float = 0f,
    val rollOffsetDeg: Float = 0f,
    val calibratedAtMillis: Long = 0L,
) {
    val isCalibrated: Boolean
        get() = calibratedAtMillis > 0L || abs(pitchOffsetDeg) > 0.01f || abs(rollOffsetDeg) > 0.01f
}

@Immutable
data class DisturbanceAssessment(
    val level: DisturbanceLevel = DisturbanceLevel.NONE,
    val fieldAnomaly: Boolean = false,
    val fieldSevereAnomaly: Boolean = false,
    val fieldRuleEvaluated: Boolean = false,
    val dipAnomaly: Boolean = false,
    val dipRuleEvaluated: Boolean = false,
    val dipSkipReason: String? = null,
    val methodAnomaly: Boolean = false,
    val methodRuleEvaluated: Boolean = false,
    val methodSkipReason: String? = null,
    val measuredTotalUt: Float? = null,
    val expectedTotalUt: Float? = null,
    val fieldDeltaRatio: Float? = null,
    val measuredDipDeg: Float? = null,
    val expectedDipDeg: Float? = null,
    val dipDeltaDeg: Float? = null,
    val rvHeadingDeg: Float? = null,
    val accelMagHeadingDeg: Float? = null,
    val methodDeltaDeg: Float? = null,
    val angularSpeedRadPerSec: Float? = null,
    val isSteady: Boolean = false,
    val steadyDurationMs: Long = 0L,
    val tiltFromHorizontalDeg: Float? = null,
    val violatedRuleCount: Int = 0,
    val message: String? = null,
) {
    val isDisturbed: Boolean
        get() = level == DisturbanceLevel.STRONG
}

@Immutable
data class DisturbanceHysteresisSnapshot(
    val displayedLevel: DisturbanceLevel = DisturbanceLevel.NONE,
    val rawLevel: DisturbanceLevel = DisturbanceLevel.NONE,
    val pendingLevel: DisturbanceLevel? = null,
    val pendingElapsedMs: Long = 0L,
    val clearElapsedMs: Long = 0L,
    val warmupRemainingMs: Long = 0L,
)

@Immutable
data class HeadingDiagnosticsSnapshot(
    val rawMagXUt: Float? = null,
    val rawMagYUt: Float? = null,
    val rawMagZUt: Float? = null,
    val rawMagTotalUt: Float? = null,
    val correctedMagXUt: Float? = null,
    val correctedMagYUt: Float? = null,
    val correctedMagZUt: Float? = null,
    val correctedMagTotalUt: Float? = null,
    val measuredHorizontalUt: Float? = null,
    val measuredDipDeg: Float? = null,
    val expectedTotalUt: Float? = null,
    val expectedHorizontalUt: Float? = null,
    val expectedDipDeg: Float? = null,
    val expectedDeclinationDeg: Float? = null,
    val fieldDeltaPercent: Float? = null,
    val dipDeltaDeg: Float? = null,
    val rawUnremappedYawDeg: Float? = null,
    val remappedHeadingDeg: Float? = null,
    val tiltCompensatedAccelMagDeg: Float? = null,
    val rotationVectorHeadingDeg: Float? = null,
    val rvVsAccelMagDeltaDeg: Float? = null,
    val declinationAppliedDeg: Float? = null,
    val arOffsetAppliedDeg: Float = 0f,
    val smoothedMagneticHeadingDeg: Float? = null,
    val displayedHeadingDeg: Float? = null,
    val activeOrientationSource: String = "Pending",
    val sensorAccuraciesSummary: String = "Pending",
    val displayRotation: Int = SkyDisplayRotation.ROTATION_0,
    val detectedPosture: PhonePosture = PhonePosture.FLAT,
    val effectivePosture: PhonePosture = PhonePosture.FLAT,
    val customBiasActive: Boolean = false,
    val disturbance: DisturbanceAssessment = DisturbanceAssessment(),
    val rawDisturbance: DisturbanceAssessment = DisturbanceAssessment(),
    val hysteresis: DisturbanceHysteresisSnapshot = DisturbanceHysteresisSnapshot(),
    val bannerDismissedRemainingMs: Long = 0L,
    val headingUncertaintyDeg: Int = 5,
    val arTotalErrorBudgetDeg: Float? = null,
    val updatedAtMillis: Long = 0L,
)

/**
 * Verifies strict hygiene gates before applying [CompassCalibrationRecord] hard-iron bias:
 * - Calibrated flag + positive timestamp within 30-day expiry window
 * - Bias components finite and vector magnitude < 200 µT
 * - Sphere-fit RMS error < 1.5 µT
 * - Fitted field radius within ±15% of expected WMM Earth field when known
 */
fun isCompassBiasValidForUse(
    record: CompassCalibrationRecord?,
    nowMillis: Long,
    expectedFieldUt: Float? = null,
): Boolean {
    if (record == null || !record.isCalibrated) return false
    if (record.isExpired(nowMillis)) return false
    val bias = record.bias
    if (!bias.xUt.isFinite() || !bias.yUt.isFinite() || !bias.zUt.isFinite()) return false
    if (!bias.magnitudeUt.isFinite() || bias.magnitudeUt >= CalibrationHygieneConstants.MAX_PLAUSIBLE_BIAS_UT) {
        return false
    }
    if (!record.hasAcceptableFitQuality()) return false
    return record.matchesExpectedField(expectedFieldUt)
}

/**
 * Clamps [offsetDeg] to the strict `±15°` AR/Sky alignment limit.
 */
fun clampArAlignmentOffsetDeg(offsetDeg: Float): Float =
    if (offsetDeg.isFinite()) {
        offsetDeg.coerceIn(
            -CalibrationHygieneConstants.AR_ALIGNMENT_MAX_ABS_DEG,
            CalibrationHygieneConstants.AR_ALIGNMENT_MAX_ABS_DEG,
        )
    } else {
        0f
    }

/**
 * Returns the active AR alignment offset (clamped to ±15°) if valid and younger than 24 hours;
 * returns `0f` once expired or unset.
 */
fun effectiveArAlignmentDeg(
    record: ArAlignmentRecord?,
    nowMillis: Long,
): Float {
    if (record == null || record.isExpired(nowMillis) || !record.offsetDeg.isFinite()) return 0f
    return clampArAlignmentOffsetDeg(record.offsetDeg)
}

/**
 * Returns the AR offset for the global compass ONLY if [ArAlignmentRecord.applyToWholeCompass] is true
 * and the 24-hour alignment has not expired; otherwise returns `0f` so AR/Sky offsets never leak
 * silently into Compass, Qibla, Backtrack, or Vastu.
 */
fun applyArOffsetToCompassIfOptedIn(
    record: ArAlignmentRecord?,
    nowMillis: Long,
): Float {
    if (record == null || !record.applyToWholeCompass) return 0f
    return effectiveArAlignmentDeg(record, nowMillis)
}

/**
 * Computes magnetic dip angle (inclination in degrees, positive downward in Northern Hemisphere)
 * and horizontal field magnitude (µT) from calibrated magnetometer and gravity vectors.
 * Returns `(measuredDipDeg, measuredHorizontalUt)` or `null` if inputs are degenerate.
 */
fun computeMeasuredDipAndHorizontalUt(
    magX: Float,
    magY: Float,
    magZ: Float,
    gravX: Float,
    gravY: Float,
    gravZ: Float,
): Pair<Float, Float>? {
    if (!magX.isFinite() || !magY.isFinite() || !magZ.isFinite()) return null
    if (!gravX.isFinite() || !gravY.isFinite() || !gravZ.isFinite()) return null
    val gravMag = sqrt(gravX * gravX + gravY * gravY + gravZ * gravZ)
    val magTotal = sqrt(magX * magX + magY * magY + magZ * magZ)
    if (gravMag < 1f || magTotal < 0.1f) return null

    // Android gravity sensor points opposite to true down (reaction vector UP).
    val upX = gravX / gravMag
    val upY = gravY / gravMag
    val upZ = gravZ / gravMag

    val bUp = magX * upX + magY * upY + magZ * upZ
    val bDown = -bUp
    val bHorizSq = (magTotal * magTotal - bDown * bDown).coerceAtLeast(0f)
    val bHoriz = sqrt(bHorizSq)
    val dipDeg = Math.toDegrees(atan2(bDown.toDouble(), bHoriz.toDouble())).toFloat()
    return if (dipDeg.isFinite() && bHoriz.isFinite()) dipDeg to bHoriz else null
}

/**
 * Computes device screen-plane tilt angle from horizontal (`0°` = flat, `90°` = upright)
 * from a 3D gravity vector (`TYPE_GRAVITY` or low-pass filtered accelerometer).
 */
fun computeTiltFromHorizontalDeg(gravX: Float, gravY: Float, gravZ: Float): Float? {
    if (!gravX.isFinite() || !gravY.isFinite() || !gravZ.isFinite()) return null
    val horiz = sqrt(gravX * gravX + gravY * gravY)
    val vert = abs(gravZ)
    if (horiz == 0f && vert == 0f) return null
    return Math.toDegrees(atan2(horiz.toDouble(), vert.toDouble())).toFloat().takeIf { it.isFinite() }
}

/**
 * Time-constant low-pass filter (`tau ≈ 1 s`) for magnetic field magnitude smoothing.
 */
fun smoothFieldMagnitudeUt(
    previousUt: Float?,
    sampleUt: Float,
    deltaTimeMs: Long,
    tauMs: Float = CalibrationHygieneConstants.DISTURBANCE_FIELD_SMOOTH_TAU_MS,
): Float {
    if (!sampleUt.isFinite()) return previousUt ?: 0f
    if (previousUt == null || !previousUt.isFinite()) return sampleUt
    val dt = deltaTimeMs.coerceAtLeast(1L).toFloat()
    val alpha = (dt / (tauMs.coerceAtLeast(1f) + dt)).coerceIn(0f, 1f)
    return previousUt + alpha * (sampleUt - previousUt)
}

/**
 * Evaluates local metallic / magnetic disturbance against Earth WMM expectations and method cross-check:
 * 1. Primary (magnitude) rule: smoothed total field differs from expected by > 35%, OR < 20 µT, OR > 80 µT.
 *    A difference >= 50% vs expected marks STRONG on its own.
 * 2. Dip rule: tilt-compensated measured dip vs expected differs by > 20°.
 *    Evaluated ONLY when steady (`angularSpeed < 0.3 rad/s`) and `tilt < 60°`.
 * 3. Heading-methods rule: RV vs accel+mag delta > 15°.
 *    Evaluated ONLY when steady for >= 1 second and `tilt <= 60°`.
 *
 * Warning level:
 * - NONE: 0 rules violated
 * - MILD: 1 rule violated (and magnitude diff < 50%)
 * - STRONG: >= 2 rules violated, OR magnitude diff >= 50%
 */
fun evaluateMagneticDisturbance(
    measuredTotalUt: Float?,
    measuredDipDeg: Float?,
    expectedField: ExpectedGeomagneticField?,
    rvVsAccelMagDeltaDeg: Float?,
    angularSpeedRadPerSec: Float? = null,
    tiltFromHorizontalDeg: Float? = null,
    steadyDurationMs: Long = 0L,
    rvHeadingDeg: Float? = null,
    accelMagHeadingDeg: Float? = null,
): DisturbanceAssessment {
    val validMeasuredUt = measuredTotalUt?.takeIf { it.isFinite() && it >= 0f }
    val validExpectedUt = expectedField?.totalIntensityUt?.takeIf { it.isFinite() && it > 0f }
    val fieldRatio = if (validMeasuredUt != null && validExpectedUt != null) {
        abs(validMeasuredUt - validExpectedUt) / validExpectedUt
    } else {
        null
    }
    val fieldRuleEvaluated = validMeasuredUt != null
    val outOfAbsoluteRange = validMeasuredUt != null && (
        validMeasuredUt < CalibrationHygieneConstants.DISTURBANCE_MIN_FIELD_UT ||
            validMeasuredUt > CalibrationHygieneConstants.DISTURBANCE_MAX_FIELD_UT
        )
    val over35Pct = fieldRatio != null && fieldRatio > CalibrationHygieneConstants.DISTURBANCE_FIELD_DIFF_RATIO
    val fieldSevereAnomaly = fieldRatio != null && fieldRatio >= CalibrationHygieneConstants.DISTURBANCE_FIELD_STRONG_DIFF_RATIO
    val fieldAnomaly = fieldRuleEvaluated && (over35Pct || outOfAbsoluteRange)

    val validAngularSpeed = angularSpeedRadPerSec?.takeIf { it.isFinite() && it >= 0f }
    val validTiltDeg = tiltFromHorizontalDeg?.takeIf { it.isFinite() && it >= 0f }
    val isSteady = validAngularSpeed != null &&
        validAngularSpeed < CalibrationHygieneConstants.DISTURBANCE_MAX_STEADY_ANGULAR_SPEED_RAD_S

    val validMeasuredDip = measuredDipDeg?.takeIf { it.isFinite() }
    val validExpectedDip = expectedField?.inclinationDipDeg?.takeIf { it.isFinite() }
    val dipDelta = if (validMeasuredDip != null && validExpectedDip != null) {
        abs(validMeasuredDip - validExpectedDip)
    } else {
        null
    }
    val dipSkipReason = when {
        validMeasuredDip == null -> "No dip reading"
        validExpectedDip == null -> "No expected dip"
        validAngularSpeed == null -> "Motion unknown"
        !isSteady -> "Moving"
        validTiltDeg == null -> "Tilt unknown"
        validTiltDeg >= CalibrationHygieneConstants.DISTURBANCE_MAX_TILT_DEG -> "Tilted ≥60°"
        else -> null
    }
    val dipRuleEvaluated = dipSkipReason == null
    val dipAnomaly = dipRuleEvaluated && dipDelta != null && dipDelta > CalibrationHygieneConstants.DISTURBANCE_DIP_THRESHOLD_DEG

    val validMethodDelta = rvVsAccelMagDeltaDeg?.takeIf { it.isFinite() }?.let(::abs)
    val methodSkipReason = when {
        validMethodDelta == null -> "Needs RV + Accel/Mag"
        validAngularSpeed == null -> "Motion unknown"
        !isSteady -> "Moving"
        steadyDurationMs < CalibrationHygieneConstants.DISTURBANCE_METHOD_MIN_STEADY_MS -> "Settling (<1s steady)"
        validTiltDeg == null -> "Tilt unknown"
        validTiltDeg > CalibrationHygieneConstants.DISTURBANCE_MAX_TILT_DEG -> "Tilted >60°"
        else -> null
    }
    val methodRuleEvaluated = methodSkipReason == null
    val methodAnomaly = methodRuleEvaluated &&
        validMethodDelta != null &&
        validMethodDelta > CalibrationHygieneConstants.DISTURBANCE_METHOD_THRESHOLD_DEG

    val violatedCount = (if (fieldAnomaly) 1 else 0) +
        (if (dipAnomaly) 1 else 0) +
        (if (methodAnomaly) 1 else 0)

    val level = when {
        violatedCount >= 2 || (fieldAnomaly && fieldSevereAnomaly) -> DisturbanceLevel.STRONG
        violatedCount == 1 -> DisturbanceLevel.MILD
        else -> DisturbanceLevel.NONE
    }

    return DisturbanceAssessment(
        level = level,
        fieldAnomaly = fieldAnomaly,
        fieldSevereAnomaly = fieldSevereAnomaly,
        fieldRuleEvaluated = fieldRuleEvaluated,
        dipAnomaly = dipAnomaly,
        dipRuleEvaluated = dipRuleEvaluated,
        dipSkipReason = dipSkipReason,
        methodAnomaly = methodAnomaly,
        methodRuleEvaluated = methodRuleEvaluated,
        methodSkipReason = methodSkipReason,
        measuredTotalUt = validMeasuredUt,
        expectedTotalUt = validExpectedUt,
        fieldDeltaRatio = fieldRatio,
        measuredDipDeg = validMeasuredDip,
        expectedDipDeg = validExpectedDip,
        dipDeltaDeg = dipDelta,
        rvHeadingDeg = rvHeadingDeg?.takeIf { it.isFinite() },
        accelMagHeadingDeg = accelMagHeadingDeg?.takeIf { it.isFinite() },
        methodDeltaDeg = validMethodDelta,
        angularSpeedRadPerSec = validAngularSpeed,
        isSteady = isSteady,
        steadyDurationMs = steadyDurationMs.coerceAtLeast(0L),
        tiltFromHorizontalDeg = validTiltDeg,
        violatedRuleCount = violatedCount,
        message = if (level == DisturbanceLevel.STRONG) CalibrationHygieneConstants.DISTURBANCE_WARNING_TEXT else null,
    )
}

private fun disturbanceSeverity(level: DisturbanceLevel): Int = when (level) {
    DisturbanceLevel.NONE -> 0
    DisturbanceLevel.MILD -> 1
    DisturbanceLevel.STRONG -> 2
}

/**
 * Pure stateful hysteresis & persistence tracker for [DisturbanceLevel]:
 * - A higher severity state is entered only after persisting continuously for [enterPersistMs] (default 3 s).
 * - A state clears (or steps down) only after being lower/normal continuously for [clearPersistMs] (default 5 s).
 * - During [warmupGraceMs] after startup or calibration, no disturbance timers advance and output stays NONE.
 * - [resetTimers] clears pending/clear timers on sensor accuracy changes or screen rotation.
 */
class DisturbanceHysteresisTracker(
    private val enterPersistMs: Long = CalibrationHygieneConstants.DISTURBANCE_ENTER_PERSIST_MS,
    private val clearPersistMs: Long = CalibrationHygieneConstants.DISTURBANCE_CLEAR_PERSIST_MS,
    private val warmupGraceMs: Long = 0L,
) {
    private var displayedLevel: DisturbanceLevel = DisturbanceLevel.NONE
    private var pendingLevel: DisturbanceLevel? = null
    private var pendingSinceMs: Long? = null
    private var clearSinceMs: Long? = null
    private var warmupUntilMs: Long = 0L
    private var initialized: Boolean = false

    fun reset(nowMs: Long, clearDisplayed: Boolean = true, applyWarmup: Boolean = true) {
        if (clearDisplayed) {
            displayedLevel = DisturbanceLevel.NONE
        }
        pendingLevel = null
        pendingSinceMs = null
        clearSinceMs = null
        warmupUntilMs = if (applyWarmup) nowMs + warmupGraceMs else 0L
        initialized = true
    }

    fun resetTimers() {
        pendingLevel = null
        pendingSinceMs = null
        clearSinceMs = null
    }

    fun update(rawLevel: DisturbanceLevel, nowMs: Long): DisturbanceHysteresisSnapshot {
        if (!initialized) {
            initialized = true
            if (warmupGraceMs > 0L) {
                warmupUntilMs = nowMs + warmupGraceMs
            }
        }

        if (nowMs < warmupUntilMs) {
            pendingLevel = null
            pendingSinceMs = null
            clearSinceMs = null
            return DisturbanceHysteresisSnapshot(
                displayedLevel = displayedLevel,
                rawLevel = rawLevel,
                pendingLevel = null,
                pendingElapsedMs = 0L,
                clearElapsedMs = 0L,
                warmupRemainingMs = (warmupUntilMs - nowMs).coerceAtLeast(0L),
            )
        }

        val currentRank = disturbanceSeverity(displayedLevel)
        val rawRank = disturbanceSeverity(rawLevel)

        when {
            rawLevel == displayedLevel -> {
                pendingLevel = null
                pendingSinceMs = null
                clearSinceMs = null
            }
            rawRank > currentRank -> {
                clearSinceMs = null
                if (pendingLevel != rawLevel || pendingSinceMs == null) {
                    pendingLevel = rawLevel
                    pendingSinceMs = nowMs
                }
                val start = pendingSinceMs ?: nowMs
                val elapsed = (nowMs - start).coerceAtLeast(0L)
                if (elapsed >= enterPersistMs) {
                    displayedLevel = rawLevel
                    pendingLevel = null
                    pendingSinceMs = null
                }
            }
            else -> {
                pendingLevel = null
                pendingSinceMs = null
                val start = clearSinceMs ?: nowMs.also { clearSinceMs = it }
                val elapsed = (nowMs - start).coerceAtLeast(0L)
                if (elapsed >= clearPersistMs) {
                    displayedLevel = rawLevel
                    clearSinceMs = null
                }
            }
        }

        val pendingElapsed = pendingSinceMs?.let { (nowMs - it).coerceAtLeast(0L) } ?: 0L
        val clearElapsed = clearSinceMs?.let { (nowMs - it).coerceAtLeast(0L) } ?: 0L
        return DisturbanceHysteresisSnapshot(
            displayedLevel = displayedLevel,
            rawLevel = rawLevel,
            pendingLevel = pendingLevel,
            pendingElapsedMs = pendingElapsed,
            clearElapsedMs = clearElapsed,
            warmupRemainingMs = 0L,
        )
    }
}

/**
 * Pure helper controlling visibility of the STRONG heading warning banner.
 */
fun shouldShowHeadingWarningBanner(
    displayedLevel: DisturbanceLevel,
    bannerSettingEnabled: Boolean,
    dismissedUntilMs: Long,
    nowMs: Long,
    inScreenOpenGrace: Boolean = false,
): Boolean {
    if (!bannerSettingEnabled) return false
    if (inScreenOpenGrace) return false
    if (displayedLevel != DisturbanceLevel.STRONG) return false
    if (dismissedUntilMs > 0L && nowMs < dismissedUntilMs) return false
    return true
}

/**
 * Formats a concise, plain-language explanation of the active disturbance metrics
 * for the heading-line tap dialog.
 */
fun formatDisturbanceSimpleExplanation(assessment: DisturbanceAssessment): List<Pair<String, String>> {
    val rows = mutableListOf<Pair<String, String>>()
    val fieldValue = if (assessment.measuredTotalUt != null && assessment.expectedTotalUt != null) {
        val pct = assessment.fieldDeltaRatio?.times(100f) ?: 0f
        val status = if (assessment.fieldAnomaly) "Unusual" else "Normal"
        String.format(
            java.util.Locale.US,
            "%.1f µT (expected %.1f µT, %.0f%% off) — %s",
            assessment.measuredTotalUt,
            assessment.expectedTotalUt,
            pct,
            status,
        )
    } else if (assessment.measuredTotalUt != null) {
        val status = if (assessment.fieldAnomaly) "Unusual" else "Normal"
        String.format(java.util.Locale.US, "%.1f µT (normal 20–80 µT) — %s", assessment.measuredTotalUt, status)
    } else {
        "Waiting for reading"
    }
    rows.add("Magnetic strength" to fieldValue)

    val dipValue = if (assessment.dipRuleEvaluated && assessment.measuredDipDeg != null && assessment.expectedDipDeg != null) {
        val delta = assessment.dipDeltaDeg ?: 0f
        val status = if (assessment.dipAnomaly) "Unusual" else "Normal"
        String.format(
            java.util.Locale.US,
            "%.0f° (expected %.0f°, %.0f° off) — %s",
            assessment.measuredDipDeg,
            assessment.expectedDipDeg,
            delta,
            status,
        )
    } else {
        "Skipped (${assessment.dipSkipReason ?: "not ready"})"
    }
    rows.add("Field tilt (dip)" to dipValue)

    val methodValue = if (assessment.methodRuleEvaluated &&
        assessment.rvHeadingDeg != null &&
        assessment.accelMagHeadingDeg != null &&
        assessment.methodDeltaDeg != null
    ) {
        val status = if (assessment.methodAnomaly) "Conflict" else "Match"
        String.format(
            java.util.Locale.US,
            "%.0f° vs %.0f° (%.0f° apart) — %s",
            assessment.rvHeadingDeg,
            assessment.accelMagHeadingDeg,
            assessment.methodDeltaDeg,
            status,
        )
    } else {
        "Skipped (${assessment.methodSkipReason ?: "not ready"})"
    }
    rows.add("Two compass methods" to methodValue)

    val tiltText = assessment.tiltFromHorizontalDeg?.let {
        String.format(java.util.Locale.US, "%.0f°", it)
    } ?: "—"
    val motionText = if (assessment.isSteady) "Steady" else "Moving"
    rows.add("Phone position" to "$motionText, tilted $tiltText")
    return rows
}

/**
 * Produces unambiguous celestial guidance + accessibility text combining body name, rounded azimuth,
 * rounded altitude, and signed left/right turn instruction from [currentHeadingDeg] (e.g.
 * `"Moon, az 268°, alt 13°, 2° left"` or `"Sun, az 156°, alt 41°, turn 114° right"`).
 */
fun formatCelestialTurnDirectionLabel(
    bodyName: String,
    azimuthDeg: Float,
    altitudeDeg: Float?,
    currentHeadingDeg: Float?,
): String {
    val azInt = (DirectionUtils.normalizeAngle(azimuthDeg).roundToInt()) % 360
    val altPart = if (altitudeDeg != null && altitudeDeg.isFinite()) {
        ", alt ${altitudeDeg.roundToInt()}°"
    } else {
        ""
    }
    val turnPart = if (currentHeadingDeg != null && currentHeadingDeg.isFinite()) {
        val delta = DirectionUtils.shortestAngleDelta(currentHeadingDeg, azimuthDeg)
        val absDeg = abs(delta).roundToInt()
        when {
            absDeg == 0 -> ", ahead"
            delta < 0f && absDeg >= 10 -> ", turn ${absDeg}° left"
            delta < 0f -> ", ${absDeg}° left"
            absDeg >= 10 -> ", turn ${absDeg}° right"
            else -> ", ${absDeg}° right"
        }
    } else {
        ""
    }
    return "$bodyName, az $azInt°$altPart$turnPart"
}

/**
 * Formats calibration age in concise human terms for Settings > Calibration.
 */
fun formatCalibrationAge(timestampMillis: Long, nowMillis: Long): String {
    if (timestampMillis <= 0L) return "Not calibrated"
    val diffMs = (nowMillis - timestampMillis).coerceAtLeast(0L)
    val minutes = diffMs / 60_000L
    val hours = diffMs / 3_600_000L
    val days = diffMs / 86_400_000L
    return when {
        minutes < 1L -> "Just now"
        minutes < 60L -> "${minutes}m ago"
        hours < 48L -> "${hours}h ago"
        else -> "${days}d ago"
    }
}
