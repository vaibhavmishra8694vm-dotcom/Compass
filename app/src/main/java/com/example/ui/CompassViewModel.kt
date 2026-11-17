package com.example.ui

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.AltitudeUnit
import com.example.data.AppLockScope
import com.example.data.AppLockTimeout
import com.example.data.AppSettings
import com.example.data.CoordinateFormat
import com.example.data.CoordinatePrecision
import com.example.data.DataStoreSettingsRepository
import com.example.data.DistanceUnit
import com.example.data.EncryptedFileWaypointRepository
import com.example.data.HapticStrength
import com.example.data.HeadingSmoothing
import com.example.data.InMemoryWaypointRepository
import com.example.data.InterferenceSensitivity
import com.example.data.NorthMode
import com.example.data.ScreenshotProtection
import com.example.data.SettingsRepository
import com.example.data.SpeedUnit
import com.example.data.ThemePreference
import com.example.data.TimeFormat
import com.example.data.VerticalMode
import com.example.data.Waypoint
import com.example.data.WaypointRepository
import com.example.data.WaypointValidator
import com.example.data.WaypointsLoadState
import com.example.location.LocationStatus
import com.example.sensors.SensorAccuracy
import com.example.sensors.roundedDegrees
import com.example.utils.AppErrorReporter
import com.example.utils.AppLockManager
import com.example.utils.AppLockSessionState
import com.example.utils.DeclinationTracker
import com.example.utils.DirectionUtils
import com.example.utils.TripFix
import com.example.utils.TripState
import com.example.utils.TripTracker
import com.example.utils.VastuUtils
import com.example.utils.VastuZone
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class CompassTab {
    COMPASS,
    PLACES,
    LEVEL,
    AR,
}

data class PlotDirectionMark(
    val headingDegrees: Int,
    val cardinalAbbreviation: String,
    val zone: VastuZone,
)

/**
 * Holds UI preferences (via DataStore), active navigation tab, Qibla / Sun-Moon toggles,
 * encrypted offline waypoints + active target, locked bearing, cached offline magnetic
 * declination, figure-8 calibration prompt state, and throttled heading persistence.
 */
class CompassViewModel(
    private val settingsRepository: SettingsRepository,
    private val waypointRepository: WaypointRepository = InMemoryWaypointRepository(),
    private val onWidgetHeadingSaved: (suspend () -> Unit)? = null,
) : ViewModel() {

    private val declinationTracker = DeclinationTracker()

    val settings: StateFlow<AppSettings> = settingsRepository.settingsFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = AppSettings(),
    )

    val hasCompletedOnboarding: StateFlow<Boolean?> = settingsRepository.onboardingCompletedFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = null,
    )

    private val _selectedTab = MutableStateFlow(CompassTab.COMPASS)
    val selectedTab: StateFlow<CompassTab> = _selectedTab.asStateFlow()

    private val _isQiblaEnabled = MutableStateFlow(false)
    val isQiblaEnabled: StateFlow<Boolean> = _isQiblaEnabled.asStateFlow()

    private val _isSunMoonEnabled = MutableStateFlow(false)
    val isSunMoonEnabled: StateFlow<Boolean> = _isSunMoonEnabled.asStateFlow()

    private val _isVastuEnabled = MutableStateFlow(false)
    val isVastuEnabled: StateFlow<Boolean> = _isVastuEnabled.asStateFlow()

    private val _markedPlotDirection = MutableStateFlow<PlotDirectionMark?>(null)
    val markedPlotDirection: StateFlow<PlotDirectionMark?> = _markedPlotDirection.asStateFlow()

    // In-memory trip state (intentionally never persisted to disk)
    private val _tripState = MutableStateFlow(TripState())
    val tripState: StateFlow<TripState> = _tripState.asStateFlow()

    private val _isSettingsInitialized = MutableStateFlow(false)
    val isSettingsInitialized: StateFlow<Boolean> = _isSettingsInitialized.asStateFlow()

    private val _lockSessionState = MutableStateFlow(AppLockSessionState())
    val isAppLocked: StateFlow<Boolean> = _lockSessionState
        .map { it.isLocked }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.Eagerly,
            initialValue = false,
        )
    val shouldAutoPromptLock: StateFlow<Boolean> = _lockSessionState
        .map { AppLockManager.shouldAutoPrompt(it) }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.Eagerly,
            initialValue = false,
        )

    private val _declinationDegrees = MutableStateFlow<Float?>(null)
    val declinationDegrees: StateFlow<Float?> = _declinationDegrees.asStateFlow()

    val waypointsState: StateFlow<WaypointsLoadState> = waypointRepository.waypointsState

    private val _selectedTargetId = MutableStateFlow<String?>(null)
    val selectedTargetId: StateFlow<String?> = _selectedTargetId.asStateFlow()

    val targetWaypoint: StateFlow<Waypoint?> = combine(
        waypointsState,
        _selectedTargetId,
    ) { state, targetId ->
        if (targetId == null || state !is WaypointsLoadState.Ready) {
            null
        } else {
            state.waypoints.firstOrNull { it.id == targetId }
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = null,
    )

    private val _lockedBearingDegrees = MutableStateFlow<Float?>(null)
    val lockedBearingDegrees: StateFlow<Float?> = _lockedBearingDegrees.asStateFlow()

    private val _showCalibrationPrompt = MutableStateFlow(false)
    val showCalibrationPrompt: StateFlow<Boolean> = _showCalibrationPrompt.asStateFlow()

    private val _calibratedConfirmationCount = MutableStateFlow(0)
    val calibratedConfirmationCount: StateFlow<Int> = _calibratedConfirmationCount.asStateFlow()

    private var lowAccuracySinceMs: Long? = null
    private var suppressedUntilMs: Long = 0L
    private var sawLowAccuracyWhilePromptOpen: Boolean = false
    private var lastWidgetHeadingPersistMs: Long = 0L
    private var isBiometricPromptInFlight: Boolean = false

    init {
        viewModelScope.launch {
            settingsRepository.settingsFlow.collect { loaded ->
                val wasInitialized = _isSettingsInitialized.value
                if (!wasInitialized) {
                    _isSettingsInitialized.value = true
                    _lockSessionState.value = AppLockManager.onColdStart(loaded.appLockEnabled)
                } else if (!loaded.appLockEnabled) {
                    _lockSessionState.value = AppLockManager.onAppLockDisabled()
                }
            }
        }
    }

    fun selectTab(tab: CompassTab) {
        _selectedTab.value = tab
    }

    fun applyShortcutLaunchMode(mode: String?) {
        when (mode) {
            LAUNCH_MODE_COMPASS -> _selectedTab.value = CompassTab.COMPASS
            LAUNCH_MODE_LEVEL -> _selectedTab.value = CompassTab.LEVEL
            LAUNCH_MODE_QIBLA -> {
                _selectedTab.value = CompassTab.COMPASS
                _isQiblaEnabled.value = true
            }
        }
    }

    fun setTheme(theme: ThemePreference) {
        viewModelScope.launch { runCatching { settingsRepository.setTheme(theme) } }
    }

    fun setDynamicColor(enabled: Boolean) {
        viewModelScope.launch { runCatching { settingsRepository.setDynamicColor(enabled) } }
    }

    fun setNorthMode(mode: NorthMode) {
        viewModelScope.launch { runCatching { settingsRepository.setNorthMode(mode) } }
    }

    fun setDistanceUnit(unit: DistanceUnit) {
        viewModelScope.launch { runCatching { settingsRepository.setDistanceUnit(unit) } }
    }

    fun setSpeedUnit(unit: SpeedUnit) {
        viewModelScope.launch { runCatching { settingsRepository.setSpeedUnit(unit) } }
    }

    fun setAltitudeUnit(unit: AltitudeUnit) {
        viewModelScope.launch { runCatching { settingsRepository.setAltitudeUnit(unit) } }
    }

    fun setCoordinateFormat(format: CoordinateFormat) {
        viewModelScope.launch { runCatching { settingsRepository.setCoordinateFormat(format) } }
    }

    fun setTimeFormat(format: TimeFormat) {
        viewModelScope.launch { runCatching { settingsRepository.setTimeFormat(format) } }
    }

    fun setHapticStrength(strength: HapticStrength) {
        viewModelScope.launch { runCatching { settingsRepository.setHapticStrength(strength) } }
    }

    fun setHapticsEnabled(enabled: Boolean) {
        viewModelScope.launch { runCatching { settingsRepository.setHapticsEnabled(enabled) } }
    }

    fun setKeepScreenOn(enabled: Boolean) {
        viewModelScope.launch { runCatching { settingsRepository.setKeepScreenOn(enabled) } }
    }

    fun setKeepScreenOnDuringTrip(enabled: Boolean) {
        viewModelScope.launch { runCatching { settingsRepository.setKeepScreenOnDuringTrip(enabled) } }
    }

    fun setTripMaxAccuracyMeters(meters: Float) {
        viewModelScope.launch { runCatching { settingsRepository.setTripMaxAccuracyMeters(meters) } }
    }

    fun setHeadingSmoothing(smoothing: HeadingSmoothing) {
        viewModelScope.launch { runCatching { settingsRepository.setHeadingSmoothing(smoothing) } }
    }

    fun setVerticalMode(mode: VerticalMode) {
        viewModelScope.launch { runCatching { settingsRepository.setVerticalMode(mode) } }
    }

    fun setQiblaToleranceDegrees(degrees: Int) {
        viewModelScope.launch { runCatching { settingsRepository.setQiblaToleranceDegrees(degrees) } }
    }

    fun setMagneticInterferenceWarningEnabled(enabled: Boolean) {
        viewModelScope.launch { runCatching { settingsRepository.setMagneticInterferenceWarningEnabled(enabled) } }
    }

    fun setInterferenceSensitivity(sensitivity: InterferenceSensitivity) {
        viewModelScope.launch { runCatching { settingsRepository.setInterferenceSensitivity(sensitivity) } }
    }

    fun setShowSensorStatusCard(visible: Boolean) {
        viewModelScope.launch { runCatching { settingsRepository.setShowSensorStatusCard(visible) } }
    }

    fun setShowDeclinationCard(visible: Boolean) {
        viewModelScope.launch { runCatching { settingsRepository.setShowDeclinationCard(visible) } }
    }

    fun setShowGpsCard(visible: Boolean) {
        viewModelScope.launch { runCatching { settingsRepository.setShowGpsCard(visible) } }
    }

    fun setShowTripCard(visible: Boolean) {
        viewModelScope.launch { runCatching { settingsRepository.setShowTripCard(visible) } }
    }

    fun setShowQiblaMarker(visible: Boolean) {
        viewModelScope.launch { runCatching { settingsRepository.setShowQiblaMarker(visible) } }
    }

    fun setShowSunMoonMarkers(visible: Boolean) {
        viewModelScope.launch { runCatching { settingsRepository.setShowSunMoonMarkers(visible) } }
    }

    fun setAppLockEnabled(enabled: Boolean) {
        if (!enabled) {
            _lockSessionState.value = AppLockManager.onAppLockDisabled()
        } else {
            _lockSessionState.update { AppLockManager.onAppLockEnabledAlreadyAuthenticated(it) }
        }
        viewModelScope.launch { runCatching { settingsRepository.setAppLockEnabled(enabled) } }
    }

    fun setAppLockTimeout(timeout: AppLockTimeout) {
        viewModelScope.launch { runCatching { settingsRepository.setAppLockTimeout(timeout) } }
    }

    fun setAppLockScope(scope: AppLockScope) {
        viewModelScope.launch { runCatching { settingsRepository.setAppLockScope(scope) } }
    }

    fun setScreenshotProtection(protection: ScreenshotProtection) {
        viewModelScope.launch { runCatching { settingsRepository.setScreenshotProtection(protection) } }
    }

    fun setHideInRecents(enabled: Boolean) {
        viewModelScope.launch { runCatching { settingsRepository.setHideInRecents(enabled) } }
    }

    fun setPrivacyModeEnabled(enabled: Boolean) {
        viewModelScope.launch { runCatching { settingsRepository.setPrivacyModeEnabled(enabled) } }
    }

    fun setSharedCoordinatePrecision(precision: CoordinatePrecision) {
        viewModelScope.launch { runCatching { settingsRepository.setSharedCoordinatePrecision(precision) } }
    }

    fun setShowShareLocationNotice(enabled: Boolean) {
        viewModelScope.launch { runCatching { settingsRepository.setShowShareLocationNotice(enabled) } }
    }

    fun resetSettingsToDefaults() {
        _lockSessionState.value = AppLockManager.onAppLockDisabled()
        viewModelScope.launch { runCatching { settingsRepository.resetToDefaults() } }
    }

    fun eraseAllAppData() {
        _selectedTargetId.value = null
        _lockedBearingDegrees.value = null
        _markedPlotDirection.value = null
        _tripState.value = TripTracker.reset()
        _declinationDegrees.value = null
        _isQiblaEnabled.value = false
        _isSunMoonEnabled.value = false
        _isVastuEnabled.value = false
        _selectedTab.value = CompassTab.COMPASS
        _lockSessionState.value = AppLockManager.onAppLockDisabled()
        viewModelScope.launch {
            runCatching { waypointRepository.resetSavedPlaces() }
            runCatching { settingsRepository.eraseAllAppData() }
        }
    }

    fun completeOnboarding() {
        viewModelScope.launch { runCatching { settingsRepository.setOnboardingCompleted(true) } }
    }

    fun toggleQibla() {
        _isQiblaEnabled.update { !it }
    }

    fun toggleSunMoon() {
        _isSunMoonEnabled.update { !it }
    }

    fun toggleVastu() {
        _isVastuEnabled.update { !it }
    }

    fun markPlotDirection(headingDegrees: Float?) {
        if (headingDegrees == null) return
        val normalized = DirectionUtils.normalizeAngle(headingDegrees)
        _markedPlotDirection.value = PlotDirectionMark(
            headingDegrees = normalized.roundedDegrees(),
            cardinalAbbreviation = DirectionUtils.getCardinalDirection(normalized),
            zone = VastuUtils.zoneForHeading(normalized),
        )
    }

    fun clearPlotDirection() {
        _markedPlotDirection.value = null
    }

    fun startTrip(nowMs: Long = System.currentTimeMillis()) {
        _tripState.update { TripTracker.start(it, nowMs) }
    }

    fun pauseTrip(nowMs: Long = System.currentTimeMillis()) {
        _tripState.update { TripTracker.pause(it, nowMs) }
    }

    fun resetTrip() {
        _tripState.value = TripTracker.reset()
    }

    fun onTripTick(nowMs: Long = System.currentTimeMillis()) {
        if (_tripState.value.isRunning) {
            _tripState.update { TripTracker.onTick(it, nowMs) }
        }
    }

    fun onAppBackgrounded(nowElapsedMs: Long, isChangingConfigurations: Boolean = false) {
        _lockSessionState.update { state ->
            AppLockManager.onBackgrounded(
                state = state,
                appLockEnabled = settings.value.appLockEnabled,
                timeout = settings.value.appLockTimeout,
                nowElapsedMs = nowElapsedMs,
                isBiometricPromptInFlight = isBiometricPromptInFlight,
                isChangingConfigurations = isChangingConfigurations,
            )
        }
    }

    fun onAppForegrounded(nowElapsedMs: Long) {
        _lockSessionState.update { state ->
            AppLockManager.onForegrounded(
                state = state,
                appLockEnabled = settings.value.appLockEnabled,
                timeout = settings.value.appLockTimeout,
                nowElapsedMs = nowElapsedMs,
                isBiometricPromptInFlight = isBiometricPromptInFlight,
            )
        }
    }

    fun setBiometricPromptActive(active: Boolean) {
        isBiometricPromptInFlight = active
    }

    fun markLockPromptTriggered() {
        _lockSessionState.update { AppLockManager.markPromptTriggered(it) }
    }

    fun unlockApp() {
        _lockSessionState.update { AppLockManager.onUnlocked(it) }
    }

    fun toggleBearingLock(currentHeadingDegrees: Float?) {
        if (_lockedBearingDegrees.value != null) {
            _lockedBearingDegrees.value = null
        } else if (currentHeadingDegrees != null) {
            _lockedBearingDegrees.value = DirectionUtils.normalizeAngle(currentHeadingDegrees)
        }
    }

    fun clearBearingLock() {
        _lockedBearingDegrees.value = null
    }

    fun selectTargetWaypoint(id: String?) {
        _selectedTargetId.value = id
        if (id != null) {
            _selectedTab.value = CompassTab.COMPASS
        }
    }

    fun addWaypoint(
        name: String,
        latitude: Double,
        longitude: Double,
        altitude: Double?,
        note: String,
    ) {
        val sanitizedName = WaypointValidator.sanitizeName(name)
        if (sanitizedName.isEmpty() || !WaypointValidator.isValidCoordinates(latitude, longitude, altitude)) {
            return
        }
        val sanitizedNote = WaypointValidator.sanitizeNote(note)
        viewModelScope.launch {
            runCatching {
                waypointRepository.addWaypoint(
                    name = sanitizedName,
                    latitude = latitude,
                    longitude = longitude,
                    altitude = altitude,
                    note = sanitizedNote,
                )
            }
        }
    }

    fun renameWaypoint(id: String, newName: String) {
        val sanitizedName = WaypointValidator.sanitizeName(newName)
        if (sanitizedName.isEmpty()) return
        viewModelScope.launch {
            runCatching { waypointRepository.renameWaypoint(id, sanitizedName) }
        }
    }

    fun deleteWaypoint(id: String) {
        if (_selectedTargetId.value == id) {
            _selectedTargetId.value = null
        }
        viewModelScope.launch {
            runCatching { waypointRepository.deleteWaypoint(id) }
        }
    }

    fun resetSavedPlaces() {
        _selectedTargetId.value = null
        viewModelScope.launch {
            runCatching { waypointRepository.resetSavedPlaces() }
        }
    }

    fun openCalibrationManually(currentAccuracy: SensorAccuracy?) {
        sawLowAccuracyWhilePromptOpen = isLowAccuracy(currentAccuracy)
        _showCalibrationPrompt.value = true
    }

    fun dismissCalibration(nowMs: Long) {
        _showCalibrationPrompt.value = false
        sawLowAccuracyWhilePromptOpen = false
        // Suppress automatic re-prompt for 2 minutes after user dismissal
        suppressedUntilMs = nowMs + CALIBRATION_COOLDOWN_MS
    }

    /**
     * Persists the latest heading + timestamp for the Glance widget at most once every 10 seconds
     * to conserve battery.
     */
    fun onHeadingObserved(headingDegrees: Float, nowMs: Long = System.currentTimeMillis()) {
        if (!headingDegrees.isFinite()) return
        val elapsed = nowMs - lastWidgetHeadingPersistMs
        if (lastWidgetHeadingPersistMs == 0L || elapsed >= WIDGET_SAVE_THROTTLE_MS) {
            lastWidgetHeadingPersistMs = nowMs
            viewModelScope.launch {
                runCatching {
                    settingsRepository.updateLastHeading(headingDegrees, nowMs)
                    onWidgetHeadingSaved?.invoke()
                }.onFailure { err ->
                    AppErrorReporter.recordError("HeadingSave", err)
                }
            }
        }
    }

    /**
     * Tracks sustained low/unreliable sensor accuracy (~3s) to auto-open the calibration prompt,
     * and auto-closes with a confirmation event when accuracy recovers to MEDIUM or HIGH.
     */
    fun onSensorAccuracyObserved(accuracy: SensorAccuracy, nowMs: Long) {
        if (isLowAccuracy(accuracy)) {
            val startedAt = lowAccuracySinceMs ?: nowMs.also { lowAccuracySinceMs = it }
            if (_showCalibrationPrompt.value) {
                sawLowAccuracyWhilePromptOpen = true
            } else if ((nowMs - startedAt) >= LOW_ACCURACY_TRIGGER_MS && nowMs >= suppressedUntilMs) {
                sawLowAccuracyWhilePromptOpen = true
                _showCalibrationPrompt.value = true
            }
        } else {
            lowAccuracySinceMs = null
            if (_showCalibrationPrompt.value && sawLowAccuracyWhilePromptOpen) {
                _showCalibrationPrompt.value = false
                sawLowAccuracyWhilePromptOpen = false
                _calibratedConfirmationCount.update { it + 1 }
            }
        }
    }

    /**
     * Updates cached offline magnetic declination whenever GPS provides coordinates,
     * and feeds active in-memory Trip metrics with accuracy filtering (default 25 m).
     */
    fun onLocationStatusChanged(status: LocationStatus) {
        if (status is LocationStatus.Granted) {
            runCatching {
                val computed = declinationTracker.getOrUpdate(
                    latitude = status.latitude,
                    longitude = status.longitude,
                    altitudeMeters = status.altitudeMeters ?: 0.0,
                )
                _declinationDegrees.value = computed

                if (_tripState.value.isRunning) {
                    val maxAcc = settings.value.tripMaxAccuracyMeters
                    _tripState.update { current ->
                        TripTracker.onLocationUpdate(
                            state = current,
                            fix = TripFix(
                                latitude = status.latitude,
                                longitude = status.longitude,
                                accuracyMeters = status.accuracyMeters,
                                speedMetersPerSecond = status.speedMetersPerSecond,
                                speedAccuracyMetersPerSecond = status.speedAccuracyMetersPerSecond,
                                timestampMillis = status.timestampMillis,
                            ),
                            maxAccuracyMeters = maxAcc,
                        )
                    }
                }
            }.onFailure { err ->
                AppErrorReporter.recordError("LocationStatusUpdate", err)
            }
        }
    }

    private fun isLowAccuracy(accuracy: SensorAccuracy?): Boolean =
        accuracy == SensorAccuracy.LOW || accuracy == SensorAccuracy.UNRELIABLE

    class Factory(
        private val settingsRepository: SettingsRepository,
        private val waypointRepository: WaypointRepository,
        private val onWidgetHeadingSaved: (suspend () -> Unit)? = null,
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            require(modelClass.isAssignableFrom(CompassViewModel::class.java)) {
                "Unknown ViewModel class: ${modelClass.name}"
            }
            return CompassViewModel(
                settingsRepository = settingsRepository,
                waypointRepository = waypointRepository,
                onWidgetHeadingSaved = onWidgetHeadingSaved,
            ) as T
        }

        companion object {
            fun fromContext(
                context: Context,
                onWidgetHeadingSaved: (suspend () -> Unit)? = null,
            ): Factory = Factory(
                settingsRepository = DataStoreSettingsRepository.getInstance(context),
                waypointRepository = EncryptedFileWaypointRepository.getInstance(context),
                onWidgetHeadingSaved = onWidgetHeadingSaved,
            )
        }
    }

    companion object {
        const val LOW_ACCURACY_TRIGGER_MS = 3_000L
        const val CALIBRATION_COOLDOWN_MS = 120_000L // 2 minutes
        const val WIDGET_SAVE_THROTTLE_MS = 10_000L // 10 seconds

        const val EXTRA_LAUNCH_MODE = "com.example.EXTRA_LAUNCH_MODE"
        const val LAUNCH_MODE_COMPASS = "compass"
        const val LAUNCH_MODE_LEVEL = "level"
        const val LAUNCH_MODE_QIBLA = "qibla"
    }
}
