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
     * Precomputed orthonormal camera basis on the horizontal unit sphere (N, E, U)
     * for 60 fps allocation-free stereographic projection.
     */
    class StereographicCamera(
        val centerAzDeg: Double,
        val centerAltDeg: Double,
        val fovDeg: Double,
        val rollDeg: Double,
        val width: Float,
        val height: Float,
    ) {
        val cx: Float = width * 0.5f
        val cy: Float = height * 0.5f
        val scale: Double

        val fx: Double; val fy: Double; val fz: Double
        val rx: Double; val ry: Double; val rz: Double
        val ux: Double; val uy: Double; val uz: Double

        init {
            val clampedFov = fovDeg.coerceIn(10.0, 120.0)
            val halfFovRad = (clampedFov * 0.5) * DEG_TO_RAD
            val denom = 2.0 * tan(halfFovRad * 0.5)
            val halfSpan = min(width, height) * 0.5
            scale = if (denom > 1e-6) halfSpan / denom else halfSpan

            val azRad = centerAzDeg * DEG_TO_RAD
            val altRad = centerAltDeg.coerceIn(-89.9, 89.9) * DEG_TO_RAD
            val cAlt = cos(altRad); val sAlt = sin(altRad)
            val cAz = cos(azRad); val sAz = sin(azRad)

            fx = cAlt * cAz
            fy = cAlt * sAz
            fz = sAlt

            val r0x = -sAz
            val r0y = cAz
            val r0z = 0.0

            val u0x = -sAlt * cAz
            val u0y = -sAlt * sAz
            val u0z = cAlt

            val rollRad = rollDeg * DEG_TO_RAD
            val cR = cos(rollRad); val sR = sin(rollRad)
            rx = r0x * cR - u0x * sR
            ry = r0y * cR - u0y * sR
            rz = r0z * cR - u0z * sR

            ux = r0x * sR + u0x * cR
            uy = r0y * sR + u0y * cR
            uz = r0z * sR + u0z * cR
        }

        fun projectAzAlt(azDeg: Double, altDeg: Double, outXY: FloatArray, marginPx: Float = 80f): Boolean {
            val azRad = azDeg * DEG_TO_RAD
            val altRad = altDeg * DEG_TO_RAD
            val cAlt = cos(altRad)
            return projectNeuVector(cAlt * cos(azRad), cAlt * sin(azRad), sin(altRad), outXY, marginPx)
        }

        fun projectNeuVector(vx: Double, vy: Double, vz: Double, outXY: FloatArray, marginPx: Float = 80f): Boolean {
            val zCam = vx * fx + vy * fy + vz * fz
            if (zCam <= -0.85) return false
            val xCam = vx * rx + vy * ry + vz * rz
            val yCam = vx * ux + vy * uy + vz * uz
            val k = 2.0 / (1.0 + zCam)
            val sx = (cx + xCam * k * scale).toFloat()
            val sy = (cy - yCam * k * scale).toFloat()
            outXY[0] = sx
            outXY[1] = sy
            return sx >= -marginPx && sx <= width + marginPx && sy >= -marginPx && sy <= height + marginPx
        }

        fun screenToSky(x: Float, y: Float): SkyAstronomyMath.HorizontalCoords {
            val px = (x - cx) / scale
            val py = (cy - y) / scale
            val rho2 = px * px + py * py
            val denom = 4.0 + rho2
            val xCam = 4.0 * px / denom
            val yCam = 4.0 * py / denom
            val zCam = (4.0 - rho2) / denom

            val vx = xCam * rx + yCam * ux + zCam * fx
            val vy = xCam * ry + yCam * uy + zCam * fy
            val vz = (xCam * rz + yCam * uz + zCam * fz).coerceIn(-1.0, 1.0)

            val azDeg = SkyAstronomyMath.normalizeDeg360(atan2(vy, vx) * RAD_TO_DEG)
            val altDeg = asin(vz) * RAD_TO_DEG
            return SkyAstronomyMath.HorizontalCoords(azDeg, altDeg)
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
