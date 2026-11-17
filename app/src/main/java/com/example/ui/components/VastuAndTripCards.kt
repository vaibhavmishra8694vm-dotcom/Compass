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
import androidx.compose.foundation.clickable
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.ScreenLockPortrait
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.ModalBottomSheetProperties
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.DistanceUnit
import com.example.data.SpeedUnit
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
import kotlin.math.roundToInt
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
 * In-memory Speed & Trip info card showing live speed (km/h, mph, m/s, or knots),
 * current GPS accuracy next to speed, "Waiting for GPS" until the first good fix,
 * distance traveled, elapsed time, max speed, "Keep screen on during trip" toggle,
 * and Start / Pause / Reset controls.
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
    speedUnit: SpeedUnit = if (distanceUnit == DistanceUnit.MILES) SpeedUnit.MPH else SpeedUnit.KMH,
    keepScreenOnDuringTrip: Boolean = true,
    tripMaxAccuracyMeters: Float = TripTracker.DEFAULT_MAX_ACCURACY_METERS,
    onSelectSpeedUnit: (SpeedUnit) -> Unit = {},
    onSetKeepScreenOnDuringTrip: (Boolean) -> Unit = {},
    onTripTick: (Long) -> Unit = {},
) {
    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(tripState.isRunning) {
        if (tripState.isRunning) {
            while (true) {
                val tick = System.currentTimeMillis()
                nowMs = tick
                onTripTick(tick)
                delay(1_000L)
            }
        } else {
            nowMs = System.currentTimeMillis()
        }
    }

    val grantedLocation = locationStatus as? LocationStatus.Granted
    val currentAccuracyMeters = tripState.latestAccuracyMeters ?: grantedLocation?.accuracyMeters
    val accuracyBadgeText = Formatters.formatAccuracyMeters(currentAccuracyMeters)
    val hasGoodFixAvailable = tripState.hasReceivedGoodFix || (
        !tripState.hasStarted &&
            grantedLocation?.accuracyMeters != null &&
            grantedLocation.accuracyMeters > 0f &&
            grantedLocation.accuracyMeters <= tripMaxAccuracyMeters
        )

    val elapsedMs = TripTracker.elapsedMillis(tripState, nowMs)
    val speedText = if (!hasGoodFixAvailable) {
        stringResource(R.string.trip_waiting_for_gps)
    } else {
        Formatters.formatSpeed(tripState.currentSpeedMps, speedUnit)
    }
    val maxSpeedText = Formatters.formatSpeed(tripState.maxSpeedMps, speedUnit)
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
        grantedLocation?.accuracyMeters?.let {
            it > tripMaxAccuracyMeters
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

            // Speed unit selector pills (km/h, mph, m/s, knots)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("trip_speed_unit_selector"),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                val unitOptions = listOf(
                    SpeedUnit.KMH to stringResource(R.string.trip_speed_unit_kmh),
                    SpeedUnit.MPH to stringResource(R.string.trip_speed_unit_mph),
                    SpeedUnit.MPS to stringResource(R.string.trip_speed_unit_mps),
                    SpeedUnit.KNOTS to stringResource(R.string.trip_speed_unit_knots),
                )
                unitOptions.forEach { (unit, label) ->
                    val isSelected = unit == speedUnit
                    Surface(
                        shape = CircleShape,
                        color = if (isSelected) {
                            MaterialTheme.colorScheme.primaryContainer
                        } else {
                            MaterialTheme.colorScheme.surfaceVariant
                        },
                        modifier = Modifier
                            .weight(1f)
                            .clip(CircleShape)
                            .clickable(role = Role.RadioButton) { onSelectSpeedUnit(unit) }
                            .testTag("trip_speed_unit_${unit.name.lowercase()}"),
                    ) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                            ),
                            color = if (isSelected) {
                                MaterialTheme.colorScheme.onPrimaryContainer
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                TripSpeedMetricCell(
                    label = stringResource(R.string.trip_speed_label),
                    value = speedText,
                    accuracyText = accuracyBadgeText,
                    isAccuracyGood = currentAccuracyMeters != null && currentAccuracyMeters <= tripMaxAccuracyMeters,
                    isDarkTheme = isDarkTheme,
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
                    text = stringResource(
                        R.string.trip_poor_accuracy_format,
                        tripMaxAccuracyMeters.roundToInt(),
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = warnFg,
                    modifier = Modifier.testTag("trip_poor_accuracy_text"),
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

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

            // Keep screen on during trip toggle
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .minimumInteractiveComponentSize()
                    .clip(RoundedCornerShape(14.dp))
                    .clickable(role = Role.Switch) {
                        onSetKeepScreenOnDuringTrip(!keepScreenOnDuringTrip)
                    }
                    .padding(vertical = 2.dp),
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
                    Icon(
                        imageVector = Icons.Outlined.ScreenLockPortrait,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp),
                    )
                    Text(
                        text = stringResource(R.string.trip_keep_screen_on_label),
                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
                Switch(
                    checked = keepScreenOnDuringTrip,
                    onCheckedChange = onSetKeepScreenOnDuringTrip,
                    modifier = Modifier.testTag("trip_keep_screen_on_switch"),
                )
            }

            // Note that trip tracking works while the app is open
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("trip_app_open_note"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = Icons.Outlined.Info,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(15.dp),
                )
                Text(
                    text = stringResource(R.string.trip_while_app_open_note),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun TripSpeedMetricCell(
    label: String,
    value: String,
    accuracyText: String?,
    isAccuracyGood: Boolean,
    isDarkTheme: Boolean,
    modifier: Modifier = Modifier,
) {
    val (goodBg, goodFg) = semanticGoodColors(isDarkTheme)
    val (warnBg, warnFg) = semanticWarningColors(isDarkTheme)
    Surface(
        modifier = modifier.semantics(mergeDescendants = true) {},
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (accuracyText != null) {
                    Surface(
                        shape = CircleShape,
                        color = if (isAccuracyGood) goodBg else warnBg,
                        modifier = Modifier.testTag("trip_speed_accuracy_badge"),
                    ) {
                        Text(
                            text = accuracyText,
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = if (isAccuracyGood) goodFg else warnFg,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                        )
                    }
                }
            }
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface,
            )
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
        properties = ModalBottomSheetProperties(securePolicy = LocalSecureFlagPolicy.current),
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
