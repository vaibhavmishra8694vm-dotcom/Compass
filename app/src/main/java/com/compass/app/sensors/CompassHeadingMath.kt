package com.compass.app.sensors

import android.hardware.SensorManager
import android.view.Surface
import androidx.compose.runtime.Immutable
import com.compass.app.data.InterferenceSensitivity
import com.compass.app.data.VerticalMode
import com.compass.app.utils.DirectionUtils
import com.compass.app.utils.SkyDisplayRotation
import com.compass.app.utils.SkyQuaternion
import kotlin.math.abs
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * Calibration accuracy reported by Android's magnetic/rotation sensors.
 */
enum class SensorAccuracy {
    HIGH,
    MEDIUM,
    LOW,
    UNRELIABLE,
}

/**
 * Classification of the measured ambient magnetic field strength in microtesla (uT).
 * Normal Earth magnetic field typically ranges between 25 uT and 65 uT at Normal sensitivity.
 */
enum class MagneticFieldStatus {
    GOOD,
    INTERFERENCE,
    INVALID,
}

/**
 * Combined reliability indicator shown in the Sensor Status info panel.
 */
enum class OverallCompassStatus {
    RELIABLE,
    CHECK_CALIBRATION,
    INTERFERENCE,
}

/**
 * Device holding posture used to switch between flat dial and upright camera-pointing tape.
 */
enum class PhonePosture {
    FLAT,
    UPRIGHT,
}

/**
 * UI-ready state of the device compass sensor pipeline.
 */
@Immutable
sealed interface CompassSensorStatus {
    data object WaitingForSensor : CompassSensorStatus

    @Immutable
    data class Active(
        val headingDegrees: Float,
        val accuracy: SensorAccuracy,
        val fieldMagnitudeUt: Float? = null,
        val isMagneticInterference: Boolean = false,
        val cameraPitchDegrees: Float = 0f,
        val estimatedUncertaintyDeg: Int = 5,
        val uprightHeadingDegrees: Float = headingDegrees,
        val uprightPitchDegrees: Float = cameraPitchDegrees,
        val flatHeadingDegrees: Float = headingDegrees,
        val cameraRollDegrees: Float = 0f,
        val uprightWorldQuaternion: SkyQuaternion? = null,
        val displayRotation: Int = SkyDisplayRotation.ROTATION_0,
        val isDisturbed: Boolean = false,
        val disturbanceMessage: String? = null,
        val rvVsAccelMagDeltaDeg: Float? = null,
    ) : CompassSensorStatus

    data object NoSensor : CompassSensorStatus

    @Immutable
    data class Error(val message: String) : CompassSensorStatus
}

/**
 * Combined lifecycle-aware snapshot emitted by [rememberCompassHeading].
 */
@Immutable
data class CompassHeadingState(
    val sensorStatus: CompassSensorStatus = CompassSensorStatus.WaitingForSensor,
    val detectedPosture: PhonePosture = PhonePosture.FLAT,
)

/**
 * Pure combiner for compass accuracy and magnetic interference state.
 */
fun combineCompassStatus(
    accuracy: SensorAccuracy,
    isMagneticInterference: Boolean,
): OverallCompassStatus = when {
    isMagneticInterference -> OverallCompassStatus.INTERFERENCE
    accuracy == SensorAccuracy.LOW || accuracy == SensorAccuracy.UNRELIABLE -> OverallCompassStatus.CHECK_CALIBRATION
    else -> OverallCompassStatus.RELIABLE
}

/**
 * Combines multiple active orientation/magnetometer/gravity accuracies using the lowest (worst)
 * reported accuracy so uncalibrated sensors are never masked.
 */
fun combineSensorAccuracies(vararg accuracies: SensorAccuracy?): SensorAccuracy {
    var worst: SensorAccuracy? = null
    for (acc in accuracies) {
        if (acc == null) continue
        if (worst == null || accuracyRank(acc) < accuracyRank(worst)) {
            worst = acc
        }
    }
    return worst ?: SensorAccuracy.MEDIUM
}

private fun accuracyRank(accuracy: SensorAccuracy): Int = when (accuracy) {
    SensorAccuracy.UNRELIABLE -> 0
    SensorAccuracy.LOW -> 1
    SensorAccuracy.MEDIUM -> 2
    SensorAccuracy.HIGH -> 3
}

/**
 * Estimates realistic compass heading uncertainty in whole degrees (`±X°`, floored at 2° and capped
 * at 30°) from Android's sensor accuracy rating, magnetic interference / field anomaly relative to
 * [sensitivity], and recent steady-state heading jitter.
 */
fun estimateHeadingUncertaintyDeg(
    accuracy: SensorAccuracy,
    isMagneticInterference: Boolean,
    fieldMagnitudeUt: Float?,
    headingJitterDeg: Float = 0f,
    sensitivity: InterferenceSensitivity = InterferenceSensitivity.NORMAL,
    isDisturbed: Boolean = false,
): Int {
    val baseDeg = when (accuracy) {
        SensorAccuracy.HIGH -> 3f
        SensorAccuracy.MEDIUM -> 6f
        SensorAccuracy.LOW -> 12f
        SensorAccuracy.UNRELIABLE -> 20f
    }
    val fieldAnomaly = fieldMagnitudeUt != null &&
        fieldMagnitudeUt.isFinite() &&
        (fieldMagnitudeUt < sensitivity.minNormalUt || fieldMagnitudeUt > sensitivity.maxNormalUt)
    val interferencePenalty = when {
        isDisturbed && (isMagneticInterference || fieldAnomaly) -> 12f
        isDisturbed || isMagneticInterference || fieldAnomaly -> 8f
        else -> 0f
    }
    val jitterPenalty = if (headingJitterDeg.isFinite() && headingJitterDeg > 0f) {
        headingJitterDeg.coerceAtMost(10f)
    } else {
        0f
    }
    val minFloor = if (isDisturbed) 15 else 2
    return (baseDeg + interferencePenalty + jitterPenalty).roundToInt().coerceIn(minFloor, 30)
}

/**
 * Computes RMS circular spread (in degrees) of the first [count] raw heading samples in [samples].
 * Returns 0 if fewer than 3 samples are available or if the user is actively turning the phone.
 */
fun computeCircularJitterDeg(samples: FloatArray, count: Int): Float {
    val n = count.coerceAtMost(samples.size)
    if (n < 3) return 0f
    // Ignore window when user is actively turning (any consecutive step >= 4 deg)
    for (i in 1 until n) {
        if (abs(DirectionUtils.shortestAngleDelta(samples[i - 1], samples[i])) >= 4f) {
            return 0f
        }
    }
    var sumSin = 0.0
    var sumCos = 0.0
    for (i in 0 until n) {
        val rad = Math.toRadians(samples[i].toDouble())
        sumSin += kotlin.math.sin(rad)
        sumCos += kotlin.math.cos(rad)
    }
    val meanDeg = DirectionUtils.normalizeAngle(
        Math.toDegrees(atan2(sumSin, sumCos)).toFloat(),
    )
    var sumSq = 0.0
    for (i in 0 until n) {
        val d = DirectionUtils.shortestAngleDelta(meanDeg, samples[i]).toDouble()
        sumSq += d * d
    }
    val rms = sqrt(sumSq / n).toFloat()
    return if (rms.isFinite()) rms else 0f
}

/**
 * Pure helper to compute magnetic field vector magnitude in microtesla (uT).
 */
fun computeFieldMagnitudeUt(x: Float, y: Float, z: Float): Float =
    sqrt(x * x + y * y + z * z)

/**
 * Pure classifier for magnetic field strength: within [sensitivity] range (default 25..65 uT) is Good;
 * finite readings outside range are Interference; non-finite or negative readings are Invalid.
 */
fun classifyMagneticFieldUt(
    magnitudeUt: Float,
    sensitivity: InterferenceSensitivity = InterferenceSensitivity.NORMAL,
): MagneticFieldStatus = when {
    !magnitudeUt.isFinite() || magnitudeUt < 0f -> MagneticFieldStatus.INVALID
    magnitudeUt in sensitivity.minNormalUt..sensitivity.maxNormalUt -> MagneticFieldStatus.GOOD
    else -> MagneticFieldStatus.INTERFERENCE
}

/**
 * Pure stateful debouncer ensuring abnormal magnetic readings persist for the threshold duration
 * before triggering a warning, preventing UI flicker from transient spikes.
 */
class InterferenceDebouncer(
    private val thresholdMs: Long? = null,
) {
    private var abnormalSinceMs: Long? = null

    fun reset() {
        abnormalSinceMs = null
    }

    fun update(
        magnitudeUt: Float,
        nowMs: Long,
        sensitivity: InterferenceSensitivity = InterferenceSensitivity.NORMAL,
        enabled: Boolean = true,
    ): Boolean {
        if (!enabled) {
            abnormalSinceMs = null
            return false
        }
        val effectiveThresholdMs = thresholdMs ?: sensitivity.debounceMs
        return when (classifyMagneticFieldUt(magnitudeUt, sensitivity)) {
            MagneticFieldStatus.GOOD -> {
                abnormalSinceMs = null
                false
            }
            MagneticFieldStatus.INTERFERENCE -> {
                val start = abnormalSinceMs ?: nowMs.also { abnormalSinceMs = it }
                (nowMs - start) >= effectiveThresholdMs
            }
            MagneticFieldStatus.INVALID -> {
                abnormalSinceMs = null
                false
            }
        }
    }

    companion object {
        const val INTERFERENCE_DEBOUNCE_MS = 1_500L
    }
}

private const val POSTURE_FLAT_MAX_DEG = 35f
private const val POSTURE_UPRIGHT_MIN_DEG = 55f
internal const val MAX_CAMERA_PITCH_DEG = 89.9f

/**
 * Pure classifier that determines whether the phone is held [PhonePosture.FLAT] or
 * [PhonePosture.UPRIGHT] from the 3D gravity vector, with hysteresis between 35° and 55°
 * from horizontal so holding near 45° does not flicker between modes.
 */
fun classifyPostureFromGravity(
    gx: Float,
    gy: Float,
    gz: Float,
    previousPosture: PhonePosture = PhonePosture.FLAT,
): PhonePosture {
    val horizontalMag = sqrt(gx * gx + gy * gy)
    val verticalMag = abs(gz)
    if (horizontalMag == 0f && verticalMag == 0f) return previousPosture

    // Angle of screen plane from horizontal works identically face-up, face-down, portrait, or landscape
    val tiltFromHorizontalDeg = Math.toDegrees(
        atan2(horizontalMag.toDouble(), verticalMag.toDouble()),
    ).toFloat()

    return when {
        tiltFromHorizontalDeg <= POSTURE_FLAT_MAX_DEG -> PhonePosture.FLAT
        tiltFromHorizontalDeg >= POSTURE_UPRIGHT_MIN_DEG -> PhonePosture.UPRIGHT
        else -> previousPosture
    }
}

/**
 * Resolves the effective [PhonePosture] from the user's [VerticalMode] setting and detected posture.
 */
fun resolveEffectivePosture(
    detectedPosture: PhonePosture,
    verticalMode: VerticalMode,
): PhonePosture = when (verticalMode) {
    VerticalMode.AUTO -> detectedPosture
    VerticalMode.ALWAYS_FLAT -> PhonePosture.FLAT
    VerticalMode.ALWAYS_VERTICAL -> PhonePosture.UPRIGHT
}

/**
 * Projects a raw [CompassSensorStatus] for a requested [verticalMode] and [interferenceWarningEnabled],
 * keeping [CompassSensorStatus.Active.headingDegrees] consistent with the selected mode.
 */
fun projectSensorStatusForVerticalMode(
    rawStatus: CompassSensorStatus,
    verticalMode: VerticalMode,
    interferenceWarningEnabled: Boolean = true,
): CompassSensorStatus {
    if (rawStatus !is CompassSensorStatus.Active) return rawStatus
    val postureHeading = when (verticalMode) {
        VerticalMode.ALWAYS_VERTICAL -> rawStatus.uprightHeadingDegrees
        VerticalMode.ALWAYS_FLAT -> rawStatus.flatHeadingDegrees
        VerticalMode.AUTO -> rawStatus.headingDegrees
    }
    val posturePitch = when (verticalMode) {
        VerticalMode.ALWAYS_VERTICAL -> rawStatus.uprightPitchDegrees
        VerticalMode.ALWAYS_FLAT,
        VerticalMode.AUTO -> rawStatus.cameraPitchDegrees
    }
    return rawStatus.copy(
        headingDegrees = postureHeading,
        cameraPitchDegrees = posturePitch,
        isMagneticInterference = if (interferenceWarningEnabled) rawStatus.isMagneticInterference else false,
    )
}

/**
 * Selects [SensorManager.remapCoordinateSystem] axes for [posture] and [displayRotation].
 *
 * For portrait [PhonePosture.UPRIGHT], `AXIS_X to AXIS_Z` maps device `+Y` (top of phone) to `+Z_new`
 * so the new forward axis `+Y_new` equals `-Z_device` — the direction the back camera points.
 */
internal fun selectRemapAxes(
    posture: PhonePosture,
    displayRotation: Int,
): Pair<Int, Int> = when (posture) {
    PhonePosture.FLAT -> when (displayRotation) {
        Surface.ROTATION_90 -> SensorManager.AXIS_Y to SensorManager.AXIS_MINUS_X
        Surface.ROTATION_180 -> SensorManager.AXIS_MINUS_X to SensorManager.AXIS_MINUS_Y
        Surface.ROTATION_270 -> SensorManager.AXIS_MINUS_Y to SensorManager.AXIS_X
        else -> SensorManager.AXIS_X to SensorManager.AXIS_Y
    }
    PhonePosture.UPRIGHT -> when (displayRotation) {
        Surface.ROTATION_90 -> SensorManager.AXIS_Z to SensorManager.AXIS_MINUS_X
        Surface.ROTATION_180 -> SensorManager.AXIS_MINUS_X to SensorManager.AXIS_MINUS_Z
        Surface.ROTATION_270 -> SensorManager.AXIS_MINUS_Z to SensorManager.AXIS_X
        else -> SensorManager.AXIS_X to SensorManager.AXIS_Z
    }
}

/**
 * Pure helper that computes the compass heading in `[0, 360)` degrees and camera elevation pitch
 * in `[-89.9, 89.9]` degrees from a 3x3 row-major [rotationMatrix] for [posture] and [displayRotation].
 */
fun computeHeadingAndPitchFromRotationMatrix(
    rotationMatrix: FloatArray,
    posture: PhonePosture,
    displayRotation: Int = Surface.ROTATION_0,
    remappedBuffer: FloatArray = FloatArray(9),
    orientationBuffer: FloatArray = FloatArray(3),
): Pair<Float, Float> {
    require(rotationMatrix.size >= 9) { "rotationMatrix must have at least 9 elements" }
    require(remappedBuffer.size >= 9) { "remappedBuffer must have at least 9 elements" }
    require(orientationBuffer.size >= 3) { "orientationBuffer must have at least 3 elements" }
    val (axisX, axisY) = selectRemapAxes(
        posture = posture,
        displayRotation = displayRotation,
    )
    // Prefer Android's framework remapCoordinateSystem when available, and fall back to the
    // exact pure AOSP implementation if framework remap returns false or leaves unpopulated/non-finite entries.
    val remappedByFramework = runCatching {
        SensorManager.remapCoordinateSystem(rotationMatrix, axisX, axisY, remappedBuffer)
    }.getOrDefault(false)
    val remappedValid = remappedByFramework &&
        remappedBuffer.all { it.isFinite() } &&
        (remappedBuffer[0] != 0f || remappedBuffer[1] != 0f || remappedBuffer[2] != 0f ||
            remappedBuffer[4] != 0f || remappedBuffer[5] != 0f || remappedBuffer[8] != 0f)
    if (!remappedValid) {
        remapCoordinateSystemPure(rotationMatrix, axisX, axisY, remappedBuffer)
    }
    if (!remappedBuffer[1].isFinite() || !remappedBuffer[4].isFinite() || !remappedBuffer[7].isFinite()) {
        return 0f to 0f
    }

    // Compute azimuth and pitch from Column 1 of the remapped rotation matrix
    // (matches SensorManager.getOrientation(remappedBuffer, orientationBuffer) exactly).
    orientationBuffer[0] = atan2(remappedBuffer[1].toDouble(), remappedBuffer[4].toDouble()).toFloat()
    orientationBuffer[1] = asin((-remappedBuffer[7]).coerceIn(-1f, 1f).toDouble()).toFloat()
    orientationBuffer[2] = atan2((-remappedBuffer[6]).toDouble(), remappedBuffer[8].toDouble()).toFloat()
    runCatching {
        SensorManager.getOrientation(remappedBuffer, orientationBuffer)
    }
    // If running against unmocked android.jar stubs in JVM unit tests where getOrientation is a no-op,
    // or if framework returned non-finite angles, restore the exact atan2/asin values.
    if (!orientationBuffer[0].isFinite() ||
        !orientationBuffer[1].isFinite() ||
        (orientationBuffer[0] == 0f && (remappedBuffer[1] != 0f || remappedBuffer[4] < 0f))
    ) {
        orientationBuffer[0] = atan2(remappedBuffer[1].toDouble(), remappedBuffer[4].toDouble()).toFloat()
        orientationBuffer[1] = asin((-remappedBuffer[7]).coerceIn(-1f, 1f).toDouble()).toFloat()
        orientationBuffer[2] = atan2((-remappedBuffer[6]).toDouble(), remappedBuffer[8].toDouble()).toFloat()
    }

    val headingDegrees = DirectionUtils.normalizeAngle(
        Math.toDegrees(orientationBuffer[0].toDouble()).toFloat(),
    )
    val pitchDegrees = (-Math.toDegrees(orientationBuffer[1].toDouble()).toFloat())
        .coerceIn(-MAX_CAMERA_PITCH_DEG, MAX_CAMERA_PITCH_DEG)
    return headingDegrees to pitchDegrees
}

/**
 * Pure helper returning only the normalized compass heading `[0, 360)` in degrees from a
 * 3x3 row-major [rotationMatrix] for the given [posture] and [displayRotation].
 */
fun computeHeadingFromRotationMatrix(
    rotationMatrix: FloatArray,
    posture: PhonePosture,
    displayRotation: Int = Surface.ROTATION_0,
): Float = computeHeadingAndPitchFromRotationMatrix(
    rotationMatrix = rotationMatrix,
    posture = posture,
    displayRotation = displayRotation,
).first

/**
 * Extracts raw un-remapped azimuth in `[0, 360)` directly from column 1 of [rotationMatrix].
 */
fun computeUnremappedYawDeg(rotationMatrix: FloatArray): Float? {
    if (rotationMatrix.size < 9 || !rotationMatrix[1].isFinite() || !rotationMatrix[4].isFinite()) {
        return null
    }
    return DirectionUtils.normalizeAngle(
        Math.toDegrees(atan2(rotationMatrix[1].toDouble(), rotationMatrix[4].toDouble())).toFloat(),
    )
}

/**
 * Pure implementation of AOSP's `SensorManager.remapCoordinateSystemImpl` for 3x3 matrices,
 * ensuring deterministic behavior in both Android runtimes and pure JVM unit tests.
 */
internal fun remapCoordinateSystemPure(
    inR: FloatArray,
    X: Int,
    Y: Int,
    outR: FloatArray,
): Boolean {
    if (inR.size < 9 || outR.size < 9) return false
    if ((X and 0x7C) != 0 || (Y and 0x7C) != 0) return false
    if ((X and 0x3) == 0 || (Y and 0x3) == 0) return false
    if ((X and 0x3) == (Y and 0x3)) return false

    var Z = X xor Y
    val x = (X and 0x3) - 1
    val y = (Y and 0x3) - 1
    val z = (Z and 0x3) - 1

    val axisY = (z + 1) % 3
    val axisZ = (z + 2) % 3
    if (((x xor axisY) or (y xor axisZ)) != 0) {
        Z = Z xor 0x80
    }

    val sx = X >= 0x80
    val sy = Y >= 0x80
    val sz = Z >= 0x80

    for (j in 0 until 3) {
        val offset = j * 3
        for (i in 0 until 3) {
            if (x == i) outR[offset + i] = if (sx) -inR[offset + 0] else inR[offset + 0]
            if (y == i) outR[offset + i] = if (sy) -inR[offset + 1] else inR[offset + 1]
            if (z == i) outR[offset + i] = if (sz) -inR[offset + 2] else inR[offset + 2]
        }
    }
    return true
}

/**
 * Maps `android.view.Surface.ROTATION_*` constants to pure-Kotlin [SkyDisplayRotation].
 */
fun androidDisplayRotationToSky(displayRotation: Int): Int = when (displayRotation) {
    Surface.ROTATION_90 -> SkyDisplayRotation.ROTATION_90
    Surface.ROTATION_180 -> SkyDisplayRotation.ROTATION_180
    Surface.ROTATION_270 -> SkyDisplayRotation.ROTATION_270
    else -> SkyDisplayRotation.ROTATION_0
}

/**
 * Rounds any degree value into the canonical `[0, 359]` integer display range.
 */
fun Float.roundedDegrees(): Int = (DirectionUtils.normalizeAngle(this).roundToInt()) % 360
