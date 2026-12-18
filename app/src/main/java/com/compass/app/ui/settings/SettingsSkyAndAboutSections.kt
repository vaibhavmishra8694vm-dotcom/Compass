package com.compass.app.ui.settings

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CenterFocusStrong
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.FactCheck
import androidx.compose.material.icons.outlined.Height
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.NightsStay
import androidx.compose.material.icons.outlined.RestartAlt
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Sensors
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material.icons.outlined.WbSunny
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.compass.app.BuildConfig
import com.compass.app.R
import com.compass.app.data.AppSettings
import com.compass.app.data.HeadingSmoothing
import com.compass.app.data.SkyLabelDensity
import com.compass.app.data.SkyNamesLanguage
import com.compass.app.data.SkyTimelapseSpeed
import com.compass.app.data.TimeFormat
import kotlin.math.roundToInt

private const val SKY_MAG_MIN = 3.0f
private const val SKY_MAG_MAX = 6.5f
private const val SKY_FOV_MIN = 10f
private const val SKY_FOV_MAX = 120f

@Composable
internal fun SkyMapSettingsSection(
    settings: AppSettings,
    isDarkTheme: Boolean,
    pulseIfEnabled: () -> Unit,
    onSetSkyMagnitudeLimit: (Float) -> Unit,
    onSelectSkyLabelDensity: (SkyLabelDensity) -> Unit,
    onSelectSkyNamesLanguage: (SkyNamesLanguage) -> Unit,
    onSetSkyShowConstellationLines: (Boolean) -> Unit,
    onSetSkyShowConstellationLabels: (Boolean) -> Unit,
    onSetSkyShowStarLabels: (Boolean) -> Unit,
    onSetSkyShowPlanets: (Boolean) -> Unit,
    onSetSkyShowSunMoon: (Boolean) -> Unit,
    onSetSkyShowDsos: (Boolean) -> Unit,
    onSetSkyShowMeteorShowers: (Boolean) -> Unit,
    onSetSkyShowHorizon: (Boolean) -> Unit,
    onSetSkyShowEquator: (Boolean) -> Unit,
    onSetSkyShowEcliptic: (Boolean) -> Unit,
    onSetSkyShowRaDecGrid: (Boolean) -> Unit,
    onSetSkyShowAltAzGrid: (Boolean) -> Unit,
    onSetSkyShowMilkyWay: (Boolean) -> Unit,
    onSetSkyNightVisionRed: (Boolean) -> Unit,
    onSetSkySensorModeDefault: (Boolean) -> Unit,
    onSelectSkySensorSmoothing: (HeadingSmoothing) -> Unit,
    onSetSkyDefaultFovDeg: (Float) -> Unit,
    onSelectSkyTimelapseSpeed: (SkyTimelapseSpeed) -> Unit,
) {
    SettingsSectionCard(title = stringResource(R.string.settings_section_sky), isDarkTheme = isDarkTheme) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    SettingIconBadge(icon = Icons.Outlined.NightsStay)
                    Text(
                        text = stringResource(R.string.settings_sky_mag_limit_title),
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
                Text(
                    text = stringResource(R.string.settings_sky_mag_limit_value, settings.skyMagnitudeLimit),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
            Slider(
                value = settings.skyMagnitudeLimit.coerceIn(SKY_MAG_MIN, SKY_MAG_MAX),
                onValueChange = { raw -> onSetSkyMagnitudeLimit((raw * 10f).roundToInt() / 10f) },
                valueRange = SKY_MAG_MIN..SKY_MAG_MAX,
                modifier = Modifier.fillMaxWidth().testTag("setting_sky_mag_limit_slider"),
            )
        }
        SectionDivider()

        SegmentedSettingItem(
            headline = stringResource(R.string.sky_names_language_label),
            icon = Icons.Outlined.Explore,
            options = listOf(
                SkyNamesLanguage.ENGLISH to stringResource(R.string.sky_lang_english),
                SkyNamesLanguage.INDIAN to stringResource(R.string.sky_lang_indian),
                SkyNamesLanguage.BOTH to stringResource(R.string.sky_lang_both),
            ),
            selected = settings.skyNamesLanguage,
            onSelect = { lang -> if (lang != settings.skyNamesLanguage) { pulseIfEnabled(); onSelectSkyNamesLanguage(lang) } },
            testTagPrefix = "setting_sky_names_lang",
        )
        SectionDivider()

        SegmentedSettingItem(
            headline = stringResource(R.string.sky_label_density_label),
            icon = Icons.Outlined.Tune,
            options = listOf(
                SkyLabelDensity.MINIMAL to stringResource(R.string.sky_density_minimal),
                SkyLabelDensity.NORMAL to stringResource(R.string.sky_density_normal),
                SkyLabelDensity.DETAILED to stringResource(R.string.sky_density_detailed),
            ),
            selected = settings.skyLabelDensity,
            onSelect = { d -> if (d != settings.skyLabelDensity) { pulseIfEnabled(); onSelectSkyLabelDensity(d) } },
            testTagPrefix = "setting_sky_label_density",
        )
        SectionDivider()

        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.settings_sky_default_fov_title), style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
                Text(
                    text = stringResource(R.string.settings_sky_default_fov_value, settings.skyDefaultFovDeg.roundToInt()),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
            Slider(
                value = settings.skyDefaultFovDeg.coerceIn(SKY_FOV_MIN, SKY_FOV_MAX),
                onValueChange = { raw -> onSetSkyDefaultFovDeg((raw / 5f).roundToInt() * 5f) },
                valueRange = SKY_FOV_MIN..SKY_FOV_MAX,
                modifier = Modifier.fillMaxWidth().testTag("setting_sky_fov_slider"),
            )
        }
        SectionDivider()

        SwitchSettingItem(
            headline = stringResource(R.string.settings_sky_sensor_mode_title),
            supporting = stringResource(R.string.settings_sky_sensor_mode_subtitle),
            icon = Icons.Outlined.Sensors,
            checked = settings.skySensorModeDefault,
            onCheckedChange = { enabled -> pulseIfEnabled(); onSetSkySensorModeDefault(enabled) },
            testTag = "setting_sky_sensor_mode_switch",
        )
        SectionDivider()

        SegmentedSettingItem(
            headline = stringResource(R.string.settings_sky_smoothing_title),
            icon = Icons.Outlined.Speed,
            options = listOf(
                HeadingSmoothing.LOW to stringResource(R.string.smoothing_low),
                HeadingSmoothing.MEDIUM to stringResource(R.string.smoothing_medium),
                HeadingSmoothing.HIGH to stringResource(R.string.smoothing_high),
            ),
            selected = settings.skySensorSmoothing,
            onSelect = { sm -> if (sm != settings.skySensorSmoothing) { pulseIfEnabled(); onSelectSkySensorSmoothing(sm) } },
            testTagPrefix = "setting_sky_smoothing",
        )
        SectionDivider()

        SegmentedSettingItem(
            headline = stringResource(R.string.settings_sky_timelapse_speed_title),
            icon = Icons.Outlined.Schedule,
            options = SkyTimelapseSpeed.entries.map { it to it.label },
            selected = settings.skyTimelapseSpeed,
            onSelect = { spd -> if (spd != settings.skyTimelapseSpeed) { pulseIfEnabled(); onSelectSkyTimelapseSpeed(spd) } },
            testTagPrefix = "setting_sky_timelapse_speed",
        )
        SectionDivider()

        SwitchSettingItem(stringResource(R.string.sky_layer_night_red), icon = Icons.Outlined.VisibilityOff, checked = settings.skyNightVisionRed, onCheckedChange = { pulseIfEnabled(); onSetSkyNightVisionRed(it) }, testTag = "setting_sky_night_red_switch")
        SwitchSettingItem(stringResource(R.string.sky_layer_constellation_lines), icon = Icons.Outlined.NightsStay, checked = settings.skyShowConstellationLines, onCheckedChange = { pulseIfEnabled(); onSetSkyShowConstellationLines(it) }, testTag = "setting_sky_con_lines_switch")
        SwitchSettingItem(stringResource(R.string.sky_layer_constellation_labels), icon = Icons.Outlined.NightsStay, checked = settings.skyShowConstellationLabels, onCheckedChange = { pulseIfEnabled(); onSetSkyShowConstellationLabels(it) }, testTag = "setting_sky_con_labels_switch")
        SwitchSettingItem(stringResource(R.string.sky_layer_star_labels), icon = Icons.Outlined.NightsStay, checked = settings.skyShowStarLabels, onCheckedChange = { pulseIfEnabled(); onSetSkyShowStarLabels(it) }, testTag = "setting_sky_star_labels_switch")
        SwitchSettingItem(stringResource(R.string.sky_layer_planets), icon = Icons.Outlined.NightsStay, checked = settings.skyShowPlanets, onCheckedChange = { pulseIfEnabled(); onSetSkyShowPlanets(it) }, testTag = "setting_sky_planets_switch")
        SwitchSettingItem(stringResource(R.string.sky_layer_sun_moon), icon = Icons.Outlined.WbSunny, checked = settings.skyShowSunMoon, onCheckedChange = { pulseIfEnabled(); onSetSkyShowSunMoon(it) }, testTag = "setting_sky_sun_moon_switch")
        SwitchSettingItem(stringResource(R.string.sky_layer_dsos), icon = Icons.Outlined.NightsStay, checked = settings.skyShowDsos, onCheckedChange = { pulseIfEnabled(); onSetSkyShowDsos(it) }, testTag = "setting_sky_dsos_switch")
        SwitchSettingItem(stringResource(R.string.sky_layer_meteors), icon = Icons.Outlined.NightsStay, checked = settings.skyShowMeteorShowers, onCheckedChange = { pulseIfEnabled(); onSetSkyShowMeteorShowers(it) }, testTag = "setting_sky_meteors_switch")
        SwitchSettingItem(stringResource(R.string.sky_layer_milky_way), icon = Icons.Outlined.NightsStay, checked = settings.skyShowMilkyWay, onCheckedChange = { pulseIfEnabled(); onSetSkyShowMilkyWay(it) }, testTag = "setting_sky_milky_way_switch")
        SwitchSettingItem(stringResource(R.string.sky_layer_horizon), icon = Icons.Outlined.Explore, checked = settings.skyShowHorizon, onCheckedChange = { pulseIfEnabled(); onSetSkyShowHorizon(it) }, testTag = "setting_sky_horizon_switch")
        SwitchSettingItem(stringResource(R.string.sky_layer_ecliptic), icon = Icons.Outlined.Explore, checked = settings.skyShowEcliptic, onCheckedChange = { pulseIfEnabled(); onSetSkyShowEcliptic(it) }, testTag = "setting_sky_ecliptic_switch")
        SwitchSettingItem(stringResource(R.string.sky_layer_equator), icon = Icons.Outlined.Explore, checked = settings.skyShowEquator, onCheckedChange = { pulseIfEnabled(); onSetSkyShowEquator(it) }, testTag = "setting_sky_equator_switch")
        SwitchSettingItem(stringResource(R.string.sky_layer_radec_grid), icon = Icons.Outlined.Tune, checked = settings.skyShowRaDecGrid, onCheckedChange = { pulseIfEnabled(); onSetSkyShowRaDecGrid(it) }, testTag = "setting_sky_radec_grid_switch")
        SwitchSettingItem(stringResource(R.string.sky_layer_altaz_grid), icon = Icons.Outlined.Tune, checked = settings.skyShowAltAzGrid, onCheckedChange = { pulseIfEnabled(); onSetSkyShowAltAzGrid(it) }, testTag = "setting_sky_altaz_grid_switch")
    }
}

@Composable
internal fun PlannerSettingsSection(
    settings: AppSettings,
    isDarkTheme: Boolean,
    pulseIfEnabled: () -> Unit,
    onSetPlannerDefaultToleranceDeg: (Float) -> Unit,
    onSetPlannerDefaultObserverHeightMeters: (Float) -> Unit,
    onSetPlannerRefractionEnabled: (Boolean) -> Unit,
    onSetPlannerDefaultDateRangeDays: (Int) -> Unit,
    onSelectTimeFormat: (TimeFormat) -> Unit,
) {
    SettingsSectionCard(title = stringResource(R.string.settings_section_planner), isDarkTheme = isDarkTheme) {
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
                    SettingIconBadge(icon = Icons.Outlined.CenterFocusStrong)
                    Text(
                        text = stringResource(R.string.settings_planner_tolerance_title),
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
                Text(
                    text = stringResource(R.string.settings_planner_tolerance_value, settings.plannerDefaultToleranceDeg),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
            Slider(
                value = settings.plannerDefaultToleranceDeg.coerceIn(0.25f, 3.0f),
                onValueChange = { raw -> onSetPlannerDefaultToleranceDeg((raw * 4f).roundToInt() / 4f) },
                valueRange = 0.25f..3.0f,
                modifier = Modifier.fillMaxWidth().testTag("setting_planner_tolerance_slider"),
            )
        }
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
                    SettingIconBadge(icon = Icons.Outlined.Height)
                    Text(
                        text = stringResource(R.string.settings_planner_obs_height_title),
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
                Text(
                    text = stringResource(
                        R.string.settings_planner_obs_height_value,
                        settings.plannerDefaultObserverHeightMeters,
                    ),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
            Slider(
                value = settings.plannerDefaultObserverHeightMeters.coerceIn(0.5f, 5.0f),
                onValueChange = { raw -> onSetPlannerDefaultObserverHeightMeters((raw * 10f).roundToInt() / 10f) },
                valueRange = 0.5f..5.0f,
                modifier = Modifier.fillMaxWidth().testTag("setting_planner_obs_height_slider"),
            )
        }
        SectionDivider()

        SwitchSettingItem(
            headline = stringResource(R.string.settings_planner_refraction_title),
            supporting = stringResource(R.string.settings_planner_refraction_subtitle),
            icon = Icons.Outlined.WbSunny,
            checked = settings.plannerRefractionEnabled,
            onCheckedChange = { enabled -> pulseIfEnabled(); onSetPlannerRefractionEnabled(enabled) },
            testTag = "setting_planner_refraction_switch",
        )
        SectionDivider()

        SegmentedSettingItem(
            headline = stringResource(R.string.settings_planner_date_range_title),
            icon = Icons.Outlined.Schedule,
            options = listOf(
                30 to stringResource(R.string.planner_range_30d),
                90 to stringResource(R.string.planner_range_90d),
                365 to stringResource(R.string.planner_range_365d),
                730 to stringResource(R.string.planner_range_730d),
            ),
            selected = settings.plannerDefaultDateRangeDays,
            onSelect = { days ->
                if (days != settings.plannerDefaultDateRangeDays) {
                    pulseIfEnabled()
                    onSetPlannerDefaultDateRangeDays(days)
                }
            },
            testTagPrefix = "setting_planner_date_range",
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
            onSelect = { fmt ->
                if (fmt != settings.timeFormat) {
                    pulseIfEnabled()
                    onSelectTimeFormat(fmt)
                }
            },
            testTagPrefix = "setting_planner_time_format",
        )
    }
}

@Composable
internal fun AboutSettingsSection(
    isDarkTheme: Boolean,
    onRequestResetDefaults: () -> Unit,
    onOpenAboutScreen: () -> Unit = {},
    onOpenAboutAccuracy: () -> Unit = {},
    onOpenSelfCheck: () -> Unit = {},
    onOpenDiagnostics: () -> Unit = {},
) {
    var versionTapCount by remember { mutableIntStateOf(0) }
    SettingsSectionCard(title = stringResource(R.string.settings_section_about), isDarkTheme = isDarkTheme) {
        ListItem(
            headlineContent = { Text(stringResource(R.string.app_name), fontWeight = FontWeight.SemiBold) },
            supportingContent = { Text(stringResource(R.string.settings_about_version_format, BuildConfig.VERSION_NAME)) },
            leadingContent = {
                Surface(
                    modifier = Modifier.size(40.dp),
                    shape = RoundedCornerShape(12.dp),
                    color = colorResource(R.color.ic_launcher_background_color),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                ) {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center,
                    ) {
                        Image(
                            painter = painterResource(R.drawable.ic_compass_needle),
                            contentDescription = stringResource(R.string.app_name),
                            modifier = Modifier.size(34.dp),
                        )
                    }
                }
            },
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .clickable {
                    val next = versionTapCount + 1
                    if (next >= 7) {
                        versionTapCount = 0
                        onOpenDiagnostics()
                    } else {
                        versionTapCount = next
                    }
                }
                .testTag("settings_about_version_unlock_tap"),
            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        )
        SectionDivider()
        ClickableSettingItem(
            headline = stringResource(R.string.settings_open_about_screen_title),
            supporting = stringResource(R.string.settings_open_about_screen_subtitle),
            icon = Icons.Outlined.Info,
            onClick = onOpenAboutScreen,
            testTag = "setting_open_about_screen_item",
        )
        SectionDivider()
        ListItem(
            headlineContent = { Text(stringResource(R.string.settings_about_privacy_title), fontWeight = FontWeight.Medium) },
            supportingContent = { Text(stringResource(R.string.settings_about_privacy_subtitle)) },
            leadingContent = { SettingIconBadge(icon = Icons.Outlined.Lock) },
            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        )
        SectionDivider()
        ListItem(
            headlineContent = { Text(stringResource(R.string.settings_about_sky_catalog_title), fontWeight = FontWeight.Medium) },
            supportingContent = { Text(stringResource(R.string.settings_about_sky_catalog_subtitle)) },
            leadingContent = { SettingIconBadge(icon = Icons.Outlined.NightsStay) },
            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        )
        SectionDivider()
        ClickableSettingItem(
            headline = stringResource(R.string.settings_about_accuracy_title),
            supporting = stringResource(R.string.settings_about_accuracy_subtitle),
            icon = Icons.Outlined.Info,
            onClick = onOpenAboutAccuracy,
            testTag = "setting_about_accuracy_item",
        )
        SectionDivider()
        ClickableSettingItem(
            headline = stringResource(R.string.settings_self_check_title),
            supporting = stringResource(R.string.settings_self_check_subtitle),
            icon = Icons.Outlined.FactCheck,
            onClick = onOpenSelfCheck,
            testTag = "setting_self_check_item",
        )
        SectionDivider()
        ClickableSettingItem(
            headline = stringResource(R.string.settings_reset_title),
            supporting = stringResource(R.string.settings_reset_subtitle),
            icon = Icons.Outlined.RestartAlt,
            onClick = onRequestResetDefaults,
            testTag = "setting_reset_defaults_item",
            destructive = true,
        )
    }
}
