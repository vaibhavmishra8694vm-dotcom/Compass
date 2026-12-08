package com.compass.app.ui.settings

import android.content.Context
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.compass.app.R
import com.compass.app.data.AppLockTimeout
import com.compass.app.data.AppSettings
import com.compass.app.data.CoordinatePrecision
import com.compass.app.data.HeadingSmoothing
import com.compass.app.data.ScreenshotProtection
import com.compass.app.data.ThemePreference
import com.compass.app.data.VerticalMode
import com.compass.app.ui.common.DestructiveConfirmationDialog
import com.compass.app.ui.common.NoScreenLockDialog
import com.compass.app.ui.common.openSystemSecuritySettings
import com.compass.app.utils.BacktrackAutoStop
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

internal enum class ActiveChoiceSheet {
    THEME,
    SMOOTHING,
    VERTICAL_MODE,
    TRIP_ACCURACY,
    BACKTRACK_SPACING,
    BACKTRACK_ACCURACY,
    BACKTRACK_AUTO_STOP,
    METAL_GRAPH_WINDOW,
    VIBRATION_GRAPH_WINDOW,
    APP_LOCK_TIMEOUT,
    SCREENSHOT_PROTECTION,
    SHARED_PRECISION,
}

@Composable
internal fun SettingsSheetsAndDialogsHost(
    settings: AppSettings,
    context: Context,
    activeSheet: ActiveChoiceSheet?,
    showNoScreenLockDialog: Boolean,
    showResetConfirmation: Boolean,
    showDeleteAllPlacesDialog: Boolean,
    showDeleteAllBacktrackDialog: Boolean,
    showEraseAllDataDialog: Boolean,
    snackbarHostState: SnackbarHostState,
    coroutineScope: CoroutineScope,
    pulseIfEnabled: () -> Unit,
    onDismissSheet: () -> Unit,
    onSelectTheme: (ThemePreference) -> Unit,
    onSelectSmoothing: (HeadingSmoothing) -> Unit,
    onSelectVerticalMode: (VerticalMode) -> Unit,
    onSetTripMaxAccuracyMeters: (Float) -> Unit,
    onSetBacktrackSpacingMeters: (Float) -> Unit,
    onSetBacktrackMinAccuracyMeters: (Float) -> Unit,
    onSetBacktrackAutoStop: (BacktrackAutoStop) -> Unit,
    onSetMetalDetectorGraphWindowSeconds: (Int) -> Unit,
    onSetVibrationGraphWindowSeconds: (Int) -> Unit,
    onSetAppLockTimeout: (AppLockTimeout) -> Unit,
    onSetScreenshotProtection: (ScreenshotProtection) -> Unit,
    onSetSharedCoordinatePrecision: (CoordinatePrecision) -> Unit,
    onDismissNoScreenLock: () -> Unit,
    onResetToDefaults: () -> Unit,
    onDismissResetConfirmation: () -> Unit,
    onDeleteAllSavedPlaces: () -> Unit,
    onDismissDeleteAllPlaces: () -> Unit,
    onDeleteAllBacktrackPaths: () -> Unit,
    onDismissDeleteAllBacktrack: () -> Unit,
    onEraseAllAppData: () -> Unit,
    onDismissEraseAllData: () -> Unit,
    onNavigateBack: () -> Unit,
) {
    val deletedPlacesMessage = stringResource(R.string.settings_delete_all_places_done)
    val deletedBacktrackMessage = stringResource(R.string.settings_delete_all_backtrack_done)

    when (activeSheet) {
        ActiveChoiceSheet.THEME -> RadioSelectionBottomSheet(
            title = stringResource(R.string.settings_theme_title),
            options = listOf(
                ThemePreference.SYSTEM to stringResource(R.string.theme_system),
                ThemePreference.LIGHT to stringResource(R.string.theme_light),
                ThemePreference.DARK to stringResource(R.string.theme_dark),
            ),
            selected = settings.theme,
            onSelect = { pulseIfEnabled(); onSelectTheme(it); onDismissSheet() },
            onDismiss = onDismissSheet,
        )

        ActiveChoiceSheet.SMOOTHING -> RadioSelectionBottomSheet(
            title = stringResource(R.string.settings_heading_smoothing_title),
            options = listOf(
                HeadingSmoothing.LOW to stringResource(R.string.smoothing_low),
                HeadingSmoothing.MEDIUM to stringResource(R.string.smoothing_medium),
                HeadingSmoothing.HIGH to stringResource(R.string.smoothing_high),
            ),
            selected = settings.headingSmoothing,
            onSelect = { pulseIfEnabled(); onSelectSmoothing(it); onDismissSheet() },
            onDismiss = onDismissSheet,
        )

        ActiveChoiceSheet.VERTICAL_MODE -> RadioSelectionBottomSheet(
            title = stringResource(R.string.settings_vertical_mode_title),
            options = listOf(
                VerticalMode.AUTO to stringResource(R.string.vertical_mode_auto),
                VerticalMode.ALWAYS_FLAT to stringResource(R.string.vertical_mode_always_flat),
                VerticalMode.ALWAYS_VERTICAL to stringResource(R.string.vertical_mode_always_vertical),
            ),
            selected = settings.verticalMode,
            onSelect = { pulseIfEnabled(); onSelectVerticalMode(it); onDismissSheet() },
            onDismiss = onDismissSheet,
        )

        ActiveChoiceSheet.TRIP_ACCURACY -> RadioSelectionBottomSheet(
            title = stringResource(R.string.settings_trip_accuracy_title),
            options = listOf(
                15f to stringResource(R.string.settings_trip_accuracy_15m),
                25f to stringResource(R.string.settings_trip_accuracy_25m),
                40f to stringResource(R.string.settings_trip_accuracy_40m),
            ),
            selected = settings.tripMaxAccuracyMeters,
            onSelect = { pulseIfEnabled(); onSetTripMaxAccuracyMeters(it); onDismissSheet() },
            onDismiss = onDismissSheet,
        )

        ActiveChoiceSheet.BACKTRACK_SPACING -> RadioSelectionBottomSheet(
            title = stringResource(R.string.settings_backtrack_spacing_title),
            options = listOf(
                15f to stringResource(R.string.settings_backtrack_spacing_15m),
                25f to stringResource(R.string.settings_backtrack_spacing_25m),
                40f to stringResource(R.string.settings_backtrack_spacing_40m),
            ),
            selected = settings.backtrackSpacingMeters,
            onSelect = { pulseIfEnabled(); onSetBacktrackSpacingMeters(it); onDismissSheet() },
            onDismiss = onDismissSheet,
        )

        ActiveChoiceSheet.BACKTRACK_ACCURACY -> RadioSelectionBottomSheet(
            title = stringResource(R.string.settings_backtrack_accuracy_title),
            options = listOf(
                20f to stringResource(R.string.settings_backtrack_accuracy_20m),
                30f to stringResource(R.string.settings_backtrack_accuracy_30m),
                50f to stringResource(R.string.settings_backtrack_accuracy_50m),
            ),
            selected = settings.backtrackMinAccuracyMeters,
            onSelect = { pulseIfEnabled(); onSetBacktrackMinAccuracyMeters(it); onDismissSheet() },
            onDismiss = onDismissSheet,
        )

        ActiveChoiceSheet.BACKTRACK_AUTO_STOP -> RadioSelectionBottomSheet(
            title = stringResource(R.string.settings_backtrack_auto_stop_title),
            options = listOf(
                BacktrackAutoStop.NEVER to stringResource(R.string.backtrack_auto_stop_never),
                BacktrackAutoStop.HOURS_4 to stringResource(R.string.backtrack_auto_stop_4h),
                BacktrackAutoStop.HOURS_12 to stringResource(R.string.backtrack_auto_stop_12h),
            ),
            selected = settings.backtrackAutoStop,
            onSelect = { pulseIfEnabled(); onSetBacktrackAutoStop(it); onDismissSheet() },
            onDismiss = onDismissSheet,
        )

        ActiveChoiceSheet.METAL_GRAPH_WINDOW -> RadioSelectionBottomSheet(
            title = stringResource(R.string.settings_metal_graph_window_title),
            options = listOf(
                10 to stringResource(R.string.settings_metal_graph_10s),
                15 to stringResource(R.string.settings_metal_graph_15s),
                30 to stringResource(R.string.settings_metal_graph_30s),
            ),
            selected = settings.metalDetectorGraphWindowSeconds,
            onSelect = { pulseIfEnabled(); onSetMetalDetectorGraphWindowSeconds(it); onDismissSheet() },
            onDismiss = onDismissSheet,
        )

        ActiveChoiceSheet.VIBRATION_GRAPH_WINDOW -> RadioSelectionBottomSheet(
            title = stringResource(R.string.settings_vibration_graph_window_title),
            options = listOf(
                10 to stringResource(R.string.settings_vibration_graph_10s),
                30 to stringResource(R.string.settings_vibration_graph_30s),
                60 to stringResource(R.string.settings_vibration_graph_60s),
            ),
            selected = settings.vibrationGraphWindowSeconds,
            onSelect = { pulseIfEnabled(); onSetVibrationGraphWindowSeconds(it); onDismissSheet() },
            onDismiss = onDismissSheet,
        )

        ActiveChoiceSheet.APP_LOCK_TIMEOUT -> RadioSelectionBottomSheet(
            title = stringResource(R.string.settings_app_lock_timeout_title),
            options = listOf(
                AppLockTimeout.IMMEDIATELY to stringResource(R.string.app_lock_timeout_immediately),
                AppLockTimeout.SECONDS_30 to stringResource(R.string.app_lock_timeout_30s),
                AppLockTimeout.MINUTE_1 to stringResource(R.string.app_lock_timeout_1m),
                AppLockTimeout.MINUTES_5 to stringResource(R.string.app_lock_timeout_5m),
            ),
            selected = settings.appLockTimeout,
            onSelect = { pulseIfEnabled(); onSetAppLockTimeout(it); onDismissSheet() },
            onDismiss = onDismissSheet,
        )

        ActiveChoiceSheet.SCREENSHOT_PROTECTION -> RadioSelectionBottomSheet(
            title = stringResource(R.string.settings_screenshot_protection_title),
            description = stringResource(R.string.settings_screenshot_protection_description),
            options = listOf(
                ScreenshotProtection.OFF to stringResource(R.string.screenshot_protection_off),
                ScreenshotProtection.SENSITIVE_ONLY to stringResource(R.string.screenshot_protection_sensitive),
                ScreenshotProtection.ENTIRE_APP to stringResource(R.string.screenshot_protection_entire_app),
            ),
            selected = settings.screenshotProtection,
            onSelect = { pulseIfEnabled(); onSetScreenshotProtection(it); onDismissSheet() },
            onDismiss = onDismissSheet,
        )

        ActiveChoiceSheet.SHARED_PRECISION -> RadioSelectionBottomSheet(
            title = stringResource(R.string.settings_shared_precision_title),
            options = listOf(
                CoordinatePrecision.EXACT to stringResource(R.string.precision_exact),
                CoordinatePrecision.APPROX_11M to stringResource(R.string.precision_11m),
                CoordinatePrecision.APPROX_110M to stringResource(R.string.precision_110m),
                CoordinatePrecision.APPROX_1KM to stringResource(R.string.precision_1km),
            ),
            selected = settings.sharedCoordinatePrecision,
            onSelect = { pulseIfEnabled(); onSetSharedCoordinatePrecision(it); onDismissSheet() },
            onDismiss = onDismissSheet,
        )

        null -> Unit
    }

    if (showNoScreenLockDialog) {
        NoScreenLockDialog(
            onOpenSecuritySettings = { onDismissNoScreenLock(); openSystemSecuritySettings(context) },
            onDismiss = onDismissNoScreenLock,
        )
    }

    if (showResetConfirmation) {
        ResetSettingsBottomSheet(
            onConfirmReset = { pulseIfEnabled(); onResetToDefaults(); onDismissResetConfirmation() },
            onDismiss = onDismissResetConfirmation,
        )
    }

    if (showDeleteAllPlacesDialog) {
        DestructiveConfirmationDialog(
            title = stringResource(R.string.settings_delete_all_places_dialog_title),
            message = stringResource(R.string.settings_delete_all_places_dialog_message),
            confirmLabel = stringResource(R.string.settings_delete_all_places_confirm),
            confirmTag = "confirm_delete_all_places_button",
            onConfirm = {
                pulseIfEnabled()
                onDeleteAllSavedPlaces()
                onDismissDeleteAllPlaces()
                coroutineScope.launch { snackbarHostState.showSnackbar(deletedPlacesMessage) }
            },
            onDismiss = onDismissDeleteAllPlaces,
        )
    }

    if (showDeleteAllBacktrackDialog) {
        DestructiveConfirmationDialog(
            title = stringResource(R.string.backtrack_delete_all_dialog_title),
            message = stringResource(R.string.backtrack_delete_all_dialog_message),
            confirmLabel = stringResource(R.string.backtrack_delete_all_button),
            confirmTag = "confirm_delete_all_backtrack_button",
            onConfirm = {
                pulseIfEnabled()
                onDeleteAllBacktrackPaths()
                onDismissDeleteAllBacktrack()
                coroutineScope.launch { snackbarHostState.showSnackbar(deletedBacktrackMessage) }
            },
            onDismiss = onDismissDeleteAllBacktrack,
        )
    }

    if (showEraseAllDataDialog) {
        DestructiveConfirmationDialog(
            title = stringResource(R.string.settings_erase_all_data_dialog_title),
            message = stringResource(R.string.settings_erase_all_data_dialog_message),
            confirmLabel = stringResource(R.string.settings_erase_all_data_confirm),
            confirmTag = "confirm_erase_all_data_button",
            onConfirm = {
                pulseIfEnabled()
                onDismissEraseAllData()
                onEraseAllAppData()
                onNavigateBack()
            },
            onDismiss = onDismissEraseAllData,
        )
    }
}
