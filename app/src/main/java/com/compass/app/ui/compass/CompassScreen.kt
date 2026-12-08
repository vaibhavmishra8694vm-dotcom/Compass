package com.compass.app.ui.compass

import android.os.Build
import android.os.SystemClock
import android.view.WindowManager
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FabPosition
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.compass.app.R
import com.compass.app.data.AppSettings
import com.compass.app.data.BacktrackLoadState
import com.compass.app.data.BacktrackPath
import com.compass.app.data.NorthMode
import com.compass.app.data.SpeedUnit
import com.compass.app.data.Waypoint
import com.compass.app.data.WaypointsLoadState
import com.compass.app.location.BacktrackRecordingSnapshot
import com.compass.app.location.BacktrackService
import com.compass.app.location.LocationStatus
import com.compass.app.location.StoppedBacktrackSession
import com.compass.app.location.rememberLocationState
import com.compass.app.sensors.SensorAccuracy
import com.compass.app.ui.ar.ArCompassScreen
import com.compass.app.ui.backtrack.BacktrackGuideSessionState
import com.compass.app.ui.backtrack.BacktrackPendingSaveFullPrompt
import com.compass.app.ui.common.LocationShareActions
import com.compass.app.ui.common.canAuthenticateAppLock
import com.compass.app.ui.common.promptBiometricUnlock
import com.compass.app.ui.places.PlacesScreen
import com.compass.app.ui.theme.DarkBackground
import com.compass.app.ui.theme.DarkBackgroundGlow
import com.compass.app.ui.theme.LightBackground
import com.compass.app.ui.theme.LightBackgroundGlow
import com.compass.app.utils.AppErrorReporter
import com.compass.app.utils.BacktrackRecorder
import com.compass.app.utils.BacktrackReturnMode
import com.compass.app.utils.Formatters
import com.compass.app.utils.LocalPermissionRevision
import com.compass.app.utils.PermissionManager
import com.compass.app.utils.TripState
import com.compass.app.utils.findActivity
import com.compass.app.utils.findFragmentActivity
import kotlinx.coroutines.launch

/**
 * Main Material 3 Compass screen hosting the top bar, adaptive FAB, 5-item bottom navigation bar,
 * active tab content (Compass, Places, Level, AR), and all contextual sheets/dialogs.
 */
@Composable
fun CompassScreen(
    selectedTab: CompassTab,
    isDarkTheme: Boolean,
    settings: AppSettings,
    isQiblaEnabled: Boolean,
    isSunMoonEnabled: Boolean,
    declinationDegrees: Float?,
    waypointsState: WaypointsLoadState,
    selectedTargetId: String?,
    targetWaypoint: Waypoint?,
    lockedBearingDegrees: Float?,
    showCalibrationPrompt: Boolean,
    calibratedConfirmationCount: Int,
    onSelectTab: (CompassTab) -> Unit,
    onSetNorthMode: (NorthMode) -> Unit,
    onToggleQibla: () -> Unit,
    onToggleSunMoon: () -> Unit,
    onToggleBearingLock: (Float?) -> Unit,
    onClearBearingLock: () -> Unit,
    onAddWaypoint: (name: String, latitude: Double, longitude: Double, altitude: Double?, note: String) -> Unit,
    onRenameWaypoint: (id: String, newName: String) -> Unit,
    onDeleteWaypoint: (id: String) -> Unit,
    onSelectTargetWaypoint: (id: String?) -> Unit,
    onResetSavedPlaces: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenCalibrationManually: (SensorAccuracy?) -> Unit,
    onDismissCalibration: (Long) -> Unit,
    onSensorAccuracyObserved: (SensorAccuracy, Long) -> Unit,
    onLocationStatusChanged: (LocationStatus) -> Unit,
    onHeadingObserved: (Float) -> Unit,
    modifier: Modifier = Modifier,
    isVastuEnabled: Boolean = false,
    markedPlotDirection: PlotDirectionMark? = null,
    tripState: TripState = TripState(),
    onToggleVastu: () -> Unit = {},
    onMarkPlotDirection: (Float?) -> Unit = {},
    onClearPlotDirection: () -> Unit = {},
    onStartTrip: () -> Unit = {},
    onPauseTrip: () -> Unit = {},
    onResetTrip: () -> Unit = {},
    onTripTick: (Long) -> Unit = {},
    onSelectSpeedUnit: (SpeedUnit) -> Unit = {},
    onSetKeepScreenOnDuringTrip: (Boolean) -> Unit = {},
    onDismissShareLocationNoticeForever: () -> Unit = {},
    isPlacesLocked: Boolean = false,
    isShareLocked: Boolean = false,
    onPromptActiveChanged: (Boolean) -> Unit = {},
    onUnlocked: () -> Unit = {},
    onSensitiveSurfaceChanged: (isPlacesTab: Boolean, isShareOrQuickAddOpen: Boolean) -> Unit = { _, _ -> },
    backtrackPathsState: BacktrackLoadState = BacktrackLoadState.Ready(emptyList()),
    backtrackRecordingSnapshot: BacktrackRecordingSnapshot = BacktrackRecordingSnapshot(),
    stoppedBacktrackSession: StoppedBacktrackSession? = null,
    backtrackGuideState: BacktrackGuideSessionState? = null,
    backtrackSaveFullPrompt: BacktrackPendingSaveFullPrompt? = null,
    onMarkBacktrackWarningShown: () -> Unit = {},
    onSetShowBacktrackCard: (Boolean) -> Unit = {},
    onStartBacktrackGuideFromPath: (BacktrackPath) -> Unit = {},
    onStartBacktrackGuideFromUnkept: (String) -> Unit = {},
    onSetBacktrackReturnMode: (BacktrackReturnMode) -> Unit = {},
    onStopBacktrackGuide: () -> Unit = {},
    onSaveUnkeptBacktrackPath: (String) -> Unit = {},
    onConfirmReplaceOldestBacktrackPath: () -> Unit = {},
    onDismissBacktrackSaveFullPrompt: () -> Unit = {},
    onDiscardUnkeptBacktrackSession: () -> Unit = {},
    onDismissBacktrackStopReason: () -> Unit = {},
    onDeleteBacktrackPath: (String) -> Unit = {},
    onDeleteAllBacktrackPaths: () -> Unit = {},
    onOpenMetalDetector: () -> Unit = {},
    onOpenVibrationMeter: () -> Unit = {},
    onOpenSkyMap: () -> Unit = {},
    onOpenPlanner: () -> Unit = {},
    onOpenPanchang: () -> Unit = {},
    onOpenNamaz: () -> Unit = {},
    onOpenBirthdaySky: () -> Unit = {},
    onSaveLevelCalibration: (Float, Float) -> Unit = { _, _ -> },
    onClearLevelCalibration: () -> Unit = {},
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val view = LocalView.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val localPermissionRevision = LocalPermissionRevision.current
    val coroutineScope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    val calibratedMessage = stringResource(R.string.calibrated_confirmation)
    val locationWaitingMessage = stringResource(R.string.places_waiting_gps_hint)
    val copiedMessage = stringResource(R.string.coordinates_copied_snackbar)
    val fullTextCopiedMessage = stringResource(R.string.full_share_text_copied_snackbar)
    val mapsUnavailableMessage = stringResource(R.string.share_open_maps_unavailable)
    val clipboardCoordinatesLabel = stringResource(R.string.clipboard_coordinates_label)
    val shareChooserTitle = stringResource(R.string.share_location_chooser_title)
    val authConfirmTitle = stringResource(R.string.app_lock_confirm_identity_title)
    val authShareSubtitle = stringResource(R.string.app_lock_confirm_share_subtitle)
    val authDeleteBacktrackSubtitle = stringResource(R.string.app_lock_confirm_delete_backtrack_subtitle)
    val authUnlockPathsSubtitle = stringResource(R.string.backtrack_saved_paths_locked_subtitle)
    val authUnavailableMessage = stringResource(R.string.app_lock_error_unavailable)
    val backtrackServiceUnavailableMessage = stringResource(R.string.backtrack_stop_reason_unavailable)
    val backtrackDefaultGuideLabel = stringResource(R.string.backtrack_preview_title)

    var latestAccuracy by remember { mutableStateOf<SensorAccuracy?>(null) }
    var latestObservedHeading by remember { mutableStateOf<Float?>(null) }
    var placesAddLocationTrigger by remember { mutableIntStateOf(0) }
    var pendingQuickSaveAfterFix by remember { mutableStateOf(false) }
    var quickCapturedLocation by remember { mutableStateOf<LocationStatus.Granted?>(null) }
    var showQuickAddWaypointSheet by remember { mutableStateOf(false) }
    var showShareLocationSheet by remember { mutableStateOf(false) }
    var pendingShareText by remember { mutableStateOf<String?>(null) }
    var showShareNoticeSheet by remember { mutableStateOf(false) }
    var showBacktrackNotificationRationale by remember { mutableStateOf(false) }
    var pendingBacktrackAfterWarning by remember { mutableStateOf<(() -> Unit)?>(null) }
    var pendingStartAfterLocation by remember { mutableStateOf(false) }
    var pendingStartAfterNotification by remember { mutableStateOf(false) }
    var previewTrailPayload by remember { mutableStateOf<BacktrackPreviewPayload?>(null) }
    var pathPendingDelete by remember { mutableStateOf<BacktrackPath?>(null) }
    var showDeleteAllBacktrackDialog by remember { mutableStateOf(false) }

    val locationController = rememberLocationState(
        isTripActive = tripState.isRunning || backtrackRecordingSnapshot.isRecording || backtrackGuideState != null,
        onLiveFix = { fix -> onLocationStatusChanged(fix) },
    )

    LaunchedEffect(
        selectedTab,
        showQuickAddWaypointSheet,
        showShareNoticeSheet,
        showShareLocationSheet,
        showBacktrackNotificationRationale,
        pendingBacktrackAfterWarning != null,
        previewTrailPayload != null,
        backtrackSaveFullPrompt != null,
        pathPendingDelete != null,
        showDeleteAllBacktrackDialog,
    ) {
        onSensitiveSurfaceChanged(
            selectedTab == CompassTab.PLACES,
            showQuickAddWaypointSheet ||
                showShareNoticeSheet ||
                showShareLocationSheet ||
                showBacktrackNotificationRationale ||
                pendingBacktrackAfterWarning != null ||
                previewTrailPayload != null ||
                backtrackSaveFullPrompt != null ||
                pathPendingDelete != null ||
                showDeleteAllBacktrackDialog,
        )
    }
    DisposableEffect(Unit) {
        onDispose { onSensitiveSurfaceChanged(false, false) }
    }

    fun authenticateWithPrompt(subtitle: String, onVerified: () -> Unit) {
        val fragmentActivity = context.findFragmentActivity()
        if (fragmentActivity != null && canAuthenticateAppLock(context)) {
            promptBiometricUnlock(
                activity = fragmentActivity,
                title = authConfirmTitle,
                subtitle = subtitle,
                unavailableMessage = authUnavailableMessage,
                onPromptActiveChanged = onPromptActiveChanged,
                onSuccess = {
                    onUnlocked()
                    onVerified()
                },
                onUnavailable = {
                    onUnlocked()
                    onVerified()
                },
                onError = { msg ->
                    coroutineScope.launch { snackbarHostState.showSnackbar(msg) }
                },
            )
        } else {
            onUnlocked()
            onVerified()
        }
    }

    fun requireUnlockedForShare(onUnlockedAction: () -> Unit) {
        if (isShareLocked) authenticateWithPrompt(authShareSubtitle, onUnlockedAction) else onUnlockedAction()
    }

    fun launchBacktrackServiceNow() {
        if (!BacktrackService.start(context)) {
            coroutineScope.launch {
                snackbarHostState.showSnackbar(backtrackServiceUnavailableMessage, duration = SnackbarDuration.Short)
            }
        }
    }

    fun continueStartAfterWarning() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            !PermissionManager.isNotificationPermissionGranted(context)
        ) {
            showBacktrackNotificationRationale = true
        } else {
            launchBacktrackServiceNow()
        }
    }

    fun onStartBacktrackRequested() {
        performInteractionHaptic(haptic, settings.hapticStrength)
        if (!PermissionManager.isAnyLocationGranted(context)) {
            pendingStartAfterLocation = true
            locationController.requestPermission()
            return
        }
        if (!settings.hasShownBacktrackWarning) {
            pendingBacktrackAfterWarning = { continueStartAfterWarning() }
        } else {
            continueStartAfterWarning()
        }
    }

    fun onGuideSavedPathRequested(path: BacktrackPath) {
        performInteractionHaptic(haptic, settings.hapticStrength)
        val launchGuide = {
            if (!PermissionManager.isAnyLocationGranted(context)) locationController.requestPermission()
            onStartBacktrackGuideFromPath(path)
        }
        if (!settings.hasShownBacktrackWarning) pendingBacktrackAfterWarning = launchGuide else launchGuide()
    }

    fun onGuideUnkeptRequested() {
        performInteractionHaptic(haptic, settings.hapticStrength)
        val launchGuide = {
            if (!PermissionManager.isAnyLocationGranted(context)) locationController.requestPermission()
            onStartBacktrackGuideFromUnkept(backtrackDefaultGuideLabel)
        }
        if (!settings.hasShownBacktrackWarning) pendingBacktrackAfterWarning = launchGuide else launchGuide()
    }

    LaunchedEffect(localPermissionRevision) {
        if (pendingStartAfterLocation && PermissionManager.isAnyLocationGranted(context)) {
            pendingStartAfterLocation = false
            if (!settings.hasShownBacktrackWarning) {
                pendingBacktrackAfterWarning = { continueStartAfterWarning() }
            } else {
                continueStartAfterWarning()
            }
        }
        if (pendingStartAfterNotification) {
            pendingStartAfterNotification = false
            launchBacktrackServiceNow()
        }
    }

    fun proceedWithPlainTextShare(shareText: String) {
        if (settings.showShareLocationNotice) {
            pendingShareText = shareText
            showShareNoticeSheet = true
        } else {
            LocationShareActions.sharePlainText(context, shareText, shareChooserTitle)
        }
    }

    fun openShareMyLocationSheet() {
        performInteractionHaptic(haptic, settings.hapticStrength)
        requireUnlockedForShare { showShareLocationSheet = true }
    }

    val grantedLocation = locationController.status as? LocationStatus.Granted

    LaunchedEffect(locationController.status) {
        onLocationStatusChanged(locationController.status)
        if (pendingQuickSaveAfterFix) {
            when (val status = locationController.status) {
                is LocationStatus.Granted -> {
                    pendingQuickSaveAfterFix = false
                    quickCapturedLocation = status
                    showQuickAddWaypointSheet = true
                }
                LocationStatus.Denied, LocationStatus.Unavailable -> pendingQuickSaveAfterFix = false
                else -> Unit
            }
        }
    }

    val shouldKeepScreenOn = settings.keepScreenOn || (settings.keepScreenOnDuringTrip && tripState.isRunning)
    DisposableEffect(shouldKeepScreenOn, view, lifecycleOwner) {
        val window = view.context.findActivity()?.window
        fun updateKeepScreenOn(isVisible: Boolean) {
            if (window == null) return
            runCatching {
                if (shouldKeepScreenOn && isVisible) {
                    window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                } else {
                    window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                }
            }.onFailure { err -> AppErrorReporter.recordError("CompassKeepScreenOn", err) }
        }
        updateKeepScreenOn(lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED))
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> updateKeepScreenOn(true)
                Lifecycle.Event.ON_PAUSE, Lifecycle.Event.ON_STOP -> updateKeepScreenOn(false)
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            runCatching { lifecycleOwner.lifecycle.removeObserver(observer) }
                .onFailure { err -> AppErrorReporter.recordError("CompassKeepScreenOnDispose", err) }
            runCatching { window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) }
                .onFailure { err -> AppErrorReporter.recordError("CompassKeepScreenOnClear", err) }
        }
    }

    LaunchedEffect(calibratedConfirmationCount) {
        if (calibratedConfirmationCount > 0) {
            snackbarHostState.showSnackbar(calibratedMessage, duration = SnackbarDuration.Short)
        }
    }

    val useDynamicColors = settings.dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    val ambientBrush = if (useDynamicColors) {
        Brush.verticalGradient(listOf(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.22f), MaterialTheme.colorScheme.background))
    } else {
        Brush.verticalGradient(if (isDarkTheme) listOf(DarkBackgroundGlow, DarkBackground) else listOf(LightBackgroundGlow, LightBackground))
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets.safeDrawing,
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        topBar = {
            CompassTopBar(
                needsCalibrationAttention = latestAccuracy == SensorAccuracy.LOW || latestAccuracy == SensorAccuracy.UNRELIABLE,
                onOpenCalibration = { onOpenCalibrationManually(latestAccuracy) },
                onOpenSettings = onOpenSettings,
            )
        },
        floatingActionButtonPosition = FabPosition.End,
        floatingActionButton = {
            CompassFloatingActionButton(
                selectedTab = selectedTab,
                isPlacesLocked = isPlacesLocked,
                isDarkTheme = isDarkTheme,
                onSaveCurrentPlace = {
                    performInteractionHaptic(haptic, settings.hapticStrength)
                    if (grantedLocation != null) {
                        quickCapturedLocation = grantedLocation
                        showQuickAddWaypointSheet = true
                    } else {
                        pendingQuickSaveAfterFix = true
                        locationController.requestPermission()
                    }
                },
                onAddPlaceOnPlacesTab = {
                    performInteractionHaptic(haptic, settings.hapticStrength)
                    placesAddLocationTrigger++
                },
                onCalibrateOnLevelTab = {
                    performInteractionHaptic(haptic, settings.hapticStrength)
                    onOpenCalibrationManually(latestAccuracy)
                },
            )
        },
        bottomBar = {
            CompassBottomNavBar(
                selectedTab = selectedTab,
                onSelectTab = onSelectTab,
                onOpenSkyMap = onOpenSkyMap,
            )
        },
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(ambientBrush)
                .padding(innerPadding),
        ) {
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 680.dp)
                    .align(Alignment.TopCenter),
            ) {
                val dialSize = minOf(maxWidth * 0.80f, 310.dp)

                when (selectedTab) {
                    CompassTab.COMPASS -> CompassTabContent(
                        dialSize = dialSize,
                        isDarkTheme = isDarkTheme,
                        settings = settings,
                        isQiblaEnabled = isQiblaEnabled,
                        isSunMoonEnabled = isSunMoonEnabled,
                        isVastuEnabled = isVastuEnabled,
                        markedPlotDirection = markedPlotDirection,
                        tripState = tripState,
                        declinationDegrees = declinationDegrees,
                        targetWaypoint = targetWaypoint,
                        lockedBearingDegrees = lockedBearingDegrees,
                        locationController = locationController,
                        onSetNorthMode = { selected ->
                            if (selected != settings.northMode) {
                                performInteractionHaptic(haptic, settings.hapticStrength)
                                onSetNorthMode(selected)
                            }
                        },
                        onToggleQibla = {
                            performInteractionHaptic(haptic, settings.hapticStrength)
                            onToggleQibla()
                        },
                        onToggleSunMoon = {
                            performInteractionHaptic(haptic, settings.hapticStrength)
                            onToggleSunMoon()
                        },
                        onToggleVastu = {
                            performInteractionHaptic(haptic, settings.hapticStrength)
                            onToggleVastu()
                        },
                        onMarkPlotDirection = { heading ->
                            performInteractionHaptic(haptic, settings.hapticStrength)
                            onMarkPlotDirection(heading)
                        },
                        onClearPlotDirection = onClearPlotDirection,
                        onStartTrip = {
                            performInteractionHaptic(haptic, settings.hapticStrength)
                            if (locationController.status is LocationStatus.Idle || locationController.status is LocationStatus.Denied) {
                                locationController.requestPermission()
                            }
                            onStartTrip()
                        },
                        onPauseTrip = {
                            performInteractionHaptic(haptic, settings.hapticStrength)
                            onPauseTrip()
                        },
                        onResetTrip = onResetTrip,
                        onTripTick = onTripTick,
                        onSelectSpeedUnit = { unit ->
                            if (unit != settings.speedUnit) {
                                performInteractionHaptic(haptic, settings.hapticStrength)
                                onSelectSpeedUnit(unit)
                            }
                        },
                        onSetKeepScreenOnDuringTrip = { enabled ->
                            performInteractionHaptic(haptic, settings.hapticStrength)
                            onSetKeepScreenOnDuringTrip(enabled)
                        },
                        onCopyCoordinates = { loc ->
                            val coordText = Formatters.buildShareCoordinatesOnly(loc.latitude, loc.longitude, settings.sharedCoordinatePrecision)
                            if (LocationShareActions.copyPlainText(context, clipboardCoordinatesLabel, coordText)) {
                                performInteractionHaptic(haptic, settings.hapticStrength)
                                coroutineScope.launch { snackbarHostState.showSnackbar(copiedMessage, duration = SnackbarDuration.Short) }
                            }
                        },
                        onShareLocation = { openShareMyLocationSheet() },
                        onOpenShareSheet = { openShareMyLocationSheet() },
                        onToggleBearingLock = { heading ->
                            performInteractionHaptic(haptic, settings.hapticStrength)
                            onToggleBearingLock(heading)
                        },
                        onClearBearingLock = onClearBearingLock,
                        onClearTargetWaypoint = { onSelectTargetWaypoint(null) },
                        onOpenSettings = onOpenSettings,
                        onOpenCalibration = { onOpenCalibrationManually(latestAccuracy) },
                        onAccuracyUpdated = { accuracy ->
                            latestAccuracy = accuracy
                            onSensorAccuracyObserved(accuracy, SystemClock.elapsedRealtime())
                        },
                        onHeadingObserved = { heading ->
                            latestObservedHeading = heading
                            onHeadingObserved(heading)
                        },
                        isPlacesLocked = isPlacesLocked,
                        backtrackPathsState = backtrackPathsState,
                        backtrackRecordingSnapshot = backtrackRecordingSnapshot,
                        stoppedBacktrackSession = stoppedBacktrackSession,
                        backtrackGuideState = backtrackGuideState,
                        onShowBacktrackCard = { onSetShowBacktrackCard(true) },
                        onStartBacktrackRecording = ::onStartBacktrackRequested,
                        onStopBacktrackRecording = {
                            performInteractionHaptic(haptic, settings.hapticStrength)
                            BacktrackService.stop(context)
                        },
                        onDismissBacktrackStopReason = onDismissBacktrackStopReason,
                        onSaveUnkeptBacktrackPath = onSaveUnkeptBacktrackPath,
                        onDiscardUnkeptBacktrackSession = onDiscardUnkeptBacktrackSession,
                        onGuideUnkeptBacktrackSession = ::onGuideUnkeptRequested,
                        onGuideSavedBacktrackPath = ::onGuideSavedPathRequested,
                        onPreviewSavedBacktrackPath = { path ->
                            previewTrailPayload = BacktrackPreviewPayload(
                                title = path.name,
                                points = path.points,
                                distanceMeters = path.distanceMeters,
                                durationMillis = path.durationMillis,
                                targetIndex = null,
                                hasArrived = false,
                                sourcePath = path,
                            )
                        },
                        onOpenActiveGuidePreview = { activeGuide ->
                            previewTrailPayload = BacktrackPreviewPayload(
                                title = activeGuide.name,
                                points = activeGuide.points,
                                distanceMeters = BacktrackRecorder.computePathDistance(activeGuide.points),
                                durationMillis = 0L,
                                targetIndex = activeGuide.guidance?.targetIndex ?: activeGuide.currentTargetIndex,
                                hasArrived = activeGuide.guidance?.hasArrived == true,
                                sourcePath = null,
                            )
                        },
                        onSetBacktrackReturnMode = onSetBacktrackReturnMode,
                        onStopBacktrackGuide = onStopBacktrackGuide,
                        onRequestDeleteBacktrackPath = { path -> pathPendingDelete = path },
                        onRequestDeleteAllBacktrackPaths = {
                            if (settings.appLockEnabled && canAuthenticateAppLock(context)) {
                                authenticateWithPrompt(authDeleteBacktrackSubtitle) { showDeleteAllBacktrackDialog = true }
                            } else {
                                showDeleteAllBacktrackDialog = true
                            }
                        },
                        onUnlockSavedPaths = { authenticateWithPrompt(authUnlockPathsSubtitle) {} },
                        onOpenMetalDetector = {
                            performInteractionHaptic(haptic, settings.hapticStrength)
                            onOpenMetalDetector()
                        },
                        onOpenVibrationMeter = {
                            performInteractionHaptic(haptic, settings.hapticStrength)
                            onOpenVibrationMeter()
                        },
                        onOpenPlanner = {
                            performInteractionHaptic(haptic, settings.hapticStrength)
                            onOpenPlanner()
                        },
                        onOpenPanchang = {
                            performInteractionHaptic(haptic, settings.hapticStrength)
                            onOpenPanchang()
                        },
                        onOpenNamaz = {
                            performInteractionHaptic(haptic, settings.hapticStrength)
                            onOpenNamaz()
                        },
                        onOpenBirthdaySky = {
                            performInteractionHaptic(haptic, settings.hapticStrength)
                            onOpenBirthdaySky()
                        },
                        savedPlaces = (waypointsState as? WaypointsLoadState.Ready)?.waypoints.orEmpty(),
                    )

                    CompassTab.PLACES -> PlacesScreen(
                        waypointsState = waypointsState,
                        selectedTargetId = selectedTargetId,
                        locationStatus = locationController.status,
                        distanceUnit = settings.distanceUnit,
                        altitudeUnit = settings.altitudeUnit,
                        coordinateFormat = settings.coordinateFormat,
                        isDarkTheme = isDarkTheme,
                        onRequestLocation = locationController.requestPermission,
                        onAddWaypoint = onAddWaypoint,
                        onRenameWaypoint = onRenameWaypoint,
                        onDeleteWaypoint = onDeleteWaypoint,
                        onSelectTarget = onSelectTargetWaypoint,
                        onResetSavedPlaces = onResetSavedPlaces,
                        addLocationTrigger = placesAddLocationTrigger,
                        privacyModeEnabled = settings.privacyModeEnabled,
                        sharedCoordinatePrecision = settings.sharedCoordinatePrecision,
                        isPlacesLocked = isPlacesLocked,
                        onPromptActiveChanged = onPromptActiveChanged,
                        onUnlocked = onUnlocked,
                        onShareWaypoint = { waypoint ->
                            performInteractionHaptic(haptic, settings.hapticStrength)
                            requireUnlockedForShare {
                                proceedWithPlainTextShare(
                                    Formatters.buildShareText(waypoint.latitude, waypoint.longitude, null, settings.sharedCoordinatePrecision, waypoint.name),
                                )
                            }
                        },
                        onCopyWaypointText = { text, isFullText ->
                            if (LocationShareActions.copyPlainText(context, clipboardCoordinatesLabel, text)) {
                                performInteractionHaptic(haptic, settings.hapticStrength)
                                coroutineScope.launch {
                                    snackbarHostState.showSnackbar(if (isFullText) fullTextCopiedMessage else copiedMessage, duration = SnackbarDuration.Short)
                                }
                            }
                        },
                        onOpenWaypointInMaps = { waypoint ->
                            LocationShareActions.openInMaps(
                                context = context,
                                latitude = waypoint.latitude,
                                longitude = waypoint.longitude,
                                precision = settings.sharedCoordinatePrecision,
                                label = waypoint.name,
                                onUnavailable = {
                                    coroutineScope.launch { snackbarHostState.showSnackbar(mapsUnavailableMessage, duration = SnackbarDuration.Short) }
                                },
                            )
                        },
                        onOpenPanchangAtWaypoint = { waypoint ->
                            val container = com.compass.app.AppContainer.getInstance(context.applicationContext)
                            container.locationRepository.setHomeLocation(
                                com.compass.app.core.location.ActiveLocation(
                                    latitude = waypoint.latitude,
                                    longitude = waypoint.longitude,
                                    altitudeMeters = waypoint.altitude,
                                    accuracyMeters = null,
                                    timestampMillis = container.timeProvider.realNowMillis(),
                                    source = com.compass.app.core.location.LocationSource.SAVED_PLACE,
                                    label = waypoint.name,
                                ),
                            )
                            onOpenPanchang()
                        },
                        onOpenSkyAtWaypoint = { waypoint ->
                            val container = com.compass.app.AppContainer.getInstance(context.applicationContext)
                            container.locationRepository.setHomeLocation(
                                com.compass.app.core.location.ActiveLocation(
                                    latitude = waypoint.latitude,
                                    longitude = waypoint.longitude,
                                    altitudeMeters = waypoint.altitude,
                                    accuracyMeters = null,
                                    timestampMillis = container.timeProvider.realNowMillis(),
                                    source = com.compass.app.core.location.LocationSource.SAVED_PLACE,
                                    label = waypoint.name,
                                ),
                            )
                            onOpenSkyMap()
                        },
                        onOpenPlannerAtWaypoint = { waypoint ->
                            val container = com.compass.app.AppContainer.getInstance(context.applicationContext)
                            container.locationRepository.setHomeLocation(
                                com.compass.app.core.location.ActiveLocation(
                                    latitude = waypoint.latitude,
                                    longitude = waypoint.longitude,
                                    altitudeMeters = waypoint.altitude,
                                    accuracyMeters = null,
                                    timestampMillis = container.timeProvider.realNowMillis(),
                                    source = com.compass.app.core.location.LocationSource.SAVED_PLACE,
                                    label = waypoint.name,
                                ),
                            )
                            onOpenPlanner()
                        },
                        onTravelCheckWaypoint = { waypoint ->
                            onSelectTargetWaypoint(waypoint.id)
                            onOpenPanchang()
                        },
                    )

                    CompassTab.LEVEL -> Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState())
                            .padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 96.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        BubbleLevelSection(
                            isDarkTheme = isDarkTheme,
                            dialSize = dialSize,
                            pitchOffsetDeg = settings.levelPitchOffsetDeg,
                            rollOffsetDeg = settings.levelRollOffsetDeg,
                            isCalibrated = settings.isLevelCalibrated,
                            onSaveCalibration = onSaveLevelCalibration,
                            onClearCalibration = onClearLevelCalibration,
                        )
                    }

                    CompassTab.AR -> ArCompassScreen(
                        isDarkTheme = isDarkTheme,
                        settings = settings,
                        isQiblaEnabled = isQiblaEnabled,
                        isSunMoonEnabled = isSunMoonEnabled,
                        declinationDegrees = declinationDegrees,
                        targetWaypoint = targetWaypoint,
                        lockedBearingDegrees = lockedBearingDegrees,
                        locationStatus = locationController.status,
                        backtrackGuideState = backtrackGuideState,
                        onRequestLocation = locationController.requestPermission,
                        onToggleQibla = {
                            performInteractionHaptic(haptic, settings.hapticStrength)
                            onToggleQibla()
                        },
                        onToggleSunMoon = {
                            performInteractionHaptic(haptic, settings.hapticStrength)
                            onToggleSunMoon()
                        },
                        onAccuracyUpdated = { accuracy ->
                            latestAccuracy = accuracy
                            onSensorAccuracyObserved(accuracy, SystemClock.elapsedRealtime())
                        },
                        onHeadingObserved = { heading ->
                            latestObservedHeading = heading
                            onHeadingObserved(heading)
                        },
                    )
                }
            }
        }
    }

    LaunchedEffect(pendingQuickSaveAfterFix) {
        if (pendingQuickSaveAfterFix && grantedLocation == null) {
            snackbarHostState.showSnackbar(locationWaitingMessage, duration = SnackbarDuration.Short)
        }
    }

    CompassDialogsHost(
        settings = settings,
        isDarkTheme = isDarkTheme,
        locationStatus = locationController.status,
        grantedLocation = grantedLocation,
        latestAccuracy = latestAccuracy,
        latestObservedHeading = latestObservedHeading,
        quickSaveLocation = quickCapturedLocation,
        showQuickAddWaypointSheet = showQuickAddWaypointSheet,
        showCalibrationPrompt = showCalibrationPrompt,
        showShareLocationSheet = showShareLocationSheet,
        showShareNoticeSheet = showShareNoticeSheet,
        pendingShareText = pendingShareText,
        showBacktrackNotificationRationale = showBacktrackNotificationRationale,
        pendingBacktrackAfterWarning = pendingBacktrackAfterWarning,
        previewTrailPayload = previewTrailPayload,
        backtrackSaveFullPrompt = backtrackSaveFullPrompt,
        pathPendingDelete = pathPendingDelete,
        showDeleteAllBacktrackDialog = showDeleteAllBacktrackDialog,
        haptic = haptic,
        snackbarHostState = snackbarHostState,
        coroutineScope = coroutineScope,
        onDismissQuickAdd = { showQuickAddWaypointSheet = false },
        onAddWaypoint = onAddWaypoint,
        onSelectPlacesTab = { onSelectTab(CompassTab.PLACES) },
        onDismissCalibration = onDismissCalibration,
        onRequestLocation = locationController.requestPermission,
        onDismissShareSheet = { showShareLocationSheet = false },
        onProceedWithPlainTextShare = ::proceedWithPlainTextShare,
        onDismissShareNotice = {
            showShareNoticeSheet = false
            pendingShareText = null
        },
        onDismissShareLocationNoticeForever = onDismissShareLocationNoticeForever,
        onDismissBacktrackNotificationRationale = { showBacktrackNotificationRationale = false },
        onPendingStartAfterNotification = { pendingStartAfterNotification = true },
        onLaunchBacktrackServiceNow = ::launchBacktrackServiceNow,
        onDismissBacktrackWarning = { pendingBacktrackAfterWarning = null },
        onMarkBacktrackWarningShown = onMarkBacktrackWarningShown,
        onDismissPreviewTrail = { previewTrailPayload = null },
        onGuideSavedPathRequested = ::onGuideSavedPathRequested,
        onConfirmReplaceOldestBacktrackPath = onConfirmReplaceOldestBacktrackPath,
        onDismissBacktrackSaveFullPrompt = onDismissBacktrackSaveFullPrompt,
        onDeleteBacktrackPath = onDeleteBacktrackPath,
        onDismissDeletePath = { pathPendingDelete = null },
        onDeleteAllBacktrackPaths = onDeleteAllBacktrackPaths,
        onDismissDeleteAllBacktrack = { showDeleteAllBacktrackDialog = false },
    )
}
