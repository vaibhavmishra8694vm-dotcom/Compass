package com.compass.app.ui.trip

import androidx.lifecycle.ViewModel
import com.compass.app.core.track.TrackRecorder
import com.compass.app.location.LocationStatus
import com.compass.app.utils.BacktrackRecorder
import com.compass.app.utils.TripFix
import com.compass.app.utils.TripState
import com.compass.app.utils.TripTracker
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Pure in-memory Trip state holder backed by the shared [TrackRecorder] so Trip statistics
 * and Backtrack breadcrumbs always derive from the exact same filtered WGS-84 fixes.
 */
class TripStateHolder(
    private val trackRecorder: TrackRecorder = TrackRecorder(),
) {
    private val _tripState = MutableStateFlow(trackRecorder.currentSnapshot.tripState)
    val tripState: StateFlow<TripState> = _tripState.asStateFlow()

    fun syncFromSharedRecorder() {
        _tripState.value = trackRecorder.currentSnapshot.tripState
    }

    fun startTrip(nowMs: Long = System.currentTimeMillis()) {
        _tripState.value = trackRecorder.start(nowMs).tripState
    }

    fun pauseTrip(nowMs: Long = System.currentTimeMillis()) {
        _tripState.value = trackRecorder.pause(nowMs).tripState
    }

    fun resetTrip() {
        _tripState.value = trackRecorder.reset().tripState
    }

    fun onTripTick(nowMs: Long = System.currentTimeMillis()) {
        val current = trackRecorder.currentSnapshot.tripState
        if (current.isRunning) {
            _tripState.value = trackRecorder.onTick(nowMs).tripState
        } else if (_tripState.value != current) {
            _tripState.value = current
        }
    }

    fun onLocationUpdate(status: LocationStatus.Granted, maxAccuracyMeters: Float) {
        val current = trackRecorder.currentSnapshot.tripState
        if (!current.isRunning) return
        trackRecorder.updateConfig(
            spacingMeters = BacktrackRecorder.DEFAULT_SPACING_METERS,
            maxAccuracyMeters = maxAccuracyMeters.coerceIn(
                TripTracker.MIN_CONFIGURABLE_ACCURACY_METERS,
                TripTracker.MAX_CONFIGURABLE_ACCURACY_METERS,
            ),
        )
        _tripState.value = trackRecorder.onFix(
            TripFix(
                latitude = status.latitude,
                longitude = status.longitude,
                accuracyMeters = status.accuracyMeters,
                speedMetersPerSecond = status.speedMetersPerSecond,
                speedAccuracyMetersPerSecond = status.speedAccuracyMetersPerSecond,
                timestampMillis = status.timestampMillis,
            ),
        ).tripState
    }
}

/**
 * Dedicated feature ViewModel for in-memory Trip recording and distance/speed statistics.
 */
class TripViewModel(
    private val holder: TripStateHolder = TripStateHolder(),
) : ViewModel() {
    val tripState: StateFlow<TripState> = holder.tripState

    fun syncFromSharedRecorder() = holder.syncFromSharedRecorder()
    fun startTrip(nowMs: Long = System.currentTimeMillis()) = holder.startTrip(nowMs)
    fun pauseTrip(nowMs: Long = System.currentTimeMillis()) = holder.pauseTrip(nowMs)
    fun resetTrip() = holder.resetTrip()
    fun onTripTick(nowMs: Long = System.currentTimeMillis()) = holder.onTripTick(nowMs)
    fun onLocationUpdate(status: LocationStatus.Granted, maxAccuracyMeters: Float) =
        holder.onLocationUpdate(status, maxAccuracyMeters)
}
