package com.compass.app.ui.ar

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.Mosque
import androidx.compose.material.icons.outlined.NightsStay
import androidx.compose.material.icons.outlined.Route
import androidx.compose.material.icons.outlined.WbSunny
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import com.compass.app.data.DistanceUnit
import com.compass.app.data.Waypoint
import com.compass.app.sensors.formatCelestialTurnDirectionLabel
import com.compass.app.utils.BacktrackGuidance
import com.compass.app.utils.CelestialPosition
import com.compass.app.utils.Formatters
import com.compass.app.utils.SunMoonUtils
import java.util.Calendar
import java.util.TimeZone
import kotlin.math.roundToInt

@Immutable
internal data class ArCelestialSnapshot(
    val sunPosition: CelestialPosition,
    val moonPosition: CelestialPosition,
    val hourlySunSamples: List<Pair<CelestialPosition, String>>,
)

internal fun computeDailyHourlySunArc(
    latitude: Double,
    longitude: Double,
    nowMillis: Long,
    elevationMeters: Double = 0.0,
    timeZone: TimeZone = TimeZone.getDefault(),
): List<Pair<CelestialPosition, String>> {
    val cal = Calendar.getInstance(timeZone).apply {
        timeInMillis = nowMillis
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }
    return (0..23).map { hour ->
        cal.set(Calendar.HOUR_OF_DAY, hour)
        val pos = SunMoonUtils.sunPosition(
            lat = latitude,
            lon = longitude,
            timeMillis = cal.timeInMillis,
            elevationMeters = elevationMeters,
        )
        val label = when {
            hour == 0 -> "12a"
            hour < 12 -> "${hour}a"
            hour == 12 -> "12p"
            else -> "${hour - 12}p"
        }
        pos to label
    }
}

internal fun buildArMarkers(
    backtrackGuidance: BacktrackGuidance?,
    backtrackBearingOnDial: Float?,
    isFacingBacktrack: Boolean,
    backtrackColor: Color,
    backtrackLabel: String,
    targetWaypoint: Waypoint?,
    targetBearingOnDial: Float?,
    targetDistanceMeters: Double?,
    isFacingTarget: Boolean,
    targetColor: Color,
    qiblaBearingOnDial: Float?,
    qiblaDistanceKm: Double?,
    isFacingQibla: Boolean,
    qiblaColor: Color,
    qiblaLabel: String,
    sunAzimuthOnDial: Float?,
    moonAzimuthOnDial: Float?,
    currentCelestial: ArCelestialSnapshot?,
    sunLabel: String,
    moonLabel: String,
    distanceUnit: DistanceUnit,
    activeHeadingDegrees: Float? = null,
): List<ArMarkerItem> = buildList {
    if (backtrackGuidance != null && !backtrackGuidance.hasArrived && backtrackBearingOnDial != null) {
        add(
            ArMarkerItem(
                id = "backtrack",
                label = backtrackLabel,
                subtitle = Formatters.formatWaypointDistance(
                    backtrackGuidance.distanceToTargetMeters,
                    distanceUnit,
                ),
                bearingOnDialDegrees = backtrackBearingOnDial,
                altitudeDegrees = null,
                color = backtrackColor,
                icon = Icons.Outlined.Route,
                isAligned = isFacingBacktrack,
            )
        )
    }
    if (targetWaypoint != null && targetBearingOnDial != null) {
        val distLabel = targetDistanceMeters?.let {
            Formatters.formatWaypointDistance(it, distanceUnit)
        }
        add(
            ArMarkerItem(
                id = "target",
                label = targetWaypoint.name,
                subtitle = distLabel,
                bearingOnDialDegrees = targetBearingOnDial,
                altitudeDegrees = null,
                color = targetColor,
                icon = Icons.Outlined.Flag,
                isAligned = isFacingTarget,
            )
        )
    }
    if (qiblaBearingOnDial != null) {
        val distLabel = qiblaDistanceKm?.let {
            Formatters.formatDistance(it, distanceUnit)
        }
        add(
            ArMarkerItem(
                id = "qibla",
                label = qiblaLabel,
                subtitle = distLabel,
                bearingOnDialDegrees = qiblaBearingOnDial,
                altitudeDegrees = null,
                color = qiblaColor,
                icon = Icons.Outlined.Mosque,
                isAligned = isFacingQibla,
            )
        )
    }
    if (sunAzimuthOnDial != null && currentCelestial != null) {
        val sunAltFloat = currentCelestial.sunPosition.altitudeDegrees.toFloat()
        add(
            ArMarkerItem(
                id = "sun",
                label = sunLabel,
                subtitle = "${currentCelestial.sunPosition.altitudeDegrees.roundToInt()}°",
                bearingOnDialDegrees = sunAzimuthOnDial,
                altitudeDegrees = sunAltFloat,
                color = Color(0xFFFBBF24),
                icon = Icons.Outlined.WbSunny,
                accessibilityLabel = formatCelestialTurnDirectionLabel(
                    bodyName = sunLabel,
                    azimuthDeg = sunAzimuthOnDial,
                    altitudeDeg = sunAltFloat,
                    currentHeadingDeg = activeHeadingDegrees,
                ),
            )
        )
    }
    if (moonAzimuthOnDial != null && currentCelestial != null) {
        val moonAltFloat = currentCelestial.moonPosition.altitudeDegrees.toFloat()
        add(
            ArMarkerItem(
                id = "moon",
                label = moonLabel,
                subtitle = "${currentCelestial.moonPosition.altitudeDegrees.roundToInt()}°",
                bearingOnDialDegrees = moonAzimuthOnDial,
                altitudeDegrees = moonAltFloat,
                color = Color(0xFF93C5FD),
                icon = Icons.Outlined.NightsStay,
                accessibilityLabel = formatCelestialTurnDirectionLabel(
                    bodyName = moonLabel,
                    azimuthDeg = moonAzimuthOnDial,
                    altitudeDeg = moonAltFloat,
                    currentHeadingDeg = activeHeadingDegrees,
                ),
            )
        )
    }
}
