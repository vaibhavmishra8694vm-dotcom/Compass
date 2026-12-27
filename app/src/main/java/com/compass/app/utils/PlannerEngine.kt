package com.compass.app.utils

import androidx.compose.runtime.Immutable
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.asin
import kotlin.math.atan
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.tan

enum class TargetInputMode {
    LOCATION_AND_HEIGHT,
    AIM_AND_CAPTURE,
    MANUAL_ANGLES,
}

enum class AlignmentType {
    CENTERED_ON_TOP,
    ANYWHERE_ON_TARGET,
    HORIZON_BEHIND_TARGET,
}

enum class SensorPreset(
    val sensorWidthMm: Double,
    val sensorHeightMm: Double,
) {
    FULL_FRAME(36.0, 24.0),
    APS_C(23.5, 15.6),
    PHONE_EQUIV(36.0, 24.0), // 35mm-equivalent focal length uses 36x24mm reference
}

@Immutable
data class PlannerTargetSpec(
    val name: String = "",
    val azimuthDeg: Double = 90.0,
    val topElevationDeg: Double = 5.0,
    val baseElevationDeg: Double = 0.0,
    val angularWidthDeg: Double = 1.0,
    val distanceMeters: Double? = null,
    val targetLat: Double? = null,
    val targetLon: Double? = null,
    val targetTopHeightMeters: Double = 50.0,
    val targetBaseHeightMeters: Double = 0.0,
    val targetWidthMeters: Double = 20.0,
)

@Immutable
data class PlannerSearchConfig(
    val observerLat: Double,
    val observerLon: Double,
    val observerElevationMeters: Double = 0.0,
    val target: PlannerTargetSpec,
    val bodyChoice: PlannerBodyChoice = PlannerBodyChoice.BOTH,
    val alignmentType: AlignmentType = AlignmentType.CENTERED_ON_TOP,
    val toleranceDeg: Double = 1.0,
    val startMillis: Long,
    val rangeDays: Int = 90,
    val minMoonIllumination: Double = 0.0,
    val skyCondition: SkyConditionFilter = SkyConditionFilter.ANY,
    val timeOfDayStartMinutes: Int = 0, // 0..1439 in observer local/device timezone offset
    val timeOfDayEndMinutes: Int = 1439,
    val timezoneOffsetMillis: Long = 0L,
    val applyRefraction: Boolean = true,
)

@Immutable
data class AlignmentMatch(
    val id: String,
    val timeMillis: Long,
    val body: PlannerBody,
    val azimuthDeg: Double,
    val altitudeDeg: Double,
    val angularDiameterDeg: Double,
    val errorDeg: Double,
    val illuminationFraction: Double,
    val phaseName: String,
    val twilightState: TwilightState,
    val windowDurationSeconds: Int,
    val isBestMatch: Boolean = false,
    val isFullMoon: Boolean = false,
    val isGoldenHour: Boolean = false,
)

@Immutable
data class HorizonSample(
    val offsetMinutes: Int,
    val timeMillis: Long,
    val azimuthDeg: Double,
    val altitudeDeg: Double,
)

enum class FindSpotStatus {
    VALID,
    BODY_TOO_LOW,
    BODY_TOO_HIGH,
    INVALID_HEIGHT,
}

@Immutable
data class FindSpotResult(
    val status: FindSpotStatus,
    val bodyPosition: BodyPosition,
    val spotLat: Double?,
    val spotLon: Double?,
    val standingDistanceMeters: Double?,
    val bearingFromTargetDeg: Double,
    val bearingFromObserverDeg: Double?,
    val distanceFromObserverMeters: Double?,
    val targetAngularHeightDeg: Double?,
    val targetAngularWidthDeg: Double?,
    val minRecommendedDistanceMeters: Double,
    val maxRecommendedDistanceMeters: Double,
)

@Immutable
data class CameraFramingResult(
    val horizontalFovDeg: Double,
    val verticalFovDeg: Double,
    val bodyFrameHeightPercent: Double,
    val targetFrameHeightPercent: Double?,
    val recommendedMinDistanceMeters: Double?,
    val recommendedMaxDistanceMeters: Double?,
)

/**
 * Pure-Kotlin geometry, alignment search, "where to stand", and photography framing engine.
 * Zero Android dependencies.
 */
object PlannerEngine {

    private const val DEG_TO_RAD = PI / 180.0
    private const val RAD_TO_DEG = 180.0 / PI
    const val EARTH_RADIUS_METERS = GeoUtils.WGS84_MEAN_RADIUS_METERS
    const val STANDARD_REFRACTION_K = 0.13
    const val MIN_TOLERANCE_DEG = 0.25
    const val MAX_TOLERANCE_DEG = 3.0
    const val MIN_SPOT_BODY_ALT_DEG = 0.25
    const val MAX_SPOT_BODY_ALT_DEG = 75.0

    /**
     * Apparent geometric elevation angle (in degrees) of a target top above the local horizontal,
     * including Earth curvature and terrestrial refraction:
     *   el = atan2(targetTop - observerHeight, distance) - (1 - k) * distance / (2 * R)
     */
    fun computeTargetElevationDeg(
        targetTopMeters: Double,
        observerHeightMeters: Double,
        distanceMeters: Double,
        refractionK: Double = STANDARD_REFRACTION_K,
        earthRadiusMeters: Double = EARTH_RADIUS_METERS,
    ): Double {
        if (!distanceMeters.isFinite() || distanceMeters <= 0.0) return 0.0
        val dh = targetTopMeters - observerHeightMeters
        val rawRad = atan2(dh, distanceMeters)
        val curvatureRad = (1.0 - refractionK) * distanceMeters / (2.0 * earthRadiusMeters)
        return (rawRad - curvatureRad) * RAD_TO_DEG
    }

    /**
     * Angular width (in degrees) of a target of physical [widthMeters] at [distanceMeters].
     */
    fun computeAngularSpanDeg(sizeMeters: Double, distanceMeters: Double): Double {
        if (!sizeMeters.isFinite() || !distanceMeters.isFinite() || sizeMeters <= 0.0 || distanceMeters <= 0.0) {
            return 0.0
        }
        return (2.0 * atan(sizeMeters / (2.0 * distanceMeters))) * RAD_TO_DEG
    }

    /**
     * WGS-84 geodesic destination point given origin (lat, lon), initial True North bearing,
     * and distance in meters (delegates to [GeoUtils.destinationPoint]).
     */
    fun destinationPoint(
        latDeg: Double,
        lonDeg: Double,
        bearingDeg: Double,
        distanceMeters: Double,
    ): Pair<Double, Double> = GeoUtils.destinationPoint(
        latDeg = latDeg,
        lonDeg = lonDeg,
        bearingDeg = bearingDeg,
        distanceMeters = distanceMeters,
    )

    /**
     * Builds a [PlannerTargetSpec] from observer & target coordinates plus heights.
     */
    fun targetFromCoordinates(
        name: String,
        observerLat: Double,
        observerLon: Double,
        observerTotalHeightMeters: Double,
        targetLat: Double,
        targetLon: Double,
        targetTopHeightMeters: Double,
        targetBaseHeightMeters: Double = 0.0,
        targetWidthMeters: Double = 20.0,
    ): PlannerTargetSpec {
        val bearing = GeoUtils.bearingTo(observerLat, observerLon, targetLat, targetLon)
        val distance = GeoUtils.distanceMeters(observerLat, observerLon, targetLat, targetLon)
            .coerceAtLeast(1.0)
        val topEl = computeTargetElevationDeg(targetTopHeightMeters, observerTotalHeightMeters, distance)
        val baseEl = computeTargetElevationDeg(targetBaseHeightMeters, observerTotalHeightMeters, distance)
            .coerceAtMost(topEl)
        val angWidth = computeAngularSpanDeg(targetWidthMeters, distance).coerceIn(0.15, 45.0)
        return PlannerTargetSpec(
            name = name,
            azimuthDeg = bearing,
            topElevationDeg = topEl,
            baseElevationDeg = baseEl,
            angularWidthDeg = angWidth,
            distanceMeters = distance,
            targetLat = targetLat,
            targetLon = targetLon,
            targetTopHeightMeters = targetTopHeightMeters,
            targetBaseHeightMeters = targetBaseHeightMeters,
            targetWidthMeters = targetWidthMeters,
        )
    }

    /**
     * Searches across [config.rangeDays] days for Sun and/or Moon alignments with [config.target].
     * Scans in 2-minute steps per day, refines azimuth crossings by bisection to 1 second,
     * checks elevation zone & filters, and returns matches sorted chronologically.
     */
    fun searchAlignments(
        config: PlannerSearchConfig,
        onProgress: (Float) -> Unit = {},
        isCancelled: () -> Boolean = { false },
    ): List<AlignmentMatch> {
        val days = config.rangeDays.coerceIn(1, 730)
        val tolerance = config.toleranceDeg.coerceIn(MIN_TOLERANCE_DEG, MAX_TOLERANCE_DEG)
        val bodies = when (config.bodyChoice) {
            PlannerBodyChoice.SUN -> listOf(PlannerBody.SUN)
            PlannerBodyChoice.MOON -> listOf(PlannerBody.MOON)
            PlannerBodyChoice.BOTH -> listOf(PlannerBody.SUN, PlannerBody.MOON)
        }
        val matches = mutableListOf<AlignmentMatch>()
        val dayMillis = 86_400_000L

        for (dayIndex in 0 until days) {
            if (isCancelled()) return emptyList()
            val dayStart = config.startMillis + dayIndex * dayMillis
            val dayEnd = dayStart + dayMillis

            for (body in bodies) {
                if (isCancelled()) return emptyList()
                val crossings = PlannerAstronomy.findAzimuthCrossings(
                    body = body,
                    targetAzimuthDeg = config.target.azimuthDeg,
                    startMillis = dayStart,
                    endMillis = dayEnd,
                    latDeg = config.observerLat,
                    lonDeg = config.observerLon,
                    elevationMeters = config.observerElevationMeters,
                    applyRefraction = config.applyRefraction,
                    stepMillis = 120_000L,
                    precisionMillis = 1_000L,
                )

                for (pos in crossings) {
                    val elevError = computeElevationErrorDeg(
                        bodyAltDeg = pos.altitudeDeg,
                        target = config.target,
                        alignmentType = config.alignmentType,
                    )
                    val azError = abs(PlannerAstronomy.shortestSignedDeltaDeg(config.target.azimuthDeg, pos.azimuthDeg))
                    val azSphericalError = azError * cos(pos.altitudeDeg * DEG_TO_RAD).coerceAtLeast(0.0)
                    val totalError = kotlin.math.hypot(azSphericalError, elevError)
                    if (totalError > tolerance) continue

                    // Moon illumination filter (applied to Moon events only)
                    if (body == PlannerBody.MOON && pos.illuminationFraction + 1e-6 < config.minMoonIllumination) {
                        continue
                    }

                    // Local time-of-day window filter
                    if (!matchesTimeOfDayWindow(
                            pos.timeMillis,
                            config.timezoneOffsetMillis,
                            config.timeOfDayStartMinutes,
                            config.timeOfDayEndMinutes,
                        )
                    ) {
                        continue
                    }

                    // Twilight / sky condition filter
                    val sunAlt = if (body == PlannerBody.SUN) {
                        pos.altitudeDeg
                    } else {
                        PlannerAstronomy.bodyAzAlt(
                            body = PlannerBody.SUN,
                            timeMillis = pos.timeMillis,
                            latDeg = config.observerLat,
                            lonDeg = config.observerLon,
                            elevationMeters = config.observerElevationMeters,
                            applyRefraction = config.applyRefraction,
                        ).altitudeDeg
                    }
                    val twilight = PlannerAstronomy.classifyTwilight(sunAlt)
                    if (!matchesSkyCondition(twilight, config.skyCondition)) continue

                    val windowSec = computeWindowDurationSeconds(
                        body = body,
                        centerTimeMillis = pos.timeMillis,
                        config = config,
                        toleranceDeg = tolerance,
                    )
                    val isFullMoon = body == PlannerBody.MOON && pos.illuminationFraction >= 0.96
                    val isGolden = twilight == TwilightState.GOLDEN_HOUR

                    matches.add(
                        AlignmentMatch(
                            id = "${body.name}_${pos.timeMillis}",
                            timeMillis = pos.timeMillis,
                            body = body,
                            azimuthDeg = pos.azimuthDeg,
                            altitudeDeg = pos.altitudeDeg,
                            angularDiameterDeg = pos.angularDiameterDeg,
                            errorDeg = totalError,
                            illuminationFraction = pos.illuminationFraction,
                            phaseName = pos.phaseName,
                            twilightState = twilight,
                            windowDurationSeconds = windowSec,
                            isBestMatch = false,
                            isFullMoon = isFullMoon,
                            isGoldenHour = isGolden,
                        ),
                    )
                }
            }
            onProgress((dayIndex + 1).toFloat() / days.toFloat())
        }

        val sorted = matches.sortedBy { it.timeMillis }
        if (sorted.isEmpty()) return emptyList()
        val bestError = sorted.minOf { it.errorDeg }
        val bestId = sorted.firstOrNull { it.errorDeg <= bestError + 1e-4 }?.id
        return sorted.map { m ->
            if (m.id == bestId) m.copy(isBestMatch = true) else m
        }
    }

    /**
     * Generates body trajectory samples at [-30..+30] minutes around [centerTimeMillis]
     * for the Match Detail horizon strip.
     */
    fun sampleHorizonPath(
        body: PlannerBody,
        centerTimeMillis: Long,
        observerLat: Double,
        observerLon: Double,
        observerElevationMeters: Double = 0.0,
        applyRefraction: Boolean = true,
        halfSpanMinutes: Int = 30,
        stepMinutes: Int = 5,
    ): List<HorizonSample> {
        val out = mutableListOf<HorizonSample>()
        var m = -halfSpanMinutes
        while (m <= halfSpanMinutes) {
            val t = centerTimeMillis + m * 60_000L
            val p = PlannerAstronomy.bodyAzAlt(
                body = body,
                timeMillis = t,
                latDeg = observerLat,
                lonDeg = observerLon,
                elevationMeters = observerElevationMeters,
                applyRefraction = applyRefraction,
            )
            out.add(HorizonSample(m, t, p.azimuthDeg, p.altitudeDeg))
            m += stepMinutes
        }
        return out
    }

    /**
     * Generates hourly (or 30-min) trajectory points for the chosen UTC day around [referenceTimeMillis]
     * for Scout Mode's live sky arc.
     */
    fun sampleDayArc(
        body: PlannerBody,
        dayStartMillis: Long,
        observerLat: Double,
        observerLon: Double,
        observerElevationMeters: Double = 0.0,
        applyRefraction: Boolean = true,
        stepMinutes: Int = 30,
    ): List<BodyPosition> {
        val out = mutableListOf<BodyPosition>()
        val totalMinutes = 24 * 60
        var m = 0
        while (m <= totalMinutes) {
            val t = dayStartMillis + m * 60_000L
            out.add(
                PlannerAstronomy.bodyAzAlt(
                    body = body,
                    timeMillis = t,
                    latDeg = observerLat,
                    lonDeg = observerLon,
                    elevationMeters = observerElevationMeters,
                    applyRefraction = applyRefraction,
                ),
            )
            m += stepMinutes
        }
        return out
    }

    /**
     * "Find spot" solver: given a target at (targetLat, targetLon) with top height [targetTopMeters],
     * observer height [observerHeightMeters], and chosen [body] at [timeMillis], computes the
     * standing location opposite the body azimuth at distance D = (targetTop - observerHeight) / tan(bodyAlt).
     */
    fun computeStandingSpot(
        targetLat: Double,
        targetLon: Double,
        targetTopMeters: Double,
        targetBaseMeters: Double = 0.0,
        targetWidthMeters: Double = 20.0,
        observerHeightMeters: Double = 1.6,
        observerCurrentLat: Double? = null,
        observerCurrentLon: Double? = null,
        observerElevationMeters: Double = 0.0,
        body: PlannerBody,
        timeMillis: Long,
        applyRefraction: Boolean = true,
    ): FindSpotResult {
        val bodyPos = PlannerAstronomy.bodyAzAlt(
            body = body,
            timeMillis = timeMillis,
            latDeg = targetLat,
            lonDeg = targetLon,
            elevationMeters = observerElevationMeters,
            applyRefraction = applyRefraction,
        )
        val oppositeAz = PlannerAstronomy.normalizeDegrees(bodyPos.azimuthDeg + 180.0)
        val netHeight = targetTopMeters - observerHeightMeters
        val minRecDist = if (netHeight > 0.0) netHeight / tan(MAX_SPOT_BODY_ALT_DEG * DEG_TO_RAD) else 10.0
        val maxRecDist = if (netHeight > 0.0) netHeight / tan(MIN_SPOT_BODY_ALT_DEG * DEG_TO_RAD) else 50_000.0

        if (!netHeight.isFinite() || netHeight <= 0.1) {
            return FindSpotResult(
                status = FindSpotStatus.INVALID_HEIGHT,
                bodyPosition = bodyPos,
                spotLat = null,
                spotLon = null,
                standingDistanceMeters = null,
                bearingFromTargetDeg = oppositeAz,
                bearingFromObserverDeg = null,
                distanceFromObserverMeters = null,
                targetAngularHeightDeg = null,
                targetAngularWidthDeg = null,
                minRecommendedDistanceMeters = minRecDist,
                maxRecommendedDistanceMeters = maxRecDist,
            )
        }

        if (bodyPos.altitudeDeg < MIN_SPOT_BODY_ALT_DEG) {
            return FindSpotResult(
                status = FindSpotStatus.BODY_TOO_LOW,
                bodyPosition = bodyPos,
                spotLat = null,
                spotLon = null,
                standingDistanceMeters = null,
                bearingFromTargetDeg = oppositeAz,
                bearingFromObserverDeg = null,
                distanceFromObserverMeters = null,
                targetAngularHeightDeg = null,
                targetAngularWidthDeg = null,
                minRecommendedDistanceMeters = minRecDist,
                maxRecommendedDistanceMeters = maxRecDist,
            )
        }

        if (bodyPos.altitudeDeg > MAX_SPOT_BODY_ALT_DEG) {
            return FindSpotResult(
                status = FindSpotStatus.BODY_TOO_HIGH,
                bodyPosition = bodyPos,
                spotLat = null,
                spotLon = null,
                standingDistanceMeters = null,
                bearingFromTargetDeg = oppositeAz,
                bearingFromObserverDeg = null,
                distanceFromObserverMeters = null,
                targetAngularHeightDeg = null,
                targetAngularWidthDeg = null,
                minRecommendedDistanceMeters = minRecDist,
                maxRecommendedDistanceMeters = maxRecDist,
            )
        }

        val effectiveCurvatureFactor = (1.0 - 0.13) / (2.0 * EARTH_RADIUS_METERS)
        var distanceMeters = netHeight / tan(bodyPos.altitudeDeg * DEG_TO_RAD)
        var spotLat = targetLat
        var spotLon = targetLon
        var spotBodyPos = bodyPos
        repeat(3) {
            val (nextLat, nextLon) = destinationPoint(
                latDeg = targetLat,
                lonDeg = targetLon,
                bearingDeg = oppositeAz,
                distanceMeters = distanceMeters,
            )
            spotLat = nextLat
            spotLon = nextLon
            spotBodyPos = PlannerAstronomy.bodyAzAlt(
                body = body,
                timeMillis = timeMillis,
                latDeg = spotLat,
                lonDeg = spotLon,
                elevationMeters = observerElevationMeters,
                applyRefraction = applyRefraction,
            )
            val curveDropRad = distanceMeters * effectiveCurvatureFactor
            val effectiveAltRad = (spotBodyPos.altitudeDeg * DEG_TO_RAD + curveDropRad).coerceIn(0.001, PI / 2.0 - 0.001)
            distanceMeters = netHeight / tan(effectiveAltRad)
        }
        val (finalSpotLat, finalSpotLon) = destinationPoint(
            latDeg = targetLat,
            lonDeg = targetLon,
            bearingDeg = oppositeAz,
            distanceMeters = distanceMeters,
        )
        spotLat = finalSpotLat
        spotLon = finalSpotLon

        val bearingFromObs = if (observerCurrentLat != null && observerCurrentLon != null) {
            GeoUtils.bearingTo(observerCurrentLat, observerCurrentLon, spotLat, spotLon)
        } else {
            null
        }
        val distFromObs = if (observerCurrentLat != null && observerCurrentLon != null) {
            GeoUtils.distanceMeters(observerCurrentLat, observerCurrentLon, spotLat, spotLon)
        } else {
            null
        }
        val targetHeightSpan = (targetTopMeters - targetBaseMeters).coerceAtLeast(1.0)
        val angHeight = computeAngularSpanDeg(targetHeightSpan, distanceMeters)
        val angWidth = computeAngularSpanDeg(targetWidthMeters.coerceAtLeast(1.0), distanceMeters)

        return FindSpotResult(
            status = FindSpotStatus.VALID,
            bodyPosition = spotBodyPos,
            spotLat = spotLat,
            spotLon = spotLon,
            standingDistanceMeters = distanceMeters,
            bearingFromTargetDeg = oppositeAz,
            bearingFromObserverDeg = bearingFromObs,
            distanceFromObserverMeters = distFromObs,
            targetAngularHeightDeg = angHeight,
            targetAngularWidthDeg = angWidth,
            minRecommendedDistanceMeters = minRecDist,
            maxRecommendedDistanceMeters = maxRecDist,
        )
    }

    /**
     * Photography helper: computes horizontal/vertical FOV, % of frame height covered by
     * the Sun/Moon disc, and recommended standing distance range so a target of [targetHeightMeters]
     * sits between ~0.8x and ~2.5x the apparent diameter of the Sun/Moon (~0.53°).
     */
    fun computeCameraFraming(
        focalLengthMm: Double,
        sensorPreset: SensorPreset,
        bodyAngularDiameterDeg: Double = 0.533,
        targetHeightMeters: Double? = null,
        standingDistanceMeters: Double? = null,
    ): CameraFramingResult {
        val fl = focalLengthMm.coerceIn(10.0, 2000.0)
        val hfovDeg = 2.0 * atan(sensorPreset.sensorWidthMm / (2.0 * fl)) * RAD_TO_DEG
        val vfovDeg = 2.0 * atan(sensorPreset.sensorHeightMm / (2.0 * fl)) * RAD_TO_DEG
        val bodyPct = ((bodyAngularDiameterDeg / vfovDeg) * 100.0).coerceIn(0.0, 100.0)

        val targetPct = if (targetHeightMeters != null && targetHeightMeters > 0.0 &&
            standingDistanceMeters != null && standingDistanceMeters > 0.0
        ) {
            val targetAngDeg = computeAngularSpanDeg(targetHeightMeters, standingDistanceMeters)
            ((targetAngDeg / vfovDeg) * 100.0).coerceIn(0.0, 100.0)
        } else {
            null
        }

        // Good visual proportion: target angular height ~ 0.8x..2.5x body diameter
        val recMin = if (targetHeightMeters != null && targetHeightMeters > 0.0) {
            val maxTargetAngRad = (bodyAngularDiameterDeg * 2.5) * DEG_TO_RAD
            targetHeightMeters / (2.0 * tan(maxTargetAngRad * 0.5))
        } else {
            null
        }
        val recMax = if (targetHeightMeters != null && targetHeightMeters > 0.0) {
            val minTargetAngRad = (bodyAngularDiameterDeg * 0.8) * DEG_TO_RAD
            targetHeightMeters / (2.0 * tan(minTargetAngRad * 0.5))
        } else {
            null
        }

        return CameraFramingResult(
            horizontalFovDeg = hfovDeg,
            verticalFovDeg = vfovDeg,
            bodyFrameHeightPercent = bodyPct,
            targetFrameHeightPercent = targetPct,
            recommendedMinDistanceMeters = recMin,
            recommendedMaxDistanceMeters = recMax,
        )
    }

    internal fun computeElevationErrorDeg(
        bodyAltDeg: Double,
        target: PlannerTargetSpec,
        alignmentType: AlignmentType,
    ): Double = when (alignmentType) {
        AlignmentType.CENTERED_ON_TOP -> abs(bodyAltDeg - target.topElevationDeg)
        AlignmentType.ANYWHERE_ON_TARGET -> {
            val low = min(target.baseElevationDeg, target.topElevationDeg)
            val high = max(target.baseElevationDeg, target.topElevationDeg)
            when {
                bodyAltDeg < low -> low - bodyAltDeg
                bodyAltDeg > high -> bodyAltDeg - high
                else -> 0.0
            }
        }
        AlignmentType.HORIZON_BEHIND_TARGET -> abs(bodyAltDeg - 0.0)
    }

    private fun computeWindowDurationSeconds(
        body: PlannerBody,
        centerTimeMillis: Long,
        config: PlannerSearchConfig,
        toleranceDeg: Double,
    ): Int {
        val stepSec = 10
        val maxHalfSteps = 90 // up to ±15 minutes
        fun isWithin(offsetSec: Int): Boolean {
            val pos = PlannerAstronomy.bodyAzAlt(
                body = body,
                timeMillis = centerTimeMillis + offsetSec * 1_000L,
                latDeg = config.observerLat,
                lonDeg = config.observerLon,
                elevationMeters = config.observerElevationMeters,
                applyRefraction = config.applyRefraction,
            )
            val azErr = abs(PlannerAstronomy.shortestSignedDeltaDeg(config.target.azimuthDeg, pos.azimuthDeg))
            val azSphericalErr = azErr * cos(pos.altitudeDeg * DEG_TO_RAD).coerceAtLeast(0.0)
            val elErr = computeElevationErrorDeg(pos.altitudeDeg, config.target, config.alignmentType)
            return kotlin.math.hypot(azSphericalErr, elErr) <= toleranceDeg
        }

        var beforeSec = 0
        for (i in 1..maxHalfSteps) {
            if (isWithin(-i * stepSec)) beforeSec = i * stepSec else break
        }
        var afterSec = 0
        for (i in 1..maxHalfSteps) {
            if (isWithin(i * stepSec)) afterSec = i * stepSec else break
        }
        return (beforeSec + afterSec).coerceAtLeast(stepSec)
    }

    private fun matchesSkyCondition(
        twilight: TwilightState,
        filter: SkyConditionFilter,
    ): Boolean = when (filter) {
        SkyConditionFilter.ANY -> true
        SkyConditionFilter.GOLDEN_HOUR -> twilight == TwilightState.GOLDEN_HOUR
        SkyConditionFilter.BLUE_HOUR -> twilight == TwilightState.BLUE_HOUR
        SkyConditionFilter.NIGHT -> twilight == TwilightState.NIGHT ||
            twilight == TwilightState.ASTRONOMICAL_TWILIGHT ||
            twilight == TwilightState.NAUTICAL_TWILIGHT
    }

    private fun matchesTimeOfDayWindow(
        timeMillis: Long,
        timezoneOffsetMillis: Long,
        startMinutes: Int,
        endMinutes: Int,
    ): Boolean {
        val s = startMinutes.coerceIn(0, 1439)
        val e = endMinutes.coerceIn(0, 1439)
        if (s == 0 && e >= 1439) return true
        val localMs = timeMillis + timezoneOffsetMillis
        val modDay = ((localMs % 86_400_000L) + 86_400_000L) % 86_400_000L
        val minuteOfDay = (modDay / 60_000L).toInt()
        return if (s <= e) {
            minuteOfDay in s..e
        } else {
            minuteOfDay >= s || minuteOfDay <= e
        }
    }
}
