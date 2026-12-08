package com.compass.app.ui.compass

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material.icons.outlined.DoorFront
import androidx.compose.material.icons.outlined.HomeWork
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.compass.app.R
import com.compass.app.sensors.roundedDegrees
import com.compass.app.utils.VastuUtils
import com.compass.app.utils.VastuZone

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
        shape = RoundedCornerShape(CompassCardCornerRadius),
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
