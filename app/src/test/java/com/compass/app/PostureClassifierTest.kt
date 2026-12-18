package com.compass.app

import android.hardware.SensorManager
import android.view.Surface
import com.compass.app.data.VerticalMode
import com.compass.app.sensors.CompassSensorStatus
import com.compass.app.sensors.PhonePosture
import com.compass.app.sensors.SensorAccuracy
import com.compass.app.sensors.classifyPostureFromGravity
import com.compass.app.sensors.combineSensorAccuracies
import com.compass.app.sensors.computeHeadingAndPitchFromRotationMatrix
import com.compass.app.sensors.computeHeadingFromRotationMatrix
import com.compass.app.sensors.projectSensorStatusForVerticalMode
import com.compass.app.sensors.resolveEffectivePosture
import com.compass.app.sensors.selectRemapAxes
import com.compass.app.utils.DirectionUtils
import com.compass.app.utils.PermissionManager
import com.compass.app.utils.PermissionState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.cos
import kotlin.math.sin

class PostureClassifierTest {

    @Test
    fun classifyPosture_flatFaceUp_returnsFlat() {
        assertEquals(
            PhonePosture.FLAT,
            classifyPostureFromGravity(0f, 0f, 9.81f, PhonePosture.UPRIGHT),
        )
        // 25° tilt from horizontal (< 35°) should switch to FLAT
        val rad25 = Math.toRadians(25.0)
        assertEquals(
            PhonePosture.FLAT,
            classifyPostureFromGravity(
                gx = 0f,
                gy = (9.81 * sin(rad25)).toFloat(),
                gz = (9.81 * cos(rad25)).toFloat(),
                previousPosture = PhonePosture.UPRIGHT,
            ),
        )
    }

    @Test
    fun classifyPosture_uprightPortraitAndLandscape_returnsUpright() {
        assertEquals(
            PhonePosture.UPRIGHT,
            classifyPostureFromGravity(0f, 9.81f, 0f, PhonePosture.FLAT),
        )
        assertEquals(
            PhonePosture.UPRIGHT,
            classifyPostureFromGravity(9.81f, 0f, 0f, PhonePosture.FLAT),
        )
        // 65° tilt from horizontal (> 55°) should switch to UPRIGHT
        val rad65 = Math.toRadians(65.0)
        assertEquals(
            PhonePosture.UPRIGHT,
            classifyPostureFromGravity(
                gx = 0f,
                gy = (9.81 * sin(rad65)).toFloat(),
                gz = (9.81 * cos(rad65)).toFloat(),
                previousPosture = PhonePosture.FLAT,
            ),
        )
    }

    @Test
    fun classifyPosture_middleZoneHysteresis_keepsPreviousPosture() {
        // 45° is strictly inside the 35°..55° hysteresis band
        val rad45 = Math.toRadians(45.0)
        val gy = (9.81 * sin(rad45)).toFloat()
        val gz = (9.81 * cos(rad45)).toFloat()

        assertEquals(
            PhonePosture.FLAT,
            classifyPostureFromGravity(0f, gy, gz, previousPosture = PhonePosture.FLAT),
        )
        assertEquals(
            PhonePosture.UPRIGHT,
            classifyPostureFromGravity(0f, gy, gz, previousPosture = PhonePosture.UPRIGHT),
        )
    }

    @Test
    fun classifyPosture_upsideDownOrientations_handledCorrectly() {
        // Screen facing straight down (horizontal) -> FLAT
        assertEquals(
            PhonePosture.FLAT,
            classifyPostureFromGravity(0f, 0f, -9.81f, PhonePosture.UPRIGHT),
        )
        // Held vertically upside-down in portrait -> UPRIGHT
        assertEquals(
            PhonePosture.UPRIGHT,
            classifyPostureFromGravity(0f, -9.81f, 0f, PhonePosture.FLAT),
        )
        // Held vertically in reverse landscape -> UPRIGHT
        assertEquals(
            PhonePosture.UPRIGHT,
            classifyPostureFromGravity(-9.81f, 0f, 0f, PhonePosture.FLAT),
        )
    }

    @Test
    fun classifyPosture_zeroVector_preservesPreviousPosture() {
        assertEquals(
            PhonePosture.UPRIGHT,
            classifyPostureFromGravity(0f, 0f, 0f, PhonePosture.UPRIGHT),
        )
        assertEquals(
            PhonePosture.FLAT,
            classifyPostureFromGravity(0f, 0f, 0f, PhonePosture.FLAT),
        )
    }

    @Test
    fun resolveEffectivePosture_respectsVerticalModeOverrides() {
        assertEquals(PhonePosture.FLAT, resolveEffectivePosture(PhonePosture.FLAT, VerticalMode.AUTO))
        assertEquals(PhonePosture.UPRIGHT, resolveEffectivePosture(PhonePosture.UPRIGHT, VerticalMode.AUTO))
        assertEquals(PhonePosture.FLAT, resolveEffectivePosture(PhonePosture.UPRIGHT, VerticalMode.ALWAYS_FLAT))
        assertEquals(PhonePosture.UPRIGHT, resolveEffectivePosture(PhonePosture.FLAT, VerticalMode.ALWAYS_VERTICAL))
    }

    @Test
    fun selectRemapAxes_uprightUsesBackCameraAxisAcrossRotations() {
        assertEquals(
            SensorManager.AXIS_X to SensorManager.AXIS_Z,
            selectRemapAxes(PhonePosture.UPRIGHT, Surface.ROTATION_0),
        )
        assertEquals(
            SensorManager.AXIS_Z to SensorManager.AXIS_MINUS_X,
            selectRemapAxes(PhonePosture.UPRIGHT, Surface.ROTATION_90),
        )
        assertEquals(
            SensorManager.AXIS_MINUS_X to SensorManager.AXIS_MINUS_Z,
            selectRemapAxes(PhonePosture.UPRIGHT, Surface.ROTATION_180),
        )
        assertEquals(
            SensorManager.AXIS_MINUS_Z to SensorManager.AXIS_X,
            selectRemapAxes(PhonePosture.UPRIGHT, Surface.ROTATION_270),
        )
    }

    @Test
    fun selectRemapAxes_andFlatHeading_correctAcrossAllFourDisplayRotations() {
        assertEquals(
            SensorManager.AXIS_X to SensorManager.AXIS_Y,
            selectRemapAxes(PhonePosture.FLAT, Surface.ROTATION_0),
        )
        assertEquals(
            SensorManager.AXIS_Y to SensorManager.AXIS_MINUS_X,
            selectRemapAxes(PhonePosture.FLAT, Surface.ROTATION_90),
        )
        assertEquals(
            SensorManager.AXIS_MINUS_X to SensorManager.AXIS_MINUS_Y,
            selectRemapAxes(PhonePosture.FLAT, Surface.ROTATION_180),
        )
        assertEquals(
            SensorManager.AXIS_MINUS_Y to SensorManager.AXIS_X,
            selectRemapAxes(PhonePosture.FLAT, Surface.ROTATION_270),
        )

        val rotations = listOf(
            Surface.ROTATION_0,
            Surface.ROTATION_90,
            Surface.ROTATION_180,
            Surface.ROTATION_270,
        )
        for (rotation in rotations) {
            for (targetAzimuth in listOf(0.0, 90.0, 180.0, 270.0, 315.0)) {
                val matrix = buildFlatRotationMatrixForDisplay(
                    azimuthDegrees = targetAzimuth,
                    displayRotation = rotation,
                )
                val computed = computeHeadingFromRotationMatrix(
                    rotationMatrix = matrix,
                    posture = PhonePosture.FLAT,
                    displayRotation = rotation,
                )
                assertAngleClose(
                    expectedDeg = targetAzimuth.toFloat(),
                    actualDeg = computed,
                    toleranceDeg = 0.5f,
                )
            }
        }
    }

    @Test
    fun uprightHeading_upsideDownPortraitRotation180_returnsCorrectBackCameraHeading() {
        for (targetAzimuth in listOf(0.0, 90.0, 180.0, 270.0)) {
            val rot180Matrix = buildUprightRotationMatrixForDisplay(
                azimuthDegrees = targetAzimuth,
                displayRotation = Surface.ROTATION_180,
            )
            val heading180 = computeHeadingFromRotationMatrix(
                rotationMatrix = rot180Matrix,
                posture = PhonePosture.UPRIGHT,
                displayRotation = Surface.ROTATION_180,
            )
            assertAngleClose(expectedDeg = targetAzimuth.toFloat(), actualDeg = heading180, toleranceDeg = 0.5f)
        }
    }

    @Test
    fun projectSensorStatusForVerticalMode_enforcesModeHeadingConsistency() {
        val raw = CompassSensorStatus.Active(
            headingDegrees = 42f,
            accuracy = SensorAccuracy.HIGH,
            isMagneticInterference = true,
            cameraPitchDegrees = 5f,
            uprightHeadingDegrees = 198f,
            uprightPitchDegrees = 35f,
            flatHeadingDegrees = 42f,
        )

        val autoProjected = projectSensorStatusForVerticalMode(raw, VerticalMode.AUTO, interferenceWarningEnabled = true) as CompassSensorStatus.Active
        assertEquals(42f, autoProjected.headingDegrees, 0.001f)
        assertTrue(autoProjected.isMagneticInterference)

        val verticalProjected = projectSensorStatusForVerticalMode(raw, VerticalMode.ALWAYS_VERTICAL, interferenceWarningEnabled = false) as CompassSensorStatus.Active
        assertEquals(198f, verticalProjected.headingDegrees, 0.001f)
        assertEquals(verticalProjected.uprightHeadingDegrees, verticalProjected.headingDegrees, 0.001f)
        assertEquals(35f, verticalProjected.cameraPitchDegrees, 0.001f)
        assertEquals(false, verticalProjected.isMagneticInterference)

        val flatProjected = projectSensorStatusForVerticalMode(raw, VerticalMode.ALWAYS_FLAT, interferenceWarningEnabled = true) as CompassSensorStatus.Active
        assertEquals(42f, flatProjected.headingDegrees, 0.001f)
        assertEquals(flatProjected.flatHeadingDegrees, flatProjected.headingDegrees, 0.001f)
    }

    @Test
    fun combineSensorAccuracies_returnsWorstActiveAccuracy() {
        assertEquals(SensorAccuracy.LOW, combineSensorAccuracies(SensorAccuracy.HIGH, SensorAccuracy.LOW))
        assertEquals(SensorAccuracy.UNRELIABLE, combineSensorAccuracies(SensorAccuracy.HIGH, SensorAccuracy.UNRELIABLE, SensorAccuracy.MEDIUM))
        assertEquals(SensorAccuracy.HIGH, combineSensorAccuracies(SensorAccuracy.HIGH, null, SensorAccuracy.HIGH))
        assertEquals(SensorAccuracy.MEDIUM, combineSensorAccuracies(null, null))
    }

    @Test
    fun uprightHeading_portraitFacingNorthAndSouth_returnsZeroAnd180Degrees() {
        // Phone upright in portrait, back camera (-Z_device) facing North (0°)
        val northMatrix = buildUprightPortraitRotationMatrix(azimuthDegrees = 0.0, elevationDegrees = 0.0)
        val northHeading = computeHeadingFromRotationMatrix(
            rotationMatrix = northMatrix,
            posture = PhonePosture.UPRIGHT,
            displayRotation = Surface.ROTATION_0,
        )
        assertAngleClose(expectedDeg = 0f, actualDeg = northHeading, toleranceDeg = 0.5f)

        // Phone upright in portrait, back camera (-Z_device) facing South (180°)
        val southMatrix = buildUprightPortraitRotationMatrix(azimuthDegrees = 180.0, elevationDegrees = 0.0)
        val southHeading = computeHeadingFromRotationMatrix(
            rotationMatrix = southMatrix,
            posture = PhonePosture.UPRIGHT,
            displayRotation = Surface.ROTATION_0,
        )
        assertAngleClose(expectedDeg = 180f, actualDeg = southHeading, toleranceDeg = 0.5f)

        // Also verify East (90°) and West (270°)
        val eastMatrix = buildUprightPortraitRotationMatrix(azimuthDegrees = 90.0, elevationDegrees = 0.0)
        assertAngleClose(
            expectedDeg = 90f,
            actualDeg = computeHeadingFromRotationMatrix(eastMatrix, PhonePosture.UPRIGHT, Surface.ROTATION_0),
            toleranceDeg = 0.5f,
        )

        val westMatrix = buildUprightPortraitRotationMatrix(azimuthDegrees = 270.0, elevationDegrees = 0.0)
        assertAngleClose(
            expectedDeg = 270f,
            actualDeg = computeHeadingFromRotationMatrix(westMatrix, PhonePosture.UPRIGHT, Surface.ROTATION_0),
            toleranceDeg = 0.5f,
        )
    }

    @Test
    fun uprightHeading_tiltedUpOrDownUpTo30Degrees_preservesCorrectHeadingAndPitch() {
        for (tiltDeg in listOf(-30.0, -15.0, 15.0, 30.0)) {
            val southTilted = buildUprightPortraitRotationMatrix(azimuthDegrees = 180.0, elevationDegrees = tiltDeg)
            val (southHeading, southPitch) = computeHeadingAndPitchFromRotationMatrix(
                rotationMatrix = southTilted,
                posture = PhonePosture.UPRIGHT,
                displayRotation = Surface.ROTATION_0,
            )
            assertAngleClose(expectedDeg = 180f, actualDeg = southHeading, toleranceDeg = 0.5f)
            assertEquals(tiltDeg.toFloat(), southPitch, 0.5f)

            val northTilted = buildUprightPortraitRotationMatrix(azimuthDegrees = 0.0, elevationDegrees = tiltDeg)
            val (northHeading, northPitch) = computeHeadingAndPitchFromRotationMatrix(
                rotationMatrix = northTilted,
                posture = PhonePosture.UPRIGHT,
                displayRotation = Surface.ROTATION_0,
            )
            assertAngleClose(expectedDeg = 0f, actualDeg = northHeading, toleranceDeg = 0.5f)
            assertEquals(tiltDeg.toFloat(), northPitch, 0.5f)
        }
    }

    @Test
    fun uprightHeading_landscapeOrientations_returnsCorrectBackCameraHeading() {
        for (targetAzimuth in listOf(0.0, 90.0, 180.0, 270.0)) {
            // ROTATION_90: phone held horizontally (landscape 90° CCW), device +X points up (+U),
            // device +Y points left, and back camera (-Z_device) points toward targetAzimuth
            val rot90Matrix = buildUprightRotationMatrixForDisplay(
                azimuthDegrees = targetAzimuth,
                displayRotation = Surface.ROTATION_90,
            )
            val heading90 = computeHeadingFromRotationMatrix(
                rotationMatrix = rot90Matrix,
                posture = PhonePosture.UPRIGHT,
                displayRotation = Surface.ROTATION_90,
            )
            assertAngleClose(expectedDeg = targetAzimuth.toFloat(), actualDeg = heading90, toleranceDeg = 0.5f)

            // ROTATION_270: reverse landscape (90° CW), device -X points up (+U),
            // device +Y points right, and back camera (-Z_device) points toward targetAzimuth
            val rot270Matrix = buildUprightRotationMatrixForDisplay(
                azimuthDegrees = targetAzimuth,
                displayRotation = Surface.ROTATION_270,
            )
            val heading270 = computeHeadingFromRotationMatrix(
                rotationMatrix = rot270Matrix,
                posture = PhonePosture.UPRIGHT,
                displayRotation = Surface.ROTATION_270,
            )
            assertAngleClose(expectedDeg = targetAzimuth.toFloat(), actualDeg = heading270, toleranceDeg = 0.5f)
        }
    }

    @Test
    fun switchingBetweenFlatAndUpright_facingSameDirection_doesNotJump180Degrees() {
        // User faces South (180°):
        // 1) Phone held flat with top (+Y_device) pointing South (180°)
        val flatSouthMatrix = floatArrayOf(
            -1f, 0f, 0f, // East:  +X_d points West (-1)
            0f, -1f, 0f, // North: +Y_d points South (-1)
            0f, 0f, 1f,  // Up:    +Z_d points Up (+1)
        )
        val flatHeading = computeHeadingFromRotationMatrix(
            rotationMatrix = flatSouthMatrix,
            posture = PhonePosture.FLAT,
            displayRotation = Surface.ROTATION_0,
        )
        // 2) User tilts phone upright while still facing South (back camera -Z_device points South 180°)
        val uprightSouthMatrix = buildUprightPortraitRotationMatrix(azimuthDegrees = 180.0, elevationDegrees = 0.0)
        val uprightHeading = computeHeadingFromRotationMatrix(
            rotationMatrix = uprightSouthMatrix,
            posture = PhonePosture.UPRIGHT,
            displayRotation = Surface.ROTATION_0,
        )
        assertAngleClose(expectedDeg = 180f, actualDeg = flatHeading, toleranceDeg = 0.5f)
        assertAngleClose(expectedDeg = 180f, actualDeg = uprightHeading, toleranceDeg = 0.5f)
    }

    @Test
    fun permissionManager_resolvePermissionState_tracksGrantedRationaleAndDenied() {
        assertEquals(
            PermissionState.Granted,
            PermissionManager.resolvePermissionState(isGranted = true, shouldShowRationale = false),
        )
        assertEquals(
            PermissionState.Granted,
            PermissionManager.resolvePermissionState(isGranted = true, shouldShowRationale = true),
        )
        assertEquals(
            PermissionState.Rationale,
            PermissionManager.resolvePermissionState(isGranted = false, shouldShowRationale = true),
        )
        assertEquals(
            PermissionState.Denied,
            PermissionManager.resolvePermissionState(isGranted = false, shouldShowRationale = false),
        )
    }

    @Test
    fun compassSensorStatusActive_preservesPostureSpecificHeadingsAndDisplayRotation() {
        val quat = com.compass.app.utils.SkyQuaternion.fromUprightLookAzAlt(125.0, 22.0)
        val status = com.compass.app.sensors.CompassSensorStatus.Active(
            headingDegrees = 125f,
            accuracy = com.compass.app.sensors.SensorAccuracy.HIGH,
            cameraPitchDegrees = 22f,
            uprightHeadingDegrees = 125f,
            uprightPitchDegrees = 22f,
            flatHeadingDegrees = 12f,
            cameraRollDegrees = -8f,
            uprightWorldQuaternion = quat,
            displayRotation = com.compass.app.utils.SkyDisplayRotation.ROTATION_90,
        )
        assertEquals(125f, status.uprightHeadingDegrees, 0.001f)
        assertEquals(12f, status.flatHeadingDegrees, 0.001f)
        assertEquals(-8f, status.cameraRollDegrees, 0.001f)
        assertEquals(quat, status.uprightWorldQuaternion)
        assertEquals(
            com.compass.app.utils.SkyDisplayRotation.ROTATION_0,
            com.compass.app.sensors.androidDisplayRotationToSky(Surface.ROTATION_0),
        )
        assertEquals(
            com.compass.app.utils.SkyDisplayRotation.ROTATION_90,
            com.compass.app.sensors.androidDisplayRotationToSky(Surface.ROTATION_90),
        )
        assertEquals(
            com.compass.app.utils.SkyDisplayRotation.ROTATION_180,
            com.compass.app.sensors.androidDisplayRotationToSky(Surface.ROTATION_180),
        )
        assertEquals(
            com.compass.app.utils.SkyDisplayRotation.ROTATION_270,
            com.compass.app.sensors.androidDisplayRotationToSky(Surface.ROTATION_270),
        )
    }

    /**
     * Constructs a valid 3x3 world-from-device rotation matrix in Android's (East, North, Up) frame
     * for a phone held upright in portrait (`ROTATION_0`) with the back camera (`-Z_device`)
     * pointing at [azimuthDegrees] (0° = North, 90° = East, 180° = South, 270° = West) and
     * tilted up/down by [elevationDegrees] from the horizon.
     */
    private fun buildUprightPortraitRotationMatrix(
        azimuthDegrees: Double,
        elevationDegrees: Double,
    ): FloatArray {
        val az = Math.toRadians(azimuthDegrees)
        val el = Math.toRadians(elevationDegrees)

        // Forward vector F = -Z_device (back camera direction) in (E, N, U):
        val fE = sin(az) * cos(el)
        val fN = cos(az) * cos(el)
        val fU = sin(el)

        // Device +X_device points horizontal right: (cos(az), -sin(az), 0)
        val xE = cos(az).toFloat()
        val xN = (-sin(az)).toFloat()
        val xU = 0f

        // Device +Y_device (top of phone) points perpendicular to F in the vertical plane:
        val yE = (-sin(az) * sin(el)).toFloat()
        val yN = (-cos(az) * sin(el)).toFloat()
        val yU = cos(el).toFloat()

        // Device +Z_device (out of front screen) = -F:
        val zE = (-fE).toFloat()
        val zN = (-fN).toFloat()
        val zU = (-fU).toFloat()

        return floatArrayOf(
            xE, yE, zE,
            xN, yN, zN,
            xU, yU, zU,
        )
    }

    private fun buildUprightRotationMatrixForDisplay(
        azimuthDegrees: Double,
        displayRotation: Int,
    ): FloatArray {
        val az = Math.toRadians(azimuthDegrees)
        // Screen-right in world (E, N, U): (cos(az), -sin(az), 0)
        val rE = cos(az).toFloat()
        val rN = (-sin(az)).toFloat()
        val rU = 0f
        // Screen-up in world (E, N, U): (0, 0, 1)
        val uE = 0f
        val uN = 0f
        val uU = 1f
        // Out of front screen (+Z_device) in world (E, N, U): (-sin(az), -cos(az), 0)
        val zE = (-sin(az)).toFloat()
        val zN = (-cos(az)).toFloat()
        val zU = 0f

        // Map screen-right (R) and screen-up (U) back to physical device +X_d and +Y_d:
        val (xCol, yCol) = when (displayRotation) {
            Surface.ROTATION_90 -> {
                // In ROTATION_90 (90° CCW), +X_d is screen-up (U) and +Y_d is screen-left (-R)
                Triple(uE, uN, uU) to Triple(-rE, -rN, -rU)
            }
            Surface.ROTATION_180 -> {
                Triple(-rE, -rN, -rU) to Triple(-uE, -uN, -uU)
            }
            Surface.ROTATION_270 -> {
                // In ROTATION_270 (90° CW), +X_d is screen-down (-U) and +Y_d is screen-right (R)
                Triple(-uE, -uN, -uU) to Triple(rE, rN, rU)
            }
            else -> {
                Triple(rE, rN, rU) to Triple(uE, uN, uU)
            }
        }

        return floatArrayOf(
            xCol.first, yCol.first, zE,
            xCol.second, yCol.second, zN,
            xCol.third, yCol.third, zU,
        )
    }

    private fun buildFlatRotationMatrixForDisplay(
        azimuthDegrees: Double,
        displayRotation: Int,
    ): FloatArray {
        val az = Math.toRadians(azimuthDegrees)
        // Phone lying flat (front screen +Z_device points straight World Up +U):
        // Screen-top in flat view points along desired azimuth: (sin(az), cos(az), 0)
        // Screen-right in flat view points perpendicular clockwise: (cos(az), -sin(az), 0)
        val rE = cos(az).toFloat()
        val rN = (-sin(az)).toFloat()
        val rU = 0f
        val uE = sin(az).toFloat()
        val uN = cos(az).toFloat()
        val uU = 0f
        val zE = 0f
        val zN = 0f
        val zU = 1f

        val (xCol, yCol) = when (displayRotation) {
            Surface.ROTATION_90 -> Triple(uE, uN, uU) to Triple(-rE, -rN, -rU)
            Surface.ROTATION_180 -> Triple(-rE, -rN, -rU) to Triple(-uE, -uN, -uU)
            Surface.ROTATION_270 -> Triple(-uE, -uN, -uU) to Triple(rE, rN, rU)
            else -> Triple(rE, rN, rU) to Triple(uE, uN, uU)
        }

        return floatArrayOf(
            xCol.first, yCol.first, zE,
            xCol.second, yCol.second, zN,
            xCol.third, yCol.third, zU,
        )
    }

    private fun assertAngleClose(expectedDeg: Float, actualDeg: Float, toleranceDeg: Float) {
        val delta = kotlin.math.abs(DirectionUtils.shortestAngleDelta(expectedDeg, actualDeg))
        assertTrue(
            "Expected heading ~$expectedDeg°, but got $actualDeg° (delta=$delta°)",
            delta <= toleranceDeg,
        )
    }
}
