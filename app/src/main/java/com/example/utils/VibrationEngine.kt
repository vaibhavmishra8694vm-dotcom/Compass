package com.example.utils

import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.sin
import kotlin.math.sqrt

const val STANDARD_GRAVITY_MPS2: Float = 9.80665f

enum class VibrationMode {
    SEISMOGRAPH,
    MACHINE,
}

enum class VibrationUnit(val symbol: String) {
    MPS2("m/s²"),
    G("g"),
    MM_PER_SEC("mm/s"),
}

enum class VibrationAlertMode {
    SOUND,
    VIBRATE,
    OFF,
}

enum class VibrationCalibrationStatus {
    IDLE,
    HOLD_STILL,
    CALIBRATED,
}

enum class VibrationNoiseLevel {
    QUIET,
    NOISY,
}

/**
 * Modified Mercalli Intensity (MMI) I..XII mapped from Peak Ground Acceleration (PGA, m/s²)
 * following USGS ShakeMap / Wald et al. thresholds.
 */
enum class MmiScale(
    val roman: String,
    val descriptor: String,
    val minPgaMps2: Float,
) {
    I("I", "Not felt", 0f),
    II("II", "Weak", 0.017f),
    III("III", "Weak", 0.060f),
    IV("IV", "Light", 0.137f),
    V("V", "Moderate", 0.382f),
    VI("VI", "Strong", 0.902f),
    VII("VII", "Very strong", 1.765f),
    VIII("VIII", "Severe", 3.334f),
    IX("IX", "Violent", 6.374f),
    X("X", "Extreme", 12.16f),
    XI("XI", "Extreme", 18.0f),
    XII("XII", "Extreme", 25.0f),
}

fun mapPgaToMmi(pgaMps2: Float): MmiScale {
    if (!pgaMps2.isFinite() || pgaMps2 <= 0f) return MmiScale.I
    val levels = MmiScale.entries
    for (i in levels.lastIndex downTo 0) {
        if (pgaMps2 >= levels[i].minPgaMps2) {
            return levels[i]
        }
    }
    return MmiScale.I
}

data class VibrationSample(
    val rawX: Float,
    val rawY: Float,
    val rawZ: Float,
    val timestampNs: Long,
    val angularSpeedRadPerSec: Float = 0f,
    val measuredSampleRateHz: Float = 0f,
)

data class VibrationGraphPoint(
    val timestampNs: Long,
    val ax: Float,
    val ay: Float,
    val az: Float,
    val magnitudeMps2: Float,
)

data class FftBin(
    val frequencyHz: Float,
    val amplitudeMps2: Float,
)

data class VibrationRecordedSample(
    val timestampNs: Long,
    val ax: Float,
    val ay: Float,
    val az: Float,
    val mag: Float,
    val rms: Float,
    val dominantHz: Float,
)

data class VibrationEventRecord(
    val id: Int,
    val triggerTimestampNs: Long,
    val endTimestampNs: Long,
    val peakPgaMps2: Float,
    val mmi: MmiScale,
    val dominantFrequencyHz: Float,
    val samples: List<VibrationRecordedSample>,
)

data class VibrationReading(
    val axMps2: Float = 0f,
    val ayMps2: Float = 0f,
    val azMps2: Float = 0f,
    val magnitudeMps2: Float = 0f,
    val magnitudeG: Float = 0f,
    val rmsMps2: Float = 0f,
    val rmsG: Float = 0f,
    val rmsVelocityMmPerSec: Float = 0f,
    val peakWindowMps2: Float = 0f,
    val peakToPeakMps2: Float = 0f,
    val peakHold3sMps2: Float = 0f,
    val crestFactor: Float = 0f,
    val dominantFrequencyHz: Float = 0f,
    val spectrum: List<FftBin> = emptyList(),
    val sampleRateHz: Float = 100f,
    val noiseFloorSigmaMps2: Float = VibrationEngine.DEFAULT_NOISE_FLOOR_MPS2,
    val noiseLevel: VibrationNoiseLevel = VibrationNoiseLevel.QUIET,
    val effectiveTriggerThresholdMps2: Float = VibrationEngine.DEFAULT_USER_TRIGGER_THRESHOLD_MPS2,
    val pgaMps2: Float = 0f,
    val mmi: MmiScale = MmiScale.I,
    val isTriggered: Boolean = false,
    val triggerEventCount: Int = 0,
    val isHandlingMotion: Boolean = false,
    val calibrationStatus: VibrationCalibrationStatus = VibrationCalibrationStatus.IDLE,
    val mode: VibrationMode = VibrationMode.SEISMOGRAPH,
    val timestampNs: Long = 0L,
)

/**
 * Formats recorded vibration samples into a standards-compliant CSV string with header:
 * `timestamp_ns,ax,ay,az,mag,rms,dominant_hz`.
 */
fun formatVibrationSamplesToCsv(samples: List<VibrationRecordedSample>): String {
    val sb = StringBuilder(samples.size * 64 + 64)
    sb.append("timestamp_ns,ax,ay,az,mag,rms,dominant_hz\n")
    for (s in samples) {
        sb.append(s.timestampNs).append(',')
            .append(String.format(Locale.US, "%.5f", s.ax)).append(',')
            .append(String.format(Locale.US, "%.5f", s.ay)).append(',')
            .append(String.format(Locale.US, "%.5f", s.az)).append(',')
            .append(String.format(Locale.US, "%.5f", s.mag)).append(',')
            .append(String.format(Locale.US, "%.5f", s.rms)).append(',')
            .append(String.format(Locale.US, "%.2f", s.dominantHz)).append('\n')
    }
    return sb.toString()
}

/**
 * 2nd-order Butterworth biquad filter (Direct Form II Transposed) supporting High-Pass and
 * Low-Pass responses with dynamic sampling-rate coefficient updates and smooth first-sample
 * DC steady-state initialization.
 */
class ButterworthBiquad(
    private val isHighPass: Boolean,
    private var cutoffHz: Double,
    sampleRateHz: Double = 200.0,
) {
    private var lastSampleRateHz: Double = sampleRateHz.coerceIn(10.0, 2000.0)
    private var b0: Double = 1.0
    private var b1: Double = 0.0
    private var b2: Double = 0.0
    private var a1: Double = 0.0
    private var a2: Double = 0.0

    private var z1: Double = 0.0
    private var z2: Double = 0.0
    private var initialized: Boolean = false
    private var bypass: Boolean = false

    init {
        recomputeCoefficients(lastSampleRateHz)
    }

    fun configure(newCutoffHz: Double, sampleRateHz: Double, resetState: Boolean = false) {
        val clampedFs = sampleRateHz.coerceIn(10.0, 2000.0)
        val cutoffChanged = abs(newCutoffHz - cutoffHz) > 1e-6
        val fsChangedSignificantly = abs(clampedFs - lastSampleRateHz) / lastSampleRateHz > 0.02
        if (cutoffChanged || fsChangedSignificantly) {
            cutoffHz = newCutoffHz
            lastSampleRateHz = clampedFs
            recomputeCoefficients(clampedFs)
        }
        if (resetState) {
            reset()
        }
    }

    fun reset() {
        z1 = 0.0
        z2 = 0.0
        initialized = false
    }

    fun process(input: Double): Double {
        if (!input.isFinite()) return 0.0
        if (bypass) return input

        if (!initialized) {
            initialized = true
            if (isHighPass) {
                // Pre-load DC steady state so static gravity at startup settles immediately without transient spike
                z1 = -b0 * input
                z2 = b2 * input
            } else {
                // Low-pass unity DC gain steady state: y = input
                z1 = (1.0 - b0) * input
                z2 = (b2 - a2) * input
            }
        }

        val y = b0 * input + z1
        z1 = b1 * input - a1 * y + z2
        z2 = b2 * input - a2 * y
        return y
    }

    private fun recomputeCoefficients(fs: Double) {
        val nyquistLimit = 0.45 * fs
        if (!isHighPass && cutoffHz >= nyquistLimit) {
            bypass = true
            b0 = 1.0
            b1 = 0.0
            b2 = 0.0
            a1 = 0.0
            a2 = 0.0
            return
        }
        bypass = false
        val safeFc = cutoffHz.coerceIn(0.05, nyquistLimit)
        val w0 = 2.0 * PI * safeFc / fs
        val cosW0 = cos(w0)
        val sinW0 = sin(w0)
        val alpha = sinW0 / SQRT_2 // Butterworth Q = 1 / sqrt(2)

        val rawB0: Double
        val rawB1: Double
        val rawB2: Double
        if (isHighPass) {
            rawB0 = (1.0 + cosW0) * 0.5
            rawB1 = -(1.0 + cosW0)
            rawB2 = (1.0 + cosW0) * 0.5
        } else {
            rawB0 = (1.0 - cosW0) * 0.5
            rawB1 = 1.0 - cosW0
            rawB2 = (1.0 - cosW0) * 0.5
        }
        val a0 = 1.0 + alpha
        b0 = rawB0 / a0
        b1 = rawB1 / a0
        b2 = rawB2 / a0
        a1 = (-2.0 * cosW0) / a0
        a2 = (1.0 - alpha) / a0
    }

    private companion object {
        val SQRT_2 = sqrt(2.0)
    }
}

/**
 * Pure Kotlin in-place Radix-2 Cooley-Tukey Fast Fourier Transform (power-of-two length).
 */
fun computeRadix2Fft(real: DoubleArray, imag: DoubleArray) {
    val n = real.size
    require(n == imag.size && n > 0 && (n and (n - 1)) == 0) {
        "FFT size must be a positive power of two (got $n)"
    }

    // Bit-reversal permutation
    var j = 0
    for (i in 1 until n) {
        var bit = n shr 1
        while (j and bit != 0) {
            j = j xor bit
            bit = bit shr 1
        }
        j = j xor bit
        if (i < j) {
            val tmpR = real[i]
            real[i] = real[j]
            real[j] = tmpR
            val tmpI = imag[i]
            imag[i] = imag[j]
            imag[j] = tmpI
        }
    }

    // Iterative Cooley-Tukey butterflies
    var len = 2
    while (len <= n) {
        val halfLen = len shr 1
        val ang = -2.0 * PI / len.toDouble()
        val wStepReal = cos(ang)
        val wStepImag = sin(ang)
        var i = 0
        while (i < n) {
            var wReal = 1.0
            var wImag = 0.0
            for (k in 0 until halfLen) {
                val uReal = real[i + k]
                val uImag = imag[i + k]
                val vIdx = i + k + halfLen
                val vReal = real[vIdx] * wReal - imag[vIdx] * wImag
                val vImag = real[vIdx] * wImag + imag[vIdx] * wReal

                real[i + k] = uReal + vReal
                imag[i + k] = uImag + vImag
                real[vIdx] = uReal - vReal
                imag[vIdx] = uImag - vImag

                val nextWReal = wReal * wStepReal - wImag * wStepImag
                wImag = wReal * wStepImag + wImag * wStepReal
                wReal = nextWReal
            }
            i += len
        }
        len = len shl 1
    }
}

data class FftAnalysisResult(
    val dominantFrequencyHz: Float,
    val rmsVelocityMmPerSec: Float,
    val spectrum: List<FftBin>,
)

/**
 * Computes a rotation-invariant 3-axis combined power spectrum using a periodic Hann window
 * and Radix-2 FFT on each signed axis `(ax, ay, az)` so that vector magnitude rectification
 * never doubles the fundamental frequency.
 *
 * Also computes:
 * - Parabolic-interpolated [FftAnalysisResult.dominantFrequencyHz]
 * - Parseval frequency-domain integrated [FftAnalysisResult.rmsVelocityMmPerSec] (ISO 10816 / 20816)
 */
fun computeCombinedAxisSpectrum(
    ax: DoubleArray,
    ay: DoubleArray,
    az: DoubleArray,
    sampleRateHz: Double,
    minFreqHz: Double,
    maxFreqHz: Double = sampleRateHz * 0.5,
): FftAnalysisResult {
    val n = ax.size
    if (n < 16 || (n and (n - 1)) != 0 || ay.size != n || az.size != n || sampleRateHz <= 0.0) {
        return FftAnalysisResult(0f, 0f, emptyList())
    }

    val rx = DoubleArray(n)
    val ix = DoubleArray(n)
    val ry = DoubleArray(n)
    val iy = DoubleArray(n)
    val rz = DoubleArray(n)
    val iz = DoubleArray(n)

    var sumW = 0.0
    var sumW2 = 0.0
    for (i in 0 until n) {
        val w = 0.5 * (1.0 - cos(2.0 * PI * i.toDouble() / n.toDouble()))
        sumW += w
        sumW2 += w * w
        rx[i] = ax[i] * w
        ry[i] = ay[i] * w
        rz[i] = az[i] * w
    }

    computeRadix2Fft(rx, ix)
    computeRadix2Fft(ry, iy)
    computeRadix2Fft(rz, iz)

    val halfN = n / 2
    val binWidthHz = sampleRateHz / n.toDouble()
    val ampScale = 2.0 / sumW
    val parsevalRmsScale = 2.0 / (n.toDouble() * sumW2)

    val amplitudes = DoubleArray(halfN + 1)
    val bins = ArrayList<FftBin>(halfN)
    var bestBin = -1
    var bestAmp = 0.0
    var sumVelRmsSq = 0.0

    for (k in 1 until halfN) {
        val freq = k * binWidthHz
        val powerRaw = (rx[k] * rx[k] + ix[k] * ix[k]) +
            (ry[k] * ry[k] + iy[k] * iy[k]) +
            (rz[k] * rz[k] + iz[k] * iz[k])
        val ampPeak = sqrt(powerRaw) * ampScale
        amplitudes[k] = ampPeak

        if (freq >= minFreqHz && freq <= maxFreqHz) {
            bins.add(FftBin(frequencyHz = freq.toFloat(), amplitudeMps2 = ampPeak.toFloat()))
            if (ampPeak > bestAmp) {
                bestAmp = ampPeak
                bestBin = k
            }
            // Frequency-domain velocity integration: V_rms^2(f) = A_rms^2(f) / (2 * pi * f)^2
            val aRmsSq = powerRaw * parsevalRmsScale
            val omega = 2.0 * PI * freq
            sumVelRmsSq += aRmsSq / (omega * omega)
        }
    }

    val dominantHz = if (bestBin in 1 until halfN && bestAmp > DOMINANT_MIN_AMPLITUDE_MPS2) {
        // Parabolic interpolation on log amplitude around peak bin for sub-bin accuracy
        val left = amplitudes[bestBin - 1]
        val center = amplitudes[bestBin]
        val right = amplitudes[bestBin + 1]
        val delta = if (left > 1e-9 && center > 1e-9 && right > 1e-9) {
            val l = ln(left)
            val c = ln(center)
            val r = ln(right)
            val denom = l - 2.0 * c + r
            if (abs(denom) > 1e-9) (0.5 * (l - r) / denom).coerceIn(-0.5, 0.5) else 0.0
        } else {
            0.0
        }
        ((bestBin + delta) * binWidthHz).toFloat().coerceAtLeast(0f)
    } else {
        0f
    }

    val rmsVelMmPerSec = (sqrt(sumVelRmsSq) * 1000.0).toFloat()
    return FftAnalysisResult(
        dominantFrequencyHz = dominantHz,
        rmsVelocityMmPerSec = if (rmsVelMmPerSec.isFinite()) rmsVelMmPerSec else 0f,
        spectrum = bins,
    )
}

private const val DOMINANT_MIN_AMPLITUDE_MPS2 = 0.002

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

    private data class StabilitySample(
        val timestampNs: Long,
        val rawMag: Float,
        val filteredAx: Float,
        val filteredAy: Float,
        val filteredAz: Float,
        val filteredMag: Float,
        val angularSpeedRadPerSec: Float,
    )

    // 2nd-order Butterworth High-Pass filters (X, Y, Z)
    private val hpfX = ButterworthBiquad(isHighPass = true, cutoffHz = cutoffForMode(mode))
    private val hpfY = ButterworthBiquad(isHighPass = true, cutoffHz = cutoffForMode(mode))
    private val hpfZ = ButterworthBiquad(isHighPass = true, cutoffHz = cutoffForMode(mode))

    // 2nd-order Butterworth Low-Pass filters (X, Y, Z) for Seismograph 20 Hz upper cutoff
    private val lpfX = ButterworthBiquad(isHighPass = false, cutoffHz = SEISMOGRAPH_LPF_CUTOFF_HZ)
    private val lpfY = ButterworthBiquad(isHighPass = false, cutoffHz = SEISMOGRAPH_LPF_CUTOFF_HZ)
    private val lpfZ = ButterworthBiquad(isHighPass = false, cutoffHz = SEISMOGRAPH_LPF_CUTOFF_HZ)

    // Sliding windows
    private val timestampWindowNs = ArrayDeque<Long>()
    private val rmsWindow = ArrayDeque<WindowEntry>()
    private val peakHoldWindow = ArrayDeque<PeakEntry>()
    private val stabilityWindow = ArrayDeque<StabilitySample>()
    private val preTriggerRing = ArrayDeque<VibrationRecordedSample>()

    // FFT circular sample buffers
    private val fftAx = ArrayDeque<Double>()
    private val fftAy = ArrayDeque<Double>()
    private val fftAz = ArrayDeque<Double>()
    private var samplesSinceLastFft: Int = 0
    private var cachedFft: FftAnalysisResult = FftAnalysisResult(0f, 0f, emptyList())

    // State & calibration
    private var lastTimestampNs: Long? = null
    private var firstTimestampNs: Long? = null
    private var estimatedSampleRateHz: Double = DEFAULT_SAMPLE_RATE_HZ
    private var noiseFloorSigmaMps2: Float = DEFAULT_NOISE_FLOOR_MPS2
    private var residualBiasX: Float = 0f
    private var residualBiasY: Float = 0f
    private var residualBiasZ: Float = 0f
    private var pendingCalibration: Boolean = false
    private var calibrationStatus: VibrationCalibrationStatus = VibrationCalibrationStatus.IDLE

    // Triggering & event recording
    private var consecutiveAboveTrigger: Int = 0
    private var isTriggered: Boolean = false
    private var triggerEventCount: Int = 0
    private var quietSinceNs: Long? = null
    private var activeEventTriggerNs: Long = 0L
    private var activeEventPeakPga: Float = 0f
    private var activeEventDominantHz: Float = 0f
    private var activeEventSamples: MutableList<VibrationRecordedSample>? = null

    private val _recordedEvents = ArrayDeque<VibrationEventRecord>()
    val recordedEvents: List<VibrationEventRecord>
        get() = _recordedEvents.toList()

    // Optional manual recording session (for machine diagnostics or continuous logging)
    private var isManualRecording: Boolean = false
    private val manualRecordingSamples = ArrayList<VibrationRecordedSample>()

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
        consecutiveAboveTrigger = 0
        isTriggered = false
        quietSinceNs = null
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

    fun startManualRecording() {
        manualRecordingSamples.clear()
        // Include up to 5 seconds of pre-buffer when starting manual capture
        manualRecordingSamples.addAll(preTriggerRing)
        isManualRecording = true
    }

    fun stopManualRecording(): List<VibrationRecordedSample> {
        isManualRecording = false
        return manualRecordingSamples.toList()
    }

    fun getCurrentManualRecordingSnapshot(): List<VibrationRecordedSample> =
        manualRecordingSamples.toList()

    fun getPreTriggerBufferSnapshot(): List<VibrationRecordedSample> =
        preTriggerRing.toList()

    fun getActiveEventSamplesSnapshot(): List<VibrationRecordedSample> =
        activeEventSamples?.toList() ?: emptyList()

    fun clearRecordedEvents() {
        _recordedEvents.clear()
    }

    /**
     * Stability-gated "Calibrate / Zero Surface" action.
     *
     * Accepts only when the phone has been stationary for at least 2 continuous seconds:
     * `angularSpeed < 0.05 rad/s` and acceleration standard deviation `< 0.15 m/s²`.
     * Otherwise enters [VibrationCalibrationStatus.HOLD_STILL] and rejects bad data.
     */
    fun calibrateSurface(): Boolean {
        val stats = evaluateStabilityWindow()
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
        stabilityWindow.clear()
        preTriggerRing.clear()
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
        consecutiveAboveTrigger = 0
        isTriggered = false
        triggerEventCount = 0
        quietSinceNs = null
        activeEventSamples = null
        _recordedEvents.clear()
        isManualRecording = false
        manualRecordingSamples.clear()
    }

    fun processSample(sample: VibrationSample): VibrationReading? {
        if (!sample.rawX.isFinite() || !sample.rawY.isFinite() || !sample.rawZ.isFinite()) {
            return null
        }

        val nowNs = sample.timestampNs
        val prevNs = lastTimestampNs
        if (prevNs != null && nowNs <= prevNs) {
            return null
        }
        if (firstTimestampNs == null) {
            firstTimestampNs = nowNs
        }
        lastTimestampNs = nowNs

        // 1. Dynamic sampling rate fs (Hz) from sliding window of hardware timestamps
        timestampWindowNs.addLast(nowNs)
        while (timestampWindowNs.size > 2 &&
            (nowNs - timestampWindowNs.first()) > FS_ESTIMATION_WINDOW_NS
        ) {
            timestampWindowNs.removeFirst()
        }
        val measuredFs = when {
            sample.measuredSampleRateHz.isFinite() && sample.measuredSampleRateHz in 10f..1000f -> {
                sample.measuredSampleRateHz.toDouble()
            }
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
        estimatedSampleRateHz = measuredFs

        // Keep Butterworth biquads tuned to dynamic fs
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

        val ax = (fx.toFloat() - residualBiasX)
        val ay = (fy.toFloat() - residualBiasY)
        val az = (fz.toFloat() - residualBiasZ)
        val magMps2 = sqrt(ax * ax + ay * ay + az * az)
        val magG = magMps2 / STANDARD_GRAVITY_MPS2

        val angularSpeed = if (sample.angularSpeedRadPerSec.isFinite()) {
            abs(sample.angularSpeedRadPerSec)
        } else {
            0f
        }
        val isHandlingMotion = angularSpeed > HANDLING_GYRO_THRESHOLD_RAD_PER_SEC

        // 3. 2-second stability window for surface calibration & noise floor estimation
        val rawMag = sqrt(
            sample.rawX * sample.rawX +
                sample.rawY * sample.rawY +
                sample.rawZ * sample.rawZ,
        )
        stabilityWindow.addLast(
            StabilitySample(
                timestampNs = nowNs,
                rawMag = rawMag,
                filteredAx = fx.toFloat(),
                filteredAy = fy.toFloat(),
                filteredAz = fz.toFloat(),
                filteredMag = magMps2,
                angularSpeedRadPerSec = angularSpeed,
            ),
        )
        while (stabilityWindow.size > 1 &&
            (nowNs - stabilityWindow.first().timestampNs) > CALIBRATION_WINDOW_NS
        ) {
            stabilityWindow.removeFirst()
        }

        if (pendingCalibration) {
            val stats = evaluateStabilityWindow()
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
        val pgaMps2 = peakHold3s
        val mmi = mapPgaToMmi(pgaMps2)

        // 6. Radix-2 Hann-windowed 3-axis FFT (updated periodically & as soon as full)
        fftAx.addLast(ax.toDouble())
        fftAy.addLast(ay.toDouble())
        fftAz.addLast(az.toDouble())
        while (fftAx.size > fftWindowSize) fftAx.removeFirst()
        while (fftAy.size > fftWindowSize) fftAy.removeFirst()
        while (fftAz.size > fftWindowSize) fftAz.removeFirst()

        samplesSinceLastFft++
        val shouldComputeFft = fftAx.size == fftWindowSize &&
            (cachedFft.spectrum.isEmpty() || samplesSinceLastFft >= FFT_UPDATE_STRIDE)
        if (shouldComputeFft) {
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

        // 7. Maintain 5-second pre-trigger ring buffer continuously in memory
        preTriggerRing.addLast(recordedSample)
        while (preTriggerRing.size > 1 &&
            (nowNs - preTriggerRing.first().timestampNs) > PRE_TRIGGER_WINDOW_NS
        ) {
            preTriggerRing.removeFirst()
        }
        while (preTriggerRing.size > MAX_PRE_TRIGGER_SAMPLES) {
            preTriggerRing.removeFirst()
        }

        if (isManualRecording) {
            if (manualRecordingSamples.size < MAX_MANUAL_RECORDING_SAMPLES) {
                manualRecordingSamples.add(recordedSample)
            }
        }

        // 8. Adaptive trigger threshold T = max(5 * sigma_noise, userThreshold) with 3-sample rule
        val effectiveThreshold = max(5f * noiseFloorSigmaMps2, userTriggerThresholdMps2)
        val pastWarmup = (nowNs - (firstTimestampNs ?: nowNs)) >= FILTER_WARMUP_NS

        if (isHandlingMotion) {
            // Handling / pickup rejection: do not fire new triggers while rotating/handling phone
            consecutiveAboveTrigger = 0
        } else if (!isTriggered) {
            if (pastWarmup && magMps2 > effectiveThreshold) {
                consecutiveAboveTrigger++
                if (consecutiveAboveTrigger >= MIN_CONSECUTIVE_TRIGGER_SAMPLES) {
                    isTriggered = true
                    triggerEventCount++
                    quietSinceNs = null
                    activeEventTriggerNs = nowNs
                    activeEventPeakPga = magMps2
                    activeEventDominantHz = cachedFft.dominantFrequencyHz
                    // Capture full 5-second pre-trigger buffer + current sample
                    val eventBuf = ArrayList<VibrationRecordedSample>(preTriggerRing.size + 256)
                    eventBuf.addAll(preTriggerRing)
                    activeEventSamples = eventBuf
                }
            } else {
                consecutiveAboveTrigger = 0
            }
        } else {
            val eventBuf = activeEventSamples
            if (eventBuf != null && eventBuf.size < MAX_EVENT_SAMPLES) {
                eventBuf.add(recordedSample)
            }
            if (magMps2 > activeEventPeakPga) {
                activeEventPeakPga = magMps2
            }
            if (cachedFft.dominantFrequencyHz > 0f) {
                activeEventDominantHz = cachedFft.dominantFrequencyHz
            }

            val belowExit = magMps2 < effectiveThreshold * TRIGGER_EXIT_HYSTERESIS
            if (belowExit) {
                val quietStart = quietSinceNs ?: nowNs.also { quietSinceNs = it }
                val quietDuration = nowNs - quietStart
                val totalDuration = nowNs - activeEventTriggerNs
                if (quietDuration >= POST_TRIGGER_QUIET_NS || totalDuration >= MAX_EVENT_DURATION_NS) {
                    finalizeActiveEvent(nowNs)
                }
            } else {
                quietSinceNs = null
                if ((nowNs - activeEventTriggerNs) >= MAX_EVENT_DURATION_NS) {
                    finalizeActiveEvent(nowNs)
                }
            }
        }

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
            pgaMps2 = pgaMps2,
            mmi = mmi,
            isTriggered = isTriggered,
            triggerEventCount = triggerEventCount,
            isHandlingMotion = isHandlingMotion,
            calibrationStatus = calibrationStatus,
            mode = mode,
            timestampNs = nowNs,
        )
    }

    private fun finalizeActiveEvent(endTimestampNs: Long) {
        val captured = activeEventSamples
        if (captured != null && captured.isNotEmpty()) {
            val record = VibrationEventRecord(
                id = triggerEventCount,
                triggerTimestampNs = activeEventTriggerNs,
                endTimestampNs = endTimestampNs,
                peakPgaMps2 = activeEventPeakPga,
                mmi = mapPgaToMmi(activeEventPeakPga),
                dominantFrequencyHz = activeEventDominantHz,
                samples = captured.toList(),
            )
            _recordedEvents.addFirst(record)
            while (_recordedEvents.size > MAX_STORED_EVENTS) {
                _recordedEvents.removeLast()
            }
        }
        activeEventSamples = null
        isTriggered = false
        consecutiveAboveTrigger = 0
        quietSinceNs = null
    }

    private data class SurfaceStabilityStats(
        val rawMagStdDevMps2: Float,
        val filteredNoiseSigmaMps2: Float,
        val meanFilteredAx: Float,
        val meanFilteredAy: Float,
        val meanFilteredAz: Float,
        val maxAngularSpeedRadPerSec: Float,
        val isSteady: Boolean,
    )

    private fun evaluateStabilityWindow(): SurfaceStabilityStats? {
        val n = stabilityWindow.size
        if (n < MIN_CALIBRATION_SAMPLES) return null
        val spanNs = stabilityWindow.last().timestampNs - stabilityWindow.first().timestampNs
        if (spanNs < MIN_CALIBRATION_SPAN_NS) return null

        var sumRaw = 0.0
        var sumFx = 0.0
        var sumFy = 0.0
        var sumFz = 0.0
        var sumFilteredMagSq = 0.0
        var maxGyro = 0f

        for (s in stabilityWindow) {
            sumRaw += s.rawMag.toDouble()
            sumFx += s.filteredAx.toDouble()
            sumFy += s.filteredAy.toDouble()
            sumFz += s.filteredAz.toDouble()
            sumFilteredMagSq += (s.filteredMag * s.filteredMag).toDouble()
            if (s.angularSpeedRadPerSec > maxGyro) maxGyro = s.angularSpeedRadPerSec
        }
        val count = n.toDouble()
        val meanRaw = sumRaw / count

        var sumSqRawDiff = 0.0
        for (s in stabilityWindow) {
            val d = s.rawMag.toDouble() - meanRaw
            sumSqRawDiff += d * d
        }
        val rawStd = sqrt(sumSqRawDiff / count).toFloat()
        val filteredRmsNoise = sqrt(sumFilteredMagSq / count).toFloat()

        val steady = maxGyro < CALIBRATION_MAX_GYRO_RAD_PER_SEC &&
            rawStd < CALIBRATION_MAX_ACCEL_STD_MPS2

        return SurfaceStabilityStats(
            rawMagStdDevMps2 = rawStd,
            filteredNoiseSigmaMps2 = filteredRmsNoise.coerceAtLeast(MIN_MEASURED_NOISE_FLOOR_MPS2),
            meanFilteredAx = (sumFx / count).toFloat(),
            meanFilteredAy = (sumFy / count).toFloat(),
            meanFilteredAz = (sumFz / count).toFloat(),
            maxAngularSpeedRadPerSec = maxGyro,
            isSteady = steady,
        )
    }

    private fun applySurfaceCalibration(stats: SurfaceStabilityStats) {
        noiseFloorSigmaMps2 = stats.filteredNoiseSigmaMps2
        residualBiasX = stats.meanFilteredAx
        residualBiasY = stats.meanFilteredAy
        residualBiasZ = stats.meanFilteredAz
        pendingCalibration = false
        calibrationStatus = VibrationCalibrationStatus.CALIBRATED
        consecutiveAboveTrigger = 0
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
