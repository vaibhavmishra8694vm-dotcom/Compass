package com.compass.app

import com.compass.app.core.heading.CoreHeadingCoordinator
import com.compass.app.data.NorthMode
import com.compass.app.sensors.ArAlignmentRecord
import com.compass.app.sensors.CalibrationHygieneConstants
import com.compass.app.sensors.CompassCalibrationRecord
import com.compass.app.sensors.CompassSensorStatus
import com.compass.app.sensors.DisturbanceHysteresisTracker
import com.compass.app.sensors.DisturbanceLevel
import com.compass.app.sensors.SensorAccuracy
import com.compass.app.sensors.applyArOffsetToCompassIfOptedIn
import com.compass.app.sensors.clampArAlignmentOffsetDeg
import com.compass.app.sensors.computeMeasuredDipAndHorizontalUt
import com.compass.app.sensors.effectiveArAlignmentDeg
import com.compass.app.sensors.estimateHeadingUncertaintyDeg
import com.compass.app.sensors.evaluateMagneticDisturbance
import com.compass.app.sensors.formatCelestialTurnDirectionLabel
import com.compass.app.sensors.isCompassBiasValidForUse
import com.compass.app.sensors.shouldShowHeadingWarningBanner
import com.compass.app.utils.DeclinationUtils.ExpectedGeomagneticField
import com.compass.app.utils.SensorBias
import com.compass.app.utils.SkyQuaternion
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

/**
 * Pure-JVM tests for Phase 2 calibration hygiene, ±15% expected-field validation,
 * 30-day & 24-hour expiration, AR alignment isolation, disturbance detection,
 * raw+declination heading regression, and unambiguous celestial turn-direction labels.
 */
class CalibrationHygieneAndDisturbanceTest {

    private val fixedNowMs = 1_782_000_000_000L

    @Test
    fun compassBiasValidation_acceptsValidAndRejectsExpiredHighRmsOrFieldMismatch() {
        val validBias = SensorBias(xUt = 4.2f, yUt = -3.1f, zUt = 2.0f, isCalibrated = true)
        val validRecord = CompassCalibrationRecord(
            bias = validBias,
            calibratedAtMillis = fixedNowMs - 5L * 86_400_000L, // 5 days old (< 30d)
            fitRmsUt = 0.72f,
            fittedRadiusUt = 47.0f,
            expectedFieldUt = 45.5f,
        )
        assertTrue(isCompassBiasValidForUse(validRecord, fixedNowMs, expectedFieldUt = 45.5f))

        // Expired after > 30 days
        val expired = validRecord.copy(
            calibratedAtMillis = fixedNowMs - (CalibrationHygieneConstants.COMPASS_BIAS_MAX_AGE_MS + 60_000L),
        )
        assertFalse(isCompassBiasValidForUse(expired, fixedNowMs, expectedFieldUt = 45.5f))

        // Rejected when RMS >= 1.5 µT
        val highRms = validRecord.copy(fitRmsUt = 1.55f)
        assertFalse(isCompassBiasValidForUse(highRms, fixedNowMs, expectedFieldUt = 45.5f))

        // Rejected when fitted radius differs > 15% from expected Earth field
        val tooHighRadius = validRecord.copy(fittedRadiusUt = 56.0f) // +23% over 45.5 µT
        assertFalse(isCompassBiasValidForUse(tooHighRadius, fixedNowMs, expectedFieldUt = 45.5f))

        val tooLowRadius = validRecord.copy(fittedRadiusUt = 36.0f) // -20.8% below 45.5 µT
        assertFalse(isCompassBiasValidForUse(tooLowRadius, fixedNowMs, expectedFieldUt = 45.5f))

        // Rejected when bias vector itself is implausibly huge (>= 200 µT)
        val hugeBias = validRecord.copy(bias = SensorBias(210f, 0f, 0f, isCalibrated = true))
        assertFalse(isCompassBiasValidForUse(hugeBias, fixedNowMs, expectedFieldUt = 45.5f))
    }

    @Test
    fun arAlignment_clampsTo15DegAndExpiresAfter24Hours() {
        assertEquals(15f, clampArAlignmentOffsetDeg(28.5f), 1e-4f)
        assertEquals(-15f, clampArAlignmentOffsetDeg(-41.2f), 1e-4f)
        assertEquals(0f, clampArAlignmentOffsetDeg(Float.NaN), 1e-4f)

        val recent = ArAlignmentRecord(
            offsetDeg = 19f, // even if stored unclamped earlier, reader enforces ±15°
            updatedAtMillis = fixedNowMs - 2L * 3_600_000L,
            applyToWholeCompass = false,
        )
        assertEquals(15f, effectiveArAlignmentDeg(recent, fixedNowMs), 1e-4f)
        // Isolated by default -> never returned for global compass
        assertEquals(0f, applyArOffsetToCompassIfOptedIn(recent, fixedNowMs), 1e-4f)

        // Expired after > 24 hours
        val expired = recent.copy(
            updatedAtMillis = fixedNowMs - (CalibrationHygieneConstants.AR_ALIGNMENT_MAX_AGE_MS + 1_000L),
            applyToWholeCompass = true,
        )
        assertEquals(0f, effectiveArAlignmentDeg(expired, fixedNowMs), 1e-4f)
        assertEquals(0f, applyArOffsetToCompassIfOptedIn(expired, fixedNowMs), 1e-4f)
    }

    @Test
    fun coreHeadingCoordinator_isolatesArOffsetUnlessOptedIn_andAvoidsDoubleCountAndHandlesDeclination() {
        var nowMs = fixedNowMs
        val coordinator = CoreHeadingCoordinator(nowMsProvider = { nowMs })
        val rawStatus = CompassSensorStatus.Active(
            headingDegrees = 355f,
            uprightHeadingDegrees = 355f,
            flatHeadingDegrees = 355f,
            accuracy = SensorAccuracy.HIGH,
            uprightWorldQuaternion = SkyQuaternion.IDENTITY,
        )
        coordinator.publishSensorStatus(rawStatus)
        coordinator.updateDeclination(10f)
        coordinator.updateNorthMode(NorthMode.TRUE_NORTH)

        // Regression check: raw 355° + declination +10° = 5° true north
        assertEquals(5f, coordinator.headingState.value.displayHeadingDegrees ?: -1f, 0.01f)

        // Isolated AR offset (+11°, applyToWholeCompass = false) must NOT leak into Compass
        coordinator.updateArAlignment(
            ArAlignmentRecord(
                offsetDeg = 11f,
                updatedAtMillis = nowMs,
                applyToWholeCompass = false,
            ),
        )
        assertEquals(355f, coordinator.headingState.value.magneticHeadingDegrees ?: -1f, 0.01f)
        assertEquals(5f, coordinator.headingState.value.displayHeadingDegrees ?: -1f, 0.01f)

        // Opting in applies +11° once (355 + 11 -> 6 mag, 6 + 10 -> 16 true) without double-counting
        coordinator.updateArAlignment(
            ArAlignmentRecord(
                offsetDeg = 11f,
                updatedAtMillis = nowMs,
                applyToWholeCompass = true,
            ),
        )
        assertEquals(6f, coordinator.headingState.value.magneticHeadingDegrees ?: -1f, 0.01f)
        assertEquals(16f, coordinator.headingState.value.displayHeadingDegrees ?: -1f, 0.01f)

        // Recomputing display heading (e.g. toggling declination) must NOT re-add AR offset
        coordinator.updateNorthMode(NorthMode.MAGNETIC_NORTH)
        assertEquals(6f, coordinator.headingState.value.displayHeadingDegrees ?: -1f, 0.01f)
        coordinator.updateNorthMode(NorthMode.TRUE_NORTH)
        assertEquals(16f, coordinator.headingState.value.displayHeadingDegrees ?: -1f, 0.01f)

        // Expiry after 24h automatically drops AR offset cleanly back to 355 / 5
        nowMs += CalibrationHygieneConstants.AR_ALIGNMENT_MAX_AGE_MS + 5_000L
        coordinator.updateNorthMode(NorthMode.TRUE_NORTH)
        assertEquals(355f, coordinator.headingState.value.magneticHeadingDegrees ?: -1f, 0.01f)
        assertEquals(5f, coordinator.headingState.value.displayHeadingDegrees ?: -1f, 0.01f)
    }

    private val expectedRoomField = ExpectedGeomagneticField(
        totalIntensityUt = 46.0f,
        horizontalStrengthUt = 34.7f,
        inclinationDipDeg = 41.0f,
        declinationDeg = 1.0f,
    )

    @Test
    fun disturbanceDetector_normalRoomGivesNone() {
        val result = evaluateMagneticDisturbance(
            measuredTotalUt = 46.0f,
            measuredDipDeg = 51.0f, // 10° off (limit >20°)
            expectedField = expectedRoomField,
            rvVsAccelMagDeltaDeg = 8.0f, // 8° off (limit >15°)
            angularSpeedRadPerSec = 0.05f,
            tiltFromHorizontalDeg = 10.0f,
            steadyDurationMs = 2_000L,
            rvHeadingDeg = 100.0f,
            accelMagHeadingDeg = 108.0f,
        )
        assertEquals(DisturbanceLevel.NONE, result.level)
        assertFalse(result.isDisturbed)
        assertFalse(result.fieldAnomaly)
        assertFalse(result.dipAnomaly)
        assertFalse(result.methodAnomaly)
        assertNull(result.message)
    }

    @Test
    fun disturbanceDetector_magnitude80uTFor4SecondsGivesStrong_and2SecondSpikeGivesNone() {
        val tracker = DisturbanceHysteresisTracker(
            enterPersistMs = CalibrationHygieneConstants.DISTURBANCE_ENTER_PERSIST_MS,
            clearPersistMs = CalibrationHygieneConstants.DISTURBANCE_CLEAR_PERSIST_MS,
            warmupGraceMs = 0L,
        )
        val rawStrong = evaluateMagneticDisturbance(
            measuredTotalUt = 80.0f, // +73.9% vs 46 uT -> STRONG
            measuredDipDeg = 41.0f,
            expectedField = expectedRoomField,
            rvVsAccelMagDeltaDeg = 2.0f,
            angularSpeedRadPerSec = 0.05f,
            tiltFromHorizontalDeg = 5.0f,
            steadyDurationMs = 2_000L,
        )
        assertEquals(DisturbanceLevel.STRONG, rawStrong.level)
        assertEquals(CalibrationHygieneConstants.DISTURBANCE_WARNING_TEXT, rawStrong.message)

        // 2-second spike stays NONE
        assertEquals(DisturbanceLevel.NONE, tracker.update(rawStrong.level, nowMs = 0L).displayedLevel)
        assertEquals(DisturbanceLevel.NONE, tracker.update(rawStrong.level, nowMs = 2_000L).displayedLevel)
        assertEquals(DisturbanceLevel.NONE, tracker.update(DisturbanceLevel.NONE, nowMs = 2_100L).displayedLevel)
        assertEquals(DisturbanceLevel.NONE, tracker.update(DisturbanceLevel.NONE, nowMs = 4_000L).displayedLevel)

        // Rising to 80 uT for 4 seconds transitions to STRONG
        assertEquals(DisturbanceLevel.NONE, tracker.update(rawStrong.level, nowMs = 10_000L).displayedLevel)
        assertEquals(DisturbanceLevel.NONE, tracker.update(rawStrong.level, nowMs = 12_900L).displayedLevel)
        assertEquals(DisturbanceLevel.STRONG, tracker.update(rawStrong.level, nowMs = 14_000L).displayedLevel)
    }

    @Test
    fun disturbanceDetector_skipsDipAndMethodRulesWhileRotatingOrTilted() {
        // Rotating fast (0.5 rad/s >= 0.3 rad/s): dip & method rules MUST be skipped
        val rotating = evaluateMagneticDisturbance(
            measuredTotalUt = 46.0f,
            measuredDipDeg = 85.0f, // huge dip delta that would fail if evaluated
            expectedField = expectedRoomField,
            rvVsAccelMagDeltaDeg = 35.0f, // huge method delta that would fail if evaluated
            angularSpeedRadPerSec = 0.5f,
            tiltFromHorizontalDeg = 10.0f,
            steadyDurationMs = 0L,
        )
        assertFalse(rotating.dipRuleEvaluated)
        assertFalse(rotating.dipAnomaly)
        assertFalse(rotating.methodRuleEvaluated)
        assertFalse(rotating.methodAnomaly)
        assertEquals(DisturbanceLevel.NONE, rotating.level)

        // Steady but tilted >= 60°: dip rule skipped; methods skipped above 60°
        val tilted = evaluateMagneticDisturbance(
            measuredTotalUt = 46.0f,
            measuredDipDeg = 85.0f,
            expectedField = expectedRoomField,
            rvVsAccelMagDeltaDeg = 35.0f,
            angularSpeedRadPerSec = 0.05f,
            tiltFromHorizontalDeg = 75.0f,
            steadyDurationMs = 3_000L,
        )
        assertFalse(tilted.dipRuleEvaluated)
        assertFalse(tilted.dipAnomaly)
        assertFalse(tilted.methodRuleEvaluated)
        assertFalse(tilted.methodAnomaly)
        assertEquals(DisturbanceLevel.NONE, tilted.level)

        // Steady < 1s: method rule skipped, single dip violation -> MILD
        val dipOnlyMild = evaluateMagneticDisturbance(
            measuredTotalUt = 46.0f,
            measuredDipDeg = 70.0f, // 29° off (>20°)
            expectedField = expectedRoomField,
            rvVsAccelMagDeltaDeg = 35.0f,
            angularSpeedRadPerSec = 0.05f,
            tiltFromHorizontalDeg = 10.0f,
            steadyDurationMs = 500L,
        )
        assertTrue(dipOnlyMild.dipRuleEvaluated)
        assertTrue(dipOnlyMild.dipAnomaly)
        assertFalse(dipOnlyMild.methodRuleEvaluated)
        assertEquals(DisturbanceLevel.MILD, dipOnlyMild.level)
        assertNull(dipOnlyMild.message)

        // Two rules violated (dip + methods after steady >= 1s) -> STRONG
        val twoRules = evaluateMagneticDisturbance(
            measuredTotalUt = 46.0f,
            measuredDipDeg = 70.0f, // 29° off (>20°)
            expectedField = expectedRoomField,
            rvVsAccelMagDeltaDeg = 22.0f, // 22° off (>15°)
            angularSpeedRadPerSec = 0.05f,
            tiltFromHorizontalDeg = 10.0f,
            steadyDurationMs = 1_500L,
        )
        assertTrue(twoRules.dipAnomaly)
        assertTrue(twoRules.methodAnomaly)
        assertEquals(DisturbanceLevel.STRONG, twoRules.level)
    }

    @Test
    fun disturbanceHysteresis_keepsStateDuringShortDips_andClearsAfter5SecondsNormal() {
        val tracker = DisturbanceHysteresisTracker(
            enterPersistMs = 3_000L,
            clearPersistMs = 5_000L,
            warmupGraceMs = 0L,
        )
        assertEquals(DisturbanceLevel.NONE, tracker.update(DisturbanceLevel.STRONG, nowMs = 0L).displayedLevel)
        assertEquals(DisturbanceLevel.STRONG, tracker.update(DisturbanceLevel.STRONG, nowMs = 3_000L).displayedLevel)

        // Short normal dip (2.5s < 5s) must NOT clear STRONG
        assertEquals(DisturbanceLevel.STRONG, tracker.update(DisturbanceLevel.NONE, nowMs = 4_000L).displayedLevel)
        assertEquals(DisturbanceLevel.STRONG, tracker.update(DisturbanceLevel.NONE, nowMs = 6_500L).displayedLevel)

        // Disturbance returns -> clear timer resets
        assertEquals(DisturbanceLevel.STRONG, tracker.update(DisturbanceLevel.STRONG, nowMs = 7_000L).displayedLevel)
        assertEquals(0L, tracker.update(DisturbanceLevel.STRONG, nowMs = 7_500L).clearElapsedMs)

        // Normal for 4.9s still holds STRONG, normal for 5.0s clears to NONE
        assertEquals(DisturbanceLevel.STRONG, tracker.update(DisturbanceLevel.NONE, nowMs = 8_000L).displayedLevel)
        assertEquals(DisturbanceLevel.STRONG, tracker.update(DisturbanceLevel.NONE, nowMs = 12_900L).displayedLevel)
        assertEquals(DisturbanceLevel.NONE, tracker.update(DisturbanceLevel.NONE, nowMs = 13_000L).displayedLevel)
    }

    @Test
    fun disturbanceHysteresis_resetTimersAndWarmupSuppressEarlyBanner() {
        val tracker = DisturbanceHysteresisTracker(
            enterPersistMs = 3_000L,
            clearPersistMs = 5_000L,
            warmupGraceMs = 2_000L,
        )
        assertEquals(DisturbanceLevel.NONE, tracker.update(DisturbanceLevel.STRONG, nowMs = 0L).displayedLevel)
        assertEquals(DisturbanceLevel.NONE, tracker.update(DisturbanceLevel.STRONG, nowMs = 1_900L).displayedLevel)
        // After warmup ends at 2000ms, enter timer starts fresh and needs another 3000ms
        assertEquals(DisturbanceLevel.NONE, tracker.update(DisturbanceLevel.STRONG, nowMs = 2_000L).displayedLevel)
        assertEquals(DisturbanceLevel.NONE, tracker.update(DisturbanceLevel.STRONG, nowMs = 4_900L).displayedLevel)
        // Rotating / accuracy change resets enter timer
        tracker.resetTimers()
        assertEquals(DisturbanceLevel.NONE, tracker.update(DisturbanceLevel.STRONG, nowMs = 5_000L).displayedLevel)
        assertEquals(DisturbanceLevel.NONE, tracker.update(DisturbanceLevel.STRONG, nowMs = 7_900L).displayedLevel)
        assertEquals(DisturbanceLevel.STRONG, tracker.update(DisturbanceLevel.STRONG, nowMs = 8_000L).displayedLevel)
    }

    @Test
    fun uncertaintyValues_matchExactFormulaAndNeverExceed20() {
        assertEquals(3, estimateHeadingUncertaintyDeg(SensorAccuracy.HIGH, false, 46f, disturbanceLevel = DisturbanceLevel.NONE))
        assertEquals(6, estimateHeadingUncertaintyDeg(SensorAccuracy.HIGH, false, 46f, disturbanceLevel = DisturbanceLevel.MILD))
        assertEquals(10, estimateHeadingUncertaintyDeg(SensorAccuracy.HIGH, false, 46f, disturbanceLevel = DisturbanceLevel.STRONG))

        assertEquals(5, estimateHeadingUncertaintyDeg(SensorAccuracy.MEDIUM, false, 46f, disturbanceLevel = DisturbanceLevel.NONE))
        assertEquals(8, estimateHeadingUncertaintyDeg(SensorAccuracy.MEDIUM, false, 46f, disturbanceLevel = DisturbanceLevel.MILD))
        assertEquals(12, estimateHeadingUncertaintyDeg(SensorAccuracy.MEDIUM, false, 46f, disturbanceLevel = DisturbanceLevel.STRONG))

        assertEquals(10, estimateHeadingUncertaintyDeg(SensorAccuracy.LOW, false, 46f, disturbanceLevel = DisturbanceLevel.NONE))
        assertEquals(13, estimateHeadingUncertaintyDeg(SensorAccuracy.LOW, false, 46f, disturbanceLevel = DisturbanceLevel.MILD))
        assertEquals(17, estimateHeadingUncertaintyDeg(SensorAccuracy.LOW, false, 46f, disturbanceLevel = DisturbanceLevel.STRONG))

        assertEquals(10, estimateHeadingUncertaintyDeg(SensorAccuracy.UNRELIABLE, false, 46f, disturbanceLevel = DisturbanceLevel.NONE))
        assertEquals(13, estimateHeadingUncertaintyDeg(SensorAccuracy.UNRELIABLE, false, 46f, disturbanceLevel = DisturbanceLevel.MILD))
        assertEquals(17, estimateHeadingUncertaintyDeg(SensorAccuracy.UNRELIABLE, false, 46f, disturbanceLevel = DisturbanceLevel.STRONG))
    }

    @Test
    fun headingWarningBanner_dismissesFor10Minutes_andRespectsSettingToggle() {
        var nowMs = fixedNowMs
        val coordinator = CoreHeadingCoordinator(nowMsProvider = { nowMs })

        // Shown for STRONG when setting ON and not dismissed
        assertTrue(
            shouldShowHeadingWarningBanner(
                displayedLevel = DisturbanceLevel.STRONG,
                bannerSettingEnabled = true,
                dismissedUntilMs = coordinator.headingWarningDismissedUntilMs.value,
                nowMs = nowMs,
            ),
        )
        // Never shown for MILD or NONE
        assertFalse(
            shouldShowHeadingWarningBanner(
                displayedLevel = DisturbanceLevel.MILD,
                bannerSettingEnabled = true,
                dismissedUntilMs = 0L,
                nowMs = nowMs,
            ),
        )
        // Never shown during screen-open grace
        assertFalse(
            shouldShowHeadingWarningBanner(
                displayedLevel = DisturbanceLevel.STRONG,
                bannerSettingEnabled = true,
                dismissedUntilMs = 0L,
                nowMs = nowMs,
                inScreenOpenGrace = true,
            ),
        )
        // Setting turned off hides banner
        assertFalse(
            shouldShowHeadingWarningBanner(
                displayedLevel = DisturbanceLevel.STRONG,
                bannerSettingEnabled = false,
                dismissedUntilMs = 0L,
                nowMs = nowMs,
            ),
        )

        // Dismiss hides banner for 10 minutes
        coordinator.dismissHeadingWarningBanner()
        nowMs += 9L * 60_000L + 59_000L
        assertFalse(
            shouldShowHeadingWarningBanner(
                displayedLevel = DisturbanceLevel.STRONG,
                bannerSettingEnabled = true,
                dismissedUntilMs = coordinator.headingWarningDismissedUntilMs.value,
                nowMs = nowMs,
            ),
        )
        nowMs += 2_000L // past 10 minutes
        assertTrue(
            shouldShowHeadingWarningBanner(
                displayedLevel = DisturbanceLevel.STRONG,
                bannerSettingEnabled = true,
                dismissedUntilMs = coordinator.headingWarningDismissedUntilMs.value,
                nowMs = nowMs,
            ),
        )
    }

    @Test
    fun measuredDipComputation_distinguishesNorthernAndSouthernHemispheres() {
        // Device flat facing up: gravity reaction points +Z (0, 0, +9.81)
        // Earth magnetic field pointing North (+Y = 35.4 µT) and Down (-Z = -31.0 µT) -> +41.2° dip
        val northern = computeMeasuredDipAndHorizontalUt(
            magX = 0f,
            magY = 35.4f,
            magZ = -31.0f,
            gravX = 0f,
            gravY = 0f,
            gravZ = 9.81f,
        )
        assertNotNull(northern)
        assertEquals(41.2f, northern?.first ?: 0f, 0.2f)
        assertEquals(35.4f, northern?.second ?: 0f, 0.1f)

        // Southern hemisphere: B points up (+Z = +31.0 µT) -> negative dip
        val southern = computeMeasuredDipAndHorizontalUt(
            magX = 0f,
            magY = 35.4f,
            magZ = 31.0f,
            gravX = 0f,
            gravY = 0f,
            gravZ = 9.81f,
        )
        assertNotNull(southern)
        assertTrue((southern?.first ?: 0f) < -40f)
        assertTrue(abs((southern?.second ?: 0f) - 35.4f) < 0.1f)
    }

    @Test
    fun formatCelestialTurnDirectionLabel_producesUnambiguousLeftAndRightGuidance() {
        assertEquals(
            "Moon, az 268°, alt 13°, 2° left",
            formatCelestialTurnDirectionLabel(
                bodyName = "Moon",
                azimuthDeg = 268f,
                altitudeDeg = 13.2f,
                currentHeadingDeg = 270f,
            ),
        )
        assertEquals(
            "Sun, az 156°, alt 41°, turn 114° right",
            formatCelestialTurnDirectionLabel(
                bodyName = "Sun",
                azimuthDeg = 156f,
                altitudeDeg = 41.4f,
                currentHeadingDeg = 42f,
            ),
        )
        // Cross-0° shortest turn: from 355° to 5° is 10° right
        assertEquals(
            "Moon, az 5°, alt 20°, turn 10° right",
            formatCelestialTurnDirectionLabel(
                bodyName = "Moon",
                azimuthDeg = 5f,
                altitudeDeg = 20f,
                currentHeadingDeg = 355f,
            ),
        )
    }
}
