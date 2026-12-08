package com.compass.app.utils

import androidx.compose.runtime.Immutable
import java.util.Locale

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

@Immutable
data class VibrationSample(
    val rawX: Float,
    val rawY: Float,
    val rawZ: Float,
    val timestampNs: Long,
    val angularSpeedRadPerSec: Float = 0f,
    val measuredSampleRateHz: Float = 0f,
)

@Immutable
data class VibrationGraphPoint(
    val timestampNs: Long,
    val ax: Float,
    val ay: Float,
    val az: Float,
    val magnitudeMps2: Float,
)

@Immutable
data class FftBin(
    val frequencyHz: Float,
    val amplitudeMps2: Float,
)

@Immutable
data class VibrationRecordedSample(
    val timestampNs: Long,
    val ax: Float,
    val ay: Float,
    val az: Float,
    val mag: Float,
    val rms: Float,
    val dominantHz: Float,
)

@Immutable
data class VibrationEventRecord(
    val id: Int,
    val triggerTimestampNs: Long,
    val endTimestampNs: Long,
    val peakPgaMps2: Float,
    val mmi: MmiScale,
    val dominantFrequencyHz: Float,
    val samples: List<VibrationRecordedSample>,
)

@Immutable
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
