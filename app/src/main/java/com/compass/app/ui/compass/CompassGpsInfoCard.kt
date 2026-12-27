package com.compass.app.ui.compass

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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.GpsFixed
import androidx.compose.material.icons.outlined.LocationOff
import androidx.compose.material.icons.outlined.MyLocation
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.compass.app.R
import com.compass.app.data.AltitudeUnit
import com.compass.app.data.CoordinateFormat
import com.compass.app.location.LocationStatus
import com.compass.app.utils.Formatters
import kotlin.math.roundToInt

/**
 * Material 3 GPS info panel card below the dial showing latitude/longitude,
 * altitude, color-coded accuracy chip, and graceful permission / waiting / denied states.
 */
@Composable
fun GpsInfoCard(
    locationStatus: LocationStatus,
    altitudeUnit: AltitudeUnit,
    coordinateFormat: CoordinateFormat,
    isDarkTheme: Boolean,
    onRequestLocation: () -> Unit,
    modifier: Modifier = Modifier,
    privacyModeEnabled: Boolean = false,
    onCopyCoordinates: ((LocationStatus.Granted) -> Unit)? = null,
    onShareLocation: ((LocationStatus.Granted) -> Unit)? = null,
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("gps_info_card"),
        shape = RoundedCornerShape(CompassCardCornerRadius),
        color = MaterialTheme.colorScheme.surface,
        shadowElevation = if (isDarkTheme) 0.dp else 2.dp,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 20.dp),
        ) {
            when (locationStatus) {
                is LocationStatus.Granted -> {
                    GrantedLocationContent(
                        location = locationStatus,
                        altitudeUnit = altitudeUnit,
                        coordinateFormat = coordinateFormat,
                        isDarkTheme = isDarkTheme,
                        privacyModeEnabled = privacyModeEnabled,
                        onCopyCoordinates = onCopyCoordinates,
                        onShareLocation = onShareLocation,
                    )
                }

                LocationStatus.Idle -> {
                    LocationPromptContent(
                        title = stringResource(R.string.enable_gps_title),
                        subtitle = stringResource(R.string.enable_gps_subtitle),
                        buttonLabel = stringResource(R.string.enable_gps_button),
                        icon = Icons.Outlined.MyLocation,
                        onAction = onRequestLocation,
                        buttonTestTag = "enable_gps_button",
                    )
                }

                LocationStatus.Requesting,
                LocationStatus.WaitingForFix -> {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("gps_waiting_row"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(22.dp),
                            strokeWidth = 2.5.dp,
                            color = MaterialTheme.colorScheme.primary,
                        )
                        Text(
                            text = stringResource(R.string.location_waiting_message),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }

                LocationStatus.Denied -> {
                    LocationPromptContent(
                        title = stringResource(R.string.location_denied_title),
                        subtitle = stringResource(R.string.location_denied_subtitle),
                        buttonLabel = stringResource(R.string.retry_button),
                        icon = Icons.Outlined.LocationOff,
                        onAction = onRequestLocation,
                        isOutlinedAction = true,
                        buttonTestTag = "retry_location_button",
                    )
                }

                LocationStatus.Unavailable -> {
                    LocationStatusMessageOnly(
                        title = stringResource(R.string.location_unavailable_title),
                        subtitle = stringResource(R.string.location_unavailable_subtitle),
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun GrantedLocationContent(
    location: LocationStatus.Granted,
    altitudeUnit: AltitudeUnit,
    coordinateFormat: CoordinateFormat,
    isDarkTheme: Boolean,
    privacyModeEnabled: Boolean,
    onCopyCoordinates: ((LocationStatus.Granted) -> Unit)?,
    onShareLocation: ((LocationStatus.Granted) -> Unit)?,
) {
    var isRevealed by remember { mutableStateOf(false) }
    LaunchedEffect(privacyModeEnabled) { isRevealed = false }

    val isMasked = privacyModeEnabled && !isRevealed
    val (latText, lonText) = if (isMasked) {
        Formatters.MASKED_COORDINATE_PLACEHOLDER to Formatters.MASKED_COORDINATE_PLACEHOLDER
    } else {
        Formatters.formatCoordinates(location.latitude, location.longitude, coordinateFormat)
    }
    val altText = (location.mslAltitudeMeters ?: location.altitudeMeters)?.let { Formatters.formatAltitude(it, altitudeUnit) }
        ?: stringResource(R.string.altitude_unavailable)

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
                imageVector = Icons.Outlined.GpsFixed,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp),
            )
            Text(
                text = stringResource(R.string.gps_card_title),
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
        GpsAccuracyChip(accuracyMeters = location.accuracyMeters, isDarkTheme = isDarkTheme)
    }

    Spacer(modifier = Modifier.height(16.dp))

    FlowRow(
        modifier = Modifier
            .fillMaxWidth()
            .then(
                if (privacyModeEnabled) {
                    Modifier
                        .clip(RoundedCornerShape(14.dp))
                        .minimumInteractiveComponentSize()
                        .clickable(role = Role.Button) { isRevealed = !isRevealed }
                        .padding(vertical = 4.dp)
                } else {
                    Modifier
                },
            ),
        horizontalArrangement = Arrangement.spacedBy(18.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        CoordinateMetric(stringResource(R.string.latitude_label), latText, Modifier.testTag("gps_latitude_text"))
        CoordinateMetric(stringResource(R.string.longitude_label), lonText, Modifier.testTag("gps_longitude_text"))
        CoordinateMetric(stringResource(R.string.altitude_label), altText, Modifier.testTag("gps_altitude_text"))
    }

    if (privacyModeEnabled) {
        Spacer(modifier = Modifier.height(10.dp))
        Surface(
            onClick = { isRevealed = !isRevealed },
            shape = CircleShape,
            color = MaterialTheme.colorScheme.surfaceVariant,
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .testTag("gps_privacy_reveal_button"),
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(
                    imageVector = if (isRevealed) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(16.dp),
                )
                Text(
                    text = stringResource(if (isRevealed) R.string.privacy_tap_to_hide else R.string.privacy_tap_to_reveal),
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Medium),
                    color = MaterialTheme.colorScheme.primary,
                )
            }
        }
    }

    if (onCopyCoordinates != null || onShareLocation != null) {
        Spacer(modifier = Modifier.height(16.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (onCopyCoordinates != null) {
                FilledTonalButton(
                    onClick = { onCopyCoordinates(location) },
                    shape = CircleShape,
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize()
                        .testTag("copy_location_button"),
                ) {
                    Icon(Icons.Outlined.ContentCopy, contentDescription = null, modifier = Modifier.size(17.dp))
                    Spacer(modifier = Modifier.size(6.dp))
                    Text(
                        text = stringResource(R.string.copy_coordinates_button),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            if (onShareLocation != null) {
                FilledTonalButton(
                    onClick = { onShareLocation(location) },
                    shape = CircleShape,
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize()
                        .testTag("share_location_button"),
                ) {
                    Icon(Icons.Outlined.Share, contentDescription = null, modifier = Modifier.size(17.dp))
                    Spacer(modifier = Modifier.size(6.dp))
                    Text(
                        text = stringResource(R.string.share_location_button),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
private fun CoordinateMetric(label: String, value: String, modifier: Modifier = Modifier) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(
            text = value,
            style = MaterialTheme.typography.titleMedium.copy(
                fontFamily = MaterialTheme.typography.labelMedium.fontFamily,
                fontWeight = FontWeight.SemiBold,
            ),
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}

@Composable
private fun GpsAccuracyChip(accuracyMeters: Float?, isDarkTheme: Boolean) {
    val (bgColor, fgColor) = accuracyColors(accuracyMeters, isDarkTheme)
    val label = accuracyMeters?.let { stringResource(R.string.gps_accuracy_format, it.roundToInt()) }
        ?: stringResource(R.string.gps_accuracy_pending)
    StatusPillChip(label = label, bgColor = bgColor, fgColor = fgColor, modifier = Modifier.testTag("gps_accuracy_chip"))
}

@Composable
private fun LocationPromptContent(
    title: String,
    subtitle: String,
    buttonLabel: String,
    icon: ImageVector,
    onAction: () -> Unit,
    buttonTestTag: String,
    isOutlinedAction: Boolean = false,
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surfaceVariant),
                contentAlignment = Alignment.Center,
            ) {
                Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
            }
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(title, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold), color = MaterialTheme.colorScheme.onSurface)
                Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        val btnModifier = Modifier
            .fillMaxWidth()
            .minimumInteractiveComponentSize()
            .testTag(buttonTestTag)
        if (isOutlinedAction) {
            OutlinedButton(onClick = onAction, modifier = btnModifier, shape = CircleShape) { Text(buttonLabel) }
        } else {
            Button(
                onClick = onAction,
                modifier = btnModifier,
                shape = CircleShape,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                ),
            ) { Text(buttonLabel) }
        }
    }
}

@Composable
private fun LocationStatusMessageOnly(title: String, subtitle: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.surfaceVariant),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Outlined.LocationOff, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
        }
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold), color = MaterialTheme.colorScheme.onSurface)
            Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
