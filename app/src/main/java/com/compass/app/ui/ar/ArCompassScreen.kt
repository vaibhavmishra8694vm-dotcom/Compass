package com.compass.app.ui.ar

import android.Manifest
import android.content.pm.PackageManager
import androidx.camera.core.Camera
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.NoPhotography
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.compass.app.BuildConfig
import com.compass.app.R
import com.compass.app.data.AppSettings
import com.compass.app.data.HapticStrength
import com.compass.app.data.NorthMode
import com.compass.app.data.VerticalMode
import com.compass.app.data.Waypoint
import com.compass.app.location.LocationStatus
import com.compass.app.sensors.CompassSensorStatus
import com.compass.app.sensors.SensorAccuracy
import com.compass.app.sensors.rememberCompassHeading
import com.compass.app.ui.backtrack.BacktrackGuideSessionState
import com.compass.app.ui.theme.qiblaAccentColor
import com.compass.app.ui.theme.semanticGoodColors
import com.compass.app.utils.AppErrorReporter
import com.compass.app.utils.ArProjectionUtils
import com.compass.app.utils.BacktrackGuide
import com.compass.app.utils.DirectionUtils
import com.compass.app.utils.GeoUtils
import com.compass.app.utils.LocalPermissionRevision
import com.compass.app.utils.PermissionManager
import com.compass.app.utils.PermissionState
import com.compass.app.utils.QiblaUtils
import com.compass.app.utils.SkyCameraBasisEnu
import com.compass.app.utils.SkyQuaternion
import com.compass.app.utils.SunMoonUtils
import com.compass.app.utils.findActivity
import kotlinx.coroutines.delay

private const val AR_CELESTIAL_REFRESH_MS = 30_000L

/**
 * Augmented Reality (AR) camera compass screen:
 * - Requests CAMERA permission at runtime only when this tab opens, with clear privacy rationale.
 * - Binds only CameraX Preview (no frame analysis, image capture, or video recording).
 * - Unbinds camera immediately when paused, stopped, or when switching away from the tab.
 * - Uses the upright (back-camera) 3D ENU basis and respects True/Magnetic North settings.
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
    onOpenCalibration: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val appContext = remember(context) { context.applicationContext }
    val appContainer = remember(appContext) { com.compass.app.AppContainer.getInstance(appContext) }
    val activity = remember(context) { context.findActivity() }
    val lifecycleOwner = LocalLifecycleOwner.current
    val haptic = LocalHapticFeedback.current
    val permissionManager = remember(appContext) { PermissionManager(appContext) }
    val timeTravelOffsetMs by appContainer.timeProvider.timeTravelOffsetMillis.collectAsStateWithLifecycle()

    val localRevision = LocalPermissionRevision.current
    val globalRevision by PermissionManager.permissionRevision.collectAsStateWithLifecycle()

    val hasCameraFeature = remember(appContext) { PermissionManager.hasCameraHardware(appContext) }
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

    LaunchedEffect(localRevision, globalRevision) {
        if (localRevision > 0 || globalRevision > 0 || hasRequestedCameraBefore) {
            evaluateCameraPermission()
        }
    }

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
                        cameraErrorDetail = AppErrorReporter.recordError("CameraPermissionLaunch", err)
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

    val headingState = rememberCompassHeading(
        smoothing = settings.headingSmoothing,
        verticalMode = VerticalMode.ALWAYS_VERTICAL,
        interferenceWarningEnabled = settings.magneticInterferenceWarningEnabled,
        interferenceSensitivity = settings.interferenceSensitivity,
        sensorBias = settings.metalDetectorSensorBias,
        useCompassBias = settings.useCompassMagnetometerBias,
    )
    val activeSensor = headingState.sensorStatus as? CompassSensorStatus.Active

    LaunchedEffect(activeSensor?.accuracy) {
        activeSensor?.accuracy?.let(onAccuracyUpdated)
    }

    val decl = declinationDegrees
    val isTrueNorthActive = settings.northMode == NorthMode.TRUE_NORTH && decl != null
    val activeBasisEnu: SkyCameraBasisEnu? = remember(
        activeSensor?.uprightWorldQuaternion,
        activeSensor?.displayRotation,
        activeSensor?.headingDegrees,
        activeSensor?.cameraPitchDegrees,
        activeSensor?.cameraRollDegrees,
        isTrueNorthActive,
        decl,
    ) {
        val active = activeSensor ?: return@remember null
        val quat = active.uprightWorldQuaternion
        if (quat != null) {
            val declOffsetDeg = if (isTrueNorthActive && decl != null) decl.toDouble() else 0.0
            (SkyQuaternion.fromYawClockwiseDeg(declOffsetDeg) * quat).toCameraBasisEnu(active.displayRotation)
        } else {
            val fallbackMagHeading = active.headingDegrees
            val fallbackHeading = if (isTrueNorthActive && decl != null) {
                DirectionUtils.normalizeAngle(fallbackMagHeading + decl)
            } else {
                fallbackMagHeading
            }
            ArProjectionUtils.basisFromHeadingPitchRoll(
                headingDegrees = fallbackHeading,
                cameraPitchDegrees = active.cameraPitchDegrees,
                cameraRollDegrees = active.cameraRollDegrees,
            )
        }
    }
    val activeHeading = activeBasisEnu?.displayAzimuthDeg()?.toFloat() ?: activeSensor?.let { active ->
        if (isTrueNorthActive && decl != null) {
            DirectionUtils.normalizeAngle(active.headingDegrees + decl)
        } else {
            active.headingDegrees
        }
    }
    val trueNorthHeading = activeHeading?.let { heading ->
        if (isTrueNorthActive || decl == null) {
            heading
        } else {
            DirectionUtils.normalizeAngle(heading + decl)
        }
    }
    val activePitchDegrees = activeBasisEnu?.forward?.elevationDeg()?.toFloat()
        ?: activeSensor?.cameraPitchDegrees ?: 0f
    val activeRollDegrees = activeSensor?.cameraRollDegrees ?: 0f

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
    val observerElevationMeters = locationGranted?.let { it.mslAltitudeMeters ?: it.altitudeMeters } ?: 0.0
    var celestialSnapshot by remember { mutableStateOf<ArCelestialSnapshot?>(null) }
    LaunchedEffect(
        isSunMoonEnabled,
        settings.showSunMoonMarkers,
        locationGranted?.latitude,
        locationGranted?.longitude,
        observerElevationMeters,
        timeTravelOffsetMs,
        lifecycleOwner,
    ) {
        if (!isSunMoonEnabled || !settings.showSunMoonMarkers || locationGranted == null) {
            celestialSnapshot = null
        } else {
            lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
                while (true) {
                    runCatching {
                        val now = appContainer.timeProvider.nowMillis()
                        val tz = appContainer.timeProvider.timeZone()
                        val sunPos = SunMoonUtils.sunPosition(
                            lat = locationGranted.latitude,
                            lon = locationGranted.longitude,
                            timeMillis = now,
                            elevationMeters = observerElevationMeters,
                        )
                        val moonPos = SunMoonUtils.moonPosition(
                            lat = locationGranted.latitude,
                            lon = locationGranted.longitude,
                            timeMillis = now,
                            elevationMeters = observerElevationMeters,
                        )
                        val arc = computeDailyHourlySunArc(
                            latitude = locationGranted.latitude,
                            longitude = locationGranted.longitude,
                            nowMillis = now,
                            elevationMeters = observerElevationMeters,
                            timeZone = tz,
                        )
                        celestialSnapshot = ArCelestialSnapshot(
                            sunPosition = sunPos,
                            moonPosition = moonPos,
                            hourlySunSamples = arc,
                        )
                    }.onFailure { err ->
                        AppErrorReporter.recordError("ArCelestial", err)
                    }
                    delay(AR_CELESTIAL_REFRESH_MS)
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

    val isFacingQibla = isQiblaEnabled && qiblaBearingTrue != null && trueNorthHeading != null &&
        QiblaUtils.isFacingQibla(
            trueHeadingDegrees = trueNorthHeading,
            qiblaBearingDegrees = qiblaBearingTrue,
            toleranceDegrees = settings.qiblaToleranceDegrees.toFloat(),
        )
    val isFacingTarget = targetWaypoint != null && targetBearingTrue != null && trueNorthHeading != null &&
        GeoUtils.isFacingBearing(trueNorthHeading, targetBearingTrue)
    val isFacingBacktrack = backtrackBearingTrue != null && trueNorthHeading != null &&
        BacktrackGuide.isFacingTarget(trueNorthHeading, backtrackBearingTrue)

    val alignmentHapticType = when (settings.hapticStrength) {
        HapticStrength.OFF -> null
        HapticStrength.LIGHT -> HapticFeedbackType.TextHandleMove
        HapticStrength.STRONG -> HapticFeedbackType.LongPress
    }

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
        qiblaBearingOnDial, qiblaDistanceKm, isFacingQibla, qiblaColor,
        sunAzimuthOnDial, moonAzimuthOnDial, currentCelestial,
        targetWaypoint, targetBearingOnDial, targetDistanceMeters, isFacingTarget, targetColor,
        backtrackGuidance, backtrackBearingOnDial, isFacingBacktrack, backtrackColor,
        backtrackLabel, settings.distanceUnit, qiblaLabel, sunLabel, moonLabel,
    ) {
        buildArMarkers(
            backtrackGuidance = backtrackGuidance,
            backtrackBearingOnDial = backtrackBearingOnDial,
            isFacingBacktrack = isFacingBacktrack,
            backtrackColor = backtrackColor,
            backtrackLabel = backtrackLabel,
            targetWaypoint = targetWaypoint,
            targetBearingOnDial = targetBearingOnDial,
            targetDistanceMeters = targetDistanceMeters,
            isFacingTarget = isFacingTarget,
            targetColor = targetColor,
            qiblaBearingOnDial = qiblaBearingOnDial,
            qiblaDistanceKm = qiblaDistanceKm,
            isFacingQibla = isFacingQibla,
            qiblaColor = qiblaColor,
            qiblaLabel = qiblaLabel,
            sunAzimuthOnDial = sunAzimuthOnDial,
            moonAzimuthOnDial = moonAzimuthOnDial,
            currentCelestial = currentCelestial,
            sunLabel = sunLabel,
            moonLabel = moonLabel,
            distanceUnit = settings.distanceUnit,
        )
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

    LaunchedEffect(activeCamera, previewWidthPx, previewHeightPx, activeSensor?.displayRotation) {
        val cam = activeCamera
        if (cam != null && previewWidthPx > 0 && previewHeightPx > 0) {
            val (hFov, vFov) = extractCameraFovDegrees(
                camera = cam,
                viewWidthPx = previewWidthPx.toFloat(),
                viewHeightPx = previewHeightPx.toFloat(),
                context = appContext,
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
            cameraPitchDegrees = activePitchDegrees,
            cameraRollDegrees = activeRollDegrees,
            activeBasisEnu = activeBasisEnu,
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
            sensorAccuracy = activeSensor?.accuracy,
            isMagneticInterference = activeSensor?.isMagneticInterference == true && settings.magneticInterferenceWarningEnabled,
            onToggleQibla = onToggleQibla,
            onToggleSunMoon = onToggleSunMoon,
            onRequestLocation = onRequestLocation,
            onOpenCalibration = onOpenCalibration,
        )
    }
}
