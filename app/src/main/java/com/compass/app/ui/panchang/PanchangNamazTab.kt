package com.compass.app.ui.panchang

import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.outlined.CloudSync
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.compass.app.R
import com.compass.app.data.AppSettings
import com.compass.app.utils.DailyPrayerTimes
import com.compass.app.utils.Formatters
import com.compass.app.utils.PrayerName
import java.util.TimeZone

@Composable
internal fun PanchangNamazTab(
    prayerTimes: DailyPrayerTimes,
    nowMillis: Long,
    settings: AppSettings,
    timeZone: TimeZone,
    onShiftDay: (Int) -> Unit,
    onOpenQibla: () -> Unit,
    onVerifyPrayerTimesOnline: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val timeFmt = settings.timeFormat
    var accumulatedDrag by remember { mutableFloatStateOf(0f) }

    fun fmtTime(ms: Long?): String = ms?.let {
        Formatters.formatClockTimeInTimeZone(it, timeFmt, timeZone)
    } ?: context.getString(R.string.panchang_not_available)

    val nextPrayer = prayerTimes.nextPrayerAfter(nowMillis)

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .testTag("panchang_namaz_list")
            .pointerInput(prayerTimes.localDay, prayerTimes.localMonth1Based, prayerTimes.localYear) {
                detectHorizontalDragGestures(
                    onDragStart = { accumulatedDrag = 0f },
                    onHorizontalDrag = { _, dragAmount -> accumulatedDrag += dragAmount },
                    onDragEnd = {
                        if (accumulatedDrag > 120f) {
                            onShiftDay(-1)
                        } else if (accumulatedDrag < -120f) {
                            onShiftDay(1)
                        }
                        accumulatedDrag = 0f
                    },
                )
            },
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (prayerTimes.isPolarCondition) {
            item { PolarNoticeBanner() }
        }

        // Hijri Header + Next Prayer Live Countdown + Qibla Shortcut
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        val h = prayerTimes.hijriDate
                        Text(
                            text = "${h.day} ${h.monthName} ${h.year} AH",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                        if (prayerTimes.isJumuah) {
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = MaterialTheme.colorScheme.tertiary,
                            ) {
                                Text(
                                    text = stringResource(R.string.namaz_jumuah_badge),
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onTertiary,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                )
                            }
                        }
                    }

                    if (nextPrayer != null) {
                        val (nextName, nextTimeMs) = nextPrayer
                        val remainingMs = (nextTimeMs - nowMillis).coerceAtLeast(0L)
                        val label = PanchangResourceNames.prayerLabel(context, nextName, prayerTimes.isJumuah)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Column {
                                Text(
                                    text = stringResource(R.string.namaz_next_prayer_format, label),
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                )
                                Text(
                                    text = "${fmtTime(nextTimeMs)} · " + stringResource(
                                        R.string.namaz_countdown_format,
                                        Formatters.formatElapsedTime(remainingMs),
                                    ),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                )
                            }
                            Button(
                                onClick = onOpenQibla,
                                modifier = Modifier.testTag("namaz_qibla_button"),
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Explore,
                                    contentDescription = stringResource(R.string.namaz_open_qibla),
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(text = stringResource(R.string.namaz_open_qibla))
                            }
                        }
                    } else {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End,
                        ) {
                            Button(
                                onClick = onOpenQibla,
                                modifier = Modifier.testTag("namaz_qibla_button"),
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Explore,
                                    contentDescription = stringResource(R.string.namaz_open_qibla),
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(text = stringResource(R.string.namaz_open_qibla))
                            }
                        }
                    }
                }
            }
        }

        // Ramadan Sehri / Iftar Card (shown automatically during Ramadan)
        if (prayerTimes.hijriDate.isRamadan && !prayerTimes.isPolarCondition) {
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.tertiaryContainer),
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = stringResource(R.string.namaz_ramadan_title),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onTertiaryContainer,
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Column {
                                Text(
                                    text = stringResource(R.string.namaz_sehri_ends),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onTertiaryContainer,
                                )
                                Text(
                                    text = fmtTime(prayerTimes.sehriEndMillis),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onTertiaryContainer,
                                )
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text(
                                    text = stringResource(R.string.namaz_iftar),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onTertiaryContainer,
                                )
                                Text(
                                    text = fmtTime(prayerTimes.iftarMillis),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onTertiaryContainer,
                                )
                            }
                        }
                    }
                }
            }
        }

        // 6 Prayer Cards
        val prayerRows = listOf(
            PrayerName.FAJR to prayerTimes.fajrMillis,
            PrayerName.SUNRISE to prayerTimes.sunriseMillis,
            PrayerName.DHUHR to prayerTimes.dhuhrMillis,
            PrayerName.ASR to prayerTimes.asrMillis,
            PrayerName.MAGHRIB to prayerTimes.maghribMillis,
            PrayerName.ISHA to prayerTimes.ishaMillis,
        )
        items(prayerRows.size) { idx ->
            val (prayerName, timeMs) = prayerRows[idx]
            val isNext = nextPrayer?.first == prayerName
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("prayer_card_${prayerName.name.lowercase()}"),
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(
                    containerColor = if (isNext) {
                        MaterialTheme.colorScheme.secondaryContainer
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerLow
                    },
                ),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = PanchangResourceNames.prayerLabel(context, prayerName, prayerTimes.isJumuah),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = if (isNext) FontWeight.Bold else FontWeight.Medium,
                        color = if (isNext) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = fmtTime(timeMs),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = if (isNext) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                    )
                }
            }
        }

        // Midnight & Last Third of Night
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = stringResource(R.string.namaz_night_times_title),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    KeyValueRow(
                        label = stringResource(R.string.namaz_midnight),
                        value = fmtTime(prayerTimes.midnightMillis),
                    )
                    KeyValueRow(
                        label = stringResource(R.string.namaz_last_third),
                        value = fmtTime(prayerTimes.lastThirdMillis),
                    )
                    if (onVerifyPrayerTimesOnline != null) {
                        Spacer(modifier = Modifier.height(4.dp))
                        OutlinedButton(
                            onClick = onVerifyPrayerTimesOnline,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("namaz_verify_online_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.CloudSync,
                                contentDescription = null,
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(text = stringResource(R.string.verify_online_button))
                        }
                    }
                }
            }
        }

        // Swipe hint + Tabular Hijri moon-sighting note
        item {
            Column(
                modifier = Modifier.padding(horizontal = 4.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = stringResource(R.string.namaz_swipe_hint),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = stringResource(R.string.panchang_hijri_note),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }
}
