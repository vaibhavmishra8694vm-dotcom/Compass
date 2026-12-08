package com.compass.app.ui.panchang

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.compass.app.R
import com.compass.app.data.AppSettings
import com.compass.app.utils.CalendarDayBadgeSummary
import java.text.DateFormatSymbols
import java.util.Calendar
import java.util.Locale
import kotlin.math.abs

@Composable
internal fun PanchangCalendarTab(
    calendarYear: Int,
    calendarMonth1Based: Int,
    selectedYear: Int,
    selectedMonth1Based: Int,
    selectedDay: Int,
    summaries: List<CalendarDayBadgeSummary>,
    isComputing: Boolean,
    settings: AppSettings,
    onPrevMonth: () -> Unit,
    onNextMonth: () -> Unit,
    onSelectDay: (Int, Int, Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val lang = settings.panchangNamesLanguage
    val monthTitle = remember(calendarYear, calendarMonth1Based) {
        val monthName = DateFormatSymbols(Locale.getDefault()).months.getOrElse(calendarMonth1Based - 1) { "" }
        "$monthName $calendarYear"
    }
    val firstDayOffset = remember(calendarYear, calendarMonth1Based) {
        val cal = Calendar.getInstance().apply {
            clear()
            set(calendarYear, calendarMonth1Based - 1, 1, 12, 0, 0)
        }
        (cal.get(Calendar.DAY_OF_WEEK) - Calendar.SUNDAY).coerceIn(0, 6)
    }
    val weekdayHeaders = remember { listOf("S", "M", "T", "W", "T", "F", "S") }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .testTag("panchang_calendar_list"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // Month Switcher Header
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                IconButton(
                    onClick = onPrevMonth,
                    modifier = Modifier.testTag("calendar_prev_month"),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                        contentDescription = stringResource(R.string.calendar_prev_month_cd),
                    )
                }
                Text(
                    text = monthTitle,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )
                IconButton(
                    onClick = onNextMonth,
                    modifier = Modifier.testTag("calendar_next_month"),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                        contentDescription = stringResource(R.string.calendar_next_month_cd),
                    )
                }
            }
        }

        // Weekday row
        item {
            Row(modifier = Modifier.fillMaxWidth()) {
                weekdayHeaders.forEach { d ->
                    Text(
                        text = d,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }

        if (isComputing && summaries.isEmpty()) {
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(220.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    CircularProgressIndicator()
                }
            }
        } else {
            val totalCells = firstDayOffset + summaries.size
            val rowCount = (totalCells + 6) / 7
            items(rowCount) { rowIdx ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    for (col in 0 until 7) {
                        val cellIndex = rowIdx * 7 + col
                        val dayIdx = cellIndex - firstDayOffset
                        val item = summaries.getOrNull(dayIdx)
                        if (item == null) {
                            Spacer(modifier = Modifier.weight(1f))
                        } else {
                            val isSelected = item.year == selectedYear &&
                                item.month1Based == selectedMonth1Based &&
                                item.day == selectedDay
                            CalendarDayCell(
                                summary = item,
                                tithiShort = PanchangResourceNames.tithiName(context, item.udayaTithiNumber, lang),
                                nakshatraShort = PanchangResourceNames.nakshatraName(context, item.udayaNakshatraIndex, lang),
                                isSelected = isSelected,
                                onClick = { onSelectDay(item.year, item.month1Based, item.day) },
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }
            }
        }

        // Special days list for the month
        val specialDays = summaries.filter {
            it.isEkadashi || it.isPurnima || it.isAmavasya || it.isPradosh || it.isChaturthi || it.isAshtami || it.isSankranti
        }
        if (specialDays.isNotEmpty()) {
            item {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = stringResource(R.string.calendar_tap_day_hint),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.SemiBold,
                        )
                        specialDays.forEach { d ->
                            val badges = buildList {
                                if (d.isPurnima) add(stringResource(R.string.calendar_badge_purnima))
                                if (d.isAmavasya) add(stringResource(R.string.calendar_badge_amavasya))
                                if (d.isEkadashi) add(stringResource(R.string.calendar_badge_ekadashi))
                                if (d.isPradosh) add(stringResource(R.string.calendar_badge_pradosh))
                                if (d.isChaturthi) add(stringResource(R.string.calendar_badge_chaturthi))
                                if (d.isAshtami) add(stringResource(R.string.calendar_badge_ashtami))
                                if (d.isSankranti) add(stringResource(R.string.calendar_badge_sankranti))
                            }.joinToString(" · ")
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable { onSelectDay(d.year, d.month1Based, d.day) }
                                    .padding(vertical = 4.dp, horizontal = 4.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    text = "${d.day} ${monthTitle.substringBefore(' ')}",
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.SemiBold,
                                )
                                Text(
                                    text = badges,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                            }
                        }
                    }
                }
            }
        }

        // Regional traditions note
        item {
            Text(
                text = stringResource(R.string.panchang_calendar_note),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp),
            )
            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

@Composable
private fun CalendarDayCell(
    summary: CalendarDayBadgeSummary,
    tithiShort: String,
    nakshatraShort: String,
    isSelected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val hasMajor = summary.isPurnima || summary.isAmavasya || summary.isEkadashi || summary.isSankranti
    val bgColor = when {
        isSelected -> MaterialTheme.colorScheme.primaryContainer
        hasMajor -> MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f)
        else -> MaterialTheme.colorScheme.surfaceContainerLow
    }
    val borderColor = if (isSelected) MaterialTheme.colorScheme.primary else Color.Transparent

    Column(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .border(if (isSelected) 1.5.dp else 0.dp, borderColor, RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 4.dp, horizontal = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(8.dp),
            color = bgColor,
        ) {
            Column(
                modifier = Modifier.padding(vertical = 5.dp, horizontal = 2.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    Text(
                        text = summary.day.toString(),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    MiniMoonPhaseIcon(
                        phaseFraction = summary.moonPhaseFraction,
                        litColor = MaterialTheme.colorScheme.primary,
                        darkColor = MaterialTheme.colorScheme.outlineVariant,
                    )
                }
                Text(
                    text = tithiShort,
                    fontSize = 8.sp,
                    lineHeight = 9.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = nakshatraShort,
                    fontSize = 7.sp,
                    lineHeight = 8.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
                )
                val marker = when {
                    summary.isPurnima -> "P"
                    summary.isAmavasya -> "A"
                    summary.isEkadashi -> "E"
                    summary.isSankranti -> "S"
                    summary.isPradosh -> "Pr"
                    summary.isChaturthi -> "4"
                    summary.isAshtami -> "8"
                    else -> ""
                }
                if (marker.isNotEmpty()) {
                    Text(
                        text = marker,
                        fontSize = 8.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                    )
                } else {
                    Spacer(modifier = Modifier.height(10.dp))
                }
            }
        }
    }
}

@Composable
private fun MiniMoonPhaseIcon(
    phaseFraction: Double,
    litColor: Color,
    darkColor: Color,
) {
    Canvas(modifier = Modifier.size(9.dp)) {
        val r = size.minDimension / 2f
        val center = Offset(size.width / 2f, size.height / 2f)
        // Illumination fraction (0 at new moon, 1 at full moon)
        val fullness = (1.0 - abs(phaseFraction - 0.5) * 2.0).toFloat().coerceIn(0f, 1f)
        drawCircle(color = darkColor, radius = r, center = center)
        if (fullness > 0.08f) {
            drawCircle(
                color = litColor.copy(alpha = (0.35f + 0.65f * fullness).coerceIn(0f, 1f)),
                radius = r * (0.4f + 0.6f * fullness),
                center = center,
            )
        }
    }
}
