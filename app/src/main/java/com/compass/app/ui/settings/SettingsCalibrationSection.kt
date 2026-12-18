package com.compass.app.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Adjust
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.Radar
import androidx.compose.material.icons.outlined.RestartAlt
import androidx.compose.material.icons.outlined.Sensors
import androidx.compose.material.icons.outlined.Straighten
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.compass.app.R
import com.compass.app.data.AppSettings
import com.compass.app.sensors.effectiveArAlignmentDeg
import com.compass.app.sensors.formatCalibrationAge
import com.compass.app.sensors.isCompassBiasValidForUse
import java.util.Locale
import kotlin.math.abs

/**
 * Dedicated `Settings > Calibration` section showing age, validity, fit quality, and remaining
 * error for Compass 3D bias, AR/Sky visual alignment, Bubble Level offset, and Metal Detector baseline,
 * plus targeted clear buttons and a full "Reset all calibrations" confirmation action.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun CalibrationSettingsSection(
    settings: AppSettings,
    isDarkTheme: Boolean,
    pulseIfEnabled: () -> Unit,
    onCalibrateCompassNow: () -> Unit,
    onClearCompassCalibration: () -> Unit,
    onClearArAlignment: () -> Unit,
    onClearLevelCalibration: () -> Unit,
    onResetAllCalibrations: () -> Unit,
) {
    val nowMs = System.currentTimeMillis()
    var showResetAllConfirm by remember { mutableStateOf(false) }

    SettingsSectionCard(
        title = stringResource(R.string.settings_section_calibration),
        isDarkTheme = isDarkTheme,
    ) {
        val comp = settings.compassCalibration
        val compValid = isCompassBiasValidForUse(comp, nowMs)
        val compStatusText = when {
            !comp.isCalibrated -> "Not calibrated (relying on OS rotation vector)"
            comp.isExpired(nowMs) -> "Expired (${formatCalibrationAge(comp.calibratedAtMillis, nowMs)}, RMS ${fmt(comp.fitRmsUt)} µT)"
            !compValid -> "Quality check failed (RMS ${fmt(comp.fitRmsUt)} µT, radius ${fmt(comp.fittedRadiusUt)} µT)"
            else -> "${formatCalibrationAge(comp.calibratedAtMillis, nowMs)} · Bias ${fmt(comp.bias.magnitudeUt)} µT · RMS ${fmt(comp.fitRmsUt)} µT · ${if (settings.useCompassMagnetometerBias) "Active" else "Off"}"
        }
        CalibrationEntryItem(
            headline = stringResource(R.string.settings_cal_compass_title),
            supporting = compStatusText,
            icon = Icons.Outlined.Explore,
        ) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                FilledTonalButton(
                    onClick = { pulseIfEnabled(); onCalibrateCompassNow() },
                    shape = CircleShape,
                    modifier = Modifier.minimumInteractiveComponentSize().testTag("cal_compass_run_btn"),
                ) {
                    Text(stringResource(R.string.compass_3d_cal_start))
                }
                if (comp.isCalibrated) {
                    OutlinedButton(
                        onClick = { pulseIfEnabled(); onClearCompassCalibration() },
                        shape = CircleShape,
                        modifier = Modifier.minimumInteractiveComponentSize().testTag("cal_compass_clear_btn"),
                    ) {
                        Text(stringResource(R.string.settings_cal_clear_compass))
                    }
                }
            }
        }
        SectionDivider()

        val arRec = settings.arAlignment
        val arActiveDeg = effectiveArAlignmentDeg(arRec, nowMs)
        val arStatusText = when {
            !arRec.hasOffset -> "No visual offset (0.0°)"
            arRec.isExpired(nowMs) -> "Expired (>24 h old · ignored)"
            else -> "${formatCalibrationAge(arRec.updatedAtMillis, nowMs)} · Offset ${String.format(Locale.US, "%+.1f°", arActiveDeg)} · ${if (arRec.applyToWholeCompass) "Applied to whole compass" else "AR & Sky only"}"
        }
        CalibrationEntryItem(
            headline = stringResource(R.string.settings_cal_ar_title),
            supporting = arStatusText,
            icon = Icons.Outlined.Adjust,
        ) {
            if (arRec.hasOffset) {
                OutlinedButton(
                    onClick = { pulseIfEnabled(); onClearArAlignment() },
                    shape = CircleShape,
                    modifier = Modifier.minimumInteractiveComponentSize().testTag("cal_ar_clear_btn"),
                ) {
                    Text(stringResource(R.string.settings_cal_clear_ar))
                }
            }
        }
        SectionDivider()

        val levelStatusText = if (settings.isLevelCalibrated) {
            val age = if (settings.levelCalibrationTimestampMs > 0L) {
                formatCalibrationAge(settings.levelCalibrationTimestampMs, nowMs) + " · "
            } else {
                ""
            }
            "${age}Pitch ${String.format(Locale.US, "%+.1f°", settings.levelPitchOffsetDeg)}, Roll ${String.format(Locale.US, "%+.1f°", settings.levelRollOffsetDeg)} (±0.3° est.)"
        } else {
            "Default factory plane (±0.5° uncalibrated)"
        }
        CalibrationEntryItem(
            headline = stringResource(R.string.settings_cal_level_title),
            supporting = levelStatusText,
            icon = Icons.Outlined.Straighten,
        ) {
            if (settings.isLevelCalibrated) {
                OutlinedButton(
                    onClick = { pulseIfEnabled(); onClearLevelCalibration() },
                    shape = CircleShape,
                    modifier = Modifier.minimumInteractiveComponentSize().testTag("cal_level_clear_btn"),
                ) {
                    Text(stringResource(R.string.settings_cal_clear_level))
                }
            }
        }
        SectionDivider()

        val metalBias = settings.metalDetectorSensorBias
        val metalStatusText = if (metalBias.isCalibrated) {
            val age = if (settings.metalDetectorBiasTimestampMs > 0L) {
                formatCalibrationAge(settings.metalDetectorBiasTimestampMs, nowMs) + " · "
            } else {
                ""
            }
            "${age}Bias ${fmt(metalBias.magnitudeUt)} µT (isolated to Metal Detector only)"
        } else {
            "Not calibrated (relative baseline used inside Metal Detector)"
        }
        ListItem(
            headlineContent = { Text(stringResource(R.string.settings_cal_metal_title), fontWeight = FontWeight.Medium) },
            supportingContent = { Text(metalStatusText) },
            leadingContent = { SettingIconBadge(icon = Icons.Outlined.Radar) },
            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        )
        SectionDivider()

        ClickableSettingItem(
            headline = stringResource(R.string.settings_cal_reset_all),
            supporting = stringResource(R.string.settings_cal_reset_all_subtitle),
            icon = Icons.Outlined.RestartAlt,
            onClick = { showResetAllConfirm = true },
            testTag = "setting_reset_all_calibrations_item",
            destructive = true,
        )
    }

    if (showResetAllConfirm) {
        AlertDialog(
            onDismissRequest = { showResetAllConfirm = false },
            icon = { Icon(imageVector = Icons.Outlined.Sensors, contentDescription = null) },
            title = { Text(stringResource(R.string.settings_cal_reset_all)) },
            text = { Text(stringResource(R.string.settings_cal_reset_all_subtitle)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        showResetAllConfirm = false
                        pulseIfEnabled()
                        onResetAllCalibrations()
                    },
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                    modifier = Modifier.minimumInteractiveComponentSize().testTag("cal_reset_all_confirm_btn"),
                ) {
                    Text(stringResource(R.string.settings_cal_reset_all))
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showResetAllConfirm = false },
                    modifier = Modifier.minimumInteractiveComponentSize(),
                ) {
                    Text(stringResource(R.string.level_calibration_cancel_button))
                }
            },
        )
    }
}

@Composable
private fun CalibrationEntryItem(
    headline: String,
    supporting: String,
    icon: ImageVector,
    actions: @Composable () -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        ListItem(
            headlineContent = { Text(headline, fontWeight = FontWeight.Medium) },
            supportingContent = { Text(supporting) },
            leadingContent = { SettingIconBadge(icon = icon) },
            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        )
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 56.dp, end = 16.dp, bottom = 12.dp),
        ) {
            actions()
        }
    }
}

private fun fmt(v: Float): String =
    if (v.isFinite() && abs(v) < 10_000f) String.format(Locale.US, "%.1f", v) else "0.0"
