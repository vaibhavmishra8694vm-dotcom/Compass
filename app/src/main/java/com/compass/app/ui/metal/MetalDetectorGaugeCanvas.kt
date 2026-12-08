package com.compass.app.ui.metal

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.compass.app.R
import com.compass.app.ui.theme.semanticErrorColors
import com.compass.app.ui.theme.semanticGoodColors
import com.compass.app.ui.theme.semanticWarningColors
import java.util.Locale
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

private const val GAUGE_START_ANGLE = 140f
private const val GAUGE_TOTAL_SWEEP = 260f

/**
 * Large circular 260° arc signal gauge displaying signal level 0..100 with green (low),
 * yellow/amber (medium), and red (strong) semantic color zones.
 */
@Composable
fun MetalSignalCircularGauge(
    signalLevel: Int,
    smoothedDeltaUt: Float,
    isDarkTheme: Boolean,
    modifier: Modifier = Modifier,
) {
    val clampedLevel = signalLevel.coerceIn(0, 100)
    val animatedLevel by animateFloatAsState(
        targetValue = clampedLevel.toFloat(),
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessMedium,
        ),
        label = "metal_signal_level",
    )

    val (_, lowZoneColor) = semanticGoodColors(isDarkTheme)
    val (_, mediumZoneColor) = semanticWarningColors(isDarkTheme)
    val (_, strongZoneColor) = semanticErrorColors(isDarkTheme)

    val activeColorTarget = when {
        clampedLevel == 0 -> MaterialTheme.colorScheme.outline
        clampedLevel <= 33 -> lowZoneColor
        clampedLevel <= 66 -> mediumZoneColor
        else -> strongZoneColor
    }
    val activeColor by animateColorAsState(
        targetValue = activeColorTarget,
        animationSpec = tween(durationMillis = 180),
        label = "metal_gauge_color",
    )

    val levelLabel = when {
        clampedLevel == 0 -> stringResource(R.string.metal_detector_level_quiet)
        clampedLevel <= 33 -> stringResource(R.string.metal_detector_level_low)
        clampedLevel <= 66 -> stringResource(R.string.metal_detector_level_medium)
        else -> stringResource(R.string.metal_detector_level_high)
    }
    val signalTitle = stringResource(R.string.metal_detector_signal_label)
    val trackBaseColor = MaterialTheme.colorScheme.surfaceVariant
    val tickColor = MaterialTheme.colorScheme.outlineVariant

    Box(
        modifier = modifier
            .size(228.dp)
            .semantics { contentDescription = "$signalTitle $clampedLevel, $levelLabel" }
            .testTag("metal_signal_gauge"),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val strokeWidth = 18.dp.toPx()
            val inset = strokeWidth / 2f + 10.dp.toPx()
            val arcSize = Size(size.width - inset * 2f, size.height - inset * 2f)
            val topLeft = Offset(inset, inset)

            drawArc(
                color = trackBaseColor,
                startAngle = GAUGE_START_ANGLE,
                sweepAngle = GAUGE_TOTAL_SWEEP,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = strokeWidth, cap = StrokeCap.Round),
            )

            val zoneAlpha = if (isDarkTheme) 0.28f else 0.24f
            val zoneStroke = Stroke(width = 4.dp.toPx(), cap = StrokeCap.Butt)
            val rimInset = inset - strokeWidth * 0.55f
            val rimSize = Size(size.width - rimInset * 2f, size.height - rimInset * 2f)
            val rimTopLeft = Offset(rimInset, rimInset)
            drawArc(
                color = lowZoneColor.copy(alpha = zoneAlpha),
                startAngle = GAUGE_START_ANGLE,
                sweepAngle = GAUGE_TOTAL_SWEEP * 0.33f - 1.5f,
                useCenter = false,
                topLeft = rimTopLeft,
                size = rimSize,
                style = zoneStroke,
            )
            drawArc(
                color = mediumZoneColor.copy(alpha = zoneAlpha),
                startAngle = GAUGE_START_ANGLE + GAUGE_TOTAL_SWEEP * 0.33f + 1.5f,
                sweepAngle = GAUGE_TOTAL_SWEEP * 0.33f - 3f,
                useCenter = false,
                topLeft = rimTopLeft,
                size = rimSize,
                style = zoneStroke,
            )
            drawArc(
                color = strongZoneColor.copy(alpha = zoneAlpha),
                startAngle = GAUGE_START_ANGLE + GAUGE_TOTAL_SWEEP * 0.66f + 1.5f,
                sweepAngle = GAUGE_TOTAL_SWEEP * 0.34f - 1.5f,
                useCenter = false,
                topLeft = rimTopLeft,
                size = rimSize,
                style = zoneStroke,
            )

            val center = Offset(size.width / 2f, size.height / 2f)
            val innerTickOuterR = (arcSize.width / 2f) - strokeWidth * 0.85f
            for (step in 0..10) {
                val angleDeg = GAUGE_START_ANGLE + (step / 10f) * GAUGE_TOTAL_SWEEP
                val rad = angleDeg * (PI / 180.0)
                val isMajor = step % 5 == 0
                val tickLen = if (isMajor) 9.dp.toPx() else 5.dp.toPx()
                val p1 = Offset(
                    x = center.x + (innerTickOuterR * cos(rad)).toFloat(),
                    y = center.y + (innerTickOuterR * sin(rad)).toFloat(),
                )
                val p2 = Offset(
                    x = center.x + ((innerTickOuterR - tickLen) * cos(rad)).toFloat(),
                    y = center.y + ((innerTickOuterR - tickLen) * sin(rad)).toFloat(),
                )
                drawLine(
                    color = tickColor,
                    start = p1,
                    end = p2,
                    strokeWidth = if (isMajor) 2.dp.toPx() else 1.2.dp.toPx(),
                    cap = StrokeCap.Round,
                )
            }

            val activeSweep = (animatedLevel / 100f).coerceIn(0f, 1f) * GAUGE_TOTAL_SWEEP
            if (activeSweep > 0.5f) {
                drawArc(
                    color = activeColor,
                    startAngle = GAUGE_START_ANGLE,
                    sweepAngle = activeSweep,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = strokeWidth, cap = StrokeCap.Round),
                )

                val tipAngleRad = (GAUGE_START_ANGLE + activeSweep) * (PI / 180.0)
                val arcRadius = arcSize.width / 2f
                val tipCenter = Offset(
                    x = center.x + (arcRadius * cos(tipAngleRad)).toFloat(),
                    y = center.y + (arcRadius * sin(tipAngleRad)).toFloat(),
                )
                drawCircle(color = activeColor.copy(alpha = 0.28f), radius = 13.dp.toPx(), center = tipCenter)
                drawCircle(color = Color.White, radius = 4.dp.toPx(), center = tipCenter)
            }
        }

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier.padding(top = 12.dp),
        ) {
            Text(
                text = clampedLevel.toString(),
                style = MaterialTheme.typography.displayLarge.copy(
                    fontSize = 54.sp,
                    fontWeight = FontWeight.Bold,
                    lineHeight = 56.sp,
                ),
                color = if (clampedLevel > 0) activeColor else MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.testTag("metal_signal_level_text"),
            )
            Spacer(modifier = Modifier.height(4.dp))
            Surface(
                shape = CircleShape,
                color = if (clampedLevel > 0) {
                    activeColor.copy(alpha = if (isDarkTheme) 0.22f else 0.14f)
                } else {
                    MaterialTheme.colorScheme.surfaceVariant
                },
            ) {
                Text(
                    text = levelLabel,
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = if (clampedLevel > 0) activeColor else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                )
            }
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = String.format(Locale.US, "+%.1f µT", smoothedDeltaUt),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
