package com.compass.app.ui.backtrack

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.compass.app.R
import com.compass.app.data.DistanceUnit
import com.compass.app.ui.theme.semanticGoodColors
import com.compass.app.ui.theme.semanticWarningColors
import com.compass.app.utils.BacktrackPoint
import com.compass.app.utils.Formatters
import kotlin.math.cos
import kotlin.math.hypot

private const val METERS_PER_DEG_LAT = 111_132.92
private const val METERS_PER_DEG_LON = 111_412.84
private const val MIN_COS_LAT = 0.05
private const val MIN_PLOT_RADIUS_METERS = 15f
private val USER_DOT_BLUE = Color(0xFF2563EB)

/**
 * Pure Compose Canvas trail preview with ZERO network or map-tile dependency.
 * Rotates the breadcrumb polyline by `-headingDegrees` around canvas center (heading-up view)
 * so "up" always matches where the phone is pointing.
 */
@Composable
fun BacktrackTrailPreviewCanvas(
    points: List<BacktrackPoint>,
    currentLatitude: Double?,
    currentLongitude: Double?,
    headingDegrees: Float?,
    targetIndex: Int?,
    hasArrived: Boolean,
    distanceUnit: DistanceUnit,
    isDarkTheme: Boolean,
    modifier: Modifier = Modifier,
) {
    val surfaceVariantColor = MaterialTheme.colorScheme.surfaceVariant
    val outlineColor = MaterialTheme.colorScheme.outlineVariant
    val primaryColor = MaterialTheme.colorScheme.primary
    val onSurfaceColor = MaterialTheme.colorScheme.onSurface
    val northColor = MaterialTheme.colorScheme.error
    val (_, goodFg) = semanticGoodColors(isDarkTheme)
    val (_, warnFg) = semanticWarningColors(isDarkTheme)

    val heading = headingDegrees ?: 0f

    // Reusable Path & PathEffect objects to avoid per-frame allocations inside Canvas
    val northTriPath = remember { Path() }
    val activeTrailPath = remember { Path() }
    val completedTrailPath = remember { Path() }
    val completedDashEffect = remember { PathEffect.dashPathEffect(floatArrayOf(8f, 8f), 0f) }
    val userGuideDashEffect = remember { PathEffect.dashPathEffect(floatArrayOf(10f, 8f), 0f) }

    val boundsInfo = remember(points, currentLatitude, currentLongitude) {
        if (points.isEmpty()) {
            null
        } else {
            val allLats = buildList {
                points.forEach { add(it.latitude) }
                if (currentLatitude != null && currentLongitude != null) add(currentLatitude)
            }
            val allLons = buildList {
                points.forEach { add(it.longitude) }
                if (currentLatitude != null && currentLongitude != null) add(currentLongitude)
            }
            val centerLat = (allLats.min() + allLats.max()) * 0.5
            val centerLon = (allLons.min() + allLons.max()) * 0.5
            val metersPerDegLon = METERS_PER_DEG_LON * cos(Math.toRadians(centerLat)).coerceAtLeast(MIN_COS_LAT)

            fun toLocalMeters(lat: Double, lon: Double): Pair<Float, Float> {
                val east = ((lon - centerLon) * metersPerDegLon).toFloat()
                val screenY = -((lat - centerLat) * METERS_PER_DEG_LAT).toFloat()
                return east to screenY
            }

            val projectedPts = points.map { toLocalMeters(it.latitude, it.longitude) }
            val userPt = if (currentLatitude != null && currentLongitude != null) {
                toLocalMeters(currentLatitude, currentLongitude)
            } else {
                null
            }
            val maxRadiusMeters = (projectedPts + listOfNotNull(userPt)).maxOfOrNull { (x, y) ->
                hypot(x.toDouble(), y.toDouble()).toFloat()
            }?.coerceAtLeast(MIN_PLOT_RADIUS_METERS) ?: MIN_PLOT_RADIUS_METERS

            Triple(projectedPts, userPt, maxRadiusMeters)
        }
    }

    val spanText = remember(boundsInfo, distanceUnit) {
        val radiusM = boundsInfo?.third ?: 20f
        Formatters.formatWaypointDistance((radiusM * 2f).toDouble(), distanceUnit)
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("backtrack_trail_preview_canvas"),
        shape = RoundedCornerShape(18.dp),
        color = surfaceVariantColor.copy(alpha = if (isDarkTheme) 0.7f else 0.85f),
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val center = Offset(size.width / 2f, size.height / 2f)
                val usableRadius = (size.minDimension / 2f) - 22.dp.toPx()
                if (usableRadius <= 0f) return@Canvas

                drawCircle(
                    color = outlineColor.copy(alpha = 0.4f),
                    radius = usableRadius,
                    center = center,
                    style = Stroke(width = 1.dp.toPx()),
                )
                drawCircle(
                    color = outlineColor.copy(alpha = 0.25f),
                    radius = usableRadius * 0.5f,
                    center = center,
                    style = Stroke(width = 1.dp.toPx()),
                )

                val data = boundsInfo ?: return@Canvas
                val (ptsMeters, userMeters, maxRadiusMeters) = data
                val scale = usableRadius / maxRadiusMeters

                rotate(degrees = -heading, pivot = center) {
                    val northTipY = center.y - usableRadius - 8.dp.toPx()
                    northTriPath.reset()
                    northTriPath.moveTo(center.x, northTipY)
                    northTriPath.lineTo(center.x - 4.5.dp.toPx(), northTipY + 8.dp.toPx())
                    northTriPath.lineTo(center.x + 4.5.dp.toPx(), northTipY + 8.dp.toPx())
                    northTriPath.close()
                    drawPath(path = northTriPath, color = northColor.copy(alpha = 0.85f))

                    val screenPoints = ptsMeters.map { (mx, my) ->
                        Offset(center.x + mx * scale, center.y + my * scale)
                    }

                    if (screenPoints.size >= 2) {
                        val splitIndex = targetIndex?.coerceIn(0, screenPoints.lastIndex) ?: screenPoints.lastIndex

                        if (splitIndex > 0) {
                            activeTrailPath.reset()
                            activeTrailPath.moveTo(screenPoints[0].x, screenPoints[0].y)
                            for (i in 1..splitIndex) {
                                activeTrailPath.lineTo(screenPoints[i].x, screenPoints[i].y)
                            }
                            drawPath(
                                path = activeTrailPath,
                                color = primaryColor,
                                style = Stroke(
                                    width = 3.2.dp.toPx(),
                                    cap = StrokeCap.Round,
                                    join = StrokeJoin.Round,
                                ),
                            )
                        }

                        if (splitIndex < screenPoints.lastIndex) {
                            completedTrailPath.reset()
                            completedTrailPath.moveTo(screenPoints[splitIndex].x, screenPoints[splitIndex].y)
                            for (i in (splitIndex + 1)..screenPoints.lastIndex) {
                                completedTrailPath.lineTo(screenPoints[i].x, screenPoints[i].y)
                            }
                            drawPath(
                                path = completedTrailPath,
                                color = onSurfaceColor.copy(alpha = 0.28f),
                                style = Stroke(
                                    width = 2.dp.toPx(),
                                    cap = StrokeCap.Round,
                                    pathEffect = completedDashEffect,
                                ),
                            )
                        }
                    }

                    screenPoints.forEachIndexed { idx, pt ->
                        if (idx == 0) return@forEachIndexed
                        val isPassed = targetIndex != null && idx > targetIndex
                        drawCircle(
                            color = if (isPassed) onSurfaceColor.copy(alpha = 0.35f) else primaryColor.copy(alpha = 0.7f),
                            radius = 2.6.dp.toPx(),
                            center = pt,
                        )
                    }

                    val startOffset = screenPoints.first()
                    drawCircle(
                        color = goodFg.copy(alpha = 0.25f),
                        radius = 10.dp.toPx(),
                        center = startOffset,
                    )
                    drawCircle(
                        color = goodFg,
                        radius = 5.5.dp.toPx(),
                        center = startOffset,
                    )

                    if (targetIndex != null && targetIndex in screenPoints.indices && !hasArrived) {
                        val targetOffset = screenPoints[targetIndex]
                        drawCircle(
                            color = warnFg.copy(alpha = 0.28f),
                            radius = 11.dp.toPx(),
                            center = targetOffset,
                        )
                        drawCircle(
                            color = warnFg,
                            radius = 6.dp.toPx(),
                            center = targetOffset,
                            style = Stroke(width = 2.2.dp.toPx()),
                        )
                    }

                    if (userMeters != null) {
                        val userOffset = Offset(
                            center.x + userMeters.first * scale,
                            center.y + userMeters.second * scale,
                        )
                        if (targetIndex != null && targetIndex in screenPoints.indices && !hasArrived) {
                            drawLine(
                                color = warnFg.copy(alpha = 0.7f),
                                start = userOffset,
                                end = screenPoints[targetIndex],
                                strokeWidth = 1.6.dp.toPx(),
                                pathEffect = userGuideDashEffect,
                            )
                        }
                        drawCircle(
                            color = Color.White,
                            radius = 6.dp.toPx(),
                            center = userOffset,
                        )
                        drawCircle(
                            color = USER_DOT_BLUE,
                            radius = 4.2.dp.toPx(),
                            center = userOffset,
                        )
                    }
                }
            }

            Row(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                LegendDot(color = goodFg, label = stringResource(R.string.backtrack_preview_legend_start))
                LegendDot(color = warnFg, label = stringResource(R.string.backtrack_preview_legend_target))
                LegendDot(color = USER_DOT_BLUE, label = stringResource(R.string.backtrack_preview_legend_you))
            }

            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.88f),
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(8.dp),
            ) {
                Text(
                    text = spanText,
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                )
            }
        }
    }
}

@Composable
private fun LegendDot(
    color: Color,
    label: String,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Box(
            modifier = Modifier
                .size(7.dp)
                .clip(CircleShape)
                .background(color),
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
