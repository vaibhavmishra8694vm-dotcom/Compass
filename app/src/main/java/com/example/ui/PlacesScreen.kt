package com.example.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.EnhancedEncryption
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.LockReset
import androidx.compose.material.icons.outlined.Map
import androidx.compose.material.icons.outlined.Place
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.ModalBottomSheetProperties
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.AltitudeUnit
import com.example.data.CoordinateFormat
import com.example.data.CoordinatePrecision
import com.example.data.DistanceUnit
import com.example.data.Waypoint
import com.example.data.WaypointValidator
import com.example.data.WaypointsLoadState
import com.example.location.LocationStatus
import com.example.ui.components.AppLockGateScreen
import com.example.ui.components.CopyLocationOptionsBottomSheet
import com.example.ui.components.LocalSecureFlagPolicy
import com.example.ui.theme.semanticErrorColors
import com.example.utils.Formatters
import com.example.utils.GeoUtils
import kotlin.math.roundToInt

/**
 * Offline encrypted "Places" (saved waypoints) screen.
 * Styled with GPay-inspired elevated cards (no harsh borders), pill status badges,
 * and smooth rounded modal bottom sheets for adding, renaming, deleting, and resetting.
 */
@Composable
fun PlacesScreen(
    waypointsState: WaypointsLoadState,
    selectedTargetId: String?,
    locationStatus: LocationStatus,
    distanceUnit: DistanceUnit,
    altitudeUnit: AltitudeUnit,
    coordinateFormat: CoordinateFormat,
    isDarkTheme: Boolean,
    onRequestLocation: () -> Unit,
    onAddWaypoint: (name: String, latitude: Double, longitude: Double, altitude: Double?, note: String) -> Unit,
    onRenameWaypoint: (id: String, newName: String) -> Unit,
    onDeleteWaypoint: (id: String) -> Unit,
    onSelectTarget: (id: String?) -> Unit,
    onResetSavedPlaces: () -> Unit,
    modifier: Modifier = Modifier,
    addLocationTrigger: Int = 0,
    privacyModeEnabled: Boolean = false,
    sharedCoordinatePrecision: CoordinatePrecision = CoordinatePrecision.EXACT,
    isPlacesLocked: Boolean = false,
    onPromptActiveChanged: (Boolean) -> Unit = {},
    onUnlocked: () -> Unit = {},
    onShareWaypoint: (Waypoint) -> Unit = {},
    onCopyWaypointText: (text: String, isFullText: Boolean) -> Unit = { _, _ -> },
    onOpenWaypointInMaps: (Waypoint) -> Unit = {},
) {
    if (isPlacesLocked) {
        AppLockGateScreen(
            onPromptActiveChanged = onPromptActiveChanged,
            onUnlocked = onUnlocked,
            shouldAutoPrompt = false,
            screenTitle = stringResource(R.string.places_locked_title),
            screenSubtitle = stringResource(R.string.places_locked_subtitle),
            consumeBackNavigation = false,
            modifier = modifier.testTag("places_locked_gate"),
        )
        return
    }

    var pendingAddAfterFix by remember { mutableStateOf(false) }
    var showAddSheet by remember { mutableStateOf(false) }
    var capturedLocation by remember { mutableStateOf<LocationStatus.Granted?>(null) }
    var renamingWaypoint by remember { mutableStateOf<Waypoint?>(null) }
    var deletingWaypoint by remember { mutableStateOf<Waypoint?>(null) }
    var copyingWaypoint by remember { mutableStateOf<Waypoint?>(null) }
    var showResetConfirmSheet by remember { mutableStateOf(false) }

    val grantedLocation = locationStatus as? LocationStatus.Granted

    // Handle external pill-FAB trigger for adding current location
    LaunchedEffect(addLocationTrigger) {
        if (addLocationTrigger > 0 && waypointsState is WaypointsLoadState.Ready) {
            val current = grantedLocation
            if (current != null) {
                capturedLocation = current
                showAddSheet = true
            } else {
                pendingAddAfterFix = true
                onRequestLocation()
            }
        }
    }

    LaunchedEffect(grantedLocation, pendingAddAfterFix) {
        if (pendingAddAfterFix && grantedLocation != null) {
            pendingAddAfterFix = false
            capturedLocation = grantedLocation
            showAddSheet = true
        }
    }

    LaunchedEffect(locationStatus) {
        if (locationStatus is LocationStatus.Denied || locationStatus is LocationStatus.Unavailable) {
            pendingAddAfterFix = false
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 20.dp),
    ) {
        Spacer(modifier = Modifier.height(8.dp))

        val encryptedBadgeDesc = stringResource(R.string.places_encrypted_badge_description)
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = stringResource(R.string.places_title),
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 8.dp)
                    .semantics { heading() },
            )

            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primaryContainer,
                modifier = Modifier.semantics(mergeDescendants = true) {
                    contentDescription = encryptedBadgeDesc
                },
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.EnhancedEncryption,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(13.dp),
                    )
                    Text(
                        text = stringResource(R.string.places_encrypted_badge),
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                }
            }
        }

        if (waypointsState is WaypointsLoadState.Ready && grantedLocation == null) {
            Spacer(modifier = Modifier.height(10.dp))
            val hintText = when (locationStatus) {
                LocationStatus.Requesting, LocationStatus.WaitingForFix ->
                    stringResource(R.string.places_waiting_gps_hint)
                LocationStatus.Denied, LocationStatus.Unavailable, LocationStatus.Idle ->
                    stringResource(R.string.places_gps_needed_hint)
                is LocationStatus.Granted -> ""
            }
            if (hintText.isNotEmpty()) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    ) {
                        if (locationStatus is LocationStatus.Requesting || locationStatus is LocationStatus.WaitingForFix) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                        Text(
                            text = hintText,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        when (waypointsState) {
            WaypointsLoadState.Loading -> {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentAlignment = Alignment.Center,
                ) {
                    CircularProgressIndicator(modifier = Modifier.testTag("places_loading_indicator"))
                }
            }

            WaypointsLoadState.DecryptionFailed -> {
                DecryptionFailedCard(
                    isDarkTheme = isDarkTheme,
                    onRequestReset = { showResetConfirmSheet = true },
                    modifier = Modifier.padding(top = 8.dp),
                )
            }

            is WaypointsLoadState.Ready -> {
                if (waypointsState.waypoints.isEmpty()) {
                    PlacesEmptyStateCard(
                        isDarkTheme = isDarkTheme,
                        modifier = Modifier.padding(top = 8.dp),
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .testTag("places_list"),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                        contentPadding = PaddingValues(bottom = 96.dp),
                    ) {
                        items(
                            items = waypointsState.waypoints,
                            key = { it.id },
                        ) { waypoint ->
                            WaypointItemCard(
                                waypoint = waypoint,
                                isSelectedTarget = waypoint.id == selectedTargetId,
                                currentLocation = grantedLocation,
                                distanceUnit = distanceUnit,
                                altitudeUnit = altitudeUnit,
                                coordinateFormat = coordinateFormat,
                                isDarkTheme = isDarkTheme,
                                privacyModeEnabled = privacyModeEnabled,
                                onToggleTarget = {
                                    onSelectTarget(if (waypoint.id == selectedTargetId) null else waypoint.id)
                                },
                                onShare = { onShareWaypoint(waypoint) },
                                onCopy = { copyingWaypoint = waypoint },
                                onOpenInMaps = { onOpenWaypointInMaps(waypoint) },
                                onRename = { renamingWaypoint = waypoint },
                                onDelete = { deletingWaypoint = waypoint },
                            )
                        }
                    }
                }
            }
        }
    }

    val locForAdd = capturedLocation
    if (showAddSheet && locForAdd != null) {
        AddWaypointBottomSheet(
            location = locForAdd,
            altitudeUnit = altitudeUnit,
            coordinateFormat = coordinateFormat,
            privacyModeEnabled = privacyModeEnabled,
            onDismiss = { showAddSheet = false },
            onSave = { name, note ->
                onAddWaypoint(
                    name,
                    locForAdd.latitude,
                    locForAdd.longitude,
                    locForAdd.altitudeMeters,
                    note,
                )
                showAddSheet = false
            },
        )
    }

    renamingWaypoint?.let { waypoint ->
        RenameWaypointBottomSheet(
            initialName = waypoint.name,
            onDismiss = { renamingWaypoint = null },
            onSave = { newName ->
                onRenameWaypoint(waypoint.id, newName)
                renamingWaypoint = null
            },
        )
    }

    deletingWaypoint?.let { waypoint ->
        DeleteWaypointBottomSheet(
            waypointName = waypoint.name,
            onDismiss = { deletingWaypoint = null },
            onConfirmDelete = {
                onDeleteWaypoint(waypoint.id)
                deletingWaypoint = null
            },
        )
    }

    if (showResetConfirmSheet) {
        ResetPlacesBottomSheet(
            onConfirmReset = {
                showResetConfirmSheet = false
                onResetSavedPlaces()
            },
            onDismiss = { showResetConfirmSheet = false },
        )
    }

    copyingWaypoint?.let { waypoint ->
        val coordsOnly = Formatters.buildShareCoordinatesOnly(
            latitude = waypoint.latitude,
            longitude = waypoint.longitude,
            precision = sharedCoordinatePrecision,
        )
        val fullShareText = Formatters.buildShareText(
            latitude = waypoint.latitude,
            longitude = waypoint.longitude,
            accuracyMeters = null,
            precision = sharedCoordinatePrecision,
            label = waypoint.name,
        )
        CopyLocationOptionsBottomSheet(
            coordinatesPreview = coordsOnly,
            privacyModeEnabled = privacyModeEnabled,
            onCopyCoordinatesOnly = {
                copyingWaypoint = null
                onCopyWaypointText(coordsOnly, false)
            },
            onCopyFullText = {
                copyingWaypoint = null
                onCopyWaypointText(fullShareText, true)
            },
            onDismiss = { copyingWaypoint = null },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun WaypointItemCard(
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
                            modifier = Modifier
                                .then(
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
        }
    }
}

@Composable
private fun PlacesEmptyStateCard(
    isDarkTheme: Boolean,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("places_empty_state"),
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surface,
        shadowElevation = if (isDarkTheme) 0.dp else 2.dp,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(60.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Outlined.Place,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(28.dp),
                )
            }
            Text(
                text = stringResource(R.string.places_empty_title),
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
            )
            Text(
                text = stringResource(R.string.places_empty_subtitle),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }
    }
}

@Composable
private fun DecryptionFailedCard(
    isDarkTheme: Boolean,
    onRequestReset: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val (errBg, errFg) = semanticErrorColors(isDarkTheme)

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("places_decryption_error_card"),
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surface,
        shadowElevation = if (isDarkTheme) 0.dp else 2.dp,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 22.dp, vertical = 24.dp),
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
                        .background(errBg),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Outlined.LockReset,
                        contentDescription = null,
                        tint = errFg,
                        modifier = Modifier.size(22.dp),
                    )
                }
                Text(
                    text = stringResource(R.string.places_decryption_error_title),
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }

            Text(
                text = stringResource(R.string.places_decryption_error_subtitle),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            Button(
                onClick = onRequestReset,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.error,
                    contentColor = MaterialTheme.colorScheme.onError,
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .minimumInteractiveComponentSize()
                    .testTag("reset_saved_places_button"),
                shape = CircleShape,
            ) {
                Text(text = stringResource(R.string.places_reset_button))
            }
        }
    }
}

/**
 * Rounded modal bottom sheet for saving a new encrypted waypoint from the current GPS fix.
 * Shared across the Places tab and the Compass screen's pill FAB.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddWaypointBottomSheet(
    location: LocationStatus.Granted,
    altitudeUnit: AltitudeUnit,
    coordinateFormat: CoordinateFormat,
    onDismiss: () -> Unit,
    onSave: (name: String, note: String) -> Unit,
    privacyModeEnabled: Boolean = false,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var name by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    var isRevealed by remember { mutableStateOf(false) }
    val isMasked = privacyModeEnabled && !isRevealed
    val (latText, lonText) = if (isMasked) {
        Formatters.MASKED_COORDINATE_PLACEHOLDER to Formatters.MASKED_COORDINATE_PLACEHOLDER
    } else {
        Formatters.formatCoordinates(
            latitude = location.latitude,
            longitude = location.longitude,
            format = coordinateFormat,
        )
    }
    val altText = location.altitudeMeters?.let { Formatters.formatAltitude(it, altitudeUnit) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        properties = ModalBottomSheetProperties(securePolicy = LocalSecureFlagPolicy.current),
        containerColor = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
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
                text = stringResource(R.string.add_waypoint_dialog_title),
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onSurface,
            )

            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primaryContainer,
                modifier = if (privacyModeEnabled) {
                    Modifier
                        .clip(CircleShape)
                        .minimumInteractiveComponentSize()
                        .clickable(role = Role.Button) { isRevealed = !isRevealed }
                } else {
                    Modifier
                },
            ) {
                Text(
                    text = if (altText != null) "$latText, $lonText • $altText" else "$latText, $lonText",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                )
            }

            OutlinedTextField(
                value = name,
                onValueChange = { name = it.take(WaypointValidator.MAX_NAME_LENGTH) },
                label = { Text(stringResource(R.string.waypoint_name_label)) },
                placeholder = { Text(stringResource(R.string.waypoint_name_placeholder)) },
                supportingText = {
                    Text(
                        text = stringResource(
                            R.string.waypoint_char_count_format,
                            name.length,
                            WaypointValidator.MAX_NAME_LENGTH,
                        ),
                    )
                },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("add_waypoint_name_input"),
            )

            OutlinedTextField(
                value = note,
                onValueChange = { note = it.take(WaypointValidator.MAX_NOTE_LENGTH) },
                label = { Text(stringResource(R.string.waypoint_note_label)) },
                placeholder = { Text(stringResource(R.string.waypoint_note_placeholder)) },
                supportingText = {
                    Text(
                        text = stringResource(
                            R.string.waypoint_char_count_format,
                            note.length,
                            WaypointValidator.MAX_NOTE_LENGTH,
                        ),
                    )
                },
                maxLines = 2,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("add_waypoint_note_input"),
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                OutlinedButton(
                    onClick = onDismiss,
                    shape = CircleShape,
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize(),
                ) {
                    Text(text = stringResource(R.string.dialog_cancel))
                }
                Button(
                    onClick = { onSave(name.trim(), note.trim()) },
                    enabled = name.isNotBlank(),
                    shape = CircleShape,
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize()
                        .testTag("save_waypoint_button"),
                ) {
                    Text(text = stringResource(R.string.waypoint_save_button))
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RenameWaypointBottomSheet(
    initialName: String,
    onDismiss: () -> Unit,
    onSave: (String) -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var name by remember(initialName) {
        mutableStateOf(initialName.take(WaypointValidator.MAX_NAME_LENGTH))
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        properties = ModalBottomSheetProperties(securePolicy = LocalSecureFlagPolicy.current),
        containerColor = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = 24.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(
                text = stringResource(R.string.rename_waypoint_dialog_title),
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onSurface,
            )
            OutlinedTextField(
                value = name,
                onValueChange = { name = it.take(WaypointValidator.MAX_NAME_LENGTH) },
                label = { Text(stringResource(R.string.waypoint_name_label)) },
                supportingText = {
                    Text(
                        text = stringResource(
                            R.string.waypoint_char_count_format,
                            name.length,
                            WaypointValidator.MAX_NAME_LENGTH,
                        ),
                    )
                },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("rename_waypoint_input"),
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                OutlinedButton(
                    onClick = onDismiss,
                    shape = CircleShape,
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize(),
                ) {
                    Text(text = stringResource(R.string.dialog_cancel))
                }
                Button(
                    onClick = { onSave(name.trim()) },
                    enabled = name.isNotBlank(),
                    shape = CircleShape,
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize()
                        .testTag("confirm_rename_waypoint_button"),
                ) {
                    Text(text = stringResource(R.string.waypoint_rename_save))
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DeleteWaypointBottomSheet(
    waypointName: String,
    onDismiss: () -> Unit,
    onConfirmDelete: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        properties = ModalBottomSheetProperties(securePolicy = LocalSecureFlagPolicy.current),
        containerColor = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = 24.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(
                text = stringResource(R.string.delete_waypoint_dialog_title),
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = stringResource(R.string.delete_waypoint_dialog_message, waypointName),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Button(
                onClick = onConfirmDelete,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.error,
                    contentColor = MaterialTheme.colorScheme.onError,
                ),
                shape = CircleShape,
                modifier = Modifier
                    .fillMaxWidth()
                    .minimumInteractiveComponentSize()
                    .testTag("confirm_delete_waypoint_button"),
            ) {
                Text(text = stringResource(R.string.delete_waypoint_confirm))
            }
            OutlinedButton(
                onClick = onDismiss,
                shape = CircleShape,
                modifier = Modifier
                    .fillMaxWidth()
                    .minimumInteractiveComponentSize(),
            ) {
                Text(text = stringResource(R.string.dialog_cancel))
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ResetPlacesBottomSheet(
    onConfirmReset: () -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        properties = ModalBottomSheetProperties(securePolicy = LocalSecureFlagPolicy.current),
        containerColor = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = 24.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(
                text = stringResource(R.string.places_reset_confirm_title),
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = stringResource(R.string.places_reset_confirm_message),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Button(
                onClick = onConfirmReset,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.error,
                    contentColor = MaterialTheme.colorScheme.onError,
                ),
                shape = CircleShape,
                modifier = Modifier
                    .fillMaxWidth()
                    .minimumInteractiveComponentSize()
                    .testTag("confirm_reset_places_button"),
            ) {
                Text(text = stringResource(R.string.places_reset_button))
            }
            OutlinedButton(
                onClick = onDismiss,
                shape = CircleShape,
                modifier = Modifier
                    .fillMaxWidth()
                    .minimumInteractiveComponentSize(),
            ) {
                Text(text = stringResource(R.string.dialog_cancel))
            }
        }
    }
}
