package com.compass.app.ui.ar

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.compass.app.R
import com.compass.app.sensors.roundedDegrees
import com.compass.app.ui.theme.AccuracyGoodDark
import com.compass.app.ui.theme.DarkPrimary
import com.compass.app.ui.theme.InterFontFamily
import com.compass.app.utils.ArProjectionUtils
import com.compass.app.utils.DirectionUtils
import com.compass.app.utils.OffscreenDirection
import com.compass.app.utils.SkyCameraBasisEnu
import kotlin.math.abs

/**
 * Hourly solar sample used to draw the celestial sun-path arc over the AR camera preview.
 */
@Immutable
data class ArSunArcSample(
    val azimuthOnDialDegrees: Float,
    val altitudeDegrees: Float,
    val hourLabel: String,
)

/**
 * Spatial AR marker rendered either at its projected viewport (x, y) or as a side-edge turn arrow.
 */
@Immutable
data class ArMarkerItem(
    val id: String,
    val label: String,
    val subtitle: String?,
    val bearingOnDialDegrees: Float,
    val altitudeDegrees: Float?,
    val color: Color,
    val icon: ImageVector,
    val isAligned: Boolean = false,
    val accessibilityLabel: String? = null,
)

/**
 * Exact viewport pin coordinates for an in-view celestial body so the marker ring frames the
 * actual Sun/Moon center without obscuring it behind a text pill.
 */
@Immutable
internal data class ArProjectedPin(
    val xPx: Float,
    val yPx: Float,
    val color: Color,
    val isAligned: Boolean,
)

@Composable
internal fun ArHudCanvasLayer(
    headingDegrees: Float?,
    cameraPitchDegrees: Float,
    cameraRollDegrees: Float = 0f,
    activeBasisEnu: SkyCameraBasisEnu? = null,
    horizontalFovDegrees: Float,
    verticalFovDegrees: Float,
    sunArcSamples: List<ArSunArcSample>,
    targetPins: List<ArProjectedPin> = emptyList(),
    topSafePx: Float,
    bottomSafePx: Float,
    reticleColor: Color,
) {
    val textMeasurer = rememberTextMeasurer()
    val hourTextStyle = remember {
        TextStyle(
            fontFamily = InterFontFamily,
            fontWeight = FontWeight.SemiBold,
            fontSize = 10.sp,
            fontFeatureSettings = "tnum",
            color = Color(0xFFFDE68A),
        )
    }
    val reusableArcPath = remember { Path() }
    val reusableDashEffect = remember { PathEffect.dashPathEffect(floatArrayOf(12f, 10f), 0f) }

    Canvas(modifier = Modifier.fillMaxSize()) {
        drawRect(
            brush = Brush.verticalGradient(
                colors = listOf(Color.Black.copy(alpha = 0.62f), Color.Transparent),
                startY = 0f,
                endY = size.height * 0.34f,
            ),
        )
        drawRect(
            brush = Brush.verticalGradient(
                colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.62f)),
                startY = size.height * 0.68f,
                endY = size.height,
            ),
        )

        if (headingDegrees != null && sunArcSamples.size >= 2) {
            val sunArcColor = Color(0xFFFBBF24)
            reusableArcPath.reset()
            var hasOpenSegment = false
            var previousX = 0f

            for (sample in sunArcSamples) {
                val proj = if (activeBasisEnu != null) {
                    ArProjectionUtils.projectEnuRectilinear(
                        targetBearingDegrees = sample.azimuthOnDialDegrees,
                        targetAltitudeDegrees = sample.altitudeDegrees,
                        basis = activeBasisEnu,
                        horizontalFovDegrees = horizontalFovDegrees,
                        verticalFovDegrees = verticalFovDegrees,
                        viewportWidthPx = size.width,
                        viewportHeightPx = size.height,
                    )
                } else {
                    ArProjectionUtils.projectRectilinearSpherical(
                        targetBearingDegrees = sample.azimuthOnDialDegrees,
                        targetAltitudeDegrees = sample.altitudeDegrees,
                        headingDegrees = headingDegrees,
                        cameraPitchDegrees = cameraPitchDegrees,
                        cameraRollDegrees = cameraRollDegrees,
                        horizontalFovDegrees = horizontalFovDegrees,
                        verticalFovDegrees = verticalFovDegrees,
                        viewportWidthPx = size.width,
                        viewportHeightPx = size.height,
                    )
                }
                val jumpTooWide = hasOpenSegment && abs(proj.horizontal.xPx - previousX) > size.width * 0.7f
                val inExtendedBounds = abs(proj.horizontal.signedDeltaDegrees) <= 85f &&
                    proj.normalizedY in -0.5f..1.5f &&
                    sample.altitudeDegrees > -5f

                if (inExtendedBounds) {
                    val clampedY = proj.yPx.coerceIn(16.dp.toPx(), size.height - 16.dp.toPx())
                    if (!hasOpenSegment || jumpTooWide) {
                        reusableArcPath.moveTo(proj.horizontal.xPx, clampedY)
                        hasOpenSegment = true
                    } else {
                        reusableArcPath.lineTo(proj.horizontal.xPx, clampedY)
                    }
                    previousX = proj.horizontal.xPx

                    if (proj.horizontal.isOnScreen && proj.yPx in topSafePx..bottomSafePx) {
                        drawCircle(
                            color = sunArcColor.copy(alpha = 0.85f),
                            radius = 3.5.dp.toPx(),
                            center = Offset(proj.horizontal.xPx, proj.yPx),
                        )
                        val measured = textMeasurer.measure(
                            text = sample.hourLabel,
                            style = hourTextStyle,
                        )
                        drawText(
                            textLayoutResult = measured,
                            topLeft = Offset(
                                proj.horizontal.xPx - measured.size.width / 2f,
                                (proj.yPx - measured.size.height - 6.dp.toPx()).coerceAtLeast(topSafePx - 14.dp.toPx()),
                            ),
                        )
                    }
                } else {
                    hasOpenSegment = false
                }
            }

            drawPath(
                path = reusableArcPath,
                color = sunArcColor.copy(alpha = 0.65f),
                style = Stroke(
                    width = 2.dp.toPx(),
                    cap = StrokeCap.Round,
                    pathEffect = reusableDashEffect,
                ),
            )
        }

        for (pin in targetPins) {
            val center = Offset(pin.xPx, pin.yPx)
            val pinRadius = if (pin.isAligned) 17.dp.toPx() else 14.dp.toPx()
            drawCircle(
                color = Color.Black.copy(alpha = 0.55f),
                radius = pinRadius,
                center = center,
                style = Stroke(width = 3.8.dp.toPx()),
            )
            drawCircle(
                color = pin.color.copy(alpha = 0.95f),
                radius = pinRadius,
                center = center,
                style = Stroke(width = if (pin.isAligned) 2.2.dp.toPx() else 1.8.dp.toPx()),
            )
            drawCircle(
                color = Color.Black.copy(alpha = 0.55f),
                radius = 4.dp.toPx(),
                center = center,
            )
            drawCircle(
                color = pin.color,
                radius = 2.4.dp.toPx(),
                center = center,
            )
        }

        val cx = size.width / 2f
        val cy = size.height / 2f
        val outerR = 18.dp.toPx()
        val innerGap = 6.dp.toPx()
        val tickLen = 26.dp.toPx()

        drawCircle(
            color = Color.Black.copy(alpha = 0.45f),
            radius = outerR,
            center = Offset(cx, cy),
            style = Stroke(width = 3.dp.toPx()),
        )
        drawCircle(
            color = reticleColor.copy(alpha = 0.9f),
            radius = outerR,
            center = Offset(cx, cy),
            style = Stroke(width = 1.6.dp.toPx()),
        )
        drawCircle(
            color = reticleColor,
            radius = 2.5.dp.toPx(),
            center = Offset(cx, cy),
        )

        drawCrosshairArm(Offset(cx - tickLen, cy), Offset(cx - innerGap, cy), reticleColor)
        drawCrosshairArm(Offset(cx + innerGap, cy), Offset(cx + tickLen, cy), reticleColor)
        drawCrosshairArm(Offset(cx, cy - tickLen), Offset(cx, cy - innerGap), reticleColor)
        drawCrosshairArm(Offset(cx, cy + innerGap), Offset(cx, cy + tickLen), reticleColor)
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawCrosshairArm(
    start: Offset,
    end: Offset,
    reticleColor: Color,
) {
    drawLine(
        color = Color.Black.copy(alpha = 0.45f),
        start = start,
        end = end,
        strokeWidth = 3.2.dp.toPx(),
        cap = StrokeCap.Round,
    )
    drawLine(
        color = reticleColor.copy(alpha = 0.92f),
        start = start,
        end = end,
        strokeWidth = 1.6.dp.toPx(),
        cap = StrokeCap.Round,
    )
}

@Composable
internal fun ArHeadingPill(
    headingDegrees: Float?,
    isTrueNorthActive: Boolean,
    isAligned: Boolean,
) {
    val accent = if (isAligned) AccuracyGoodDark else Color.White

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = Color.Black.copy(alpha = 0.62f),
        border = BorderStroke(
            width = 1.dp,
            color = if (isAligned) AccuracyGoodDark else Color.White.copy(alpha = 0.25f),
        ),
        modifier = Modifier
            .semantics(mergeDescendants = true) {}
            .testTag("ar_heading_pill"),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (headingDegrees != null) {
                val deg = headingDegrees.roundedDegrees()
                val dir = DirectionUtils.getCardinalDirection(headingDegrees)
                Text(
                    text = stringResource(R.string.heading_degrees_format, deg),
                    style = MaterialTheme.typography.headlineMedium.copy(
                        fontFamily = InterFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontFeatureSettings = "tnum",
                    ),
                    color = accent,
                    modifier = Modifier.testTag("ar_heading_degrees_text"),
                )
                Text(
                    text = dir,
                    style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                    color = DarkPrimary,
                    modifier = Modifier.testTag("ar_cardinal_text"),
                )
                Text(
                    text = if (isTrueNorthActive) {
                        stringResource(R.string.north_mode_true)
                    } else {
                        stringResource(R.string.north_mode_magnetic)
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White.copy(alpha = 0.85f),
                    maxLines = 1,
                )
            } else {
                Text(
                    text = stringResource(R.string.waiting_for_sensor_title),
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.White,
                )
            }
        }
    }
}

@Composable
internal fun ArOnScreenMarkerBadge(
    item: ArMarkerItem,
    modifier: Modifier = Modifier,
) {
    val badgeDescription = item.accessibilityLabel ?: if (!item.subtitle.isNullOrBlank()) {
        stringResource(R.string.ar_marker_with_subtitle_description, item.label, item.subtitle)
    } else {
        stringResource(R.string.ar_marker_content_description, item.label)
    }

    Surface(
        modifier = modifier.semantics(mergeDescendants = true) {
            contentDescription = badgeDescription
        },
        shape = RoundedCornerShape(16.dp),
        color = Color.Black.copy(alpha = 0.74f),
        border = BorderStroke(
            width = if (item.isAligned) 2.dp else 1.2.dp,
            color = item.color,
        ),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(
                imageVector = item.icon,
                contentDescription = null,
                tint = item.color,
                modifier = Modifier.size(16.dp),
            )
            Column {
                Text(
                    text = item.label,
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (!item.subtitle.isNullOrBlank()) {
                    Text(
                        text = item.subtitle,
                        style = MaterialTheme.typography.labelSmall,
                        color = item.color,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

@Composable
internal fun ArEdgeArrowPill(
    item: ArMarkerItem,
    direction: OffscreenDirection,
    deltaDegrees: Int,
) {
    val arrowDescription = item.accessibilityLabel ?: if (direction == OffscreenDirection.LEFT) {
        stringResource(R.string.ar_edge_arrow_left_description, deltaDegrees, item.label)
    } else {
        stringResource(R.string.ar_edge_arrow_right_description, deltaDegrees, item.label)
    }

    Surface(
        shape = CircleShape,
        color = Color.Black.copy(alpha = 0.72f),
        border = BorderStroke(1.dp, item.color.copy(alpha = 0.85f)),
        modifier = Modifier
            .semantics(mergeDescendants = true) {
                contentDescription = arrowDescription
            }
            .testTag("ar_edge_${direction.name.lowercase()}_${item.id}"),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            if (direction == OffscreenDirection.LEFT) {
                Icon(
                    imageVector = Icons.AutoMirrored.Outlined.KeyboardArrowLeft,
                    contentDescription = null,
                    tint = item.color,
                    modifier = Modifier.size(16.dp),
                )
            }
            Icon(
                imageVector = item.icon,
                contentDescription = null,
                tint = item.color,
                modifier = Modifier.size(14.dp),
            )
            Text(
                text = "${item.label} ${deltaDegrees}°",
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                color = Color.White,
                maxLines = 1,
            )
            if (direction == OffscreenDirection.RIGHT) {
                Icon(
                    imageVector = Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                    contentDescription = null,
                    tint = item.color,
                    modifier = Modifier.size(16.dp),
                )
            }
        }
    }
}
