package com.compass.app.ui.compass

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.Sensors
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.compass.app.R
import com.compass.app.data.InterferenceSensitivity
import com.compass.app.data.NorthMode
import com.compass.app.location.LocationStatus
import com.compass.app.sensors.MagneticFieldStatus
import com.compass.app.sensors.OverallCompassStatus
import com.compass.app.sensors.SensorAccuracy
import com.compass.app.sensors.classifyMagneticFieldUt
import com.compass.app.sensors.combineCompassStatus
import com.compass.app.ui.theme.semanticErrorColors
import com.compass.app.ui.theme.semanticGoodColors
import com.compass.app.ui.theme.semanticWarningColors
import com.compass.app.utils.DeclinationUtils
import kotlin.math.roundToInt

internal val CompassCardCornerRadius = 22.dp
private const val GPS_ACCURACY_GOOD_METERS = 10f
private const val GPS_ACCURACY_MODERATE_METERS = 30f

/**
 * Material 3 warning banner displayed when STRONG magnetic disturbance persists for at least 3 s.
 * Includes Calibrate and Dismiss (10-minute snooze) actions.
 */
@Composable
fun MagneticInterferenceBanner(
    isDarkTheme: Boolean,
    modifier: Modifier = Modifier,
    message: String? = null,
    onCalibrate: (() -> Unit)? = null,
    onDismiss: (() -> Unit)? = null,
) {
    val (bgColor, fgColor) = semanticWarningColors(isDarkTheme)

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("magnetic_interference_banner"),
        shape = RoundedCornerShape(20.dp),
        color = bgColor,
        shadowElevation = if (isDarkTheme) 0.dp else 1.dp,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Icon(
                    imageVector = Icons.Outlined.WarningAmber,
                    contentDescription = null,
                    tint = fgColor,
                    modifier = Modifier.size(22.dp),
                )
                Text(
                    text = message ?: stringResource(R.string.heading_disturbance_warning),
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                    color = fgColor,
                )
            }
            if (onCalibrate != null || onDismiss != null) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (onDismiss != null) {
                        androidx.compose.material3.TextButton(
                            onClick = onDismiss,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("heading_warning_dismiss_button"),
                        ) {
                            Text(
                                text = stringResource(R.string.heading_warning_action_dismiss),
                                color = fgColor,
                                style = MaterialTheme.typography.labelLarge,
                            )
                        }
                    }
                    if (onCalibrate != null) {
                        androidx.compose.material3.TextButton(
                            onClick = onCalibrate,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("heading_warning_calibrate_button"),
                        ) {
                            Text(
                                text = stringResource(R.string.heading_warning_action_calibrate),
                                color = fgColor,
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Combined "Sensor status" Material 3 card presenting overall compass reliability,
 * compass accuracy, GPS accuracy, and ambient magnetic field strength.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SensorStatusCard(
    compassAccuracy: SensorAccuracy?,
    isMagneticInterference: Boolean,
    fieldMagnitudeUt: Float?,
    locationStatus: LocationStatus,
    isDarkTheme: Boolean,
    modifier: Modifier = Modifier,
    interferenceSensitivity: InterferenceSensitivity = InterferenceSensitivity.NORMAL,
    disturbanceLevel: com.compass.app.sensors.DisturbanceLevel = com.compass.app.sensors.DisturbanceLevel.NONE,
) {
    val fieldStatus = fieldMagnitudeUt?.takeIf { it.isFinite() }?.let {
        classifyMagneticFieldUt(it, interferenceSensitivity)
    }
    val baseStatus = combineCompassStatus(
        accuracy = compassAccuracy ?: SensorAccuracy.MEDIUM,
        isMagneticInterference = isMagneticInterference || fieldStatus == MagneticFieldStatus.INVALID,
    )
    val overallStatus = if (
        baseStatus == OverallCompassStatus.RELIABLE &&
        (disturbanceLevel == com.compass.app.sensors.DisturbanceLevel.MILD ||
            fieldStatus == MagneticFieldStatus.INTERFERENCE)
    ) {
        OverallCompassStatus.CHECK_CALIBRATION
    } else {
        baseStatus
    }

    val (overallBg, overallFg) = when (overallStatus) {
        OverallCompassStatus.RELIABLE -> semanticGoodColors(isDarkTheme)
        OverallCompassStatus.CHECK_CALIBRATION -> semanticWarningColors(isDarkTheme)
        OverallCompassStatus.INTERFERENCE -> semanticErrorColors(isDarkTheme)
    }

    val overallLabel = when (overallStatus) {
        OverallCompassStatus.RELIABLE -> stringResource(R.string.overall_status_reliable)
        OverallCompassStatus.CHECK_CALIBRATION -> stringResource(R.string.overall_status_check_calibration)
        OverallCompassStatus.INTERFERENCE -> stringResource(R.string.overall_status_interference)
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("sensor_status_card"),
        shape = RoundedCornerShape(CompassCardCornerRadius),
        color = MaterialTheme.colorScheme.surface,
        shadowElevation = if (isDarkTheme) 0.dp else 2.dp,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 8.dp),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Sensors,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp),
                    )
                    Text(
                        text = stringResource(R.string.sensor_status_title),
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }

                StatusPillChip(
                    label = overallLabel,
                    bgColor = overallBg,
                    fgColor = overallFg,
                    modifier = Modifier.testTag("overall_sensor_status_chip"),
                )
            }

            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                val (compBg, compFg) = when (compassAccuracy) {
                    SensorAccuracy.HIGH -> semanticGoodColors(isDarkTheme)
                    SensorAccuracy.MEDIUM, null -> semanticWarningColors(isDarkTheme)
                    SensorAccuracy.LOW, SensorAccuracy.UNRELIABLE -> semanticErrorColors(isDarkTheme)
                }
                val compText = when (compassAccuracy) {
                    SensorAccuracy.HIGH -> stringResource(R.string.accuracy_high)
                    SensorAccuracy.MEDIUM -> stringResource(R.string.accuracy_medium)
                    SensorAccuracy.LOW -> stringResource(R.string.accuracy_low)
                    SensorAccuracy.UNRELIABLE -> stringResource(R.string.accuracy_unreliable)
                    null -> stringResource(R.string.gps_accuracy_pending)
                }
                StatusPillChip(
                    label = "${stringResource(R.string.compass_accuracy_label)}: $compText",
                    bgColor = compBg,
                    fgColor = compFg,
                    modifier = Modifier.testTag("compass_accuracy_chip"),
                )

                val gpsAcc = (locationStatus as? LocationStatus.Granted)?.accuracyMeters
                val (gpsBg, gpsFg) = when (locationStatus) {
                    is LocationStatus.Granted -> accuracyColors(gpsAcc, isDarkTheme)
                    LocationStatus.Denied, LocationStatus.Unavailable -> semanticErrorColors(isDarkTheme)
                    else -> semanticWarningColors(isDarkTheme)
                }
                val gpsText = when (locationStatus) {
                    is LocationStatus.Granted -> gpsAcc?.let {
                        stringResource(R.string.gps_accuracy_format, it.roundToInt())
                    } ?: stringResource(R.string.gps_accuracy_pending)
                    LocationStatus.Denied, LocationStatus.Unavailable -> stringResource(R.string.gps_accuracy_unavailable)
                    else -> stringResource(R.string.gps_accuracy_pending)
                }
                StatusPillChip(
                    label = "${stringResource(R.string.gps_accuracy_label)}: $gpsText",
                    bgColor = gpsBg,
                    fgColor = gpsFg,
                    modifier = Modifier.testTag("sensor_card_gps_accuracy_chip"),
                )

                if (fieldMagnitudeUt != null && fieldMagnitudeUt.isFinite()) {
                    MagneticFieldChip(
                        fieldMagnitudeUt = fieldMagnitudeUt,
                        isDarkTheme = isDarkTheme,
                        interferenceSensitivity = interferenceSensitivity,
                    )
                }
            }
        }
    }
}

/**
 * Compact Material 3 card displaying the offline World Magnetic Model declination
 * and active North reference mode.
 */
@Composable
fun DeclinationModeCard(
    northMode: NorthMode,
    isTrueNorthActive: Boolean,
    declinationDegrees: Float?,
    fieldMagnitudeUt: Float?,
    isDarkTheme: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    interferenceSensitivity: InterferenceSensitivity = InterferenceSensitivity.NORMAL,
) {
    val declinationText = if (declinationDegrees != null) {
        stringResource(
            R.string.declination_value_format,
            DeclinationUtils.formatDeclination(declinationDegrees),
        )
    } else {
        stringResource(R.string.declination_pending)
    }

    val activeModeLabel = when {
        northMode == NorthMode.MAGNETIC_NORTH -> stringResource(R.string.mode_active_magnetic)
        isTrueNorthActive -> stringResource(R.string.mode_active_true)
        else -> stringResource(R.string.mode_fallback_magnetic)
    }

    Surface(
        onClick = onClick,
        modifier = modifier
            .fillMaxWidth()
            .minimumInteractiveComponentSize()
            .testTag("declination_mode_card"),
        shape = RoundedCornerShape(CompassCardCornerRadius),
        color = MaterialTheme.colorScheme.surface,
        shadowElevation = if (isDarkTheme) 0.dp else 2.dp,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.weight(1f),
            ) {
                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .clip(CircleShape)
                        .background(
                            if (isTrueNorthActive) {
                                MaterialTheme.colorScheme.primaryContainer
                            } else {
                                MaterialTheme.colorScheme.surfaceVariant
                            },
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Explore,
                        contentDescription = null,
                        tint = if (isTrueNorthActive) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        modifier = Modifier.size(20.dp),
                    )
                }

                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = declinationText,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.testTag("declination_value_text"),
                    )
                    Text(
                        text = activeModeLabel,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.testTag("active_mode_text"),
                    )
                }
            }

            if (fieldMagnitudeUt != null && fieldMagnitudeUt.isFinite()) {
                MagneticFieldChip(
                    fieldMagnitudeUt = fieldMagnitudeUt,
                    isDarkTheme = isDarkTheme,
                    interferenceSensitivity = interferenceSensitivity,
                )
            }
        }
    }
}

@Composable
internal fun StatusPillChip(
    label: String,
    bgColor: Color,
    fgColor: Color,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = CircleShape,
        color = bgColor,
        modifier = modifier,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(fgColor),
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                color = fgColor,
            )
        }
    }
}

@Composable
private fun MagneticFieldChip(
    fieldMagnitudeUt: Float,
    isDarkTheme: Boolean,
    interferenceSensitivity: InterferenceSensitivity = InterferenceSensitivity.NORMAL,
) {
    if (!fieldMagnitudeUt.isFinite()) return
    val status = classifyMagneticFieldUt(fieldMagnitudeUt, interferenceSensitivity)
    val (bgColor, fgColor) = when (status) {
        MagneticFieldStatus.GOOD -> semanticGoodColors(isDarkTheme)
        MagneticFieldStatus.INTERFERENCE -> semanticWarningColors(isDarkTheme)
        MagneticFieldStatus.INVALID -> semanticErrorColors(isDarkTheme)
    }

    Surface(
        shape = CircleShape,
        color = bgColor,
        modifier = Modifier.testTag("magnetic_field_ut_chip"),
    ) {
        Text(
            text = stringResource(R.string.magnetic_field_ut_format, fieldMagnitudeUt.roundToInt()),
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
            color = fgColor,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
        )
    }
}

internal fun accuracyColors(accuracyMeters: Float?, isDarkTheme: Boolean): Pair<Color, Color> =
    when {
        accuracyMeters == null -> semanticWarningColors(isDarkTheme)
        accuracyMeters < GPS_ACCURACY_GOOD_METERS -> semanticGoodColors(isDarkTheme)
        accuracyMeters < GPS_ACCURACY_MODERATE_METERS -> semanticWarningColors(isDarkTheme)
        else -> semanticErrorColors(isDarkTheme)
    }
