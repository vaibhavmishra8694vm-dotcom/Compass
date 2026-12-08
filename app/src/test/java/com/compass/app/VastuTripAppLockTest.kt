package com.compass.app

import com.compass.app.utils.AppLockPolicy
import com.compass.app.utils.TripFix
import com.compass.app.utils.TripState
import com.compass.app.utils.TripTracker
import com.compass.app.utils.VastuUtils
import com.compass.app.utils.VastuZone
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VastuTripAppLockTest {

    // ---- Vastu Zone Selection Tests ----

    @Test
    fun `vastu zone maps all 8 cardinal and intercardinal centers`() {
        assertEquals(VastuZone.NORTH, VastuUtils.zoneForHeading(0f))
        assertEquals(VastuZone.NORTHEAST, VastuUtils.zoneForHeading(45f))
        assertEquals(VastuZone.EAST, VastuUtils.zoneForHeading(90f))
        assertEquals(VastuZone.SOUTHEAST, VastuUtils.zoneForHeading(135f))
        assertEquals(VastuZone.SOUTH, VastuUtils.zoneForHeading(180f))
        assertEquals(VastuZone.SOUTHWEST, VastuUtils.zoneForHeading(225f))
        assertEquals(VastuZone.WEST, VastuUtils.zoneForHeading(270f))
        assertEquals(VastuZone.NORTHWEST, VastuUtils.zoneForHeading(315f))
    }

    @Test
    fun `vastu zone respects exact 45-degree sector boundaries`() {
        assertEquals(VastuZone.NORTH, VastuUtils.zoneForHeading(22.49f))
        assertEquals(VastuZone.NORTHEAST, VastuUtils.zoneForHeading(22.5f))

        assertEquals(VastuZone.NORTHEAST, VastuUtils.zoneForHeading(67.49f))
        assertEquals(VastuZone.EAST, VastuUtils.zoneForHeading(67.5f))

        assertEquals(VastuZone.EAST, VastuUtils.zoneForHeading(112.49f))
        assertEquals(VastuZone.SOUTHEAST, VastuUtils.zoneForHeading(112.5f))

        assertEquals(VastuZone.SOUTHEAST, VastuUtils.zoneForHeading(157.49f))
        assertEquals(VastuZone.SOUTH, VastuUtils.zoneForHeading(157.5f))

        assertEquals(VastuZone.SOUTH, VastuUtils.zoneForHeading(202.49f))
        assertEquals(VastuZone.SOUTHWEST, VastuUtils.zoneForHeading(202.5f))

        assertEquals(VastuZone.SOUTHWEST, VastuUtils.zoneForHeading(247.49f))
        assertEquals(VastuZone.WEST, VastuUtils.zoneForHeading(247.5f))

        assertEquals(VastuZone.WEST, VastuUtils.zoneForHeading(292.49f))
        assertEquals(VastuZone.NORTHWEST, VastuUtils.zoneForHeading(292.5f))

        assertEquals(VastuZone.NORTHWEST, VastuUtils.zoneForHeading(337.49f))
        assertEquals(VastuZone.NORTH, VastuUtils.zoneForHeading(337.5f))
    }

    @Test
    fun `vastu zone handles negative and wraparound headings`() {
        assertEquals(VastuZone.NORTH, VastuUtils.zoneForHeading(-20f))
        assertEquals(VastuZone.NORTHWEST, VastuUtils.zoneForHeading(-25f))
        assertEquals(VastuZone.NORTHEAST, VastuUtils.zoneForHeading(405f))
        assertEquals(VastuZone.NORTH, VastuUtils.zoneForHeading(720f))
        assertEquals(337.5f, VastuUtils.sectorStartDegrees(VastuZone.NORTH), 0.001f)
        assertEquals(22.5f, VastuUtils.sectorStartDegrees(VastuZone.NORTHEAST), 0.001f)
    }

    // ---- Trip Tracker Tests ----

    @Test
    fun `trip ignores fixes with missing or poor accuracy over default 25m`() {
        var state = TripTracker.start(TripState(), nowMs = 1_000L)

        // First good fix anchors trip
        state = TripTracker.onLocationUpdate(
            state,
            TripFix(latitude = 28.6139, longitude = 77.2090, accuracyMeters = 10f, timestampMillis = 1_000L),
        )
        assertEquals(0.0, state.distanceMeters, 1e-6)

        // Null accuracy rejected
        state = TripTracker.onLocationUpdate(
            state,
            TripFix(latitude = 28.6149, longitude = 77.2090, accuracyMeters = null, timestampMillis = 5_000L),
        )
        assertEquals(0.0, state.distanceMeters, 1e-6)

        // > 25 m accuracy rejected by default
        state = TripTracker.onLocationUpdate(
            state,
            TripFix(latitude = 28.6149, longitude = 77.2090, accuracyMeters = 25.5f, timestampMillis = 6_000L),
        )
        assertEquals(0.0, state.distanceMeters, 1e-6)
        assertEquals(25.5f, state.lastRejectedAccuracyMeters)

        // <= 25 m accuracy accepted (~111 m north)
        state = TripTracker.onLocationUpdate(
            state,
            TripFix(latitude = 28.6149, longitude = 77.2090, accuracyMeters = 25f, speedMetersPerSecond = 5f, timestampMillis = 26_000L),
        )
        assertTrue(state.distanceMeters in 105.0..118.0)
        assertEquals(5f, state.currentSpeedMps, 0.001f)
        assertEquals(5f, state.maxSpeedMps, 0.001f)
        assertNull(state.lastRejectedAccuracyMeters)
    }

    @Test
    fun `trip filters tiny stationary jitter and preserves anchor`() {
        var state = TripTracker.start(TripState(), nowMs = 0L)
        state = TripTracker.onLocationUpdate(
            state,
            TripFix(latitude = 37.77490, longitude = -122.41940, accuracyMeters = 5f, timestampMillis = 1_000L),
        )

        // ~1.1 m drift (less than 3.0 m threshold) should be ignored and speed zeroed
        state = TripTracker.onLocationUpdate(
            state,
            TripFix(latitude = 37.77491, longitude = -122.41940, accuracyMeters = 5f, speedMetersPerSecond = 0.2f, timestampMillis = 2_000L),
        )
        assertEquals(0.0, state.distanceMeters, 1e-6)
        assertEquals(0f, state.currentSpeedMps, 0.001f)

        // Larger 50 m move from original anchor accumulates properly
        state = TripTracker.onLocationUpdate(
            state,
            TripFix(latitude = 37.77535, longitude = -122.41940, accuracyMeters = 5f, timestampMillis = 12_000L),
        )
        assertTrue(state.distanceMeters in 45.0..55.0)
        assertTrue(state.currentSpeedMps > 3f)
        assertEquals(state.currentSpeedMps, state.maxSpeedMps, 0.001f)
    }

    @Test
    fun `trip pause stops elapsed timer and reset clears all counters`() {
        var state = TripTracker.start(TripState(), nowMs = 10_000L)
        state = TripTracker.onLocationUpdate(
            state,
            TripFix(latitude = 0.0, longitude = 0.0, accuracyMeters = 5f, speedMetersPerSecond = 4f, timestampMillis = 10_000L),
        )
        state = TripTracker.onLocationUpdate(
            state,
            TripFix(latitude = 0.001, longitude = 0.0, accuracyMeters = 5f, speedMetersPerSecond = 6f, timestampMillis = 28_000L),
        )

        state = TripTracker.pause(state, nowMs = 30_000L)
        assertFalse(state.isRunning)
        assertTrue(state.isPaused)
        assertEquals(0f, state.currentSpeedMps, 0.001f)
        assertEquals(20_000L, TripTracker.elapsedMillis(state, nowMs = 99_000L))

        // Ignored while paused
        val pausedDist = state.distanceMeters
        state = TripTracker.onLocationUpdate(
            state,
            TripFix(latitude = 0.01, longitude = 0.0, accuracyMeters = 5f, speedMetersPerSecond = 8f, timestampMillis = 40_000L),
        )
        assertEquals(pausedDist, state.distanceMeters, 1e-6)

        // Reset zeroes everything
        val reset = TripTracker.reset()
        assertFalse(reset.hasStarted)
        assertEquals(0.0, reset.distanceMeters, 1e-6)
        assertEquals(0f, reset.maxSpeedMps, 0.001f)
        assertEquals(0L, TripTracker.elapsedMillis(reset, nowMs = 100_000L))
    }

    // ---- App Lock Timeout Tests ----

    @Test
    fun `app lock enforces cold start and strictly greater than 30s background timeout`() {
        assertFalse(AppLockPolicy.shouldLockOnColdStart(appLockEnabled = false))
        assertTrue(AppLockPolicy.shouldLockOnColdStart(appLockEnabled = true))

        // Disabled -> never locks
        assertFalse(
            AppLockPolicy.shouldLockAfterBackground(
                appLockEnabled = false,
                backgroundedAtElapsedMs = 1_000L,
                resumedAtElapsedMs = 100_000L,
            ),
        )

        // Null background timestamp -> does not lock
        assertFalse(
            AppLockPolicy.shouldLockAfterBackground(
                appLockEnabled = true,
                backgroundedAtElapsedMs = null,
                resumedAtElapsedMs = 100_000L,
            ),
        )

        // Exactly 30,000 ms -> remains unlocked
        assertFalse(
            AppLockPolicy.shouldLockAfterBackground(
                appLockEnabled = true,
                backgroundedAtElapsedMs = 10_000L,
                resumedAtElapsedMs = 40_000L,
            ),
        )

        // 30,001 ms -> locks
        assertTrue(
            AppLockPolicy.shouldLockAfterBackground(
                appLockEnabled = true,
                backgroundedAtElapsedMs = 10_000L,
                resumedAtElapsedMs = 40_001L,
            ),
        )

        // Gate check
        assertFalse(AppLockPolicy.isLocked(appLockEnabled = false, isUnlocked = false))
        assertTrue(AppLockPolicy.isLocked(appLockEnabled = true, isUnlocked = false))
        assertFalse(AppLockPolicy.isLocked(appLockEnabled = true, isUnlocked = true))
    }
}
