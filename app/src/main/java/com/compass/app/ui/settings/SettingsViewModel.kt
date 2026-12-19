package com.compass.app.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.compass.app.core.location.LocationSourceMode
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
import com.compass.app.data.SettingsRepository
import com.compass.app.data.SkyLabelDensity
import com.compass.app.data.SkyNamesLanguage
import com.compass.app.data.SkyTimelapseSpeed
import com.compass.app.data.SpeedUnit
import com.compass.app.data.ThemePreference
import com.compass.app.data.TimeFormat
import com.compass.app.data.VerticalMode
import com.compass.app.sensors.ArAlignmentRecord
import com.compass.app.sensors.CompassCalibrationRecord
import com.compass.app.utils.AppErrorReporter
import com.compass.app.utils.AsrJuristicSchool
import com.compass.app.utils.AyanamsaSystem
import com.compass.app.utils.BacktrackAutoStop
import com.compass.app.utils.BacktrackReturnMode
import com.compass.app.utils.DishashoolTolerance
import com.compass.app.utils.HighLatitudeRule
import com.compass.app.utils.HinduMonthSystem
import com.compass.app.utils.HinduYearSystem
import com.compass.app.utils.PanchangNamesLanguage
import com.compass.app.utils.PanchangRegionalPreset
import com.compass.app.utils.PrayerAdjustments
import com.compass.app.utils.PrayerCalculationMethod
import com.compass.app.utils.VibrationAlertMode
import com.compass.app.utils.VibrationMode
import com.compass.app.utils.VibrationUnit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * Feature state holder responsible for reading and mutating all persisted DataStore settings.
 * All write failures are reported via [AppErrorReporter] instead of silently swallowed.
 */
class SettingsStateHolder(
    private val settingsRepository: SettingsRepository,
    private val scope: CoroutineScope,
) {
    val settings: StateFlow<AppSettings> = settingsRepository.settingsFlow.stateIn(
        scope = scope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = AppSettings(),
    )

    val hasCompletedOnboarding: StateFlow<Boolean?> = settingsRepository.onboardingCompletedFlow.stateIn(
        scope = scope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = null,
    )

    fun setTheme(theme: ThemePreference) = persist("SetTheme") { settingsRepository.setTheme(theme) }
    fun setDynamicColor(enabled: Boolean) = persist("SetDynamicColor") { settingsRepository.setDynamicColor(enabled) }
    fun setNorthMode(mode: NorthMode) = persist("SetNorthMode") { settingsRepository.setNorthMode(mode) }
    fun setDistanceUnit(unit: DistanceUnit) = persist("SetDistanceUnit") { settingsRepository.setDistanceUnit(unit) }
    fun setSpeedUnit(unit: SpeedUnit) = persist("SetSpeedUnit") { settingsRepository.setSpeedUnit(unit) }
    fun setAltitudeUnit(unit: AltitudeUnit) = persist("SetAltitudeUnit") { settingsRepository.setAltitudeUnit(unit) }
    fun setCoordinateFormat(format: CoordinateFormat) = persist("SetCoordFormat") { settingsRepository.setCoordinateFormat(format) }
    fun setTimeFormat(format: TimeFormat) = persist("SetTimeFormat") { settingsRepository.setTimeFormat(format) }
    fun setHapticStrength(strength: HapticStrength) = persist("SetHapticStrength") { settingsRepository.setHapticStrength(strength) }
    fun setHapticsEnabled(enabled: Boolean) = persist("SetHaptics") { settingsRepository.setHapticsEnabled(enabled) }
    fun setKeepScreenOn(enabled: Boolean) = persist("SetKeepScreenOn") { settingsRepository.setKeepScreenOn(enabled) }
    fun setKeepScreenOnDuringTrip(enabled: Boolean) = persist("SetTripKeepScreenOn") { settingsRepository.setKeepScreenOnDuringTrip(enabled) }
    fun setTripMaxAccuracyMeters(meters: Float) = persist("SetTripMaxAcc") { settingsRepository.setTripMaxAccuracyMeters(meters) }
    fun setHeadingSmoothing(smoothing: HeadingSmoothing) = persist("SetSmoothing") { settingsRepository.setHeadingSmoothing(smoothing) }
    fun setVerticalMode(mode: VerticalMode) = persist("SetVerticalMode") { settingsRepository.setVerticalMode(mode) }
    fun setQiblaToleranceDegrees(degrees: Int) = persist("SetQiblaTolerance") { settingsRepository.setQiblaToleranceDegrees(degrees) }
    fun setMagneticInterferenceWarningEnabled(enabled: Boolean) = persist("SetInterferenceWarn") {
        settingsRepository.setMagneticInterferenceWarningEnabled(enabled)
    }
    fun setShowHeadingWarningBanner(enabled: Boolean) = persist("SetShowHeadingWarnBanner") {
        settingsRepository.setShowHeadingWarningBanner(enabled)
    }
    fun setInterferenceSensitivity(sensitivity: InterferenceSensitivity) = persist("SetInterferenceSens") {
        settingsRepository.setInterferenceSensitivity(sensitivity)
    }
    fun setShowSensorStatusCard(visible: Boolean) = persist("SetShowSensorCard") { settingsRepository.setShowSensorStatusCard(visible) }
    fun setShowDeclinationCard(visible: Boolean) = persist("SetShowDeclCard") { settingsRepository.setShowDeclinationCard(visible) }
    fun setShowGpsCard(visible: Boolean) = persist("SetShowGpsCard") { settingsRepository.setShowGpsCard(visible) }
    fun setShowTripCard(visible: Boolean) = persist("SetShowTripCard") { settingsRepository.setShowTripCard(visible) }
    fun setShowQiblaMarker(visible: Boolean) = persist("SetShowQibla") { settingsRepository.setShowQiblaMarker(visible) }
    fun setShowSunMoonMarkers(visible: Boolean) = persist("SetShowSunMoon") { settingsRepository.setShowSunMoonMarkers(visible) }

    fun setAppLockEnabled(enabled: Boolean) = persist("SetAppLock") { settingsRepository.setAppLockEnabled(enabled) }
    fun setAppLockTimeout(timeout: AppLockTimeout) = persist("SetAppLockTimeout") { settingsRepository.setAppLockTimeout(timeout) }
    fun setAppLockScope(scopeValue: AppLockScope) = persist("SetAppLockScope") { settingsRepository.setAppLockScope(scopeValue) }
    fun setScreenshotProtection(protection: ScreenshotProtection) = persist("SetScreenshotProt") {
        settingsRepository.setScreenshotProtection(protection)
    }
    fun setHideInRecents(enabled: Boolean) = persist("SetHideRecents") { settingsRepository.setHideInRecents(enabled) }
    fun setPrivacyModeEnabled(enabled: Boolean) = persist("SetPrivacyMode") { settingsRepository.setPrivacyModeEnabled(enabled) }
    fun setSharedCoordinatePrecision(precision: CoordinatePrecision) = persist("SetSharePrecision") {
        settingsRepository.setSharedCoordinatePrecision(precision)
    }
    fun setShowShareLocationNotice(enabled: Boolean) = persist("SetShareNotice") {
        settingsRepository.setShowShareLocationNotice(enabled)
    }

    fun setBacktrackSpacingMeters(meters: Float) = persist("SetBacktrackSpacing") {
        settingsRepository.setBacktrackSpacingMeters(meters)
    }
    fun setBacktrackMinAccuracyMeters(meters: Float) = persist("SetBacktrackMinAcc") {
        settingsRepository.setBacktrackMinAccuracyMeters(meters)
    }
    fun setBacktrackDefaultReturnMode(mode: BacktrackReturnMode) = persist("SetBacktrackReturnMode") {
        settingsRepository.setBacktrackDefaultReturnMode(mode)
    }
    fun setBacktrackAutoStop(autoStop: BacktrackAutoStop) = persist("SetBacktrackAutoStop") {
        settingsRepository.setBacktrackAutoStop(autoStop)
    }
    fun setBacktrackWaypointHapticsEnabled(enabled: Boolean) = persist("SetBacktrackHaptics") {
        settingsRepository.setBacktrackWaypointHapticsEnabled(enabled)
    }
    fun setShowBacktrackCard(visible: Boolean) = persist("SetShowBacktrackCard") {
        settingsRepository.setShowBacktrackCard(visible)
    }
    fun markBacktrackWarningShown() = persist("SetBacktrackWarnShown") {
        settingsRepository.setHasShownBacktrackWarning(true)
    }

    fun setVibrationDefaultMode(mode: VibrationMode) = persist("SetVibMode") { settingsRepository.setVibrationDefaultMode(mode) }
    fun setVibrationUnit(unit: VibrationUnit) = persist("SetVibUnit") { settingsRepository.setVibrationUnit(unit) }
    fun setVibrationGraphWindowSeconds(seconds: Int) = persist("SetVibGraphWin") { settingsRepository.setVibrationGraphWindowSeconds(seconds) }
    fun setVibrationFftWindowSize(size: Int) = persist("SetVibFftSize") { settingsRepository.setVibrationFftWindowSize(size) }
    fun setVibrationTriggerThresholdMps2(thresholdMps2: Float) = persist("SetVibThreshold") {
        settingsRepository.setVibrationTriggerThresholdMps2(thresholdMps2)
    }
    fun setVibrationAlertMode(alertMode: VibrationAlertMode) = persist("SetVibAlert") {
        settingsRepository.setVibrationAlertMode(alertMode)
    }
    fun setVibrationKeepScreenOn(enabled: Boolean) = persist("SetVibKeepScreen") {
        settingsRepository.setVibrationKeepScreenOn(enabled)
    }

    fun setSkyMagnitudeLimit(mag: Float) = persist("SetSkyMag") { settingsRepository.setSkyMagnitudeLimit(mag) }
    fun setSkyLabelDensity(density: SkyLabelDensity) = persist("SetSkyDensity") { settingsRepository.setSkyLabelDensity(density) }
    fun setSkyNamesLanguage(language: SkyNamesLanguage) = persist("SetSkyLang") { settingsRepository.setSkyNamesLanguage(language) }
    fun setSkyShowConstellationLines(enabled: Boolean) = persist("SetSkyConLines") { settingsRepository.setSkyShowConstellationLines(enabled) }
    fun setSkyShowConstellationLabels(enabled: Boolean) = persist("SetSkyConLabels") { settingsRepository.setSkyShowConstellationLabels(enabled) }
    fun setSkyShowStarLabels(enabled: Boolean) = persist("SetSkyStarLabels") { settingsRepository.setSkyShowStarLabels(enabled) }
    fun setSkyShowPlanets(enabled: Boolean) = persist("SetSkyPlanets") { settingsRepository.setSkyShowPlanets(enabled) }
    fun setSkyShowSunMoon(enabled: Boolean) = persist("SetSkySunMoon") { settingsRepository.setSkyShowSunMoon(enabled) }
    fun setSkyShowDsos(enabled: Boolean) = persist("SetSkyDsos") { settingsRepository.setSkyShowDsos(enabled) }
    fun setSkyShowMeteorShowers(enabled: Boolean) = persist("SetSkyMeteors") { settingsRepository.setSkyShowMeteorShowers(enabled) }
    fun setSkyShowHorizon(enabled: Boolean) = persist("SetSkyHorizon") { settingsRepository.setSkyShowHorizon(enabled) }
    fun setSkyShowEquator(enabled: Boolean) = persist("SetSkyEquator") { settingsRepository.setSkyShowEquator(enabled) }
    fun setSkyShowEcliptic(enabled: Boolean) = persist("SetSkyEcliptic") { settingsRepository.setSkyShowEcliptic(enabled) }
    fun setSkyShowRaDecGrid(enabled: Boolean) = persist("SetSkyRaDecGrid") { settingsRepository.setSkyShowRaDecGrid(enabled) }
    fun setSkyShowAltAzGrid(enabled: Boolean) = persist("SetSkyAltAzGrid") { settingsRepository.setSkyShowAltAzGrid(enabled) }
    fun setSkyShowMilkyWay(enabled: Boolean) = persist("SetSkyMilkyWay") { settingsRepository.setSkyShowMilkyWay(enabled) }
    fun setSkyNightVisionRed(enabled: Boolean) = persist("SetSkyNightRed") { settingsRepository.setSkyNightVisionRed(enabled) }
    fun setSkySensorModeDefault(enabled: Boolean) = persist("SetSkySensorDefault") { settingsRepository.setSkySensorModeDefault(enabled) }
    fun setSkySensorSmoothing(smoothing: HeadingSmoothing) = persist("SetSkySmoothing") { settingsRepository.setSkySensorSmoothing(smoothing) }
    fun setSkyDefaultFovDeg(fovDeg: Float) = persist("SetSkyFov") { settingsRepository.setSkyDefaultFovDeg(fovDeg) }
    fun setSkyTimelapseSpeed(speed: SkyTimelapseSpeed) = persist("SetSkyTimelapse") { settingsRepository.setSkyTimelapseSpeed(speed) }
    fun toggleSkyFavorite(targetId: String) = persist("ToggleSkyFav") { settingsRepository.toggleSkyFavorite(targetId) }

    fun setPlannerDefaultToleranceDeg(toleranceDeg: Float) = persist("SetPlannerTol") {
        settingsRepository.setPlannerDefaultToleranceDeg(toleranceDeg)
    }
    fun setPlannerDefaultObserverHeightMeters(heightMeters: Float) = persist("SetPlannerObsH") {
        settingsRepository.setPlannerDefaultObserverHeightMeters(heightMeters)
    }
    fun setPlannerRefractionEnabled(enabled: Boolean) = persist("SetPlannerRefr") {
        settingsRepository.setPlannerRefractionEnabled(enabled)
    }
    fun setPlannerDefaultDateRangeDays(days: Int) = persist("SetPlannerRange") {
        settingsRepository.setPlannerDefaultDateRangeDays(days)
    }
    fun markPlannerLimitsInfoShown() = persist("SetPlannerInfoShown") {
        settingsRepository.setHasShownPlannerLimitsInfo(true)
    }

    fun setPanchangAyanamsa(system: AyanamsaSystem) = persist("SetPanchangAyanamsa") {
        settingsRepository.setPanchangAyanamsa(system)
    }
    fun setPanchangMonthSystem(system: HinduMonthSystem) = persist("SetPanchangMonthSys") {
        settingsRepository.setPanchangMonthSystem(system)
    }
    fun setPanchangYearSystem(system: HinduYearSystem) = persist("SetPanchangYearSys") {
        settingsRepository.setPanchangYearSystem(system)
    }
    fun setPanchangNamesLanguage(language: PanchangNamesLanguage) = persist("SetPanchangLang") {
        settingsRepository.setPanchangNamesLanguage(language)
    }
    fun setPanchangCityId(cityId: String) = persist("SetPanchangCity") {
        settingsRepository.setPanchangCityId(cityId)
    }
    fun setPrayerMethod(method: PrayerCalculationMethod) = persist("SetPrayerMethod") {
        settingsRepository.setPrayerMethod(method)
    }
    fun setPrayerAsrSchool(school: AsrJuristicSchool) = persist("SetPrayerAsr") {
        settingsRepository.setPrayerAsrSchool(school)
    }
    fun setPrayerHighLatRule(rule: HighLatitudeRule) = persist("SetPrayerHighLat") {
        settingsRepository.setPrayerHighLatRule(rule)
    }
    fun setPrayerAdjustments(adjustments: PrayerAdjustments) = persist("SetPrayerAdj") {
        settingsRepository.setPrayerAdjustments(adjustments)
    }
    fun setHijriAdjustmentDays(days: Int) = persist("SetHijriAdj") {
        settingsRepository.setHijriAdjustmentDays(days)
    }
    fun setPrayerRemindersEnabled(enabled: Boolean) = persist("SetPrayerReminders") {
        settingsRepository.setPrayerRemindersEnabled(enabled)
    }
    fun setRahuKaalReminderEnabled(enabled: Boolean) = persist("SetRahuReminder") {
        settingsRepository.setRahuKaalReminderEnabled(enabled)
    }
    fun setShowPanchangSummaryCard(visible: Boolean) = persist("SetShowPanchangCard") {
        settingsRepository.setShowPanchangSummaryCard(visible)
    }
    fun setDishashoolTolerance(tolerance: DishashoolTolerance) = persist("SetDishashoolTol") {
        settingsRepository.setDishashoolTolerance(tolerance)
    }
    fun setShowChandraVasa(visible: Boolean) = persist("SetShowChandraVasa") {
        settingsRepository.setShowChandraVasa(visible)
    }
    fun setShowDishashoolOnDial(visible: Boolean) = persist("SetShowDishashoolDial") {
        settingsRepository.setShowDishashoolOnDial(visible)
    }
    fun setShowDishashoolRemedies(visible: Boolean) = persist("SetShowDishashoolRem") {
        settingsRepository.setShowDishashoolRemedies(visible)
    }
    fun setShowDevanagariNames(visible: Boolean) = persist("SetShowDevanagari") {
        settingsRepository.setShowDevanagariNames(visible)
    }
    fun applyPanchangRegionalPreset(preset: PanchangRegionalPreset) = persist("SetPanchangPreset") {
        settingsRepository.applyPanchangRegionalPreset(preset)
    }
    fun saveLevelCalibration(pitchOffsetDeg: Float, rollOffsetDeg: Float) = persist("SaveLevelCal") {
        settingsRepository.saveLevelCalibration(pitchOffsetDeg, rollOffsetDeg)
    }
    fun clearLevelCalibration() = persist("ClearLevelCal") {
        settingsRepository.clearLevelCalibration()
    }
    fun saveCompassCalibration(record: CompassCalibrationRecord) = persist("SaveCompassCal") {
        settingsRepository.saveCompassCalibration(record)
    }
    fun clearCompassCalibration() = persist("ClearCompassCal") {
        settingsRepository.clearCompassCalibration()
    }
    fun saveArAlignment(record: ArAlignmentRecord) = persist("SaveArAlign") {
        settingsRepository.saveArAlignment(record)
    }
    fun setArAlignmentApplyToWholeCompass(apply: Boolean) = persist("SetArAlignApply") {
        settingsRepository.setArAlignmentApplyToWholeCompass(apply)
    }
    fun clearArAlignment() = persist("ClearArAlign") {
        settingsRepository.clearArAlignment()
    }
    fun clearAllCalibrations() = persist("ClearAllCal") {
        settingsRepository.clearAllCalibrations()
    }
    fun setUseCompassMagnetometerBias(enabled: Boolean) = persist("SetCompassMagBias") {
        settingsRepository.setUseCompassMagnetometerBias(enabled)
    }
    fun setLocationSourceMode(mode: LocationSourceMode) = persist("SetLocationSourceMode") {
        settingsRepository.setLocationSourceMode(mode)
    }
    fun setOnlineFeaturesEnabled(enabled: Boolean) = persist("SetOnlineEnabled") {
        settingsRepository.setOnlineFeaturesEnabled(enabled)
    }
    fun setOnlineConsentAccepted(accepted: Boolean) = persist("SetOnlineConsent") {
        settingsRepository.setOnlineConsentAccepted(accepted)
    }
    fun acceptOnlineConsentAndEnable() = persist("AcceptOnlineConsent") {
        settingsRepository.setOnlineConsentAccepted(true)
        settingsRepository.setOnlineFeaturesEnabled(true)
    }
    fun setOnlineLocationPrecision(precision: OnlineLocationPrecision) = persist("SetOnlinePrecision") {
        settingsRepository.setOnlineLocationPrecision(precision)
    }
    fun setMapProviderPreference(provider: MapProviderPreference) = persist("SetMapProvider") {
        settingsRepository.setMapProviderPreference(provider)
    }
    fun setHasSeenMapTilesNotice(seen: Boolean) = persist("SetMapNotice") {
        settingsRepository.setHasSeenMapTilesNotice(seen)
    }
    fun setOnlineElevationOverrideMeters(elevationMeters: Double?) = persist("SetOnlineElev") {
        settingsRepository.setOnlineElevationOverrideMeters(elevationMeters)
    }
    fun updateLastKnownLocation(latitude: Double, longitude: Double) = persist("SaveLastLoc") {
        settingsRepository.updateLastKnownLocation(latitude, longitude)
    }

    fun resetSettingsToDefaults() = persist("ResetSettings") { settingsRepository.resetToDefaults() }
    fun eraseSettingsData() = persist("EraseSettings") { settingsRepository.eraseAllAppData() }
    fun completeOnboarding() = persist("CompleteOnboarding") { settingsRepository.setOnboardingCompleted(true) }

    private inline fun persist(tag: String, crossinline block: suspend () -> Unit) {
        scope.launch {
            runCatching { block() }
                .onFailure { err -> AppErrorReporter.recordError(tag, err) }
        }
    }
}

/**
 * Dedicated feature ViewModel wrapping [SettingsStateHolder] for Settings screens and dialogs.
 */
class SettingsViewModel(
    settingsRepository: SettingsRepository,
) : ViewModel() {
    val holder = SettingsStateHolder(settingsRepository, viewModelScope)
    val settings: StateFlow<AppSettings> = holder.settings
    val hasCompletedOnboarding: StateFlow<Boolean?> = holder.hasCompletedOnboarding
}
