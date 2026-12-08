package com.compass.app.ui.sky

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.compass.app.R
import com.compass.app.data.SkyCatalog
import com.compass.app.data.SkyTimelapseSpeed
import com.compass.app.data.TimeFormat
import com.compass.app.ui.common.LocalSecureFlagPolicy
import com.compass.app.utils.SkyAstronomyMath
import com.compass.app.utils.SkyProjectionAndEvents

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SkySearchSheet(
    catalog: SkyCatalog,
    snapshot: SkyRenderSnapshot,
    onDismiss: () -> Unit,
    onSelectTarget: (SkyProjectionAndEvents.SkyTarget, startFinding: Boolean) -> Unit,
) {
    var query by remember { mutableStateOf("") }
    val results = remember(query, catalog, snapshot.timeMillis) {
        SkyProjectionAndEvents.searchTargets(query, catalog, snapshot.timeMillis, 40)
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
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = stringResource(R.string.sky_search_title),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
            )

            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("sky_search_input"),
                placeholder = { Text(stringResource(R.string.sky_search_hint)) },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                trailingIcon = {
                    if (query.isNotEmpty()) {
                        IconButton(onClick = { query = "" }) {
                            Icon(Icons.Rounded.Close, contentDescription = stringResource(R.string.sky_clear_search))
                        }
                    }
                },
                singleLine = true,
            )

            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("Jupiter", "Saptarishi", "Dhruva", "Orion", "M31", "Perseids").forEach { chip ->
                    AssistChip(
                        onClick = { query = chip },
                        label = { Text(chip) },
                    )
                }
            }

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 380.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                items(results, key = { it.id }) { item ->
                    val hor = SkyAstronomyMath.equatorialToHorizontal(
                        item.raHoursDate, item.decDegDate, snapshot.latDeg, snapshot.lstDeg, true,
                    )
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onSelectTarget(item, false) },
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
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
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = stringResource(R.string.sky_search_subtitle_alt_format, item.subtitle, hor.altitudeDeg),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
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
    onSelectSpeed: (SkyTimelapseSpeed) -> Unit,
) {
    var sliderDaysMode by remember { mutableStateOf(false) }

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
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column {
                    Text(
                        text = stringResource(R.string.sky_time_travel_title),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = formatSkyLocalDateTime(simulatedTimeMillis, timeFormat),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                FilledTonalButton(
                    onClick = onResetToNow,
                    modifier = Modifier.testTag("sky_time_now_button"),
                ) {
                    Text(stringResource(R.string.sky_time_now))
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = !sliderDaysMode,
                    onClick = { sliderDaysMode = false },
                    label = { Text(stringResource(R.string.sky_time_range_12h)) },
                )
                FilterChip(
                    selected = sliderDaysMode,
                    onClick = { sliderDaysMode = true },
                    label = { Text(stringResource(R.string.sky_time_range_30d)) },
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
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("sky_time_slider"),
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                val steps = listOf(
                    "-1mo" to -30L * 86_400_000L,
                    "-1d" to -86_400_000L,
                    "-1h" to -3_600_000L,
                    "+1h" to 3_600_000L,
                    "+1d" to 86_400_000L,
                    "+1mo" to 30L * 86_400_000L,
                )
                steps.forEach { (label, delta) ->
                    OutlinedButton(
                        onClick = { onSetTimeMillis(simulatedTimeMillis + delta) },
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(horizontal = 2.dp, vertical = 6.dp),
                    ) {
                        Text(label, style = MaterialTheme.typography.labelSmall)
                    }
                }
            }

            HorizontalDivider()

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Button(
                    onClick = onTogglePlay,
                    modifier = Modifier.testTag("sky_timelapse_play_button"),
                ) {
                    Icon(
                        imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = null,
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        if (isPlaying) stringResource(R.string.sky_timelapse_pause)
                        else stringResource(R.string.sky_timelapse_play),
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    SkyTimelapseSpeed.entries.forEach { spd ->
                        FilterChip(
                            selected = speed == spd,
                            onClick = { onSelectSpeed(spd) },
                            label = { Text(spd.label) },
                        )
                    }
                }
            }
        }
    }
}
