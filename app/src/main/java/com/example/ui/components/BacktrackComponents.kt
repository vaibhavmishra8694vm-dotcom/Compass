package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.FiberManualRecord
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Map
import androidx.compose.material.icons.outlined.Navigation
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.Route
import androidx.compose.material.icons.outlined.Save
import androidx.compose.material.icons.outlined.Stop
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.ModalBottomSheetProperties
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import com.example.R
import com.example.data.BacktrackLoadState
import com.example.data.BacktrackPath
import com.example.data.BacktrackPathValidator
import com.example.data.DistanceUnit
import com.example.data.TimeFormat
import com.example.location.BacktrackRecordingSnapshot
import com.example.location.BacktrackStopReason
import com.example.location.LocationStatus
import com.example.location.StoppedBacktrackSession
import com.example.ui.BacktrackGuideSessionState
import com.example.ui.BacktrackPendingSaveFullPrompt
import com.example.ui.theme.semanticGoodColors
import com.example.ui.theme.semanticWarningColors
import com.example.utils.BacktrackPoint
import com.example.utils.BacktrackReturnMode
import com.example.utils.Formatters
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.roundToInt
import kotlinx.coroutines.delay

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

    // Precompute local planar meter offsets relative to bounding-box center so rotation never clips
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
            val minLat = allLats.min()
            val maxLat = allLats.max()
            val minLon = allLons.min()
            val maxLon = allLons.max()
            val centerLat = (minLat + maxLat) * 0.5
            val centerLon = (minLon + maxLon) * 0.5
            val metersPerDegLat = 111_132.92
            val metersPerDegLon = 111_412.84 * cos(Math.toRadians(centerLat)).coerceAtLeast(0.05)

            fun toLocalMeters(lat: Double, lon: Double): Pair<Float, Float> {
                val east = ((lon - centerLon) * metersPerDegLon).toFloat()
                // Screen canvas Y points down, so North is negative Y
                val screenY = -((lat - centerLat) * metersPerDegLat).toFloat()
                return east to screenY
            }

            val projectedPts = points.map { toLocalMeters(it.latitude, it.longitude) }
            val userPt = if (currentLatitude != null && currentLongitude != null) {
                toLocalMeters(currentLatitude, currentLongitude)
            } else {
                null
            }
            val maxRadiusMeters = (projectedPts + listOfNotNull(userPt)).maxOfOrNull { (x, y) ->
                kotlin.math.hypot(x.toDouble(), y.toDouble()).toFloat()
            }?.coerceAtLeast(15f) ?: 15f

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

                // Background concentric reference rings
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
                    // Subtle rotated North triangle indicator on outer reference ring
                    val northTipY = center.y - usableRadius - 8.dp.toPx()
                    val northTri = Path().apply {
                        moveTo(center.x, northTipY)
                        lineTo(center.x - 4.5.dp.toPx(), northTipY + 8.dp.toPx())
                        lineTo(center.x + 4.5.dp.toPx(), northTipY + 8.dp.toPx())
                        close()
                    }
                    drawPath(path = northTri, color = northColor.copy(alpha = 0.85f))

                    val screenPoints = ptsMeters.map { (mx, my) ->
                        Offset(center.x + mx * scale, center.y + my * scale)
                    }

                    // Draw full trail line (splitting active return leg vs already-traversed tail)
                    if (screenPoints.size >= 2) {
                        val splitIndex = targetIndex?.coerceIn(0, screenPoints.lastIndex) ?: screenPoints.lastIndex

                        if (splitIndex > 0) {
                            val activePath = Path().apply {
                                moveTo(screenPoints[0].x, screenPoints[0].y)
                                for (i in 1..splitIndex) {
                                    lineTo(screenPoints[i].x, screenPoints[i].y)
                                }
                            }
                            drawPath(
                                path = activePath,
                                color = primaryColor,
                                style = Stroke(
                                    width = 3.2.dp.toPx(),
                                    cap = StrokeCap.Round,
                                    join = StrokeJoin.Round,
                                ),
                            )
                        }

                        if (splitIndex < screenPoints.lastIndex) {
                            val completedPath = Path().apply {
                                moveTo(screenPoints[splitIndex].x, screenPoints[splitIndex].y)
                                for (i in (splitIndex + 1)..screenPoints.lastIndex) {
                                    lineTo(screenPoints[i].x, screenPoints[i].y)
                                }
                            }
                            drawPath(
                                path = completedPath,
                                color = onSurfaceColor.copy(alpha = 0.28f),
                                style = Stroke(
                                    width = 2.dp.toPx(),
                                    cap = StrokeCap.Round,
                                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 8f), 0f),
                                ),
                            )
                        }
                    }

                    // Breadcrumb vertices
                    screenPoints.forEachIndexed { idx, pt ->
                        if (idx == 0) return@forEachIndexed
                        val isPassed = targetIndex != null && idx > targetIndex
                        drawCircle(
                            color = if (isPassed) onSurfaceColor.copy(alpha = 0.35f) else primaryColor.copy(alpha = 0.7f),
                            radius = 2.6.dp.toPx(),
                            center = pt,
                        )
                    }

                    // Start point marker (index 0)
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

                    // Active target breadcrumb reticle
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

                    // Current user marker + line toward next target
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
                                pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f), 0f),
                            )
                        }
                        drawCircle(
                            color = Color.White,
                            radius = 6.dp.toPx(),
                            center = userOffset,
                        )
                        drawCircle(
                            color = Color(0xFF2563EB),
                            radius = 4.2.dp.toPx(),
                            center = userOffset,
                        )
                    }
                }
            }

            // Legend & diameter span overlay
            Row(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                LegendDot(color = goodFg, label = stringResource(R.string.backtrack_preview_legend_start))
                LegendDot(color = warnFg, label = stringResource(R.string.backtrack_preview_legend_target))
                LegendDot(color = Color(0xFF2563EB), label = stringResource(R.string.backtrack_preview_legend_you))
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

/**
 * Active Return-Path Guidance Card shown while guiding the user back along recorded breadcrumbs.
 */
@Composable
fun BacktrackGuideCard(
    guideState: BacktrackGuideSessionState,
    locationStatus: LocationStatus,
    headingDegrees: Float?,
    distanceUnit: DistanceUnit,
    isFacingTarget: Boolean,
    isDarkTheme: Boolean,
    onSelectReturnMode: (BacktrackReturnMode) -> Unit,
    onOpenPreviewSheet: () -> Unit,
    onStopGuide: () -> Unit,
    onRequestLocation: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val guidance = guideState.guidance
    val grantedLoc = locationStatus as? LocationStatus.Granted
    val (goodBg, goodFg) = semanticGoodColors(isDarkTheme)

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("backtrack_guide_card"),
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surface,
        shadowElevation = if (isDarkTheme) 0.dp else 2.dp,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primaryContainer),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Navigation,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                    Column {
                        Text(
                            text = stringResource(R.string.backtrack_guide_me_back_button),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            text = guideState.name,
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }

                TextButton(
                    onClick = onStopGuide,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("backtrack_stop_guide_button"),
                ) {
                    Text(text = stringResource(R.string.backtrack_stop_guide_button))
                }
            }

            // Return mode switch: Same path vs Straight to start
            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                val modes = listOf(
                    BacktrackReturnMode.SAME_PATH to stringResource(R.string.backtrack_mode_same_path),
                    BacktrackReturnMode.STRAIGHT_TO_START to stringResource(R.string.backtrack_mode_straight_start),
                )
                modes.forEachIndexed { index, (mode, label) ->
                    SegmentedButton(
                        selected = guideState.returnMode == mode,
                        onClick = { onSelectReturnMode(mode) },
                        shape = SegmentedButtonDefaults.itemShape(index = index, count = modes.size),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("backtrack_mode_${mode.name.lowercase()}"),
                    ) {
                        Text(
                            text = label,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }

            if (guidance?.hasArrived == true) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = goodBg,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("backtrack_arrived_banner"),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.CheckCircle,
                            contentDescription = null,
                            tint = goodFg,
                        )
                        Column {
                            Text(
                                text = stringResource(R.string.backtrack_arrived_badge),
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = goodFg,
                            )
                            Text(
                                text = stringResource(R.string.backtrack_arrived_subtitle),
                                style = MaterialTheme.typography.bodySmall,
                                color = goodFg,
                            )
                        }
                    }
                }
            } else if (grantedLoc == null || guidance == null) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = stringResource(R.string.location_waiting_message),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f),
                        )
                        if (locationStatus is LocationStatus.Idle || locationStatus is LocationStatus.Denied) {
                            TextButton(onClick = onRequestLocation) {
                                Text(text = stringResource(R.string.enable_gps_button))
                            }
                        }
                    }
                }
            } else {
                val targetTitle = if (guidance.targetIndex == 0) {
                    stringResource(R.string.backtrack_target_start_point)
                } else {
                    stringResource(R.string.backtrack_target_point_format, guidance.targetIndex + 1)
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    BacktrackMetricBox(
                        label = stringResource(R.string.backtrack_next_point_label),
                        value = "${Formatters.formatWaypointDistance(guidance.distanceToTargetMeters, distanceUnit)} (${guidance.bearingDegrees.roundToInt()}°)",
                        subLabel = targetTitle,
                        highlightColor = if (isFacingTarget) goodFg else null,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("backtrack_guide_next_metric"),
                    )
                    BacktrackMetricBox(
                        label = stringResource(R.string.backtrack_total_left_label),
                        value = Formatters.formatWaypointDistance(guidance.totalDistanceToStartMeters, distanceUnit),
                        subLabel = "${stringResource(R.string.backtrack_points_left_label)}: ${guidance.pointsRemaining}",
                        modifier = Modifier
                            .weight(1f)
                            .testTag("backtrack_guide_total_metric"),
                    )
                }
            }

            // Pure Canvas trail preview rotated dynamically to heading
            BacktrackTrailPreviewCanvas(
                points = guideState.points,
                currentLatitude = grantedLoc?.latitude,
                currentLongitude = grantedLoc?.longitude,
                headingDegrees = headingDegrees,
                targetIndex = guidance?.targetIndex ?: guideState.currentTargetIndex,
                hasArrived = guidance?.hasArrived == true,
                distanceUnit = distanceUnit,
                isDarkTheme = isDarkTheme,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(170.dp),
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.backtrack_gps_warning),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                )
                TextButton(
                    onClick = onOpenPreviewSheet,
                    modifier = Modifier.minimumInteractiveComponentSize(),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Map,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(text = stringResource(R.string.backtrack_preview_trail_button))
                }
            }
        }
    }
}

/**
 * Main Backtrack card on CompassScreen: Start/Stop recording, live breadcrumb counters,
 * friendly error/recovery notice, "Keep this path?" encrypted prompt, and saved trails list.
 */
@Composable
fun BacktrackCard(
    recordingSnapshot: BacktrackRecordingSnapshot,
    stoppedSession: StoppedBacktrackSession?,
    pathsState: BacktrackLoadState,
    guideState: BacktrackGuideSessionState?,
    locationStatus: LocationStatus,
    minAccuracyMeters: Float,
    distanceUnit: DistanceUnit,
    timeFormat: TimeFormat,
    isPlacesLocked: Boolean,
    isDarkTheme: Boolean,
    onStartRecording: () -> Unit,
    onStopRecording: () -> Unit,
    onDismissStopReason: () -> Unit,
    onSaveUnkeptPath: (name: String) -> Unit,
    onDiscardUnkeptSession: () -> Unit,
    onGuideUnkeptSession: () -> Unit,
    onGuideSavedPath: (BacktrackPath) -> Unit,
    onPreviewSavedPath: (BacktrackPath) -> Unit,
    onRequestDeletePath: (BacktrackPath) -> Unit,
    onRequestDeleteAllPaths: () -> Unit,
    onUnlockSavedPaths: () -> Unit,
    onTickRecording: () -> Unit,
    modifier: Modifier = Modifier,
) {
    LaunchedEffect(recordingSnapshot.isRecording) {
        if (recordingSnapshot.isRecording) {
            while (true) {
                onTickRecording()
                delay(1_000L)
            }
        }
    }

    val (goodBg, goodFg) = semanticGoodColors(isDarkTheme)
    val (warnBg, warnFg) = semanticWarningColors(isDarkTheme)
    val grantedLoc = locationStatus as? LocationStatus.Granted

    val (statusBg, statusFg, statusText) = when {
        recordingSnapshot.isRecording -> Triple(
            MaterialTheme.colorScheme.errorContainer,
            MaterialTheme.colorScheme.error,
            stringResource(R.string.backtrack_status_recording),
        )
        guideState != null -> Triple(goodBg, goodFg, stringResource(R.string.backtrack_status_guiding))
        stoppedSession != null -> Triple(warnBg, warnFg, stringResource(R.string.backtrack_status_stopped))
        else -> Triple(
            MaterialTheme.colorScheme.surfaceVariant,
            MaterialTheme.colorScheme.onSurfaceVariant,
            stringResource(R.string.backtrack_status_ready),
        )
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("backtrack_card"),
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surface,
        shadowElevation = if (isDarkTheme) 0.dp else 2.dp,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // Card Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Route,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp),
                    )
                    Text(
                        text = stringResource(R.string.backtrack_card_title),
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }

                Surface(
                    shape = CircleShape,
                    color = statusBg,
                ) {
                    Text(
                        text = statusText,
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = statusFg,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                    )
                }
            }

            // Friendly recovery message when recording stopped unexpectedly
            val noticePoints = stoppedSession?.points?.size ?: 0
            val stopNoticeMsg = when (recordingSnapshot.lastStopReason) {
                BacktrackStopReason.AUTO_STOPPED -> stringResource(R.string.backtrack_stop_reason_auto, noticePoints)
                BacktrackStopReason.PERMISSION_REVOKED -> stringResource(R.string.backtrack_stop_reason_perm, noticePoints)
                BacktrackStopReason.LOCATION_DISABLED -> stringResource(R.string.backtrack_stop_reason_gps_off, noticePoints)
                BacktrackStopReason.SYSTEM_STOPPED -> stringResource(R.string.backtrack_stop_reason_system, noticePoints)
                BacktrackStopReason.SERVICE_UNAVAILABLE -> stringResource(R.string.backtrack_stop_reason_unavailable)
                BacktrackStopReason.NONE, BacktrackStopReason.USER_STOPPED -> null
            }
            if (stopNoticeMsg != null) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = warnBg,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("backtrack_stop_reason_banner"),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.WarningAmber,
                            contentDescription = null,
                            tint = warnFg,
                            modifier = Modifier.size(18.dp),
                        )
                        Text(
                            text = stopNoticeMsg,
                            style = MaterialTheme.typography.bodySmall,
                            color = warnFg,
                            modifier = Modifier.weight(1f),
                        )
                        IconButton(
                            onClick = onDismissStopReason,
                            modifier = Modifier.minimumInteractiveComponentSize(),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Close,
                                contentDescription = stringResource(R.string.calibration_dismiss_button),
                                tint = warnFg,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                }
            }

            // Active recording live telemetry & controls
            if (recordingSnapshot.isRecording) {
                val accText = Formatters.formatAccuracyMeters(
                    recordingSnapshot.latestAccuracyMeters ?: grantedLoc?.accuracyMeters,
                ) ?: stringResource(R.string.backtrack_waiting_gps, minAccuracyMeters.roundToInt())

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    BacktrackMetricBox(
                        label = stringResource(R.string.backtrack_points_label),
                        value = recordingSnapshot.points.size.toString(),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("backtrack_points_count_text"),
                    )
                    BacktrackMetricBox(
                        label = stringResource(R.string.backtrack_distance_label),
                        value = Formatters.formatWaypointDistance(recordingSnapshot.distanceMeters, distanceUnit),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("backtrack_distance_walked_text"),
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    BacktrackMetricBox(
                        label = stringResource(R.string.backtrack_elapsed_label),
                        value = Formatters.formatElapsedTime(recordingSnapshot.elapsedMillis),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("backtrack_elapsed_text"),
                    )
                    BacktrackMetricBox(
                        label = stringResource(R.string.backtrack_accuracy_label),
                        value = accText,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("backtrack_accuracy_text"),
                    )
                }

                if (recordingSnapshot.hitMaxPointsLimit) {
                    Text(
                        text = stringResource(R.string.backtrack_max_points_reached),
                        style = MaterialTheme.typography.bodySmall,
                        color = warnFg,
                    )
                }

                Button(
                    onClick = onStopRecording,
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError,
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .minimumInteractiveComponentSize()
                        .testTag("backtrack_stop_button"),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Stop,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(text = stringResource(R.string.backtrack_stop_button))
                }
            } else {
                Button(
                    onClick = onStartRecording,
                    shape = CircleShape,
                    modifier = Modifier
                        .fillMaxWidth()
                        .minimumInteractiveComponentSize()
                        .testTag("backtrack_start_button"),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.FiberManualRecord,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(text = stringResource(R.string.backtrack_start_button))
                }
            }

            // Battery & rough guide notes
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Info,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier
                            .padding(top = 2.dp)
                            .size(15.dp),
                    )
                    Text(
                        text = stringResource(R.string.backtrack_battery_note),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Text(
                    text = stringResource(R.string.backtrack_gps_warning),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 23.dp),
                )
            }

            // "Keep this path?" prompt for completed unkept recording still in memory
            if (stoppedSession != null && !recordingSnapshot.isRecording) {
                val defaultName = stringResource(
                    R.string.backtrack_default_path_name,
                    Formatters.formatClockTime(stoppedSession.createdAtWallMillis, timeFormat),
                ).take(BacktrackPathValidator.MAX_NAME_LENGTH)

                var pathName by rememberSaveable(stoppedSession.createdAtWallMillis) {
                    mutableStateOf(defaultName)
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))

                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("backtrack_keep_path_prompt"),
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.backtrack_keep_path_title),
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = stringResource(
                                R.string.backtrack_keep_path_summary,
                                stoppedSession.points.size,
                                Formatters.formatWaypointDistance(stoppedSession.distanceMeters, distanceUnit),
                                Formatters.formatElapsedTime(stoppedSession.durationMillis),
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )

                        OutlinedTextField(
                            value = pathName,
                            onValueChange = { updated ->
                                pathName = updated.take(BacktrackPathValidator.MAX_NAME_LENGTH)
                            },
                            label = { Text(stringResource(R.string.backtrack_path_name_label)) },
                            singleLine = true,
                            supportingText = {
                                Text(
                                    text = stringResource(
                                        R.string.waypoint_char_count_format,
                                        pathName.length,
                                        BacktrackPathValidator.MAX_NAME_LENGTH,
                                    ),
                                )
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("backtrack_path_name_input"),
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Button(
                                onClick = { onSaveUnkeptPath(pathName) },
                                shape = CircleShape,
                                modifier = Modifier
                                    .weight(1f)
                                    .minimumInteractiveComponentSize()
                                    .testTag("backtrack_keep_encrypted_button"),
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Save,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = stringResource(R.string.backtrack_keep_encrypted_button),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }

                            OutlinedButton(
                                onClick = onDiscardUnkeptSession,
                                shape = CircleShape,
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("backtrack_discard_button"),
                            ) {
                                Text(text = stringResource(R.string.backtrack_discard_button))
                            }
                        }

                        FilledTonalButton(
                            onClick = onGuideUnkeptSession,
                            shape = CircleShape,
                            modifier = Modifier
                                .fillMaxWidth()
                                .minimumInteractiveComponentSize()
                                .testTag("backtrack_guide_unkept_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Navigation,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(text = stringResource(R.string.backtrack_guide_me_back_button))
                        }
                    }
                }
            }

            // Encrypted Saved Paths list (max 5)
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))

            when {
                isPlacesLocked -> {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("backtrack_locked_notice"),
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.weight(1f),
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Lock,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                )
                                Column {
                                    Text(
                                        text = stringResource(R.string.backtrack_saved_paths_locked_title),
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                    )
                                    Text(
                                        text = stringResource(R.string.backtrack_saved_paths_locked_subtitle),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                            TextButton(
                                onClick = onUnlockSavedPaths,
                                modifier = Modifier.minimumInteractiveComponentSize(),
                            ) {
                                Text(text = stringResource(R.string.app_lock_unlock_button))
                            }
                        }
                    }
                }

                pathsState is BacktrackLoadState.DecryptionFailed -> {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.errorContainer,
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = stringResource(R.string.places_decryption_error_title),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.weight(1f),
                            )
                            TextButton(onClick = onRequestDeleteAllPaths) {
                                Text(text = stringResource(R.string.backtrack_delete_all_button))
                            }
                        }
                    }
                }

                pathsState is BacktrackLoadState.Ready -> {
                    val savedPaths = pathsState.paths
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = stringResource(R.string.backtrack_saved_paths_header, savedPaths.size),
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        if (savedPaths.isNotEmpty()) {
                            TextButton(
                                onClick = onRequestDeleteAllPaths,
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("backtrack_delete_all_button"),
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.DeleteSweep,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.size(16.dp),
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = stringResource(R.string.backtrack_delete_all_button),
                                    color = MaterialTheme.colorScheme.error,
                                )
                            }
                        }
                    }

                    if (savedPaths.isEmpty()) {
                        Text(
                            text = stringResource(R.string.backtrack_no_saved_paths),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            savedPaths.forEach { path ->
                                val isGuidingThis = guideState?.sourceId == path.id
                                Surface(
                                    shape = RoundedCornerShape(16.dp),
                                    color = if (isGuidingThis) {
                                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                                    } else {
                                        MaterialTheme.colorScheme.surfaceVariant
                                    },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("backtrack_saved_path_${path.id}"),
                                ) {
                                    Column(
                                        modifier = Modifier.padding(12.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = path.name,
                                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                                    color = MaterialTheme.colorScheme.onSurface,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                                Text(
                                                    text = stringResource(
                                                        R.string.backtrack_keep_path_summary,
                                                        path.points.size,
                                                        Formatters.formatWaypointDistance(path.distanceMeters, distanceUnit),
                                                        Formatters.formatElapsedTime(path.durationMillis),
                                                    ),
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                )
                                            }
                                            IconButton(
                                                onClick = { onPreviewSavedPath(path) },
                                                modifier = Modifier.minimumInteractiveComponentSize(),
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Outlined.Map,
                                                    contentDescription = stringResource(R.string.backtrack_preview_trail_button),
                                                    tint = MaterialTheme.colorScheme.primary,
                                                )
                                            }
                                            IconButton(
                                                onClick = { onRequestDeletePath(path) },
                                                modifier = Modifier
                                                    .minimumInteractiveComponentSize()
                                                    .testTag("backtrack_delete_path_${path.id}"),
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Outlined.Delete,
                                                    contentDescription = stringResource(R.string.backtrack_delete_path_action),
                                                    tint = MaterialTheme.colorScheme.error,
                                                )
                                            }
                                        }

                                        FilledTonalButton(
                                            onClick = { onGuideSavedPath(path) },
                                            shape = CircleShape,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .minimumInteractiveComponentSize()
                                                .testTag("backtrack_guide_path_${path.id}"),
                                        ) {
                                            Icon(
                                                imageVector = Icons.Outlined.Navigation,
                                                contentDescription = null,
                                                modifier = Modifier.size(16.dp),
                                            )
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text(text = stringResource(R.string.backtrack_guide_me_back_button))
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                pathsState is BacktrackLoadState.Loading -> Unit
            }
        }
    }
}

@Composable
private fun BacktrackMetricBox(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    subLabel: String? = null,
    highlightColor: Color? = null,
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                color = highlightColor ?: MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (subLabel != null) {
                Text(
                    text = subLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/**
 * Short notification rationale modal shown before asking for POST_NOTIFICATIONS on Android 13+.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BacktrackNotificationRationaleSheet(
    onContinue: () -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        properties = ModalBottomSheetProperties(securePolicy = LocalSecureFlagPolicy.current),
        containerColor = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        modifier = Modifier.testTag("backtrack_notification_rationale_sheet"),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 24.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primaryContainer),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Outlined.NotificationsActive,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                    )
                }
                Text(
                    text = stringResource(R.string.backtrack_notification_rationale_title),
                    style = MaterialTheme.typography.headlineSmall,
                )
            }
            Text(
                text = stringResource(R.string.backtrack_notification_rationale_message),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Button(
                onClick = onContinue,
                shape = CircleShape,
                modifier = Modifier
                    .fillMaxWidth()
                    .minimumInteractiveComponentSize()
                    .testTag("backtrack_notification_continue_button"),
            ) {
                Text(text = stringResource(R.string.backtrack_notification_rationale_continue))
            }
            OutlinedButton(
                onClick = onDismiss,
                shape = CircleShape,
                modifier = Modifier
                    .fillMaxWidth()
                    .minimumInteractiveComponentSize(),
            ) {
                Text(text = stringResource(R.string.backtrack_notification_rationale_cancel))
            }
        }
    }
}

/**
 * One-time GPS rough-guide warning dialog shown before the first Backtrack session.
 */
@Composable
fun BacktrackGpsWarningDialog(
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(securePolicy = LocalSecureFlagPolicy.current),
        title = { Text(text = stringResource(R.string.backtrack_gps_warning_title)) },
        text = { Text(text = stringResource(R.string.backtrack_gps_warning)) },
        confirmButton = {
            Button(
                onClick = onConfirm,
                shape = CircleShape,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("backtrack_warning_got_it_button"),
            ) {
                Text(text = stringResource(R.string.backtrack_gps_warning_confirm))
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.minimumInteractiveComponentSize(),
            ) {
                Text(text = stringResource(R.string.dialog_cancel))
            }
        },
    )
}

/**
 * Large modal sheet showing the map-free Canvas Trail Preview rotated to current heading.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BacktrackTrailPreviewSheet(
    title: String,
    points: List<BacktrackPoint>,
    distanceMeters: Double,
    durationMillis: Long,
    currentLatitude: Double?,
    currentLongitude: Double?,
    headingDegrees: Float?,
    targetIndex: Int?,
    hasArrived: Boolean,
    distanceUnit: DistanceUnit,
    isDarkTheme: Boolean,
    onGuidePath: (() -> Unit)?,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        properties = ModalBottomSheetProperties(securePolicy = LocalSecureFlagPolicy.current),
        containerColor = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        modifier = Modifier.testTag("backtrack_trail_preview_sheet"),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = 24.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = "${stringResource(R.string.backtrack_preview_heading_up)} • ${
                    stringResource(
                        R.string.backtrack_keep_path_summary,
                        points.size,
                        Formatters.formatWaypointDistance(distanceMeters, distanceUnit),
                        Formatters.formatElapsedTime(durationMillis),
                    )
                }",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            BacktrackTrailPreviewCanvas(
                points = points,
                currentLatitude = currentLatitude,
                currentLongitude = currentLongitude,
                headingDegrees = headingDegrees,
                targetIndex = targetIndex,
                hasArrived = hasArrived,
                distanceUnit = distanceUnit,
                isDarkTheme = isDarkTheme,
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(1f),
            )

            if (onGuidePath != null) {
                Button(
                    onClick = onGuidePath,
                    shape = CircleShape,
                    modifier = Modifier
                        .fillMaxWidth()
                        .minimumInteractiveComponentSize(),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Navigation,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(text = stringResource(R.string.backtrack_guide_me_back_button))
                }
            }

            OutlinedButton(
                onClick = onDismiss,
                shape = CircleShape,
                modifier = Modifier
                    .fillMaxWidth()
                    .minimumInteractiveComponentSize(),
            ) {
                Text(text = stringResource(R.string.calibration_done_button))
            }
        }
    }
}

/**
 * Confirmation bottom sheet shown when saving a 6th path exceeds the 5-path limit.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BacktrackStorageFullSheet(
    prompt: BacktrackPendingSaveFullPrompt,
    onConfirmReplaceOldest: () -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        properties = ModalBottomSheetProperties(securePolicy = LocalSecureFlagPolicy.current),
        containerColor = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        modifier = Modifier.testTag("backtrack_storage_full_sheet"),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 24.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text(
                text = stringResource(R.string.backtrack_storage_full_title),
                style = MaterialTheme.typography.headlineSmall,
            )
            Text(
                text = stringResource(
                    R.string.backtrack_storage_full_message,
                    prompt.oldestExistingPath.name,
                ),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Button(
                onClick = onConfirmReplaceOldest,
                shape = CircleShape,
                modifier = Modifier
                    .fillMaxWidth()
                    .minimumInteractiveComponentSize()
                    .testTag("backtrack_replace_oldest_button"),
            ) {
                Text(text = stringResource(R.string.backtrack_replace_oldest_button))
            }
            OutlinedButton(
                onClick = onDismiss,
                shape = CircleShape,
                modifier = Modifier
                    .fillMaxWidth()
                    .minimumInteractiveComponentSize(),
            ) {
                Text(text = stringResource(R.string.dialog_cancel))
            }
        }
    }
}
