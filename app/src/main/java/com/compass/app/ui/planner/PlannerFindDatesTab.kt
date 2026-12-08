package com.compass.app.ui.planner

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.NightsStay
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.WbSunny
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.compass.app.R
import com.compass.app.data.TimeFormat
import com.compass.app.utils.AlignmentMatch
import com.compass.app.utils.AlignmentType
import com.compass.app.utils.PlannerBody
import com.compass.app.utils.PlannerBodyChoice
import com.compass.app.utils.PlannerEngine
import com.compass.app.utils.SkyConditionFilter
import java.util.Locale
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun PlannerFindDatesTab(
    uiState: PlannerUiState,
    timeFormat: TimeFormat,
    onSelectBody: (PlannerBodyChoice) -> Unit,
    onSelectAlignmentType: (AlignmentType) -> Unit,
    onToleranceChanged: (Double) -> Unit,
    onSelectRangeDays: (Int) -> Unit,
    onSelectMinMoonIllumination: (Double) -> Unit,
    onSelectSkyCondition: (SkyConditionFilter) -> Unit,
    onSelectTimeWindow: (Int, Int) -> Unit,
    onStartSearch: () -> Unit,
    onCancelSearch: () -> Unit,
    onSelectMatch: (AlignmentMatch) -> Unit,
) {
    val canSearch = uiState.observerLat != null && uiState.observerLon != null

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("planner_find_dates_list"),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(key = "controls") {
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    // Body choice
                    SectionLabel(stringResource(R.string.planner_body_label))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = uiState.bodyChoice == PlannerBodyChoice.SUN,
                            onClick = { onSelectBody(PlannerBodyChoice.SUN) },
                            label = { Text(stringResource(R.string.planner_body_sun)) },
                            modifier = Modifier.testTag("planner_body_sun_chip"),
                        )
                        FilterChip(
                            selected = uiState.bodyChoice == PlannerBodyChoice.MOON,
                            onClick = { onSelectBody(PlannerBodyChoice.MOON) },
                            label = { Text(stringResource(R.string.planner_body_moon)) },
                            modifier = Modifier.testTag("planner_body_moon_chip"),
                        )
                        FilterChip(
                            selected = uiState.bodyChoice == PlannerBodyChoice.BOTH,
                            onClick = { onSelectBody(PlannerBodyChoice.BOTH) },
                            label = { Text(stringResource(R.string.planner_body_both)) },
                            modifier = Modifier.testTag("planner_body_both_chip"),
                        )
                    }

                    // Alignment zone
                    SectionLabel(stringResource(R.string.planner_zone_label))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        FilterChip(
                            selected = uiState.alignmentType == AlignmentType.CENTERED_ON_TOP,
                            onClick = { onSelectAlignmentType(AlignmentType.CENTERED_ON_TOP) },
                            label = { Text(stringResource(R.string.planner_zone_top)) },
                            modifier = Modifier.testTag("planner_zone_top_chip"),
                        )
                        FilterChip(
                            selected = uiState.alignmentType == AlignmentType.ANYWHERE_ON_TARGET,
                            onClick = { onSelectAlignmentType(AlignmentType.ANYWHERE_ON_TARGET) },
                            label = { Text(stringResource(R.string.planner_zone_anywhere)) },
                            modifier = Modifier.testTag("planner_zone_anywhere_chip"),
                        )
                        FilterChip(
                            selected = uiState.alignmentType == AlignmentType.HORIZON_BEHIND_TARGET,
                            onClick = { onSelectAlignmentType(AlignmentType.HORIZON_BEHIND_TARGET) },
                            label = { Text(stringResource(R.string.planner_zone_horizon)) },
                            modifier = Modifier.testTag("planner_zone_horizon_chip"),
                        )
                    }

                    // Tolerance slider (0.25°..3°)
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = stringResource(R.string.planner_tolerance_format, uiState.toleranceDeg),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Medium,
                        )
                        Slider(
                            value = uiState.toleranceDeg.toFloat().coerceIn(
                                PlannerEngine.MIN_TOLERANCE_DEG.toFloat(),
                                PlannerEngine.MAX_TOLERANCE_DEG.toFloat(),
                            ),
                            onValueChange = { raw ->
                                val stepped = ((raw * 4f).roundToInt() / 4.0)
                                onToleranceChanged(stepped)
                            },
                            valueRange = PlannerEngine.MIN_TOLERANCE_DEG.toFloat()..PlannerEngine.MAX_TOLERANCE_DEG.toFloat(),
                            modifier = Modifier.fillMaxWidth().testTag("planner_tolerance_slider"),
                        )
                    }

                    // Date range
                    SectionLabel(stringResource(R.string.planner_date_range_label))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(
                            30 to R.string.planner_range_30d,
                            90 to R.string.planner_range_90d,
                            365 to R.string.planner_range_365d,
                            730 to R.string.planner_range_730d,
                        ).forEach { (days, resId) ->
                            FilterChip(
                                selected = uiState.rangeDays == days,
                                onClick = { onSelectRangeDays(days) },
                                label = { Text(stringResource(resId)) },
                                modifier = Modifier.testTag("planner_range_${days}_chip"),
                            )
                        }
                    }

                    // Moon illumination filter (shown when Moon or Both selected)
                    if (uiState.bodyChoice != PlannerBodyChoice.SUN) {
                        SectionLabel(stringResource(R.string.planner_moon_illum_label))
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(
                                0.0 to R.string.planner_moon_any,
                                0.50 to R.string.planner_moon_50,
                                0.90 to R.string.planner_moon_90,
                                0.96 to R.string.planner_moon_full,
                            ).forEach { (frac, resId) ->
                                FilterChip(
                                    selected = kotlin.math.abs(uiState.minMoonIllumination - frac) < 0.01,
                                    onClick = { onSelectMinMoonIllumination(frac) },
                                    label = { Text(stringResource(resId)) },
                                )
                            }
                        }
                    }

                    // Sky condition
                    SectionLabel(stringResource(R.string.planner_sky_cond_label))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(
                            SkyConditionFilter.ANY to R.string.planner_sky_any,
                            SkyConditionFilter.GOLDEN_HOUR to R.string.planner_sky_golden,
                            SkyConditionFilter.BLUE_HOUR to R.string.planner_sky_blue,
                            SkyConditionFilter.NIGHT to R.string.planner_sky_night,
                        ).forEach { (cond, resId) ->
                            FilterChip(
                                selected = uiState.skyCondition == cond,
                                onClick = { onSelectSkyCondition(cond) },
                                label = { Text(stringResource(resId)) },
                            )
                        }
                    }

                    // Time of day window
                    SectionLabel(stringResource(R.string.planner_time_window_label))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(
                            Triple(0, 1439, R.string.planner_time_all),
                            Triple(4 * 60, 11 * 60, R.string.planner_time_morning),
                            Triple(15 * 60, 22 * 60, R.string.planner_time_evening),
                            Triple(20 * 60, 5 * 60, R.string.planner_time_night),
                        ).forEach { (startMin, endMin, resId) ->
                            val selected = uiState.timeWindowStartMinutes == startMin &&
                                uiState.timeWindowEndMinutes == endMin
                            FilterChip(
                                selected = selected,
                                onClick = { onSelectTimeWindow(startMin, endMin) },
                                label = { Text(stringResource(resId)) },
                            )
                        }
                    }

                    if (!canSearch) {
                        Text(
                            text = stringResource(R.string.planner_need_observer_hint),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }

                    if (uiState.isSearching) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                text = stringResource(
                                    R.string.planner_searching_format,
                                    (uiState.searchProgress * 100f).roundToInt(),
                                ),
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary,
                            )
                            LinearProgressIndicator(
                                progress = { uiState.searchProgress.coerceIn(0f, 1f) },
                                modifier = Modifier.fillMaxWidth(),
                            )
                            OutlinedButton(
                                onClick = onCancelSearch,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .minimumInteractiveComponentSize()
                                    .testTag("planner_cancel_search_button"),
                            ) {
                                Text(stringResource(R.string.planner_cancel_search))
                            }
                        }
                    } else {
                        Button(
                            onClick = onStartSearch,
                            enabled = canSearch,
                            modifier = Modifier
                                .fillMaxWidth()
                                .minimumInteractiveComponentSize()
                                .testTag("planner_start_search_button"),
                        ) {
                            Icon(Icons.Outlined.Search, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.size(6.dp))
                            Text(stringResource(R.string.planner_search_button))
                        }
                    }
                }
            }
        }

        if (uiState.hasSearched && !uiState.isSearching) {
            item(key = "results_header") {
                if (uiState.matches.isEmpty()) {
                    Card(
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                        ),
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Text(
                                text = stringResource(R.string.planner_no_matches_title),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Text(
                                text = stringResource(R.string.planner_no_matches_subtitle),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                } else {
                    Text(
                        text = stringResource(R.string.planner_matches_count_format, uiState.matches.size),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(horizontal = 4.dp),
                    )
                }
            }
        }

        items(uiState.matches, key = { it.id }) { match ->
            AlignmentMatchCard(
                match = match,
                timeFormat = timeFormat,
                onClick = { onSelectMatch(match) },
            )
        }

        item(key = "bottom_pad") {
            Spacer(modifier = Modifier.height(32.dp))
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AlignmentMatchCard(
    match: AlignmentMatch,
    timeFormat: TimeFormat,
    onClick: () -> Unit,
) {
    val bodyLabel = stringResource(
        if (match.body == PlannerBody.SUN) R.string.planner_body_sun else R.string.planner_body_moon,
    )
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .testTag("planner_match_card_${match.id}"),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = if (match.body == PlannerBody.SUN) Icons.Outlined.WbSunny else Icons.Outlined.NightsStay,
                    contentDescription = bodyLabel,
                    tint = if (match.body == PlannerBody.SUN) {
                        MaterialTheme.colorScheme.tertiary
                    } else {
                        MaterialTheme.colorScheme.primary
                    },
                    modifier = Modifier.size(20.dp),
                )
                Text(
                    text = PlannerFormatting.formatDateTime(match.timeMillis, timeFormat),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = bodyLabel,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.SemiBold,
                )
            }

            Text(
                text = String.format(
                    Locale.getDefault(),
                    "Az %.1f° · El %.1f° · %s",
                    match.azimuthDeg,
                    match.altitudeDeg,
                    PlannerFormatting.twilightLabel(match.twilightState),
                ),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = stringResource(
                        R.string.planner_match_error_format,
                        match.errorDeg,
                        match.windowDurationSeconds,
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (match.body == PlannerBody.MOON) {
                    Text(
                        text = stringResource(
                            R.string.planner_match_moon_format,
                            match.phaseName,
                            (match.illuminationFraction * 100.0).roundToInt(),
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }

            if (match.isBestMatch || match.isFullMoon || match.isGoldenHour) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (match.isBestMatch) {
                        BadgePill(
                            text = stringResource(R.string.planner_badge_best),
                            containerColor = MaterialTheme.colorScheme.primaryContainer,
                            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                    }
                    if (match.isFullMoon) {
                        BadgePill(
                            text = stringResource(R.string.planner_badge_full_moon),
                            containerColor = MaterialTheme.colorScheme.secondaryContainer,
                            contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                        )
                    }
                    if (match.isGoldenHour) {
                        BadgePill(
                            text = stringResource(R.string.planner_badge_golden),
                            containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                            contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun BadgePill(
    text: String,
    containerColor: androidx.compose.ui.graphics.Color,
    contentColor: androidx.compose.ui.graphics.Color,
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = containerColor,
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = contentColor,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
        )
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        fontWeight = FontWeight.SemiBold,
    )
}
