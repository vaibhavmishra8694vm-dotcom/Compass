package com.compass.app.core.location

import androidx.compose.runtime.Immutable
import com.compass.app.location.LocationStatus
import com.compass.app.utils.GeoUtils
import com.compass.app.utils.WorldCitiesCatalog
import com.compass.app.utils.WorldCity
import kotlin.math.abs

enum class LocationSource {
    LIVE_GPS,
    LAST_KNOWN,
    SAVED_PLACE,
    MANUAL,
    CITY_LIST,
}

enum class LocationQuality {
    GOOD,
    WEAK,
    NONE,
}

enum class LocationSourceMode {
    AUTOMATIC,
    GPS_ONLY,
}

@Immutable
data class ActiveLocation(
    val latitude: Double,
    val longitude: Double,
    val altitudeMeters: Double? = null,
    val mslAltitudeMeters: Double? = null,
    val accuracyMeters: Float? = null,
    val timestampMillis: Long,
    val source: LocationSource,
    val label: String? = null,
    val nearestCityLabel: String? = null,
    val nearestCityDistanceKm: Double? = null,
    val speedMetersPerSecond: Float? = null,
    val speedAccuracyMetersPerSecond: Float? = null,
    val quality: LocationQuality = LocationQuality.GOOD,
) {
    fun displayPlaceName(): String = when {
        !label.isNullOrBlank() -> label
        !nearestCityLabel.isNullOrBlank() -> nearestCityLabel
        else -> ""
    }

    fun toLocationStatusGranted(): LocationStatus.Granted = LocationStatus.Granted(
        latitude = latitude,
        longitude = longitude,
        altitudeMeters = mslAltitudeMeters ?: altitudeMeters,
        accuracyMeters = accuracyMeters,
        timestampMillis = timestampMillis,
        speedMetersPerSecond = speedMetersPerSecond,
        speedAccuracyMetersPerSecond = speedAccuracyMetersPerSecond,
        mslAltitudeMeters = mslAltitudeMeters,
    )
}

@Immutable
data class NearestCityMatch(
    val city: WorldCity,
    val distanceKm: Double,
    val displayLabel: String,
)

/**
 * Offline nearest-city resolver backed by the bundled [WorldCitiesCatalog] and WGS-84 distance.
 */
object NearestCityLocator {

    private const val IN_CITY_RADIUS_KM = 15.0
    private const val NEAR_CITY_MAX_RADIUS_KM = 250.0

    fun findNearest(latitude: Double, longitude: Double): NearestCityMatch? {
        if (!latitude.isFinite() || !longitude.isFinite()) return null
        if (abs(latitude) > 90.0 || abs(longitude) > 180.0) return null

        var bestCity: WorldCity? = null
        var bestDistKm = Double.POSITIVE_INFINITY
        for (city in WorldCitiesCatalog.cities) {
            val distKm = GeoUtils.fastHaversineMeters(
                latitude,
                longitude,
                city.latitude,
                city.longitude,
            ) / 1000.0
            if (distKm < bestDistKm) {
                bestDistKm = distKm
                bestCity = city
            }
        }
        val match = bestCity ?: return null
        val exactKm = GeoUtils.distanceMeters(latitude, longitude, match.latitude, match.longitude) / 1000.0
        val label = when {
            exactKm <= IN_CITY_RADIUS_KM -> "${match.name}, ${match.country}"
            exactKm <= NEAR_CITY_MAX_RADIUS_KM -> "Near ${match.name}, ${match.country}"
            else -> "Near ${match.name}, ${match.country}"
        }
        return NearestCityMatch(
            city = match,
            distanceKm = exactKm,
            displayLabel = label,
        )
    }
}

/**
 * Pure Kotlin single-source-of-truth validator for GPS/location fix quality, staleness,
 * out-of-order rejection, and accuracy threshold filtering.
 */
object LocationFixValidator {

    const val DEFAULT_MAX_ACCURACY_METERS: Float = 50f
    const val GOOD_ACCURACY_THRESHOLD_METERS: Float = 20f
    const val MAX_LIVE_FIX_AGE_MS: Long = 120_000L
    const val MAX_FUTURE_CLOCK_SKEW_MS: Long = 30_000L

    fun isCoordinateValid(latitude: Double, longitude: Double): Boolean =
        latitude.isFinite() &&
            longitude.isFinite() &&
            latitude in -90.0..90.0 &&
            longitude in -180.0..180.0

    /**
     * Returns true if a live incoming fix should be accepted given the configured
     * [maxAccuracyMeters], [nowMillis], and previous live fix timestamp [lastAcceptedTimestampMillis].
     */
    fun shouldAcceptLiveFix(
        latitude: Double,
        longitude: Double,
        accuracyMeters: Float?,
        timestampMillis: Long,
        nowMillis: Long,
        lastAcceptedTimestampMillis: Long?,
        maxAccuracyMeters: Float = DEFAULT_MAX_ACCURACY_METERS,
    ): Boolean {
        if (!isCoordinateValid(latitude, longitude)) return false
        if (timestampMillis <= 0L) return false
        if (lastAcceptedTimestampMillis != null && timestampMillis < lastAcceptedTimestampMillis) {
            return false
        }
        val ageMs = nowMillis - timestampMillis
        if (ageMs > MAX_LIVE_FIX_AGE_MS || ageMs < -MAX_FUTURE_CLOCK_SKEW_MS) {
            return false
        }
        val acc = accuracyMeters
        if (acc != null) {
            if (!acc.isFinite() || acc <= 0f) return false
            if (acc > maxAccuracyMeters.coerceAtLeast(5f)) return false
        }
        return true
    }

    fun evaluateQuality(
        source: LocationSource,
        accuracyMeters: Float?,
        timestampMillis: Long,
        nowMillis: Long,
    ): LocationQuality = when (source) {
        LocationSource.SAVED_PLACE,
        LocationSource.MANUAL,
        LocationSource.CITY_LIST -> LocationQuality.GOOD

        LocationSource.LAST_KNOWN -> LocationQuality.WEAK

        LocationSource.LIVE_GPS -> {
            val ageMs = (nowMillis - timestampMillis).coerceAtLeast(0L)
            val acc = accuracyMeters
            when {
                ageMs > MAX_LIVE_FIX_AGE_MS -> LocationQuality.WEAK
                acc == null || !acc.isFinite() -> LocationQuality.WEAK
                acc <= GOOD_ACCURACY_THRESHOLD_METERS -> LocationQuality.GOOD
                else -> LocationQuality.WEAK
            }
        }
    }

    fun formatRelativeAge(timestampMillis: Long, nowMillis: Long): String {
        val elapsedMs = (nowMillis - timestampMillis).coerceAtLeast(0L)
        return when {
            elapsedMs < 60_000L -> "just now"
            elapsedMs < 3_600_000L -> {
                val mins = (elapsedMs / 60_000L).toInt().coerceAtLeast(1)
                if (mins == 1) "1 min ago" else "$mins mins ago"
            }
            elapsedMs < 86_400_000L -> {
                val hours = (elapsedMs / 3_600_000L).toInt().coerceAtLeast(1)
                if (hours == 1) "1 hour ago" else "$hours hours ago"
            }
            else -> {
                val days = (elapsedMs / 86_400_000L).toInt().coerceAtLeast(1)
                if (days == 1) "1 day ago" else "$days days ago"
            }
        }
    }
}
