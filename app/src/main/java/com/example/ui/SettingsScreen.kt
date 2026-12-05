package com.example.ui

import android.os.Build
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.VolumeUp
import androidx.compose.material.icons.outlined.Adjust
import androidx.compose.material.icons.outlined.BrightnessAuto
import androidx.compose.material.icons.outlined.DeleteForever
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Mosque
import androidx.compose.material.icons.outlined.NightsStay
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.PrivacyTip
import androidx.compose.material.icons.outlined.Radar
import androidx.compose.material.icons.outlined.RestartAlt
import androidx.compose.material.icons.outlined.Route
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.ScreenLockPortrait
import androidx.compose.material.icons.outlined.ScreenRotation
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material.icons.outlined.Sensors
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material.icons.outlined.Straighten
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.Vibration
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material.icons.outlined.WbSunny
import androidx.compose.material.icons.outlined.WifiOff
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.BuildConfig
import com.example.R
import com.example.data.AltitudeUnit
import com.example.data.AppLockScope
import com.example.data.AppLockTimeout
import com.example.data.AppSettings
import com.example.data.CoordinateFormat
import com.example.data.CoordinatePrecision
import com.example.data.DistanceUnit
import com.example.data.HapticStrength
import com.example.data.HeadingSmoothing
import com.example.data.InterferenceSensitivity
import com.example.data.NorthMode
import com.example.data.ScreenshotProtection
import com.example.data.SkyLabelDensity
import com.example.data.SkyNamesLanguage
import com.example.data.SkyTimelapseSpeed
import com.example.data.SpeedUnit
import com.example.data.ThemePreference
import com.example.data.TimeFormat
import com.example.data.VerticalMode
import com.example.ui.components.ClickableSettingItem
import com.example.ui.components.DestructiveConfirmationDialog
import com.example.ui.components.NoScreenLockDialog
import com.example.ui.components.RadioSelectionBottomSheet
import com.example.ui.components.ResetSettingsBottomSheet
import com.example.ui.components.SectionDivider
import com.example.ui.components.SegmentedSettingItem
import com.example.ui.components.SettingIconBadge
import com.example.ui.components.SettingsSectionCard
import com.example.ui.components.SwitchSettingItem
import com.example.ui.components.canAuthenticateAppLock
import com.example.ui.components.openSystemSecuritySettings
import com.example.ui.components.promptBiometricUnlock
import com.example.utils.BacktrackAutoStop
import com.example.utils.BacktrackReturnMode
import com.example.utils.MetalAudioStyle
import com.example.utils.MetalDetectorMode
import com.example.utils.MetalDetectorSensitivity
import com.example.utils.VibrationAlertMode
import com.example.utils.VibrationEngine
import com.example.utils.VibrationMode
import com.example.utils.VibrationUnit
import com.example.utils.findFragmentActivity
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

private enum class ActiveChoiceSheet {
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    settings: AppSettings,
    onNavigateBack: () -> Unit,
    onSelectTheme: (ThemePreference) -> Unit,
    onSetDynamicColor: (Boolean) -> Unit,
    onSelectNorthMode: (NorthMode) -> Unit,
    onSelectSmoothing: (HeadingSmoothing) -> Unit,
    onSelectVerticalMode: (VerticalMode) -> Unit,
    onSetKeepScreenOn: (Boolean) -> Unit,
    onSelectDistanceUnit: (DistanceUnit) -> Unit,
    onSelectAltitudeUnit: (AltitudeUnit) -> Unit,
    onSelectCoordinateFormat: (CoordinateFormat) -> Unit,
    onSetHapticsEnabled: (Boolean) -> Unit = {},
    onResetToDefaults: () -> Unit,
    modifier: Modifier = Modifier,
    onSetAppLockEnabled: (Boolean) -> Unit = {},
    onSetAppLockTimeout: (AppLockTimeout) -> Unit = {},
    onSetAppLockScope: (AppLockScope) -> Unit = {},
    onSetScreenshotProtection: (ScreenshotProtection) -> Unit = {},
    onSetHideInRecents: (Boolean) -> Unit = {},
    onSetPrivacyModeEnabled: (Boolean) -> Unit = {},
    onSetSharedCoordinatePrecision: (CoordinatePrecision) -> Unit = {},
    onSetShowShareLocationNotice: (Boolean) -> Unit = {},
    onSelectSpeedUnit: (SpeedUnit) -> Unit = {},
    onSelectTimeFormat: (TimeFormat) -> Unit = {},
    onSelectHapticStrength: (HapticStrength) -> Unit = {},
    onSetKeepScreenOnDuringTrip: (Boolean) -> Unit = {},
    onSetTripMaxAccuracyMeters: (Float) -> Unit = {},
    onSetQiblaToleranceDegrees: (Int) -> Unit = {},
    onSetMagneticInterferenceWarningEnabled: (Boolean) -> Unit = {},
    onSelectInterferenceSensitivity: (InterferenceSensitivity) -> Unit = {},
    onSetShowSensorStatusCard: (Boolean) -> Unit = {},
    onSetShowDeclinationCard: (Boolean) -> Unit = {},
    onSetShowGpsCard: (Boolean) -> Unit = {},
    onSetShowTripCard: (Boolean) -> Unit = {},
    onSetShowQiblaMarker: (Boolean) -> Unit = {},
    onSetShowSunMoonMarkers: (Boolean) -> Unit = {},
    onPromptActiveChanged: (Boolean) -> Unit = {},
    onDeleteAllSavedPlaces: () -> Unit = {},
    onEraseAllAppData: () -> Unit = {},
    onCalibrateNow: () -> Unit = {},
    onSetBacktrackSpacingMeters: (Float) -> Unit = {},
    onSetBacktrackMinAccuracyMeters: (Float) -> Unit = {},
    onSetBacktrackDefaultReturnMode: (BacktrackReturnMode) -> Unit = {},
    onSetBacktrackAutoStop: (BacktrackAutoStop) -> Unit = {},
    onSetBacktrackWaypointHapticsEnabled: (Boolean) -> Unit = {},
    onSetShowBacktrackCard: (Boolean) -> Unit = {},
    onDeleteAllBacktrackPaths: () -> Unit = {},
    onSelectMetalDetectorSensitivity: (MetalDetectorSensitivity) -> Unit = {},
    onSelectMetalDetectorDefaultMode: (MetalDetectorMode) -> Unit = {},
    onSelectMetalDetectorAudioStyle: (MetalAudioStyle) -> Unit = {},
    onSetMetalDetectorHapticsEnabled: (Boolean) -> Unit = {},
    onSetMetalDetectorGraphWindowSeconds: (Int) -> Unit = {},
    onClearMetalDetectorSensorBias: () -> Unit = {},
    onSelectVibrationDefaultMode: (VibrationMode) -> Unit = {},
    onSelectVibrationUnit: (VibrationUnit) -> Unit = {},
    onSetVibrationGraphWindowSeconds: (Int) -> Unit = {},
    onSetVibrationFftWindowSize: (Int) -> Unit = {},
    onSetVibrationTriggerThresholdMps2: (Float) -> Unit = {},
    onSelectVibrationAlertMode: (VibrationAlertMode) -> Unit = {},
    onSetVibrationKeepScreenOn: (Boolean) -> Unit = {},
    onSetSkyMagnitudeLimit: (Float) -> Unit = {},
    onSelectSkyLabelDensity: (SkyLabelDensity) -> Unit = {},
    onSelectSkyNamesLanguage: (SkyNamesLanguage) -> Unit = {},
    onSetSkyShowConstellationLines: (Boolean) -> Unit = {},
    onSetSkyShowConstellationLabels: (Boolean) -> Unit = {},
    onSetSkyShowStarLabels: (Boolean) -> Unit = {},
    onSetSkyShowPlanets: (Boolean) -> Unit = {},
    onSetSkyShowSunMoon: (Boolean) -> Unit = {},
    onSetSkyShowDsos: (Boolean) -> Unit = {},
    onSetSkyShowMeteorShowers: (Boolean) -> Unit = {},
    onSetSkyShowHorizon: (Boolean) -> Unit = {},
    onSetSkyShowEquator: (Boolean) -> Unit = {},
    onSetSkyShowEcliptic: (Boolean) -> Unit = {},
    onSetSkyShowRaDecGrid: (Boolean) -> Unit = {},
    onSetSkyShowAltAzGrid: (Boolean) -> Unit = {},
    onSetSkyShowMilkyWay: (Boolean) -> Unit = {},
    onSetSkyNightVisionRed: (Boolean) -> Unit = {},
    onSetSkySensorModeDefault: (Boolean) -> Unit = {},
    onSelectSkySensorSmoothing: (HeadingSmoothing) -> Unit = {},
    onSetSkyDefaultFovDeg: (Float) -> Unit = {},
    onSelectSkyTimelapseSpeed: (SkyTimelapseSpeed) -> Unit = {},
) {
    val context = LocalContext.current
    val fragmentActivity = remember(context) { context.findFragmentActivity() }
    val haptic = LocalHapticFeedback.current
    val coroutineScope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val isDarkTheme = MaterialTheme.colorScheme.background.luminance() < 0.5f

    var activeSheet by remember { mutableStateOf<ActiveChoiceSheet?>(null) }
    var showNoScreenLockDialog by remember { mutableStateOf(false) }
    var showResetConfirmation by remember { mutableStateOf(false) }
    var showDeleteAllPlacesDialog by remember { mutableStateOf(false) }
    var showDeleteAllBacktrackDialog by remember { mutableStateOf(false) }
    var showEraseAllDataDialog by remember { mutableStateOf(false) }

    val authTitle = stringResource(R.string.app_lock_confirm_identity_title)
    val authEnableSubtitle = stringResource(R.string.app_lock_confirm_enable_subtitle)
    val authDisableSubtitle = stringResource(R.string.app_lock_confirm_disable_subtitle)
    val authDeletePlacesSubtitle = stringResource(R.string.app_lock_confirm_delete_places_subtitle)
    val authDeleteBacktrackSubtitle = stringResource(R.string.app_lock_confirm_delete_backtrack_subtitle)
    val authEraseDataSubtitle = stringResource(R.string.app_lock_confirm_erase_data_subtitle)
    val authUnavailableMessage = stringResource(R.string.app_lock_error_unavailable)
    val deletedPlacesMessage = stringResource(R.string.settings_delete_all_places_done)
    val deletedBacktrackMessage = stringResource(R.string.settings_delete_all_backtrack_done)
    val clearedMetalCalibrationMessage = stringResource(R.string.settings_metal_clear_calibration_done)

    fun pulseIfEnabled(overrideStrength: HapticStrength? = null) {
        val strength = overrideStrength ?: settings.hapticStrength
        when (strength) {
            HapticStrength.OFF -> Unit
            HapticStrength.LIGHT -> haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            HapticStrength.STRONG -> haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        }
    }

    fun authenticateThen(subtitle: String, action: () -> Unit) {
        val activity = fragmentActivity
        if (activity == null) {
            coroutineScope.launch { snackbarHostState.showSnackbar(authUnavailableMessage) }
            return
        }
        promptBiometricUnlock(
            activity = activity,
            title = authTitle,
            subtitle = subtitle,
            unavailableMessage = authUnavailableMessage,
            onPromptActiveChanged = onPromptActiveChanged,
            onSuccess = action,
            onCancelled = {},
            onUnavailable = {
                coroutineScope.launch { snackbarHostState.showSnackbar(authUnavailableMessage) }
            },
            onError = { msg ->
                coroutineScope.launch { snackbarHostState.showSnackbar(msg) }
            },
        )
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets.safeDrawing,
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = stringResource(R.string.settings_title),
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                    )
                },
                navigationIcon = {
                    IconButton(
                        onClick = onNavigateBack,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("settings_back_button"),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                            contentDescription = stringResource(R.string.settings_back_description),
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                    titleContentColor = MaterialTheme.colorScheme.onBackground,
                    navigationIconContentColor = MaterialTheme.colorScheme.onBackground,
                ),
            )
        },
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter,
        ) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 680.dp),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(20.dp),
            ) {
                // 1. Privacy & Security
                item {
                    SettingsSectionCard(
                        title = stringResource(R.string.settings_section_privacy),
                        isDarkTheme = isDarkTheme,
                    ) {
                        SwitchSettingItem(
                            headline = stringResource(R.string.settings_app_lock_title),
                            supporting = stringResource(R.string.settings_app_lock_subtitle),
                            icon = Icons.Outlined.Lock,
                            checked = settings.appLockEnabled,
                            onCheckedChange = { wantEnabled ->
                                if (wantEnabled) {
                                    if (!canAuthenticateAppLock(context)) {
                                        showNoScreenLockDialog = true
                                    } else {
                                        authenticateThen(authEnableSubtitle) {
                                            pulseIfEnabled()
                                            onSetAppLockEnabled(true)
                                        }
                                    }
                                } else {
                                    if (!canAuthenticateAppLock(context)) {
                                        pulseIfEnabled()
                                        onSetAppLockEnabled(false)
                                    } else {
                                        authenticateThen(authDisableSubtitle) {
                                            pulseIfEnabled()
                                            onSetAppLockEnabled(false)
                                        }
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
                            onClick = { activeSheet = ActiveChoiceSheet.APP_LOCK_TIMEOUT },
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
                            onClick = { activeSheet = ActiveChoiceSheet.SCREENSHOT_PROTECTION },
                            testTag = "setting_screenshot_protection_item",
                            highlighted = settings.screenshotProtection != ScreenshotProtection.OFF,
                        )

                        SectionDivider()

                        SwitchSettingItem(
                            headline = stringResource(R.string.settings_privacy_mode_title),
                            supporting = stringResource(R.string.settings_privacy_mode_subtitle),
                            icon = Icons.Outlined.PrivacyTip,
                            checked = settings.privacyModeEnabled,
                            onCheckedChange = { enabled ->
                                pulseIfEnabled()
                                onSetPrivacyModeEnabled(enabled)
                            },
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
                            onClick = { activeSheet = ActiveChoiceSheet.SHARED_PRECISION },
                            testTag = "setting_shared_precision_item",
                        )

                        SectionDivider()

                        SwitchSettingItem(
                            headline = stringResource(R.string.settings_share_notice_title),
                            supporting = stringResource(R.string.settings_share_notice_subtitle),
                            icon = Icons.Outlined.PrivacyTip,
                            checked = settings.showShareLocationNotice,
                            onCheckedChange = { enabled ->
                                pulseIfEnabled()
                                onSetShowShareLocationNotice(enabled)
                            },
                            testTag = "setting_share_notice_switch",
                        )

                        SectionDivider()

                        ClickableSettingItem(
                            headline = stringResource(R.string.settings_delete_all_places_title),
                            supporting = stringResource(R.string.settings_delete_all_places_subtitle),
                            icon = Icons.Outlined.DeleteSweep,
                            onClick = {
                                if (settings.appLockEnabled && canAuthenticateAppLock(context)) {
                                    authenticateThen(authDeletePlacesSubtitle) {
                                        showDeleteAllPlacesDialog = true
                                    }
                                } else {
                                    showDeleteAllPlacesDialog = true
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
                                    authenticateThen(authEraseDataSubtitle) {
                                        showEraseAllDataDialog = true
                                    }
                                } else {
                                    showEraseAllDataDialog = true
                                }
                            },
                            testTag = "setting_erase_all_data_item",
                            destructive = true,
                        )
                    }
                }

                // 2. Appearance
                item {
                    SettingsSectionCard(
                        title = stringResource(R.string.settings_section_appearance),
                        isDarkTheme = isDarkTheme,
                    ) {
                        val themeLabel = when (settings.theme) {
                            ThemePreference.SYSTEM -> stringResource(R.string.theme_system)
                            ThemePreference.LIGHT -> stringResource(R.string.theme_light)
                            ThemePreference.DARK -> stringResource(R.string.theme_dark)
                        }
                        ClickableSettingItem(
                            headline = stringResource(R.string.settings_theme_title),
                            supporting = themeLabel,
                            icon = Icons.Outlined.BrightnessAuto,
                            onClick = { activeSheet = ActiveChoiceSheet.THEME },
                            testTag = "setting_theme_item",
                        )

                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                            SectionDivider()
                            SwitchSettingItem(
                                headline = stringResource(R.string.settings_dynamic_color_title),
                                supporting = stringResource(R.string.settings_dynamic_color_subtitle),
                                icon = Icons.Outlined.Palette,
                                checked = settings.dynamicColor,
                                onCheckedChange = { enabled ->
                                    pulseIfEnabled()
                                    onSetDynamicColor(enabled)
                                },
                                testTag = "setting_dynamic_color_switch",
                            )
                        }
                    }
                }

                // 3. Compass
                item {
                    SettingsSectionCard(
                        title = stringResource(R.string.settings_section_compass),
                        isDarkTheme = isDarkTheme,
                    ) {
                        SegmentedSettingItem(
                            headline = stringResource(R.string.settings_north_mode_title),
                            icon = Icons.Outlined.Explore,
                            options = listOf(
                                NorthMode.TRUE_NORTH to stringResource(R.string.north_mode_true),
                                NorthMode.MAGNETIC_NORTH to stringResource(R.string.north_mode_magnetic),
                            ),
                            selected = settings.northMode,
                            onSelect = { mode ->
                                if (mode != settings.northMode) {
                                    pulseIfEnabled()
                                    onSelectNorthMode(mode)
                                }
                            },
                            testTagPrefix = "setting_north",
                        )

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
                            onClick = { activeSheet = ActiveChoiceSheet.SMOOTHING },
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
                            onClick = { activeSheet = ActiveChoiceSheet.VERTICAL_MODE },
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
                            onSelect = { deg ->
                                if (deg != settings.qiblaToleranceDegrees) {
                                    pulseIfEnabled()
                                    onSetQiblaToleranceDegrees(deg)
                                }
                            },
                            testTagPrefix = "setting_qibla_tolerance",
                        )

                        SectionDivider()

                        SwitchSettingItem(
                            headline = stringResource(R.string.settings_interference_warning_title),
                            supporting = stringResource(R.string.settings_interference_warning_subtitle),
                            icon = Icons.Outlined.WarningAmber,
                            checked = settings.magneticInterferenceWarningEnabled,
                            onCheckedChange = { enabled ->
                                pulseIfEnabled()
                                onSetMagneticInterferenceWarningEnabled(enabled)
                            },
                            testTag = "setting_interference_warning_switch",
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
                            onSelect = { sensitivity ->
                                if (sensitivity != settings.interferenceSensitivity) {
                                    pulseIfEnabled()
                                    onSelectInterferenceSensitivity(sensitivity)
                                }
                            },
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
                            onSelect = { strength ->
                                if (strength != settings.hapticStrength) {
                                    pulseIfEnabled(strength)
                                    onSelectHapticStrength(strength)
                                }
                            },
                            testTagPrefix = "setting_haptic_strength",
                        )

                        SectionDivider()

                        SwitchSettingItem(
                            headline = stringResource(R.string.settings_show_sensor_card_title),
                            supporting = stringResource(R.string.settings_show_sensor_card_subtitle),
                            icon = Icons.Outlined.Sensors,
                            checked = settings.showSensorStatusCard,
                            onCheckedChange = { visible ->
                                pulseIfEnabled()
                                onSetShowSensorStatusCard(visible)
                            },
                            testTag = "setting_show_sensor_card_switch",
                        )

                        SectionDivider()

                        SwitchSettingItem(
                            headline = stringResource(R.string.settings_show_declination_card_title),
                            supporting = stringResource(R.string.settings_show_declination_card_subtitle),
                            icon = Icons.Outlined.Explore,
                            checked = settings.showDeclinationCard,
                            onCheckedChange = { visible ->
                                pulseIfEnabled()
                                onSetShowDeclinationCard(visible)
                            },
                            testTag = "setting_show_declination_card_switch",
                        )

                        SectionDivider()

                        SwitchSettingItem(
                            headline = stringResource(R.string.settings_show_gps_card_title),
                            supporting = stringResource(R.string.settings_show_gps_card_subtitle),
                            icon = Icons.Outlined.LocationOn,
                            checked = settings.showGpsCard,
                            onCheckedChange = { visible ->
                                pulseIfEnabled()
                                onSetShowGpsCard(visible)
                            },
                            testTag = "setting_show_gps_card_switch",
                        )

                        SectionDivider()

                        SwitchSettingItem(
                            headline = stringResource(R.string.settings_show_trip_card_title),
                            supporting = stringResource(R.string.settings_show_trip_card_subtitle),
                            icon = Icons.Outlined.Route,
                            checked = settings.showTripCard,
                            onCheckedChange = { visible ->
                                pulseIfEnabled()
                                onSetShowTripCard(visible)
                            },
                            testTag = "setting_show_trip_card_switch",
                        )

                        SectionDivider()

                        SwitchSettingItem(
                            headline = stringResource(R.string.settings_show_qibla_marker_title),
                            supporting = stringResource(R.string.settings_show_qibla_marker_subtitle),
                            icon = Icons.Outlined.Mosque,
                            checked = settings.showQiblaMarker,
                            onCheckedChange = { visible ->
                                pulseIfEnabled()
                                onSetShowQiblaMarker(visible)
                            },
                            testTag = "setting_show_qibla_marker_switch",
                        )

                        SectionDivider()

                        SwitchSettingItem(
                            headline = stringResource(R.string.settings_show_sun_moon_markers_title),
                            supporting = stringResource(R.string.settings_show_sun_moon_markers_subtitle),
                            icon = Icons.Outlined.WbSunny,
                            checked = settings.showSunMoonMarkers,
                            onCheckedChange = { visible ->
                                pulseIfEnabled()
                                onSetShowSunMoonMarkers(visible)
                            },
                            testTag = "setting_show_sun_moon_markers_switch",
                        )

                        SectionDivider()

                        SwitchSettingItem(
                            headline = stringResource(R.string.settings_keep_screen_on_title),
                            supporting = stringResource(R.string.settings_keep_screen_on_subtitle),
                            icon = Icons.Outlined.ScreenLockPortrait,
                            checked = settings.keepScreenOn,
                            onCheckedChange = { enabled ->
                                pulseIfEnabled()
                                onSetKeepScreenOn(enabled)
                            },
                            testTag = "setting_keep_screen_on_switch",
                        )

                        SectionDivider()

                        ClickableSettingItem(
                            headline = stringResource(R.string.settings_calibrate_now_title),
                            supporting = stringResource(R.string.settings_calibrate_now_subtitle),
                            icon = Icons.Outlined.Adjust,
                            onClick = {
                                pulseIfEnabled()
                                onCalibrateNow()
                            },
                            testTag = "setting_calibrate_now_item",
                            highlighted = true,
                        )
                    }
                }

                // 4. Units
                item {
                    SettingsSectionCard(
                        title = stringResource(R.string.settings_section_units),
                        isDarkTheme = isDarkTheme,
                    ) {
                        SegmentedSettingItem(
                            headline = stringResource(R.string.settings_distance_unit_title),
                            icon = Icons.Outlined.Straighten,
                            options = listOf(
                                DistanceUnit.KM to stringResource(R.string.unit_km_short),
                                DistanceUnit.MILES to stringResource(R.string.unit_miles_short),
                            ),
                            selected = settings.distanceUnit,
                            onSelect = { unit ->
                                if (unit != settings.distanceUnit) {
                                    pulseIfEnabled()
                                    onSelectDistanceUnit(unit)
                                }
                            },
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
                            onSelect = { unit ->
                                if (unit != settings.altitudeUnit) {
                                    pulseIfEnabled()
                                    onSelectAltitudeUnit(unit)
                                }
                            },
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
                            onSelect = { format ->
                                if (format != settings.coordinateFormat) {
                                    pulseIfEnabled()
                                    onSelectCoordinateFormat(format)
                                }
                            },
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
                            onSelect = { format ->
                                if (format != settings.timeFormat) {
                                    pulseIfEnabled()
                                    onSelectTimeFormat(format)
                                }
                            },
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
                            onSelect = { unit ->
                                if (unit != settings.speedUnit) {
                                    pulseIfEnabled()
                                    onSelectSpeedUnit(unit)
                                }
                            },
                            testTagPrefix = "setting_speed",
                        )
                    }
                }

                // 5. Trip
                item {
                    SettingsSectionCard(
                        title = stringResource(R.string.settings_section_trip),
                        isDarkTheme = isDarkTheme,
                    ) {
                        ClickableSettingItem(
                            headline = stringResource(R.string.settings_trip_accuracy_title),
                            supporting = stringResource(
                                R.string.settings_trip_accuracy_value,
                                settings.tripMaxAccuracyMeters.roundToInt(),
                            ),
                            icon = Icons.Outlined.Tune,
                            onClick = { activeSheet = ActiveChoiceSheet.TRIP_ACCURACY },
                            testTag = "setting_trip_accuracy_item",
                        )

                        SectionDivider()

                        SwitchSettingItem(
                            headline = stringResource(R.string.settings_keep_screen_on_trip_title),
                            supporting = stringResource(R.string.settings_keep_screen_on_trip_subtitle),
                            icon = Icons.Outlined.ScreenLockPortrait,
                            checked = settings.keepScreenOnDuringTrip,
                            onCheckedChange = { enabled ->
                                pulseIfEnabled()
                                onSetKeepScreenOnDuringTrip(enabled)
                            },
                            testTag = "setting_keep_screen_on_trip_switch",
                        )
                    }
                }

                // 6. Backtrack
                item {
                    SettingsSectionCard(
                        title = stringResource(R.string.settings_section_backtrack),
                        isDarkTheme = isDarkTheme,
                    ) {
                        SwitchSettingItem(
                            headline = stringResource(R.string.settings_show_backtrack_card_title),
                            supporting = stringResource(R.string.settings_show_backtrack_card_subtitle),
                            icon = Icons.Outlined.Route,
                            checked = settings.showBacktrackCard,
                            onCheckedChange = { visible ->
                                pulseIfEnabled()
                                onSetShowBacktrackCard(visible)
                            },
                            testTag = "setting_show_backtrack_card_switch",
                        )

                        SectionDivider()

                        ClickableSettingItem(
                            headline = stringResource(R.string.settings_backtrack_spacing_title),
                            supporting = stringResource(
                                R.string.settings_backtrack_spacing_format,
                                settings.backtrackSpacingMeters.roundToInt(),
                            ),
                            icon = Icons.Outlined.Straighten,
                            onClick = { activeSheet = ActiveChoiceSheet.BACKTRACK_SPACING },
                            testTag = "setting_backtrack_spacing_item",
                        )

                        SectionDivider()

                        ClickableSettingItem(
                            headline = stringResource(R.string.settings_backtrack_accuracy_title),
                            supporting = stringResource(
                                R.string.settings_backtrack_accuracy_format,
                                settings.backtrackMinAccuracyMeters.roundToInt(),
                            ),
                            icon = Icons.Outlined.Tune,
                            onClick = { activeSheet = ActiveChoiceSheet.BACKTRACK_ACCURACY },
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
                            onClick = { activeSheet = ActiveChoiceSheet.BACKTRACK_AUTO_STOP },
                            testTag = "setting_backtrack_auto_stop_item",
                        )

                        SectionDivider()

                        SwitchSettingItem(
                            headline = stringResource(R.string.settings_backtrack_waypoint_haptics_title),
                            supporting = stringResource(R.string.settings_backtrack_waypoint_haptics_subtitle),
                            icon = Icons.Outlined.Vibration,
                            checked = settings.backtrackWaypointHapticsEnabled,
                            onCheckedChange = { enabled ->
                                pulseIfEnabled()
                                onSetBacktrackWaypointHapticsEnabled(enabled)
                            },
                            testTag = "setting_backtrack_waypoint_haptics_switch",
                        )

                        SectionDivider()

                        ClickableSettingItem(
                            headline = stringResource(R.string.settings_delete_all_backtrack_title),
                            supporting = stringResource(R.string.settings_delete_all_backtrack_subtitle),
                            icon = Icons.Outlined.DeleteSweep,
                            onClick = {
                                if (settings.appLockEnabled && canAuthenticateAppLock(context)) {
                                    authenticateThen(authDeleteBacktrackSubtitle) {
                                        showDeleteAllBacktrackDialog = true
                                    }
                                } else {
                                    showDeleteAllBacktrackDialog = true
                                }
                            },
                            testTag = "setting_delete_all_backtrack_item",
                            destructive = true,
                        )
                    }
                }

                // 7. Metal / EMF Detector
                item {
                    SettingsSectionCard(
                        title = stringResource(R.string.settings_section_metal_detector),
                        isDarkTheme = isDarkTheme,
                    ) {
                        SegmentedSettingItem(
                            headline = stringResource(R.string.settings_metal_sensitivity_title),
                            icon = Icons.Outlined.Radar,
                            options = listOf(
                                MetalDetectorSensitivity.LOW to stringResource(R.string.metal_sensitivity_low),
                                MetalDetectorSensitivity.MEDIUM to stringResource(R.string.metal_sensitivity_medium),
                                MetalDetectorSensitivity.HIGH to stringResource(R.string.metal_sensitivity_high),
                            ),
                            selected = settings.metalDetectorSensitivity,
                            onSelect = { sensitivity ->
                                if (sensitivity != settings.metalDetectorSensitivity) {
                                    pulseIfEnabled()
                                    onSelectMetalDetectorSensitivity(sensitivity)
                                }
                            },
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
                            onSelect = { mode ->
                                if (mode != settings.metalDetectorDefaultMode) {
                                    pulseIfEnabled()
                                    onSelectMetalDetectorDefaultMode(mode)
                                }
                            },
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
                            onSelect = { style ->
                                if (style != settings.metalDetectorAudioStyle) {
                                    pulseIfEnabled()
                                    onSelectMetalDetectorAudioStyle(style)
                                }
                            },
                            testTagPrefix = "setting_metal_audio_style",
                        )

                        SectionDivider()

                        SwitchSettingItem(
                            headline = stringResource(R.string.settings_metal_haptics_title),
                            supporting = stringResource(R.string.settings_metal_haptics_subtitle),
                            icon = Icons.Outlined.Vibration,
                            checked = settings.metalDetectorHapticsEnabled,
                            onCheckedChange = { enabled ->
                                pulseIfEnabled()
                                onSetMetalDetectorHapticsEnabled(enabled)
                            },
                            testTag = "setting_metal_haptics_switch",
                        )

                        SectionDivider()

                        ClickableSettingItem(
                            headline = stringResource(R.string.settings_metal_graph_window_title),
                            supporting = stringResource(
                                R.string.settings_metal_graph_window_format,
                                settings.metalDetectorGraphWindowSeconds,
                            ),
                            icon = Icons.Outlined.Schedule,
                            onClick = { activeSheet = ActiveChoiceSheet.METAL_GRAPH_WINDOW },
                            testTag = "setting_metal_graph_window_item",
                        )

                        SectionDivider()

                        ClickableSettingItem(
                            headline = stringResource(R.string.settings_metal_clear_calibration_title),
                            supporting = if (settings.metalDetectorSensorBias.isCalibrated) {
                                stringResource(
                                    R.string.settings_metal_clear_calibration_active,
                                    settings.metalDetectorSensorBias.magnitudeUt,
                                )
                            } else {
                                stringResource(R.string.settings_metal_clear_calibration_none)
                            },
                            icon = Icons.Outlined.RestartAlt,
                            onClick = {
                                if (settings.metalDetectorSensorBias.isCalibrated) {
                                    pulseIfEnabled()
                                    onClearMetalDetectorSensorBias()
                                    coroutineScope.launch {
                                        snackbarHostState.showSnackbar(clearedMetalCalibrationMessage)
                                    }
                                }
                            },
                            testTag = "setting_metal_clear_calibration_item",
                        )
                    }
                }

                // 8. Vibration / Seismograph
                item {
                    SettingsSectionCard(
                        title = stringResource(R.string.settings_section_vibration),
                        isDarkTheme = isDarkTheme,
                    ) {
                        SegmentedSettingItem(
                            headline = stringResource(R.string.settings_vibration_default_mode_title),
                            icon = Icons.Outlined.GraphicEq,
                            options = listOf(
                                VibrationMode.SEISMOGRAPH to stringResource(R.string.vibration_mode_seismograph),
                                VibrationMode.MACHINE to stringResource(R.string.vibration_mode_machine),
                            ),
                            selected = settings.vibrationDefaultMode,
                            onSelect = { mode ->
                                if (mode != settings.vibrationDefaultMode) {
                                    pulseIfEnabled()
                                    onSelectVibrationDefaultMode(mode)
                                }
                            },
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
                            onSelect = { unit ->
                                if (unit != settings.vibrationUnit) {
                                    pulseIfEnabled()
                                    onSelectVibrationUnit(unit)
                                }
                            },
                            testTagPrefix = "setting_vibration_unit",
                        )

                        SectionDivider()

                        ClickableSettingItem(
                            headline = stringResource(R.string.settings_vibration_graph_window_title),
                            supporting = stringResource(
                                R.string.settings_vibration_graph_window_format,
                                settings.vibrationGraphWindowSeconds,
                            ),
                            icon = Icons.Outlined.Schedule,
                            onClick = { activeSheet = ActiveChoiceSheet.VIBRATION_GRAPH_WINDOW },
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
                            onSelect = { size ->
                                if (size != settings.vibrationFftWindowSize) {
                                    pulseIfEnabled()
                                    onSetVibrationFftWindowSize(size)
                                }
                            },
                            testTagPrefix = "setting_vibration_fft_size",
                        )

                        SectionDivider()

                        // Custom trigger threshold slider (0.05..5.0 m/s²)
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 18.dp, vertical = 14.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                                ) {
                                    SettingIconBadge(icon = Icons.Outlined.WarningAmber)
                                    Text(
                                        text = stringResource(R.string.settings_vibration_threshold_title),
                                        style = MaterialTheme.typography.bodyLarge,
                                        fontWeight = FontWeight.Medium,
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                }
                                Text(
                                    text = stringResource(
                                        R.string.settings_vibration_threshold_value,
                                        settings.vibrationTriggerThresholdMps2,
                                    ),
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
                                onValueChange = { raw ->
                                    val snapped = (raw * 20f).roundToInt() / 20f
                                    onSetVibrationTriggerThresholdMps2(snapped)
                                },
                                valueRange = VibrationEngine.MIN_USER_TRIGGER_MPS2..VibrationEngine.MAX_USER_TRIGGER_MPS2,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("setting_vibration_threshold_slider"),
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
                            onSelect = { alertMode ->
                                if (alertMode != settings.vibrationAlertMode) {
                                    pulseIfEnabled()
                                    onSelectVibrationAlertMode(alertMode)
                                }
                            },
                            testTagPrefix = "setting_vibration_alert_mode",
                        )

                        SectionDivider()

                        SwitchSettingItem(
                            headline = stringResource(R.string.settings_vibration_keep_screen_on_title),
                            supporting = stringResource(R.string.settings_vibration_keep_screen_on_subtitle),
                            icon = Icons.Outlined.ScreenLockPortrait,
                            checked = settings.vibrationKeepScreenOn,
                            onCheckedChange = { enabled ->
                                pulseIfEnabled()
                                onSetVibrationKeepScreenOn(enabled)
                            },
                            testTag = "setting_vibration_keep_screen_on_switch",
                        )
                    }
                }

                // 9. Sky Map
                item {
                    SettingsSectionCard(
                        title = stringResource(R.string.settings_section_sky),
                        isDarkTheme = isDarkTheme,
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 18.dp, vertical = 14.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                                ) {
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
                                value = settings.skyMagnitudeLimit.coerceIn(3.0f, 6.5f),
                                onValueChange = { raw ->
                                    val snapped = (raw * 10f).roundToInt() / 10f
                                    onSetSkyMagnitudeLimit(snapped)
                                },
                                valueRange = 3.0f..6.5f,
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
                            onSelect = { lang ->
                                if (lang != settings.skyNamesLanguage) {
                                    pulseIfEnabled()
                                    onSelectSkyNamesLanguage(lang)
                                }
                            },
                            testTagPrefix = "setting_sky_names_lang",
                        )

                        SectionDivider()

                        SegmentedSettingItem(
                            headline = stringResource(R.string.sky_label_density_label),
                            icon = Icons.Outlined.Tune,
                            options = listOf(
                                SkyLabelDensity.MINIMAL to "Minimal",
                                SkyLabelDensity.NORMAL to "Normal",
                                SkyLabelDensity.DETAILED to "Detailed",
                            ),
                            selected = settings.skyLabelDensity,
                            onSelect = { density ->
                                if (density != settings.skyLabelDensity) {
                                    pulseIfEnabled()
                                    onSelectSkyLabelDensity(density)
                                }
                            },
                            testTagPrefix = "setting_sky_label_density",
                        )

                        SectionDivider()

                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 18.dp, vertical = 14.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = stringResource(R.string.settings_sky_default_fov_title),
                                    style = MaterialTheme.typography.bodyLarge,
                                    fontWeight = FontWeight.Medium,
                                )
                                Text(
                                    text = stringResource(R.string.settings_sky_default_fov_value, settings.skyDefaultFovDeg.roundToInt()),
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                            }
                            Slider(
                                value = settings.skyDefaultFovDeg.coerceIn(10f, 120f),
                                onValueChange = { raw -> onSetSkyDefaultFovDeg((raw / 5f).roundToInt() * 5f) },
                                valueRange = 10f..120f,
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
                            onSelect = { sm ->
                                if (sm != settings.skySensorSmoothing) {
                                    pulseIfEnabled()
                                    onSelectSkySensorSmoothing(sm)
                                }
                            },
                            testTagPrefix = "setting_sky_smoothing",
                        )

                        SectionDivider()

                        SegmentedSettingItem(
                            headline = stringResource(R.string.settings_sky_timelapse_speed_title),
                            icon = Icons.Outlined.Schedule,
                            options = SkyTimelapseSpeed.entries.map { it to it.label },
                            selected = settings.skyTimelapseSpeed,
                            onSelect = { spd ->
                                if (spd != settings.skyTimelapseSpeed) {
                                    pulseIfEnabled()
                                    onSelectSkyTimelapseSpeed(spd)
                                }
                            },
                            testTagPrefix = "setting_sky_timelapse_speed",
                        )

                        SectionDivider()

                        SwitchSettingItem(
                            headline = stringResource(R.string.sky_layer_night_red),
                            icon = Icons.Outlined.VisibilityOff,
                            checked = settings.skyNightVisionRed,
                            onCheckedChange = { pulseIfEnabled(); onSetSkyNightVisionRed(it) },
                            testTag = "setting_sky_night_red_switch",
                        )
                        SwitchSettingItem(
                            headline = stringResource(R.string.sky_layer_constellation_lines),
                            icon = Icons.Outlined.NightsStay,
                            checked = settings.skyShowConstellationLines,
                            onCheckedChange = { pulseIfEnabled(); onSetSkyShowConstellationLines(it) },
                            testTag = "setting_sky_con_lines_switch",
                        )
                        SwitchSettingItem(
                            headline = stringResource(R.string.sky_layer_constellation_labels),
                            icon = Icons.Outlined.NightsStay,
                            checked = settings.skyShowConstellationLabels,
                            onCheckedChange = { pulseIfEnabled(); onSetSkyShowConstellationLabels(it) },
                            testTag = "setting_sky_con_labels_switch",
                        )
                        SwitchSettingItem(
                            headline = stringResource(R.string.sky_layer_star_labels),
                            icon = Icons.Outlined.NightsStay,
                            checked = settings.skyShowStarLabels,
                            onCheckedChange = { pulseIfEnabled(); onSetSkyShowStarLabels(it) },
                            testTag = "setting_sky_star_labels_switch",
                        )
                        SwitchSettingItem(
                            headline = stringResource(R.string.sky_layer_planets),
                            icon = Icons.Outlined.NightsStay,
                            checked = settings.skyShowPlanets,
                            onCheckedChange = { pulseIfEnabled(); onSetSkyShowPlanets(it) },
                            testTag = "setting_sky_planets_switch",
                        )
                        SwitchSettingItem(
                            headline = stringResource(R.string.sky_layer_sun_moon),
                            icon = Icons.Outlined.WbSunny,
                            checked = settings.skyShowSunMoon,
                            onCheckedChange = { pulseIfEnabled(); onSetSkyShowSunMoon(it) },
                            testTag = "setting_sky_sun_moon_switch",
                        )
                        SwitchSettingItem(
                            headline = stringResource(R.string.sky_layer_dsos),
                            icon = Icons.Outlined.NightsStay,
                            checked = settings.skyShowDsos,
                            onCheckedChange = { pulseIfEnabled(); onSetSkyShowDsos(it) },
                            testTag = "setting_sky_dsos_switch",
                        )
                        SwitchSettingItem(
                            headline = stringResource(R.string.sky_layer_meteors),
                            icon = Icons.Outlined.NightsStay,
                            checked = settings.skyShowMeteorShowers,
                            onCheckedChange = { pulseIfEnabled(); onSetSkyShowMeteorShowers(it) },
                            testTag = "setting_sky_meteors_switch",
                        )
                        SwitchSettingItem(
                            headline = stringResource(R.string.sky_layer_milky_way),
                            icon = Icons.Outlined.NightsStay,
                            checked = settings.skyShowMilkyWay,
                            onCheckedChange = { pulseIfEnabled(); onSetSkyShowMilkyWay(it) },
                            testTag = "setting_sky_milky_way_switch",
                        )
                        SwitchSettingItem(
                            headline = stringResource(R.string.sky_layer_horizon),
                            icon = Icons.Outlined.Explore,
                            checked = settings.skyShowHorizon,
                            onCheckedChange = { pulseIfEnabled(); onSetSkyShowHorizon(it) },
                            testTag = "setting_sky_horizon_switch",
                        )
                        SwitchSettingItem(
                            headline = stringResource(R.string.sky_layer_ecliptic),
                            icon = Icons.Outlined.Explore,
                            checked = settings.skyShowEcliptic,
                            onCheckedChange = { pulseIfEnabled(); onSetSkyShowEcliptic(it) },
                            testTag = "setting_sky_ecliptic_switch",
                        )
                        SwitchSettingItem(
                            headline = stringResource(R.string.sky_layer_equator),
                            icon = Icons.Outlined.Explore,
                            checked = settings.skyShowEquator,
                            onCheckedChange = { pulseIfEnabled(); onSetSkyShowEquator(it) },
                            testTag = "setting_sky_equator_switch",
                        )
                        SwitchSettingItem(
                            headline = stringResource(R.string.sky_layer_radec_grid),
                            icon = Icons.Outlined.Tune,
                            checked = settings.skyShowRaDecGrid,
                            onCheckedChange = { pulseIfEnabled(); onSetSkyShowRaDecGrid(it) },
                            testTag = "setting_sky_radec_grid_switch",
                        )
                        SwitchSettingItem(
                            headline = stringResource(R.string.sky_layer_altaz_grid),
                            icon = Icons.Outlined.Tune,
                            checked = settings.skyShowAltAzGrid,
                            onCheckedChange = { pulseIfEnabled(); onSetSkyShowAltAzGrid(it) },
                            testTag = "setting_sky_altaz_grid_switch",
                        )
                    }
                }

                // 10. About & Reset
                item {
                    SettingsSectionCard(
                        title = stringResource(R.string.settings_section_about),
                        isDarkTheme = isDarkTheme,
                    ) {
                        ListItem(
                            headlineContent = {
                                Text(
                                    text = stringResource(R.string.app_name),
                                    fontWeight = FontWeight.SemiBold,
                                )
                            },
                            supportingContent = {
                                Text(
                                    text = stringResource(
                                        R.string.settings_about_version_format,
                                        BuildConfig.VERSION_NAME,
                                    ),
                                )
                            },
                            leadingContent = {
                                SettingIconBadge(
                                    icon = Icons.Outlined.Info,
                                    highlighted = true,
                                )
                            },
                            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                        )

                        SectionDivider()

                        ListItem(
                            headlineContent = {
                                Text(
                                    text = stringResource(R.string.settings_about_offline_title),
                                    fontWeight = FontWeight.Medium,
                                )
                            },
                            supportingContent = {
                                Text(text = stringResource(R.string.settings_about_offline_subtitle))
                            },
                            leadingContent = {
                                SettingIconBadge(icon = Icons.Outlined.WifiOff)
                            },
                            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                        )

                        SectionDivider()

                        ListItem(
                            headlineContent = {
                                Text(
                                    text = stringResource(R.string.settings_about_sky_catalog_title),
                                    fontWeight = FontWeight.Medium,
                                )
                            },
                            supportingContent = {
                                Text(text = stringResource(R.string.settings_about_sky_catalog_subtitle))
                            },
                            leadingContent = {
                                SettingIconBadge(icon = Icons.Outlined.NightsStay)
                            },
                            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                        )

                        SectionDivider()

                        ClickableSettingItem(
                            headline = stringResource(R.string.settings_reset_title),
                            supporting = stringResource(R.string.settings_reset_subtitle),
                            icon = Icons.Outlined.RestartAlt,
                            onClick = { showResetConfirmation = true },
                            testTag = "setting_reset_defaults_item",
                            destructive = true,
                        )
                    }
                }
            }
        }
    }

    when (activeSheet) {
        ActiveChoiceSheet.THEME -> {
            RadioSelectionBottomSheet(
                title = stringResource(R.string.settings_theme_title),
                options = listOf(
                    ThemePreference.SYSTEM to stringResource(R.string.theme_system),
                    ThemePreference.LIGHT to stringResource(R.string.theme_light),
                    ThemePreference.DARK to stringResource(R.string.theme_dark),
                ),
                selected = settings.theme,
                onSelect = { theme ->
                    pulseIfEnabled()
                    onSelectTheme(theme)
                    activeSheet = null
                },
                onDismiss = { activeSheet = null },
            )
        }

        ActiveChoiceSheet.SMOOTHING -> {
            RadioSelectionBottomSheet(
                title = stringResource(R.string.settings_heading_smoothing_title),
                options = listOf(
                    HeadingSmoothing.LOW to stringResource(R.string.smoothing_low),
                    HeadingSmoothing.MEDIUM to stringResource(R.string.smoothing_medium),
                    HeadingSmoothing.HIGH to stringResource(R.string.smoothing_high),
                ),
                selected = settings.headingSmoothing,
                onSelect = { level ->
                    pulseIfEnabled()
                    onSelectSmoothing(level)
                    activeSheet = null
                },
                onDismiss = { activeSheet = null },
            )
        }

        ActiveChoiceSheet.VERTICAL_MODE -> {
            RadioSelectionBottomSheet(
                title = stringResource(R.string.settings_vertical_mode_title),
                options = listOf(
                    VerticalMode.AUTO to stringResource(R.string.vertical_mode_auto),
                    VerticalMode.ALWAYS_FLAT to stringResource(R.string.vertical_mode_always_flat),
                    VerticalMode.ALWAYS_VERTICAL to stringResource(R.string.vertical_mode_always_vertical),
                ),
                selected = settings.verticalMode,
                onSelect = { mode ->
                    pulseIfEnabled()
                    onSelectVerticalMode(mode)
                    activeSheet = null
                },
                onDismiss = { activeSheet = null },
            )
        }

        ActiveChoiceSheet.TRIP_ACCURACY -> {
            RadioSelectionBottomSheet(
                title = stringResource(R.string.settings_trip_accuracy_title),
                options = listOf(
                    15f to stringResource(R.string.settings_trip_accuracy_15m),
                    25f to stringResource(R.string.settings_trip_accuracy_25m),
                    40f to stringResource(R.string.settings_trip_accuracy_40m),
                ),
                selected = settings.tripMaxAccuracyMeters,
                onSelect = { maxAccuracy ->
                    pulseIfEnabled()
                    onSetTripMaxAccuracyMeters(maxAccuracy)
                    activeSheet = null
                },
                onDismiss = { activeSheet = null },
            )
        }

        ActiveChoiceSheet.BACKTRACK_SPACING -> {
            RadioSelectionBottomSheet(
                title = stringResource(R.string.settings_backtrack_spacing_title),
                options = listOf(
                    15f to stringResource(R.string.settings_backtrack_spacing_15m),
                    25f to stringResource(R.string.settings_backtrack_spacing_25m),
                    40f to stringResource(R.string.settings_backtrack_spacing_40m),
                ),
                selected = settings.backtrackSpacingMeters,
                onSelect = { spacing ->
                    pulseIfEnabled()
                    onSetBacktrackSpacingMeters(spacing)
                    activeSheet = null
                },
                onDismiss = { activeSheet = null },
            )
        }

        ActiveChoiceSheet.BACKTRACK_ACCURACY -> {
            RadioSelectionBottomSheet(
                title = stringResource(R.string.settings_backtrack_accuracy_title),
                options = listOf(
                    20f to stringResource(R.string.settings_backtrack_accuracy_20m),
                    30f to stringResource(R.string.settings_backtrack_accuracy_30m),
                    50f to stringResource(R.string.settings_backtrack_accuracy_50m),
                ),
                selected = settings.backtrackMinAccuracyMeters,
                onSelect = { minAccuracy ->
                    pulseIfEnabled()
                    onSetBacktrackMinAccuracyMeters(minAccuracy)
                    activeSheet = null
                },
                onDismiss = { activeSheet = null },
            )
        }

        ActiveChoiceSheet.BACKTRACK_AUTO_STOP -> {
            RadioSelectionBottomSheet(
                title = stringResource(R.string.settings_backtrack_auto_stop_title),
                options = listOf(
                    BacktrackAutoStop.NEVER to stringResource(R.string.backtrack_auto_stop_never),
                    BacktrackAutoStop.HOURS_4 to stringResource(R.string.backtrack_auto_stop_4h),
                    BacktrackAutoStop.HOURS_12 to stringResource(R.string.backtrack_auto_stop_12h),
                ),
                selected = settings.backtrackAutoStop,
                onSelect = { autoStop ->
                    pulseIfEnabled()
                    onSetBacktrackAutoStop(autoStop)
                    activeSheet = null
                },
                onDismiss = { activeSheet = null },
            )
        }

        ActiveChoiceSheet.METAL_GRAPH_WINDOW -> {
            RadioSelectionBottomSheet(
                title = stringResource(R.string.settings_metal_graph_window_title),
                options = listOf(
                    10 to stringResource(R.string.settings_metal_graph_10s),
                    15 to stringResource(R.string.settings_metal_graph_15s),
                    30 to stringResource(R.string.settings_metal_graph_30s),
                ),
                selected = settings.metalDetectorGraphWindowSeconds,
                onSelect = { windowSec ->
                    pulseIfEnabled()
                    onSetMetalDetectorGraphWindowSeconds(windowSec)
                    activeSheet = null
                },
                onDismiss = { activeSheet = null },
            )
        }

        ActiveChoiceSheet.VIBRATION_GRAPH_WINDOW -> {
            RadioSelectionBottomSheet(
                title = stringResource(R.string.settings_vibration_graph_window_title),
                options = listOf(
                    10 to stringResource(R.string.settings_vibration_graph_10s),
                    30 to stringResource(R.string.settings_vibration_graph_30s),
                    60 to stringResource(R.string.settings_vibration_graph_60s),
                ),
                selected = settings.vibrationGraphWindowSeconds,
                onSelect = { windowSec ->
                    pulseIfEnabled()
                    onSetVibrationGraphWindowSeconds(windowSec)
                    activeSheet = null
                },
                onDismiss = { activeSheet = null },
            )
        }

        ActiveChoiceSheet.APP_LOCK_TIMEOUT -> {
            RadioSelectionBottomSheet(
                title = stringResource(R.string.settings_app_lock_timeout_title),
                options = listOf(
                    AppLockTimeout.IMMEDIATELY to stringResource(R.string.app_lock_timeout_immediately),
                    AppLockTimeout.SECONDS_30 to stringResource(R.string.app_lock_timeout_30s),
                    AppLockTimeout.MINUTE_1 to stringResource(R.string.app_lock_timeout_1m),
                    AppLockTimeout.MINUTES_5 to stringResource(R.string.app_lock_timeout_5m),
                ),
                selected = settings.appLockTimeout,
                onSelect = { timeout ->
                    pulseIfEnabled()
                    onSetAppLockTimeout(timeout)
                    activeSheet = null
                },
                onDismiss = { activeSheet = null },
            )
        }

        ActiveChoiceSheet.SCREENSHOT_PROTECTION -> {
            RadioSelectionBottomSheet(
                title = stringResource(R.string.settings_screenshot_protection_title),
                description = stringResource(R.string.settings_screenshot_protection_description),
                options = listOf(
                    ScreenshotProtection.OFF to stringResource(R.string.screenshot_protection_off),
                    ScreenshotProtection.SENSITIVE_ONLY to stringResource(R.string.screenshot_protection_sensitive),
                    ScreenshotProtection.ENTIRE_APP to stringResource(R.string.screenshot_protection_entire_app),
                ),
                selected = settings.screenshotProtection,
                onSelect = { protection ->
                    pulseIfEnabled()
                    onSetScreenshotProtection(protection)
                    activeSheet = null
                },
                onDismiss = { activeSheet = null },
            )
        }

        ActiveChoiceSheet.SHARED_PRECISION -> {
            RadioSelectionBottomSheet(
                title = stringResource(R.string.settings_shared_precision_title),
                options = listOf(
                    CoordinatePrecision.EXACT to stringResource(R.string.precision_exact),
                    CoordinatePrecision.APPROX_11M to stringResource(R.string.precision_11m),
                    CoordinatePrecision.APPROX_110M to stringResource(R.string.precision_110m),
                    CoordinatePrecision.APPROX_1KM to stringResource(R.string.precision_1km),
                ),
                selected = settings.sharedCoordinatePrecision,
                onSelect = { precision ->
                    pulseIfEnabled()
                    onSetSharedCoordinatePrecision(precision)
                    activeSheet = null
                },
                onDismiss = { activeSheet = null },
            )
        }

        null -> Unit
    }

    if (showNoScreenLockDialog) {
        NoScreenLockDialog(
            onOpenSecuritySettings = {
                showNoScreenLockDialog = false
                openSystemSecuritySettings(context)
            },
            onDismiss = { showNoScreenLockDialog = false },
        )
    }

    if (showResetConfirmation) {
        ResetSettingsBottomSheet(
            onConfirmReset = {
                pulseIfEnabled()
                onResetToDefaults()
                showResetConfirmation = false
            },
            onDismiss = { showResetConfirmation = false },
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
                showDeleteAllPlacesDialog = false
                coroutineScope.launch { snackbarHostState.showSnackbar(deletedPlacesMessage) }
            },
            onDismiss = { showDeleteAllPlacesDialog = false },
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
                showDeleteAllBacktrackDialog = false
                coroutineScope.launch { snackbarHostState.showSnackbar(deletedBacktrackMessage) }
            },
            onDismiss = { showDeleteAllBacktrackDialog = false },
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
                showEraseAllDataDialog = false
                onEraseAllAppData()
                onNavigateBack()
            },
            onDismiss = { showEraseAllDataDialog = false },
        )
    }
}
