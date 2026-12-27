package com.compass.app.utils

import kotlin.math.abs

/**
 * Navigation strategy when guiding back along a recorded Backtrack breadcrumb trail.
 */
enum class BacktrackReturnMode {
    SAME_PATH,
    STRAIGHT_TO_START,
}

/**
 * Automatic recording timeout for the Backtrack foreground service.
 */
enum class BacktrackAutoStop(val durationMs: Long?) {
    NEVER(null),
    HOURS_4(4L * 3_600_000L),
    HOURS_12(12L * 3_600_000L),
}

/**
 * Single recorded GPS breadcrumb. Coordinates and timestamps are kept strictly in memory while
 * recording, or AES-256-GCM encrypted at rest only if explicitly saved by the user.
 */
data class BacktrackPoint(
    val latitude: Double,
    val longitude: Double,
    val accuracyMeters: Float,
    val timestampMillis: Long,
)

/**
 * Pure, deterministic breadcrumb recorder (zero Android framework dependencies).
 *
 * Rules:
 * - Ignores fixes with invalid coordinates, stale/out-of-order timestamps, or accuracy >= [minAccuracyMeters].
 * - Always saves the very first good fix as the start point.
 * - Thereafter saves a breadcrumb only when the distance from the LAST SAVED breadcrumb is at least
 *   [spacingMeters] (default 25 m).
 * - Caps the trail at [MAX_POINTS] (5000) points to bound memory usage on long hikes.
 */
class BacktrackRecorder(
    spacingMeters: Float = DEFAULT_SPACING_METERS,
    minAccuracyMeters: Float = DEFAULT_MIN_ACCURACY_METERS,
) {
    var spacingMeters: Float = spacingMeters.coerceIn(MIN_SPACING_METERS, MAX_SPACING_METERS)
        private set

    var minAccuracyMeters: Float = minAccuracyMeters.coerceIn(MIN_CONFIGURABLE_ACCURACY_METERS, MAX_CONFIGURABLE_ACCURACY_METERS)
        private set

    private val recordedPoints = mutableListOf<BacktrackPoint>()
    private var lastFixTimestampMillis: Long? = null
    private var latestAccuracyMeters: Float? = null
    private var totalDistanceMeters: Double = 0.0

    val points: List<BacktrackPoint>
        get() = recordedPoints.toList()

    val pointCount: Int
        get() = recordedPoints.size

    val distanceMeters: Double
        get() = totalDistanceMeters

    val startTimeMillis: Long?
        get() = recordedPoints.firstOrNull()?.timestampMillis

    val lastAccuracyMeters: Float?
        get() = latestAccuracyMeters

    fun updateConfig(spacingMeters: Float, minAccuracyMeters: Float) {
        this.spacingMeters = spacingMeters.coerceIn(MIN_SPACING_METERS, MAX_SPACING_METERS)
        this.minAccuracyMeters = minAccuracyMeters.coerceIn(
            MIN_CONFIGURABLE_ACCURACY_METERS,
            MAX_CONFIGURABLE_ACCURACY_METERS,
        )
    }

    /**
     * Evaluates a single location fix. Returns `true` if a new breadcrumb was appended.
     */
    fun recordFix(
        latitude: Double,
        longitude: Double,
        accuracyMeters: Float?,
        timestampMillis: Long,
    ): Boolean {
        if (!latitude.isFinite() || !longitude.isFinite() ||
            latitude !in -90.0..90.0 || longitude !in -180.0..180.0
        ) {
            return false
        }
        if (timestampMillis <= 0L) {
            return false
        }
        // Reject stale or out-of-order fixes relative to the most recent seen fix
        val prevSeenTime = lastFixTimestampMillis
        if (prevSeenTime != null && timestampMillis <= prevSeenTime) {
            return false
        }
        if (accuracyMeters != null && accuracyMeters.isFinite() && accuracyMeters > 0f) {
            latestAccuracyMeters = accuracyMeters
        }
        // Reject fixes whose horizontal uncertainty is equal to or worse than minAccuracyMeters (default 30 m)
        if (accuracyMeters == null || !accuracyMeters.isFinite() ||
            accuracyMeters <= 0f || accuracyMeters >= minAccuracyMeters
        ) {
            return false
        }

        lastFixTimestampMillis = timestampMillis

        if (recordedPoints.size >= MAX_POINTS) {
            return false
        }

        val candidate = BacktrackPoint(
            latitude = latitude,
            longitude = longitude,
            accuracyMeters = accuracyMeters,
            timestampMillis = timestampMillis,
        )

        val lastSaved = recordedPoints.lastOrNull()
        if (lastSaved == null) {
            // Always save the very first good fix as the start point
            recordedPoints.add(candidate)
            return true
        }

        val distFromLastSaved = GeoUtils.distanceMeters(
            lat1 = lastSaved.latitude,
            lon1 = lastSaved.longitude,
            lat2 = latitude,
            lon2 = longitude,
        )
        if (distFromLastSaved < spacingMeters.toDouble()) {
            return false
        }

        recordedPoints.add(candidate)
        totalDistanceMeters += distFromLastSaved
        return true
    }

    fun reset() {
        recordedPoints.clear()
        lastFixTimestampMillis = null
        latestAccuracyMeters = null
        totalDistanceMeters = 0.0
    }

    companion object {
        const val DEFAULT_SPACING_METERS: Float = 25f
        const val DEFAULT_MIN_ACCURACY_METERS: Float = 30f
        const val MAX_POINTS: Int = 5_000
        const val MIN_SPACING_METERS: Float = 5f
        const val MAX_SPACING_METERS: Float = 100f
        const val MIN_CONFIGURABLE_ACCURACY_METERS: Float = 5f
        const val MAX_CONFIGURABLE_ACCURACY_METERS: Float = 100f

        fun computePathDistance(points: List<BacktrackPoint>): Double {
            if (points.size < 2) return 0.0
            var sum = 0.0
            for (i in 1 until points.size) {
                sum += GeoUtils.distanceMeters(
                    lat1 = points[i - 1].latitude,
                    lon1 = points[i - 1].longitude,
                    lat2 = points[i].latitude,
                    lon2 = points[i].longitude,
                )
            }
            return sum
        }
    }
}

/**
 * Snapshot returned by [BacktrackGuide.computeGuidance] for the current user position along
 * a breadcrumb path.
 */
data class BacktrackGuidance(
    val targetIndex: Int,
    val targetPoint: BacktrackPoint,
    val bearingDegrees: Double,
    val distanceToTargetMeters: Double,
    val totalDistanceToStartMeters: Double,
    val distanceStraightToStartMeters: Double,
    val pointsRemaining: Int,
    val hasArrived: Boolean,
    val advancedFromPreviousTarget: Boolean,
)

/**
 * Pure offline return-path guide (zero Android dependencies).
 *
 * - In [BacktrackReturnMode.SAME_PATH], steps through breadcrumbs in reverse order (from end toward index 0).
 *   When within `max(12 m, accuracy)` of the current target breadcrumb, advances toward index 0.
 *   Also inspects up to the next 3 breadcrumbs toward index 0 and skips ahead if the user is clearly
 *   closer to a later point on the way back.
 * - In [BacktrackReturnMode.STRAIGHT_TO_START], always aims directly at `breadcrumbs[0]`.
 * - Marks `hasArrived = true` when within 15 m of `breadcrumbs[0]`.
 */
object BacktrackGuide {

    const val MIN_WAYPOINT_REACH_METERS: Double = 12.0
    const val ARRIVAL_RADIUS_METERS: Double = 15.0
    const val SKIP_AHEAD_LOOKAHEAD_COUNT: Int = 3
    private const val SKIP_AHEAD_RATIO: Double = 0.80
    private const val SKIP_AHEAD_MIN_GAIN_METERS: Double = 5.0

    fun initialTargetIndex(
        breadcrumbs: List<BacktrackPoint>,
        returnMode: BacktrackReturnMode,
    ): Int = when {
        breadcrumbs.isEmpty() -> -1
        returnMode == BacktrackReturnMode.STRAIGHT_TO_START -> 0
        else -> breadcrumbs.lastIndex
    }

    fun computeGuidance(
        currentLatitude: Double,
        currentLongitude: Double,
        currentAccuracyMeters: Float?,
        breadcrumbs: List<BacktrackPoint>,
        currentTargetIndex: Int,
        returnMode: BacktrackReturnMode,
    ): BacktrackGuidance? {
        if (breadcrumbs.isEmpty() ||
            !currentLatitude.isFinite() || !currentLongitude.isFinite() ||
            currentLatitude !in -90.0..90.0 || currentLongitude !in -180.0..180.0
        ) {
            return null
        }

        val startPoint = breadcrumbs.first()
        val straightDistToStart = GeoUtils.distanceMeters(
            lat1 = currentLatitude,
            lon1 = currentLongitude,
            lat2 = startPoint.latitude,
            lon2 = startPoint.longitude,
        )
        val hasArrived = straightDistToStart <= ARRIVAL_RADIUS_METERS

        if (returnMode == BacktrackReturnMode.STRAIGHT_TO_START || breadcrumbs.size == 1) {
            val bearing = GeoUtils.bearingTo(
                lat1 = currentLatitude,
                lon1 = currentLongitude,
                lat2 = startPoint.latitude,
                lon2 = startPoint.longitude,
            )
            return BacktrackGuidance(
                targetIndex = 0,
                targetPoint = startPoint,
                bearingDegrees = bearing,
                distanceToTargetMeters = straightDistToStart,
                totalDistanceToStartMeters = straightDistToStart,
                distanceStraightToStartMeters = straightDistToStart,
                pointsRemaining = if (hasArrived) 0 else 1,
                hasArrived = hasArrived,
                advancedFromPreviousTarget = false,
            )
        }

        val safeInputIndex = currentTargetIndex.coerceIn(0, breadcrumbs.lastIndex)
        var resolvedIndex = safeInputIndex

        if (hasArrived) {
            resolvedIndex = 0
        } else {
            val accuracyVal = currentAccuracyMeters
                ?.takeIf { it.isFinite() && it > 0f }
                ?.toDouble()
                ?: 0.0
            val reachThresholdMeters = maxOf(MIN_WAYPOINT_REACH_METERS, accuracyVal.coerceAtMost(35.0))
            val allowAdvance = accuracyVal <= 50.0

            // 1. Advance sequentially when within max(12 m, min(35 m, accuracy)) of the current target breadcrumb
            while (allowAdvance && resolvedIndex > 0) {
                val target = breadcrumbs[resolvedIndex]
                val dist = GeoUtils.distanceMeters(
                    lat1 = currentLatitude,
                    lon1 = currentLongitude,
                    lat2 = target.latitude,
                    lon2 = target.longitude,
                )
                if (dist <= reachThresholdMeters) {
                    resolvedIndex--
                } else {
                    break
                }
            }

            // 2. Skip ahead if clearly closer to one of the next 3 breadcrumbs on the way back
            if (resolvedIndex > 0) {
                val currentDist = GeoUtils.distanceMeters(
                    lat1 = currentLatitude,
                    lon1 = currentLongitude,
                    lat2 = breadcrumbs[resolvedIndex].latitude,
                    lon2 = breadcrumbs[resolvedIndex].longitude,
                )
                val minLookaheadIndex = (resolvedIndex - SKIP_AHEAD_LOOKAHEAD_COUNT).coerceAtLeast(0)
                var bestIndex = resolvedIndex
                var bestDist = currentDist

                for (candidate in (resolvedIndex - 1) downTo minLookaheadIndex) {
                    val candPoint = breadcrumbs[candidate]
                    val candDist = GeoUtils.distanceMeters(
                        lat1 = currentLatitude,
                        lon1 = currentLongitude,
                        lat2 = candPoint.latitude,
                        lon2 = candPoint.longitude,
                    )
                    val isWithinReach = candDist <= reachThresholdMeters
                    val isClearlyCloser = candDist <= currentDist * SKIP_AHEAD_RATIO &&
                        (currentDist - candDist) >= SKIP_AHEAD_MIN_GAIN_METERS
                    if ((isWithinReach || isClearlyCloser) && candDist < bestDist) {
                        bestDist = candDist
                        bestIndex = candidate
                    }
                }
                if (bestIndex < resolvedIndex) {
                    resolvedIndex = bestIndex
                    // If skipping landed directly inside the reach threshold of bestIndex, advance past it too
                    while (resolvedIndex > 0) {
                        val target = breadcrumbs[resolvedIndex]
                        val dist = GeoUtils.distanceMeters(
                            lat1 = currentLatitude,
                            lon1 = currentLongitude,
                            lat2 = target.latitude,
                            lon2 = target.longitude,
                        )
                        if (dist <= reachThresholdMeters) {
                            resolvedIndex--
                        } else {
                            break
                        }
                    }
                }
            }
        }

        val targetPoint = breadcrumbs[resolvedIndex]
        val distToTarget = GeoUtils.distanceMeters(
            lat1 = currentLatitude,
            lon1 = currentLongitude,
            lat2 = targetPoint.latitude,
            lon2 = targetPoint.longitude,
        )
        val bearing = GeoUtils.bearingTo(
            lat1 = currentLatitude,
            lon1 = currentLongitude,
            lat2 = targetPoint.latitude,
            lon2 = targetPoint.longitude,
        )

        var trailRemainingAfterTarget = 0.0
        for (i in resolvedIndex downTo 1) {
            trailRemainingAfterTarget += GeoUtils.distanceMeters(
                lat1 = breadcrumbs[i].latitude,
                lon1 = breadcrumbs[i].longitude,
                lat2 = breadcrumbs[i - 1].latitude,
                lon2 = breadcrumbs[i - 1].longitude,
            )
        }

        val totalRemaining = if (hasArrived) {
            straightDistToStart
        } else {
            distToTarget + trailRemainingAfterTarget
        }

        return BacktrackGuidance(
            targetIndex = resolvedIndex,
            targetPoint = targetPoint,
            bearingDegrees = bearing,
            distanceToTargetMeters = distToTarget,
            totalDistanceToStartMeters = totalRemaining,
            distanceStraightToStartMeters = straightDistToStart,
            pointsRemaining = if (hasArrived) 0 else resolvedIndex + 1,
            hasArrived = hasArrived,
            advancedFromPreviousTarget = resolvedIndex < safeInputIndex,
        )
    }

    /**
     * Checks whether [headingDegrees] points within ±[toleranceDegrees] of [targetBearingDegrees],
     * safely handling 359° -> 0° wraparound.
     */
    fun isFacingTarget(
        headingDegrees: Float,
        targetBearingDegrees: Double,
        toleranceDegrees: Float = 3f,
    ): Boolean = abs(
        DirectionUtils.shortestAngleDelta(headingDegrees, targetBearingDegrees.toFloat())
    ) <= toleranceDegrees
}
