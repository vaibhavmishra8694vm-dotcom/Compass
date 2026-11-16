package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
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

enum class AltitudeUnit {
    METERS,
    FEET,
}

enum class CoordinateFormat {
    DECIMAL,
    DMS,
}

/**
 * Adaptive still-phone smoothing level for heading readings.
 * Controls jitter damping when the device is nearly stationary; fast turns respond immediately
 * regardless of the chosen level.
 */
enum class HeadingSmoothing(val stillAlpha: Float) {
    LOW(0.22f),
    MEDIUM(0.10f),
    HIGH(0.05f),
}

/**
 * Controls when the compass switches between the flat circular dial and the vertical tape UI.
 */
enum class VerticalMode {
    AUTO,
    ALWAYS_FLAT,
    ALWAYS_VERTICAL,
}

data class AppSettings(
    val theme: ThemePreference = ThemePreference.SYSTEM,
    val dynamicColor: Boolean = false,
    val northMode: NorthMode = NorthMode.TRUE_NORTH,
    val distanceUnit: DistanceUnit = DistanceUnit.KM,
    val altitudeUnit: AltitudeUnit = AltitudeUnit.METERS,
    val coordinateFormat: CoordinateFormat = CoordinateFormat.DECIMAL,
    val hapticsEnabled: Boolean = true,
    val keepScreenOn: Boolean = false,
    val headingSmoothing: HeadingSmoothing = HeadingSmoothing.MEDIUM,
    val verticalMode: VerticalMode = VerticalMode.AUTO,
    val appLockEnabled: Boolean = false,
    val hideInRecents: Boolean = false,
    val showShareLocationNotice: Boolean = true,
)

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
    suspend fun setAltitudeUnit(unit: AltitudeUnit)
    suspend fun setCoordinateFormat(format: CoordinateFormat)
    suspend fun setHapticsEnabled(enabled: Boolean)
    suspend fun setKeepScreenOn(enabled: Boolean)
    suspend fun setHeadingSmoothing(smoothing: HeadingSmoothing)
    suspend fun setVerticalMode(mode: VerticalMode)
    suspend fun setAppLockEnabled(enabled: Boolean)
    suspend fun setHideInRecents(enabled: Boolean)
    suspend fun setShowShareLocationNotice(enabled: Boolean)
    suspend fun updateLastHeading(headingDegrees: Float, timestampMillis: Long)
    suspend fun setOnboardingCompleted(completed: Boolean)
    suspend fun resetToDefaults()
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
        AppSettings(
            theme = parseEnum(prefs[KEY_THEME], defaults.theme),
            dynamicColor = prefs[KEY_DYNAMIC_COLOR] ?: defaults.dynamicColor,
            northMode = parseEnum(prefs[KEY_NORTH_MODE], defaults.northMode),
            distanceUnit = parseEnum(prefs[KEY_DISTANCE_UNIT], defaults.distanceUnit),
            altitudeUnit = parseEnum(prefs[KEY_ALTITUDE_UNIT], defaults.altitudeUnit),
            coordinateFormat = parseEnum(prefs[KEY_COORDINATE_FORMAT], defaults.coordinateFormat),
            hapticsEnabled = prefs[KEY_HAPTICS_ENABLED] ?: defaults.hapticsEnabled,
            keepScreenOn = prefs[KEY_KEEP_SCREEN_ON] ?: defaults.keepScreenOn,
            headingSmoothing = parseEnum(prefs[KEY_HEADING_SMOOTHING], defaults.headingSmoothing),
            verticalMode = parseEnum(prefs[KEY_VERTICAL_MODE], defaults.verticalMode),
            appLockEnabled = prefs[KEY_APP_LOCK_ENABLED] ?: defaults.appLockEnabled,
            hideInRecents = prefs[KEY_HIDE_IN_RECENTS] ?: defaults.hideInRecents,
            showShareLocationNotice = prefs[KEY_SHOW_SHARE_LOCATION_NOTICE] ?: defaults.showShareLocationNotice,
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

    override suspend fun setAltitudeUnit(unit: AltitudeUnit) {
        dataStore.edit { it[KEY_ALTITUDE_UNIT] = unit.name }
    }

    override suspend fun setCoordinateFormat(format: CoordinateFormat) {
        dataStore.edit { it[KEY_COORDINATE_FORMAT] = format.name }
    }

    override suspend fun setHapticsEnabled(enabled: Boolean) {
        dataStore.edit { it[KEY_HAPTICS_ENABLED] = enabled }
    }

    override suspend fun setKeepScreenOn(enabled: Boolean) {
        dataStore.edit { it[KEY_KEEP_SCREEN_ON] = enabled }
    }

    override suspend fun setHeadingSmoothing(smoothing: HeadingSmoothing) {
        dataStore.edit { it[KEY_HEADING_SMOOTHING] = smoothing.name }
    }

    override suspend fun setVerticalMode(mode: VerticalMode) {
        dataStore.edit { it[KEY_VERTICAL_MODE] = mode.name }
    }

    override suspend fun setAppLockEnabled(enabled: Boolean) {
        dataStore.edit { it[KEY_APP_LOCK_ENABLED] = enabled }
    }

    override suspend fun setHideInRecents(enabled: Boolean) {
        dataStore.edit { it[KEY_HIDE_IN_RECENTS] = enabled }
    }

    override suspend fun setShowShareLocationNotice(enabled: Boolean) {
        dataStore.edit { it[KEY_SHOW_SHARE_LOCATION_NOTICE] = enabled }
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
            prefs.remove(KEY_ALTITUDE_UNIT)
            prefs.remove(KEY_COORDINATE_FORMAT)
            prefs.remove(KEY_HAPTICS_ENABLED)
            prefs.remove(KEY_KEEP_SCREEN_ON)
            prefs.remove(KEY_HEADING_SMOOTHING)
            prefs.remove(KEY_VERTICAL_MODE)
            prefs.remove(KEY_APP_LOCK_ENABLED)
            prefs.remove(KEY_HIDE_IN_RECENTS)
            prefs.remove(KEY_SHOW_SHARE_LOCATION_NOTICE)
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
        private val KEY_ALTITUDE_UNIT = stringPreferencesKey("altitude_unit")
        private val KEY_COORDINATE_FORMAT = stringPreferencesKey("coordinate_format")
        private val KEY_HAPTICS_ENABLED = booleanPreferencesKey("haptics_enabled")
        private val KEY_KEEP_SCREEN_ON = booleanPreferencesKey("keep_screen_on")
        private val KEY_HEADING_SMOOTHING = stringPreferencesKey("heading_smoothing")
        private val KEY_VERTICAL_MODE = stringPreferencesKey("vertical_mode")
        private val KEY_APP_LOCK_ENABLED = booleanPreferencesKey("app_lock_enabled")
        private val KEY_HIDE_IN_RECENTS = booleanPreferencesKey("hide_in_recents")
        private val KEY_SHOW_SHARE_LOCATION_NOTICE = booleanPreferencesKey("show_share_location_notice")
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
