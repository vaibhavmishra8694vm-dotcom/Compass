package com.compass.app.ui.metal

import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.compass.app.R
import com.compass.app.ui.theme.semanticErrorColors
import com.compass.app.ui.theme.semanticGoodColors
import com.compass.app.ui.theme.semanticWarningColors
import com.compass.app.utils.MetalGraphPoint
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max

/**
 * Live scrolling Canvas line graph showing magnetic delta over the selected time window
 * (10 / 15 / 30 s) with auto-scaling vertical ceiling and optional X/Y/Z axis overlays.
 */
@Composable
fun MetalDeltaLiveGraph(
    points: List<MetalGraphPoint>,
    windowSeconds: Int,
    fullScaleDeltaUt: Float,
    thresholdUt: Float,
    showAxesOverlay: Boolean,
    isDarkTheme: Boolean,
    modifier: Modifier = Modifier,
) {
    val primaryLineColor = MaterialTheme.colorScheme.primary
    val gridColor = MaterialTheme.colorScheme.outlineVariant
    val (_, xAxisColor) = semanticErrorColors(isDarkTheme)
    val (_, yAxisColor) = semanticGoodColors(isDarkTheme)
    val (_, zAxisColor) = semanticWarningColors(isDarkTheme)
    val thresholdLineColor = zAxisColor
    val graphDescription = stringResource(R.string.metal_detector_graph_description)
    val thresholdLabel = stringResource(R.string.metal_detector_graph_threshold_label, thresholdUt)

    // Reusable drawing objects to avoid per-frame allocations inside Canvas
    val linePath = remember { Path() }
    val fillPath = remember { Path() }
    val axisPath = remember { Path() }
    val thresholdDashEffect = remember { PathEffect.dashPathEffect(floatArrayOf(12f, 8f), 0f) }

    val maxVisibleDelta = remember(points, fullScaleDeltaUt, thresholdUt, showAxesOverlay) {
        var maxVal = max(fullScaleDeltaUt, thresholdUt * 2f)
        for (p in points) {
            if (p.deltaUt > maxVal) maxVal = p.deltaUt
            if (showAxesOverlay) {
                maxVal = max(maxVal, max(abs(p.deltaXUt), max(abs(p.deltaYUt), abs(p.deltaZUt))))
            }
        }
        (maxVal * 1.15f).coerceAtLeast(fullScaleDeltaUt)
    }

    Column(modifier = modifier.fillMaxWidth()) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(160.dp),
        ) {
            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .semantics { contentDescription = graphDescription }
                    .testTag("metal_delta_live_graph"),
            ) {
                val width = size.width
                val height = size.height
                if (width <= 0f || height <= 0f) return@Canvas

                val topPad = 8.dp.toPx()
                val bottomPad = 8.dp.toPx()
                val plotHeight = (height - topPad - bottomPad).coerceAtLeast(1f)

                fun yForDelta(valueUt: Float): Float {
                    val norm = (valueUt / maxVisibleDelta).coerceIn(0f, 1f)
                    return topPad + plotHeight * (1f - norm)
                }

                for (step in 0..2) {
                    val y = topPad + plotHeight * (step / 2f)
                    drawLine(
                        color = gridColor.copy(alpha = 0.65f),
                        start = Offset(0f, y),
                        end = Offset(width, y),
                        strokeWidth = 1.dp.toPx(),
                    )
                }

                val thresholdY = yForDelta(thresholdUt)
                drawLine(
                    color = thresholdLineColor.copy(alpha = 0.9f),
                    start = Offset(0f, thresholdY),
                    end = Offset(width, thresholdY),
                    strokeWidth = 1.6.dp.toPx(),
                    pathEffect = thresholdDashEffect,
                )

                if (points.size < 2) return@Canvas

                val windowMs = (windowSeconds.coerceIn(10, 30) * 1_000L).toFloat()
                val latestTs = points.last().timestampMillis

                fun xFor(ts: Long): Float {
                    val ageMs = (latestTs - ts).coerceAtLeast(0L).toFloat()
                    val fraction = (1f - ageMs / windowMs).coerceIn(0f, 1f)
                    return fraction * width
                }

                if (showAxesOverlay) {
                    drawAxisPath(axisPath, points, ::xFor, { yForDelta(abs(it.deltaXUt)) }, xAxisColor.copy(alpha = 0.7f))
                    drawAxisPath(axisPath, points, ::xFor, { yForDelta(abs(it.deltaYUt)) }, yAxisColor.copy(alpha = 0.7f))
                    drawAxisPath(axisPath, points, ::xFor, { yForDelta(abs(it.deltaZUt)) }, zAxisColor.copy(alpha = 0.7f))
                }

                linePath.reset()
                fillPath.reset()
                var firstX = 0f
                var lastX = width

                points.forEachIndexed { index, pt ->
                    val px = xFor(pt.timestampMillis)
                    val py = yForDelta(pt.deltaUt)
                    if (index == 0) {
                        firstX = px
                        linePath.moveTo(px, py)
                        fillPath.moveTo(px, topPad + plotHeight)
                        fillPath.lineTo(px, py)
                    } else {
                        linePath.lineTo(px, py)
                        fillPath.lineTo(px, py)
                    }
                    lastX = px
                }
                fillPath.lineTo(lastX, topPad + plotHeight)
                fillPath.lineTo(firstX, topPad + plotHeight)
                fillPath.close()

                drawPath(
                    path = fillPath,
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            primaryLineColor.copy(alpha = if (isDarkTheme) 0.28f else 0.20f),
                            Color.Transparent,
                        ),
                        startY = topPad,
                        endY = topPad + plotHeight,
                    ),
                )
                drawPath(
                    path = linePath,
                    color = primaryLineColor,
                    style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
                )

                val lastPt = points.last()
                drawCircle(
                    color = primaryLineColor,
                    radius = 4.dp.toPx(),
                    center = Offset(xFor(lastPt.timestampMillis), yForDelta(lastPt.deltaUt)),
                )
            }

            Text(
                text = String.format(Locale.US, "%.0f µT", maxVisibleDelta),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(start = 4.dp, top = 2.dp),
            )
            Surface(
                shape = CircleShape,
                color = thresholdLineColor.copy(alpha = if (isDarkTheme) 0.22f else 0.14f),
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(end = 4.dp, top = 2.dp)
                    .testTag("metal_graph_threshold_badge"),
            ) {
                Text(
                    text = thresholdLabel,
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = thresholdLineColor,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                )
            }
            Text(
                text = "0 µT",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(start = 4.dp, bottom = 2.dp),
            )
        }

        Spacer(modifier = Modifier.height(6.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "-${windowSeconds}s",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (showAxesOverlay) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    AxisLegendDot(label = "X", color = xAxisColor)
                    AxisLegendDot(label = "Y", color = yAxisColor)
                    AxisLegendDot(label = "Z", color = zAxisColor)
                }
            }
            Text(
                text = stringResource(R.string.metal_detector_graph_now_label),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

private fun DrawScope.drawAxisPath(
    reusablePath: Path,
    points: List<MetalGraphPoint>,
    xFor: (Long) -> Float,
    yFor: (MetalGraphPoint) -> Float,
    color: Color,
) {
    reusablePath.reset()
    points.forEachIndexed { index, pt ->
        val px = xFor(pt.timestampMillis)
        val py = yFor(pt)
        if (index == 0) reusablePath.moveTo(px, py) else reusablePath.lineTo(px, py)
    }
    drawPath(
        path = reusablePath,
        color = color,
        style = Stroke(width = 1.4.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
    )
}

@Composable
private fun AxisLegendDot(
    label: String,
    color: Color,
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Canvas(modifier = Modifier.size(7.dp)) {
            drawCircle(color = color)
        }
        Spacer(modifier = Modifier.width(3.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
