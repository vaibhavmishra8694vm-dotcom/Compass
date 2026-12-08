package com.compass.app.ui.compass

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.compass.app.R
import com.compass.app.data.DistanceUnit
import com.compass.app.data.Waypoint
import com.compass.app.location.LocationStatus
import com.compass.app.ui.theme.semanticGoodColors
import com.compass.app.utils.DirectionUtils
import com.compass.app.utils.Formatters
import kotlin.math.abs
import kotlin.math.roundToInt

private val LockedAccent = Color(0xFF38BDF8)

/**
 * Displays the currently locked compass bearing and live wraparound-safe steering deviation
 * ("Deviation: +12° (turn left)", "Deviation: -12° (turn right)", or "On course").
 */
@Composable
fun BearingDeviationCard(
    lockedBearingDegrees: Float,
    currentHeadingDegrees: Float?,
    isDarkTheme: Boolean,
    onUnlock: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val lockedRounded = lockedBearingDegrees.roundToInt().let { ((it % 360) + 360) % 360 }
    val deviation = currentHeadingDegrees?.let {
        DirectionUtils.calculateBearingDeviation(
            currentHeadingDegrees = it,
            lockedBearingDegrees = lockedBearingDegrees,
        )
    }

    val (goodBg, goodFg) = semanticGoodColors(isDarkTheme)
    val isOnCourse = deviation?.turnDirection == DirectionUtils.TurnDirection.ON_COURSE
    val deviationText = when (deviation?.turnDirection) {
        DirectionUtils.TurnDirection.TURN_LEFT -> stringResource(
            R.string.bearing_deviation_left,
            deviation.roundedDegrees,
        )
        DirectionUtils.TurnDirection.TURN_RIGHT -> stringResource(
            R.string.bearing_deviation_right,
            abs(deviation.roundedDegrees),
        )
        DirectionUtils.TurnDirection.ON_COURSE -> stringResource(R.string.bearing_deviation_on_course)
        null -> stringResource(R.string.locked_bearing_badge, lockedRounded)
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("bearing_deviation_card"),
        shape = RoundedCornerShape(22.dp),
        color = if (isOnCourse) goodBg.copy(alpha = 0.5f) else MaterialTheme.colorScheme.surface,
        shadowElevation = if (isDarkTheme || isOnCourse) 0.dp else 2.dp,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 20.dp, end = 8.dp, top = 14.dp, bottom = 14.dp),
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
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(
                            if (isOnCourse) goodBg else LockedAccent.copy(alpha = 0.16f),
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Lock,
                        contentDescription = null,
                        tint = if (isOnCourse) goodFg else LockedAccent,
                        modifier = Modifier.size(18.dp),
                    )
                }

                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = stringResource(R.string.locked_bearing_badge, lockedRounded),
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = if (isOnCourse) goodFg else LockedAccent,
                    )
                    Text(
                        text = deviationText,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = if (isOnCourse) goodFg else MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.testTag("bearing_deviation_text"),
                    )
                }
            }

            IconButton(
                onClick = onUnlock,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("unlock_bearing_button"),
            ) {
                Icon(
                    imageVector = Icons.Outlined.Close,
                    contentDescription = stringResource(R.string.bearing_unlock_description),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

/**
 * Material 3 card shown on the Compass screen when a saved waypoint is selected as the active Target.
 * Displays waypoint name, live distance (meters < 1 km, km/miles >= 1 km), bearing, and a green
 * "Facing target" state when aligned within ±3°.
 */
@Composable
fun TargetWaypointCard(
    waypoint: Waypoint,
    locationStatus: LocationStatus,
    targetBearingTrueDegrees: Double?,
    targetDistanceMeters: Double?,
    distanceUnit: DistanceUnit,
    isFacingTarget: Boolean,
    isDarkTheme: Boolean,
    onClearTarget: () -> Unit,
    onRequestLocation: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val (goodBg, goodFg) = semanticGoodColors(isDarkTheme)
    val accent = if (isFacingTarget) goodFg else MaterialTheme.colorScheme.tertiary

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("target_waypoint_card"),
        shape = RoundedCornerShape(22.dp),
        color = if (isFacingTarget) goodBg.copy(alpha = 0.45f) else MaterialTheme.colorScheme.surface,
        shadowElevation = if (isDarkTheme || isFacingTarget) 0.dp else 2.dp,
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
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(
                                if (isFacingTarget) goodBg else MaterialTheme.colorScheme.surfaceVariant,
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Flag,
                            contentDescription = null,
                            tint = accent,
                            modifier = Modifier.size(20.dp),
                        )
                    }

                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = waypoint.name,
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.testTag("target_waypoint_name"),
                        )
                        if (locationStatus is LocationStatus.Granted &&
                            targetBearingTrueDegrees != null &&
                            targetDistanceMeters != null
                        ) {
                            val roundedBearing = (targetBearingTrueDegrees.roundToInt()) % 360
                            val formattedDistance = Formatters.formatWaypointDistance(
                                distanceMeters = targetDistanceMeters,
                                unit = distanceUnit,
                            )
                            Text(
                                text = stringResource(
                                    R.string.target_summary_format,
                                    roundedBearing,
                                    formattedDistance,
                                ),
                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                                color = if (isFacingTarget) goodFg else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.testTag("target_waypoint_summary"),
                            )
                            locationStatus.accuracyMeters?.let { acc ->
                                Text(
                                    text = stringResource(R.string.gps_accuracy_short_note_format, acc.roundToInt()),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.testTag("target_gps_accuracy_note"),
                                )
                            }
                        } else {
                            Text(
                                text = stringResource(R.string.target_location_needed_title),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    if (isFacingTarget) {
                        Surface(
                            shape = CircleShape,
                            color = goodBg,
                            modifier = Modifier.testTag("facing_target_badge"),
                        ) {
                            Text(
                                text = stringResource(R.string.facing_target_badge),
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = goodFg,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                            )
                        }
                    }

                    TextButton(
                        onClick = onClearTarget,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("clear_target_button"),
                    ) {
                        Text(text = stringResource(R.string.clear_target_button))
                    }
                }
            }

            if (waypoint.note.isNotBlank()) {
                Text(
                    text = waypoint.note,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            if (locationStatus is LocationStatus.Idle || locationStatus is LocationStatus.Denied) {
                OutlinedButton(
                    onClick = onRequestLocation,
                    modifier = Modifier
                        .fillMaxWidth()
                        .minimumInteractiveComponentSize()
                        .testTag("target_enable_location_button"),
                    shape = CircleShape,
                ) {
                    Text(
                        text = if (locationStatus is LocationStatus.Denied) {
                            stringResource(R.string.retry_button)
                        } else {
                            stringResource(R.string.enable_gps_button)
                        },
                    )
                }
            }
        }
    }
}
