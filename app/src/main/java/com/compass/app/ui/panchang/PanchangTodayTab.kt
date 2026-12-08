package com.compass.app.ui.panchang

import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.compass.app.R
import com.compass.app.data.AppSettings
import com.compass.app.data.Waypoint
import com.compass.app.utils.DailyPanchang
import com.compass.app.utils.DishashoolEngine
import com.compass.app.utils.Formatters
import com.compass.app.utils.Paksha
import com.compass.app.utils.PanchangEngine
import java.util.Calendar
import java.util.TimeZone
import kotlin.math.roundToInt

@Composable
internal fun PanchangTodayTab(
    panchang: DailyPanchang,
    nowMillis: Long,
    location: PanchangResolvedLocation,
    savedPlaces: List<Waypoint>,
    targetWaypoint: Waypoint?,
    settings: AppSettings,
    timeZone: TimeZone,
    onSetShowDishashoolOnDial: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val lang = PanchangResourceNames.effectiveLanguage(settings)
    val timeFmt = settings.timeFormat
    var showTithiInfoDialog by remember { mutableStateOf(false) }

    val isViewingToday = remember(nowMillis / 60_000L, panchang.localYear, panchang.localMonth1Based, panchang.localDay, timeZone.id) {
        val cal = Calendar.getInstance(timeZone).apply { timeInMillis = nowMillis }
        cal.get(Calendar.YEAR) == panchang.localYear &&
            (cal.get(Calendar.MONTH) + 1) == panchang.localMonth1Based &&
            cal.get(Calendar.DAY_OF_MONTH) == panchang.localDay
    }

    val dishashool = remember(
        if (isViewingToday) nowMillis / 60_000L else panchang.localMidnightMillis,
        panchang.weekdaySunday1,
        panchang.sunriseMillis,
        isViewingToday,
    ) {
        val evalMs = if (isViewingToday) {
            nowMillis
        } else {
            panchang.sunriseMillis ?: (panchang.localMidnightMillis + 43_200_000L)
        }
        DishashoolEngine.dishashoolAt(
            instantMillis = evalMs,
            civilWeekdaySunday1 = panchang.weekdaySunday1,
            todaySunriseMillis = panchang.sunriseMillis,
        )
    }

    val hinduDayStartMillis = panchang.sunriseMillis ?: (panchang.localMidnightMillis + 6L * 3_600_000L)
    val hinduDayEndMillis = panchang.nextSunriseMillis ?: (hinduDayStartMillis + 86_400_000L)
    val referenceDayMillis = panchang.localMidnightMillis + 43_200_000L

    val tithiGroup = remember(panchang.dayTithis, panchang.prevSunriseMillis, hinduDayStartMillis, hinduDayEndMillis) {
        DishashoolEngine.groupSpansForHinduDay(
            spans = panchang.dayTithis,
            sunriseMillis = hinduDayStartMillis,
            nextSunriseMillis = hinduDayEndMillis,
            prevSunriseMillis = panchang.prevSunriseMillis,
            detectTithiFlags = true,
        )
    }
    val nakshatraGroup = remember(panchang.dayNakshatras, hinduDayStartMillis, hinduDayEndMillis) {
        DishashoolEngine.groupSpansForHinduDay(
            spans = panchang.dayNakshatras,
            sunriseMillis = hinduDayStartMillis,
            nextSunriseMillis = hinduDayEndMillis,
        )
    }
    val yogaGroup = remember(panchang.dayYogas, hinduDayStartMillis, hinduDayEndMillis) {
        DishashoolEngine.groupSpansForHinduDay(
            spans = panchang.dayYogas,
            sunriseMillis = hinduDayStartMillis,
            nextSunriseMillis = hinduDayEndMillis,
        )
    }
    val karanaGroup = remember(panchang.dayKaranas, hinduDayStartMillis, hinduDayEndMillis) {
        DishashoolEngine.groupSpansForHinduDay(
            spans = panchang.dayKaranas,
            sunriseMillis = hinduDayStartMillis,
            nextSunriseMillis = hinduDayEndMillis,
        )
    }

    fun fmtTime(ms: Long?): String = ms?.let {
        Formatters.formatClockTimeInTimeZone(it, timeFmt, timeZone)
    } ?: context.getString(R.string.panchang_not_available)

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .testTag("panchang_today_list"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (panchang.isPolarCondition) {
            item(key = "polar_notice") { PolarNoticeBanner() }
        }

        // 1. Dishashool Card (top of Today tab)
        item(key = "dishashool_card") {
            DishashoolCard(
                dishashool = dishashool,
                settings = settings,
                language = lang,
                onSetShowDishashoolOnDial = onSetShowDishashoolOnDial,
            )
        }

        // 2. Optional Chandra Vasa Card
        if (settings.showChandraVasa) {
            item(key = "chandra_vasa_card") {
                ChandraVasaCard(
                    chandraVasa = panchang.chandraVasa,
                    referenceMillis = referenceDayMillis,
                    settings = settings,
                    language = lang,
                    timeZone = timeZone,
                )
            }
        }

        // 3. "Can I go today?" Interactive Travel Check & 7-Day Table
        item(key = "travel_check_card") {
            DishashoolTravelCheckCard(
                panchang = panchang,
                dishashool = dishashool,
                location = location,
                savedPlaces = savedPlaces,
                targetWaypoint = targetWaypoint,
                settings = settings,
                language = lang,
                timeZone = timeZone,
            )
        }

        // 4. Hindu Calendar Header Card with Amanta / Purnimanta detail
        item(key = "hindu_calendar_header") {
            val h = panchang.hinduDate
            val monthLabel = h.monthIndex?.let { idx ->
                val base = PanchangResourceNames.hinduMonthName(context, idx, lang)
                if (h.isAdhika) stringResource(R.string.panchang_adhika_prefix, base) else base
            } ?: stringResource(R.string.panchang_month_unavailable)

            val dualMonthDetail = if (h.amantaMonthIndex != null && h.purnimantaMonthIndex != null) {
                val amantaRaw = PanchangResourceNames.hinduMonthName(context, h.amantaMonthIndex, lang)
                val purnimantaRaw = PanchangResourceNames.hinduMonthName(context, h.purnimantaMonthIndex, lang)
                val amantaFmt = if (h.isAdhika) stringResource(R.string.panchang_adhika_prefix, amantaRaw) else amantaRaw
                val purnimantaFmt = if (h.isAdhika) stringResource(R.string.panchang_adhika_prefix, purnimantaRaw) else purnimantaRaw
                stringResource(R.string.panchang_month_dual_format, amantaFmt, purnimantaFmt)
            } else {
                null
            }

            var showMonthComparison by remember(h.amantaMonthIndex, h.purnimantaMonthIndex) {
                mutableStateOf(h.amantaMonthIndex != null && h.purnimantaMonthIndex != null && h.amantaMonthIndex != h.purnimantaMonthIndex)
            }

            val pakshaLabel = PanchangResourceNames.pakshaName(context, h.paksha, lang)
            val varaLabel = PanchangResourceNames.varaName(context, panchang.weekdaySunday1, lang)
            val civilDate = Formatters.formatDateInTimeZone(
                referenceDayMillis,
                "EEEE, d MMMM yyyy",
                timeZone,
            )

            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("panchang_hindu_calendar_card"),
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
                    if (dualMonthDetail != null) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { showMonthComparison = !showMonthComparison }
                                .padding(top = 2.dp)
                                .testTag("panchang_month_compare_toggle"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = if (showMonthComparison) {
                                    dualMonthDetail
                                } else {
                                    stringResource(R.string.panchang_month_compare_toggle)
                                },
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f),
                                modifier = Modifier.weight(1f),
                            )
                            Icon(
                                imageVector = if (showMonthComparison) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                }
            }
        }

        // 5. Core Limbs grouped around Hindu Day (Sunrise -> Next Sunrise)
        item(key = "core_limbs_card") {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Text(
                        text = stringResource(R.string.panchang_hindu_day_subtitle),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )

                    HinduDayLimbSection(
                        title = stringResource(R.string.panchang_tithi_label),
                        group = tithiGroup,
                        referenceDayMillis = referenceDayMillis,
                        timeFormat = timeFmt,
                        timeZone = timeZone,
                        testTagPrefix = "panchang_tithi",
                        showInfoButton = true,
                        onInfoClick = { showTithiInfoDialog = true },
                        showTapHint = true,
                        titleProvider = { item ->
                            val paksha = if (item.span.index <= 15) Paksha.SHUKLA else Paksha.KRISHNA
                            val name = PanchangResourceNames.tithiName(context, item.span.index, lang)
                            val pakshaStr = PanchangResourceNames.pakshaName(context, paksha, lang)
                            "$pakshaStr · $name"
                        },
                    )

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    HinduDayLimbSection(
                        title = stringResource(R.string.panchang_nakshatra_label),
                        group = nakshatraGroup,
                        referenceDayMillis = referenceDayMillis,
                        timeFormat = timeFmt,
                        timeZone = timeZone,
                        testTagPrefix = "panchang_nakshatra",
                        titleProvider = { item ->
                            val name = PanchangResourceNames.nakshatraName(context, item.span.index, lang)
                            if (item.isUdaya) {
                                "$name · " + context.getString(R.string.panchang_pada_format, panchang.udayaNakshatra.extraIndex)
                            } else {
                                name
                            }
                        },
                    )

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    HinduDayLimbSection(
                        title = stringResource(R.string.panchang_yoga_label),
                        group = yogaGroup,
                        referenceDayMillis = referenceDayMillis,
                        timeFormat = timeFmt,
                        timeZone = timeZone,
                        testTagPrefix = "panchang_yoga",
                        titleProvider = { item ->
                            PanchangResourceNames.yogaName(context, item.span.index, lang)
                        },
                    )

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    HinduDayLimbSection(
                        title = stringResource(R.string.panchang_karana_label),
                        group = karanaGroup,
                        referenceDayMillis = referenceDayMillis,
                        timeFormat = timeFmt,
                        timeZone = timeZone,
                        testTagPrefix = "panchang_karana",
                        titleProvider = { item ->
                            PanchangResourceNames.karanaName(context, item.span.extraIndex, lang)
                        },
                        warningProvider = { item ->
                            if (item.span.extraIndex == PanchangEngine.KARANA_VISHTI_INDEX) {
                                context.getString(R.string.panchang_bhadra_warning)
                            } else {
                                null
                            }
                        },
                    )
                }
            }
        }

        // 6. Rashi & Next Sankranti
        item(key = "rashi_sankranti_card") {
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

        // 7. Sun & Moon Timings
        item(key = "sun_moon_timings_card") {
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

        // 8. Disclaimer
        item(key = "panchang_disclaimer") {
            Text(
                text = stringResource(R.string.panchang_disclaimer),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp),
            )
            Spacer(modifier = Modifier.height(16.dp))
        }
    }

    if (showTithiInfoDialog) {
        TithiInfoDialog(onDismiss = { showTithiInfoDialog = false })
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
