package com.compass.app.ui.compass

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ExploreOff
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.clickable
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.compass.app.R
import com.compass.app.sensors.DisturbanceLevel
import com.compass.app.sensors.SensorAccuracy
import com.compass.app.sensors.formatCelestialTurnDirectionLabel
import com.compass.app.sensors.roundedDegrees
import com.compass.app.utils.DirectionUtils
import com.compass.app.utils.VastuZone

private const val POSTURE_CROSSFADE_MS = 240

@Composable
internal fun ActiveCompassSection(
    headingDegrees: Float,
    accuracy: SensorAccuracy,
    isTrueNorthActive: Boolean,
    isUpright: Boolean,
    dialSize: Dp,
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
    backtrackBearingOnDialDegrees: Float?,
    isFacingBacktrack: Boolean,
    backtrackMarkerColor: Color,
    lockedBearingDegrees: Float?,
    showVastuZones: Boolean,
    activeVastuZone: VastuZone?,
    sunriseAzimuthOnDialDegrees: Float?,
    sunsetAzimuthOnDialDegrees: Float?,
    solarNoonAzimuthOnDialDegrees: Float?,
    onCalibrationTap: () -> Unit,
    dishashoolCenterOnDialDegrees: Float? = null,
    dishashoolHalfSpanDegrees: Float = 45f,
    estimatedUncertaintyDeg: Int? = null,
    disturbanceLevel: DisturbanceLevel = DisturbanceLevel.NONE,
    onDisturbanceInfoTap: (() -> Unit)? = null,
) {
    val displayDegrees = headingDegrees.roundedDegrees()
    val cardinalAbbr = DirectionUtils.getCardinalDirection(headingDegrees)
    val cardinalFull = DirectionUtils.getCardinalFullName(headingDegrees)
    val baseDialDesc = stringResource(R.string.compass_dial_description, displayDegrees, cardinalFull)
    val baseTapeDesc = stringResource(R.string.compass_tape_description, displayDegrees, cardinalFull)
    val sunHint = if (isSunAboveHorizon && sunAzimuthOnDialDegrees != null) {
        formatCelestialTurnDirectionLabel(
            bodyName = stringResource(R.string.sun_label),
            azimuthDeg = sunAzimuthOnDialDegrees,
            altitudeDeg = null,
            currentHeadingDeg = headingDegrees,
        )
    } else {
        null
    }
    val moonHint = if (isMoonAboveHorizon && moonAzimuthOnDialDegrees != null) {
        formatCelestialTurnDirectionLabel(
            bodyName = stringResource(R.string.moon_label),
            azimuthDeg = moonAzimuthOnDialDegrees,
            altitudeDeg = null,
            currentHeadingDeg = headingDegrees,
        )
    } else {
        null
    }
    val celestialSuffix = listOfNotNull(sunHint, moonHint).joinToString("; ")
    val dialDesc = if (celestialSuffix.isNotEmpty()) "$baseDialDesc ($celestialSuffix)" else baseDialDesc
    val tapeDesc = if (celestialSuffix.isNotEmpty()) "$baseTapeDesc ($celestialSuffix)" else baseTapeDesc
    val needsCalibration = accuracy == SensorAccuracy.LOW || accuracy == SensorAccuracy.UNRELIABLE

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Crossfade(
            targetState = isUpright,
            animationSpec = tween(durationMillis = POSTURE_CROSSFADE_MS),
            label = "compass_posture_crossfade",
        ) { upright ->
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                if (upright) {
                    CompassTape(
                        headingDegrees = headingDegrees,
                        contentDescriptionText = tapeDesc,
                        modifier = Modifier.testTag("compass_tape"),
                        isActive = true,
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
                        dishashoolCenterDegrees = dishashoolCenterOnDialDegrees,
                        dishashoolHalfSpanDegrees = dishashoolHalfSpanDegrees,
                    )

                    Spacer(modifier = Modifier.height(14.dp))

                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primaryContainer,
                    ) {
                        Text(
                            text = stringResource(R.string.vertical_mode_badge),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier
                                .padding(horizontal = 12.dp, vertical = 4.dp)
                                .testTag("vertical_mode_badge"),
                        )
                    }

                    Spacer(modifier = Modifier.height(6.dp))
                } else {
                    CompassDial(
                        headingDegrees = headingDegrees,
                        contentDescriptionText = dialDesc,
                        modifier = Modifier
                            .size(dialSize)
                            .testTag("compass_dial"),
                        isActive = true,
                        qiblaBearingOnDialDegrees = qiblaBearingOnDialDegrees,
                        isFacingQibla = isFacingQibla,
                        qiblaMarkerColor = qiblaMarkerColor,
                        sunAzimuthOnDialDegrees = sunAzimuthOnDialDegrees,
                        isSunAboveHorizon = isSunAboveHorizon,
                        moonAzimuthOnDialDegrees = moonAzimuthOnDialDegrees,
                        isMoonAboveHorizon = isMoonAboveHorizon,
                        targetBearingOnDialDegrees = targetBearingOnDialDegrees,
                        isFacingTarget = isFacingTarget,
                        targetMarkerColor = targetMarkerColor,
                        backtrackBearingOnDialDegrees = backtrackBearingOnDialDegrees,
                        isFacingBacktrack = isFacingBacktrack,
                        backtrackMarkerColor = backtrackMarkerColor,
                        lockedBearingDegrees = lockedBearingDegrees,
                        showVastuZones = showVastuZones,
                        activeVastuZone = activeVastuZone,
                        sunriseAzimuthOnDialDegrees = sunriseAzimuthOnDialDegrees,
                        sunsetAzimuthOnDialDegrees = sunsetAzimuthOnDialDegrees,
                        solarNoonAzimuthOnDialDegrees = solarNoonAzimuthOnDialDegrees,
                        dishashoolCenterOnDialDegrees = dishashoolCenterOnDialDegrees,
                        dishashoolHalfSpanDegrees = dishashoolHalfSpanDegrees,
                    )

                    Spacer(modifier = Modifier.height(14.dp))
                }
            }
        }

        Text(
            text = if (isTrueNorthActive) {
                stringResource(R.string.true_heading_label)
            } else {
                stringResource(R.string.magnetic_heading_label)
            },
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.testTag("heading_mode_label"),
        )

        Spacer(modifier = Modifier.height(4.dp))

        Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Text(
                text = stringResource(R.string.heading_degrees_format, displayDegrees),
                style = if (isUpright) {
                    MaterialTheme.typography.displayLarge.copy(
                        fontSize = MaterialTheme.typography.displayLarge.fontSize * 1.18f,
                    )
                } else {
                    MaterialTheme.typography.displayLarge
                },
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier
                    .alignByBaseline()
                    .testTag("heading_degrees_text"),
            )
            Text(
                text = cardinalAbbr,
                style = if (isUpright) {
                    MaterialTheme.typography.displayMedium.copy(
                        fontSize = MaterialTheme.typography.displayMedium.fontSize * 1.12f,
                    )
                } else {
                    MaterialTheme.typography.displayMedium
                },
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier
                    .alignByBaseline()
                    .testTag("cardinal_direction_text"),
            )
        }

        Spacer(modifier = Modifier.height(4.dp))

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = cardinalFull,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = "•",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.outline,
            )
            val statusLabel = when (accuracy) {
                SensorAccuracy.HIGH -> stringResource(R.string.accuracy_high)
                SensorAccuracy.MEDIUM -> stringResource(R.string.accuracy_medium)
                SensorAccuracy.LOW, SensorAccuracy.UNRELIABLE -> stringResource(R.string.compass_needs_calibration)
            }
            if (needsCalibration) {
                Surface(
                    onClick = onCalibrationTap,
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primaryContainer,
                ) {
                    Text(
                        text = statusLabel,
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier
                            .padding(horizontal = 10.dp, vertical = 4.dp)
                            .testTag("calibration_status_text"),
                    )
                }
            } else {
                Text(
                    text = statusLabel,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.testTag("calibration_status_text"),
                )
            }
            if (estimatedUncertaintyDeg != null) {
                Text(
                    text = "•",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.outline,
                )
                val showMildDot = disturbanceLevel == DisturbanceLevel.MILD
                val canExplain = disturbanceLevel != DisturbanceLevel.NONE && onDisturbanceInfoTap != null
                val mildDotDesc = stringResource(R.string.heading_mild_dot_description)
                val dotColor = Color(0xFFF59E0B)
                val uncertaintyRowModifier = if (canExplain) {
                    Modifier
                        .minimumInteractiveComponentSize()
                        .clip(CircleShape)
                        .clickable(onClick = { onDisturbanceInfoTap?.invoke() })
                        .semantics { contentDescription = mildDotDesc }
                        .padding(horizontal = 4.dp, vertical = 2.dp)
                        .testTag("heading_mild_disturbance_button")
                } else {
                    Modifier
                }
                Row(
                    modifier = uncertaintyRowModifier,
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    Text(
                        text = stringResource(R.string.heading_uncertainty_format, estimatedUncertaintyDeg),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.testTag("heading_uncertainty_text"),
                    )
                    if (showMildDot) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(dotColor)
                                .testTag("heading_mild_amber_dot"),
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun WaitingSensorSection(dialSize: Dp, isUpright: Boolean) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("waiting_sensor_state"),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(contentAlignment = Alignment.Center) {
            if (isUpright) {
                CompassTape(
                    headingDegrees = 0f,
                    contentDescriptionText = stringResource(R.string.waiting_for_sensor_title),
                    isActive = false,
                )
            } else {
                CompassDial(
                    headingDegrees = 0f,
                    contentDescriptionText = stringResource(R.string.waiting_for_sensor_title),
                    modifier = Modifier.size(dialSize),
                    isActive = false,
                )
            }
            CircularProgressIndicator(
                modifier = Modifier.size(36.dp),
                color = MaterialTheme.colorScheme.primary,
                strokeWidth = 3.dp,
            )
        }
        Spacer(modifier = Modifier.height(16.dp))
        Text(
            text = stringResource(R.string.waiting_for_sensor_title),
            style = MaterialTheme.typography.headlineSmall,
            color = MaterialTheme.colorScheme.onBackground,
            textAlign = TextAlign.Center,
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = stringResource(R.string.waiting_for_sensor_subtitle),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.widthIn(max = 320.dp),
        )
    }
}

@Composable
internal fun SensorUnavailableCard(
    title: String,
    subtitle: String,
    isDarkTheme: Boolean,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .widthIn(max = 380.dp),
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surface,
        shadowElevation = if (isDarkTheme) 0.dp else 2.dp,
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 24.dp, vertical = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Outlined.ExploreOff,
                    contentDescription = title,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(28.dp),
                )
            }
            Spacer(modifier = Modifier.height(16.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }
    }
}
