package com.compass.app.ui.settings

import android.os.Build
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.unit.dp
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Adjust
import androidx.compose.material.icons.outlined.BrightnessAuto
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.Mosque
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Route
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.ScreenLockPortrait
import androidx.compose.material.icons.outlined.ScreenRotation
import androidx.compose.material.icons.outlined.Sensors
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material.icons.outlined.Straighten
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.Vibration
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material.icons.outlined.WbSunny
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.compass.app.R
import com.compass.app.data.AltitudeUnit
import com.compass.app.data.AppSettings
import com.compass.app.data.CoordinateFormat
import com.compass.app.data.DistanceUnit
import com.compass.app.data.HapticStrength
import com.compass.app.data.HeadingSmoothing
import com.compass.app.data.InterferenceSensitivity
import com.compass.app.data.NorthMode
import com.compass.app.data.SpeedUnit
import com.compass.app.data.ThemePreference
import com.compass.app.data.TimeFormat
import com.compass.app.data.VerticalMode

@Composable
internal fun AppearanceSettingsSection(
    settings: AppSettings,
    isDarkTheme: Boolean,
    pulseIfEnabled: () -> Unit,
    onOpenChoiceSheet: (ActiveChoiceSheet) -> Unit,
    onSetDynamicColor: (Boolean) -> Unit,
) {
    SettingsSectionCard(title = stringResource(R.string.settings_section_appearance), isDarkTheme = isDarkTheme) {
        val themeLabel = when (settings.theme) {
            ThemePreference.SYSTEM -> stringResource(R.string.theme_system)
            ThemePreference.LIGHT -> stringResource(R.string.theme_light)
            ThemePreference.DARK -> stringResource(R.string.theme_dark)
        }
        ClickableSettingItem(
            headline = stringResource(R.string.settings_theme_title),
            supporting = themeLabel,
            icon = Icons.Outlined.BrightnessAuto,
            onClick = { onOpenChoiceSheet(ActiveChoiceSheet.THEME) },
            testTag = "setting_theme_item",
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            SectionDivider()
            SwitchSettingItem(
                headline = stringResource(R.string.settings_dynamic_color_title),
                supporting = stringResource(R.string.settings_dynamic_color_subtitle),
                icon = Icons.Outlined.Palette,
                checked = settings.dynamicColor,
                onCheckedChange = { enabled -> pulseIfEnabled(); onSetDynamicColor(enabled) },
                testTag = "setting_dynamic_color_switch",
            )
        }
    }
}

@Composable
internal fun CompassSettingsSection(
    settings: AppSettings,
    isDarkTheme: Boolean,
    pulseIfEnabled: (HapticStrength?) -> Unit,
    onOpenChoiceSheet: (ActiveChoiceSheet) -> Unit,
    onSelectNorthMode: (NorthMode) -> Unit,
    onSetQiblaToleranceDegrees: (Int) -> Unit,
    onSetMagneticInterferenceWarningEnabled: (Boolean) -> Unit,
    onSetShowHeadingWarningBanner: (Boolean) -> Unit = {},
    onSelectInterferenceSensitivity: (InterferenceSensitivity) -> Unit,
    onSelectHapticStrength: (HapticStrength) -> Unit,
    onSetShowSensorStatusCard: (Boolean) -> Unit,
    onSetShowDeclinationCard: (Boolean) -> Unit,
    onSetShowGpsCard: (Boolean) -> Unit,
    onSetShowTripCard: (Boolean) -> Unit,
    onSetShowQiblaMarker: (Boolean) -> Unit,
    onSetShowSunMoonMarkers: (Boolean) -> Unit,
    onSetKeepScreenOn: (Boolean) -> Unit,
    onCalibrateNow: () -> Unit,
    onSetUseCompassMagnetometerBias: (Boolean) -> Unit = {},
    onSelectLocationSourceMode: (com.compass.app.core.location.LocationSourceMode) -> Unit = {},
) {
    SettingsSectionCard(title = stringResource(R.string.settings_section_compass), isDarkTheme = isDarkTheme) {
        SegmentedSettingItem(
            headline = stringResource(R.string.settings_north_mode_title),
            icon = Icons.Outlined.Explore,
            options = listOf(
                NorthMode.TRUE_NORTH to stringResource(R.string.north_mode_true),
                NorthMode.MAGNETIC_NORTH to stringResource(R.string.north_mode_magnetic),
            ),
            selected = settings.northMode,
            onSelect = { mode -> if (mode != settings.northMode) { pulseIfEnabled(null); onSelectNorthMode(mode) } },
            testTagPrefix = "setting_north",
        )
        SectionDivider()

        SegmentedSettingItem(
            headline = stringResource(R.string.settings_location_source_title),
            icon = Icons.Outlined.LocationOn,
            options = listOf(
                com.compass.app.core.location.LocationSourceMode.AUTOMATIC to stringResource(R.string.settings_location_source_automatic),
                com.compass.app.core.location.LocationSourceMode.GPS_ONLY to stringResource(R.string.settings_location_source_gps_only),
            ),
            selected = settings.locationSourceMode,
            onSelect = { mode ->
                if (mode != settings.locationSourceMode) {
                    pulseIfEnabled(null)
                    onSelectLocationSourceMode(mode)
                }
            },
            testTagPrefix = "setting_location_source",
        )
        if (settings.locationSourceMode == com.compass.app.core.location.LocationSourceMode.GPS_ONLY) {
            androidx.compose.material3.Text(
                text = stringResource(R.string.settings_location_source_gps_only_note),
                style = androidx.compose.material3.MaterialTheme.typography.bodySmall,
                color = androidx.compose.material3.MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = androidx.compose.ui.Modifier.padding(start = 18.dp, end = 18.dp, bottom = 12.dp),
            )
        }
        SectionDivider()

        val smoothingLabel = when (settings.headingSmoothing) {
            HeadingSmoothing.LOW -> stringResource(R.string.smoothing_low)
            HeadingSmoothing.MEDIUM -> stringResource(R.string.smoothing_medium)
            HeadingSmoothing.HIGH -> stringResource(R.string.smoothing_high)
        }
        ClickableSettingItem(
            headline = stringResource(R.string.settings_heading_smoothing_title),
            supporting = smoothingLabel,
            icon = Icons.Outlined.Tune,
            onClick = { onOpenChoiceSheet(ActiveChoiceSheet.SMOOTHING) },
            testTag = "setting_smoothing_item",
        )
        SectionDivider()

        val verticalModeLabel = when (settings.verticalMode) {
            VerticalMode.AUTO -> stringResource(R.string.vertical_mode_auto)
            VerticalMode.ALWAYS_FLAT -> stringResource(R.string.vertical_mode_always_flat)
            VerticalMode.ALWAYS_VERTICAL -> stringResource(R.string.vertical_mode_always_vertical)
        }
        ClickableSettingItem(
            headline = stringResource(R.string.settings_vertical_mode_title),
            supporting = verticalModeLabel,
            icon = Icons.Outlined.ScreenRotation,
            onClick = { onOpenChoiceSheet(ActiveChoiceSheet.VERTICAL_MODE) },
            testTag = "setting_vertical_mode_item",
        )
        SectionDivider()

        SegmentedSettingItem(
            headline = stringResource(R.string.settings_qibla_tolerance_title),
            icon = Icons.Outlined.Mosque,
            options = listOf(
                1 to stringResource(R.string.qibla_tolerance_format, 1),
                3 to stringResource(R.string.qibla_tolerance_format, 3),
                5 to stringResource(R.string.qibla_tolerance_format, 5),
            ),
            selected = settings.qiblaToleranceDegrees,
            onSelect = { deg -> if (deg != settings.qiblaToleranceDegrees) { pulseIfEnabled(null); onSetQiblaToleranceDegrees(deg) } },
            testTagPrefix = "setting_qibla_tolerance",
        )
        SectionDivider()

        SwitchSettingItem(
            headline = stringResource(R.string.settings_interference_warning_title),
            supporting = stringResource(R.string.settings_interference_warning_subtitle),
            icon = Icons.Outlined.WarningAmber,
            checked = settings.magneticInterferenceWarningEnabled,
            onCheckedChange = { enabled -> pulseIfEnabled(null); onSetMagneticInterferenceWarningEnabled(enabled) },
            testTag = "setting_interference_warning_switch",
        )
        SectionDivider()

        SwitchSettingItem(
            headline = stringResource(R.string.settings_show_heading_warning_banner_title),
            supporting = stringResource(R.string.settings_show_heading_warning_banner_subtitle),
            icon = Icons.Outlined.WarningAmber,
            checked = settings.showHeadingWarningBanner,
            onCheckedChange = { enabled -> pulseIfEnabled(null); onSetShowHeadingWarningBanner(enabled) },
            testTag = "setting_show_heading_warning_banner_switch",
        )
        SectionDivider()

        SegmentedSettingItem(
            headline = stringResource(R.string.settings_interference_sensitivity_title),
            icon = Icons.Outlined.Sensors,
            options = listOf(
                InterferenceSensitivity.LOW to stringResource(R.string.sensitivity_low),
                InterferenceSensitivity.NORMAL to stringResource(R.string.sensitivity_normal),
                InterferenceSensitivity.HIGH to stringResource(R.string.sensitivity_high),
            ),
            selected = settings.interferenceSensitivity,
            onSelect = { s -> if (s != settings.interferenceSensitivity) { pulseIfEnabled(null); onSelectInterferenceSensitivity(s) } },
            testTagPrefix = "setting_interference_sensitivity",
        )
        SectionDivider()

        SegmentedSettingItem(
            headline = stringResource(R.string.settings_haptic_strength_title),
            icon = Icons.Outlined.Vibration,
            options = listOf(
                HapticStrength.OFF to stringResource(R.string.haptic_strength_off),
                HapticStrength.LIGHT to stringResource(R.string.haptic_strength_light),
                HapticStrength.STRONG to stringResource(R.string.haptic_strength_strong),
            ),
            selected = settings.hapticStrength,
            onSelect = { strength -> if (strength != settings.hapticStrength) { pulseIfEnabled(strength); onSelectHapticStrength(strength) } },
            testTagPrefix = "setting_haptic_strength",
        )
        SectionDivider()

        SwitchSettingItem(
            headline = stringResource(R.string.settings_show_sensor_card_title),
            supporting = stringResource(R.string.settings_show_sensor_card_subtitle),
            icon = Icons.Outlined.Sensors,
            checked = settings.showSensorStatusCard,
            onCheckedChange = { visible -> pulseIfEnabled(null); onSetShowSensorStatusCard(visible) },
            testTag = "setting_show_sensor_card_switch",
        )
        SectionDivider()

        SwitchSettingItem(
            headline = stringResource(R.string.settings_show_declination_card_title),
            supporting = stringResource(R.string.settings_show_declination_card_subtitle),
            icon = Icons.Outlined.Explore,
            checked = settings.showDeclinationCard,
            onCheckedChange = { visible -> pulseIfEnabled(null); onSetShowDeclinationCard(visible) },
            testTag = "setting_show_declination_card_switch",
        )
        SectionDivider()

        SwitchSettingItem(
            headline = stringResource(R.string.settings_show_gps_card_title),
            supporting = stringResource(R.string.settings_show_gps_card_subtitle),
            icon = Icons.Outlined.LocationOn,
            checked = settings.showGpsCard,
            onCheckedChange = { visible -> pulseIfEnabled(null); onSetShowGpsCard(visible) },
            testTag = "setting_show_gps_card_switch",
        )
        SectionDivider()

        SwitchSettingItem(
            headline = stringResource(R.string.settings_show_trip_card_title),
            supporting = stringResource(R.string.settings_show_trip_card_subtitle),
            icon = Icons.Outlined.Route,
            checked = settings.showTripCard,
            onCheckedChange = { visible -> pulseIfEnabled(null); onSetShowTripCard(visible) },
            testTag = "setting_show_trip_card_switch",
        )
        SectionDivider()

        SwitchSettingItem(
            headline = stringResource(R.string.settings_show_qibla_marker_title),
            supporting = stringResource(R.string.settings_show_qibla_marker_subtitle),
            icon = Icons.Outlined.Mosque,
            checked = settings.showQiblaMarker,
            onCheckedChange = { visible -> pulseIfEnabled(null); onSetShowQiblaMarker(visible) },
            testTag = "setting_show_qibla_marker_switch",
        )
        SectionDivider()

        SwitchSettingItem(
            headline = stringResource(R.string.settings_show_sun_moon_markers_title),
            supporting = stringResource(R.string.settings_show_sun_moon_markers_subtitle),
            icon = Icons.Outlined.WbSunny,
            checked = settings.showSunMoonMarkers,
            onCheckedChange = { visible -> pulseIfEnabled(null); onSetShowSunMoonMarkers(visible) },
            testTag = "setting_show_sun_moon_markers_switch",
        )
        SectionDivider()

        SwitchSettingItem(
            headline = stringResource(R.string.settings_keep_screen_on_title),
            supporting = stringResource(R.string.settings_keep_screen_on_subtitle),
            icon = Icons.Outlined.ScreenLockPortrait,
            checked = settings.keepScreenOn,
            onCheckedChange = { enabled -> pulseIfEnabled(null); onSetKeepScreenOn(enabled) },
            testTag = "setting_keep_screen_on_switch",
        )
        SectionDivider()

        val compassCal = settings.compassCalibration
        SwitchSettingItem(
            headline = stringResource(R.string.settings_compass_mag_bias_title),
            supporting = if (compassCal.isCalibrated) {
                stringResource(
                    R.string.settings_compass_mag_bias_active_subtitle,
                    compassCal.bias.magnitudeUt,
                )
            } else {
                stringResource(R.string.settings_compass_mag_bias_unavailable_subtitle)
            },
            icon = Icons.Outlined.Sensors,
            checked = settings.useCompassMagnetometerBias && compassCal.isCalibrated,
            onCheckedChange = { enabled ->
                if (compassCal.isCalibrated || !enabled) {
                    pulseIfEnabled(null)
                    onSetUseCompassMagnetometerBias(enabled)
                }
            },
            testTag = "setting_compass_mag_bias_switch",
        )
        SectionDivider()

        ClickableSettingItem(
            headline = stringResource(R.string.settings_calibrate_now_title),
            supporting = stringResource(R.string.settings_calibrate_now_subtitle),
            icon = Icons.Outlined.Adjust,
            onClick = { pulseIfEnabled(null); onCalibrateNow() },
            testTag = "setting_calibrate_now_item",
            highlighted = true,
        )
    }
}

@Composable
internal fun UnitsSettingsSection(
    settings: AppSettings,
    isDarkTheme: Boolean,
    pulseIfEnabled: () -> Unit,
    onSelectDistanceUnit: (DistanceUnit) -> Unit,
    onSelectAltitudeUnit: (AltitudeUnit) -> Unit,
    onSelectCoordinateFormat: (CoordinateFormat) -> Unit,
    onSelectTimeFormat: (TimeFormat) -> Unit,
    onSelectSpeedUnit: (SpeedUnit) -> Unit,
) {
    SettingsSectionCard(title = stringResource(R.string.settings_section_units), isDarkTheme = isDarkTheme) {
        SegmentedSettingItem(
            headline = stringResource(R.string.settings_distance_unit_title),
            icon = Icons.Outlined.Straighten,
            options = listOf(
                DistanceUnit.KM to stringResource(R.string.unit_km_short),
                DistanceUnit.MILES to stringResource(R.string.unit_miles_short),
            ),
            selected = settings.distanceUnit,
            onSelect = { unit -> if (unit != settings.distanceUnit) { pulseIfEnabled(); onSelectDistanceUnit(unit) } },
            testTagPrefix = "setting_distance",
        )
        SectionDivider()
        SegmentedSettingItem(
            headline = stringResource(R.string.settings_altitude_unit_title),
            icon = Icons.Outlined.Straighten,
            options = listOf(
                AltitudeUnit.METERS to stringResource(R.string.unit_meters_short),
                AltitudeUnit.FEET to stringResource(R.string.unit_feet_short),
            ),
            selected = settings.altitudeUnit,
            onSelect = { unit -> if (unit != settings.altitudeUnit) { pulseIfEnabled(); onSelectAltitudeUnit(unit) } },
            testTagPrefix = "setting_altitude",
        )
        SectionDivider()
        SegmentedSettingItem(
            headline = stringResource(R.string.settings_coordinate_format_title),
            icon = Icons.Outlined.LocationOn,
            options = listOf(
                CoordinateFormat.DECIMAL to stringResource(R.string.coord_decimal),
                CoordinateFormat.DMS to stringResource(R.string.coord_dms),
                CoordinateFormat.DDM to stringResource(R.string.coord_ddm),
            ),
            selected = settings.coordinateFormat,
            onSelect = { format -> if (format != settings.coordinateFormat) { pulseIfEnabled(); onSelectCoordinateFormat(format) } },
            testTagPrefix = "setting_coord",
        )
        SectionDivider()
        SegmentedSettingItem(
            headline = stringResource(R.string.settings_time_format_title),
            icon = Icons.Outlined.Schedule,
            options = listOf(
                TimeFormat.HOUR_12 to stringResource(R.string.time_format_12h),
                TimeFormat.HOUR_24 to stringResource(R.string.time_format_24h),
            ),
            selected = settings.timeFormat,
            onSelect = { format -> if (format != settings.timeFormat) { pulseIfEnabled(); onSelectTimeFormat(format) } },
            testTagPrefix = "setting_time_format",
        )
        SectionDivider()
        SegmentedSettingItem(
            headline = stringResource(R.string.settings_speed_unit_title),
            icon = Icons.Outlined.Speed,
            options = listOf(
                SpeedUnit.KMH to stringResource(R.string.unit_speed_kmh),
                SpeedUnit.MPH to stringResource(R.string.unit_speed_mph),
                SpeedUnit.MPS to stringResource(R.string.unit_speed_mps),
                SpeedUnit.KNOTS to stringResource(R.string.unit_speed_knots),
            ),
            selected = settings.speedUnit,
            onSelect = { unit -> if (unit != settings.speedUnit) { pulseIfEnabled(); onSelectSpeedUnit(unit) } },
            testTagPrefix = "setting_speed",
        )
    }
}
