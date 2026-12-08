package com.compass.app.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.VolumeUp
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.Radar
import androidx.compose.material.icons.outlined.RestartAlt
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.ScreenLockPortrait
import androidx.compose.material.icons.outlined.Straighten
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.Vibration
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.compass.app.R
import com.compass.app.data.AppSettings
import com.compass.app.utils.MetalAudioStyle
import com.compass.app.utils.MetalDetectorMode
import com.compass.app.utils.MetalDetectorSensitivity
import com.compass.app.utils.VibrationAlertMode
import com.compass.app.utils.VibrationEngine
import com.compass.app.utils.VibrationMode
import com.compass.app.utils.VibrationUnit
import kotlin.math.roundToInt

@Composable
internal fun MetalDetectorSettingsSection(
    settings: AppSettings,
    isDarkTheme: Boolean,
    pulseIfEnabled: () -> Unit,
    onOpenChoiceSheet: (ActiveChoiceSheet) -> Unit,
    onSelectMetalDetectorSensitivity: (MetalDetectorSensitivity) -> Unit,
    onSelectMetalDetectorDefaultMode: (MetalDetectorMode) -> Unit,
    onSelectMetalDetectorAudioStyle: (MetalAudioStyle) -> Unit,
    onSetMetalDetectorHapticsEnabled: (Boolean) -> Unit,
    onClearMetalDetectorSensorBias: () -> Unit,
    onShowClearedMetalCalibrationSnackbar: () -> Unit,
) {
    SettingsSectionCard(title = stringResource(R.string.settings_section_metal_detector), isDarkTheme = isDarkTheme) {
        SegmentedSettingItem(
            headline = stringResource(R.string.settings_metal_sensitivity_title),
            icon = Icons.Outlined.Radar,
            options = listOf(
                MetalDetectorSensitivity.LOW to stringResource(R.string.metal_sensitivity_low),
                MetalDetectorSensitivity.MEDIUM to stringResource(R.string.metal_sensitivity_medium),
                MetalDetectorSensitivity.HIGH to stringResource(R.string.metal_sensitivity_high),
            ),
            selected = settings.metalDetectorSensitivity,
            onSelect = { s -> if (s != settings.metalDetectorSensitivity) { pulseIfEnabled(); onSelectMetalDetectorSensitivity(s) } },
            testTagPrefix = "setting_metal_sensitivity",
        )
        SectionDivider()

        SegmentedSettingItem(
            headline = stringResource(R.string.settings_metal_default_mode_title),
            icon = Icons.Outlined.Tune,
            options = listOf(
                MetalDetectorMode.MOTION to stringResource(R.string.metal_detector_mode_motion),
                MetalDetectorMode.PINPOINT to stringResource(R.string.metal_detector_mode_pinpoint),
            ),
            selected = settings.metalDetectorDefaultMode,
            onSelect = { m -> if (m != settings.metalDetectorDefaultMode) { pulseIfEnabled(); onSelectMetalDetectorDefaultMode(m) } },
            testTagPrefix = "setting_metal_default_mode",
        )
        SectionDivider()

        SegmentedSettingItem(
            headline = stringResource(R.string.settings_metal_audio_style_title),
            icon = Icons.AutoMirrored.Outlined.VolumeUp,
            options = listOf(
                MetalAudioStyle.TONE to stringResource(R.string.metal_detector_audio_tone),
                MetalAudioStyle.PULSE to stringResource(R.string.metal_detector_audio_pulse),
                MetalAudioStyle.OFF to stringResource(R.string.metal_detector_audio_off),
            ),
            selected = settings.metalDetectorAudioStyle,
            onSelect = { style -> if (style != settings.metalDetectorAudioStyle) { pulseIfEnabled(); onSelectMetalDetectorAudioStyle(style) } },
            testTagPrefix = "setting_metal_audio_style",
        )
        SectionDivider()

        SwitchSettingItem(
            headline = stringResource(R.string.settings_metal_haptics_title),
            supporting = stringResource(R.string.settings_metal_haptics_subtitle),
            icon = Icons.Outlined.Vibration,
            checked = settings.metalDetectorHapticsEnabled,
            onCheckedChange = { enabled -> pulseIfEnabled(); onSetMetalDetectorHapticsEnabled(enabled) },
            testTag = "setting_metal_haptics_switch",
        )
        SectionDivider()

        ClickableSettingItem(
            headline = stringResource(R.string.settings_metal_graph_window_title),
            supporting = stringResource(R.string.settings_metal_graph_window_format, settings.metalDetectorGraphWindowSeconds),
            icon = Icons.Outlined.Schedule,
            onClick = { onOpenChoiceSheet(ActiveChoiceSheet.METAL_GRAPH_WINDOW) },
            testTag = "setting_metal_graph_window_item",
        )
        SectionDivider()

        ClickableSettingItem(
            headline = stringResource(R.string.settings_metal_clear_calibration_title),
            supporting = if (settings.metalDetectorSensorBias.isCalibrated) {
                stringResource(R.string.settings_metal_clear_calibration_active, settings.metalDetectorSensorBias.magnitudeUt)
            } else {
                stringResource(R.string.settings_metal_clear_calibration_none)
            },
            icon = Icons.Outlined.RestartAlt,
            onClick = {
                if (settings.metalDetectorSensorBias.isCalibrated) {
                    pulseIfEnabled()
                    onClearMetalDetectorSensorBias()
                    onShowClearedMetalCalibrationSnackbar()
                }
            },
            testTag = "setting_metal_clear_calibration_item",
        )
    }
}

@Composable
internal fun VibrationSettingsSection(
    settings: AppSettings,
    isDarkTheme: Boolean,
    pulseIfEnabled: () -> Unit,
    onOpenChoiceSheet: (ActiveChoiceSheet) -> Unit,
    onSelectVibrationDefaultMode: (VibrationMode) -> Unit,
    onSelectVibrationUnit: (VibrationUnit) -> Unit,
    onSetVibrationFftWindowSize: (Int) -> Unit,
    onSetVibrationTriggerThresholdMps2: (Float) -> Unit,
    onSelectVibrationAlertMode: (VibrationAlertMode) -> Unit,
    onSetVibrationKeepScreenOn: (Boolean) -> Unit,
) {
    SettingsSectionCard(title = stringResource(R.string.settings_section_vibration), isDarkTheme = isDarkTheme) {
        SegmentedSettingItem(
            headline = stringResource(R.string.settings_vibration_default_mode_title),
            icon = Icons.Outlined.GraphicEq,
            options = listOf(
                VibrationMode.SEISMOGRAPH to stringResource(R.string.vibration_mode_seismograph),
                VibrationMode.MACHINE to stringResource(R.string.vibration_mode_machine),
            ),
            selected = settings.vibrationDefaultMode,
            onSelect = { m -> if (m != settings.vibrationDefaultMode) { pulseIfEnabled(); onSelectVibrationDefaultMode(m) } },
            testTagPrefix = "setting_vibration_default_mode",
        )
        SectionDivider()

        SegmentedSettingItem(
            headline = stringResource(R.string.settings_vibration_unit_title),
            icon = Icons.Outlined.Straighten,
            options = listOf(
                VibrationUnit.MPS2 to stringResource(R.string.vibration_unit_mps2),
                VibrationUnit.G to stringResource(R.string.vibration_unit_g),
                VibrationUnit.MM_PER_SEC to stringResource(R.string.vibration_unit_mms),
            ),
            selected = settings.vibrationUnit,
            onSelect = { u -> if (u != settings.vibrationUnit) { pulseIfEnabled(); onSelectVibrationUnit(u) } },
            testTagPrefix = "setting_vibration_unit",
        )
        SectionDivider()

        ClickableSettingItem(
            headline = stringResource(R.string.settings_vibration_graph_window_title),
            supporting = stringResource(R.string.settings_vibration_graph_window_format, settings.vibrationGraphWindowSeconds),
            icon = Icons.Outlined.Schedule,
            onClick = { onOpenChoiceSheet(ActiveChoiceSheet.VIBRATION_GRAPH_WINDOW) },
            testTag = "setting_vibration_graph_window_item",
        )
        SectionDivider()

        SegmentedSettingItem(
            headline = stringResource(R.string.settings_vibration_fft_size_title),
            icon = Icons.Outlined.Tune,
            options = listOf(
                256 to stringResource(R.string.settings_vibration_fft_256),
                512 to stringResource(R.string.settings_vibration_fft_512),
            ),
            selected = settings.vibrationFftWindowSize,
            onSelect = { size -> if (size != settings.vibrationFftWindowSize) { pulseIfEnabled(); onSetVibrationFftWindowSize(size) } },
            testTagPrefix = "setting_vibration_fft_size",
        )
        SectionDivider()

        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    SettingIconBadge(icon = Icons.Outlined.WarningAmber)
                    Text(
                        text = stringResource(R.string.settings_vibration_threshold_title),
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
                Text(
                    text = stringResource(R.string.settings_vibration_threshold_value, settings.vibrationTriggerThresholdMps2),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
            Slider(
                value = settings.vibrationTriggerThresholdMps2.coerceIn(
                    VibrationEngine.MIN_USER_TRIGGER_MPS2,
                    VibrationEngine.MAX_USER_TRIGGER_MPS2,
                ),
                onValueChange = { raw -> onSetVibrationTriggerThresholdMps2((raw * 20f).roundToInt() / 20f) },
                valueRange = VibrationEngine.MIN_USER_TRIGGER_MPS2..VibrationEngine.MAX_USER_TRIGGER_MPS2,
                modifier = Modifier.fillMaxWidth().testTag("setting_vibration_threshold_slider"),
            )
        }
        SectionDivider()

        SegmentedSettingItem(
            headline = stringResource(R.string.settings_vibration_alert_title),
            icon = Icons.Outlined.NotificationsActive,
            options = listOf(
                VibrationAlertMode.SOUND to stringResource(R.string.vibration_alert_sound),
                VibrationAlertMode.VIBRATE to stringResource(R.string.vibration_alert_vibrate),
                VibrationAlertMode.OFF to stringResource(R.string.vibration_alert_off),
            ),
            selected = settings.vibrationAlertMode,
            onSelect = { m -> if (m != settings.vibrationAlertMode) { pulseIfEnabled(); onSelectVibrationAlertMode(m) } },
            testTagPrefix = "setting_vibration_alert_mode",
        )
        SectionDivider()

        SwitchSettingItem(
            headline = stringResource(R.string.settings_vibration_keep_screen_on_title),
            supporting = stringResource(R.string.settings_vibration_keep_screen_on_subtitle),
            icon = Icons.Outlined.ScreenLockPortrait,
            checked = settings.vibrationKeepScreenOn,
            onCheckedChange = { enabled -> pulseIfEnabled(); onSetVibrationKeepScreenOn(enabled) },
            testTag = "setting_vibration_keep_screen_on_switch",
        )
    }
}
