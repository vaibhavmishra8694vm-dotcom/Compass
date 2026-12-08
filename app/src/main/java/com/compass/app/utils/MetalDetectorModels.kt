package com.compass.app.utils

import androidx.compose.runtime.Immutable
import kotlin.math.pow
import kotlin.math.round
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * Full-scale magnetic delta thresholds (in µT) for the Metal / EMF Detector.
 */
enum class MetalDetectorSensitivity(val fullScaleDeltaUt: Float) {
    LOW(60f),
    MEDIUM(30f),
    HIGH(15f),
}

/**
 * Operating mode for baseline tracking:
 * - [MOTION]: continuously tracking baseline (all-metal sweep mode).
 * - [PINPOINT]: baseline locked at a calibrated spot for exact proximity pinpointing.
 */
enum class MetalDetectorMode {
    MOTION,
    PINPOINT,
}

/**
 * Audio feedback style for the Metal / EMF Detector.
 */
enum class MetalAudioStyle {
    TONE,
    PULSE,
    OFF,
}

/**
 * Status of the stability-gated "Calibrate here" / "Pinpoint here" request.
 */
enum class CalibrationGateStatus {
    IDLE,
    HOLD_STILL,
    CALIBRATED,
}

/**
 * Environmental magnetometer noise classification derived from measured sigma.
 */
enum class NoiseLevel {
    QUIET,
    NOISY,
}

/**
 * Device hard-iron residual magnetic bias (in µT) in device coordinates.
 */
@Immutable
data class SensorBias(
    val xUt: Float = 0f,
    val yUt: Float = 0f,
    val zUt: Float = 0f,
    val isCalibrated: Boolean = false,
) {
    val magnitudeUt: Float
        get() = sqrt(xUt * xUt + yUt * yUt + zUt * zUt)
}

/**
 * Result of the linear least-squares sphere fit used for 3D sensor bias calibration.
 */
@Immutable
sealed interface SphereFitResult {
    @Immutable
    data class Success(
        val bias: SensorBias,
        val radiusUt: Float,
        val rmsErrorUt: Float,
        val octantsCovered: Int,
    ) : SphereFitResult

    @Immutable
    data class InsufficientCoverage(val octantsCovered: Int) : SphereFitResult

    @Immutable
    data class HighFitError(val rmsErrorUt: Float) : SphereFitResult

    @Immutable
    data class AbnormalFieldRadius(val radiusUt: Float) : SphereFitResult

    data object InsufficientSamples : SphereFitResult
}

/**
 * Single magnetic field sample in microtesla (µT).
 *
 * - [xUt], [yUt], [zUt] are raw `TYPE_MAGNETIC_FIELD` readings in device coordinates.
 *   Primary detection uses the rotation-invariant magnitude of `(B - sensorBias)`.
 * - [worldXUt], [worldYUt], [worldZUt] are optional gyroscope-stabilized world-frame components
 *   (from `TYPE_GAME_ROTATION_VECTOR`) used strictly for the live X/Y/Z graph overlay.
 */
@Immutable
data class MagneticSample(
    val xUt: Float,
    val yUt: Float,
    val zUt: Float,
    val timestampMillis: Long,
    val angularSpeedRadPerSec: Float = 0f,
    val worldXUt: Float = xUt,
    val worldYUt: Float = yUt,
    val worldZUt: Float = zUt,
) {
    val magnitudeUt: Float get() = sqrt(xUt * xUt + yUt * yUt + zUt * zUt)
}

@Immutable
data class MetalGraphPoint(
    val timestampMillis: Long,
    val deltaUt: Float,
    val deltaXUt: Float,
    val deltaYUt: Float,
    val deltaZUt: Float,
)

@Immutable
data class MetalDetectorReading(
    val magnitudeUt: Float = 0f,
    val baselineUt: Float = 0f,
    val rawDeltaUt: Float = 0f,
    val deltaUt: Float = 0f,
    val smoothedDeltaUt: Float = 0f,
    val thresholdUt: Float = MetalDetectorEngine.DEFAULT_THRESHOLD_UT,
    val noiseSigmaUt: Float = MetalDetectorEngine.DEFAULT_NOISE_SIGMA_UT,
    val noiseLevel: NoiseLevel = NoiseLevel.QUIET,
    val signalLevel: Int = 0,
    val isDetecting: Boolean = false,
    val deltaXUt: Float = 0f,
    val deltaYUt: Float = 0f,
    val deltaZUt: Float = 0f,
    val peakHoldDeltaUt: Float = 0f,
    val isRotatingTooFast: Boolean = false,
    val isStrongBackgroundField: Boolean = false,
    val calibrationGateStatus: CalibrationGateStatus = CalibrationGateStatus.IDLE,
    val needsRecalibration: Boolean = false,
    val mode: MetalDetectorMode = MetalDetectorMode.MOTION,
    val isBaselineCalibrated: Boolean = false,
    val timestampMillis: Long = 0L,
)

@Immutable
data class MetalToneParameters(
    val shouldSound: Boolean,
    val frequencyHz: Float,
    val amplitude: Float,
)

@Immutable
data class MetalBeepParameters(
    val shouldSound: Boolean,
    val isContinuous: Boolean,
    val intervalMillis: Long,
    val pitchHz: Float,
    val pulseDurationMillis: Int,
)

/**
 * Threshold-based signal level mapping:
 * - Exactly 0 when not in active detection state or when `smoothedDeltaUt <= thresholdUt`.
 * - `100 * clamp((smoothedDelta - T) / (F - T), 0, 1)^0.7` above `T`.
 */
fun computeSignalLevel(
    smoothedDeltaUt: Float,
    thresholdUt: Float,
    fullScaleUt: Float,
    isDetecting: Boolean = true,
): Int {
    if (!isDetecting || !smoothedDeltaUt.isFinite() || !thresholdUt.isFinite() || !fullScaleUt.isFinite()) {
        return 0
    }
    if (smoothedDeltaUt <= thresholdUt) {
        return 0
    }
    val denom = (fullScaleUt - thresholdUt).coerceAtLeast(1f)
    val norm = ((smoothedDeltaUt - thresholdUt) / denom).coerceIn(0f, 1f)
    val mapped = (100.0 * norm.toDouble().pow(0.7)).roundToInt()
    return mapped.coerceIn(1, 100)
}

/**
 * Continuous Tone mode mapping: silent at 0; monotonic pitch (300..1500 Hz) and amplitude (0.08..0.60).
 */
fun computeMetalToneParameters(signalLevel: Int): MetalToneParameters {
    val clamped = signalLevel.coerceIn(0, 100)
    if (clamped <= 0) {
        return MetalToneParameters(shouldSound = false, frequencyHz = 0f, amplitude = 0f)
    }
    val t = (clamped - 1).toFloat() / 99f
    return MetalToneParameters(
        shouldSound = true,
        frequencyHz = MIN_TONE_FREQ_HZ + (MAX_TONE_FREQ_HZ - MIN_TONE_FREQ_HZ) * t,
        amplitude = MIN_TONE_AMPLITUDE + (MAX_TONE_AMPLITUDE - MIN_TONE_AMPLITUDE) * t,
    )
}

/**
 * Pulse mode / haptic rhythm mapping: silent at 0; monotonic pitch increase and interval decrease.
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
        return MetalBeepParameters(
            shouldSound = true,
            isContinuous = true,
            intervalMillis = 0L,
            pitchHz = 1380f + frac * 120f,
            pulseDurationMillis = 120,
        )
    }

    val t = (clamped - 1).toFloat() / (CONTINUOUS_TONE_LEVEL_THRESHOLD - 2).toFloat()
    val curved = (1.0 - t.toDouble()).pow(1.35)
    val intervalMs = round(MIN_BEEP_INTERVAL_MS + (MAX_BEEP_INTERVAL_MS - MIN_BEEP_INTERVAL_MS) * curved)
        .toLong()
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

private const val MIN_TONE_FREQ_HZ = 300f
private const val MAX_TONE_FREQ_HZ = 1_500f
private const val MIN_TONE_AMPLITUDE = 0.08f
private const val MAX_TONE_AMPLITUDE = 0.60f

private const val CONTINUOUS_TONE_LEVEL_THRESHOLD = 92
private const val MIN_BEEP_INTERVAL_MS = 75L
private const val MAX_BEEP_INTERVAL_MS = 900L
private const val MIN_BEEP_PITCH_HZ = 440f
private const val MAX_PULSED_PITCH_HZ = 1_360f
