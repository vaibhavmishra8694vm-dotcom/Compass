package com.compass.app.ui.planner

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.compass.app.data.AlignmentPlan
import com.compass.app.data.AppSettings
import com.compass.app.data.EncryptedFilePlannerRepository
import com.compass.app.data.PlannerLoadState
import com.compass.app.data.PlannerRepository
import com.compass.app.data.SavePlanResult
import com.compass.app.data.SettingsRepository
import com.compass.app.utils.AlignmentMatch
import com.compass.app.utils.AlignmentType
import com.compass.app.utils.AppErrorReporter
import com.compass.app.utils.FindSpotResult
import com.compass.app.utils.PlannerAstronomy
import com.compass.app.utils.PlannerBody
import com.compass.app.utils.PlannerBodyChoice
import com.compass.app.utils.PlannerEngine
import com.compass.app.utils.PlannerSearchConfig
import com.compass.app.utils.PlannerTargetSpec
import com.compass.app.utils.SensorPreset
import com.compass.app.utils.SkyConditionFilter
import com.compass.app.utils.TargetInputMode
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.TimeZone
import java.util.UUID

enum class PlannerTab {
    FIND_DATES,
    FIND_SPOT,
    SCOUT,
}

enum class ObserverSource {
    CURRENT_GPS,
    SAVED_PLACE,
    MANUAL,
}

@Immutable
data class PlannerUiState(
    val selectedTab: PlannerTab = PlannerTab.FIND_DATES,
    val observerSource: ObserverSource = ObserverSource.CURRENT_GPS,
    val observerLat: Double? = null,
    val observerLon: Double? = null,
    val observerElevationMeters: Double = 0.0,
    val observerHeightMeters: Double = 1.6,
    val observerLabel: String = "",
    val targetInputMode: TargetInputMode = TargetInputMode.MANUAL_ANGLES,
    val target: PlannerTargetSpec = PlannerTargetSpec(
        name = "",
        azimuthDeg = 90.0,
        topElevationDeg = 5.0,
        baseElevationDeg = 0.0,
        angularWidthDeg = 1.5,
        targetTopHeightMeters = 50.0,
        targetWidthMeters = 20.0,
    ),
    val bodyChoice: PlannerBodyChoice = PlannerBodyChoice.BOTH,
    val alignmentType: AlignmentType = AlignmentType.CENTERED_ON_TOP,
    val toleranceDeg: Double = 1.0,
    val rangeDays: Int = 90,
    val minMoonIllumination: Double = 0.0,
    val skyCondition: SkyConditionFilter = SkyConditionFilter.ANY,
    val timeWindowStartMinutes: Int = 0,
    val timeWindowEndMinutes: Int = 1439,
    val isSearching: Boolean = false,
    val searchProgress: Float = 0f,
    val hasSearched: Boolean = false,
    val matches: List<AlignmentMatch> = emptyList(),
    val selectedMatch: AlignmentMatch? = null,
    // Find spot tab state
    val spotBody: PlannerBody = PlannerBody.SUN,
    val spotTimeMillis: Long = System.currentTimeMillis(),
    val spotResult: FindSpotResult? = null,
    // Scout tab state
    val scoutBody: PlannerBody = PlannerBody.SUN,
    val scoutTimeMillis: Long = System.currentTimeMillis(),
    // Photography helper state
    val focalLengthMm: Double = 200.0,
    val sensorPreset: SensorPreset = SensorPreset.FULL_FRAME,
    // Save feedback
    val lastSaveResult: SavePlanResult? = null,
)

/**
 * Dedicated ViewModel for the Photographer's Alignment Planner screen.
 * Runs alignment searches on [Dispatchers.Default] with live progress and cancellation,
 * and persists up to 20 encrypted plans via [PlannerRepository].
 */
class PlannerViewModel(
    private val plannerRepository: PlannerRepository,
    private val settingsRepository: SettingsRepository,
    private val computeDispatcher: CoroutineDispatcher = Dispatchers.Default,
) : ViewModel() {

    val plansState: StateFlow<PlannerLoadState> = plannerRepository.plansState.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = PlannerLoadState.Loading,
    )

    private val _uiState = MutableStateFlow(PlannerUiState())
    val uiState: StateFlow<PlannerUiState> = _uiState.asStateFlow()

    private var searchJob: Job? = null
    private var defaultsApplied = false

    init {
        viewModelScope.launch {
            runCatching {
                (plannerRepository as? EncryptedFilePlannerRepository)?.loadIfNeeded()
            }.onFailure { err ->
                AppErrorReporter.recordError("PlannerLoad", err)
            }
        }
    }

    fun applyInitialSettings(settings: AppSettings) {
        if (defaultsApplied) return
        defaultsApplied = true
        _uiState.update {
            it.copy(
                observerHeightMeters = settings.plannerDefaultObserverHeightMeters.toDouble(),
                toleranceDeg = settings.plannerDefaultToleranceDeg.toDouble(),
                rangeDays = settings.plannerDefaultDateRangeDays,
            )
        }
    }

    fun selectTab(tab: PlannerTab) {
        _uiState.update { it.copy(selectedTab = tab) }
        if (tab == PlannerTab.FIND_SPOT) {
            recomputeStandingSpot(applyRefraction = true)
        }
    }

    fun onLiveGpsUpdated(lat: Double, lon: Double, altitudeMeters: Double?) {
        val current = _uiState.value
        if (current.observerSource != ObserverSource.CURRENT_GPS) return
        val newElev = altitudeMeters ?: current.observerElevationMeters
        val updatedTarget = if (current.targetInputMode == TargetInputMode.LOCATION_AND_HEIGHT &&
            current.target.targetLat != null && current.target.targetLon != null
        ) {
            PlannerEngine.targetFromCoordinates(
                name = current.target.name,
                observerLat = lat,
                observerLon = lon,
                observerTotalHeightMeters = current.observerHeightMeters,
                targetLat = current.target.targetLat,
                targetLon = current.target.targetLon,
                targetTopHeightMeters = current.target.targetTopHeightMeters,
                targetBaseHeightMeters = current.target.targetBaseHeightMeters,
                targetWidthMeters = current.target.targetWidthMeters,
            )
        } else {
            current.target
        }
        _uiState.update {
            it.copy(
                observerLat = lat,
                observerLon = lon,
                observerElevationMeters = newElev,
                target = updatedTarget,
            )
        }
    }

    fun setObserverManual(
        source: ObserverSource,
        lat: Double,
        lon: Double,
        elevationMeters: Double,
        observerHeightMeters: Double,
        label: String,
    ) {
        val current = _uiState.value
        val clampedLat = lat.coerceIn(-90.0, 90.0)
        val clampedLon = lon.coerceIn(-180.0, 180.0)
        val clampedHeight = observerHeightMeters.coerceIn(0.0, 500.0)
        val updatedTarget = if (current.targetInputMode == TargetInputMode.LOCATION_AND_HEIGHT &&
            current.target.targetLat != null && current.target.targetLon != null
        ) {
            PlannerEngine.targetFromCoordinates(
                name = current.target.name,
                observerLat = clampedLat,
                observerLon = clampedLon,
                observerTotalHeightMeters = clampedHeight,
                targetLat = current.target.targetLat,
                targetLon = current.target.targetLon,
                targetTopHeightMeters = current.target.targetTopHeightMeters,
                targetBaseHeightMeters = current.target.targetBaseHeightMeters,
                targetWidthMeters = current.target.targetWidthMeters,
            )
        } else {
            current.target
        }
        _uiState.update {
            it.copy(
                observerSource = source,
                observerLat = clampedLat,
                observerLon = clampedLon,
                observerElevationMeters = elevationMeters.coerceIn(-500.0, 9000.0),
                observerHeightMeters = clampedHeight,
                observerLabel = label,
                target = updatedTarget,
            )
        }
    }

    fun setTargetInputMode(mode: TargetInputMode) {
        _uiState.update { it.copy(targetInputMode = mode) }
    }

    fun updateTargetFromCoordinates(
        name: String,
        targetLat: Double,
        targetLon: Double,
        targetTopHeightMeters: Double,
        targetWidthMeters: Double,
        observerHeightMeters: Double,
    ) {
        val current = _uiState.value
        val obsLat = current.observerLat ?: targetLat
        val obsLon = current.observerLon ?: targetLon
        val clampedHeight = observerHeightMeters.coerceIn(0.0, 500.0)
        val spec = PlannerEngine.targetFromCoordinates(
            name = name.trim(),
            observerLat = obsLat,
            observerLon = obsLon,
            observerTotalHeightMeters = clampedHeight,
            targetLat = targetLat.coerceIn(-90.0, 90.0),
            targetLon = targetLon.coerceIn(-180.0, 180.0),
            targetTopHeightMeters = targetTopHeightMeters.coerceIn(0.5, 9000.0),
            targetBaseHeightMeters = 0.0,
            targetWidthMeters = targetWidthMeters.coerceIn(0.5, 5000.0),
        )
        _uiState.update {
            it.copy(
                targetInputMode = TargetInputMode.LOCATION_AND_HEIGHT,
                observerHeightMeters = clampedHeight,
                target = spec,
            )
        }
        recomputeStandingSpot(applyRefraction = true)
    }

    fun updateTargetFromManualAngles(
        name: String,
        azimuthDeg: Double,
        topElevationDeg: Double,
        baseElevationDeg: Double,
        angularWidthDeg: Double,
        distanceMeters: Double?,
    ) {
        val normalizedAz = PlannerAstronomy.normalizeDegrees(azimuthDeg)
        val clampedTop = topElevationDeg.coerceIn(-5.0, 89.0)
        val clampedBase = baseElevationDeg.coerceIn(-5.0, clampedTop)
        val clampedWidth = angularWidthDeg.coerceIn(0.1, 45.0)
        _uiState.update {
            it.copy(
                target = it.target.copy(
                    name = name.trim(),
                    azimuthDeg = normalizedAz,
                    topElevationDeg = clampedTop,
                    baseElevationDeg = clampedBase,
                    angularWidthDeg = clampedWidth,
                    distanceMeters = distanceMeters?.takeIf { d -> d > 0.0 },
                ),
            )
        }
    }

    fun captureTargetFromAim(
        azimuthDeg: Double,
        elevationDeg: Double,
        distanceMeters: Double?,
    ) {
        val normalizedAz = PlannerAstronomy.normalizeDegrees(azimuthDeg)
        val clampedTop = elevationDeg.coerceIn(-5.0, 89.0)
        _uiState.update {
            it.copy(
                targetInputMode = TargetInputMode.AIM_AND_CAPTURE,
                target = it.target.copy(
                    azimuthDeg = normalizedAz,
                    topElevationDeg = clampedTop,
                    baseElevationDeg = 0.0.coerceAtMost(clampedTop),
                    distanceMeters = distanceMeters?.takeIf { d -> d > 0.0 } ?: it.target.distanceMeters,
                ),
            )
        }
    }

    fun setBodyChoice(choice: PlannerBodyChoice) = _uiState.update { it.copy(bodyChoice = choice) }
    fun setAlignmentType(type: AlignmentType) = _uiState.update { it.copy(alignmentType = type) }
    fun setToleranceDeg(deg: Double) = _uiState.update {
        it.copy(toleranceDeg = deg.coerceIn(PlannerEngine.MIN_TOLERANCE_DEG, PlannerEngine.MAX_TOLERANCE_DEG))
    }
    fun setRangeDays(days: Int) = _uiState.update { it.copy(rangeDays = days) }
    fun setMinMoonIllumination(fraction: Double) = _uiState.update {
        it.copy(minMoonIllumination = fraction.coerceIn(0.0, 1.0))
    }
    fun setSkyCondition(filter: SkyConditionFilter) = _uiState.update { it.copy(skyCondition = filter) }
    fun setTimeWindow(startMinutes: Int, endMinutes: Int) = _uiState.update {
        it.copy(
            timeWindowStartMinutes = startMinutes.coerceIn(0, 1439),
            timeWindowEndMinutes = endMinutes.coerceIn(0, 1439),
        )
    }

    fun startSearch(applyRefraction: Boolean) {
        val state = _uiState.value
        val obsLat = state.observerLat ?: return
        val obsLon = state.observerLon ?: return

        searchJob?.cancel()
        _uiState.update {
            it.copy(
                isSearching = true,
                searchProgress = 0f,
                matches = emptyList(),
                selectedMatch = null,
            )
        }

        val tzOffsetMs = TimeZone.getDefault().getOffset(System.currentTimeMillis()).toLong()
        val config = PlannerSearchConfig(
            observerLat = obsLat,
            observerLon = obsLon,
            observerElevationMeters = state.observerElevationMeters,
            target = state.target,
            bodyChoice = state.bodyChoice,
            alignmentType = state.alignmentType,
            toleranceDeg = state.toleranceDeg,
            startMillis = System.currentTimeMillis(),
            rangeDays = state.rangeDays,
            minMoonIllumination = state.minMoonIllumination,
            skyCondition = state.skyCondition,
            timeOfDayStartMinutes = state.timeWindowStartMinutes,
            timeOfDayEndMinutes = state.timeWindowEndMinutes,
            timezoneOffsetMillis = tzOffsetMs,
            applyRefraction = applyRefraction,
        )

        searchJob = viewModelScope.launch {
            val results = withContext(computeDispatcher) {
                PlannerEngine.searchAlignments(
                    config = config,
                    onProgress = { p ->
                        _uiState.update { it.copy(searchProgress = p) }
                    },
                    isCancelled = { !isActive },
                )
            }
            if (isActive) {
                _uiState.update {
                    it.copy(
                        isSearching = false,
                        searchProgress = 1f,
                        hasSearched = true,
                        matches = results,
                    )
                }
            }
        }
    }

    fun cancelSearch() {
        searchJob?.cancel()
        searchJob = null
        _uiState.update { it.copy(isSearching = false) }
    }

    fun selectMatch(match: AlignmentMatch?) {
        _uiState.update { it.copy(selectedMatch = match) }
    }

    fun openMatchInScout(match: AlignmentMatch) {
        _uiState.update {
            it.copy(
                selectedMatch = null,
                selectedTab = PlannerTab.SCOUT,
                scoutBody = match.body,
                scoutTimeMillis = match.timeMillis,
            )
        }
    }

    fun openMatchInFindSpot(match: AlignmentMatch, applyRefraction: Boolean) {
        _uiState.update {
            it.copy(
                selectedMatch = null,
                selectedTab = PlannerTab.FIND_SPOT,
                spotBody = match.body,
                spotTimeMillis = match.timeMillis,
            )
        }
        recomputeStandingSpot(applyRefraction)
    }

    fun setSpotBody(body: PlannerBody, applyRefraction: Boolean) {
        _uiState.update { it.copy(spotBody = body) }
        recomputeStandingSpot(applyRefraction)
    }

    fun setSpotTimeMillis(timeMillis: Long, applyRefraction: Boolean) {
        _uiState.update { it.copy(spotTimeMillis = timeMillis) }
        recomputeStandingSpot(applyRefraction)
    }

    fun recomputeStandingSpot(applyRefraction: Boolean) {
        val state = _uiState.value
        val tLat = state.target.targetLat ?: return
        val tLon = state.target.targetLon ?: return
        val res = PlannerEngine.computeStandingSpot(
            targetLat = tLat,
            targetLon = tLon,
            targetTopMeters = state.target.targetTopHeightMeters,
            targetBaseMeters = state.target.targetBaseHeightMeters,
            targetWidthMeters = state.target.targetWidthMeters,
            observerHeightMeters = state.observerHeightMeters,
            observerCurrentLat = state.observerLat,
            observerCurrentLon = state.observerLon,
            observerElevationMeters = state.observerElevationMeters,
            body = state.spotBody,
            timeMillis = state.spotTimeMillis,
            applyRefraction = applyRefraction,
        )
        _uiState.update { it.copy(spotResult = res) }
    }

    fun setScoutBody(body: PlannerBody) = _uiState.update { it.copy(scoutBody = body) }
    fun setScoutTimeMillis(timeMillis: Long) = _uiState.update { it.copy(scoutTimeMillis = timeMillis) }

    fun setFocalLengthMm(fl: Double) = _uiState.update { it.copy(focalLengthMm = fl.coerceIn(10.0, 2000.0)) }
    fun setSensorPreset(preset: SensorPreset) = _uiState.update { it.copy(sensorPreset = preset) }

    fun saveCurrentPlan(name: String, notes: String) {
        val state = _uiState.value
        val obsLat = state.observerLat ?: return
        val obsLon = state.observerLon ?: return
        val plan = AlignmentPlan(
            id = UUID.randomUUID().toString(),
            name = name.trim(),
            observerLat = obsLat,
            observerLon = obsLon,
            observerElevationMeters = state.observerElevationMeters,
            observerHeightMeters = state.observerHeightMeters,
            targetName = state.target.name.ifBlank { name.trim() },
            targetLat = state.target.targetLat,
            targetLon = state.target.targetLon,
            targetAzimuthDeg = state.target.azimuthDeg,
            targetTopElevationDeg = state.target.topElevationDeg,
            targetBaseElevationDeg = state.target.baseElevationDeg,
            targetAngularWidthDeg = state.target.angularWidthDeg,
            targetHeightMeters = state.target.targetTopHeightMeters,
            targetWidthMeters = state.target.targetWidthMeters,
            targetDistanceMeters = state.target.distanceMeters,
            bodyChoice = state.bodyChoice,
            notes = notes.trim(),
            createdAtMillis = System.currentTimeMillis(),
        )
        viewModelScope.launch {
            val result = runCatching { plannerRepository.savePlan(plan) }
                .getOrElse {
                    AppErrorReporter.recordError("SavePlan", it)
                    SavePlanResult.INVALID_INPUT
                }
            _uiState.update { it.copy(lastSaveResult = result) }
        }
    }

    fun consumeSaveResult() = _uiState.update { it.copy(lastSaveResult = null) }

    fun loadPlan(plan: AlignmentPlan) {
        _uiState.update {
            it.copy(
                observerSource = ObserverSource.MANUAL,
                observerLat = plan.observerLat,
                observerLon = plan.observerLon,
                observerElevationMeters = plan.observerElevationMeters,
                observerHeightMeters = plan.observerHeightMeters,
                observerLabel = plan.name,
                targetInputMode = if (plan.targetLat != null && plan.targetLon != null) {
                    TargetInputMode.LOCATION_AND_HEIGHT
                } else {
                    TargetInputMode.MANUAL_ANGLES
                },
                target = plan.toTargetSpec(),
                bodyChoice = plan.bodyChoice,
            )
        }
    }

    fun deletePlan(id: String) {
        viewModelScope.launch {
            runCatching { plannerRepository.deletePlan(id) }
                .onFailure { AppErrorReporter.recordError("DeletePlan", it) }
        }
    }

    fun resetCorruptedPlans() {
        viewModelScope.launch {
            runCatching { plannerRepository.resetCorruptedStorage() }
                .onFailure { AppErrorReporter.recordError("ResetPlans", it) }
        }
    }

    fun markLimitsInfoShown() {
        viewModelScope.launch {
            runCatching { settingsRepository.setHasShownPlannerLimitsInfo(true) }
                .onFailure { AppErrorReporter.recordError("PlannerInfoShown", it) }
        }
    }

    override fun onCleared() {
        searchJob?.cancel()
        super.onCleared()
    }
}
