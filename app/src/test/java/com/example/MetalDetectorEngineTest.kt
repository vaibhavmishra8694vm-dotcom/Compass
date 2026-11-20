package com.example

import com.example.utils.MagneticSample
import com.example.utils.MetalDetectorEngine
import com.example.utils.MetalDetectorSensitivity
import com.example.utils.computeMetalBeepParameters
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

        // Feed 1.5s of samples whose magnitude rises gently from 44..46 uT (mean = 45 uT)
        var t = 1_000L
        for (i in 0..75) {
            val z = 44f + (i / 75f) * 2f
            engine.processSample(MagneticSample(0f, 0f, z, t))
            t += 20L
        }

        // Now feed samples around 50 uT for 1.5s, then tap "Calibrate here"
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

        // Calibrate cleanly at (30, 0, 40) -> magnitude = 50 uT
        var t = 1_000L
        repeat(80) {
            engine.processSample(MagneticSample(30f, 0f, 40f, t))
            t += 20L
        }
        engine.calibrateHere()

        // Apply vector (36, 4, 48) -> magnitude = sqrt(1296 + 16 + 2304) = 60.133 uT -> delta ~10.13 uT
        val reading = engine.processSample(MagneticSample(36f, 4f, 48f, t))
        assertNotNull(reading)
        assertEquals(60.133f, reading!!.magnitudeUt, 0.05f)
        assertEquals(50f, reading.baselineUt, 0.05f)
        assertEquals(10.133f, reading.deltaUt, 0.05f)
        assertEquals(6f, reading.deltaXUt, 0.05f)
        assertEquals(4f, reading.deltaYUt, 0.05f)
        assertEquals(8f, reading.deltaZUt, 0.05f)
    }

    @Test
    fun `noise floor suppresses tiny fluctuations below 0_5 uT to zero`() {
        val engine = MetalDetectorEngine(sensitivity = MetalDetectorSensitivity.HIGH)

        var t = 1_000L
        repeat(80) {
            engine.processSample(MagneticSample(0f, 0f, 45f, t))
            t += 20L
        }
        engine.calibrateHere()

        val smallJitter = engine.processSample(MagneticSample(0f, 0f, 45.35f, t))
        assertNotNull(smallJitter)
        assertEquals(0f, smallJitter!!.deltaUt, 0.001f)
        assertEquals(0f, smallJitter.smoothedDeltaUt, 0.001f)
        assertEquals(0, smallJitter.signalLevel)

        // Above noise floor (> 0.5 uT) produces non-zero signal
        val realChange = engine.processSample(MagneticSample(0f, 0f, 46.2f, t + 20L))
        assertNotNull(realChange)
        assertTrue(realChange!!.deltaUt > 1.0f)
        assertTrue(realChange.signalLevel > 0)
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

        // Attack phase: jump +10 uT and measure after 5 samples (100 ms)
        var lastAttack = engine.processSample(MagneticSample(0f, 0f, 55f, t))!!
        repeat(4) {
            t += 20L
            lastAttack = engine.processSample(MagneticSample(0f, 0f, 55f, t))!!
        }
        val riseOver100ms = lastAttack.smoothedDeltaUt

        // Let signal settle near 10 uT
        repeat(20) {
            t += 20L
            lastAttack = engine.processSample(MagneticSample(0f, 0f, 55f, t))!!
        }
        val settledHigh = lastAttack.smoothedDeltaUt

        // Release phase: return to baseline (45 uT) and measure drop over 5 samples (100 ms)
        var lastRelease = lastAttack
        repeat(5) {
            t += 20L
            lastRelease = engine.processSample(MagneticSample(0f, 0f, 45f, t))!!
        }
        val dropOver100ms = settledHigh - lastRelease.smoothedDeltaUt

        // Attack must cover > 80% of step in 100 ms, while release drops < 35% in 100 ms
        assertTrue("Expected fast attack rise > 8 uT, got $riseOver100ms", riseOver100ms > 8.0f)
        assertTrue("Expected slow release drop < 3.5 uT, got $dropOver100ms", dropOver100ms < 3.5f)
        assertTrue(riseOver100ms > dropOver100ms * 2.5f)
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

        // Feed a tiny quiet drift (+0.4 uT) for 30 seconds -> baseline should slowly adapt toward 45.4 uT
        var reading = engine.processSample(MagneticSample(0f, 0f, 45.4f, t))!!
        repeat(300) {
            t += 100L
            reading = engine.processSample(MagneticSample(0f, 0f, 45.4f, t))!!
        }
        assertTrue("Baseline should adapt toward 45.4, got ${reading.baselineUt}", reading.baselineUt > 45.2f)

        val baselineBeforeMetal = reading.baselineUt
        // Now present strong metal (+15 uT) for 10 seconds -> baseline must NOT drift upward
        repeat(100) {
            t += 100L
            reading = engine.processSample(MagneticSample(0f, 0f, baselineBeforeMetal + 15f, t))!!
        }
        assertEquals(baselineBeforeMetal, reading.baselineUt, 0.01f)
    }

    @Test
    fun `sensitivity presets scale full-scale 100 level to 20, 10, and 5 uT`() {
        fun settledLevelFor(sensitivity: MetalDetectorSensitivity, deltaUt: Float): Int {
            val engine = MetalDetectorEngine(sensitivity = sensitivity)
            var t = 1_000L
            repeat(80) {
                engine.processSample(MagneticSample(0f, 0f, 45f, t))
                t += 20L
            }
            engine.calibrateHere()
            var last = engine.processSample(MagneticSample(0f, 0f, 45f + deltaUt, t))!!
            repeat(25) {
                t += 20L
                last = engine.processSample(MagneticSample(0f, 0f, 45f + deltaUt, t))!!
            }
            return last.signalLevel
        }

        // At 5 uT delta: HIGH = 100, MEDIUM = 50, LOW = 25
        assertEquals(100, settledLevelFor(MetalDetectorSensitivity.HIGH, 5f))
        assertEquals(50, settledLevelFor(MetalDetectorSensitivity.MEDIUM, 5f))
        assertEquals(25, settledLevelFor(MetalDetectorSensitivity.LOW, 5f))

        // At 10 uT delta: MEDIUM = 100, LOW = 50
        assertEquals(100, settledLevelFor(MetalDetectorSensitivity.MEDIUM, 10f))
        assertEquals(50, settledLevelFor(MetalDetectorSensitivity.LOW, 10f))

        // At 20 uT delta: LOW = 100
        assertEquals(100, settledLevelFor(MetalDetectorSensitivity.LOW, 20f))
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

        // Inject a 12 uT spike at t
        val spikeTime = t
        val spikeReading = engine.processSample(MagneticSample(0f, 0f, 57f, spikeTime))!!
        assertEquals(12f, spikeReading.peakHoldDeltaUt, 0.2f)

        // Return to baseline for 2.5 seconds -> peak hold must still remember ~12 uT
        var duringHold = spikeReading
        for (elapsed in 100L..2_500L step 100L) {
            duringHold = engine.processSample(MagneticSample(0f, 0f, 45f, spikeTime + elapsed))!!
        }
        assertEquals(12f, duringHold.peakHoldDeltaUt, 0.2f)

        // After 3.5 seconds (> 3 s window) -> peak hold drops near zero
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

        // Steady +10 uT metal anomaly (high mean offset, zero variance) -> NOT an AC wire hint
        var steadyReading = engine.processSample(MagneticSample(0f, 0f, 55f, t))!!
        repeat(45) {
            t += 20L
            steadyReading = engine.processSample(MagneticSample(0f, 0f, 55f, t))!!
        }
        assertFalse(steadyReading.isFluctuatingAcHint)

        // Reset calibration at 45 uT, then inject oscillating +/- 4 uT wave around 45 uT (average near baseline)
        engine.reset()
        repeat(80) {
            engine.processSample(MagneticSample(0f, 0f, 45f, t))
            t += 20L
        }
        engine.calibrateHere()

        var acReading = engine.processSample(MagneticSample(0f, 0f, 45f, t))!!
        for (i in 1..40) {
            t += 20L
            val osc = (4.0 * sin(i * 1.1)).toFloat()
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
