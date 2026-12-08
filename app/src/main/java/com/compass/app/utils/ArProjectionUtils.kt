package com.compass.app.utils

import kotlin.math.abs
import kotlin.math.atan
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
 * Pure Kotlin, offline projection and camera Field-of-View math for the AR compass overlay.
 * Zero Android dependencies so all calculations are cleanly testable on the JVM.
 */
object ArProjectionUtils {

    const val DEFAULT_HORIZONTAL_FOV_DEG = 55f
    const val DEFAULT_VERTICAL_FOV_DEG = 70f
    private const val MIN_FOV_DEG = 20f
    private const val MAX_FOV_DEG = 140f

    /**
     * Projects a [targetBearingDegrees] onto horizontal viewport coordinates [0f, viewportWidthPx]
     * given the current camera [headingDegrees] and [horizontalFovDegrees].
     *
     * Handles 359° <-> 0° wraparound via [DirectionUtils.shortestAngleDelta]:
     * - delta == 0° -> center (0.5 * viewportWidthPx)
     * - delta within [-hFov/2, +hFov/2] -> on screen
     * - delta < -hFov/2 -> off screen to the LEFT
     * - delta > +hFov/2 -> off screen to the RIGHT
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
     * into viewport coordinates relative to the camera's [headingDegrees] and [cameraPitchDegrees]
     * (positive pitch = camera tilted upward toward the sky).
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
        // Higher altitude sits higher on screen (smaller Y coordinate)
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
     * Computes effective horizontal and vertical FOV in degrees for a CameraX PreviewView
     * configured with FILL_CENTER, accounting for sensor orientation and center-cropping.
     */
    fun computeEffectiveFovDegrees(
        sensorWidthMm: Float,
        sensorHeightMm: Float,
        focalLengthMm: Float,
        viewWidthPx: Float,
        viewHeightPx: Float,
        sensorOrientationDeg: Int,
    ): Pair<Float, Float> {
        if (sensorWidthMm <= 0f || sensorHeightMm <= 0f || focalLengthMm <= 0f ||
            viewWidthPx <= 0f || viewHeightPx <= 0f
        ) {
            return DEFAULT_HORIZONTAL_FOV_DEG to DEFAULT_VERTICAL_FOV_DEG
        }

        val isQuarterTurn = ((sensorOrientationDeg % 180) + 180) % 180 == 90
        val orientedSensorW = if (isQuarterTurn) sensorHeightMm else sensorWidthMm
        val orientedSensorH = if (isQuarterTurn) sensorWidthMm else sensorHeightMm

        val sensorAspect = orientedSensorW / orientedSensorH
        val viewAspect = viewWidthPx / viewHeightPx

        // With FILL_CENTER, the wider dimension gets cropped while the narrower one keeps full span
        val effectiveSensorW: Float
        val effectiveSensorH: Float
        if (viewAspect < sensorAspect) {
            effectiveSensorH = orientedSensorH
            effectiveSensorW = orientedSensorH * viewAspect
        } else {
            effectiveSensorW = orientedSensorW
            effectiveSensorH = orientedSensorW / viewAspect
        }

        val hFov = Math.toDegrees(2.0 * atan((effectiveSensorW / (2.0 * focalLengthMm))))
            .toFloat()
            .coerceIn(MIN_FOV_DEG, MAX_FOV_DEG)
        val vFov = Math.toDegrees(2.0 * atan((effectiveSensorH / (2.0 * focalLengthMm))))
            .toFloat()
            .coerceIn(MIN_FOV_DEG, MAX_FOV_DEG)

        return hFov to vFov
    }

    /**
     * Converts a focal length / sensor dimension FOV check helper for rectilinear validation.
     */
    internal fun tanDeg(degrees: Float): Float = tan(Math.toRadians(degrees.toDouble())).toFloat()
}
