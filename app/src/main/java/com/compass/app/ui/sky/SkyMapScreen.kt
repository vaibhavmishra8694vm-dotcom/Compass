package com.compass.app.ui.sky

import android.Manifest
import android.os.Build
import android.view.HapticFeedbackConstants
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.compass.app.R
import com.compass.app.data.NorthMode
import com.compass.app.data.SkyCatalog
import com.compass.app.data.SkyCatalogRepository
import com.compass.app.data.VerticalMode
import com.compass.app.location.LocationStatus
import com.compass.app.location.rememberLocationState
import com.compass.app.sensors.CompassSensorStatus
import com.compass.app.sensors.rememberCompassHeading
import com.compass.app.sensors.rememberSkyOrientation
import com.compass.app.ui.CompassViewModel
import com.compass.app.ui.ar.CameraXPreviewSurface
import com.compass.app.utils.DirectionUtils
import com.compass.app.utils.PermissionManager
import com.compass.app.utils.SkyAstronomyMath
import com.compass.app.utils.SkyProjectionAndEvents
import kotlinx.coroutines.delay
import kotlin.math.abs

private const val SKY_FALLBACK_LAT_DEG = 28.6139
private const val SKY_FALLBACK_LON_DEG = 77.2090
private const val SKY_TIMELAPSE_STEP_MS = 50L
private const val SKY_REALTIME_TICK_MS = 1_000L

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
    onOpenBirthdaySky: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val view = LocalView.current
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val declinationDeg by viewModel.declinationDegrees.collectAsStateWithLifecycle()

    var catalog by remember { mutableStateOf<SkyCatalog?>(null) }
    LaunchedEffect(context) {
        catalog = SkyCatalogRepository.loadCatalog(context)
    }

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

    val effectiveLat = manualLat ?: lastKnownLat ?: SKY_FALLBACK_LAT_DEG
    val effectiveLon = manualLon ?: lastKnownLon ?: SKY_FALLBACK_LON_DEG
    val hasRealLocation = (lastKnownLat != null && lastKnownLon != null) || (manualLat != null && manualLon != null)

    var viewMode by remember { mutableStateOf(SkyViewMode.LOOK_AROUND) }
    var sensorMode by remember(settings.skySensorModeDefault) { mutableStateOf(settings.skySensorModeDefault) }
    var isArEnabled by remember { mutableStateOf(false) }
    var showCameraRationaleDialog by remember { mutableStateOf(false) }
    var arUnavailableMessage by remember { mutableStateOf<String?>(null) }

    var manualAzDeg by remember { mutableDoubleStateOf(180.0) }
    var manualAltDeg by remember { mutableDoubleStateOf(35.0) }
    var fovDeg by remember { mutableDoubleStateOf(settings.skyDefaultFovDeg.toDouble()) }
    var skyAlignOffsetDeg by remember { mutableDoubleStateOf(0.0) }

    var realTimeTickMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var timeOffsetMs by remember { mutableLongStateOf(0L) }
    var isTimelapsePlaying by remember { mutableStateOf(false) }

    LaunchedEffect(isTimelapsePlaying, settings.skyTimelapseSpeed) {
        if (isTimelapsePlaying) {
            while (true) {
                delay(SKY_TIMELAPSE_STEP_MS)
                timeOffsetMs += SKY_TIMELAPSE_STEP_MS * settings.skyTimelapseSpeed.multiplier.toLong()
                realTimeTickMs = System.currentTimeMillis()
            }
        } else {
            while (true) {
                realTimeTickMs = System.currentTimeMillis()
                delay(SKY_REALTIME_TICK_MS)
            }
        }
    }

    val simulatedTimeMillis = realTimeTickMs + timeOffsetMs

    val sensorsNeeded = sensorMode && viewMode == SkyViewMode.LOOK_AROUND
    val compassState = rememberCompassHeading(
        smoothing = settings.skySensorSmoothing,
        verticalMode = VerticalMode.ALWAYS_VERTICAL,
        interferenceWarningEnabled = settings.magneticInterferenceWarningEnabled,
        interferenceSensitivity = settings.interferenceSensitivity,
    )
    val rawCompassAz = (compassState.sensorStatus as? CompassSensorStatus.Active)?.headingDegrees
    val trueCompassAz = remember(rawCompassAz, declinationDeg, settings.northMode) {
        val decl = declinationDeg
        if (rawCompassAz == null) null
        else if (settings.northMode == NorthMode.TRUE_NORTH && decl != null) {
            DirectionUtils.normalizeAngle(rawCompassAz + decl)
        } else {
            rawCompassAz
        }
    }
    val skyOrientation by rememberSkyOrientation(
        enabled = sensorsNeeded,
        compassAzimuthDeg = trueCompassAz,
        smoothing = settings.skySensorSmoothing,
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

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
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

    var selectedTarget by remember { mutableStateOf<SkyProjectionAndEvents.SkyTarget?>(null) }
    var findTarget by remember { mutableStateOf<SkyProjectionAndEvents.SkyTarget?>(null) }
    var pathTarget by remember { mutableStateOf<SkyProjectionAndEvents.SkyTarget?>(null) }
    var poleFinderMode by remember { mutableStateOf(PoleFinderMode.NONE) }

    var showSearchSheet by remember { mutableStateOf(false) }
    var showTimeSheet by remember { mutableStateOf(false) }
    var showTonightSheet by remember { mutableStateOf(false) }
    var showLayersSheet by remember { mutableStateOf(false) }
    var showHelpersSheet by remember { mutableStateOf(false) }

    val snapshot = remember(simulatedTimeMillis / 1000L, effectiveLat, effectiveLon) {
        buildSkyRenderSnapshot(simulatedTimeMillis, effectiveLat, effectiveLon)
    }

    val pathPoints = remember(pathTarget, snapshot.latDeg, snapshot.lonDeg, snapshot.timeMillis / 60_000L) {
        pathTarget?.let { t ->
            SkyProjectionAndEvents.compute24HourPath(t, snapshot.latDeg, snapshot.lonDeg, snapshot.timeMillis)
        } ?: emptyList()
    }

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
                val feedbackConstant = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    HapticFeedbackConstants.CONFIRM
                } else {
                    HapticFeedbackConstants.VIRTUAL_KEY
                }
                runCatching { view.performHapticFeedback(feedbackConstant) }
            }
            @Suppress("DEPRECATION")
            runCatching {
                view.announceForAccessibility(context.getString(R.string.sky_facing_target, target.englishName))
            }
        } else if (sep > 3.5) {
            wasAlignedToFindTarget = false
        }
    }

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
            .background(if (isRed) Color(0xFF070000) else Color(0xFF020612)),
    ) {
        if (isArEnabled && viewMode == SkyViewMode.LOOK_AROUND && PermissionManager.canAccessCameraHardware(context)) {
            CameraXPreviewSurface(
                onCameraBound = {},
                onCameraUnavailable = { msg ->
                    isArEnabled = false
                    arUnavailableMessage = msg ?: context.getString(R.string.sky_camera_unavailable)
                },
                modifier = Modifier.fillMaxSize(),
            )
        }

        val loadedCatalog = catalog
        if (loadedCatalog == null) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    CircularProgressIndicator(color = hudAccentColor)
                    Text(
                        text = stringResource(R.string.sky_loading_catalog),
                        color = hudContentColor,
                        style = MaterialTheme.typography.bodyMedium,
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
                        manualAzDeg = activeAzDeg
                        manualAltDeg = activeAltDeg
                        sensorMode = false
                    }
                    manualAzDeg = SkyAstronomyMath.normalizeDeg360(manualAzDeg + dAz)
                    manualAltDeg = (manualAltDeg + dAlt).coerceIn(-85.0, 89.0)
                    fovDeg = newFov
                },
                onObjectTapped = { tapped -> selectedTarget = tapped },
            )
        }

        SkyMapTopHud(
            settings = settings,
            activeAzDeg = activeAzDeg,
            activeAltDeg = activeAltDeg,
            simulatedTimeMillis = simulatedTimeMillis,
            timeOffsetMs = timeOffsetMs,
            isTimelapsePlaying = isTimelapsePlaying,
            hasRealLocation = hasRealLocation,
            skyAlignOffsetDeg = skyAlignOffsetDeg,
            poleFinderMode = poleFinderMode,
            findTarget = findTarget,
            findTargetInfo = findTargetInfo,
            arUnavailableMessage = arUnavailableMessage,
            hudContainerColor = hudContainerColor,
            hudContentColor = hudContentColor,
            hudAccentColor = hudAccentColor,
            onNavigateBack = onNavigateBack,
            onOpenSearch = { showSearchSheet = true },
            onOpenTime = { showTimeSheet = true },
            onOpenTonight = { showTonightSheet = true },
            onOpenLayers = { showLayersSheet = true },
            onClearFindTarget = { findTarget = null },
            onOpenManualLocation = { showManualLocationDialog = true },
            onResetAlignOffset = { skyAlignOffsetDeg = 0.0 },
            onResetTimeToNow = {
                isTimelapsePlaying = false
                timeOffsetMs = 0L
            },
            onClearPoleFinder = { poleFinderMode = PoleFinderMode.NONE },
            modifier = Modifier.align(Alignment.TopCenter),
        )

        SkyMapBottomDock(
            viewMode = viewMode,
            sensorMode = sensorMode,
            isArEnabled = isArEnabled,
            isRed = isRed,
            poleFinderMode = poleFinderMode,
            hasManualLocation = manualLat != null,
            hudContainerColor = hudContainerColor,
            hudContentColor = hudContentColor,
            hudAccentColor = hudAccentColor,
            onToggleViewMode = {
                viewMode = if (viewMode == SkyViewMode.LOOK_AROUND) SkyViewMode.DOME else SkyViewMode.LOOK_AROUND
            },
            onToggleSensorMode = {
                if (sensorMode) {
                    manualAzDeg = activeAzDeg
                    manualAltDeg = activeAltDeg
                    sensorMode = false
                } else {
                    viewMode = SkyViewMode.LOOK_AROUND
                    sensorMode = true
                }
            },
            onToggleAr = {
                if (isArEnabled) {
                    isArEnabled = false
                } else {
                    viewMode = SkyViewMode.LOOK_AROUND
                    requestEnableAr()
                }
            },
            onToggleRedMode = { viewModel.setSkyNightVisionRed(!isRed) },
            onOpenHelpers = { showHelpersSheet = true },
            onOpenLocation = { showManualLocationDialog = true },
            onOpenBirthdaySky = onOpenBirthdaySky,
            modifier = Modifier.align(Alignment.BottomCenter),
        )
    }

    SkyMapSheetsHost(
        viewModel = viewModel,
        settings = settings,
        loadedCatalog = catalog,
        snapshot = snapshot,
        simulatedTimeMillis = simulatedTimeMillis,
        timeOffsetMs = timeOffsetMs,
        isTimelapsePlaying = isTimelapsePlaying,
        isArEnabled = isArEnabled,
        effectiveLat = effectiveLat,
        effectiveLon = effectiveLon,
        poleFinderMode = poleFinderMode,
        selectedTarget = selectedTarget,
        pathTarget = pathTarget,
        showSearchSheet = showSearchSheet,
        showTimeSheet = showTimeSheet,
        showTonightSheet = showTonightSheet,
        showLayersSheet = showLayersSheet,
        showHelpersSheet = showHelpersSheet,
        showManualLocationDialog = showManualLocationDialog,
        showCameraRationaleDialog = showCameraRationaleDialog,
        onDismissSelected = { selectedTarget = null },
        onFindFromDetail = { target ->
            findTarget = target
            selectedTarget = null
            viewMode = SkyViewMode.LOOK_AROUND
            if (!sensorMode) {
                val hor = SkyAstronomyMath.equatorialToHorizontal(target.raHoursDate, target.decDegDate, snapshot.latDeg, snapshot.lstDeg, true)
                manualAzDeg = hor.azimuthDeg
                manualAltDeg = hor.altitudeDeg.coerceIn(-80.0, 85.0)
            }
        },
        onTogglePath = { target ->
            pathTarget = if (pathTarget?.id == target.id) null else target
            selectedTarget = null
        },
        onAlignToTarget = { target ->
            val hor = SkyAstronomyMath.equatorialToHorizontal(target.raHoursDate, target.decDegDate, snapshot.latDeg, snapshot.lstDeg, true)
            val baseAz = if (sensorsNeeded && skyOrientation.isActive) skyOrientation.azimuthDeg else manualAzDeg
            skyAlignOffsetDeg = SkyAstronomyMath.normalizeDeg180(hor.azimuthDeg - baseAz)
            selectedTarget = null
        },
        onDismissSearch = { showSearchSheet = false },
        onSelectFromSearch = { target, startFinding ->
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
        },
        onDismissTime = { showTimeSheet = false },
        onSetTimeMillis = { targetMs -> timeOffsetMs = targetMs - realTimeTickMs },
        onResetTimeToNow = {
            isTimelapsePlaying = false
            timeOffsetMs = 0L
        },
        onToggleTimelapse = { isTimelapsePlaying = !isTimelapsePlaying },
        onDismissTonight = { showTonightSheet = false },
        onShowEventInSky = { eventMs, targetId ->
            isTimelapsePlaying = false
            timeOffsetMs = eventMs - System.currentTimeMillis()
            showTonightSheet = false
            catalog?.let { loadedCat ->
                SkyProjectionAndEvents.resolveTargetById(targetId, loadedCat, eventMs)?.let { t ->
                    findTarget = t
                    viewMode = SkyViewMode.LOOK_AROUND
                    val snapEv = buildSkyRenderSnapshot(eventMs, effectiveLat, effectiveLon)
                    val hor = SkyAstronomyMath.equatorialToHorizontal(t.raHoursDate, t.decDegDate, snapEv.latDeg, snapEv.lstDeg, true)
                    sensorMode = false
                    manualAzDeg = hor.azimuthDeg
                    manualAltDeg = hor.altitudeDeg.coerceIn(-80.0, 85.0)
                }
            }
        },
        onSelectFromTonight = { target ->
            showTonightSheet = false
            selectedTarget = target
        },
        onDismissLayers = { showLayersSheet = false },
        onToggleArFromLayers = { enable ->
            if (enable) {
                showLayersSheet = false
                viewMode = SkyViewMode.LOOK_AROUND
                requestEnableAr()
            } else {
                isArEnabled = false
            }
        },
        onOpenFullSettings = {
            showLayersSheet = false
            onOpenSettings()
        },
        onDismissHelpers = { showHelpersSheet = false },
        onActivatePoleFinder = { mode ->
            poleFinderMode = mode
            viewMode = SkyViewMode.LOOK_AROUND
        },
        onSelectFromHelpers = { target, startFinding ->
            showHelpersSheet = false
            if (startFinding) {
                findTarget = target
                viewMode = SkyViewMode.LOOK_AROUND
            } else {
                selectedTarget = target
            }
        },
        onDismissManualLocation = { showManualLocationDialog = false },
        onConfirmManualLocation = { lat, lon ->
            manualLat = lat
            manualLon = lon
            showManualLocationDialog = false
        },
        onDismissCameraRationale = { showCameraRationaleDialog = false },
        onConfirmCameraPermission = {
            showCameraRationaleDialog = false
            cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
        },
    )
}
