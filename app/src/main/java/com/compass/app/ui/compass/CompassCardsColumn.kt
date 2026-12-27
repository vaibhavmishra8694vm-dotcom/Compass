package com.compass.app.ui.compass

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.unit.dp
import com.compass.app.data.AppSettings
import com.compass.app.data.BacktrackLoadState
import com.compass.app.data.BacktrackPath
import com.compass.app.data.SpeedUnit
import com.compass.app.data.Waypoint
import com.compass.app.location.BacktrackRecordingSnapshot
import com.compass.app.location.BacktrackSessionManager
import com.compass.app.location.LocationController
import com.compass.app.location.LocationStatus
import com.compass.app.location.StoppedBacktrackSession
import com.compass.app.sensors.CompassSensorStatus
import com.compass.app.ui.backtrack.BacktrackGuideSessionState
import com.compass.app.ui.backtrack.BacktrackCard
import com.compass.app.ui.backtrack.BacktrackGuideCard
import com.compass.app.ui.panchang.CompassPanchangSummaryCard
import com.compass.app.ui.trip.TripInfoCard
import com.compass.app.utils.BacktrackReturnMode
import com.compass.app.utils.TripState
import kotlin.math.roundToInt

/**
 * Renders the vertical stack of contextual info cards below the quick-actions grid on the
 * Compass tab (Backtrack guide, Bearing lock, Vastu, Target waypoint, Qibla, Sun & Moon,
 * Sensor status, Declination, GPS, Trip, and Backtrack recording/saved paths).
 */
@Composable
internal fun CompassInfoCardsColumn(
    isDarkTheme: Boolean,
    settings: AppSettings,
    activeSensor: CompassSensorStatus.Active?,
    activeHeading: Float?,
    isTrueNorthActive: Boolean,
    declinationDegrees: Float?,
    locationController: LocationController,
    isQiblaEnabled: Boolean,
    qiblaBearingTrue: Double?,
    qiblaDistanceKm: Double?,
    isFacingQibla: Boolean,
    isSunMoonEnabled: Boolean,
    sunMoonSnapshot: SunMoonSnapshot?,
    isVastuEnabled: Boolean,
    markedPlotDirection: PlotDirectionMark?,
    targetWaypoint: Waypoint?,
    targetBearingTrue: Double?,
    targetDistanceMeters: Double?,
    isFacingTarget: Boolean,
    lockedBearingDegrees: Float?,
    tripState: TripState,
    isPlacesLocked: Boolean,
    backtrackPathsState: BacktrackLoadState,
    backtrackRecordingSnapshot: BacktrackRecordingSnapshot,
    stoppedBacktrackSession: StoppedBacktrackSession?,
    backtrackGuideState: BacktrackGuideSessionState?,
    isFacingBacktrack: Boolean,
    onClearBearingLock: () -> Unit,
    onMarkPlotDirection: (Float?) -> Unit,
    onClearPlotDirection: () -> Unit,
    onClearTargetWaypoint: () -> Unit,
    onOpenSettings: () -> Unit,
    onCopyCoordinates: (LocationStatus.Granted) -> Unit,
    onShareLocation: (LocationStatus.Granted) -> Unit,
    onStartTrip: () -> Unit,
    onPauseTrip: () -> Unit,
    onResetTrip: () -> Unit,
    onSelectSpeedUnit: (SpeedUnit) -> Unit,
    onSetKeepScreenOnDuringTrip: (Boolean) -> Unit,
    onTripTick: (Long) -> Unit,
    onStartBacktrackRecording: () -> Unit,
    onStopBacktrackRecording: () -> Unit,
    onDismissBacktrackStopReason: () -> Unit,
    onSaveUnkeptBacktrackPath: (String) -> Unit,
    onDiscardUnkeptBacktrackSession: () -> Unit,
    onGuideUnkeptBacktrackSession: () -> Unit,
    onGuideSavedBacktrackPath: (BacktrackPath) -> Unit,
    onPreviewSavedBacktrackPath: (BacktrackPath) -> Unit,
    onOpenActiveGuidePreview: (BacktrackGuideSessionState) -> Unit,
    onSetBacktrackReturnMode: (BacktrackReturnMode) -> Unit,
    onStopBacktrackGuide: () -> Unit,
    onRequestDeleteBacktrackPath: (BacktrackPath) -> Unit,
    onRequestDeleteAllBacktrackPaths: () -> Unit,
    onUnlockSavedPaths: () -> Unit,
    onBacktrackCardPositioned: (Int) -> Unit,
    onOpenPanchang: () -> Unit = {},
    onOpenNamaz: () -> Unit = {},
    onVerifySunTimesOnline: (() -> Unit)? = null,
    sunAzimuthOnDial: Float? = null,
    moonAzimuthOnDial: Float? = null,
) {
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
            onVerifySunTimesOnline = onVerifySunTimesOnline,
            currentHeadingDegrees = activeHeading,
            sunAzimuthOnDialDeg = sunAzimuthOnDial,
            moonAzimuthOnDialDeg = moonAzimuthOnDial,
        )
    }

    if (settings.showPanchangSummaryCard) {
        Spacer(modifier = Modifier.height(16.dp))
        CompassPanchangSummaryCard(
            settings = settings,
            locationStatus = locationController.status,
            onOpenPanchang = onOpenPanchang,
            onOpenNamaz = onOpenNamaz,
        )
    }

    if (settings.showSensorStatusCard) {
        Spacer(modifier = Modifier.height(16.dp))
        SensorStatusCard(
            compassAccuracy = activeSensor?.accuracy,
            isMagneticInterference = activeSensor?.disturbanceLevel ==
                com.compass.app.sensors.DisturbanceLevel.STRONG,
            fieldMagnitudeUt = activeSensor?.fieldMagnitudeUt,
            locationStatus = locationController.status,
            isDarkTheme = isDarkTheme,
            interferenceSensitivity = settings.interferenceSensitivity,
            disturbanceLevel = activeSensor?.disturbanceLevel ?:
                com.compass.app.sensors.DisturbanceLevel.NONE,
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
                onBacktrackCardPositioned(coords.positionInParent().y.roundToInt())
            },
        )
    }
}
