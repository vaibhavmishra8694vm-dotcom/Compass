package com.compass.app.ui.planner

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CameraAlt
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.compass.app.R
import com.compass.app.data.HeadingSmoothing
import com.compass.app.data.TimeFormat
import com.compass.app.data.VerticalMode
import com.compass.app.sensors.CompassSensorStatus
import com.compass.app.sensors.rememberCompassHeading
import com.compass.app.sensors.rememberSkyOrientation
import com.compass.app.ui.ar.CameraXPreviewSurface
import com.compass.app.utils.DirectionUtils
import com.compass.app.utils.PermissionManager
import com.compass.app.utils.PlannerAstronomy
import com.compass.app.utils.PlannerBody
import com.compass.app.utils.PlannerEngine
import java.util.Calendar
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Live Scout Mode tab:
 * - Uses CameraX preview + upright heading + pitch when camera permission is granted and camera is available.
 * - Gracefully falls back to a flat heading-driven horizon strip when camera is denied/absent or toggled off.
 * - Draws the full-day Sun/Moon arc with hourly ticks, target alignment marker, and live body position
 *   driven by the time-of-day slider.
 */
@Composable
internal fun PlannerScoutTab(
    uiState: PlannerUiState,
    declinationDegrees: Float?,
    smoothing: HeadingSmoothing,
    applyRefraction: Boolean,
    timeFormat: TimeFormat,
    onSelectScoutBody: (PlannerBody) -> Unit,
    onScoutTimeChanged: (Long) -> Unit,
) {
    val context = LocalContext.current
    var cameraGranted by remember { mutableStateOf(PermissionManager.canAccessCameraHardware(context)) }
    var useCameraMode by remember { mutableStateOf(cameraGranted) }
    var cameraUnavailable by remember { mutableStateOf(false) }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        cameraGranted = granted && PermissionManager.canAccessCameraHardware(context)
        if (cameraGranted) useCameraMode = true
    }

    val compassState = rememberCompassHeading(
        smoothing = smoothing,
        verticalMode = VerticalMode.ALWAYS_VERTICAL,
        interferenceWarningEnabled = false,
    )
    val magHeading = (compassState.sensorStatus as? CompassSensorStatus.Active)?.headingDegrees
    val trueHeading = magHeading?.let { DirectionUtils.normalizeAngle(it + (declinationDegrees ?: 0f)) }
    val orientation by rememberSkyOrientation(
        enabled = true,
        compassAzimuthDeg = trueHeading,
        smoothing = smoothing,
        declinationDeg = (declinationDegrees ?: 0f).toDouble(),
    )

    val obsLat = uiState.observerLat ?: 0.0
    val obsLon = uiState.observerLon ?: 0.0
    val dayStartMillis = remember(uiState.scoutTimeMillis) {
        Calendar.getInstance().apply {
            timeInMillis = uiState.scoutTimeMillis
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }
    val minutesOfDay = remember(uiState.scoutTimeMillis, dayStartMillis) {
        ((uiState.scoutTimeMillis - dayStartMillis) / 60_000L).toInt().coerceIn(0, 1439)
    }

    val dayArc = remember(uiState.scoutBody, dayStartMillis, obsLat, obsLon, applyRefraction) {
        PlannerEngine.sampleDayArc(
            body = uiState.scoutBody,
            dayStartMillis = dayStartMillis,
            observerLat = obsLat,
            observerLon = obsLon,
            observerElevationMeters = uiState.observerElevationMeters,
            applyRefraction = applyRefraction,
            stepMinutes = 30,
        )
    }

    val activeBodyPos = remember(uiState.scoutBody, uiState.scoutTimeMillis, obsLat, obsLon, applyRefraction) {
        PlannerAstronomy.bodyAzAlt(
            body = uiState.scoutBody,
            timeMillis = uiState.scoutTimeMillis,
            latDeg = obsLat,
            lonDeg = obsLon,
            elevationMeters = uiState.observerElevationMeters,
            applyRefraction = applyRefraction,
        )
    }

    val isCameraActive = useCameraMode && cameraGranted && !cameraUnavailable

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        // Top mode + body selector row
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            FilterChip(
                selected = uiState.scoutBody == PlannerBody.SUN,
                onClick = { onSelectScoutBody(PlannerBody.SUN) },
                label = { Text(stringResource(R.string.planner_body_sun)) },
                modifier = Modifier.testTag("planner_scout_sun_chip"),
            )
            FilterChip(
                selected = uiState.scoutBody == PlannerBody.MOON,
                onClick = { onSelectScoutBody(PlannerBody.MOON) },
                label = { Text(stringResource(R.string.planner_body_moon)) },
                modifier = Modifier.testTag("planner_scout_moon_chip"),
            )
            Spacer(modifier = Modifier.weight(1f))
            FilterChip(
                selected = isCameraActive,
                onClick = {
                    if (!cameraGranted && !cameraUnavailable) {
                        cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                    } else if (!cameraUnavailable) {
                        useCameraMode = !useCameraMode
                    }
                },
                leadingIcon = { Icon(Icons.Outlined.CameraAlt, contentDescription = null, modifier = Modifier.size(16.dp)) },
                label = {
                    Text(
                        stringResource(
                            if (isCameraActive) R.string.planner_scout_mode_camera else R.string.planner_scout_mode_strip,
                        ),
                    )
                },
                modifier = Modifier.testTag("planner_scout_camera_toggle"),
            )
        }

        // Viewport (CameraX + AR overlay OR flat heading-driven horizon strip)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .clip(RoundedCornerShape(20.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant),
        ) {
            if (isCameraActive) {
                CameraXPreviewSurface(
                    onCameraBound = {},
                    onCameraUnavailable = { cameraUnavailable = true },
                    modifier = Modifier.fillMaxSize(),
                )
            }

            val arcColor = MaterialTheme.colorScheme.primary
            val bodyColor = if (uiState.scoutBody == PlannerBody.SUN) {
                MaterialTheme.colorScheme.tertiary
            } else {
                MaterialTheme.colorScheme.primary
            }
            val targetColor = MaterialTheme.colorScheme.secondary
            val horizonColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f)
            val centerAz = orientation.azimuthDeg
            val centerAlt = if (isCameraActive) orientation.altitudeDeg else 20.0
            val fovH = 65.0
            val fovV = 50.0

            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("planner_scout_overlay_canvas"),
            ) {
                val w = size.width
                val h = size.height
                if (w <= 0f || h <= 0f) return@Canvas

                val pxPerDegX = w / fovH.toFloat()
                val pxPerDegY = h / fovV.toFloat()

                fun project(azDeg: Double, altDeg: Double): Offset? {
                    val dAz = PlannerAstronomy.shortestSignedDeltaDeg(centerAz, azDeg)
                    val dAlt = altDeg - centerAlt
                    if (abs(dAz) > fovH * 0.85 || abs(dAlt) > fovV * 0.85) return null
                    val x = w * 0.5f + dAz.toFloat() * pxPerDegX
                    val y = h * 0.5f - dAlt.toFloat() * pxPerDegY
                    return Offset(x, y)
                }

                // Horizon line (alt = 0°)
                val horizonY = h * 0.5f - (0.0 - centerAlt).toFloat() * pxPerDegY
                if (horizonY in 0f..h) {
                    drawLine(
                        color = horizonColor,
                        start = Offset(0f, horizonY),
                        end = Offset(w, horizonY),
                        strokeWidth = 2f,
                    )
                }

                // Center aiming crosshair
                drawCircle(
                    color = horizonColor,
                    radius = 16.dp.toPx(),
                    center = Offset(w * 0.5f, h * 0.5f),
                    style = Stroke(width = 1.5.dp.toPx()),
                )

                // Day trajectory arc (points above -2°)
                var currentPath = Path()
                var hasStarted = false
                dayArc.forEachIndexed { idx, pt ->
                    val projected = if (pt.altitudeDeg >= -2.0) project(pt.azimuthDeg, pt.altitudeDeg) else null
                    if (projected != null) {
                        if (!hasStarted) {
                            currentPath.moveTo(projected.x, projected.y)
                            hasStarted = true
                        } else {
                            currentPath.lineTo(projected.x, projected.y)
                        }
                        // Hourly tick dots (every 2nd 30-min sample)
                        if (idx % 2 == 0) {
                            drawCircle(
                                color = arcColor,
                                radius = 4.dp.toPx(),
                                center = projected,
                            )
                        }
                    } else if (hasStarted) {
                        drawPath(currentPath, color = arcColor.copy(alpha = 0.85f), style = Stroke(width = 3.dp.toPx()))
                        currentPath = Path()
                        hasStarted = false
                    }
                }
                if (hasStarted) {
                    drawPath(currentPath, color = arcColor.copy(alpha = 0.85f), style = Stroke(width = 3.dp.toPx()))
                }

                // Target alignment marker
                project(uiState.target.azimuthDeg, uiState.target.topElevationDeg)?.let { tPt ->
                    drawCircle(
                        color = targetColor,
                        radius = 12.dp.toPx(),
                        center = tPt,
                        style = Stroke(width = 2.5.dp.toPx()),
                    )
                    drawLine(
                        color = targetColor,
                        start = Offset(tPt.x, tPt.y),
                        end = Offset(tPt.x, horizonY.coerceIn(0f, h)),
                        strokeWidth = 2.dp.toPx(),
                    )
                }

                // Selected-time Sun/Moon position marker
                project(activeBodyPos.azimuthDeg, activeBodyPos.altitudeDeg)?.let { bPt ->
                    drawCircle(
                        color = bodyColor.copy(alpha = 0.28f),
                        radius = 18.dp.toPx(),
                        center = bPt,
                    )
                    drawCircle(
                        color = bodyColor,
                        radius = 9.dp.toPx(),
                        center = bPt,
                    )
                }
            }

            // Live aiming + body readout HUD
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.88f),
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(10.dp),
            ) {
                val bodyName = stringResource(
                    if (uiState.scoutBody == PlannerBody.SUN) R.string.planner_body_sun else R.string.planner_body_moon,
                )
                Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)) {
                    Text(
                        text = stringResource(
                            R.string.planner_scout_live_readout_format,
                            orientation.azimuthDeg,
                            orientation.altitudeDeg,
                        ),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = stringResource(
                            R.string.planner_scout_body_readout_format,
                            bodyName,
                            activeBodyPos.azimuthDeg,
                            activeBodyPos.altitudeDeg,
                        ),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }
        }

        // Bottom time slider card
        Card(
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = PlannerFormatting.formatDateOnly(uiState.scoutTimeMillis),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Medium,
                    )
                    Text(
                        text = PlannerFormatting.formatTimeOnly(uiState.scoutTimeMillis, timeFormat),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                Slider(
                    value = minutesOfDay.toFloat(),
                    onValueChange = { m ->
                        onScoutTimeChanged(dayStartMillis + m.roundToInt() * 60_000L)
                    },
                    valueRange = 0f..1439f,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("planner_scout_time_slider"),
                )
            }
        }
    }
}
