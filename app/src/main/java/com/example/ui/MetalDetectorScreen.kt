package com.example.ui

import android.os.SystemClock
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.HelpOutline
import androidx.compose.material.icons.outlined.Adjust
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.MyLocation
import androidx.compose.material.icons.outlined.ScreenRotation
import androidx.compose.material.icons.outlined.SensorsOff
import androidx.compose.material.icons.outlined.Vibration
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.R
import com.example.data.AppSettings
import com.example.data.HapticStrength
import com.example.sensors.MetalSensorStatus
import com.example.sensors.SensorAccuracy
import com.example.sensors.rememberMetalDetectorSensorState
import com.example.ui.components.FindSensorSpotHelpDialog
import com.example.ui.components.MetalDeltaLiveGraph
import com.example.ui.components.MetalSignalCircularGauge
import com.example.ui.components.SensorBiasCalibrationDialog
import com.example.ui.theme.semanticErrorColors
import com.example.ui.theme.semanticGoodColors
import com.example.ui.theme.semanticWarningColors
import com.example.utils.CalibrationGateStatus
import com.example.utils.MetalAudioStyle
import com.example.utils.MetalDetectorEngine
import com.example.utils.MetalDetectorMode
import com.example.utils.MetalDetectorReading
import com.example.utils.MetalDetectorSensitivity
import com.example.utils.MetalGraphPoint
import com.example.utils.MetalToneSynthesizer
import com.example.utils.NoiseLevel
import com.example.utils.SensorBias
import com.example.utils.computeMetalBeepParameters
import com.example.utils.computeMetalToneParameters
import java.util.Locale
import java.util.concurrent.atomic.AtomicInteger
import kotlin.math.abs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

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
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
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

    val sensorStatus by rememberMetalDetectorSensorState(sensorBias = settings.metalDetectorSensorBias)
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

    LaunchedEffect(settings.metalDetectorSensitivity) {
        engine.setSensitivity(settings.metalDetectorSensitivity)
    }
    LaunchedEffect(activeMode) {
        engine.setMode(activeMode)
    }
    LaunchedEffect(settings.metalDetectorSensorBias) {
        engine.setSensorBias(settings.metalDetectorSensorBias)
    }

    var reading by remember { mutableStateOf(MetalDetectorReading(mode = activeMode)) }
    var graphPoints by remember { mutableStateOf<List<MetalGraphPoint>>(emptyList()) }
    var showAxesOverlay by remember { mutableStateOf(false) }
    var showSensorCalDialog by remember { mutableStateOf(false) }
    var showFindSpotDialog by remember { mutableStateOf(false) }
    var isScreenStarted by remember { mutableStateOf(true) }
    var lastRecalibrationEventCount by remember { mutableIntStateOf(0) }
    var wasHoldingStill by remember { mutableStateOf(false) }

    // Thread-safe signal level bridge for background audio/haptic loops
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

    // Feed incoming magnetometer samples into pure MetalDetectorEngine (in-memory only)
    LaunchedEffect(sensorStatus, settings.metalDetectorGraphWindowSeconds, showSensorCalDialog) {
        val active = sensorStatus as? MetalSensorStatus.Active ?: run {
            liveSignalLevelRef.set(0)
            return@LaunchedEffect
        }

        if (active.recalibrationEventCount > lastRecalibrationEventCount) {
            lastRecalibrationEventCount = active.recalibrationEventCount
            engine.onSensorAccuracyChangedOrRecalibrated()
            graphPoints = emptyList()
            liveSignalLevelRef.set(0)
        }

        // Mute detector signal while guided 8s sphere-fit dialog is open
        if (showSensorCalDialog) {
            liveSignalLevelRef.set(0)
            return@LaunchedEffect
        }

        val processed = engine.processSample(active.sample) ?: return@LaunchedEffect
        val justCompletedPendingCalibration = wasHoldingStill &&
            processed.calibrationGateStatus == CalibrationGateStatus.CALIBRATED
        wasHoldingStill = processed.calibrationGateStatus == CalibrationGateStatus.HOLD_STILL
        if (justCompletedPendingCalibration) {
            graphPoints = emptyList()
            if (settings.hapticStrength != HapticStrength.OFF) {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            }
            coroutineScope.launch {
                snackbarHostState.showSnackbar(calibratedSnackbar)
            }
        }

        reading = processed
        liveSignalLevelRef.set(processed.signalLevel)

        val windowMs = settings.metalDetectorGraphWindowSeconds.coerceIn(10, 30) * 1_000L
        val nextPoint = MetalGraphPoint(
            timestampMillis = processed.timestampMillis,
            deltaUt = processed.smoothedDeltaUt,
            deltaXUt = processed.deltaXUt,
            deltaYUt = processed.deltaYUt,
            deltaZUt = processed.deltaZUt,
        )
        val updated = ArrayList<MetalGraphPoint>(graphPoints.size + 1)
        val cutoffTs = processed.timestampMillis - windowMs
        for (pt in graphPoints) {
            if (pt.timestampMillis >= cutoffTs) {
                updated.add(pt)
            }
        }
        updated.add(nextPoint)
        graphPoints = if (updated.size > 500) updated.takeLast(500) else updated
    }

    // Audio synthesis loop: supports Tone (continuous pitch/volume), Pulse (beeps), and Off
    LaunchedEffect(
        isScreenStarted,
        settings.metalDetectorAudioStyle,
        showSensorCalDialog,
        sensorStatus is MetalSensorStatus.Active,
    ) {
        val style = settings.metalDetectorAudioStyle
        if (!isScreenStarted ||
            showSensorCalDialog ||
            style == MetalAudioStyle.OFF ||
            sensorStatus !is MetalSensorStatus.Active
        ) {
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
                                synthesizer.writeContinuousToneChunk(
                                    targetFrequencyHz = tone.frequencyHz,
                                    targetAmplitude = tone.amplitude,
                                )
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
                                synthesizer.writeContinuousToneChunk(
                                    targetFrequencyHz = params.pitchHz,
                                    targetAmplitude = tone.amplitude,
                                )
                            } else {
                                synthesizer.playBeepPulse(params.pitchHz, params.pulseDurationMillis)
                                val waitMs = (params.intervalMillis - params.pulseDurationMillis).coerceAtLeast(30L)
                                var remaining = waitMs
                                while (remaining > 0L && isActive) {
                                    val step = minOf(remaining, 40L)
                                    delay(step)
                                    remaining -= step
                                    val latestLevel = liveSignalLevelRef.get()
                                    if (latestLevel - level >= 12 || latestLevel == 0) {
                                        break
                                    }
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

    // Haptic rhythm loop synced to signal level with continuous-vibration safety timeout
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

    val (warnBg, warnFg) = semanticWarningColors(isDarkTheme)
    val (errBg, errFg) = semanticErrorColors(isDarkTheme)
    val (goodBg, goodFg) = semanticGoodColors(isDarkTheme)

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
                        CircularProgressIndicator(
                            color = MaterialTheme.colorScheme.primary,
                            strokeWidth = 3.dp,
                        )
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
                        // Environment & live status chips
                        FlowRow(
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("metal_status_chips_row"),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            // Noise quality chip (Quiet / Noisy)
                            val isQuiet = reading.noiseLevel == NoiseLevel.QUIET
                            StatusPillChip(
                                text = if (isQuiet) {
                                    stringResource(R.string.metal_detector_noise_quiet)
                                } else {
                                    stringResource(R.string.metal_detector_noise_noisy)
                                },
                                containerColor = if (isQuiet) goodBg else warnBg,
                                contentColor = if (isQuiet) goodFg else warnFg,
                                testTag = "metal_noise_chip",
                            )

                            // Sensor accuracy chip (tapping opens Calibrate sensor when low/unreliable)
                            AssistChip(
                                onClick = { showSensorCalDialog = true },
                                label = {
                                    Text(
                                        text = stringResource(R.string.metal_detector_accuracy_chip, accuracyLabel),
                                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Medium),
                                    )
                                },
                                colors = AssistChipDefaults.assistChipColors(
                                    containerColor = if (isLowAccuracy) warnBg else MaterialTheme.colorScheme.surfaceVariant,
                                    labelColor = if (isLowAccuracy) warnFg else MaterialTheme.colorScheme.onSurfaceVariant,
                                ),
                                border = null,
                                modifier = Modifier.testTag("metal_accuracy_chip"),
                            )

                            if (settings.metalDetectorSensorBias.isCalibrated) {
                                StatusPillChip(
                                    text = stringResource(R.string.metal_detector_bias_calibrated_chip),
                                    containerColor = goodBg,
                                    contentColor = goodFg,
                                    testTag = "metal_bias_calibrated_chip",
                                )
                            }

                            if (reading.calibrationGateStatus == CalibrationGateStatus.HOLD_STILL) {
                                StatusPillChip(
                                    text = stringResource(R.string.metal_detector_hold_still_chip),
                                    containerColor = warnBg,
                                    contentColor = warnFg,
                                    testTag = "metal_hold_still_chip",
                                )
                            }

                            if (reading.isRotatingTooFast) {
                                StatusPillChip(
                                    text = stringResource(R.string.metal_detector_move_slowly_chip),
                                    containerColor = errBg,
                                    contentColor = errFg,
                                    testTag = "metal_move_slowly_chip",
                                )
                            }

                            if (reading.needsRecalibration) {
                                StatusPillChip(
                                    text = stringResource(R.string.metal_detector_recalibrate_chip),
                                    containerColor = warnBg,
                                    contentColor = warnFg,
                                    testTag = "metal_recalibrate_chip",
                                )
                            }
                        }

                        // Low sensor accuracy banner with Calibrate sensor shortcut
                        AnimatedVisibility(visible = isLowAccuracy) {
                            WarningActionBanner(
                                text = stringResource(R.string.metal_detector_low_accuracy_banner, accuracyLabel),
                                actionLabel = stringResource(R.string.metal_detector_calibrate_sensor_button),
                                containerColor = warnBg,
                                contentColor = warnFg,
                                onAction = { showSensorCalDialog = true },
                                testTag = "metal_low_accuracy_banner",
                            )
                        }

                        // Strong background field check (< 25 uT or > 65 uT)
                        AnimatedVisibility(visible = reading.isStrongBackgroundField) {
                            Surface(
                                shape = RoundedCornerShape(18.dp),
                                color = warnBg,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("metal_strong_background_banner"),
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(14.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.WarningAmber,
                                        contentDescription = null,
                                        tint = warnFg,
                                    )
                                    Text(
                                        text = stringResource(R.string.metal_detector_strong_background_warning),
                                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                                        color = warnFg,
                                    )
                                }
                            }
                        }

                        // Re-calibrate banner when accuracy changed / system recalibrated
                        AnimatedVisibility(visible = reading.needsRecalibration) {
                            Surface(
                                shape = RoundedCornerShape(18.dp),
                                color = warnBg,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("metal_recalibrate_banner"),
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(14.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.WarningAmber,
                                        contentDescription = null,
                                        tint = warnFg,
                                    )
                                    Text(
                                        text = stringResource(R.string.metal_detector_recalibrate_banner),
                                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                                        color = warnFg,
                                    )
                                }
                            }
                        }

                        // First-use limits info card
                        AnimatedVisibility(visible = !settings.hasShownMetalDetectorInfo) {
                            Surface(
                                shape = RoundedCornerShape(20.dp),
                                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("metal_limits_info_card"),
                            ) {
                                Column(
                                    modifier = Modifier.padding(16.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.Info,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                        )
                                        Text(
                                            text = stringResource(R.string.metal_detector_limits_title),
                                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                                        )
                                    }
                                    Text(
                                        text = stringResource(R.string.metal_detector_limits_body),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    )
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.End,
                                    ) {
                                        TextButton(
                                            onClick = onDismissLimitsInfoForever,
                                            modifier = Modifier
                                                .minimumInteractiveComponentSize()
                                                .testTag("metal_limits_dismiss_button"),
                                        ) {
                                            Text(
                                                text = stringResource(R.string.metal_detector_limits_dismiss),
                                                fontWeight = FontWeight.SemiBold,
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        // Main circular gauge + Mode toggle + Sensitivity selector + 2x2 metrics
                        Surface(
                            shape = RoundedCornerShape(24.dp),
                            color = MaterialTheme.colorScheme.surface,
                            tonalElevation = if (isDarkTheme) 2.dp else 1.dp,
                            shadowElevation = if (isDarkTheme) 0.dp else 2.dp,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 18.dp, vertical = 20.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(14.dp),
                            ) {
                                // Motion / Pinpoint mode toggle
                                val modeOptions = listOf(
                                    MetalDetectorMode.MOTION to stringResource(R.string.metal_detector_mode_motion),
                                    MetalDetectorMode.PINPOINT to stringResource(R.string.metal_detector_mode_pinpoint),
                                )
                                SingleChoiceSegmentedButtonRow(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("metal_mode_selector"),
                                ) {
                                    modeOptions.forEachIndexed { index, (modeOption, label) ->
                                        SegmentedButton(
                                            selected = activeMode == modeOption,
                                            onClick = { activeMode = modeOption },
                                            shape = SegmentedButtonDefaults.itemShape(
                                                index = index,
                                                count = modeOptions.size,
                                            ),
                                            modifier = Modifier.minimumInteractiveComponentSize(),
                                        ) {
                                            Text(text = label, maxLines = 1)
                                        }
                                    }
                                }

                                MetalSignalCircularGauge(
                                    signalLevel = reading.signalLevel,
                                    smoothedDeltaUt = reading.smoothedDeltaUt,
                                    isDarkTheme = isDarkTheme,
                                )

                                // Sensitivity quick selector (Low / Medium / High)
                                val sensitivityOptions = listOf(
                                    MetalDetectorSensitivity.LOW to stringResource(R.string.metal_sensitivity_low),
                                    MetalDetectorSensitivity.MEDIUM to stringResource(R.string.metal_sensitivity_medium),
                                    MetalDetectorSensitivity.HIGH to stringResource(R.string.metal_sensitivity_high),
                                )
                                SingleChoiceSegmentedButtonRow(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("metal_sensitivity_selector"),
                                ) {
                                    sensitivityOptions.forEachIndexed { index, (preset, label) ->
                                        SegmentedButton(
                                            selected = settings.metalDetectorSensitivity == preset,
                                            onClick = {
                                                if (preset != settings.metalDetectorSensitivity) {
                                                    onSelectSensitivity(preset)
                                                }
                                            },
                                            shape = SegmentedButtonDefaults.itemShape(
                                                index = index,
                                                count = sensitivityOptions.size,
                                            ),
                                            modifier = Modifier.minimumInteractiveComponentSize(),
                                        ) {
                                            Text(text = label, maxLines = 1)
                                        }
                                    }
                                }

                                // 2x2 metrics grid: Current field, Baseline, Delta, Peak hold (3s)
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    MetalMetricTile(
                                        label = stringResource(R.string.metal_detector_metric_current),
                                        value = String.format(Locale.US, "%.1f µT", reading.magnitudeUt),
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("metal_metric_current"),
                                    )
                                    MetalMetricTile(
                                        label = stringResource(R.string.metal_detector_metric_baseline),
                                        value = String.format(Locale.US, "%.1f µT", reading.baselineUt),
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("metal_metric_baseline"),
                                    )
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    MetalMetricTile(
                                        label = stringResource(R.string.metal_detector_metric_delta),
                                        value = String.format(Locale.US, "+%.1f µT", reading.smoothedDeltaUt),
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("metal_metric_delta"),
                                    )
                                    MetalMetricTile(
                                        label = stringResource(R.string.metal_detector_metric_peak),
                                        value = String.format(Locale.US, "+%.1f µT", reading.peakHoldDeltaUt),
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("metal_metric_peak"),
                                    )
                                }
                            }
                        }

                        // Controls: Calibrate/Pinpoint here + Calibrate sensor + Audio style + Haptics
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Button(
                                onClick = {
                                    val acceptedImmediately = engine.calibrateHere()
                                    if (acceptedImmediately) {
                                        graphPoints = emptyList()
                                        liveSignalLevelRef.set(0)
                                        synthesizer.fadeOutAndStopContinuous()
                                        if (settings.hapticStrength != HapticStrength.OFF) {
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        }
                                        coroutineScope.launch {
                                            snackbarHostState.showSnackbar(calibratedSnackbar)
                                        }
                                    } else {
                                        wasHoldingStill = true
                                        coroutineScope.launch {
                                            snackbarHostState.showSnackbar(holdStillSnackbar)
                                        }
                                    }
                                },
                                shape = CircleShape,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.primary,
                                    contentColor = MaterialTheme.colorScheme.onPrimary,
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(52.dp)
                                    .testTag("metal_calibrate_here_button"),
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.MyLocation,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = if (activeMode == MetalDetectorMode.PINPOINT) {
                                        stringResource(R.string.metal_detector_pinpoint_here_button)
                                    } else {
                                        stringResource(R.string.metal_detector_calibrate_here_button)
                                    },
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                )
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                FilledTonalButton(
                                    onClick = { showSensorCalDialog = true },
                                    shape = CircleShape,
                                    modifier = Modifier
                                        .weight(1f)
                                        .minimumInteractiveComponentSize()
                                        .testTag("metal_calibrate_sensor_button"),
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.ScreenRotation,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp),
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = stringResource(R.string.metal_detector_calibrate_sensor_button),
                                        maxLines = 1,
                                    )
                                }

                                OutlinedButton(
                                    onClick = { showFindSpotDialog = true },
                                    shape = CircleShape,
                                    modifier = Modifier
                                        .weight(1f)
                                        .minimumInteractiveComponentSize()
                                        .testTag("metal_find_spot_button"),
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Explore,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp),
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = stringResource(R.string.metal_detector_find_spot_button),
                                        maxLines = 1,
                                    )
                                }
                            }

                            // Audio style selector (Tone / Pulse / Off)
                            val audioOptions = listOf(
                                MetalAudioStyle.TONE to stringResource(R.string.metal_detector_audio_tone),
                                MetalAudioStyle.PULSE to stringResource(R.string.metal_detector_audio_pulse),
                                MetalAudioStyle.OFF to stringResource(R.string.metal_detector_audio_off),
                            )
                            SingleChoiceSegmentedButtonRow(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("metal_audio_style_selector"),
                            ) {
                                audioOptions.forEachIndexed { index, (style, label) ->
                                    SegmentedButton(
                                        selected = settings.metalDetectorAudioStyle == style,
                                        onClick = {
                                            if (style != settings.metalDetectorAudioStyle) {
                                                onSelectAudioStyle(style)
                                            }
                                        },
                                        shape = SegmentedButtonDefaults.itemShape(
                                            index = index,
                                            count = audioOptions.size,
                                        ),
                                        modifier = Modifier.minimumInteractiveComponentSize(),
                                    ) {
                                        Text(text = label, maxLines = 1)
                                    }
                                }
                            }

                            // Haptics toggle
                            if (settings.metalDetectorHapticsEnabled) {
                                FilledTonalButton(
                                    onClick = { onSetHapticsEnabled(false) },
                                    shape = CircleShape,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .minimumInteractiveComponentSize()
                                        .testTag("metal_haptics_toggle_button"),
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Vibration,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp),
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(text = stringResource(R.string.metal_detector_haptics_on))
                                }
                            } else {
                                OutlinedButton(
                                    onClick = { onSetHapticsEnabled(true) },
                                    shape = CircleShape,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .minimumInteractiveComponentSize()
                                        .testTag("metal_haptics_toggle_button"),
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Vibration,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp),
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(text = stringResource(R.string.metal_detector_haptics_off))
                                }
                            }
                        }

                        // Live scrolling line graph with adaptive threshold line T
                        Surface(
                            shape = RoundedCornerShape(22.dp),
                            color = MaterialTheme.colorScheme.surface,
                            tonalElevation = if (isDarkTheme) 2.dp else 1.dp,
                            shadowElevation = if (isDarkTheme) 0.dp else 2.dp,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = stringResource(
                                            R.string.metal_detector_graph_title,
                                            settings.metalDetectorGraphWindowSeconds,
                                        ),
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                    FilterChip(
                                        selected = showAxesOverlay,
                                        onClick = { showAxesOverlay = !showAxesOverlay },
                                        label = {
                                            Text(text = stringResource(R.string.metal_detector_graph_axes_toggle))
                                        },
                                        modifier = Modifier.testTag("metal_graph_axes_chip"),
                                    )
                                }

                                MetalDeltaLiveGraph(
                                    points = graphPoints,
                                    windowSeconds = settings.metalDetectorGraphWindowSeconds,
                                    fullScaleDeltaUt = settings.metalDetectorSensitivity.fullScaleDeltaUt,
                                    thresholdUt = reading.thresholdUt,
                                    showAxesOverlay = showAxesOverlay,
                                    isDarkTheme = isDarkTheme,
                                )
                            }
                        }

                        // On-screen scanning guide
                        Surface(
                            shape = RoundedCornerShape(22.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("metal_guide_card"),
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Adjust,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(18.dp),
                                    )
                                    Text(
                                        text = stringResource(R.string.metal_detector_guide_title),
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                }
                                Text(
                                    text = stringResource(R.string.metal_detector_guide_body),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }

                        // Permanent safety note (electrical wires cannot be detected)
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = errBg,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("metal_electrical_safety_note"),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.WarningAmber,
                                    contentDescription = null,
                                    tint = errFg,
                                    modifier = Modifier.size(18.dp),
                                )
                                Text(
                                    text = stringResource(R.string.metal_detector_electrical_note),
                                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                                    color = errFg,
                                )
                            }
                        }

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
                graphPoints = emptyList()
            },
            onClearBias = {
                onClearSensorBias()
                graphPoints = emptyList()
                coroutineScope.launch {
                    snackbarHostState.showSnackbar(biasClearedSnackbar)
                }
            },
            onDismiss = { showSensorCalDialog = false },
        )
    }

    if (showFindSpotDialog) {
        FindSensorSpotHelpDialog(
            onDismiss = { showFindSpotDialog = false },
        )
    }
}

@Composable
private fun StatusPillChip(
    text: String,
    containerColor: Color,
    contentColor: Color,
    testTag: String,
) {
    Surface(
        shape = CircleShape,
        color = containerColor,
        modifier = Modifier.testTag(testTag),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = text,
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                color = contentColor,
            )
        }
    }
}

@Composable
private fun WarningActionBanner(
    text: String,
    actionLabel: String,
    containerColor: Color,
    contentColor: Color,
    onAction: () -> Unit,
    testTag: String,
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = containerColor,
        modifier = Modifier
            .fillMaxWidth()
            .testTag(testTag),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(
                imageVector = Icons.Outlined.WarningAmber,
                contentDescription = null,
                tint = contentColor,
            )
            Text(
                text = text,
                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                color = contentColor,
                modifier = Modifier.weight(1f),
            )
            FilledTonalButton(
                onClick = onAction,
                shape = CircleShape,
                modifier = Modifier.minimumInteractiveComponentSize(),
            ) {
                Text(text = actionLabel, maxLines = 1)
            }
        }
    }
}

@Composable
private fun MetalMetricTile(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun NoMagnetometerMessage(
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier.testTag("metal_no_sensor_card"),
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 2.dp,
    ) {
        Column(
            modifier = Modifier.padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(
                imageVector = Icons.Outlined.SensorsOff,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.error,
                modifier = Modifier.size(44.dp),
            )
            Text(
                text = stringResource(R.string.metal_detector_no_sensor_title),
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
            )
            Text(
                text = stringResource(R.string.metal_detector_no_sensor_subtitle),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }
    }
}

private const val HAPTIC_CONTINUOUS_LIMIT_MS = 3_500L
