package com.example.ui

import android.os.Build
import android.os.SystemClock
import android.view.WindowManager
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Adjust
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.HomeWork
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Mosque
import androidx.compose.material.icons.filled.NightsStay
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material.icons.outlined.AddLocationAlt
import androidx.compose.material.icons.outlined.Adjust
import androidx.compose.material.icons.outlined.CameraAlt
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.ExploreOff
import androidx.compose.material.icons.outlined.Gesture
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.HomeWork
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Mosque
import androidx.compose.material.icons.outlined.NightsStay
import androidx.compose.material.icons.outlined.Place
import androidx.compose.material.icons.outlined.Radar
import androidx.compose.material.icons.outlined.Route
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.WbSunny
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FabPosition
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.minimumInteractiveComponentSize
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.example.R
import com.example.data.AppSettings
import com.example.data.BacktrackLoadState
import com.example.data.BacktrackPath
import com.example.data.HapticStrength
import com.example.data.NorthMode
import com.example.data.SpeedUnit
import com.example.data.Waypoint
import com.example.data.WaypointsLoadState
import com.example.location.BacktrackRecordingSnapshot
import com.example.location.BacktrackService
import com.example.location.BacktrackSessionManager
import com.example.location.LocationController
import com.example.location.LocationStatus
import com.example.location.StoppedBacktrackSession
import com.example.location.rememberLocationState
import com.example.sensors.CompassSensorStatus
import com.example.sensors.PhonePosture
import com.example.sensors.SensorAccuracy
import com.example.sensors.rememberCompassHeading
import com.example.sensors.resolveEffectivePosture
import com.example.sensors.roundedDegrees
import com.example.ui.components.BacktrackCard
import com.example.ui.components.BacktrackGpsWarningDialog
import com.example.ui.components.BacktrackGuideCard
import com.example.ui.components.BacktrackNotificationRationaleSheet
import com.example.ui.components.BacktrackStorageFullSheet
import com.example.ui.components.BacktrackTrailPreviewSheet
import com.example.ui.components.BearingDeviationCard
import com.example.ui.components.BubbleLevelSection
import com.example.ui.components.CalibrationBottomSheet
import com.example.ui.components.CompassDial
import com.example.ui.components.CompassTape
import com.example.ui.components.DeclinationModeCard
import com.example.ui.components.DestructiveConfirmationDialog
import com.example.ui.components.GpsInfoCard
import com.example.ui.components.LocationShareActions
import com.example.ui.components.MagneticInterferenceBanner
import com.example.ui.components.QiblaInfoCard
import com.example.ui.components.SensorStatusCard
import com.example.ui.components.ShareLocationBottomSheet
import com.example.ui.components.ShareLocationNoticeBottomSheet
import com.example.ui.components.SunMoonInfoCard
import com.example.ui.components.TargetWaypointCard
import com.example.ui.components.TripInfoCard
import com.example.ui.components.VastuInfoCard
import com.example.ui.components.canAuthenticateAppLock
import com.example.ui.components.promptBiometricUnlock
import com.example.ui.theme.DarkBackground
import com.example.ui.theme.DarkBackgroundGlow
import com.example.ui.theme.LightBackground
import com.example.ui.theme.LightBackgroundGlow
import com.example.ui.theme.qiblaAccentColor
import com.example.ui.theme.semanticGoodColors
import com.example.utils.AppErrorReporter
import com.example.utils.BacktrackGuide
import com.example.utils.BacktrackPoint
import com.example.utils.BacktrackReturnMode
import com.example.utils.CelestialPosition
import com.example.utils.DirectionUtils
import com.example.utils.Formatters
import com.example.utils.GeoUtils
import com.example.utils.GoldenBlueHourTimes
import com.example.utils.LocalPermissionRevision
import com.example.utils.MoonPhaseInfo
import com.example.utils.PermissionManager
import com.example.utils.QiblaUtils
import com.example.utils.SunMoonUtils
import com.example.utils.SunRiseSetAzimuths
import com.example.utils.SunTimes
import com.example.utils.TripState
import com.example.utils.VastuUtils
import com.example.utils.VastuZone
import com.example.utils.findActivity
import com.example.utils.findFragmentActivity
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private data class BacktrackPreviewPayload(
    val title: String,
    val points: List<BacktrackPoint>,
    val distanceMeters: Double,
    val durationMillis: Long,
    val targetIndex: Int?,
    val hasArrived: Boolean,
    val sourcePath: BacktrackPath?,
)

private data class SunMoonSnapshot(
    val sunPosition: CelestialPosition,
    val moonPosition: CelestialPosition,
    val sunTimes: SunTimes,
    val moonPhase: MoonPhaseInfo,
    val goldenBlueHours: GoldenBlueHourTimes,
    val riseSetAzimuths: SunRiseSetAzimuths,
)

/**
 * Main Material 3 Compass screen featuring:
 * - Clean top bar with Compass title, Calibrate button, and Settings icon
 * - 4-column quick-action icon grid with adaptive squircle icon containers
 * - Prominent pill-shaped primary action button (ExtendedFAB) at bottom right
 * - Elevated borderless cards with generous whitespace + 4-tab NavigationBar
 */
@OptIn(ExperimentalMaterial3Api::class)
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
    val backtrackAllDeletedMessage = stringResource(R.string.settings_delete_all_backtrack_done)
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
        onDispose {
            onSensitiveSurfaceChanged(false, false)
        }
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
                    coroutineScope.launch {
                        snackbarHostState.showSnackbar(msg)
                    }
                },
            )
        } else {
            onUnlocked()
            onVerified()
        }
    }

    fun requireUnlockedForShare(onUnlockedAction: () -> Unit) {
        if (isShareLocked) {
            authenticateWithPrompt(authShareSubtitle, onUnlockedAction)
        } else {
            onUnlockedAction()
        }
    }

    fun launchBacktrackServiceNow() {
        val started = BacktrackService.start(context)
        if (!started) {
            coroutineScope.launch {
                snackbarHostState.showSnackbar(
                    message = backtrackServiceUnavailableMessage,
                    duration = SnackbarDuration.Short,
                )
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
            if (!PermissionManager.isAnyLocationGranted(context)) {
                locationController.requestPermission()
            }
            onStartBacktrackGuideFromPath(path)
        }
        if (!settings.hasShownBacktrackWarning) {
            pendingBacktrackAfterWarning = launchGuide
        } else {
            launchGuide()
        }
    }

    fun onGuideUnkeptRequested() {
        performInteractionHaptic(haptic, settings.hapticStrength)
        val launchGuide = {
            if (!PermissionManager.isAnyLocationGranted(context)) {
                locationController.requestPermission()
            }
            onStartBacktrackGuideFromUnkept(backtrackDefaultGuideLabel)
        }
        if (!settings.hasShownBacktrackWarning) {
            pendingBacktrackAfterWarning = launchGuide
        } else {
            launchGuide()
        }
    }

    LaunchedEffect(localPermissionRevision) {
        if (pendingStartAfterLocation) {
            if (PermissionManager.isAnyLocationGranted(context)) {
                pendingStartAfterLocation = false
                if (!settings.hasShownBacktrackWarning) {
                    pendingBacktrackAfterWarning = { continueStartAfterWarning() }
                } else {
                    continueStartAfterWarning()
                }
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
            LocationShareActions.sharePlainText(
                context = context,
                text = shareText,
                chooserTitle = shareChooserTitle,
            )
        }
    }

    fun openShareMyLocationSheet() {
        performInteractionHaptic(haptic, settings.hapticStrength)
        requireUnlockedForShare {
            showShareLocationSheet = true
        }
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
                LocationStatus.Denied, LocationStatus.Unavailable -> {
                    pendingQuickSaveAfterFix = false
                }
                else -> Unit
            }
        }
    }

    // Apply FLAG_KEEP_SCREEN_ON strictly while the Compass screen is visible & resumed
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
            }
        }

        val initiallyResumed = lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)
        updateKeepScreenOn(initiallyResumed)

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
            runCatching { window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) }
        }
    }

    LaunchedEffect(calibratedConfirmationCount) {
        if (calibratedConfirmationCount > 0) {
            snackbarHostState.showSnackbar(
                message = calibratedMessage,
                duration = SnackbarDuration.Short,
            )
        }
    }

    val useDynamicColors = settings.dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    val ambientBrush = if (useDynamicColors) {
        Brush.verticalGradient(
            colors = listOf(
                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.22f),
                MaterialTheme.colorScheme.background,
            ),
        )
    } else {
        Brush.verticalGradient(
            colors = if (isDarkTheme) {
                listOf(DarkBackgroundGlow, DarkBackground)
            } else {
                listOf(LightBackgroundGlow, LightBackground)
            },
        )
    }

    val needsCalibrationAttention =
        latestAccuracy == SensorAccuracy.LOW || latestAccuracy == SensorAccuracy.UNRELIABLE

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets.safeDrawing,
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = stringResource(R.string.compass_title),
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                actions = {
                    TextButton(
                        onClick = { onOpenCalibrationManually(latestAccuracy) },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("calibrate_button"),
                    ) {
                        Box(contentAlignment = Alignment.TopEnd) {
                            Icon(
                                imageVector = Icons.Outlined.Gesture,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            if (needsCalibrationAttention) {
                                Box(
                                    modifier = Modifier
                                        .size(7.dp)
                                        .clip(CircleShape)
                                        .background(MaterialTheme.colorScheme.error),
                                )
                            }
                        }
                        Spacer(modifier = Modifier.size(6.dp))
                        Text(
                            text = stringResource(R.string.calibrate_button_label),
                            fontWeight = FontWeight.Medium,
                        )
                    }
                    IconButton(
                        onClick = onOpenSettings,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("settings_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Settings,
                            contentDescription = stringResource(R.string.settings_content_description),
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = Color.Transparent,
                    titleContentColor = MaterialTheme.colorScheme.onBackground,
                    actionIconContentColor = MaterialTheme.colorScheme.onBackground,
                ),
            )
        },
        floatingActionButtonPosition = FabPosition.End,
        floatingActionButton = {
            val showFab = selectedTab != CompassTab.AR &&
                !(selectedTab == CompassTab.PLACES && isPlacesLocked)
            if (showFab) {
                val fabIcon: ImageVector
                val fabLabel: String
                val fabTestTag: String
                val onFabClick: () -> Unit

                when (selectedTab) {
                    CompassTab.COMPASS -> {
                        fabIcon = Icons.Outlined.AddLocationAlt
                        fabLabel = stringResource(R.string.fab_save_place)
                        fabTestTag = "compass_save_place_fab"
                        onFabClick = {
                            performInteractionHaptic(haptic, settings.hapticStrength)
                            if (grantedLocation != null) {
                                quickCapturedLocation = grantedLocation
                                showQuickAddWaypointSheet = true
                            } else {
                                pendingQuickSaveAfterFix = true
                                locationController.requestPermission()
                            }
                        }
                    }

                    CompassTab.PLACES -> {
                        fabIcon = Icons.Outlined.AddLocationAlt
                        fabLabel = stringResource(R.string.fab_add_location)
                        fabTestTag = "add_current_location_button"
                        onFabClick = {
                            performInteractionHaptic(haptic, settings.hapticStrength)
                            placesAddLocationTrigger++
                        }
                    }

                    CompassTab.LEVEL -> {
                        fabIcon = Icons.Outlined.Gesture
                        fabLabel = stringResource(R.string.fab_calibrate)
                        fabTestTag = "level_calibrate_fab"
                        onFabClick = {
                            performInteractionHaptic(haptic, settings.hapticStrength)
                            onOpenCalibrationManually(latestAccuracy)
                        }
                    }

                    CompassTab.AR -> {
                        fabIcon = Icons.Outlined.AddLocationAlt
                        fabLabel = ""
                        fabTestTag = ""
                        onFabClick = {}
                    }
                }

                ExtendedFloatingActionButton(
                    onClick = onFabClick,
                    icon = {
                        Icon(
                            imageVector = fabIcon,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp),
                        )
                    },
                    text = {
                        Text(
                            text = fabLabel,
                            style = MaterialTheme.typography.labelLarge,
                        )
                    },
                    shape = CircleShape,
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    elevation = FloatingActionButtonDefaults.elevation(
                        defaultElevation = if (isDarkTheme) 2.dp else 4.dp,
                    ),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag(fabTestTag),
                )
            }
        },
        bottomBar = {
            val navItemColors = NavigationBarItemDefaults.colors(
                indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                selectedIconColor = MaterialTheme.colorScheme.primary,
                selectedTextColor = MaterialTheme.colorScheme.primary,
                unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            NavigationBar(
                containerColor = MaterialTheme.colorScheme.surface,
                tonalElevation = 0.dp,
            ) {
                NavigationBarItem(
                    selected = selectedTab == CompassTab.COMPASS,
                    onClick = { onSelectTab(CompassTab.COMPASS) },
                    colors = navItemColors,
                    icon = {
                        Icon(
                            imageVector = if (selectedTab == CompassTab.COMPASS) {
                                Icons.Filled.Explore
                            } else {
                                Icons.Outlined.Explore
                            },
                            contentDescription = null,
                        )
                    },
                    label = { Text(stringResource(R.string.tab_compass)) },
                    modifier = Modifier.testTag("nav_tab_compass"),
                )
                NavigationBarItem(
                    selected = selectedTab == CompassTab.PLACES,
                    onClick = { onSelectTab(CompassTab.PLACES) },
                    colors = navItemColors,
                    icon = {
                        Icon(
                            imageVector = if (selectedTab == CompassTab.PLACES) {
                                Icons.Filled.Place
                            } else {
                                Icons.Outlined.Place
                            },
                            contentDescription = null,
                        )
                    },
                    label = { Text(stringResource(R.string.tab_places)) },
                    modifier = Modifier.testTag("nav_tab_places"),
                )
                NavigationBarItem(
                    selected = selectedTab == CompassTab.LEVEL,
                    onClick = { onSelectTab(CompassTab.LEVEL) },
                    colors = navItemColors,
                    icon = {
                        Icon(
                            imageVector = if (selectedTab == CompassTab.LEVEL) {
                                Icons.Filled.Adjust
                            } else {
                                Icons.Outlined.Adjust
                            },
                            contentDescription = null,
                        )
                    },
                    label = { Text(stringResource(R.string.tab_level)) },
                    modifier = Modifier.testTag("nav_tab_level"),
                )
                NavigationBarItem(
                    selected = selectedTab == CompassTab.AR,
                    onClick = { onSelectTab(CompassTab.AR) },
                    colors = navItemColors,
                    icon = {
                        Icon(
                            imageVector = if (selectedTab == CompassTab.AR) {
                                Icons.Filled.CameraAlt
                            } else {
                                Icons.Outlined.CameraAlt
                            },
                            contentDescription = null,
                        )
                    },
                    label = { Text(stringResource(R.string.tab_ar)) },
                    modifier = Modifier.testTag("nav_tab_ar"),
                )
                NavigationBarItem(
                    selected = false,
                    onClick = { onOpenSkyMap() },
                    colors = navItemColors,
                    icon = {
                        Icon(
                            imageVector = Icons.Outlined.NightsStay,
                            contentDescription = null,
                        )
                    },
                    label = { Text(stringResource(R.string.tab_sky)) },
                    modifier = Modifier.testTag("nav_tab_sky"),
                )
            }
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

                // Each tab registers only the sensors it needs while composed and visible
                when (selectedTab) {
                    CompassTab.COMPASS -> {
                        CompassTabContent(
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
                                if (locationController.status is LocationStatus.Idle ||
                                    locationController.status is LocationStatus.Denied
                                ) {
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
                                val coordText = Formatters.buildShareCoordinatesOnly(
                                    latitude = loc.latitude,
                                    longitude = loc.longitude,
                                    precision = settings.sharedCoordinatePrecision,
                                )
                                if (LocationShareActions.copyPlainText(
                                        context = context,
                                        clipLabel = clipboardCoordinatesLabel,
                                        text = coordText,
                                    )
                                ) {
                                    performInteractionHaptic(haptic, settings.hapticStrength)
                                    coroutineScope.launch {
                                        snackbarHostState.showSnackbar(
                                            message = copiedMessage,
                                            duration = SnackbarDuration.Short,
                                        )
                                    }
                                }
                            },
                            onShareLocation = { _ -> openShareMyLocationSheet() },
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
                                    distanceMeters = com.example.utils.BacktrackRecorder.computePathDistance(activeGuide.points),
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
                                    authenticateWithPrompt(authDeleteBacktrackSubtitle) {
                                        showDeleteAllBacktrackDialog = true
                                    }
                                } else {
                                    showDeleteAllBacktrackDialog = true
                                }
                            },
                            onUnlockSavedPaths = {
                                authenticateWithPrompt(authUnlockPathsSubtitle) {}
                            },
                            onOpenMetalDetector = {
                                performInteractionHaptic(haptic, settings.hapticStrength)
                                onOpenMetalDetector()
                            },
                            onOpenVibrationMeter = {
                                performInteractionHaptic(haptic, settings.hapticStrength)
                                onOpenVibrationMeter()
                            },
                        )
                    }

                    CompassTab.PLACES -> {
                        PlacesScreen(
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
                                    val shareText = Formatters.buildShareText(
                                        latitude = waypoint.latitude,
                                        longitude = waypoint.longitude,
                                        accuracyMeters = null,
                                        precision = settings.sharedCoordinatePrecision,
                                        label = waypoint.name,
                                    )
                                    proceedWithPlainTextShare(shareText)
                                }
                            },
                            onCopyWaypointText = { text, isFullText ->
                                if (LocationShareActions.copyPlainText(
                                        context = context,
                                        clipLabel = clipboardCoordinatesLabel,
                                        text = text,
                                    )
                                ) {
                                    performInteractionHaptic(haptic, settings.hapticStrength)
                                    coroutineScope.launch {
                                        snackbarHostState.showSnackbar(
                                            message = if (isFullText) fullTextCopiedMessage else copiedMessage,
                                            duration = SnackbarDuration.Short,
                                        )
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
                                        coroutineScope.launch {
                                            snackbarHostState.showSnackbar(
                                                message = mapsUnavailableMessage,
                                                duration = SnackbarDuration.Short,
                                            )
                                        }
                                    },
                                )
                            },
                        )
                    }

                    CompassTab.LEVEL -> {
                        Column(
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
                            )
                        }
                    }

                    CompassTab.AR -> {
                        ArCompassScreen(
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
    }

    LaunchedEffect(pendingQuickSaveAfterFix) {
        if (pendingQuickSaveAfterFix && grantedLocation == null) {
            snackbarHostState.showSnackbar(
                message = locationWaitingMessage,
                duration = SnackbarDuration.Short,
            )
        }
    }

    val quickSaveLoc = quickCapturedLocation
    if (showQuickAddWaypointSheet && quickSaveLoc != null) {
        AddWaypointBottomSheet(
            location = quickSaveLoc,
            altitudeUnit = settings.altitudeUnit,
            coordinateFormat = settings.coordinateFormat,
            privacyModeEnabled = settings.privacyModeEnabled,
            onDismiss = { showQuickAddWaypointSheet = false },
            onSave = { name, note ->
                onAddWaypoint(
                    name,
                    quickSaveLoc.latitude,
                    quickSaveLoc.longitude,
                    quickSaveLoc.altitudeMeters,
                    note,
                )
                showQuickAddWaypointSheet = false
                onSelectTab(CompassTab.PLACES)
            },
        )
    }

    if (showCalibrationPrompt) {
        CalibrationBottomSheet(
            accuracy = latestAccuracy ?: SensorAccuracy.LOW,
            isDarkTheme = isDarkTheme,
            onDismiss = { onDismissCalibration(SystemClock.elapsedRealtime()) },
        )
    }

    if (showShareLocationSheet) {
        ShareLocationBottomSheet(
            locationStatus = locationController.status,
            coordinateFormat = settings.coordinateFormat,
            coordinatePrecision = settings.sharedCoordinatePrecision,
            isDarkTheme = isDarkTheme,
            privacyModeEnabled = settings.privacyModeEnabled,
            onRequestLocation = locationController.requestPermission,
            onShareText = { shareText ->
                showShareLocationSheet = false
                proceedWithPlainTextShare(shareText)
            },
            onCopyCoordinatesOnly = { coordText ->
                if (LocationShareActions.copyPlainText(
                        context = context,
                        clipLabel = clipboardCoordinatesLabel,
                        text = coordText,
                    )
                ) {
                    performInteractionHaptic(haptic, settings.hapticStrength)
                    coroutineScope.launch {
                        snackbarHostState.showSnackbar(
                            message = copiedMessage,
                            duration = SnackbarDuration.Short,
                        )
                    }
                }
                showShareLocationSheet = false
            },
            onCopyFullText = { fullText ->
                if (LocationShareActions.copyPlainText(
                        context = context,
                        clipLabel = clipboardCoordinatesLabel,
                        text = fullText,
                    )
                ) {
                    performInteractionHaptic(haptic, settings.hapticStrength)
                    coroutineScope.launch {
                        snackbarHostState.showSnackbar(
                            message = fullTextCopiedMessage,
                            duration = SnackbarDuration.Short,
                        )
                    }
                }
                showShareLocationSheet = false
            },
            onOpenInMaps = { lat, lon ->
                LocationShareActions.openInMaps(
                    context = context,
                    latitude = lat,
                    longitude = lon,
                    precision = settings.sharedCoordinatePrecision,
                    onUnavailable = {
                        coroutineScope.launch {
                            snackbarHostState.showSnackbar(
                                message = mapsUnavailableMessage,
                                duration = SnackbarDuration.Short,
                            )
                        }
                    },
                )
            },
            onDismiss = { showShareLocationSheet = false },
        )
    }

    if (showShareNoticeSheet && pendingShareText != null) {
        ShareLocationNoticeBottomSheet(
            onContinue = {
                val targetText = pendingShareText
                showShareNoticeSheet = false
                pendingShareText = null
                onDismissShareLocationNoticeForever()
                if (targetText != null) {
                    LocationShareActions.sharePlainText(
                        context = context,
                        text = targetText,
                        chooserTitle = shareChooserTitle,
                    )
                }
            },
            onCancel = {
                showShareNoticeSheet = false
                pendingShareText = null
            },
        )
    }

    if (showBacktrackNotificationRationale) {
        BacktrackNotificationRationaleSheet(
            onContinue = {
                showBacktrackNotificationRationale = false
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                    !PermissionManager.isNotificationPermissionGranted(context)
                ) {
                    val requested = PermissionManager.requestPermissionsSafely(
                        activity = context.findActivity(),
                        permissions = arrayOf(android.Manifest.permission.POST_NOTIFICATIONS),
                        requestCode = PermissionManager.REQUEST_CODE_NOTIFICATIONS,
                    )
                    if (requested) {
                        pendingStartAfterNotification = true
                    } else {
                        launchBacktrackServiceNow()
                    }
                } else {
                    launchBacktrackServiceNow()
                }
            },
            onDismiss = {
                showBacktrackNotificationRationale = false
            },
        )
    }

    val pendingWarningAction = pendingBacktrackAfterWarning
    if (pendingWarningAction != null) {
        BacktrackGpsWarningDialog(
            onConfirm = {
                pendingBacktrackAfterWarning = null
                onMarkBacktrackWarningShown()
                pendingWarningAction()
            },
            onDismiss = {
                pendingBacktrackAfterWarning = null
            },
        )
    }

    val previewData = previewTrailPayload
    if (previewData != null) {
        BacktrackTrailPreviewSheet(
            title = previewData.title,
            points = previewData.points,
            distanceMeters = previewData.distanceMeters,
            durationMillis = previewData.durationMillis,
            currentLatitude = grantedLocation?.latitude,
            currentLongitude = grantedLocation?.longitude,
            headingDegrees = latestObservedHeading,
            targetIndex = previewData.targetIndex,
            hasArrived = previewData.hasArrived,
            distanceUnit = settings.distanceUnit,
            isDarkTheme = isDarkTheme,
            onGuidePath = previewData.sourcePath?.let { path ->
                {
                    previewTrailPayload = null
                    onGuideSavedPathRequested(path)
                }
            },
            onDismiss = { previewTrailPayload = null },
        )
    }

    if (backtrackSaveFullPrompt != null) {
        BacktrackStorageFullSheet(
            prompt = backtrackSaveFullPrompt,
            onConfirmReplaceOldest = {
                performInteractionHaptic(haptic, settings.hapticStrength)
                onConfirmReplaceOldestBacktrackPath()
            },
            onDismiss = onDismissBacktrackSaveFullPrompt,
        )
    }

    val deleteCandidate = pathPendingDelete
    if (deleteCandidate != null) {
        DestructiveConfirmationDialog(
            title = stringResource(R.string.backtrack_delete_path_dialog_title),
            message = stringResource(R.string.backtrack_delete_path_dialog_message, deleteCandidate.name),
            confirmLabel = stringResource(R.string.waypoint_delete_button),
            confirmTag = "confirm_delete_backtrack_path_button",
            onConfirm = {
                performInteractionHaptic(haptic, settings.hapticStrength)
                onDeleteBacktrackPath(deleteCandidate.id)
                pathPendingDelete = null
            },
            onDismiss = { pathPendingDelete = null },
        )
    }

    if (showDeleteAllBacktrackDialog) {
        DestructiveConfirmationDialog(
            title = stringResource(R.string.backtrack_delete_all_dialog_title),
            message = stringResource(R.string.backtrack_delete_all_dialog_message),
            confirmLabel = stringResource(R.string.settings_delete_all_places_confirm),
            confirmTag = "confirm_delete_all_backtrack_button",
            onConfirm = {
                performInteractionHaptic(haptic, settings.hapticStrength)
                onDeleteAllBacktrackPaths()
                showDeleteAllBacktrackDialog = false
                coroutineScope.launch { snackbarHostState.showSnackbar(backtrackAllDeletedMessage) }
            },
            onDismiss = { showDeleteAllBacktrackDialog = false },
        )
    }
}

@Composable
private fun CompassTabContent(
    dialSize: Dp,
    isDarkTheme: Boolean,
    settings: AppSettings,
    isQiblaEnabled: Boolean,
    isSunMoonEnabled: Boolean,
    isVastuEnabled: Boolean,
    markedPlotDirection: PlotDirectionMark?,
    tripState: TripState,
    declinationDegrees: Float?,
    targetWaypoint: Waypoint?,
    lockedBearingDegrees: Float?,
    locationController: LocationController,
    onSetNorthMode: (NorthMode) -> Unit,
    onToggleQibla: () -> Unit,
    onToggleSunMoon: () -> Unit,
    onToggleVastu: () -> Unit,
    onMarkPlotDirection: (Float?) -> Unit,
    onClearPlotDirection: () -> Unit,
    onStartTrip: () -> Unit,
    onPauseTrip: () -> Unit,
    onResetTrip: () -> Unit,
    onTripTick: (Long) -> Unit,
    onSelectSpeedUnit: (SpeedUnit) -> Unit,
    onSetKeepScreenOnDuringTrip: (Boolean) -> Unit,
    onCopyCoordinates: (LocationStatus.Granted) -> Unit,
    onShareLocation: (LocationStatus.Granted) -> Unit,
    onOpenShareSheet: () -> Unit,
    onToggleBearingLock: (Float?) -> Unit,
    onClearBearingLock: () -> Unit,
    onClearTargetWaypoint: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenCalibration: () -> Unit,
    onAccuracyUpdated: (SensorAccuracy) -> Unit,
    onHeadingObserved: (Float) -> Unit,
    isPlacesLocked: Boolean = false,
    backtrackPathsState: BacktrackLoadState = BacktrackLoadState.Ready(emptyList()),
    backtrackRecordingSnapshot: BacktrackRecordingSnapshot = BacktrackRecordingSnapshot(),
    stoppedBacktrackSession: StoppedBacktrackSession? = null,
    backtrackGuideState: BacktrackGuideSessionState? = null,
    onShowBacktrackCard: () -> Unit = {},
    onStartBacktrackRecording: () -> Unit = {},
    onStopBacktrackRecording: () -> Unit = {},
    onDismissBacktrackStopReason: () -> Unit = {},
    onSaveUnkeptBacktrackPath: (String) -> Unit = {},
    onDiscardUnkeptBacktrackSession: () -> Unit = {},
    onGuideUnkeptBacktrackSession: () -> Unit = {},
    onGuideSavedBacktrackPath: (BacktrackPath) -> Unit = {},
    onPreviewSavedBacktrackPath: (BacktrackPath) -> Unit = {},
    onOpenActiveGuidePreview: (BacktrackGuideSessionState) -> Unit = {},
    onSetBacktrackReturnMode: (BacktrackReturnMode) -> Unit = {},
    onStopBacktrackGuide: () -> Unit = {},
    onRequestDeleteBacktrackPath: (BacktrackPath) -> Unit = {},
    onRequestDeleteAllBacktrackPaths: () -> Unit = {},
    onUnlockSavedPaths: () -> Unit = {},
    onOpenMetalDetector: () -> Unit = {},
    onOpenVibrationMeter: () -> Unit = {},
) {
    val headingState = rememberCompassHeading(
        smoothing = settings.headingSmoothing,
        verticalMode = settings.verticalMode,
        interferenceWarningEnabled = settings.magneticInterferenceWarningEnabled,
        interferenceSensitivity = settings.interferenceSensitivity,
    )
    val sensorStatus = headingState.sensorStatus
    val isUpright = resolveEffectivePosture(
        detectedPosture = headingState.detectedPosture,
        verticalMode = settings.verticalMode,
    ) == PhonePosture.UPRIGHT
    val lifecycleOwner = LocalLifecycleOwner.current
    val haptic = LocalHapticFeedback.current

    // Report accuracy transitions and keep checking after 3s in case onAccuracyChanged fires once
    val activeSensor = sensorStatus as? CompassSensorStatus.Active
    val currentAccuracy = activeSensor?.accuracy
    LaunchedEffect(currentAccuracy) {
        if (currentAccuracy != null) {
            onAccuracyUpdated(currentAccuracy)
            if (currentAccuracy == SensorAccuracy.LOW || currentAccuracy == SensorAccuracy.UNRELIABLE) {
                delay(CompassViewModel.LOW_ACCURACY_TRIGGER_MS)
                onAccuracyUpdated(currentAccuracy)
            }
        }
    }

    val isTrueNorthActive = settings.northMode == NorthMode.TRUE_NORTH && declinationDegrees != null
    val locationGranted = locationController.status as? LocationStatus.Granted

    // Periodically recompute Sun/Moon positions every 30s (lifecycle-aware) and when location changes
    var sunMoonSnapshot by remember { mutableStateOf<SunMoonSnapshot?>(null) }
    LaunchedEffect(isSunMoonEnabled, locationGranted?.latitude, locationGranted?.longitude, lifecycleOwner) {
        if (!isSunMoonEnabled || locationGranted == null) {
            sunMoonSnapshot = null
        } else {
            lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
                while (true) {
                    runCatching {
                        val now = System.currentTimeMillis()
                        sunMoonSnapshot = SunMoonSnapshot(
                            sunPosition = SunMoonUtils.sunPosition(locationGranted.latitude, locationGranted.longitude, now),
                            moonPosition = SunMoonUtils.moonPosition(locationGranted.latitude, locationGranted.longitude, now),
                            sunTimes = SunMoonUtils.sunTimes(locationGranted.latitude, locationGranted.longitude, now),
                            moonPhase = SunMoonUtils.moonPhase(now),
                            goldenBlueHours = SunMoonUtils.goldenAndBlueHours(
                                locationGranted.latitude,
                                locationGranted.longitude,
                                now,
                            ),
                            riseSetAzimuths = SunMoonUtils.sunRiseSetAzimuths(
                                locationGranted.latitude,
                                locationGranted.longitude,
                                now,
                            ),
                        )
                    }.onFailure { err ->
                        AppErrorReporter.recordError("SunMoon", err)
                    }
                    delay(30_000L)
                }
            }
        }
    }

    val qiblaBearingTrue = remember(locationGranted?.latitude, locationGranted?.longitude) {
        locationGranted?.let { QiblaUtils.qiblaBearing(it.latitude, it.longitude) }
    }
    val qiblaDistanceKm = remember(locationGranted?.latitude, locationGranted?.longitude) {
        locationGranted?.let { QiblaUtils.distanceToKaabaKm(it.latitude, it.longitude) }
    }

    val targetBearingTrue = remember(
        targetWaypoint?.id,
        targetWaypoint?.latitude,
        targetWaypoint?.longitude,
        locationGranted?.latitude,
        locationGranted?.longitude,
    ) {
        if (targetWaypoint != null && locationGranted != null) {
            GeoUtils.bearingTo(
                lat1 = locationGranted.latitude,
                lon1 = locationGranted.longitude,
                lat2 = targetWaypoint.latitude,
                lon2 = targetWaypoint.longitude,
            )
        } else {
            null
        }
    }
    val targetDistanceMeters = remember(
        targetWaypoint?.id,
        targetWaypoint?.latitude,
        targetWaypoint?.longitude,
        locationGranted?.latitude,
        locationGranted?.longitude,
    ) {
        if (targetWaypoint != null && locationGranted != null) {
            GeoUtils.distanceMeters(
                lat1 = locationGranted.latitude,
                lon1 = locationGranted.longitude,
                lat2 = targetWaypoint.latitude,
                lon2 = targetWaypoint.longitude,
            )
        } else {
            null
        }
    }

    val activeHeading = activeSensor?.let { active ->
        if (settings.northMode == NorthMode.TRUE_NORTH && declinationDegrees != null) {
            DirectionUtils.normalizeAngle(active.headingDegrees + declinationDegrees)
        } else {
            active.headingDegrees
        }
    }

    LaunchedEffect(activeHeading) {
        if (activeHeading != null) {
            onHeadingObserved(activeHeading)
        }
    }

    // Align True-North bearings (Qibla, Sun, Moon, Target) with the active dial reference
    fun toDialAzimuth(trueAzimuthDeg: Double): Float =
        if (isTrueNorthActive || declinationDegrees == null) {
            DirectionUtils.normalizeAngle(trueAzimuthDeg.toFloat())
        } else {
            DirectionUtils.normalizeAngle(trueAzimuthDeg.toFloat() - declinationDegrees)
        }

    val currentSunMoon = sunMoonSnapshot
    val qiblaBearingOnDial = if (isQiblaEnabled && settings.showQiblaMarker && qiblaBearingTrue != null) {
        toDialAzimuth(qiblaBearingTrue)
    } else {
        null
    }

    val targetBearingOnDial = if (targetWaypoint != null && targetBearingTrue != null) {
        toDialAzimuth(targetBearingTrue)
    } else {
        null
    }

    val sunAzimuthOnDial = if (isSunMoonEnabled && settings.showSunMoonMarkers && currentSunMoon != null) {
        toDialAzimuth(currentSunMoon.sunPosition.azimuthDegrees)
    } else {
        null
    }
    val moonAzimuthOnDial = if (isSunMoonEnabled && settings.showSunMoonMarkers && currentSunMoon != null) {
        toDialAzimuth(currentSunMoon.moonPosition.azimuthDegrees)
    } else {
        null
    }
    val sunriseAzimuthOnDial = if (isSunMoonEnabled && settings.showSunMoonMarkers) {
        currentSunMoon?.riseSetAzimuths?.sunriseAzimuthDegrees?.let { toDialAzimuth(it) }
    } else {
        null
    }
    val sunsetAzimuthOnDial = if (isSunMoonEnabled && settings.showSunMoonMarkers) {
        currentSunMoon?.riseSetAzimuths?.sunsetAzimuthDegrees?.let { toDialAzimuth(it) }
    } else {
        null
    }
    val solarNoonAzimuthOnDial = if (isSunMoonEnabled && settings.showSunMoonMarkers && currentSunMoon != null) {
        toDialAzimuth(currentSunMoon.riseSetAzimuths.solarNoonAzimuthDegrees)
    } else {
        null
    }

    val trueNorthHeading = activeSensor?.let { active ->
        if (declinationDegrees != null) {
            DirectionUtils.normalizeAngle(active.headingDegrees + declinationDegrees)
        } else {
            active.headingDegrees
        }
    }

    val isFacingQibla = if (isQiblaEnabled && qiblaBearingTrue != null && trueNorthHeading != null) {
        QiblaUtils.isFacingQibla(
            trueHeadingDegrees = trueNorthHeading,
            qiblaBearingDegrees = qiblaBearingTrue,
            toleranceDegrees = settings.qiblaToleranceDegrees.toFloat(),
        )
    } else {
        false
    }

    val isFacingTarget = if (targetWaypoint != null && targetBearingTrue != null && trueNorthHeading != null) {
        GeoUtils.isFacingBearing(trueNorthHeading, targetBearingTrue)
    } else {
        false
    }

    val backtrackGuidance = backtrackGuideState?.guidance
    val backtrackBearingTrue = backtrackGuidance?.takeIf { !it.hasArrived }?.bearingDegrees
    val backtrackBearingOnDial = backtrackBearingTrue?.let { toDialAzimuth(it) }
    val isFacingBacktrack = if (backtrackBearingTrue != null && trueNorthHeading != null) {
        BacktrackGuide.isFacingTarget(trueNorthHeading, backtrackBearingTrue)
    } else {
        false
    }

    val alignmentHapticType = when (settings.hapticStrength) {
        HapticStrength.OFF -> null
        HapticStrength.LIGHT -> HapticFeedbackType.TextHandleMove
        HapticStrength.STRONG -> HapticFeedbackType.LongPress
    }

    // Pulse haptics once when entering tolerance of Qibla, not repeatedly while aligned
    var wasFacingQibla by remember { mutableStateOf(false) }
    LaunchedEffect(isFacingQibla, isQiblaEnabled, settings.hapticStrength) {
        if (isQiblaEnabled && isFacingQibla && !wasFacingQibla && alignmentHapticType != null) {
            haptic.performHapticFeedback(alignmentHapticType)
        }
        wasFacingQibla = isQiblaEnabled && isFacingQibla
    }

    // Pulse haptics once when entering ±3° of the active Target waypoint
    var wasFacingTarget by remember(targetWaypoint?.id) { mutableStateOf(false) }
    LaunchedEffect(isFacingTarget, targetWaypoint?.id, settings.hapticStrength) {
        val hasTarget = targetWaypoint != null
        if (hasTarget && isFacingTarget && !wasFacingTarget && alignmentHapticType != null) {
            haptic.performHapticFeedback(alignmentHapticType)
        }
        wasFacingTarget = hasTarget && isFacingTarget
    }

    // Pulse haptics once when entering ±3° of the active Backtrack breadcrumb, and pulse distinctly when advancing
    var wasFacingBacktrack by remember(backtrackGuideState?.currentTargetIndex) { mutableStateOf(false) }
    LaunchedEffect(
        isFacingBacktrack,
        backtrackBearingTrue != null,
        settings.backtrackWaypointHapticsEnabled,
        settings.hapticStrength,
    ) {
        val hasBacktrack = backtrackBearingTrue != null
        if (hasBacktrack && isFacingBacktrack && !wasFacingBacktrack &&
            settings.backtrackWaypointHapticsEnabled && alignmentHapticType != null
        ) {
            haptic.performHapticFeedback(alignmentHapticType)
        }
        wasFacingBacktrack = hasBacktrack && isFacingBacktrack
    }
    val backtrackReachedCount = backtrackGuideState?.waypointReachedEventCount ?: 0
    val backtrackArrivedCount = backtrackGuideState?.arrivedEventCount ?: 0
    var lastBacktrackEventTotal by remember { mutableIntStateOf(backtrackReachedCount + backtrackArrivedCount) }
    LaunchedEffect(backtrackReachedCount, backtrackArrivedCount, settings.backtrackWaypointHapticsEnabled, settings.hapticStrength) {
        val total = backtrackReachedCount + backtrackArrivedCount
        if (total > lastBacktrackEventTotal &&
            settings.backtrackWaypointHapticsEnabled &&
            settings.hapticStrength != HapticStrength.OFF
        ) {
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        }
        lastBacktrackEventTotal = total
    }

    val targetColor = if (isFacingTarget) {
        semanticGoodColors(isDarkTheme).second
    } else {
        MaterialTheme.colorScheme.tertiary
    }
    val backtrackColor = if (isFacingBacktrack) {
        semanticGoodColors(isDarkTheme).second
    } else {
        Color(0xFFF59E0B)
    }

    val compassScrollState = rememberScrollState()
    val scrollScope = rememberCoroutineScope()
    var backtrackCardY by remember { mutableIntStateOf(0) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(compassScrollState)
            .padding(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 96.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        AnimatedVisibility(
            visible = settings.magneticInterferenceWarningEnabled &&
                activeSensor?.isMagneticInterference == true,
            enter = fadeIn(),
            exit = fadeOut(),
        ) {
            MagneticInterferenceBanner(
                isDarkTheme = isDarkTheme,
                modifier = Modifier.padding(bottom = 14.dp),
            )
        }

        when (sensorStatus) {
            is CompassSensorStatus.Active -> {
                val heading = activeHeading ?: sensorStatus.headingDegrees
                ActiveCompassSection(
                    headingDegrees = heading,
                    accuracy = sensorStatus.accuracy,
                    isTrueNorthActive = isTrueNorthActive,
                    isUpright = isUpright,
                    dialSize = dialSize,
                    qiblaBearingOnDialDegrees = qiblaBearingOnDial,
                    isFacingQibla = isFacingQibla,
                    qiblaMarkerColor = qiblaAccentColor(isDarkTheme = isDarkTheme, isAligned = isFacingQibla),
                    sunAzimuthOnDialDegrees = sunAzimuthOnDial,
                    isSunAboveHorizon = (sunMoonSnapshot?.sunPosition?.altitudeDegrees ?: 0.0) > 0.0,
                    moonAzimuthOnDialDegrees = moonAzimuthOnDial,
                    isMoonAboveHorizon = (sunMoonSnapshot?.moonPosition?.altitudeDegrees ?: 0.0) > 0.0,
                    targetBearingOnDialDegrees = targetBearingOnDial,
                    isFacingTarget = isFacingTarget,
                    targetMarkerColor = targetColor,
                    backtrackBearingOnDialDegrees = backtrackBearingOnDial,
                    isFacingBacktrack = isFacingBacktrack,
                    backtrackMarkerColor = backtrackColor,
                    lockedBearingDegrees = lockedBearingDegrees,
                    showVastuZones = isVastuEnabled,
                    activeVastuZone = if (isVastuEnabled) VastuUtils.zoneForHeading(heading) else null,
                    sunriseAzimuthOnDialDegrees = sunriseAzimuthOnDial,
                    sunsetAzimuthOnDialDegrees = sunsetAzimuthOnDial,
                    solarNoonAzimuthOnDialDegrees = solarNoonAzimuthOnDial,
                    onCalibrationTap = onOpenCalibration,
                )
            }

            CompassSensorStatus.WaitingForSensor -> {
                WaitingSensorSection(dialSize = dialSize, isUpright = isUpright)
            }

            CompassSensorStatus.NoSensor -> {
                SensorUnavailableCard(
                    title = stringResource(R.string.no_sensor_title),
                    subtitle = stringResource(R.string.no_sensor_subtitle),
                    isDarkTheme = isDarkTheme,
                    modifier = Modifier
                        .padding(vertical = 16.dp)
                        .testTag("no_sensor_state"),
                )
            }

            is CompassSensorStatus.Error -> {
                SensorUnavailableCard(
                    title = stringResource(R.string.sensor_error_title),
                    subtitle = sensorStatus.message,
                    isDarkTheme = isDarkTheme,
                    modifier = Modifier
                        .padding(vertical = 16.dp)
                        .testTag("sensor_error_state"),
                )
            }
        }

        Spacer(modifier = Modifier.height(20.dp))

        // Clean 4-column Quick Actions Grid
        QuickActionsGrid(
            northMode = settings.northMode,
            isQiblaEnabled = isQiblaEnabled,
            isSunMoonEnabled = isSunMoonEnabled,
            isVastuEnabled = isVastuEnabled,
            isBearingLocked = lockedBearingDegrees != null,
            canLockBearing = activeHeading != null,
            isBacktrackActive = backtrackRecordingSnapshot.isRecording || backtrackGuideState != null,
            isDarkTheme = isDarkTheme,
            onToggleNorthMode = {
                val nextMode = if (settings.northMode == NorthMode.TRUE_NORTH) {
                    NorthMode.MAGNETIC_NORTH
                } else {
                    NorthMode.TRUE_NORTH
                }
                onSetNorthMode(nextMode)
            },
            onToggleQibla = onToggleQibla,
            onToggleSunMoon = onToggleSunMoon,
            onShareMyLocation = onOpenShareSheet,
            onToggleVastu = onToggleVastu,
            onToggleBearingLock = { onToggleBearingLock(activeHeading) },
            onBacktrackTileClick = {
                performInteractionHaptic(haptic, settings.hapticStrength)
                if (!settings.showBacktrackCard) {
                    onShowBacktrackCard()
                }
                scrollScope.launch {
                    delay(40L)
                    compassScrollState.animateScrollTo(backtrackCardY.coerceAtLeast(0))
                }
            },
            onOpenMetalDetector = onOpenMetalDetector,
            onOpenVibrationMeter = onOpenVibrationMeter,
        )

        if (backtrackGuideState != null) {
            Spacer(modifier = Modifier.height(16.dp))
            BacktrackGuideCard(
                guideState = backtrackGuideState,
                locationStatus = locationController.status,
                headingDegrees = activeHeading,
                distanceUnit = settings.distanceUnit,
                isFacingTarget = isFacingBacktrack,
                isDarkTheme = isDarkTheme,
                onSelectReturnMode = onSetBacktrackReturnMode,
                onOpenPreviewSheet = { onOpenActiveGuidePreview(backtrackGuideState) },
                onStopGuide = onStopBacktrackGuide,
                onRequestLocation = locationController.requestPermission,
            )
        }

        if (lockedBearingDegrees != null) {
            Spacer(modifier = Modifier.height(16.dp))
            BearingDeviationCard(
                lockedBearingDegrees = lockedBearingDegrees,
                currentHeadingDegrees = activeHeading,
                isDarkTheme = isDarkTheme,
                onUnlock = onClearBearingLock,
            )
        }

        if (isVastuEnabled) {
            Spacer(modifier = Modifier.height(16.dp))
            VastuInfoCard(
                currentHeadingDegrees = activeHeading,
                markedPlotDirection = markedPlotDirection,
                isDarkTheme = isDarkTheme,
                onMarkPlotDirection = onMarkPlotDirection,
                onClearPlotDirection = onClearPlotDirection,
            )
        }

        if (targetWaypoint != null) {
            Spacer(modifier = Modifier.height(16.dp))
            TargetWaypointCard(
                waypoint = targetWaypoint,
                locationStatus = locationController.status,
                targetBearingTrueDegrees = targetBearingTrue,
                targetDistanceMeters = targetDistanceMeters,
                distanceUnit = settings.distanceUnit,
                isFacingTarget = isFacingTarget,
                isDarkTheme = isDarkTheme,
                onClearTarget = onClearTargetWaypoint,
                onRequestLocation = locationController.requestPermission,
            )
        }

        if (isQiblaEnabled) {
            Spacer(modifier = Modifier.height(16.dp))
            QiblaInfoCard(
                locationStatus = locationController.status,
                qiblaBearingDegrees = qiblaBearingTrue,
                qiblaDistanceKm = qiblaDistanceKm,
                distanceUnit = settings.distanceUnit,
                isFacingQibla = isFacingQibla,
                isDarkTheme = isDarkTheme,
                onRequestLocation = locationController.requestPermission,
            )
        }

        if (isSunMoonEnabled) {
            Spacer(modifier = Modifier.height(16.dp))
            SunMoonInfoCard(
                locationStatus = locationController.status,
                sunPosition = sunMoonSnapshot?.sunPosition,
                moonPosition = sunMoonSnapshot?.moonPosition,
                sunTimes = sunMoonSnapshot?.sunTimes,
                moonPhase = sunMoonSnapshot?.moonPhase,
                onRequestLocation = locationController.requestPermission,
                goldenBlueHours = sunMoonSnapshot?.goldenBlueHours,
                timeFormat = settings.timeFormat,
            )
        }

        if (settings.showSensorStatusCard) {
            Spacer(modifier = Modifier.height(16.dp))
            SensorStatusCard(
                compassAccuracy = activeSensor?.accuracy,
                isMagneticInterference = settings.magneticInterferenceWarningEnabled &&
                    activeSensor?.isMagneticInterference == true,
                fieldMagnitudeUt = activeSensor?.fieldMagnitudeUt,
                locationStatus = locationController.status,
                isDarkTheme = isDarkTheme,
                interferenceSensitivity = settings.interferenceSensitivity,
            )
        }

        if (settings.showDeclinationCard) {
            Spacer(modifier = Modifier.height(16.dp))
            DeclinationModeCard(
                northMode = settings.northMode,
                isTrueNorthActive = isTrueNorthActive,
                declinationDegrees = declinationDegrees,
                fieldMagnitudeUt = activeSensor?.fieldMagnitudeUt,
                isDarkTheme = isDarkTheme,
                onClick = onOpenSettings,
                interferenceSensitivity = settings.interferenceSensitivity,
            )
        }

        if (settings.showGpsCard) {
            Spacer(modifier = Modifier.height(16.dp))
            GpsInfoCard(
                locationStatus = locationController.status,
                altitudeUnit = settings.altitudeUnit,
                coordinateFormat = settings.coordinateFormat,
                isDarkTheme = isDarkTheme,
                onRequestLocation = locationController.requestPermission,
                privacyModeEnabled = settings.privacyModeEnabled,
                onCopyCoordinates = onCopyCoordinates,
                onShareLocation = onShareLocation,
            )
        }

        if (settings.showTripCard) {
            Spacer(modifier = Modifier.height(16.dp))
            TripInfoCard(
                tripState = tripState,
                locationStatus = locationController.status,
                distanceUnit = settings.distanceUnit,
                isDarkTheme = isDarkTheme,
                onStartTrip = onStartTrip,
                onPauseTrip = onPauseTrip,
                onResetTrip = onResetTrip,
                speedUnit = settings.speedUnit,
                keepScreenOnDuringTrip = settings.keepScreenOnDuringTrip,
                tripMaxAccuracyMeters = settings.tripMaxAccuracyMeters,
                onSelectSpeedUnit = onSelectSpeedUnit,
                onSetKeepScreenOnDuringTrip = onSetKeepScreenOnDuringTrip,
                onTripTick = onTripTick,
            )
        }

        if (settings.showBacktrackCard) {
            Spacer(modifier = Modifier.height(16.dp))
            BacktrackCard(
                recordingSnapshot = backtrackRecordingSnapshot,
                stoppedSession = stoppedBacktrackSession,
                pathsState = backtrackPathsState,
                guideState = backtrackGuideState,
                locationStatus = locationController.status,
                minAccuracyMeters = settings.backtrackMinAccuracyMeters,
                distanceUnit = settings.distanceUnit,
                timeFormat = settings.timeFormat,
                isPlacesLocked = isPlacesLocked,
                isDarkTheme = isDarkTheme,
                onStartRecording = onStartBacktrackRecording,
                onStopRecording = onStopBacktrackRecording,
                onDismissStopReason = onDismissBacktrackStopReason,
                onSaveUnkeptPath = onSaveUnkeptBacktrackPath,
                onDiscardUnkeptSession = onDiscardUnkeptBacktrackSession,
                onGuideUnkeptSession = onGuideUnkeptBacktrackSession,
                onGuideSavedPath = onGuideSavedBacktrackPath,
                onPreviewSavedPath = onPreviewSavedBacktrackPath,
                onRequestDeletePath = onRequestDeleteBacktrackPath,
                onRequestDeleteAllPaths = onRequestDeleteAllBacktrackPaths,
                onUnlockSavedPaths = onUnlockSavedPaths,
                onTickRecording = { BacktrackSessionManager.onTick() },
                modifier = Modifier.onGloballyPositioned { coords ->
                    backtrackCardY = coords.positionInParent().y.roundToInt()
                },
            )
        }
    }
}

private fun performInteractionHaptic(
    haptic: HapticFeedback,
    strength: HapticStrength,
) {
    when (strength) {
        HapticStrength.OFF -> Unit
        HapticStrength.LIGHT -> haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        HapticStrength.STRONG -> haptic.performHapticFeedback(HapticFeedbackType.LongPress)
    }
}

/**
 * Google Pay-inspired 4-column quick-action icon grid using soft squircle containers
 * that adapt cleanly between Light Mode (#E8F0FE / #FFFFFF) and Dark Mode (#1F3760 / #1E1F20).
 */
@Composable
private fun QuickActionsGrid(
    northMode: NorthMode,
    isQiblaEnabled: Boolean,
    isSunMoonEnabled: Boolean,
    isVastuEnabled: Boolean,
    isBearingLocked: Boolean,
    canLockBearing: Boolean,
    isBacktrackActive: Boolean,
    isDarkTheme: Boolean,
    onToggleNorthMode: () -> Unit,
    onToggleQibla: () -> Unit,
    onToggleSunMoon: () -> Unit,
    onShareMyLocation: () -> Unit,
    onToggleVastu: () -> Unit,
    onToggleBearingLock: () -> Unit,
    onBacktrackTileClick: () -> Unit,
    onOpenMetalDetector: () -> Unit,
    onOpenVibrationMeter: () -> Unit,
) {
    val isTrueNorth = northMode == NorthMode.TRUE_NORTH

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("quick_actions_grid"),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            QuickActionGridTile(
                label = if (isTrueNorth) {
                    stringResource(R.string.quick_action_true_north)
                } else {
                    stringResource(R.string.quick_action_mag_north)
                },
                icon = if (isTrueNorth) Icons.Filled.Explore else Icons.Outlined.Explore,
                isSelected = isTrueNorth,
                isDarkTheme = isDarkTheme,
                onClick = onToggleNorthMode,
                modifier = Modifier
                    .weight(1f)
                    .testTag("main_north_true_button"),
            )

            QuickActionGridTile(
                label = stringResource(R.string.quick_action_qibla),
                icon = if (isQiblaEnabled) Icons.Filled.Mosque else Icons.Outlined.Mosque,
                isSelected = isQiblaEnabled,
                isDarkTheme = isDarkTheme,
                onClick = onToggleQibla,
                modifier = Modifier
                    .weight(1f)
                    .testTag("qibla_toggle_chip"),
            )

            QuickActionGridTile(
                label = stringResource(R.string.quick_action_sun_moon),
                icon = if (isSunMoonEnabled) Icons.Filled.WbSunny else Icons.Outlined.WbSunny,
                isSelected = isSunMoonEnabled,
                isDarkTheme = isDarkTheme,
                onClick = onToggleSunMoon,
                modifier = Modifier
                    .weight(1f)
                    .testTag("sun_moon_toggle_chip"),
            )

            QuickActionGridTile(
                label = stringResource(R.string.quick_action_share_location),
                icon = Icons.Outlined.Share,
                isSelected = false,
                isDarkTheme = isDarkTheme,
                onClick = onShareMyLocation,
                modifier = Modifier
                    .weight(1f)
                    .testTag("share_my_location_chip"),
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            QuickActionGridTile(
                label = stringResource(R.string.quick_action_vastu),
                icon = if (isVastuEnabled) Icons.Filled.HomeWork else Icons.Outlined.HomeWork,
                isSelected = isVastuEnabled,
                isDarkTheme = isDarkTheme,
                onClick = onToggleVastu,
                modifier = Modifier
                    .weight(1f)
                    .testTag("vastu_toggle_chip"),
            )

            QuickActionGridTile(
                label = if (isBearingLocked) {
                    stringResource(R.string.quick_action_locked)
                } else {
                    stringResource(R.string.quick_action_lock)
                },
                icon = if (isBearingLocked) Icons.Filled.Lock else Icons.Outlined.Lock,
                isSelected = isBearingLocked,
                enabled = isBearingLocked || canLockBearing,
                isDarkTheme = isDarkTheme,
                onClick = onToggleBearingLock,
                modifier = Modifier
                    .weight(1f)
                    .testTag("lock_bearing_chip"),
            )

            QuickActionGridTile(
                label = stringResource(R.string.quick_action_backtrack),
                icon = Icons.Outlined.Route,
                isSelected = isBacktrackActive,
                isDarkTheme = isDarkTheme,
                onClick = onBacktrackTileClick,
                modifier = Modifier
                    .weight(1f)
                    .testTag("backtrack_quick_tile"),
            )

            QuickActionGridTile(
                label = stringResource(R.string.quick_action_metal),
                icon = Icons.Outlined.Radar,
                isSelected = false,
                isDarkTheme = isDarkTheme,
                onClick = onOpenMetalDetector,
                modifier = Modifier
                    .weight(1f)
                    .testTag("metal_detector_chip"),
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            QuickActionGridTile(
                label = stringResource(R.string.quick_action_vibration),
                icon = Icons.Outlined.GraphicEq,
                isSelected = false,
                isDarkTheme = isDarkTheme,
                onClick = onOpenVibrationMeter,
                accessibilityDescription = stringResource(R.string.vibration_screen_title),
                modifier = Modifier
                    .weight(1f)
                    .testTag("vibration_meter_chip"),
            )

            Spacer(modifier = Modifier.weight(1f))
            Spacer(modifier = Modifier.weight(1f))
            Spacer(modifier = Modifier.weight(1f))
        }
    }
}

@Composable
private fun QuickActionGridTile(
    label: String,
    icon: ImageVector,
    isSelected: Boolean,
    isDarkTheme: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    accessibilityDescription: String = label,
) {
    val containerColor = when {
        isSelected -> MaterialTheme.colorScheme.primaryContainer
        else -> MaterialTheme.colorScheme.surface
    }
    val contentColor = when {
        !enabled -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
        isSelected -> MaterialTheme.colorScheme.primary
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    val labelColor = when {
        !enabled -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
        isSelected -> MaterialTheme.colorScheme.primary
        else -> MaterialTheme.colorScheme.onSurface
    }

    Column(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(18.dp))
            .clickable(
                enabled = enabled,
                role = Role.Button,
                onClick = onClick,
            )
            .padding(vertical = 6.dp, horizontal = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Surface(
            modifier = Modifier.size(56.dp),
            shape = RoundedCornerShape(18.dp),
            color = containerColor,
            shadowElevation = if (!isDarkTheme && !isSelected) 2.dp else 0.dp,
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = icon,
                    contentDescription = accessibilityDescription,
                    tint = contentColor,
                    modifier = Modifier.size(24.dp),
                )
            }
        }

        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium.copy(
                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
            ),
            color = labelColor,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun ActiveCompassSection(
    headingDegrees: Float,
    accuracy: SensorAccuracy,
    isTrueNorthActive: Boolean,
    isUpright: Boolean,
    dialSize: Dp,
    qiblaBearingOnDialDegrees: Float?,
    isFacingQibla: Boolean,
    qiblaMarkerColor: Color,
    sunAzimuthOnDialDegrees: Float?,
    isSunAboveHorizon: Boolean,
    moonAzimuthOnDialDegrees: Float?,
    isMoonAboveHorizon: Boolean,
    targetBearingOnDialDegrees: Float?,
    isFacingTarget: Boolean,
    targetMarkerColor: Color,
    backtrackBearingOnDialDegrees: Float?,
    isFacingBacktrack: Boolean,
    backtrackMarkerColor: Color,
    lockedBearingDegrees: Float?,
    showVastuZones: Boolean,
    activeVastuZone: VastuZone?,
    sunriseAzimuthOnDialDegrees: Float?,
    sunsetAzimuthOnDialDegrees: Float?,
    solarNoonAzimuthOnDialDegrees: Float?,
    onCalibrationTap: () -> Unit,
) {
    val displayDegrees = headingDegrees.roundedDegrees()
    val cardinalAbbr = DirectionUtils.getCardinalDirection(headingDegrees)
    val cardinalFull = DirectionUtils.getCardinalFullName(headingDegrees)
    val dialDesc = stringResource(R.string.compass_dial_description, displayDegrees, cardinalFull)
    val tapeDesc = stringResource(R.string.compass_tape_description, displayDegrees, cardinalFull)
    val needsCalibration = accuracy == SensorAccuracy.LOW || accuracy == SensorAccuracy.UNRELIABLE

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Crossfade(
            targetState = isUpright,
            animationSpec = tween(durationMillis = 240),
            label = "compass_posture_crossfade",
        ) { upright ->
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                if (upright) {
                    CompassTape(
                        headingDegrees = headingDegrees,
                        contentDescriptionText = tapeDesc,
                        modifier = Modifier.testTag("compass_tape"),
                        isActive = true,
                        qiblaBearingDegrees = qiblaBearingOnDialDegrees,
                        isFacingQibla = isFacingQibla,
                        qiblaMarkerColor = qiblaMarkerColor,
                        sunAzimuthDegrees = sunAzimuthOnDialDegrees,
                        isSunAboveHorizon = isSunAboveHorizon,
                        moonAzimuthDegrees = moonAzimuthOnDialDegrees,
                        isMoonAboveHorizon = isMoonAboveHorizon,
                        targetBearingDegrees = targetBearingOnDialDegrees,
                        isFacingTarget = isFacingTarget,
                        targetMarkerColor = targetMarkerColor,
                        backtrackBearingDegrees = backtrackBearingOnDialDegrees,
                        isFacingBacktrack = isFacingBacktrack,
                        backtrackMarkerColor = backtrackMarkerColor,
                        lockedBearingDegrees = lockedBearingDegrees,
                    )

                    Spacer(modifier = Modifier.height(14.dp))

                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primaryContainer,
                    ) {
                        Text(
                            text = stringResource(R.string.vertical_mode_badge),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier
                                .padding(horizontal = 12.dp, vertical = 4.dp)
                                .testTag("vertical_mode_badge"),
                        )
                    }

                    Spacer(modifier = Modifier.height(6.dp))
                } else {
                    CompassDial(
                        headingDegrees = headingDegrees,
                        contentDescriptionText = dialDesc,
                        modifier = Modifier
                            .size(dialSize)
                            .testTag("compass_dial"),
                        isActive = true,
                        qiblaBearingOnDialDegrees = qiblaBearingOnDialDegrees,
                        isFacingQibla = isFacingQibla,
                        qiblaMarkerColor = qiblaMarkerColor,
                        sunAzimuthOnDialDegrees = sunAzimuthOnDialDegrees,
                        isSunAboveHorizon = isSunAboveHorizon,
                        moonAzimuthOnDialDegrees = moonAzimuthOnDialDegrees,
                        isMoonAboveHorizon = isMoonAboveHorizon,
                        targetBearingOnDialDegrees = targetBearingOnDialDegrees,
                        isFacingTarget = isFacingTarget,
                        targetMarkerColor = targetMarkerColor,
                        backtrackBearingOnDialDegrees = backtrackBearingOnDialDegrees,
                        isFacingBacktrack = isFacingBacktrack,
                        backtrackMarkerColor = backtrackMarkerColor,
                        lockedBearingDegrees = lockedBearingDegrees,
                        showVastuZones = showVastuZones,
                        activeVastuZone = activeVastuZone,
                        sunriseAzimuthOnDialDegrees = sunriseAzimuthOnDialDegrees,
                        sunsetAzimuthOnDialDegrees = sunsetAzimuthOnDialDegrees,
                        solarNoonAzimuthOnDialDegrees = solarNoonAzimuthOnDialDegrees,
                    )

                    Spacer(modifier = Modifier.height(14.dp))
                }
            }
        }

        Text(
            text = if (isTrueNorthActive) {
                stringResource(R.string.true_heading_label)
            } else {
                stringResource(R.string.magnetic_heading_label)
            },
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.testTag("heading_mode_label"),
        )

        Spacer(modifier = Modifier.height(4.dp))

        Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Text(
                text = stringResource(R.string.heading_degrees_format, displayDegrees),
                style = if (isUpright) {
                    MaterialTheme.typography.displayLarge.copy(
                        fontSize = MaterialTheme.typography.displayLarge.fontSize * 1.18f,
                    )
                } else {
                    MaterialTheme.typography.displayLarge
                },
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier
                    .alignByBaseline()
                    .testTag("heading_degrees_text"),
            )
            Text(
                text = cardinalAbbr,
                style = if (isUpright) {
                    MaterialTheme.typography.displayMedium.copy(
                        fontSize = MaterialTheme.typography.displayMedium.fontSize * 1.12f,
                    )
                } else {
                    MaterialTheme.typography.displayMedium
                },
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier
                    .alignByBaseline()
                    .testTag("cardinal_direction_text"),
            )
        }

        Spacer(modifier = Modifier.height(4.dp))

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = cardinalFull,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = "•",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.outline,
            )
            val statusLabel = when (accuracy) {
                SensorAccuracy.HIGH -> stringResource(R.string.accuracy_high)
                SensorAccuracy.MEDIUM -> stringResource(R.string.accuracy_medium)
                SensorAccuracy.LOW, SensorAccuracy.UNRELIABLE -> stringResource(R.string.compass_needs_calibration)
            }
            if (needsCalibration) {
                Surface(
                    onClick = onCalibrationTap,
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primaryContainer,
                ) {
                    Text(
                        text = statusLabel,
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier
                            .padding(horizontal = 10.dp, vertical = 4.dp)
                            .testTag("calibration_status_text"),
                    )
                }
            } else {
                Text(
                    text = statusLabel,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.testTag("calibration_status_text"),
                )
            }
        }
    }
}

@Composable
private fun WaitingSensorSection(dialSize: Dp, isUpright: Boolean) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("waiting_sensor_state"),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(contentAlignment = Alignment.Center) {
            if (isUpright) {
                CompassTape(
                    headingDegrees = 0f,
                    contentDescriptionText = stringResource(R.string.waiting_for_sensor_title),
                    isActive = false,
                )
            } else {
                CompassDial(
                    headingDegrees = 0f,
                    contentDescriptionText = stringResource(R.string.waiting_for_sensor_title),
                    modifier = Modifier.size(dialSize),
                    isActive = false,
                )
            }
            CircularProgressIndicator(
                modifier = Modifier.size(36.dp),
                color = MaterialTheme.colorScheme.primary,
                strokeWidth = 3.dp,
            )
        }
        Spacer(modifier = Modifier.height(16.dp))
        Text(
            text = stringResource(R.string.waiting_for_sensor_title),
            style = MaterialTheme.typography.headlineSmall,
            color = MaterialTheme.colorScheme.onBackground,
            textAlign = TextAlign.Center,
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = stringResource(R.string.waiting_for_sensor_subtitle),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.widthIn(max = 320.dp),
        )
    }
}

@Composable
private fun SensorUnavailableCard(
    title: String,
    subtitle: String,
    isDarkTheme: Boolean,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .widthIn(max = 380.dp),
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surface,
        shadowElevation = if (isDarkTheme) 0.dp else 2.dp,
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 24.dp, vertical = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Outlined.ExploreOff,
                    contentDescription = title,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(28.dp),
                )
            }
            Spacer(modifier = Modifier.height(16.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }
    }
}
