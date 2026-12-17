package com.compass.app.ui.compass

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.compass.app.ui.theme.InterFontFamily
import com.compass.app.utils.DirectionUtils
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor

private const val TAPE_HALF_SPAN_DEG = 55f
private const val TAPE_HEADING_STIFFNESS = 3800f

/**
 * Horizontal scrolling compass tape/strip for Upright (camera-pointing) mode and AR HUD.
 */
@Composable
fun CompassTape(
    headingDegrees: Float,
    contentDescriptionText: String,
    modifier: Modifier = Modifier,
    isActive: Boolean = true,
    qiblaBearingDegrees: Float? = null,
    isFacingQibla: Boolean = false,
    qiblaMarkerColor: Color = Color.Unspecified,
    sunAzimuthDegrees: Float? = null,
    isSunAboveHorizon: Boolean = true,
    moonAzimuthDegrees: Float? = null,
    isMoonAboveHorizon: Boolean = true,
    targetBearingDegrees: Float? = null,
    isFacingTarget: Boolean = false,
    targetMarkerColor: Color = Color.Unspecified,
    backtrackBearingDegrees: Float? = null,
    isFacingBacktrack: Boolean = false,
    backtrackMarkerColor: Color = Color.Unspecified,
    lockedBearingDegrees: Float? = null,
    dishashoolCenterDegrees: Float? = null,
    dishashoolHalfSpanDegrees: Float = 45f,
    animateMotion: Boolean = true,
) {
    val animatedHeading = if (animateMotion) {
        rememberUnwrappedAnimatedAngle(
            angleDegrees = headingDegrees,
            label = "compass_tape_heading",
            stiffness = TAPE_HEADING_STIFFNESS,
        )
    } else {
        headingDegrees
    }
    val animatedQiblaAngle = if (animateMotion) rememberUnwrappedAnimatedAngle(qiblaBearingDegrees, "tape_qibla_angle") else (qiblaBearingDegrees ?: 0f)
    val animatedSunAngle = if (animateMotion) rememberUnwrappedAnimatedAngle(sunAzimuthDegrees, "tape_sun_angle") else (sunAzimuthDegrees ?: 0f)
    val animatedMoonAngle = if (animateMotion) rememberUnwrappedAnimatedAngle(moonAzimuthDegrees, "tape_moon_angle") else (moonAzimuthDegrees ?: 0f)
    val animatedTargetAngle = if (animateMotion) rememberUnwrappedAnimatedAngle(targetBearingDegrees, "tape_target_angle") else (targetBearingDegrees ?: 0f)
    val animatedBacktrackAngle = if (animateMotion) rememberUnwrappedAnimatedAngle(backtrackBearingDegrees, "tape_backtrack_angle") else (backtrackBearingDegrees ?: 0f)
    val animatedLockedAngle = if (animateMotion) rememberUnwrappedAnimatedAngle(lockedBearingDegrees, "tape_locked_angle") else (lockedBearingDegrees ?: 0f)

    val textMeasurer = rememberTextMeasurer()
    val reusablePath = remember { Path() }

    val primaryColor = MaterialTheme.colorScheme.primary
    val northMarkerColor = MaterialTheme.colorScheme.error
    val surfaceColor = MaterialTheme.colorScheme.surface
    val surfaceVariantColor = MaterialTheme.colorScheme.surfaceVariant
    val onSurfaceColor = MaterialTheme.colorScheme.onSurface
    val onSurfaceVariantColor = MaterialTheme.colorScheme.onSurfaceVariant
    val outlineColor = MaterialTheme.colorScheme.outline
    val outlineVariantColor = MaterialTheme.colorScheme.outlineVariant
    val resolvedQiblaColor = if (qiblaMarkerColor == Color.Unspecified) primaryColor else qiblaMarkerColor
    val resolvedTargetColor = if (targetMarkerColor == Color.Unspecified) MaterialTheme.colorScheme.tertiary else targetMarkerColor
    val resolvedBacktrackColor = if (backtrackMarkerColor == Color.Unspecified) DialDefaultBacktrackColor else backtrackMarkerColor

    val cardinalTextStyle = remember(onSurfaceColor) {
        TextStyle(fontFamily = InterFontFamily, fontWeight = FontWeight.Bold, fontSize = 18.sp)
    }
    val degreeTextStyle = remember(onSurfaceVariantColor) {
        TextStyle(fontFamily = InterFontFamily, fontWeight = FontWeight.Medium, fontSize = 12.sp, fontFeatureSettings = "tnum")
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .height(124.dp)
            .semantics { contentDescription = contentDescriptionText },
        shape = RoundedCornerShape(20.dp),
        color = surfaceColor,
        shadowElevation = 2.dp,
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clipToBounds(),
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val width = size.width
                val height = size.height
                if (width <= 0f || height <= 0f) return@Canvas

                val centerX = width / 2f
                val pxPerDeg = width / (TAPE_HALF_SPAN_DEG * 2f)

                drawRect(
                    brush = Brush.verticalGradient(
                        colors = listOf(surfaceVariantColor.copy(alpha = 0.45f), surfaceColor),
                    ),
                )

                val baselineY = height * 0.62f
                val minorTickTop = baselineY - 10.dp.toPx()
                val majorTickTop = baselineY - 22.dp.toPx()
                val labelCenterY = height * 0.80f
                val markerLaneY = height * 0.25f

                drawLine(outlineVariantColor, Offset(0f, baselineY), Offset(width, baselineY), 1.dp.toPx())

                if (dishashoolCenterDegrees != null) {
                    val baseDelta = DirectionUtils.shortestAngleDelta(animatedHeading, dishashoolCenterDegrees)
                    for (shift in listOf(-360f, 0f, 360f)) {
                        val segCenter = baseDelta + shift
                        val startDeg = (segCenter - dishashoolHalfSpanDegrees).coerceAtLeast(-TAPE_HALF_SPAN_DEG)
                        val endDeg = (segCenter + dishashoolHalfSpanDegrees).coerceAtMost(TAPE_HALF_SPAN_DEG)
                        if (endDeg > startDeg) {
                            val leftX = centerX + startDeg * pxPerDeg
                            val segWidth = (endDeg - startDeg) * pxPerDeg
                            drawRect(
                                color = northMarkerColor.copy(alpha = 0.16f),
                                topLeft = Offset(leftX, 0f),
                                size = Size(segWidth, baselineY),
                            )
                            drawRect(
                                color = northMarkerColor.copy(alpha = 0.50f),
                                topLeft = Offset(leftX, baselineY - 3.dp.toPx()),
                                size = Size(segWidth, 3.dp.toPx()),
                            )
                        }
                    }
                }

                val minTick = (floor((animatedHeading - TAPE_HALF_SPAN_DEG) / 5f).toInt()) * 5
                val maxTick = (ceil((animatedHeading + TAPE_HALF_SPAN_DEG) / 5f).toInt()) * 5

                for (tickDeg in minTick..maxTick step 5) {
                    val x = centerX + (tickDeg - animatedHeading) * pxPerDeg
                    if (x < -24.dp.toPx() || x > width + 24.dp.toPx()) continue

                    val wrappedDeg = ((tickDeg % 360) + 360) % 360
                    val isMajor30 = wrappedDeg % 30 == 0
                    val isCardinal = wrappedDeg % 90 == 0

                    val tickColor = when {
                        wrappedDeg == 0 -> northMarkerColor
                        isMajor30 -> if (isActive) onSurfaceColor else onSurfaceVariantColor
                        else -> outlineColor
                    }
                    val strokeWidth = when {
                        isCardinal -> 2.5.dp.toPx()
                        isMajor30 -> 2.dp.toPx()
                        else -> 1.dp.toPx()
                    }
                    drawLine(tickColor, Offset(x, if (isMajor30) majorTickTop else minorTickTop), Offset(x, baselineY), strokeWidth, StrokeCap.Round)

                    if (isCardinal) {
                        val label = when (wrappedDeg) {
                            0 -> "N"
                            90 -> "E"
                            180 -> "S"
                            270 -> "W"
                            else -> ""
                        }
                        val color = if (wrappedDeg == 0) northMarkerColor else if (isActive) onSurfaceColor else onSurfaceVariantColor
                        val measured = textMeasurer.measure(label, cardinalTextStyle.copy(color = color))
                        drawText(measured, topLeft = Offset(x - measured.size.width / 2f, labelCenterY - measured.size.height / 2f))
                    } else if (isMajor30) {
                        val measured = textMeasurer.measure(wrappedDeg.toString(), degreeTextStyle.copy(color = onSurfaceVariantColor))
                        drawText(measured, topLeft = Offset(x - measured.size.width / 2f, labelCenterY - measured.size.height / 2f))
                    }
                }

                if (sunAzimuthDegrees != null) {
                    val deltaDeg = DirectionUtils.shortestAngleDelta(animatedHeading, animatedSunAngle)
                    if (abs(deltaDeg) <= TAPE_HALF_SPAN_DEG - 4f) {
                        drawTapeSunMarker(Offset(centerX + deltaDeg * pxPerDeg, markerLaneY), DialSunColor, isSunAboveHorizon)
                    }
                }
                if (moonAzimuthDegrees != null) {
                    val deltaDeg = DirectionUtils.shortestAngleDelta(animatedHeading, animatedMoonAngle)
                    if (abs(deltaDeg) <= TAPE_HALF_SPAN_DEG - 4f) {
                        drawTapeMoonMarker(Offset(centerX + deltaDeg * pxPerDeg, markerLaneY), DialMoonColor, surfaceColor, isMoonAboveHorizon)
                    }
                }
                if (qiblaBearingDegrees != null) {
                    val deltaDeg = DirectionUtils.shortestAngleDelta(animatedHeading, animatedQiblaAngle)
                    if (abs(deltaDeg) <= TAPE_HALF_SPAN_DEG - 4f) {
                        drawTapeQiblaMarker(Offset(centerX + deltaDeg * pxPerDeg, markerLaneY), baselineY, resolvedQiblaColor, isFacingQibla, onSurfaceColor)
                    }
                }
                if (lockedBearingDegrees != null) {
                    val deltaDeg = DirectionUtils.shortestAngleDelta(animatedHeading, animatedLockedAngle)
                    if (abs(deltaDeg) <= TAPE_HALF_SPAN_DEG - 4f) {
                        drawTapeLockedBearingMarker(Offset(centerX + deltaDeg * pxPerDeg, markerLaneY), baselineY, DialLockedColor, reusablePath)
                    }
                }
                if (targetBearingDegrees != null) {
                    val deltaDeg = DirectionUtils.shortestAngleDelta(animatedHeading, animatedTargetAngle)
                    if (abs(deltaDeg) <= TAPE_HALF_SPAN_DEG - 4f) {
                        drawTapeTargetMarker(Offset(centerX + deltaDeg * pxPerDeg, markerLaneY), baselineY, resolvedTargetColor, isFacingTarget, surfaceColor)
                    }
                }
                if (backtrackBearingDegrees != null) {
                    val deltaDeg = DirectionUtils.shortestAngleDelta(animatedHeading, animatedBacktrackAngle)
                    if (abs(deltaDeg) <= TAPE_HALF_SPAN_DEG - 4f) {
                        drawTapeBacktrackMarker(Offset(centerX + deltaDeg * pxPerDeg, markerLaneY), baselineY, resolvedBacktrackColor, isFacingBacktrack, surfaceColor, reusablePath)
                    }
                }

                val fadeWidth = 28.dp.toPx()
                drawRect(
                    brush = Brush.horizontalGradient(listOf(surfaceColor, surfaceColor.copy(alpha = 0f)), 0f, fadeWidth),
                    topLeft = Offset.Zero,
                    size = Size(fadeWidth, height),
                )
                drawRect(
                    brush = Brush.horizontalGradient(listOf(surfaceColor.copy(alpha = 0f), surfaceColor), width - fadeWidth, width),
                    topLeft = Offset(width - fadeWidth, 0f),
                    size = Size(fadeWidth, height),
                )

                val centerColor = when {
                    !isActive -> onSurfaceVariantColor
                    backtrackBearingDegrees != null && isFacingBacktrack -> resolvedBacktrackColor
                    targetBearingDegrees != null && isFacingTarget -> resolvedTargetColor
                    qiblaBearingDegrees != null && isFacingQibla -> resolvedQiblaColor
                    else -> primaryColor
                }
                val pointerHeight = 9.dp.toPx()
                val pointerHalfWidth = 6.dp.toPx()
                reusablePath.reset()
                reusablePath.moveTo(centerX, pointerHeight)
                reusablePath.lineTo(centerX - pointerHalfWidth, 0f)
                reusablePath.lineTo(centerX + pointerHalfWidth, 0f)
                reusablePath.close()
                drawPath(reusablePath, centerColor)
                drawLine(centerColor, Offset(centerX, pointerHeight), Offset(centerX, baselineY + 4.dp.toPx()), 2.dp.toPx(), StrokeCap.Round)
            }
        }
    }
}
