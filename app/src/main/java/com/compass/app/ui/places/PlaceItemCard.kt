package com.compass.app.ui.places

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.Map
import androidx.compose.material.icons.outlined.Place
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.compass.app.R
import com.compass.app.data.AltitudeUnit
import com.compass.app.data.CoordinateFormat
import com.compass.app.data.DistanceUnit
import com.compass.app.data.Waypoint
import com.compass.app.location.LocationStatus
import com.compass.app.utils.Formatters
import com.compass.app.utils.GeoUtils
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun WaypointItemCard(
    waypoint: Waypoint,
    isSelectedTarget: Boolean,
    currentLocation: LocationStatus.Granted?,
    distanceUnit: DistanceUnit,
    altitudeUnit: AltitudeUnit,
    coordinateFormat: CoordinateFormat,
    isDarkTheme: Boolean,
    privacyModeEnabled: Boolean,
    onToggleTarget: () -> Unit,
    onShare: () -> Unit,
    onCopy: () -> Unit,
    onOpenInMaps: () -> Unit,
    onRename: () -> Unit,
    onDelete: () -> Unit,
    onOpenPanchangHere: (() -> Unit)? = null,
    onOpenSkyHere: (() -> Unit)? = null,
    onOpenPlannerHere: (() -> Unit)? = null,
    onTravelCheck: (() -> Unit)? = null,
) {
    var isRevealed by remember { mutableStateOf(false) }
    LaunchedEffect(privacyModeEnabled) {
        isRevealed = false
    }
    val isMasked = privacyModeEnabled && !isRevealed
    val (latText, lonText) = if (isMasked) {
        Formatters.MASKED_COORDINATE_PLACEHOLDER to Formatters.MASKED_COORDINATE_PLACEHOLDER
    } else {
        Formatters.formatCoordinates(
            latitude = waypoint.latitude,
            longitude = waypoint.longitude,
            format = coordinateFormat,
        )
    }
    val altitudeText = waypoint.altitude?.let { Formatters.formatAltitude(it, altitudeUnit) }

    val liveDistanceAndBearing = remember(
        currentLocation?.latitude,
        currentLocation?.longitude,
        waypoint.latitude,
        waypoint.longitude,
        distanceUnit,
    ) {
        currentLocation?.let { loc ->
            val meters = GeoUtils.distanceMeters(
                lat1 = loc.latitude,
                lon1 = loc.longitude,
                lat2 = waypoint.latitude,
                lon2 = waypoint.longitude,
            )
            val bearing = GeoUtils.bearingTo(
                lat1 = loc.latitude,
                lon1 = loc.longitude,
                lat2 = waypoint.latitude,
                lon2 = waypoint.longitude,
            )
            Formatters.formatWaypointDistance(meters, distanceUnit) to ((bearing.roundToInt()) % 360)
        }
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("waypoint_card_${waypoint.id}"),
        shape = RoundedCornerShape(22.dp),
        color = if (isSelectedTarget) {
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
        } else {
            MaterialTheme.colorScheme.surface
        },
        shadowElevation = if (isDarkTheme || isSelectedTarget) 0.dp else 2.dp,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    Box(
                        modifier = Modifier
                            .size(42.dp)
                            .clip(CircleShape)
                            .background(
                                if (isSelectedTarget) {
                                    MaterialTheme.colorScheme.primaryContainer
                                } else {
                                    MaterialTheme.colorScheme.surfaceVariant
                                },
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = if (isSelectedTarget) Icons.Outlined.Flag else Icons.Outlined.Place,
                            contentDescription = null,
                            tint = if (isSelectedTarget) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            modifier = Modifier.size(20.dp),
                        )
                    }

                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = waypoint.name,
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = if (altitudeText != null) {
                                "$latText, $lonText • $altitudeText"
                            } else {
                                "$latText, $lonText"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.then(
                                if (privacyModeEnabled) {
                                    Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .clickable(role = Role.Button) { isRevealed = !isRevealed }
                                        .padding(vertical = 4.dp)
                                        .testTag("waypoint_coord_${waypoint.id}")
                                } else {
                                    Modifier
                                },
                            ),
                        )
                    }
                }

                if (liveDistanceAndBearing != null) {
                    Surface(
                        shape = CircleShape,
                        color = if (isSelectedTarget) {
                            MaterialTheme.colorScheme.primaryContainer
                        } else {
                            MaterialTheme.colorScheme.surfaceVariant
                        },
                        modifier = Modifier.padding(start = 8.dp),
                    ) {
                        Text(
                            text = stringResource(
                                R.string.waypoint_live_distance_bearing,
                                liveDistanceAndBearing.first,
                                liveDistanceAndBearing.second,
                            ),
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = if (isSelectedTarget) {
                                MaterialTheme.colorScheme.onPrimaryContainer
                            } else {
                                MaterialTheme.colorScheme.onSurface
                            },
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                        )
                    }
                }
            }

            if (waypoint.note.isNotBlank()) {
                Text(
                    text = waypoint.note,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                if (isSelectedTarget) {
                    FilledTonalButton(
                        onClick = onToggleTarget,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("target_waypoint_btn_${waypoint.id}"),
                        shape = CircleShape,
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Flag,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(modifier = Modifier.size(6.dp))
                        Text(text = stringResource(R.string.waypoint_targeting_button))
                    }
                } else {
                    OutlinedButton(
                        onClick = onToggleTarget,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("target_waypoint_btn_${waypoint.id}"),
                        shape = CircleShape,
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Explore,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(modifier = Modifier.size(6.dp))
                        Text(text = stringResource(R.string.waypoint_target_button))
                    }
                }

                TextButton(
                    onClick = onShare,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("share_waypoint_btn_${waypoint.id}"),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Share,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(modifier = Modifier.size(4.dp))
                    Text(text = stringResource(R.string.waypoint_share_button))
                }

                TextButton(
                    onClick = onCopy,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("copy_waypoint_btn_${waypoint.id}"),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.ContentCopy,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(modifier = Modifier.size(4.dp))
                    Text(text = stringResource(R.string.waypoint_copy_button))
                }

                TextButton(
                    onClick = onOpenInMaps,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("maps_waypoint_btn_${waypoint.id}"),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Map,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(modifier = Modifier.size(4.dp))
                    Text(text = stringResource(R.string.waypoint_maps_button))
                }

                TextButton(
                    onClick = onRename,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("rename_waypoint_btn_${waypoint.id}"),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Edit,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(modifier = Modifier.size(4.dp))
                    Text(text = stringResource(R.string.waypoint_rename_button))
                }

                TextButton(
                    onClick = onDelete,
                    colors = ButtonDefaults.textButtonColors(
                        contentColor = MaterialTheme.colorScheme.error,
                    ),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("delete_waypoint_btn_${waypoint.id}"),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.DeleteOutline,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(modifier = Modifier.size(4.dp))
                    Text(text = stringResource(R.string.waypoint_delete_button))
                }
            }

            if (onOpenPanchangHere != null || onOpenSkyHere != null || onOpenPlannerHere != null || onTravelCheck != null) {
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    onOpenPanchangHere?.let { action ->
                        androidx.compose.material3.AssistChip(
                            onClick = action,
                            label = { Text(text = stringResource(R.string.place_action_panchang_namaz)) },
                            modifier = Modifier.testTag("place_panchang_btn_${waypoint.id}"),
                        )
                    }
                    onOpenSkyHere?.let { action ->
                        androidx.compose.material3.AssistChip(
                            onClick = action,
                            label = { Text(text = stringResource(R.string.place_action_sky_here)) },
                            modifier = Modifier.testTag("place_sky_btn_${waypoint.id}"),
                        )
                    }
                    onOpenPlannerHere?.let { action ->
                        androidx.compose.material3.AssistChip(
                            onClick = action,
                            label = { Text(text = stringResource(R.string.place_action_planner_here)) },
                            modifier = Modifier.testTag("place_planner_btn_${waypoint.id}"),
                        )
                    }
                    onTravelCheck?.let { action ->
                        androidx.compose.material3.AssistChip(
                            onClick = action,
                            label = { Text(text = stringResource(R.string.place_action_travel_check)) },
                            modifier = Modifier.testTag("place_travel_btn_${waypoint.id}"),
                        )
                    }
                }
            }
        }
    }
}
