package com.compass.app.core.online

import com.compass.app.data.OnlineLocationPrecision
import com.compass.app.utils.AsrJuristicSchool
import com.compass.app.utils.PrayerCalculationMethod
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone
import kotlin.math.round

/**
 * Single source of truth for every online endpoint, service identifier, coordinate rounding
 * rule, and query parameter mapping used by the optional "Verify data online" feature.
 *
 * All services listed here are free, keyless public HTTPS endpoints. No analytics,
 * cookies, device identifiers, or background calls are ever sent.
 */
object OnlineSources {

    enum class ServiceId(val displayName: String) {
        OPEN_METEO("Open-Meteo Elevation API"),
        SUNRISE_SUNSET("sunrise-sunset.org"),
        ALADHAN("Aladhan Prayer Times API"),
        JPL_HORIZONS("NASA JPL Horizons"),
    }

    // Open-Meteo Elevation API: returns terrain elevation in meters above sea level (MSL / Copernicus DEM)
    // Docs: https://open-meteo.com/en/docs/elevation-api
    const val OPEN_METEO_ELEVATION_BASE = "https://api.open-meteo.com/v1/elevation"

    // sunrise-sunset.org API: returns UTC ISO-8601 sunrise, sunset, solar noon, and twilight times
    // Docs: https://sunrise-sunset.org/api
    const val SUNRISE_SUNSET_BASE = "https://api.sunrise-sunset.org/json"

    // Aladhan Prayer Times API: returns prayer timings (HH:mm) and Hijri date for a date & calculation method
    // Docs: https://aladhan.com/prayer-times-api
    const val ALADHAN_TIMINGS_BASE = "https://api.aladhan.com/v1/timings"

    // NASA JPL Horizons API v1.2: observer ephemeris table returning refracted apparent azimuth & elevation
    // Docs: https://ssd-api.jpl.nasa.gov/doc/horizons.html
    const val JPL_HORIZONS_BASE = "https://ssd.jpl.nasa.gov/api/horizons.api"

    // Manual browser comparison URL for Panchang (no online API call is made)
    const val DRIK_PANCHANG_BROWSER_URL = "https://www.drikpanchang.com/"

    /**
     * Rounds coordinates before any online verification request according to the user's
     * chosen [OnlineLocationPrecision]:
     * - [OnlineLocationPrecision.APPROX_1KM]: 2 decimal places (~1.1 km at equator)
     * - [OnlineLocationPrecision.FINE_100M]: 3 decimal places (~110 m at equator)
     */
    fun roundCoordinates(
        latitude: Double,
        longitude: Double,
        precision: OnlineLocationPrecision,
    ): Pair<Double, Double> {
        val factor = when (precision) {
            OnlineLocationPrecision.APPROX_1KM -> 100.0
            OnlineLocationPrecision.FINE_100M -> 1_000.0
        }
        val safeLat = if (latitude.isFinite()) latitude.coerceIn(-90.0, 90.0) else 0.0
        val roundedLat = (round(safeLat * factor) / factor)
        val normalizedLon = normalizeLongitude(longitude)
        val roundedLon = (round(normalizedLon * factor) / factor)
        return roundedLat to roundedLon
    }

    fun formatCoordForPrecision(value: Double, precision: OnlineLocationPrecision): String =
        when (precision) {
            OnlineLocationPrecision.APPROX_1KM -> String.format(Locale.US, "%.2f", value)
            OnlineLocationPrecision.FINE_100M -> String.format(Locale.US, "%.3f", value)
        }

    fun normalizeLongitude(longitude: Double): Double {
        if (!longitude.isFinite()) return 0.0
        var lon = ((longitude + 180.0) % 360.0 + 360.0) % 360.0 - 180.0
        if (lon == -180.0 && longitude > 0.0) lon = 180.0
        return lon
    }

    /**
     * Maps our [PrayerCalculationMethod] to Aladhan's documented numeric `method` ID.
     * Only methods with verified Aladhan method IDs are mapped.
     */
    fun aladhanMethodId(method: PrayerCalculationMethod): Int = when (method) {
        PrayerCalculationMethod.JAFARI -> 0
        PrayerCalculationMethod.KARACHI -> 1
        PrayerCalculationMethod.ISNA -> 2
        PrayerCalculationMethod.MWL -> 3
        PrayerCalculationMethod.UMM_AL_QURA -> 4
        PrayerCalculationMethod.EGYPT -> 5
        PrayerCalculationMethod.KUWAIT -> 9
        PrayerCalculationMethod.QATAR -> 10
        PrayerCalculationMethod.SINGAPORE -> 11
        PrayerCalculationMethod.TURKEY -> 13
    }

    /**
     * Maps [AsrJuristicSchool] to Aladhan's `school` parameter: 0 = Shafi (Standard), 1 = Hanafi.
     */
    fun aladhanSchoolId(school: AsrJuristicSchool): Int = when (school) {
        AsrJuristicSchool.SHAFI -> 0
        AsrJuristicSchool.HANAFI -> 1
    }

    fun buildOpenMeteoElevationUrl(
        latitude: Double,
        longitude: Double,
        precision: OnlineLocationPrecision,
    ): String {
        val (lat, lon) = roundCoordinates(latitude, longitude, precision)
        val latStr = formatCoordForPrecision(lat, precision)
        val lonStr = formatCoordForPrecision(lon, precision)
        return "$OPEN_METEO_ELEVATION_BASE?latitude=$latStr&longitude=$lonStr"
    }

    fun buildSunriseSunsetUrl(
        latitude: Double,
        longitude: Double,
        year: Int,
        month1Based: Int,
        day: Int,
        precision: OnlineLocationPrecision,
    ): String {
        val (lat, lon) = roundCoordinates(latitude, longitude, precision)
        val latStr = formatCoordForPrecision(lat, precision)
        val lonStr = formatCoordForPrecision(lon, precision)
        val dateStr = String.format(Locale.US, "%04d-%02d-%02d", year, month1Based, day)
        return "$SUNRISE_SUNSET_BASE?lat=$latStr&lng=$lonStr&date=$dateStr&formatted=0"
    }

    fun buildAladhanTimingsUrl(
        latitude: Double,
        longitude: Double,
        year: Int,
        month1Based: Int,
        day: Int,
        method: PrayerCalculationMethod,
        school: AsrJuristicSchool,
        precision: OnlineLocationPrecision,
        timeZoneId: String? = null,
    ): String {
        val (lat, lon) = roundCoordinates(latitude, longitude, precision)
        val latStr = formatCoordForPrecision(lat, precision)
        val lonStr = formatCoordForPrecision(lon, precision)
        val datePath = String.format(Locale.US, "%02d-%02d-%04d", day, month1Based, year)
        val methodId = aladhanMethodId(method)
        val schoolId = aladhanSchoolId(school)
        val tzQuery = if (!timeZoneId.isNullOrBlank()) {
            "&timezonestring=${URLEncoder.encode(timeZoneId, "UTF-8")}"
        } else {
            ""
        }
        return "$ALADHAN_TIMINGS_BASE/$datePath?latitude=$latStr&longitude=$lonStr&method=$methodId&school=$schoolId$tzQuery"
    }

    /**
     * Builds a NASA JPL Horizons observer-table query for a single target body (`commandId`:
     * `"10"` Sun, `"301"` Moon, `"499"` Mars, `"599"` Jupiter, `"699"` Saturn) requesting
     * `QUANTITIES='4'` (Apparent Azimuth & Elevation with atmospheric refraction).
     */
    fun buildJplHorizonsUrl(
        commandId: String,
        latitude: Double,
        longitude: Double,
        elevationMeters: Double,
        utcTimeMillis: Long,
        precision: OnlineLocationPrecision,
    ): String {
        val (lat, lon) = roundCoordinates(latitude, longitude, precision)
        val latStr = formatCoordForPrecision(lat, precision)
        val lonStr = formatCoordForPrecision(lon, precision)
        val safeElev = if (elevationMeters.isFinite()) elevationMeters.coerceIn(-500.0, 9000.0) else 0.0
        val elevKm = String.format(Locale.US, "%.3f", safeElev / 1000.0)

        val calStart = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
            timeInMillis = utcTimeMillis
        }
        val calStop = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
            timeInMillis = utcTimeMillis + 60_000L
        }
        val startStr = String.format(
            Locale.US,
            "%04d-%02d-%02d %02d:%02d",
            calStart.get(Calendar.YEAR),
            calStart.get(Calendar.MONTH) + 1,
            calStart.get(Calendar.DAY_OF_MONTH),
            calStart.get(Calendar.HOUR_OF_DAY),
            calStart.get(Calendar.MINUTE),
        )
        val stopStr = String.format(
            Locale.US,
            "%04d-%02d-%02d %02d:%02d",
            calStop.get(Calendar.YEAR),
            calStop.get(Calendar.MONTH) + 1,
            calStop.get(Calendar.DAY_OF_MONTH),
            calStop.get(Calendar.HOUR_OF_DAY),
            calStop.get(Calendar.MINUTE),
        )

        fun enc(v: String): String = URLEncoder.encode(v, StandardCharsets.UTF_8.name())

        return buildString {
            append(JPL_HORIZONS_BASE)
            append("?format=json")
            append("&COMMAND=").append(enc("'$commandId'"))
            append("&OBJ_DATA='NO'")
            append("&MAKE_EPHEM='YES'")
            append("&EPHEM_TYPE='OBSERVER'")
            append("&CENTER=").append(enc("'coord@399'"))
            append("&COORD_TYPE='GEODETIC'")
            append("&SITE_COORD=").append(enc("'$lonStr,$latStr,$elevKm'"))
            append("&START_TIME=").append(enc("'$startStr'"))
            append("&STOP_TIME=").append(enc("'$stopStr'"))
            append("&STEP_SIZE='1d'")
            append("&QUANTITIES='4'")
            append("&APPARENT='REFRACTED'")
        }
    }

    /**
     * JPL Horizons body IDs for Sun, Moon, and bright planets checked against our Sky ephemeris.
     */
    data class HorizonsBodySpec(
        val id: String,
        val name: String,
        val commandId: String,
        val toleranceDeg: Double,
    )

    val HORIZONS_BODIES: List<HorizonsBodySpec> = listOf(
        HorizonsBodySpec(id = "sun", name = "Sun", commandId = "10", toleranceDeg = 0.1),
        HorizonsBodySpec(id = "moon", name = "Moon", commandId = "301", toleranceDeg = 0.5),
        HorizonsBodySpec(id = "jupiter", name = "Jupiter", commandId = "599", toleranceDeg = 1.0),
    )
}
