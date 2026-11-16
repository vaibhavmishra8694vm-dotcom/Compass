package com.example.utils

import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Pure, offline spherical geometry helpers for arbitrary waypoint bearings and distances.
 * Zero Android dependencies and zero network usage.
 */
object GeoUtils {

    private const val EARTH_RADIUS_METERS = 6_371_000.0

    /**
     * Computes the initial great-circle bearing (forward azimuth in [0.0, 360.0), True North based)
     * from ([lat1], [lon1]) to ([lat2], [lon2]).
     */
    fun bearingTo(
        lat1: Double,
        lon1: Double,
        lat2: Double,
        lon2: Double,
    ): Double {
        val phi1 = Math.toRadians(lat1)
        val phi2 = Math.toRadians(lat2)
        val deltaLambda = Math.toRadians(lon2 - lon1)

        val y = sin(deltaLambda) * cos(phi2)
        val x = cos(phi1) * sin(phi2) - sin(phi1) * cos(phi2) * cos(deltaLambda)
        val bearingDeg = Math.toDegrees(atan2(y, x))

        return ((bearingDeg % 360.0) + 360.0) % 360.0
    }

    /**
     * Computes the great-circle distance in meters between ([lat1], [lon1]) and ([lat2], [lon2])
     * using the haversine formula.
     */
    fun distanceMeters(
        lat1: Double,
        lon1: Double,
        lat2: Double,
        lon2: Double,
    ): Double {
        val phi1 = Math.toRadians(lat1)
        val phi2 = Math.toRadians(lat2)
        val deltaPhi = Math.toRadians(lat2 - lat1)
        val deltaLambda = Math.toRadians(lon2 - lon1)

        val sinHalfPhi = sin(deltaPhi / 2.0)
        val sinHalfLambda = sin(deltaLambda / 2.0)
        val a = sinHalfPhi * sinHalfPhi +
            cos(phi1) * cos(phi2) * sinHalfLambda * sinHalfLambda
        val c = 2.0 * atan2(sqrt(a), sqrt((1.0 - a).coerceAtLeast(0.0)))

        return EARTH_RADIUS_METERS * c
    }

    /**
     * Returns true when [headingDegrees] is within ±[toleranceDegrees] of [targetBearingDegrees],
     * safely handling 359° / 0° wraparound.
     */
    fun isFacingBearing(
        headingDegrees: Float,
        targetBearingDegrees: Double,
        toleranceDegrees: Float = 3f,
    ): Boolean {
        val delta = DirectionUtils.shortestAngleDelta(headingDegrees, targetBearingDegrees.toFloat())
        return abs(delta) <= toleranceDegrees
    }
}
