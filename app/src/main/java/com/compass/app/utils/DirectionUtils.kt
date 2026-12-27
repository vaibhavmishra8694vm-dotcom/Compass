package com.compass.app.utils

import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.roundToInt

/**
 * Circular angle math and 16-point compass rose formatting helpers.
 */
object DirectionUtils {

    private const val STILL_DELTA_THRESHOLD_DEG = 1.5f
    private const val FAST_DELTA_THRESHOLD_DEG = 8.0f
    private const val FAST_MOVING_ALPHA = 0.75f
    private const val DEFAULT_STILL_ALPHA = 0.10f
    private const val REFERENCE_INTERVAL_MS = 20f
    private const val MIN_INTERVAL_MS = 1L
    private const val MAX_INTERVAL_MS = 250L

    private val CARDINAL_ABBREVIATIONS = arrayOf(
        "N", "NNE", "NE", "ENE",
        "E", "ESE", "SE", "SSE",
        "S", "SSW", "SW", "WSW",
        "W", "WNW", "NW", "NNW",
    )

    private val CARDINAL_FULL_NAMES = arrayOf(
        "North", "North-Northeast", "Northeast", "East-Northeast",
        "East", "East-Southeast", "Southeast", "South-Southeast",
        "South", "South-Southwest", "Southwest", "West-Southwest",
        "West", "West-Northwest", "Northwest", "North-Northwest",
    )

    /**
     * Wraps any angle in degrees into the canonical [0f, 360f) range.
     */
    fun normalizeAngle(degrees: Float): Float {
        if (!degrees.isFinite()) return 0f
        val mod = degrees % 360f
        val wrapped = if (mod < 0f) mod + 360f else mod
        return if (wrapped >= 360f || wrapped == 0f) 0f else wrapped
    }

    /**
     * Returns the signed shortest angular delta from [from] to [to] in (-180f, 180f].
     * For example, from 358f to 2f returns +4f, and from 2f to 358f returns -4f.
     */
    fun shortestAngleDelta(from: Float, to: Float): Float {
        var delta = normalizeAngle(to) - normalizeAngle(from)
        if (delta > 180f) delta -= 360f
        if (delta <= -180f) delta += 360f
        return delta
    }

    /**
     * Applies a circular-safe exponential low-pass filter so jitter is damped without
     * causing wraparound spikes across the 359° / 0° boundary.
     */
    fun applyCircularLowPassFilter(
        previous: Float?,
        target: Float,
        alpha: Float = 0.16f,
    ): Float {
        val normalizedTarget = normalizeAngle(target)
        if (previous == null) return normalizedTarget
        val delta = shortestAngleDelta(previous, normalizedTarget)
        return normalizeAngle(previous + alpha * delta)
    }

    /**
     * Applies an adaptive, time-based circular filter across the [0, 360) boundary:
     * - Small deltas (< ~1.5°) use the low [stillAlpha] to suppress hand jitter.
     * - Large deltas (> ~8°) blend up to a fast alpha (0.75) regardless of [stillAlpha] so the
     *   compass tracks quick turns immediately.
     * - Adjusts the smoothing factor for elapsed [deltaTimeMs] relative to a 50 Hz (20 ms) cadence.
     */
    fun applyAdaptiveCircularFilter(
        previous: Float?,
        target: Float,
        stillAlpha: Float = DEFAULT_STILL_ALPHA,
        deltaTimeMs: Long = 20L,
    ): Float {
        val normalizedTarget = normalizeAngle(target)
        if (previous == null) return normalizedTarget

        val delta = shortestAngleDelta(previous, normalizedTarget)
        val absDelta = abs(delta)

        val t = ((absDelta - STILL_DELTA_THRESHOLD_DEG) /
            (FAST_DELTA_THRESHOLD_DEG - STILL_DELTA_THRESHOLD_DEG)).coerceIn(0f, 1f)
        val blend = t * t * (3f - 2f * t)
        val clampedStillAlpha = stillAlpha.coerceIn(0.01f, FAST_MOVING_ALPHA)
        val baseAlpha = clampedStillAlpha + (FAST_MOVING_ALPHA - clampedStillAlpha) * blend

        val clampedDtMs = deltaTimeMs.coerceIn(MIN_INTERVAL_MS, MAX_INTERVAL_MS)
        val dtRatio = clampedDtMs / REFERENCE_INTERVAL_MS
        val effectiveAlpha = (1.0 - (1.0 - baseAlpha.toDouble()).pow(dtRatio.toDouble()))
            .toFloat()
            .coerceIn(0.01f, 0.98f)

        return normalizeAngle(previous + effectiveAlpha * delta)
    }

    /**
     * Advances a continuous (unwrapped) angle from [previousUnwrapped] to match [targetWrapped]
     * along the shortest arc. Keeping an unwrapped value lets Compose animate 359° -> 0°
     * smoothly (+1°) instead of spinning 359° backwards.
     */
    fun unwrapAngle(previousUnwrapped: Float, targetWrapped: Float): Float {
        val delta = shortestAngleDelta(previousUnwrapped, targetWrapped)
        return previousUnwrapped + delta
    }

    /**
     * Returns the 16-point compass abbreviation (e.g., "N", "NNE", "W") for [degrees].
     */
    fun getCardinalDirection(degrees: Float): String {
        val index = getSectorIndex(degrees)
        return CARDINAL_ABBREVIATIONS[index]
    }

    /**
     * Returns the full readable direction name (e.g., "North", "West-Northwest") for [degrees].
     */
    fun getCardinalFullName(degrees: Float): String {
        val index = getSectorIndex(degrees)
        return CARDINAL_FULL_NAMES[index]
    }

    enum class TurnDirection {
        ON_COURSE,
        TURN_LEFT,
        TURN_RIGHT,
    }

    data class BearingDeviation(
        val signedDegrees: Float,
        val roundedDegrees: Int,
        val turnDirection: TurnDirection,
    )

    /**
     * Computes signed angular deviation of [currentHeadingDegrees] relative to [lockedBearingDegrees],
     * wrapping cleanly across 359° / 0°.
     * Positive deviation means the user drifted clockwise (must turn left); negative means
     * counter-clockwise (must turn right).
     */
    fun calculateBearingDeviation(
        currentHeadingDegrees: Float,
        lockedBearingDegrees: Float,
    ): BearingDeviation {
        val signedDelta = shortestAngleDelta(
            from = lockedBearingDegrees,
            to = currentHeadingDegrees,
        )
        val rounded = signedDelta.roundToInt()
        val direction = when {
            rounded > 0 -> TurnDirection.TURN_LEFT
            rounded < 0 -> TurnDirection.TURN_RIGHT
            else -> TurnDirection.ON_COURSE
        }
        return BearingDeviation(
            signedDegrees = signedDelta,
            roundedDegrees = rounded,
            turnDirection = direction,
        )
    }

    private fun getSectorIndex(degrees: Float): Int {
        val normalized = normalizeAngle(degrees)
        // Each of the 16 sectors spans 22.5 degrees, centered on 0°, 22.5°, 45°, etc.
        return ((normalized / 22.5f).roundToInt()) % CARDINAL_ABBREVIATIONS.size
    }
}
