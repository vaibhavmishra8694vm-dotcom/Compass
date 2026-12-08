package com.compass.app.ui.birthday

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.ModalBottomSheetProperties
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import com.compass.app.R
import com.compass.app.data.BirthdayPeopleLoadState
import com.compass.app.data.BirthdaySkyRepository
import com.compass.app.data.SavedBirthPerson
import com.compass.app.ui.common.LocalSecureFlagPolicy
import com.compass.app.utils.BirthdaySkyEngine
import java.util.Locale

private val DIALOG_MONTHS = listOf(
    "Jan", "Feb", "Mar", "Apr", "May", "Jun",
    "Jul", "Aug", "Sep", "Oct", "Nov", "Dec",
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SavedBirthPeopleSheet(
    peopleState: BirthdayPeopleLoadState,
    defaultName: String,
    onDismiss: () -> Unit,
    onSaveCurrent: (name: String, notes: String) -> Unit,
    onLoadPerson: (SavedBirthPerson) -> Unit,
    onDeletePerson: (String) -> Unit,
    onResetCorruptedStorage: () -> Unit,
) {
    var nameInput by remember { mutableStateOf(defaultName) }
    var notesInput by remember { mutableStateOf("") }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        properties = ModalBottomSheetProperties(securePolicy = LocalSecureFlagPolicy.current),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = stringResource(R.string.birthday_saved_people_title),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
            )
            Text(
                text = stringResource(R.string.birthday_saved_people_subtitle, BirthdaySkyRepository.MAX_PEOPLE),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            // Save current birth sky form
            OutlinedTextField(
                value = nameInput,
                onValueChange = { nameInput = it.take(BirthdaySkyRepository.MAX_NAME_LENGTH) },
                label = { Text(stringResource(R.string.birthday_person_name_label)) },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("birthday_save_name_input"),
            )
            OutlinedTextField(
                value = notesInput,
                onValueChange = { notesInput = it.take(BirthdaySkyRepository.MAX_NOTES_LENGTH) },
                label = { Text(stringResource(R.string.birthday_person_notes_label)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            Button(
                onClick = {
                    val trimmed = nameInput.trim()
                    if (trimmed.isNotEmpty()) {
                        onSaveCurrent(trimmed, notesInput.trim())
                        nameInput = ""
                        notesInput = ""
                    }
                },
                enabled = nameInput.trim().isNotEmpty(),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("birthday_save_person_button"),
            ) {
                Icon(Icons.Rounded.BookmarkAdd, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.birthday_save_current_button))
            }

            HorizontalDivider()

            when (peopleState) {
                BirthdayPeopleLoadState.Loading -> {
                    Text(
                        text = stringResource(R.string.loading),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }

                BirthdayPeopleLoadState.DecryptionFailed -> {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                text = stringResource(R.string.birthday_storage_corrupted_message),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                            )
                            OutlinedButton(onClick = onResetCorruptedStorage) {
                                Text(stringResource(R.string.birthday_storage_reset_button))
                            }
                        }
                    }
                }

                is BirthdayPeopleLoadState.Ready -> {
                    if (peopleState.people.isEmpty()) {
                        Text(
                            text = stringResource(R.string.birthday_saved_people_empty),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    } else {
                        LazyColumn(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 280.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            items(peopleState.people, key = { it.id }) { person ->
                                val dateStr = String.format(
                                    Locale.US,
                                    "%d %s %d · %s (%s)",
                                    person.day,
                                    DIALOG_MONTHS[person.month1Based.coerceIn(1, 12) - 1],
                                    person.year,
                                    if (person.timeUnknown) "12:00?" else String.format(Locale.US, "%02d:%02d", person.hour, person.minute),
                                    BirthdaySkyEngine.formatUtcOffset(person.utcOffsetMinutes),
                                )
                                Card(
                                    shape = RoundedCornerShape(12.dp),
                                    colors = CardDefaults.cardColors(
                                        containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            onLoadPerson(person)
                                            onDismiss()
                                        },
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 12.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Icon(
                                            Icons.Rounded.Person,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                        )
                                        Spacer(Modifier.width(10.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = person.name,
                                                style = MaterialTheme.typography.bodyMedium,
                                                fontWeight = FontWeight.SemiBold,
                                            )
                                            Text(
                                                text = dateStr,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                            if (person.placeLabel.isNotBlank()) {
                                                Text(
                                                    text = person.placeLabel,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                )
                                            }
                                        }
                                        IconButton(
                                            onClick = { onDeletePerson(person.id) },
                                            modifier = Modifier.testTag("birthday_delete_person_${person.id}"),
                                        ) {
                                            Icon(
                                                Icons.Rounded.DeleteOutline,
                                                contentDescription = stringResource(R.string.delete),
                                                tint = MaterialTheme.colorScheme.error,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun ShareBirthdaySkyDialog(
    defaultPersonName: String,
    onDismiss: () -> Unit,
    onConfirmShare: (hidePlaceAndCoords: Boolean, includeName: Boolean, personName: String) -> Unit,
) {
    // Privacy default: hide place name and coordinates by default
    var hidePlaceAndCoords by remember { mutableStateOf(true) }
    var includeName by remember { mutableStateOf(false) }
    var nameText by remember { mutableStateOf(defaultPersonName) }

    AlertDialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(securePolicy = LocalSecureFlagPolicy.current),
        icon = { Icon(Icons.Rounded.Share, contentDescription = null) },
        title = { Text(stringResource(R.string.birthday_share_dialog_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = stringResource(R.string.birthday_share_dialog_desc),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.birthday_share_hide_place_label),
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium,
                        )
                        Text(
                            text = stringResource(R.string.birthday_share_hide_place_hint),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Switch(
                        checked = hidePlaceAndCoords,
                        onCheckedChange = { hidePlaceAndCoords = it },
                        modifier = Modifier.testTag("birthday_share_hide_place_switch"),
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = stringResource(R.string.birthday_share_include_name_label),
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.weight(1f),
                    )
                    Switch(
                        checked = includeName,
                        onCheckedChange = { includeName = it },
                        modifier = Modifier.testTag("birthday_share_include_name_switch"),
                    )
                }
                if (includeName) {
                    OutlinedTextField(
                        value = nameText,
                        onValueChange = { nameText = it.take(40) },
                        label = { Text(stringResource(R.string.birthday_person_name_label)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onConfirmShare(hidePlaceAndCoords, includeName, nameText.trim())
                    onDismiss()
                },
                modifier = Modifier.testTag("birthday_confirm_share_button"),
            ) {
                Text(stringResource(R.string.birthday_share_png_button))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.cancel))
            }
        },
    )
}

@Composable
internal fun BirthdaySkyAccuracyDialog(
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(securePolicy = LocalSecureFlagPolicy.current),
        title = { Text(stringResource(R.string.birthday_accuracy_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = stringResource(R.string.birthday_accuracy_sun_moon),
                    style = MaterialTheme.typography.bodySmall,
                )
                Text(
                    text = stringResource(R.string.birthday_accuracy_planets),
                    style = MaterialTheme.typography.bodySmall,
                )
                Text(
                    text = stringResource(R.string.birthday_accuracy_timezone),
                    style = MaterialTheme.typography.bodySmall,
                )
                Text(
                    text = stringResource(R.string.birthday_accuracy_sky_limits),
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("birthday_accuracy_ok_button"),
            ) {
                Text(stringResource(R.string.ok))
            }
        },
    )
}
