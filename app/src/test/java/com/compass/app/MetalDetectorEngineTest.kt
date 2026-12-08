package com.compass.app

import com.compass.app.utils.CalibrationGateStatus
import com.compass.app.utils.MagneticSample
import com.compass.app.utils.MetalDetectorEngine
import com.compass.app.utils.MetalDetectorMode
import com.compass.app.utils.MetalDetectorSensitivity
import com.compass.app.utils.SensorBias
import com.compass.app.utils.SphereFitResult
import com.compass.app.utils.computeMetalBeepParameters
import com.compass.app.utils.computeMetalToneParameters
import com.compass.app.utils.computeSignalLevel
import com.compass.app.utils.countCoveredOctants
import com.compass.app.utils.fitSphereBias
import java.util.Random
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MetalDetectorEngineTest {

    @Test
    fun `test1 quiet noise sigma 0_3 uT for 60s keeps signal level at 0 the whole time`() {
        val rng = Random(42L)
        val engine = MetalDetectorEngine(
            sensitivity = MetalDetectorSensitivity.HIGH,
            mode = MetalDetectorMode.MOTION,
        )
        var t = 1_000L
        val dt = 10L // 100 Hz
        val totalSamples = 6_000 // 60 seconds

        var maxLevel = 0
        repeat(totalSamples) {
            val mag = 45.0 + rng.nextGaussian() * 0.3
            val reading = engine.processSample(
                MagneticSample(
                    xUt = 0f,
                    yUt = 0f,
                    zUt = mag.toFloat(),
                    timestampMillis = t,
                ),
            )!!
            if (reading.signalLevel > maxLevel) {
                maxLevel = reading.signalLevel
            }
            t += dt
        }

        assertEquals("Signal level must stay 0 across 60s of quiet 0.3 uT noise", 0, maxLevel)
    }

    @Test
    fun `test2 slow field ramp of 0_5 uT per second for 20s in Motion mode stays at level 0`() {
        val rng = Random(101L)
        val engine = MetalDetectorEngine(
            sensitivity = MetalDetectorSensitivity.HIGH,
            mode = MetalDetectorMode.MOTION,
        )
        var t = 1_000L
        val dt = 10L

        // Initial 1.5s steady baseline with realistic 0.3 uT quiet noise
        repeat(150) {
            val z = 45.0 + rng.nextGaussian() * 0.3
            engine.processSample(MagneticSample(0f, 0f, z.toFloat(), t))
            t += dt
        }
        assertTrue(engine.calibrateHere())

        // 20-second slow ramp of +0.5 uT/s (total +10 uT)
        var maxLevel = 0
        for (step in 1..2_000) {
            val elapsedSec = step * (dt / 1000.0)
            val field = 45.0 + 0.5 * elapsedSec + rng.nextGaussian() * 0.15
            val reading = engine.processSample(MagneticSample(0f, 0f, field.toFloat(), t))!!
            if (reading.signalLevel > maxLevel) {
                maxLevel = reading.signalLevel
            }
            t += dt
        }

        assertEquals("Slow 0.5 uT/s environmental ramp should disappear in Motion mode", 0, maxLevel)
    }

    @Test
    fun `test3 6 uT bump of 0_4s width on top of noise is detected above 40 and returns to 0 within 1_5s`() {
        val rng = Random(7L)
        val engine = MetalDetectorEngine(
            sensitivity = MetalDetectorSensitivity.HIGH,
            mode = MetalDetectorMode.MOTION,
        )
        var t = 1_000L
        val dt = 10L

        // 1.5s quiet baseline (sigma = 0.25 uT -> T ~ 1.0 uT)
        repeat(150) {
            val z = 45.0 + rng.nextGaussian() * 0.25
            engine.processSample(MagneticSample(0f, 0f, z.toFloat(), t))
            t += dt
        }
        assertTrue(engine.calibrateHere())

        // 0.4s (40 samples) bump of +6 uT on top of noise
        var peakLevel = 0
        var detectedDuringBump = false
        repeat(40) {
            val z = 45.0 + 6.0 + rng.nextGaussian() * 0.25
            val reading = engine.processSample(MagneticSample(0f, 0f, z.toFloat(), t))!!
            if (reading.isDetecting) detectedDuringBump = true
            if (reading.signalLevel > peakLevel) peakLevel = reading.signalLevel
            t += dt
        }

        assertTrue("Bump should trigger detection", detectedDuringBump)
        assertTrue("Peak signal level should exceed 40, got $peakLevel", peakLevel > 40)

        // After bump ends, track time until level returns to 0 (must be <= 1.5s)
        val bumpEndMs = t
        var returnedToZeroAtMs: Long? = null
        repeat(200) { // up to 2.0s
            val z = 45.0 + rng.nextGaussian() * 0.25
            val reading = engine.processSample(MagneticSample(0f, 0f, z.toFloat(), t))!!
            if (returnedToZeroAtMs == null && reading.signalLevel == 0) {
                returnedToZeroAtMs = t
            }
            t += dt
        }

        assertNotNull("Signal should return to 0 after bump ends", returnedToZeroAtMs)
        val recoveryMs = returnedToZeroAtMs!! - bumpEndMs
        assertTrue("Signal must return to 0 within 1500 ms, took $recoveryMs ms", recoveryMs <= 1_500L)
    }

    @Test
    fun `test4 constant 8 uT offset stays steady in Pinpoint mode but fades away in Motion mode`() {
        val dt = 20L

        // --- PINPOINT mode ---
        val pinpointEngine = MetalDetectorEngine(
            sensitivity = MetalDetectorSensitivity.MEDIUM,
            mode = MetalDetectorMode.PINPOINT,
        )
        var tPin = 1_000L
        repeat(60) {
            pinpointEngine.processSample(MagneticSample(0f, 0f, 45f, tPin))
            tPin += dt
        }
        assertTrue(pinpointEngine.calibrateHere())

        var pinReading = pinpointEngine.processSample(MagneticSample(0f, 0f, 53f, tPin))!!
        // Hold +8 uT offset for 60 seconds
        repeat(3_000) {
            tPin += dt
            pinReading = pinpointEngine.processSample(MagneticSample(0f, 0f, 53f, tPin))!!
        }
        assertTrue("Pinpoint mode must hold steady non-zero level, got ${pinReading.signalLevel}", pinReading.signalLevel > 20)
        assertEquals(8f, pinReading.smoothedDeltaUt, 0.5f)

        // --- MOTION mode ---
        val motionEngine = MetalDetectorEngine(
            sensitivity = MetalDetectorSensitivity.MEDIUM,
            mode = MetalDetectorMode.MOTION,
        )
        var tMot = 1_000L
        repeat(60) {
            motionEngine.processSample(MagneticSample(0f, 0f, 45f, tMot))
            tMot += dt
        }
        assertTrue(motionEngine.calibrateHere())

        var initialPeak = 0
        var lastMotReading = motionEngine.processSample(MagneticSample(0f, 0f, 53f, tMot))!!
        // Hold +8 uT offset for 90 seconds in Motion mode (slowed tau ~ 20s -> fades to 0)
        repeat(4_500) {
            tMot += dt
            lastMotReading = motionEngine.processSample(MagneticSample(0f, 0f, 53f, tMot))!!
            if (lastMotReading.signalLevel > initialPeak) {
                initialPeak = lastMotReading.signalLevel
            }
        }
        assertTrue("Motion mode should detect initial onset, peak=$initialPeak", initialPeak > 20)
        assertEquals("Motion mode stationary +8 uT offset must fade back to 0", 0, lastMotReading.signalLevel)
    }

    @Test
    fun `test5 simulated 6 uT device bias recovered within 0_3 uT and eliminates rotation swings`() {
        val rng = Random(2025L)
        val earthRadius = 48.0
        // True device bias of magnitude 6.0 uT: (3.6, -4.8, 0.0) -> sqrt(3.6^2 + 4.8^2) = 6.0 uT
        val trueBiasX = 3.6
        val trueBiasY = -4.8
        val trueBiasZ = 0.0

        // Generate full-sphere orientation sweep (Fibonacci sphere, 360 points) with 0.3 uT noise
        val sphereSamples = ArrayList<MagneticSample>(360)
        val goldenAngle = PI * (3.0 - sqrt(5.0))
        var t = 1_000L
        for (i in 0 until 360) {
            val yNorm = 1.0 - (i / 359.0) * 2.0
            val r = sqrt((1.0 - yNorm * yNorm).coerceAtLeast(0.0))
            val theta = goldenAngle * i
            val xNorm = cos(theta) * r
            val zNorm = sin(theta) * r

            val bx = earthRadius * xNorm + trueBiasX + rng.nextGaussian() * 0.3
            val by = earthRadius * yNorm + trueBiasY + rng.nextGaussian() * 0.3
            val bz = earthRadius * zNorm + trueBiasZ + rng.nextGaussian() * 0.3

            sphereSamples.add(
                MagneticSample(
                    xUt = bx.toFloat(),
                    yUt = by.toFloat(),
                    zUt = bz.toFloat(),
                    timestampMillis = t,
                    angularSpeedRadPerSec = 0.2f, // slow rotation (< 0.5 rad/s)
                ),
            )
            t += 20L
        }

        // Before calibration: rotating through all orientations swings magnitude well above T
        val uncalibratedEngine = MetalDetectorEngine(
            sensitivity = MetalDetectorSensitivity.MEDIUM,
            mode = MetalDetectorMode.PINPOINT,
        )
        var tUncal = 1_000L
        val firstSample = sphereSamples.first()
        repeat(60) {
            uncalibratedEngine.processSample(firstSample.copy(timestampMillis = tUncal, angularSpeedRadPerSec = 0f))
            tUncal += 20L
        }
        assertTrue(uncalibratedEngine.calibrateHere())
        var maxUncalDelta = 0f
        var maxUncalLevel = 0
        for (s in sphereSamples) {
            tUncal += 20L
            val r = uncalibratedEngine.processSample(s.copy(timestampMillis = tUncal))!!
            if (r.rawDeltaUt > maxUncalDelta) maxUncalDelta = r.rawDeltaUt
            if (r.signalLevel > maxUncalLevel) maxUncalLevel = r.signalLevel
        }
        assertTrue("Uncalibrated rotation should swing well above threshold, maxDelta=$maxUncalDelta", maxUncalDelta > 5f)
        assertTrue("Uncalibrated rotation should cause false detections, maxLevel=$maxUncalLevel", maxUncalLevel > 0)

        // Run linear least-squares sphere fit
        val fitResult = fitSphereBias(sphereSamples)
        assertTrue("Sphere fit must succeed, got $fitResult", fitResult is SphereFitResult.Success)
        val success = fitResult as SphereFitResult.Success

        val errX = abs(success.bias.xUt - trueBiasX.toFloat())
        val errY = abs(success.bias.yUt - trueBiasY.toFloat())
        val errZ = abs(success.bias.zUt - trueBiasZ.toFloat())
        val totalBiasError = sqrt(errX * errX + errY * errY + errZ * errZ)

        assertTrue("Sphere fit must recover bias within 0.3 uT, got $totalBiasError uT", totalBiasError < 0.3f)
        assertEquals(earthRadius.toFloat(), success.radiusUt, 0.4f)
        assertEquals(8, success.octantsCovered)
        assertTrue("RMS error must be < 1.5 uT, got ${success.rmsErrorUt}", success.rmsErrorUt < 1.5f)

        // After applying fitted bias: rotating through all orientations stays below T (level == 0)
        val calibratedEngine = MetalDetectorEngine(
            sensitivity = MetalDetectorSensitivity.MEDIUM,
            mode = MetalDetectorMode.PINPOINT,
            sensorBias = success.bias,
        )
        var tCal = 1_000L
        repeat(80) {
            val zNoisy = earthRadius + rng.nextGaussian() * 0.3
            calibratedEngine.processSample(
                MagneticSample(
                    xUt = success.bias.xUt,
                    yUt = success.bias.yUt,
                    zUt = (success.bias.zUt + zNoisy).toFloat(),
                    timestampMillis = tCal,
                    angularSpeedRadPerSec = 0f,
                ),
            )
            tCal += 20L
        }
        assertTrue(calibratedEngine.calibrateHere())

        var maxCalLevel = 0
        for (s in sphereSamples) {
            tCal += 20L
            val r = calibratedEngine.processSample(s.copy(timestampMillis = tCal))!!
            if (r.signalLevel > maxCalLevel) maxCalLevel = r.signalLevel
        }
        assertEquals("Calibrated rotation across all orientations must keep level at 0", 0, maxCalLevel)
    }

    @Test
    fun `test6 stability gate rejects Calibrate here while rotating and accepts once steady`() {
        val engine = MetalDetectorEngine(
            sensitivity = MetalDetectorSensitivity.MEDIUM,
            mode = MetalDetectorMode.PINPOINT,
        )
        var t = 1_000L
        // 1.2s of samples with high angular speed (0.4 rad/s > 0.15 rad/s stability limit)
        repeat(60) {
            engine.processSample(MagneticSample(0f, 0f, 45f, t, angularSpeedRadPerSec = 0.4f))
            t += 20L
        }

        val acceptedWhileMoving = engine.calibrateHere()
        assertFalse("Stability gate must reject Calibrate here while angular speed >= 0.15 rad/s", acceptedWhileMoving)

        val movingReading = engine.processSample(MagneticSample(0f, 0f, 45f, t, angularSpeedRadPerSec = 0.4f))!!
        assertEquals(CalibrationGateStatus.HOLD_STILL, movingReading.calibrationGateStatus)

        // Now hold still for > 1.0 second (angularSpeed = 0.02 rad/s, quiet field at 50 uT)
        var steadyReading = movingReading
        repeat(60) {
            t += 20L
            steadyReading = engine.processSample(MagneticSample(0f, 0f, 50f, t, angularSpeedRadPerSec = 0.02f))!!
        }

        assertEquals(CalibrationGateStatus.CALIBRATED, steadyReading.calibrationGateStatus)
        assertEquals(50f, steadyReading.baselineUt, 0.15f)
        assertEquals(0, steadyReading.signalLevel)
    }

    @Test
    fun `test7 level mapping is strictly 0 below T and monotonic above T, plus audio mappings`() {
        val threshold = 1.2f
        val fullScale = 30f

        // Below or equal to T -> strictly 0
        assertEquals(0, computeSignalLevel(0f, threshold, fullScale, isDetecting = true))
        assertEquals(0, computeSignalLevel(0.6f, threshold, fullScale, isDetecting = true))
        assertEquals(0, computeSignalLevel(1.2f, threshold, fullScale, isDetecting = true))
        // Not detecting -> strictly 0 even if delta > T
        assertEquals(0, computeSignalLevel(10f, threshold, fullScale, isDetecting = false))

        // Strictly monotonic non-decreasing above T up to 100 at fullScale
        var prevLevel = 0
        var delta = 1.5f
        while (delta <= fullScale) {
            val lvl = computeSignalLevel(delta, threshold, fullScale, isDetecting = true)
            assertTrue("Level at delta=$delta ($lvl) must be >= prev ($prevLevel)", lvl >= prevLevel)
            assertTrue("Level above T must be > 0", lvl > 0)
            prevLevel = lvl
            delta += 0.5f
        }
        assertEquals(100, computeSignalLevel(fullScale, threshold, fullScale, isDetecting = true))
        assertEquals(100, computeSignalLevel(fullScale * 3f, threshold, fullScale, isDetecting = true))

        // Tone mode mapping: silent at 0, strictly rising 300..1500 Hz & amplitude
        val silentTone = computeMetalToneParameters(0)
        assertFalse(silentTone.shouldSound)
        var prevTone = computeMetalToneParameters(1)
        assertTrue(prevTone.shouldSound)
        assertEquals(300f, prevTone.frequencyHz, 0.1f)
        for (level in 2..100) {
            val cur = computeMetalToneParameters(level)
            assertTrue(cur.shouldSound)
            assertTrue(cur.frequencyHz > prevTone.frequencyHz)
            assertTrue(cur.amplitude > prevTone.amplitude)
            prevTone = cur
        }
        assertEquals(1_500f, prevTone.frequencyHz, 0.1f)

        // Pulse mode mapping: silent at 0, strictly rising pitch and decreasing interval
        assertFalse(computeMetalBeepParameters(0).shouldSound)
        var prevBeep = computeMetalBeepParameters(1)
        for (level in 2..100) {
            val cur = computeMetalBeepParameters(level)
            assertTrue(cur.shouldSound)
            assertTrue(cur.pitchHz > prevBeep.pitchHz)
            if (!cur.isContinuous) {
                assertTrue(cur.intervalMillis <= prevBeep.intervalMillis)
            }
            prevBeep = cur
        }
    }

    @Test
    fun `test8 octant coverage check rejects rotation covering only one side`() {
        val earthRadius = 48.0
        val oneSideSamples = ArrayList<MagneticSample>(120)
        var t = 1_000L
        // Sample only the positive-X, positive-Y, positive-Z hemisphere/octant (1 of 8 octants)
        for (i in 0 until 120) {
            val phi = (i / 120.0) * (PI / 2.2) // 0..~82 deg
            val theta = ((i * 7) % 120 / 120.0) * (PI / 2.2)
            val bx = earthRadius * sin(phi) * cos(theta)
            val by = earthRadius * sin(phi) * sin(theta)
            val bz = earthRadius * cos(phi)
            oneSideSamples.add(MagneticSample(bx.toFloat(), by.toFloat(), bz.toFloat(), t))
            t += 20L
        }

        val octants = countCoveredOctants(oneSideSamples, 0.0, 0.0, 0.0)
        assertTrue("One-sided sweep should cover fewer than 6 octants, got $octants", octants < 6)

        val fitResult = fitSphereBias(oneSideSamples)
        assertTrue(
            "Sphere fit must reject one-sided rotation as InsufficientCoverage, got $fitResult",
            fitResult is SphereFitResult.InsufficientCoverage,
        )
    }

    @Test
    fun `single-sample spike is rejected and fast rotation gently fades signal instead of snapping`() {
        val engine = MetalDetectorEngine(
            sensitivity = MetalDetectorSensitivity.MEDIUM,
            mode = MetalDetectorMode.PINPOINT,
        )
        var t = 1_000L
        repeat(60) {
            engine.processSample(MagneticSample(0f, 0f, 45f, t))
            t += 20L
        }
        assertTrue(engine.calibrateHere())

        // Single huge spike (120 uT) surrounded by quiet 45 uT samples must NOT trigger detection
        val onSpike = engine.processSample(MagneticSample(0f, 0f, 120f, t))!!
        assertEquals(0, onSpike.signalLevel)
        t += 20L
        val afterSpike = engine.processSample(MagneticSample(0f, 0f, 45f, t))!!
        assertEquals(0, afterSpike.signalLevel)

        // Establish a real steady target (+15 uT)
        var targetReading = afterSpike
        repeat(20) {
            t += 20L
            targetReading = engine.processSample(MagneticSample(0f, 0f, 60f, t))!!
        }
        val levelBeforeRotation = targetReading.signalLevel
        val baselineBeforeRotation = targetReading.baselineUt
        assertTrue("Real target should be detected, level=$levelBeforeRotation", levelBeforeRotation > 30)

        // Start fast rotation (> 0.5 rad/s): first sample should fade gently (not snap instantly to 0)
        t += 20L
        val rot1 = engine.processSample(MagneticSample(0f, 0f, 60f, t, angularSpeedRadPerSec = 1.2f))!!
        assertTrue(rot1.isRotatingTooFast)
        assertEquals("Baseline must freeze during fast rotation", baselineBeforeRotation, rot1.baselineUt, 0.001f)
        assertTrue("Signal should fade gently rather than snapping to 0 on first sample", rot1.smoothedDeltaUt > 10f)

        // Continuing fast rotation fades signal smoothly down to 0
        var rotLast = rot1
        repeat(80) {
            t += 20L
            rotLast = engine.processSample(MagneticSample(0f, 0f, 60f, t, angularSpeedRadPerSec = 1.2f))!!
        }
        assertEquals(0, rotLast.signalLevel)
    }
}
