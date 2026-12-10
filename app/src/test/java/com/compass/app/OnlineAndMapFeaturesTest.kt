package com.compass.app

import com.compass.app.core.location.ActiveLocation
import com.compass.app.core.location.LocationQuality
import com.compass.app.core.location.LocationSource
import com.compass.app.core.location.MapProviderResolver
import com.compass.app.core.location.PickedLocationValidator
import com.compass.app.core.location.ResolvedMapProvider
import com.compass.app.core.online.OnlineCheckCategory
import com.compass.app.core.online.OnlineHttpClient
import com.compass.app.core.online.OnlineParsers
import com.compass.app.core.online.OnlineResponse
import com.compass.app.core.online.OnlineSources
import com.compass.app.core.online.OnlineVerificationEngine
import com.compass.app.core.online.OnlineVerificationSnapshot
import com.compass.app.core.online.VerificationReportFormatter
import com.compass.app.core.online.VerificationRow
import com.compass.app.core.online.VerificationStatus
import com.compass.app.core.time.FixedTimeProvider
import com.compass.app.data.AppSettings
import com.compass.app.data.MapProviderPreference
import com.compass.app.data.OnlineLocationPrecision
import com.compass.app.data.TimeFormat
import com.compass.app.ui.birthday.BirthdaySkyBannerFormatter
import com.compass.app.ui.birthday.BirthdaySkySessionState
import com.compass.app.ui.sky.SkyViewMode
import com.compass.app.utils.BirthdaySkyEngine
import com.compass.app.utils.PrayerAdjustments
import com.compass.app.utils.PrayerName
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.util.TimeZone

/**
 * Pure-JVM unit tests covering:
 * - Zero "offline" marketing claims in strings.xml, README.md, and docs/
 * - Coordinate validation & longitude normalization for "Choose on map"
 * - Map provider resolution (Auto / Google / OpenStreetMap x key availability)
 * - Coordinate precision rounding and HTTPS URL generation
 * - Defensive parsers for Open-Meteo, sunrise-sunset.org, Aladhan, JPL Horizons, and HTTP Date
 * - Tolerance & status classification + clamped prayer adjustment suggestions
 * - Consent gating ensuring zero HTTP calls until enabled and accepted
 * - Copyable report coordinate privacy (omitted by default)
 * - Unified Birthday Sky session state restoration and banner formatting
 */
class OnlineAndMapFeaturesTest {

    private fun resolveRepoRoot(): File {
        val cwd = File(System.getProperty("user.dir") ?: ".")
        val candidates = listOf(cwd, cwd.parentFile).filterNotNull()
        return candidates.firstOrNull { File(it, "README.md").exists() && File(it, "app").exists() }
            ?: cwd
    }

    @Test
    fun stringsXmlAndDocs_containNoOfflineClaims() {
        val root = resolveRepoRoot()
        val filesToAudit = listOf(
            File(root, "app/src/main/res/values/strings.xml"),
            File(root, "README.md"),
            File(root, "docs/ACCURACY.md"),
            File(root, "docs/VERIFY.md"),
        )
        val forbiddenPhrases = listOf(
            "offline",
            "nothing leaves your device",
            "no network permission",
            "calculated offline",
        )
        for (file in filesToAudit) {
            assertTrue("Expected file to exist: ${file.absolutePath}", file.exists())
            val content = file.readText()
            for (phrase in forbiddenPhrases) {
                assertFalse(
                    "Found forbidden phrase '$phrase' in ${file.name}",
                    content.contains(phrase, ignoreCase = true),
                )
            }
        }
    }

    @Test
    fun pickedLocationValidator_normalizesLongitudeAndRejectsInvalid() {
        assertEquals(-170.0, PickedLocationValidator.normalizeLongitude(190.0), 1e-9)
        assertEquals(175.0, PickedLocationValidator.normalizeLongitude(-185.0), 1e-9)
        assertEquals(-180.0, PickedLocationValidator.normalizeLongitude(-180.0), 1e-9)
        assertEquals(180.0, PickedLocationValidator.normalizeLongitude(180.0), 1e-9)
        assertEquals(180.0, PickedLocationValidator.normalizeLongitude(540.0), 1e-9)

        assertNull(PickedLocationValidator.validateAndBuild(Double.NaN, 80.0))
        assertNull(PickedLocationValidator.validateAndBuild(25.0, Double.POSITIVE_INFINITY))
        assertNull(PickedLocationValidator.validateAndBuild(25.0, Double.NEGATIVE_INFINITY))
        assertNull(PickedLocationValidator.validateAndBuild(90.5, 80.0))
        assertNull(PickedLocationValidator.validateAndBuild(-91.0, 80.0))

        val valid = PickedLocationValidator.validateAndBuild(
            latitude = 25.4358,
            longitude = 441.8463, // 441.8463 - 360 = 81.8463
            name = "  Prayagraj  ",
            altitudeMeters = 98.0,
        )
        assertNotNull(valid)
        assertEquals(25.4358, valid?.latitude ?: 0.0, 1e-6)
        assertEquals(81.8463, valid?.longitude ?: 0.0, 1e-4)
        assertEquals("Prayagraj", valid?.name)
        assertEquals(98.0, valid?.altitudeMeters ?: 0.0, 1e-6)

        val outOfRangeAlt = PickedLocationValidator.validateAndBuild(
            latitude = 25.0,
            longitude = 82.0,
            altitudeMeters = 99_999.0,
        )
        assertNotNull(outOfRangeAlt)
        assertNull(outOfRangeAlt?.altitudeMeters)
    }

    @Test
    fun mapProviderResolver_respectsPreferenceAndKeyAvailability() {
        assertEquals(
            ResolvedMapProvider.GOOGLE,
            MapProviderResolver.resolve(MapProviderPreference.AUTO, hasGoogleMapsKey = true),
        )
        assertEquals(
            ResolvedMapProvider.OPENSTREETMAP,
            MapProviderResolver.resolve(MapProviderPreference.AUTO, hasGoogleMapsKey = false),
        )
        assertEquals(
            ResolvedMapProvider.GOOGLE,
            MapProviderResolver.resolve(MapProviderPreference.GOOGLE, hasGoogleMapsKey = true),
        )
        assertEquals(
            ResolvedMapProvider.OPENSTREETMAP,
            MapProviderResolver.resolve(MapProviderPreference.GOOGLE, hasGoogleMapsKey = false),
        )
        assertEquals(
            ResolvedMapProvider.OPENSTREETMAP,
            MapProviderResolver.resolve(MapProviderPreference.OPENSTREETMAP, hasGoogleMapsKey = true),
        )
        assertEquals(
            ResolvedMapProvider.OPENSTREETMAP,
            MapProviderResolver.resolve(MapProviderPreference.OPENSTREETMAP, hasGoogleMapsKey = false),
        )
    }

    @Test
    fun onlineSources_roundsCoordinatesAndUsesHttpsUrlsOnly() {
        val (lat1km, lon1km) = OnlineSources.roundCoordinates(
            25.3176,
            82.9739,
            OnlineLocationPrecision.APPROX_1KM,
        )
        assertEquals(25.32, lat1km, 1e-6)
        assertEquals(82.97, lon1km, 1e-6)

        val (lat100m, lon100m) = OnlineSources.roundCoordinates(
            25.3176,
            82.9739,
            OnlineLocationPrecision.FINE_100M,
        )
        assertEquals(25.318, lat100m, 1e-6)
        assertEquals(82.974, lon100m, 1e-6)

        val elevUrl = OnlineSources.buildOpenMeteoElevationUrl(
            25.3176,
            82.9739,
            OnlineLocationPrecision.APPROX_1KM,
        )
        assertTrue(elevUrl.startsWith("https://"))
        assertTrue(elevUrl.contains("latitude=25.32"))
        assertTrue(elevUrl.contains("longitude=82.97"))
        assertFalse(elevUrl.contains("25.3176"))

        val sunUrl = OnlineSources.buildSunriseSunsetUrl(
            25.3176,
            82.9739,
            2026,
            6,
            21,
            OnlineLocationPrecision.FINE_100M,
        )
        assertTrue(sunUrl.startsWith("https://"))
        assertTrue(sunUrl.contains("lat=25.318"))
        assertTrue(sunUrl.contains("lng=82.974"))
    }

    @Test
    fun onlineParsers_parseValidAndRejectMalformedResponses() {
        // 1. HTTP Date header
        val parsedDate = OnlineParsers.parseHttpDateHeader("Thu, 10 Dec 2026 08:15:30 GMT")
        assertNotNull(parsedDate)
        assertNull(OnlineParsers.parseHttpDateHeader(""))
        assertNull(OnlineParsers.parseHttpDateHeader("not-a-date"))

        // 2. Open-Meteo Elevation
        val elev = OnlineParsers.parseOpenMeteoElevation("""{"elevation":[82.5]}""")
        assertNotNull(elev)
        assertEquals(82.5, elev?.elevationMeters ?: 0.0, 1e-6)
        assertNull(OnlineParsers.parseOpenMeteoElevation("""{"elevation":[]}"""))
        assertNull(OnlineParsers.parseOpenMeteoElevation("""{"bad":true}"""))
        assertNull(OnlineParsers.parseOpenMeteoElevation("""{broken"""))

        // 3. sunrise-sunset.org
        val sunJson = """
            {
              "results": {
                "sunrise": "2026-06-21T00:05:12+00:00",
                "sunset": "2026-06-21T13:32:48Z",
                "solar_noon": "2026-06-21T06:49:00+00:00",
                "civil_twilight_begin": "2026-06-20T23:39:10+00:00",
                "civil_twilight_end": "2026-06-21T13:58:50+00:00"
              },
              "status": "OK"
            }
        """.trimIndent()
        val sun = OnlineParsers.parseSunriseSunset(sunJson)
        assertNotNull(sun)
        assertNotNull(sun?.sunriseUtcMillis)
        assertNotNull(sun?.sunsetUtcMillis)
        assertNotNull(sun?.solarNoonUtcMillis)
        assertNull(OnlineParsers.parseIso8601UtcMillis("1970-01-01T00:00:01+00:00"))
        assertNull(OnlineParsers.parseSunriseSunset("""{"status":"INVALID_REQUEST"}"""))

        // 4. Aladhan timings + Hijri
        val aladhanJson = """
            {
              "code": 200,
              "data": {
                "timings": {
                  "Fajr": "03:49 (IST)",
                  "Dhuhr": "12:19",
                  "Asr": "15:46 (IST)",
                  "Maghrib": "19:03",
                  "Isha": "20:29"
                },
                "date": {
                  "hijri": {
                    "day": "06",
                    "month": { "number": 1, "en": "Muḥarram" },
                    "year": "1448"
                  }
                }
              }
            }
        """.trimIndent()
        val aladhan = OnlineParsers.parseAladhanTimings(aladhanJson)
        assertNotNull(aladhan)
        assertEquals(3 to 49, aladhan?.fajrHm)
        assertEquals(12 to 19, aladhan?.dhuhrHm)
        assertEquals(15 to 46, aladhan?.asrHm)
        assertEquals(19 to 3, aladhan?.maghribHm)
        assertEquals(20 to 29, aladhan?.ishaHm)
        assertEquals(6, aladhan?.hijriDay)
        assertEquals(1, aladhan?.hijriMonth)
        assertEquals(1448, aladhan?.hijriYear)
        assertNull(OnlineParsers.parseAladhanTimings("""{"code":400}"""))

        // 5. NASA JPL Horizons
        val horizonsJson = "{\"result\":\"Header info\\n\$\$SOE\\n 2026-Jun-21 06:00 *m  121.4567  68.2345\\n\$\$EOE\\nFooter\"}"
        val horizons = OnlineParsers.parseJplHorizonsAzAlt(horizonsJson)
        assertNotNull(horizons)
        assertEquals(121.4567, horizons?.azimuthDeg ?: 0.0, 1e-4)
        assertEquals(68.2345, horizons?.elevationDeg ?: 0.0, 1e-4)
        assertNull(OnlineParsers.parseJplHorizonsAzAlt("""{"result":"No markers here"}"""))
    }

    @Test
    fun verificationEngine_classifiesTolerancesAccurately() {
        val now = 1_782_021_600_000L
        val utc = TimeZone.getTimeZone("UTC")

        // Clock
        assertEquals(
            VerificationStatus.MATCH,
            OnlineVerificationEngine.compareClockOffset(now, now - 2_000L, "Test", now, TimeFormat.HOUR_24, utc).status,
        )
        assertEquals(
            VerificationStatus.SMALL_DIFFERENCE,
            OnlineVerificationEngine.compareClockOffset(now, now - 15_000L, "Test", now, TimeFormat.HOUR_24, utc).status,
        )
        assertEquals(
            VerificationStatus.MISMATCH,
            OnlineVerificationEngine.compareClockOffset(now, now - 90_000L, "Test", now, TimeFormat.HOUR_24, utc).status,
        )

        // Altitude
        assertEquals(
            VerificationStatus.MATCH,
            OnlineVerificationEngine.compareAltitude(105.0, true, 100.0, "Open-Meteo", now).status,
        )
        assertEquals(
            VerificationStatus.SMALL_DIFFERENCE,
            OnlineVerificationEngine.compareAltitude(130.0, false, 100.0, "Open-Meteo", now).status,
        )
        assertEquals(
            VerificationStatus.MISMATCH,
            OnlineVerificationEngine.compareAltitude(200.0, true, 100.0, "Open-Meteo", now).status,
        )

        // Time minutes
        assertEquals(
            VerificationStatus.MATCH,
            OnlineVerificationEngine.compareTimestampMinutes(
                "s1", OnlineCheckCategory.SUN_TIMES, "Sunrise", now, now + 30_000L, "Src", now, TimeFormat.HOUR_24, utc,
            ).status,
        )
        assertEquals(
            VerificationStatus.SMALL_DIFFERENCE,
            OnlineVerificationEngine.compareTimestampMinutes(
                "s2", OnlineCheckCategory.SUN_TIMES, "Sunrise", now, now + 120_000L, "Src", now, TimeFormat.HOUR_24, utc,
            ).status,
        )
        assertEquals(
            VerificationStatus.MISMATCH,
            OnlineVerificationEngine.compareTimestampMinutes(
                "s3", OnlineCheckCategory.SUN_TIMES, "Sunrise", now, now + 300_000L, "Src", now, TimeFormat.HOUR_24, utc,
            ).status,
        )
        assertEquals(
            VerificationStatus.COULD_NOT_CHECK,
            OnlineVerificationEngine.compareTimestampMinutes(
                "s4", OnlineCheckCategory.SUN_TIMES, "Sunrise", now, null, "Src", now, TimeFormat.HOUR_24, utc,
            ).status,
        )

        // Hijri date
        assertEquals(
            VerificationStatus.MATCH,
            OnlineVerificationEngine.compareHijriDate(6, 1, 1448, 6, 1, 1448, "Aladhan", now).status,
        )
        assertEquals(
            VerificationStatus.SMALL_DIFFERENCE,
            OnlineVerificationEngine.compareHijriDate(6, 1, 1448, 7, 1, 1448, "Aladhan", now).status,
        )
        assertEquals(
            VerificationStatus.MISMATCH,
            OnlineVerificationEngine.compareHijriDate(6, 1, 1448, 9, 1, 1448, "Aladhan", now).status,
        )

        // Sky angle
        assertEquals(
            VerificationStatus.MATCH,
            OnlineVerificationEngine.compareSkyAngle(
                "sky_sun", "Sun", 120.0, 45.0, 120.04, 45.02, 0.1, "JPL", now,
            ).status,
        )
        assertEquals(
            VerificationStatus.SMALL_DIFFERENCE,
            OnlineVerificationEngine.compareSkyAngle(
                "sky_sun", "Sun", 120.0, 45.0, 120.2, 45.1, 0.1, "JPL", now,
            ).status,
        )
        assertEquals(
            VerificationStatus.MISMATCH,
            OnlineVerificationEngine.compareSkyAngle(
                "sky_sun", "Sun", 120.0, 45.0, 122.0, 46.0, 0.1, "JPL", now,
            ).status,
        )
    }

    @Test
    fun prayerAdjustmentSuggestion_isClampedToMinus30Plus30() {
        val base = PrayerAdjustments(fajrMin = 25, ishaMin = -28)
        val clampedHigh = OnlineVerificationEngine.buildPrayerAdjustmentSuggestion(
            prayer = PrayerName.FAJR,
            deltaMinutes = 12,
            currentAdjustments = base,
        )
        assertNotNull(clampedHigh)
        assertEquals(5, clampedHigh?.suggestedDeltaMinutes)
        assertEquals(30, clampedHigh?.newTotalAdjustmentMinutes)

        val clampedLow = OnlineVerificationEngine.buildPrayerAdjustmentSuggestion(
            prayer = PrayerName.ISHA,
            deltaMinutes = -10,
            currentAdjustments = base,
        )
        assertNotNull(clampedLow)
        assertEquals(-2, clampedLow?.suggestedDeltaMinutes)
        assertEquals(-30, clampedLow?.newTotalAdjustmentMinutes)

        val alreadyAtLimit = OnlineVerificationEngine.buildPrayerAdjustmentSuggestion(
            prayer = PrayerName.FAJR,
            deltaMinutes = 5,
            currentAdjustments = PrayerAdjustments(fajrMin = 30),
        )
        assertNull(alreadyAtLimit)

        val updated = OnlineVerificationEngine.applyPrayerSuggestion(base, requireNotNull(clampedHigh))
        assertEquals(30, updated.fajrMin)
        assertEquals(-28, updated.ishaMin)
    }

    @Test
    fun consentGating_blocksAllNetworkCallsUntilEnabledAndAccepted() = runTest {
        var callCount = 0
        val fakeClient = object : OnlineHttpClient {
            override suspend fun get(service: OnlineSources.ServiceId, url: String): OnlineResponse {
                callCount++
                return OnlineResponse.Success(
                    statusCode = 200,
                    body = """{"elevation":[95.0]}""",
                    serverDateHeader = "Sun, 21 Jun 2026 06:00:00 GMT",
                    receivedAtDeviceMillis = 1_782_021_600_000L,
                )
            }
        }
        val clock = FixedTimeProvider(1_782_021_600_000L, TimeZone.getTimeZone("UTC"))
        val engine = OnlineVerificationEngine(fakeClient, clock)
        val location = ActiveLocation(
            latitude = 25.4358,
            longitude = 81.8463,
            altitudeMeters = 98.0,
            mslAltitudeMeters = 98.0,
            timestampMillis = 1_782_021_600_000L,
            source = LocationSource.CITY_LIST,
            label = "Prayagraj",
            quality = LocationQuality.GOOD,
        )

        // Default settings: OFF & not accepted -> 0 network calls
        engine.runAll(location, AppSettings(onlineFeaturesEnabled = false, onlineConsentAccepted = false))
        assertEquals(0, callCount)

        // Enabled but not consented -> 0 network calls
        engine.runAll(location, AppSettings(onlineFeaturesEnabled = true, onlineConsentAccepted = false))
        assertEquals(0, callCount)

        // Consented but master switch OFF -> 0 network calls
        engine.runAll(location, AppSettings(onlineFeaturesEnabled = false, onlineConsentAccepted = true))
        assertEquals(0, callCount)

        // Both enabled & consented -> executes network check
        val rows = engine.runCategory(
            OnlineCheckCategory.ALTITUDE,
            location,
            AppSettings(onlineFeaturesEnabled = true, onlineConsentAccepted = true),
        )
        assertEquals(1, callCount)
        assertEquals(1, rows.size)
        assertEquals(VerificationStatus.MATCH, rows.first().status)

        engine.clearResults()
        assertTrue(engine.state.value.allRows.isEmpty())
    }

    @Test
    fun reportFormatter_omitsCoordinatesByDefaultAndRoundsWhenIncluded() {
        val row = VerificationRow(
            id = "altitude",
            category = OnlineCheckCategory.ALTITUDE,
            label = "Elevation (MSL)",
            ourValue = "98 m",
            onlineValue = "95 m MSL",
            differenceText = "+3 m",
            toleranceText = "≤ 15 m",
            status = VerificationStatus.MATCH,
            sourceName = "Open-Meteo Elevation API",
            checkedAtMillis = 1_782_021_600_000L,
        )
        val snapshot = OnlineVerificationSnapshot(
            rowsByCategory = mapOf(OnlineCheckCategory.ALTITUDE to listOf(row)),
            lastCheckedLocationLat = 25.3176,
            lastCheckedLocationLon = 82.9739,
            lastCheckedPrecision = OnlineLocationPrecision.APPROX_1KM,
        )

        val defaultReport = VerificationReportFormatter.formatReport(
            snapshot = snapshot,
            includeRoundedCoordinates = false,
            timeZone = TimeZone.getTimeZone("UTC"),
        )
        assertTrue(defaultReport.contains("Location: omitted"))
        assertFalse(defaultReport.contains("25.32"))
        assertFalse(defaultReport.contains("25.3176"))

        val withCoords = VerificationReportFormatter.formatReport(
            snapshot = snapshot,
            includeRoundedCoordinates = true,
            timeZone = TimeZone.getTimeZone("UTC"),
        )
        assertTrue(withCoords.contains("25.32, 82.97"))
        assertFalse(withCoords.contains("25.3176"))
    }

    @Test
    fun birthdaySkySessionState_restoresPriorSkyStateAndFormatsBanner() {
        val initial = BirthdaySkySessionState()
        val entered = initial.enter(
            currentTimeOffsetMs = 3_600_000L,
            currentTimelapsePlaying = true,
            currentViewMode = SkyViewMode.DOME,
        )
        assertTrue(entered.isActive)
        // Re-entering while active (e.g. editing birth date/place) must preserve original saved state
        val edited = entered.enter(
            currentTimeOffsetMs = 0L,
            currentTimelapsePlaying = false,
            currentViewMode = SkyViewMode.LOOK_AROUND,
        )
        val (cleared, restored) = edited.exit()
        assertFalse(cleared.isActive)
        assertEquals(3_600_000L, restored.timeOffsetMs)
        assertTrue(restored.isTimelapsePlaying)
        assertEquals(SkyViewMode.DOME, restored.viewMode)

        // Banner format check: "Sky on 12 Mar 1998, 06:30 • Prayagraj"
        val utcMillis = BirthdaySkyEngine.localToUtcMillis(
            year = 1998,
            month1Based = 3,
            day = 12,
            hour = 6,
            minute = 30,
            utcOffsetMinutes = 330,
        )
        val banner = BirthdaySkyBannerFormatter.formatBanner(
            displayedUtcMillis = utcMillis,
            utcOffsetMinutes = 330,
            timeUnknown = false,
            sliderOffsetMinutes = 0,
            placeLabel = "Prayagraj, India",
            timeFormat = TimeFormat.HOUR_24,
        )
        assertEquals("Sky on 12 Mar 1998, 06:30 • Prayagraj", banner)

        val unknownTimeBanner = BirthdaySkyBannerFormatter.formatBanner(
            displayedUtcMillis = BirthdaySkyEngine.localToUtcMillis(1998, 3, 12, 12, 0, 330),
            utcOffsetMinutes = 330,
            timeUnknown = true,
            sliderOffsetMinutes = 0,
            placeLabel = "Prayagraj",
            timeFormat = TimeFormat.HOUR_24,
        )
        assertEquals("Sky on 12 Mar 1998, ~12:00 • Prayagraj", unknownTimeBanner)
    }
}
