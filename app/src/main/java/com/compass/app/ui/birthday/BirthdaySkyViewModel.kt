package com.compass.app.ui.birthday

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.compass.app.data.AppSettings
import com.compass.app.data.BirthdayPeopleLoadState
import com.compass.app.data.BirthdaySkyRepository
import com.compass.app.data.EncryptedFileBirthdaySkyRepository
import com.compass.app.data.SaveBirthPersonResult
import com.compass.app.data.SavedBirthPerson
import com.compass.app.data.SettingsRepository
import com.compass.app.ui.sky.SkyRenderSnapshot
import com.compass.app.ui.sky.buildSkyRenderSnapshotWithDeltaT
import com.compass.app.utils.AppErrorReporter
import com.compass.app.utils.AyanamsaSystem
import com.compass.app.utils.BirthdayBirthSummary
import com.compass.app.utils.BirthdayDaySummary
import com.compass.app.utils.BirthdaySkyEngine
import com.compass.app.utils.WorldCitiesCatalog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Calendar
import java.util.TimeZone
import java.util.UUID

@Immutable
data class BirthdaySkyUiState(
    val year: Int = 1995,
    val month1Based: Int = 8,
    val day: Int = 15,
    val hour: Int = 21,
    val minute: Int = 0,
    val timeUnknown: Boolean = false,
    val placeLabel: String = "New Delhi, India",
    val latitude: Double = 28.6139,
    val longitude: Double = 77.2090,
    val utcOffsetMinutes: Int = BirthdaySkyEngine.INDIA_UTC_OFFSET_MINUTES,
    val sliderOffsetMinutes: Int = 0, // -720..+720 (±12h)
    val compareNowAtCurrentLocation: Boolean = false,
    val currentGpsLat: Double? = null,
    val currentGpsLon: Double? = null,
    val hasManualPlace: Boolean = false,
    val activePersonName: String = "",
    val isComputing: Boolean = false,
    val daySummary: BirthdayDaySummary? = null,
    val birthSummary: BirthdayBirthSummary? = null,
    val skySnapshot: SkyRenderSnapshot? = null,
) {
    val effectiveHour: Int get() = if (timeUnknown) 12 else hour
    val effectiveMinute: Int get() = if (timeUnknown) 0 else minute

    val baseUtcMillis: Long
        get() = BirthdaySkyEngine.localToUtcMillis(
            year = year,
            month1Based = month1Based,
            day = day,
            hour = effectiveHour,
            minute = effectiveMinute,
            utcOffsetMinutes = utcOffsetMinutes,
        )

    val displayedUtcMillis: Long
        get() = baseUtcMillis + sliderOffsetMinutes.toLong() * 60_000L

    val isIndiaLocation: Boolean
        get() = BirthdaySkyEngine.isLikelyIndiaLocation(latitude, longitude) ||
            utcOffsetMinutes == BirthdaySkyEngine.INDIA_UTC_OFFSET_MINUTES
}

class BirthdaySkyViewModel(
    private val repository: BirthdaySkyRepository,
    private val settingsRepository: SettingsRepository,
) : ViewModel() {

    val peopleState: StateFlow<BirthdayPeopleLoadState> = repository.peopleState.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = BirthdayPeopleLoadState.Loading,
    )

    val settings: StateFlow<AppSettings> = settingsRepository.settingsFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = AppSettings(),
    )

    private val _uiState = MutableStateFlow(defaultInitialState())
    val uiState: StateFlow<BirthdaySkyUiState> = _uiState.asStateFlow()

    private val _saveFeedback = MutableStateFlow<SaveBirthPersonResult?>(null)
    val saveFeedback: StateFlow<SaveBirthPersonResult?> = _saveFeedback.asStateFlow()

    private var computeJob: Job? = null
    private var snapshotJob: Job? = null

    init {
        viewModelScope.launch {
            runCatching {
                (repository as? EncryptedFileBirthdaySkyRepository)?.loadIfNeeded()
            }.onFailure { AppErrorReporter.recordError("BirthdaySkyLoad", it) }
        }
        viewModelScope.launch {
            var lastAyanamsa: AyanamsaSystem? = null
            settings.collect { appSettings ->
                if (lastAyanamsa != appSettings.panchangAyanamsa) {
                    lastAyanamsa = appSettings.panchangAyanamsa
                    recomputeSummaries(appSettings.panchangAyanamsa)
                }
            }
        }
        recomputeAll()
    }

    private fun defaultInitialState(): BirthdaySkyUiState {
        val defaultCity = WorldCitiesCatalog.cities.firstOrNull()
        val nowCal = Calendar.getInstance(TimeZone.getDefault())
        val todayYear = BirthdaySkyEngine.clampYear(nowCal.get(Calendar.YEAR) - 25)
        val todayMonth = nowCal.get(Calendar.MONTH) + 1
        val todayDay = nowCal.get(Calendar.DAY_OF_MONTH).coerceAtMost(
            BirthdaySkyEngine.daysInMonth(todayYear, todayMonth),
        )
        return BirthdaySkyUiState(
            year = todayYear,
            month1Based = todayMonth,
            day = todayDay,
            hour = 21,
            minute = 0,
            timeUnknown = false,
            placeLabel = defaultCity?.let { "${it.name}, ${it.country}" } ?: "New Delhi, India",
            latitude = defaultCity?.latitude ?: 28.6139,
            longitude = defaultCity?.longitude ?: 77.2090,
            utcOffsetMinutes = BirthdaySkyEngine.INDIA_UTC_OFFSET_MINUTES,
        )
    }

    fun onGpsLocationObserved(lat: Double, lon: Double) {
        if (!lat.isFinite() || !lon.isFinite()) return
        val prev = _uiState.value
        val shouldApplyInitialPlace = !prev.hasManualPlace && prev.currentGpsLat == null
        _uiState.update { state ->
            if (shouldApplyInitialPlace) {
                state.copy(
                    currentGpsLat = lat,
                    currentGpsLon = lon,
                    placeLabel = "Current GPS",
                    latitude = lat,
                    longitude = lon,
                    utcOffsetMinutes = BirthdaySkyEngine.suggestUtcOffsetMinutes(lat, lon, TimeZone.getDefault().id),
                )
            } else {
                state.copy(currentGpsLat = lat, currentGpsLon = lon)
            }
        }
        if (shouldApplyInitialPlace) {
            recomputeAll()
        } else if (prev.compareNowAtCurrentLocation) {
            recomputeSkySnapshotOnly()
        }
    }

    fun updateDateTimeAndOffset(
        year: Int,
        month1Based: Int,
        day: Int,
        hour: Int,
        minute: Int,
        timeUnknown: Boolean,
        utcOffsetMinutes: Int,
    ) {
        val clampedY = BirthdaySkyEngine.clampYear(year)
        val clampedMo = month1Based.coerceIn(1, 12)
        val clampedD = day.coerceIn(1, BirthdaySkyEngine.daysInMonth(clampedY, clampedMo))
        val clampedOffset = BirthdaySkyEngine.clampUtcOffsetMinutes(utcOffsetMinutes)
        _uiState.update {
            it.copy(
                year = clampedY,
                month1Based = clampedMo,
                day = clampedD,
                hour = if (timeUnknown) 12 else hour.coerceIn(0, 23),
                minute = if (timeUnknown) 0 else minute.coerceIn(0, 59),
                timeUnknown = timeUnknown,
                utcOffsetMinutes = clampedOffset,
                sliderOffsetMinutes = 0,
                compareNowAtCurrentLocation = false,
            )
        }
        recomputeAll()
    }

    fun updatePlace(
        label: String,
        latitude: Double,
        longitude: Double,
        suggestedUtcOffsetMinutes: Int? = null,
    ) {
        if (!latitude.isFinite() || !longitude.isFinite()) return
        val clampedLat = latitude.coerceIn(-90.0, 90.0)
        val clampedLon = longitude.coerceIn(-180.0, 180.0)
        _uiState.update { state ->
            state.copy(
                placeLabel = label.trim().ifBlank { "Selected Location" },
                latitude = clampedLat,
                longitude = clampedLon,
                utcOffsetMinutes = suggestedUtcOffsetMinutes?.let {
                    BirthdaySkyEngine.clampUtcOffsetMinutes(it)
                } ?: state.utcOffsetMinutes,
                hasManualPlace = true,
            )
        }
        recomputeAll()
    }

    fun setSliderOffsetMinutes(offsetMinutes: Int) {
        val clamped = offsetMinutes.coerceIn(-720, 720)
        if (_uiState.value.sliderOffsetMinutes == clamped) return
        _uiState.update { it.copy(sliderOffsetMinutes = clamped) }
        recomputeSkySnapshotOnly()
    }

    fun setCompareNowAtCurrentLocation(enabled: Boolean) {
        if (_uiState.value.compareNowAtCurrentLocation == enabled) return
        _uiState.update { it.copy(compareNowAtCurrentLocation = enabled) }
        recomputeSkySnapshotOnly()
    }

    fun loadSavedPerson(person: SavedBirthPerson) {
        _uiState.update {
            it.copy(
                year = person.year,
                month1Based = person.month1Based,
                day = person.day,
                hour = if (person.timeUnknown) 12 else person.hour,
                minute = if (person.timeUnknown) 0 else person.minute,
                timeUnknown = person.timeUnknown,
                placeLabel = person.placeLabel.ifBlank { "Saved Place" },
                latitude = person.latitude,
                longitude = person.longitude,
                utcOffsetMinutes = person.utcOffsetMinutes,
                sliderOffsetMinutes = 0,
                compareNowAtCurrentLocation = false,
                hasManualPlace = true,
                activePersonName = person.name,
            )
        }
        recomputeAll()
    }

    fun saveCurrentAsPerson(name: String, notes: String) {
        val state = _uiState.value
        val person = SavedBirthPerson(
            id = UUID.randomUUID().toString(),
            name = name,
            year = state.year,
            month1Based = state.month1Based,
            day = state.day,
            hour = state.effectiveHour,
            minute = state.effectiveMinute,
            timeUnknown = state.timeUnknown,
            placeLabel = state.placeLabel,
            latitude = state.latitude,
            longitude = state.longitude,
            utcOffsetMinutes = state.utcOffsetMinutes,
            notes = notes,
            createdAtMillis = System.currentTimeMillis(),
        )
        viewModelScope.launch {
            val result = runCatching { repository.savePerson(person) }
                .getOrElse { SaveBirthPersonResult.INVALID_INPUT }
            if (result == SaveBirthPersonResult.SUCCESS) {
                _uiState.update { it.copy(activePersonName = person.name.trim()) }
            }
            _saveFeedback.value = result
        }
    }

    fun clearSaveFeedback() {
        _saveFeedback.value = null
    }

    fun deleteSavedPerson(id: String) {
        viewModelScope.launch {
            runCatching { repository.deletePerson(id) }
                .onFailure { AppErrorReporter.recordError("BirthdaySkyDelete", it) }
        }
    }

    fun resetCorruptedStorage() {
        viewModelScope.launch {
            runCatching { repository.resetCorruptedStorage() }
                .onFailure { AppErrorReporter.recordError("BirthdaySkyReset", it) }
        }
    }

    private fun recomputeAll() {
        recomputeSkySnapshotOnly()
        recomputeSummaries(settings.value.panchangAyanamsa)
    }

    private fun recomputeSkySnapshotOnly() {
        val s = _uiState.value
        snapshotJob?.cancel()
        snapshotJob = viewModelScope.launch {
            val snapshot = withContext(Dispatchers.Default) {
                if (s.compareNowAtCurrentLocation) {
                    val lat = s.currentGpsLat ?: s.latitude
                    val lon = s.currentGpsLon ?: s.longitude
                    val nowMillis = computeSameClockTimeTodayMillis(s)
                    val offsetMin = TimeZone.getDefault().getOffset(nowMillis) / 60_000
                    buildSkyRenderSnapshotWithDeltaT(nowMillis, lat, lon, offsetMin)
                } else {
                    buildSkyRenderSnapshotWithDeltaT(
                        timeMillis = s.displayedUtcMillis,
                        latDeg = s.latitude,
                        lonDeg = s.longitude,
                        utcOffsetMinutes = s.utcOffsetMinutes,
                    )
                }
            }
            _uiState.update { it.copy(skySnapshot = snapshot) }
        }
    }

    private fun computeSameClockTimeTodayMillis(state: BirthdaySkyUiState): Long {
        val now = Calendar.getInstance(TimeZone.getDefault())
        val displayedLocal = BirthdaySkyEngine.utcToLocalParts(
            utcMillis = state.displayedUtcMillis,
            utcOffsetMinutes = state.utcOffsetMinutes,
        )
        now.set(Calendar.HOUR_OF_DAY, displayedLocal.hour)
        now.set(Calendar.MINUTE, displayedLocal.minute)
        now.set(Calendar.SECOND, 0)
        now.set(Calendar.MILLISECOND, 0)
        return now.timeInMillis
    }

    private fun recomputeSummaries(ayanamsaSystem: AyanamsaSystem) {
        val s = _uiState.value
        computeJob?.cancel()
        computeJob = viewModelScope.launch {
            _uiState.update { it.copy(isComputing = true) }
            val result = withContext(Dispatchers.Default) {
                runCatching {
                    val daySummary = BirthdaySkyEngine.computeDaySummary(
                        utcMillis = s.baseUtcMillis,
                        year = s.year,
                        month1Based = s.month1Based,
                        day = s.day,
                        latDeg = s.latitude,
                        lonDeg = s.longitude,
                        utcOffsetMinutes = s.utcOffsetMinutes,
                    )
                    val birthSummary = BirthdaySkyEngine.computeBirthSummary(
                        utcMillis = s.baseUtcMillis,
                        year = s.year,
                        month1Based = s.month1Based,
                        day = s.day,
                        latDeg = s.latitude,
                        lonDeg = s.longitude,
                        utcOffsetMinutes = s.utcOffsetMinutes,
                        ayanamsaSystem = ayanamsaSystem,
                    )
                    daySummary to birthSummary
                }
            }
            result.onSuccess { (daySummary, birthSummary) ->
                _uiState.update {
                    it.copy(
                        isComputing = false,
                        daySummary = daySummary,
                        birthSummary = birthSummary,
                    )
                }
            }.onFailure { err ->
                AppErrorReporter.recordError("BirthdaySkyCompute", err)
                _uiState.update { it.copy(isComputing = false) }
            }
        }
    }
}
