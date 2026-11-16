package com.example.utils

import java.util.Calendar
import java.util.Date
import java.util.TimeZone
import kotlin.math.PI
import kotlin.math.acos
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.round
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.tan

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
 * Pure Kotlin, offline astronomical calculations (SunCalc-style algorithms) for Sun/Moon
 * azimuth, altitude, sunrise/sunset/solar noon, and lunar phase. Zero Android/network dependencies.
 */
object SunMoonUtils {

    private const val RAD = PI / 180.0
    private const val DAY_MS = 86_400_000.0
    private const val J1970 = 2440588.0
    private const val J2000 = 2451545.0
    private const val OBLIQUITY = RAD * 23.4397
    private const val J0 = 0.0009
    private const val SUNRISE_ALTITUDE_RAD = -0.833 * RAD
    private const val EARTH_RADIUS_KM = 6371.0
    private const val AU_KM = 149_598_000.0

    /**
     * Computes Sun azimuth (0°..360° clockwise from True North) and altitude (degrees above horizon).
     */
    fun sunPosition(lat: Double, lon: Double, timeMillis: Long): CelestialPosition {
        val lw = RAD * -lon
        val phi = RAD * lat
        val d = toDays(timeMillis)

        val (dec, ra) = sunCoords(d)
        val hourAngle = siderealTime(d, lw) - ra

        // SunCalc azimuth is measured from South; +180° converts to True-North compass bearing
        val azDeg = normalizeDeg(Math.toDegrees(azimuth(hourAngle, phi, dec)) + 180.0)
        val altDeg = Math.toDegrees(altitude(hourAngle, phi, dec))
        return CelestialPosition(azimuthDegrees = azDeg, altitudeDegrees = altDeg)
    }

    /**
     * Computes Moon azimuth (0°..360° clockwise from True North) and topocentric altitude (degrees).
     */
    fun moonPosition(lat: Double, lon: Double, timeMillis: Long): CelestialPosition {
        val lw = RAD * -lon
        val phi = RAD * lat
        val d = toDays(timeMillis)

        val (dec, ra, distKm) = moonCoords(d)
        val hourAngle = siderealTime(d, lw) - ra

        val azDeg = normalizeDeg(Math.toDegrees(azimuth(hourAngle, phi, dec)) + 180.0)
        var altRad = altitude(hourAngle, phi, dec)
        // Correct geocentric altitude for lunar diurnal parallax
        altRad -= asin((EARTH_RADIUS_KM / distKm) * cos(altRad))
        val altDeg = Math.toDegrees(altRad)
        return CelestialPosition(azimuthDegrees = azDeg, altitudeDegrees = altDeg)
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
    ): SunTimes {
        // Anchor calculation on local noon of the target calendar day so sunrise/sunset match that date
        val cal = Calendar.getInstance(timeZone).apply {
            timeInMillis = dateMillis
            set(Calendar.HOUR_OF_DAY, 12)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }

        val lw = RAD * -lon
        val phi = RAD * lat
        val d = toDays(cal.timeInMillis)

        val n = round(d - J0 - lw / (2.0 * PI))
        val ds = J0 + lw / (2.0 * PI) + n
        val meanAnomaly = solarMeanAnomaly(ds)
        val eclipticLon = eclipticLongitude(meanAnomaly)
        val dec = declination(eclipticLon, 0.0)

        val jNoon = J2000 + ds + 0.0053 * sin(meanAnomaly) - 0.0069 * sin(2.0 * eclipticLon)
        val noonMillis = fromJulian(jNoon)

        val denom = cos(phi) * cos(dec)
        if (denom == 0.0) {
            return SunTimes(sunriseMillis = null, sunsetMillis = null, solarNoonMillis = noonMillis)
        }

        val cosOmega = (sin(SUNRISE_ALTITUDE_RAD) - sin(phi) * sin(dec)) / denom
        if (cosOmega < -1.0 || cosOmega > 1.0) {
            // Polar day (never sets) or polar night (never rises)
            return SunTimes(sunriseMillis = null, sunsetMillis = null, solarNoonMillis = noonMillis)
        }

        val omega = acos(cosOmega)
        val jSet = J2000 + J0 + (omega + lw) / (2.0 * PI) + n +
            0.0053 * sin(meanAnomaly) - 0.0069 * sin(2.0 * eclipticLon)
        val jRise = jNoon - (jSet - jNoon)

        return SunTimes(
            sunriseMillis = fromJulian(jRise),
            sunsetMillis = fromJulian(jSet),
            solarNoonMillis = noonMillis,
        )
    }

    fun sunTimes(lat: Double, lon: Double, date: Date, timeZone: TimeZone = TimeZone.getDefault()): SunTimes =
        sunTimes(lat, lon, date.time, timeZone)

    /**
     * Computes morning and evening timestamps when the Sun crosses [altitudeDeg] degrees
     * above/below the geometric horizon. Returns `(null, null)` if that elevation is never reached.
     */
    fun timeForSolarAltitude(
        lat: Double,
        lon: Double,
        dateMillis: Long,
        altitudeDeg: Double,
        timeZone: TimeZone = TimeZone.getDefault(),
    ): Pair<Long?, Long?> {
        val cal = Calendar.getInstance(timeZone).apply {
            timeInMillis = dateMillis
            set(Calendar.HOUR_OF_DAY, 12)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }

        val lw = RAD * -lon
        val phi = RAD * lat
        val d = toDays(cal.timeInMillis)

        val n = round(d - J0 - lw / (2.0 * PI))
        val ds = J0 + lw / (2.0 * PI) + n
        val meanAnomaly = solarMeanAnomaly(ds)
        val eclipticLon = eclipticLongitude(meanAnomaly)
        val dec = declination(eclipticLon, 0.0)
        val jNoon = J2000 + ds + 0.0053 * sin(meanAnomaly) - 0.0069 * sin(2.0 * eclipticLon)

        val denom = cos(phi) * cos(dec)
        if (denom == 0.0) return null to null

        val cosOmega = (sin(altitudeDeg * RAD) - sin(phi) * sin(dec)) / denom
        if (cosOmega < -1.0 || cosOmega > 1.0) return null to null

        val omega = acos(cosOmega)
        val jEvening = J2000 + J0 + (omega + lw) / (2.0 * PI) + n +
            0.0053 * sin(meanAnomaly) - 0.0069 * sin(2.0 * eclipticLon)
        val jMorning = jNoon - (jEvening - jNoon)
        return fromJulian(jMorning) to fromJulian(jEvening)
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
    ): GoldenBlueHourTimes {
        val (dawnMinus6, duskMinus6) = timeForSolarAltitude(lat, lon, dateMillis, -6.0, timeZone)
        val (morningMinus4, eveningMinus4) = timeForSolarAltitude(lat, lon, dateMillis, -4.0, timeZone)
        val (morningPlus6, eveningPlus6) = timeForSolarAltitude(lat, lon, dateMillis, 6.0, timeZone)

        return GoldenBlueHourTimes(
            morningBlueStartMillis = dawnMinus6,
            morningBlueEndMillis = morningMinus4,
            morningGoldenStartMillis = morningMinus4,
            morningGoldenEndMillis = morningPlus6,
            eveningGoldenStartMillis = eveningPlus6,
            eveningGoldenEndMillis = eveningMinus4,
            eveningBlueStartMillis = eveningMinus4,
            eveningBlueEndMillis = duskMinus6,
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
    ): SunRiseSetAzimuths {
        val times = sunTimes(lat, lon, dateMillis, timeZone)
        val sunriseAz = times.sunriseMillis?.let { sunPosition(lat, lon, it).azimuthDegrees }
        val sunsetAz = times.sunsetMillis?.let { sunPosition(lat, lon, it).azimuthDegrees }
        val noonAz = sunPosition(lat, lon, times.solarNoonMillis).azimuthDegrees
        return SunRiseSetAzimuths(
            sunriseAzimuthDegrees = sunriseAz,
            sunsetAzimuthDegrees = sunsetAz,
            solarNoonAzimuthDegrees = noonAz,
        )
    }

    /**
     * Computes lunar illumination fraction (0..1), cycle phase (0..1), and human-readable phase name.
     */
    fun moonPhase(timeMillis: Long): MoonPhaseInfo {
        val d = toDays(timeMillis)
        val sun = sunCoords(d)
        val moon = moonCoords(d)

        val phi = acos(
            (sin(sun.dec) * sin(moon.dec) + cos(sun.dec) * cos(moon.dec) * cos(sun.ra - moon.ra))
                .coerceIn(-1.0, 1.0)
        )
        val inc = atan2(AU_KM * sin(phi), moon.distKm - AU_KM * cos(phi))
        val angle = atan2(
            cos(sun.dec) * sin(sun.ra - moon.ra),
            sin(sun.dec) * cos(moon.dec) - cos(sun.dec) * sin(moon.dec) * cos(sun.ra - moon.ra),
        )

        val illumination = (1.0 + cos(inc)) / 2.0
        val phase = 0.5 + 0.5 * inc * (if (angle < 0.0) -1.0 else 1.0) / PI

        return MoonPhaseInfo(
            illuminationFraction = illumination.coerceIn(0.0, 1.0),
            phaseFraction = ((phase % 1.0) + 1.0) % 1.0,
            phaseName = phaseNameFor(phase),
        )
    }

    private fun phaseNameFor(rawPhase: Double): String {
        val p = ((rawPhase % 1.0) + 1.0) % 1.0
        return when {
            p < 0.0625 || p >= 0.9375 -> "New Moon"
            p < 0.1875 -> "Waxing Crescent"
            p < 0.3125 -> "First Quarter"
            p < 0.4375 -> "Waxing Gibbous"
            p < 0.5625 -> "Full Moon"
            p < 0.6875 -> "Waning Gibbous"
            p < 0.8125 -> "Last Quarter"
            else -> "Waning Crescent"
        }
    }

    private data class EquatorialCoords(val dec: Double, val ra: Double, val distKm: Double = 0.0)

    private fun toJulian(timeMillis: Long): Double = timeMillis / DAY_MS - 0.5 + J1970

    private fun fromJulian(julian: Double): Long = ((julian + 0.5 - J1970) * DAY_MS).toLong()

    private fun toDays(timeMillis: Long): Double = toJulian(timeMillis) - J2000

    private fun rightAscension(eclipticLon: Double, eclipticLat: Double): Double =
        atan2(sin(eclipticLon) * cos(OBLIQUITY) - tan(eclipticLat) * sin(OBLIQUITY), cos(eclipticLon))

    private fun declination(eclipticLon: Double, eclipticLat: Double): Double =
        asin(sin(eclipticLat) * cos(OBLIQUITY) + cos(eclipticLat) * sin(OBLIQUITY) * sin(eclipticLon))

    private fun azimuth(hourAngle: Double, phi: Double, dec: Double): Double =
        atan2(sin(hourAngle), cos(hourAngle) * sin(phi) - tan(dec) * cos(phi))

    private fun altitude(hourAngle: Double, phi: Double, dec: Double): Double =
        asin((sin(phi) * sin(dec) + cos(phi) * cos(dec) * cos(hourAngle)).coerceIn(-1.0, 1.0))

    private fun siderealTime(d: Double, lw: Double): Double =
        RAD * (280.16 + 360.9856235 * d) - lw

    private fun solarMeanAnomaly(d: Double): Double =
        RAD * (357.5291 + 0.98560028 * d)

    private fun eclipticLongitude(meanAnomaly: Double): Double {
        val equationOfCenter = RAD * (
            1.9148 * sin(meanAnomaly) +
                0.02 * sin(2.0 * meanAnomaly) +
                0.0003 * sin(3.0 * meanAnomaly)
            )
        val perihelion = RAD * 102.9372
        return meanAnomaly + equationOfCenter + perihelion + PI
    }

    private fun sunCoords(d: Double): EquatorialCoords {
        val m = solarMeanAnomaly(d)
        val l = eclipticLongitude(m)
        return EquatorialCoords(
            dec = declination(l, 0.0),
            ra = rightAscension(l, 0.0),
        )
    }

    private fun moonCoords(d: Double): EquatorialCoords {
        val meanLon = RAD * (218.316 + 13.176396 * d)
        val meanAnomaly = RAD * (134.963 + 13.064993 * d)
        val argLatitude = RAD * (93.272 + 13.229350 * d)

        val l = meanLon + RAD * 6.289 * sin(meanAnomaly)
        val b = RAD * 5.128 * sin(argLatitude)
        val distKm = 385001.0 - 20905.0 * cos(meanAnomaly)

        return EquatorialCoords(
            dec = declination(l, b),
            ra = rightAscension(l, b),
            distKm = distKm,
        )
    }

    private fun normalizeDeg(degrees: Double): Double = ((degrees % 360.0) + 360.0) % 360.0

    fun formatPercent(fraction: Double): Int = (fraction * 100.0).roundToInt().coerceIn(0, 100)
}
