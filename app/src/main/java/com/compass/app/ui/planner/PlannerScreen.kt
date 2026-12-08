package com.compass.app.ui.planner

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.CenterFocusStrong
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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
import com.compass.app.data.SavePlanResult
import com.compass.app.data.Waypoint
import com.compass.app.data.WaypointsLoadState
import com.compass.app.location.LocationStatus
import com.compass.app.location.rememberLocationState
import com.compass.app.utils.Formatters
import kotlinx.coroutines.launch

/**
 * Full offline Photographer's Alignment Planner screen:
 * - Target & Observer definition (3 input methods: Place/Coords + curvature, Aim & Capture, Manual angles)
 * - Find dates tab (background search with progress/cancel, filters, badges, horizon strip detail sheet)
 * - Find spot tab (standing spot solver, compass navigation CTA, photography helper card)
 * - Scout tab (live AR camera / flat horizon strip with full-day body arc and time slider)
 * - Encrypted saved plans (up to 20) & one-time Limits/Accuracy honesty dialog.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlannerScreen(
    settings: AppSettings,
    declinationDegrees: Float?,
    waypointsState: WaypointsLoadState,
    onNavigateBack: () -> Unit,
    onNavigateSpotWithCompass: (name: String, lat: Double, lon: Double) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val plannerViewModel: PlannerViewModel = viewModel(
        factory = remember(context) {
            AppContainer.getInstance(context.applicationContext).plannerViewModelFactory()
        },
    )
    val uiState by plannerViewModel.uiState.collectAsStateWithLifecycle()
    val plansState by plannerViewModel.plansState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    val savedPlaces: List<Waypoint> = (waypointsState as? WaypointsLoadState.Ready)?.waypoints.orEmpty()

    var showTargetSheet by remember { mutableStateOf(false) }
    var showAimSheet by remember { mutableStateOf(false) }
    var showPlansSheet by remember { mutableStateOf(false) }
    var showLimitsDialog by remember { mutableStateOf(false) }

    val planSavedMsg = stringResource(R.string.planner_plans_saved_snackbar)
    val planFullMsg = stringResource(R.string.planner_plans_full_snackbar)
    val planInvalidMsg = stringResource(R.string.planner_plans_invalid_snackbar)
    val calendarUnavailableMsg = stringResource(R.string.planner_calendar_unavailable)
    val shareChooserTitle = stringResource(R.string.planner_share_chooser)

    LaunchedEffect(settings) {
        plannerViewModel.applyInitialSettings(settings)
        if (!settings.hasShownPlannerLimitsInfo) {
            showLimitsDialog = true
            plannerViewModel.markLimitsInfoShown()
        }
    }

    LaunchedEffect(uiState.lastSaveResult) {
        when (uiState.lastSaveResult) {
            SavePlanResult.SUCCESS -> {
                plannerViewModel.consumeSaveResult()
                snackbarHostState.showSnackbar(planSavedMsg)
            }
            SavePlanResult.STORAGE_FULL -> {
                plannerViewModel.consumeSaveResult()
                snackbarHostState.showSnackbar(planFullMsg)
            }
            SavePlanResult.INVALID_INPUT -> {
                plannerViewModel.consumeSaveResult()
                snackbarHostState.showSnackbar(planInvalidMsg)
            }
            null -> Unit
        }
    }

    // Observe current GPS passively for Observer = Current GPS
    val locationController = rememberLocationState(
        isTripActive = false,
        onLiveFix = { fix ->
            plannerViewModel.onLiveGpsUpdated(fix.latitude, fix.longitude, fix.altitudeMeters)
        },
    )
    LaunchedEffect(locationController.status) {
        val status = locationController.status
        if (status is LocationStatus.Granted) {
            plannerViewModel.onLiveGpsUpdated(status.latitude, status.longitude, status.altitudeMeters)
        }
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        contentWindowInsets = WindowInsets.safeDrawing,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = stringResource(R.string.planner_screen_title),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                navigationIcon = {
                    IconButton(
                        onClick = onNavigateBack,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("planner_back_button"),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                            contentDescription = stringResource(R.string.settings_back_description),
                        )
                    }
                },
                actions = {
                    IconButton(
                        onClick = { showPlansSheet = true },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("planner_saved_plans_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.BookmarkBorder,
                            contentDescription = stringResource(R.string.planner_saved_plans_cd),
                        )
                    }
                    IconButton(
                        onClick = { showLimitsDialog = true },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("planner_limits_info_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Info,
                            contentDescription = stringResource(R.string.planner_limits_info_cd),
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                ),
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
                    .fillMaxSize()
                    .widthIn(max = 640.dp),
            ) {
                // Compact Observer & Target summary bar
                TargetAndObserverSummaryCard(
                    uiState = uiState,
                    settings = settings,
                    onEditClick = { showTargetSheet = true },
                    onAimClick = { showAimSheet = true },
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                )

                // 3 primary tabs: Find dates, Find spot, Scout
                PrimaryTabRow(
                    selectedTabIndex = uiState.selectedTab.ordinal,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Tab(
                        selected = uiState.selectedTab == PlannerTab.FIND_DATES,
                        onClick = { plannerViewModel.selectTab(PlannerTab.FIND_DATES) },
                        text = { Text(stringResource(R.string.planner_tab_find_dates)) },
                        modifier = Modifier.testTag("planner_tab_find_dates"),
                    )
                    Tab(
                        selected = uiState.selectedTab == PlannerTab.FIND_SPOT,
                        onClick = { plannerViewModel.selectTab(PlannerTab.FIND_SPOT) },
                        text = { Text(stringResource(R.string.planner_tab_find_spot)) },
                        modifier = Modifier.testTag("planner_tab_find_spot"),
                    )
                    Tab(
                        selected = uiState.selectedTab == PlannerTab.SCOUT,
                        onClick = { plannerViewModel.selectTab(PlannerTab.SCOUT) },
                        text = { Text(stringResource(R.string.planner_tab_scout)) },
                        modifier = Modifier.testTag("planner_tab_scout"),
                    )
                }

                Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                    when (uiState.selectedTab) {
                        PlannerTab.FIND_DATES -> PlannerFindDatesTab(
                            uiState = uiState,
                            timeFormat = settings.timeFormat,
                            onSelectBody = plannerViewModel::setBodyChoice,
                            onSelectAlignmentType = plannerViewModel::setAlignmentType,
                            onToleranceChanged = plannerViewModel::setToleranceDeg,
                            onSelectRangeDays = plannerViewModel::setRangeDays,
                            onSelectMinMoonIllumination = plannerViewModel::setMinMoonIllumination,
                            onSelectSkyCondition = plannerViewModel::setSkyCondition,
                            onSelectTimeWindow = plannerViewModel::setTimeWindow,
                            onStartSearch = { plannerViewModel.startSearch(settings.plannerRefractionEnabled) },
                            onCancelSearch = plannerViewModel::cancelSearch,
                            onSelectMatch = plannerViewModel::selectMatch,
                        )

                        PlannerTab.FIND_SPOT -> PlannerFindSpotTab(
                            uiState = uiState,
                            distanceUnit = settings.distanceUnit,
                            coordinateFormat = settings.coordinateFormat,
                            timeFormat = settings.timeFormat,
                            onSelectSpotBody = { body ->
                                plannerViewModel.setSpotBody(body, settings.plannerRefractionEnabled)
                            },
                            onSpotTimeChanged = { ts ->
                                plannerViewModel.setSpotTimeMillis(ts, settings.plannerRefractionEnabled)
                            },
                            onNavigateSpotWithCompass = onNavigateSpotWithCompass,
                            onFocalLengthChanged = plannerViewModel::setFocalLengthMm,
                            onSensorPresetChanged = plannerViewModel::setSensorPreset,
                            onEditTargetClick = { showTargetSheet = true },
                        )

                        PlannerTab.SCOUT -> PlannerScoutTab(
                            uiState = uiState,
                            declinationDegrees = declinationDegrees,
                            smoothing = settings.headingSmoothing,
                            applyRefraction = settings.plannerRefractionEnabled,
                            timeFormat = settings.timeFormat,
                            onSelectScoutBody = plannerViewModel::setScoutBody,
                            onScoutTimeChanged = plannerViewModel::setScoutTimeMillis,
                        )
                    }
                }
            }
        }
    }

    if (showTargetSheet) {
        PlannerTargetAndObserverSheet(
            uiState = uiState,
            savedPlaces = savedPlaces,
            onSetObserver = plannerViewModel::setObserverManual,
            onSetTargetFromCoords = plannerViewModel::updateTargetFromCoordinates,
            onSetTargetManual = plannerViewModel::updateTargetFromManualAngles,
            onOpenAimCapture = { showAimSheet = true },
            onDismiss = { showTargetSheet = false },
        )
    }

    if (showAimSheet) {
        PlannerAimCaptureSheet(
            declinationDegrees = declinationDegrees,
            smoothing = settings.headingSmoothing,
            onCaptured = plannerViewModel::captureTargetFromAim,
            onDismiss = { showAimSheet = false },
        )
    }

    if (showPlansSheet) {
        val defaultName = uiState.target.name.ifBlank { stringResource(R.string.planner_target_default_name) }
        PlannerSavedPlansSheet(
            plansState = plansState,
            defaultPlanName = defaultName,
            canSaveCurrent = uiState.observerLat != null && uiState.observerLon != null,
            timeFormat = settings.timeFormat,
            onSavePlan = plannerViewModel::saveCurrentPlan,
            onLoadPlan = { plan ->
                plannerViewModel.loadPlan(plan)
                showPlansSheet = false
            },
            onDeletePlan = plannerViewModel::deletePlan,
            onResetCorrupted = plannerViewModel::resetCorruptedPlans,
            onDismiss = { showPlansSheet = false },
        )
    }

    uiState.selectedMatch?.let { match ->
        PlannerMatchDetailSheet(
            match = match,
            target = uiState.target,
            observerLat = uiState.observerLat ?: 0.0,
            observerLon = uiState.observerLon ?: 0.0,
            observerElevationMeters = uiState.observerElevationMeters,
            applyRefraction = settings.plannerRefractionEnabled,
            timeFormat = settings.timeFormat,
            onOpenScout = { plannerViewModel.openMatchInScout(match) },
            onOpenFindSpot = {
                plannerViewModel.openMatchInFindSpot(match, settings.plannerRefractionEnabled)
            },
            onAddToCalendar = {
                val launched = PlannerFormatting.launchAddToCalendar(
                    context = context,
                    match = match,
                    target = uiState.target,
                    timeFormat = settings.timeFormat,
                )
                if (!launched) {
                    scope.launch { snackbarHostState.showSnackbar(calendarUnavailableMsg) }
                }
            },
            onShareText = {
                val summary = PlannerFormatting.buildShareSummary(match, uiState.target, settings.timeFormat)
                PlannerFormatting.launchShareText(context, shareChooserTitle, summary)
            },
            onDismiss = { plannerViewModel.selectMatch(null) },
        )
    }

    if (showLimitsDialog) {
        PlannerLimitsDialog(onDismiss = { showLimitsDialog = false })
    }
}

@Composable
private fun TargetAndObserverSummaryCard(
    uiState: PlannerUiState,
    settings: AppSettings,
    onEditClick: () -> Unit,
    onAimClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val targetLabel = uiState.target.name.ifBlank { stringResource(R.string.planner_target_default_name) }
    val targetSummary = if (uiState.target.distanceMeters != null) {
        stringResource(
            R.string.planner_target_summary_dist_format,
            uiState.target.azimuthDeg,
            uiState.target.topElevationDeg,
            PlannerFormatting.formatDistance(uiState.target.distanceMeters, settings.distanceUnit),
        )
    } else {
        stringResource(
            R.string.planner_target_summary_format,
            uiState.target.azimuthDeg,
            uiState.target.topElevationDeg,
        )
    }
    val obsSummary = if (uiState.observerLat != null && uiState.observerLon != null) {
        Formatters.formatCoordinatesLine(uiState.observerLat, uiState.observerLon, settings.coordinateFormat)
    } else {
        stringResource(R.string.planner_observer_waiting_gps)
    }

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = "$targetLabel · $targetSummary",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = obsSummary,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            FilledTonalButton(
                onClick = onAimClick,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("planner_header_aim_button"),
            ) {
                Icon(Icons.Outlined.CenterFocusStrong, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.size(4.dp))
                Text(stringResource(R.string.planner_target_aim_button))
            }
            IconButton(
                onClick = onEditClick,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("planner_header_edit_button"),
            ) {
                Icon(
                    imageVector = Icons.Outlined.Edit,
                    contentDescription = stringResource(R.string.planner_target_edit_button),
                )
            }
        }
    }
}
