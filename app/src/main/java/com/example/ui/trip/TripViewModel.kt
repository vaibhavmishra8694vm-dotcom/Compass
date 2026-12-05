package com.example.ui.trip

import androidx.lifecycle.ViewModel
import com.example.location.LocationStatus
import com.example.utils.TripFix
import com.example.utils.TripState
import com.example.utils.TripTracker
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * Pure in-memory Trip state holder (intentionally never persisted to disk).
 */
class TripStateHolder {

    private val _tripState = MutableStateFlow(TripState())
    val tripState: StateFlow<TripState> = _tripState.asStateFlow()

    fun startTrip(nowMs: Long = System.currentTimeMillis()) {
        _tripState.update { TripTracker.start(it, nowMs) }
    }

    fun pauseTrip(nowMs: Long = System.currentTimeMillis()) {
        _tripState.update { TripTracker.pause(it, nowMs) }
    }

    fun resetTrip() {
        _tripState.value = TripTracker.reset()
    }

    fun onTripTick(nowMs: Long = System.currentTimeMillis()) {
        if (_tripState.value.isRunning) {
            _tripState.update { TripTracker.onTick(it, nowMs) }
        }
    }

    fun onLocationUpdate(status: LocationStatus.Granted, maxAccuracyMeters: Float) {
        if (!_tripState.value.isRunning) return
        _tripState.update { current ->
            TripTracker.onLocationUpdate(
                state = current,
                fix = TripFix(
                    latitude = status.latitude,
                    longitude = status.longitude,
                    accuracyMeters = status.accuracyMeters,
                    speedMetersPerSecond = status.speedMetersPerSecond,
                    speedAccuracyMetersPerSecond = status.speedAccuracyMetersPerSecond,
                    timestampMillis = status.timestampMillis,
                ),
                maxAccuracyMeters = maxAccuracyMeters,
            )
        }
    }
}

/**
 * Dedicated feature ViewModel for in-memory Trip recording and distance/speed statistics.
 */
class TripViewModel(
    private val holder: TripStateHolder = TripStateHolder(),
) : ViewModel() {
    val tripState: StateFlow<TripState> = holder.tripState

    fun startTrip(nowMs: Long = System.currentTimeMillis()) = holder.startTrip(nowMs)
    fun pauseTrip(nowMs: Long = System.currentTimeMillis()) = holder.pauseTrip(nowMs)
    fun resetTrip() = holder.resetTrip()
    fun onTripTick(nowMs: Long = System.currentTimeMillis()) = holder.onTripTick(nowMs)
    fun onLocationUpdate(status: LocationStatus.Granted, maxAccuracyMeters: Float) =
        holder.onLocationUpdate(status, maxAccuracyMeters)
}
