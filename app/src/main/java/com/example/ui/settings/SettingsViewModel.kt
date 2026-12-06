package com.example.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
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
import com.example.data.SettingsRepository
import com.example.data.SkyLabelDensity
import com.example.data.SkyNamesLanguage
import com.example.data.SkyTimelapseSpeed
import com.example.data.SpeedUnit
import com.example.data.ThemePreference
import com.example.data.TimeFormat
import com.example.data.VerticalMode
import com.example.utils.AppErrorReporter
import com.example.utils.AsrJuristicSchool
import com.example.utils.AyanamsaSystem
import com.example.utils.BacktrackAutoStop
import com.example.utils.BacktrackReturnMode
import com.example.utils.HighLatitudeRule
import com.example.utils.HinduMonthSystem
import com.example.utils.HinduYearSystem
import com.example.utils.PanchangNamesLanguage
import com.example.utils.PrayerAdjustments
import com.example.utils.PrayerCalculationMethod
import com.example.utils.VibrationAlertMode
import com.example.utils.VibrationMode
import com.example.utils.VibrationUnit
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
