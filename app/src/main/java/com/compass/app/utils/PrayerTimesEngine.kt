package com.compass.app.utils

import androidx.compose.runtime.Immutable
import java.util.Calendar
import java.util.TimeZone
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan
import kotlin.math.floor
import kotlin.math.tan

enum class PrayerCalculationMethod(
    val fajrAngleDeg: Double,
    val ishaAngleDeg: Double?, // null when fixed minutes after Maghrib
    val ishaMinutesAfterMaghrib: Int?,
    val ishaMinutesInRamadan: Int? = null,
    val maghribAngleDeg: Double? = null, // non-null for Jafari (4°)
) {
    KARACHI(18.0, 18.0, null),
    MWL(18.0, 17.0, null),
    EGYPT(19.5, 17.5, null),
    UMM_AL_QURA(18.5, null, 90, ishaMinutesInRamadan = 120),
    ISNA(15.0, 15.0, null),
    KUWAIT(18.0, 17.5, null),
    QATAR(18.0, null, 90),
    SINGAPORE(20.0, 18.0, null),
    TURKEY(18.0, 17.0, null),
    JAFARI(16.0, 14.0, null, maghribAngleDeg = 4.0),
}

enum class AsrJuristicSchool(val shadowFactor: Double) {
    SHAFI(1.0),
    HANAFI(2.0),
}

enum class HighLatitudeRule {
    ANGLE_BASED,
    ONE_SEVENTH,
    MIDDLE_OF_NIGHT,
}

enum class PrayerName {
    FAJR,
    SUNRISE,
    DHUHR,
    ASR,
    MAGHRIB,
    ISHA,
}

@Immutable
data class PrayerAdjustments(
    val fajrMin: Int = 0,
    val sunriseMin: Int = 0,
    val dhuhrMin: Int = 0,
    val asrMin: Int = 0,
    val maghribMin: Int = 0,
    val ishaMin: Int = 0,
) {
    fun clamped(): PrayerAdjustments = PrayerAdjustments(
        fajrMin = fajrMin.coerceIn(-30, 30),
        sunriseMin = sunriseMin.coerceIn(-30, 30),
        dhuhrMin = dhuhrMin.coerceIn(-30, 30),
        asrMin = asrMin.coerceIn(-30, 30),
        maghribMin = maghribMin.coerceIn(-30, 30),
        ishaMin = ishaMin.coerceIn(-30, 30),
    )
}

@Immutable
data class HijriDate(
    val year: Int,
    val month1Based: Int, // 1=Muharram .. 9=Ramadan .. 12=Dhu al-Hijjah
    val day: Int,
    val monthName: String,
    val isRamadan: Boolean,
)

@Immutable
data class DailyPrayerTimes(
    val localYear: Int,
    val localMonth1Based: Int,
    val localDay: Int,
    val isJumuah: Boolean,
    val isPolarCondition: Boolean,
    val hijriDate: HijriDate,
    val fajrMillis: Long?,
    val sunriseMillis: Long?,
    val dhuhrMillis: Long?,
    val asrMillis: Long?,
    val maghribMillis: Long?,
    val ishaMillis: Long?,
    val midnightMillis: Long?,
    val lastThirdMillis: Long?,
    val sehriEndMillis: Long?,
    val iftarMillis: Long?,
) {
    fun nextPrayerAfter(nowMillis: Long): Pair<PrayerName, Long>? {
        val entries = listOfNotNull(
            fajrMillis?.let { PrayerName.FAJR to it },
            sunriseMillis?.let { PrayerName.SUNRISE to it },
            dhuhrMillis?.let { PrayerName.DHUHR to it },
            asrMillis?.let { PrayerName.ASR to it },
            maghribMillis?.let { PrayerName.MAGHRIB to it },
            ishaMillis?.let { PrayerName.ISHA to it },
        )
        return entries.firstOrNull { it.second > nowMillis }
    }
}

/**
 * Pure-Kotlin offline Islamic Prayer Times (Namaz) and Tabular Hijri Calendar engine.
 * Reuses [PlannerAstronomy] and [PanchangEngine]. Zero Android dependencies.
 */
object PrayerTimesEngine {

    private const val DAY_MS = 86_400_000L
    private const val MIN_MS = 60_000L
    private const val DEG_TO_RAD = PI / 180.0
    private const val RAD_TO_DEG = 180.0 / PI

    val HIJRI_MONTH_NAMES: List<String> = listOf(
        "Muharram",
        "Safar",
        "Rabi' al-Awwal",
        "Rabi' al-Thani",
        "Jumada al-Ula",
        "Jumada al-Akhirah",
        "Rajab",
        "Sha'ban",
        "Ramadan",
        "Shawwal",
        "Dhu al-Qi'dah",
        "Dhu al-Hijjah",
    )

    /**
     * Tabular Islamic Civil Calendar (Kuwaiti / standard 30-year leap cycle, epoch JD 1948439.5).
     * Supports user moon-sighting adjustment of [-2..+2] days.
     */
    fun gregorianToHijri(
        year: Int,
        month1Based: Int,
        day: Int,
        adjustmentDays: Int = 0,
    ): HijriDate {
        val jdn = gregorianToJdn(year, month1Based, day) + adjustmentDays.coerceIn(-2, 2)
        // Tabular Islamic civil algorithm (Fliegel & Van Flandern / Richards)
        val l0 = jdn - 1_948_440 + 10_632
        val n = floor((l0 - 1).toDouble() / 10_631.0).toLong()
        val l1 = l0 - 10_631L * n + 354L
        val j = (floor((10_985L - l1).toDouble() / 5_316.0).toLong()) *
            (floor((50L * l1).toDouble() / 17_719.0).toLong()) +
            (floor(l1.toDouble() / 5_670.0).toLong()) *
            (floor((43L * l1).toDouble() / 15_238.0).toLong())
        val l2 = l1 -
            (floor((30L - j).toDouble() / 15.0).toLong()) *
            (floor((17_719L * j).toDouble() / 50.0).toLong()) -
            (floor(j.toDouble() / 16.0).toLong()) *
            (floor((15_238L * j).toDouble() / 43.0).toLong()) + 29L
        val hMonth = floor((24L * l2).toDouble() / 709.0).toInt().coerceIn(1, 12)
        val hDay = (l2 - floor((709L * hMonth).toDouble() / 24.0).toLong()).toInt().coerceIn(1, 30)
        val hYear = (30L * n + j - 30L).toInt()

        return HijriDate(
            year = hYear,
            month1Based = hMonth,
            day = hDay,
            monthName = HIJRI_MONTH_NAMES[hMonth - 1],
            isRamadan = hMonth == 9,
        )
    }

    private fun gregorianToJdn(year: Int, month1Based: Int, day: Int): Long {
        val a = (14 - month1Based) / 12
        val y = year + 4800 - a
        val m = month1Based + 12 * a - 3
        return day.toLong() +
            (153L * m + 2L) / 5L +
            365L * y +
            y / 4L -
            y / 100L +
            y / 400L -
            32_045L
    }

    /**
     * Computes Fajr, Sunrise, Dhuhr, Asr, Maghrib, Isha, Midnight, and Last Third of the night
     * for the local civil date (year, month1Based, day) in [timeZone].
     */
    fun computeDailyPrayerTimes(
        year: Int,
        month1Based: Int,
        day: Int,
        latDeg: Double,
        lonDeg: Double,
        elevationMeters: Double = 0.0,
        method: PrayerCalculationMethod = PrayerCalculationMethod.KARACHI,
        asrSchool: AsrJuristicSchool = AsrJuristicSchool.HANAFI,
        highLatitudeRule: HighLatitudeRule = HighLatitudeRule.ANGLE_BASED,
        adjustments: PrayerAdjustments = PrayerAdjustments(),
        hijriAdjustmentDays: Int = 0,
        timeZone: TimeZone = TimeZone.getDefault(),
    ): DailyPrayerTimes {
        val clampedAdj = adjustments.clamped()
        val cal = Calendar.getInstance(timeZone).apply {
            clear()
            set(year, month1Based - 1, day, 12, 0, 0)
        }
        val isJumuah = cal.get(Calendar.DAY_OF_WEEK) == Calendar.FRIDAY
        val hijri = gregorianToHijri(year, month1Based, day, hijriAdjustmentDays)

        val solar = PanchangEngine.computeSolarDayEvents(
            year = year,
            month1Based = month1Based,
            day = day,
            latDeg = latDeg,
            lonDeg = lonDeg,
            elevationMeters = elevationMeters,
            timeZone = timeZone,
        )

        if (solar.isPolarCondition || solar.sunriseMillis == null || solar.sunsetMillis == null || solar.sunsetMillis <= solar.sunriseMillis) {
            return DailyPrayerTimes(
                localYear = year,
                localMonth1Based = month1Based,
                localDay = day,
                isJumuah = isJumuah,
                isPolarCondition = true,
                hijriDate = hijri,
                fajrMillis = null,
                sunriseMillis = null,
                dhuhrMillis = solar.solarNoonMillis + MIN_MS + clampedAdj.dhuhrMin * MIN_MS,
                asrMillis = null,
                maghribMillis = null,
                ishaMillis = null,
                midnightMillis = null,
                lastThirdMillis = null,
                sehriEndMillis = null,
                iftarMillis = null,
            )
        }

        val dayStart = solar.localMidnightMillis
        val sunrise = solar.sunriseMillis
        val sunset = solar.sunsetMillis
        val noon = solar.solarNoonMillis

        // Prev day sunset & next day sunrise for exact night durations (high-latitude & midnight)
        val prevCal = Calendar.getInstance(timeZone).apply {
            clear()
            set(year, month1Based - 1, day, 12, 0, 0)
            add(Calendar.DAY_OF_MONTH, -1)
        }
        val nextCal = Calendar.getInstance(timeZone).apply {
            clear()
            set(year, month1Based - 1, day, 12, 0, 0)
            add(Calendar.DAY_OF_MONTH, 1)
        }
        val prevSunset = PanchangEngine.computeSolarDayEvents(
            prevCal.get(Calendar.YEAR),
            prevCal.get(Calendar.MONTH) + 1,
            prevCal.get(Calendar.DAY_OF_MONTH),
            latDeg,
            lonDeg,
            elevationMeters,
            timeZone = timeZone,
        ).sunsetMillis ?: (sunset - DAY_MS)
        val nextSunrise = PanchangEngine.computeSolarDayEvents(
            nextCal.get(Calendar.YEAR),
            nextCal.get(Calendar.MONTH) + 1,
            nextCal.get(Calendar.DAY_OF_MONTH),
            latDeg,
            lonDeg,
            elevationMeters,
            timeZone = timeZone,
        ).sunriseMillis ?: (sunrise + DAY_MS)

        val nightBefore = (sunrise - prevSunset).coerceAtLeast(MIN_MS)
        val nightAfter = (nextSunrise - sunset).coerceAtLeast(MIN_MS)

        // Dhuhr = solar noon + 1 minute
        val dhuhrRaw = noon + MIN_MS

        // Asr: shadow length = shadowFactor + noon shadow -> tan(asrAlt) = 1 / (factor + tan(|lat - dec|))
        val sunAtNoon = PlannerAstronomy.bodyAzAlt(PlannerBody.SUN, noon, latDeg, lonDeg, elevationMeters, applyRefraction = false)
        val noonZenithRad = abs(latDeg - sunAtNoon.decDeg) * DEG_TO_RAD
        val asrAltDeg = atan(1.0 / (asrSchool.shadowFactor + tan(noonZenithRad))) * RAD_TO_DEG
        val asrRaw = PanchangEngine.findAltitudeCrossing(
            body = PlannerBody.SUN,
            startMillis = noon,
            endMillis = sunset,
            thresholdTrueAltDeg = asrAltDeg,
            rising = false,
            latDeg = latDeg,
            lonDeg = lonDeg,
            elevationMeters = elevationMeters,
        ) ?: (noon + (sunset - noon) / 2L)

        // Maghrib: sunset + 1 min (or sun at -4° for Jafari)
        val maghribRaw = if (method.maghribAngleDeg != null) {
            PanchangEngine.findAltitudeCrossing(
                body = PlannerBody.SUN,
                startMillis = sunset,
                endMillis = dayStart + DAY_MS + 3L * 3_600_000L,
                thresholdTrueAltDeg = -method.maghribAngleDeg,
                rising = false,
                latDeg = latDeg,
                lonDeg = lonDeg,
                elevationMeters = elevationMeters,
            ) ?: (sunset + 15L * MIN_MS)
        } else {
            sunset + MIN_MS
        }

        // Fajr: morning sun crossing -fajrAngleDeg (search from previous midnight/sunset to sunrise)
        val directFajr = PanchangEngine.findAltitudeCrossing(
            body = PlannerBody.SUN,
            startMillis = (sunrise - nightBefore / 2L).coerceAtMost(dayStart),
            endMillis = sunrise,
            thresholdTrueAltDeg = -method.fajrAngleDeg,
            rising = true,
            latDeg = latDeg,
            lonDeg = lonDeg,
            elevationMeters = elevationMeters,
        )
        val fajrRaw = applyHighLatitudeFajr(
            directFajr = directFajr,
            sunrise = sunrise,
            nightDuration = nightBefore,
            fajrAngleDeg = method.fajrAngleDeg,
            rule = highLatitudeRule,
        )

        // Isha: either fixed minutes after Maghrib (Umm al-Qura / Qatar) or evening sun crossing -ishaAngleDeg
        val ishaRaw = if (method.ishaMinutesAfterMaghrib != null) {
            val mins = if (hijri.isRamadan && method.ishaMinutesInRamadan != null) {
                method.ishaMinutesInRamadan
            } else {
                method.ishaMinutesAfterMaghrib
            }
            maghribRaw + mins * MIN_MS
        } else {
            val ishaAngle = method.ishaAngleDeg ?: 17.0
            val directIsha = PanchangEngine.findAltitudeCrossing(
                body = PlannerBody.SUN,
                startMillis = sunset,
                endMillis = sunset + nightAfter / 2L,
                thresholdTrueAltDeg = -ishaAngle,
                rising = false,
                latDeg = latDeg,
                lonDeg = lonDeg,
                elevationMeters = elevationMeters,
            )
            applyHighLatitudeIsha(
                directIsha = directIsha,
                sunset = sunset,
                nightDuration = nightAfter,
                ishaAngleDeg = ishaAngle,
                rule = highLatitudeRule,
            )
        }.coerceAtLeast(maghribRaw)

        val fajrFinal = fajrRaw + clampedAdj.fajrMin * MIN_MS
        val sunriseFinal = sunrise + clampedAdj.sunriseMin * MIN_MS
        val dhuhrFinal = dhuhrRaw + clampedAdj.dhuhrMin * MIN_MS
        val asrFinal = asrRaw + clampedAdj.asrMin * MIN_MS
        val maghribFinal = maghribRaw + clampedAdj.maghribMin * MIN_MS
        val ishaFinal = ishaRaw + clampedAdj.ishaMin * MIN_MS

        // Midnight & Last third of the night (between Maghrib/Sunset and next Fajr/Sunrise)
        val nightEndForThirds = nextSunrise
        val midnightFinal = sunset + (nightEndForThirds - sunset) / 2L
        val lastThirdFinal = nightEndForThirds - (nightEndForThirds - sunset) / 3L

        return DailyPrayerTimes(
            localYear = year,
            localMonth1Based = month1Based,
            localDay = day,
            isJumuah = isJumuah,
            isPolarCondition = false,
            hijriDate = hijri,
            fajrMillis = fajrFinal,
            sunriseMillis = sunriseFinal,
            dhuhrMillis = dhuhrFinal,
            asrMillis = asrFinal,
            maghribMillis = maghribFinal,
            ishaMillis = ishaFinal,
            midnightMillis = midnightFinal,
            lastThirdMillis = lastThirdFinal,
            sehriEndMillis = fajrFinal,
            iftarMillis = maghribFinal,
        )
    }

    private fun applyHighLatitudeFajr(
        directFajr: Long?,
        sunrise: Long,
        nightDuration: Long,
        fajrAngleDeg: Double,
        rule: HighLatitudeRule,
    ): Long {
        if (directFajr != null) return directFajr
        val portionMs = nightPortionMillis(nightDuration, fajrAngleDeg, rule)
        return sunrise - portionMs
    }

    private fun applyHighLatitudeIsha(
        directIsha: Long?,
        sunset: Long,
        nightDuration: Long,
        ishaAngleDeg: Double,
        rule: HighLatitudeRule,
    ): Long {
        if (directIsha != null) return directIsha
        val portionMs = nightPortionMillis(nightDuration, ishaAngleDeg, rule)
        return sunset + portionMs
    }

    private fun nightPortionMillis(
        nightDuration: Long,
        angleDeg: Double,
        rule: HighLatitudeRule,
    ): Long {
        val fraction = when (rule) {
            HighLatitudeRule.ANGLE_BASED -> (angleDeg / 60.0).coerceIn(0.05, 0.5)
            HighLatitudeRule.ONE_SEVENTH -> 1.0 / 7.0
            HighLatitudeRule.MIDDLE_OF_NIGHT -> 0.5
        }
        return kotlin.math.round(nightDuration * fraction).toLong()
    }
}
