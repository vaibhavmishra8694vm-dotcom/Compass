package com.compass.app.utils

import androidx.compose.runtime.Immutable
import java.util.Calendar
import java.util.TimeZone
import kotlin.math.abs
import kotlin.math.floor

/**
 * Cardinal directions used by Dishashool and Chandra Vasa.
 */
enum class DishaDirection(
    val centerDegrees: Double,
    val shortCode: String,
) {
    NORTH(0.0, "N"),
    EAST(90.0, "E"),
    SOUTH(180.0, "S"),
    WEST(270.0, "W"),
}

/**
 * Angular half-width tolerance for the Dishashool travel check and compass dial sector.
 */
enum class DishashoolTolerance(val halfAngleDeg: Double) {
    STRICT(22.5),
    NORMAL(45.0),
    LOOSE(67.5),
}

/**
 * Result of comparing a destination bearing against a Dishashool direction.
 */
enum class DishashoolVerdict {
    APPLIES,
    BORDERLINE,
    DOES_NOT_APPLY,
}

/**
 * Regional Panchang presets (Kashi uses Purnimanta).
 */
enum class PanchangRegionalPreset(
    val monthSystem: HinduMonthSystem,
    val yearSystem: HinduYearSystem,
    val ayanamsa: AyanamsaSystem,
) {
    KASHI(HinduMonthSystem.PURNIMANTA, HinduYearSystem.CHAITRADI, AyanamsaSystem.LAHIRI),
    SOUTH_MAHARASHTRA(HinduMonthSystem.AMANTA, HinduYearSystem.CHAITRADI, AyanamsaSystem.LAHIRI),
    GUJARAT(HinduMonthSystem.AMANTA, HinduYearSystem.KARTIKADI_GUJARATI, AyanamsaSystem.LAHIRI),
}

/**
 * Special lunar-day flags relative to consecutive sunrises.
 */
enum class TithiSpecialFlag {
    NONE,
    KSHAYA,
    VRIDDHI,
}

@Immutable
data class DishashoolInfo(
    val effectiveWeekdaySunday1: Int,
    val direction: DishaDirection,
    val isBeforeSunrise: Boolean,
    val sunriseMillis: Long?,
)

@Immutable
data class ChandraVasaInfo(
    val moonRashiIndex: Int, // 0..11
    val direction: DishaDirection,
    val nextRashiIndex: Int, // 0..11
    val nextDirection: DishaDirection,
    val changeTimeMillis: Long?,
)

@Immutable
data class DishashoolTravelResult(
    val destinationBearingDeg: Double,
    val dishashoolDirection: DishaDirection,
    val angularOffsetDeg: Double,
    val tolerance: DishashoolTolerance,
    val verdict: DishashoolVerdict,
)

@Immutable
data class DishashoolDayForecast(
    val year: Int,
    val month1Based: Int,
    val day: Int,
    val weekdaySunday1: Int,
    val direction: DishaDirection,
    val verdict: DishashoolVerdict,
)

@Immutable
data class GroupedPanchangSpan(
    val span: PanchangSpan,
    val durationMillis: Long,
    val endedBeforeSunrise: Boolean,
    val isUdaya: Boolean,
    val specialFlag: TithiSpecialFlag = TithiSpecialFlag.NONE,
)

@Immutable
data class HinduDaySpanGroup(
    val windowStartMillis: Long,
    val windowEndMillis: Long,
    val beforeSunriseSpans: List<GroupedPanchangSpan>,
    val hinduDaySpans: List<GroupedPanchangSpan>,
)

/**
 * Pure-Kotlin offline engine for Dishashool, Chandra Vasa, travel bearing checks,
 * 7-day travel forecasts, and Hindu-day (sunrise-to-sunrise) Panchang span grouping
 * with Kshaya and Vriddhi tithi detection. Zero Android dependencies.
 */
object DishashoolEngine {

    const val BORDERLINE_MARGIN_DEG = 10.0
    private const val DAY_MS = 86_400_000L

    /**
     * Maps Hindu weekday ([Calendar.SUNDAY]=1 .. [Calendar.SATURDAY]=7) to Dishashool direction:
     * - Mon, Sat -> East
     * - Tue, Wed -> North
     * - Thu -> South
     * - Fri, Sun -> West
     */
    fun directionForWeekday(weekdaySunday1: Int): DishaDirection = when (weekdaySunday1) {
        Calendar.MONDAY, Calendar.SATURDAY -> DishaDirection.EAST
        Calendar.TUESDAY, Calendar.WEDNESDAY -> DishaDirection.NORTH
        Calendar.THURSDAY -> DishaDirection.SOUTH
        Calendar.FRIDAY, Calendar.SUNDAY -> DishaDirection.WEST
        else -> DishaDirection.EAST
    }

    /**
     * Returns the previous weekday in [Calendar.SUNDAY]..[Calendar.SATURDAY].
     */
    fun previousWeekday(weekdaySunday1: Int): Int {
        val clamped = weekdaySunday1.coerceIn(Calendar.SUNDAY, Calendar.SATURDAY)
        return if (clamped == Calendar.SUNDAY) Calendar.SATURDAY else clamped - 1
    }

    /**
     * Returns the active Hindu weekday at [instantMillis].
     * Because the Hindu day changes at local sunrise, instants strictly before [todaySunriseMillis]
     * still belong to the previous weekday.
     */
    fun hinduWeekdayAt(
        instantMillis: Long,
        civilWeekdaySunday1: Int,
        todaySunriseMillis: Long?,
    ): Int {
        val clamped = civilWeekdaySunday1.coerceIn(Calendar.SUNDAY, Calendar.SATURDAY)
        return if (todaySunriseMillis != null && instantMillis < todaySunriseMillis) {
            previousWeekday(clamped)
        } else {
            clamped
        }
    }

    /**
     * Resolves the active Dishashool for [instantMillis] on a civil date with [civilWeekdaySunday1]
     * and local [todaySunriseMillis].
     */
    fun dishashoolAt(
        instantMillis: Long,
        civilWeekdaySunday1: Int,
        todaySunriseMillis: Long?,
    ): DishashoolInfo {
        val beforeSunrise = todaySunriseMillis != null && instantMillis < todaySunriseMillis
        val effectiveWeekday = hinduWeekdayAt(instantMillis, civilWeekdaySunday1, todaySunriseMillis)
        return DishashoolInfo(
            effectiveWeekdaySunday1 = effectiveWeekday,
            direction = directionForWeekday(effectiveWeekday),
            isBeforeSunrise = beforeSunrise,
            sunriseMillis = todaySunriseMillis,
        )
    }

    /**
     * Maps sidereal Moon Rashi index (0=Mesha .. 11=Meena) to Chandra Vasa direction:
     * - Mesha (0), Simha (4), Dhanu (8) -> East
     * - Vrishabha (1), Kanya (5), Makara (9) -> South
     * - Mithuna (2), Tula (6), Kumbha (10) -> West
     * - Karka (3), Vrishchika (7), Meena (11) -> North
     */
    fun chandraVasaForRashi(rashiIndex0To11: Int): DishaDirection {
        val norm = ((rashiIndex0To11 % 12) + 12) % 12
        return when (norm % 4) {
            0 -> DishaDirection.EAST
            1 -> DishaDirection.SOUTH
            2 -> DishaDirection.WEST
            else -> DishaDirection.NORTH
        }
    }

    /**
     * Computes Chandra Vasa at [referenceMillis] along with the exact instant when the Moon
     * enters the next sidereal rashi (changing Chandra Vasa).
     */
    fun computeChandraVasaAt(
        referenceMillis: Long,
        ayanamsa: AyanamsaSystem = AyanamsaSystem.LAHIRI,
    ): ChandraVasaInfo {
        val moonSid = PanchangEngine.moonSiderealLongitudeDeg(referenceMillis, ayanamsa)
        val rashiIdx = floor(moonSid / 30.0).toInt().coerceIn(0, 11)
        val nextRashiIdx = (rashiIdx + 1) % 12
        val targetDeg = nextRashiIdx * 30.0
        val changeMs = PanchangEngine.findForwardAngleCrossingMillis(
            startMillis = referenceMillis,
            endMillis = referenceMillis + 4L * DAY_MS,
            targetDeg = targetDeg,
            stepMillis = 30L * 60_000L,
            precisionMillis = 30_000L,
            evalDeg = { t -> PanchangEngine.moonSiderealLongitudeDeg(t, ayanamsa) },
        )
        return ChandraVasaInfo(
            moonRashiIndex = rashiIdx,
            direction = chandraVasaForRashi(rashiIdx),
            nextRashiIndex = nextRashiIdx,
            nextDirection = chandraVasaForRashi(nextRashiIdx),
            changeTimeMillis = changeMs,
        )
    }

    /**
     * Shortest unsigned angular separation in [0.0, 180.0] between two bearings in degrees,
     * safely handling 359° / 0° wraparound.
     */
    fun angularDistanceDeg(bearingADeg: Double, bearingBDeg: Double): Double {
        val a = ((bearingADeg % 360.0) + 360.0) % 360.0
        val b = ((bearingBDeg % 360.0) + 360.0) % 360.0
        val diff = abs(a - b)
        return if (diff > 180.0) 360.0 - diff else diff
    }

    /**
     * Returns true when [bearingDeg] falls inside the Dishashool sector centered at
     * [direction.centerDegrees] with half-width [tolerance.halfAngleDeg], handling 0°/360° wraparound.
     */
    fun isBearingInSector(
        bearingDeg: Double,
        direction: DishaDirection,
        tolerance: DishashoolTolerance = DishashoolTolerance.NORMAL,
    ): Boolean = angularDistanceDeg(bearingDeg, direction.centerDegrees) <= tolerance.halfAngleDeg

    /**
     * Evaluates a travel bearing against a Dishashool direction and tolerance:
     * - [DishashoolVerdict.APPLIES]: within tolerance (`offset <= halfAngleDeg`)
     * - [DishashoolVerdict.BORDERLINE]: within [BORDERLINE_MARGIN_DEG] (10°) outside the tolerance edge
     * - [DishashoolVerdict.DOES_NOT_APPLY]: beyond `halfAngleDeg + 10°`
     */
    fun evaluateTravelCheck(
        destinationBearingDeg: Double,
        dishashoolDirection: DishaDirection,
        tolerance: DishashoolTolerance = DishashoolTolerance.NORMAL,
    ): DishashoolTravelResult {
        val normBearing = ((destinationBearingDeg % 360.0) + 360.0) % 360.0
        val offset = angularDistanceDeg(normBearing, dishashoolDirection.centerDegrees)
        val verdict = when {
            offset <= tolerance.halfAngleDeg -> DishashoolVerdict.APPLIES
            offset <= tolerance.halfAngleDeg + BORDERLINE_MARGIN_DEG -> DishashoolVerdict.BORDERLINE
            else -> DishashoolVerdict.DOES_NOT_APPLY
        }
        return DishashoolTravelResult(
            destinationBearingDeg = normBearing,
            dishashoolDirection = dishashoolDirection,
            angularOffsetDeg = offset,
            tolerance = tolerance,
            verdict = verdict,
        )
    }

    /**
     * Builds the 7-day ("This week") Dishashool forecast starting on ([startYear], [startMonth1Based], [startDay])
     * for [destinationBearingDeg] and [tolerance].
     */
    fun buildWeeklyForecast(
        startYear: Int,
        startMonth1Based: Int,
        startDay: Int,
        destinationBearingDeg: Double,
        tolerance: DishashoolTolerance = DishashoolTolerance.NORMAL,
        timeZone: TimeZone = TimeZone.getDefault(),
    ): List<DishashoolDayForecast> {
        val cal = Calendar.getInstance(timeZone).apply {
            clear()
            set(startYear, startMonth1Based - 1, startDay, 12, 0, 0)
        }
        val list = ArrayList<DishashoolDayForecast>(7)
        for (i in 0 until 7) {
            val wd = cal.get(Calendar.DAY_OF_WEEK)
            val dir = directionForWeekday(wd)
            val res = evaluateTravelCheck(destinationBearingDeg, dir, tolerance)
            list.add(
                DishashoolDayForecast(
                    year = cal.get(Calendar.YEAR),
                    month1Based = cal.get(Calendar.MONTH) + 1,
                    day = cal.get(Calendar.DAY_OF_MONTH),
                    weekdaySunday1 = wd,
                    direction = dir,
                    verdict = res.verdict,
                ),
            )
            cal.add(Calendar.DAY_OF_MONTH, 1)
        }
        return list
    }

    /**
     * Groups Panchang spans around the Hindu day `[sunriseMillis, nextSunriseMillis)`:
     * - Spans ending at or before `sunriseMillis` go into [HinduDaySpanGroup.beforeSunriseSpans].
     * - Spans overlapping `[sunriseMillis, nextSunriseMillis)` go into [HinduDaySpanGroup.hinduDaySpans].
     * - Computes exact duration for each span.
     * - When [detectTithiFlags] is true, detects:
     *   - [TithiSpecialFlag.KSHAYA]: starts strictly after `sunriseMillis` and ends at or before `nextSunriseMillis` (no sunrise inside it).
     *   - [TithiSpecialFlag.VRIDDHI]: spans two sunrises (`prevSunriseMillis` & `sunriseMillis`, OR `sunriseMillis` & `nextSunriseMillis`).
     */
    fun groupSpansForHinduDay(
        spans: List<PanchangSpan>,
        sunriseMillis: Long,
        nextSunriseMillis: Long,
        prevSunriseMillis: Long? = null,
        detectTithiFlags: Boolean = false,
    ): HinduDaySpanGroup {
        val sorted = spans.sortedBy { it.startMillis }
        val beforeSunrise = mutableListOf<GroupedPanchangSpan>()
        val duringHinduDay = mutableListOf<GroupedPanchangSpan>()

        for (span in sorted) {
            val duration = (span.endMillis - span.startMillis).coerceAtLeast(0L)
            if (span.endMillis <= sunriseMillis) {
                beforeSunrise.add(
                    GroupedPanchangSpan(
                        span = span,
                        durationMillis = duration,
                        endedBeforeSunrise = true,
                        isUdaya = false,
                        specialFlag = TithiSpecialFlag.NONE,
                    ),
                )
            } else if (span.startMillis < nextSunriseMillis) {
                val isUdaya = span.startMillis <= sunriseMillis && span.endMillis > sunriseMillis
                val flag = if (detectTithiFlags) {
                    detectTithiSpecialFlag(
                        span = span,
                        prevSunriseMillis = prevSunriseMillis,
                        sunriseMillis = sunriseMillis,
                        nextSunriseMillis = nextSunriseMillis,
                    )
                } else {
                    TithiSpecialFlag.NONE
                }
                duringHinduDay.add(
                    GroupedPanchangSpan(
                        span = span,
                        durationMillis = duration,
                        endedBeforeSunrise = false,
                        isUdaya = isUdaya,
                        specialFlag = flag,
                    ),
                )
            }
        }

        return HinduDaySpanGroup(
            windowStartMillis = sunriseMillis,
            windowEndMillis = nextSunriseMillis,
            beforeSunriseSpans = beforeSunrise,
            hinduDaySpans = duringHinduDay,
        )
    }

    /**
     * Pure Kshaya / Vriddhi classifier for a single Tithi span relative to consecutive sunrises.
     */
    fun detectTithiSpecialFlag(
        span: PanchangSpan,
        prevSunriseMillis: Long?,
        sunriseMillis: Long,
        nextSunriseMillis: Long,
    ): TithiSpecialFlag {
        val isKshaya = span.startMillis > sunriseMillis && span.endMillis <= nextSunriseMillis
        if (isKshaya) return TithiSpecialFlag.KSHAYA

        val spansTodayAndNext = span.startMillis <= sunriseMillis && span.endMillis > nextSunriseMillis
        val spansPrevAndToday = prevSunriseMillis != null &&
            span.startMillis <= prevSunriseMillis &&
            span.endMillis > sunriseMillis
        if (spansTodayAndNext || spansPrevAndToday) return TithiSpecialFlag.VRIDDHI

        return TithiSpecialFlag.NONE
    }
}
