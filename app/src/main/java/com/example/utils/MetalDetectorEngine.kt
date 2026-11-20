package com.example.utils

import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * Sensitivity presets for the Metal / EMF Detector.
 * [fullScaleDeltaUt] is the magnetic field delta (in microtesla) that maps to signal level 100.
 */
enum class MetalDetectorSensitivity(val fullScaleDeltaUt: Float) {
    LOW(20f),
    MEDIUM(10f),
    HIGH(5f),
}

/**
 * Single raw 3-axis magnetometer sample in microtesla (uT) with a monotonic timestamp in milliseconds.
 */
data class MagneticSample(
    val xUt: Float,
    val yUt: Float,
    val zUt: Float,
    val timestampMillis: Long,
) {
    val magnitudeUt: Float
        get() = sqrt(xUt * xUt + yUt * yUt + zUt * zUt)
}

/**
 * Processed point stored in memory only for rendering the live scrolling Canvas graph.
 */
data class MetalGraphPoint(
    val timestampMillis: Long,
    val deltaUt: Float,
    val deltaXUt: Float,
    val deltaYUt: Float,
    val deltaZUt: Float,
)

/**
 * Output snapshot produced by [MetalDetectorEngine] for each magnetometer sample.
 */
data class MetalDetectorReading(
    val magnitudeUt: Float = 0f,
    val baselineUt: Float = 0f,
    val rawDeltaUt: Float = 0f,
    val deltaUt: Float = 0f,
    val smoothedDeltaUt: Float = 0f,
    val signalLevel: Int = 0,
    val deltaXUt: Float = 0f,
    val deltaYUt: Float = 0f,
    val deltaZUt: Float = 0f,
    val peakHoldDeltaUt: Float = 0f,
    val isFluctuatingAcHint: Boolean = false,
    val isBaselineCalibrated: Boolean = false,
    val timestampMillis: Long = 0L,
)

/**
 * Pure audio/haptic rhythm parameters derived monotonically from [signalLevel] (0..100).
 */
data class MetalBeepParameters(
    val shouldSound: Boolean,
    val isContinuous: Boolean,
    val intervalMillis: Long,
    val pitchHz: Float,
    val pulseDurationMillis: Int,
)

/**
 * Pure function mapping signal level (0..100) to beep interval and pitch.
 *
 * Monotonic guarantees:
 * - Level 0: silent (`shouldSound = false`).
 * - Levels 1..91: pulsed beep where stronger signal strictly decreases [intervalMillis]
 *   and strictly increases [pitchHz].
 * - Levels 92..100: continuous tone (`isContinuous = true`, `intervalMillis = 0`) with
 *   [pitchHz] continuing to climb smoothly.
 */
fun computeMetalBeepParameters(signalLevel: Int): MetalBeepParameters {
    val clamped = signalLevel.coerceIn(0, 100)
    if (clamped <= 0) {
        return MetalBeepParameters(
            shouldSound = false,
            isContinuous = false,
            intervalMillis = Long.MAX_VALUE,
            pitchHz = 0f,
            pulseDurationMillis = 0,
        )
    }

    if (clamped >= CONTINUOUS_TONE_LEVEL_THRESHOLD) {
        val frac = (clamped - CONTINUOUS_TONE_LEVEL_THRESHOLD).toFloat() /
            (100 - CONTINUOUS_TONE_LEVEL_THRESHOLD).toFloat()
        val pitchHz = 1400f + frac * 220f
        return MetalBeepParameters(
            shouldSound = true,
            isContinuous = true,
            intervalMillis = 0L,
            pitchHz = pitchHz,
            pulseDurationMillis = 120,
        )
    }

    // Normalized [0, 1] over levels 1..91
    val t = (clamped - 1).toFloat() / (CONTINUOUS_TONE_LEVEL_THRESHOLD - 2).toFloat()
    // Nonlinear curve: gentle slow ticks at low levels, accelerating smoothly near high levels
    val curved = (1.0 - t.toDouble()).pow(1.35)
    val intervalMs = (MIN_BEEP_INTERVAL_MS + (MAX_BEEP_INTERVAL_MS - MIN_BEEP_INTERVAL_MS) * curved)
        .roundToLongCompat()
        .coerceIn(MIN_BEEP_INTERVAL_MS, MAX_BEEP_INTERVAL_MS)
    val pitchHz = MIN_BEEP_PITCH_HZ + (MAX_PULSED_PITCH_HZ - MIN_BEEP_PITCH_HZ) * t
    val pulseDurationMs = (60f - 18f * t).roundToInt().coerceIn(40, 60)

    return MetalBeepParameters(
        shouldSound = true,
        isContinuous = false,
        intervalMillis = intervalMs,
        pitchHz = pitchHz,
        pulseDurationMillis = pulseDurationMs,
    )
}

private fun Double.roundToLongCompat(): Long = kotlin.math.round(this).toLong()

private const val CONTINUOUS_TONE_LEVEL_THRESHOLD = 92
private const val MIN_BEEP_INTERVAL_MS = 75L
private const val MAX_BEEP_INTERVAL_MS = 900L
private const val MIN_BEEP_PITCH_HZ = 440f
private const val MAX_PULSED_PITCH_HZ = 1360f

/**
 * Pure, deterministic magnetic anomaly & EMF signal processor (zero Android dependencies).
 *
 * Processing stages:
 * 1. **Baseline calibration**: Averages the last 1.5 s of samples when opened or when
 *    [calibrateHere] is called. While the field stays quiet (no active metal anomaly or AC
 *    fluctuation), applies a very slow drift correction so gradual phone thermal/sensor drift
 *    does not trigger false alarms.
 * 2. **Noise floor & delta**: Computes `abs(magnitude - baseline)` and zeroes tiny fluctuations
 *    below [noiseFloorUt] (~0.5 uT). Also exposes signed per-axis deltas (x, y, z) for the graph.
 * 3. **Fast-attack / slow-release smoothing**: Exponential filter that jumps upward quickly on a
 *    spike and decays gently afterward for readable gauge and audio feedback.
 * 4. **Sensitivity scaling**: Maps `smoothedDeltaUt` to `0..100` using [sensitivity.fullScaleDeltaUt].
 * 5. **Peak hold**: Tracks the highest delta observed in the last 3 seconds.
 * 6. **AC wire fluctuation hint**: Flags rapid oscillations with high variance and a near-zero
 *    average offset around baseline (distinguishing fluctuating EMF from a steady magnet/nail).
 */
class MetalDetectorEngine(
    sensitivity: MetalDetectorSensitivity = MetalDetectorSensitivity.MEDIUM,
    private val noiseFloorUt: Float = DEFAULT_NOISE_FLOOR_UT,
) {
    var sensitivity: MetalDetectorSensitivity = sensitivity
        private set

    // Rolling 1.5 s window of recent raw samples used whenever calibrateHere() is triggered
    private val recentSamples = ArrayDeque<MagneticSample>()

    // Rolling 3.0 s window for peak-hold delta tracking
    private data class TimestampedValue(val timestampMillis: Long, val value: Float)
    private val peakWindow = ArrayDeque<TimestampedValue>()

    // Rolling 1.0 s window of signed magnitude deltas for AC fluctuation variance analysis
    private val fluctuationWindow = ArrayDeque<TimestampedValue>()

    private var baselineMagnitudeUt: Float = 0f
    private var baselineXUt: Float = 0f
    private var baselineYUt: Float = 0f
    private var baselineZUt: Float = 0f
    private var isCalibrated: Boolean = false
    private var initialCalibrationStartMs: Long? = null
    private var isInitialCalibrationLocked: Boolean = false

    private var smoothedDeltaUt: Float = 0f
    private var lastTimestampMillis: Long? = null

    fun setSensitivity(newSensitivity: MetalDetectorSensitivity) {
        sensitivity = newSensitivity
    }

    /**
     * Zeroes the baseline using the average of the last 1.5 seconds of samples.
     * If no samples have arrived yet, marks the engine to calibrate on the next incoming samples.
     */
    fun calibrateHere() {
        smoothedDeltaUt = 0f
        peakWindow.clear()
        fluctuationWindow.clear()
        if (recentSamples.isNotEmpty()) {
            applyBaselineAverage(recentSamples)
            isInitialCalibrationLocked = true
        } else {
            isCalibrated = false
            initialCalibrationStartMs = null
            isInitialCalibrationLocked = false
        }
    }

    /**
     * Resets all internal filters and buffers (used when re-entering the screen).
     */
    fun reset() {
        recentSamples.clear()
        peakWindow.clear()
        fluctuationWindow.clear()
        baselineMagnitudeUt = 0f
        baselineXUt = 0f
        baselineYUt = 0f
        baselineZUt = 0f
        isCalibrated = false
        initialCalibrationStartMs = null
        isInitialCalibrationLocked = false
        smoothedDeltaUt = 0f
        lastTimestampMillis = null
    }

    /**
     * Feeds a single 3-axis magnetometer sample (in uT) and returns the updated [MetalDetectorReading].
     * Non-finite samples are safely ignored.
     */
    fun processSample(sample: MagneticSample): MetalDetectorReading? {
        if (!sample.xUt.isFinite() || !sample.yUt.isFinite() || !sample.zUt.isFinite()) {
            return null
        }

        val nowMs = sample.timestampMillis
        val prevMs = lastTimestampMillis
        val dtMs = if (prevMs != null && nowMs > prevMs) {
            (nowMs - prevMs).coerceAtMost(MAX_DT_MS)
        } else {
            DEFAULT_DT_MS
        }
        if (prevMs != null && nowMs < prevMs) {
            // Ignore out-of-order timestamps
            return null
        }
        lastTimestampMillis = nowMs

        // Maintain rolling 1.5 s sample buffer for on-demand "Calibrate here"
        recentSamples.addLast(sample)
        while (recentSamples.isNotEmpty() && (nowMs - recentSamples.first().timestampMillis) > BASELINE_WINDOW_MS) {
            recentSamples.removeFirst()
        }

        val magnitudeUt = sample.magnitudeUt

        // Initial auto-calibration over the first 1.5 s when the tool opens
        if (!isCalibrated) {
            initialCalibrationStartMs = nowMs
            applyBaselineAverage(recentSamples)
        } else if (!isInitialCalibrationLocked) {
            val startMs = initialCalibrationStartMs ?: nowMs
            val elapsed = nowMs - startMs
            val deviationFromCurrentBaseline = abs(magnitudeUt - baselineMagnitudeUt)
            // Continue averaging during the opening 1.5 s window while readings remain calm
            if (elapsed <= BASELINE_WINDOW_MS && deviationFromCurrentBaseline <= QUIET_DRIFT_THRESHOLD_UT * 2f) {
                applyBaselineAverage(recentSamples)
            } else {
                isInitialCalibrationLocked = true
            }
        }

        val signedDeltaUt = magnitudeUt - baselineMagnitudeUt
        val rawAbsDeltaUt = abs(signedDeltaUt)

        // Update 1.0 s fluctuation buffer before drift decision so oscillating fields do not drift baseline
        fluctuationWindow.addLast(TimestampedValue(nowMs, signedDeltaUt))
        while (fluctuationWindow.isNotEmpty() && (nowMs - fluctuationWindow.first().timestampMillis) > FLUCTUATION_WINDOW_MS) {
            fluctuationWindow.removeFirst()
        }
        val isFluctuatingAcHint = detectAcFluctuation()

        // Very slow baseline drift adaptation ONLY while signal is quiet and steady
        if (isInitialCalibrationLocked &&
            rawAbsDeltaUt <= QUIET_DRIFT_THRESHOLD_UT &&
            !isFluctuatingAcHint &&
            smoothedDeltaUt <= QUIET_DRIFT_THRESHOLD_UT
        ) {
            val driftAlpha = (1.0 - exp(-dtMs.toDouble() / BASELINE_DRIFT_TAU_MS)).toFloat()
            baselineMagnitudeUt += driftAlpha * (magnitudeUt - baselineMagnitudeUt)
            baselineXUt += driftAlpha * (sample.xUt - baselineXUt)
            baselineYUt += driftAlpha * (sample.yUt - baselineYUt)
            baselineZUt += driftAlpha * (sample.zUt - baselineZUt)
        }

        val adjustedSignedDeltaUt = magnitudeUt - baselineMagnitudeUt
        val adjustedAbsDeltaUt = abs(adjustedSignedDeltaUt)

        // Apply noise floor so sub-0.5 uT jitter displays cleanly as zero
        val effectiveDeltaUt = if (adjustedAbsDeltaUt < noiseFloorUt) 0f else adjustedAbsDeltaUt

        // Fast-attack / slow-release exponential filter
        val tauMs = if (effectiveDeltaUt > smoothedDeltaUt) ATTACK_TAU_MS else RELEASE_TAU_MS
        val filterAlpha = (1.0 - exp(-dtMs.toDouble() / tauMs)).toFloat().coerceIn(0f, 1f)
        smoothedDeltaUt += filterAlpha * (effectiveDeltaUt - smoothedDeltaUt)
        if (effectiveDeltaUt == 0f && smoothedDeltaUt < ZERO_SNAP_UT) {
            smoothedDeltaUt = 0f
        }

        // Peak hold over last 3 seconds
        val peakCandidate = maxOf(effectiveDeltaUt, smoothedDeltaUt)
        peakWindow.addLast(TimestampedValue(nowMs, peakCandidate))
        while (peakWindow.isNotEmpty() && (nowMs - peakWindow.first().timestampMillis) > PEAK_HOLD_WINDOW_MS) {
            peakWindow.removeFirst()
        }
        var peakHoldUt = 0f
        for (entry in peakWindow) {
            if (entry.value > peakHoldUt) {
                peakHoldUt = entry.value
            }
        }

        val signalLevel = if (smoothedDeltaUt <= 0f) {
            0
        } else {
            ((smoothedDeltaUt / sensitivity.fullScaleDeltaUt) * 100f)
                .roundToInt()
                .coerceIn(1, 100)
        }

        val dx = applyAxisNoiseFloor(sample.xUt - baselineXUt)
        val dy = applyAxisNoiseFloor(sample.yUt - baselineYUt)
        val dz = applyAxisNoiseFloor(sample.zUt - baselineZUt)

        return MetalDetectorReading(
            magnitudeUt = magnitudeUt,
            baselineUt = baselineMagnitudeUt,
            rawDeltaUt = adjustedAbsDeltaUt,
            deltaUt = effectiveDeltaUt,
            smoothedDeltaUt = smoothedDeltaUt,
            signalLevel = signalLevel,
            deltaXUt = dx,
            deltaYUt = dy,
            deltaZUt = dz,
            peakHoldDeltaUt = peakHoldUt,
            isFluctuatingAcHint = isFluctuatingAcHint,
            isBaselineCalibrated = isCalibrated,
            timestampMillis = nowMs,
        )
    }

    private fun applyAxisNoiseFloor(axisDelta: Float): Float =
        if (abs(axisDelta) < noiseFloorUt * 0.6f) 0f else axisDelta

    private fun applyBaselineAverage(samples: Collection<MagneticSample>) {
        if (samples.isEmpty()) return
        var sumMag = 0.0
        var sumX = 0.0
        var sumY = 0.0
        var sumZ = 0.0
        for (s in samples) {
            sumMag += s.magnitudeUt.toDouble()
            sumX += s.xUt.toDouble()
            sumY += s.yUt.toDouble()
            sumZ += s.zUt.toDouble()
        }
        val count = samples.size.toDouble()
        baselineMagnitudeUt = (sumMag / count).toFloat()
        baselineXUt = (sumX / count).toFloat()
        baselineYUt = (sumY / count).toFloat()
        baselineZUt = (sumZ / count).toFloat()
        isCalibrated = true
    }

    /**
     * Heuristic AC wire hint: because mobile magnetometers sample around 50-100 Hz (too slow to
     * directly measure 50/60 Hz waveforms), aliased AC interference appears as rapid alternating
     * swings around the baseline (high variance + multiple sign reversals + average close to 0).
     * Static metal or magnets instead shift the mean far from 0 with low oscillation.
     */
    private fun detectAcFluctuation(): Boolean {
        val n = fluctuationWindow.size
        if (n < AC_MIN_SAMPLES) return false
        val spanMs = fluctuationWindow.last().timestampMillis - fluctuationWindow.first().timestampMillis
        if (spanMs < AC_MIN_SPAN_MS) return false

        var sum = 0.0
        for (entry in fluctuationWindow) {
            sum += entry.value.toDouble()
        }
        val mean = sum / n.toDouble()

        var sumSqDiff = 0.0
        var signChanges = 0
        var prevSign = 0
        for (entry in fluctuationWindow) {
            val diff = entry.value.toDouble() - mean
            sumSqDiff += diff * diff
            val centered = entry.value.toDouble() - mean
            val sign = when {
                centered > AC_CROSSING_HYSTERESIS_UT -> 1
                centered < -AC_CROSSING_HYSTERESIS_UT -> -1
                else -> 0
            }
            if (sign != 0) {
                if (prevSign != 0 && sign != prevSign) {
                    signChanges++
                }
                prevSign = sign
            }
        }

        val stdDev = sqrt(sumSqDiff / n.toDouble())
        val meanNearBaseline = abs(mean) <= maxOf(AC_MAX_MEAN_OFFSET_UT, stdDev * AC_MEAN_TO_STD_RATIO)
        return stdDev >= AC_MIN_STD_DEV_UT && meanNearBaseline && signChanges >= AC_MIN_SIGN_CHANGES
    }

    companion object {
        const val DEFAULT_NOISE_FLOOR_UT: Float = 0.5f
        const val BASELINE_WINDOW_MS: Long = 1_500L
        const val PEAK_HOLD_WINDOW_MS: Long = 3_000L
        const val FLUCTUATION_WINDOW_MS: Long = 1_000L

        private const val DEFAULT_DT_MS: Long = 20L
        private const val MAX_DT_MS: Long = 250L
        private const val ATTACK_TAU_MS: Double = 45.0
        private const val RELEASE_TAU_MS: Double = 450.0
        private const val BASELINE_DRIFT_TAU_MS: Double = 25_000.0
        private const val QUIET_DRIFT_THRESHOLD_UT: Float = 1.0f
        private const val ZERO_SNAP_UT: Float = 0.05f

        private const val AC_MIN_SAMPLES: Int = 10
        private const val AC_MIN_SPAN_MS: Long = 250L
        private const val AC_MIN_STD_DEV_UT: Double = 1.0
        private const val AC_MAX_MEAN_OFFSET_UT: Double = 1.5
        private const val AC_MEAN_TO_STD_RATIO: Double = 0.45
        private const val AC_CROSSING_HYSTERESIS_UT: Double = 0.4
        private const val AC_MIN_SIGN_CHANGES: Int = 4
    }
}
