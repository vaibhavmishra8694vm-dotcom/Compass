package com.compass.app.ui.backtrack

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.compass.app.data.AppSettings
import com.compass.app.data.BacktrackLoadState
import com.compass.app.data.BacktrackPath
import com.compass.app.data.BacktrackPathValidator
import com.compass.app.data.BacktrackRepository
import com.compass.app.data.SaveBacktrackPathResult
import com.compass.app.data.SettingsRepository
import com.compass.app.location.BacktrackRecordingSnapshot
import com.compass.app.location.BacktrackSessionManager
import com.compass.app.location.LocationStatus
import com.compass.app.location.StoppedBacktrackSession
import com.compass.app.utils.AppErrorReporter
import com.compass.app.utils.BacktrackGuidance
import com.compass.app.utils.BacktrackGuide
import com.compass.app.utils.BacktrackPoint
import com.compass.app.utils.BacktrackReturnMode
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

@Immutable
data class BacktrackGuideSessionState(
    val sourceId: String?,
    val name: String,
    val points: List<BacktrackPoint>,
    val returnMode: BacktrackReturnMode,
    val currentTargetIndex: Int,
    val guidance: BacktrackGuidance?,
    val waypointReachedEventCount: Int = 0,
    val arrivedEventCount: Int = 0,
)

@Immutable
data class BacktrackPendingSaveFullPrompt(
    val proposedName: String,
    val oldestExistingPath: BacktrackPath,
)

/**
 * Feature state holder for Backtrack breadcrumb return-path guidance and encrypted path storage.
 */
class BacktrackStateHolder(
    private val backtrackRepository: BacktrackRepository,
    private val defaultReturnModeProvider: () -> BacktrackReturnMode,
    private val scope: CoroutineScope,
) {
    val backtrackPathsState: StateFlow<BacktrackLoadState> = backtrackRepository.pathsState
    val backtrackRecordingSnapshot: StateFlow<BacktrackRecordingSnapshot> =
        BacktrackSessionManager.recordingSnapshot
    val stoppedBacktrackSession: StateFlow<StoppedBacktrackSession?> =
        BacktrackSessionManager.stoppedUnkeptSession

    private val _backtrackGuideState = MutableStateFlow<BacktrackGuideSessionState?>(null)
    val backtrackGuideState: StateFlow<BacktrackGuideSessionState?> = _backtrackGuideState.asStateFlow()

    private val _backtrackSaveFullPrompt = MutableStateFlow<BacktrackPendingSaveFullPrompt?>(null)
    val backtrackSaveFullPrompt: StateFlow<BacktrackPendingSaveFullPrompt?> =
        _backtrackSaveFullPrompt.asStateFlow()

    private var latestGrantedLocation: LocationStatus.Granted? = null

    fun startBacktrackGuide(
        points: List<BacktrackPoint>,
        pathName: String,
        sourceId: String? = null,
        returnMode: BacktrackReturnMode = defaultReturnModeProvider(),
    ) {
        if (points.isEmpty()) return
        val bounded = points.take(BacktrackPathValidator.MAX_POINTS_PER_PATH)
        val initialIdx = BacktrackGuide.initialTargetIndex(bounded, returnMode)
        val loc = latestGrantedLocation
        val initialGuidance = loc?.let {
            BacktrackGuide.computeGuidance(
                currentLatitude = it.latitude,
                currentLongitude = it.longitude,
                currentAccuracyMeters = it.accuracyMeters,
                breadcrumbs = bounded,
                currentTargetIndex = initialIdx,
                returnMode = returnMode,
            )
        }
        _backtrackGuideState.value = BacktrackGuideSessionState(
            sourceId = sourceId,
            name = BacktrackPathValidator.sanitizeName(pathName).ifEmpty { DEFAULT_TRAIL_NAME },
            points = bounded,
            returnMode = returnMode,
            currentTargetIndex = initialGuidance?.targetIndex ?: initialIdx,
            guidance = initialGuidance,
        )
    }

    fun startBacktrackGuideFromPath(
        path: BacktrackPath,
        returnMode: BacktrackReturnMode = defaultReturnModeProvider(),
    ) {
        startBacktrackGuide(
            points = path.points,
            pathName = path.name,
            sourceId = path.id,
            returnMode = returnMode,
        )
    }

    fun startBacktrackGuideFromUnkept(
        defaultLabel: String = DEFAULT_CURRENT_TRAIL_NAME,
        returnMode: BacktrackReturnMode = defaultReturnModeProvider(),
    ) {
        val unkept = BacktrackSessionManager.stoppedUnkeptSession.value ?: return
        startBacktrackGuide(
            points = unkept.points,
            pathName = defaultLabel,
            sourceId = null,
            returnMode = returnMode,
        )
    }

    fun setBacktrackReturnMode(mode: BacktrackReturnMode) {
        val current = _backtrackGuideState.value ?: return
        if (current.returnMode == mode) return
        val newTargetIdx = BacktrackGuide.initialTargetIndex(current.points, mode)
        val loc = latestGrantedLocation
        val updatedGuidance = loc?.let {
            BacktrackGuide.computeGuidance(
                currentLatitude = it.latitude,
                currentLongitude = it.longitude,
                currentAccuracyMeters = it.accuracyMeters,
                breadcrumbs = current.points,
                currentTargetIndex = newTargetIdx,
                returnMode = mode,
            )
        }
        _backtrackGuideState.value = current.copy(
            returnMode = mode,
            currentTargetIndex = updatedGuidance?.targetIndex ?: newTargetIdx,
            guidance = updatedGuidance,
        )
    }

    fun stopBacktrackGuide() {
        _backtrackGuideState.value = null
    }

    fun saveUnkeptBacktrackPath(
        name: String,
        replaceOldestIfFull: Boolean = false,
    ) {
        val session = BacktrackSessionManager.stoppedUnkeptSession.value ?: return
        scope.launch {
            runCatching {
                when (
                    val result = backtrackRepository.savePath(
                        name = name,
                        createdAtMillis = session.createdAtWallMillis,
                        durationMillis = session.durationMillis,
                        distanceMeters = session.distanceMeters,
                        points = session.points,
                        replaceOldestIfFull = replaceOldestIfFull,
                    )
                ) {
                    is SaveBacktrackPathResult.Success -> {
                        _backtrackSaveFullPrompt.value = null
                        BacktrackSessionManager.clearUnkeptSession()
                        _backtrackGuideState.update { guide ->
                            if (guide != null && guide.sourceId == null) {
                                guide.copy(sourceId = result.path.id, name = result.path.name)
                            } else {
                                guide
                            }
                        }
                    }

                    is SaveBacktrackPathResult.StorageFull -> {
                        _backtrackSaveFullPrompt.value = BacktrackPendingSaveFullPrompt(
                            proposedName = BacktrackPathValidator.sanitizeName(name).ifEmpty { DEFAULT_TRAIL_NAME },
                            oldestExistingPath = result.oldestPath,
                        )
                    }

                    SaveBacktrackPathResult.InvalidInput -> Unit
                }
            }.onFailure { err ->
                AppErrorReporter.recordError("BacktrackSave", err)
            }
        }
    }

    fun confirmReplaceOldestBacktrackPath() {
        val prompt = _backtrackSaveFullPrompt.value ?: return
        saveUnkeptBacktrackPath(name = prompt.proposedName, replaceOldestIfFull = true)
    }

    fun dismissBacktrackSaveFullPrompt() {
        _backtrackSaveFullPrompt.value = null
    }

    fun discardUnkeptBacktrackSession() {
        if (_backtrackGuideState.value?.sourceId == null) {
            _backtrackGuideState.value = null
        }
        _backtrackSaveFullPrompt.value = null
        BacktrackSessionManager.clearUnkeptSession()
    }

    fun dismissBacktrackStopReason() {
        BacktrackSessionManager.clearStopReasonNotice()
    }

    fun deleteBacktrackPath(id: String) {
        if (_backtrackGuideState.value?.sourceId == id) {
            _backtrackGuideState.value = null
        }
        scope.launch {
            runCatching { backtrackRepository.deletePath(id) }
                .onFailure { err -> AppErrorReporter.recordError("BacktrackDelete", err) }
        }
    }

    fun deleteAllBacktrackPaths() {
        _backtrackGuideState.value = null
        _backtrackSaveFullPrompt.value = null
        scope.launch {
            runCatching { backtrackRepository.deleteAllPaths() }
                .onFailure { err -> AppErrorReporter.recordError("BacktrackDeleteAll", err) }
        }
    }

    fun clearInMemoryState() {
        _backtrackGuideState.value = null
        _backtrackSaveFullPrompt.value = null
        BacktrackSessionManager.clearAllInMemoryState()
    }

    fun onLocationUpdate(status: LocationStatus.Granted) {
        latestGrantedLocation = status
        val activeGuide = _backtrackGuideState.value ?: return
        val newGuidance = BacktrackGuide.computeGuidance(
            currentLatitude = status.latitude,
            currentLongitude = status.longitude,
            currentAccuracyMeters = status.accuracyMeters,
            breadcrumbs = activeGuide.points,
            currentTargetIndex = activeGuide.currentTargetIndex,
            returnMode = activeGuide.returnMode,
        ) ?: return

        val wasArrived = activeGuide.guidance?.hasArrived == true
        val newlyArrived = newGuidance.hasArrived && !wasArrived
        val reachedWaypoint = newGuidance.advancedFromPreviousTarget
        _backtrackGuideState.value = activeGuide.copy(
            currentTargetIndex = newGuidance.targetIndex,
            guidance = newGuidance,
            waypointReachedEventCount = if (reachedWaypoint) {
                activeGuide.waypointReachedEventCount + 1
            } else {
                activeGuide.waypointReachedEventCount
            },
            arrivedEventCount = if (newlyArrived) {
                activeGuide.arrivedEventCount + 1
            } else {
                activeGuide.arrivedEventCount
            },
        )
    }

    companion object {
        private const val DEFAULT_TRAIL_NAME = "Trail"
        private const val DEFAULT_CURRENT_TRAIL_NAME = "Current trail"
    }
}

/**
 * Dedicated feature ViewModel for Backtrack breadcrumb trails and return guidance.
 */
class BacktrackViewModel(
    backtrackRepository: BacktrackRepository,
    settingsRepository: SettingsRepository,
) : ViewModel() {
    private val settings: StateFlow<AppSettings> = settingsRepository.settingsFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = AppSettings(),
    )

    private val holder = BacktrackStateHolder(
        backtrackRepository = backtrackRepository,
        defaultReturnModeProvider = { settings.value.backtrackDefaultReturnMode },
        scope = viewModelScope,
    )

    val backtrackPathsState = holder.backtrackPathsState
    val backtrackRecordingSnapshot = holder.backtrackRecordingSnapshot
    val stoppedBacktrackSession = holder.stoppedBacktrackSession
    val backtrackGuideState = holder.backtrackGuideState
    val backtrackSaveFullPrompt = holder.backtrackSaveFullPrompt

    fun startBacktrackGuide(
        points: List<BacktrackPoint>,
        pathName: String,
        sourceId: String? = null,
        returnMode: BacktrackReturnMode = settings.value.backtrackDefaultReturnMode,
    ) = holder.startBacktrackGuide(points, pathName, sourceId, returnMode)

    fun startBacktrackGuideFromPath(
        path: BacktrackPath,
        returnMode: BacktrackReturnMode = settings.value.backtrackDefaultReturnMode,
    ) = holder.startBacktrackGuideFromPath(path, returnMode)

    fun startBacktrackGuideFromUnkept(
        defaultLabel: String = "Current trail",
        returnMode: BacktrackReturnMode = settings.value.backtrackDefaultReturnMode,
    ) = holder.startBacktrackGuideFromUnkept(defaultLabel, returnMode)

    fun setBacktrackReturnMode(mode: BacktrackReturnMode) = holder.setBacktrackReturnMode(mode)
    fun stopBacktrackGuide() = holder.stopBacktrackGuide()
    fun saveUnkeptBacktrackPath(name: String, replaceOldestIfFull: Boolean = false) =
        holder.saveUnkeptBacktrackPath(name, replaceOldestIfFull)
    fun confirmReplaceOldestBacktrackPath() = holder.confirmReplaceOldestBacktrackPath()
    fun dismissBacktrackSaveFullPrompt() = holder.dismissBacktrackSaveFullPrompt()
    fun discardUnkeptBacktrackSession() = holder.discardUnkeptBacktrackSession()
    fun dismissBacktrackStopReason() = holder.dismissBacktrackStopReason()
    fun deleteBacktrackPath(id: String) = holder.deleteBacktrackPath(id)
    fun deleteAllBacktrackPaths() = holder.deleteAllBacktrackPaths()
    fun onLocationUpdate(status: LocationStatus.Granted) = holder.onLocationUpdate(status)
}
