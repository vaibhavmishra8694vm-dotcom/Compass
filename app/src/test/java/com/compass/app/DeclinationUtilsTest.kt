package com.compass.app

import com.compass.app.utils.DeclinationTracker
import com.compass.app.utils.DeclinationUtils
import org.junit.Assert.assertEquals
import org.junit.Test

class DeclinationUtilsTest {

    @Test
    fun formatDeclination_formatsEastAndWestCorrectly() {
        assertEquals("+3.2° E", DeclinationUtils.formatDeclination(3.24f))
        assertEquals("-11.4° W", DeclinationUtils.formatDeclination(-11.41f))
        assertEquals("+0.0°", DeclinationUtils.formatDeclination(0.0f))
    }

    @Test
    fun declinationTracker_cachesUntilSignificantMoveOrOneHour() {
        var calls = 0
        val tracker = DeclinationTracker { lat, _, _, _ ->
            calls++
            lat.toFloat()
        }

        val t0 = 1_000_000L
        val first = tracker.getOrUpdate(37.4220, -122.0841, 10.0, t0)
        assertEquals(1, calls)
        assertEquals(37.4220f, first, 0.001f)

        // Small move (< 0.1°) and short time (< 1 hour) should reuse cached value
        val second = tracker.getOrUpdate(37.4500, -122.1000, 15.0, t0 + 60_000L)
        assertEquals(1, calls)
        assertEquals(first, second, 0.001f)

        // Move > 0.1° triggers recompute
        val third = tracker.getOrUpdate(37.6000, -122.1000, 15.0, t0 + 120_000L)
        assertEquals(2, calls)
        assertEquals(37.6000f, third, 0.001f)

        // 1 hour elapsed triggers recompute even without moving
        val fourth = tracker.getOrUpdate(
            37.6000,
            -122.1000,
            15.0,
            t0 + 120_000L + DeclinationTracker.RECOMPUTE_INTERVAL_MS,
        )
        assertEquals(3, calls)
        assertEquals(37.6000f, fourth, 0.001f)
    }
}
