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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.ModalBottomSheetProperties
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.compass.app.R
import com.compass.app.data.SkyCatalog
import com.compass.app.data.TimeFormat
import com.compass.app.ui.common.LocalSecureFlagPolicy
import com.compass.app.utils.SkyProjectionAndEvents

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SkyTonightAndEventsSheet(
    catalog: SkyCatalog,
    snapshot: SkyRenderSnapshot,
    timeFormat: TimeFormat,
    onDismiss: () -> Unit,
    onShowEventInSky: (timeMillis: Long, targetId: String) -> Unit,
    onSelectTarget: (SkyProjectionAndEvents.SkyTarget) -> Unit,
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
        properties = ModalBottomSheetProperties(securePolicy = LocalSecureFlagPolicy.current),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp),
        ) {
            TabRow(selectedTabIndex = selectedTab) {
                Tab(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    text = { Text(stringResource(R.string.sky_tab_tonight)) },
                )
                Tab(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    text = { Text(stringResource(R.string.sky_tab_upcoming_60d)) },
                )
            }
            Spacer(Modifier.height(12.dp))

            if (selectedTab == 0) {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 460.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    item(key = "twilight") {
                        Card {
                            Column(
                                Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Text(
                                    stringResource(R.string.sky_tonight_twilight_title),
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                )
                                SkyDetailLine(
                                    stringResource(R.string.sky_tonight_sunset),
                                    formatSkyLocalTime(tonight.twilight.sunsetMillis, timeFormat),
                                )
                                SkyDetailLine(
                                    stringResource(R.string.sky_tonight_civil_nautical),
                                    "${formatSkyLocalTime(tonight.twilight.civilDuskMillis, timeFormat)} / ${formatSkyLocalTime(tonight.twilight.nauticalDuskMillis, timeFormat)}",
                                )
                                SkyDetailLine(
                                    stringResource(R.string.sky_tonight_astro_dark),
                                    "${formatSkyLocalTime(tonight.twilight.astronomicalDuskMillis, timeFormat)} – ${formatSkyLocalTime(tonight.twilight.astronomicalDawnMillis, timeFormat)}",
                                )
                                val darkStr = if (tonight.darkSkyWindow.durationMinutes > 0) {
                                    "${formatSkyLocalTime(tonight.darkSkyWindow.startMillis, timeFormat)} – ${formatSkyLocalTime(tonight.darkSkyWindow.endMillis, timeFormat)} (${tonight.darkSkyWindow.durationMinutes / 60}h ${tonight.darkSkyWindow.durationMinutes % 60}m)"
                                } else {
                                    stringResource(R.string.sky_tonight_no_dark_window)
                                }
                                SkyDetailLine(stringResource(R.string.sky_tonight_dark_window), darkStr)
                            }
                        }
                    }

                    item(key = "moon") {
                        Card {
                            Column(
                                Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Text(
                                    stringResource(R.string.sky_tonight_moon_title),
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                )
                                SkyDetailLine(
                                    stringResource(R.string.sky_detail_phase),
                                    "${SkyProjectionAndEvents.moonPhaseLabel(tonight.moonState.phaseFraction)} (${tonight.moonState.illuminationPercent}%)",
                                )
                                SkyDetailLine(
                                    stringResource(R.string.sky_detail_rise_set),
                                    "${formatSkyLocalTime(tonight.moonRiseSet.riseTimeMillis, timeFormat)} / ${formatSkyLocalTime(tonight.moonRiseSet.setTimeMillis, timeFormat)}",
                                )
                            }
                        }
                    }

                    if (tonight.visiblePlanets.isNotEmpty()) {
                        item(key = "planets_header") {
                            Text(
                                stringResource(R.string.sky_tonight_planets),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                        items(tonight.visiblePlanets, key = { "planet_${it.planetId.key}" }) { p ->
                            Card(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        SkyProjectionAndEvents.resolveTargetById(p.planetId.key, catalog, snapshot.timeMillis)
                                            ?.let(onSelectTarget)
                                    },
                            ) {
                                Row(
                                    Modifier
                                        .fillMaxWidth()
                                        .padding(12.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Column {
                                        Text(
                                            text = if (p.indianName != null) "${p.name} (${p.indianName})" else p.name,
                                            fontWeight = FontWeight.SemiBold,
                                        )
                                        Text(
                                            text = stringResource(
                                                R.string.sky_tonight_planet_best_format,
                                                formatSkyLocalTime(p.bestTimeMillis, timeFormat),
                                                p.maxAltitudeDeg,
                                            ),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                    Text(
                                        stringResource(R.string.sky_mag_short_format, p.magnitude),
                                        style = MaterialTheme.typography.labelMedium,
                                    )
                                }
                            }
                        }
                    }

                    if (tonight.activeShowers.isNotEmpty()) {
                        item(key = "showers_header") {
                            Text(
                                stringResource(R.string.sky_tonight_showers),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                        items(tonight.activeShowers, key = { "shower_${it.id}" }) { sh ->
                            Card(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        onSelectTarget(SkyProjectionAndEvents.buildMeteorTarget(sh, snapshot.jd))
                                    },
                            ) {
                                Column(
                                    Modifier
                                        .fillMaxWidth()
                                        .padding(12.dp),
                                ) {
                                    Text(
                                        stringResource(R.string.sky_tonight_shower_approx_format, sh.name),
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                    Text(
                                        stringResource(
                                            R.string.sky_tonight_shower_peak_format,
                                            SkyProjectionAndEvents.monthShortName(sh.peakMonth),
                                            sh.peakDay,
                                            sh.zhr,
                                            sh.speedKms,
                                        ),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                    }

                    if (tonight.goodTargetsNow.isNotEmpty()) {
                        item(key = "targets_header") {
                            Text(
                                stringResource(R.string.sky_tonight_good_targets),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                        items(tonight.goodTargetsNow, key = { "good_${it.target.id}" }) { row ->
                            Card(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onSelectTarget(row.target) },
                            ) {
                                Row(
                                    Modifier
                                        .fillMaxWidth()
                                        .padding(12.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Column(Modifier.weight(1f)) {
                                        Text(row.target.englishName, fontWeight = FontWeight.SemiBold)
                                        Text(
                                            row.target.subtitle,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                    Text(
                                        stringResource(R.string.sky_alt_short_format, row.altitudeDeg),
                                        style = MaterialTheme.typography.labelMedium,
                                    )
                                }
                            }
                        }
                    }

                    if (tonight.brightestStarsNow.isNotEmpty()) {
                        item(key = "stars_header") {
                            Text(
                                stringResource(R.string.sky_tonight_bright_stars),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                        items(tonight.brightestStarsNow, key = { "bright_${it.target.id}" }) { row ->
                            Card(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onSelectTarget(row.target) },
                            ) {
                                Row(
                                    Modifier
                                        .fillMaxWidth()
                                        .padding(12.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Text(
                                        if (row.target.indianName != null) "${row.target.englishName} (${row.target.indianName})"
                                        else row.target.englishName,
                                        fontWeight = FontWeight.Medium,
                                    )
                                    Text(
                                        stringResource(R.string.sky_alt_short_format, row.altitudeDeg),
                                        style = MaterialTheme.typography.labelMedium,
                                    )
                                }
                            }
                        }
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 460.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(upcomingEvents, key = { "${it.timeMillis}_${it.targetId}_${it.title}" }) { ev ->
                        Card {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(ev.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                                    Text(
                                        formatSkyLocalDateTime(ev.timeMillis, timeFormat),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary,
                                    )
                                    Text(
                                        ev.detail,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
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
