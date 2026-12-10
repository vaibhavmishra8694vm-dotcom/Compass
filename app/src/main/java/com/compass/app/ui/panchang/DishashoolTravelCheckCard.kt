package com.compass.app.ui.panchang

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.compass.app.R
import com.compass.app.data.AppSettings
import com.compass.app.data.Waypoint
import com.compass.app.utils.DailyPanchang
import com.compass.app.utils.DirectionUtils
import com.compass.app.utils.DishashoolEngine
import com.compass.app.utils.DishashoolInfo
import com.compass.app.utils.DishashoolVerdict
import com.compass.app.utils.Formatters
import com.compass.app.utils.GeoUtils
import com.compass.app.utils.PanchangNamesLanguage
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone
import kotlin.math.roundToInt

private enum class TravelInputMode {
    SAVED_PLACE,
    COMPASS_TARGET,
    COORDINATES,
    COMPASS_DIAL,
}

@Composable
internal fun DishashoolTravelCheckCard(
    panchang: DailyPanchang,
    dishashool: DishashoolInfo,
    location: PanchangResolvedLocation,
    savedPlaces: List<Waypoint>,
    targetWaypoint: Waypoint?,
    settings: AppSettings,
    language: PanchangNamesLanguage,
    timeZone: TimeZone,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f

    var mode by remember(savedPlaces.isNotEmpty(), targetWaypoint != null) {
        mutableStateOf(
            when {
                targetWaypoint != null -> TravelInputMode.COMPASS_TARGET
                savedPlaces.isNotEmpty() -> TravelInputMode.SAVED_PLACE
                else -> TravelInputMode.COMPASS_DIAL
            },
        )
    }
    var selectedPlaceId by remember(savedPlaces) {
        mutableStateOf(savedPlaces.firstOrNull()?.id)
    }
    var latInput by remember { mutableStateOf("") }
    var lonInput by remember { mutableStateOf("") }
    var isFromMap by remember { mutableStateOf(false) }
    var showMapPicker by remember { mutableStateOf(false) }
    var dialBearingDeg by remember { mutableDoubleStateOf(90.0) }

    val resolvedBearing: Double? = when (mode) {
        TravelInputMode.SAVED_PLACE -> {
            val wp = savedPlaces.firstOrNull { it.id == selectedPlaceId } ?: savedPlaces.firstOrNull()
            wp?.let { GeoUtils.bearingTo(location.latitude, location.longitude, it.latitude, it.longitude) }
        }
        TravelInputMode.COMPASS_TARGET -> {
            targetWaypoint?.let { GeoUtils.bearingTo(location.latitude, location.longitude, it.latitude, it.longitude) }
        }
        TravelInputMode.COORDINATES -> {
            val lat = latInput.trim().toDoubleOrNull()
            val lon = lonInput.trim().toDoubleOrNull()
            if (lat != null && lon != null && lat in -90.0..90.0 && lon in -180.0..180.0) {
                GeoUtils.bearingTo(location.latitude, location.longitude, lat, lon)
            } else {
                null
            }
        }
        TravelInputMode.COMPASS_DIAL -> dialBearingDeg
    }

    Card(
        modifier = modifier
            .fillMaxWidth()
            .testTag("dishashool_travel_check_card"),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = stringResource(R.string.dishashool_travel_check_title),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                listOf(
                    TravelInputMode.SAVED_PLACE to R.string.dishashool_travel_mode_saved,
                    TravelInputMode.COMPASS_TARGET to R.string.dishashool_travel_mode_target,
                    TravelInputMode.COORDINATES to R.string.dishashool_travel_mode_coords,
                    TravelInputMode.COMPASS_DIAL to R.string.dishashool_travel_mode_compass,
                ).forEach { (m, labelRes) ->
                    FilterChip(
                        selected = mode == m,
                        onClick = { mode = m },
                        label = { Text(stringResource(labelRes)) },
                        modifier = Modifier.testTag("travel_mode_${m.name.lowercase()}"),
                    )
                }
            }

            when (mode) {
                TravelInputMode.SAVED_PLACE -> {
                    if (savedPlaces.isEmpty()) {
                        Text(
                            text = stringResource(R.string.dishashool_travel_no_saved_places),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    } else {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            savedPlaces.forEach { wp ->
                                FilterChip(
                                    selected = wp.id == (selectedPlaceId ?: savedPlaces.first().id),
                                    onClick = { selectedPlaceId = wp.id },
                                    label = { Text(wp.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                )
                            }
                        }
                    }
                }
                TravelInputMode.COMPASS_TARGET -> {
                    if (targetWaypoint == null) {
                        Text(
                            text = stringResource(R.string.dishashool_travel_no_target),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    } else {
                        Text(
                            text = targetWaypoint.name,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
                TravelInputMode.COORDINATES -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        OutlinedTextField(
                            value = latInput,
                            onValueChange = { latInput = it; isFromMap = false },
                            label = { Text(stringResource(R.string.dishashool_travel_lat_hint)) },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            modifier = Modifier.weight(1f).testTag("travel_lat_input"),
                        )
                        OutlinedTextField(
                            value = lonInput,
                            onValueChange = { lonInput = it; isFromMap = false },
                            label = { Text(stringResource(R.string.dishashool_travel_lon_hint)) },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            modifier = Modifier.weight(1f).testTag("travel_lon_input"),
                        )
                    }
                    androidx.compose.material3.OutlinedButton(
                        onClick = { showMapPicker = true },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("travel_choose_on_map_button"),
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
                    if (resolvedBearing == null && (latInput.isNotBlank() || lonInput.isNotBlank())) {
                        Text(
                            text = stringResource(R.string.dishashool_travel_invalid_coords),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                }
                TravelInputMode.COMPASS_DIAL -> {
                    Text(
                        text = stringResource(R.string.dishashool_travel_tap_dial_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    InteractiveDirectionPicker(
                        selectedBearingDeg = dialBearingDeg,
                        dishashoolDirection = dishashool.direction,
                        toleranceHalfAngleDeg = settings.dishashoolTolerance.halfAngleDeg,
                        onSelectBearing = { dialBearingDeg = it },
                    )
                }
            }

            if (resolvedBearing != null) {
                val travelResult = DishashoolEngine.evaluateTravelCheck(
                    destinationBearingDeg = resolvedBearing,
                    dishashoolDirection = dishashool.direction,
                    tolerance = settings.dishashoolTolerance,
                )
                val (containerColor, contentColor, verdictText) = dishashoolVerdictPresentation(
                    verdict = travelResult.verdict,
                    isDark = isDark,
                )
                val bearingFormatted = String.format(Locale.US, "%03d°", travelResult.destinationBearingDeg.roundToInt() % 360)
                val cardinalFull = DirectionUtils.getCardinalFullName(travelResult.destinationBearingDeg.toFloat())
                val todayDirLabel = PanchangResourceNames.dishaDirectionName(context, dishashool.direction, language)
                val tolText = if (settings.dishashoolTolerance.halfAngleDeg % 1.0 == 0.0) {
                    settings.dishashoolTolerance.halfAngleDeg.toInt().toString()
                } else {
                    String.format(Locale.US, "%.1f", settings.dishashoolTolerance.halfAngleDeg)
                }

                Surface(
                    modifier = Modifier.fillMaxWidth().testTag("dishashool_travel_verdict"),
                    shape = RoundedCornerShape(14.dp),
                    color = containerColor,
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            if (travelResult.verdict != DishashoolVerdict.DOES_NOT_APPLY) {
                                Icon(
                                    imageVector = Icons.Outlined.WarningAmber,
                                    contentDescription = null,
                                    tint = contentColor,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                            Text(verdictText, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = contentColor)
                        }
                        Text(stringResource(R.string.dishashool_bearing_summary, bearingFormatted, cardinalFull), style = MaterialTheme.typography.bodySmall, color = contentColor)
                        Text(stringResource(R.string.dishashool_today_direction_summary, todayDirLabel, tolText), style = MaterialTheme.typography.bodySmall, color = contentColor)
                        if (settings.showDishashoolRemedies && travelResult.verdict != DishashoolVerdict.DOES_NOT_APPLY) {
                            val remedy = PanchangResourceNames.dishashoolRemedy(context, dishashool.effectiveWeekdaySunday1)
                            Text("${stringResource(R.string.dishashool_remedy_label)}: $remedy", style = MaterialTheme.typography.labelMedium, color = contentColor)
                        }
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                val weekForecast = remember(
                    panchang.localYear,
                    panchang.localMonth1Based,
                    panchang.localDay,
                    resolvedBearing,
                    settings.dishashoolTolerance,
                    timeZone.id,
                ) {
                    DishashoolEngine.buildWeeklyForecast(
                        startYear = panchang.localYear,
                        startMonth1Based = panchang.localMonth1Based,
                        startDay = panchang.localDay,
                        destinationBearingDeg = resolvedBearing,
                        tolerance = settings.dishashoolTolerance,
                        timeZone = timeZone,
                    )
                }

                Text(
                    text = stringResource(R.string.dishashool_this_week_title),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.primary,
                )

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    weekForecast.forEach { dayItem ->
                        val cal = Calendar.getInstance(timeZone).apply {
                            clear()
                            set(dayItem.year, dayItem.month1Based - 1, dayItem.day, 12, 0, 0)
                        }
                        val dayText = Formatters.formatDateInTimeZone(cal.timeInMillis, "EEE, d MMM", timeZone)
                        val dirName = PanchangResourceNames.dishaDirectionName(context, dayItem.direction, language)
                        val (pillBg, pillFg, statusText) = dishashoolWeekStatusPresentation(dayItem.verdict, isDark)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(dayText, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1.1f))
                            Text(dirName, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1.1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Surface(shape = RoundedCornerShape(8.dp), color = pillBg) {
                                Text(statusText, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold, color = pillFg, modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp))
                            }
                        }
                    }
                }

                val goodDays = weekForecast
                    .filter { it.verdict == DishashoolVerdict.DOES_NOT_APPLY }
                    .map { item ->
                        val cal = Calendar.getInstance(timeZone).apply {
                            clear()
                            set(item.year, item.month1Based - 1, item.day, 12, 0, 0)
                        }
                        Formatters.formatDateInTimeZone(cal.timeInMillis, "EEE", timeZone)
                    }
                val goodDaysSummary = if (goodDays.isEmpty()) stringResource(R.string.dishashool_good_days_none) else goodDays.joinToString(", ")
                Text(
                    text = stringResource(R.string.dishashool_good_days_label, goodDaysSummary),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
        }
    }

    if (showMapPicker) {
        com.compass.app.ui.common.MapLocationPickerDialog(
            initialLatitude = latInput.trim().toDoubleOrNull() ?: location.latitude,
            initialLongitude = lonInput.trim().toDoubleOrNull() ?: location.longitude,
            onDismiss = { showMapPicker = false },
            onPicked = { picked ->
                latInput = String.format(Locale.US, "%.5f", picked.latitude)
                lonInput = String.format(Locale.US, "%.5f", picked.longitude)
                mode = TravelInputMode.COORDINATES
                isFromMap = true
            },
        )
    }
}
