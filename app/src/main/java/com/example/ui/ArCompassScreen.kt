package com.example.ui

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.hardware.camera2.CameraCharacteristics
import androidx.annotation.OptIn
import androidx.camera.camera2.interop.Camera2CameraInfo
import androidx.camera.camera2.interop.ExperimentalCamera2Interop
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.Mosque
import androidx.compose.material.icons.outlined.NightsStay
import androidx.compose.material.icons.outlined.NoPhotography
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material.icons.outlined.Route
import androidx.compose.material.icons.outlined.WbSunny
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.example.BuildConfig
import com.example.R
import com.example.data.AppSettings
import com.example.data.HapticStrength
import com.example.data.NorthMode
import com.example.data.VerticalMode
import com.example.data.Waypoint
import com.example.location.LocationStatus
import com.example.sensors.CompassSensorStatus
import com.example.sensors.SensorAccuracy
import com.example.sensors.rememberCompassHeading
import com.example.ui.components.ArMarkerItem
import com.example.ui.components.ArOverlayHud
import com.example.ui.components.ArSunArcSample
import com.example.ui.theme.qiblaAccentColor
import com.example.ui.theme.semanticGoodColors
import com.example.utils.AppErrorReporter
import com.example.utils.ArProjectionUtils
import com.example.utils.BacktrackGuide
import com.example.utils.CelestialPosition
import com.example.utils.DirectionUtils
import com.example.utils.Formatters
import com.example.utils.GeoUtils
import com.example.utils.LocalPermissionRevision
import com.example.utils.PermissionManager
import com.example.utils.PermissionState
import com.example.utils.QiblaUtils
import com.example.utils.SunMoonUtils
import com.example.utils.findActivity
import java.util.Calendar
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

private data class ArCelestialSnapshot(
    val sunPosition: CelestialPosition,
    val moonPosition: CelestialPosition,
    val hourlySunSamples: List<Pair<CelestialPosition, String>>,
)

/**
 * Augmented Reality (AR) camera compass screen:
 * - Requests CAMERA permission at runtime only when this tab opens, with clear privacy rationale.
 * - Binds only CameraX Preview (no frame analysis, image capture, or video recording).
 * - Unbinds camera immediately when paused, stopped, or when switching away from the tab.
 * - Uses the upright (back-camera) heading and respects True/Magnetic North settings.
 */
@Composable
fun ArCompassScreen(
    isDarkTheme: Boolean,
    settings: AppSettings,
    isQiblaEnabled: Boolean,
    isSunMoonEnabled: Boolean,
    declinationDegrees: Float?,
    targetWaypoint: Waypoint?,
    lockedBearingDegrees: Float?,
    locationStatus: LocationStatus,
    backtrackGuideState: BacktrackGuideSessionState? = null,
    onRequestLocation: () -> Unit,
    onToggleQibla: () -> Unit,
    onToggleSunMoon: () -> Unit,
    onAccuracyUpdated: (SensorAccuracy) -> Unit,
    onHeadingObserved: (Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val appContext = remember(context) { context.applicationContext }
    val activity = remember(context) { context.findActivity() }
    val lifecycleOwner = LocalLifecycleOwner.current
    val haptic = LocalHapticFeedback.current
    val permissionManager = remember(appContext) { PermissionManager(appContext) }

    val localRevision = LocalPermissionRevision.current
    val globalRevision by PermissionManager.permissionRevision.collectAsStateWithLifecycle()

    val hasCameraFeature = remember(appContext) {
        PermissionManager.hasCameraHardware(appContext)
    }
    var hasRequestedCameraBefore by remember { mutableStateOf(false) }
    var cameraPermissionState by remember {
        mutableStateOf(
            PermissionManager.getCameraPermissionState(
                context = appContext,
                activity = activity,
                hasRequestedBefore = false,
            )
        )
    }
    var cameraUnavailable by remember { mutableStateOf(!hasCameraFeature) }
    var cameraErrorDetail by remember { mutableStateOf<String?>(null) }

    fun evaluateCameraPermission() {
        val granted = runCatching {
            ContextCompat.checkSelfPermission(
                appContext,
                Manifest.permission.CAMERA,
            ) == PackageManager.PERMISSION_GRANTED
        }.getOrDefault(false)
        permissionManager.onCameraPermissionResult(granted = granted, activity = activity)
        cameraPermissionState = if (granted) {
            PermissionState.Granted
        } else if (hasRequestedCameraBefore) {
            PermissionState.Denied
        } else {
            PermissionManager.getCameraPermissionState(
                context = appContext,
                activity = activity,
                hasRequestedBefore = false,
            )
        }
    }

    // Re-evaluate ContextCompat.checkSelfPermission whenever permissionRevision updates
    LaunchedEffect(localRevision, globalRevision) {
        if (localRevision > 0 || globalRevision > 0 || hasRequestedCameraBefore) {
            evaluateCameraPermission()
        }
    }

    // Re-check camera permission if returning from system settings or permission dialog
    DisposableEffect(lifecycleOwner, appContext, activity) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                evaluateCameraPermission()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            runCatching { lifecycleOwner.lifecycle.removeObserver(observer) }
        }
    }

    if (cameraUnavailable) {
        val baseSubtitle = stringResource(R.string.ar_camera_unavailable_subtitle)
        val debugDetail = cameraErrorDetail
        val effectiveSubtitle = if (BuildConfig.DEBUG && !debugDetail.isNullOrBlank()) {
            "$baseSubtitle ($debugDetail)"
        } else {
            baseSubtitle
        }
        ArStatusPromptCard(
            icon = Icons.Outlined.NoPhotography,
            title = stringResource(R.string.ar_camera_unavailable_title),
            subtitle = effectiveSubtitle,
            rationale = null,
            buttonLabel = null,
            onAction = null,
            isOutlinedAction = false,
            testTagPrefix = "ar_unavailable",
            modifier = modifier,
        )
        return
    }

    if (cameraPermissionState !is PermissionState.Granted) {
        val isDeniedState = cameraPermissionState is PermissionState.Denied && hasRequestedCameraBefore
        ArStatusPromptCard(
            icon = Icons.Outlined.PhotoCamera,
            title = if (isDeniedState) {
                stringResource(R.string.ar_permission_denied_title)
            } else {
                stringResource(R.string.ar_permission_title)
            },
            subtitle = if (isDeniedState) {
                stringResource(R.string.ar_permission_denied_subtitle)
            } else {
                null
            },
            rationale = stringResource(R.string.ar_camera_rationale),
            buttonLabel = if (isDeniedState) {
                stringResource(R.string.ar_retry_camera_button)
            } else {
                stringResource(R.string.ar_allow_camera_button)
            },
            onAction = {
                hasRequestedCameraBefore = true
                val currentActivity = context.findActivity() ?: activity
                if (currentActivity == null || currentActivity.isFinishing || currentActivity.isDestroyed) {
                    cameraErrorDetail = "Activity unavailable"
                    cameraUnavailable = true
                } else {
                    try {
                        ActivityCompat.requestPermissions(
                            currentActivity,
                            arrayOf(Manifest.permission.CAMERA),
                            PermissionManager.REQUEST_CODE_CAMERA,
                        )
                    } catch (err: Throwable) {
                        val detail = AppErrorReporter.recordError("CameraPermissionLaunch", err)
                        cameraErrorDetail = detail
                        cameraUnavailable = true
                    }
                }
            },
            isOutlinedAction = isDeniedState,
            testTagPrefix = if (isDeniedState) "ar_denied" else "ar_rationale",
            modifier = modifier,
        )
        return
    }

    // Force upright back-camera coordinate remapping while on the AR camera tab
    val headingState = rememberCompassHeading(
        smoothing = settings.headingSmoothing,
        verticalMode = VerticalMode.ALWAYS_VERTICAL,
        interferenceWarningEnabled = settings.magneticInterferenceWarningEnabled,
        interferenceSensitivity = settings.interferenceSensitivity,
    )
    val activeSensor = headingState.sensorStatus as? CompassSensorStatus.Active

    LaunchedEffect(activeSensor?.accuracy) {
        activeSensor?.accuracy?.let(onAccuracyUpdated)
    }

    val decl = declinationDegrees
    val isTrueNorthActive = settings.northMode == NorthMode.TRUE_NORTH && decl != null
    val activeHeading = activeSensor?.let { active ->
        if (isTrueNorthActive && decl != null) {
            DirectionUtils.normalizeAngle(active.headingDegrees + decl)
        } else {
            active.headingDegrees
        }
    }
    val trueNorthHeading = activeSensor?.let { active ->
        if (decl != null) {
            DirectionUtils.normalizeAngle(active.headingDegrees + decl)
        } else {
            active.headingDegrees
        }
    }

    LaunchedEffect(activeHeading) {
        if (activeHeading != null) {
            onHeadingObserved(activeHeading)
        }
    }

    fun toDialAzimuth(trueAzimuthDeg: Double): Float =
        if (isTrueNorthActive || decl == null) {
            DirectionUtils.normalizeAngle(trueAzimuthDeg.toFloat())
        } else {
            DirectionUtils.normalizeAngle(trueAzimuthDeg.toFloat() - decl)
        }

    val locationGranted = locationStatus as? LocationStatus.Granted

    // Compute Sun, Moon, and hourly solar arc positions every 30s while visible
    var celestialSnapshot by remember { mutableStateOf<ArCelestialSnapshot?>(null) }
    LaunchedEffect(
        isSunMoonEnabled,
        settings.showSunMoonMarkers,
        locationGranted?.latitude,
        locationGranted?.longitude,
        lifecycleOwner,
    ) {
        if (!isSunMoonEnabled || !settings.showSunMoonMarkers || locationGranted == null) {
            celestialSnapshot = null
        } else {
            lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
                while (true) {
                    runCatching {
                        val now = System.currentTimeMillis()
                        val sunPos = SunMoonUtils.sunPosition(locationGranted.latitude, locationGranted.longitude, now)
                        val moonPos = SunMoonUtils.moonPosition(locationGranted.latitude, locationGranted.longitude, now)
                        val arc = computeDailyHourlySunArc(
                            latitude = locationGranted.latitude,
                            longitude = locationGranted.longitude,
                            nowMillis = now,
                        )
                        celestialSnapshot = ArCelestialSnapshot(
                            sunPosition = sunPos,
                            moonPosition = moonPos,
                            hourlySunSamples = arc,
                        )
                    }.onFailure { err ->
                        AppErrorReporter.recordError("ArCelestial", err)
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

    val currentCelestial = celestialSnapshot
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
    val backtrackGuidance = backtrackGuideState?.guidance
    val backtrackBearingTrue = backtrackGuidance?.takeIf { !it.hasArrived }?.bearingDegrees
    val backtrackBearingOnDial = backtrackBearingTrue?.let { toDialAzimuth(it) }
    val sunAzimuthOnDial = if (isSunMoonEnabled && settings.showSunMoonMarkers && currentCelestial != null) {
        toDialAzimuth(currentCelestial.sunPosition.azimuthDegrees)
    } else {
        null
    }
    val moonAzimuthOnDial = if (isSunMoonEnabled && settings.showSunMoonMarkers && currentCelestial != null) {
        toDialAzimuth(currentCelestial.moonPosition.azimuthDegrees)
    } else {
        null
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

    // Single haptic pulse when entering tolerance of Qibla, Target, or Backtrack target
    var wasFacingQibla by remember { mutableStateOf(false) }
    LaunchedEffect(isFacingQibla, isQiblaEnabled, settings.hapticStrength) {
        if (isQiblaEnabled && isFacingQibla && !wasFacingQibla && alignmentHapticType != null) {
            haptic.performHapticFeedback(alignmentHapticType)
        }
        wasFacingQibla = isQiblaEnabled && isFacingQibla
    }
    var wasFacingTarget by remember(targetWaypoint?.id) { mutableStateOf(false) }
    LaunchedEffect(isFacingTarget, targetWaypoint?.id, settings.hapticStrength) {
        val hasTarget = targetWaypoint != null
        if (hasTarget && isFacingTarget && !wasFacingTarget && alignmentHapticType != null) {
            haptic.performHapticFeedback(alignmentHapticType)
        }
        wasFacingTarget = hasTarget && isFacingTarget
    }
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
    var lastBacktrackPulseCount by remember { mutableIntStateOf(backtrackReachedCount + backtrackArrivedCount) }
    LaunchedEffect(backtrackReachedCount, backtrackArrivedCount, settings.backtrackWaypointHapticsEnabled, settings.hapticStrength) {
        val total = backtrackReachedCount + backtrackArrivedCount
        if (total > lastBacktrackPulseCount && settings.backtrackWaypointHapticsEnabled && settings.hapticStrength != HapticStrength.OFF) {
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        }
        lastBacktrackPulseCount = total
    }

    val qiblaColor = qiblaAccentColor(isDarkTheme = true, isAligned = isFacingQibla)
    val targetColor = if (isFacingTarget) semanticGoodColors(true).second else Color(0xFF38BDF8)
    val backtrackColor = if (isFacingBacktrack) semanticGoodColors(true).second else Color(0xFFF59E0B)
    val qiblaLabel = stringResource(R.string.qibla_toggle_label)
    val backtrackLabel = stringResource(R.string.backtrack_ar_marker_label)
    val sunLabel = stringResource(R.string.sun_label)
    val moonLabel = stringResource(R.string.moon_label)

    val markers = remember(
        qiblaBearingOnDial,
        qiblaDistanceKm,
        isFacingQibla,
        qiblaColor,
        sunAzimuthOnDial,
        moonAzimuthOnDial,
        currentCelestial,
        targetWaypoint,
        targetBearingOnDial,
        targetDistanceMeters,
        isFacingTarget,
        targetColor,
        backtrackGuidance,
        backtrackBearingOnDial,
        isFacingBacktrack,
        backtrackColor,
        backtrackLabel,
        settings.distanceUnit,
        qiblaLabel,
        sunLabel,
        moonLabel,
    ) {
        buildList {
            if (backtrackGuidance != null && !backtrackGuidance.hasArrived && backtrackBearingOnDial != null) {
                add(
                    ArMarkerItem(
                        id = "backtrack",
                        label = backtrackLabel,
                        subtitle = Formatters.formatWaypointDistance(
                            backtrackGuidance.distanceToTargetMeters,
                            settings.distanceUnit,
                        ),
                        bearingOnDialDegrees = backtrackBearingOnDial,
                        altitudeDegrees = null,
                        color = backtrackColor,
                        icon = Icons.Outlined.Route,
                        isAligned = isFacingBacktrack,
                    )
                )
            }
            if (targetWaypoint != null && targetBearingOnDial != null) {
                val distLabel = targetDistanceMeters?.let {
                    Formatters.formatWaypointDistance(it, settings.distanceUnit)
                }
                add(
                    ArMarkerItem(
                        id = "target",
                        label = targetWaypoint.name,
                        subtitle = distLabel,
                        bearingOnDialDegrees = targetBearingOnDial,
                        altitudeDegrees = null,
                        color = targetColor,
                        icon = Icons.Outlined.Flag,
                        isAligned = isFacingTarget,
                    )
                )
            }
            if (qiblaBearingOnDial != null) {
                val distLabel = qiblaDistanceKm?.let {
                    Formatters.formatDistance(it, settings.distanceUnit)
                }
                add(
                    ArMarkerItem(
                        id = "qibla",
                        label = qiblaLabel,
                        subtitle = distLabel,
                        bearingOnDialDegrees = qiblaBearingOnDial,
                        altitudeDegrees = null,
                        color = qiblaColor,
                        icon = Icons.Outlined.Mosque,
                        isAligned = isFacingQibla,
                    )
                )
            }
            if (sunAzimuthOnDial != null && currentCelestial != null) {
                add(
                    ArMarkerItem(
                        id = "sun",
                        label = sunLabel,
                        subtitle = "${currentCelestial.sunPosition.altitudeDegrees.roundToInt()}°",
                        bearingOnDialDegrees = sunAzimuthOnDial,
                        altitudeDegrees = currentCelestial.sunPosition.altitudeDegrees.toFloat(),
                        color = Color(0xFFFBBF24),
                        icon = Icons.Outlined.WbSunny,
                    )
                )
            }
            if (moonAzimuthOnDial != null && currentCelestial != null) {
                add(
                    ArMarkerItem(
                        id = "moon",
                        label = moonLabel,
                        subtitle = "${currentCelestial.moonPosition.altitudeDegrees.roundToInt()}°",
                        bearingOnDialDegrees = moonAzimuthOnDial,
                        altitudeDegrees = currentCelestial.moonPosition.altitudeDegrees.toFloat(),
                        color = Color(0xFF93C5FD),
                        icon = Icons.Outlined.NightsStay,
                    )
                )
            }
        }
    }

    val sunArcSamples = remember(currentCelestial, settings.showSunMoonMarkers, isTrueNorthActive, decl) {
        if (!settings.showSunMoonMarkers) {
            emptyList()
        } else {
            currentCelestial?.hourlySunSamples?.map { (pos, label) ->
                ArSunArcSample(
                    azimuthOnDialDegrees = toDialAzimuth(pos.azimuthDegrees),
                    altitudeDegrees = pos.altitudeDegrees.toFloat(),
                    hourLabel = label,
                )
            } ?: emptyList()
        }
    }

    var horizontalFovDeg by remember { mutableFloatStateOf(ArProjectionUtils.DEFAULT_HORIZONTAL_FOV_DEG) }
    var verticalFovDeg by remember { mutableFloatStateOf(ArProjectionUtils.DEFAULT_VERTICAL_FOV_DEG) }
    var previewWidthPx by remember { mutableIntStateOf(0) }
    var previewHeightPx by remember { mutableIntStateOf(0) }
    var activeCamera by remember { mutableStateOf<Camera?>(null) }

    // Recompute camera FOV whenever the bound camera or PreviewView dimensions change
    LaunchedEffect(activeCamera, previewWidthPx, previewHeightPx) {
        val cam = activeCamera
        if (cam != null && previewWidthPx > 0 && previewHeightPx > 0) {
            val (hFov, vFov) = extractCameraFovDegrees(
                camera = cam,
                viewWidthPx = previewWidthPx.toFloat(),
                viewHeightPx = previewHeightPx.toFloat(),
            )
            horizontalFovDeg = hFov
            verticalFovDeg = vFov
        }
    }

    val previewDescription = stringResource(R.string.ar_preview_description)
    var isPreviewReady by remember { mutableStateOf(false) }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black)
            .onSizeChanged {
                previewWidthPx = it.width
                previewHeightPx = it.height
            }
            .semantics { contentDescription = previewDescription },
    ) {
        CameraXPreviewSurface(
            onCameraBound = { camera ->
                activeCamera = camera
                isPreviewReady = true
            },
            onCameraUnavailable = { reason ->
                cameraErrorDetail = reason
                cameraUnavailable = true
            },
            modifier = Modifier
                .fillMaxSize()
                .testTag("ar_camera_preview"),
        )

        if (!isPreviewReady) {
            Column(
                modifier = Modifier.align(Alignment.Center),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                CircularProgressIndicator(color = Color.White, strokeWidth = 2.5.dp)
                Text(
                    text = stringResource(R.string.ar_camera_initializing),
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White.copy(alpha = 0.8f),
                )
            }
        }

        val needsLocation = locationGranted == null &&
            (isQiblaEnabled || isSunMoonEnabled || targetWaypoint != null || backtrackGuideState != null)

        ArOverlayHud(
            headingDegrees = activeHeading,
            cameraPitchDegrees = activeSensor?.cameraPitchDegrees ?: 0f,
            horizontalFovDegrees = horizontalFovDeg,
            verticalFovDegrees = verticalFovDeg,
            isTrueNorthActive = isTrueNorthActive,
            isQiblaEnabled = isQiblaEnabled,
            isSunMoonEnabled = isSunMoonEnabled,
            qiblaBearingOnDialDegrees = qiblaBearingOnDial,
            isFacingQibla = isFacingQibla,
            qiblaMarkerColor = qiblaColor,
            sunAzimuthOnDialDegrees = sunAzimuthOnDial,
            isSunAboveHorizon = (currentCelestial?.sunPosition?.altitudeDegrees ?: 0.0) > 0.0,
            moonAzimuthOnDialDegrees = moonAzimuthOnDial,
            isMoonAboveHorizon = (currentCelestial?.moonPosition?.altitudeDegrees ?: 0.0) > 0.0,
            targetBearingOnDialDegrees = targetBearingOnDial,
            isFacingTarget = isFacingTarget,
            targetMarkerColor = targetColor,
            backtrackBearingOnDialDegrees = backtrackBearingOnDial,
            isFacingBacktrack = isFacingBacktrack,
            backtrackMarkerColor = backtrackColor,
            lockedBearingDegrees = lockedBearingDegrees,
            markers = markers,
            sunArcSamples = sunArcSamples,
            needsLocationForOverlays = needsLocation,
            onToggleQibla = onToggleQibla,
            onToggleSunMoon = onToggleSunMoon,
            onRequestLocation = onRequestLocation,
        )
    }
}

/**
 * Lifecycle-aware CameraX preview surface that binds ONLY [Preview] (zero frame capture,
 * recording, or image analysis), binds once per active lifecycle session, and explicitly
 * unbinds when the screen is not visible or disposed.
 */
@Composable
internal fun CameraXPreviewSurface(
    onCameraBound: (Camera) -> Unit,
    onCameraUnavailable: (String?) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val appContext = remember(context) { context.applicationContext }
    val lifecycleOwner = LocalLifecycleOwner.current
    val previewView = remember(context) {
        runCatching {
            PreviewView(context).apply {
                scaleType = PreviewView.ScaleType.FILL_CENTER
                implementationMode = PreviewView.ImplementationMode.COMPATIBLE
            }
        }.onFailure { err ->
            AppErrorReporter.recordError("CameraPreviewView", err)
        }.getOrNull()
    }

    if (previewView == null) {
        LaunchedEffect(Unit) {
            onCameraUnavailable("PreviewView unavailable")
        }
        return
    }

    DisposableEffect(appContext, lifecycleOwner, previewView) {
        if (!PermissionManager.canAccessCameraHardware(appContext)) {
            onDispose { }
        } else {
            var cameraProvider: ProcessCameraProvider? = null
            var isBound = false
            var disposed = false

            fun bindPreviewOnce(provider: ProcessCameraProvider) {
                if (disposed || isBound) return
                if (!lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) {
                    return
                }
                if (!PermissionManager.canAccessCameraHardware(appContext)) return

                try {
                    val selector = CameraSelector.DEFAULT_BACK_CAMERA
                    if (!provider.hasCamera(selector)) {
                        onCameraUnavailable("Back camera not found")
                        return
                    }
                    val preview = Preview.Builder().build().also {
                        it.surfaceProvider = previewView.surfaceProvider
                    }
                    provider.unbindAll()
                    val camera = provider.bindToLifecycle(lifecycleOwner, selector, preview)
                    isBound = true
                    onCameraBound(camera)
                } catch (err: Throwable) {
                    isBound = false
                    val detail = AppErrorReporter.recordError("CameraBind", err)
                    onCameraUnavailable(detail)
                }
            }

            fun unbindPreview(provider: ProcessCameraProvider?) {
                if (provider == null) return
                try {
                    if (isBound) {
                        isBound = false
                        provider.unbindAll()
                    }
                } catch (err: Throwable) {
                    AppErrorReporter.recordError("CameraUnbind", err)
                }
            }

            val observer = LifecycleEventObserver { _, event ->
                val provider = cameraProvider ?: return@LifecycleEventObserver
                when (event) {
                    Lifecycle.Event.ON_START, Lifecycle.Event.ON_RESUME -> bindPreviewOnce(provider)
                    Lifecycle.Event.ON_STOP -> unbindPreview(provider)
                    else -> Unit
                }
            }
            lifecycleOwner.lifecycle.addObserver(observer)

            try {
                val mainExecutor = ContextCompat.getMainExecutor(appContext)
                val providerFuture = ProcessCameraProvider.getInstance(appContext)
                providerFuture.addListener(
                    {
                        if (disposed) return@addListener
                        try {
                            val provider = providerFuture.get()
                            cameraProvider = provider
                            bindPreviewOnce(provider)
                        } catch (err: Throwable) {
                            val detail = AppErrorReporter.recordError("CameraProviderGet", err)
                            onCameraUnavailable(detail)
                        }
                    },
                    mainExecutor,
                )
            } catch (err: Throwable) {
                val detail = AppErrorReporter.recordError("CameraProviderInit", err)
                onCameraUnavailable(detail)
            }

            onDispose {
                disposed = true
                runCatching { lifecycleOwner.lifecycle.removeObserver(observer) }
                runCatching { cameraProvider?.unbindAll() }
                isBound = false
            }
        }
    }

    AndroidView(
        factory = { previewView },
        modifier = modifier,
    )
}

@OptIn(ExperimentalCamera2Interop::class)
private fun extractCameraFovDegrees(
    camera: Camera,
    viewWidthPx: Float,
    viewHeightPx: Float,
): Pair<Float, Float> {
    return try {
        val camera2Info = Camera2CameraInfo.from(camera.cameraInfo)
        val focalLengths = camera2Info.getCameraCharacteristic(CameraCharacteristics.LENS_INFO_AVAILABLE_FOCAL_LENGTHS)
        val physicalSize = camera2Info.getCameraCharacteristic(CameraCharacteristics.SENSOR_INFO_PHYSICAL_SIZE)
        val sensorOrientation = camera2Info.getCameraCharacteristic(CameraCharacteristics.SENSOR_ORIENTATION) ?: 90
        val focalMm = focalLengths?.firstOrNull() ?: 0f
        val widthMm = physicalSize?.width ?: 0f
        val heightMm = physicalSize?.height ?: 0f
        ArProjectionUtils.computeEffectiveFovDegrees(
            sensorWidthMm = widthMm,
            sensorHeightMm = heightMm,
            focalLengthMm = focalMm,
            viewWidthPx = viewWidthPx,
            viewHeightPx = viewHeightPx,
            sensorOrientationDeg = sensorOrientation,
        )
    } catch (_: Exception) {
        ArProjectionUtils.DEFAULT_HORIZONTAL_FOV_DEG to ArProjectionUtils.DEFAULT_VERTICAL_FOV_DEG
    }
}

private fun computeDailyHourlySunArc(
    latitude: Double,
    longitude: Double,
    nowMillis: Long,
): List<Pair<CelestialPosition, String>> {
    val cal = Calendar.getInstance().apply {
        timeInMillis = nowMillis
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }
    return (0..23).map { hour ->
        cal.set(Calendar.HOUR_OF_DAY, hour)
        val pos = SunMoonUtils.sunPosition(latitude, longitude, cal.timeInMillis)
        val label = when {
            hour == 0 -> "12a"
            hour < 12 -> "${hour}a"
            hour == 12 -> "12p"
            else -> "${hour - 12}p"
        }
        pos to label
    }
}

@Composable
private fun ArStatusPromptCard(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String?,
    rationale: String?,
    buttonLabel: String?,
    onAction: (() -> Unit)?,
    isOutlinedAction: Boolean,
    testTagPrefix: String,
    modifier: Modifier = Modifier,
) {
    val isDarkTheme = MaterialTheme.colorScheme.background.luminance() < 0.5f
    Box(
        modifier = modifier
            .fillMaxSize()
            .padding(20.dp),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 420.dp)
                .testTag("${testTagPrefix}_card"),
            shape = RoundedCornerShape(22.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 0.dp,
            shadowElevation = if (isDarkTheme) 0.dp else 2.dp,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 24.dp, vertical = 28.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(56.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primaryContainer),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(28.dp),
                    )
                }

                Text(
                    text = title,
                    style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center,
                )

                if (!subtitle.isNullOrBlank()) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                }

                if (!rationale.isNullOrBlank()) {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                    ) {
                        Text(
                            text = rationale,
                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                            color = MaterialTheme.colorScheme.onSurface,
                            textAlign = TextAlign.Center,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 12.dp)
                                .testTag("ar_camera_rationale_text"),
                        )
                    }
                }

                if (buttonLabel != null && onAction != null) {
                    Spacer(modifier = Modifier.height(4.dp))
                    if (isOutlinedAction) {
                        FilledTonalButton(
                            onClick = onAction,
                            modifier = Modifier
                                .fillMaxWidth()
                                .minimumInteractiveComponentSize()
                                .testTag("${testTagPrefix}_button"),
                            shape = CircleShape,
                        ) {
                            Text(text = buttonLabel)
                        }
                    } else {
                        Button(
                            onClick = onAction,
                            modifier = Modifier
                                .fillMaxWidth()
                                .minimumInteractiveComponentSize()
                                .testTag("${testTagPrefix}_button"),
                            shape = CircleShape,
                        ) {
                            Text(text = buttonLabel)
                        }
                    }
                }
            }
        }
    }
}
