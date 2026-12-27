package com.compass.app.ui.common

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.LocationCity
import androidx.compose.material.icons.outlined.Map
import androidx.compose.material.icons.outlined.MyLocation
import androidx.compose.material.icons.outlined.Place
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.compass.app.R
import com.compass.app.core.location.ActiveLocation
import com.compass.app.core.location.LocationQuality
import com.compass.app.core.location.LocationSource
import com.compass.app.data.Waypoint
import com.compass.app.ui.theme.semanticGoodColors
import com.compass.app.ui.theme.semanticWarningColors
import com.compass.app.utils.WorldCitiesCatalog
import com.compass.app.utils.WorldCity
import kotlin.math.roundToInt

/**
 * Compact chip shown across Compass, Panchang/Namaz, Sky Map, Birthday Sky, and Planner
 * displaying the single shared [ActiveLocation], quality indicator dot, source, and accuracy.
 * Tapping opens [LocationPickerBottomSheet].
 */
@Composable
fun ActiveLocationChip(
    activeLocation: ActiveLocation?,
    locationQuality: LocationQuality,
    isDarkTheme: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    nowMillis: Long = System.currentTimeMillis(),
) {
    val dotColor: Color = when (locationQuality) {
        LocationQuality.GOOD -> semanticGoodColors(isDarkTheme).second
        LocationQuality.WEAK -> semanticWarningColors(isDarkTheme).second
        LocationQuality.NONE -> MaterialTheme.colorScheme.outline
    }
    val placeTitle = when {
        activeLocation == null -> stringResource(R.string.active_location_waiting)
        !activeLocation.label.isNullOrBlank() -> activeLocation.label
        !activeLocation.nearestCityLabel.isNullOrBlank() -> stringResource(
            R.string.active_location_near_format,
            activeLocation.nearestCityLabel,
        )
        else -> stringResource(R.string.active_location_pick_prompt)
    }
    val sourceMeta = if (activeLocation == null) {
        stringResource(R.string.active_location_pick_prompt)
    } else {
        val baseSource = formatLocationSourceLabel(activeLocation, nowMillis)
        val acc = activeLocation.accuracyMeters?.takeIf { it.isFinite() && it > 0f }
        if (acc != null && activeLocation.source == LocationSource.LIVE_GPS) {
            "$baseSource · ${stringResource(R.string.active_location_accuracy_short_format, acc.roundToInt())}"
        } else {
            baseSource
        }
    }

    Surface(
        modifier = modifier
            .clip(CircleShape)
            .clickable(role = Role.Button, onClick = onClick)
            .minimumInteractiveComponentSize()
            .testTag("active_location_chip"),
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.72f),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(9.dp)
                    .clip(CircleShape)
                    .background(dotColor),
            )
            Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                Text(
                    text = placeTitle,
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = sourceMeta,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/**
 * Clear banner shown on a screen when the user temporarily overrides the location for that screen,
 * offering a one-tap return to the app's live [ActiveLocation].
 */
@Composable
fun ScreenLocationOverrideBanner(
    placeLabel: String,
    onUseMyLocation: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("location_override_banner"),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.secondaryContainer,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = stringResource(R.string.location_override_banner_format, placeLabel),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSecondaryContainer,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Spacer(modifier = Modifier.width(8.dp))
            TextButton(
                onClick = onUseMyLocation,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("location_override_reset_btn"),
            ) {
                Text(text = stringResource(R.string.location_override_use_mine))
            }
        }
    }
}

@Composable
private fun formatLocationSourceLabel(
    location: ActiveLocation,
    nowMillis: Long,
): String = when (location.source) {
    LocationSource.LIVE_GPS -> stringResource(R.string.active_location_source_live)
    LocationSource.LAST_KNOWN -> {
        val ageMs = (nowMillis - location.timestampMillis).coerceAtLeast(0L)
        when {
            ageMs < 60_000L -> stringResource(R.string.active_location_source_last_known_just_now)
            ageMs < 3_600_000L -> stringResource(
                R.string.active_location_source_last_known_mins_format,
                (ageMs / 60_000L).toInt(),
            )
            ageMs < 86_400_000L -> stringResource(
                R.string.active_location_source_last_known_hours_format,
                (ageMs / 3_600_000L).toInt(),
            )
            else -> stringResource(
                R.string.active_location_source_last_known_days_format,
                (ageMs / 86_400_000L).toInt(),
            )
        }
    }
    LocationSource.SAVED_PLACE -> stringResource(R.string.active_location_source_saved)
    LocationSource.CITY_LIST -> stringResource(R.string.active_location_source_city)
    LocationSource.MANUAL -> stringResource(R.string.active_location_source_manual)
}

/**
 * Shared offline Location Picker bottom sheet letting users switch between Live GPS,
 * saved encrypted Places, the bundled offline 64-city catalog, or manual coordinates.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LocationPickerBottomSheet(
    savedPlaces: List<Waypoint>,
    onUseLiveGps: () -> Unit,
    onSelectSavedPlace: (Waypoint) -> Unit,
    onSelectCity: (WorldCity) -> Unit,
    onApplyManualCoordinates: (latitude: Double, longitude: Double, label: String?) -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var searchQuery by remember { mutableStateOf("") }
    var latInput by remember { mutableStateOf("") }
    var lonInput by remember { mutableStateOf("") }
    var labelInput by remember { mutableStateOf("") }
    var validationError by remember { mutableStateOf(false) }
    var showMapPicker by remember { mutableStateOf(false) }
    var isFromMap by remember { mutableStateOf(false) }

    val filteredCities = remember(searchQuery) {
        val q = searchQuery.trim().lowercase()
        if (q.isEmpty()) {
            WorldCitiesCatalog.cities.take(16)
        } else {
            WorldCitiesCatalog.cities.filter {
                it.name.lowercase().contains(q) || it.country.lowercase().contains(q)
            }.take(24)
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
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
                text = stringResource(R.string.location_picker_title),
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface,
            )

            OutlinedButton(
                onClick = {
                    onUseLiveGps()
                    onDismiss()
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .minimumInteractiveComponentSize()
                    .testTag("location_picker_use_gps_btn"),
                shape = RoundedCornerShape(16.dp),
            ) {
                Icon(
                    imageVector = Icons.Outlined.MyLocation,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.location_picker_use_gps),
                        style = MaterialTheme.typography.labelLarge,
                    )
                    Text(
                        text = stringResource(R.string.location_picker_use_gps_subtitle),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                singleLine = true,
                leadingIcon = {
                    Icon(imageVector = Icons.Outlined.Search, contentDescription = null)
                },
                placeholder = { Text(stringResource(R.string.location_picker_search_city_hint)) },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("location_picker_search_input"),
                shape = RoundedCornerShape(14.dp),
            )

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 260.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                if (savedPlaces.isNotEmpty() && searchQuery.isBlank()) {
                    item(key = "saved_header") {
                        Text(
                            text = stringResource(R.string.location_picker_saved_places_header),
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(top = 4.dp, bottom = 2.dp),
                        )
                    }
                    items(savedPlaces, key = { "wp_${it.id}" }) { wp ->
                        PickerRowItem(
                            icon = Icons.Outlined.Place,
                            title = wp.name,
                            subtitle = String.format(java.util.Locale.US, "%.4f, %.4f", wp.latitude, wp.longitude),
                            onClick = {
                                onSelectSavedPlace(wp)
                                onDismiss()
                            },
                            testTag = "location_picker_wp_${wp.id}",
                        )
                    }
                    item(key = "saved_divider") {
                        HorizontalDivider(modifier = Modifier.padding(vertical = 6.dp))
                    }
                }

                item(key = "cities_header") {
                    Text(
                        text = stringResource(R.string.location_picker_cities_header),
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(top = 4.dp, bottom = 2.dp),
                    )
                }
                items(filteredCities, key = { "city_${it.id}" }) { city ->
                    PickerRowItem(
                        icon = Icons.Outlined.LocationCity,
                        title = "${city.name}, ${city.country}",
                        subtitle = String.format(java.util.Locale.US, "%.3f, %.3f", city.latitude, city.longitude),
                        onClick = {
                            onSelectCity(city)
                            onDismiss()
                        },
                        testTag = "location_picker_city_${city.id}",
                    )
                }
            }

            HorizontalDivider()

            Text(
                text = stringResource(R.string.location_picker_manual_header),
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.primary,
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedTextField(
                    value = latInput,
                    onValueChange = {
                        latInput = it
                        validationError = false
                        isFromMap = false
                    },
                    label = { Text(stringResource(R.string.location_picker_lat_label)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("location_picker_lat_input"),
                )
                OutlinedTextField(
                    value = lonInput,
                    onValueChange = {
                        lonInput = it
                        validationError = false
                        isFromMap = false
                    },
                    label = { Text(stringResource(R.string.location_picker_lon_label)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("location_picker_lon_input"),
                )
            }
            OutlinedButton(
                onClick = { showMapPicker = true },
                modifier = Modifier
                    .fillMaxWidth()
                    .minimumInteractiveComponentSize()
                    .testTag("location_picker_choose_on_map_btn"),
                shape = CircleShape,
            ) {
                Icon(
                    imageVector = Icons.Outlined.Map,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(text = stringResource(R.string.map_picker_button))
            }
            if (isFromMap) {
                Text(
                    text = stringResource(R.string.map_picker_using_chosen_point),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
            OutlinedTextField(
                value = labelInput,
                onValueChange = { labelInput = it },
                label = { Text(stringResource(R.string.location_picker_label_optional)) },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("location_picker_label_input"),
            )
            if (validationError) {
                Text(
                    text = stringResource(R.string.location_picker_invalid_coords),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }
            Button(
                onClick = {
                    val lat = latInput.trim().toDoubleOrNull()
                    val lon = lonInput.trim().toDoubleOrNull()
                    if (lat != null && lon != null && lat.isFinite() && lon.isFinite() &&
                        lat in -90.0..90.0 && lon in -180.0..180.0
                    ) {
                        onApplyManualCoordinates(lat, lon, labelInput.trim().takeIf { it.isNotBlank() })
                        onDismiss()
                    } else {
                        validationError = true
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .minimumInteractiveComponentSize()
                    .testTag("location_picker_apply_manual_btn"),
                shape = CircleShape,
            ) {
                Text(text = stringResource(R.string.location_picker_apply_manual))
            }
            Spacer(modifier = Modifier.height(4.dp))
        }
    }

    if (showMapPicker) {
        MapLocationPickerDialog(
            initialLatitude = latInput.trim().toDoubleOrNull(),
            initialLongitude = lonInput.trim().toDoubleOrNull(),
            onDismiss = { showMapPicker = false },
            onPicked = { picked ->
                latInput = String.format(java.util.Locale.US, "%.5f", picked.latitude)
                lonInput = String.format(java.util.Locale.US, "%.5f", picked.longitude)
                if (!picked.name.isNullOrBlank() && labelInput.isBlank()) {
                    labelInput = picked.name
                }
                validationError = false
                isFromMap = true
            },
        )
    }
}

@Composable
private fun PickerRowItem(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    testTag: String,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .minimumInteractiveComponentSize()
            .padding(horizontal = 10.dp, vertical = 8.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(20.dp),
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
