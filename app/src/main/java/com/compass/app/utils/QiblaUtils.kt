package com.compass.app.utils

import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Pure, offline WGS-84 ellipsoidal geodesy calculations for Qibla direction and distance
 * to the Kaaba in Mecca. Delegates directly to [GeoUtils] (Vincenty inverse).
 * Zero Android dependencies and zero network calls.
 */
object QiblaUtils {

    const val KAABA_LATITUDE = 21.4225
    const val KAABA_LONGITUDE = 39.8262

    /**
     * Computes the initial WGS-84 geodesic bearing (forward azimuth in `[0, 360)` relative to
     * True North) from ([lat], [lon]) to the Kaaba in Mecca.
     */
    fun qiblaBearing(lat: Double, lon: Double): Double =
        GeoUtils.bearingTo(lat, lon, KAABA_LATITUDE, KAABA_LONGITUDE)

    /**
     * Computes the WGS-84 ellipsoidal geodesic distance in kilometers from ([lat], [lon])
     * to the Kaaba in Mecca.
     */
    fun distanceToKaabaKm(lat: Double, lon: Double): Double =
        GeoUtils.distanceMeters(lat, lon, KAABA_LATITUDE, KAABA_LONGITUDE) / 1000.0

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
