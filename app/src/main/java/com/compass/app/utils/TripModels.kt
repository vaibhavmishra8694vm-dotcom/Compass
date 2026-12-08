package com.compass.app.utils

import androidx.compose.runtime.Immutable
import kotlin.math.pow

/**
 * Pure location sample consumed by [TripTracker] (zero Android dependencies).
 */
@Immutable
data class TripFix(
    val latitude: Double,
    val longitude: Double,
    val accuracyMeters: Float?,
    val speedMetersPerSecond: Float? = null,
    val speedAccuracyMetersPerSecond: Float? = null,
    val timestampMillis: Long,
) {
    val lat: Double get() = latitude
    val lon: Double get() = longitude
    val speedMps: Float? get() = speedMetersPerSecond
    val speedAccuracyMps: Float? get() = speedAccuracyMetersPerSecond
    val timeMillis: Long get() = timestampMillis

    companion object {
        operator fun invoke(
            lat: Double,
            lon: Double,
            accuracyMeters: Float?,
            speedMps: Float? = null,
            speedAccuracyMps: Float? = null,
            timeMillis: Long,
        ): TripFix = TripFix(
            latitude = lat,
            longitude = lon,
            accuracyMeters = accuracyMeters,
            speedMetersPerSecond = speedMps,
            speedAccuracyMetersPerSecond = speedAccuracyMps,
            timestampMillis = timeMillis,
        )
    }
}

/**
 * In-memory snapshot of an active, paused, or reset trip session (never persisted to disk).
 */
@Immutable
data class TripState(
    val isRunning: Boolean = false,
    val isPaused: Boolean = false,
    val hasStarted: Boolean = false,
    val currentSpeedMps: Float = 0f,
    val smoothedSpeedMps: Float = 0f,
    val maxSpeedMps: Float = 0f,
    val distanceMeters: Double = 0.0,
    val distanceUncertaintyMeters: Double = 0.0,
    val distanceVarianceSumSq: Double = 0.0,
    val accumulatedElapsedMs: Long = 0L,
    val activeSegmentStartMs: Long? = null,
    val lastAcceptedFix: TripFix? = null,
    val previousAcceptedFix: TripFix? = null,
    val lastValidFixTimestampMs: Long? = null,
    val firstAcceptedFixTimestampMs: Long? = null,
    val lastValidSpeedMps: Float = 0f,
    val lastValidSpeedTimestampMs: Long? = null,
    val latestAccuracyMeters: Float? = null,
    val lastRejectedAccuracyMeters: Float? = null,
    val smoothedLatitude: Double? = null,
    val smoothedLongitude: Double? = null,
    val velocityLatDegPerSec: Double = 0.0,
    val velocityLonDegPerSec: Double = 0.0,
    val acceptedFixCount: Int = 0,
    val isAccelerometerStationary: Boolean = false,
) {
    /**
     * True once at least one fix meeting the Trip accuracy threshold has been accepted.
     */
    val hasReceivedGoodFix: Boolean
        get() = firstAcceptedFixTimestampMs != null || lastAcceptedFix != null

    val hasValidFix: Boolean
        get() = hasReceivedGoodFix

    val currentAccuracyMeters: Float?
        get() = latestAccuracyMeters
}

/**
 * Internal speed resolution helpers (Doppler preference, exponential smoothing, hold & decay)
 * used by [TripTracker].
 */
internal object TripSpeedResolver {

    data class SpeedResolution(
        val displaySpeedMps: Float,
        val smoothedSpeedMps: Float,
        val lastValidSpeedMps: Float,
        val lastValidSpeedTimestampMs: Long?,
    )

    fun resolveInitialSpeed(
        fix: TripFix,
        isAccelerometerStationary: Boolean,
    ): Float {
        if (isAccelerometerStationary) return 0f
        val doppler = extractValidDopplerSpeed(fix) ?: return 0f
        return if (doppler < TripTracker.STATIONARY_SPEED_THRESHOLD_MPS) 0f else doppler
    }

    fun extractValidDopplerSpeed(fix: TripFix): Float? {
        val raw = fix.speedMetersPerSecond ?: return null
        if (!raw.isFinite() || raw < 0f || raw >= TripTracker.MAX_GAP_IMPLIED_SPEED_MPS.toFloat()) {
            return null
        }
        val speedAcc = fix.speedAccuracyMetersPerSecond
        if (speedAcc != null && (!speedAcc.isFinite() || speedAcc < 0f || speedAcc > MAX_SPEED_ACCURACY_MPS)) {
            return null
        }
        return raw
    }

    fun resolveUpdatedSpeed(
        state: TripState,
        fixTimestampMs: Long,
        dopplerSpeedMps: Float?,
        derivedSpeedMps: Float?,
        segmentAccepted: Boolean,
    ): SpeedResolution {
        val stationaryThreshold = TripTracker.STATIONARY_SPEED_THRESHOLD_MPS
        val alpha = TripTracker.SPEED_SMOOTHING_ALPHA

        // 1. Prefer GPS Doppler speed when hasSpeed() is true
        if (dopplerSpeedMps != null) {
            if (state.isAccelerometerStationary && dopplerSpeedMps < ACCEL_STATIONARY_SPEED_CAP_MPS) {
                return SpeedResolution(0f, 0f, 0f, fixTimestampMs)
            }

            if (dopplerSpeedMps >= stationaryThreshold) {
                val newSmoothed = if (state.smoothedSpeedMps < stationaryThreshold) {
                    dopplerSpeedMps
                } else {
                    state.smoothedSpeedMps + alpha * (dopplerSpeedMps - state.smoothedSpeedMps)
                }
                val display = if (newSmoothed < stationaryThreshold) 0f else newSmoothed
                return SpeedResolution(display, newSmoothed, display, fixTimestampMs)
            }

            if (segmentAccepted && derivedSpeedMps != null && derivedSpeedMps >= ACCEL_STATIONARY_SPEED_CAP_MPS) {
                val newSmoothed = if (state.smoothedSpeedMps < stationaryThreshold) {
                    derivedSpeedMps
                } else {
                    state.smoothedSpeedMps + alpha * (derivedSpeedMps - state.smoothedSpeedMps)
                }
                val display = if (newSmoothed < stationaryThreshold) 0f else newSmoothed
                return SpeedResolution(display, newSmoothed, display, fixTimestampMs)
            }

            val newSmoothed = if (state.smoothedSpeedMps < stationaryThreshold) {
                0f
            } else {
                state.smoothedSpeedMps + alpha * (dopplerSpeedMps - state.smoothedSpeedMps)
            }
            val display = if (newSmoothed < stationaryThreshold) 0f else newSmoothed
            return SpeedResolution(
                displaySpeedMps = display,
                smoothedSpeedMps = display,
                lastValidSpeedMps = display,
                lastValidSpeedTimestampMs = if (display > 0f) state.lastValidSpeedTimestampMs else null,
            )
        }

        // 2. Fall back to speed derived from last two accepted fixes when a segment was accepted
        if (segmentAccepted && derivedSpeedMps != null) {
            if (derivedSpeedMps >= stationaryThreshold && !state.isAccelerometerStationary) {
                val newSmoothed = if (state.smoothedSpeedMps < stationaryThreshold) {
                    derivedSpeedMps
                } else {
                    state.smoothedSpeedMps + alpha * (derivedSpeedMps - state.smoothedSpeedMps)
                }
                val display = if (newSmoothed < stationaryThreshold) 0f else newSmoothed
                return SpeedResolution(display, newSmoothed, display, fixTimestampMs)
            }
        }

        // 3. No speed on this update: hold last valid speed for up to 4 s, then decay
        val heldOrDecayed = computeHeldOrDecayedSpeed(
            lastValidSpeedMps = state.lastValidSpeedMps,
            lastValidSpeedTimestampMs = state.lastValidSpeedTimestampMs,
            nowMs = fixTimestampMs,
            isAccelerometerStationary = state.isAccelerometerStationary,
        )
        return SpeedResolution(
            displaySpeedMps = heldOrDecayed,
            smoothedSpeedMps = heldOrDecayed,
            lastValidSpeedMps = state.lastValidSpeedMps,
            lastValidSpeedTimestampMs = if (heldOrDecayed > 0f) state.lastValidSpeedTimestampMs else null,
        )
    }

    fun computeHeldOrDecayedSpeed(
        lastValidSpeedMps: Float,
        lastValidSpeedTimestampMs: Long?,
        nowMs: Long,
        isAccelerometerStationary: Boolean = false,
    ): Float {
        if (isAccelerometerStationary) return 0f
        if (lastValidSpeedTimestampMs == null || lastValidSpeedMps < TripTracker.STATIONARY_SPEED_THRESHOLD_MPS) {
            return 0f
        }
        val ageMs = (nowMs - lastValidSpeedTimestampMs).coerceAtLeast(0L)
        if (ageMs <= TripTracker.SPEED_HOLD_DURATION_MS) {
            return lastValidSpeedMps
        }
        val decaySeconds = (ageMs - TripTracker.SPEED_HOLD_DURATION_MS) / 1000.0
        val decayed = (lastValidSpeedMps * TripTracker.SPEED_DECAY_PER_SECOND.pow(decaySeconds)).toFloat()
        return if (decayed < TripTracker.STATIONARY_SPEED_THRESHOLD_MPS) 0f else decayed
    }

    private const val MAX_SPEED_ACCURACY_MPS = 25f
    private const val ACCEL_STATIONARY_SPEED_CAP_MPS = 1.0f
}
