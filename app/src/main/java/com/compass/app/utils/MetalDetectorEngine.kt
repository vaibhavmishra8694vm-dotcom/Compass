package com.compass.app.utils

import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.sqrt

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

    private data class StabilityStats(
        val meanMagUt: Float,
        val stdDevUt: Float,
        val maxAngularSpeedRadPerSec: Float,
        val meanWorldXUt: Float,
        val meanWorldYUt: Float,
        val meanWorldZUt: Float,
        val isSteady: Boolean,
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
     * Accepts immediately only when the last 1 second of samples is steady:
     * `angularSpeed < 0.15 rad/s` AND magnitude standard deviation `< 1.0 µT`.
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
        if (!keepBias) sensorBias = SensorBias()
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
        if (!sample.xUt.isFinite() || !sample.yUt.isFinite() || !sample.zUt.isFinite()) return null

        val nowMs = sample.timestampMillis
        val prevMs = lastTimestampMillis
        if (prevMs != null && nowMs < prevMs) return null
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
        val angularSpeed = if (sample.angularSpeedRadPerSec.isFinite()) abs(sample.angularSpeedRadPerSec) else 0f
        val isRotatingTooFast = angularSpeed > ROTATION_SPEED_GUARD_RAD_PER_SEC

        // 2. Maintain 1-second stability window on corrected raw magnitudes
        stabilityWindow.addLast(
            StabilityEntry(nowMs, correctedMagUt, angularSpeed, worldX, worldY, worldZ),
        )
        while (stabilityWindow.size > 1 && (nowMs - stabilityWindow.first().timestampMillis) > STABILITY_WINDOW_MS) {
            stabilityWindow.removeFirst()
        }

        // 3. 5-sample median filter on scalar magnitude and world-frame axes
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
            if (!isDetecting) {
                baselineMagnitudeUt = stabilityStats.meanMagUt
                baselineWorldXUt = stabilityStats.meanWorldXUt
                baselineWorldYUt = stabilityStats.meanWorldYUt
                baselineWorldZUt = stabilityStats.meanWorldZUt
            }
        }

        // 6-7. Mode-specific baseline update (frozen when rotating too fast)
        val preAdaptDeltaUt = abs(filteredMagUt - baselineMagnitudeUt)
        updateBaseline(
            dtMs = dtMs,
            isRotatingTooFast = isRotatingTooFast,
            preAdaptDeltaUt = preAdaptDeltaUt,
            filteredMagUt = filteredMagUt,
            filteredWorldX = filteredWorldX,
            filteredWorldY = filteredWorldY,
            filteredWorldZ = filteredWorldZ,
        )

        val rawDeltaUt = abs(filteredMagUt - baselineMagnitudeUt)
        val exitThresholdUt = HYSTERESIS_EXIT_FACTOR * thresholdUt

        // 8. Consecutive-sample confirmation (3 samples > T) + hysteresis (exit < 0.6 * T)
        if (isRotatingTooFast) {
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

        // 10-11. Signal level and 3-second peak hold
        val signalLevel = computeSignalLevel(
            smoothedDeltaUt = smoothedDeltaUt,
            thresholdUt = thresholdUt,
            fullScaleUt = sensitivity.fullScaleDeltaUt,
            isDetecting = isDetecting,
        )
        if (!isRotatingTooFast && isDetecting) {
            peakWindow.addLast(TimestampedValue(nowMs, maxOf(rawDeltaUt, smoothedDeltaUt)))
        }
        while (peakWindow.isNotEmpty() && (nowMs - peakWindow.first().timestampMillis) > PEAK_HOLD_WINDOW_MS) {
            peakWindow.removeFirst()
        }
        var peakHoldUt = 0f
        for (entry in peakWindow) {
            if (entry.value > peakHoldUt) peakHoldUt = entry.value
        }

        return MetalDetectorReading(
            magnitudeUt = filteredMagUt,
            baselineUt = baselineMagnitudeUt,
            rawDeltaUt = rawDeltaUt,
            deltaUt = if (isDetecting) rawDeltaUt else 0f,
            smoothedDeltaUt = smoothedDeltaUt,
            thresholdUt = thresholdUt,
            noiseSigmaUt = noiseSigmaUt,
            noiseLevel = if (noiseSigmaUt <= QUIET_NOISE_SIGMA_UT) NoiseLevel.QUIET else NoiseLevel.NOISY,
            signalLevel = signalLevel,
            isDetecting = isDetecting,
            deltaXUt = filteredWorldX - baselineWorldXUt,
            deltaYUt = filteredWorldY - baselineWorldYUt,
            deltaZUt = filteredWorldZ - baselineWorldZUt,
            peakHoldDeltaUt = peakHoldUt,
            isRotatingTooFast = isRotatingTooFast,
            isStrongBackgroundField = filteredMagUt < EARTH_FIELD_MIN_UT || filteredMagUt > EARTH_FIELD_MAX_UT,
            calibrationGateStatus = calibrationGateStatus,
            needsRecalibration = needsRecalibration,
            mode = mode,
            isBaselineCalibrated = hasMeasuredNoise || calibrationGateStatus == CalibrationGateStatus.CALIBRATED,
            timestampMillis = nowMs,
        )
    }

    private fun updateBaseline(
        dtMs: Long,
        isRotatingTooFast: Boolean,
        preAdaptDeltaUt: Float,
        filteredMagUt: Float,
        filteredWorldX: Float,
        filteredWorldY: Float,
        filteredWorldZ: Float,
    ) {
        if (isRotatingTooFast) {
            baselineSlopeUtPerSec *= exp(-dtMs.toDouble() / MOTION_SLOPE_DECAY_TAU_MS).toFloat()
            return
        }
        when (mode) {
            MetalDetectorMode.MOTION -> {
                val dtSec = dtMs / 1000.0
                if (preAdaptDeltaUt > thresholdUt || isDetecting) {
                    val slowAlpha = (1.0 - exp(-dtMs.toDouble() / MOTION_SLOW_BASELINE_TAU_MS))
                        .toFloat().coerceIn(0f, 1f)
                    baselineSlopeUtPerSec *= exp(-dtMs.toDouble() / MOTION_SLOPE_DECAY_TAU_MS).toFloat()
                    baselineMagnitudeUt += slowAlpha * (filteredMagUt - baselineMagnitudeUt)
                    baselineWorldXUt += slowAlpha * (filteredWorldX - baselineWorldXUt)
                    baselineWorldYUt += slowAlpha * (filteredWorldY - baselineWorldYUt)
                    baselineWorldZUt += slowAlpha * (filteredWorldZ - baselineWorldZUt)
                } else {
                    val w = 1000.0 / MOTION_BASELINE_TAU_MS
                    val predicted = baselineMagnitudeUt + baselineSlopeUtPerSec * dtSec.toFloat()
                    val err = filteredMagUt - predicted
                    val posAlpha = (1.0 - exp(-2.0 * w * dtSec)).toFloat().coerceIn(0f, 1f)
                    baselineMagnitudeUt = predicted + posAlpha * err
                    val slopeDelta = (w * w * dtSec * err.toDouble()).toFloat()
                    baselineSlopeUtPerSec = (baselineSlopeUtPerSec + slopeDelta)
                        .coerceIn(-MOTION_MAX_SLOPE_UT_PER_SEC, MOTION_MAX_SLOPE_UT_PER_SEC)

                    val worldAlpha = (1.0 - exp(-dtMs.toDouble() / MOTION_BASELINE_TAU_MS))
                        .toFloat().coerceIn(0f, 1f)
                    baselineWorldXUt += worldAlpha * (filteredWorldX - baselineWorldXUt)
                    baselineWorldYUt += worldAlpha * (filteredWorldY - baselineWorldYUt)
                    baselineWorldZUt += worldAlpha * (filteredWorldZ - baselineWorldZUt)
                }
            }
            MetalDetectorMode.PINPOINT -> {
                baselineSlopeUtPerSec = 0f
                if (preAdaptDeltaUt < thresholdUt && !isDetecting) {
                    val alpha = (1.0 - exp(-dtMs.toDouble() / PINPOINT_DRIFT_TAU_MS))
                        .toFloat().coerceIn(0f, 1f)
                    baselineMagnitudeUt += alpha * (filteredMagUt - baselineMagnitudeUt)
                    baselineWorldXUt += alpha * (filteredWorldX - baselineWorldXUt)
                    baselineWorldYUt += alpha * (filteredWorldY - baselineWorldYUt)
                    baselineWorldZUt += alpha * (filteredWorldZ - baselineWorldZUt)
                }
            }
        }
    }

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
            if (e.angularSpeedRadPerSec > maxAng) maxAng = e.angularSpeedRadPerSec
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
        while (buffer.size > MEDIAN_WINDOW_SIZE) buffer.removeFirst()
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
