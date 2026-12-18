package com.compass.app

import com.compass.app.core.heading.CoreHeadingCoordinator
import com.compass.app.data.NorthMode
import com.compass.app.sensors.ArAlignmentRecord
import com.compass.app.sensors.CalibrationHygieneConstants
import com.compass.app.sensors.CompassCalibrationRecord
import com.compass.app.sensors.CompassSensorStatus
import com.compass.app.sensors.SensorAccuracy
import com.compass.app.sensors.applyArOffsetToCompassIfOptedIn
import com.compass.app.sensors.clampArAlignmentOffsetDeg
import com.compass.app.sensors.computeMeasuredDipAndHorizontalUt
import com.compass.app.sensors.effectiveArAlignmentDeg
import com.compass.app.sensors.estimateHeadingUncertaintyDeg
import com.compass.app.sensors.evaluateMagneticDisturbance
import com.compass.app.sensors.formatCelestialTurnDirectionLabel
import com.compass.app.sensors.isCompassBiasValidForUse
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

    @Test
    fun disturbanceDetector_triggersOnFieldDipOrMethodDisagreement_andWidensUncertainty() {
        val expectedNewDelhi = ExpectedGeomagneticField(
            totalIntensityUt = 47.0f,
            horizontalStrengthUt = 35.4f,
            inclinationDipDeg = 41.2f,
            declinationDeg = 1.1f,
        )

        val clean = evaluateMagneticDisturbance(
            measuredTotalUt = 46.8f,
            measuredDipDeg = 42.0f,
            expectedField = expectedNewDelhi,
            rvVsAccelMagDeltaDeg = 1.8f,
        )
        assertFalse(clean.isDisturbed)
        assertNull(clean.message)

        // 1. Total field > 15% off expected
        val fieldShock = evaluateMagneticDisturbance(
            measuredTotalUt = 60.0f, // +27.6%
            measuredDipDeg = 41.0f,
            expectedField = expectedNewDelhi,
            rvVsAccelMagDeltaDeg = 1.0f,
        )
        assertTrue(fieldShock.isDisturbed)
        assertTrue(fieldShock.fieldAnomaly)
        assertEquals(CalibrationHygieneConstants.DISTURBANCE_WARNING_TEXT, fieldShock.message)

        // 2. Dip > 8° off expected
        val dipAnomaly = evaluateMagneticDisturbance(
            measuredTotalUt = 47.0f,
            measuredDipDeg = 53.0f, // +11.8°
            expectedField = expectedNewDelhi,
            rvVsAccelMagDeltaDeg = 1.0f,
        )
        assertTrue(dipAnomaly.isDisturbed)
        assertTrue(dipAnomaly.dipAnomaly)

        // 3. Method disagreement RV vs Accel+Mag > 5°
        val methodMismatch = evaluateMagneticDisturbance(
            measuredTotalUt = 47.0f,
            measuredDipDeg = 41.0f,
            expectedField = expectedNewDelhi,
            rvVsAccelMagDeltaDeg = 7.5f,
        )
        assertTrue(methodMismatch.isDisturbed)
        assertTrue(methodMismatch.methodAnomaly)

        // Uncertainty estimator floor widens to >= 15° when disturbed
        val normalUncertainty = estimateHeadingUncertaintyDeg(
            accuracy = SensorAccuracy.HIGH,
            isMagneticInterference = false,
            fieldMagnitudeUt = 47.0f,
            headingJitterDeg = 0.5f,
            isDisturbed = false,
        )
        val disturbedUncertainty = estimateHeadingUncertaintyDeg(
            accuracy = SensorAccuracy.HIGH,
            isMagneticInterference = false,
            fieldMagnitudeUt = 47.0f,
            headingJitterDeg = 0.5f,
            isDisturbed = true,
        )
        assertTrue(normalUncertainty <= 5)
        assertTrue(disturbedUncertainty >= 15)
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
