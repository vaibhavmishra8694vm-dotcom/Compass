package com.compass.app

import com.compass.app.data.HeadingSmoothing
import com.compass.app.utils.EnuVec3
import com.compass.app.utils.ManualSkyCameraState
import com.compass.app.utils.SkyDisplayRotation
import com.compass.app.utils.SkyNorthEdgeMath
import com.compass.app.utils.SkyOrientationPipeline
import com.compass.app.utils.SkyProjectionAndEvents
import com.compass.app.utils.SkyQuaternion
import com.compass.app.utils.SkyQuaternionSmoother
import com.compass.app.utils.SkyYawAlignmentTracker
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

/**
 * Pure-JVM unit tests (zero Android dependency) verifying singularity-free 3D sky orientation,
 * quaternion smoothing, True-North yaw freezing near the zenith, display rotation remapping,
 * manual vector panning, and screen-edge North indicator geometry.
 */
class SkyOrientationAndProjectionTest {

    private val width = 1080f
    private val height = 1920f
    private val fovDeg = 65.0

    /**
     * Builds a physically continuous device-to-world ENU rotation matrix for pitching the phone
     * from upright facing North (pitchDeg = 0°) through straight up at zenith (pitchDeg = 90°)
     * and past vertical (pitchDeg = 100°), rotating cleanly about the East (+X) axis.
     */
    private fun portraitPitchMatrixEnu(pitchDeg: Double, yawClockwiseDeg: Double = 0.0): DoubleArray {
        val p = Math.toRadians(pitchDeg)
        val cP = cos(p)
        val sP = sin(p)

        // At pitch = 0 facing North:
        //   col0 (+X_dev, right) = East  (1, 0, 0)
        //   col1 (+Y_dev, top)   = Up    (0, 0, 1) -> rotates toward South (0, -sP, cP)
        //   col2 (+Z_dev, front) = South (0, -1, 0) -> rotates toward Down (0, -cP, -sP)
        // Back camera (-Z_dev) = (0, cP, sP): North at 0°, Zenith at 90°, 10° South of Zenith at 100°.
        val col0 = EnuVec3(1.0, 0.0, 0.0).rotateYawClockwiseDeg(yawClockwiseDeg)
        val col1 = EnuVec3(0.0, -sP, cP).rotateYawClockwiseDeg(yawClockwiseDeg)
        val col2 = EnuVec3(0.0, -cP, -sP).rotateYawClockwiseDeg(yawClockwiseDeg)

        return doubleArrayOf(
            col0.e, col1.e, col2.e,
            col0.n, col1.n, col2.n,
            col0.u, col1.u, col2.u,
        )
    }

    // (a) When the phone points straight up, the zenith point projects to the screen center.
    @Test
    fun zenithProjectsToScreenCenterWhenPointingStraightUp() {
        val m = portraitPitchMatrixEnu(pitchDeg = 90.0)
        val cam = SkyProjectionAndEvents.StereographicCamera.fromRotationMatrixEnu(
            rotationMatrixEnu = m,
            displayRotation = SkyDisplayRotation.ROTATION_0,
            fovDeg = fovDeg,
            width = width,
            height = height,
        )
        val xy = FloatArray(2)
        for (az in listOf(0.0, 45.0, 137.5, 270.0, 359.9)) {
            val visible = cam.projectAzAlt(az, 90.0, xy)
            assertTrue("Zenith should be visible for az=$az", visible)
            assertEquals("Zenith X should be screen center", width * 0.5f, xy[0], 1e-2f)
            assertEquals("Zenith Y should be screen center", height * 0.5f, xy[1], 1e-2f)
        }
    }

    // (b) Sweep pitch from 80° to 100° through vertical in 0.5° steps: sky points move continuously
    //     with no jump larger than the expected step and no upside-down flip.
    @Test
    fun pitchSweep80To100ThroughZenithIsContinuousWithoutFlip() {
        val skyPoints = listOf(
            0.0 to 85.0,
            90.0 to 80.0,
            180.0 to 85.0,
            270.0 to 82.0,
            45.0 to 75.0,
        )
        val prevPositions = Array(skyPoints.size) { FloatArray(2) }
        val curPositions = Array(skyPoints.size) { FloatArray(2) }
        var prevHandednessSign = 0.0

        // Expected displacement per 0.5° step on 1080x1920 at 65° FOV is ~8.3 px; allow generous 22 px cap
        // (an Euler flip jumps > 200 px).
        val maxAllowedStepPx = 22.0

        val steps = 40 // 80.0 to 100.0 in 0.5° steps
        for (step in 0..steps) {
            val pitchDeg = 80.0 + step * 0.5
            val m = portraitPitchMatrixEnu(pitchDeg = pitchDeg)
            val q = SkyQuaternion.fromRotationMatrix(m)
            val cam = SkyProjectionAndEvents.StereographicCamera.fromQuaternionEnu(
                worldQuaternion = q,
                displayRotation = SkyDisplayRotation.ROTATION_0,
                fovDeg = fovDeg,
                width = width,
                height = height,
            )

            for (i in skyPoints.indices) {
                val (az, alt) = skyPoints[i]
                val vis = cam.projectAzAlt(az, alt, curPositions[i], marginPx = 200f)
                assertTrue("Sky point $i should remain visible at pitch=$pitchDeg", vis)

                if (step > 0) {
                    val jumpPx = hypot(
                        (curPositions[i][0] - prevPositions[i][0]).toDouble(),
                        (curPositions[i][1] - prevPositions[i][1]).toDouble(),
                    )
                    assertTrue(
                        "Jump of $jumpPx px at pitch=$pitchDeg for point $i exceeded $maxAllowedStepPx px",
                        jumpPx <= maxAllowedStepPx,
                    )
                }
                prevPositions[i][0] = curPositions[i][0]
                prevPositions[i][1] = curPositions[i][1]
            }

            // Check triangle orientation (points 0, 1, 2) never flips sign across zenith
            val ax = (curPositions[1][0] - curPositions[0][0]).toDouble()
            val ay = (curPositions[1][1] - curPositions[0][1]).toDouble()
            val bx = (curPositions[2][0] - curPositions[0][0]).toDouble()
            val by = (curPositions[2][1] - curPositions[0][1]).toDouble()
            val cross = ax * by - ay * bx
            if (step == 0) {
                prevHandednessSign = cross
                assertTrue("Triangle area should be non-zero", abs(cross) > 100.0)
            } else {
                assertTrue(
                    "Sky triangle flipped upside down at pitch=$pitchDeg (cross=$cross vs $prevHandednessSign)",
                    cross * prevHandednessSign > 0.0,
                )
            }
        }
    }

    // (c) Same sky point does not flip or jump when azimuth wraps from 359° to 0°.
    @Test
    fun azimuthWrap359To0DoesNotFlipSkyPoint() {
        val targetAz = 0.25
        val targetAlt = 40.0
        val pipeline = SkyOrientationPipeline()
        val xy = FloatArray(2)
        var prevX = 0f
        var prevY = 0f

        val azimuthSteps = (0..20).map { i -> (355.0 + i * 0.5) % 360.0 }
        for ((idx, az) in azimuthSteps.withIndex()) {
            val rawMatrix = portraitPitchMatrixEnu(pitchDeg = 40.0, yawClockwiseDeg = az)
            val out = pipeline.update(
                rawRotationMatrix = rawMatrix,
                compassAzimuthDeg = az,
                smoothing = HeadingSmoothing.LOW,
                displayRotation = SkyDisplayRotation.ROTATION_0,
            )
            val cam = SkyProjectionAndEvents.StereographicCamera.fromQuaternionEnu(
                worldQuaternion = out.worldQuaternion,
                displayRotation = SkyDisplayRotation.ROTATION_0,
                fovDeg = fovDeg,
                width = width,
                height = height,
            )
            assertTrue("Target should remain visible across 359->0 wrap (az=$az)", cam.projectAzAlt(targetAz, targetAlt, xy))
            if (idx > 0) {
                val stepPx = hypot((xy[0] - prevX).toDouble(), (xy[1] - prevY).toDouble())
                assertTrue("Unexpected jump of $stepPx px at az=$az across 359->0 boundary", stepPx < 25.0)
            }
            prevX = xy[0]
            prevY = xy[1]
        }
    }

    // (d) Quaternion smoothing with a negated quaternion (-q) does not jump or spin the long way.
    @Test
    fun quaternionSmoothingWithNegatedQuaternionDoesNotJump() {
        val q1 = SkyQuaternion.fromRotationMatrix(portraitPitchMatrixEnu(pitchDeg = 85.0, yawClockwiseDeg = 10.0))
        val q2 = SkyQuaternion.fromRotationMatrix(portraitPitchMatrixEnu(pitchDeg = 87.0, yawClockwiseDeg = 10.0))
        val negatedQ2 = -q2
        assertTrue("Dot product with negated quaternion should be negative", q1.dot(negatedQ2) < 0.0)

        // Direct SLERP check
        val mid = SkyQuaternion.slerpShortestPath(q1, negatedQ2, 0.5)
        val distFromQ1 = SkyQuaternion.angularDistanceDeg(q1, mid)
        val distFromQ2 = SkyQuaternion.angularDistanceDeg(q2, mid)
        assertEquals(1.0, distFromQ1, 0.05)
        assertEquals(1.0, distFromQ2, 0.05)

        // Adaptive smoother check
        val smoother = SkyQuaternionSmoother()
        val first = smoother.update(q1, HeadingSmoothing.MEDIUM)
        val second = smoother.update(negatedQ2, HeadingSmoothing.MEDIUM)
        val stepAngle = SkyQuaternion.angularDistanceDeg(first, second)
        assertTrue(
            "Smoothed step with negated quaternion should stay <= 2.05 deg, got $stepAngle",
            stepAngle <= 2.05,
        )
    }

    // (e) Landscape, reverse landscape, and reverse portrait remapping give expected positions.
    @Test
    fun displayRotationRemappingProducesExpectedScreenPositions() {
        // Build exact physical device-to-world ENU matrices where back camera (-Z_dev) always points North (0, 1, 0)
        // and the phone is physically rotated to match each Android Surface.ROTATION_* state:
        val cases = listOf(
            // ROTATION_0 (Portrait): +X_dev = East, +Y_dev = Up, +Z_dev = South
            Triple(
                SkyDisplayRotation.ROTATION_0,
                doubleArrayOf(
                    1.0, 0.0, 0.0,
                    0.0, 0.0, -1.0,
                    0.0, 1.0, 0.0,
                ),
                width to height,
            ),
            // ROTATION_90 (Landscape, device turned 90° CCW): +X_dev = Up, +Y_dev = West, +Z_dev = South
            Triple(
                SkyDisplayRotation.ROTATION_90,
                doubleArrayOf(
                    0.0, -1.0, 0.0,
                    0.0, 0.0, -1.0,
                    1.0, 0.0, 0.0,
                ),
                height to width,
            ),
            // ROTATION_180 (Reverse Portrait, upside down): +X_dev = West, +Y_dev = Down, +Z_dev = South
            Triple(
                SkyDisplayRotation.ROTATION_180,
                doubleArrayOf(
                    -1.0, 0.0, 0.0,
                    0.0, 0.0, -1.0,
                    0.0, -1.0, 0.0,
                ),
                width to height,
            ),
            // ROTATION_270 (Reverse Landscape, device turned 90° CW): +X_dev = Down, +Y_dev = East, +Z_dev = South
            Triple(
                SkyDisplayRotation.ROTATION_270,
                doubleArrayOf(
                    0.0, 1.0, 0.0,
                    0.0, 0.0, -1.0,
                    -1.0, 0.0, 0.0,
                ),
                height to width,
            ),
        )

        val xy = FloatArray(2)
        for ((rot, matrix, dims) in cases) {
            val (w, h) = dims
            val cam = SkyProjectionAndEvents.StereographicCamera.fromRotationMatrixEnu(
                rotationMatrixEnu = matrix,
                displayRotation = rot,
                fovDeg = fovDeg,
                width = w,
                height = h,
            )

            // North horizon -> exact screen center
            assertTrue(cam.projectAzAlt(0.0, 0.0, xy))
            assertEquals("rot=$rot North X", w * 0.5f, xy[0], 0.5f)
            assertEquals("rot=$rot North Y", h * 0.5f, xy[1], 0.5f)

            // 15° East of North -> right of center, vertically centered
            assertTrue(cam.projectAzAlt(15.0, 0.0, xy))
            assertTrue("rot=$rot East should be right of center (${xy[0]} vs ${w * 0.5f})", xy[0] > w * 0.5f + 50f)
            assertEquals("rot=$rot East Y", h * 0.5f, xy[1], 1.5f)

            // 15° West of North -> left of center, vertically centered
            assertTrue(cam.projectAzAlt(345.0, 0.0, xy))
            assertTrue("rot=$rot West should be left of center (${xy[0]} vs ${w * 0.5f})", xy[0] < w * 0.5f - 50f)
            assertEquals("rot=$rot West Y", h * 0.5f, xy[1], 1.5f)

            // 15° above North horizon -> above center (smaller Y), horizontally centered
            assertTrue(cam.projectAzAlt(0.0, 15.0, xy))
            assertEquals("rot=$rot Up X", w * 0.5f, xy[0], 1.5f)
            assertTrue("rot=$rot Up should be above center (${xy[1]} vs ${h * 0.5f})", xy[1] < h * 0.5f - 50f)
        }
    }

    // (f) Yaw offset updates smoothly below 60° elevation, freezes strictly above 70°, and
    //     re-estimates smoothly when returning below 60°.
    @Test
    fun yawOffsetUpdatesBelow60AndFreezesAbove70AndRecoversSmoothly() {
        val tracker = SkyYawAlignmentTracker()

        // 1. At 30° elevation (< 60°): game frame azimuth = 20°, True North compass = 110° -> offset = +90°
        val lowMat = portraitPitchMatrixEnu(pitchDeg = 30.0, yawClockwiseDeg = 20.0)
        val initialOffset = tracker.update(lowMat, compassAzimuthDeg = 110.0)
        assertFalse(tracker.isYawFrozen)
        assertEquals(90.0, initialOffset, 0.5)

        // Compass shifts to 130° (measured offset = +110°): tracker should update slowly toward +110°
        val afterUpdate = tracker.update(lowMat, compassAzimuthDeg = 130.0)
        assertFalse(tracker.isYawFrozen)
        assertTrue("Expected gradual update > 90.0 and < 100.0, got $afterUpdate", afterUpdate > 90.2 && afterUpdate < 95.0)

        // 2. Point phone above 70° (75° and 88°) with wildly unstable magnetic headings
        val frozenAt = afterUpdate
        val highMat75 = portraitPitchMatrixEnu(pitchDeg = 75.0, yawClockwiseDeg = 20.0)
        val highMat88 = portraitPitchMatrixEnu(pitchDeg = 88.0, yawClockwiseDeg = 20.0)
        for (noisyHeading in listOf(280.0, 10.0, 195.0, 355.0)) {
            val off75 = tracker.update(highMat75, compassAzimuthDeg = noisyHeading)
            assertTrue("Yaw must be frozen at 75°", tracker.isYawFrozen)
            assertEquals("Yaw offset must not change at 75°", frozenAt, off75, 1e-9)

            val off88 = tracker.update(highMat88, compassAzimuthDeg = noisyHeading)
            assertTrue("Yaw must be frozen at 88°", tracker.isYawFrozen)
            assertEquals("Yaw offset must not change at 88°", frozenAt, off88, 1e-9)
        }

        // 3. Lower phone back to 35° (< 60°): unfreezes and smoothly re-converges toward new true offset (+120°)
        val downMat = portraitPitchMatrixEnu(pitchDeg = 35.0, yawClockwiseDeg = 20.0)
        var current = frozenAt
        for (step in 1..60) {
            val next = tracker.update(downMat, compassAzimuthDeg = 140.0)
            assertFalse("Yaw should unfreeze at 35°", tracker.isYawFrozen)
            assertTrue("Single-step yaw recovery must be smooth", abs(next - current) < 2.0)
            current = next
        }
        assertTrue("Yaw offset should converge toward 120° after coming back down (got $current)", current > 115.0 && current <= 120.1)
    }

    // (g) A star at the zenith stays near screen center while the phone rotates 360° about the
    //     vertical axis, and the screen-edge "N" pointer stays visible and rotates smoothly.
    @Test
    fun zenithStarStaysCenteredWhilePhoneSpins360AroundVerticalAxis() {
        val zenithXY = FloatArray(2)
        val offZenithXY = FloatArray(2)
        var prevOffX = 0f
        var prevOffY = 0f
        var prevNorthAngle = 0f

        for (deg in 0..360 step 5) {
            val m = portraitPitchMatrixEnu(pitchDeg = 90.0, yawClockwiseDeg = deg.toDouble())
            val cam = SkyProjectionAndEvents.StereographicCamera.fromRotationMatrixEnu(
                rotationMatrixEnu = m,
                displayRotation = SkyDisplayRotation.ROTATION_0,
                fovDeg = fovDeg,
                width = width,
                height = height,
            )

            // Zenith star stays locked at screen center
            assertTrue(cam.projectAzAlt(123.0, 90.0, zenithXY))
            assertEquals("Zenith X drifted at spin=$deg°", width * 0.5f, zenithXY[0], 0.5f)
            assertEquals("Zenith Y drifted at spin=$deg°", height * 0.5f, zenithXY[1], 0.5f)

            // Off-zenith star (10° from zenith) orbits smoothly at constant radius without jumping
            assertTrue(cam.projectAzAlt(0.0, 80.0, offZenithXY))
            val radius = hypot((offZenithXY[0] - width * 0.5f).toDouble(), (offZenithXY[1] - height * 0.5f).toDouble())
            assertTrue("Off-zenith radius should stay well inside screen ($radius px)", radius in 100.0..260.0)
            if (deg > 0) {
                val stepMove = hypot((offZenithXY[0] - prevOffX).toDouble(), (offZenithXY[1] - prevOffY).toDouble())
                assertTrue("Off-zenith star jumped $stepMove px at spin=$deg°", stepMove < 25.0)
            }
            prevOffX = offZenithXY[0]
            prevOffY = offZenithXY[1]

            // Screen-edge "N" pointer stays visible and rotates smoothly around the edge
            val northInd = SkyNorthEdgeMath.computeNorthEdgeIndicator(
                basis = cam.basisEnu,
                fovDeg = fovDeg,
                width = width,
                height = height,
            )
            assertTrue("North edge pointer should be visible at zenith (spin=$deg°)", northInd.visible)
            if (deg > 0) {
                var dAngle = (northInd.angleRad - prevNorthAngle).toDouble()
                while (dAngle > Math.PI) dAngle -= 2.0 * Math.PI
                while (dAngle < -Math.PI) dAngle += 2.0 * Math.PI
                assertTrue("North edge pointer jumped ${Math.toDegrees(dAngle)}° at spin=$deg°", abs(Math.toDegrees(dAngle)) < 10.0)
            }
            prevNorthAngle = northInd.angleRad
        }
    }

    // Bonus check: Manual (touch) vector camera clamps elevation to +-90° and never flips at poles.
    @Test
    fun manualVectorCameraClampsAtPolesWithoutFlipping() {
        var camState = ManualSkyCameraState.fromAzAlt(azDeg = 0.0, altDeg = 85.0)
        // Pan up 20° past zenith -> clamps cleanly to +90°
        camState = camState.pan(deltaAzDeg = 0.0, deltaAltDeg = 20.0)
        assertEquals(90.0, camState.elevationDeg, 1e-4)

        // Pan horizontally while parked at exact zenith -> basis remains orthonormal & elevation stays 90°
        camState = camState.pan(deltaAzDeg = 45.0, deltaAltDeg = 0.0)
        val basis = camState.toBasisEnu()
        assertEquals(90.0, basis.forward.elevationDeg(), 1e-4)
        assertEquals(0.0, basis.forward.dot(basis.up), 1e-6)
        assertEquals(0.0, basis.forward.dot(basis.right), 1e-6)
        assertEquals(0.0, basis.up.dot(basis.right), 1e-6)

        // Pan smoothly back down 15° -> elevation reaches 75° cleanly
        camState = camState.pan(deltaAzDeg = 0.0, deltaAltDeg = -15.0)
        assertEquals(75.0, camState.elevationDeg, 0.05)

        // Clamp at nadir (-90°)
        camState = camState.pan(deltaAzDeg = 0.0, deltaAltDeg = -200.0)
        assertEquals(-90.0, camState.elevationDeg, 1e-4)
    }

    /**
     * Helper building a rotated device-to-world ENU matrix for Landscape (ROTATION_90) or
     * Reverse Landscape (ROTATION_270) pitching continuously from 0° to 100° elevation.
     */
    private fun rotatedPitchMatrixEnu(
        pitchDeg: Double,
        yawClockwiseDeg: Double,
        displayRotation: Int,
    ): DoubleArray {
        val portrait = portraitPitchMatrixEnu(pitchDeg, yawClockwiseDeg)
        val pCol0 = EnuVec3(portrait[0], portrait[3], portrait[6]) // desired screen right
        val pCol1 = EnuVec3(portrait[1], portrait[4], portrait[7]) // desired screen up
        val pCol2 = EnuVec3(portrait[2], portrait[5], portrait[8]) // device +Z (always -forward)

        // Invert displayRotation mapping so basisFromRotationMatrixEnu(m, displayRotation) recovers (pCol0, pCol1, -pCol2)
        val (dCol0, dCol1) = when (displayRotation) {
            SkyDisplayRotation.ROTATION_90 -> pCol1 to (-pCol0)
            SkyDisplayRotation.ROTATION_180 -> (-pCol0) to (-pCol1)
            SkyDisplayRotation.ROTATION_270 -> (-pCol1) to pCol0
            else -> pCol0 to pCol1
        }
        return doubleArrayOf(
            dCol0.e, dCol1.e, pCol2.e,
            dCol0.n, dCol1.n, pCol2.n,
            dCol0.u, dCol1.u, pCol2.u,
        )
    }

    // (h) Sweeping 30° -> 95° upward with TYPE_GAME_ROTATION_VECTOR + 3D R_mag reference never flips
    //     at 55° even if a posture-switching 2D compassAzimuthDeg jumps by 180° at 55°.
    @Test
    fun upwardSweep50To95With3dMagneticReferenceNeverFlipsOnPostureChange() {
        val pipeline = SkyOrientationPipeline()
        val trueYawDeg = 42.0
        val gameArbitraryOffsetDeg = -117.0
        val declinationDeg = 3.5

        // Warm up at 30° elevation so yawOffset locks to True North
        val initGame = portraitPitchMatrixEnu(pitchDeg = 30.0, yawClockwiseDeg = trueYawDeg - gameArbitraryOffsetDeg - declinationDeg)
        val initMag = portraitPitchMatrixEnu(pitchDeg = 30.0, yawClockwiseDeg = trueYawDeg - declinationDeg)
        val initOut = pipeline.update3D(
            primaryRotationMatrix = initGame,
            primaryIsMagneticAligned = false,
            magneticReferenceMatrix = initMag,
            fallbackCompassAzimuthDeg = trueYawDeg,
            declinationDeg = declinationDeg,
            smoothing = HeadingSmoothing.LOW,
        )
        assertEquals(trueYawDeg, initOut.displayAzimuthDeg, 0.5)

        val starAz = trueYawDeg
        val starAlt = 82.0
        val prevXY = FloatArray(2)
        val curXY = FloatArray(2)
        var hasPrev = false

        // Sweep continuously from 45° to 95° in 1° steps; simulate 2D compass jumping 180° at 55°
        for (pitchInt in 45..95) {
            val pitch = pitchInt.toDouble()
            val gameMat = portraitPitchMatrixEnu(pitchDeg = pitch, yawClockwiseDeg = trueYawDeg - gameArbitraryOffsetDeg - declinationDeg)
            // Above 70° inject wild magnetic noise into R_mag to prove the freeze protects the view
            val magYaw = if (pitch >= 70.0) (trueYawDeg - declinationDeg + 165.0) else (trueYawDeg - declinationDeg)
            val magMat = portraitPitchMatrixEnu(pitchDeg = pitch, yawClockwiseDeg = magYaw)
            // Simulate posture-switching 2D compass jumping 180° at 55° elevation
            val simulated2dCompass = if (pitch >= 55.0) (trueYawDeg + 180.0) % 360.0 else trueYawDeg

            val out = pipeline.update3D(
                primaryRotationMatrix = gameMat,
                primaryIsMagneticAligned = false,
                magneticReferenceMatrix = magMat,
                fallbackCompassAzimuthDeg = simulated2dCompass,
                declinationDeg = declinationDeg,
                smoothing = HeadingSmoothing.LOW,
            )

            // HUD display azimuth must stay steady near trueYawDeg (42°), NEVER jumping 180° to 222°
            val azErr = abs(com.compass.app.utils.SkyAstronomyMath.normalizeDeg180(out.displayAzimuthDeg - trueYawDeg))
            assertTrue(
                "HUD azimuth jumped to ${out.displayAzimuthDeg} at pitch=$pitch (err=$azErr)",
                azErr < 3.0,
            )
            if (pitch >= 70.0) {
                assertTrue("Yaw tracker must be frozen at pitch=$pitch", out.isYawFrozen)
            }

            val cam = SkyProjectionAndEvents.StereographicCamera.fromQuaternionEnu(
                worldQuaternion = out.worldQuaternion,
                displayRotation = SkyDisplayRotation.ROTATION_0,
                fovDeg = fovDeg,
                width = width,
                height = height,
            )
            if (cam.projectAzAlt(starAz, starAlt, curXY, marginPx = 400f)) {
                if (hasPrev) {
                    val jumpPx = hypot((curXY[0] - prevXY[0]).toDouble(), (curXY[1] - prevXY[1]).toDouble())
                    assertTrue(
                        "Sky star jumped $jumpPx px at pitch=$pitch during 45->95 sweep",
                        jumpPx < 40.0,
                    )
                }
                prevXY[0] = curXY[0]
                prevXY[1] = curXY[1]
                hasPrev = true
            }
        }
        assertTrue("Target star should have been projected during sweep", hasPrev)
    }

    // (i) 3D relative yaw calculation R_mag * R_game^T works across all display rotations,
    //     at 90° zenith, and rejects stale/desynchronized gravity frames.
    @Test
    fun relativeYaw3dWorksAcrossRotationsAndZenithAndRejectsStaleFrames() {
        val expectedOffset = -63.0
        for (rot in listOf(
            SkyDisplayRotation.ROTATION_0,
            SkyDisplayRotation.ROTATION_90,
            SkyDisplayRotation.ROTATION_180,
            SkyDisplayRotation.ROTATION_270,
        )) {
            for (pitch in listOf(0.0, 55.0, 75.0, 90.0)) {
                val gameMat = rotatedPitchMatrixEnu(pitchDeg = pitch, yawClockwiseDeg = 120.0, displayRotation = rot)
                val magMat = rotatedPitchMatrixEnu(pitchDeg = pitch, yawClockwiseDeg = 120.0 + expectedOffset, displayRotation = rot)
                val computed = SkyQuaternion.relativeYawClockwiseDeg(gameMat, magMat)
                assertTrue("relativeYaw should be non-null for rot=$rot pitch=$pitch", computed != null)
                assertEquals("rot=$rot pitch=$pitch", expectedOffset, computed ?: 0.0, 1e-4)
            }
        }

        // Stale magnetic frame 30° behind in pitch must be rejected by gravity consistency guard
        val fastGame = portraitPitchMatrixEnu(pitchDeg = 60.0, yawClockwiseDeg = 10.0)
        val staleMag = portraitPitchMatrixEnu(pitchDeg = 30.0, yawClockwiseDeg = 40.0)
        val rejected = SkyQuaternion.relativeYawClockwiseDeg(fastGame, staleMag)
        assertTrue("Desynchronized stale magnetic matrix should be rejected", rejected == null)
    }

    // (j) TYPE_ROTATION_VECTOR fallback (primaryIsMagneticAligned = true) ignores 2D compass jumps
    //     and applies constant declination smoothly through 50°–90°.
    @Test
    fun rotationVectorFallbackIgnores2dCompassFlipAndAppliesDeclination() {
        val pipeline = SkyOrientationPipeline()
        val decl = 5.0
        for (pitchInt in 45..90) {
            val pitch = pitchInt.toDouble()
            val rotVecMat = portraitPitchMatrixEnu(pitchDeg = pitch, yawClockwiseDeg = 100.0)
            // Even with a wildly bogus 2D compass heading, primaryIsMagneticAligned must ignore it
            val out = pipeline.update3D(
                primaryRotationMatrix = rotVecMat,
                primaryIsMagneticAligned = true,
                magneticReferenceMatrix = null,
                fallbackCompassAzimuthDeg = if (pitch >= 55.0) 280.0 else 100.0,
                declinationDeg = decl,
                smoothing = HeadingSmoothing.LOW,
            )
            assertEquals(decl, out.yawOffsetDeg, 1e-6)
            assertEquals(105.0, out.displayAzimuthDeg, 1.5)
        }
    }

    // (k) Landscape upward sweeps (ROTATION_90 & ROTATION_270) from 50° to 95° stay continuous
    //     without mirroring or flipping handedness.
    @Test
    fun landscapeUpwardSweeps50To95StayContinuousWithoutFlip() {
        val skyPoints = listOf(0.0 to 85.0, 90.0 to 80.0, 180.0 to 85.0)
        for (rot in listOf(SkyDisplayRotation.ROTATION_90, SkyDisplayRotation.ROTATION_270)) {
            val prevPos = Array(skyPoints.size) { FloatArray(2) }
            val curPos = Array(skyPoints.size) { FloatArray(2) }
            var prevCross = 0.0
            for (step in 0..90) {
                val pitch = 50.0 + step * 0.5 // 50° .. 95°
                val m = rotatedPitchMatrixEnu(pitchDeg = pitch, yawClockwiseDeg = 0.0, displayRotation = rot)
                val cam = SkyProjectionAndEvents.StereographicCamera.fromRotationMatrixEnu(
                    rotationMatrixEnu = m,
                    displayRotation = rot,
                    fovDeg = fovDeg,
                    width = height,
                    height = width,
                )
                for (i in skyPoints.indices) {
                    val (az, alt) = skyPoints[i]
                    assertTrue(cam.projectAzAlt(az, alt, curPos[i], marginPx = 600f))
                    if (step > 0) {
                        val jump = hypot(
                            (curPos[i][0] - prevPos[i][0]).toDouble(),
                            (curPos[i][1] - prevPos[i][1]).toDouble(),
                        )
                        assertTrue("rot=$rot jumped $jump px at pitch=$pitch", jump < 25.0)
                    }
                    prevPos[i][0] = curPos[i][0]
                    prevPos[i][1] = curPos[i][1]
                }
                val cross = ((curPos[1][0] - curPos[0][0]) * (curPos[2][1] - curPos[0][1]) -
                    (curPos[1][1] - curPos[0][1]) * (curPos[2][0] - curPos[0][0])).toDouble()
                if (step == 0) {
                    prevCross = cross
                } else {
                    assertTrue("rot=$rot flipped handedness at pitch=$pitch", cross * prevCross > 0.0)
                }
            }
        }
    }

    // (l) Camera-frame Find-It angles match screen directions at zenith, and Sensor->Manual
    //     handoff near/past zenith preserves exact orientation and pans smoothly without flipping.
    @Test
    fun findItCameraAnglesAndSensorToManualHandoffNearZenithAreSmooth() {
        // Pointing straight up at zenith facing North: right = East, up = South, forward = Up
        val zenithBasis = SkyQuaternion.fromRotationMatrix(portraitPitchMatrixEnu(90.0, 0.0))
            .toCameraBasisEnu(SkyDisplayRotation.ROTATION_0)

        // Target 10° South of zenith (az=180, alt=80) is directly UP on screen -> ~0° right, +10° up
        val (rightS, upS) = zenithBasis.relativeTargetAnglesDeg(EnuVec3.fromAzAlt(180.0, 80.0))
        assertEquals(0.0, rightS, 0.5)
        assertEquals(10.0, upS, 0.5)

        // Target 10° East of zenith (az=90, alt=80) is directly RIGHT on screen -> +10° right, ~0° up
        val (rightE, upE) = zenithBasis.relativeTargetAnglesDeg(EnuVec3.fromAzAlt(90.0, 80.0))
        assertEquals(10.0, rightE, 0.5)
        assertEquals(0.0, upE, 0.5)

        // Sensor -> Manual handoff from 94° over-zenith pitch must have zero initial jump
        val overZenithBasis = SkyQuaternion.fromRotationMatrix(portraitPitchMatrixEnu(94.0, 25.0))
            .toCameraBasisEnu(SkyDisplayRotation.ROTATION_0)
        val handedOff = ManualSkyCameraState.fromBasis(overZenithBasis)
        val handoffBasis = handedOff.toBasisEnu()
        assertEquals(1.0, handoffBasis.forward.dot(overZenithBasis.forward), 1e-6)
        assertEquals(1.0, handoffBasis.up.dot(overZenithBasis.up), 1e-6)

        // Panning back toward zenith (-6°) moves cleanly across vertical without flipping
        val panned = handedOff.pan(deltaAzDeg = 0.0, deltaAltDeg = -6.0).toBasisEnu()
        assertTrue("Elevation should stay near zenith after small pan", panned.forward.elevationDeg() > 85.0)
        assertEquals(0.0, panned.forward.dot(panned.up), 1e-6)
    }

    // (m) Resetting pipeline on pause/resume immediately re-locks to a brand-new GAME_ROTATION_VECTOR
    //     yaw origin, even if resumed while already pointing at 85° zenith.
    @Test
    fun pipelineResetReLocksImmediatelyWhenResumedAtZenith() {
        val pipeline = SkyOrientationPipeline()
        val trueYaw = 150.0

        // Session 1: arbitrary game yaw offset = +40°
        val g1 = portraitPitchMatrixEnu(35.0, trueYaw - 40.0)
        val m1 = portraitPitchMatrixEnu(35.0, trueYaw)
        val out1 = pipeline.update3D(g1, false, m1, null, 0.0, HeadingSmoothing.LOW)
        assertEquals(trueYaw, out1.displayAzimuthDeg, 0.5)

        // Simulate ON_PAUSE -> reset() -> ON_RESUME with brand-new arbitrary yaw offset (-125°) at 85° elevation
        pipeline.reset()
        val g2 = portraitPitchMatrixEnu(85.0, trueYaw + 125.0)
        val m2 = portraitPitchMatrixEnu(85.0, trueYaw)
        val out2 = pipeline.update3D(g2, false, m2, null, 0.0, HeadingSmoothing.LOW)
        assertEquals(trueYaw, out2.displayAzimuthDeg, 0.5)
        assertTrue("Should immediately freeze after initial zenith lock", out2.isYawFrozen)

        // Subsequent noisy magnetic reading while still at 85° must be ignored (strictly frozen)
        val noisyM2 = portraitPitchMatrixEnu(85.0, (trueYaw + 170.0) % 360.0)
        val out3 = pipeline.update3D(g2, false, noisyM2, null, 0.0, HeadingSmoothing.LOW)
        assertEquals(out2.yawOffsetDeg, out3.yawOffsetDeg, 1e-9)
    }
}
