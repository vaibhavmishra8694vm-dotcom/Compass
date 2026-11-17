package com.example.sensors

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.hardware.display.DisplayManager
import android.os.SystemClock
import android.view.Display
import android.view.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.HeadingSmoothing
import com.example.data.InterferenceSensitivity
import com.example.data.VerticalMode
import com.example.utils.AppErrorReporter
import com.example.utils.DirectionUtils
import com.example.utils.PermissionManager
import com.example.utils.PermissionState
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.callbackFlow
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
 * Pure helper to compute magnetic field vector magnitude in microtesla (uT).
 */
fun computeFieldMagnitudeUt(x: Float, y: Float, z: Float): Float =
    sqrt(x * x + y * y + z * z)

/**
 * Pure classifier for magnetic field strength: within [sensitivity] range (default 25..65 uT) is Good;
 * outside is Interference.
 */
fun classifyMagneticFieldUt(
    magnitudeUt: Float,
    sensitivity: InterferenceSensitivity = InterferenceSensitivity.NORMAL,
): MagneticFieldStatus =
    if (magnitudeUt in sensitivity.minNormalUt..sensitivity.maxNormalUt) {
        MagneticFieldStatus.GOOD
    } else {
        MagneticFieldStatus.INTERFERENCE
    }

/**
 * Pure stateful debouncer ensuring abnormal magnetic readings persist for the threshold duration
 * before triggering a warning, preventing UI flicker from transient spikes.
 */
class InterferenceDebouncer(
    private val thresholdMs: Long? = null,
) {
    private var abnormalSinceMs: Long? = null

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
        }
    }

    companion object {
        const val INTERFERENCE_DEBOUNCE_MS = 1_500L
    }
}

/**
 * Device holding posture used to switch between flat dial and upright camera-pointing tape.
 */
enum class PhonePosture {
    FLAT,
    UPRIGHT,
}

private const val POSTURE_FLAT_MAX_DEG = 35f
private const val POSTURE_UPRIGHT_MIN_DEG = 55f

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
        atan2(horizontalMag.toDouble(), verticalMag.toDouble())
    ).toFloat()

    return when {
        tiltFromHorizontalDeg <= POSTURE_FLAT_MAX_DEG -> PhonePosture.FLAT
        tiltFromHorizontalDeg >= POSTURE_UPRIGHT_MIN_DEG -> PhonePosture.UPRIGHT
        else -> previousPosture
    }
}

fun resolveEffectivePosture(
    detectedPosture: PhonePosture,
    verticalMode: VerticalMode,
): PhonePosture = when (verticalMode) {
    VerticalMode.AUTO -> detectedPosture
    VerticalMode.ALWAYS_FLAT -> PhonePosture.FLAT
    VerticalMode.ALWAYS_VERTICAL -> PhonePosture.UPRIGHT
}

/**
 * Selects [SensorManager.remapCoordinateSystem] axes for [posture] and [displayRotation].
 *
 * Why `AXIS_X to AXIS_Z` is used for portrait [PhonePosture.UPRIGHT]:
 * In [SensorManager.remapCoordinateSystem], `X` and `Y` specify which **new** coordinate axes
 * receive the device `+X` and device `+Y` vectors. When held upright in portrait (`ROTATION_0`),
 * device `+X` points right (`+X_new`) and device `+Y` (top of phone) points skyward (`+Z_new`).
 * By the right-hand rule (`Z_device = X_new × Z_new = -Y_new`), the new `+Y_new` forward axis
 * (Column 1 of `outR`, whose horizontal projection is read by [SensorManager.getOrientation] as
 * the azimuth) equals `-Z_device` — the direction the **back camera** points. Using `AXIS_MINUS_Z`
 * mapped `+Y_new` to `+Z_device` (the front screen), which was 180° opposite.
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
 * in `[-85, 85]` degrees from a 3x3 row-major [rotationMatrix] for [posture] and [displayRotation].
 */
fun computeHeadingAndPitchFromRotationMatrix(
    rotationMatrix: FloatArray,
    posture: PhonePosture,
    displayRotation: Int = Surface.ROTATION_0,
    remappedBuffer: FloatArray = FloatArray(9),
    orientationBuffer: FloatArray = FloatArray(3),
): Pair<Float, Float> {
    require(rotationMatrix.size >= 9) { "rotationMatrix must have at least 9 elements" }
    val (axisX, axisY) = selectRemapAxes(
        posture = posture,
        displayRotation = displayRotation,
    )
    // Always populate remappedBuffer using the exact AOSP remapCoordinateSystem algorithm first,
    // and also call SensorManager.remapCoordinateSystem when running on an Android runtime.
    remapCoordinateSystemPure(rotationMatrix, axisX, axisY, remappedBuffer)
    runCatching {
        SensorManager.remapCoordinateSystem(rotationMatrix, axisX, axisY, remappedBuffer)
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
    // ensure orientationBuffer retains the exact atan2/asin values.
    if (orientationBuffer[0] == 0f && (remappedBuffer[1] != 0f || remappedBuffer[4] < 0f)) {
        orientationBuffer[0] = atan2(remappedBuffer[1].toDouble(), remappedBuffer[4].toDouble()).toFloat()
        orientationBuffer[1] = asin((-remappedBuffer[7]).coerceIn(-1f, 1f).toDouble()).toFloat()
        orientationBuffer[2] = atan2((-remappedBuffer[6]).toDouble(), remappedBuffer[8].toDouble()).toFloat()
    }

    val headingDegrees = DirectionUtils.normalizeAngle(
        Math.toDegrees(orientationBuffer[0].toDouble()).toFloat()
    )
    val pitchDegrees = (-Math.toDegrees(orientationBuffer[1].toDouble()).toFloat())
        .coerceIn(-85f, 85f)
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
 * UI-ready state of the device compass sensor pipeline.
 */
sealed interface CompassSensorStatus {
    data object WaitingForSensor : CompassSensorStatus
    data class Active(
        val headingDegrees: Float,
        val accuracy: SensorAccuracy,
        val fieldMagnitudeUt: Float? = null,
        val isMagneticInterference: Boolean = false,
        val cameraPitchDegrees: Float = 0f,
    ) : CompassSensorStatus
    data object NoSensor : CompassSensorStatus
    data class Error(val message: String) : CompassSensorStatus
}

data class CompassHeadingState(
    val sensorStatus: CompassSensorStatus = CompassSensorStatus.WaitingForSensor,
    val detectedPosture: PhonePosture = PhonePosture.FLAT,
)

/**
 * Observes Android orientation sensors and emits adaptive time-smoothed magnetic headings in [0, 360)
 * along with smoothed magnetic field strength (uT) and debounced interference detection.
 *
 * Strategy:
 * 1. Prefer [Sensor.TYPE_ROTATION_VECTOR] at [SensorManager.SENSOR_DELAY_GAME] for fast heading
 *    response, while sampling [Sensor.TYPE_MAGNETIC_FIELD] at [SensorManager.SENSOR_DELAY_NORMAL]
 *    for battery-friendly ambient field magnitude (uT) and interference monitoring.
 * 2. Fall back to [Sensor.TYPE_ACCELEROMETER] + [Sensor.TYPE_MAGNETIC_FIELD] both at
 *    [SensorManager.SENSOR_DELAY_GAME] if rotation vector is unavailable on the device.
 */
class CompassHeadingMonitor(context: Context) {

    private val appContext = context.applicationContext
    private val sensorManager = runCatching {
        appContext.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
    }.getOrNull()
    private val displayManager = runCatching {
        appContext.getSystemService(Context.DISPLAY_SERVICE) as? DisplayManager
    }.getOrNull()

    private val _posture = MutableStateFlow(PhonePosture.FLAT)
    val posture: StateFlow<PhonePosture> = _posture.asStateFlow()

    fun observeHeading(
        stillAlphaFlow: StateFlow<Float>? = null,
        verticalModeFlow: StateFlow<VerticalMode>? = null,
        interferenceWarningEnabledFlow: StateFlow<Boolean>? = null,
        interferenceSensitivityFlow: StateFlow<InterferenceSensitivity>? = null,
    ): Flow<CompassSensorStatus> = callbackFlow {
        if (PermissionManager.getSensorPermissionState(appContext) != PermissionState.Granted ||
            !PermissionManager.canAccessCompassSensors(appContext)
        ) {
            trySend(CompassSensorStatus.NoSensor)
            close()
            return@callbackFlow
        }

        val manager = sensorManager
        if (manager == null) {
            trySend(CompassSensorStatus.NoSensor)
            close()
            return@callbackFlow
        }

        val rotationVectorSensor = runCatching { manager.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR) }.getOrNull()
        val accelerometerSensor = runCatching { manager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER) }.getOrNull()
        val magnetometerSensor = runCatching { manager.getDefaultSensor(Sensor.TYPE_MAGNETIC_FIELD) }.getOrNull()
        val gravitySensor = runCatching { manager.getDefaultSensor(Sensor.TYPE_GRAVITY) }.getOrNull()

        val useRotationVector = rotationVectorSensor != null
        val useFallbackPair = !useRotationVector && accelerometerSensor != null && magnetometerSensor != null

        if (!useRotationVector && !useFallbackPair) {
            trySend(CompassSensorStatus.NoSensor)
            close()
            return@callbackFlow
        }

        trySend(CompassSensorStatus.WaitingForSensor)

        var smoothedHeading: Float? = null
        var smoothedCameraPitchDeg: Float = 0f
        var lastHeadingTimestampNs: Long? = null
        var lastEmittedHeading: Float? = null
        var lastEmittedAccuracy: SensorAccuracy? = null
        var lastEmittedInterference: Boolean? = null
        var lastEmittedFieldUt: Float? = null

        var smoothedFieldUt: Float? = null
        var isInterferenceActive = false
        var currentAccuracy = SensorAccuracy.MEDIUM
        val interferenceDebouncer = InterferenceDebouncer()

        val rotationVectorClamped = FloatArray(4)
        val rotationMatrix = FloatArray(9)
        val remappedMatrix = FloatArray(9)
        val orientationAngles = FloatArray(3)
        val gravityReading = FloatArray(3)
        val geomagneticReading = FloatArray(3)
        val postureGravity = FloatArray(3)
        var hasPostureGravity = false
        var hasGravity = false
        var hasGeomagnetic = false
        var hasRotationMatrix = false

        var lastEffectivePosture = resolveEffectivePosture(
            detectedPosture = _posture.value,
            verticalMode = verticalModeFlow?.value ?: VerticalMode.AUTO,
        )

        fun emitCurrentState(headingOverride: Float? = null) {
            val heading = headingOverride ?: lastEmittedHeading ?: smoothedHeading ?: return
            if (!heading.isFinite()) return
            lastEmittedHeading = heading
            lastEmittedAccuracy = currentAccuracy
            lastEmittedInterference = isInterferenceActive
            lastEmittedFieldUt = smoothedFieldUt
            trySend(
                CompassSensorStatus.Active(
                    headingDegrees = heading,
                    accuracy = currentAccuracy,
                    fieldMagnitudeUt = smoothedFieldUt,
                    isMagneticInterference = isInterferenceActive,
                    cameraPitchDegrees = smoothedCameraPitchDeg,
                )
            )
        }

        fun currentEffectivePosture(): PhonePosture = resolveEffectivePosture(
            detectedPosture = _posture.value,
            verticalMode = verticalModeFlow?.value ?: VerticalMode.AUTO,
        )

        fun emitHeadingDegrees(rawDegrees: Float, eventTimestampNs: Long, postureChanged: Boolean) {
            if (!rawDegrees.isFinite()) return
            val deltaTimeMs = lastHeadingTimestampNs?.let { prevNs ->
                ((eventTimestampNs - prevNs) / 1_000_000L).coerceAtLeast(1L)
            } ?: DEFAULT_SAMPLE_INTERVAL_MS
            lastHeadingTimestampNs = eventTimestampNs

            val stillAlpha = stillAlphaFlow?.value ?: DEFAULT_STILL_ALPHA
            val updatedHeading = DirectionUtils.applyAdaptiveCircularFilter(
                previous = smoothedHeading,
                target = rawDegrees,
                stillAlpha = stillAlpha,
                deltaTimeMs = deltaTimeMs,
            )
            smoothedHeading = updatedHeading

            // Skip tiny (< 0.3°) heading changes to avoid needless recomposition while keeping state fresh
            val prevEmitted = lastEmittedHeading
            val deltaFromEmitted = prevEmitted?.let {
                abs(DirectionUtils.shortestAngleDelta(it, updatedHeading))
            }
            val metadataChanged = isInterferenceActive != lastEmittedInterference ||
                currentAccuracy != lastEmittedAccuracy
            if (postureChanged ||
                prevEmitted == null ||
                (deltaFromEmitted != null && deltaFromEmitted >= MIN_HEADING_EMIT_DELTA_DEG) ||
                metadataChanged
            ) {
                emitCurrentState(headingOverride = updatedHeading)
            }
        }

        fun remapAndComputeAzimuth(eventTimestampNs: Long) {
            val effectivePosture = currentEffectivePosture()
            val postureChanged = effectivePosture != lastEffectivePosture
            if (postureChanged) {
                // Reset filter across posture switches so flat/upright transitions snap cleanly
                // without dragging through stale filter state.
                lastEffectivePosture = effectivePosture
                smoothedHeading = null
                lastHeadingTimestampNs = null
            }

            val displayRotation = runCatching {
                displayManager?.getDisplay(Display.DEFAULT_DISPLAY)?.rotation
            }.getOrNull() ?: Surface.ROTATION_0
            val (rawHeadingDegrees, rawCameraPitchDeg) = computeHeadingAndPitchFromRotationMatrix(
                rotationMatrix = rotationMatrix,
                posture = effectivePosture,
                displayRotation = displayRotation,
                remappedBuffer = remappedMatrix,
                orientationBuffer = orientationAngles,
            )
            if (rawCameraPitchDeg.isFinite()) {
                smoothedCameraPitchDeg += PITCH_LOW_PASS_ALPHA * (rawCameraPitchDeg - smoothedCameraPitchDeg)
            }
            emitHeadingDegrees(rawHeadingDegrees, eventTimestampNs, postureChanged)
        }

        fun updatePostureFromGravity(gx: Float, gy: Float, gz: Float, eventTimestampNs: Long) {
            if (!gx.isFinite() || !gy.isFinite() || !gz.isFinite()) return
            val nextPosture = classifyPostureFromGravity(
                gx = gx,
                gy = gy,
                gz = gz,
                previousPosture = _posture.value,
            )
            if (nextPosture != _posture.value) {
                _posture.value = nextPosture
                if (hasRotationMatrix) {
                    remapAndComputeAzimuth(eventTimestampNs)
                }
            }
        }

        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                try {
                    val values = event.values
                    if (values == null || values.size < 3) return
                    when (event.sensor.type) {
                        Sensor.TYPE_ROTATION_VECTOR -> {
                            // Some Android devices/emulators emit 5+ elements for TYPE_ROTATION_VECTOR,
                            // which causes SensorManager.getRotationMatrixFromVector to throw
                            // IllegalArgumentException unless clamped to 4 elements.
                            if (values.size > 4) {
                                System.arraycopy(values, 0, rotationVectorClamped, 0, 4)
                                SensorManager.getRotationMatrixFromVector(rotationMatrix, rotationVectorClamped)
                            } else {
                                SensorManager.getRotationMatrixFromVector(rotationMatrix, values)
                            }
                            hasRotationMatrix = true
                            remapAndComputeAzimuth(event.timestamp)
                        }
                        Sensor.TYPE_GRAVITY -> {
                            updatePostureFromGravity(
                                gx = values[0],
                                gy = values[1],
                                gz = values[2],
                                eventTimestampNs = event.timestamp,
                            )
                        }
                        Sensor.TYPE_ACCELEROMETER -> {
                            System.arraycopy(values, 0, gravityReading, 0, 3)
                            hasGravity = true

                            if (gravitySensor == null) {
                                // Low-pass filter accelerometer fallback to isolate gravity for posture classification
                                if (!hasPostureGravity) {
                                    System.arraycopy(values, 0, postureGravity, 0, 3)
                                    hasPostureGravity = true
                                } else {
                                    postureGravity[0] += POSTURE_ACCEL_LOW_PASS_ALPHA * (values[0] - postureGravity[0])
                                    postureGravity[1] += POSTURE_ACCEL_LOW_PASS_ALPHA * (values[1] - postureGravity[1])
                                    postureGravity[2] += POSTURE_ACCEL_LOW_PASS_ALPHA * (values[2] - postureGravity[2])
                                }
                                updatePostureFromGravity(
                                    gx = postureGravity[0],
                                    gy = postureGravity[1],
                                    gz = postureGravity[2],
                                    eventTimestampNs = event.timestamp,
                                )
                            }

                            if (!useRotationVector && hasGeomagnetic &&
                                SensorManager.getRotationMatrix(rotationMatrix, null, gravityReading, geomagneticReading)
                            ) {
                                hasRotationMatrix = true
                                remapAndComputeAzimuth(event.timestamp)
                            }
                        }
                        Sensor.TYPE_MAGNETIC_FIELD -> {
                            System.arraycopy(values, 0, geomagneticReading, 0, 3)
                            hasGeomagnetic = true

                            // Smooth ambient field strength in uT and debounce interference warning (~1.5s)
                            val rawUt = computeFieldMagnitudeUt(
                                values[0],
                                values[1],
                                values[2],
                            )
                            val filteredUt = smoothedFieldUt?.let {
                                it + FIELD_LOW_PASS_ALPHA * (rawUt - it)
                            } ?: rawUt
                            smoothedFieldUt = filteredUt
                            isInterferenceActive = interferenceDebouncer.update(
                                magnitudeUt = filteredUt,
                                nowMs = SystemClock.elapsedRealtime(),
                                sensitivity = interferenceSensitivityFlow?.value ?: InterferenceSensitivity.NORMAL,
                                enabled = interferenceWarningEnabledFlow?.value ?: true,
                            )

                            if (!useRotationVector && hasGravity &&
                                SensorManager.getRotationMatrix(rotationMatrix, null, gravityReading, geomagneticReading)
                            ) {
                                hasRotationMatrix = true
                                remapAndComputeAzimuth(event.timestamp)
                            } else {
                                val interferenceChanged = isInterferenceActive != lastEmittedInterference
                                val fieldChanged = lastEmittedFieldUt == null ||
                                    abs(filteredUt - (lastEmittedFieldUt ?: filteredUt)) >= MIN_FIELD_EMIT_DELTA_UT
                                if (interferenceChanged || fieldChanged) {
                                    emitCurrentState()
                                }
                            }
                        }
                    }
                } catch (err: Throwable) {
                    val detail = AppErrorReporter.recordError("CompassSensor", err)
                    if (lastEmittedHeading == null) {
                        trySend(CompassSensorStatus.Error(detail))
                    }
                }
            }

            override fun onAccuracyChanged(sensor: Sensor, accuracy: Int) {
                try {
                    // Only update accuracy from rotation vector or magnetometer (accelerometer accuracy isn't magnetic)
                    if (sensor.type == Sensor.TYPE_ROTATION_VECTOR || sensor.type == Sensor.TYPE_MAGNETIC_FIELD) {
                        val mappedAccuracy = when (accuracy) {
                            SensorManager.SENSOR_STATUS_ACCURACY_HIGH -> SensorAccuracy.HIGH
                            SensorManager.SENSOR_STATUS_ACCURACY_MEDIUM -> SensorAccuracy.MEDIUM
                            SensorManager.SENSOR_STATUS_ACCURACY_LOW -> SensorAccuracy.LOW
                            else -> SensorAccuracy.UNRELIABLE
                        }
                        if (mappedAccuracy != currentAccuracy) {
                            currentAccuracy = mappedAccuracy
                            emitCurrentState()
                        }
                    }
                } catch (err: Throwable) {
                    AppErrorReporter.recordError("CompassAccuracy", err)
                }
            }
        }

        val registered = try {
            if (useRotationVector) {
                val rvOk = manager.registerListener(listener, rotationVectorSensor, SensorManager.SENSOR_DELAY_GAME)
                // Keep ambient uT reading & interference warning at a slower rate to save battery
                if (magnetometerSensor != null) {
                    runCatching {
                        manager.registerListener(listener, magnetometerSensor, SensorManager.SENSOR_DELAY_NORMAL)
                    }
                }
                // Observe gravity (with accelerometer fallback) at UI rate for flat/upright posture detection
                if (gravitySensor != null) {
                    runCatching {
                        manager.registerListener(listener, gravitySensor, SensorManager.SENSOR_DELAY_UI)
                    }
                } else if (accelerometerSensor != null) {
                    runCatching {
                        manager.registerListener(listener, accelerometerSensor, SensorManager.SENSOR_DELAY_UI)
                    }
                }
                rvOk
            } else {
                val accOk = manager.registerListener(listener, accelerometerSensor, SensorManager.SENSOR_DELAY_GAME)
                val magOk = manager.registerListener(listener, magnetometerSensor, SensorManager.SENSOR_DELAY_GAME)
                if (gravitySensor != null) {
                    runCatching {
                        manager.registerListener(listener, gravitySensor, SensorManager.SENSOR_DELAY_UI)
                    }
                }
                accOk && magOk
            }
        } catch (err: Throwable) {
            AppErrorReporter.recordError("CompassSensorReg", err)
            false
        }

        if (!registered) {
            runCatching { manager.unregisterListener(listener) }
            trySend(CompassSensorStatus.Error("Unable to register orientation sensor listener."))
            close()
            return@callbackFlow
        }

        awaitClose {
            runCatching { manager.unregisterListener(listener) }
        }
    }

    private companion object {
        const val DEFAULT_STILL_ALPHA = 0.10f
        const val DEFAULT_SAMPLE_INTERVAL_MS = 20L
        const val FIELD_LOW_PASS_ALPHA = 0.15f
        const val POSTURE_ACCEL_LOW_PASS_ALPHA = 0.15f
        const val PITCH_LOW_PASS_ALPHA = 0.20f
        const val MIN_HEADING_EMIT_DELTA_DEG = 0.3f
        const val MIN_FIELD_EMIT_DELTA_UT = 0.5f
    }
}

/**
 * Reusable Compose hook (lifecycle-aware) that observes the device compass heading and posture.
 * Collects only while the lifecycle is at least [Lifecycle.State.STARTED] (screen visible)
 * and unregisters sensors automatically when backgrounded or navigated away.
 */
@Composable
fun rememberCompassHeading(
    smoothing: HeadingSmoothing = HeadingSmoothing.MEDIUM,
    verticalMode: VerticalMode = VerticalMode.AUTO,
    interferenceWarningEnabled: Boolean = true,
    interferenceSensitivity: InterferenceSensitivity = InterferenceSensitivity.NORMAL,
): CompassHeadingState {
    val appContext = LocalContext.current.applicationContext
    val stillAlphaFlow = remember { MutableStateFlow(smoothing.stillAlpha) }
    val verticalModeFlow = remember { MutableStateFlow(verticalMode) }
    val interferenceWarningFlow = remember { MutableStateFlow(interferenceWarningEnabled) }
    val interferenceSensitivityFlow = remember { MutableStateFlow(interferenceSensitivity) }
    SideEffect {
        stillAlphaFlow.value = smoothing.stillAlpha
        verticalModeFlow.value = verticalMode
        interferenceWarningFlow.value = interferenceWarningEnabled
        interferenceSensitivityFlow.value = interferenceSensitivity
    }
    val monitor = remember(appContext) { CompassHeadingMonitor(appContext) }
    val headingFlow = remember(monitor) {
        monitor.observeHeading(
            stillAlphaFlow = stillAlphaFlow,
            verticalModeFlow = verticalModeFlow,
            interferenceWarningEnabledFlow = interferenceWarningFlow,
            interferenceSensitivityFlow = interferenceSensitivityFlow,
        )
    }
    val rawStatus = headingFlow.collectAsStateWithLifecycle(
        initialValue = CompassSensorStatus.WaitingForSensor,
        minActiveState = Lifecycle.State.STARTED,
    ).value
    val sensorStatus = if (rawStatus is CompassSensorStatus.Active && !interferenceWarningEnabled) {
        rawStatus.copy(isMagneticInterference = false)
    } else {
        rawStatus
    }
    val detectedPosture = monitor.posture.collectAsStateWithLifecycle(
        initialValue = PhonePosture.FLAT,
        minActiveState = Lifecycle.State.STARTED,
    ).value
    return CompassHeadingState(
        sensorStatus = sensorStatus,
        detectedPosture = detectedPosture,
    )
}

fun Float.roundedDegrees(): Int = (DirectionUtils.normalizeAngle(this).roundToInt()) % 360
