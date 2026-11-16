package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.DirectionsRun
import androidx.compose.material.icons.outlined.DoorFront
import androidx.compose.material.icons.outlined.HomeWork
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.PrivacyTip
import androidx.compose.material.icons.outlined.RestartAlt
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.DistanceUnit
import com.example.location.LocationStatus
import com.example.sensors.roundedDegrees
import com.example.ui.PlotDirectionMark
import com.example.ui.theme.semanticGoodColors
import com.example.ui.theme.semanticWarningColors
import com.example.utils.Formatters
import com.example.utils.TripState
import com.example.utils.TripTracker
import com.example.utils.VastuUtils
import com.example.utils.VastuZone
import kotlinx.coroutines.delay

/**
 * Material 3 card showing the Vastu directional zone the phone is currently facing,
 * its traditional element & meaning from strings.xml, and a "Mark my plot direction"
 * helper for capturing the main entrance direction.
 */
@Composable
fun VastuInfoCard(
    currentHeadingDegrees: Float?,
    markedPlotDirection: PlotDirectionMark?,
    isDarkTheme: Boolean,
    onMarkPlotDirection: (Float?) -> Unit,
    onClearPlotDirection: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val activeZone = currentHeadingDegrees?.let { VastuUtils.zoneForHeading(it) } ?: VastuZone.NORTH
    val zoneCopy = vastuZoneCopy(activeZone)

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("vastu_info_card"),
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surface,
        shadowElevation = if (isDarkTheme) 0.dp else 2.dp,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            val zoneBadgeDesc = stringResource(R.string.vastu_current_zone_badge_description, zoneCopy.name)
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 8.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primaryContainer),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.HomeWork,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                    Column {
                        Text(
                            text = stringResource(R.string.vastu_card_title),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            text = zoneCopy.name,
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.testTag("vastu_current_zone_text"),
                        )
                    }
                }

                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier.semantics(mergeDescendants = true) {
                        contentDescription = zoneBadgeDesc
                    },
                ) {
                    Text(
                        text = currentHeadingDegrees?.let { "${it.roundedDegrees()}° ${activeZone.shortLabel}" }
                            ?: activeZone.shortLabel,
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                    )
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = stringResource(R.string.vastu_element_label, zoneCopy.element),
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                    color = MaterialTheme.colorScheme.primary,
                )
                Text(
                    text = zoneCopy.meaning,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.testTag("vastu_zone_meaning_text"),
                )
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))

            if (markedPlotDirection != null) {
                val markedCopy = vastuZoneCopy(markedPlotDirection.zone)
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("vastu_marked_plot_card"),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.weight(1f),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.DoorFront,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp),
                            )
                            Text(
                                text = stringResource(
                                    R.string.vastu_plot_door_result,
                                    markedCopy.name,
                                    markedPlotDirection.headingDegrees,
                                    markedPlotDirection.cardinalAbbreviation,
                                ),
                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                        TextButton(
                            onClick = onClearPlotDirection,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("vastu_clear_plot_button"),
                        ) {
                            Text(text = stringResource(R.string.vastu_plot_clear))
                        }
                    }
                }
            }

            FilledTonalButton(
                onClick = { onMarkPlotDirection(currentHeadingDegrees) },
                enabled = currentHeadingDegrees != null,
                shape = CircleShape,
                modifier = Modifier
                    .fillMaxWidth()
                    .minimumInteractiveComponentSize()
                    .testTag("mark_plot_direction_button"),
            ) {
                Icon(
                    imageVector = Icons.Outlined.DoorFront,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(text = stringResource(R.string.vastu_mark_plot_button))
            }
        }
    }
}

private data class VastuZoneCopy(
    val name: String,
    val element: String,
    val meaning: String,
)

@Composable
private fun vastuZoneCopy(zone: VastuZone): VastuZoneCopy = when (zone) {
    VastuZone.NORTH -> VastuZoneCopy(
        name = stringResource(R.string.vastu_zone_n_name),
        element = stringResource(R.string.vastu_zone_n_element),
        meaning = stringResource(R.string.vastu_zone_n_meaning),
    )
    VastuZone.NORTHEAST -> VastuZoneCopy(
        name = stringResource(R.string.vastu_zone_ne_name),
        element = stringResource(R.string.vastu_zone_ne_element),
        meaning = stringResource(R.string.vastu_zone_ne_meaning),
    )
    VastuZone.EAST -> VastuZoneCopy(
        name = stringResource(R.string.vastu_zone_e_name),
        element = stringResource(R.string.vastu_zone_e_element),
        meaning = stringResource(R.string.vastu_zone_e_meaning),
    )
    VastuZone.SOUTHEAST -> VastuZoneCopy(
        name = stringResource(R.string.vastu_zone_se_name),
        element = stringResource(R.string.vastu_zone_se_element),
        meaning = stringResource(R.string.vastu_zone_se_meaning),
    )
    VastuZone.SOUTH -> VastuZoneCopy(
        name = stringResource(R.string.vastu_zone_s_name),
        element = stringResource(R.string.vastu_zone_s_element),
        meaning = stringResource(R.string.vastu_zone_s_meaning),
    )
    VastuZone.SOUTHWEST -> VastuZoneCopy(
        name = stringResource(R.string.vastu_zone_sw_name),
        element = stringResource(R.string.vastu_zone_sw_element),
        meaning = stringResource(R.string.vastu_zone_sw_meaning),
    )
    VastuZone.WEST -> VastuZoneCopy(
        name = stringResource(R.string.vastu_zone_w_name),
        element = stringResource(R.string.vastu_zone_w_element),
        meaning = stringResource(R.string.vastu_zone_w_meaning),
    )
    VastuZone.NORTHWEST -> VastuZoneCopy(
        name = stringResource(R.string.vastu_zone_nw_name),
        element = stringResource(R.string.vastu_zone_nw_element),
        meaning = stringResource(R.string.vastu_zone_nw_meaning),
    )
}

/**
 * In-memory Speed & Trip info card showing live speed (km/h or mph), distance traveled,
 * elapsed time, max speed, and Start / Pause / Reset controls.
 */
@Composable
fun TripInfoCard(
    tripState: TripState,
    locationStatus: LocationStatus,
    distanceUnit: DistanceUnit,
    isDarkTheme: Boolean,
    onStartTrip: () -> Unit,
    onPauseTrip: () -> Unit,
    onResetTrip: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(tripState.isRunning) {
        if (tripState.isRunning) {
            while (true) {
                nowMs = System.currentTimeMillis()
                delay(1_000L)
            }
        } else {
            nowMs = System.currentTimeMillis()
        }
    }

    val elapsedMs = TripTracker.elapsedMillis(tripState, nowMs)
    val speedText = Formatters.formatSpeed(tripState.currentSpeedMps, distanceUnit)
    val maxSpeedText = Formatters.formatSpeed(tripState.maxSpeedMps, distanceUnit)
    val distanceText = Formatters.formatWaypointDistance(tripState.distanceMeters, distanceUnit)
    val elapsedText = Formatters.formatElapsedTime(elapsedMs)

    val (goodBg, goodFg) = semanticGoodColors(isDarkTheme)
    val (warnBg, warnFg) = semanticWarningColors(isDarkTheme)

    val (badgeBg, badgeFg, badgeText) = when {
        tripState.isRunning -> Triple(goodBg, goodFg, stringResource(R.string.trip_status_active))
        tripState.isPaused -> Triple(warnBg, warnFg, stringResource(R.string.trip_status_paused))
        else -> Triple(
            MaterialTheme.colorScheme.surfaceVariant,
            MaterialTheme.colorScheme.onSurfaceVariant,
            stringResource(R.string.trip_status_ready),
        )
    }

    val poorAccuracyVisible = tripState.isRunning && (
        (locationStatus as? LocationStatus.Granted)?.accuracyMeters?.let {
            it > TripTracker.MAX_ACCEPTED_ACCURACY_METERS
        } == true || tripState.lastRejectedAccuracyMeters != null
    )

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("trip_info_card"),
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
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 8.dp),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Outlined.DirectionsRun,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp),
                    )
                    Text(
                        text = stringResource(R.string.trip_card_title),
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }

                Surface(
                    shape = CircleShape,
                    color = badgeBg,
                ) {
                    Text(
                        text = badgeText,
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = badgeFg,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                TripMetricCell(
                    label = stringResource(R.string.trip_speed_label),
                    value = speedText,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("trip_speed_text"),
                )
                TripMetricCell(
                    label = stringResource(R.string.trip_distance_label),
                    value = distanceText,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("trip_distance_text"),
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                TripMetricCell(
                    label = stringResource(R.string.trip_elapsed_label),
                    value = elapsedText,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("trip_elapsed_text"),
                )
                TripMetricCell(
                    label = stringResource(R.string.trip_max_speed_label),
                    value = maxSpeedText,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("trip_max_speed_text"),
                )
            }

            if (poorAccuracyVisible) {
                Text(
                    text = stringResource(R.string.trip_poor_accuracy_note),
                    style = MaterialTheme.typography.bodySmall,
                    color = warnFg,
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (tripState.isRunning) {
                    Button(
                        onClick = onPauseTrip,
                        shape = CircleShape,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary,
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .minimumInteractiveComponentSize()
                            .testTag("trip_pause_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Pause,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.trip_pause_button),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                } else {
                    Button(
                        onClick = onStartTrip,
                        shape = CircleShape,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary,
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .minimumInteractiveComponentSize()
                            .testTag("trip_start_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.PlayArrow,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (tripState.isPaused) {
                                stringResource(R.string.trip_resume_button)
                            } else {
                                stringResource(R.string.trip_start_button)
                            },
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }

                FilledTonalButton(
                    onClick = onResetTrip,
                    enabled = tripState.hasStarted || tripState.distanceMeters > 0.0 || elapsedMs > 0L,
                    shape = CircleShape,
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize()
                        .testTag("trip_reset_button"),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.RestartAlt,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.trip_reset_button),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
private fun TripMetricCell(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier.semantics(mergeDescendants = true) {},
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
    }
}

/**
 * One-time rounded modal bottom sheet notice shown before opening the system share sheet
 * for exact GPS coordinates.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ShareLocationNoticeBottomSheet(
    onContinue: () -> Unit,
    onCancel: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onCancel,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        modifier = Modifier.testTag("share_location_notice_sheet"),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = 24.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primaryContainer),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Outlined.PrivacyTip,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(22.dp),
                    )
                }
                Text(
                    text = stringResource(R.string.share_location_notice_title),
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }

            Text(
                text = stringResource(R.string.share_location_notice_message),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            Spacer(modifier = Modifier.height(4.dp))

            Button(
                onClick = onContinue,
                shape = CircleShape,
                modifier = Modifier
                    .fillMaxWidth()
                    .minimumInteractiveComponentSize()
                    .testTag("share_notice_continue_button"),
            ) {
                Text(text = stringResource(R.string.share_location_notice_continue))
            }

            OutlinedButton(
                onClick = onCancel,
                shape = CircleShape,
                modifier = Modifier
                    .fillMaxWidth()
                    .minimumInteractiveComponentSize()
                    .testTag("share_notice_cancel_button"),
            ) {
                Text(text = stringResource(R.string.share_location_notice_cancel))
            }
        }
    }
}
