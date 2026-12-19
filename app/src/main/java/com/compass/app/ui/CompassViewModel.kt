package com.compass.app.ui

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.compass.app.AppContainer
import com.compass.app.data.AltitudeUnit
import com.compass.app.data.AppLockScope
import com.compass.app.data.AppLockTimeout
import com.compass.app.data.AppSettings
import com.compass.app.data.BacktrackLoadState
import com.compass.app.data.BacktrackPath
import com.compass.app.data.BacktrackRepository
import com.compass.app.data.BirthdaySkyRepository
import com.compass.app.data.CoordinateFormat
import com.compass.app.data.CoordinatePrecision
import com.compass.app.data.DistanceUnit
import com.compass.app.data.HapticStrength
import com.compass.app.data.HeadingSmoothing
import com.compass.app.data.InMemoryBacktrackRepository
import com.compass.app.data.InMemoryBirthdaySkyRepository
import com.compass.app.data.InMemoryPlannerRepository
import com.compass.app.data.InMemoryWaypointRepository
import com.compass.app.data.InterferenceSensitivity
import com.compass.app.data.MapProviderPreference
import com.compass.app.data.NorthMode
import com.compass.app.data.OnlineLocationPrecision
import com.compass.app.data.PlannerRepository
import com.compass.app.data.ScreenshotProtection
import com.compass.app.data.SettingsRepository
import com.compass.app.data.SkyLabelDensity
import com.compass.app.data.SkyNamesLanguage
import com.compass.app.data.SkyTimelapseSpeed
import com.compass.app.data.SpeedUnit
import com.compass.app.data.ThemePreference
import com.compass.app.data.TimeFormat
import com.compass.app.data.VerticalMode
import com.compass.app.data.Waypoint
import com.compass.app.data.WaypointRepository
import com.compass.app.data.WaypointsLoadState
import com.compass.app.location.BacktrackRecordingSnapshot
import com.compass.app.location.LocationStatus
import com.compass.app.location.StoppedBacktrackSession
import com.compass.app.sensors.SensorAccuracy
import com.compass.app.ui.backtrack.BacktrackStateHolder
import com.compass.app.ui.compass.CompassStateHolder
import com.compass.app.ui.metal.MetalDetectorStateHolder
import com.compass.app.ui.places.PlacesStateHolder
import com.compass.app.ui.settings.SettingsStateHolder
import com.compass.app.ui.trip.TripStateHolder
import com.compass.app.utils.AppErrorReporter
import com.compass.app.utils.AsrJuristicSchool
import com.compass.app.utils.AyanamsaSystem
import com.compass.app.utils.BacktrackAutoStop
import com.compass.app.utils.BacktrackPoint
import com.compass.app.utils.BacktrackReturnMode
import com.compass.app.utils.DishashoolTolerance
import com.compass.app.utils.HighLatitudeRule
import com.compass.app.utils.HinduMonthSystem
import com.compass.app.utils.HinduYearSystem
import com.compass.app.utils.MetalAudioStyle
import com.compass.app.utils.MetalDetectorMode
import com.compass.app.utils.MetalDetectorSensitivity
import com.compass.app.utils.PanchangNamesLanguage
import com.compass.app.utils.PanchangRegionalPreset
import com.compass.app.utils.PrayerAdjustments
import com.compass.app.utils.PrayerCalculationMethod
import com.compass.app.utils.SensorBias
import com.compass.app.utils.TripState
import com.compass.app.utils.VibrationAlertMode
import com.compass.app.utils.VibrationMode
import com.compass.app.utils.VibrationUnit
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

// Typealiases keep feature-package models accessible under com.compass.app.ui for existing callers & tests
typealias CompassTab = com.compass.app.ui.compass.CompassTab
typealias PlotDirectionMark = com.compass.app.ui.compass.PlotDirectionMark
typealias BacktrackGuideSessionState = com.compass.app.ui.backtrack.BacktrackGuideSessionState
typealias BacktrackPendingSaveFullPrompt = com.compass.app.ui.backtrack.BacktrackPendingSaveFullPrompt

/**
 * Root coordinator ViewModel that composes the focused feature state holders
 * sharing the repositories supplied by [AppContainer].
 */
class CompassViewModel(
    settingsRepository: SettingsRepository,
    waypointRepository: WaypointRepository = InMemoryWaypointRepository(),
    backtrackRepository: BacktrackRepository = InMemoryBacktrackRepository(),
    private val plannerRepository: PlannerRepository = InMemoryPlannerRepository(),
    private val birthdaySkyRepository: BirthdaySkyRepository = InMemoryBirthdaySkyRepository(),
    trackRecorder: com.compass.app.core.track.TrackRecorder = com.compass.app.core.track.TrackRecorder(),
    onWidgetHeadingSaved: (suspend () -> Unit)? = null,
    private val timeProvider: com.compass.app.core.time.TimeProvider = com.compass.app.core.time.SystemTimeProvider(),
) : ViewModel() {

    val settingsHolder = SettingsStateHolder(settingsRepository, viewModelScope)
    val compassHolder = CompassStateHolder(
        settingsRepository = settingsRepository,
        settingsProvider = { settingsHolder.settings.value },
        scope = viewModelScope,
        onWidgetHeadingSaved = onWidgetHeadingSaved,
    )
    val tripHolder = TripStateHolder(trackRecorder)
    val placesHolder = PlacesStateHolder(waypointRepository, viewModelScope)
    val backtrackHolder = BacktrackStateHolder(
        backtrackRepository = backtrackRepository,
        defaultReturnModeProvider = { settingsHolder.settings.value.backtrackDefaultReturnMode },
        scope = viewModelScope,
    )
    val metalHolder = MetalDetectorStateHolder(settingsRepository, viewModelScope)

    // Exposed feature StateFlows
    val settings: StateFlow<AppSettings> = settingsHolder.settings
    val hasCompletedOnboarding: StateFlow<Boolean?> = settingsHolder.hasCompletedOnboarding

    val selectedTab: StateFlow<CompassTab> = compassHolder.selectedTab
    val isQiblaEnabled: StateFlow<Boolean> = compassHolder.isQiblaEnabled
    val isSunMoonEnabled: StateFlow<Boolean> = compassHolder.isSunMoonEnabled
    val isVastuEnabled: StateFlow<Boolean> = compassHolder.isVastuEnabled
    val markedPlotDirection: StateFlow<PlotDirectionMark?> = compassHolder.markedPlotDirection
    val isSettingsInitialized: StateFlow<Boolean> = compassHolder.isSettingsInitialized
    val isAppLocked: StateFlow<Boolean> = compassHolder.isAppLocked
    val shouldAutoPromptLock: StateFlow<Boolean> = compassHolder.shouldAutoPromptLock
    val declinationDegrees: StateFlow<Float?> = compassHolder.declinationDegrees
    val lockedBearingDegrees: StateFlow<Float?> = compassHolder.lockedBearingDegrees
    val showCalibrationPrompt: StateFlow<Boolean> = compassHolder.showCalibrationPrompt
    val calibratedConfirmationCount: StateFlow<Int> = compassHolder.calibratedConfirmationCount

    val tripState: StateFlow<TripState> = tripHolder.tripState

    val waypointsState: StateFlow<WaypointsLoadState> = placesHolder.waypointsState
    val selectedTargetId: StateFlow<String?> = placesHolder.selectedTargetId
    val targetWaypoint: StateFlow<Waypoint?> = placesHolder.targetWaypoint

    val backtrackPathsState: StateFlow<BacktrackLoadState> = backtrackHolder.backtrackPathsState
    val backtrackRecordingSnapshot: StateFlow<BacktrackRecordingSnapshot> = backtrackHolder.backtrackRecordingSnapshot
    val stoppedBacktrackSession: StateFlow<StoppedBacktrackSession?> = backtrackHolder.stoppedBacktrackSession
    val backtrackGuideState: StateFlow<BacktrackGuideSessionState?> = backtrackHolder.backtrackGuideState
    val backtrackSaveFullPrompt: StateFlow<BacktrackPendingSaveFullPrompt?> = backtrackHolder.backtrackSaveFullPrompt

    // Compass & App Lock actions
    fun selectTab(tab: CompassTab) = compassHolder.selectTab(tab)
    fun applyShortcutLaunchMode(mode: String?) = compassHolder.applyShortcutLaunchMode(mode)
    fun toggleQibla() = compassHolder.toggleQibla()
    fun toggleSunMoon() = compassHolder.toggleSunMoon()
    fun toggleVastu() = compassHolder.toggleVastu()
    fun markPlotDirection(headingDegrees: Float?) = compassHolder.markPlotDirection(headingDegrees)
    fun clearPlotDirection() = compassHolder.clearPlotDirection()
    fun toggleBearingLock(currentHeadingDegrees: Float?) = compassHolder.toggleBearingLock(currentHeadingDegrees)
    fun clearBearingLock() = compassHolder.clearBearingLock()
    fun openCalibrationManually(currentAccuracy: SensorAccuracy?) = compassHolder.openCalibrationManually(currentAccuracy)
    fun dismissCalibration(nowMs: Long) = compassHolder.dismissCalibration(nowMs)
    fun onHeadingObserved(headingDegrees: Float, nowMs: Long = System.currentTimeMillis()) =
        compassHolder.onHeadingObserved(headingDegrees, nowMs)
    fun onSensorAccuracyObserved(accuracy: SensorAccuracy, nowMs: Long) =
        compassHolder.onSensorAccuracyObserved(accuracy, nowMs)
    fun onAppBackgrounded(nowElapsedMs: Long, isChangingConfigurations: Boolean = false) =
        compassHolder.onAppBackgrounded(nowElapsedMs, isChangingConfigurations)
    fun onAppForegrounded(nowElapsedMs: Long) = compassHolder.onAppForegrounded(nowElapsedMs)
    fun setBiometricPromptActive(active: Boolean) = compassHolder.setBiometricPromptActive(active)
    fun markLockPromptTriggered() = compassHolder.markLockPromptTriggered()
    fun unlockApp() = compassHolder.unlockApp()

    // Trip actions
    fun startTrip(nowMs: Long = System.currentTimeMillis()) = tripHolder.startTrip(nowMs)
    fun pauseTrip(nowMs: Long = System.currentTimeMillis()) = tripHolder.pauseTrip(nowMs)
    fun resetTrip() = tripHolder.resetTrip()
    fun onTripTick(nowMs: Long = System.currentTimeMillis()) = tripHolder.onTripTick(nowMs)

    // Places actions
    fun selectTargetWaypoint(id: String?) {
        placesHolder.selectTargetWaypoint(id)
        if (id != null) compassHolder.selectTab(CompassTab.COMPASS)
    }
    fun addWaypoint(name: String, latitude: Double, longitude: Double, altitude: Double?, note: String) =
        placesHolder.addWaypoint(name, latitude, longitude, altitude, note)
    fun navigateToPlannerSpot(name: String, latitude: Double, longitude: Double) {
        placesHolder.addAndSelectWaypoint(
            name = name,
            latitude = latitude,
            longitude = longitude,
            note = "Alignment Planner standing spot",
        )
        compassHolder.selectTab(CompassTab.COMPASS)
    }
    fun renameWaypoint(id: String, newName: String) = placesHolder.renameWaypoint(id, newName)
    fun deleteWaypoint(id: String) = placesHolder.deleteWaypoint(id)
    fun resetSavedPlaces() = placesHolder.resetSavedPlaces()

    // Backtrack actions
    fun startBacktrackGuide(
        points: List<BacktrackPoint>,
        pathName: String,
        sourceId: String? = null,
        returnMode: BacktrackReturnMode = settings.value.backtrackDefaultReturnMode,
    ) = backtrackHolder.startBacktrackGuide(points, pathName, sourceId, returnMode)
    fun startBacktrackGuideFromPath(
        path: BacktrackPath,
        returnMode: BacktrackReturnMode = settings.value.backtrackDefaultReturnMode,
    ) = backtrackHolder.startBacktrackGuideFromPath(path, returnMode)
    fun startBacktrackGuideFromUnkept(
        defaultLabel: String = "Current trail",
        returnMode: BacktrackReturnMode = settings.value.backtrackDefaultReturnMode,
    ) = backtrackHolder.startBacktrackGuideFromUnkept(defaultLabel, returnMode)
    fun setBacktrackReturnMode(mode: BacktrackReturnMode) = backtrackHolder.setBacktrackReturnMode(mode)
    fun stopBacktrackGuide() = backtrackHolder.stopBacktrackGuide()
    fun saveUnkeptBacktrackPath(name: String, replaceOldestIfFull: Boolean = false) =
        backtrackHolder.saveUnkeptBacktrackPath(name, replaceOldestIfFull)
    fun confirmReplaceOldestBacktrackPath() = backtrackHolder.confirmReplaceOldestBacktrackPath()
    fun dismissBacktrackSaveFullPrompt() = backtrackHolder.dismissBacktrackSaveFullPrompt()
    fun discardUnkeptBacktrackSession() = backtrackHolder.discardUnkeptBacktrackSession()
    fun dismissBacktrackStopReason() = backtrackHolder.dismissBacktrackStopReason()
    fun deleteBacktrackPath(id: String) = backtrackHolder.deleteBacktrackPath(id)
    fun deleteAllBacktrackPaths() = backtrackHolder.deleteAllBacktrackPaths()

    // Metal Detector settings actions
    fun setMetalDetectorSensitivity(sensitivity: MetalDetectorSensitivity) = metalHolder.setSensitivity(sensitivity)
    fun setMetalDetectorDefaultMode(mode: MetalDetectorMode) = metalHolder.setDefaultMode(mode)
    fun setMetalDetectorAudioStyle(style: MetalAudioStyle) = metalHolder.setAudioStyle(style)
    fun setMetalDetectorSoundEnabled(enabled: Boolean) = metalHolder.setSoundEnabled(enabled)
    fun setMetalDetectorHapticsEnabled(enabled: Boolean) = metalHolder.setHapticsEnabled(enabled)
    fun setMetalDetectorGraphWindowSeconds(seconds: Int) = metalHolder.setGraphWindowSeconds(seconds)
    fun saveMetalDetectorSensorBias(bias: SensorBias) = metalHolder.saveSensorBias(bias)
    fun clearMetalDetectorSensorBias() = metalHolder.clearSensorBias()
    fun markMetalDetectorInfoShown() = metalHolder.markInfoShown()

    // Settings & Onboarding actions
    fun setTheme(theme: ThemePreference) = settingsHolder.setTheme(theme)
    fun setDynamicColor(enabled: Boolean) = settingsHolder.setDynamicColor(enabled)
    fun setNorthMode(mode: NorthMode) = settingsHolder.setNorthMode(mode)
    fun setDistanceUnit(unit: DistanceUnit) = settingsHolder.setDistanceUnit(unit)
    fun setSpeedUnit(unit: SpeedUnit) = settingsHolder.setSpeedUnit(unit)
    fun setAltitudeUnit(unit: AltitudeUnit) = settingsHolder.setAltitudeUnit(unit)
    fun setCoordinateFormat(format: CoordinateFormat) = settingsHolder.setCoordinateFormat(format)
    fun setTimeFormat(format: TimeFormat) = settingsHolder.setTimeFormat(format)
    fun setHapticStrength(strength: HapticStrength) = settingsHolder.setHapticStrength(strength)
    fun setHapticsEnabled(enabled: Boolean) = settingsHolder.setHapticsEnabled(enabled)
    fun setKeepScreenOn(enabled: Boolean) = settingsHolder.setKeepScreenOn(enabled)
    fun setKeepScreenOnDuringTrip(enabled: Boolean) = settingsHolder.setKeepScreenOnDuringTrip(enabled)
    fun setTripMaxAccuracyMeters(meters: Float) = settingsHolder.setTripMaxAccuracyMeters(meters)
    fun setHeadingSmoothing(smoothing: HeadingSmoothing) = settingsHolder.setHeadingSmoothing(smoothing)
    fun setVerticalMode(mode: VerticalMode) = settingsHolder.setVerticalMode(mode)
    fun setQiblaToleranceDegrees(degrees: Int) = settingsHolder.setQiblaToleranceDegrees(degrees)
    fun setMagneticInterferenceWarningEnabled(enabled: Boolean) = settingsHolder.setMagneticInterferenceWarningEnabled(enabled)
    fun setShowHeadingWarningBanner(enabled: Boolean) = settingsHolder.setShowHeadingWarningBanner(enabled)
    fun setInterferenceSensitivity(sensitivity: InterferenceSensitivity) = settingsHolder.setInterferenceSensitivity(sensitivity)
    fun setShowSensorStatusCard(visible: Boolean) = settingsHolder.setShowSensorStatusCard(visible)
    fun setShowDeclinationCard(visible: Boolean) = settingsHolder.setShowDeclinationCard(visible)
    fun setShowGpsCard(visible: Boolean) = settingsHolder.setShowGpsCard(visible)
    fun setShowTripCard(visible: Boolean) = settingsHolder.setShowTripCard(visible)
    fun setShowQiblaMarker(visible: Boolean) = settingsHolder.setShowQiblaMarker(visible)
    fun setShowSunMoonMarkers(visible: Boolean) = settingsHolder.setShowSunMoonMarkers(visible)
    fun setAppLockEnabled(enabled: Boolean) {
        compassHolder.onAppLockEnabledChanged(enabled)
        settingsHolder.setAppLockEnabled(enabled)
    }
    fun setAppLockTimeout(timeout: AppLockTimeout) = settingsHolder.setAppLockTimeout(timeout)
    fun setAppLockScope(scope: AppLockScope) = settingsHolder.setAppLockScope(scope)
    fun setScreenshotProtection(protection: ScreenshotProtection) = settingsHolder.setScreenshotProtection(protection)
    fun setHideInRecents(enabled: Boolean) = settingsHolder.setHideInRecents(enabled)
    fun setPrivacyModeEnabled(enabled: Boolean) = settingsHolder.setPrivacyModeEnabled(enabled)
    fun setSharedCoordinatePrecision(precision: CoordinatePrecision) = settingsHolder.setSharedCoordinatePrecision(precision)
    fun setShowShareLocationNotice(enabled: Boolean) = settingsHolder.setShowShareLocationNotice(enabled)
    fun setBacktrackSpacingMeters(meters: Float) = settingsHolder.setBacktrackSpacingMeters(meters)
    fun setBacktrackMinAccuracyMeters(meters: Float) = settingsHolder.setBacktrackMinAccuracyMeters(meters)
    fun setBacktrackDefaultReturnMode(mode: BacktrackReturnMode) = settingsHolder.setBacktrackDefaultReturnMode(mode)
    fun setBacktrackAutoStop(autoStop: BacktrackAutoStop) = settingsHolder.setBacktrackAutoStop(autoStop)
    fun setBacktrackWaypointHapticsEnabled(enabled: Boolean) = settingsHolder.setBacktrackWaypointHapticsEnabled(enabled)
    fun setShowBacktrackCard(visible: Boolean) = settingsHolder.setShowBacktrackCard(visible)
    fun markBacktrackWarningShown() = settingsHolder.markBacktrackWarningShown()
    fun setVibrationDefaultMode(mode: VibrationMode) = settingsHolder.setVibrationDefaultMode(mode)
    fun setVibrationUnit(unit: VibrationUnit) = settingsHolder.setVibrationUnit(unit)
    fun setVibrationGraphWindowSeconds(seconds: Int) = settingsHolder.setVibrationGraphWindowSeconds(seconds)
    fun setVibrationFftWindowSize(size: Int) = settingsHolder.setVibrationFftWindowSize(size)
    fun setVibrationTriggerThresholdMps2(thresholdMps2: Float) = settingsHolder.setVibrationTriggerThresholdMps2(thresholdMps2)
    fun setVibrationAlertMode(alertMode: VibrationAlertMode) = settingsHolder.setVibrationAlertMode(alertMode)
    fun setVibrationKeepScreenOn(enabled: Boolean) = settingsHolder.setVibrationKeepScreenOn(enabled)
    fun setSkyMagnitudeLimit(mag: Float) = settingsHolder.setSkyMagnitudeLimit(mag)
    fun setSkyLabelDensity(density: SkyLabelDensity) = settingsHolder.setSkyLabelDensity(density)
    fun setSkyNamesLanguage(language: SkyNamesLanguage) = settingsHolder.setSkyNamesLanguage(language)
    fun setSkyShowConstellationLines(enabled: Boolean) = settingsHolder.setSkyShowConstellationLines(enabled)
    fun setSkyShowConstellationLabels(enabled: Boolean) = settingsHolder.setSkyShowConstellationLabels(enabled)
    fun setSkyShowStarLabels(enabled: Boolean) = settingsHolder.setSkyShowStarLabels(enabled)
    fun setSkyShowPlanets(enabled: Boolean) = settingsHolder.setSkyShowPlanets(enabled)
    fun setSkyShowSunMoon(enabled: Boolean) = settingsHolder.setSkyShowSunMoon(enabled)
    fun setSkyShowDsos(enabled: Boolean) = settingsHolder.setSkyShowDsos(enabled)
    fun setSkyShowMeteorShowers(enabled: Boolean) = settingsHolder.setSkyShowMeteorShowers(enabled)
    fun setSkyShowHorizon(enabled: Boolean) = settingsHolder.setSkyShowHorizon(enabled)
    fun setSkyShowEquator(enabled: Boolean) = settingsHolder.setSkyShowEquator(enabled)
    fun setSkyShowEcliptic(enabled: Boolean) = settingsHolder.setSkyShowEcliptic(enabled)
    fun setSkyShowRaDecGrid(enabled: Boolean) = settingsHolder.setSkyShowRaDecGrid(enabled)
    fun setSkyShowAltAzGrid(enabled: Boolean) = settingsHolder.setSkyShowAltAzGrid(enabled)
    fun setSkyShowMilkyWay(enabled: Boolean) = settingsHolder.setSkyShowMilkyWay(enabled)
    fun setSkyNightVisionRed(enabled: Boolean) = settingsHolder.setSkyNightVisionRed(enabled)
    fun setSkySensorModeDefault(enabled: Boolean) = settingsHolder.setSkySensorModeDefault(enabled)
    fun setSkySensorSmoothing(smoothing: HeadingSmoothing) = settingsHolder.setSkySensorSmoothing(smoothing)
    fun setSkyDefaultFovDeg(fovDeg: Float) = settingsHolder.setSkyDefaultFovDeg(fovDeg)
    fun setSkyTimelapseSpeed(speed: SkyTimelapseSpeed) = settingsHolder.setSkyTimelapseSpeed(speed)
    fun toggleSkyFavorite(targetId: String) = settingsHolder.toggleSkyFavorite(targetId)
    fun setPlannerDefaultToleranceDeg(toleranceDeg: Float) = settingsHolder.setPlannerDefaultToleranceDeg(toleranceDeg)
    fun setPlannerDefaultObserverHeightMeters(heightMeters: Float) = settingsHolder.setPlannerDefaultObserverHeightMeters(heightMeters)
    fun setPlannerRefractionEnabled(enabled: Boolean) = settingsHolder.setPlannerRefractionEnabled(enabled)
    fun setPlannerDefaultDateRangeDays(days: Int) = settingsHolder.setPlannerDefaultDateRangeDays(days)
    fun markPlannerLimitsInfoShown() = settingsHolder.markPlannerLimitsInfoShown()
    fun setPanchangAyanamsa(system: AyanamsaSystem) = settingsHolder.setPanchangAyanamsa(system)
    fun setPanchangMonthSystem(system: HinduMonthSystem) = settingsHolder.setPanchangMonthSystem(system)
    fun setPanchangYearSystem(system: HinduYearSystem) = settingsHolder.setPanchangYearSystem(system)
    fun setPanchangNamesLanguage(language: PanchangNamesLanguage) = settingsHolder.setPanchangNamesLanguage(language)
    fun setPanchangCityId(cityId: String) = settingsHolder.setPanchangCityId(cityId)
    fun setPrayerMethod(method: PrayerCalculationMethod) = settingsHolder.setPrayerMethod(method)
    fun setPrayerAsrSchool(school: AsrJuristicSchool) = settingsHolder.setPrayerAsrSchool(school)
    fun setPrayerHighLatRule(rule: HighLatitudeRule) = settingsHolder.setPrayerHighLatRule(rule)
    fun setPrayerAdjustments(adjustments: PrayerAdjustments) = settingsHolder.setPrayerAdjustments(adjustments)
    fun setHijriAdjustmentDays(days: Int) = settingsHolder.setHijriAdjustmentDays(days)
    fun setPrayerRemindersEnabled(enabled: Boolean) = settingsHolder.setPrayerRemindersEnabled(enabled)
    fun setRahuKaalReminderEnabled(enabled: Boolean) = settingsHolder.setRahuKaalReminderEnabled(enabled)
    fun setShowPanchangSummaryCard(visible: Boolean) = settingsHolder.setShowPanchangSummaryCard(visible)
    fun setDishashoolTolerance(tolerance: DishashoolTolerance) = settingsHolder.setDishashoolTolerance(tolerance)
    fun setShowChandraVasa(visible: Boolean) = settingsHolder.setShowChandraVasa(visible)
    fun setShowDishashoolOnDial(visible: Boolean) = settingsHolder.setShowDishashoolOnDial(visible)
    fun setShowDishashoolRemedies(visible: Boolean) = settingsHolder.setShowDishashoolRemedies(visible)
    fun setShowDevanagariNames(visible: Boolean) = settingsHolder.setShowDevanagariNames(visible)
    fun applyPanchangRegionalPreset(preset: PanchangRegionalPreset) = settingsHolder.applyPanchangRegionalPreset(preset)
    fun saveLevelCalibration(pitchOffsetDeg: Float, rollOffsetDeg: Float) =
        settingsHolder.saveLevelCalibration(pitchOffsetDeg, rollOffsetDeg)
    fun clearLevelCalibration() = settingsHolder.clearLevelCalibration()
    fun saveCompassCalibration(record: com.compass.app.sensors.CompassCalibrationRecord) =
        settingsHolder.saveCompassCalibration(record)
    fun clearCompassCalibration() = settingsHolder.clearCompassCalibration()
    fun saveArAlignment(record: com.compass.app.sensors.ArAlignmentRecord) =
        settingsHolder.saveArAlignment(record)
    fun setArAlignmentApplyToWholeCompass(apply: Boolean) =
        settingsHolder.setArAlignmentApplyToWholeCompass(apply)
    fun clearArAlignment() = settingsHolder.clearArAlignment()
    fun clearAllCalibrations() = settingsHolder.clearAllCalibrations()
    fun setUseCompassMagnetometerBias(enabled: Boolean) = settingsHolder.setUseCompassMagnetometerBias(enabled)
    fun openQiblaCompass() = compassHolder.applyShortcutLaunchMode(LAUNCH_MODE_QIBLA)
    fun completeOnboarding() = settingsHolder.completeOnboarding()

    private var lastPersistedLocMs: Long = 0L

    fun resetSettingsToDefaults() {
        compassHolder.disableLockSession()
        settingsHolder.resetSettingsToDefaults()
    }

    fun eraseAllAppData() {
        placesHolder.clearSelection()
        tripHolder.resetTrip()
        backtrackHolder.clearInMemoryState()
        compassHolder.resetSessionState()
        placesHolder.resetSavedPlaces()
        backtrackHolder.deleteAllBacktrackPaths()
        viewModelScope.launch {
            runCatching { plannerRepository.deleteAllPlans() }
                .onFailure { AppErrorReporter.recordError("ErasePlans", it) }
            runCatching { birthdaySkyRepository.deleteAllPeople() }
                .onFailure { AppErrorReporter.recordError("EraseBirthdayPeople", it) }
        }
        settingsHolder.eraseSettingsData()
    }

    /**
     * Dispatches incoming GPS fixes to declination cache, active Trip tracker, and active Backtrack guide.
     */
    fun onLocationStatusChanged(status: LocationStatus) {
        if (status !is LocationStatus.Granted) return
        runCatching {
            compassHolder.updateDeclination(
                latitude = status.latitude,
                longitude = status.longitude,
                altitudeMeters = status.mslAltitudeMeters ?: status.altitudeMeters ?: 0.0,
                nowMillis = timeProvider.nowMillis(),
            )
            tripHolder.onLocationUpdate(status, settings.value.tripMaxAccuracyMeters)
            backtrackHolder.onLocationUpdate(status)
            val nowMs = System.currentTimeMillis()
            if (nowMs - lastPersistedLocMs >= 5 * 60_000L) {
                lastPersistedLocMs = nowMs
                settingsHolder.updateLastKnownLocation(status.latitude, status.longitude)
            }
        }.onFailure { err ->
            AppErrorReporter.recordError("LocationStatusUpdate", err)
        }
    }

    fun setLocationSourceMode(mode: com.compass.app.core.location.LocationSourceMode) =
        settingsHolder.setLocationSourceMode(mode)

    fun setOnlineFeaturesEnabled(enabled: Boolean) = settingsHolder.setOnlineFeaturesEnabled(enabled)
    fun setOnlineConsentAccepted(accepted: Boolean) = settingsHolder.setOnlineConsentAccepted(accepted)
    fun acceptOnlineConsentAndEnable() = settingsHolder.acceptOnlineConsentAndEnable()
    fun setOnlineLocationPrecision(precision: OnlineLocationPrecision) = settingsHolder.setOnlineLocationPrecision(precision)
    fun setMapProviderPreference(provider: MapProviderPreference) = settingsHolder.setMapProviderPreference(provider)
    fun setHasSeenMapTilesNotice(seen: Boolean) = settingsHolder.setHasSeenMapTilesNotice(seen)
    fun setOnlineElevationOverrideMeters(elevationMeters: Double?) = settingsHolder.setOnlineElevationOverrideMeters(elevationMeters)

    class Factory(
        private val settingsRepository: SettingsRepository,
        private val waypointRepository: WaypointRepository,
        private val backtrackRepository: BacktrackRepository = InMemoryBacktrackRepository(),
        private val plannerRepository: PlannerRepository = InMemoryPlannerRepository(),
        private val birthdaySkyRepository: BirthdaySkyRepository = InMemoryBirthdaySkyRepository(),
        private val trackRecorder: com.compass.app.core.track.TrackRecorder = com.compass.app.core.track.TrackRecorder(),
        private val onWidgetHeadingSaved: (suspend () -> Unit)? = null,
        private val timeProvider: com.compass.app.core.time.TimeProvider = com.compass.app.core.time.SystemTimeProvider(),
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            require(modelClass.isAssignableFrom(CompassViewModel::class.java)) {
                "Unknown ViewModel class: ${modelClass.name}"
            }
            return CompassViewModel(
                settingsRepository = settingsRepository,
                waypointRepository = waypointRepository,
                backtrackRepository = backtrackRepository,
                plannerRepository = plannerRepository,
                birthdaySkyRepository = birthdaySkyRepository,
                trackRecorder = trackRecorder,
                onWidgetHeadingSaved = onWidgetHeadingSaved,
                timeProvider = timeProvider,
            ) as T
        }

        companion object {
            fun fromContext(
                context: Context,
                onWidgetHeadingSaved: (suspend () -> Unit)? = null,
            ): Factory {
                val container = AppContainer.getInstance(context)
                return Factory(
                    settingsRepository = container.settingsRepository,
                    waypointRepository = container.waypointRepository,
                    backtrackRepository = container.backtrackRepository,
                    plannerRepository = container.plannerRepository,
                    birthdaySkyRepository = container.birthdaySkyRepository,
                    trackRecorder = container.trackRecorder,
                    onWidgetHeadingSaved = onWidgetHeadingSaved,
                    timeProvider = container.timeProvider,
                )
            }
        }
    }

    companion object {
        const val LOW_ACCURACY_TRIGGER_MS = CompassStateHolder.LOW_ACCURACY_TRIGGER_MS
        const val CALIBRATION_COOLDOWN_MS = CompassStateHolder.CALIBRATION_COOLDOWN_MS
        const val WIDGET_SAVE_THROTTLE_MS = CompassStateHolder.WIDGET_SAVE_THROTTLE_MS

        const val EXTRA_LAUNCH_MODE = CompassStateHolder.EXTRA_LAUNCH_MODE
        const val LAUNCH_MODE_COMPASS = CompassStateHolder.LAUNCH_MODE_COMPASS
        const val LAUNCH_MODE_LEVEL = CompassStateHolder.LAUNCH_MODE_LEVEL
        const val LAUNCH_MODE_QIBLA = CompassStateHolder.LAUNCH_MODE_QIBLA
    }
}
