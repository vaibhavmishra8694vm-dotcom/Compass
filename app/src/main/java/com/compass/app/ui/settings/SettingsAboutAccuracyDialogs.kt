package com.compass.app.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import com.compass.app.R
import com.compass.app.ui.common.LocalSecureFlagPolicy
import com.compass.app.ui.theme.semanticErrorColors
import com.compass.app.ui.theme.semanticGoodColors
import com.compass.app.utils.AccuracySelfCheckRunner
import com.compass.app.utils.SelfCheckReport
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * In-app "About accuracy" dialog under Settings > About presenting expected precision and
 * hardware limits in plain words (matching docs/ACCURACY.md).
 */
@Composable
internal fun AboutAccuracyDialog(
    onDismiss: () -> Unit,
) {
    val rows = listOf(
        R.string.about_accuracy_row_sun to R.string.about_accuracy_val_sun,
        R.string.about_accuracy_row_moon to R.string.about_accuracy_val_moon,
        R.string.about_accuracy_row_planets to R.string.about_accuracy_val_planets,
        R.string.about_accuracy_row_sun_times to R.string.about_accuracy_val_sun_times,
        R.string.about_accuracy_row_panchang to R.string.about_accuracy_val_panchang,
        R.string.about_accuracy_row_prayer to R.string.about_accuracy_val_prayer,
        R.string.about_accuracy_row_geodesy to R.string.about_accuracy_val_geodesy,
        R.string.about_accuracy_row_compass to R.string.about_accuracy_val_compass,
        R.string.about_accuracy_row_level to R.string.about_accuracy_val_level,
        R.string.about_accuracy_row_declination to R.string.about_accuracy_val_declination,
        R.string.about_accuracy_row_metal to R.string.about_accuracy_val_metal,
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(securePolicy = LocalSecureFlagPolicy.current),
        title = {
            Text(
                text = stringResource(R.string.about_accuracy_dialog_title),
                style = MaterialTheme.typography.titleLarge,
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 420.dp)
                    .verticalScroll(rememberScrollState())
                    .testTag("about_accuracy_dialog_content"),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = stringResource(R.string.about_accuracy_intro),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                rows.forEachIndexed { index, (featureRes, valueRes) ->
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Text(
                            text = stringResource(featureRes),
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = stringResource(valueRes),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    if (index < rows.lastIndex) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("about_accuracy_close_button"),
            ) {
                Text(text = stringResource(R.string.about_accuracy_close_button))
            }
        },
    )
}

/**
 * In-app offline "Self-check" dialog under Settings > About that executes
 * [AccuracySelfCheckRunner.runAll] off the main thread (<500 ms) and displays per-check results.
 */
@Composable
internal fun AccuracySelfCheckDialog(
    isDarkTheme: Boolean,
    onDismiss: () -> Unit,
) {
    var runKey by remember { mutableIntStateOf(0) }
    var report by remember { mutableStateOf<SelfCheckReport?>(null) }

    LaunchedEffect(runKey) {
        report = null
        report = withContext(Dispatchers.Default) {
            AccuracySelfCheckRunner.runAll()
        }
    }

    val (goodBg, goodFg) = semanticGoodColors(isDarkTheme)
    val (errBg, errFg) = semanticErrorColors(isDarkTheme)

    AlertDialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(securePolicy = LocalSecureFlagPolicy.current),
        title = {
            Text(
                text = stringResource(R.string.self_check_dialog_title),
                style = MaterialTheme.typography.titleLarge,
            )
        },
        text = {
            val currentReport = report
            if (currentReport == null) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 16.dp)
                        .testTag("self_check_loading"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 2.5.dp)
                    Text(
                        text = stringResource(R.string.self_check_running_label),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 420.dp)
                        .verticalScroll(rememberScrollState())
                        .testTag("self_check_results_list"),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (currentReport.allPassed) goodBg else errBg,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = if (currentReport.allPassed) {
                                stringResource(
                                    R.string.self_check_summary_pass_format,
                                    currentReport.totalCount,
                                    currentReport.totalDurationMs,
                                )
                            } else {
                                stringResource(
                                    R.string.self_check_summary_fail_format,
                                    currentReport.passedCount,
                                    currentReport.totalCount,
                                    currentReport.totalDurationMs,
                                )
                            },
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                            color = if (currentReport.allPassed) goodFg else errFg,
                            modifier = Modifier
                                .padding(horizontal = 12.dp, vertical = 8.dp)
                                .testTag("self_check_summary_text"),
                        )
                    }

                    currentReport.items.forEachIndexed { index, item ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.Top,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(end = 8.dp),
                                verticalArrangement = Arrangement.spacedBy(2.dp),
                            ) {
                                Text(
                                    text = item.title,
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Medium),
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                Text(
                                    text = item.detail,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Surface(
                                shape = CircleShape,
                                color = if (item.passed) goodBg else errBg,
                            ) {
                                Text(
                                    text = if (item.passed) {
                                        stringResource(R.string.self_check_status_pass)
                                    } else {
                                        stringResource(R.string.self_check_status_fail)
                                    },
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                    color = if (item.passed) goodFg else errFg,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                )
                            }
                        }
                        if (index < currentReport.items.lastIndex) {
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                        }
                    }
                    Spacer(modifier = Modifier.size(2.dp))
                }
            }
        },
        dismissButton = {
            TextButton(
                onClick = { runKey++ },
                modifier = Modifier.testTag("self_check_rerun_button"),
            ) {
                Text(text = stringResource(R.string.self_check_rerun_button))
            }
        },
        confirmButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("self_check_close_button"),
            ) {
                Text(text = stringResource(R.string.self_check_close_button))
            }
        },
    )
}
