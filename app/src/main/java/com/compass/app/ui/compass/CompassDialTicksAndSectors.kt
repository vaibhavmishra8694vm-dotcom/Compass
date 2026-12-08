package com.compass.app.ui.compass

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.unit.dp
import com.compass.app.utils.DirectionUtils
import com.compass.app.utils.VastuUtils
import com.compass.app.utils.VastuZone
import kotlin.math.cos
import kotlin.math.sin

internal fun DrawScope.drawDialTicksAndLabels(
    center: Offset,
    outerRadius: Float,
    textMeasurer: TextMeasurer,
    cardinalTextStyle: TextStyle,
    degreeTextStyle: TextStyle,
    northColor: Color,
    majorTickColor: Color,
    minorTickColor: Color,
    labelColor: Color,
    subLabelColor: Color,
) {
    val tickOuterRadius = outerRadius - 6.dp.toPx()
    val minorTickLength = 7.dp.toPx()
    val majorTickLength = 15.dp.toPx()
    val cardinalRadius = outerRadius - 36.dp.toPx()
    val degreeLabelRadius = outerRadius - 35.dp.toPx()

    for (angleDeg in 0 until 360 step 5) {
        val isMajor30 = angleDeg % 30 == 0
        val isCardinal = angleDeg % 90 == 0
        val rad = Math.toRadians((angleDeg - 90).toDouble())
        val cosA = cos(rad).toFloat()
        val sinA = sin(rad).toFloat()

        val innerR = tickOuterRadius - if (isMajor30) majorTickLength else minorTickLength
        val start = Offset(center.x + innerR * cosA, center.y + innerR * sinA)
        val end = Offset(center.x + tickOuterRadius * cosA, center.y + tickOuterRadius * sinA)

        val tickColor = when {
            angleDeg == 0 -> northColor
            isMajor30 -> majorTickColor
            else -> minorTickColor
        }
        val strokeWidth = when {
            isCardinal -> 2.5.dp.toPx()
            isMajor30 -> 2.dp.toPx()
            else -> 1.dp.toPx()
        }

        drawLine(color = tickColor, start = start, end = end, strokeWidth = strokeWidth, cap = StrokeCap.Round)

        if (isCardinal) {
            val label = when (angleDeg) {
                0 -> "N"
                90 -> "E"
                180 -> "S"
                270 -> "W"
                else -> ""
            }
            val color = if (angleDeg == 0) northColor else labelColor
            val measured = textMeasurer.measure(text = label, style = cardinalTextStyle.copy(color = color))
            val labelCenter = Offset(center.x + cardinalRadius * cosA, center.y + cardinalRadius * sinA)
            rotate(degrees = angleDeg.toFloat(), pivot = labelCenter) {
                drawText(
                    textLayoutResult = measured,
                    topLeft = Offset(labelCenter.x - measured.size.width / 2f, labelCenter.y - measured.size.height / 2f),
                )
            }
        } else if (isMajor30) {
            val measured = textMeasurer.measure(text = angleDeg.toString(), style = degreeTextStyle.copy(color = subLabelColor))
            val labelCenter = Offset(center.x + degreeLabelRadius * cosA, center.y + degreeLabelRadius * sinA)
            rotate(degrees = angleDeg.toFloat(), pivot = labelCenter) {
                drawText(
                    textLayoutResult = measured,
                    topLeft = Offset(labelCenter.x - measured.size.width / 2f, labelCenter.y - measured.size.height / 2f),
                )
            }
        }
    }

    val northDotRadius = outerRadius - 2.dp.toPx()
    drawCircle(color = northColor, radius = 2.5.dp.toPx(), center = Offset(center.x, center.y - northDotRadius))
}

internal fun DrawScope.drawVastuSectors(
    center: Offset,
    outerRadius: Float,
    activeZone: VastuZone?,
    textMeasurer: TextMeasurer,
    labelStyle: TextStyle,
    dividerColor: Color,
    isDarkTheme: Boolean,
) {
    val sectorInnerRadius = outerRadius * 0.36f
    val bandMidRadius = outerRadius * 0.49f
    val bandThickness = outerRadius * 0.26f
    val topLeftOuter = Offset(center.x - outerRadius, center.y - outerRadius)
    val arcSizeOuter = Size(outerRadius * 2f, outerRadius * 2f)
    val topLeftBand = Offset(center.x - bandMidRadius, center.y - bandMidRadius)
    val arcSizeBand = Size(bandMidRadius * 2f, bandMidRadius * 2f)

    VastuZone.entries.forEach { zone ->
        val zoneColor = vastuZoneSectorColor(zone, isDarkTheme)
        val isSelected = zone == activeZone
        val compassStart = VastuUtils.sectorStartDegrees(zone)
        val canvasStart = compassStart - 90f

        drawArc(
            color = zoneColor.copy(alpha = if (isSelected) 0.16f else 0.07f),
            startAngle = canvasStart,
            sweepAngle = 45f,
            useCenter = true,
            topLeft = topLeftOuter,
            size = arcSizeOuter,
        )
        drawArc(
            color = zoneColor.copy(alpha = if (isSelected) 0.26f else 0.13f),
            startAngle = canvasStart,
            sweepAngle = 45f,
            useCenter = false,
            topLeft = topLeftBand,
            size = arcSizeBand,
            style = Stroke(width = bandThickness),
        )

        val boundaryRad = Math.toRadians((compassStart - 90f).toDouble())
        val bx = cos(boundaryRad).toFloat()
        val by = sin(boundaryRad).toFloat()
        drawLine(
            color = dividerColor.copy(alpha = 0.7f),
            start = Offset(center.x + sectorInnerRadius * bx, center.y + sectorInnerRadius * by),
            end = Offset(center.x + (outerRadius - 4.dp.toPx()) * bx, center.y + (outerRadius - 4.dp.toPx()) * by),
            strokeWidth = 1.dp.toPx(),
        )

        val labelRad = Math.toRadians((zone.centerDegrees - 90f).toDouble())
        val labelCenter = Offset(
            center.x + bandMidRadius * cos(labelRad).toFloat(),
            center.y + bandMidRadius * sin(labelRad).toFloat(),
        )
        val measured = textMeasurer.measure(
            text = zone.shortLabel,
            style = labelStyle.copy(color = if (isSelected) zoneColor else zoneColor.copy(alpha = 0.85f)),
        )
        rotate(degrees = zone.centerDegrees, pivot = labelCenter) {
            drawText(
                textLayoutResult = measured,
                topLeft = Offset(labelCenter.x - measured.size.width / 2f, labelCenter.y - measured.size.height / 2f),
            )
        }
    }

    drawCircle(color = dividerColor.copy(alpha = 0.6f), radius = sectorInnerRadius, center = center, style = Stroke(width = 1.dp.toPx()))
}

private fun vastuZoneSectorColor(zone: VastuZone, isDarkTheme: Boolean): Color = if (isDarkTheme) {
    when (zone) {
        VastuZone.NORTH -> Color(0xFF8AB4F8)
        VastuZone.NORTHEAST -> Color(0xFF4DD0E1)
        VastuZone.EAST -> Color(0xFF81C995)
        VastuZone.SOUTHEAST -> Color(0xFFFDBA74)
        VastuZone.SOUTH -> Color(0xFFF28B82)
        VastuZone.SOUTHWEST -> Color(0xFFFCD34D)
        VastuZone.WEST -> Color(0xFFA5B4FC)
        VastuZone.NORTHWEST -> Color(0xFF5EEAD4)
    }
} else {
    when (zone) {
        VastuZone.NORTH -> Color(0xFF1A73E8)
        VastuZone.NORTHEAST -> Color(0xFF00838F)
        VastuZone.EAST -> Color(0xFF1E8E3E)
        VastuZone.SOUTHEAST -> Color(0xFFD9531E)
        VastuZone.SOUTH -> Color(0xFFD93025)
        VastuZone.SOUTHWEST -> Color(0xFFB45309)
        VastuZone.WEST -> Color(0xFF4338CA)
        VastuZone.NORTHWEST -> Color(0xFF0F766E)
    }
}

internal fun DrawScope.drawDishashoolSector(
    center: Offset,
    outerRadius: Float,
    centerAzimuthDeg: Float,
    halfSpanDeg: Float,
    sectorColor: Color,
) {
    val startCanvasAngle = centerAzimuthDeg - halfSpanDeg - 90f
    val sweepAngle = halfSpanDeg * 2f
    val topLeftOuter = Offset(center.x - outerRadius, center.y - outerRadius)
    val outerSize = Size(outerRadius * 2f, outerRadius * 2f)

    drawArc(
        color = sectorColor.copy(alpha = 0.16f),
        startAngle = startCanvasAngle,
        sweepAngle = sweepAngle,
        useCenter = true,
        topLeft = topLeftOuter,
        size = outerSize,
    )

    val rimRadius = outerRadius - 3.dp.toPx()
    drawArc(
        color = sectorColor.copy(alpha = 0.50f),
        startAngle = startCanvasAngle,
        sweepAngle = sweepAngle,
        useCenter = false,
        topLeft = Offset(center.x - rimRadius, center.y - rimRadius),
        size = Size(rimRadius * 2f, rimRadius * 2f),
        style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Butt),
    )

    val edgeAngles = listOf(centerAzimuthDeg - halfSpanDeg, centerAzimuthDeg + halfSpanDeg)
    edgeAngles.forEach { deg ->
        val rad = Math.toRadians((deg - 90f).toDouble())
        val innerR = outerRadius * 0.24f
        drawLine(
            color = sectorColor.copy(alpha = 0.36f),
            start = Offset(center.x + innerR * cos(rad).toFloat(), center.y + innerR * sin(rad).toFloat()),
            end = Offset(center.x + outerRadius * cos(rad).toFloat(), center.y + outerRadius * sin(rad).toFloat()),
            strokeWidth = 1.25.dp.toPx(),
        )
    }
}

internal fun DrawScope.drawSunriseSunsetArcAndMarks(
    center: Offset,
    outerRadius: Float,
    sunriseAzimuth: Float,
    sunsetAzimuth: Float,
    solarNoonAzimuth: Float,
) {
    val arcRadius = outerRadius * 0.62f
    val sunriseColor = Color(0xFFF59E0B)
    val sunsetColor = Color(0xFFFB7185)

    val sweepRiseToNoon = DirectionUtils.shortestAngleDelta(sunriseAzimuth, solarNoonAzimuth)
    val sweepNoonToSet = DirectionUtils.shortestAngleDelta(solarNoonAzimuth, sunsetAzimuth)
    val totalSweep = sweepRiseToNoon + sweepNoonToSet

    if (totalSweep != 0f) {
        drawArc(
            color = sunriseColor.copy(alpha = 0.42f),
            startAngle = sunriseAzimuth - 90f,
            sweepAngle = totalSweep,
            useCenter = false,
            topLeft = Offset(center.x - arcRadius, center.y - arcRadius),
            size = Size(arcRadius * 2f, arcRadius * 2f),
            style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round),
        )
    }

    drawHorizonSunTick(center, outerRadius, sunriseAzimuth, sunriseColor)
    drawHorizonSunTick(center, outerRadius, sunsetAzimuth, sunsetColor)
}

private fun DrawScope.drawHorizonSunTick(
    center: Offset,
    outerRadius: Float,
    azimuthDegrees: Float,
    color: Color,
) {
    rotate(degrees = azimuthDegrees, pivot = center) {
        drawLine(
            color = color.copy(alpha = 0.9f),
            start = Offset(center.x, center.y - outerRadius * 0.58f),
            end = Offset(center.x, center.y - outerRadius * 0.67f),
            strokeWidth = 2.4.dp.toPx(),
            cap = StrokeCap.Round,
        )
        drawCircle(color = color, radius = 3.5.dp.toPx(), center = Offset(center.x, center.y - outerRadius * 0.62f))
    }
}
