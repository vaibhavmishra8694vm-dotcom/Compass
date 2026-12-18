package com.compass.app

import com.compass.app.utils.ArProjectionUtils
import com.compass.app.utils.DirectionUtils
import com.compass.app.utils.OffscreenDirection
import com.compass.app.utils.SkyDisplayRotation
import com.compass.app.utils.SkyQuaternion
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ArProjectionUtilsTest {

    @Test
    fun projectBearingToScreenX_centersAndMapsWithinFieldOfView() {
        val center = ArProjectionUtils.projectBearingToScreenX(
            targetBearingDegrees = 120f,
            headingDegrees = 120f,
            horizontalFovDegrees = 60f,
            viewportWidthPx = 1000f,
        )
        assertTrue(center.isOnScreen)
        assertNull(center.offscreenDirection)
        assertEquals(0.5f, center.normalizedX, 0.001f)
        assertEquals(500f, center.xPx, 0.1f)

        val quarterRight = ArProjectionUtils.projectBearingToScreenX(
            targetBearingDegrees = 135f,
            headingDegrees = 120f,
            horizontalFovDegrees = 60f,
            viewportWidthPx = 1000f,
        )
        assertTrue(quarterRight.isOnScreen)
        assertEquals(0.75f, quarterRight.normalizedX, 0.001f)
        assertEquals(750f, quarterRight.xPx, 0.1f)

        val leftEdge = ArProjectionUtils.projectBearingToScreenX(
            targetBearingDegrees = 90f,
            headingDegrees = 120f,
            horizontalFovDegrees = 60f,
            viewportWidthPx = 1000f,
        )
        assertTrue(leftEdge.isOnScreen)
        assertEquals(0.0f, leftEdge.normalizedX, 0.001f)
        assertEquals(0f, leftEdge.xPx, 0.1f)
    }

    @Test
    fun projectBearingToScreenX_handles359To0WraparoundCleanly() {
        val clockwiseAcrossNorth = ArProjectionUtils.projectBearingToScreenX(
            targetBearingDegrees = 2f,
            headingDegrees = 359f,
            horizontalFovDegrees = 60f,
            viewportWidthPx = 1000f,
        )
        assertTrue(clockwiseAcrossNorth.isOnScreen)
        assertNull(clockwiseAcrossNorth.offscreenDirection)
        assertEquals(3f, clockwiseAcrossNorth.signedDeltaDegrees, 0.001f)
        assertEquals(0.55f, clockwiseAcrossNorth.normalizedX, 0.001f)
        assertEquals(550f, clockwiseAcrossNorth.xPx, 0.1f)

        val counterClockwiseAcrossNorth = ArProjectionUtils.projectBearingToScreenX(
            targetBearingDegrees = 359f,
            headingDegrees = 2f,
            horizontalFovDegrees = 60f,
            viewportWidthPx = 1000f,
        )
        assertTrue(counterClockwiseAcrossNorth.isOnScreen)
        assertNull(counterClockwiseAcrossNorth.offscreenDirection)
        assertEquals(-3f, counterClockwiseAcrossNorth.signedDeltaDegrees, 0.001f)
        assertEquals(0.45f, counterClockwiseAcrossNorth.normalizedX, 0.001f)
        assertEquals(450f, counterClockwiseAcrossNorth.xPx, 0.1f)
    }

    @Test
    fun projectBearingToScreenX_detectsOffscreenEdgeArrowDirectionsIncludingWraparound() {
        // Heading 350°, target 40° -> +50° clockwise (> 30° half-FOV) -> turn RIGHT
        val offscreenRight = ArProjectionUtils.projectBearingToScreenX(
            targetBearingDegrees = 40f,
            headingDegrees = 350f,
            horizontalFovDegrees = 60f,
            viewportWidthPx = 1000f,
        )
        assertFalse(offscreenRight.isOnScreen)
        assertEquals(OffscreenDirection.RIGHT, offscreenRight.offscreenDirection)
        assertEquals(50f, offscreenRight.signedDeltaDegrees, 0.001f)

        // Heading 10°, target 310° -> -60° counter-clockwise (< -30° half-FOV) -> turn LEFT
        val offscreenLeft = ArProjectionUtils.projectBearingToScreenX(
            targetBearingDegrees = 310f,
            headingDegrees = 10f,
            horizontalFovDegrees = 60f,
            viewportWidthPx = 1000f,
        )
        assertFalse(offscreenLeft.isOnScreen)
        assertEquals(OffscreenDirection.LEFT, offscreenLeft.offscreenDirection)
        assertEquals(-60f, offscreenLeft.signedDeltaDegrees, 0.001f)
    }

    @Test
    fun projectSphericalPoint_mapsElevationAbovePitchUpwardOnScreen() {
        val above = ArProjectionUtils.projectSphericalPoint(
            targetBearingDegrees = 180f,
            targetAltitudeDegrees = 25f,
            headingDegrees = 180f,
            cameraPitchDegrees = 10f,
            horizontalFovDegrees = 60f,
            verticalFovDegrees = 60f,
            viewportWidthPx = 1000f,
            viewportHeightPx = 2000f,
        )
        assertTrue(above.isVerticallyInView)
        assertEquals(0.25f, above.normalizedY, 0.001f)
        assertEquals(500f, above.yPx, 0.1f)
    }

    @Test
    fun computeEffectiveFovDegrees_accountsForPortraitCroppingAndFallsBackSafely() {
        val (fallbackH, fallbackV) = ArProjectionUtils.computeEffectiveFovDegrees(
            sensorWidthMm = 0f,
            sensorHeightMm = 0f,
            focalLengthMm = 0f,
            viewWidthPx = 1080f,
            viewHeightPx = 1920f,
            sensorOrientationDeg = 90,
        )
        assertEquals(ArProjectionUtils.DEFAULT_HORIZONTAL_FOV_DEG, fallbackH, 0.001f)
        assertEquals(ArProjectionUtils.DEFAULT_VERTICAL_FOV_DEG, fallbackV, 0.001f)

        // Standard 4:3 landscape sensor rotated 90° into portrait 9:16 PreviewView
        val (hFov, vFov) = ArProjectionUtils.computeEffectiveFovDegrees(
            sensorWidthMm = 6.4f,
            sensorHeightMm = 4.8f,
            focalLengthMm = 4.5f,
            viewWidthPx = 1080f,
            viewHeightPx = 1920f,
            sensorOrientationDeg = 90,
        )
        assertTrue(hFov in 35f..65f)
        assertTrue(vFov > hFov)
    }

    @Test
    fun projectEnuRectilinear_centersHighAltitudeMoonAndAppliesCosAltConvergence() {
        val basis = ArProjectionUtils.basisFromHeadingPitchRoll(
            headingDegrees = 150f,
            cameraPitchDegrees = 60f,
            cameraRollDegrees = 0f,
        )
        val exactCenter = ArProjectionUtils.projectEnuRectilinear(
            targetBearingDegrees = 150f,
            targetAltitudeDegrees = 60f,
            basis = basis,
            horizontalFovDegrees = 60f,
            verticalFovDegrees = 75f,
            viewportWidthPx = 1080f,
            viewportHeightPx = 1920f,
        )
        assertTrue(exactCenter.horizontal.isOnScreen)
        assertTrue(exactCenter.isVerticallyInView)
        assertEquals(0.5f, exactCenter.horizontal.normalizedX, 0.002f)
        assertEquals(0.5f, exactCenter.normalizedY, 0.002f)
        assertEquals(0f, exactCenter.horizontal.signedDeltaDegrees, 0.05f)

        // At 60° elevation, +20° azimuth difference corresponds to ~10° true sky separation (cos 60° = 0.5)
        val offsetMoon = ArProjectionUtils.projectEnuRectilinear(
            targetBearingDegrees = 170f,
            targetAltitudeDegrees = 60f,
            basis = basis,
            horizontalFovDegrees = 60f,
            verticalFovDegrees = 75f,
            viewportWidthPx = 1080f,
            viewportHeightPx = 1920f,
        )
        assertTrue(offsetMoon.horizontal.isOnScreen)
        assertTrue("Expected true sky turn ~10° due to cos(60°), got ${offsetMoon.horizontal.signedDeltaDegrees}",
            offsetMoon.horizontal.signedDeltaDegrees in 8.5f..11.5f)
    }

    @Test
    fun projectEnuRectilinear_remainsCenteredUnderDeviceRollAndTiltsOffAxisPoints() {
        val rolledBasis = ArProjectionUtils.basisFromHeadingPitchRoll(
            headingDegrees = 90f,
            cameraPitchDegrees = 30f,
            cameraRollDegrees = 30f,
        )
        val centerUnderRoll = ArProjectionUtils.projectEnuRectilinear(
            targetBearingDegrees = 90f,
            targetAltitudeDegrees = 30f,
            basis = rolledBasis,
            horizontalFovDegrees = 60f,
            verticalFovDegrees = 75f,
            viewportWidthPx = 1080f,
            viewportHeightPx = 1920f,
        )
        assertEquals(0.5f, centerUnderRoll.horizontal.normalizedX, 0.002f)
        assertEquals(0.5f, centerUnderRoll.normalizedY, 0.002f)

        // Point directly higher in altitude (40° vs 30°) shifts left in a clockwise-rolled frame
        val higherPoint = ArProjectionUtils.projectEnuRectilinear(
            targetBearingDegrees = 90f,
            targetAltitudeDegrees = 40f,
            basis = rolledBasis,
            horizontalFovDegrees = 60f,
            verticalFovDegrees = 75f,
            viewportWidthPx = 1080f,
            viewportHeightPx = 1920f,
        )
        assertTrue(higherPoint.horizontal.normalizedX < 0.5f)
        assertTrue(higherPoint.normalizedY < 0.5f)
    }

    @Test
    fun projectHorizonBearingRectilinear_andZoomRotationFov_behaveAccurately() {
        val acrossNorth = ArProjectionUtils.projectHorizonBearingRectilinear(
            targetBearingDegrees = 2f,
            headingDegrees = 359f,
            horizontalFovDegrees = 60f,
            viewportWidthPx = 1000f,
        )
        assertTrue(acrossNorth.isOnScreen)
        assertEquals(3f, acrossNorth.signedDeltaDegrees, 0.001f)
        assertTrue(acrossNorth.normalizedX > 0.5f && acrossNorth.normalizedX < 0.6f)

        val (fov1x, _) = ArProjectionUtils.computeEffectiveFovDegrees(
            sensorWidthMm = 6.4f,
            sensorHeightMm = 4.8f,
            focalLengthMm = 4.5f,
            viewWidthPx = 1920f,
            viewHeightPx = 1080f,
            sensorOrientationDeg = 90,
            displayRotationDeg = 90,
            zoomRatio = 1f,
        )
        val (fov2x, _) = ArProjectionUtils.computeEffectiveFovDegrees(
            sensorWidthMm = 6.4f,
            sensorHeightMm = 4.8f,
            focalLengthMm = 4.5f,
            viewWidthPx = 1920f,
            viewHeightPx = 1080f,
            sensorOrientationDeg = 90,
            displayRotationDeg = 90,
            zoomRatio = 2f,
        )
        assertTrue("2x zoom FOV ($fov2x) must be narrower than 1x FOV ($fov1x)", fov2x < fov1x)
    }

    @Test
    fun computeEffectiveFovDegrees_accountsForTwoStageStreamCropping() {
        // 4:3 sensor rotated portrait -> sensorAspect 0.75
        // Camera2 picks 16:9 stream (portrait streamAspect = 9/16 = 0.5625)
        // PreviewView displays at 4:3 (viewAspect = 0.75) -> PreviewView must crop height back to 4:3
        val (uncroppedH, uncroppedV) = ArProjectionUtils.computeEffectiveFovDegrees(
            sensorWidthMm = 6.4f,
            sensorHeightMm = 4.8f,
            focalLengthMm = 4.5f,
            viewWidthPx = 900f,
            viewHeightPx = 1200f,
            sensorOrientationDeg = 90,
            streamAspect = null,
        )
        val (twoStageH, twoStageV) = ArProjectionUtils.computeEffectiveFovDegrees(
            sensorWidthMm = 6.4f,
            sensorHeightMm = 4.8f,
            focalLengthMm = 4.5f,
            viewWidthPx = 900f,
            viewHeightPx = 1200f,
            sensorOrientationDeg = 90,
            streamAspect = 9f / 16f,
        )
        assertTrue("Stream pre-crop narrows H-FOV ($twoStageH < $uncroppedH)", twoStageH < uncroppedH - 5f)
        assertTrue("PreviewView center-crop narrows V-FOV ($twoStageV < $uncroppedV)", twoStageV < uncroppedV - 5f)
    }

    @Test
    fun projectEnuRectilinear_centersAcrossZenithPortraitLandscapeAndDeclinationModes() {
        val decl = -7.5f
        val trueAzTarget = 2.0f
        val magAzLook = DirectionUtils.normalizeAngle(trueAzTarget - decl) // 9.5° magnetic when true = 2.0°

        // Camera physically looking at magnetic azimuth 9.5°, elevation 82° (near zenith)
        val magQuat = SkyQuaternion.fromUprightLookAzAlt(magAzLook.toDouble(), 82.0)

        // Mode 1: True North active -> basis yaw-shifted by decl, celestial target uses trueAzTarget
        val trueBasis = (SkyQuaternion.fromYawClockwiseDeg(decl.toDouble()) * magQuat)
            .toCameraBasisEnu(SkyDisplayRotation.ROTATION_0)
        val projTrue = ArProjectionUtils.projectEnuRectilinear(
            targetBearingDegrees = trueAzTarget,
            targetAltitudeDegrees = 82f,
            basis = trueBasis,
            horizontalFovDegrees = 55f,
            verticalFovDegrees = 70f,
            viewportWidthPx = 1080f,
            viewportHeightPx = 1920f,
        )
        assertEquals(0.5f, projTrue.horizontal.normalizedX, 0.002f)
        assertEquals(0.5f, projTrue.normalizedY, 0.002f)

        // Mode 2: Magnetic North active -> raw mag basis, celestial target converted via toDialAzimuth(true - decl)
        val magBasis = magQuat.toCameraBasisEnu(SkyDisplayRotation.ROTATION_0)
        val projMag = ArProjectionUtils.projectEnuRectilinear(
            targetBearingDegrees = DirectionUtils.normalizeAngle(trueAzTarget - decl),
            targetAltitudeDegrees = 82f,
            basis = magBasis,
            horizontalFovDegrees = 55f,
            verticalFovDegrees = 70f,
            viewportWidthPx = 1080f,
            viewportHeightPx = 1920f,
        )
        assertEquals(0.5f, projMag.horizontal.normalizedX, 0.002f)
        assertEquals(0.5f, projMag.normalizedY, 0.002f)

        // An off-center body (+10° E/R, +5° higher alt) must project to identical screen pixels in BOTH modes
        val offTrue = ArProjectionUtils.projectEnuRectilinear(
            targetBearingDegrees = 12f,
            targetAltitudeDegrees = 87f,
            basis = trueBasis,
            horizontalFovDegrees = 55f,
            verticalFovDegrees = 70f,
            viewportWidthPx = 1080f,
            viewportHeightPx = 1920f,
        )
        val offMag = ArProjectionUtils.projectEnuRectilinear(
            targetBearingDegrees = DirectionUtils.normalizeAngle(12f - decl),
            targetAltitudeDegrees = 87f,
            basis = magBasis,
            horizontalFovDegrees = 55f,
            verticalFovDegrees = 70f,
            viewportWidthPx = 1080f,
            viewportHeightPx = 1920f,
        )
        assertEquals(offTrue.horizontal.xPx, offMag.horizontal.xPx, 0.2f)
        assertEquals(offTrue.yPx, offMag.yPx, 0.2f)
    }
}

