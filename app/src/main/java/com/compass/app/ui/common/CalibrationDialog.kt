package com.compass.app.ui.common

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.ModalBottomSheetProperties
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import com.compass.app.R
import com.compass.app.sensors.SensorAccuracy
import com.compass.app.ui.theme.semanticGoodColors
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

/**
 * Material 3 modal bottom sheet prompting the user to calibrate the magnetometer
 * with a looping Canvas figure-8 animation.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CalibrationBottomSheet(
    accuracy: SensorAccuracy,
    isDarkTheme: Boolean,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val (goodBg, goodFg) = semanticGoodColors(isDarkTheme)
    val isCalibrated = accuracy == SensorAccuracy.HIGH || accuracy == SensorAccuracy.MEDIUM

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        properties = ModalBottomSheetProperties(securePolicy = LocalSecureFlagPolicy.current),
        containerColor = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        modifier = Modifier.testTag("calibration_dialog"),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = 24.dp)
                .padding(bottom = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.calibration_dialog_title),
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 8.dp),
                )

                Surface(
                    shape = RoundedCornerShape(50),
                    color = if (isCalibrated) goodBg else MaterialTheme.colorScheme.surfaceVariant,
                ) {
                    Text(
                        text = when (accuracy) {
                            SensorAccuracy.HIGH -> stringResource(R.string.accuracy_high)
                            SensorAccuracy.MEDIUM -> stringResource(R.string.accuracy_medium)
                            SensorAccuracy.LOW -> stringResource(R.string.accuracy_low)
                            SensorAccuracy.UNRELIABLE -> stringResource(R.string.accuracy_unreliable)
                        },
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = if (isCalibrated) goodFg else MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                    )
                }
            }

            Spacer(modifier = Modifier.height(20.dp))

            FigureEightCalibrationAnimation(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(170.dp)
                    .testTag("calibration_figure8_canvas"),
            )

            Spacer(modifier = Modifier.height(16.dp))

            Text(
                text = stringResource(R.string.calibration_dialog_instruction),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
            )

            Spacer(modifier = Modifier.height(20.dp))

            Button(
                onClick = onDismiss,
                modifier = Modifier
                    .fillMaxWidth()
                    .minimumInteractiveComponentSize()
                    .testTag("calibration_dismiss_button"),
                shape = CircleShape,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                ),
            ) {
                Text(
                    text = if (isCalibrated) {
                        stringResource(R.string.calibration_done_button)
                    } else {
                        stringResource(R.string.calibration_dismiss_button)
                    },
                )
            }
        }
    }
}

/**
 * Draws a dashed figure-8 (Lissajous 1:2) guide track and animates a small stylized phone
 * tilting smoothly along the figure-8 path.
 */
@Composable
private fun FigureEightCalibrationAnimation(
    modifier: Modifier = Modifier,
) {
    val transition = rememberInfiniteTransition(label = "figure_8_calibration")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = (2.0 * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2800, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "figure_8_phase",
    )

    val trackColor = MaterialTheme.colorScheme.outline
    val accentColor = MaterialTheme.colorScheme.primary
    val phoneSurface = MaterialTheme.colorScheme.surfaceVariant
    val phoneScreen = MaterialTheme.colorScheme.onSurface
    val animationDescription = stringResource(R.string.calibration_animation_description)
    val reusablePath = remember { Path() }
    val reusableDashEffect = remember { PathEffect.dashPathEffect(floatArrayOf(10f, 10f), 0f) }

    Canvas(
        modifier = modifier.semantics {
            contentDescription = animationDescription
        },
    ) {
        val centerX = size.width / 2f
        val centerY = size.height / 2f
        val ampX = (size.width * 0.36f).coerceAtMost(130.dp.toPx())
        val ampY = (size.height * 0.34f).coerceAtMost(56.dp.toPx())

        reusablePath.reset()
        val steps = 96
        for (i in 0..steps) {
            val t = (i.toFloat() / steps) * (2f * PI.toFloat())
            val px = centerX + ampX * sin(t)
            val py = centerY + ampY * sin(2f * t)
            if (i == 0) reusablePath.moveTo(px, py) else reusablePath.lineTo(px, py)
        }
        reusablePath.close()

        drawPath(
            path = reusablePath,
            color = trackColor,
            style = Stroke(
                width = 2.dp.toPx(),
                cap = StrokeCap.Round,
                pathEffect = reusableDashEffect,
            ),
        )

        val posX = centerX + ampX * sin(phase)
        val posY = centerY + ampY * sin(2f * phase)
        val dx = ampX * cos(phase)
        val dy = 2f * ampY * cos(2f * phase)
        val tangentDeg = Math.toDegrees(atan2(dy.toDouble(), dx.toDouble())).toFloat()

        drawCircle(
            color = accentColor.copy(alpha = 0.2f),
            radius = 24.dp.toPx(),
            center = Offset(posX, posY),
        )

        val phoneW = 22.dp.toPx()
        val phoneH = 36.dp.toPx()
        rotate(degrees = tangentDeg * 0.25f, pivot = Offset(posX, posY)) {
            drawRoundRect(
                color = phoneSurface,
                topLeft = Offset(posX - phoneW / 2f, posY - phoneH / 2f),
                size = Size(phoneW, phoneH),
                cornerRadius = CornerRadius(5.dp.toPx(), 5.dp.toPx()),
            )
            drawRoundRect(
                color = accentColor,
                topLeft = Offset(posX - phoneW / 2f, posY - phoneH / 2f),
                size = Size(phoneW, phoneH),
                cornerRadius = CornerRadius(5.dp.toPx(), 5.dp.toPx()),
                style = Stroke(width = 2.dp.toPx()),
            )
            drawCircle(
                color = phoneScreen,
                radius = 2.5.dp.toPx(),
                center = Offset(posX, posY),
            )
        }
    }
}

@Composable
internal fun DestructiveConfirmationDialog(
    title: String,
    message: String,
    confirmLabel: String,
    confirmTag: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(securePolicy = LocalSecureFlagPolicy.current),
        title = { Text(text = title) },
        text = { Text(text = message) },
        confirmButton = {
            Button(
                onClick = onConfirm,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.error,
                    contentColor = MaterialTheme.colorScheme.onError,
                ),
                shape = CircleShape,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag(confirmTag),
            ) {
                Text(text = confirmLabel)
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.minimumInteractiveComponentSize(),
            ) {
                Text(text = stringResource(R.string.dialog_cancel))
            }
        },
    )
}
