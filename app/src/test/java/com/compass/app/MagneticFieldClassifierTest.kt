package com.compass.app

import com.compass.app.data.InterferenceSensitivity
import com.compass.app.sensors.InterferenceDebouncer
import com.compass.app.sensors.LevelMath
import com.compass.app.sensors.MagneticFieldStatus
import com.compass.app.sensors.SensorAccuracy
import com.compass.app.sensors.classifyMagneticFieldUt
import com.compass.app.sensors.computeFieldMagnitudeUt
import com.compass.app.sensors.estimateHeadingUncertaintyDeg
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MagneticFieldClassifierTest {

    @Test
    fun classifyMagneticFieldUt_distinguishesGoodAndInterferenceRanges() {
        assertEquals(MagneticFieldStatus.GOOD, classifyMagneticFieldUt(25f))
        assertEquals(MagneticFieldStatus.GOOD, classifyMagneticFieldUt(48f))
        assertEquals(MagneticFieldStatus.GOOD, classifyMagneticFieldUt(65f))

        assertEquals(MagneticFieldStatus.INTERFERENCE, classifyMagneticFieldUt(18f))
        assertEquals(MagneticFieldStatus.INTERFERENCE, classifyMagneticFieldUt(82f))
    }

    @Test
    fun classifyMagneticFieldUt_respectsSensitivityLevels() {
        // 72 uT is GOOD at LOW (15..80) but INTERFERENCE at NORMAL (25..65)
        assertEquals(
            MagneticFieldStatus.GOOD,
            classifyMagneticFieldUt(72f, InterferenceSensitivity.LOW),
        )
        assertEquals(
            MagneticFieldStatus.INTERFERENCE,
            classifyMagneticFieldUt(72f, InterferenceSensitivity.NORMAL),
        )
        // 30 uT is GOOD at NORMAL (25..65) but INTERFERENCE at HIGH (32..58)
        assertEquals(
            MagneticFieldStatus.GOOD,
            classifyMagneticFieldUt(30f, InterferenceSensitivity.NORMAL),
        )
        assertEquals(
            MagneticFieldStatus.INTERFERENCE,
            classifyMagneticFieldUt(30f, InterferenceSensitivity.HIGH),
        )
    }

    @Test
    fun computeFieldMagnitudeUt_computesEuclideanNorm() {
        assertEquals(50f, computeFieldMagnitudeUt(30f, 40f, 0f), 0.001f)
    }

    @Test
    fun interferenceDebouncer_requiresThresholdDurationAndHonorsEnabledFlag() {
        val debouncer = InterferenceDebouncer(thresholdMs = 1_500L)

        // Abnormal reading starts timer, should not warn immediately
        assertFalse(debouncer.update(90f, nowMs = 1_000L))
        assertFalse(debouncer.update(95f, nowMs = 2_400L))

        // Once 1.5s elapses continuously, warning triggers
        assertTrue(debouncer.update(92f, nowMs = 2_500L))

        // Disabling resets and clears any warning
        assertFalse(debouncer.update(92f, nowMs = 2_600L, enabled = false))

        // Re-enabling starts timer fresh
        assertFalse(debouncer.update(90f, nowMs = 3_000L, enabled = true))
        assertTrue(debouncer.update(90f, nowMs = 4_500L, enabled = true))

        // Returning to normal resets state immediately
        assertFalse(debouncer.update(48f, nowMs = 4_600L))
        assertFalse(debouncer.update(90f, nowMs = 5_000L))
    }

    @Test
    fun classifyMagneticFieldUt_andDebouncer_handleNonFiniteOrNegativeSafely() {
        assertEquals(MagneticFieldStatus.INVALID, classifyMagneticFieldUt(Float.NaN))
        assertEquals(MagneticFieldStatus.INVALID, classifyMagneticFieldUt(Float.POSITIVE_INFINITY))
        assertEquals(MagneticFieldStatus.INVALID, classifyMagneticFieldUt(Float.NEGATIVE_INFINITY))
        assertEquals(MagneticFieldStatus.INVALID, classifyMagneticFieldUt(-5f))

        val debouncer = InterferenceDebouncer(thresholdMs = 1_500L)
        assertFalse(debouncer.update(Float.NaN, nowMs = 1_000L))
        assertFalse(debouncer.update(Float.NaN, nowMs = 5_000L))
        assertFalse(debouncer.update(90f, nowMs = 6_000L))
        debouncer.reset()
        assertFalse(debouncer.update(90f, nowMs = 7_500L))
    }

    @Test
    fun estimateHeadingUncertaintyDeg_followsExactAccuracyAndDisturbanceFormula() {
        val uncNone = estimateHeadingUncertaintyDeg(
            accuracy = SensorAccuracy.HIGH,
            isMagneticInterference = false,
            fieldMagnitudeUt = 72f,
            headingJitterDeg = 0f,
            sensitivity = InterferenceSensitivity.NORMAL,
            disturbanceLevel = com.compass.app.sensors.DisturbanceLevel.NONE,
        )
        val uncMild = estimateHeadingUncertaintyDeg(
            accuracy = SensorAccuracy.HIGH,
            isMagneticInterference = false,
            fieldMagnitudeUt = 72f,
            headingJitterDeg = 0f,
            sensitivity = InterferenceSensitivity.NORMAL,
            disturbanceLevel = com.compass.app.sensors.DisturbanceLevel.MILD,
        )
        val uncStrong = estimateHeadingUncertaintyDeg(
            accuracy = SensorAccuracy.HIGH,
            isMagneticInterference = false,
            fieldMagnitudeUt = 72f,
            headingJitterDeg = 0f,
            sensitivity = InterferenceSensitivity.NORMAL,
            disturbanceLevel = com.compass.app.sensors.DisturbanceLevel.STRONG,
        )
        assertEquals(3, uncNone)
        assertEquals(6, uncMild)
        assertEquals(10, uncStrong)
    }

    @Test
    fun levelMath_checksOneDegreeTolerance() {
        assertTrue(LevelMath.isLevel(0.5f, -0.8f))
        assertFalse(LevelMath.isLevel(1.5f, 0.0f))
        assertFalse(LevelMath.isLevel(0.0f, -1.2f))
    }
}
