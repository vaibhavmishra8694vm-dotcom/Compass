package com.compass.app.ui.panchang

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.compass.app.R
import com.compass.app.data.AppSettings
import com.compass.app.utils.ChoghadiyaQuality
import com.compass.app.utils.ChoghadiyaSlot
import com.compass.app.utils.Formatters
import com.compass.app.utils.MuhuratSummary
import com.compass.app.utils.TimePeriod
import java.util.TimeZone

@Composable
internal fun PanchangMuhuratTab(
    muhurat: MuhuratSummary,
    nowMillis: Long,
    settings: AppSettings,
    timeZone: TimeZone,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val lang = settings.panchangNamesLanguage
    val timeFmt = settings.timeFormat

    val goodColor = MaterialTheme.colorScheme.tertiary
    val neutralColor = MaterialTheme.colorScheme.secondary
    val avoidColor = MaterialTheme.colorScheme.error

    fun qualityColor(quality: ChoghadiyaQuality): Color = when (quality) {
        ChoghadiyaQuality.GOOD -> goodColor
        ChoghadiyaQuality.NEUTRAL -> neutralColor
        ChoghadiyaQuality.AVOID -> avoidColor
    }

    fun fmtRange(period: TimePeriod?): String {
        if (period == null) return context.getString(R.string.panchang_not_available)
        return context.getString(
            R.string.panchang_time_range_format,
            Formatters.formatClockTimeInTimeZone(period.startMillis, timeFmt, timeZone),
            Formatters.formatClockTimeInTimeZone(period.endMillis, timeFmt, timeZone),
        )
    }

    val allSlots = muhurat.dayChoghadiyas + muhurat.nightChoghadiyas
    val currentSlot = allSlots.firstOrNull { it.contains(nowMillis) }
    val isRahuActive = muhurat.rahuKaal?.contains(nowMillis) == true

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .testTag("panchang_muhurat_list"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (muhurat.isPolarCondition) {
            item { PolarNoticeBanner() }
            return@LazyColumn
        }

        // Right Now Live Card
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(
                    containerColor = if (isRahuActive) {
                        MaterialTheme.colorScheme.errorContainer
                    } else {
                        MaterialTheme.colorScheme.primaryContainer
                    },
                ),
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    val onContainer = if (isRahuActive) {
                        MaterialTheme.colorScheme.onErrorContainer
                    } else {
                        MaterialTheme.colorScheme.onPrimaryContainer
                    }
                    Text(
                        text = stringResource(R.string.muhurat_right_now_title),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = onContainer,
                    )
                    if (currentSlot != null) {
                        val name = PanchangResourceNames.choghadiyaName(context, currentSlot.type, lang)
                        val quality = PanchangResourceNames.choghadiyaQualityLabel(context, currentSlot.type.quality)
                        val remainingMs = (currentSlot.endMillis - nowMillis).coerceAtLeast(0L)
                        Text(
                            text = stringResource(R.string.muhurat_current_choghadiya_format, name, quality),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = onContainer,
                        )
                        Text(
                            text = stringResource(
                                R.string.muhurat_time_left_format,
                                Formatters.formatDurationHoursMinutes(remainingMs),
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = onContainer,
                        )
                    }
                    Text(
                        text = stringResource(
                            if (isRahuActive) R.string.muhurat_rahu_active_now else R.string.muhurat_rahu_inactive_now,
                        ),
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = if (isRahuActive) FontWeight.Bold else FontWeight.Medium,
                        color = onContainer,
                    )
                }
            }
        }

        // Visual Day Timeline Bar
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = stringResource(R.string.muhurat_timeline_title),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    MuhuratTimelineBar(
                        muhurat = muhurat,
                        nowMillis = nowMillis,
                        goodColor = goodColor,
                        neutralColor = neutralColor,
                        avoidColor = avoidColor,
                        markerColor = MaterialTheme.colorScheme.onSurface,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = muhurat.sunriseMillis?.let { Formatters.formatClockTimeInTimeZone(it, timeFmt, timeZone) } ?: "",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            text = muhurat.sunsetMillis?.let { Formatters.formatClockTimeInTimeZone(it, timeFmt, timeZone) } ?: "",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }

        // Key Periods (Brahma, Abhijit, Rahu, Yamaganda, Gulika)
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = stringResource(R.string.muhurat_key_periods_title),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    PeriodRow(
                        title = stringResource(R.string.muhurat_brahma),
                        range = fmtRange(muhurat.brahmaMuhurta),
                        dotColor = goodColor,
                        isActive = muhurat.brahmaMuhurta?.contains(nowMillis) == true,
                    )
                    PeriodRow(
                        title = stringResource(R.string.muhurat_abhijit),
                        range = fmtRange(muhurat.abhijitMuhurat),
                        dotColor = if (muhurat.isAbhijitWednesdayCaution) neutralColor else goodColor,
                        isActive = muhurat.abhijitMuhurat?.contains(nowMillis) == true,
                        note = if (muhurat.isAbhijitWednesdayCaution) {
                            stringResource(R.string.muhurat_abhijit_wed_note)
                        } else {
                            null
                        },
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    PeriodRow(
                        title = stringResource(R.string.muhurat_rahu_kaal),
                        range = fmtRange(muhurat.rahuKaal),
                        dotColor = avoidColor,
                        isActive = isRahuActive,
                    )
                    PeriodRow(
                        title = stringResource(R.string.muhurat_yamaganda),
                        range = fmtRange(muhurat.yamaganda),
                        dotColor = avoidColor,
                        isActive = muhurat.yamaganda?.contains(nowMillis) == true,
                    )
                    PeriodRow(
                        title = stringResource(R.string.muhurat_gulika),
                        range = fmtRange(muhurat.gulikaKaal),
                        dotColor = avoidColor,
                        isActive = muhurat.gulikaKaal?.contains(nowMillis) == true,
                    )
                }
            }
        }

        // Day Choghadiya Table
        item {
            ChoghadiyaSectionCard(
                title = stringResource(R.string.muhurat_day_choghadiya_title),
                slots = muhurat.dayChoghadiyas,
                nowMillis = nowMillis,
                settings = settings,
                timeZone = timeZone,
                qualityColor = ::qualityColor,
            )
        }

        // Night Choghadiya Table
        item {
            ChoghadiyaSectionCard(
                title = stringResource(R.string.muhurat_night_choghadiya_title),
                slots = muhurat.nightChoghadiyas,
                nowMillis = nowMillis,
                settings = settings,
                timeZone = timeZone,
                qualityColor = ::qualityColor,
            )
            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

@Composable
private fun MuhuratTimelineBar(
    muhurat: MuhuratSummary,
    nowMillis: Long,
    goodColor: Color,
    neutralColor: Color,
    avoidColor: Color,
    markerColor: Color,
) {
    val sunrise = muhurat.sunriseMillis ?: return
    val sunset = muhurat.sunsetMillis ?: return
    val span = (sunset - sunrise).coerceAtLeast(1L).toFloat()

    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(32.dp),
    ) {
        val barTop = 6.dp.toPx()
        val barHeight = size.height - 12.dp.toPx()
        muhurat.dayChoghadiyas.forEach { slot ->
            val x1 = ((slot.startMillis - sunrise) / span).coerceIn(0f, 1f) * size.width
            val x2 = ((slot.endMillis - sunrise) / span).coerceIn(0f, 1f) * size.width
            val color = when (slot.type.quality) {
                ChoghadiyaQuality.GOOD -> goodColor.copy(alpha = 0.72f)
                ChoghadiyaQuality.NEUTRAL -> neutralColor.copy(alpha = 0.55f)
                ChoghadiyaQuality.AVOID -> avoidColor.copy(alpha = 0.65f)
            }
            drawRoundRect(
                color = color,
                topLeft = Offset(x1 + 1f, barTop),
                size = Size((x2 - x1 - 2f).coerceAtLeast(1f), barHeight),
                cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx()),
            )
        }

        muhurat.rahuKaal?.let { rahu ->
            val x1 = ((rahu.startMillis - sunrise) / span).coerceIn(0f, 1f) * size.width
            val x2 = ((rahu.endMillis - sunrise) / span).coerceIn(0f, 1f) * size.width
            drawRect(
                color = avoidColor,
                topLeft = Offset(x1, 0f),
                size = Size((x2 - x1).coerceAtLeast(2f), 4.dp.toPx()),
            )
        }

        muhurat.abhijitMuhurat?.let { abh ->
            val x1 = ((abh.startMillis - sunrise) / span).coerceIn(0f, 1f) * size.width
            val x2 = ((abh.endMillis - sunrise) / span).coerceIn(0f, 1f) * size.width
            drawRect(
                color = goodColor,
                topLeft = Offset(x1, size.height - 4.dp.toPx()),
                size = Size((x2 - x1).coerceAtLeast(2f), 4.dp.toPx()),
            )
        }

        if (nowMillis in sunrise..sunset) {
            val nx = ((nowMillis - sunrise) / span).coerceIn(0f, 1f) * size.width
            drawLine(
                color = markerColor,
                start = Offset(nx, 0f),
                end = Offset(nx, size.height),
                strokeWidth = 2.5.dp.toPx(),
            )
            drawCircle(
                color = markerColor,
                radius = 4.dp.toPx(),
                center = Offset(nx, barTop + barHeight / 2f),
            )
        }
    }
}

@Composable
private fun PeriodRow(
    title: String,
    range: String,
    dotColor: Color,
    isActive: Boolean,
    note: String? = null,
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = if (isActive) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent,
    ) {
        Column(modifier = Modifier.fillMaxWidth().padding(horizontal = if (isActive) 8.dp else 0.dp, vertical = 4.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Surface(
                    modifier = Modifier.size(10.dp),
                    shape = CircleShape,
                    color = dotColor,
                ) {}
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = if (isActive) FontWeight.Bold else FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = range,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = if (isActive) FontWeight.Bold else FontWeight.Normal,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
            if (note != null) {
                Text(
                    text = note,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 20.dp, top = 2.dp),
                )
            }
        }
    }
}

@Composable
private fun ChoghadiyaSectionCard(
    title: String,
    slots: List<ChoghadiyaSlot>,
    nowMillis: Long,
    settings: AppSettings,
    timeZone: TimeZone,
    qualityColor: (ChoghadiyaQuality) -> Color,
) {
    val context = LocalContext.current
    val lang = settings.panchangNamesLanguage
    val timeFmt = settings.timeFormat

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.primary,
            )
            slots.forEach { slot ->
                val isCurrent = slot.contains(nowMillis)
                val name = PanchangResourceNames.choghadiyaName(context, slot.type, lang)
                val quality = PanchangResourceNames.choghadiyaQualityLabel(context, slot.type.quality)
                val range = stringResource(
                    R.string.panchang_time_range_format,
                    Formatters.formatClockTimeInTimeZone(slot.startMillis, timeFmt, timeZone),
                    Formatters.formatClockTimeInTimeZone(slot.endMillis, timeFmt, timeZone),
                )
                PeriodRow(
                    title = "$name · $quality",
                    range = range,
                    dotColor = qualityColor(slot.type.quality),
                    isActive = isCurrent,
                )
            }
        }
    }
}
