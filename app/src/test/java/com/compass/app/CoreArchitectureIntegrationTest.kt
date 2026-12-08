package com.compass.app

import com.compass.app.core.heading.CoreHeadingCoordinator
import com.compass.app.core.location.ActiveLocation
import com.compass.app.core.location.CoreLocationRepository
import com.compass.app.core.location.InMemoryLastKnownLocationStore
import com.compass.app.core.location.LocationFixValidator
import com.compass.app.core.location.LocationQuality
import com.compass.app.core.location.LocationSource
import com.compass.app.core.location.LocationSourceMode
import com.compass.app.core.location.NearestCityLocator
import com.compass.app.core.share.ShareBuilder
import com.compass.app.core.target.CompassTarget
import com.compass.app.core.target.TargetRepository
import com.compass.app.core.time.FixedTimeProvider
import com.compass.app.core.track.TrackRecorder
import com.compass.app.data.AltitudeUnit
import com.compass.app.data.CoordinateFormat
import com.compass.app.data.CoordinatePrecision
import com.compass.app.data.NorthMode
import com.compass.app.sensors.CompassSensorStatus
import com.compass.app.sensors.PhonePosture
import com.compass.app.sensors.SensorAccuracy
import com.compass.app.utils.Formatters
import com.compass.app.utils.GeoUtils
import com.compass.app.utils.PanchangEngine
import com.compass.app.utils.PrayerTimesEngine
import com.compass.app.utils.QiblaUtils
import com.compass.app.utils.SunMoonUtils
import com.compass.app.utils.TripFix
import com.compass.app.utils.WorldCitiesCatalog
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.TimeZone
import kotlin.math.abs

/**
 * Pure-JVM unit & integration tests verifying the unified core repositories:
 * [CoreLocationRepository], [CoreHeadingCoordinator], [TargetRepository],
 * [TrackRecorder], [FixedTimeProvider], [ShareBuilder], and cross-feature coordination.
 */
class CoreArchitectureIntegrationTest {

    // Fixed UTC instant: 2026-06-21T06:00:00Z (June solstice morning in India & Europe)
    private val solsticeUtcMillis = 1_782_021_600_000L

    @Test
    fun locationRepository_enforcesPriorityAndFallbackToLastKnownAndHome() {
        val clock = FixedTimeProvider(solsticeUtcMillis)
        val store = InMemoryLastKnownLocationStore()
        val repo = CoreLocationRepository(timeProvider = clock, lastKnownStore = store)

        assertNull(repo.activeLocation.value)
        assertEquals(LocationQuality.NONE, repo.locationQuality.value)

        // 3. Home city when no GPS or last-known exists
        val delhi = WorldCitiesCatalog.cities.first { it.name.contains("Delhi", ignoreCase = true) }
        repo.setHomeCity(delhi)
        val afterHome = repo.activeLocation.value
        assertNotNull(afterHome)
        assertEquals(LocationSource.CITY_LIST, afterHome?.source)
        assertEquals(delhi.latitude, afterHome?.latitude ?: Double.NaN, 1e-6)

        // 2. Last-known overrides Home city when seeded
        repo.seedLastKnownIfMissing(
            latitude = 25.4358,
            longitude = 81.8463,
            altitudeMeters = 98.0,
            accuracyMeters = 18f,
            timestampMillis = solsticeUtcMillis - 60_000L,
        )
        val afterLastKnown = repo.activeLocation.value
        assertEquals(LocationSource.LAST_KNOWN, afterLastKnown?.source)
        assertEquals(LocationQuality.WEAK, repo.locationQuality.value)

        // 1. Valid live GPS overrides Last Known and Home
        val accepted = repo.ingestLiveFix(
            latitude = 25.3176,
            longitude = 82.9739,
            altitudeMeters = 81.0,
            accuracyMeters = 8f,
            timestampMillis = solsticeUtcMillis,
        )
        assertTrue(accepted)
        val live = repo.activeLocation.value
        assertEquals(LocationSource.LIVE_GPS, live?.source)
        assertEquals(LocationQuality.GOOD, repo.locationQuality.value)
        assertEquals(25.3176, live?.latitude ?: Double.NaN, 1e-6)

        // Clearing persisted last known drops back to Home city
        repo.clearPersistedLastKnown()
        val backToHome = repo.activeLocation.value
        assertEquals(LocationSource.CITY_LIST, backToHome?.source)
        assertEquals(delhi.latitude, backToHome?.latitude ?: Double.NaN, 1e-6)
    }

    @Test
    fun locationRepository_fallsBackToLastKnownWhenLiveFixBecomesStale() {
        val clock = FixedTimeProvider(solsticeUtcMillis)
        val store = InMemoryLastKnownLocationStore()
        val repo = CoreLocationRepository(timeProvider = clock, lastKnownStore = store)

        assertTrue(
            repo.ingestLiveFix(
                latitude = 25.4358,
                longitude = 81.8463,
                altitudeMeters = 98.0,
                accuracyMeters = 10f,
                timestampMillis = solsticeUtcMillis,
            ),
        )
        assertEquals(LocationSource.LIVE_GPS, repo.activeLocation.value?.source)

        // Advance clock by 5 minutes (> MAX_LIVE_FIX_AGE_MS = 2 min) and trigger recomputation via clearHomeLocation
        clock.advanceBy(300_000L)
        repo.clearHomeLocation()
        assertEquals(LocationSource.LAST_KNOWN, repo.activeLocation.value?.source)
        assertEquals(LocationQuality.WEAK, repo.locationQuality.value)
    }

    @Test
    fun locationFixValidator_rejectsInvalidStaleOutOfOrderAndPoorAccuracyFixes() {
        val now = solsticeUtcMillis
        assertFalse(LocationFixValidator.isCoordinateValid(Double.NaN, 80.0))
        assertFalse(LocationFixValidator.isCoordinateValid(91.0, 80.0))
        assertFalse(LocationFixValidator.isCoordinateValid(25.0, -181.0))
        assertTrue(LocationFixValidator.isCoordinateValid(25.4358, 81.8463))

        // Poor accuracy rejected (> 50 m)
        assertFalse(
            LocationFixValidator.shouldAcceptLiveFix(
                latitude = 25.4358,
                longitude = 81.8463,
                accuracyMeters = 120f,
                timestampMillis = now,
                nowMillis = now,
                lastAcceptedTimestampMillis = null,
                maxAccuracyMeters = 50f,
            ),
        )
        // Out-of-order timestamp rejected
        assertFalse(
            LocationFixValidator.shouldAcceptLiveFix(
                latitude = 25.4358,
                longitude = 81.8463,
                accuracyMeters = 12f,
                timestampMillis = now - 5_000L,
                nowMillis = now,
                lastAcceptedTimestampMillis = now,
                maxAccuracyMeters = 50f,
            ),
        )
        // Stale fix (> 120s old) rejected
        assertFalse(
            LocationFixValidator.shouldAcceptLiveFix(
                latitude = 25.4358,
                longitude = 81.8463,
                accuracyMeters = 12f,
                timestampMillis = now - 180_000L,
                nowMillis = now,
                lastAcceptedTimestampMillis = null,
                maxAccuracyMeters = 50f,
            ),
        )
        // Valid live fix accepted
        assertTrue(
            LocationFixValidator.shouldAcceptLiveFix(
                latitude = 25.4358,
                longitude = 81.8463,
                accuracyMeters = 12f,
                timestampMillis = now,
                nowMillis = now,
                lastAcceptedTimestampMillis = now - 2_000L,
                maxAccuracyMeters = 50f,
            ),
        )

        // Quality evaluation
        assertEquals(
            LocationQuality.GOOD,
            LocationFixValidator.evaluateQuality(LocationSource.LIVE_GPS, 12f, now, now),
        )
        assertEquals(
            LocationQuality.WEAK,
            LocationFixValidator.evaluateQuality(LocationSource.LIVE_GPS, 35f, now, now),
        )
        assertEquals(
            LocationQuality.WEAK,
            LocationFixValidator.evaluateQuality(LocationSource.LAST_KNOWN, 5f, now, now),
        )
    }

    @Test
    fun nearestCityLocator_resolvesKnownCoordinatesOffline() {
        val delhiMatch = NearestCityLocator.findNearest(28.6139, 77.2090)
        assertNotNull(delhiMatch)
        assertTrue(
            "Expected Delhi match, got ${delhiMatch?.displayLabel}",
            delhiMatch?.displayLabel?.contains("Delhi", ignoreCase = true) == true,
        )
        assertTrue((delhiMatch?.distanceKm ?: 999.0) < 15.0)

        val londonMatch = NearestCityLocator.findNearest(51.5074, -0.1278)
        assertNotNull(londonMatch)
        assertTrue(
            "Expected London match, got ${londonMatch?.displayLabel}",
            londonMatch?.displayLabel?.contains("London", ignoreCase = true) == true,
        )
        assertNull(NearestCityLocator.findNearest(Double.NaN, 0.0))
    }

    @Test
    fun referenceCounting_managesLocationAndHeadingHardwareLifecycle() {
        val clock = FixedTimeProvider(solsticeUtcMillis)
        var currentMode = LocationSourceMode.AUTOMATIC
        val hardwareEvents = mutableListOf<Triple<Boolean, Boolean, LocationSourceMode>>()
        val locationRepo = CoreLocationRepository(
            timeProvider = clock,
            lastKnownStore = InMemoryLastKnownLocationStore(),
            sourceModeProvider = { currentMode },
            onHardwareActiveChanged = { active, highAcc, mode ->
                hardwareEvents.add(Triple(active, highAcc, mode))
            },
        )

        val lease1 = locationRepo.acquire(highAccuracy = false)
        assertEquals(1, locationRepo.activeConsumerCount.value)
        assertEquals(Triple(true, false, LocationSourceMode.AUTOMATIC), hardwareEvents.last())

        // High-accuracy consumer escalates hardware state
        val lease2 = locationRepo.acquire(highAccuracy = true)
        assertEquals(2, locationRepo.activeConsumerCount.value)
        assertEquals(Triple(true, true, LocationSourceMode.AUTOMATIC), hardwareEvents.last())

        // Switching to GPS_ONLY notifies hardware immediately
        currentMode = LocationSourceMode.GPS_ONLY
        locationRepo.refreshHardwareConfig()
        assertEquals(Triple(true, true, LocationSourceMode.GPS_ONLY), hardwareEvents.last())

        // Closing lease2 drops highAccuracy back to false while keeping hardware active
        lease2.close()
        assertEquals(1, locationRepo.activeConsumerCount.value)
        assertEquals(Triple(true, false, LocationSourceMode.GPS_ONLY), hardwareEvents.last())

        // Closing last lease stops hardware; double-close is idempotent
        lease1.close()
        lease1.close()
        assertEquals(0, locationRepo.activeConsumerCount.value)
        assertEquals(Triple(false, false, LocationSourceMode.GPS_ONLY), hardwareEvents.last())

        // Heading reference counting & True vs Magnetic projection
        val sensorEvents = mutableListOf<Boolean>()
        val heading = CoreHeadingCoordinator(onSensorActiveChanged = { sensorEvents.add(it) })
        val h1 = heading.acquire()
        val h2 = heading.acquire()
        assertEquals(listOf(true), sensorEvents)
        assertEquals(2, heading.activeConsumerCount.value)

        heading.updatePosture(PhonePosture.UPRIGHT)
        heading.updateDeclination(5.5f)
        heading.updateNorthMode(NorthMode.MAGNETIC_NORTH)
        heading.publishSensorStatus(
            CompassSensorStatus.Active(
                headingDegrees = 358.0f,
                accuracy = SensorAccuracy.HIGH,
                fieldMagnitudeUt = 45.0f,
                isMagneticInterference = false,
            ),
        )
        assertEquals(358.0f, heading.headingState.value.displayHeadingDegrees ?: -1f, 0.01f)
        assertFalse(heading.headingState.value.isTrueNorthActive)

        heading.updateNorthMode(NorthMode.TRUE_NORTH)
        assertTrue(heading.headingState.value.isTrueNorthActive)
        // 358.0 + 5.5 = 363.5 -> normalized 3.5 deg
        assertEquals(3.5f, heading.headingState.value.displayHeadingDegrees ?: -1f, 0.01f)

        h1.close()
        assertEquals(1, heading.activeConsumerCount.value)
        assertEquals(listOf(true), sensorEvents)
        h2.close()
        assertEquals(0, heading.activeConsumerCount.value)
        assertEquals(listOf(true, false), sensorEvents)
    }

    @Test
    fun targetRepository_resolvesWaypointQiblaBacktrackAndSunConsistently() {
        val repo = TargetRepository()
        val prayagraj = ActiveLocation(
            latitude = 25.4358,
            longitude = 81.8463,
            altitudeMeters = 98.0,
            timestampMillis = solsticeUtcMillis,
            source = LocationSource.LIVE_GPS,
        )

        // Waypoint bearing & distance matches GeoUtils.vincentyInverse
        val targetWaypoint = CompassTarget.Waypoint(
            id = "wp-1",
            label = "Varanasi",
            latitude = 25.3176,
            longitude = 82.9739,
        )
        repo.setTarget(targetWaypoint)
        val resolvedWp = repo.resolve(location = prayagraj, timeMillis = solsticeUtcMillis)
        val expectedInv = GeoUtils.vincentyInverse(25.4358, 81.8463, 25.3176, 82.9739)
        assertNotNull(resolvedWp)
        assertEquals(expectedInv.initialBearingDeg, resolvedWp?.bearingDegrees ?: -1.0, 1e-4)
        assertEquals(expectedInv.distanceMeters, resolvedWp?.distanceMeters ?: -1.0, 1e-2)

        // Qibla matches QiblaUtils
        repo.setTarget(CompassTarget.Qibla)
        val resolvedQibla = repo.resolve(location = prayagraj, timeMillis = solsticeUtcMillis)
        assertEquals(
            QiblaUtils.qiblaBearing(prayagraj.latitude, prayagraj.longitude),
            resolvedQibla?.bearingDegrees ?: -1.0,
            1e-4,
        )

        // Backtrack point resolves distance & bearing
        repo.setTarget(
            CompassTarget.BacktrackPoint(
                label = "Start",
                latitude = 25.4458,
                longitude = 81.8463,
            ),
        )
        val resolvedBt = repo.resolve(location = prayagraj, timeMillis = solsticeUtcMillis)
        assertNotNull(resolvedBt)
        assertTrue(abs((resolvedBt?.bearingDegrees ?: 999.0)) < 1.0 || abs((resolvedBt?.bearingDegrees ?: 0.0) - 360.0) < 1.0)
        assertTrue((resolvedBt?.distanceMeters ?: 0.0) in 1050.0..1150.0)

        // Sun resolves to valid azimuth & altitude matching SunMoonUtils
        repo.setTarget(CompassTarget.Sun)
        val resolvedSun = repo.resolve(location = prayagraj, timeMillis = solsticeUtcMillis)
        val sunDirect = SunMoonUtils.sunPosition(25.4358, 81.8463, solsticeUtcMillis, 98.0)
        assertEquals(sunDirect.azimuthDegrees, resolvedSun?.bearingDegrees ?: -1.0, 1e-4)
        assertEquals(sunDirect.altitudeDegrees, resolvedSun?.altitudeDegrees ?: -999.0, 1e-4)

        repo.clearTarget()
        assertNull(repo.activeTarget.value)
        assertNull(repo.resolve(location = prayagraj, timeMillis = solsticeUtcMillis))
    }

    @Test
    fun trackRecorder_unifiesTripMetricsAndBacktrackBreadcrumbs() {
        val recorder = TrackRecorder(spacingMeters = 25f, maxAccuracyMeters = 30f)
        val t0 = solsticeUtcMillis
        recorder.start(nowMs = t0)

        // Walk ~111 m north in 4 steps of ~27.7 m every 10 seconds
        val points = listOf(
            25.43500 to 81.84630,
            25.43525 to 81.84630,
            25.43550 to 81.84630,
            25.43575 to 81.84630,
            25.43600 to 81.84630,
        )
        points.forEachIndexed { idx, (lat, lon) ->
            recorder.onFix(
                TripFix(
                    latitude = lat,
                    longitude = lon,
                    accuracyMeters = 6f,
                    speedMetersPerSecond = 2.7f,
                    speedAccuracyMetersPerSecond = 0.2f,
                    timestampMillis = t0 + idx * 10_000L,
                ),
            )
        }
        val snap = recorder.onTick(nowMs = t0 + 40_000L)

        // 0.001 deg latitude at 25.4 deg N is ~110.8 m
        assertTrue("Expected distance ~110.8 m, got ${snap.distanceMeters}", snap.distanceMeters in 105.0..116.0)
        assertEquals(40_000L, snap.elapsedMillis)
        assertTrue("Expected positive average speed, got ${snap.averageSpeedMps}", snap.averageSpeedMps > 2.0f)
        assertEquals(5, snap.breadcrumbs.size)

        // Sum of breadcrumb segments matches Trip distance within < 1 m
        var crumbSum = 0.0
        for (i in 1 until snap.breadcrumbs.size) {
            val prev = snap.breadcrumbs[i - 1]
            val cur = snap.breadcrumbs[i]
            crumbSum += GeoUtils.distanceMeters(prev.latitude, prev.longitude, cur.latitude, cur.longitude)
        }
        assertEquals(snap.distanceMeters, crumbSum, 1.0)

        // Pause freezes recording and ignores further fixes
        recorder.pause(nowMs = t0 + 45_000L)
        val beforeIgnored = recorder.currentSnapshot.distanceMeters
        recorder.onFix(
            TripFix(
                latitude = 25.43800,
                longitude = 81.84630,
                accuracyMeters = 5f,
                speedMetersPerSecond = 3.0f,
                speedAccuracyMetersPerSecond = 0.2f,
                timestampMillis = t0 + 50_000L,
            ),
        )
        assertEquals(beforeIgnored, recorder.currentSnapshot.distanceMeters, 1e-6)
    }

    @Test
    fun timeProvider_and_shareBuilder_behaveDeterministically() {
        val clock = FixedTimeProvider(solsticeUtcMillis, TimeZone.getTimeZone("Asia/Kolkata"))
        assertEquals(solsticeUtcMillis, clock.nowMillis())
        clock.setTimeTravelOffsetMillis(3_600_000L)
        assertEquals(solsticeUtcMillis + 3_600_000L, clock.nowMillis())
        assertEquals(solsticeUtcMillis, clock.realNowMillis())
        clock.shiftTimeTravelBy(1_800_000L)
        assertEquals(solsticeUtcMillis + 5_400_000L, clock.nowMillis())
        clock.resetTimeTravel()
        assertEquals(solsticeUtcMillis, clock.nowMillis())

        // ShareBuilder privacy masking & rounded precision
        val masked = ShareBuilder.formatCoordinates(
            latitude = 25.435812,
            longitude = 81.846345,
            format = CoordinateFormat.DECIMAL,
            precision = CoordinatePrecision.EXACT,
            privacyModeEnabled = true,
        )
        assertEquals(Formatters.MASKED_COORDINATE_PLACEHOLDER, masked)

        val approxUrl = ShareBuilder.buildMapsUrl(
            latitude = 25.435812,
            longitude = 81.846345,
            precision = CoordinatePrecision.APPROX_1KM,
        )
        assertTrue(approxUrl.startsWith("https://maps.google.com/?q=25.440000,81.850000"))

        val geoUri = ShareBuilder.buildGeoUri(
            latitude = 25.4358,
            longitude = 81.8463,
            label = "Sangam Camp",
            precision = CoordinatePrecision.EXACT,
        )
        assertTrue(geoUri.startsWith("geo:25.435800,81.846300?q=25.435800,81.846300("))
        assertTrue(geoUri.contains("Sangam"))

        val shareText = ShareBuilder.buildFullLocationShareText(
            latitude = 25.4358,
            longitude = 81.8463,
            format = CoordinateFormat.DECIMAL,
            precision = CoordinatePrecision.EXACT,
            label = "Camp",
            altitudeMeters = 98.0,
            altitudeUnit = AltitudeUnit.METERS,
            extraSummary = "Clear sky",
        )
        assertTrue(shareText.contains("Camp"))
        assertTrue(shareText.contains("Alt:"))
        assertTrue(shareText.contains("Clear sky"))
        assertTrue(shareText.contains("https://maps.google.com/?q="))
    }

    @Test
    fun singleLocationChange_propagatesConsistentlyAcrossPanchangPrayerSunAndQibla() {
        val clock = FixedTimeProvider(solsticeUtcMillis, TimeZone.getTimeZone("UTC"))
        val locationRepo = CoreLocationRepository(
            timeProvider = clock,
            lastKnownStore = InMemoryLastKnownLocationStore(),
        )

        // Step 1: Place active location in Prayagraj, India (25.4358 N, 81.8463 E)
        locationRepo.setHomeLocation(
            ActiveLocation(
                latitude = 25.4358,
                longitude = 81.8463,
                altitudeMeters = 98.0,
                timestampMillis = solsticeUtcMillis,
                source = LocationSource.MANUAL,
                label = "Prayagraj",
            ),
        )
        val locIndia = requireNotNull(locationRepo.activeLocation.value)
        val ist = TimeZone.getTimeZone("Asia/Kolkata")
        val londonTz = TimeZone.getTimeZone("Europe/London")

        val panchangIndia = PanchangEngine.computeDailyPanchang(
            year = 2026,
            month1Based = 6,
            day = 21,
            latDeg = locIndia.latitude,
            lonDeg = locIndia.longitude,
            elevationMeters = locIndia.altitudeMeters ?: 0.0,
            timeZone = ist,
        )
        val prayersIndia = PrayerTimesEngine.computeDailyPrayerTimes(
            year = 2026,
            month1Based = 6,
            day = 21,
            latDeg = locIndia.latitude,
            lonDeg = locIndia.longitude,
            elevationMeters = locIndia.altitudeMeters ?: 0.0,
            timeZone = ist,
        )
        val sunIndia = SunMoonUtils.sunPosition(locIndia.latitude, locIndia.longitude, clock.nowMillis(), 98.0)
        val qiblaIndia = QiblaUtils.qiblaBearing(locIndia.latitude, locIndia.longitude)

        // Panchang & PrayerTimes share the exact same solar sunrise/sunset calculation
        assertEquals(panchangIndia.sunriseMillis, prayersIndia.sunriseMillis)
        // From India, Qibla points west-southwest (~260-280 deg)
        assertTrue("Expected India Qibla ~260-285 deg, got $qiblaIndia", qiblaIndia in 260.0..285.0)

        // Step 2: Move single shared ActiveLocation to London (51.5074 N, -0.1278 W)
        locationRepo.setHomeLocation(
            ActiveLocation(
                latitude = 51.5074,
                longitude = -0.1278,
                altitudeMeters = 11.0,
                timestampMillis = solsticeUtcMillis,
                source = LocationSource.MANUAL,
                label = "London",
            ),
        )
        val locLondon = requireNotNull(locationRepo.activeLocation.value)

        val panchangLondon = PanchangEngine.computeDailyPanchang(
            year = 2026,
            month1Based = 6,
            day = 21,
            latDeg = locLondon.latitude,
            lonDeg = locLondon.longitude,
            elevationMeters = locLondon.altitudeMeters ?: 0.0,
            timeZone = londonTz,
        )
        val prayersLondon = PrayerTimesEngine.computeDailyPrayerTimes(
            year = 2026,
            month1Based = 6,
            day = 21,
            latDeg = locLondon.latitude,
            lonDeg = locLondon.longitude,
            elevationMeters = locLondon.altitudeMeters ?: 0.0,
            timeZone = londonTz,
        )
        val sunLondon = SunMoonUtils.sunPosition(locLondon.latitude, locLondon.longitude, clock.nowMillis(), 11.0)
        val qiblaLondon = QiblaUtils.qiblaBearing(locLondon.latitude, locLondon.longitude)

        // Sunrise in London is hours after sunrise in India (epoch UTC)
        assertEquals(panchangLondon.sunriseMillis, prayersLondon.sunriseMillis)
        assertNotEquals(panchangIndia.sunriseMillis, panchangLondon.sunriseMillis)
        val indiaSunrise = requireNotNull(panchangIndia.sunriseMillis)
        val londonSunrise = requireNotNull(panchangLondon.sunriseMillis)
        assertTrue("London sunrise in UTC should be later than India sunrise", londonSunrise > indiaSunrise)

        // From London, Qibla points southeast (~115-125 deg)
        assertTrue("Expected London Qibla ~115-125 deg, got $qiblaLondon", qiblaLondon in 115.0..125.0)

        // Sun elevation at 06:00 UTC is much higher in India (11:30 IST near solar noon) than London (06:00 UTC early morning)
        assertTrue(
            "Expected higher Sun altitude in India (${sunIndia.altitudeDegrees}) than London (${sunLondon.altitudeDegrees})",
            sunIndia.altitudeDegrees > sunLondon.altitudeDegrees + 40.0,
        )
    }
}
