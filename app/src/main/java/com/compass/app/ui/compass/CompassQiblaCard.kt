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
import androidx.compose.material.icons.outlined.Mosque
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.compass.app.R
import com.compass.app.data.DistanceUnit
import com.compass.app.location.LocationStatus
import com.compass.app.ui.theme.qiblaAccentColor
import com.compass.app.ui.theme.semanticGoodColors
import com.compass.app.utils.Formatters
import kotlin.math.roundToInt

/**
 * Material 3 card shown when Qibla mode is active. Displays bearing + haversine distance
 * and highlights in green with "Facing Qibla" when aligned within configured tolerance.
 */
@Composable
fun QiblaInfoCard(
    locationStatus: LocationStatus,
    qiblaBearingDegrees: Double?,
    qiblaDistanceKm: Double?,
    distanceUnit: DistanceUnit,
    isFacingQibla: Boolean,
    isDarkTheme: Boolean,
    onRequestLocation: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val (goodBg, goodFg) = semanticGoodColors(isDarkTheme)
    val accent = qiblaAccentColor(isDarkTheme = isDarkTheme, isAligned = isFacingQibla)

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("qibla_info_card"),
        shape = RoundedCornerShape(CompassCardCornerRadius),
        color = if (isFacingQibla) goodBg.copy(alpha = 0.45f) else MaterialTheme.colorScheme.surface,
        shadowElevation = if (isDarkTheme || isFacingQibla) 0.dp else 2.dp,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 18.dp),
        ) {
            if (locationStatus is LocationStatus.Granted && qiblaBearingDegrees != null && qiblaDistanceKm != null) {
                val roundedBearing = qiblaBearingDegrees.roundToInt() % 360
                val formattedDistance = Formatters.formatDistance(qiblaDistanceKm, distanceUnit)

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
                                    if (isFacingQibla) goodBg else MaterialTheme.colorScheme.surfaceVariant,
                                ),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Mosque,
                                contentDescription = null,
                                tint = accent,
                                modifier = Modifier.size(20.dp),
                            )
                        }

                        Text(
                            text = stringResource(R.string.qibla_summary_format, roundedBearing, formattedDistance),
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.testTag("qibla_summary_text"),
                        )
                    }

                    if (isFacingQibla) {
                        Surface(
                            shape = CircleShape,
                            color = goodBg,
                            modifier = Modifier.testTag("facing_qibla_badge"),
                        ) {
                            Text(
                                text = stringResource(R.string.facing_qibla_badge),
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = goodFg,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                            )
                        }
                    }
                }

                locationStatus.accuracyMeters?.let { acc ->
                    Text(
                        text = stringResource(R.string.gps_accuracy_short_note_format, acc.roundToInt()),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier
                            .padding(top = 6.dp)
                            .testTag("qibla_gps_accuracy_note"),
                    )
                }
            } else {
                val showAction = locationStatus is LocationStatus.Idle || locationStatus is LocationStatus.Denied
                val buttonText = if (locationStatus is LocationStatus.Denied) {
                    stringResource(R.string.retry_button)
                } else {
                    stringResource(R.string.enable_gps_button)
                }

                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.surfaceVariant),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Mosque,
                                contentDescription = null,
                                tint = accent,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = stringResource(R.string.qibla_location_needed_title),
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = stringResource(R.string.qibla_location_needed_subtitle),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }

                    if (showAction) {
                        OutlinedButton(
                            onClick = onRequestLocation,
                            modifier = Modifier
                                .fillMaxWidth()
                                .minimumInteractiveComponentSize()
                                .testTag("qibla_enable_location_button"),
                            shape = CircleShape,
                        ) {
                            Text(text = buttonText)
                        }
                    }
                }
            }
        }
    }
}
