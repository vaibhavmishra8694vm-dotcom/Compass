package com.example.ui.components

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
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
import com.example.R
import com.example.sensors.LevelMath
import com.example.sensors.LevelSensorStatus
import com.example.sensors.rememberLevelState
import com.example.ui.theme.semanticGoodColors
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
) {
    val levelStatus = rememberLevelState().value

    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        when (levelStatus) {
            is LevelSensorStatus.Active -> {
                val isLevel = LevelMath.isLevel(
                    pitchDegrees = levelStatus.pitchDegrees,
                    rollDegrees = levelStatus.rollDegrees,
                )

                BubbleLevelDial(
                    pitchDegrees = levelStatus.pitchDegrees,
                    rollDegrees = levelStatus.rollDegrees,
                    isLevel = isLevel,
                    isDarkTheme = isDarkTheme,
                    modifier = Modifier
                        .size(dialSize)
                        .testTag("bubble_level_dial"),
                )

                Spacer(modifier = Modifier.height(20.dp))

                LevelStatusReadoutCard(
                    pitchDegrees = levelStatus.pitchDegrees,
                    rollDegrees = levelStatus.rollDegrees,
                    isLevel = isLevel,
                    isDarkTheme = isDarkTheme,
                )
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

            // Circular level plate
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(surfaceVariantColor.copy(alpha = 0.6f), surfaceColor),
                    center = center,
                    radius = outerRadius,
                ),
                radius = outerRadius,
                center = center,
            )

            // Outer bezel & concentric reference rings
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

            // Center bullseye target ring
            val bullseyeRadius = outerRadius * 0.22f
            drawCircle(
                color = if (isLevel && isActive) goodColor else outlineColor,
                radius = bullseyeRadius,
                center = center,
                style = Stroke(width = if (isLevel && isActive) 2.dp.toPx() else 1.25.dp.toPx()),
            )

            // Crosshairs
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

            // Map tilt (-45°..+45°) into circular bubble travel inside the bowl.
            // Like a physical spirit level, the bubble floats toward the higher edge:
            // roll > 0 (right tilted down) -> bubble shifts left (-X);
            // pitch > 0 (top tilted up) -> bubble shifts up (-Y).
            val bubbleRadius = outerRadius * 0.14f
            val maxTravel = outerRadius - bubbleRadius - 10.dp.toPx()
            val maxTiltRange = 45f
            val rawDx = (-animatedRoll / maxTiltRange) * maxTravel
            val rawDy = (-animatedPitch / maxTiltRange) * maxTravel
            val distance = hypot(rawDx, rawDy)
            val clampedOffset = if (distance > maxTravel && distance > 0f) {
                val scale = maxTravel / distance
                Offset(rawDx * scale, rawDy * scale)
            } else {
                Offset(rawDx, rawDy)
            }
            val bubbleCenter = center + clampedOffset

            // Translucent halo + solid spirit bubble + specular highlight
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
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = stringResource(R.string.level_title),
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface,
                )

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
