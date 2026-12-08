package com.compass.app.ui.backtrack

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Map
import androidx.compose.material.icons.outlined.Navigation
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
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
import com.compass.app.location.LocationStatus
import com.compass.app.ui.theme.semanticGoodColors
import com.compass.app.utils.BacktrackReturnMode
import com.compass.app.utils.Formatters
import kotlin.math.roundToInt

/**
 * Active Return-Path Guidance Card shown while guiding the user back along recorded breadcrumbs.
 */
@Composable
fun BacktrackGuideCard(
    guideState: BacktrackGuideSessionState,
    locationStatus: LocationStatus,
    headingDegrees: Float?,
    distanceUnit: DistanceUnit,
    isFacingTarget: Boolean,
    isDarkTheme: Boolean,
    onSelectReturnMode: (BacktrackReturnMode) -> Unit,
    onOpenPreviewSheet: () -> Unit,
    onStopGuide: () -> Unit,
    onRequestLocation: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val guidance = guideState.guidance
    val grantedLoc = locationStatus as? LocationStatus.Granted
    val (goodBg, goodFg) = semanticGoodColors(isDarkTheme)

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("backtrack_guide_card"),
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
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primaryContainer),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Navigation,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                    Column {
                        Text(
                            text = stringResource(R.string.backtrack_guide_me_back_button),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            text = guideState.name,
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }

                TextButton(
                    onClick = onStopGuide,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("backtrack_stop_guide_button"),
                ) {
                    Text(text = stringResource(R.string.backtrack_stop_guide_button))
                }
            }

            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                val modes = listOf(
                    BacktrackReturnMode.SAME_PATH to stringResource(R.string.backtrack_mode_same_path),
                    BacktrackReturnMode.STRAIGHT_TO_START to stringResource(R.string.backtrack_mode_straight_start),
                )
                modes.forEachIndexed { index, (mode, label) ->
                    SegmentedButton(
                        selected = guideState.returnMode == mode,
                        onClick = { onSelectReturnMode(mode) },
                        shape = SegmentedButtonDefaults.itemShape(index = index, count = modes.size),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("backtrack_mode_${mode.name.lowercase()}"),
                    ) {
                        Text(
                            text = label,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }

            if (guidance?.hasArrived == true) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = goodBg,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("backtrack_arrived_banner"),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.CheckCircle,
                            contentDescription = null,
                            tint = goodFg,
                        )
                        Column {
                            Text(
                                text = stringResource(R.string.backtrack_arrived_badge),
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = goodFg,
                            )
                            Text(
                                text = stringResource(R.string.backtrack_arrived_subtitle),
                                style = MaterialTheme.typography.bodySmall,
                                color = goodFg,
                            )
                        }
                    }
                }
            } else if (grantedLoc == null || guidance == null) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = stringResource(R.string.location_waiting_message),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f),
                        )
                        if (locationStatus is LocationStatus.Idle || locationStatus is LocationStatus.Denied) {
                            TextButton(onClick = onRequestLocation) {
                                Text(text = stringResource(R.string.enable_gps_button))
                            }
                        }
                    }
                }
            } else {
                val targetTitle = if (guidance.targetIndex == 0) {
                    stringResource(R.string.backtrack_target_start_point)
                } else {
                    stringResource(R.string.backtrack_target_point_format, guidance.targetIndex + 1)
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    BacktrackMetricBox(
                        label = stringResource(R.string.backtrack_next_point_label),
                        value = "${Formatters.formatWaypointDistance(guidance.distanceToTargetMeters, distanceUnit)} (${guidance.bearingDegrees.roundToInt()}°)",
                        subLabel = targetTitle,
                        highlightColor = if (isFacingTarget) goodFg else null,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("backtrack_guide_next_metric"),
                    )
                    BacktrackMetricBox(
                        label = stringResource(R.string.backtrack_total_left_label),
                        value = Formatters.formatWaypointDistance(guidance.totalDistanceToStartMeters, distanceUnit),
                        subLabel = "${stringResource(R.string.backtrack_points_left_label)}: ${guidance.pointsRemaining}",
                        modifier = Modifier
                            .weight(1f)
                            .testTag("backtrack_guide_total_metric"),
                    )
                }
            }

            BacktrackTrailPreviewCanvas(
                points = guideState.points,
                currentLatitude = grantedLoc?.latitude,
                currentLongitude = grantedLoc?.longitude,
                headingDegrees = headingDegrees,
                targetIndex = guidance?.targetIndex ?: guideState.currentTargetIndex,
                hasArrived = guidance?.hasArrived == true,
                distanceUnit = distanceUnit,
                isDarkTheme = isDarkTheme,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(170.dp),
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.backtrack_gps_warning),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                )
                TextButton(
                    onClick = onOpenPreviewSheet,
                    modifier = Modifier.minimumInteractiveComponentSize(),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Map,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(text = stringResource(R.string.backtrack_preview_trail_button))
                }
            }
        }
    }
}

@Composable
internal fun BacktrackMetricBox(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    subLabel: String? = null,
    highlightColor: Color? = null,
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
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
                color = highlightColor ?: MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (subLabel != null) {
                Text(
                    text = subLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}
