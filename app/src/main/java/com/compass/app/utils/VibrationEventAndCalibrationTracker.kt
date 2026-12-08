package com.compass.app.utils

import kotlin.math.sqrt

/**
 * Internal helper managing the 2-second surface-calibration stability window and
 * pre-trigger / event / manual recording buffers for [VibrationEngine].
 */
internal class VibrationEventAndCalibrationTracker {

    data class StabilitySample(
        val timestampNs: Long,
        val rawMag: Float,
        val filteredAx: Float,
        val filteredAy: Float,
        val filteredAz: Float,
        val filteredMag: Float,
        val angularSpeedRadPerSec: Float,
    )

    data class SurfaceStabilityStats(
        val rawMagStdDevMps2: Float,
        val filteredNoiseSigmaMps2: Float,
        val meanFilteredAx: Float,
        val meanFilteredAy: Float,
        val meanFilteredAz: Float,
        val maxAngularSpeedRadPerSec: Float,
        val isSteady: Boolean,
    )

    private val stabilityWindow = ArrayDeque<StabilitySample>()
    private val preTriggerRing = ArrayDeque<VibrationRecordedSample>()
    private val manualRecordingSamples = ArrayList<VibrationRecordedSample>()
    private val _recordedEvents = ArrayDeque<VibrationEventRecord>()

    val recordedEvents: List<VibrationEventRecord>
        get() = _recordedEvents.toList()

    var isManualRecording: Boolean = false
        private set

    var consecutiveAboveTrigger: Int = 0
    var isTriggered: Boolean = false
        private set
    var triggerEventCount: Int = 0
        private set

    private var quietSinceNs: Long? = null
    private var activeEventTriggerNs: Long = 0L
    private var activeEventPeakPga: Float = 0f
    private var activeEventDominantHz: Float = 0f
    private var activeEventSamples: MutableList<VibrationRecordedSample>? = null

    fun recordStabilitySample(sample: StabilitySample, calibrationWindowNs: Long) {
        stabilityWindow.addLast(sample)
        while (stabilityWindow.size > 1 &&
            (sample.timestampNs - stabilityWindow.first().timestampNs) > calibrationWindowNs
        ) {
            stabilityWindow.removeFirst()
        }
    }

    fun evaluateStabilityWindow(
        minSamples: Int,
        minSpanNs: Long,
        maxGyroRadPerSec: Float,
        maxAccelStdMps2: Float,
        minNoiseFloorMps2: Float,
    ): SurfaceStabilityStats? {
        val n = stabilityWindow.size
        if (n < minSamples) return null
        val spanNs = stabilityWindow.last().timestampNs - stabilityWindow.first().timestampNs
        if (spanNs < minSpanNs) return null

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

        return SurfaceStabilityStats(
            rawMagStdDevMps2 = rawStd,
            filteredNoiseSigmaMps2 = filteredRmsNoise.coerceAtLeast(minNoiseFloorMps2),
            meanFilteredAx = (sumFx / count).toFloat(),
            meanFilteredAy = (sumFy / count).toFloat(),
            meanFilteredAz = (sumFz / count).toFloat(),
            maxAngularSpeedRadPerSec = maxGyro,
            isSteady = maxGyro < maxGyroRadPerSec && rawStd < maxAccelStdMps2,
        )
    }

    fun recordPreTriggerAndManual(
        sample: VibrationRecordedSample,
        preTriggerWindowNs: Long,
        maxPreTriggerSamples: Int,
        maxManualSamples: Int,
    ) {
        preTriggerRing.addLast(sample)
        while (preTriggerRing.size > 1 &&
            (sample.timestampNs - preTriggerRing.first().timestampNs) > preTriggerWindowNs
        ) {
            preTriggerRing.removeFirst()
        }
        while (preTriggerRing.size > maxPreTriggerSamples) {
            preTriggerRing.removeFirst()
        }
        if (isManualRecording && manualRecordingSamples.size < maxManualSamples) {
            manualRecordingSamples.add(sample)
        }
    }

    fun updateTriggerState(
        recordedSample: VibrationRecordedSample,
        magMps2: Float,
        dominantHz: Float,
        effectiveThreshold: Float,
        isHandlingMotion: Boolean,
        pastWarmup: Boolean,
        minConsecutiveSamples: Int,
        exitHysteresis: Float,
        postTriggerQuietNs: Long,
        maxEventDurationNs: Long,
        maxEventSamples: Int,
        maxStoredEvents: Int,
    ) {
        val nowNs = recordedSample.timestampNs
        if (isHandlingMotion) {
            consecutiveAboveTrigger = 0
        } else if (!isTriggered) {
            if (pastWarmup && magMps2 > effectiveThreshold) {
                consecutiveAboveTrigger++
                if (consecutiveAboveTrigger >= minConsecutiveSamples) {
                    isTriggered = true
                    triggerEventCount++
                    quietSinceNs = null
                    activeEventTriggerNs = nowNs
                    activeEventPeakPga = magMps2
                    activeEventDominantHz = dominantHz
                    val eventBuf = ArrayList<VibrationRecordedSample>(preTriggerRing.size + 256)
                    eventBuf.addAll(preTriggerRing)
                    activeEventSamples = eventBuf
                }
            } else {
                consecutiveAboveTrigger = 0
            }
        } else {
            val eventBuf = activeEventSamples
            if (eventBuf != null && eventBuf.size < maxEventSamples) {
                eventBuf.add(recordedSample)
            }
            if (magMps2 > activeEventPeakPga) activeEventPeakPga = magMps2
            if (dominantHz > 0f) activeEventDominantHz = dominantHz

            val belowExit = magMps2 < effectiveThreshold * exitHysteresis
            if (belowExit) {
                val quietStart = quietSinceNs ?: nowNs.also { quietSinceNs = it }
                val quietDuration = nowNs - quietStart
                val totalDuration = nowNs - activeEventTriggerNs
                if (quietDuration >= postTriggerQuietNs || totalDuration >= maxEventDurationNs) {
                    finalizeActiveEvent(nowNs, maxStoredEvents)
                }
            } else {
                quietSinceNs = null
                if ((nowNs - activeEventTriggerNs) >= maxEventDurationNs) {
                    finalizeActiveEvent(nowNs, maxStoredEvents)
                }
            }
        }
    }

    fun startManualRecording() {
        manualRecordingSamples.clear()
        manualRecordingSamples.addAll(preTriggerRing)
        isManualRecording = true
    }

    fun stopManualRecording(): List<VibrationRecordedSample> {
        isManualRecording = false
        return manualRecordingSamples.toList()
    }

    fun getCurrentManualRecordingSnapshot(): List<VibrationRecordedSample> = manualRecordingSamples.toList()

    fun getPreTriggerBufferSnapshot(): List<VibrationRecordedSample> = preTriggerRing.toList()

    fun getActiveEventSamplesSnapshot(): List<VibrationRecordedSample> = activeEventSamples?.toList() ?: emptyList()

    fun clearRecordedEvents() {
        _recordedEvents.clear()
    }

    fun resetTriggerOnModeChange() {
        consecutiveAboveTrigger = 0
        isTriggered = false
        quietSinceNs = null
    }

    fun resetAll() {
        stabilityWindow.clear()
        preTriggerRing.clear()
        consecutiveAboveTrigger = 0
        isTriggered = false
        triggerEventCount = 0
        quietSinceNs = null
        activeEventSamples = null
        _recordedEvents.clear()
        isManualRecording = false
        manualRecordingSamples.clear()
    }

    private fun finalizeActiveEvent(endTimestampNs: Long, maxStoredEvents: Int) {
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
            while (_recordedEvents.size > maxStoredEvents) {
                _recordedEvents.removeLast()
            }
        }
        activeEventSamples = null
        isTriggered = false
        consecutiveAboveTrigger = 0
        quietSinceNs = null
    }
}
