package com.compass.app.location

import androidx.compose.runtime.Immutable
import com.compass.app.utils.BacktrackAutoStop
import com.compass.app.utils.BacktrackPoint
import com.compass.app.utils.BacktrackRecorder
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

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
@Immutable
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
@Immutable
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
    private val sharedTrackRecorder = com.compass.app.core.track.TrackRecorder()

    private var spacingMeters: Float = BacktrackRecorder.DEFAULT_SPACING_METERS
    private var minAccuracyMeters: Float = BacktrackRecorder.DEFAULT_MIN_ACCURACY_METERS
    private var autoStop: BacktrackAutoStop = BacktrackAutoStop.NEVER

    private val _recordingSnapshot = MutableStateFlow(BacktrackRecordingSnapshot())
    val recordingSnapshot: StateFlow<BacktrackRecordingSnapshot> = _recordingSnapshot.asStateFlow()

    private val _stoppedUnkeptSession = MutableStateFlow<StoppedBacktrackSession?>(null)
    val stoppedUnkeptSession: StateFlow<StoppedBacktrackSession?> = _stoppedUnkeptSession.asStateFlow()

    val trackRecorder: com.compass.app.core.track.TrackRecorder
        get() = sharedTrackRecorder

    fun updateSettings(
        spacingMeters: Float,
        minAccuracyMeters: Float,
        autoStop: BacktrackAutoStop,
    ) {
        synchronized(lock) {
            this.spacingMeters = spacingMeters
            this.minAccuracyMeters = minAccuracyMeters
            this.autoStop = autoStop
            sharedTrackRecorder.updateConfig(spacingMeters, minAccuracyMeters)
        }
    }

    fun getAutoStopSetting(): BacktrackAutoStop = synchronized(lock) { autoStop }

    fun beginSession(wallNowMillis: Long = System.currentTimeMillis()) {
        synchronized(lock) {
            sharedTrackRecorder.reset()
            sharedTrackRecorder.updateConfig(spacingMeters, minAccuracyMeters)
            sharedTrackRecorder.start(wallNowMillis)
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
                sharedTrackRecorder.reset()
                sharedTrackRecorder.updateConfig(spacingMeters, minAccuracyMeters)
                sharedTrackRecorder.start(wallNowMillis)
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
        speedMetersPerSecond: Float? = null,
        speedAccuracyMetersPerSecond: Float? = null,
    ) {
        synchronized(lock) {
            val current = _recordingSnapshot.value
            if (!current.isRecording) return

            val snap = sharedTrackRecorder.onFix(
                com.compass.app.utils.TripFix(
                    latitude = latitude,
                    longitude = longitude,
                    accuracyMeters = accuracyMeters,
                    speedMetersPerSecond = speedMetersPerSecond,
                    speedAccuracyMetersPerSecond = speedAccuracyMetersPerSecond,
                    timestampMillis = timestampMillis,
                ),
            )
            val pointsSnapshot = snap.breadcrumbs
            val startWall = current.startedAtWallMillis ?: wallNowMillis
            _recordingSnapshot.value = current.copy(
                elapsedMillis = (wallNowMillis - startWall).coerceAtLeast(current.elapsedMillis),
                points = pointsSnapshot,
                distanceMeters = snap.distanceMeters,
                latestAccuracyMeters = accuracyMeters?.takeIf { it.isFinite() && it > 0f }
                    ?: snap.latestAccuracyMeters,
                hitMaxPointsLimit = snap.hitMaxPointsLimit,
            )
        }
    }

    fun onTick(wallNowMillis: Long = System.currentTimeMillis()): Long {
        synchronized(lock) {
            val current = _recordingSnapshot.value
            if (!current.isRecording) return 0L
            sharedTrackRecorder.onTick(wallNowMillis)
            val startWall = current.startedAtWallMillis ?: wallNowMillis
            val elapsed = (wallNowMillis - startWall).coerceAtLeast(current.elapsedMillis)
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
            val snap = sharedTrackRecorder.currentSnapshot
            val capturedPoints = snap.breadcrumbs
            val capturedDistance = snap.distanceMeters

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

            sharedTrackRecorder.reset()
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
            sharedTrackRecorder.reset()
            _stoppedUnkeptSession.value = null
            _recordingSnapshot.value = BacktrackRecordingSnapshot()
        }
    }
}
