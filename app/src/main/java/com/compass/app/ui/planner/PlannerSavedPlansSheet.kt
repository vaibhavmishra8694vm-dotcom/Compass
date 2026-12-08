package com.compass.app.ui.planner

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.ModalBottomSheetProperties
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import com.compass.app.R
import com.compass.app.data.AlignmentPlan
import com.compass.app.data.PlannerLoadState
import com.compass.app.data.TimeFormat
import com.compass.app.ui.common.LocalSecureFlagPolicy
import java.util.Locale

@Composable
internal fun PlannerLimitsDialog(
    onDismiss: () -> Unit,
) {
    val securePolicy = LocalSecureFlagPolicy.current
    AlertDialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(securePolicy = securePolicy),
        icon = {
            Icon(
                imageVector = Icons.Outlined.Info,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
            )
        },
        title = {
            Text(
                text = stringResource(R.string.planner_limits_title),
                fontWeight = FontWeight.SemiBold,
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = stringResource(R.string.planner_limits_message),
                    style = MaterialTheme.typography.bodyMedium,
                )
                Text(
                    text = stringResource(R.string.planner_limits_accuracy),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = {
            Button(
                onClick = onDismiss,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("planner_limits_ack_button"),
            ) {
                Text(stringResource(R.string.planner_limits_ack))
            }
        },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PlannerSavedPlansSheet(
    plansState: PlannerLoadState,
    defaultPlanName: String,
    canSaveCurrent: Boolean,
    timeFormat: TimeFormat,
    onSavePlan: (name: String, notes: String) -> Unit,
    onLoadPlan: (AlignmentPlan) -> Unit,
    onDeletePlan: (String) -> Unit,
    onResetCorrupted: () -> Unit,
    onDismiss: () -> Unit,
) {
    val securePolicy = LocalSecureFlagPolicy.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var planName by remember(defaultPlanName) { mutableStateOf(defaultPlanName) }
    var planNotes by remember { mutableStateOf("") }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        properties = ModalBottomSheetProperties(securePolicy = securePolicy),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = stringResource(R.string.planner_plans_title),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
            )

            OutlinedTextField(
                value = planName,
                onValueChange = { planName = it.take(60) },
                label = { Text(stringResource(R.string.planner_plans_name_label)) },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("planner_save_name_input"),
            )
            OutlinedTextField(
                value = planNotes,
                onValueChange = { planNotes = it.take(240) },
                label = { Text(stringResource(R.string.planner_plans_notes_label)) },
                maxLines = 2,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("planner_save_notes_input"),
            )
            Button(
                onClick = {
                    onSavePlan(planName, planNotes)
                    planNotes = ""
                },
                enabled = canSaveCurrent && planName.isNotBlank(),
                modifier = Modifier
                    .fillMaxWidth()
                    .minimumInteractiveComponentSize()
                    .testTag("planner_save_plan_button"),
            ) {
                Text(stringResource(R.string.planner_plans_save_current))
            }

            when (plansState) {
                PlannerLoadState.Loading -> Unit
                PlannerLoadState.DecryptionFailed -> {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
                        shape = RoundedCornerShape(16.dp),
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                text = stringResource(R.string.planner_plans_decrypt_error),
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                style = MaterialTheme.typography.bodyMedium,
                            )
                            OutlinedButton(
                                onClick = onResetCorrupted,
                                modifier = Modifier.testTag("planner_reset_corrupted_button"),
                            ) {
                                Text(stringResource(R.string.planner_plans_reset_storage))
                            }
                        }
                    }
                }
                is PlannerLoadState.Ready -> {
                    if (plansState.plans.isEmpty()) {
                        Text(
                            text = stringResource(R.string.planner_plans_empty),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(vertical = 8.dp),
                        )
                    } else {
                        LazyColumn(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(260.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            items(plansState.plans, key = { it.id }) { plan ->
                                Card(
                                    shape = RoundedCornerShape(14.dp),
                                    colors = CardDefaults.cardColors(
                                        containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                                    ),
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 14.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Column(
                                            modifier = Modifier.weight(1f),
                                            verticalArrangement = Arrangement.spacedBy(2.dp),
                                        ) {
                                            Text(
                                                text = plan.name,
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.SemiBold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                            Text(
                                                text = String.format(
                                                    Locale.US,
                                                    "Az %.1f° · El %.1f° · %s",
                                                    plan.targetAzimuthDeg,
                                                    plan.targetTopElevationDeg,
                                                    PlannerFormatting.formatDateTime(plan.createdAtMillis, timeFormat),
                                                ),
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                            if (plan.notes.isNotBlank()) {
                                                Text(
                                                    text = plan.notes,
                                                    style = MaterialTheme.typography.bodySmall,
                                                    maxLines = 2,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                            }
                                        }
                                        TextButton(
                                            onClick = { onLoadPlan(plan) },
                                            modifier = Modifier
                                                .minimumInteractiveComponentSize()
                                                .testTag("planner_load_plan_${plan.id}"),
                                        ) {
                                            Text(stringResource(R.string.planner_plans_load))
                                        }
                                        IconButton(
                                            onClick = { onDeletePlan(plan.id) },
                                            modifier = Modifier
                                                .minimumInteractiveComponentSize()
                                                .testTag("planner_delete_plan_${plan.id}"),
                                        ) {
                                            Icon(
                                                imageVector = Icons.Outlined.Delete,
                                                contentDescription = stringResource(R.string.planner_plans_delete_cd),
                                                tint = MaterialTheme.colorScheme.error,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
        }
    }
}
