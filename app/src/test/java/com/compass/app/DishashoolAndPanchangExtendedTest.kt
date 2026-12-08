package com.compass.app

import com.compass.app.data.TimeFormat
import com.compass.app.utils.AyanamsaSystem
import com.compass.app.utils.DishaDirection
import com.compass.app.utils.DishashoolEngine
import com.compass.app.utils.DishashoolTolerance
import com.compass.app.utils.DishashoolVerdict
import com.compass.app.utils.Formatters
import com.compass.app.utils.HinduMonthSystem
import com.compass.app.utils.HinduYearSystem
import com.compass.app.utils.Paksha
import com.compass.app.utils.PanchangEngine
import com.compass.app.utils.PanchangRegionalPreset
import com.compass.app.utils.PanchangSpan
import com.compass.app.utils.TithiSpecialFlag
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone

class DishashoolAndPanchangExtendedTest {

    @Test
    fun weekdayToDishashoolDirection_allSevenDaysMatchTradition() {
        assertEquals(DishaDirection.EAST, DishashoolEngine.directionForWeekday(Calendar.MONDAY))
        assertEquals(DishaDirection.NORTH, DishashoolEngine.directionForWeekday(Calendar.TUESDAY))
        assertEquals(DishaDirection.NORTH, DishashoolEngine.directionForWeekday(Calendar.WEDNESDAY))
        assertEquals(DishaDirection.SOUTH, DishashoolEngine.directionForWeekday(Calendar.THURSDAY))
        assertEquals(DishaDirection.WEST, DishashoolEngine.directionForWeekday(Calendar.FRIDAY))
        assertEquals(DishaDirection.EAST, DishashoolEngine.directionForWeekday(Calendar.SATURDAY))
        assertEquals(DishaDirection.WEST, DishashoolEngine.directionForWeekday(Calendar.SUNDAY))
    }

    @Test
    fun hinduWeekdayAt_beforeAndAfterSunrise_switchesAtSunrise() {
        val sunrise = 1_700_000_000_000L
        val oneHour = 3_600_000L

        // Tuesday before sunrise -> Monday (East)
        val beforeTuesdaySunrise = DishashoolEngine.dishashoolAt(
            instantMillis = sunrise - oneHour,
            civilWeekdaySunday1 = Calendar.TUESDAY,
            todaySunriseMillis = sunrise,
        )
        assertTrue(beforeTuesdaySunrise.isBeforeSunrise)
        assertEquals(Calendar.MONDAY, beforeTuesdaySunrise.effectiveWeekdaySunday1)
        assertEquals(DishaDirection.EAST, beforeTuesdaySunrise.direction)

        // Tuesday at exact sunrise -> Tuesday (North)
        val atTuesdaySunrise = DishashoolEngine.dishashoolAt(
            instantMillis = sunrise,
            civilWeekdaySunday1 = Calendar.TUESDAY,
            todaySunriseMillis = sunrise,
        )
        assertFalse(atTuesdaySunrise.isBeforeSunrise)
        assertEquals(Calendar.TUESDAY, atTuesdaySunrise.effectiveWeekdaySunday1)
        assertEquals(DishaDirection.NORTH, atTuesdaySunrise.direction)

        // Sunday before sunrise -> wraps to Saturday (East)
        val beforeSundaySunrise = DishashoolEngine.dishashoolAt(
            instantMillis = sunrise - 1_000L,
            civilWeekdaySunday1 = Calendar.SUNDAY,
            todaySunriseMillis = sunrise,
        )
        assertTrue(beforeSundaySunrise.isBeforeSunrise)
        assertEquals(Calendar.SATURDAY, beforeSundaySunrise.effectiveWeekdaySunday1)
        assertEquals(DishaDirection.EAST, beforeSundaySunrise.direction)
    }

    @Test
    fun bearingInSector_handlesNorthWraparoundAcrossAllTolerances() {
        // Strict (±22.5°) around North (0°)
        assertTrue(DishashoolEngine.isBearingInSector(0.0, DishaDirection.NORTH, DishashoolTolerance.STRICT))
        assertTrue(DishashoolEngine.isBearingInSector(22.5, DishaDirection.NORTH, DishashoolTolerance.STRICT))
        assertTrue(DishashoolEngine.isBearingInSector(337.5, DishaDirection.NORTH, DishashoolTolerance.STRICT))
        assertTrue(DishashoolEngine.isBearingInSector(359.5, DishaDirection.NORTH, DishashoolTolerance.STRICT))
        assertFalse(DishashoolEngine.isBearingInSector(23.0, DishaDirection.NORTH, DishashoolTolerance.STRICT))
        assertFalse(DishashoolEngine.isBearingInSector(337.0, DishaDirection.NORTH, DishashoolTolerance.STRICT))

        // Normal (±45°) around North (0°)
        assertTrue(DishashoolEngine.isBearingInSector(45.0, DishaDirection.NORTH, DishashoolTolerance.NORMAL))
        assertTrue(DishashoolEngine.isBearingInSector(315.0, DishaDirection.NORTH, DishashoolTolerance.NORMAL))
        assertFalse(DishashoolEngine.isBearingInSector(46.0, DishaDirection.NORTH, DishashoolTolerance.NORMAL))
        assertFalse(DishashoolEngine.isBearingInSector(314.0, DishaDirection.NORTH, DishashoolTolerance.NORMAL))

        // Loose (±67.5°) around North (0°)
        assertTrue(DishashoolEngine.isBearingInSector(67.5, DishaDirection.NORTH, DishashoolTolerance.LOOSE))
        assertTrue(DishashoolEngine.isBearingInSector(292.5, DishaDirection.NORTH, DishashoolTolerance.LOOSE))
        assertFalse(DishashoolEngine.isBearingInSector(68.0, DishaDirection.NORTH, DishashoolTolerance.LOOSE))
        assertFalse(DishashoolEngine.isBearingInSector(292.0, DishaDirection.NORTH, DishashoolTolerance.LOOSE))
    }

    @Test
    fun evaluateTravelCheck_appliesBorderlineAndClearStates() {
        // North with Normal (±45°), borderline band is (45°, 55°]
        val applies = DishashoolEngine.evaluateTravelCheck(355.0, DishaDirection.NORTH, DishashoolTolerance.NORMAL)
        assertEquals(DishashoolVerdict.APPLIES, applies.verdict)

        val borderlineRight = DishashoolEngine.evaluateTravelCheck(50.0, DishaDirection.NORTH, DishashoolTolerance.NORMAL)
        assertEquals(DishashoolVerdict.BORDERLINE, borderlineRight.verdict)

        val borderlineLeftWrap = DishashoolEngine.evaluateTravelCheck(308.0, DishaDirection.NORTH, DishashoolTolerance.NORMAL)
        assertEquals(DishashoolVerdict.BORDERLINE, borderlineLeftWrap.verdict)

        val borderlineEdge = DishashoolEngine.evaluateTravelCheck(55.0, DishaDirection.NORTH, DishashoolTolerance.NORMAL)
        assertEquals(DishashoolVerdict.BORDERLINE, borderlineEdge.verdict)

        val clear = DishashoolEngine.evaluateTravelCheck(55.5, DishaDirection.NORTH, DishashoolTolerance.NORMAL)
        assertEquals(DishashoolVerdict.DOES_NOT_APPLY, clear.verdict)

        val opposite = DishashoolEngine.evaluateTravelCheck(180.0, DishaDirection.NORTH, DishashoolTolerance.NORMAL)
        assertEquals(DishashoolVerdict.DOES_NOT_APPLY, opposite.verdict)
    }

    @Test
    fun chandraVasaForRashi_allTwelveRashisMapCorrectly() {
        val expected = listOf(
            DishaDirection.EAST,  // 0 Mesha
            DishaDirection.SOUTH, // 1 Vrishabha
            DishaDirection.WEST,  // 2 Mithuna
            DishaDirection.NORTH, // 3 Karka
            DishaDirection.EAST,  // 4 Simha
            DishaDirection.SOUTH, // 5 Kanya
            DishaDirection.WEST,  // 6 Tula
            DishaDirection.NORTH, // 7 Vrishchika
            DishaDirection.EAST,  // 8 Dhanu
            DishaDirection.SOUTH, // 9 Makara
            DishaDirection.WEST,  // 10 Kumbha
            DishaDirection.NORTH, // 11 Meena
        )
        expected.forEachIndexed { rashiIdx, dir ->
            assertEquals("Rashi $rashiIdx", dir, DishashoolEngine.chandraVasaForRashi(rashiIdx))
        }
    }

    @Test
    fun groupSpansForHinduDay_beforeSunriseAndDurationAndKshayaAndVriddhi() {
        val hour = 3_600_000L
        val minute = 60_000L
        val prevSunrise = 1_700_000_000_000L
        val sunrise = prevSunrise + 24L * hour
        val nextSunrise = sunrise + 24L * hour

        // 1. Span ending before sunrise -> collapsed in beforeSunriseSpans
        val preSpan = PanchangSpan(
            index = 10,
            startMillis = sunrise - 22L * hour,
            endMillis = sunrise - 1L * hour,
        )
        // 2. Udaya span lasting 25 h 30 m (normal, starts before sunrise and ends before nextSunrise? Let's make a normal Udaya + Kshaya scenario)
        val udayaNormal = PanchangSpan(
            index = 11,
            startMillis = sunrise - 1L * hour,
            endMillis = sunrise + 2L * hour,
        )
        // 3. Kshaya tithi: starts strictly after sunrise and ends before nextSunrise (no sunrise inside it)
        val kshayaSpan = PanchangSpan(
            index = 12,
            startMillis = sunrise + 2L * hour,
            endMillis = sunrise + 21L * hour,
        )
        // 4. Span starting during Hindu day and continuing past nextSunrise (25 h 30 m duration)
        val trailingSpan = PanchangSpan(
            index = 13,
            startMillis = sunrise + 21L * hour,
            endMillis = sunrise + 21L * hour + 25L * hour + 30L * minute,
        )

        val group = DishashoolEngine.groupSpansForHinduDay(
            spans = listOf(preSpan, udayaNormal, kshayaSpan, trailingSpan),
            sunriseMillis = sunrise,
            nextSunriseMillis = nextSunrise,
            prevSunriseMillis = prevSunrise,
            detectTithiFlags = true,
        )

        assertEquals(1, group.beforeSunriseSpans.size)
        assertTrue(group.beforeSunriseSpans[0].endedBeforeSunrise)
        assertEquals(10, group.beforeSunriseSpans[0].span.index)
        assertEquals(21L * hour, group.beforeSunriseSpans[0].durationMillis)

        assertEquals(3, group.hinduDaySpans.size)
        assertTrue(group.hinduDaySpans[0].isUdaya)
        assertEquals(TithiSpecialFlag.NONE, group.hinduDaySpans[0].specialFlag)

        // Kshaya detected on index 12
        assertEquals(12, group.hinduDaySpans[1].span.index)
        assertEquals(TithiSpecialFlag.KSHAYA, group.hinduDaySpans[1].specialFlag)

        // Duration formatting "25 h 30 m" on index 13
        assertEquals(25L * hour + 30L * minute, group.hinduDaySpans[2].durationMillis)
        assertEquals("25 h 30 m", Formatters.formatDurationSpacedHoursMinutes(group.hinduDaySpans[2].durationMillis))

        // Vriddhi tithi: spans both today's sunrise and nextSunrise (26 hours long)
        val vriddhiTodayNext = PanchangSpan(
            index = 14,
            startMillis = sunrise - 1L * hour,
            endMillis = nextSunrise + 1L * hour,
        )
        assertEquals(
            TithiSpecialFlag.VRIDDHI,
            DishashoolEngine.detectTithiSpecialFlag(vriddhiTodayNext, prevSunrise, sunrise, nextSunrise),
        )

        // Vriddhi tithi: spans prevSunrise and today's sunrise
        val vriddhiPrevToday = PanchangSpan(
            index = 15,
            startMillis = prevSunrise - 1L * hour,
            endMillis = sunrise + 1L * hour,
        )
        assertEquals(
            TithiSpecialFlag.VRIDDHI,
            DishashoolEngine.detectTithiSpecialFlag(vriddhiPrevToday, prevSunrise, sunrise, nextSunrise),
        )
    }

    @Test
    fun monthNaming_dec7_2026KrishnaPaksha_amantaKartika_purnimantaMargashirsha() {
        val ist = TimeZone.getTimeZone("Asia/Kolkata")
        // Varanasi (Kashi) coordinates on 7 Dec 2026 (2 days before 9 Dec 2026 New Moon -> Krishna Paksha)
        val lat = 25.3176
        val lon = 82.9739

        val amanta = PanchangEngine.computeDailyPanchang(
            latDeg = lat,
            lonDeg = lon,
            elevationMeters = 80.0,
            year = 2026,
            month1Based = 12,
            day = 7,
            timeZone = ist,
            ayanamsa = AyanamsaSystem.LAHIRI,
            monthSystem = HinduMonthSystem.AMANTA,
            yearSystem = HinduYearSystem.CHAITRADI,
        )
        val purnimanta = PanchangEngine.computeDailyPanchang(
            latDeg = lat,
            lonDeg = lon,
            elevationMeters = 80.0,
            year = 2026,
            month1Based = 12,
            day = 7,
            timeZone = ist,
            ayanamsa = AyanamsaSystem.LAHIRI,
            monthSystem = HinduMonthSystem.PURNIMANTA,
            yearSystem = HinduYearSystem.CHAITRADI,
        )

        assertEquals(Paksha.KRISHNA, amanta.hinduDate.paksha)
        assertEquals(Paksha.KRISHNA, purnimanta.hinduDate.paksha)
        // 7 = Kartika, 8 = Margashirsha
        assertEquals(7, amanta.hinduDate.monthIndex)
        assertEquals(8, purnimanta.hinduDate.monthIndex)
        assertEquals(7, amanta.hinduDate.amantaMonthIndex)
        assertEquals(8, amanta.hinduDate.purnimantaMonthIndex)
        assertEquals(HinduMonthSystem.PURNIMANTA, PanchangRegionalPreset.KASHI.monthSystem)
    }

    @Test
    fun monthNaming_shuklaPaksha_sameNameInBothAmantaAndPurnimanta() {
        val ist = TimeZone.getTimeZone("Asia/Kolkata")
        // 15 Dec 2026 (~6 days after 9 Dec 2026 New Moon -> Shukla Paksha of Margashirsha)
        val amanta = PanchangEngine.computeDailyPanchang(
            latDeg = 25.3176,
            lonDeg = 82.9739,
            elevationMeters = 80.0,
            year = 2026,
            month1Based = 12,
            day = 15,
            timeZone = ist,
            ayanamsa = AyanamsaSystem.LAHIRI,
            monthSystem = HinduMonthSystem.AMANTA,
            yearSystem = HinduYearSystem.CHAITRADI,
        )
        val purnimanta = PanchangEngine.computeDailyPanchang(
            latDeg = 25.3176,
            lonDeg = 82.9739,
            elevationMeters = 80.0,
            year = 2026,
            month1Based = 12,
            day = 15,
            timeZone = ist,
            ayanamsa = AyanamsaSystem.LAHIRI,
            monthSystem = HinduMonthSystem.PURNIMANTA,
            yearSystem = HinduYearSystem.CHAITRADI,
        )

        assertEquals(Paksha.SHUKLA, amanta.hinduDate.paksha)
        assertNotNull(amanta.hinduDate.monthIndex)
        assertEquals(amanta.hinduDate.monthIndex, purnimanta.hinduDate.monthIndex)
        assertEquals(amanta.hinduDate.amantaMonthIndex, amanta.hinduDate.purnimantaMonthIndex)
    }

    @Test
    fun weeklyForecastAndRelativeClockFormatting_workCorrectly() {
        val utc = TimeZone.getTimeZone("UTC")
        // 7 Dec 2026 is Monday; travel bearing East (90°)
        val week = DishashoolEngine.buildWeeklyForecast(
            startYear = 2026,
            startMonth1Based = 12,
            startDay = 7,
            destinationBearingDeg = 90.0,
            tolerance = DishashoolTolerance.NORMAL,
            timeZone = utc,
        )
        assertEquals(7, week.size)
        // Monday & Saturday are East -> APPLIES; all other 5 days are DOES_NOT_APPLY
        assertEquals(DishashoolVerdict.APPLIES, week[0].verdict) // Mon
        assertEquals(DishashoolVerdict.DOES_NOT_APPLY, week[1].verdict) // Tue
        assertEquals(DishashoolVerdict.DOES_NOT_APPLY, week[2].verdict) // Wed
        assertEquals(DishashoolVerdict.DOES_NOT_APPLY, week[3].verdict) // Thu
        assertEquals(DishashoolVerdict.DOES_NOT_APPLY, week[4].verdict) // Fri
        assertEquals(DishashoolVerdict.APPLIES, week[5].verdict) // Sat
        assertEquals(DishashoolVerdict.DOES_NOT_APPLY, week[6].verdict) // Sun

        // Relative day clock formatting
        val calRef = Calendar.getInstance(utc).apply {
            clear()
            set(2026, Calendar.DECEMBER, 7, 12, 0, 0)
        }
        val calTomorrow = Calendar.getInstance(utc).apply {
            clear()
            set(2026, Calendar.DECEMBER, 8, 7, 15, 0)
        }
        val calYesterday = Calendar.getInstance(utc).apply {
            clear()
            set(2026, Calendar.DECEMBER, 6, 22, 45, 0)
        }
        assertEquals(
            "Today 12:00",
            Formatters.formatRelativeDayClockTime(calRef.timeInMillis, calRef.timeInMillis, TimeFormat.HOUR_24, utc, locale = Locale.US),
        )
        assertEquals(
            "Tomorrow 07:15",
            Formatters.formatRelativeDayClockTime(calTomorrow.timeInMillis, calRef.timeInMillis, TimeFormat.HOUR_24, utc, locale = Locale.US),
        )
        assertEquals(
            "Yesterday 22:45",
            Formatters.formatRelativeDayClockTime(calYesterday.timeInMillis, calRef.timeInMillis, TimeFormat.HOUR_24, utc, locale = Locale.US),
        )
    }
}
