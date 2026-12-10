package com.compass.app.ui.settings

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CloudSync
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.FactCheck
import androidx.compose.material.icons.outlined.Map
import androidx.compose.material.icons.outlined.MyLocation
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.compass.app.R
import com.compass.app.data.AppSettings
import com.compass.app.data.MapProviderPreference
import com.compass.app.data.OnlineLocationPrecision

@Composable
internal fun OnlineFeaturesSettingsSection(
    settings: AppSettings,
    isDarkTheme: Boolean,
    pulseIfEnabled: () -> Unit,
    onRequestToggleOnlineMaster: (Boolean) -> Unit,
    onSelectOnlineLocationPrecision: (OnlineLocationPrecision) -> Unit,
    onSelectMapProvider: (MapProviderPreference) -> Unit,
    onOpenDataVerification: () -> Unit,
    onClearOnlineResults: () -> Unit,
) {
    SettingsSectionCard(
        title = stringResource(R.string.settings_section_online),
        isDarkTheme = isDarkTheme,
    ) {
        SwitchSettingItem(
            headline = stringResource(R.string.settings_online_master_title),
            supporting = stringResource(R.string.settings_online_master_subtitle),
            icon = Icons.Outlined.CloudSync,
            checked = settings.onlineFeaturesEnabled,
            onCheckedChange = { enabled ->
                pulseIfEnabled()
                onRequestToggleOnlineMaster(enabled)
            },
            testTag = "settings_online_master_switch",
        )
        SectionDivider()
        SegmentedSettingItem(
            headline = stringResource(R.string.settings_online_precision_title),
            icon = Icons.Outlined.MyLocation,
            options = listOf(
                OnlineLocationPrecision.APPROX_1KM to stringResource(R.string.settings_online_precision_approx),
                OnlineLocationPrecision.FINE_100M to stringResource(R.string.settings_online_precision_fine),
            ),
            selected = settings.onlineLocationPrecision,
            onSelect = {
                pulseIfEnabled()
                onSelectOnlineLocationPrecision(it)
            },
            testTagPrefix = "settings_online_precision",
        )
        SectionDivider()
        SegmentedSettingItem(
            headline = stringResource(R.string.settings_map_provider_title),
            icon = Icons.Outlined.Map,
            options = listOf(
                MapProviderPreference.AUTO to stringResource(R.string.settings_map_provider_auto),
                MapProviderPreference.GOOGLE to stringResource(R.string.settings_map_provider_google),
                MapProviderPreference.OPENSTREETMAP to stringResource(R.string.settings_map_provider_osm),
            ),
            selected = settings.mapProviderPreference,
            onSelect = {
                pulseIfEnabled()
                onSelectMapProvider(it)
            },
            testTagPrefix = "settings_map_provider",
        )
        SectionDivider()
        ClickableSettingItem(
            headline = stringResource(R.string.settings_data_verification_title),
            supporting = stringResource(R.string.settings_data_verification_subtitle),
            icon = Icons.Outlined.FactCheck,
            onClick = {
                pulseIfEnabled()
                onOpenDataVerification()
            },
            testTag = "settings_open_data_verification",
            highlighted = settings.onlineFeaturesEnabled,
        )
        SectionDivider()
        ClickableSettingItem(
            headline = stringResource(R.string.settings_online_clear_results_title),
            supporting = stringResource(R.string.settings_online_clear_results_subtitle),
            icon = Icons.Outlined.DeleteOutline,
            onClick = {
                pulseIfEnabled()
                onClearOnlineResults()
            },
            testTag = "settings_clear_online_results",
        )
    }
}
