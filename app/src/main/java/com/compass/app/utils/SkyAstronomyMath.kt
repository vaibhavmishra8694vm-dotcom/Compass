package com.compass.app.utils

import androidx.compose.runtime.Immutable
import kotlin.math.PI
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Pure Kotlin astronomy mathematics (zero Android dependencies, JVM unit-testable).
 *
 * Covers Julian Date, GMST/LST, rigorous IAU precession (J2000 <-> of-date),
 * RA/Dec <-> Alt/Az with Saemundsson atmospheric refraction, galactic <-> equatorial
 * coordinates, rise/transit/set (including circumpolar and never-rising cases),
 * twilight windows (reusing [SunMoonUtils]), angular separation, and fast 3x3
 * rotation matrices for 60 fps canvas projection.
 */
object SkyAstronomyMath {

    const val J2000_JD: Double = 2451545.0
    const val UNIX_EPOCH_JD: Double = 2440587.5
    const val MS_PER_DAY: Double = 86_400_000.0
    const val DEG_TO_RAD: Double = PI / 180.0
    const val RAD_TO_DEG: Double = 180.0 / PI
    const val AU_IN_LIGHT_MINUTES: Double = 8.316746397

    // IAU 1958 / J2000 Galactic Coordinate System constants
    const val NGP_RA_J2000_DEG: Double = 192.85948
    const val NGP_DEC_J2000_DEG: Double = 27.12825
    const val GALACTIC_LON_NCP_DEG: Double = 122.93192

    @Immutable
    data class EquatorialCoords(
        val raHours: Double,
        val decDeg: Double,
    )

    @Immutable
    data class HorizontalCoords(
        val azimuthDeg: Double,
        val altitudeDeg: Double,
    )

    @Immutable
    data class Vec3(
        val x: Double,
        val y: Double,
        val z: Double,
    )

    enum class RiseSetStatus {
        NORMAL,
        CIRCUMPOLAR,
        NEVER_RISES,
    }

    @Immutable
    data class RiseTransitSet(
        val status: RiseSetStatus,
        val riseTimeMillis: Long?,
        val transitTimeMillis: Long,
        val setTimeMillis: Long?,
        val transitAltitudeDeg: Double,
    )

    @Immutable
    data class TwilightTimes(
        val sunriseMillis: Long?,
        val sunsetMillis: Long?,
        val civilDawnMillis: Long?,
        val civilDuskMillis: Long?,
        val nauticalDawnMillis: Long?,
        val nauticalDuskMillis: Long?,
        val astronomicalDawnMillis: Long?,
        val astronomicalDuskMillis: Long?,
    )

    /**
     * Precomputed 3x3 matrix transforming a J2000 equatorial unit vector directly
     * into the local Horizontal frame (x = North, y = East, z = Up/Zenith).
     * Built once per frame (or when time/location changes) to avoid per-star trig.
     */
    class SkyTransformMatrix(
        val m00: Double, val m01: Double, val m02: Double,
        val m10: Double, val m11: Double, val m12: Double,
        val m20: Double, val m21: Double, val m22: Double,
    ) {
        /**
         * Transforms a J2000 unit vector (vx, vy, vz) into Horizontal (North, East, Up)
         * and writes azimuthDeg, altitudeDeg into [outAzAlt] without allocating objects.
         */
        fun j2000ToAzAlt(
            vx: Double,
            vy: Double,
            vz: Double,
            applyRefraction: Boolean,
            outAzAlt: DoubleArray,
        ) {
            val n = m00 * vx + m01 * vy + m02 * vz
            val e = m10 * vx + m11 * vy + m12 * vz
            val u = (m20 * vx + m21 * vy + m22 * vz).coerceIn(-1.0, 1.0)
            var az = atan2(e, n) * RAD_TO_DEG
            if (az < 0.0) az += 360.0
            var alt = asin(u) * RAD_TO_DEG
            if (applyRefraction && alt > -2.0) {
                alt += atmosphericRefractionDeg(alt)
            }
            outAzAlt[0] = az
            outAzAlt[1] = alt
        }
    }

    fun normalizeDeg360(deg: Double): Double {
        val r = deg % 360.0
        val normalized = if (r < 0.0) r + 360.0 else r
        return if (normalized >= 360.0) 0.0 else normalized
    }

    fun normalizeDeg180(deg: Double): Double {
        var r = (deg + 180.0) % 360.0
        if (r < 0.0) r += 360.0
        return r - 180.0
    }

    fun normalizeHours24(hours: Double): Double {
        val r = hours % 24.0
        return if (r < 0.0) r + 24.0 else r
    }

    /** Exact Julian Date from UTC epoch milliseconds. */
    fun julianDate(timeMillis: Long): Double = timeMillis / MS_PER_DAY + UNIX_EPOCH_JD

    /** Julian centuries since J2000.0. */
    fun julianCenturies(jd: Double): Double = (jd - J2000_JD) / 36525.0

    /**
     * Greenwich Mean Sidereal Time in degrees [0, 360) using the IAU 1982 expression.
     */
    fun gmstDegrees(jd: Double): Double {
        val d = jd - J2000_JD
        val t = d / 36525.0
        val gmst = 280.46061837 +
            360.98564736629 * d +
            0.000387933 * t * t -
            (t * t * t) / 38710000.0
        return normalizeDeg360(gmst)
    }

    fun gmstHours(jd: Double): Double = gmstDegrees(jd) / 15.0

    /** Local Sidereal Time in degrees [0, 360). East longitude is positive. */
    fun lstDegrees(jd: Double, longitudeDeg: Double): Double =
        normalizeDeg360(gmstDegrees(jd) + longitudeDeg)

    fun lstHours(jd: Double, longitudeDeg: Double): Double =
        lstDegrees(jd, longitudeDeg) / 15.0

    /** Mean obliquity of the ecliptic in degrees (Laskar / IAU). */
    fun meanObliquityDegrees(jd: Double): Double {
        val t = julianCenturies(jd)
        val arcsec = 84381.448 - 46.8150 * t - 0.00059 * t * t + 0.001813 * t * t * t
        return arcsec / 3600.0
    }

    private fun precessionAnglesRad(jd: Double): Triple<Double, Double, Double> {
        val t = julianCenturies(jd)
        val t2 = t * t
        val t3 = t2 * t
        val arcsecToRad = DEG_TO_RAD / 3600.0
        val zeta = (2306.2181 * t + 0.30188 * t2 + 0.017998 * t3) * arcsecToRad
        val z = (2306.2181 * t + 1.09468 * t2 + 0.018203 * t3) * arcsecToRad
        val theta = (2004.3109 * t - 0.42665 * t2 - 0.041833 * t3) * arcsecToRad
        return Triple(zeta, z, theta)
    }

    /** Rigorous J2000.0 -> Mean Equatorial of Date precession (no pole singularity). */
    fun precessJ2000ToDate(raHoursJ2000: Double, decDegJ2000: Double, jd: Double): EquatorialCoords {
        val (zeta, z, theta) = precessionAnglesRad(jd)
        val alpha0 = raHoursJ2000 * 15.0 * DEG_TO_RAD
        val delta0 = decDegJ2000 * DEG_TO_RAD

        val a = cos(delta0) * sin(alpha0 + zeta)
        val b = cos(theta) * cos(delta0) * cos(alpha0 + zeta) - sin(theta) * sin(delta0)
        val c = sin(theta) * cos(delta0) * cos(alpha0 + zeta) + cos(theta) * sin(delta0)

        val raRad = atan2(a, b) + z
        val decRad = asin(c.coerceIn(-1.0, 1.0))
        return EquatorialCoords(
            raHours = normalizeHours24(raRad * RAD_TO_DEG / 15.0),
            decDeg = decRad * RAD_TO_DEG,
        )
    }

    /** Inverse precession: Mean Equatorial of Date -> J2000.0. */
    fun precessDateToJ2000(raHoursDate: Double, decDegDate: Double, jd: Double): EquatorialCoords {
        val (zeta, z, theta) = precessionAnglesRad(jd)
        val alpha = raHoursDate * 15.0 * DEG_TO_RAD
        val delta = decDegDate * DEG_TO_RAD

        val a = cos(delta) * sin(alpha - z)
        val b = cos(-theta) * cos(delta) * cos(alpha - z) - sin(-theta) * sin(delta)
        val c = sin(-theta) * cos(delta) * cos(alpha - z) + cos(-theta) * sin(delta)

        val raRad = atan2(a, b) - zeta
        val decRad = asin(c.coerceIn(-1.0, 1.0))
        return EquatorialCoords(
            raHours = normalizeHours24(raRad * RAD_TO_DEG / 15.0),
            decDeg = decRad * RAD_TO_DEG,
        )
    }

    /** Converts J2000 RA (hours) and Dec (degrees) into a unit 3D vector. */
    fun equatorialToUnitVec(raHours: Double, decDeg: Double): Vec3 {
        val ra = raHours * 15.0 * DEG_TO_RAD
        val dec = decDeg * DEG_TO_RAD
        val cosDec = cos(dec)
        return Vec3(x = cosDec * cos(ra), y = cosDec * sin(ra), z = sin(dec))
    }

    /** Builds the combined 3x3 matrix: `R_eqToHor(lat, lst) * R_precess(J2000 -> jd)`. */
    fun buildJ2000ToHorizontalMatrix(jd: Double, latDeg: Double, lonDeg: Double): SkyTransformMatrix {
        val (zeta, z, theta) = precessionAnglesRad(jd)
        val cZeta = cos(zeta); val sZeta = sin(zeta)
        val cZ = cos(z); val sZ = sin(z)
        val cTh = cos(theta); val sTh = sin(theta)

        val p00 = cZ * cTh * cZeta - sZ * sZeta
        val p01 = -cZ * cTh * sZeta - sZ * cZeta
        val p02 = -cZ * sTh
        val p10 = sZ * cTh * cZeta + cZ * sZeta
        val p11 = -sZ * cTh * sZeta + cZ * cZeta
        val p12 = -sZ * sTh
        val p20 = sTh * cZeta
        val p21 = -sTh * sZeta
        val p22 = cTh

        val lstRad = lstDegrees(jd, lonDeg) * DEG_TO_RAD
        val latRad = latDeg * DEG_TO_RAD
        val cLst = cos(lstRad); val sLst = sin(lstRad)
        val cLat = cos(latRad); val sLat = sin(latRad)

        val h00 = -sLat * cLst; val h01 = -sLat * sLst; val h02 = cLat
        val h10 = -sLst; val h11 = cLst; val h12 = 0.0
        val h20 = cLat * cLst; val h21 = cLat * sLst; val h22 = sLat

        return SkyTransformMatrix(
            m00 = h00 * p00 + h01 * p10 + h02 * p20,
            m01 = h00 * p01 + h01 * p11 + h02 * p21,
            m02 = h00 * p02 + h01 * p12 + h02 * p22,
            m10 = h10 * p00 + h11 * p10 + h12 * p20,
            m11 = h10 * p01 + h11 * p11 + h12 * p21,
            m12 = h10 * p02 + h11 * p12 + h12 * p22,
            m20 = h20 * p00 + h21 * p10 + h22 * p20,
            m21 = h20 * p01 + h21 * p11 + h22 * p21,
            m22 = h20 * p02 + h21 * p12 + h22 * p22,
        )
    }

    /** Converts Equatorial (of date) RA/Dec to local Horizontal Azimuth (0=N, 90=E) and Altitude. */
    fun equatorialToHorizontal(
        raHours: Double,
        decDeg: Double,
        latDeg: Double,
        lstDeg: Double,
        applyRefraction: Boolean = true,
    ): HorizontalCoords {
        val haRad = (lstDeg - raHours * 15.0) * DEG_TO_RAD
        val decRad = decDeg * DEG_TO_RAD
        val latRad = latDeg * DEG_TO_RAD

        val sinAlt = (sin(decRad) * sin(latRad) + cos(decRad) * cos(latRad) * cos(haRad))
            .coerceIn(-1.0, 1.0)
        var altDeg = asin(sinAlt) * RAD_TO_DEG

        val north = -sin(latRad) * cos(decRad) * cos(haRad) + cos(latRad) * sin(decRad)
        val east = -cos(decRad) * sin(haRad)
        val azDeg = normalizeDeg360(atan2(east, north) * RAD_TO_DEG)

        if (applyRefraction && altDeg > -2.0) {
            altDeg += atmosphericRefractionDeg(altDeg)
        }
        return HorizontalCoords(azimuthDeg = azDeg, altitudeDeg = altDeg)
    }

    /** Exact inverse: Horizontal Az/Alt -> Equatorial (of date) RA/Dec. */
    fun horizontalToEquatorial(
        azDeg: Double,
        altDeg: Double,
        latDeg: Double,
        lstDeg: Double,
        removeRefraction: Boolean = true,
    ): EquatorialCoords {
        val trueAlt = if (removeRefraction) apparentToTrueAltitudeDeg(altDeg) else altDeg
        val altRad = trueAlt * DEG_TO_RAD
        val azRad = azDeg * DEG_TO_RAD
        val latRad = latDeg * DEG_TO_RAD

        val sinDec = (sin(altRad) * sin(latRad) + cos(altRad) * cos(latRad) * cos(azRad))
            .coerceIn(-1.0, 1.0)
        val decRad = asin(sinDec)

        val y = -sin(azRad) * cos(altRad)
        val x = sin(altRad) * cos(latRad) - cos(altRad) * sin(latRad) * cos(azRad)
        val haDeg = atan2(y, x) * RAD_TO_DEG
        val raDeg = normalizeDeg360(lstDeg - haDeg)

        return EquatorialCoords(raHours = raDeg / 15.0, decDeg = decRad * RAD_TO_DEG)
    }

    /** Angular separation in degrees between two equatorial coordinates (Haversine formula). */
    fun angularSeparationDeg(
        ra1Hours: Double,
        dec1Deg: Double,
        ra2Hours: Double,
        dec2Deg: Double,
    ): Double {
        val dRa = (ra2Hours - ra1Hours) * 15.0 * DEG_TO_RAD
        val dec1 = dec1Deg * DEG_TO_RAD
        val dec2 = dec2Deg * DEG_TO_RAD
        val dDec = dec2 - dec1
        val sinHalfDec = sin(dDec * 0.5)
        val sinHalfRa = sin(dRa * 0.5)
        val a = sinHalfDec * sinHalfDec + cos(dec1) * cos(dec2) * sinHalfRa * sinHalfRa
        return 2.0 * asin(sqrt(a.coerceIn(0.0, 1.0))) * RAD_TO_DEG
    }

    /** Angular separation in degrees between two horizontal directions (Az/Alt). */
    fun angularSeparationHorizontalDeg(
        az1Deg: Double,
        alt1Deg: Double,
        az2Deg: Double,
        alt2Deg: Double,
    ): Double {
        val dAz = (az2Deg - az1Deg) * DEG_TO_RAD
        val alt1 = alt1Deg * DEG_TO_RAD
        val alt2 = alt2Deg * DEG_TO_RAD
        val dAlt = alt2 - alt1
        val sinHalfAlt = sin(dAlt * 0.5)
        val sinHalfAz = sin(dAz * 0.5)
        val a = sinHalfAlt * sinHalfAlt + cos(alt1) * cos(alt2) * sinHalfAz * sinHalfAz
        return 2.0 * asin(sqrt(a.coerceIn(0.0, 1.0))) * RAD_TO_DEG
    }

    fun atmosphericRefractionDeg(trueAltDeg: Double): Double =
        SkyMathHelpers.atmosphericRefractionDeg(trueAltDeg)

    fun apparentToTrueAltitudeDeg(apparentAltDeg: Double): Double =
        SkyMathHelpers.apparentToTrueAltitudeDeg(apparentAltDeg)

    fun applyLunarParallaxDeg(geocentricAltDeg: Double, distanceKm: Double): Double =
        SkyMathHelpers.applyLunarParallaxDeg(geocentricAltDeg, distanceKm)

    fun galacticToEquatorialJ2000(lDeg: Double, bDeg: Double): EquatorialCoords =
        SkyMathHelpers.galacticToEquatorialJ2000(lDeg, bDeg)

    fun buildGalacticParallelVectors(bDeg: Double, steps: Int = 72): List<Vec3> =
        SkyMathHelpers.buildGalacticParallelVectors(bDeg, steps)

    fun buildEclipticVectors(steps: Int = 72): List<Vec3> =
        SkyMathHelpers.buildEclipticVectors(steps)

    fun computeRiseTransitSet(
        raHours: Double,
        decDeg: Double,
        latDeg: Double,
        lonDeg: Double,
        referenceMillis: Long,
        horizonAltDeg: Double = -0.5667,
    ): RiseTransitSet = SkyMathHelpers.computeRiseTransitSet(
        raHours, decDeg, latDeg, lonDeg, referenceMillis, horizonAltDeg,
    )

    fun computeTwilightTimes(dateMillis: Long, latDeg: Double, lonDeg: Double): TwilightTimes =
        SkyMathHelpers.computeTwilightTimes(dateMillis, latDeg, lonDeg)

    fun bvToArgb(bv: Double): Int = SkyMathHelpers.bvToArgb(bv)

    fun formatRa(raHours: Double): String = SkyMathHelpers.formatRa(raHours)

    fun formatDec(decDeg: Double): String = SkyMathHelpers.formatDec(decDeg)

    fun sunEclipticLongitudeDeg(jd: Double): Double = SkyMathHelpers.sunEclipticLongitudeDeg(jd)

    fun moonEclipticCoords(jd: Double): Triple<Double, Double, Double> = SkyMathHelpers.moonEclipticCoords(jd)

    fun floorDivMod(value: Double, period: Double): Double = value - period * floor(value / period)
}
