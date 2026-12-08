package com.compass.app.ui.sky

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Cake
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.NightsStay
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.compass.app.R
import com.compass.app.data.AppSettings
import com.compass.app.data.TimeFormat
import com.compass.app.utils.DirectionUtils
import com.compass.app.utils.SkyAstronomyMath
import com.compass.app.utils.SkyProjectionAndEvents
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs

@Composable
internal fun SkyMapTopHud(
    settings: AppSettings,
    activeAzDeg: Double,
    activeAltDeg: Double,
    simulatedTimeMillis: Long,
    timeOffsetMs: Long,
    isTimelapsePlaying: Boolean,
    hasRealLocation: Boolean,
    skyAlignOffsetDeg: Double,
    poleFinderMode: PoleFinderMode,
    findTarget: SkyProjectionAndEvents.SkyTarget?,
    findTargetInfo: Triple<SkyAstronomyMath.HorizontalCoords, Double, Pair<Double, Double>>?,
    arUnavailableMessage: String?,
    hudContainerColor: Color,
    hudContentColor: Color,
    hudAccentColor: Color,
    onNavigateBack: () -> Unit,
    onOpenSearch: () -> Unit,
    onOpenTime: () -> Unit,
    onOpenTonight: () -> Unit,
    onOpenLayers: () -> Unit,
    onClearFindTarget: () -> Unit,
    onOpenManualLocation: () -> Unit,
    onResetAlignOffset: () -> Unit,
    onResetTimeToNow: () -> Unit,
    onClearPoleFinder: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val isRed = settings.skyNightVisionRed

    Column(
        modifier = modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Surface(
            color = hudContainerColor,
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(
                    onClick = onNavigateBack,
                    modifier = Modifier.testTag("sky_back_button"),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = stringResource(R.string.back),
                        tint = hudContentColor,
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.sky_map_title),
                        color = hudContentColor,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    val dir = DirectionUtils.getCardinalDirection(activeAzDeg.toFloat())
                    val timePattern = if (settings.timeFormat == TimeFormat.HOUR_24) "d MMM HH:mm" else "d MMM h:mm a"
                    val timeStr = SimpleDateFormat(timePattern, Locale.getDefault()).format(Date(simulatedTimeMillis))
                    Text(
                        text = stringResource(R.string.sky_hud_status_format, dir, activeAzDeg, activeAltDeg, timeStr),
                        color = hudContentColor.copy(alpha = 0.78f),
                        style = MaterialTheme.typography.labelSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                IconButton(
                    onClick = onOpenSearch,
                    modifier = Modifier.testTag("sky_search_button"),
                ) {
                    Icon(Icons.Rounded.Search, contentDescription = stringResource(R.string.sky_search_title), tint = hudContentColor)
                }
                IconButton(
                    onClick = onOpenTime,
                    modifier = Modifier.testTag("sky_time_button"),
                ) {
                    Icon(
                        Icons.Rounded.Schedule,
                        contentDescription = stringResource(R.string.sky_time_travel_title),
                        tint = if (abs(timeOffsetMs) > 60_000L || isTimelapsePlaying) hudAccentColor else hudContentColor,
                    )
                }
                IconButton(
                    onClick = onOpenTonight,
                    modifier = Modifier.testTag("sky_tonight_button"),
                ) {
                    Icon(Icons.Rounded.NightsStay, contentDescription = stringResource(R.string.sky_tab_tonight), tint = hudContentColor)
                }
                IconButton(
                    onClick = onOpenLayers,
                    modifier = Modifier.testTag("sky_settings_button"),
                ) {
                    Icon(Icons.Rounded.Layers, contentDescription = stringResource(R.string.sky_layers_title), tint = hudContentColor)
                }
            }
        }

        findTarget?.let { target ->
            val info = findTargetInfo
            val sep = info?.second ?: 99.0
            val dAz = info?.third?.first ?: 0.0
            val dAlt = info?.third?.second ?: 0.0
            val isLocked = sep <= 2.0
            val instruction = if (isLocked) {
                stringResource(R.string.sky_facing_target, target.englishName)
            } else {
                val turnDir = stringResource(if (dAz >= 0.0) R.string.sky_dir_right else R.string.sky_dir_left)
                val pitchDir = stringResource(if (dAlt >= 0.0) R.string.sky_dir_up else R.string.sky_dir_down)
                stringResource(
                    R.string.sky_find_instruction_format,
                    target.englishName,
                    abs(dAz),
                    turnDir,
                    abs(dAlt),
                    pitchDir,
                )
            }
            Surface(
                color = if (isLocked && !isRed) Color(0xDD14532D) else hudContainerColor,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("sky_find_banner"),
            ) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = instruction,
                        color = hudContentColor,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.weight(1f),
                    )
                    IconButton(onClick = onClearFindTarget, modifier = Modifier.size(28.dp)) {
                        Icon(
                            Icons.Rounded.Close,
                            contentDescription = stringResource(R.string.sky_clear_find),
                            tint = hudContentColor,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }
        }

        if (abs(skyAlignOffsetDeg) > 0.1 || abs(timeOffsetMs) > 60_000L || !hasRealLocation || poleFinderMode != PoleFinderMode.NONE) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                if (!hasRealLocation) {
                    HudMiniPill(
                        label = stringResource(R.string.sky_set_location_chip),
                        containerColor = hudContainerColor,
                        contentColor = hudAccentColor,
                        onClick = onOpenManualLocation,
                    )
                }
                if (abs(skyAlignOffsetDeg) > 0.1) {
                    HudMiniPill(
                        label = stringResource(R.string.sky_aligned_reset_format, skyAlignOffsetDeg),
                        containerColor = hudContainerColor,
                        contentColor = hudAccentColor,
                        onClick = onResetAlignOffset,
                    )
                }
                if (abs(timeOffsetMs) > 60_000L || isTimelapsePlaying) {
                    HudMiniPill(
                        label = if (isTimelapsePlaying) {
                            stringResource(R.string.sky_timelapse_now_format, settings.skyTimelapseSpeed.label)
                        } else {
                            stringResource(R.string.sky_time_travel_now)
                        },
                        containerColor = hudContainerColor,
                        contentColor = hudAccentColor,
                        onClick = onResetTimeToNow,
                    )
                }
                if (poleFinderMode != PoleFinderMode.NONE) {
                    HudMiniPill(
                        label = stringResource(
                            if (poleFinderMode == PoleFinderMode.POLARIS_NORTH) {
                                R.string.sky_polaris_guide_hide
                            } else {
                                R.string.sky_crux_guide_hide
                            },
                        ),
                        containerColor = hudContainerColor,
                        contentColor = hudAccentColor,
                        onClick = onClearPoleFinder,
                    )
                }
            }
        }

        arUnavailableMessage?.let { msg ->
            Surface(color = hudContainerColor, shape = RoundedCornerShape(10.dp)) {
                Text(
                    text = msg,
                    color = hudContentColor,
                    style = MaterialTheme.typography.labelSmall,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                )
            }
        }
    }
}

@Composable
internal fun SkyMapBottomDock(
    viewMode: SkyViewMode,
    sensorMode: Boolean,
    isArEnabled: Boolean,
    isRed: Boolean,
    poleFinderMode: PoleFinderMode,
    hasManualLocation: Boolean,
    hudContainerColor: Color,
    hudContentColor: Color,
    hudAccentColor: Color,
    onToggleViewMode: () -> Unit,
    onToggleSensorMode: () -> Unit,
    onToggleAr: () -> Unit,
    onToggleRedMode: () -> Unit,
    onOpenHelpers: () -> Unit,
    onOpenLocation: () -> Unit,
    onOpenBirthdaySky: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Surface(
            color = hudContainerColor,
            shape = RoundedCornerShape(18.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                HudToggleChip(
                    icon = if (viewMode == SkyViewMode.DOME) Icons.Rounded.Public else Icons.Rounded.Explore,
                    label = if (viewMode == SkyViewMode.DOME) stringResource(R.string.sky_mode_dome) else stringResource(R.string.sky_mode_look),
                    active = true,
                    accent = hudAccentColor,
                    contentColor = hudContentColor,
                    testTag = "sky_view_mode_toggle",
                    onClick = onToggleViewMode,
                )
                HudToggleChip(
                    icon = if (sensorMode) Icons.Rounded.MyLocation else Icons.Rounded.TouchApp,
                    label = if (sensorMode) stringResource(R.string.sky_mode_sensor) else stringResource(R.string.sky_mode_manual),
                    active = sensorMode,
                    accent = hudAccentColor,
                    contentColor = hudContentColor,
                    testTag = "sky_sensor_mode_toggle",
                    onClick = onToggleSensorMode,
                )
                HudToggleChip(
                    icon = Icons.Rounded.CameraAlt,
                    label = stringResource(R.string.sky_mode_ar),
                    active = isArEnabled,
                    accent = hudAccentColor,
                    contentColor = hudContentColor,
                    testTag = "sky_ar_toggle",
                    onClick = onToggleAr,
                )
                HudToggleChip(
                    icon = Icons.Rounded.Visibility,
                    label = stringResource(R.string.sky_mode_red),
                    active = isRed,
                    accent = hudAccentColor,
                    contentColor = hudContentColor,
                    testTag = "sky_red_mode_toggle",
                    onClick = onToggleRedMode,
                )
                HudToggleChip(
                    icon = Icons.Rounded.AutoAwesome,
                    label = stringResource(R.string.sky_helpers_button),
                    active = poleFinderMode != PoleFinderMode.NONE,
                    accent = hudAccentColor,
                    contentColor = hudContentColor,
                    testTag = "sky_helpers_button",
                    onClick = onOpenHelpers,
                )
                HudToggleChip(
                    icon = Icons.Rounded.LocationOn,
                    label = stringResource(R.string.sky_location_button),
                    active = hasManualLocation,
                    accent = hudAccentColor,
                    contentColor = hudContentColor,
                    testTag = "sky_location_button",
                    onClick = onOpenLocation,
                )
                HudToggleChip(
                    icon = Icons.Rounded.Cake,
                    label = stringResource(R.string.quick_action_birthday_sky),
                    active = false,
                    accent = hudAccentColor,
                    contentColor = hudContentColor,
                    testTag = "sky_birthday_sky_button",
                    onClick = onOpenBirthdaySky,
                )
            }
        }

        Text(
            text = stringResource(R.string.sky_accuracy_note),
            color = hudContentColor.copy(alpha = 0.65f),
            fontSize = 10.sp,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp),
        )
    }
}

@Composable
private fun HudMiniPill(
    label: String,
    containerColor: Color,
    contentColor: Color,
    onClick: () -> Unit,
) {
    Surface(
        color = containerColor,
        shape = RoundedCornerShape(20.dp),
        modifier = Modifier.clickable(onClick = onClick),
    ) {
        Text(
            text = label,
            color = contentColor,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
        )
    }
}

@Composable
private fun HudToggleChip(
    icon: ImageVector,
    label: String,
    active: Boolean,
    accent: Color,
    contentColor: Color,
    testTag: String,
    onClick: () -> Unit,
) {
    Surface(
        color = if (active) accent.copy(alpha = 0.22f) else Color.Transparent,
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier
            .testTag(testTag)
            .clickable(onClick = onClick),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = if (active) accent else contentColor.copy(alpha = 0.78f),
                modifier = Modifier.size(18.dp),
            )
            Text(
                text = label,
                color = if (active) accent else contentColor.copy(alpha = 0.85f),
                style = MaterialTheme.typography.labelMedium,
                fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
            )
        }
    }
}
