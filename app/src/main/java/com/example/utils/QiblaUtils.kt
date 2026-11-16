package com.example.utils

import java.util.Locale
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Pure, offline spherical geometry calculations for Qibla direction and distance to the Kaaba.
 * No network calls are made.
 */
object QiblaUtils {

    const val KAABA_LATITUDE = 21.4225
    const val KAABA_LONGITUDE = 39.8262
    private const val EARTH_RADIUS_KM = 6371.0

    /**
     * Computes the initial great-circle bearing (forward azimuth, 0°..360° relative to True North)
     * from ([lat], [lon]) to the Kaaba in Mecca.
     */
    fun qiblaBearing(lat: Double, lon: Double): Double {
        val phi1 = Math.toRadians(lat)
        val phi2 = Math.toRadians(KAABA_LATITUDE)
        val deltaLambda = Math.toRadians(KAABA_LONGITUDE - lon)

        val y = sin(deltaLambda) * cos(phi2)
        val x = cos(phi1) * sin(phi2) - sin(phi1) * cos(phi2) * cos(deltaLambda)
        val bearingDeg = Math.toDegrees(atan2(y, x))

        return ((bearingDeg % 360.0) + 360.0) % 360.0
    }

    /**
     * Computes the great-circle distance in kilometers from ([lat], [lon]) to the Kaaba
     * using the haversine formula.
     */
    fun distanceToKaabaKm(lat: Double, lon: Double): Double {
        val phi1 = Math.toRadians(lat)
        val phi2 = Math.toRadians(KAABA_LATITUDE)
        val deltaPhi = Math.toRadians(KAABA_LATITUDE - lat)
        val deltaLambda = Math.toRadians(KAABA_LONGITUDE - lon)

        val sinHalfPhi = sin(deltaPhi / 2.0)
        val sinHalfLambda = sin(deltaLambda / 2.0)
        val a = sinHalfPhi * sinHalfPhi +
            cos(phi1) * cos(phi2) * sinHalfLambda * sinHalfLambda
        val c = 2.0 * atan2(sqrt(a), sqrt(1.0 - a))

        return EARTH_RADIUS_KM * c
    }

    /**
     * Returns true when [trueHeadingDegrees] is within [toleranceDegrees] of [qiblaBearingDegrees],
     * safely handling 359° / 0° wraparound.
     */
    fun isFacingQibla(
        trueHeadingDegrees: Float,
        qiblaBearingDegrees: Double,
        toleranceDegrees: Float = 3f,
    ): Boolean {
        val delta = DirectionUtils.shortestAngleDelta(trueHeadingDegrees, qiblaBearingDegrees.toFloat())
        return abs(delta) <= toleranceDegrees
    }

    /**
     * Formats distance cleanly with thousands separator, e.g. "3,120 km".
     */
    fun formatDistanceKm(distanceKm: Double): String =
        String.format(Locale.US, "%,d km", distanceKm.roundToInt())
}
