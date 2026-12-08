package com.compass.app.utils

import androidx.compose.runtime.Immutable
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.asin
import kotlin.math.atan
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan

enum class PlannerBody {
    SUN,
    MOON,
}

enum class PlannerBodyChoice {
    SUN,
    MOON,
    BOTH,
}

enum class SkyConditionFilter {
    ANY,
    GOLDEN_HOUR,
    BLUE_HOUR,
    NIGHT,
}

enum class TwilightState {
    DAYLIGHT,
    GOLDEN_HOUR,
    BLUE_HOUR,
    CIVIL_TWILIGHT,
    NAUTICAL_TWILIGHT,
    ASTRONOMICAL_TWILIGHT,
    NIGHT,
}

@Immutable
data class BodyPosition(
    val body: PlannerBody,
    val timeMillis: Long,
    val azimuthDeg: Double,
    val altitudeDeg: Double,
    val trueAltitudeDeg: Double,
    val angularDiameterDeg: Double,
    val distanceKm: Double,
    val illuminationFraction: Double,
    val phaseFraction: Double,
    val phaseName: String,
    val isWaxing: Boolean,
    val raHours: Double,
    val decDeg: Double,
)

@Immutable
data class GeocentricEclipticPosition(
    val meanLongitudeDeg: Double,
    val apparentLongitudeDeg: Double,
    val latitudeDeg: Double,
    val distanceKm: Double,
    val deltaPsiDeg: Double,
    val trueObliquityDeg: Double,
)

@Immutable
data class TimeWindowMillis(
    val startMillis: Long,
    val endMillis: Long,
)

@Immutable
data class DayTwilightSummary(
    val sunriseMillis: Long?,
    val sunsetMillis: Long?,
    val sunriseAzimuthDeg: Double?,
    val sunsetAzimuthDeg: Double?,
    val solarNoonMillis: Long,
    val solarNoonAltitudeDeg: Double,
    val civilDawnMillis: Long?,
    val civilDuskMillis: Long?,
    val nauticalDawnMillis: Long?,
    val nauticalDuskMillis: Long?,
    val astronomicalDawnMillis: Long?,
    val astronomicalDuskMillis: Long?,
    val morningGoldenHour: TimeWindowMillis?,
    val eveningGoldenHour: TimeWindowMillis?,
    val morningBlueHour: TimeWindowMillis?,
    val eveningBlueHour: TimeWindowMillis?,
)

/**
 * Pure-Kotlin high-precision offline astronomy core for Photographer's Alignment Planner.
 *
 * Implements:
 * - Sun apparent position: Jean Meeus, Astronomical Algorithms (2nd ed.), Chapter 25 (~0.01°-0.02°).
 * - Moon position: Meeus Chapter 47 (full 60-term Table 47.A & 60-term Table 47.B) with nutation
 *   and rigorous WGS-84 topocentric parallax (~0.05°-0.1°).
 * - Delta T (TT - UT) polynomial valid across 1986-2050.
 * - Saemundsson atmospheric refraction (strictly zero at zenith).
 * - Sunrise/sunset, civil/nautical/astronomical twilight, golden/blue hour windows, and azimuth crossing solver.
 *
 * Zero Android dependencies. All timestamps are UTC epoch milliseconds.
 */
object PlannerAstronomy {

    private const val DEG_TO_RAD = PI / 180.0
    private const val RAD_TO_DEG = 180.0 / PI
    private const val AU_KM = 149_597_870.7
    private const val SUN_RADIUS_KM = 696_340.0
    private const val MOON_RADIUS_KM = 1_737.4 // diameter 3474.8 km
    private const val WGS84_A_KM = 6_378.137
    private const val WGS84_FLATTENING = 1.0 / 298.257223563
    private const val MILLIS_PER_DAY = 86_400_000.0
    private const val UNIX_EPOCH_JD = 2_440_587.5
    private const val J2000_JD = 2_451_545.0

    // Standard upper-limb sunrise/sunset horizon altitude (refraction 34' + semi-diameter 16' = -0.833°)
    const val SUNRISE_SUNSET_ALT_DEG = -0.833
    const val CIVIL_TWILIGHT_ALT_DEG = -6.0
    const val NAUTICAL_TWILIGHT_ALT_DEG = -12.0
    const val ASTRONOMICAL_TWILIGHT_ALT_DEG = -18.0
    const val GOLDEN_HOUR_LOW_ALT_DEG = -4.0
    const val GOLDEN_HOUR_HIGH_ALT_DEG = 6.0
    const val BLUE_HOUR_LOW_ALT_DEG = -6.0
    const val BLUE_HOUR_HIGH_ALT_DEG = -4.0

    /**
     * Julian Day from Gregorian calendar date (Jean Meeus, Astronomical Algorithms, Ch. 7, Eq. 7.1).
     * Example: (2000, 1, 1.5) -> 2451545.0; (1957, 10, 4.81) -> 2436116.31.
     */
    fun julianDayFromCalendar(
        year: Int,
        month1Based: Int,
        dayWithFraction: Double,
    ): Double {
        var y = year
        var m = month1Based
        if (m <= 2) {
            y -= 1
            m += 12
        }
        val a = floor(y / 100.0).toInt()
        val b = 2 - a + floor(a / 4.0).toInt()
        return floor(365.25 * (y + 4716)) +
            floor(30.6001 * (m + 1)) +
            dayWithFraction +
            b -
            1524.5
    }

    fun julianDateFromMillis(timeMillis: Long): Double =
        timeMillis.toDouble() / MILLIS_PER_DAY + UNIX_EPOCH_JD

    fun millisFromJulianDate(jd: Double): Long =
        kotlin.math.round((jd - UNIX_EPOCH_JD) * MILLIS_PER_DAY).toLong()

    fun decimalYearFromJd(jd: Double): Double =
        2000.0 + (jd - J2000_JD) / 365.25

    /**
     * NASA / Espenak & Meeus (2006) polynomial expressions for Delta T = TT - UT1 in seconds,
     * covering 1900 through 2150 with continuous piecewise segments.
     */
    fun deltaTSeconds(decimalYear: Double): Double = when {
        decimalYear in 1900.0..<1920.0 -> {
            val t = decimalYear - 1900.0
            -2.79 +
                1.494119 * t -
                0.0598939 * t * t +
                0.0061966 * t * t * t -
                0.000197 * t * t * t * t
        }
        decimalYear in 1920.0..<1941.0 -> {
            val t = decimalYear - 1920.0
            21.20 +
                0.84493 * t -
                0.076100 * t * t +
                0.0020936 * t * t * t
        }
        decimalYear in 1941.0..<1961.0 -> {
            val t = decimalYear - 1950.0
            29.07 + 0.407 * t - (t * t) / 233.0 + (t * t * t) / 2547.0
        }
        decimalYear in 1961.0..<1986.0 -> {
            val t = decimalYear - 1975.0
            45.45 + 1.067 * t - (t * t) / 260.0 - (t * t * t) / 718.0
        }
        decimalYear in 1986.0..<2005.0 -> {
            val t = decimalYear - 2000.0
            63.86 +
                0.3345 * t -
                0.060374 * t * t +
                0.0017275 * t * t * t +
                0.000651814 * t * t * t * t +
                0.00002373599 * t * t * t * t * t
        }
        decimalYear in 2005.0..<2050.0 -> {
            val t = decimalYear - 2000.0
            62.92 + 0.32217 * t + 0.005589 * t * t
        }
        decimalYear in 2050.0..2150.0 -> {
            val u = (decimalYear - 1820.0) / 100.0
            -20.0 + 32.0 * u * u - 0.5628 * (2150.0 - decimalYear)
        }
        else -> {
            val u = (decimalYear - 1820.0) / 100.0
            -20.0 + 32.0 * u * u
        }
    }

    fun jdTTFromJdUT(jdUT: Double): Double {
        val dtSec = deltaTSeconds(decimalYearFromJd(jdUT))
        return jdUT + dtSec / 86_400.0
    }

    fun normalizeDegrees(deg: Double): Double {
        val r = deg % 360.0
        val normalized = if (r < 0.0) r + 360.0 else r
        return if (normalized >= 360.0) 0.0 else normalized
    }

    /**
     * Signed shortest angular difference (toDeg - fromDeg) in [-180, +180).
     */
    fun shortestSignedDeltaDeg(fromDeg: Double, toDeg: Double): Double {
        var diff = (toDeg - fromDeg) % 360.0
        if (diff >= 180.0) diff -= 360.0
        if (diff < -180.0) diff += 360.0
        return diff
    }

    /**
     * Angular separation in degrees between two spherical directions (az/alt or ra/dec in degrees).
     */
    fun angularSeparationDeg(
        az1Deg: Double,
        alt1Deg: Double,
        az2Deg: Double,
        alt2Deg: Double,
    ): Double {
        val a1 = alt1Deg * DEG_TO_RAD
        val a2 = alt2Deg * DEG_TO_RAD
        val dAz = (az2Deg - az1Deg) * DEG_TO_RAD
        val sinHalfDAlt = sin((a2 - a1) * 0.5)
        val sinHalfDAz = sin(dAz * 0.5)
        val h = (sinHalfDAlt * sinHalfDAlt + cos(a1) * cos(a2) * sinHalfDAz * sinHalfDAz)
            .coerceIn(0.0, 1.0)
        return 2.0 * asin(sqrt(h)) * RAD_TO_DEG
    }

    /**
     * Atmospheric refraction in degrees to ADD to true (geometric) altitude to obtain apparent altitude.
     * Uses Saemundsson's formula (Meeus Ch. 16, eq. 16.4) with exact zero at zenith.
     */
    fun atmosphericRefractionDeg(trueAltitudeDeg: Double): Double {
        if (!trueAltitudeDeg.isFinite() || trueAltitudeDeg >= 89.9) return 0.0
        if (trueAltitudeDeg <= -2.0) return 0.0
        val clampedAlt = trueAltitudeDeg.coerceAtLeast(-1.0)
        val argDeg = clampedAlt + 10.3 / (clampedAlt + 5.11)
        val rArcMin = (1.02 / tan(argDeg * DEG_TO_RAD) + 0.0019279).coerceAtLeast(0.0)
        val baseDeg = rArcMin / 60.0
        return if (trueAltitudeDeg < -1.0) {
            // Smoothly taper between -1° and -2° so sub-horizon calculations stay continuous.
            baseDeg * (trueAltitudeDeg + 2.0).coerceIn(0.0, 1.0)
        } else {
            baseDeg
        }
    }

    /**
     * Horizon dip in degrees due to observer elevation above a clear sea/flat horizon
     * (`-0.0353 * sqrt(h_meters)`, i.e. `-2.12' * sqrt(h)`). Returns 0.0 for elevation <= 0 m.
     */
    fun horizonDipDeg(elevationMeters: Double): Double =
        if (elevationMeters.isFinite() && elevationMeters > 0.0) {
            -0.0353 * sqrt(elevationMeters)
        } else {
            0.0
        }

    /**
     * Nutation in longitude (deltaPsiDeg), nutation in obliquity (deltaEpsDeg),
     * and true obliquity of the ecliptic (trueObliquityDeg) for Julian Centuries T (TT).
     */
    fun nutationAndObliquity(t: Double): Triple<Double, Double, Double> {
        val t2 = t * t
        val t3 = t2 * t
        val omega = normalizeDegrees(125.04452 - 1934.136261 * t + 0.0020708 * t2 + t3 / 450_000.0) * DEG_TO_RAD
        val lSun = normalizeDegrees(280.4665 + 36000.7698 * t) * DEG_TO_RAD
        val lMoon = normalizeDegrees(218.3165 + 481267.8813 * t) * DEG_TO_RAD

        val deltaPsiArcSec =
            -17.20 * sin(omega) -
                1.32 * sin(2.0 * lSun) -
                0.23 * sin(2.0 * lMoon) +
                0.21 * sin(2.0 * omega)
        val deltaEpsArcSec =
            9.20 * cos(omega) +
                0.57 * cos(2.0 * lSun) +
                0.10 * cos(2.0 * lMoon) -
                0.09 * cos(2.0 * omega)

        val eps0Deg = 23.43929111111111 -
            (46.8150 * t + 0.00059 * t2 - 0.001813 * t3) / 3600.0
        val deltaPsiDeg = deltaPsiArcSec / 3600.0
        val deltaEpsDeg = deltaEpsArcSec / 3600.0
        return Triple(deltaPsiDeg, deltaEpsDeg, eps0Deg + deltaEpsDeg)
    }

    /**
     * Sun geocentric ecliptic position using Meeus Chapter 25 (with nutation and aberration).
     */
    fun sunGeocentricEcliptic(jdTT: Double): GeocentricEclipticPosition {
        val t = (jdTT - J2000_JD) / 36525.0
        val t2 = t * t
        val l0 = normalizeDegrees(280.46646 + 36000.76983 * t + 0.0003032 * t2)
        val mDeg = normalizeDegrees(357.52911 + 35999.05029 * t - 0.0001537 * t2)
        val mRad = mDeg * DEG_TO_RAD
        val e = 0.016708634 - 0.000042037 * t - 0.0000001267 * t2

        val c = (1.914602 - 0.004817 * t - 0.000014 * t2) * sin(mRad) +
            (0.019993 - 0.000101 * t) * sin(2.0 * mRad) +
            0.000289 * sin(3.0 * mRad)

        val trueLongDeg = normalizeDegrees(l0 + c)
        val trueAnomRad = (mDeg + c) * DEG_TO_RAD
        val radiusAu = (1.000001018 * (1.0 - e * e)) / (1.0 + e * cos(trueAnomRad))

        val (deltaPsiDeg, _, trueObliquityDeg) = nutationAndObliquity(t)
        // Aberration (-20.4898" / R) + nutation in longitude
        val aberrationDeg = -0.0056916 / radiusAu
        val apparentLongDeg = normalizeDegrees(trueLongDeg + aberrationDeg + deltaPsiDeg)

        return GeocentricEclipticPosition(
            meanLongitudeDeg = trueLongDeg,
            apparentLongitudeDeg = apparentLongDeg,
            latitudeDeg = 0.0,
            distanceKm = radiusAu * AU_KM,
            deltaPsiDeg = deltaPsiDeg,
            trueObliquityDeg = trueObliquityDeg,
        )
    }

    /**
     * Moon geocentric ecliptic position using Meeus Chapter 47 (full 60-term Table 47.A & 47.B)
     * plus nutation. Accepts Julian Ephemeris Day (TD/TT).
     */
    fun moonGeocentricEcliptic(jdTT: Double): GeocentricEclipticPosition {
        val t = (jdTT - J2000_JD) / 36525.0
        val t2 = t * t
        val t3 = t2 * t
        val t4 = t3 * t

        val lPrime = normalizeDegrees(
            218.3164477 + 481267.88123421 * t - 0.0015786 * t2 + t3 / 538841.0 - t4 / 65194000.0,
        )
        val d = normalizeDegrees(
            297.8501921 + 445267.1114034 * t - 0.0018819 * t2 + t3 / 545868.0 - t4 / 113065000.0,
        )
        val m = normalizeDegrees(
            357.5291092 + 35999.0502909 * t - 0.0001536 * t2 + t3 / 24490000.0,
        )
        val mPrime = normalizeDegrees(
            134.9633964 + 477198.8675055 * t + 0.0087414 * t2 + t3 / 69699.0 - t4 / 14712000.0,
        )
        val f = normalizeDegrees(
            93.2720950 + 483202.0175233 * t - 0.0036539 * t2 - t3 / 3526000.0 + t4 / 863310000.0,
        )

        val a1 = normalizeDegrees(119.75 + 131.849 * t)
        val a2 = normalizeDegrees(53.09 + 479264.290 * t)
        val a3 = normalizeDegrees(313.45 + 481266.484 * t)
        val e = 1.0 - 0.002516 * t - 0.0000074 * t2
        val e2 = e * e

        var sumL = 0.0
        var sumR = 0.0
        for (i in MOON_LR_D.indices) {
            val dm = MOON_LR_M[i]
            val eFactor = when (abs(dm)) {
                1 -> e
                2 -> e2
                else -> 1.0
            }
            val argRad = (
                MOON_LR_D[i] * d +
                    dm * m +
                    MOON_LR_MP[i] * mPrime +
                    MOON_LR_F[i] * f
                ) * DEG_TO_RAD
            val sl = MOON_LR_SL[i]
            if (sl != 0) {
                sumL += sl * eFactor * sin(argRad)
            }
            val sr = MOON_LR_SR[i]
            if (sr != 0) {
                sumR += sr * eFactor * cos(argRad)
            }
        }
        sumL += 3958.0 * sin(a1 * DEG_TO_RAD) +
            1962.0 * sin((lPrime - f) * DEG_TO_RAD) +
            318.0 * sin(a2 * DEG_TO_RAD)

        var sumB = 0.0
        for (i in MOON_B_D.indices) {
            val dm = MOON_B_M[i]
            val eFactor = when (abs(dm)) {
                1 -> e
                2 -> e2
                else -> 1.0
            }
            val argRad = (
                MOON_B_D[i] * d +
                    dm * m +
                    MOON_B_MP[i] * mPrime +
                    MOON_B_F[i] * f
                ) * DEG_TO_RAD
            sumB += MOON_B_SB[i] * eFactor * sin(argRad)
        }
        sumB += -2235.0 * sin(lPrime * DEG_TO_RAD) +
            382.0 * sin(a3 * DEG_TO_RAD) +
            175.0 * sin((a1 - f) * DEG_TO_RAD) +
            175.0 * sin((a1 + f) * DEG_TO_RAD) +
            127.0 * sin((lPrime - mPrime) * DEG_TO_RAD) -
            115.0 * sin((lPrime + mPrime) * DEG_TO_RAD)

        val (deltaPsiDeg, _, trueObliquityDeg) = nutationAndObliquity(t)
        val meanLonDeg = normalizeDegrees(lPrime + sumL / 1_000_000.0)
        val apparentLonDeg = normalizeDegrees(meanLonDeg + deltaPsiDeg)
        val latDeg = sumB / 1_000_000.0
        val distanceKm = 385_000.56 + sumR / 1_000.0

        return GeocentricEclipticPosition(
            meanLongitudeDeg = meanLonDeg,
            apparentLongitudeDeg = apparentLonDeg,
            latitudeDeg = latDeg,
            distanceKm = distanceKm,
            deltaPsiDeg = deltaPsiDeg,
            trueObliquityDeg = trueObliquityDeg,
        )
    }

    /**
     * Computes apparent topocentric Azimuth (0°=N, 90°=E, 180°=S, 270°=W), Altitude,
     * angular diameter, distance, illumination fraction, and phase for Sun or Moon.
     */
    fun bodyAzAlt(
        body: PlannerBody,
        timeMillis: Long,
        latDeg: Double,
        lonDeg: Double,
        elevationMeters: Double = 0.0,
        applyRefraction: Boolean = true,
    ): BodyPosition {
        val jdUT = julianDateFromMillis(timeMillis)
        val jdTT = jdTTFromJdUT(jdUT)

        val sunEcl = sunGeocentricEcliptic(jdTT)
        val bodyEcl = when (body) {
            PlannerBody.SUN -> sunEcl
            PlannerBody.MOON -> moonGeocentricEcliptic(jdTT)
        }

        val (raDeg, decDeg) = eclipticToEquatorialDeg(
            lonDeg = bodyEcl.apparentLongitudeDeg,
            latDeg = bodyEcl.latitudeDeg,
            obliquityDeg = bodyEcl.trueObliquityDeg,
        )

        // Greenwich Apparent Sidereal Time (Meeus Ch. 12)
        val tu = (jdUT - J2000_JD) / 36525.0
        val gmstDeg = normalizeDegrees(
            280.46061837 +
                360.98564736629 * (jdUT - J2000_JD) +
                0.000387933 * tu * tu -
                (tu * tu * tu) / 38_710_000.0,
        )
        val gastDeg = normalizeDegrees(
            gmstDeg + bodyEcl.deltaPsiDeg * cos(bodyEcl.trueObliquityDeg * DEG_TO_RAD),
        )
        val lastDeg = normalizeDegrees(gastDeg + lonDeg)
        val hourAngleRad = (lastDeg - raDeg) * DEG_TO_RAD
        val decRad = decDeg * DEG_TO_RAD

        // WGS-84 geocentric observer constants (Meeus Ch. 11)
        val latRad = latDeg.coerceIn(-90.0, 90.0) * DEG_TO_RAD
        val oneMinusF = 1.0 - WGS84_FLATTENING
        val u = atan(oneMinusF * tan(latRad))
        val elevRatio = elevationMeters / (WGS84_A_KM * 1000.0)
        val rhoSinPhiPrime = oneMinusF * sin(u) + elevRatio * sin(latRad)
        val rhoCosPhiPrime = cos(u) + elevRatio * cos(latRad)

        // Rigorous topocentric parallax in equatorial meridian vector frame
        val sinPi = (WGS84_A_KM / bodyEcl.distanceKm).coerceIn(0.0, 0.5)
        val cosDec = cos(decRad)
        val xTopo = cosDec * cos(hourAngleRad) - rhoCosPhiPrime * sinPi
        val yTopo = cosDec * sin(hourAngleRad)
        val zTopo = sin(decRad) - rhoSinPhiPrime * sinPi
        val rTopo = sqrt(xTopo * xTopo + yTopo * yTopo + zTopo * zTopo).coerceAtLeast(1e-12)

        val hPrimeRad = atan2(yTopo, xTopo)
        val decPrimeRad = asin((zTopo / rTopo).coerceIn(-1.0, 1.0))
        val topoDistanceKm = bodyEcl.distanceKm * rTopo

        // Topocentric equatorial (H', dec') -> Horizontal (Az, Alt)
        val sinPhi = sin(latRad)
        val cosPhi = cos(latRad)
        val sinDecP = sin(decPrimeRad)
        val cosDecP = cos(decPrimeRad)
        val sinH = sin(hPrimeRad)
        val cosH = cos(hPrimeRad)

        val sinAlt = (sinPhi * sinDecP + cosPhi * cosDecP * cosH).coerceIn(-1.0, 1.0)
        val trueAltDeg = asin(sinAlt) * RAD_TO_DEG
        val azRad = atan2(-sinH * cosDecP, sinDecP * cosPhi - cosDecP * sinPhi * cosH)
        val azDeg = normalizeDegrees(azRad * RAD_TO_DEG)

        val apparentAltDeg = if (applyRefraction) {
            trueAltDeg + atmosphericRefractionDeg(trueAltDeg)
        } else {
            trueAltDeg
        }

        val radiusKm = when (body) {
            PlannerBody.SUN -> SUN_RADIUS_KM
            PlannerBody.MOON -> MOON_RADIUS_KM
        }
        val angularDiameterDeg = 2.0 * asin((radiusKm / topoDistanceKm).coerceIn(0.0, 1.0)) * RAD_TO_DEG

        val (illum, phaseFrac, phaseName, isWaxing) = when (body) {
            PlannerBody.SUN -> MoonPhaseMetrics(1.0, 0.5, "Daylight", true)
            PlannerBody.MOON -> computeMoonPhaseMetrics(sunEcl, bodyEcl)
        }

        val topoRaDeg = normalizeDegrees(lastDeg - hPrimeRad * RAD_TO_DEG)
        return BodyPosition(
            body = body,
            timeMillis = timeMillis,
            azimuthDeg = azDeg,
            altitudeDeg = apparentAltDeg,
            trueAltitudeDeg = trueAltDeg,
            angularDiameterDeg = angularDiameterDeg,
            distanceKm = topoDistanceKm,
            illuminationFraction = illum,
            phaseFraction = phaseFrac,
            phaseName = phaseName,
            isWaxing = isWaxing,
            raHours = topoRaDeg / 15.0,
            decDeg = decPrimeRad * RAD_TO_DEG,
        )
    }

    /**
     * Classifies sky twilight state based on apparent solar altitude.
     */
    fun classifyTwilight(sunAltitudeDeg: Double): TwilightState = when {
        sunAltitudeDeg > GOLDEN_HOUR_HIGH_ALT_DEG -> TwilightState.DAYLIGHT
        sunAltitudeDeg >= GOLDEN_HOUR_LOW_ALT_DEG -> TwilightState.GOLDEN_HOUR
        sunAltitudeDeg >= BLUE_HOUR_LOW_ALT_DEG -> TwilightState.BLUE_HOUR
        sunAltitudeDeg >= NAUTICAL_TWILIGHT_ALT_DEG -> TwilightState.NAUTICAL_TWILIGHT
        sunAltitudeDeg >= ASTRONOMICAL_TWILIGHT_ALT_DEG -> TwilightState.ASTRONOMICAL_TWILIGHT
        else -> TwilightState.NIGHT
    }

    /**
     * Finds all instants within [startMillis, endMillis] where [body] crosses [targetAzimuthDeg].
     * Scans in [stepMillis] increments (default 2 minutes), handles 359° <-> 0° wraparound safely,
     * and refines each crossing via bisection to <= [precisionMillis] (default 1 second).
     */
    fun findAzimuthCrossings(
        body: PlannerBody,
        targetAzimuthDeg: Double,
        startMillis: Long,
        endMillis: Long,
        latDeg: Double,
        lonDeg: Double,
        elevationMeters: Double = 0.0,
        applyRefraction: Boolean = true,
        stepMillis: Long = 120_000L,
        precisionMillis: Long = 1_000L,
    ): List<BodyPosition> {
        if (endMillis <= startMillis || stepMillis <= 0L) return emptyList()
        val normalizedTarget = normalizeDegrees(targetAzimuthDeg)
        val results = mutableListOf<BodyPosition>()

        var prevTime = startMillis
        var prevPos = bodyAzAlt(body, prevTime, latDeg, lonDeg, elevationMeters, applyRefraction)
        var prevDiff = shortestSignedDeltaDeg(normalizedTarget, prevPos.azimuthDeg)

        var currTime = (prevTime + stepMillis).coerceAtMost(endMillis)
        while (prevTime < endMillis) {
            val currPos = bodyAzAlt(body, currTime, latDeg, lonDeg, elevationMeters, applyRefraction)
            val currDiff = shortestSignedDeltaDeg(normalizedTarget, currPos.azimuthDeg)

            // Valid crossing: sign change across 0° (not across ±180° opposite side!)
            val isExactStart = abs(prevDiff) < 1e-4
            val crossedZero = (prevDiff < 0.0 && currDiff >= 0.0 || prevDiff > 0.0 && currDiff <= 0.0) &&
                abs(currDiff - prevDiff) < 90.0

            if (isExactStart) {
                if (results.none { abs(it.timeMillis - prevPos.timeMillis) < stepMillis }) {
                    results.add(prevPos)
                }
            } else if (crossedZero) {
                val refined = refineAzimuthCrossing(
                    body = body,
                    targetAzimuthDeg = normalizedTarget,
                    lowTime = prevTime,
                    highTime = currTime,
                    lowDiff = prevDiff,
                    latDeg = latDeg,
                    lonDeg = lonDeg,
                    elevationMeters = elevationMeters,
                    applyRefraction = applyRefraction,
                    precisionMillis = precisionMillis,
                )
                if (results.none { abs(it.timeMillis - refined.timeMillis) < stepMillis }) {
                    results.add(refined)
                }
            }

            prevTime = currTime
            prevPos = currPos
            prevDiff = currDiff
            currTime = (currTime + stepMillis).coerceAtMost(endMillis)
        }
        return results
    }

    /**
     * Computes sunrise, sunset, solar noon, civil/nautical/astronomical twilight,
     * and golden/blue hour windows for the 24-hour UTC window starting at [dayStartMillis].
     */
    fun computeDayTwilightAndWindows(
        dayStartMillis: Long,
        latDeg: Double,
        lonDeg: Double,
        elevationMeters: Double = 0.0,
        applyElevationCorrection: Boolean = false,
    ): DayTwilightSummary {
        val dayEndMillis = dayStartMillis + 86_400_000L
        val stepMillis = 5 * 60_000L // 5-minute coarse scan
        val dipDeg = if (applyElevationCorrection) horizonDipDeg(elevationMeters) else 0.0
        val sunriseThresholdDeg = SUNRISE_SUNSET_ALT_DEG + dipDeg

        var sunrise: Pair<Long, Double>? = null
        var sunset: Pair<Long, Double>? = null
        var civilDawn: Long? = null
        var civilDusk: Long? = null
        var nauticalDawn: Long? = null
        var nauticalDusk: Long? = null
        var astroDawn: Long? = null
        var astroDusk: Long? = null
        var goldenMorningStart: Long? = null
        var goldenMorningEnd: Long? = null
        var goldenEveningStart: Long? = null
        var goldenEveningEnd: Long? = null

        var bestNoonTime = dayStartMillis
        var bestNoonAlt = -90.0

        var prevT = dayStartMillis
        var prevAlt = bodyAzAlt(PlannerBody.SUN, prevT, latDeg, lonDeg, elevationMeters, applyRefraction = false).trueAltitudeDeg
        if (prevAlt > bestNoonAlt) {
            bestNoonAlt = prevAlt
            bestNoonTime = prevT
        }

        var t = prevT + stepMillis
        while (t <= dayEndMillis) {
            val alt = bodyAzAlt(PlannerBody.SUN, t, latDeg, lonDeg, elevationMeters, applyRefraction = false).trueAltitudeDeg
            if (alt > bestNoonAlt) {
                bestNoonAlt = alt
                bestNoonTime = t
            }

            fun checkThreshold(thresholdDeg: Double, onRise: (Long) -> Unit, onSet: (Long) -> Unit) {
                if (prevAlt < thresholdDeg && alt >= thresholdDeg) {
                    onRise(refineSunAltitudeCrossing(prevT, t, thresholdDeg, rising = true, latDeg, lonDeg, elevationMeters))
                } else if (prevAlt >= thresholdDeg && alt < thresholdDeg) {
                    onSet(refineSunAltitudeCrossing(prevT, t, thresholdDeg, rising = false, latDeg, lonDeg, elevationMeters))
                }
            }

            checkThreshold(
                sunriseThresholdDeg,
                onRise = { ms ->
                    if (sunrise == null) {
                        val pos = bodyAzAlt(PlannerBody.SUN, ms, latDeg, lonDeg, elevationMeters, applyRefraction = true)
                        sunrise = ms to pos.azimuthDeg
                    }
                },
                onSet = { ms ->
                    if (sunset == null) {
                        val pos = bodyAzAlt(PlannerBody.SUN, ms, latDeg, lonDeg, elevationMeters, applyRefraction = true)
                        sunset = ms to pos.azimuthDeg
                    }
                },
            )
            checkThreshold(CIVIL_TWILIGHT_ALT_DEG, { if (civilDawn == null) civilDawn = it }, { if (civilDusk == null) civilDusk = it })
            checkThreshold(NAUTICAL_TWILIGHT_ALT_DEG, { if (nauticalDawn == null) nauticalDawn = it }, { if (nauticalDusk == null) nauticalDusk = it })
            checkThreshold(ASTRONOMICAL_TWILIGHT_ALT_DEG, { if (astroDawn == null) astroDawn = it }, { if (astroDusk == null) astroDusk = it })
            checkThreshold(GOLDEN_HOUR_LOW_ALT_DEG, { if (goldenMorningStart == null) goldenMorningStart = it }, { if (goldenEveningEnd == null) goldenEveningEnd = it })
            checkThreshold(GOLDEN_HOUR_HIGH_ALT_DEG, { if (goldenMorningEnd == null) goldenMorningEnd = it }, { if (goldenEveningStart == null) goldenEveningStart = it })

            prevT = t
            prevAlt = alt
            t += stepMillis
        }

        // Refine solar noon via golden-section search in [bestNoonTime - step, bestNoonTime + step]
        val (refinedNoonTime, refinedNoonAlt) = refineSolarNoon(
            (bestNoonTime - stepMillis).coerceAtLeast(dayStartMillis),
            (bestNoonTime + stepMillis).coerceAtMost(dayEndMillis),
            latDeg,
            lonDeg,
            elevationMeters,
        )

        val morningGolden = if (goldenMorningStart != null && goldenMorningEnd != null && goldenMorningEnd > goldenMorningStart) {
            TimeWindowMillis(goldenMorningStart, goldenMorningEnd)
        } else {
            null
        }
        val eveningGolden = if (goldenEveningStart != null && goldenEveningEnd != null && goldenEveningEnd > goldenEveningStart) {
            TimeWindowMillis(goldenEveningStart, goldenEveningEnd)
        } else {
            null
        }
        val morningBlue = if (civilDawn != null && goldenMorningStart != null && goldenMorningStart > civilDawn) {
            TimeWindowMillis(civilDawn, goldenMorningStart)
        } else {
            null
        }
        val eveningBlue = if (goldenEveningEnd != null && civilDusk != null && civilDusk > goldenEveningEnd) {
            TimeWindowMillis(goldenEveningEnd, civilDusk)
        } else {
            null
        }

        return DayTwilightSummary(
            sunriseMillis = sunrise?.first,
            sunsetMillis = sunset?.first,
            sunriseAzimuthDeg = sunrise?.second,
            sunsetAzimuthDeg = sunset?.second,
            solarNoonMillis = refinedNoonTime,
            solarNoonAltitudeDeg = refinedNoonAlt,
            civilDawnMillis = civilDawn,
            civilDuskMillis = civilDusk,
            nauticalDawnMillis = nauticalDawn,
            nauticalDuskMillis = nauticalDusk,
            astronomicalDawnMillis = astroDawn,
            astronomicalDuskMillis = astroDusk,
            morningGoldenHour = morningGolden,
            eveningGoldenHour = eveningGolden,
            morningBlueHour = morningBlue,
            eveningBlueHour = eveningBlue,
        )
    }

    /**
     * Finds the rising (morning) and setting (evening) instants within `[dayStartMillis, dayStartMillis + 24h]`
     * when the Sun's true geometric altitude crosses [thresholdTrueAltDeg], refined via bisection to <= 1 second.
     */
    fun findSolarAltitudeCrossings(
        dayStartMillis: Long,
        thresholdTrueAltDeg: Double,
        latDeg: Double,
        lonDeg: Double,
        elevationMeters: Double = 0.0,
    ): Pair<Long?, Long?> {
        val dayEndMillis = dayStartMillis + 86_400_000L
        val stepMillis = 10 * 60_000L
        var riseMs: Long? = null
        var setMs: Long? = null
        var prevT = dayStartMillis
        var prevAlt = bodyAzAlt(PlannerBody.SUN, prevT, latDeg, lonDeg, elevationMeters, applyRefraction = false).trueAltitudeDeg
        var t = prevT + stepMillis
        while (t <= dayEndMillis) {
            val alt = bodyAzAlt(PlannerBody.SUN, t, latDeg, lonDeg, elevationMeters, applyRefraction = false).trueAltitudeDeg
            if (riseMs == null && prevAlt < thresholdTrueAltDeg && alt >= thresholdTrueAltDeg) {
                riseMs = refineSunAltitudeCrossing(prevT, t, thresholdTrueAltDeg, rising = true, latDeg, lonDeg, elevationMeters)
            } else if (setMs == null && prevAlt >= thresholdTrueAltDeg && alt < thresholdTrueAltDeg) {
                setMs = refineSunAltitudeCrossing(prevT, t, thresholdTrueAltDeg, rising = false, latDeg, lonDeg, elevationMeters)
            }
            prevT = t
            prevAlt = alt
            t += stepMillis
        }
        return riseMs to setMs
    }

    /**
     * Finds the exact instant of New Moon (targetElongationDeg = 0.0) or Full Moon (180.0)
     * nearest to [approxTimeMillis] within ±15 days using ecliptic longitude elongation bisection.
     */
    fun findNearestMoonPhaseMillis(
        approxTimeMillis: Long,
        targetElongationDeg: Double,
    ): Long {
        fun elongationError(ms: Long): Double {
            val jdTT = jdTTFromJdUT(julianDateFromMillis(ms))
            val sunLon = sunGeocentricEcliptic(jdTT).apparentLongitudeDeg
            val moonLon = moonGeocentricEcliptic(jdTT).apparentLongitudeDeg
            val elong = normalizeDegrees(moonLon - sunLon)
            return shortestSignedDeltaDeg(targetElongationDeg, elong)
        }

        // Scan in 6-hour steps across ±15 days to bracket the exact crossing
        val halfSpan = 15L * 86_400_000L
        val step = 6L * 3_600_000L
        var bestT = approxTimeMillis
        var bestErr = Double.POSITIVE_INFINITY

        var tPrev = approxTimeMillis - halfSpan
        var ePrev = elongationError(tPrev)
        var tCurr = tPrev + step
        while (tCurr <= approxTimeMillis + halfSpan) {
            val eCurr = elongationError(tCurr)
            if (ePrev <= 0.0 && eCurr >= 0.0 && abs(eCurr - ePrev) < 90.0) {
                var lo = tPrev
                var hi = tCurr
                var eLo = ePrev
                while (hi - lo > 1_000L) {
                    val mid = lo + (hi - lo) / 2L
                    val eMid = elongationError(mid)
                    if (eLo <= 0.0 && eMid >= 0.0) {
                        hi = mid
                    } else {
                        lo = mid
                        eLo = eMid
                    }
                }
                val candidate = lo + (hi - lo) / 2L
                val dist = abs(candidate - approxTimeMillis).toDouble()
                if (dist < bestErr) {
                    bestErr = dist
                    bestT = candidate
                }
            }
            tPrev = tCurr
            ePrev = eCurr
            tCurr += step
        }
        return bestT
    }

    private fun refineAzimuthCrossing(
        body: PlannerBody,
        targetAzimuthDeg: Double,
        lowTime: Long,
        highTime: Long,
        lowDiff: Double,
        latDeg: Double,
        lonDeg: Double,
        elevationMeters: Double,
        applyRefraction: Boolean,
        precisionMillis: Long,
    ): BodyPosition {
        var lo = lowTime
        var hi = highTime
        var loD = lowDiff
        while (hi - lo > precisionMillis) {
            val mid = lo + (hi - lo) / 2L
            val midPos = bodyAzAlt(body, mid, latDeg, lonDeg, elevationMeters, applyRefraction)
            val midD = shortestSignedDeltaDeg(targetAzimuthDeg, midPos.azimuthDeg)
            if ((loD < 0.0 && midD >= 0.0) || (loD > 0.0 && midD <= 0.0)) {
                hi = mid
            } else {
                lo = mid
                loD = midD
            }
        }
        val finalTime = lo + (hi - lo) / 2L
        return bodyAzAlt(body, finalTime, latDeg, lonDeg, elevationMeters, applyRefraction)
    }

    private fun refineSunAltitudeCrossing(
        lowTime: Long,
        highTime: Long,
        thresholdDeg: Double,
        rising: Boolean,
        latDeg: Double,
        lonDeg: Double,
        elevationMeters: Double,
    ): Long {
        var lo = lowTime
        var hi = highTime
        while (hi - lo > 1_000L) {
            val mid = lo + (hi - lo) / 2L
            val alt = bodyAzAlt(PlannerBody.SUN, mid, latDeg, lonDeg, elevationMeters, applyRefraction = false).trueAltitudeDeg
            val onRightSide = if (rising) alt >= thresholdDeg else alt < thresholdDeg
            if (onRightSide) hi = mid else lo = mid
        }
        return lo + (hi - lo) / 2L
    }

    private fun refineSolarNoon(
        startMillis: Long,
        endMillis: Long,
        latDeg: Double,
        lonDeg: Double,
        elevationMeters: Double,
    ): Pair<Long, Double> {
        var a = startMillis.toDouble()
        var b = endMillis.toDouble()
        val phi = 0.6180339887498949
        var c = b - (b - a) * phi
        var d = a + (b - a) * phi
        var fc = bodyAzAlt(PlannerBody.SUN, c.toLong(), latDeg, lonDeg, elevationMeters, applyRefraction = true).altitudeDeg
        var fd = bodyAzAlt(PlannerBody.SUN, d.toLong(), latDeg, lonDeg, elevationMeters, applyRefraction = true).altitudeDeg
        while (b - a > 1_000.0) {
            if (fc < fd) {
                a = c
                c = d
                fc = fd
                d = a + (b - a) * phi
                fd = bodyAzAlt(PlannerBody.SUN, d.toLong(), latDeg, lonDeg, elevationMeters, applyRefraction = true).altitudeDeg
            } else {
                b = d
                d = c
                fd = fc
                c = b - (b - a) * phi
                fc = bodyAzAlt(PlannerBody.SUN, c.toLong(), latDeg, lonDeg, elevationMeters, applyRefraction = true).altitudeDeg
            }
        }
        val mid = ((a + b) * 0.5).toLong()
        val pos = bodyAzAlt(PlannerBody.SUN, mid, latDeg, lonDeg, elevationMeters, applyRefraction = true)
        return mid to pos.altitudeDeg
    }

    fun eclipticToEquatorialDeg(
        lonDeg: Double,
        latDeg: Double,
        obliquityDeg: Double,
    ): Pair<Double, Double> {
        val lam = lonDeg * DEG_TO_RAD
        val bet = latDeg * DEG_TO_RAD
        val eps = obliquityDeg * DEG_TO_RAD
        val sinLam = sin(lam)
        val cosLam = cos(lam)
        val sinBet = sin(bet)
        val cosBet = cos(bet)
        val sinEps = sin(eps)
        val cosEps = cos(eps)

        val ra = atan2(sinLam * cosEps - tan(bet) * sinEps, cosLam)
        val dec = asin((sinBet * cosEps + cosBet * sinEps * sinLam).coerceIn(-1.0, 1.0))
        return normalizeDegrees(ra * RAD_TO_DEG) to (dec * RAD_TO_DEG)
    }

    /**
     * Exact inverse of [eclipticToEquatorialDeg]: converts equatorial (raDeg, decDeg)
     * to ecliptic (longitudeDeg in [0, 360), latitudeDeg in [-90, 90]).
     */
    fun equatorialToEclipticDeg(
        raDeg: Double,
        decDeg: Double,
        obliquityDeg: Double,
    ): Pair<Double, Double> {
        val ra = raDeg * DEG_TO_RAD
        val dec = decDeg * DEG_TO_RAD
        val eps = obliquityDeg * DEG_TO_RAD
        val sinRa = sin(ra)
        val cosRa = cos(ra)
        val sinDec = sin(dec)
        val cosDec = cos(dec)
        val sinEps = sin(eps)
        val cosEps = cos(eps)

        val lon = atan2(sinRa * cosEps + tan(dec) * sinEps, cosRa)
        val lat = asin((sinDec * cosEps - cosDec * sinEps * sinRa).coerceIn(-1.0, 1.0))
        return normalizeDegrees(lon * RAD_TO_DEG) to (lat * RAD_TO_DEG)
    }

    private data class MoonPhaseMetrics(
        val illumination: Double,
        val phaseFraction: Double,
        val phaseName: String,
        val isWaxing: Boolean,
    )

    private fun computeMoonPhaseMetrics(
        sun: GeocentricEclipticPosition,
        moon: GeocentricEclipticPosition,
    ): MoonPhaseMetrics {
        val (sunRa, sunDec) = eclipticToEquatorialDeg(sun.apparentLongitudeDeg, sun.latitudeDeg, sun.trueObliquityDeg)
        val (moonRa, moonDec) = eclipticToEquatorialDeg(moon.apparentLongitudeDeg, moon.latitudeDeg, moon.trueObliquityDeg)

        val sDec = sunDec * DEG_TO_RAD
        val mDec = moonDec * DEG_TO_RAD
        val dRa = (sunRa - moonRa) * DEG_TO_RAD
        val cosPsi = (sin(sDec) * sin(mDec) + cos(sDec) * cos(mDec) * cos(dRa)).coerceIn(-1.0, 1.0)
        val psi = acos(cosPsi)
        val phaseAngle = atan2(sun.distanceKm * sin(psi), moon.distanceKm - sun.distanceKm * cosPsi)
        val illumination = ((1.0 + cos(phaseAngle)) * 0.5).coerceIn(0.0, 1.0)

        val elongDeg = normalizeDegrees(moon.apparentLongitudeDeg - sun.apparentLongitudeDeg)
        val phaseFraction = elongDeg / 360.0
        val isWaxing = elongDeg < 180.0
        val phaseName = when {
            elongDeg < 11.25 || elongDeg >= 348.75 -> "New Moon"
            elongDeg < 78.75 -> "Waxing Crescent"
            elongDeg < 101.25 -> "First Quarter"
            elongDeg < 168.75 -> "Waxing Gibbous"
            elongDeg < 191.25 -> "Full Moon"
            elongDeg < 258.75 -> "Waning Gibbous"
            elongDeg < 281.25 -> "Last Quarter"
            else -> "Waning Crescent"
        }
        return MoonPhaseMetrics(illumination, phaseFraction, phaseName, isWaxing)
    }

    // =========================================================================
    // Meeus Chapter 47 — Table 47.A (60 periodic terms for Σl and Σr)
    // =========================================================================
    private val MOON_LR_D = intArrayOf(
        0, 2, 2, 0, 0, 0, 2, 2, 2, 2,
        0, 1, 0, 2, 0, 0, 4, 0, 4, 2,
        2, 1, 1, 2, 2, 4, 2, 0, 2, 2,
        1, 2, 0, 0, 2, 2, 2, 4, 0, 3,
        2, 4, 0, 2, 2, 2, 4, 0, 4, 1,
        2, 0, 1, 3, 4, 2, 0, 1, 2, 2,
    )
    private val MOON_LR_M = intArrayOf(
        0, 0, 0, 0, 1, 0, 0, -1, 0, -1,
        1, 0, 1, 0, 0, 0, 0, 0, 0, 1,
        1, 0, 1, -1, 0, 0, 0, 1, 0, -1,
        0, -2, 1, 2, -2, 0, 0, -1, 0, 0,
        1, -1, 2, 2, 1, -1, 0, 0, -1, 0,
        1, 0, 1, 0, 0, -1, 2, 1, 0, 0,
    )
    private val MOON_LR_MP = intArrayOf(
        1, -1, 0, 2, 0, 0, -2, -1, 1, 0,
        -1, 0, 1, 0, 1, 1, -1, 3, -2, -1,
        0, -1, 0, 1, 2, 0, -3, -2, -1, -2,
        1, 0, 2, 0, -1, 1, 0, -1, 2, 0,
        3, -2, -1, -1, 2, 1, -2, 0, 1, 2,
        -1, 1, 1, -1, -1, 2, 0, -1, -1, -2,
    )
    private val MOON_LR_F = intArrayOf(
        0, 0, 0, 0, 0, 2, 0, 0, 0, 0,
        0, 0, 0, -2, 2, -2, 0, 0, 0, 0,
        0, 0, 0, 0, 0, 0, 0, 0, 2, 0,
        0, 0, 0, 0, 0, -2, 2, 0, 2, 0,
        0, 0, 0, 0, 0, -2, 2, -2, 0, 0,
        -2, -2, 0, 0, -2, 0, 0, 0, 2, -2,
    )
    private val MOON_LR_SL = intArrayOf(
        6288774, 1274027, 658314, 213618, -185116, -114332, 58793, 57066, 53322, 45758,
        -40923, -34720, -30383, 15327, -12528, 10980, 10675, 10034, 8548, -7888,
        -6766, -5163, 4987, 4036, 3994, 3861, 3665, -2689, -2602, 2390,
        -2348, 2236, -2120, -2069, 2048, -1773, -1595, 1215, -1110, -892,
        -810, 759, -713, -700, 691, 596, 549, 537, 520, -487,
        -399, -381, 351, -340, 330, 327, -323, 299, 294, 0,
    )
    private val MOON_LR_SR = intArrayOf(
        -20905355, -3699111, -2955968, -569925, 48888, -3149, 246158, -152138, -170733, -204586,
        -129620, 108743, 104755, 10321, 0, 79661, -34782, -23210, -21636, 24208,
        30824, -8379, -16675, -12831, -10445, -11650, 14403, -7003, 0, 10056,
        6322, -9884, 5751, 0, -4950, 4130, 0, -3958, 0, 3258,
        2616, -1897, -2117, 2354, 0, 0, -1423, -1117, -1571, -1739,
        0, -4421, 0, 0, 0, 0, 1165, 0, 0, 8752,
    )

    // =========================================================================
    // Meeus Chapter 47 — Table 47.B (60 periodic terms for Σb)
    // =========================================================================
    private val MOON_B_D = intArrayOf(
        0, 0, 0, 2, 2, 2, 2, 0, 2, 0,
        2, 2, 2, 2, 2, 2, 2, 0, 4, 0,
        0, 0, 1, 0, 0, 0, 1, 0, 4, 4,
        0, 4, 2, 2, 2, 2, 0, 2, 2, 2,
        2, 4, 2, 2, 0, 2, 1, 1, 0, 2,
        1, 2, 0, 4, 4, 1, 4, 1, 4, 2,
    )
    private val MOON_B_M = intArrayOf(
        0, 0, 0, 0, 0, 0, 0, 0, 0, 0,
        -1, 0, 0, 1, -1, -1, -1, 1, 0, 1,
        0, 1, 0, 1, 1, 1, 0, 0, 0, 0,
        0, 0, 0, 0, -1, 0, 0, 0, 0, 1,
        1, 0, -1, -2, 0, 1, 1, 1, 1, 1,
        0, -1, 1, 0, -1, 0, 0, 0, -1, -2,
    )
    private val MOON_B_MP = intArrayOf(
        0, 1, 1, 0, -1, -1, 0, 2, 1, 2,
        0, -2, 1, 0, -1, 0, -1, -1, -1, 0,
        0, -1, 0, 1, 1, 0, 0, 3, 0, -1,
        1, -2, 0, 2, 1, -2, 3, 2, -3, -1,
        0, 0, 1, 0, 1, 1, 0, 0, -2, -1,
        1, -2, 2, -2, -1, 1, 1, -1, 0, 0,
    )
    private val MOON_B_F = intArrayOf(
        1, 1, -1, -1, -1, 1, 1, 1, 1, -1,
        -1, -1, -1, -1, 1, 1, -1, 1, -1, 1,
        3, -1, -1, 1, -1, -1, 1, 1, -1, 1,
        -3, -1, -3, 1, -1, 1, -1, -1, -1, 1,
        1, 1, 1, -1, 3, -1, -1, 1, -1, -1,
        1, -1, 1, 1, -1, -1, -1, -1, -1, 1,
    )
    private val MOON_B_SB = intArrayOf(
        5128122, 280602, 277693, 173237, 55413, 46271, 32573, 17198, 9266, 8822,
        8216, 4324, 4200, -3359, 2463, 2211, 2065, -1870, 1828, -1794,
        -1749, -1565, -1491, -1475, -1410, -1344, -1335, 1107, 1021, 833,
        777, 671, 607, 596, 491, -451, 439, 422, 421, -366,
        -351, 331, 315, 302, -283, -229, 223, 223, -220, -220,
        -185, 181, -177, 176, 166, -164, 132, -119, 115, 107,
    )
}
