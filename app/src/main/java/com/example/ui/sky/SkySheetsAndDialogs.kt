package com.example.ui.sky

import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Timeline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import com.example.R
import com.example.data.AppSettings
import com.example.data.SkyCatalog
import com.example.data.SkyIndianNames
import com.example.data.SkyLabelDensity
import com.example.data.SkyNamesLanguage
import com.example.data.SkyTimelapseSpeed
import com.example.data.TimeFormat
import com.example.ui.components.LocalSecureFlagPolicy
import com.example.utils.DirectionUtils
import com.example.utils.SkyAstronomyMath
import com.example.utils.SkyPlanetEngine
import com.example.utils.SkyProjectionAndEvents
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.math.abs
import kotlin.math.roundToInt

private fun formatLocalTime(timeMillis: Long?, timeFormat: TimeFormat): String {
    if (timeMillis == null) return "—"
    val pattern = if (timeFormat == TimeFormat.HOUR_24) "HH:mm" else "h:mm a"
    return SimpleDateFormat(pattern, Locale.getDefault()).format(Date(timeMillis))
}

private fun formatLocalDateTime(timeMillis: Long, timeFormat: TimeFormat): String {
    val pattern = if (timeFormat == TimeFormat.HOUR_24) "EEE, d MMM · HH:mm" else "EEE, d MMM · h:mm a"
    return SimpleDateFormat(pattern, Locale.getDefault()).format(Date(timeMillis))
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SkyObjectDetailSheet(
    target: SkyProjectionAndEvents.SkyTarget,
    snapshot: SkyRenderSnapshot,
    timeFormat: TimeFormat,
    isFavorite: Boolean,
    isShowingPath: Boolean,
    canAlign: Boolean,
    onDismiss: () -> Unit,
    onToggleFavorite: () -> Unit,
    onFindIt: () -> Unit,
    onTogglePath: () -> Unit,
    onAlignToTarget: () -> Unit
) {
    val hor = remember(target, snapshot) {
        SkyAstronomyMath.equatorialToHorizontal(
            target.raHoursDate, target.decDegDate, snapshot.latDeg, snapshot.lstDeg, true
        )
    }
    val rts = remember(target, snapshot) {
        SkyAstronomyMath.computeRiseTransitSet(
            target.raHoursDate, target.decDegDate, snapshot.latDeg, snapshot.lonDeg, snapshot.timeMillis
        )
    }
    val isVisibleNow = hor.altitudeDeg >= 0.0
    val cardinal = DirectionUtils.getCardinalDirection(hor.azimuthDeg.toFloat())

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        properties = ModalBottomSheetProperties(securePolicy = LocalSecureFlagPolicy.current)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = target.englishName,
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold
                    )
                    if (!target.indianName.isNullOrBlank()) {
                        Text(
                            text = target.indianName,
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    Text(
                        text = target.subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(
                    onClick = onToggleFavorite,
                    modifier = Modifier.testTag("sky_detail_favorite_button")
                ) {
                    Icon(
                        imageVector = if (isFavorite) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder,
                        contentDescription = stringResource(R.string.sky_favorite_toggle),
                        tint = if (isFavorite) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Visible now badge + type/constellation
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                AssistChip(
                    onClick = {},
                    label = {
                        Text(
                            if (isVisibleNow) stringResource(R.string.sky_visible_now)
                            else stringResource(R.string.sky_below_horizon)
                        )
                    }
                )
                target.spectralOrType?.let {
                    AssistChip(onClick = {}, label = { Text(it) })
                }
                target.constellationAbbr?.let {
                    AssistChip(onClick = {}, label = { Text("Con: $it") })
                }
                target.magnitude?.let {
                    AssistChip(onClick = {}, label = { Text("Mag %.2f".format(it)) })
                }
            }

            // Coordinates & ephemeris grid
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f))
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    DetailLine("Alt / Az", "%.1f° / %.1f° (%s)".format(hor.altitudeDeg, hor.azimuthDeg, cardinal))
                    DetailLine("RA / Dec", "${SkyAstronomyMath.formatRa(target.raHoursDate)}  ·  ${SkyAstronomyMath.formatDec(target.decDegDate)}")
                    target.distanceText?.let { DetailLine("Distance", it) }
                    target.phaseText?.let { DetailLine("Phase", it) }
                    val rtsText = when (rts.status) {
                        SkyAstronomyMath.RiseSetStatus.CIRCUMPOLAR ->
                            "Always up · Transit ${formatLocalTime(rts.transitTimeMillis, timeFormat)} (%.0f°)".format(rts.transitAltitudeDeg)
                        SkyAstronomyMath.RiseSetStatus.NEVER_RISES ->
                            "Never rises at this latitude"
                        SkyAstronomyMath.RiseSetStatus.NORMAL ->
                            "Rise ${formatLocalTime(rts.riseTimeMillis, timeFormat)} · Transit ${formatLocalTime(rts.transitTimeMillis, timeFormat)} · Set ${formatLocalTime(rts.setTimeMillis, timeFormat)}"
                    }
                    DetailLine("Rise / Set", rtsText)
                }
            }

            // Primary actions: Find it, Show path, Align
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = onFindIt,
                    modifier = Modifier.weight(1f).testTag("sky_detail_find_button")
                ) {
                    Icon(Icons.Rounded.Explore, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.sky_action_find_it))
                }
                FilledTonalButton(
                    onClick = onTogglePath,
                    modifier = Modifier.weight(1f).testTag("sky_detail_path_button")
                ) {
                    Icon(Icons.Rounded.Timeline, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(
                        if (isShowingPath) stringResource(R.string.sky_action_hide_path)
                        else stringResource(R.string.sky_action_show_path)
                    )
                }
            }

            if (canAlign && isVisibleNow) {
                OutlinedButton(
                    onClick = onAlignToTarget,
                    modifier = Modifier.fillMaxWidth().testTag("sky_detail_align_button")
                ) {
                    Icon(Icons.Rounded.MyLocation, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.sky_action_align_heading))
                }
            }
        }
    }
}

@Composable
private fun DetailLine(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.width(12.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.Medium
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SkySearchSheet(
    catalog: SkyCatalog,
    snapshot: SkyRenderSnapshot,
    onDismiss: () -> Unit,
    onSelectTarget: (SkyProjectionAndEvents.SkyTarget, startFinding: Boolean) -> Unit
) {
    var query by remember { mutableStateOf("") }
    val results = remember(query, catalog, snapshot.timeMillis) {
        SkyProjectionAndEvents.searchTargets(query, catalog, snapshot.timeMillis, 40)
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        properties = ModalBottomSheetProperties(securePolicy = LocalSecureFlagPolicy.current)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = stringResource(R.string.sky_search_title),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )

            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                modifier = Modifier.fillMaxWidth().testTag("sky_search_input"),
                placeholder = { Text(stringResource(R.string.sky_search_hint)) },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                trailingIcon = {
                    if (query.isNotEmpty()) {
                        IconButton(onClick = { query = "" }) {
                            Icon(Icons.Rounded.Close, contentDescription = stringResource(R.string.sky_clear_search))
                        }
                    }
                },
                singleLine = true
            )

            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("Jupiter", "Saptarishi", "Dhruva", "Orion", "M31", "Perseids").forEach { chip ->
                    AssistChip(
                        onClick = { query = chip },
                        label = { Text(chip) }
                    )
                }
            }

            LazyColumn(
                modifier = Modifier.fillMaxWidth().heightIn(max = 380.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                items(results, key = { it.id }) { item ->
                    val hor = SkyAstronomyMath.equatorialToHorizontal(
                        item.raHoursDate, item.decDegDate, snapshot.latDeg, snapshot.lstDeg, true
                    )
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onSelectTarget(item, false) }
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (!item.indianName.isNullOrBlank()) {
                                        "${item.englishName} · ${item.indianName}"
                                    } else {
                                        item.englishName
                                    },
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${item.subtitle} · Alt %.0f°".format(hor.altitudeDeg),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            TextButton(onClick = { onSelectTarget(item, true) }) {
                                Text(stringResource(R.string.sky_action_find_it))
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SkyTimeTravelSheet(
    simulatedTimeMillis: Long,
    timeOffsetMillis: Long,
    timeFormat: TimeFormat,
    isPlaying: Boolean,
    speed: SkyTimelapseSpeed,
    onDismiss: () -> Unit,
    onSetTimeMillis: (Long) -> Unit,
    onResetToNow: () -> Unit,
    onTogglePlay: () -> Unit,
    onSelectSpeed: (SkyTimelapseSpeed) -> Unit
) {
    var sliderDaysMode by remember { mutableStateOf(false) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        properties = ModalBottomSheetProperties(securePolicy = LocalSecureFlagPolicy.current)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = stringResource(R.string.sky_time_travel_title),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = formatLocalDateTime(simulatedTimeMillis, timeFormat),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                FilledTonalButton(
                    onClick = onResetToNow,
                    modifier = Modifier.testTag("sky_time_now_button")
                ) {
                    Text(stringResource(R.string.sky_time_now))
                }
            }

            // Slider mode switch: +/-12 hours vs +/-30 days
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = !sliderDaysMode,
                    onClick = { sliderDaysMode = false },
                    label = { Text("±12 hours") }
                )
                FilterChip(
                    selected = sliderDaysMode,
                    onClick = { sliderDaysMode = true },
                    label = { Text("±30 days") }
                )
            }

            val maxRangeMs = if (sliderDaysMode) 30L * 86_400_000L else 12L * 3_600_000L
            val clampedOffset = timeOffsetMillis.coerceIn(-maxRangeMs, maxRangeMs)
            val nowBase = simulatedTimeMillis - timeOffsetMillis
            Slider(
                value = (clampedOffset.toFloat() / maxRangeMs.toFloat()).coerceIn(-1f, 1f),
                onValueChange = { frac ->
                    onSetTimeMillis(nowBase + (frac * maxRangeMs).toLong())
                },
                valueRange = -1f..1f,
                modifier = Modifier.fillMaxWidth().testTag("sky_time_slider")
            )

            // Quick step buttons (-1mo, -1d, -1h, +1h, +1d, +1mo)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                val steps = listOf(
                    "-1mo" to -30L * 86_400_000L,
                    "-1d" to -86_400_000L,
                    "-1h" to -3_600_000L,
                    "+1h" to 3_600_000L,
                    "+1d" to 86_400_000L,
                    "+1mo" to 30L * 86_400_000L
                )
                steps.forEach { (label, delta) ->
                    OutlinedButton(
                        onClick = { onSetTimeMillis(simulatedTimeMillis + delta) },
                        modifier = Modifier.weight(1f),
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 2.dp, vertical = 6.dp)
                    ) {
                        Text(label, style = MaterialTheme.typography.labelSmall)
                    }
                }
            }

            HorizontalDivider()

            // Time-lapse Play/Pause + Speed
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Button(
                    onClick = onTogglePlay,
                    modifier = Modifier.testTag("sky_timelapse_play_button")
                ) {
                    Icon(
                        imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = null
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(if (isPlaying) stringResource(R.string.sky_timelapse_pause) else stringResource(R.string.sky_timelapse_play))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    SkyTimelapseSpeed.entries.forEach { spd ->
                        FilterChip(
                            selected = speed == spd,
                            onClick = { onSelectSpeed(spd) },
                            label = { Text(spd.label) }
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SkyTonightAndEventsSheet(
    catalog: SkyCatalog,
    snapshot: SkyRenderSnapshot,
    timeFormat: TimeFormat,
    onDismiss: () -> Unit,
    onShowEventInSky: (timeMillis: Long, targetId: String) -> Unit,
    onSelectTarget: (SkyProjectionAndEvents.SkyTarget) -> Unit
) {
    var selectedTab by remember { mutableIntStateOf(0) }
    val tonight = remember(snapshot.timeMillis / 600_000L, snapshot.latDeg, snapshot.lonDeg, catalog) {
        SkyProjectionAndEvents.computeTonightSummary(snapshot.timeMillis, snapshot.latDeg, snapshot.lonDeg, catalog)
    }
    val upcomingEvents = remember(snapshot.timeMillis / 86_400_000L, catalog) {
        SkyProjectionAndEvents.scanUpcomingEvents(snapshot.timeMillis, catalog, daysAhead = 60)
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        properties = ModalBottomSheetProperties(securePolicy = LocalSecureFlagPolicy.current)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp)
        ) {
            TabRow(selectedTabIndex = selectedTab) {
                Tab(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    text = { Text(stringResource(R.string.sky_tab_tonight)) }
                )
                Tab(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    text = { Text(stringResource(R.string.sky_tab_upcoming_60d)) }
                )
            }
            Spacer(Modifier.height(12.dp))

            if (selectedTab == 0) {
                LazyColumn(
                    modifier = Modifier.fillMaxWidth().heightIn(max = 460.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    item {
                        Card {
                            Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(stringResource(R.string.sky_tonight_twilight_title), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                DetailLine("Sunset", formatLocalTime(tonight.twilight.sunsetMillis, timeFormat))
                                DetailLine("Civil / Nautical Dusk", "${formatLocalTime(tonight.twilight.civilDuskMillis, timeFormat)} / ${formatLocalTime(tonight.twilight.nauticalDuskMillis, timeFormat)}")
                                DetailLine("Astronomical Dark", "${formatLocalTime(tonight.twilight.astronomicalDuskMillis, timeFormat)} – ${formatLocalTime(tonight.twilight.astronomicalDawnMillis, timeFormat)}")
                                val darkStr = if (tonight.darkSkyWindow.durationMinutes > 0) {
                                    "${formatLocalTime(tonight.darkSkyWindow.startMillis, timeFormat)} – ${formatLocalTime(tonight.darkSkyWindow.endMillis, timeFormat)} (${tonight.darkSkyWindow.durationMinutes / 60}h ${tonight.darkSkyWindow.durationMinutes % 60}m)"
                                } else {
                                    "None (Moon or twilight all night)"
                                }
                                DetailLine("Dark Sky Window", darkStr)
                            }
                        }
                    }

                    item {
                        Card {
                            Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(stringResource(R.string.sky_tonight_moon_title), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                DetailLine("Phase", "${SkyProjectionAndEvents.moonPhaseLabel(tonight.moonState.phaseFraction)} (${tonight.moonState.illuminationPercent}%)")
                                DetailLine(
                                    "Rise / Set",
                                    "${formatLocalTime(tonight.moonRiseSet.riseTimeMillis, timeFormat)} / ${formatLocalTime(tonight.moonRiseSet.setTimeMillis, timeFormat)}"
                                )
                            }
                        }
                    }

                    if (tonight.visiblePlanets.isNotEmpty()) {
                        item {
                            Text(stringResource(R.string.sky_tonight_planets), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        }
                        items(tonight.visiblePlanets) { p ->
                            Card(
                                modifier = Modifier.fillMaxWidth().clickable {
                                    SkyProjectionAndEvents.resolveTargetById(p.planetId.key, catalog, snapshot.timeMillis)
                                        ?.let(onSelectTarget)
                                }
                            ) {
                                Row(
                                    Modifier.fillMaxWidth().padding(12.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column {
                                        Text(
                                            text = if (p.indianName != null) "${p.name} (${p.indianName})" else p.name,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                        Text(
                                            text = "Best at ${formatLocalTime(p.bestTimeMillis, timeFormat)} · Max Alt %.0f°".format(p.maxAltitudeDeg),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Text("Mag %.1f".format(p.magnitude), style = MaterialTheme.typography.labelMedium)
                                }
                            }
                        }
                    }

                    if (tonight.activeShowers.isNotEmpty()) {
                        item {
                            Text(stringResource(R.string.sky_tonight_showers), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        }
                        items(tonight.activeShowers) { sh ->
                            Card(
                                modifier = Modifier.fillMaxWidth().clickable {
                                    onSelectTarget(SkyProjectionAndEvents.buildMeteorTarget(sh, snapshot.jd))
                                }
                            ) {
                                Column(Modifier.fillMaxWidth().padding(12.dp)) {
                                    Text("${sh.name} (approx.)", fontWeight = FontWeight.SemiBold)
                                    Text(
                                        "Peak ~${SkyProjectionAndEvents.monthShortName(sh.peakMonth)} ${sh.peakDay} · ZHR ${sh.zhr} · ${sh.speedKms} km/s",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }

                    if (tonight.goodTargetsNow.isNotEmpty()) {
                        item {
                            Text(stringResource(R.string.sky_tonight_good_targets), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        }
                        items(tonight.goodTargetsNow) { row ->
                            Card(
                                modifier = Modifier.fillMaxWidth().clickable { onSelectTarget(row.target) }
                            ) {
                                Row(
                                    Modifier.fillMaxWidth().padding(12.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(Modifier.weight(1f)) {
                                        Text(row.target.englishName, fontWeight = FontWeight.SemiBold)
                                        Text(row.target.subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    Text("Alt %.0f°".format(row.altitudeDeg), style = MaterialTheme.typography.labelMedium)
                                }
                            }
                        }
                    }

                    if (tonight.brightestStarsNow.isNotEmpty()) {
                        item {
                            Text(stringResource(R.string.sky_tonight_bright_stars), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        }
                        items(tonight.brightestStarsNow) { row ->
                            Card(
                                modifier = Modifier.fillMaxWidth().clickable { onSelectTarget(row.target) }
                            ) {
                                Row(
                                    Modifier.fillMaxWidth().padding(12.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        if (row.target.indianName != null) "${row.target.englishName} (${row.target.indianName})"
                                        else row.target.englishName,
                                        fontWeight = FontWeight.Medium
                                    )
                                    Text("Alt %.0f°".format(row.altitudeDeg), style = MaterialTheme.typography.labelMedium)
                                }
                            }
                        }
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxWidth().heightIn(max = 460.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(upcomingEvents) { ev ->
                        Card {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(ev.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                                    Text(
                                        formatLocalDateTime(ev.timeMillis, timeFormat),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    Text(ev.detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                TextButton(onClick = { onShowEventInSky(ev.timeMillis, ev.targetId) }) {
                                    Text(stringResource(R.string.sky_show_in_sky))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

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
    onOpenFullSettings: () -> Unit
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        properties = ModalBottomSheetProperties(securePolicy = LocalSecureFlagPolicy.current)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 540.dp)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(stringResource(R.string.sky_layers_title), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                TextButton(onClick = onOpenFullSettings) {
                    Icon(Icons.Rounded.Settings, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(stringResource(R.string.sky_all_settings))
                }
            }

            Text("Magnitude Limit: %.1f".format(settings.skyMagnitudeLimit), style = MaterialTheme.typography.labelLarge)
            Slider(
                value = settings.skyMagnitudeLimit,
                onValueChange = onMagnitudeLimitChanged,
                valueRange = 3.0f..6.5f,
                modifier = Modifier.fillMaxWidth().testTag("sky_mag_limit_slider")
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
                                }
                            )
                        }
                    )
                }
            }

            Text(stringResource(R.string.sky_label_density_label), style = MaterialTheme.typography.labelLarge)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SkyLabelDensity.entries.forEach { d ->
                    FilterChip(
                        selected = settings.skyLabelDensity == d,
                        onClick = { onLabelDensityChanged(d) },
                        label = { Text(d.name.lowercase().replaceFirstChar { it.uppercase() }) }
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
        modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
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
    onRemoveFavorite: (String) -> Unit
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
                        SkyAstronomyMath.HorizontalCoords(buf[0], buf[1])
                )
            }
        }
        list.sortedBy { it.first.magnitude ?: 99.0 }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        properties = ModalBottomSheetProperties(securePolicy = LocalSecureFlagPolicy.current)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp)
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
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    stringResource(R.string.sky_polaris_finder_body, abs(snapshot.latDeg)),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Button(
                                        onClick = {
                                            val next = if (activePoleFinder == PoleFinderMode.POLARIS_NORTH) PoleFinderMode.NONE else PoleFinderMode.POLARIS_NORTH
                                            onActivatePoleFinder(next)
                                            onDismiss()
                                        }
                                    ) {
                                        Text(
                                            if (activePoleFinder == PoleFinderMode.POLARIS_NORTH) stringResource(R.string.sky_hide_guide)
                                            else stringResource(R.string.sky_show_polaris_guide)
                                        )
                                    }
                                    if (isNorthern) {
                                        OutlinedButton(onClick = {
                                            SkyProjectionAndEvents.resolveTargetById("star_47", catalog, snapshot.timeMillis)
                                                ?.let { onSelectTarget(it, true) }
                                        }) {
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
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    stringResource(R.string.sky_southern_cross_finder_body),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Button(
                                        onClick = {
                                            val next = if (activePoleFinder == PoleFinderMode.SOUTHERN_CROSS) PoleFinderMode.NONE else PoleFinderMode.SOUTHERN_CROSS
                                            onActivatePoleFinder(next)
                                            onDismiss()
                                        }
                                    ) {
                                        Text(
                                            if (activePoleFinder == PoleFinderMode.SOUTHERN_CROSS) stringResource(R.string.sky_hide_guide)
                                            else stringResource(R.string.sky_show_crux_guide)
                                        )
                                    }
                                    if (!isNorthern) {
                                        OutlinedButton(onClick = {
                                            SkyProjectionAndEvents.resolveTargetById("star_13", catalog, snapshot.timeMillis)
                                                ?.let { onSelectTarget(it, true) }
                                        }) {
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
                            modifier = Modifier.padding(16.dp)
                        )
                    } else {
                        LazyColumn(
                            modifier = Modifier.fillMaxWidth().heightIn(max = 380.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            items(favoriteTargets, key = { it.id }) { target ->
                                val hor = SkyAstronomyMath.equatorialToHorizontal(target.raHoursDate, target.decDegDate, snapshot.latDeg, snapshot.lstDeg, true)
                                val rts = SkyAstronomyMath.computeRiseTransitSet(target.raHoursDate, target.decDegDate, snapshot.latDeg, snapshot.lonDeg, snapshot.timeMillis)
                                Card(modifier = Modifier.fillMaxWidth().clickable { onSelectTarget(target, true) }) {
                                    Row(
                                        Modifier.fillMaxWidth().padding(12.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(Modifier.weight(1f)) {
                                            Text(target.englishName, fontWeight = FontWeight.SemiBold)
                                            Text(
                                                "Alt %.0f° · Rise %s / Set %s".format(
                                                    hor.altitudeDeg,
                                                    formatLocalTime(rts.riseTimeMillis, timeFormat),
                                                    formatLocalTime(rts.setTimeMillis, timeFormat)
                                                ),
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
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
                        modifier = Modifier.fillMaxWidth().heightIn(max = 400.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        item {
                            Text(
                                stringResource(R.string.sky_above_horizon_subtitle, aboveHorizonList.size),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        items(aboveHorizonList, key = { it.first.id }) { (target, hor) ->
                            val dir = DirectionUtils.getCardinalDirection(hor.azimuthDeg.toFloat())
                            Card(modifier = Modifier.fillMaxWidth().clickable { onSelectTarget(target, false) }) {
                                Row(
                                    Modifier.fillMaxWidth().padding(12.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(Modifier.weight(1f)) {
                                        Text(
                                            text = if (target.indianName != null) "${target.englishName} (${target.indianName})" else target.englishName,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                        Text(
                                            text = "Direction $dir (%.0f°), Altitude %.0f° above horizon, Mag %.1f".format(
                                                hor.azimuthDeg, hor.altitudeDeg, target.magnitude ?: 0.0
                                            ),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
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
    onConfirm: (lat: Double, lon: Double) -> Unit
) {
    var latText by remember { mutableStateOf("%.4f".format(Locale.US, initialLat)) }
    var lonText by remember { mutableStateOf("%.4f".format(Locale.US, initialLon)) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(securePolicy = LocalSecureFlagPolicy.current),
        title = { Text(stringResource(R.string.sky_manual_location_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = stringResource(R.string.sky_manual_location_body),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = latText,
                    onValueChange = { latText = it; errorMsg = null },
                    label = { Text(stringResource(R.string.sky_latitude_label)) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("sky_manual_lat_input")
                )
                OutlinedTextField(
                    value = lonText,
                    onValueChange = { lonText = it; errorMsg = null },
                    label = { Text(stringResource(R.string.sky_longitude_label)) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("sky_manual_lon_input")
                )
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
                        errorMsg = "Enter latitude (-90..90) and longitude (-180..180)"
                    } else {
                        onConfirm(lat, lon)
                    }
                }
            ) {
                Text(stringResource(R.string.sky_apply))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(android.R.string.cancel))
            }
        }
    )
}
