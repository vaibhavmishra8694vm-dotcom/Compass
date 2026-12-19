package com.compass.app.data

import androidx.compose.runtime.Immutable
import com.compass.app.core.location.LocationSourceMode
import com.compass.app.sensors.ArAlignmentRecord
import com.compass.app.sensors.CompassCalibrationRecord
import com.compass.app.sensors.clampArAlignmentOffsetDeg
import com.compass.app.utils.AsrJuristicSchool
import com.compass.app.utils.AyanamsaSystem
import com.compass.app.utils.BacktrackAutoStop
import com.compass.app.utils.BacktrackRecorder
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
import com.compass.app.utils.VibrationAlertMode
import com.compass.app.utils.VibrationEngine
import com.compass.app.utils.VibrationMode
import com.compass.app.utils.VibrationUnit
import kotlinx.coroutines.flow.Flow

enum class ThemePreference {
    SYSTEM,
    LIGHT,
    DARK,
}

enum class NorthMode {
    TRUE_NORTH,
    MAGNETIC_NORTH,
}

enum class DistanceUnit {
    KM,
    MILES,
}

enum class SpeedUnit(val shortLabel: String) {
    KMH("km/h"),
    MPH("mph"),
    MPS("m/s"),
    KNOTS("knots"),
}

enum class AltitudeUnit {
    METERS,
    FEET,
}

enum class CoordinateFormat {
    DECIMAL,
    DMS,
    DDM,
}

enum class TimeFormat {
    HOUR_12,
    HOUR_24,
}

enum class ScreenshotProtection {
    OFF,
    SENSITIVE_ONLY,
    ENTIRE_APP,
}

enum class AppLockTimeout(val durationMs: Long) {
    IMMEDIATELY(0L),
    SECONDS_30(30_000L),
    MINUTE_1(60_000L),
    MINUTES_5(300_000L),
}

enum class AppLockScope {
    ENTIRE_APP,
    PLACES_AND_SHARING,
}

enum class CoordinatePrecision {
    EXACT,
    APPROX_11M,
    APPROX_110M,
    APPROX_1KM,
}

enum class InterferenceSensitivity(
    val minNormalUt: Float,
    val maxNormalUt: Float,
    val debounceMs: Long,
) {
    LOW(minNormalUt = 15f, maxNormalUt = 80f, debounceMs = 2_500L),
    NORMAL(minNormalUt = 25f, maxNormalUt = 65f, debounceMs = 1_500L),
    HIGH(minNormalUt = 32f, maxNormalUt = 58f, debounceMs = 800L),
}

enum class HapticStrength {
    OFF,
    LIGHT,
    STRONG,
}

/**
 * Adaptive still-phone smoothing level (Response speed) for heading readings.
 * Controls jitter damping when the device is nearly stationary; fast turns respond immediately
 * regardless of the chosen level.
 */
enum class HeadingSmoothing(val stillAlpha: Float) {
    LOW(0.22f),    // Fast
    MEDIUM(0.10f), // Balanced
    HIGH(0.05f),   // Smooth
}

/**
 * Controls when the compass switches between the flat circular dial and the vertical tape UI.
 */
enum class VerticalMode {
    AUTO,
    ALWAYS_FLAT,
    ALWAYS_VERTICAL,
}

enum class SkyLabelDensity {
    MINIMAL,
    NORMAL,
    DETAILED,
}

enum class SkyNamesLanguage {
    ENGLISH,
    INDIAN,
    BOTH,
}

enum class SkyTimelapseSpeed(val multiplier: Int, val label: String) {
    X1(1, "1×"),
    X60(60, "60×"),
    X600(600, "600×"),
    X3600(3600, "3600×"),
}

enum class OnlineLocationPrecision {
    APPROX_1KM,
    FINE_100M,
}

enum class MapProviderPreference {
    AUTO,
    GOOGLE,
    OPENSTREETMAP,
}

@Immutable
data class AppSettings(
    val theme: ThemePreference = ThemePreference.SYSTEM,
    val dynamicColor: Boolean = false,
    val northMode: NorthMode = NorthMode.TRUE_NORTH,
    val distanceUnit: DistanceUnit = DistanceUnit.KM,
    val speedUnit: SpeedUnit = SpeedUnit.KMH,
    val altitudeUnit: AltitudeUnit = AltitudeUnit.METERS,
    val coordinateFormat: CoordinateFormat = CoordinateFormat.DECIMAL,
    val timeFormat: TimeFormat = TimeFormat.HOUR_12,
    val hapticStrength: HapticStrength = HapticStrength.LIGHT,
    val hapticsEnabled: Boolean = true,
    val keepScreenOn: Boolean = false,
    val keepScreenOnDuringTrip: Boolean = true,
    val tripMaxAccuracyMeters: Float = 25f,
    val headingSmoothing: HeadingSmoothing = HeadingSmoothing.MEDIUM,
    val verticalMode: VerticalMode = VerticalMode.AUTO,
    val qiblaToleranceDegrees: Int = 3,
    val magneticInterferenceWarningEnabled: Boolean = true,
    val showHeadingWarningBanner: Boolean = true,
    val interferenceSensitivity: InterferenceSensitivity = InterferenceSensitivity.NORMAL,
    val showSensorStatusCard: Boolean = true,
    val showDeclinationCard: Boolean = true,
    val showGpsCard: Boolean = true,
    val showTripCard: Boolean = true,
    val showQiblaMarker: Boolean = true,
    val showSunMoonMarkers: Boolean = true,
    val appLockEnabled: Boolean = false,
    val appLockTimeout: AppLockTimeout = AppLockTimeout.SECONDS_30,
    val appLockScope: AppLockScope = AppLockScope.ENTIRE_APP,
    val screenshotProtection: ScreenshotProtection = ScreenshotProtection.OFF,
    val privacyModeEnabled: Boolean = false,
    val sharedCoordinatePrecision: CoordinatePrecision = CoordinatePrecision.EXACT,
    val showShareLocationNotice: Boolean = true,
    val backtrackSpacingMeters: Float = BacktrackRecorder.DEFAULT_SPACING_METERS,
    val backtrackMinAccuracyMeters: Float = BacktrackRecorder.DEFAULT_MIN_ACCURACY_METERS,
    val backtrackDefaultReturnMode: BacktrackReturnMode = BacktrackReturnMode.SAME_PATH,
    val backtrackAutoStop: BacktrackAutoStop = BacktrackAutoStop.NEVER,
    val backtrackWaypointHapticsEnabled: Boolean = true,
    val showBacktrackCard: Boolean = true,
    val hasShownBacktrackWarning: Boolean = false,
    val metalDetectorSensitivity: MetalDetectorSensitivity = MetalDetectorSensitivity.MEDIUM,
    val metalDetectorDefaultMode: MetalDetectorMode = MetalDetectorMode.MOTION,
    val metalDetectorAudioStyle: MetalAudioStyle = MetalAudioStyle.TONE,
    val metalDetectorHapticsEnabled: Boolean = true,
    val metalDetectorGraphWindowSeconds: Int = 15,
    val metalDetectorSensorBias: SensorBias = SensorBias(),
    val hasShownMetalDetectorInfo: Boolean = false,
    val vibrationDefaultMode: VibrationMode = VibrationMode.SEISMOGRAPH,
    val vibrationUnit: VibrationUnit = VibrationUnit.MPS2,
    val vibrationGraphWindowSeconds: Int = 10,
    val vibrationFftWindowSize: Int = VibrationEngine.DEFAULT_FFT_WINDOW_SIZE,
    val vibrationTriggerThresholdMps2: Float = VibrationEngine.DEFAULT_USER_TRIGGER_THRESHOLD_MPS2,
    val vibrationAlertMode: VibrationAlertMode = VibrationAlertMode.VIBRATE,
    val vibrationKeepScreenOn: Boolean = true,
    val skyMagnitudeLimit: Float = 5.0f,
    val skyLabelDensity: SkyLabelDensity = SkyLabelDensity.NORMAL,
    val skyNamesLanguage: SkyNamesLanguage = SkyNamesLanguage.ENGLISH,
    val skyShowConstellationLines: Boolean = true,
    val skyShowConstellationLabels: Boolean = true,
    val skyShowStarLabels: Boolean = true,
    val skyShowPlanets: Boolean = true,
    val skyShowSunMoon: Boolean = true,
    val skyShowDsos: Boolean = true,
    val skyShowMeteorShowers: Boolean = true,
    val skyShowHorizon: Boolean = true,
    val skyShowEquator: Boolean = false,
    val skyShowEcliptic: Boolean = true,
    val skyShowRaDecGrid: Boolean = false,
    val skyShowAltAzGrid: Boolean = false,
    val skyShowMilkyWay: Boolean = true,
    val skyNightVisionRed: Boolean = false,
    val skySensorModeDefault: Boolean = true,
    val skySensorSmoothing: HeadingSmoothing = HeadingSmoothing.MEDIUM,
    val skyDefaultFovDeg: Float = 65f,
    val skyTimelapseSpeed: SkyTimelapseSpeed = SkyTimelapseSpeed.X60,
    val skyFavorites: Set<String> = emptySet(),
    val plannerDefaultToleranceDeg: Float = 1.0f,
    val plannerDefaultObserverHeightMeters: Float = 1.6f,
    val plannerRefractionEnabled: Boolean = true,
    val plannerDefaultDateRangeDays: Int = 90,
    val hasShownPlannerLimitsInfo: Boolean = false,
    val panchangAyanamsa: AyanamsaSystem = AyanamsaSystem.LAHIRI,
    val panchangMonthSystem: HinduMonthSystem = HinduMonthSystem.AMANTA,
    val panchangYearSystem: HinduYearSystem = HinduYearSystem.CHAITRADI,
    val panchangNamesLanguage: PanchangNamesLanguage = PanchangNamesLanguage.ENGLISH,
    val panchangCityId: String = "",
    val prayerMethod: PrayerCalculationMethod = PrayerCalculationMethod.KARACHI,
    val prayerAsrSchool: AsrJuristicSchool = AsrJuristicSchool.HANAFI,
    val prayerHighLatRule: HighLatitudeRule = HighLatitudeRule.ANGLE_BASED,
    val prayerAdjustments: PrayerAdjustments = PrayerAdjustments(),
    val hijriAdjustmentDays: Int = 0,
    val prayerRemindersEnabled: Boolean = false,
    val rahuKaalReminderEnabled: Boolean = false,
    val showPanchangSummaryCard: Boolean = true,
    val dishashoolTolerance: DishashoolTolerance = DishashoolTolerance.NORMAL,
    val showChandraVasa: Boolean = true,
    val showDishashoolOnDial: Boolean = false,
    val showDishashoolRemedies: Boolean = true,
    val showDevanagariNames: Boolean = true,
    val levelPitchOffsetDeg: Float = 0f,
    val levelRollOffsetDeg: Float = 0f,
    val isLevelCalibrated: Boolean = false,
    val levelCalibrationTimestampMs: Long = 0L,
    val metalDetectorBiasTimestampMs: Long = 0L,
    val metalDetectorBiasRmsUt: Float = 0f,
    val compassCalibration: CompassCalibrationRecord = CompassCalibrationRecord(),
    val arAlignment: ArAlignmentRecord = ArAlignmentRecord(),
    val useCompassMagnetometerBias: Boolean = false,
    val locationSourceMode: LocationSourceMode = LocationSourceMode.AUTOMATIC,
    val onlineFeaturesEnabled: Boolean = false,
    val onlineConsentAccepted: Boolean = false,
    val onlineLocationPrecision: OnlineLocationPrecision = OnlineLocationPrecision.APPROX_1KM,
    val mapProviderPreference: MapProviderPreference = MapProviderPreference.AUTO,
    val hasSeenMapTilesNotice: Boolean = false,
    val onlineElevationOverrideMeters: Double? = null,
) {
    val hideInRecents: Boolean
        get() = screenshotProtection != ScreenshotProtection.OFF

    val metalDetectorSoundEnabled: Boolean
        get() = metalDetectorAudioStyle != MetalAudioStyle.OFF
}

@Immutable
data class LastKnownHeading(
    val headingDegrees: Float? = null,
    val timestampMillis: Long? = null,
    val lastLatitude: Double? = null,
    val lastLongitude: Double? = null,
)

interface SettingsRepository {
    val settingsFlow: Flow<AppSettings>
    val lastHeadingFlow: Flow<LastKnownHeading>
    val onboardingCompletedFlow: Flow<Boolean>

    suspend fun setTheme(theme: ThemePreference)
    suspend fun setDynamicColor(enabled: Boolean)
    suspend fun setNorthMode(northMode: NorthMode)
    suspend fun setDistanceUnit(unit: DistanceUnit)
    suspend fun setSpeedUnit(unit: SpeedUnit) {}
    suspend fun setAltitudeUnit(unit: AltitudeUnit)
    suspend fun setCoordinateFormat(format: CoordinateFormat)
    suspend fun setTimeFormat(format: TimeFormat) {}
    suspend fun setHapticStrength(strength: HapticStrength) {}
    suspend fun setHapticsEnabled(enabled: Boolean)
    suspend fun setKeepScreenOn(enabled: Boolean)
    suspend fun setKeepScreenOnDuringTrip(enabled: Boolean) {}
    suspend fun setTripMaxAccuracyMeters(meters: Float) {}
    suspend fun setHeadingSmoothing(smoothing: HeadingSmoothing)
    suspend fun setVerticalMode(mode: VerticalMode)
    suspend fun setQiblaToleranceDegrees(degrees: Int) {}
    suspend fun setMagneticInterferenceWarningEnabled(enabled: Boolean) {}
    suspend fun setShowHeadingWarningBanner(enabled: Boolean) {}
    suspend fun setInterferenceSensitivity(sensitivity: InterferenceSensitivity) {}
    suspend fun setShowSensorStatusCard(visible: Boolean) {}
    suspend fun setShowDeclinationCard(visible: Boolean) {}
    suspend fun setShowGpsCard(visible: Boolean) {}
    suspend fun setShowTripCard(visible: Boolean) {}
    suspend fun setShowQiblaMarker(visible: Boolean) {}
    suspend fun setShowSunMoonMarkers(visible: Boolean) {}
    suspend fun setAppLockEnabled(enabled: Boolean)
    suspend fun setAppLockTimeout(timeout: AppLockTimeout) {}
    suspend fun setAppLockScope(scope: AppLockScope) {}
    suspend fun setScreenshotProtection(protection: ScreenshotProtection) {}
    suspend fun setHideInRecents(enabled: Boolean)
    suspend fun setPrivacyModeEnabled(enabled: Boolean) {}
    suspend fun setSharedCoordinatePrecision(precision: CoordinatePrecision) {}
    suspend fun setShowShareLocationNotice(enabled: Boolean)
    suspend fun setBacktrackSpacingMeters(meters: Float) {}
    suspend fun setBacktrackMinAccuracyMeters(meters: Float) {}
    suspend fun setBacktrackDefaultReturnMode(mode: BacktrackReturnMode) {}
    suspend fun setBacktrackAutoStop(autoStop: BacktrackAutoStop) {}
    suspend fun setBacktrackWaypointHapticsEnabled(enabled: Boolean) {}
    suspend fun setShowBacktrackCard(visible: Boolean) {}
    suspend fun setHasShownBacktrackWarning(shown: Boolean) {}
    suspend fun setMetalDetectorSensitivity(sensitivity: MetalDetectorSensitivity) {}
    suspend fun setMetalDetectorDefaultMode(mode: MetalDetectorMode) {}
    suspend fun setMetalDetectorAudioStyle(style: MetalAudioStyle) {}
    suspend fun setMetalDetectorSoundEnabled(enabled: Boolean) {}
    suspend fun setMetalDetectorHapticsEnabled(enabled: Boolean) {}
    suspend fun setMetalDetectorGraphWindowSeconds(seconds: Int) {}
    suspend fun saveMetalDetectorSensorBias(bias: SensorBias) {}
    suspend fun clearMetalDetectorSensorBias() {}
    suspend fun setHasShownMetalDetectorInfo(shown: Boolean) {}
    suspend fun setVibrationDefaultMode(mode: VibrationMode) {}
    suspend fun setVibrationUnit(unit: VibrationUnit) {}
    suspend fun setVibrationGraphWindowSeconds(seconds: Int) {}
    suspend fun setVibrationFftWindowSize(size: Int) {}
    suspend fun setVibrationTriggerThresholdMps2(thresholdMps2: Float) {}
    suspend fun setVibrationAlertMode(alertMode: VibrationAlertMode) {}
    suspend fun setVibrationKeepScreenOn(enabled: Boolean) {}
    suspend fun setSkyMagnitudeLimit(mag: Float) {}
    suspend fun setSkyLabelDensity(density: SkyLabelDensity) {}
    suspend fun setSkyNamesLanguage(language: SkyNamesLanguage) {}
    suspend fun setSkyShowConstellationLines(enabled: Boolean) {}
    suspend fun setSkyShowConstellationLabels(enabled: Boolean) {}
    suspend fun setSkyShowStarLabels(enabled: Boolean) {}
    suspend fun setSkyShowPlanets(enabled: Boolean) {}
    suspend fun setSkyShowSunMoon(enabled: Boolean) {}
    suspend fun setSkyShowDsos(enabled: Boolean) {}
    suspend fun setSkyShowMeteorShowers(enabled: Boolean) {}
    suspend fun setSkyShowHorizon(enabled: Boolean) {}
    suspend fun setSkyShowEquator(enabled: Boolean) {}
    suspend fun setSkyShowEcliptic(enabled: Boolean) {}
    suspend fun setSkyShowRaDecGrid(enabled: Boolean) {}
    suspend fun setSkyShowAltAzGrid(enabled: Boolean) {}
    suspend fun setSkyShowMilkyWay(enabled: Boolean) {}
    suspend fun setSkyNightVisionRed(enabled: Boolean) {}
    suspend fun setSkySensorModeDefault(enabled: Boolean) {}
    suspend fun setSkySensorSmoothing(smoothing: HeadingSmoothing) {}
    suspend fun setSkyDefaultFovDeg(fovDeg: Float) {}
    suspend fun setSkyTimelapseSpeed(speed: SkyTimelapseSpeed) {}
    suspend fun toggleSkyFavorite(targetId: String) {}
    suspend fun setPlannerDefaultToleranceDeg(toleranceDeg: Float) {}
    suspend fun setPlannerDefaultObserverHeightMeters(heightMeters: Float) {}
    suspend fun setPlannerRefractionEnabled(enabled: Boolean) {}
    suspend fun setPlannerDefaultDateRangeDays(days: Int) {}
    suspend fun setHasShownPlannerLimitsInfo(shown: Boolean) {}
    suspend fun setPanchangAyanamsa(system: AyanamsaSystem) {}
    suspend fun setPanchangMonthSystem(system: HinduMonthSystem) {}
    suspend fun setPanchangYearSystem(system: HinduYearSystem) {}
    suspend fun setPanchangNamesLanguage(language: PanchangNamesLanguage) {}
    suspend fun setPanchangCityId(cityId: String) {}
    suspend fun setPrayerMethod(method: PrayerCalculationMethod) {}
    suspend fun setPrayerAsrSchool(school: AsrJuristicSchool) {}
    suspend fun setPrayerHighLatRule(rule: HighLatitudeRule) {}
    suspend fun setPrayerAdjustments(adjustments: PrayerAdjustments) {}
    suspend fun setHijriAdjustmentDays(days: Int) {}
    suspend fun setPrayerRemindersEnabled(enabled: Boolean) {}
    suspend fun setRahuKaalReminderEnabled(enabled: Boolean) {}
    suspend fun setShowPanchangSummaryCard(visible: Boolean) {}
    suspend fun setDishashoolTolerance(tolerance: DishashoolTolerance) {}
    suspend fun setShowChandraVasa(visible: Boolean) {}
    suspend fun setShowDishashoolOnDial(visible: Boolean) {}
    suspend fun setShowDishashoolRemedies(visible: Boolean) {}
    suspend fun setShowDevanagariNames(visible: Boolean) {}
    suspend fun applyPanchangRegionalPreset(preset: PanchangRegionalPreset) {}
    suspend fun saveLevelCalibration(pitchOffsetDeg: Float, rollOffsetDeg: Float) {}
    suspend fun clearLevelCalibration() {}
    suspend fun saveCompassCalibration(record: CompassCalibrationRecord) {}
    suspend fun clearCompassCalibration() {}
    suspend fun saveArAlignment(record: ArAlignmentRecord) {}
    suspend fun setArAlignmentApplyToWholeCompass(apply: Boolean) {}
    suspend fun clearArAlignment() {}
    suspend fun clearAllCalibrations() {}
    suspend fun setUseCompassMagnetometerBias(enabled: Boolean) {}
    suspend fun setLocationSourceMode(mode: LocationSourceMode) {}
    suspend fun setOnlineFeaturesEnabled(enabled: Boolean) {}
    suspend fun setOnlineConsentAccepted(accepted: Boolean) {}
    suspend fun setOnlineLocationPrecision(precision: OnlineLocationPrecision) {}
    suspend fun setMapProviderPreference(provider: MapProviderPreference) {}
    suspend fun setHasSeenMapTilesNotice(seen: Boolean) {}
    suspend fun setOnlineElevationOverrideMeters(elevationMeters: Double?) {}
    suspend fun updateLastKnownLocation(latitude: Double, longitude: Double) {}
    suspend fun updateLastHeading(headingDegrees: Float, timestampMillis: Long)
    suspend fun setOnboardingCompleted(completed: Boolean)
    suspend fun resetToDefaults()
    suspend fun eraseAllAppData() {
        resetToDefaults()
    }
}
