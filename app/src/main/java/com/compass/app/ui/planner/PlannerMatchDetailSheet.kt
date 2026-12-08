package com.compass.app.ui.planner

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.CameraAlt
import androidx.compose.material.icons.outlined.MyLocation
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.ModalBottomSheetProperties
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.compass.app.R
import com.compass.app.data.TimeFormat
import com.compass.app.ui.common.LocalSecureFlagPolicy
import com.compass.app.utils.AlignmentMatch
import com.compass.app.utils.HorizonSample
import com.compass.app.utils.PlannerAstronomy
import com.compass.app.utils.PlannerBody
import com.compass.app.utils.PlannerEngine
import com.compass.app.utils.PlannerTargetSpec
import java.util.Locale
import kotlin.math.max
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PlannerMatchDetailSheet(
    match: AlignmentMatch,
    target: PlannerTargetSpec,
    observerLat: Double,
    observerLon: Double,
    observerElevationMeters: Double,
    applyRefraction: Boolean,
    timeFormat: TimeFormat,
    onOpenScout: () -> Unit,
    onOpenFindSpot: () -> Unit,
    onAddToCalendar: () -> Unit,
    onShareText: () -> Unit,
    onDismiss: () -> Unit,
) {
    val securePolicy = LocalSecureFlagPolicy.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val samples = remember(match.id, observerLat, observerLon, applyRefraction) {
        PlannerEngine.sampleHorizonPath(
            body = match.body,
            centerTimeMillis = match.timeMillis,
            observerLat = observerLat,
            observerLon = observerLon,
            observerElevationMeters = observerElevationMeters,
            applyRefraction = applyRefraction,
            halfSpanMinutes = 30,
            stepMinutes = 5,
        )
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        properties = ModalBottomSheetProperties(securePolicy = securePolicy),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            val bodyLabel = stringResource(
                if (match.body == PlannerBody.SUN) R.string.planner_body_sun else R.string.planner_body_moon,
            )
            Text(
                text = "$bodyLabel · ${PlannerFormatting.formatDateTime(match.timeMillis, timeFormat)}",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
            )

            Text(
                text = String.format(
                    Locale.getDefault(),
                    "Az %.1f° · El %.1f° · Err %.2f° · %s",
                    match.azimuthDeg,
                    match.altitudeDeg,
                    match.errorDeg,
                    PlannerFormatting.twilightLabel(match.twilightState),
                ),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            if (match.body == PlannerBody.MOON) {
                Text(
                    text = stringResource(
                        R.string.planner_match_moon_format,
                        match.phaseName,
                        (match.illuminationFraction * 100.0).roundToInt(),
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary,
                )
            }

            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    HorizonStripCanvas(
                        match = match,
                        target = target,
                        samples = samples,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(180.dp)
                            .testTag("planner_horizon_strip_canvas"),
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = stringResource(R.string.planner_detail_horizon_caption),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Button(
                    onClick = onOpenScout,
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize()
                        .testTag("planner_detail_scout_button"),
                ) {
                    Icon(Icons.Outlined.CameraAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.size(6.dp))
                    Text(stringResource(R.string.planner_detail_open_scout))
                }
                if (target.targetLat != null && target.targetLon != null) {
                    FilledTonalButton(
                        onClick = onOpenFindSpot,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("planner_detail_find_spot_button"),
                    ) {
                        Icon(Icons.Outlined.MyLocation, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.size(6.dp))
                        Text(stringResource(R.string.planner_detail_find_spot))
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedButton(
                    onClick = onAddToCalendar,
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize()
                        .testTag("planner_detail_calendar_button"),
                ) {
                    Icon(Icons.Outlined.CalendarMonth, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.size(6.dp))
                    Text(stringResource(R.string.planner_detail_add_calendar))
                }
                OutlinedButton(
                    onClick = onShareText,
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize()
                        .testTag("planner_detail_share_button"),
                ) {
                    Icon(Icons.Outlined.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.size(6.dp))
                    Text(stringResource(R.string.planner_detail_share))
                }
            }

            Spacer(modifier = Modifier.height(6.dp))
        }
    }
}

@Composable
private fun HorizonStripCanvas(
    match: AlignmentMatch,
    target: PlannerTargetSpec,
    samples: List<HorizonSample>,
    modifier: Modifier = Modifier,
) {
    val skyColor = MaterialTheme.colorScheme.surface
    val horizonColor = MaterialTheme.colorScheme.outline
    val targetFill = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.28f)
    val targetStroke = MaterialTheme.colorScheme.onSurface
    val pathColor = MaterialTheme.colorScheme.primary
    val bodyColor = if (match.body == PlannerBody.SUN) {
        MaterialTheme.colorScheme.tertiary
    } else {
        MaterialTheme.colorScheme.primary
    }

    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        if (w <= 0f || h <= 0f) return@Canvas

        // True isotropic angular scale so Sun/Moon disc (~0.53°) and target rectangle are proportional
        val maxAltSample = samples.maxOfOrNull { it.altitudeDeg } ?: match.altitudeDeg
        val spanAlt = max(10.0, max(target.topElevationDeg, maxAltSample) + 4.0)
        val minAlt = -2.0
        val maxAlt = minAlt + spanAlt
        val pxPerDeg = h / (maxAlt - minAlt).toFloat()
        val centerAz = target.azimuthDeg

        fun xForAz(azDeg: Double): Float {
            val dAz = PlannerAstronomy.shortestSignedDeltaDeg(centerAz, azDeg)
            return w * 0.5f + (dAz.toFloat() * pxPerDeg)
        }

        fun yForAlt(altDeg: Double): Float =
            h - ((altDeg - minAlt).toFloat() * pxPerDeg)

        drawRect(color = skyColor, size = size)

        // Horizon line (0°)
        val yHorizon = yForAlt(0.0)
        drawLine(
            color = horizonColor,
            start = Offset(0f, yHorizon),
            end = Offset(w, yHorizon),
            strokeWidth = 2f,
        )

        // Target silhouette rectangle in true angular width & height
        val targetWidthPx = (target.angularWidthDeg.coerceAtLeast(0.25).toFloat() * pxPerDeg).coerceAtLeast(6f)
        val targetTopY = yForAlt(target.topElevationDeg)
        val targetBottomY = yForAlt(target.baseElevationDeg.coerceAtMost(target.topElevationDeg))
        val targetLeft = w * 0.5f - targetWidthPx * 0.5f
        val rectH = (targetBottomY - targetTopY).coerceAtLeast(4f)
        drawRect(
            color = targetFill,
            topLeft = Offset(targetLeft, targetTopY),
            size = Size(targetWidthPx, rectH),
        )
        drawRect(
            color = targetStroke,
            topLeft = Offset(targetLeft, targetTopY),
            size = Size(targetWidthPx, rectH),
            style = Stroke(width = 2f),
        )

        // ±30 min body path
        if (samples.size >= 2) {
            val path = Path()
            samples.forEachIndexed { i, s ->
                val px = xForAz(s.azimuthDeg)
                val py = yForAlt(s.altitudeDeg)
                if (i == 0) path.moveTo(px, py) else path.lineTo(px, py)
            }
            drawPath(
                path = path,
                color = pathColor.copy(alpha = 0.7f),
                style = Stroke(
                    width = 3f,
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f), 0f),
                ),
            )
            // Time tick dots every 10 min
            samples.filter { it.offsetMinutes % 10 == 0 && it.offsetMinutes != 0 }.forEach { s ->
                drawCircle(
                    color = pathColor,
                    radius = 4f,
                    center = Offset(xForAz(s.azimuthDeg), yForAlt(s.altitudeDeg)),
                )
            }
        }

        // Body disc drawn to true angular scale (~0.53° diameter)
        val bodyCenter = Offset(xForAz(match.azimuthDeg), yForAlt(match.altitudeDeg))
        val discRadiusPx = ((match.angularDiameterDeg * 0.5).toFloat() * pxPerDeg).coerceAtLeast(4f)
        drawCircle(
            color = bodyColor.copy(alpha = 0.25f),
            radius = discRadiusPx * 1.9f,
            center = bodyCenter,
        )
        drawCircle(
            color = bodyColor,
            radius = discRadiusPx,
            center = bodyCenter,
        )
    }
}
