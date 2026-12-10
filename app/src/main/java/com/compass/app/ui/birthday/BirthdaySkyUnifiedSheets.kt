package com.compass.app.ui.birthday

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Map
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.ModalBottomSheetProperties
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.compass.app.R
import com.compass.app.data.AppSettings
import com.compass.app.ui.common.LocalSecureFlagPolicy
import com.compass.app.utils.BirthdaySkyEngine
import java.util.Locale

private val UNIFIED_MONTHS = listOf(
    "Jan", "Feb", "Mar", "Apr", "May", "Jun",
    "Jul", "Aug", "Sep", "Oct", "Nov", "Dec",
)

/**
 * Compact setup sheet launched from inside the Sky tab so the user can configure Date (1900–2100),
 * Time (or "I don't know the time"), UTC offset, Place (GPS, saved place, city, typed coords, or map),
 * or load a saved person before viewing that sky on the normal Sky Map canvas.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun BirthdaySkySetupSheet(
    uiState: BirthdaySkyUiState,
    settings: AppSettings,
    isMapPointPicked: Boolean,
    onDismiss: () -> Unit,
    onOpenDateTimePicker: () -> Unit,
    onOpenPlacePicker: () -> Unit,
    onOpenMapPicker: (() -> Unit)?,
    onOpenSavedPeople: () -> Unit,
    onConfirmShowSky: () -> Unit,
) {
    val dateTimeSummary = String.format(
        Locale.US,
        "%d %s %d · %s · %s",
        uiState.day,
        UNIFIED_MONTHS[(uiState.month1Based - 1).coerceIn(0, 11)],
        uiState.year,
        if (uiState.timeUnknown) {
            "12:00?"
        } else {
            formatTimeAtOffset(uiState.baseUtcMillis, uiState.utcOffsetMinutes, settings.timeFormat)
        },
        BirthdaySkyEngine.formatUtcOffset(uiState.utcOffsetMinutes),
    )

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        properties = ModalBottomSheetProperties(securePolicy = LocalSecureFlagPolicy.current),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.sky_birthday_setup_title),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                )
                TextButton(
                    onClick = onOpenSavedPeople,
                    modifier = Modifier.testTag("birthday_setup_saved_people_button"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.BookmarkBorder,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(stringResource(R.string.birthday_saved_people_title))
                }
            }

            // Date, time & UTC offset selector card
            Surface(
                onClick = onOpenDateTimePicker,
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("birthday_setup_date_time_card"),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.CalendarMonth,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.birthday_date_time_sheet_title),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            text = dateTimeSummary,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Text(
                        text = stringResource(R.string.sky_birthday_action_edit),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }

            // Place selector card + Choose on map shortcut
            Card(
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                ),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Surface(
                        onClick = onOpenPlacePicker,
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surface,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("birthday_setup_place_card"),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.LocationOn,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = uiState.placeLabel,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = String.format(
                                        Locale.US,
                                        "%.4f°, %.4f°",
                                        uiState.latitude,
                                        uiState.longitude,
                                    ),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Text(
                                text = stringResource(R.string.sky_birthday_action_edit),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }

                    if (isMapPointPicked) {
                        Text(
                            text = stringResource(R.string.map_picker_using_chosen_point),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }

                    if (onOpenMapPicker != null) {
                        OutlinedButton(
                            onClick = onOpenMapPicker,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("birthday_setup_choose_on_map_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Map,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(stringResource(R.string.map_picker_button))
                        }
                    }
                }
            }

            Spacer(Modifier.height(2.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedButton(
                    onClick = onDismiss,
                    modifier = Modifier.weight(1f),
                ) {
                    Text(stringResource(R.string.cancel))
                }
                Button(
                    onClick = onConfirmShowSky,
                    modifier = Modifier
                        .weight(1.3f)
                        .testTag("birthday_setup_show_sky_button"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Visibility,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.sky_birthday_show_sky_button))
                }
            }
        }
    }
}

/**
 * Details bottom sheet shown from the Birthday Sky banner inside the Sky tab.
 * Displays the Day Summary, Birth Summary (Janm Vivaran), Save Person, Share, and Accuracy Info.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun BirthdaySkyDetailsSheet(
    uiState: BirthdaySkyUiState,
    settings: AppSettings,
    canShare: Boolean,
    onDismiss: () -> Unit,
    onOpenSavedPeople: () -> Unit,
    onOpenShare: () -> Unit,
    onOpenAccuracyInfo: () -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        properties = ModalBottomSheetProperties(securePolicy = LocalSecureFlagPolicy.current),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.sky_birthday_details_title),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = BirthdaySkyBannerFormatter.formatBanner(
                            displayedUtcMillis = uiState.displayedUtcMillis,
                            utcOffsetMinutes = uiState.utcOffsetMinutes,
                            timeUnknown = uiState.timeUnknown,
                            sliderOffsetMinutes = uiState.sliderOffsetMinutes,
                            placeLabel = uiState.placeLabel,
                            timeFormat = settings.timeFormat,
                        ),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                IconButton(
                    onClick = onOpenAccuracyInfo,
                    modifier = Modifier.testTag("birthday_details_accuracy_button"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Info,
                        contentDescription = stringResource(R.string.birthday_accuracy_title),
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedButton(
                    onClick = onOpenSavedPeople,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("birthday_details_save_person_button"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.BookmarkBorder,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.birthday_saved_people_title))
                }
                Button(
                    onClick = onOpenShare,
                    enabled = canShare,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("birthday_details_share_button"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Share,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.birthday_share_png_button))
                }
            }

            uiState.daySummary?.let { daySummary ->
                BirthdayDaySummaryCard(
                    summary = daySummary,
                    utcOffsetMinutes = uiState.utcOffsetMinutes,
                    timeFormat = settings.timeFormat,
                )
            }

            uiState.birthSummary?.let { birthSummary ->
                BirthdayBirthSummaryCard(
                    summary = birthSummary,
                    timeUnknown = uiState.timeUnknown,
                )
            }
        }
    }
}
