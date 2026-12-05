package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.utils.BacktrackAutoStop
import com.example.utils.BacktrackRecorder
import com.example.utils.BacktrackReturnMode
import com.example.utils.MetalAudioStyle
import com.example.utils.MetalDetectorMode
import com.example.utils.MetalDetectorSensitivity
import com.example.utils.SensorBias
import com.example.utils.VibrationAlertMode
import com.example.utils.VibrationEngine
import com.example.utils.VibrationMode
import com.example.utils.VibrationUnit
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import java.io.IOException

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
    val screenshotProtection: ScreenshotProtection = ScreenshotProtection.ENTIRE_APP,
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
) {
    val hideInRecents: Boolean
        get() = screenshotProtection != ScreenshotProtection.OFF

    val metalDetectorSoundEnabled: Boolean
        get() = metalDetectorAudioStyle != MetalAudioStyle.OFF
}

data class LastKnownHeading(
    val headingDegrees: Float? = null,
    val timestampMillis: Long? = null,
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
    suspend fun updateLastHeading(headingDegrees: Float, timestampMillis: Long)
    suspend fun setOnboardingCompleted(completed: Boolean)
    suspend fun resetToDefaults()
    suspend fun eraseAllAppData() {
        resetToDefaults()
    }
}

private val Context.compassDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "compass_settings",
)

class DataStoreSettingsRepository private constructor(
    private val dataStore: DataStore<Preferences>,
) : SettingsRepository {

    constructor(context: Context) : this(context.applicationContext.compassDataStore)

    private val safeDataFlow: Flow<Preferences> = dataStore.data.catch { exception ->
        if (exception is IOException) {
            emit(emptyPreferences())
        } else {
            throw exception
        }
    }

    override val settingsFlow: Flow<AppSettings> = safeDataFlow.map { prefs ->
        val defaults = AppSettings()
        val parsedDistanceUnit = parseEnum(prefs[KEY_DISTANCE_UNIT], defaults.distanceUnit)
        val fallbackSpeedUnit = if (parsedDistanceUnit == DistanceUnit.MILES) {
            SpeedUnit.MPH
        } else {
            defaults.speedUnit
        }

        val parsedHapticStrength = prefs[KEY_HAPTIC_STRENGTH]?.let {
            parseEnum(it, defaults.hapticStrength)
        } ?: run {
            val legacyHaptics = prefs[KEY_HAPTICS_ENABLED]
            if (legacyHaptics == false) HapticStrength.OFF else defaults.hapticStrength
        }

        val parsedScreenshotProtection = prefs[KEY_SCREENSHOT_PROTECTION]?.let {
            parseEnum(it, defaults.screenshotProtection)
        } ?: defaults.screenshotProtection

        val rawTolerance = prefs[KEY_QIBLA_TOLERANCE_DEGREES] ?: defaults.qiblaToleranceDegrees
        val clampedTolerance = when {
            rawTolerance <= 1 -> 1
            rawTolerance >= 5 -> 5
            else -> 3
        }

        AppSettings(
            theme = parseEnum(prefs[KEY_THEME], defaults.theme),
            dynamicColor = prefs[KEY_DYNAMIC_COLOR] ?: defaults.dynamicColor,
            northMode = parseEnum(prefs[KEY_NORTH_MODE], defaults.northMode),
            distanceUnit = parsedDistanceUnit,
            speedUnit = parseEnum(prefs[KEY_SPEED_UNIT], fallbackSpeedUnit),
            altitudeUnit = parseEnum(prefs[KEY_ALTITUDE_UNIT], defaults.altitudeUnit),
            coordinateFormat = parseEnum(prefs[KEY_COORDINATE_FORMAT], defaults.coordinateFormat),
            timeFormat = parseEnum(prefs[KEY_TIME_FORMAT], defaults.timeFormat),
            hapticStrength = parsedHapticStrength,
            hapticsEnabled = parsedHapticStrength != HapticStrength.OFF,
            keepScreenOn = prefs[KEY_KEEP_SCREEN_ON] ?: defaults.keepScreenOn,
            keepScreenOnDuringTrip = prefs[KEY_KEEP_SCREEN_ON_DURING_TRIP] ?: defaults.keepScreenOnDuringTrip,
            tripMaxAccuracyMeters = (prefs[KEY_TRIP_MAX_ACCURACY_METERS] ?: defaults.tripMaxAccuracyMeters)
                .coerceIn(5f, 100f),
            headingSmoothing = parseEnum(prefs[KEY_HEADING_SMOOTHING], defaults.headingSmoothing),
            verticalMode = parseEnum(prefs[KEY_VERTICAL_MODE], defaults.verticalMode),
            qiblaToleranceDegrees = clampedTolerance,
            magneticInterferenceWarningEnabled = prefs[KEY_INTERFERENCE_WARNING_ENABLED]
                ?: defaults.magneticInterferenceWarningEnabled,
            interferenceSensitivity = parseEnum(prefs[KEY_INTERFERENCE_SENSITIVITY], defaults.interferenceSensitivity),
            showSensorStatusCard = prefs[KEY_SHOW_SENSOR_STATUS_CARD] ?: defaults.showSensorStatusCard,
            showDeclinationCard = prefs[KEY_SHOW_DECLINATION_CARD] ?: defaults.showDeclinationCard,
            showGpsCard = prefs[KEY_SHOW_GPS_CARD] ?: defaults.showGpsCard,
            showTripCard = prefs[KEY_SHOW_TRIP_CARD] ?: defaults.showTripCard,
            showQiblaMarker = prefs[KEY_SHOW_QIBLA_MARKER] ?: defaults.showQiblaMarker,
            showSunMoonMarkers = prefs[KEY_SHOW_SUN_MOON_MARKERS] ?: defaults.showSunMoonMarkers,
            appLockEnabled = prefs[KEY_APP_LOCK_ENABLED] ?: defaults.appLockEnabled,
            appLockTimeout = parseEnum(prefs[KEY_APP_LOCK_TIMEOUT], defaults.appLockTimeout),
            appLockScope = parseEnum(prefs[KEY_APP_LOCK_SCOPE], defaults.appLockScope),
            screenshotProtection = parsedScreenshotProtection,
            privacyModeEnabled = prefs[KEY_PRIVACY_MODE_ENABLED] ?: defaults.privacyModeEnabled,
            sharedCoordinatePrecision = parseEnum(
                prefs[KEY_SHARED_COORD_PRECISION],
                defaults.sharedCoordinatePrecision,
            ),
            showShareLocationNotice = prefs[KEY_SHOW_SHARE_LOCATION_NOTICE] ?: defaults.showShareLocationNotice,
            backtrackSpacingMeters = (prefs[KEY_BACKTRACK_SPACING_METERS] ?: defaults.backtrackSpacingMeters)
                .coerceIn(BacktrackRecorder.MIN_SPACING_METERS, BacktrackRecorder.MAX_SPACING_METERS),
            backtrackMinAccuracyMeters = (prefs[KEY_BACKTRACK_MIN_ACCURACY_METERS] ?: defaults.backtrackMinAccuracyMeters)
                .coerceIn(
                    BacktrackRecorder.MIN_CONFIGURABLE_ACCURACY_METERS,
                    BacktrackRecorder.MAX_CONFIGURABLE_ACCURACY_METERS,
                ),
            backtrackDefaultReturnMode = parseEnum(
                prefs[KEY_BACKTRACK_RETURN_MODE],
                defaults.backtrackDefaultReturnMode,
            ),
            backtrackAutoStop = parseEnum(prefs[KEY_BACKTRACK_AUTO_STOP], defaults.backtrackAutoStop),
            backtrackWaypointHapticsEnabled = prefs[KEY_BACKTRACK_WAYPOINT_HAPTICS]
                ?: defaults.backtrackWaypointHapticsEnabled,
            showBacktrackCard = prefs[KEY_SHOW_BACKTRACK_CARD] ?: defaults.showBacktrackCard,
            hasShownBacktrackWarning = prefs[KEY_HAS_SHOWN_BACKTRACK_WARNING] ?: defaults.hasShownBacktrackWarning,
            metalDetectorSensitivity = parseEnum(
                prefs[KEY_METAL_SENSITIVITY],
                defaults.metalDetectorSensitivity,
            ),
            metalDetectorDefaultMode = parseEnum(
                prefs[KEY_METAL_DEFAULT_MODE],
                defaults.metalDetectorDefaultMode,
            ),
            metalDetectorAudioStyle = prefs[KEY_METAL_AUDIO_STYLE]?.let {
                parseEnum(it, defaults.metalDetectorAudioStyle)
            } ?: run {
                val legacySound = prefs[KEY_METAL_SOUND_ENABLED]
                if (legacySound == false) MetalAudioStyle.OFF else defaults.metalDetectorAudioStyle
            },
            metalDetectorHapticsEnabled = prefs[KEY_METAL_HAPTICS_ENABLED] ?: defaults.metalDetectorHapticsEnabled,
            metalDetectorGraphWindowSeconds = when (prefs[KEY_METAL_GRAPH_WINDOW_SECONDS]) {
                10 -> 10
                30 -> 30
                else -> defaults.metalDetectorGraphWindowSeconds
            },
            metalDetectorSensorBias = run {
                val calibrated = prefs[KEY_METAL_BIAS_CALIBRATED] ?: false
                if (calibrated) {
                    val bx = prefs[KEY_METAL_BIAS_X] ?: 0f
                    val by = prefs[KEY_METAL_BIAS_Y] ?: 0f
                    val bz = prefs[KEY_METAL_BIAS_Z] ?: 0f
                    if (bx.isFinite() && by.isFinite() && bz.isFinite()) {
                        SensorBias(xUt = bx, yUt = by, zUt = bz, isCalibrated = true)
                    } else {
                        SensorBias()
                    }
                } else {
                    SensorBias()
                }
            },
            hasShownMetalDetectorInfo = prefs[KEY_HAS_SHOWN_METAL_INFO] ?: defaults.hasShownMetalDetectorInfo,
            vibrationDefaultMode = parseEnum(
                prefs[KEY_VIBRATION_DEFAULT_MODE],
                defaults.vibrationDefaultMode,
            ),
            vibrationUnit = parseEnum(
                prefs[KEY_VIBRATION_UNIT],
                defaults.vibrationUnit,
            ),
            vibrationGraphWindowSeconds = when (prefs[KEY_VIBRATION_GRAPH_WINDOW_SECONDS]) {
                10 -> 10
                30 -> 30
                60 -> 60
                else -> defaults.vibrationGraphWindowSeconds
            },
            vibrationFftWindowSize = when (prefs[KEY_VIBRATION_FFT_WINDOW_SIZE]) {
                512 -> 512
                256 -> 256
                else -> defaults.vibrationFftWindowSize
            },
            vibrationTriggerThresholdMps2 = (
                prefs[KEY_VIBRATION_TRIGGER_THRESHOLD_MPS2] ?: defaults.vibrationTriggerThresholdMps2
                ).coerceIn(
                VibrationEngine.MIN_USER_TRIGGER_MPS2,
                VibrationEngine.MAX_USER_TRIGGER_MPS2,
            ),
            vibrationAlertMode = parseEnum(
                prefs[KEY_VIBRATION_ALERT_MODE],
                defaults.vibrationAlertMode,
            ),
            vibrationKeepScreenOn = prefs[KEY_VIBRATION_KEEP_SCREEN_ON] ?: defaults.vibrationKeepScreenOn,
            skyMagnitudeLimit = (prefs[KEY_SKY_MAG_LIMIT] ?: defaults.skyMagnitudeLimit).coerceIn(3.0f, 6.5f),
            skyLabelDensity = parseEnum(prefs[KEY_SKY_LABEL_DENSITY], defaults.skyLabelDensity),
            skyNamesLanguage = parseEnum(prefs[KEY_SKY_NAMES_LANGUAGE], defaults.skyNamesLanguage),
            skyShowConstellationLines = prefs[KEY_SKY_SHOW_CON_LINES] ?: defaults.skyShowConstellationLines,
            skyShowConstellationLabels = prefs[KEY_SKY_SHOW_CON_LABELS] ?: defaults.skyShowConstellationLabels,
            skyShowStarLabels = prefs[KEY_SKY_SHOW_STAR_LABELS] ?: defaults.skyShowStarLabels,
            skyShowPlanets = prefs[KEY_SKY_SHOW_PLANETS] ?: defaults.skyShowPlanets,
            skyShowSunMoon = prefs[KEY_SKY_SHOW_SUN_MOON] ?: defaults.skyShowSunMoon,
            skyShowDsos = prefs[KEY_SKY_SHOW_DSOS] ?: defaults.skyShowDsos,
            skyShowMeteorShowers = prefs[KEY_SKY_SHOW_METEORS] ?: defaults.skyShowMeteorShowers,
            skyShowHorizon = prefs[KEY_SKY_SHOW_HORIZON] ?: defaults.skyShowHorizon,
            skyShowEquator = prefs[KEY_SKY_SHOW_EQUATOR] ?: defaults.skyShowEquator,
            skyShowEcliptic = prefs[KEY_SKY_SHOW_ECLIPTIC] ?: defaults.skyShowEcliptic,
            skyShowRaDecGrid = prefs[KEY_SKY_SHOW_RADEC_GRID] ?: defaults.skyShowRaDecGrid,
            skyShowAltAzGrid = prefs[KEY_SKY_SHOW_ALTAZ_GRID] ?: defaults.skyShowAltAzGrid,
            skyShowMilkyWay = prefs[KEY_SKY_SHOW_MILKY_WAY] ?: defaults.skyShowMilkyWay,
            skyNightVisionRed = prefs[KEY_SKY_NIGHT_RED] ?: defaults.skyNightVisionRed,
            skySensorModeDefault = prefs[KEY_SKY_SENSOR_MODE] ?: defaults.skySensorModeDefault,
            skySensorSmoothing = parseEnum(prefs[KEY_SKY_SENSOR_SMOOTHING], defaults.skySensorSmoothing),
            skyDefaultFovDeg = (prefs[KEY_SKY_DEFAULT_FOV] ?: defaults.skyDefaultFovDeg).coerceIn(10f, 120f),
            skyTimelapseSpeed = parseEnum(prefs[KEY_SKY_TIMELAPSE_SPEED], defaults.skyTimelapseSpeed),
            skyFavorites = prefs[KEY_SKY_FAVORITES] ?: defaults.skyFavorites,
        )
    }

    override val lastHeadingFlow: Flow<LastKnownHeading> = safeDataFlow.map { prefs ->
        LastKnownHeading(
            headingDegrees = prefs[KEY_LAST_HEADING_DEGREES],
            timestampMillis = prefs[KEY_LAST_HEADING_TIMESTAMP_MS],
        )
    }

    override val onboardingCompletedFlow: Flow<Boolean> = safeDataFlow.map { prefs ->
        prefs[KEY_ONBOARDING_COMPLETED] ?: false
    }

    override suspend fun setTheme(theme: ThemePreference) {
        dataStore.edit { it[KEY_THEME] = theme.name }
    }

    override suspend fun setDynamicColor(enabled: Boolean) {
        dataStore.edit { it[KEY_DYNAMIC_COLOR] = enabled }
    }

    override suspend fun setNorthMode(northMode: NorthMode) {
        dataStore.edit { it[KEY_NORTH_MODE] = northMode.name }
    }

    override suspend fun setDistanceUnit(unit: DistanceUnit) {
        dataStore.edit { it[KEY_DISTANCE_UNIT] = unit.name }
    }

    override suspend fun setSpeedUnit(unit: SpeedUnit) {
        dataStore.edit { it[KEY_SPEED_UNIT] = unit.name }
    }

    override suspend fun setAltitudeUnit(unit: AltitudeUnit) {
        dataStore.edit { it[KEY_ALTITUDE_UNIT] = unit.name }
    }

    override suspend fun setCoordinateFormat(format: CoordinateFormat) {
        dataStore.edit { it[KEY_COORDINATE_FORMAT] = format.name }
    }

    override suspend fun setTimeFormat(format: TimeFormat) {
        dataStore.edit { it[KEY_TIME_FORMAT] = format.name }
    }

    override suspend fun setHapticStrength(strength: HapticStrength) {
        dataStore.edit {
            it[KEY_HAPTIC_STRENGTH] = strength.name
            it[KEY_HAPTICS_ENABLED] = strength != HapticStrength.OFF
        }
    }

    override suspend fun setHapticsEnabled(enabled: Boolean) {
        setHapticStrength(if (enabled) HapticStrength.LIGHT else HapticStrength.OFF)
    }

    override suspend fun setKeepScreenOn(enabled: Boolean) {
        dataStore.edit { it[KEY_KEEP_SCREEN_ON] = enabled }
    }

    override suspend fun setKeepScreenOnDuringTrip(enabled: Boolean) {
        dataStore.edit { it[KEY_KEEP_SCREEN_ON_DURING_TRIP] = enabled }
    }

    override suspend fun setTripMaxAccuracyMeters(meters: Float) {
        dataStore.edit { it[KEY_TRIP_MAX_ACCURACY_METERS] = meters.coerceIn(5f, 100f) }
    }

    override suspend fun setHeadingSmoothing(smoothing: HeadingSmoothing) {
        dataStore.edit { it[KEY_HEADING_SMOOTHING] = smoothing.name }
    }

    override suspend fun setVerticalMode(mode: VerticalMode) {
        dataStore.edit { it[KEY_VERTICAL_MODE] = mode.name }
    }

    override suspend fun setQiblaToleranceDegrees(degrees: Int) {
        val clamped = when {
            degrees <= 1 -> 1
            degrees >= 5 -> 5
            else -> 3
        }
        dataStore.edit { it[KEY_QIBLA_TOLERANCE_DEGREES] = clamped }
    }

    override suspend fun setMagneticInterferenceWarningEnabled(enabled: Boolean) {
        dataStore.edit { it[KEY_INTERFERENCE_WARNING_ENABLED] = enabled }
    }

    override suspend fun setInterferenceSensitivity(sensitivity: InterferenceSensitivity) {
        dataStore.edit { it[KEY_INTERFERENCE_SENSITIVITY] = sensitivity.name }
    }

    override suspend fun setShowSensorStatusCard(visible: Boolean) {
        dataStore.edit { it[KEY_SHOW_SENSOR_STATUS_CARD] = visible }
    }

    override suspend fun setShowDeclinationCard(visible: Boolean) {
        dataStore.edit { it[KEY_SHOW_DECLINATION_CARD] = visible }
    }

    override suspend fun setShowGpsCard(visible: Boolean) {
        dataStore.edit { it[KEY_SHOW_GPS_CARD] = visible }
    }

    override suspend fun setShowTripCard(visible: Boolean) {
        dataStore.edit { it[KEY_SHOW_TRIP_CARD] = visible }
    }

    override suspend fun setShowQiblaMarker(visible: Boolean) {
        dataStore.edit { it[KEY_SHOW_QIBLA_MARKER] = visible }
    }

    override suspend fun setShowSunMoonMarkers(visible: Boolean) {
        dataStore.edit { it[KEY_SHOW_SUN_MOON_MARKERS] = visible }
    }

    override suspend fun setAppLockEnabled(enabled: Boolean) {
        dataStore.edit { it[KEY_APP_LOCK_ENABLED] = enabled }
    }

    override suspend fun setAppLockTimeout(timeout: AppLockTimeout) {
        dataStore.edit { it[KEY_APP_LOCK_TIMEOUT] = timeout.name }
    }

    override suspend fun setAppLockScope(scope: AppLockScope) {
        dataStore.edit { it[KEY_APP_LOCK_SCOPE] = scope.name }
    }

    override suspend fun setScreenshotProtection(protection: ScreenshotProtection) {
        dataStore.edit {
            it[KEY_SCREENSHOT_PROTECTION] = protection.name
            it[KEY_HIDE_IN_RECENTS] = protection != ScreenshotProtection.OFF
        }
    }

    override suspend fun setHideInRecents(enabled: Boolean) {
        setScreenshotProtection(if (enabled) ScreenshotProtection.ENTIRE_APP else ScreenshotProtection.OFF)
    }

    override suspend fun setPrivacyModeEnabled(enabled: Boolean) {
        dataStore.edit { it[KEY_PRIVACY_MODE_ENABLED] = enabled }
    }

    override suspend fun setSharedCoordinatePrecision(precision: CoordinatePrecision) {
        dataStore.edit { it[KEY_SHARED_COORD_PRECISION] = precision.name }
    }

    override suspend fun setShowShareLocationNotice(enabled: Boolean) {
        dataStore.edit { it[KEY_SHOW_SHARE_LOCATION_NOTICE] = enabled }
    }

    override suspend fun setBacktrackSpacingMeters(meters: Float) {
        dataStore.edit {
            it[KEY_BACKTRACK_SPACING_METERS] = meters.coerceIn(
                BacktrackRecorder.MIN_SPACING_METERS,
                BacktrackRecorder.MAX_SPACING_METERS,
            )
        }
    }

    override suspend fun setBacktrackMinAccuracyMeters(meters: Float) {
        dataStore.edit {
            it[KEY_BACKTRACK_MIN_ACCURACY_METERS] = meters.coerceIn(
                BacktrackRecorder.MIN_CONFIGURABLE_ACCURACY_METERS,
                BacktrackRecorder.MAX_CONFIGURABLE_ACCURACY_METERS,
            )
        }
    }

    override suspend fun setBacktrackDefaultReturnMode(mode: BacktrackReturnMode) {
        dataStore.edit { it[KEY_BACKTRACK_RETURN_MODE] = mode.name }
    }

    override suspend fun setBacktrackAutoStop(autoStop: BacktrackAutoStop) {
        dataStore.edit { it[KEY_BACKTRACK_AUTO_STOP] = autoStop.name }
    }

    override suspend fun setBacktrackWaypointHapticsEnabled(enabled: Boolean) {
        dataStore.edit { it[KEY_BACKTRACK_WAYPOINT_HAPTICS] = enabled }
    }

    override suspend fun setShowBacktrackCard(visible: Boolean) {
        dataStore.edit { it[KEY_SHOW_BACKTRACK_CARD] = visible }
    }

    override suspend fun setHasShownBacktrackWarning(shown: Boolean) {
        dataStore.edit { it[KEY_HAS_SHOWN_BACKTRACK_WARNING] = shown }
    }

    override suspend fun setMetalDetectorSensitivity(sensitivity: MetalDetectorSensitivity) {
        dataStore.edit { it[KEY_METAL_SENSITIVITY] = sensitivity.name }
    }

    override suspend fun setMetalDetectorDefaultMode(mode: MetalDetectorMode) {
        dataStore.edit { it[KEY_METAL_DEFAULT_MODE] = mode.name }
    }

    override suspend fun setMetalDetectorAudioStyle(style: MetalAudioStyle) {
        dataStore.edit {
            it[KEY_METAL_AUDIO_STYLE] = style.name
            it[KEY_METAL_SOUND_ENABLED] = style != MetalAudioStyle.OFF
        }
    }

    override suspend fun setMetalDetectorSoundEnabled(enabled: Boolean) {
        setMetalDetectorAudioStyle(if (enabled) MetalAudioStyle.TONE else MetalAudioStyle.OFF)
    }

    override suspend fun setMetalDetectorHapticsEnabled(enabled: Boolean) {
        dataStore.edit { it[KEY_METAL_HAPTICS_ENABLED] = enabled }
    }

    override suspend fun setMetalDetectorGraphWindowSeconds(seconds: Int) {
        val clamped = when {
            seconds <= 10 -> 10
            seconds >= 30 -> 30
            else -> 15
        }
        dataStore.edit { it[KEY_METAL_GRAPH_WINDOW_SECONDS] = clamped }
    }

    override suspend fun saveMetalDetectorSensorBias(bias: SensorBias) {
        if (!bias.xUt.isFinite() || !bias.yUt.isFinite() || !bias.zUt.isFinite()) return
        dataStore.edit {
            it[KEY_METAL_BIAS_X] = bias.xUt
            it[KEY_METAL_BIAS_Y] = bias.yUt
            it[KEY_METAL_BIAS_Z] = bias.zUt
            it[KEY_METAL_BIAS_CALIBRATED] = bias.isCalibrated
        }
    }

    override suspend fun clearMetalDetectorSensorBias() {
        dataStore.edit {
            it.remove(KEY_METAL_BIAS_X)
            it.remove(KEY_METAL_BIAS_Y)
            it.remove(KEY_METAL_BIAS_Z)
            it.remove(KEY_METAL_BIAS_CALIBRATED)
        }
    }

    override suspend fun setHasShownMetalDetectorInfo(shown: Boolean) {
        dataStore.edit { it[KEY_HAS_SHOWN_METAL_INFO] = shown }
    }

    override suspend fun setVibrationDefaultMode(mode: VibrationMode) {
        dataStore.edit { it[KEY_VIBRATION_DEFAULT_MODE] = mode.name }
    }

    override suspend fun setVibrationUnit(unit: VibrationUnit) {
        dataStore.edit { it[KEY_VIBRATION_UNIT] = unit.name }
    }

    override suspend fun setVibrationGraphWindowSeconds(seconds: Int) {
        val clamped = when {
            seconds <= 10 -> 10
            seconds >= 60 -> 60
            else -> 30
        }
        dataStore.edit { it[KEY_VIBRATION_GRAPH_WINDOW_SECONDS] = clamped }
    }

    override suspend fun setVibrationFftWindowSize(size: Int) {
        val clamped = if (size >= 512) 512 else 256
        dataStore.edit { it[KEY_VIBRATION_FFT_WINDOW_SIZE] = clamped }
    }

    override suspend fun setVibrationTriggerThresholdMps2(thresholdMps2: Float) {
        if (!thresholdMps2.isFinite()) return
        dataStore.edit {
            it[KEY_VIBRATION_TRIGGER_THRESHOLD_MPS2] = thresholdMps2.coerceIn(
                VibrationEngine.MIN_USER_TRIGGER_MPS2,
                VibrationEngine.MAX_USER_TRIGGER_MPS2,
            )
        }
    }

    override suspend fun setVibrationAlertMode(alertMode: VibrationAlertMode) {
        dataStore.edit { it[KEY_VIBRATION_ALERT_MODE] = alertMode.name }
    }

    override suspend fun setVibrationKeepScreenOn(enabled: Boolean) {
        dataStore.edit { it[KEY_VIBRATION_KEEP_SCREEN_ON] = enabled }
    }

    override suspend fun setSkyMagnitudeLimit(mag: Float) {
        if (!mag.isFinite()) return
        dataStore.edit { it[KEY_SKY_MAG_LIMIT] = mag.coerceIn(3.0f, 6.5f) }
    }

    override suspend fun setSkyLabelDensity(density: SkyLabelDensity) {
        dataStore.edit { it[KEY_SKY_LABEL_DENSITY] = density.name }
    }

    override suspend fun setSkyNamesLanguage(language: SkyNamesLanguage) {
        dataStore.edit { it[KEY_SKY_NAMES_LANGUAGE] = language.name }
    }

    override suspend fun setSkyShowConstellationLines(enabled: Boolean) {
        dataStore.edit { it[KEY_SKY_SHOW_CON_LINES] = enabled }
    }

    override suspend fun setSkyShowConstellationLabels(enabled: Boolean) {
        dataStore.edit { it[KEY_SKY_SHOW_CON_LABELS] = enabled }
    }

    override suspend fun setSkyShowStarLabels(enabled: Boolean) {
        dataStore.edit { it[KEY_SKY_SHOW_STAR_LABELS] = enabled }
    }

    override suspend fun setSkyShowPlanets(enabled: Boolean) {
        dataStore.edit { it[KEY_SKY_SHOW_PLANETS] = enabled }
    }

    override suspend fun setSkyShowSunMoon(enabled: Boolean) {
        dataStore.edit { it[KEY_SKY_SHOW_SUN_MOON] = enabled }
    }

    override suspend fun setSkyShowDsos(enabled: Boolean) {
        dataStore.edit { it[KEY_SKY_SHOW_DSOS] = enabled }
    }

    override suspend fun setSkyShowMeteorShowers(enabled: Boolean) {
        dataStore.edit { it[KEY_SKY_SHOW_METEORS] = enabled }
    }

    override suspend fun setSkyShowHorizon(enabled: Boolean) {
        dataStore.edit { it[KEY_SKY_SHOW_HORIZON] = enabled }
    }

    override suspend fun setSkyShowEquator(enabled: Boolean) {
        dataStore.edit { it[KEY_SKY_SHOW_EQUATOR] = enabled }
    }

    override suspend fun setSkyShowEcliptic(enabled: Boolean) {
        dataStore.edit { it[KEY_SKY_SHOW_ECLIPTIC] = enabled }
    }

    override suspend fun setSkyShowRaDecGrid(enabled: Boolean) {
        dataStore.edit { it[KEY_SKY_SHOW_RADEC_GRID] = enabled }
    }

    override suspend fun setSkyShowAltAzGrid(enabled: Boolean) {
        dataStore.edit { it[KEY_SKY_SHOW_ALTAZ_GRID] = enabled }
    }

    override suspend fun setSkyShowMilkyWay(enabled: Boolean) {
        dataStore.edit { it[KEY_SKY_SHOW_MILKY_WAY] = enabled }
    }

    override suspend fun setSkyNightVisionRed(enabled: Boolean) {
        dataStore.edit { it[KEY_SKY_NIGHT_RED] = enabled }
    }

    override suspend fun setSkySensorModeDefault(enabled: Boolean) {
        dataStore.edit { it[KEY_SKY_SENSOR_MODE] = enabled }
    }

    override suspend fun setSkySensorSmoothing(smoothing: HeadingSmoothing) {
        dataStore.edit { it[KEY_SKY_SENSOR_SMOOTHING] = smoothing.name }
    }

    override suspend fun setSkyDefaultFovDeg(fovDeg: Float) {
        if (!fovDeg.isFinite()) return
        dataStore.edit { it[KEY_SKY_DEFAULT_FOV] = fovDeg.coerceIn(10f, 120f) }
    }

    override suspend fun setSkyTimelapseSpeed(speed: SkyTimelapseSpeed) {
        dataStore.edit { it[KEY_SKY_TIMELAPSE_SPEED] = speed.name }
    }

    override suspend fun toggleSkyFavorite(targetId: String) {
        if (targetId.isBlank()) return
        dataStore.edit { prefs ->
            val current = prefs[KEY_SKY_FAVORITES]?.toMutableSet() ?: mutableSetOf()
            if (!current.add(targetId)) {
                current.remove(targetId)
            }
            prefs[KEY_SKY_FAVORITES] = current
        }
    }

    override suspend fun updateLastHeading(headingDegrees: Float, timestampMillis: Long) {
        dataStore.edit { prefs ->
            prefs[KEY_LAST_HEADING_DEGREES] = headingDegrees
            prefs[KEY_LAST_HEADING_TIMESTAMP_MS] = timestampMillis
        }
    }

    override suspend fun setOnboardingCompleted(completed: Boolean) {
        dataStore.edit { prefs ->
            prefs[KEY_ONBOARDING_COMPLETED] = completed
        }
    }

    override suspend fun resetToDefaults() {
        dataStore.edit { prefs ->
            prefs.remove(KEY_THEME)
            prefs.remove(KEY_DYNAMIC_COLOR)
            prefs.remove(KEY_NORTH_MODE)
            prefs.remove(KEY_DISTANCE_UNIT)
            prefs.remove(KEY_SPEED_UNIT)
            prefs.remove(KEY_ALTITUDE_UNIT)
            prefs.remove(KEY_COORDINATE_FORMAT)
            prefs.remove(KEY_TIME_FORMAT)
            prefs.remove(KEY_HAPTIC_STRENGTH)
            prefs.remove(KEY_HAPTICS_ENABLED)
            prefs.remove(KEY_KEEP_SCREEN_ON)
            prefs.remove(KEY_KEEP_SCREEN_ON_DURING_TRIP)
            prefs.remove(KEY_TRIP_MAX_ACCURACY_METERS)
            prefs.remove(KEY_HEADING_SMOOTHING)
            prefs.remove(KEY_VERTICAL_MODE)
            prefs.remove(KEY_QIBLA_TOLERANCE_DEGREES)
            prefs.remove(KEY_INTERFERENCE_WARNING_ENABLED)
            prefs.remove(KEY_INTERFERENCE_SENSITIVITY)
            prefs.remove(KEY_SHOW_SENSOR_STATUS_CARD)
            prefs.remove(KEY_SHOW_DECLINATION_CARD)
            prefs.remove(KEY_SHOW_GPS_CARD)
            prefs.remove(KEY_SHOW_TRIP_CARD)
            prefs.remove(KEY_SHOW_QIBLA_MARKER)
            prefs.remove(KEY_SHOW_SUN_MOON_MARKERS)
            prefs.remove(KEY_APP_LOCK_ENABLED)
            prefs.remove(KEY_APP_LOCK_TIMEOUT)
            prefs.remove(KEY_APP_LOCK_SCOPE)
            prefs.remove(KEY_SCREENSHOT_PROTECTION)
            prefs.remove(KEY_HIDE_IN_RECENTS)
            prefs.remove(KEY_PRIVACY_MODE_ENABLED)
            prefs.remove(KEY_SHARED_COORD_PRECISION)
            prefs.remove(KEY_SHOW_SHARE_LOCATION_NOTICE)
            prefs.remove(KEY_BACKTRACK_SPACING_METERS)
            prefs.remove(KEY_BACKTRACK_MIN_ACCURACY_METERS)
            prefs.remove(KEY_BACKTRACK_RETURN_MODE)
            prefs.remove(KEY_BACKTRACK_AUTO_STOP)
            prefs.remove(KEY_BACKTRACK_WAYPOINT_HAPTICS)
            prefs.remove(KEY_SHOW_BACKTRACK_CARD)
            prefs.remove(KEY_HAS_SHOWN_BACKTRACK_WARNING)
            prefs.remove(KEY_METAL_SENSITIVITY)
            prefs.remove(KEY_METAL_DEFAULT_MODE)
            prefs.remove(KEY_METAL_AUDIO_STYLE)
            prefs.remove(KEY_METAL_SOUND_ENABLED)
            prefs.remove(KEY_METAL_HAPTICS_ENABLED)
            prefs.remove(KEY_METAL_GRAPH_WINDOW_SECONDS)
            prefs.remove(KEY_METAL_BIAS_X)
            prefs.remove(KEY_METAL_BIAS_Y)
            prefs.remove(KEY_METAL_BIAS_Z)
            prefs.remove(KEY_METAL_BIAS_CALIBRATED)
            prefs.remove(KEY_HAS_SHOWN_METAL_INFO)
            prefs.remove(KEY_VIBRATION_DEFAULT_MODE)
            prefs.remove(KEY_VIBRATION_UNIT)
            prefs.remove(KEY_VIBRATION_GRAPH_WINDOW_SECONDS)
            prefs.remove(KEY_VIBRATION_FFT_WINDOW_SIZE)
            prefs.remove(KEY_VIBRATION_TRIGGER_THRESHOLD_MPS2)
            prefs.remove(KEY_VIBRATION_ALERT_MODE)
            prefs.remove(KEY_VIBRATION_KEEP_SCREEN_ON)
            prefs.remove(KEY_SKY_MAG_LIMIT)
            prefs.remove(KEY_SKY_LABEL_DENSITY)
            prefs.remove(KEY_SKY_NAMES_LANGUAGE)
            prefs.remove(KEY_SKY_SHOW_CON_LINES)
            prefs.remove(KEY_SKY_SHOW_CON_LABELS)
            prefs.remove(KEY_SKY_SHOW_STAR_LABELS)
            prefs.remove(KEY_SKY_SHOW_PLANETS)
            prefs.remove(KEY_SKY_SHOW_SUN_MOON)
            prefs.remove(KEY_SKY_SHOW_DSOS)
            prefs.remove(KEY_SKY_SHOW_METEORS)
            prefs.remove(KEY_SKY_SHOW_HORIZON)
            prefs.remove(KEY_SKY_SHOW_EQUATOR)
            prefs.remove(KEY_SKY_SHOW_ECLIPTIC)
            prefs.remove(KEY_SKY_SHOW_RADEC_GRID)
            prefs.remove(KEY_SKY_SHOW_ALTAZ_GRID)
            prefs.remove(KEY_SKY_SHOW_MILKY_WAY)
            prefs.remove(KEY_SKY_NIGHT_RED)
            prefs.remove(KEY_SKY_SENSOR_MODE)
            prefs.remove(KEY_SKY_SENSOR_SMOOTHING)
            prefs.remove(KEY_SKY_DEFAULT_FOV)
            prefs.remove(KEY_SKY_TIMELAPSE_SPEED)
            prefs.remove(KEY_SKY_FAVORITES)
        }
    }

    override suspend fun eraseAllAppData() {
        dataStore.edit { prefs ->
            prefs.clear()
        }
    }

    private inline fun <reified T : Enum<T>> parseEnum(raw: String?, fallback: T): T {
        if (raw == null) return fallback
        return runCatching { enumValueOf<T>(raw) }.getOrDefault(fallback)
    }

    companion object {
        private val KEY_THEME = stringPreferencesKey("theme")
        private val KEY_DYNAMIC_COLOR = booleanPreferencesKey("dynamic_color")
        private val KEY_NORTH_MODE = stringPreferencesKey("north_mode")
        private val KEY_DISTANCE_UNIT = stringPreferencesKey("distance_unit")
        private val KEY_SPEED_UNIT = stringPreferencesKey("speed_unit")
        private val KEY_ALTITUDE_UNIT = stringPreferencesKey("altitude_unit")
        private val KEY_COORDINATE_FORMAT = stringPreferencesKey("coordinate_format")
        private val KEY_TIME_FORMAT = stringPreferencesKey("time_format")
        private val KEY_HAPTIC_STRENGTH = stringPreferencesKey("haptic_strength")
        private val KEY_HAPTICS_ENABLED = booleanPreferencesKey("haptics_enabled")
        private val KEY_KEEP_SCREEN_ON = booleanPreferencesKey("keep_screen_on")
        private val KEY_KEEP_SCREEN_ON_DURING_TRIP = booleanPreferencesKey("keep_screen_on_during_trip")
        private val KEY_TRIP_MAX_ACCURACY_METERS = floatPreferencesKey("trip_max_accuracy_meters")
        private val KEY_HEADING_SMOOTHING = stringPreferencesKey("heading_smoothing")
        private val KEY_VERTICAL_MODE = stringPreferencesKey("vertical_mode")
        private val KEY_QIBLA_TOLERANCE_DEGREES = intPreferencesKey("qibla_tolerance_degrees")
        private val KEY_INTERFERENCE_WARNING_ENABLED = booleanPreferencesKey("interference_warning_enabled")
        private val KEY_INTERFERENCE_SENSITIVITY = stringPreferencesKey("interference_sensitivity")
        private val KEY_SHOW_SENSOR_STATUS_CARD = booleanPreferencesKey("show_sensor_status_card")
        private val KEY_SHOW_DECLINATION_CARD = booleanPreferencesKey("show_declination_card")
        private val KEY_SHOW_GPS_CARD = booleanPreferencesKey("show_gps_card")
        private val KEY_SHOW_TRIP_CARD = booleanPreferencesKey("show_trip_card")
        private val KEY_SHOW_QIBLA_MARKER = booleanPreferencesKey("show_qibla_marker")
        private val KEY_SHOW_SUN_MOON_MARKERS = booleanPreferencesKey("show_sun_moon_markers")
        private val KEY_APP_LOCK_ENABLED = booleanPreferencesKey("app_lock_enabled")
        private val KEY_APP_LOCK_TIMEOUT = stringPreferencesKey("app_lock_timeout")
        private val KEY_APP_LOCK_SCOPE = stringPreferencesKey("app_lock_scope")
        private val KEY_SCREENSHOT_PROTECTION = stringPreferencesKey("screenshot_protection")
        private val KEY_HIDE_IN_RECENTS = booleanPreferencesKey("hide_in_recents")
        private val KEY_PRIVACY_MODE_ENABLED = booleanPreferencesKey("privacy_mode_enabled")
        private val KEY_SHARED_COORD_PRECISION = stringPreferencesKey("shared_coord_precision")
        private val KEY_SHOW_SHARE_LOCATION_NOTICE = booleanPreferencesKey("show_share_location_notice")
        private val KEY_BACKTRACK_SPACING_METERS = floatPreferencesKey("backtrack_spacing_meters")
        private val KEY_BACKTRACK_MIN_ACCURACY_METERS = floatPreferencesKey("backtrack_min_accuracy_meters")
        private val KEY_BACKTRACK_RETURN_MODE = stringPreferencesKey("backtrack_return_mode")
        private val KEY_BACKTRACK_AUTO_STOP = stringPreferencesKey("backtrack_auto_stop")
        private val KEY_BACKTRACK_WAYPOINT_HAPTICS = booleanPreferencesKey("backtrack_waypoint_haptics")
        private val KEY_SHOW_BACKTRACK_CARD = booleanPreferencesKey("show_backtrack_card")
        private val KEY_HAS_SHOWN_BACKTRACK_WARNING = booleanPreferencesKey("has_shown_backtrack_warning")
        private val KEY_METAL_SENSITIVITY = stringPreferencesKey("metal_detector_sensitivity")
        private val KEY_METAL_DEFAULT_MODE = stringPreferencesKey("metal_detector_default_mode")
        private val KEY_METAL_AUDIO_STYLE = stringPreferencesKey("metal_detector_audio_style")
        private val KEY_METAL_SOUND_ENABLED = booleanPreferencesKey("metal_detector_sound_enabled")
        private val KEY_METAL_HAPTICS_ENABLED = booleanPreferencesKey("metal_detector_haptics_enabled")
        private val KEY_METAL_GRAPH_WINDOW_SECONDS = intPreferencesKey("metal_detector_graph_window_seconds")
        private val KEY_METAL_BIAS_X = floatPreferencesKey("metal_detector_bias_x")
        private val KEY_METAL_BIAS_Y = floatPreferencesKey("metal_detector_bias_y")
        private val KEY_METAL_BIAS_Z = floatPreferencesKey("metal_detector_bias_z")
        private val KEY_METAL_BIAS_CALIBRATED = booleanPreferencesKey("metal_detector_bias_calibrated")
        private val KEY_HAS_SHOWN_METAL_INFO = booleanPreferencesKey("has_shown_metal_detector_info")
        private val KEY_VIBRATION_DEFAULT_MODE = stringPreferencesKey("vibration_default_mode")
        private val KEY_VIBRATION_UNIT = stringPreferencesKey("vibration_unit")
        private val KEY_VIBRATION_GRAPH_WINDOW_SECONDS = intPreferencesKey("vibration_graph_window_seconds")
        private val KEY_VIBRATION_FFT_WINDOW_SIZE = intPreferencesKey("vibration_fft_window_size")
        private val KEY_VIBRATION_TRIGGER_THRESHOLD_MPS2 = floatPreferencesKey("vibration_trigger_threshold_mps2")
        private val KEY_VIBRATION_ALERT_MODE = stringPreferencesKey("vibration_alert_mode")
        private val KEY_VIBRATION_KEEP_SCREEN_ON = booleanPreferencesKey("vibration_keep_screen_on")
        private val KEY_SKY_MAG_LIMIT = floatPreferencesKey("sky_mag_limit")
        private val KEY_SKY_LABEL_DENSITY = stringPreferencesKey("sky_label_density")
        private val KEY_SKY_NAMES_LANGUAGE = stringPreferencesKey("sky_names_language")
        private val KEY_SKY_SHOW_CON_LINES = booleanPreferencesKey("sky_show_con_lines")
        private val KEY_SKY_SHOW_CON_LABELS = booleanPreferencesKey("sky_show_con_labels")
        private val KEY_SKY_SHOW_STAR_LABELS = booleanPreferencesKey("sky_show_star_labels")
        private val KEY_SKY_SHOW_PLANETS = booleanPreferencesKey("sky_show_planets")
        private val KEY_SKY_SHOW_SUN_MOON = booleanPreferencesKey("sky_show_sun_moon")
        private val KEY_SKY_SHOW_DSOS = booleanPreferencesKey("sky_show_dsos")
        private val KEY_SKY_SHOW_METEORS = booleanPreferencesKey("sky_show_meteors")
        private val KEY_SKY_SHOW_HORIZON = booleanPreferencesKey("sky_show_horizon")
        private val KEY_SKY_SHOW_EQUATOR = booleanPreferencesKey("sky_show_equator")
        private val KEY_SKY_SHOW_ECLIPTIC = booleanPreferencesKey("sky_show_ecliptic")
        private val KEY_SKY_SHOW_RADEC_GRID = booleanPreferencesKey("sky_show_radec_grid")
        private val KEY_SKY_SHOW_ALTAZ_GRID = booleanPreferencesKey("sky_show_altaz_grid")
        private val KEY_SKY_SHOW_MILKY_WAY = booleanPreferencesKey("sky_show_milky_way")
        private val KEY_SKY_NIGHT_RED = booleanPreferencesKey("sky_night_red")
        private val KEY_SKY_SENSOR_MODE = booleanPreferencesKey("sky_sensor_mode")
        private val KEY_SKY_SENSOR_SMOOTHING = stringPreferencesKey("sky_sensor_smoothing")
        private val KEY_SKY_DEFAULT_FOV = floatPreferencesKey("sky_default_fov")
        private val KEY_SKY_TIMELAPSE_SPEED = stringPreferencesKey("sky_timelapse_speed")
        private val KEY_SKY_FAVORITES = stringSetPreferencesKey("sky_favorites")
        private val KEY_LAST_HEADING_DEGREES = floatPreferencesKey("last_heading_degrees")
        private val KEY_LAST_HEADING_TIMESTAMP_MS = longPreferencesKey("last_heading_timestamp_ms")
        private val KEY_ONBOARDING_COMPLETED = booleanPreferencesKey("onboarding_completed")

        @Volatile
        private var instance: DataStoreSettingsRepository? = null

        fun getInstance(context: Context): DataStoreSettingsRepository {
            return instance ?: synchronized(this) {
                instance ?: DataStoreSettingsRepository(context.applicationContext).also {
                    instance = it
                }
            }
        }
    }
}
