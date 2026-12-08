package com.compass.app.ui.places

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.compass.app.data.Waypoint
import com.compass.app.data.WaypointRepository
import com.compass.app.data.WaypointValidator
import com.compass.app.data.WaypointsLoadState
import com.compass.app.utils.AppErrorReporter
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * Feature state holder for encrypted offline Places (waypoints) and the active target waypoint.
 */
class PlacesStateHolder(
    private val waypointRepository: WaypointRepository,
    private val scope: CoroutineScope,
) {
    val waypointsState: StateFlow<WaypointsLoadState> = waypointRepository.waypointsState

    private val _selectedTargetId = MutableStateFlow<String?>(null)
    val selectedTargetId: StateFlow<String?> = _selectedTargetId.asStateFlow()

    val targetWaypoint: StateFlow<Waypoint?> = combine(
        waypointsState,
        _selectedTargetId,
    ) { state, targetId ->
        if (targetId == null || state !is WaypointsLoadState.Ready) {
            null
        } else {
            state.waypoints.firstOrNull { it.id == targetId }
        }
    }.stateIn(
        scope = scope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = null,
    )

    fun selectTargetWaypoint(id: String?) {
        _selectedTargetId.value = id
    }

    fun addWaypoint(
        name: String,
        latitude: Double,
        longitude: Double,
        altitude: Double?,
        note: String,
    ) {
        val sanitizedName = WaypointValidator.sanitizeName(name)
        if (sanitizedName.isEmpty() || !WaypointValidator.isValidCoordinates(latitude, longitude, altitude)) {
            return
        }
        val sanitizedNote = WaypointValidator.sanitizeNote(note)
        scope.launch {
            runCatching {
                waypointRepository.addWaypoint(
                    name = sanitizedName,
                    latitude = latitude,
                    longitude = longitude,
                    altitude = altitude,
                    note = sanitizedNote,
                )
            }.onFailure { err ->
                AppErrorReporter.recordError("PlacesAdd", err)
            }
        }
    }

    fun addAndSelectWaypoint(
        name: String,
        latitude: Double,
        longitude: Double,
        altitude: Double? = null,
        note: String = "",
    ) {
        val sanitizedName = WaypointValidator.sanitizeName(name)
        if (sanitizedName.isEmpty() || !WaypointValidator.isValidCoordinates(latitude, longitude, altitude)) {
            return
        }
        val sanitizedNote = WaypointValidator.sanitizeNote(note)
        scope.launch {
            runCatching {
                val created = waypointRepository.addWaypoint(
                    name = sanitizedName,
                    latitude = latitude,
                    longitude = longitude,
                    altitude = altitude,
                    note = sanitizedNote,
                )
                _selectedTargetId.value = created.id
            }.onFailure { err ->
                AppErrorReporter.recordError("PlacesAddSelect", err)
            }
        }
    }

    fun renameWaypoint(id: String, newName: String) {
        val sanitizedName = WaypointValidator.sanitizeName(newName)
        if (sanitizedName.isEmpty()) return
        scope.launch {
            runCatching { waypointRepository.renameWaypoint(id, sanitizedName) }
                .onFailure { err -> AppErrorReporter.recordError("PlacesRename", err) }
        }
    }

    fun deleteWaypoint(id: String) {
        if (_selectedTargetId.value == id) {
            _selectedTargetId.value = null
        }
        scope.launch {
            runCatching { waypointRepository.deleteWaypoint(id) }
                .onFailure { err -> AppErrorReporter.recordError("PlacesDelete", err) }
        }
    }

    fun resetSavedPlaces() {
        _selectedTargetId.value = null
        scope.launch {
            runCatching { waypointRepository.resetSavedPlaces() }
                .onFailure { err -> AppErrorReporter.recordError("PlacesReset", err) }
        }
    }

    fun clearSelection() {
        _selectedTargetId.value = null
    }
}

/**
 * Dedicated feature ViewModel for saved Places and waypoint targeting.
 */
class PlacesViewModel(
    waypointRepository: WaypointRepository,
) : ViewModel() {
    private val holder = PlacesStateHolder(waypointRepository, viewModelScope)

    val waypointsState: StateFlow<WaypointsLoadState> = holder.waypointsState
    val selectedTargetId: StateFlow<String?> = holder.selectedTargetId
    val targetWaypoint: StateFlow<Waypoint?> = holder.targetWaypoint

    fun selectTargetWaypoint(id: String?) = holder.selectTargetWaypoint(id)
    fun addWaypoint(name: String, latitude: Double, longitude: Double, altitude: Double?, note: String) =
        holder.addWaypoint(name, latitude, longitude, altitude, note)
    fun renameWaypoint(id: String, newName: String) = holder.renameWaypoint(id, newName)
    fun deleteWaypoint(id: String) = holder.deleteWaypoint(id)
    fun resetSavedPlaces() = holder.resetSavedPlaces()
}
