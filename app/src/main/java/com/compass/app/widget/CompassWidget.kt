package com.compass.app.widget

import android.content.Context
import android.os.Build
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.ColorFilter
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.action.ActionParameters
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.appWidgetBackground
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.material3.ColorProviders
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.compass.app.MainActivity
import com.compass.app.R
import com.compass.app.data.AppSettings
import com.compass.app.data.DataStoreSettingsRepository
import com.compass.app.data.LastKnownHeading
import com.compass.app.data.TimeFormat
import com.compass.app.sensors.roundedDegrees
import com.compass.app.ui.theme.CompassDarkColorScheme
import com.compass.app.ui.theme.CompassLightColorScheme
import com.compass.app.utils.ChoghadiyaType
import com.compass.app.utils.DirectionUtils
import com.compass.app.utils.Formatters
import com.compass.app.utils.PanchangEngine
import com.compass.app.utils.PrayerName
import com.compass.app.utils.PrayerTimesEngine
import com.compass.app.utils.WorldCitiesCatalog
import kotlinx.coroutines.flow.first
import java.util.Calendar
import java.util.TimeZone
import java.util.concurrent.TimeUnit

private object CompassWidgetColorScheme {
    val colors = ColorProviders(
        light = CompassLightColorScheme,
        dark = CompassDarkColorScheme,
    )
}

/**
 * Jetpack Glance home-screen widget showing the latest saved compass heading (e.g. "NE 45°"),
 * North indicator, last-updated status, refresh action, and tap-to-open MainActivity.
 */
class CompassWidget : GlanceAppWidget() {

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val container = com.compass.app.AppContainer.getInstance(context)
        val repository = container.settingsRepository
        val initialHeading = repository.lastHeadingFlow.first()
        val initialSettings = repository.settingsFlow.first()
        val initialActiveLoc = container.locationRepository.activeLocation.value

        provideContent {
            val latestHeading by repository.lastHeadingFlow.collectAsState(initial = initialHeading)
            val currentSettings by repository.settingsFlow.collectAsState(initial = initialSettings)
            val activeLoc by container.locationRepository.activeLocation.collectAsState(initial = initialActiveLoc)
            val nowMs = container.timeProvider.realNowMillis()

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                GlanceTheme {
                    CompassWidgetContent(
                        context = context,
                        lastHeading = latestHeading,
                        settings = currentSettings,
                        activeLocation = activeLoc,
                        nowMs = nowMs,
                    )
                }
            } else {
                GlanceTheme(colors = CompassWidgetColorScheme.colors) {
                    CompassWidgetContent(
                        context = context,
                        lastHeading = latestHeading,
                        settings = currentSettings,
                        activeLocation = activeLoc,
                        nowMs = nowMs,
                    )
                }
            }
        }
    }

    @Composable
    private fun CompassWidgetContent(
        context: Context,
        lastHeading: LastKnownHeading,
        settings: AppSettings,
        activeLocation: com.compass.app.core.location.ActiveLocation?,
        nowMs: Long,
    ) {
        val heading = lastHeading.headingDegrees
        val updatedAt = lastHeading.timestampMillis
        val ageMs = if (updatedAt != null) nowMs - updatedAt else null
        val isRecent = heading != null && ageMs != null && ageMs in 0L..STALE_THRESHOLD_MS

        val headingText = if (isRecent && heading != null) {
            val deg = heading.roundedDegrees()
            val cardinal = DirectionUtils.getCardinalDirection(heading)
            "$cardinal $deg°"
        } else {
            context.getString(R.string.widget_heading_placeholder)
        }

        val statusText = formatStatusText(
            context = context,
            timestampMillis = if (isRecent) updatedAt else null,
            nowMillis = nowMs,
            timeFormat = settings.timeFormat,
        )
        val panchangSummary = buildPanchangWidgetSummary(
            context = context,
            lastHeading = lastHeading,
            activeLocation = activeLocation,
            settings = settings,
            nowMs = nowMs,
        )

        val cornerModifier = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            GlanceModifier.cornerRadius(android.R.dimen.system_app_widget_background_radius)
        } else {
            GlanceModifier.cornerRadius(20.dp)
        }

        Column(
            modifier = GlanceModifier
                .fillMaxSize()
                .background(GlanceTheme.colors.surface)
                .appWidgetBackground()
                .then(cornerModifier)
                .clickable(actionStartActivity<MainActivity>())
                .padding(14.dp),
            verticalAlignment = Alignment.Vertical.CenterVertically,
        ) {
            Row(
                modifier = GlanceModifier.fillMaxWidth(),
                verticalAlignment = Alignment.Vertical.CenterVertically,
            ) {
                Image(
                    provider = ImageProvider(R.drawable.ic_widget_compass),
                    contentDescription = context.getString(R.string.widget_north_icon_description),
                    modifier = GlanceModifier.size(22.dp),
                )
                Spacer(modifier = GlanceModifier.width(6.dp))
                Text(
                    text = context.getString(R.string.widget_north_badge),
                    style = TextStyle(
                        color = GlanceTheme.colors.primary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                    ),
                )
                Spacer(modifier = GlanceModifier.width(6.dp))
                Text(
                    text = context.getString(R.string.app_name),
                    style = TextStyle(
                        color = GlanceTheme.colors.onSurfaceVariant,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                    ),
                    modifier = GlanceModifier.defaultWeight(),
                )
                Box(
                    modifier = GlanceModifier
                        .size(48.dp)
                        .cornerRadius(24.dp)
                        .clickable(actionRunCallback<RefreshCompassWidgetAction>()),
                    contentAlignment = Alignment.Center,
                ) {
                    Image(
                        provider = ImageProvider(R.drawable.ic_widget_refresh),
                        contentDescription = context.getString(R.string.widget_refresh_description),
                        colorFilter = ColorFilter.tint(GlanceTheme.colors.onSurfaceVariant),
                        modifier = GlanceModifier.size(18.dp),
                    )
                }
            }

            Spacer(modifier = GlanceModifier.height(4.dp))

            Text(
                text = headingText,
                style = TextStyle(
                    color = GlanceTheme.colors.onSurface,
                    fontSize = 28.sp,
                    fontWeight = FontWeight.Bold,
                ),
                maxLines = 1,
            )

            Spacer(modifier = GlanceModifier.height(4.dp))

            Text(
                text = statusText,
                style = TextStyle(
                    color = GlanceTheme.colors.onSurfaceVariant,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Normal,
                ),
                maxLines = 1,
            )

            if (panchangSummary != null) {
                Spacer(modifier = GlanceModifier.height(2.dp))
                Text(
                    text = panchangSummary,
                    style = TextStyle(
                        color = GlanceTheme.colors.primary,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                    ),
                    maxLines = 1,
                    modifier = GlanceModifier.clickable(
                        actionStartActivity<MainActivity>(
                            androidx.glance.action.actionParametersOf(
                                androidx.glance.action.ActionParameters.Key<String>(MainActivity.EXTRA_LAUNCH_ROUTE) to "namaz",
                            ),
                        ),
                    ),
                )
            }
        }
    }

    private fun buildPanchangWidgetSummary(
        context: Context,
        lastHeading: LastKnownHeading,
        activeLocation: com.compass.app.core.location.ActiveLocation?,
        settings: AppSettings,
        nowMs: Long,
    ): String? {
        val city = WorldCitiesCatalog.findById(settings.panchangCityId)
        val lat = activeLocation?.latitude ?: city?.latitude ?: lastHeading.lastLatitude ?: return null
        val lon = activeLocation?.longitude ?: city?.longitude ?: lastHeading.lastLongitude ?: return null
        val tz = if (activeLocation == null && city != null) TimeZone.getTimeZone(city.timeZoneId) else TimeZone.getDefault()
        return runCatching {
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
            val nextPrayer = prayers.nextPrayerAfter(nowMs)
            val prayerPart = nextPrayer?.let { (name, timeMs) ->
                val pName = when (name) {
                    PrayerName.FAJR -> context.getString(R.string.namaz_fajr)
                    PrayerName.SUNRISE -> context.getString(R.string.namaz_sunrise)
                    PrayerName.DHUHR -> context.getString(R.string.namaz_dhuhr)
                    PrayerName.ASR -> context.getString(R.string.namaz_asr)
                    PrayerName.MAGHRIB -> context.getString(R.string.namaz_maghrib)
                    PrayerName.ISHA -> context.getString(R.string.namaz_isha)
                }
                "$pName ${Formatters.formatClockTimeInTimeZone(timeMs, settings.timeFormat, tz)}"
            }

            val solar = PanchangEngine.computeSolarDayEvents(y, m, d, lat, lon, timeZone = tz)
            val tomorrowCal = Calendar.getInstance(tz).apply {
                timeInMillis = nowMs
                add(Calendar.DAY_OF_MONTH, 1)
            }
            val tomorrowSolar = PanchangEngine.computeSolarDayEvents(
                tomorrowCal.get(Calendar.YEAR),
                tomorrowCal.get(Calendar.MONTH) + 1,
                tomorrowCal.get(Calendar.DAY_OF_MONTH),
                lat,
                lon,
                timeZone = tz,
            )
            val muhurat = PanchangEngine.computeMuhuratFromSunTimes(
                weekdaySunday1 = cal.get(Calendar.DAY_OF_WEEK),
                sunriseMillis = solar.sunriseMillis,
                sunsetMillis = solar.sunsetMillis,
                nextSunriseMillis = tomorrowSolar.sunriseMillis,
            )
            var currentChog = (muhurat.dayChoghadiyas + muhurat.nightChoghadiyas)
                .firstOrNull { it.contains(nowMs) }
            if (currentChog == null && solar.sunriseMillis != null && nowMs < solar.sunriseMillis) {
                val yesterdayCal = Calendar.getInstance(tz).apply {
                    timeInMillis = nowMs
                    add(Calendar.DAY_OF_MONTH, -1)
                }
                val yesterdaySolar = PanchangEngine.computeSolarDayEvents(
                    yesterdayCal.get(Calendar.YEAR),
                    yesterdayCal.get(Calendar.MONTH) + 1,
                    yesterdayCal.get(Calendar.DAY_OF_MONTH),
                    lat,
                    lon,
                    timeZone = tz,
                )
                val yesterdayMuhurat = PanchangEngine.computeMuhuratFromSunTimes(
                    weekdaySunday1 = yesterdayCal.get(Calendar.DAY_OF_WEEK),
                    sunriseMillis = yesterdaySolar.sunriseMillis,
                    sunsetMillis = yesterdaySolar.sunsetMillis,
                    nextSunriseMillis = solar.sunriseMillis,
                )
                currentChog = yesterdayMuhurat.nightChoghadiyas.firstOrNull { it.contains(nowMs) }
            }
            val chogPart = currentChog?.let { slot ->
                when (slot.type) {
                    ChoghadiyaType.AMRIT -> context.getString(R.string.choghadiya_amrit)
                    ChoghadiyaType.SHUBH -> context.getString(R.string.choghadiya_shubh)
                    ChoghadiyaType.LABH -> context.getString(R.string.choghadiya_labh)
                    ChoghadiyaType.CHAR -> context.getString(R.string.choghadiya_char)
                    ChoghadiyaType.UDVEG -> context.getString(R.string.choghadiya_udveg)
                    ChoghadiyaType.ROG -> context.getString(R.string.choghadiya_rog)
                    ChoghadiyaType.KAAL -> context.getString(R.string.choghadiya_kaal)
                }
            }
            listOfNotNull(prayerPart, chogPart).joinToString(" · ").takeIf { it.isNotBlank() }
        }.getOrNull()
    }

    private fun formatStatusText(
        context: Context,
        timestampMillis: Long?,
        nowMillis: Long,
        timeFormat: TimeFormat,
    ): String {
        if (timestampMillis == null) {
            return context.getString(R.string.widget_open_app_prompt)
        }
        val elapsedMs = (nowMillis - timestampMillis).coerceAtLeast(0L)
        return when {
            elapsedMs < 60_000L -> context.getString(R.string.widget_updated_just_now)
            elapsedMs < 3_600_000L -> {
                val minutes = (elapsedMs / 60_000L).toInt()
                context.getString(R.string.widget_updated_minutes_ago, minutes)
            }
            elapsedMs < 6 * 3_600_000L -> {
                val hours = (elapsedMs / 3_600_000L).toInt()
                context.getString(R.string.widget_updated_hours_ago, hours)
            }
            else -> {
                val formatted = Formatters.formatClockTime(timestampMillis, timeFormat)
                context.getString(R.string.widget_updated_at, formatted)
            }
        }
    }

    companion object {
        private const val STALE_THRESHOLD_MS = 24 * 60 * 60 * 1000L // 24 hours
        private const val PERIODIC_WORK_NAME = "compass_widget_periodic_refresh"

        suspend fun updateAllInstances(context: Context) {
            runCatching {
                val appContext = context.applicationContext
                val manager = GlanceAppWidgetManager(appContext)
                val glanceIds = manager.getGlanceIds(CompassWidget::class.java)
                if (glanceIds.isNotEmpty()) {
                    val widget = CompassWidget()
                    glanceIds.forEach { glanceId ->
                        runCatching { widget.update(appContext, glanceId) }
                    }
                }
            }
        }

        fun schedulePeriodicRefresh(context: Context) {
            runCatching {
                val request = PeriodicWorkRequestBuilder<CompassWidgetWorker>(
                    15,
                    TimeUnit.MINUTES,
                ).build()
                WorkManager.getInstance(context.applicationContext).enqueueUniquePeriodicWork(
                    PERIODIC_WORK_NAME,
                    ExistingPeriodicWorkPolicy.KEEP,
                    request,
                )
            }
        }

        fun cancelPeriodicRefresh(context: Context) {
            runCatching {
                WorkManager.getInstance(context.applicationContext)
                    .cancelUniqueWork(PERIODIC_WORK_NAME)
            }
        }
    }
}

class CompassWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = CompassWidget()

    override fun onEnabled(context: Context) {
        super.onEnabled(context)
        CompassWidget.schedulePeriodicRefresh(context)
    }

    override fun onDisabled(context: Context) {
        super.onDisabled(context)
        CompassWidget.cancelPeriodicRefresh(context)
    }
}

class CompassWidgetWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {
    override suspend fun doWork(): Result {
        CompassWidget.updateAllInstances(applicationContext)
        return Result.success()
    }
}

class RefreshCompassWidgetAction : ActionCallback {
    override suspend fun onAction(
        context: Context,
        glanceId: GlanceId,
        parameters: ActionParameters,
    ) {
        runCatching { CompassWidget().update(context.applicationContext, glanceId) }
        CompassWidget.schedulePeriodicRefresh(context)
    }
}
