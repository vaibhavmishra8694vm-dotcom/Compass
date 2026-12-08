package com.compass.app.ui.vibration

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.compass.app.R
import com.compass.app.ui.theme.semanticErrorColors
import com.compass.app.ui.theme.semanticWarningColors
import com.compass.app.utils.VibrationGraphPoint
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max

/**
 * 60 FPS live 3-axis scrolling seismogram plotting high-pass/band-pass filtered X, Y, Z
 * acceleration waveforms plus vector magnitude and clear dashed `±T` adaptive trigger
 * threshold lines.
 */
@Composable
fun SeismogramLiveGraph(
    points: List<VibrationGraphPoint>,
    windowSeconds: Int,
    thresholdMps2: Float,
    isTriggered: Boolean,
    isDarkTheme: Boolean,
    modifier: Modifier = Modifier,
) {
    val gridColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
    val zeroLineColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.65f)
    val magColor = if (isTriggered) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
    val axisXColor = if (isDarkTheme) Color(0xFF4DD0E1) else Color(0xFF00838F)
    val axisYColor = if (isDarkTheme) Color(0xFFFFB74D) else Color(0xFFEF6C00)
    val axisZColor = if (isDarkTheme) Color(0xFFCE93D8) else Color(0xFF6A1B9A)
    val (_, warnColor) = semanticWarningColors(isDarkTheme)
    val (_, errorColor) = semanticErrorColors(isDarkTheme)
    val thresholdColor = if (isTriggered) errorColor else warnColor
    val description = stringResource(R.string.vibration_seismogram_description)

    // Reusable paths & dash effect to avoid per-frame allocations inside Canvas
    val pathX = remember { Path() }
    val pathY = remember { Path() }
    val pathZ = remember { Path() }
    val pathMag = remember { Path() }
    val dashEffect = remember { PathEffect.dashPathEffect(floatArrayOf(12f, 8f), 0f) }

    val yLimit = remember(points, thresholdMps2) {
        val maxAbsObserved = points.fold(0f) { acc, pt ->
            max(acc, max(pt.magnitudeMps2, max(abs(pt.ax), max(abs(pt.ay), abs(pt.az)))))
        }
        max(max(thresholdMps2 * 1.45f, maxAbsObserved * 1.15f), 0.35f)
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .semantics { contentDescription = description }
            .testTag("vibration_seismogram_graph"),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TraceLegendDot(label = "X", color = axisXColor)
                TraceLegendDot(label = "Y", color = axisYColor)
                TraceLegendDot(label = "Z", color = axisZColor)
                TraceLegendDot(label = "|a|", color = magColor)
            }

            Surface(shape = CircleShape, color = thresholdColor.copy(alpha = 0.16f)) {
                Text(
                    text = stringResource(R.string.vibration_threshold_badge, thresholdMps2),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = thresholdColor,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                )
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(176.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = if (isDarkTheme) 0.45f else 0.55f)),
        ) {
            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 8.dp, vertical = 10.dp),
            ) {
                val width = size.width
                val height = size.height
                if (width <= 1f || height <= 1f) return@Canvas

                val midY = height * 0.5f
                val halfH = height * 0.46f

                fun valueToY(v: Float): Float = midY - (v / yLimit).coerceIn(-1f, 1f) * halfH

                drawLine(color = gridColor, start = Offset(0f, valueToY(yLimit * 0.5f)), end = Offset(width, valueToY(yLimit * 0.5f)), strokeWidth = 1.dp.toPx())
                drawLine(color = zeroLineColor, start = Offset(0f, midY), end = Offset(width, midY), strokeWidth = 1.25.dp.toPx())
                drawLine(color = gridColor, start = Offset(0f, valueToY(-yLimit * 0.5f)), end = Offset(width, valueToY(-yLimit * 0.5f)), strokeWidth = 1.dp.toPx())

                for (i in 1..3) {
                    val gx = width * (i / 4f)
                    drawLine(color = gridColor.copy(alpha = 0.35f), start = Offset(gx, 0f), end = Offset(gx, height), strokeWidth = 1.dp.toPx())
                }

                val posThreshY = valueToY(thresholdMps2)
                val negThreshY = valueToY(-thresholdMps2)
                drawLine(color = thresholdColor.copy(alpha = 0.9f), start = Offset(0f, posThreshY), end = Offset(width, posThreshY), strokeWidth = 1.5.dp.toPx(), pathEffect = dashEffect)
                drawLine(color = thresholdColor.copy(alpha = 0.55f), start = Offset(0f, negThreshY), end = Offset(width, negThreshY), strokeWidth = 1.25.dp.toPx(), pathEffect = dashEffect)

                if (points.size >= 2) {
                    val latestNs = points.last().timestampNs
                    val spanNs = (windowSeconds.coerceAtLeast(1) * 1_000_000_000L).toFloat()

                    pathX.reset()
                    pathY.reset()
                    pathZ.reset()
                    pathMag.reset()

                    points.forEachIndexed { idx, pt ->
                        val ageNs = (latestNs - pt.timestampNs).coerceAtLeast(0L).toFloat()
                        val x = width * (1f - (ageNs / spanNs).coerceIn(0f, 1f))
                        val yX = valueToY(pt.ax)
                        val yY = valueToY(pt.ay)
                        val yZ = valueToY(pt.az)
                        val yM = valueToY(pt.magnitudeMps2)
                        if (idx == 0) {
                            pathX.moveTo(x, yX)
                            pathY.moveTo(x, yY)
                            pathZ.moveTo(x, yZ)
                            pathMag.moveTo(x, yM)
                        } else {
                            pathX.lineTo(x, yX)
                            pathY.lineTo(x, yY)
                            pathZ.lineTo(x, yZ)
                            pathMag.lineTo(x, yM)
                        }
                    }

                    val axisStroke = Stroke(width = 1.4.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                    drawPath(path = pathX, color = axisXColor.copy(alpha = 0.85f), style = axisStroke)
                    drawPath(path = pathY, color = axisYColor.copy(alpha = 0.85f), style = axisStroke)
                    drawPath(path = pathZ, color = axisZColor.copy(alpha = 0.85f), style = axisStroke)
                    drawPath(
                        path = pathMag,
                        color = magColor,
                        style = Stroke(width = 2.1.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
                    )
                }
            }

            Text(
                text = String.format(Locale.US, "±%.2f m/s²", yLimit),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.align(Alignment.TopStart).padding(horizontal = 8.dp, vertical = 4.dp),
            )
            Text(
                text = "-${windowSeconds}s → 0s",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.align(Alignment.BottomEnd).padding(horizontal = 8.dp, vertical = 4.dp),
            )
        }
    }
}

@Composable
private fun TraceLegendDot(
    label: String,
    color: Color,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(color),
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
