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
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.unit.dp
import kotlin.math.cos
import kotlin.math.sin

private val BacktrackDashEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f), 0f)

internal fun DrawScope.drawSunDialMarker(
    center: Offset,
    outerRadius: Float,
    angleDegrees: Float,
    sunColor: Color,
    isAboveHorizon: Boolean,
) {
    val alpha = if (isAboveHorizon) 1f else 0.35f
    val color = sunColor.copy(alpha = alpha)

    rotate(degrees = angleDegrees, pivot = center) {
        val sunCenter = Offset(center.x, center.y - outerRadius * 0.62f)
        val discRadius = 5.5.dp.toPx()
        val rayInner = discRadius + 2.dp.toPx()
        val rayOuter = discRadius + 4.5.dp.toPx()

        drawCircle(color = color.copy(alpha = alpha * 0.25f), radius = discRadius * 2f, center = sunCenter)
        drawCircle(color = color, radius = discRadius, center = sunCenter)

        for (i in 0 until 8) {
            val angleRad = Math.toRadians(i * 45.0)
            val cx = cos(angleRad).toFloat()
            val sy = sin(angleRad).toFloat()
            drawLine(
                color = color,
                start = Offset(sunCenter.x + rayInner * cx, sunCenter.y + rayInner * sy),
                end = Offset(sunCenter.x + rayOuter * cx, sunCenter.y + rayOuter * sy),
                strokeWidth = 1.4.dp.toPx(),
                cap = StrokeCap.Round,
            )
        }
    }
}

internal fun DrawScope.drawMoonDialMarker(
    center: Offset,
    outerRadius: Float,
    angleDegrees: Float,
    moonColor: Color,
    cutoutColor: Color,
    isAboveHorizon: Boolean,
) {
    val alpha = if (isAboveHorizon) 1f else 0.35f
    val color = moonColor.copy(alpha = alpha)

    rotate(degrees = angleDegrees, pivot = center) {
        val moonCenter = Offset(center.x, center.y - outerRadius * 0.62f)
        val radius = 7.dp.toPx()

        drawCircle(color = color.copy(alpha = alpha * 0.22f), radius = radius * 1.6f, center = moonCenter)
        drawCircle(color = color, radius = radius, center = moonCenter)
        drawCircle(
            color = cutoutColor,
            radius = radius * 0.8f,
            center = Offset(moonCenter.x + radius * 0.42f, moonCenter.y - radius * 0.2f),
        )
    }
}

internal fun DrawScope.drawQiblaDialMarker(
    center: Offset,
    outerRadius: Float,
    angleDegrees: Float,
    markerColor: Color,
    isAligned: Boolean,
    kaabaBodyColor: Color,
    path: Path,
) {
    rotate(degrees = angleDegrees, pivot = center) {
        drawLine(
            color = markerColor.copy(alpha = if (isAligned) 0.85f else 0.45f),
            start = Offset(center.x, center.y - outerRadius * 0.16f),
            end = Offset(center.x, center.y - outerRadius * 0.62f),
            strokeWidth = if (isAligned) 2.5.dp.toPx() else 1.5.dp.toPx(),
            cap = StrokeCap.Round,
        )

        val emblemCenterY = center.y - outerRadius * 0.72f
        if (isAligned) {
            drawCircle(color = markerColor.copy(alpha = 0.22f), radius = 15.dp.toPx(), center = Offset(center.x, emblemCenterY))
        }

        val boxSize = 13.dp.toPx()
        val halfBox = boxSize / 2f
        val corner = CornerRadius(2.dp.toPx(), 2.dp.toPx())
        drawRoundRect(kaabaBodyColor, Offset(center.x - halfBox, emblemCenterY - halfBox), Size(boxSize, boxSize), corner)
        drawRoundRect(markerColor, Offset(center.x - halfBox, emblemCenterY - halfBox), Size(boxSize, boxSize), corner, Stroke(width = 1.6.dp.toPx()))
        drawLine(
            color = markerColor,
            start = Offset(center.x - halfBox + 1.5.dp.toPx(), emblemCenterY - 1.dp.toPx()),
            end = Offset(center.x + halfBox - 1.5.dp.toPx(), emblemCenterY - 1.dp.toPx()),
            strokeWidth = 2.dp.toPx(),
        )

        drawRimPointerTriangle(center, outerRadius, markerColor, path)
    }
}

internal fun DrawScope.drawTopCenterMarker(
    center: Offset,
    outerRadius: Float,
    markerColor: Color,
    path: Path,
) {
    val tipY = center.y - outerRadius + 3.dp.toPx()
    val baseY = center.y - outerRadius - 10.dp.toPx()
    val halfWidth = 6.dp.toPx()

    path.reset()
    path.moveTo(center.x, tipY)
    path.lineTo(center.x - halfWidth, baseY)
    path.lineTo(center.x + halfWidth, baseY)
    path.close()
    drawPath(path = path, color = markerColor)

    drawLine(
        color = markerColor,
        start = Offset(center.x, tipY),
        end = Offset(center.x, center.y - outerRadius + 24.dp.toPx()),
        strokeWidth = 2.dp.toPx(),
        cap = StrokeCap.Round,
    )
}

internal fun DrawScope.drawTargetDialMarker(
    center: Offset,
    outerRadius: Float,
    angleDegrees: Float,
    markerColor: Color,
    isAligned: Boolean,
    badgeFillColor: Color,
    path: Path,
) {
    rotate(degrees = angleDegrees, pivot = center) {
        drawLine(
            color = markerColor.copy(alpha = if (isAligned) 0.9f else 0.55f),
            start = Offset(center.x, center.y - outerRadius * 0.18f),
            end = Offset(center.x, center.y - outerRadius * 0.62f),
            strokeWidth = if (isAligned) 2.5.dp.toPx() else 1.6.dp.toPx(),
            cap = StrokeCap.Round,
        )

        val reticleCenter = Offset(center.x, center.y - outerRadius * 0.71f)
        if (isAligned) {
            drawCircle(color = markerColor.copy(alpha = 0.24f), radius = 15.dp.toPx(), center = reticleCenter)
        }

        val ringRadius = 7.dp.toPx()
        drawCircle(color = badgeFillColor, radius = ringRadius, center = reticleCenter)
        drawCircle(color = markerColor, radius = ringRadius, center = reticleCenter, style = Stroke(width = 2.dp.toPx()))
        drawCircle(color = markerColor, radius = 2.6.dp.toPx(), center = reticleCenter)

        drawRimPointerTriangle(center, outerRadius, markerColor, path)
    }
}

internal fun DrawScope.drawLockedBearingDialMarker(
    center: Offset,
    outerRadius: Float,
    angleDegrees: Float,
    markerColor: Color,
    path: Path,
) {
    rotate(degrees = angleDegrees, pivot = center) {
        drawLine(
            color = markerColor.copy(alpha = 0.7f),
            start = Offset(center.x, center.y - outerRadius * 0.22f),
            end = Offset(center.x, center.y - outerRadius + 2.dp.toPx()),
            strokeWidth = 2.dp.toPx(),
            cap = StrokeCap.Round,
        )

        val diamondCenterY = center.y - outerRadius + 13.dp.toPx()
        val halfD = 5.dp.toPx()
        path.reset()
        path.moveTo(center.x, diamondCenterY - halfD)
        path.lineTo(center.x + halfD, diamondCenterY)
        path.lineTo(center.x, diamondCenterY + halfD)
        path.lineTo(center.x - halfD, diamondCenterY)
        path.close()
        drawPath(path = path, color = markerColor)
    }
}

internal fun DrawScope.drawBacktrackDialMarker(
    center: Offset,
    outerRadius: Float,
    angleDegrees: Float,
    markerColor: Color,
    isAligned: Boolean,
    badgeFillColor: Color,
    path: Path,
) {
    rotate(degrees = angleDegrees, pivot = center) {
        drawLine(
            color = markerColor.copy(alpha = if (isAligned) 0.95f else 0.65f),
            start = Offset(center.x, center.y - outerRadius * 0.18f),
            end = Offset(center.x, center.y - outerRadius * 0.62f),
            strokeWidth = if (isAligned) 2.5.dp.toPx() else 1.8.dp.toPx(),
            cap = StrokeCap.Round,
            pathEffect = BacktrackDashEffect,
        )

        val nodeCenter = Offset(center.x, center.y - outerRadius * 0.72f)
        if (isAligned) {
            drawCircle(color = markerColor.copy(alpha = 0.25f), radius = 15.dp.toPx(), center = nodeCenter)
        }

        val radius = 7.dp.toPx()
        drawCircle(color = badgeFillColor, radius = radius, center = nodeCenter)
        drawCircle(color = markerColor, radius = radius, center = nodeCenter, style = Stroke(width = 2.dp.toPx()))

        path.reset()
        path.moveTo(nodeCenter.x, nodeCenter.y - 3.dp.toPx())
        path.lineTo(nodeCenter.x + 3.dp.toPx(), nodeCenter.y + 2.dp.toPx())
        path.lineTo(nodeCenter.x, nodeCenter.y + 0.5.dp.toPx())
        path.lineTo(nodeCenter.x - 3.dp.toPx(), nodeCenter.y + 2.dp.toPx())
        path.close()
        drawPath(path = path, color = markerColor)

        drawRimPointerTriangle(center, outerRadius, markerColor, path)
    }
}

private fun DrawScope.drawRimPointerTriangle(
    center: Offset,
    outerRadius: Float,
    markerColor: Color,
    path: Path,
) {
    val arrowTipY = center.y - outerRadius + 1.dp.toPx()
    val arrowBaseY = center.y - outerRadius + 11.dp.toPx()
    val halfWidth = 5.5.dp.toPx()
    path.reset()
    path.moveTo(center.x, arrowTipY)
    path.lineTo(center.x - halfWidth, arrowBaseY)
    path.lineTo(center.x + halfWidth, arrowBaseY)
    path.close()
    drawPath(path = path, color = markerColor)
}
