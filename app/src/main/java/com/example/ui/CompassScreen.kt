package com.example.ui

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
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
import androidx.compose.foundation.layout.navigationBarsPadding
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
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material.icons.outlined.AddLocationAlt
import androidx.compose.material.icons.outlined.Adjust
import androidx.compose.material.icons.outlined.CameraAlt
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.ExploreOff
import androidx.compose.material.icons.outlined.Gesture
import androidx.compose.material.icons.outlined.HomeWork
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Mosque
import androidx.compose.material.icons.outlined.Place
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.WbSunny
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FabPosition
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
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
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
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
import com.example.data.AltitudeUnit
import com.example.data.AppSettings
import com.example.data.CoordinateFormat
import com.example.data.DistanceUnit
import com.example.data.HeadingSmoothing
import com.example.data.NorthMode
import com.example.data.VerticalMode
import com.example.data.Waypoint
import com.example.data.WaypointsLoadState
import com.example.location.LocationController
import com.example.location.LocationStatus
import com.example.location.rememberLocationState
import com.example.sensors.CompassSensorStatus
import com.example.sensors.PhonePosture
import com.example.sensors.SensorAccuracy
import com.example.sensors.rememberCompassHeading
import com.example.sensors.resolveEffectivePosture
import com.example.sensors.roundedDegrees
import com.example.ui.components.BearingDeviationCard
import com.example.ui.components.BubbleLevelSection
import com.example.ui.components.CalibrationBottomSheet
import com.example.ui.components.CompassDial
import com.example.ui.components.CompassTape
import com.example.ui.components.DeclinationModeCard
import com.example.ui.components.GpsInfoCard
import com.example.ui.components.MagneticInterferenceBanner
import com.example.ui.components.QiblaInfoCard
import com.example.ui.components.SensorStatusCard
import com.example.ui.components.ShareLocationNoticeBottomSheet
import com.example.ui.components.SunMoonInfoCard
import com.example.ui.components.TargetWaypointCard
import com.example.ui.components.TripInfoCard
import com.example.ui.components.VastuInfoCard
import com.example.ui.theme.DarkBackground
import com.example.ui.theme.DarkBackgroundGlow
import com.example.ui.theme.LightBackground
import com.example.ui.theme.LightBackgroundGlow
import com.example.ui.theme.qiblaAccentColor
import com.example.ui.theme.semanticGoodColors
import com.example.utils.AppErrorReporter
import com.example.utils.CelestialPosition
import com.example.utils.DeclinationUtils
import com.example.utils.DirectionUtils
import com.example.utils.Formatters
import com.example.utils.GeoUtils
import com.example.utils.GoldenBlueHourTimes
import com.example.utils.MoonPhaseInfo
import com.example.utils.QiblaUtils
import com.example.utils.SunMoonUtils
import com.example.utils.SunRiseSetAzimuths
import com.example.utils.SunTimes
import com.example.utils.TripState
import com.example.utils.VastuUtils
import com.example.utils.VastuZone
import com.example.utils.findActivity
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private data class SunMoonSnapshot(
    val sunPosition: CelestialPosition,
    val moonPosition: CelestialPosition,
    val sunTimes: SunTimes,
    val moonPhase: MoonPhaseInfo,
    val goldenBlueHours: GoldenBlueHourTimes,
    val riseSetAzimuths: SunRiseSetAzimuths,
)

/**
 * Main Material 3 Compass screen styled after modern Google Pay (GPay):
 * - Minimalist top bar with top-right circular profile avatar opening a rounded menu sheet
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
    onDismissShareLocationNoticeForever: () -> Unit = {},
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val view = LocalView.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val coroutineScope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val calibratedMessage = stringResource(R.string.calibrated_confirmation)
    val locationWaitingMessage = stringResource(R.string.places_waiting_gps_hint)
    val copiedMessage = stringResource(R.string.coordinates_copied_snackbar)
    val clipboardCoordinatesLabel = stringResource(R.string.clipboard_coordinates_label)
    val shareChooserTitle = stringResource(R.string.share_location_chooser_title)
    var latestAccuracy by remember { mutableStateOf<SensorAccuracy?>(null) }
    var showProfileSheet by remember { mutableStateOf(false) }
    var placesAddLocationTrigger by remember { mutableIntStateOf(0) }
    var pendingQuickSaveAfterFix by remember { mutableStateOf(false) }
    var quickCapturedLocation by remember { mutableStateOf<LocationStatus.Granted?>(null) }
    var showQuickAddWaypointSheet by remember { mutableStateOf(false) }
    var pendingShareLocation by remember { mutableStateOf<LocationStatus.Granted?>(null) }
    var showShareNoticeSheet by remember { mutableStateOf(false) }
    val locationController = rememberLocationState()

    fun launchPlainTextLocationShare(loc: LocationStatus.Granted) {
        val shareText = Formatters.buildLocationShareText(
            latitude = loc.latitude,
            longitude = loc.longitude,
            altitudeMeters = loc.altitudeMeters,
            coordinateFormat = settings.coordinateFormat,
            altitudeUnit = settings.altitudeUnit,
        )
        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, shareText)
        }
        val chooser = Intent.createChooser(sendIntent, shareChooserTitle)
        runCatching { context.startActivity(chooser) }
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
    DisposableEffect(settings.keepScreenOn, view, lifecycleOwner) {
        val window = view.context.findActivity()?.window
        fun updateKeepScreenOn(isVisible: Boolean) {
            if (window == null) return
            runCatching {
                if (settings.keepScreenOn && isVisible) {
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
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.compass_title),
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        OfflineReadyPill()
                    }
                },
                actions = {
                    ProfileAvatarButton(
                        needsAttention = needsCalibrationAttention,
                        onClick = { showProfileSheet = true },
                    )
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
            if (selectedTab != CompassTab.AR) {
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
                            if (settings.hapticsEnabled) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            }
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
                            if (settings.hapticsEnabled) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            }
                            placesAddLocationTrigger++
                        }
                    }

                    CompassTab.LEVEL -> {
                        fabIcon = Icons.Outlined.Gesture
                        fabLabel = stringResource(R.string.fab_calibrate)
                        fabTestTag = "level_calibrate_fab"
                        onFabClick = {
                            if (settings.hapticsEnabled) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            }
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
                            northMode = settings.northMode,
                            smoothing = settings.headingSmoothing,
                            verticalMode = settings.verticalMode,
                            distanceUnit = settings.distanceUnit,
                            altitudeUnit = settings.altitudeUnit,
                            coordinateFormat = settings.coordinateFormat,
                            hapticsEnabled = settings.hapticsEnabled,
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
                                    if (settings.hapticsEnabled) {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    }
                                    onSetNorthMode(selected)
                                }
                            },
                            onToggleQibla = {
                                if (settings.hapticsEnabled) {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                }
                                onToggleQibla()
                            },
                            onToggleSunMoon = {
                                if (settings.hapticsEnabled) {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                }
                                onToggleSunMoon()
                            },
                            onToggleVastu = {
                                if (settings.hapticsEnabled) {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                }
                                onToggleVastu()
                            },
                            onMarkPlotDirection = { heading ->
                                if (settings.hapticsEnabled) {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                }
                                onMarkPlotDirection(heading)
                            },
                            onClearPlotDirection = onClearPlotDirection,
                            onStartTrip = {
                                if (settings.hapticsEnabled) {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                }
                                onStartTrip()
                            },
                            onPauseTrip = {
                                if (settings.hapticsEnabled) {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                }
                                onPauseTrip()
                            },
                            onResetTrip = onResetTrip,
                            onCopyCoordinates = { loc ->
                                val coordText = Formatters.formatCoordinatesLine(
                                    latitude = loc.latitude,
                                    longitude = loc.longitude,
                                    format = settings.coordinateFormat,
                                )
                                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                clipboard?.setPrimaryClip(ClipData.newPlainText(clipboardCoordinatesLabel, coordText))
                                if (settings.hapticsEnabled) {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                }
                                coroutineScope.launch {
                                    snackbarHostState.showSnackbar(
                                        message = copiedMessage,
                                        duration = SnackbarDuration.Short,
                                    )
                                }
                            },
                            onShareLocation = { loc ->
                                if (settings.hapticsEnabled) {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                }
                                if (settings.showShareLocationNotice) {
                                    pendingShareLocation = loc
                                    showShareNoticeSheet = true
                                } else {
                                    launchPlainTextLocationShare(loc)
                                }
                            },
                            onToggleBearingLock = { heading ->
                                if (settings.hapticsEnabled) {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                }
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
                            onHeadingObserved = onHeadingObserved,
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
                            onRequestLocation = locationController.requestPermission,
                            onToggleQibla = {
                                if (settings.hapticsEnabled) {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                }
                                onToggleQibla()
                            },
                            onToggleSunMoon = {
                                if (settings.hapticsEnabled) {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                }
                                onToggleSunMoon()
                            },
                            onAccuracyUpdated = { accuracy ->
                                latestAccuracy = accuracy
                                onSensorAccuracyObserved(accuracy, SystemClock.elapsedRealtime())
                            },
                            onHeadingObserved = onHeadingObserved,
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

    if (showProfileSheet) {
        ProfileAndToolsBottomSheet(
            northMode = settings.northMode,
            declinationDegrees = declinationDegrees,
            needsCalibrationAttention = needsCalibrationAttention,
            onOpenSettings = {
                showProfileSheet = false
                onOpenSettings()
            },
            onOpenCalibration = {
                showProfileSheet = false
                onOpenCalibrationManually(latestAccuracy)
            },
            onToggleNorthMode = {
                if (settings.hapticsEnabled) {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                }
                val nextMode = if (settings.northMode == NorthMode.TRUE_NORTH) {
                    NorthMode.MAGNETIC_NORTH
                } else {
                    NorthMode.TRUE_NORTH
                }
                onSetNorthMode(nextMode)
            },
            onDismiss = { showProfileSheet = false },
        )
    }

    if (showCalibrationPrompt) {
        CalibrationBottomSheet(
            accuracy = latestAccuracy ?: SensorAccuracy.LOW,
            isDarkTheme = isDarkTheme,
            onDismiss = { onDismissCalibration(SystemClock.elapsedRealtime()) },
        )
    }

    if (showShareNoticeSheet && pendingShareLocation != null) {
        ShareLocationNoticeBottomSheet(
            onContinue = {
                val targetLoc = pendingShareLocation
                showShareNoticeSheet = false
                pendingShareLocation = null
                onDismissShareLocationNoticeForever()
                if (targetLoc != null) {
                    launchPlainTextLocationShare(targetLoc)
                }
            },
            onCancel = {
                showShareNoticeSheet = false
                pendingShareLocation = null
            },
        )
    }
}

@Composable
private fun ProfileAvatarButton(
    needsAttention: Boolean,
    onClick: () -> Unit,
) {
    val avatarDesc = stringResource(R.string.profile_avatar_description)

    IconButton(
        onClick = onClick,
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .semantics { contentDescription = avatarDesc }
            .testTag("profile_avatar_button"),
    ) {
        Box(contentAlignment = Alignment.TopEnd) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = stringResource(R.string.profile_avatar_initials),
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                )
            }
            if (needsAttention) {
                Box(
                    modifier = Modifier
                        .size(10.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.error),
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ProfileAndToolsBottomSheet(
    northMode: NorthMode,
    declinationDegrees: Float?,
    needsCalibrationAttention: Boolean,
    onOpenSettings: () -> Unit,
    onOpenCalibration: () -> Unit,
    onToggleNorthMode: () -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val declinationLabel = declinationDegrees?.let { DeclinationUtils.formatDeclination(it) }
        ?: stringResource(R.string.gps_accuracy_pending)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        modifier = Modifier.testTag("profile_bottom_sheet"),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            // Identity header row styled after Google Pay's profile sheet
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = MaterialTheme.colorScheme.surfaceVariant,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp, vertical = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primaryContainer),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Explore,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(24.dp),
                        )
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = stringResource(R.string.profile_sheet_title),
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = stringResource(R.string.profile_sheet_subtitle),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            // Rounded action list container
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = MaterialTheme.colorScheme.surfaceVariant,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    ListItem(
                        headlineContent = {
                            Text(
                                text = stringResource(R.string.profile_sheet_settings_title),
                                fontWeight = FontWeight.Medium,
                            )
                        },
                        supportingContent = {
                            Text(text = stringResource(R.string.profile_sheet_settings_subtitle))
                        },
                        leadingContent = {
                            SheetActionIconBadge(
                                icon = Icons.Outlined.Settings,
                                highlighted = true,
                            )
                        },
                        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                        modifier = Modifier
                            .fillMaxWidth()
                            .minimumInteractiveComponentSize()
                            .clickable(role = Role.Button, onClick = onOpenSettings)
                            .testTag("settings_button"),
                    )

                    HorizontalDivider(
                        modifier = Modifier.padding(horizontal = 18.dp),
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                    )

                    ListItem(
                        headlineContent = {
                            Text(
                                text = stringResource(R.string.profile_sheet_calibrate_title),
                                fontWeight = FontWeight.Medium,
                            )
                        },
                        supportingContent = {
                            Text(text = stringResource(R.string.profile_sheet_calibrate_subtitle))
                        },
                        leadingContent = {
                            SheetActionIconBadge(
                                icon = Icons.Outlined.Gesture,
                                highlighted = needsCalibrationAttention,
                            )
                        },
                        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                        modifier = Modifier
                            .fillMaxWidth()
                            .minimumInteractiveComponentSize()
                            .clickable(role = Role.Button, onClick = onOpenCalibration)
                            .testTag("calibrate_button"),
                    )

                    HorizontalDivider(
                        modifier = Modifier.padding(horizontal = 18.dp),
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                    )

                    ListItem(
                        headlineContent = {
                            Text(
                                text = stringResource(R.string.profile_sheet_north_title),
                                fontWeight = FontWeight.Medium,
                            )
                        },
                        supportingContent = {
                            val modeName = if (northMode == NorthMode.TRUE_NORTH) {
                                stringResource(R.string.north_mode_true)
                            } else {
                                stringResource(R.string.north_mode_magnetic)
                            }
                            Text(text = "$modeName • $declinationLabel")
                        },
                        leadingContent = {
                            SheetActionIconBadge(
                                icon = Icons.Outlined.Explore,
                                highlighted = northMode == NorthMode.TRUE_NORTH,
                            )
                        },
                        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                        modifier = Modifier
                            .fillMaxWidth()
                            .minimumInteractiveComponentSize()
                            .clickable(role = Role.Button, onClick = onToggleNorthMode),
                    )
                }
            }
        }
    }
}

@Composable
private fun SheetActionIconBadge(
    icon: ImageVector,
    highlighted: Boolean,
) {
    Box(
        modifier = Modifier
            .size(40.dp)
            .clip(CircleShape)
            .background(
                if (highlighted) {
                    MaterialTheme.colorScheme.primaryContainer
                } else {
                    MaterialTheme.colorScheme.surface
                },
            ),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (highlighted) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            },
            modifier = Modifier.size(20.dp),
        )
    }
}

@Composable
private fun CompassTabContent(
    dialSize: Dp,
    isDarkTheme: Boolean,
    northMode: NorthMode,
    smoothing: HeadingSmoothing,
    verticalMode: VerticalMode,
    distanceUnit: DistanceUnit,
    altitudeUnit: AltitudeUnit,
    coordinateFormat: CoordinateFormat,
    hapticsEnabled: Boolean,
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
    onCopyCoordinates: (LocationStatus.Granted) -> Unit,
    onShareLocation: (LocationStatus.Granted) -> Unit,
    onToggleBearingLock: (Float?) -> Unit,
    onClearBearingLock: () -> Unit,
    onClearTargetWaypoint: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenCalibration: () -> Unit,
    onAccuracyUpdated: (SensorAccuracy) -> Unit,
    onHeadingObserved: (Float) -> Unit,
) {
    val headingState = rememberCompassHeading(
        smoothing = smoothing,
        verticalMode = verticalMode,
    )
    val sensorStatus = headingState.sensorStatus
    val isUpright = resolveEffectivePosture(
        detectedPosture = headingState.detectedPosture,
        verticalMode = verticalMode,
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

    val isTrueNorthActive = northMode == NorthMode.TRUE_NORTH && declinationDegrees != null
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
        if (northMode == NorthMode.TRUE_NORTH && declinationDegrees != null) {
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
    val qiblaBearingOnDial = if (isQiblaEnabled && qiblaBearingTrue != null) {
        toDialAzimuth(qiblaBearingTrue)
    } else {
        null
    }

    val targetBearingOnDial = if (targetWaypoint != null && targetBearingTrue != null) {
        toDialAzimuth(targetBearingTrue)
    } else {
        null
    }

    val sunAzimuthOnDial = if (isSunMoonEnabled && currentSunMoon != null) {
        toDialAzimuth(currentSunMoon.sunPosition.azimuthDegrees)
    } else {
        null
    }
    val moonAzimuthOnDial = if (isSunMoonEnabled && currentSunMoon != null) {
        toDialAzimuth(currentSunMoon.moonPosition.azimuthDegrees)
    } else {
        null
    }
    val sunriseAzimuthOnDial = if (isSunMoonEnabled) {
        currentSunMoon?.riseSetAzimuths?.sunriseAzimuthDegrees?.let { toDialAzimuth(it) }
    } else {
        null
    }
    val sunsetAzimuthOnDial = if (isSunMoonEnabled) {
        currentSunMoon?.riseSetAzimuths?.sunsetAzimuthDegrees?.let { toDialAzimuth(it) }
    } else {
        null
    }
    val solarNoonAzimuthOnDial = if (isSunMoonEnabled && currentSunMoon != null) {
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
        QiblaUtils.isFacingQibla(trueNorthHeading, qiblaBearingTrue)
    } else {
        false
    }

    val isFacingTarget = if (targetWaypoint != null && targetBearingTrue != null && trueNorthHeading != null) {
        GeoUtils.isFacingBearing(trueNorthHeading, targetBearingTrue)
    } else {
        false
    }

    // Pulse haptics once when entering ±3° of Qibla, not repeatedly while aligned
    var wasFacingQibla by remember { mutableStateOf(false) }
    LaunchedEffect(isFacingQibla, isQiblaEnabled, hapticsEnabled) {
        if (isQiblaEnabled && isFacingQibla && !wasFacingQibla && hapticsEnabled) {
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        }
        wasFacingQibla = isQiblaEnabled && isFacingQibla
    }

    // Pulse haptics once when entering ±3° of the active Target waypoint
    var wasFacingTarget by remember(targetWaypoint?.id) { mutableStateOf(false) }
    LaunchedEffect(isFacingTarget, targetWaypoint?.id, hapticsEnabled) {
        val hasTarget = targetWaypoint != null
        if (hasTarget && isFacingTarget && !wasFacingTarget && hapticsEnabled) {
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        }
        wasFacingTarget = hasTarget && isFacingTarget
    }

    val targetColor = if (isFacingTarget) {
        semanticGoodColors(isDarkTheme).second
    } else {
        MaterialTheme.colorScheme.tertiary
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 96.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        AnimatedVisibility(
            visible = activeSensor?.isMagneticInterference == true,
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

        // Clean 4-column GPay-style Quick Actions Grid
        QuickActionsGrid(
            northMode = northMode,
            isQiblaEnabled = isQiblaEnabled,
            isSunMoonEnabled = isSunMoonEnabled,
            isVastuEnabled = isVastuEnabled,
            isBearingLocked = lockedBearingDegrees != null,
            canLockBearing = activeHeading != null,
            isDarkTheme = isDarkTheme,
            onToggleNorthMode = {
                val nextMode = if (northMode == NorthMode.TRUE_NORTH) {
                    NorthMode.MAGNETIC_NORTH
                } else {
                    NorthMode.TRUE_NORTH
                }
                onSetNorthMode(nextMode)
            },
            onToggleQibla = onToggleQibla,
            onToggleSunMoon = onToggleSunMoon,
            onToggleVastu = onToggleVastu,
            onToggleBearingLock = { onToggleBearingLock(activeHeading) },
        )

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
                distanceUnit = distanceUnit,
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
                distanceUnit = distanceUnit,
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
            )
        }

        Spacer(modifier = Modifier.height(16.dp))

        SensorStatusCard(
            compassAccuracy = activeSensor?.accuracy,
            isMagneticInterference = activeSensor?.isMagneticInterference == true,
            fieldMagnitudeUt = activeSensor?.fieldMagnitudeUt,
            locationStatus = locationController.status,
            isDarkTheme = isDarkTheme,
        )

        Spacer(modifier = Modifier.height(16.dp))

        DeclinationModeCard(
            northMode = northMode,
            isTrueNorthActive = isTrueNorthActive,
            declinationDegrees = declinationDegrees,
            fieldMagnitudeUt = activeSensor?.fieldMagnitudeUt,
            isDarkTheme = isDarkTheme,
            onClick = onOpenSettings,
        )

        Spacer(modifier = Modifier.height(16.dp))

        GpsInfoCard(
            locationStatus = locationController.status,
            altitudeUnit = altitudeUnit,
            coordinateFormat = coordinateFormat,
            isDarkTheme = isDarkTheme,
            onRequestLocation = locationController.requestPermission,
            onCopyCoordinates = onCopyCoordinates,
            onShareLocation = onShareLocation,
        )

        Spacer(modifier = Modifier.height(16.dp))

        TripInfoCard(
            tripState = tripState,
            locationStatus = locationController.status,
            distanceUnit = distanceUnit,
            isDarkTheme = isDarkTheme,
            onStartTrip = onStartTrip,
            onPauseTrip = onPauseTrip,
            onResetTrip = onResetTrip,
        )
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
    isDarkTheme: Boolean,
    onToggleNorthMode: () -> Unit,
    onToggleQibla: () -> Unit,
    onToggleSunMoon: () -> Unit,
    onToggleVastu: () -> Unit,
    onToggleBearingLock: () -> Unit,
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
                label = stringResource(R.string.quick_action_vastu),
                icon = if (isVastuEnabled) Icons.Filled.HomeWork else Icons.Outlined.HomeWork,
                isSelected = isVastuEnabled,
                isDarkTheme = isDarkTheme,
                onClick = onToggleVastu,
                modifier = Modifier
                    .weight(1f)
                    .testTag("vastu_toggle_chip"),
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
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
                    contentDescription = label,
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
private fun OfflineReadyPill() {
    Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.primaryContainer,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Icon(
                imageVector = Icons.Outlined.CheckCircle,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(12.dp),
            )
            Text(
                text = stringResource(R.string.offline_ready_badge),
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onPrimaryContainer,
            )
        }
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
