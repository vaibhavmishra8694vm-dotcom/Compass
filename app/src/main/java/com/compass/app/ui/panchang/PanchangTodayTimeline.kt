package com.compass.app.ui.panchang

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import com.compass.app.R
import com.compass.app.data.TimeFormat
import com.compass.app.ui.common.LocalSecureFlagPolicy
import com.compass.app.utils.Formatters
import com.compass.app.utils.GroupedPanchangSpan
import com.compass.app.utils.HinduDaySpanGroup
import com.compass.app.utils.TithiSpecialFlag
import java.util.TimeZone

@Composable
internal fun TithiInfoDialog(
    onDismiss: () -> Unit,
) {
    val securePolicy = LocalSecureFlagPolicy.current
    AlertDialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(securePolicy = securePolicy),
        title = { Text(stringResource(R.string.panchang_tithi_info_title)) },
        text = {
            Text(
                text = stringResource(R.string.panchang_tithi_info_body),
                style = MaterialTheme.typography.bodyMedium,
            )
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(android.R.string.ok))
            }
        },
    )
}

@Composable
internal fun HinduDayTimelineBar(
    group: HinduDaySpanGroup,
    timeFormat: TimeFormat,
    timeZone: TimeZone,
    modifier: Modifier = Modifier,
) {
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val segmentColors = listOf(
        MaterialTheme.colorScheme.primary,
        MaterialTheme.colorScheme.tertiary,
        MaterialTheme.colorScheme.secondary,
    )
    val preSunriseTrackColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
    val trackBackground = MaterialTheme.colorScheme.surfaceContainerHighest
    val sunriseMarkerColor = if (isDark) Color(0xFFFFD54F) else Color(0xFFE65100)

    val sunriseClock = Formatters.formatClockTimeInTimeZone(group.windowStartMillis, timeFormat, timeZone)
    val nextSunriseClock = Formatters.formatClockTimeInTimeZone(group.windowEndMillis, timeFormat, timeZone)

    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(12.dp)
                .clip(RoundedCornerShape(6.dp)),
        ) {
            val width = size.width
            val height = size.height
            val corner = CornerRadius(height / 2f, height / 2f)

            drawRoundRect(color = trackBackground, cornerRadius = corner)

            val hasPre = group.beforeSunriseSpans.isNotEmpty()
            val sunriseX = if (hasPre) width * 0.14f else 0f
            val mainSpanWidth = (width - sunriseX).coerceAtLeast(1f)
            val totalWindow = (group.windowEndMillis - group.windowStartMillis).coerceAtLeast(1L).toFloat()

            if (hasPre && sunriseX > 1f) {
                drawRect(
                    color = preSunriseTrackColor,
                    topLeft = Offset(0f, 0f),
                    size = Size(sunriseX, height),
                )
            }

            group.hinduDaySpans.forEachIndexed { idx, item ->
                val clippedStart = item.span.startMillis.coerceIn(group.windowStartMillis, group.windowEndMillis)
                val clippedEnd = item.span.endMillis.coerceIn(group.windowStartMillis, group.windowEndMillis)
                if (clippedEnd > clippedStart) {
                    val leftFrac = (clippedStart - group.windowStartMillis).toFloat() / totalWindow
                    val rightFrac = (clippedEnd - group.windowStartMillis).toFloat() / totalWindow
                    val segLeft = sunriseX + leftFrac * mainSpanWidth
                    val segWidth = ((rightFrac - leftFrac) * mainSpanWidth).coerceAtLeast(2f)
                    val color = segmentColors[idx % segmentColors.size]
                    drawRect(
                        color = color,
                        topLeft = Offset(segLeft, 0f),
                        size = Size((segWidth - 1.5f).coerceAtLeast(1f), height),
                    )
                }
            }

            // Sunrise marker
            val markerX = sunriseX.coerceAtLeast(2f)
            drawLine(
                color = sunriseMarkerColor,
                start = Offset(markerX, 0f),
                end = Offset(markerX, height),
                strokeWidth = 3.dp.toPx(),
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = "${stringResource(R.string.panchang_sunrise)} $sunriseClock",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = "${stringResource(R.string.panchang_sunrise)} $nextSunriseClock",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
internal fun HinduDayLimbSection(
    title: String,
    group: HinduDaySpanGroup,
    referenceDayMillis: Long,
    timeFormat: TimeFormat,
    timeZone: TimeZone,
    testTagPrefix: String,
    showInfoButton: Boolean = false,
    onInfoClick: (() -> Unit)? = null,
    showTapHint: Boolean = false,
    titleProvider: (GroupedPanchangSpan) -> String,
    warningProvider: (GroupedPanchangSpan) -> String? = { null },
) {
    var beforeExpanded by remember { mutableStateOf(false) }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.primary,
                )
                if (showInfoButton && onInfoClick != null) {
                    IconButton(
                        onClick = onInfoClick,
                        modifier = Modifier
                            .size(36.dp)
                            .testTag("${testTagPrefix}_info_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Info,
                            contentDescription = stringResource(R.string.panchang_tithi_info_cd),
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }
            if (showTapHint) {
                Text(
                    text = stringResource(R.string.panchang_tap_full_date_hint),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        HinduDayTimelineBar(
            group = group,
            timeFormat = timeFormat,
            timeZone = timeZone,
        )

        if (group.beforeSunriseSpans.isNotEmpty()) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .clickable { beforeExpanded = !beforeExpanded }
                    .testTag("${testTagPrefix}_before_sunrise_toggle"),
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
            ) {
                Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = stringResource(R.string.panchang_before_sunrise_header, group.beforeSunriseSpans.size),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontWeight = FontWeight.Medium,
                        )
                        Icon(
                            imageVector = if (beforeExpanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                    if (beforeExpanded) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            group.beforeSunriseSpans.forEach { item ->
                                HinduDaySpanRow(
                                    item = item,
                                    primaryText = titleProvider(item),
                                    warningText = warningProvider(item),
                                    referenceDayMillis = referenceDayMillis,
                                    timeFormat = timeFormat,
                                    timeZone = timeZone,
                                    muted = true,
                                )
                            }
                        }
                    }
                }
            }
        }

        group.hinduDaySpans.forEach { item ->
            HinduDaySpanRow(
                item = item,
                primaryText = titleProvider(item),
                warningText = warningProvider(item),
                referenceDayMillis = referenceDayMillis,
                timeFormat = timeFormat,
                timeZone = timeZone,
                muted = false,
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun HinduDaySpanRow(
    item: GroupedPanchangSpan,
    primaryText: String,
    warningText: String?,
    referenceDayMillis: Long,
    timeFormat: TimeFormat,
    timeZone: TimeZone,
    muted: Boolean,
) {
    var showFullDate by remember { mutableStateOf(false) }

    val todayLabel = stringResource(R.string.panchang_relative_today)
    val tomorrowLabel = stringResource(R.string.panchang_relative_tomorrow)
    val yesterdayLabel = stringResource(R.string.panchang_relative_yesterday)

    val startText = if (showFullDate) {
        Formatters.formatDateInTimeZone(item.span.startMillis, "EEE, d MMM yyyy", timeZone) + " " +
            Formatters.formatClockTimeInTimeZone(item.span.startMillis, timeFormat, timeZone)
    } else {
        Formatters.formatRelativeDayClockTime(
            instantMillis = item.span.startMillis,
            referenceMillis = referenceDayMillis,
            timeFormat = timeFormat,
            timeZone = timeZone,
            todayLabel = todayLabel,
            tomorrowLabel = tomorrowLabel,
            yesterdayLabel = yesterdayLabel,
        )
    }

    val endText = if (showFullDate) {
        Formatters.formatDateInTimeZone(item.span.endMillis, "EEE, d MMM yyyy", timeZone) + " " +
            Formatters.formatClockTimeInTimeZone(item.span.endMillis, timeFormat, timeZone)
    } else {
        Formatters.formatRelativeDayClockTime(
            instantMillis = item.span.endMillis,
            referenceMillis = referenceDayMillis,
            timeFormat = timeFormat,
            timeZone = timeZone,
            todayLabel = todayLabel,
            tomorrowLabel = tomorrowLabel,
            yesterdayLabel = yesterdayLabel,
        )
    }

    val durationText = Formatters.formatDurationSpacedHoursMinutes(item.durationMillis)
    val titleColor = if (muted) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface
    val subColor = MaterialTheme.colorScheme.onSurfaceVariant

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .clickable { showFullDate = !showFullDate }
            .padding(vertical = 2.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = primaryText,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = if (muted) FontWeight.Normal else FontWeight.Medium,
                color = titleColor,
                modifier = Modifier.weight(1f),
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = durationText,
                style = MaterialTheme.typography.labelMedium,
                color = subColor,
            )
        }

        Text(
            text = "$startText – $endText",
            style = MaterialTheme.typography.bodySmall,
            color = subColor,
        )

        val hasBadges = item.endedBeforeSunrise || item.isUdaya || item.specialFlag != TithiSpecialFlag.NONE
        if (hasBadges) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                if (item.endedBeforeSunrise) {
                    SpanBadge(
                        text = stringResource(R.string.panchang_ended_before_sunrise),
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                        contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (item.isUdaya) {
                    SpanBadge(
                        text = stringResource(R.string.panchang_udaya_badge),
                        containerColor = MaterialTheme.colorScheme.secondaryContainer,
                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                    )
                }
                when (item.specialFlag) {
                    TithiSpecialFlag.KSHAYA -> SpanBadge(
                        text = stringResource(R.string.panchang_tithi_kshaya_badge),
                        containerColor = MaterialTheme.colorScheme.errorContainer,
                        contentColor = MaterialTheme.colorScheme.onErrorContainer,
                    )
                    TithiSpecialFlag.VRIDDHI -> SpanBadge(
                        text = stringResource(R.string.panchang_tithi_vriddhi_badge),
                        containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                        contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
                    )
                    TithiSpecialFlag.NONE -> Unit
                }
            }
        }

        if (warningText != null) {
            Text(
                text = warningText,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.error,
            )
        }
    }
}

@Composable
private fun SpanBadge(
    text: String,
    containerColor: Color,
    contentColor: Color,
) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = containerColor,
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = contentColor,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
        )
    }
}
