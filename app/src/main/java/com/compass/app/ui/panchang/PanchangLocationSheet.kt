package com.compass.app.ui.panchang

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.LocationCity
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.ModalBottomSheetProperties
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.compass.app.R
import com.compass.app.data.Waypoint
import com.compass.app.ui.common.LocalSecureFlagPolicy
import com.compass.app.utils.WorldCitiesCatalog
import com.compass.app.utils.WorldCity

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PanchangLocationSheet(
    savedPlaces: List<Waypoint>,
    currentCityId: String,
    onUseGps: () -> Unit,
    onSelectCity: (WorldCity) -> Unit,
    onSelectCustomLocation: (label: String, lat: Double, lon: Double) -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var searchQuery by remember { mutableStateOf("") }
    var latInput by remember { mutableStateOf("") }
    var lonInput by remember { mutableStateOf("") }
    var pickedMapName by remember { mutableStateOf<String?>(null) }
    var isFromMap by remember { mutableStateOf(false) }
    var showMapPicker by remember { mutableStateOf(false) }
    var showInvalidError by remember { mutableStateOf(false) }

    val filteredCities = remember(searchQuery) {
        val q = searchQuery.trim().lowercase()
        if (q.isEmpty()) {
            WorldCitiesCatalog.cities
        } else {
            WorldCitiesCatalog.cities.filter {
                it.name.lowercase().contains(q) || it.country.lowercase().contains(q)
            }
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
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = stringResource(R.string.panchang_loc_sheet_title),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
            )

            // Current GPS Option
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .clickable {
                        onUseGps()
                        onDismiss()
                    }
                    .testTag("panchang_loc_gps_option"),
                color = if (currentCityId.isBlank()) {
                    MaterialTheme.colorScheme.primaryContainer
                } else {
                    MaterialTheme.colorScheme.surfaceContainerLow
                },
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Icon(
                        imageVector = Icons.Filled.MyLocation,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                    )
                    Text(
                        text = stringResource(R.string.panchang_loc_use_gps),
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.Medium,
                    )
                }
            }

            // Search Built-in Cities
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                label = { Text(stringResource(R.string.panchang_loc_search_hint)) },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("panchang_city_search_input"),
            )

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 240.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                if (savedPlaces.isNotEmpty() && searchQuery.isBlank()) {
                    item {
                        Text(
                            text = stringResource(R.string.panchang_loc_saved_places),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(vertical = 4.dp),
                        )
                    }
                    items(savedPlaces, key = { "wp_${it.id}" }) { wp ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .clickable {
                                    onSelectCustomLocation(wp.name, wp.latitude, wp.longitude)
                                    onDismiss()
                                }
                                .padding(horizontal = 10.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Icon(Icons.Filled.Place, contentDescription = null, tint = MaterialTheme.colorScheme.secondary)
                            Text(
                                text = wp.name,
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                    item { HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp)) }
                }

                item {
                    Text(
                        text = stringResource(R.string.panchang_loc_cities),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(vertical = 4.dp),
                    )
                }
                items(filteredCities, key = { it.id }) { city ->
                    val selected = city.id == currentCityId
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable {
                                onSelectCity(city)
                                onDismiss()
                            },
                        color = if (selected) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surface,
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.LocationCity,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "${city.name}, ${city.country}",
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                                )
                                Text(
                                    text = city.timeZoneId,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }

            HorizontalDivider()

            // Manual Latitude / Longitude Input
            Text(
                text = stringResource(R.string.panchang_loc_manual),
                style = MaterialTheme.typography.labelMedium,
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
                        showInvalidError = false
                        isFromMap = false
                    },
                    label = { Text(stringResource(R.string.panchang_loc_lat_label)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.weight(1f),
                )
                OutlinedTextField(
                    value = lonInput,
                    onValueChange = {
                        lonInput = it
                        showInvalidError = false
                        isFromMap = false
                    },
                    label = { Text(stringResource(R.string.panchang_loc_lon_label)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.weight(1f),
                )
            }
            androidx.compose.material3.OutlinedButton(
                onClick = { showMapPicker = true },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("panchang_choose_on_map_button"),
            ) {
                Text(stringResource(R.string.map_picker_button))
            }
            if (isFromMap) {
                Text(
                    text = stringResource(R.string.map_picker_using_chosen_point),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
            if (showInvalidError) {
                Text(
                    text = stringResource(R.string.panchang_loc_invalid_coords),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }
            Button(
                onClick = {
                    val lat = latInput.trim().toDoubleOrNull()
                    val lon = lonInput.trim().toDoubleOrNull()
                    if (lat != null && lon != null && lat in -90.0..90.0 && lon in -180.0..180.0) {
                        val label = pickedMapName?.takeIf { isFromMap && it.isNotBlank() }
                            ?: String.format(java.util.Locale.US, "%.4f°, %.4f°", lat, lon)
                        onSelectCustomLocation(label, lat, lon)
                        onDismiss()
                    } else {
                        showInvalidError = true
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("panchang_apply_manual_coords"),
            ) {
                Text(stringResource(R.string.panchang_loc_apply_manual))
            }
            Spacer(modifier = Modifier.height(16.dp))
        }
    }

    if (showMapPicker) {
        com.compass.app.ui.common.MapLocationPickerDialog(
            initialLatitude = latInput.trim().toDoubleOrNull(),
            initialLongitude = lonInput.trim().toDoubleOrNull(),
            onDismiss = { showMapPicker = false },
            onPicked = { picked ->
                latInput = String.format(java.util.Locale.US, "%.5f", picked.latitude)
                lonInput = String.format(java.util.Locale.US, "%.5f", picked.longitude)
                pickedMapName = picked.name
                isFromMap = true
                showInvalidError = false
            },
        )
    }
}
