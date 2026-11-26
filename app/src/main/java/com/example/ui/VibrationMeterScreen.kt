package com.example.ui

import android.view.WindowManager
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
import androidx.compose.material.icons.outlined.CenterFocusStrong
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.FileDownload
import androidx.compose.material.icons.outlined.FiberManualRecord
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.ScreenLockPortrait
import androidx.compose.material.icons.outlined.SensorsOff
import androidx.compose.material.icons.outlined.StopCircle
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.runtime.mutableLongStateOf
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.R
import com.example.data.AppSettings
import com.example.sensors.VibrationSensorStatus
import com.example.sensors.rememberVibrationSensorState
import com.example.ui.components.FftSpectrumGraph
import com.example.ui.components.MmiIntensityBadge
import com.example.ui.components.SeismogramLiveGraph
import com.example.ui.theme.semanticErrorColors
import com.example.ui.theme.semanticGoodColors
import com.example.ui.theme.semanticWarningColors
import com.example.utils.MetalToneSynthesizer
import com.example.utils.STANDARD_GRAVITY_MPS2
import com.example.utils.VibrationAlertMode
import com.example.utils.VibrationCalibrationStatus
import com.example.utils.VibrationCsvExportBridge
import com.example.utils.VibrationEngine
import com.example.utils.VibrationEventRecord
import com.example.utils.VibrationGraphPoint
import com.example.utils.VibrationMode
import com.example.utils.VibrationNoiseLevel
import com.example.utils.VibrationReading
import com.example.utils.VibrationRecordedSample
import com.example.utils.VibrationUnit
import com.example.utils.findActivity
import com.example.utils.formatVibrationSamplesToCsv
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private const val GRAPH_MIN_SAMPLE_INTERVAL_NS = 16_000_000L // ~60 FPS UI trace cap

/**
 * Full-screen scientific Vibration Meter & Seismograph tool.
 *
 * - Uses raw `TYPE_ACCELEROMETER` (~200 Hz with fallbacks) + `TYPE_GYROSCOPE` strictly while
 *   foregrounded (`Lifecycle.State.STARTED`).
 * - Applies 2nd-order Butterworth HPF/LPF filtering, Radix-2 Hann-windowed 3-axis FFT, dynamic
 *   sample-rate tracking, 2-second stability-gated surface zeroing, gyroscope handling rejection,
 *   5-second pre-trigger ring buffer, USGS MMI mapping, and zero-permission SAF CSV export.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun VibrationMeterScreen(
    settings: AppSettings,
    isDarkTheme: Boolean,
    onNavigateBack: () -> Unit,
    onSelectUnit: (VibrationUnit) -> Unit,
    onSetKeepScreenOn: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val activity = remember(context) { context.findActivity() }
    val lifecycleOwner = LocalLifecycleOwner.current
    val haptic = LocalHapticFeedback.current
    val coroutineScope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    val sensorStatus by rememberVibrationSensorState()
    var activeMode by remember(settings.vibrationDefaultMode) {
        mutableStateOf(settings.vibrationDefaultMode)
    }

    val engine = remember {
        VibrationEngine(
            mode = settings.vibrationDefaultMode,
            fftWindowSize = settings.vibrationFftWindowSize,
            userTriggerThresholdMps2 = settings.vibrationTriggerThresholdMps2,
        )
    }

    LaunchedEffect(activeMode) {
        engine.setMode(activeMode)
    }
    LaunchedEffect(settings.vibrationFftWindowSize) {
        engine.setFftWindowSize(settings.vibrationFftWindowSize)
    }
    LaunchedEffect(settings.vibrationTriggerThresholdMps2) {
        engine.setUserTriggerThreshold(settings.vibrationTriggerThresholdMps2)
    }

    // Keep screen awake strictly while this screen is open and enabled
    DisposableEffect(activity, settings.vibrationKeepScreenOn) {
        val window = activity?.window
        if (window != null && settings.vibrationKeepScreenOn) {
            runCatching { window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) }
        }
        onDispose {
            if (window != null && !settings.keepScreenOn) {
                runCatching { window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) }
            }
        }
    }

    // Zero-permission AudioTrack synthesizer for trigger sound alert
    val toneSynthesizer = remember(context) { MetalToneSynthesizer(context) }
    DisposableEffect(lifecycleOwner, toneSynthesizer) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP || event == Lifecycle.Event.ON_PAUSE) {
                toneSynthesizer.stopAll()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            toneSynthesizer.release()
        }
    }

    var reading by remember { mutableStateOf(VibrationReading(mode = activeMode)) }
    val graphDeque = remember { ArrayDeque<VibrationGraphPoint>() }
    var graphSnapshot by remember { mutableStateOf<List<VibrationGraphPoint>>(emptyList()) }
    var lastGraphAppendNs by remember { mutableLongStateOf(0L) }
    var recordedEvents by remember { mutableStateOf<List<VibrationEventRecord>>(emptyList()) }
    var isManualRecording by remember { mutableStateOf(false) }
    var manualSampleCount by remember { mutableIntStateOf(0) }
    var lastCompletedManualRecording by remember { mutableStateOf<List<VibrationRecordedSample>>(emptyList()) }
    var lastAlertedEventCount by remember { mutableIntStateOf(0) }
    var prevCalibrationStatus by remember { mutableStateOf(VibrationCalibrationStatus.IDLE) }

    val placeFlatSnackbar = stringResource(R.string.vibration_place_flat_snackbar)
    val csvEmptyMessage = stringResource(R.string.vibration_export_csv_empty)
    val csvSuccessMessage = stringResource(R.string.vibration_export_csv_success)
    val csvFailedMessage = stringResource(R.string.vibration_export_csv_failed)

    // Feed live sensor samples into DSP engine
    LaunchedEffect(sensorStatus, settings.vibrationGraphWindowSeconds) {
        val active = sensorStatus as? VibrationSensorStatus.Active ?: return@LaunchedEffect
        val processed = engine.processSample(active.sample) ?: return@LaunchedEffect
        reading = processed
        recordedEvents = engine.recordedEvents
        if (isManualRecording) {
            manualSampleCount = engine.getCurrentManualRecordingSnapshot().size
        }

        // Throttle graph point storage to ~60 Hz while preserving exact time span
        val ts = processed.timestampNs
        if (lastGraphAppendNs == 0L || (ts - lastGraphAppendNs) >= GRAPH_MIN_SAMPLE_INTERVAL_NS) {
            lastGraphAppendNs = ts
            graphDeque.addLast(
                VibrationGraphPoint(
                    timestampNs = ts,
                    ax = processed.axMps2,
                    ay = processed.ayMps2,
                    az = processed.azMps2,
                    magnitudeMps2 = processed.magnitudeMps2,
                ),
            )
            val windowNs = settings.vibrationGraphWindowSeconds.coerceIn(10, 60) * 1_000_000_000L
            while (graphDeque.size > 1 && (ts - graphDeque.first().timestampNs) > windowNs) {
                graphDeque.removeFirst()
            }
            graphSnapshot = graphDeque.toList()
        }
    }

    // Clear graph points when switching modes so waveform starts fresh with new filter band
    LaunchedEffect(activeMode) {
        graphDeque.clear()
        graphSnapshot = emptyList()
        lastGraphAppendNs = 0L
    }

    // Trigger alert sound or haptic feedback whenever a new seismic event fires
    LaunchedEffect(reading.triggerEventCount, settings.vibrationAlertMode) {
        if (reading.triggerEventCount > lastAlertedEventCount) {
            lastAlertedEventCount = reading.triggerEventCount
            when (settings.vibrationAlertMode) {
                VibrationAlertMode.SOUND -> {
                    coroutineScope.launch(Dispatchers.Default) {
                        toneSynthesizer.playBeepPulse(pitchHz = 880f, durationMillis = 180)
                    }
                }
                VibrationAlertMode.VIBRATE -> {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                }
                VibrationAlertMode.OFF -> Unit
            }
        }
    }

    // Notify when deferred 2-second surface calibration completes
    LaunchedEffect(reading.calibrationStatus) {
        if (prevCalibrationStatus == VibrationCalibrationStatus.HOLD_STILL &&
            reading.calibrationStatus == VibrationCalibrationStatus.CALIBRATED
        ) {
            val msg = context.getString(R.string.vibration_calibrated_snackbar, reading.noiseFloorSigmaMps2)
            snackbarHostState.showSnackbar(msg)
        }
        prevCalibrationStatus = reading.calibrationStatus
    }

    fun exportSamplesCsv(samples: List<VibrationRecordedSample>, prefix: String) {
        if (samples.isEmpty()) {
            coroutineScope.launch { snackbarHostState.showSnackbar(csvEmptyMessage) }
            return
        }
        val hostActivity = activity
        if (hostActivity == null) {
            coroutineScope.launch { snackbarHostState.showSnackbar(csvFailedMessage) }
            return
        }
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val fileName = "${prefix}_${stamp}.csv"
        val csv = formatVibrationSamplesToCsv(samples)
        VibrationCsvExportBridge.launchCsvExport(
            activity = hostActivity,
            suggestedFileName = fileName,
            csvContent = csv,
        ) { result ->
            coroutineScope.launch {
                snackbarHostState.showSnackbar(
                    if (result.isSuccess) csvSuccessMessage else csvFailedMessage,
                )
            }
        }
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
                        text = stringResource(R.string.vibration_screen_title),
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
                            .testTag("vibration_back_button"),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                            contentDescription = stringResource(R.string.vibration_back_description),
                        )
                    }
                },
                actions = {
                    IconButton(
                        onClick = { onSetKeepScreenOn(!settings.vibrationKeepScreenOn) },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("vibration_keep_screen_on_action"),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.ScreenLockPortrait,
                            contentDescription = stringResource(R.string.vibration_keep_screen_on_description),
                            tint = if (settings.vibrationKeepScreenOn) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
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
            when (val status = sensorStatus) {
                VibrationSensorStatus.NoAccelerometer -> {
                    VibrationNoSensorState(
                        modifier = Modifier
                            .fillMaxSize()
                            .widthIn(max = 560.dp)
                            .padding(24.dp),
                    )
                }

                VibrationSensorStatus.WaitingForSensor -> {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(24.dp),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        CircularProgressIndicator()
                        Spacer(modifier = Modifier.height(16.dp))
                        Text(
                            text = stringResource(R.string.vibration_waiting_sensor),
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }

                is VibrationSensorStatus.Active -> {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .widthIn(max = 680.dp)
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        // 1. Mode segmented toggle: Seismograph vs Machine
                        SingleChoiceSegmentedButtonRow(
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("vibration_mode_toggle"),
                        ) {
                            val modes = listOf(
                                VibrationMode.SEISMOGRAPH to stringResource(R.string.vibration_mode_seismograph),
                                VibrationMode.MACHINE to stringResource(R.string.vibration_mode_machine),
                            )
                            modes.forEachIndexed { index, (modeOption, label) ->
                                SegmentedButton(
                                    selected = activeMode == modeOption,
                                    onClick = { activeMode = modeOption },
                                    shape = SegmentedButtonDefaults.itemShape(index = index, count = modes.size),
                                    colors = SegmentedButtonDefaults.colors(
                                        activeContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                        activeContentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                        inactiveContainerColor = MaterialTheme.colorScheme.surface,
                                        inactiveContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    ),
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("vibration_mode_$index"),
                                ) {
                                    Text(
                                        text = label,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }

                        // 2. Status Chips Row (Quiet/Noisy, fs Hz, Calibrated, Handling warning, Triggered)
                        VibrationStatusChipsRow(
                            reading = reading,
                            hasGyroscope = status.hasGyroscope,
                            isDarkTheme = isDarkTheme,
                        )

                        // 3. Live Graph Card (Seismogram in Seismograph mode / FFT Spectrum in Machine mode)
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(22.dp),
                            color = MaterialTheme.colorScheme.surface,
                            shadowElevation = if (isDarkTheme) 0.dp else 2.dp,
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
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.GraphicEq,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(20.dp),
                                        )
                                        Text(
                                            text = if (activeMode == VibrationMode.SEISMOGRAPH) {
                                                stringResource(
                                                    R.string.vibration_seismogram_title,
                                                    settings.vibrationGraphWindowSeconds,
                                                )
                                            } else {
                                                stringResource(R.string.vibration_fft_title)
                                            },
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.SemiBold,
                                        )
                                    }

                                    Text(
                                        text = if (activeMode == VibrationMode.SEISMOGRAPH) {
                                            "0.5–20 Hz"
                                        } else {
                                            "2–${(reading.sampleRateHz * 0.5f).toInt()} Hz"
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }

                                if (activeMode == VibrationMode.SEISMOGRAPH) {
                                    SeismogramLiveGraph(
                                        points = graphSnapshot,
                                        windowSeconds = settings.vibrationGraphWindowSeconds,
                                        thresholdMps2 = reading.effectiveTriggerThresholdMps2,
                                        isTriggered = reading.isTriggered,
                                        isDarkTheme = isDarkTheme,
                                    )
                                } else {
                                    FftSpectrumGraph(
                                        spectrum = reading.spectrum,
                                        dominantFrequencyHz = reading.dominantFrequencyHz,
                                        sampleRateHz = reading.sampleRateHz,
                                        fftWindowSize = settings.vibrationFftWindowSize,
                                        isDarkTheme = isDarkTheme,
                                    )
                                }
                            }
                        }

                        // 4. MMI + PGA Card (Seismograph mode)
                        if (activeMode == VibrationMode.SEISMOGRAPH) {
                            MmiIntensityBadge(
                                mmi = reading.mmi,
                                pgaMps2 = reading.pgaMps2,
                                isDarkTheme = isDarkTheme,
                            )
                        }

                        // 5. Quick Unit Selector
                        SingleChoiceSegmentedButtonRow(
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("vibration_unit_selector"),
                        ) {
                            val units = listOf(
                                VibrationUnit.MPS2 to stringResource(R.string.vibration_unit_mps2),
                                VibrationUnit.G to stringResource(R.string.vibration_unit_g),
                                VibrationUnit.MM_PER_SEC to stringResource(R.string.vibration_unit_mms),
                            )
                            units.forEachIndexed { index, (unitOption, label) ->
                                SegmentedButton(
                                    selected = settings.vibrationUnit == unitOption,
                                    onClick = { onSelectUnit(unitOption) },
                                    shape = SegmentedButtonDefaults.itemShape(index = index, count = units.size),
                                    colors = SegmentedButtonDefaults.colors(
                                        activeContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                                        activeContentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                                        inactiveContainerColor = MaterialTheme.colorScheme.surface,
                                        inactiveContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    ),
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("vibration_unit_$index"),
                                ) {
                                    Text(text = label, fontWeight = FontWeight.Medium)
                                }
                            }
                        }

                        // 6. Dashboard Metric Cards (2-column grid)
                        VibrationMetricsDashboard(
                            reading = reading,
                            unit = settings.vibrationUnit,
                            isDarkTheme = isDarkTheme,
                        )

                        // 7. Calibration, Recording & Zero-Permission CSV Export Controls
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(22.dp),
                            color = MaterialTheme.colorScheme.surface,
                            shadowElevation = if (isDarkTheme) 0.dp else 2.dp,
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Button(
                                    onClick = {
                                        val ok = engine.calibrateSurface()
                                        coroutineScope.launch {
                                            if (ok) {
                                                val msg = context.getString(
                                                    R.string.vibration_calibrated_snackbar,
                                                    reading.noiseFloorSigmaMps2,
                                                )
                                                snackbarHostState.showSnackbar(msg)
                                            } else {
                                                snackbarHostState.showSnackbar(placeFlatSnackbar)
                                            }
                                        }
                                    },
                                    shape = CircleShape,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .minimumInteractiveComponentSize()
                                        .testTag("vibration_calibrate_button"),
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.CenterFocusStrong,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp),
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(text = stringResource(R.string.vibration_calibrate_button))
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    FilledTonalButton(
                                        onClick = {
                                            if (!isManualRecording) {
                                                engine.startManualRecording()
                                                isManualRecording = true
                                                manualSampleCount = engine.getCurrentManualRecordingSnapshot().size
                                            } else {
                                                lastCompletedManualRecording = engine.stopManualRecording()
                                                isManualRecording = false
                                                manualSampleCount = lastCompletedManualRecording.size
                                            }
                                        },
                                        shape = CircleShape,
                                        colors = if (isManualRecording) {
                                            ButtonDefaults.filledTonalButtonColors(
                                                containerColor = MaterialTheme.colorScheme.errorContainer,
                                                contentColor = MaterialTheme.colorScheme.onErrorContainer,
                                            )
                                        } else {
                                            ButtonDefaults.filledTonalButtonColors()
                                        },
                                        modifier = Modifier
                                            .weight(1f)
                                            .minimumInteractiveComponentSize()
                                            .testTag("vibration_record_button"),
                                    ) {
                                        Icon(
                                            imageVector = if (isManualRecording) {
                                                Icons.Outlined.StopCircle
                                            } else {
                                                Icons.Outlined.FiberManualRecord
                                            },
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp),
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = if (isManualRecording) {
                                                stringResource(R.string.vibration_stop_record_button, manualSampleCount)
                                            } else {
                                                stringResource(R.string.vibration_record_button)
                                            },
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }

                                    OutlinedButton(
                                        onClick = {
                                            val samplesToExport = when {
                                                isManualRecording -> engine.getCurrentManualRecordingSnapshot()
                                                lastCompletedManualRecording.isNotEmpty() -> lastCompletedManualRecording
                                                recordedEvents.isNotEmpty() -> recordedEvents.first().samples
                                                else -> engine.getPreTriggerBufferSnapshot()
                                            }
                                            val prefix = if (activeMode == VibrationMode.SEISMOGRAPH) {
                                                "seismogram"
                                            } else {
                                                "vibration"
                                            }
                                            exportSamplesCsv(samplesToExport, prefix)
                                        },
                                        shape = CircleShape,
                                        modifier = Modifier
                                            .weight(1f)
                                            .minimumInteractiveComponentSize()
                                            .testTag("vibration_export_csv_button"),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.FileDownload,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp),
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = stringResource(R.string.vibration_export_csv_button),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                            }
                        }

                        // 8. Auto-triggered Event Log Card (Seismograph mode)
                        if (activeMode == VibrationMode.SEISMOGRAPH) {
                            VibrationEventLogCard(
                                events = recordedEvents,
                                thresholdMps2 = reading.effectiveTriggerThresholdMps2,
                                isDarkTheme = isDarkTheme,
                                onExportEvent = { event ->
                                    exportSamplesCsv(event.samples, "seismic_event_${event.id}")
                                },
                                onClearEvents = {
                                    engine.clearRecordedEvents()
                                    recordedEvents = emptyList()
                                },
                            )
                        }

                        // 9. Permanent small disclaimer note at bottom
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("vibration_disclaimer_banner"),
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.Top,
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Info,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier
                                        .padding(top = 1.dp)
                                        .size(16.dp),
                                )
                                Text(
                                    text = stringResource(R.string.vibration_disclaimer),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(12.dp))
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun VibrationStatusChipsRow(
    reading: VibrationReading,
    hasGyroscope: Boolean,
    isDarkTheme: Boolean,
) {
    val (goodBg, goodFg) = semanticGoodColors(isDarkTheme)
    val (warnBg, warnFg) = semanticWarningColors(isDarkTheme)
    val (errBg, errFg) = semanticErrorColors(isDarkTheme)

    FlowRow(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("vibration_status_chips"),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        val isQuiet = reading.noiseLevel == VibrationNoiseLevel.QUIET
        AssistChip(
            onClick = {},
            label = {
                Text(
                    text = if (isQuiet) {
                        stringResource(R.string.vibration_noise_quiet)
                    } else {
                        stringResource(R.string.vibration_noise_noisy)
                    },
                    style = MaterialTheme.typography.labelMedium,
                )
            },
            colors = AssistChipDefaults.assistChipColors(
                containerColor = if (isQuiet) goodBg else warnBg,
                labelColor = if (isQuiet) goodFg else warnFg,
            ),
            border = null,
        )

        AssistChip(
            onClick = {},
            label = {
                Text(
                    text = stringResource(R.string.vibration_sample_rate_chip, reading.sampleRateHz),
                    style = MaterialTheme.typography.labelMedium,
                )
            },
            colors = AssistChipDefaults.assistChipColors(
                containerColor = MaterialTheme.colorScheme.surfaceVariant,
                labelColor = MaterialTheme.colorScheme.onSurfaceVariant,
            ),
            border = null,
        )

        if (reading.calibrationStatus == VibrationCalibrationStatus.CALIBRATED) {
            AssistChip(
                onClick = {},
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Outlined.CheckCircle,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                    )
                },
                label = {
                    Text(
                        text = stringResource(R.string.vibration_calibrated_chip),
                        style = MaterialTheme.typography.labelMedium,
                    )
                },
                colors = AssistChipDefaults.assistChipColors(
                    containerColor = goodBg,
                    labelColor = goodFg,
                    leadingIconContentColor = goodFg,
                ),
                border = null,
            )
        } else if (reading.calibrationStatus == VibrationCalibrationStatus.HOLD_STILL) {
            AssistChip(
                onClick = {},
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Outlined.WarningAmber,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                    )
                },
                label = {
                    Text(
                        text = stringResource(R.string.vibration_place_flat_surface_chip),
                        style = MaterialTheme.typography.labelMedium,
                    )
                },
                colors = AssistChipDefaults.assistChipColors(
                    containerColor = warnBg,
                    labelColor = warnFg,
                    leadingIconContentColor = warnFg,
                ),
                border = null,
            )
        }

        if (reading.isHandlingMotion) {
            AssistChip(
                onClick = {},
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Outlined.WarningAmber,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                    )
                },
                label = {
                    Text(
                        text = stringResource(R.string.vibration_keep_flat_still_chip),
                        style = MaterialTheme.typography.labelMedium,
                    )
                },
                colors = AssistChipDefaults.assistChipColors(
                    containerColor = errBg,
                    labelColor = errFg,
                    leadingIconContentColor = errFg,
                ),
                border = null,
                modifier = Modifier.testTag("vibration_handling_chip"),
            )
        }

        if (reading.isTriggered) {
            AssistChip(
                onClick = {},
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Outlined.WarningAmber,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                    )
                },
                label = {
                    Text(
                        text = stringResource(R.string.vibration_triggered_chip),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                    )
                },
                colors = AssistChipDefaults.assistChipColors(
                    containerColor = errBg,
                    labelColor = errFg,
                    leadingIconContentColor = errFg,
                ),
                border = null,
            )
        }

        if (!hasGyroscope) {
            AssistChip(
                onClick = {},
                label = {
                    Text(
                        text = stringResource(R.string.vibration_no_gyro_chip),
                        style = MaterialTheme.typography.labelMedium,
                    )
                },
                colors = AssistChipDefaults.assistChipColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant,
                    labelColor = MaterialTheme.colorScheme.onSurfaceVariant,
                ),
                border = null,
            )
        }
    }
}

@Composable
private fun VibrationMetricsDashboard(
    reading: VibrationReading,
    unit: VibrationUnit,
    isDarkTheme: Boolean,
) {
    val rmsPrimary = when (unit) {
        VibrationUnit.MPS2 -> String.format(Locale.US, "%.3f m/s²", reading.rmsMps2)
        VibrationUnit.G -> String.format(Locale.US, "%.4f g", reading.rmsG)
        VibrationUnit.MM_PER_SEC -> String.format(Locale.US, "%.2f mm/s", reading.rmsVelocityMmPerSec)
    }
    val rmsSecondary = when (unit) {
        VibrationUnit.MPS2 -> String.format(Locale.US, "%.3f g • %.2f mm/s", reading.rmsG, reading.rmsVelocityMmPerSec)
        VibrationUnit.G -> String.format(Locale.US, "%.3f m/s² • %.2f mm/s", reading.rmsMps2, reading.rmsVelocityMmPerSec)
        VibrationUnit.MM_PER_SEC -> String.format(Locale.US, "%.3f m/s² • %.4f g", reading.rmsMps2, reading.rmsG)
    }

    val peakPrimary = when (unit) {
        VibrationUnit.G -> String.format(Locale.US, "%.3f g", reading.peakWindowMps2 / STANDARD_GRAVITY_MPS2)
        else -> String.format(Locale.US, "%.3f m/s²", reading.peakWindowMps2)
    }
    val peakHoldSub = when (unit) {
        VibrationUnit.G -> String.format(
            Locale.US,
            "3s hold: %.3f g",
            reading.peakHold3sMps2 / STANDARD_GRAVITY_MPS2,
        )
        else -> String.format(Locale.US, "3s hold: %.3f m/s²", reading.peakHold3sMps2)
    }

    val p2pText = when (unit) {
        VibrationUnit.G -> String.format(Locale.US, "%.3f g", reading.peakToPeakMps2 / STANDARD_GRAVITY_MPS2)
        else -> String.format(Locale.US, "%.3f m/s²", reading.peakToPeakMps2)
    }
    val crestText = String.format(Locale.US, "CF %.2f", reading.crestFactor)

    val dominantText = if (reading.dominantFrequencyHz > 0f) {
        String.format(Locale.US, "%.1f Hz", reading.dominantFrequencyHz)
    } else {
        "— Hz"
    }
    val velocitySub = String.format(Locale.US, "%.2f mm/s RMS", reading.rmsVelocityMmPerSec)

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            VibrationMetricCard(
                label = stringResource(R.string.vibration_metric_rms),
                value = rmsPrimary,
                subtitle = rmsSecondary,
                isDarkTheme = isDarkTheme,
                modifier = Modifier
                    .weight(1f)
                    .testTag("vibration_metric_rms"),
            )
            VibrationMetricCard(
                label = stringResource(R.string.vibration_metric_peak),
                value = peakPrimary,
                subtitle = peakHoldSub,
                isDarkTheme = isDarkTheme,
                modifier = Modifier
                    .weight(1f)
                    .testTag("vibration_metric_peak"),
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            VibrationMetricCard(
                label = "${stringResource(R.string.vibration_metric_peak_to_peak)} / ${stringResource(R.string.vibration_metric_crest_factor)}",
                value = p2pText,
                subtitle = crestText,
                isDarkTheme = isDarkTheme,
                modifier = Modifier
                    .weight(1f)
                    .testTag("vibration_metric_crest"),
            )
            VibrationMetricCard(
                label = stringResource(R.string.vibration_metric_dominant_hz),
                value = dominantText,
                subtitle = velocitySub,
                isDarkTheme = isDarkTheme,
                modifier = Modifier
                    .weight(1f)
                    .testTag("vibration_metric_dominant_hz"),
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            VibrationMetricCard(
                label = stringResource(R.string.vibration_metric_sample_rate),
                value = String.format(Locale.US, "%.1f Hz", reading.sampleRateHz),
                subtitle = String.format(Locale.US, "Nyquist %.0f Hz", reading.sampleRateHz * 0.5f),
                isDarkTheme = isDarkTheme,
                modifier = Modifier.weight(1f),
            )
            VibrationMetricCard(
                label = stringResource(R.string.vibration_metric_noise_floor),
                value = String.format(Locale.US, "%.3f m/s²", reading.noiseFloorSigmaMps2),
                subtitle = String.format(Locale.US, "T = %.2f m/s²", reading.effectiveTriggerThresholdMps2),
                isDarkTheme = isDarkTheme,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun VibrationMetricCard(
    label: String,
    value: String,
    subtitle: String,
    isDarkTheme: Boolean,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        shadowElevation = if (isDarkTheme) 0.dp else 1.5.dp,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun VibrationEventLogCard(
    events: List<VibrationEventRecord>,
    thresholdMps2: Float,
    isDarkTheme: Boolean,
    onExportEvent: (VibrationEventRecord) -> Unit,
    onClearEvents: () -> Unit,
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("vibration_event_log_card"),
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surface,
        shadowElevation = if (isDarkTheme) 0.dp else 2.dp,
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
                    text = stringResource(R.string.vibration_events_title, events.size),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                )
                if (events.isNotEmpty()) {
                    TextButton(
                        onClick = onClearEvents,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("vibration_clear_events_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.DeleteOutline,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(text = stringResource(R.string.vibration_events_clear))
                    }
                }
            }

            if (events.isEmpty()) {
                Text(
                    text = stringResource(R.string.vibration_events_empty, thresholdMps2),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                events.forEachIndexed { index, event ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Text(
                                text = stringResource(
                                    R.string.vibration_event_item_title,
                                    event.id,
                                    event.mmi.roman,
                                    event.mmi.descriptor,
                                ),
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = stringResource(
                                    R.string.vibration_event_item_subtitle,
                                    event.peakPgaMps2,
                                    event.dominantFrequencyHz,
                                    event.samples.size,
                                ),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }

                        IconButton(
                            onClick = { onExportEvent(event) },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("vibration_export_event_${event.id}"),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.FileDownload,
                                contentDescription = stringResource(R.string.vibration_event_export_desc, event.id),
                                tint = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }

                    if (index < events.lastIndex) {
                        HorizontalDivider(
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun VibrationNoSensorState(modifier: Modifier = Modifier) {
    Column(
        modifier = modifier.testTag("vibration_no_sensor_state"),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(
            imageVector = Icons.Outlined.SensorsOff,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.error,
            modifier = Modifier.size(56.dp),
        )
        Spacer(modifier = Modifier.height(16.dp))
        Text(
            text = stringResource(R.string.vibration_no_sensor_title),
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = stringResource(R.string.vibration_no_sensor_subtitle),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}
