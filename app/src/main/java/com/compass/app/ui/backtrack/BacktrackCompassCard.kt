package com.compass.app.ui.backtrack

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.outlined.FiberManualRecord
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Map
import androidx.compose.material.icons.outlined.Navigation
import androidx.compose.material.icons.outlined.Route
import androidx.compose.material.icons.outlined.Save
import androidx.compose.material.icons.outlined.Stop
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.compass.app.R
import com.compass.app.data.BacktrackLoadState
import com.compass.app.data.BacktrackPath
import com.compass.app.data.BacktrackPathValidator
import com.compass.app.data.DistanceUnit
import com.compass.app.data.TimeFormat
import com.compass.app.location.BacktrackRecordingSnapshot
import com.compass.app.location.BacktrackStopReason
import com.compass.app.location.LocationStatus
import com.compass.app.location.StoppedBacktrackSession
import com.compass.app.ui.theme.semanticGoodColors
import com.compass.app.ui.theme.semanticWarningColors
import com.compass.app.utils.Formatters
import kotlin.math.roundToInt
import kotlinx.coroutines.delay

private const val RECORDING_TICK_INTERVAL_MS = 1_000L

/**
 * Main Backtrack card on CompassScreen: Start/Stop recording, live breadcrumb counters,
 * friendly error/recovery notice, "Keep this path?" encrypted prompt, and saved trails list.
 */
@Composable
fun BacktrackCard(
    recordingSnapshot: BacktrackRecordingSnapshot,
    stoppedSession: StoppedBacktrackSession?,
    pathsState: BacktrackLoadState,
    guideState: BacktrackGuideSessionState?,
    locationStatus: LocationStatus,
    minAccuracyMeters: Float,
    distanceUnit: DistanceUnit,
    timeFormat: TimeFormat,
    isPlacesLocked: Boolean,
    isDarkTheme: Boolean,
    onStartRecording: () -> Unit,
    onStopRecording: () -> Unit,
    onDismissStopReason: () -> Unit,
    onSaveUnkeptPath: (name: String) -> Unit,
    onDiscardUnkeptSession: () -> Unit,
    onGuideUnkeptSession: () -> Unit,
    onGuideSavedPath: (BacktrackPath) -> Unit,
    onPreviewSavedPath: (BacktrackPath) -> Unit,
    onRequestDeletePath: (BacktrackPath) -> Unit,
    onRequestDeleteAllPaths: () -> Unit,
    onUnlockSavedPaths: () -> Unit,
    onTickRecording: () -> Unit,
    modifier: Modifier = Modifier,
) {
    LaunchedEffect(recordingSnapshot.isRecording) {
        if (recordingSnapshot.isRecording) {
            while (true) {
                onTickRecording()
                delay(RECORDING_TICK_INTERVAL_MS)
            }
        }
    }

    val (goodBg, goodFg) = semanticGoodColors(isDarkTheme)
    val (warnBg, warnFg) = semanticWarningColors(isDarkTheme)
    val grantedLoc = locationStatus as? LocationStatus.Granted

    val (statusBg, statusFg, statusText) = when {
        recordingSnapshot.isRecording -> Triple(
            MaterialTheme.colorScheme.errorContainer,
            MaterialTheme.colorScheme.error,
            stringResource(R.string.backtrack_status_recording),
        )
        guideState != null -> Triple(goodBg, goodFg, stringResource(R.string.backtrack_status_guiding))
        stoppedSession != null -> Triple(warnBg, warnFg, stringResource(R.string.backtrack_status_stopped))
        else -> Triple(
            MaterialTheme.colorScheme.surfaceVariant,
            MaterialTheme.colorScheme.onSurfaceVariant,
            stringResource(R.string.backtrack_status_ready),
        )
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("backtrack_card"),
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surface,
        shadowElevation = if (isDarkTheme) 0.dp else 2.dp,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Route,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp),
                    )
                    Text(
                        text = stringResource(R.string.backtrack_card_title),
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }

                Surface(shape = CircleShape, color = statusBg) {
                    Text(
                        text = statusText,
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = statusFg,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                    )
                }
            }

            val noticePoints = stoppedSession?.points?.size ?: 0
            val stopNoticeMsg = when (recordingSnapshot.lastStopReason) {
                BacktrackStopReason.AUTO_STOPPED -> stringResource(R.string.backtrack_stop_reason_auto, noticePoints)
                BacktrackStopReason.PERMISSION_REVOKED -> stringResource(R.string.backtrack_stop_reason_perm, noticePoints)
                BacktrackStopReason.LOCATION_DISABLED -> stringResource(R.string.backtrack_stop_reason_gps_off, noticePoints)
                BacktrackStopReason.SYSTEM_STOPPED -> stringResource(R.string.backtrack_stop_reason_system, noticePoints)
                BacktrackStopReason.SERVICE_UNAVAILABLE -> stringResource(R.string.backtrack_stop_reason_unavailable)
                BacktrackStopReason.NONE, BacktrackStopReason.USER_STOPPED -> null
            }
            if (stopNoticeMsg != null) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = warnBg,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("backtrack_stop_reason_banner"),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.WarningAmber,
                            contentDescription = null,
                            tint = warnFg,
                            modifier = Modifier.size(18.dp),
                        )
                        Text(
                            text = stopNoticeMsg,
                            style = MaterialTheme.typography.bodySmall,
                            color = warnFg,
                            modifier = Modifier.weight(1f),
                        )
                        IconButton(
                            onClick = onDismissStopReason,
                            modifier = Modifier.minimumInteractiveComponentSize(),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Close,
                                contentDescription = stringResource(R.string.calibration_dismiss_button),
                                tint = warnFg,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                }
            }

            if (recordingSnapshot.isRecording) {
                val accText = Formatters.formatAccuracyMeters(
                    recordingSnapshot.latestAccuracyMeters ?: grantedLoc?.accuracyMeters,
                ) ?: stringResource(R.string.backtrack_waiting_gps, minAccuracyMeters.roundToInt())

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    BacktrackMetricBox(
                        label = stringResource(R.string.backtrack_points_label),
                        value = recordingSnapshot.points.size.toString(),
                        modifier = Modifier.weight(1f).testTag("backtrack_points_count_text"),
                    )
                    BacktrackMetricBox(
                        label = stringResource(R.string.backtrack_distance_label),
                        value = Formatters.formatWaypointDistance(recordingSnapshot.distanceMeters, distanceUnit),
                        modifier = Modifier.weight(1f).testTag("backtrack_distance_walked_text"),
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    BacktrackMetricBox(
                        label = stringResource(R.string.backtrack_elapsed_label),
                        value = Formatters.formatElapsedTime(recordingSnapshot.elapsedMillis),
                        modifier = Modifier.weight(1f).testTag("backtrack_elapsed_text"),
                    )
                    BacktrackMetricBox(
                        label = stringResource(R.string.backtrack_accuracy_label),
                        value = accText,
                        modifier = Modifier.weight(1f).testTag("backtrack_accuracy_text"),
                    )
                }

                if (recordingSnapshot.hitMaxPointsLimit) {
                    Text(
                        text = stringResource(R.string.backtrack_max_points_reached),
                        style = MaterialTheme.typography.bodySmall,
                        color = warnFg,
                    )
                }

                Button(
                    onClick = onStopRecording,
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError,
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .minimumInteractiveComponentSize()
                        .testTag("backtrack_stop_button"),
                ) {
                    Icon(imageVector = Icons.Outlined.Stop, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(text = stringResource(R.string.backtrack_stop_button))
                }
            } else {
                Button(
                    onClick = onStartRecording,
                    shape = CircleShape,
                    modifier = Modifier
                        .fillMaxWidth()
                        .minimumInteractiveComponentSize()
                        .testTag("backtrack_start_button"),
                ) {
                    Icon(imageVector = Icons.Outlined.FiberManualRecord, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(text = stringResource(R.string.backtrack_start_button))
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Info,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 2.dp).size(15.dp),
                    )
                    Text(
                        text = stringResource(R.string.backtrack_battery_note),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Text(
                    text = stringResource(R.string.backtrack_gps_warning),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 23.dp),
                )
            }

            if (stoppedSession != null && !recordingSnapshot.isRecording) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))
                BacktrackKeepPathPrompt(
                    stoppedSession = stoppedSession,
                    distanceUnit = distanceUnit,
                    timeFormat = timeFormat,
                    onSaveUnkeptPath = onSaveUnkeptPath,
                    onDiscardUnkeptSession = onDiscardUnkeptSession,
                    onGuideUnkeptSession = onGuideUnkeptSession,
                )
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))

            BacktrackSavedPathsSection(
                pathsState = pathsState,
                guideState = guideState,
                distanceUnit = distanceUnit,
                isPlacesLocked = isPlacesLocked,
                onGuideSavedPath = onGuideSavedPath,
                onPreviewSavedPath = onPreviewSavedPath,
                onRequestDeletePath = onRequestDeletePath,
                onRequestDeleteAllPaths = onRequestDeleteAllPaths,
                onUnlockSavedPaths = onUnlockSavedPaths,
            )
        }
    }
}

@Composable
private fun BacktrackKeepPathPrompt(
    stoppedSession: StoppedBacktrackSession,
    distanceUnit: DistanceUnit,
    timeFormat: TimeFormat,
    onSaveUnkeptPath: (String) -> Unit,
    onDiscardUnkeptSession: () -> Unit,
    onGuideUnkeptSession: () -> Unit,
) {
    val defaultName = stringResource(
        R.string.backtrack_default_path_name,
        Formatters.formatClockTime(stoppedSession.createdAtWallMillis, timeFormat),
    ).take(BacktrackPathValidator.MAX_NAME_LENGTH)

    var pathName by rememberSaveable(stoppedSession.createdAtWallMillis) {
        mutableStateOf(defaultName)
    }

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("backtrack_keep_path_prompt"),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = stringResource(R.string.backtrack_keep_path_title),
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = stringResource(
                    R.string.backtrack_keep_path_summary,
                    stoppedSession.points.size,
                    Formatters.formatWaypointDistance(stoppedSession.distanceMeters, distanceUnit),
                    Formatters.formatElapsedTime(stoppedSession.durationMillis),
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            OutlinedTextField(
                value = pathName,
                onValueChange = { updated -> pathName = updated.take(BacktrackPathValidator.MAX_NAME_LENGTH) },
                label = { Text(stringResource(R.string.backtrack_path_name_label)) },
                singleLine = true,
                supportingText = {
                    Text(
                        text = stringResource(
                            R.string.waypoint_char_count_format,
                            pathName.length,
                            BacktrackPathValidator.MAX_NAME_LENGTH,
                        ),
                    )
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("backtrack_path_name_input"),
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Button(
                    onClick = { onSaveUnkeptPath(pathName) },
                    shape = CircleShape,
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize()
                        .testTag("backtrack_keep_encrypted_button"),
                ) {
                    Icon(imageVector = Icons.Outlined.Save, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.backtrack_keep_encrypted_button),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                OutlinedButton(
                    onClick = onDiscardUnkeptSession,
                    shape = CircleShape,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("backtrack_discard_button"),
                ) {
                    Text(text = stringResource(R.string.backtrack_discard_button))
                }
            }

            FilledTonalButton(
                onClick = onGuideUnkeptSession,
                shape = CircleShape,
                modifier = Modifier
                    .fillMaxWidth()
                    .minimumInteractiveComponentSize()
                    .testTag("backtrack_guide_unkept_button"),
            ) {
                Icon(imageVector = Icons.Outlined.Navigation, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text(text = stringResource(R.string.backtrack_guide_me_back_button))
            }
        }
    }
}

@Composable
private fun BacktrackSavedPathsSection(
    pathsState: BacktrackLoadState,
    guideState: BacktrackGuideSessionState?,
    distanceUnit: DistanceUnit,
    isPlacesLocked: Boolean,
    onGuideSavedPath: (BacktrackPath) -> Unit,
    onPreviewSavedPath: (BacktrackPath) -> Unit,
    onRequestDeletePath: (BacktrackPath) -> Unit,
    onRequestDeleteAllPaths: () -> Unit,
    onUnlockSavedPaths: () -> Unit,
) {
    when {
        isPlacesLocked -> {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceVariant,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("backtrack_locked_notice"),
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Lock,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                        )
                        Column {
                            Text(
                                text = stringResource(R.string.backtrack_saved_paths_locked_title),
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                            )
                            Text(
                                text = stringResource(R.string.backtrack_saved_paths_locked_subtitle),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    TextButton(
                        onClick = onUnlockSavedPaths,
                        modifier = Modifier.minimumInteractiveComponentSize(),
                    ) {
                        Text(text = stringResource(R.string.app_lock_unlock_button))
                    }
                }
            }
        }

        pathsState is BacktrackLoadState.DecryptionFailed -> {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.errorContainer,
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = stringResource(R.string.places_decryption_error_title),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(onClick = onRequestDeleteAllPaths) {
                        Text(text = stringResource(R.string.backtrack_delete_all_button))
                    }
                }
            }
        }

        pathsState is BacktrackLoadState.Ready -> {
            val savedPaths = pathsState.paths
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = stringResource(R.string.backtrack_saved_paths_header, savedPaths.size),
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface,
                )
                if (savedPaths.isNotEmpty()) {
                    TextButton(
                        onClick = onRequestDeleteAllPaths,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("backtrack_delete_all_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.DeleteSweep,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = stringResource(R.string.backtrack_delete_all_button),
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                }
            }

            if (savedPaths.isEmpty()) {
                Text(
                    text = stringResource(R.string.backtrack_no_saved_paths),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    savedPaths.forEach { path ->
                        val isGuidingThis = guideState?.sourceId == path.id
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = if (isGuidingThis) {
                                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                            } else {
                                MaterialTheme.colorScheme.surfaceVariant
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("backtrack_saved_path_${path.id}"),
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = path.name,
                                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                            color = MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Text(
                                            text = stringResource(
                                                R.string.backtrack_keep_path_summary,
                                                path.points.size,
                                                Formatters.formatWaypointDistance(path.distanceMeters, distanceUnit),
                                                Formatters.formatElapsedTime(path.durationMillis),
                                            ),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                    IconButton(
                                        onClick = { onPreviewSavedPath(path) },
                                        modifier = Modifier.minimumInteractiveComponentSize(),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.Map,
                                            contentDescription = stringResource(R.string.backtrack_preview_trail_button),
                                            tint = MaterialTheme.colorScheme.primary,
                                        )
                                    }
                                    IconButton(
                                        onClick = { onRequestDeletePath(path) },
                                        modifier = Modifier
                                            .minimumInteractiveComponentSize()
                                            .testTag("backtrack_delete_path_${path.id}"),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.Delete,
                                            contentDescription = stringResource(R.string.backtrack_delete_path_action),
                                            tint = MaterialTheme.colorScheme.error,
                                        )
                                    }
                                }

                                FilledTonalButton(
                                    onClick = { onGuideSavedPath(path) },
                                    shape = CircleShape,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .minimumInteractiveComponentSize()
                                        .testTag("backtrack_guide_path_${path.id}"),
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Navigation,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp),
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(text = stringResource(R.string.backtrack_guide_me_back_button))
                                }
                            }
                        }
                    }
                }
            }
        }

        pathsState is BacktrackLoadState.Loading -> Unit
    }
}
