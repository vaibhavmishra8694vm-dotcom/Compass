package com.compass.app.ui.online

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.AccessTime
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.CloudSync
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.compass.app.AppContainer
import com.compass.app.R
import com.compass.app.core.location.ActiveLocation
import com.compass.app.core.online.OnlineCheckCategory
import com.compass.app.core.online.OnlineSources
import com.compass.app.core.online.OnlineVerificationEngine
import com.compass.app.core.online.PrayerAdjustmentSuggestion
import com.compass.app.core.online.VerificationReportFormatter
import com.compass.app.core.online.VerificationRow
import com.compass.app.core.online.VerificationStatus
import com.compass.app.data.AppSettings
import com.compass.app.location.rememberLocationState
import com.compass.app.ui.common.LocalSecureFlagPolicy
import com.compass.app.utils.Formatters
import com.compass.app.utils.PanchangEngine
import com.compass.app.utils.PrayerAdjustments
import com.compass.app.utils.PrayerName
import kotlinx.coroutines.launch
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone
import kotlin.math.abs

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VerifyDataOnlineScreen(
    settings: AppSettings,
    initialAutoRunCategory: OnlineCheckCategory? = null,
    onNavigateBack: () -> Unit,
    onAcceptOnlineConsent: () -> Unit,
    onApplyElevationOverride: (Double?) -> Unit,
    onApplyPrayerAdjustments: (PrayerAdjustments) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val appContainer = remember(context) { AppContainer.getInstance(context.applicationContext) }
    val engine = remember(appContainer) { appContainer.onlineVerificationEngine }
    val snapshot by engine.state.collectAsStateWithLifecycle()
    val locationController = rememberLocationState()
    val activeLocation = locationController.activeLocation

    val coroutineScope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    var pendingActionAfterConsent by remember { mutableStateOf<(() -> Unit)?>(null) }
    var showConsentDialog by remember { mutableStateOf(false) }
    var includeCoordsInCopy by remember { mutableStateOf(false) }
    var pendingElevationConfirm by remember { mutableStateOf<Double?>(null) }
    var pendingPrayerSuggestion by remember { mutableStateOf<PrayerAdjustmentSuggestion?>(null) }
    var autoRunHandled by remember { mutableStateOf(false) }

    val reportCopiedMsg = stringResource(R.string.verify_online_report_copied)

    fun runWithConsent(action: suspend (AppSettings) -> Unit) {
        if (engine.isAllowedBySettings(settings)) {
            coroutineScope.launch { action(settings) }
        } else {
            pendingActionAfterConsent = {
                val enabledSettings = settings.copy(
                    onlineFeaturesEnabled = true,
                    onlineConsentAccepted = true,
                )
                coroutineScope.launch { action(enabledSettings) }
            }
            showConsentDialog = true
        }
    }

    LaunchedEffect(initialAutoRunCategory, activeLocation != null) {
        if (initialAutoRunCategory != null && !autoRunHandled) {
            autoRunHandled = true
            runWithConsent { effectiveSettings ->
                engine.runCategory(initialAutoRunCategory, activeLocation, effectiveSettings)
            }
        }
    }

    Scaffold(
        modifier = modifier
            .fillMaxSize()
            .testTag("verify_online_screen"),
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets.safeDrawing,
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = stringResource(R.string.verify_online_title),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                    )
                },
                navigationIcon = {
                    IconButton(
                        onClick = onNavigateBack,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("verify_online_back_button"),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                            contentDescription = stringResource(R.string.settings_back_description),
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                ),
            )
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 680.dp),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                // Header card: Run all + method difference note
                item(key = "header") {
                    Card(
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                        ),
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Info,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(20.dp),
                                )
                                Text(
                                    text = stringResource(R.string.verify_online_note_methods),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            if (!engine.isAllowedBySettings(settings)) {
                                Text(
                                    text = stringResource(R.string.verify_online_disabled_notice),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.tertiary,
                                )
                            }
                            if (activeLocation == null) {
                                Text(
                                    text = stringResource(R.string.verify_online_no_location),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.error,
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Button(
                                    onClick = {
                                        runWithConsent { effectiveSettings ->
                                            engine.runAll(activeLocation, effectiveSettings)
                                        }
                                    },
                                    enabled = !snapshot.isRunning,
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("verify_online_run_all_button"),
                                ) {
                                    if (snapshot.isRunning) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(18.dp),
                                            strokeWidth = 2.dp,
                                            color = MaterialTheme.colorScheme.onPrimary,
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(stringResource(R.string.verify_online_running))
                                    } else {
                                        Icon(
                                            imageVector = Icons.Outlined.CloudSync,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp),
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(stringResource(R.string.verify_online_run_all))
                                    }
                                }
                                if (settings.onlineElevationOverrideMeters != null) {
                                    TextButton(
                                        onClick = { onApplyElevationOverride(null) },
                                        modifier = Modifier.testTag("verify_online_reset_elev_button"),
                                    ) {
                                        Text(stringResource(R.string.verify_online_clear_elevation))
                                    }
                                }
                            }
                        }
                    }
                }

                // One section card per online check category
                items(
                    count = OnlineCheckCategory.entries.size,
                    key = { OnlineCheckCategory.entries[it].name },
                ) { idx ->
                    val category = OnlineCheckCategory.entries[idx]
                    val rows = snapshot.rowsByCategory[category].orEmpty()
                    val isThisRunning = snapshot.isRunning && snapshot.runningCategory == category
                    VerificationCategoryCard(
                        category = category,
                        rows = rows,
                        isRunning = isThisRunning,
                        anyRunning = snapshot.isRunning,
                        settings = settings,
                        onRunCategory = {
                            runWithConsent { effectiveSettings ->
                                engine.runCategory(category, activeLocation, effectiveSettings)
                            }
                        },
                        onOpenDateSettings = {
                            runCatching {
                                context.startActivity(
                                    Intent(Settings.ACTION_DATE_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                                )
                            }
                        },
                        onRequestUseElevation = { elev -> pendingElevationConfirm = elev },
                        onRequestApplyPrayerSuggestion = { suggestion -> pendingPrayerSuggestion = suggestion },
                    )
                }

                // Panchang browser comparison card
                item(key = "panchang_compare") {
                    PanchangBrowserCompareCard(
                        activeLocation = activeLocation,
                        settings = settings,
                        onOpenDrikPanchang = {
                            runCatching {
                                context.startActivity(
                                    Intent(Intent.ACTION_VIEW, Uri.parse(OnlineSources.DRIK_PANCHANG_BROWSER_URL)),
                                )
                            }
                        },
                    )
                }

                // Copy report footer card
                item(key = "copy_report") {
                    Card(
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                        ),
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Checkbox(
                                    checked = includeCoordsInCopy,
                                    onCheckedChange = { includeCoordsInCopy = it },
                                    modifier = Modifier.testTag("verify_online_include_coords_checkbox"),
                                )
                                Text(
                                    text = stringResource(R.string.verify_online_include_coords),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                            }
                            OutlinedButton(
                                onClick = {
                                    val report = VerificationReportFormatter.formatReport(
                                        snapshot = snapshot,
                                        includeRoundedCoordinates = includeCoordsInCopy,
                                    )
                                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                    cm?.setPrimaryClip(ClipData.newPlainText("Verification Report", report))
                                    coroutineScope.launch {
                                        snackbarHostState.showSnackbar(reportCopiedMsg)
                                    }
                                },
                                enabled = snapshot.allRows.isNotEmpty(),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("verify_online_copy_report_button"),
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.ContentCopy,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(stringResource(R.string.verify_online_copy_report))
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(16.dp))
                }
            }
        }
    }

    if (showConsentDialog) {
        OnlineConsentDialog(
            onAccept = {
                showConsentDialog = false
                onAcceptOnlineConsent()
                val action = pendingActionAfterConsent
                pendingActionAfterConsent = null
                action?.invoke()
            },
            onDecline = {
                showConsentDialog = false
                pendingActionAfterConsent = null
            },
        )
    }

    pendingElevationConfirm?.let { elev ->
        AlertDialog(
            onDismissRequest = { pendingElevationConfirm = null },
            properties = DialogProperties(securePolicy = LocalSecureFlagPolicy.current),
            title = { Text(stringResource(R.string.verify_online_use_elevation_confirm_title)) },
            text = { Text(stringResource(R.string.verify_online_use_elevation_confirm_body, elev)) },
            confirmButton = {
                Button(
                    onClick = {
                        pendingElevationConfirm = null
                        onApplyElevationOverride(elev)
                        coroutineScope.launch {
                            snackbarHostState.showSnackbar(
                                context.getString(R.string.verify_online_elevation_applied, elev),
                            )
                        }
                    },
                ) {
                    Text(stringResource(R.string.map_picker_confirm))
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingElevationConfirm = null }) {
                    Text(stringResource(R.string.map_picker_cancel))
                }
            },
        )
    }

    pendingPrayerSuggestion?.let { suggestion ->
        val label = prayerDisplayLabel(suggestion.prayer)
        AlertDialog(
            onDismissRequest = { pendingPrayerSuggestion = null },
            properties = DialogProperties(securePolicy = LocalSecureFlagPolicy.current),
            title = { Text(stringResource(R.string.verify_online_apply_adjustment_title)) },
            text = {
                Text(
                    stringResource(
                        R.string.verify_online_apply_adjustment_body,
                        label,
                        suggestion.newTotalAdjustmentMinutes,
                    ),
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        pendingPrayerSuggestion = null
                        val updated = OnlineVerificationEngine.applyPrayerSuggestion(
                            settings.prayerAdjustments,
                            suggestion,
                        )
                        onApplyPrayerAdjustments(updated)
                        coroutineScope.launch {
                            snackbarHostState.showSnackbar(
                                context.getString(
                                    R.string.verify_online_adjustment_applied,
                                    label,
                                    suggestion.newTotalAdjustmentMinutes,
                                ),
                            )
                        }
                    },
                ) {
                    Text(stringResource(R.string.verify_online_apply_adjustment))
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingPrayerSuggestion = null }) {
                    Text(stringResource(R.string.map_picker_cancel))
                }
            },
        )
    }
}

@Composable
private fun VerificationCategoryCard(
    category: OnlineCheckCategory,
    rows: List<VerificationRow>,
    isRunning: Boolean,
    anyRunning: Boolean,
    settings: AppSettings,
    onRunCategory: () -> Unit,
    onOpenDateSettings: () -> Unit,
    onRequestUseElevation: (Double) -> Unit,
    onRequestApplyPrayerSuggestion: (PrayerAdjustmentSuggestion) -> Unit,
) {
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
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
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = OnlineVerificationEngine.categoryLabel(category),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f),
                )
                FilledTonalButton(
                    onClick = onRunCategory,
                    enabled = !anyRunning,
                    modifier = Modifier.testTag("verify_run_${category.name.lowercase()}"),
                ) {
                    if (isRunning) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                    } else {
                        Icon(
                            imageVector = Icons.Outlined.PlayArrow,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(stringResource(R.string.verify_online_run_one))
                    }
                }
            }

            if (rows.isNotEmpty()) {
                rows.forEachIndexed { idx, row ->
                    if (idx > 0) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                    }
                    VerificationRowItem(
                        row = row,
                        settings = settings,
                        onOpenDateSettings = onOpenDateSettings,
                        onRequestUseElevation = onRequestUseElevation,
                        onRequestApplyPrayerSuggestion = onRequestApplyPrayerSuggestion,
                    )
                }
            }
        }
    }
}

@Composable
private fun VerificationRowItem(
    row: VerificationRow,
    settings: AppSettings,
    onOpenDateSettings: () -> Unit,
    onRequestUseElevation: (Double) -> Unit,
    onRequestApplyPrayerSuggestion: (PrayerAdjustmentSuggestion) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = row.label,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f),
            )
            VerificationStatusChip(status = row.status)
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.verify_online_col_ours),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = row.ourValue,
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.verify_online_col_online),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = row.onlineValue,
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = stringResource(R.string.verify_online_col_diff),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = row.differenceText,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                )
            }
        }
        val checkedTime = Formatters.formatClockTimeInTimeZone(
            row.checkedAtMillis,
            settings.timeFormat,
            TimeZone.getDefault(),
        )
        Text(
            text = "${stringResource(R.string.verify_online_col_tolerance)}: ${row.toleranceText} · " +
                stringResource(R.string.verify_online_source_format, row.sourceName, checkedTime),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        row.note?.let { note ->
            Text(
                text = note,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        // Actionable follow-ups
        val clockOff = row.clockOffsetSeconds
        if (clockOff != null && abs(clockOff) > OnlineVerificationEngine.CLOCK_WARN_SECONDS) {
            OutlinedButton(
                onClick = onOpenDateSettings,
                modifier = Modifier.testTag("verify_open_date_settings_button"),
            ) {
                Icon(Icons.Outlined.AccessTime, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(stringResource(R.string.verify_online_open_date_settings))
            }
        }
        row.onlineElevationMeters?.let { elev ->
            OutlinedButton(
                onClick = { onRequestUseElevation(elev) },
                modifier = Modifier.testTag("verify_use_online_elevation_button"),
            ) {
                Text(stringResource(R.string.verify_online_use_elevation))
            }
        }
        row.prayerSuggestion?.let { suggestion ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = stringResource(
                        R.string.verify_online_prayer_suggestion_format,
                        suggestion.suggestedDeltaMinutes,
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.primary,
                )
                TextButton(
                    onClick = { onRequestApplyPrayerSuggestion(suggestion) },
                    modifier = Modifier.testTag("verify_apply_prayer_${suggestion.prayer.name.lowercase()}"),
                ) {
                    Text(stringResource(R.string.verify_online_apply_adjustment))
                }
            }
        }
    }
}

@Composable
private fun VerificationStatusChip(status: VerificationStatus) {
    val (labelRes, containerColor, contentColor, icon) = when (status) {
        VerificationStatus.MATCH -> Quad(
            R.string.verify_online_status_match,
            MaterialTheme.colorScheme.primaryContainer,
            MaterialTheme.colorScheme.onPrimaryContainer,
            Icons.Outlined.CheckCircle,
        )
        VerificationStatus.SMALL_DIFFERENCE -> Quad(
            R.string.verify_online_status_small_diff,
            MaterialTheme.colorScheme.tertiaryContainer,
            MaterialTheme.colorScheme.onTertiaryContainer,
            Icons.Outlined.WarningAmber,
        )
        VerificationStatus.MISMATCH -> Quad(
            R.string.verify_online_status_mismatch,
            MaterialTheme.colorScheme.errorContainer,
            MaterialTheme.colorScheme.onErrorContainer,
            Icons.Outlined.ErrorOutline,
        )
        VerificationStatus.COULD_NOT_CHECK -> Quad(
            R.string.verify_online_status_failed,
            MaterialTheme.colorScheme.surfaceVariant,
            MaterialTheme.colorScheme.onSurfaceVariant,
            Icons.Outlined.Info,
        )
    }
    Surface(
        shape = RoundedCornerShape(999.dp),
        color = containerColor,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Icon(icon, contentDescription = null, tint = contentColor, modifier = Modifier.size(14.dp))
            Text(
                text = stringResource(labelRes),
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                color = contentColor,
            )
        }
    }
}

private data class Quad<A, B, C, D>(val first: A, val second: B, val third: C, val fourth: D)

@Composable
private fun PanchangBrowserCompareCard(
    activeLocation: ActiveLocation?,
    settings: AppSettings,
    onOpenDrikPanchang: () -> Unit,
) {
    val tz = TimeZone.getDefault()
    val summary = remember(activeLocation?.latitude, activeLocation?.longitude, settings.panchangAyanamsa) {
        val loc = activeLocation ?: return@remember null
        val cal = Calendar.getInstance(tz)
        runCatching {
            PanchangEngine.computeDailyPanchang(
                year = cal.get(Calendar.YEAR),
                month1Based = cal.get(Calendar.MONTH) + 1,
                day = cal.get(Calendar.DAY_OF_MONTH),
                latDeg = loc.latitude,
                lonDeg = loc.longitude,
                elevationMeters = loc.mslAltitudeMeters ?: loc.altitudeMeters ?: 0.0,
                ayanamsa = settings.panchangAyanamsa,
                monthSystem = settings.panchangMonthSystem,
                yearSystem = settings.panchangYearSystem,
                timeZone = tz,
            )
        }.getOrNull()
    }
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = stringResource(R.string.verify_online_panchang_card_title),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                text = stringResource(R.string.verify_online_panchang_card_body),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (summary != null && activeLocation != null) {
                val place = activeLocation.displayPlaceName().ifBlank {
                    String.format(Locale.US, "%.2f°, %.2f°", activeLocation.latitude, activeLocation.longitude)
                }
                val tithiName = PanchangEngine.TITHI_NAMES_EN.getOrElse(summary.udayaTithi.index - 1) { "" }
                val nakName = PanchangEngine.NAKSHATRA_NAMES_EN.getOrElse(summary.udayaNakshatra.index - 1) { "" }
                val rahuText = summary.muhurat.rahuKaal?.let { rk ->
                    "${Formatters.formatClockTimeInTimeZone(rk.startMillis, settings.timeFormat, tz)} – " +
                        Formatters.formatClockTimeInTimeZone(rk.endMillis, settings.timeFormat, tz)
                } ?: "—"
                val dateStr = String.format(
                    Locale.US,
                    "%04d-%02d-%02d",
                    summary.localYear,
                    summary.localMonth1Based,
                    summary.localDay,
                )
                Text(
                    text = "$dateStr · $place\nTithi: $tithiName · Nakshatra: $nakName\nRahu Kaal: $rahuText",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
            OutlinedButton(
                onClick = onOpenDrikPanchang,
                modifier = Modifier.testTag("verify_open_drik_panchang_button"),
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Outlined.OpenInNew,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(stringResource(R.string.verify_online_open_drik_panchang))
            }
        }
    }
}

private fun prayerDisplayLabel(prayer: PrayerName): String = when (prayer) {
    PrayerName.FAJR -> "Fajr"
    PrayerName.SUNRISE -> "Sunrise"
    PrayerName.DHUHR -> "Dhuhr"
    PrayerName.ASR -> "Asr"
    PrayerName.MAGHRIB -> "Maghrib"
    PrayerName.ISHA -> "Isha"
}
