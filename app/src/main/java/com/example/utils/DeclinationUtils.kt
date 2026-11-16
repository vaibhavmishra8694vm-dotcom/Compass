package com.example.utils

import android.hardware.GeomagneticField
import java.util.Locale
import kotlin.math.abs

/**
 * Offline World Magnetic Model (WMM) declination utilities backed by Android's built-in
 * [GeomagneticField]. No network calls are ever made.
 */
object DeclinationUtils {

    /**
     * Computes magnetic declination in degrees (East positive, West negative) for the given
     * WGS84 coordinates, altitude in meters, and epoch timestamp.
     */
    fun getDeclination(
        latitude: Double,
        longitude: Double,
        altitudeMeters: Double = 0.0,
        timeMillis: Long = System.currentTimeMillis(),
    ): Float {
        val field = GeomagneticField(
            latitude.toFloat(),
            longitude.toFloat(),
            altitudeMeters.toFloat(),
            timeMillis,
        )
        return field.declination
    }

    /**
     * Formats declination degrees concisely, e.g. "+3.2° E" or "-11.4° W".
     */
    fun formatDeclination(declinationDegrees: Float): String {
        val hemisphere = when {
            declinationDegrees > 0.05f -> " E"
            declinationDegrees < -0.05f -> " W"
            else -> ""
        }
        val sign = if (declinationDegrees >= 0f) "+" else "-"
        return String.format(Locale.US, "%s%.1f°%s", sign, abs(declinationDegrees), hemisphere)
    }
}

/**
 * Caches magnetic declination and only recomputes when the location moves by more than ~0.1°
 * or at least one hour has elapsed, avoiding unnecessary recalculation on sensor updates.
 */
class DeclinationTracker(
    private val calculator: (lat: Double, lon: Double, altMeters: Double, timeMillis: Long) -> Float =
        DeclinationUtils::getDeclination,
) {
    private var lastLat: Double? = null
    private var lastLon: Double? = null
    private var lastComputedMillis: Long = 0L
    private var cachedDeclination: Float? = null

    fun getOrUpdate(
        latitude: Double,
        longitude: Double,
        altitudeMeters: Double,
        nowMillis: Long = System.currentTimeMillis(),
    ): Float {
        val prevLat = lastLat
        val prevLon = lastLon
        val prevValue = cachedDeclination

        val movedSignificantly = prevLat == null ||
            prevLon == null ||
            abs(latitude - prevLat) > LOCATION_DELTA_THRESHOLD_DEG ||
            abs(longitude - prevLon) > LOCATION_DELTA_THRESHOLD_DEG

        val expired = (nowMillis - lastComputedMillis) >= RECOMPUTE_INTERVAL_MS

        if (prevValue != null && !movedSignificantly && !expired) {
            return prevValue
        }

        val freshDeclination = calculator(latitude, longitude, altitudeMeters, nowMillis)
        lastLat = latitude
        lastLon = longitude
        lastComputedMillis = nowMillis
        cachedDeclination = freshDeclination
        return freshDeclination
    }

    companion object {
        const val LOCATION_DELTA_THRESHOLD_DEG = 0.1
        const val RECOMPUTE_INTERVAL_MS = 3_600_000L // 1 hour
    }
}
