package com.example.ui.components

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.LocationOff
import androidx.compose.material.icons.outlined.Map
import androidx.compose.material.icons.outlined.MyLocation
import androidx.compose.material.icons.outlined.PinDrop
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.ModalBottomSheetProperties
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.CoordinateFormat
import com.example.data.CoordinatePrecision
import com.example.location.LocationStatus
import com.example.ui.theme.semanticErrorColors
import com.example.ui.theme.semanticGoodColors
import com.example.ui.theme.semanticWarningColors
import com.example.utils.Formatters
import kotlin.math.roundToInt

/**
 * Pure intent & clipboard dispatchers for sharing, copying, and opening coordinates in Maps
 * without requesting any network permissions or making any network calls.
 */
object LocationShareActions {

    fun sharePlainText(
        context: Context,
        text: String,
        chooserTitle: String,
    ) {
        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, text)
        }
        val chooser = Intent.createChooser(sendIntent, chooserTitle)
        runCatching { context.startActivity(chooser) }
    }

    fun copyPlainText(
        context: Context,
        clipLabel: String,
        text: String,
    ): Boolean = runCatching {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
            ?: return@runCatching false
        clipboard.setPrimaryClip(ClipData.newPlainText(clipLabel, text))
        true
    }.getOrDefault(false)

    fun openInMaps(
        context: Context,
        latitude: Double,
        longitude: Double,
        precision: CoordinatePrecision,
        label: String? = null,
        onUnavailable: () -> Unit = {},
    ) {
        val (latStr, lonStr) = Formatters.formatShareCoordinates(latitude, longitude, precision)
        val cleanLabel = label?.trim()?.takeIf { it.isNotEmpty() } ?: "My location"
        val geoUri = Uri.parse("geo:$latStr,$lonStr?q=$latStr,$lonStr(${Uri.encode(cleanLabel)})")
        val geoIntent = Intent(Intent.ACTION_VIEW, geoUri)
        try {
            context.startActivity(geoIntent)
            return
        } catch (_: ActivityNotFoundException) {
            // Fall through to standard https maps URL
        } catch (_: Exception) {
            // Fall through to standard https maps URL
        }

        val webUri = Uri.parse("https://www.google.com/maps/search/?api=1&query=$latStr,$lonStr")
        val webIntent = Intent(Intent.ACTION_VIEW, webUri)
        try {
            context.startActivity(webIntent)
        } catch (_: Exception) {
            onUnavailable()
        }
    }
}

/**
 * Material 3 rounded modal bottom sheet for sharing, copying, or opening the user's current
 * GPS coordinates in an installed maps app.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ShareLocationBottomSheet(
    locationStatus: LocationStatus,
    coordinateFormat: CoordinateFormat,
    coordinatePrecision: CoordinatePrecision,
    isDarkTheme: Boolean,
    privacyModeEnabled: Boolean,
    onRequestLocation: () -> Unit,
    onShareText: (String) -> Unit,
    onCopyCoordinatesOnly: (String) -> Unit,
    onCopyFullText: (String) -> Unit,
    onOpenInMaps: (Double, Double) -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var isRevealed by remember { mutableStateOf(false) }
    var showCopyOptions by remember { mutableStateOf(false) }
    var waitingForBetterFix by remember { mutableStateOf(false) }

    val grantedLocation = locationStatus as? LocationStatus.Granted
    val accuracyMeters = grantedLocation?.accuracyMeters
    val isPoorAccuracy = accuracyMeters != null && accuracyMeters.isFinite() && accuracyMeters > 50f

    LaunchedEffect(privacyModeEnabled) {
        isRevealed = false
    }

    LaunchedEffect(accuracyMeters) {
        if (accuracyMeters != null && accuracyMeters <= 50f) {
            waitingForBetterFix = false
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        properties = ModalBottomSheetProperties(securePolicy = LocalSecureFlagPolicy.current),
        containerColor = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        modifier = Modifier.testTag("share_my_location_sheet"),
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
                        imageVector = Icons.Outlined.Share,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(22.dp),
                    )
                }
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        text = stringResource(R.string.share_my_location_sheet_title),
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = stringResource(R.string.share_my_location_sheet_subtitle),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            if (grantedLocation != null) {
                val isMasked = privacyModeEnabled && !isRevealed
                val (formattedLat, formattedLon) = if (isMasked) {
                    Formatters.MASKED_COORDINATE_PLACEHOLDER to Formatters.MASKED_COORDINATE_PLACEHOLDER
                } else {
                    val (roundedLat, roundedLon) = Formatters.roundCoordinatesForPrecision(
                        latitude = grantedLocation.latitude,
                        longitude = grantedLocation.longitude,
                        precision = coordinatePrecision,
                    )
                    Formatters.formatCoordinates(
                        latitude = roundedLat,
                        longitude = roundedLon,
                        format = coordinateFormat,
                    )
                }
                val decimalOnly = Formatters.buildShareCoordinatesOnly(
                    latitude = grantedLocation.latitude,
                    longitude = grantedLocation.longitude,
                    precision = coordinatePrecision,
                )
                val fullShareText = Formatters.buildShareText(
                    latitude = grantedLocation.latitude,
                    longitude = grantedLocation.longitude,
                    accuracyMeters = grantedLocation.accuracyMeters,
                    precision = coordinatePrecision,
                )

                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .then(
                                if (privacyModeEnabled) {
                                    Modifier
                                        .clickable(role = Role.Button) { isRevealed = !isRevealed }
                                } else {
                                    Modifier
                                },
                            )
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = "$formattedLat, $formattedLon",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(end = 8.dp)
                                    .testTag("share_sheet_coordinates_text"),
                            )

                            val (accBg, accFg) = when {
                                accuracyMeters == null -> semanticWarningColors(isDarkTheme)
                                accuracyMeters < 10f -> semanticGoodColors(isDarkTheme)
                                accuracyMeters <= 50f -> semanticWarningColors(isDarkTheme)
                                else -> semanticErrorColors(isDarkTheme)
                            }
                            val accLabel = accuracyMeters?.let {
                                stringResource(R.string.gps_accuracy_format, it.roundToInt().coerceAtLeast(1))
                            } ?: stringResource(R.string.gps_accuracy_pending)

                            Surface(
                                shape = CircleShape,
                                color = accBg,
                                modifier = Modifier.testTag("share_sheet_accuracy_chip"),
                            ) {
                                Text(
                                    text = accLabel,
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = accFg,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                )
                            }
                        }

                        if (privacyModeEnabled) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Icon(
                                    imageVector = if (isRevealed) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(15.dp),
                                )
                                Text(
                                    text = stringResource(
                                        if (isRevealed) R.string.privacy_tap_to_hide else R.string.privacy_tap_to_reveal,
                                    ),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                            }
                        }
                    }
                }

                if (isPoorAccuracy && accuracyMeters != null) {
                    val (warnBg, warnFg) = semanticWarningColors(isDarkTheme)
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = warnBg,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("share_poor_accuracy_card"),
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.WarningAmber,
                                    contentDescription = null,
                                    tint = warnFg,
                                    modifier = Modifier.size(20.dp),
                                )
                                Text(
                                    text = stringResource(
                                        R.string.share_gps_poor_accuracy_message,
                                        accuracyMeters.roundToInt().coerceAtLeast(1),
                                    ),
                                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                    color = warnFg,
                                )
                            }

                            if (waitingForBetterFix) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(16.dp),
                                        strokeWidth = 2.dp,
                                        color = warnFg,
                                    )
                                    Text(
                                        text = stringResource(R.string.share_gps_waiting_for_better_fix),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = warnFg,
                                    )
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                OutlinedButton(
                                    onClick = {
                                        waitingForBetterFix = true
                                        onRequestLocation()
                                    },
                                    shape = CircleShape,
                                    modifier = Modifier
                                        .weight(1f)
                                        .minimumInteractiveComponentSize()
                                        .testTag("share_wait_better_fix_button"),
                                ) {
                                    Text(
                                        text = stringResource(R.string.share_gps_wait_button),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                FilledTonalButton(
                                    onClick = { onShareText(fullShareText) },
                                    shape = CircleShape,
                                    modifier = Modifier
                                        .weight(1f)
                                        .minimumInteractiveComponentSize()
                                        .testTag("share_anyway_button"),
                                ) {
                                    Text(
                                        text = stringResource(R.string.share_gps_anyway_button),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                    }
                }

                // Three primary actions: Share, Copy, Open in Maps
                Button(
                    onClick = { onShareText(fullShareText) },
                    shape = CircleShape,
                    modifier = Modifier
                        .fillMaxWidth()
                        .minimumInteractiveComponentSize()
                        .testTag("share_sheet_share_button"),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Share,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.size(8.dp))
                    Text(text = stringResource(R.string.share_location_button))
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    FilledTonalButton(
                        onClick = { showCopyOptions = !showCopyOptions },
                        shape = CircleShape,
                        modifier = Modifier
                            .weight(1f)
                            .minimumInteractiveComponentSize()
                            .testTag("share_sheet_copy_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.ContentCopy,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.size(6.dp))
                        Text(
                            text = stringResource(R.string.copy_coordinates_button),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }

                    OutlinedButton(
                        onClick = {
                            onOpenInMaps(grantedLocation.latitude, grantedLocation.longitude)
                        },
                        shape = CircleShape,
                        modifier = Modifier
                            .weight(1f)
                            .minimumInteractiveComponentSize()
                            .testTag("share_sheet_open_maps_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Map,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.size(6.dp))
                        Text(
                            text = stringResource(R.string.share_open_in_maps_button),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }

                AnimatedVisibility(visible = showCopyOptions) {
                    CopyOptionsCard(
                        coordinatesPreview = if (isMasked) {
                            Formatters.MASKED_COORDINATE_PLACEHOLDER
                        } else {
                            decimalOnly
                        },
                        onCopyCoordinatesOnly = {
                            showCopyOptions = false
                            onCopyCoordinatesOnly(decimalOnly)
                        },
                        onCopyFullText = {
                            showCopyOptions = false
                            onCopyFullText(fullShareText)
                        },
                    )
                }
            } else {
                ShareSheetMissingLocationContent(
                    locationStatus = locationStatus,
                    onRequestLocation = onRequestLocation,
                )
            }
        }
    }
}

/**
 * Bottom sheet offering the two Copy formats ("Coordinates only" and "Full text with link")
 * for saved places in [com.example.ui.PlacesScreen].
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CopyLocationOptionsBottomSheet(
    coordinatesPreview: String,
    privacyModeEnabled: Boolean,
    onCopyCoordinatesOnly: () -> Unit,
    onCopyFullText: () -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        properties = ModalBottomSheetProperties(securePolicy = LocalSecureFlagPolicy.current),
        containerColor = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        modifier = Modifier.testTag("copy_options_bottom_sheet"),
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
            Text(
                text = stringResource(R.string.copy_coordinates_button),
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onSurface,
            )

            CopyOptionsCard(
                coordinatesPreview = if (privacyModeEnabled) {
                    Formatters.MASKED_COORDINATE_PLACEHOLDER
                } else {
                    coordinatesPreview
                },
                onCopyCoordinatesOnly = onCopyCoordinatesOnly,
                onCopyFullText = onCopyFullText,
            )
        }
    }
}

@Composable
private fun CopyOptionsCard(
    coordinatesPreview: String,
    onCopyCoordinatesOnly: () -> Unit,
    onCopyFullText: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            ListItem(
                headlineContent = {
                    Text(
                        text = stringResource(R.string.share_copy_coordinates_only),
                        fontWeight = FontWeight.Medium,
                    )
                },
                supportingContent = {
                    Text(
                        text = "$coordinatesPreview • ${stringResource(R.string.share_copy_coordinates_only_subtitle)}",
                    )
                },
                leadingContent = {
                    Icon(
                        imageVector = Icons.Outlined.PinDrop,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                    )
                },
                colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                modifier = Modifier
                    .fillMaxWidth()
                    .minimumInteractiveComponentSize()
                    .clickable(role = Role.Button, onClick = onCopyCoordinatesOnly)
                    .testTag("copy_option_coordinates_only"),
            )

            HorizontalDivider(
                modifier = Modifier.padding(horizontal = 16.dp),
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
            )

            ListItem(
                headlineContent = {
                    Text(
                        text = stringResource(R.string.share_copy_full_text),
                        fontWeight = FontWeight.Medium,
                    )
                },
                supportingContent = {
                    Text(text = stringResource(R.string.share_copy_full_text_subtitle))
                },
                leadingContent = {
                    Icon(
                        imageVector = Icons.Outlined.Link,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                    )
                },
                colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                modifier = Modifier
                    .fillMaxWidth()
                    .minimumInteractiveComponentSize()
                    .clickable(role = Role.Button, onClick = onCopyFullText)
                    .testTag("copy_option_full_text"),
            )
        }
    }
}

@Composable
private fun ShareSheetMissingLocationContent(
    locationStatus: LocationStatus,
    onRequestLocation: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            when (locationStatus) {
                LocationStatus.Requesting,
                LocationStatus.WaitingForFix -> {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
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
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.LocationOff,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.error,
                        )
                        Text(
                            text = stringResource(R.string.location_denied_subtitle),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Button(
                        onClick = onRequestLocation,
                        shape = CircleShape,
                        modifier = Modifier
                            .fillMaxWidth()
                            .minimumInteractiveComponentSize()
                            .testTag("share_sheet_retry_location_button"),
                    ) {
                        Text(text = stringResource(R.string.retry_button))
                    }
                }

                LocationStatus.Unavailable -> {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.LocationOff,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            text = stringResource(R.string.location_unavailable_subtitle),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }

                LocationStatus.Idle,
                is LocationStatus.Granted -> {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.MyLocation,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                        )
                        Text(
                            text = stringResource(R.string.enable_gps_subtitle),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Button(
                        onClick = onRequestLocation,
                        shape = CircleShape,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary,
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .minimumInteractiveComponentSize()
                            .testTag("share_sheet_enable_location_button"),
                    ) {
                        Text(text = stringResource(R.string.enable_gps_button))
                    }
                }
            }
        }
    }
}
