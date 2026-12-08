package com.compass.app.utils

import java.util.Calendar
import java.util.Date
import java.util.TimeZone
import kotlin.math.roundToInt

data class CelestialPosition(
    val azimuthDegrees: Double,
    val altitudeDegrees: Double,
)

data class SunTimes(
    val sunriseMillis: Long?,
    val sunsetMillis: Long?,
    val solarNoonMillis: Long,
)

data class GoldenBlueHourTimes(
    val morningBlueStartMillis: Long?,
    val morningBlueEndMillis: Long?,
    val morningGoldenStartMillis: Long?,
    val morningGoldenEndMillis: Long?,
    val eveningGoldenStartMillis: Long?,
    val eveningGoldenEndMillis: Long?,
    val eveningBlueStartMillis: Long?,
    val eveningBlueEndMillis: Long?,
)

data class SunRiseSetAzimuths(
    val sunriseAzimuthDegrees: Double?,
    val sunsetAzimuthDegrees: Double?,
    val solarNoonAzimuthDegrees: Double,
)

data class MoonPhaseInfo(
    val illuminationFraction: Double,
    val phaseFraction: Double,
    val phaseName: String,
)

/**
 * Pure Kotlin, offline astronomical facade for Sun/Moon azimuth, altitude, sunrise/sunset/solar noon,
 * golden/blue hours, and lunar phase. Delegates all calculations to the unified high-precision
 * [PlannerAstronomy] core (Meeus Ch. 25 Sun, Meeus Ch. 47 60-term Moon, WGS-84 topocentric parallax,
 * Espenak & Meeus Delta T, and converged bisection rise/set). Zero Android/network dependencies.
 */
object SunMoonUtils {

    /**
     * Computes Sun apparent azimuth (0°..360° clockwise from True North) and altitude (degrees above horizon,
     * including Saemundsson atmospheric refraction near the horizon).
     */
    fun sunPosition(
        lat: Double,
        lon: Double,
        timeMillis: Long,
        elevationMeters: Double = 0.0,
    ): CelestialPosition {
        val pos = PlannerAstronomy.bodyAzAlt(
            body = PlannerBody.SUN,
            timeMillis = timeMillis,
            latDeg = lat,
            lonDeg = lon,
            elevationMeters = elevationMeters,
            applyRefraction = true,
        )
        return CelestialPosition(
            azimuthDegrees = pos.azimuthDeg,
            altitudeDegrees = pos.altitudeDeg,
        )
    }

    /**
     * Computes Moon topocentric azimuth (0°..360° clockwise from True North) and apparent altitude (degrees),
     * including WGS-84 diurnal parallax and Saemundsson atmospheric refraction near the horizon.
     */
    fun moonPosition(
        lat: Double,
        lon: Double,
        timeMillis: Long,
        elevationMeters: Double = 0.0,
    ): CelestialPosition {
        val pos = PlannerAstronomy.bodyAzAlt(
            body = PlannerBody.MOON,
            timeMillis = timeMillis,
            latDeg = lat,
            lonDeg = lon,
            elevationMeters = elevationMeters,
            applyRefraction = true,
        )
        return CelestialPosition(
            azimuthDegrees = pos.azimuthDeg,
            altitudeDegrees = pos.altitudeDeg,
        )
    }

    /**
     * Computes sunrise, sunset, and solar noon timestamps (epoch ms) for the local calendar date
     * containing [dateMillis]. Sunrise and sunset are null during polar day or polar night.
     */
    fun sunTimes(
        lat: Double,
        lon: Double,
        dateMillis: Long,
        timeZone: TimeZone = TimeZone.getDefault(),
        elevationMeters: Double = 0.0,
        applyElevationCorrection: Boolean = false,
    ): SunTimes {
        val dayStart = localDayStartMillis(dateMillis, timeZone)
        val summary = PlannerAstronomy.computeDayTwilightAndWindows(
            dayStartMillis = dayStart,
            latDeg = lat,
            lonDeg = lon,
            elevationMeters = elevationMeters,
            applyElevationCorrection = applyElevationCorrection,
        )
        return SunTimes(
            sunriseMillis = summary.sunriseMillis,
            sunsetMillis = summary.sunsetMillis,
            solarNoonMillis = summary.solarNoonMillis,
        )
    }

    fun sunTimes(lat: Double, lon: Double, date: Date, timeZone: TimeZone = TimeZone.getDefault()): SunTimes =
        sunTimes(lat, lon, date.time, timeZone)

    /**
     * Computes morning and evening timestamps when the Sun's true geometric altitude crosses
     * [altitudeDeg] degrees. Returns `(null, null)` if that elevation is never reached.
     */
    fun timeForSolarAltitude(
        lat: Double,
        lon: Double,
        dateMillis: Long,
        altitudeDeg: Double,
        timeZone: TimeZone = TimeZone.getDefault(),
        elevationMeters: Double = 0.0,
    ): Pair<Long?, Long?> {
        val dayStart = localDayStartMillis(dateMillis, timeZone)
        return PlannerAstronomy.findSolarAltitudeCrossings(
            dayStartMillis = dayStart,
            thresholdTrueAltDeg = altitudeDeg,
            latDeg = lat,
            lonDeg = lon,
            elevationMeters = elevationMeters,
        )
    }

    /**
     * Computes photographic Blue Hour (-6° to -4°) and Golden Hour (-4° to +6°) windows
     * for the local calendar day containing [dateMillis].
     */
    fun goldenAndBlueHours(
        lat: Double,
        lon: Double,
        dateMillis: Long,
        timeZone: TimeZone = TimeZone.getDefault(),
        elevationMeters: Double = 0.0,
    ): GoldenBlueHourTimes {
        val dayStart = localDayStartMillis(dateMillis, timeZone)
        val summary = PlannerAstronomy.computeDayTwilightAndWindows(
            dayStartMillis = dayStart,
            latDeg = lat,
            lonDeg = lon,
            elevationMeters = elevationMeters,
        )
        return GoldenBlueHourTimes(
            morningBlueStartMillis = summary.morningBlueHour?.startMillis,
            morningBlueEndMillis = summary.morningBlueHour?.endMillis,
            morningGoldenStartMillis = summary.morningGoldenHour?.startMillis,
            morningGoldenEndMillis = summary.morningGoldenHour?.endMillis,
            eveningGoldenStartMillis = summary.eveningGoldenHour?.startMillis,
            eveningGoldenEndMillis = summary.eveningGoldenHour?.endMillis,
            eveningBlueStartMillis = summary.eveningBlueHour?.startMillis,
            eveningBlueEndMillis = summary.eveningBlueHour?.endMillis,
        )
    }

    /**
     * Computes True-North azimuths (degrees) for sunrise, solar noon, and sunset on [dateMillis].
     */
    fun sunRiseSetAzimuths(
        lat: Double,
        lon: Double,
        dateMillis: Long,
        timeZone: TimeZone = TimeZone.getDefault(),
        elevationMeters: Double = 0.0,
    ): SunRiseSetAzimuths {
        val dayStart = localDayStartMillis(dateMillis, timeZone)
        val summary = PlannerAstronomy.computeDayTwilightAndWindows(
            dayStartMillis = dayStart,
            latDeg = lat,
            lonDeg = lon,
            elevationMeters = elevationMeters,
        )
        val noonAz = sunPosition(lat, lon, summary.solarNoonMillis, elevationMeters).azimuthDegrees
        return SunRiseSetAzimuths(
            sunriseAzimuthDegrees = summary.sunriseAzimuthDeg,
            sunsetAzimuthDegrees = summary.sunsetAzimuthDeg,
            solarNoonAzimuthDegrees = noonAz,
        )
    }

    /**
     * Computes lunar illumination fraction (0..1), cycle phase (0..1), and human-readable phase name
     * using Meeus Ch. 25 Sun and Meeus Ch. 47 60-term Moon via [PlannerAstronomy].
     */
    fun moonPhase(timeMillis: Long): MoonPhaseInfo {
        val pos = PlannerAstronomy.bodyAzAlt(
            body = PlannerBody.MOON,
            timeMillis = timeMillis,
            latDeg = 0.0,
            lonDeg = 0.0,
            elevationMeters = 0.0,
            applyRefraction = false,
        )
        return MoonPhaseInfo(
            illuminationFraction = pos.illuminationFraction,
            phaseFraction = pos.phaseFraction,
            phaseName = pos.phaseName,
        )
    }

    fun formatPercent(fraction: Double): Int = (fraction * 100.0).roundToInt().coerceIn(0, 100)

    private fun localDayStartMillis(dateMillis: Long, timeZone: TimeZone): Long =
        Calendar.getInstance(timeZone).apply {
            timeInMillis = dateMillis
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
}
