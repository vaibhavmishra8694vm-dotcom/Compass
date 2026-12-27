package com.compass.app.utils

import com.compass.app.data.SkyCatalog
import com.compass.app.data.SkyConstellation
import com.compass.app.data.SkyDso
import com.compass.app.data.SkyIndianNames
import com.compass.app.data.SkyMeteorShower
import com.compass.app.data.SkyStar

/**
 * Internal implementation of unified sky target builders, catalog search (English + Indian names),
 * and 24-hour diurnal trajectory computation delegated by [SkyProjectionAndEvents].
 */
internal object SkyTargetSearchAndPath {

    fun resolveTargetById(
        id: String,
        catalog: SkyCatalog,
        timeMillis: Long,
    ): SkyProjectionAndEvents.SkyTarget? {
        val jd = SkyAstronomyMath.julianDate(timeMillis)
        return when {
            id == "sun" -> buildSunTarget(timeMillis)
            id == "moon" -> buildMoonTarget(timeMillis)
            id.startsWith("planet_") -> {
                val p = SkyPlanetEngine.PlanetId.entries.firstOrNull { it.key == id } ?: return null
                buildPlanetTarget(SkyPlanetEngine.computePlanet(p, PlannerAstronomy.jdTTFromJdUT(jd)))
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

    fun buildSunTarget(timeMillis: Long): SkyProjectionAndEvents.SkyTarget {
        val sun = SkyPlanetEngine.computeSun(timeMillis)
        return SkyProjectionAndEvents.SkyTarget(
            id = "sun",
            kind = SkyProjectionAndEvents.SkyTargetKind.SUN,
            englishName = "Sun",
            indianName = SkyIndianNames.sunName.primary,
            subtitle = "G2V Star",
            constellationAbbr = null,
            raHoursDate = sun.raHoursDate,
            decDegDate = sun.decDegDate,
            magnitude = -26.74,
            distanceText = "%.3f AU (%.1f light-min)".format(sun.distanceAu, sun.lightTimeMinutes),
            spectralOrType = "Star",
        )
    }

    fun buildMoonTarget(timeMillis: Long): SkyProjectionAndEvents.SkyTarget {
        val moon = SkyPlanetEngine.computeMoon(timeMillis)
        val phaseLabel = moonPhaseLabel(moon.phaseFraction)
        return SkyProjectionAndEvents.SkyTarget(
            id = "moon",
            kind = SkyProjectionAndEvents.SkyTargetKind.MOON,
            englishName = "Moon",
            indianName = SkyIndianNames.moonName.primary,
            subtitle = "$phaseLabel · ${moon.illuminationPercent}% lit",
            constellationAbbr = null,
            raHoursDate = moon.raHoursDate,
            decDegDate = moon.decDegDate,
            magnitude = -12.7 + 4.0 * (1.0 - moon.illuminationPercent / 100.0),
            distanceText = "%,.0f km (1.3 light-sec)".format(moon.distanceKm),
            phaseText = "$phaseLabel (${moon.illuminationPercent}% illuminated)",
            spectralOrType = "Natural Satellite",
        )
    }

    fun buildPlanetTarget(state: SkyPlanetEngine.PlanetState): SkyProjectionAndEvents.SkyTarget {
        val indian = SkyIndianNames.planetNames[state.id]?.primary
        val illumPct = (state.illuminationFraction * 100.0).toInt()
        val elongDir = if (state.signedElongationDeg >= 0.0) "E (evening)" else "W (morning)"
        return SkyProjectionAndEvents.SkyTarget(
            id = state.id.key,
            kind = SkyProjectionAndEvents.SkyTargetKind.PLANET,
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
            planetId = state.id,
        )
    }

    fun buildStarTarget(star: SkyStar, jd: Double): SkyProjectionAndEvents.SkyTarget {
        val eq = SkyAstronomyMath.precessJ2000ToDate(star.raHoursJ2000, star.decDegJ2000, jd)
        val indian = SkyIndianNames.starNamesById[star.id]
        val indianStr = indian?.let {
            if (it.subtitle != null) "${it.primary} (${it.subtitle})" else it.primary
        }
        val distText = if (star.distanceLy > 0.0) "%.1f light-years".format(star.distanceLy) else null
        return SkyProjectionAndEvents.SkyTarget(
            id = "star_${star.id}",
            kind = SkyProjectionAndEvents.SkyTargetKind.STAR,
            englishName = star.name,
            indianName = indianStr,
            subtitle = "${star.bayer} · mag %.2f · ${star.spectralType}".format(star.magnitude),
            constellationAbbr = star.constellationAbbr,
            raHoursDate = eq.raHours,
            decDegDate = eq.decDeg,
            magnitude = star.magnitude,
            distanceText = distText,
            spectralOrType = "Star (${star.spectralType})",
            starId = star.id,
        )
    }

    fun buildConstellationTarget(con: SkyConstellation, jd: Double): SkyProjectionAndEvents.SkyTarget {
        val eq = SkyAstronomyMath.precessJ2000ToDate(con.labelRaHoursJ2000, con.labelDecDegJ2000, jd)
        val indian = SkyIndianNames.constellationNamesByAbbr[con.abbr]?.primary
        return SkyProjectionAndEvents.SkyTarget(
            id = "con_${con.abbr}",
            kind = SkyProjectionAndEvents.SkyTargetKind.CONSTELLATION,
            englishName = con.name,
            indianName = indian,
            subtitle = "Constellation (${con.abbr})",
            constellationAbbr = con.abbr,
            raHoursDate = eq.raHours,
            decDegDate = eq.decDeg,
            magnitude = null,
            distanceText = null,
            spectralOrType = "IAU Constellation",
        )
    }

    fun buildDsoTarget(dso: SkyDso, jd: Double): SkyProjectionAndEvents.SkyTarget {
        val eq = SkyAstronomyMath.precessJ2000ToDate(dso.raHoursJ2000, dso.decDegJ2000, jd)
        val indian = SkyIndianNames.dsoNamesById[dso.id]?.primary
        return SkyProjectionAndEvents.SkyTarget(
            id = "dso_${dso.id}",
            kind = SkyProjectionAndEvents.SkyTargetKind.DSO,
            englishName = dso.displayName,
            indianName = indian,
            subtitle = "${dso.type.label} · ${dso.constellationAbbr} · mag %.1f".format(dso.magnitude),
            constellationAbbr = dso.constellationAbbr,
            raHoursDate = eq.raHours,
            decDegDate = eq.decDeg,
            magnitude = dso.magnitude,
            distanceText = null,
            spectralOrType = dso.type.label,
        )
    }

    fun buildMeteorTarget(shower: SkyMeteorShower, jd: Double): SkyProjectionAndEvents.SkyTarget {
        val eq = SkyAstronomyMath.precessJ2000ToDate(shower.raHoursJ2000, shower.decDegJ2000, jd)
        return SkyProjectionAndEvents.SkyTarget(
            id = "meteor_${shower.id}",
            kind = SkyProjectionAndEvents.SkyTargetKind.METEOR_SHOWER,
            englishName = shower.name,
            indianName = null,
            subtitle = "Peak ~${monthShortName(shower.peakMonth)} ${shower.peakDay} · ZHR ${shower.zhr}",
            constellationAbbr = null,
            raHoursDate = eq.raHours,
            decDegDate = eq.decDeg,
            magnitude = null,
            distanceText = "${shower.speedKms} km/s entry speed (dates approximate)",
            spectralOrType = "Meteor Shower Radiant",
        )
    }

    fun searchTargets(
        query: String,
        catalog: SkyCatalog,
        timeMillis: Long,
        maxResults: Int,
    ): List<SkyProjectionAndEvents.SkyTarget> {
        val q = query.trim().lowercase()
        val jd = SkyAstronomyMath.julianDate(timeMillis)
        val planets = SkyPlanetEngine.computeAllPlanets(timeMillis)

        if (q.isEmpty()) {
            val defaults = mutableListOf<SkyProjectionAndEvents.SkyTarget>()
            defaults.add(buildMoonTarget(timeMillis))
            planets.sortedBy { it.magnitude }.forEach { defaults.add(buildPlanetTarget(it)) }
            catalog.stars.sortedBy { it.magnitude }.take(12).forEach { defaults.add(buildStarTarget(it, jd)) }
            catalog.dsos.take(5).forEach { defaults.add(buildDsoTarget(it, jd)) }
            return defaults.take(maxResults)
        }

        data class Scored(val score: Int, val target: SkyProjectionAndEvents.SkyTarget)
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

        scoreStrings("Sun", SkyIndianNames.sunName.primary, *SkyIndianNames.sunName.aliases.toTypedArray()).let {
            if (it > 0) hits.add(Scored(it + 10, buildSunTarget(timeMillis)))
        }
        scoreStrings("Moon", SkyIndianNames.moonName.primary, *SkyIndianNames.moonName.aliases.toTypedArray()).let {
            if (it > 0) hits.add(Scored(it + 10, buildMoonTarget(timeMillis)))
        }

        for (p in planets) {
            val ind = SkyIndianNames.planetNames[p.id]
            val s = scoreStrings(p.id.englishName, ind?.primary, *(ind?.aliases?.toTypedArray() ?: emptyArray()))
            if (s > 0) hits.add(Scored(s + 9, buildPlanetTarget(p)))
        }

        for (con in catalog.constellations) {
            val ind = SkyIndianNames.constellationNamesByAbbr[con.abbr]
            val s = scoreStrings(
                con.name,
                con.abbr,
                ind?.primary,
                ind?.subtitle,
                *(ind?.aliases?.toTypedArray() ?: emptyArray()),
            )
            if (s > 0) hits.add(Scored(s + 6, buildConstellationTarget(con, jd)))
        }

        for (star in catalog.stars) {
            val ind = SkyIndianNames.starNamesById[star.id]
            val s = scoreStrings(
                star.name,
                star.bayer,
                ind?.primary,
                ind?.subtitle,
                *(ind?.aliases?.toTypedArray() ?: emptyArray()),
            )
            if (s > 0) {
                val magBonus = ((6.0 - star.magnitude).coerceIn(0.0, 8.0)).toInt()
                hits.add(Scored(s + magBonus, buildStarTarget(star, jd)))
            }
        }

        for (dso in catalog.dsos) {
            val ind = SkyIndianNames.dsoNamesById[dso.id]
            val s = scoreStrings(dso.id, dso.name, dso.type.label, ind?.primary)
            if (s > 0) hits.add(Scored(s + 4, buildDsoTarget(dso, jd)))
        }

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

    fun compute24HourPath(
        target: SkyProjectionAndEvents.SkyTarget,
        latDeg: Double,
        lonDeg: Double,
        startTimeMillis: Long,
    ): List<SkyProjectionAndEvents.SkyPathPoint> {
        val points = ArrayList<SkyProjectionAndEvents.SkyPathPoint>(25)
        for (h in 0..24) {
            val t = startTimeMillis + h * 3_600_000L
            val jd = SkyAstronomyMath.julianDate(t)
            val jdTT = PlannerAstronomy.jdTTFromJdUT(jd)
            val lst = SkyAstronomyMath.lstDegrees(jd, lonDeg)
            var moonDistanceKm: Double? = null
            val (ra, dec) = when (target.kind) {
                SkyProjectionAndEvents.SkyTargetKind.SUN ->
                    SkyPlanetEngine.computeSun(t).let { it.raHoursDate to it.decDegDate }
                SkyProjectionAndEvents.SkyTargetKind.MOON ->
                    SkyPlanetEngine.computeMoon(t).let {
                        moonDistanceKm = it.distanceKm
                        it.raHoursDate to it.decDegDate
                    }
                SkyProjectionAndEvents.SkyTargetKind.PLANET -> {
                    val pId = target.planetId
                    if (pId != null) {
                        SkyPlanetEngine.computePlanet(pId, jdTT).let { it.raHoursDate to it.decDegDate }
                    } else {
                        target.raHoursDate to target.decDegDate
                    }
                }
                else -> target.raHoursDate to target.decDegDate
            }
            val hor = if (moonDistanceKm != null) {
                val geo = SkyAstronomyMath.equatorialToHorizontal(ra, dec, latDeg, lst, applyRefraction = false)
                val topoAlt = SkyMathHelpers.applyLunarParallaxDeg(geo.altitudeDeg, moonDistanceKm!!)
                geo.copy(altitudeDeg = topoAlt + SkyMathHelpers.atmosphericRefractionDeg(topoAlt))
            } else {
                SkyAstronomyMath.equatorialToHorizontal(ra, dec, latDeg, lst, applyRefraction = true)
            }
            points.add(SkyProjectionAndEvents.SkyPathPoint(t, h, hor.azimuthDeg, hor.altitudeDeg))
        }
        return points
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
