package com.compass.app.ui.planner

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.compass.app.R
import com.compass.app.data.CoordinateFormat
import com.compass.app.data.DistanceUnit
import com.compass.app.data.TimeFormat
import com.compass.app.utils.FindSpotResult
import com.compass.app.utils.FindSpotStatus
import com.compass.app.utils.Formatters
import com.compass.app.utils.PlannerBody
import com.compass.app.utils.PlannerEngine
import com.compass.app.utils.SensorPreset
import java.util.Calendar
import java.util.Locale
import kotlin.math.max
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun PlannerFindSpotTab(
    uiState: PlannerUiState,
    distanceUnit: DistanceUnit,
    coordinateFormat: CoordinateFormat,
    timeFormat: TimeFormat,
    onSelectSpotBody: (PlannerBody) -> Unit,
    onSpotTimeChanged: (Long) -> Unit,
    onNavigateSpotWithCompass: (name: String, lat: Double, lon: Double) -> Unit,
    onFocalLengthChanged: (Double) -> Unit,
    onSensorPresetChanged: (SensorPreset) -> Unit,
    onEditTargetClick: () -> Unit,
) {
    val hasTargetCoords = uiState.target.targetLat != null && uiState.target.targetLon != null
    val cal = remember(uiState.spotTimeMillis) {
        Calendar.getInstance().apply { timeInMillis = uiState.spotTimeMillis }
    }
    val currentMinutesOfDay = cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("planner_find_spot_list"),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (!hasTargetCoords) {
            item(key = "need_coords") {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.planner_spot_need_target_coords),
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        Button(
                            onClick = onEditTargetClick,
                            modifier = Modifier.minimumInteractiveComponentSize(),
                        ) {
                            Text(stringResource(R.string.planner_target_edit_button))
                        }
                    }
                }
            }
        } else {
            item(key = "spot_controls") {
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilterChip(
                                selected = uiState.spotBody == PlannerBody.SUN,
                                onClick = { onSelectSpotBody(PlannerBody.SUN) },
                                label = { Text(stringResource(R.string.planner_body_sun)) },
                                modifier = Modifier.testTag("planner_spot_sun_chip"),
                            )
                            FilterChip(
                                selected = uiState.spotBody == PlannerBody.MOON,
                                onClick = { onSelectSpotBody(PlannerBody.MOON) },
                                label = { Text(stringResource(R.string.planner_body_moon)) },
                                modifier = Modifier.testTag("planner_spot_moon_chip"),
                            )
                        }

                        Text(
                            text = PlannerFormatting.formatDateTime(uiState.spotTimeMillis, timeFormat),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                        )

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = { onSpotTimeChanged(uiState.spotTimeMillis - 86_400_000L) },
                                modifier = Modifier.weight(1f).minimumInteractiveComponentSize(),
                            ) {
                                Text(stringResource(R.string.planner_spot_prev_day))
                            }
                            OutlinedButton(
                                onClick = { onSpotTimeChanged(System.currentTimeMillis()) },
                                modifier = Modifier.weight(1f).minimumInteractiveComponentSize(),
                            ) {
                                Text(stringResource(R.string.planner_spot_today))
                            }
                            OutlinedButton(
                                onClick = { onSpotTimeChanged(uiState.spotTimeMillis + 86_400_000L) },
                                modifier = Modifier.weight(1f).minimumInteractiveComponentSize(),
                            ) {
                                Text(stringResource(R.string.planner_spot_next_day))
                            }
                        }

                        Slider(
                            value = currentMinutesOfDay.toFloat(),
                            onValueChange = { minVal ->
                                val newCal = Calendar.getInstance().apply {
                                    timeInMillis = uiState.spotTimeMillis
                                    set(Calendar.HOUR_OF_DAY, minVal.roundToInt() / 60)
                                    set(Calendar.MINUTE, minVal.roundToInt() % 60)
                                    set(Calendar.SECOND, 0)
                                }
                                onSpotTimeChanged(newCal.timeInMillis)
                            },
                            valueRange = 0f..1439f,
                            modifier = Modifier.fillMaxWidth().testTag("planner_spot_time_slider"),
                        )
                    }
                }
            }

            uiState.spotResult?.let { res ->
                item(key = "spot_result") {
                    FindSpotResultCard(
                        result = res,
                        targetName = uiState.target.name.ifBlank { stringResource(R.string.planner_target_default_name) },
                        distanceUnit = distanceUnit,
                        coordinateFormat = coordinateFormat,
                        onNavigateWithCompass = onNavigateSpotWithCompass,
                    )
                }
            }
        }

        item(key = "photo_helper") {
            PhotographyHelperCard(
                focalLengthMm = uiState.focalLengthMm,
                sensorPreset = uiState.sensorPreset,
                bodyAngularDiameterDeg = uiState.spotResult?.bodyPosition?.angularDiameterDeg ?: 0.533,
                targetHeightMeters = uiState.target.targetTopHeightMeters,
                standingDistanceMeters = uiState.spotResult?.standingDistanceMeters ?: uiState.target.distanceMeters,
                distanceUnit = distanceUnit,
                onFocalLengthChanged = onFocalLengthChanged,
                onSensorPresetChanged = onSensorPresetChanged,
            )
        }

        item(key = "spot_bottom_pad") {
            Spacer(modifier = Modifier.height(32.dp))
        }
    }
}

@Composable
private fun FindSpotResultCard(
    result: FindSpotResult,
    targetName: String,
    distanceUnit: DistanceUnit,
    coordinateFormat: CoordinateFormat,
    onNavigateWithCompass: (name: String, lat: Double, lon: Double) -> Unit,
) {
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = stringResource(R.string.planner_spot_standing_title),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
            )
            Text(
                text = String.format(
                    Locale.getDefault(),
                    "Body Az %.1f° · El %.1f° · Disc %.2f°",
                    result.bodyPosition.azimuthDeg,
                    result.bodyPosition.altitudeDeg,
                    result.bodyPosition.angularDiameterDeg,
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            when (result.status) {
                FindSpotStatus.VALID -> {
                    val dist = result.standingDistanceMeters ?: 0.0
                    val sLat = result.spotLat ?: 0.0
                    val sLon = result.spotLon ?: 0.0
                    Text(
                        text = stringResource(
                            R.string.planner_spot_distance_format,
                            PlannerFormatting.formatDistance(dist, distanceUnit),
                            result.bearingFromTargetDeg,
                        ),
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Text(
                        text = Formatters.formatCoordinatesLine(sLat, sLon, coordinateFormat),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    if (result.distanceFromObserverMeters != null && result.bearingFromObserverDeg != null) {
                        Text(
                            text = stringResource(
                                R.string.planner_spot_from_you_format,
                                PlannerFormatting.formatDistance(result.distanceFromObserverMeters, distanceUnit),
                                result.bearingFromObserverDeg,
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }

                    // Angular size preview of target vs body disc
                    if (result.targetAngularHeightDeg != null && result.targetAngularWidthDeg != null) {
                        Text(
                            text = stringResource(R.string.planner_spot_scale_title),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        AngularComparisonCanvas(
                            targetAngHeightDeg = result.targetAngularHeightDeg,
                            targetAngWidthDeg = result.targetAngularWidthDeg,
                            bodyAngDiamDeg = result.bodyPosition.angularDiameterDeg,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(110.dp)
                                .testTag("planner_spot_scale_canvas"),
                        )
                    }

                    Button(
                        onClick = { onNavigateWithCompass("$targetName spot", sLat, sLon) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .minimumInteractiveComponentSize()
                            .testTag("planner_spot_navigate_button"),
                    ) {
                        Icon(Icons.Outlined.Explore, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.size(6.dp))
                        Text(stringResource(R.string.planner_spot_navigate_compass))
                    }
                }

                FindSpotStatus.BODY_TOO_LOW -> {
                    Text(
                        text = stringResource(R.string.planner_spot_out_of_range_low, result.bodyPosition.altitudeDeg),
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Text(
                        text = stringResource(
                            R.string.planner_spot_valid_range_format,
                            PlannerFormatting.formatDistance(result.minRecommendedDistanceMeters, distanceUnit),
                            PlannerFormatting.formatDistance(result.maxRecommendedDistanceMeters, distanceUnit),
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                FindSpotStatus.BODY_TOO_HIGH -> {
                    Text(
                        text = stringResource(R.string.planner_spot_out_of_range_high, result.bodyPosition.altitudeDeg),
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Text(
                        text = stringResource(
                            R.string.planner_spot_valid_range_format,
                            PlannerFormatting.formatDistance(result.minRecommendedDistanceMeters, distanceUnit),
                            PlannerFormatting.formatDistance(result.maxRecommendedDistanceMeters, distanceUnit),
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                FindSpotStatus.INVALID_HEIGHT -> {
                    Text(
                        text = stringResource(R.string.planner_spot_invalid_height),
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
        }
    }
}

@Composable
private fun AngularComparisonCanvas(
    targetAngHeightDeg: Double,
    targetAngWidthDeg: Double,
    bodyAngDiamDeg: Double,
    modifier: Modifier = Modifier,
) {
    val bgColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
    val targetColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.35f)
    val strokeColor = MaterialTheme.colorScheme.onSurface
    val bodyColor = MaterialTheme.colorScheme.tertiary

    Canvas(modifier = modifier) {
        drawRect(color = bgColor, size = size)
        val maxDeg = max(targetAngHeightDeg + bodyAngDiamDeg, 1.5)
        val pxPerDeg = (size.height * 0.8f) / maxDeg.toFloat()
        val baselineY = size.height * 0.9f
        val cx = size.width * 0.5f

        val tH = (targetAngHeightDeg.toFloat() * pxPerDeg).coerceAtLeast(6f)
        val tW = (targetAngWidthDeg.toFloat() * pxPerDeg).coerceIn(8f, size.width * 0.6f)
        val bodyR = ((bodyAngDiamDeg * 0.5).toFloat() * pxPerDeg).coerceAtLeast(4f)

        // Body disc right at target top
        drawCircle(
            color = bodyColor,
            radius = bodyR,
            center = Offset(cx, baselineY - tH),
        )
        // Target rectangle
        drawRect(
            color = targetColor,
            topLeft = Offset(cx - tW * 0.5f, baselineY - tH),
            size = Size(tW, tH),
        )
        drawRect(
            color = strokeColor,
            topLeft = Offset(cx - tW * 0.5f, baselineY - tH),
            size = Size(tW, tH),
            style = Stroke(width = 2f),
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun PhotographyHelperCard(
    focalLengthMm: Double,
    sensorPreset: SensorPreset,
    bodyAngularDiameterDeg: Double,
    targetHeightMeters: Double,
    standingDistanceMeters: Double?,
    distanceUnit: DistanceUnit,
    onFocalLengthChanged: (Double) -> Unit,
    onSensorPresetChanged: (SensorPreset) -> Unit,
) {
    var focalText by remember(focalLengthMm) { mutableStateOf(focalLengthMm.roundToInt().toString()) }
    val framing = remember(focalLengthMm, sensorPreset, bodyAngularDiameterDeg, targetHeightMeters, standingDistanceMeters) {
        PlannerEngine.computeCameraFraming(
            focalLengthMm = focalLengthMm,
            sensorPreset = sensorPreset,
            bodyAngularDiameterDeg = bodyAngularDiameterDeg,
            targetHeightMeters = targetHeightMeters,
            standingDistanceMeters = standingDistanceMeters,
        )
    }

    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = Modifier.fillMaxWidth().testTag("planner_photo_helper_card"),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = Icons.Outlined.PhotoCamera,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                )
                Text(
                    text = stringResource(R.string.planner_photo_helper_title),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )
            }

            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = sensorPreset == SensorPreset.FULL_FRAME,
                    onClick = { onSensorPresetChanged(SensorPreset.FULL_FRAME) },
                    label = { Text(stringResource(R.string.planner_photo_sensor_ff)) },
                )
                FilterChip(
                    selected = sensorPreset == SensorPreset.APS_C,
                    onClick = { onSensorPresetChanged(SensorPreset.APS_C) },
                    label = { Text(stringResource(R.string.planner_photo_sensor_apsc)) },
                )
                FilterChip(
                    selected = sensorPreset == SensorPreset.PHONE_EQUIV,
                    onClick = { onSensorPresetChanged(SensorPreset.PHONE_EQUIV) },
                    label = { Text(stringResource(R.string.planner_photo_sensor_phone)) },
                )
            }

            OutlinedTextField(
                value = focalText,
                onValueChange = { raw ->
                    focalText = raw.take(4)
                    raw.trim().toDoubleOrNull()?.let { onFocalLengthChanged(it) }
                },
                label = { Text(stringResource(R.string.planner_photo_focal_label)) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("planner_photo_focal_input"),
            )

            Text(
                text = stringResource(
                    R.string.planner_photo_fov_format,
                    framing.horizontalFovDeg,
                    framing.verticalFovDeg,
                ),
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
            )
            Text(
                text = stringResource(R.string.planner_photo_disc_cover_format, framing.bodyFrameHeightPercent),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.primary,
            )
            if (framing.recommendedMinDistanceMeters != null && framing.recommendedMaxDistanceMeters != null) {
                Text(
                    text = stringResource(
                        R.string.planner_photo_rec_dist_format,
                        PlannerFormatting.formatDistance(framing.recommendedMinDistanceMeters, distanceUnit),
                        PlannerFormatting.formatDistance(framing.recommendedMaxDistanceMeters, distanceUnit),
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}
