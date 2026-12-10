package com.compass.app.ui.sky

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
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
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.window.DialogProperties
import com.compass.app.R
import com.compass.app.data.AppSettings
import com.compass.app.data.SkyCatalog
import com.compass.app.data.SkyLabelDensity
import com.compass.app.data.SkyNamesLanguage
import com.compass.app.data.TimeFormat
import com.compass.app.ui.common.LocalSecureFlagPolicy
import com.compass.app.utils.DirectionUtils
import com.compass.app.utils.SkyAstronomyMath
import com.compass.app.utils.SkyProjectionAndEvents
import java.util.Locale
import kotlin.math.abs

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SkyLayersQuickSheet(
    settings: AppSettings,
    isArEnabled: Boolean,
    onDismiss: () -> Unit,
    onMagnitudeLimitChanged: (Float) -> Unit,
    onLabelDensityChanged: (SkyLabelDensity) -> Unit,
    onNamesLanguageChanged: (SkyNamesLanguage) -> Unit,
    onToggleNightRed: (Boolean) -> Unit,
    onToggleAr: (Boolean) -> Unit,
    onToggleConstellationLines: (Boolean) -> Unit,
    onToggleConstellationLabels: (Boolean) -> Unit,
    onToggleStarLabels: (Boolean) -> Unit,
    onTogglePlanets: (Boolean) -> Unit,
    onToggleSunMoon: (Boolean) -> Unit,
    onToggleDsos: (Boolean) -> Unit,
    onToggleMeteorShowers: (Boolean) -> Unit,
    onToggleHorizon: (Boolean) -> Unit,
    onToggleEquator: (Boolean) -> Unit,
    onToggleEcliptic: (Boolean) -> Unit,
    onToggleRaDecGrid: (Boolean) -> Unit,
    onToggleAltAzGrid: (Boolean) -> Unit,
    onToggleMilkyWay: (Boolean) -> Unit,
    onOpenFullSettings: () -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        properties = ModalBottomSheetProperties(securePolicy = LocalSecureFlagPolicy.current),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 540.dp)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(stringResource(R.string.sky_layers_title), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                TextButton(onClick = onOpenFullSettings) {
                    Icon(Icons.Rounded.Settings, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(stringResource(R.string.sky_all_settings))
                }
            }

            Text(
                stringResource(R.string.sky_mag_limit_format, settings.skyMagnitudeLimit),
                style = MaterialTheme.typography.labelLarge,
            )
            Slider(
                value = settings.skyMagnitudeLimit,
                onValueChange = onMagnitudeLimitChanged,
                valueRange = 3.0f..6.5f,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("sky_mag_limit_slider"),
            )

            Text(stringResource(R.string.sky_names_language_label), style = MaterialTheme.typography.labelLarge)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SkyNamesLanguage.entries.forEach { lang ->
                    FilterChip(
                        selected = settings.skyNamesLanguage == lang,
                        onClick = { onNamesLanguageChanged(lang) },
                        label = {
                            Text(
                                when (lang) {
                                    SkyNamesLanguage.ENGLISH -> stringResource(R.string.sky_lang_english)
                                    SkyNamesLanguage.INDIAN -> stringResource(R.string.sky_lang_indian)
                                    SkyNamesLanguage.BOTH -> stringResource(R.string.sky_lang_both)
                                },
                            )
                        },
                    )
                }
            }

            Text(stringResource(R.string.sky_label_density_label), style = MaterialTheme.typography.labelLarge)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SkyLabelDensity.entries.forEach { d ->
                    FilterChip(
                        selected = settings.skyLabelDensity == d,
                        onClick = { onLabelDensityChanged(d) },
                        label = {
                            Text(
                                when (d) {
                                    SkyLabelDensity.MINIMAL -> stringResource(R.string.sky_density_minimal)
                                    SkyLabelDensity.NORMAL -> stringResource(R.string.sky_density_normal)
                                    SkyLabelDensity.DETAILED -> stringResource(R.string.sky_density_detailed)
                                },
                            )
                        },
                    )
                }
            }

            HorizontalDivider()
            LayerSwitchRow(stringResource(R.string.sky_layer_night_red), settings.skyNightVisionRed, onToggleNightRed)
            LayerSwitchRow(stringResource(R.string.sky_layer_ar_camera), isArEnabled, onToggleAr)
            LayerSwitchRow(stringResource(R.string.sky_layer_constellation_lines), settings.skyShowConstellationLines, onToggleConstellationLines)
            LayerSwitchRow(stringResource(R.string.sky_layer_constellation_labels), settings.skyShowConstellationLabels, onToggleConstellationLabels)
            LayerSwitchRow(stringResource(R.string.sky_layer_star_labels), settings.skyShowStarLabels, onToggleStarLabels)
            LayerSwitchRow(stringResource(R.string.sky_layer_planets), settings.skyShowPlanets, onTogglePlanets)
            LayerSwitchRow(stringResource(R.string.sky_layer_sun_moon), settings.skyShowSunMoon, onToggleSunMoon)
            LayerSwitchRow(stringResource(R.string.sky_layer_dsos), settings.skyShowDsos, onToggleDsos)
            LayerSwitchRow(stringResource(R.string.sky_layer_meteors), settings.skyShowMeteorShowers, onToggleMeteorShowers)
            LayerSwitchRow(stringResource(R.string.sky_layer_milky_way), settings.skyShowMilkyWay, onToggleMilkyWay)
            LayerSwitchRow(stringResource(R.string.sky_layer_horizon), settings.skyShowHorizon, onToggleHorizon)
            LayerSwitchRow(stringResource(R.string.sky_layer_ecliptic), settings.skyShowEcliptic, onToggleEcliptic)
            LayerSwitchRow(stringResource(R.string.sky_layer_equator), settings.skyShowEquator, onToggleEquator)
            LayerSwitchRow(stringResource(R.string.sky_layer_radec_grid), settings.skyShowRaDecGrid, onToggleRaDecGrid)
            LayerSwitchRow(stringResource(R.string.sky_layer_altaz_grid), settings.skyShowAltAzGrid, onToggleAltAzGrid)
        }
    }
}

@Composable
private fun LayerSwitchRow(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium)
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SkyHelpersSheet(
    catalog: SkyCatalog,
    snapshot: SkyRenderSnapshot,
    favorites: Set<String>,
    timeFormat: TimeFormat,
    activePoleFinder: PoleFinderMode,
    onDismiss: () -> Unit,
    onActivatePoleFinder: (PoleFinderMode) -> Unit,
    onSelectTarget: (SkyProjectionAndEvents.SkyTarget, startFinding: Boolean) -> Unit,
    onRemoveFavorite: (String) -> Unit,
) {
    var tab by remember { mutableIntStateOf(0) }
    val isNorthern = snapshot.latDeg >= 0.0

    val favoriteTargets = remember(favorites, catalog, snapshot.timeMillis) {
        favorites.mapNotNull { id ->
            SkyProjectionAndEvents.resolveTargetById(id, catalog, snapshot.timeMillis)
        }
    }

    val aboveHorizonList = remember(catalog, snapshot) {
        val list = mutableListOf<Pair<SkyProjectionAndEvents.SkyTarget, SkyAstronomyMath.HorizontalCoords>>()
        val sunT = SkyProjectionAndEvents.buildSunTarget(snapshot.timeMillis)
        val sunH = SkyAstronomyMath.equatorialToHorizontal(sunT.raHoursDate, sunT.decDegDate, snapshot.latDeg, snapshot.lstDeg, true)
        if (sunH.altitudeDeg > 0.0) list.add(sunT to sunH)

        val moonT = SkyProjectionAndEvents.buildMoonTarget(snapshot.timeMillis)
        val moonH = SkyAstronomyMath.equatorialToHorizontal(moonT.raHoursDate, moonT.decDegDate, snapshot.latDeg, snapshot.lstDeg, true)
        if (moonH.altitudeDeg > 0.0) list.add(moonT to moonH)

        snapshot.planets.forEach { p ->
            val h = SkyAstronomyMath.equatorialToHorizontal(p.raHoursDate, p.decDegDate, snapshot.latDeg, snapshot.lstDeg, true)
            if (h.altitudeDeg > 0.0) list.add(SkyProjectionAndEvents.buildPlanetTarget(p) to h)
        }
        val buf = DoubleArray(2)
        catalog.stars.filter { it.magnitude <= 2.2 }.forEach { st ->
            snapshot.matrix.j2000ToAzAlt(st.unitVec.x, st.unitVec.y, st.unitVec.z, true, buf)
            if (buf[1] > 0.0) {
                list.add(
                    SkyProjectionAndEvents.buildStarTarget(st, snapshot.jd) to
                        SkyAstronomyMath.HorizontalCoords(buf[0], buf[1]),
                )
            }
        }
        list.sortedBy { it.first.magnitude ?: 99.0 }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        properties = ModalBottomSheetProperties(securePolicy = LocalSecureFlagPolicy.current),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp),
        ) {
            TabRow(selectedTabIndex = tab) {
                Tab(selected = tab == 0, onClick = { tab = 0 }, text = { Text(stringResource(R.string.sky_helper_pole_tab)) })
                Tab(selected = tab == 1, onClick = { tab = 1 }, text = { Text(stringResource(R.string.sky_helper_mylist_tab)) })
                Tab(selected = tab == 2, onClick = { tab = 2 }, text = { Text(stringResource(R.string.sky_helper_accessible_tab)) })
            }
            Spacer(Modifier.height(12.dp))

            when (tab) {
                0 -> {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Card {
                            Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(
                                    stringResource(R.string.sky_polaris_finder_title),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                )
                                Text(
                                    stringResource(R.string.sky_polaris_finder_body, abs(snapshot.latDeg)),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Button(
                                        onClick = {
                                            val next = if (activePoleFinder == PoleFinderMode.POLARIS_NORTH) PoleFinderMode.NONE else PoleFinderMode.POLARIS_NORTH
                                            onActivatePoleFinder(next)
                                            onDismiss()
                                        },
                                    ) {
                                        Text(
                                            if (activePoleFinder == PoleFinderMode.POLARIS_NORTH) stringResource(R.string.sky_hide_guide)
                                            else stringResource(R.string.sky_show_polaris_guide),
                                        )
                                    }
                                    if (isNorthern) {
                                        OutlinedButton(
                                            onClick = {
                                                SkyProjectionAndEvents.resolveTargetById("star_47", catalog, snapshot.timeMillis)
                                                    ?.let { onSelectTarget(it, true) }
                                            },
                                        ) {
                                            Text(stringResource(R.string.sky_action_find_it))
                                        }
                                    }
                                }
                            }
                        }

                        Card {
                            Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(
                                    stringResource(R.string.sky_southern_cross_finder_title),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                )
                                Text(
                                    stringResource(R.string.sky_southern_cross_finder_body),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Button(
                                        onClick = {
                                            val next = if (activePoleFinder == PoleFinderMode.SOUTHERN_CROSS) PoleFinderMode.NONE else PoleFinderMode.SOUTHERN_CROSS
                                            onActivatePoleFinder(next)
                                            onDismiss()
                                        },
                                    ) {
                                        Text(
                                            if (activePoleFinder == PoleFinderMode.SOUTHERN_CROSS) stringResource(R.string.sky_hide_guide)
                                            else stringResource(R.string.sky_show_crux_guide),
                                        )
                                    }
                                    if (!isNorthern) {
                                        OutlinedButton(
                                            onClick = {
                                                SkyProjectionAndEvents.resolveTargetById("star_13", catalog, snapshot.timeMillis)
                                                    ?.let { onSelectTarget(it, true) }
                                            },
                                        ) {
                                            Text(stringResource(R.string.sky_action_find_it))
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                1 -> {
                    if (favoriteTargets.isEmpty()) {
                        Text(
                            text = stringResource(R.string.sky_mylist_empty),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(16.dp),
                        )
                    } else {
                        LazyColumn(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 380.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            items(favoriteTargets, key = { it.id }) { target ->
                                val hor = SkyAstronomyMath.equatorialToHorizontal(target.raHoursDate, target.decDegDate, snapshot.latDeg, snapshot.lstDeg, true)
                                val rts = SkyAstronomyMath.computeRiseTransitSet(target.raHoursDate, target.decDegDate, snapshot.latDeg, snapshot.lonDeg, snapshot.timeMillis)
                                Card(modifier = Modifier.fillMaxWidth().clickable { onSelectTarget(target, true) }) {
                                    Row(
                                        Modifier.fillMaxWidth().padding(12.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Column(Modifier.weight(1f)) {
                                            Text(target.englishName, fontWeight = FontWeight.SemiBold)
                                            Text(
                                                stringResource(
                                                    R.string.sky_fav_alt_rise_set_format,
                                                    hor.altitudeDeg,
                                                    formatSkyLocalTime(rts.riseTimeMillis, timeFormat),
                                                    formatSkyLocalTime(rts.setTimeMillis, timeFormat),
                                                ),
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }
                                        IconButton(onClick = { onRemoveFavorite(target.id) }) {
                                            Icon(Icons.Rounded.Close, contentDescription = stringResource(R.string.sky_remove_favorite))
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                2 -> {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 400.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        item(key = "above_horizon_subtitle") {
                            Text(
                                stringResource(R.string.sky_above_horizon_subtitle, aboveHorizonList.size),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        items(aboveHorizonList, key = { it.first.id }) { (target, hor) ->
                            val dir = DirectionUtils.getCardinalDirection(hor.azimuthDeg.toFloat())
                            Card(modifier = Modifier.fillMaxWidth().clickable { onSelectTarget(target, false) }) {
                                Row(
                                    Modifier.fillMaxWidth().padding(12.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Column(Modifier.weight(1f)) {
                                        Text(
                                            text = if (target.indianName != null) "${target.englishName} (${target.indianName})" else target.englishName,
                                            fontWeight = FontWeight.SemiBold,
                                        )
                                        Text(
                                            text = stringResource(
                                                R.string.sky_above_horizon_row_format,
                                                dir,
                                                hor.azimuthDeg,
                                                hor.altitudeDeg,
                                                target.magnitude ?: 0.0,
                                            ),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                    TextButton(onClick = { onSelectTarget(target, true) }) {
                                        Text(stringResource(R.string.sky_action_find_it))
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
fun SkyManualLocationDialog(
    initialLat: Double,
    initialLon: Double,
    onDismiss: () -> Unit,
    onConfirm: (lat: Double, lon: Double) -> Unit,
) {
    var latText by remember { mutableStateOf("%.4f".format(Locale.US, initialLat)) }
    var lonText by remember { mutableStateOf("%.4f".format(Locale.US, initialLon)) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var isFromMap by remember { mutableStateOf(false) }
    var showMapPicker by remember { mutableStateOf(false) }

    val invalidLocationError = stringResource(R.string.sky_manual_location_error)

    AlertDialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(securePolicy = LocalSecureFlagPolicy.current),
        title = { Text(stringResource(R.string.sky_manual_location_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = stringResource(R.string.sky_manual_location_body),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OutlinedTextField(
                    value = latText,
                    onValueChange = { latText = it; errorMsg = null; isFromMap = false },
                    label = { Text(stringResource(R.string.sky_latitude_label)) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("sky_manual_lat_input"),
                )
                OutlinedTextField(
                    value = lonText,
                    onValueChange = { lonText = it; errorMsg = null; isFromMap = false },
                    label = { Text(stringResource(R.string.sky_longitude_label)) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("sky_manual_lon_input"),
                )
                OutlinedButton(
                    onClick = { showMapPicker = true },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("sky_manual_choose_on_map_button"),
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
                errorMsg?.let {
                    Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val lat = latText.trim().toDoubleOrNull()
                    val lon = lonText.trim().toDoubleOrNull()
                    if (lat == null || lon == null || lat !in -90.0..90.0 || lon !in -180.0..180.0) {
                        errorMsg = invalidLocationError
                    } else {
                        onConfirm(lat, lon)
                    }
                },
            ) {
                Text(stringResource(R.string.sky_apply))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(android.R.string.cancel))
            }
        },
    )

    if (showMapPicker) {
        com.compass.app.ui.common.MapLocationPickerDialog(
            initialLatitude = latText.trim().toDoubleOrNull() ?: initialLat,
            initialLongitude = lonText.trim().toDoubleOrNull() ?: initialLon,
            onDismiss = { showMapPicker = false },
            onPicked = { picked ->
                latText = "%.5f".format(Locale.US, picked.latitude)
                lonText = "%.5f".format(Locale.US, picked.longitude)
                errorMsg = null
                isFromMap = true
            },
        )
    }
}
