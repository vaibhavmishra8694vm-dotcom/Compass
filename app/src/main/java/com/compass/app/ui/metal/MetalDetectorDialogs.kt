package com.compass.app.ui.metal

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.ScreenRotation
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import com.compass.app.R
import com.compass.app.ui.common.LocalSecureFlagPolicy
import com.compass.app.ui.theme.semanticErrorColors
import com.compass.app.ui.theme.semanticGoodColors
import com.compass.app.utils.MagneticSample
import com.compass.app.utils.SensorBias
import com.compass.app.utils.SphereFitResult
import com.compass.app.utils.estimateLiveCoveredOctants
import com.compass.app.utils.fitSphereBias
import kotlinx.coroutines.delay

private const val CALIBRATION_DURATION_MS = 8_000
private const val CALIBRATION_STEP_MS = 100

/**
 * Guided 8-second 3D sensor bias calibration dialog.
 *
 * Collects raw `TYPE_MAGNETIC_FIELD` samples while the user rotates the phone slowly in all
 * directions, displays live octant coverage (X / 8), runs [fitSphereBias], and persists the
 * fitted hard-iron bias if all quality gates pass.
 */
@Composable
fun SensorBiasCalibrationDialog(
    latestRawSample: MagneticSample?,
    currentBias: SensorBias,
    isDarkTheme: Boolean,
    onSaveBias: (SensorBias) -> Unit,
    onClearBias: () -> Unit,
    onDismiss: () -> Unit,
    onRegisterSampleSink: (((MagneticSample) -> Unit)?) -> Unit = {},
) {
    val securePolicy = LocalSecureFlagPolicy.current
    val (goodBg, goodFg) = semanticGoodColors(isDarkTheme)
    val (errBg, errFg) = semanticErrorColors(isDarkTheme)

    var isCapturing by remember { mutableStateOf(false) }
    var elapsedMs by remember { mutableIntStateOf(0) }
    val capturedSamples = remember { mutableStateListOf<MagneticSample>() }
    var liveOctants by remember { mutableIntStateOf(0) }
    var fitResult by remember { mutableStateOf<SphereFitResult?>(null) }

    androidx.compose.runtime.DisposableEffect(isCapturing) {
        if (isCapturing) {
            onRegisterSampleSink { sample ->
                capturedSamples.add(sample)
                if (capturedSamples.size % 5 == 0 || capturedSamples.size < 25) {
                    liveOctants = estimateLiveCoveredOctants(capturedSamples)
                }
            }
        } else {
            onRegisterSampleSink(null)
        }
        onDispose { onRegisterSampleSink(null) }
    }

    LaunchedEffect(isCapturing) {
        if (!isCapturing) return@LaunchedEffect
        var elapsed = 0
        while (elapsed < CALIBRATION_DURATION_MS) {
            delay(CALIBRATION_STEP_MS.toLong())
            elapsed += CALIBRATION_STEP_MS
            elapsedMs = elapsed
        }
        isCapturing = false
        val result = fitSphereBias(capturedSamples.toList())
        fitResult = result
        if (result is SphereFitResult.Success) {
            onSaveBias(result.bias)
        }
    }

    val remainingSeconds = ((CALIBRATION_DURATION_MS - elapsedMs + 999) / 1000).coerceIn(0, 8)
    val progressFraction = (elapsedMs.toFloat() / CALIBRATION_DURATION_MS.toFloat()).coerceIn(0f, 1f)

    AlertDialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(securePolicy = securePolicy),
        icon = {
            Icon(
                imageVector = Icons.Outlined.ScreenRotation,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
            )
        },
        title = {
            Text(
                text = stringResource(R.string.metal_detector_sensor_cal_title),
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
            )
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = stringResource(R.string.metal_detector_sensor_cal_instruction),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                if (!isCapturing && fitResult == null) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = if (currentBias.isCalibrated) {
                                stringResource(
                                    R.string.metal_detector_sensor_cal_current_status,
                                    currentBias.magnitudeUt,
                                    currentBias.xUt,
                                    currentBias.yUt,
                                    currentBias.zUt,
                                )
                            } else {
                                stringResource(R.string.metal_detector_sensor_cal_not_calibrated)
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(12.dp),
                        )
                    }
                }

                if (isCapturing) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        LinearProgressIndicator(
                            progress = { progressFraction },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(8.dp)
                                .testTag("metal_sensor_cal_progress"),
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = stringResource(R.string.metal_detector_sensor_cal_countdown, remainingSeconds),
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.primary,
                            )
                            Text(
                                text = stringResource(R.string.metal_detector_sensor_cal_octants, liveOctants),
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                        Text(
                            text = stringResource(R.string.metal_detector_sensor_cal_samples, capturedSamples.size),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }

                when (val res = fitResult) {
                    is SphereFitResult.Success -> {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = goodBg,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("metal_sensor_cal_success_banner"),
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.CheckCircle,
                                    contentDescription = null,
                                    tint = goodFg,
                                    modifier = Modifier.size(20.dp),
                                )
                                Text(
                                    text = stringResource(
                                        R.string.metal_detector_sensor_cal_success,
                                        res.bias.magnitudeUt,
                                        res.radiusUt,
                                        res.rmsErrorUt,
                                    ),
                                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                                    color = goodFg,
                                )
                            }
                        }
                    }

                    is SphereFitResult.InsufficientCoverage -> CalibrationFailureBanner(
                        message = stringResource(R.string.metal_detector_sensor_cal_fail_coverage, res.octantsCovered),
                        bg = errBg,
                        fg = errFg,
                    )

                    is SphereFitResult.HighFitError -> CalibrationFailureBanner(
                        message = stringResource(R.string.metal_detector_sensor_cal_fail_rms, res.rmsErrorUt),
                        bg = errBg,
                        fg = errFg,
                    )

                    is SphereFitResult.AbnormalFieldRadius -> CalibrationFailureBanner(
                        message = stringResource(R.string.metal_detector_sensor_cal_fail_radius, res.radiusUt),
                        bg = errBg,
                        fg = errFg,
                    )

                    SphereFitResult.InsufficientSamples -> CalibrationFailureBanner(
                        message = stringResource(R.string.metal_detector_sensor_cal_fail_samples),
                        bg = errBg,
                        fg = errFg,
                    )

                    null -> Unit
                }

                if (!isCapturing) {
                    Button(
                        onClick = {
                            capturedSamples.clear()
                            liveOctants = 0
                            elapsedMs = 0
                            fitResult = null
                            isCapturing = true
                        },
                        shape = CircleShape,
                        modifier = Modifier
                            .fillMaxWidth()
                            .minimumInteractiveComponentSize()
                            .testTag("metal_sensor_cal_start_button"),
                    ) {
                        Text(
                            text = if (fitResult == null) {
                                stringResource(R.string.metal_detector_sensor_cal_start)
                            } else {
                                stringResource(R.string.metal_detector_sensor_cal_retry)
                            },
                            fontWeight = FontWeight.SemiBold,
                        )
                    }

                    if (currentBias.isCalibrated) {
                        OutlinedButton(
                            onClick = {
                                fitResult = null
                                onClearBias()
                            },
                            shape = CircleShape,
                            modifier = Modifier
                                .fillMaxWidth()
                                .minimumInteractiveComponentSize()
                                .testTag("metal_sensor_cal_clear_button"),
                        ) {
                            Icon(imageVector = Icons.Outlined.DeleteOutline, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(text = stringResource(R.string.metal_detector_sensor_cal_clear))
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("metal_sensor_cal_close_button"),
            ) {
                Text(text = stringResource(R.string.calibration_done_button))
            }
        },
    )
}

@Composable
private fun CalibrationFailureBanner(
    message: String,
    bg: Color,
    fg: Color,
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = bg,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("metal_sensor_cal_error_banner"),
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(imageVector = Icons.Outlined.WarningAmber, contentDescription = null, tint = fg, modifier = Modifier.size(20.dp))
            Text(
                text = message,
                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                color = fg,
            )
        }
    }
}

/**
 * Help dialog guiding the user to locate the exact magnetometer sensor spot on their phone.
 */
@Composable
fun FindSensorSpotHelpDialog(
    onDismiss: () -> Unit,
) {
    val securePolicy = LocalSecureFlagPolicy.current
    AlertDialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(securePolicy = securePolicy),
        icon = {
            Icon(
                imageVector = Icons.Outlined.Explore,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
            )
        },
        title = {
            Text(
                text = stringResource(R.string.metal_detector_find_spot_title),
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
            )
        },
        text = {
            Text(
                text = stringResource(R.string.metal_detector_find_spot_body),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        },
        confirmButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("metal_find_spot_dismiss_button"),
            ) {
                Text(
                    text = stringResource(R.string.metal_detector_limits_dismiss),
                    fontWeight = FontWeight.SemiBold,
                )
            }
        },
    )
}
