package com.compass.app.core.location

import androidx.compose.runtime.Immutable
import com.compass.app.data.MapProviderPreference

/**
 * Location returned by the reusable "Choose on map" picker.
 */
@Immutable
data class PickedLocation(
    val latitude: Double,
    val longitude: Double,
    val name: String? = null,
    val altitudeMeters: Double? = null,
)

enum class ResolvedMapProvider {
    GOOGLE,
    OPENSTREETMAP,
}

/**
 * Pure-Kotlin validation and longitude normalization for coordinates chosen on the map.
 */
object PickedLocationValidator {

    /**
     * Normalizes any finite longitude into the canonical [-180.0, 180.0] interval.
     */
    fun normalizeLongitude(longitude: Double): Double {
        if (!longitude.isFinite()) return 0.0
        var lon = ((longitude + 180.0) % 360.0 + 360.0) % 360.0 - 180.0
        // Preserve +180.0 when the caller explicitly passed +180.0 (or +540.0, etc.)
        if (lon == -180.0 && longitude > 0.0) {
            lon = 180.0
        }
        return lon
    }

    /**
     * Validates latitude/longitude (rejecting NaN, Infinite, or out-of-range latitude) and
     * normalizes longitude into [-180.0, 180.0].
     */
    fun validateAndBuild(
        latitude: Double,
        longitude: Double,
        name: String? = null,
        altitudeMeters: Double? = null,
    ): PickedLocation? {
        if (!latitude.isFinite() || !longitude.isFinite()) return null
        if (latitude !in -90.0..90.0) return null
        val normalizedLon = normalizeLongitude(longitude)
        val cleanName = name?.trim()?.take(80)?.ifBlank { null }
        val cleanAlt = altitudeMeters?.takeIf { it.isFinite() && it in -500.0..15_000.0 }
        return PickedLocation(
            latitude = latitude,
            longitude = normalizedLon,
            name = cleanName,
            altitudeMeters = cleanAlt,
        )
    }
}

/**
 * Resolves whether the map picker uses Google Maps or OpenStreetMap based on the user's
 * preference and whether a Google Maps API key is present at build time.
 */
object MapProviderResolver {

    fun resolve(
        preference: MapProviderPreference,
        hasGoogleMapsKey: Boolean,
    ): ResolvedMapProvider {
        return when (preference) {
            MapProviderPreference.OPENSTREETMAP -> ResolvedMapProvider.OPENSTREETMAP
            MapProviderPreference.GOOGLE -> if (hasGoogleMapsKey) {
                ResolvedMapProvider.GOOGLE
            } else {
                ResolvedMapProvider.OPENSTREETMAP
            }
            MapProviderPreference.AUTO -> if (hasGoogleMapsKey) {
                ResolvedMapProvider.GOOGLE
            } else {
                ResolvedMapProvider.OPENSTREETMAP
            }
        }
    }
}
