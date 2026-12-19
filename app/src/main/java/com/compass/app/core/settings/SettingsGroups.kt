package com.compass.app.core.settings

import androidx.compose.runtime.Immutable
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
import com.compass.app.data.NorthMode
import com.compass.app.data.ScreenshotProtection
import com.compass.app.data.SettingsRepository
import com.compass.app.data.SkyLabelDensity
import com.compass.app.data.SkyNamesLanguage
import com.compass.app.data.SkyTimelapseSpeed
import com.compass.app.data.SpeedUnit
import com.compass.app.data.ThemePreference
import com.compass.app.data.TimeFormat
import com.compass.app.data.VerticalMode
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
import com.compass.app.utils.MetalDetectorSensitivity
import com.compass.app.utils.PanchangNamesLanguage
import com.compass.app.utils.PrayerAdjustments
import com.compass.app.utils.PrayerCalculationMethod
import com.compass.app.utils.SensorBias
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

@Immutable
data class CompassSettingsGroup(
    val theme: ThemePreference,
    val dynamicColor: Boolean,
    val northMode: NorthMode,
    val headingSmoothing: HeadingSmoothing,
    val verticalMode: VerticalMode,
    val keepScreenOn: Boolean,
    val hapticStrength: HapticStrength,
    val qiblaToleranceDegrees: Int,
    val magneticInterferenceWarningEnabled: Boolean,
    val showHeadingWarningBanner: Boolean,
    val interferenceSensitivity: InterferenceSensitivity,
    val useCompassMagnetometerBias: Boolean,
    val levelPitchOffsetDeg: Float,
    val levelRollOffsetDeg: Float,
    val isLevelCalibrated: Boolean,
)

@Immutable
data class LocationSettingsGroup(
    val sourceMode: LocationSourceMode,
    val maxAccuracyMeters: Float,
    val coordinateFormat: CoordinateFormat,
    val sharedCoordinatePrecision: CoordinatePrecision,
    val showShareLocationNotice: Boolean,
    val privacyModeEnabled: Boolean,
)

@Immutable
data class UnitsSettingsGroup(
    val distanceUnit: DistanceUnit,
    val speedUnit: SpeedUnit,
    val altitudeUnit: AltitudeUnit,
    val coordinateFormat: CoordinateFormat,
    val timeFormat: TimeFormat,
)

@Immutable
data class SkySettingsGroup(
    val magnitudeLimit: Float,
    val labelDensity: SkyLabelDensity,
    val namesLanguage: SkyNamesLanguage,
    val showConstellationLines: Boolean,
    val showConstellationLabels: Boolean,
    val showStarLabels: Boolean,
    val showPlanets: Boolean,
    val showSunMoon: Boolean,
    val showDsos: Boolean,
    val showMeteorShowers: Boolean,
    val showHorizon: Boolean,
    val showEquator: Boolean,
    val showEcliptic: Boolean,
    val showRaDecGrid: Boolean,
    val showAltAzGrid: Boolean,
    val showMilkyWay: Boolean,
    val nightVisionRed: Boolean,
    val sensorModeDefault: Boolean,
    val sensorSmoothing: HeadingSmoothing,
    val defaultFovDeg: Float,
    val timelapseSpeed: SkyTimelapseSpeed,
    val favorites: Set<String>,
)

@Immutable
data class PanchangPrayerSettingsGroup(
    val ayanamsa: AyanamsaSystem,
    val monthSystem: HinduMonthSystem,
    val yearSystem: HinduYearSystem,
    val namesLanguage: PanchangNamesLanguage,
    val cityId: String,
    val prayerMethod: PrayerCalculationMethod,
    val prayerAsrSchool: AsrJuristicSchool,
    val prayerHighLatRule: HighLatitudeRule,
    val prayerAdjustments: PrayerAdjustments,
    val hijriAdjustmentDays: Int,
    val prayerRemindersEnabled: Boolean,
    val rahuKaalReminderEnabled: Boolean,
    val dishashoolTolerance: DishashoolTolerance,
    val showChandraVasa: Boolean,
    val showDishashoolOnDial: Boolean,
    val showDishashoolRemedies: Boolean,
    val showDevanagariNames: Boolean,
)

@Immutable
data class PlannerSettingsGroup(
    val defaultToleranceDeg: Float,
    val defaultObserverHeightMeters: Float,
    val refractionEnabled: Boolean,
    val defaultDateRangeDays: Int,
    val hasShownLimitsInfo: Boolean,
)

@Immutable
data class TripSettingsGroup(
    val speedUnit: SpeedUnit,
    val distanceUnit: DistanceUnit,
    val keepScreenOnDuringTrip: Boolean,
    val maxAccuracyMeters: Float,
    val showTripCard: Boolean,
)

@Immutable
data class BacktrackSettingsGroup(
    val spacingMeters: Float,
    val minAccuracyMeters: Float,
    val defaultReturnMode: BacktrackReturnMode,
    val autoStop: BacktrackAutoStop,
    val waypointHapticsEnabled: Boolean,
    val showBacktrackCard: Boolean,
    val hasShownWarning: Boolean,
)

@Immutable
data class MetalSettingsGroup(
    val sensitivity: MetalDetectorSensitivity,
    val defaultMode: MetalDetectorMode,
    val audioStyle: MetalAudioStyle,
    val hapticsEnabled: Boolean,
    val graphWindowSeconds: Int,
    val sensorBias: SensorBias,
    val hasShownInfo: Boolean,
)

@Immutable
data class PrivacySettingsGroup(
    val appLockEnabled: Boolean,
    val appLockTimeout: AppLockTimeout,
    val appLockScope: AppLockScope,
    val screenshotProtection: ScreenshotProtection,
    val privacyModeEnabled: Boolean,
    val sharedCoordinatePrecision: CoordinatePrecision,
    val showShareLocationNotice: Boolean,
)

fun AppSettings.toCompassGroup(): CompassSettingsGroup = CompassSettingsGroup(
    theme = theme,
    dynamicColor = dynamicColor,
    northMode = northMode,
    headingSmoothing = headingSmoothing,
    verticalMode = verticalMode,
    keepScreenOn = keepScreenOn,
    hapticStrength = hapticStrength,
    qiblaToleranceDegrees = qiblaToleranceDegrees,
    magneticInterferenceWarningEnabled = magneticInterferenceWarningEnabled,
    showHeadingWarningBanner = showHeadingWarningBanner,
    interferenceSensitivity = interferenceSensitivity,
    useCompassMagnetometerBias = useCompassMagnetometerBias,
    levelPitchOffsetDeg = levelPitchOffsetDeg,
    levelRollOffsetDeg = levelRollOffsetDeg,
    isLevelCalibrated = isLevelCalibrated,
)

fun AppSettings.toLocationGroup(): LocationSettingsGroup = LocationSettingsGroup(
    sourceMode = locationSourceMode,
    maxAccuracyMeters = tripMaxAccuracyMeters,
    coordinateFormat = coordinateFormat,
    sharedCoordinatePrecision = sharedCoordinatePrecision,
    showShareLocationNotice = showShareLocationNotice,
    privacyModeEnabled = privacyModeEnabled,
)

fun AppSettings.toUnitsGroup(): UnitsSettingsGroup = UnitsSettingsGroup(
    distanceUnit = distanceUnit,
    speedUnit = speedUnit,
    altitudeUnit = altitudeUnit,
    coordinateFormat = coordinateFormat,
    timeFormat = timeFormat,
)

fun AppSettings.toSkyGroup(): SkySettingsGroup = SkySettingsGroup(
    magnitudeLimit = skyMagnitudeLimit,
    labelDensity = skyLabelDensity,
    namesLanguage = skyNamesLanguage,
    showConstellationLines = skyShowConstellationLines,
    showConstellationLabels = skyShowConstellationLabels,
    showStarLabels = skyShowStarLabels,
    showPlanets = skyShowPlanets,
    showSunMoon = skyShowSunMoon,
    showDsos = skyShowDsos,
    showMeteorShowers = skyShowMeteorShowers,
    showHorizon = skyShowHorizon,
    showEquator = skyShowEquator,
    showEcliptic = skyShowEcliptic,
    showRaDecGrid = skyShowRaDecGrid,
    showAltAzGrid = skyShowAltAzGrid,
    showMilkyWay = skyShowMilkyWay,
    nightVisionRed = skyNightVisionRed,
    sensorModeDefault = skySensorModeDefault,
    sensorSmoothing = skySensorSmoothing,
    defaultFovDeg = skyDefaultFovDeg,
    timelapseSpeed = skyTimelapseSpeed,
    favorites = skyFavorites,
)

fun AppSettings.toPanchangPrayerGroup(): PanchangPrayerSettingsGroup = PanchangPrayerSettingsGroup(
    ayanamsa = panchangAyanamsa,
    monthSystem = panchangMonthSystem,
    yearSystem = panchangYearSystem,
    namesLanguage = panchangNamesLanguage,
    cityId = panchangCityId,
    prayerMethod = prayerMethod,
    prayerAsrSchool = prayerAsrSchool,
    prayerHighLatRule = prayerHighLatRule,
    prayerAdjustments = prayerAdjustments,
    hijriAdjustmentDays = hijriAdjustmentDays,
    prayerRemindersEnabled = prayerRemindersEnabled,
    rahuKaalReminderEnabled = rahuKaalReminderEnabled,
    dishashoolTolerance = dishashoolTolerance,
    showChandraVasa = showChandraVasa,
    showDishashoolOnDial = showDishashoolOnDial,
    showDishashoolRemedies = showDishashoolRemedies,
    showDevanagariNames = showDevanagariNames,
)

fun AppSettings.toPlannerGroup(): PlannerSettingsGroup = PlannerSettingsGroup(
    defaultToleranceDeg = plannerDefaultToleranceDeg,
    defaultObserverHeightMeters = plannerDefaultObserverHeightMeters,
    refractionEnabled = plannerRefractionEnabled,
    defaultDateRangeDays = plannerDefaultDateRangeDays,
    hasShownLimitsInfo = hasShownPlannerLimitsInfo,
)

fun AppSettings.toTripGroup(): TripSettingsGroup = TripSettingsGroup(
    speedUnit = speedUnit,
    distanceUnit = distanceUnit,
    keepScreenOnDuringTrip = keepScreenOnDuringTrip,
    maxAccuracyMeters = tripMaxAccuracyMeters,
    showTripCard = showTripCard,
)

fun AppSettings.toBacktrackGroup(): BacktrackSettingsGroup = BacktrackSettingsGroup(
    spacingMeters = backtrackSpacingMeters,
    minAccuracyMeters = backtrackMinAccuracyMeters,
    defaultReturnMode = backtrackDefaultReturnMode,
    autoStop = backtrackAutoStop,
    waypointHapticsEnabled = backtrackWaypointHapticsEnabled,
    showBacktrackCard = showBacktrackCard,
    hasShownWarning = hasShownBacktrackWarning,
)

fun AppSettings.toMetalGroup(): MetalSettingsGroup = MetalSettingsGroup(
    sensitivity = metalDetectorSensitivity,
    defaultMode = metalDetectorDefaultMode,
    audioStyle = metalDetectorAudioStyle,
    hapticsEnabled = metalDetectorHapticsEnabled,
    graphWindowSeconds = metalDetectorGraphWindowSeconds,
    sensorBias = metalDetectorSensorBias,
    hasShownInfo = hasShownMetalDetectorInfo,
)

fun AppSettings.toPrivacyGroup(): PrivacySettingsGroup = PrivacySettingsGroup(
    appLockEnabled = appLockEnabled,
    appLockTimeout = appLockTimeout,
    appLockScope = appLockScope,
    screenshotProtection = screenshotProtection,
    privacyModeEnabled = privacyModeEnabled,
    sharedCoordinatePrecision = sharedCoordinatePrecision,
    showShareLocationNotice = showShareLocationNotice,
)

// Typed grouped Flows on SettingsRepository
fun SettingsRepository.compassSettingsFlow(): Flow<CompassSettingsGroup> =
    settingsFlow.map { it.toCompassGroup() }.distinctUntilChanged()

fun SettingsRepository.locationSettingsFlow(): Flow<LocationSettingsGroup> =
    settingsFlow.map { it.toLocationGroup() }.distinctUntilChanged()

fun SettingsRepository.unitsSettingsFlow(): Flow<UnitsSettingsGroup> =
    settingsFlow.map { it.toUnitsGroup() }.distinctUntilChanged()

fun SettingsRepository.skySettingsFlow(): Flow<SkySettingsGroup> =
    settingsFlow.map { it.toSkyGroup() }.distinctUntilChanged()

fun SettingsRepository.panchangPrayerSettingsFlow(): Flow<PanchangPrayerSettingsGroup> =
    settingsFlow.map { it.toPanchangPrayerGroup() }.distinctUntilChanged()

fun SettingsRepository.plannerSettingsFlow(): Flow<PlannerSettingsGroup> =
    settingsFlow.map { it.toPlannerGroup() }.distinctUntilChanged()

fun SettingsRepository.tripSettingsFlow(): Flow<TripSettingsGroup> =
    settingsFlow.map { it.toTripGroup() }.distinctUntilChanged()

fun SettingsRepository.backtrackSettingsFlow(): Flow<BacktrackSettingsGroup> =
    settingsFlow.map { it.toBacktrackGroup() }.distinctUntilChanged()

fun SettingsRepository.metalSettingsFlow(): Flow<MetalSettingsGroup> =
    settingsFlow.map { it.toMetalGroup() }.distinctUntilChanged()

fun SettingsRepository.privacySettingsFlow(): Flow<PrivacySettingsGroup> =
    settingsFlow.map { it.toPrivacyGroup() }.distinctUntilChanged()
