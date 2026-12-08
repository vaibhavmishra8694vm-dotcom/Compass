package com.compass.app.ui.panchang

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.compass.app.data.AppSettings
import com.compass.app.data.SettingsRepository
import com.compass.app.utils.AppErrorReporter
import com.compass.app.utils.CalendarDayBadgeSummary
import com.compass.app.utils.DailyPanchang
import com.compass.app.utils.DailyPrayerTimes
import com.compass.app.utils.PanchangEngine
import com.compass.app.utils.PrayerTimesEngine
import com.compass.app.utils.WorldCitiesCatalog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Calendar
import java.util.TimeZone

enum class PanchangTab {
    TODAY,
    MUHURAT,
    CALENDAR,
    NAMAZ,
}

@Immutable
data class PanchangResolvedLocation(
    val label: String,
    val latitude: Double,
    val longitude: Double,
    val elevationMeters: Double = 0.0,
    val timeZoneId: String = TimeZone.getDefault().id,
    val isCityOverride: Boolean = false,
)

@Immutable
data class PanchangUiState(
    val selectedTab: PanchangTab = PanchangTab.TODAY,
    val selectedYear: Int = 2025,
    val selectedMonth1Based: Int = 1,
    val selectedDay: Int = 1,
    val calendarYear: Int = 2025,
    val calendarMonth1Based: Int = 1,
    val location: PanchangResolvedLocation? = null,
    val dailyPanchang: DailyPanchang? = null,
    val dailyPrayerTimes: DailyPrayerTimes? = null,
    val monthSummaries: List<CalendarDayBadgeSummary> = emptyList(),
    val isComputingDay: Boolean = false,
    val isComputingMonth: Boolean = false,
)

/**
 * ViewModel driving the 4-tab Panchang & Prayer Times screen with background computation
 * on [Dispatchers.Default] so the UI stays fluid at 60fps.
 */
class PanchangViewModel(
    private val settingsRepository: SettingsRepository,
) : ViewModel() {

    private val initialCal = Calendar.getInstance()
    private val _uiState = MutableStateFlow(
        PanchangUiState(
            selectedYear = initialCal.get(Calendar.YEAR),
            selectedMonth1Based = initialCal.get(Calendar.MONTH) + 1,
            selectedDay = initialCal.get(Calendar.DAY_OF_MONTH),
            calendarYear = initialCal.get(Calendar.YEAR),
            calendarMonth1Based = initialCal.get(Calendar.MONTH) + 1,
        ),
    )
    val uiState: StateFlow<PanchangUiState> = _uiState.asStateFlow()

    private var currentSettings: AppSettings = AppSettings()
    private var gpsLocation: PanchangResolvedLocation? = null
    private var manualOverrideLocation: PanchangResolvedLocation? = null
    private var dayJob: Job? = null
    private var monthJob: Job? = null

    fun setInitialTab(tab: PanchangTab) {
        _uiState.update { it.copy(selectedTab = tab) }
    }

    fun selectTab(tab: PanchangTab) {
        _uiState.update { it.copy(selectedTab = tab) }
        if (tab == PanchangTab.CALENDAR && _uiState.value.monthSummaries.isEmpty()) {
            recomputeMonth()
        }
    }

    fun onInputsChanged(
        settings: AppSettings,
        gpsLat: Double?,
        gpsLon: Double?,
        gpsAlt: Double?,
    ) {
        val settingsChanged = settings != currentSettings
        currentSettings = settings

        val newGps = if (gpsLat != null && gpsLon != null && gpsLat.isFinite() && gpsLon.isFinite()) {
            PanchangResolvedLocation(
                label = "",
                latitude = gpsLat,
                longitude = gpsLon,
                elevationMeters = gpsAlt?.takeIf { it.isFinite() } ?: 0.0,
                timeZoneId = TimeZone.getDefault().id,
                isCityOverride = false,
            )
        } else {
            null
        }
        val prevGps = gpsLocation
        val gpsChanged = (prevGps == null) != (newGps == null) ||
            (prevGps != null && newGps != null &&
                (kotlin.math.abs(prevGps.latitude - newGps.latitude) > 0.01 ||
                    kotlin.math.abs(prevGps.longitude - newGps.longitude) > 0.01))
        gpsLocation = newGps

        val resolved = resolveLocation(settings, newGps, manualOverrideLocation)
        val prevResolved = _uiState.value.location
        val locationChanged = resolved != prevResolved

        if (locationChanged || settingsChanged || gpsChanged || _uiState.value.dailyPanchang == null) {
            _uiState.update { it.copy(location = resolved) }
            recomputeDay()
            if (_uiState.value.selectedTab == PanchangTab.CALENDAR || _uiState.value.monthSummaries.isNotEmpty()) {
                recomputeMonth()
            }
        }
    }

    fun selectCity(cityId: String) {
        manualOverrideLocation = null
        viewModelScope.launch {
            runCatching { settingsRepository.setPanchangCityId(cityId) }
                .onFailure { AppErrorReporter.recordError("PanchangCity", it) }
        }
    }

    fun selectCustomLocation(label: String, lat: Double, lon: Double) {
        manualOverrideLocation = PanchangResolvedLocation(
            label = label,
            latitude = lat.coerceIn(-90.0, 90.0),
            longitude = lon.coerceIn(-180.0, 180.0),
            timeZoneId = TimeZone.getDefault().id,
            isCityOverride = true,
        )
        _uiState.update { it.copy(location = manualOverrideLocation) }
        recomputeDay()
        recomputeMonth()
    }

    fun useCurrentGps() {
        manualOverrideLocation = null
        viewModelScope.launch {
            runCatching { settingsRepository.setPanchangCityId("") }
                .onFailure { AppErrorReporter.recordError("PanchangGps", it) }
        }
        val resolved = resolveLocation(currentSettings.copy(panchangCityId = ""), gpsLocation, null)
        _uiState.update { it.copy(location = resolved) }
        recomputeDay()
        recomputeMonth()
    }

    fun shiftDay(deltaDays: Int) {
        val state = _uiState.value
        val tz = TimeZone.getTimeZone(state.location?.timeZoneId ?: TimeZone.getDefault().id)
        val cal = Calendar.getInstance(tz).apply {
            clear()
            set(state.selectedYear, state.selectedMonth1Based - 1, state.selectedDay, 12, 0, 0)
            add(Calendar.DAY_OF_MONTH, deltaDays)
        }
        val newY = cal.get(Calendar.YEAR)
        val newM = cal.get(Calendar.MONTH) + 1
        val newD = cal.get(Calendar.DAY_OF_MONTH)
        val monthChanged = newY != state.calendarYear || newM != state.calendarMonth1Based
        _uiState.update {
            it.copy(
                selectedYear = newY,
                selectedMonth1Based = newM,
                selectedDay = newD,
                calendarYear = newY,
                calendarMonth1Based = newM,
            )
        }
        recomputeDay()
        if (monthChanged && state.selectedTab == PanchangTab.CALENDAR) {
            recomputeMonth()
        }
    }

    fun jumpToToday() {
        val tz = TimeZone.getTimeZone(_uiState.value.location?.timeZoneId ?: TimeZone.getDefault().id)
        val cal = Calendar.getInstance(tz)
        val y = cal.get(Calendar.YEAR)
        val m = cal.get(Calendar.MONTH) + 1
        val d = cal.get(Calendar.DAY_OF_MONTH)
        _uiState.update {
            it.copy(
                selectedYear = y,
                selectedMonth1Based = m,
                selectedDay = d,
                calendarYear = y,
                calendarMonth1Based = m,
            )
        }
        recomputeDay()
        if (_uiState.value.selectedTab == PanchangTab.CALENDAR) {
            recomputeMonth()
        }
    }

    fun shiftCalendarMonth(deltaMonths: Int) {
        val state = _uiState.value
        val cal = Calendar.getInstance().apply {
            clear()
            set(state.calendarYear, state.calendarMonth1Based - 1, 1, 12, 0, 0)
            add(Calendar.MONTH, deltaMonths)
        }
        _uiState.update {
            it.copy(
                calendarYear = cal.get(Calendar.YEAR),
                calendarMonth1Based = cal.get(Calendar.MONTH) + 1,
            )
        }
        recomputeMonth()
    }

    fun openDayFromCalendar(year: Int, month1Based: Int, day: Int) {
        _uiState.update {
            it.copy(
                selectedYear = year,
                selectedMonth1Based = month1Based,
                selectedDay = day,
                selectedTab = PanchangTab.TODAY,
            )
        }
        recomputeDay()
    }

    private fun resolveLocation(
        settings: AppSettings,
        gps: PanchangResolvedLocation?,
        manual: PanchangResolvedLocation?,
    ): PanchangResolvedLocation? {
        if (manual != null) return manual
        val city = WorldCitiesCatalog.findById(settings.panchangCityId)
        if (city != null) {
            return PanchangResolvedLocation(
                label = "${city.name}, ${city.country}",
                latitude = city.latitude,
                longitude = city.longitude,
                elevationMeters = city.elevationMeters,
                timeZoneId = city.timeZoneId,
                isCityOverride = true,
            )
        }
        return gps
    }

    private fun recomputeDay() {
        val state = _uiState.value
        val loc = state.location ?: run {
            _uiState.update { it.copy(dailyPanchang = null, dailyPrayerTimes = null, isComputingDay = false) }
            return
        }
        val settings = currentSettings
        dayJob?.cancel()
        dayJob = viewModelScope.launch {
            _uiState.update { it.copy(isComputingDay = true) }
            val result = withContext(Dispatchers.Default) {
                runCatching {
                    val tz = TimeZone.getTimeZone(loc.timeZoneId)
                    val panchang = PanchangEngine.computeDailyPanchang(
                        year = state.selectedYear,
                        month1Based = state.selectedMonth1Based,
                        day = state.selectedDay,
                        latDeg = loc.latitude,
                        lonDeg = loc.longitude,
                        elevationMeters = loc.elevationMeters,
                        ayanamsa = settings.panchangAyanamsa,
                        monthSystem = settings.panchangMonthSystem,
                        yearSystem = settings.panchangYearSystem,
                        timeZone = tz,
                    )
                    val prayers = PrayerTimesEngine.computeDailyPrayerTimes(
                        year = state.selectedYear,
                        month1Based = state.selectedMonth1Based,
                        day = state.selectedDay,
                        latDeg = loc.latitude,
                        lonDeg = loc.longitude,
                        elevationMeters = loc.elevationMeters,
                        method = settings.prayerMethod,
                        asrSchool = settings.prayerAsrSchool,
                        highLatitudeRule = settings.prayerHighLatRule,
                        adjustments = settings.prayerAdjustments,
                        hijriAdjustmentDays = settings.hijriAdjustmentDays,
                        timeZone = tz,
                    )
                    panchang to prayers
                }
            }
            result.onSuccess { (panchang, prayers) ->
                _uiState.update {
                    it.copy(
                        dailyPanchang = panchang,
                        dailyPrayerTimes = prayers,
                        isComputingDay = false,
                    )
                }
            }.onFailure { err ->
                AppErrorReporter.recordError("PanchangComputeDay", err)
                _uiState.update { it.copy(isComputingDay = false) }
            }
        }
    }

    private fun recomputeMonth() {
        val state = _uiState.value
        val loc = state.location ?: run {
            _uiState.update { it.copy(monthSummaries = emptyList(), isComputingMonth = false) }
            return
        }
        val settings = currentSettings
        monthJob?.cancel()
        monthJob = viewModelScope.launch {
            _uiState.update { it.copy(isComputingMonth = true) }
            val result = withContext(Dispatchers.Default) {
                runCatching {
                    val tz = TimeZone.getTimeZone(loc.timeZoneId)
                    PanchangEngine.computeMonthSummary(
                        year = state.calendarYear,
                        month1Based = state.calendarMonth1Based,
                        latDeg = loc.latitude,
                        lonDeg = loc.longitude,
                        ayanamsa = settings.panchangAyanamsa,
                        timeZone = tz,
                    )
                }
            }
            result.onSuccess { summaries ->
                _uiState.update { it.copy(monthSummaries = summaries, isComputingMonth = false) }
            }.onFailure { err ->
                AppErrorReporter.recordError("PanchangComputeMonth", err)
                _uiState.update { it.copy(isComputingMonth = false) }
            }
        }
    }
}
