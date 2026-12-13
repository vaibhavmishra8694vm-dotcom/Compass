package com.compass.app.utils

import androidx.compose.runtime.Immutable
import com.compass.app.data.SkyCatalog
import com.compass.app.data.SkyConstellation
import com.compass.app.data.SkyDso
import com.compass.app.data.SkyMeteorShower
import com.compass.app.data.SkyStar
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.tan

/**
 * Pure Kotlin Sky projections (Dome + Stereographic Look-Around with exact inverse),
 * unified object search, 24-hour trajectory computation, Tonight planner, and
 * 60-day offline astronomical event scanner. Zero Android dependencies.
 */
object SkyProjectionAndEvents {

    private const val DEG_TO_RAD = SkyAstronomyMath.DEG_TO_RAD
    private const val RAD_TO_DEG = SkyAstronomyMath.RAD_TO_DEG

    @Immutable
    data class ScreenPoint(val x: Float, val y: Float, val visible: Boolean)

    // -------------------------------------------------------------------------
    // 1. Dome Projection (Azimuthal Equidistant, zenith center, horizon edge)
    // -------------------------------------------------------------------------

    fun domeRadius(width: Float, height: Float): Float = min(width, height) * 0.45f

    /**
     * Projects Horizontal (azDeg, altDeg) to screen coordinates in Dome mode.
     * Writes (x, y) into [outXY] without allocating objects. Returns true if visible (alt >= -5).
     */
    fun projectDome(
        azDeg: Double,
        altDeg: Double,
        width: Float,
        height: Float,
        northRotationDeg: Double = 0.0,
        outXY: FloatArray,
    ): Boolean {
        if (altDeg < -6.0) return false
        val cx = width * 0.5f
        val cy = height * 0.5f
        val radius = domeRadius(width, height)
        val rNorm = ((90.0 - altDeg) / 90.0).toFloat()
        val r = rNorm * radius
        val angleRad = (azDeg - northRotationDeg) * DEG_TO_RAD
        outXY[0] = cx - (r * sin(angleRad)).toFloat()
        outXY[1] = cy - (r * cos(angleRad)).toFloat()
        return altDeg >= -5.0
    }

    fun domeSkyToScreen(
        azDeg: Double,
        altDeg: Double,
        width: Float,
        height: Float,
        northRotationDeg: Double = 0.0,
    ): ScreenPoint {
        val buf = FloatArray(2)
        val vis = projectDome(azDeg, altDeg, width, height, northRotationDeg, buf)
        return ScreenPoint(buf[0], buf[1], vis)
    }

    /** Exact inverse of [domeSkyToScreen]. Returns null if outside the dome circle. */
    fun domeScreenToSky(
        x: Float,
        y: Float,
        width: Float,
        height: Float,
        northRotationDeg: Double = 0.0,
    ): SkyAstronomyMath.HorizontalCoords? {
        val cx = width * 0.5f
        val cy = height * 0.5f
        val radius = domeRadius(width, height)
        if (radius <= 0f) return null
        val dx = x - cx
        val dy = y - cy
        val r = hypot(dx.toDouble(), dy.toDouble())
        val rNorm = r / radius.toDouble()
        if (rNorm > 1.08) return null
        val altDeg = (90.0 - rNorm * 90.0).coerceIn(-90.0, 90.0)
        val thetaDeg = atan2(-dx.toDouble(), -dy.toDouble()) * RAD_TO_DEG
        val azDeg = SkyAstronomyMath.normalizeDeg360(thetaDeg + northRotationDeg)
        return SkyAstronomyMath.HorizontalCoords(azDeg, altDeg)
    }

    // -------------------------------------------------------------------------
    // 2. Look-Around Stereographic Projection (conformal, drag pan, pinch zoom)
    // -------------------------------------------------------------------------

    /**
     * Precomputed orthonormal camera basis in World ENU (East, North, Up) for 60 fps
     * allocation-free stereographic projection with zero singularity at zenith or nadir.
     */
    class StereographicCamera private constructor(
        val basisEnu: SkyCameraBasisEnu,
        val fovDeg: Double,
        val width: Float,
        val height: Float,
    ) {
        val cx: Float = width * 0.5f
        val cy: Float = height * 0.5f
        val scale: Double

        // ENU basis components cached as primitives for zero-allocation hot-loop projection
        private val fe: Double = basisEnu.forward.e
        private val fn: Double = basisEnu.forward.n
        private val fu: Double = basisEnu.forward.u

        private val re: Double = basisEnu.right.e
        private val rn: Double = basisEnu.right.n
        private val ru: Double = basisEnu.right.u

        private val ue: Double = basisEnu.up.e
        private val un: Double = basisEnu.up.n
        private val uu: Double = basisEnu.up.u

        /**
         * Legacy Euler-angle constructor retained for existing callers/tests.
         * Live Sky Map & AR Sky mode use [fromQuaternionEnu], [fromRotationMatrixEnu], or [fromBasisEnu].
         */
        constructor(
            centerAzDeg: Double,
            centerAltDeg: Double,
            fovDeg: Double,
            rollDeg: Double,
            width: Float,
            height: Float,
        ) : this(
            basisEnu = buildEulerBasisEnu(centerAzDeg, centerAltDeg, rollDeg),
            fovDeg = fovDeg,
            width = width,
            height = height,
        )

        init {
            val clampedFov = fovDeg.coerceIn(10.0, 120.0)
            val halfFovRad = (clampedFov * 0.5) * DEG_TO_RAD
            val denom = 2.0 * tan(halfFovRad * 0.5)
            val halfSpan = min(width, height) * 0.5
            scale = if (denom > 1e-6) halfSpan / denom else halfSpan
        }

        /**
         * Transforms a world ENU vector into camera space `(xCam = right, yCam = up, zCam = forward)`.
         */
        fun worldEnuToCamera(e: Double, n: Double, u: Double, outCam: DoubleArray) {
            outCam[0] = e * re + n * rn + u * ru
            outCam[1] = e * ue + n * un + u * uu
            outCam[2] = e * fe + n * fn + u * fu
        }

        fun projectAzAlt(azDeg: Double, altDeg: Double, outXY: FloatArray, marginPx: Float = 80f): Boolean {
            val azRad = azDeg * DEG_TO_RAD
            val altRad = altDeg * DEG_TO_RAD
            val cAlt = cos(altRad)
            val e = cAlt * sin(azRad)
            val n = cAlt * cos(azRad)
            val u = sin(altRad)
            return projectEnuVector(e, n, u, outXY, marginPx)
        }

        fun projectEnuVector(e: Double, n: Double, u: Double, outXY: FloatArray, marginPx: Float = 80f): Boolean {
            val zCam = e * fe + n * fn + u * fu
            if (zCam <= -0.85) return false
            val xCam = e * re + n * rn + u * ru
            val yCam = e * ue + n * un + u * uu
            val k = 2.0 / (1.0 + zCam)
            val sx = (cx + xCam * k * scale).toFloat()
            val sy = (cy - yCam * k * scale).toFloat()
            outXY[0] = sx
            outXY[1] = sy
            return sx >= -marginPx && sx <= width + marginPx && sy >= -marginPx && sy <= height + marginPx
        }

        /** Legacy NEU vector helper delegating to [projectEnuVector]. */
        fun projectNeuVector(vx: Double, vy: Double, vz: Double, outXY: FloatArray, marginPx: Float = 80f): Boolean =
            projectEnuVector(e = vy, n = vx, u = vz, outXY = outXY, marginPx = marginPx)

        fun screenToSky(x: Float, y: Float): SkyAstronomyMath.HorizontalCoords {
            val px = (x - cx) / scale
            val py = (cy - y) / scale
            val rho2 = px * px + py * py
            val denom = 4.0 + rho2
            val xCam = 4.0 * px / denom
            val yCam = 4.0 * py / denom
            val zCam = (4.0 - rho2) / denom

            val ve = xCam * re + yCam * ue + zCam * fe
            val vn = xCam * rn + yCam * un + zCam * fn
            val vu = (xCam * ru + yCam * uu + zCam * fu).coerceIn(-1.0, 1.0)

            val azDeg = SkyAstronomyMath.normalizeDeg360(atan2(ve, vn) * RAD_TO_DEG)
            val altDeg = asin(vu) * RAD_TO_DEG
            return SkyAstronomyMath.HorizontalCoords(azDeg, altDeg)
        }

        companion object {
            /**
             * Builds a singularity-free camera directly from a 3x3 row-major device-to-world ENU
             * rotation matrix [rotationMatrixEnu] and [displayRotation] (swapping/negating device
             * X and Y axes without Euler angles). Back camera looks along device -Z.
             */
            fun fromRotationMatrixEnu(
                rotationMatrixEnu: DoubleArray,
                displayRotation: Int = SkyDisplayRotation.ROTATION_0,
                fovDeg: Double,
                width: Float,
                height: Float,
            ): StereographicCamera = StereographicCamera(
                basisEnu = SkyQuaternion.basisFromRotationMatrixEnu(rotationMatrixEnu, displayRotation),
                fovDeg = fovDeg,
                width = width,
                height = height,
            )

            /**
             * Builds a singularity-free camera directly from a world-ENU [SkyQuaternion] and
             * [displayRotation].
             */
            fun fromQuaternionEnu(
                worldQuaternion: SkyQuaternion,
                displayRotation: Int = SkyDisplayRotation.ROTATION_0,
                fovDeg: Double,
                width: Float,
                height: Float,
            ): StereographicCamera = StereographicCamera(
                basisEnu = worldQuaternion.toCameraBasisEnu(displayRotation),
                fovDeg = fovDeg,
                width = width,
                height = height,
            )

            /**
             * Builds a singularity-free camera directly from an orthonormal [SkyCameraBasisEnu]
             * (used for both Sensor and Manual vector camera modes).
             */
            fun fromBasisEnu(
                basisEnu: SkyCameraBasisEnu,
                fovDeg: Double,
                width: Float,
                height: Float,
            ): StereographicCamera = StereographicCamera(
                basisEnu = basisEnu,
                fovDeg = fovDeg,
                width = width,
                height = height,
            )

            private fun buildEulerBasisEnu(
                centerAzDeg: Double,
                centerAltDeg: Double,
                rollDeg: Double,
            ): SkyCameraBasisEnu {
                val azRad = centerAzDeg * DEG_TO_RAD
                val altRad = centerAltDeg.coerceIn(-89.9, 89.9) * DEG_TO_RAD
                val cAlt = cos(altRad)
                val sAlt = sin(altRad)
                val cAz = cos(azRad)
                val sAz = sin(azRad)

                val forward = EnuVec3(cAlt * sAz, cAlt * cAz, sAlt)
                val r0 = EnuVec3(cAz, -sAz, 0.0)
                val u0 = EnuVec3(-sAlt * sAz, -sAlt * cAz, cAlt)

                val rollRad = rollDeg * DEG_TO_RAD
                val cR = cos(rollRad)
                val sR = sin(rollRad)
                val right = EnuVec3(
                    e = r0.e * cR - u0.e * sR,
                    n = r0.n * cR - u0.n * sR,
                    u = r0.u * cR - u0.u * sR,
                )
                val up = EnuVec3(
                    e = r0.e * sR + u0.e * cR,
                    n = r0.n * sR + u0.n * cR,
                    u = r0.u * sR + u0.u * cR,
                )
                return SkyCameraBasisEnu(right = right, up = up, forward = forward)
            }
        }
    }

    // -------------------------------------------------------------------------
    // 3. Public Models & Facade Delegates
    // -------------------------------------------------------------------------

    enum class SkyTargetKind(val label: String) {
        STAR("Star"),
        PLANET("Planet"),
        SUN("Sun"),
        MOON("Moon"),
        CONSTELLATION("Constellation"),
        DSO("Deep Sky"),
        METEOR_SHOWER("Meteor Shower"),
    }

    @Immutable
    data class SkyTarget(
        val id: String,
        val kind: SkyTargetKind,
        val englishName: String,
        val indianName: String?,
        val subtitle: String,
        val constellationAbbr: String?,
        val raHoursDate: Double,
        val decDegDate: Double,
        val magnitude: Double?,
        val distanceText: String?,
        val phaseText: String? = null,
        val spectralOrType: String? = null,
        val starId: Int? = null,
        val planetId: SkyPlanetEngine.PlanetId? = null,
    )

    @Immutable
    data class SkyPathPoint(
        val timeMillis: Long,
        val hourOffset: Int,
        val azDeg: Double,
        val altDeg: Double,
    )

    @Immutable
    data class TonightPlanetSummary(
        val planetId: SkyPlanetEngine.PlanetId,
        val name: String,
        val indianName: String?,
        val bestTimeMillis: Long,
        val maxAltitudeDeg: Double,
        val magnitude: Double,
    )

    @Immutable
    data class TonightTargetRow(
        val target: SkyTarget,
        val altitudeDeg: Double,
        val azimuthDeg: Double,
    )

    @Immutable
    data class DarkSkyWindow(
        val startMillis: Long?,
        val endMillis: Long?,
        val durationMinutes: Int,
    )

    @Immutable
    data class TonightSummary(
        val twilight: SkyAstronomyMath.TwilightTimes,
        val moonState: SkyPlanetEngine.MoonState,
        val moonRiseSet: SkyAstronomyMath.RiseTransitSet,
        val darkSkyWindow: DarkSkyWindow,
        val visiblePlanets: List<TonightPlanetSummary>,
        val brightestStarsNow: List<TonightTargetRow>,
        val activeShowers: List<SkyMeteorShower>,
        val goodTargetsNow: List<TonightTargetRow>,
    )

    enum class SkyEventType(val label: String) {
        MOON_PHASE("Moon Phase"),
        CONJUNCTION("Close Conjunction"),
        PLANET_HIGHLIGHT("Planet Highlight"),
        SEASON("Equinox / Solstice"),
        METEOR_PEAK("Meteor Shower Peak"),
    }

    @Immutable
    data class UpcomingSkyEvent(
        val timeMillis: Long,
        val type: SkyEventType,
        val title: String,
        val detail: String,
        val targetId: String,
        val isApproximate: Boolean = false,
    )

    fun resolveTargetById(id: String, catalog: SkyCatalog, timeMillis: Long): SkyTarget? =
        SkyTargetSearchAndPath.resolveTargetById(id, catalog, timeMillis)

    fun buildSunTarget(timeMillis: Long): SkyTarget =
        SkyTargetSearchAndPath.buildSunTarget(timeMillis)

    fun buildMoonTarget(timeMillis: Long): SkyTarget =
        SkyTargetSearchAndPath.buildMoonTarget(timeMillis)

    fun buildPlanetTarget(state: SkyPlanetEngine.PlanetState): SkyTarget =
        SkyTargetSearchAndPath.buildPlanetTarget(state)

    fun buildStarTarget(star: SkyStar, jd: Double): SkyTarget =
        SkyTargetSearchAndPath.buildStarTarget(star, jd)

    fun buildConstellationTarget(con: SkyConstellation, jd: Double): SkyTarget =
        SkyTargetSearchAndPath.buildConstellationTarget(con, jd)

    fun buildDsoTarget(dso: SkyDso, jd: Double): SkyTarget =
        SkyTargetSearchAndPath.buildDsoTarget(dso, jd)

    fun buildMeteorTarget(shower: SkyMeteorShower, jd: Double): SkyTarget =
        SkyTargetSearchAndPath.buildMeteorTarget(shower, jd)

    fun searchTargets(query: String, catalog: SkyCatalog, timeMillis: Long, maxResults: Int = 35): List<SkyTarget> =
        SkyTargetSearchAndPath.searchTargets(query, catalog, timeMillis, maxResults)

    fun compute24HourPath(target: SkyTarget, latDeg: Double, lonDeg: Double, startTimeMillis: Long): List<SkyPathPoint> =
        SkyTargetSearchAndPath.compute24HourPath(target, latDeg, lonDeg, startTimeMillis)

    fun computeTonightSummary(timeMillis: Long, latDeg: Double, lonDeg: Double, catalog: SkyCatalog): TonightSummary =
        SkyTonightAndEventScanner.computeTonightSummary(timeMillis, latDeg, lonDeg, catalog)

    fun scanUpcomingEvents(startTimeMillis: Long, catalog: SkyCatalog, daysAhead: Int = 60): List<UpcomingSkyEvent> =
        SkyTonightAndEventScanner.scanUpcomingEvents(startTimeMillis, catalog, daysAhead)

    fun moonPhaseLabel(phaseFraction: Double): String =
        SkyTargetSearchAndPath.moonPhaseLabel(phaseFraction)

    fun monthShortName(month1Based: Int): String =
        SkyTargetSearchAndPath.monthShortName(month1Based)
}
