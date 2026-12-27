package com.compass.app.utils

import android.hardware.GeomagneticField
import java.util.Calendar
import java.util.Locale
import kotlin.math.abs

/**
 * Offline World Magnetic Model (WMM) declination utilities backed by Android's built-in
 * [GeomagneticField]. No network calls are ever made.
 */
object DeclinationUtils {

    /**
     * Full World Magnetic Model (WMM) geomagnetic field vector components at a location/time.
     * Field strengths are converted from nanoteslas (Android API) to microteslas (µT).
     */
    data class ExpectedGeomagneticField(
        val totalIntensityUt: Float,
        val horizontalStrengthUt: Float,
        val inclinationDipDeg: Float,
        val declinationDeg: Float,
    )

    /**
     * Computes expected Earth geomagnetic field components (total µT, horizontal µT, dip °,
     * and declination °) from Android's offline WMM [GeomagneticField].
     */
    fun getExpectedField(
        latitude: Double,
        longitude: Double,
        altitudeMeters: Double = 0.0,
        timeMillis: Long = System.currentTimeMillis(),
    ): ExpectedGeomagneticField {
        val field = GeomagneticField(
            latitude.toFloat(),
            longitude.toFloat(),
            altitudeMeters.toFloat(),
            timeMillis,
        )
        return ExpectedGeomagneticField(
            totalIntensityUt = field.fieldStrength / 1000f,
            horizontalStrengthUt = field.horizontalStrength / 1000f,
            inclinationDipDeg = field.inclination,
            declinationDeg = field.declination,
        )
    }

    /**
     * Computes magnetic declination in degrees (East positive, West negative) for the given
     * WGS84 coordinates, altitude in meters, and epoch timestamp.
     */
    fun getDeclination(
        latitude: Double,
        longitude: Double,
        altitudeMeters: Double = 0.0,
        timeMillis: Long = System.currentTimeMillis(),
    ): Float = getExpectedField(
        latitude = latitude,
        longitude = longitude,
        altitudeMeters = altitudeMeters,
        timeMillis = timeMillis,
    ).declinationDeg

    /**
     * Formats declination degrees concisely, e.g. "+3.2° E" or "-11.4° W".
     */
    fun formatDeclination(declinationDegrees: Float): String {
        if (!declinationDegrees.isFinite()) return "0.0°"
        val roundedTenths = kotlin.math.round(declinationDegrees * 10f) / 10f
        val hemisphere = when {
            roundedTenths > 0f -> " E"
            roundedTenths < 0f -> " W"
            else -> ""
        }
        val sign = if (roundedTenths >= 0f) "+" else "-"
        return String.format(Locale.US, "%s%.1f°%s", sign, abs(roundedTenths), hemisphere)
    }
}

/**
 * Caches magnetic declination and recomputes whenever the location moves by more than ~0.1°,
 * altitude changes by more than 500 m, the local calendar date changes, or at least one hour
 * has elapsed, avoiding unnecessary recalculation on sensor updates.
 */
class DeclinationTracker(
    private val calculator: (lat: Double, lon: Double, altMeters: Double, timeMillis: Long) -> Float =
        DeclinationUtils::getDeclination,
) {
    private val lock = Any()
    private var lastLat: Double? = null
    private var lastLon: Double? = null
    private var lastAltMeters: Double? = null
    private var lastCalendarDayKey: Int? = null
    private var lastComputedMillis: Long = 0L
    private var cachedDeclination: Float? = null

    fun getOrUpdate(
        latitude: Double,
        longitude: Double,
        altitudeMeters: Double,
        nowMillis: Long = System.currentTimeMillis(),
    ): Float = synchronized(lock) {
        val safeLat = if (latitude.isFinite()) latitude.coerceIn(-90.0, 90.0) else 0.0
        val safeLon = if (longitude.isFinite()) longitude.coerceIn(-180.0, 180.0) else 0.0
        val safeAlt = if (altitudeMeters.isFinite()) altitudeMeters else 0.0

        val prevLat = lastLat
        val prevLon = lastLon
        val prevAlt = lastAltMeters
        val prevDayKey = lastCalendarDayKey
        val prevValue = cachedDeclination
        val currentDayKey = calendarDayKey(nowMillis)

        val movedSignificantly = prevLat == null ||
            prevLon == null ||
            abs(safeLat - prevLat) > LOCATION_DELTA_THRESHOLD_DEG ||
            abs(safeLon - prevLon) > LOCATION_DELTA_THRESHOLD_DEG

        val altitudeChanged = prevAlt == null ||
            abs(safeAlt - prevAlt) > ALTITUDE_DELTA_THRESHOLD_METERS

        val dateChanged = prevDayKey == null || currentDayKey != prevDayKey
        val elapsedMs = nowMillis - lastComputedMillis
        val expired = elapsedMs >= RECOMPUTE_INTERVAL_MS || elapsedMs < 0L

        if (prevValue != null && !movedSignificantly && !altitudeChanged && !dateChanged && !expired) {
            return@synchronized prevValue
        }

        val freshDeclination = calculator(safeLat, safeLon, safeAlt, nowMillis)
        lastLat = safeLat
        lastLon = safeLon
        lastAltMeters = safeAlt
        lastCalendarDayKey = currentDayKey
        lastComputedMillis = nowMillis
        cachedDeclination = freshDeclination
        freshDeclination
    }

    private fun calendarDayKey(timeMillis: Long): Int {
        val cal = Calendar.getInstance()
        cal.timeInMillis = timeMillis
        return cal.get(Calendar.YEAR) * 1_000 + cal.get(Calendar.DAY_OF_YEAR)
    }

    companion object {
        const val LOCATION_DELTA_THRESHOLD_DEG = 0.1
        const val ALTITUDE_DELTA_THRESHOLD_METERS = 500.0
        const val RECOMPUTE_INTERVAL_MS = 3_600_000L // 1 hour
    }
}
