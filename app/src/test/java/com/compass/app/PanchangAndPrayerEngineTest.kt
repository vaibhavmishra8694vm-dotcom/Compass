package com.compass.app

import com.compass.app.utils.AsrJuristicSchool
import com.compass.app.utils.AyanamsaSystem
import com.compass.app.utils.ChoghadiyaType
import com.compass.app.utils.HighLatitudeRule
import com.compass.app.utils.HinduMonthSystem
import com.compass.app.utils.HinduYearSystem
import com.compass.app.utils.PanchangEngine
import com.compass.app.utils.PlannerAstronomy
import com.compass.app.utils.PrayerCalculationMethod
import com.compass.app.utils.PrayerTimesEngine
import com.compass.app.utils.WorldCitiesCatalog
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone
import kotlin.math.abs

class PanchangAndPrayerEngineTest {

    private fun utcMillis(year: Int, month1Based: Int, day: Int, hour: Int, minute: Int = 0): Long {
        val cal = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
            clear()
            set(year, month1Based - 1, day, hour, minute, 0)
            set(Calendar.MILLISECOND, 0)
        }
        return cal.timeInMillis
    }

    @Test
    fun tithiBoundaries_april2024NewMoonAndFullMoon_withinTenMinutes() {
        // Known New Moon: 8 April 2024 ~18:21 UTC (end of Amavasya / Tithi 30)
        val probeBeforeNewMoon = utcMillis(2024, 4, 8, 12, 0)
        val amavasyaSpan = PanchangEngine.computeTithiSpanAt(probeBeforeNewMoon)
        assertEquals("Expected Amavasya (tithi 30) before New Moon", 30, amavasyaSpan.index)
        val expectedNewMoonMs = utcMillis(2024, 4, 8, 18, 21)
        val newMoonErrMin = abs(amavasyaSpan.endMillis - expectedNewMoonMs) / 60_000.0
        assertTrue(
            "Amavasya end (New Moon) error was ${"%.2f".format(newMoonErrMin)} min (must be <= 10 min)",
            newMoonErrMin <= 10.0,
        )

        // Known Full Moon: 23 April 2024 ~23:49 UTC (end of Purnima / Tithi 15)
        val probeBeforeFullMoon = utcMillis(2024, 4, 23, 18, 0)
        val purnimaSpan = PanchangEngine.computeTithiSpanAt(probeBeforeFullMoon)
        assertEquals("Expected Purnima (tithi 15) before Full Moon", 15, purnimaSpan.index)
        val expectedFullMoonMs = utcMillis(2024, 4, 23, 23, 49)
        val fullMoonErrMin = abs(purnimaSpan.endMillis - expectedFullMoonMs) / 60_000.0
        assertTrue(
            "Purnima end (Full Moon) error was ${"%.2f".format(fullMoonErrMin)} min (must be <= 10 min)",
            fullMoonErrMin <= 10.0,
        )
    }

    @Test
    fun lahiriAyanamsa_j2000And2026_withinTolerance() {
        val ayJ2000 = PanchangEngine.ayanamsaDeg(2_451_545.0, AyanamsaSystem.LAHIRI)
        assertEquals(23.853, ayJ2000, 0.05)

        val jd2026 = PlannerAstronomy.jdTTFromJdUT(
            PlannerAstronomy.julianDateFromMillis(utcMillis(2026, 1, 1, 0, 0)),
        )
        val ay2026 = PanchangEngine.ayanamsaDeg(jd2026, AyanamsaSystem.LAHIRI)
        assertEquals(24.216, ay2026, 0.05)
    }

    @Test
    fun makarSankranti_2020To2035_alwaysBetweenJan13AndJan16() {
        val ist = TimeZone.getTimeZone("Asia/Kolkata")
        for (year in 2020..2035) {
            val ms = PanchangEngine.findSankrantiInYear(year, rashiIndex = 9, ayanamsa = AyanamsaSystem.LAHIRI)
            val cal = Calendar.getInstance(ist).apply { timeInMillis = ms }
            assertEquals("Year mismatch for $year", year, cal.get(Calendar.YEAR))
            assertEquals("Makar Sankranti must be in January for $year", Calendar.JANUARY, cal.get(Calendar.MONTH))
            val day = cal.get(Calendar.DAY_OF_MONTH)
            assertTrue(
                "Makar Sankranti in $year fell on Jan $day (expected 13..16)",
                day in 13..16,
            )
            val sidLon = PanchangEngine.sunSiderealLongitudeDeg(ms, AyanamsaSystem.LAHIRI)
            assertTrue(
                "Sidereal sun at Makar Sankranti $year was $sidLon (expected ~270°)",
                abs(PlannerAstronomy.shortestSignedDeltaDeg(270.0, sidLon)) < 0.05,
            )
        }
    }

    @Test
    fun hinduYear_chaitraShukla1_2024_andJan1_2025_andKartikadi() {
        val ist = TimeZone.getTimeZone("Asia/Kolkata")
        val delhiLat = 28.6139
        val delhiLon = 77.2090

        // 8 April 2024 (before Chaitra Shukla 1) -> Vikram 2080, Shaka 1945
        val apr8 = PanchangEngine.computeDailyPanchang(
            2024, 4, 8, delhiLat, delhiLon,
            ayanamsa = AyanamsaSystem.LAHIRI,
            monthSystem = HinduMonthSystem.AMANTA,
            yearSystem = HinduYearSystem.CHAITRADI,
            timeZone = ist,
        )
        assertEquals(2080, apr8.hinduDate.vikramSamvat)
        assertEquals(1945, apr8.hinduDate.shakaYear)

        // 9 April 2024 (Chaitra Shukla 1) -> Vikram 2081, Shaka 1946
        val apr9 = PanchangEngine.computeDailyPanchang(
            2024, 4, 9, delhiLat, delhiLon,
            ayanamsa = AyanamsaSystem.LAHIRI,
            monthSystem = HinduMonthSystem.AMANTA,
            yearSystem = HinduYearSystem.CHAITRADI,
            timeZone = ist,
        )
        assertEquals(2081, apr9.hinduDate.vikramSamvat)
        assertEquals(1946, apr9.hinduDate.shakaYear)
        assertEquals(0, apr9.hinduDate.monthIndex) // Chaitra

        // 1 January 2025 -> still Vikram 2081, Shaka 1946
        val jan1 = PanchangEngine.computeDailyPanchang(
            2025, 1, 1, delhiLat, delhiLon,
            ayanamsa = AyanamsaSystem.LAHIRI,
            monthSystem = HinduMonthSystem.AMANTA,
            yearSystem = HinduYearSystem.CHAITRADI,
            timeZone = ist,
        )
        assertEquals(2081, jan1.hinduDate.vikramSamvat)
        assertEquals(1946, jan1.hinduDate.shakaYear)

        // Gujarati Kartikadi Vikram Samvat changes on Kartika Shukla 1 (Nov 2, 2024)
        val apr9Guj = PanchangEngine.computeDailyPanchang(
            2024, 4, 9, delhiLat, delhiLon,
            yearSystem = HinduYearSystem.KARTIKADI_GUJARATI,
            timeZone = ist,
        )
        assertEquals(2080, apr9Guj.hinduDate.vikramSamvat)
        val nov5Guj = PanchangEngine.computeDailyPanchang(
            2024, 11, 5, delhiLat, delhiLon,
            yearSystem = HinduYearSystem.KARTIKADI_GUJARATI,
            timeZone = ist,
        )
        assertEquals(2081, nov5Guj.hinduDate.vikramSamvat)
        val jan1Guj = PanchangEngine.computeDailyPanchang(
            2025, 1, 1, delhiLat, delhiLon,
            yearSystem = HinduYearSystem.KARTIKADI_GUJARATI,
            timeZone = ist,
        )
        assertEquals(2081, jan1Guj.hinduDate.vikramSamvat)
    }

    @Test
    fun muhuratAndChoghadiya_0600To1800_allSevenWeekdays() {
        val sunrise = utcMillis(2025, 3, 20, 6, 0)
        val sunset = utcMillis(2025, 3, 20, 18, 0)
        val nextSunrise = utcMillis(2025, 3, 21, 6, 0)
        val partMs = 90L * 60_000L // 12h / 8 = 1.5h

        // Expected 1-based parts for Sun..Sat (Calendar.SUNDAY=1 .. SATURDAY=7)
        val expectedRahuPart = mapOf(
            Calendar.SUNDAY to 8,
            Calendar.MONDAY to 2,
            Calendar.TUESDAY to 7,
            Calendar.WEDNESDAY to 5,
            Calendar.THURSDAY to 6,
            Calendar.FRIDAY to 4,
            Calendar.SATURDAY to 3,
        )
        val expectedYamaPart = mapOf(
            Calendar.SUNDAY to 5,
            Calendar.MONDAY to 4,
            Calendar.TUESDAY to 3,
            Calendar.WEDNESDAY to 2,
            Calendar.THURSDAY to 1,
            Calendar.FRIDAY to 7,
            Calendar.SATURDAY to 6,
        )
        val expectedGulikaPart = mapOf(
            Calendar.SUNDAY to 7,
            Calendar.MONDAY to 6,
            Calendar.TUESDAY to 5,
            Calendar.WEDNESDAY to 4,
            Calendar.THURSDAY to 3,
            Calendar.FRIDAY to 2,
            Calendar.SATURDAY to 1,
        )
        val expectedDayStart = mapOf(
            Calendar.SUNDAY to ChoghadiyaType.UDVEG,
            Calendar.MONDAY to ChoghadiyaType.AMRIT,
            Calendar.TUESDAY to ChoghadiyaType.ROG,
            Calendar.WEDNESDAY to ChoghadiyaType.LABH,
            Calendar.THURSDAY to ChoghadiyaType.SHUBH,
            Calendar.FRIDAY to ChoghadiyaType.CHAR,
            Calendar.SATURDAY to ChoghadiyaType.KAAL,
        )
        val expectedNightStart = mapOf(
            Calendar.SUNDAY to ChoghadiyaType.SHUBH,
            Calendar.MONDAY to ChoghadiyaType.CHAR,
            Calendar.TUESDAY to ChoghadiyaType.KAAL,
            Calendar.WEDNESDAY to ChoghadiyaType.UDVEG,
            Calendar.THURSDAY to ChoghadiyaType.AMRIT,
            Calendar.FRIDAY to ChoghadiyaType.ROG,
            Calendar.SATURDAY to ChoghadiyaType.LABH,
        )

        for (wd in Calendar.SUNDAY..Calendar.SATURDAY) {
            val m = PanchangEngine.computeMuhuratFromSunTimes(wd, sunrise, sunset, nextSunrise)
            assertFalse(m.isPolarCondition)

            val rahu = requireNotNull(m.rahuKaal)
            val expRahu = expectedRahuPart.getValue(wd)
            assertEquals(sunrise + (expRahu - 1) * partMs, rahu.startMillis)
            assertEquals(sunrise + expRahu * partMs, rahu.endMillis)

            val yama = requireNotNull(m.yamaganda)
            val expYama = expectedYamaPart.getValue(wd)
            assertEquals(sunrise + (expYama - 1) * partMs, yama.startMillis)
            assertEquals(sunrise + expYama * partMs, yama.endMillis)

            val gulika = requireNotNull(m.gulikaKaal)
            val expGulika = expectedGulikaPart.getValue(wd)
            assertEquals(sunrise + (expGulika - 1) * partMs, gulika.startMillis)
            assertEquals(sunrise + expGulika * partMs, gulika.endMillis)

            // Abhijit: 8th of 15 parts of 12h (48 min each) -> 11:36 to 12:24
            val abhijit = requireNotNull(m.abhijitMuhurat)
            assertEquals(utcMillis(2025, 3, 20, 11, 36), abhijit.startMillis)
            assertEquals(utcMillis(2025, 3, 20, 12, 24), abhijit.endMillis)
            assertEquals(wd == Calendar.WEDNESDAY, m.isAbhijitWednesdayCaution)

            // Brahma Muhurta: sunrise - 96m to sunrise - 48m -> 04:24 to 05:12
            val brahma = requireNotNull(m.brahmaMuhurta)
            assertEquals(utcMillis(2025, 3, 20, 4, 24), brahma.startMillis)
            assertEquals(utcMillis(2025, 3, 20, 5, 12), brahma.endMillis)

            // 8 Day & 8 Night Choghadiyas
            assertEquals(8, m.dayChoghadiyas.size)
            assertEquals(8, m.nightChoghadiyas.size)
            assertEquals(expectedDayStart.getValue(wd), m.dayChoghadiyas.first().type)
            // 8th slot wraps around the 7-item cycle and equals the 1st slot
            assertEquals(expectedDayStart.getValue(wd), m.dayChoghadiyas.last().type)
            assertEquals(expectedNightStart.getValue(wd), m.nightChoghadiyas.first().type)
            assertEquals(expectedNightStart.getValue(wd), m.nightChoghadiyas.last().type)
        }
    }

    @Test
    fun countsAndKarana60PositionPattern_areExact() {
        assertEquals(27, PanchangEngine.NAKSHATRA_NAMES_EN.size)
        assertEquals(27, PanchangEngine.YOGA_NAMES_EN.size)
        assertEquals(30, PanchangEngine.TITHI_NAMES_EN.size)
        assertEquals(11, PanchangEngine.KARANA_NAMES_EN.size)
        assertEquals(12, PanchangEngine.RASHI_NAMES_EN.size)
        assertEquals(12, PanchangEngine.HINDU_MONTH_NAMES_EN.size)
        assertTrue(WorldCitiesCatalog.cities.size >= 50)

        // Position 1: Kimstughna (index 7)
        assertEquals(7, PanchangEngine.karanaTypeIndexForPosition(1))
        // Positions 2..57: 8 repetitions of 7 movable karanas (0..6), with Vishti (6) at 8,15,22,29,36,43,50,57
        var vishtiCount = 0
        for (pos in 2..57) {
            val expected = (pos - 2) % 7
            val actual = PanchangEngine.karanaTypeIndexForPosition(pos)
            assertEquals("Karana mismatch at pos $pos", expected, actual)
            if (actual == PanchangEngine.KARANA_VISHTI_INDEX) vishtiCount++
        }
        assertEquals(8, vishtiCount)
        // Positions 58, 59, 60: Shakuni(8), Chatushpada(9), Naga(10)
        assertEquals(8, PanchangEngine.karanaTypeIndexForPosition(58))
        assertEquals(9, PanchangEngine.karanaTypeIndexForPosition(59))
        assertEquals(10, PanchangEngine.karanaTypeIndexForPosition(60))
    }

    @Test
    fun prayerTimes_ordering_shafiVsHanafi_andUmmAlQura() {
        val ist = TimeZone.getTimeZone("Asia/Kolkata")
        val shafi = PrayerTimesEngine.computeDailyPrayerTimes(
            year = 2025,
            month1Based = 3,
            day = 20,
            latDeg = 28.6139,
            lonDeg = 77.2090,
            method = PrayerCalculationMethod.KARACHI,
            asrSchool = AsrJuristicSchool.SHAFI,
            timeZone = ist,
        )
        val hanafi = PrayerTimesEngine.computeDailyPrayerTimes(
            year = 2025,
            month1Based = 3,
            day = 20,
            latDeg = 28.6139,
            lonDeg = 77.2090,
            method = PrayerCalculationMethod.KARACHI,
            asrSchool = AsrJuristicSchool.HANAFI,
            timeZone = ist,
        )

        val fajr = requireNotNull(shafi.fajrMillis)
        val sunrise = requireNotNull(shafi.sunriseMillis)
        val dhuhr = requireNotNull(shafi.dhuhrMillis)
        val asrShafi = requireNotNull(shafi.asrMillis)
        val asrHanafi = requireNotNull(hanafi.asrMillis)
        val maghrib = requireNotNull(shafi.maghribMillis)
        val isha = requireNotNull(shafi.ishaMillis)

        val solar = PanchangEngine.computeSolarDayEvents(2025, 3, 20, 28.6139, 77.2090, timeZone = ist)
        assertTrue("Dhuhr must be after solar noon", dhuhr > solar.solarNoonMillis)
        assertTrue("Fajr < Sunrise", fajr < sunrise)
        assertTrue("Sunrise < Dhuhr", sunrise < dhuhr)
        assertTrue("Dhuhr < Shafi Asr", dhuhr < asrShafi)
        assertTrue("Shafi Asr < Hanafi Asr", asrShafi < asrHanafi)
        assertTrue("Hanafi Asr < Maghrib", asrHanafi < maghrib)
        assertTrue("Maghrib < Isha", maghrib < isha)

        // Umm al-Qura: non-Ramadan Isha == Maghrib + 90 min
        val riyadhTz = TimeZone.getTimeZone("Asia/Riyadh")
        val uaqNonRamadan = PrayerTimesEngine.computeDailyPrayerTimes(
            year = 2025,
            month1Based = 6,
            day = 15,
            latDeg = 21.4225,
            lonDeg = 39.8262,
            method = PrayerCalculationMethod.UMM_AL_QURA,
            timeZone = riyadhTz,
        )
        assertFalse(uaqNonRamadan.hijriDate.isRamadan)
        assertEquals(
            90L * 60_000L,
            requireNotNull(uaqNonRamadan.ishaMillis) - requireNotNull(uaqNonRamadan.maghribMillis),
        )

        // Umm al-Qura: Ramadan Isha == Maghrib + 120 min (Feb 25, 2026 is in Ramadan 1447)
        val uaqRamadan = PrayerTimesEngine.computeDailyPrayerTimes(
            year = 2026,
            month1Based = 2,
            day = 25,
            latDeg = 21.4225,
            lonDeg = 39.8262,
            method = PrayerCalculationMethod.UMM_AL_QURA,
            timeZone = riyadhTz,
        )
        assertTrue(uaqRamadan.hijriDate.isRamadan)
        assertEquals(
            120L * 60_000L,
            requireNotNull(uaqRamadan.ishaMillis) - requireNotNull(uaqRamadan.maghribMillis),
        )
    }

    @Test
    fun prayerTimes_highLatitude60NJune_equatorEquinox_andPolarConditions() {
        // 60° N in June (Stockholm): sun never reaches -18°, all 3 high-lat rules produce valid ordered times
        val stockholmTz = TimeZone.getTimeZone("Europe/Stockholm")
        for (rule in HighLatitudeRule.entries) {
            val res = PrayerTimesEngine.computeDailyPrayerTimes(
                year = 2025,
                month1Based = 6,
                day = 21,
                latDeg = 60.0,
                lonDeg = 18.0,
                method = PrayerCalculationMethod.MWL,
                highLatitudeRule = rule,
                timeZone = stockholmTz,
            )
            assertFalse("60°N should not be polar day", res.isPolarCondition)
            val fajr = requireNotNull(res.fajrMillis)
            val sunrise = requireNotNull(res.sunriseMillis)
            val dhuhr = requireNotNull(res.dhuhrMillis)
            val asr = requireNotNull(res.asrMillis)
            val maghrib = requireNotNull(res.maghribMillis)
            val isha = requireNotNull(res.ishaMillis)
            assertTrue("Rule $rule: Fajr < Sunrise", fajr < sunrise)
            assertTrue("Rule $rule: Sunrise < Dhuhr", sunrise < dhuhr)
            assertTrue("Rule $rule: Dhuhr < Asr", dhuhr < asr)
            assertTrue("Rule $rule: Asr < Maghrib", asr < maghrib)
            assertTrue("Rule $rule: Maghrib < Isha", maghrib < isha)
        }

        // Equator (0° N, 0° E, UTC) on March equinox: sunrise ~06:00 solar time (±10 min)
        val utc = TimeZone.getTimeZone("UTC")
        val eqSolar = PanchangEngine.computeSolarDayEvents(2025, 3, 20, 0.0, 0.0, timeZone = utc)
        val eqRise = requireNotNull(eqSolar.sunriseMillis)
        val target6am = utcMillis(2025, 3, 20, 6, 0)
        val diffMin = abs(eqRise - target6am) / 60_000.0
        assertTrue(
            "Equator equinox sunrise was ${"%.2f".format(diffMin)} min from 06:00 UTC (expected <= 10 min)",
            diffMin <= 10.0,
        )

        // Polar day (75° N on June 21) -> sunrise/sunset null & isPolarCondition = true
        val polarDay = PanchangEngine.computeSolarDayEvents(2025, 6, 21, 75.0, 15.0, timeZone = utc)
        assertTrue(polarDay.isPolarCondition)
        assertNull(polarDay.sunriseMillis)
        assertNull(polarDay.sunsetMillis)

        // Polar night (75° N on Dec 21) -> sunrise/sunset null & isPolarCondition = true
        val polarNight = PanchangEngine.computeSolarDayEvents(2025, 12, 21, 75.0, 15.0, timeZone = utc)
        assertTrue(polarNight.isPolarCondition)
        assertNull(polarNight.sunriseMillis)
        assertNull(polarNight.sunsetMillis)

        val polarPrayer = PrayerTimesEngine.computeDailyPrayerTimes(2025, 6, 21, 75.0, 15.0, timeZone = utc)
        assertTrue(polarPrayer.isPolarCondition)
        assertNull(polarPrayer.fajrMillis)
        assertNull(polarPrayer.sunriseMillis)
        assertNotNull(polarPrayer.dhuhrMillis)
    }

    @Test
    fun tabularHijri_muharram1447_andRamadan1447_withinOneDay() {
        // 1 Muharram 1447 is ~26-27 June 2025 (±1 day)
        val jun26 = PrayerTimesEngine.gregorianToHijri(2025, 6, 26)
        val jun27 = PrayerTimesEngine.gregorianToHijri(2025, 6, 27)
        val muharramMatches =
            (jun26.year == 1447 && jun26.month1Based == 1 && jun26.day in 1..2) ||
                (jun27.year == 1447 && jun27.month1Based == 1 && jun27.day in 1..2)
        assertTrue(
            "Expected 1 Muharram 1447 on 26-27 June 2025, got Jun26=$jun26, Jun27=$jun27",
            muharramMatches,
        )

        // 1 Ramadan 1447 is ~18-19 Feb 2026 (±1 day)
        val feb18 = PrayerTimesEngine.gregorianToHijri(2026, 2, 18)
        val feb19 = PrayerTimesEngine.gregorianToHijri(2026, 2, 19)
        val ramadanMatches =
            (feb18.year == 1447 && feb18.month1Based == 9 && feb18.day in 1..2) ||
                (feb19.year == 1447 && feb19.month1Based == 9 && feb19.day in 1..2)
        assertTrue(
            "Expected 1 Ramadan 1447 on 18-19 Feb 2026, got Feb18=$feb18, Feb19=$feb19",
            ramadanMatches,
        )
        assertTrue(feb19.isRamadan)
    }

    @Test
    fun dstTransitionDays_preserveExactLocalCivilBoundariesAndSolarEvents() {
        val nyTz = TimeZone.getTimeZone("America/New_York")
        val nyLat = 40.7128
        val nyLon = -74.0060

        // 2024-03-10: Spring forward (23-hour day)
        val springStart = PanchangEngine.localMidnightMillis(2024, 3, 10, nyTz)
        val springEnd = PanchangEngine.nextLocalMidnightMillis(2024, 3, 10, nyTz)
        assertEquals(23L * 3_600_000L, springEnd - springStart)
        val springSolar = PanchangEngine.computeSolarDayEvents(2024, 3, 10, nyLat, nyLon, timeZone = nyTz)
        assertNotNull(springSolar.sunriseMillis)
        assertNotNull(springSolar.sunsetMillis)
        assertTrue((springSolar.sunriseMillis ?: 0L) in springStart..springEnd)
        assertTrue((springSolar.sunsetMillis ?: 0L) in springStart..springEnd)

        // 2024-11-03: Fall back (25-hour day)
        val fallStart = PanchangEngine.localMidnightMillis(2024, 11, 3, nyTz)
        val fallEnd = PanchangEngine.nextLocalMidnightMillis(2024, 11, 3, nyTz)
        assertEquals(25L * 3_600_000L, fallEnd - fallStart)
        val fallSolar = PanchangEngine.computeSolarDayEvents(2024, 11, 3, nyLat, nyLon, timeZone = nyTz)
        assertNotNull(fallSolar.sunriseMillis)
        assertNotNull(fallSolar.sunsetMillis)
        assertTrue((fallSolar.sunriseMillis ?: 0L) in fallStart..fallEnd)
        assertTrue((fallSolar.sunsetMillis ?: 0L) in fallStart..fallEnd)
    }
}
