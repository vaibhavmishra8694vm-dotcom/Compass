package com.compass.app.ui.compass

import android.Manifest
import android.os.Build
import android.os.SystemClock
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.compass.app.R
import com.compass.app.data.AppSettings
import com.compass.app.data.BacktrackPath
import com.compass.app.location.LocationStatus
import com.compass.app.sensors.SensorAccuracy
import com.compass.app.ui.backtrack.BacktrackGpsWarningDialog
import com.compass.app.ui.backtrack.BacktrackNotificationRationaleSheet
import com.compass.app.ui.backtrack.BacktrackPendingSaveFullPrompt
import com.compass.app.ui.backtrack.BacktrackStorageFullSheet
import com.compass.app.ui.backtrack.BacktrackTrailPreviewSheet
import com.compass.app.ui.common.CalibrationBottomSheet
import com.compass.app.ui.common.DestructiveConfirmationDialog
import com.compass.app.ui.common.LocationShareActions
import com.compass.app.ui.common.ShareLocationBottomSheet
import com.compass.app.ui.common.ShareLocationNoticeBottomSheet
import com.compass.app.ui.places.AddWaypointBottomSheet
import com.compass.app.utils.BacktrackPoint
import com.compass.app.utils.PermissionManager
import com.compass.app.utils.findActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

@Immutable
internal data class BacktrackPreviewPayload(
    val title: String,
    val points: List<BacktrackPoint>,
    val distanceMeters: Double,
    val durationMillis: Long,
    val targetIndex: Int?,
    val hasArrived: Boolean,
    val sourcePath: BacktrackPath?,
)

@Composable
internal fun CompassDialogsHost(
    settings: AppSettings,
    isDarkTheme: Boolean,
    locationStatus: LocationStatus,
    grantedLocation: LocationStatus.Granted?,
    latestAccuracy: SensorAccuracy?,
    latestObservedHeading: Float?,
    quickSaveLocation: LocationStatus.Granted?,
    showQuickAddWaypointSheet: Boolean,
    showCalibrationPrompt: Boolean,
    showShareLocationSheet: Boolean,
    showShareNoticeSheet: Boolean,
    pendingShareText: String?,
    showBacktrackNotificationRationale: Boolean,
    pendingBacktrackAfterWarning: (() -> Unit)?,
    previewTrailPayload: BacktrackPreviewPayload?,
    backtrackSaveFullPrompt: BacktrackPendingSaveFullPrompt?,
    pathPendingDelete: BacktrackPath?,
    showDeleteAllBacktrackDialog: Boolean,
    haptic: HapticFeedback,
    snackbarHostState: SnackbarHostState,
    coroutineScope: CoroutineScope,
    onDismissQuickAdd: () -> Unit,
    onAddWaypoint: (String, Double, Double, Double?, String) -> Unit,
    onSelectPlacesTab: () -> Unit,
    onDismissCalibration: (Long) -> Unit,
    onRequestLocation: () -> Unit,
    onDismissShareSheet: () -> Unit,
    onProceedWithPlainTextShare: (String) -> Unit,
    onDismissShareNotice: () -> Unit,
    onDismissShareLocationNoticeForever: () -> Unit,
    onDismissBacktrackNotificationRationale: () -> Unit,
    onPendingStartAfterNotification: () -> Unit,
    onLaunchBacktrackServiceNow: () -> Unit,
    onDismissBacktrackWarning: () -> Unit,
    onMarkBacktrackWarningShown: () -> Unit,
    onDismissPreviewTrail: () -> Unit,
    onGuideSavedPathRequested: (BacktrackPath) -> Unit,
    onConfirmReplaceOldestBacktrackPath: () -> Unit,
    onDismissBacktrackSaveFullPrompt: () -> Unit,
    onDeleteBacktrackPath: (String) -> Unit,
    onDismissDeletePath: () -> Unit,
    onDeleteAllBacktrackPaths: () -> Unit,
    onDismissDeleteAllBacktrack: () -> Unit,
) {
    val context = LocalContext.current
    val copiedMessage = stringResource(R.string.coordinates_copied_snackbar)
    val fullTextCopiedMessage = stringResource(R.string.full_share_text_copied_snackbar)
    val mapsUnavailableMessage = stringResource(R.string.share_open_maps_unavailable)
    val clipboardCoordinatesLabel = stringResource(R.string.clipboard_coordinates_label)
    val shareChooserTitle = stringResource(R.string.share_location_chooser_title)
    val backtrackAllDeletedMessage = stringResource(R.string.settings_delete_all_backtrack_done)

    if (showQuickAddWaypointSheet && quickSaveLocation != null) {
        AddWaypointBottomSheet(
            location = quickSaveLocation,
            altitudeUnit = settings.altitudeUnit,
            coordinateFormat = settings.coordinateFormat,
            privacyModeEnabled = settings.privacyModeEnabled,
            onDismiss = onDismissQuickAdd,
            onSave = { name, note ->
                onAddWaypoint(
                    name,
                    quickSaveLocation.latitude,
                    quickSaveLocation.longitude,
                    quickSaveLocation.altitudeMeters,
                    note,
                )
                onDismissQuickAdd()
                onSelectPlacesTab()
            },
            onSaveWithCoordinates = { name, lat, lon, alt, note ->
                onAddWaypoint(name, lat, lon, alt, note)
                onDismissQuickAdd()
                onSelectPlacesTab()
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
            locationStatus = locationStatus,
            coordinateFormat = settings.coordinateFormat,
            coordinatePrecision = settings.sharedCoordinatePrecision,
            isDarkTheme = isDarkTheme,
            privacyModeEnabled = settings.privacyModeEnabled,
            onRequestLocation = onRequestLocation,
            onShareText = { shareText ->
                onDismissShareSheet()
                onProceedWithPlainTextShare(shareText)
            },
            onCopyCoordinatesOnly = { coordText ->
                if (LocationShareActions.copyPlainText(context, clipboardCoordinatesLabel, coordText)) {
                    performInteractionHaptic(haptic, settings.hapticStrength)
                    coroutineScope.launch {
                        snackbarHostState.showSnackbar(copiedMessage, duration = SnackbarDuration.Short)
                    }
                }
                onDismissShareSheet()
            },
            onCopyFullText = { fullText ->
                if (LocationShareActions.copyPlainText(context, clipboardCoordinatesLabel, fullText)) {
                    performInteractionHaptic(haptic, settings.hapticStrength)
                    coroutineScope.launch {
                        snackbarHostState.showSnackbar(fullTextCopiedMessage, duration = SnackbarDuration.Short)
                    }
                }
                onDismissShareSheet()
            },
            onOpenInMaps = { lat, lon ->
                LocationShareActions.openInMaps(
                    context = context,
                    latitude = lat,
                    longitude = lon,
                    precision = settings.sharedCoordinatePrecision,
                    onUnavailable = {
                        coroutineScope.launch {
                            snackbarHostState.showSnackbar(mapsUnavailableMessage, duration = SnackbarDuration.Short)
                        }
                    },
                )
            },
            onDismiss = onDismissShareSheet,
        )
    }

    if (showShareNoticeSheet && pendingShareText != null) {
        ShareLocationNoticeBottomSheet(
            onContinue = {
                val targetText = pendingShareText
                onDismissShareNotice()
                onDismissShareLocationNoticeForever()
                LocationShareActions.sharePlainText(context, targetText, shareChooserTitle)
            },
            onCancel = onDismissShareNotice,
        )
    }

    if (showBacktrackNotificationRationale) {
        BacktrackNotificationRationaleSheet(
            onContinue = {
                onDismissBacktrackNotificationRationale()
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                    !PermissionManager.isNotificationPermissionGranted(context)
                ) {
                    val requested = PermissionManager.requestPermissionsSafely(
                        activity = context.findActivity(),
                        permissions = arrayOf(Manifest.permission.POST_NOTIFICATIONS),
                        requestCode = PermissionManager.REQUEST_CODE_NOTIFICATIONS,
                    )
                    if (requested) {
                        onPendingStartAfterNotification()
                    } else {
                        onLaunchBacktrackServiceNow()
                    }
                } else {
                    onLaunchBacktrackServiceNow()
                }
            },
            onDismiss = onDismissBacktrackNotificationRationale,
        )
    }

    if (pendingBacktrackAfterWarning != null) {
        BacktrackGpsWarningDialog(
            onConfirm = {
                onDismissBacktrackWarning()
                onMarkBacktrackWarningShown()
                pendingBacktrackAfterWarning()
            },
            onDismiss = onDismissBacktrackWarning,
        )
    }

    if (previewTrailPayload != null) {
        BacktrackTrailPreviewSheet(
            title = previewTrailPayload.title,
            points = previewTrailPayload.points,
            distanceMeters = previewTrailPayload.distanceMeters,
            durationMillis = previewTrailPayload.durationMillis,
            currentLatitude = grantedLocation?.latitude,
            currentLongitude = grantedLocation?.longitude,
            headingDegrees = latestObservedHeading,
            targetIndex = previewTrailPayload.targetIndex,
            hasArrived = previewTrailPayload.hasArrived,
            distanceUnit = settings.distanceUnit,
            isDarkTheme = isDarkTheme,
            onGuidePath = previewTrailPayload.sourcePath?.let { path ->
                {
                    onDismissPreviewTrail()
                    onGuideSavedPathRequested(path)
                }
            },
            onDismiss = onDismissPreviewTrail,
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

    if (pathPendingDelete != null) {
        DestructiveConfirmationDialog(
            title = stringResource(R.string.backtrack_delete_path_dialog_title),
            message = stringResource(R.string.backtrack_delete_path_dialog_message, pathPendingDelete.name),
            confirmLabel = stringResource(R.string.waypoint_delete_button),
            confirmTag = "confirm_delete_backtrack_path_button",
            onConfirm = {
                performInteractionHaptic(haptic, settings.hapticStrength)
                onDeleteBacktrackPath(pathPendingDelete.id)
                onDismissDeletePath()
            },
            onDismiss = onDismissDeletePath,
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
                onDismissDeleteAllBacktrack()
                coroutineScope.launch { snackbarHostState.showSnackbar(backtrackAllDeletedMessage) }
            },
            onDismiss = onDismissDeleteAllBacktrack,
        )
    }
}
