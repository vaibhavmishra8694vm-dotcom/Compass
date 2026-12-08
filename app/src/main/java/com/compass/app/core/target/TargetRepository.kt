package com.compass.app.core.target

import androidx.compose.runtime.Immutable
import com.compass.app.core.location.ActiveLocation
import com.compass.app.utils.GeoUtils
import com.compass.app.utils.PlannerAstronomy
import com.compass.app.utils.PlannerBody
import com.compass.app.utils.QiblaUtils
import com.compass.app.utils.SkyAstronomyMath
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Unified sealed target model shared by Compass Dial, Vertical Tape, AR Compass,
 * Sky Map, Places, Qibla, Planner, Backtrack, and Panchang/Dishashool.
 */
sealed interface CompassTarget {
    val label: String

    @Immutable
    data class Waypoint(
        val id: String,
        override val label: String,
        val latitude: Double,
        val longitude: Double,
    ) : CompassTarget

    @Immutable
    data object Qibla : CompassTarget {
        override val label: String = "Qibla"
    }

    @Immutable
    data object Sun : CompassTarget {
        override val label: String = "Sun"
    }

    @Immutable
    data object Moon : CompassTarget {
        override val label: String = "Moon"
    }

    @Immutable
    data class CelestialObject(
        val id: String,
        override val label: String,
        val raHours: Double,
        val decDeg: Double,
    ) : CompassTarget

    @Immutable
    data class BacktrackPoint(
        override val label: String,
        val latitude: Double,
        val longitude: Double,
        val waypointIndex: Int = 0,
        val totalWaypoints: Int = 1,
        val isReturnToStart: Boolean = false,
    ) : CompassTarget

    @Immutable
    data class DishashoolDirection(
        override val label: String,
        val azimuthDeg: Double,
    ) : CompassTarget

    @Immutable
    data class PrayerDirection(
        override val label: String = "Qibla (Prayer)",
        val nextPrayerName: String? = null,
        val nextPrayerMillis: Long? = null,
    ) : CompassTarget

    @Immutable
    data class ManualBearing(
        override val label: String,
        val bearingDeg: Double,
    ) : CompassTarget
}

typealias Target = CompassTarget

@Immutable
data class ResolvedTarget(
    val target: CompassTarget,
    val label: String,
    val bearingDegrees: Double,
    val distanceMeters: Double? = null,
    val altitudeDegrees: Double? = null,
    val toleranceDegrees: Int = DEFAULT_TOLERANCE_DEG,
) {
    companion object {
        const val DEFAULT_TOLERANCE_DEG = 5
    }
}

/**
 * Single source of truth for the active guidance target across the whole app.
 */
class TargetRepository {

    private val _activeTarget = MutableStateFlow<CompassTarget?>(null)
    val activeTarget: StateFlow<CompassTarget?> = _activeTarget.asStateFlow()

    fun setTarget(target: CompassTarget?) {
        _activeTarget.value = target
    }

    fun clearTarget() {
        _activeTarget.value = null
    }

    fun resolve(
        target: CompassTarget? = _activeTarget.value,
        location: ActiveLocation?,
        timeMillis: Long,
        qiblaToleranceDeg: Int = 3,
    ): ResolvedTarget? {
        val current = target ?: return null
        return when (current) {
            is CompassTarget.Waypoint -> {
                val loc = location ?: return null
                val inv = GeoUtils.vincentyInverse(loc.latitude, loc.longitude, current.latitude, current.longitude)
                ResolvedTarget(
                    target = current,
                    label = current.label,
                    bearingDegrees = inv.initialBearingDeg,
                    distanceMeters = inv.distanceMeters,
                    toleranceDegrees = ResolvedTarget.DEFAULT_TOLERANCE_DEG,
                )
            }

            CompassTarget.Qibla -> {
                val loc = location ?: return null
                val bearing = QiblaUtils.qiblaBearing(loc.latitude, loc.longitude)
                val distM = QiblaUtils.distanceToKaabaKm(loc.latitude, loc.longitude) * 1000.0
                ResolvedTarget(
                    target = current,
                    label = current.label,
                    bearingDegrees = bearing,
                    distanceMeters = distM,
                    toleranceDegrees = qiblaToleranceDeg.coerceIn(1, 5),
                )
            }

            is CompassTarget.PrayerDirection -> {
                val loc = location ?: return null
                val bearing = QiblaUtils.qiblaBearing(loc.latitude, loc.longitude)
                val distM = QiblaUtils.distanceToKaabaKm(loc.latitude, loc.longitude) * 1000.0
                ResolvedTarget(
                    target = current,
                    label = current.nextPrayerName?.let { "${current.label} · $it" } ?: current.label,
                    bearingDegrees = bearing,
                    distanceMeters = distM,
                    toleranceDegrees = qiblaToleranceDeg.coerceIn(1, 5),
                )
            }

            CompassTarget.Sun -> {
                val loc = location ?: return null
                val pos = PlannerAstronomy.bodyAzAlt(
                    body = PlannerBody.SUN,
                    timeMillis = timeMillis,
                    latDeg = loc.latitude,
                    lonDeg = loc.longitude,
                    elevationMeters = loc.altitudeMeters ?: 0.0,
                )
                ResolvedTarget(
                    target = current,
                    label = current.label,
                    bearingDegrees = pos.azimuthDeg,
                    altitudeDegrees = pos.altitudeDeg,
                    toleranceDegrees = 3,
                )
            }

            CompassTarget.Moon -> {
                val loc = location ?: return null
                val pos = PlannerAstronomy.bodyAzAlt(
                    body = PlannerBody.MOON,
                    timeMillis = timeMillis,
                    latDeg = loc.latitude,
                    lonDeg = loc.longitude,
                    elevationMeters = loc.altitudeMeters ?: 0.0,
                )
                ResolvedTarget(
                    target = current,
                    label = current.label,
                    bearingDegrees = pos.azimuthDeg,
                    altitudeDegrees = pos.altitudeDeg,
                    toleranceDegrees = 3,
                )
            }

            is CompassTarget.CelestialObject -> {
                val loc = location ?: return null
                val jdUT = PlannerAstronomy.julianDateFromMillis(timeMillis)
                val lstDeg = SkyAstronomyMath.lstDegrees(jdUT, loc.longitude)
                val hor = SkyAstronomyMath.equatorialToHorizontal(
                    raHours = current.raHours,
                    decDeg = current.decDeg,
                    latDeg = loc.latitude,
                    lstDeg = lstDeg,
                    applyRefraction = true,
                )
                ResolvedTarget(
                    target = current,
                    label = current.label,
                    bearingDegrees = hor.azimuthDeg,
                    altitudeDegrees = hor.altitudeDeg,
                    toleranceDegrees = 3,
                )
            }

            is CompassTarget.BacktrackPoint -> {
                val loc = location ?: return null
                val inv = GeoUtils.vincentyInverse(loc.latitude, loc.longitude, current.latitude, current.longitude)
                ResolvedTarget(
                    target = current,
                    label = current.label,
                    bearingDegrees = inv.initialBearingDeg,
                    distanceMeters = inv.distanceMeters,
                    toleranceDegrees = ResolvedTarget.DEFAULT_TOLERANCE_DEG,
                )
            }

            is CompassTarget.DishashoolDirection -> ResolvedTarget(
                target = current,
                label = current.label,
                bearingDegrees = ((current.azimuthDeg % 360.0) + 360.0) % 360.0,
                toleranceDegrees = 10,
            )

            is CompassTarget.ManualBearing -> ResolvedTarget(
                target = current,
                label = current.label,
                bearingDegrees = ((current.bearingDeg % 360.0) + 360.0) % 360.0,
                toleranceDegrees = ResolvedTarget.DEFAULT_TOLERANCE_DEG,
            )
        }
    }
}
