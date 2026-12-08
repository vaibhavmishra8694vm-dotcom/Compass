package com.compass.app.ui.birthday

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.CompareArrows
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.compass.app.AppContainer
import com.compass.app.R
import com.compass.app.data.AppSettings
import com.compass.app.data.SaveBirthPersonResult
import com.compass.app.data.SkyCatalog
import com.compass.app.data.SkyCatalogRepository
import com.compass.app.data.WaypointsLoadState
import com.compass.app.location.LocationStatus
import com.compass.app.location.rememberLocationState
import com.compass.app.ui.sky.PoleFinderMode
import com.compass.app.ui.sky.SkyCanvasView
import com.compass.app.ui.sky.SkyObjectDetailSheet
import com.compass.app.ui.sky.SkyViewMode
import com.compass.app.utils.BirthdaySkyEngine
import com.compass.app.utils.SkyAstronomyMath
import com.compass.app.utils.SkyProjectionAndEvents
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

private val SCREEN_MONTHS = listOf(
    "Jan", "Feb", "Mar", "Apr", "May", "Jun",
    "Jul", "Aug", "Sep", "Oct", "Nov", "Dec",
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BirthdaySkyScreen(
    settings: AppSettings,
    waypointsState: WaypointsLoadState,
    onNavigateBack: () -> Unit,
    onToggleSkyFavorite: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val vm: BirthdaySkyViewModel = viewModel(
        factory = remember(context) { AppContainer.getInstance(context).birthdaySkyViewModelFactory() },
    )
    val uiState by vm.uiState.collectAsStateWithLifecycle()
    val peopleState by vm.peopleState.collectAsStateWithLifecycle()
    val saveFeedback by vm.saveFeedback.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    var catalog by remember { mutableStateOf<SkyCatalog?>(null) }
    LaunchedEffect(context) {
        catalog = SkyCatalogRepository.loadCatalog(context)
    }

    val locationController = rememberLocationState()
    LaunchedEffect(locationController.status) {
        val st = locationController.status
        if (st is LocationStatus.Granted) {
            vm.onGpsLocationObserved(st.latitude, st.longitude)
        }
    }

    val savedSuccessMsg = stringResource(R.string.birthday_saved_snackbar)
    val storageFullMsg = stringResource(R.string.birthday_storage_full_snackbar)
    val shareFailedMsg = stringResource(R.string.birthday_share_failed_snackbar)
    LaunchedEffect(saveFeedback) {
        when (saveFeedback) {
            SaveBirthPersonResult.SUCCESS -> {
                snackbarHostState.showSnackbar(savedSuccessMsg)
                vm.clearSaveFeedback()
            }
            SaveBirthPersonResult.STORAGE_FULL -> {
                snackbarHostState.showSnackbar(storageFullMsg)
                vm.clearSaveFeedback()
            }
            SaveBirthPersonResult.INVALID_INPUT -> vm.clearSaveFeedback()
            null -> Unit
        }
    }

    var viewMode by remember { mutableStateOf(SkyViewMode.DOME) }
    var centerAzDeg by remember { mutableDoubleStateOf(180.0) }
    var centerAltDeg by remember { mutableDoubleStateOf(35.0) }
    var fovDeg by remember { mutableDoubleStateOf(75.0) }
    var selectedTarget by remember { mutableStateOf<SkyProjectionAndEvents.SkyTarget?>(null) }

    var showDateTimeSheet by remember { mutableStateOf(false) }
    var showPlaceSheet by remember { mutableStateOf(false) }
    var showSavedPeopleSheet by remember { mutableStateOf(false) }
    var showShareDialog by remember { mutableStateOf(false) }
    var showAccuracyDialog by remember { mutableStateOf(false) }

    BackHandler {
        when {
            selectedTarget != null -> selectedTarget = null
            else -> onNavigateBack()
        }
    }

    val displayedLocal = remember(uiState.displayedUtcMillis, uiState.utcOffsetMinutes) {
        BirthdaySkyEngine.utcToLocalParts(uiState.displayedUtcMillis, uiState.utcOffsetMinutes)
    }
    val dateChipText = String.format(
        Locale.US,
        "%d %s %d · %s · %s",
        uiState.day,
        SCREEN_MONTHS[uiState.month1Based - 1],
        uiState.year,
        if (uiState.timeUnknown) "12:00?" else formatTimeAtOffset(uiState.baseUtcMillis, uiState.utcOffsetMinutes, settings.timeFormat),
        BirthdaySkyEngine.formatUtcOffset(uiState.utcOffsetMinutes),
    )

    val shareTitle = stringResource(R.string.birthday_sky_title)
    val shareChooserTitle = stringResource(R.string.birthday_share_chooser_title)
    val offlineFooter = stringResource(R.string.birthday_share_footer_offline)

    Scaffold(
        modifier = modifier.fillMaxSize(),
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = stringResource(R.string.birthday_sky_title),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                navigationIcon = {
                    IconButton(
                        onClick = onNavigateBack,
                        modifier = Modifier.testTag("birthday_back_button"),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = stringResource(R.string.back),
                        )
                    }
                },
                actions = {
                    IconButton(
                        onClick = { showSavedPeopleSheet = true },
                        modifier = Modifier.testTag("birthday_saved_people_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.BookmarkBorder,
                            contentDescription = stringResource(R.string.birthday_saved_people_title),
                        )
                    }
                    IconButton(
                        onClick = { showShareDialog = true },
                        enabled = catalog != null && uiState.skySnapshot != null,
                        modifier = Modifier.testTag("birthday_share_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Share,
                            contentDescription = stringResource(R.string.birthday_share_dialog_title),
                        )
                    }
                    IconButton(
                        onClick = { showAccuracyDialog = true },
                        modifier = Modifier.testTag("birthday_accuracy_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Info,
                            contentDescription = stringResource(R.string.birthday_accuracy_title),
                        )
                    }
                },
            )
        },
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter,
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = 680.dp)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                // Input selector bar (Date/Time/Offset + Place)
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Surface(
                                onClick = { showDateTimeSheet = true },
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surface,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("birthday_date_time_chip"),
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Icon(
                                        Icons.Rounded.CalendarMonth,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(18.dp),
                                    )
                                    Text(
                                        text = dateChipText,
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                        Surface(
                            onClick = { showPlaceSheet = true },
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surface,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("birthday_place_chip"),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Icon(
                                    Icons.Rounded.LocationOn,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp),
                                )
                                Text(
                                    text = "${uiState.placeLabel}  (${String.format(Locale.US, "%.2f°, %.2f°", uiState.latitude, uiState.longitude)})",
                                    style = MaterialTheme.typography.labelMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }

                // Interactive Sky Canvas Card (reuses SkyCanvasView + bundled stars + constellations)
                Card(
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (uiState.compareNowAtCurrentLocation) {
                                        stringResource(R.string.birthday_sky_compare_now_header)
                                    } else {
                                        stringResource(
                                            R.string.birthday_sky_moment_header_format,
                                            displayedLocal.day,
                                            SCREEN_MONTHS[displayedLocal.month1Based - 1],
                                            displayedLocal.year,
                                            formatTimeAtOffset(uiState.displayedUtcMillis, uiState.utcOffsetMinutes, settings.timeFormat),
                                        )
                                    },
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                )
                                Text(
                                    text = stringResource(R.string.birthday_tap_object_hint),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            FilterChip(
                                selected = viewMode == SkyViewMode.DOME,
                                onClick = {
                                    viewMode = if (viewMode == SkyViewMode.DOME) SkyViewMode.LOOK_AROUND else SkyViewMode.DOME
                                },
                                leadingIcon = {
                                    Icon(
                                        imageVector = if (viewMode == SkyViewMode.DOME) Icons.Rounded.Public else Icons.Rounded.Explore,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp),
                                    )
                                },
                                label = {
                                    Text(
                                        if (viewMode == SkyViewMode.DOME) stringResource(R.string.sky_mode_dome)
                                        else stringResource(R.string.sky_mode_look),
                                    )
                                },
                                modifier = Modifier.testTag("birthday_view_mode_chip"),
                            )
                        }

                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(340.dp)
                                .clip(RoundedCornerShape(16.dp))
                                .background(Color(0xFF040A1A)),
                            contentAlignment = Alignment.Center,
                        ) {
                            val loadedCatalog = catalog
                            val snap = uiState.skySnapshot
                            if (loadedCatalog == null || snap == null) {
                                CircularProgressIndicator()
                            } else {
                                SkyCanvasView(
                                    catalog = loadedCatalog,
                                    snapshot = snap,
                                    settings = settings,
                                    viewMode = viewMode,
                                    centerAzDeg = centerAzDeg,
                                    centerAltDeg = centerAltDeg,
                                    rollDeg = 0.0,
                                    fovDeg = fovDeg,
                                    isArOverlay = false,
                                    selectedTarget = selectedTarget,
                                    findTarget = null,
                                    pathPoints = emptyList(),
                                    poleFinderMode = PoleFinderMode.NONE,
                                    onManualPanZoom = { dAz, dAlt, newFov ->
                                        centerAzDeg = SkyAstronomyMath.normalizeDeg360(centerAzDeg + dAz)
                                        centerAltDeg = (centerAltDeg + dAlt).coerceIn(-85.0, 89.0)
                                        fovDeg = newFov
                                    },
                                    onObjectTapped = { target -> selectedTarget = target },
                                    modifier = Modifier.fillMaxSize(),
                                )
                            }
                        }

                        // ±12 hours time slider
                        Column(modifier = Modifier.fillMaxWidth()) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                val offsetHr = uiState.sliderOffsetMinutes / 60.0
                                val offsetLabel = if (uiState.sliderOffsetMinutes == 0) {
                                    stringResource(R.string.birthday_slider_exact_time)
                                } else {
                                    String.format(Locale.US, "%+.1f h", offsetHr)
                                }
                                Text(
                                    text = stringResource(R.string.birthday_slider_label_format, offsetLabel),
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Medium,
                                )
                                if (uiState.sliderOffsetMinutes != 0) {
                                    TextButton(
                                        onClick = { vm.setSliderOffsetMinutes(0) },
                                        modifier = Modifier.testTag("birthday_slider_reset_button"),
                                    ) {
                                        Text(stringResource(R.string.reset))
                                    }
                                }
                            }
                            Slider(
                                value = uiState.sliderOffsetMinutes.toFloat(),
                                onValueChange = { raw ->
                                    val snapped = (raw / 15f).roundToInt() * 15
                                    vm.setSliderOffsetMinutes(snapped)
                                },
                                valueRange = -720f..720f,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("birthday_time_slider"),
                            )
                        }

                        // "Same time at your location now" comparison toggle
                        FilterChip(
                            selected = uiState.compareNowAtCurrentLocation,
                            onClick = { vm.setCompareNowAtCurrentLocation(!uiState.compareNowAtCurrentLocation) },
                            leadingIcon = {
                                Icon(
                                    Icons.AutoMirrored.Rounded.CompareArrows,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp),
                                )
                            },
                            label = { Text(stringResource(R.string.birthday_compare_now_toggle)) },
                            modifier = Modifier.testTag("birthday_compare_now_chip"),
                        )
                    }
                }

                // Day Summary Card
                uiState.daySummary?.let { daySummary ->
                    BirthdayDaySummaryCard(
                        summary = daySummary,
                        utcOffsetMinutes = uiState.utcOffsetMinutes,
                        timeFormat = settings.timeFormat,
                    )
                }

                // Birth Summary (Janm Vivaran) Card
                uiState.birthSummary?.let { birthSummary ->
                    BirthdayBirthSummaryCard(
                        summary = birthSummary,
                        timeUnknown = uiState.timeUnknown,
                    )
                }

                Spacer(Modifier.height(16.dp))
            }
        }
    }

    // Object detail sheet when tapping a star/planet/Sun/Moon
    val tapped = selectedTarget
    val activeSnap = uiState.skySnapshot
    if (tapped != null && activeSnap != null) {
        SkyObjectDetailSheet(
            target = tapped,
            snapshot = activeSnap,
            timeFormat = settings.timeFormat,
            isFavorite = tapped.id in settings.skyFavorites,
            isShowingPath = false,
            canAlign = false,
            onDismiss = { selectedTarget = null },
            onToggleFavorite = { onToggleSkyFavorite(tapped.id) },
            onFindIt = { selectedTarget = null },
            onTogglePath = {},
            onAlignToTarget = {},
        )
    }

    if (showDateTimeSheet) {
        BirthdayDateTimeSheet(
            initialYear = uiState.year,
            initialMonth1Based = uiState.month1Based,
            initialDay = uiState.day,
            initialHour = uiState.effectiveHour,
            initialMinute = uiState.effectiveMinute,
            initialTimeUnknown = uiState.timeUnknown,
            initialUtcOffsetMinutes = uiState.utcOffsetMinutes,
            isIndiaLocation = uiState.isIndiaLocation,
            onDismiss = { showDateTimeSheet = false },
            onApply = vm::updateDateTimeAndOffset,
        )
    }

    if (showPlaceSheet) {
        val waypoints = (waypointsState as? WaypointsLoadState.Ready)?.waypoints.orEmpty()
        BirthdayPlacePickerSheet(
            currentGpsLat = uiState.currentGpsLat,
            currentGpsLon = uiState.currentGpsLon,
            savedWaypoints = waypoints,
            currentLat = uiState.latitude,
            currentLon = uiState.longitude,
            onDismiss = { showPlaceSheet = false },
            onSelectPlace = vm::updatePlace,
        )
    }

    if (showSavedPeopleSheet) {
        SavedBirthPeopleSheet(
            peopleState = peopleState,
            defaultName = uiState.activePersonName,
            onDismiss = { showSavedPeopleSheet = false },
            onSaveCurrent = vm::saveCurrentAsPerson,
            onLoadPerson = vm::loadSavedPerson,
            onDeletePerson = vm::deleteSavedPerson,
            onResetCorruptedStorage = vm::resetCorruptedStorage,
        )
    }

    if (showShareDialog) {
        ShareBirthdaySkyDialog(
            defaultPersonName = uiState.activePersonName,
            onDismiss = { showShareDialog = false },
            onConfirmShare = { hidePlaceAndCoords, includeName, personName ->
                val cat = catalog
                val snap = uiState.skySnapshot
                if (cat != null && snap != null) {
                    val moonLine = uiState.daySummary?.let {
                        "${it.moonPhaseName} (${it.moonIlluminationPercent}% lit)"
                    } ?: ""
                    val coordsStr = if (hidePlaceAndCoords) {
                        ""
                    } else {
                        String.format(
                            Locale.US,
                            "%.2f°%s, %.2f°%s",
                            abs(uiState.latitude),
                            if (uiState.latitude >= 0) "N" else "S",
                            abs(uiState.longitude),
                            if (uiState.longitude >= 0) "E" else "W",
                        )
                    }
                    scope.launch {
                        val ok = BirthdaySkyShareBitmap.renderAndShare(
                            context = context,
                            catalog = cat,
                            snapshot = snap,
                            options = BirthdaySkyShareOptions(
                                hidePlaceAndCoordinates = hidePlaceAndCoords,
                                includePersonName = includeName,
                                personName = personName,
                                dateTimeText = dateChipText,
                                placeLabel = if (hidePlaceAndCoords) "" else uiState.placeLabel,
                                coordinatesText = coordsStr,
                                moonSummaryLine = moonLine,
                                footerOfflineLabel = offlineFooter,
                                shareTitle = shareTitle,
                                shareChooserTitle = shareChooserTitle,
                            ),
                        )
                        if (!ok) {
                            snackbarHostState.showSnackbar(shareFailedMsg)
                        }
                    }
                }
            },
        )
    }

    if (showAccuracyDialog) {
        BirthdaySkyAccuracyDialog(onDismiss = { showAccuracyDialog = false })
    }
}
