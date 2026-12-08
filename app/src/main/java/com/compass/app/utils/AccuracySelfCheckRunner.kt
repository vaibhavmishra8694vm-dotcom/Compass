package com.compass.app.utils

import com.compass.app.sensors.LevelMath
import com.compass.app.sensors.SensorAccuracy
import com.compass.app.sensors.estimateHeadingUncertaintyDeg
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone
import kotlin.math.abs

data class SelfCheckItem(
    val id: String,
    val title: String,
    val passed: Boolean,
    val detail: String,
    val durationMs: Long,
)

data class SelfCheckReport(
    val items: List<SelfCheckItem>,
    val totalDurationMs: Long,
) {
    val passedCount: Int get() = items.count { it.passed }
    val totalCount: Int get() = items.size
    val allPassed: Boolean get() = items.isNotEmpty() && items.all { it.passed }
}

/**
 * Fast (<500 ms), 100% offline, deterministic math verification suite runnable both from unit
 * tests and from Settings > About > Self-check. Uses zero network and zero hardware sensors.
 */
object AccuracySelfCheckRunner {

    fun runAll(): SelfCheckReport {
        val totalStartNs = System.nanoTime()
        val results = listOf(
            runCheck("wgs84_geodesy", "WGS-84 Vincenty Geodesy") { checkWgs84Geodesy() },
            runCheck("jd_gmst", "Julian Day & GMST (Meeus Ch. 7 & 12)") { checkJulianDayAndGmst() },
            runCheck("sun_seasons", "Sun Apparent Longitude (2024 Seasons)") { checkSunSeasons() },
            runCheck("moon_phases", "Moon 60-Term & Topocentric Parallax") { checkMoonAndParallax() },
            runCheck("coord_roundtrip", "Coordinate Transform Round-Trips") { checkCoordinateRoundTrips() },
            runCheck("sunrise_sunset", "Sunrise & Sunset Solver Convergence") { checkSunriseSunset() },
            runCheck("panchang_rules", "Panchang Amanta/Purnimanta & 60 Karanas") { checkPanchangRules() },
            runCheck("prayer_order", "Prayer Times Ordering & Asr Schools") { checkPrayerTimes() },
            runCheck("edge_cases", "Poles, Date Line & High-Latitude Guards") { checkEdgeCases() },
            runCheck("sensor_math", "Level 2-Pos Calibration & Uncertainty Floor") { checkSensorMath() },
        )
        val totalMs = ((System.nanoTime() - totalStartNs) / 1_000_000L).coerceAtLeast(1L)
        return SelfCheckReport(items = results, totalDurationMs = totalMs)
    }

    private inline fun runCheck(
        id: String,
        title: String,
        block: () -> Pair<Boolean, String>,
    ): SelfCheckItem {
        val startNs = System.nanoTime()
        val (passed, detail) = runCatching { block() }.getOrElse { err ->
            false to "Exception: ${err.message ?: err.javaClass.simpleName}"
        }
        val elapsedMs = ((System.nanoTime() - startNs) / 1_000_000L).coerceAtLeast(0L)
        return SelfCheckItem(
            id = id,
            title = title,
            passed = passed,
            detail = detail,
            durationMs = elapsedMs,
        )
    }

    private fun checkWgs84Geodesy(): Pair<Boolean, String> {
        // Source: WGS-84 definition (a = 6,378,137.0 m): 1° along equator = a * pi / 180 = 111,319.49079 m
        val eqDeg = GeoUtils.distanceMeters(0.0, 0.0, 0.0, 1.0)
        val eqErrPct = abs(eqDeg - 111_319.49079) / 111_319.49079 * 100.0
        // Source: Karney / WGS-84 exact quarter-meridian (0°..90°) = 10,001,965.729 m
        val qMeridian = GeoUtils.distanceMeters(0.0, 0.0, 90.0, 0.0)
        val merErrPct = abs(qMeridian - 10_001_965.729) / 10_001_965.729 * 100.0
        // Direct -> Inverse round-trip
        val dest = GeoUtils.destinationPoint(25.3176, 82.9739, 137.5, 250_000.0)
        val inv = GeoUtils.vincentyInverse(25.3176, 82.9739, dest.first, dest.second)
        val rtErrMeters = abs(inv.distanceMeters - 250_000.0)
        val ok = eqErrPct < 0.001 && merErrPct < 0.001 && rtErrMeters < 0.05
        return ok to String.format(
            Locale.US,
            "Eq err %.5f%%, meridian err %.5f%%, round-trip %.3f m",
            eqErrPct,
            merErrPct,
            rtErrMeters,
        )
    }

    private fun checkJulianDayAndGmst(): Pair<Boolean, String> {
        // Source: Meeus Ch. 7: 2000-01-01 12:00 UTC = JD 2451545.0
        val jdJ2000 = PlannerAstronomy.julianDateFromMillis(946_728_000_000L)
        val j2000Err = abs(jdJ2000 - 2_451_545.0)
        // Source: Meeus Ch. 12 Example 12.a: 1987-04-10 0h UT (JD 2446895.5) -> GMST = 13h 10m 46.3668s = 197.693195°
        val jd1987 = 2_446_895.5
        val gmst = SkyAstronomyMath.gmstDegrees(jd1987)
        val gmstErr = abs(gmst - 197.693195)
        val ok = j2000Err < 1e-9 && gmstErr < 0.002
        return ok to String.format(Locale.US, "J2000 err %.1e d, GMST err %.5f°", j2000Err, gmstErr)
    }

    private fun checkSunSeasons(): Pair<Boolean, String> {
        // Source: USNO / Astronomical Almanac 2024: Vernal Equinox 2024-03-20 03:06 UTC, June Solstice 2024-06-20 20:51 UTC
        val eqMillis = utcMillis(2024, 3, 20, 3, 6)
        val solMillis = utcMillis(2024, 6, 20, 20, 51)
        val jdEqTT = PlannerAstronomy.jdTTFromJdUT(PlannerAstronomy.julianDateFromMillis(eqMillis))
        val jdSolTT = PlannerAstronomy.jdTTFromJdUT(PlannerAstronomy.julianDateFromMillis(solMillis))
        val lonEq = PlannerAstronomy.sunGeocentricEcliptic(jdEqTT).apparentLongitudeDeg
        val lonSol = PlannerAstronomy.sunGeocentricEcliptic(jdSolTT).apparentLongitudeDeg
        val eqErr = abs(angularDeltaDeg(lonEq, 0.0))
        val solErr = abs(angularDeltaDeg(lonSol, 90.0))
        val ok = eqErr < 0.03 && solErr < 0.03
        return ok to String.format(Locale.US, "Equinox err %.4f°, Solstice err %.4f°", eqErr, solErr)
    }

    private fun checkMoonAndParallax(): Pair<Boolean, String> {
        // Source: USNO / NASA 2024: New Moon 2024-04-08 18:21 UTC (elongation ~0°), Full Moon 2024-04-23 23:49 UTC (~180°)
        val newMoonMs = utcMillis(2024, 4, 8, 18, 21)
        val fullMoonMs = utcMillis(2024, 4, 23, 23, 49)
        val jdNewTT = PlannerAstronomy.jdTTFromJdUT(PlannerAstronomy.julianDateFromMillis(newMoonMs))
        val jdFullTT = PlannerAstronomy.jdTTFromJdUT(PlannerAstronomy.julianDateFromMillis(fullMoonMs))
        val elongNew = abs(
            angularDeltaDeg(
                PlannerAstronomy.moonGeocentricEcliptic(jdNewTT).apparentLongitudeDeg,
                PlannerAstronomy.sunGeocentricEcliptic(jdNewTT).apparentLongitudeDeg,
            ),
        )
        val elongFull = abs(
            angularDeltaDeg(
                PlannerAstronomy.moonGeocentricEcliptic(jdFullTT).apparentLongitudeDeg -
                    PlannerAstronomy.sunGeocentricEcliptic(jdFullTT).apparentLongitudeDeg,
                180.0,
            ),
        )
        val topo = PlannerAstronomy.bodyAzAlt(
            body = PlannerBody.MOON,
            timeMillis = fullMoonMs,
            latDeg = 25.3176,
            lonDeg = 82.9739,
            elevationMeters = 80.0,
            applyRefraction = false,
        )
        val ok = elongNew < 0.15 &&
            elongFull < 0.15 &&
            topo.altitudeDeg.isFinite() &&
            topo.distanceKm in 350_000.0..410_000.0
        return ok to String.format(
            Locale.US,
            "New err %.3f°, Full err %.3f°, d=%.0f km",
            elongNew,
            elongFull,
            topo.distanceKm,
        )
    }

    private fun checkCoordinateRoundTrips(): Pair<Boolean, String> {
        val jdUT = 2_460_389.5
        val lstDeg = SkyAstronomyMath.lstDegrees(jdUT, 82.9739)
        val ra0Hours = 9.49
        val dec0Deg = 23.75
        val hor = SkyAstronomyMath.equatorialToHorizontal(
            raHours = ra0Hours,
            decDeg = dec0Deg,
            latDeg = 25.3176,
            lstDeg = lstDeg,
            applyRefraction = false,
        )
        val eqBack = SkyAstronomyMath.horizontalToEquatorial(
            azDeg = hor.azimuthDeg,
            altDeg = hor.altitudeDeg,
            latDeg = 25.3176,
            lstDeg = lstDeg,
            removeRefraction = false,
        )
        val eqHorErr = maxOf(
            abs(angularDeltaDeg(eqBack.raHours * 15.0, ra0Hours * 15.0)),
            abs(eqBack.decDeg - dec0Deg),
        )

        val (raE, decE) = PlannerAstronomy.eclipticToEquatorialDeg(
            lonDeg = 213.4,
            latDeg = -4.2,
            obliquityDeg = 23.439,
        )
        val (lonE, latE) = PlannerAstronomy.equatorialToEclipticDeg(
            raDeg = raE,
            decDeg = decE,
            obliquityDeg = 23.439,
        )
        val eclErr = maxOf(abs(angularDeltaDeg(lonE, 213.4)), abs(latE - (-4.2)))

        val ok = eqHorErr < 1e-4 && eclErr < 1e-6
        return ok to String.format(Locale.US, "Eq↔Hor %.2e°, Ecl↔Eq %.2e°", eqHorErr, eclErr)
    }

    private fun checkSunriseSunset(): Pair<Boolean, String> {
        // Equator on 2024-03-20 (Vernal Equinox): sunrise az ~90°, sunset az ~270°, true alt at rise/set ~ -0.833°
        val noonUtc = utcMillis(2024, 3, 20, 12, 0)
        val times = PlannerAstronomy.computeDayTwilightAndWindows(
            dayStartMillis = utcMillis(2024, 3, 20, 0, 0),
            latDeg = 0.0,
            lonDeg = 0.0,
        )
        val rise = times.sunriseMillis
        val set = times.sunsetMillis
        if (rise == null || set == null) return false to "Missing sunrise/sunset at equator equinox"
        val risePos = PlannerAstronomy.bodyAzAlt(PlannerBody.SUN, rise, 0.0, 0.0, applyRefraction = false)
        val setPos = PlannerAstronomy.bodyAzAlt(PlannerBody.SUN, set, 0.0, 0.0, applyRefraction = false)
        val altErr = maxOf(abs(risePos.trueAltitudeDeg - (-0.833)), abs(setPos.trueAltitudeDeg - (-0.833)))
        val azErr = maxOf(abs(risePos.azimuthDeg - 90.0), abs(setPos.azimuthDeg - 270.0))
        val ok = altErr < 0.02 && azErr < 0.6 && noonUtc in rise..set
        return ok to String.format(Locale.US, "Alt err %.4f°, Az err %.2f°", altErr, azErr)
    }

    private fun checkPanchangRules(): Pair<Boolean, String> {
        val tz = TimeZone.getTimeZone("Asia/Kolkata")
        // Krishna paksha (2024-03-30, tithi 20): Purnimanta leads Amanta by +1 lunar month
        val refMs = localMillis(2024, 3, 30, 6, 0, tz)
        val amantaK = PanchangEngine.computeHinduMonthAndYear(
            referenceMillis = refMs,
            localYear = 2024,
            udayaTithiNumber = 20,
            monthSystem = HinduMonthSystem.AMANTA,
            yearSystem = HinduYearSystem.CHAITRADI,
            latDeg = 25.3176,
            lonDeg = 82.9739,
            timeZone = tz,
        )
        val purnimantaK = PanchangEngine.computeHinduMonthAndYear(
            referenceMillis = refMs,
            localYear = 2024,
            udayaTithiNumber = 20,
            monthSystem = HinduMonthSystem.PURNIMANTA,
            yearSystem = HinduYearSystem.CHAITRADI,
            latDeg = 25.3176,
            lonDeg = 82.9739,
            timeZone = tz,
        )
        val aIdx = amantaK.monthIndex
        val pIdx = purnimantaK.monthIndex
        val monthDiffOk = aIdx != null && pIdx != null && ((pIdx - aIdx + 12) % 12 == 1)

        // 60 Karanas (1-indexed 1..60): 1 -> Kimstughna(7), 2..57 -> 7 movable repeat 8x (0..6), 58..60 -> fixed (8, 9, 10)
        val karanaOk = PanchangEngine.karanaTypeIndexForPosition(1) == 7 &&
            PanchangEngine.karanaTypeIndexForPosition(2) == 0 &&
            PanchangEngine.karanaTypeIndexForPosition(57) == 6 &&
            PanchangEngine.karanaTypeIndexForPosition(58) == 8 &&
            PanchangEngine.karanaTypeIndexForPosition(59) == 9 &&
            PanchangEngine.karanaTypeIndexForPosition(60) == 10
        val ok = monthDiffOk && karanaOk
        return ok to "Amanta/Purnimanta Δ=+1 month, 60-Karana cycle verified"
    }

    private fun checkPrayerTimes(): Pair<Boolean, String> {
        val tz = TimeZone.getTimeZone("Asia/Kolkata")
        val shafi = PrayerTimesEngine.computeDailyPrayerTimes(
            year = 2024,
            month1Based = 3,
            day = 20,
            latDeg = 25.3176,
            lonDeg = 82.9739,
            method = PrayerCalculationMethod.KARACHI,
            asrSchool = AsrJuristicSchool.SHAFI,
            timeZone = tz,
        )
        val hanafi = PrayerTimesEngine.computeDailyPrayerTimes(
            year = 2024,
            month1Based = 3,
            day = 20,
            latDeg = 25.3176,
            lonDeg = 82.9739,
            method = PrayerCalculationMethod.KARACHI,
            asrSchool = AsrJuristicSchool.HANAFI,
            timeZone = tz,
        )
        val fajr = shafi.fajrMillis ?: return false to "Missing Fajr"
        val sunrise = shafi.sunriseMillis ?: return false to "Missing Sunrise"
        val dhuhr = shafi.dhuhrMillis ?: return false to "Missing Dhuhr"
        val asrS = shafi.asrMillis ?: return false to "Missing Shafi Asr"
        val asrH = hanafi.asrMillis ?: return false to "Missing Hanafi Asr"
        val maghrib = shafi.maghribMillis ?: return false to "Missing Maghrib"
        val isha = shafi.ishaMillis ?: return false to "Missing Isha"

        val orderOk = fajr < sunrise && sunrise < dhuhr && dhuhr < asrS && asrS < maghrib && maghrib < isha
        val asrGapMin = (asrH - asrS) / 60_000L
        val ok = orderOk && asrGapMin in 30L..90L
        return ok to "Chronological order OK; Hanafi Asr +$asrGapMin min vs Shafi"
    }

    private fun checkEdgeCases(): Pair<Boolean, String> {
        // Arctic midnight sun (Svalbard 78.22°N, June 21), antipodal geodesy, Date Line, & >66° Lagna guard
        val svalbard = PlannerAstronomy.computeDayTwilightAndWindows(
            dayStartMillis = utcMillis(2024, 6, 21, 0, 0),
            latDeg = 78.22,
            lonDeg = 15.65,
        )
        val antipodal = GeoUtils.vincentyInverse(0.0, 0.0, 0.0, 180.0)
        val dateLine = GeoUtils.distanceMeters(0.0, 179.5, 0.0, -179.5)
        val highLatLagna = BirthdaySkyEngine.computeAscendantDeg(
            ramcDeg = 120.0,
            trueObliquityDeg = 23.439,
            latDeg = 70.0,
        )
        val ok = svalbard.sunriseMillis == null &&
            svalbard.sunsetMillis == null &&
            antipodal.distanceMeters.isFinite() &&
            antipodal.distanceMeters > 19_900_000.0 &&
            abs(dateLine - 111_319.49) < 2.0 &&
            highLatLagna == null
        return ok to "Polar day, antipodes, Date Line & >66° Lagna guards OK"
    }

    private fun checkSensorMath(): Pair<Boolean, String> {
        // Table tilted (+2.4°, -1.8°) with sensor bias (+0.7°, -0.5°):
        // Pos 1 = (+3.1°, -2.3°), Pos 2 (180° rotated) = (-1.7°, +1.3°) -> bias = (+0.7°, -0.5°)
        val (bp, br) = LevelMath.computeTwoPositionBias(3.1f, -2.3f, -1.7f, 1.3f)
        val biasErr = maxOf(abs(bp - 0.7f), abs(br - (-0.5f)))
        val uncHigh = estimateHeadingUncertaintyDeg(SensorAccuracy.HIGH, false, 45f, 0f)
        val uncInterf = estimateHeadingUncertaintyDeg(SensorAccuracy.LOW, true, 90f, 3f)
        val ok = biasErr < 1e-4f && uncHigh >= 2 && uncInterf > uncHigh
        return ok to String.format(
            Locale.US,
            "2-pos bias err %.4f°; heading ±%d°..±%d°",
            biasErr,
            uncHigh,
            uncInterf,
        )
    }

    private fun utcMillis(year: Int, month: Int, day: Int, hour: Int, minute: Int): Long {
        val cal = Calendar.getInstance(TimeZone.getTimeZone("UTC"))
        cal.clear()
        cal.set(year, month - 1, day, hour, minute, 0)
        return cal.timeInMillis
    }

    private fun localMillis(year: Int, month: Int, day: Int, hour: Int, minute: Int, tz: TimeZone): Long {
        val cal = Calendar.getInstance(tz)
        cal.clear()
        cal.set(year, month - 1, day, hour, minute, 0)
        return cal.timeInMillis
    }

    private fun angularDeltaDeg(a: Double, b: Double): Double {
        var d = ((a - b) % 360.0 + 360.0) % 360.0
        if (d > 180.0) d -= 360.0
        return d
    }
}
