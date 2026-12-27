package com.compass.app.utils

import androidx.compose.runtime.Immutable
import java.util.Calendar
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.tan

@Immutable
data class LocalDateTimeParts(
    val year: Int,
    val month1Based: Int,
    val day: Int,
    val hour: Int,
    val minute: Int,
    val weekdaySunday1: Int,
)

@Immutable
data class ZodiacPosition(
    val longitudeDeg: Double,
    val rashiIndex0To11: Int,
    val degreeInRashi: Int,
    val minuteInRashi: Int,
) {
    val tropicalSignName: String
        get() = BirthdaySkyEngine.TROPICAL_SIGN_NAMES_EN[rashiIndex0To11]

    val siderealRashiName: String
        get() = PanchangEngine.RASHI_NAMES_EN[rashiIndex0To11]

    fun formatDegMin(): String = String.format(Locale.US, "%d° %02d'", degreeInRashi, minuteInRashi)
}

@Immutable
data class BirthBodySummary(
    val key: String,
    val englishName: String,
    val sidereal: ZodiacPosition,
    val tropical: ZodiacPosition,
    val isRetrograde: Boolean,
    val isApproximate: Boolean,
)

@Immutable
data class VisibleNightPlanet(
    val planetId: SkyPlanetEngine.PlanetId,
    val bestTimeMillis: Long,
    val maxAltitudeDeg: Double,
    val bestAzimuthDeg: Double,
    val magnitude: Double,
    val isApproximate: Boolean,
)

enum class SkyHighlightType {
    FULL_MOON,
    NEW_MOON,
    MOON_PLANET_CONJUNCTION,
    PLANET_OPPOSITION,
    EQUINOX_SOLSTICE,
}

@Immutable
data class SkyHighlight(
    val type: SkyHighlightType,
    val planetName: String? = null,
    val separationDeg: Double? = null,
    val seasonIndex: Int? = null, // 0=March Equinox, 1=June Solstice, 2=Sept Equinox, 3=Dec Solstice
)

@Immutable
data class BirthdayDaySummary(
    val weekdaySunday1: Int,
    val moonPhaseName: String,
    val moonIlluminationPercent: Int,
    val lunarAgeDays: Double,
    val previousNewMoonMillis: Long,
    val nextNewMoonMillis: Long,
    val previousFullMoonMillis: Long,
    val nextFullMoonMillis: Long,
    val sunriseMillis: Long?,
    val sunsetMillis: Long?,
    val dayLengthMillis: Long?,
    val moonriseMillis: Long?,
    val moonsetMillis: Long?,
    val visibleNightPlanets: List<VisibleNightPlanet>,
    val highlights: List<SkyHighlight>,
)

@Immutable
data class BirthdayBirthSummary(
    val ayanamsaSystem: AyanamsaSystem,
    val ayanamsaDeg: Double,
    val tropicalAscendant: ZodiacPosition?,
    val siderealAscendant: ZodiacPosition?,
    val isAscendantUndefinedHighLat: Boolean,
    val tithiNumber1To30: Int,
    val paksha: Paksha,
    val tithiInPaksha1To15: Int,
    val nakshatraIndex1To27: Int,
    val nakshatraPada1To4: Int,
    val yogaIndex1To27: Int,
    val karanaPosition1To60: Int,
    val karanaTypeIndex0To10: Int,
    val hinduWeekdaySunday1: Int,
    val isBeforeSunrise: Boolean,
    val bodies: List<BirthBodySummary>,
    val hasApproximatePlanets: Boolean,
)

/**
 * Pure-Kotlin offline astronomy engine for "Sky on a Date" (Birthday Sky).
 *
 * Reuses:
 * - [PlannerAstronomy] (Meeus Ch. 25 Sun ~0.02°, Meeus Ch. 47 60-term Moon ~0.1°,
 *   Espenak & Meeus 1900–2150 Delta T, topocentric parallax, nutation, true obliquity).
 * - [SkyAstronomyMath] (IAU 1982 GMST/LST, precession, equatorial/horizontal transforms).
 * - [SkyPlanetEngine] (JPL Standish 1800–2050 orbital elements for Mercury–Neptune).
 * - [PanchangEngine] & [DishashoolEngine] (Ayanamsa, Tithi, Nakshatra, Yoga, Karana, Hindu weekday).
 *
 * Zero Android dependencies; fully unit-testable on JVM.
 */
object BirthdaySkyEngine {

    const val MIN_YEAR = 1900
    const val MAX_YEAR = 2100
    const val MIN_UTC_OFFSET_MINUTES = -12 * 60
    const val MAX_UTC_OFFSET_MINUTES = 14 * 60
    const val INDIA_UTC_OFFSET_MINUTES = 330 // +05:30 IST
    const val ASCENDANT_MAX_ABS_LAT_DEG = 66.0
    const val PLANET_ACCURATE_MIN_YEAR = 1900
    const val PLANET_ACCURATE_MAX_YEAR = 2050

    private const val DAY_MS = 86_400_000L
    private const val SYNODIC_MONTH_MS = 29.530588861 * 86_400_000.0
    private const val DEG_TO_RAD = PI / 180.0
    private const val RAD_TO_DEG = 180.0 / PI

    val TROPICAL_SIGN_NAMES_EN: List<String> = listOf(
        "Aries", "Taurus", "Gemini", "Cancer", "Leo", "Virgo",
        "Libra", "Scorpio", "Sagittarius", "Capricorn", "Aquarius", "Pisces",
    )

    val WEEKDAY_NAMES_EN: List<String> = listOf(
        "Sunday", "Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday",
    )

    val HINDU_WEEKDAY_NAMES_EN: List<String> = listOf(
        "Ravivara", "Somavara", "Mangalavara", "Budhavara", "Guruvara", "Shukravara", "Shanivara",
    )

    fun clampYear(year: Int): Int = year.coerceIn(MIN_YEAR, MAX_YEAR)

    fun clampUtcOffsetMinutes(offsetMinutes: Int): Int =
        offsetMinutes.coerceIn(MIN_UTC_OFFSET_MINUTES, MAX_UTC_OFFSET_MINUTES)

    fun isLeapYear(year: Int): Boolean =
        (year % 4 == 0 && year % 100 != 0) || (year % 400 == 0)

    fun daysInMonth(year: Int, month1Based: Int): Int = when (month1Based.coerceIn(1, 12)) {
        1, 3, 5, 7, 8, 10, 12 -> 31
        4, 6, 9, 11 -> 30
        2 -> if (isLeapYear(year)) 29 else 28
        else -> 30
    }

    /**
     * Proleptic Gregorian days since 1970-01-01 (Howard Hinnant algorithm).
     * Exact for all years 1900..2100 without platform Calendar/DST quirks.
     */
    fun daysFromCivil(year: Int, month1Based: Int, day: Int): Long {
        val y = if (month1Based <= 2) year - 1 else year
        val era = (if (y >= 0) y else y - 399) / 400
        val yoe = (y - era * 400).toLong()
        val m = month1Based.toLong()
        val doy = (153L * (m + (if (m > 2) -3L else 9L)) + 2L) / 5L + day - 1L
        val doe = yoe * 365L + yoe / 4L - yoe / 100L + doy
        return era.toLong() * 146_097L + doe - 719_468L
    }

    /**
     * Inverse of [daysFromCivil]: converts days since 1970-01-01 to (year, month1Based, day).
     */
    fun civilFromDays(epochDays: Long): Triple<Int, Int, Int> {
        val z = epochDays + 719_468L
        val era = (if (z >= 0) z else z - 146_096L) / 146_097L
        val doe = z - era * 146_097L
        val yoe = (doe - doe / 1460L + doe / 36_524L - doe / 146_096L) / 365L
        val y = yoe + era * 400L
        val doy = doe - (365L * yoe + yoe / 4L - yoe / 100L)
        val mp = (5L * doy + 2L) / 153L
        val d = doy - (153L * mp + 2L) / 5L + 1L
        val m = mp + (if (mp < 10L) 3L else -9L)
        val finalY = y + (if (m <= 2L) 1L else 0L)
        return Triple(finalY.toInt(), m.toInt(), d.toInt())
    }

    /**
     * Returns [Calendar.SUNDAY] (1) .. [Calendar.SATURDAY] (7) for the civil date.
     */
    fun weekdaySunday1(year: Int, month1Based: Int, day: Int): Int {
        val z = daysFromCivil(year, month1Based, day)
        // 1970-01-01 (z = 0) was Thursday (Calendar.THURSDAY = 5 -> 0-based index 4)
        val sun0 = (((z + 4L) % 7L) + 7L) % 7L
        return sun0.toInt() + 1
    }

    /**
     * Converts a local date and time with an explicit [utcOffsetMinutes] (e.g. +330 for IST)
     * into UTC epoch milliseconds: `UT = local - offset`.
     */
    fun localToUtcMillis(
        year: Int,
        month1Based: Int,
        day: Int,
        hour: Int,
        minute: Int,
        utcOffsetMinutes: Int,
    ): Long {
        val clampedYear = clampYear(year)
        val clampedMonth = month1Based.coerceIn(1, 12)
        val clampedDay = day.coerceIn(1, daysInMonth(clampedYear, clampedMonth))
        val clampedHour = hour.coerceIn(0, 23)
        val clampedMin = minute.coerceIn(0, 59)
        val clampedOffset = clampUtcOffsetMinutes(utcOffsetMinutes)

        val epochDays = daysFromCivil(clampedYear, clampedMonth, clampedDay)
        val localMinutesSinceEpoch = epochDays * 1440L + clampedHour * 60L + clampedMin
        val utcMinutes = localMinutesSinceEpoch - clampedOffset.toLong()
        return utcMinutes * 60_000L
    }

    /**
     * Inverse of [localToUtcMillis]: recovers local date/time fields at explicit [utcOffsetMinutes].
     */
    fun utcToLocalParts(
        utcMillis: Long,
        utcOffsetMinutes: Int,
    ): LocalDateTimeParts {
        val clampedOffset = clampUtcOffsetMinutes(utcOffsetMinutes)
        val localMillis = utcMillis + clampedOffset.toLong() * 60_000L
        val epochDays = Math.floorDiv(localMillis, DAY_MS)
        val millisInDay = Math.floorMod(localMillis, DAY_MS)
        val totalMinutes = (millisInDay / 60_000L).toInt()
        val hour = (totalMinutes / 60).coerceIn(0, 23)
        val minute = (totalMinutes % 60).coerceIn(0, 59)
        val (y, m, d) = civilFromDays(epochDays)
        val wd = weekdaySunday1(y, m, d)
        return LocalDateTimeParts(y, m, d, hour, minute, wd)
    }

    fun formatUtcOffset(offsetMinutes: Int): String {
        val clamped = clampUtcOffsetMinutes(offsetMinutes)
        val sign = if (clamped >= 0) "+" else "-"
        val absMin = abs(clamped)
        return String.format(Locale.US, "UTC%s%02d:%02d", sign, absMin / 60, absMin % 60)
    }

    /**
     * Parses a user-entered UTC offset string such as "+05:30", "-05:00", "+5.5", "05:30", or "+530".
     * Returns offset in minutes clamped to [-720, +840], or null if invalid.
     */
    fun parseUtcOffsetMinutes(raw: String): Int? {
        val trimmed = raw.trim().uppercase(Locale.US).removePrefix("UTC").removePrefix("GMT").trim()
        if (trimmed.isEmpty()) return null
        val sign = when {
            trimmed.startsWith("-") -> -1
            trimmed.startsWith("+") -> 1
            else -> 1
        }
        val body = trimmed.removePrefix("+").removePrefix("-").trim()
        if (body.isEmpty()) return null

        val minutes = if (':' in body) {
            val parts = body.split(':')
            if (parts.size != 2) return null
            val h = parts[0].toIntOrNull() ?: return null
            val m = parts[1].toIntOrNull() ?: return null
            if (h !in 0..14 || m !in 0..59) return null
            h * 60 + m
        } else if ('.' in body) {
            val hours = body.toDoubleOrNull() ?: return null
            if (!hours.isFinite() || abs(hours) > 14.0) return null
            (hours * 60.0).roundToInt()
        } else if (body.length in 3..4 && body.all { it.isDigit() }) {
            val h = body.dropLast(2).toIntOrNull() ?: return null
            val m = body.takeLast(2).toIntOrNull() ?: return null
            if (h !in 0..14 || m !in 0..59) return null
            h * 60 + m
        } else {
            val h = body.toIntOrNull() ?: return null
            if (h !in 0..14) return null
            h * 60
        }
        val signed = sign * minutes
        return if (signed in MIN_UTC_OFFSET_MINUTES..MAX_UTC_OFFSET_MINUTES) signed else null
    }

    /**
     * Heuristic geographic bounding check for India (used to default offset to +05:30
     * and show the pre-1947 / 1942-45 India historical time-zone advisory).
     */
    fun isLikelyIndiaLocation(latDeg: Double, lonDeg: Double): Boolean =
        latDeg in 6.5..37.5 && lonDeg in 68.0..97.5

    /**
     * Suggests a standard UTC offset in minutes for a location (IST +05:30 for India;
     * otherwise 15°-zone approximation rounded to nearest 30 minutes).
     */
    fun suggestUtcOffsetMinutes(latDeg: Double, lonDeg: Double, timeZoneId: String? = null): Int {
        if (timeZoneId == "Asia/Kolkata" || isLikelyIndiaLocation(latDeg, lonDeg)) {
            return INDIA_UTC_OFFSET_MINUTES
        }
        if (!timeZoneId.isNullOrBlank()) {
            val tz = java.util.TimeZone.getTimeZone(timeZoneId)
            if (tz.id == timeZoneId) {
                return clampUtcOffsetMinutes(tz.rawOffset / 60_000)
            }
        }
        val approxHalfHours = (lonDeg / 7.5).roundToInt()
        return clampUtcOffsetMinutes(approxHalfHours * 30)
    }

    /**
     * Computes the tropical Ascendant (Lagna) ecliptic longitude in degrees [0, 360) using:
     *
     * `ASC = atan2(cos(RAMC), -(sin(RAMC) * cos(epsilon) + tan(phi) * sin(epsilon)))`
     *
     * where `ramcDeg` is Local Sidereal Time in degrees, `trueObliquityDeg` is true obliquity,
     * and `latDeg` is observer geographic latitude.
     *
     * Returns `null` ("not defined") when `|latDeg| > 66.0°` (arctic/antarctic latitudes where
     * ecliptic points can become circumpolar and the ascendant flips or is undefined), safely
     * guarding `tan(phi)` away from `±90°`.
     */
    fun computeAscendantDeg(
        ramcDeg: Double,
        trueObliquityDeg: Double,
        latDeg: Double,
    ): Double? {
        if (!ramcDeg.isFinite() || !trueObliquityDeg.isFinite() || !latDeg.isFinite()) return null
        if (abs(latDeg) > ASCENDANT_MAX_ABS_LAT_DEG) return null

        val ramcRad = PlannerAstronomy.normalizeDegrees(ramcDeg) * DEG_TO_RAD
        val epsRad = trueObliquityDeg * DEG_TO_RAD
        val phiRad = latDeg * DEG_TO_RAD

        val y = cos(ramcRad)
        val x = -(sin(ramcRad) * cos(epsRad) + tan(phiRad) * sin(epsRad))
        if (!x.isFinite() || !y.isFinite() || (abs(x) < 1e-12 && abs(y) < 1e-12)) return null

        val ascDeg = atan2(y, x) * RAD_TO_DEG
        return PlannerAstronomy.normalizeDegrees(ascDeg)
    }

    fun tropicalToSiderealDeg(tropicalLonDeg: Double, ayanamsaDeg: Double): Double =
        PlannerAstronomy.normalizeDegrees(tropicalLonDeg - ayanamsaDeg)

    fun toZodiacPosition(longitudeDeg: Double): ZodiacPosition {
        val norm = PlannerAstronomy.normalizeDegrees(longitudeDeg)
        val rashiIdx = (floor(norm / 30.0).toInt()).coerceIn(0, 11)
        val within = norm - rashiIdx * 30.0
        var deg = floor(within).toInt()
        var min = ((within - deg) * 60.0).roundToInt()
        if (min >= 60) {
            min -= 60
            deg += 1
        }
        val finalRashi = if (deg >= 30) (rashiIdx + 1) % 12 else rashiIdx
        val finalDeg = if (deg >= 30) 0 else deg
        return ZodiacPosition(
            longitudeDeg = norm,
            rashiIndex0To11 = finalRashi,
            degreeInRashi = finalDeg,
            minuteInRashi = min.coerceIn(0, 59),
        )
    }

    /**
     * Converts equatorial coordinates of date (RA in hours, Dec in degrees) to tropical
     * ecliptic longitude of date in [0, 360).
     */
    fun equatorialToEclipticLongitudeDeg(
        raHours: Double,
        decDeg: Double,
        obliquityDeg: Double,
    ): Double {
        val ra = raHours * 15.0 * DEG_TO_RAD
        val dec = decDeg * DEG_TO_RAD
        val eps = obliquityDeg * DEG_TO_RAD
        val lonRad = atan2(sin(ra) * cos(eps) + tan(dec) * sin(eps), cos(ra))
        return PlannerAstronomy.normalizeDegrees(lonRad * RAD_TO_DEG)
    }

    /**
     * Computes a planet's apparent tropical ecliptic longitude of date at [jdTT].
     */
    fun planetTropicalLongitudeDeg(planetId: SkyPlanetEngine.PlanetId, jdTT: Double): Double {
        val state = SkyPlanetEngine.computePlanet(planetId, jdTT)
        val t = (jdTT - 2_451_545.0) / 36525.0
        val (deltaPsiDeg, deltaEpsDeg, trueObliquityDeg) = PlannerAstronomy.nutationAndObliquity(t)
        val meanObliquityDeg = trueObliquityDeg - deltaEpsDeg
        val meanOfDateLon = equatorialToEclipticLongitudeDeg(
            raHours = state.raHoursDate,
            decDeg = state.decDegDate,
            obliquityDeg = meanObliquityDeg,
        )
        return PlannerAstronomy.normalizeDegrees(meanOfDateLon + deltaPsiDeg)
    }

    /**
     * Returns true when the planet's geocentric tropical ecliptic longitude is decreasing
     * (apparent retrograde motion) across [jdTT - 0.5, jdTT + 0.5].
     */
    fun isPlanetRetrograde(planetId: SkyPlanetEngine.PlanetId, jdTT: Double): Boolean {
        val lonBefore = planetTropicalLongitudeDeg(planetId, jdTT - 0.5)
        val lonAfter = planetTropicalLongitudeDeg(planetId, jdTT + 0.5)
        val dailyMotionDeg = PlannerAstronomy.shortestSignedDeltaDeg(lonBefore, lonAfter)
        return dailyMotionDeg < 0.0
    }

    /**
     * Computes the full Day Summary card for the selected local date, moment, place, and offset.
     */
    fun computeDaySummary(
        utcMillis: Long,
        year: Int,
        month1Based: Int,
        day: Int,
        latDeg: Double,
        lonDeg: Double,
        utcOffsetMinutes: Int,
    ): BirthdayDaySummary {
        val dayStartUtc = localToUtcMillis(year, month1Based, day, 0, 0, utcOffsetMinutes)
        val dayEndUtc = dayStartUtc + DAY_MS
        val weekday = weekdaySunday1(year, month1Based, day)

        val moonAtMoment = PlannerAstronomy.bodyAzAlt(
            body = PlannerBody.MOON,
            timeMillis = utcMillis,
            latDeg = latDeg,
            lonDeg = lonDeg,
            elevationMeters = 0.0,
            applyRefraction = true,
        )
        val illumPercent = (moonAtMoment.illuminationFraction * 100.0).roundToInt().coerceIn(0, 100)

        // Previous & next New Moon and Full Moon bracketing utcMillis
        val (prevNew, nextNew) = findBracketingMoonPhase(utcMillis, targetElongationDeg = 0.0)
        val (prevFull, nextFull) = findBracketingMoonPhase(utcMillis, targetElongationDeg = 180.0)
        val lunarAgeDays = ((utcMillis - prevNew).toDouble() / DAY_MS.toDouble()).coerceIn(0.0, 29.9)

        // Sunrise & sunset on this local civil date
        val twilight = PlannerAstronomy.computeDayTwilightAndWindows(
            dayStartMillis = dayStartUtc,
            latDeg = latDeg,
            lonDeg = lonDeg,
            elevationMeters = 0.0,
        )
        val sunrise = twilight.sunriseMillis
        val sunset = twilight.sunsetMillis
        val dayLength = if (sunrise != null && sunset != null && sunset > sunrise) {
            sunset - sunrise
        } else {
            null
        }

        // Moonrise & moonset on this local civil date (topocentric altitude crossing -0.57° upper limb)
        val (moonrise, moonset) = computeMoonRiseSetForDay(dayStartUtc, dayEndUtc, latDeg, lonDeg)

        // Visible planets that night (from sunset to next sunrise, or 18:00..06:00 local in polar conditions)
        val nightStart = sunset ?: (dayStartUtc + 18L * 3_600_000L)
        val nextDayTwilight = PlannerAstronomy.computeDayTwilightAndWindows(
            dayStartMillis = dayEndUtc,
            latDeg = latDeg,
            lonDeg = lonDeg,
            elevationMeters = 0.0,
        )
        val nightEnd = nextDayTwilight.sunriseMillis?.takeIf { it > nightStart }
            ?: (dayStartUtc + 30L * 3_600_000L)
        val planetsApproximate = year !in PLANET_ACCURATE_MIN_YEAR..PLANET_ACCURATE_MAX_YEAR
        val visiblePlanets = computeVisibleNightPlanets(
            nightStartUtc = nightStart,
            nightEndUtc = nightEnd,
            latDeg = latDeg,
            lonDeg = lonDeg,
            isApproximate = planetsApproximate,
        )

        // Sky highlights — strictly computed from real astronomical events on that day
        val highlights = computeSkyHighlightsForDay(
            dayStartUtc = dayStartUtc,
            dayEndUtc = dayEndUtc,
            prevNew = prevNew,
            nextNew = nextNew,
            prevFull = prevFull,
            nextFull = nextFull,
        )

        return BirthdayDaySummary(
            weekdaySunday1 = weekday,
            moonPhaseName = moonAtMoment.phaseName,
            moonIlluminationPercent = illumPercent,
            lunarAgeDays = lunarAgeDays,
            previousNewMoonMillis = prevNew,
            nextNewMoonMillis = nextNew,
            previousFullMoonMillis = prevFull,
            nextFullMoonMillis = nextFull,
            sunriseMillis = sunrise,
            sunsetMillis = sunset,
            dayLengthMillis = dayLength,
            moonriseMillis = moonrise,
            moonsetMillis = moonset,
            visibleNightPlanets = visiblePlanets,
            highlights = highlights,
        )
    }

    /**
     * Computes Birth Summary (Janm Vivaran): Sidereal & Tropical positions of Sun, Moon,
     * 7 planets (with retrograde and approximate flags), Lagna (Ascendant), and Panchang
     * limbs (Tithi, Paksha, Nakshatra & Pada, Yoga, Karana, Hindu weekday).
     *
     * Note: Astronomical summary only — never produces predictions, doshas, dashas, or matching.
     */
    fun computeBirthSummary(
        utcMillis: Long,
        year: Int,
        month1Based: Int,
        day: Int,
        latDeg: Double,
        lonDeg: Double,
        utcOffsetMinutes: Int,
        ayanamsaSystem: AyanamsaSystem = AyanamsaSystem.LAHIRI,
    ): BirthdayBirthSummary {
        val jdUT = PlannerAstronomy.julianDateFromMillis(utcMillis)
        val jdTT = PlannerAstronomy.jdTTFromJdUT(jdUT)
        val t = (jdTT - 2_451_545.0) / 36525.0
        val (deltaPsiDeg, _, trueObliquityDeg) = PlannerAstronomy.nutationAndObliquity(t)
        val ayanamsa = PanchangEngine.ayanamsaDeg(jdTT, ayanamsaSystem)

        // Apparent Local Sidereal Time (RAMC) in degrees
        val gmstDeg = SkyAstronomyMath.gmstDegrees(jdUT)
        val gastDeg = PlannerAstronomy.normalizeDegrees(
            gmstDeg + deltaPsiDeg * cos(trueObliquityDeg * DEG_TO_RAD),
        )
        val ramcDeg = PlannerAstronomy.normalizeDegrees(gastDeg + lonDeg)

        val tropAscDeg = computeAscendantDeg(
            ramcDeg = ramcDeg,
            trueObliquityDeg = trueObliquityDeg,
            latDeg = latDeg,
        )
        val tropAsc = tropAscDeg?.let { toZodiacPosition(it) }
        val sidAsc = tropAscDeg?.let { toZodiacPosition(tropicalToSiderealDeg(it, ayanamsa)) }

        // Sun & Moon (Meeus Ch. 25 & Ch. 47)
        val sunTropLon = PlannerAstronomy.sunGeocentricEcliptic(jdTT).apparentLongitudeDeg
        val moonTropLon = PlannerAstronomy.moonGeocentricEcliptic(jdTT).apparentLongitudeDeg
        val sunSidLon = tropicalToSiderealDeg(sunTropLon, ayanamsa)
        val moonSidLon = tropicalToSiderealDeg(moonTropLon, ayanamsa)

        val planetsApproximate = year !in PLANET_ACCURATE_MIN_YEAR..PLANET_ACCURATE_MAX_YEAR
        val bodies = buildList {
            add(
                BirthBodySummary(
                    key = "sun",
                    englishName = "Sun",
                    sidereal = toZodiacPosition(sunSidLon),
                    tropical = toZodiacPosition(sunTropLon),
                    isRetrograde = false,
                    isApproximate = false,
                ),
            )
            add(
                BirthBodySummary(
                    key = "moon",
                    englishName = "Moon",
                    sidereal = toZodiacPosition(moonSidLon),
                    tropical = toZodiacPosition(moonTropLon),
                    isRetrograde = false,
                    isApproximate = false,
                ),
            )
            for (planet in SkyPlanetEngine.PlanetId.entries) {
                val pTrop = planetTropicalLongitudeDeg(planet, jdTT)
                val pSid = tropicalToSiderealDeg(pTrop, ayanamsa)
                val retro = isPlanetRetrograde(planet, jdTT)
                add(
                    BirthBodySummary(
                        key = planet.key,
                        englishName = planet.englishName,
                        sidereal = toZodiacPosition(pSid),
                        tropical = toZodiacPosition(pTrop),
                        isRetrograde = retro,
                        isApproximate = planetsApproximate,
                    ),
                )
            }
        }

        // Panchang limbs at exact birth moment
        val elongDeg = PlannerAstronomy.normalizeDegrees(moonTropLon - sunTropLon)
        val tithiNum = (floor(elongDeg / 12.0).toInt() + 1).coerceIn(1, 30)
        val paksha = if (tithiNum <= 15) Paksha.SHUKLA else Paksha.KRISHNA
        val tithiInPaksha = if (tithiNum <= 15) tithiNum else tithiNum - 15

        val nakshatraSpan = 360.0 / 27.0
        val padaSpan = 360.0 / 108.0
        val nakshatraIdx = (floor(moonSidLon / nakshatraSpan).toInt() + 1).coerceIn(1, 27)
        val padaIdx = ((floor(moonSidLon / padaSpan).toInt() % 4) + 1).coerceIn(1, 4)

        val yogaSum = PlannerAstronomy.normalizeDegrees(sunSidLon + moonSidLon)
        val yogaIdx = (floor(yogaSum / nakshatraSpan).toInt() + 1).coerceIn(1, 27)

        val karanaPos = (floor(elongDeg / 6.0).toInt() + 1).coerceIn(1, 60)
        val karanaType = PanchangEngine.karanaTypeIndexForPosition(karanaPos)

        // Hindu weekday changes at local sunrise
        val dayStartUtc = localToUtcMillis(year, month1Based, day, 0, 0, utcOffsetMinutes)
        val civilWd = weekdaySunday1(year, month1Based, day)
        val sunriseMillis = PlannerAstronomy.computeDayTwilightAndWindows(
            dayStartMillis = dayStartUtc,
            latDeg = latDeg,
            lonDeg = lonDeg,
            elevationMeters = 0.0,
        ).sunriseMillis
        val beforeSunrise = sunriseMillis != null && utcMillis < sunriseMillis
        val hinduWd = DishashoolEngine.hinduWeekdayAt(
            instantMillis = utcMillis,
            civilWeekdaySunday1 = civilWd,
            todaySunriseMillis = sunriseMillis,
        )

        return BirthdayBirthSummary(
            ayanamsaSystem = ayanamsaSystem,
            ayanamsaDeg = ayanamsa,
            tropicalAscendant = tropAsc,
            siderealAscendant = sidAsc,
            isAscendantUndefinedHighLat = tropAsc == null,
            tithiNumber1To30 = tithiNum,
            paksha = paksha,
            tithiInPaksha1To15 = tithiInPaksha,
            nakshatraIndex1To27 = nakshatraIdx,
            nakshatraPada1To4 = padaIdx,
            yogaIndex1To27 = yogaIdx,
            karanaPosition1To60 = karanaPos,
            karanaTypeIndex0To10 = karanaType,
            hinduWeekdaySunday1 = hinduWd,
            isBeforeSunrise = beforeSunrise,
            bodies = bodies,
            hasApproximatePlanets = planetsApproximate,
        )
    }

    private fun findBracketingMoonPhase(
        utcMillis: Long,
        targetElongationDeg: Double,
    ): Pair<Long, Long> {
        val nearest = PlannerAstronomy.findNearestMoonPhaseMillis(utcMillis, targetElongationDeg)
        val synodicLong = SYNODIC_MONTH_MS.toLong()
        return if (nearest <= utcMillis) {
            val next = PlannerAstronomy.findNearestMoonPhaseMillis(nearest + synodicLong, targetElongationDeg)
            nearest to next
        } else {
            val prev = PlannerAstronomy.findNearestMoonPhaseMillis(nearest - synodicLong, targetElongationDeg)
            prev to nearest
        }
    }

    private fun computeMoonRiseSetForDay(
        dayStartUtc: Long,
        dayEndUtc: Long,
        latDeg: Double,
        lonDeg: Double,
    ): Pair<Long?, Long?> {
        // Moon apparent upper-limb horizon threshold (~ -0.57° accounting for refraction 34' - 0, semi-diameter 15')
        // Using apparent altitude (with refraction) crossing -0.25° for Moon upper limb.
        val thresholdApparentDeg = -0.25
        val step = 10L * 60_000L
        var rise: Long? = null
        var set: Long? = null

        var prevT = dayStartUtc
        var prevAlt = PlannerAstronomy.bodyAzAlt(PlannerBody.MOON, prevT, latDeg, lonDeg, 0.0, true).altitudeDeg
        var t = prevT + step
        while (t <= dayEndUtc) {
            val alt = PlannerAstronomy.bodyAzAlt(PlannerBody.MOON, t, latDeg, lonDeg, 0.0, true).altitudeDeg
            if (rise == null && prevAlt < thresholdApparentDeg && alt >= thresholdApparentDeg) {
                rise = refineMoonCrossing(prevT, t, thresholdApparentDeg, rising = true, latDeg, lonDeg)
            } else if (set == null && prevAlt >= thresholdApparentDeg && alt < thresholdApparentDeg) {
                set = refineMoonCrossing(prevT, t, thresholdApparentDeg, rising = false, latDeg, lonDeg)
            }
            prevT = t
            prevAlt = alt
            t += step
        }
        return rise to set
    }

    private fun refineMoonCrossing(
        loInit: Long,
        hiInit: Long,
        thresholdDeg: Double,
        rising: Boolean,
        latDeg: Double,
        lonDeg: Double,
    ): Long {
        var lo = loInit
        var hi = hiInit
        while (hi - lo > 15_000L) {
            val mid = lo + (hi - lo) / 2L
            val alt = PlannerAstronomy.bodyAzAlt(PlannerBody.MOON, mid, latDeg, lonDeg, 0.0, true).altitudeDeg
            val onRightSide = if (rising) alt >= thresholdDeg else alt < thresholdDeg
            if (onRightSide) hi = mid else lo = mid
        }
        return lo + (hi - lo) / 2L
    }

    private fun computeVisibleNightPlanets(
        nightStartUtc: Long,
        nightEndUtc: Long,
        latDeg: Double,
        lonDeg: Double,
        isApproximate: Boolean,
    ): List<VisibleNightPlanet> {
        if (nightEndUtc <= nightStartUtc) return emptyList()
        val nakedEyeAndTelescope = listOf(
            SkyPlanetEngine.PlanetId.MERCURY,
            SkyPlanetEngine.PlanetId.VENUS,
            SkyPlanetEngine.PlanetId.MARS,
            SkyPlanetEngine.PlanetId.JUPITER,
            SkyPlanetEngine.PlanetId.SATURN,
        )
        val stepMs = 30L * 60_000L
        val bestAlt = DoubleArray(nakedEyeAndTelescope.size) { -90.0 }
        val bestAz = DoubleArray(nakedEyeAndTelescope.size)
        val bestTime = LongArray(nakedEyeAndTelescope.size)
        val bestMag = DoubleArray(nakedEyeAndTelescope.size) { 99.0 }

        var t = nightStartUtc
        while (t <= nightEndUtc) {
            val jdUT = PlannerAstronomy.julianDateFromMillis(t)
            val jdTT = PlannerAstronomy.jdTTFromJdUT(jdUT)
            val lst = SkyAstronomyMath.lstDegrees(jdUT, lonDeg)
            for (idx in nakedEyeAndTelescope.indices) {
                val p = SkyPlanetEngine.computePlanet(nakedEyeAndTelescope[idx], jdTT)
                val hor = SkyAstronomyMath.equatorialToHorizontal(
                    raHours = p.raHoursDate,
                    decDeg = p.decDegDate,
                    latDeg = latDeg,
                    lstDeg = lst,
                    applyRefraction = true,
                )
                if (hor.altitudeDeg > bestAlt[idx]) {
                    bestAlt[idx] = hor.altitudeDeg
                    bestAz[idx] = hor.azimuthDeg
                    bestTime[idx] = t
                    bestMag[idx] = p.magnitude
                }
            }
            t += stepMs
        }

        val visible = mutableListOf<VisibleNightPlanet>()
        for (idx in nakedEyeAndTelescope.indices) {
            if (bestAlt[idx] >= 5.0) {
                visible.add(
                    VisibleNightPlanet(
                        planetId = nakedEyeAndTelescope[idx],
                        bestTimeMillis = bestTime[idx],
                        maxAltitudeDeg = bestAlt[idx],
                        bestAzimuthDeg = bestAz[idx],
                        magnitude = bestMag[idx],
                        isApproximate = isApproximate,
                    ),
                )
            }
        }
        return visible.sortedBy { it.magnitude }
    }

    private fun computeSkyHighlightsForDay(
        dayStartUtc: Long,
        dayEndUtc: Long,
        prevNew: Long,
        nextNew: Long,
        prevFull: Long,
        nextFull: Long,
    ): List<SkyHighlight> {
        val out = mutableListOf<SkyHighlight>()

        if (prevFull in dayStartUtc..<dayEndUtc || nextFull in dayStartUtc..<dayEndUtc) {
            out.add(SkyHighlight(type = SkyHighlightType.FULL_MOON))
        }
        if (prevNew in dayStartUtc..<dayEndUtc || nextNew in dayStartUtc..<dayEndUtc) {
            out.add(SkyHighlight(type = SkyHighlightType.NEW_MOON))
        }

        // Equinox or Solstice check (Sun crosses 0°, 90°, 180°, or 270° within [dayStartUtc, dayEndUtc])
        val jdStartTT = PlannerAstronomy.jdTTFromJdUT(PlannerAstronomy.julianDateFromMillis(dayStartUtc))
        val jdEndTT = PlannerAstronomy.jdTTFromJdUT(PlannerAstronomy.julianDateFromMillis(dayEndUtc))
        val sunLonStart = PlannerAstronomy.sunGeocentricEcliptic(jdStartTT).apparentLongitudeDeg
        val sunLonEnd = PlannerAstronomy.sunGeocentricEcliptic(jdEndTT).apparentLongitudeDeg
        val seasonTargets = doubleArrayOf(0.0, 90.0, 180.0, 270.0)
        for (sIdx in seasonTargets.indices) {
            val target = seasonTargets[sIdx]
            val dStart = PlannerAstronomy.shortestSignedDeltaDeg(target, sunLonStart)
            val dEnd = PlannerAstronomy.shortestSignedDeltaDeg(target, sunLonEnd)
            if (dStart <= 0.0 && dEnd >= 0.0 && abs(dEnd - dStart) < 5.0) {
                out.add(SkyHighlight(type = SkyHighlightType.EQUINOX_SOLSTICE, seasonIndex = sIdx))
            }
        }

        // Outer planets near opposition (within 1° of 180° ecliptic longitude from Sun, or >= 175° 3D elongation)
        val jdMidTT = PlannerAstronomy.jdTTFromJdUT(PlannerAstronomy.julianDateFromMillis(dayStartUtc + DAY_MS / 2L))
        val sunLonMid = PlannerAstronomy.sunGeocentricEcliptic(jdMidTT).apparentLongitudeDeg
        for (planet in SkyPlanetEngine.PlanetId.entries) {
            if (!planet.isInferior) {
                val state = SkyPlanetEngine.computePlanet(planet, jdMidTT)
                val planetLon = planetTropicalLongitudeDeg(planet, jdMidTT)
                val oppDelta = abs(PlannerAstronomy.shortestSignedDeltaDeg(PlannerAstronomy.normalizeDegrees(sunLonMid + 180.0), planetLon))
                if (oppDelta <= 1.0 || state.elongationDeg >= 175.0) {
                    out.add(
                        SkyHighlight(
                            type = SkyHighlightType.PLANET_OPPOSITION,
                            planetName = planet.englishName,
                        ),
                    )
                }
            }
        }

        // Moon-planet conjunction within 3.0° across the day (2-hour scan, geocentric equatorial coordinates)
        val bestConjunctionSep = HashMap<SkyPlanetEngine.PlanetId, Double>()
        var t = dayStartUtc
        while (t <= dayEndUtc) {
            val jdTT = PlannerAstronomy.jdTTFromJdUT(PlannerAstronomy.julianDateFromMillis(t))
            val moonEcl = PlannerAstronomy.moonGeocentricEcliptic(jdTT)
            if (!moonEcl.apparentLongitudeDeg.isFinite()) break
            val (moonRaDeg, moonDecDeg) = PlannerAstronomy.eclipticToEquatorialDeg(
                lonDeg = moonEcl.apparentLongitudeDeg,
                latDeg = moonEcl.latitudeDeg,
                obliquityDeg = moonEcl.trueObliquityDeg,
            )
            for (planet in SkyPlanetEngine.PlanetId.entries) {
                val p = SkyPlanetEngine.computePlanet(planet, jdTT)
                val sep = PlannerAstronomy.angularSeparationDeg(
                    az1Deg = moonRaDeg,
                    alt1Deg = moonDecDeg,
                    az2Deg = p.raHoursDate * 15.0,
                    alt2Deg = p.decDegDate,
                )
                if (sep <= 3.0) {
                    val prev = bestConjunctionSep[planet]
                    if (prev == null || sep < prev) {
                        bestConjunctionSep[planet] = sep
                    }
                }
            }
            t += 2L * 3_600_000L
        }
        bestConjunctionSep.entries
            .sortedBy { it.value }
            .forEach { (planet, sep) ->
                out.add(
                    SkyHighlight(
                        type = SkyHighlightType.MOON_PLANET_CONJUNCTION,
                        planetName = planet.englishName,
                        separationDeg = sep,
                    ),
                )
            }

        return out
    }
}
