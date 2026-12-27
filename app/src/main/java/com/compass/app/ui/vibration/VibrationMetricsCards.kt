package com.compass.app.ui.vibration

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.SensorsOff
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.compass.app.R
import com.compass.app.ui.theme.semanticErrorColors
import com.compass.app.ui.theme.semanticGoodColors
import com.compass.app.ui.theme.semanticWarningColors
import com.compass.app.utils.MmiScale
import com.compass.app.utils.STANDARD_GRAVITY_MPS2
import com.compass.app.utils.VibrationCalibrationStatus
import com.compass.app.utils.VibrationNoiseLevel
import com.compass.app.utils.VibrationReading
import com.compass.app.utils.VibrationUnit
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun VibrationStatusChipsRow(
    reading: VibrationReading,
    hasGyroscope: Boolean,
    isDarkTheme: Boolean,
) {
    val (goodBg, goodFg) = semanticGoodColors(isDarkTheme)
    val (warnBg, warnFg) = semanticWarningColors(isDarkTheme)
    val (errBg, errFg) = semanticErrorColors(isDarkTheme)

    FlowRow(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("vibration_status_chips"),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        val isQuiet = reading.noiseLevel == VibrationNoiseLevel.QUIET
        AssistChip(
            onClick = {},
            label = {
                Text(
                    text = if (isQuiet) {
                        stringResource(R.string.vibration_noise_quiet)
                    } else {
                        stringResource(R.string.vibration_noise_noisy)
                    },
                    style = MaterialTheme.typography.labelMedium,
                )
            },
            colors = AssistChipDefaults.assistChipColors(
                containerColor = if (isQuiet) goodBg else warnBg,
                labelColor = if (isQuiet) goodFg else warnFg,
            ),
            border = null,
        )

        AssistChip(
            onClick = {},
            label = {
                Text(
                    text = stringResource(R.string.vibration_sample_rate_chip, reading.sampleRateHz),
                    style = MaterialTheme.typography.labelMedium,
                )
            },
            colors = AssistChipDefaults.assistChipColors(
                containerColor = MaterialTheme.colorScheme.surfaceVariant,
                labelColor = MaterialTheme.colorScheme.onSurfaceVariant,
            ),
            border = null,
        )

        if (reading.calibrationStatus == VibrationCalibrationStatus.CALIBRATED) {
            AssistChip(
                onClick = {},
                leadingIcon = {
                    Icon(imageVector = Icons.Outlined.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                },
                label = {
                    Text(text = stringResource(R.string.vibration_calibrated_chip), style = MaterialTheme.typography.labelMedium)
                },
                colors = AssistChipDefaults.assistChipColors(
                    containerColor = goodBg,
                    labelColor = goodFg,
                    leadingIconContentColor = goodFg,
                ),
                border = null,
            )
        } else if (reading.calibrationStatus == VibrationCalibrationStatus.HOLD_STILL) {
            AssistChip(
                onClick = {},
                leadingIcon = {
                    Icon(imageVector = Icons.Outlined.WarningAmber, contentDescription = null, modifier = Modifier.size(16.dp))
                },
                label = {
                    Text(text = stringResource(R.string.vibration_place_flat_surface_chip), style = MaterialTheme.typography.labelMedium)
                },
                colors = AssistChipDefaults.assistChipColors(
                    containerColor = warnBg,
                    labelColor = warnFg,
                    leadingIconContentColor = warnFg,
                ),
                border = null,
            )
        }

        if (reading.isHandlingMotion) {
            AssistChip(
                onClick = {},
                leadingIcon = {
                    Icon(imageVector = Icons.Outlined.WarningAmber, contentDescription = null, modifier = Modifier.size(16.dp))
                },
                label = {
                    Text(text = stringResource(R.string.vibration_keep_flat_still_chip), style = MaterialTheme.typography.labelMedium)
                },
                colors = AssistChipDefaults.assistChipColors(
                    containerColor = errBg,
                    labelColor = errFg,
                    leadingIconContentColor = errFg,
                ),
                border = null,
                modifier = Modifier.testTag("vibration_handling_chip"),
            )
        }

        if (reading.isTriggered) {
            AssistChip(
                onClick = {},
                leadingIcon = {
                    Icon(imageVector = Icons.Outlined.WarningAmber, contentDescription = null, modifier = Modifier.size(16.dp))
                },
                label = {
                    Text(
                        text = stringResource(R.string.vibration_triggered_chip),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                    )
                },
                colors = AssistChipDefaults.assistChipColors(
                    containerColor = errBg,
                    labelColor = errFg,
                    leadingIconContentColor = errFg,
                ),
                border = null,
            )
        }

        if (!hasGyroscope) {
            AssistChip(
                onClick = {},
                label = {
                    Text(text = stringResource(R.string.vibration_no_gyro_chip), style = MaterialTheme.typography.labelMedium)
                },
                colors = AssistChipDefaults.assistChipColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant,
                    labelColor = MaterialTheme.colorScheme.onSurfaceVariant,
                ),
                border = null,
            )
        }
    }
}

@Composable
internal fun VibrationMetricsDashboard(
    reading: VibrationReading,
    unit: VibrationUnit,
    isDarkTheme: Boolean,
) {
    val rmsPrimary = when (unit) {
        VibrationUnit.MPS2 -> String.format(Locale.US, "%.3f m/s²", reading.rmsMps2)
        VibrationUnit.G -> String.format(Locale.US, "%.4f g", reading.rmsG)
        VibrationUnit.MM_PER_SEC -> String.format(Locale.US, "%.2f mm/s", reading.rmsVelocityMmPerSec)
    }
    val rmsSecondary = when (unit) {
        VibrationUnit.MPS2 -> String.format(Locale.US, "%.3f g • %.2f mm/s", reading.rmsG, reading.rmsVelocityMmPerSec)
        VibrationUnit.G -> String.format(Locale.US, "%.3f m/s² • %.2f mm/s", reading.rmsMps2, reading.rmsVelocityMmPerSec)
        VibrationUnit.MM_PER_SEC -> String.format(Locale.US, "%.3f m/s² • %.4f g", reading.rmsMps2, reading.rmsG)
    }

    val peakPrimary = when (unit) {
        VibrationUnit.G -> String.format(Locale.US, "%.3f g", reading.peakWindowMps2 / STANDARD_GRAVITY_MPS2)
        VibrationUnit.MPS2 -> String.format(Locale.US, "%.3f m/s²", reading.peakWindowMps2)
        VibrationUnit.MM_PER_SEC -> String.format(Locale.US, "%.3f m/s² (acc)", reading.peakWindowMps2)
    }
    val peakHoldSub = when (unit) {
        VibrationUnit.G -> String.format(Locale.US, "3s hold: %.3f g", reading.peakHold3sMps2 / STANDARD_GRAVITY_MPS2)
        VibrationUnit.MPS2 -> String.format(Locale.US, "3s hold: %.3f m/s²", reading.peakHold3sMps2)
        VibrationUnit.MM_PER_SEC -> String.format(Locale.US, "3s hold: %.3f m/s² (acc)", reading.peakHold3sMps2)
    }

    val p2pText = when (unit) {
        VibrationUnit.G -> String.format(Locale.US, "%.3f g", reading.peakToPeakMps2 / STANDARD_GRAVITY_MPS2)
        VibrationUnit.MPS2 -> String.format(Locale.US, "%.3f m/s²", reading.peakToPeakMps2)
        VibrationUnit.MM_PER_SEC -> String.format(Locale.US, "%.3f m/s² (acc)", reading.peakToPeakMps2)
    }
    val crestText = String.format(Locale.US, "CF %.2f", reading.crestFactor)

    val dominantText = if (reading.dominantFrequencyHz > 0f) {
        String.format(Locale.US, "%.1f Hz", reading.dominantFrequencyHz)
    } else {
        "— Hz"
    }
    val velocitySub = String.format(Locale.US, "%.2f mm/s RMS", reading.rmsVelocityMmPerSec)

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            VibrationMetricCard(
                label = stringResource(R.string.vibration_metric_rms),
                value = rmsPrimary,
                subtitle = rmsSecondary,
                isDarkTheme = isDarkTheme,
                modifier = Modifier.weight(1f).testTag("vibration_metric_rms"),
            )
            VibrationMetricCard(
                label = stringResource(R.string.vibration_metric_peak),
                value = peakPrimary,
                subtitle = peakHoldSub,
                isDarkTheme = isDarkTheme,
                modifier = Modifier.weight(1f).testTag("vibration_metric_peak"),
            )
        }

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            VibrationMetricCard(
                label = "${stringResource(R.string.vibration_metric_peak_to_peak)} / ${stringResource(R.string.vibration_metric_crest_factor)}",
                value = p2pText,
                subtitle = crestText,
                isDarkTheme = isDarkTheme,
                modifier = Modifier.weight(1f).testTag("vibration_metric_crest"),
            )
            VibrationMetricCard(
                label = stringResource(R.string.vibration_metric_dominant_hz),
                value = dominantText,
                subtitle = velocitySub,
                isDarkTheme = isDarkTheme,
                modifier = Modifier.weight(1f).testTag("vibration_metric_dominant_hz"),
            )
        }

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            VibrationMetricCard(
                label = stringResource(R.string.vibration_metric_sample_rate),
                value = String.format(Locale.US, "%.1f Hz", reading.sampleRateHz),
                subtitle = String.format(Locale.US, "Nyquist %.0f Hz", reading.sampleRateHz * 0.5f),
                isDarkTheme = isDarkTheme,
                modifier = Modifier.weight(1f),
            )
            VibrationMetricCard(
                label = stringResource(R.string.vibration_metric_noise_floor),
                value = String.format(Locale.US, "%.3f m/s²", reading.noiseFloorSigmaMps2),
                subtitle = String.format(Locale.US, "T = %.2f m/s²", reading.effectiveTriggerThresholdMps2),
                isDarkTheme = isDarkTheme,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun VibrationMetricCard(
    label: String,
    value: String,
    subtitle: String,
    isDarkTheme: Boolean,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        shadowElevation = if (isDarkTheme) 0.dp else 1.5.dp,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/**
 * Color-coded Modified Mercalli Intensity (MMI I..XII) badge and PGA card component.
 */
@Composable
fun MmiIntensityBadge(
    mmi: MmiScale,
    pgaMps2: Float,
    isDarkTheme: Boolean,
    modifier: Modifier = Modifier,
) {
    val (goodBg, goodFg) = semanticGoodColors(isDarkTheme)
    val (warnBg, warnFg) = semanticWarningColors(isDarkTheme)
    val (errBg, errFg) = semanticErrorColors(isDarkTheme)

    val (targetBg, targetFg) = when (mmi) {
        MmiScale.I, MmiScale.II, MmiScale.III -> goodBg to goodFg
        MmiScale.IV, MmiScale.V -> warnBg to warnFg
        else -> errBg to errFg
    }
    val containerColor by animateColorAsState(targetValue = targetBg, animationSpec = tween(220), label = "mmi_badge_bg")
    val contentColor by animateColorAsState(targetValue = targetFg, animationSpec = tween(220), label = "mmi_badge_fg")
    val pgaG = pgaMps2 / STANDARD_GRAVITY_MPS2

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("vibration_mmi_card"),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        shadowElevation = if (isDarkTheme) 0.dp else 2.dp,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = containerColor,
                    modifier = Modifier.size(54.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            text = mmi.roman,
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.ExtraBold,
                            color = contentColor,
                        )
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = stringResource(R.string.vibration_mmi_card_title),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = "${stringResource(R.string.vibration_mmi_label, mmi.roman)} • ${mmi.descriptor}",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
            }

            Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = stringResource(R.string.vibration_metric_pga),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = String.format(Locale.US, "%.2f m/s²", pgaMps2),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = contentColor,
                )
                Text(
                    text = String.format(Locale.US, "%.3f g", pgaG),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
internal fun VibrationNoSensorState(modifier: Modifier = Modifier) {
    Column(
        modifier = modifier.testTag("vibration_no_sensor_state"),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(
            imageVector = Icons.Outlined.SensorsOff,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.error,
            modifier = Modifier.size(56.dp),
        )
        Spacer(modifier = Modifier.height(16.dp))
        Text(
            text = stringResource(R.string.vibration_no_sensor_title),
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = stringResource(R.string.vibration_no_sensor_subtitle),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}
