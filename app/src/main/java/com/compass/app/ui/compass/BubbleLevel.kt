package com.compass.app.ui.compass

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ExploreOff
import androidx.compose.material.icons.outlined.RestartAlt
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.compass.app.R
import com.compass.app.sensors.LevelMath
import com.compass.app.sensors.LevelSensorStatus
import com.compass.app.sensors.rememberLevelState
import com.compass.app.ui.theme.semanticGoodColors
import java.util.Locale
import kotlin.math.hypot

/**
 * Lifecycle-aware Bubble Level tab content. Registers gravity/accelerometer sensors only
 * while composed and visible, saving battery when the user is on the Compass tab.
 */
@Composable
fun BubbleLevelSection(
    isDarkTheme: Boolean,
    dialSize: Dp,
    modifier: Modifier = Modifier,
    pitchOffsetDeg: Float = 0f,
    rollOffsetDeg: Float = 0f,
    isCalibrated: Boolean = false,
    onSaveCalibration: (pitchOffsetDeg: Float, rollOffsetDeg: Float) -> Unit = { _, _ -> },
    onClearCalibration: () -> Unit = {},
) {
    val levelStatus = rememberLevelState().value
    var showCalibrationDialog by remember { mutableStateOf(false) }

    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        when (levelStatus) {
            is LevelSensorStatus.Active -> {
                val (calPitch, calRoll) = if (isCalibrated) {
                    LevelMath.applyCalibration(
                        rawPitchDeg = levelStatus.pitchDegrees,
                        rawRollDeg = levelStatus.rollDegrees,
                        pitchOffsetDeg = pitchOffsetDeg,
                        rollOffsetDeg = rollOffsetDeg,
                    )
                } else {
                    levelStatus.pitchDegrees to levelStatus.rollDegrees
                }
                val isLevel = LevelMath.isLevel(
                    pitchDegrees = calPitch,
                    rollDegrees = calRoll,
                )

                BubbleLevelDial(
                    pitchDegrees = calPitch,
                    rollDegrees = calRoll,
                    isLevel = isLevel,
                    isDarkTheme = isDarkTheme,
                    modifier = Modifier
                        .size(dialSize)
                        .testTag("bubble_level_dial"),
                )

                Spacer(modifier = Modifier.height(20.dp))

                LevelStatusReadoutCard(
                    pitchDegrees = calPitch,
                    rollDegrees = calRoll,
                    isLevel = isLevel,
                    isDarkTheme = isDarkTheme,
                    isCalibrated = isCalibrated,
                    pitchOffsetDeg = pitchOffsetDeg,
                    rollOffsetDeg = rollOffsetDeg,
                    onCalibrateClick = { showCalibrationDialog = true },
                    onResetCalibrationClick = onClearCalibration,
                )

                if (showCalibrationDialog) {
                    BubbleLevelCalibrationDialog(
                        rawPitchDeg = levelStatus.pitchDegrees,
                        rawRollDeg = levelStatus.rollDegrees,
                        onSaveCalibration = onSaveCalibration,
                        onDismiss = { showCalibrationDialog = false },
                    )
                }
            }

            LevelSensorStatus.WaitingForSensor -> {
                Box(
                    modifier = Modifier
                        .size(dialSize)
                        .testTag("level_waiting_state"),
                    contentAlignment = Alignment.Center,
                ) {
                    BubbleLevelDial(
                        pitchDegrees = 0f,
                        rollDegrees = 0f,
                        isLevel = false,
                        isDarkTheme = isDarkTheme,
                        isActive = false,
                        modifier = Modifier.fillMaxSize(),
                    )
                    CircularProgressIndicator(
                        modifier = Modifier.size(34.dp),
                        color = MaterialTheme.colorScheme.primary,
                        strokeWidth = 3.dp,
                    )
                }
                Spacer(modifier = Modifier.height(16.dp))
                Text(
                    text = stringResource(R.string.level_waiting_message),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            LevelSensorStatus.NoSensor -> {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 380.dp)
                        .padding(vertical = 16.dp)
                        .testTag("level_no_sensor_state"),
                    shape = RoundedCornerShape(24.dp),
                    color = MaterialTheme.colorScheme.surface,
                    shadowElevation = if (isDarkTheme) 0.dp else 2.dp,
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 24.dp, vertical = 28.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(56.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.surfaceVariant),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.ExploreOff,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(28.dp),
                            )
                        }
                        Spacer(modifier = Modifier.height(16.dp))
                        Text(
                            text = stringResource(R.string.level_no_sensor_title),
                            style = MaterialTheme.typography.headlineSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            textAlign = TextAlign.Center,
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = stringResource(R.string.level_no_sensor_subtitle),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                        )
                    }
                }
            }
        }
    }
}

/**
 * Circular spirit/bubble level drawn in Compose Canvas with crosshairs, target rings,
 * and a smoothly animated bubble that turns green within ±1° pitch & roll.
 */
@Composable
fun BubbleLevelDial(
    pitchDegrees: Float,
    rollDegrees: Float,
    isLevel: Boolean,
    isDarkTheme: Boolean,
    modifier: Modifier = Modifier,
    isActive: Boolean = true,
) {
    val animatedPitch by animateFloatAsState(
        targetValue = pitchDegrees,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessMediumLow,
        ),
        label = "bubble_pitch",
    )
    val animatedRoll by animateFloatAsState(
        targetValue = rollDegrees,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessMediumLow,
        ),
        label = "bubble_roll",
    )

    val (_, goodColor) = semanticGoodColors(isDarkTheme)
    val primaryColor = MaterialTheme.colorScheme.primary
    val surfaceColor = MaterialTheme.colorScheme.surface
    val surfaceVariantColor = MaterialTheme.colorScheme.surfaceVariant
    val outlineColor = MaterialTheme.colorScheme.outline
    val outlineVariantColor = MaterialTheme.colorScheme.outlineVariant
    val onSurfaceVariantColor = MaterialTheme.colorScheme.onSurfaceVariant

    val bubbleColor = when {
        !isActive -> onSurfaceVariantColor.copy(alpha = 0.45f)
        isLevel -> goodColor
        else -> primaryColor
    }

    val dialDesc = stringResource(R.string.level_dial_description, pitchDegrees, rollDegrees)

    Box(
        modifier = modifier.semantics { contentDescription = dialDesc },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val center = Offset(size.width / 2f, size.height / 2f)
            val outerRadius = (size.minDimension / 2f) - 12.dp.toPx()
            if (outerRadius <= 0f) return@Canvas

            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(surfaceVariantColor.copy(alpha = 0.6f), surfaceColor),
                    center = center,
                    radius = outerRadius,
                ),
                radius = outerRadius,
                center = center,
            )

            drawCircle(
                color = if (isLevel && isActive) goodColor.copy(alpha = 0.7f) else outlineColor,
                radius = outerRadius,
                center = center,
                style = Stroke(width = 2.dp.toPx()),
            )
            drawCircle(
                color = outlineVariantColor,
                radius = outerRadius * 0.58f,
                center = center,
                style = Stroke(width = 1.dp.toPx()),
            )

            val bullseyeRadius = outerRadius * 0.22f
            drawCircle(
                color = if (isLevel && isActive) goodColor else outlineColor,
                radius = bullseyeRadius,
                center = center,
                style = Stroke(width = if (isLevel && isActive) 2.dp.toPx() else 1.25.dp.toPx()),
            )

            drawLine(
                color = outlineVariantColor,
                start = Offset(center.x - outerRadius + 8.dp.toPx(), center.y),
                end = Offset(center.x + outerRadius - 8.dp.toPx(), center.y),
                strokeWidth = 1.dp.toPx(),
                cap = StrokeCap.Round,
            )
            drawLine(
                color = outlineVariantColor,
                start = Offset(center.x, center.y - outerRadius + 8.dp.toPx()),
                end = Offset(center.x, center.y + outerRadius - 8.dp.toPx()),
                strokeWidth = 1.dp.toPx(),
                cap = StrokeCap.Round,
            )

            val bubbleRadius = outerRadius * 0.14f
            val maxTravel = outerRadius - bubbleRadius - 10.dp.toPx()
            val maxTiltRange = 45f
            // Spirit/air bubble floats toward the higher edge:
            // right edge up -> roll > 0 -> +X (right); top edge up -> pitch < 0 -> -Y (up).
            val rawDx = (animatedRoll / maxTiltRange) * maxTravel
            val rawDy = (animatedPitch / maxTiltRange) * maxTravel
            val distance = hypot(rawDx, rawDy)
            val clampedOffset = if (distance > maxTravel && distance > 0f) {
                val scale = maxTravel / distance
                Offset(rawDx * scale, rawDy * scale)
            } else {
                Offset(rawDx, rawDy)
            }
            val bubbleCenter = center + clampedOffset

            drawCircle(
                color = bubbleColor.copy(alpha = 0.22f),
                radius = bubbleRadius * 1.35f,
                center = bubbleCenter,
            )
            drawCircle(
                color = bubbleColor,
                radius = bubbleRadius,
                center = bubbleCenter,
            )
            drawCircle(
                color = Color.White.copy(alpha = 0.45f),
                radius = bubbleRadius * 0.28f,
                center = Offset(
                    bubbleCenter.x - bubbleRadius * 0.28f,
                    bubbleCenter.y - bubbleRadius * 0.28f,
                ),
            )
        }
    }
}

@Composable
private fun LevelStatusReadoutCard(
    pitchDegrees: Float,
    rollDegrees: Float,
    isLevel: Boolean,
    isDarkTheme: Boolean,
    isCalibrated: Boolean,
    pitchOffsetDeg: Float,
    rollOffsetDeg: Float,
    onCalibrateClick: () -> Unit,
    onResetCalibrationClick: () -> Unit,
) {
    val (goodBg, goodFg) = semanticGoodColors(isDarkTheme)

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("level_status_card"),
        shape = RoundedCornerShape(22.dp),
        color = if (isLevel) goodBg.copy(alpha = 0.45f) else MaterialTheme.colorScheme.surface,
        shadowElevation = if (isDarkTheme || isLevel) 0.dp else 2.dp,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = stringResource(R.string.level_title),
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = if (isCalibrated) {
                            stringResource(R.string.level_accuracy_calibrated)
                        } else {
                            stringResource(R.string.level_accuracy_uncalibrated)
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.testTag("level_accuracy_text"),
                    )
                }

                Surface(
                    shape = CircleShape,
                    color = if (isLevel) goodBg else MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier.testTag("level_badge"),
                ) {
                    Text(
                        text = if (isLevel) {
                            stringResource(R.string.level_status_level)
                        } else {
                            stringResource(R.string.level_status_tilted)
                        },
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = if (isLevel) goodFg else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
            ) {
                TiltMetric(
                    label = stringResource(R.string.pitch_label),
                    degrees = pitchDegrees,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("level_pitch_text"),
                )
                TiltMetric(
                    label = stringResource(R.string.roll_label),
                    degrees = rollDegrees,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("level_roll_text"),
                )
            }

            if (isCalibrated) {
                Text(
                    text = stringResource(
                        R.string.level_calibration_offset_summary_format,
                        pitchOffsetDeg,
                        rollOffsetDeg,
                    ),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.testTag("level_offset_summary_text"),
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                OutlinedButton(
                    onClick = onCalibrateClick,
                    shape = CircleShape,
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize()
                        .testTag("level_calibrate_button"),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Tune,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(modifier = Modifier.size(6.dp))
                    Text(text = stringResource(R.string.level_calibrate_button))
                }
                if (isCalibrated) {
                    TextButton(
                        onClick = onResetCalibrationClick,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("level_reset_calibration_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.RestartAlt,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(modifier = Modifier.size(4.dp))
                        Text(text = stringResource(R.string.level_calibration_reset_button))
                    }
                }
            }
        }
    }
}

@Composable
private fun TiltMetric(
    label: String,
    degrees: Float,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = String.format(Locale.US, "%+.1f°", degrees),
            style = MaterialTheme.typography.headlineSmall.copy(
                fontFamily = MaterialTheme.typography.labelMedium.fontFamily,
                fontWeight = FontWeight.SemiBold,
            ),
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}
