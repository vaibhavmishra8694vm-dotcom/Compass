package com.compass.app

import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.view.WindowManager
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.window.SecureFlagPolicy
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.compass.app.sensors.SensorAccuracy
import com.compass.app.ui.CompassAppNavHost
import com.compass.app.ui.CompassTab
import com.compass.app.ui.CompassViewModel
import com.compass.app.ui.OnboardingScreen
import com.compass.app.ui.ROUTE_BIRTHDAY_SKY
import com.compass.app.ui.ROUTE_NAMAZ
import com.compass.app.ui.ROUTE_PANCHANG
import com.compass.app.ui.ROUTE_PLANNER
import com.compass.app.ui.ROUTE_SETTINGS
import com.compass.app.ui.common.AppLockGateScreen
import com.compass.app.ui.common.DeviceCredentialBridge
import com.compass.app.ui.common.LocalSecureFlagPolicy
import com.compass.app.ui.common.canAuthenticateAppLock
import com.compass.app.ui.theme.CompassTheme
import com.compass.app.ui.theme.resolveIsDarkTheme
import com.compass.app.utils.AppErrorReporter
import com.compass.app.utils.AppLockManager
import com.compass.app.utils.DebugErrorBanner
import com.compass.app.utils.LocalPermissionRevision
import com.compass.app.utils.PanchangReminderScheduler
import com.compass.app.utils.PermissionManager
import com.compass.app.utils.VibrationCsvExportBridge
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

class MainActivity : FragmentActivity() {

    private val _permissionRevision = MutableStateFlow(0)
    val permissionRevision: StateFlow<Int> = _permissionRevision.asStateFlow()

    private val _resumeRevision = MutableStateFlow(0)
    private val _pendingDeepLinkRoute = MutableStateFlow<String?>(null)

    private val viewModel: CompassViewModel by viewModels {
        AppContainer.getInstance(applicationContext).compassViewModelFactory()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        runCatching { installSplashScreen() }
            .onFailure { AppErrorReporter.recordError("SplashScreen", it) }
        super.onCreate(savedInstanceState)
        runCatching { enableEdgeToEdge() }
            .onFailure { AppErrorReporter.recordError("EdgeToEdge", it) }
        if (savedInstanceState == null) {
            handleLaunchShortcut(intent)
        }

        setContent {
            val currentPermissionRevision by permissionRevision.collectAsStateWithLifecycle()
            val currentResumeRevision by _resumeRevision.collectAsStateWithLifecycle()
            val pendingDeepLinkRoute by _pendingDeepLinkRoute.collectAsStateWithLifecycle()
            val settings by viewModel.settings.collectAsStateWithLifecycle()
            val isSettingsInitialized by viewModel.isSettingsInitialized.collectAsStateWithLifecycle()
            val isAppLocked by viewModel.isAppLocked.collectAsStateWithLifecycle()
            val shouldAutoPromptLock by viewModel.shouldAutoPromptLock.collectAsStateWithLifecycle()
            val hasCompletedOnboarding by viewModel.hasCompletedOnboarding.collectAsStateWithLifecycle()
            val selectedTab by viewModel.selectedTab.collectAsStateWithLifecycle()
            val isQiblaEnabled by viewModel.isQiblaEnabled.collectAsStateWithLifecycle()
            val isSunMoonEnabled by viewModel.isSunMoonEnabled.collectAsStateWithLifecycle()
            val isVastuEnabled by viewModel.isVastuEnabled.collectAsStateWithLifecycle()
            val markedPlotDirection by viewModel.markedPlotDirection.collectAsStateWithLifecycle()
            val tripState by viewModel.tripState.collectAsStateWithLifecycle()
            val declinationDegrees by viewModel.declinationDegrees.collectAsStateWithLifecycle()
            val waypointsState by viewModel.waypointsState.collectAsStateWithLifecycle()
            val selectedTargetId by viewModel.selectedTargetId.collectAsStateWithLifecycle()
            val targetWaypoint by viewModel.targetWaypoint.collectAsStateWithLifecycle()
            val lockedBearingDegrees by viewModel.lockedBearingDegrees.collectAsStateWithLifecycle()
            val showCalibrationPrompt by viewModel.showCalibrationPrompt.collectAsStateWithLifecycle()
            val calibratedConfirmationCount by viewModel.calibratedConfirmationCount.collectAsStateWithLifecycle()
            val backtrackPathsState by viewModel.backtrackPathsState.collectAsStateWithLifecycle()
            val backtrackRecordingSnapshot by viewModel.backtrackRecordingSnapshot.collectAsStateWithLifecycle()
            val stoppedBacktrackSession by viewModel.stoppedBacktrackSession.collectAsStateWithLifecycle()
            val backtrackGuideState by viewModel.backtrackGuideState.collectAsStateWithLifecycle()
            val backtrackSaveFullPrompt by viewModel.backtrackSaveFullPrompt.collectAsStateWithLifecycle()

            val navController = rememberNavController()
            val navBackStackEntry by navController.currentBackStackEntryAsState()
            val currentRoute = navBackStackEntry?.destination?.route
            val isSettingsOnTop = currentRoute == ROUTE_SETTINGS
            val isPlannerOnTop = currentRoute == ROUTE_PLANNER
            val isPanchangOnTop = currentRoute == ROUTE_PANCHANG || currentRoute == ROUTE_NAMAZ
            val isBirthdaySkyOnTop = currentRoute == ROUTE_BIRTHDAY_SKY

            var isCompassSensitiveSheetOpen by remember { mutableStateOf(false) }
            var showCalibrationFromSettings by remember { mutableStateOf(false) }
            var latestObservedAccuracy by remember { mutableStateOf(SensorAccuracy.MEDIUM) }

            val deviceCanLock = remember(currentResumeRevision) {
                canAuthenticateAppLock(this@MainActivity)
            }
            val isFullLockScreen = isSettingsInitialized &&
                AppLockManager.isFullAppLocked(
                    appLockEnabled = settings.appLockEnabled,
                    scope = settings.appLockScope,
                    isLocked = isAppLocked,
                ) &&
                deviceCanLock
            val isPlacesLocked = AppLockManager.isPlacesLocked(
                appLockEnabled = settings.appLockEnabled,
                isLocked = isAppLocked,
            ) && deviceCanLock
            val isShareLocked = AppLockManager.isShareLocked(
                appLockEnabled = settings.appLockEnabled,
                isLocked = isAppLocked,
            ) && deviceCanLock

            val isSensitiveSurfaceVisible = hasCompletedOnboarding == true && (
                isPlannerOnTop ||
                    isPanchangOnTop ||
                    isBirthdaySkyOnTop ||
                    (!isSettingsOnTop && (
                        selectedTab == CompassTab.PLACES ||
                            tripState.isRunning ||
                            tripState.hasStarted ||
                            backtrackRecordingSnapshot.isRecording ||
                            stoppedBacktrackSession != null ||
                            backtrackGuideState != null
                        )) ||
                    isCompassSensitiveSheetOpen
                )

            val isScreenProtectionActive = AppLockManager.shouldApplyFlagSecure(
                protection = settings.screenshotProtection,
                isLockScreenVisible = isFullLockScreen,
                isSensitiveSurfaceVisible = isSensitiveSurfaceVisible,
            )

            DisposableEffect(isScreenProtectionActive) {
                runCatching {
                    if (isScreenProtectionActive) {
                        window?.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
                    } else {
                        window?.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
                    }
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        setRecentsScreenshotEnabled(!isScreenProtectionActive)
                    }
                }.onFailure { err ->
                    AppErrorReporter.recordError("WindowFlags", err)
                }
                onDispose { }
            }

            val isDarkTheme = resolveIsDarkTheme(settings.theme)
            val secureFlagPolicy = if (isScreenProtectionActive) {
                SecureFlagPolicy.SecureOn
            } else {
                SecureFlagPolicy.Inherit
            }

            CompositionLocalProvider(
                LocalPermissionRevision provides currentPermissionRevision,
                LocalSecureFlagPolicy provides secureFlagPolicy,
            ) {
                CompassTheme(
                    darkTheme = isDarkTheme,
                    dynamicColor = settings.dynamicColor,
                ) {
                    Column(modifier = Modifier.fillMaxSize()) {
                        DebugErrorBanner(modifier = Modifier.statusBarsPadding())

                        Box(modifier = Modifier.weight(1f)) {
                            when {
                                !isSettingsInitialized || hasCompletedOnboarding == null -> {
                                    Surface(
                                        modifier = Modifier.fillMaxSize(),
                                        color = MaterialTheme.colorScheme.background,
                                    ) {
                                        Box(modifier = Modifier.fillMaxSize())
                                    }
                                }

                                isFullLockScreen -> {
                                    AppLockGateScreen(
                                        shouldAutoPrompt = shouldAutoPromptLock,
                                        onAutoPromptConsumed = viewModel::markLockPromptTriggered,
                                        onPromptActiveChanged = viewModel::setBiometricPromptActive,
                                        onUnlocked = viewModel::unlockApp,
                                    )
                                }

                                hasCompletedOnboarding == false -> {
                                    OnboardingScreen(
                                        onCompleteOnboarding = viewModel::completeOnboarding,
                                        permissionRevision = currentPermissionRevision,
                                    )
                                }

                                else -> {
                                    CompassAppNavHost(
                                        navController = navController,
                                        viewModel = viewModel,
                                        settings = settings,
                                        isDarkTheme = isDarkTheme,
                                        selectedTab = selectedTab,
                                        isQiblaEnabled = isQiblaEnabled,
                                        isSunMoonEnabled = isSunMoonEnabled,
                                        isVastuEnabled = isVastuEnabled,
                                        markedPlotDirection = markedPlotDirection,
                                        tripState = tripState,
                                        declinationDegrees = declinationDegrees,
                                        waypointsState = waypointsState,
                                        selectedTargetId = selectedTargetId,
                                        targetWaypoint = targetWaypoint,
                                        lockedBearingDegrees = lockedBearingDegrees,
                                        showCalibrationPrompt = showCalibrationPrompt,
                                        calibratedConfirmationCount = calibratedConfirmationCount,
                                        backtrackPathsState = backtrackPathsState,
                                        backtrackRecordingSnapshot = backtrackRecordingSnapshot,
                                        stoppedBacktrackSession = stoppedBacktrackSession,
                                        backtrackGuideState = backtrackGuideState,
                                        backtrackSaveFullPrompt = backtrackSaveFullPrompt,
                                        isPlacesLocked = isPlacesLocked,
                                        isShareLocked = isShareLocked,
                                        isSettingsOnTop = isSettingsOnTop,
                                        showCalibrationFromSettings = showCalibrationFromSettings,
                                        latestObservedAccuracy = latestObservedAccuracy,
                                        onCompassSensitiveSheetChanged = { isCompassSensitiveSheetOpen = it },
                                        onSensorAccuracyObserved = { accuracy, nowMs ->
                                            latestObservedAccuracy = accuracy
                                            viewModel.onSensorAccuracyObserved(accuracy, nowMs)
                                        },
                                        onOpenCalibrationFromSettings = { showCalibrationFromSettings = true },
                                        onDismissCalibrationFromSettings = { showCalibrationFromSettings = false },
                                        pendingDeepLinkRoute = pendingDeepLinkRoute,
                                        onDeepLinkConsumed = { _pendingDeepLinkRoute.value = null },
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<String>,
        grantResults: IntArray,
    ) {
        runCatching {
            super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        }.onFailure { err ->
            AppErrorReporter.recordError("PermissionsResult", err)
        }
        _permissionRevision.update { it + 1 }
        PermissionManager.notifyPermissionsUpdated()
    }

    @Deprecated("Required for API 24-29 KeyguardManager confirm credential fallback")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        val handledCredential = DeviceCredentialBridge.onActivityResult(requestCode, resultCode)
        val handledCsvExport = if (!handledCredential) {
            VibrationCsvExportBridge.onActivityResult(this, requestCode, resultCode, data)
        } else {
            false
        }
        if (!handledCredential && !handledCsvExport) {
            super.onActivityResult(requestCode, resultCode, data)
        }
    }

    override fun onStart() {
        super.onStart()
        runCatching {
            viewModel.onAppForegrounded(SystemClock.elapsedRealtime())
            PanchangReminderScheduler.rescheduleFromStoredState(applicationContext)
        }.onFailure { err ->
            AppErrorReporter.recordError("AppForeground", err)
        }
    }

    override fun onResume() {
        super.onResume()
        _resumeRevision.update { it + 1 }
    }

    override fun onStop() {
        super.onStop()
        runCatching {
            viewModel.onAppBackgrounded(
                nowElapsedMs = SystemClock.elapsedRealtime(),
                isChangingConfigurations = isChangingConfigurations,
            )
        }.onFailure { err ->
            AppErrorReporter.recordError("AppBackground", err)
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleLaunchShortcut(intent)
    }

    private fun handleLaunchShortcut(intent: Intent?) {
        runCatching {
            val launchMode = intent?.getStringExtra(CompassViewModel.EXTRA_LAUNCH_MODE)
                ?: intent?.getStringExtra(LEGACY_EXTRA_LAUNCH_MODE)
            viewModel.applyShortcutLaunchMode(launchMode)
            val route = intent?.getStringExtra(EXTRA_LAUNCH_ROUTE)
            if (!route.isNullOrBlank()) {
                _pendingDeepLinkRoute.value = route
            }
        }.onFailure { err ->
            AppErrorReporter.recordError("ShortcutIntent", err)
        }
    }

    companion object {
        const val EXTRA_LAUNCH_ROUTE = "com.compass.app.EXTRA_LAUNCH_ROUTE"
        private const val LEGACY_EXTRA_LAUNCH_MODE = "com.example.EXTRA_LAUNCH_MODE"
    }
}
