package com.example.ui.components

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.InterFontFamily
import com.example.utils.DirectionUtils
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin

private const val TAPE_HALF_SPAN_DEG = 55f

/**
 * Horizontal scrolling compass tape/strip for Upright (camera-pointing) mode.
 *
 * - Draws tick marks every 5° and bolder ticks + labels (N, E, S, W, 30, 60, ...) every 30°.
 * - Keeps a fixed top-center lubber pointer indicating the current camera heading.
 * - Renders Qibla, Sun, and Moon markers along the top marker lane whenever within view.
 * - Uses unwrapped angles and a fast stiff spring so 359° -> 0° scrolls seamlessly.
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
) {
    var unwrappedHeading by remember { mutableFloatStateOf(headingDegrees) }
    unwrappedHeading = remember(headingDegrees) {
        DirectionUtils.unwrapAngle(unwrappedHeading, headingDegrees)
    }

    val animatedHeading by animateFloatAsState(
        targetValue = unwrappedHeading,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = 3800f,
        ),
        visibilityThreshold = 0.05f,
        label = "compass_tape_heading",
    )

    val targetQibla = qiblaBearingDegrees ?: 0f
    var unwrappedQibla by remember { mutableFloatStateOf(targetQibla) }
    unwrappedQibla = remember(qiblaBearingDegrees) {
        if (qiblaBearingDegrees != null) {
            DirectionUtils.unwrapAngle(unwrappedQibla, qiblaBearingDegrees)
        } else {
            unwrappedQibla
        }
    }
    val animatedQiblaAngle by animateFloatAsState(
        targetValue = unwrappedQibla,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessHigh,
        ),
        visibilityThreshold = 0.05f,
        label = "tape_qibla_angle",
    )

    val targetSun = sunAzimuthDegrees ?: 0f
    var unwrappedSun by remember { mutableFloatStateOf(targetSun) }
    unwrappedSun = remember(sunAzimuthDegrees) {
        if (sunAzimuthDegrees != null) {
            DirectionUtils.unwrapAngle(unwrappedSun, sunAzimuthDegrees)
        } else {
            unwrappedSun
        }
    }
    val animatedSunAngle by animateFloatAsState(
        targetValue = unwrappedSun,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessHigh,
        ),
        visibilityThreshold = 0.05f,
        label = "tape_sun_angle",
    )

    val targetMoon = moonAzimuthDegrees ?: 0f
    var unwrappedMoon by remember { mutableFloatStateOf(targetMoon) }
    unwrappedMoon = remember(moonAzimuthDegrees) {
        if (moonAzimuthDegrees != null) {
            DirectionUtils.unwrapAngle(unwrappedMoon, moonAzimuthDegrees)
        } else {
            unwrappedMoon
        }
    }
    val animatedMoonAngle by animateFloatAsState(
        targetValue = unwrappedMoon,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessHigh,
        ),
        visibilityThreshold = 0.05f,
        label = "tape_moon_angle",
    )

    val targetWaypoint = targetBearingDegrees ?: 0f
    var unwrappedTarget by remember { mutableFloatStateOf(targetWaypoint) }
    unwrappedTarget = remember(targetBearingDegrees) {
        if (targetBearingDegrees != null) {
            DirectionUtils.unwrapAngle(unwrappedTarget, targetBearingDegrees)
        } else {
            unwrappedTarget
        }
    }
    val animatedTargetAngle by animateFloatAsState(
        targetValue = unwrappedTarget,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessHigh,
        ),
        visibilityThreshold = 0.05f,
        label = "tape_target_angle",
    )

    val targetBacktrack = backtrackBearingDegrees ?: 0f
    var unwrappedBacktrack by remember { mutableFloatStateOf(targetBacktrack) }
    unwrappedBacktrack = remember(backtrackBearingDegrees) {
        if (backtrackBearingDegrees != null) {
            DirectionUtils.unwrapAngle(unwrappedBacktrack, backtrackBearingDegrees)
        } else {
            unwrappedBacktrack
        }
    }
    val animatedBacktrackAngle by animateFloatAsState(
        targetValue = unwrappedBacktrack,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessHigh,
        ),
        visibilityThreshold = 0.05f,
        label = "tape_backtrack_angle",
    )

    val targetLocked = lockedBearingDegrees ?: 0f
    var unwrappedLocked by remember { mutableFloatStateOf(targetLocked) }
    unwrappedLocked = remember(lockedBearingDegrees) {
        if (lockedBearingDegrees != null) {
            DirectionUtils.unwrapAngle(unwrappedLocked, lockedBearingDegrees)
        } else {
            unwrappedLocked
        }
    }
    val animatedLockedAngle by animateFloatAsState(
        targetValue = unwrappedLocked,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessHigh,
        ),
        visibilityThreshold = 0.05f,
        label = "tape_locked_angle",
    )

    val textMeasurer = rememberTextMeasurer()

    val primaryColor = MaterialTheme.colorScheme.primary
    val northMarkerColor = MaterialTheme.colorScheme.error
    val surfaceColor = MaterialTheme.colorScheme.surface
    val surfaceVariantColor = MaterialTheme.colorScheme.surfaceVariant
    val onSurfaceColor = MaterialTheme.colorScheme.onSurface
    val onSurfaceVariantColor = MaterialTheme.colorScheme.onSurfaceVariant
    val outlineColor = MaterialTheme.colorScheme.outline
    val outlineVariantColor = MaterialTheme.colorScheme.outlineVariant
    val resolvedQiblaColor = if (qiblaMarkerColor == Color.Unspecified) primaryColor else qiblaMarkerColor
    val resolvedTargetColor = if (targetMarkerColor == Color.Unspecified) {
        MaterialTheme.colorScheme.tertiary
    } else {
        targetMarkerColor
    }
    val resolvedBacktrackColor = if (backtrackMarkerColor == Color.Unspecified) {
        Color(0xFFF59E0B)
    } else {
        backtrackMarkerColor
    }
    val lockedColor = Color(0xFF38BDF8)
    val sunColor = Color(0xFFFBBF24)
    val moonColor = Color(0xFF93C5FD)

    val cardinalTextStyle = remember(onSurfaceColor) {
        TextStyle(
            fontFamily = InterFontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 18.sp,
        )
    }
    val degreeTextStyle = remember(onSurfaceVariantColor) {
        TextStyle(
            fontFamily = InterFontFamily,
            fontWeight = FontWeight.Medium,
            fontSize = 12.sp,
            fontFeatureSettings = "tnum",
        )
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

                // Subtle depth band across the middle of the tape
                drawRect(
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            surfaceVariantColor.copy(alpha = 0.45f),
                            surfaceColor,
                        ),
                    ),
                )

                val baselineY = height * 0.62f
                val minorTickTop = baselineY - 10.dp.toPx()
                val majorTickTop = baselineY - 22.dp.toPx()
                val labelCenterY = height * 0.80f
                val markerLaneY = height * 0.25f

                // Baseline scale rail
                drawLine(
                    color = outlineVariantColor,
                    start = Offset(0f, baselineY),
                    end = Offset(width, baselineY),
                    strokeWidth = 1.dp.toPx(),
                )

                // Render ticks every 5° and bolder ticks + labels every 30° within visible window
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
                    val tickTop = if (isMajor30) majorTickTop else minorTickTop
                    val strokeWidth = when {
                        isCardinal -> 2.5.dp.toPx()
                        isMajor30 -> 2.dp.toPx()
                        else -> 1.dp.toPx()
                    }

                    drawLine(
                        color = tickColor,
                        start = Offset(x, tickTop),
                        end = Offset(x, baselineY),
                        strokeWidth = strokeWidth,
                        cap = StrokeCap.Round,
                    )

                    if (isCardinal) {
                        val label = when (wrappedDeg) {
                            0 -> "N"
                            90 -> "E"
                            180 -> "S"
                            270 -> "W"
                            else -> ""
                        }
                        val color = if (wrappedDeg == 0) northMarkerColor else {
                            if (isActive) onSurfaceColor else onSurfaceVariantColor
                        }
                        val measured = textMeasurer.measure(
                            text = label,
                            style = cardinalTextStyle.copy(color = color),
                        )
                        drawText(
                            textLayoutResult = measured,
                            topLeft = Offset(
                                x - measured.size.width / 2f,
                                labelCenterY - measured.size.height / 2f,
                            ),
                        )
                    } else if (isMajor30) {
                        val measured = textMeasurer.measure(
                            text = wrappedDeg.toString(),
                            style = degreeTextStyle.copy(color = onSurfaceVariantColor),
                        )
                        drawText(
                            textLayoutResult = measured,
                            topLeft = Offset(
                                x - measured.size.width / 2f,
                                labelCenterY - measured.size.height / 2f,
                            ),
                        )
                    }
                }

                // Draw Sun, Moon, and Qibla markers along the top lane when within view
                if (sunAzimuthDegrees != null) {
                    val deltaDeg = DirectionUtils.shortestAngleDelta(animatedHeading, animatedSunAngle)
                    if (abs(deltaDeg) <= TAPE_HALF_SPAN_DEG - 4f) {
                        drawTapeSunMarker(
                            center = Offset(centerX + deltaDeg * pxPerDeg, markerLaneY),
                            sunColor = sunColor,
                            isAboveHorizon = isSunAboveHorizon,
                        )
                    }
                }

                if (moonAzimuthDegrees != null) {
                    val deltaDeg = DirectionUtils.shortestAngleDelta(animatedHeading, animatedMoonAngle)
                    if (abs(deltaDeg) <= TAPE_HALF_SPAN_DEG - 4f) {
                        drawTapeMoonMarker(
                            center = Offset(centerX + deltaDeg * pxPerDeg, markerLaneY),
                            moonColor = moonColor,
                            cutoutColor = surfaceColor,
                            isAboveHorizon = isMoonAboveHorizon,
                        )
                    }
                }

                if (qiblaBearingDegrees != null) {
                    val deltaDeg = DirectionUtils.shortestAngleDelta(animatedHeading, animatedQiblaAngle)
                    if (abs(deltaDeg) <= TAPE_HALF_SPAN_DEG - 4f) {
                        drawTapeQiblaMarker(
                            center = Offset(centerX + deltaDeg * pxPerDeg, markerLaneY),
                            baselineY = baselineY,
                            markerColor = resolvedQiblaColor,
                            isAligned = isFacingQibla,
                            kaabaBodyColor = onSurfaceColor,
                        )
                    }
                }

                if (lockedBearingDegrees != null) {
                    val deltaDeg = DirectionUtils.shortestAngleDelta(animatedHeading, animatedLockedAngle)
                    if (abs(deltaDeg) <= TAPE_HALF_SPAN_DEG - 4f) {
                        drawTapeLockedBearingMarker(
                            center = Offset(centerX + deltaDeg * pxPerDeg, markerLaneY),
                            baselineY = baselineY,
                            markerColor = lockedColor,
                        )
                    }
                }

                if (targetBearingDegrees != null) {
                    val deltaDeg = DirectionUtils.shortestAngleDelta(animatedHeading, animatedTargetAngle)
                    if (abs(deltaDeg) <= TAPE_HALF_SPAN_DEG - 4f) {
                        drawTapeTargetMarker(
                            center = Offset(centerX + deltaDeg * pxPerDeg, markerLaneY),
                            baselineY = baselineY,
                            markerColor = resolvedTargetColor,
                            isAligned = isFacingTarget,
                            fillColor = surfaceColor,
                        )
                    }
                }

                if (backtrackBearingDegrees != null) {
                    val deltaDeg = DirectionUtils.shortestAngleDelta(animatedHeading, animatedBacktrackAngle)
                    if (abs(deltaDeg) <= TAPE_HALF_SPAN_DEG - 4f) {
                        drawTapeBacktrackMarker(
                            center = Offset(centerX + deltaDeg * pxPerDeg, markerLaneY),
                            baselineY = baselineY,
                            markerColor = resolvedBacktrackColor,
                            isAligned = isFacingBacktrack,
                            fillColor = surfaceColor,
                        )
                    }
                }

                // Soft edge fades so scrolling scale transitions smoothly at both sides
                val fadeWidth = 28.dp.toPx()
                drawRect(
                    brush = Brush.horizontalGradient(
                        colors = listOf(surfaceColor, surfaceColor.copy(alpha = 0f)),
                        startX = 0f,
                        endX = fadeWidth,
                    ),
                    topLeft = Offset.Zero,
                    size = Size(fadeWidth, height),
                )
                drawRect(
                    brush = Brush.horizontalGradient(
                        colors = listOf(surfaceColor.copy(alpha = 0f), surfaceColor),
                        startX = width - fadeWidth,
                        endX = width,
                    ),
                    topLeft = Offset(width - fadeWidth, 0f),
                    size = Size(fadeWidth, height),
                )

                // Fixed top-center marker (triangle pointer + lubber hairline)
                val centerColor = when {
                    !isActive -> onSurfaceVariantColor
                    backtrackBearingDegrees != null && isFacingBacktrack -> resolvedBacktrackColor
                    targetBearingDegrees != null && isFacingTarget -> resolvedTargetColor
                    qiblaBearingDegrees != null && isFacingQibla -> resolvedQiblaColor
                    else -> primaryColor
                }
                val pointerHeight = 9.dp.toPx()
                val pointerHalfWidth = 6.dp.toPx()
                val pointerPath = Path().apply {
                    moveTo(centerX, pointerHeight)
                    lineTo(centerX - pointerHalfWidth, 0f)
                    lineTo(centerX + pointerHalfWidth, 0f)
                    close()
                }
                drawPath(path = pointerPath, color = centerColor)
                drawLine(
                    color = centerColor,
                    start = Offset(centerX, pointerHeight),
                    end = Offset(centerX, baselineY + 4.dp.toPx()),
                    strokeWidth = 2.dp.toPx(),
                    cap = StrokeCap.Round,
                )
            }
        }
    }
}

private fun DrawScope.drawTapeSunMarker(
    center: Offset,
    sunColor: Color,
    isAboveHorizon: Boolean,
) {
    val alpha = if (isAboveHorizon) 1f else 0.35f
    val color = sunColor.copy(alpha = alpha)
    val discRadius = 5.dp.toPx()
    val rayInner = discRadius + 1.8.dp.toPx()
    val rayOuter = discRadius + 4.dp.toPx()

    drawCircle(
        color = color.copy(alpha = alpha * 0.25f),
        radius = discRadius * 1.9f,
        center = center,
    )
    drawCircle(
        color = color,
        radius = discRadius,
        center = center,
    )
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

private fun DrawScope.drawTapeMoonMarker(
    center: Offset,
    moonColor: Color,
    cutoutColor: Color,
    isAboveHorizon: Boolean,
) {
    val alpha = if (isAboveHorizon) 1f else 0.35f
    val color = moonColor.copy(alpha = alpha)
    val radius = 6.5.dp.toPx()

    drawCircle(
        color = color.copy(alpha = alpha * 0.22f),
        radius = radius * 1.6f,
        center = center,
    )
    drawCircle(
        color = color,
        radius = radius,
        center = center,
    )
    drawCircle(
        color = cutoutColor,
        radius = radius * 0.8f,
        center = Offset(center.x + radius * 0.42f, center.y - radius * 0.2f),
    )
}

private fun DrawScope.drawTapeQiblaMarker(
    center: Offset,
    baselineY: Float,
    markerColor: Color,
    isAligned: Boolean,
    kaabaBodyColor: Color,
) {
    if (isAligned) {
        drawCircle(
            color = markerColor.copy(alpha = 0.24f),
            radius = 14.dp.toPx(),
            center = center,
        )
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
    drawRoundRect(
        color = kaabaBodyColor,
        topLeft = Offset(center.x - halfBox, center.y - halfBox),
        size = Size(boxSize, boxSize),
        cornerRadius = CornerRadius(2.dp.toPx(), 2.dp.toPx()),
    )
    drawRoundRect(
        color = markerColor,
        topLeft = Offset(center.x - halfBox, center.y - halfBox),
        size = Size(boxSize, boxSize),
        cornerRadius = CornerRadius(2.dp.toPx(), 2.dp.toPx()),
        style = Stroke(width = 1.6.dp.toPx()),
    )
    drawLine(
        color = markerColor,
        start = Offset(center.x - halfBox + 1.5.dp.toPx(), center.y - 1.dp.toPx()),
        end = Offset(center.x + halfBox - 1.5.dp.toPx(), center.y - 1.dp.toPx()),
        strokeWidth = 2.dp.toPx(),
    )
}

private fun DrawScope.drawTapeTargetMarker(
    center: Offset,
    baselineY: Float,
    markerColor: Color,
    isAligned: Boolean,
    fillColor: Color,
) {
    if (isAligned) {
        drawCircle(
            color = markerColor.copy(alpha = 0.24f),
            radius = 14.dp.toPx(),
            center = center,
        )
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
    drawCircle(
        color = markerColor,
        radius = ringRadius,
        center = center,
        style = Stroke(width = 2.dp.toPx()),
    )
    drawCircle(color = markerColor, radius = 2.4.dp.toPx(), center = center)
}

private fun DrawScope.drawTapeLockedBearingMarker(
    center: Offset,
    baselineY: Float,
    markerColor: Color,
) {
    drawLine(
        color = markerColor.copy(alpha = 0.75f),
        start = Offset(center.x, center.y + 5.dp.toPx()),
        end = Offset(center.x, baselineY),
        strokeWidth = 1.8.dp.toPx(),
        cap = StrokeCap.Round,
    )
    val halfD = 5.dp.toPx()
    val diamond = Path().apply {
        moveTo(center.x, center.y - halfD)
        lineTo(center.x + halfD, center.y)
        lineTo(center.x, center.y + halfD)
        lineTo(center.x - halfD, center.y)
        close()
    }
    drawPath(path = diamond, color = markerColor)
}

private fun DrawScope.drawTapeBacktrackMarker(
    center: Offset,
    baselineY: Float,
    markerColor: Color,
    isAligned: Boolean,
    fillColor: Color,
) {
    if (isAligned) {
        drawCircle(
            color = markerColor.copy(alpha = 0.25f),
            radius = 14.dp.toPx(),
            center = center,
        )
    }
    drawLine(
        color = markerColor.copy(alpha = if (isAligned) 0.95f else 0.65f),
        start = Offset(center.x, center.y + 6.5.dp.toPx()),
        end = Offset(center.x, baselineY),
        strokeWidth = if (isAligned) 2.2.dp.toPx() else 1.6.dp.toPx(),
        cap = StrokeCap.Round,
        pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 6f), 0f),
    )

    val ringRadius = 6.5.dp.toPx()
    drawCircle(color = fillColor, radius = ringRadius, center = center)
    drawCircle(
        color = markerColor,
        radius = ringRadius,
        center = center,
        style = Stroke(width = 2.dp.toPx()),
    )
    val chev = Path().apply {
        moveTo(center.x, center.y - 2.8.dp.toPx())
        lineTo(center.x + 2.8.dp.toPx(), center.y + 2.dp.toPx())
        lineTo(center.x, center.y + 0.5.dp.toPx())
        lineTo(center.x - 2.8.dp.toPx(), center.y + 2.dp.toPx())
        close()
    }
    drawPath(path = chev, color = markerColor)
}


