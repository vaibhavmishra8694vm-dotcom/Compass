package com.compass.app.ui.compass

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.compass.app.R
import com.compass.app.data.AppSettings
import com.compass.app.data.BacktrackLoadState
import com.compass.app.data.BacktrackPath
import com.compass.app.data.HapticStrength
import com.compass.app.data.NorthMode
import com.compass.app.data.SpeedUnit
import com.compass.app.data.Waypoint
import com.compass.app.location.BacktrackRecordingSnapshot
import com.compass.app.location.LocationController
import com.compass.app.location.LocationStatus
import com.compass.app.location.StoppedBacktrackSession
import com.compass.app.sensors.CalibrationHygieneConstants
import com.compass.app.sensors.CompassSensorStatus
import com.compass.app.sensors.DisturbanceLevel
import com.compass.app.sensors.PhonePosture
import com.compass.app.sensors.SensorAccuracy
import com.compass.app.sensors.formatDisturbanceSimpleExplanation
import com.compass.app.sensors.rememberCompassHeading
import com.compass.app.sensors.resolveEffectivePosture
import com.compass.app.sensors.shouldShowHeadingWarningBanner
import com.compass.app.ui.CompassViewModel
import com.compass.app.ui.backtrack.BacktrackGuideSessionState
import com.compass.app.ui.theme.qiblaAccentColor
import com.compass.app.ui.theme.semanticGoodColors
import com.compass.app.utils.AppErrorReporter
import com.compass.app.utils.BacktrackGuide
import com.compass.app.utils.BacktrackReturnMode
import com.compass.app.utils.CelestialPosition
import com.compass.app.utils.DirectionUtils
import com.compass.app.utils.GeoUtils
import com.compass.app.utils.GoldenBlueHourTimes
import com.compass.app.utils.MoonPhaseInfo
import com.compass.app.utils.QiblaUtils
import com.compass.app.utils.SunMoonUtils
import com.compass.app.utils.SunRiseSetAzimuths
import com.compass.app.utils.SunTimes
import com.compass.app.utils.TripState
import com.compass.app.utils.VastuUtils
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private const val SUN_MOON_REFRESH_INTERVAL_MS = 30_000L
private const val BACKTRACK_SCROLL_DELAY_MS = 40L
private val BacktrackDefaultMarkerColor = Color(0xFFF59E0B)

@Immutable
internal data class SunMoonSnapshot(
    val sunPosition: CelestialPosition,
    val moonPosition: CelestialPosition,
    val sunTimes: SunTimes,
    val moonPhase: MoonPhaseInfo,
    val goldenBlueHours: GoldenBlueHourTimes,
    val riseSetAzimuths: SunRiseSetAzimuths,
)

@Composable
internal fun CompassTabContent(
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
    onOpenPlanner: () -> Unit = {},
    onOpenPanchang: () -> Unit = {},
    onOpenNamaz: () -> Unit = {},
    onVerifySunTimesOnline: (() -> Unit)? = null,
    savedPlaces: List<Waypoint> = emptyList(),
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val appContainer = remember(context) { com.compass.app.AppContainer.getInstance(context.applicationContext) }
    var showLocationPicker by remember { mutableStateOf(false) }
    var showDisturbanceExplainDialog by remember { mutableStateOf(false) }
    var inScreenOpenGrace by remember { mutableStateOf(true) }
    LaunchedEffect(Unit) {
        delay(CalibrationHygieneConstants.DISTURBANCE_WARMUP_GRACE_MS)
        inScreenOpenGrace = false
    }
    val dismissedUntilMs by appContainer.headingRepository.headingWarningDismissedUntilMs.collectAsStateWithLifecycle()
    val diagnosticsSnapshot by appContainer.headingRepository.diagnosticsState.collectAsStateWithLifecycle()
    val headingState = rememberCompassHeading(
        smoothing = settings.headingSmoothing,
        verticalMode = settings.verticalMode,
        interferenceWarningEnabled = settings.magneticInterferenceWarningEnabled,
        interferenceSensitivity = settings.interferenceSensitivity,
        sensorBias = settings.compassCalibration.bias,
        useCompassBias = settings.useCompassMagnetometerBias,
    )
    val sensorStatus = headingState.sensorStatus
    val isUpright = resolveEffectivePosture(
        detectedPosture = headingState.detectedPosture,
        verticalMode = settings.verticalMode,
    ) == PhonePosture.UPRIGHT
    val lifecycleOwner = LocalLifecycleOwner.current
    val haptic = LocalHapticFeedback.current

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
    val observerElevationMeters = locationGranted?.let { it.mslAltitudeMeters ?: it.altitudeMeters } ?: 0.0
    val timeTravelOffsetMs by appContainer.timeProvider.timeTravelOffsetMillis.collectAsStateWithLifecycle()

    var sunMoonSnapshot by remember { mutableStateOf<SunMoonSnapshot?>(null) }
    LaunchedEffect(
        isSunMoonEnabled,
        locationGranted?.latitude,
        locationGranted?.longitude,
        observerElevationMeters,
        timeTravelOffsetMs,
        lifecycleOwner,
    ) {
        if (!isSunMoonEnabled || locationGranted == null) {
            sunMoonSnapshot = null
        } else {
            lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
                while (true) {
                    runCatching {
                        val now = appContainer.timeProvider.nowMillis()
                        val tz = appContainer.timeProvider.timeZone()
                        sunMoonSnapshot = SunMoonSnapshot(
                            sunPosition = SunMoonUtils.sunPosition(
                                lat = locationGranted.latitude,
                                lon = locationGranted.longitude,
                                timeMillis = now,
                                elevationMeters = observerElevationMeters,
                            ),
                            moonPosition = SunMoonUtils.moonPosition(
                                lat = locationGranted.latitude,
                                lon = locationGranted.longitude,
                                timeMillis = now,
                                elevationMeters = observerElevationMeters,
                            ),
                            sunTimes = SunMoonUtils.sunTimes(
                                lat = locationGranted.latitude,
                                lon = locationGranted.longitude,
                                dateMillis = now,
                                timeZone = tz,
                                elevationMeters = observerElevationMeters,
                            ),
                            moonPhase = SunMoonUtils.moonPhase(now),
                            goldenBlueHours = SunMoonUtils.goldenAndBlueHours(
                                lat = locationGranted.latitude,
                                lon = locationGranted.longitude,
                                dateMillis = now,
                                timeZone = tz,
                                elevationMeters = observerElevationMeters,
                            ),
                            riseSetAzimuths = SunMoonUtils.sunRiseSetAzimuths(
                                lat = locationGranted.latitude,
                                lon = locationGranted.longitude,
                                dateMillis = now,
                                timeZone = tz,
                                elevationMeters = observerElevationMeters,
                            ),
                        )
                    }.onFailure { err ->
                        AppErrorReporter.recordError("SunMoon", err)
                    }
                    delay(SUN_MOON_REFRESH_INTERVAL_MS)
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
            GeoUtils.bearingTo(locationGranted.latitude, locationGranted.longitude, targetWaypoint.latitude, targetWaypoint.longitude)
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
            GeoUtils.distanceMeters(locationGranted.latitude, locationGranted.longitude, targetWaypoint.latitude, targetWaypoint.longitude)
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
        if (activeHeading != null) onHeadingObserved(activeHeading)
    }

    fun toDialAzimuth(trueAzimuthDeg: Double): Float =
        if (isTrueNorthActive || declinationDegrees == null) {
            DirectionUtils.normalizeAngle(trueAzimuthDeg.toFloat())
        } else {
            DirectionUtils.normalizeAngle(trueAzimuthDeg.toFloat() - declinationDegrees)
        }

    val currentSunMoon = sunMoonSnapshot
    val qiblaBearingOnDial = if (isQiblaEnabled && settings.showQiblaMarker && qiblaBearingTrue != null) toDialAzimuth(qiblaBearingTrue) else null
    val targetBearingOnDial = if (targetWaypoint != null && targetBearingTrue != null) toDialAzimuth(targetBearingTrue) else null
    val sunAzimuthOnDial = if (isSunMoonEnabled && settings.showSunMoonMarkers && currentSunMoon != null) toDialAzimuth(currentSunMoon.sunPosition.azimuthDegrees) else null
    val moonAzimuthOnDial = if (isSunMoonEnabled && settings.showSunMoonMarkers && currentSunMoon != null) toDialAzimuth(currentSunMoon.moonPosition.azimuthDegrees) else null
    val sunriseAzimuthOnDial = if (isSunMoonEnabled && settings.showSunMoonMarkers) currentSunMoon?.riseSetAzimuths?.sunriseAzimuthDegrees?.let { toDialAzimuth(it) } else null
    val sunsetAzimuthOnDial = if (isSunMoonEnabled && settings.showSunMoonMarkers) currentSunMoon?.riseSetAzimuths?.sunsetAzimuthDegrees?.let { toDialAzimuth(it) } else null
    val solarNoonAzimuthOnDial = if (isSunMoonEnabled && settings.showSunMoonMarkers && currentSunMoon != null) toDialAzimuth(currentSunMoon.riseSetAzimuths.solarNoonAzimuthDegrees) else null

    val activeDishashool = rememberActiveDishashool(settings = settings, locationGranted = locationGranted)
    val dishashoolCenterOnDial = if (settings.showDishashoolOnDial) {
        toDialAzimuth(activeDishashool.direction.centerDegrees)
    } else {
        null
    }
    val dishashoolHalfSpan = settings.dishashoolTolerance.halfAngleDeg.toFloat()

    val trueNorthHeading = activeSensor?.let { active ->
        if (declinationDegrees != null) DirectionUtils.normalizeAngle(active.headingDegrees + declinationDegrees) else active.headingDegrees
    }
    val isFacingQibla = isQiblaEnabled && qiblaBearingTrue != null && trueNorthHeading != null &&
        QiblaUtils.isFacingQibla(trueNorthHeading, qiblaBearingTrue, settings.qiblaToleranceDegrees.toFloat())
    val isFacingTarget = targetWaypoint != null && targetBearingTrue != null && trueNorthHeading != null &&
        GeoUtils.isFacingBearing(trueNorthHeading, targetBearingTrue)

    val backtrackBearingTrue = backtrackGuideState?.guidance?.takeIf { !it.hasArrived }?.bearingDegrees
    val backtrackBearingOnDial = backtrackBearingTrue?.let { toDialAzimuth(it) }
    val isFacingBacktrack = backtrackBearingTrue != null && trueNorthHeading != null &&
        BacktrackGuide.isFacingTarget(trueNorthHeading, backtrackBearingTrue)

    LaunchedEffect(targetWaypoint?.id, backtrackGuideState?.currentTargetIndex, backtrackGuideState?.guidance?.hasArrived, isQiblaEnabled) {
        val btGuide = backtrackGuideState?.takeIf { it.guidance?.hasArrived != true }
        val btPoint = btGuide?.points?.getOrNull(btGuide.currentTargetIndex)
        when {
            btGuide != null && btPoint != null -> appContainer.targetRepository.setTarget(
                com.compass.app.core.target.CompassTarget.BacktrackPoint(
                    label = btGuide.name,
                    latitude = btPoint.latitude,
                    longitude = btPoint.longitude,
                    waypointIndex = btGuide.currentTargetIndex,
                    totalWaypoints = btGuide.points.size,
                ),
            )
            targetWaypoint != null -> appContainer.targetRepository.setTarget(
                com.compass.app.core.target.CompassTarget.Waypoint(
                    id = targetWaypoint.id,
                    label = targetWaypoint.name,
                    latitude = targetWaypoint.latitude,
                    longitude = targetWaypoint.longitude,
                ),
            )
            isQiblaEnabled -> appContainer.targetRepository.setTarget(com.compass.app.core.target.CompassTarget.Qibla)
            else -> appContainer.targetRepository.clearTarget()
        }
    }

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
    LaunchedEffect(isFacingBacktrack, backtrackBearingTrue != null, settings.backtrackWaypointHapticsEnabled, settings.hapticStrength) {
        val hasBacktrack = backtrackBearingTrue != null
        if (hasBacktrack && isFacingBacktrack && !wasFacingBacktrack && settings.backtrackWaypointHapticsEnabled && alignmentHapticType != null) {
            haptic.performHapticFeedback(alignmentHapticType)
        }
        wasFacingBacktrack = hasBacktrack && isFacingBacktrack
    }
    val backtrackReachedCount = backtrackGuideState?.waypointReachedEventCount ?: 0
    val backtrackArrivedCount = backtrackGuideState?.arrivedEventCount ?: 0
    var lastBacktrackEventTotal by remember { mutableIntStateOf(backtrackReachedCount + backtrackArrivedCount) }
    LaunchedEffect(backtrackReachedCount, backtrackArrivedCount, settings.backtrackWaypointHapticsEnabled, settings.hapticStrength) {
        val total = backtrackReachedCount + backtrackArrivedCount
        if (total > lastBacktrackEventTotal && settings.backtrackWaypointHapticsEnabled && settings.hapticStrength != HapticStrength.OFF) {
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        }
        lastBacktrackEventTotal = total
    }

    val targetColor = if (isFacingTarget) semanticGoodColors(isDarkTheme).second else MaterialTheme.colorScheme.tertiary
    val backtrackColor = if (isFacingBacktrack) semanticGoodColors(isDarkTheme).second else BacktrackDefaultMarkerColor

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
        com.compass.app.ui.common.ActiveLocationChip(
            activeLocation = locationController.activeLocation,
            locationQuality = locationController.locationQuality,
            isDarkTheme = isDarkTheme,
            onClick = { showLocationPicker = true },
            modifier = Modifier.padding(bottom = 10.dp),
        )

        val showDisturbanceBanner = activeSensor != null && shouldShowHeadingWarningBanner(
            displayedLevel = activeSensor.disturbanceLevel,
            bannerSettingEnabled = settings.showHeadingWarningBanner,
            dismissedUntilMs = dismissedUntilMs,
            nowMs = appContainer.timeProvider.nowMillis(),
            inScreenOpenGrace = inScreenOpenGrace,
        )
        AnimatedVisibility(
            visible = showDisturbanceBanner,
            enter = fadeIn(),
            exit = fadeOut(),
        ) {
            MagneticInterferenceBanner(
                isDarkTheme = isDarkTheme,
                message = stringResource(R.string.heading_disturbance_warning),
                onCalibrate = onOpenCalibration,
                onDismiss = { appContainer.headingRepository.dismissHeadingWarningBanner() },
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
                    dishashoolCenterOnDialDegrees = dishashoolCenterOnDial,
                    dishashoolHalfSpanDegrees = dishashoolHalfSpan,
                    estimatedUncertaintyDeg = sensorStatus.estimatedUncertaintyDeg,
                    disturbanceLevel = sensorStatus.disturbanceLevel,
                    onDisturbanceInfoTap = { showDisturbanceExplainDialog = true },
                    onCalibrationTap = onOpenCalibration,
                )
            }

            CompassSensorStatus.WaitingForSensor -> WaitingSensorSection(dialSize = dialSize, isUpright = isUpright)
            CompassSensorStatus.NoSensor -> SensorUnavailableCard(
                title = stringResource(R.string.no_sensor_title),
                subtitle = stringResource(R.string.no_sensor_subtitle),
                isDarkTheme = isDarkTheme,
                modifier = Modifier.padding(vertical = 16.dp).testTag("no_sensor_state"),
            )
            is CompassSensorStatus.Error -> SensorUnavailableCard(
                title = stringResource(R.string.sensor_error_title),
                subtitle = sensorStatus.message,
                isDarkTheme = isDarkTheme,
                modifier = Modifier.padding(vertical = 16.dp).testTag("sensor_error_state"),
            )
        }

        Spacer(modifier = Modifier.height(10.dp))

        DishashoolCompassChip(
            dishashool = activeDishashool,
            settings = settings,
            onClick = onOpenPanchang,
        )

        Spacer(modifier = Modifier.height(12.dp))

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
                val nextMode = if (settings.northMode == NorthMode.TRUE_NORTH) NorthMode.MAGNETIC_NORTH else NorthMode.TRUE_NORTH
                onSetNorthMode(nextMode)
            },
            onToggleQibla = onToggleQibla,
            onToggleSunMoon = onToggleSunMoon,
            onShareMyLocation = onOpenShareSheet,
            onToggleVastu = onToggleVastu,
            onToggleBearingLock = { onToggleBearingLock(activeHeading) },
            onBacktrackTileClick = {
                performInteractionHaptic(haptic, settings.hapticStrength)
                if (!settings.showBacktrackCard) onShowBacktrackCard()
                scrollScope.launch {
                    delay(BACKTRACK_SCROLL_DELAY_MS)
                    compassScrollState.animateScrollTo(backtrackCardY.coerceAtLeast(0))
                }
            },
            onOpenMetalDetector = onOpenMetalDetector,
            onOpenVibrationMeter = onOpenVibrationMeter,
            onOpenPlanner = onOpenPlanner,
            onOpenPanchang = onOpenPanchang,
            onOpenNamaz = onOpenNamaz,
        )

        CompassInfoCardsColumn(
            isDarkTheme = isDarkTheme,
            settings = settings,
            activeSensor = activeSensor,
            activeHeading = activeHeading,
            isTrueNorthActive = isTrueNorthActive,
            declinationDegrees = declinationDegrees,
            locationController = locationController,
            isQiblaEnabled = isQiblaEnabled,
            qiblaBearingTrue = qiblaBearingTrue,
            qiblaDistanceKm = qiblaDistanceKm,
            isFacingQibla = isFacingQibla,
            isSunMoonEnabled = isSunMoonEnabled,
            sunMoonSnapshot = sunMoonSnapshot,
            isVastuEnabled = isVastuEnabled,
            markedPlotDirection = markedPlotDirection,
            targetWaypoint = targetWaypoint,
            targetBearingTrue = targetBearingTrue,
            targetDistanceMeters = targetDistanceMeters,
            isFacingTarget = isFacingTarget,
            lockedBearingDegrees = lockedBearingDegrees,
            tripState = tripState,
            isPlacesLocked = isPlacesLocked,
            backtrackPathsState = backtrackPathsState,
            backtrackRecordingSnapshot = backtrackRecordingSnapshot,
            stoppedBacktrackSession = stoppedBacktrackSession,
            backtrackGuideState = backtrackGuideState,
            isFacingBacktrack = isFacingBacktrack,
            onClearBearingLock = onClearBearingLock,
            onMarkPlotDirection = onMarkPlotDirection,
            onClearPlotDirection = onClearPlotDirection,
            onClearTargetWaypoint = onClearTargetWaypoint,
            onOpenSettings = onOpenSettings,
            onCopyCoordinates = onCopyCoordinates,
            onShareLocation = onShareLocation,
            onStartTrip = onStartTrip,
            onPauseTrip = onPauseTrip,
            onResetTrip = onResetTrip,
            onSelectSpeedUnit = onSelectSpeedUnit,
            onSetKeepScreenOnDuringTrip = onSetKeepScreenOnDuringTrip,
            onTripTick = onTripTick,
            onStartBacktrackRecording = onStartBacktrackRecording,
            onStopBacktrackRecording = onStopBacktrackRecording,
            onDismissBacktrackStopReason = onDismissBacktrackStopReason,
            onSaveUnkeptBacktrackPath = onSaveUnkeptBacktrackPath,
            onDiscardUnkeptBacktrackSession = onDiscardUnkeptBacktrackSession,
            onGuideUnkeptBacktrackSession = onGuideUnkeptBacktrackSession,
            onGuideSavedBacktrackPath = onGuideSavedBacktrackPath,
            onPreviewSavedBacktrackPath = onPreviewSavedBacktrackPath,
            onOpenActiveGuidePreview = onOpenActiveGuidePreview,
            onSetBacktrackReturnMode = onSetBacktrackReturnMode,
            onStopBacktrackGuide = onStopBacktrackGuide,
            onRequestDeleteBacktrackPath = onRequestDeleteBacktrackPath,
            onRequestDeleteAllBacktrackPaths = onRequestDeleteAllBacktrackPaths,
            onUnlockSavedPaths = onUnlockSavedPaths,
            onBacktrackCardPositioned = { backtrackCardY = it },
            onOpenPanchang = onOpenPanchang,
            onOpenNamaz = onOpenNamaz,
            onVerifySunTimesOnline = onVerifySunTimesOnline,
            sunAzimuthOnDial = sunAzimuthOnDial,
            moonAzimuthOnDial = moonAzimuthOnDial,
        )
    }

    if (showLocationPicker) {
        com.compass.app.ui.common.LocationPickerBottomSheet(
            savedPlaces = savedPlaces,
            onUseLiveGps = {
                appContainer.locationRepository.clearHomeLocation()
                locationController.requestPermission()
            },
            onSelectSavedPlace = { wp ->
                appContainer.locationRepository.setHomeLocation(
                    com.compass.app.core.location.ActiveLocation(
                        latitude = wp.latitude,
                        longitude = wp.longitude,
                        altitudeMeters = wp.altitude,
                        accuracyMeters = null,
                        timestampMillis = appContainer.timeProvider.realNowMillis(),
                        source = com.compass.app.core.location.LocationSource.SAVED_PLACE,
                        label = wp.name,
                    ),
                )
            },
            onSelectCity = { city ->
                appContainer.locationRepository.setHomeCity(city)
            },
            onApplyManualCoordinates = { lat, lon, label ->
                appContainer.locationRepository.setHomeLocation(
                    com.compass.app.core.location.ActiveLocation(
                        latitude = lat,
                        longitude = lon,
                        altitudeMeters = null,
                        accuracyMeters = null,
                        timestampMillis = appContainer.timeProvider.realNowMillis(),
                        source = com.compass.app.core.location.LocationSource.MANUAL,
                        label = label,
                    ),
                )
            },
            onDismiss = { showLocationPicker = false },
        )
    }

    if (showDisturbanceExplainDialog) {
        val raw = diagnosticsSnapshot.rawDisturbance
        val activeLevel = activeSensor?.disturbanceLevel ?: DisturbanceLevel.NONE
        val detailRows = remember(raw) { formatDisturbanceSimpleExplanation(raw) }
        val summaryText = if (activeLevel == DisturbanceLevel.STRONG) {
            stringResource(R.string.heading_disturbance_explain_strong)
        } else {
            stringResource(R.string.heading_disturbance_explain_mild)
        }
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { showDisturbanceExplainDialog = false },
            title = {
                androidx.compose.material3.Text(
                    text = stringResource(R.string.heading_disturbance_explain_title),
                )
            },
            text = {
                Column(verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp)) {
                    androidx.compose.material3.Text(
                        text = summaryText,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    detailRows.forEach { (label, value) ->
                        Column {
                            androidx.compose.material3.Text(
                                text = label,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            androidx.compose.material3.Text(
                                text = value,
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                    }
                }
            },
            confirmButton = {
                androidx.compose.material3.TextButton(
                    onClick = { showDisturbanceExplainDialog = false },
                ) {
                    androidx.compose.material3.Text(
                        text = stringResource(R.string.heading_disturbance_explain_close),
                    )
                }
            },
        )
    }
}
