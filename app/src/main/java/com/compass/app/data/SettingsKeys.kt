package com.compass.app.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.compass.app.sensors.ArAlignmentRecord
import com.compass.app.sensors.CompassCalibrationRecord
import com.compass.app.sensors.clampArAlignmentOffsetDeg
import com.compass.app.utils.BacktrackRecorder
import com.compass.app.utils.MetalAudioStyle
import com.compass.app.utils.PrayerAdjustments
import com.compass.app.utils.SensorBias
import com.compass.app.utils.VibrationEngine

internal val Context.compassDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "compass_settings",
)

/**
 * Exact persisted DataStore preference keys and preference-to-[AppSettings] mapper.
 * Key names MUST remain unchanged to preserve settings saved by previous app versions.
 */
internal object SettingsKeys {
    val KEY_THEME = stringPreferencesKey("theme")
    val KEY_DYNAMIC_COLOR = booleanPreferencesKey("dynamic_color")
    val KEY_NORTH_MODE = stringPreferencesKey("north_mode")
    val KEY_DISTANCE_UNIT = stringPreferencesKey("distance_unit")
    val KEY_SPEED_UNIT = stringPreferencesKey("speed_unit")
    val KEY_ALTITUDE_UNIT = stringPreferencesKey("altitude_unit")
    val KEY_COORDINATE_FORMAT = stringPreferencesKey("coordinate_format")
    val KEY_TIME_FORMAT = stringPreferencesKey("time_format")
    val KEY_HAPTIC_STRENGTH = stringPreferencesKey("haptic_strength")
    val KEY_HAPTICS_ENABLED = booleanPreferencesKey("haptics_enabled")
    val KEY_KEEP_SCREEN_ON = booleanPreferencesKey("keep_screen_on")
    val KEY_KEEP_SCREEN_ON_DURING_TRIP = booleanPreferencesKey("keep_screen_on_during_trip")
    val KEY_TRIP_MAX_ACCURACY_METERS = floatPreferencesKey("trip_max_accuracy_meters")
    val KEY_HEADING_SMOOTHING = stringPreferencesKey("heading_smoothing")
    val KEY_VERTICAL_MODE = stringPreferencesKey("vertical_mode")
    val KEY_QIBLA_TOLERANCE_DEGREES = intPreferencesKey("qibla_tolerance_degrees")
    val KEY_INTERFERENCE_WARNING_ENABLED = booleanPreferencesKey("interference_warning_enabled")
    val KEY_SHOW_HEADING_WARNING_BANNER = booleanPreferencesKey("show_heading_warning_banner")
    val KEY_INTERFERENCE_SENSITIVITY = stringPreferencesKey("interference_sensitivity")
    val KEY_SHOW_SENSOR_STATUS_CARD = booleanPreferencesKey("show_sensor_status_card")
    val KEY_SHOW_DECLINATION_CARD = booleanPreferencesKey("show_declination_card")
    val KEY_SHOW_GPS_CARD = booleanPreferencesKey("show_gps_card")
    val KEY_SHOW_TRIP_CARD = booleanPreferencesKey("show_trip_card")
    val KEY_SHOW_QIBLA_MARKER = booleanPreferencesKey("show_qibla_marker")
    val KEY_SHOW_SUN_MOON_MARKERS = booleanPreferencesKey("show_sun_moon_markers")
    val KEY_APP_LOCK_ENABLED = booleanPreferencesKey("app_lock_enabled")
    val KEY_APP_LOCK_TIMEOUT = stringPreferencesKey("app_lock_timeout")
    val KEY_APP_LOCK_SCOPE = stringPreferencesKey("app_lock_scope")
    val KEY_SCREENSHOT_PROTECTION = stringPreferencesKey("screenshot_protection")
    val KEY_HIDE_IN_RECENTS = booleanPreferencesKey("hide_in_recents")
    val KEY_PRIVACY_MODE_ENABLED = booleanPreferencesKey("privacy_mode_enabled")
    val KEY_SHARED_COORD_PRECISION = stringPreferencesKey("shared_coord_precision")
    val KEY_SHOW_SHARE_LOCATION_NOTICE = booleanPreferencesKey("show_share_location_notice")
    val KEY_BACKTRACK_SPACING_METERS = floatPreferencesKey("backtrack_spacing_meters")
    val KEY_BACKTRACK_MIN_ACCURACY_METERS = floatPreferencesKey("backtrack_min_accuracy_meters")
    val KEY_BACKTRACK_RETURN_MODE = stringPreferencesKey("backtrack_return_mode")
    val KEY_BACKTRACK_AUTO_STOP = stringPreferencesKey("backtrack_auto_stop")
    val KEY_BACKTRACK_WAYPOINT_HAPTICS = booleanPreferencesKey("backtrack_waypoint_haptics")
    val KEY_SHOW_BACKTRACK_CARD = booleanPreferencesKey("show_backtrack_card")
    val KEY_HAS_SHOWN_BACKTRACK_WARNING = booleanPreferencesKey("has_shown_backtrack_warning")
    val KEY_METAL_SENSITIVITY = stringPreferencesKey("metal_detector_sensitivity")
    val KEY_METAL_DEFAULT_MODE = stringPreferencesKey("metal_detector_default_mode")
    val KEY_METAL_AUDIO_STYLE = stringPreferencesKey("metal_detector_audio_style")
    val KEY_METAL_SOUND_ENABLED = booleanPreferencesKey("metal_detector_sound_enabled")
    val KEY_METAL_HAPTICS_ENABLED = booleanPreferencesKey("metal_detector_haptics_enabled")
    val KEY_METAL_GRAPH_WINDOW_SECONDS = intPreferencesKey("metal_detector_graph_window_seconds")
    val KEY_METAL_BIAS_X = floatPreferencesKey("metal_detector_bias_x")
    val KEY_METAL_BIAS_Y = floatPreferencesKey("metal_detector_bias_y")
    val KEY_METAL_BIAS_Z = floatPreferencesKey("metal_detector_bias_z")
    val KEY_METAL_BIAS_CALIBRATED = booleanPreferencesKey("metal_detector_bias_calibrated")
    val KEY_HAS_SHOWN_METAL_INFO = booleanPreferencesKey("has_shown_metal_detector_info")
    val KEY_VIBRATION_DEFAULT_MODE = stringPreferencesKey("vibration_default_mode")
    val KEY_VIBRATION_UNIT = stringPreferencesKey("vibration_unit")
    val KEY_VIBRATION_GRAPH_WINDOW_SECONDS = intPreferencesKey("vibration_graph_window_seconds")
    val KEY_VIBRATION_FFT_WINDOW_SIZE = intPreferencesKey("vibration_fft_window_size")
    val KEY_VIBRATION_TRIGGER_THRESHOLD_MPS2 = floatPreferencesKey("vibration_trigger_threshold_mps2")
    val KEY_VIBRATION_ALERT_MODE = stringPreferencesKey("vibration_alert_mode")
    val KEY_VIBRATION_KEEP_SCREEN_ON = booleanPreferencesKey("vibration_keep_screen_on")
    val KEY_SKY_MAG_LIMIT = floatPreferencesKey("sky_mag_limit")
    val KEY_SKY_LABEL_DENSITY = stringPreferencesKey("sky_label_density")
    val KEY_SKY_NAMES_LANGUAGE = stringPreferencesKey("sky_names_language")
    val KEY_SKY_SHOW_CON_LINES = booleanPreferencesKey("sky_show_con_lines")
    val KEY_SKY_SHOW_CON_LABELS = booleanPreferencesKey("sky_show_con_labels")
    val KEY_SKY_SHOW_STAR_LABELS = booleanPreferencesKey("sky_show_star_labels")
    val KEY_SKY_SHOW_PLANETS = booleanPreferencesKey("sky_show_planets")
    val KEY_SKY_SHOW_SUN_MOON = booleanPreferencesKey("sky_show_sun_moon")
    val KEY_SKY_SHOW_DSOS = booleanPreferencesKey("sky_show_dsos")
    val KEY_SKY_SHOW_METEORS = booleanPreferencesKey("sky_show_meteors")
    val KEY_SKY_SHOW_HORIZON = booleanPreferencesKey("sky_show_horizon")
    val KEY_SKY_SHOW_EQUATOR = booleanPreferencesKey("sky_show_equator")
    val KEY_SKY_SHOW_ECLIPTIC = booleanPreferencesKey("sky_show_ecliptic")
    val KEY_SKY_SHOW_RADEC_GRID = booleanPreferencesKey("sky_show_radec_grid")
    val KEY_SKY_SHOW_ALTAZ_GRID = booleanPreferencesKey("sky_show_altaz_grid")
    val KEY_SKY_SHOW_MILKY_WAY = booleanPreferencesKey("sky_show_milky_way")
    val KEY_SKY_NIGHT_RED = booleanPreferencesKey("sky_night_red")
    val KEY_SKY_SENSOR_MODE = booleanPreferencesKey("sky_sensor_mode")
    val KEY_SKY_SENSOR_SMOOTHING = stringPreferencesKey("sky_sensor_smoothing")
    val KEY_SKY_DEFAULT_FOV = floatPreferencesKey("sky_default_fov")
    val KEY_SKY_TIMELAPSE_SPEED = stringPreferencesKey("sky_timelapse_speed")
    val KEY_SKY_FAVORITES = stringSetPreferencesKey("sky_favorites")
    val KEY_PLANNER_DEFAULT_TOLERANCE_DEG = floatPreferencesKey("planner_default_tolerance_deg")
    val KEY_PLANNER_DEFAULT_OBSERVER_HEIGHT_M = floatPreferencesKey("planner_default_observer_height_m")
    val KEY_PLANNER_REFRACTION_ENABLED = booleanPreferencesKey("planner_refraction_enabled")
    val KEY_PLANNER_DEFAULT_DATE_RANGE_DAYS = intPreferencesKey("planner_default_date_range_days")
    val KEY_HAS_SHOWN_PLANNER_LIMITS_INFO = booleanPreferencesKey("has_shown_planner_limits_info")
    val KEY_PANCHANG_AYANAMSA = stringPreferencesKey("panchang_ayanamsa")
    val KEY_PANCHANG_MONTH_SYSTEM = stringPreferencesKey("panchang_month_system")
    val KEY_PANCHANG_YEAR_SYSTEM = stringPreferencesKey("panchang_year_system")
    val KEY_PANCHANG_NAMES_LANGUAGE = stringPreferencesKey("panchang_names_language")
    val KEY_PANCHANG_CITY_ID = stringPreferencesKey("panchang_city_id")
    val KEY_PRAYER_METHOD = stringPreferencesKey("prayer_method")
    val KEY_PRAYER_ASR_SCHOOL = stringPreferencesKey("prayer_asr_school")
    val KEY_PRAYER_HIGH_LAT_RULE = stringPreferencesKey("prayer_high_lat_rule")
    val KEY_PRAYER_ADJ_FAJR = intPreferencesKey("prayer_adj_fajr")
    val KEY_PRAYER_ADJ_SUNRISE = intPreferencesKey("prayer_adj_sunrise")
    val KEY_PRAYER_ADJ_DHUHR = intPreferencesKey("prayer_adj_dhuhr")
    val KEY_PRAYER_ADJ_ASR = intPreferencesKey("prayer_adj_asr")
    val KEY_PRAYER_ADJ_MAGHRIB = intPreferencesKey("prayer_adj_maghrib")
    val KEY_PRAYER_ADJ_ISHA = intPreferencesKey("prayer_adj_isha")
    val KEY_HIJRI_ADJUSTMENT_DAYS = intPreferencesKey("hijri_adjustment_days")
    val KEY_PRAYER_REMINDERS_ENABLED = booleanPreferencesKey("prayer_reminders_enabled")
    val KEY_RAHU_KAAL_REMINDER_ENABLED = booleanPreferencesKey("rahu_kaal_reminder_enabled")
    val KEY_SHOW_PANCHANG_SUMMARY_CARD = booleanPreferencesKey("show_panchang_summary_card")
    val KEY_DISHASHOOL_TOLERANCE = stringPreferencesKey("dishashool_tolerance")
    val KEY_SHOW_CHANDRA_VASA = booleanPreferencesKey("show_chandra_vasa")
    val KEY_SHOW_DISHASHOOL_ON_DIAL = booleanPreferencesKey("show_dishashool_on_dial")
    val KEY_SHOW_DISHASHOOL_REMEDIES = booleanPreferencesKey("show_dishashool_remedies")
    val KEY_SHOW_DEVANAGARI_NAMES = booleanPreferencesKey("panchang_show_devanagari_names")
    val KEY_LEVEL_PITCH_OFFSET_DEG = floatPreferencesKey("level_pitch_offset_deg")
    val KEY_LEVEL_ROLL_OFFSET_DEG = floatPreferencesKey("level_roll_offset_deg")
    val KEY_LEVEL_CALIBRATED = booleanPreferencesKey("level_calibrated")
    val KEY_LEVEL_CALIBRATION_TIMESTAMP_MS = longPreferencesKey("level_calibration_timestamp_ms")
    val KEY_METAL_BIAS_TIMESTAMP_MS = longPreferencesKey("metal_bias_timestamp_ms")
    val KEY_METAL_BIAS_RMS_UT = floatPreferencesKey("metal_bias_rms_ut")
    val KEY_COMPASS_BIAS_X = floatPreferencesKey("compass_bias_x")
    val KEY_COMPASS_BIAS_Y = floatPreferencesKey("compass_bias_y")
    val KEY_COMPASS_BIAS_Z = floatPreferencesKey("compass_bias_z")
    val KEY_COMPASS_BIAS_CALIBRATED = booleanPreferencesKey("compass_bias_calibrated")
    val KEY_COMPASS_BIAS_TIMESTAMP_MS = longPreferencesKey("compass_bias_timestamp_ms")
    val KEY_COMPASS_BIAS_RMS_UT = floatPreferencesKey("compass_bias_rms_ut")
    val KEY_COMPASS_BIAS_RADIUS_UT = floatPreferencesKey("compass_bias_radius_ut")
    val KEY_COMPASS_BIAS_EXPECTED_UT = floatPreferencesKey("compass_bias_expected_ut")
    val KEY_AR_ALIGNMENT_OFFSET_DEG = floatPreferencesKey("ar_alignment_offset_deg")
    val KEY_AR_ALIGNMENT_TIMESTAMP_MS = longPreferencesKey("ar_alignment_timestamp_ms")
    val KEY_AR_ALIGNMENT_APPLY_TO_COMPASS = booleanPreferencesKey("ar_alignment_apply_to_compass")
    val KEY_USE_COMPASS_MAG_BIAS = booleanPreferencesKey("use_compass_mag_bias")
    val KEY_LOCATION_SOURCE_MODE = stringPreferencesKey("location_source_mode")
    val KEY_ONLINE_FEATURES_ENABLED = booleanPreferencesKey("online_features_enabled")
    val KEY_ONLINE_CONSENT_ACCEPTED = booleanPreferencesKey("online_consent_accepted")
    val KEY_ONLINE_LOCATION_PRECISION = stringPreferencesKey("online_location_precision")
    val KEY_MAP_PROVIDER_PREFERENCE = stringPreferencesKey("map_provider_preference")
    val KEY_HAS_SEEN_MAP_TILES_NOTICE = booleanPreferencesKey("has_seen_map_tiles_notice")
    val KEY_ONLINE_ELEVATION_OVERRIDE_M = doublePreferencesKey("online_elevation_override_m")
    val KEY_LAST_LATITUDE = doublePreferencesKey("last_known_latitude")
    val KEY_LAST_LONGITUDE = doublePreferencesKey("last_known_longitude")
    val KEY_LAST_HEADING_DEGREES = floatPreferencesKey("last_heading_degrees")
    val KEY_LAST_HEADING_TIMESTAMP_MS = longPreferencesKey("last_heading_timestamp_ms")
    val KEY_ONBOARDING_COMPLETED = booleanPreferencesKey("onboarding_completed")

    val resettableKeys: List<Preferences.Key<*>> = listOf(
        KEY_THEME,
        KEY_DYNAMIC_COLOR,
        KEY_NORTH_MODE,
        KEY_DISTANCE_UNIT,
        KEY_SPEED_UNIT,
        KEY_ALTITUDE_UNIT,
        KEY_COORDINATE_FORMAT,
        KEY_TIME_FORMAT,
        KEY_HAPTIC_STRENGTH,
        KEY_HAPTICS_ENABLED,
        KEY_KEEP_SCREEN_ON,
        KEY_KEEP_SCREEN_ON_DURING_TRIP,
        KEY_TRIP_MAX_ACCURACY_METERS,
        KEY_HEADING_SMOOTHING,
        KEY_VERTICAL_MODE,
        KEY_QIBLA_TOLERANCE_DEGREES,
        KEY_INTERFERENCE_WARNING_ENABLED,
        KEY_SHOW_HEADING_WARNING_BANNER,
        KEY_INTERFERENCE_SENSITIVITY,
        KEY_SHOW_SENSOR_STATUS_CARD,
        KEY_SHOW_DECLINATION_CARD,
        KEY_SHOW_GPS_CARD,
        KEY_SHOW_TRIP_CARD,
        KEY_SHOW_QIBLA_MARKER,
        KEY_SHOW_SUN_MOON_MARKERS,
        KEY_APP_LOCK_ENABLED,
        KEY_APP_LOCK_TIMEOUT,
        KEY_APP_LOCK_SCOPE,
        KEY_SCREENSHOT_PROTECTION,
        KEY_HIDE_IN_RECENTS,
        KEY_PRIVACY_MODE_ENABLED,
        KEY_SHARED_COORD_PRECISION,
        KEY_SHOW_SHARE_LOCATION_NOTICE,
        KEY_BACKTRACK_SPACING_METERS,
        KEY_BACKTRACK_MIN_ACCURACY_METERS,
        KEY_BACKTRACK_RETURN_MODE,
        KEY_BACKTRACK_AUTO_STOP,
        KEY_BACKTRACK_WAYPOINT_HAPTICS,
        KEY_SHOW_BACKTRACK_CARD,
        KEY_HAS_SHOWN_BACKTRACK_WARNING,
        KEY_METAL_SENSITIVITY,
        KEY_METAL_DEFAULT_MODE,
        KEY_METAL_AUDIO_STYLE,
        KEY_METAL_SOUND_ENABLED,
        KEY_METAL_HAPTICS_ENABLED,
        KEY_METAL_GRAPH_WINDOW_SECONDS,
        KEY_METAL_BIAS_X,
        KEY_METAL_BIAS_Y,
        KEY_METAL_BIAS_Z,
        KEY_METAL_BIAS_CALIBRATED,
        KEY_HAS_SHOWN_METAL_INFO,
        KEY_VIBRATION_DEFAULT_MODE,
        KEY_VIBRATION_UNIT,
        KEY_VIBRATION_GRAPH_WINDOW_SECONDS,
        KEY_VIBRATION_FFT_WINDOW_SIZE,
        KEY_VIBRATION_TRIGGER_THRESHOLD_MPS2,
        KEY_VIBRATION_ALERT_MODE,
        KEY_VIBRATION_KEEP_SCREEN_ON,
        KEY_SKY_MAG_LIMIT,
        KEY_SKY_LABEL_DENSITY,
        KEY_SKY_NAMES_LANGUAGE,
        KEY_SKY_SHOW_CON_LINES,
        KEY_SKY_SHOW_CON_LABELS,
        KEY_SKY_SHOW_STAR_LABELS,
        KEY_SKY_SHOW_PLANETS,
        KEY_SKY_SHOW_SUN_MOON,
        KEY_SKY_SHOW_DSOS,
        KEY_SKY_SHOW_METEORS,
        KEY_SKY_SHOW_HORIZON,
        KEY_SKY_SHOW_EQUATOR,
        KEY_SKY_SHOW_ECLIPTIC,
        KEY_SKY_SHOW_RADEC_GRID,
        KEY_SKY_SHOW_ALTAZ_GRID,
        KEY_SKY_SHOW_MILKY_WAY,
        KEY_SKY_NIGHT_RED,
        KEY_SKY_SENSOR_MODE,
        KEY_SKY_SENSOR_SMOOTHING,
        KEY_SKY_DEFAULT_FOV,
        KEY_SKY_TIMELAPSE_SPEED,
        KEY_SKY_FAVORITES,
        KEY_PLANNER_DEFAULT_TOLERANCE_DEG,
        KEY_PLANNER_DEFAULT_OBSERVER_HEIGHT_M,
        KEY_PLANNER_REFRACTION_ENABLED,
        KEY_PLANNER_DEFAULT_DATE_RANGE_DAYS,
        KEY_HAS_SHOWN_PLANNER_LIMITS_INFO,
        KEY_PANCHANG_AYANAMSA,
        KEY_PANCHANG_MONTH_SYSTEM,
        KEY_PANCHANG_YEAR_SYSTEM,
        KEY_PANCHANG_NAMES_LANGUAGE,
        KEY_PANCHANG_CITY_ID,
        KEY_PRAYER_METHOD,
        KEY_PRAYER_ASR_SCHOOL,
        KEY_PRAYER_HIGH_LAT_RULE,
        KEY_PRAYER_ADJ_FAJR,
        KEY_PRAYER_ADJ_SUNRISE,
        KEY_PRAYER_ADJ_DHUHR,
        KEY_PRAYER_ADJ_ASR,
        KEY_PRAYER_ADJ_MAGHRIB,
        KEY_PRAYER_ADJ_ISHA,
        KEY_HIJRI_ADJUSTMENT_DAYS,
        KEY_PRAYER_REMINDERS_ENABLED,
        KEY_RAHU_KAAL_REMINDER_ENABLED,
        KEY_SHOW_PANCHANG_SUMMARY_CARD,
        KEY_DISHASHOOL_TOLERANCE,
        KEY_SHOW_CHANDRA_VASA,
        KEY_SHOW_DISHASHOOL_ON_DIAL,
        KEY_SHOW_DISHASHOOL_REMEDIES,
        KEY_SHOW_DEVANAGARI_NAMES,
        KEY_LEVEL_PITCH_OFFSET_DEG,
        KEY_LEVEL_ROLL_OFFSET_DEG,
        KEY_LEVEL_CALIBRATED,
        KEY_LEVEL_CALIBRATION_TIMESTAMP_MS,
        KEY_METAL_BIAS_TIMESTAMP_MS,
        KEY_METAL_BIAS_RMS_UT,
        KEY_COMPASS_BIAS_X,
        KEY_COMPASS_BIAS_Y,
        KEY_COMPASS_BIAS_Z,
        KEY_COMPASS_BIAS_CALIBRATED,
        KEY_COMPASS_BIAS_TIMESTAMP_MS,
        KEY_COMPASS_BIAS_RMS_UT,
        KEY_COMPASS_BIAS_RADIUS_UT,
        KEY_COMPASS_BIAS_EXPECTED_UT,
        KEY_AR_ALIGNMENT_OFFSET_DEG,
        KEY_AR_ALIGNMENT_TIMESTAMP_MS,
        KEY_AR_ALIGNMENT_APPLY_TO_COMPASS,
        KEY_USE_COMPASS_MAG_BIAS,
        KEY_LOCATION_SOURCE_MODE,
        KEY_ONLINE_FEATURES_ENABLED,
        KEY_ONLINE_CONSENT_ACCEPTED,
        KEY_ONLINE_LOCATION_PRECISION,
        KEY_MAP_PROVIDER_PREFERENCE,
        KEY_HAS_SEEN_MAP_TILES_NOTICE,
        KEY_ONLINE_ELEVATION_OVERRIDE_M,
    )

    private inline fun <reified T : Enum<T>> parseEnum(raw: String?, fallback: T): T {
        if (raw == null) return fallback
        return runCatching { enumValueOf<T>(raw) }.getOrDefault(fallback)
    }

    fun mapToAppSettings(prefs: Preferences): AppSettings {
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

        return AppSettings(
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
                .coerceIn(MIN_TRIP_ACCURACY_METERS, MAX_TRIP_ACCURACY_METERS),
            headingSmoothing = parseEnum(prefs[KEY_HEADING_SMOOTHING], defaults.headingSmoothing),
            verticalMode = parseEnum(prefs[KEY_VERTICAL_MODE], defaults.verticalMode),
            qiblaToleranceDegrees = clampedTolerance,
            magneticInterferenceWarningEnabled = prefs[KEY_INTERFERENCE_WARNING_ENABLED]
                ?: defaults.magneticInterferenceWarningEnabled,
            showHeadingWarningBanner = prefs[KEY_SHOW_HEADING_WARNING_BANNER]
                ?: defaults.showHeadingWarningBanner,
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
            skyMagnitudeLimit = (prefs[KEY_SKY_MAG_LIMIT] ?: defaults.skyMagnitudeLimit)
                .coerceIn(MIN_SKY_MAGNITUDE, MAX_SKY_MAGNITUDE),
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
            skyDefaultFovDeg = (prefs[KEY_SKY_DEFAULT_FOV] ?: defaults.skyDefaultFovDeg)
                .coerceIn(MIN_SKY_FOV_DEG, MAX_SKY_FOV_DEG),
            skyTimelapseSpeed = parseEnum(prefs[KEY_SKY_TIMELAPSE_SPEED], defaults.skyTimelapseSpeed),
            skyFavorites = prefs[KEY_SKY_FAVORITES] ?: defaults.skyFavorites,
            plannerDefaultToleranceDeg = (prefs[KEY_PLANNER_DEFAULT_TOLERANCE_DEG] ?: defaults.plannerDefaultToleranceDeg)
                .coerceIn(MIN_PLANNER_TOLERANCE_DEG, MAX_PLANNER_TOLERANCE_DEG),
            plannerDefaultObserverHeightMeters = (
                prefs[KEY_PLANNER_DEFAULT_OBSERVER_HEIGHT_M] ?: defaults.plannerDefaultObserverHeightMeters
                ).coerceIn(MIN_PLANNER_OBSERVER_HEIGHT_M, MAX_PLANNER_OBSERVER_HEIGHT_M),
            plannerRefractionEnabled = prefs[KEY_PLANNER_REFRACTION_ENABLED] ?: defaults.plannerRefractionEnabled,
            plannerDefaultDateRangeDays = when (prefs[KEY_PLANNER_DEFAULT_DATE_RANGE_DAYS]) {
                30 -> 30
                90 -> 90
                365 -> 365
                730 -> 730
                else -> defaults.plannerDefaultDateRangeDays
            },
            hasShownPlannerLimitsInfo = prefs[KEY_HAS_SHOWN_PLANNER_LIMITS_INFO] ?: defaults.hasShownPlannerLimitsInfo,
            panchangAyanamsa = parseEnum(prefs[KEY_PANCHANG_AYANAMSA], defaults.panchangAyanamsa),
            panchangMonthSystem = parseEnum(prefs[KEY_PANCHANG_MONTH_SYSTEM], defaults.panchangMonthSystem),
            panchangYearSystem = parseEnum(prefs[KEY_PANCHANG_YEAR_SYSTEM], defaults.panchangYearSystem),
            panchangNamesLanguage = parseEnum(prefs[KEY_PANCHANG_NAMES_LANGUAGE], defaults.panchangNamesLanguage),
            panchangCityId = prefs[KEY_PANCHANG_CITY_ID] ?: defaults.panchangCityId,
            prayerMethod = parseEnum(prefs[KEY_PRAYER_METHOD], defaults.prayerMethod),
            prayerAsrSchool = parseEnum(prefs[KEY_PRAYER_ASR_SCHOOL], defaults.prayerAsrSchool),
            prayerHighLatRule = parseEnum(prefs[KEY_PRAYER_HIGH_LAT_RULE], defaults.prayerHighLatRule),
            prayerAdjustments = PrayerAdjustments(
                fajrMin = prefs[KEY_PRAYER_ADJ_FAJR] ?: 0,
                sunriseMin = prefs[KEY_PRAYER_ADJ_SUNRISE] ?: 0,
                dhuhrMin = prefs[KEY_PRAYER_ADJ_DHUHR] ?: 0,
                asrMin = prefs[KEY_PRAYER_ADJ_ASR] ?: 0,
                maghribMin = prefs[KEY_PRAYER_ADJ_MAGHRIB] ?: 0,
                ishaMin = prefs[KEY_PRAYER_ADJ_ISHA] ?: 0,
            ).clamped(),
            hijriAdjustmentDays = (prefs[KEY_HIJRI_ADJUSTMENT_DAYS] ?: defaults.hijriAdjustmentDays).coerceIn(-2, 2),
            prayerRemindersEnabled = prefs[KEY_PRAYER_REMINDERS_ENABLED] ?: defaults.prayerRemindersEnabled,
            rahuKaalReminderEnabled = prefs[KEY_RAHU_KAAL_REMINDER_ENABLED] ?: defaults.rahuKaalReminderEnabled,
            showPanchangSummaryCard = prefs[KEY_SHOW_PANCHANG_SUMMARY_CARD] ?: defaults.showPanchangSummaryCard,
            dishashoolTolerance = parseEnum(prefs[KEY_DISHASHOOL_TOLERANCE], defaults.dishashoolTolerance),
            showChandraVasa = prefs[KEY_SHOW_CHANDRA_VASA] ?: defaults.showChandraVasa,
            showDishashoolOnDial = prefs[KEY_SHOW_DISHASHOOL_ON_DIAL] ?: defaults.showDishashoolOnDial,
            showDishashoolRemedies = prefs[KEY_SHOW_DISHASHOOL_REMEDIES] ?: defaults.showDishashoolRemedies,
            showDevanagariNames = prefs[KEY_SHOW_DEVANAGARI_NAMES] ?: defaults.showDevanagariNames,
            levelPitchOffsetDeg = (prefs[KEY_LEVEL_PITCH_OFFSET_DEG] ?: defaults.levelPitchOffsetDeg)
                .takeIf { it.isFinite() }?.coerceIn(-MAX_LEVEL_OFFSET_DEG, MAX_LEVEL_OFFSET_DEG) ?: 0f,
            levelRollOffsetDeg = (prefs[KEY_LEVEL_ROLL_OFFSET_DEG] ?: defaults.levelRollOffsetDeg)
                .takeIf { it.isFinite() }?.coerceIn(-MAX_LEVEL_OFFSET_DEG, MAX_LEVEL_OFFSET_DEG) ?: 0f,
            isLevelCalibrated = prefs[KEY_LEVEL_CALIBRATED] ?: defaults.isLevelCalibrated,
            levelCalibrationTimestampMs = (prefs[KEY_LEVEL_CALIBRATION_TIMESTAMP_MS] ?: 0L).coerceAtLeast(0L),
            metalDetectorBiasTimestampMs = (prefs[KEY_METAL_BIAS_TIMESTAMP_MS] ?: 0L).coerceAtLeast(0L),
            metalDetectorBiasRmsUt = (prefs[KEY_METAL_BIAS_RMS_UT] ?: 0f).takeIf { it.isFinite() } ?: 0f,
            compassCalibration = run {
                val cal = prefs[KEY_COMPASS_BIAS_CALIBRATED] ?: false
                if (cal) {
                    val cx = prefs[KEY_COMPASS_BIAS_X] ?: 0f
                    val cy = prefs[KEY_COMPASS_BIAS_Y] ?: 0f
                    val cz = prefs[KEY_COMPASS_BIAS_Z] ?: 0f
                    val ts = (prefs[KEY_COMPASS_BIAS_TIMESTAMP_MS] ?: 0L).coerceAtLeast(0L)
                    val rms = (prefs[KEY_COMPASS_BIAS_RMS_UT] ?: 0f).takeIf { it.isFinite() && it >= 0f } ?: 0f
                    val radius = (prefs[KEY_COMPASS_BIAS_RADIUS_UT] ?: 0f).takeIf { it.isFinite() && it >= 0f } ?: 0f
                    val expected = prefs[KEY_COMPASS_BIAS_EXPECTED_UT]?.takeIf { it.isFinite() && it > 0f }
                    if (cx.isFinite() && cy.isFinite() && cz.isFinite()) {
                        CompassCalibrationRecord(
                            bias = SensorBias(xUt = cx, yUt = cy, zUt = cz, isCalibrated = true),
                            calibratedAtMillis = ts,
                            fitRmsUt = rms,
                            fittedRadiusUt = radius,
                            expectedFieldUt = expected,
                        )
                    } else {
                        CompassCalibrationRecord()
                    }
                } else {
                    CompassCalibrationRecord()
                }
            },
            arAlignment = ArAlignmentRecord(
                offsetDeg = clampArAlignmentOffsetDeg(prefs[KEY_AR_ALIGNMENT_OFFSET_DEG] ?: 0f),
                updatedAtMillis = (prefs[KEY_AR_ALIGNMENT_TIMESTAMP_MS] ?: 0L).coerceAtLeast(0L),
                applyToWholeCompass = prefs[KEY_AR_ALIGNMENT_APPLY_TO_COMPASS] ?: false,
            ),
            useCompassMagnetometerBias = prefs[KEY_USE_COMPASS_MAG_BIAS] ?: defaults.useCompassMagnetometerBias,
            locationSourceMode = parseEnum(prefs[KEY_LOCATION_SOURCE_MODE], defaults.locationSourceMode),
            onlineFeaturesEnabled = prefs[KEY_ONLINE_FEATURES_ENABLED] ?: defaults.onlineFeaturesEnabled,
            onlineConsentAccepted = prefs[KEY_ONLINE_CONSENT_ACCEPTED] ?: defaults.onlineConsentAccepted,
            onlineLocationPrecision = parseEnum(
                prefs[KEY_ONLINE_LOCATION_PRECISION],
                defaults.onlineLocationPrecision,
            ),
            mapProviderPreference = parseEnum(
                prefs[KEY_MAP_PROVIDER_PREFERENCE],
                defaults.mapProviderPreference,
            ),
            hasSeenMapTilesNotice = prefs[KEY_HAS_SEEN_MAP_TILES_NOTICE] ?: defaults.hasSeenMapTilesNotice,
            onlineElevationOverrideMeters = prefs[KEY_ONLINE_ELEVATION_OVERRIDE_M]?.takeIf { it.isFinite() },
        )
    }

    const val MAX_LEVEL_OFFSET_DEG = 15f

    const val MIN_TRIP_ACCURACY_METERS = 5f
    const val MAX_TRIP_ACCURACY_METERS = 100f
    const val MIN_SKY_MAGNITUDE = 3.0f
    const val MAX_SKY_MAGNITUDE = 6.5f
    const val MIN_SKY_FOV_DEG = 10f
    const val MAX_SKY_FOV_DEG = 120f
    const val MIN_PLANNER_TOLERANCE_DEG = 0.25f
    const val MAX_PLANNER_TOLERANCE_DEG = 3.0f
    const val MIN_PLANNER_OBSERVER_HEIGHT_M = 0.0f
    const val MAX_PLANNER_OBSERVER_HEIGHT_M = 500.0f
}
