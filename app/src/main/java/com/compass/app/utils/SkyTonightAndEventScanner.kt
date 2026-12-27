package com.compass.app.utils

import com.compass.app.data.SkyCatalog
import com.compass.app.data.SkyIndianNames
import java.util.Calendar
import java.util.TimeZone

/**
 * Internal implementation of the Tonight astronomical planner and 60-day offline event scanner
 * delegated by [SkyProjectionAndEvents].
 */
internal object SkyTonightAndEventScanner {

    fun computeTonightSummary(
        timeMillis: Long,
        latDeg: Double,
        lonDeg: Double,
        catalog: SkyCatalog,
    ): SkyProjectionAndEvents.TonightSummary {
        val twilight = SkyAstronomyMath.computeTwilightTimes(timeMillis, latDeg, lonDeg)
        val moonState = SkyPlanetEngine.computeMoon(timeMillis)
        val moonRts = SkyAstronomyMath.computeRiseTransitSet(
            moonState.raHoursDate, moonState.decDegDate, latDeg, lonDeg, timeMillis, horizonAltDeg = 0.125,
        )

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
        val steps = 60

        var bestDarkStart: Long? = null
        var bestDarkEnd: Long? = null
        var bestDarkSteps = 0
        var curDarkStart: Long? = null
        var curDarkSteps = 0

        val planetBestAlt = DoubleArray(SkyPlanetEngine.PlanetId.entries.size) { -90.0 }
        val planetBestTime = LongArray(SkyPlanetEngine.PlanetId.entries.size) { timeMillis }
        val planetBestMag = DoubleArray(SkyPlanetEngine.PlanetId.entries.size)

        for (i in 0..steps) {
            val t = nightStart + i * stepMs
            val jd = SkyAstronomyMath.julianDate(t)
            val jdTT = PlannerAstronomy.jdTTFromJdUT(jd)
            val lst = SkyAstronomyMath.lstDegrees(jd, lonDeg)
            val sun = SkyPlanetEngine.computeSun(t)
            val sunAlt = SkyAstronomyMath.equatorialToHorizontal(
                sun.raHoursDate, sun.decDegDate, latDeg, lst, false,
            ).altitudeDeg
            val moon = SkyPlanetEngine.computeMoon(t)
            val moonAltGeo = SkyAstronomyMath.equatorialToHorizontal(
                moon.raHoursDate, moon.decDegDate, latDeg, lst, false,
            ).altitudeDeg
            val moonAlt = SkyMathHelpers.applyLunarParallaxDeg(moonAltGeo, moon.distanceKm)

            if (sunAlt <= -18.0 && moonAlt <= 0.0) {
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
                    val p = SkyPlanetEngine.computePlanet(pid, jdTT)
                    val alt = SkyAstronomyMath.equatorialToHorizontal(
                        p.raHoursDate, p.decDegDate, latDeg, lst, true,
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
                SkyProjectionAndEvents.TonightPlanetSummary(
                    planetId = pid,
                    name = pid.englishName,
                    indianName = SkyIndianNames.planetNames[pid]?.primary,
                    bestTimeMillis = planetBestTime[idx],
                    maxAltitudeDeg = planetBestAlt[idx],
                    magnitude = planetBestMag[idx],
                )
            } else {
                null
            }
        }.sortedByDescending { it.maxAltitudeDeg }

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
                    SkyProjectionAndEvents.TonightTargetRow(
                        SkyTargetSearchAndPath.buildStarTarget(star, jdNow),
                        azAlt[1],
                        azAlt[0],
                    )
                } else {
                    null
                }
            }
            .sortedBy { it.target.magnitude ?: 99.0 }
            .take(8)
            .toList()

        val calNow = Calendar.getInstance(TimeZone.getDefault()).apply { timeInMillis = timeMillis }
        val activeShowers = catalog.meteorShowers.filter {
            it.isActiveOn(calNow.get(Calendar.MONTH) + 1, calNow.get(Calendar.DAY_OF_MONTH))
        }

        val goodTargets = mutableListOf<SkyProjectionAndEvents.TonightTargetRow>()
        SkyPlanetEngine.computeAllPlanets(timeMillis).forEach { p ->
            val h = SkyAstronomyMath.equatorialToHorizontal(p.raHoursDate, p.decDegDate, latDeg, lstNow, true)
            if (h.altitudeDeg >= 10.0 && p.magnitude <= 6.0) {
                goodTargets.add(
                    SkyProjectionAndEvents.TonightTargetRow(
                        SkyTargetSearchAndPath.buildPlanetTarget(p),
                        h.altitudeDeg,
                        h.azimuthDeg,
                    ),
                )
            }
        }
        catalog.dsos.forEach { dso ->
            if (dso.magnitude <= 6.5) {
                matNow.j2000ToAzAlt(dso.unitVec.x, dso.unitVec.y, dso.unitVec.z, true, azAlt)
                if (azAlt[1] >= 15.0) {
                    goodTargets.add(
                        SkyProjectionAndEvents.TonightTargetRow(
                            SkyTargetSearchAndPath.buildDsoTarget(dso, jdNow),
                            azAlt[1],
                            azAlt[0],
                        ),
                    )
                }
            }
        }
        goodTargets.sortByDescending { it.altitudeDeg }

        return SkyProjectionAndEvents.TonightSummary(
            twilight = twilight,
            moonState = moonState,
            moonRiseSet = moonRts,
            darkSkyWindow = SkyProjectionAndEvents.DarkSkyWindow(
                startMillis = bestDarkStart,
                endMillis = bestDarkEnd,
                durationMinutes = bestDarkSteps * 15,
            ),
            visiblePlanets = visiblePlanets,
            brightestStarsNow = brightestStarsNow,
            activeShowers = activeShowers,
            goodTargetsNow = goodTargets.take(12),
        )
    }

    fun scanUpcomingEvents(
        startTimeMillis: Long,
        catalog: SkyCatalog,
        daysAhead: Int,
    ): List<SkyProjectionAndEvents.UpcomingSkyEvent> {
        val events = ArrayList<SkyProjectionAndEvents.UpcomingSkyEvent>()
        val endTimeMillis = startTimeMillis + daysAhead * 86_400_000L

        scanMoonPhases(startTimeMillis, endTimeMillis, events)
        scanSeasons(startTimeMillis, endTimeMillis, events)
        scanMoonPlanetConjunctions(startTimeMillis, endTimeMillis, events)
        scanPlanetaryEvents(startTimeMillis, endTimeMillis, events)
        scanMeteorShowerPeaks(startTimeMillis, endTimeMillis, catalog, events)

        return events.sortedBy { it.timeMillis }
    }

    private fun scanMoonPhases(startMs: Long, endMs: Long, out: MutableList<SkyProjectionAndEvents.UpcomingSkyEvent>) {
        val targets = listOf(
            0.0 to "New Moon",
            0.25 to "First Quarter Moon",
            0.50 to "Full Moon",
            0.75 to "Last Quarter Moon",
        )
        val stepMs = 12 * 3_600_000L
        var t = startMs
        var prevPhase = moonElongationFraction(t)
        while (t < endMs) {
            val nextT = minOf(t + stepMs, endMs)
            val nextPhase = moonElongationFraction(nextT)
            for ((targetFrac, label) in targets) {
                if (crossedCircular(prevPhase, nextPhase, targetFrac)) {
                    val refined = bisectCircularCrossing(t, nextT, targetFrac) { moonElongationFraction(it) }
                    out.add(
                        SkyProjectionAndEvents.UpcomingSkyEvent(
                            timeMillis = refined,
                            type = SkyProjectionAndEvents.SkyEventType.MOON_PHASE,
                            title = label,
                            detail = when (targetFrac) {
                                0.0 -> "Darkest skies for deep-sky viewing"
                                0.5 -> "100% illuminated · rises near sunset"
                                else -> "50% illuminated · crisp lunar craters"
                            },
                            targetId = "moon",
                        ),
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

    private fun scanSeasons(startMs: Long, endMs: Long, out: MutableList<SkyProjectionAndEvents.UpcomingSkyEvent>) {
        val milestones = listOf(
            0.0 to "March Equinox",
            90.0 to "June Solstice",
            180.0 to "September Equinox",
            270.0 to "December Solstice",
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
                        SkyProjectionAndEvents.UpcomingSkyEvent(
                            timeMillis = refined,
                            type = SkyProjectionAndEvents.SkyEventType.SEASON,
                            title = name,
                            detail = "Sun reaches %.0f° ecliptic longitude".format(deg),
                            targetId = "sun",
                        ),
                    )
                }
            }
            prevLon = nextLon
            t = nextT
        }
    }

    private fun scanMoonPlanetConjunctions(
        startMs: Long,
        endMs: Long,
        out: MutableList<SkyProjectionAndEvents.UpcomingSkyEvent>,
    ) {
        val stepMs = 6 * 3_600_000L
        val brightPlanets = listOf(
            SkyPlanetEngine.PlanetId.VENUS,
            SkyPlanetEngine.PlanetId.MARS,
            SkyPlanetEngine.PlanetId.JUPITER,
            SkyPlanetEngine.PlanetId.SATURN,
            SkyPlanetEngine.PlanetId.MERCURY,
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
                            SkyProjectionAndEvents.UpcomingSkyEvent(
                                timeMillis = bestT,
                                type = SkyProjectionAndEvents.SkyEventType.CONJUNCTION,
                                title = "Moon near ${pid.englishName}",
                                detail = "Separation %.1f° (approx.)".format(minSep),
                                targetId = pid.key,
                                isApproximate = true,
                            ),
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
        val jdTT = PlannerAstronomy.jdTTFromJdUT(SkyAstronomyMath.julianDate(timeMillis))
        val m = SkyPlanetEngine.computeMoon(timeMillis)
        val p = SkyPlanetEngine.computePlanet(pid, jdTT)
        return SkyAstronomyMath.angularSeparationDeg(m.raHoursDate, m.decDegDate, p.raHoursDate, p.decDegDate)
    }

    private fun scanPlanetaryEvents(
        startMs: Long,
        endMs: Long,
        out: MutableList<SkyProjectionAndEvents.UpcomingSkyEvent>,
    ) {
        val stepMs = 24 * 3_600_000L
        val visiblePlanets = listOf(
            SkyPlanetEngine.PlanetId.MERCURY,
            SkyPlanetEngine.PlanetId.VENUS,
            SkyPlanetEngine.PlanetId.MARS,
            SkyPlanetEngine.PlanetId.JUPITER,
            SkyPlanetEngine.PlanetId.SATURN,
        )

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
                                SkyProjectionAndEvents.UpcomingSkyEvent(
                                    timeMillis = bestT,
                                    type = SkyProjectionAndEvents.SkyEventType.CONJUNCTION,
                                    title = "${p1.englishName} – ${p2.englishName} Conjunction",
                                    detail = "Close pass %.1f° apart (approx.)".format(minSep),
                                    targetId = p1.key,
                                    isApproximate = true,
                                ),
                            )
                        }
                    }
                    prevPrevSep = prevSep
                    prevSep = curSep
                    t = curT
                }
            }
        }

        for (pid in SkyPlanetEngine.PlanetId.entries) {
            var t = startMs
            var prevElong = SkyPlanetEngine.computePlanet(pid, PlannerAstronomy.jdTTFromJdUT(SkyAstronomyMath.julianDate(t))).elongationDeg
            var prevPrevElong = prevElong
            while (t + stepMs <= endMs) {
                val curT = t + stepMs
                val curState = SkyPlanetEngine.computePlanet(pid, PlannerAstronomy.jdTTFromJdUT(SkyAstronomyMath.julianDate(curT)))
                val curElong = curState.elongationDeg
                if (t > startMs && prevElong > prevPrevElong && prevElong >= curElong) {
                    if (pid.isInferior && prevElong >= 17.5) {
                        val state = SkyPlanetEngine.computePlanet(pid, PlannerAstronomy.jdTTFromJdUT(SkyAstronomyMath.julianDate(t)))
                        val side = if (state.signedElongationDeg >= 0.0) "East (Evening)" else "West (Morning)"
                        out.add(
                            SkyProjectionAndEvents.UpcomingSkyEvent(
                                timeMillis = t,
                                type = SkyProjectionAndEvents.SkyEventType.PLANET_HIGHLIGHT,
                                title = "${pid.englishName} Greatest Elongation",
                                detail = "%.1f° %s · best viewing".format(state.elongationDeg, side),
                                targetId = pid.key,
                                isApproximate = true,
                            ),
                        )
                    } else if (!pid.isInferior && prevElong >= 173.5) {
                        out.add(
                            SkyProjectionAndEvents.UpcomingSkyEvent(
                                timeMillis = t,
                                type = SkyProjectionAndEvents.SkyEventType.PLANET_HIGHLIGHT,
                                title = "${pid.englishName} at Opposition",
                                detail = "Brightest and visible all night (approx.)",
                                targetId = pid.key,
                                isApproximate = true,
                            ),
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
        val jdTT = PlannerAstronomy.jdTTFromJdUT(SkyAstronomyMath.julianDate(timeMillis))
        val s1 = SkyPlanetEngine.computePlanet(p1, jdTT)
        val s2 = SkyPlanetEngine.computePlanet(p2, jdTT)
        return SkyAstronomyMath.angularSeparationDeg(s1.raHoursDate, s1.decDegDate, s2.raHoursDate, s2.decDegDate)
    }

    private fun scanMeteorShowerPeaks(
        startMs: Long,
        endMs: Long,
        catalog: SkyCatalog,
        out: MutableList<SkyProjectionAndEvents.UpcomingSkyEvent>,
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
                        SkyProjectionAndEvents.UpcomingSkyEvent(
                            timeMillis = peakMs,
                            type = SkyProjectionAndEvents.SkyEventType.METEOR_PEAK,
                            title = "${sh.name} Peak (approx.)",
                            detail = "Up to ~${sh.zhr} meteors/hr under dark skies · ${sh.speedKms} km/s",
                            targetId = "meteor_${sh.id}",
                            isApproximate = true,
                        ),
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

    private fun bisectCircularCrossing(tLow: Long, tHigh: Long, target: Double, fn: (Long) -> Double): Long {
        var lo = tLow
        var hi = tHigh
        repeat(16) {
            val mid = lo + (hi - lo) / 2L
            if (circularSignedDiff(fn(mid), target) < 0.0) lo = mid else hi = mid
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
}
