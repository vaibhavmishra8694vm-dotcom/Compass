package com.example

import com.example.utils.MagneticSample
import com.example.utils.MetalDetectorEngine
import com.example.utils.MetalDetectorSensitivity
import com.example.utils.computeMetalBeepParameters
import kotlin.math.ln
import kotlin.math.roundToInt
import kotlin.math.sin
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MetalDetectorEngineTest {

    @Test
    fun `baseline calibration averages last 1_5 seconds and zeroes delta`() {
        val engine = MetalDetectorEngine(sensitivity = MetalDetectorSensitivity.MEDIUM)
        var t = 1_000L
        for (i in 0..75) {
            val z = 44f + (i / 75f) * 2f
            engine.processSample(MagneticSample(0f, 0f, z, t))
            t += 20L
        }

        for (i in 0..75) {
            val z = if (i % 2 == 0) 49.5f else 50.5f
            engine.processSample(MagneticSample(0f, 0f, z, t))
            t += 20L
        }

        engine.calibrateHere()
        val afterCal = engine.processSample(MagneticSample(0f, 0f, 50f, t))
        assertNotNull(afterCal)
        assertTrue(afterCal!!.isBaselineCalibrated)
        assertEquals(50f, afterCal.baselineUt, 0.25f)
        assertEquals(0f, afterCal.deltaUt, 0.001f)
        assertEquals(0, afterCal.signalLevel)
    }

    @Test
    fun `delta calculation and individual axis deltas reflect field change`() {
        val engine = MetalDetectorEngine(sensitivity = MetalDetectorSensitivity.MEDIUM)
        var t = 1_000L
        repeat(80) {
            engine.processSample(MagneticSample(30f, 0f, 40f, t))
            t += 20L
        }
        engine.calibrateHere()

        // Magnitude = sqrt(36^2 + 4^2 + 48^2) = sqrt(3616) ~ 60.133 uT -> delta ~10.133 uT
        var reading = engine.processSample(MagneticSample(36f, 4f, 48f, t))!!
        repeat(5) {
            t += 20L
            reading = engine.processSample(MagneticSample(36f, 4f, 48f, t))!!
        }

        assertEquals(60.133f, reading.magnitudeUt, 0.05f)
        assertEquals(50f, reading.baselineUt, 0.05f)
        assertEquals(10.133f, reading.deltaUt, 0.05f)
        assertEquals(6f, reading.deltaXUt, 0.05f)
        assertEquals(4f, reading.deltaYUt, 0.05f)
        assertEquals(8f, reading.deltaZUt, 0.05f)
    }

    @Test
    fun `noise floor suppresses tiny fluctuations below 1_5 uT to zero`() {
        val engine = MetalDetectorEngine(sensitivity = MetalDetectorSensitivity.HIGH)
        var t = 1_000L
        repeat(80) {
            engine.processSample(MagneticSample(0f, 0f, 45f, t))
            t += 20L
        }
        engine.calibrateHere()

        val smallJitter = engine.processSample(MagneticSample(0f, 0f, 46.2f, t))
        assertNotNull(smallJitter)
        assertEquals(0f, smallJitter!!.deltaUt, 0.001f)
        assertEquals(0f, smallJitter.smoothedDeltaUt, 0.001f)
        assertEquals(0, smallJitter.signalLevel)

        // Above 1.5 uT noise floor produces non-zero signal after median/smoothing settle
        var realChange = smallJitter
        repeat(6) {
            t += 20L
            realChange = engine.processSample(MagneticSample(0f, 0f, 47.5f, t))!!
        }
        assertTrue(realChange.deltaUt >= 2.0f)
        assertTrue(realChange.signalLevel > 0)
    }

    @Test
    fun `median filter rejects single-sample hardware spike`() {
        val engine = MetalDetectorEngine(sensitivity = MetalDetectorSensitivity.MEDIUM)
        var t = 1_000L
        repeat(80) {
            engine.processSample(MagneticSample(0f, 0f, 45f, t))
            t += 20L
        }
        engine.calibrateHere()

        // Single huge spike (120 uT) followed by normal samples (45 uT):
        // With a 5-sample median filter, 45 uT stays the median once normal samples follow.
        engine.processSample(MagneticSample(0f, 0f, 120f, t))
        var afterNormal = engine.processSample(MagneticSample(0f, 0f, 45f, t + 20L))!!
        repeat(4) { idx ->
            afterNormal = engine.processSample(MagneticSample(0f, 0f, 45f, t + 40L + idx * 20L))!!
        }
        assertEquals(45f, afterNormal.magnitudeUt, 0.01f)
        assertEquals(0f, afterNormal.deltaUt, 0.01f)
    }

    @Test
    fun `fast attack rises significantly faster than slow release falls`() {
        val engine = MetalDetectorEngine(sensitivity = MetalDetectorSensitivity.LOW)
        var t = 1_000L
        repeat(80) {
            engine.processSample(MagneticSample(0f, 0f, 45f, t))
            t += 20L
        }
        engine.calibrateHere()

        // Attack phase: jump +20 uT and measure after 10 samples (including 5-sample median fill)
        var lastAttack = engine.processSample(MagneticSample(0f, 0f, 65f, t))!!
        repeat(9) {
            t += 20L
            lastAttack = engine.processSample(MagneticSample(0f, 0f, 65f, t))!!
        }
        val riseOver200ms = lastAttack.smoothedDeltaUt

        // Let signal settle near 20 uT
        repeat(25) {
            t += 20L
            lastAttack = engine.processSample(MagneticSample(0f, 0f, 65f, t))!!
        }
        val settledHigh = lastAttack.smoothedDeltaUt

        // Release phase: return to baseline (45 uT) and measure drop over 5 samples (100 ms)
        var lastRelease = lastAttack
        repeat(5) {
            t += 20L
            lastRelease = engine.processSample(MagneticSample(0f, 0f, 45f, t))!!
        }
        val dropOver100ms = settledHigh - lastRelease.smoothedDeltaUt

        assertTrue("Expected fast attack rise > 15 uT, got $riseOver200ms", riseOver200ms > 15.0f)
        assertTrue("Expected slow release drop < 7 uT, got $dropOver100ms", dropOver100ms < 7.0f)
        assertTrue(riseOver200ms > dropOver100ms * 2.0f)
    }

    @Test
    fun `slow baseline drift adapts while quiet but holds steady during strong signal`() {
        val engine = MetalDetectorEngine(sensitivity = MetalDetectorSensitivity.MEDIUM)
        var t = 1_000L
        repeat(80) {
            engine.processSample(MagneticSample(0f, 0f, 45f, t))
            t += 20L
        }
        engine.calibrateHere()

        // Tiny quiet drift (+1.0 uT, within 1.5 uT quiet threshold) over 30 seconds
        var reading = engine.processSample(MagneticSample(0f, 0f, 46.0f, t))!!
        repeat(300) {
            t += 100L
            reading = engine.processSample(MagneticSample(0f, 0f, 46.0f, t))!!
        }
        assertTrue("Baseline should adapt toward 46.0, got ${reading.baselineUt}", reading.baselineUt > 45.5f)

        val baselineBeforeMetal = reading.baselineUt
        // Strong metal (+25 uT) for 10 seconds -> baseline must NOT drift upward
        repeat(100) {
            t += 100L
            reading = engine.processSample(MagneticSample(0f, 0f, baselineBeforeMetal + 25f, t))!!
        }
        assertEquals(baselineBeforeMetal, reading.baselineUt, 0.01f)
    }

    @Test
    fun `sensitivity presets and logarithmic scale map full-scale delta to 100 and rank HIGH over MEDIUM over LOW`() {
        fun settledLevelFor(sensitivity: MetalDetectorSensitivity, deltaUt: Float): Int {
            val engine = MetalDetectorEngine(sensitivity = sensitivity)
            var t = 1_000L
            repeat(80) {
                engine.processSample(MagneticSample(0f, 0f, 45f, t))
                t += 20L
            }
            engine.calibrateHere()
            var last = engine.processSample(MagneticSample(0f, 0f, 45f + deltaUt, t))!!
            repeat(30) {
                t += 20L
                last = engine.processSample(MagneticSample(0f, 0f, 45f + deltaUt, t))!!
            }
            return last.signalLevel
        }

        // Full-scale delta maps to 100 for each preset
        assertEquals(100, settledLevelFor(MetalDetectorSensitivity.HIGH, 25f))
        assertEquals(100, settledLevelFor(MetalDetectorSensitivity.MEDIUM, 60f))
        assertEquals(100, settledLevelFor(MetalDetectorSensitivity.LOW, 150f))

        // At +15 uT delta, HIGH > MEDIUM > LOW and matches log curve
        val high15 = settledLevelFor(MetalDetectorSensitivity.HIGH, 15f)
        val med15 = settledLevelFor(MetalDetectorSensitivity.MEDIUM, 15f)
        val low15 = settledLevelFor(MetalDetectorSensitivity.LOW, 15f)
        assertTrue(high15 > med15 && med15 > low15)

        val expectedMed15 = ((ln(1.0 + 15.0) / ln(1.0 + 60.0)) * 100.0).roundToInt().coerceIn(1, 100)
        assertEquals(expectedMed15, med15)
    }

    @Test
    fun `high rotation speed sets isRotatingTooFast and suppresses false spikes and peak hold`() {
        val engine = MetalDetectorEngine(sensitivity = MetalDetectorSensitivity.MEDIUM)
        var t = 1_000L
        repeat(80) {
            engine.processSample(MagneticSample(0f, 0f, 45f, t, angularSpeedRadPerSec = 0f))
            t += 20L
        }
        engine.calibrateHere()

        // Fast rotation (> 0.6 rad/s) with sudden magnetic spike (+40 uT)
        val fastRotReading = engine.processSample(
            MagneticSample(0f, 0f, 85f, t, angularSpeedRadPerSec = 1.5f),
        )
        assertNotNull(fastRotReading)
        assertTrue(fastRotReading!!.isRotatingTooFast)
        assertEquals(0f, fastRotReading.deltaUt, 0.001f)
        assertEquals(0, fastRotReading.signalLevel)
        assertEquals(0f, fastRotReading.peakHoldDeltaUt, 0.001f)
    }

    @Test
    fun `peak hold keeps highest delta for 3 seconds then expires`() {
        val engine = MetalDetectorEngine(sensitivity = MetalDetectorSensitivity.MEDIUM)
        var t = 1_000L
        repeat(80) {
            engine.processSample(MagneticSample(0f, 0f, 45f, t))
            t += 20L
        }
        engine.calibrateHere()

        val spikeTime = t
        val spikeReading = engine.processSample(MagneticSample(0f, 0f, 65f, spikeTime))!!
        assertEquals(20f, spikeReading.peakHoldDeltaUt, 0.2f)

        var duringHold = spikeReading
        for (elapsed in 100L..2_500L step 100L) {
            duringHold = engine.processSample(MagneticSample(0f, 0f, 45f, spikeTime + elapsed))!!
        }
        assertEquals(20f, duringHold.peakHoldDeltaUt, 0.2f)

        var afterExpiry = duringHold
        for (elapsed in 2_600L..4_200L step 100L) {
            afterExpiry = engine.processSample(MagneticSample(0f, 0f, 45f, spikeTime + elapsed))!!
        }
        assertTrue("Peak hold should expire after 3s, got ${afterExpiry.peakHoldDeltaUt}", afterExpiry.peakHoldDeltaUt < 0.5f)
    }

    @Test
    fun `ac wire fluctuation hint triggers on rapid oscillation around baseline and stays false for steady metal`() {
        val engine = MetalDetectorEngine(sensitivity = MetalDetectorSensitivity.MEDIUM)
        var t = 1_000L
        repeat(80) {
            engine.processSample(MagneticSample(0f, 0f, 45f, t))
            t += 20L
        }
        engine.calibrateHere()

        var steadyReading = engine.processSample(MagneticSample(0f, 0f, 60f, t))!!
        repeat(45) {
            t += 20L
            steadyReading = engine.processSample(MagneticSample(0f, 0f, 60f, t))!!
        }
        assertFalse(steadyReading.isFluctuatingAcHint)

        engine.reset()
        repeat(80) {
            engine.processSample(MagneticSample(0f, 0f, 45f, t))
            t += 20L
        }
        engine.calibrateHere()

        var acReading = engine.processSample(MagneticSample(0f, 0f, 45f, t))!!
        for (i in 1..40) {
            t += 20L
            val osc = (5.0 * sin(i * 1.1)).toFloat()
            acReading = engine.processSample(MagneticSample(0f, 0f, 45f + osc, t))!!
        }
        assertTrue("Expected fluctuating AC wire hint to activate", acReading.isFluctuatingAcHint)
    }

    @Test
    fun `beep mapping is silent at zero, strictly monotonic with signal strength, and continuous near max`() {
        val silent = computeMetalBeepParameters(0)
        assertFalse(silent.shouldSound)
        assertFalse(silent.isContinuous)

        var prev = computeMetalBeepParameters(1)
        assertTrue(prev.shouldSound)
        assertFalse(prev.isContinuous)
        assertTrue(prev.intervalMillis > 700L)
        assertTrue(prev.pitchHz > 400f)

        for (level in 2..100) {
            val current = computeMetalBeepParameters(level)
            assertTrue("Level $level should sound", current.shouldSound)
            assertTrue(
                "Pitch must strictly increase: level $level (${current.pitchHz}) <= prev (${prev.pitchHz})",
                current.pitchHz > prev.pitchHz,
            )
            if (!current.isContinuous) {
                assertTrue(
                    "Interval must decrease as level rises: level $level (${current.intervalMillis}) > prev (${prev.intervalMillis})",
                    current.intervalMillis <= prev.intervalMillis,
                )
            } else {
                assertEquals(0L, current.intervalMillis)
            }
            prev = current
        }

        val maxParams = computeMetalBeepParameters(100)
        assertTrue(maxParams.shouldSound)
        assertTrue(maxParams.isContinuous)
        assertEquals(0L, maxParams.intervalMillis)
        assertTrue(maxParams.pitchHz > 1_500f)
    }
}
