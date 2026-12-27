package com.compass.app.ui.metal

import android.os.SystemClock
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.HelpOutline
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.compass.app.R
import com.compass.app.data.AppSettings
import com.compass.app.data.HapticStrength
import com.compass.app.sensors.MetalDetectorSensorMonitor
import com.compass.app.sensors.MetalSensorStatus
import com.compass.app.sensors.SensorAccuracy
import com.compass.app.utils.CalibrationGateStatus
import com.compass.app.utils.MetalAudioStyle
import com.compass.app.utils.MetalDetectorEngine
import com.compass.app.utils.MetalDetectorReading
import com.compass.app.utils.MetalDetectorSensitivity
import com.compass.app.utils.MetalGraphPoint
import com.compass.app.utils.MetalToneSynthesizer
import com.compass.app.utils.SensorBias
import com.compass.app.utils.computeMetalBeepParameters
import com.compass.app.utils.computeMetalToneParameters
import java.util.concurrent.atomic.AtomicInteger
import kotlin.math.abs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val HAPTIC_CONTINUOUS_LIMIT_MS = 3_500L
private const val MAX_GRAPH_POINTS = 500
private const val MIN_GRAPH_WINDOW_SEC = 10
private const val MAX_GRAPH_WINDOW_SEC = 30

/**
 * Full-screen offline Metal / EMF Detector tool.
 *
 * - Samples `TYPE_MAGNETIC_FIELD` (~100 Hz with fallback), `TYPE_GAME_ROTATION_VECTOR`, and
 *   `TYPE_GYROSCOPE` strictly while visible (lifecycle STARTED/RESUMED).
 * - Uses rotation-invariant bias-corrected magnitude `||B - bias||` with adaptive threshold `T`,
 *   Motion & Pinpoint modes, stability-gated calibration, and guided 8-second sphere-fit sensor
 *   bias calibration.
 * - Zero network access, zero new permissions, zero sensor logging.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MetalDetectorScreen(
    settings: AppSettings,
    isDarkTheme: Boolean,
    onNavigateBack: () -> Unit,
    onSelectSensitivity: (MetalDetectorSensitivity) -> Unit,
    onSelectAudioStyle: (MetalAudioStyle) -> Unit,
    onSetHapticsEnabled: (Boolean) -> Unit,
    onSaveSensorBias: (SensorBias) -> Unit,
    onClearSensorBias: () -> Unit,
    onDismissLimitsInfoForever: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val haptic = LocalHapticFeedback.current
    val coroutineScope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    val calibratedSnackbar = stringResource(R.string.metal_detector_calibrated_snackbar)
    val holdStillSnackbar = stringResource(R.string.metal_detector_hold_still_snackbar)
    val biasClearedSnackbar = stringResource(R.string.metal_detector_sensor_cal_cleared_snackbar)

    val sensorMonitor = remember(context) { MetalDetectorSensorMonitor(context.applicationContext) }
    SideEffect { sensorMonitor.updateSensorBias(settings.metalDetectorSensorBias) }
    var sensorStatus by remember { mutableStateOf<MetalSensorStatus>(MetalSensorStatus.WaitingForSensor) }
    var activeMode by remember(settings.metalDetectorDefaultMode) {
        mutableStateOf(settings.metalDetectorDefaultMode)
    }

    val engine = remember {
        MetalDetectorEngine(
            sensitivity = settings.metalDetectorSensitivity,
            mode = settings.metalDetectorDefaultMode,
            sensorBias = settings.metalDetectorSensorBias,
        )
    }
    val synthesizer = remember(context) { MetalToneSynthesizer(context) }

    LaunchedEffect(settings.metalDetectorSensitivity) { engine.setSensitivity(settings.metalDetectorSensitivity) }
    LaunchedEffect(activeMode) { engine.setMode(activeMode) }
    LaunchedEffect(settings.metalDetectorSensorBias) { engine.setSensorBias(settings.metalDetectorSensorBias) }

    var reading by remember { mutableStateOf(MetalDetectorReading(mode = activeMode)) }
    val graphDeque = remember { ArrayDeque<MetalGraphPoint>() }
    var graphPoints by remember { mutableStateOf<List<MetalGraphPoint>>(emptyList()) }
    var lastUiEmitMs by remember { mutableLongStateOf(0L) }
    var showAxesOverlay by remember { mutableStateOf(false) }
    var showSensorCalDialog by remember { mutableStateOf(false) }
    var showFindSpotDialog by remember { mutableStateOf(false) }
    var isScreenStarted by remember { mutableStateOf(true) }
    var lastRecalibrationEventCount by remember { mutableIntStateOf(0) }
    var wasHoldingStill by remember { mutableStateOf(false) }
    val latestShowCalDialog by rememberUpdatedState(showSensorCalDialog)
    val latestGraphWindowSec by rememberUpdatedState(settings.metalDetectorGraphWindowSeconds)
    val latestHapticStrength by rememberUpdatedState(settings.hapticStrength)
    val calibrationSampleSink = remember {
        java.util.concurrent.atomic.AtomicReference<((com.compass.app.utils.MagneticSample) -> Unit)?>(null)
    }

    val liveSignalLevelRef = remember { AtomicInteger(0) }

    DisposableEffect(lifecycleOwner, synthesizer) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START, Lifecycle.Event.ON_RESUME -> isScreenStarted = true
                Lifecycle.Event.ON_PAUSE, Lifecycle.Event.ON_STOP -> {
                    isScreenStarted = false
                    liveSignalLevelRef.set(0)
                    synthesizer.stopAll()
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            liveSignalLevelRef.set(0)
            synthesizer.release()
        }
    }

    LaunchedEffect(sensorMonitor, lifecycleOwner) {
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            sensorMonitor.observeMagnetometer().collect { status ->
                if (status !is MetalSensorStatus.Active) {
                    sensorStatus = status
                    liveSignalLevelRef.set(0)
                    return@collect
                }
                if (sensorStatus !is MetalSensorStatus.Active ||
                    (sensorStatus as? MetalSensorStatus.Active)?.accuracy != status.accuracy ||
                    (sensorStatus as? MetalSensorStatus.Active)?.hasGyroscope != status.hasGyroscope
                ) {
                    sensorStatus = status
                }

                if (status.recalibrationEventCount > lastRecalibrationEventCount) {
                    lastRecalibrationEventCount = status.recalibrationEventCount
                    engine.onSensorAccuracyChangedOrRecalibrated()
                    graphDeque.clear()
                    graphPoints = emptyList()
                    liveSignalLevelRef.set(0)
                }

                if (latestShowCalDialog) {
                    liveSignalLevelRef.set(0)
                    calibrationSampleSink.get()?.invoke(status.sample)
                    return@collect
                }

                val processed = engine.processSample(status.sample) ?: return@collect
                val justCompletedPendingCalibration = wasHoldingStill &&
                    processed.calibrationGateStatus == CalibrationGateStatus.CALIBRATED
                wasHoldingStill = processed.calibrationGateStatus == CalibrationGateStatus.HOLD_STILL
                if (justCompletedPendingCalibration) {
                    graphDeque.clear()
                    graphPoints = emptyList()
                    if (latestHapticStrength != HapticStrength.OFF) {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    }
                    coroutineScope.launch { snackbarHostState.showSnackbar(calibratedSnackbar) }
                }

                liveSignalLevelRef.set(processed.signalLevel)

                val windowMs = latestGraphWindowSec.coerceIn(MIN_GRAPH_WINDOW_SEC, MAX_GRAPH_WINDOW_SEC) * 1_000L
                graphDeque.addLast(
                    MetalGraphPoint(
                        timestampMillis = processed.timestampMillis,
                        deltaUt = processed.smoothedDeltaUt,
                        deltaXUt = processed.deltaXUt,
                        deltaYUt = processed.deltaYUt,
                        deltaZUt = processed.deltaZUt,
                    ),
                )
                val cutoffTs = processed.timestampMillis - windowMs
                while (graphDeque.size > 1 && graphDeque.first().timestampMillis < cutoffTs) {
                    graphDeque.removeFirst()
                }
                while (graphDeque.size > MAX_GRAPH_POINTS) {
                    graphDeque.removeFirst()
                }

                val uiDue = lastUiEmitMs == 0L ||
                    (processed.timestampMillis - lastUiEmitMs) >= 33L ||
                    processed.calibrationGateStatus != reading.calibrationGateStatus
                if (uiDue) {
                    lastUiEmitMs = processed.timestampMillis
                    reading = processed
                    graphPoints = graphDeque.toList()
                }
            }
        }
    }

    LaunchedEffect(
        isScreenStarted,
        settings.metalDetectorAudioStyle,
        showSensorCalDialog,
        sensorStatus is MetalSensorStatus.Active,
    ) {
        val style = settings.metalDetectorAudioStyle
        if (!isScreenStarted || showSensorCalDialog || style == MetalAudioStyle.OFF || sensorStatus !is MetalSensorStatus.Active) {
            synthesizer.stopAll()
            return@LaunchedEffect
        }
        withContext(Dispatchers.Default) {
            try {
                while (isActive) {
                    val level = liveSignalLevelRef.get()
                    if (level <= 0 || !synthesizer.canPlayAudio()) {
                        synthesizer.fadeOutAndStopContinuous()
                        delay(35L)
                        continue
                    }

                    when (style) {
                        MetalAudioStyle.TONE -> {
                            val tone = computeMetalToneParameters(level)
                            if (tone.shouldSound) {
                                synthesizer.writeContinuousToneChunk(tone.frequencyHz, tone.amplitude)
                            } else {
                                synthesizer.fadeOutAndStopContinuous()
                                delay(35L)
                            }
                        }

                        MetalAudioStyle.PULSE -> {
                            val params = computeMetalBeepParameters(level)
                            if (!params.shouldSound) {
                                synthesizer.fadeOutAndStopContinuous()
                                delay(40L)
                            } else if (params.isContinuous) {
                                val tone = computeMetalToneParameters(level)
                                synthesizer.writeContinuousToneChunk(params.pitchHz, tone.amplitude)
                            } else {
                                synthesizer.playBeepPulse(params.pitchHz, params.pulseDurationMillis)
                                val waitMs = (params.intervalMillis - params.pulseDurationMillis).coerceAtLeast(30L)
                                var remaining = waitMs
                                while (remaining > 0L && isActive) {
                                    val step = minOf(remaining, 40L)
                                    delay(step)
                                    remaining -= step
                                    val latestLevel = liveSignalLevelRef.get()
                                    if (latestLevel - level >= 12 || latestLevel == 0) break
                                }
                            }
                        }

                        MetalAudioStyle.OFF -> {
                            synthesizer.stopAll()
                            break
                        }
                    }
                }
            } finally {
                synthesizer.stopAll()
            }
        }
    }

    LaunchedEffect(
        isScreenStarted,
        showSensorCalDialog,
        settings.metalDetectorHapticsEnabled,
        settings.hapticStrength,
        sensorStatus is MetalSensorStatus.Active,
    ) {
        if (!isScreenStarted ||
            showSensorCalDialog ||
            !settings.metalDetectorHapticsEnabled ||
            settings.hapticStrength == HapticStrength.OFF ||
            sensorStatus !is MetalSensorStatus.Active
        ) {
            return@LaunchedEffect
        }
        val feedbackType = when (settings.hapticStrength) {
            HapticStrength.STRONG -> HapticFeedbackType.LongPress
            HapticStrength.LIGHT -> HapticFeedbackType.TextHandleMove
            HapticStrength.OFF -> return@LaunchedEffect
        }
        var steadyAnchorLevel = -1
        var steadySinceMs = SystemClock.elapsedRealtime()

        while (isActive) {
            val level = liveSignalLevelRef.get()
            val nowMs = SystemClock.elapsedRealtime()
            if (level <= 0) {
                steadyAnchorLevel = 0
                steadySinceMs = nowMs
                delay(70L)
                continue
            }
            if (steadyAnchorLevel <= 0 || abs(level - steadyAnchorLevel) >= 5) {
                steadyAnchorLevel = level
                steadySinceMs = nowMs
            }
            if ((nowMs - steadySinceMs) >= HAPTIC_CONTINUOUS_LIMIT_MS) {
                delay(120L)
                continue
            }
            val params = computeMetalBeepParameters(level)
            if (params.shouldSound) {
                haptic.performHapticFeedback(feedbackType)
                val intervalMs = if (params.isContinuous) 115L else params.intervalMillis
                delay(intervalMs.coerceAtLeast(80L))
            } else {
                delay(70L)
            }
        }
    }

    val activeSensor = sensorStatus as? MetalSensorStatus.Active
    val currentAccuracy = activeSensor?.accuracy ?: SensorAccuracy.MEDIUM
    val isLowAccuracy = activeSensor != null &&
        (currentAccuracy == SensorAccuracy.LOW || currentAccuracy == SensorAccuracy.UNRELIABLE)

    val accuracyLabel = when (currentAccuracy) {
        SensorAccuracy.HIGH -> stringResource(R.string.accuracy_high)
        SensorAccuracy.MEDIUM -> stringResource(R.string.accuracy_medium)
        SensorAccuracy.LOW -> stringResource(R.string.accuracy_low)
        SensorAccuracy.UNRELIABLE -> stringResource(R.string.accuracy_unreliable)
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets.safeDrawing,
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = stringResource(R.string.metal_detector_title),
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                    )
                },
                navigationIcon = {
                    IconButton(
                        onClick = {
                            synthesizer.stopAll()
                            onNavigateBack()
                        },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("metal_back_button"),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                            contentDescription = stringResource(R.string.metal_detector_back_description),
                        )
                    }
                },
                actions = {
                    IconButton(
                        onClick = { showFindSpotDialog = true },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("metal_help_spot_icon_button"),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.HelpOutline,
                            contentDescription = stringResource(R.string.metal_detector_help_description),
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                    titleContentColor = MaterialTheme.colorScheme.onBackground,
                    navigationIconContentColor = MaterialTheme.colorScheme.onBackground,
                    actionIconContentColor = MaterialTheme.colorScheme.onBackground,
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
            when (sensorStatus) {
                MetalSensorStatus.NoMagnetometer -> {
                    NoMagnetometerMessage(
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(max = 560.dp)
                            .padding(24.dp),
                    )
                }

                MetalSensorStatus.WaitingForSensor -> {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        CircularProgressIndicator(color = MaterialTheme.colorScheme.primary, strokeWidth = 3.dp)
                        Spacer(modifier = Modifier.height(16.dp))
                        Text(
                            text = stringResource(R.string.metal_detector_waiting_sensor),
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }

                is MetalSensorStatus.Active -> {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .widthIn(max = 640.dp)
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        MetalStatusAndBannersSection(
                            reading = reading,
                            accuracyLabel = accuracyLabel,
                            isLowAccuracy = isLowAccuracy,
                            isBiasCalibrated = settings.metalDetectorSensorBias.isCalibrated,
                            showLimitsInfo = !settings.hasShownMetalDetectorInfo,
                            isDarkTheme = isDarkTheme,
                            onOpenSensorCal = { showSensorCalDialog = true },
                            onDismissLimitsInfoForever = onDismissLimitsInfoForever,
                        )

                        MetalGaugeAndMetricsCard(
                            reading = reading,
                            activeMode = activeMode,
                            sensitivity = settings.metalDetectorSensitivity,
                            isDarkTheme = isDarkTheme,
                            onSelectMode = { activeMode = it },
                            onSelectSensitivity = onSelectSensitivity,
                        )

                        MetalDetectorControlsSection(
                            activeMode = activeMode,
                            audioStyle = settings.metalDetectorAudioStyle,
                            hapticsEnabled = settings.metalDetectorHapticsEnabled,
                            onCalibrateHere = {
                                val acceptedImmediately = engine.calibrateHere()
                                if (acceptedImmediately) {
                                    graphDeque.clear()
                                    graphPoints = emptyList()
                                    liveSignalLevelRef.set(0)
                                    synthesizer.fadeOutAndStopContinuous()
                                    if (settings.hapticStrength != HapticStrength.OFF) {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    }
                                    coroutineScope.launch { snackbarHostState.showSnackbar(calibratedSnackbar) }
                                } else {
                                    wasHoldingStill = true
                                    coroutineScope.launch { snackbarHostState.showSnackbar(holdStillSnackbar) }
                                }
                            },
                            onOpenSensorCal = { showSensorCalDialog = true },
                            onOpenFindSpot = { showFindSpotDialog = true },
                            onSelectAudioStyle = onSelectAudioStyle,
                            onSetHapticsEnabled = onSetHapticsEnabled,
                        )

                        MetalLiveGraphCard(
                            points = graphPoints,
                            windowSeconds = settings.metalDetectorGraphWindowSeconds,
                            fullScaleDeltaUt = settings.metalDetectorSensitivity.fullScaleDeltaUt,
                            thresholdUt = reading.thresholdUt,
                            showAxesOverlay = showAxesOverlay,
                            isDarkTheme = isDarkTheme,
                            onToggleAxesOverlay = { showAxesOverlay = !showAxesOverlay },
                        )

                        MetalGuideAndSafetyCards(isDarkTheme = isDarkTheme)

                        Spacer(modifier = Modifier.height(16.dp))
                    }
                }
            }
        }
    }

    if (showSensorCalDialog) {
        SensorBiasCalibrationDialog(
            latestRawSample = activeSensor?.sample,
            currentBias = settings.metalDetectorSensorBias,
            isDarkTheme = isDarkTheme,
            onSaveBias = { bias ->
                onSaveSensorBias(bias)
                graphDeque.clear()
                graphPoints = emptyList()
            },
            onClearBias = {
                onClearSensorBias()
                graphDeque.clear()
                graphPoints = emptyList()
                coroutineScope.launch { snackbarHostState.showSnackbar(biasClearedSnackbar) }
            },
            onDismiss = { showSensorCalDialog = false },
            onRegisterSampleSink = { sink -> calibrationSampleSink.set(sink) },
        )
    }

    if (showFindSpotDialog) {
        FindSensorSpotHelpDialog(onDismiss = { showFindSpotDialog = false })
    }
}
