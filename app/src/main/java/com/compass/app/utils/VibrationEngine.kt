package com.compass.app.utils

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.sqrt

/**
 * Pure Kotlin Vibration Meter & Seismograph signal-processing engine (zero Android dependencies).
 *
 * Implements:
 * - 2nd-order Butterworth High-Pass (0.5 Hz Seismograph / 2.0 Hz Machine) and 20 Hz Low-Pass
 *   (Seismograph band-pass 0.5–20 Hz) with dynamic sampling-rate tracking from `timestampNs`.
 * - 1-second sliding RMS, window Peak, Peak-to-Peak, Crest Factor, and 3-second Peak Hold.
 * - Radix-2 Hann-windowed 3-axis FFT (`256` or `512` samples) for Dominant Frequency (Hz),
 *   power spectrum, and frequency-domain Velocity RMS (`mm/s`).
 * - USGS MMI I..XII mapping from Peak Ground Acceleration (PGA).
 * - 2-second stability-gated surface calibration (`gyro < 0.05 rad/s`, steady variance).
 * - Handling/movement rejection (`gyro > 0.25 rad/s`).
 * - Adaptive trigger `T = max(5 * sigma_noise, userThreshold)` with 3-sample confirmation and
 *   continuous 5-second pre-trigger ring buffer for event waveform capture & CSV export.
 */
class VibrationEngine(
    mode: VibrationMode = VibrationMode.SEISMOGRAPH,
    fftWindowSize: Int = DEFAULT_FFT_WINDOW_SIZE,
    userTriggerThresholdMps2: Float = DEFAULT_USER_TRIGGER_THRESHOLD_MPS2,
) {
    var mode: VibrationMode = mode
        private set

    var fftWindowSize: Int = sanitizeFftSize(fftWindowSize)
        private set

    var userTriggerThresholdMps2: Float = userTriggerThresholdMps2.coerceIn(MIN_USER_TRIGGER_MPS2, MAX_USER_TRIGGER_MPS2)
        private set

    private data class WindowEntry(
        val timestampNs: Long,
        val ax: Float,
        val ay: Float,
        val az: Float,
        val mag: Float,
    )

    private data class PeakEntry(
        val timestampNs: Long,
        val mag: Float,
    )

    private val hpfX = ButterworthBiquad(isHighPass = true, cutoffHz = cutoffForMode(mode))
    private val hpfY = ButterworthBiquad(isHighPass = true, cutoffHz = cutoffForMode(mode))
    private val hpfZ = ButterworthBiquad(isHighPass = true, cutoffHz = cutoffForMode(mode))

    private val lpfX = ButterworthBiquad(isHighPass = false, cutoffHz = SEISMOGRAPH_LPF_CUTOFF_HZ)
    private val lpfY = ButterworthBiquad(isHighPass = false, cutoffHz = SEISMOGRAPH_LPF_CUTOFF_HZ)
    private val lpfZ = ButterworthBiquad(isHighPass = false, cutoffHz = SEISMOGRAPH_LPF_CUTOFF_HZ)

    private val timestampWindowNs = ArrayDeque<Long>()
    private val rmsWindow = ArrayDeque<WindowEntry>()
    private val peakHoldWindow = ArrayDeque<PeakEntry>()
    private val tracker = VibrationEventAndCalibrationTracker()

    private val fftAx = ArrayDeque<Double>()
    private val fftAy = ArrayDeque<Double>()
    private val fftAz = ArrayDeque<Double>()
    private var samplesSinceLastFft: Int = 0
    private var cachedFft: FftAnalysisResult = FftAnalysisResult(0f, 0f, emptyList())

    private var lastTimestampNs: Long? = null
    private var firstTimestampNs: Long? = null
    private var estimatedSampleRateHz: Double = DEFAULT_SAMPLE_RATE_HZ
    private var noiseFloorSigmaMps2: Float = DEFAULT_NOISE_FLOOR_MPS2
    private var residualBiasX: Float = 0f
    private var residualBiasY: Float = 0f
    private var residualBiasZ: Float = 0f
    private var pendingCalibration: Boolean = false
    private var calibrationStatus: VibrationCalibrationStatus = VibrationCalibrationStatus.IDLE

    val recordedEvents: List<VibrationEventRecord>
        get() = tracker.recordedEvents

    fun setMode(newMode: VibrationMode) {
        if (mode == newMode) return
        mode = newMode
        val fc = cutoffForMode(newMode)
        hpfX.configure(fc, estimatedSampleRateHz, resetState = true)
        hpfY.configure(fc, estimatedSampleRateHz, resetState = true)
        hpfZ.configure(fc, estimatedSampleRateHz, resetState = true)
        lpfX.configure(SEISMOGRAPH_LPF_CUTOFF_HZ, estimatedSampleRateHz, resetState = true)
        lpfY.configure(SEISMOGRAPH_LPF_CUTOFF_HZ, estimatedSampleRateHz, resetState = true)
        lpfZ.configure(SEISMOGRAPH_LPF_CUTOFF_HZ, estimatedSampleRateHz, resetState = true)
        fftAx.clear()
        fftAy.clear()
        fftAz.clear()
        cachedFft = FftAnalysisResult(0f, 0f, emptyList())
        tracker.resetTriggerOnModeChange()
    }

    fun setFftWindowSize(size: Int) {
        val sanitized = sanitizeFftSize(size)
        if (fftWindowSize == sanitized) return
        fftWindowSize = sanitized
        while (fftAx.size > sanitized) fftAx.removeFirst()
        while (fftAy.size > sanitized) fftAy.removeFirst()
        while (fftAz.size > sanitized) fftAz.removeFirst()
        samplesSinceLastFft = FFT_UPDATE_STRIDE
    }

    fun setUserTriggerThreshold(thresholdMps2: Float) {
        userTriggerThresholdMps2 = thresholdMps2.coerceIn(MIN_USER_TRIGGER_MPS2, MAX_USER_TRIGGER_MPS2)
    }

    fun startManualRecording() = tracker.startManualRecording()

    fun stopManualRecording(): List<VibrationRecordedSample> = tracker.stopManualRecording()

    fun getCurrentManualRecordingSnapshot(): List<VibrationRecordedSample> =
        tracker.getCurrentManualRecordingSnapshot()

    fun getPreTriggerBufferSnapshot(): List<VibrationRecordedSample> =
        tracker.getPreTriggerBufferSnapshot()

    fun getActiveEventSamplesSnapshot(): List<VibrationRecordedSample> =
        tracker.getActiveEventSamplesSnapshot()

    fun clearRecordedEvents() = tracker.clearRecordedEvents()

    /**
     * Stability-gated "Calibrate / Zero Surface" action.
     * Accepts only when the phone has been stationary for at least 2 continuous seconds:
     * `angularSpeed < 0.05 rad/s` and acceleration standard deviation `< 0.15 m/s²`.
     */
    fun calibrateSurface(): Boolean {
        val stats = evaluateStability()
        if (stats != null && stats.isSteady) {
            applySurfaceCalibration(stats)
            return true
        }
        pendingCalibration = true
        calibrationStatus = VibrationCalibrationStatus.HOLD_STILL
        return false
    }

    fun reset() {
        hpfX.reset()
        hpfY.reset()
        hpfZ.reset()
        lpfX.reset()
        lpfY.reset()
        lpfZ.reset()
        timestampWindowNs.clear()
        rmsWindow.clear()
        peakHoldWindow.clear()
        fftAx.clear()
        fftAy.clear()
        fftAz.clear()
        samplesSinceLastFft = 0
        cachedFft = FftAnalysisResult(0f, 0f, emptyList())
        lastTimestampNs = null
        firstTimestampNs = null
        estimatedSampleRateHz = DEFAULT_SAMPLE_RATE_HZ
        noiseFloorSigmaMps2 = DEFAULT_NOISE_FLOOR_MPS2
        residualBiasX = 0f
        residualBiasY = 0f
        residualBiasZ = 0f
        pendingCalibration = false
        calibrationStatus = VibrationCalibrationStatus.IDLE
        tracker.resetAll()
    }

    fun processSample(sample: VibrationSample): VibrationReading? {
        if (!sample.rawX.isFinite() || !sample.rawY.isFinite() || !sample.rawZ.isFinite()) {
            return null
        }

        val nowNs = sample.timestampNs
        val prevNs = lastTimestampNs
        if (prevNs != null && nowNs <= prevNs) return null
        if (firstTimestampNs == null) firstTimestampNs = nowNs
        lastTimestampNs = nowNs

        // 1. Dynamic sampling rate fs (Hz) from sliding window of hardware timestamps
        timestampWindowNs.addLast(nowNs)
        while (timestampWindowNs.size > 2 &&
            (nowNs - timestampWindowNs.first()) > FS_ESTIMATION_WINDOW_NS
        ) {
            timestampWindowNs.removeFirst()
        }
        estimatedSampleRateHz = estimateSampleRateHz(sample.measuredSampleRateHz, nowNs, prevNs)

        val hpfCutoff = cutoffForMode(mode)
        hpfX.configure(hpfCutoff, estimatedSampleRateHz)
        hpfY.configure(hpfCutoff, estimatedSampleRateHz)
        hpfZ.configure(hpfCutoff, estimatedSampleRateHz)
        if (mode == VibrationMode.SEISMOGRAPH) {
            lpfX.configure(SEISMOGRAPH_LPF_CUTOFF_HZ, estimatedSampleRateHz)
            lpfY.configure(SEISMOGRAPH_LPF_CUTOFF_HZ, estimatedSampleRateHz)
            lpfZ.configure(SEISMOGRAPH_LPF_CUTOFF_HZ, estimatedSampleRateHz)
        }

        // 2. Gravity & DC removal via 2nd-order Butterworth HPF (+ 20 Hz LPF in Seismograph mode)
        var fx = hpfX.process(sample.rawX.toDouble())
        var fy = hpfY.process(sample.rawY.toDouble())
        var fz = hpfZ.process(sample.rawZ.toDouble())
        if (mode == VibrationMode.SEISMOGRAPH) {
            fx = lpfX.process(fx)
            fy = lpfY.process(fy)
            fz = lpfZ.process(fz)
        }

        val ax = fx.toFloat() - residualBiasX
        val ay = fy.toFloat() - residualBiasY
        val az = fz.toFloat() - residualBiasZ
        val magMps2 = sqrt(ax * ax + ay * ay + az * az)
        val magG = magMps2 / STANDARD_GRAVITY_MPS2

        val angularSpeed = if (sample.angularSpeedRadPerSec.isFinite()) abs(sample.angularSpeedRadPerSec) else 0f
        val isHandlingMotion = angularSpeed > HANDLING_GYRO_THRESHOLD_RAD_PER_SEC

        // 3. 2-second stability window for surface calibration & noise floor estimation
        val rawMag = sqrt(sample.rawX * sample.rawX + sample.rawY * sample.rawY + sample.rawZ * sample.rawZ)
        tracker.recordStabilitySample(
            VibrationEventAndCalibrationTracker.StabilitySample(
                timestampNs = nowNs,
                rawMag = rawMag,
                filteredAx = fx.toFloat(),
                filteredAy = fy.toFloat(),
                filteredAz = fz.toFloat(),
                filteredMag = magMps2,
                angularSpeedRadPerSec = angularSpeed,
            ),
            calibrationWindowNs = CALIBRATION_WINDOW_NS,
        )

        if (pendingCalibration) {
            val stats = evaluateStability()
            if (stats != null && stats.isSteady) {
                applySurfaceCalibration(stats)
            } else {
                calibrationStatus = VibrationCalibrationStatus.HOLD_STILL
            }
        }

        // 4. 1-second sliding window for RMS, window Peak, Peak-to-Peak, Crest Factor
        rmsWindow.addLast(WindowEntry(nowNs, ax, ay, az, magMps2))
        while (rmsWindow.size > 1 && (nowNs - rmsWindow.first().timestampNs) > RMS_WINDOW_NS) {
            rmsWindow.removeFirst()
        }

        var sumSqMag = 0.0
        var peakWin = 0f
        var minX = Float.POSITIVE_INFINITY
        var maxX = Float.NEGATIVE_INFINITY
        var minY = Float.POSITIVE_INFINITY
        var maxY = Float.NEGATIVE_INFINITY
        var minZ = Float.POSITIVE_INFINITY
        var maxZ = Float.NEGATIVE_INFINITY
        for (e in rmsWindow) {
            sumSqMag += (e.mag * e.mag).toDouble()
            if (e.mag > peakWin) peakWin = e.mag
            if (e.ax < minX) minX = e.ax
            if (e.ax > maxX) maxX = e.ax
            if (e.ay < minY) minY = e.ay
            if (e.ay > maxY) maxY = e.ay
            if (e.az < minZ) minZ = e.az
            if (e.az > maxZ) maxZ = e.az
        }
        val rmsMps2 = sqrt(sumSqMag / rmsWindow.size.toDouble()).toFloat()
        val rmsG = rmsMps2 / STANDARD_GRAVITY_MPS2
        val peakToPeakMps2 = max(maxX - minX, max(maxY - minY, maxZ - minZ)).coerceAtLeast(0f)
        val crestFactor = if (rmsMps2 > 1e-4f) peakWin / rmsMps2 else 0f

        // 5. 3-second Peak Hold & PGA / MMI
        peakHoldWindow.addLast(PeakEntry(nowNs, magMps2))
        while (peakHoldWindow.size > 1 && (nowNs - peakHoldWindow.first().timestampNs) > PEAK_HOLD_WINDOW_NS) {
            peakHoldWindow.removeFirst()
        }
        var peakHold3s = 0f
        for (p in peakHoldWindow) {
            if (p.mag > peakHold3s) peakHold3s = p.mag
        }
        val mmi = mapPgaToMmi(peakHold3s)

        // 6. Radix-2 Hann-windowed 3-axis FFT
        fftAx.addLast(ax.toDouble())
        fftAy.addLast(ay.toDouble())
        fftAz.addLast(az.toDouble())
        while (fftAx.size > fftWindowSize) fftAx.removeFirst()
        while (fftAy.size > fftWindowSize) fftAy.removeFirst()
        while (fftAz.size > fftWindowSize) fftAz.removeFirst()

        samplesSinceLastFft++
        if (fftAx.size == fftWindowSize && (cachedFft.spectrum.isEmpty() || samplesSinceLastFft >= FFT_UPDATE_STRIDE)) {
            samplesSinceLastFft = 0
            val minF = if (mode == VibrationMode.SEISMOGRAPH) SEISMOGRAPH_HPF_CUTOFF_HZ else MACHINE_HPF_CUTOFF_HZ
            val maxF = if (mode == VibrationMode.SEISMOGRAPH) {
                minOf(SEISMOGRAPH_LPF_CUTOFF_HZ, estimatedSampleRateHz * 0.5)
            } else {
                estimatedSampleRateHz * 0.5
            }
            cachedFft = computeCombinedAxisSpectrum(
                ax = fftAx.toDoubleArray(),
                ay = fftAy.toDoubleArray(),
                az = fftAz.toDoubleArray(),
                sampleRateHz = estimatedSampleRateHz,
                minFreqHz = minF,
                maxFreqHz = maxF,
            )
        }

        val recordedSample = VibrationRecordedSample(
            timestampNs = nowNs,
            ax = ax,
            ay = ay,
            az = az,
            mag = magMps2,
            rms = rmsMps2,
            dominantHz = cachedFft.dominantFrequencyHz,
        )

        // 7 & 8. Pre-trigger ring, manual capture, and adaptive trigger state machine
        tracker.recordPreTriggerAndManual(
            sample = recordedSample,
            preTriggerWindowNs = PRE_TRIGGER_WINDOW_NS,
            maxPreTriggerSamples = MAX_PRE_TRIGGER_SAMPLES,
            maxManualSamples = MAX_MANUAL_RECORDING_SAMPLES,
        )
        val effectiveThreshold = max(5f * noiseFloorSigmaMps2, userTriggerThresholdMps2)
        val pastWarmup = (nowNs - (firstTimestampNs ?: nowNs)) >= FILTER_WARMUP_NS
        tracker.updateTriggerState(
            recordedSample = recordedSample,
            magMps2 = magMps2,
            dominantHz = cachedFft.dominantFrequencyHz,
            effectiveThreshold = effectiveThreshold,
            isHandlingMotion = isHandlingMotion,
            pastWarmup = pastWarmup,
            minConsecutiveSamples = MIN_CONSECUTIVE_TRIGGER_SAMPLES,
            exitHysteresis = TRIGGER_EXIT_HYSTERESIS,
            postTriggerQuietNs = POST_TRIGGER_QUIET_NS,
            maxEventDurationNs = MAX_EVENT_DURATION_NS,
            maxEventSamples = MAX_EVENT_SAMPLES,
            maxStoredEvents = MAX_STORED_EVENTS,
        )

        val noiseLevel = if (noiseFloorSigmaMps2 <= QUIET_NOISE_THRESHOLD_MPS2) {
            VibrationNoiseLevel.QUIET
        } else {
            VibrationNoiseLevel.NOISY
        }

        return VibrationReading(
            axMps2 = ax,
            ayMps2 = ay,
            azMps2 = az,
            magnitudeMps2 = magMps2,
            magnitudeG = magG,
            rmsMps2 = rmsMps2,
            rmsG = rmsG,
            rmsVelocityMmPerSec = cachedFft.rmsVelocityMmPerSec,
            peakWindowMps2 = peakWin,
            peakToPeakMps2 = peakToPeakMps2,
            peakHold3sMps2 = peakHold3s,
            crestFactor = crestFactor,
            dominantFrequencyHz = cachedFft.dominantFrequencyHz,
            spectrum = cachedFft.spectrum,
            sampleRateHz = estimatedSampleRateHz.toFloat(),
            noiseFloorSigmaMps2 = noiseFloorSigmaMps2,
            noiseLevel = noiseLevel,
            effectiveTriggerThresholdMps2 = effectiveThreshold,
            pgaMps2 = peakHold3s,
            mmi = mmi,
            isTriggered = tracker.isTriggered,
            triggerEventCount = tracker.triggerEventCount,
            isHandlingMotion = isHandlingMotion,
            calibrationStatus = calibrationStatus,
            mode = mode,
            timestampNs = nowNs,
        )
    }

    private fun estimateSampleRateHz(reportedFs: Float, nowNs: Long, prevNs: Long?): Double = when {
        reportedFs.isFinite() && reportedFs in 10f..1000f -> reportedFs.toDouble()
        timestampWindowNs.size >= 5 -> {
            val spanSec = (timestampWindowNs.last() - timestampWindowNs.first()) / 1_000_000_000.0
            if (spanSec > 0.001) {
                ((timestampWindowNs.size - 1).toDouble() / spanSec).coerceIn(10.0, 1000.0)
            } else {
                estimatedSampleRateHz
            }
        }
        prevNs != null -> {
            val dtSec = (nowNs - prevNs) / 1_000_000_000.0
            if (dtSec > 0.0005) (1.0 / dtSec).coerceIn(10.0, 1000.0) else estimatedSampleRateHz
        }
        else -> estimatedSampleRateHz
    }

    private fun evaluateStability(): VibrationEventAndCalibrationTracker.SurfaceStabilityStats? =
        tracker.evaluateStabilityWindow(
            minSamples = MIN_CALIBRATION_SAMPLES,
            minSpanNs = MIN_CALIBRATION_SPAN_NS,
            maxGyroRadPerSec = CALIBRATION_MAX_GYRO_RAD_PER_SEC,
            maxAccelStdMps2 = CALIBRATION_MAX_ACCEL_STD_MPS2,
            minNoiseFloorMps2 = MIN_MEASURED_NOISE_FLOOR_MPS2,
        )

    val currentNoiseFloorSigmaMps2: Float
        get() = noiseFloorSigmaMps2

    private fun applySurfaceCalibration(stats: VibrationEventAndCalibrationTracker.SurfaceStabilityStats) {
        noiseFloorSigmaMps2 = stats.filteredNoiseSigmaMps2
        // HPF already removes gravity/DC; subtracting a transient post-HPF mean permanently biases future readings.
        residualBiasX = 0f
        residualBiasY = 0f
        residualBiasZ = 0f
        pendingCalibration = false
        calibrationStatus = VibrationCalibrationStatus.CALIBRATED
        tracker.consecutiveAboveTrigger = 0
    }

    private fun cutoffForMode(mode: VibrationMode): Double = when (mode) {
        VibrationMode.SEISMOGRAPH -> SEISMOGRAPH_HPF_CUTOFF_HZ
        VibrationMode.MACHINE -> MACHINE_HPF_CUTOFF_HZ
    }

    private fun sanitizeFftSize(size: Int): Int = if (size >= 512) 512 else 256

    companion object {
        const val SEISMOGRAPH_HPF_CUTOFF_HZ: Double = 0.5
        const val SEISMOGRAPH_LPF_CUTOFF_HZ: Double = 20.0
        const val MACHINE_HPF_CUTOFF_HZ: Double = 2.0

        const val DEFAULT_SAMPLE_RATE_HZ: Double = 200.0
        const val DEFAULT_FFT_WINDOW_SIZE: Int = 256
        const val DEFAULT_NOISE_FLOOR_MPS2: Float = 0.03f
        const val MIN_MEASURED_NOISE_FLOOR_MPS2: Float = 0.005f
        const val QUIET_NOISE_THRESHOLD_MPS2: Float = 0.08f

        const val DEFAULT_USER_TRIGGER_THRESHOLD_MPS2: Float = 0.20f
        const val MIN_USER_TRIGGER_MPS2: Float = 0.05f
        const val MAX_USER_TRIGGER_MPS2: Float = 5.0f

        const val CALIBRATION_MAX_GYRO_RAD_PER_SEC: Float = 0.05f
        const val CALIBRATION_MAX_ACCEL_STD_MPS2: Float = 0.15f
        const val HANDLING_GYRO_THRESHOLD_RAD_PER_SEC: Float = 0.25f

        const val MIN_CONSECUTIVE_TRIGGER_SAMPLES: Int = 3
        const val PRE_TRIGGER_WINDOW_NS: Long = 5_000_000_000L

        private const val FS_ESTIMATION_WINDOW_NS: Long = 1_000_000_000L
        private const val RMS_WINDOW_NS: Long = 1_000_000_000L
        private const val PEAK_HOLD_WINDOW_NS: Long = 3_000_000_000L
        private const val CALIBRATION_WINDOW_NS: Long = 2_000_000_000L
        private const val MIN_CALIBRATION_SPAN_NS: Long = 1_850_000_000L
        private const val MIN_CALIBRATION_SAMPLES: Int = 20
        private const val FILTER_WARMUP_NS: Long = 100_000_000L
        private const val POST_TRIGGER_QUIET_NS: Long = 2_000_000_000L
        private const val MAX_EVENT_DURATION_NS: Long = 60_000_000_000L
        private const val TRIGGER_EXIT_HYSTERESIS: Float = 0.6f

        private const val FFT_UPDATE_STRIDE: Int = 16
        private const val MAX_PRE_TRIGGER_SAMPLES: Int = 2_500
        private const val MAX_EVENT_SAMPLES: Int = 15_000
        private const val MAX_MANUAL_RECORDING_SAMPLES: Int = 25_000
        private const val MAX_STORED_EVENTS: Int = 20
    }
}
