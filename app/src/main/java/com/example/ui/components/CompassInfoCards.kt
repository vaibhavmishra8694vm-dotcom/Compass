package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Brightness3
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.GpsFixed
import androidx.compose.material.icons.outlined.LocationOff
import androidx.compose.material.icons.outlined.Mosque
import androidx.compose.material.icons.outlined.MyLocation
import androidx.compose.material.icons.outlined.NightsStay
import androidx.compose.material.icons.outlined.Sensors
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material.icons.outlined.WbSunny
import androidx.compose.material.icons.outlined.WbTwilight
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.AltitudeUnit
import com.example.data.CoordinateFormat
import com.example.data.DistanceUnit
import com.example.data.InterferenceSensitivity
import com.example.data.NorthMode
import com.example.data.TimeFormat
import com.example.location.LocationStatus
import com.example.sensors.MagneticFieldStatus
import com.example.sensors.OverallCompassStatus
import com.example.sensors.SensorAccuracy
import com.example.sensors.classifyMagneticFieldUt
import com.example.sensors.combineCompassStatus
import com.example.ui.theme.qiblaAccentColor
import com.example.ui.theme.semanticErrorColors
import com.example.ui.theme.semanticGoodColors
import com.example.ui.theme.semanticWarningColors
import com.example.utils.CelestialPosition
import com.example.utils.DeclinationUtils
import com.example.utils.Formatters
import com.example.utils.GoldenBlueHourTimes
import com.example.utils.MoonPhaseInfo
import com.example.utils.SunMoonUtils
import com.example.utils.SunTimes
import kotlin.math.roundToInt

private val CardCornerRadius = 22.dp

/**
 * Material 3 warning banner displayed when magnetic field readings remain outside 25..65 uT
 * for ~1.5 seconds. Uses soft tonal surface elevation without harsh borders.
 */
@Composable
fun MagneticInterferenceBanner(
    isDarkTheme: Boolean,
    modifier: Modifier = Modifier,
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
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 14.dp),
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
                text = stringResource(R.string.magnetic_interference_warning),
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                color = fgColor,
            )
        }
    }
}

/**
 * Material 3 card showing Sun/Moon azimuth & altitude, sunrise/sunset in device local time,
 * and Moon phase with illumination percentage. Falls back to a friendly location prompt if needed.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SunMoonInfoCard(
    locationStatus: LocationStatus,
    sunPosition: CelestialPosition?,
    moonPosition: CelestialPosition?,
    sunTimes: SunTimes?,
    moonPhase: MoonPhaseInfo?,
    onRequestLocation: () -> Unit,
    modifier: Modifier = Modifier,
    goldenBlueHours: GoldenBlueHourTimes? = null,
    timeFormat: TimeFormat = TimeFormat.HOUR_12,
) {

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("sun_moon_info_card"),
        shape = RoundedCornerShape(CardCornerRadius),
        color = MaterialTheme.colorScheme.surface,
        shadowElevation = 2.dp,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            if (locationStatus is LocationStatus.Granted &&
                sunPosition != null &&
                moonPosition != null &&
                sunTimes != null &&
                moonPhase != null
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.WbSunny,
                        contentDescription = null,
                        tint = Color(0xFFFBBF24),
                        modifier = Modifier.size(18.dp),
                    )
                    Text(
                        text = stringResource(R.string.sun_moon_card_title),
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }

                // Sun position & sunrise/sunset times
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                        modifier = Modifier.padding(end = 12.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.sun_label),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            text = stringResource(
                                R.string.celestial_pos_format,
                                sunPosition.azimuthDegrees.roundToInt() % 360,
                                sunPosition.altitudeDegrees,
                            ),
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.testTag("sun_position_text"),
                        )
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        Column(horizontalAlignment = Alignment.Start) {
                            Text(
                                text = stringResource(R.string.sunrise_label),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Text(
                                text = sunTimes.sunriseMillis?.let {
                                    Formatters.formatClockTime(it, timeFormat)
                                } ?: stringResource(R.string.polar_time_unavailable),
                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.testTag("sunrise_time_text"),
                            )
                        }
                        Column(horizontalAlignment = Alignment.Start) {
                            Text(
                                text = stringResource(R.string.sunset_label),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Text(
                                text = sunTimes.sunsetMillis?.let {
                                    Formatters.formatClockTime(it, timeFormat)
                                } ?: stringResource(R.string.polar_time_unavailable),
                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.testTag("sunset_time_text"),
                            )
                        }
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))

                // Moon position & phase with illumination percentage
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.padding(end = 12.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.NightsStay,
                            contentDescription = null,
                            tint = Color(0xFF93C5FD),
                            modifier = Modifier.size(18.dp),
                        )
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = stringResource(R.string.moon_label),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Text(
                                text = stringResource(
                                    R.string.celestial_pos_format,
                                    moonPosition.azimuthDegrees.roundToInt() % 360,
                                    moonPosition.altitudeDegrees,
                                ),
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.testTag("moon_position_text"),
                            )
                        }
                    }

                    Text(
                        text = stringResource(
                            R.string.moon_phase_format,
                            moonPhase.phaseName,
                            SunMoonUtils.formatPercent(moonPhase.illuminationFraction),
                        ),
                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier
                            .align(Alignment.CenterVertically)
                            .testTag("moon_phase_text"),
                    )
                }

                if (goldenBlueHours != null) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))
                    GoldenBlueHoursSection(
                        times = goldenBlueHours,
                        timeFormat = timeFormat,
                    )
                }
            } else {
                val showAction = locationStatus is LocationStatus.Idle || locationStatus is LocationStatus.Denied
                val buttonText = if (locationStatus is LocationStatus.Denied) {
                    stringResource(R.string.retry_button)
                } else {
                    stringResource(R.string.enable_gps_button)
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.surfaceVariant),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.WbSunny,
                            contentDescription = null,
                            tint = Color(0xFFFBBF24),
                            modifier = Modifier.size(20.dp),
                        )
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = stringResource(R.string.sun_moon_location_needed_title),
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = stringResource(R.string.sun_moon_location_needed_subtitle),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }

                if (showAction) {
                    OutlinedButton(
                        onClick = onRequestLocation,
                        modifier = Modifier
                            .fillMaxWidth()
                            .minimumInteractiveComponentSize()
                            .testTag("sun_moon_enable_location_button"),
                        shape = CircleShape,
                    ) {
                        Text(text = buttonText)
                    }
                }
            }
        }
    }
}

@Composable
private fun GoldenBlueHoursSection(
    times: GoldenBlueHourTimes,
    timeFormat: TimeFormat,
) {
    val polar = stringResource(R.string.polar_time_unavailable)
    fun formatWindow(startMs: Long?, endMs: Long?): String {
        if (startMs == null || endMs == null) return polar
        return "${Formatters.formatClockTime(startMs, timeFormat)} – ${Formatters.formatClockTime(endMs, timeFormat)}"
    }

    val goldenMorning = formatWindow(times.morningGoldenStartMillis, times.morningGoldenEndMillis)
    val goldenEvening = formatWindow(times.eveningGoldenStartMillis, times.eveningGoldenEndMillis)
    val blueMorning = formatWindow(times.morningBlueStartMillis, times.morningBlueEndMillis)
    val blueEvening = formatWindow(times.eveningBlueStartMillis, times.eveningBlueEndMillis)

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        PhotographyWindowRow(
            icon = Icons.Outlined.WbTwilight,
            iconTint = Color(0xFFF59E0B),
            label = stringResource(R.string.golden_hour_label),
            windowsText = stringResource(R.string.morning_evening_range_format, goldenMorning, goldenEvening),
            testTag = "golden_hour_text",
        )
        PhotographyWindowRow(
            icon = Icons.Outlined.Brightness3,
            iconTint = Color(0xFF60A5FA),
            label = stringResource(R.string.blue_hour_label),
            windowsText = stringResource(R.string.morning_evening_range_format, blueMorning, blueEvening),
            testTag = "blue_hour_text",
        )
    }
}

@Composable
private fun PhotographyWindowRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    iconTint: Color,
    label: String,
    windowsText: String,
    testTag: String,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = iconTint,
            modifier = Modifier.size(16.dp),
        )
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = windowsText,
                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.testTag(testTag),
            )
        }
    }
}

/**
 * Combined "Sensor status" Material 3 card presenting:
 * - Overall combined status ("Reliable", "Check calibration", or "Interference")
 * - Compass accuracy chip (High=green, Medium=yellow, Low/Unreliable=red)
 * - GPS accuracy chip (green < 10m, yellow < 30m, red >= 30m)
 * - Ambient magnetic field strength chip (e.g. "48 uT")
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
) {
    val overallStatus = combineCompassStatus(
        accuracy = compassAccuracy ?: SensorAccuracy.MEDIUM,
        isMagneticInterference = isMagneticInterference,
    )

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
        shape = RoundedCornerShape(CardCornerRadius),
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
                // Compass accuracy chip: High (green), Medium (yellow), Low/Unreliable (red)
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

                // GPS accuracy chip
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

                if (fieldMagnitudeUt != null) {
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

@Composable
private fun StatusPillChip(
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

/**
 * Material 3 card shown when Qibla mode is active. Displays bearing + haversine distance
 * and highlights in green with "Facing Qibla" when aligned within ±3°.
 */
@Composable
fun QiblaInfoCard(
    locationStatus: LocationStatus,
    qiblaBearingDegrees: Double?,
    qiblaDistanceKm: Double?,
    distanceUnit: DistanceUnit,
    isFacingQibla: Boolean,
    isDarkTheme: Boolean,
    onRequestLocation: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val (goodBg, goodFg) = semanticGoodColors(isDarkTheme)
    val accent = qiblaAccentColor(isDarkTheme = isDarkTheme, isAligned = isFacingQibla)

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("qibla_info_card"),
        shape = RoundedCornerShape(CardCornerRadius),
        color = if (isFacingQibla) goodBg.copy(alpha = 0.45f) else MaterialTheme.colorScheme.surface,
        shadowElevation = if (isDarkTheme || isFacingQibla) 0.dp else 2.dp,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 18.dp),
        ) {
            if (locationStatus is LocationStatus.Granted && qiblaBearingDegrees != null && qiblaDistanceKm != null) {
                val roundedBearing = (qiblaBearingDegrees.roundToInt()) % 360
                val formattedDistance = Formatters.formatDistance(qiblaDistanceKm, distanceUnit)

                Row(
                    modifier = Modifier.fillMaxWidth(),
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
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(
                                    if (isFacingQibla) goodBg else MaterialTheme.colorScheme.surfaceVariant
                                ),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Mosque,
                                contentDescription = null,
                                tint = accent,
                                modifier = Modifier.size(20.dp),
                            )
                        }

                        Text(
                            text = stringResource(R.string.qibla_summary_format, roundedBearing, formattedDistance),
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.testTag("qibla_summary_text"),
                        )
                    }

                    if (isFacingQibla) {
                        Surface(
                            shape = CircleShape,
                            color = goodBg,
                            modifier = Modifier.testTag("facing_qibla_badge"),
                        ) {
                            Text(
                                text = stringResource(R.string.facing_qibla_badge),
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = goodFg,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                            )
                        }
                    }
                }
            } else {
                val showAction = locationStatus is LocationStatus.Idle || locationStatus is LocationStatus.Denied
                val buttonText = if (locationStatus is LocationStatus.Denied) {
                    stringResource(R.string.retry_button)
                } else {
                    stringResource(R.string.enable_gps_button)
                }

                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.surfaceVariant),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Mosque,
                                contentDescription = null,
                                tint = accent,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = stringResource(R.string.qibla_location_needed_title),
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = stringResource(R.string.qibla_location_needed_subtitle),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }

                    if (showAction) {
                        OutlinedButton(
                            onClick = onRequestLocation,
                            modifier = Modifier
                                .fillMaxWidth()
                                .minimumInteractiveComponentSize()
                                .testTag("qibla_enable_location_button"),
                            shape = CircleShape,
                        ) {
                            Text(text = buttonText)
                        }
                    }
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
        shape = RoundedCornerShape(CardCornerRadius),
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

            if (fieldMagnitudeUt != null) {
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
private fun MagneticFieldChip(
    fieldMagnitudeUt: Float,
    isDarkTheme: Boolean,
    interferenceSensitivity: InterferenceSensitivity = InterferenceSensitivity.NORMAL,
) {
    val status = classifyMagneticFieldUt(fieldMagnitudeUt, interferenceSensitivity)
    val (bgColor, fgColor) = when (status) {
        MagneticFieldStatus.GOOD -> semanticGoodColors(isDarkTheme)
        MagneticFieldStatus.INTERFERENCE -> semanticWarningColors(isDarkTheme)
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

/**
 * Material 3 GPS info panel card below the dial showing latitude/longitude (4 decimals),
 * altitude, color-coded accuracy chip, and graceful permission / waiting / denied states.
 */
@Composable
fun GpsInfoCard(
    locationStatus: LocationStatus,
    altitudeUnit: AltitudeUnit,
    coordinateFormat: CoordinateFormat,
    isDarkTheme: Boolean,
    onRequestLocation: () -> Unit,
    modifier: Modifier = Modifier,
    privacyModeEnabled: Boolean = false,
    onCopyCoordinates: ((LocationStatus.Granted) -> Unit)? = null,
    onShareLocation: ((LocationStatus.Granted) -> Unit)? = null,
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("gps_info_card"),
        shape = RoundedCornerShape(CardCornerRadius),
        color = MaterialTheme.colorScheme.surface,
        shadowElevation = if (isDarkTheme) 0.dp else 2.dp,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 20.dp),
        ) {
            when (locationStatus) {
                is LocationStatus.Granted -> {
                    GrantedLocationContent(
                        location = locationStatus,
                        altitudeUnit = altitudeUnit,
                        coordinateFormat = coordinateFormat,
                        isDarkTheme = isDarkTheme,
                        privacyModeEnabled = privacyModeEnabled,
                        onCopyCoordinates = onCopyCoordinates,
                        onShareLocation = onShareLocation,
                    )
                }

                LocationStatus.Idle -> {
                    LocationPromptContent(
                        title = stringResource(R.string.enable_gps_title),
                        subtitle = stringResource(R.string.enable_gps_subtitle),
                        buttonLabel = stringResource(R.string.enable_gps_button),
                        icon = Icons.Outlined.MyLocation,
                        onAction = onRequestLocation,
                        buttonTestTag = "enable_gps_button",
                    )
                }

                LocationStatus.Requesting,
                LocationStatus.WaitingForFix -> {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("gps_waiting_row"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(22.dp),
                            strokeWidth = 2.5.dp,
                            color = MaterialTheme.colorScheme.primary,
                        )
                        Text(
                            text = stringResource(R.string.location_waiting_message),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }

                LocationStatus.Denied -> {
                    LocationPromptContent(
                        title = stringResource(R.string.location_denied_title),
                        subtitle = stringResource(R.string.location_denied_subtitle),
                        buttonLabel = stringResource(R.string.retry_button),
                        icon = Icons.Outlined.LocationOff,
                        onAction = onRequestLocation,
                        isOutlinedAction = true,
                        buttonTestTag = "retry_location_button",
                    )
                }

                LocationStatus.Unavailable -> {
                    LocationStatusMessageOnly(
                        title = stringResource(R.string.location_unavailable_title),
                        subtitle = stringResource(R.string.location_unavailable_subtitle),
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun GrantedLocationContent(
    location: LocationStatus.Granted,
    altitudeUnit: AltitudeUnit,
    coordinateFormat: CoordinateFormat,
    isDarkTheme: Boolean,
    privacyModeEnabled: Boolean,
    onCopyCoordinates: ((LocationStatus.Granted) -> Unit)?,
    onShareLocation: ((LocationStatus.Granted) -> Unit)?,
) {
    var isRevealed by remember { mutableStateOf(false) }
    LaunchedEffect(privacyModeEnabled) {
        isRevealed = false
    }

    val isMasked = privacyModeEnabled && !isRevealed
    val (latText, lonText) = if (isMasked) {
        Formatters.MASKED_COORDINATE_PLACEHOLDER to Formatters.MASKED_COORDINATE_PLACEHOLDER
    } else {
        Formatters.formatCoordinates(
            latitude = location.latitude,
            longitude = location.longitude,
            format = coordinateFormat,
        )
    }
    val altText = location.altitudeMeters?.let {
        Formatters.formatAltitude(it, altitudeUnit)
    } ?: stringResource(R.string.altitude_unavailable)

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
                imageVector = Icons.Outlined.GpsFixed,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp),
            )
            Text(
                text = stringResource(R.string.gps_card_title),
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface,
            )
        }

        GpsAccuracyChip(
            accuracyMeters = location.accuracyMeters,
            isDarkTheme = isDarkTheme,
        )
    }

    Spacer(modifier = Modifier.height(16.dp))

    FlowRow(
        modifier = Modifier
            .fillMaxWidth()
            .then(
                if (privacyModeEnabled) {
                    Modifier
                        .clip(RoundedCornerShape(14.dp))
                        .minimumInteractiveComponentSize()
                        .clickable(role = Role.Button) { isRevealed = !isRevealed }
                        .padding(vertical = 4.dp)
                } else {
                    Modifier
                }
            ),
        horizontalArrangement = Arrangement.spacedBy(18.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        CoordinateMetric(
            label = stringResource(R.string.latitude_label),
            value = latText,
            modifier = Modifier.testTag("gps_latitude_text"),
        )
        CoordinateMetric(
            label = stringResource(R.string.longitude_label),
            value = lonText,
            modifier = Modifier.testTag("gps_longitude_text"),
        )
        CoordinateMetric(
            label = stringResource(R.string.altitude_label),
            value = altText,
            modifier = Modifier.testTag("gps_altitude_text"),
        )
    }

    if (privacyModeEnabled) {
        Spacer(modifier = Modifier.height(10.dp))
        Surface(
            onClick = { isRevealed = !isRevealed },
            shape = CircleShape,
            color = MaterialTheme.colorScheme.surfaceVariant,
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .testTag("gps_privacy_reveal_button"),
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(
                    imageVector = if (isRevealed) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(16.dp),
                )
                Text(
                    text = stringResource(
                        if (isRevealed) R.string.privacy_tap_to_hide else R.string.privacy_tap_to_reveal,
                    ),
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Medium),
                    color = MaterialTheme.colorScheme.primary,
                )
            }
        }
    }

    if (onCopyCoordinates != null || onShareLocation != null) {
        Spacer(modifier = Modifier.height(16.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (onCopyCoordinates != null) {
                FilledTonalButton(
                    onClick = { onCopyCoordinates(location) },
                    shape = CircleShape,
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize()
                        .testTag("copy_location_button"),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.ContentCopy,
                        contentDescription = null,
                        modifier = Modifier.size(17.dp),
                    )
                    Spacer(modifier = Modifier.size(6.dp))
                    Text(
                        text = stringResource(R.string.copy_coordinates_button),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            if (onShareLocation != null) {
                FilledTonalButton(
                    onClick = { onShareLocation(location) },
                    shape = CircleShape,
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize()
                        .testTag("share_location_button"),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Share,
                        contentDescription = null,
                        modifier = Modifier.size(17.dp),
                    )
                    Spacer(modifier = Modifier.size(6.dp))
                    Text(
                        text = stringResource(R.string.share_location_button),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
private fun CoordinateMetric(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = value,
            style = MaterialTheme.typography.titleMedium.copy(
                fontFamily = MaterialTheme.typography.labelMedium.fontFamily,
                fontWeight = FontWeight.SemiBold,
            ),
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}

@Composable
private fun GpsAccuracyChip(
    accuracyMeters: Float?,
    isDarkTheme: Boolean,
) {
    val (bgColor, fgColor) = accuracyColors(accuracyMeters, isDarkTheme)
    val label = if (accuracyMeters != null) {
        stringResource(R.string.gps_accuracy_format, accuracyMeters.roundToInt())
    } else {
        stringResource(R.string.gps_accuracy_pending)
    }

    StatusPillChip(
        label = label,
        bgColor = bgColor,
        fgColor = fgColor,
        modifier = Modifier.testTag("gps_accuracy_chip"),
    )
}

private fun accuracyColors(accuracyMeters: Float?, isDarkTheme: Boolean): Pair<Color, Color> =
    when {
        accuracyMeters == null -> semanticWarningColors(isDarkTheme)
        accuracyMeters < 10f -> semanticGoodColors(isDarkTheme)
        accuracyMeters < 30f -> semanticWarningColors(isDarkTheme)
        else -> semanticErrorColors(isDarkTheme)
    }

@Composable
private fun LocationPromptContent(
    title: String,
    subtitle: String,
    buttonLabel: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    onAction: () -> Unit,
    buttonTestTag: String,
    isOutlinedAction: Boolean = false,
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surfaceVariant),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp),
                )
            }
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        if (isOutlinedAction) {
            OutlinedButton(
                onClick = onAction,
                modifier = Modifier
                    .fillMaxWidth()
                    .minimumInteractiveComponentSize()
                    .testTag(buttonTestTag),
                shape = CircleShape,
            ) {
                Text(text = buttonLabel)
            }
        } else {
            Button(
                onClick = onAction,
                modifier = Modifier
                    .fillMaxWidth()
                    .minimumInteractiveComponentSize()
                    .testTag(buttonTestTag),
                shape = CircleShape,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                ),
            ) {
                Text(text = buttonLabel)
            }
        }
    }
}

@Composable
private fun LocationStatusMessageOnly(
    title: String,
    subtitle: String,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.surfaceVariant),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Outlined.LocationOff,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp),
            )
        }
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
