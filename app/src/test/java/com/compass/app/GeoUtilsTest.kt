package com.compass.app

import com.compass.app.data.DistanceUnit
import com.compass.app.utils.Formatters
import com.compass.app.utils.GeoUtils
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GeoUtilsTest {

    @Test
    fun bearingTo_cardinalDirectionsAlongEquatorAndMeridian() {
        assertEquals(0.0, GeoUtils.bearingTo(0.0, 0.0, 10.0, 0.0), 0.1)
        assertEquals(90.0, GeoUtils.bearingTo(0.0, 0.0, 0.0, 10.0), 0.1)
        assertEquals(180.0, GeoUtils.bearingTo(10.0, 0.0, 0.0, 0.0), 0.1)
        assertEquals(270.0, GeoUtils.bearingTo(0.0, 10.0, 0.0, 0.0), 0.1)
    }

    @Test
    fun bearingTo_knownCityPairsWithinOneDegree() {
        // New York (40.7128, -74.0060) -> London (51.5074, -0.1278): ~51.2°
        val nycToLondon = GeoUtils.bearingTo(40.7128, -74.0060, 51.5074, -0.1278)
        assertEquals(51.2, nycToLondon, 1.0)

        // Tokyo (35.6762, 139.6503) -> Sydney (-33.8688, 151.2093): ~169.8°
        val tokyoToSydney = GeoUtils.bearingTo(35.6762, 139.6503, -33.8688, 151.2093)
        assertEquals(169.8, tokyoToSydney, 1.0)
    }

    @Test
    fun distanceMeters_knownCityPairsWithinOnePercent() {
        val zeroDist = GeoUtils.distanceMeters(37.7749, -122.4194, 37.7749, -122.4194)
        assertEquals(0.0, zeroDist, 0.001)

        // NYC -> London ~5,570 km
        val nycLondonMeters = GeoUtils.distanceMeters(40.7128, -74.0060, 51.5074, -0.1278)
        val expectedNycLondon = 5_570_000.0
        assertTrue(
            "Expected NYC-London distance within 1% of 5,570 km, was ${nycLondonMeters / 1000.0} km",
            kotlin.math.abs(nycLondonMeters - expectedNycLondon) / expectedNycLondon < 0.01,
        )

        // Tokyo -> Sydney ~7,823 km
        val tokyoSydneyMeters = GeoUtils.distanceMeters(35.6762, 139.6503, -33.8688, 151.2093)
        val expectedTokyoSydney = 7_823_000.0
        assertTrue(
            "Expected Tokyo-Sydney distance within 1% of 7,823 km, was ${tokyoSydneyMeters / 1000.0} km",
            kotlin.math.abs(tokyoSydneyMeters - expectedTokyoSydney) / expectedTokyoSydney < 0.01,
        )
    }

    @Test
    fun isFacingBearing_handlesWraparoundTolerance() {
        assertTrue(GeoUtils.isFacingBearing(headingDegrees = 359f, targetBearingDegrees = 1.5))
        assertTrue(GeoUtils.isFacingBearing(headingDegrees = 1f, targetBearingDegrees = 358.5))
        assertFalse(GeoUtils.isFacingBearing(headingDegrees = 359f, targetBearingDegrees = 2.5))
    }

    @Test
    fun formatWaypointDistance_usesMetersBelowOneKmAndRespectsUnitAbove() {
        assertEquals("420 m", Formatters.formatWaypointDistance(420.2, DistanceUnit.KM))
        assertEquals("420 m", Formatters.formatWaypointDistance(420.2, DistanceUnit.MILES))
        assertEquals("1.5 km", Formatters.formatWaypointDistance(1500.0, DistanceUnit.KM))
        assertEquals("1.0 mi", Formatters.formatWaypointDistance(1609.34, DistanceUnit.MILES))
        assertEquals("15 km", Formatters.formatWaypointDistance(15_200.0, DistanceUnit.KM))
    }
}
