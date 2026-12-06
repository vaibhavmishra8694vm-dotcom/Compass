package com.example.utils

import androidx.compose.runtime.Immutable
import java.util.Calendar
import java.util.TimeZone
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.sqrt

enum class AyanamsaSystem {
    LAHIRI,
    RAMAN,
    KP,
    TRUE_CHITRA,
}

enum class HinduMonthSystem {
    AMANTA,
    PURNIMANTA,
}

enum class HinduYearSystem {
    CHAITRADI,
    KARTIKADI_GUJARATI,
}

enum class PanchangNamesLanguage {
    ENGLISH,
    DEVANAGARI,
    BOTH,
}

enum class Paksha {
    SHUKLA,
    KRISHNA,
}

enum class ChoghadiyaType(val quality: ChoghadiyaQuality) {
    AMRIT(ChoghadiyaQuality.GOOD),
    SHUBH(ChoghadiyaQuality.GOOD),
    LABH(ChoghadiyaQuality.GOOD),
    CHAR(ChoghadiyaQuality.NEUTRAL),
    UDVEG(ChoghadiyaQuality.AVOID),
    ROG(ChoghadiyaQuality.AVOID),
    KAAL(ChoghadiyaQuality.AVOID),
}

enum class ChoghadiyaQuality {
    GOOD,
    NEUTRAL,
    AVOID,
}

@Immutable
data class PanchangSpan(
    val index: Int, // 1-based for tithi/nakshatra/yoga/karana position
    val extraIndex: Int = 0, // e.g., pada (1..4) or karana type (0..10)
    val startMillis: Long,
    val endMillis: Long,
)

@Immutable
data class TimePeriod(
    val startMillis: Long,
    val endMillis: Long,
) {
    fun contains(timeMillis: Long): Boolean = timeMillis in startMillis..<endMillis
}

@Immutable
data class ChoghadiyaSlot(
    val type: ChoghadiyaType,
    val isDaytime: Boolean,
    val indexInHalf: Int, // 0..7
    val startMillis: Long,
    val endMillis: Long,
) {
    fun contains(timeMillis: Long): Boolean = timeMillis in startMillis..<endMillis
}

@Immutable
data class MuhuratSummary(
    val weekdaySunday1: Int, // Calendar.SUNDAY=1 .. Calendar.SATURDAY=7
    val sunriseMillis: Long?,
    val sunsetMillis: Long?,
    val nextSunriseMillis: Long?,
    val isPolarCondition: Boolean,
    val rahuKaal: TimePeriod?,
    val yamaganda: TimePeriod?,
    val gulikaKaal: TimePeriod?,
    val abhijitMuhurat: TimePeriod?,
    val isAbhijitWednesdayCaution: Boolean,
    val brahmaMuhurta: TimePeriod?,
    val dayChoghadiyas: List<ChoghadiyaSlot>,
    val nightChoghadiyas: List<ChoghadiyaSlot>,
)

@Immutable
data class SankrantiEvent(
    val rashiIndex: Int, // 0..11 (Mesha..Meena)
    val timeMillis: Long,
)

@Immutable
data class HinduCalendarDate(
    val monthIndex: Int, // 0=Chaitra .. 11=Phalguna
    val isAdhika: Boolean,
    val paksha: Paksha,
    val tithiInPaksha: Int, // 1..15
    val vikramSamvat: Int,
    val shakaYear: Int,
)

@Immutable
data class DailyPanchang(
    val localYear: Int,
    val localMonth1Based: Int,
    val localDay: Int,
    val weekdaySunday1: Int,
    val sunriseMillis: Long?,
    val sunsetMillis: Long?,
    val nextSunriseMillis: Long?,
    val solarNoonMillis: Long,
    val localMidnightMillis: Long,
    val moonriseMillis: Long?,
    val moonsetMillis: Long?,
    val dayLengthMillis: Long?,
    val isPolarCondition: Boolean,
    val udayaTithi: PanchangSpan,
    val dayTithis: List<PanchangSpan>,
    val udayaNakshatra: PanchangSpan,
    val dayNakshatras: List<PanchangSpan>,
    val udayaYoga: PanchangSpan,
    val dayYogas: List<PanchangSpan>,
    val sunriseKarana: PanchangSpan,
    val nextKarana: PanchangSpan,
    val moonRashiIndex: Int, // 0..11
    val sunRashiIndex: Int, // 0..11
    val nextSankranti: SankrantiEvent,
    val moonIllumination: Double,
    val moonPhaseFraction: Double,
    val moonPhaseName: String,
    val hinduDate: HinduCalendarDate,
    val muhurat: MuhuratSummary,
)

@Immutable
data class CalendarDayBadgeSummary(
    val year: Int,
    val month1Based: Int,
    val day: Int,
    val udayaTithiNumber: Int, // 1..30
    val udayaNakshatraIndex: Int, // 1..27
    val moonPhaseFraction: Double,
    val isEkadashi: Boolean,
    val isPurnima: Boolean,
    val isAmavasya: Boolean,
    val isPradosh: Boolean,
    val isChaturthi: Boolean,
    val isAshtami: Boolean,
    val isSankranti: Boolean,
)

/**
 * Pure-Kotlin offline Vedic Panchang, Muhurat, Choghadiya, and Calendar engine.
 * Reuses [PlannerAstronomy] (Meeus Ch. 25 Sun ~0.01° & Meeus Ch. 47 60-term Moon ~0.05°).
 * Zero Android dependencies.
 */
object PanchangEngine {

    private const val J2000_JD = 2_451_545.0
    private const val DAYS_PER_JULIAN_YEAR = 365.25
    private const val PRECESSION_DEG_PER_YEAR = 50.290966 / 3600.0 // ~0.0139697°/yr
    private const val NAKSHATRA_SPAN_DEG = 360.0 / 27.0 // 13.3333333°
    private const val PADA_SPAN_DEG = 360.0 / 108.0 // 3.3333333°
    private const val DAY_MS = 86_400_000L

    // 30 tithi names (English transliteration) — 1..15 Shukla, 16..30 Krishna
    val TITHI_NAMES_EN: List<String> = listOf(
        "Pratipada", "Dwitiya", "Tritiya", "Chaturthi", "Panchami",
        "Shashthi", "Saptami", "Ashtami", "Navami", "Dashami",
        "Ekadashi", "Dwadashi", "Trayodashi", "Chaturdashi", "Purnima",
        "Pratipada", "Dwitiya", "Tritiya", "Chaturthi", "Panchami",
        "Shashthi", "Saptami", "Ashtami", "Navami", "Dashami",
        "Ekadashi", "Dwadashi", "Trayodashi", "Chaturdashi", "Amavasya",
    )

    val NAKSHATRA_NAMES_EN: List<String> = listOf(
        "Ashwini", "Bharani", "Krittika", "Rohini", "Mrigashira",
        "Ardra", "Punarvasu", "Pushya", "Ashlesha", "Magha",
        "Purva Phalguni", "Uttara Phalguni", "Hasta", "Chitra", "Swati",
        "Vishakha", "Anuradha", "Jyeshtha", "Mula", "Purva Ashadha",
        "Uttara Ashadha", "Shravana", "Dhanishta", "Shatabhisha", "Purva Bhadrapada",
        "Uttara Bhadrapada", "Revati",
    )

    val YOGA_NAMES_EN: List<String> = listOf(
        "Vishkambha", "Priti", "Ayushman", "Saubhagya", "Shobhana",
        "Atiganda", "Sukarma", "Dhriti", "Shula", "Ganda",
        "Vriddhi", "Dhruva", "Vyaghata", "Harshana", "Vajra",
        "Siddhi", "Vyatipata", "Variyana", "Parigha", "Shiva",
        "Siddha", "Sadhya", "Shubha", "Shukla", "Brahma",
        "Indra", "Vaidhriti",
    )

    // 11 unique karanas: 0..6 movable, 7..10 fixed
    val KARANA_NAMES_EN: List<String> = listOf(
        "Bava", "Balava", "Kaulava", "Taitila", "Gara", "Vanija", "Vishti (Bhadra)",
        "Kimstughna", "Shakuni", "Chatushpada", "Naga",
    )
    const val KARANA_VISHTI_INDEX = 6

    val RASHI_NAMES_EN: List<String> = listOf(
        "Mesha", "Vrishabha", "Mithuna", "Karka", "Simha", "Kanya",
        "Tula", "Vrishchika", "Dhanu", "Makara", "Kumbha", "Meena",
    )

    val HINDU_MONTH_NAMES_EN: List<String> = listOf(
        "Chaitra", "Vaishakha", "Jyeshtha", "Ashadha", "Shravana", "Bhadrapada",
        "Ashwin", "Kartika", "Margashirsha", "Pausha", "Magha", "Phalguna",
    )

    // Weekday part numbers (1..8) indexed by Calendar.DAY_OF_WEEK (1=Sunday .. 7=Saturday)
    private val RAHU_KAAL_PART = intArrayOf(0, 8, 2, 7, 5, 6, 4, 3)
    private val YAMAGANDA_PART = intArrayOf(0, 5, 4, 3, 2, 1, 7, 6)
    private val GULIKA_PART = intArrayOf(0, 7, 6, 5, 4, 3, 2, 1)

    // Choghadiya cycle orders
    private val DAY_CHOGHADIYA_CYCLE = listOf(
        ChoghadiyaType.UDVEG,
        ChoghadiyaType.CHAR,
        ChoghadiyaType.LABH,
        ChoghadiyaType.AMRIT,
        ChoghadiyaType.KAAL,
        ChoghadiyaType.SHUBH,
        ChoghadiyaType.ROG,
    )
    // Start index into DAY_CHOGHADIYA_CYCLE for Calendar.SUNDAY(1)..SATURDAY(7):
    // Sun=Udveg(0), Mon=Amrit(3), Tue=Rog(6), Wed=Labh(2), Thu=Shubh(5), Fri=Char(1), Sat=Kaal(4)
    private val DAY_CHOGHADIYA_START = intArrayOf(0, 0, 3, 6, 2, 5, 1, 4)

    private val NIGHT_CHOGHADIYA_CYCLE = listOf(
        ChoghadiyaType.SHUBH,
        ChoghadiyaType.AMRIT,
        ChoghadiyaType.CHAR,
        ChoghadiyaType.ROG,
        ChoghadiyaType.KAAL,
        ChoghadiyaType.LABH,
        ChoghadiyaType.UDVEG,
    )
    // Start index into NIGHT_CHOGHADIYA_CYCLE for Calendar.SUNDAY(1)..SATURDAY(7):
    // Sun=Shubh(0), Mon=Char(2), Tue=Kaal(4), Wed=Udveg(6), Thu=Amrit(1), Fri=Rog(3), Sat=Labh(5)
    private val NIGHT_CHOGHADIYA_START = intArrayOf(0, 0, 2, 4, 6, 1, 3, 5)

    /**
     * Maps 1-based Karana position (1..60 per lunar month) to its index in [KARANA_NAMES_EN] (0..10).
     * Pos 1 = Kimstughna(7); Pos 2..57 = 8 cycles of movable karanas (0..6);
     * Pos 58 = Shakuni(8), Pos 59 = Chatushpada(9), Pos 60 = Naga(10).
     */
    fun karanaTypeIndexForPosition(position1To60: Int): Int = when (position1To60) {
        1 -> 7 // Kimstughna
        58 -> 8 // Shakuni
        59 -> 9 // Chatushpada
        60 -> 10 // Naga
        else -> ((position1To60 - 2).coerceAtLeast(0)) % 7
    }

    /**
     * Ayanamsa in degrees at Julian Day [jdTT].
     * Lahiri (Chitra Paksha): ~23.853° at J2000, increasing ~0.01397°/year (50.29"/yr).
     */
    fun ayanamsaDeg(jdTT: Double, system: AyanamsaSystem = AyanamsaSystem.LAHIRI): Double {
        val yearsFromJ2000 = (jdTT - J2000_JD) / DAYS_PER_JULIAN_YEAR
        val t = yearsFromJ2000 / 100.0
        val baseAtJ2000 = when (system) {
            AyanamsaSystem.LAHIRI -> 23.853055
            AyanamsaSystem.RAMAN -> 22.460148
            AyanamsaSystem.KP -> 23.757361
            AyanamsaSystem.TRUE_CHITRA -> 23.857000
        }
        val linearAndQuad = PRECESSION_DEG_PER_YEAR * yearsFromJ2000 + (0.0003086 * t * t)
        val nutationDelta = if (system == AyanamsaSystem.TRUE_CHITRA) {
            PlannerAstronomy.nutationAndObliquity(t).first
        } else {
            0.0
        }
        return baseAtJ2000 + linearAndQuad + nutationDelta
    }

    fun sunTropicalLongitudeDeg(timeMillis: Long): Double {
        val jdTT = PlannerAstronomy.jdTTFromJdUT(PlannerAstronomy.julianDateFromMillis(timeMillis))
        return PlannerAstronomy.sunGeocentricEcliptic(jdTT).apparentLongitudeDeg
    }

    fun moonTropicalLongitudeDeg(timeMillis: Long): Double {
        val jdTT = PlannerAstronomy.jdTTFromJdUT(PlannerAstronomy.julianDateFromMillis(timeMillis))
        return PlannerAstronomy.moonGeocentricEcliptic(jdTT).apparentLongitudeDeg
    }

    fun sunSiderealLongitudeDeg(timeMillis: Long, ayanamsa: AyanamsaSystem = AyanamsaSystem.LAHIRI): Double {
        val jdTT = PlannerAstronomy.jdTTFromJdUT(PlannerAstronomy.julianDateFromMillis(timeMillis))
        val trop = PlannerAstronomy.sunGeocentricEcliptic(jdTT).apparentLongitudeDeg
        return PlannerAstronomy.normalizeDegrees(trop - ayanamsaDeg(jdTT, ayanamsa))
    }

    fun moonSiderealLongitudeDeg(timeMillis: Long, ayanamsa: AyanamsaSystem = AyanamsaSystem.LAHIRI): Double {
        val jdTT = PlannerAstronomy.jdTTFromJdUT(PlannerAstronomy.julianDateFromMillis(timeMillis))
        val trop = PlannerAstronomy.moonGeocentricEcliptic(jdTT).apparentLongitudeDeg
        return PlannerAstronomy.normalizeDegrees(trop - ayanamsaDeg(jdTT, ayanamsa))
    }

    fun elongationDeg(timeMillis: Long): Double {
        val jdTT = PlannerAstronomy.jdTTFromJdUT(PlannerAstronomy.julianDateFromMillis(timeMillis))
        val sun = PlannerAstronomy.sunGeocentricEcliptic(jdTT).apparentLongitudeDeg
        val moon = PlannerAstronomy.moonGeocentricEcliptic(jdTT).apparentLongitudeDeg
        return PlannerAstronomy.normalizeDegrees(moon - sun)
    }

    fun yogaSumDeg(timeMillis: Long, ayanamsa: AyanamsaSystem = AyanamsaSystem.LAHIRI): Double {
        val jdTT = PlannerAstronomy.jdTTFromJdUT(PlannerAstronomy.julianDateFromMillis(timeMillis))
        val ay = ayanamsaDeg(jdTT, ayanamsa)
        val sunSid = PlannerAstronomy.normalizeDegrees(PlannerAstronomy.sunGeocentricEcliptic(jdTT).apparentLongitudeDeg - ay)
        val moonSid = PlannerAstronomy.normalizeDegrees(PlannerAstronomy.moonGeocentricEcliptic(jdTT).apparentLongitudeDeg - ay)
        return PlannerAstronomy.normalizeDegrees(sunSid + moonSid)
    }

    /**
     * Generic monotonic/circular bisection root finder accurate to <= [precisionMillis] (default 15s, well under 1 min).
     * Finds the first crossing of [evalFn](t) == [targetDeg] inside [startMillis, endMillis] moving upward (increasing).
     */
    fun findForwardAngleCrossingMillis(
        startMillis: Long,
        endMillis: Long,
        targetDeg: Double,
        stepMillis: Long = 30L * 60_000L,
        precisionMillis: Long = 15_000L,
        evalDeg: (Long) -> Double,
    ): Long? {
        if (endMillis <= startMillis) return null
        val normTarget = PlannerAstronomy.normalizeDegrees(targetDeg)
        var tPrev = startMillis
        var dPrev = PlannerAstronomy.shortestSignedDeltaDeg(normTarget, evalDeg(tPrev))
        if (abs(dPrev) < 1e-4) return tPrev

        var tCurr = (tPrev + stepMillis).coerceAtMost(endMillis)
        while (tPrev < endMillis) {
            val dCurr = PlannerAstronomy.shortestSignedDeltaDeg(normTarget, evalDeg(tCurr))
            if (dPrev <= 0.0 && dCurr >= 0.0 && abs(dCurr - dPrev) < 90.0) {
                var lo = tPrev
                var hi = tCurr
                var dLo = dPrev
                while (hi - lo > precisionMillis) {
                    val mid = lo + (hi - lo) / 2L
                    val dMid = PlannerAstronomy.shortestSignedDeltaDeg(normTarget, evalDeg(mid))
                    if (dLo <= 0.0 && dMid >= 0.0) {
                        hi = mid
                    } else {
                        lo = mid
                        dLo = dMid
                    }
                }
                return lo + (hi - lo) / 2L
            }
            tPrev = tCurr
            dPrev = dCurr
            tCurr = (tCurr + stepMillis).coerceAtMost(endMillis)
        }
        return null
    }

    /**
     * Searches backward from [anchorMillis] up to [maxLookbackMillis] for the most recent upward crossing
     * of [targetDeg] by [evalDeg].
     */
    fun findBackwardAngleCrossingMillis(
        anchorMillis: Long,
        maxLookbackMillis: Long,
        targetDeg: Double,
        stepMillis: Long = 30L * 60_000L,
        precisionMillis: Long = 15_000L,
        evalDeg: (Long) -> Double,
    ): Long? {
        val normTarget = PlannerAstronomy.normalizeDegrees(targetDeg)
        var tHigh = anchorMillis
        var dHigh = PlannerAstronomy.shortestSignedDeltaDeg(normTarget, evalDeg(tHigh))
        val limit = anchorMillis - maxLookbackMillis

        var tLow = (tHigh - stepMillis).coerceAtLeast(limit)
        while (tHigh > limit) {
            val dLow = PlannerAstronomy.shortestSignedDeltaDeg(normTarget, evalDeg(tLow))
            if (dLow <= 0.0 && dHigh >= 0.0 && abs(dHigh - dLow) < 90.0) {
                var lo = tLow
                var hi = tHigh
                var dLo = dLow
                while (hi - lo > precisionMillis) {
                    val mid = lo + (hi - lo) / 2L
                    val dMid = PlannerAstronomy.shortestSignedDeltaDeg(normTarget, evalDeg(mid))
                    if (dLo <= 0.0 && dMid >= 0.0) {
                        hi = mid
                    } else {
                        lo = mid
                        dLo = dMid
                    }
                }
                return lo + (hi - lo) / 2L
            }
            tHigh = tLow
            dHigh = dLow
            tLow = (tLow - stepMillis).coerceAtLeast(limit)
        }
        return null
    }

    /**
     * Computes Sunrise, Sunset, Solar Noon, and Local Midnight for the local civil date (year, month1Based, day)
     * in [timeZone], with standard -0.833° horizon correction plus optional elevation dip (-0.0353 * sqrt(h)).
     * Returns null sunrise/sunset during polar day or polar night.
     */
    fun computeSolarDayEvents(
        year: Int,
        month1Based: Int,
        day: Int,
        latDeg: Double,
        lonDeg: Double,
        elevationMeters: Double = 0.0,
        applyElevationCorrection: Boolean = false,
        timeZone: TimeZone = TimeZone.getDefault(),
    ): SolarDayEvents {
        val dayStart = localMidnightMillis(year, month1Based, day, timeZone)
        val dayEnd = dayStart + DAY_MS
        val dipDeg = if (applyElevationCorrection && elevationMeters > 0.0) {
            -0.0353 * sqrt(elevationMeters)
        } else {
            0.0
        }
        val thresholdDeg = PlannerAstronomy.SUNRISE_SUNSET_ALT_DEG + dipDeg

        val rise = findAltitudeCrossing(
            body = PlannerBody.SUN,
            startMillis = dayStart,
            endMillis = dayEnd,
            thresholdTrueAltDeg = thresholdDeg,
            rising = true,
            latDeg = latDeg,
            lonDeg = lonDeg,
            elevationMeters = elevationMeters,
        )
        val set = findAltitudeCrossing(
            body = PlannerBody.SUN,
            startMillis = dayStart,
            endMillis = dayEnd,
            thresholdTrueAltDeg = thresholdDeg,
            rising = false,
            latDeg = latDeg,
            lonDeg = lonDeg,
            elevationMeters = elevationMeters,
        )
        val noon = findSolarNoonMillis(dayStart, dayEnd, latDeg, lonDeg, elevationMeters)
        val isPolar = rise == null || set == null
        return SolarDayEvents(
            localMidnightMillis = dayStart,
            sunriseMillis = rise,
            sunsetMillis = set,
            solarNoonMillis = noon,
            isPolarCondition = isPolar,
        )
    }

    @Immutable
    data class SolarDayEvents(
        val localMidnightMillis: Long,
        val sunriseMillis: Long?,
        val sunsetMillis: Long?,
        val solarNoonMillis: Long,
        val isPolarCondition: Boolean,
    )

    /**
     * Computes Muhurat and Day/Night Choghadiya directly from sunrise, sunset, next sunrise,
     * and weekday (Calendar.SUNDAY=1..SATURDAY=7). Pure function for direct unit testing.
     */
    fun computeMuhuratFromSunTimes(
        weekdaySunday1: Int,
        sunriseMillis: Long?,
        sunsetMillis: Long?,
        nextSunriseMillis: Long?,
    ): MuhuratSummary {
        if (sunriseMillis == null || sunsetMillis == null || sunsetMillis <= sunriseMillis) {
            return MuhuratSummary(
                weekdaySunday1 = weekdaySunday1,
                sunriseMillis = sunriseMillis,
                sunsetMillis = sunsetMillis,
                nextSunriseMillis = nextSunriseMillis,
                isPolarCondition = true,
                rahuKaal = null,
                yamaganda = null,
                gulikaKaal = null,
                abhijitMuhurat = null,
                isAbhijitWednesdayCaution = weekdaySunday1 == Calendar.WEDNESDAY,
                brahmaMuhurta = null,
                dayChoghadiyas = emptyList(),
                nightChoghadiyas = emptyList(),
            )
        }
        val wd = weekdaySunday1.coerceIn(Calendar.SUNDAY, Calendar.SATURDAY)
        val dayDuration = sunsetMillis - sunriseMillis
        val eighthDay = dayDuration / 8.0

        fun dayPart(part1To8: Int): TimePeriod {
            val s = sunriseMillis + kotlin.math.round((part1To8 - 1) * eighthDay).toLong()
            val e = sunriseMillis + kotlin.math.round(part1To8 * eighthDay).toLong()
            return TimePeriod(s, e)
        }

        val rahu = dayPart(RAHU_KAAL_PART[wd])
        val yama = dayPart(YAMAGANDA_PART[wd])
        val gulika = dayPart(GULIKA_PART[wd])

        // Abhijit Muhurat: middle (8th) of 15 equal parts of daytime
        val fifteenthDay = dayDuration / 15.0
        val abhijit = TimePeriod(
            startMillis = sunriseMillis + kotlin.math.round(7.0 * fifteenthDay).toLong(),
            endMillis = sunriseMillis + kotlin.math.round(8.0 * fifteenthDay).toLong(),
        )

        // Brahma Muhurta: 96 min to 48 min before sunrise
        val brahma = TimePeriod(
            startMillis = sunriseMillis - 96L * 60_000L,
            endMillis = sunriseMillis - 48L * 60_000L,
        )

        // 8 Day Choghadiyas
        val dayStartIdx = DAY_CHOGHADIYA_START[wd]
        val dayChogs = (0 until 8).map { i ->
            val type = DAY_CHOGHADIYA_CYCLE[(dayStartIdx + i) % 7]
            val s = sunriseMillis + kotlin.math.round(i * eighthDay).toLong()
            val e = sunriseMillis + kotlin.math.round((i + 1) * eighthDay).toLong()
            ChoghadiyaSlot(type = type, isDaytime = true, indexInHalf = i, startMillis = s, endMillis = e)
        }

        // 8 Night Choghadiyas (sunset to next sunrise; if nextSunrise unavailable, estimate 24h - dayDuration)
        val effectiveNextRise = nextSunriseMillis?.takeIf { it > sunsetMillis }
            ?: (sunriseMillis + DAY_MS)
        val nightDuration = effectiveNextRise - sunsetMillis
        val eighthNight = nightDuration / 8.0
        val nightStartIdx = NIGHT_CHOGHADIYA_START[wd]
        val nightChogs = (0 until 8).map { i ->
            val type = NIGHT_CHOGHADIYA_CYCLE[(nightStartIdx + i) % 7]
            val s = sunsetMillis + kotlin.math.round(i * eighthNight).toLong()
            val e = sunsetMillis + kotlin.math.round((i + 1) * eighthNight).toLong()
            ChoghadiyaSlot(type = type, isDaytime = false, indexInHalf = i, startMillis = s, endMillis = e)
        }

        return MuhuratSummary(
            weekdaySunday1 = wd,
            sunriseMillis = sunriseMillis,
            sunsetMillis = sunsetMillis,
            nextSunriseMillis = effectiveNextRise,
            isPolarCondition = false,
            rahuKaal = rahu,
            yamaganda = yama,
            gulikaKaal = gulika,
            abhijitMuhurat = abhijit,
            isAbhijitWednesdayCaution = wd == Calendar.WEDNESDAY,
            brahmaMuhurta = brahma,
            dayChoghadiyas = dayChogs,
            nightChoghadiyas = nightChogs,
        )
    }

    /**
     * Computes the full daily Panchang (Today tab + Muhurat tab) for the local civil date.
     */
    fun computeDailyPanchang(
        year: Int,
        month1Based: Int,
        day: Int,
        latDeg: Double,
        lonDeg: Double,
        elevationMeters: Double = 0.0,
        ayanamsa: AyanamsaSystem = AyanamsaSystem.LAHIRI,
        monthSystem: HinduMonthSystem = HinduMonthSystem.AMANTA,
        yearSystem: HinduYearSystem = HinduYearSystem.CHAITRADI,
        timeZone: TimeZone = TimeZone.getDefault(),
    ): DailyPanchang {
        val solar = computeSolarDayEvents(
            year = year,
            month1Based = month1Based,
            day = day,
            latDeg = latDeg,
            lonDeg = lonDeg,
            elevationMeters = elevationMeters,
            timeZone = timeZone,
        )
        val nextCal = Calendar.getInstance(timeZone).apply {
            clear()
            set(year, month1Based - 1, day, 12, 0, 0)
            add(Calendar.DAY_OF_MONTH, 1)
        }
        val nextSolar = computeSolarDayEvents(
            year = nextCal.get(Calendar.YEAR),
            month1Based = nextCal.get(Calendar.MONTH) + 1,
            day = nextCal.get(Calendar.DAY_OF_MONTH),
            latDeg = latDeg,
            lonDeg = lonDeg,
            elevationMeters = elevationMeters,
            timeZone = timeZone,
        )

        val dayStart = solar.localMidnightMillis
        val dayEnd = dayStart + DAY_MS
        val referenceMillis = solar.sunriseMillis ?: solar.solarNoonMillis

        val refCal = Calendar.getInstance(timeZone).apply { timeInMillis = referenceMillis }
        val weekday = refCal.get(Calendar.DAY_OF_WEEK)

        // Moonrise & Moonset (center-disc apparent horizon ~0.125° refraction - 0.95° parallax already in topocentric!)
        // In PlannerAstronomy.bodyAzAlt, parallax IS already applied to trueAltitudeDeg, so moon upper-limb crossing is at ~-0.833° + 0.25° = -0.58°!
        val moonrise = findAltitudeCrossing(
            body = PlannerBody.MOON,
            startMillis = dayStart,
            endMillis = dayEnd,
            thresholdTrueAltDeg = -0.58,
            rising = true,
            latDeg = latDeg,
            lonDeg = lonDeg,
            elevationMeters = elevationMeters,
        )
        val moonset = findAltitudeCrossing(
            body = PlannerBody.MOON,
            startMillis = dayStart,
            endMillis = dayEnd,
            thresholdTrueAltDeg = -0.58,
            rising = false,
            latDeg = latDeg,
            lonDeg = lonDeg,
            elevationMeters = elevationMeters,
        )

        // Tithis (1..30, 12° each)
        val udayaTithi = computeTithiSpanAt(referenceMillis)
        val dayTithis = collectSpansCoveringWindow(
            windowStart = dayStart,
            windowEnd = dayEnd,
            spanProvider = ::computeTithiSpanAt,
        )

        // Nakshatras (1..27, 13°20' each, pada 1..4)
        val udayaNak = computeNakshatraSpanAt(referenceMillis, ayanamsa)
        val dayNaks = collectSpansCoveringWindow(
            windowStart = dayStart,
            windowEnd = dayEnd,
            spanProvider = { t -> computeNakshatraSpanAt(t, ayanamsa) },
        )

        // Yogas (1..27, 13°20' each)
        val udayaYoga = computeYogaSpanAt(referenceMillis, ayanamsa)
        val dayYogas = collectSpansCoveringWindow(
            windowStart = dayStart,
            windowEnd = dayEnd,
            spanProvider = { t -> computeYogaSpanAt(t, ayanamsa) },
        )

        // Karanas (1..60, 6° each): sunrise karana and next karana
        val sunriseKarana = computeKaranaSpanAt(referenceMillis)
        val nextKarana = computeKaranaSpanAt(sunriseKarana.endMillis + 60_000L)

        // Moon & Sun sidereal Rashi at sunrise
        val sunSid = sunSiderealLongitudeDeg(referenceMillis, ayanamsa)
        val moonSid = moonSiderealLongitudeDeg(referenceMillis, ayanamsa)
        val sunRashi = (floor(sunSid / 30.0).toInt()).coerceIn(0, 11)
        val moonRashi = (floor(moonSid / 30.0).toInt()).coerceIn(0, 11)
        val nextSankranti = findNextSankranti(referenceMillis, ayanamsa)

        val moonPos = PlannerAstronomy.bodyAzAlt(
            body = PlannerBody.MOON,
            timeMillis = referenceMillis,
            latDeg = latDeg,
            lonDeg = lonDeg,
            elevationMeters = elevationMeters,
        )

        val hinduDate = computeHinduMonthAndYear(
            referenceMillis = referenceMillis,
            localYear = year,
            udayaTithiNumber = udayaTithi.index,
            ayanamsa = ayanamsa,
            monthSystem = monthSystem,
            yearSystem = yearSystem,
            latDeg = latDeg,
            lonDeg = lonDeg,
            timeZone = timeZone,
        )

        val muhurat = computeMuhuratFromSunTimes(
            weekdaySunday1 = weekday,
            sunriseMillis = solar.sunriseMillis,
            sunsetMillis = solar.sunsetMillis,
            nextSunriseMillis = nextSolar.sunriseMillis,
        )

        val dayLen = if (solar.sunriseMillis != null && solar.sunsetMillis != null && solar.sunsetMillis > solar.sunriseMillis) {
            solar.sunsetMillis - solar.sunriseMillis
        } else {
            null
        }

        return DailyPanchang(
            localYear = year,
            localMonth1Based = month1Based,
            localDay = day,
            weekdaySunday1 = weekday,
            sunriseMillis = solar.sunriseMillis,
            sunsetMillis = solar.sunsetMillis,
            nextSunriseMillis = nextSolar.sunriseMillis,
            solarNoonMillis = solar.solarNoonMillis,
            localMidnightMillis = solar.localMidnightMillis,
            moonriseMillis = moonrise,
            moonsetMillis = moonset,
            dayLengthMillis = dayLen,
            isPolarCondition = solar.isPolarCondition,
            udayaTithi = udayaTithi,
            dayTithis = dayTithis,
            udayaNakshatra = udayaNak,
            dayNakshatras = dayNaks,
            udayaYoga = udayaYoga,
            dayYogas = dayYogas,
            sunriseKarana = sunriseKarana,
            nextKarana = nextKarana,
            moonRashiIndex = moonRashi,
            sunRashiIndex = sunRashi,
            nextSankranti = nextSankranti,
            moonIllumination = moonPos.illuminationFraction,
            moonPhaseFraction = moonPos.phaseFraction,
            moonPhaseName = moonPos.phaseName,
            hinduDate = hinduDate,
            muhurat = muhurat,
        )
    }

    /**
     * Finds the exact instant of the next Sankranti (sidereal Sun crossing a multiple of 30°) after [afterMillis].
     */
    fun findNextSankranti(
        afterMillis: Long,
        ayanamsa: AyanamsaSystem = AyanamsaSystem.LAHIRI,
    ): SankrantiEvent {
        val currentSid = sunSiderealLongitudeDeg(afterMillis, ayanamsa)
        val nextRashi = ((floor(currentSid / 30.0).toInt() + 1) % 12)
        val targetDeg = nextRashi * 30.0
        val crossing = findForwardAngleCrossingMillis(
            startMillis = afterMillis,
            endMillis = afterMillis + 35L * DAY_MS,
            targetDeg = targetDeg,
            stepMillis = 12L * 3_600_000L,
            precisionMillis = 30_000L,
            evalDeg = { t -> sunSiderealLongitudeDeg(t, ayanamsa) },
        ) ?: (afterMillis + 30L * DAY_MS)
        return SankrantiEvent(rashiIndex = nextRashi, timeMillis = crossing)
    }

    /**
     * Finds the exact instant of a specific Sankranti (e.g. Makar Sankranti = 270°, Mesha = 0°)
     * within a Gregorian year (searching a window around the expected month).
     */
    fun findSankrantiInYear(
        gregorianYear: Int,
        rashiIndex: Int,
        ayanamsa: AyanamsaSystem = AyanamsaSystem.LAHIRI,
    ): Long {
        val targetDeg = (rashiIndex % 12) * 30.0
        val cal = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
            clear()
            set(gregorianYear, Calendar.JANUARY, 1, 0, 0, 0)
        }
        val startMs = cal.timeInMillis
        val endMs = startMs + 366L * DAY_MS
        return findForwardAngleCrossingMillis(
            startMillis = startMs,
            endMillis = endMs,
            targetDeg = targetDeg,
            stepMillis = 24L * 3_600_000L,
            precisionMillis = 30_000L,
            evalDeg = { t -> sunSiderealLongitudeDeg(t, ayanamsa) },
        ) ?: startMs
    }

    /**
     * Computes Hindu lunar month (Amanta or Purnimanta, with Adhika detection)
     * and Vikram Samvat & Shaka year (changing strictly on Chaitra Shukla 1, or Kartika Shukla 1
     * for Gujarati Kartikadi Vikram Samvat).
     */
    fun computeHinduMonthAndYear(
        referenceMillis: Long,
        localYear: Int,
        udayaTithiNumber: Int,
        ayanamsa: AyanamsaSystem = AyanamsaSystem.LAHIRI,
        monthSystem: HinduMonthSystem = HinduMonthSystem.AMANTA,
        yearSystem: HinduYearSystem = HinduYearSystem.CHAITRADI,
        latDeg: Double = 28.6139,
        lonDeg: Double = 77.2090,
        timeZone: TimeZone = TimeZone.getDefault(),
    ): HinduCalendarDate {
        // Find surrounding New Moons (elongation = 0°)
        val prevNewMoon = findBackwardAngleCrossingMillis(
            anchorMillis = referenceMillis,
            maxLookbackMillis = 31L * DAY_MS,
            targetDeg = 0.0,
            stepMillis = 6L * 3_600_000L,
            precisionMillis = 30_000L,
            evalDeg = ::elongationDeg,
        ) ?: (referenceMillis - 15L * DAY_MS)
        val nextNewMoon = findForwardAngleCrossingMillis(
            startMillis = referenceMillis + 60_000L,
            endMillis = referenceMillis + 31L * DAY_MS,
            targetDeg = 0.0,
            stepMillis = 6L * 3_600_000L,
            precisionMillis = 30_000L,
            evalDeg = ::elongationDeg,
        ) ?: (referenceMillis + 15L * DAY_MS)

        val sunRashiAtPrevNm = floor(sunSiderealLongitudeDeg(prevNewMoon, ayanamsa) / 30.0).toInt().coerceIn(0, 11)
        val sunRashiAtNextNm = floor(sunSiderealLongitudeDeg(nextNewMoon, ayanamsa) / 30.0).toInt().coerceIn(0, 11)

        // Lunar month is named by the rashi the Sun enters during the Amanta month:
        // Prev NM in Meena (11) -> enters Mesha (0) -> Chaitra (0).
        val amantaMonthIndex = (sunRashiAtPrevNm + 1) % 12
        val isAdhika = sunRashiAtPrevNm == sunRashiAtNextNm

        val paksha = if (udayaTithiNumber <= 15) Paksha.SHUKLA else Paksha.KRISHNA
        val tithiInPaksha = if (udayaTithiNumber <= 15) udayaTithiNumber else udayaTithiNumber - 15
        val displayedMonth = if (monthSystem == HinduMonthSystem.PURNIMANTA && paksha == Paksha.KRISHNA && !isAdhika) {
            (amantaMonthIndex + 1) % 12
        } else {
            amantaMonthIndex
        }

        // Determine exact Chaitra Shukla 1 (first sunrise after the New Moon immediately preceding Mesha Sankranti)
        val chaitraNewYearStartMs = findHinduNewYearStartMillis(
            gregorianYear = localYear,
            targetSankrantiRashi = 0, // Mesha -> Chaitra Shukla 1
            ayanamsa = ayanamsa,
            latDeg = latDeg,
            lonDeg = lonDeg,
            timeZone = timeZone,
        )
        val isOnOrAfterChaitra1 = referenceMillis >= chaitraNewYearStartMs - 60_000L
        val shakaYear = if (isOnOrAfterChaitra1) localYear - 78 else localYear - 79
        val vikramSamvat = when (yearSystem) {
            HinduYearSystem.CHAITRADI -> if (isOnOrAfterChaitra1) localYear + 57 else localYear + 56
            HinduYearSystem.KARTIKADI_GUJARATI -> {
                val kartikNewYearStartMs = findHinduNewYearStartMillis(
                    gregorianYear = localYear,
                    targetSankrantiRashi = 7, // Vrishchika -> Kartika Shukla 1 (day after Diwali)
                    ayanamsa = ayanamsa,
                    latDeg = latDeg,
                    lonDeg = lonDeg,
                    timeZone = timeZone,
                )
                if (referenceMillis >= kartikNewYearStartMs - 60_000L) localYear + 57 else localYear + 56
            }
        }

        return HinduCalendarDate(
            monthIndex = displayedMonth,
            isAdhika = isAdhika,
            paksha = paksha,
            tithiInPaksha = tithiInPaksha,
            vikramSamvat = vikramSamvat,
            shakaYear = shakaYear,
        )
    }

    /**
     * Computes compact badges for every day in a Gregorian month (Calendar tab).
     */
    fun computeMonthSummary(
        year: Int,
        month1Based: Int,
        latDeg: Double,
        lonDeg: Double,
        ayanamsa: AyanamsaSystem = AyanamsaSystem.LAHIRI,
        timeZone: TimeZone = TimeZone.getDefault(),
    ): List<CalendarDayBadgeSummary> {
        val cal = Calendar.getInstance(timeZone).apply {
            clear()
            set(year, month1Based - 1, 1, 6, 0, 0)
        }
        val daysInMonth = cal.getActualMaximum(Calendar.DAY_OF_MONTH)
        val out = ArrayList<CalendarDayBadgeSummary>(daysInMonth)
        var prevSunRashi = -1

        for (d in 1..daysInMonth) {
            val dayStart = localMidnightMillis(year, month1Based, d, timeZone)
            // Fast sunrise/sunset approximation (~6am & ~6pm refined only via solar elevation)
            val approxRise = dayStart + 6L * 3_600_000L
            val approxSet = dayStart + 18L * 3_600_000L
            val rise = findAltitudeCrossing(
                PlannerBody.SUN,
                dayStart,
                dayStart + DAY_MS,
                PlannerAstronomy.SUNRISE_SUNSET_ALT_DEG,
                rising = true,
                latDeg = latDeg,
                lonDeg = lonDeg,
                stepMillis = 30L * 60_000L,
                precisionMillis = 60_000L,
            ) ?: approxRise
            val set = findAltitudeCrossing(
                PlannerBody.SUN,
                dayStart,
                dayStart + DAY_MS,
                PlannerAstronomy.SUNRISE_SUNSET_ALT_DEG,
                rising = false,
                latDeg = latDeg,
                lonDeg = lonDeg,
                stepMillis = 30L * 60_000L,
                precisionMillis = 60_000L,
            ) ?: approxSet

            val elongRise = elongationDeg(rise)
            val tithiRise = (floor(elongRise / 12.0).toInt() + 1).coerceIn(1, 30)
            val elongSet = elongationDeg(set)
            val tithiSet = (floor(elongSet / 12.0).toInt() + 1).coerceIn(1, 30)

            val moonSid = moonSiderealLongitudeDeg(rise, ayanamsa)
            val nakIdx = (floor(moonSid / NAKSHATRA_SPAN_DEG).toInt() + 1).coerceIn(1, 27)
            val sunSidEnd = sunSiderealLongitudeDeg(dayStart + DAY_MS - 60_000L, ayanamsa)
            val sunSidStart = sunSiderealLongitudeDeg(dayStart, ayanamsa)
            val rashiStart = floor(sunSidStart / 30.0).toInt().coerceIn(0, 11)
            val rashiEnd = floor(sunSidEnd / 30.0).toInt().coerceIn(0, 11)
            val isSankranti = rashiStart != rashiEnd || (prevSunRashi >= 0 && rashiStart != prevSunRashi && d == 1)
            prevSunRashi = rashiEnd

            out.add(
                CalendarDayBadgeSummary(
                    year = year,
                    month1Based = month1Based,
                    day = d,
                    udayaTithiNumber = tithiRise,
                    udayaNakshatraIndex = nakIdx,
                    moonPhaseFraction = elongRise / 360.0,
                    isEkadashi = tithiRise == 11 || tithiRise == 26,
                    isPurnima = tithiRise == 15,
                    isAmavasya = tithiRise == 30,
                    isPradosh = tithiSet == 13 || tithiSet == 28,
                    isChaturthi = tithiRise == 4 || tithiRise == 19,
                    isAshtami = tithiRise == 8 || tithiRise == 23,
                    isSankranti = isSankranti,
                ),
            )
        }
        return out
    }

    fun computeTithiSpanAt(timeMillis: Long): PanchangSpan {
        val elong = elongationDeg(timeMillis)
        val idx = (floor(elong / 12.0).toInt() + 1).coerceIn(1, 30)
        val startDeg = ((idx - 1) * 12.0) % 360.0
        val endDeg = (idx * 12.0) % 360.0
        val startMs = findBackwardAngleCrossingMillis(timeMillis, 32L * 3_600_000L, startDeg, evalDeg = ::elongationDeg)
            ?: (timeMillis - 12L * 3_600_000L)
        val endMs = findForwardAngleCrossingMillis(timeMillis, timeMillis + 32L * 3_600_000L, endDeg, evalDeg = ::elongationDeg)
            ?: (timeMillis + 12L * 3_600_000L)
        return PanchangSpan(index = idx, startMillis = startMs, endMillis = endMs)
    }

    fun computeNakshatraSpanAt(timeMillis: Long, ayanamsa: AyanamsaSystem): PanchangSpan {
        val moonSid = moonSiderealLongitudeDeg(timeMillis, ayanamsa)
        val idx = (floor(moonSid / NAKSHATRA_SPAN_DEG).toInt() + 1).coerceIn(1, 27)
        val remInNak = moonSid - (idx - 1) * NAKSHATRA_SPAN_DEG
        val pada = (floor(remInNak / PADA_SPAN_DEG).toInt() + 1).coerceIn(1, 4)
        val startDeg = ((idx - 1) * NAKSHATRA_SPAN_DEG) % 360.0
        val endDeg = (idx * NAKSHATRA_SPAN_DEG) % 360.0
        val eval: (Long) -> Double = { t -> moonSiderealLongitudeDeg(t, ayanamsa) }
        val startMs = findBackwardAngleCrossingMillis(timeMillis, 32L * 3_600_000L, startDeg, evalDeg = eval)
            ?: (timeMillis - 12L * 3_600_000L)
        val endMs = findForwardAngleCrossingMillis(timeMillis, timeMillis + 32L * 3_600_000L, endDeg, evalDeg = eval)
            ?: (timeMillis + 12L * 3_600_000L)
        return PanchangSpan(index = idx, extraIndex = pada, startMillis = startMs, endMillis = endMs)
    }

    fun computeYogaSpanAt(timeMillis: Long, ayanamsa: AyanamsaSystem): PanchangSpan {
        val ySum = yogaSumDeg(timeMillis, ayanamsa)
        val idx = (floor(ySum / NAKSHATRA_SPAN_DEG).toInt() + 1).coerceIn(1, 27)
        val startDeg = ((idx - 1) * NAKSHATRA_SPAN_DEG) % 360.0
        val endDeg = (idx * NAKSHATRA_SPAN_DEG) % 360.0
        val eval: (Long) -> Double = { t -> yogaSumDeg(t, ayanamsa) }
        val startMs = findBackwardAngleCrossingMillis(timeMillis, 32L * 3_600_000L, startDeg, evalDeg = eval)
            ?: (timeMillis - 12L * 3_600_000L)
        val endMs = findForwardAngleCrossingMillis(timeMillis, timeMillis + 32L * 3_600_000L, endDeg, evalDeg = eval)
            ?: (timeMillis + 12L * 3_600_000L)
        return PanchangSpan(index = idx, startMillis = startMs, endMillis = endMs)
    }

    fun computeKaranaSpanAt(timeMillis: Long): PanchangSpan {
        val elong = elongationDeg(timeMillis)
        val pos1To60 = (floor(elong / 6.0).toInt() + 1).coerceIn(1, 60)
        val typeIdx = karanaTypeIndexForPosition(pos1To60)
        val startDeg = ((pos1To60 - 1) * 6.0) % 360.0
        val endDeg = (pos1To60 * 6.0) % 360.0
        val startMs = findBackwardAngleCrossingMillis(timeMillis, 20L * 3_600_000L, startDeg, evalDeg = ::elongationDeg)
            ?: (timeMillis - 6L * 3_600_000L)
        val endMs = findForwardAngleCrossingMillis(timeMillis, timeMillis + 20L * 3_600_000L, endDeg, evalDeg = ::elongationDeg)
            ?: (timeMillis + 6L * 3_600_000L)
        return PanchangSpan(index = pos1To60, extraIndex = typeIdx, startMillis = startMs, endMillis = endMs)
    }

    private fun collectSpansCoveringWindow(
        windowStart: Long,
        windowEnd: Long,
        spanProvider: (Long) -> PanchangSpan,
    ): List<PanchangSpan> {
        val list = mutableListOf<PanchangSpan>()
        var probe = windowStart
        var guard = 0
        while (probe < windowEnd && guard < 5) {
            val span = spanProvider(probe)
            if (list.none { it.index == span.index && abs(it.startMillis - span.startMillis) < 3_600_000L }) {
                list.add(span)
            }
            val nextProbe = span.endMillis + 60_000L
            if (nextProbe <= probe) break
            probe = nextProbe
            guard++
        }
        return list
    }

    private fun findHinduNewYearStartMillis(
        gregorianYear: Int,
        targetSankrantiRashi: Int,
        ayanamsa: AyanamsaSystem,
        latDeg: Double,
        lonDeg: Double,
        timeZone: TimeZone,
    ): Long {
        val sankrantiMs = findSankrantiInYear(gregorianYear, targetSankrantiRashi, ayanamsa)
        val newMoonBefore = findBackwardAngleCrossingMillis(
            anchorMillis = sankrantiMs,
            maxLookbackMillis = 31L * DAY_MS,
            targetDeg = 0.0,
            stepMillis = 6L * 3_600_000L,
            precisionMillis = 30_000L,
            evalDeg = ::elongationDeg,
        ) ?: sankrantiMs

        // The Hindu New Year (Shukla Pratipada) begins at the first local sunrise AFTER that New Moon.
        val cal = Calendar.getInstance(timeZone).apply { timeInMillis = newMoonBefore }
        val sameDaySolar = computeSolarDayEvents(
            cal.get(Calendar.YEAR),
            cal.get(Calendar.MONTH) + 1,
            cal.get(Calendar.DAY_OF_MONTH),
            latDeg,
            lonDeg,
            timeZone = timeZone,
        )
        val sameDayRise = sameDaySolar.sunriseMillis ?: sameDaySolar.solarNoonMillis
        if (sameDayRise >= newMoonBefore) {
            return sameDayRise
        }
        cal.add(Calendar.DAY_OF_MONTH, 1)
        val nextDaySolar = computeSolarDayEvents(
            cal.get(Calendar.YEAR),
            cal.get(Calendar.MONTH) + 1,
            cal.get(Calendar.DAY_OF_MONTH),
            latDeg,
            lonDeg,
            timeZone = timeZone,
        )
        return nextDaySolar.sunriseMillis ?: nextDaySolar.solarNoonMillis
    }

    internal fun localMidnightMillis(year: Int, month1Based: Int, day: Int, timeZone: TimeZone): Long =
        Calendar.getInstance(timeZone).apply {
            clear()
            set(year, month1Based - 1, day, 0, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

    internal fun findAltitudeCrossing(
        body: PlannerBody,
        startMillis: Long,
        endMillis: Long,
        thresholdTrueAltDeg: Double,
        rising: Boolean,
        latDeg: Double,
        lonDeg: Double,
        elevationMeters: Double = 0.0,
        stepMillis: Long = 10L * 60_000L,
        precisionMillis: Long = 15_000L,
    ): Long? {
        var tPrev = startMillis
        var altPrev = PlannerAstronomy.bodyAzAlt(body, tPrev, latDeg, lonDeg, elevationMeters, applyRefraction = false).trueAltitudeDeg
        var tCurr = (tPrev + stepMillis).coerceAtMost(endMillis)
        while (tPrev < endMillis) {
            val altCurr = PlannerAstronomy.bodyAzAlt(body, tCurr, latDeg, lonDeg, elevationMeters, applyRefraction = false).trueAltitudeDeg
            val crossed = if (rising) {
                altPrev < thresholdTrueAltDeg && altCurr >= thresholdTrueAltDeg
            } else {
                altPrev >= thresholdTrueAltDeg && altCurr < thresholdTrueAltDeg
            }
            if (crossed) {
                var lo = tPrev
                var hi = tCurr
                while (hi - lo > precisionMillis) {
                    val mid = lo + (hi - lo) / 2L
                    val altMid = PlannerAstronomy.bodyAzAlt(body, mid, latDeg, lonDeg, elevationMeters, applyRefraction = false).trueAltitudeDeg
                    val onTargetSide = if (rising) altMid >= thresholdTrueAltDeg else altMid < thresholdTrueAltDeg
                    if (onTargetSide) hi = mid else lo = mid
                }
                return lo + (hi - lo) / 2L
            }
            tPrev = tCurr
            altPrev = altCurr
            tCurr = (tCurr + stepMillis).coerceAtMost(endMillis)
        }
        return null
    }

    internal fun findSolarNoonMillis(
        startMillis: Long,
        endMillis: Long,
        latDeg: Double,
        lonDeg: Double,
        elevationMeters: Double = 0.0,
    ): Long {
        val step = 15L * 60_000L
        var bestT = startMillis + DAY_MS / 2L
        var bestAlt = -90.0
        var t = startMillis
        while (t <= endMillis) {
            val alt = PlannerAstronomy.bodyAzAlt(PlannerBody.SUN, t, latDeg, lonDeg, elevationMeters, applyRefraction = false).trueAltitudeDeg
            if (alt > bestAlt) {
                bestAlt = alt
                bestT = t
            }
            t += step
        }
        var a = (bestT - step).coerceAtLeast(startMillis).toDouble()
        var b = (bestT + step).coerceAtMost(endMillis).toDouble()
        val phi = 0.6180339887498949
        var c = b - (b - a) * phi
        var d = a + (b - a) * phi
        var fc = PlannerAstronomy.bodyAzAlt(PlannerBody.SUN, c.toLong(), latDeg, lonDeg, elevationMeters, applyRefraction = false).trueAltitudeDeg
        var fd = PlannerAstronomy.bodyAzAlt(PlannerBody.SUN, d.toLong(), latDeg, lonDeg, elevationMeters, applyRefraction = false).trueAltitudeDeg
        while (b - a > 10_000.0) {
            if (fc < fd) {
                a = c
                c = d
                fc = fd
                d = a + (b - a) * phi
                fd = PlannerAstronomy.bodyAzAlt(PlannerBody.SUN, d.toLong(), latDeg, lonDeg, elevationMeters, applyRefraction = false).trueAltitudeDeg
            } else {
                b = d
                d = c
                fd = fc
                c = b - (b - a) * phi
                fc = PlannerAstronomy.bodyAzAlt(PlannerBody.SUN, c.toLong(), latDeg, lonDeg, elevationMeters, applyRefraction = false).trueAltitudeDeg
            }
        }
        return ((a + b) * 0.5).toLong()
    }
}
