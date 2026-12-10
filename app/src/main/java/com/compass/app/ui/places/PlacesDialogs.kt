package com.compass.app.ui.places

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.ModalBottomSheetProperties
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.compass.app.R
import com.compass.app.data.AltitudeUnit
import com.compass.app.data.CoordinateFormat
import com.compass.app.data.WaypointValidator
import com.compass.app.location.LocationStatus
import com.compass.app.ui.common.LocalSecureFlagPolicy
import com.compass.app.utils.Formatters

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
    onSaveWithCoordinates: ((name: String, lat: Double, lon: Double, altitude: Double?, note: String) -> Unit)? = null,
    initialSuggestedName: String = "",
    initialIsFromMap: Boolean = false,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var name by remember { mutableStateOf(initialSuggestedName.take(WaypointValidator.MAX_NAME_LENGTH)) }
    var note by remember { mutableStateOf("") }
    var isRevealed by remember { mutableStateOf(false) }
    var activeLat by remember(location) { mutableStateOf(location.latitude) }
    var activeLon by remember(location) { mutableStateOf(location.longitude) }
    var activeAlt by remember(location) { mutableStateOf(location.altitudeMeters) }
    var isFromMap by remember(initialIsFromMap) { mutableStateOf(initialIsFromMap) }
    var showMapPicker by remember { mutableStateOf(false) }

    val isMasked = privacyModeEnabled && !isRevealed
    val (latText, lonText) = if (isMasked) {
        Formatters.MASKED_COORDINATE_PLACEHOLDER to Formatters.MASKED_COORDINATE_PLACEHOLDER
    } else {
        Formatters.formatCoordinates(
            latitude = activeLat,
            longitude = activeLon,
            format = coordinateFormat,
        )
    }
    val altText = activeAlt?.let { Formatters.formatAltitude(it, altitudeUnit) }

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

            if (isFromMap) {
                Text(
                    text = stringResource(R.string.map_picker_using_chosen_point),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                )
            }

            if (onSaveWithCoordinates != null) {
                OutlinedButton(
                    onClick = { showMapPicker = true },
                    shape = CircleShape,
                    modifier = Modifier
                        .fillMaxWidth()
                        .minimumInteractiveComponentSize()
                        .testTag("add_waypoint_choose_on_map_button"),
                ) {
                    Text(text = stringResource(R.string.map_picker_button))
                }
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
                    onClick = {
                        if (onSaveWithCoordinates != null) {
                            onSaveWithCoordinates(name.trim(), activeLat, activeLon, activeAlt, note.trim())
                        } else {
                            onSave(name.trim(), note.trim())
                        }
                    },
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

    if (showMapPicker) {
        com.compass.app.ui.common.MapLocationPickerDialog(
            initialLatitude = activeLat,
            initialLongitude = activeLon,
            onDismiss = { showMapPicker = false },
            onPicked = { picked ->
                activeLat = picked.latitude
                activeLon = picked.longitude
                activeAlt = picked.altitudeMeters
                if (!picked.name.isNullOrBlank() && name.isBlank()) {
                    name = picked.name.take(WaypointValidator.MAX_NAME_LENGTH)
                }
                isFromMap = true
            },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun RenameWaypointBottomSheet(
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
internal fun DeleteWaypointBottomSheet(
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
internal fun ResetPlacesBottomSheet(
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
