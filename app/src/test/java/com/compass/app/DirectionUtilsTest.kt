package com.compass.app

import com.compass.app.data.HeadingSmoothing
import com.compass.app.utils.DirectionUtils
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DirectionUtilsTest {

    @Test
    fun normalizeAngle_handlesNegativeAndOverflowAngles() {
        assertEquals(0f, DirectionUtils.normalizeAngle(360f), 0.001f)
        assertEquals(350f, DirectionUtils.normalizeAngle(-10f), 0.001f)
        assertEquals(45f, DirectionUtils.normalizeAngle(405f), 0.001f)
    }

    @Test
    fun shortestAngleDelta_crossesWraparoundSmoothly() {
        assertEquals(4f, DirectionUtils.shortestAngleDelta(358f, 2f), 0.001f)
        assertEquals(-4f, DirectionUtils.shortestAngleDelta(2f, 358f), 0.001f)
    }

    @Test
    fun applyCircularLowPassFilter_doesNotJumpAcross360Boundary() {
        val smoothed = DirectionUtils.applyCircularLowPassFilter(
            previous = 359f,
            target = 1f,
            alpha = 0.5f,
        )
        assertEquals(0f, smoothed, 0.001f)

        val smoothedBack = DirectionUtils.applyCircularLowPassFilter(
            previous = 1f,
            target = 359f,
            alpha = 0.5f,
        )
        assertEquals(0f, smoothedBack, 0.001f)
    }

    @Test
    fun applyAdaptiveCircularFilter_fastChangeFollowsQuicklyAcrossAllSmoothingSettings() {
        // 30° jump (> 8° threshold) should move immediately with high alpha (~0.75 at 20ms)
        val lowSetting = DirectionUtils.applyAdaptiveCircularFilter(
            previous = 10f,
            target = 40f,
            stillAlpha = HeadingSmoothing.LOW.stillAlpha,
            deltaTimeMs = 20L,
        )
        val mediumSetting = DirectionUtils.applyAdaptiveCircularFilter(
            previous = 10f,
            target = 40f,
            stillAlpha = HeadingSmoothing.MEDIUM.stillAlpha,
            deltaTimeMs = 20L,
        )
        val highSetting = DirectionUtils.applyAdaptiveCircularFilter(
            previous = 10f,
            target = 40f,
            stillAlpha = HeadingSmoothing.HIGH.stillAlpha,
            deltaTimeMs = 20L,
        )

        assertEquals(32.5f, lowSetting, 0.05f)
        assertEquals(32.5f, mediumSetting, 0.05f)
        assertEquals(32.5f, highSetting, 0.05f)
    }

    @Test
    fun applyAdaptiveCircularFilter_smallChangeIsDampedByStillSmoothingSetting() {
        // 1.0° change (< 1.5° threshold) should use the low stillAlpha to damp jitter
        val lowDamping = DirectionUtils.applyAdaptiveCircularFilter(
            previous = 100f,
            target = 101f,
            stillAlpha = HeadingSmoothing.LOW.stillAlpha,
            deltaTimeMs = 20L,
        )
        val mediumDamping = DirectionUtils.applyAdaptiveCircularFilter(
            previous = 100f,
            target = 101f,
            stillAlpha = HeadingSmoothing.MEDIUM.stillAlpha,
            deltaTimeMs = 20L,
        )
        val highDamping = DirectionUtils.applyAdaptiveCircularFilter(
            previous = 100f,
            target = 101f,
            stillAlpha = HeadingSmoothing.HIGH.stillAlpha,
            deltaTimeMs = 20L,
        )

        assertEquals(100.22f, lowDamping, 0.01f)
        assertEquals(100.10f, mediumDamping, 0.01f)
        assertEquals(100.05f, highDamping, 0.01f)
        assertTrue(highDamping < mediumDamping && mediumDamping < lowDamping)
    }

    @Test
    fun applyAdaptiveCircularFilter_wraparoundMovesPlus2DegreesNotMinus358() {
        val result = DirectionUtils.applyAdaptiveCircularFilter(
            previous = 359f,
            target = 1f,
            stillAlpha = HeadingSmoothing.MEDIUM.stillAlpha,
            deltaTimeMs = 20L,
        )
        val signedStep = DirectionUtils.shortestAngleDelta(359f, result)
        assertTrue("Expected positive clockwise step across 360°, got $signedStep", signedStep > 0f && signedStep < 2f)

        // Fast clockwise turn across 355° -> 15° (+20°) should cross 0° cleanly
        val fastWrap = DirectionUtils.applyAdaptiveCircularFilter(
            previous = 355f,
            target = 15f,
            stillAlpha = HeadingSmoothing.HIGH.stillAlpha,
            deltaTimeMs = 20L,
        )
        assertEquals(10f, fastWrap, 0.05f)
    }

    @Test
    fun applyAdaptiveCircularFilter_scalesWithElapsedTime() {
        val shortStep = DirectionUtils.applyAdaptiveCircularFilter(
            previous = 50f,
            target = 51f,
            stillAlpha = 0.10f,
            deltaTimeMs = 20L,
        )
        val longerStep = DirectionUtils.applyAdaptiveCircularFilter(
            previous = 50f,
            target = 51f,
            stillAlpha = 0.10f,
            deltaTimeMs = 60L,
        )
        assertTrue(longerStep > shortStep)
    }

    @Test
    fun unwrapAngle_avoidsBackwardSpinOnWraparound() {
        val step1 = DirectionUtils.unwrapAngle(358f, 2f)
        assertEquals(362f, step1, 0.001f)

        val step2 = DirectionUtils.unwrapAngle(step1, 359f)
        assertEquals(359f, step2, 0.001f)
        assertTrue(step2 < step1)
    }

    @Test
    fun getCardinalDirection_maps16PointCompassAccurately() {
        assertEquals("N", DirectionUtils.getCardinalDirection(0f))
        assertEquals("N", DirectionUtils.getCardinalDirection(359f))
        assertEquals("NNE", DirectionUtils.getCardinalDirection(22.5f))
        assertEquals("E", DirectionUtils.getCardinalDirection(90f))
        assertEquals("S", DirectionUtils.getCardinalDirection(180f))
        assertEquals("W", DirectionUtils.getCardinalDirection(274f))
        assertEquals("NNW", DirectionUtils.getCardinalDirection(337.5f))
    }

    @Test
    fun calculateBearingDeviation_handlesWraparoundAndTurnDirections() {
        // Locked 350°, current 2° -> drifted +12° clockwise -> turn left
        val leftAcrossNorth = DirectionUtils.calculateBearingDeviation(
            currentHeadingDegrees = 2f,
            lockedBearingDegrees = 350f,
        )
        assertEquals(12, leftAcrossNorth.roundedDegrees)
        assertEquals(DirectionUtils.TurnDirection.TURN_LEFT, leftAcrossNorth.turnDirection)

        // Locked 1°, current 359° -> drifted -2° counter-clockwise -> turn right
        val rightAcrossNorth = DirectionUtils.calculateBearingDeviation(
            currentHeadingDegrees = 359f,
            lockedBearingDegrees = 1f,
        )
        assertEquals(-2, rightAcrossNorth.roundedDegrees)
        assertEquals(DirectionUtils.TurnDirection.TURN_RIGHT, rightAcrossNorth.turnDirection)

        // Within 0.5° across 0° -> On course
        val onCourse = DirectionUtils.calculateBearingDeviation(
            currentHeadingDegrees = 0.2f,
            lockedBearingDegrees = 359.9f,
        )
        assertEquals(0, onCourse.roundedDegrees)
        assertEquals(DirectionUtils.TurnDirection.ON_COURSE, onCourse.turnDirection)
    }
}
