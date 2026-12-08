package com.compass.app.ui.birthday

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.NightsStay
import androidx.compose.material.icons.rounded.Public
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.compass.app.R
import com.compass.app.data.TimeFormat
import com.compass.app.utils.AyanamsaSystem
import com.compass.app.utils.BirthdayBirthSummary
import com.compass.app.utils.BirthdayDaySummary
import com.compass.app.utils.BirthdaySkyEngine
import com.compass.app.utils.Paksha
import com.compass.app.utils.PanchangEngine
import com.compass.app.utils.SkyHighlight
import com.compass.app.utils.SkyHighlightType
import java.util.Locale

private val SHORT_MONTHS = listOf(
    "Jan", "Feb", "Mar", "Apr", "May", "Jun",
    "Jul", "Aug", "Sep", "Oct", "Nov", "Dec",
)

internal fun formatTimeAtOffset(utcMillis: Long?, utcOffsetMinutes: Int, timeFormat: TimeFormat): String {
    if (utcMillis == null) return "—"
    val p = BirthdaySkyEngine.utcToLocalParts(utcMillis, utcOffsetMinutes)
    return if (timeFormat == TimeFormat.HOUR_24) {
        String.format(Locale.US, "%02d:%02d", p.hour, p.minute)
    } else {
        val h12 = when {
            p.hour == 0 -> 12
            p.hour > 12 -> p.hour - 12
            else -> p.hour
        }
        val amPm = if (p.hour < 12) "AM" else "PM"
        String.format(Locale.US, "%d:%02d %s", h12, p.minute, amPm)
    }
}

internal fun formatDateAtOffset(utcMillis: Long, utcOffsetMinutes: Int): String {
    val p = BirthdaySkyEngine.utcToLocalParts(utcMillis, utcOffsetMinutes)
    return String.format(Locale.US, "%d %s %d", p.day, SHORT_MONTHS[p.month1Based - 1], p.year)
}

internal fun formatDurationHoursMinutes(durationMillis: Long?): String {
    if (durationMillis == null || durationMillis <= 0L) return "—"
    val totalMin = durationMillis / 60_000L
    val h = totalMin / 60L
    val m = totalMin % 60L
    return String.format(Locale.US, "%dh %02dm", h, m)
}

@Composable
internal fun BirthdayDaySummaryCard(
    summary: BirthdayDaySummary,
    utcOffsetMinutes: Int,
    timeFormat: TimeFormat,
    modifier: Modifier = Modifier,
) {
    val weekdayName = BirthdaySkyEngine.WEEKDAY_NAMES_EN[(summary.weekdaySunday1 - 1).coerceIn(0, 6)]

    Card(
        modifier = modifier
            .fillMaxWidth()
            .testTag("birthday_day_summary_card"),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.NightsStay,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                )
                Text(
                    text = stringResource(R.string.birthday_day_summary_title),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )
            }

            // Computed Sky Highlights (only shown when actual astronomical events are found)
            if (summary.highlights.isNotEmpty()) {
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("birthday_sky_highlights_banner"),
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.AutoAwesome,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(16.dp),
                            )
                            Text(
                                text = stringResource(R.string.birthday_sky_highlights_title),
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                            )
                        }
                        summary.highlights.forEach { hl ->
                            Text(
                                text = "• ${formatHighlightText(hl)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                            )
                        }
                    }
                }
            }

            SummaryKeyValueRow(stringResource(R.string.birthday_weekday_label), weekdayName)
            SummaryKeyValueRow(
                stringResource(R.string.birthday_moon_phase_label),
                stringResource(
                    R.string.birthday_moon_phase_value_format,
                    summary.moonPhaseName,
                    summary.moonIlluminationPercent,
                    summary.lunarAgeDays,
                ),
            )
            SummaryKeyValueRow(
                stringResource(R.string.birthday_new_moons_label),
                "${formatDateAtOffset(summary.previousNewMoonMillis, utcOffsetMinutes)} · ${formatDateAtOffset(summary.nextNewMoonMillis, utcOffsetMinutes)}",
            )
            SummaryKeyValueRow(
                stringResource(R.string.birthday_full_moons_label),
                "${formatDateAtOffset(summary.previousFullMoonMillis, utcOffsetMinutes)} · ${formatDateAtOffset(summary.nextFullMoonMillis, utcOffsetMinutes)}",
            )

            HorizontalDivider()

            SummaryKeyValueRow(
                stringResource(R.string.birthday_sun_rise_set_label),
                "${formatTimeAtOffset(summary.sunriseMillis, utcOffsetMinutes, timeFormat)}  /  ${formatTimeAtOffset(summary.sunsetMillis, utcOffsetMinutes, timeFormat)}",
            )
            SummaryKeyValueRow(
                stringResource(R.string.birthday_day_length_label),
                formatDurationHoursMinutes(summary.dayLengthMillis),
            )
            SummaryKeyValueRow(
                stringResource(R.string.birthday_moon_rise_set_label),
                "${formatTimeAtOffset(summary.moonriseMillis, utcOffsetMinutes, timeFormat)}  /  ${formatTimeAtOffset(summary.moonsetMillis, utcOffsetMinutes, timeFormat)}",
            )

            HorizontalDivider()

            Text(
                text = stringResource(R.string.birthday_visible_planets_title),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
            )
            if (summary.visibleNightPlanets.isEmpty()) {
                Text(
                    text = stringResource(R.string.birthday_visible_planets_none),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                summary.visibleNightPlanets.forEach { vp ->
                    val approxTag = if (vp.isApproximate) " (${stringResource(R.string.birthday_approximate_short)})" else ""
                    SummaryKeyValueRow(
                        label = "${vp.planetId.englishName}$approxTag",
                        value = stringResource(
                            R.string.birthday_planet_best_time_format,
                            formatTimeAtOffset(vp.bestTimeMillis, utcOffsetMinutes, timeFormat),
                            vp.maxAltitudeDeg,
                        ),
                    )
                }
            }
        }
    }
}

@Composable
private fun formatHighlightText(hl: SkyHighlight): String = when (hl.type) {
    SkyHighlightType.FULL_MOON -> stringResource(R.string.birthday_highlight_full_moon)
    SkyHighlightType.NEW_MOON -> stringResource(R.string.birthday_highlight_new_moon)
    SkyHighlightType.MOON_PLANET_CONJUNCTION -> stringResource(
        R.string.birthday_highlight_conjunction_format,
        hl.planetName ?: "",
        hl.separationDeg ?: 0.0,
    )
    SkyHighlightType.PLANET_OPPOSITION -> stringResource(
        R.string.birthday_highlight_opposition_format,
        hl.planetName ?: "",
    )
    SkyHighlightType.EQUINOX_SOLSTICE -> when (hl.seasonIndex) {
        0 -> stringResource(R.string.birthday_highlight_march_equinox)
        1 -> stringResource(R.string.birthday_highlight_june_solstice)
        2 -> stringResource(R.string.birthday_highlight_sept_equinox)
        else -> stringResource(R.string.birthday_highlight_dec_solstice)
    }
}

/**
 * Birth Summary (Janm Vivaran): Sidereal & Tropical positions of Sun, Moon, and 7 planets,
 * Lagna (Ascendant), and Panchang limbs. Clearly marked as summary only — never predictions.
 */
@Composable
internal fun BirthdayBirthSummaryCard(
    summary: BirthdayBirthSummary,
    timeUnknown: Boolean,
    modifier: Modifier = Modifier,
) {
    val ayanamsaLabel = when (summary.ayanamsaSystem) {
        AyanamsaSystem.LAHIRI -> "Lahiri"
        AyanamsaSystem.RAMAN -> "Raman"
        AyanamsaSystem.KP -> "KP"
        AyanamsaSystem.TRUE_CHITRA -> "True Chitra"
    }
    val pakshaLabel = if (summary.paksha == Paksha.SHUKLA) "Shukla" else "Krishna"
    val tithiName = PanchangEngine.TITHI_NAMES_EN[(summary.tithiNumber1To30 - 1).coerceIn(0, 29)]
    val nakshatraName = PanchangEngine.NAKSHATRA_NAMES_EN[(summary.nakshatraIndex1To27 - 1).coerceIn(0, 26)]
    val yogaName = PanchangEngine.YOGA_NAMES_EN[(summary.yogaIndex1To27 - 1).coerceIn(0, 26)]
    val karanaName = PanchangEngine.KARANA_NAMES_EN[summary.karanaTypeIndex0To10.coerceIn(0, 10)]
    val hinduWdName = BirthdaySkyEngine.HINDU_WEEKDAY_NAMES_EN[(summary.hinduWeekdaySunday1 - 1).coerceIn(0, 6)]
    val civilWdName = BirthdaySkyEngine.WEEKDAY_NAMES_EN[(summary.hinduWeekdaySunday1 - 1).coerceIn(0, 6)]

    Card(
        modifier = modifier
            .fillMaxWidth()
            .testTag("birthday_birth_summary_card"),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Public,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.birthday_birth_summary_title),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = stringResource(
                            R.string.birthday_ayanamsa_note_format,
                            ayanamsaLabel,
                            summary.ayanamsaDeg,
                        ),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            // Explicit non-horoscope disclaimer banner
            Surface(
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.padding(10.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Info,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(16.dp),
                    )
                    Text(
                        text = stringResource(R.string.birthday_not_horoscope_disclaimer),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            // Panchang limbs at birth moment
            SummaryKeyValueRow(
                stringResource(R.string.birthday_hindu_weekday_label),
                if (summary.isBeforeSunrise) {
                    "$hinduWdName ($civilWdName · ${stringResource(R.string.birthday_before_sunrise_short)})"
                } else {
                    "$hinduWdName ($civilWdName)"
                },
            )
            SummaryKeyValueRow(
                stringResource(R.string.birthday_tithi_label),
                "$pakshaLabel $tithiName (${summary.tithiInPaksha1To15})",
            )
            SummaryKeyValueRow(
                stringResource(R.string.birthday_nakshatra_label),
                "$nakshatraName · Pada ${summary.nakshatraPada1To4}",
            )
            SummaryKeyValueRow(stringResource(R.string.birthday_yoga_label), yogaName)
            SummaryKeyValueRow(stringResource(R.string.birthday_karana_label), karanaName)

            HorizontalDivider()

            // Lagna (Ascendant)
            Text(
                text = stringResource(R.string.birthday_lagna_title),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
            )
            if (summary.isAscendantUndefinedHighLat || summary.siderealAscendant == null || summary.tropicalAscendant == null) {
                Text(
                    text = stringResource(R.string.birthday_lagna_not_defined_high_lat),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                SummaryKeyValueRow(
                    stringResource(R.string.birthday_sidereal_lagna_label),
                    "${summary.siderealAscendant.siderealRashiName} ${summary.siderealAscendant.formatDegMin()}",
                )
                SummaryKeyValueRow(
                    stringResource(R.string.birthday_tropical_lagna_label),
                    "${summary.tropicalAscendant.tropicalSignName} ${summary.tropicalAscendant.formatDegMin()}",
                )
                if (timeUnknown) {
                    Text(
                        text = stringResource(R.string.birthday_lagna_unknown_time_note),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            HorizontalDivider()

            // Planetary Positions Table (Sidereal & Tropical)
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.birthday_col_body),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.weight(1.0f),
                )
                Text(
                    text = stringResource(R.string.birthday_col_sidereal),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.weight(1.35f),
                )
                Text(
                    text = stringResource(R.string.birthday_col_tropical),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                    textAlign = TextAlign.End,
                    modifier = Modifier.weight(1.35f),
                )
            }

            summary.bodies.forEach { body ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 3.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val badges = buildString {
                        if (body.isRetrograde) append(" (R)")
                        if (body.isApproximate) append("*")
                    }
                    Text(
                        text = "${body.englishName}$badges",
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.weight(1.0f),
                    )
                    Text(
                        text = "${body.sidereal.siderealRashiName} ${body.sidereal.formatDegMin()}",
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.weight(1.35f),
                    )
                    Text(
                        text = "${body.tropical.tropicalSignName} ${body.tropical.formatDegMin()}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.End,
                        modifier = Modifier.weight(1.35f),
                    )
                }
            }

            Text(
                text = if (summary.hasApproximatePlanets) {
                    stringResource(R.string.birthday_retro_and_approx_legend)
                } else {
                    stringResource(R.string.birthday_retro_legend)
                },
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun SummaryKeyValueRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Top,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.width(12.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.Medium,
            textAlign = TextAlign.End,
        )
    }
}
