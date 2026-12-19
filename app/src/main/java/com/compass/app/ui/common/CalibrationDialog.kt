package com.compass.app.ui.common

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.ModalBottomSheetProperties
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.compass.app.AppContainer
import com.compass.app.R
import com.compass.app.data.AppSettings
import com.compass.app.sensors.CalibrationHygieneConstants
import com.compass.app.sensors.CompassCalibrationRecord
import com.compass.app.sensors.SensorAccuracy
import com.compass.app.sensors.formatCalibrationAge
import com.compass.app.sensors.isCompassBiasValidForUse
import com.compass.app.ui.theme.semanticGoodColors
import com.compass.app.utils.DeclinationUtils
import com.compass.app.utils.MagneticSample
import com.compass.app.utils.SphereFitResult
import com.compass.app.utils.estimateLiveCoveredOctants
import com.compass.app.utils.fitSphereBias
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

private const val COMPASS_3D_CAL_MAX_SAMPLES = 180
private const val COMPASS_3D_CAL_AUTO_FIT_SAMPLES = 90

/**
 * Material 3 modal bottom sheet prompting the user to calibrate the magnetometer
 * with a looping Canvas figure-8 animation and an optional dedicated 3D sphere-fit
 * Compass bias calibration (strictly isolated from Metal Detector calibration).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CalibrationBottomSheet(
    accuracy: SensorAccuracy,
    isDarkTheme: Boolean,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val appContext = remember(context) { context.applicationContext }
    val appContainer = remember(appContext) { AppContainer.getInstance(appContext) }
    val settings by appContainer.settingsRepository.settingsFlow.collectAsStateWithLifecycle(initialValue = AppSettings())
    val activeLocation by appContainer.locationRepository.activeLocation.collectAsStateWithLifecycle(initialValue = null)
    val coroutineScope = rememberCoroutineScope()

    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val (goodBg, goodFg) = semanticGoodColors(isDarkTheme)
    val isCalibrated = accuracy == SensorAccuracy.HIGH || accuracy == SensorAccuracy.MEDIUM

    var isCollecting3d by remember { mutableStateOf(false) }
    val collectedSamples = remember { mutableStateListOf<MagneticSample>() }
    var coveredOctants by remember { mutableIntStateOf(0) }
    var statusFeedback by remember { mutableStateOf<Pair<String, Boolean>?>(null) }

    val expectedFieldUt = remember(activeLocation?.latitude, activeLocation?.longitude, activeLocation?.altitudeMeters) {
        activeLocation?.let { loc ->
            DeclinationUtils.getExpectedField(
                latitude = loc.latitude,
                longitude = loc.longitude,
                altitudeMeters = loc.altitudeMeters ?: 0.0,
                timeMillis = appContainer.timeProvider.nowMillis(),
            ).totalIntensityUt
        }
    }

    val rejectedExpectedMsg = stringResource(R.string.compass_3d_cal_rejected_expected)
    val rejectedRmsMsg = stringResource(R.string.compass_3d_cal_rejected_rms)

    fun evaluateAndSaveSamples(samples: List<MagneticSample>) {
        when (val result = fitSphereBias(samples)) {
            is SphereFitResult.Success -> {
                val nowMs = appContainer.timeProvider.nowMillis()
                val fieldMismatch = expectedFieldUt != null &&
                    expectedFieldUt > 0f &&
                    abs(result.radiusUt - expectedFieldUt) / expectedFieldUt >
                    CalibrationHygieneConstants.EXPECTED_FIELD_TOLERANCE_RATIO
                if (fieldMismatch) {
                    isCollecting3d = false
                    statusFeedback = rejectedExpectedMsg to true
                } else if (result.rmsErrorUt >= CalibrationHygieneConstants.MAX_COMPASS_FIT_RMS_UT) {
                    isCollecting3d = false
                    statusFeedback = rejectedRmsMsg to true
                } else {
                    val record = CompassCalibrationRecord(
                        bias = result.bias,
                        calibratedAtMillis = nowMs,
                        fitRmsUt = result.rmsErrorUt,
                        fittedRadiusUt = result.radiusUt,
                        expectedFieldUt = expectedFieldUt,
                    )
                    isCollecting3d = false
                    statusFeedback = context.getString(
                        R.string.compass_3d_cal_success_format,
                        result.rmsErrorUt,
                        result.radiusUt,
                    ) to false
                    coroutineScope.launch {
                        appContainer.settingsRepository.saveCompassCalibration(record)
                        appContainer.headingRepository.notifyCalibrationCompleted()
                    }
                }
            }
            is SphereFitResult.HighFitError -> {
                isCollecting3d = false
                statusFeedback = rejectedRmsMsg to true
            }
            is SphereFitResult.AbnormalFieldRadius -> {
                isCollecting3d = false
                statusFeedback = rejectedExpectedMsg to true
            }
            is SphereFitResult.InsufficientCoverage -> {
                statusFeedback = context.getString(
                    R.string.compass_3d_cal_collecting_format,
                    result.octantsCovered,
                    samples.size,
                ) to false
            }
            SphereFitResult.InsufficientSamples -> Unit
        }
    }

    DisposableEffect(isCollecting3d, appContext) {
        if (!isCollecting3d) {
            onDispose {}
        } else {
            val sensorManager = runCatching {
                appContext.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
            }.getOrNull()
            val magSensor = sensorManager?.getDefaultSensor(Sensor.TYPE_MAGNETIC_FIELD)
            if (sensorManager == null || magSensor == null) {
                isCollecting3d = false
                statusFeedback = rejectedRmsMsg to true
                onDispose {}
            } else {
                val listener = object : SensorEventListener {
                    override fun onSensorChanged(event: SensorEvent) {
                        if (!isCollecting3d || event.values.size < 3) return
                        val x = event.values[0]
                        val y = event.values[1]
                        val z = event.values[2]
                        if (!x.isFinite() || !y.isFinite() || !z.isFinite()) return
                        collectedSamples.add(
                            MagneticSample(
                                xUt = x,
                                yUt = y,
                                zUt = z,
                                timestampMillis = appContainer.timeProvider.nowMillis(),
                            ),
                        )
                        if (collectedSamples.size > COMPASS_3D_CAL_MAX_SAMPLES) {
                            collectedSamples.removeAt(0)
                        }
                        if (collectedSamples.size % 4 == 0) {
                            val snapshot = collectedSamples.toList()
                            coveredOctants = estimateLiveCoveredOctants(snapshot)
                            if (snapshot.size >= COMPASS_3D_CAL_AUTO_FIT_SAMPLES && coveredOctants >= 6) {
                                evaluateAndSaveSamples(snapshot)
                            }
                        }
                    }

                    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
                }
                val regOk = runCatching {
                    sensorManager.registerListener(listener, magSensor, SensorManager.SENSOR_DELAY_GAME)
                }.getOrDefault(false)
                if (!regOk) {
                    isCollecting3d = false
                    statusFeedback = rejectedRmsMsg to true
                }
                onDispose {
                    runCatching { sensorManager.unregisterListener(listener) }
                }
            }
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        properties = ModalBottomSheetProperties(securePolicy = LocalSecureFlagPolicy.current),
        containerColor = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        modifier = Modifier.testTag("calibration_dialog"),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = 24.dp)
                .padding(bottom = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.calibration_dialog_title),
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 8.dp),
                )

                Surface(
                    shape = RoundedCornerShape(50),
                    color = if (isCalibrated) goodBg else MaterialTheme.colorScheme.surfaceVariant,
                ) {
                    Text(
                        text = when (accuracy) {
                            SensorAccuracy.HIGH -> stringResource(R.string.accuracy_high)
                            SensorAccuracy.MEDIUM -> stringResource(R.string.accuracy_medium)
                            SensorAccuracy.LOW -> stringResource(R.string.accuracy_low)
                            SensorAccuracy.UNRELIABLE -> stringResource(R.string.accuracy_unreliable)
                        },
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = if (isCalibrated) goodFg else MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                    )
                }
            }

            Spacer(modifier = Modifier.height(20.dp))

            FigureEightCalibrationAnimation(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(170.dp)
                    .testTag("calibration_figure8_canvas"),
            )

            Spacer(modifier = Modifier.height(16.dp))

            Text(
                text = stringResource(R.string.calibration_dialog_instruction),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
            )

            Spacer(modifier = Modifier.height(16.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))
            Spacer(modifier = Modifier.height(14.dp))

            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = stringResource(R.string.compass_3d_cal_title),
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurface,
                    )

                    val savedRecord = settings.compassCalibration
                    val nowMs = appContainer.timeProvider.nowMillis()
                    val savedValid = isCompassBiasValidForUse(savedRecord, nowMs, expectedFieldUt)
                    if (savedRecord.isCalibrated) {
                        val age = formatCalibrationAge(savedRecord.calibratedAtMillis, nowMs)
                        val expirySuffix = if (savedRecord.isExpired(nowMs)) {
                            " • ${stringResource(R.string.settings_cal_status_expired)}"
                        } else if (!savedValid) {
                            " • ${stringResource(R.string.compass_3d_cal_rejected_expected)}"
                        } else {
                            ""
                        }
                        Text(
                            text = "${stringResource(R.string.compass_3d_cal_success_format, savedRecord.fitRmsUt, savedRecord.fittedRadiusUt)} ($age)$expirySuffix",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }

                    if (isCollecting3d) {
                        LinearProgressIndicator(
                            progress = { (coveredOctants / 8f).coerceIn(0f, 1f) },
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Text(
                            text = stringResource(
                                R.string.compass_3d_cal_collecting_format,
                                coveredOctants,
                                collectedSamples.size,
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.testTag("compass_3d_cal_progress_text"),
                        )
                    }

                    statusFeedback?.let { (msg, isErr) ->
                        Text(
                            text = msg,
                            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                            color = if (isErr) MaterialTheme.colorScheme.error else goodFg,
                            modifier = Modifier.testTag("compass_3d_cal_feedback_text"),
                        )
                    }

                    OutlinedButton(
                        onClick = {
                            if (isCollecting3d) {
                                isCollecting3d = false
                                if (collectedSamples.size >= 24) {
                                    evaluateAndSaveSamples(collectedSamples.toList())
                                }
                            } else {
                                collectedSamples.clear()
                                coveredOctants = 0
                                statusFeedback = null
                                isCollecting3d = true
                            }
                        },
                        shape = CircleShape,
                        modifier = Modifier
                            .fillMaxWidth()
                            .minimumInteractiveComponentSize()
                            .testTag("compass_3d_cal_start_button"),
                    ) {
                        Text(
                            text = if (isCollecting3d) {
                                stringResource(R.string.compass_3d_cal_cancel)
                            } else {
                                stringResource(R.string.compass_3d_cal_start)
                            },
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            Button(
                onClick = onDismiss,
                modifier = Modifier
                    .fillMaxWidth()
                    .minimumInteractiveComponentSize()
                    .testTag("calibration_dismiss_button"),
                shape = CircleShape,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                ),
            ) {
                Text(
                    text = if (isCalibrated) {
                        stringResource(R.string.calibration_done_button)
                    } else {
                        stringResource(R.string.calibration_dismiss_button)
                    },
                )
            }
        }
    }
}

/**
 * Draws a dashed figure-8 (Lissajous 1:2) guide track and animates a small stylized phone
 * tilting smoothly along the figure-8 path.
 */
@Composable
private fun FigureEightCalibrationAnimation(
    modifier: Modifier = Modifier,
) {
    val transition = rememberInfiniteTransition(label = "figure_8_calibration")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = (2.0 * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2800, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "figure_8_phase",
    )

    val trackColor = MaterialTheme.colorScheme.outline
    val accentColor = MaterialTheme.colorScheme.primary
    val phoneSurface = MaterialTheme.colorScheme.surfaceVariant
    val phoneScreen = MaterialTheme.colorScheme.onSurface
    val animationDescription = stringResource(R.string.calibration_animation_description)
    val reusablePath = remember { Path() }
    val reusableDashEffect = remember { PathEffect.dashPathEffect(floatArrayOf(10f, 10f), 0f) }

    Canvas(
        modifier = modifier.semantics {
            contentDescription = animationDescription
        },
    ) {
        val centerX = size.width / 2f
        val centerY = size.height / 2f
        val ampX = (size.width * 0.36f).coerceAtMost(130.dp.toPx())
        val ampY = (size.height * 0.34f).coerceAtMost(56.dp.toPx())

        reusablePath.reset()
        val steps = 96
        for (i in 0..steps) {
            val t = (i.toFloat() / steps) * (2f * PI.toFloat())
            val px = centerX + ampX * sin(t)
            val py = centerY + ampY * sin(2f * t)
            if (i == 0) reusablePath.moveTo(px, py) else reusablePath.lineTo(px, py)
        }
        reusablePath.close()

        drawPath(
            path = reusablePath,
            color = trackColor,
            style = Stroke(
                width = 2.dp.toPx(),
                cap = StrokeCap.Round,
                pathEffect = reusableDashEffect,
            ),
        )

        val posX = centerX + ampX * sin(phase)
        val posY = centerY + ampY * sin(2f * phase)
        val dx = ampX * cos(phase)
        val dy = 2f * ampY * cos(2f * phase)
        val tangentDeg = Math.toDegrees(atan2(dy.toDouble(), dx.toDouble())).toFloat()

        drawCircle(
            color = accentColor.copy(alpha = 0.2f),
            radius = 24.dp.toPx(),
            center = Offset(posX, posY),
        )

        val phoneW = 22.dp.toPx()
        val phoneH = 36.dp.toPx()
        rotate(degrees = tangentDeg * 0.25f, pivot = Offset(posX, posY)) {
            drawRoundRect(
                color = phoneSurface,
                topLeft = Offset(posX - phoneW / 2f, posY - phoneH / 2f),
                size = Size(phoneW, phoneH),
                cornerRadius = CornerRadius(5.dp.toPx(), 5.dp.toPx()),
            )
            drawRoundRect(
                color = accentColor,
                topLeft = Offset(posX - phoneW / 2f, posY - phoneH / 2f),
                size = Size(phoneW, phoneH),
                cornerRadius = CornerRadius(5.dp.toPx(), 5.dp.toPx()),
                style = Stroke(width = 2.dp.toPx()),
            )
            drawCircle(
                color = phoneScreen,
                radius = 2.5.dp.toPx(),
                center = Offset(posX, posY),
            )
        }
    }
}

@Composable
internal fun DestructiveConfirmationDialog(
    title: String,
    message: String,
    confirmLabel: String,
    confirmTag: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(securePolicy = LocalSecureFlagPolicy.current),
        title = { Text(text = title) },
        text = { Text(text = message) },
        confirmButton = {
            Button(
                onClick = onConfirm,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.error,
                    contentColor = MaterialTheme.colorScheme.onError,
                ),
                shape = CircleShape,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag(confirmTag),
            ) {
                Text(text = confirmLabel)
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.minimumInteractiveComponentSize(),
            ) {
                Text(text = stringResource(R.string.dialog_cancel))
            }
        },
    )
}
