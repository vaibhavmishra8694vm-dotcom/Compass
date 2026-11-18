package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Mosque
import androidx.compose.material.icons.outlined.MyLocation
import androidx.compose.material.icons.outlined.WbSunny
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.sensors.roundedDegrees
import com.example.ui.theme.AccuracyGoodDark
import com.example.ui.theme.DarkPrimary
import com.example.ui.theme.InterFontFamily
import com.example.utils.ArProjectionUtils
import com.example.utils.DirectionUtils
import com.example.utils.OffscreenDirection
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Hourly solar sample used to draw the celestial sun-path arc over the AR camera preview.
 */
data class ArSunArcSample(
    val azimuthOnDialDegrees: Float,
    val altitudeDegrees: Float,
    val hourLabel: String,
)

/**
 * Spatial AR marker rendered either at its projected viewport (x, y) or as a side-edge turn arrow.
 */
data class ArMarkerItem(
    val id: String,
    val label: String,
    val subtitle: String?,
    val bearingOnDialDegrees: Float,
    val altitudeDegrees: Float?,
    val color: Color,
    val icon: ImageVector,
    val isAligned: Boolean = false,
)

/**
 * Full-screen AR HUD drawn over the CameraX preview:
 * - Top horizontal compass tape + large degree/cardinal readout
 * - Center crosshair reticle (accented green when aligned with Target/Qibla)
 * - Optional hourly Sun path arc when Sun/Moon & location are active
 * - Horizontally positioned markers for Qibla, Sun, Moon, and Selected Waypoint
 * - Left/Right off-screen directional edge arrows when markers sit outside the camera FOV
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ArOverlayHud(
    headingDegrees: Float?,
    cameraPitchDegrees: Float,
    horizontalFovDegrees: Float,
    verticalFovDegrees: Float,
    isTrueNorthActive: Boolean,
    isQiblaEnabled: Boolean,
    isSunMoonEnabled: Boolean,
    qiblaBearingOnDialDegrees: Float?,
    isFacingQibla: Boolean,
    qiblaMarkerColor: Color,
    sunAzimuthOnDialDegrees: Float?,
    isSunAboveHorizon: Boolean,
    moonAzimuthOnDialDegrees: Float?,
    isMoonAboveHorizon: Boolean,
    targetBearingOnDialDegrees: Float?,
    isFacingTarget: Boolean,
    targetMarkerColor: Color,
    backtrackBearingOnDialDegrees: Float? = null,
    isFacingBacktrack: Boolean = false,
    backtrackMarkerColor: Color = Color.Unspecified,
    lockedBearingDegrees: Float?,
    markers: List<ArMarkerItem>,
    sunArcSamples: List<ArSunArcSample>,
    needsLocationForOverlays: Boolean,
    onToggleQibla: () -> Unit,
    onToggleSunMoon: () -> Unit,
    onRequestLocation: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current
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

    BoxWithConstraints(
        modifier = modifier.fillMaxSize(),
    ) {
        val widthPx = with(density) { maxWidth.toPx() }
        val heightPx = with(density) { maxHeight.toPx() }
        val topSafePx = with(density) { 210.dp.toPx() }
        val bottomSafePx = (heightPx - with(density) { 125.dp.toPx() }).coerceAtLeast(topSafePx + 40f)
        val centerBandY = ((topSafePx + bottomSafePx) * 0.5f).coerceIn(topSafePx, bottomSafePx)

        val anyAligned = isFacingQibla || isFacingTarget || isFacingBacktrack
        val reticleColor = if (anyAligned) AccuracyGoodDark else Color.White

        // Edge scrims so white HUD typography remains high-contrast against bright sky or foliage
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

            // Draw hourly Sun Path Arc when Sun/Moon overlay is enabled and heading is active
            if (headingDegrees != null && sunArcSamples.size >= 2) {
                val sunArcColor = Color(0xFFFBBF24)
                val arcPath = Path()
                var hasOpenSegment = false
                var previousX = 0f

                for (sample in sunArcSamples) {
                    val proj = ArProjectionUtils.projectSphericalPoint(
                        targetBearingDegrees = sample.azimuthOnDialDegrees,
                        targetAltitudeDegrees = sample.altitudeDegrees,
                        headingDegrees = headingDegrees,
                        cameraPitchDegrees = cameraPitchDegrees,
                        horizontalFovDegrees = horizontalFovDegrees,
                        verticalFovDegrees = verticalFovDegrees,
                        viewportWidthPx = size.width,
                        viewportHeightPx = size.height,
                    )
                    // Connect smoothly across segments within extended viewport bounds (avoid wrapping across screen)
                    val jumpTooWide = hasOpenSegment && abs(proj.horizontal.xPx - previousX) > size.width * 0.7f
                    val inExtendedBounds = abs(proj.horizontal.signedDeltaDegrees) <= 85f &&
                        sample.altitudeDegrees > -5f

                    if (inExtendedBounds) {
                        val clampedY = proj.yPx.coerceIn(16.dp.toPx(), size.height - 16.dp.toPx())
                        if (!hasOpenSegment || jumpTooWide) {
                            arcPath.moveTo(proj.horizontal.xPx, clampedY)
                            hasOpenSegment = true
                        } else {
                            arcPath.lineTo(proj.horizontal.xPx, clampedY)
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
                    path = arcPath,
                    color = sunArcColor.copy(alpha = 0.65f),
                    style = Stroke(
                        width = 2.dp.toPx(),
                        cap = StrokeCap.Round,
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 10f), 0f),
                    ),
                )
            }

            // Center precision crosshair reticle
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
            // Left, right, top, bottom crosshair ticks
            val arms = listOf(
                Offset(cx - tickLen, cy) to Offset(cx - innerGap, cy),
                Offset(cx + innerGap, cy) to Offset(cx + tickLen, cy),
                Offset(cx, cy - tickLen) to Offset(cx, cy - innerGap),
                Offset(cx, cy + innerGap) to Offset(cx, cy + tickLen),
            )
            for ((start, end) in arms) {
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
        }

        // Top HUD: Horizontal Compass Tape + Large Heading & Cardinal Readout
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.TopCenter)
                .padding(horizontal = 16.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            CompassTape(
                headingDegrees = headingDegrees ?: 0f,
                contentDescriptionText = if (headingDegrees != null) {
                    stringResource(
                        R.string.compass_tape_description,
                        headingDegrees.roundedDegrees(),
                        DirectionUtils.getCardinalFullName(headingDegrees),
                    )
                } else {
                    stringResource(R.string.waiting_for_sensor_title)
                },
                isActive = headingDegrees != null,
                qiblaBearingDegrees = qiblaBearingOnDialDegrees,
                isFacingQibla = isFacingQibla,
                qiblaMarkerColor = qiblaMarkerColor,
                sunAzimuthDegrees = sunAzimuthOnDialDegrees,
                isSunAboveHorizon = isSunAboveHorizon,
                moonAzimuthDegrees = moonAzimuthOnDialDegrees,
                isMoonAboveHorizon = isMoonAboveHorizon,
                targetBearingDegrees = targetBearingOnDialDegrees,
                isFacingTarget = isFacingTarget,
                targetMarkerColor = targetMarkerColor,
                backtrackBearingDegrees = backtrackBearingOnDialDegrees,
                isFacingBacktrack = isFacingBacktrack,
                backtrackMarkerColor = backtrackMarkerColor,
                lockedBearingDegrees = lockedBearingDegrees,
                modifier = Modifier.testTag("ar_compass_tape"),
            )

            Spacer(modifier = Modifier.height(8.dp))

            ArHeadingPill(
                headingDegrees = headingDegrees,
                isTrueNorthActive = isTrueNorthActive,
                isAligned = anyAligned,
            )
        }

        // Spatial On-Screen AR Markers & Off-Screen Edge Arrows
        if (headingDegrees != null && markers.isNotEmpty() && widthPx > 0f && heightPx > 0f) {
            val projected = remember(
                markers,
                headingDegrees,
                cameraPitchDegrees,
                horizontalFovDegrees,
                verticalFovDegrees,
                widthPx,
                heightPx,
            ) {
                markers.map { item ->
                    val proj = ArProjectionUtils.projectSphericalPoint(
                        targetBearingDegrees = item.bearingOnDialDegrees,
                        targetAltitudeDegrees = item.altitudeDegrees ?: 0f,
                        headingDegrees = headingDegrees,
                        cameraPitchDegrees = cameraPitchDegrees,
                        horizontalFovDegrees = horizontalFovDegrees,
                        verticalFovDegrees = verticalFovDegrees,
                        viewportWidthPx = widthPx,
                        viewportHeightPx = heightPx,
                    )
                    item to proj
                }
            }

            // Render on-screen markers positioned at exact projected horizontal X
            val onScreen = projected.filter { it.second.horizontal.isOnScreen }
            onScreen.forEachIndexed { index, (item, proj) ->
                var badgeWidthPx by remember(item.id) { mutableIntStateOf(0) }
                val rawX = proj.horizontal.xPx - badgeWidthPx / 2f
                val clampedX = rawX.roundToInt().coerceIn(8, (widthPx.roundToInt() - badgeWidthPx - 8).coerceAtLeast(8))
                val targetY = if (item.altitudeDegrees != null) {
                    proj.yPx.coerceIn(topSafePx, bottomSafePx)
                } else {
                    // Ground targets float cleanly near the horizon band with slight index stagger if co-located
                    val stagger = ((index % 3) - 1) * with(density) { 46.dp.toPx() }
                    (centerBandY + stagger).coerceIn(topSafePx, bottomSafePx)
                }

                ArOnScreenMarkerBadge(
                    item = item,
                    modifier = Modifier
                        .onSizeChanged { badgeWidthPx = it.width }
                        .offset {
                            IntOffset(
                                x = clampedX,
                                y = targetY.roundToInt(),
                            )
                        }
                        .testTag("ar_marker_${item.id}"),
                )
            }

            // Render off-screen left & right directional edge arrows stacked cleanly on each side
            val leftOffscreen = projected.filter {
                it.second.horizontal.offscreenDirection == OffscreenDirection.LEFT
            }
            if (leftOffscreen.isNotEmpty()) {
                Column(
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .padding(start = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    horizontalAlignment = Alignment.Start,
                ) {
                    leftOffscreen.forEach { (item, proj) ->
                        ArEdgeArrowPill(
                            item = item,
                            direction = OffscreenDirection.LEFT,
                            deltaDegrees = abs(proj.horizontal.signedDeltaDegrees).roundToInt(),
                        )
                    }
                }
            }

            val rightOffscreen = projected.filter {
                it.second.horizontal.offscreenDirection == OffscreenDirection.RIGHT
            }
            if (rightOffscreen.isNotEmpty()) {
                Column(
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .padding(end = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    horizontalAlignment = Alignment.End,
                ) {
                    rightOffscreen.forEach { (item, proj) ->
                        ArEdgeArrowPill(
                            item = item,
                            direction = OffscreenDirection.RIGHT,
                            deltaDegrees = abs(proj.horizontal.signedDeltaDegrees).roundToInt(),
                        )
                    }
                }
            }
        }

        // Bottom HUD controls (Qibla / Sun-Moon toggles + GPS shortcut when needed)
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (needsLocationForOverlays) {
                Surface(
                    onClick = onRequestLocation,
                    shape = CircleShape,
                    color = Color.Black.copy(alpha = 0.7f),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.25f)),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("ar_enable_gps_pill"),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.MyLocation,
                            contentDescription = null,
                            tint = DarkPrimary,
                            modifier = Modifier.size(16.dp),
                        )
                        Text(
                            text = stringResource(R.string.ar_enable_gps_pill),
                            style = MaterialTheme.typography.labelMedium,
                            color = Color.White,
                        )
                    }
                }
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                FilterChip(
                    selected = isQiblaEnabled,
                    onClick = onToggleQibla,
                    label = { Text(text = stringResource(R.string.qibla_toggle_label)) },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Outlined.Mosque,
                            contentDescription = null,
                            modifier = Modifier.size(17.dp),
                        )
                    },
                    shape = CircleShape,
                    colors = FilterChipDefaults.filterChipColors(
                        containerColor = Color.Black.copy(alpha = 0.58f),
                        labelColor = Color.White,
                        iconColor = Color.White,
                        selectedContainerColor = qiblaMarkerColor.copy(alpha = 0.85f),
                        selectedLabelColor = Color.Black,
                        selectedLeadingIconColor = Color.Black,
                    ),
                    border = FilterChipDefaults.filterChipBorder(
                        enabled = true,
                        selected = isQiblaEnabled,
                        borderColor = Color.White.copy(alpha = 0.35f),
                        selectedBorderColor = qiblaMarkerColor,
                    ),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("ar_qibla_chip"),
                )

                FilterChip(
                    selected = isSunMoonEnabled,
                    onClick = onToggleSunMoon,
                    label = { Text(text = stringResource(R.string.sun_moon_toggle_label)) },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Outlined.WbSunny,
                            contentDescription = null,
                            modifier = Modifier.size(17.dp),
                        )
                    },
                    shape = CircleShape,
                    colors = FilterChipDefaults.filterChipColors(
                        containerColor = Color.Black.copy(alpha = 0.58f),
                        labelColor = Color.White,
                        iconColor = Color.White,
                        selectedContainerColor = Color(0xFFFBBF24).copy(alpha = 0.9f),
                        selectedLabelColor = Color.Black,
                        selectedLeadingIconColor = Color.Black,
                    ),
                    border = FilterChipDefaults.filterChipBorder(
                        enabled = true,
                        selected = isSunMoonEnabled,
                        borderColor = Color.White.copy(alpha = 0.35f),
                        selectedBorderColor = Color(0xFFFBBF24),
                    ),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("ar_sun_moon_chip"),
                )
            }
        }
    }
}

@Composable
private fun ArHeadingPill(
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
private fun ArOnScreenMarkerBadge(
    item: ArMarkerItem,
    modifier: Modifier = Modifier,
) {
    val badgeDescription = if (!item.subtitle.isNullOrBlank()) {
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
private fun ArEdgeArrowPill(
    item: ArMarkerItem,
    direction: OffscreenDirection,
    deltaDegrees: Int,
) {
    val arrowDescription = if (direction == OffscreenDirection.LEFT) {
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
