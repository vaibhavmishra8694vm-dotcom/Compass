package com.compass.app.utils

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.compass.app.MainActivity
import com.compass.app.R
import com.compass.app.data.AppSettings
import com.compass.app.data.DataStoreSettingsRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.util.Calendar
import java.util.TimeZone

/**
 * Offline opt-in reminder scheduler for upcoming Prayer Times and Rahu Kaal start.
 * Uses only the existing POST_NOTIFICATIONS permission and AlarmManager.setWindow /
 * guarded exact alarm fallback. Never adds SCHEDULE_EXACT_ALARM or RECEIVE_BOOT_COMPLETED.
 */
object PanchangReminderScheduler {

    private const val CHANNEL_ID = "panchang_prayer_reminders"
    private const val REQ_NEXT_PRAYER = 4101
    private const val REQ_RAHU_KAAL = 4102
    private const val NOTIF_ID_PRAYER = 4201
    private const val NOTIF_ID_RAHU = 4202

    const val EXTRA_TITLE = "extra_reminder_title"
    const val EXTRA_BODY = "extra_reminder_body"
    const val EXTRA_NOTIF_ID = "extra_reminder_notif_id"

    fun rescheduleFromStoredState(context: Context, onComplete: (() -> Unit)? = null) {
        val appContext = context.applicationContext
        CoroutineScope(Dispatchers.Default).launch {
            try {
                runCatching {
                    val repo = DataStoreSettingsRepository.getInstance(appContext)
                    val settings = repo.settingsFlow.first()
                    val last = repo.lastHeadingFlow.first()
                    reschedule(
                        context = appContext,
                        settings = settings,
                        fallbackLat = last.lastLatitude,
                        fallbackLon = last.lastLongitude,
                    )
                }.onFailure { err ->
                    AppErrorReporter.recordError("PanchangReminderReschedule", err)
                }
            } finally {
                onComplete?.invoke()
            }
        }
    }

    fun reschedule(
        context: Context,
        settings: AppSettings,
        fallbackLat: Double?,
        fallbackLon: Double?,
    ) {
        val appContext = context.applicationContext
        if (!settings.prayerRemindersEnabled) {
            cancelAlarm(appContext, REQ_NEXT_PRAYER)
        }
        if (!settings.rahuKaalReminderEnabled) {
            cancelAlarm(appContext, REQ_RAHU_KAAL)
        }
        if (!settings.prayerRemindersEnabled && !settings.rahuKaalReminderEnabled) return

        val city = WorldCitiesCatalog.findById(settings.panchangCityId)
        val lat = city?.latitude ?: fallbackLat ?: return
        val lon = city?.longitude ?: fallbackLon ?: return
        val tz = if (city != null) TimeZone.getTimeZone(city.timeZoneId) else TimeZone.getDefault()

        val nowMs = System.currentTimeMillis()
        val cal = Calendar.getInstance(tz).apply { timeInMillis = nowMs }

        if (settings.prayerRemindersEnabled) {
            val nextPrayer = findNextUpcomingPrayer(
                nowMs = nowMs,
                cal = cal,
                lat = lat,
                lon = lon,
                tz = tz,
                settings = settings,
            )
            if (nextPrayer != null) {
                val (prayerName, triggerMs) = nextPrayer
                val label = prayerLabel(appContext, prayerName)
                val title = appContext.getString(R.string.panchang_reminder_prayer_title, label)
                val timeStr = Formatters.formatClockTimeInTimeZone(triggerMs, settings.timeFormat, tz)
                val body = appContext.getString(R.string.panchang_reminder_prayer_body, label, timeStr)
                scheduleAlarm(appContext, REQ_NEXT_PRAYER, NOTIF_ID_PRAYER, triggerMs, title, body)
            } else {
                cancelAlarm(appContext, REQ_NEXT_PRAYER)
            }
        }

        if (settings.rahuKaalReminderEnabled) {
            val nextRahu = findNextRahuKaalStart(
                nowMs = nowMs,
                cal = cal,
                lat = lat,
                lon = lon,
                tz = tz,
            )
            if (nextRahu != null) {
                val title = appContext.getString(R.string.panchang_reminder_rahu_title)
                val startStr = Formatters.formatClockTimeInTimeZone(nextRahu.startMillis, settings.timeFormat, tz)
                val endStr = Formatters.formatClockTimeInTimeZone(nextRahu.endMillis, settings.timeFormat, tz)
                val body = appContext.getString(R.string.panchang_reminder_rahu_body, startStr, endStr)
                scheduleAlarm(appContext, REQ_RAHU_KAAL, NOTIF_ID_RAHU, nextRahu.startMillis, title, body)
            } else {
                cancelAlarm(appContext, REQ_RAHU_KAAL)
            }
        }
    }

    private fun findNextUpcomingPrayer(
        nowMs: Long,
        cal: Calendar,
        lat: Double,
        lon: Double,
        tz: TimeZone,
        settings: AppSettings,
    ): Pair<PrayerName, Long>? {
        for (dayOffset in 0..1) {
            val probe = (cal.clone() as Calendar).apply { add(Calendar.DAY_OF_MONTH, dayOffset) }
            val times = PrayerTimesEngine.computeDailyPrayerTimes(
                year = probe.get(Calendar.YEAR),
                month1Based = probe.get(Calendar.MONTH) + 1,
                day = probe.get(Calendar.DAY_OF_MONTH),
                latDeg = lat,
                lonDeg = lon,
                method = settings.prayerMethod,
                asrSchool = settings.prayerAsrSchool,
                highLatitudeRule = settings.prayerHighLatRule,
                adjustments = settings.prayerAdjustments,
                hijriAdjustmentDays = settings.hijriAdjustmentDays,
                timeZone = tz,
            )
            val candidates = listOfNotNull(
                times.fajrMillis?.let { PrayerName.FAJR to it },
                times.dhuhrMillis?.let { PrayerName.DHUHR to it },
                times.asrMillis?.let { PrayerName.ASR to it },
                times.maghribMillis?.let { PrayerName.MAGHRIB to it },
                times.ishaMillis?.let { PrayerName.ISHA to it },
            )
            val next = candidates.firstOrNull { it.second > nowMs + 15_000L }
            if (next != null) return next
        }
        return null
    }

    private fun findNextRahuKaalStart(
        nowMs: Long,
        cal: Calendar,
        lat: Double,
        lon: Double,
        tz: TimeZone,
    ): TimePeriod? {
        for (dayOffset in 0..1) {
            val probe = (cal.clone() as Calendar).apply { add(Calendar.DAY_OF_MONTH, dayOffset) }
            val y = probe.get(Calendar.YEAR)
            val m = probe.get(Calendar.MONTH) + 1
            val d = probe.get(Calendar.DAY_OF_MONTH)
            val solar = PanchangEngine.computeSolarDayEvents(y, m, d, lat, lon, timeZone = tz)
            val muhurat = PanchangEngine.computeMuhuratFromSunTimes(
                weekdaySunday1 = probe.get(Calendar.DAY_OF_WEEK),
                sunriseMillis = solar.sunriseMillis,
                sunsetMillis = solar.sunsetMillis,
                nextSunriseMillis = null,
            )
            val rahu = muhurat.rahuKaal
            if (rahu != null && rahu.startMillis > nowMs + 15_000L) {
                return rahu
            }
        }
        return null
    }

    private fun scheduleAlarm(
        context: Context,
        requestCode: Int,
        notifId: Int,
        triggerAtMillis: Long,
        title: String,
        body: String,
    ) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val intent = Intent(context, PanchangReminderReceiver::class.java).apply {
            putExtra(EXTRA_TITLE, title)
            putExtra(EXTRA_BODY, body)
            putExtra(EXTRA_NOTIF_ID, notifId)
        }
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        val pendingIntent = PendingIntent.getBroadcast(context, requestCode, intent, flags)
        runCatching {
            val canExact = Build.VERSION.SDK_INT < Build.VERSION_CODES.S || alarmManager.canScheduleExactAlarms()
            if (canExact) {
                alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pendingIntent)
            } else {
                alarmManager.setWindow(AlarmManager.RTC_WAKEUP, triggerAtMillis, 60_000L, pendingIntent)
            }
        }.onFailure {
            runCatching {
                alarmManager.setWindow(AlarmManager.RTC_WAKEUP, triggerAtMillis, 120_000L, pendingIntent)
            }
        }
    }

    private fun cancelAlarm(context: Context, requestCode: Int) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val intent = Intent(context, PanchangReminderReceiver::class.java)
        val flags = PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        val pendingIntent = PendingIntent.getBroadcast(context, requestCode, intent, flags) ?: return
        runCatching { alarmManager.cancel(pendingIntent) }
        runCatching { pendingIntent.cancel() }
    }

    internal fun ensureNotificationChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            val channel = NotificationChannel(
                CHANNEL_ID,
                context.getString(R.string.panchang_reminder_channel_name),
                NotificationManager.IMPORTANCE_DEFAULT,
            ).apply {
                description = context.getString(R.string.panchang_reminder_channel_desc)
            }
            manager.createNotificationChannel(channel)
        }
    }

    internal fun showReminderNotification(
        context: Context,
        notifId: Int,
        title: String,
        body: String,
    ) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) return
        }
        ensureNotificationChannel(context)
        val launchIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val contentIntent = PendingIntent.getActivity(
            context,
            notifId,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification_compass)
            .setContentTitle(title)
            .setContentText(body)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .setContentIntent(contentIntent)
            .build()
        runCatching {
            NotificationManagerCompat.from(context).notify(notifId, notification)
        }
    }

    private fun prayerLabel(context: Context, name: PrayerName): String = when (name) {
        PrayerName.FAJR -> context.getString(R.string.namaz_fajr)
        PrayerName.SUNRISE -> context.getString(R.string.namaz_sunrise)
        PrayerName.DHUHR -> context.getString(R.string.namaz_dhuhr)
        PrayerName.ASR -> context.getString(R.string.namaz_asr)
        PrayerName.MAGHRIB -> context.getString(R.string.namaz_maghrib)
        PrayerName.ISHA -> context.getString(R.string.namaz_isha)
    }
}

class PanchangReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val title = intent.getStringExtra(PanchangReminderScheduler.EXTRA_TITLE).orEmpty()
        val body = intent.getStringExtra(PanchangReminderScheduler.EXTRA_BODY).orEmpty()
        val notifId = intent.getIntExtra(PanchangReminderScheduler.EXTRA_NOTIF_ID, 4201)
        if (title.isNotBlank() && body.isNotBlank()) {
            PanchangReminderScheduler.showReminderNotification(context, notifId, title, body)
        }
        val pendingResult = goAsync()
        PanchangReminderScheduler.rescheduleFromStoredState(context) {
            runCatching { pendingResult?.finish() }
        }
    }
}
