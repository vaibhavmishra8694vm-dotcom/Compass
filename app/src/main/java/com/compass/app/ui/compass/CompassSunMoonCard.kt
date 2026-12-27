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
import androidx.compose.material.icons.outlined.Brightness3
import androidx.compose.material.icons.outlined.CloudSync
import androidx.compose.material.icons.outlined.NightsStay
import androidx.compose.material.icons.outlined.WbSunny
import androidx.compose.material.icons.outlined.WbTwilight
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.compass.app.R
import com.compass.app.data.TimeFormat
import com.compass.app.location.LocationStatus
import com.compass.app.sensors.formatCelestialTurnDirectionLabel
import com.compass.app.utils.CelestialPosition
import com.compass.app.utils.Formatters
import com.compass.app.utils.GoldenBlueHourTimes
import com.compass.app.utils.MoonPhaseInfo
import com.compass.app.utils.SunMoonUtils
import com.compass.app.utils.SunTimes
import kotlin.math.roundToInt

private val SunAccentColor = Color(0xFFFBBF24)
private val MoonAccentColor = Color(0xFF93C5FD)
private val GoldenHourAccentColor = Color(0xFFF59E0B)
private val BlueHourAccentColor = Color(0xFF60A5FA)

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
    onVerifySunTimesOnline: (() -> Unit)? = null,
    currentHeadingDegrees: Float? = null,
    sunAzimuthOnDialDeg: Float? = null,
    moonAzimuthOnDialDeg: Float? = null,
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("sun_moon_info_card"),
        shape = RoundedCornerShape(CompassCardCornerRadius),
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
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.WbSunny,
                            contentDescription = null,
                            tint = SunAccentColor,
                            modifier = Modifier.size(18.dp),
                        )
                        Text(
                            text = stringResource(R.string.sun_moon_card_title),
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                    if (onVerifySunTimesOnline != null) {
                        TextButton(
                            onClick = onVerifySunTimesOnline,
                            modifier = Modifier.testTag("sun_moon_verify_online_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.CloudSync,
                                contentDescription = null,
                                modifier = Modifier.size(15.dp),
                            )
                            Text(
                                text = " " + stringResource(R.string.verify_online_button),
                                style = MaterialTheme.typography.labelMedium,
                            )
                        }
                    }
                }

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
                        val displaySunAz = (((sunAzimuthOnDialDeg ?: sunPosition.azimuthDegrees.toFloat()).roundToInt() % 360) + 360) % 360
                        Text(
                            text = stringResource(
                                R.string.celestial_pos_format,
                                displaySunAz,
                                sunPosition.altitudeDegrees,
                            ),
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.testTag("sun_position_text"),
                        )
                        if (currentHeadingDegrees != null) {
                            Text(
                                text = formatCelestialTurnDirectionLabel(
                                    bodyName = stringResource(R.string.sun_label),
                                    azimuthDeg = sunAzimuthOnDialDeg ?: sunPosition.azimuthDegrees.toFloat(),
                                    altitudeDeg = sunPosition.altitudeDegrees.toFloat(),
                                    currentHeadingDeg = currentHeadingDegrees,
                                ),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.testTag("sun_turn_direction_text"),
                            )
                        }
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
                            tint = MoonAccentColor,
                            modifier = Modifier.size(18.dp),
                        )
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = stringResource(R.string.moon_label),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            val displayMoonAz = (((moonAzimuthOnDialDeg ?: moonPosition.azimuthDegrees.toFloat()).roundToInt() % 360) + 360) % 360
                            Text(
                                text = stringResource(
                                    R.string.celestial_pos_format,
                                    displayMoonAz,
                                    moonPosition.altitudeDegrees,
                                ),
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.testTag("moon_position_text"),
                            )
                            if (currentHeadingDegrees != null) {
                                Text(
                                    text = formatCelestialTurnDirectionLabel(
                                        bodyName = stringResource(R.string.moon_label),
                                        azimuthDeg = moonAzimuthOnDialDeg ?: moonPosition.azimuthDegrees.toFloat(),
                                        altitudeDeg = moonPosition.altitudeDegrees.toFloat(),
                                        currentHeadingDeg = currentHeadingDegrees,
                                    ),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.testTag("moon_turn_direction_text"),
                                )
                            }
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
                            tint = SunAccentColor,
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
            iconTint = GoldenHourAccentColor,
            label = stringResource(R.string.golden_hour_label),
            windowsText = stringResource(R.string.morning_evening_range_format, goldenMorning, goldenEvening),
            testTag = "golden_hour_text",
        )
        PhotographyWindowRow(
            icon = Icons.Outlined.Brightness3,
            iconTint = BlueHourAccentColor,
            label = stringResource(R.string.blue_hour_label),
            windowsText = stringResource(R.string.morning_evening_range_format, blueMorning, blueEvening),
            testTag = "blue_hour_text",
        )
    }
}

@Composable
private fun PhotographyWindowRow(
    icon: ImageVector,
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
