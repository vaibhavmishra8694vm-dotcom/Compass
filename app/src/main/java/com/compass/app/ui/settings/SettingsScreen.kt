package com.compass.app.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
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
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.compass.app.R
import com.compass.app.data.AltitudeUnit
import com.compass.app.data.AppLockScope
import com.compass.app.data.AppLockTimeout
import com.compass.app.data.AppSettings
import com.compass.app.data.CoordinateFormat
import com.compass.app.data.CoordinatePrecision
import com.compass.app.data.DistanceUnit
import com.compass.app.data.HapticStrength
import com.compass.app.data.HeadingSmoothing
import com.compass.app.data.InterferenceSensitivity
import com.compass.app.data.MapProviderPreference
import com.compass.app.data.NorthMode
import com.compass.app.data.OnlineLocationPrecision
import com.compass.app.data.ScreenshotProtection
import com.compass.app.data.SkyLabelDensity
import com.compass.app.data.SkyNamesLanguage
import com.compass.app.data.SkyTimelapseSpeed
import com.compass.app.data.SpeedUnit
import com.compass.app.data.ThemePreference
import com.compass.app.data.TimeFormat
import com.compass.app.data.VerticalMode
import com.compass.app.ui.common.promptBiometricUnlock
import com.compass.app.utils.AsrJuristicSchool
import com.compass.app.utils.AyanamsaSystem
import com.compass.app.utils.BacktrackAutoStop
import com.compass.app.utils.BacktrackReturnMode
import com.compass.app.utils.DishashoolTolerance
import com.compass.app.utils.HighLatitudeRule
import com.compass.app.utils.HinduMonthSystem
import com.compass.app.utils.HinduYearSystem
import com.compass.app.utils.MetalAudioStyle
import com.compass.app.utils.MetalDetectorMode
import com.compass.app.utils.PanchangNamesLanguage
import com.compass.app.utils.PanchangRegionalPreset
import com.compass.app.utils.PrayerAdjustments
import com.compass.app.utils.PrayerCalculationMethod
import com.compass.app.utils.MetalDetectorSensitivity
import com.compass.app.utils.VibrationAlertMode
import com.compass.app.utils.VibrationMode
import com.compass.app.utils.VibrationUnit
import com.compass.app.utils.findFragmentActivity
import kotlinx.coroutines.launch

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
    onSetShowHeadingWarningBanner: (Boolean) -> Unit = {},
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
    onSetPlannerDefaultToleranceDeg: (Float) -> Unit = {},
    onSetPlannerDefaultObserverHeightMeters: (Float) -> Unit = {},
    onSetPlannerRefractionEnabled: (Boolean) -> Unit = {},
    onSetPlannerDefaultDateRangeDays: (Int) -> Unit = {},
    onSelectPanchangAyanamsa: (AyanamsaSystem) -> Unit = {},
    onSelectPanchangMonthSystem: (HinduMonthSystem) -> Unit = {},
    onSelectPanchangYearSystem: (HinduYearSystem) -> Unit = {},
    onSelectPanchangNamesLanguage: (PanchangNamesLanguage) -> Unit = {},
    onSelectPanchangCityId: (String) -> Unit = {},
    onSelectPrayerMethod: (PrayerCalculationMethod) -> Unit = {},
    onSelectPrayerAsrSchool: (AsrJuristicSchool) -> Unit = {},
    onSelectPrayerHighLatRule: (HighLatitudeRule) -> Unit = {},
    onSetPrayerAdjustments: (PrayerAdjustments) -> Unit = {},
    onSetHijriAdjustmentDays: (Int) -> Unit = {},
    onSetPrayerRemindersEnabled: (Boolean) -> Unit = {},
    onSetRahuKaalReminderEnabled: (Boolean) -> Unit = {},
    onSetShowPanchangSummaryCard: (Boolean) -> Unit = {},
    onApplyPanchangRegionalPreset: (PanchangRegionalPreset) -> Unit = {},
    onSelectDishashoolTolerance: (DishashoolTolerance) -> Unit = {},
    onSetShowChandraVasa: (Boolean) -> Unit = {},
    onSetShowDishashoolOnDial: (Boolean) -> Unit = {},
    onSetShowDishashoolRemedies: (Boolean) -> Unit = {},
    onSetShowDevanagariNames: (Boolean) -> Unit = {},
    onSetUseCompassMagnetometerBias: (Boolean) -> Unit = {},
    onSelectLocationSourceMode: (com.compass.app.core.location.LocationSourceMode) -> Unit = {},
    onSetOnlineFeaturesEnabled: (Boolean) -> Unit = {},
    onAcceptOnlineConsentAndEnable: () -> Unit = {},
    onSelectOnlineLocationPrecision: (OnlineLocationPrecision) -> Unit = {},
    onSelectMapProvider: (MapProviderPreference) -> Unit = {},
    onOpenDataVerification: () -> Unit = {},
    onClearOnlineResults: () -> Unit = {},
    onOpenAboutScreen: () -> Unit = {},
    onClearCompassCalibration: () -> Unit = {},
    onClearArAlignment: () -> Unit = {},
    onClearLevelCalibration: () -> Unit = {},
    onResetAllCalibrations: () -> Unit = {},
    onOpenDiagnostics: () -> Unit = {},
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
    var showAboutAccuracyDialog by remember { mutableStateOf(false) }
    var showSelfCheckDialog by remember { mutableStateOf(false) }
    var showOnlineConsentDialog by remember { mutableStateOf(false) }

    val authTitle = stringResource(R.string.app_lock_confirm_identity_title)
    val authUnavailableMessage = stringResource(R.string.app_lock_error_unavailable)
    val clearedMetalCalibrationMessage = stringResource(R.string.settings_metal_clear_calibration_done)
    val clearedOnlineResultsMessage = stringResource(R.string.settings_online_clear_results_done)

    fun pulseIfEnabled(overrideStrength: HapticStrength? = null) {
        when (overrideStrength ?: settings.hapticStrength) {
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
            onUnavailable = { coroutineScope.launch { snackbarHostState.showSnackbar(authUnavailableMessage) } },
            onError = { msg -> coroutineScope.launch { snackbarHostState.showSnackbar(msg) } },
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
                        modifier = Modifier.minimumInteractiveComponentSize().testTag("settings_back_button"),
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
            modifier = Modifier.fillMaxSize().padding(innerPadding),
            contentAlignment = Alignment.TopCenter,
        ) {
            LazyColumn(
                modifier = Modifier.fillMaxSize().widthIn(max = 680.dp),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(20.dp),
            ) {
                item(key = "privacy") {
                    PrivacySettingsSection(
                        settings = settings,
                        isDarkTheme = isDarkTheme,
                        context = context,
                        pulseIfEnabled = { pulseIfEnabled() },
                        authenticateThen = ::authenticateThen,
                        onOpenChoiceSheet = { activeSheet = it },
                        onShowNoScreenLockDialog = { showNoScreenLockDialog = true },
                        onSetAppLockEnabled = onSetAppLockEnabled,
                        onSetAppLockScope = onSetAppLockScope,
                        onSetPrivacyModeEnabled = onSetPrivacyModeEnabled,
                        onSetShowShareLocationNotice = onSetShowShareLocationNotice,
                        onRequestDeleteAllPlaces = { showDeleteAllPlacesDialog = true },
                        onRequestEraseAllData = { showEraseAllDataDialog = true },
                    )
                }
                item(key = "online_features") {
                    OnlineFeaturesSettingsSection(
                        settings = settings,
                        isDarkTheme = isDarkTheme,
                        pulseIfEnabled = { pulseIfEnabled() },
                        onRequestToggleOnlineMaster = { enabled ->
                            if (enabled && !settings.onlineConsentAccepted) {
                                showOnlineConsentDialog = true
                            } else {
                                onSetOnlineFeaturesEnabled(enabled)
                            }
                        },
                        onSelectOnlineLocationPrecision = onSelectOnlineLocationPrecision,
                        onSelectMapProvider = onSelectMapProvider,
                        onOpenDataVerification = onOpenDataVerification,
                        onClearOnlineResults = {
                            onClearOnlineResults()
                            coroutineScope.launch { snackbarHostState.showSnackbar(clearedOnlineResultsMessage) }
                        },
                    )
                }
                item(key = "appearance") {
                    AppearanceSettingsSection(
                        settings = settings,
                        isDarkTheme = isDarkTheme,
                        pulseIfEnabled = { pulseIfEnabled() },
                        onOpenChoiceSheet = { activeSheet = it },
                        onSetDynamicColor = onSetDynamicColor,
                    )
                }
                item(key = "compass") {
                    CompassSettingsSection(
                        settings = settings,
                        isDarkTheme = isDarkTheme,
                        pulseIfEnabled = ::pulseIfEnabled,
                        onOpenChoiceSheet = { activeSheet = it },
                        onSelectNorthMode = onSelectNorthMode,
                        onSetQiblaToleranceDegrees = onSetQiblaToleranceDegrees,
                        onSetMagneticInterferenceWarningEnabled = onSetMagneticInterferenceWarningEnabled,
                        onSetShowHeadingWarningBanner = onSetShowHeadingWarningBanner,
                        onSelectInterferenceSensitivity = onSelectInterferenceSensitivity,
                        onSelectHapticStrength = onSelectHapticStrength,
                        onSetShowSensorStatusCard = onSetShowSensorStatusCard,
                        onSetShowDeclinationCard = onSetShowDeclinationCard,
                        onSetShowGpsCard = onSetShowGpsCard,
                        onSetShowTripCard = onSetShowTripCard,
                        onSetShowQiblaMarker = onSetShowQiblaMarker,
                        onSetShowSunMoonMarkers = onSetShowSunMoonMarkers,
                        onSetKeepScreenOn = onSetKeepScreenOn,
                        onCalibrateNow = onCalibrateNow,
                        onSetUseCompassMagnetometerBias = onSetUseCompassMagnetometerBias,
                        onSelectLocationSourceMode = onSelectLocationSourceMode,
                    )
                }
                item(key = "calibration") {
                    CalibrationSettingsSection(
                        settings = settings,
                        isDarkTheme = isDarkTheme,
                        pulseIfEnabled = { pulseIfEnabled() },
                        onCalibrateCompassNow = onCalibrateNow,
                        onClearCompassCalibration = onClearCompassCalibration,
                        onClearArAlignment = onClearArAlignment,
                        onClearLevelCalibration = onClearLevelCalibration,
                        onResetAllCalibrations = onResetAllCalibrations,
                    )
                }
                item(key = "units") {
                    UnitsSettingsSection(
                        settings = settings,
                        isDarkTheme = isDarkTheme,
                        pulseIfEnabled = { pulseIfEnabled() },
                        onSelectDistanceUnit = onSelectDistanceUnit,
                        onSelectAltitudeUnit = onSelectAltitudeUnit,
                        onSelectCoordinateFormat = onSelectCoordinateFormat,
                        onSelectTimeFormat = onSelectTimeFormat,
                        onSelectSpeedUnit = onSelectSpeedUnit,
                    )
                }
                item(key = "trip") {
                    TripSettingsSection(
                        settings = settings,
                        isDarkTheme = isDarkTheme,
                        pulseIfEnabled = { pulseIfEnabled() },
                        onOpenChoiceSheet = { activeSheet = it },
                        onSetKeepScreenOnDuringTrip = onSetKeepScreenOnDuringTrip,
                    )
                }
                item(key = "backtrack") {
                    BacktrackSettingsSection(
                        settings = settings,
                        isDarkTheme = isDarkTheme,
                        context = context,
                        pulseIfEnabled = { pulseIfEnabled() },
                        authenticateThen = ::authenticateThen,
                        onOpenChoiceSheet = { activeSheet = it },
                        onSetShowBacktrackCard = onSetShowBacktrackCard,
                        onSetBacktrackDefaultReturnMode = onSetBacktrackDefaultReturnMode,
                        onSetBacktrackWaypointHapticsEnabled = onSetBacktrackWaypointHapticsEnabled,
                        onRequestDeleteAllBacktrack = { showDeleteAllBacktrackDialog = true },
                    )
                }
                item(key = "metal") {
                    MetalDetectorSettingsSection(
                        settings = settings,
                        isDarkTheme = isDarkTheme,
                        pulseIfEnabled = { pulseIfEnabled() },
                        onOpenChoiceSheet = { activeSheet = it },
                        onSelectMetalDetectorSensitivity = onSelectMetalDetectorSensitivity,
                        onSelectMetalDetectorDefaultMode = onSelectMetalDetectorDefaultMode,
                        onSelectMetalDetectorAudioStyle = onSelectMetalDetectorAudioStyle,
                        onSetMetalDetectorHapticsEnabled = onSetMetalDetectorHapticsEnabled,
                        onClearMetalDetectorSensorBias = onClearMetalDetectorSensorBias,
                        onShowClearedMetalCalibrationSnackbar = {
                            coroutineScope.launch { snackbarHostState.showSnackbar(clearedMetalCalibrationMessage) }
                        },
                    )
                }
                item(key = "vibration") {
                    VibrationSettingsSection(
                        settings = settings,
                        isDarkTheme = isDarkTheme,
                        pulseIfEnabled = { pulseIfEnabled() },
                        onOpenChoiceSheet = { activeSheet = it },
                        onSelectVibrationDefaultMode = onSelectVibrationDefaultMode,
                        onSelectVibrationUnit = onSelectVibrationUnit,
                        onSetVibrationFftWindowSize = onSetVibrationFftWindowSize,
                        onSetVibrationTriggerThresholdMps2 = onSetVibrationTriggerThresholdMps2,
                        onSelectVibrationAlertMode = onSelectVibrationAlertMode,
                        onSetVibrationKeepScreenOn = onSetVibrationKeepScreenOn,
                    )
                }
                item(key = "sky") {
                    SkyMapSettingsSection(
                        settings = settings,
                        isDarkTheme = isDarkTheme,
                        pulseIfEnabled = { pulseIfEnabled() },
                        onSetSkyMagnitudeLimit = onSetSkyMagnitudeLimit,
                        onSelectSkyLabelDensity = onSelectSkyLabelDensity,
                        onSelectSkyNamesLanguage = onSelectSkyNamesLanguage,
                        onSetSkyShowConstellationLines = onSetSkyShowConstellationLines,
                        onSetSkyShowConstellationLabels = onSetSkyShowConstellationLabels,
                        onSetSkyShowStarLabels = onSetSkyShowStarLabels,
                        onSetSkyShowPlanets = onSetSkyShowPlanets,
                        onSetSkyShowSunMoon = onSetSkyShowSunMoon,
                        onSetSkyShowDsos = onSetSkyShowDsos,
                        onSetSkyShowMeteorShowers = onSetSkyShowMeteorShowers,
                        onSetSkyShowHorizon = onSetSkyShowHorizon,
                        onSetSkyShowEquator = onSetSkyShowEquator,
                        onSetSkyShowEcliptic = onSetSkyShowEcliptic,
                        onSetSkyShowRaDecGrid = onSetSkyShowRaDecGrid,
                        onSetSkyShowAltAzGrid = onSetSkyShowAltAzGrid,
                        onSetSkyShowMilkyWay = onSetSkyShowMilkyWay,
                        onSetSkyNightVisionRed = onSetSkyNightVisionRed,
                        onSetSkySensorModeDefault = onSetSkySensorModeDefault,
                        onSelectSkySensorSmoothing = onSelectSkySensorSmoothing,
                        onSetSkyDefaultFovDeg = onSetSkyDefaultFovDeg,
                        onSelectSkyTimelapseSpeed = onSelectSkyTimelapseSpeed,
                    )
                }
                item(key = "planner") {
                    PlannerSettingsSection(
                        settings = settings,
                        isDarkTheme = isDarkTheme,
                        pulseIfEnabled = { pulseIfEnabled() },
                        onSetPlannerDefaultToleranceDeg = onSetPlannerDefaultToleranceDeg,
                        onSetPlannerDefaultObserverHeightMeters = onSetPlannerDefaultObserverHeightMeters,
                        onSetPlannerRefractionEnabled = onSetPlannerRefractionEnabled,
                        onSetPlannerDefaultDateRangeDays = onSetPlannerDefaultDateRangeDays,
                        onSelectTimeFormat = onSelectTimeFormat,
                    )
                }
                item(key = "panchang_prayer") {
                    PanchangAndPrayerSettingsSection(
                        settings = settings,
                        isDarkTheme = isDarkTheme,
                        pulseIfEnabled = { pulseIfEnabled() },
                        onSelectAyanamsa = onSelectPanchangAyanamsa,
                        onSelectMonthSystem = onSelectPanchangMonthSystem,
                        onSelectYearSystem = onSelectPanchangYearSystem,
                        onSelectNamesLanguage = onSelectPanchangNamesLanguage,
                        onSelectCityId = onSelectPanchangCityId,
                        onSelectPrayerMethod = onSelectPrayerMethod,
                        onSelectAsrSchool = onSelectPrayerAsrSchool,
                        onSelectHighLatRule = onSelectPrayerHighLatRule,
                        onSetPrayerAdjustments = onSetPrayerAdjustments,
                        onSetHijriAdjustmentDays = onSetHijriAdjustmentDays,
                        onSetPrayerRemindersEnabled = onSetPrayerRemindersEnabled,
                        onSetRahuKaalReminderEnabled = onSetRahuKaalReminderEnabled,
                        onSetShowPanchangSummaryCard = onSetShowPanchangSummaryCard,
                        onSelectTimeFormat = onSelectTimeFormat,
                        onApplyRegionalPreset = onApplyPanchangRegionalPreset,
                        onSelectDishashoolTolerance = onSelectDishashoolTolerance,
                        onSetShowChandraVasa = onSetShowChandraVasa,
                        onSetShowDishashoolOnDial = onSetShowDishashoolOnDial,
                        onSetShowDishashoolRemedies = onSetShowDishashoolRemedies,
                        onSetShowDevanagariNames = onSetShowDevanagariNames,
                    )
                }
                item(key = "about") {
                    AboutSettingsSection(
                        isDarkTheme = isDarkTheme,
                        onRequestResetDefaults = { showResetConfirmation = true },
                        onOpenAboutScreen = onOpenAboutScreen,
                        onOpenAboutAccuracy = { showAboutAccuracyDialog = true },
                        onOpenSelfCheck = { showSelfCheckDialog = true },
                        onOpenDiagnostics = onOpenDiagnostics,
                    )
                }
            }
        }
    }

    SettingsSheetsAndDialogsHost(
        settings = settings,
        context = context,
        activeSheet = activeSheet,
        showNoScreenLockDialog = showNoScreenLockDialog,
        showResetConfirmation = showResetConfirmation,
        showDeleteAllPlacesDialog = showDeleteAllPlacesDialog,
        showDeleteAllBacktrackDialog = showDeleteAllBacktrackDialog,
        showEraseAllDataDialog = showEraseAllDataDialog,
        snackbarHostState = snackbarHostState,
        coroutineScope = coroutineScope,
        pulseIfEnabled = { pulseIfEnabled() },
        onDismissSheet = { activeSheet = null },
        onSelectTheme = onSelectTheme,
        onSelectSmoothing = onSelectSmoothing,
        onSelectVerticalMode = onSelectVerticalMode,
        onSetTripMaxAccuracyMeters = onSetTripMaxAccuracyMeters,
        onSetBacktrackSpacingMeters = onSetBacktrackSpacingMeters,
        onSetBacktrackMinAccuracyMeters = onSetBacktrackMinAccuracyMeters,
        onSetBacktrackAutoStop = onSetBacktrackAutoStop,
        onSetMetalDetectorGraphWindowSeconds = onSetMetalDetectorGraphWindowSeconds,
        onSetVibrationGraphWindowSeconds = onSetVibrationGraphWindowSeconds,
        onSetAppLockTimeout = onSetAppLockTimeout,
        onSetScreenshotProtection = onSetScreenshotProtection,
        onSetSharedCoordinatePrecision = onSetSharedCoordinatePrecision,
        onDismissNoScreenLock = { showNoScreenLockDialog = false },
        onResetToDefaults = onResetToDefaults,
        onDismissResetConfirmation = { showResetConfirmation = false },
        onDeleteAllSavedPlaces = onDeleteAllSavedPlaces,
        onDismissDeleteAllPlaces = { showDeleteAllPlacesDialog = false },
        onDeleteAllBacktrackPaths = onDeleteAllBacktrackPaths,
        onDismissDeleteAllBacktrack = { showDeleteAllBacktrackDialog = false },
        onEraseAllAppData = onEraseAllAppData,
        onDismissEraseAllData = { showEraseAllDataDialog = false },
        onNavigateBack = onNavigateBack,
    )

    if (showAboutAccuracyDialog) {
        AboutAccuracyDialog(onDismiss = { showAboutAccuracyDialog = false })
    }
    if (showSelfCheckDialog) {
        AccuracySelfCheckDialog(
            isDarkTheme = isDarkTheme,
            onDismiss = { showSelfCheckDialog = false },
        )
    }
    if (showOnlineConsentDialog) {
        com.compass.app.ui.online.OnlineConsentDialog(
            onAccept = {
                showOnlineConsentDialog = false
                onAcceptOnlineConsentAndEnable()
            },
            onDecline = { showOnlineConsentDialog = false },
        )
    }
}
