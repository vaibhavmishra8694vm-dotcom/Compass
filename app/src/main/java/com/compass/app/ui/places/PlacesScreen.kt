package com.compass.app.ui.places

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.EnhancedEncryption
import androidx.compose.material.icons.outlined.LockReset
import androidx.compose.material.icons.outlined.Place
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.compass.app.R
import com.compass.app.data.AltitudeUnit
import com.compass.app.data.CoordinateFormat
import com.compass.app.data.CoordinatePrecision
import com.compass.app.data.DistanceUnit
import com.compass.app.data.Waypoint
import com.compass.app.data.WaypointsLoadState
import com.compass.app.location.LocationStatus
import com.compass.app.ui.common.AppLockGateScreen
import com.compass.app.ui.common.CopyLocationOptionsBottomSheet
import com.compass.app.ui.theme.semanticErrorColors
import com.compass.app.utils.Formatters

/**
 * Offline encrypted "Places" (saved waypoints) screen.
 * Styled with elevated cards, pill status badges, and rounded modal bottom sheets for adding,
 * renaming, deleting, and resetting encrypted waypoints.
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
    onOpenPanchangAtWaypoint: ((Waypoint) -> Unit)? = null,
    onOpenSkyAtWaypoint: ((Waypoint) -> Unit)? = null,
    onOpenPlannerAtWaypoint: ((Waypoint) -> Unit)? = null,
    onTravelCheckWaypoint: ((Waypoint) -> Unit)? = null,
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
    var capturedSuggestedName by remember { mutableStateOf("") }
    var capturedFromMap by remember { mutableStateOf(false) }
    var showAddFromMapPicker by remember { mutableStateOf(false) }
    var renamingWaypoint by remember { mutableStateOf<Waypoint?>(null) }
    var deletingWaypoint by remember { mutableStateOf<Waypoint?>(null) }
    var copyingWaypoint by remember { mutableStateOf<Waypoint?>(null) }
    var showResetConfirmSheet by remember { mutableStateOf(false) }

    val grantedLocation = locationStatus as? LocationStatus.Granted

    LaunchedEffect(addLocationTrigger) {
        if (addLocationTrigger > 0 && waypointsState is WaypointsLoadState.Ready) {
            val current = grantedLocation
            if (current != null) {
                capturedLocation = current
                capturedSuggestedName = ""
                capturedFromMap = false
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
            capturedSuggestedName = ""
            capturedFromMap = false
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

        if (waypointsState is WaypointsLoadState.Ready) {
            Spacer(modifier = Modifier.height(10.dp))
            androidx.compose.material3.OutlinedButton(
                onClick = { showAddFromMapPicker = true },
                shape = CircleShape,
                modifier = Modifier
                    .fillMaxWidth()
                    .minimumInteractiveComponentSize()
                    .testTag("places_add_from_map_button"),
            ) {
                Text(text = stringResource(R.string.map_picker_button))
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
                                onOpenPanchangHere = onOpenPanchangAtWaypoint?.let { cb -> { cb(waypoint) } },
                                onOpenSkyHere = onOpenSkyAtWaypoint?.let { cb -> { cb(waypoint) } },
                                onOpenPlannerHere = onOpenPlannerAtWaypoint?.let { cb -> { cb(waypoint) } },
                                onTravelCheck = onTravelCheckWaypoint?.let { cb -> { cb(waypoint) } },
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
            initialSuggestedName = capturedSuggestedName,
            initialIsFromMap = capturedFromMap,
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
            onSaveWithCoordinates = { name, lat, lon, alt, note ->
                onAddWaypoint(name, lat, lon, alt, note)
                showAddSheet = false
            },
        )
    }

    if (showAddFromMapPicker) {
        com.compass.app.ui.common.MapLocationPickerDialog(
            initialLatitude = grantedLocation?.latitude,
            initialLongitude = grantedLocation?.longitude,
            onDismiss = { showAddFromMapPicker = false },
            onPicked = { picked ->
                capturedLocation = LocationStatus.Granted(
                    latitude = picked.latitude,
                    longitude = picked.longitude,
                    altitudeMeters = picked.altitudeMeters,
                    accuracyMeters = null,
                    timestampMillis = System.currentTimeMillis(),
                )
                capturedSuggestedName = picked.name.orEmpty()
                capturedFromMap = true
                showAddSheet = true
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
