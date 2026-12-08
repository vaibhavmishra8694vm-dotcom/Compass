package com.compass.app

import com.compass.app.utils.BacktrackGuide
import com.compass.app.utils.BacktrackPoint
import com.compass.app.utils.BacktrackRecorder
import com.compass.app.utils.BacktrackReturnMode
import com.compass.app.utils.GeoUtils
import kotlin.math.cos
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BacktrackEngineTest {

    // Helper: advance northward from (lat, lon) by deltaMeters
    private fun stepNorth(lat: Double, lon: Double, deltaMeters: Double): Pair<Double, Double> {
        val dLat = deltaMeters / 111_320.0
        return (lat + dLat) to lon
    }

    // Helper: advance eastward from (lat, lon) by deltaMeters
    private fun stepEast(lat: Double, lon: Double, deltaMeters: Double): Pair<Double, Double> {
        val dLon = deltaMeters / (111_320.0 * cos(Math.toRadians(lat)))
        return lat to (lon + dLon)
    }

    @Test
    fun `recorder saves first good fix immediately and ignores poor accuracy, jitter, and stale timestamps`() {
        val recorder = BacktrackRecorder(spacingMeters = 25f, minAccuracyMeters = 30f)
        val baseLat = 37.7749
        val baseLon = -122.4194

        // Bad accuracy (>= 30m) is ignored even for first fix
        assertFalse(recorder.recordFix(baseLat, baseLon, accuracyMeters = 35f, timestampMillis = 1_000L))
        assertEquals(0, recorder.pointCount)

        // First good fix is always saved as start point
        assertTrue(recorder.recordFix(baseLat, baseLon, accuracyMeters = 8f, timestampMillis = 2_000L))
        assertEquals(1, recorder.pointCount)
        assertEquals(0.0, recorder.distanceMeters, 0.001)

        // Stale or out-of-order timestamp is rejected
        assertFalse(recorder.recordFix(baseLat, baseLon, accuracyMeters = 5f, timestampMillis = 1_500L))
        assertFalse(recorder.recordFix(baseLat, baseLon, accuracyMeters = 5f, timestampMillis = 2_000L))

        // GPS jitter within 25 m does not add a breadcrumb
        val (jitterLat, jitterLon) = stepNorth(baseLat, baseLon, 10.0)
        assertFalse(recorder.recordFix(jitterLat, jitterLon, accuracyMeters = 6f, timestampMillis = 3_000L))
        assertEquals(1, recorder.pointCount)

        // Movement >= 25 m from last saved adds a new breadcrumb
        val (farLat, farLon) = stepNorth(baseLat, baseLon, 28.0)
        assertTrue(recorder.recordFix(farLat, farLon, accuracyMeters = 7f, timestampMillis = 4_000L))
        assertEquals(2, recorder.pointCount)
        assertTrue(recorder.distanceMeters in 27.0..29.0)
    }

    @Test
    fun `recorder saves expected breadcrumbs over 500 m walk with noise`() {
        val recorder = BacktrackRecorder(spacingMeters = 25f, minAccuracyMeters = 30f)
        val baseLat = 40.0
        val baseLon = -105.0
        var t = 10_000L

        // Simulated 500 m north walk at 1 m/s (501 fixes) with alternating east/west noise <= 4 m
        for (step in 0..500) {
            val (nLat, nLon) = stepNorth(baseLat, baseLon, step.toDouble())
            val lateralNoise = when (step % 4) {
                1 -> 4.0
                3 -> -4.0
                else -> 0.0
            }
            val (lat, lon) = stepEast(nLat, nLon, lateralNoise)
            recorder.recordFix(lat, lon, accuracyMeters = 8f, timestampMillis = t)
            t += 1_000L
        }

        // Expect roughly 500 / 25 = 20 segments (~21 points including start)
        assertTrue("Expected 18..22 points, got ${recorder.pointCount}", recorder.pointCount in 18..22)
        assertTrue("Expected ~500 m distance, got ${recorder.distanceMeters}", recorder.distanceMeters in 480.0..540.0)
    }

    @Test
    fun `recorder enforces 5000 point cap`() {
        val recorder = BacktrackRecorder(spacingMeters = 10f, minAccuracyMeters = 30f)
        val lat0 = 10.0
        val lon0 = 10.0
        var lat = lat0
        var t = 1_000L

        for (i in 0..5_050) {
            val next = stepNorth(lat, lon0, 15.0)
            lat = next.first
            recorder.recordFix(lat, next.second, accuracyMeters = 5f, timestampMillis = t)
            t += 1_000L
        }

        assertEquals(BacktrackRecorder.MAX_POINTS, recorder.pointCount)
    }

    @Test
    fun `guide same path traverses in reverse order and skips ahead when closer to later return point`() {
        val lat0 = 37.0
        val lon0 = -122.0
        // Build 6 breadcrumbs spaced 30 m apart going north: 0 (start), 1 (30m), 2 (60m), 3 (90m), 4 (120m), 5 (150m)
        val crumbs = (0..5).map { idx ->
            val (lat, lon) = stepNorth(lat0, lon0, idx * 30.0)
            BacktrackPoint(lat, lon, accuracyMeters = 5f, timestampMillis = 1_000L + idx * 1_000L)
        }

        // Start at end (index 5)
        val initialIdx = BacktrackGuide.initialTargetIndex(crumbs, BacktrackReturnMode.SAME_PATH)
        assertEquals(5, initialIdx)

        // When user reaches within 12 m of index 5, guide advances sequentially to index 4
        val g1 = BacktrackGuide.computeGuidance(
            currentLatitude = crumbs[5].latitude,
            currentLongitude = crumbs[5].longitude,
            currentAccuracyMeters = 5f,
            breadcrumbs = crumbs,
            currentTargetIndex = 5,
            returnMode = BacktrackReturnMode.SAME_PATH,
        )
        assertNotNull(g1)
        assertEquals(4, g1!!.targetIndex)
        assertTrue(g1.advancedFromPreviousTarget)
        assertFalse(g1.hasArrived)

        // Now user walks partway down and is right next to index 2 (skipping 4 and 3 via 3-point lookahead)
        val (nearIdx2Lat, nearIdx2Lon) = stepNorth(crumbs[2].latitude, crumbs[2].longitude, 4.0)
        val g2 = BacktrackGuide.computeGuidance(
            currentLatitude = nearIdx2Lat,
            currentLongitude = nearIdx2Lon,
            currentAccuracyMeters = 5f,
            breadcrumbs = crumbs,
            currentTargetIndex = 4,
            returnMode = BacktrackReturnMode.SAME_PATH,
        )
        assertNotNull(g2)
        // Within 12 m of index 2 -> lands past index 2 and targets index 1
        assertTrue(g2!!.targetIndex <= 2)
        assertTrue(g2.advancedFromPreviousTarget)

        // Within 15 m of start -> hasArrived = true
        val (nearStartLat, nearStartLon) = stepNorth(crumbs[0].latitude, crumbs[0].longitude, 10.0)
        val gArrived = BacktrackGuide.computeGuidance(
            currentLatitude = nearStartLat,
            currentLongitude = nearStartLon,
            currentAccuracyMeters = 5f,
            breadcrumbs = crumbs,
            currentTargetIndex = 1,
            returnMode = BacktrackReturnMode.SAME_PATH,
        )
        assertNotNull(gArrived)
        assertTrue(gArrived!!.hasArrived)
        assertEquals(0, gArrived.targetIndex)
        assertEquals(0, gArrived.pointsRemaining)
    }

    @Test
    fun `guide straight to start always targets index 0 and checks arrival`() {
        val lat0 = 37.0
        val lon0 = -122.0
        val crumbs = listOf(
            BacktrackPoint(lat0, lon0, 5f, 1_000L),
            BacktrackPoint(stepNorth(lat0, lon0, 50.0).first, lon0, 5f, 2_000L),
            BacktrackPoint(stepNorth(lat0, lon0, 100.0).first, lon0, 5f, 3_000L),
        )

        val guidance = BacktrackGuide.computeGuidance(
            currentLatitude = crumbs[2].latitude,
            currentLongitude = crumbs[2].longitude,
            currentAccuracyMeters = 6f,
            breadcrumbs = crumbs,
            currentTargetIndex = 2,
            returnMode = BacktrackReturnMode.STRAIGHT_TO_START,
        )
        assertNotNull(guidance)
        assertEquals(0, guidance!!.targetIndex)
        assertFalse(guidance.hasArrived)
        // Due south (~180 deg) back to start
        assertEquals(180.0, guidance.bearingDegrees, 1.0)
        assertEquals(GeoUtils.distanceMeters(crumbs[2].latitude, crumbs[2].longitude, lat0, lon0), guidance.distanceToTargetMeters, 0.5)
    }

    @Test
    fun `guide returns null for empty list or invalid coordinates and handles 359-0 wraparound`() {
        assertNull(
            BacktrackGuide.computeGuidance(37.0, -122.0, 5f, emptyList(), 0, BacktrackReturnMode.SAME_PATH)
        )
        assertNull(
            BacktrackGuide.computeGuidance(Double.NaN, -122.0, 5f, listOf(BacktrackPoint(37.0, -122.0, 5f, 1_000L)), 0, BacktrackReturnMode.SAME_PATH)
        )

        assertTrue(BacktrackGuide.isFacingTarget(headingDegrees = 359f, targetBearingDegrees = 1.0, toleranceDegrees = 3f))
        assertTrue(BacktrackGuide.isFacingTarget(headingDegrees = 1f, targetBearingDegrees = 359.0, toleranceDegrees = 3f))
        assertFalse(BacktrackGuide.isFacingTarget(headingDegrees = 350f, targetBearingDegrees = 0.0, toleranceDegrees = 3f))
    }
}
