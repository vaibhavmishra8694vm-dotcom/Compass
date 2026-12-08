package com.compass.app

import com.compass.app.utils.QiblaUtils
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class QiblaUtilsTest {

    @Test
    fun qiblaBearing_matchesKnownCitiesWithinOneDegree() {
        // New Delhi (28.6139, 77.2090) -> ~266.6°
        assertEquals(266.6, QiblaUtils.qiblaBearing(28.6139, 77.2090), 1.0)

        // London (51.5074, -0.1278) -> ~119.0°
        assertEquals(119.0, QiblaUtils.qiblaBearing(51.5074, -0.1278), 1.0)

        // New York (40.7128, -74.0060) -> ~58.5°
        assertEquals(58.5, QiblaUtils.qiblaBearing(40.7128, -74.0060), 1.0)

        // Jakarta (-6.2088, 106.8456) -> ~295.1°
        assertEquals(295.1, QiblaUtils.qiblaBearing(-6.2088, 106.8456), 1.0)
    }

    @Test
    fun distanceToKaabaKm_computesAccurateHaversineDistance() {
        // New Delhi to Kaaba is roughly 3,820 km; London to Kaaba is roughly 4,804 km
        val delhiDist = QiblaUtils.distanceToKaabaKm(28.6139, 77.2090)
        assertEquals(3820.0, delhiDist, 50.0)

        val londonDist = QiblaUtils.distanceToKaabaKm(51.5074, -0.1278)
        assertEquals(4804.0, londonDist, 50.0)

        // Zero distance at the Kaaba coordinates themselves
        assertEquals(0.0, QiblaUtils.distanceToKaabaKm(QiblaUtils.KAABA_LATITUDE, QiblaUtils.KAABA_LONGITUDE), 0.01)
    }

    @Test
    fun isFacingQibla_handlesWraparoundTolerance() {
        assertTrue(QiblaUtils.isFacingQibla(359f, 1.0, toleranceDegrees = 3f))
        assertTrue(QiblaUtils.isFacingQibla(2f, 359.5, toleranceDegrees = 3f))
        assertFalse(QiblaUtils.isFacingQibla(10f, 1.0, toleranceDegrees = 3f))
    }
}
