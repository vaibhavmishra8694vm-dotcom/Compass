package com.example.utils

import com.example.data.SkyCatalog
import com.example.data.SkyConstellation
import com.example.data.SkyDso
import com.example.data.SkyIndianNames
import com.example.data.SkyMeteorShower
import com.example.data.SkyStar
import java.util.Calendar
import java.util.TimeZone
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.asin
import kotlin.math.atan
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

    data class ScreenPoint(val x: Float, val y: Float, val visible: Boolean)

    // -------------------------------------------------------------------------
    // 1. Dome Projection (Azimuthal Equidistant, zenith center, horizon edge,
    //    mirrored looking up: North up, East left, South down, West right)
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
        outXY: FloatArray
    ): Boolean {
        if (altDeg < -6.0) return false
        val cx = width * 0.5f
        val cy = height * 0.5f
        val radius = domeRadius(width, height)
        val rNorm = ((90.0 - altDeg) / 90.0).toFloat()
        val r = rNorm * radius
        // Looking up at sky dome: North is up (-y), East is left (-x), West is right (+x)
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
        northRotationDeg: Double = 0.0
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
        northRotationDeg: Double = 0.0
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
        // x = cx - r*sin(theta), y = cy - r*cos(theta) => sin(theta) = -dx/r, cos(theta) = -dy/r
        val thetaDeg = atan2(-dx.toDouble(), -dy.toDouble()) * RAD_TO_DEG
        val azDeg = SkyAstronomyMath.normalizeDeg360(thetaDeg + northRotationDeg)
        return SkyAstronomyMath.HorizontalCoords(azDeg, altDeg)
    }

    // -------------------------------------------------------------------------
    // 2. Look-Around Stereographic Projection (conformal, drag pan, pinch zoom
    //    FOV 10..120 deg, optional device roll)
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
        val height: Float
    ) {
        val cx: Float = width * 0.5f
        val cy: Float = height * 0.5f
        // Focal scale so the horizontal or min-dimension edge spans fovDeg
        val scale: Double

        // Forward (look direction), Right, Up basis vectors in (North, East, Up)
        val fx: Double; val fy: Double; val fz: Double
        val rx: Double; val ry: Double; val rz: Double
        val ux: Double; val uy: Double; val uz: Double

        init {
            val clampedFov = fovDeg.coerceIn(10.0, 120.0)
            // Stereographic radius at angle halfFov is 2 * tan(halfFov / 2)
            val halfFovRad = (clampedFov * 0.5) * DEG_TO_RAD
            val denom = 2.0 * tan(halfFovRad * 0.5)
            val halfSpan = min(width, height) * 0.5
            scale = if (denom > 1e-6) halfSpan / denom else halfSpan

            val azRad = centerAzDeg * DEG_TO_RAD
            val altRad = centerAltDeg.coerceIn(-89.9, 89.9) * DEG_TO_RAD
            val cAlt = cos(altRad); val sAlt = sin(altRad)
            val cAz = cos(azRad); val sAz = sin(azRad)

            // Forward unit vector in (N, E, U)
            fx = cAlt * cAz
            fy = cAlt * sAz
            fz = sAlt

            // Base right vector = increasing azimuth direction (East when facing North)
            val r0x = -sAz
            val r0y = cAz
            val r0z = 0.0

            // Base up vector = increasing altitude direction = right x forward (or direct deriv)
            val u0x = -sAlt * cAz
            val u0y = -sAlt * sAz
            val u0z = cAlt

            // Apply camera roll
            val rollRad = rollDeg * DEG_TO_RAD
            val cR = cos(rollRad); val sR = sin(rollRad)
            rx = r0x * cR - u0x * sR
            ry = r0y * cR - u0y * sR
            rz = r0z * cR - u0z * sR

            ux = r0x * sR + u0x * cR
            uy = r0y * sR + u0y * cR
            uz = r0z * sR + u0z * cR
        }

        /**
         * Projects Horizontal (azDeg, altDeg) into screen coordinates.
         * Returns true if in front of the antipode and within reasonable screen margin.
         */
        fun projectAzAlt(azDeg: Double, altDeg: Double, outXY: FloatArray, marginPx: Float = 80f): Boolean {
            val azRad = azDeg * DEG_TO_RAD
            val altRad = altDeg * DEG_TO_RAD
            val cAlt = cos(altRad)
            val vx = cAlt * cos(azRad)
            val vy = cAlt * sin(azRad)
            val vz = sin(altRad)
            return projectNeuVector(vx, vy, vz, outXY, marginPx)
        }

        fun projectNeuVector(vx: Double, vy: Double, vz: Double, outXY: FloatArray, marginPx: Float = 80f): Boolean {
            val zCam = vx * fx + vy * fy + vz * fz
            if (zCam <= -0.85) return false // Behind antipode singularity
            val xCam = vx * rx + vy * ry + vz * rz
            val yCam = vx * ux + vy * uy + vz * uz
            val k = 2.0 / (1.0 + zCam)
            val sx = (cx + xCam * k * scale).toFloat()
            val sy = (cy - yCam * k * scale).toFloat()
            outXY[0] = sx
            outXY[1] = sy
            return sx >= -marginPx && sx <= width + marginPx && sy >= -marginPx && sy <= height + marginPx
        }

        /** Exact inverse of [projectAzAlt]: screen (x, y) -> Horizontal (azDeg, altDeg). */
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
    // 3. Unified Sky Target, Search & 24-Hour Trajectory
    // -------------------------------------------------------------------------

    enum class SkyTargetKind(val label: String) {
        STAR("Star"),
        PLANET("Planet"),
        SUN("Sun"),
        MOON("Moon"),
        CONSTELLATION("Constellation"),
        DSO("Deep Sky"),
        METEOR_SHOWER("Meteor Shower")
    }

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
        val planetId: SkyPlanetEngine.PlanetId? = null
    )

    data class SkyPathPoint(
        val timeMillis: Long,
        val hourOffset: Int,
        val azDeg: Double,
        val altDeg: Double
    )

    fun resolveTargetById(
        id: String,
        catalog: SkyCatalog,
        timeMillis: Long
    ): SkyTarget? {
        val jd = SkyAstronomyMath.julianDate(timeMillis)
        return when {
            id == "sun" -> buildSunTarget(timeMillis)
            id == "moon" -> buildMoonTarget(timeMillis)
            id.startsWith("planet_") -> {
                val p = SkyPlanetEngine.PlanetId.entries.firstOrNull { it.key == id } ?: return null
                buildPlanetTarget(SkyPlanetEngine.computePlanet(p, jd))
            }
            id.startsWith("star_") -> {
                val starId = id.removePrefix("star_").toIntOrNull() ?: return null
                val star = catalog.starsById[starId] ?: return null
                buildStarTarget(star, jd)
            }
            id.startsWith("con_") -> {
                val abbr = id.removePrefix("con_")
                val con = catalog.constellationsByAbbr[abbr] ?: return null
                buildConstellationTarget(con, jd)
            }
            id.startsWith("dso_") -> {
                val dsoId = id.removePrefix("dso_")
                val dso = catalog.dsos.firstOrNull { it.id == dsoId } ?: return null
                buildDsoTarget(dso, jd)
            }
            id.startsWith("meteor_") -> {
                val mId = id.removePrefix("meteor_")
                val sh = catalog.meteorShowers.firstOrNull { it.id == mId } ?: return null
                buildMeteorTarget(sh, jd)
            }
            else -> null
        }
    }

    fun buildSunTarget(timeMillis: Long): SkyTarget {
        val sun = SkyPlanetEngine.computeSun(timeMillis)
        return SkyTarget(
            id = "sun",
            kind = SkyTargetKind.SUN,
            englishName = "Sun",
            indianName = SkyIndianNames.sunName.primary,
            subtitle = "G2V Star",
            constellationAbbr = null,
            raHoursDate = sun.raHoursDate,
            decDegDate = sun.decDegDate,
            magnitude = -26.74,
            distanceText = "%.3f AU (%.1f light-min)".format(sun.distanceAu, sun.lightTimeMinutes),
            spectralOrType = "Star"
        )
    }

    fun buildMoonTarget(timeMillis: Long): SkyTarget {
        val moon = SkyPlanetEngine.computeMoon(timeMillis)
        val phaseLabel = moonPhaseLabel(moon.phaseFraction)
        return SkyTarget(
            id = "moon",
            kind = SkyTargetKind.MOON,
            englishName = "Moon",
            indianName = SkyIndianNames.moonName.primary,
            subtitle = "$phaseLabel · ${moon.illuminationPercent}% lit",
            constellationAbbr = null,
            raHoursDate = moon.raHoursDate,
            decDegDate = moon.decDegDate,
            magnitude = -12.7 + 4.0 * (1.0 - moon.illuminationPercent / 100.0),
            distanceText = "%,.0f km (1.3 light-sec)".format(moon.distanceKm),
            phaseText = "$phaseLabel (${moon.illuminationPercent}% illuminated)",
            spectralOrType = "Natural Satellite"
        )
    }

    fun buildPlanetTarget(state: SkyPlanetEngine.PlanetState): SkyTarget {
        val indian = SkyIndianNames.planetNames[state.id]?.primary
        val illumPct = (state.illuminationFraction * 100.0).toInt()
        val elongDir = if (state.signedElongationDeg >= 0.0) "E (evening)" else "W (morning)"
        return SkyTarget(
            id = state.id.key,
            kind = SkyTargetKind.PLANET,
            englishName = state.id.englishName,
            indianName = indian,
            subtitle = "Planet · mag %.1f · %.0f° %s".format(state.magnitude, state.elongationDeg, elongDir),
            constellationAbbr = null,
            raHoursDate = state.raHoursDate,
            decDegDate = state.decDegDate,
            magnitude = state.magnitude,
            distanceText = "%.2f AU (%.1f light-min)".format(state.distanceAu, state.lightTimeMinutes),
            phaseText = "$illumPct%% illuminated · Elongation %.1f° %s".format(state.elongationDeg, elongDir),
            spectralOrType = "Solar System Planet",
            planetId = state.id
        )
    }

    fun buildStarTarget(star: SkyStar, jd: Double): SkyTarget {
        val eq = SkyAstronomyMath.precessJ2000ToDate(star.raHoursJ2000, star.decDegJ2000, jd)
        val indian = SkyIndianNames.starNamesById[star.id]
        val indianStr = indian?.let {
            if (it.subtitle != null) "${it.primary} (${it.subtitle})" else it.primary
        }
        val distText = if (star.distanceLy > 0.0) "%.1f light-years".format(star.distanceLy) else null
        return SkyTarget(
            id = "star_${star.id}",
            kind = SkyTargetKind.STAR,
            englishName = star.name,
            indianName = indianStr,
            subtitle = "${star.bayer} · mag %.2f · ${star.spectralType}".format(star.magnitude),
            constellationAbbr = star.constellationAbbr,
            raHoursDate = eq.raHours,
            decDegDate = eq.decDeg,
            magnitude = star.magnitude,
            distanceText = distText,
            spectralOrType = "Star (${star.spectralType})",
            starId = star.id
        )
    }

    fun buildConstellationTarget(con: SkyConstellation, jd: Double): SkyTarget {
        val eq = SkyAstronomyMath.precessJ2000ToDate(con.labelRaHoursJ2000, con.labelDecDegJ2000, jd)
        val indian = SkyIndianNames.constellationNamesByAbbr[con.abbr]?.primary
        return SkyTarget(
            id = "con_${con.abbr}",
            kind = SkyTargetKind.CONSTELLATION,
            englishName = con.name,
            indianName = indian,
            subtitle = "Constellation (${con.abbr})",
            constellationAbbr = con.abbr,
            raHoursDate = eq.raHours,
            decDegDate = eq.decDeg,
            magnitude = null,
            distanceText = null,
            spectralOrType = "IAU Constellation"
        )
    }

    fun buildDsoTarget(dso: SkyDso, jd: Double): SkyTarget {
        val eq = SkyAstronomyMath.precessJ2000ToDate(dso.raHoursJ2000, dso.decDegJ2000, jd)
        val indian = SkyIndianNames.dsoNamesById[dso.id]?.primary
        return SkyTarget(
            id = "dso_${dso.id}",
            kind = SkyTargetKind.DSO,
            englishName = dso.displayName,
            indianName = indian,
            subtitle = "${dso.type.label} · ${dso.constellationAbbr} · mag %.1f".format(dso.magnitude),
            constellationAbbr = dso.constellationAbbr,
            raHoursDate = eq.raHours,
            decDegDate = eq.decDeg,
            magnitude = dso.magnitude,
            distanceText = null,
            spectralOrType = dso.type.label
        )
    }

    fun buildMeteorTarget(shower: SkyMeteorShower, jd: Double): SkyTarget {
        val eq = SkyAstronomyMath.precessJ2000ToDate(shower.raHoursJ2000, shower.decDegJ2000, jd)
        return SkyTarget(
            id = "meteor_${shower.id}",
            kind = SkyTargetKind.METEOR_SHOWER,
            englishName = shower.name,
            indianName = null,
            subtitle = "Peak ~${monthShortName(shower.peakMonth)} ${shower.peakDay} · ZHR ${shower.zhr}",
            constellationAbbr = null,
            raHoursDate = eq.raHours,
            decDegDate = eq.decDeg,
            magnitude = null,
            distanceText = "${shower.speedKms} km/s entry speed (dates approximate)",
            spectralOrType = "Meteor Shower Radiant"
        )
    }

    /**
     * Searches across stars, planets, Sun, Moon, constellations, Messier/DSOs,
     * meteor showers, and Indian/traditional names (Saptarishi, Dhruva, Rohini, Rashis, etc.).
     */
    fun searchTargets(
        query: String,
        catalog: SkyCatalog,
        timeMillis: Long,
        maxResults: Int = 35
    ): List<SkyTarget> {
        val q = query.trim().lowercase()
        val jd = SkyAstronomyMath.julianDate(timeMillis)
        val planets = SkyPlanetEngine.computeAllPlanets(timeMillis)

        if (q.isEmpty()) {
            // Default curated highlights when search box is empty
            val defaults = mutableListOf<SkyTarget>()
            defaults.add(buildMoonTarget(timeMillis))
            planets.sortedBy { it.magnitude }.forEach { defaults.add(buildPlanetTarget(it)) }
            catalog.stars.sortedBy { it.magnitude }.take(12).forEach { defaults.add(buildStarTarget(it, jd)) }
            catalog.dsos.take(5).forEach { defaults.add(buildDsoTarget(it, jd)) }
            return defaults.take(maxResults)
        }

        data class Scored(val score: Int, val target: SkyTarget)
        val hits = ArrayList<Scored>()

        fun scoreStrings(vararg terms: String?): Int {
            var best = 0
            for (raw in terms) {
                if (raw.isNullOrBlank()) continue
                val t = raw.lowercase()
                val s = when {
                    t == q -> 100
                    t.startsWith(q) -> 80
                    t.contains(" $q") -> 65
                    t.contains(q) -> 45
                    else -> 0
                }
                if (s > best) best = s
            }
            return best
        }

        // Sun & Moon
        scoreStrings("Sun", SkyIndianNames.sunName.primary, *SkyIndianNames.sunName.aliases.toTypedArray()).let {
            if (it > 0) hits.add(Scored(it + 10, buildSunTarget(timeMillis)))
        }
        scoreStrings("Moon", SkyIndianNames.moonName.primary, *SkyIndianNames.moonName.aliases.toTypedArray()).let {
            if (it > 0) hits.add(Scored(it + 10, buildMoonTarget(timeMillis)))
        }

        // Planets
        for (p in planets) {
            val ind = SkyIndianNames.planetNames[p.id]
            val s = scoreStrings(p.id.englishName, ind?.primary, *(ind?.aliases?.toTypedArray() ?: emptyArray()))
            if (s > 0) hits.add(Scored(s + 9, buildPlanetTarget(p)))
        }

        // Constellations (includes Saptarishi, Trishanku, 12 Rashis)
        for (con in catalog.constellations) {
            val ind = SkyIndianNames.constellationNamesByAbbr[con.abbr]
            val s = scoreStrings(
                con.name,
                con.abbr,
                ind?.primary,
                ind?.subtitle,
                *(ind?.aliases?.toTypedArray() ?: emptyArray())
            )
            if (s > 0) hits.add(Scored(s + 6, buildConstellationTarget(con, jd)))
        }

        // Stars (English, Bayer, Indian / Nakshatra / Saptarishi / Dhruva)
        for (star in catalog.stars) {
            val ind = SkyIndianNames.starNamesById[star.id]
            val s = scoreStrings(
                star.name,
                star.bayer,
                ind?.primary,
                ind?.subtitle,
                *(ind?.aliases?.toTypedArray() ?: emptyArray())
            )
            if (s > 0) {
                val magBonus = ((6.0 - star.magnitude).coerceIn(0.0, 8.0)).toInt()
                hits.add(Scored(s + magBonus, buildStarTarget(star, jd)))
            }
        }

        // DSOs (Messier & showpieces)
        for (dso in catalog.dsos) {
            val ind = SkyIndianNames.dsoNamesById[dso.id]
            val s = scoreStrings(dso.id, dso.name, dso.type.label, ind?.primary)
            if (s > 0) hits.add(Scored(s + 4, buildDsoTarget(dso, jd)))
        }

        // Meteor showers
        for (sh in catalog.meteorShowers) {
            val s = scoreStrings(sh.name, sh.id, "meteor")
            if (s > 0) hits.add(Scored(s + 2, buildMeteorTarget(sh, jd)))
        }

        return hits
            .sortedWith(compareByDescending<Scored> { it.score }.thenBy { it.target.magnitude ?: 99.0 })
            .map { it.target }
            .distinctBy { it.id }
            .take(maxResults)
    }

    /**
     * Computes 25 hourly sky positions (from now to +24h) for drawing a target's
     * diurnal path across the sky with hourly tick marks.
     */
    fun compute24HourPath(
        target: SkyTarget,
        latDeg: Double,
        lonDeg: Double,
        startTimeMillis: Long
    ): List<SkyPathPoint> {
        val points = ArrayList<SkyPathPoint>(25)
        for (h in 0..24) {
            val t = startTimeMillis + h * 3_600_000L
            val jd = SkyAstronomyMath.julianDate(t)
            val lst = SkyAstronomyMath.lstDegrees(jd, lonDeg)
            val (ra, dec) = when (target.kind) {
                SkyTargetKind.SUN -> SkyPlanetEngine.computeSun(t).let { it.raHoursDate to it.decDegDate }
                SkyTargetKind.MOON -> SkyPlanetEngine.computeMoon(t).let { it.raHoursDate to it.decDegDate }
                SkyTargetKind.PLANET -> {
                    val pId = target.planetId
                    if (pId != null) {
                        SkyPlanetEngine.computePlanet(pId, jd).let { it.raHoursDate to it.decDegDate }
                    } else {
                        target.raHoursDate to target.decDegDate
                    }
                }
                else -> target.raHoursDate to target.decDegDate
            }
            val hor = SkyAstronomyMath.equatorialToHorizontal(ra, dec, latDeg, lst, applyRefraction = true)
            points.add(SkyPathPoint(t, h, hor.azimuthDeg, hor.altitudeDeg))
        }
        return points
    }

    // -------------------------------------------------------------------------
    // 4. Tonight Planner
    // -------------------------------------------------------------------------

    data class TonightPlanetSummary(
        val planetId: SkyPlanetEngine.PlanetId,
        val name: String,
        val indianName: String?,
        val bestTimeMillis: Long,
        val maxAltitudeDeg: Double,
        val magnitude: Double
    )

    data class TonightTargetRow(
        val target: SkyTarget,
        val altitudeDeg: Double,
        val azimuthDeg: Double
    )

    data class DarkSkyWindow(
        val startMillis: Long?,
        val endMillis: Long?,
        val durationMinutes: Int
    )

    data class TonightSummary(
        val twilight: SkyAstronomyMath.TwilightTimes,
        val moonState: SkyPlanetEngine.MoonState,
        val moonRiseSet: SkyAstronomyMath.RiseTransitSet,
        val darkSkyWindow: DarkSkyWindow,
        val visiblePlanets: List<TonightPlanetSummary>,
        val brightestStarsNow: List<TonightTargetRow>,
        val activeShowers: List<SkyMeteorShower>,
        val goodTargetsNow: List<TonightTargetRow>
    )

    fun computeTonightSummary(
        timeMillis: Long,
        latDeg: Double,
        lonDeg: Double,
        catalog: SkyCatalog
    ): TonightSummary {
        val twilight = SkyAstronomyMath.computeTwilightTimes(timeMillis, latDeg, lonDeg)
        val moonState = SkyPlanetEngine.computeMoon(timeMillis)
        val moonRts = SkyAstronomyMath.computeRiseTransitSet(
            moonState.raHoursDate, moonState.decDegDate, latDeg, lonDeg, timeMillis, horizonAltDeg = -0.25
        )

        // Scan the upcoming night window (18:00 local -> +14 hours, every 15 minutes)
        val cal = Calendar.getInstance(TimeZone.getDefault()).apply {
            timeInMillis = timeMillis
            if (get(Calendar.HOUR_OF_DAY) < 6) {
                add(Calendar.DAY_OF_MONTH, -1)
            }
            set(Calendar.HOUR_OF_DAY, 17)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val nightStart = cal.timeInMillis
        val stepMs = 15 * 60_000L
        val steps = 60 // 15 hours (17:00 to 08:00 next morning)

        // Dark sky window: Sun <= -18 deg AND Moon < 0 deg
        var bestDarkStart: Long? = null
        var bestDarkEnd: Long? = null
        var bestDarkSteps = 0
        var curDarkStart: Long? = null
        var curDarkSteps = 0

        val planetBestAlt = DoubleArray(SkyPlanetEngine.PlanetId.entries.size) { -90.0 }
        val planetBestTime = LongArray(SkyPlanetEngine.PlanetId.entries.size) { timeMillis }
        val planetBestMag = DoubleArray(SkyPlanetEngine.PlanetId.entries.size) { 0.0 }

        for (i in 0..steps) {
            val t = nightStart + i * stepMs
            val jd = SkyAstronomyMath.julianDate(t)
            val lst = SkyAstronomyMath.lstDegrees(jd, lonDeg)
            val sun = SkyPlanetEngine.computeSun(t)
            val sunAlt = SkyAstronomyMath.equatorialToHorizontal(
                sun.raHoursDate, sun.decDegDate, latDeg, lst, false
            ).altitudeDeg
            val moon = SkyPlanetEngine.computeMoon(t)
            val moonAlt = SkyAstronomyMath.equatorialToHorizontal(
                moon.raHoursDate, moon.decDegDate, latDeg, lst, false
            ).altitudeDeg

            val isAstronomicalDarkMoonless = sunAlt <= -18.0 && moonAlt <= 0.0
            if (isAstronomicalDarkMoonless) {
                if (curDarkStart == null) curDarkStart = t
                curDarkSteps++
                if (curDarkSteps > bestDarkSteps) {
                    bestDarkSteps = curDarkSteps
                    bestDarkStart = curDarkStart
                    bestDarkEnd = t + stepMs
                }
            } else {
                curDarkStart = null
                curDarkSteps = 0
            }

            if (sunAlt <= -6.0) {
                SkyPlanetEngine.PlanetId.entries.forEachIndexed { idx, pid ->
                    val p = SkyPlanetEngine.computePlanet(pid, jd)
                    val alt = SkyAstronomyMath.equatorialToHorizontal(
                        p.raHoursDate, p.decDegDate, latDeg, lst, true
                    ).altitudeDeg
                    if (alt > planetBestAlt[idx]) {
                        planetBestAlt[idx] = alt
                        planetBestTime[idx] = t
                        planetBestMag[idx] = p.magnitude
                    }
                }
            }
        }

        val visiblePlanets = SkyPlanetEngine.PlanetId.entries.mapIndexedNotNull { idx, pid ->
            if (planetBestAlt[idx] >= 5.0) {
                TonightPlanetSummary(
                    planetId = pid,
                    name = pid.englishName,
                    indianName = SkyIndianNames.planetNames[pid]?.primary,
                    bestTimeMillis = planetBestTime[idx],
                    maxAltitudeDeg = planetBestAlt[idx],
                    magnitude = planetBestMag[idx]
                )
            } else null
        }.sortedByDescending { it.maxAltitudeDeg }

        // Snapshot right now
        val jdNow = SkyAstronomyMath.julianDate(timeMillis)
        val lstNow = SkyAstronomyMath.lstDegrees(jdNow, lonDeg)
        val matNow = SkyAstronomyMath.buildJ2000ToHorizontalMatrix(jdNow, latDeg, lonDeg)
        val azAlt = DoubleArray(2)

        val brightestStarsNow = catalog.stars
            .asSequence()
            .filter { it.magnitude <= 1.6 }
            .mapNotNull { star ->
                matNow.j2000ToAzAlt(star.unitVec.x, star.unitVec.y, star.unitVec.z, true, azAlt)
                if (azAlt[1] >= 10.0) {
                    TonightTargetRow(buildStarTarget(star, jdNow), azAlt[1], azAlt[0])
                } else null
            }
            .sortedBy { it.target.magnitude ?: 99.0 }
            .take(8)
            .toList()

        val calNow = Calendar.getInstance(TimeZone.getDefault()).apply { timeInMillis = timeMillis }
        val activeShowers = catalog.meteorShowers.filter {
            it.isActiveOn(calNow.get(Calendar.MONTH) + 1, calNow.get(Calendar.DAY_OF_MONTH))
        }

        val goodTargets = mutableListOf<TonightTargetRow>()
        // Add currently up bright planets
        SkyPlanetEngine.computeAllPlanets(timeMillis).forEach { p ->
            val h = SkyAstronomyMath.equatorialToHorizontal(p.raHoursDate, p.decDegDate, latDeg, lstNow, true)
            if (h.altitudeDeg >= 10.0 && p.magnitude <= 6.0) {
                goodTargets.add(TonightTargetRow(buildPlanetTarget(p), h.altitudeDeg, h.azimuthDeg))
            }
        }
        // Add bright showpiece DSOs above 15 deg
        catalog.dsos.forEach { dso ->
            if (dso.magnitude <= 6.5) {
                matNow.j2000ToAzAlt(dso.unitVec.x, dso.unitVec.y, dso.unitVec.z, true, azAlt)
                if (azAlt[1] >= 15.0) {
                    goodTargets.add(TonightTargetRow(buildDsoTarget(dso, jdNow), azAlt[1], azAlt[0]))
                }
            }
        }
        goodTargets.sortByDescending { it.altitudeDeg }

        return TonightSummary(
            twilight = twilight,
            moonState = moonState,
            moonRiseSet = moonRts,
            darkSkyWindow = DarkSkyWindow(
                startMillis = bestDarkStart,
                endMillis = bestDarkEnd,
                durationMinutes = bestDarkSteps * 15
            ),
            visiblePlanets = visiblePlanets,
            brightestStarsNow = brightestStarsNow,
            activeShowers = activeShowers,
            goodTargetsNow = goodTargets.take(12)
        )
    }

    // -------------------------------------------------------------------------
    // 5. Next 60 Days Offline Astronomical Event Scanner
    // -------------------------------------------------------------------------

    enum class SkyEventType(val label: String) {
        MOON_PHASE("Moon Phase"),
        CONJUNCTION("Close Conjunction"),
        PLANET_HIGHLIGHT("Planet Highlight"),
        SEASON("Equinox / Solstice"),
        METEOR_PEAK("Meteor Shower Peak")
    }

    data class UpcomingSkyEvent(
        val timeMillis: Long,
        val type: SkyEventType,
        val title: String,
        val detail: String,
        val targetId: String,
        val isApproximate: Boolean = false
    )

    /**
     * Scans [daysAhead] days (default 60) completely offline for:
     * - Moon phases (New, First Quarter, Full, Last Quarter)
     * - Moon-Planet and Planet-Planet conjunctions (< 3 deg)
     * - Planetary oppositions & greatest elongations
     * - Equinoxes & solstices
     * - Meteor shower peaks (approximate)
     */
    fun scanUpcomingEvents(
        startTimeMillis: Long,
        catalog: SkyCatalog,
        daysAhead: Int = 60
    ): List<UpcomingSkyEvent> {
        val events = ArrayList<UpcomingSkyEvent>()
        val endTimeMillis = startTimeMillis + daysAhead * 86_400_000L

        // 1. Moon phases (New 0.0, First Quarter 0.25, Full 0.50, Last Quarter 0.75)
        scanMoonPhases(startTimeMillis, endTimeMillis, events)

        // 2. Equinoxes & Solstices (Sun ecliptic lon crossings at 0, 90, 180, 270 deg)
        scanSeasons(startTimeMillis, endTimeMillis, events)

        // 3. Moon-Planet conjunctions (< 3 deg, 6-hour step + refinement)
        scanMoonPlanetConjunctions(startTimeMillis, endTimeMillis, events)

        // 4. Planet-Planet conjunctions (< 3 deg), Oppositions & Greatest Elongations
        scanPlanetaryEvents(startTimeMillis, endTimeMillis, events)

        // 5. Meteor shower peaks inside the window
        scanMeteorShowerPeaks(startTimeMillis, endTimeMillis, catalog, events)

        return events.sortedBy { it.timeMillis }
    }

    private fun scanMoonPhases(startMs: Long, endMs: Long, out: MutableList<UpcomingSkyEvent>) {
        val targets = listOf(
            0.0 to "New Moon",
            0.25 to "First Quarter Moon",
            0.50 to "Full Moon",
            0.75 to "Last Quarter Moon"
        )
        val stepMs = 12 * 3_600_000L // 12 hours
        var t = startMs
        var prevPhase = moonElongationFraction(t)
        while (t < endMs) {
            val nextT = minOf(t + stepMs, endMs)
            val nextPhase = moonElongationFraction(nextT)
            for ((targetFrac, label) in targets) {
                if (crossedCircular(prevPhase, nextPhase, targetFrac)) {
                    val refined = bisectCircularCrossing(t, nextT, targetFrac) { moonElongationFraction(it) }
                    out.add(
                        UpcomingSkyEvent(
                            timeMillis = refined,
                            type = SkyEventType.MOON_PHASE,
                            title = label,
                            detail = when (targetFrac) {
                                0.0 -> "Darkest skies for deep-sky viewing"
                                0.5 -> "100% illuminated · rises near sunset"
                                else -> "50% illuminated · crisp lunar craters"
                            },
                            targetId = "moon"
                        )
                    )
                }
            }
            prevPhase = nextPhase
            t = nextT
        }
    }

    private fun moonElongationFraction(timeMillis: Long): Double {
        val jd = SkyAstronomyMath.julianDate(timeMillis)
        val sunLon = SkyAstronomyMath.sunEclipticLongitudeDeg(jd)
        val moonLon = SkyAstronomyMath.moonEclipticCoords(jd).first
        return SkyAstronomyMath.normalizeDeg360(moonLon - sunLon) / 360.0
    }

    private fun scanSeasons(startMs: Long, endMs: Long, out: MutableList<UpcomingSkyEvent>) {
        val milestones = listOf(
            0.0 to "March Equinox",
            90.0 to "June Solstice",
            180.0 to "September Equinox",
            270.0 to "December Solstice"
        )
        val stepMs = 24 * 3_600_000L
        var t = startMs
        var prevLon = SkyAstronomyMath.sunEclipticLongitudeDeg(SkyAstronomyMath.julianDate(t)) / 360.0
        while (t < endMs) {
            val nextT = minOf(t + stepMs, endMs)
            val nextLon = SkyAstronomyMath.sunEclipticLongitudeDeg(SkyAstronomyMath.julianDate(nextT)) / 360.0
            for ((deg, name) in milestones) {
                val frac = deg / 360.0
                if (crossedCircular(prevLon, nextLon, frac)) {
                    val refined = bisectCircularCrossing(t, nextT, frac) {
                        SkyAstronomyMath.sunEclipticLongitudeDeg(SkyAstronomyMath.julianDate(it)) / 360.0
                    }
                    out.add(
                        UpcomingSkyEvent(
                            timeMillis = refined,
                            type = SkyEventType.SEASON,
                            title = name,
                            detail = "Sun reaches %.0f° ecliptic longitude".format(deg),
                            targetId = "sun"
                        )
                    )
                }
            }
            prevLon = nextLon
            t = nextT
        }
    }

    private fun scanMoonPlanetConjunctions(startMs: Long, endMs: Long, out: MutableList<UpcomingSkyEvent>) {
        val stepMs = 6 * 3_600_000L
        val brightPlanets = listOf(
            SkyPlanetEngine.PlanetId.VENUS,
            SkyPlanetEngine.PlanetId.MARS,
            SkyPlanetEngine.PlanetId.JUPITER,
            SkyPlanetEngine.PlanetId.SATURN,
            SkyPlanetEngine.PlanetId.MERCURY
        )
        for (pid in brightPlanets) {
            var t = startMs
            var prevSep = moonPlanetSep(t, pid)
            var prevPrevSep = prevSep
            while (t + stepMs <= endMs) {
                val curT = t + stepMs
                val curSep = moonPlanetSep(curT, pid)
                if (t > startMs && prevSep < prevPrevSep && prevSep <= curSep && prevSep < 3.5) {
                    val bestT = refineMinimum(t - stepMs, curT) { moonPlanetSep(it, pid) }
                    val minSep = moonPlanetSep(bestT, pid)
                    if (minSep < 3.0) {
                        out.add(
                            UpcomingSkyEvent(
                                timeMillis = bestT,
                                type = SkyEventType.CONJUNCTION,
                                title = "Moon near ${pid.englishName}",
                                detail = "Separation %.1f° (approx.)".format(minSep),
                                targetId = pid.key,
                                isApproximate = true
                            )
                        )
                    }
                }
                prevPrevSep = prevSep
                prevSep = curSep
                t = curT
            }
        }
    }

    private fun moonPlanetSep(timeMillis: Long, pid: SkyPlanetEngine.PlanetId): Double {
        val jd = SkyAstronomyMath.julianDate(timeMillis)
        val m = SkyPlanetEngine.computeMoon(timeMillis)
        val p = SkyPlanetEngine.computePlanet(pid, jd)
        return SkyAstronomyMath.angularSeparationDeg(m.raHoursDate, m.decDegDate, p.raHoursDate, p.decDegDate)
    }

    private fun scanPlanetaryEvents(startMs: Long, endMs: Long, out: MutableList<UpcomingSkyEvent>) {
        val stepMs = 24 * 3_600_000L
        val visiblePlanets = listOf(
            SkyPlanetEngine.PlanetId.MERCURY,
            SkyPlanetEngine.PlanetId.VENUS,
            SkyPlanetEngine.PlanetId.MARS,
            SkyPlanetEngine.PlanetId.JUPITER,
            SkyPlanetEngine.PlanetId.SATURN
        )

        // Planet-Planet conjunctions (< 3 deg)
        for (i in visiblePlanets.indices) {
            for (j in i + 1 until visiblePlanets.size) {
                val p1 = visiblePlanets[i]
                val p2 = visiblePlanets[j]
                var t = startMs
                var prevSep = planetPlanetSep(t, p1, p2)
                var prevPrevSep = prevSep
                while (t + stepMs <= endMs) {
                    val curT = t + stepMs
                    val curSep = planetPlanetSep(curT, p1, p2)
                    if (t > startMs && prevSep < prevPrevSep && prevSep <= curSep && prevSep < 3.5) {
                        val bestT = refineMinimum(t - stepMs, curT) { planetPlanetSep(it, p1, p2) }
                        val minSep = planetPlanetSep(bestT, p1, p2)
                        if (minSep < 3.0) {
                            out.add(
                                UpcomingSkyEvent(
                                    timeMillis = bestT,
                                    type = SkyEventType.CONJUNCTION,
                                    title = "${p1.englishName} – ${p2.englishName} Conjunction",
                                    detail = "Close pass %.1f° apart (approx.)".format(minSep),
                                    targetId = p1.key,
                                    isApproximate = true
                                )
                            )
                        }
                    }
                    prevPrevSep = prevSep
                    prevSep = curSep
                    t = curT
                }
            }
        }

        // Oppositions (outer planets) & Greatest Elongations (Mercury, Venus)
        for (pid in SkyPlanetEngine.PlanetId.entries) {
            var t = startMs
            var prevElong = SkyPlanetEngine.computePlanet(pid, SkyAstronomyMath.julianDate(t)).elongationDeg
            var prevPrevElong = prevElong
            while (t + stepMs <= endMs) {
                val curT = t + stepMs
                val curState = SkyPlanetEngine.computePlanet(pid, SkyAstronomyMath.julianDate(curT))
                val curElong = curState.elongationDeg
                if (t > startMs && prevElong > prevPrevElong && prevElong >= curElong) {
                    if (pid.isInferior && prevElong >= 18.0) {
                        val state = SkyPlanetEngine.computePlanet(pid, SkyAstronomyMath.julianDate(t))
                        val side = if (state.signedElongationDeg >= 0.0) "East (Evening)" else "West (Morning)"
                        out.add(
                            UpcomingSkyEvent(
                                timeMillis = t,
                                type = SkyEventType.PLANET_HIGHLIGHT,
                                title = "${pid.englishName} Greatest Elongation",
                                detail = "%.1f° %s · best viewing".format(state.elongationDeg, side),
                                targetId = pid.key,
                                isApproximate = true
                            )
                        )
                    } else if (!pid.isInferior && prevElong >= 175.0) {
                        out.add(
                            UpcomingSkyEvent(
                                timeMillis = t,
                                type = SkyEventType.PLANET_HIGHLIGHT,
                                title = "${pid.englishName} at Opposition",
                                detail = "Brightest and visible all night (approx.)",
                                targetId = pid.key,
                                isApproximate = true
                            )
                        )
                    }
                }
                prevPrevElong = prevElong
                prevElong = curElong
                t = curT
            }
        }
    }

    private fun planetPlanetSep(timeMillis: Long, p1: SkyPlanetEngine.PlanetId, p2: SkyPlanetEngine.PlanetId): Double {
        val jd = SkyAstronomyMath.julianDate(timeMillis)
        val s1 = SkyPlanetEngine.computePlanet(p1, jd)
        val s2 = SkyPlanetEngine.computePlanet(p2, jd)
        return SkyAstronomyMath.angularSeparationDeg(s1.raHoursDate, s1.decDegDate, s2.raHoursDate, s2.decDegDate)
    }

    private fun scanMeteorShowerPeaks(
        startMs: Long,
        endMs: Long,
        catalog: SkyCatalog,
        out: MutableList<UpcomingSkyEvent>
    ) {
        val startCal = Calendar.getInstance(TimeZone.getDefault()).apply { timeInMillis = startMs }
        val startYear = startCal.get(Calendar.YEAR)
        for (year in startYear..(startYear + 1)) {
            for (sh in catalog.meteorShowers) {
                val peakCal = Calendar.getInstance(TimeZone.getDefault()).apply {
                    set(Calendar.YEAR, year)
                    set(Calendar.MONTH, sh.peakMonth - 1)
                    set(Calendar.DAY_OF_MONTH, sh.peakDay)
                    set(Calendar.HOUR_OF_DAY, 2)
                    set(Calendar.MINUTE, 0)
                    set(Calendar.SECOND, 0)
                    set(Calendar.MILLISECOND, 0)
                }
                val peakMs = peakCal.timeInMillis
                if (peakMs in startMs..endMs) {
                    out.add(
                        UpcomingSkyEvent(
                            timeMillis = peakMs,
                            type = SkyEventType.METEOR_PEAK,
                            title = "${sh.name} Peak (approx.)",
                            detail = "Up to ~${sh.zhr} meteors/hr under dark skies · ${sh.speedKms} km/s",
                            targetId = "meteor_${sh.id}",
                            isApproximate = true
                        )
                    )
                }
            }
        }
    }

    private fun crossedCircular(prev: Double, next: Double, target: Double): Boolean {
        val d1 = circularSignedDiff(prev, target)
        val d2 = circularSignedDiff(next, target)
        return d1 <= 0.0 && d2 > 0.0 && (d2 - d1) < 0.5
    }

    private fun circularSignedDiff(value: Double, target: Double): Double {
        var diff = (value - target) % 1.0
        if (diff > 0.5) diff -= 1.0
        if (diff < -0.5) diff += 1.0
        return diff
    }

    private fun bisectCircularCrossing(
        tLow: Long,
        tHigh: Long,
        target: Double,
        fn: (Long) -> Double
    ): Long {
        var lo = tLow
        var hi = tHigh
        repeat(16) {
            val mid = lo + (hi - lo) / 2L
            val d = circularSignedDiff(fn(mid), target)
            if (d < 0.0) lo = mid else hi = mid
        }
        return lo + (hi - lo) / 2L
    }

    private fun refineMinimum(tLow: Long, tHigh: Long, fn: (Long) -> Double): Long {
        var a = tLow.toDouble()
        var b = tHigh.toDouble()
        val phi = 0.6180339887
        var c = b - phi * (b - a)
        var d = a + phi * (b - a)
        var fc = fn(c.toLong())
        var fd = fn(d.toLong())
        repeat(14) {
            if (fc < fd) {
                b = d; d = c; fd = fc
                c = b - phi * (b - a)
                fc = fn(c.toLong())
            } else {
                a = c; c = d; fc = fd
                d = a + phi * (b - a)
                fd = fn(d.toLong())
            }
        }
        return ((a + b) * 0.5).toLong()
    }

    fun moonPhaseLabel(phaseFraction: Double): String {
        val f = ((phaseFraction % 1.0) + 1.0) % 1.0
        return when {
            f < 0.03 || f >= 0.97 -> "New Moon"
            f < 0.22 -> "Waxing Crescent"
            f < 0.28 -> "First Quarter"
            f < 0.47 -> "Waxing Gibbous"
            f < 0.53 -> "Full Moon"
            f < 0.72 -> "Waning Gibbous"
            f < 0.78 -> "Last Quarter"
            else -> "Waning Crescent"
        }
    }

    fun monthShortName(month1Based: Int): String = when (month1Based) {
        1 -> "Jan"; 2 -> "Feb"; 3 -> "Mar"; 4 -> "Apr"
        5 -> "May"; 6 -> "Jun"; 7 -> "Jul"; 8 -> "Aug"
        9 -> "Sep"; 10 -> "Oct"; 11 -> "Nov"; 12 -> "Dec"
        else -> ""
    }
}
