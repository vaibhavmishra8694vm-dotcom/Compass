package com.compass.app.ui.trip

import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.automirrored.outlined.DirectionsRun
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.RestartAlt
import androidx.compose.material.icons.outlined.ScreenLockPortrait
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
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
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.compass.app.R
import com.compass.app.data.DistanceUnit
import com.compass.app.data.SpeedUnit
import com.compass.app.location.LocationStatus
import com.compass.app.ui.theme.semanticGoodColors
import com.compass.app.ui.theme.semanticWarningColors
import com.compass.app.utils.Formatters
import com.compass.app.utils.TripState
import com.compass.app.utils.TripTracker
import kotlin.math.roundToInt
import kotlinx.coroutines.delay

private const val TRIP_TICK_INTERVAL_MS = 1_000L

/**
 * In-memory Speed & Trip info card showing live speed (km/h, mph, m/s, or knots),
 * current GPS accuracy next to speed, distance traveled, elapsed time, max speed,
 * "Keep screen on during trip" toggle, and Start / Pause / Reset controls.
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
                delay(TRIP_TICK_INTERVAL_MS)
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
        grantedLocation?.accuracyMeters?.let { it > tripMaxAccuracyMeters } == true ||
            tripState.lastRejectedAccuracyMeters != null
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

                Surface(shape = CircleShape, color = badgeBg) {
                    Text(
                        text = badgeText,
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = badgeFg,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                    )
                }
            }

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
                        color = if (isSelected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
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
                            color = if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                            textAlign = TextAlign.Center,
                        )
                    }
                }
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                TripSpeedMetricCell(
                    label = stringResource(R.string.trip_speed_label),
                    value = speedText,
                    accuracyText = accuracyBadgeText,
                    isAccuracyGood = currentAccuracyMeters != null && currentAccuracyMeters <= tripMaxAccuracyMeters,
                    isDarkTheme = isDarkTheme,
                    modifier = Modifier.weight(1f).testTag("trip_speed_text"),
                )
                val distanceUncertaintySubtitle = if (tripState.distanceMeters > 0.0 && tripState.distanceUncertaintyMeters >= 1.0) {
                    if (distanceUnit == DistanceUnit.MILES) {
                        val ft = Formatters.metersToFeet(tripState.distanceUncertaintyMeters).roundToInt()
                        "±$ft ft GPS"
                    } else {
                        stringResource(
                            R.string.trip_distance_uncertainty_format,
                            tripState.distanceUncertaintyMeters.roundToInt(),
                        )
                    }
                } else {
                    null
                }
                TripMetricCell(
                    label = stringResource(R.string.trip_distance_label),
                    value = distanceText,
                    subtitle = distanceUncertaintySubtitle,
                    modifier = Modifier.weight(1f).testTag("trip_distance_text"),
                )
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                TripMetricCell(
                    label = stringResource(R.string.trip_elapsed_label),
                    value = elapsedText,
                    modifier = Modifier.weight(1f).testTag("trip_elapsed_text"),
                )
                TripMetricCell(
                    label = stringResource(R.string.trip_max_speed_label),
                    value = maxSpeedText,
                    modifier = Modifier.weight(1f).testTag("trip_max_speed_text"),
                )
            }

            if (poorAccuracyVisible) {
                Text(
                    text = stringResource(R.string.trip_poor_accuracy_format, tripMaxAccuracyMeters.roundToInt()),
                    style = MaterialTheme.typography.bodySmall,
                    color = warnFg,
                    modifier = Modifier.testTag("trip_poor_accuracy_text"),
                )
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                if (tripState.isRunning) {
                    Button(
                        onClick = onPauseTrip,
                        shape = CircleShape,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary,
                        ),
                        modifier = Modifier.weight(1f).minimumInteractiveComponentSize().testTag("trip_pause_button"),
                    ) {
                        Icon(Icons.Outlined.Pause, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(stringResource(R.string.trip_pause_button), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                } else {
                    Button(
                        onClick = onStartTrip,
                        shape = CircleShape,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary,
                        ),
                        modifier = Modifier.weight(1f).minimumInteractiveComponentSize().testTag("trip_start_button"),
                    ) {
                        Icon(Icons.Outlined.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (tripState.isPaused) stringResource(R.string.trip_resume_button) else stringResource(R.string.trip_start_button),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }

                FilledTonalButton(
                    onClick = onResetTrip,
                    enabled = tripState.hasStarted || tripState.distanceMeters > 0.0 || elapsedMs > 0L,
                    shape = CircleShape,
                    modifier = Modifier.weight(1f).minimumInteractiveComponentSize().testTag("trip_reset_button"),
                ) {
                    Icon(Icons.Outlined.RestartAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(stringResource(R.string.trip_reset_button), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .minimumInteractiveComponentSize()
                    .clip(RoundedCornerShape(14.dp))
                    .clickable(role = Role.Switch) { onSetKeepScreenOnDuringTrip(!keepScreenOnDuringTrip) }
                    .padding(vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f).padding(end = 8.dp),
                ) {
                    Icon(Icons.Outlined.ScreenLockPortrait, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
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

            Row(
                modifier = Modifier.fillMaxWidth().testTag("trip_app_open_note"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(Icons.Outlined.Info, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(15.dp))
                Text(
                    text = "${stringResource(R.string.trip_while_app_open_note)} ${stringResource(R.string.gps_accuracy_dominance_note)}",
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
                Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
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
            Text(value, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold), color = MaterialTheme.colorScheme.onSurface)
        }
    }
}

@Composable
private fun TripMetricCell(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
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
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(value, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold), color = MaterialTheme.colorScheme.onSurface)
            if (subtitle != null) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.testTag("trip_distance_uncertainty_text"),
                )
            }
        }
    }
}
