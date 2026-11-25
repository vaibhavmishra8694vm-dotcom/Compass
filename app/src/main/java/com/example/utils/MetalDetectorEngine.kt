package com.example.utils

import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.pow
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
sealed interface SphereFitResult {
    data class Success(
        val bias: SensorBias,
        val radiusUt: Float,
        val rmsErrorUt: Float,
        val octantsCovered: Int,
    ) : SphereFitResult

    data class InsufficientCoverage(val octantsCovered: Int) : SphereFitResult
    data class HighFitError(val rmsErrorUt: Float) : SphereFitResult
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

data class MetalGraphPoint(
    val timestampMillis: Long,
    val deltaUt: Float,
    val deltaXUt: Float,
    val deltaYUt: Float,
    val deltaZUt: Float,
)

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

data class MetalToneParameters(
    val shouldSound: Boolean,
    val frequencyHz: Float,
    val amplitude: Float,
)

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
 * Continuous Tone mode mapping:
 * - Silent at level 0.
 * - Pitch rises monotonically from 300 Hz to 1500 Hz across levels 1..100.
 * - Amplitude rises monotonically from 0.08 to 0.60 across levels 1..100.
 */
fun computeMetalToneParameters(signalLevel: Int): MetalToneParameters {
    val clamped = signalLevel.coerceIn(0, 100)
    if (clamped <= 0) {
        return MetalToneParameters(
            shouldSound = false,
            frequencyHz = 0f,
            amplitude = 0f,
        )
    }
    val t = (clamped - 1).toFloat() / 99f
    val freqHz = MIN_TONE_FREQ_HZ + (MAX_TONE_FREQ_HZ - MIN_TONE_FREQ_HZ) * t
    val amp = MIN_TONE_AMPLITUDE + (MAX_TONE_AMPLITUDE - MIN_TONE_AMPLITUDE) * t
    return MetalToneParameters(
        shouldSound = true,
        frequencyHz = freqHz,
        amplitude = amp,
    )
}

/**
 * Pulse mode / haptic rhythm mapping:
 * - Silent at level 0.
 * - Monotonically increasing pitch and decreasing interval as level rises 1..100.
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
        val pitchHz = 1380f + frac * 120f
        return MetalBeepParameters(
            shouldSound = true,
            isContinuous = true,
            intervalMillis = 0L,
            pitchHz = pitchHz,
            pulseDurationMillis = 120,
        )
    }

    val t = (clamped - 1).toFloat() / (CONTINUOUS_TONE_LEVEL_THRESHOLD - 2).toFloat()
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

/**
 * Counts how many of the 8 3D octants around `(centerX, centerY, centerZ)` are covered by
 * samples at least [minRadiusUt] away from the center (so stationary noise does not falsely
 * light up octants).
 */
fun countCoveredOctants(
    samples: List<MagneticSample>,
    centerX: Double,
    centerY: Double,
    centerZ: Double,
    minRadiusUt: Double = MIN_OCTANT_RADIUS_UT,
): Int {
    val minRadiusSq = minRadiusUt * minRadiusUt
    var mask = 0
    for (s in samples) {
        if (!s.xUt.isFinite() || !s.yUt.isFinite() || !s.zUt.isFinite()) continue
        val dx = s.xUt.toDouble() - centerX
        val dy = s.yUt.toDouble() - centerY
        val dz = s.zUt.toDouble() - centerZ
        if (dx * dx + dy * dy + dz * dz < minRadiusSq) continue
        val octant = (if (dx >= 0.0) 1 else 0) or
            (if (dy >= 0.0) 2 else 0) or
            (if (dz >= 0.0) 4 else 0)
        mask = mask or (1 shl octant)
    }
    return Integer.bitCount(mask)
}

/**
 * Estimates live octant coverage during the 8-second guided sensor calibration flow.
 */
fun estimateLiveCoveredOctants(samples: List<MagneticSample>): Int {
    val valid = samples.filter { it.xUt.isFinite() && it.yUt.isFinite() && it.zUt.isFinite() }
    if (valid.size < 4) return 0
    var minX = Double.POSITIVE_INFINITY
    var maxX = Double.NEGATIVE_INFINITY
    var minY = Double.POSITIVE_INFINITY
    var maxY = Double.NEGATIVE_INFINITY
    var minZ = Double.POSITIVE_INFINITY
    var maxZ = Double.NEGATIVE_INFINITY
    for (s in valid) {
        val x = s.xUt.toDouble()
        val y = s.yUt.toDouble()
        val z = s.zUt.toDouble()
        if (x < minX) minX = x
        if (x > maxX) maxX = x
        if (y < minY) minY = y
        if (y > maxY) maxY = y
        if (z < minZ) minZ = z
        if (z > maxZ) maxZ = z
    }
    val cx = (minX + maxX) * 0.5
    val cy = (minY + maxY) * 0.5
    val cz = (minZ + maxZ) * 0.5
    return countCoveredOctants(valid, cx, cy, cz, minRadiusUt = MIN_OCTANT_RADIUS_UT)
}

/**
 * Linear least-squares sphere fit for hard-iron sensor bias calibration:
 *
 * Solves `x^2 + y^2 + z^2 = 2 a x + 2 b y + 2 c z + d` via centered 4x4 normal equations
 * `(A^T A) p = A^T y` with partial-pivoting Gaussian elimination.
 *
 * Acceptance gates:
 * - At least [MIN_SPHERE_SAMPLES] finite samples
 * - At least [MIN_SPHERE_OCTANTS] (6 of 8) octants covered relative to fitted center
 * - Fitted sphere radius within `20..70 µT` (Earth's geomagnetic field range)
 * - Radial RMS fit error `< 1.5 µT`
 */
fun fitSphereBias(samples: List<MagneticSample>): SphereFitResult {
    val valid = samples.filter { it.xUt.isFinite() && it.yUt.isFinite() && it.zUt.isFinite() }
    if (valid.size < MIN_SPHERE_SAMPLES) {
        return SphereFitResult.InsufficientSamples
    }

    val n = valid.size.toDouble()
    var meanX = 0.0
    var meanY = 0.0
    var meanZ = 0.0
    for (s in valid) {
        meanX += s.xUt.toDouble()
        meanY += s.yUt.toDouble()
        meanZ += s.zUt.toDouble()
    }
    meanX /= n
    meanY /= n
    meanZ /= n

    // Assemble symmetric 4x4 normal matrix M = A^T A and rhs = A^T y in mean-centered coords
    val m = Array(4) { DoubleArray(4) }
    val rhs = DoubleArray(4)
    for (s in valid) {
        val x = s.xUt.toDouble() - meanX
        val y = s.yUt.toDouble() - meanY
        val z = s.zUt.toDouble() - meanZ
        val r2 = x * x + y * y + z * z
        val row = doubleArrayOf(x, y, z, 1.0)
        for (r in 0 until 4) {
            rhs[r] += row[r] * r2
            for (c in 0 until 4) {
                m[r][c] += row[r] * row[c]
            }
        }
    }

    val sol = solveLinearSystem4x4(m, rhs)
        ?: return SphereFitResult.InsufficientCoverage(
            countCoveredOctants(valid, meanX, meanY, meanZ),
        )

    val sa = sol[0] * 0.5
    val sb = sol[1] * 0.5
    val sc = sol[2] * 0.5
    val sd = sol[3]

    val centerX = meanX + sa
    val centerY = meanY + sb
    val centerZ = meanZ + sc
    val radiusSq = sd + sa * sa + sb * sb + sc * sc

    val octants = countCoveredOctants(valid, centerX, centerY, centerZ)
    if (octants < MIN_SPHERE_OCTANTS) {
        return SphereFitResult.InsufficientCoverage(octants)
    }

    if (!radiusSq.isFinite() || radiusSq <= 0.0) {
        return SphereFitResult.AbnormalFieldRadius(0f)
    }
    val radius = sqrt(radiusSq)
    if (!radius.isFinite() || radius < MIN_VALID_FIELD_RADIUS_UT || radius > MAX_VALID_FIELD_RADIUS_UT) {
        return SphereFitResult.AbnormalFieldRadius(radius.toFloat())
    }

    var sumSqErr = 0.0
    for (s in valid) {
        val dx = s.xUt.toDouble() - centerX
        val dy = s.yUt.toDouble() - centerY
        val dz = s.zUt.toDouble() - centerZ
        val err = sqrt(dx * dx + dy * dy + dz * dz) - radius
        sumSqErr += err * err
    }
    val rms = sqrt(sumSqErr / n)
    if (!rms.isFinite() || rms >= MAX_SPHERE_FIT_RMS_UT) {
        return SphereFitResult.HighFitError(rms.toFloat())
    }

    return SphereFitResult.Success(
        bias = SensorBias(
            xUt = centerX.toFloat(),
            yUt = centerY.toFloat(),
            zUt = centerZ.toFloat(),
            isCalibrated = true,
        ),
        radiusUt = radius.toFloat(),
        rmsErrorUt = rms.toFloat(),
        octantsCovered = octants,
    )
}

private fun solveLinearSystem4x4(matrix: Array<DoubleArray>, rhs: DoubleArray): DoubleArray? {
    val a = Array(4) { r -> DoubleArray(5) { c -> if (c < 4) matrix[r][c] else rhs[r] } }
    for (col in 0 until 4) {
        var pivotRow = col
        var maxAbs = abs(a[col][col])
        for (r in col + 1 until 4) {
            val v = abs(a[r][col])
            if (v > maxAbs) {
                maxAbs = v
                pivotRow = r
            }
        }
        if (!maxAbs.isFinite() || maxAbs < 1e-9) return null
        if (pivotRow != col) {
            val tmp = a[col]
            a[col] = a[pivotRow]
            a[pivotRow] = tmp
        }
        val pivot = a[col][col]
        for (c in col until 5) {
            a[col][c] /= pivot
        }
        for (r in 0 until 4) {
            if (r == col) continue
            val factor = a[r][col]
            for (c in col until 5) {
                a[r][c] -= factor * a[col][c]
            }
        }
    }
    return DoubleArray(4) { r -> a[r][4] }
}

private fun Double.roundToLongCompat(): Long = kotlin.math.round(this).toLong()

private const val MIN_TONE_FREQ_HZ = 300f
private const val MAX_TONE_FREQ_HZ = 1_500f
private const val MIN_TONE_AMPLITUDE = 0.08f
private const val MAX_TONE_AMPLITUDE = 0.60f

private const val CONTINUOUS_TONE_LEVEL_THRESHOLD = 92
private const val MIN_BEEP_INTERVAL_MS = 75L
private const val MAX_BEEP_INTERVAL_MS = 900L
private const val MIN_BEEP_PITCH_HZ = 440f
private const val MAX_PULSED_PITCH_HZ = 1_360f

private const val MIN_SPHERE_SAMPLES = 24
private const val MIN_SPHERE_OCTANTS = 6
private const val MIN_OCTANT_RADIUS_UT = 10.0
private const val MIN_VALID_FIELD_RADIUS_UT = 20.0
private const val MAX_VALID_FIELD_RADIUS_UT = 70.0
private const val MAX_SPHERE_FIT_RMS_UT = 1.5

/**
 * Pure Kotlin metal/EMF detection signal-processing engine (zero Android dependencies).
 *
 * Key properties:
 * - Rotation-invariant primary metric: `||B - sensorBias||` (scalar magnitude).
 * - 5-sample median filter + 3 consecutive samples over threshold `T` reject single-sample spikes.
 * - Adaptive threshold `T = clamp(4 * sigma, 0.4, 3.0)` µT with hysteresis (exit below `0.6 * T`).
 * - Threshold-based signal level: `100 * clamp((smoothedDelta - T) / (F - T), 0, 1)^0.7`, strictly 0 below `T`.
 * - Two modes: [MetalDetectorMode.MOTION] (continuously tracking EMA, slowed 10x above `T`) and
 *   [MetalDetectorMode.PINPOINT] (frozen baseline with 60s drift correction only below `T`).
 * - Stability gating for "Calibrate here" / "Pinpoint here" (`angularSpeed < 0.15 rad/s` and
 *   `stdDev < 1.0 µT` over 1 second).
 * - Rotation guard (`angularSpeed > 0.5 rad/s`): freezes baseline, blocks new detections, gently
 *   fades signal level down.
 */
class MetalDetectorEngine(
    sensitivity: MetalDetectorSensitivity = MetalDetectorSensitivity.MEDIUM,
    mode: MetalDetectorMode = MetalDetectorMode.MOTION,
    sensorBias: SensorBias = SensorBias(),
) {
    var sensitivity: MetalDetectorSensitivity = sensitivity
        private set

    var mode: MetalDetectorMode = mode
        private set

    var sensorBias: SensorBias = sensorBias
        private set

    private data class TimestampedValue(val timestampMillis: Long, val value: Float)

    private data class StabilityEntry(
        val timestampMillis: Long,
        val rawMagnitudeUt: Float,
        val angularSpeedRadPerSec: Float,
        val worldXUt: Float,
        val worldYUt: Float,
        val worldZUt: Float,
    )

    private val magMedianBuffer = ArrayDeque<Float>()
    private val worldXMedianBuffer = ArrayDeque<Float>()
    private val worldYMedianBuffer = ArrayDeque<Float>()
    private val worldZMedianBuffer = ArrayDeque<Float>()
    private val stabilityWindow = ArrayDeque<StabilityEntry>()
    private val peakWindow = ArrayDeque<TimestampedValue>()

    private var baselineMagnitudeUt: Float = 0f
    private var baselineSlopeUtPerSec: Float = 0f
    private var baselineWorldXUt: Float = 0f
    private var baselineWorldYUt: Float = 0f
    private var baselineWorldZUt: Float = 0f
    private var isInitialized: Boolean = false
    private var hasMeasuredNoise: Boolean = false

    private var noiseSigmaUt: Float = DEFAULT_NOISE_SIGMA_UT
    private var thresholdUt: Float = computeAdaptiveThreshold(DEFAULT_NOISE_SIGMA_UT)

    private var smoothedDeltaUt: Float = 0f
    private var isDetecting: Boolean = false
    private var consecutiveAboveThreshold: Int = 0
    private var lastTimestampMillis: Long? = null

    private var pendingCalibrationRequest: Boolean = false
    private var calibrationGateStatus: CalibrationGateStatus = CalibrationGateStatus.IDLE
    private var needsRecalibration: Boolean = false

    fun setSensitivity(newSensitivity: MetalDetectorSensitivity) {
        sensitivity = newSensitivity
    }

    fun setMode(newMode: MetalDetectorMode) {
        if (mode == newMode) return
        mode = newMode
        if (newMode == MetalDetectorMode.MOTION) {
            pendingCalibrationRequest = false
            if (calibrationGateStatus == CalibrationGateStatus.HOLD_STILL) {
                calibrationGateStatus = CalibrationGateStatus.IDLE
            }
        }
    }

    fun setSensorBias(newBias: SensorBias) {
        if (sensorBias == newBias) return
        sensorBias = newBias
        resetTrackingState(keepBias = true)
    }

    /**
     * Stability-gated "Calibrate here" / "Pinpoint here" action.
     *
     * Accepts immediately only when the last 1 second of samples is steady:
     * `angularSpeed < 0.15 rad/s` AND magnitude standard deviation `< 1.0 µT`.
     * Otherwise enters [CalibrationGateStatus.HOLD_STILL] and waits until a steady 1-second
     * window is observed (never silently accepts bad/moving data).
     *
     * @return `true` if calibration was accepted immediately, `false` if waiting in HOLD_STILL.
     */
    fun calibrateHere(): Boolean {
        val stats = evaluateStabilityWindow()
        if (stats != null && stats.isSteady) {
            applyCalibratedStats(stats)
            return true
        }
        pendingCalibrationRequest = true
        calibrationGateStatus = CalibrationGateStatus.HOLD_STILL
        return false
    }

    /**
     * Called when Android reports a magnetometer accuracy drop or system recalibration event.
     * Resets baseline tracking and flags [MetalDetectorReading.needsRecalibration] for the UI.
     */
    fun onSensorAccuracyChangedOrRecalibrated() {
        resetTrackingState(keepBias = true)
        needsRecalibration = true
    }

    fun reset() {
        resetTrackingState(keepBias = true)
        needsRecalibration = false
    }

    private fun resetTrackingState(keepBias: Boolean) {
        if (!keepBias) {
            sensorBias = SensorBias()
        }
        magMedianBuffer.clear()
        worldXMedianBuffer.clear()
        worldYMedianBuffer.clear()
        worldZMedianBuffer.clear()
        stabilityWindow.clear()
        peakWindow.clear()
        baselineMagnitudeUt = 0f
        baselineSlopeUtPerSec = 0f
        baselineWorldXUt = 0f
        baselineWorldYUt = 0f
        baselineWorldZUt = 0f
        isInitialized = false
        hasMeasuredNoise = false
        noiseSigmaUt = DEFAULT_NOISE_SIGMA_UT
        thresholdUt = computeAdaptiveThreshold(DEFAULT_NOISE_SIGMA_UT)
        smoothedDeltaUt = 0f
        isDetecting = false
        consecutiveAboveThreshold = 0
        lastTimestampMillis = null
        pendingCalibrationRequest = false
        calibrationGateStatus = CalibrationGateStatus.IDLE
    }

    fun processSample(sample: MagneticSample): MetalDetectorReading? {
        if (!sample.xUt.isFinite() || !sample.yUt.isFinite() || !sample.zUt.isFinite()) {
            return null
        }

        val nowMs = sample.timestampMillis
        val prevMs = lastTimestampMillis
        if (prevMs != null && nowMs < prevMs) {
            return null
        }
        val dtMs = if (prevMs != null && nowMs > prevMs) {
            (nowMs - prevMs).coerceAtMost(MAX_DT_MS)
        } else {
            DEFAULT_DT_MS
        }
        lastTimestampMillis = nowMs

        // 1. Apply hard-iron bias correction in device frame and compute rotation-invariant magnitude
        val cx = sample.xUt - sensorBias.xUt
        val cy = sample.yUt - sensorBias.yUt
        val cz = sample.zUt - sensorBias.zUt
        val correctedMagUt = sqrt(cx * cx + cy * cy + cz * cz)

        val worldX = if (sample.worldXUt.isFinite()) sample.worldXUt else cx
        val worldY = if (sample.worldYUt.isFinite()) sample.worldYUt else cy
        val worldZ = if (sample.worldZUt.isFinite()) sample.worldZUt else cz

        val angularSpeed = if (sample.angularSpeedRadPerSec.isFinite()) {
            abs(sample.angularSpeedRadPerSec)
        } else {
            0f
        }
        val isRotatingTooFast = angularSpeed > ROTATION_SPEED_GUARD_RAD_PER_SEC

        // 2. Maintain 1-second stability window on corrected raw magnitudes
        stabilityWindow.addLast(
            StabilityEntry(
                timestampMillis = nowMs,
                rawMagnitudeUt = correctedMagUt,
                angularSpeedRadPerSec = angularSpeed,
                worldXUt = worldX,
                worldYUt = worldY,
                worldZUt = worldZ,
            ),
        )
        while (stabilityWindow.size > 1 &&
            (nowMs - stabilityWindow.first().timestampMillis) > STABILITY_WINDOW_MS
        ) {
            stabilityWindow.removeFirst()
        }

        // 3. 5-sample median filter on scalar magnitude (rotation-invariant) and world-frame axes
        val filteredMagUt = pushMedian(magMedianBuffer, correctedMagUt)
        val filteredWorldX = pushMedian(worldXMedianBuffer, worldX)
        val filteredWorldY = pushMedian(worldYMedianBuffer, worldY)
        val filteredWorldZ = pushMedian(worldZMedianBuffer, worldZ)

        // 4. First-sample initialization
        if (!isInitialized) {
            baselineMagnitudeUt = filteredMagUt
            baselineWorldXUt = filteredWorldX
            baselineWorldYUt = filteredWorldY
            baselineWorldZUt = filteredWorldZ
            isInitialized = true
        }

        // 5. Complete pending stability-gated calibration OR initial automatic noise measurement
        val stabilityStats = evaluateStabilityWindow()
        if (pendingCalibrationRequest) {
            if (stabilityStats != null && stabilityStats.isSteady) {
                applyCalibratedStats(stabilityStats)
            } else {
                calibrationGateStatus = CalibrationGateStatus.HOLD_STILL
            }
        } else if (!hasMeasuredNoise && stabilityStats != null && stabilityStats.isSteady) {
            noiseSigmaUt = stabilityStats.stdDevUt
            thresholdUt = computeAdaptiveThreshold(noiseSigmaUt)
            hasMeasuredNoise = true
            // Lock clean initial baseline on first steady 1s window if no detection is active
            if (!isDetecting) {
                baselineMagnitudeUt = stabilityStats.meanMagUt
                baselineWorldXUt = stabilityStats.meanWorldXUt
                baselineWorldYUt = stabilityStats.meanWorldYUt
                baselineWorldZUt = stabilityStats.meanWorldZUt
            }
        }

        // 6. Compute instantaneous magnitude delta relative to baseline
        val preAdaptDeltaUt = abs(filteredMagUt - baselineMagnitudeUt)

        // 7. Mode-specific baseline update (frozen when rotating too fast)
        if (!isRotatingTooFast) {
            when (mode) {
                MetalDetectorMode.MOTION -> {
                    val dtSec = dtMs / 1000.0
                    if (preAdaptDeltaUt > thresholdUt || isDetecting) {
                        // Slow tracking 10x while above T and decay slope so stationary targets fade slowly
                        val slowAlpha = (1.0 - exp(-dtMs.toDouble() / MOTION_SLOW_BASELINE_TAU_MS))
                            .toFloat()
                            .coerceIn(0f, 1f)
                        baselineSlopeUtPerSec *= exp(-dtMs.toDouble() / MOTION_SLOPE_DECAY_TAU_MS).toFloat()
                        baselineMagnitudeUt += slowAlpha * (filteredMagUt - baselineMagnitudeUt)
                        baselineWorldXUt += slowAlpha * (filteredWorldX - baselineWorldXUt)
                        baselineWorldYUt += slowAlpha * (filteredWorldY - baselineWorldYUt)
                        baselineWorldZUt += slowAlpha * (filteredWorldZ - baselineWorldZUt)
                    } else {
                        // Critically damped alpha-beta baseline tracker (tau ~ 2.0 s) so slow
                        // environmental ramps (e.g. 0.5 uT/s) track with near-zero steady-state lag
                        val w = 1000.0 / MOTION_BASELINE_TAU_MS
                        val predicted = baselineMagnitudeUt + baselineSlopeUtPerSec * dtSec.toFloat()
                        val err = filteredMagUt - predicted
                        val posAlpha = (1.0 - exp(-2.0 * w * dtSec)).toFloat().coerceIn(0f, 1f)
                        baselineMagnitudeUt = predicted + posAlpha * err
                        val slopeDelta = (w * w * dtSec * err.toDouble()).toFloat()
                        baselineSlopeUtPerSec = (baselineSlopeUtPerSec + slopeDelta)
                            .coerceIn(-MOTION_MAX_SLOPE_UT_PER_SEC, MOTION_MAX_SLOPE_UT_PER_SEC)

                        val worldAlpha = (1.0 - exp(-dtMs.toDouble() / MOTION_BASELINE_TAU_MS))
                            .toFloat()
                            .coerceIn(0f, 1f)
                        baselineWorldXUt += worldAlpha * (filteredWorldX - baselineWorldXUt)
                        baselineWorldYUt += worldAlpha * (filteredWorldY - baselineWorldYUt)
                        baselineWorldZUt += worldAlpha * (filteredWorldZ - baselineWorldZUt)
                    }
                }

                MetalDetectorMode.PINPOINT -> {
                    baselineSlopeUtPerSec = 0f
                    if (preAdaptDeltaUt < thresholdUt && !isDetecting) {
                        val alpha = (1.0 - exp(-dtMs.toDouble() / PINPOINT_DRIFT_TAU_MS))
                            .toFloat()
                            .coerceIn(0f, 1f)
                        baselineMagnitudeUt += alpha * (filteredMagUt - baselineMagnitudeUt)
                        baselineWorldXUt += alpha * (filteredWorldX - baselineWorldXUt)
                        baselineWorldYUt += alpha * (filteredWorldY - baselineWorldYUt)
                        baselineWorldZUt += alpha * (filteredWorldZ - baselineWorldZUt)
                    }
                }
            }
        } else {
            baselineSlopeUtPerSec *= exp(-dtMs.toDouble() / MOTION_SLOPE_DECAY_TAU_MS).toFloat()
        }

        val rawDeltaUt = abs(filteredMagUt - baselineMagnitudeUt)
        val exitThresholdUt = HYSTERESIS_EXIT_FACTOR * thresholdUt

        // 8. Consecutive-sample confirmation (3 samples > T) + hysteresis (exit < 0.6 * T)
        if (isRotatingTooFast) {
            // Never start new detections while rotating quickly
            consecutiveAboveThreshold = 0
        } else if (!isDetecting) {
            if (rawDeltaUt > thresholdUt) {
                consecutiveAboveThreshold++
                if (consecutiveAboveThreshold >= MIN_CONSECUTIVE_DETECTION_SAMPLES) {
                    isDetecting = true
                }
            } else {
                consecutiveAboveThreshold = 0
            }
        }

        // 9. Fast attack / slow release smoothing; gently fade down when rotating too fast
        val targetDeltaUt = if (isRotatingTooFast) 0f else rawDeltaUt
        val smoothTauMs = if (targetDeltaUt > smoothedDeltaUt) ATTACK_TAU_MS else RELEASE_TAU_MS
        val smoothAlpha = (1.0 - exp(-dtMs.toDouble() / smoothTauMs)).toFloat().coerceIn(0f, 1f)
        smoothedDeltaUt += smoothAlpha * (targetDeltaUt - smoothedDeltaUt)
        if (targetDeltaUt == 0f && smoothedDeltaUt < ZERO_SNAP_UT) {
            smoothedDeltaUt = 0f
        }

        // Exit hysteresis once signal decays below 0.6 * T
        if (isDetecting) {
            val shouldExit = if (isRotatingTooFast) {
                smoothedDeltaUt < exitThresholdUt
            } else {
                rawDeltaUt < exitThresholdUt && smoothedDeltaUt < exitThresholdUt
            }
            if (shouldExit) {
                isDetecting = false
                consecutiveAboveThreshold = 0
            }
        }

        // 10. Threshold-based signal level (strictly 0 below T or when not detecting)
        val signalLevel = computeSignalLevel(
            smoothedDeltaUt = smoothedDeltaUt,
            thresholdUt = thresholdUt,
            fullScaleUt = sensitivity.fullScaleDeltaUt,
            isDetecting = isDetecting,
        )

        // 11. 3-second peak hold (paused while rotating fast)
        if (!isRotatingTooFast && isDetecting) {
            val peakCandidate = maxOf(rawDeltaUt, smoothedDeltaUt)
            peakWindow.addLast(TimestampedValue(nowMs, peakCandidate))
        }
        while (peakWindow.isNotEmpty() && (nowMs - peakWindow.first().timestampMillis) > PEAK_HOLD_WINDOW_MS) {
            peakWindow.removeFirst()
        }
        var peakHoldUt = 0f
        for (entry in peakWindow) {
            if (entry.value > peakHoldUt) {
                peakHoldUt = entry.value
            }
        }

        val noiseLevel = if (noiseSigmaUt <= QUIET_NOISE_SIGMA_UT) {
            NoiseLevel.QUIET
        } else {
            NoiseLevel.NOISY
        }
        val isStrongBackgroundField = filteredMagUt < EARTH_FIELD_MIN_UT || filteredMagUt > EARTH_FIELD_MAX_UT

        return MetalDetectorReading(
            magnitudeUt = filteredMagUt,
            baselineUt = baselineMagnitudeUt,
            rawDeltaUt = rawDeltaUt,
            deltaUt = if (isDetecting) rawDeltaUt else 0f,
            smoothedDeltaUt = smoothedDeltaUt,
            thresholdUt = thresholdUt,
            noiseSigmaUt = noiseSigmaUt,
            noiseLevel = noiseLevel,
            signalLevel = signalLevel,
            isDetecting = isDetecting,
            deltaXUt = filteredWorldX - baselineWorldXUt,
            deltaYUt = filteredWorldY - baselineWorldYUt,
            deltaZUt = filteredWorldZ - baselineWorldZUt,
            peakHoldDeltaUt = peakHoldUt,
            isRotatingTooFast = isRotatingTooFast,
            isStrongBackgroundField = isStrongBackgroundField,
            calibrationGateStatus = calibrationGateStatus,
            needsRecalibration = needsRecalibration,
            mode = mode,
            isBaselineCalibrated = hasMeasuredNoise || calibrationGateStatus == CalibrationGateStatus.CALIBRATED,
            timestampMillis = nowMs,
        )
    }

    private data class StabilityStats(
        val meanMagUt: Float,
        val stdDevUt: Float,
        val maxAngularSpeedRadPerSec: Float,
        val meanWorldXUt: Float,
        val meanWorldYUt: Float,
        val meanWorldZUt: Float,
        val isSteady: Boolean,
    )

    private fun evaluateStabilityWindow(): StabilityStats? {
        val count = stabilityWindow.size
        if (count < MIN_STABILITY_SAMPLES) return null
        val spanMs = stabilityWindow.last().timestampMillis - stabilityWindow.first().timestampMillis
        if (spanMs < MIN_STABILITY_SPAN_MS) return null

        var sumMag = 0.0
        var sumWx = 0.0
        var sumWy = 0.0
        var sumWz = 0.0
        var maxAng = 0f
        for (e in stabilityWindow) {
            sumMag += e.rawMagnitudeUt.toDouble()
            sumWx += e.worldXUt.toDouble()
            sumWy += e.worldYUt.toDouble()
            sumWz += e.worldZUt.toDouble()
            if (e.angularSpeedRadPerSec > maxAng) {
                maxAng = e.angularSpeedRadPerSec
            }
        }
        val n = count.toDouble()
        val meanMag = sumMag / n

        var sumSq = 0.0
        for (e in stabilityWindow) {
            val d = e.rawMagnitudeUt.toDouble() - meanMag
            sumSq += d * d
        }
        val stdDev = sqrt(sumSq / n).toFloat()
        val steady = maxAng < STABILITY_MAX_ANGULAR_SPEED_RAD_PER_SEC &&
            stdDev < STABILITY_MAX_STD_DEV_UT

        return StabilityStats(
            meanMagUt = meanMag.toFloat(),
            stdDevUt = stdDev,
            maxAngularSpeedRadPerSec = maxAng,
            meanWorldXUt = (sumWx / n).toFloat(),
            meanWorldYUt = (sumWy / n).toFloat(),
            meanWorldZUt = (sumWz / n).toFloat(),
            isSteady = steady,
        )
    }

    private fun applyCalibratedStats(stats: StabilityStats) {
        baselineMagnitudeUt = stats.meanMagUt
        baselineSlopeUtPerSec = 0f
        baselineWorldXUt = stats.meanWorldXUt
        baselineWorldYUt = stats.meanWorldYUt
        baselineWorldZUt = stats.meanWorldZUt
        noiseSigmaUt = stats.stdDevUt
        thresholdUt = computeAdaptiveThreshold(stats.stdDevUt)
        hasMeasuredNoise = true
        isInitialized = true
        smoothedDeltaUt = 0f
        isDetecting = false
        consecutiveAboveThreshold = 0
        peakWindow.clear()
        pendingCalibrationRequest = false
        calibrationGateStatus = CalibrationGateStatus.CALIBRATED
        needsRecalibration = false
    }

    private fun pushMedian(buffer: ArrayDeque<Float>, value: Float): Float {
        buffer.addLast(value)
        while (buffer.size > MEDIAN_WINDOW_SIZE) {
            buffer.removeFirst()
        }
        val sorted = buffer.sorted()
        return sorted[sorted.size / 2]
    }

    companion object {
        const val MEDIAN_WINDOW_SIZE: Int = 5
        const val MIN_CONSECUTIVE_DETECTION_SAMPLES: Int = 3
        const val MIN_THRESHOLD_UT: Float = 0.4f
        const val MAX_THRESHOLD_UT: Float = 3.0f
        const val THRESHOLD_SIGMA_MULTIPLIER: Float = 4.0f
        const val HYSTERESIS_EXIT_FACTOR: Float = 0.6f
        const val DEFAULT_NOISE_SIGMA_UT: Float = 0.35f
        const val DEFAULT_THRESHOLD_UT: Float = 1.4f
        const val QUIET_NOISE_SIGMA_UT: Float = 0.6f

        const val STABILITY_WINDOW_MS: Long = 1_000L
        const val MIN_STABILITY_SPAN_MS: Long = 900L
        const val MIN_STABILITY_SAMPLES: Int = 10
        const val STABILITY_MAX_ANGULAR_SPEED_RAD_PER_SEC: Float = 0.15f
        const val STABILITY_MAX_STD_DEV_UT: Float = 1.0f

        const val ROTATION_SPEED_GUARD_RAD_PER_SEC: Float = 0.5f

        const val EARTH_FIELD_MIN_UT: Float = 25f
        const val EARTH_FIELD_MAX_UT: Float = 65f

        const val PEAK_HOLD_WINDOW_MS: Long = 3_000L
        const val ATTACK_TAU_MS: Double = 40.0
        const val RELEASE_TAU_MS: Double = 300.0
        const val MOTION_BASELINE_TAU_MS: Double = 2_000.0
        const val MOTION_SLOW_BASELINE_TAU_MS: Double = 20_000.0
        const val MOTION_SLOPE_DECAY_TAU_MS: Double = 500.0
        const val MOTION_MAX_SLOPE_UT_PER_SEC: Float = 1.0f
        const val PINPOINT_DRIFT_TAU_MS: Double = 60_000.0

        private const val DEFAULT_DT_MS: Long = 10L
        private const val MAX_DT_MS: Long = 250L
        private const val ZERO_SNAP_UT: Float = 0.02f

        fun computeAdaptiveThreshold(sigmaUt: Float): Float {
            if (!sigmaUt.isFinite() || sigmaUt < 0f) return DEFAULT_THRESHOLD_UT
            return (THRESHOLD_SIGMA_MULTIPLIER * sigmaUt).coerceIn(MIN_THRESHOLD_UT, MAX_THRESHOLD_UT)
        }
    }
}
