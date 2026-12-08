package com.compass.app

import com.compass.app.utils.MmiScale
import com.compass.app.utils.STANDARD_GRAVITY_MPS2
import com.compass.app.utils.VibrationCalibrationStatus
import com.compass.app.utils.VibrationEngine
import com.compass.app.utils.VibrationMode
import com.compass.app.utils.VibrationRecordedSample
import com.compass.app.utils.VibrationSample
import com.compass.app.utils.formatVibrationSamplesToCsv
import com.compass.app.utils.mapPgaToMmi
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

class VibrationEngineTest {

    private val dt200HzNs: Long = 5_000_000L // 200 Hz -> 5 ms per sample

    @Test
    fun `1 sine wave 10 Hz amplitude 2 mps2 at 200 Hz yields accurate FFT, RMS, Peak, and velocity`() {
        val engine = VibrationEngine(
            mode = VibrationMode.MACHINE,
            fftWindowSize = 512,
            userTriggerThresholdMps2 = 5.0f,
        )

        val freqHz = 10.0
        val amplitude = 2.0
        val sampleRate = 200.0
        // Feed 4 seconds (800 samples) so 2 Hz Butterworth HPF reaches steady state and 512-pt FFT fills
        var lastReading = engine.processSample(
            VibrationSample(0f, 0f, STANDARD_GRAVITY_MPS2, 1_000_000_000L, angularSpeedRadPerSec = 0f),
        )
        for (i in 1..800) {
            val tSec = i / sampleRate
            val wave = amplitude * sin(2.0 * PI * freqHz * tSec)
            // Superimpose static gravity on Z and 10 Hz sine on X (verifies gravity removal + signed-axis FFT)
            lastReading = engine.processSample(
                VibrationSample(
                    rawX = wave.toFloat(),
                    rawY = 0f,
                    rawZ = STANDARD_GRAVITY_MPS2,
                    timestampNs = 1_000_000_000L + i * dt200HzNs,
                    angularSpeedRadPerSec = 0f,
                ),
            )
        }

        val reading = requireNotNull(lastReading)
        assertEquals("Sample rate should track 200 Hz", 200f, reading.sampleRateHz, 1.5f)
        assertEquals("Dominant FFT frequency must be 10 Hz ± 0.5 Hz", 10.0f, reading.dominantFrequencyHz, 0.5f)
        assertEquals("RMS of 2.0 m/s² sine wave must be ≈ 1.414 m/s²", sqrt(2.0).toFloat(), reading.rmsMps2, 0.08f)
        assertEquals("Peak of 2.0 m/s² sine wave must be ≈ 2.0 m/s²", 2.0f, reading.peakWindowMps2, 0.10f)
        assertEquals("Peak-to-Peak of 2.0 m/s² sine must be ≈ 4.0 m/s²", 4.0f, reading.peakToPeakMps2, 0.20f)
        // Analytical velocity RMS = A_rms / (2*pi*f) = 1.4142 / (2*pi*10) = 0.02251 m/s = 22.51 mm/s
        assertEquals("Velocity RMS at 10 Hz should be ≈ 22.5 mm/s", 22.51f, reading.rmsVelocityMmPerSec, 2.5f)
        assertTrue("Spectrum bins should be populated", reading.spectrum.isNotEmpty())
    }

    @Test
    fun `2 static gravity tilted at 45 degrees settles near zero within 3s with no false trigger`() {
        val engine = VibrationEngine(
            mode = VibrationMode.SEISMOGRAPH,
            fftWindowSize = 256,
            userTriggerThresholdMps2 = 0.20f,
        )

        val g = 9.81
        val gx = (g * cos(PI / 4.0)).toFloat()
        val gz = (g * sin(PI / 4.0)).toFloat()

        // Part A: Static 45° hold from startup for 3 seconds (600 samples at 200 Hz)
        var lastReading = engine.processSample(
            VibrationSample(gx, 0f, gz, 1_000_000_000L, angularSpeedRadPerSec = 0f),
        )
        for (i in 1..600) {
            lastReading = engine.processSample(
                VibrationSample(
                    rawX = gx,
                    rawY = 0f,
                    rawZ = gz,
                    timestampNs = 1_000_000_000L + i * dt200HzNs,
                    angularSpeedRadPerSec = 0f,
                ),
            )
            val r = requireNotNull(lastReading)
            assertFalse("Static gravity must not fire a false trigger", r.isTriggered)
        }

        val steadyAfterStartup = requireNotNull(lastReading)
        assertEquals("Static 45° gravity output must stay near 0", 0f, steadyAfterStartup.magnitudeMps2, 0.01f)
        assertEquals("No trigger events should occur on static gravity", 0, steadyAfterStartup.triggerEventCount)

        // Part B: Simulate a sudden 45° orientation change (while rotating briefly with gyro > 0.25),
        // then hold statically for 3 seconds — HPF must settle near 0 within 3s.
        val tiltStepStartNs = 1_000_000_000L + 601L * dt200HzNs
        val newGx = 0f
        val newGy = (g * cos(PI / 4.0)).toFloat()
        val newGz = (g * sin(PI / 4.0)).toFloat()
        for (i in 0 until 600) {
            val gyro = if (i < 40) 0.5f else 0f // 200ms tilt motion, then completely still
            lastReading = engine.processSample(
                VibrationSample(
                    rawX = newGx,
                    rawY = newGy,
                    rawZ = newGz,
                    timestampNs = tiltStepStartNs + i * dt200HzNs,
                    angularSpeedRadPerSec = gyro,
                ),
            )
        }
        val settledAfterTilt = requireNotNull(lastReading)
        assertTrue(
            "HPF must bring sudden 45° static tilt back near 0 within 3s (got ${settledAfterTilt.magnitudeMps2})",
            settledAfterTilt.magnitudeMps2 < 0.05f,
        )
    }

    @Test
    fun `3 sudden impulse increases crest factor, enforces 3-sample trigger rule, and preserves 5s pre-trigger buffer`() {
        val engine = VibrationEngine(
            mode = VibrationMode.SEISMOGRAPH,
            fftWindowSize = 256,
            userTriggerThresholdMps2 = 0.20f,
        )

        val startNs = 10_000_000_000L
        var sampleIdx = 0

        // 1. Feed 6 seconds of quiet background noise (1200 samples at 200 Hz) so 5s pre-trigger ring fills
        for (i in 0 until 1200) {
            val tinyNoise = (0.012 * sin(2.0 * PI * 3.0 * (i / 200.0))).toFloat()
            val r = requireNotNull(
                engine.processSample(
                    VibrationSample(
                        rawX = tinyNoise,
                        rawY = -tinyNoise * 0.5f,
                        rawZ = STANDARD_GRAVITY_MPS2,
                        timestampNs = startNs + sampleIdx++ * dt200HzNs,
                        angularSpeedRadPerSec = 0f,
                    ),
                ),
            )
            assertFalse(r.isTriggered)
        }

        // Calibrate noise floor on quiet surface
        assertTrue("Quiet 2s surface should calibrate cleanly", engine.calibrateSurface())

        // 2. Single 1-sample spike must NOT trigger (requires 3 consecutive samples above T)
        val singleSpikeReading = requireNotNull(
            engine.processSample(
                VibrationSample(
                    rawX = 2.0f,
                    rawY = 0f,
                    rawZ = STANDARD_GRAVITY_MPS2,
                    timestampNs = startNs + sampleIdx++ * dt200HzNs,
                    angularSpeedRadPerSec = 0f,
                ),
            ),
        )
        assertFalse("1-sample glitch must not fire trigger", singleSpikeReading.isTriggered)
        assertEquals(0, singleSpikeReading.triggerEventCount)

        // Return quiet briefly so consecutive counter resets cleanly
        for (i in 0 until 200) {
            engine.processSample(
                VibrationSample(
                    rawX = 0f,
                    rawY = 0f,
                    rawZ = STANDARD_GRAVITY_MPS2,
                    timestampNs = startNs + sampleIdx++ * dt200HzNs,
                    angularSpeedRadPerSec = 0f,
                ),
            )
        }

        // 3. Inject a 10-sample seismic impulse (~50 ms pulse of 3.0 m/s²)
        var peakCrestFactor = 0f
        var triggeredDuringImpulse = false
        for (i in 0 until 10) {
            val r = requireNotNull(
                engine.processSample(
                    VibrationSample(
                        rawX = 3.0f,
                        rawY = 0f,
                        rawZ = STANDARD_GRAVITY_MPS2,
                        timestampNs = startNs + sampleIdx++ * dt200HzNs,
                        angularSpeedRadPerSec = 0f,
                    ),
                ),
            )
            if (r.crestFactor > peakCrestFactor) peakCrestFactor = r.crestFactor
            if (r.isTriggered) triggeredDuringImpulse = true
        }

        assertTrue("Trigger must activate after 3+ consecutive samples above T", triggeredDuringImpulse)
        assertTrue(
            "Sudden impulse on quiet background must elevate Crest Factor (got $peakCrestFactor)",
            peakCrestFactor > 2.5f,
        )

        // 4. Feed 3 seconds of quiet post-trigger tail so the event finalizes into recordedEvents
        for (i in 0 until 600) {
            engine.processSample(
                VibrationSample(
                    rawX = 0f,
                    rawY = 0f,
                    rawZ = STANDARD_GRAVITY_MPS2,
                    timestampNs = startNs + sampleIdx++ * dt200HzNs,
                    angularSpeedRadPerSec = 0f,
                ),
            )
        }

        assertEquals("Exactly 1 finalized seismic event should be logged", 1, engine.recordedEvents.size)
        val recorded = engine.recordedEvents.first()
        val preTriggerSpanSec = (recorded.triggerTimestampNs - recorded.samples.first().timestampNs) / 1_000_000_000.0
        assertTrue(
            "Recorded event must preserve ~5s pre-trigger buffer (got ${preTriggerSpanSec}s)",
            preTriggerSpanSec >= 4.9,
        )
        assertTrue("Recorded event PGA should capture the impulse", recorded.peakPgaMps2 > 1.0f)
    }

    @Test
    fun `4 gyro gate rejects both seismic trigger and surface calibration when angular speed exceeds 0_25 rad per sec`() {
        val engine = VibrationEngine(
            mode = VibrationMode.SEISMOGRAPH,
            fftWindowSize = 256,
            userTriggerThresholdMps2 = 0.20f,
        )

        val startNs = 5_000_000_000L
        var sampleIdx = 0

        // Feed 2.5 seconds of motion with gyro = 0.40 rad/s (> 0.25 rad/s) and strong acceleration
        var lastReading = engine.processSample(
            VibrationSample(0f, 0f, STANDARD_GRAVITY_MPS2, startNs, angularSpeedRadPerSec = 0.40f),
        )
        sampleIdx++
        for (i in 0 until 500) {
            val strongAccel = if (i in 200..220) 4.0f else 0.01f
            lastReading = engine.processSample(
                VibrationSample(
                    rawX = strongAccel,
                    rawY = 0f,
                    rawZ = STANDARD_GRAVITY_MPS2,
                    timestampNs = startNs + sampleIdx++ * dt200HzNs,
                    angularSpeedRadPerSec = 0.40f,
                ),
            )
            val r = requireNotNull(lastReading)
            assertTrue("Handling flag must be active when gyro > 0.25 rad/s", r.isHandlingMotion)
            assertFalse("Gyro handling gate must block seismic trigger", r.isTriggered)
        }
        assertEquals(0, requireNotNull(lastReading).triggerEventCount)

        // Surface calibration MUST fail while device was moving (gyro > 0.05 rad/s)
        val calRejected = engine.calibrateSurface()
        assertFalse("Surface calibration must reject unstable/moving data", calRejected)

        val nextWhileMoving = requireNotNull(
            engine.processSample(
                VibrationSample(
                    rawX = 0f,
                    rawY = 0f,
                    rawZ = STANDARD_GRAVITY_MPS2,
                    timestampNs = startNs + sampleIdx++ * dt200HzNs,
                    angularSpeedRadPerSec = 0.35f,
                ),
            ),
        )
        assertEquals(VibrationCalibrationStatus.HOLD_STILL, nextWhileMoving.calibrationStatus)

        // Now place phone flat & still (gyro = 0.01 rad/s < 0.05) for 2.2 seconds -> pending calibration succeeds
        var calFinal = nextWhileMoving
        for (i in 0 until 440) {
            calFinal = requireNotNull(
                engine.processSample(
                    VibrationSample(
                        rawX = 0f,
                        rawY = 0f,
                        rawZ = STANDARD_GRAVITY_MPS2,
                        timestampNs = startNs + sampleIdx++ * dt200HzNs,
                        angularSpeedRadPerSec = 0.01f,
                    ),
                ),
            )
        }
        assertFalse(calFinal.isHandlingMotion)
        assertEquals(VibrationCalibrationStatus.CALIBRATED, calFinal.calibrationStatus)
    }

    @Test
    fun `5 MMI mapping maps PGA values accurately across levels I through XII and CSV format matches schema`() {
        assertEquals(MmiScale.I, mapPgaToMmi(0f))
        assertEquals(MmiScale.I, mapPgaToMmi(-1f))
        assertEquals(MmiScale.I, mapPgaToMmi(Float.NaN))
        assertEquals(MmiScale.I, mapPgaToMmi(0.01f))
        assertEquals(MmiScale.II, mapPgaToMmi(0.02f))
        assertEquals(MmiScale.III, mapPgaToMmi(0.08f))
        assertEquals(MmiScale.IV, mapPgaToMmi(0.20f))
        assertEquals(MmiScale.V, mapPgaToMmi(0.50f))
        assertEquals(MmiScale.VI, mapPgaToMmi(1.10f))
        assertEquals(MmiScale.VII, mapPgaToMmi(2.20f))
        assertEquals(MmiScale.VIII, mapPgaToMmi(4.50f))
        assertEquals(MmiScale.IX, mapPgaToMmi(7.50f))
        assertEquals(MmiScale.X, mapPgaToMmi(14.0f))
        assertEquals(MmiScale.XI, mapPgaToMmi(20.0f))
        assertEquals(MmiScale.XII, mapPgaToMmi(30.0f))

        // Verify CSV export header & row format
        val csv = formatVibrationSamplesToCsv(
            listOf(
                VibrationRecordedSample(
                    timestampNs = 1_234_567_890L,
                    ax = 0.12345f,
                    ay = -0.5f,
                    az = 0.25f,
                    mag = 0.57248f,
                    rms = 0.4f,
                    dominantHz = 10.25f,
                ),
            ),
        )
        val lines = csv.trim().lines()
        assertEquals(2, lines.size)
        assertEquals("timestamp_ns,ax,ay,az,mag,rms,dominant_hz", lines[0])
        assertEquals("1234567890,0.12345,-0.50000,0.25000,0.57248,0.40000,10.25", lines[1])
        assertNotNull(lines[1])
    }
}
