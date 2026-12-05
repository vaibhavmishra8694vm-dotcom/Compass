package com.example.utils

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan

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

    data class EquatorialCoords(
        val raHours: Double,
        val decDeg: Double
    )

    data class HorizontalCoords(
        val azimuthDeg: Double,
        val altitudeDeg: Double
    )

    data class Vec3(
        val x: Double,
        val y: Double,
        val z: Double
    )

    enum class RiseSetStatus {
        NORMAL,
        CIRCUMPOLAR,
        NEVER_RISES
    }

    data class RiseTransitSet(
        val status: RiseSetStatus,
        val riseTimeMillis: Long?,
        val transitTimeMillis: Long,
        val setTimeMillis: Long?,
        val transitAltitudeDeg: Double
    )

    data class TwilightTimes(
        val sunriseMillis: Long?,
        val sunsetMillis: Long?,
        val civilDawnMillis: Long?,
        val civilDuskMillis: Long?,
        val nauticalDawnMillis: Long?,
        val nauticalDuskMillis: Long?,
        val astronomicalDawnMillis: Long?,
        val astronomicalDuskMillis: Long?
    )

    /**
     * Precomputed 3x3 matrix transforming a J2000 equatorial unit vector directly
     * into the local Horizontal frame (x = North, y = East, z = Up/Zenith).
     * Built once per frame (or when time/location changes) to avoid per-star trig.
     */
    class SkyTransformMatrix(
        val m00: Double, val m01: Double, val m02: Double,
        val m10: Double, val m11: Double, val m12: Double,
        val m20: Double, val m21: Double, val m22: Double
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
            outAzAlt: DoubleArray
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
        return if (r < 0.0) r + 360.0 else r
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
     * At J2000.0 (JD 2451545.0), evaluates to 280.46061837 deg (18.69737456 h).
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

    /**
     * Computes Lieske (1979) / IAU 1976 precession angles (zeta, z, theta) in radians
     * from J2000.0 to [jd].
     */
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

    /**
     * Rigorous J2000.0 -> Mean Equatorial of Date precession (no pole singularity).
     * Moves Polaris ~50 arcsec/year along the ecliptic precession circle.
     */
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
            decDeg = decRad * RAD_TO_DEG
        )
    }

    /** Inverse precession: Mean Equatorial of Date -> J2000.0. */
    fun precessDateToJ2000(raHoursDate: Double, decDegDate: Double, jd: Double): EquatorialCoords {
        val (zeta, z, theta) = precessionAnglesRad(jd)
        // Inverse uses (-z, -zeta, -theta)
        val alpha = raHoursDate * 15.0 * DEG_TO_RAD
        val delta = decDegDate * DEG_TO_RAD

        val a = cos(delta) * sin(alpha - z)
        val b = cos(-theta) * cos(delta) * cos(alpha - z) - sin(-theta) * sin(delta)
        val c = sin(-theta) * cos(delta) * cos(alpha - z) + cos(-theta) * sin(delta)

        val raRad = atan2(a, b) - zeta
        val decRad = asin(c.coerceIn(-1.0, 1.0))
        return EquatorialCoords(
            raHours = normalizeHours24(raRad * RAD_TO_DEG / 15.0),
            decDeg = decRad * RAD_TO_DEG
        )
    }

    /**
     * Converts J2000 RA (hours) and Dec (degrees) into a unit 3D vector.
     */
    fun equatorialToUnitVec(raHours: Double, decDeg: Double): Vec3 {
        val ra = raHours * 15.0 * DEG_TO_RAD
        val dec = decDeg * DEG_TO_RAD
        val cosDec = cos(dec)
        return Vec3(
            x = cosDec * cos(ra),
            y = cosDec * sin(ra),
            z = sin(dec)
        )
    }

    /**
     * Builds the combined 3x3 matrix: R_eqToHor(lat, lst) * R_precess(J2000 -> jd).
     */
    fun buildJ2000ToHorizontalMatrix(jd: Double, latDeg: Double, lonDeg: Double): SkyTransformMatrix {
        val (zeta, z, theta) = precessionAnglesRad(jd)
        val cZeta = cos(zeta); val sZeta = sin(zeta)
        val cZ = cos(z); val sZ = sin(z)
        val cTh = cos(theta); val sTh = sin(theta)

        // Precession matrix P = Rz(-z) * Ry(theta) * Rz(-zeta)
        val p00 = cZ * cTh * cZeta - sZ * sZeta
        val p01 = -cZ * cTh * sZeta - sZ * cZeta
        val p02 = -cZ * sTh

        val p10 = sZ * cTh * cZeta + cZ * sZeta
        val p11 = -sZ * cTh * sZeta + cZ * cZeta
        val p12 = -sZ * sTh

        val p20 = sTh * cZeta
        val p21 = -sTh * sZeta
        val p22 = cTh

        // Equatorial-of-date unit vector (cos d cos a, cos d sin a, sin d)
        // -> Horizontal (North, East, Up):
        //   H = LST - a
        //   North = -sin(lat)*cos(d)*cos(H) + cos(lat)*sin(d)
        //   East  = -cos(d)*sin(H)
        //   Up    =  cos(lat)*cos(d)*cos(H) + sin(lat)*sin(d)
        // Expand cos(H) = cos(lst)*cos(a) + sin(lst)*sin(a)
        //        sin(H) = sin(lst)*cos(a) - cos(lst)*sin(a)
        val lstRad = lstDegrees(jd, lonDeg) * DEG_TO_RAD
        val latRad = latDeg * DEG_TO_RAD
        val cLst = cos(lstRad); val sLst = sin(lstRad)
        val cLat = cos(latRad); val sLat = sin(latRad)

        val h00 = -sLat * cLst; val h01 = -sLat * sLst; val h02 = cLat
        val h10 = -sLst;        val h11 = cLst;         val h12 = 0.0
        val h20 = cLat * cLst;  val h21 = cLat * sLst;  val h22 = sLat

        // M = H * P
        return SkyTransformMatrix(
            m00 = h00 * p00 + h01 * p10 + h02 * p20,
            m01 = h00 * p01 + h01 * p11 + h02 * p21,
            m02 = h00 * p02 + h01 * p12 + h02 * p22,
            m10 = h10 * p00 + h11 * p10 + h12 * p20,
            m11 = h10 * p01 + h11 * p11 + h12 * p21,
            m12 = h10 * p02 + h11 * p12 + h12 * p22,
            m20 = h20 * p00 + h21 * p10 + h22 * p20,
            m21 = h20 * p01 + h21 * p11 + h22 * p21,
            m22 = h20 * p02 + h21 * p12 + h22 * p22
        )
    }

    /**
     * Atmospheric refraction in degrees to add to true altitude (Saemundsson 1986).
     * Smoothly fades to 0 below -1 deg so below-horizon objects remain continuous.
     */
    fun atmosphericRefractionDeg(trueAltDeg: Double): Double {
        if (trueAltDeg <= -2.0) return 0.0
        val clamped = trueAltDeg.coerceIn(-1.0, 89.9)
        val argDeg = clamped + 10.3 / (clamped + 5.11)
        val refArcMin = 1.02 / tan(argDeg * DEG_TO_RAD)
        val refDeg = max(0.0, refArcMin / 60.0)
        return if (trueAltDeg < -1.0) {
            refDeg * (trueAltDeg + 2.0) // linear fade between -1 and -2 deg
        } else {
            refDeg
        }
    }

    /** Inverse atmospheric refraction: converts apparent altitude back to true geometric altitude. */
    fun apparentToTrueAltitudeDeg(apparentAltDeg: Double): Double {
        if (apparentAltDeg <= -2.0) return apparentAltDeg
        var h = apparentAltDeg
        repeat(3) {
            val f = h + atmosphericRefractionDeg(h) - apparentAltDeg
            h -= f
        }
        return h
    }

    /**
     * Applies topocentric lunar diurnal parallax correction to geocentric altitude (degrees).
     * Near the horizon this shifts the Moon's apparent altitude downward by ~0.95 deg.
     */
    fun applyLunarParallaxDeg(geocentricAltDeg: Double, distanceKm: Double): Double {
        if (distanceKm <= 6371.0) return geocentricAltDeg
        val altRad = geocentricAltDeg * DEG_TO_RAD
        val parallaxRad = asin(((6371.0 / distanceKm) * cos(altRad)).coerceIn(-1.0, 1.0))
        return geocentricAltDeg - parallaxRad * RAD_TO_DEG
    }

    /**
     * Converts Equatorial (of date) RA/Dec to local Horizontal Azimuth (0=N, 90=E) and Altitude.
     */
    fun equatorialToHorizontal(
        raHours: Double,
        decDeg: Double,
        latDeg: Double,
        lstDeg: Double,
        applyRefraction: Boolean = true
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

    /**
     * Exact inverse: Horizontal Az/Alt -> Equatorial (of date) RA/Dec.
     */
    fun horizontalToEquatorial(
        azDeg: Double,
        altDeg: Double,
        latDeg: Double,
        lstDeg: Double,
        removeRefraction: Boolean = true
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

        return EquatorialCoords(
            raHours = raDeg / 15.0,
            decDeg = decRad * RAD_TO_DEG
        )
    }

    /**
     * Angular separation in degrees between two equatorial coordinates (Haversine formula).
     */
    fun angularSeparationDeg(
        ra1Hours: Double,
        dec1Deg: Double,
        ra2Hours: Double,
        dec2Deg: Double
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

    /**
     * Angular separation in degrees between two horizontal directions (Az/Alt).
     */
    fun angularSeparationHorizontalDeg(
        az1Deg: Double,
        alt1Deg: Double,
        az2Deg: Double,
        alt2Deg: Double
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

    /**
     * Converts Galactic coordinates (l, b in degrees) to J2000 Equatorial coordinates
     * using IAU 1958 / J2000 pole (RA 192.85948 deg, Dec 27.12825 deg, l_NCP 122.93192 deg).
     */
    fun galacticToEquatorialJ2000(lDeg: Double, bDeg: Double): EquatorialCoords {
        val l = lDeg * DEG_TO_RAD
        val b = bDeg * DEG_TO_RAD
        val decNgp = NGP_DEC_J2000_DEG * DEG_TO_RAD
        val raNgp = NGP_RA_J2000_DEG * DEG_TO_RAD
        val lNcp = GALACTIC_LON_NCP_DEG * DEG_TO_RAD

        val sinDec = (sin(b) * sin(decNgp) + cos(b) * cos(decNgp) * cos(lNcp - l))
            .coerceIn(-1.0, 1.0)
        val decRad = asin(sinDec)
        val y = cos(b) * sin(lNcp - l)
        val x = sin(b) * cos(decNgp) - cos(b) * sin(decNgp) * cos(lNcp - l)
        val raDeg = normalizeDeg360((atan2(y, x) + raNgp) * RAD_TO_DEG)
        return EquatorialCoords(raHours = raDeg / 15.0, decDeg = decRad * RAD_TO_DEG)
    }

    /**
     * Generates a closed ring of J2000 unit vectors along galactic latitude [bDeg]
     * (used to render the Milky Way band mathematically without bitmap assets).
     */
    fun buildGalacticParallelVectors(bDeg: Double, steps: Int = 72): List<Vec3> {
        return List(steps) { idx ->
            val l = idx * (360.0 / steps)
            val eq = galacticToEquatorialJ2000(l, bDeg)
            equatorialToUnitVec(eq.raHours, eq.decDeg)
        }
    }

    /**
     * Generates a closed ring of J2000 unit vectors along the ecliptic (beta = 0).
     */
    fun buildEclipticVectors(steps: Int = 72): List<Vec3> {
        val eps = 23.4392911 * DEG_TO_RAD
        val cosEps = cos(eps)
        val sinEps = sin(eps)
        return List(steps) { idx ->
            val lambda = idx * (360.0 / steps) * DEG_TO_RAD
            val x = cos(lambda)
            val y = sin(lambda) * cosEps
            val z = sin(lambda) * sinEps
            Vec3(x, y, z)
        }
    }

    /**
     * Computes local rise, transit (upper culmination), and set times near [referenceMillis]
     * for an object at equatorial of-date ([raHours], [decDeg]).
     * Handles circumpolar and never-rising objects accurately (e.g., lat = +/-80 deg).
     *
     * Default [horizonAltDeg] = -0.5667 deg accounts for standard 34' refraction at the horizon.
     */
    fun computeRiseTransitSet(
        raHours: Double,
        decDeg: Double,
        latDeg: Double,
        lonDeg: Double,
        referenceMillis: Long,
        horizonAltDeg: Double = -0.5667
    ): RiseTransitSet {
        val jdRef = julianDate(referenceMillis)
        val lstRefDeg = lstDegrees(jdRef, lonDeg)
        val raDeg = normalizeDeg360(raHours * 15.0)

        // Signed hour angle from transit (-180..+180 deg). Sidereal day = 86164.0905 s.
        val haNowDeg = normalizeDeg180(lstRefDeg - raDeg)
        val siderealDayMs = 86_164_090.5
        val transitMillis = referenceMillis - (haNowDeg / 360.0 * siderealDayMs).toLong()

        val transitAlt = 90.0 - abs(latDeg - decDeg)
        val latRad = latDeg * DEG_TO_RAD
        val decRad = decDeg * DEG_TO_RAD
        val h0Rad = horizonAltDeg * DEG_TO_RAD

        val denom = cos(latRad) * cos(decRad)
        val cosH0 = if (abs(denom) < 1e-12) {
            if (sin(latRad) * sin(decRad) >= sin(h0Rad)) -2.0 else 2.0
        } else {
            (sin(h0Rad) - sin(latRad) * sin(decRad)) / denom
        }

        return when {
            cosH0 <= -1.0 -> RiseTransitSet(
                status = RiseSetStatus.CIRCUMPOLAR,
                riseTimeMillis = null,
                transitTimeMillis = transitMillis,
                setTimeMillis = null,
                transitAltitudeDeg = transitAlt
            )
            cosH0 >= 1.0 -> RiseTransitSet(
                status = RiseSetStatus.NEVER_RISES,
                riseTimeMillis = null,
                transitTimeMillis = transitMillis,
                setTimeMillis = null,
                transitAltitudeDeg = transitAlt
            )
            else -> {
                val halfArcDeg = acos(cosH0.coerceIn(-1.0, 1.0)) * RAD_TO_DEG
                val halfArcMs = (halfArcDeg / 360.0 * siderealDayMs).toLong()
                RiseTransitSet(
                    status = RiseSetStatus.NORMAL,
                    riseTimeMillis = transitMillis - halfArcMs,
                    transitTimeMillis = transitMillis,
                    setTimeMillis = transitMillis + halfArcMs,
                    transitAltitudeDeg = transitAlt
                )
            }
        }
    }

    /**
     * Computes sunrise, sunset, civil (-6 deg), nautical (-12 deg), and astronomical (-18 deg)
     * twilight times for the calendar day of [dateMillis], reusing [SunMoonUtils].
     */
    fun computeTwilightTimes(dateMillis: Long, latDeg: Double, lonDeg: Double): TwilightTimes {
        val sun = SunMoonUtils.sunTimes(lat = latDeg, lon = lonDeg, dateMillis = dateMillis)
        val (civilDawn, civilDusk) = SunMoonUtils.timeForSolarAltitude(latDeg, lonDeg, dateMillis, -6.0)
        val (nauticalDawn, nauticalDusk) = SunMoonUtils.timeForSolarAltitude(latDeg, lonDeg, dateMillis, -12.0)
        val (astroDawn, astroDusk) = SunMoonUtils.timeForSolarAltitude(latDeg, lonDeg, dateMillis, -18.0)
        return TwilightTimes(
            sunriseMillis = sun.sunriseMillis,
            sunsetMillis = sun.sunsetMillis,
            civilDawnMillis = civilDawn,
            civilDuskMillis = civilDusk,
            nauticalDawnMillis = nauticalDawn,
            nauticalDuskMillis = nauticalDusk,
            astronomicalDawnMillis = astroDawn,
            astronomicalDuskMillis = astroDusk
        )
    }

    /**
     * Converts a star's B-V color index into a realistic ARGB int (0xAARRGGBB)
     * approximating Planckian blackbody color (O/B blue-white -> M orange-red).
     */
    fun bvToArgb(bv: Double): Int {
        val t = bv.coerceIn(-0.4, 2.0)
        val r: Double
        val g: Double
        val b: Double
        when {
            t < 0.0 -> {
                val f = (t + 0.4) / 0.4
                r = 0.62 + 0.35 * f
                g = 0.76 + 0.22 * f
                b = 1.0
            }
            t < 0.4 -> {
                val f = t / 0.4
                r = 0.97 + 0.03 * f
                g = 0.98 - 0.02 * f
                b = 1.0 - 0.06 * f
            }
            t < 0.8 -> {
                val f = (t - 0.4) / 0.4
                r = 1.0
                g = 0.96 - 0.08 * f
                b = 0.94 - 0.22 * f
            }
            t < 1.4 -> {
                val f = (t - 0.8) / 0.6
                r = 1.0
                g = 0.88 - 0.18 * f
                b = 0.72 - 0.32 * f
            }
            else -> {
                val f = (t - 1.4) / 0.6
                r = 1.0
                g = 0.70 - 0.20 * f
                b = 0.40 - 0.18 * f
            }
        }
        val ri = (r * 255.0).roundToInt().coerceIn(0, 255)
        val gi = (g * 255.0).roundToInt().coerceIn(0, 255)
        val bi = (b * 255.0).roundToInt().coerceIn(0, 255)
        return (0xFF shl 24) or (ri shl 16) or (gi shl 8) or bi
    }

    /** Formats RA in hours as "05h 55m 10s". */
    fun formatRa(raHours: Double): String {
        val norm = normalizeHours24(raHours)
        val totalSec = (norm * 3600.0).roundToInt() % 86400
        val h = totalSec / 3600
        val m = (totalSec % 3600) / 60
        val s = totalSec % 60
        return "%02dh %02dm %02ds".format(h, m, s)
    }

    /** Formats Dec in degrees as "+07° 24′ 25″" or "−16° 42′ 58″". */
    fun formatDec(decDeg: Double): String {
        val sign = if (decDeg < 0.0) "−" else "+"
        val totalSec = (abs(decDeg) * 3600.0).roundToInt()
        val d = totalSec / 3600
        val m = (totalSec % 3600) / 60
        val s = totalSec % 60
        return "$sign%02d° %02d′ %02d″".format(d, m, s)
    }

    /** Computes ecliptic longitude (deg) of the Sun for equinox/solstice detection. */
    fun sunEclipticLongitudeDeg(jd: Double): Double {
        val d = jd - J2000_JD
        val m = normalizeDeg360(357.5291 + 0.98560028 * d)
        val mRad = m * DEG_TO_RAD
        val c = 1.9148 * sin(mRad) + 0.0200 * sin(2.0 * mRad) + 0.0003 * sin(3.0 * mRad)
        return normalizeDeg360(m + c + 180.0 + 102.9372)
    }

    /** Approximate lunar ecliptic longitude & latitude (deg) matching [SunMoonUtils]. */
    fun moonEclipticCoords(jd: Double): Triple<Double, Double, Double> {
        val d = jd - J2000_JD
        val l = (218.316 + 13.176396 * d) * DEG_TO_RAD
        val m = (134.963 + 13.064993 * d) * DEG_TO_RAD
        val f = (93.272 + 13.229350 * d) * DEG_TO_RAD

        val lonRad = l + 6.289 * DEG_TO_RAD * sin(m)
        val latRad = 5.128 * DEG_TO_RAD * sin(f)
        val distKm = 385001.0 - 20905.0 * cos(m)
        return Triple(normalizeDeg360(lonRad * RAD_TO_DEG), latRad * RAD_TO_DEG, distKm)
    }

    fun floorDivMod(value: Double, period: Double): Double = value - period * floor(value / period)
}
