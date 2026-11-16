package com.example.utils

/**
 * Pure location sample consumed by [TripTracker].
 */
data class TripFix(
    val latitude: Double,
    val longitude: Double,
    val accuracyMeters: Float?,
    val speedMetersPerSecond: Float? = null,
    val timestampMillis: Long,
)

/**
 * In-memory snapshot of an active, paused, or reset trip session (never persisted to disk).
 */
data class TripState(
    val isRunning: Boolean = false,
    val isPaused: Boolean = false,
    val hasStarted: Boolean = false,
    val currentSpeedMps: Float = 0f,
    val maxSpeedMps: Float = 0f,
    val distanceMeters: Double = 0.0,
    val accumulatedElapsedMs: Long = 0L,
    val activeSegmentStartMs: Long? = null,
    val lastAcceptedFix: TripFix? = null,
    val lastRejectedAccuracyMeters: Float? = null,
)

/**
 * Pure, deterministic trip speed & distance tracker with GPS accuracy filtering (> 30 m ignored)
 * and stationary jitter suppression.
 */
object TripTracker {

    const val MAX_ACCEPTED_ACCURACY_METERS = 30f
    const val MIN_DISTANCE_STEP_METERS = 3.0
    const val STATIONARY_SPEED_THRESHOLD_MPS = 0.35f
    const val MAX_PLAUSIBLE_SPEED_MPS = 150f

    fun start(state: TripState, nowMs: Long): TripState {
        if (state.isRunning) return state
        return state.copy(
            isRunning = true,
            isPaused = false,
            hasStarted = true,
            activeSegmentStartMs = nowMs,
        )
    }

    fun pause(state: TripState, nowMs: Long): TripState {
        if (!state.isRunning) return state
        val activeDelta = state.activeSegmentStartMs?.let { (nowMs - it).coerceAtLeast(0L) } ?: 0L
        return state.copy(
            isRunning = false,
            isPaused = true,
            currentSpeedMps = 0f,
            accumulatedElapsedMs = state.accumulatedElapsedMs + activeDelta,
            activeSegmentStartMs = null,
            // Clear anchor on pause so resuming at a different spot does not count paused travel
            lastAcceptedFix = null,
        )
    }

    fun reset(): TripState = TripState()

    fun elapsedMillis(state: TripState, nowMs: Long): Long {
        val activeDelta = if (state.isRunning && state.activeSegmentStartMs != null) {
            (nowMs - state.activeSegmentStartMs).coerceAtLeast(0L)
        } else {
            0L
        }
        return (state.accumulatedElapsedMs + activeDelta).coerceAtLeast(0L)
    }

    fun onLocationUpdate(state: TripState, fix: TripFix): TripState {
        if (!state.isRunning) return state

        // Reject fixes with missing or poor accuracy (> 30 m)
        val accuracy = fix.accuracyMeters
        if (accuracy == null || !accuracy.isFinite() || accuracy > MAX_ACCEPTED_ACCURACY_METERS) {
            return state.copy(lastRejectedAccuracyMeters = accuracy)
        }

        val previous = state.lastAcceptedFix
        if (previous == null) {
            val initialSpeed = filterReportedSpeed(fix.speedMetersPerSecond)
            return state.copy(
                lastAcceptedFix = fix,
                lastRejectedAccuracyMeters = null,
                currentSpeedMps = initialSpeed,
                maxSpeedMps = maxOf(state.maxSpeedMps, initialSpeed),
            )
        }

        // Ignore duplicate or out-of-order timestamps
        if (fix.timestampMillis <= previous.timestampMillis) {
            return state.copy(lastRejectedAccuracyMeters = null)
        }

        val deltaMeters = GeoUtils.distanceMeters(
            lat1 = previous.latitude,
            lon1 = previous.longitude,
            lat2 = fix.latitude,
            lon2 = fix.longitude,
        )
        val deltaSeconds = (fix.timestampMillis - previous.timestampMillis) / 1000.0
        if (deltaSeconds <= 0.0) {
            return state.copy(lastRejectedAccuracyMeters = null)
        }

        // Suppress stationary GPS drift: keep the anchor fixed until displacement >= 3 m
        if (deltaMeters < MIN_DISTANCE_STEP_METERS) {
            return state.copy(
                currentSpeedMps = 0f,
                lastRejectedAccuracyMeters = null,
            )
        }

        val derivedSpeedMps = (deltaMeters / deltaSeconds).toFloat()
        if (!derivedSpeedMps.isFinite() || derivedSpeedMps > MAX_PLAUSIBLE_SPEED_MPS) {
            // Discard unrealistic GPS teleport spike without advancing anchor
            return state.copy(lastRejectedAccuracyMeters = null)
        }

        val rawSpeed = fix.speedMetersPerSecond
            ?.takeIf { it.isFinite() && it >= 0f }
            ?: derivedSpeedMps
        val effectiveSpeed = if (rawSpeed < STATIONARY_SPEED_THRESHOLD_MPS) 0f else rawSpeed

        return state.copy(
            distanceMeters = state.distanceMeters + deltaMeters,
            currentSpeedMps = effectiveSpeed,
            maxSpeedMps = maxOf(state.maxSpeedMps, effectiveSpeed),
            lastAcceptedFix = fix,
            lastRejectedAccuracyMeters = null,
        )
    }

    private fun filterReportedSpeed(speedMps: Float?): Float {
        if (speedMps == null || !speedMps.isFinite() || speedMps < STATIONARY_SPEED_THRESHOLD_MPS) {
            return 0f
        }
        return speedMps.coerceAtMost(MAX_PLAUSIBLE_SPEED_MPS)
    }
}
