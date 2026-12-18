package com.compass.app.ui.compass

import androidx.compose.runtime.Immutable
import com.compass.app.data.AppSettings
import com.compass.app.data.SettingsRepository
import com.compass.app.location.BacktrackSessionManager
import com.compass.app.sensors.SensorAccuracy
import com.compass.app.sensors.roundedDegrees
import com.compass.app.utils.AppErrorReporter
import com.compass.app.utils.AppLockManager
import com.compass.app.utils.AppLockSessionState
import com.compass.app.utils.DeclinationTracker
import com.compass.app.utils.DirectionUtils
import com.compass.app.utils.VastuUtils
import com.compass.app.utils.VastuZone
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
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

@Immutable
data class PlotDirectionMark(
    val headingDegrees: Int,
    val cardinalAbbreviation: String,
    val zone: VastuZone,
)

/**
 * Feature state holder for the primary Compass experience: active tab, Qibla/Sun-Moon/Vastu
 * overlays, bearing lock, offline magnetic declination cache, calibration prompt timing,
 * throttled Glance widget heading updates, and App Lock session transitions.
 */
class CompassStateHolder(
    private val settingsRepository: SettingsRepository,
    private val settingsProvider: () -> AppSettings,
    private val scope: CoroutineScope,
    private val onWidgetHeadingSaved: (suspend () -> Unit)? = null,
) {
    private val declinationTracker = DeclinationTracker()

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

    private val _isSettingsInitialized = MutableStateFlow(false)
    val isSettingsInitialized: StateFlow<Boolean> = _isSettingsInitialized.asStateFlow()

    private val _lockSessionState = MutableStateFlow(AppLockSessionState())
    val isAppLocked: StateFlow<Boolean> = _lockSessionState
        .map { it.isLocked }
        .stateIn(scope = scope, started = SharingStarted.Eagerly, initialValue = false)

    val shouldAutoPromptLock: StateFlow<Boolean> = _lockSessionState
        .map { AppLockManager.shouldAutoPrompt(it) }
        .stateIn(scope = scope, started = SharingStarted.Eagerly, initialValue = false)

    private val _declinationDegrees = MutableStateFlow<Float?>(null)
    val declinationDegrees: StateFlow<Float?> = _declinationDegrees.asStateFlow()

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
        scope.launch {
            settingsRepository.settingsFlow.collect { loaded ->
                BacktrackSessionManager.updateSettings(
                    spacingMeters = loaded.backtrackSpacingMeters,
                    minAccuracyMeters = loaded.backtrackMinAccuracyMeters,
                    autoStop = loaded.backtrackAutoStop,
                )
                if (!_isSettingsInitialized.value) {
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

    fun onAppLockEnabledChanged(enabled: Boolean) {
        if (!enabled) {
            _lockSessionState.value = AppLockManager.onAppLockDisabled()
        } else {
            _lockSessionState.update { AppLockManager.onAppLockEnabledAlreadyAuthenticated(it) }
        }
    }

    fun disableLockSession() {
        _lockSessionState.value = AppLockManager.onAppLockDisabled()
    }

    fun onAppBackgrounded(nowElapsedMs: Long, isChangingConfigurations: Boolean = false) {
        val currentSettings = settingsProvider()
        _lockSessionState.update { state ->
            AppLockManager.onBackgrounded(
                state = state,
                appLockEnabled = currentSettings.appLockEnabled,
                timeout = currentSettings.appLockTimeout,
                nowElapsedMs = nowElapsedMs,
                isBiometricPromptInFlight = isBiometricPromptInFlight,
                isChangingConfigurations = isChangingConfigurations,
            )
        }
    }

    fun onAppForegrounded(nowElapsedMs: Long) {
        val currentSettings = settingsProvider()
        _lockSessionState.update { state ->
            AppLockManager.onForegrounded(
                state = state,
                appLockEnabled = currentSettings.appLockEnabled,
                timeout = currentSettings.appLockTimeout,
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

    fun openCalibrationManually(currentAccuracy: SensorAccuracy?) {
        sawLowAccuracyWhilePromptOpen = isLowAccuracy(currentAccuracy)
        _showCalibrationPrompt.value = true
    }

    fun dismissCalibration(nowMs: Long) {
        _showCalibrationPrompt.value = false
        sawLowAccuracyWhilePromptOpen = false
        suppressedUntilMs = nowMs + CALIBRATION_COOLDOWN_MS
    }

    fun onHeadingObserved(headingDegrees: Float, nowMs: Long = System.currentTimeMillis()) {
        if (!headingDegrees.isFinite()) return
        val elapsed = nowMs - lastWidgetHeadingPersistMs
        if (lastWidgetHeadingPersistMs == 0L || elapsed >= WIDGET_SAVE_THROTTLE_MS) {
            lastWidgetHeadingPersistMs = nowMs
            scope.launch {
                runCatching {
                    settingsRepository.updateLastHeading(headingDegrees, nowMs)
                    onWidgetHeadingSaved?.invoke()
                }.onFailure { err ->
                    AppErrorReporter.recordError("HeadingSave", err)
                }
            }
        }
    }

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

    fun updateDeclination(
        latitude: Double,
        longitude: Double,
        altitudeMeters: Double,
        nowMillis: Long = System.currentTimeMillis(),
    ) {
        _declinationDegrees.value = declinationTracker.getOrUpdate(
            latitude = latitude,
            longitude = longitude,
            altitudeMeters = altitudeMeters,
            nowMillis = nowMillis,
        )
    }

    fun resetSessionState() {
        _lockedBearingDegrees.value = null
        _markedPlotDirection.value = null
        _declinationDegrees.value = null
        _isQiblaEnabled.value = false
        _isSunMoonEnabled.value = false
        _isVastuEnabled.value = false
        _selectedTab.value = CompassTab.COMPASS
        _lockSessionState.value = AppLockManager.onAppLockDisabled()
    }

    private fun isLowAccuracy(accuracy: SensorAccuracy?): Boolean =
        accuracy == SensorAccuracy.LOW || accuracy == SensorAccuracy.UNRELIABLE

    companion object {
        const val LOW_ACCURACY_TRIGGER_MS = 3_000L
        const val CALIBRATION_COOLDOWN_MS = 120_000L
        const val WIDGET_SAVE_THROTTLE_MS = 10_000L

        const val EXTRA_LAUNCH_MODE = "com.compass.app.EXTRA_LAUNCH_MODE"
        const val LAUNCH_MODE_COMPASS = "compass"
        const val LAUNCH_MODE_LEVEL = "level"
        const val LAUNCH_MODE_QIBLA = "qibla"
    }
}
