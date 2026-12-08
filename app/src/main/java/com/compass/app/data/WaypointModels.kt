package com.compass.app.data

import androidx.compose.runtime.Immutable
import kotlinx.coroutines.flow.StateFlow

/**
 * Offline saved location (waypoint). Never logged to avoid leaking user coordinates or labels.
 */
@Immutable
data class Waypoint(
    val id: String,
    val name: String,
    val latitude: Double,
    val longitude: Double,
    val altitude: Double?,
    val note: String,
    val createdAt: Long,
)

sealed interface WaypointsLoadState {
    data object Loading : WaypointsLoadState
    @Immutable
    data class Ready(val waypoints: List<Waypoint>) : WaypointsLoadState
    data object DecryptionFailed : WaypointsLoadState
}

/**
 * Pure network-free validation & sanitization for waypoint inputs and persisted entries.
 * Ensures names <= 40 chars, notes <= 200 chars, and coordinates are finite & within valid bounds.
 */
object WaypointValidator {
    const val MAX_NAME_LENGTH = 40
    const val MAX_NOTE_LENGTH = 200
    const val MIN_LATITUDE = -90.0
    const val MAX_LATITUDE = 90.0
    const val MIN_LONGITUDE = -180.0
    const val MAX_LONGITUDE = 180.0

    fun isValidLatitude(latitude: Double): Boolean =
        latitude.isFinite() && latitude in MIN_LATITUDE..MAX_LATITUDE

    fun isValidLongitude(longitude: Double): Boolean =
        longitude.isFinite() && longitude in MIN_LONGITUDE..MAX_LONGITUDE

    fun isValidAltitude(altitude: Double?): Boolean =
        altitude == null || altitude.isFinite()

    fun isValidCoordinates(latitude: Double, longitude: Double, altitude: Double?): Boolean =
        isValidLatitude(latitude) && isValidLongitude(longitude) && isValidAltitude(altitude)

    fun validateCoordinates(latitude: Double, longitude: Double, altitude: Double?) {
        require(isValidLatitude(latitude)) { "Latitude out of bounds" }
        require(isValidLongitude(longitude)) { "Longitude out of bounds" }
        require(isValidAltitude(altitude)) { "Altitude must be finite" }
    }

    fun sanitizeName(raw: String): String =
        raw.trim().take(MAX_NAME_LENGTH)

    fun sanitizeNote(raw: String): String =
        raw.trim().take(MAX_NOTE_LENGTH)
}

class WaypointDecryptionException(
    message: String,
    cause: Throwable? = null,
) : Exception(message, cause)

interface WaypointRepository {
    val waypointsState: StateFlow<WaypointsLoadState>
    suspend fun addWaypoint(
        name: String,
        latitude: Double,
        longitude: Double,
        altitude: Double?,
        note: String,
    ): Waypoint

    suspend fun renameWaypoint(id: String, newName: String)
    suspend fun deleteWaypoint(id: String)
    suspend fun resetSavedPlaces()
}
