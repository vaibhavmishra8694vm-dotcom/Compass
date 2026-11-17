package com.example.utils

import kotlin.math.abs
import kotlin.math.pow

/**
 * Pure location sample consumed by [TripTracker] (zero Android dependencies).
 */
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
data class TripState(
    val isRunning: Boolean = false,
    val isPaused: Boolean = false,
    val hasStarted: Boolean = false,
    val currentSpeedMps: Float = 0f,
    val smoothedSpeedMps: Float = 0f,
    val maxSpeedMps: Float = 0f,
    val distanceMeters: Double = 0.0,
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
 * Pure, deterministic trip speed & distance tracker with zero Android dependencies:
 * - Rejects fixes with accuracy worse than [maxAccuracyMeters] (default 25 m) and stale or out-of-order fixes.
 * - Compares each new fix with the LAST ACCEPTED fix, never with the previous raw fix, adding a segment
 *   only when movement exceeds `max(3 m, 0.5 * reportedAccuracy)`.
 * - For gaps > 10 s, adds the straight-line segment only when implied speed is < 60 m/s.
 * - Uses GPS Doppler speed (`speedMetersPerSecond`) when available; otherwise computes speed from the
 *   last two accepted fixes.
 * - Smooths speed with an exponential filter, treats < 0.5 m/s as stationary (steady 0.0), holds the
 *   last valid speed for up to 4 s when an update lacks speed, and decays smoothly afterward.
 */
class TripTracker(
    maxAccuracyMeters: Float = DEFAULT_MAX_ACCURACY_METERS,
) {
    var maxAccuracyMeters: Float = maxAccuracyMeters.coerceIn(MIN_CONFIGURABLE_ACCURACY_METERS, MAX_CONFIGURABLE_ACCURACY_METERS)
        private set

    var state: TripState = TripState()
        private set

    fun setMaxAccuracyMeters(value: Float) {
        maxAccuracyMeters = value.coerceIn(MIN_CONFIGURABLE_ACCURACY_METERS, MAX_CONFIGURABLE_ACCURACY_METERS)
    }

    fun setAccelerometerStationary(stationary: Boolean): TripState {
        state = Companion.setAccelerometerStationary(state, stationary)
        return state
    }

    fun start(nowMs: Long): TripState {
        state = Companion.start(state, nowMs)
        return state
    }

    fun pause(nowMs: Long): TripState {
        state = Companion.pause(state, nowMs)
        return state
    }

    fun reset(): TripState {
        state = Companion.reset()
        return state
    }

    fun onFix(fix: TripFix): TripState {
        state = Companion.onLocationUpdate(
            state = state,
            fix = fix,
            maxAccuracyMeters = maxAccuracyMeters,
        )
        return state
    }

    fun onFix(
        lat: Double,
        lon: Double,
        accuracyMeters: Float?,
        speedMps: Float? = null,
        speedAccuracyMps: Float? = null,
        timeMillis: Long,
    ): TripState = onFix(
        TripFix(
            latitude = lat,
            longitude = lon,
            accuracyMeters = accuracyMeters,
            speedMetersPerSecond = speedMps,
            speedAccuracyMetersPerSecond = speedAccuracyMps,
            timestampMillis = timeMillis,
        )
    )

    fun onLocationUpdate(fix: TripFix): TripState = onFix(fix)

    fun onTick(nowMs: Long): TripState {
        state = Companion.onTick(state, nowMs)
        return state
    }

    fun elapsedMillis(nowMs: Long): Long = Companion.elapsedMillis(state, nowMs)

    companion object {
        const val DEFAULT_MAX_ACCURACY_METERS: Float = 25f
        const val MAX_ACCEPTED_ACCURACY_METERS: Float = DEFAULT_MAX_ACCURACY_METERS
        const val MIN_CONFIGURABLE_ACCURACY_METERS: Float = 5f
        const val MAX_CONFIGURABLE_ACCURACY_METERS: Float = 100f

        const val MIN_DISTANCE_STEP_METERS: Double = 3.0
        const val ACCURACY_STEP_MULTIPLIER: Double = 0.5
        const val STATIONARY_SPEED_THRESHOLD_MPS: Float = 0.5f
        const val MAX_GAP_IMPLIED_SPEED_MPS: Double = 60.0
        const val LONG_GAP_THRESHOLD_SECONDS: Double = 10.0

        const val SPEED_SMOOTHING_ALPHA: Float = 0.42f
        const val SPEED_HOLD_DURATION_MS: Long = 4_000L
        const val SPEED_DECAY_PER_SECOND: Double = 0.55
        const val MAX_STALE_PRE_START_MS: Long = 10_000L

        private const val SHORT_INTERVAL_THRESHOLD_SECONDS = 5.0
        private const val ALPHA_BETA_POSITION_GAIN = 0.28
        private const val ALPHA_BETA_VELOCITY_GAIN = 0.05
        private const val ALPHA_BETA_VELOCITY_DAMPING = 0.90
        private const val STATIONARY_COORD_ALPHA = 0.08
        private const val NEAR_ANCHOR_COORD_ALPHA = 0.14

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
                smoothedSpeedMps = 0f,
                lastValidSpeedMps = 0f,
                lastValidSpeedTimestampMs = null,
                accumulatedElapsedMs = state.accumulatedElapsedMs + activeDelta,
                activeSegmentStartMs = null,
                // Clear anchor on pause so resuming at a different spot does not count paused travel
                lastAcceptedFix = null,
                previousAcceptedFix = null,
                lastValidFixTimestampMs = null,
                smoothedLatitude = null,
                smoothedLongitude = null,
                velocityLatDegPerSec = 0.0,
                velocityLonDegPerSec = 0.0,
            )
        }

        fun reset(): TripState = TripState()

        fun setAccelerometerStationary(state: TripState, stationary: Boolean): TripState {
            if (!state.isRunning) {
                return state.copy(isAccelerometerStationary = stationary)
            }
            return if (stationary && state.currentSpeedMps < 1.0f) {
                state.copy(
                    isAccelerometerStationary = true,
                    currentSpeedMps = 0f,
                    smoothedSpeedMps = 0f,
                )
            } else {
                state.copy(isAccelerometerStationary = stationary)
            }
        }

        fun elapsedMillis(state: TripState, nowMs: Long): Long {
            val activeDelta = if (state.isRunning && state.activeSegmentStartMs != null) {
                (nowMs - state.activeSegmentStartMs).coerceAtLeast(0L)
            } else {
                0L
            }
            return (state.accumulatedElapsedMs + activeDelta).coerceAtLeast(0L)
        }

        /**
         * Updates held/decayed speed at [nowMs] when no new GPS speed update has arrived.
         */
        fun onTick(state: TripState, nowMs: Long): TripState {
            if (!state.isRunning) return state
            val updatedSpeed = computeHeldOrDecayedSpeed(
                lastValidSpeedMps = state.lastValidSpeedMps,
                lastValidSpeedTimestampMs = state.lastValidSpeedTimestampMs,
                nowMs = nowMs,
                isAccelerometerStationary = state.isAccelerometerStationary,
            )
            if (abs(updatedSpeed - state.currentSpeedMps) < 1e-4f) {
                return state
            }
            return state.copy(
                currentSpeedMps = updatedSpeed,
                smoothedSpeedMps = updatedSpeed,
            )
        }

        fun onLocationUpdate(
            state: TripState,
            fix: TripFix,
            maxAccuracyMeters: Float = DEFAULT_MAX_ACCURACY_METERS,
            nowMs: Long? = null,
        ): TripState {
            if (!state.isRunning) return state

            // Validate coordinates
            if (
                !fix.latitude.isFinite() ||
                !fix.longitude.isFinite() ||
                fix.latitude !in -90.0..90.0 ||
                fix.longitude !in -180.0..180.0
            ) {
                return state
            }

            // Reject stale fixes relative to wall/system clock if nowMs is provided (> 15 s old)
            if (nowMs != null && fix.timestampMillis > 0L && (nowMs - fix.timestampMillis) > 15_000L) {
                return state
            }

            // Reject stale or out-of-order fixes relative to any previously processed fix
            val lastSeenTime = state.lastValidFixTimestampMs ?: state.lastAcceptedFix?.timestampMillis
            if (lastSeenTime != null && fix.timestampMillis <= lastSeenTime) {
                return state
            }
            // Reject cached fixes significantly older than trip start before first fix is accepted
            val segStart = state.activeSegmentStartMs
            if (
                lastSeenTime == null &&
                segStart != null &&
                segStart > MAX_STALE_PRE_START_MS &&
                fix.timestampMillis > 0L &&
                (segStart - fix.timestampMillis) > MAX_STALE_PRE_START_MS
            ) {
                return state
            }

            // Reject fixes with missing, non-positive, or worse-than-threshold accuracy
            val accuracy = fix.accuracyMeters
            val effectiveMaxAccuracy = maxAccuracyMeters.coerceAtLeast(MIN_CONFIGURABLE_ACCURACY_METERS)
            if (accuracy == null || !accuracy.isFinite() || accuracy <= 0f || accuracy > effectiveMaxAccuracy) {
                val heldSpeed = if (lastSeenTime != null && fix.timestampMillis > lastSeenTime) {
                    computeHeldOrDecayedSpeed(
                        lastValidSpeedMps = state.lastValidSpeedMps,
                        lastValidSpeedTimestampMs = state.lastValidSpeedTimestampMs,
                        nowMs = fix.timestampMillis,
                        isAccelerometerStationary = state.isAccelerometerStationary,
                    )
                } else {
                    state.currentSpeedMps
                }
                return state.copy(
                    latestAccuracyMeters = accuracy,
                    lastRejectedAccuracyMeters = accuracy,
                    currentSpeedMps = heldSpeed,
                    smoothedSpeedMps = heldSpeed,
                )
            }

            val previousAnchor = state.lastAcceptedFix
            if (previousAnchor == null) {
                val initialSpeed = resolveInitialSpeed(
                    fix = fix,
                    isAccelerometerStationary = state.isAccelerometerStationary,
                )
                val hasValidInitialSpeed = initialSpeed >= STATIONARY_SPEED_THRESHOLD_MPS
                return state.copy(
                    lastAcceptedFix = fix,
                    previousAcceptedFix = null,
                    lastValidFixTimestampMs = fix.timestampMillis,
                    firstAcceptedFixTimestampMs = state.firstAcceptedFixTimestampMs ?: fix.timestampMillis,
                    latestAccuracyMeters = accuracy,
                    lastRejectedAccuracyMeters = null,
                    smoothedLatitude = fix.latitude,
                    smoothedLongitude = fix.longitude,
                    velocityLatDegPerSec = 0.0,
                    velocityLonDegPerSec = 0.0,
                    acceptedFixCount = 1,
                    currentSpeedMps = initialSpeed,
                    smoothedSpeedMps = initialSpeed,
                    maxSpeedMps = maxOf(state.maxSpeedMps, initialSpeed),
                    lastValidSpeedMps = if (hasValidInitialSpeed) initialSpeed else state.lastValidSpeedMps,
                    lastValidSpeedTimestampMs = if (hasValidInitialSpeed) fix.timestampMillis else state.lastValidSpeedTimestampMs,
                )
            }

            // Ignore duplicate or out-of-order timestamps relative to the last accepted fix
            if (fix.timestampMillis <= previousAnchor.timestampMillis) {
                return state.copy(
                    latestAccuracyMeters = accuracy,
                    lastRejectedAccuracyMeters = null,
                )
            }

            val prevFixTime = state.lastValidFixTimestampMs ?: previousAnchor.timestampMillis
            val dtSeconds = (fix.timestampMillis - prevFixTime) / 1000.0
            if (dtSeconds <= 0.0) {
                return state.copy(
                    latestAccuracyMeters = accuracy,
                    lastRejectedAccuracyMeters = null,
                )
            }

            val rawDistFromAnchor = GeoUtils.distanceMeters(
                lat1 = previousAnchor.latitude,
                lon1 = previousAnchor.longitude,
                lat2 = fix.latitude,
                lon2 = fix.longitude,
            )

            val dopplerSpeed = extractValidDopplerSpeed(fix)
            val isDopplerStationary = dopplerSpeed != null && dopplerSpeed < STATIONARY_SPEED_THRESHOLD_MPS

            // Compute filtered coordinates to suppress 1 Hz GPS random noise while tracking real movement
            val prevSmoothedLat = state.smoothedLatitude ?: previousAnchor.latitude
            val prevSmoothedLon = state.smoothedLongitude ?: previousAnchor.longitude

            val newSmoothedLat: Double
            val newSmoothedLon: Double
            val newVelLat: Double
            val newVelLon: Double

            if (dtSeconds >= SHORT_INTERVAL_THRESHOLD_SECONDS) {
                newSmoothedLat = fix.latitude
                newSmoothedLon = fix.longitude
                newVelLat = 0.0
                newVelLon = 0.0
            } else if (isDopplerStationary || (state.isAccelerometerStationary && dopplerSpeed == null)) {
                newSmoothedLat = prevSmoothedLat + STATIONARY_COORD_ALPHA * (fix.latitude - prevSmoothedLat)
                newSmoothedLon = prevSmoothedLon + STATIONARY_COORD_ALPHA * (fix.longitude - prevSmoothedLon)
                newVelLat = 0.0
                newVelLon = 0.0
            } else if (rawDistFromAnchor <= maxOf(5.5, accuracy.toDouble() * 0.8)) {
                newSmoothedLat = prevSmoothedLat + NEAR_ANCHOR_COORD_ALPHA * (fix.latitude - prevSmoothedLat)
                newSmoothedLon = prevSmoothedLon + NEAR_ANCHOR_COORD_ALPHA * (fix.longitude - prevSmoothedLon)
                newVelLat = state.velocityLatDegPerSec * 0.5
                newVelLon = state.velocityLonDegPerSec * 0.5
            } else {
                val predLat = prevSmoothedLat + state.velocityLatDegPerSec * dtSeconds
                val predLon = prevSmoothedLon + state.velocityLonDegPerSec * dtSeconds
                val resLat = fix.latitude - predLat
                val resLon = fix.longitude - predLon
                newSmoothedLat = predLat + ALPHA_BETA_POSITION_GAIN * resLat
                newSmoothedLon = predLon + ALPHA_BETA_POSITION_GAIN * resLon
                newVelLat = (state.velocityLatDegPerSec + (ALPHA_BETA_VELOCITY_GAIN / dtSeconds) * resLat) *
                    ALPHA_BETA_VELOCITY_DAMPING
                newVelLon = (state.velocityLonDegPerSec + (ALPHA_BETA_VELOCITY_GAIN / dtSeconds) * resLon) *
                    ALPHA_BETA_VELOCITY_DAMPING
            }

            // Refine initial anchor gently during first 2 stationary fixes so a single noisy first fix
            // at the edge of a 5 m noise circle does not create a false initial step.
            val effectiveAnchor = if (
                state.distanceMeters == 0.0 &&
                state.acceptedFixCount < 3 &&
                dtSeconds <= 2.0 &&
                (dopplerSpeed == null || dopplerSpeed < STATIONARY_SPEED_THRESHOLD_MPS) &&
                rawDistFromAnchor <= 10.0
            ) {
                val weight = 1.0 / (state.acceptedFixCount + 1)
                previousAnchor.copy(
                    latitude = previousAnchor.latitude + weight * (fix.latitude - previousAnchor.latitude),
                    longitude = previousAnchor.longitude + weight * (fix.longitude - previousAnchor.longitude),
                )
            } else {
                previousAnchor
            }

            // Compare candidate position against LAST ACCEPTED fix, never the previous raw fix
            val deltaMeters = GeoUtils.distanceMeters(
                lat1 = effectiveAnchor.latitude,
                lon1 = effectiveAnchor.longitude,
                lat2 = newSmoothedLat,
                lon2 = newSmoothedLon,
            )
            val gapSeconds = (fix.timestampMillis - effectiveAnchor.timestampMillis) / 1000.0
            val minStepMeters = maxOf(
                MIN_DISTANCE_STEP_METERS,
                ACCURACY_STEP_MULTIPLIER * accuracy.toDouble(),
            )

            val impliedSpeedMps = if (gapSeconds > 0.0) deltaMeters / gapSeconds else Double.POSITIVE_INFINITY
            val isPlausibleGapSpeed = if (gapSeconds > LONG_GAP_THRESHOLD_SECONDS) {
                impliedSpeedMps < MAX_GAP_IMPLIED_SPEED_MPS
            } else {
                impliedSpeedMps < MAX_GAP_IMPLIED_SPEED_MPS
            }

            val shouldAcceptSegment = deltaMeters > minStepMeters &&
                gapSeconds > 0.0 &&
                isPlausibleGapSpeed &&
                !(isDopplerStationary && state.isAccelerometerStationary && deltaMeters < maxOf(6.0, accuracy.toDouble()))

            val acceptedFixForState = if (shouldAcceptSegment) {
                fix.copy(
                    latitude = newSmoothedLat,
                    longitude = newSmoothedLon,
                )
            } else {
                effectiveAnchor
            }

            val derivedSpeedFromAcceptedFixes: Float? = if (shouldAcceptSegment && gapSeconds > 0.0) {
                (deltaMeters / gapSeconds).toFloat().takeIf { it.isFinite() && it >= 0f }
            } else {
                null
            }

            val speedUpdate = resolveUpdatedSpeed(
                state = state,
                fixTimestampMs = fix.timestampMillis,
                dopplerSpeedMps = dopplerSpeed,
                derivedSpeedMps = derivedSpeedFromAcceptedFixes,
                segmentAccepted = shouldAcceptSegment,
            )

            return state.copy(
                distanceMeters = if (shouldAcceptSegment) {
                    state.distanceMeters + deltaMeters
                } else {
                    state.distanceMeters
                },
                currentSpeedMps = speedUpdate.displaySpeedMps,
                smoothedSpeedMps = speedUpdate.smoothedSpeedMps,
                maxSpeedMps = maxOf(state.maxSpeedMps, speedUpdate.displaySpeedMps),
                lastAcceptedFix = acceptedFixForState,
                previousAcceptedFix = if (shouldAcceptSegment) effectiveAnchor else state.previousAcceptedFix,
                lastValidFixTimestampMs = fix.timestampMillis,
                firstAcceptedFixTimestampMs = state.firstAcceptedFixTimestampMs ?: fix.timestampMillis,
                lastValidSpeedMps = speedUpdate.lastValidSpeedMps,
                lastValidSpeedTimestampMs = speedUpdate.lastValidSpeedTimestampMs,
                latestAccuracyMeters = accuracy,
                lastRejectedAccuracyMeters = null,
                smoothedLatitude = newSmoothedLat,
                smoothedLongitude = newSmoothedLon,
                velocityLatDegPerSec = newVelLat,
                velocityLonDegPerSec = newVelLon,
                acceptedFixCount = state.acceptedFixCount + 1,
            )
        }

        private data class SpeedResolution(
            val displaySpeedMps: Float,
            val smoothedSpeedMps: Float,
            val lastValidSpeedMps: Float,
            val lastValidSpeedTimestampMs: Long?,
        )

        private fun resolveInitialSpeed(
            fix: TripFix,
            isAccelerometerStationary: Boolean,
        ): Float {
            if (isAccelerometerStationary) return 0f
            val doppler = extractValidDopplerSpeed(fix) ?: return 0f
            return if (doppler < STATIONARY_SPEED_THRESHOLD_MPS) 0f else doppler
        }

        private fun extractValidDopplerSpeed(fix: TripFix): Float? {
            val raw = fix.speedMetersPerSecond ?: return null
            if (!raw.isFinite() || raw < 0f || raw >= MAX_GAP_IMPLIED_SPEED_MPS.toFloat()) {
                return null
            }
            val speedAcc = fix.speedAccuracyMetersPerSecond
            if (speedAcc != null && (!speedAcc.isFinite() || speedAcc < 0f || speedAcc > 25f)) {
                return null
            }
            return raw
        }

        private fun resolveUpdatedSpeed(
            state: TripState,
            fixTimestampMs: Long,
            dopplerSpeedMps: Float?,
            derivedSpeedMps: Float?,
            segmentAccepted: Boolean,
        ): SpeedResolution {
            // 1. Prefer GPS Doppler speed when hasSpeed() is true
            if (dopplerSpeedMps != null) {
                if (state.isAccelerometerStationary && dopplerSpeedMps < 1.0f) {
                    return SpeedResolution(
                        displaySpeedMps = 0f,
                        smoothedSpeedMps = 0f,
                        lastValidSpeedMps = 0f,
                        lastValidSpeedTimestampMs = fixTimestampMs,
                    )
                }

                if (dopplerSpeedMps >= STATIONARY_SPEED_THRESHOLD_MPS) {
                    val newSmoothed = if (state.smoothedSpeedMps < STATIONARY_SPEED_THRESHOLD_MPS) {
                        dopplerSpeedMps
                    } else {
                        state.smoothedSpeedMps + SPEED_SMOOTHING_ALPHA * (dopplerSpeedMps - state.smoothedSpeedMps)
                    }
                    val display = if (newSmoothed < STATIONARY_SPEED_THRESHOLD_MPS) 0f else newSmoothed
                    return SpeedResolution(
                        displaySpeedMps = display,
                        smoothedSpeedMps = newSmoothed,
                        lastValidSpeedMps = display,
                        lastValidSpeedTimestampMs = fixTimestampMs,
                    )
                } else {
                    // Doppler reported < 0.5 m/s: if a segment just advanced at walking speed, smooth with derived
                    if (segmentAccepted && derivedSpeedMps != null && derivedSpeedMps >= 1.0f) {
                        val newSmoothed = if (state.smoothedSpeedMps < STATIONARY_SPEED_THRESHOLD_MPS) {
                            derivedSpeedMps
                        } else {
                            state.smoothedSpeedMps + SPEED_SMOOTHING_ALPHA * (derivedSpeedMps - state.smoothedSpeedMps)
                        }
                        val display = if (newSmoothed < STATIONARY_SPEED_THRESHOLD_MPS) 0f else newSmoothed
                        return SpeedResolution(
                            displaySpeedMps = display,
                            smoothedSpeedMps = newSmoothed,
                            lastValidSpeedMps = display,
                            lastValidSpeedTimestampMs = fixTimestampMs,
                        )
                    }

                    // Otherwise smooth toward 0 and clamp < 0.5 m/s to a steady 0.0 without flicker
                    val newSmoothed = if (state.smoothedSpeedMps < STATIONARY_SPEED_THRESHOLD_MPS) {
                        0f
                    } else {
                        state.smoothedSpeedMps + SPEED_SMOOTHING_ALPHA * (dopplerSpeedMps - state.smoothedSpeedMps)
                    }
                    val display = if (newSmoothed < STATIONARY_SPEED_THRESHOLD_MPS) 0f else newSmoothed
                    return SpeedResolution(
                        displaySpeedMps = display,
                        smoothedSpeedMps = display,
                        lastValidSpeedMps = display,
                        lastValidSpeedTimestampMs = if (display > 0f) state.lastValidSpeedTimestampMs else null,
                    )
                }
            }

            // 2. Otherwise (no Doppler speed on this update), compute from the last two accepted fixes if a segment was accepted
            if (segmentAccepted && derivedSpeedMps != null) {
                if (derivedSpeedMps >= STATIONARY_SPEED_THRESHOLD_MPS && !state.isAccelerometerStationary) {
                    val newSmoothed = if (state.smoothedSpeedMps < STATIONARY_SPEED_THRESHOLD_MPS) {
                        derivedSpeedMps
                    } else {
                        state.smoothedSpeedMps + SPEED_SMOOTHING_ALPHA * (derivedSpeedMps - state.smoothedSpeedMps)
                    }
                    val display = if (newSmoothed < STATIONARY_SPEED_THRESHOLD_MPS) 0f else newSmoothed
                    return SpeedResolution(
                        displaySpeedMps = display,
                        smoothedSpeedMps = newSmoothed,
                        lastValidSpeedMps = display,
                        lastValidSpeedTimestampMs = fixTimestampMs,
                    )
                }
            }

            // 3. No speed on this update: never drop to 0 because one update had no speed.
            // Hold the last valid speed for up to 4 s, then decay.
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
            if (lastValidSpeedTimestampMs == null || lastValidSpeedMps < STATIONARY_SPEED_THRESHOLD_MPS) {
                return 0f
            }
            val ageMs = (nowMs - lastValidSpeedTimestampMs).coerceAtLeast(0L)
            if (ageMs <= SPEED_HOLD_DURATION_MS) {
                return lastValidSpeedMps
            }
            val decaySeconds = (ageMs - SPEED_HOLD_DURATION_MS) / 1000.0
            val decayed = (lastValidSpeedMps * SPEED_DECAY_PER_SECOND.pow(decaySeconds)).toFloat()
            return if (decayed < STATIONARY_SPEED_THRESHOLD_MPS) 0f else decayed
        }
    }
}
