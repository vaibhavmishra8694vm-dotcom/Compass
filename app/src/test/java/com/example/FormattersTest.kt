package com.example

import com.example.data.AltitudeUnit
import com.example.data.CoordinateFormat
import com.example.data.DistanceUnit
import com.example.utils.Formatters
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FormattersTest {

    @Test
    fun `toDms formats positive northern and eastern coordinates`() {
        // Kaaba: 21.4225 N, 39.8262 E
        val (lat, lon) = Formatters.toDms(21.4225, 39.8262)
        assertEquals("21° 25' 21\" N", lat)
        assertEquals("39° 49' 34\" E", lon)
    }

    @Test
    fun `toDms handles negative southern and western coordinates`() {
        // Sydney: -33.8688 S, San Francisco: -122.4194 W
        val (lat, lon) = Formatters.toDms(-33.8688, -122.4194)
        assertEquals("33° 52' 08\" S", lat)
        assertEquals("122° 25' 10\" W", lon)
    }

    @Test
    fun `toDms handles small negative fractions without negative zero`() {
        val (lat, lon) = Formatters.toDms(-0.5, -0.25)
        assertEquals("0° 30' 00\" S", lat)
        assertEquals("0° 15' 00\" W", lon)
    }

    @Test
    fun `toDms handles zero equator and prime meridian`() {
        val (lat, lon) = Formatters.toDms(0.0, 0.0)
        assertEquals("0° 00' 00\" N", lat)
        assertEquals("0° 00' 00\" E", lon)
    }

    @Test
    fun `toDms carries over rounding near 60 arcseconds`() {
        // 10.99999 degrees should carry cleanly into 11° 00' 00" N, never 60" or 60'
        val lat = Formatters.formatLatitudeDms(10.99999)
        assertEquals("11° 00' 00\" N", lat)
        assertTrue(!lat.contains("60'"))
        assertTrue(!lat.contains("60\""))
    }

    @Test
    fun `kmToMiles converts accurately`() {
        assertEquals(0.0, Formatters.kmToMiles(0.0), 1e-6)
        assertEquals(0.621371, Formatters.kmToMiles(1.0), 1e-4)
        assertEquals(62.1371, Formatters.kmToMiles(100.0), 1e-2)
    }

    @Test
    fun `metersToFeet converts accurately`() {
        assertEquals(0.0, Formatters.metersToFeet(0.0), 1e-6)
        assertEquals(3.28084, Formatters.metersToFeet(1.0), 1e-4)
        assertEquals(328.084, Formatters.metersToFeet(100.0), 1e-2)
    }

    @Test
    fun `formatDistance respects selected unit`() {
        assertEquals("3,120 km", Formatters.formatDistance(3120.0, DistanceUnit.KM))
        assertEquals("1,939 mi", Formatters.formatDistance(3120.0, DistanceUnit.MILES))
    }

    @Test
    fun `formatAltitude respects selected unit`() {
        assertEquals("100 m", Formatters.formatAltitude(100.0, AltitudeUnit.METERS))
        assertEquals("328 ft", Formatters.formatAltitude(100.0, AltitudeUnit.FEET))
    }

    @Test
    fun `formatCoordinates switches between Decimal and DMS`() {
        val (decLat, decLon) = Formatters.formatCoordinates(37.7749, -122.4194, CoordinateFormat.DECIMAL)
        assertEquals("37.7749°", decLat)
        assertEquals("-122.4194°", decLon)

        val (dmsLat, dmsLon) = Formatters.formatCoordinates(37.7749, -122.4194, CoordinateFormat.DMS)
        assertEquals("37° 46' 30\" N", dmsLat)
        assertEquals("122° 25' 10\" W", dmsLon)
    }

    @Test
    fun `formatSpeed respects kmh and mph units`() {
        assertEquals("36.0 km/h", Formatters.formatSpeed(10f, DistanceUnit.KM))
        assertEquals("22.4 mph", Formatters.formatSpeed(10f, DistanceUnit.MILES))
        assertEquals("0.0 km/h", Formatters.formatSpeed(-5f, DistanceUnit.KM))
    }

    @Test
    fun `formatElapsedTime formats minutes-seconds and hours`() {
        assertEquals("00:00", Formatters.formatElapsedTime(0L))
        assertEquals("01:05", Formatters.formatElapsedTime(65_000L))
        assertEquals("1:01:05", Formatters.formatElapsedTime(3_665_000L))
    }

    @Test
    fun `buildLocationShareText outputs offline plain text without web URLs`() {
        val text = Formatters.buildLocationShareText(
            latitude = 28.61390,
            longitude = 77.20900,
            altitudeMeters = 216.0,
            coordinateFormat = CoordinateFormat.DECIMAL,
            altitudeUnit = AltitudeUnit.METERS,
        )
        assertTrue(text.contains("28.6139°"))
        assertTrue(text.contains("77.2090°"))
        assertTrue(text.contains("216 m"))
        assertTrue(text.contains("geo:28.61390,77.20900"))
        assertTrue(!text.contains("http://"))
        assertTrue(!text.contains("https://"))
    }
}
