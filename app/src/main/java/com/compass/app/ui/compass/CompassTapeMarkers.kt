package com.compass.app.ui.compass

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import kotlin.math.cos
import kotlin.math.sin

private val TapeBacktrackDashEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 6f), 0f)

internal fun DrawScope.drawTapeSunMarker(
    center: Offset,
    sunColor: Color,
    isAboveHorizon: Boolean,
) {
    val alpha = if (isAboveHorizon) 1f else 0.35f
    val color = sunColor.copy(alpha = alpha)
    val discRadius = 5.dp.toPx()
    val rayInner = discRadius + 1.8.dp.toPx()
    val rayOuter = discRadius + 4.dp.toPx()

    drawCircle(color = color.copy(alpha = alpha * 0.25f), radius = discRadius * 1.9f, center = center)
    drawCircle(color = color, radius = discRadius, center = center)
    for (i in 0 until 8) {
        val angleRad = Math.toRadians(i * 45.0)
        val cx = cos(angleRad).toFloat()
        val sy = sin(angleRad).toFloat()
        drawLine(
            color = color,
            start = Offset(center.x + rayInner * cx, center.y + rayInner * sy),
            end = Offset(center.x + rayOuter * cx, center.y + rayOuter * sy),
            strokeWidth = 1.3.dp.toPx(),
            cap = StrokeCap.Round,
        )
    }
}

internal fun DrawScope.drawTapeMoonMarker(
    center: Offset,
    moonColor: Color,
    cutoutColor: Color,
    isAboveHorizon: Boolean,
) {
    val alpha = if (isAboveHorizon) 1f else 0.35f
    val color = moonColor.copy(alpha = alpha)
    val radius = 6.5.dp.toPx()

    drawCircle(color = color.copy(alpha = alpha * 0.22f), radius = radius * 1.6f, center = center)
    drawCircle(color = color, radius = radius, center = center)
    drawCircle(
        color = cutoutColor,
        radius = radius * 0.8f,
        center = Offset(center.x + radius * 0.42f, center.y - radius * 0.2f),
    )
}

internal fun DrawScope.drawTapeQiblaMarker(
    center: Offset,
    baselineY: Float,
    markerColor: Color,
    isAligned: Boolean,
    kaabaBodyColor: Color,
) {
    if (isAligned) {
        drawCircle(color = markerColor.copy(alpha = 0.24f), radius = 14.dp.toPx(), center = center)
    }
    drawLine(
        color = markerColor.copy(alpha = if (isAligned) 0.9f else 0.55f),
        start = Offset(center.x, center.y + 6.5.dp.toPx()),
        end = Offset(center.x, baselineY),
        strokeWidth = if (isAligned) 2.2.dp.toPx() else 1.4.dp.toPx(),
        cap = StrokeCap.Round,
    )

    val boxSize = 12.dp.toPx()
    val halfBox = boxSize / 2f
    val corner = CornerRadius(2.dp.toPx(), 2.dp.toPx())
    drawRoundRect(kaabaBodyColor, Offset(center.x - halfBox, center.y - halfBox), Size(boxSize, boxSize), corner)
    drawRoundRect(markerColor, Offset(center.x - halfBox, center.y - halfBox), Size(boxSize, boxSize), corner, Stroke(width = 1.6.dp.toPx()))
    drawLine(
        color = markerColor,
        start = Offset(center.x - halfBox + 1.5.dp.toPx(), center.y - 1.dp.toPx()),
        end = Offset(center.x + halfBox - 1.5.dp.toPx(), center.y - 1.dp.toPx()),
        strokeWidth = 2.dp.toPx(),
    )
}

internal fun DrawScope.drawTapeTargetMarker(
    center: Offset,
    baselineY: Float,
    markerColor: Color,
    isAligned: Boolean,
    fillColor: Color,
) {
    if (isAligned) {
        drawCircle(color = markerColor.copy(alpha = 0.24f), radius = 14.dp.toPx(), center = center)
    }
    drawLine(
        color = markerColor.copy(alpha = if (isAligned) 0.9f else 0.55f),
        start = Offset(center.x, center.y + 6.5.dp.toPx()),
        end = Offset(center.x, baselineY),
        strokeWidth = if (isAligned) 2.2.dp.toPx() else 1.5.dp.toPx(),
        cap = StrokeCap.Round,
    )

    val ringRadius = 6.5.dp.toPx()
    drawCircle(color = fillColor, radius = ringRadius, center = center)
    drawCircle(color = markerColor, radius = ringRadius, center = center, style = Stroke(width = 2.dp.toPx()))
    drawCircle(color = markerColor, radius = 2.4.dp.toPx(), center = center)
}

internal fun DrawScope.drawTapeLockedBearingMarker(
    center: Offset,
    baselineY: Float,
    markerColor: Color,
    path: Path,
) {
    drawLine(
        color = markerColor.copy(alpha = 0.75f),
        start = Offset(center.x, center.y + 5.dp.toPx()),
        end = Offset(center.x, baselineY),
        strokeWidth = 1.8.dp.toPx(),
        cap = StrokeCap.Round,
    )
    val halfD = 5.dp.toPx()
    path.reset()
    path.moveTo(center.x, center.y - halfD)
    path.lineTo(center.x + halfD, center.y)
    path.lineTo(center.x, center.y + halfD)
    path.lineTo(center.x - halfD, center.y)
    path.close()
    drawPath(path = path, color = markerColor)
}

internal fun DrawScope.drawTapeBacktrackMarker(
    center: Offset,
    baselineY: Float,
    markerColor: Color,
    isAligned: Boolean,
    fillColor: Color,
    path: Path,
) {
    if (isAligned) {
        drawCircle(color = markerColor.copy(alpha = 0.25f), radius = 14.dp.toPx(), center = center)
    }
    drawLine(
        color = markerColor.copy(alpha = if (isAligned) 0.95f else 0.65f),
        start = Offset(center.x, center.y + 6.5.dp.toPx()),
        end = Offset(center.x, baselineY),
        strokeWidth = if (isAligned) 2.2.dp.toPx() else 1.6.dp.toPx(),
        cap = StrokeCap.Round,
        pathEffect = TapeBacktrackDashEffect,
    )

    val ringRadius = 6.5.dp.toPx()
    drawCircle(color = fillColor, radius = ringRadius, center = center)
    drawCircle(color = markerColor, radius = ringRadius, center = center, style = Stroke(width = 2.dp.toPx()))
    path.reset()
    path.moveTo(center.x, center.y - 2.8.dp.toPx())
    path.lineTo(center.x + 2.8.dp.toPx(), center.y + 2.dp.toPx())
    path.lineTo(center.x, center.y + 0.5.dp.toPx())
    path.lineTo(center.x - 2.8.dp.toPx(), center.y + 2.dp.toPx())
    path.close()
    drawPath(path = path, color = markerColor)
}
