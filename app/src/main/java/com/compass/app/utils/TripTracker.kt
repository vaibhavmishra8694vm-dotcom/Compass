package com.compass.app.utils

import kotlin.math.abs
import kotlin.math.sqrt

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
        ),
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

        private const val MAX_STALE_WALL_FIX_MS = 15_000L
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

            if (
                !fix.latitude.isFinite() ||
                !fix.longitude.isFinite() ||
                fix.latitude !in -90.0..90.0 ||
                fix.longitude !in -180.0..180.0
            ) {
                return state
            }

            if (nowMs != null && fix.timestampMillis > 0L && (nowMs - fix.timestampMillis) > MAX_STALE_WALL_FIX_MS) {
                return state
            }

            val lastSeenTime = state.lastValidFixTimestampMs ?: state.lastAcceptedFix?.timestampMillis
            if (lastSeenTime != null && fix.timestampMillis <= lastSeenTime) {
                return state
            }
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

            val accuracy = fix.accuracyMeters
            val safeMaxAcc = if (maxAccuracyMeters.isFinite()) maxAccuracyMeters else DEFAULT_MAX_ACCURACY_METERS
            val effectiveMaxAccuracy = safeMaxAcc.coerceAtLeast(MIN_CONFIGURABLE_ACCURACY_METERS)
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
                val initialSpeed = TripSpeedResolver.resolveInitialSpeed(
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
                    acceptedFixCount = state.acceptedFixCount + 1,
                    currentSpeedMps = initialSpeed,
                    smoothedSpeedMps = initialSpeed,
                    maxSpeedMps = maxOf(state.maxSpeedMps, initialSpeed),
                    lastValidSpeedMps = if (hasValidInitialSpeed) initialSpeed else state.lastValidSpeedMps,
                    lastValidSpeedTimestampMs = if (hasValidInitialSpeed) fix.timestampMillis else state.lastValidSpeedTimestampMs,
                )
            }

            if (fix.timestampMillis <= previousAnchor.timestampMillis) {
                return state.copy(latestAccuracyMeters = accuracy, lastRejectedAccuracyMeters = null)
            }

            val prevFixTime = state.lastValidFixTimestampMs ?: previousAnchor.timestampMillis
            val dtSeconds = (fix.timestampMillis - prevFixTime) / 1000.0
            if (dtSeconds <= 0.0) {
                return state.copy(latestAccuracyMeters = accuracy, lastRejectedAccuracyMeters = null)
            }

            val rawDistFromAnchor = GeoUtils.fastHaversineMeters(
                lat1 = previousAnchor.latitude,
                lon1 = previousAnchor.longitude,
                lat2 = fix.latitude,
                lon2 = fix.longitude,
            )

            val dopplerSpeed = TripSpeedResolver.extractValidDopplerSpeed(fix)
            val isDopplerStationary = dopplerSpeed != null && dopplerSpeed < STATIONARY_SPEED_THRESHOLD_MPS

            val prevSmoothedLat = state.smoothedLatitude ?: previousAnchor.latitude
            val prevSmoothedLon = state.smoothedLongitude ?: previousAnchor.longitude

            val newSmoothedLat: Double
            val newSmoothedLon: Double
            val newVelLat: Double
            val newVelLon: Double

            if (dtSeconds >= SHORT_INTERVAL_THRESHOLD_SECONDS) {
                newSmoothedLat = fix.latitude.coerceIn(-90.0, 90.0)
                newSmoothedLon = wrapLongitudeDeg(fix.longitude)
                newVelLat = 0.0
                newVelLon = 0.0
            } else if (isDopplerStationary || (state.isAccelerometerStationary && dopplerSpeed == null)) {
                newSmoothedLat = (prevSmoothedLat + STATIONARY_COORD_ALPHA * (fix.latitude - prevSmoothedLat)).coerceIn(-90.0, 90.0)
                newSmoothedLon = wrapLongitudeDeg(prevSmoothedLon + STATIONARY_COORD_ALPHA * shortestLonDeltaDeg(prevSmoothedLon, fix.longitude))
                newVelLat = 0.0
                newVelLon = 0.0
            } else if (rawDistFromAnchor <= maxOf(5.5, accuracy.toDouble() * 0.8)) {
                newSmoothedLat = (prevSmoothedLat + NEAR_ANCHOR_COORD_ALPHA * (fix.latitude - prevSmoothedLat)).coerceIn(-90.0, 90.0)
                newSmoothedLon = wrapLongitudeDeg(prevSmoothedLon + NEAR_ANCHOR_COORD_ALPHA * shortestLonDeltaDeg(prevSmoothedLon, fix.longitude))
                newVelLat = state.velocityLatDegPerSec * 0.5
                newVelLon = state.velocityLonDegPerSec * 0.5
            } else {
                val predLat = (prevSmoothedLat + state.velocityLatDegPerSec * dtSeconds).coerceIn(-90.0, 90.0)
                val predLon = wrapLongitudeDeg(prevSmoothedLon + state.velocityLonDegPerSec * dtSeconds)
                val resLat = fix.latitude - predLat
                val resLon = shortestLonDeltaDeg(predLon, fix.longitude)
                newSmoothedLat = (predLat + ALPHA_BETA_POSITION_GAIN * resLat).coerceIn(-90.0, 90.0)
                newSmoothedLon = wrapLongitudeDeg(predLon + ALPHA_BETA_POSITION_GAIN * resLon)
                newVelLat = (state.velocityLatDegPerSec + (ALPHA_BETA_VELOCITY_GAIN / dtSeconds) * resLat) *
                    ALPHA_BETA_VELOCITY_DAMPING
                newVelLon = (state.velocityLonDegPerSec + (ALPHA_BETA_VELOCITY_GAIN / dtSeconds) * resLon) *
                    ALPHA_BETA_VELOCITY_DAMPING
            }

            // Refine initial anchor gently during first 2 stationary fixes to prevent false startup step
            val effectiveAnchor = if (
                state.distanceMeters == 0.0 &&
                state.acceptedFixCount < 3 &&
                dtSeconds <= 2.0 &&
                (dopplerSpeed == null || dopplerSpeed < STATIONARY_SPEED_THRESHOLD_MPS) &&
                rawDistFromAnchor <= 10.0
            ) {
                val weight = 1.0 / (state.acceptedFixCount + 1)
                previousAnchor.copy(
                    latitude = (previousAnchor.latitude + weight * (fix.latitude - previousAnchor.latitude)).coerceIn(-90.0, 90.0),
                    longitude = wrapLongitudeDeg(previousAnchor.longitude + weight * shortestLonDeltaDeg(previousAnchor.longitude, fix.longitude)),
                )
            } else {
                previousAnchor
            }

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
            val isPlausibleGapSpeed = impliedSpeedMps < MAX_GAP_IMPLIED_SPEED_MPS

            // Reject GPS teleport spikes WITHOUT poisoning the alpha-beta filter state.
            if (!isPlausibleGapSpeed) {
                return state.copy(
                    latestAccuracyMeters = accuracy,
                    lastRejectedAccuracyMeters = accuracy,
                )
            }

            val shouldAcceptSegment = deltaMeters > minStepMeters &&
                gapSeconds > 0.0 &&
                !(isDopplerStationary && state.isAccelerometerStationary && deltaMeters < maxOf(6.0, accuracy.toDouble()))

            val acceptedFixForState = if (shouldAcceptSegment) {
                fix.copy(latitude = newSmoothedLat, longitude = newSmoothedLon)
            } else {
                effectiveAnchor
            }

            val derivedSpeedFromAcceptedFixes: Float? = if (shouldAcceptSegment && gapSeconds > 0.0) {
                (deltaMeters / gapSeconds).toFloat().takeIf { it.isFinite() && it >= 0f }
            } else {
                null
            }

            val speedUpdate = TripSpeedResolver.resolveUpdatedSpeed(
                state = state,
                fixTimestampMs = fix.timestampMillis,
                dopplerSpeedMps = dopplerSpeed,
                derivedSpeedMps = derivedSpeedFromAcceptedFixes,
                segmentAccepted = shouldAcceptSegment,
            )

            val updatedDistanceMeters = if (shouldAcceptSegment) {
                state.distanceMeters + deltaMeters
            } else {
                state.distanceMeters
            }
            val updatedVarianceSumSq = if (shouldAcceptSegment) {
                val segSigma = accuracy.toDouble()
                state.distanceVarianceSumSq + segSigma * segSigma
            } else {
                state.distanceVarianceSumSq
            }
            val updatedUncertaintyMeters = if (updatedDistanceMeters > 0.0 && updatedVarianceSumSq > 0.0) {
                maxOf(state.distanceUncertaintyMeters, sqrt(updatedVarianceSumSq), accuracy.toDouble())
            } else {
                state.distanceUncertaintyMeters
            }

            return state.copy(
                distanceMeters = updatedDistanceMeters,
                distanceUncertaintyMeters = updatedUncertaintyMeters,
                distanceVarianceSumSq = updatedVarianceSumSq,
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

        private fun wrapLongitudeDeg(lon: Double): Double {
            if (!lon.isFinite()) return 0.0
            var w = ((lon + 180.0) % 360.0 + 360.0) % 360.0 - 180.0
            if (w == -180.0 && lon > 0.0) w = 180.0
            return w
        }

        private fun shortestLonDeltaDeg(fromLon: Double, toLon: Double): Double {
            if (!fromLon.isFinite() || !toLon.isFinite()) return 0.0
            var d = ((toLon - fromLon) + 540.0) % 360.0 - 180.0
            if (d < -180.0) d += 360.0
            return d
        }

        fun computeHeldOrDecayedSpeed(
            lastValidSpeedMps: Float,
            lastValidSpeedTimestampMs: Long?,
            nowMs: Long,
            isAccelerometerStationary: Boolean = false,
        ): Float = TripSpeedResolver.computeHeldOrDecayedSpeed(
            lastValidSpeedMps = lastValidSpeedMps,
            lastValidSpeedTimestampMs = lastValidSpeedTimestampMs,
            nowMs = nowMs,
            isAccelerometerStationary = isAccelerometerStationary,
        )
    }
}
