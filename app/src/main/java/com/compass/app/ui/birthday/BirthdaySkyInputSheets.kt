package com.compass.app.ui.birthday

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.LocationCity
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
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
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.compass.app.R
import com.compass.app.data.Waypoint
import com.compass.app.ui.common.LocalSecureFlagPolicy
import com.compass.app.utils.BirthdaySkyEngine
import com.compass.app.utils.WorldCitiesCatalog
import java.util.Locale

private val SHORT_MONTH_LABELS = listOf(
    "Jan", "Feb", "Mar", "Apr", "May", "Jun",
    "Jul", "Aug", "Sep", "Oct", "Nov", "Dec",
)

private val QUICK_UTC_OFFSETS = listOf(
    330 to "+05:30 IST",
    0 to "UTC+00:00",
    -300 to "-05:00 EST",
    -480 to "-08:00 PST",
    60 to "+01:00 CET",
    240 to "+04:00 GST",
    480 to "+08:00 SGT",
    540 to "+09:00 JST",
    600 to "+10:00 AEST",
)

/**
 * Date (1900–2100 with fast decade + direct year selection), Time (+ "I don't know the time"),
 * and explicit UTC offset input sheet with historical India pre-1947/1942-45 advisory.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
internal fun BirthdayDateTimeSheet(
    initialYear: Int,
    initialMonth1Based: Int,
    initialDay: Int,
    initialHour: Int,
    initialMinute: Int,
    initialTimeUnknown: Boolean,
    initialUtcOffsetMinutes: Int,
    isIndiaLocation: Boolean,
    onDismiss: () -> Unit,
    onApply: (year: Int, month1Based: Int, day: Int, hour: Int, minute: Int, timeUnknown: Boolean, utcOffsetMinutes: Int) -> Unit,
) {
    var year by remember { mutableIntStateOf(BirthdaySkyEngine.clampYear(initialYear)) }
    var yearText by remember { mutableStateOf(year.toString()) }
    var month by remember { mutableIntStateOf(initialMonth1Based.coerceIn(1, 12)) }
    var day by remember { mutableIntStateOf(initialDay.coerceIn(1, BirthdaySkyEngine.daysInMonth(year, month))) }
    var hour by remember { mutableIntStateOf(initialHour.coerceIn(0, 23)) }
    var minute by remember { mutableIntStateOf(initialMinute.coerceIn(0, 59)) }
    var timeUnknown by remember { mutableStateOf(initialTimeUnknown) }
    var offsetMinutes by remember { mutableIntStateOf(BirthdaySkyEngine.clampUtcOffsetMinutes(initialUtcOffsetMinutes)) }
    var offsetText by remember { mutableStateOf(BirthdaySkyEngine.formatUtcOffset(offsetMinutes).removePrefix("UTC")) }
    var offsetError by remember { mutableStateOf(false) }

    fun syncYear(newYear: Int) {
        val clamped = BirthdaySkyEngine.clampYear(newYear)
        year = clamped
        yearText = clamped.toString()
        val maxD = BirthdaySkyEngine.daysInMonth(clamped, month)
        if (day > maxD) day = maxD
    }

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
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text(
                text = stringResource(R.string.birthday_date_time_sheet_title),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
            )

            // Year picker (1900..2100) with fast decade chips + direct numeric input + stepper
            Text(
                text = stringResource(R.string.birthday_year_label),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                for (decade in 1900..2100 step 10) {
                    val selected = (year / 10) * 10 == decade
                    FilterChip(
                        selected = selected,
                        onClick = {
                            val target = if (decade == 2100) 2100 else decade + (year % 10)
                            syncYear(target)
                        },
                        label = { Text(if (decade == 2100) "2100" else "${decade}s") },
                        modifier = Modifier.testTag("birthday_decade_$decade"),
                    )
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                IconButton(
                    onClick = { syncYear(year - 1) },
                    enabled = year > BirthdaySkyEngine.MIN_YEAR,
                    modifier = Modifier.testTag("birthday_year_minus"),
                ) {
                    Icon(Icons.Rounded.Remove, contentDescription = stringResource(R.string.birthday_year_prev))
                }
                OutlinedTextField(
                    value = yearText,
                    onValueChange = { raw ->
                        val digits = raw.filter { it.isDigit() }.take(4)
                        yearText = digits
                        val parsed = digits.toIntOrNull()
                        if (parsed != null && parsed in BirthdaySkyEngine.MIN_YEAR..BirthdaySkyEngine.MAX_YEAR) {
                            year = parsed
                            val maxD = BirthdaySkyEngine.daysInMonth(year, month)
                            if (day > maxD) day = maxD
                        }
                    },
                    label = { Text(stringResource(R.string.birthday_year_range_hint)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("birthday_year_input"),
                )
                IconButton(
                    onClick = { syncYear(year + 1) },
                    enabled = year < BirthdaySkyEngine.MAX_YEAR,
                    modifier = Modifier.testTag("birthday_year_plus"),
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = stringResource(R.string.birthday_year_next))
                }
            }

            // Month selector (compact 12 chips)
            Text(
                text = stringResource(R.string.birthday_month_label),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                SHORT_MONTH_LABELS.forEachIndexed { idx, label ->
                    val m = idx + 1
                    FilterChip(
                        selected = month == m,
                        onClick = {
                            month = m
                            val maxD = BirthdaySkyEngine.daysInMonth(year, m)
                            if (day > maxD) day = maxD
                        },
                        label = { Text(label) },
                        modifier = Modifier.testTag("birthday_month_$m"),
                    )
                }
            }

            // Day selector (1..daysInMonth)
            val maxDay = BirthdaySkyEngine.daysInMonth(year, month)
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = stringResource(R.string.birthday_day_label_format, day, SHORT_MONTH_LABELS[month - 1], year),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = { day = if (day > 1) day - 1 else maxDay },
                        modifier = Modifier.testTag("birthday_day_minus"),
                    ) {
                        Icon(Icons.Rounded.Remove, contentDescription = stringResource(R.string.birthday_day_prev))
                    }
                    Text(
                        text = String.format(Locale.US, "%02d", day),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 8.dp),
                    )
                    IconButton(
                        onClick = { day = if (day < maxDay) day + 1 else 1 },
                        modifier = Modifier.testTag("birthday_day_plus"),
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = stringResource(R.string.birthday_day_next))
                    }
                }
            }

            HorizontalDivider()

            // Time unknown switch + hour/minute steppers
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.birthday_time_unknown_label),
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = stringResource(R.string.birthday_time_unknown_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(
                    checked = timeUnknown,
                    onCheckedChange = { checked ->
                        timeUnknown = checked
                        if (checked) {
                            hour = 12
                            minute = 0
                        }
                    },
                    modifier = Modifier.testTag("birthday_time_unknown_switch"),
                )
            }

            if (!timeUnknown) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TimeStepperBox(
                        label = stringResource(R.string.birthday_hour_label),
                        valueText = String.format(Locale.US, "%02d", hour),
                        onMinus = { hour = (hour + 23) % 24 },
                        onPlus = { hour = (hour + 1) % 24 },
                        testTagPrefix = "birthday_hour",
                        modifier = Modifier.weight(1f),
                    )
                    TimeStepperBox(
                        label = stringResource(R.string.birthday_minute_label),
                        valueText = String.format(Locale.US, "%02d", minute),
                        onMinus = { minute = (minute + 59) % 60 },
                        onPlus = { minute = (minute + 1) % 60 },
                        testTagPrefix = "birthday_minute",
                        modifier = Modifier.weight(1f),
                    )
                }
            }

            HorizontalDivider()

            // Explicit UTC offset
            Text(
                text = stringResource(R.string.birthday_utc_offset_label),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                QUICK_UTC_OFFSETS.forEach { (mins, label) ->
                    FilterChip(
                        selected = offsetMinutes == mins,
                        onClick = {
                            offsetMinutes = mins
                            offsetText = BirthdaySkyEngine.formatUtcOffset(mins).removePrefix("UTC")
                            offsetError = false
                        },
                        label = { Text(label) },
                    )
                }
            }
            OutlinedTextField(
                value = offsetText,
                onValueChange = { raw ->
                    offsetText = raw
                    val parsed = BirthdaySkyEngine.parseUtcOffsetMinutes(raw)
                    if (parsed != null) {
                        offsetMinutes = parsed
                        offsetError = false
                    } else {
                        offsetError = true
                    }
                },
                label = { Text(stringResource(R.string.birthday_utc_offset_hint)) },
                isError = offsetError,
                supportingText = if (offsetError) {
                    { Text(stringResource(R.string.birthday_utc_offset_error)) }
                } else null,
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("birthday_utc_offset_input"),
            )

            // India pre-1947 & 1942-1945 war-time DST advisory
            if (isIndiaLocation || offsetMinutes == BirthdaySkyEngine.INDIA_UTC_OFFSET_MINUTES) {
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.65f),
                    ),
                    shape = RoundedCornerShape(12.dp),
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.Top,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.WarningAmber,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSecondaryContainer,
                        )
                        Text(
                            text = stringResource(R.string.birthday_india_historical_tz_warning),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                        )
                    }
                }
            }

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
                    onClick = {
                        val finalYear = yearText.toIntOrNull()?.let { BirthdaySkyEngine.clampYear(it) } ?: year
                        val maxD = BirthdaySkyEngine.daysInMonth(finalYear, month)
                        val finalOffset = BirthdaySkyEngine.parseUtcOffsetMinutes(offsetText) ?: offsetMinutes
                        onApply(
                            finalYear,
                            month,
                            day.coerceIn(1, maxD),
                            if (timeUnknown) 12 else hour,
                            if (timeUnknown) 0 else minute,
                            timeUnknown,
                            finalOffset,
                        )
                        onDismiss()
                    },
                    enabled = !offsetError,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("birthday_apply_datetime_button"),
                ) {
                    Text(stringResource(R.string.birthday_apply_button))
                }
            }
        }
    }
}

@Composable
private fun TimeStepperBox(
    label: String,
    valueText: String,
    onMinus: () -> Unit,
    onPlus: () -> Unit,
    testTagPrefix: String,
    modifier: Modifier = Modifier,
) {
    Card(
        modifier = modifier,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(text = label, style = MaterialTheme.typography.labelSmall)
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceEvenly,
                modifier = Modifier.fillMaxWidth(),
            ) {
                IconButton(onClick = onMinus, modifier = Modifier.testTag("${testTagPrefix}_minus")) {
                    Icon(Icons.Rounded.Remove, contentDescription = null)
                }
                Text(
                    text = valueText,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )
                IconButton(onClick = onPlus, modifier = Modifier.testTag("${testTagPrefix}_plus")) {
                    Icon(Icons.Rounded.Add, contentDescription = null)
                }
            }
        }
    }
}

/**
 * Place picker supporting: Current GPS, Saved Places, Manual Lat/Lon, and 64 bundled offline cities.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun BirthdayPlacePickerSheet(
    currentGpsLat: Double?,
    currentGpsLon: Double?,
    savedWaypoints: List<Waypoint>,
    currentLat: Double,
    currentLon: Double,
    onDismiss: () -> Unit,
    onSelectPlace: (label: String, lat: Double, lon: Double, suggestedUtcOffsetMin: Int?) -> Unit,
) {
    var searchQuery by remember { mutableStateOf("") }
    var manualLatText by remember { mutableStateOf(String.format(Locale.US, "%.4f", currentLat)) }
    var manualLonText by remember { mutableStateOf(String.format(Locale.US, "%.4f", currentLon)) }
    var manualLabel by remember { mutableStateOf("") }
    var manualError by remember { mutableStateOf(false) }
    var isFromMap by remember { mutableStateOf(false) }
    var showMapPicker by remember { mutableStateOf(false) }

    val filteredCities = remember(searchQuery) {
        val q = searchQuery.trim()
        if (q.isEmpty()) WorldCitiesCatalog.cities
        else WorldCitiesCatalog.cities.filter {
            it.name.contains(q, ignoreCase = true) || it.country.contains(q, ignoreCase = true)
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        properties = ModalBottomSheetProperties(securePolicy = LocalSecureFlagPolicy.current),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = stringResource(R.string.birthday_place_picker_title),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
            )

            // 1. Current GPS quick action
            if (currentGpsLat != null && currentGpsLon != null) {
                OutlinedButton(
                    onClick = {
                        val suggested = BirthdaySkyEngine.suggestUtcOffsetMinutes(currentGpsLat, currentGpsLon)
                        onSelectPlace("Current GPS", currentGpsLat, currentGpsLon, suggested)
                        onDismiss()
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("birthday_use_gps_button"),
                ) {
                    Icon(Icons.Rounded.MyLocation, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text(
                        stringResource(
                            R.string.birthday_use_current_gps_format,
                            currentGpsLat,
                            currentGpsLon,
                        ),
                    )
                }
            }

            // 2. Manual lat/lon entry
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                OutlinedTextField(
                    value = manualLatText,
                    onValueChange = { manualLatText = it; manualError = false; isFromMap = false },
                    label = { Text(stringResource(R.string.birthday_lat_label)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    isError = manualError,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("birthday_manual_lat_input"),
                )
                OutlinedTextField(
                    value = manualLonText,
                    onValueChange = { manualLonText = it; manualError = false; isFromMap = false },
                    label = { Text(stringResource(R.string.birthday_lon_label)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    isError = manualError,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("birthday_manual_lon_input"),
                )
            }
            OutlinedButton(
                onClick = { showMapPicker = true },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("birthday_place_choose_on_map_button"),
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
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                OutlinedTextField(
                    value = manualLabel,
                    onValueChange = { manualLabel = it },
                    label = { Text(stringResource(R.string.birthday_place_optional_name)) },
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                )
                Button(
                    onClick = {
                        val lat = manualLatText.trim().toDoubleOrNull()
                        val lon = manualLonText.trim().toDoubleOrNull()
                        if (lat != null && lon != null && lat in -90.0..90.0 && lon in -180.0..180.0) {
                            val label = manualLabel.trim().ifBlank {
                                String.format(Locale.US, "%.3f°, %.3f°", lat, lon)
                            }
                            val suggested = BirthdaySkyEngine.suggestUtcOffsetMinutes(lat, lon)
                            onSelectPlace(label, lat, lon, suggested)
                            onDismiss()
                        } else {
                            manualError = true
                        }
                    },
                    modifier = Modifier.testTag("birthday_apply_coords_button"),
                ) {
                    Text(stringResource(R.string.birthday_set_button))
                }
            }

            HorizontalDivider()

            // 3. Searchable 64-city list + Saved Places
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                label = { Text(stringResource(R.string.birthday_search_cities_hint)) },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("birthday_city_search_input"),
            )

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 300.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                if (savedWaypoints.isNotEmpty() && searchQuery.isBlank()) {
                    item {
                        Text(
                            text = stringResource(R.string.birthday_saved_places_section),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(vertical = 4.dp),
                        )
                    }
                    items(savedWaypoints, key = { "wp_${it.id}" }) { wp ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    val suggested = BirthdaySkyEngine.suggestUtcOffsetMinutes(wp.latitude, wp.longitude)
                                    onSelectPlace(wp.name, wp.latitude, wp.longitude, suggested)
                                    onDismiss()
                                }
                                .padding(vertical = 10.dp, horizontal = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Icon(Icons.Rounded.Bookmark, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Column(modifier = Modifier.weight(1f)) {
                                Text(wp.name, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                                Text(
                                    String.format(Locale.US, "%.4f°, %.4f°", wp.latitude, wp.longitude),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }

                item {
                    Text(
                        text = stringResource(R.string.birthday_cities_section_format, filteredCities.size),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(vertical = 4.dp),
                    )
                }
                items(filteredCities, key = { it.id }) { city ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                val suggested = BirthdaySkyEngine.suggestUtcOffsetMinutes(
                                    city.latitude,
                                    city.longitude,
                                    city.timeZoneId,
                                )
                                onSelectPlace("${city.name}, ${city.country}", city.latitude, city.longitude, suggested)
                                onDismiss()
                            }
                            .padding(vertical = 10.dp, horizontal = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(
                            Icons.Rounded.LocationCity,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                "${city.name}, ${city.country}",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium,
                            )
                            Text(
                                String.format(Locale.US, "%.3f°, %.3f°", city.latitude, city.longitude),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.height(4.dp))
        }
    }

    if (showMapPicker) {
        com.compass.app.ui.common.MapLocationPickerDialog(
            initialLatitude = manualLatText.trim().toDoubleOrNull() ?: currentLat,
            initialLongitude = manualLonText.trim().toDoubleOrNull() ?: currentLon,
            onDismiss = { showMapPicker = false },
            onPicked = { picked ->
                manualLatText = String.format(Locale.US, "%.5f", picked.latitude)
                manualLonText = String.format(Locale.US, "%.5f", picked.longitude)
                if (!picked.name.isNullOrBlank()) {
                    manualLabel = picked.name
                }
                manualError = false
                isFromMap = true
            },
        )
    }
}
