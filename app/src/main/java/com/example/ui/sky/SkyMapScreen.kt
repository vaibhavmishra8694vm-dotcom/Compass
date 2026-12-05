package com.example.ui.sky

import android.Manifest
import android.view.HapticFeedbackConstants
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.NightsStay
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.NorthMode
import com.example.data.SkyCatalog
import com.example.data.SkyCatalogRepository
import com.example.data.TimeFormat
import com.example.data.VerticalMode
import com.example.location.LocationStatus
import com.example.location.rememberLocationState
import com.example.sensors.CompassSensorStatus
import com.example.sensors.rememberCompassHeading
import com.example.sensors.rememberSkyOrientation
import com.example.ui.CameraXPreviewSurface
import com.example.ui.CompassViewModel
import com.example.ui.components.LocalSecureFlagPolicy
import com.example.utils.DirectionUtils
import com.example.utils.PermissionManager
import com.example.utils.SkyAstronomyMath
import com.example.utils.SkyProjectionAndEvents
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs

/**
 * Full offline Sky Map (Night Sky & Planetarium) screen.
 *
 * - Loads bundled catalogs once on Dispatchers.IO
 * - Reuses existing compass heading + declination, location controller, and CameraX preview
 * - Supports Dome & Look-Around (stereographic), Sensor Point-at-Sky & Manual pan/zoom,
 *   Sky Align heading correction, Find-It guidance with <2 deg green lock + single haptic pulse
 *   + TalkBack announcement, 24h paths, Time Travel + Time-Lapse, Tonight & 60-day Events,
 *   Pole Finder, Favorites, Accessible above-horizon list, and Night Vision Red mode.
 */
@Composable
fun SkyMapScreen(
    viewModel: CompassViewModel,
    onNavigateBack: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val view = LocalView.current
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val declinationDeg by viewModel.declinationDegrees.collectAsStateWithLifecycle()

    // Background asset catalog load (once)
    var catalog by remember { mutableStateOf<SkyCatalog?>(null) }
    LaunchedEffect(context) {
        catalog = SkyCatalogRepository.loadCatalog(context)
    }

    // Location state (reuses existing offline LocationMonitor; never logs or persists location)
    val locationController = rememberLocationState()
    var lastKnownLat by remember { mutableStateOf<Double?>(null) }
    var lastKnownLon by remember { mutableStateOf<Double?>(null) }
    var manualLat by remember { mutableStateOf<Double?>(null) }
    var manualLon by remember { mutableStateOf<Double?>(null) }
    var showManualLocationDialog by remember { mutableStateOf(false) }

    LaunchedEffect(locationController.status) {
        val status = locationController.status
        viewModel.onLocationStatusChanged(status)
        if (status is LocationStatus.Granted) {
            lastKnownLat = status.latitude
            lastKnownLon = status.longitude
        }
    }

    val effectiveLat = manualLat ?: lastKnownLat ?: 28.6139 // Sensible fallback (New Delhi) only until user enters or GPS locks
    val effectiveLon = manualLon ?: lastKnownLon ?: 77.2090
    val hasRealLocation = (lastKnownLat != null && lastKnownLon != null) || (manualLat != null && manualLon != null)

    // View & interaction state
    var viewMode by remember { mutableStateOf(SkyViewMode.LOOK_AROUND) }
    var sensorMode by remember(settings.skySensorModeDefault) { mutableStateOf(settings.skySensorModeDefault) }
    var isArEnabled by remember { mutableStateOf(false) }
    var showCameraRationaleDialog by remember { mutableStateOf(false) }
    var arUnavailableMessage by remember { mutableStateOf<String?>(null) }

    var manualAzDeg by remember { mutableDoubleStateOf(180.0) }
    var manualAltDeg by remember { mutableDoubleStateOf(35.0) }
    var fovDeg by remember { mutableDoubleStateOf(settings.skyDefaultFovDeg.toDouble()) }
    var skyAlignOffsetDeg by remember { mutableDoubleStateOf(0.0) }

    // Time Travel & Time-Lapse
    var realTimeTickMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var timeOffsetMs by remember { mutableLongStateOf(0L) }
    var isTimelapsePlaying by remember { mutableStateOf(false) }

    LaunchedEffect(isTimelapsePlaying, settings.skyTimelapseSpeed) {
        if (isTimelapsePlaying) {
            val stepMs = 50L
            while (true) {
                delay(stepMs)
                timeOffsetMs += stepMs * settings.skyTimelapseSpeed.multiplier.toLong()
                realTimeTickMs = System.currentTimeMillis()
            }
        } else {
            while (true) {
                realTimeTickMs = System.currentTimeMillis()
                delay(1_000L)
            }
        }
    }

    val simulatedTimeMillis = realTimeTickMs + timeOffsetMs

    // Compass heading + Game Rotation Vector for Point-at-Sky (only active in Sensor + Look-Around)
    val sensorsNeeded = sensorMode && viewMode == SkyViewMode.LOOK_AROUND
    val compassState = rememberCompassHeading(
        smoothing = settings.skySensorSmoothing,
        verticalMode = VerticalMode.ALWAYS_VERTICAL,
        interferenceWarningEnabled = settings.magneticInterferenceWarningEnabled,
        interferenceSensitivity = settings.interferenceSensitivity
    )
    val rawCompassAz = (compassState.sensorStatus as? CompassSensorStatus.Active)?.headingDegrees
    val trueCompassAz = remember(rawCompassAz, declinationDeg, settings.northMode) {
        if (rawCompassAz == null) null
        else if (settings.northMode == NorthMode.TRUE_NORTH && declinationDeg != null) {
            DirectionUtils.normalizeAngle(rawCompassAz + (declinationDeg ?: 0f))
        } else {
            rawCompassAz
        }
    }
    val skyOrientation by rememberSkyOrientation(
        enabled = sensorsNeeded,
        compassAzimuthDeg = trueCompassAz,
        smoothing = settings.skySensorSmoothing
    )

    val activeAzDeg = if (sensorsNeeded && skyOrientation.isActive) {
        SkyAstronomyMath.normalizeDeg360(skyOrientation.azimuthDeg + skyAlignOffsetDeg)
    } else {
        manualAzDeg
    }
    val activeAltDeg = if (sensorsNeeded && skyOrientation.isActive) {
        skyOrientation.altitudeDeg
    } else {
        manualAltDeg
    }
    val activeRollDeg = if (sensorsNeeded && skyOrientation.isActive) {
        skyOrientation.rollDeg
    } else {
        0.0
    }

    // Camera permission launcher for optional AR Sky (reuses existing CAMERA permission only)
    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            isArEnabled = true
            arUnavailableMessage = null
        } else {
            isArEnabled = false
        }
    }

    fun requestEnableAr() {
        if (PermissionManager.canAccessCameraHardware(context)) {
            isArEnabled = true
            arUnavailableMessage = null
        } else {
            showCameraRationaleDialog = true
        }
    }

    // Selected target, Find-It, 24h path, Pole Finder, and sheets
    var selectedTarget by remember { mutableStateOf<SkyProjectionAndEvents.SkyTarget?>(null) }
    var findTarget by remember { mutableStateOf<SkyProjectionAndEvents.SkyTarget?>(null) }
    var pathTarget by remember { mutableStateOf<SkyProjectionAndEvents.SkyTarget?>(null) }
    var poleFinderMode by remember { mutableStateOf(PoleFinderMode.NONE) }

    var showSearchSheet by remember { mutableStateOf(false) }
    var showTimeSheet by remember { mutableStateOf(false) }
    var showTonightSheet by remember { mutableStateOf(false) }
    var showLayersSheet by remember { mutableStateOf(false) }
    var showHelpersSheet by remember { mutableStateOf(false) }

    // Precompute snapshot when time (1-second granularity or timelapse) or location changes
    val snapshot = remember(simulatedTimeMillis / 1000L, effectiveLat, effectiveLon) {
        buildSkyRenderSnapshot(simulatedTimeMillis, effectiveLat, effectiveLon)
    }

    val pathPoints = remember(pathTarget, snapshot.latDeg, snapshot.lonDeg, snapshot.timeMillis / 60_000L) {
        pathTarget?.let { t ->
            SkyProjectionAndEvents.compute24HourPath(t, snapshot.latDeg, snapshot.lonDeg, snapshot.timeMillis)
        } ?: emptyList()
    }

    // Find-It alignment detection: < 2 deg green ring + single haptic pulse + TalkBack announcement
    var wasAlignedToFindTarget by remember { mutableStateOf(false) }
    val findTargetInfo = remember(findTarget, snapshot, activeAzDeg, activeAltDeg) {
        val t = findTarget ?: return@remember null
        val hor = SkyAstronomyMath.equatorialToHorizontal(t.raHoursDate, t.decDegDate, snapshot.latDeg, snapshot.lstDeg, true)
        val sep = SkyAstronomyMath.angularSeparationHorizontalDeg(activeAzDeg, activeAltDeg, hor.azimuthDeg, hor.altitudeDeg)
        val dAz = SkyAstronomyMath.normalizeDeg180(hor.azimuthDeg - activeAzDeg)
        val dAlt = hor.altitudeDeg - activeAltDeg
        Triple(hor, sep, dAz to dAlt)
    }

    LaunchedEffect(findTarget?.id, findTargetInfo?.second) {
        val target = findTarget
        val sep = findTargetInfo?.second
        if (target == null || sep == null) {
            wasAlignedToFindTarget = false
            return@LaunchedEffect
        }
        val isNowLocked = sep <= 2.0
        if (isNowLocked && !wasAlignedToFindTarget) {
            wasAlignedToFindTarget = true
            if (settings.hapticsEnabled) {
                runCatching {
                    view.performHapticFeedback(HapticFeedbackConstants.CONFIRM)
                }
            }
            @Suppress("DEPRECATION")
            runCatching {
                view.announceForAccessibility("Facing ${target.englishName}")
            }
        } else if (sep > 3.5) {
            wasAlignedToFindTarget = false
        }
    }

    // Handle Back cleanly
    BackHandler {
        when {
            selectedTarget != null -> selectedTarget = null
            findTarget != null -> findTarget = null
            pathTarget != null -> pathTarget = null
            poleFinderMode != PoleFinderMode.NONE -> poleFinderMode = PoleFinderMode.NONE
            else -> onNavigateBack()
        }
    }

    val isRed = settings.skyNightVisionRed
    val hudContainerColor = if (isRed) Color(0xCC1A0303) else Color(0xCC0B1325)
    val hudContentColor = if (isRed) Color(0xFFFF4D4D) else Color(0xFFF1F5F9)
    val hudAccentColor = if (isRed) Color(0xFFFF2424) else Color(0xFF38BDF8)

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(if (isRed) Color(0xFF070000) else Color(0xFF020612))
    ) {
        // Optional AR Camera passthrough (reuses CameraXPreviewSurface from ArCompassScreen)
        if (isArEnabled && viewMode == SkyViewMode.LOOK_AROUND && PermissionManager.canAccessCameraHardware(context)) {
            CameraXPreviewSurface(
                onCameraBound = {},
                onCameraUnavailable = { msg ->
                    isArEnabled = false
                    arUnavailableMessage = msg ?: "Camera unavailable"
                },
                modifier = Modifier.fillMaxSize()
            )
        }

        // Main Planetarium Canvas or Loading Indicator
        val loadedCatalog = catalog
        if (loadedCatalog == null) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    CircularProgressIndicator(color = hudAccentColor)
                    Text(
                        text = stringResource(R.string.sky_loading_catalog),
                        color = hudContentColor,
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            }
        } else {
            SkyCanvasView(
                catalog = loadedCatalog,
                snapshot = snapshot,
                settings = settings,
                viewMode = viewMode,
                centerAzDeg = activeAzDeg,
                centerAltDeg = activeAltDeg,
                rollDeg = activeRollDeg,
                fovDeg = fovDeg,
                isArOverlay = isArEnabled && viewMode == SkyViewMode.LOOK_AROUND,
                selectedTarget = selectedTarget,
                findTarget = findTarget,
                pathPoints = pathPoints,
                poleFinderMode = poleFinderMode,
                onManualPanZoom = { dAz, dAlt, newFov ->
                    if (sensorMode && viewMode == SkyViewMode.LOOK_AROUND && (abs(dAz) > 0.3 || abs(dAlt) > 0.3)) {
                        // Switch cleanly into Manual pan mode when user drags
                        manualAzDeg = activeAzDeg
                        manualAltDeg = activeAltDeg
                        sensorMode = false
                    }
                    manualAzDeg = SkyAstronomyMath.normalizeDeg360(manualAzDeg + dAz)
                    manualAltDeg = (manualAltDeg + dAlt).coerceIn(-85.0, 89.0)
                    fovDeg = newFov
                },
                onObjectTapped = { tapped ->
                    selectedTarget = tapped
                }
            )
        }

        // Top Bar (Back, Search, Time, Tonight, Layers/Settings)
        Column(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 10.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Surface(
                color = hudContainerColor,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = onNavigateBack,
                        modifier = Modifier.testTag("sky_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = stringResource(R.string.back),
                            tint = hudContentColor
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.sky_map_title),
                            color = hudContentColor,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        val dir = DirectionUtils.getCardinalDirection(activeAzDeg.toFloat())
                        val timePattern = if (settings.timeFormat == TimeFormat.HOUR_24) "d MMM HH:mm" else "d MMM h:mm a"
                        val timeStr = SimpleDateFormat(timePattern, Locale.getDefault()).format(Date(simulatedTimeMillis))
                        Text(
                            text = "%s %.0f° · Alt %.0f° · %s".format(dir, activeAzDeg, activeAltDeg, timeStr),
                            color = hudContentColor.copy(alpha = 0.78f),
                            style = MaterialTheme.typography.labelSmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    IconButton(
                        onClick = { showSearchSheet = true },
                        modifier = Modifier.testTag("sky_search_button")
                    ) {
                        Icon(Icons.Rounded.Search, contentDescription = stringResource(R.string.sky_search_title), tint = hudContentColor)
                    }
                    IconButton(
                        onClick = { showTimeSheet = true },
                        modifier = Modifier.testTag("sky_time_button")
                    ) {
                        Icon(
                            Icons.Rounded.Schedule,
                            contentDescription = stringResource(R.string.sky_time_travel_title),
                            tint = if (abs(timeOffsetMs) > 60_000L || isTimelapsePlaying) hudAccentColor else hudContentColor
                        )
                    }
                    IconButton(
                        onClick = { showTonightSheet = true },
                        modifier = Modifier.testTag("sky_tonight_button")
                    ) {
                        Icon(Icons.Rounded.NightsStay, contentDescription = stringResource(R.string.sky_tab_tonight), tint = hudContentColor)
                    }
                    IconButton(
                        onClick = { showLayersSheet = true },
                        modifier = Modifier.testTag("sky_settings_button")
                    ) {
                        Icon(Icons.Rounded.Layers, contentDescription = stringResource(R.string.sky_layers_title), tint = hudContentColor)
                    }
                }
            }

            // Active status banners (Find-It, Time-Travel offset, Align offset, or No-GPS notice)
            findTarget?.let { target ->
                val info = findTargetInfo
                val sep = info?.second ?: 99.0
                val dAz = info?.third?.first ?: 0.0
                val dAlt = info?.third?.second ?: 0.0
                val isLocked = sep <= 2.0
                val instruction = if (isLocked) {
                    "Facing ${target.englishName}"
                } else {
                    val turnDir = if (dAz >= 0.0) "right" else "left"
                    val pitchDir = if (dAlt >= 0.0) "up" else "down"
                    "Find ${target.englishName} · Turn %.0f° %s · %.0f° %s".format(abs(dAz), turnDir, abs(dAlt), pitchDir)
                }
                Surface(
                    color = if (isLocked && !isRed) Color(0xDD14532D) else hudContainerColor,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth().testTag("sky_find_banner")
                ) {
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = instruction,
                            color = hudContentColor,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(onClick = { findTarget = null }, modifier = Modifier.size(28.dp)) {
                            Icon(Icons.Rounded.Close, contentDescription = stringResource(R.string.sky_clear_find), tint = hudContentColor, modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }

            if (abs(skyAlignOffsetDeg) > 0.1 || abs(timeOffsetMs) > 60_000L || !hasRealLocation || poleFinderMode != PoleFinderMode.NONE) {
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (!hasRealLocation) {
                        HudMiniPill(
                            label = stringResource(R.string.sky_set_location_chip),
                            containerColor = hudContainerColor,
                            contentColor = hudAccentColor,
                            onClick = { showManualLocationDialog = true }
                        )
                    }
                    if (abs(skyAlignOffsetDeg) > 0.1) {
                        HudMiniPill(
                            label = "Aligned (%+.1f°) · Reset".format(skyAlignOffsetDeg),
                            containerColor = hudContainerColor,
                            contentColor = hudAccentColor,
                            onClick = { skyAlignOffsetDeg = 0.0 }
                        )
                    }
                    if (abs(timeOffsetMs) > 60_000L || isTimelapsePlaying) {
                        HudMiniPill(
                            label = if (isTimelapsePlaying) "Time-lapse ${settings.skyTimelapseSpeed.label} · Now" else "Time Travel · Now",
                            containerColor = hudContainerColor,
                            contentColor = hudAccentColor,
                            onClick = {
                                isTimelapsePlaying = false
                                timeOffsetMs = 0L
                            }
                        )
                    }
                    if (poleFinderMode != PoleFinderMode.NONE) {
                        HudMiniPill(
                            label = if (poleFinderMode == PoleFinderMode.POLARIS_NORTH) "Polaris Guide · Hide" else "Crux Guide · Hide",
                            containerColor = hudContainerColor,
                            contentColor = hudAccentColor,
                            onClick = { poleFinderMode = PoleFinderMode.NONE }
                        )
                    }
                }
            }

            arUnavailableMessage?.let { msg ->
                Surface(color = hudContainerColor, shape = RoundedCornerShape(10.dp)) {
                    Text(
                        text = msg,
                        color = hudContentColor,
                        style = MaterialTheme.typography.labelSmall,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }
        }

        // Bottom HUD Dock + Permanent Accuracy Note
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 10.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Surface(
                color = hudContainerColor,
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    HudToggleChip(
                        icon = if (viewMode == SkyViewMode.DOME) Icons.Rounded.Public else Icons.Rounded.Explore,
                        label = if (viewMode == SkyViewMode.DOME) stringResource(R.string.sky_mode_dome) else stringResource(R.string.sky_mode_look),
                        active = true,
                        accent = hudAccentColor,
                        contentColor = hudContentColor,
                        testTag = "sky_view_mode_toggle",
                        onClick = {
                            viewMode = if (viewMode == SkyViewMode.LOOK_AROUND) SkyViewMode.DOME else SkyViewMode.LOOK_AROUND
                        }
                    )
                    HudToggleChip(
                        icon = if (sensorMode) Icons.Rounded.MyLocation else Icons.Rounded.TouchApp,
                        label = if (sensorMode) stringResource(R.string.sky_mode_sensor) else stringResource(R.string.sky_mode_manual),
                        active = sensorMode,
                        accent = hudAccentColor,
                        contentColor = hudContentColor,
                        testTag = "sky_sensor_mode_toggle",
                        onClick = {
                            if (sensorMode) {
                                manualAzDeg = activeAzDeg
                                manualAltDeg = activeAltDeg
                                sensorMode = false
                            } else {
                                viewMode = SkyViewMode.LOOK_AROUND
                                sensorMode = true
                            }
                        }
                    )
                    HudToggleChip(
                        icon = Icons.Rounded.CameraAlt,
                        label = stringResource(R.string.sky_mode_ar),
                        active = isArEnabled,
                        accent = hudAccentColor,
                        contentColor = hudContentColor,
                        testTag = "sky_ar_toggle",
                        onClick = {
                            if (isArEnabled) {
                                isArEnabled = false
                            } else {
                                viewMode = SkyViewMode.LOOK_AROUND
                                requestEnableAr()
                            }
                        }
                    )
                    HudToggleChip(
                        icon = Icons.Rounded.Visibility,
                        label = stringResource(R.string.sky_mode_red),
                        active = isRed,
                        accent = hudAccentColor,
                        contentColor = hudContentColor,
                        testTag = "sky_red_mode_toggle",
                        onClick = { viewModel.setSkyNightVisionRed(!isRed) }
                    )
                    HudToggleChip(
                        icon = Icons.Rounded.AutoAwesome,
                        label = stringResource(R.string.sky_helpers_button),
                        active = poleFinderMode != PoleFinderMode.NONE,
                        accent = hudAccentColor,
                        contentColor = hudContentColor,
                        testTag = "sky_helpers_button",
                        onClick = { showHelpersSheet = true }
                    )
                    HudToggleChip(
                        icon = Icons.Rounded.LocationOn,
                        label = stringResource(R.string.sky_location_button),
                        active = manualLat != null,
                        accent = hudAccentColor,
                        contentColor = hudContentColor,
                        testTag = "sky_location_button",
                        onClick = { showManualLocationDialog = true }
                    )
                }
            }

            // Permanent accuracy disclaimer required by spec
            Text(
                text = stringResource(R.string.sky_accuracy_note),
                color = hudContentColor.copy(alpha = 0.65f),
                fontSize = 10.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp)
            )
        }
    }

    // Sheets & Dialogs
    val loadedCatalog = catalog
    if (loadedCatalog != null) {
        selectedTarget?.let { target ->
            SkyObjectDetailSheet(
                target = target,
                snapshot = snapshot,
                timeFormat = settings.timeFormat,
                isFavorite = settings.skyFavorites.contains(target.id),
                isShowingPath = pathTarget?.id == target.id,
                canAlign = target.kind == SkyProjectionAndEvents.SkyTargetKind.STAR ||
                    target.kind == SkyProjectionAndEvents.SkyTargetKind.PLANET ||
                    target.kind == SkyProjectionAndEvents.SkyTargetKind.MOON,
                onDismiss = { selectedTarget = null },
                onToggleFavorite = { viewModel.toggleSkyFavorite(target.id) },
                onFindIt = {
                    findTarget = target
                    selectedTarget = null
                    viewMode = SkyViewMode.LOOK_AROUND
                    if (!sensorMode) {
                        val hor = SkyAstronomyMath.equatorialToHorizontal(target.raHoursDate, target.decDegDate, snapshot.latDeg, snapshot.lstDeg, true)
                        manualAzDeg = hor.azimuthDeg
                        manualAltDeg = hor.altitudeDeg.coerceIn(-80.0, 85.0)
                    }
                },
                onTogglePath = {
                    pathTarget = if (pathTarget?.id == target.id) null else target
                    selectedTarget = null
                },
                onAlignToTarget = {
                    val hor = SkyAstronomyMath.equatorialToHorizontal(target.raHoursDate, target.decDegDate, snapshot.latDeg, snapshot.lstDeg, true)
                    val baseAz = if (sensorsNeeded && skyOrientation.isActive) skyOrientation.azimuthDeg else manualAzDeg
                    skyAlignOffsetDeg = SkyAstronomyMath.normalizeDeg180(hor.azimuthDeg - baseAz)
                    selectedTarget = null
                }
            )
        }

        if (showSearchSheet) {
            SkySearchSheet(
                catalog = loadedCatalog,
                snapshot = snapshot,
                onDismiss = { showSearchSheet = false },
                onSelectTarget = { target, startFinding ->
                    showSearchSheet = false
                    if (startFinding) {
                        findTarget = target
                        viewMode = SkyViewMode.LOOK_AROUND
                        if (!sensorMode) {
                            val hor = SkyAstronomyMath.equatorialToHorizontal(target.raHoursDate, target.decDegDate, snapshot.latDeg, snapshot.lstDeg, true)
                            manualAzDeg = hor.azimuthDeg
                            manualAltDeg = hor.altitudeDeg.coerceIn(-80.0, 85.0)
                        }
                    } else {
                        selectedTarget = target
                    }
                }
            )
        }

        if (showTimeSheet) {
            SkyTimeTravelSheet(
                simulatedTimeMillis = simulatedTimeMillis,
                timeOffsetMillis = timeOffsetMs,
                timeFormat = settings.timeFormat,
                isPlaying = isTimelapsePlaying,
                speed = settings.skyTimelapseSpeed,
                onDismiss = { showTimeSheet = false },
                onSetTimeMillis = { targetMs ->
                    timeOffsetMs = targetMs - realTimeTickMs
                },
                onResetToNow = {
                    isTimelapsePlaying = false
                    timeOffsetMs = 0L
                },
                onTogglePlay = { isTimelapsePlaying = !isTimelapsePlaying },
                onSelectSpeed = { viewModel.setSkyTimelapseSpeed(it) }
            )
        }

        if (showTonightSheet) {
            SkyTonightAndEventsSheet(
                catalog = loadedCatalog,
                snapshot = snapshot,
                timeFormat = settings.timeFormat,
                onDismiss = { showTonightSheet = false },
                onShowEventInSky = { eventMs, targetId ->
                    isTimelapsePlaying = false
                    timeOffsetMs = eventMs - System.currentTimeMillis()
                    showTonightSheet = false
                    SkyProjectionAndEvents.resolveTargetById(targetId, loadedCatalog, eventMs)?.let { t ->
                        findTarget = t
                        viewMode = SkyViewMode.LOOK_AROUND
                        val snapEv = buildSkyRenderSnapshot(eventMs, effectiveLat, effectiveLon)
                        val hor = SkyAstronomyMath.equatorialToHorizontal(t.raHoursDate, t.decDegDate, snapEv.latDeg, snapEv.lstDeg, true)
                        sensorMode = false
                        manualAzDeg = hor.azimuthDeg
                        manualAltDeg = hor.altitudeDeg.coerceIn(-80.0, 85.0)
                    }
                },
                onSelectTarget = { target ->
                    showTonightSheet = false
                    selectedTarget = target
                }
            )
        }

        if (showLayersSheet) {
            SkyLayersQuickSheet(
                settings = settings,
                isArEnabled = isArEnabled,
                onDismiss = { showLayersSheet = false },
                onMagnitudeLimitChanged = { viewModel.setSkyMagnitudeLimit(it) },
                onLabelDensityChanged = { viewModel.setSkyLabelDensity(it) },
                onNamesLanguageChanged = { viewModel.setSkyNamesLanguage(it) },
                onToggleNightRed = { viewModel.setSkyNightVisionRed(it) },
                onToggleAr = { enable ->
                    if (enable) {
                        showLayersSheet = false
                        viewMode = SkyViewMode.LOOK_AROUND
                        requestEnableAr()
                    } else {
                        isArEnabled = false
                    }
                },
                onToggleConstellationLines = { viewModel.setSkyShowConstellationLines(it) },
                onToggleConstellationLabels = { viewModel.setSkyShowConstellationLabels(it) },
                onToggleStarLabels = { viewModel.setSkyShowStarLabels(it) },
                onTogglePlanets = { viewModel.setSkyShowPlanets(it) },
                onToggleSunMoon = { viewModel.setSkyShowSunMoon(it) },
                onToggleDsos = { viewModel.setSkyShowDsos(it) },
                onToggleMeteorShowers = { viewModel.setSkyShowMeteorShowers(it) },
                onToggleHorizon = { viewModel.setSkyShowHorizon(it) },
                onToggleEquator = { viewModel.setSkyShowEquator(it) },
                onToggleEcliptic = { viewModel.setSkyShowEcliptic(it) },
                onToggleRaDecGrid = { viewModel.setSkyShowRaDecGrid(it) },
                onToggleAltAzGrid = { viewModel.setSkyShowAltAzGrid(it) },
                onToggleMilkyWay = { viewModel.setSkyShowMilkyWay(it) },
                onOpenFullSettings = {
                    showLayersSheet = false
                    onOpenSettings()
                }
            )
        }

        if (showHelpersSheet) {
            SkyHelpersSheet(
                catalog = loadedCatalog,
                snapshot = snapshot,
                favorites = settings.skyFavorites,
                timeFormat = settings.timeFormat,
                activePoleFinder = poleFinderMode,
                onDismiss = { showHelpersSheet = false },
                onActivatePoleFinder = { mode ->
                    poleFinderMode = mode
                    viewMode = SkyViewMode.LOOK_AROUND
                },
                onSelectTarget = { target, startFinding ->
                    showHelpersSheet = false
                    if (startFinding) {
                        findTarget = target
                        viewMode = SkyViewMode.LOOK_AROUND
                    } else {
                        selectedTarget = target
                    }
                },
                onRemoveFavorite = { viewModel.toggleSkyFavorite(it) }
            )
        }
    }

    if (showManualLocationDialog) {
        SkyManualLocationDialog(
            initialLat = effectiveLat,
            initialLon = effectiveLon,
            onDismiss = { showManualLocationDialog = false },
            onConfirm = { lat, lon ->
                manualLat = lat
                manualLon = lon
                showManualLocationDialog = false
            }
        )
    }

    if (showCameraRationaleDialog) {
        AlertDialog(
            onDismissRequest = { showCameraRationaleDialog = false },
            properties = DialogProperties(securePolicy = LocalSecureFlagPolicy.current),
            title = { Text(stringResource(R.string.sky_ar_permission_title)) },
            text = { Text(stringResource(R.string.ar_camera_rationale)) },
            confirmButton = {
                Button(
                    onClick = {
                        showCameraRationaleDialog = false
                        cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                    }
                ) {
                    Text(stringResource(R.string.allow))
                }
            },
            dismissButton = {
                TextButton(onClick = { showCameraRationaleDialog = false }) {
                    Text(stringResource(android.R.string.cancel))
                }
            }
        )
    }
}

@Composable
private fun HudMiniPill(
    label: String,
    containerColor: Color,
    contentColor: Color,
    onClick: () -> Unit
) {
    Surface(
        color = containerColor,
        shape = RoundedCornerShape(20.dp),
        modifier = Modifier.clickable(onClick = onClick)
    ) {
        Text(
            text = label,
            color = contentColor,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
        )
    }
}

@Composable
private fun HudToggleChip(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    active: Boolean,
    accent: Color,
    contentColor: Color,
    testTag: String,
    onClick: () -> Unit
) {
    Surface(
        color = if (active) accent.copy(alpha = 0.22f) else Color.Transparent,
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier
            .testTag(testTag)
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = if (active) accent else contentColor.copy(alpha = 0.78f),
                modifier = Modifier.size(18.dp)
            )
            Text(
                text = label,
                color = if (active) accent else contentColor.copy(alpha = 0.85f),
                style = MaterialTheme.typography.labelMedium,
                fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal
            )
        }
    }
}
