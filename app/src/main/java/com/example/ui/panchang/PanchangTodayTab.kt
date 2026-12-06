package com.example.ui.panchang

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
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.AppSettings
import com.example.utils.DailyPanchang
import com.example.utils.Formatters
import com.example.utils.Paksha
import com.example.utils.PanchangEngine
import com.example.utils.PanchangSpan
import java.util.TimeZone
import kotlin.math.roundToInt

@Composable
internal fun PanchangTodayTab(
    panchang: DailyPanchang,
    settings: AppSettings,
    timeZone: TimeZone,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val lang = settings.panchangNamesLanguage
    val timeFmt = settings.timeFormat

    fun fmtTime(ms: Long?): String = ms?.let {
        Formatters.formatClockTimeInTimeZone(it, timeFmt, timeZone)
    } ?: context.getString(R.string.panchang_not_available)

    fun fmtSpanRange(span: PanchangSpan): String = context.getString(
        R.string.panchang_time_range_format,
        Formatters.formatDateInTimeZone(span.startMillis, "d MMM", timeZone) + " " + fmtTime(span.startMillis),
        Formatters.formatDateInTimeZone(span.endMillis, "d MMM", timeZone) + " " + fmtTime(span.endMillis),
    )

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .testTag("panchang_today_list"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (panchang.isPolarCondition) {
            item { PolarNoticeBanner() }
        }

        // Hindu Calendar Header Card
        item {
            val h = panchang.hinduDate
            val rawMonth = PanchangResourceNames.hinduMonthName(context, h.monthIndex, lang)
            val monthLabel = if (h.isAdhika) stringResource(R.string.panchang_adhika_prefix, rawMonth) else rawMonth
            val pakshaLabel = PanchangResourceNames.pakshaName(context, h.paksha, lang)
            val varaLabel = PanchangResourceNames.varaName(context, panchang.weekdaySunday1, lang)
            val civilDate = Formatters.formatDateInTimeZone(
                panchang.localMidnightMillis + 43_200_000L,
                "EEEE, d MMMM yyyy",
                timeZone,
            )

            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = civilDate,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                    Text(
                        text = "$varaLabel · $monthLabel, $pakshaLabel",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text(
                            text = stringResource(R.string.panchang_vikram_samvat_format, h.vikramSamvat),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                        Text(
                            text = "·",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                        Text(
                            text = stringResource(R.string.panchang_shaka_year_format, h.shakaYear),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                    }
                }
            }
        }

        // Core Five Limbs: Tithi, Nakshatra, Yoga, Karana
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    PanchangLimbHeader(title = stringResource(R.string.panchang_tithi_label))
                    panchang.dayTithis.forEach { span ->
                        val isUdaya = span.index == panchang.udayaTithi.index
                        val paksha = if (span.index <= 15) Paksha.SHUKLA else Paksha.KRISHNA
                        val name = PanchangResourceNames.tithiName(context, span.index, lang)
                        val pakshaStr = PanchangResourceNames.pakshaName(context, paksha, lang)
                        PanchangSpanRow(
                            primaryText = "$pakshaStr · $name",
                            secondaryText = fmtSpanRange(span),
                            badgeText = if (isUdaya) stringResource(R.string.panchang_udaya_badge) else null,
                        )
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    PanchangLimbHeader(title = stringResource(R.string.panchang_nakshatra_label))
                    panchang.dayNakshatras.forEach { span ->
                        val isUdaya = span.index == panchang.udayaNakshatra.index
                        val name = PanchangResourceNames.nakshatraName(context, span.index, lang)
                        val padaText = if (isUdaya) {
                            " · " + stringResource(R.string.panchang_pada_format, panchang.udayaNakshatra.extraIndex)
                        } else {
                            ""
                        }
                        PanchangSpanRow(
                            primaryText = "$name$padaText",
                            secondaryText = fmtSpanRange(span),
                            badgeText = if (isUdaya) stringResource(R.string.panchang_udaya_badge) else null,
                        )
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    PanchangLimbHeader(title = stringResource(R.string.panchang_yoga_label))
                    panchang.dayYogas.forEach { span ->
                        val isUdaya = span.index == panchang.udayaYoga.index
                        val name = PanchangResourceNames.yogaName(context, span.index, lang)
                        PanchangSpanRow(
                            primaryText = name,
                            secondaryText = fmtSpanRange(span),
                            badgeText = if (isUdaya) stringResource(R.string.panchang_udaya_badge) else null,
                        )
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    PanchangLimbHeader(title = stringResource(R.string.panchang_karana_label))
                    listOf(panchang.sunriseKarana, panchang.nextKarana).forEachIndexed { idx, span ->
                        val name = PanchangResourceNames.karanaName(context, span.extraIndex, lang)
                        val isVishti = span.extraIndex == PanchangEngine.KARANA_VISHTI_INDEX
                        PanchangSpanRow(
                            primaryText = name,
                            secondaryText = fmtSpanRange(span),
                            badgeText = if (idx == 0) stringResource(R.string.panchang_udaya_badge) else null,
                            warningText = if (isVishti) stringResource(R.string.panchang_bhadra_warning) else null,
                        )
                    }
                }
            }
        }

        // Rashi & Next Sankranti
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    PanchangLimbHeader(title = stringResource(R.string.panchang_rashi_section_title))
                    KeyValueRow(
                        label = stringResource(R.string.panchang_moon_rashi_label),
                        value = PanchangResourceNames.rashiName(context, panchang.moonRashiIndex, lang),
                    )
                    KeyValueRow(
                        label = stringResource(R.string.panchang_sun_rashi_label),
                        value = PanchangResourceNames.rashiName(context, panchang.sunRashiIndex, lang),
                    )
                    val sankrantiRashi = PanchangResourceNames.rashiName(context, panchang.nextSankranti.rashiIndex, lang)
                    val sankrantiDate = Formatters.formatDateInTimeZone(panchang.nextSankranti.timeMillis, "d MMM yyyy", timeZone)
                    val sankrantiTime = fmtTime(panchang.nextSankranti.timeMillis)
                    KeyValueRow(
                        label = stringResource(R.string.panchang_next_sankranti_label),
                        value = "$sankrantiRashi · $sankrantiDate, $sankrantiTime",
                    )
                }
            }
        }

        // Sun & Moon Timings
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    PanchangLimbHeader(title = stringResource(R.string.panchang_sun_moon_section_title))
                    KeyValueRow(stringResource(R.string.panchang_sunrise), fmtTime(panchang.sunriseMillis))
                    KeyValueRow(stringResource(R.string.panchang_sunset), fmtTime(panchang.sunsetMillis))
                    KeyValueRow(stringResource(R.string.panchang_moonrise), fmtTime(panchang.moonriseMillis))
                    KeyValueRow(stringResource(R.string.panchang_moonset), fmtTime(panchang.moonsetMillis))
                    KeyValueRow(
                        label = stringResource(R.string.panchang_day_length),
                        value = panchang.dayLengthMillis?.let { Formatters.formatDurationHoursMinutes(it) }
                            ?: stringResource(R.string.panchang_not_available),
                    )
                    KeyValueRow(
                        label = stringResource(R.string.panchang_moon_phase),
                        value = stringResource(
                            R.string.panchang_moon_illum_format,
                            panchang.moonPhaseName,
                            (panchang.moonIllumination * 100.0).roundToInt(),
                        ),
                    )
                }
            }
        }

        // Disclaimer
        item {
            Text(
                text = stringResource(R.string.panchang_disclaimer),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp),
            )
            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

@Composable
internal fun PolarNoticeBanner(modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.errorContainer,
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(
                imageVector = Icons.Filled.Warning,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onErrorContainer,
            )
            Text(
                text = stringResource(R.string.panchang_polar_notice),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onErrorContainer,
            )
        }
    }
}

@Composable
private fun PanchangLimbHeader(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.labelLarge,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.primary,
    )
}

@Composable
private fun PanchangSpanRow(
    primaryText: String,
    secondaryText: String,
    badgeText: String? = null,
    warningText: String? = null,
) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = primaryText,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f),
            )
            if (badgeText != null) {
                Spacer(modifier = Modifier.width(8.dp))
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer,
                ) {
                    Text(
                        text = badgeText,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                    )
                }
            }
        }
        Text(
            text = secondaryText,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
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
internal fun KeyValueRow(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(modifier = Modifier.width(12.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}
