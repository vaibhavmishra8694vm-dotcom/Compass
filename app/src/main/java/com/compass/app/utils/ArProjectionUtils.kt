package com.compass.app.utils

import kotlin.math.abs
import kotlin.math.atan
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.tan

/**
 * Direction indicator shown at the screen edge when a target bearing lies outside the camera FOV.
 */
enum class OffscreenDirection {
    LEFT,
    RIGHT,
}

/**
 * Horizontal screen-space projection result for an azimuth bearing in the camera viewport.
 */
data class ArHorizontalProjection(
    val normalizedX: Float,
    val xPx: Float,
    val isOnScreen: Boolean,
    val offscreenDirection: OffscreenDirection?,
    val signedDeltaDegrees: Float,
)

/**
 * Screen-space 2D projection result including elevation (altitude angle above the horizon).
 */
data class ArPointProjection(
    val horizontal: ArHorizontalProjection,
    val normalizedY: Float,
    val yPx: Float,
    val isVerticallyInView: Boolean,
)

/**
 * Pure Kotlin projection and camera Field-of-View math for the AR compass overlay.
 * Zero Android dependencies so all calculations are cleanly testable on the JVM.
 */
object ArProjectionUtils {

    const val DEFAULT_HORIZONTAL_FOV_DEG = 55f
    const val DEFAULT_VERTICAL_FOV_DEG = 70f
    private const val MIN_FOV_DEG = 20f
    private const val MAX_FOV_DEG = 140f

    /**
     * Projects a [targetBearingDegrees] onto horizontal viewport coordinates `[0f, viewportWidthPx]`
     * given the current camera [headingDegrees] and [horizontalFovDegrees].
     *
     * Handles `359° <-> 0°` wraparound via [DirectionUtils.shortestAngleDelta].
     */
    fun projectBearingToScreenX(
        targetBearingDegrees: Float,
        headingDegrees: Float,
        horizontalFovDegrees: Float,
        viewportWidthPx: Float,
    ): ArHorizontalProjection {
        val safeFov = horizontalFovDegrees.coerceIn(MIN_FOV_DEG, MAX_FOV_DEG)
        val deltaDeg = DirectionUtils.shortestAngleDelta(
            from = headingDegrees,
            to = targetBearingDegrees,
        )
        val halfFov = safeFov / 2f
        val normalizedX = 0.5f + (deltaDeg / safeFov)
        val xPx = normalizedX * viewportWidthPx
        val isOnScreen = abs(deltaDeg) <= halfFov
        val offscreenDirection = when {
            isOnScreen -> null
            deltaDeg < 0f -> OffscreenDirection.LEFT
            else -> OffscreenDirection.RIGHT
        }

        return ArHorizontalProjection(
            normalizedX = normalizedX,
            xPx = xPx,
            isOnScreen = isOnScreen,
            offscreenDirection = offscreenDirection,
            signedDeltaDegrees = deltaDeg,
        )
    }

    /**
     * Projects both azimuth ([targetBearingDegrees]) and elevation ([targetAltitudeDegrees])
     * into viewport coordinates relative to the camera's [headingDegrees] and [cameraPitchDegrees].
     */
    fun projectSphericalPoint(
        targetBearingDegrees: Float,
        targetAltitudeDegrees: Float,
        headingDegrees: Float,
        cameraPitchDegrees: Float,
        horizontalFovDegrees: Float,
        verticalFovDegrees: Float,
        viewportWidthPx: Float,
        viewportHeightPx: Float,
    ): ArPointProjection {
        val horizontal = projectBearingToScreenX(
            targetBearingDegrees = targetBearingDegrees,
            headingDegrees = headingDegrees,
            horizontalFovDegrees = horizontalFovDegrees,
            viewportWidthPx = viewportWidthPx,
        )
        val safeVFov = verticalFovDegrees.coerceIn(MIN_FOV_DEG, MAX_FOV_DEG)
        val deltaAltDeg = targetAltitudeDegrees - cameraPitchDegrees
        val normalizedY = 0.5f - (deltaAltDeg / safeVFov)
        val yPx = normalizedY * viewportHeightPx
        val isVerticallyInView = abs(deltaAltDeg) <= (safeVFov / 2f)

        return ArPointProjection(
            horizontal = horizontal,
            normalizedY = normalizedY,
            yPx = yPx,
            isVerticallyInView = isVerticallyInView,
        )
    }

    /**
     * Builds an orthonormal ENU camera basis `(right, up, forward)` from upright camera
     * [headingDegrees], [cameraPitchDegrees] (positive upward), and clockwise screen [cameraRollDegrees].
     */
    fun basisFromHeadingPitchRoll(
        headingDegrees: Float,
        cameraPitchDegrees: Float,
        cameraRollDegrees: Float = 0f,
    ): SkyCameraBasisEnu {
        val azRad = Math.toRadians(headingDegrees.toDouble())
        val altRad = Math.toRadians(cameraPitchDegrees.toDouble().coerceIn(-89.9, 89.9))
        val cAz = cos(azRad)
        val sAz = sin(azRad)
        val cAlt = cos(altRad)
        val sAlt = sin(altRad)

        val forward = EnuVec3(cAlt * sAz, cAlt * cAz, sAlt).normalized(EnuVec3.NORTH)
        val zeroRollRight = EnuVec3(cAz, -sAz, 0.0).normalized(EnuVec3.EAST)
        val zeroRollUp = EnuVec3(-sAlt * sAz, -sAlt * cAz, cAlt).normalized(EnuVec3.UP)

        val rollRad = Math.toRadians(cameraRollDegrees.toDouble())
        val cR = cos(rollRad)
        val sR = sin(rollRad)
        val right = (zeroRollRight * cR - zeroRollUp * sR).normalized(zeroRollRight)
        val up = (zeroRollUp * cR + zeroRollRight * sR).normalized(zeroRollUp)
        return SkyCameraBasisEnu(right = right, up = up, forward = forward)
    }

    /**
     * Projects a celestial or sky direction `(targetBearingDegrees, targetAltitudeDegrees)` through a
     * true 3D rectilinear pinhole camera oriented by [basis], matching CameraX `PreviewView(FILL_CENTER)`
     * perspective geometry, `cos(alt)` azimuthal convergence near zenith, and device roll.
     */
    fun projectEnuRectilinear(
        targetBearingDegrees: Float,
        targetAltitudeDegrees: Float,
        basis: SkyCameraBasisEnu,
        horizontalFovDegrees: Float,
        verticalFovDegrees: Float,
        viewportWidthPx: Float,
        viewportHeightPx: Float,
    ): ArPointProjection {
        val safeHFov = horizontalFovDegrees.coerceIn(MIN_FOV_DEG, MAX_FOV_DEG)
        val safeVFov = verticalFovDegrees.coerceIn(MIN_FOV_DEG, MAX_FOV_DEG)

        val targetVec = EnuVec3.fromAzAlt(
            azDeg = targetBearingDegrees.toDouble(),
            altDeg = targetAltitudeDegrees.toDouble(),
        )
        val xCam = targetVec.dot(basis.right)
        val yCam = targetVec.dot(basis.up)
        val zCam = targetVec.dot(basis.forward)

        // Signed camera-plane horizontal turn angle in [-180, 180]
        val turnDeg = Math.toDegrees(atan2(xCam, zCam)).toFloat()
        val tanHalfH = tan(Math.toRadians(safeHFov * 0.5)).coerceAtLeast(1e-4)
        val tanHalfV = tan(Math.toRadians(safeVFov * 0.5)).coerceAtLeast(1e-4)

        val isInFront = zCam > 1e-3
        val uNorm = if (isInFront) (xCam / zCam) / tanHalfH else if (xCam >= 0.0) 10.0 else -10.0
        val vNorm = if (isInFront) (yCam / zCam) / tanHalfV else if (yCam >= 0.0) 10.0 else -10.0

        val normalizedX = (0.5 + 0.5 * uNorm).toFloat()
        val normalizedY = (0.5 - 0.5 * vNorm).toFloat()
        val xPx = normalizedX * viewportWidthPx
        val yPx = normalizedY * viewportHeightPx

        val isHorizontallyInView = isInFront && abs(uNorm) <= 1.0
        val isVerticallyInView = isInFront && abs(vNorm) <= 1.0
        val offscreenDirection = when {
            isHorizontallyInView -> null
            turnDeg < 0f -> OffscreenDirection.LEFT
            else -> OffscreenDirection.RIGHT
        }

        return ArPointProjection(
            horizontal = ArHorizontalProjection(
                normalizedX = normalizedX,
                xPx = xPx,
                isOnScreen = isHorizontallyInView,
                offscreenDirection = offscreenDirection,
                signedDeltaDegrees = turnDeg,
            ),
            normalizedY = normalizedY,
            yPx = yPx,
            isVerticallyInView = isVerticallyInView,
        )
    }

    /**
     * Convenience rectilinear 3D projection when orientation is supplied as `(heading, pitch, roll)`.
     */
    fun projectRectilinearSpherical(
        targetBearingDegrees: Float,
        targetAltitudeDegrees: Float,
        headingDegrees: Float,
        cameraPitchDegrees: Float,
        cameraRollDegrees: Float = 0f,
        horizontalFovDegrees: Float,
        verticalFovDegrees: Float,
        viewportWidthPx: Float,
        viewportHeightPx: Float,
    ): ArPointProjection = projectEnuRectilinear(
        targetBearingDegrees = targetBearingDegrees,
        targetAltitudeDegrees = targetAltitudeDegrees,
        basis = basisFromHeadingPitchRoll(
            headingDegrees = headingDegrees,
            cameraPitchDegrees = cameraPitchDegrees,
            cameraRollDegrees = cameraRollDegrees,
        ),
        horizontalFovDegrees = horizontalFovDegrees,
        verticalFovDegrees = verticalFovDegrees,
        viewportWidthPx = viewportWidthPx,
        viewportHeightPx = viewportHeightPx,
    )

    /**
     * Projects a ground/horizon bearing (`Qibla`, `Waypoint`, `Trail`) onto horizontal rectilinear
     * viewport coordinates `[0f, viewportWidthPx]` so it aligns with both the camera center and
     * the horizon lens perspective without distorting when the camera pitches skyward.
     */
    fun projectHorizonBearingRectilinear(
        targetBearingDegrees: Float,
        headingDegrees: Float,
        horizontalFovDegrees: Float,
        viewportWidthPx: Float,
    ): ArHorizontalProjection {
        val safeFov = horizontalFovDegrees.coerceIn(MIN_FOV_DEG, MAX_FOV_DEG)
        val deltaDeg = DirectionUtils.shortestAngleDelta(
            from = headingDegrees,
            to = targetBearingDegrees,
        )
        val halfFov = safeFov / 2f
        val isOnScreen = abs(deltaDeg) <= halfFov
        val tanHalfH = tan(Math.toRadians(safeFov * 0.5)).coerceAtLeast(1e-4)
        val normalizedX = if (abs(deltaDeg) < 89.5f) {
            (0.5 + 0.5 * (tan(Math.toRadians(deltaDeg.toDouble())) / tanHalfH)).toFloat()
        } else {
            if (deltaDeg < 0f) -10f else 11f
        }
        val offscreenDirection = when {
            isOnScreen -> null
            deltaDeg < 0f -> OffscreenDirection.LEFT
            else -> OffscreenDirection.RIGHT
        }
        return ArHorizontalProjection(
            normalizedX = normalizedX,
            xPx = normalizedX * viewportWidthPx,
            isOnScreen = isOnScreen,
            offscreenDirection = offscreenDirection,
            signedDeltaDegrees = deltaDeg,
        )
    }

    /**
     * Computes effective horizontal and vertical FOV in degrees for a CameraX `PreviewView`
     * configured with `FILL_CENTER`, accounting for sensor orientation relative to display
     * rotation, optional CameraX Preview stream aspect ratio ([streamAspect]), active zoom ratio,
     * and center-cropping.
     */
    fun computeEffectiveFovDegrees(
        sensorWidthMm: Float,
        sensorHeightMm: Float,
        focalLengthMm: Float,
        viewWidthPx: Float,
        viewHeightPx: Float,
        sensorOrientationDeg: Int,
        displayRotationDeg: Int = 0,
        zoomRatio: Float = 1f,
        streamAspect: Float? = null,
    ): Pair<Float, Float> {
        if (sensorWidthMm <= 0f || sensorHeightMm <= 0f || focalLengthMm <= 0f ||
            viewWidthPx <= 0f || viewHeightPx <= 0f
        ) {
            return DEFAULT_HORIZONTAL_FOV_DEG to DEFAULT_VERTICAL_FOV_DEG
        }

        val relativeOrient = ((sensorOrientationDeg - displayRotationDeg) % 360 + 360) % 360
        val isQuarterTurn = relativeOrient == 90 || relativeOrient == 270
        val orientedSensorW = if (isQuarterTurn) sensorHeightMm else sensorWidthMm
        val orientedSensorH = if (isQuarterTurn) sensorWidthMm else sensorHeightMm

        val sensorAspect = orientedSensorW / orientedSensorH
        val viewAspect = viewWidthPx / viewHeightPx

        // Stage 1: Camera2 crops the active sensor array to the selected Preview stream aspect ratio (if known).
        val targetStreamAspect = streamAspect?.takeIf { it.isFinite() && it > 0f } ?: sensorAspect
        val streamSensorW: Float
        val streamSensorH: Float
        if (targetStreamAspect < sensorAspect) {
            streamSensorH = orientedSensorH
            streamSensorW = orientedSensorH * targetStreamAspect
        } else {
            streamSensorW = orientedSensorW
            streamSensorH = orientedSensorW / targetStreamAspect
        }

        // Stage 2: PreviewView(FILL_CENTER) center-crops the Preview stream to the viewport aspect ratio.
        val effectiveSensorW: Float
        val effectiveSensorH: Float
        if (viewAspect < targetStreamAspect) {
            effectiveSensorH = streamSensorH
            effectiveSensorW = streamSensorH * viewAspect
        } else {
            effectiveSensorW = streamSensorW
            effectiveSensorH = streamSensorW / viewAspect
        }

        val effectiveFocalMm = focalLengthMm * zoomRatio.takeIf { it.isFinite() && it > 0f }?.coerceIn(0.5f, 20f).let { it ?: 1f }
        val hFov = Math.toDegrees(2.0 * atan((effectiveSensorW / (2.0 * effectiveFocalMm))))
            .toFloat()
            .coerceIn(MIN_FOV_DEG, MAX_FOV_DEG)
        val vFov = Math.toDegrees(2.0 * atan((effectiveSensorH / (2.0 * effectiveFocalMm))))
            .toFloat()
            .coerceIn(MIN_FOV_DEG, MAX_FOV_DEG)

        return hFov to vFov
    }

    /**
     * Converts an angle in degrees to its tangent for rectilinear validation.
     */
    internal fun tanDeg(degrees: Float): Float = tan(Math.toRadians(degrees.toDouble())).toFloat()
}
