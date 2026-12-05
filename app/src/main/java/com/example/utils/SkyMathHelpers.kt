package com.example.utils

import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.tan

/**
 * Internal astronomical helper routines extracted from [SkyAstronomyMath]:
 * refraction, galactic/ecliptic vectors, rise/transit/set, twilight, B-V color, and formatting.
 */
internal object SkyMathHelpers {

    fun atmosphericRefractionDeg(trueAltDeg: Double): Double {
        if (trueAltDeg <= -2.0) return 0.0
        val clamped = trueAltDeg.coerceIn(-1.0, 89.9)
        val argDeg = clamped + 10.3 / (clamped + 5.11)
        val refArcMin = 1.02 / tan(argDeg * SkyAstronomyMath.DEG_TO_RAD)
        val refDeg = max(0.0, refArcMin / 60.0)
        return if (trueAltDeg < -1.0) refDeg * (trueAltDeg + 2.0) else refDeg
    }

    fun apparentToTrueAltitudeDeg(apparentAltDeg: Double): Double {
        if (apparentAltDeg <= -2.0) return apparentAltDeg
        var h = apparentAltDeg
        repeat(3) {
            val f = h + atmosphericRefractionDeg(h) - apparentAltDeg
            h -= f
        }
        return h
    }

    fun applyLunarParallaxDeg(geocentricAltDeg: Double, distanceKm: Double): Double {
        if (distanceKm <= EARTH_RADIUS_KM) return geocentricAltDeg
        val altRad = geocentricAltDeg * SkyAstronomyMath.DEG_TO_RAD
        val parallaxRad = asin(((EARTH_RADIUS_KM / distanceKm) * cos(altRad)).coerceIn(-1.0, 1.0))
        return geocentricAltDeg - parallaxRad * SkyAstronomyMath.RAD_TO_DEG
    }

    fun galacticToEquatorialJ2000(lDeg: Double, bDeg: Double): SkyAstronomyMath.EquatorialCoords {
        val l = lDeg * SkyAstronomyMath.DEG_TO_RAD
        val b = bDeg * SkyAstronomyMath.DEG_TO_RAD
        val decNgp = SkyAstronomyMath.NGP_DEC_J2000_DEG * SkyAstronomyMath.DEG_TO_RAD
        val raNgp = SkyAstronomyMath.NGP_RA_J2000_DEG * SkyAstronomyMath.DEG_TO_RAD
        val lNcp = SkyAstronomyMath.GALACTIC_LON_NCP_DEG * SkyAstronomyMath.DEG_TO_RAD

        val sinDec = (sin(b) * sin(decNgp) + cos(b) * cos(decNgp) * cos(lNcp - l))
            .coerceIn(-1.0, 1.0)
        val decRad = asin(sinDec)
        val y = cos(b) * sin(lNcp - l)
        val x = sin(b) * cos(decNgp) - cos(b) * sin(decNgp) * cos(lNcp - l)
        val raDeg = SkyAstronomyMath.normalizeDeg360((atan2(y, x) + raNgp) * SkyAstronomyMath.RAD_TO_DEG)
        return SkyAstronomyMath.EquatorialCoords(raHours = raDeg / 15.0, decDeg = decRad * SkyAstronomyMath.RAD_TO_DEG)
    }

    fun buildGalacticParallelVectors(bDeg: Double, steps: Int): List<SkyAstronomyMath.Vec3> =
        List(steps) { idx ->
            val l = idx * (360.0 / steps)
            val eq = galacticToEquatorialJ2000(l, bDeg)
            SkyAstronomyMath.equatorialToUnitVec(eq.raHours, eq.decDeg)
        }

    fun buildEclipticVectors(steps: Int): List<SkyAstronomyMath.Vec3> {
        val eps = ECLIPTIC_OBLIQUITY_J2000_DEG * SkyAstronomyMath.DEG_TO_RAD
        val cosEps = cos(eps)
        val sinEps = sin(eps)
        return List(steps) { idx ->
            val lambda = idx * (360.0 / steps) * SkyAstronomyMath.DEG_TO_RAD
            SkyAstronomyMath.Vec3(cos(lambda), sin(lambda) * cosEps, sin(lambda) * sinEps)
        }
    }

    fun computeRiseTransitSet(
        raHours: Double,
        decDeg: Double,
        latDeg: Double,
        lonDeg: Double,
        referenceMillis: Long,
        horizonAltDeg: Double,
    ): SkyAstronomyMath.RiseTransitSet {
        val jdRef = SkyAstronomyMath.julianDate(referenceMillis)
        val lstRefDeg = SkyAstronomyMath.lstDegrees(jdRef, lonDeg)
        val raDeg = SkyAstronomyMath.normalizeDeg360(raHours * 15.0)

        val haNowDeg = SkyAstronomyMath.normalizeDeg180(lstRefDeg - raDeg)
        val transitMillis = referenceMillis - (haNowDeg / 360.0 * SIDEREAL_DAY_MS).toLong()

        val transitAlt = 90.0 - abs(latDeg - decDeg)
        val latRad = latDeg * SkyAstronomyMath.DEG_TO_RAD
        val decRad = decDeg * SkyAstronomyMath.DEG_TO_RAD
        val h0Rad = horizonAltDeg * SkyAstronomyMath.DEG_TO_RAD

        val denom = cos(latRad) * cos(decRad)
        val cosH0 = if (abs(denom) < 1e-12) {
            if (sin(latRad) * sin(decRad) >= sin(h0Rad)) -2.0 else 2.0
        } else {
            (sin(h0Rad) - sin(latRad) * sin(decRad)) / denom
        }

        return when {
            cosH0 <= -1.0 -> SkyAstronomyMath.RiseTransitSet(
                status = SkyAstronomyMath.RiseSetStatus.CIRCUMPOLAR,
                riseTimeMillis = null,
                transitTimeMillis = transitMillis,
                setTimeMillis = null,
                transitAltitudeDeg = transitAlt,
            )
            cosH0 >= 1.0 -> SkyAstronomyMath.RiseTransitSet(
                status = SkyAstronomyMath.RiseSetStatus.NEVER_RISES,
                riseTimeMillis = null,
                transitTimeMillis = transitMillis,
                setTimeMillis = null,
                transitAltitudeDeg = transitAlt,
            )
            else -> {
                val halfArcDeg = acos(cosH0.coerceIn(-1.0, 1.0)) * SkyAstronomyMath.RAD_TO_DEG
                val halfArcMs = (halfArcDeg / 360.0 * SIDEREAL_DAY_MS).toLong()
                SkyAstronomyMath.RiseTransitSet(
                    status = SkyAstronomyMath.RiseSetStatus.NORMAL,
                    riseTimeMillis = transitMillis - halfArcMs,
                    transitTimeMillis = transitMillis,
                    setTimeMillis = transitMillis + halfArcMs,
                    transitAltitudeDeg = transitAlt,
                )
            }
        }
    }

    fun computeTwilightTimes(dateMillis: Long, latDeg: Double, lonDeg: Double): SkyAstronomyMath.TwilightTimes {
        val sun = SunMoonUtils.sunTimes(lat = latDeg, lon = lonDeg, dateMillis = dateMillis)
        val (civilDawn, civilDusk) = SunMoonUtils.timeForSolarAltitude(latDeg, lonDeg, dateMillis, -6.0)
        val (nauticalDawn, nauticalDusk) = SunMoonUtils.timeForSolarAltitude(latDeg, lonDeg, dateMillis, -12.0)
        val (astroDawn, astroDusk) = SunMoonUtils.timeForSolarAltitude(latDeg, lonDeg, dateMillis, -18.0)
        return SkyAstronomyMath.TwilightTimes(
            sunriseMillis = sun.sunriseMillis,
            sunsetMillis = sun.sunsetMillis,
            civilDawnMillis = civilDawn,
            civilDuskMillis = civilDusk,
            nauticalDawnMillis = nauticalDawn,
            nauticalDuskMillis = nauticalDusk,
            astronomicalDawnMillis = astroDawn,
            astronomicalDuskMillis = astroDusk,
        )
    }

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

    fun formatRa(raHours: Double): String {
        val norm = SkyAstronomyMath.normalizeHours24(raHours)
        val totalSec = (norm * 3600.0).roundToInt() % 86400
        val h = totalSec / 3600
        val m = (totalSec % 3600) / 60
        val s = totalSec % 60
        return "%02dh %02dm %02ds".format(h, m, s)
    }

    fun formatDec(decDeg: Double): String {
        val sign = if (decDeg < 0.0) "−" else "+"
        val totalSec = (abs(decDeg) * 3600.0).roundToInt()
        val d = totalSec / 3600
        val m = (totalSec % 3600) / 60
        val s = totalSec % 60
        return "$sign%02d° %02d′ %02d″".format(d, m, s)
    }

    fun sunEclipticLongitudeDeg(jd: Double): Double {
        val d = jd - SkyAstronomyMath.J2000_JD
        val m = SkyAstronomyMath.normalizeDeg360(357.5291 + 0.98560028 * d)
        val mRad = m * SkyAstronomyMath.DEG_TO_RAD
        val c = 1.9148 * sin(mRad) + 0.0200 * sin(2.0 * mRad) + 0.0003 * sin(3.0 * mRad)
        return SkyAstronomyMath.normalizeDeg360(m + c + 180.0 + 102.9372)
    }

    fun moonEclipticCoords(jd: Double): Triple<Double, Double, Double> {
        val d = jd - SkyAstronomyMath.J2000_JD
        val l = (218.316 + 13.176396 * d) * SkyAstronomyMath.DEG_TO_RAD
        val m = (134.963 + 13.064993 * d) * SkyAstronomyMath.DEG_TO_RAD
        val f = (93.272 + 13.229350 * d) * SkyAstronomyMath.DEG_TO_RAD

        val lonRad = l + 6.289 * SkyAstronomyMath.DEG_TO_RAD * sin(m)
        val latRad = 5.128 * SkyAstronomyMath.DEG_TO_RAD * sin(f)
        val distKm = 385001.0 - 20905.0 * cos(m)
        return Triple(
            SkyAstronomyMath.normalizeDeg360(lonRad * SkyAstronomyMath.RAD_TO_DEG),
            latRad * SkyAstronomyMath.RAD_TO_DEG,
            distKm,
        )
    }

    private const val EARTH_RADIUS_KM = 6371.0
    private const val SIDEREAL_DAY_MS = 86_164_090.5
    private const val ECLIPTIC_OBLIQUITY_J2000_DEG = 23.4392911
}
