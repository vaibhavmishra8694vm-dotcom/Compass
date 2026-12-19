package com.compass.app.ui.settings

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
import androidx.compose.material.icons.outlined.CheckCircleOutline
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.compass.app.AppContainer
import com.compass.app.R
import com.compass.app.core.heading.HeadingLease
import com.compass.app.sensors.CalibrationHygieneConstants
import com.compass.app.sensors.DisturbanceLevel
import com.compass.app.sensors.HeadingDiagnosticsSnapshot
import com.compass.app.ui.theme.semanticErrorColors
import com.compass.app.ui.theme.semanticGoodColors
import com.compass.app.ui.theme.semanticWarningColors
import com.compass.app.utils.SkyDisplayRotation
import java.util.Locale

/**
 * Hidden technical Heading & AR Diagnostics screen unlocked by tapping the app version 7 times
 * under Settings > About. Displays raw vs bias-corrected magnetometer vectors, expected WMM field
 * comparisons, every heading pipeline stage, dual-method deltas, disturbance flags, and AR budget.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HeadingDiagnosticsScreen(
    isDarkTheme: Boolean,
    onNavigateBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val appContext = LocalContext.current.applicationContext
    val lifecycleOwner = LocalLifecycleOwner.current
    val headingRepository = remember(appContext) { AppContainer.getInstance(appContext).headingRepository }

    DisposableEffect(lifecycleOwner, headingRepository) {
        var lease: HeadingLease? = null
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> if (lease == null) lease = headingRepository.acquire()
                Lifecycle.Event.ON_STOP -> {
                    lease?.close()
                    lease = null
                }
                else -> Unit
            }
        }
        if (lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) {
            lease = headingRepository.acquire()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            runCatching { lifecycleOwner.lifecycle.removeObserver(observer) }
            lease?.close()
            lease = null
        }
    }

    val diag by headingRepository.diagnosticsState.collectAsStateWithLifecycle()

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            CenterAlignedTopAppBar(
                title = {
                    Text(
                        text = stringResource(R.string.diagnostics_screen_title),
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold),
                    )
                },
                navigationIcon = {
                    IconButton(
                        onClick = onNavigateBack,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("diagnostics_back_button"),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                            contentDescription = stringResource(R.string.settings_back_description),
                        )
                    }
                },
                colors = TopAppBarDefaults.centerAlignedTopAppBarColors(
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
                    .fillMaxWidth()
                    .widthIn(max = 680.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                DisturbanceBannerCard(diag = diag, isDarkTheme = isDarkTheme)

                DiagnosticsSectionCard(
                    title = stringResource(R.string.diagnostics_section_disturbance_rules),
                    isDarkTheme = isDarkTheme,
                ) {
                    val raw = diag.rawDisturbance
                    val hyst = diag.hysteresis
                    val fieldState = when {
                        !raw.fieldRuleEvaluated -> "SKIPPED"
                        raw.fieldSevereAnomaly -> "VIOLATED (≥50% STRONG)"
                        raw.fieldAnomaly -> "VIOLATED"
                        else -> "OK"
                    }
                    val dipState = when {
                        !raw.dipRuleEvaluated -> "SKIPPED (${raw.dipSkipReason ?: "—"})"
                        raw.dipAnomaly -> "VIOLATED"
                        else -> "OK"
                    }
                    val methodState = when {
                        !raw.methodRuleEvaluated -> "SKIPPED (${raw.methodSkipReason ?: "—"})"
                        raw.methodAnomaly -> "VIOLATED"
                        else -> "OK"
                    }
                    DiagRow("Active level (after hysteresis)", hyst.displayedLevel.name)
                    DiagRow("Raw level (right now)", "${raw.level.name} (${raw.violatedRuleCount} rules)")
                    DiagRow("Magnitude rule", fieldState)
                    DiagRow("Dip rule", dipState)
                    DiagRow("Heading-methods rule", methodState)
                    DiagRow(
                        label = "Steady state (<0.3 rad/s)",
                        value = raw.angularSpeedRadPerSec?.let {
                            String.format(
                                Locale.US,
                                "%s (%.2f rad/s, %.1fs)",
                                if (raw.isSteady) "Yes" else "No",
                                it,
                                raw.steadyDurationMs / 1000f,
                            )
                        } ?: "Unknown",
                    )
                    DiagRow(
                        label = "Tilt from horizontal",
                        value = raw.tiltFromHorizontalDeg?.let {
                            String.format(Locale.US, "%.1f° (dip <60°, methods ≤60°)", it)
                        } ?: "—",
                    )
                    DiagRow(
                        label = "Enter timer (${hyst.pendingLevel?.name ?: "—"})",
                        value = String.format(
                            Locale.US,
                            "%.1fs / %.1fs",
                            hyst.pendingElapsedMs / 1000f,
                            CalibrationHygieneConstants.DISTURBANCE_ENTER_PERSIST_MS / 1000f,
                        ),
                    )
                    DiagRow(
                        label = "Clear timer",
                        value = String.format(
                            Locale.US,
                            "%.1fs / %.1fs",
                            hyst.clearElapsedMs / 1000f,
                            CalibrationHygieneConstants.DISTURBANCE_CLEAR_PERSIST_MS / 1000f,
                        ),
                    )
                    DiagRow(
                        label = "Warmup remaining",
                        value = String.format(Locale.US, "%.1fs", hyst.warmupRemainingMs / 1000f),
                    )
                    DiagRow(
                        label = "Banner dismissed",
                        value = formatRemainingMinSec(diag.bannerDismissedRemainingMs),
                    )
                }

                DiagnosticsSectionCard(
                    title = stringResource(R.string.diagnostics_section_magnetometer),
                    isDarkTheme = isDarkTheme,
                ) {
                    DiagRow(
                        label = "Raw (x, y, z)",
                        value = fmtVec3(diag.rawMagXUt, diag.rawMagYUt, diag.rawMagZUt),
                    )
                    DiagRow("Raw magnitude", fmtUt(diag.rawMagTotalUt))
                    DiagRow(
                        label = "Bias-corrected (x, y, z)",
                        value = fmtVec3(diag.correctedMagXUt, diag.correctedMagYUt, diag.correctedMagZUt),
                    )
                    DiagRow("Corrected magnitude", fmtUt(diag.correctedMagTotalUt))
                    DiagRow("Horizontal strength", fmtUt(diag.measuredHorizontalUt))
                    DiagRow("Measured dip angle", fmtDeg(diag.measuredDipDeg))
                }

                DiagnosticsSectionCard(
                    title = stringResource(R.string.diagnostics_section_expected_field),
                    isDarkTheme = isDarkTheme,
                ) {
                    DiagRow("WMM expected total", fmtUt(diag.expectedTotalUt))
                    DiagRow("WMM expected horizontal", fmtUt(diag.expectedHorizontalUt))
                    DiagRow("WMM expected dip", fmtDeg(diag.expectedDipDeg))
                    DiagRow("WMM expected declination", fmtDeg(diag.expectedDeclinationDeg))
                    DiagRow(
                        label = "Field magnitude delta",
                        value = diag.fieldDeltaPercent?.let {
                            String.format(Locale.US, "%.1f%% (mild >35%%, strong ≥50%%)", it)
                        } ?: "—",
                    )
                    DiagRow(
                        label = "Dip angle delta",
                        value = diag.dipDeltaDeg?.let {
                            String.format(Locale.US, "%.1f° (limit >20°)", it)
                        } ?: "—",
                    )
                }

                DiagnosticsSectionCard(
                    title = stringResource(R.string.diagnostics_section_pipeline),
                    isDarkTheme = isDarkTheme,
                ) {
                    DiagRow("1. Raw un-remapped yaw", fmtDeg(diag.rawUnremappedYawDeg))
                    DiagRow("2. Remapped heading", fmtDeg(diag.remappedHeadingDeg))
                    DiagRow("3. Tilt-comp accel+mag", fmtDeg(diag.tiltCompensatedAccelMagDeg))
                    DiagRow("4. Rotation Vector heading", fmtDeg(diag.rotationVectorHeadingDeg))
                    DiagRow(
                        label = "Method delta (RV vs accel+mag)",
                        value = diag.rvVsAccelMagDeltaDeg?.let {
                            String.format(Locale.US, "%.2f° (limit >15°)", it)
                        } ?: "—",
                    )
                    DiagRow("5. Declination applied", fmtDeg(diag.declinationAppliedDeg))
                    DiagRow("6. AR global offset applied", String.format(Locale.US, "%+.1f°", diag.arOffsetAppliedDeg))
                    DiagRow("7. Smoothed magnetic", fmtDeg(diag.smoothedMagneticHeadingDeg))
                    DiagRow("8. Displayed heading", fmtDeg(diag.displayedHeadingDeg))
                }

                DiagnosticsSectionCard(
                    title = stringResource(R.string.diagnostics_section_sensors),
                    isDarkTheme = isDarkTheme,
                ) {
                    DiagRow("Active orientation source", diag.activeOrientationSource)
                    DiagRow("Sensor accuracies", diag.sensorAccuraciesSummary)
                    DiagRow("Custom 3D bias active", if (diag.customBiasActive) "Yes" else "No")
                    DiagRow("Display rotation", formatDisplayRot(diag.displayRotation))
                    DiagRow("Posture (detected / active)", "${diag.detectedPosture} / ${diag.effectivePosture}")
                    DiagRow("Heading uncertainty", "±${diag.headingUncertaintyDeg}°")
                    DiagRow(
                        label = "AR total error budget",
                        value = diag.arTotalErrorBudgetDeg?.let { String.format(Locale.US, "±%.1f°", it) } ?: "—",
                    )
                }

                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }
}

@Composable
private fun DisturbanceBannerCard(
    diag: HeadingDiagnosticsSnapshot,
    isDarkTheme: Boolean,
) {
    val activeLevel = diag.hysteresis.displayedLevel
    val raw = diag.rawDisturbance
    val (bg, fg) = when (activeLevel) {
        DisturbanceLevel.STRONG -> semanticErrorColors(isDarkTheme)
        DisturbanceLevel.MILD -> semanticWarningColors(isDarkTheme)
        DisturbanceLevel.NONE -> semanticGoodColors(isDarkTheme)
    }
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("diagnostics_disturbance_card"),
        shape = RoundedCornerShape(20.dp),
        color = bg,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(
                imageVector = if (activeLevel == DisturbanceLevel.NONE) {
                    Icons.Outlined.CheckCircleOutline
                } else {
                    Icons.Outlined.WarningAmber
                },
                contentDescription = null,
                tint = fg,
                modifier = Modifier.size(22.dp),
            )
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = "${stringResource(R.string.diagnostics_section_disturbance)} — ${activeLevel.name}",
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                    color = fg,
                )
                Text(
                    text = when (activeLevel) {
                        DisturbanceLevel.STRONG -> diag.disturbance.message ?: stringResource(R.string.heading_disturbance_warning)
                        DisturbanceLevel.MILD -> stringResource(R.string.diagnostics_status_mild)
                        DisturbanceLevel.NONE -> stringResource(R.string.diagnostics_status_clear)
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = fg,
                )
                val triggers = buildList {
                    if (raw.fieldSevereAnomaly) {
                        add("Field ≥50%")
                    } else if (raw.fieldAnomaly) {
                        add("Field >35% or outside 20–80 µT")
                    }
                    if (raw.dipAnomaly) add("Dip >20°")
                    if (raw.methodAnomaly) add("RV vs Accel+Mag >15°")
                }.joinToString(" · ")
                if (triggers.isNotEmpty()) {
                    Text(
                        text = "Right now: $triggers",
                        style = MaterialTheme.typography.labelSmall,
                        color = fg,
                    )
                }
            }
        }
    }
}

@Composable
private fun DiagnosticsSectionCard(
    title: String,
    isDarkTheme: Boolean,
    content: @Composable () -> Unit,
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        shadowElevation = if (isDarkTheme) 0.dp else 1.dp,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.primary,
            )
            content()
        }
    }
}

@Composable
private fun DiagRow(
    label: String,
    value: String,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f).padding(end = 8.dp),
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}

private fun fmtUt(v: Float?): String =
    v?.takeIf { it.isFinite() }?.let { String.format(Locale.US, "%.2f µT", it) } ?: "—"

private fun fmtDeg(v: Float?): String =
    v?.takeIf { it.isFinite() }?.let { String.format(Locale.US, "%.2f°", it) } ?: "—"

private fun fmtVec3(x: Float?, y: Float?, z: Float?): String {
    if (x == null || y == null || z == null) return "—"
    if (!x.isFinite() || !y.isFinite() || !z.isFinite()) return "—"
    return String.format(Locale.US, "(%.1f, %.1f, %.1f)", x, y, z)
}

private fun formatDisplayRot(rot: Int): String = when (rot) {
    SkyDisplayRotation.ROTATION_90 -> "90° (ROTATION_90)"
    SkyDisplayRotation.ROTATION_180 -> "180° (ROTATION_180)"
    SkyDisplayRotation.ROTATION_270 -> "270° (ROTATION_270)"
    else -> "0° (ROTATION_0)"
}

private fun formatRemainingMinSec(remainingMs: Long): String {
    if (remainingMs <= 0L) return "No"
    val totalSec = (remainingMs / 1000L).coerceAtLeast(1L)
    val mins = totalSec / 60L
    val secs = totalSec % 60L
    return String.format(Locale.US, "%dm %02ds", mins, secs)
}
