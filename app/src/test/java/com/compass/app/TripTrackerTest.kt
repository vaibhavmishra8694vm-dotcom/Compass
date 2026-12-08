package com.compass.app

import com.compass.app.utils.TripFix
import com.compass.app.utils.TripTracker
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

class TripTrackerTest {

    private val metersPerDegLat = 111_132.0

    @Test
    fun `simulated straight 300m walk at 1_4 mps with random noise up to 5m stays within 5 percent`() {
        // Test across multiple deterministic RNG seeds to verify robustness of the filter
        for (seed in listOf(42L, 101L, 2026L, 7777L, 99999L)) {
            val rng = Random(seed)
            val tracker = TripTracker(maxAccuracyMeters = 25f)
            tracker.start(nowMs = 0L)

            val startLat = 37.7749
            val startLon = -122.4194
            val metersPerDegLon = metersPerDegLat * cos(Math.toRadians(startLat))

            val totalDistanceMeters = 300.0
            val walkSpeedMps = 1.4
            val totalSeconds = (totalDistanceMeters / walkSpeedMps).toInt() // 214 s

            for (sec in 0..totalSeconds) {
                val trueNorthMeters = (sec * walkSpeedMps).coerceAtMost(totalDistanceMeters)
                // Uniform random noise radius up to 5.0 m in a random direction
                val noiseRadius = rng.nextDouble(0.0, 5.0)
                val noiseAngle = rng.nextDouble(0.0, 2.0 * Math.PI)
                val noisyNorth = trueNorthMeters + noiseRadius * cos(noiseAngle)
                val noisyEast = noiseRadius * sin(noiseAngle)

                val lat = startLat + noisyNorth / metersPerDegLat
                val lon = startLon + noisyEast / metersPerDegLon

                tracker.onFix(
                    lat = lat,
                    lon = lon,
                    accuracyMeters = 5f,
                    speedMps = walkSpeedMps.toFloat(),
                    speedAccuracyMps = 0.3f,
                    timeMillis = (sec + 1) * 1_000L,
                )
            }

            val measured = tracker.state.distanceMeters
            assertTrue(
                "Seed $seed produced $measured m, expected within 5% of 300 m (285..315 m)",
                measured in 285.0..315.0,
            )
            assertTrue("Should have acquired first good fix", tracker.state.hasValidFix)
        }
    }

    @Test
    fun `stationary phone with random noise up to 5m adds under 5m in 2 minutes`() {
        for (seed in listOf(11L, 42L, 88L, 256L, 1024L)) {
            val rng = Random(seed)
            val tracker = TripTracker(maxAccuracyMeters = 25f)
            tracker.start(nowMs = 0L)

            val baseLat = 28.6139
            val baseLon = 77.2090
            val metersPerDegLon = metersPerDegLat * cos(Math.toRadians(baseLat))

            // 120 seconds (2 minutes) of 1 Hz fixes with random noise up to 5 m while stationary
            for (sec in 0..120) {
                val noiseRadius = rng.nextDouble(0.0, 5.0)
                val noiseAngle = rng.nextDouble(0.0, 2.0 * Math.PI)
                val lat = baseLat + (noiseRadius * cos(noiseAngle)) / metersPerDegLat
                val lon = baseLon + (noiseRadius * sin(noiseAngle)) / metersPerDegLon
                val dopplerNoise = rng.nextDouble(0.0, 0.35).toFloat()

                tracker.onFix(
                    lat = lat,
                    lon = lon,
                    accuracyMeters = 6f,
                    speedMps = dopplerNoise,
                    speedAccuracyMps = 0.5f,
                    timeMillis = (sec + 1) * 1_000L,
                )

                // Stationary speed under 0.5 m/s must always clamp cleanly to 0.0 without flicker
                assertEquals(0.0f, tracker.state.currentSpeedMps, 1e-4f)
            }

            val totalDrift = tracker.state.distanceMeters
            assertTrue(
                "Stationary drift for seed $seed was $totalDrift m, expected < 5.0 m",
                totalDrift < 5.0,
            )
        }
    }

    @Test
    fun `poor accuracy stale and out of order fixes do not cause jumps`() {
        val tracker = TripTracker(maxAccuracyMeters = 25f)
        tracker.start(nowMs = 1_000L)

        // Before first good fix, hasValidFix is false ("Waiting for GPS")
        assertFalse(tracker.state.hasValidFix)
        assertNull(tracker.state.currentAccuracyMeters)

        // Poor accuracy fix (> 25 m) rejected before first good fix
        tracker.onFix(
            TripFix(
                lat = 37.7749,
                lon = -122.4194,
                accuracyMeters = 45f,
                speedMps = 12f,
                speedAccuracyMps = null,
                timeMillis = 2_000L,
            ),
        )
        assertFalse(tracker.state.hasValidFix)
        assertEquals(0.0, tracker.state.distanceMeters, 1e-6)

        // First good fix anchors the trip
        tracker.onFix(
            lat = 37.7749,
            lon = -122.4194,
            accuracyMeters = 6f,
            speedMps = 0f,
            speedAccuracyMps = 0.4f,
            timeMillis = 3_000L,
        )
        assertTrue(tracker.state.hasValidFix)
        assertEquals(6f, tracker.state.currentAccuracyMeters)

        // Poor accuracy jump 2 km away (accuracy = 38 m > 25 m) is rejected
        tracker.onFix(
            lat = 37.7949,
            lon = -122.4194,
            accuracyMeters = 38f,
            speedMps = 25f,
            speedAccuracyMps = null,
            timeMillis = 4_000L,
        )
        assertEquals(0.0, tracker.state.distanceMeters, 1e-6)
        assertEquals(38f, tracker.state.lastRejectedAccuracyMeters)

        // Out-of-order fix (timeMillis <= lastAcceptedFix.timestampMillis) is rejected
        tracker.onFix(
            lat = 37.7760,
            lon = -122.4194,
            accuracyMeters = 5f,
            speedMps = 5f,
            speedAccuracyMps = 0.4f,
            timeMillis = 2_500L,
        )
        assertEquals(0.0, tracker.state.distanceMeters, 1e-6)

        // Stale fix (> 15 s older than wall clock nowMs) is rejected
        val stateAfterStale = TripTracker.onLocationUpdate(
            state = tracker.state,
            fix = TripFix(
                lat = 37.7760,
                lon = -122.4194,
                accuracyMeters = 5f,
                speedMps = 5f,
                speedAccuracyMps = 0.4f,
                timeMillis = 5_000L,
            ),
            maxAccuracyMeters = 25f,
            nowMs = 30_000L,
        )
        assertEquals(0.0, stateAfterStale.distanceMeters, 1e-6)
    }

    @Test
    fun `speed does not flicker to 0 on a single missing speed and holds up to 4s before decaying`() {
        val tracker = TripTracker(maxAccuracyMeters = 25f)
        tracker.start(nowMs = 0L)

        val baseLat = 37.7749
        val baseLon = -122.4194

        // Fix 1 at t = 1s with Doppler speed = 2.0 m/s
        tracker.onFix(
            lat = baseLat,
            lon = baseLon,
            accuracyMeters = 5f,
            speedMps = 2.0f,
            speedAccuracyMps = 0.2f,
            timeMillis = 1_000L,
        )
        assertEquals(2.0f, tracker.state.currentSpeedMps, 0.05f)

        // Fix 2 at t = 2s: moved only 1.4 m (< 3.0 m threshold, so segment not yet accepted)
        // AND speedMps is null (single missing speed). Must NOT drop to 0!
        tracker.onFix(
            lat = baseLat + (1.4 / metersPerDegLat),
            lon = baseLon,
            accuracyMeters = 5f,
            speedMps = null,
            speedAccuracyMps = null,
            timeMillis = 2_000L,
        )
        assertEquals(
            "Speed must hold and not drop to 0 on a single missing speed update",
            2.0f,
            tracker.state.currentSpeedMps,
            0.05f,
        )

        // Fix 3 at t = 4.5s (3.5s since last valid speed, still within 4.0s hold window)
        tracker.onFix(
            lat = baseLat + (2.2 / metersPerDegLat),
            lon = baseLon,
            accuracyMeters = 5f,
            speedMps = null,
            speedAccuracyMps = null,
            timeMillis = 4_500L,
        )
        assertEquals(2.0f, tracker.state.currentSpeedMps, 0.05f)

        // At t = 6.5s (5.5s since last valid speed > 4.0s hold window), speed decays smoothly
        tracker.onTick(nowMs = 6_500L)
        assertTrue(
            "Speed should have decayed below 2.0 m/s after 4s hold expires, was ${tracker.state.currentSpeedMps}",
            tracker.state.currentSpeedMps < 1.5f && tracker.state.currentSpeedMps > 0f,
        )

        // At t = 12.0s, speed has decayed below 0.5 m/s and clamps cleanly to 0.0
        tracker.onTick(nowMs = 12_000L)
        assertEquals(0.0f, tracker.state.currentSpeedMps, 1e-4f)
    }

    @Test
    fun `gap over 10s adds straight-line segment only when implied speed is below 60 mps`() {
        val tracker = TripTracker(maxAccuracyMeters = 25f)
        tracker.start(nowMs = 0L)

        val baseLat = 37.7749
        val baseLon = -122.4194

        // Anchor fix at t = 1s
        tracker.onFix(
            lat = baseLat,
            lon = baseLon,
            accuracyMeters = 5f,
            speedMps = 1.5f,
            speedAccuracyMps = 0.3f,
            timeMillis = 1_000L,
        )

        // 20s gap (> 10s) with 100 m movement -> implied speed = 5 m/s (< 60 m/s) -> added!
        val lat100m = baseLat + (100.0 / metersPerDegLat)
        tracker.onFix(
            lat = lat100m,
            lon = baseLon,
            accuracyMeters = 5f,
            speedMps = null,
            speedAccuracyMps = null,
            timeMillis = 21_000L,
        )
        assertTrue(tracker.state.distanceMeters in 95.0..105.0)

        // Another 15s gap (> 10s) with 1,500 m movement -> implied speed = 100 m/s (>= 60 m/s) -> rejected!
        val latTeleport = lat100m + (1_500.0 / metersPerDegLat)
        tracker.onFix(
            lat = latTeleport,
            lon = baseLon,
            accuracyMeters = 5f,
            speedMps = null,
            speedAccuracyMps = null,
            timeMillis = 36_000L,
        )
        assertTrue(
            "Teleport segment >= 60 m/s must be ignored",
            tracker.state.distanceMeters in 95.0..105.0,
        )
    }
}
