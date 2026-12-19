package com.compass.app.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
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
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import java.io.IOException

/**
 * Jetpack DataStore implementation of [SettingsRepository].
 * Persists user preferences under the `"compass_settings"` store using exact legacy key names.
 */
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

    override val settingsFlow: Flow<AppSettings> = safeDataFlow.map(SettingsKeys::mapToAppSettings)

    override val lastHeadingFlow: Flow<LastKnownHeading> = safeDataFlow.map { prefs ->
        LastKnownHeading(
            headingDegrees = prefs[SettingsKeys.KEY_LAST_HEADING_DEGREES],
            timestampMillis = prefs[SettingsKeys.KEY_LAST_HEADING_TIMESTAMP_MS],
            lastLatitude = prefs[SettingsKeys.KEY_LAST_LATITUDE],
            lastLongitude = prefs[SettingsKeys.KEY_LAST_LONGITUDE],
        )
    }

    override val onboardingCompletedFlow: Flow<Boolean> = safeDataFlow.map { prefs ->
        prefs[SettingsKeys.KEY_ONBOARDING_COMPLETED] ?: false
    }

    override suspend fun setTheme(theme: ThemePreference) {
        dataStore.edit { it[SettingsKeys.KEY_THEME] = theme.name }
    }

    override suspend fun setDynamicColor(enabled: Boolean) {
        dataStore.edit { it[SettingsKeys.KEY_DYNAMIC_COLOR] = enabled }
    }

    override suspend fun setNorthMode(northMode: NorthMode) {
        dataStore.edit { it[SettingsKeys.KEY_NORTH_MODE] = northMode.name }
    }

    override suspend fun setDistanceUnit(unit: DistanceUnit) {
        dataStore.edit { it[SettingsKeys.KEY_DISTANCE_UNIT] = unit.name }
    }

    override suspend fun setSpeedUnit(unit: SpeedUnit) {
        dataStore.edit { it[SettingsKeys.KEY_SPEED_UNIT] = unit.name }
    }

    override suspend fun setAltitudeUnit(unit: AltitudeUnit) {
        dataStore.edit { it[SettingsKeys.KEY_ALTITUDE_UNIT] = unit.name }
    }

    override suspend fun setCoordinateFormat(format: CoordinateFormat) {
        dataStore.edit { it[SettingsKeys.KEY_COORDINATE_FORMAT] = format.name }
    }

    override suspend fun setTimeFormat(format: TimeFormat) {
        dataStore.edit { it[SettingsKeys.KEY_TIME_FORMAT] = format.name }
    }

    override suspend fun setHapticStrength(strength: HapticStrength) {
        dataStore.edit {
            it[SettingsKeys.KEY_HAPTIC_STRENGTH] = strength.name
            it[SettingsKeys.KEY_HAPTICS_ENABLED] = strength != HapticStrength.OFF
        }
    }

    override suspend fun setHapticsEnabled(enabled: Boolean) {
        setHapticStrength(if (enabled) HapticStrength.LIGHT else HapticStrength.OFF)
    }

    override suspend fun setKeepScreenOn(enabled: Boolean) {
        dataStore.edit { it[SettingsKeys.KEY_KEEP_SCREEN_ON] = enabled }
    }

    override suspend fun setKeepScreenOnDuringTrip(enabled: Boolean) {
        dataStore.edit { it[SettingsKeys.KEY_KEEP_SCREEN_ON_DURING_TRIP] = enabled }
    }

    override suspend fun setTripMaxAccuracyMeters(meters: Float) {
        dataStore.edit {
            it[SettingsKeys.KEY_TRIP_MAX_ACCURACY_METERS] = meters.coerceIn(
                SettingsKeys.MIN_TRIP_ACCURACY_METERS,
                SettingsKeys.MAX_TRIP_ACCURACY_METERS,
            )
        }
    }

    override suspend fun setHeadingSmoothing(smoothing: HeadingSmoothing) {
        dataStore.edit { it[SettingsKeys.KEY_HEADING_SMOOTHING] = smoothing.name }
    }

    override suspend fun setVerticalMode(mode: VerticalMode) {
        dataStore.edit { it[SettingsKeys.KEY_VERTICAL_MODE] = mode.name }
    }

    override suspend fun setQiblaToleranceDegrees(degrees: Int) {
        val clamped = when {
            degrees <= 1 -> 1
            degrees >= 5 -> 5
            else -> 3
        }
        dataStore.edit { it[SettingsKeys.KEY_QIBLA_TOLERANCE_DEGREES] = clamped }
    }

    override suspend fun setMagneticInterferenceWarningEnabled(enabled: Boolean) {
        dataStore.edit { it[SettingsKeys.KEY_INTERFERENCE_WARNING_ENABLED] = enabled }
    }

    override suspend fun setShowHeadingWarningBanner(enabled: Boolean) {
        dataStore.edit { it[SettingsKeys.KEY_SHOW_HEADING_WARNING_BANNER] = enabled }
    }

    override suspend fun setInterferenceSensitivity(sensitivity: InterferenceSensitivity) {
        dataStore.edit { it[SettingsKeys.KEY_INTERFERENCE_SENSITIVITY] = sensitivity.name }
    }

    override suspend fun setShowSensorStatusCard(visible: Boolean) {
        dataStore.edit { it[SettingsKeys.KEY_SHOW_SENSOR_STATUS_CARD] = visible }
    }

    override suspend fun setShowDeclinationCard(visible: Boolean) {
        dataStore.edit { it[SettingsKeys.KEY_SHOW_DECLINATION_CARD] = visible }
    }

    override suspend fun setShowGpsCard(visible: Boolean) {
        dataStore.edit { it[SettingsKeys.KEY_SHOW_GPS_CARD] = visible }
    }

    override suspend fun setShowTripCard(visible: Boolean) {
        dataStore.edit { it[SettingsKeys.KEY_SHOW_TRIP_CARD] = visible }
    }

    override suspend fun setShowQiblaMarker(visible: Boolean) {
        dataStore.edit { it[SettingsKeys.KEY_SHOW_QIBLA_MARKER] = visible }
    }

    override suspend fun setShowSunMoonMarkers(visible: Boolean) {
        dataStore.edit { it[SettingsKeys.KEY_SHOW_SUN_MOON_MARKERS] = visible }
    }

    override suspend fun setAppLockEnabled(enabled: Boolean) {
        dataStore.edit { it[SettingsKeys.KEY_APP_LOCK_ENABLED] = enabled }
    }

    override suspend fun setAppLockTimeout(timeout: AppLockTimeout) {
        dataStore.edit { it[SettingsKeys.KEY_APP_LOCK_TIMEOUT] = timeout.name }
    }

    override suspend fun setAppLockScope(scope: AppLockScope) {
        dataStore.edit { it[SettingsKeys.KEY_APP_LOCK_SCOPE] = scope.name }
    }

    override suspend fun setScreenshotProtection(protection: ScreenshotProtection) {
        dataStore.edit {
            it[SettingsKeys.KEY_SCREENSHOT_PROTECTION] = protection.name
            it[SettingsKeys.KEY_HIDE_IN_RECENTS] = protection != ScreenshotProtection.OFF
        }
    }

    override suspend fun setHideInRecents(enabled: Boolean) {
        setScreenshotProtection(if (enabled) ScreenshotProtection.ENTIRE_APP else ScreenshotProtection.OFF)
    }

    override suspend fun setPrivacyModeEnabled(enabled: Boolean) {
        dataStore.edit { it[SettingsKeys.KEY_PRIVACY_MODE_ENABLED] = enabled }
    }

    override suspend fun setSharedCoordinatePrecision(precision: CoordinatePrecision) {
        dataStore.edit { it[SettingsKeys.KEY_SHARED_COORD_PRECISION] = precision.name }
    }

    override suspend fun setShowShareLocationNotice(enabled: Boolean) {
        dataStore.edit { it[SettingsKeys.KEY_SHOW_SHARE_LOCATION_NOTICE] = enabled }
    }

    override suspend fun setBacktrackSpacingMeters(meters: Float) {
        dataStore.edit {
            it[SettingsKeys.KEY_BACKTRACK_SPACING_METERS] = meters.coerceIn(
                BacktrackRecorder.MIN_SPACING_METERS,
                BacktrackRecorder.MAX_SPACING_METERS,
            )
        }
    }

    override suspend fun setBacktrackMinAccuracyMeters(meters: Float) {
        dataStore.edit {
            it[SettingsKeys.KEY_BACKTRACK_MIN_ACCURACY_METERS] = meters.coerceIn(
                BacktrackRecorder.MIN_CONFIGURABLE_ACCURACY_METERS,
                BacktrackRecorder.MAX_CONFIGURABLE_ACCURACY_METERS,
            )
        }
    }

    override suspend fun setBacktrackDefaultReturnMode(mode: BacktrackReturnMode) {
        dataStore.edit { it[SettingsKeys.KEY_BACKTRACK_RETURN_MODE] = mode.name }
    }

    override suspend fun setBacktrackAutoStop(autoStop: BacktrackAutoStop) {
        dataStore.edit { it[SettingsKeys.KEY_BACKTRACK_AUTO_STOP] = autoStop.name }
    }

    override suspend fun setBacktrackWaypointHapticsEnabled(enabled: Boolean) {
        dataStore.edit { it[SettingsKeys.KEY_BACKTRACK_WAYPOINT_HAPTICS] = enabled }
    }

    override suspend fun setShowBacktrackCard(visible: Boolean) {
        dataStore.edit { it[SettingsKeys.KEY_SHOW_BACKTRACK_CARD] = visible }
    }

    override suspend fun setHasShownBacktrackWarning(shown: Boolean) {
        dataStore.edit { it[SettingsKeys.KEY_HAS_SHOWN_BACKTRACK_WARNING] = shown }
    }

    override suspend fun setMetalDetectorSensitivity(sensitivity: MetalDetectorSensitivity) {
        dataStore.edit { it[SettingsKeys.KEY_METAL_SENSITIVITY] = sensitivity.name }
    }

    override suspend fun setMetalDetectorDefaultMode(mode: MetalDetectorMode) {
        dataStore.edit { it[SettingsKeys.KEY_METAL_DEFAULT_MODE] = mode.name }
    }

    override suspend fun setMetalDetectorAudioStyle(style: MetalAudioStyle) {
        dataStore.edit {
            it[SettingsKeys.KEY_METAL_AUDIO_STYLE] = style.name
            it[SettingsKeys.KEY_METAL_SOUND_ENABLED] = style != MetalAudioStyle.OFF
        }
    }

    override suspend fun setMetalDetectorSoundEnabled(enabled: Boolean) {
        setMetalDetectorAudioStyle(if (enabled) MetalAudioStyle.TONE else MetalAudioStyle.OFF)
    }

    override suspend fun setMetalDetectorHapticsEnabled(enabled: Boolean) {
        dataStore.edit { it[SettingsKeys.KEY_METAL_HAPTICS_ENABLED] = enabled }
    }

    override suspend fun setMetalDetectorGraphWindowSeconds(seconds: Int) {
        val clamped = when {
            seconds <= 10 -> 10
            seconds >= 30 -> 30
            else -> 15
        }
        dataStore.edit { it[SettingsKeys.KEY_METAL_GRAPH_WINDOW_SECONDS] = clamped }
    }

    override suspend fun saveMetalDetectorSensorBias(bias: SensorBias) {
        if (!bias.xUt.isFinite() || !bias.yUt.isFinite() || !bias.zUt.isFinite()) return
        dataStore.edit {
            it[SettingsKeys.KEY_METAL_BIAS_X] = bias.xUt
            it[SettingsKeys.KEY_METAL_BIAS_Y] = bias.yUt
            it[SettingsKeys.KEY_METAL_BIAS_Z] = bias.zUt
            it[SettingsKeys.KEY_METAL_BIAS_CALIBRATED] = bias.isCalibrated
            it[SettingsKeys.KEY_METAL_BIAS_TIMESTAMP_MS] = System.currentTimeMillis()
        }
    }

    override suspend fun clearMetalDetectorSensorBias() {
        dataStore.edit {
            it.remove(SettingsKeys.KEY_METAL_BIAS_X)
            it.remove(SettingsKeys.KEY_METAL_BIAS_Y)
            it.remove(SettingsKeys.KEY_METAL_BIAS_Z)
            it.remove(SettingsKeys.KEY_METAL_BIAS_CALIBRATED)
            it.remove(SettingsKeys.KEY_METAL_BIAS_TIMESTAMP_MS)
            it.remove(SettingsKeys.KEY_METAL_BIAS_RMS_UT)
        }
    }

    override suspend fun setHasShownMetalDetectorInfo(shown: Boolean) {
        dataStore.edit { it[SettingsKeys.KEY_HAS_SHOWN_METAL_INFO] = shown }
    }

    override suspend fun setVibrationDefaultMode(mode: VibrationMode) {
        dataStore.edit { it[SettingsKeys.KEY_VIBRATION_DEFAULT_MODE] = mode.name }
    }

    override suspend fun setVibrationUnit(unit: VibrationUnit) {
        dataStore.edit { it[SettingsKeys.KEY_VIBRATION_UNIT] = unit.name }
    }

    override suspend fun setVibrationGraphWindowSeconds(seconds: Int) {
        val clamped = when {
            seconds <= 10 -> 10
            seconds >= 60 -> 60
            else -> 30
        }
        dataStore.edit { it[SettingsKeys.KEY_VIBRATION_GRAPH_WINDOW_SECONDS] = clamped }
    }

    override suspend fun setVibrationFftWindowSize(size: Int) {
        val clamped = if (size >= 512) 512 else 256
        dataStore.edit { it[SettingsKeys.KEY_VIBRATION_FFT_WINDOW_SIZE] = clamped }
    }

    override suspend fun setVibrationTriggerThresholdMps2(thresholdMps2: Float) {
        if (!thresholdMps2.isFinite()) return
        dataStore.edit {
            it[SettingsKeys.KEY_VIBRATION_TRIGGER_THRESHOLD_MPS2] = thresholdMps2.coerceIn(
                VibrationEngine.MIN_USER_TRIGGER_MPS2,
                VibrationEngine.MAX_USER_TRIGGER_MPS2,
            )
        }
    }

    override suspend fun setVibrationAlertMode(alertMode: VibrationAlertMode) {
        dataStore.edit { it[SettingsKeys.KEY_VIBRATION_ALERT_MODE] = alertMode.name }
    }

    override suspend fun setVibrationKeepScreenOn(enabled: Boolean) {
        dataStore.edit { it[SettingsKeys.KEY_VIBRATION_KEEP_SCREEN_ON] = enabled }
    }

    override suspend fun setSkyMagnitudeLimit(mag: Float) {
        if (!mag.isFinite()) return
        dataStore.edit {
            it[SettingsKeys.KEY_SKY_MAG_LIMIT] = mag.coerceIn(
                SettingsKeys.MIN_SKY_MAGNITUDE,
                SettingsKeys.MAX_SKY_MAGNITUDE,
            )
        }
    }

    override suspend fun setSkyLabelDensity(density: SkyLabelDensity) {
        dataStore.edit { it[SettingsKeys.KEY_SKY_LABEL_DENSITY] = density.name }
    }

    override suspend fun setSkyNamesLanguage(language: SkyNamesLanguage) {
        dataStore.edit { it[SettingsKeys.KEY_SKY_NAMES_LANGUAGE] = language.name }
    }

    override suspend fun setSkyShowConstellationLines(enabled: Boolean) {
        dataStore.edit { it[SettingsKeys.KEY_SKY_SHOW_CON_LINES] = enabled }
    }

    override suspend fun setSkyShowConstellationLabels(enabled: Boolean) {
        dataStore.edit { it[SettingsKeys.KEY_SKY_SHOW_CON_LABELS] = enabled }
    }

    override suspend fun setSkyShowStarLabels(enabled: Boolean) {
        dataStore.edit { it[SettingsKeys.KEY_SKY_SHOW_STAR_LABELS] = enabled }
    }

    override suspend fun setSkyShowPlanets(enabled: Boolean) {
        dataStore.edit { it[SettingsKeys.KEY_SKY_SHOW_PLANETS] = enabled }
    }

    override suspend fun setSkyShowSunMoon(enabled: Boolean) {
        dataStore.edit { it[SettingsKeys.KEY_SKY_SHOW_SUN_MOON] = enabled }
    }

    override suspend fun setSkyShowDsos(enabled: Boolean) {
        dataStore.edit { it[SettingsKeys.KEY_SKY_SHOW_DSOS] = enabled }
    }

    override suspend fun setSkyShowMeteorShowers(enabled: Boolean) {
        dataStore.edit { it[SettingsKeys.KEY_SKY_SHOW_METEORS] = enabled }
    }

    override suspend fun setSkyShowHorizon(enabled: Boolean) {
        dataStore.edit { it[SettingsKeys.KEY_SKY_SHOW_HORIZON] = enabled }
    }

    override suspend fun setSkyShowEquator(enabled: Boolean) {
        dataStore.edit { it[SettingsKeys.KEY_SKY_SHOW_EQUATOR] = enabled }
    }

    override suspend fun setSkyShowEcliptic(enabled: Boolean) {
        dataStore.edit { it[SettingsKeys.KEY_SKY_SHOW_ECLIPTIC] = enabled }
    }

    override suspend fun setSkyShowRaDecGrid(enabled: Boolean) {
        dataStore.edit { it[SettingsKeys.KEY_SKY_SHOW_RADEC_GRID] = enabled }
    }

    override suspend fun setSkyShowAltAzGrid(enabled: Boolean) {
        dataStore.edit { it[SettingsKeys.KEY_SKY_SHOW_ALTAZ_GRID] = enabled }
    }

    override suspend fun setSkyShowMilkyWay(enabled: Boolean) {
        dataStore.edit { it[SettingsKeys.KEY_SKY_SHOW_MILKY_WAY] = enabled }
    }

    override suspend fun setSkyNightVisionRed(enabled: Boolean) {
        dataStore.edit { it[SettingsKeys.KEY_SKY_NIGHT_RED] = enabled }
    }

    override suspend fun setSkySensorModeDefault(enabled: Boolean) {
        dataStore.edit { it[SettingsKeys.KEY_SKY_SENSOR_MODE] = enabled }
    }

    override suspend fun setSkySensorSmoothing(smoothing: HeadingSmoothing) {
        dataStore.edit { it[SettingsKeys.KEY_SKY_SENSOR_SMOOTHING] = smoothing.name }
    }

    override suspend fun setSkyDefaultFovDeg(fovDeg: Float) {
        if (!fovDeg.isFinite()) return
        dataStore.edit {
            it[SettingsKeys.KEY_SKY_DEFAULT_FOV] = fovDeg.coerceIn(
                SettingsKeys.MIN_SKY_FOV_DEG,
                SettingsKeys.MAX_SKY_FOV_DEG,
            )
        }
    }

    override suspend fun setSkyTimelapseSpeed(speed: SkyTimelapseSpeed) {
        dataStore.edit { it[SettingsKeys.KEY_SKY_TIMELAPSE_SPEED] = speed.name }
    }

    override suspend fun toggleSkyFavorite(targetId: String) {
        if (targetId.isBlank()) return
        dataStore.edit { prefs ->
            val current = prefs[SettingsKeys.KEY_SKY_FAVORITES]?.toMutableSet() ?: mutableSetOf()
            if (!current.add(targetId)) {
                current.remove(targetId)
            }
            prefs[SettingsKeys.KEY_SKY_FAVORITES] = current
        }
    }

    override suspend fun setPlannerDefaultToleranceDeg(toleranceDeg: Float) {
        if (!toleranceDeg.isFinite()) return
        dataStore.edit {
            it[SettingsKeys.KEY_PLANNER_DEFAULT_TOLERANCE_DEG] = toleranceDeg.coerceIn(
                SettingsKeys.MIN_PLANNER_TOLERANCE_DEG,
                SettingsKeys.MAX_PLANNER_TOLERANCE_DEG,
            )
        }
    }

    override suspend fun setPlannerDefaultObserverHeightMeters(heightMeters: Float) {
        if (!heightMeters.isFinite()) return
        dataStore.edit {
            it[SettingsKeys.KEY_PLANNER_DEFAULT_OBSERVER_HEIGHT_M] = heightMeters.coerceIn(
                SettingsKeys.MIN_PLANNER_OBSERVER_HEIGHT_M,
                SettingsKeys.MAX_PLANNER_OBSERVER_HEIGHT_M,
            )
        }
    }

    override suspend fun setPlannerRefractionEnabled(enabled: Boolean) {
        dataStore.edit { it[SettingsKeys.KEY_PLANNER_REFRACTION_ENABLED] = enabled }
    }

    override suspend fun setPlannerDefaultDateRangeDays(days: Int) {
        val clamped = when {
            days <= 30 -> 30
            days <= 90 -> 90
            days <= 365 -> 365
            else -> 730
        }
        dataStore.edit { it[SettingsKeys.KEY_PLANNER_DEFAULT_DATE_RANGE_DAYS] = clamped }
    }

    override suspend fun setHasShownPlannerLimitsInfo(shown: Boolean) {
        dataStore.edit { it[SettingsKeys.KEY_HAS_SHOWN_PLANNER_LIMITS_INFO] = shown }
    }

    override suspend fun setPanchangAyanamsa(system: AyanamsaSystem) {
        dataStore.edit { it[SettingsKeys.KEY_PANCHANG_AYANAMSA] = system.name }
    }

    override suspend fun setPanchangMonthSystem(system: HinduMonthSystem) {
        dataStore.edit { it[SettingsKeys.KEY_PANCHANG_MONTH_SYSTEM] = system.name }
    }

    override suspend fun setPanchangYearSystem(system: HinduYearSystem) {
        dataStore.edit { it[SettingsKeys.KEY_PANCHANG_YEAR_SYSTEM] = system.name }
    }

    override suspend fun setPanchangNamesLanguage(language: PanchangNamesLanguage) {
        dataStore.edit { it[SettingsKeys.KEY_PANCHANG_NAMES_LANGUAGE] = language.name }
    }

    override suspend fun setPanchangCityId(cityId: String) {
        dataStore.edit { it[SettingsKeys.KEY_PANCHANG_CITY_ID] = cityId }
    }

    override suspend fun setPrayerMethod(method: PrayerCalculationMethod) {
        dataStore.edit { it[SettingsKeys.KEY_PRAYER_METHOD] = method.name }
    }

    override suspend fun setPrayerAsrSchool(school: AsrJuristicSchool) {
        dataStore.edit { it[SettingsKeys.KEY_PRAYER_ASR_SCHOOL] = school.name }
    }

    override suspend fun setPrayerHighLatRule(rule: HighLatitudeRule) {
        dataStore.edit { it[SettingsKeys.KEY_PRAYER_HIGH_LAT_RULE] = rule.name }
    }

    override suspend fun setPrayerAdjustments(adjustments: PrayerAdjustments) {
        val c = adjustments.clamped()
        dataStore.edit {
            it[SettingsKeys.KEY_PRAYER_ADJ_FAJR] = c.fajrMin
            it[SettingsKeys.KEY_PRAYER_ADJ_SUNRISE] = c.sunriseMin
            it[SettingsKeys.KEY_PRAYER_ADJ_DHUHR] = c.dhuhrMin
            it[SettingsKeys.KEY_PRAYER_ADJ_ASR] = c.asrMin
            it[SettingsKeys.KEY_PRAYER_ADJ_MAGHRIB] = c.maghribMin
            it[SettingsKeys.KEY_PRAYER_ADJ_ISHA] = c.ishaMin
        }
    }

    override suspend fun setHijriAdjustmentDays(days: Int) {
        dataStore.edit { it[SettingsKeys.KEY_HIJRI_ADJUSTMENT_DAYS] = days.coerceIn(-2, 2) }
    }

    override suspend fun setPrayerRemindersEnabled(enabled: Boolean) {
        dataStore.edit { it[SettingsKeys.KEY_PRAYER_REMINDERS_ENABLED] = enabled }
    }

    override suspend fun setRahuKaalReminderEnabled(enabled: Boolean) {
        dataStore.edit { it[SettingsKeys.KEY_RAHU_KAAL_REMINDER_ENABLED] = enabled }
    }

    override suspend fun setShowPanchangSummaryCard(visible: Boolean) {
        dataStore.edit { it[SettingsKeys.KEY_SHOW_PANCHANG_SUMMARY_CARD] = visible }
    }

    override suspend fun setDishashoolTolerance(tolerance: DishashoolTolerance) {
        dataStore.edit { it[SettingsKeys.KEY_DISHASHOOL_TOLERANCE] = tolerance.name }
    }

    override suspend fun setShowChandraVasa(visible: Boolean) {
        dataStore.edit { it[SettingsKeys.KEY_SHOW_CHANDRA_VASA] = visible }
    }

    override suspend fun setShowDishashoolOnDial(visible: Boolean) {
        dataStore.edit { it[SettingsKeys.KEY_SHOW_DISHASHOOL_ON_DIAL] = visible }
    }

    override suspend fun setShowDishashoolRemedies(visible: Boolean) {
        dataStore.edit { it[SettingsKeys.KEY_SHOW_DISHASHOOL_REMEDIES] = visible }
    }

    override suspend fun setShowDevanagariNames(visible: Boolean) {
        dataStore.edit { it[SettingsKeys.KEY_SHOW_DEVANAGARI_NAMES] = visible }
    }

    override suspend fun applyPanchangRegionalPreset(preset: PanchangRegionalPreset) {
        dataStore.edit {
            it[SettingsKeys.KEY_PANCHANG_MONTH_SYSTEM] = preset.monthSystem.name
            it[SettingsKeys.KEY_PANCHANG_YEAR_SYSTEM] = preset.yearSystem.name
            it[SettingsKeys.KEY_PANCHANG_AYANAMSA] = preset.ayanamsa.name
        }
    }

    override suspend fun saveLevelCalibration(pitchOffsetDeg: Float, rollOffsetDeg: Float) {
        if (!pitchOffsetDeg.isFinite() || !rollOffsetDeg.isFinite()) return
        dataStore.edit {
            it[SettingsKeys.KEY_LEVEL_PITCH_OFFSET_DEG] = pitchOffsetDeg.coerceIn(
                -SettingsKeys.MAX_LEVEL_OFFSET_DEG,
                SettingsKeys.MAX_LEVEL_OFFSET_DEG,
            )
            it[SettingsKeys.KEY_LEVEL_ROLL_OFFSET_DEG] = rollOffsetDeg.coerceIn(
                -SettingsKeys.MAX_LEVEL_OFFSET_DEG,
                SettingsKeys.MAX_LEVEL_OFFSET_DEG,
            )
            it[SettingsKeys.KEY_LEVEL_CALIBRATED] = true
            it[SettingsKeys.KEY_LEVEL_CALIBRATION_TIMESTAMP_MS] = System.currentTimeMillis()
        }
    }

    override suspend fun clearLevelCalibration() {
        dataStore.edit {
            it.remove(SettingsKeys.KEY_LEVEL_PITCH_OFFSET_DEG)
            it.remove(SettingsKeys.KEY_LEVEL_ROLL_OFFSET_DEG)
            it.remove(SettingsKeys.KEY_LEVEL_CALIBRATED)
            it.remove(SettingsKeys.KEY_LEVEL_CALIBRATION_TIMESTAMP_MS)
        }
    }

    override suspend fun saveCompassCalibration(record: CompassCalibrationRecord) {
        val bias = record.bias
        if (!bias.xUt.isFinite() || !bias.yUt.isFinite() || !bias.zUt.isFinite()) return
        if (!record.fitRmsUt.isFinite() || !record.fittedRadiusUt.isFinite()) return
        dataStore.edit {
            it[SettingsKeys.KEY_COMPASS_BIAS_X] = bias.xUt
            it[SettingsKeys.KEY_COMPASS_BIAS_Y] = bias.yUt
            it[SettingsKeys.KEY_COMPASS_BIAS_Z] = bias.zUt
            it[SettingsKeys.KEY_COMPASS_BIAS_CALIBRATED] = bias.isCalibrated
            it[SettingsKeys.KEY_COMPASS_BIAS_TIMESTAMP_MS] = if (record.calibratedAtMillis > 0L) {
                record.calibratedAtMillis
            } else {
                System.currentTimeMillis()
            }
            it[SettingsKeys.KEY_COMPASS_BIAS_RMS_UT] = record.fitRmsUt.coerceAtLeast(0f)
            it[SettingsKeys.KEY_COMPASS_BIAS_RADIUS_UT] = record.fittedRadiusUt.coerceAtLeast(0f)
            val expected = record.expectedFieldUt
            if (expected != null && expected.isFinite() && expected > 0f) {
                it[SettingsKeys.KEY_COMPASS_BIAS_EXPECTED_UT] = expected
            } else {
                it.remove(SettingsKeys.KEY_COMPASS_BIAS_EXPECTED_UT)
            }
            if (bias.isCalibrated) {
                it[SettingsKeys.KEY_USE_COMPASS_MAG_BIAS] = true
            }
        }
    }

    override suspend fun clearCompassCalibration() {
        dataStore.edit {
            it.remove(SettingsKeys.KEY_COMPASS_BIAS_X)
            it.remove(SettingsKeys.KEY_COMPASS_BIAS_Y)
            it.remove(SettingsKeys.KEY_COMPASS_BIAS_Z)
            it.remove(SettingsKeys.KEY_COMPASS_BIAS_CALIBRATED)
            it.remove(SettingsKeys.KEY_COMPASS_BIAS_TIMESTAMP_MS)
            it.remove(SettingsKeys.KEY_COMPASS_BIAS_RMS_UT)
            it.remove(SettingsKeys.KEY_COMPASS_BIAS_RADIUS_UT)
            it.remove(SettingsKeys.KEY_COMPASS_BIAS_EXPECTED_UT)
            it[SettingsKeys.KEY_USE_COMPASS_MAG_BIAS] = false
        }
    }

    override suspend fun saveArAlignment(record: ArAlignmentRecord) {
        val clamped = clampArAlignmentOffsetDeg(record.offsetDeg)
        val ts = if (record.updatedAtMillis > 0L) record.updatedAtMillis else System.currentTimeMillis()
        dataStore.edit {
            it[SettingsKeys.KEY_AR_ALIGNMENT_OFFSET_DEG] = clamped
            it[SettingsKeys.KEY_AR_ALIGNMENT_TIMESTAMP_MS] = ts
            it[SettingsKeys.KEY_AR_ALIGNMENT_APPLY_TO_COMPASS] = record.applyToWholeCompass
        }
    }

    override suspend fun setArAlignmentApplyToWholeCompass(apply: Boolean) {
        dataStore.edit { it[SettingsKeys.KEY_AR_ALIGNMENT_APPLY_TO_COMPASS] = apply }
    }

    override suspend fun clearArAlignment() {
        dataStore.edit {
            it.remove(SettingsKeys.KEY_AR_ALIGNMENT_OFFSET_DEG)
            it.remove(SettingsKeys.KEY_AR_ALIGNMENT_TIMESTAMP_MS)
            it.remove(SettingsKeys.KEY_AR_ALIGNMENT_APPLY_TO_COMPASS)
        }
    }

    override suspend fun clearAllCalibrations() {
        dataStore.edit {
            it.remove(SettingsKeys.KEY_COMPASS_BIAS_X)
            it.remove(SettingsKeys.KEY_COMPASS_BIAS_Y)
            it.remove(SettingsKeys.KEY_COMPASS_BIAS_Z)
            it.remove(SettingsKeys.KEY_COMPASS_BIAS_CALIBRATED)
            it.remove(SettingsKeys.KEY_COMPASS_BIAS_TIMESTAMP_MS)
            it.remove(SettingsKeys.KEY_COMPASS_BIAS_RMS_UT)
            it.remove(SettingsKeys.KEY_COMPASS_BIAS_RADIUS_UT)
            it.remove(SettingsKeys.KEY_COMPASS_BIAS_EXPECTED_UT)
            it[SettingsKeys.KEY_USE_COMPASS_MAG_BIAS] = false
            it.remove(SettingsKeys.KEY_AR_ALIGNMENT_OFFSET_DEG)
            it.remove(SettingsKeys.KEY_AR_ALIGNMENT_TIMESTAMP_MS)
            it.remove(SettingsKeys.KEY_AR_ALIGNMENT_APPLY_TO_COMPASS)
            it.remove(SettingsKeys.KEY_LEVEL_PITCH_OFFSET_DEG)
            it.remove(SettingsKeys.KEY_LEVEL_ROLL_OFFSET_DEG)
            it.remove(SettingsKeys.KEY_LEVEL_CALIBRATED)
            it.remove(SettingsKeys.KEY_LEVEL_CALIBRATION_TIMESTAMP_MS)
            it.remove(SettingsKeys.KEY_METAL_BIAS_X)
            it.remove(SettingsKeys.KEY_METAL_BIAS_Y)
            it.remove(SettingsKeys.KEY_METAL_BIAS_Z)
            it.remove(SettingsKeys.KEY_METAL_BIAS_CALIBRATED)
            it.remove(SettingsKeys.KEY_METAL_BIAS_TIMESTAMP_MS)
            it.remove(SettingsKeys.KEY_METAL_BIAS_RMS_UT)
        }
    }

    override suspend fun setUseCompassMagnetometerBias(enabled: Boolean) {
        dataStore.edit { it[SettingsKeys.KEY_USE_COMPASS_MAG_BIAS] = enabled }
    }

    override suspend fun setLocationSourceMode(mode: LocationSourceMode) {
        dataStore.edit { it[SettingsKeys.KEY_LOCATION_SOURCE_MODE] = mode.name }
    }

    override suspend fun setOnlineFeaturesEnabled(enabled: Boolean) {
        dataStore.edit { it[SettingsKeys.KEY_ONLINE_FEATURES_ENABLED] = enabled }
    }

    override suspend fun setOnlineConsentAccepted(accepted: Boolean) {
        dataStore.edit { it[SettingsKeys.KEY_ONLINE_CONSENT_ACCEPTED] = accepted }
    }

    override suspend fun setOnlineLocationPrecision(precision: OnlineLocationPrecision) {
        dataStore.edit { it[SettingsKeys.KEY_ONLINE_LOCATION_PRECISION] = precision.name }
    }

    override suspend fun setMapProviderPreference(provider: MapProviderPreference) {
        dataStore.edit { it[SettingsKeys.KEY_MAP_PROVIDER_PREFERENCE] = provider.name }
    }

    override suspend fun setHasSeenMapTilesNotice(seen: Boolean) {
        dataStore.edit { it[SettingsKeys.KEY_HAS_SEEN_MAP_TILES_NOTICE] = seen }
    }

    override suspend fun setOnlineElevationOverrideMeters(elevationMeters: Double?) {
        dataStore.edit { prefs ->
            if (elevationMeters != null && elevationMeters.isFinite()) {
                prefs[SettingsKeys.KEY_ONLINE_ELEVATION_OVERRIDE_M] = elevationMeters.coerceIn(-500.0, 9_000.0)
            } else {
                prefs.remove(SettingsKeys.KEY_ONLINE_ELEVATION_OVERRIDE_M)
            }
        }
    }

    override suspend fun updateLastKnownLocation(latitude: Double, longitude: Double) {
        if (!latitude.isFinite() || !longitude.isFinite()) return
        dataStore.edit { prefs ->
            prefs[SettingsKeys.KEY_LAST_LATITUDE] = latitude
            prefs[SettingsKeys.KEY_LAST_LONGITUDE] = longitude
        }
    }

    override suspend fun updateLastHeading(headingDegrees: Float, timestampMillis: Long) {
        dataStore.edit { prefs ->
            prefs[SettingsKeys.KEY_LAST_HEADING_DEGREES] = headingDegrees
            prefs[SettingsKeys.KEY_LAST_HEADING_TIMESTAMP_MS] = timestampMillis
        }
    }

    override suspend fun setOnboardingCompleted(completed: Boolean) {
        dataStore.edit { prefs ->
            prefs[SettingsKeys.KEY_ONBOARDING_COMPLETED] = completed
        }
    }

    override suspend fun resetToDefaults() {
        dataStore.edit { prefs ->
            SettingsKeys.resettableKeys.forEach { key -> prefs.remove(key) }
        }
    }

    override suspend fun eraseAllAppData() {
        dataStore.edit { prefs ->
            prefs.clear()
        }
    }

    companion object {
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
