package com.example

import com.example.sensors.InterferenceDebouncer
import com.example.sensors.LevelMath
import com.example.sensors.MagneticFieldStatus
import com.example.sensors.classifyMagneticFieldUt
import com.example.sensors.computeFieldMagnitudeUt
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
    fun computeFieldMagnitudeUt_computesEuclideanNorm() {
        // 3-4-12? Wait: 30, 40, 0 -> 50 uT
        assertEquals(50f, computeFieldMagnitudeUt(30f, 40f, 0f), 0.001f)
    }

    @Test
    fun interferenceDebouncer_requiresOnePointFiveSecondsBeforeWarning() {
        val debouncer = InterferenceDebouncer(thresholdMs = 1_500L)

        // Abnormal reading starts timer, should not warn immediately
        assertFalse(debouncer.update(90f, nowMs = 1_000L))
        assertFalse(debouncer.update(95f, nowMs = 2_400L))

        // Once 1.5s elapses continuously, warning triggers
        assertTrue(debouncer.update(92f, nowMs = 2_500L))

        // Returning to normal resets state immediately
        assertFalse(debouncer.update(48f, nowMs = 2_600L))
        assertFalse(debouncer.update(90f, nowMs = 3_000L))
    }

    @Test
    fun levelMath_checksOneDegreeTolerance() {
        assertTrue(LevelMath.isLevel(0.5f, -0.8f))
        assertFalse(LevelMath.isLevel(1.5f, 0.0f))
        assertFalse(LevelMath.isLevel(0.0f, -1.2f))
    }
}
