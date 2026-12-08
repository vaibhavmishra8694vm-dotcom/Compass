package com.compass.app.ui.panchang

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.EventNote
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.compass.app.R
import com.compass.app.data.AppSettings
import com.compass.app.location.LocationStatus
import com.compass.app.utils.ChoghadiyaSlot
import com.compass.app.utils.Formatters
import com.compass.app.utils.PanchangEngine
import com.compass.app.utils.PrayerName
import com.compass.app.utils.PrayerTimesEngine
import com.compass.app.utils.WorldCitiesCatalog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.util.Calendar
import java.util.TimeZone

@Immutable
private data class CompassPanchangSnapshot(
    val nextPrayerName: PrayerName?,
    val nextPrayerTimeMillis: Long?,
    val isJumuah: Boolean,
    val currentChoghadiya: ChoghadiyaSlot?,
    val isRahuKaalActive: Boolean,
    val timeZone: TimeZone,
)

/**
 * Compact card on the main Compass screen showing the next prayer time and current choghadiya
 * (plus a Rahu Kaal badge if active), computed 100% offline.
 */
@Composable
internal fun CompassPanchangSummaryCard(
    settings: AppSettings,
    locationStatus: LocationStatus,
    onOpenPanchang: () -> Unit,
    onOpenNamaz: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val granted = locationStatus as? LocationStatus.Granted
    val city = remember(settings.panchangCityId) { WorldCitiesCatalog.findById(settings.panchangCityId) }
    val lat = city?.latitude ?: granted?.latitude
    val lon = city?.longitude ?: granted?.longitude
    if (lat == null || lon == null) return

    var snapshot by remember { mutableStateOf<CompassPanchangSnapshot?>(null) }

    LaunchedEffect(
        lat,
        lon,
        city?.timeZoneId,
        settings.prayerMethod,
        settings.prayerAsrSchool,
        settings.prayerHighLatRule,
        settings.prayerAdjustments,
        settings.hijriAdjustmentDays,
    ) {
        while (true) {
            val tz = if (city != null) TimeZone.getTimeZone(city.timeZoneId) else TimeZone.getDefault()
            val computed = withContext(Dispatchers.Default) {
                runCatching {
                    val nowMs = System.currentTimeMillis()
                    val cal = Calendar.getInstance(tz).apply { timeInMillis = nowMs }
                    val y = cal.get(Calendar.YEAR)
                    val m = cal.get(Calendar.MONTH) + 1
                    val d = cal.get(Calendar.DAY_OF_MONTH)

                    val prayers = PrayerTimesEngine.computeDailyPrayerTimes(
                        year = y,
                        month1Based = m,
                        day = d,
                        latDeg = lat,
                        lonDeg = lon,
                        method = settings.prayerMethod,
                        asrSchool = settings.prayerAsrSchool,
                        highLatitudeRule = settings.prayerHighLatRule,
                        adjustments = settings.prayerAdjustments,
                        hijriAdjustmentDays = settings.hijriAdjustmentDays,
                        timeZone = tz,
                    )
                    val next = prayers.nextPrayerAfter(nowMs)

                    val solar = PanchangEngine.computeSolarDayEvents(y, m, d, lat, lon, timeZone = tz)
                    val muhurat = PanchangEngine.computeMuhuratFromSunTimes(
                        weekdaySunday1 = cal.get(Calendar.DAY_OF_WEEK),
                        sunriseMillis = solar.sunriseMillis,
                        sunsetMillis = solar.sunsetMillis,
                        nextSunriseMillis = null,
                    )
                    val chog = (muhurat.dayChoghadiyas + muhurat.nightChoghadiyas)
                        .firstOrNull { it.contains(nowMs) }
                    val rahuActive = muhurat.rahuKaal?.contains(nowMs) == true
                    CompassPanchangSnapshot(
                        nextPrayerName = next?.first,
                        nextPrayerTimeMillis = next?.second,
                        isJumuah = prayers.isJumuah,
                        currentChoghadiya = chog,
                        isRahuKaalActive = rahuActive,
                        timeZone = tz,
                    )
                }.getOrNull()
            }
            snapshot = computed
            delay(60_000L)
        }
    }

    val snap = snapshot ?: return
    val prayerLabel = if (snap.nextPrayerName != null && snap.nextPrayerTimeMillis != null) {
        val name = PanchangResourceNames.prayerLabel(context, snap.nextPrayerName, snap.isJumuah)
        val time = Formatters.formatClockTimeInTimeZone(snap.nextPrayerTimeMillis, settings.timeFormat, snap.timeZone)
        "$name · $time"
    } else {
        stringResource(R.string.panchang_not_available)
    }
    val chogLabel = snap.currentChoghadiya?.let { slot ->
        val name = PanchangResourceNames.choghadiyaName(context, slot.type, settings.panchangNamesLanguage)
        val qual = PanchangResourceNames.choghadiyaQualityLabel(context, slot.type.quality)
        "$name ($qual)"
    } ?: stringResource(R.string.panchang_not_available)

    Card(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .clickable(onClick = onOpenPanchang)
            .testTag("compass_panchang_summary_card"),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Outlined.EventNote,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.compass_panchang_card_title),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
                if (snap.isRahuKaalActive) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.errorContainer,
                    ) {
                        Text(
                            text = stringResource(R.string.compass_panchang_card_rahu_badge),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                        )
                    }
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(onClick = onOpenNamaz),
                ) {
                    Text(
                        text = stringResource(R.string.compass_panchang_card_next_prayer),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = prayerLabel,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column(
                    modifier = Modifier.weight(1f),
                    horizontalAlignment = Alignment.End,
                ) {
                    Text(
                        text = stringResource(R.string.compass_panchang_card_choghadiya),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = chogLabel,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
            }
        }
    }
}
