package com.compass.app.ui.metal

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Adjust
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.SensorsOff
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.compass.app.R
import com.compass.app.ui.theme.semanticErrorColors
import com.compass.app.ui.theme.semanticGoodColors
import com.compass.app.ui.theme.semanticWarningColors
import com.compass.app.utils.CalibrationGateStatus
import com.compass.app.utils.MetalDetectorMode
import com.compass.app.utils.MetalDetectorReading
import com.compass.app.utils.MetalDetectorSensitivity
import com.compass.app.utils.MetalGraphPoint
import com.compass.app.utils.NoiseLevel
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun MetalStatusAndBannersSection(
    reading: MetalDetectorReading,
    accuracyLabel: String,
    isLowAccuracy: Boolean,
    isBiasCalibrated: Boolean,
    showLimitsInfo: Boolean,
    isDarkTheme: Boolean,
    onOpenSensorCal: () -> Unit,
    onDismissLimitsInfoForever: () -> Unit,
) {
    val (warnBg, warnFg) = semanticWarningColors(isDarkTheme)
    val (errBg, errFg) = semanticErrorColors(isDarkTheme)
    val (goodBg, goodFg) = semanticGoodColors(isDarkTheme)

    FlowRow(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("metal_status_chips_row"),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        val isQuiet = reading.noiseLevel == NoiseLevel.QUIET
        StatusPillChip(
            text = if (isQuiet) {
                stringResource(R.string.metal_detector_noise_quiet)
            } else {
                stringResource(R.string.metal_detector_noise_noisy)
            },
            containerColor = if (isQuiet) goodBg else warnBg,
            contentColor = if (isQuiet) goodFg else warnFg,
            testTag = "metal_noise_chip",
        )

        AssistChip(
            onClick = onOpenSensorCal,
            label = {
                Text(
                    text = stringResource(R.string.metal_detector_accuracy_chip, accuracyLabel),
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Medium),
                )
            },
            colors = AssistChipDefaults.assistChipColors(
                containerColor = if (isLowAccuracy) warnBg else MaterialTheme.colorScheme.surfaceVariant,
                labelColor = if (isLowAccuracy) warnFg else MaterialTheme.colorScheme.onSurfaceVariant,
            ),
            border = null,
            modifier = Modifier.testTag("metal_accuracy_chip"),
        )

        if (isBiasCalibrated) {
            StatusPillChip(
                text = stringResource(R.string.metal_detector_bias_calibrated_chip),
                containerColor = goodBg,
                contentColor = goodFg,
                testTag = "metal_bias_calibrated_chip",
            )
        }

        if (reading.calibrationGateStatus == CalibrationGateStatus.HOLD_STILL) {
            StatusPillChip(
                text = stringResource(R.string.metal_detector_hold_still_chip),
                containerColor = warnBg,
                contentColor = warnFg,
                testTag = "metal_hold_still_chip",
            )
        }

        if (reading.isRotatingTooFast) {
            StatusPillChip(
                text = stringResource(R.string.metal_detector_move_slowly_chip),
                containerColor = errBg,
                contentColor = errFg,
                testTag = "metal_move_slowly_chip",
            )
        }

        if (reading.needsRecalibration) {
            StatusPillChip(
                text = stringResource(R.string.metal_detector_recalibrate_chip),
                containerColor = warnBg,
                contentColor = warnFg,
                testTag = "metal_recalibrate_chip",
            )
        }
    }

    AnimatedVisibility(visible = isLowAccuracy) {
        WarningActionBanner(
            text = stringResource(R.string.metal_detector_low_accuracy_banner, accuracyLabel),
            actionLabel = stringResource(R.string.metal_detector_calibrate_sensor_button),
            containerColor = warnBg,
            contentColor = warnFg,
            onAction = onOpenSensorCal,
            testTag = "metal_low_accuracy_banner",
        )
    }

    AnimatedVisibility(visible = reading.isStrongBackgroundField) {
        SimpleWarningBanner(
            text = stringResource(R.string.metal_detector_strong_background_warning),
            bg = warnBg,
            fg = warnFg,
            testTag = "metal_strong_background_banner",
        )
    }

    AnimatedVisibility(visible = reading.needsRecalibration) {
        SimpleWarningBanner(
            text = stringResource(R.string.metal_detector_recalibrate_banner),
            bg = warnBg,
            fg = warnFg,
            testTag = "metal_recalibrate_banner",
        )
    }

    AnimatedVisibility(visible = showLimitsInfo) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("metal_limits_info_card"),
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Info,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                    Text(
                        text = stringResource(R.string.metal_detector_limits_title),
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                }
                Text(
                    text = stringResource(R.string.metal_detector_limits_body),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                ) {
                    TextButton(
                        onClick = onDismissLimitsInfoForever,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("metal_limits_dismiss_button"),
                    ) {
                        Text(
                            text = stringResource(R.string.metal_detector_limits_dismiss),
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun MetalGaugeAndMetricsCard(
    reading: MetalDetectorReading,
    activeMode: MetalDetectorMode,
    sensitivity: MetalDetectorSensitivity,
    isDarkTheme: Boolean,
    onSelectMode: (MetalDetectorMode) -> Unit,
    onSelectSensitivity: (MetalDetectorSensitivity) -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = if (isDarkTheme) 2.dp else 1.dp,
        shadowElevation = if (isDarkTheme) 0.dp else 2.dp,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            val modeOptions = listOf(
                MetalDetectorMode.MOTION to stringResource(R.string.metal_detector_mode_motion),
                MetalDetectorMode.PINPOINT to stringResource(R.string.metal_detector_mode_pinpoint),
            )
            SingleChoiceSegmentedButtonRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("metal_mode_selector"),
            ) {
                modeOptions.forEachIndexed { index, (modeOption, label) ->
                    SegmentedButton(
                        selected = activeMode == modeOption,
                        onClick = { onSelectMode(modeOption) },
                        shape = SegmentedButtonDefaults.itemShape(index = index, count = modeOptions.size),
                        modifier = Modifier.minimumInteractiveComponentSize(),
                    ) {
                        Text(text = label, maxLines = 1)
                    }
                }
            }

            MetalSignalCircularGauge(
                signalLevel = reading.signalLevel,
                smoothedDeltaUt = reading.smoothedDeltaUt,
                isDarkTheme = isDarkTheme,
            )

            val sensitivityOptions = listOf(
                MetalDetectorSensitivity.LOW to stringResource(R.string.metal_sensitivity_low),
                MetalDetectorSensitivity.MEDIUM to stringResource(R.string.metal_sensitivity_medium),
                MetalDetectorSensitivity.HIGH to stringResource(R.string.metal_sensitivity_high),
            )
            SingleChoiceSegmentedButtonRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("metal_sensitivity_selector"),
            ) {
                sensitivityOptions.forEachIndexed { index, (preset, label) ->
                    SegmentedButton(
                        selected = sensitivity == preset,
                        onClick = { if (preset != sensitivity) onSelectSensitivity(preset) },
                        shape = SegmentedButtonDefaults.itemShape(index = index, count = sensitivityOptions.size),
                        modifier = Modifier.minimumInteractiveComponentSize(),
                    ) {
                        Text(text = label, maxLines = 1)
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                MetalMetricTile(
                    label = stringResource(R.string.metal_detector_metric_current),
                    value = String.format(Locale.US, "%.1f µT", reading.magnitudeUt),
                    modifier = Modifier.weight(1f).testTag("metal_metric_current"),
                )
                MetalMetricTile(
                    label = stringResource(R.string.metal_detector_metric_baseline),
                    value = String.format(Locale.US, "%.1f µT", reading.baselineUt),
                    modifier = Modifier.weight(1f).testTag("metal_metric_baseline"),
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                MetalMetricTile(
                    label = stringResource(R.string.metal_detector_metric_delta),
                    value = String.format(Locale.US, "+%.1f µT", reading.smoothedDeltaUt),
                    modifier = Modifier.weight(1f).testTag("metal_metric_delta"),
                )
                MetalMetricTile(
                    label = stringResource(R.string.metal_detector_metric_peak),
                    value = String.format(Locale.US, "+%.1f µT", reading.peakHoldDeltaUt),
                    modifier = Modifier.weight(1f).testTag("metal_metric_peak"),
                )
            }
        }
    }
}

@Composable
internal fun MetalLiveGraphCard(
    points: List<MetalGraphPoint>,
    windowSeconds: Int,
    fullScaleDeltaUt: Float,
    thresholdUt: Float,
    showAxesOverlay: Boolean,
    isDarkTheme: Boolean,
    onToggleAxesOverlay: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = if (isDarkTheme) 2.dp else 1.dp,
        shadowElevation = if (isDarkTheme) 0.dp else 2.dp,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.metal_detector_graph_title, windowSeconds),
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface,
                )
                FilterChip(
                    selected = showAxesOverlay,
                    onClick = onToggleAxesOverlay,
                    label = { Text(text = stringResource(R.string.metal_detector_graph_axes_toggle)) },
                    modifier = Modifier.testTag("metal_graph_axes_chip"),
                )
            }

            MetalDeltaLiveGraph(
                points = points,
                windowSeconds = windowSeconds,
                fullScaleDeltaUt = fullScaleDeltaUt,
                thresholdUt = thresholdUt,
                showAxesOverlay = showAxesOverlay,
                isDarkTheme = isDarkTheme,
            )
        }
    }
}

@Composable
internal fun MetalGuideAndSafetyCards(isDarkTheme: Boolean) {
    val (errBg, errFg) = semanticErrorColors(isDarkTheme)

    Surface(
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("metal_guide_card"),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = Icons.Outlined.Adjust,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp),
                )
                Text(
                    text = stringResource(R.string.metal_detector_guide_title),
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
            Text(
                text = stringResource(R.string.metal_detector_guide_body),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = errBg,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("metal_electrical_safety_note"),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(
                imageVector = Icons.Outlined.WarningAmber,
                contentDescription = null,
                tint = errFg,
                modifier = Modifier.size(18.dp),
            )
            Text(
                text = stringResource(R.string.metal_detector_electrical_note),
                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                color = errFg,
            )
        }
    }
}

@Composable
internal fun NoMagnetometerMessage(modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier.testTag("metal_no_sensor_card"),
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 2.dp,
    ) {
        Column(
            modifier = Modifier.padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(
                imageVector = Icons.Outlined.SensorsOff,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.error,
                modifier = Modifier.size(44.dp),
            )
            Text(
                text = stringResource(R.string.metal_detector_no_sensor_title),
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
            )
            Text(
                text = stringResource(R.string.metal_detector_no_sensor_subtitle),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }
    }
}

@Composable
private fun StatusPillChip(
    text: String,
    containerColor: Color,
    contentColor: Color,
    testTag: String,
) {
    Surface(
        shape = CircleShape,
        color = containerColor,
        modifier = Modifier.testTag(testTag),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = text,
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                color = contentColor,
            )
        }
    }
}

@Composable
private fun SimpleWarningBanner(
    text: String,
    bg: Color,
    fg: Color,
    testTag: String,
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = bg,
        modifier = Modifier
            .fillMaxWidth()
            .testTag(testTag),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(imageVector = Icons.Outlined.WarningAmber, contentDescription = null, tint = fg)
            Text(
                text = text,
                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                color = fg,
            )
        }
    }
}

@Composable
private fun WarningActionBanner(
    text: String,
    actionLabel: String,
    containerColor: Color,
    contentColor: Color,
    onAction: () -> Unit,
    testTag: String,
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = containerColor,
        modifier = Modifier
            .fillMaxWidth()
            .testTag(testTag),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(imageVector = Icons.Outlined.WarningAmber, contentDescription = null, tint = contentColor)
            Text(
                text = text,
                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                color = contentColor,
                modifier = Modifier.weight(1f),
            )
            FilledTonalButton(
                onClick = onAction,
                shape = CircleShape,
                modifier = Modifier.minimumInteractiveComponentSize(),
            ) {
                Text(text = actionLabel, maxLines = 1)
            }
        }
    }
}

@Composable
private fun MetalMetricTile(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
            )
        }
    }
}
