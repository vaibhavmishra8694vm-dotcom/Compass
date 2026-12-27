package com.compass.app.location

import android.annotation.SuppressLint
import android.app.ForegroundServiceStartNotAllowedException
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Build
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import androidx.core.location.LocationListenerCompat
import androidx.core.location.LocationManagerCompat
import androidx.core.location.LocationRequestCompat
import com.compass.app.utils.AppErrorReporter
import com.compass.app.utils.PermissionManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Foreground location service for recording offline Backtrack breadcrumb paths reliably while
 * the screen is off.
 *
 * - Uses Android's offline [LocationManager] / [LocationManagerCompat] only (zero Play Services).
 * - Started strictly by explicit user tap on "Start" while the app is visible.
 * - Exposes "Stop" and "Open" PendingIntent actions in an ongoing low-importance notification.
 * - Handles permission revocation, location provider disabled, auto-stop timeouts, and OS stop
 *   gracefully while preserving any recorded points in RAM.
 */
class BacktrackService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var monitorJob: Job? = null
    private var locationManager: LocationManager? = null
    private val registeredListeners = mutableListOf<LocationListenerCompat>()
    private var wakeLock: PowerManager.WakeLock? = null
    private var stopHandled = false
    @Volatile
    private var allowNetworkProvider = true

    override fun onCreate() {
        super.onCreate()
        serviceScope.launch {
            runCatching {
                com.compass.app.AppContainer.getInstance(applicationContext)
                    .settingsRepository.settingsFlow.collect { s ->
                        val nextAllow =
                            s.locationSourceMode == com.compass.app.core.location.LocationSourceMode.AUTOMATIC
                        val changed = nextAllow != allowNetworkProvider
                        allowNetworkProvider = nextAllow
                        if (changed && registeredListeners.isNotEmpty() && !stopHandled) {
                            registerLocationListeners()
                        }
                    }
            }
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                stopHandled = true
                stopRecordingAndSelf(BacktrackStopReason.USER_STOPPED)
                return START_NOT_STICKY
            }

            ACTION_START, null -> {
                if (!PermissionManager.isAnyLocationGranted(applicationContext)) {
                    stopHandled = true
                    BacktrackSessionManager.finishSession(BacktrackStopReason.PERMISSION_REVOKED)
                    stopSelfSafely()
                    return START_NOT_STICKY
                }
                startForegroundAndLocationUpdates()
                return START_NOT_STICKY
            }

            else -> return START_NOT_STICKY
        }
    }

    private fun startForegroundAndLocationUpdates() {
        stopHandled = false
        BacktrackNotificationHelper.ensureNotificationChannel(this)
        BacktrackSessionManager.ensureSessionActive()

        val notification = BacktrackNotificationHelper.buildRecordingNotification(this)
        val foregroundStarted = try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                ServiceCompat.startForeground(
                    this,
                    NOTIFICATION_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION,
                )
            } else {
                startForeground(NOTIFICATION_ID, notification)
            }
            true
        } catch (err: SecurityException) {
            AppErrorReporter.recordError("BacktrackForegroundPerm", err)
            false
        } catch (err: Throwable) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                err is ForegroundServiceStartNotAllowedException
            ) {
                AppErrorReporter.recordError("BacktrackForegroundBlocked", err)
            } else {
                AppErrorReporter.recordError("BacktrackForegroundStart", err)
            }
            false
        }

        if (!foregroundStarted) {
            stopHandled = true
            BacktrackSessionManager.finishSession(BacktrackStopReason.SERVICE_UNAVAILABLE)
            stopSelfSafely()
            return
        }

        acquireBoundedWakeLock()
        if (!registerLocationListeners()) {
            stopHandled = true
            stopRecordingAndSelf(BacktrackStopReason.LOCATION_DISABLED)
            return
        }
        startMonitorLoop()
    }

    private fun registerLocationListeners(): Boolean {
        unregisterLocationListeners()

        val lm = runCatching {
            applicationContext.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
        }.onFailure { err ->
            AppErrorReporter.recordError("BacktrackLocService", err)
        }.getOrNull() ?: return false
        locationManager = lm

        val fineGranted = PermissionManager.isFineLocationGranted(applicationContext)
        val coarseGranted = PermissionManager.isCoarseLocationGranted(applicationContext)
        if (!fineGranted && !coarseGranted) return false

        val allowNetwork = isNetworkProviderAllowed()
        val gpsEnabled = runCatching {
            fineGranted && lm.isProviderEnabled(LocationManager.GPS_PROVIDER)
        }.getOrDefault(false)
        val networkEnabled = allowNetwork && runCatching {
            (fineGranted || coarseGranted) && lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER)
        }.getOrDefault(false)

        if (!gpsEnabled && !networkEnabled) {
            return false
        }

        seedLastKnownFixIfRecent(lm, fineGranted, coarseGranted, allowNetwork)

        val request = LocationRequestCompat.Builder(BACKTRACK_LOCATION_INTERVAL_MS)
            .setQuality(LocationRequestCompat.QUALITY_HIGH_ACCURACY)
            .setMinUpdateIntervalMillis(BACKTRACK_LOCATION_INTERVAL_MS)
            .setMinUpdateDistanceMeters(0f)
            .build()

        fun createListener(): LocationListenerCompat = object : LocationListenerCompat {
            override fun onLocationChanged(location: Location) {
                handleIncomingLocation(location)
            }

            override fun onLocationChanged(locations: MutableList<Location>) {
                locations.forEach(::handleIncomingLocation)
            }

            override fun onProviderEnabled(provider: String) = Unit

            override fun onProviderDisabled(provider: String) {
                val stillHasProvider = hasEnabledPermittedProvider(lm)
                if (!stillHasProvider && !stopHandled) {
                    stopHandled = true
                    stopRecordingAndSelf(BacktrackStopReason.LOCATION_DISABLED)
                }
            }
        }

        if (gpsEnabled) {
            registerProvider(lm, LocationManager.GPS_PROVIDER, request, createListener())
        }
        if (networkEnabled) {
            registerProvider(lm, LocationManager.NETWORK_PROVIDER, request, createListener())
        }

        return registeredListeners.isNotEmpty()
    }

    private fun isNetworkProviderAllowed(): Boolean = allowNetworkProvider

    @SuppressLint("MissingPermission")
    private fun registerProvider(
        lm: LocationManager,
        provider: String,
        request: LocationRequestCompat,
        listener: LocationListenerCompat,
    ) {
        try {
            LocationManagerCompat.requestLocationUpdates(
                lm,
                provider,
                request,
                listener,
                Looper.getMainLooper(),
            )
            registeredListeners.add(listener)
        } catch (sec: SecurityException) {
            AppErrorReporter.recordError("BacktrackPerm_$provider", sec)
        } catch (err: Throwable) {
            try {
                lm.requestLocationUpdates(
                    provider,
                    BACKTRACK_LOCATION_INTERVAL_MS,
                    0f,
                    listener as LocationListener,
                    Looper.getMainLooper(),
                )
                registeredListeners.add(listener)
            } catch (inner: Throwable) {
                AppErrorReporter.recordError("BacktrackReg_$provider", inner)
            }
        }
    }

    @SuppressLint("MissingPermission")
    private fun seedLastKnownFixIfRecent(
        lm: LocationManager,
        fineGranted: Boolean,
        coarseGranted: Boolean,
        allowNetwork: Boolean,
    ) {
        val nowWall = System.currentTimeMillis()
        val gps = if (fineGranted) {
            runCatching { lm.getLastKnownLocation(LocationManager.GPS_PROVIDER) }.getOrNull()
        } else {
            null
        }
        val net = if (allowNetwork && (fineGranted || coarseGranted)) {
            runCatching { lm.getLastKnownLocation(LocationManager.NETWORK_PROVIDER) }.getOrNull()
        } else {
            null
        }
        val best = when {
            gps != null && net != null -> {
                val gpsAcc = if (gps.hasAccuracy()) gps.accuracy else Float.MAX_VALUE
                val netAcc = if (net.hasAccuracy()) net.accuracy else Float.MAX_VALUE
                if (gpsAcc <= netAcc || (nowWall - gps.time) in 0L..MAX_SEED_FIX_AGE_MS) gps else net
            }
            gps != null -> gps
            else -> net
        } ?: return
        // Only seed if the cached fix is fresh (within 15 s)
        if ((nowWall - best.time) in 0L..MAX_SEED_FIX_AGE_MS) {
            handleIncomingLocation(best)
        }
    }

    private fun handleIncomingLocation(location: Location) {
        val lat = location.latitude
        val lon = location.longitude
        if (!lat.isFinite() || !lon.isFinite()) return
        val acc = if (location.hasAccuracy() && location.accuracy.isFinite()) location.accuracy else null
        val alt = if (location.hasAltitude() && location.altitude.isFinite()) location.altitude else null
        val spd = if (location.hasSpeed() && location.speed.isFinite()) location.speed else null
        val spdAcc = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            location.hasSpeedAccuracy() &&
            location.speedAccuracyMetersPerSecond.isFinite()
        ) {
            location.speedAccuracyMetersPerSecond
        } else {
            null
        }
        val mslAlt = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE &&
            location.hasMslAltitude() &&
            location.mslAltitudeMeters.isFinite()
        ) {
            location.mslAltitudeMeters
        } else {
            null
        }
        val ts = location.time.takeIf { it > 0L } ?: System.currentTimeMillis()
        BacktrackSessionManager.onLocationFix(
            latitude = lat,
            longitude = lon,
            accuracyMeters = acc,
            timestampMillis = ts,
            speedMetersPerSecond = spd,
            speedAccuracyMetersPerSecond = spdAcc,
        )
        runCatching {
            com.compass.app.AppContainer.getInstance(applicationContext).locationRepository.ingestLiveFix(
                latitude = lat,
                longitude = lon,
                altitudeMeters = alt,
                mslAltitudeMeters = mslAlt,
                accuracyMeters = acc,
                timestampMillis = ts,
                speedMetersPerSecond = spd,
                speedAccuracyMetersPerSecond = spdAcc,
            )
        }
    }

    private fun startMonitorLoop() {
        monitorJob?.cancel()
        monitorJob = serviceScope.launch {
            while (true) {
                delay(MONITOR_TICK_INTERVAL_MS)
                if (stopHandled) break

                if (!PermissionManager.isAnyLocationGranted(applicationContext)) {
                    stopHandled = true
                    stopRecordingAndSelf(BacktrackStopReason.PERMISSION_REVOKED)
                    break
                }

                val lm = locationManager
                if (lm != null && !hasEnabledPermittedProvider(lm)) {
                    stopHandled = true
                    stopRecordingAndSelf(BacktrackStopReason.LOCATION_DISABLED)
                    break
                }

                val elapsed = BacktrackSessionManager.onTick()
                val autoStopMs = BacktrackSessionManager.getAutoStopSetting().durationMs
                if (autoStopMs != null && elapsed >= autoStopMs) {
                    stopHandled = true
                    stopRecordingAndSelf(BacktrackStopReason.AUTO_STOPPED)
                    break
                }
            }
        }
    }

    private fun hasEnabledPermittedProvider(lm: LocationManager): Boolean {
        val fine = PermissionManager.isFineLocationGranted(applicationContext)
        val coarse = PermissionManager.isCoarseLocationGranted(applicationContext)
        val gpsOk = fine && runCatching { lm.isProviderEnabled(LocationManager.GPS_PROVIDER) }.getOrDefault(false)
        val netOk = isNetworkProviderAllowed() && (fine || coarse) &&
            runCatching { lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER) }.getOrDefault(false)
        return gpsOk || netOk
    }

    private fun stopRecordingAndSelf(reason: BacktrackStopReason) {
        monitorJob?.cancel()
        monitorJob = null
        unregisterLocationListeners()
        releaseWakeLock()
        BacktrackSessionManager.finishSession(reason)
        stopForegroundCompat()
        stopSelfSafely()
    }

    private fun unregisterLocationListeners() {
        val lm = locationManager ?: return
        registeredListeners.forEach { listener ->
            try {
                LocationManagerCompat.removeUpdates(lm, listener)
            } catch (_: SecurityException) {
                // Permission may have been revoked before teardown
            } catch (err: Throwable) {
                AppErrorReporter.recordError("BacktrackUnregister", err)
            }
        }
        registeredListeners.clear()
    }

    @SuppressLint("WakelockTimeout")
    private fun acquireBoundedWakeLock() {
        releaseWakeLock()
        runCatching {
            val pm = applicationContext.getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return
            val wl = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, WAKE_LOCK_TAG)
            wl.setReferenceCounted(false)
            // Bound wake lock strictly to 12 hours + 5 minutes so a killed service cannot leak battery
            wl.acquire(MAX_WAKELOCK_TIMEOUT_MS)
            wakeLock = wl
        }.onFailure { err ->
            AppErrorReporter.recordError("BacktrackWakeLock", err)
        }
    }

    private fun releaseWakeLock() {
        val wl = wakeLock ?: return
        wakeLock = null
        runCatching {
            if (wl.isHeld) {
                wl.release()
            }
        }
    }

    private fun stopForegroundCompat() {
        runCatching {
            ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        }
    }

    private fun stopSelfSafely() {
        runCatching { stopSelf() }
    }

    override fun onDestroy() {
        if (!stopHandled) {
            stopHandled = true
            BacktrackSessionManager.finishSession(BacktrackStopReason.SYSTEM_STOPPED)
        }
        monitorJob?.cancel()
        unregisterLocationListeners()
        releaseWakeLock()
        serviceScope.cancel()
        super.onDestroy()
    }

    companion object {
        const val CHANNEL_ID = "backtrack_recording"
        const val NOTIFICATION_ID = 4201
        const val ACTION_START = "com.compass.app.action.BACKTRACK_START"
        const val ACTION_STOP = "com.compass.app.action.BACKTRACK_STOP"

        private const val BACKTRACK_LOCATION_INTERVAL_MS = 2_000L
        private const val MONITOR_TICK_INTERVAL_MS = 1_000L
        private const val MAX_SEED_FIX_AGE_MS = 15_000L
        private const val MAX_WAKELOCK_TIMEOUT_MS = (12L * 3_600_000L) + 300_000L
        private const val WAKE_LOCK_TAG = "com.compass.app:BacktrackWakeLock"

        fun start(context: Context): Boolean {
            if (!PermissionManager.isAnyLocationGranted(context)) {
                return false
            }
            val intent = Intent(context, BacktrackService::class.java).apply {
                action = ACTION_START
            }
            return try {
                BacktrackSessionManager.beginSession()
                ContextCompat.startForegroundService(context, intent)
                true
            } catch (err: Throwable) {
                BacktrackSessionManager.finishSession(BacktrackStopReason.SERVICE_UNAVAILABLE)
                AppErrorReporter.recordError("BacktrackStartService", err)
                false
            }
        }

        fun stop(context: Context) {
            val intent = Intent(context, BacktrackService::class.java).apply {
                action = ACTION_STOP
            }
            val dispatched = runCatching {
                context.startService(intent) != null
            }.getOrDefault(false)
            if (!dispatched) {
                runCatching { context.stopService(Intent(context, BacktrackService::class.java)) }
                BacktrackSessionManager.finishSession(BacktrackStopReason.USER_STOPPED)
            }
        }
    }
}
