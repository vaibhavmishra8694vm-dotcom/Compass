package com.compass.app.ui.ar

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CenterFocusStrong
import androidx.compose.material.icons.outlined.Mosque
import androidx.compose.material.icons.outlined.MyLocation
import androidx.compose.material.icons.outlined.WarningAmber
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.compass.app.R
import com.compass.app.sensors.SensorAccuracy
import com.compass.app.sensors.roundedDegrees
import com.compass.app.ui.compass.CompassTape
import com.compass.app.ui.theme.AccuracyGoodDark
import com.compass.app.ui.theme.DarkPrimary
import com.compass.app.utils.ArPointProjection
import com.compass.app.utils.ArProjectionUtils
import com.compass.app.utils.DirectionUtils
import com.compass.app.utils.OffscreenDirection
import com.compass.app.utils.SkyCameraBasisEnu
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Full-screen AR HUD drawn over the CameraX preview:
 * - Top horizontal compass tape + large degree/cardinal readout
 * - Center crosshair reticle (accented green when aligned with Target/Qibla)
 * - Optional hourly Sun path arc when Sun/Moon & location are active
 * - Rectilinearly projected markers and pinpoint target rings for Qibla, Sun, Moon, and Target
 * - Left/Right off-screen directional edge arrows when markers sit outside the camera FOV
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ArOverlayHud(
    headingDegrees: Float?,
    cameraPitchDegrees: Float,
    cameraRollDegrees: Float = 0f,
    activeBasisEnu: SkyCameraBasisEnu? = null,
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
    sensorAccuracy: SensorAccuracy? = null,
    isMagneticInterference: Boolean = false,
    disturbanceMessage: String? = null,
    canAlignCelestial: Boolean = false,
    onToggleQibla: () -> Unit,
    onToggleSunMoon: () -> Unit,
    onRequestLocation: () -> Unit,
    onOpenCalibration: () -> Unit = {},
    onOpenCelestialAlign: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current

    BoxWithConstraints(
        modifier = modifier.fillMaxSize(),
    ) {
        val widthPx = with(density) { maxWidth.toPx() }
        val heightPx = with(density) { maxHeight.toPx() }
        val topSafePx = with(density) { 210.dp.toPx() }
        val bottomSafePx = (heightPx - with(density) { 125.dp.toPx() }).coerceAtLeast(topSafePx + 40f)
        val centerBandY = ((topSafePx + bottomSafePx) * 0.5f).coerceIn(topSafePx, bottomSafePx)
        val pinOffsetPx = with(density) { 20.dp.toPx() }

        val anyAligned = isFacingQibla || isFacingTarget || isFacingBacktrack
        val reticleColor = if (anyAligned) AccuracyGoodDark else Color.White

        val projected: List<Pair<ArMarkerItem, ArPointProjection>> = remember(
            headingDegrees,
            markers,
            activeBasisEnu,
            cameraPitchDegrees,
            cameraRollDegrees,
            horizontalFovDegrees,
            verticalFovDegrees,
            widthPx,
            heightPx,
        ) {
            if (headingDegrees == null || markers.isEmpty() || widthPx <= 0f || heightPx <= 0f) {
                emptyList()
            } else {
                markers.map { item ->
                    val proj = if (item.altitudeDegrees != null) {
                        if (activeBasisEnu != null) {
                            ArProjectionUtils.projectEnuRectilinear(
                                targetBearingDegrees = item.bearingOnDialDegrees,
                                targetAltitudeDegrees = item.altitudeDegrees,
                                basis = activeBasisEnu,
                                horizontalFovDegrees = horizontalFovDegrees,
                                verticalFovDegrees = verticalFovDegrees,
                                viewportWidthPx = widthPx,
                                viewportHeightPx = heightPx,
                            )
                        } else {
                            ArProjectionUtils.projectRectilinearSpherical(
                                targetBearingDegrees = item.bearingOnDialDegrees,
                                targetAltitudeDegrees = item.altitudeDegrees,
                                headingDegrees = headingDegrees,
                                cameraPitchDegrees = cameraPitchDegrees,
                                cameraRollDegrees = cameraRollDegrees,
                                horizontalFovDegrees = horizontalFovDegrees,
                                verticalFovDegrees = verticalFovDegrees,
                                viewportWidthPx = widthPx,
                                viewportHeightPx = heightPx,
                            )
                        }
                    } else {
                        val horiz = ArProjectionUtils.projectHorizonBearingRectilinear(
                            targetBearingDegrees = item.bearingOnDialDegrees,
                            headingDegrees = headingDegrees,
                            horizontalFovDegrees = horizontalFovDegrees,
                            viewportWidthPx = widthPx,
                        )
                        ArPointProjection(
                            horizontal = horiz,
                            normalizedY = 0.5f,
                            yPx = heightPx * 0.5f,
                            isVerticallyInView = true,
                        )
                    }
                    item to proj
                }
            }
        }

        val targetPins = remember(projected, heightPx) {
            projected.mapNotNull { (item, proj) ->
                if (item.altitudeDegrees != null &&
                    proj.horizontal.isOnScreen &&
                    proj.isVerticallyInView &&
                    proj.yPx in 0f..heightPx
                ) {
                    val celestialAligned = abs(proj.horizontal.signedDeltaDegrees) <= 3.5f &&
                        abs(proj.normalizedY - 0.5f) <= 0.05f
                    ArProjectedPin(
                        xPx = proj.horizontal.xPx,
                        yPx = proj.yPx,
                        color = item.color,
                        isAligned = item.isAligned || celestialAligned,
                    )
                } else {
                    null
                }
            }
        }

        ArHudCanvasLayer(
            headingDegrees = headingDegrees,
            cameraPitchDegrees = cameraPitchDegrees,
            cameraRollDegrees = cameraRollDegrees,
            activeBasisEnu = activeBasisEnu,
            horizontalFovDegrees = horizontalFovDegrees,
            verticalFovDegrees = verticalFovDegrees,
            sunArcSamples = sunArcSamples,
            targetPins = targetPins,
            topSafePx = topSafePx,
            bottomSafePx = bottomSafePx,
            reticleColor = reticleColor,
        )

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
                animateMotion = false,
                modifier = Modifier.testTag("ar_compass_tape"),
            )

            Spacer(modifier = Modifier.height(8.dp))

            ArHeadingPill(
                headingDegrees = headingDegrees,
                isTrueNorthActive = isTrueNorthActive,
                isAligned = anyAligned,
            )

            val hasDisturbance = isMagneticInterference || !disturbanceMessage.isNullOrBlank()
            val needsCalibrationChip = hasDisturbance ||
                sensorAccuracy == SensorAccuracy.LOW ||
                sensorAccuracy == SensorAccuracy.UNRELIABLE
            if (needsCalibrationChip) {
                Spacer(modifier = Modifier.height(6.dp))
                val chipAccent = if (hasDisturbance) Color(0xFFFCA5A5) else Color(0xFFFDE68A)
                val chipLabel = when {
                    !disturbanceMessage.isNullOrBlank() -> disturbanceMessage
                    isMagneticInterference -> stringResource(R.string.ar_interference_calibrate_label)
                    else -> stringResource(R.string.ar_needs_calibration_label)
                }
                Surface(
                    onClick = onOpenCalibration,
                    shape = CircleShape,
                    color = Color.Black.copy(alpha = 0.72f),
                    border = BorderStroke(1.dp, chipAccent.copy(alpha = 0.7f)),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("ar_calibration_status_pill"),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.WarningAmber,
                            contentDescription = null,
                            tint = chipAccent,
                            modifier = Modifier.size(15.dp),
                        )
                        Text(
                            text = chipLabel,
                            style = MaterialTheme.typography.labelMedium,
                            color = chipAccent,
                            maxLines = 1,
                        )
                    }
                }
            }
        }

        if (projected.isNotEmpty()) {
            val onScreen = projected.filter { it.second.horizontal.isOnScreen }
            onScreen.forEachIndexed { index, (item, proj) ->
                var badgeWidthPx by remember(item.id) { mutableIntStateOf(0) }
                var badgeHeightPx by remember(item.id) { mutableIntStateOf(0) }
                val maxY = (bottomSafePx - badgeHeightPx).coerceAtLeast(topSafePx)
                val rawX = proj.horizontal.xPx - badgeWidthPx / 2f
                val clampedX = rawX.roundToInt().coerceIn(8, (widthPx.roundToInt() - badgeWidthPx - 8).coerceAtLeast(8))
                val targetY = if (item.altitudeDegrees != null) {
                    val belowPinY = proj.yPx + pinOffsetPx
                    val preferredY = if (belowPinY + badgeHeightPx <= bottomSafePx || proj.yPx - badgeHeightPx - pinOffsetPx < topSafePx) {
                        belowPinY
                    } else {
                        proj.yPx - badgeHeightPx - pinOffsetPx
                    }
                    preferredY.coerceIn(topSafePx, maxY)
                } else {
                    val stagger = ((index % 3) - 1) * with(density) { 46.dp.toPx() }
                    (centerBandY + stagger - badgeHeightPx / 2f).coerceIn(topSafePx, maxY)
                }
                val celestialAligned = item.altitudeDegrees != null &&
                    proj.isVerticallyInView &&
                    abs(proj.horizontal.signedDeltaDegrees) <= 3.5f &&
                    abs(proj.normalizedY - 0.5f) <= 0.05f
                val displayItem = if (celestialAligned && !item.isAligned) item.copy(isAligned = true) else item

                ArOnScreenMarkerBadge(
                    item = displayItem,
                    modifier = Modifier
                        .onSizeChanged {
                            badgeWidthPx = it.width
                            badgeHeightPx = it.height
                        }
                        .offset {
                            IntOffset(
                                x = clampedX,
                                y = targetY.roundToInt(),
                            )
                        }
                        .alpha(if (badgeWidthPx > 0 && badgeHeightPx > 0) 1f else 0f)
                        .testTag("ar_marker_${item.id}"),
                )
            }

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

                if (canAlignCelestial) {
                    FilterChip(
                        selected = false,
                        onClick = onOpenCelestialAlign,
                        label = { Text(text = stringResource(R.string.ar_align_chip_label)) },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Outlined.CenterFocusStrong,
                                contentDescription = null,
                                modifier = Modifier.size(17.dp),
                            )
                        },
                        shape = CircleShape,
                        colors = FilterChipDefaults.filterChipColors(
                            containerColor = Color.Black.copy(alpha = 0.62f),
                            labelColor = Color.White,
                            iconColor = DarkPrimary,
                        ),
                        border = FilterChipDefaults.filterChipBorder(
                            enabled = true,
                            selected = false,
                            borderColor = Color.White.copy(alpha = 0.35f),
                        ),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("ar_align_celestial_chip"),
                    )
                }
            }
        }
    }
}
