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
    const val DIP_ANOMALY_THRESHOLD_DEG: Float = 8f
    const val METHOD_ANOMALY_THRESHOLD_DEG: Float = 5f
    const val MAX_PLAUSIBLE_BIAS_UT: Float = 200f
    const val DISTURBANCE_WARNING_TEXT: String = "Heading unreliable here, move away from metal"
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
        get() = abs(pitchOffsetDeg) > 0.01f || abs(rollOffsetDeg) > 0.01f
}

@Immutable
data class DisturbanceAssessment(
    val isDisturbed: Boolean = false,
    val fieldAnomaly: Boolean = false,
    val dipAnomaly: Boolean = false,
    val methodAnomaly: Boolean = false,
    val fieldDeltaRatio: Float? = null,
    val dipDeltaDeg: Float? = null,
    val methodDeltaDeg: Float? = null,
    val message: String? = null,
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
 * Evaluates local metallic / magnetic disturbance against Earth WMM expectations and method cross-check:
 * triggers if ANY holds:
 * 1. Total field delta vs expected `GeomagneticField` > 15%
 * 2. Measured dip delta vs expected `GeomagneticField` inclination > 8°
 * 3. `TYPE_ROTATION_VECTOR` vs `accel+mag` heading delta > 5°
 */
fun evaluateMagneticDisturbance(
    measuredTotalUt: Float?,
    measuredDipDeg: Float?,
    expectedField: ExpectedGeomagneticField?,
    rvVsAccelMagDeltaDeg: Float?,
): DisturbanceAssessment {
    val fieldRatio = if (
        measuredTotalUt != null &&
        measuredTotalUt.isFinite() &&
        expectedField != null &&
        expectedField.totalIntensityUt.isFinite() &&
        expectedField.totalIntensityUt > 0f
    ) {
        abs(measuredTotalUt - expectedField.totalIntensityUt) / expectedField.totalIntensityUt
    } else {
        null
    }
    val fieldAnomaly = fieldRatio != null && fieldRatio > CalibrationHygieneConstants.EXPECTED_FIELD_TOLERANCE_RATIO

    val dipDelta = if (
        measuredDipDeg != null &&
        measuredDipDeg.isFinite() &&
        expectedField != null &&
        expectedField.inclinationDipDeg.isFinite()
    ) {
        abs(measuredDipDeg - expectedField.inclinationDipDeg)
    } else {
        null
    }
    val dipAnomaly = dipDelta != null && dipDelta > CalibrationHygieneConstants.DIP_ANOMALY_THRESHOLD_DEG

    val methodDelta = rvVsAccelMagDeltaDeg?.takeIf { it.isFinite() }?.let(::abs)
    val methodAnomaly = methodDelta != null && methodDelta > CalibrationHygieneConstants.METHOD_ANOMALY_THRESHOLD_DEG

    val isDisturbed = fieldAnomaly || dipAnomaly || methodAnomaly
    return DisturbanceAssessment(
        isDisturbed = isDisturbed,
        fieldAnomaly = fieldAnomaly,
        dipAnomaly = dipAnomaly,
        methodAnomaly = methodAnomaly,
        fieldDeltaRatio = fieldRatio,
        dipDeltaDeg = dipDelta,
        methodDeltaDeg = methodDelta,
        message = if (isDisturbed) CalibrationHygieneConstants.DISTURBANCE_WARNING_TEXT else null,
    )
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
