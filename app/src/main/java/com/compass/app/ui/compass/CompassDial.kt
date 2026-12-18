package com.compass.app.ui.compass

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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.compass.app.ui.theme.InterFontFamily
import com.compass.app.utils.DirectionUtils
import com.compass.app.utils.VastuZone

private const val DIAL_ROTATION_STIFFNESS = 3800f
private const val ANGLE_VISIBILITY_THRESHOLD = 0.05f

internal val DialLockedColor = Color(0xFF38BDF8)
internal val DialSunColor = Color(0xFFFBBF24)
internal val DialMoonColor = Color(0xFF93C5FD)
internal val DialDefaultBacktrackColor = Color(0xFFF59E0B)

@Composable
internal fun rememberUnwrappedAnimatedAngle(
    angleDegrees: Float?,
    label: String,
    stiffness: Float = Spring.StiffnessHigh,
    invertTarget: Boolean = false,
): Float {
    var hasInitialized by remember { mutableStateOf(false) }
    var unwrapped by remember { mutableFloatStateOf(0f) }
    if (angleDegrees != null && angleDegrees.isFinite()) {
        unwrapped = if (!hasInitialized) {
            hasInitialized = true
            DirectionUtils.normalizeAngle(angleDegrees)
        } else {
            DirectionUtils.unwrapAngle(unwrapped, angleDegrees)
        }
    }
    val animated by animateFloatAsState(
        targetValue = if (invertTarget) -unwrapped else unwrapped,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = stiffness,
        ),
        visibilityThreshold = ANGLE_VISIBILITY_THRESHOLD,
        label = label,
    )
    return animated
}

/**
 * Precision circular compass dial drawn with Compose Canvas.
 *
 * Rotates opposite to device heading so North always points to real North, and renders optional
 * Qibla, Sun, Moon, Sunrise/Sunset arc, Vastu sectors, Target, Locked bearing, and Backtrack markers.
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
    dishashoolCenterOnDialDegrees: Float? = null,
    dishashoolHalfSpanDegrees: Float = 45f,
) {
    val animatedDialRotation = rememberUnwrappedAnimatedAngle(
        angleDegrees = headingDegrees,
        label = "compass_dial_rotation",
        stiffness = DIAL_ROTATION_STIFFNESS,
        invertTarget = true,
    )
    val animatedQiblaAngle = rememberUnwrappedAnimatedAngle(qiblaBearingOnDialDegrees, "qibla_marker_angle")
    val animatedSunAngle = rememberUnwrappedAnimatedAngle(sunAzimuthOnDialDegrees, "sun_marker_angle")
    val animatedMoonAngle = rememberUnwrappedAnimatedAngle(moonAzimuthOnDialDegrees, "moon_marker_angle")
    val animatedTargetAngle = rememberUnwrappedAnimatedAngle(targetBearingOnDialDegrees, "target_marker_angle")
    val animatedBacktrackAngle = rememberUnwrappedAnimatedAngle(backtrackBearingOnDialDegrees, "backtrack_marker_angle")
    val animatedLockedAngle = rememberUnwrappedAnimatedAngle(lockedBearingDegrees, "locked_marker_angle")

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
        TextStyle(fontFamily = InterFontFamily, fontWeight = FontWeight.Bold, fontSize = 20.sp)
    }
    val degreeTextStyle = remember(onSurfaceVariantColor) {
        TextStyle(fontFamily = InterFontFamily, fontWeight = FontWeight.Medium, fontSize = 11.sp, fontFeatureSettings = "tnum")
    }
    val vastuTextStyle = remember {
        TextStyle(fontFamily = InterFontFamily, fontWeight = FontWeight.Bold, fontSize = 11.sp)
    }

    Box(
        modifier = modifier.semantics { contentDescription = contentDescriptionText },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val minDim = size.minDimension
            val center = Offset(size.width / 2f, size.height / 2f)
            val outerRadius = (minDim / 2f) - 16.dp.toPx()
            if (outerRadius <= 0f) return@Canvas

            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(surfaceVariantColor.copy(alpha = 0.55f), surfaceColor),
                    center = center,
                    radius = outerRadius,
                ),
                radius = outerRadius,
                center = center,
            )
            drawCircle(color = outlineColor, radius = outerRadius, center = center, style = Stroke(width = 1.5.dp.toPx()))
            drawCircle(color = outlineVariantColor, radius = outerRadius * 0.62f, center = center, style = Stroke(width = 1.dp.toPx()))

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

                if (dishashoolCenterOnDialDegrees != null) {
                    drawDishashoolSector(
                        center = center,
                        outerRadius = outerRadius,
                        centerAzimuthDeg = dishashoolCenterOnDialDegrees,
                        halfSpanDeg = dishashoolHalfSpanDegrees,
                        sectorColor = northMarkerColor,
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

                if (sunriseAzimuthOnDialDegrees != null && sunsetAzimuthOnDialDegrees != null) {
                    drawSunriseSunsetArcAndMarks(
                        center = center,
                        outerRadius = outerRadius,
                        sunriseAzimuth = sunriseAzimuthOnDialDegrees,
                        sunsetAzimuth = sunsetAzimuthOnDialDegrees,
                        solarNoonAzimuth = solarNoonAzimuthOnDialDegrees ?: 180f,
                    )
                }

                if (sunAzimuthOnDialDegrees != null) {
                    drawSunDialMarker(center, outerRadius, animatedSunAngle, DialSunColor, isSunAboveHorizon)
                }
                if (moonAzimuthOnDialDegrees != null) {
                    drawMoonDialMarker(center, outerRadius, animatedMoonAngle, DialMoonColor, surfaceColor, isMoonAboveHorizon)
                }
                if (qiblaBearingOnDialDegrees != null) {
                    drawQiblaDialMarker(center, outerRadius, animatedQiblaAngle, resolvedQiblaColor, isFacingQibla, onSurfaceColor, reusablePath)
                }
                if (lockedBearingDegrees != null) {
                    drawLockedBearingDialMarker(center, outerRadius, animatedLockedAngle, DialLockedColor, reusablePath)
                }
                if (targetBearingOnDialDegrees != null) {
                    drawTargetDialMarker(center, outerRadius, animatedTargetAngle, resolvedTargetColor, isFacingTarget, surfaceColor, reusablePath)
                }
                if (backtrackBearingOnDialDegrees != null) {
                    drawBacktrackDialMarker(center, outerRadius, animatedBacktrackAngle, resolvedBacktrackColor, isFacingBacktrack, surfaceColor, reusablePath)
                }
            }

            val crosshairRadius = outerRadius * 0.14f
            drawLine(outlineColor, Offset(center.x - crosshairRadius, center.y), Offset(center.x + crosshairRadius, center.y), 1.dp.toPx(), StrokeCap.Round)
            drawLine(outlineColor, Offset(center.x, center.y - crosshairRadius), Offset(center.x, center.y + crosshairRadius), 1.dp.toPx(), StrokeCap.Round)
            drawCircle(if (isActive) primaryColor else onSurfaceVariantColor, 4.dp.toPx(), center)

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
                path = reusablePath,
            )
        }
    }
}
