package com.example

import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.view.WindowManager
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.window.SecureFlagPolicy
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.sensors.SensorAccuracy
import com.example.ui.CompassScreen
import com.example.ui.CompassTab
import com.example.ui.CompassViewModel
import com.example.ui.MetalDetectorScreen
import com.example.ui.OnboardingScreen
import com.example.ui.SettingsScreen
import com.example.ui.VibrationMeterScreen
import com.example.ui.sky.SkyMapScreen
import com.example.ui.components.AppLockGateScreen
import com.example.ui.components.CalibrationBottomSheet
import com.example.ui.components.DeviceCredentialBridge
import com.example.ui.components.LocalSecureFlagPolicy
import com.example.ui.components.canAuthenticateAppLock
import com.example.ui.theme.CompassTheme
import com.example.ui.theme.resolveIsDarkTheme
import com.example.utils.AppErrorReporter
import com.example.utils.AppLockManager
import com.example.utils.DebugErrorBanner
import com.example.utils.LocalPermissionRevision
import com.example.utils.PermissionManager
import com.example.utils.VibrationCsvExportBridge
import com.example.widget.CompassWidget
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

private const val ROUTE_COMPASS = "compass"
private const val ROUTE_SETTINGS = "settings"
private const val ROUTE_METAL_DETECTOR = "metal_detector"
private const val ROUTE_VIBRATION_METER = "vibration_meter"
private const val ROUTE_SKY_MAP = "sky_map"

class MainActivity : FragmentActivity() {

    private val _permissionRevision = MutableStateFlow(0)
    val permissionRevision: StateFlow<Int> = _permissionRevision.asStateFlow()

    private val _resumeRevision = MutableStateFlow(0)

    private val viewModel: CompassViewModel by viewModels {
        CompassViewModel.Factory.fromContext(
            context = applicationContext,
            onWidgetHeadingSaved = {
                runCatching {
                    CompassWidget.updateAllInstances(applicationContext)
                }.onFailure { err ->
                    AppErrorReporter.recordError("Widget", err)
                }
            },
        )
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        runCatching { installSplashScreen() }
        super.onCreate(savedInstanceState)
        runCatching { enableEdgeToEdge() }
        if (savedInstanceState == null) {
            handleLaunchShortcut(intent)
        }

        setContent {
            val currentPermissionRevision by permissionRevision.collectAsStateWithLifecycle()
            val currentResumeRevision by _resumeRevision.collectAsStateWithLifecycle()
            val settings by viewModel.settings.collectAsStateWithLifecycle()
            val isSettingsInitialized by viewModel.isSettingsInitialized.collectAsStateWithLifecycle()
            val isAppLocked by viewModel.isAppLocked.collectAsStateWithLifecycle()
            val shouldAutoPromptLock by viewModel.shouldAutoPromptLock.collectAsStateWithLifecycle()
            val hasCompletedOnboarding by viewModel.hasCompletedOnboarding.collectAsStateWithLifecycle()
            val selectedTab by viewModel.selectedTab.collectAsStateWithLifecycle()
            val isQiblaEnabled by viewModel.isQiblaEnabled.collectAsStateWithLifecycle()
            val isSunMoonEnabled by viewModel.isSunMoonEnabled.collectAsStateWithLifecycle()
            val isVastuEnabled by viewModel.isVastuEnabled.collectAsStateWithLifecycle()
            val markedPlotDirection by viewModel.markedPlotDirection.collectAsStateWithLifecycle()
            val tripState by viewModel.tripState.collectAsStateWithLifecycle()
            val declinationDegrees by viewModel.declinationDegrees.collectAsStateWithLifecycle()
            val waypointsState by viewModel.waypointsState.collectAsStateWithLifecycle()
            val selectedTargetId by viewModel.selectedTargetId.collectAsStateWithLifecycle()
            val targetWaypoint by viewModel.targetWaypoint.collectAsStateWithLifecycle()
            val lockedBearingDegrees by viewModel.lockedBearingDegrees.collectAsStateWithLifecycle()
            val showCalibrationPrompt by viewModel.showCalibrationPrompt.collectAsStateWithLifecycle()
            val calibratedConfirmationCount by viewModel.calibratedConfirmationCount.collectAsStateWithLifecycle()
            val backtrackPathsState by viewModel.backtrackPathsState.collectAsStateWithLifecycle()
            val backtrackRecordingSnapshot by viewModel.backtrackRecordingSnapshot.collectAsStateWithLifecycle()
            val stoppedBacktrackSession by viewModel.stoppedBacktrackSession.collectAsStateWithLifecycle()
            val backtrackGuideState by viewModel.backtrackGuideState.collectAsStateWithLifecycle()
            val backtrackSaveFullPrompt by viewModel.backtrackSaveFullPrompt.collectAsStateWithLifecycle()

            val navController = rememberNavController()
            val navBackStackEntry by navController.currentBackStackEntryAsState()
            val isSettingsOnTop = navBackStackEntry?.destination?.route == ROUTE_SETTINGS

            var isCompassSensitiveSheetOpen by remember { mutableStateOf(false) }
            var showCalibrationFromSettings by remember { mutableStateOf(false) }
            var latestObservedAccuracy by remember { mutableStateOf(SensorAccuracy.MEDIUM) }

            val deviceCanLock = remember(currentResumeRevision) {
                canAuthenticateAppLock(this@MainActivity)
            }
            val isFullLockScreen = isSettingsInitialized &&
                AppLockManager.isFullAppLocked(
                    appLockEnabled = settings.appLockEnabled,
                    scope = settings.appLockScope,
                    isLocked = isAppLocked,
                ) &&
                deviceCanLock
            val isPlacesLocked = AppLockManager.isPlacesLocked(
                appLockEnabled = settings.appLockEnabled,
                isLocked = isAppLocked,
            ) && deviceCanLock
            val isShareLocked = AppLockManager.isShareLocked(
                appLockEnabled = settings.appLockEnabled,
                isLocked = isAppLocked,
            ) && deviceCanLock

            val isSensitiveSurfaceVisible = hasCompletedOnboarding == true && (
                (!isSettingsOnTop && (
                    selectedTab == CompassTab.PLACES ||
                        tripState.isRunning ||
                        tripState.hasStarted ||
                        backtrackRecordingSnapshot.isRecording ||
                        stoppedBacktrackSession != null ||
                        backtrackGuideState != null
                    )) ||
                    isCompassSensitiveSheetOpen
                )

            val isScreenProtectionActive = AppLockManager.shouldApplyFlagSecure(
                protection = settings.screenshotProtection,
                isLockScreenVisible = isFullLockScreen,
                isSensitiveSurfaceVisible = isSensitiveSurfaceVisible,
            )

            // Apply FLAG_SECURE & recent-apps thumbnail concealment immediately whenever policy changes
            DisposableEffect(isScreenProtectionActive) {
                runCatching {
                    if (isScreenProtectionActive) {
                        window?.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
                    } else {
                        window?.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
                    }
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        setRecentsScreenshotEnabled(!isScreenProtectionActive)
                    }
                }.onFailure { err ->
                    AppErrorReporter.recordError("WindowFlags", err)
                }
                onDispose { }
            }

            val isDarkTheme = resolveIsDarkTheme(settings.theme)
            val secureFlagPolicy = if (isScreenProtectionActive) {
                SecureFlagPolicy.SecureOn
            } else {
                SecureFlagPolicy.Inherit
            }

            CompositionLocalProvider(
                LocalPermissionRevision provides currentPermissionRevision,
                LocalSecureFlagPolicy provides secureFlagPolicy,
            ) {
                CompassTheme(
                    darkTheme = isDarkTheme,
                    dynamicColor = settings.dynamicColor,
                ) {
                    Column(modifier = Modifier.fillMaxSize()) {
                        DebugErrorBanner(modifier = Modifier.statusBarsPadding())

                        Box(modifier = Modifier.weight(1f)) {
                            when {
                                !isSettingsInitialized || hasCompletedOnboarding == null -> {
                                    Surface(
                                        modifier = Modifier.fillMaxSize(),
                                        color = MaterialTheme.colorScheme.background,
                                    ) {
                                        Box(modifier = Modifier.fillMaxSize())
                                    }
                                }

                                isFullLockScreen -> {
                                    AppLockGateScreen(
                                        shouldAutoPrompt = shouldAutoPromptLock,
                                        onAutoPromptConsumed = viewModel::markLockPromptTriggered,
                                        onPromptActiveChanged = viewModel::setBiometricPromptActive,
                                        onUnlocked = viewModel::unlockApp,
                                    )
                                }

                                hasCompletedOnboarding == false -> {
                                    OnboardingScreen(
                                        onCompleteOnboarding = viewModel::completeOnboarding,
                                        permissionRevision = currentPermissionRevision,
                                    )
                                }

                                else -> {
                                    NavHost(
                                        navController = navController,
                                        startDestination = ROUTE_COMPASS,
                                        enterTransition = { EnterTransition.None },
                                        exitTransition = { ExitTransition.None },
                                    ) {
                                        composable(ROUTE_COMPASS) {
                                            CompassScreen(
                                                selectedTab = selectedTab,
                                                isDarkTheme = isDarkTheme,
                                                settings = settings,
                                                isQiblaEnabled = isQiblaEnabled,
                                                isSunMoonEnabled = isSunMoonEnabled,
                                                isVastuEnabled = isVastuEnabled,
                                                markedPlotDirection = markedPlotDirection,
                                                tripState = tripState,
                                                declinationDegrees = declinationDegrees,
                                                waypointsState = waypointsState,
                                                selectedTargetId = selectedTargetId,
                                                targetWaypoint = targetWaypoint,
                                                lockedBearingDegrees = lockedBearingDegrees,
                                                showCalibrationPrompt = showCalibrationPrompt,
                                                calibratedConfirmationCount = calibratedConfirmationCount,
                                                onSelectTab = viewModel::selectTab,
                                                onSetNorthMode = viewModel::setNorthMode,
                                                onToggleQibla = viewModel::toggleQibla,
                                                onToggleSunMoon = viewModel::toggleSunMoon,
                                                onToggleVastu = viewModel::toggleVastu,
                                                onMarkPlotDirection = viewModel::markPlotDirection,
                                                onClearPlotDirection = viewModel::clearPlotDirection,
                                                onStartTrip = { viewModel.startTrip() },
                                                onPauseTrip = { viewModel.pauseTrip() },
                                                onResetTrip = viewModel::resetTrip,
                                                onTripTick = viewModel::onTripTick,
                                                onSelectSpeedUnit = viewModel::setSpeedUnit,
                                                onSetKeepScreenOnDuringTrip = viewModel::setKeepScreenOnDuringTrip,
                                                onDismissShareLocationNoticeForever = {
                                                    viewModel.setShowShareLocationNotice(false)
                                                },
                                                isPlacesLocked = isPlacesLocked,
                                                isShareLocked = isShareLocked,
                                                onPromptActiveChanged = viewModel::setBiometricPromptActive,
                                                onUnlocked = viewModel::unlockApp,
                                                onSensitiveSurfaceChanged = { _, isSheetOpen ->
                                                    isCompassSensitiveSheetOpen = isSheetOpen
                                                },
                                                onToggleBearingLock = viewModel::toggleBearingLock,
                                                onClearBearingLock = viewModel::clearBearingLock,
                                                onAddWaypoint = viewModel::addWaypoint,
                                                onRenameWaypoint = viewModel::renameWaypoint,
                                                onDeleteWaypoint = viewModel::deleteWaypoint,
                                                onSelectTargetWaypoint = viewModel::selectTargetWaypoint,
                                                onResetSavedPlaces = viewModel::resetSavedPlaces,
                                                onOpenSettings = {
                                                    runCatching {
                                                        if (navController.currentDestination?.route != ROUTE_SETTINGS) {
                                                            navController.navigate(ROUTE_SETTINGS)
                                                        }
                                                    }
                                                },
                                                onOpenCalibrationManually = viewModel::openCalibrationManually,
                                                onDismissCalibration = viewModel::dismissCalibration,
                                                onSensorAccuracyObserved = { accuracy, nowMs ->
                                                    latestObservedAccuracy = accuracy
                                                    viewModel.onSensorAccuracyObserved(accuracy, nowMs)
                                                },
                                                onLocationStatusChanged = viewModel::onLocationStatusChanged,
                                                onHeadingObserved = viewModel::onHeadingObserved,
                                                backtrackPathsState = backtrackPathsState,
                                                backtrackRecordingSnapshot = backtrackRecordingSnapshot,
                                                stoppedBacktrackSession = stoppedBacktrackSession,
                                                backtrackGuideState = backtrackGuideState,
                                                backtrackSaveFullPrompt = backtrackSaveFullPrompt,
                                                onMarkBacktrackWarningShown = viewModel::markBacktrackWarningShown,
                                                onSetShowBacktrackCard = viewModel::setShowBacktrackCard,
                                                onStartBacktrackGuideFromPath = viewModel::startBacktrackGuideFromPath,
                                                onStartBacktrackGuideFromUnkept = viewModel::startBacktrackGuideFromUnkept,
                                                onSetBacktrackReturnMode = viewModel::setBacktrackReturnMode,
                                                onStopBacktrackGuide = viewModel::stopBacktrackGuide,
                                                onSaveUnkeptBacktrackPath = viewModel::saveUnkeptBacktrackPath,
                                                onConfirmReplaceOldestBacktrackPath = viewModel::confirmReplaceOldestBacktrackPath,
                                                onDismissBacktrackSaveFullPrompt = viewModel::dismissBacktrackSaveFullPrompt,
                                                onDiscardUnkeptBacktrackSession = viewModel::discardUnkeptBacktrackSession,
                                                onDismissBacktrackStopReason = viewModel::dismissBacktrackStopReason,
                                                onDeleteBacktrackPath = viewModel::deleteBacktrackPath,
                                                onDeleteAllBacktrackPaths = viewModel::deleteAllBacktrackPaths,
                                                onOpenMetalDetector = {
                                                    runCatching {
                                                        if (navController.currentDestination?.route != ROUTE_METAL_DETECTOR) {
                                                            navController.navigate(ROUTE_METAL_DETECTOR)
                                                        }
                                                    }
                                                },
                                                onOpenVibrationMeter = {
                                                    runCatching {
                                                        if (navController.currentDestination?.route != ROUTE_VIBRATION_METER) {
                                                            navController.navigate(ROUTE_VIBRATION_METER)
                                                        }
                                                    }
                                                },
                                                onOpenSkyMap = {
                                                    runCatching {
                                                        if (navController.currentDestination?.route != ROUTE_SKY_MAP) {
                                                            navController.navigate(ROUTE_SKY_MAP)
                                                        }
                                                    }
                                                },
                                            )
                                        }

                                        composable(ROUTE_METAL_DETECTOR) {
                                            MetalDetectorScreen(
                                                settings = settings,
                                                isDarkTheme = isDarkTheme,
                                                onNavigateBack = { runCatching { navController.popBackStack() } },
                                                onSelectSensitivity = viewModel::setMetalDetectorSensitivity,
                                                onSelectAudioStyle = viewModel::setMetalDetectorAudioStyle,
                                                onSetHapticsEnabled = viewModel::setMetalDetectorHapticsEnabled,
                                                onSaveSensorBias = viewModel::saveMetalDetectorSensorBias,
                                                onClearSensorBias = viewModel::clearMetalDetectorSensorBias,
                                                onDismissLimitsInfoForever = viewModel::markMetalDetectorInfoShown,
                                            )
                                        }

                                        composable(ROUTE_VIBRATION_METER) {
                                            VibrationMeterScreen(
                                                settings = settings,
                                                isDarkTheme = isDarkTheme,
                                                onNavigateBack = { runCatching { navController.popBackStack() } },
                                                onSelectUnit = viewModel::setVibrationUnit,
                                                onSetKeepScreenOn = viewModel::setVibrationKeepScreenOn,
                                            )
                                        }

                                        composable(ROUTE_SKY_MAP) {
                                            SkyMapScreen(
                                                viewModel = viewModel,
                                                onNavigateBack = { runCatching { navController.popBackStack() } },
                                                onOpenSettings = {
                                                    runCatching {
                                                        if (navController.currentDestination?.route != ROUTE_SETTINGS) {
                                                            navController.navigate(ROUTE_SETTINGS)
                                                        }
                                                    }
                                                },
                                            )
                                        }

                                        composable(ROUTE_SETTINGS) {
                                            SettingsScreen(
                                                settings = settings,
                                                onNavigateBack = { runCatching { navController.popBackStack() } },
                                                onSelectTheme = viewModel::setTheme,
                                                onSetDynamicColor = viewModel::setDynamicColor,
                                                onSelectNorthMode = viewModel::setNorthMode,
                                                onSelectSmoothing = viewModel::setHeadingSmoothing,
                                                onSelectVerticalMode = viewModel::setVerticalMode,
                                                onSetKeepScreenOn = viewModel::setKeepScreenOn,
                                                onSelectDistanceUnit = viewModel::setDistanceUnit,
                                                onSelectAltitudeUnit = viewModel::setAltitudeUnit,
                                                onSelectCoordinateFormat = viewModel::setCoordinateFormat,
                                                onSetHapticsEnabled = viewModel::setHapticsEnabled,
                                                onResetToDefaults = viewModel::resetSettingsToDefaults,
                                                onSetAppLockEnabled = viewModel::setAppLockEnabled,
                                                onSetAppLockTimeout = viewModel::setAppLockTimeout,
                                                onSetAppLockScope = viewModel::setAppLockScope,
                                                onSetScreenshotProtection = viewModel::setScreenshotProtection,
                                                onSetHideInRecents = viewModel::setHideInRecents,
                                                onSetPrivacyModeEnabled = viewModel::setPrivacyModeEnabled,
                                                onSetSharedCoordinatePrecision = viewModel::setSharedCoordinatePrecision,
                                                onSetShowShareLocationNotice = viewModel::setShowShareLocationNotice,
                                                onSelectSpeedUnit = viewModel::setSpeedUnit,
                                                onSelectTimeFormat = viewModel::setTimeFormat,
                                                onSelectHapticStrength = viewModel::setHapticStrength,
                                                onSetKeepScreenOnDuringTrip = viewModel::setKeepScreenOnDuringTrip,
                                                onSetTripMaxAccuracyMeters = viewModel::setTripMaxAccuracyMeters,
                                                onSetQiblaToleranceDegrees = viewModel::setQiblaToleranceDegrees,
                                                onSetMagneticInterferenceWarningEnabled =
                                                    viewModel::setMagneticInterferenceWarningEnabled,
                                                onSelectInterferenceSensitivity = viewModel::setInterferenceSensitivity,
                                                onSetShowSensorStatusCard = viewModel::setShowSensorStatusCard,
                                                onSetShowDeclinationCard = viewModel::setShowDeclinationCard,
                                                onSetShowGpsCard = viewModel::setShowGpsCard,
                                                onSetShowTripCard = viewModel::setShowTripCard,
                                                onSetShowQiblaMarker = viewModel::setShowQiblaMarker,
                                                onSetShowSunMoonMarkers = viewModel::setShowSunMoonMarkers,
                                                onPromptActiveChanged = viewModel::setBiometricPromptActive,
                                                onDeleteAllSavedPlaces = viewModel::resetSavedPlaces,
                                                onEraseAllAppData = viewModel::eraseAllAppData,
                                                onCalibrateNow = { showCalibrationFromSettings = true },
                                                onSetBacktrackSpacingMeters = viewModel::setBacktrackSpacingMeters,
                                                onSetBacktrackMinAccuracyMeters = viewModel::setBacktrackMinAccuracyMeters,
                                                onSetBacktrackDefaultReturnMode = viewModel::setBacktrackDefaultReturnMode,
                                                onSetBacktrackAutoStop = viewModel::setBacktrackAutoStop,
                                                onSetBacktrackWaypointHapticsEnabled = viewModel::setBacktrackWaypointHapticsEnabled,
                                                onSetShowBacktrackCard = viewModel::setShowBacktrackCard,
                                                onDeleteAllBacktrackPaths = viewModel::deleteAllBacktrackPaths,
                                                onSelectMetalDetectorSensitivity = viewModel::setMetalDetectorSensitivity,
                                                onSelectMetalDetectorDefaultMode = viewModel::setMetalDetectorDefaultMode,
                                                onSelectMetalDetectorAudioStyle = viewModel::setMetalDetectorAudioStyle,
                                                onSetMetalDetectorHapticsEnabled = viewModel::setMetalDetectorHapticsEnabled,
                                                onSetMetalDetectorGraphWindowSeconds = viewModel::setMetalDetectorGraphWindowSeconds,
                                                onClearMetalDetectorSensorBias = viewModel::clearMetalDetectorSensorBias,
                                                onSelectVibrationDefaultMode = viewModel::setVibrationDefaultMode,
                                                onSelectVibrationUnit = viewModel::setVibrationUnit,
                                                onSetVibrationGraphWindowSeconds = viewModel::setVibrationGraphWindowSeconds,
                                                onSetVibrationFftWindowSize = viewModel::setVibrationFftWindowSize,
                                                onSetVibrationTriggerThresholdMps2 = viewModel::setVibrationTriggerThresholdMps2,
                                                onSelectVibrationAlertMode = viewModel::setVibrationAlertMode,
                                                onSetVibrationKeepScreenOn = viewModel::setVibrationKeepScreenOn,
                                                onSetSkyMagnitudeLimit = viewModel::setSkyMagnitudeLimit,
                                                onSelectSkyLabelDensity = viewModel::setSkyLabelDensity,
                                                onSelectSkyNamesLanguage = viewModel::setSkyNamesLanguage,
                                                onSetSkyShowConstellationLines = viewModel::setSkyShowConstellationLines,
                                                onSetSkyShowConstellationLabels = viewModel::setSkyShowConstellationLabels,
                                                onSetSkyShowStarLabels = viewModel::setSkyShowStarLabels,
                                                onSetSkyShowPlanets = viewModel::setSkyShowPlanets,
                                                onSetSkyShowSunMoon = viewModel::setSkyShowSunMoon,
                                                onSetSkyShowDsos = viewModel::setSkyShowDsos,
                                                onSetSkyShowMeteorShowers = viewModel::setSkyShowMeteorShowers,
                                                onSetSkyShowHorizon = viewModel::setSkyShowHorizon,
                                                onSetSkyShowEquator = viewModel::setSkyShowEquator,
                                                onSetSkyShowEcliptic = viewModel::setSkyShowEcliptic,
                                                onSetSkyShowRaDecGrid = viewModel::setSkyShowRaDecGrid,
                                                onSetSkyShowAltAzGrid = viewModel::setSkyShowAltAzGrid,
                                                onSetSkyShowMilkyWay = viewModel::setSkyShowMilkyWay,
                                                onSetSkyNightVisionRed = viewModel::setSkyNightVisionRed,
                                                onSetSkySensorModeDefault = viewModel::setSkySensorModeDefault,
                                                onSelectSkySensorSmoothing = viewModel::setSkySensorSmoothing,
                                                onSetSkyDefaultFovDeg = viewModel::setSkyDefaultFovDeg,
                                                onSelectSkyTimelapseSpeed = viewModel::setSkyTimelapseSpeed,
                                            )
                                        }
                                    }

                                    if (showCalibrationFromSettings && isSettingsOnTop) {
                                        CalibrationBottomSheet(
                                            accuracy = latestObservedAccuracy,
                                            isDarkTheme = isDarkTheme,
                                            onDismiss = { showCalibrationFromSettings = false },
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<String>,
        grantResults: IntArray,
    ) {
        runCatching {
            super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        }.onFailure { err ->
            AppErrorReporter.recordError("PermissionsResult", err)
        }
        _permissionRevision.update { it + 1 }
        PermissionManager.notifyPermissionsUpdated()
    }

    @Deprecated("Required for API 24-29 KeyguardManager confirm credential fallback")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        val handledCredential = DeviceCredentialBridge.onActivityResult(requestCode, resultCode)
        val handledCsvExport = if (!handledCredential) {
            VibrationCsvExportBridge.onActivityResult(this, requestCode, resultCode, data)
        } else {
            false
        }
        if (!handledCredential && !handledCsvExport) {
            super.onActivityResult(requestCode, resultCode, data)
        }
    }

    override fun onStart() {
        super.onStart()
        runCatching {
            viewModel.onAppForegrounded(SystemClock.elapsedRealtime())
        }
    }

    override fun onResume() {
        super.onResume()
        _resumeRevision.update { it + 1 }
    }

    override fun onStop() {
        super.onStop()
        runCatching {
            viewModel.onAppBackgrounded(
                nowElapsedMs = SystemClock.elapsedRealtime(),
                isChangingConfigurations = isChangingConfigurations,
            )
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleLaunchShortcut(intent)
    }

    private fun handleLaunchShortcut(intent: Intent?) {
        runCatching {
            val launchMode = intent?.getStringExtra(CompassViewModel.EXTRA_LAUNCH_MODE)
            viewModel.applyShortcutLaunchMode(launchMode)
        }.onFailure { err ->
            AppErrorReporter.recordError("ShortcutIntent", err)
        }
    }
}
