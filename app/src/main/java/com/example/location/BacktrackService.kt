package com.example.location

import android.annotation.SuppressLint
import android.app.ForegroundServiceStartNotAllowedException
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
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
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import androidx.core.location.LocationListenerCompat
import androidx.core.location.LocationManagerCompat
import androidx.core.location.LocationRequestCompat
import com.example.MainActivity
import com.example.R
import com.example.utils.AppErrorReporter
import com.example.utils.BacktrackAutoStop
import com.example.utils.BacktrackPoint
import com.example.utils.BacktrackRecorder
import com.example.utils.PermissionManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

enum class BacktrackStopReason {
    NONE,
    USER_STOPPED,
    AUTO_STOPPED,
    PERMISSION_REVOKED,
    LOCATION_DISABLED,
    SERVICE_UNAVAILABLE,
    SYSTEM_STOPPED,
}

/**
 * Live in-memory recording snapshot shared between [BacktrackService] and the Compose UI.
 * Breadcrumbs remain strictly in RAM until the user explicitly chooses "Keep encrypted".
 */
data class BacktrackRecordingSnapshot(
    val isRecording: Boolean = false,
    val startedAtElapsedMillis: Long? = null,
    val startedAtWallMillis: Long? = null,
    val elapsedMillis: Long = 0L,
    val points: List<BacktrackPoint> = emptyList(),
    val distanceMeters: Double = 0.0,
    val latestAccuracyMeters: Float? = null,
    val hitMaxPointsLimit: Boolean = false,
    val lastStopReason: BacktrackStopReason = BacktrackStopReason.NONE,
)

/**
 * Unsaved completed recording held in memory so the user can inspect, guide along it,
 * save it encrypted, or discard it — even if the service stopped due to auto-stop,
 * GPS being turned off, permission revocation, or OS termination.
 */
data class StoppedBacktrackSession(
    val points: List<BacktrackPoint>,
    val distanceMeters: Double,
    val durationMillis: Long,
    val createdAtWallMillis: Long,
    val stopReason: BacktrackStopReason,
)

/**
 * Process-scoped thread-safe coordinator keeping active Backtrack breadcrumbs solely in memory
 * while recording via [BacktrackService]. Zero coordinates or labels are ever logged.
 */
object BacktrackSessionManager {

    private val lock = Any()
    private val recorder = BacktrackRecorder()

    private var spacingMeters: Float = BacktrackRecorder.DEFAULT_SPACING_METERS
    private var minAccuracyMeters: Float = BacktrackRecorder.DEFAULT_MIN_ACCURACY_METERS
    private var autoStop: BacktrackAutoStop = BacktrackAutoStop.NEVER

    private val _recordingSnapshot = MutableStateFlow(BacktrackRecordingSnapshot())
    val recordingSnapshot: StateFlow<BacktrackRecordingSnapshot> = _recordingSnapshot.asStateFlow()

    private val _stoppedUnkeptSession = MutableStateFlow<StoppedBacktrackSession?>(null)
    val stoppedUnkeptSession: StateFlow<StoppedBacktrackSession?> = _stoppedUnkeptSession.asStateFlow()

    fun updateSettings(
        spacingMeters: Float,
        minAccuracyMeters: Float,
        autoStop: BacktrackAutoStop,
    ) {
        synchronized(lock) {
            this.spacingMeters = spacingMeters
            this.minAccuracyMeters = minAccuracyMeters
            this.autoStop = autoStop
            recorder.updateConfig(spacingMeters, minAccuracyMeters)
        }
    }

    fun getAutoStopSetting(): BacktrackAutoStop = synchronized(lock) { autoStop }

    fun beginSession(wallNowMillis: Long = System.currentTimeMillis()) {
        synchronized(lock) {
            recorder.reset()
            recorder.updateConfig(spacingMeters, minAccuracyMeters)
            _stoppedUnkeptSession.value = null
            _recordingSnapshot.value = BacktrackRecordingSnapshot(
                isRecording = true,
                startedAtElapsedMillis = wallNowMillis,
                startedAtWallMillis = wallNowMillis,
                elapsedMillis = 0L,
                points = emptyList(),
                distanceMeters = 0.0,
                latestAccuracyMeters = null,
                hitMaxPointsLimit = false,
                lastStopReason = BacktrackStopReason.NONE,
            )
        }
    }

    fun ensureSessionActive(wallNowMillis: Long = System.currentTimeMillis()) {
        synchronized(lock) {
            if (!_recordingSnapshot.value.isRecording) {
                recorder.reset()
                recorder.updateConfig(spacingMeters, minAccuracyMeters)
                _stoppedUnkeptSession.value = null
                _recordingSnapshot.value = BacktrackRecordingSnapshot(
                    isRecording = true,
                    startedAtElapsedMillis = wallNowMillis,
                    startedAtWallMillis = wallNowMillis,
                    elapsedMillis = 0L,
                    points = emptyList(),
                    distanceMeters = 0.0,
                    latestAccuracyMeters = null,
                    hitMaxPointsLimit = false,
                    lastStopReason = BacktrackStopReason.NONE,
                )
            }
        }
    }

    fun onLocationFix(
        latitude: Double,
        longitude: Double,
        accuracyMeters: Float?,
        timestampMillis: Long,
        wallNowMillis: Long = System.currentTimeMillis(),
    ) {
        synchronized(lock) {
            val current = _recordingSnapshot.value
            if (!current.isRecording) return

            recorder.recordFix(
                latitude = latitude,
                longitude = longitude,
                accuracyMeters = accuracyMeters,
                timestampMillis = timestampMillis,
            )
            val pointsSnapshot = recorder.points
            val startWall = current.startedAtWallMillis ?: wallNowMillis
            _recordingSnapshot.value = current.copy(
                elapsedMillis = (wallNowMillis - startWall).coerceAtLeast(current.elapsedMillis),
                points = pointsSnapshot,
                distanceMeters = recorder.distanceMeters,
                latestAccuracyMeters = accuracyMeters?.takeIf { it.isFinite() && it > 0f }
                    ?: recorder.lastAccuracyMeters,
                hitMaxPointsLimit = pointsSnapshot.size >= BacktrackRecorder.MAX_POINTS,
            )
        }
    }

    fun onTick(wallNowMillis: Long = System.currentTimeMillis()): Long {
        synchronized(lock) {
            val current = _recordingSnapshot.value
            if (!current.isRecording) return 0L
            val startWall = current.startedAtWallMillis ?: wallNowMillis
            val elapsed = (wallNowMillis - startWall).coerceAtLeast(0L)
            if (elapsed != current.elapsedMillis) {
                _recordingSnapshot.value = current.copy(elapsedMillis = elapsed)
            }
            return elapsed
        }
    }

    /**
     * Ends an active recording session and preserves any captured breadcrumbs inside
     * [stoppedUnkeptSession] in RAM so the user can Keep (encrypted) or Discard.
     */
    fun finishSession(
        reason: BacktrackStopReason,
        wallNowMillis: Long = System.currentTimeMillis(),
    ) {
        synchronized(lock) {
            val current = _recordingSnapshot.value
            if (!current.isRecording) {
                if (reason != BacktrackStopReason.NONE && current.lastStopReason == BacktrackStopReason.NONE) {
                    _recordingSnapshot.value = current.copy(lastStopReason = reason)
                }
                return
            }

            val startWall = current.startedAtWallMillis ?: wallNowMillis
            val duration = (wallNowMillis - startWall).coerceAtLeast(current.elapsedMillis)
            val capturedPoints = recorder.points
            val capturedDistance = recorder.distanceMeters

            if (capturedPoints.isNotEmpty()) {
                _stoppedUnkeptSession.value = StoppedBacktrackSession(
                    points = capturedPoints,
                    distanceMeters = capturedDistance,
                    durationMillis = duration,
                    createdAtWallMillis = wallNowMillis,
                    stopReason = reason,
                )
            } else {
                _stoppedUnkeptSession.value = null
            }

            recorder.reset()
            _recordingSnapshot.value = BacktrackRecordingSnapshot(
                isRecording = false,
                startedAtElapsedMillis = null,
                startedAtWallMillis = null,
                elapsedMillis = 0L,
                points = emptyList(),
                distanceMeters = 0.0,
                latestAccuracyMeters = null,
                hitMaxPointsLimit = false,
                lastStopReason = reason,
            )
        }
    }

    fun clearUnkeptSession() {
        synchronized(lock) {
            _stoppedUnkeptSession.value = null
            _recordingSnapshot.value = _recordingSnapshot.value.copy(
                lastStopReason = BacktrackStopReason.NONE,
            )
        }
    }

    fun clearStopReasonNotice() {
        synchronized(lock) {
            _recordingSnapshot.value = _recordingSnapshot.value.copy(
                lastStopReason = BacktrackStopReason.NONE,
            )
        }
    }

    fun clearAllInMemoryState() {
        synchronized(lock) {
            recorder.reset()
            _stoppedUnkeptSession.value = null
            _recordingSnapshot.value = BacktrackRecordingSnapshot()
        }
    }
}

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
        createNotificationChannel()
        BacktrackSessionManager.ensureSessionActive()

        val notification = buildNotification()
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

        val gpsEnabled = runCatching {
            fineGranted && lm.isProviderEnabled(LocationManager.GPS_PROVIDER)
        }.getOrDefault(false)
        val networkEnabled = runCatching {
            (fineGranted || coarseGranted) && lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER)
        }.getOrDefault(false)

        if (!gpsEnabled && !networkEnabled) {
            return false
        }

        seedLastKnownFixIfRecent(lm, fineGranted, coarseGranted)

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
    ) {
        val nowWall = System.currentTimeMillis()
        val gps = if (fineGranted) {
            runCatching { lm.getLastKnownLocation(LocationManager.GPS_PROVIDER) }.getOrNull()
        } else {
            null
        }
        val net = if (fineGranted || coarseGranted) {
            runCatching { lm.getLastKnownLocation(LocationManager.NETWORK_PROVIDER) }.getOrNull()
        } else {
            null
        }
        val best = when {
            gps != null && net != null -> if (gps.time >= net.time) gps else net
            gps != null -> gps
            else -> net
        } ?: return
        // Only seed if the cached fix is fresh (within 15 s)
        if ((nowWall - best.time) in 0L..15_000L) {
            handleIncomingLocation(best)
        }
    }

    private fun handleIncomingLocation(location: Location) {
        val lat = location.latitude
        val lon = location.longitude
        if (!lat.isFinite() || !lon.isFinite()) return
        val acc = if (location.hasAccuracy() && location.accuracy.isFinite()) location.accuracy else null
        BacktrackSessionManager.onLocationFix(
            latitude = lat,
            longitude = lon,
            accuracyMeters = acc,
            timestampMillis = location.time.takeIf { it > 0L } ?: System.currentTimeMillis(),
        )
    }

    private fun startMonitorLoop() {
        monitorJob?.cancel()
        monitorJob = serviceScope.launch {
            while (true) {
                delay(1_000L)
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
        val netOk = (fine || coarse) &&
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
            runCatching { LocationManagerCompat.removeUpdates(lm, listener) }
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

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = applicationContext.getSystemService(NotificationManager::class.java) ?: return
            val channel = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.backtrack_notification_channel_name),
                NotificationManager.IMPORTANCE_LOW,
            ).apply {
                description = getString(R.string.backtrack_notification_channel_desc)
                setShowBadge(false)
            }
            manager.createNotificationChannel(channel)
        }
    }

    private fun buildNotification(): Notification {
        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val openPendingIntent = PendingIntent.getActivity(
            this,
            0,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val stopIntent = Intent(this, BacktrackService::class.java).apply {
            action = ACTION_STOP
        }
        val stopPendingIntent = PendingIntent.getService(
            this,
            1,
            stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification_backtrack)
            .setContentTitle(getString(R.string.app_name))
            .setContentText(getString(R.string.backtrack_notification_text))
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setCategory(NotificationCompat.CATEGORY_NAVIGATION)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setContentIntent(openPendingIntent)
            .addAction(
                0,
                getString(R.string.backtrack_stop_button),
                stopPendingIntent,
            )
            .addAction(
                0,
                getString(R.string.backtrack_open_button),
                openPendingIntent,
            )
            .build()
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
        const val ACTION_START = "com.example.action.BACKTRACK_START"
        const val ACTION_STOP = "com.example.action.BACKTRACK_STOP"

        private const val BACKTRACK_LOCATION_INTERVAL_MS = 2_000L
        private const val MAX_WAKELOCK_TIMEOUT_MS = (12L * 3_600_000L) + 300_000L
        private const val WAKE_LOCK_TAG = "com.example:BacktrackWakeLock"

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
                // If service is not currently running, ensure session ends cleanly in memory
                BacktrackSessionManager.finishSession(BacktrackStopReason.USER_STOPPED)
            }
        }
    }
}
