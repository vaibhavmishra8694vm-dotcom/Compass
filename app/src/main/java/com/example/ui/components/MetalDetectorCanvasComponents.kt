package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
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
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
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
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.ui.theme.semanticErrorColors
import com.example.ui.theme.semanticGoodColors
import com.example.ui.theme.semanticWarningColors
import com.example.utils.MetalGraphPoint
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin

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
            val startAngle = 140f
            val totalSweep = 260f

            // Subtle background track
            drawArc(
                color = trackBaseColor,
                startAngle = startAngle,
                sweepAngle = totalSweep,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = strokeWidth, cap = StrokeCap.Round),
            )

            // Faint segmented color-zone guide rim (green 0-33, yellow 34-66, red 67-100)
            val zoneAlpha = if (isDarkTheme) 0.28f else 0.24f
            val zoneStroke = Stroke(width = 4.dp.toPx(), cap = StrokeCap.Butt)
            val rimInset = inset - strokeWidth * 0.55f
            val rimSize = Size(size.width - rimInset * 2f, size.height - rimInset * 2f)
            val rimTopLeft = Offset(rimInset, rimInset)
            drawArc(
                color = lowZoneColor.copy(alpha = zoneAlpha),
                startAngle = startAngle,
                sweepAngle = totalSweep * 0.33f - 1.5f,
                useCenter = false,
                topLeft = rimTopLeft,
                size = rimSize,
                style = zoneStroke,
            )
            drawArc(
                color = mediumZoneColor.copy(alpha = zoneAlpha),
                startAngle = startAngle + totalSweep * 0.33f + 1.5f,
                sweepAngle = totalSweep * 0.33f - 3f,
                useCenter = false,
                topLeft = rimTopLeft,
                size = rimSize,
                style = zoneStroke,
            )
            drawArc(
                color = strongZoneColor.copy(alpha = zoneAlpha),
                startAngle = startAngle + totalSweep * 0.66f + 1.5f,
                sweepAngle = totalSweep * 0.34f - 1.5f,
                useCenter = false,
                topLeft = rimTopLeft,
                size = rimSize,
                style = zoneStroke,
            )

            // Inner graduation ticks every 10%
            val center = Offset(size.width / 2f, size.height / 2f)
            val innerTickOuterR = (arcSize.width / 2f) - strokeWidth * 0.85f
            for (step in 0..10) {
                val angleDeg = startAngle + (step / 10f) * totalSweep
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

            // Active signal sweep arc + glowing tip
            val activeSweep = (animatedLevel / 100f).coerceIn(0f, 1f) * totalSweep
            if (activeSweep > 0.5f) {
                drawArc(
                    color = activeColor,
                    startAngle = startAngle,
                    sweepAngle = activeSweep,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = strokeWidth, cap = StrokeCap.Round),
                )

                val tipAngleRad = (startAngle + activeSweep) * (PI / 180.0)
                val arcRadius = arcSize.width / 2f
                val tipCenter = Offset(
                    x = center.x + (arcRadius * cos(tipAngleRad)).toFloat(),
                    y = center.y + (arcRadius * sin(tipAngleRad)).toFloat(),
                )
                drawCircle(
                    color = activeColor.copy(alpha = 0.28f),
                    radius = 13.dp.toPx(),
                    center = tipCenter,
                )
                drawCircle(
                    color = Color.White,
                    radius = 4.dp.toPx(),
                    center = tipCenter,
                )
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

    val maxVisibleDelta = run {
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

                // Horizontal reference grid lines (0%, 50%, 100%)
                for (step in 0..2) {
                    val y = topPad + plotHeight * (step / 2f)
                    drawLine(
                        color = gridColor.copy(alpha = 0.65f),
                        start = Offset(0f, y),
                        end = Offset(width, y),
                        strokeWidth = 1.dp.toPx(),
                    )
                }

                // Adaptive detection threshold T dashed horizontal line
                val thresholdY = yForDelta(thresholdUt)
                drawLine(
                    color = thresholdLineColor.copy(alpha = 0.9f),
                    start = Offset(0f, thresholdY),
                    end = Offset(width, thresholdY),
                    strokeWidth = 1.6.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 8f), 0f),
                )

                if (points.size < 2) return@Canvas

                val windowMs = (windowSeconds.coerceIn(10, 30) * 1_000L).toFloat()
                val latestTs = points.last().timestampMillis

                fun xFor(ts: Long): Float {
                    val ageMs = (latestTs - ts).coerceAtLeast(0L).toFloat()
                    val fraction = (1f - ageMs / windowMs).coerceIn(0f, 1f)
                    return fraction * width
                }

                // Optional per-axis absolute delta traces (X, Y, Z in game-rotation world frame)
                if (showAxesOverlay) {
                    drawAxisPath(points, ::xFor, { yForDelta(abs(it.deltaXUt)) }, xAxisColor.copy(alpha = 0.7f))
                    drawAxisPath(points, ::xFor, { yForDelta(abs(it.deltaYUt)) }, yAxisColor.copy(alpha = 0.7f))
                    drawAxisPath(points, ::xFor, { yForDelta(abs(it.deltaZUt)) }, zAxisColor.copy(alpha = 0.7f))
                }

                // Main smoothed delta curve + gradient area fill
                val linePath = Path()
                val fillPath = Path()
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
                    style = Stroke(
                        width = 2.5.dp.toPx(),
                        cap = StrokeCap.Round,
                        join = StrokeJoin.Round,
                    ),
                )

                // Live endpoint dot
                val lastPt = points.last()
                drawCircle(
                    color = primaryLineColor,
                    radius = 4.dp.toPx(),
                    center = Offset(xFor(lastPt.timestampMillis), yForDelta(lastPt.deltaUt)),
                )
            }

            // Y-axis scale labels & threshold badge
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
                text = "Now",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawAxisPath(
    points: List<MetalGraphPoint>,
    xFor: (Long) -> Float,
    yFor: (MetalGraphPoint) -> Float,
    color: Color,
) {
    val path = Path()
    points.forEachIndexed { index, pt ->
        val px = xFor(pt.timestampMillis)
        val py = yFor(pt)
        if (index == 0) path.moveTo(px, py) else path.lineTo(px, py)
    }
    drawPath(
        path = path,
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
