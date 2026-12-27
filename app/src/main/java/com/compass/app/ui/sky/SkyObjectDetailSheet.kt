package com.compass.app.ui.sky

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.Timeline
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.ModalBottomSheetProperties
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.compass.app.R
import com.compass.app.data.TimeFormat
import com.compass.app.ui.common.LocalSecureFlagPolicy
import com.compass.app.utils.DirectionUtils
import com.compass.app.utils.SkyAstronomyMath
import com.compass.app.utils.SkyProjectionAndEvents
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

internal fun formatSkyLocalTime(timeMillis: Long?, timeFormat: TimeFormat): String {
    if (timeMillis == null) return "—"
    val pattern = if (timeFormat == TimeFormat.HOUR_24) "HH:mm" else "h:mm a"
    return SimpleDateFormat(pattern, Locale.getDefault()).format(Date(timeMillis))
}

internal fun formatSkyLocalDateTime(timeMillis: Long, timeFormat: TimeFormat): String {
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
    onAlignToTarget: () -> Unit,
) {
    val hor = remember(target, snapshot) {
        SkyAstronomyMath.equatorialToHorizontal(
            target.raHoursDate, target.decDegDate, snapshot.latDeg, snapshot.lstDeg, true,
        )
    }
    val rts = remember(target, snapshot) {
        val horizonAlt = if (target.kind == SkyProjectionAndEvents.SkyTargetKind.MOON) 0.125 else -0.5667
        SkyAstronomyMath.computeRiseTransitSet(
            target.raHoursDate, target.decDegDate, snapshot.latDeg, snapshot.lonDeg, snapshot.timeMillis, horizonAltDeg = horizonAlt,
        )
    }
    val isVisibleNow = hor.altitudeDeg >= 0.0
    val cardinal = DirectionUtils.getCardinalDirection(hor.azimuthDeg.toFloat())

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
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = target.englishName,
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                    )
                    if (!target.indianName.isNullOrBlank()) {
                        Text(
                            text = target.indianName,
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                    Text(
                        text = target.subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                IconButton(
                    onClick = onToggleFavorite,
                    modifier = Modifier.testTag("sky_detail_favorite_button"),
                ) {
                    Icon(
                        imageVector = if (isFavorite) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder,
                        contentDescription = stringResource(R.string.sky_favorite_toggle),
                        tint = if (isFavorite) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                AssistChip(
                    onClick = {},
                    label = {
                        Text(
                            if (isVisibleNow) stringResource(R.string.sky_visible_now)
                            else stringResource(R.string.sky_below_horizon),
                        )
                    },
                )
                target.spectralOrType?.let {
                    AssistChip(onClick = {}, label = { Text(it) })
                }
                target.constellationAbbr?.let {
                    AssistChip(onClick = {}, label = { Text(stringResource(R.string.sky_constellation_chip_format, it)) })
                }
                target.magnitude?.let {
                    AssistChip(onClick = {}, label = { Text(stringResource(R.string.sky_mag_detail_format, it)) })
                }
            }

            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    SkyDetailLine(
                        stringResource(R.string.sky_detail_alt_az),
                        stringResource(R.string.sky_detail_alt_az_value, hor.altitudeDeg, hor.azimuthDeg, cardinal),
                    )
                    SkyDetailLine(
                        stringResource(R.string.sky_detail_ra_dec),
                        "${SkyAstronomyMath.formatRa(target.raHoursDate)}  ·  ${SkyAstronomyMath.formatDec(target.decDegDate)}",
                    )
                    target.distanceText?.let { SkyDetailLine(stringResource(R.string.sky_detail_distance), it) }
                    target.phaseText?.let { SkyDetailLine(stringResource(R.string.sky_detail_phase), it) }
                    val rtsText = when (rts.status) {
                        SkyAstronomyMath.RiseSetStatus.CIRCUMPOLAR ->
                            stringResource(
                                R.string.sky_rts_circumpolar,
                                formatSkyLocalTime(rts.transitTimeMillis, timeFormat),
                                rts.transitAltitudeDeg,
                            )
                        SkyAstronomyMath.RiseSetStatus.NEVER_RISES ->
                            stringResource(R.string.sky_rts_never_rises)
                        SkyAstronomyMath.RiseSetStatus.NORMAL ->
                            stringResource(
                                R.string.sky_rts_normal,
                                formatSkyLocalTime(rts.riseTimeMillis, timeFormat),
                                formatSkyLocalTime(rts.transitTimeMillis, timeFormat),
                                formatSkyLocalTime(rts.setTimeMillis, timeFormat),
                            )
                    }
                    SkyDetailLine(stringResource(R.string.sky_detail_rise_set), rtsText)
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Button(
                    onClick = onFindIt,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("sky_detail_find_button"),
                ) {
                    Icon(Icons.Rounded.Explore, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.sky_action_find_it))
                }
                FilledTonalButton(
                    onClick = onTogglePath,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("sky_detail_path_button"),
                ) {
                    Icon(Icons.Rounded.Timeline, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(
                        if (isShowingPath) stringResource(R.string.sky_action_hide_path)
                        else stringResource(R.string.sky_action_show_path),
                    )
                }
            }

            if (canAlign && isVisibleNow) {
                OutlinedButton(
                    onClick = onAlignToTarget,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("sky_detail_align_button"),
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
internal fun SkyDetailLine(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.width(12.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.Medium,
        )
    }
}
