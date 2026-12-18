package com.compass.app.ui.panchang

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.compass.app.AppContainer
import com.compass.app.R
import com.compass.app.data.AppSettings
import com.compass.app.data.Waypoint
import com.compass.app.data.WaypointsLoadState
import com.compass.app.location.LocationStatus
import com.compass.app.location.rememberLocationState
import com.compass.app.utils.Formatters
import kotlinx.coroutines.delay
import java.util.Calendar
import java.util.TimeZone

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PanchangScreen(
    initialTab: PanchangTab,
    settings: AppSettings,
    waypointsState: WaypointsLoadState,
    onNavigateBack: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenQibla: () -> Unit,
    modifier: Modifier = Modifier,
    targetWaypoint: Waypoint? = null,
    onSetShowDishashoolOnDial: (Boolean) -> Unit = {},
    onVerifyPrayerTimesOnline: (() -> Unit)? = null,
) {
    val context = LocalContext.current
    val panchangViewModel: PanchangViewModel = viewModel(
        factory = remember(context) {
            AppContainer.getInstance(context.applicationContext).panchangViewModelFactory()
        },
    )
    val uiState by panchangViewModel.uiState.collectAsStateWithLifecycle()
    val locationController = rememberLocationState()
    val savedPlaces: List<Waypoint> = (waypointsState as? WaypointsLoadState.Ready)?.waypoints.orEmpty()

    var showLocationSheet by remember { mutableStateOf(false) }
    var nowMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }

    LaunchedEffect(initialTab) {
        panchangViewModel.setInitialTab(initialTab)
    }

    LaunchedEffect(Unit) {
        while (true) {
            nowMillis = System.currentTimeMillis()
            delay(1_000L)
        }
    }

    val gpsGranted = locationController.status as? LocationStatus.Granted
    LaunchedEffect(settings, gpsGranted?.latitude, gpsGranted?.longitude, gpsGranted?.altitudeMeters) {
        panchangViewModel.onInputsChanged(
            settings = settings,
            gpsLat = gpsGranted?.latitude,
            gpsLon = gpsGranted?.longitude,
            gpsAlt = gpsGranted?.altitudeMeters,
        )
    }

    val location = uiState.location
    val timeZone = remember(location?.timeZoneId) {
        TimeZone.getTimeZone(location?.timeZoneId ?: TimeZone.getDefault().id)
    }
    val locationSubtitle = remember(location, settings.privacyModeEnabled) {
        when {
            location == null -> context.getString(R.string.panchang_missing_location_title)
            location.label.isNotBlank() -> location.label
            settings.privacyModeEnabled -> context.getString(R.string.settings_panchang_city_gps)
            else -> Formatters.formatCoordinatesLine(
                location.latitude,
                location.longitude,
                settings.coordinateFormat,
            )
        }
    }

    Scaffold(
        modifier = modifier
            .fillMaxSize()
            .testTag("panchang_screen"),
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = stringResource(R.string.panchang_screen_title),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = locationSubtitle,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                },
                navigationIcon = {
                    IconButton(
                        onClick = onNavigateBack,
                        modifier = Modifier.testTag("panchang_back_button"),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.settings_back_description),
                        )
                    }
                },
                actions = {
                    IconButton(
                        onClick = { showLocationSheet = true },
                        modifier = Modifier.testTag("panchang_location_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.LocationOn,
                            contentDescription = stringResource(R.string.panchang_location_cd),
                        )
                    }
                    IconButton(
                        onClick = onOpenSettings,
                        modifier = Modifier.testTag("panchang_settings_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Settings,
                            contentDescription = stringResource(R.string.panchang_settings_cd),
                        )
                    }
                },
            )
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            val tabs = PanchangTab.entries
            PrimaryTabRow(selectedTabIndex = uiState.selectedTab.ordinal) {
                tabs.forEach { tab ->
                    val labelRes = when (tab) {
                        PanchangTab.TODAY -> R.string.panchang_tab_today
                        PanchangTab.MUHURAT -> R.string.panchang_tab_muhurat
                        PanchangTab.CALENDAR -> R.string.panchang_tab_calendar
                        PanchangTab.NAMAZ -> R.string.panchang_tab_namaz
                    }
                    Tab(
                        selected = uiState.selectedTab == tab,
                        onClick = { panchangViewModel.selectTab(tab) },
                        modifier = Modifier.testTag("panchang_tab_${tab.name.lowercase()}"),
                        text = {
                            Text(
                                text = stringResource(labelRes),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        },
                    )
                }
            }

            if (location == null) {
                MissingLocationState(
                    onPickCity = { showLocationSheet = true },
                )
            } else {
                // Day Switcher Header (for Today, Muhurat, and Namaz tabs)
                if (uiState.selectedTab != PanchangTab.CALENDAR) {
                    DateNavigationStrip(
                        year = uiState.selectedYear,
                        month1Based = uiState.selectedMonth1Based,
                        day = uiState.selectedDay,
                        timeZone = timeZone,
                        onPrevDay = { panchangViewModel.shiftDay(-1) },
                        onToday = panchangViewModel::jumpToToday,
                        onNextDay = { panchangViewModel.shiftDay(1) },
                    )
                }

                when (uiState.selectedTab) {
                    PanchangTab.TODAY -> {
                        val daily = uiState.dailyPanchang
                        if (daily == null) {
                            LoadingBox()
                        } else {
                            PanchangTodayTab(
                                panchang = daily,
                                nowMillis = nowMillis,
                                location = location,
                                savedPlaces = savedPlaces,
                                targetWaypoint = targetWaypoint,
                                settings = settings,
                                timeZone = timeZone,
                                onSetShowDishashoolOnDial = onSetShowDishashoolOnDial,
                            )
                        }
                    }

                    PanchangTab.MUHURAT -> {
                        val daily = uiState.dailyPanchang
                        if (daily == null) {
                            LoadingBox()
                        } else {
                            PanchangMuhuratTab(
                                muhurat = daily.muhurat,
                                nowMillis = nowMillis,
                                settings = settings,
                                timeZone = timeZone,
                            )
                        }
                    }

                    PanchangTab.CALENDAR -> {
                        PanchangCalendarTab(
                            calendarYear = uiState.calendarYear,
                            calendarMonth1Based = uiState.calendarMonth1Based,
                            selectedYear = uiState.selectedYear,
                            selectedMonth1Based = uiState.selectedMonth1Based,
                            selectedDay = uiState.selectedDay,
                            summaries = uiState.monthSummaries,
                            isComputing = uiState.isComputingMonth,
                            settings = settings,
                            onPrevMonth = { panchangViewModel.shiftCalendarMonth(-1) },
                            onNextMonth = { panchangViewModel.shiftCalendarMonth(1) },
                            onSelectDay = panchangViewModel::openDayFromCalendar,
                        )
                    }

                    PanchangTab.NAMAZ -> {
                        val prayers = uiState.dailyPrayerTimes
                        if (prayers == null) {
                            LoadingBox()
                        } else {
                            PanchangNamazTab(
                                prayerTimes = prayers,
                                nowMillis = nowMillis,
                                settings = settings,
                                timeZone = timeZone,
                                onShiftDay = panchangViewModel::shiftDay,
                                onOpenQibla = onOpenQibla,
                                onVerifyPrayerTimesOnline = onVerifyPrayerTimesOnline,
                            )
                        }
                    }
                }
            }
        }
    }

    if (showLocationSheet) {
        PanchangLocationSheet(
            savedPlaces = savedPlaces,
            currentCityId = settings.panchangCityId,
            onUseGps = panchangViewModel::useCurrentGps,
            onSelectCity = { city -> panchangViewModel.selectCity(city.id) },
            onSelectCustomLocation = panchangViewModel::selectCustomLocation,
            onDismiss = { showLocationSheet = false },
        )
    }
}

@Composable
private fun DateNavigationStrip(
    year: Int,
    month1Based: Int,
    day: Int,
    timeZone: TimeZone,
    onPrevDay: () -> Unit,
    onToday: () -> Unit,
    onNextDay: () -> Unit,
) {
    val label = remember(year, month1Based, day, timeZone) {
        val cal = Calendar.getInstance(timeZone).apply {
            clear()
            set(year, month1Based - 1, day, 12, 0, 0)
        }
        Formatters.formatDateInTimeZone(cal.timeInMillis, "EEE, d MMM yyyy", timeZone)
    }
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            IconButton(
                onClick = onPrevDay,
                modifier = Modifier.testTag("panchang_prev_day"),
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                    contentDescription = stringResource(R.string.panchang_prev_day_cd),
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                )
                TextButton(
                    onClick = onToday,
                    modifier = Modifier.testTag("panchang_today_button"),
                ) {
                    Text(stringResource(R.string.panchang_today_action))
                }
            }
            IconButton(
                onClick = onNextDay,
                modifier = Modifier.testTag("panchang_next_day"),
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = stringResource(R.string.panchang_next_day_cd),
                )
            }
        }
    }
}

@Composable
private fun MissingLocationState(onPickCity: () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
        ) {
            Column(
                modifier = Modifier.padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Icon(
                    imageVector = Icons.Filled.LocationOn,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                )
                Text(
                    text = stringResource(R.string.panchang_missing_location_title),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = stringResource(R.string.panchang_missing_location_body),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
                Spacer(modifier = Modifier.height(4.dp))
                Button(
                    onClick = onPickCity,
                    modifier = Modifier.testTag("panchang_choose_city_cta"),
                ) {
                    Text(stringResource(R.string.panchang_pick_city_action))
                }
            }
        }
    }
}

@Composable
private fun LoadingBox() {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        CircularProgressIndicator()
    }
}
