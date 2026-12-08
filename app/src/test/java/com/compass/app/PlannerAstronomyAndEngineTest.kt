package com.compass.app

import com.compass.app.utils.AlignmentType
import com.compass.app.utils.FindSpotStatus
import com.compass.app.utils.PlannerAstronomy
import com.compass.app.utils.PlannerBody
import com.compass.app.utils.PlannerBodyChoice
import com.compass.app.utils.PlannerEngine
import com.compass.app.utils.PlannerSearchConfig
import com.compass.app.utils.PlannerTargetSpec
import com.compass.app.utils.SensorPreset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone
import kotlin.math.abs

class PlannerAstronomyAndEngineTest {

    private fun utcMillis(
        year: Int,
        month1Based: Int,
        day: Int,
        hour: Int = 0,
        minute: Int = 0,
        second: Int = 0,
    ): Long {
        val cal = Calendar.getInstance(TimeZone.getTimeZone("UTC"))
        cal.clear()
        cal.set(year, month1Based - 1, day, hour, minute, second)
        cal.set(Calendar.MILLISECOND, 0)
        return cal.timeInMillis
    }

    @Test
    fun meeusExample47a_1992April12_0hTD_geocentricMoon() {
        // Meeus Chapter 47, Example 47.a: 1992 April 12, 0h TD -> JDE = 2448724.5
        // Expected: mean longitude = 133.162655 deg, apparent longitude = 133.167265 deg,
        //           latitude = -3.229126 deg, distance = 368409.7 km
        val jde = 2448724.5
        val moon = PlannerAstronomy.moonGeocentricEcliptic(jde)

        assertEquals(133.1627, moon.meanLongitudeDeg, 0.01)
        assertEquals(133.1673, moon.apparentLongitudeDeg, 0.05)
        assertEquals(-3.2291, moon.latitudeDeg, 0.01)
        assertEquals(368410.0, moon.distanceKm, 20.0)
    }

    @Test
    fun totalSolarEclipse_2024April8_Dallas_topocentricSeparationUnder0Point3Deg() {
        // Total solar eclipse in Dallas, TX (32.78 N, -96.80 W), maximum ~18:42 UTC
        // Proves topocentric Moon parallax is applied correctly (geocentric differs by ~0.7 deg!).
        val dallasLat = 32.78
        val dallasLon = -96.80
        val centerMs = utcMillis(2024, 4, 8, 18, 42, 0)

        var minSepDeg = Double.POSITIVE_INFINITY
        var bestOffsetSec = 0
        for (offsetSec in -180..180 step 10) {
            val t = centerMs + offsetSec * 1_000L
            val sun = PlannerAstronomy.bodyAzAlt(PlannerBody.SUN, t, dallasLat, dallasLon, 130.0, applyRefraction = true)
            val moon = PlannerAstronomy.bodyAzAlt(PlannerBody.MOON, t, dallasLat, dallasLon, 130.0, applyRefraction = true)
            val sep = PlannerAstronomy.angularSeparationDeg(
                sun.azimuthDeg,
                sun.altitudeDeg,
                moon.azimuthDeg,
                moon.altitudeDeg,
            )
            if (sep < minSepDeg) {
                minSepDeg = sep
                bestOffsetSec = offsetSec
            }
        }

        assertTrue(
            "Expected topocentric Sun-Moon separation < 0.3° at Dallas eclipse, got $minSepDeg° at offset ${bestOffsetSec}s",
            minSepDeg < 0.3,
        )
        assertTrue("Expected minimum separation within ±3 minutes of 18:42 UTC", abs(bestOffsetSec) <= 180)
    }

    @Test
    fun marchEquinoxAtEquator_sunriseAzimuth90AndNoonElevation90() {
        // March equinox 2024 is March 20, 03:06 UTC. At equator (0°, 0°),
        // sunrise azimuth ~90° and solar noon elevation ~90°.
        val dayStart = utcMillis(2024, 3, 20, 0, 0, 0)
        val summary = PlannerAstronomy.computeDayTwilightAndWindows(
            dayStartMillis = dayStart,
            latDeg = 0.0,
            lonDeg = 0.0,
        )

        assertNotNull(summary.sunriseMillis)
        assertNotNull(summary.sunriseAzimuthDeg)
        assertEquals(90.0, summary.sunriseAzimuthDeg ?: 0.0, 0.5)
        assertEquals(90.0, summary.solarNoonAltitudeDeg, 0.5)
    }

    @Test
    fun fullMoonAndNewMoon_2024April_within10Minutes() {
        // New Moon: 2024 April 8, 18:21 UTC
        val expectedNew = utcMillis(2024, 4, 8, 18, 21, 0)
        val computedNew = PlannerAstronomy.findNearestMoonPhaseMillis(
            approxTimeMillis = utcMillis(2024, 4, 8, 12, 0, 0),
            targetElongationDeg = 0.0,
        )
        val newDiffMin = abs(computedNew - expectedNew) / 60_000.0
        assertTrue("New Moon time diff was $newDiffMin min (must be <= 10 min)", newDiffMin <= 10.0)

        // Full Moon: 2024 April 23, 23:49 UTC
        val expectedFull = utcMillis(2024, 4, 23, 23, 49, 0)
        val computedFull = PlannerAstronomy.findNearestMoonPhaseMillis(
            approxTimeMillis = utcMillis(2024, 4, 23, 18, 0, 0),
            targetElongationDeg = 180.0,
        )
        val fullDiffMin = abs(computedFull - expectedFull) / 60_000.0
        assertTrue("Full Moon time diff was $fullDiffMin min (must be <= 10 min)", fullDiffMin <= 10.0)

        // Check illumination fraction at Full & New Moon
        val fullPos = PlannerAstronomy.bodyAzAlt(PlannerBody.MOON, computedFull, 0.0, 0.0)
        val newPos = PlannerAstronomy.bodyAzAlt(PlannerBody.MOON, computedNew, 0.0, 0.0)
        assertTrue("Full moon illumination should be > 0.99, got ${fullPos.illuminationFraction}", fullPos.illuminationFraction > 0.99)
        assertTrue("New moon illumination should be < 0.01, got ${newPos.illuminationFraction}", newPos.illuminationFraction < 0.01)
    }

    @Test
    fun syntheticAzimuthCrossingAnd359To0Wraparound() {
        // Test 1: Southern hemisphere summer (Sydney -33.87°, 151.21° on Jan 15) — Sun crosses North (0° / 359.8° -> 0.2°) around solar noon!
        val dayStart = utcMillis(2025, 1, 15, 0, 0, 0)
        val dayEnd = dayStart + 86_400_000L

        val crossings0 = PlannerAstronomy.findAzimuthCrossings(
            body = PlannerBody.SUN,
            targetAzimuthDeg = 0.0,
            startMillis = dayStart,
            endMillis = dayEnd,
            latDeg = -33.87,
            lonDeg = 151.21,
        )
        assertTrue("Expected Sun to cross azimuth 0° in Sydney", crossings0.isNotEmpty())
        val crossing = crossings0.first()
        val deltaFrom0 = abs(PlannerAstronomy.shortestSignedDeltaDeg(0.0, crossing.azimuthDeg))
        assertTrue("Refined crossing should be within 0.05° of 0°, got $deltaFrom0°", deltaFrom0 < 0.05)

        // Test 2: Explicit wraparound target near 359.9°
        val crossings359 = PlannerAstronomy.findAzimuthCrossings(
            body = PlannerBody.SUN,
            targetAzimuthDeg = 359.9,
            startMillis = dayStart,
            endMillis = dayEnd,
            latDeg = -33.87,
            lonDeg = 151.21,
        )
        assertTrue("Expected crossing at 359.9°", crossings359.isNotEmpty())
        val deltaFrom359 = abs(PlannerAstronomy.shortestSignedDeltaDeg(359.9, crossings359.first().azimuthDeg))
        assertTrue("Refined crossing at 359.9° should be within 0.05°, got $deltaFrom359°", deltaFrom359 < 0.05)

        // Test 3: Synthetic search match for exact known Sun position on a chosen date
        val sampleTime = utcMillis(2025, 6, 21, 17, 0, 0)
        val lat = 40.7128
        val lon = -74.0060
        val exactSun = PlannerAstronomy.bodyAzAlt(PlannerBody.SUN, sampleTime, lat, lon)
        val config = PlannerSearchConfig(
            observerLat = lat,
            observerLon = lon,
            target = PlannerTargetSpec(
                name = "Synthetic Tower",
                azimuthDeg = exactSun.azimuthDeg,
                topElevationDeg = exactSun.altitudeDeg,
                baseElevationDeg = 0.0,
            ),
            bodyChoice = PlannerBodyChoice.SUN,
            alignmentType = AlignmentType.CENTERED_ON_TOP,
            toleranceDeg = 0.5,
            startMillis = utcMillis(2025, 6, 21, 0, 0, 0),
            rangeDays = 1,
        )
        val matches = PlannerEngine.searchAlignments(config)
        assertTrue("Expected at least one match for synthetic Sun target", matches.isNotEmpty())
        val timeDiffSec = abs(matches.first().timeMillis - sampleTime) / 1000.0
        assertTrue("Synthetic search match should be within 10s, got ${timeDiffSec}s", timeDiffSec <= 10.0)
    }

    @Test
    fun refractionIsZeroAtZenithAndPositiveNearHorizon() {
        assertEquals(0.0, PlannerAstronomy.atmosphericRefractionDeg(90.0), 1e-9)
        assertEquals(0.0, PlannerAstronomy.atmosphericRefractionDeg(89.95), 1e-9)
        val horizonRef = PlannerAstronomy.atmosphericRefractionDeg(0.0)
        assertTrue("Refraction near horizon should be ~0.5°-0.6°, got $horizonRef°", horizonRef in 0.45..0.65)
    }

    @Test
    fun curvatureTargetElevationFormula_100mBuildingAt1km() {
        // 100 m building at 1 km, observer height 1.6 m -> ~5.61°
        val elev = PlannerEngine.computeTargetElevationDeg(
            targetTopMeters = 100.0,
            observerHeightMeters = 1.6,
            distanceMeters = 1_000.0,
        )
        assertEquals(5.615, elev, 0.05)
    }

    @Test
    fun findSpotRoundTrip_DequalsHOverTanA() {
        // Pick a date/time where Sun is around ~10°-25° elevation in New York
        val targetLat = 40.7484
        val targetLon = -73.9857
        val targetHeight = 120.0
        val observerHeight = 1.6
        val timeMs = utcMillis(2025, 5, 10, 11, 30, 0) // ~07:30 EDT morning sun

        val result = PlannerEngine.computeStandingSpot(
            targetLat = targetLat,
            targetLon = targetLon,
            targetTopMeters = targetHeight,
            observerHeightMeters = observerHeight,
            body = PlannerBody.SUN,
            timeMillis = timeMs,
            applyRefraction = true,
        )

        assertEquals(FindSpotStatus.VALID, result.status)
        assertNotNull(result.spotLat)
        assertNotNull(result.spotLon)
        assertNotNull(result.standingDistanceMeters)

        val spotLat = result.spotLat ?: 0.0
        val spotLon = result.spotLon ?: 0.0
        val dist = result.standingDistanceMeters ?: 0.0

        // Verify bearing from standing spot back to target equals body azimuth (within ~0.1°)
        val targetSpec = PlannerEngine.targetFromCoordinates(
            name = "Test Tower",
            observerLat = spotLat,
            observerLon = spotLon,
            observerTotalHeightMeters = observerHeight,
            targetLat = targetLat,
            targetLon = targetLon,
            targetTopHeightMeters = targetHeight,
        )
        val azDiff = abs(PlannerAstronomy.shortestSignedDeltaDeg(result.bodyPosition.azimuthDeg, targetSpec.azimuthDeg))
        assertTrue("Standing spot->target bearing should match body azimuth, diff=$azDiff°", azDiff < 0.1)

        // Verify pure geometric angle atan((H - h)/D) equals body elevation
        val geomAlt = Math.toDegrees(kotlin.math.atan2(targetHeight - observerHeight, dist))
        assertEquals(result.bodyPosition.altitudeDeg, geomAlt, 0.01)
    }

    @Test
    fun cameraFramingCalculator_sanityChecks() {
        // 200mm on Full Frame (36x24mm): VFOV = 2*atan(12/200) = 6.867°, Sun (0.533°) covers ~7.76% of frame height
        val framing = PlannerEngine.computeCameraFraming(
            focalLengthMm = 200.0,
            sensorPreset = SensorPreset.FULL_FRAME,
            bodyAngularDiameterDeg = 0.533,
            targetHeightMeters = 50.0,
            standingDistanceMeters = 2_000.0,
        )
        assertEquals(6.87, framing.verticalFovDeg, 0.05)
        assertEquals(10.29, framing.horizontalFovDeg, 0.05)
        assertEquals(7.76, framing.bodyFrameHeightPercent, 0.1)
        assertNotNull(framing.recommendedMinDistanceMeters)
        assertNotNull(framing.recommendedMaxDistanceMeters)
        assertTrue((framing.recommendedMaxDistanceMeters ?: 0.0) > (framing.recommendedMinDistanceMeters ?: 0.0))
    }
}
