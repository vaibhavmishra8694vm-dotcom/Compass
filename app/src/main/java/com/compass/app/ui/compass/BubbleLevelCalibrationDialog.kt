package com.compass.app.ui.compass

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import com.compass.app.R
import com.compass.app.sensors.LevelMath
import com.compass.app.ui.common.LocalSecureFlagPolicy

/**
 * Guided two-position (0° and 180° rotated) level calibration dialog.
 * Capturing the phone flat on any firm surface in two opposite orientations cancels the
 * surface's slope and isolates the accelerometer's fixed pitch/roll zero offset:
 * `bias = (pos1 + pos2) / 2`.
 */
@Composable
internal fun BubbleLevelCalibrationDialog(
    rawPitchDeg: Float,
    rawRollDeg: Float,
    onSaveCalibration: (pitchOffsetDeg: Float, rollOffsetDeg: Float) -> Unit,
    onDismiss: () -> Unit,
) {
    var step by remember { mutableIntStateOf(1) }
    var pos1Pitch by remember { mutableStateOf<Float?>(null) }
    var pos1Roll by remember { mutableStateOf<Float?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(securePolicy = LocalSecureFlagPolicy.current),
        title = {
            Text(
                text = stringResource(R.string.level_calibration_dialog_title),
                style = MaterialTheme.typography.titleLarge,
            )
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = if (step == 1) {
                        stringResource(R.string.level_calibration_step1_title)
                    } else {
                        stringResource(R.string.level_calibration_step2_title)
                    },
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.primary,
                )
                Text(
                    text = if (step == 1) {
                        stringResource(R.string.level_calibration_step1_body)
                    } else {
                        stringResource(R.string.level_calibration_step2_body)
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(
                            text = stringResource(
                                R.string.level_calibration_live_reading_format,
                                rawPitchDeg,
                                rawRollDeg,
                            ),
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.testTag("level_cal_live_reading"),
                        )
                        val p1 = pos1Pitch
                        val r1 = pos1Roll
                        if (p1 != null && r1 != null) {
                            Text(
                                text = stringResource(
                                    R.string.level_calibration_pos1_captured_format,
                                    p1,
                                    r1,
                                ),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.testTag("level_cal_pos1_summary"),
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (step == 1) {
                        pos1Pitch = rawPitchDeg
                        pos1Roll = rawRollDeg
                        step = 2
                    } else {
                        val p1 = pos1Pitch ?: rawPitchDeg
                        val r1 = pos1Roll ?: rawRollDeg
                        val (pitchBias, rollBias) = LevelMath.computeTwoPositionBias(
                            pitch1Deg = p1,
                            roll1Deg = r1,
                            pitch2Deg = rawPitchDeg,
                            roll2Deg = rawRollDeg,
                        )
                        onSaveCalibration(pitchBias, rollBias)
                        onDismiss()
                    }
                },
                modifier = Modifier.testTag(
                    if (step == 1) "level_cal_capture_pos1_button" else "level_cal_capture_pos2_button",
                ),
            ) {
                Text(
                    text = if (step == 1) {
                        stringResource(R.string.level_calibration_capture1_button)
                    } else {
                        stringResource(R.string.level_calibration_capture2_button)
                    },
                )
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("level_cal_cancel_button"),
            ) {
                Text(text = stringResource(R.string.level_calibration_cancel_button))
            }
        },
    )
}
