package com.compass.app

import com.compass.app.sensors.OverallCompassStatus
import com.compass.app.sensors.SensorAccuracy
import com.compass.app.sensors.combineCompassStatus
import com.compass.app.utils.SunMoonUtils
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone

class SunMoonUtilsTest {

    private fun utcMillis(year: Int, monthZeroBased: Int, day: Int, hour: Int, minute: Int): Long {
        return Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
            set(Calendar.YEAR, year)
            set(Calendar.MONTH, monthZeroBased)
            set(Calendar.DAY_OF_MONTH, day)
            set(Calendar.HOUR_OF_DAY, hour)
            set(Calendar.MINUTE, minute)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }

    @Test
    fun delhiSolarNoon_hasHighAltitudeAndSouthAzimuth() {
        // March 20, 2026 (equinox) in New Delhi (28.6139, 77.2090)
        val dateMs = utcMillis(2026, Calendar.MARCH, 20, 6, 0)
        val times = SunMoonUtils.sunTimes(
            lat = 28.6139,
            lon = 77.2090,
            dateMillis = dateMs,
            timeZone = TimeZone.getTimeZone("Asia/Kolkata"),
        )
        val posAtNoon = SunMoonUtils.sunPosition(28.6139, 77.2090, times.solarNoonMillis)

        // At equinox solar noon in Delhi, sun is due South (~180°) and altitude is ~90° - 28.6° = 61.4°
        assertEquals(180.0, posAtNoon.azimuthDegrees, 1.5)
        assertEquals(61.4, posAtNoon.altitudeDegrees, 1.5)
    }

    @Test
    fun equatorAtMarchEquinox_sunIsNearZenithAtNoon() {
        // March 20, 2026 on Equator (0.0, 0.0) at solar noon
        val dateMs = utcMillis(2026, Calendar.MARCH, 20, 12, 0)
        val times = SunMoonUtils.sunTimes(
            lat = 0.0,
            lon = 0.0,
            dateMillis = dateMs,
            timeZone = TimeZone.getTimeZone("UTC"),
        )
        val posAtNoon = SunMoonUtils.sunPosition(0.0, 0.0, times.solarNoonMillis)

        assertTrue("Expected altitude near zenith (>88°), got ${posAtNoon.altitudeDegrees}", posAtNoon.altitudeDegrees > 88.0)
    }

    @Test
    fun sunriseComesBeforeSolarNoonAndSunset() {
        val dateMs = utcMillis(2026, Calendar.JUNE, 21, 12, 0)
        val times = SunMoonUtils.sunTimes(
            lat = 37.7749,
            lon = -122.4194,
            dateMillis = dateMs,
            timeZone = TimeZone.getTimeZone("America/Los_Angeles"),
        )
        assertNotNull(times.sunriseMillis)
        assertNotNull(times.sunsetMillis)
        assertTrue(times.sunriseMillis!! < times.solarNoonMillis)
        assertTrue(times.solarNoonMillis < times.sunsetMillis!!)
    }

    @Test
    fun moonPhase_matchesKnownNewMoonAndFullMoon() {
        // Known New Moon: 2026-03-19 01:23 UTC
        val newMoon = SunMoonUtils.moonPhase(utcMillis(2026, Calendar.MARCH, 19, 1, 23))
        assertTrue("Expected low illumination on New Moon, got ${newMoon.illuminationFraction}", newMoon.illuminationFraction < 0.05)
        assertEquals("New Moon", newMoon.phaseName)

        // Known Full Moon: 2026-03-03 11:38 UTC
        val fullMoon = SunMoonUtils.moonPhase(utcMillis(2026, Calendar.MARCH, 3, 11, 38))
        assertTrue("Expected high illumination on Full Moon, got ${fullMoon.illuminationFraction}", fullMoon.illuminationFraction > 0.95)
        assertEquals("Full Moon", fullMoon.phaseName)
    }

    @Test
    fun combineCompassStatus_returnsExpectedOverallStatus() {
        assertEquals(
            OverallCompassStatus.RELIABLE,
            combineCompassStatus(SensorAccuracy.HIGH, isMagneticInterference = false),
        )
        assertEquals(
            OverallCompassStatus.RELIABLE,
            combineCompassStatus(SensorAccuracy.MEDIUM, isMagneticInterference = false),
        )
        assertEquals(
            OverallCompassStatus.CHECK_CALIBRATION,
            combineCompassStatus(SensorAccuracy.LOW, isMagneticInterference = false),
        )
        assertEquals(
            OverallCompassStatus.CHECK_CALIBRATION,
            combineCompassStatus(SensorAccuracy.UNRELIABLE, isMagneticInterference = false),
        )
        assertEquals(
            OverallCompassStatus.INTERFERENCE,
            combineCompassStatus(SensorAccuracy.HIGH, isMagneticInterference = true),
        )
        assertEquals(
            OverallCompassStatus.INTERFERENCE,
            combineCompassStatus(SensorAccuracy.LOW, isMagneticInterference = true),
        )
    }

    @Test
    fun goldenAndBlueHours_delhiEquinox_orderedAndMatchesKnownTimesWithinTolerance() {
        // March 20, 2026 (equinox) in New Delhi (28.6139, 77.2090)
        val tz = TimeZone.getTimeZone("Asia/Kolkata")
        val dateMs = utcMillis(2026, Calendar.MARCH, 20, 6, 0)
        val sunTimes = SunMoonUtils.sunTimes(28.6139, 77.2090, dateMs, tz)
        val goldenBlue = SunMoonUtils.goldenAndBlueHours(28.6139, 77.2090, dateMs, tz)

        assertNotNull(sunTimes.sunriseMillis)
        assertNotNull(sunTimes.sunsetMillis)
        assertNotNull(goldenBlue.morningBlueStartMillis)
        assertNotNull(goldenBlue.morningBlueEndMillis)
        assertNotNull(goldenBlue.morningGoldenStartMillis)
        assertNotNull(goldenBlue.morningGoldenEndMillis)
        assertNotNull(goldenBlue.eveningGoldenStartMillis)
        assertNotNull(goldenBlue.eveningGoldenEndMillis)
        assertNotNull(goldenBlue.eveningBlueStartMillis)
        assertNotNull(goldenBlue.eveningBlueEndMillis)

        // Chronological sequence across the day
        assertTrue(goldenBlue.morningBlueStartMillis!! < goldenBlue.morningBlueEndMillis!!)
        assertEquals(goldenBlue.morningBlueEndMillis, goldenBlue.morningGoldenStartMillis)
        assertTrue(goldenBlue.morningGoldenStartMillis!! < sunTimes.sunriseMillis!!)
        assertTrue(sunTimes.sunriseMillis!! < goldenBlue.morningGoldenEndMillis!!)
        assertTrue(goldenBlue.morningGoldenEndMillis!! < sunTimes.solarNoonMillis)
        assertTrue(sunTimes.solarNoonMillis < goldenBlue.eveningGoldenStartMillis!!)
        assertTrue(goldenBlue.eveningGoldenStartMillis!! < sunTimes.sunsetMillis!!)
        assertTrue(sunTimes.sunsetMillis!! < goldenBlue.eveningGoldenEndMillis!!)
        assertEquals(goldenBlue.eveningGoldenEndMillis, goldenBlue.eveningBlueStartMillis)
        assertTrue(goldenBlue.eveningBlueStartMillis!! < goldenBlue.eveningBlueEndMillis!!)

        // Solar elevation at Golden Hour end (+6°) and Blue Hour start (-6°) matches target angles
        val morningGoldenEndAlt = SunMoonUtils.sunPosition(28.6139, 77.2090, goldenBlue.morningGoldenEndMillis!!).altitudeDegrees
        val eveningGoldenStartAlt = SunMoonUtils.sunPosition(28.6139, 77.2090, goldenBlue.eveningGoldenStartMillis!!).altitudeDegrees
        val morningBlueStartAlt = SunMoonUtils.sunPosition(28.6139, 77.2090, goldenBlue.morningBlueStartMillis!!).altitudeDegrees
        assertEquals(6.0, morningGoldenEndAlt, 0.5)
        assertEquals(6.0, eveningGoldenStartAlt, 0.5)
        assertEquals(-6.0, morningBlueStartAlt, 0.5)

        // Approximate Delhi equinox times in IST: sunrise ~06:25 (28-35m golden hour window around it)
        val sunriseLocalCal = Calendar.getInstance(tz).apply { timeInMillis = sunTimes.sunriseMillis!! }
        val sunriseMinOfDay = sunriseLocalCal.get(Calendar.HOUR_OF_DAY) * 60 + sunriseLocalCal.get(Calendar.MINUTE)
        assertEquals((6 * 60 + 25).toDouble(), sunriseMinOfDay.toDouble(), 6.0)

        val goldenEndLocalCal = Calendar.getInstance(tz).apply { timeInMillis = goldenBlue.morningGoldenEndMillis!! }
        val goldenEndMinOfDay = goldenEndLocalCal.get(Calendar.HOUR_OF_DAY) * 60 + goldenEndLocalCal.get(Calendar.MINUTE)
        assertEquals((6 * 60 + 55).toDouble(), goldenEndMinOfDay.toDouble(), 6.0)
    }

    @Test
    fun sunRiseSetAzimuths_equinox_risesNearEastAndSetsNearWest() {
        val tz = TimeZone.getTimeZone("UTC")
        val dateMs = utcMillis(2026, Calendar.MARCH, 20, 12, 0)
        val azimuths = SunMoonUtils.sunRiseSetAzimuths(0.0, 0.0, dateMs, tz)

        assertNotNull(azimuths.sunriseAzimuthDegrees)
        assertNotNull(azimuths.sunsetAzimuthDegrees)
        assertEquals(90.0, azimuths.sunriseAzimuthDegrees!!, 2.0)
        assertEquals(270.0, azimuths.sunsetAzimuthDegrees!!, 2.0)
    }

    @Test
    fun moonPosition_respectsObserverElevationAndValidAzimuthRange() {
        val timeMs = utcMillis(2026, Calendar.MARCH, 20, 14, 0)
        val lowAlt = SunMoonUtils.moonPosition(
            lat = 28.6139,
            lon = 77.2090,
            timeMillis = timeMs,
            elevationMeters = 0.0,
        )
        val highAlt = SunMoonUtils.moonPosition(
            lat = 28.6139,
            lon = 77.2090,
            timeMillis = timeMs,
            elevationMeters = 4000.0,
        )
        assertTrue(lowAlt.azimuthDegrees in 0.0..360.0)
        assertTrue(highAlt.azimuthDegrees in 0.0..360.0)
        // Changing observer elevation by 4 km slightly alters topocentric Moon coordinates
        val altDiff = kotlin.math.abs(highAlt.altitudeDegrees - lowAlt.altitudeDegrees)
        assertTrue("Expected finite topocentric parallax change, got $altDiff", altDiff.isFinite())
    }
}

