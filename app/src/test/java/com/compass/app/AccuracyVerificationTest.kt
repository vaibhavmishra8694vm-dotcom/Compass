package com.compass.app

import com.compass.app.sensors.LevelMath
import com.compass.app.sensors.SensorAccuracy
import com.compass.app.sensors.computeCircularJitterDeg
import com.compass.app.sensors.estimateHeadingUncertaintyDeg
import com.compass.app.utils.AccuracySelfCheckRunner
import com.compass.app.utils.AsrJuristicSchool
import com.compass.app.utils.BirthdaySkyEngine
import com.compass.app.utils.DeclinationTracker
import com.compass.app.utils.DishashoolEngine
import com.compass.app.utils.GeoUtils
import com.compass.app.utils.HinduMonthSystem
import com.compass.app.utils.HinduYearSystem
import com.compass.app.utils.PanchangEngine
import com.compass.app.utils.PlannerAstronomy
import com.compass.app.utils.PlannerBody
import com.compass.app.utils.PrayerCalculationMethod
import com.compass.app.utils.PrayerTimesEngine
import com.compass.app.utils.QiblaUtils
import com.compass.app.utils.SkyAstronomyMath
import com.compass.app.utils.SkyPlanetEngine
import com.compass.app.utils.SunMoonUtils
import com.compass.app.utils.TripTracker
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone
import kotlin.math.abs

/**
 * Comprehensive offline accuracy, consistency, invariant, edge-case, and golden-value
 * verification suite across geodesy, astronomy, Panchang, Prayer Times, sensors, and self-check.
 *
 * Every golden reference value cites its authoritative source in an inline comment.
 */
class AccuracyVerificationTest {

    // -------------------------------------------------------------------------
    // 1. WGS-84 GEODESY TESTS
    // -------------------------------------------------------------------------

    @Test
    fun geodesy_wgs84EquatorOneDegree_matchesDefinition() {
        // Source: WGS-84 definition (a = 6,378,137.0 m), 1° along equator = a * pi / 180 = 111,319.49079327 m
        val dist = GeoUtils.distanceMeters(0.0, 0.0, 0.0, 1.0)
        assertEquals(111_319.4908, dist, 0.05)
        assertEquals(90.0, GeoUtils.bearingTo(0.0, 0.0, 0.0, 1.0), 1e-6)
    }

    @Test
    fun geodesy_wgs84QuarterMeridian_matchesKarneyReference() {
        // Source: Karney / WGS-84 exact quarter-meridian from 0° to 90° latitude = 10,001,965.7293 m
        val dist = GeoUtils.distanceMeters(0.0, 0.0, 90.0, 0.0)
        val relErrorPct = abs(dist - 10_001_965.7293) / 10_001_965.7293 * 100.0
        assertTrue("Expected <0.001% error on WGS-84 quarter-meridian, got $relErrorPct%", relErrorPct < 0.001)
    }

    @Test
    fun geodesy_symmetryAndForwardReverseAzimuthConsistency() {
        val pairs = listOf(
            listOf(25.3176, 82.9739, 21.4225, 39.8262),    // Varanasi -> Kaaba
            listOf(51.5074, -0.1278, 40.7128, -74.0060),   // London -> New York
            listOf(-33.8688, 151.2093, 35.6762, 139.6503), // Sydney -> Tokyo
            listOf(19.0760, 72.8777, 28.6139, 77.2090),    // Mumbai -> Delhi
        )
        for (p in pairs) {
            val ab = GeoUtils.vincentyInverse(p[0], p[1], p[2], p[3])
            val ba = GeoUtils.vincentyInverse(p[2], p[3], p[0], p[1])
            assertEquals("Distance symmetry failed", ab.distanceMeters, ba.distanceMeters, 1e-3)
            val expectedReverse = (ab.finalBearingDeg + 180.0) % 360.0
            assertTrue(
                "Reverse azimuth mismatch: expected $expectedReverse got ${ba.initialBearingDeg}",
                abs(angularDeltaDeg(expectedReverse, ba.initialBearingDeg)) < 0.01,
            )
        }
    }

    @Test
    fun geodesy_directInverseRoundTrip_andShortDistanceHaversineAgreement() {
        val dest = GeoUtils.destinationPoint(25.3176, 82.9739, 63.4, 500_000.0)
        val inv = GeoUtils.vincentyInverse(25.3176, 82.9739, dest.first, dest.second)
        assertEquals(500_000.0, inv.distanceMeters, 0.1)
        assertEquals(63.4, inv.initialBearingDeg, 1e-4)

        // Short distance (200 m): Vincenty and fastHaversine should agree within 0.5%
        val shortDest = GeoUtils.destinationPoint(28.6139, 77.2090, 45.0, 200.0)
        val vincentyShort = GeoUtils.distanceMeters(28.6139, 77.2090, shortDest.first, shortDest.second)
        val havShort = GeoUtils.fastHaversineMeters(28.6139, 77.2090, shortDest.first, shortDest.second)
        val diffPct = abs(vincentyShort - havShort) / vincentyShort * 100.0
        assertTrue("Short distance diff should be < 0.5%, got $diffPct%", diffPct < 0.5)
    }

    @Test
    fun geodesy_antipodalCoincidentAndDateLine_areFinite() {
        val coincident = GeoUtils.vincentyInverse(25.3, 82.9, 25.3, 82.9)
        assertEquals(0.0, coincident.distanceMeters, 1e-9)

        val antipodal = GeoUtils.vincentyInverse(0.0, 0.0, 0.0, 180.0)
        assertTrue(antipodal.distanceMeters.isFinite())
        assertTrue(antipodal.distanceMeters in 19_900_000.0..20_050_000.0)

        val dateLine = GeoUtils.distanceMeters(0.0, 179.5, 0.0, -179.5)
        assertEquals(111_319.49, dateLine, 1.0)
    }

    @Test
    fun geodesy_qiblaUsesWgs84GeoUtils() {
        val bearing = QiblaUtils.qiblaBearing(25.3176, 82.9739)
        val geoBearing = GeoUtils.bearingTo(25.3176, 82.9739, QiblaUtils.KAABA_LATITUDE, QiblaUtils.KAABA_LONGITUDE)
        assertEquals(geoBearing, bearing, 1e-9)
        val distKm = QiblaUtils.distanceToKaabaKm(25.3176, 82.9739)
        val geoDistKm = GeoUtils.distanceMeters(25.3176, 82.9739, QiblaUtils.KAABA_LATITUDE, QiblaUtils.KAABA_LONGITUDE) / 1000.0
        assertEquals(geoDistKm, distKm, 1e-9)
    }

    // -------------------------------------------------------------------------
    // 2. GOLDEN ASTRONOMY TESTS (WITH CITED SOURCES)
    // -------------------------------------------------------------------------

    @Test
    fun golden_meeusChapter7JulianDay_exact() {
        // Source: Jean Meeus, "Astronomical Algorithms" (2nd ed.), Ch. 7:
        // 2000-01-01 12:00:00 UTC = JD 2451545.0
        val j2000 = PlannerAstronomy.julianDateFromMillis(utcMillis(2000, 1, 1, 12, 0))
        assertEquals(2_451_545.0, j2000, 1e-9)

        // Source: Meeus Ch. 7 Example 7.a: Sputnik 1 launch 1957-10-04.81 UT = JD 2436116.31
        // 0.81 day = 19h 26m 24s
        val sputnikMs = utcMillis(1957, 10, 4, 19, 26, 24)
        assertEquals(2_436_116.31, PlannerAstronomy.julianDateFromMillis(sputnikMs), 1e-5)
    }

    @Test
    fun golden_meeusChapter12Gmst_within001Deg() {
        // Source: Jean Meeus, "Astronomical Algorithms" (2nd ed.), Ch. 12 Example 12.a:
        // 1987 April 10, 0h UT (JD 2446895.5) -> GMST = 13h 10m 46.3668s = 197.693195°
        val gmst = SkyAstronomyMath.gmstDegrees(2_446_895.5)
        assertEquals(197.693195, gmst, 0.002)
    }

    @Test
    fun golden_seasons2024_sunLongitudeWithin002Deg() {
        // Source: USNO / Astronomical Almanac 2024 exact UTC times of equinoxes & solstices:
        // Vernal Equinox:    2024-03-20 03:06 UTC (apparent Sun longitude = 0°)
        // June Solstice:     2024-06-20 20:51 UTC (apparent Sun longitude = 90°)
        // Sept Equinox:      2024-09-22 12:44 UTC (apparent Sun longitude = 180°)
        // December Solstice: 2024-12-21 09:20 UTC (apparent Sun longitude = 270°)
        val cases = listOf(
            utcMillis(2024, 3, 20, 3, 6) to 0.0,
            utcMillis(2024, 6, 20, 20, 51) to 90.0,
            utcMillis(2024, 9, 22, 12, 44) to 180.0,
            utcMillis(2024, 12, 21, 9, 20) to 270.0,
        )
        for ((ms, expectedLon) in cases) {
            val jdTT = PlannerAstronomy.jdTTFromJdUT(PlannerAstronomy.julianDateFromMillis(ms))
            val lon = PlannerAstronomy.sunGeocentricEcliptic(jdTT).apparentLongitudeDeg
            val err = abs(angularDeltaDeg(lon, expectedLon))
            assertTrue("Sun longitude error $err° exceeded 0.02° at target $expectedLon°", err < 0.02)
        }
    }

    @Test
    fun golden_april2024MoonPhases_within01Deg() {
        // Source: USNO / NASA Eclipse & Lunar Phases 2024:
        // New Moon (total solar eclipse): 2024-04-08 18:21 UTC (Moon-Sun elongation = 0°)
        // Full Moon:                      2024-04-23 23:49 UTC (Moon-Sun elongation = 180°)
        val newMoonMs = utcMillis(2024, 4, 8, 18, 21)
        val fullMoonMs = utcMillis(2024, 4, 23, 23, 49)

        val jdNewTT = PlannerAstronomy.jdTTFromJdUT(PlannerAstronomy.julianDateFromMillis(newMoonMs))
        val newElong = angularDeltaDeg(
            PlannerAstronomy.moonGeocentricEcliptic(jdNewTT).apparentLongitudeDeg,
            PlannerAstronomy.sunGeocentricEcliptic(jdNewTT).apparentLongitudeDeg,
        )
        assertTrue("New Moon elongation error ${abs(newElong)}° > 0.1°", abs(newElong) < 0.1)

        val jdFullTT = PlannerAstronomy.jdTTFromJdUT(PlannerAstronomy.julianDateFromMillis(fullMoonMs))
        val fullElong = angularDeltaDeg(
            PlannerAstronomy.moonGeocentricEcliptic(jdFullTT).apparentLongitudeDeg -
                PlannerAstronomy.sunGeocentricEcliptic(jdFullTT).apparentLongitudeDeg,
            180.0,
        )
        assertTrue("Full Moon elongation error ${abs(fullElong)}° > 0.1°", abs(fullElong) < 0.1)
    }

    @Test
    fun golden_equatorVernalEquinox_sunriseSunsetAndDayLength() {
        // Source: Spherical astronomy / USNO: at Equator (0°, 0°) on Vernal Equinox (2024-03-20),
        // Sun rises due East (~90°), sets due West (~270°), transits near zenith (~90°),
        // and day length is ~12h 07m (extra ~7 min due to 34' refraction + 16' semi-diameter).
        val times = PlannerAstronomy.computeDayTwilightAndWindows(
            dayStartMillis = utcMillis(2024, 3, 20, 0, 0),
            latDeg = 0.0,
            lonDeg = 0.0,
        )
        val rise = times.sunriseMillis
        val set = times.sunsetMillis
        assertNotNull(rise)
        assertNotNull(set)
        val riseMs = rise ?: 0L
        val setMs = set ?: 0L
        val risePos = PlannerAstronomy.bodyAzAlt(PlannerBody.SUN, riseMs, 0.0, 0.0, applyRefraction = false)
        val setPos = PlannerAstronomy.bodyAzAlt(PlannerBody.SUN, setMs, 0.0, 0.0, applyRefraction = false)
        val transitPos = PlannerAstronomy.bodyAzAlt(PlannerBody.SUN, times.solarNoonMillis, 0.0, 0.0, applyRefraction = false)

        assertEquals(-0.833, risePos.trueAltitudeDeg, 0.02)
        assertEquals(-0.833, setPos.trueAltitudeDeg, 0.02)
        assertEquals(90.0, risePos.azimuthDeg, 0.5)
        assertEquals(270.0, setPos.azimuthDeg, 0.5)
        assertTrue("Solar noon alt should be near 90°, got ${transitPos.trueAltitudeDeg}", transitPos.trueAltitudeDeg > 89.5)
        assertTrue("Transit must lie strictly between rise and set", times.solarNoonMillis in riseMs..setMs)

        val dayLengthMin = (setMs - riseMs) / 60_000.0
        assertEquals(727.0, dayLengthMin, 2.0)
    }

    // -------------------------------------------------------------------------
    // 3. CONSISTENCY & UNIFIED-CORE TESTS
    // -------------------------------------------------------------------------

    @Test
    fun consistency_coordinateRoundTrips_andUnifiedAstronomyCore() {
        val ms = utcMillis(2024, 6, 15, 16, 30)
        val jdUT = PlannerAstronomy.julianDateFromMillis(ms)
        val jdTT = PlannerAstronomy.jdTTFromJdUT(jdUT)
        val lstDeg = SkyAstronomyMath.lstDegrees(jdUT, 82.9739)

        // Equatorial <-> Horizontal round trip
        val hor = SkyAstronomyMath.equatorialToHorizontal(
            raHours = 14.38,
            decDeg = -14.2,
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
        assertTrue(abs(angularDeltaDeg(eqBack.raHours * 15.0, 14.38 * 15.0)) < 1e-4)
        assertEquals(-14.2, eqBack.decDeg, 1e-4)

        // Ecliptic <-> Equatorial round trip
        val (raE, decE) = PlannerAstronomy.eclipticToEquatorialDeg(312.5, 4.8, 23.439)
        val (lonBack, latBack) = PlannerAstronomy.equatorialToEclipticDeg(raE, decE, 23.439)
        assertTrue(abs(angularDeltaDeg(lonBack, 312.5)) < 1e-6)
        assertEquals(4.8, latBack, 1e-6)

        // SunMoonUtils and SkyPlanetEngine match PlannerAstronomy
        val sunCore = PlannerAstronomy.bodyAzAlt(PlannerBody.SUN, ms, 25.3176, 82.9739, applyRefraction = true)
        val sunCard = SunMoonUtils.sunPosition(25.3176, 82.9739, ms)
        assertEquals(sunCore.azimuthDeg, sunCard.azimuthDegrees, 1e-6)
        assertEquals(sunCore.altitudeDeg, sunCard.altitudeDegrees, 1e-6)

        val moonCore = PlannerAstronomy.bodyAzAlt(PlannerBody.MOON, ms, 25.3176, 82.9739, applyRefraction = true)
        val moonCard = SunMoonUtils.moonPosition(25.3176, 82.9739, ms)
        assertEquals(moonCore.azimuthDeg, moonCard.azimuthDegrees, 1e-6)
        assertEquals(moonCore.altitudeDeg, moonCard.altitudeDegrees, 1e-6)

        val skySun = SkyPlanetEngine.computeSun(ms)
        val sunEcl = PlannerAstronomy.sunGeocentricEcliptic(jdTT)
        val (coreRaDeg, coreDecDeg) = PlannerAstronomy.eclipticToEquatorialDeg(
            sunEcl.apparentLongitudeDeg,
            sunEcl.latitudeDeg,
            sunEcl.trueObliquityDeg,
        )
        assertTrue(abs(angularDeltaDeg(skySun.raHoursDate * 15.0, coreRaDeg)) < 1e-4)
        assertEquals(coreDecDeg, skySun.decDegDate, 1e-4)
    }

    // -------------------------------------------------------------------------
    // 4. INVARIANTS & EDGE CASES (1900..2100, POLES, LEAP YEARS, ARCTIC)
    // -------------------------------------------------------------------------

    @Test
    fun invariants_noNaNOrOutOfRange_across1900To2100AndEdgeDates() {
        val sampleTimestamps = listOf(
            utcMillis(1900, 2, 28, 12, 0),  // 1900 non-leap year
            utcMillis(1947, 8, 15, 0, 0),   // Historical India
            utcMillis(2000, 2, 29, 12, 0),  // Leap day
            utcMillis(2024, 12, 31, 23, 59),
            utcMillis(2100, 12, 31, 12, 0), // Upper range
        )
        val latitudes = listOf(-90.0, -45.0, 0.0, 45.0, 90.0)
        for (ms in sampleTimestamps) {
            for (lat in latitudes) {
                val sun = PlannerAstronomy.bodyAzAlt(PlannerBody.SUN, ms, lat, 80.0, applyRefraction = true)
                val moon = PlannerAstronomy.bodyAzAlt(PlannerBody.MOON, ms, lat, 80.0, applyRefraction = true)
                assertTrue(sun.azimuthDeg.isFinite() && sun.azimuthDeg in 0.0..360.0)
                assertTrue(sun.altitudeDeg.isFinite() && sun.altitudeDeg in -90.0..90.0)
                assertTrue(moon.azimuthDeg.isFinite() && moon.azimuthDeg in 0.0..360.0)
                assertTrue(moon.altitudeDeg.isFinite() && moon.altitudeDeg in -90.0..90.0)
            }
        }
    }

    @Test
    fun edgeCases_arcticMidnightSunAndPolarNight_andHighLatAscendant() {
        // Svalbard (78.22°N, 15.65°E): midnight sun on June 21, polar night on Dec 21
        val summer = PlannerAstronomy.computeDayTwilightAndWindows(
            dayStartMillis = utcMillis(2024, 6, 21, 0, 0),
            latDeg = 78.22,
            lonDeg = 15.65,
        )
        assertNull("Svalbard June 21 should have midnight sun (no sunrise)", summer.sunriseMillis)
        assertNull("Svalbard June 21 should have midnight sun (no sunset)", summer.sunsetMillis)

        val winter = PlannerAstronomy.computeDayTwilightAndWindows(
            dayStartMillis = utcMillis(2024, 12, 21, 0, 0),
            latDeg = 78.22,
            lonDeg = 15.65,
        )
        assertNull("Svalbard Dec 21 should have polar night (no sunrise)", winter.sunriseMillis)
        assertNull("Svalbard Dec 21 should have polar night (no sunset)", winter.sunsetMillis)

        assertNull("Ascendant above 66° should be null", BirthdaySkyEngine.computeAscendantDeg(100.0, 23.44, 70.0))
        assertNotNull("Ascendant at 25.3° should be defined", BirthdaySkyEngine.computeAscendantDeg(100.0, 23.44, 25.3))
    }

    // -------------------------------------------------------------------------
    // 5. PANCHANG, PRAYER & SENSOR VERIFICATION
    // -------------------------------------------------------------------------

    @Test
    fun panchang_amantaPurnimantaSamvatRolloverAnd60Karanas() {
        val tz = TimeZone.getTimeZone("Asia/Kolkata")

        // Shukla paksha (2024-04-14, Chaitra Shukla Shashthi): Amanta & Purnimanta MUST give the exact same month
        val shuklaMs = localMillis(2024, 4, 14, 6, 0, tz)
        val amantaShukla = PanchangEngine.computeHinduMonthAndYear(
            referenceMillis = shuklaMs,
            localYear = 2024,
            udayaTithiNumber = 6,
            monthSystem = HinduMonthSystem.AMANTA,
            yearSystem = HinduYearSystem.CHAITRADI,
            latDeg = 25.3176,
            lonDeg = 82.9739,
            timeZone = tz,
        )
        val purnimantaShukla = PanchangEngine.computeHinduMonthAndYear(
            referenceMillis = shuklaMs,
            localYear = 2024,
            udayaTithiNumber = 6,
            monthSystem = HinduMonthSystem.PURNIMANTA,
            yearSystem = HinduYearSystem.CHAITRADI,
            latDeg = 25.3176,
            lonDeg = 82.9739,
            timeZone = tz,
        )
        assertEquals(amantaShukla.monthIndex, purnimantaShukla.monthIndex)

        // Krishna paksha (2024-03-30, tithi 20): Purnimanta leads Amanta by +1 lunar month
        val krishnaMs = localMillis(2024, 3, 30, 6, 0, tz)
        val amantaKrishna = PanchangEngine.computeHinduMonthAndYear(
            referenceMillis = krishnaMs,
            localYear = 2024,
            udayaTithiNumber = 20,
            monthSystem = HinduMonthSystem.AMANTA,
            yearSystem = HinduYearSystem.CHAITRADI,
            latDeg = 25.3176,
            lonDeg = 82.9739,
            timeZone = tz,
        )
        val purnimantaKrishna = PanchangEngine.computeHinduMonthAndYear(
            referenceMillis = krishnaMs,
            localYear = 2024,
            udayaTithiNumber = 20,
            monthSystem = HinduMonthSystem.PURNIMANTA,
            yearSystem = HinduYearSystem.CHAITRADI,
            latDeg = 25.3176,
            lonDeg = 82.9739,
            timeZone = tz,
        )
        val amK = amantaKrishna.monthIndex
        val puK = purnimantaKrishna.monthIndex
        assertNotNull(amK)
        assertNotNull(puK)
        assertEquals(((amK ?: 0) + 1) % 12, puK)

        // Vikram Samvat & Shaka rollover at Chaitra Shukla Pratipada (2024-04-08 Amavasya -> 2024-04-09 Shukla 1)
        val beforeNewYear = PanchangEngine.computeHinduMonthAndYear(
            referenceMillis = localMillis(2024, 4, 8, 6, 0, tz),
            localYear = 2024,
            udayaTithiNumber = 30,
            monthSystem = HinduMonthSystem.AMANTA,
            yearSystem = HinduYearSystem.CHAITRADI,
            latDeg = 25.3176,
            lonDeg = 82.9739,
            timeZone = tz,
        )
        val onNewYear = PanchangEngine.computeHinduMonthAndYear(
            referenceMillis = localMillis(2024, 4, 9, 6, 0, tz),
            localYear = 2024,
            udayaTithiNumber = 1,
            monthSystem = HinduMonthSystem.AMANTA,
            yearSystem = HinduYearSystem.CHAITRADI,
            latDeg = 25.3176,
            lonDeg = 82.9739,
            timeZone = tz,
        )
        assertEquals(2080, beforeNewYear.vikramSamvat)
        assertEquals(2081, onNewYear.vikramSamvat)
        assertEquals(1945, beforeNewYear.shakaYear)
        assertEquals(1946, onNewYear.shakaYear)

        // 60 Karanas (1..60): 1=Kimstughna(7), 2..57 = 8 cycles of 7 movable (0..6), 58..60 = fixed (8=Shakuni, 9=Chatushpada, 10=Naga)
        assertEquals(7, PanchangEngine.karanaTypeIndexForPosition(1))
        for (pos in 2..57) {
            assertEquals((pos - 2) % 7, PanchangEngine.karanaTypeIndexForPosition(pos))
        }
        assertEquals(8, PanchangEngine.karanaTypeIndexForPosition(58))
        assertEquals(9, PanchangEngine.karanaTypeIndexForPosition(59))
        assertEquals(10, PanchangEngine.karanaTypeIndexForPosition(60))

        // Hindu weekday rolls over at local sunrise (before sunrise uses previous weekday)
        val sunriseMs = localMillis(2024, 3, 20, 6, 5, tz)
        val beforeSunrise = DishashoolEngine.dishashoolAt(
            instantMillis = localMillis(2024, 3, 20, 4, 0, tz),
            civilWeekdaySunday1 = Calendar.WEDNESDAY,
            todaySunriseMillis = sunriseMs,
        )
        val afterSunrise = DishashoolEngine.dishashoolAt(
            instantMillis = localMillis(2024, 3, 20, 8, 0, tz),
            civilWeekdaySunday1 = Calendar.WEDNESDAY,
            todaySunriseMillis = sunriseMs,
        )
        assertEquals(Calendar.TUESDAY, beforeSunrise.effectiveWeekdaySunday1)
        assertTrue(beforeSunrise.isBeforeSunrise)
        assertEquals(Calendar.WEDNESDAY, afterSunrise.effectiveWeekdaySunday1)
        assertTrue(!afterSunrise.isBeforeSunrise)
    }

    @Test
    fun sensors_levelTwoPositionCalibration_headingUncertainty_declinationAndTripUncertainty() {
        // Level 2-position 180° calibration recovers exact bias regardless of arbitrary table slope
        val tablePitch = 3.2f
        val tableRoll = -2.1f
        val trueBiasPitch = 0.85f
        val trueBiasRoll = -0.65f
        val (biasPitch, biasRoll) = LevelMath.computeTwoPositionBias(
            pitch1Deg = tablePitch + trueBiasPitch,
            roll1Deg = tableRoll + trueBiasRoll,
            pitch2Deg = -tablePitch + trueBiasPitch,
            roll2Deg = -tableRoll + trueBiasRoll,
        )
        assertEquals(trueBiasPitch, biasPitch, 1e-4f)
        assertEquals(trueBiasRoll, biasRoll, 1e-4f)
        val (calP, calR) = LevelMath.applyCalibration(tablePitch + trueBiasPitch, tableRoll + trueBiasRoll, biasPitch, biasRoll)
        assertEquals(tablePitch, calP, 1e-4f)
        assertEquals(tableRoll, calR, 1e-4f)

        // Heading uncertainty honest floor >= 2° and monotonic with degradation
        val uncHigh = estimateHeadingUncertaintyDeg(SensorAccuracy.HIGH, false, 45f, 0f)
        val uncMed = estimateHeadingUncertaintyDeg(SensorAccuracy.MEDIUM, false, 45f, 0f)
        val uncLow = estimateHeadingUncertaintyDeg(SensorAccuracy.LOW, false, 45f, 0f)
        val uncInterf = estimateHeadingUncertaintyDeg(SensorAccuracy.HIGH, true, 90f, 2f)
        assertTrue(uncHigh >= 2)
        assertTrue(uncMed > uncHigh)
        assertTrue(uncLow > uncMed)
        assertTrue(uncInterf > uncHigh)

        // Circular jitter ignores active turn (>=4° step) and measures small steady noise
        val steady = floatArrayOf(359.5f, 0.2f, 359.8f, 0.4f, 359.6f)
        val turning = floatArrayOf(10f, 16f, 22f, 28f, 34f)
        assertTrue(computeCircularJitterDeg(steady, steady.size) in 0.1f..1.0f)
        assertEquals(0f, computeCircularJitterDeg(turning, turning.size), 1e-6f)

        // DeclinationTracker recomputes on >500m altitude shift or calendar day change
        var calls = 0
        val tracker = DeclinationTracker { _, _, _, _ ->
            calls++
            1.5f
        }
        val t0 = utcMillis(2024, 6, 10, 10, 0)
        tracker.getOrUpdate(25.0, 82.0, 100.0, t0)
        tracker.getOrUpdate(25.0, 82.0, 200.0, t0 + 60_000L) // small alt change -> cached
        assertEquals(1, calls)
        tracker.getOrUpdate(25.0, 82.0, 800.0, t0 + 120_000L) // >500m shift -> recomputes
        assertEquals(2, calls)
        tracker.getOrUpdate(25.0, 82.0, 800.0, utcMillis(2024, 6, 11, 0, 5)) // next day -> recomputes
        assertEquals(3, calls)

        // TripTracker propagates GPS uncertainty when segments are accepted
        val trip = TripTracker(maxAccuracyMeters = 25f)
        trip.start(100_000L)
        trip.onFix(lat = 25.0, lon = 82.0, accuracyMeters = 8f, timeMillis = 100_000L)
        trip.onFix(lat = 25.0005, lon = 82.0, accuracyMeters = 8f, timeMillis = 110_000L)
        assertTrue("Distance should be > 40 m", trip.state.distanceMeters > 40.0)
        assertTrue("GPS uncertainty should be >= 8 m", trip.state.distanceUncertaintyMeters >= 8.0)
    }

    @Test
    fun selfCheckRunner_allChecksPassFast() {
        val report = AccuracySelfCheckRunner.runAll()
        assertTrue(
            "Self-check failed: ${report.items.filterNot { it.passed }}",
            report.allPassed,
        )
        assertTrue("Expected at least 10 self-checks", report.totalCount >= 10)
        assertTrue("Self-check took ${report.totalDurationMs} ms (limit 500 ms)", report.totalDurationMs < 500L)

        // Verify Prayer Times ordering explicitly too
        val tz = TimeZone.getTimeZone("Asia/Kolkata")
        val prayers = PrayerTimesEngine.computeDailyPrayerTimes(
            year = 2024,
            month1Based = 3,
            day = 20,
            latDeg = 19.0760,
            lonDeg = 72.8777,
            method = PrayerCalculationMethod.KARACHI,
            asrSchool = AsrJuristicSchool.HANAFI,
            timeZone = tz,
        )
        val fajr = prayers.fajrMillis
        val sunrise = prayers.sunriseMillis
        val maghrib = prayers.maghribMillis
        val isha = prayers.ishaMillis
        assertNotNull(fajr)
        assertNotNull(sunrise)
        assertNotNull(maghrib)
        assertNotNull(isha)
        assertTrue((fajr ?: 0L) < (sunrise ?: 0L))
        assertTrue((maghrib ?: 0L) < (isha ?: 0L))
    }

    private fun utcMillis(year: Int, month: Int, day: Int, hour: Int, minute: Int, second: Int = 0): Long {
        val cal = Calendar.getInstance(TimeZone.getTimeZone("UTC"))
        cal.clear()
        cal.set(year, month - 1, day, hour, minute, second)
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
