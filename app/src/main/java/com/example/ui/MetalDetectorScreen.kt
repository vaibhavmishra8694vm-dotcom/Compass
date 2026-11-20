package com.example.ui

import android.os.SystemClock
import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.VolumeOff
import androidx.compose.material.icons.automirrored.outlined.VolumeUp
import androidx.compose.material.icons.outlined.Adjust
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.MyLocation
import androidx.compose.material.icons.outlined.SensorsOff
import androidx.compose.material.icons.outlined.Vibration
import androidx.compose.material.icons.outlined.WarningAmber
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
import com.example.ui.components.CalibrationBottomSheet
import com.example.ui.components.MetalDeltaLiveGraph
import com.example.ui.components.MetalSignalCircularGauge
import com.example.ui.theme.semanticErrorColors
import com.example.ui.theme.semanticGoodColors
import com.example.ui.theme.semanticWarningColors
import com.example.utils.MetalDetectorEngine
import com.example.utils.MetalDetectorReading
import com.example.utils.MetalDetectorSensitivity
import com.example.utils.MetalGraphPoint
import com.example.utils.MetalToneSynthesizer
import com.example.utils.computeMetalBeepParameters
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
 * - Samples [android.hardware.Sensor.TYPE_MAGNETIC_FIELD] at `SENSOR_DELAY_GAME` strictly while
 *   the screen is visible (lifecycle STARTED/RESUMED).
 * - Nothing is saved, recorded, or logged.
 * - Uses zero extra permissions (audio synthesized via [MetalToneSynthesizer] on media stream).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MetalDetectorScreen(
    settings: AppSettings,
    isDarkTheme: Boolean,
    onNavigateBack: () -> Unit,
    onSelectSensitivity: (MetalDetectorSensitivity) -> Unit,
    onSetSoundEnabled: (Boolean) -> Unit,
    onSetHapticsEnabled: (Boolean) -> Unit,
    onDismissLimitsInfoForever: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val haptic = LocalHapticFeedback.current
    val coroutineScope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    val calibratedSnackbar = stringResource(R.string.metal_detector_calibrated_snackbar)

    val sensorStatus by rememberMetalDetectorSensorState()
    val engine = remember { MetalDetectorEngine(sensitivity = settings.metalDetectorSensitivity) }
    val synthesizer = remember(context) { MetalToneSynthesizer(context) }

    // Keep engine sensitivity synced immediately when changed in UI or Settings
    LaunchedEffect(settings.metalDetectorSensitivity) {
        engine.setSensitivity(settings.metalDetectorSensitivity)
    }

    var reading by remember { mutableStateOf(MetalDetectorReading()) }
    var graphPoints by remember { mutableStateOf<List<MetalGraphPoint>>(emptyList()) }
    var showAxesOverlay by remember { mutableStateOf(false) }
    var showCalibrationSheet by remember { mutableStateOf(false) }
    var isScreenStarted by remember { mutableStateOf(true) }

    // Thread-safe signal level bridge for background audio/haptic rhythm loops
    val liveSignalLevelRef = remember { AtomicInteger(0) }

    // Observe screen foreground visibility so audio & haptics stop immediately when backgrounded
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
    LaunchedEffect(sensorStatus, settings.metalDetectorGraphWindowSeconds) {
        val active = sensorStatus as? MetalSensorStatus.Active ?: run {
            liveSignalLevelRef.set(0)
            return@LaunchedEffect
        }
        val processed = engine.processSample(active.sample) ?: return@LaunchedEffect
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
        // Downsample defensively if sensor fires very rapidly so Canvas stays 60fps
        graphPoints = if (updated.size > 450) {
            updated.takeLast(450)
        } else {
            updated
        }
    }

    // Audio beep & continuous tone loop (background thread, respects silent mode & visibility)
    LaunchedEffect(isScreenStarted, settings.metalDetectorSoundEnabled, sensorStatus is MetalSensorStatus.Active) {
        if (!isScreenStarted || !settings.metalDetectorSoundEnabled || sensorStatus !is MetalSensorStatus.Active) {
            synthesizer.stopAll()
            return@LaunchedEffect
        }
        withContext(Dispatchers.Default) {
            try {
                while (isActive) {
                    val level = liveSignalLevelRef.get()
                    val params = computeMetalBeepParameters(level)
                    if (!params.shouldSound || !synthesizer.canPlayAudio()) {
                        synthesizer.stopContinuous()
                        delay(50L)
                        continue
                    }
                    if (params.isContinuous) {
                        synthesizer.writeContinuousChunk(params.pitchHz)
                    } else {
                        synthesizer.playBeepPulse(params.pitchHz, params.pulseDurationMillis)
                        val waitMs = (params.intervalMillis - params.pulseDurationMillis).coerceAtLeast(30L)
                        // Slice long waits so sudden spikes respond quickly
                        var remaining = waitMs
                        while (remaining > 0L && isActive) {
                            val step = minOf(remaining, 45L)
                            delay(step)
                            remaining -= step
                            val latestLevel = liveSignalLevelRef.get()
                            if (latestLevel - level >= 12 || latestLevel == 0) {
                                break
                            }
                        }
                    }
                }
            } finally {
                synthesizer.stopAll()
            }
        }
    }

    // Haptic rhythm loop synced to signal level with continuous-vibration safety timeout (~3.5 s)
    LaunchedEffect(
        isScreenStarted,
        settings.metalDetectorHapticsEnabled,
        settings.hapticStrength,
        sensorStatus is MetalSensorStatus.Active,
    ) {
        if (!isScreenStarted ||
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

            // Safety limit: never vibrate continuously for longer than ~3.5 s without a signal change
            val isStaticTooLong = (nowMs - steadySinceMs) >= HAPTIC_CONTINUOUS_LIMIT_MS
            if (isStaticTooLong) {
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

    val currentAccuracy = (sensorStatus as? MetalSensorStatus.Active)?.accuracy ?: SensorAccuracy.MEDIUM
    val needsCompassCalibration = sensorStatus is MetalSensorStatus.Active &&
        (currentAccuracy == SensorAccuracy.LOW || currentAccuracy == SensorAccuracy.UNRELIABLE)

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
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                    titleContentColor = MaterialTheme.colorScheme.onBackground,
                    navigationIconContentColor = MaterialTheme.colorScheme.onBackground,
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
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        // Compass calibration warning when magnetometer accuracy is LOW or UNRELIABLE
                        AnimatedVisibility(visible = needsCompassCalibration) {
                            Surface(
                                shape = RoundedCornerShape(20.dp),
                                color = warnBg,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("metal_calibrate_compass_banner"),
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(14.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.WarningAmber,
                                        contentDescription = null,
                                        tint = warnFg,
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = stringResource(R.string.metal_detector_calibrate_compass_first),
                                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                            color = warnFg,
                                        )
                                        Text(
                                            text = stringResource(R.string.metal_detector_calibrate_compass_subtitle),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = warnFg.copy(alpha = 0.9f),
                                        )
                                    }
                                    FilledTonalButton(
                                        onClick = { showCalibrationSheet = true },
                                        shape = CircleShape,
                                        modifier = Modifier
                                            .minimumInteractiveComponentSize()
                                            .testTag("metal_open_figure8_button"),
                                    ) {
                                        Text(text = stringResource(R.string.metal_detector_open_calibration_button))
                                    }
                                }
                            }
                        }

                        // One-time info card explaining detector capabilities and limitations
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

                        // Main circular gauge + sensitivity selector + 4 key metrics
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
                                verticalArrangement = Arrangement.spacedBy(16.dp),
                            ) {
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

                        // Primary controls: Calibrate here + Sound + Haptics
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Button(
                                onClick = {
                                    engine.calibrateHere()
                                    graphPoints = emptyList()
                                    liveSignalLevelRef.set(0)
                                    synthesizer.stopAll()
                                    if (settings.hapticStrength != HapticStrength.OFF) {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    }
                                    coroutineScope.launch {
                                        snackbarHostState.showSnackbar(calibratedSnackbar)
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
                                    text = stringResource(R.string.metal_detector_calibrate_here_button),
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                )
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                if (settings.metalDetectorSoundEnabled) {
                                    FilledTonalButton(
                                        onClick = { onSetSoundEnabled(false) },
                                        shape = CircleShape,
                                        modifier = Modifier
                                            .weight(1f)
                                            .minimumInteractiveComponentSize()
                                            .testTag("metal_sound_toggle_button"),
                                    ) {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Outlined.VolumeUp,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp),
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(text = stringResource(R.string.metal_detector_sound_on))
                                    }
                                } else {
                                    OutlinedButton(
                                        onClick = { onSetSoundEnabled(true) },
                                        shape = CircleShape,
                                        modifier = Modifier
                                            .weight(1f)
                                            .minimumInteractiveComponentSize()
                                            .testTag("metal_sound_toggle_button"),
                                    ) {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Outlined.VolumeOff,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp),
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(text = stringResource(R.string.metal_detector_sound_muted))
                                    }
                                }

                                if (settings.metalDetectorHapticsEnabled) {
                                    FilledTonalButton(
                                        onClick = { onSetHapticsEnabled(false) },
                                        shape = CircleShape,
                                        modifier = Modifier
                                            .weight(1f)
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
                                            .weight(1f)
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
                        }

                        // Live scrolling line graph card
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
                                    showAxesOverlay = showAxesOverlay,
                                    isDarkTheme = isDarkTheme,
                                )
                            }
                        }

                        // Secondary indicator: Possible live AC wire + safety warning
                        val acActive = reading.isFluctuatingAcHint
                        val acBadgeBg = if (acActive) warnBg else goodBg
                        val acBadgeFg = if (acActive) warnFg else goodFg

                        Surface(
                            shape = RoundedCornerShape(22.dp),
                            color = MaterialTheme.colorScheme.surface,
                            tonalElevation = if (isDarkTheme) 2.dp else 1.dp,
                            shadowElevation = if (isDarkTheme) 0.dp else 2.dp,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("metal_ac_hint_card"),
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Bolt,
                                        contentDescription = null,
                                        tint = if (acActive) warnFg else MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    Text(
                                        text = stringResource(R.string.metal_detector_ac_card_title),
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                }

                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = acBadgeBg,
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Text(
                                        text = if (acActive) {
                                            stringResource(R.string.metal_detector_ac_fluctuating)
                                        } else {
                                            stringResource(R.string.metal_detector_ac_steady)
                                        },
                                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                        color = acBadgeFg,
                                        modifier = Modifier
                                            .padding(horizontal = 12.dp, vertical = 8.dp)
                                            .testTag("metal_ac_status_text"),
                                    )
                                }

                                Text(
                                    text = stringResource(R.string.metal_detector_ac_hint_disclaimer),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )

                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = errBg,
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.WarningAmber,
                                            contentDescription = null,
                                            tint = errFg,
                                            modifier = Modifier.size(18.dp),
                                        )
                                        Text(
                                            text = stringResource(R.string.metal_detector_safety_warning),
                                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                            color = errFg,
                                        )
                                    }
                                }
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

                        Spacer(modifier = Modifier.height(16.dp))
                    }
                }
            }
        }
    }

    if (showCalibrationSheet) {
        CalibrationBottomSheet(
            accuracy = currentAccuracy,
            isDarkTheme = isDarkTheme,
            onDismiss = { showCalibrationSheet = false },
        )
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
