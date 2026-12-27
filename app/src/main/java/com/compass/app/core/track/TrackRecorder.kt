package com.compass.app.core.track

import androidx.compose.runtime.Immutable
import com.compass.app.core.location.ActiveLocation
import com.compass.app.utils.BacktrackPoint
import com.compass.app.utils.BacktrackRecorder
import com.compass.app.utils.GeoUtils
import com.compass.app.utils.TripFix
import com.compass.app.utils.TripState
import com.compass.app.utils.TripTracker
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

@Immutable
data class TrackSnapshot(
    val isRecording: Boolean = false,
    val tripState: TripState = TripState(),
    val breadcrumbs: List<BacktrackPoint> = emptyList(),
    val latestAccuracyMeters: Float? = null,
    val hitMaxPointsLimit: Boolean = false,
    val elapsedMillis: Long = 0L,
) {
    val distanceMeters: Double get() = tripState.distanceMeters
    val distanceUncertaintyMeters: Double get() = tripState.distanceUncertaintyMeters
    val currentSpeedMps: Float get() = tripState.currentSpeedMps
    val maxSpeedMps: Float get() = tripState.maxSpeedMps
    val averageSpeedMps: Float
        get() = if (elapsedMillis > 0L) {
            (tripState.distanceMeters / (elapsedMillis / 1000.0)).toFloat()
        } else {
            0f
        }
}

/**
 * Single shared track recorder unifying Trip statistics (distance, speed, elapsed time,
 * GPS distance uncertainty) and Backtrack breadcrumb sampling from the exact same filtered
 * WGS-84 location stream so Trip and Backtrack always report matching numbers.
 *
 * Pure Kotlin (zero Android dependencies) and thread-safe.
 */
class TrackRecorder(
    spacingMeters: Float = BacktrackRecorder.DEFAULT_SPACING_METERS,
    maxAccuracyMeters: Float = TripTracker.DEFAULT_MAX_ACCURACY_METERS,
) {
    private val lock = Any()
    private val breadcrumbList = mutableListOf<BacktrackPoint>()

    private var spacingM: Float = sanitizeSpacing(spacingMeters)
    private var maxAccuracyM: Float = sanitizeMaxAccuracy(maxAccuracyMeters)
    private var lastFixTimestampMillis: Long? = null

    private fun sanitizeSpacing(value: Float): Float =
        if (value.isFinite()) {
            value.coerceIn(BacktrackRecorder.MIN_SPACING_METERS, BacktrackRecorder.MAX_SPACING_METERS)
        } else {
            BacktrackRecorder.DEFAULT_SPACING_METERS
        }

    private fun sanitizeMaxAccuracy(value: Float): Float =
        if (value.isFinite()) {
            value.coerceIn(TripTracker.MIN_CONFIGURABLE_ACCURACY_METERS, TripTracker.MAX_CONFIGURABLE_ACCURACY_METERS)
        } else {
            TripTracker.DEFAULT_MAX_ACCURACY_METERS
        }

    private val _snapshot = MutableStateFlow(TrackSnapshot())
    val snapshot: StateFlow<TrackSnapshot> = _snapshot.asStateFlow()

    val currentSnapshot: TrackSnapshot
        get() = _snapshot.value

    fun updateConfig(spacingMeters: Float, maxAccuracyMeters: Float) {
        synchronized(lock) {
            spacingM = sanitizeSpacing(spacingMeters)
            maxAccuracyM = sanitizeMaxAccuracy(maxAccuracyMeters)
        }
    }

    fun start(nowMs: Long = System.currentTimeMillis()): TrackSnapshot = synchronized(lock) {
        val current = _snapshot.value
        val nextTrip = TripTracker.start(current.tripState, nowMs)
        val updated = current.copy(
            isRecording = true,
            tripState = nextTrip,
            elapsedMillis = TripTracker.elapsedMillis(nextTrip, nowMs),
        )
        _snapshot.value = updated
        updated
    }

    fun pause(nowMs: Long = System.currentTimeMillis()): TrackSnapshot = synchronized(lock) {
        val current = _snapshot.value
        val nextTrip = TripTracker.pause(current.tripState, nowMs)
        lastFixTimestampMillis = null
        val updated = current.copy(
            isRecording = false,
            tripState = nextTrip,
            elapsedMillis = TripTracker.elapsedMillis(nextTrip, nowMs),
        )
        _snapshot.value = updated
        updated
    }

    fun reset(): TrackSnapshot = synchronized(lock) {
        breadcrumbList.clear()
        lastFixTimestampMillis = null
        val fresh = TrackSnapshot()
        _snapshot.value = fresh
        fresh
    }

    fun onTick(nowMs: Long = System.currentTimeMillis()): TrackSnapshot = synchronized(lock) {
        val current = _snapshot.value
        if (!current.tripState.isRunning) return current
        val nextTrip = TripTracker.onTick(current.tripState, nowMs)
        val updated = current.copy(
            tripState = nextTrip,
            elapsedMillis = TripTracker.elapsedMillis(nextTrip, nowMs),
        )
        _snapshot.value = updated
        updated
    }

    fun onActiveLocation(location: ActiveLocation): TrackSnapshot = onFix(
        TripFix(
            latitude = location.latitude,
            longitude = location.longitude,
            accuracyMeters = location.accuracyMeters,
            speedMetersPerSecond = location.speedMetersPerSecond,
            speedAccuracyMetersPerSecond = location.speedAccuracyMetersPerSecond,
            timestampMillis = location.timestampMillis,
        ),
    )

    fun onFix(fix: TripFix): TrackSnapshot = synchronized(lock) {
        val current = _snapshot.value
        if (!current.tripState.isRunning) return current

        val prevTrip = current.tripState
        val nextTrip = TripTracker.onLocationUpdate(
            state = prevTrip,
            fix = fix,
            maxAccuracyMeters = maxAccuracyM,
        )

        val validAcc = fix.accuracyMeters?.takeIf { it.isFinite() && it > 0f }
        val acceptedAccuracy = validAcc != null && validAcc <= maxAccuracyM
        val positiveTs = fix.timestampMillis > 0L
        val inOrder = lastFixTimestampMillis == null || fix.timestampMillis > (lastFixTimestampMillis ?: 0L)
        val validCoords = fix.latitude.isFinite() && fix.longitude.isFinite() &&
            fix.latitude in -90.0..90.0 && fix.longitude in -180.0..180.0

        var addedBreadcrumb = false
        if (validCoords && acceptedAccuracy && positiveTs && inOrder && validAcc != null) {
            val lastSaved = breadcrumbList.lastOrNull()
            if (lastSaved == null) {
                lastFixTimestampMillis = fix.timestampMillis
                breadcrumbList.add(
                    BacktrackPoint(
                        latitude = fix.latitude,
                        longitude = fix.longitude,
                        accuracyMeters = validAcc,
                        timestampMillis = fix.timestampMillis,
                    ),
                )
                addedBreadcrumb = true
            } else if (breadcrumbList.size < BacktrackRecorder.MAX_POINTS) {
                val distFromLast = GeoUtils.distanceMeters(
                    lastSaved.latitude,
                    lastSaved.longitude,
                    fix.latitude,
                    fix.longitude,
                )
                val dtSec = (fix.timestampMillis - lastSaved.timestampMillis) / 1000.0
                val impliedSpeed = if (dtSec > 0.0) distFromLast / dtSec else Double.POSITIVE_INFINITY
                val plausible = impliedSpeed < TripTracker.MAX_GAP_IMPLIED_SPEED_MPS
                if (plausible) {
                    lastFixTimestampMillis = fix.timestampMillis
                    if (distFromLast >= spacingM.toDouble()) {
                        breadcrumbList.add(
                            BacktrackPoint(
                                latitude = fix.latitude,
                                longitude = fix.longitude,
                                accuracyMeters = validAcc,
                                timestampMillis = fix.timestampMillis,
                            ),
                        )
                        addedBreadcrumb = true
                    }
                }
            }
        }

        val updated = current.copy(
            tripState = nextTrip,
            breadcrumbs = if (addedBreadcrumb) breadcrumbList.toList() else current.breadcrumbs,
            latestAccuracyMeters = validAcc ?: current.latestAccuracyMeters,
            hitMaxPointsLimit = breadcrumbList.size >= BacktrackRecorder.MAX_POINTS,
            elapsedMillis = maxOf(current.elapsedMillis, TripTracker.elapsedMillis(nextTrip, fix.timestampMillis)),
        )
        _snapshot.value = updated
        updated
    }
}
