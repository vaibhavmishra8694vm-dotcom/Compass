package com.example.ui.components

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.luminance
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
import com.example.utils.VastuUtils
import com.example.utils.VastuZone
import kotlin.math.cos
import kotlin.math.sin

/**
 * Precision circular compass dial drawn with Compose Canvas.
 *
 * - Draws tick marks every 5° and bolder ticks + labels every 30°.
 * - Displays N, E, S, W cardinal points (with N emphasized in primary accent).
 * - Rotates opposite to the device heading so North on the dial always points to real North.
 * - Optionally renders Qibla, Sun, and Moon markers on the rotating dial ring with smooth
 *   wraparound-safe animation. Celestial markers dim when below the horizon.
 * - Keeps a fixed top-center marker indicating the current heading.
 */
@Composable
fun CompassDial(
    headingDegrees: Float,
    contentDescriptionText: String,
    modifier: Modifier = Modifier,
    isActive: Boolean = true,
    qiblaBearingOnDialDegrees: Float? = null,
    isFacingQibla: Boolean = false,
    qiblaMarkerColor: Color = Color.Unspecified,
    sunAzimuthOnDialDegrees: Float? = null,
    isSunAboveHorizon: Boolean = true,
    moonAzimuthOnDialDegrees: Float? = null,
    isMoonAboveHorizon: Boolean = true,
    targetBearingOnDialDegrees: Float? = null,
    isFacingTarget: Boolean = false,
    targetMarkerColor: Color = Color.Unspecified,
    backtrackBearingOnDialDegrees: Float? = null,
    isFacingBacktrack: Boolean = false,
    backtrackMarkerColor: Color = Color.Unspecified,
    lockedBearingDegrees: Float? = null,
    showVastuZones: Boolean = false,
    activeVastuZone: VastuZone? = null,
    sunriseAzimuthOnDialDegrees: Float? = null,
    sunsetAzimuthOnDialDegrees: Float? = null,
    solarNoonAzimuthOnDialDegrees: Float? = null,
) {
    // Unwrap heading continuously so crossing 359° -> 0° moves +1° instead of -359°
    var unwrappedHeading by remember { mutableFloatStateOf(headingDegrees) }
    unwrappedHeading = remember(headingDegrees) {
        DirectionUtils.unwrapAngle(unwrappedHeading, headingDegrees)
    }

    // Rotate opposite to device heading with a very short, stiff spring (<100 ms settle)
    // so the dial tracks the phone immediately without visible lag.
    val animatedDialRotation by animateFloatAsState(
        targetValue = -unwrappedHeading,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = 3800f,
        ),
        visibilityThreshold = 0.05f,
        label = "compass_dial_rotation",
    )

    // Unwrap and smoothly animate Qibla marker position on the dial (handles 359° -> 0° wraparound)
    val targetQibla = qiblaBearingOnDialDegrees ?: 0f
    var unwrappedQibla by remember { mutableFloatStateOf(targetQibla) }
    unwrappedQibla = remember(qiblaBearingOnDialDegrees) {
        if (qiblaBearingOnDialDegrees != null) {
            DirectionUtils.unwrapAngle(unwrappedQibla, qiblaBearingOnDialDegrees)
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
        label = "qibla_marker_angle",
    )

    // Unwrap and smoothly animate Sun marker azimuth
    val targetSun = sunAzimuthOnDialDegrees ?: 0f
    var unwrappedSun by remember { mutableFloatStateOf(targetSun) }
    unwrappedSun = remember(sunAzimuthOnDialDegrees) {
        if (sunAzimuthOnDialDegrees != null) {
            DirectionUtils.unwrapAngle(unwrappedSun, sunAzimuthOnDialDegrees)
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
        label = "sun_marker_angle",
    )

    // Unwrap and smoothly animate Moon marker azimuth
    val targetMoon = moonAzimuthOnDialDegrees ?: 0f
    var unwrappedMoon by remember { mutableFloatStateOf(targetMoon) }
    unwrappedMoon = remember(moonAzimuthOnDialDegrees) {
        if (moonAzimuthOnDialDegrees != null) {
            DirectionUtils.unwrapAngle(unwrappedMoon, moonAzimuthOnDialDegrees)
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
        label = "moon_marker_angle",
    )

    // Unwrap and smoothly animate Target waypoint marker bearing
    val targetWaypoint = targetBearingOnDialDegrees ?: 0f
    var unwrappedTarget by remember { mutableFloatStateOf(targetWaypoint) }
    unwrappedTarget = remember(targetBearingOnDialDegrees) {
        if (targetBearingOnDialDegrees != null) {
            DirectionUtils.unwrapAngle(unwrappedTarget, targetBearingOnDialDegrees)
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
        label = "target_marker_angle",
    )

    // Unwrap and smoothly animate Backtrack target breadcrumb bearing
    val targetBacktrack = backtrackBearingOnDialDegrees ?: 0f
    var unwrappedBacktrack by remember { mutableFloatStateOf(targetBacktrack) }
    unwrappedBacktrack = remember(backtrackBearingOnDialDegrees) {
        if (backtrackBearingOnDialDegrees != null) {
            DirectionUtils.unwrapAngle(unwrappedBacktrack, backtrackBearingOnDialDegrees)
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
        label = "backtrack_marker_angle",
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
        label = "locked_marker_angle",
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
            fontSize = 20.sp,
        )
    }
    val degreeTextStyle = remember(onSurfaceVariantColor) {
        TextStyle(
            fontFamily = InterFontFamily,
            fontWeight = FontWeight.Medium,
            fontSize = 11.sp,
            fontFeatureSettings = "tnum",
        )
    }
    val vastuTextStyle = remember {
        TextStyle(
            fontFamily = InterFontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 11.sp,
        )
    }

    Box(
        modifier = modifier.semantics {
            contentDescription = contentDescriptionText
        },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val minDim = size.minDimension
            val center = Offset(size.width / 2f, size.height / 2f)
            val markerReserve = 16.dp.toPx()
            val outerRadius = (minDim / 2f) - markerReserve

            if (outerRadius <= 0f) return@Canvas

            // Subtle radial dial plate background
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(surfaceVariantColor.copy(alpha = 0.55f), surfaceColor),
                    center = center,
                    radius = outerRadius,
                ),
                radius = outerRadius,
                center = center,
            )

            // Outer precision bezel ring
            drawCircle(
                color = outlineColor,
                radius = outerRadius,
                center = center,
                style = Stroke(width = 1.5.dp.toPx()),
            )

            // Inner reference circle
            drawCircle(
                color = outlineVariantColor,
                radius = outerRadius * 0.62f,
                center = center,
                style = Stroke(width = 1.dp.toPx()),
            )

            // Rotating dial face
            rotate(degrees = animatedDialRotation, pivot = center) {
                if (showVastuZones) {
                    drawVastuSectors(
                        center = center,
                        outerRadius = outerRadius,
                        activeZone = activeVastuZone,
                        textMeasurer = textMeasurer,
                        labelStyle = vastuTextStyle,
                        dividerColor = outlineVariantColor,
                        isDarkTheme = surfaceColor.luminance() < 0.5f,
                    )
                }

                drawDialTicksAndLabels(
                    center = center,
                    outerRadius = outerRadius,
                    textMeasurer = textMeasurer,
                    cardinalTextStyle = cardinalTextStyle,
                    degreeTextStyle = degreeTextStyle,
                    northColor = northMarkerColor,
                    majorTickColor = if (isActive) onSurfaceColor else onSurfaceVariantColor,
                    minorTickColor = outlineColor,
                    labelColor = if (isActive) onSurfaceColor else onSurfaceVariantColor,
                    subLabelColor = onSurfaceVariantColor,
                )

                // Draw sunrise/sunset arc and horizon marks when Sun/Moon mode is active
                if (sunriseAzimuthOnDialDegrees != null && sunsetAzimuthOnDialDegrees != null) {
                    drawSunriseSunsetArcAndMarks(
                        center = center,
                        outerRadius = outerRadius,
                        sunriseAzimuth = sunriseAzimuthOnDialDegrees,
                        sunsetAzimuth = sunsetAzimuthOnDialDegrees,
                        solarNoonAzimuth = solarNoonAzimuthOnDialDegrees ?: 180f,
                    )
                }

                // Draw Sun & Moon markers on the rotating dial ring when Sun/Moon mode is active
                if (sunAzimuthOnDialDegrees != null) {
                    drawSunDialMarker(
                        center = center,
                        outerRadius = outerRadius,
                        angleDegrees = animatedSunAngle,
                        sunColor = sunColor,
                        isAboveHorizon = isSunAboveHorizon,
                    )
                }

                if (moonAzimuthOnDialDegrees != null) {
                    drawMoonDialMarker(
                        center = center,
                        outerRadius = outerRadius,
                        angleDegrees = animatedMoonAngle,
                        moonColor = moonColor,
                        cutoutColor = surfaceColor,
                        isAboveHorizon = isMoonAboveHorizon,
                    )
                }

                // Draw Qibla marker on the rotating dial ring when Qibla mode is enabled
                if (qiblaBearingOnDialDegrees != null) {
                    drawQiblaDialMarker(
                        center = center,
                        outerRadius = outerRadius,
                        angleDegrees = animatedQiblaAngle,
                        markerColor = resolvedQiblaColor,
                        isAligned = isFacingQibla,
                        kaabaBodyColor = onSurfaceColor,
                    )
                }

                // Draw Locked bearing marker on the rotating dial ring
                if (lockedBearingDegrees != null) {
                    drawLockedBearingDialMarker(
                        center = center,
                        outerRadius = outerRadius,
                        angleDegrees = animatedLockedAngle,
                        markerColor = lockedColor,
                    )
                }

                // Draw Target waypoint marker on the rotating dial ring
                if (targetBearingOnDialDegrees != null) {
                    drawTargetDialMarker(
                        center = center,
                        outerRadius = outerRadius,
                        angleDegrees = animatedTargetAngle,
                        markerColor = resolvedTargetColor,
                        isAligned = isFacingTarget,
                        badgeFillColor = surfaceColor,
                    )
                }

                // Draw Backtrack breadcrumb marker on the rotating dial ring
                if (backtrackBearingOnDialDegrees != null) {
                    drawBacktrackDialMarker(
                        center = center,
                        outerRadius = outerRadius,
                        angleDegrees = animatedBacktrackAngle,
                        markerColor = resolvedBacktrackColor,
                        isAligned = isFacingBacktrack,
                        badgeFillColor = surfaceColor,
                    )
                }
            }

            // Static center crosshair and pivot dot
            val crosshairRadius = outerRadius * 0.14f
            drawLine(
                color = outlineColor,
                start = Offset(center.x - crosshairRadius, center.y),
                end = Offset(center.x + crosshairRadius, center.y),
                strokeWidth = 1.dp.toPx(),
                cap = StrokeCap.Round,
            )
            drawLine(
                color = outlineColor,
                start = Offset(center.x, center.y - crosshairRadius),
                end = Offset(center.x, center.y + crosshairRadius),
                strokeWidth = 1.dp.toPx(),
                cap = StrokeCap.Round,
            )
            drawCircle(
                color = if (isActive) primaryColor else onSurfaceVariantColor,
                radius = 4.dp.toPx(),
                center = center,
            )

            // Fixed top-center heading marker (lubber triangle + vertical hairline)
            drawTopCenterMarker(
                center = center,
                outerRadius = outerRadius,
                markerColor = when {
                    !isActive -> onSurfaceVariantColor
                    backtrackBearingOnDialDegrees != null && isFacingBacktrack -> resolvedBacktrackColor
                    targetBearingOnDialDegrees != null && isFacingTarget -> resolvedTargetColor
                    qiblaBearingOnDialDegrees != null && isFacingQibla -> resolvedQiblaColor
                    else -> primaryColor
                },
            )
        }
    }
}

private fun DrawScope.drawDialTicksAndLabels(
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

    // Draw ticks every 5 degrees around the full 360° circle
    for (angleDeg in 0 until 360 step 5) {
        val isMajor30 = angleDeg % 30 == 0
        val isCardinal = angleDeg % 90 == 0
        // 0° sits at top (-90° in standard Canvas trig coordinates)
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

        drawLine(
            color = tickColor,
            start = start,
            end = end,
            strokeWidth = strokeWidth,
            cap = StrokeCap.Round,
        )

        if (isCardinal) {
            val label = when (angleDeg) {
                0 -> "N"
                90 -> "E"
                180 -> "S"
                270 -> "W"
                else -> ""
            }
            val color = if (angleDeg == 0) northColor else labelColor
            val measured = textMeasurer.measure(
                text = label,
                style = cardinalTextStyle.copy(color = color),
            )
            val labelCenter = Offset(
                center.x + cardinalRadius * cosA,
                center.y + cardinalRadius * sinA,
            )
            // Keep cardinal letters aligned radially with the rotating dial
            rotate(degrees = angleDeg.toFloat(), pivot = labelCenter) {
                drawText(
                    textLayoutResult = measured,
                    topLeft = Offset(
                        labelCenter.x - measured.size.width / 2f,
                        labelCenter.y - measured.size.height / 2f,
                    ),
                )
            }
        } else if (isMajor30) {
            val measured = textMeasurer.measure(
                text = angleDeg.toString(),
                style = degreeTextStyle.copy(color = subLabelColor),
            )
            val labelCenter = Offset(
                center.x + degreeLabelRadius * cosA,
                center.y + degreeLabelRadius * sinA,
            )
            rotate(degrees = angleDeg.toFloat(), pivot = labelCenter) {
                drawText(
                    textLayoutResult = measured,
                    topLeft = Offset(
                        labelCenter.x - measured.size.width / 2f,
                        labelCenter.y - measured.size.height / 2f,
                    ),
                )
            }
        }
    }

    // Small North accent dot right above 'N' on the dial rim
    val northDotRadius = outerRadius - 2.dp.toPx()
    drawCircle(
        color = northColor,
        radius = 2.5.dp.toPx(),
        center = Offset(center.x, center.y - northDotRadius),
    )
}

/**
 * Draws the Sun marker on the dial ring; dims when the Sun is below the horizon.
 */
private fun DrawScope.drawSunDialMarker(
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

        drawCircle(
            color = color.copy(alpha = alpha * 0.25f),
            radius = discRadius * 2f,
            center = sunCenter,
        )
        drawCircle(
            color = color,
            radius = discRadius,
            center = sunCenter,
        )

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

/**
 * Draws a crescent Moon marker on the dial ring; dims when the Moon is below the horizon.
 */
private fun DrawScope.drawMoonDialMarker(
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

        drawCircle(
            color = color.copy(alpha = alpha * 0.22f),
            radius = radius * 1.6f,
            center = moonCenter,
        )
        drawCircle(
            color = color,
            radius = radius,
            center = moonCenter,
        )
        // Offset disc creates a clean crescent moon silhouette
        drawCircle(
            color = cutoutColor,
            radius = radius * 0.8f,
            center = Offset(moonCenter.x + radius * 0.42f, moonCenter.y - radius * 0.2f),
        )
    }
}

/**
 * Draws the Qibla bearing ray, directional chevron, and stylized Kaaba emblem on the dial ring.
 */
private fun DrawScope.drawQiblaDialMarker(
    center: Offset,
    outerRadius: Float,
    angleDegrees: Float,
    markerColor: Color,
    isAligned: Boolean,
    kaabaBodyColor: Color,
) {
    rotate(degrees = angleDegrees, pivot = center) {
        // Subtle radial guide line from center pivot toward the Qibla marker
        drawLine(
            color = markerColor.copy(alpha = if (isAligned) 0.85f else 0.45f),
            start = Offset(center.x, center.y - outerRadius * 0.16f),
            end = Offset(center.x, center.y - outerRadius * 0.62f),
            strokeWidth = if (isAligned) 2.5.dp.toPx() else 1.5.dp.toPx(),
            cap = StrokeCap.Round,
        )

        // Glowing alignment halo when within ±3° of Qibla
        val emblemCenterY = center.y - outerRadius * 0.72f
        if (isAligned) {
            drawCircle(
                color = markerColor.copy(alpha = 0.22f),
                radius = 15.dp.toPx(),
                center = Offset(center.x, emblemCenterY),
            )
        }

        // Stylized Kaaba square with horizontal Kiswah gold/green accent band
        val boxSize = 13.dp.toPx()
        val halfBox = boxSize / 2f
        drawRoundRect(
            color = kaabaBodyColor,
            topLeft = Offset(center.x - halfBox, emblemCenterY - halfBox),
            size = Size(boxSize, boxSize),
            cornerRadius = CornerRadius(2.dp.toPx(), 2.dp.toPx()),
        )
        drawRoundRect(
            color = markerColor,
            topLeft = Offset(center.x - halfBox, emblemCenterY - halfBox),
            size = Size(boxSize, boxSize),
            cornerRadius = CornerRadius(2.dp.toPx(), 2.dp.toPx()),
            style = Stroke(width = 1.6.dp.toPx()),
        )
        drawLine(
            color = markerColor,
            start = Offset(center.x - halfBox + 1.5.dp.toPx(), emblemCenterY - 1.dp.toPx()),
            end = Offset(center.x + halfBox - 1.5.dp.toPx(), emblemCenterY - 1.dp.toPx()),
            strokeWidth = 2.dp.toPx(),
        )

        // Outward pointer triangle on the outer bezel rim
        val arrowTipY = center.y - outerRadius + 1.dp.toPx()
        val arrowBaseY = center.y - outerRadius + 11.dp.toPx()
        val halfWidth = 5.5.dp.toPx()
        val arrowPath = Path().apply {
            moveTo(center.x, arrowTipY)
            lineTo(center.x - halfWidth, arrowBaseY)
            lineTo(center.x + halfWidth, arrowBaseY)
            close()
        }
        drawPath(path = arrowPath, color = markerColor)
    }
}

private fun DrawScope.drawTopCenterMarker(
    center: Offset,
    outerRadius: Float,
    markerColor: Color,
) {
    val tipY = center.y - outerRadius + 3.dp.toPx()
    val baseY = center.y - outerRadius - 10.dp.toPx()
    val halfWidth = 6.dp.toPx()

    val triangle = Path().apply {
        moveTo(center.x, tipY)
        lineTo(center.x - halfWidth, baseY)
        lineTo(center.x + halfWidth, baseY)
        close()
    }
    drawPath(path = triangle, color = markerColor)

    // Precision vertical lubber line crossing the outer bezel into the tick ring
    drawLine(
        color = markerColor,
        start = Offset(center.x, tipY),
        end = Offset(center.x, center.y - outerRadius + 24.dp.toPx()),
        strokeWidth = 2.dp.toPx(),
        cap = StrokeCap.Round,
    )
}

/**
 * Draws a Target waypoint crosshair badge, radial guide, and rim pointer on the rotating dial.
 */
private fun DrawScope.drawTargetDialMarker(
    center: Offset,
    outerRadius: Float,
    angleDegrees: Float,
    markerColor: Color,
    isAligned: Boolean,
    badgeFillColor: Color,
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
            drawCircle(
                color = markerColor.copy(alpha = 0.24f),
                radius = 15.dp.toPx(),
                center = reticleCenter,
            )
        }

        val ringRadius = 7.dp.toPx()
        drawCircle(
            color = badgeFillColor,
            radius = ringRadius,
            center = reticleCenter,
        )
        drawCircle(
            color = markerColor,
            radius = ringRadius,
            center = reticleCenter,
            style = Stroke(width = 2.dp.toPx()),
        )
        drawCircle(
            color = markerColor,
            radius = 2.6.dp.toPx(),
            center = reticleCenter,
        )

        val arrowTipY = center.y - outerRadius + 1.dp.toPx()
        val arrowBaseY = center.y - outerRadius + 11.dp.toPx()
        val halfWidth = 5.5.dp.toPx()
        val arrowPath = Path().apply {
            moveTo(center.x, arrowTipY)
            lineTo(center.x - halfWidth, arrowBaseY)
            lineTo(center.x + halfWidth, arrowBaseY)
            close()
        }
        drawPath(path = arrowPath, color = markerColor)
    }
}

/**
 * Draws the user's Locked Bearing radial line and rim notch on the rotating dial.
 */
private fun DrawScope.drawLockedBearingDialMarker(
    center: Offset,
    outerRadius: Float,
    angleDegrees: Float,
    markerColor: Color,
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
        val diamond = Path().apply {
            moveTo(center.x, diamondCenterY - halfD)
            lineTo(center.x + halfD, diamondCenterY)
            lineTo(center.x, diamondCenterY + halfD)
            lineTo(center.x - halfD, diamondCenterY)
            close()
        }
        drawPath(path = diamond, color = markerColor)
    }
}

/**
 * Draws 8 colored 45° Vastu zone sectors around the rotating dial ring with crisp dividers
 * and radially centered short labels (N, NE, E, SE, S, SW, W, NW).
 */
private fun DrawScope.drawVastuSectors(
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
        // Canvas 0° points East (3 o'clock); Compass 0° points North (12 o'clock)
        val canvasStart = compassStart - 90f

        // Subtle tint across outer tick zone
        drawArc(
            color = zoneColor.copy(alpha = if (isSelected) 0.16f else 0.07f),
            startAngle = canvasStart,
            sweepAngle = 45f,
            useCenter = true,
            topLeft = topLeftOuter,
            size = arcSizeOuter,
        )

        // Slightly richer inner ring band so zone colors and labels read effortlessly
        drawArc(
            color = zoneColor.copy(alpha = if (isSelected) 0.26f else 0.13f),
            startAngle = canvasStart,
            sweepAngle = 45f,
            useCenter = false,
            topLeft = topLeftBand,
            size = arcSizeBand,
            style = Stroke(width = bandThickness),
        )

        // Boundary radial divider at start of each 45° sector
        val boundaryRad = Math.toRadians((compassStart - 90f).toDouble())
        val bx = cos(boundaryRad).toFloat()
        val by = sin(boundaryRad).toFloat()
        drawLine(
            color = dividerColor.copy(alpha = 0.7f),
            start = Offset(center.x + sectorInnerRadius * bx, center.y + sectorInnerRadius * by),
            end = Offset(center.x + (outerRadius - 4.dp.toPx()) * bx, center.y + (outerRadius - 4.dp.toPx()) * by),
            strokeWidth = 1.dp.toPx(),
        )

        // Zone label placed in the mid-band
        val labelRad = Math.toRadians((zone.centerDegrees - 90f).toDouble())
        val labelCenter = Offset(
            center.x + bandMidRadius * cos(labelRad).toFloat(),
            center.y + bandMidRadius * sin(labelRad).toFloat(),
        )
        val measured = textMeasurer.measure(
            text = zone.shortLabel,
            style = labelStyle.copy(
                color = if (isSelected) zoneColor else zoneColor.copy(alpha = 0.85f),
            ),
        )
        rotate(degrees = zone.centerDegrees, pivot = labelCenter) {
            drawText(
                textLayoutResult = measured,
                topLeft = Offset(
                    labelCenter.x - measured.size.width / 2f,
                    labelCenter.y - measured.size.height / 2f,
                ),
            )
        }
    }

    drawCircle(
        color = dividerColor.copy(alpha = 0.6f),
        radius = sectorInnerRadius,
        center = center,
        style = Stroke(width = 1.dp.toPx()),
    )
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

/**
 * Draws the daytime solar azimuth arc from sunrise through solar noon to sunset along the
 * inner reference circle, plus subtle amber sunrise and coral sunset markers on the dial ring.
 */
private fun DrawScope.drawSunriseSunsetArcAndMarks(
    center: Offset,
    outerRadius: Float,
    sunriseAzimuth: Float,
    sunsetAzimuth: Float,
    solarNoonAzimuth: Float,
) {
    val arcRadius = outerRadius * 0.62f
    val sunriseColor = Color(0xFFF59E0B)
    val sunsetColor = Color(0xFFFB7185)

    // Determine exact sweep through solar noon so both Northern and Southern hemispheres trace daytime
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

    drawHorizonSunTick(
        center = center,
        outerRadius = outerRadius,
        azimuthDegrees = sunriseAzimuth,
        color = sunriseColor,
    )
    drawHorizonSunTick(
        center = center,
        outerRadius = outerRadius,
        azimuthDegrees = sunsetAzimuth,
        color = sunsetColor,
    )
}

private fun DrawScope.drawHorizonSunTick(
    center: Offset,
    outerRadius: Float,
    azimuthDegrees: Float,
    color: Color,
) {
    rotate(degrees = azimuthDegrees, pivot = center) {
        val tickInner = outerRadius * 0.58f
        val tickOuter = outerRadius * 0.67f
        drawLine(
            color = color.copy(alpha = 0.9f),
            start = Offset(center.x, center.y - tickInner),
            end = Offset(center.x, center.y - tickOuter),
            strokeWidth = 2.4.dp.toPx(),
            cap = StrokeCap.Round,
        )
        drawCircle(
            color = color,
            radius = 3.5.dp.toPx(),
            center = Offset(center.x, center.y - outerRadius * 0.62f),
        )
    }
}

/**
 * Draws the Backtrack target breadcrumb ray, node badge, and outer rim chevron on the dial.
 */
private fun DrawScope.drawBacktrackDialMarker(
    center: Offset,
    outerRadius: Float,
    angleDegrees: Float,
    markerColor: Color,
    isAligned: Boolean,
    badgeFillColor: Color,
) {
    rotate(degrees = angleDegrees, pivot = center) {
        drawLine(
            color = markerColor.copy(alpha = if (isAligned) 0.95f else 0.65f),
            start = Offset(center.x, center.y - outerRadius * 0.18f),
            end = Offset(center.x, center.y - outerRadius * 0.62f),
            strokeWidth = if (isAligned) 2.5.dp.toPx() else 1.8.dp.toPx(),
            cap = StrokeCap.Round,
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f), 0f),
        )

        val nodeCenter = Offset(center.x, center.y - outerRadius * 0.72f)
        if (isAligned) {
            drawCircle(
                color = markerColor.copy(alpha = 0.25f),
                radius = 15.dp.toPx(),
                center = nodeCenter,
            )
        }

        val radius = 7.dp.toPx()
        drawCircle(color = badgeFillColor, radius = radius, center = nodeCenter)
        drawCircle(
            color = markerColor,
            radius = radius,
            center = nodeCenter,
            style = Stroke(width = 2.dp.toPx()),
        )
        // Small forward chevron inside badge
        val chev = Path().apply {
            moveTo(nodeCenter.x, nodeCenter.y - 3.dp.toPx())
            lineTo(nodeCenter.x + 3.dp.toPx(), nodeCenter.y + 2.dp.toPx())
            lineTo(nodeCenter.x, nodeCenter.y + 0.5.dp.toPx())
            lineTo(nodeCenter.x - 3.dp.toPx(), nodeCenter.y + 2.dp.toPx())
            close()
        }
        drawPath(path = chev, color = markerColor)

        val arrowTipY = center.y - outerRadius + 1.dp.toPx()
        val arrowBaseY = center.y - outerRadius + 11.dp.toPx()
        val halfWidth = 5.5.dp.toPx()
        val arrowPath = Path().apply {
            moveTo(center.x, arrowTipY)
            lineTo(center.x - halfWidth, arrowBaseY)
            lineTo(center.x + halfWidth, arrowBaseY)
            close()
        }
        drawPath(path = arrowPath, color = markerColor)
    }
}



