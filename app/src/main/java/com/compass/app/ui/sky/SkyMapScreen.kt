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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.compass.app.AppContainer
import com.compass.app.R
import com.compass.app.data.NorthMode
import com.compass.app.data.SaveBirthPersonResult
import com.compass.app.data.SkyCatalog
import com.compass.app.data.SkyCatalogRepository
import com.compass.app.data.VerticalMode
import com.compass.app.data.WaypointsLoadState
import com.compass.app.location.LocationStatus
import com.compass.app.location.rememberLocationState
import com.compass.app.sensors.CompassSensorStatus
import com.compass.app.sensors.effectiveArAlignmentDeg
import com.compass.app.sensors.rememberCompassHeading
import com.compass.app.sensors.rememberSkyOrientation
import com.compass.app.ui.CompassViewModel
import com.compass.app.ui.ar.CameraXPreviewSurface
import com.compass.app.ui.birthday.BirthdayDateTimeSheet
import com.compass.app.ui.birthday.BirthdayPlacePickerSheet
import com.compass.app.ui.birthday.BirthdaySkyAccuracyDialog
import com.compass.app.ui.birthday.BirthdaySkyBannerFormatter
import com.compass.app.ui.birthday.BirthdaySkyDetailsSheet
import com.compass.app.ui.birthday.BirthdaySkySessionState
import com.compass.app.ui.birthday.BirthdaySkySetupSheet
import com.compass.app.ui.birthday.BirthdaySkyShareBitmap
import com.compass.app.ui.birthday.BirthdaySkyShareOptions
import com.compass.app.ui.birthday.BirthdaySkyViewModel
import com.compass.app.ui.birthday.SavedBirthPeopleSheet
import com.compass.app.ui.birthday.ShareBirthdaySkyDialog
import com.compass.app.ui.birthday.formatTimeAtOffset
import com.compass.app.utils.BirthdaySkyEngine
import com.compass.app.utils.DirectionUtils
import com.compass.app.utils.EnuVec3
import com.compass.app.utils.ManualSkyCameraState
import com.compass.app.utils.PermissionManager
import com.compass.app.utils.SkyAstronomyMath
import com.compass.app.utils.SkyProjectionAndEvents
import com.compass.app.utils.SkyQuaternion
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.math.abs
import kotlin.math.acos

private const val SKY_FALLBACK_LAT_DEG = 28.6139
private const val SKY_FALLBACK_LON_DEG = 77.2090
private const val SKY_TIMELAPSE_STEP_MS = 50L
private const val SKY_REALTIME_TICK_MS = 1_000L

private val SKY_BIRTHDAY_MONTHS = listOf(
    "Jan", "Feb", "Mar", "Apr", "May", "Jun",
    "Jul", "Aug", "Sep", "Oct", "Nov", "Dec",
)

/**
 * Full Sky Map (Night Sky & Planetarium) screen, including unified Birthday Sky mode.
 *
 * - Loads bundled catalogs once on Dispatchers.IO
 * - Reuses existing compass heading + declination, location controller, and CameraX preview
 * - Supports Dome & Look-Around (stereographic), Sensor Point-at-Sky & Manual pan/zoom,
 *   Sky Align heading correction, Find-It guidance with <2 deg green lock + single haptic pulse
 *   + TalkBack announcement, 24h paths, Time Travel + Time-Lapse, Tonight & 60-day Events,
 *   Pole Finder, Favorites, Accessible above-horizon list, Night Vision Red mode,
 *   and Birthday Sky ("Sky on a date") displayed in the normal Look-Around sky view without
 *   altering the app-wide Active Location.
 */
@Composable
fun SkyMapScreen(
    viewModel: CompassViewModel,
    waypointsState: WaypointsLoadState,
    onNavigateBack: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val declinationDeg by viewModel.declinationDegrees.collectAsStateWithLifecycle()

    val birthdayVm: BirthdaySkyViewModel = viewModel(
        factory = remember(context) { AppContainer.getInstance(context).birthdaySkyViewModelFactory() },
    )
    val birthdayState by birthdayVm.uiState.collectAsStateWithLifecycle()
    val birthdayPeopleState by birthdayVm.peopleState.collectAsStateWithLifecycle()
    val birthdaySaveFeedback by birthdayVm.saveFeedback.collectAsStateWithLifecycle()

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
            birthdayVm.onGpsLocationObserved(status.latitude, status.longitude)
        }
    }

    val savedSuccessMsg = stringResource(R.string.birthday_saved_snackbar)
    val storageFullMsg = stringResource(R.string.birthday_storage_full_snackbar)
    val shareFailedMsg = stringResource(R.string.birthday_share_failed_snackbar)
    LaunchedEffect(birthdaySaveFeedback) {
        when (birthdaySaveFeedback) {
            SaveBirthPersonResult.SUCCESS -> {
                snackbarHostState.showSnackbar(savedSuccessMsg)
                birthdayVm.clearSaveFeedback()
            }
            SaveBirthPersonResult.STORAGE_FULL -> {
                snackbarHostState.showSnackbar(storageFullMsg)
                birthdayVm.clearSaveFeedback()
            }
            SaveBirthPersonResult.INVALID_INPUT -> birthdayVm.clearSaveFeedback()
            null -> Unit
        }
    }

    var birthdaySession by remember { mutableStateOf(BirthdaySkySessionState()) }
    var showBirthdaySetupSheet by remember { mutableStateOf(false) }
    var showBirthdayDateTimeSheet by remember { mutableStateOf(false) }
    var showBirthdayPlaceSheet by remember { mutableStateOf(false) }
    var showBirthdayDetailsSheet by remember { mutableStateOf(false) }
    var showBirthdaySavedPeopleSheet by remember { mutableStateOf(false) }
    var showBirthdayShareDialog by remember { mutableStateOf(false) }
    var showBirthdayAccuracyDialog by remember { mutableStateOf(false) }
    var showBirthdayMapPicker by remember { mutableStateOf(false) }
    var isBirthdayPlaceFromMap by remember { mutableStateOf(false) }

    val baseEffectiveLat = manualLat ?: lastKnownLat ?: SKY_FALLBACK_LAT_DEG
    val baseEffectiveLon = manualLon ?: lastKnownLon ?: SKY_FALLBACK_LON_DEG
    val hasRealLocation = (lastKnownLat != null && lastKnownLon != null) || (manualLat != null && manualLon != null)

    var viewMode by remember { mutableStateOf(SkyViewMode.LOOK_AROUND) }
    var sensorMode by remember(settings.skySensorModeDefault) { mutableStateOf(settings.skySensorModeDefault) }
    var isArEnabled by remember { mutableStateOf(false) }
    var showCameraRationaleDialog by remember { mutableStateOf(false) }
    var arUnavailableMessage by remember { mutableStateOf<String?>(null) }

    var manualCamera by remember { mutableStateOf(ManualSkyCameraState.fromAzAlt(180.0, 35.0)) }
    var domeNorthAzDeg by remember { mutableDoubleStateOf(180.0) }
    var fovDeg by remember { mutableDoubleStateOf(settings.skyDefaultFovDeg.toDouble()) }
    var skyAlignOffsetDeg by remember { mutableDoubleStateOf(0.0) }

    var realTimeTickMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var timeOffsetMs by remember { mutableLongStateOf(0L) }
    var isTimelapsePlaying by remember { mutableStateOf(false) }

    fun enterBirthdaySkyMode() {
        birthdaySession = birthdaySession.enter(
            currentTimeOffsetMs = timeOffsetMs,
            currentTimelapsePlaying = isTimelapsePlaying,
            currentViewMode = viewMode,
        )
        isTimelapsePlaying = false
        viewMode = SkyViewMode.LOOK_AROUND
    }

    fun exitBirthdaySkyMode() {
        val (cleared, restored) = birthdaySession.exit()
        birthdaySession = cleared
        timeOffsetMs = restored.timeOffsetMs
        isTimelapsePlaying = restored.isTimelapsePlaying
        viewMode = restored.viewMode
    }

    LaunchedEffect(isTimelapsePlaying, settings.skyTimelapseSpeed, birthdaySession.isActive) {
        if (birthdaySession.isActive) return@LaunchedEffect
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

    val liveSimulatedTimeMillis = realTimeTickMs + timeOffsetMs
    val effectiveViewMode = if (birthdaySession.isActive) SkyViewMode.LOOK_AROUND else viewMode
    val displayedTimeMillis = if (birthdaySession.isActive) birthdayState.displayedUtcMillis else liveSimulatedTimeMillis
    val displayedLat = if (birthdaySession.isActive) birthdayState.latitude else baseEffectiveLat
    val displayedLon = if (birthdaySession.isActive) birthdayState.longitude else baseEffectiveLon

    val sensorsNeeded = sensorMode && effectiveViewMode == SkyViewMode.LOOK_AROUND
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
    val effectiveDeclinationDeg = remember(declinationDeg, settings.northMode) {
        if (settings.northMode == NorthMode.TRUE_NORTH) (declinationDeg?.toDouble() ?: 0.0) else 0.0
    }
    val skyOrientation by rememberSkyOrientation(
        enabled = sensorsNeeded,
        compassAzimuthDeg = trueCompassAz,
        smoothing = settings.skySensorSmoothing,
        declinationDeg = effectiveDeclinationDeg,
    )

    val appContainer = remember(context) { AppContainer.getInstance(context.applicationContext) }
    val localArOffsetDeg = remember(settings.arAlignment, realTimeTickMs / 60_000L) {
        if (settings.arAlignment.applyToWholeCompass) {
            0.0
        } else {
            effectiveArAlignmentDeg(settings.arAlignment, appContainer.timeProvider.nowMillis()).toDouble()
        }
    }

    // Apply Sky Align + isolated AR alignment offset purely as a World-Up quaternion rotation on top of the sensor quaternion
    val alignedSensorBasis = remember(
        skyOrientation.worldQuaternion,
        skyOrientation.displayRotation,
        skyAlignOffsetDeg,
        localArOffsetDeg,
    ) {
        val alignedQuat = SkyQuaternion.fromYawClockwiseDeg(skyAlignOffsetDeg + localArOffsetDeg) *
            skyOrientation.worldQuaternion
        alignedQuat.toCameraBasisEnu(skyOrientation.displayRotation)
    }
    val activeBasis = remember(sensorsNeeded, skyOrientation.isActive, alignedSensorBasis, manualCamera) {
        if (sensorsNeeded && skyOrientation.isActive) {
            alignedSensorBasis
        } else {
            manualCamera.toBasisEnu()
        }
    }
    // Display-only HUD coordinates derived from camera basis (zenith-stable, never fed back into projection)
    val activeAzDeg = activeBasis.displayAzimuthDeg()
    val activeAltDeg = activeBasis.forward.elevationDeg()

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) {
            viewMode = SkyViewMode.LOOK_AROUND
            sensorMode = true
            isArEnabled = true
            arUnavailableMessage = null
        } else {
            isArEnabled = false
        }
    }

    fun requestEnableAr() {
        if (PermissionManager.canAccessCameraHardware(context)) {
            viewMode = SkyViewMode.LOOK_AROUND
            sensorMode = true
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

    val liveSnapshot = remember(liveSimulatedTimeMillis / 1000L, baseEffectiveLat, baseEffectiveLon) {
        buildSkyRenderSnapshot(liveSimulatedTimeMillis, baseEffectiveLat, baseEffectiveLon)
    }
    val snapshot = if (birthdaySession.isActive) {
        birthdayState.skySnapshot ?: remember(
            birthdayState.displayedUtcMillis,
            birthdayState.latitude,
            birthdayState.longitude,
            birthdayState.utcOffsetMinutes,
        ) {
            buildSkyRenderSnapshotWithDeltaT(
                timeMillis = birthdayState.displayedUtcMillis,
                latDeg = birthdayState.latitude,
                lonDeg = birthdayState.longitude,
                utcOffsetMinutes = birthdayState.utcOffsetMinutes,
            )
        }
    } else {
        liveSnapshot
    }

    val birthdayBannerText = if (birthdaySession.isActive) {
        remember(
            birthdayState.displayedUtcMillis,
            birthdayState.utcOffsetMinutes,
            birthdayState.timeUnknown,
            birthdayState.sliderOffsetMinutes,
            birthdayState.placeLabel,
            settings.timeFormat,
        ) {
            BirthdaySkyBannerFormatter.formatBanner(
                displayedUtcMillis = birthdayState.displayedUtcMillis,
                utcOffsetMinutes = birthdayState.utcOffsetMinutes,
                timeUnknown = birthdayState.timeUnknown,
                sliderOffsetMinutes = birthdayState.sliderOffsetMinutes,
                placeLabel = birthdayState.placeLabel,
                timeFormat = settings.timeFormat,
            )
        }
    } else {
        null
    }

    val pathPoints = remember(pathTarget, snapshot.latDeg, snapshot.lonDeg, snapshot.timeMillis / 60_000L) {
        pathTarget?.let { t ->
            SkyProjectionAndEvents.compute24HourPath(t, snapshot.latDeg, snapshot.lonDeg, snapshot.timeMillis)
        } ?: emptyList()
    }

    var wasAlignedToFindTarget by remember { mutableStateOf(false) }
    val findTargetInfo = remember(findTarget, snapshot, activeBasis) {
        val t = findTarget ?: return@remember null
        val hor = SkyAstronomyMath.equatorialToHorizontal(t.raHoursDate, t.decDegDate, snapshot.latDeg, snapshot.lstDeg, true)
        val targetEnu = EnuVec3.fromAzAlt(hor.azimuthDeg, hor.altitudeDeg)
        val sep = Math.toDegrees(acos(activeBasis.forward.dot(targetEnu).coerceIn(-1.0, 1.0)))
        val relativeAngles = activeBasis.relativeTargetAnglesDeg(targetEnu)
        Triple(hor, sep, relativeAngles)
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
            birthdaySession.isActive -> exitBirthdaySkyMode()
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
        if (isArEnabled && effectiveViewMode == SkyViewMode.LOOK_AROUND && PermissionManager.canAccessCameraHardware(context)) {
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
                viewMode = effectiveViewMode,
                cameraBasis = activeBasis,
                domeNorthAzDeg = domeNorthAzDeg,
                fovDeg = fovDeg,
                isArOverlay = isArEnabled && effectiveViewMode == SkyViewMode.LOOK_AROUND,
                selectedTarget = selectedTarget,
                findTarget = findTarget,
                pathPoints = pathPoints,
                poleFinderMode = poleFinderMode,
                onManualPanZoom = { dAz, dAlt, newFov ->
                    if (effectiveViewMode == SkyViewMode.DOME) {
                        domeNorthAzDeg = SkyAstronomyMath.normalizeDeg360(domeNorthAzDeg + dAz)
                    } else {
                        val baseCam = if (sensorMode && (abs(dAz) > 0.3 || abs(dAlt) > 0.3)) {
                            sensorMode = false
                            ManualSkyCameraState.fromBasis(activeBasis)
                        } else {
                            manualCamera
                        }
                        manualCamera = baseCam.pan(deltaAzDeg = dAz, deltaAltDeg = dAlt)
                    }
                    fovDeg = newFov
                },
                onObjectTapped = { tapped -> selectedTarget = tapped },
            )
        }

        SkyMapTopHud(
            settings = settings,
            activeAzDeg = activeAzDeg,
            activeAltDeg = activeAltDeg,
            simulatedTimeMillis = displayedTimeMillis,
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
            onNavigateBack = {
                if (birthdaySession.isActive) {
                    exitBirthdaySkyMode()
                } else {
                    onNavigateBack()
                }
            },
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
            birthdayBannerText = birthdayBannerText,
            onEditBirthdaySky = { showBirthdaySetupSheet = true },
            onExitBirthdaySky = ::exitBirthdaySkyMode,
            onOpenBirthdayDetails = { showBirthdayDetailsSheet = true },
            modifier = Modifier.align(Alignment.TopCenter),
        )

        SkyMapBottomDock(
            viewMode = effectiveViewMode,
            sensorMode = sensorMode,
            isArEnabled = isArEnabled,
            isRed = isRed,
            poleFinderMode = poleFinderMode,
            hasManualLocation = manualLat != null,
            hudContainerColor = hudContainerColor,
            hudContentColor = hudContentColor,
            hudAccentColor = hudAccentColor,
            onToggleViewMode = {
                if (!birthdaySession.isActive) {
                    if (viewMode == SkyViewMode.LOOK_AROUND) {
                        domeNorthAzDeg = activeBasis.displayAzimuthDeg()
                        viewMode = SkyViewMode.DOME
                    } else {
                        viewMode = SkyViewMode.LOOK_AROUND
                    }
                }
            },
            onToggleSensorMode = {
                if (sensorMode) {
                    manualCamera = ManualSkyCameraState.fromBasis(activeBasis)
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
            onOpenBirthdaySky = { showBirthdaySetupSheet = true },
            isBirthdaySkyActive = birthdaySession.isActive,
            birthdaySliderOffsetMinutes = birthdayState.sliderOffsetMinutes,
            onBirthdaySliderChange = birthdayVm::setSliderOffsetMinutes,
            modifier = Modifier.align(Alignment.BottomCenter),
        )

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(bottom = 84.dp),
        )
    }

    SkyMapSheetsHost(
        viewModel = viewModel,
        settings = settings,
        loadedCatalog = catalog,
        snapshot = snapshot,
        simulatedTimeMillis = displayedTimeMillis,
        timeOffsetMs = timeOffsetMs,
        isTimelapsePlaying = isTimelapsePlaying,
        isArEnabled = isArEnabled,
        effectiveLat = displayedLat,
        effectiveLon = displayedLon,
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
                manualCamera = ManualSkyCameraState.fromAzAlt(hor.azimuthDeg, hor.altitudeDeg.coerceIn(-90.0, 90.0))
            }
        },
        onTogglePath = { target ->
            pathTarget = if (pathTarget?.id == target.id) null else target
            selectedTarget = null
        },
        onAlignToTarget = { target ->
            val hor = SkyAstronomyMath.equatorialToHorizontal(target.raHoursDate, target.decDegDate, snapshot.latDeg, snapshot.lstDeg, true)
            val baseAz = if (sensorsNeeded && skyOrientation.isActive) {
                skyOrientation.worldQuaternion.toCameraBasisEnu(skyOrientation.displayRotation).displayAzimuthDeg()
            } else {
                manualCamera.toBasisEnu().displayAzimuthDeg()
            }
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
                    manualCamera = ManualSkyCameraState.fromAzAlt(hor.azimuthDeg, hor.altitudeDeg.coerceIn(-90.0, 90.0))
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
            if (birthdaySession.isActive) exitBirthdaySkyMode()
            isTimelapsePlaying = false
            timeOffsetMs = eventMs - System.currentTimeMillis()
            showTonightSheet = false
            catalog?.let { loadedCat ->
                SkyProjectionAndEvents.resolveTargetById(targetId, loadedCat, eventMs)?.let { t ->
                    findTarget = t
                    viewMode = SkyViewMode.LOOK_AROUND
                    val snapEv = buildSkyRenderSnapshot(eventMs, baseEffectiveLat, baseEffectiveLon)
                    val hor = SkyAstronomyMath.equatorialToHorizontal(t.raHoursDate, t.decDegDate, snapEv.latDeg, snapEv.lstDeg, true)
                    sensorMode = false
                    manualCamera = ManualSkyCameraState.fromAzAlt(hor.azimuthDeg, hor.altitudeDeg.coerceIn(-90.0, 90.0))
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

    if (showBirthdaySetupSheet) {
        BirthdaySkySetupSheet(
            uiState = birthdayState,
            settings = settings,
            isMapPointPicked = isBirthdayPlaceFromMap,
            onDismiss = { showBirthdaySetupSheet = false },
            onOpenDateTimePicker = { showBirthdayDateTimeSheet = true },
            onOpenPlacePicker = { showBirthdayPlaceSheet = true },
            onOpenMapPicker = { showBirthdayMapPicker = true },
            onOpenSavedPeople = { showBirthdaySavedPeopleSheet = true },
            onConfirmShowSky = {
                showBirthdaySetupSheet = false
                enterBirthdaySkyMode()
            },
        )
    }

    if (showBirthdayMapPicker) {
        com.compass.app.ui.common.MapLocationPickerDialog(
            initialLatitude = birthdayState.latitude,
            initialLongitude = birthdayState.longitude,
            onDismiss = { showBirthdayMapPicker = false },
            onPicked = { picked ->
                val label = picked.name?.takeIf { it.isNotBlank() }
                    ?: String.format(Locale.US, "%.4f°, %.4f°", picked.latitude, picked.longitude)
                val suggested = BirthdaySkyEngine.suggestUtcOffsetMinutes(picked.latitude, picked.longitude)
                birthdayVm.updatePlace(label, picked.latitude, picked.longitude, suggested)
                isBirthdayPlaceFromMap = true
            },
        )
    }

    if (showBirthdayDateTimeSheet) {
        BirthdayDateTimeSheet(
            initialYear = birthdayState.year,
            initialMonth1Based = birthdayState.month1Based,
            initialDay = birthdayState.day,
            initialHour = birthdayState.effectiveHour,
            initialMinute = birthdayState.effectiveMinute,
            initialTimeUnknown = birthdayState.timeUnknown,
            initialUtcOffsetMinutes = birthdayState.utcOffsetMinutes,
            isIndiaLocation = birthdayState.isIndiaLocation,
            onDismiss = { showBirthdayDateTimeSheet = false },
            onApply = birthdayVm::updateDateTimeAndOffset,
        )
    }

    if (showBirthdayPlaceSheet) {
        val waypoints = (waypointsState as? WaypointsLoadState.Ready)?.waypoints.orEmpty()
        BirthdayPlacePickerSheet(
            currentGpsLat = birthdayState.currentGpsLat,
            currentGpsLon = birthdayState.currentGpsLon,
            savedWaypoints = waypoints,
            currentLat = birthdayState.latitude,
            currentLon = birthdayState.longitude,
            onDismiss = { showBirthdayPlaceSheet = false },
            onSelectPlace = { label, lat, lon, suggestedOffset ->
                isBirthdayPlaceFromMap = false
                birthdayVm.updatePlace(label, lat, lon, suggestedOffset)
            },
        )
    }

    if (showBirthdayDetailsSheet) {
        BirthdaySkyDetailsSheet(
            uiState = birthdayState,
            settings = settings,
            canShare = catalog != null && birthdayState.skySnapshot != null,
            onDismiss = { showBirthdayDetailsSheet = false },
            onOpenSavedPeople = { showBirthdaySavedPeopleSheet = true },
            onOpenShare = { showBirthdayShareDialog = true },
            onOpenAccuracyInfo = { showBirthdayAccuracyDialog = true },
        )
    }

    if (showBirthdaySavedPeopleSheet) {
        SavedBirthPeopleSheet(
            peopleState = birthdayPeopleState,
            defaultName = birthdayState.activePersonName,
            onDismiss = { showBirthdaySavedPeopleSheet = false },
            onSaveCurrent = birthdayVm::saveCurrentAsPerson,
            onLoadPerson = { person ->
                isBirthdayPlaceFromMap = false
                birthdayVm.loadSavedPerson(person)
                showBirthdaySetupSheet = false
                enterBirthdaySkyMode()
            },
            onDeletePerson = birthdayVm::deleteSavedPerson,
            onResetCorruptedStorage = birthdayVm::resetCorruptedStorage,
        )
    }

    val shareTitle = stringResource(R.string.birthday_sky_title)
    val shareChooserTitle = stringResource(R.string.birthday_share_chooser_title)
    val shareFooter = stringResource(R.string.birthday_share_footer_label)

    if (showBirthdayShareDialog) {
        val shareDateText = String.format(
            Locale.US,
            "%d %s %d · %s · %s",
            birthdayState.day,
            SKY_BIRTHDAY_MONTHS[(birthdayState.month1Based - 1).coerceIn(0, 11)],
            birthdayState.year,
            if (birthdayState.timeUnknown) {
                "12:00?"
            } else {
                formatTimeAtOffset(birthdayState.baseUtcMillis, birthdayState.utcOffsetMinutes, settings.timeFormat)
            },
            BirthdaySkyEngine.formatUtcOffset(birthdayState.utcOffsetMinutes),
        )
        ShareBirthdaySkyDialog(
            defaultPersonName = birthdayState.activePersonName,
            onDismiss = { showBirthdayShareDialog = false },
            onConfirmShare = { hidePlaceAndCoords, includeName, personName ->
                val cat = catalog
                val snap = birthdayState.skySnapshot
                if (cat != null && snap != null) {
                    val moonLine = birthdayState.daySummary?.let {
                        "${it.moonPhaseName} (${it.moonIlluminationPercent}% lit)"
                    } ?: ""
                    val coordsStr = if (hidePlaceAndCoords) {
                        ""
                    } else {
                        String.format(
                            Locale.US,
                            "%.2f°%s, %.2f°%s",
                            abs(birthdayState.latitude),
                            if (birthdayState.latitude >= 0) "N" else "S",
                            abs(birthdayState.longitude),
                            if (birthdayState.longitude >= 0) "E" else "W",
                        )
                    }
                    scope.launch {
                        val ok = BirthdaySkyShareBitmap.renderAndShare(
                            context = context,
                            catalog = cat,
                            snapshot = snap,
                            options = BirthdaySkyShareOptions(
                                hidePlaceAndCoordinates = hidePlaceAndCoords,
                                includePersonName = includeName,
                                personName = personName,
                                dateTimeText = shareDateText,
                                placeLabel = if (hidePlaceAndCoords) "" else birthdayState.placeLabel,
                                coordinatesText = coordsStr,
                                moonSummaryLine = moonLine,
                                footerOfflineLabel = shareFooter,
                                shareTitle = shareTitle,
                                shareChooserTitle = shareChooserTitle,
                            ),
                        )
                        if (!ok) {
                            snackbarHostState.showSnackbar(shareFailedMsg)
                        }
                    }
                }
            },
        )
    }

    if (showBirthdayAccuracyDialog) {
        BirthdaySkyAccuracyDialog(onDismiss = { showBirthdayAccuracyDialog = false })
    }
}
