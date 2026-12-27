package com.compass.app.ui.vibration

import android.view.WindowManager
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.ScreenLockPortrait
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.compass.app.R
import com.compass.app.data.AppSettings
import com.compass.app.sensors.VibrationSensorStatus
import com.compass.app.sensors.rememberVibrationSensorState
import com.compass.app.utils.AppErrorReporter
import com.compass.app.utils.MetalToneSynthesizer
import com.compass.app.utils.VibrationAlertMode
import com.compass.app.utils.VibrationCalibrationStatus
import com.compass.app.utils.VibrationCsvExportBridge
import com.compass.app.utils.VibrationEngine
import com.compass.app.utils.VibrationEventRecord
import com.compass.app.utils.VibrationGraphPoint
import com.compass.app.utils.VibrationMode
import com.compass.app.utils.VibrationReading
import com.compass.app.utils.VibrationRecordedSample
import com.compass.app.utils.VibrationUnit
import com.compass.app.utils.findActivity
import com.compass.app.utils.formatVibrationSamplesToCsv
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

private const val GRAPH_MIN_SAMPLE_INTERVAL_NS = 16_000_000L // ~60 FPS UI trace cap
private const val ALERT_BEEP_PITCH_HZ = 880f
private const val ALERT_BEEP_DURATION_MS = 180

/**
 * Full-screen scientific Vibration Meter & Seismograph tool.
 *
 * - Uses raw `TYPE_ACCELEROMETER` (~200 Hz with fallbacks) + `TYPE_GYROSCOPE` strictly while
 *   foregrounded (`Lifecycle.State.STARTED`).
 * - Applies 2nd-order Butterworth HPF/LPF filtering, Radix-2 Hann-windowed 3-axis FFT, dynamic
 *   sample-rate tracking, 2-second stability-gated surface zeroing, gyroscope handling rejection,
 *   5-second pre-trigger ring buffer, USGS MMI mapping, and zero-permission SAF CSV export.
 */
@OptIn(ExperimentalMaterial3Api::class)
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

    val sensorMonitor = remember(context) { com.compass.app.sensors.VibrationSensorMonitor(context.applicationContext) }
    var sensorStatus by remember { mutableStateOf<VibrationSensorStatus>(VibrationSensorStatus.WaitingForSensor) }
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

    LaunchedEffect(activeMode) { engine.setMode(activeMode) }
    LaunchedEffect(settings.vibrationFftWindowSize) { engine.setFftWindowSize(settings.vibrationFftWindowSize) }
    LaunchedEffect(settings.vibrationTriggerThresholdMps2) { engine.setUserTriggerThreshold(settings.vibrationTriggerThresholdMps2) }

    DisposableEffect(activity, settings.vibrationKeepScreenOn, settings.keepScreenOn) {
        val window = activity?.window
        if (window != null && settings.vibrationKeepScreenOn) {
            runCatching { window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) }
                .onFailure { err -> AppErrorReporter.recordError("VibrationKeepScreenOn", err) }
        }
        onDispose {
            if (window != null && !settings.keepScreenOn) {
                runCatching { window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) }
                    .onFailure { err -> AppErrorReporter.recordError("VibrationKeepScreenOnClear", err) }
            }
        }
    }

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
    var lastUiEmitNs by remember { mutableLongStateOf(0L) }
    var recordedEvents by remember { mutableStateOf<List<VibrationEventRecord>>(emptyList()) }
    var isManualRecording by remember { mutableStateOf(false) }
    var manualSampleCount by remember { mutableIntStateOf(0) }
    var lastCompletedManualRecording by remember { mutableStateOf<List<VibrationRecordedSample>>(emptyList()) }
    var lastAlertedEventCount by remember { mutableIntStateOf(0) }
    var prevCalibrationStatus by remember { mutableStateOf(VibrationCalibrationStatus.IDLE) }
    val latestGraphWindowSec by androidx.compose.runtime.rememberUpdatedState(settings.vibrationGraphWindowSeconds)
    val latestManualRecording by androidx.compose.runtime.rememberUpdatedState(isManualRecording)

    val placeFlatSnackbar = stringResource(R.string.vibration_place_flat_snackbar)
    val csvEmptyMessage = stringResource(R.string.vibration_export_csv_empty)
    val csvSuccessMessage = stringResource(R.string.vibration_export_csv_success)
    val csvFailedMessage = stringResource(R.string.vibration_export_csv_failed)

    LaunchedEffect(sensorMonitor, lifecycleOwner) {
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            sensorMonitor.observeVibration().collect { status ->
                if (status !is VibrationSensorStatus.Active) {
                    sensorStatus = status
                    return@collect
                }
                if (sensorStatus !is VibrationSensorStatus.Active ||
                    (sensorStatus as? VibrationSensorStatus.Active)?.hasGyroscope != status.hasGyroscope
                ) {
                    sensorStatus = status
                }
                val processed = engine.processSample(status.sample) ?: return@collect
                val ts = processed.timestampNs
                var graphDirty = false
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
                    val windowNs = latestGraphWindowSec.coerceIn(10, 60) * 1_000_000_000L
                    while (graphDeque.size > 1 && (ts - graphDeque.first().timestampNs) > windowNs) {
                        graphDeque.removeFirst()
                    }
                    graphDirty = true
                }
                val uiDue = lastUiEmitNs == 0L ||
                    (ts - lastUiEmitNs) >= 33_000_000L ||
                    processed.triggerEventCount != reading.triggerEventCount ||
                    processed.calibrationStatus != reading.calibrationStatus
                if (uiDue) {
                    lastUiEmitNs = ts
                    reading = processed
                    recordedEvents = engine.recordedEvents
                    if (latestManualRecording) {
                        manualSampleCount = engine.getCurrentManualRecordingSnapshot().size
                    }
                    if (graphDirty) {
                        graphSnapshot = graphDeque.toList()
                    }
                }
            }
        }
    }

    LaunchedEffect(activeMode) {
        graphDeque.clear()
        graphSnapshot = emptyList()
        lastGraphAppendNs = 0L
        lastUiEmitNs = 0L
    }

    LaunchedEffect(reading.triggerEventCount, settings.vibrationAlertMode) {
        if (reading.triggerEventCount > lastAlertedEventCount) {
            lastAlertedEventCount = reading.triggerEventCount
            when (settings.vibrationAlertMode) {
                VibrationAlertMode.SOUND -> {
                    coroutineScope.launch(Dispatchers.Default) {
                        toneSynthesizer.playBeepPulse(pitchHz = ALERT_BEEP_PITCH_HZ, durationMillis = ALERT_BEEP_DURATION_MS)
                    }
                }
                VibrationAlertMode.VIBRATE -> haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                VibrationAlertMode.OFF -> Unit
            }
        }
    }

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
        coroutineScope.launch {
            val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
            val fileName = "${prefix}_${stamp}.csv"
            val csv = kotlinx.coroutines.withContext(Dispatchers.Default) {
                formatVibrationSamplesToCsv(samples)
            }
            VibrationCsvExportBridge.launchCsvExport(
                activity = hostActivity,
                suggestedFileName = fileName,
                csvContent = csv,
            ) { result ->
                coroutineScope.launch {
                    snackbarHostState.showSnackbar(if (result.isSuccess) csvSuccessMessage else csvFailedMessage)
                }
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

                        VibrationStatusChipsRow(
                            reading = reading,
                            hasGyroscope = status.hasGyroscope,
                            isDarkTheme = isDarkTheme,
                        )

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

                        if (activeMode == VibrationMode.SEISMOGRAPH) {
                            MmiIntensityBadge(
                                mmi = reading.mmi,
                                pgaMps2 = reading.pgaMps2,
                                isDarkTheme = isDarkTheme,
                            )
                        }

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

                        VibrationMetricsDashboard(
                            reading = reading,
                            unit = settings.vibrationUnit,
                            isDarkTheme = isDarkTheme,
                        )

                        VibrationControlsCard(
                            isDarkTheme = isDarkTheme,
                            isManualRecording = isManualRecording,
                            manualSampleCount = manualSampleCount,
                            onCalibrateSurface = {
                                val ok = engine.calibrateSurface()
                                coroutineScope.launch {
                                    if (ok) {
                                        val msg = context.getString(
                                            R.string.vibration_calibrated_snackbar,
                                            engine.currentNoiseFloorSigmaMps2,
                                        )
                                        snackbarHostState.showSnackbar(msg)
                                    } else {
                                        snackbarHostState.showSnackbar(placeFlatSnackbar)
                                    }
                                }
                            },
                            onToggleManualRecording = {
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
                            onExportCsv = {
                                val samplesToExport = when {
                                    isManualRecording -> engine.getCurrentManualRecordingSnapshot()
                                    lastCompletedManualRecording.isNotEmpty() -> lastCompletedManualRecording
                                    recordedEvents.isNotEmpty() -> recordedEvents.first().samples
                                    else -> engine.getPreTriggerBufferSnapshot()
                                }
                                val prefix = if (activeMode == VibrationMode.SEISMOGRAPH) "seismogram" else "vibration"
                                exportSamplesCsv(samplesToExport, prefix)
                            },
                        )

                        if (activeMode == VibrationMode.SEISMOGRAPH) {
                            VibrationEventLogCard(
                                events = recordedEvents,
                                thresholdMps2 = reading.effectiveTriggerThresholdMps2,
                                isDarkTheme = isDarkTheme,
                                onExportEvent = { event -> exportSamplesCsv(event.samples, "seismic_event_${event.id}") },
                                onClearEvents = {
                                    engine.clearRecordedEvents()
                                    recordedEvents = emptyList()
                                },
                            )
                        }

                        VibrationDisclaimerBanner()

                        Spacer(modifier = Modifier.height(12.dp))
                    }
                }
            }
        }
    }
}
