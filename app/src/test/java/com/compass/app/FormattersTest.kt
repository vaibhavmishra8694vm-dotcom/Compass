package com.compass.app

import com.compass.app.data.AltitudeUnit
import com.compass.app.data.CoordinateFormat
import com.compass.app.data.CoordinatePrecision
import com.compass.app.data.DistanceUnit
import com.compass.app.data.SpeedUnit
import com.compass.app.data.TimeFormat
import com.compass.app.utils.Formatters
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Locale

class FormattersTest {

    @Test
    fun `toDms formats positive northern and eastern coordinates`() {
        val (lat, lon) = Formatters.toDms(21.4225, 39.8262)
        assertEquals("21° 25' 21\" N", lat)
        assertEquals("39° 49' 34\" E", lon)
    }

    @Test
    fun `toDms handles negative southern and western coordinates`() {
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
        val lat = Formatters.formatLatitudeDms(10.99999)
        assertEquals("11° 00' 00\" N", lat)
        assertTrue(!lat.contains("60'"))
        assertTrue(!lat.contains("60\""))
    }

    @Test
    fun `toDdm formats degrees and decimal minutes cleanly`() {
        val (lat, lon) = Formatters.toDdm(37.7749, -122.4194)
        assertEquals("37° 46.494' N", lat)
        assertEquals("122° 25.164' W", lon)

        val carryLat = Formatters.formatLatitudeDdm(10.999999)
        assertEquals("11° 00.000' N", carryLat)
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
    fun `formatCoordinates switches between Decimal DMS and DDM`() {
        val (decLat, decLon) = Formatters.formatCoordinates(37.7749, -122.4194, CoordinateFormat.DECIMAL)
        assertEquals("37.7749°", decLat)
        assertEquals("-122.4194°", decLon)

        val (dmsLat, dmsLon) = Formatters.formatCoordinates(37.7749, -122.4194, CoordinateFormat.DMS)
        assertEquals("37° 46' 30\" N", dmsLat)
        assertEquals("122° 25' 10\" W", dmsLon)

        val (ddmLat, ddmLon) = Formatters.formatCoordinates(37.7749, -122.4194, CoordinateFormat.DDM)
        assertEquals("37° 46.494' N", ddmLat)
        assertEquals("122° 25.164' W", ddmLon)
    }

    @Test
    fun `formatSpeed respects kmh mph mps and knots units`() {
        assertEquals("36.0 km/h", Formatters.formatSpeed(10f, DistanceUnit.KM))
        assertEquals("22.4 mph", Formatters.formatSpeed(10f, DistanceUnit.MILES))
        assertEquals("0.0 km/h", Formatters.formatSpeed(-5f, DistanceUnit.KM))

        assertEquals("36.0 km/h", Formatters.formatSpeed(10f, SpeedUnit.KMH))
        assertEquals("22.4 mph", Formatters.formatSpeed(10f, SpeedUnit.MPH))
        assertEquals("10.0 m/s", Formatters.formatSpeed(10f, SpeedUnit.MPS))
        assertEquals("19.4 kn", Formatters.formatSpeed(10f, SpeedUnit.KNOTS))
        assertEquals("±6 m", Formatters.formatAccuracyMeters(6.2f))
    }

    @Test
    fun `formatElapsedTime formats minutes-seconds and hours`() {
        assertEquals("00:00", Formatters.formatElapsedTime(0L))
        assertEquals("01:05", Formatters.formatElapsedTime(65_000L))
        assertEquals("1:01:05", Formatters.formatElapsedTime(3_665_000L))
    }

    @Test
    fun `formatClockTime respects 12-hour and 24-hour formats`() {
        val cal = java.util.Calendar.getInstance(Locale.US).apply {
            set(2025, 0, 15, 14, 5, 0)
        }
        val formatted12 = Formatters.formatClockTime(cal.timeInMillis, TimeFormat.HOUR_12, Locale.US)
        val formatted24 = Formatters.formatClockTime(cal.timeInMillis, TimeFormat.HOUR_24, Locale.US)
        assertEquals("2:05 PM", formatted12)
        assertEquals("14:05", formatted24)
    }

    @Test
    fun `buildLocationShareText outputs offline plain text and respects shared coordinate precision`() {
        val exactText = Formatters.buildLocationShareText(
            latitude = 28.61394,
            longitude = 77.20906,
            altitudeMeters = 216.0,
            coordinateFormat = CoordinateFormat.DECIMAL,
            altitudeUnit = AltitudeUnit.METERS,
            coordinatePrecision = CoordinatePrecision.EXACT,
        )
        assertTrue(exactText.contains("28.6139°"))
        assertTrue(exactText.contains("77.2091°"))
        assertTrue(exactText.contains("216 m"))
        assertTrue(exactText.contains("geo:28.61394,77.20906"))
        assertTrue(!exactText.contains("http://"))
        assertTrue(!exactText.contains("https://"))

        val approx110m = Formatters.buildLocationShareText(
            latitude = 28.61394,
            longitude = 77.20906,
            altitudeMeters = null,
            coordinateFormat = CoordinateFormat.DECIMAL,
            altitudeUnit = AltitudeUnit.METERS,
            coordinatePrecision = CoordinatePrecision.APPROX_110M,
        )
        assertTrue(approx110m.contains("28.614°"))
        assertTrue(approx110m.contains("77.209°"))
        assertTrue(approx110m.contains("geo:28.614,77.209"))

        val approx1km = Formatters.buildLocationShareText(
            latitude = 28.61394,
            longitude = 77.20906,
            altitudeMeters = null,
            coordinateFormat = CoordinateFormat.DECIMAL,
            altitudeUnit = AltitudeUnit.METERS,
            coordinatePrecision = CoordinatePrecision.APPROX_1KM,
        )
        assertTrue(approx1km.contains("28.61°"))
        assertTrue(approx1km.contains("77.21°"))
        assertTrue(approx1km.contains("geo:28.61,77.21"))
    }

    @Test
    fun `buildShareText formats expected lines with accuracy and maps link`() {
        val text = Formatters.buildShareText(
            latitude = 26.8467,
            longitude = 80.9462,
            accuracyMeters = 8.2f,
            precision = CoordinatePrecision.EXACT,
        )
        assertEquals(
            "My location\n" +
                "26.84670, 80.94620 (about 8 m accuracy)\n" +
                "https://www.google.com/maps/search/?api=1&query=26.84670,80.94620",
            text,
        )
    }

    @Test
    fun `buildShareText handles negative latitude and longitude without changing format`() {
        val text = Formatters.buildShareText(
            latitude = -33.86882,
            longitude = -122.41942,
            accuracyMeters = 14.7f,
            precision = CoordinatePrecision.EXACT,
            label = "Observatory",
        )
        assertEquals(
            "Observatory\n" +
                "-33.86882, -122.41942 (about 15 m accuracy)\n" +
                "https://www.google.com/maps/search/?api=1&query=-33.86882,-122.41942",
            text,
        )
    }

    @Test
    fun `buildShareText respects shared coordinate precision levels and omits missing accuracy`() {
        val approx11m = Formatters.buildShareText(
            latitude = 26.84678,
            longitude = 80.94623,
            accuracyMeters = null,
            precision = CoordinatePrecision.APPROX_11M,
        )
        assertEquals(
            "My location\n" +
                "26.84680, 80.94620\n" +
                "https://www.google.com/maps/search/?api=1&query=26.84680,80.94620",
            approx11m,
        )

        val approx110m = Formatters.buildShareText(
            latitude = 26.84678,
            longitude = 80.94623,
            accuracyMeters = 0f,
            precision = CoordinatePrecision.APPROX_110M,
        )
        assertEquals(
            "My location\n" +
                "26.84700, 80.94600\n" +
                "https://www.google.com/maps/search/?api=1&query=26.84700,80.94600",
            approx110m,
        )

        val approx1km = Formatters.buildShareText(
            latitude = -0.004,
            longitude = 80.94623,
            accuracyMeters = 25f,
            precision = CoordinatePrecision.APPROX_1KM,
        )
        assertEquals(
            "My location\n" +
                "0.00000, 80.95000 (about 25 m accuracy)\n" +
                "https://www.google.com/maps/search/?api=1&query=0.00000,80.95000",
            approx1km,
        )
    }

    @Test
    fun `buildShareText and buildShareCoordinatesOnly always use Locale US dots under comma-decimal locales`() {
        val previous = Locale.getDefault()
        try {
            Locale.setDefault(Locale.GERMANY)
            val germanText = Formatters.buildShareText(
                latitude = 48.13513,
                longitude = -11.58198,
                accuracyMeters = 6f,
                precision = CoordinatePrecision.EXACT,
            )
            assertEquals(
                "My location\n" +
                    "48.13513, -11.58198 (about 6 m accuracy)\n" +
                    "https://www.google.com/maps/search/?api=1&query=48.13513,-11.58198",
                germanText,
            )

            Locale.setDefault(Locale.FRANCE)
            val coordsOnly = Formatters.buildShareCoordinatesOnly(
                latitude = 48.85661,
                longitude = 2.35222,
                precision = CoordinatePrecision.APPROX_11M,
            )
            assertEquals("48.85660, 2.35220", coordsOnly)
        } finally {
            Locale.setDefault(previous)
        }
    }
}
