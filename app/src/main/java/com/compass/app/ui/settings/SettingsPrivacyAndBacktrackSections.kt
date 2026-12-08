package com.compass.app.ui.settings

import android.content.Context
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DeleteForever
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.PrivacyTip
import androidx.compose.material.icons.outlined.Route
import androidx.compose.material.icons.outlined.ScreenLockPortrait
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material.icons.outlined.Straighten
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.Vibration
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.compass.app.R
import com.compass.app.data.AppLockScope
import com.compass.app.data.AppLockTimeout
import com.compass.app.data.AppSettings
import com.compass.app.data.CoordinatePrecision
import com.compass.app.data.ScreenshotProtection
import com.compass.app.ui.common.canAuthenticateAppLock
import com.compass.app.utils.BacktrackAutoStop
import com.compass.app.utils.BacktrackReturnMode
import kotlin.math.roundToInt

@Composable
internal fun PrivacySettingsSection(
    settings: AppSettings,
    isDarkTheme: Boolean,
    context: Context,
    pulseIfEnabled: () -> Unit,
    authenticateThen: (String, () -> Unit) -> Unit,
    onOpenChoiceSheet: (ActiveChoiceSheet) -> Unit,
    onShowNoScreenLockDialog: () -> Unit,
    onSetAppLockEnabled: (Boolean) -> Unit,
    onSetAppLockScope: (AppLockScope) -> Unit,
    onSetPrivacyModeEnabled: (Boolean) -> Unit,
    onSetShowShareLocationNotice: (Boolean) -> Unit,
    onRequestDeleteAllPlaces: () -> Unit,
    onRequestEraseAllData: () -> Unit,
) {
    val authEnableSubtitle = stringResource(R.string.app_lock_confirm_enable_subtitle)
    val authDisableSubtitle = stringResource(R.string.app_lock_confirm_disable_subtitle)
    val authDeletePlacesSubtitle = stringResource(R.string.app_lock_confirm_delete_places_subtitle)
    val authEraseDataSubtitle = stringResource(R.string.app_lock_confirm_erase_data_subtitle)

    SettingsSectionCard(title = stringResource(R.string.settings_section_privacy), isDarkTheme = isDarkTheme) {
        SwitchSettingItem(
            headline = stringResource(R.string.settings_app_lock_title),
            supporting = stringResource(R.string.settings_app_lock_subtitle),
            icon = Icons.Outlined.Lock,
            checked = settings.appLockEnabled,
            onCheckedChange = { wantEnabled ->
                if (wantEnabled) {
                    if (!canAuthenticateAppLock(context)) {
                        onShowNoScreenLockDialog()
                    } else {
                        authenticateThen(authEnableSubtitle) {
                            pulseIfEnabled()
                            onSetAppLockEnabled(true)
                        }
                    }
                } else if (!canAuthenticateAppLock(context)) {
                    pulseIfEnabled()
                    onSetAppLockEnabled(false)
                } else {
                    authenticateThen(authDisableSubtitle) {
                        pulseIfEnabled()
                        onSetAppLockEnabled(false)
                    }
                }
            },
            testTag = "setting_app_lock_switch",
        )

        SectionDivider()

        val timeoutLabel = when (settings.appLockTimeout) {
            AppLockTimeout.IMMEDIATELY -> stringResource(R.string.app_lock_timeout_immediately)
            AppLockTimeout.SECONDS_30 -> stringResource(R.string.app_lock_timeout_30s)
            AppLockTimeout.MINUTE_1 -> stringResource(R.string.app_lock_timeout_1m)
            AppLockTimeout.MINUTES_5 -> stringResource(R.string.app_lock_timeout_5m)
        }
        ClickableSettingItem(
            headline = stringResource(R.string.settings_app_lock_timeout_title),
            supporting = timeoutLabel,
            icon = Icons.Outlined.Timer,
            onClick = { onOpenChoiceSheet(ActiveChoiceSheet.APP_LOCK_TIMEOUT) },
            testTag = "setting_app_lock_timeout_item",
        )

        SectionDivider()

        SegmentedSettingItem(
            headline = stringResource(R.string.settings_app_lock_scope_title),
            icon = Icons.Outlined.Security,
            options = listOf(
                AppLockScope.ENTIRE_APP to stringResource(R.string.app_lock_scope_entire_app),
                AppLockScope.PLACES_AND_SHARING to stringResource(R.string.app_lock_scope_places_sharing),
            ),
            selected = settings.appLockScope,
            onSelect = { scope ->
                if (scope != settings.appLockScope) {
                    pulseIfEnabled()
                    onSetAppLockScope(scope)
                }
            },
            testTagPrefix = "setting_app_lock_scope",
        )

        SectionDivider()

        val protectionLabel = when (settings.screenshotProtection) {
            ScreenshotProtection.OFF -> stringResource(R.string.screenshot_protection_off)
            ScreenshotProtection.SENSITIVE_ONLY -> stringResource(R.string.screenshot_protection_sensitive)
            ScreenshotProtection.ENTIRE_APP -> stringResource(R.string.screenshot_protection_entire_app)
        }
        ClickableSettingItem(
            headline = stringResource(R.string.settings_screenshot_protection_title),
            supporting = "$protectionLabel • ${stringResource(R.string.settings_screenshot_protection_description)}",
            icon = Icons.Outlined.VisibilityOff,
            onClick = { onOpenChoiceSheet(ActiveChoiceSheet.SCREENSHOT_PROTECTION) },
            testTag = "setting_screenshot_protection_item",
            highlighted = settings.screenshotProtection != ScreenshotProtection.OFF,
        )

        SectionDivider()

        SwitchSettingItem(
            headline = stringResource(R.string.settings_privacy_mode_title),
            supporting = stringResource(R.string.settings_privacy_mode_subtitle),
            icon = Icons.Outlined.PrivacyTip,
            checked = settings.privacyModeEnabled,
            onCheckedChange = { enabled -> pulseIfEnabled(); onSetPrivacyModeEnabled(enabled) },
            testTag = "setting_privacy_mode_switch",
        )

        SectionDivider()

        val precisionLabel = when (settings.sharedCoordinatePrecision) {
            CoordinatePrecision.EXACT -> stringResource(R.string.precision_exact)
            CoordinatePrecision.APPROX_11M -> stringResource(R.string.precision_11m)
            CoordinatePrecision.APPROX_110M -> stringResource(R.string.precision_110m)
            CoordinatePrecision.APPROX_1KM -> stringResource(R.string.precision_1km)
        }
        ClickableSettingItem(
            headline = stringResource(R.string.settings_shared_precision_title),
            supporting = precisionLabel,
            icon = Icons.Outlined.LocationOn,
            onClick = { onOpenChoiceSheet(ActiveChoiceSheet.SHARED_PRECISION) },
            testTag = "setting_shared_precision_item",
        )

        SectionDivider()

        SwitchSettingItem(
            headline = stringResource(R.string.settings_share_notice_title),
            supporting = stringResource(R.string.settings_share_notice_subtitle),
            icon = Icons.Outlined.PrivacyTip,
            checked = settings.showShareLocationNotice,
            onCheckedChange = { enabled -> pulseIfEnabled(); onSetShowShareLocationNotice(enabled) },
            testTag = "setting_share_notice_switch",
        )

        SectionDivider()

        ClickableSettingItem(
            headline = stringResource(R.string.settings_delete_all_places_title),
            supporting = stringResource(R.string.settings_delete_all_places_subtitle),
            icon = Icons.Outlined.DeleteSweep,
            onClick = {
                if (settings.appLockEnabled && canAuthenticateAppLock(context)) {
                    authenticateThen(authDeletePlacesSubtitle, onRequestDeleteAllPlaces)
                } else {
                    onRequestDeleteAllPlaces()
                }
            },
            testTag = "setting_delete_all_places_item",
            destructive = true,
        )

        SectionDivider()

        ClickableSettingItem(
            headline = stringResource(R.string.settings_erase_all_data_title),
            supporting = stringResource(R.string.settings_erase_all_data_subtitle),
            icon = Icons.Outlined.DeleteForever,
            onClick = {
                if (settings.appLockEnabled && canAuthenticateAppLock(context)) {
                    authenticateThen(authEraseDataSubtitle, onRequestEraseAllData)
                } else {
                    onRequestEraseAllData()
                }
            },
            testTag = "setting_erase_all_data_item",
            destructive = true,
        )
    }
}

@Composable
internal fun TripSettingsSection(
    settings: AppSettings,
    isDarkTheme: Boolean,
    pulseIfEnabled: () -> Unit,
    onOpenChoiceSheet: (ActiveChoiceSheet) -> Unit,
    onSetKeepScreenOnDuringTrip: (Boolean) -> Unit,
) {
    SettingsSectionCard(title = stringResource(R.string.settings_section_trip), isDarkTheme = isDarkTheme) {
        ClickableSettingItem(
            headline = stringResource(R.string.settings_trip_accuracy_title),
            supporting = stringResource(R.string.settings_trip_accuracy_value, settings.tripMaxAccuracyMeters.roundToInt()),
            icon = Icons.Outlined.Tune,
            onClick = { onOpenChoiceSheet(ActiveChoiceSheet.TRIP_ACCURACY) },
            testTag = "setting_trip_accuracy_item",
        )
        SectionDivider()
        SwitchSettingItem(
            headline = stringResource(R.string.settings_keep_screen_on_trip_title),
            supporting = stringResource(R.string.settings_keep_screen_on_trip_subtitle),
            icon = Icons.Outlined.ScreenLockPortrait,
            checked = settings.keepScreenOnDuringTrip,
            onCheckedChange = { enabled -> pulseIfEnabled(); onSetKeepScreenOnDuringTrip(enabled) },
            testTag = "setting_keep_screen_on_trip_switch",
        )
    }
}

@Composable
internal fun BacktrackSettingsSection(
    settings: AppSettings,
    isDarkTheme: Boolean,
    context: Context,
    pulseIfEnabled: () -> Unit,
    authenticateThen: (String, () -> Unit) -> Unit,
    onOpenChoiceSheet: (ActiveChoiceSheet) -> Unit,
    onSetShowBacktrackCard: (Boolean) -> Unit,
    onSetBacktrackDefaultReturnMode: (BacktrackReturnMode) -> Unit,
    onSetBacktrackWaypointHapticsEnabled: (Boolean) -> Unit,
    onRequestDeleteAllBacktrack: () -> Unit,
) {
    val authDeleteBacktrackSubtitle = stringResource(R.string.app_lock_confirm_delete_backtrack_subtitle)

    SettingsSectionCard(title = stringResource(R.string.settings_section_backtrack), isDarkTheme = isDarkTheme) {
        SwitchSettingItem(
            headline = stringResource(R.string.settings_show_backtrack_card_title),
            supporting = stringResource(R.string.settings_show_backtrack_card_subtitle),
            icon = Icons.Outlined.Route,
            checked = settings.showBacktrackCard,
            onCheckedChange = { visible -> pulseIfEnabled(); onSetShowBacktrackCard(visible) },
            testTag = "setting_show_backtrack_card_switch",
        )
        SectionDivider()
        ClickableSettingItem(
            headline = stringResource(R.string.settings_backtrack_spacing_title),
            supporting = stringResource(R.string.settings_backtrack_spacing_format, settings.backtrackSpacingMeters.roundToInt()),
            icon = Icons.Outlined.Straighten,
            onClick = { onOpenChoiceSheet(ActiveChoiceSheet.BACKTRACK_SPACING) },
            testTag = "setting_backtrack_spacing_item",
        )
        SectionDivider()
        ClickableSettingItem(
            headline = stringResource(R.string.settings_backtrack_accuracy_title),
            supporting = stringResource(R.string.settings_backtrack_accuracy_format, settings.backtrackMinAccuracyMeters.roundToInt()),
            icon = Icons.Outlined.Tune,
            onClick = { onOpenChoiceSheet(ActiveChoiceSheet.BACKTRACK_ACCURACY) },
            testTag = "setting_backtrack_accuracy_item",
        )
        SectionDivider()
        SegmentedSettingItem(
            headline = stringResource(R.string.settings_backtrack_return_mode_title),
            icon = Icons.Outlined.Explore,
            options = listOf(
                BacktrackReturnMode.SAME_PATH to stringResource(R.string.backtrack_mode_same_path),
                BacktrackReturnMode.STRAIGHT_TO_START to stringResource(R.string.backtrack_mode_straight_start),
            ),
            selected = settings.backtrackDefaultReturnMode,
            onSelect = { mode ->
                if (mode != settings.backtrackDefaultReturnMode) {
                    pulseIfEnabled()
                    onSetBacktrackDefaultReturnMode(mode)
                }
            },
            testTagPrefix = "setting_backtrack_return_mode",
        )
        SectionDivider()
        val autoStopLabel = when (settings.backtrackAutoStop) {
            BacktrackAutoStop.NEVER -> stringResource(R.string.backtrack_auto_stop_never)
            BacktrackAutoStop.HOURS_4 -> stringResource(R.string.backtrack_auto_stop_4h)
            BacktrackAutoStop.HOURS_12 -> stringResource(R.string.backtrack_auto_stop_12h)
        }
        ClickableSettingItem(
            headline = stringResource(R.string.settings_backtrack_auto_stop_title),
            supporting = autoStopLabel,
            icon = Icons.Outlined.Timer,
            onClick = { onOpenChoiceSheet(ActiveChoiceSheet.BACKTRACK_AUTO_STOP) },
            testTag = "setting_backtrack_auto_stop_item",
        )
        SectionDivider()
        SwitchSettingItem(
            headline = stringResource(R.string.settings_backtrack_waypoint_haptics_title),
            supporting = stringResource(R.string.settings_backtrack_waypoint_haptics_subtitle),
            icon = Icons.Outlined.Vibration,
            checked = settings.backtrackWaypointHapticsEnabled,
            onCheckedChange = { enabled -> pulseIfEnabled(); onSetBacktrackWaypointHapticsEnabled(enabled) },
            testTag = "setting_backtrack_waypoint_haptics_switch",
        )
        SectionDivider()
        ClickableSettingItem(
            headline = stringResource(R.string.settings_delete_all_backtrack_title),
            supporting = stringResource(R.string.settings_delete_all_backtrack_subtitle),
            icon = Icons.Outlined.DeleteSweep,
            onClick = {
                if (settings.appLockEnabled && canAuthenticateAppLock(context)) {
                    authenticateThen(authDeleteBacktrackSubtitle, onRequestDeleteAllBacktrack)
                } else {
                    onRequestDeleteAllBacktrack()
                }
            },
            testTag = "setting_delete_all_backtrack_item",
            destructive = true,
        )
    }
}
