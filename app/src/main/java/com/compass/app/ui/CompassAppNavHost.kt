package com.compass.app.ui

import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.runtime.Composable
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import com.compass.app.data.AppSettings
import com.compass.app.data.BacktrackLoadState
import com.compass.app.data.Waypoint
import com.compass.app.data.WaypointsLoadState
import com.compass.app.location.BacktrackRecordingSnapshot
import com.compass.app.location.StoppedBacktrackSession
import com.compass.app.sensors.SensorAccuracy
import com.compass.app.ui.common.CalibrationBottomSheet
import com.compass.app.ui.compass.CompassScreen
import com.compass.app.ui.metal.MetalDetectorScreen
import com.compass.app.ui.panchang.PanchangScreen
import com.compass.app.ui.panchang.PanchangTab
import com.compass.app.ui.planner.PlannerScreen
import com.compass.app.ui.settings.SettingsScreen
import com.compass.app.ui.sky.SkyMapScreen
import com.compass.app.ui.vibration.VibrationMeterScreen
import com.compass.app.utils.AppErrorReporter
import com.compass.app.utils.TripState

internal const val ROUTE_COMPASS = "compass"
internal const val ROUTE_SETTINGS = "settings"
internal const val ROUTE_METAL_DETECTOR = "metal_detector"
internal const val ROUTE_VIBRATION_METER = "vibration_meter"
internal const val ROUTE_SKY_MAP = "sky_map"
internal const val ROUTE_PLANNER = "planner"
internal const val ROUTE_PANCHANG = "panchang"
internal const val ROUTE_NAMAZ = "namaz"
internal const val ROUTE_ABOUT = "about"
internal const val ROUTE_HEADING_DIAGNOSTICS = "heading_diagnostics"
internal const val ROUTE_VERIFY_ONLINE = "verify_online"
internal const val ROUTE_VERIFY_ONLINE_SUN = "verify_online_sun"
internal const val ROUTE_VERIFY_ONLINE_PRAYER = "verify_online_prayer"

/**
 * Navigation host connecting the primary Compass tab hub with Settings, Metal/EMF Detector,
 * Vibration Meter, Sky Map, Planner, Panchang, and Verify Data Online.
 */
@Composable
internal fun CompassAppNavHost(
    navController: NavHostController,
    viewModel: CompassViewModel,
    settings: AppSettings,
    isDarkTheme: Boolean,
    selectedTab: CompassTab,
    isQiblaEnabled: Boolean,
    isSunMoonEnabled: Boolean,
    isVastuEnabled: Boolean,
    markedPlotDirection: PlotDirectionMark?,
    tripState: TripState,
    declinationDegrees: Float?,
    waypointsState: WaypointsLoadState,
    selectedTargetId: String?,
    targetWaypoint: Waypoint?,
    lockedBearingDegrees: Float?,
    showCalibrationPrompt: Boolean,
    calibratedConfirmationCount: Int,
    backtrackPathsState: BacktrackLoadState,
    backtrackRecordingSnapshot: BacktrackRecordingSnapshot,
    stoppedBacktrackSession: StoppedBacktrackSession?,
    backtrackGuideState: BacktrackGuideSessionState?,
    backtrackSaveFullPrompt: BacktrackPendingSaveFullPrompt?,
    isPlacesLocked: Boolean,
    isShareLocked: Boolean,
    isSettingsOnTop: Boolean,
    showCalibrationFromSettings: Boolean,
    latestObservedAccuracy: SensorAccuracy,
    onCompassSensitiveSheetChanged: (Boolean) -> Unit,
    onSensorAccuracyObserved: (SensorAccuracy, Long) -> Unit,
    onOpenCalibrationFromSettings: () -> Unit,
    onDismissCalibrationFromSettings: () -> Unit,
    pendingDeepLinkRoute: String? = null,
    onDeepLinkConsumed: () -> Unit = {},
) {
    fun navigateSingleTop(route: String) {
        runCatching {
            if (navController.currentDestination?.route != route) {
                navController.navigate(route)
            }
        }.onFailure { err ->
            AppErrorReporter.recordError("Navigation", err)
        }
    }

    androidx.compose.runtime.LaunchedEffect(pendingDeepLinkRoute) {
        val targetRoute = pendingDeepLinkRoute ?: return@LaunchedEffect
        when (targetRoute) {
            ROUTE_PANCHANG, ROUTE_NAMAZ, ROUTE_SKY_MAP, ROUTE_PLANNER,
            ROUTE_METAL_DETECTOR, ROUTE_VIBRATION_METER,
            ROUTE_SETTINGS, ROUTE_ABOUT -> navigateSingleTop(targetRoute)
            ROUTE_COMPASS -> runCatching { navController.popBackStack(ROUTE_COMPASS, inclusive = false) }
        }
        onDeepLinkConsumed()
    }

    fun popBackSafely() {
        runCatching { navController.popBackStack() }
            .onFailure { err -> AppErrorReporter.recordError("NavigationBack", err) }
    }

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
                onDismissShareLocationNoticeForever = { viewModel.setShowShareLocationNotice(false) },
                isPlacesLocked = isPlacesLocked,
                isShareLocked = isShareLocked,
                onPromptActiveChanged = viewModel::setBiometricPromptActive,
                onUnlocked = viewModel::unlockApp,
                onSensitiveSurfaceChanged = { _, isSheetOpen -> onCompassSensitiveSheetChanged(isSheetOpen) },
                onToggleBearingLock = viewModel::toggleBearingLock,
                onClearBearingLock = viewModel::clearBearingLock,
                onAddWaypoint = viewModel::addWaypoint,
                onRenameWaypoint = viewModel::renameWaypoint,
                onDeleteWaypoint = viewModel::deleteWaypoint,
                onSelectTargetWaypoint = viewModel::selectTargetWaypoint,
                onResetSavedPlaces = viewModel::resetSavedPlaces,
                onOpenSettings = { navigateSingleTop(ROUTE_SETTINGS) },
                onOpenCalibrationManually = viewModel::openCalibrationManually,
                onDismissCalibration = viewModel::dismissCalibration,
                onSensorAccuracyObserved = onSensorAccuracyObserved,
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
                onOpenMetalDetector = { navigateSingleTop(ROUTE_METAL_DETECTOR) },
                onOpenVibrationMeter = { navigateSingleTop(ROUTE_VIBRATION_METER) },
                onOpenSkyMap = { navigateSingleTop(ROUTE_SKY_MAP) },
                onOpenPlanner = { navigateSingleTop(ROUTE_PLANNER) },
                onOpenPanchang = { navigateSingleTop(ROUTE_PANCHANG) },
                onOpenNamaz = { navigateSingleTop(ROUTE_NAMAZ) },
                onVerifySunTimesOnline = { navigateSingleTop(ROUTE_VERIFY_ONLINE_SUN) },
                onSaveLevelCalibration = viewModel::saveLevelCalibration,
                onClearLevelCalibration = viewModel::clearLevelCalibration,
            )
        }

        composable(ROUTE_METAL_DETECTOR) {
            MetalDetectorScreen(
                settings = settings,
                isDarkTheme = isDarkTheme,
                onNavigateBack = ::popBackSafely,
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
                onNavigateBack = ::popBackSafely,
                onSelectUnit = viewModel::setVibrationUnit,
                onSetKeepScreenOn = viewModel::setVibrationKeepScreenOn,
            )
        }

        composable(ROUTE_SKY_MAP) {
            SkyMapScreen(
                viewModel = viewModel,
                waypointsState = waypointsState,
                onNavigateBack = ::popBackSafely,
                onOpenSettings = { navigateSingleTop(ROUTE_SETTINGS) },
            )
        }

        composable(ROUTE_PLANNER) {
            PlannerScreen(
                settings = settings,
                declinationDegrees = declinationDegrees,
                waypointsState = waypointsState,
                onNavigateBack = ::popBackSafely,
                onNavigateSpotWithCompass = { name, lat, lon ->
                    viewModel.navigateToPlannerSpot(name, lat, lon)
                    popBackSafely()
                },
            )
        }

        composable(ROUTE_PANCHANG) {
            PanchangScreen(
                initialTab = PanchangTab.TODAY,
                settings = settings,
                waypointsState = waypointsState,
                targetWaypoint = targetWaypoint,
                onSetShowDishashoolOnDial = viewModel::setShowDishashoolOnDial,
                onNavigateBack = ::popBackSafely,
                onOpenSettings = { navigateSingleTop(ROUTE_SETTINGS) },
                onOpenQibla = {
                    viewModel.openQiblaCompass()
                    popBackSafely()
                },
                onVerifyPrayerTimesOnline = { navigateSingleTop(ROUTE_VERIFY_ONLINE_PRAYER) },
            )
        }

        composable(ROUTE_NAMAZ) {
            PanchangScreen(
                initialTab = PanchangTab.NAMAZ,
                settings = settings,
                waypointsState = waypointsState,
                targetWaypoint = targetWaypoint,
                onSetShowDishashoolOnDial = viewModel::setShowDishashoolOnDial,
                onNavigateBack = ::popBackSafely,
                onOpenSettings = { navigateSingleTop(ROUTE_SETTINGS) },
                onOpenQibla = {
                    viewModel.openQiblaCompass()
                    popBackSafely()
                },
                onVerifyPrayerTimesOnline = { navigateSingleTop(ROUTE_VERIFY_ONLINE_PRAYER) },
            )
        }

        composable(ROUTE_SETTINGS) {
            SettingsScreen(
                settings = settings,
                onNavigateBack = ::popBackSafely,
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
                onSetMagneticInterferenceWarningEnabled = viewModel::setMagneticInterferenceWarningEnabled,
                onSetShowHeadingWarningBanner = viewModel::setShowHeadingWarningBanner,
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
                onCalibrateNow = onOpenCalibrationFromSettings,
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
                onSetPlannerDefaultToleranceDeg = viewModel::setPlannerDefaultToleranceDeg,
                onSetPlannerDefaultObserverHeightMeters = viewModel::setPlannerDefaultObserverHeightMeters,
                onSetPlannerRefractionEnabled = viewModel::setPlannerRefractionEnabled,
                onSetPlannerDefaultDateRangeDays = viewModel::setPlannerDefaultDateRangeDays,
                onSelectPanchangAyanamsa = viewModel::setPanchangAyanamsa,
                onSelectPanchangMonthSystem = viewModel::setPanchangMonthSystem,
                onSelectPanchangYearSystem = viewModel::setPanchangYearSystem,
                onSelectPanchangNamesLanguage = viewModel::setPanchangNamesLanguage,
                onSelectPanchangCityId = viewModel::setPanchangCityId,
                onSelectPrayerMethod = viewModel::setPrayerMethod,
                onSelectPrayerAsrSchool = viewModel::setPrayerAsrSchool,
                onSelectPrayerHighLatRule = viewModel::setPrayerHighLatRule,
                onSetPrayerAdjustments = viewModel::setPrayerAdjustments,
                onSetHijriAdjustmentDays = viewModel::setHijriAdjustmentDays,
                onSetPrayerRemindersEnabled = viewModel::setPrayerRemindersEnabled,
                onSetRahuKaalReminderEnabled = viewModel::setRahuKaalReminderEnabled,
                onSetShowPanchangSummaryCard = viewModel::setShowPanchangSummaryCard,
                onApplyPanchangRegionalPreset = viewModel::applyPanchangRegionalPreset,
                onSelectDishashoolTolerance = viewModel::setDishashoolTolerance,
                onSetShowChandraVasa = viewModel::setShowChandraVasa,
                onSetShowDishashoolOnDial = viewModel::setShowDishashoolOnDial,
                onSetShowDishashoolRemedies = viewModel::setShowDishashoolRemedies,
                onSetShowDevanagariNames = viewModel::setShowDevanagariNames,
                onSetUseCompassMagnetometerBias = viewModel::setUseCompassMagnetometerBias,
                onSelectLocationSourceMode = viewModel::setLocationSourceMode,
                onSetOnlineFeaturesEnabled = viewModel::setOnlineFeaturesEnabled,
                onAcceptOnlineConsentAndEnable = viewModel::acceptOnlineConsentAndEnable,
                onSelectOnlineLocationPrecision = viewModel::setOnlineLocationPrecision,
                onSelectMapProvider = viewModel::setMapProviderPreference,
                onOpenDataVerification = { navigateSingleTop(ROUTE_VERIFY_ONLINE) },
                onClearOnlineResults = {
                    com.compass.app.AppContainer
                        .getInstance(navController.context.applicationContext)
                        .onlineVerificationEngine
                        .clearResults()
                },
                onOpenAboutScreen = { navigateSingleTop(ROUTE_ABOUT) },
                onClearCompassCalibration = viewModel::clearCompassCalibration,
                onClearArAlignment = viewModel::clearArAlignment,
                onClearLevelCalibration = viewModel::clearLevelCalibration,
                onResetAllCalibrations = viewModel::clearAllCalibrations,
                onOpenDiagnostics = { navigateSingleTop(ROUTE_HEADING_DIAGNOSTICS) },
            )
        }

        composable(ROUTE_ABOUT) {
            com.compass.app.ui.settings.AboutScreen(
                isDarkTheme = isDarkTheme,
                onNavigateBack = ::popBackSafely,
                onOpenDiagnostics = { navigateSingleTop(ROUTE_HEADING_DIAGNOSTICS) },
            )
        }

        composable(ROUTE_HEADING_DIAGNOSTICS) {
            com.compass.app.ui.settings.HeadingDiagnosticsScreen(
                isDarkTheme = isDarkTheme,
                onNavigateBack = ::popBackSafely,
            )
        }

        composable(ROUTE_VERIFY_ONLINE) {
            com.compass.app.ui.online.VerifyDataOnlineScreen(
                settings = settings,
                initialAutoRunCategory = null,
                onNavigateBack = ::popBackSafely,
                onAcceptOnlineConsent = viewModel::acceptOnlineConsentAndEnable,
                onApplyElevationOverride = viewModel::setOnlineElevationOverrideMeters,
                onApplyPrayerAdjustments = viewModel::setPrayerAdjustments,
            )
        }

        composable(ROUTE_VERIFY_ONLINE_SUN) {
            com.compass.app.ui.online.VerifyDataOnlineScreen(
                settings = settings,
                initialAutoRunCategory = com.compass.app.core.online.OnlineCheckCategory.SUN_TIMES,
                onNavigateBack = ::popBackSafely,
                onAcceptOnlineConsent = viewModel::acceptOnlineConsentAndEnable,
                onApplyElevationOverride = viewModel::setOnlineElevationOverrideMeters,
                onApplyPrayerAdjustments = viewModel::setPrayerAdjustments,
            )
        }

        composable(ROUTE_VERIFY_ONLINE_PRAYER) {
            com.compass.app.ui.online.VerifyDataOnlineScreen(
                settings = settings,
                initialAutoRunCategory = com.compass.app.core.online.OnlineCheckCategory.PRAYER_TIMES,
                onNavigateBack = ::popBackSafely,
                onAcceptOnlineConsent = viewModel::acceptOnlineConsentAndEnable,
                onApplyElevationOverride = viewModel::setOnlineElevationOverrideMeters,
                onApplyPrayerAdjustments = viewModel::setPrayerAdjustments,
            )
        }
    }

    if (showCalibrationFromSettings && isSettingsOnTop) {
        CalibrationBottomSheet(
            accuracy = latestObservedAccuracy,
            isDarkTheme = isDarkTheme,
            onDismiss = onDismissCalibrationFromSettings,
        )
    }
}
