package com.compass.app.utils

import androidx.compose.runtime.Immutable
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan

@Immutable
data class GeodesicResult(
    val distanceMeters: Double,
    val initialBearingDeg: Double,
    val finalBearingDeg: Double,
)

/**
 * Pure, offline WGS-84 ellipsoidal geodesy helpers (Vincenty inverse & direct) for waypoint
 * bearings, distances, Qibla, Trip, Backtrack, Dishashool, and Alignment Planner.
 * Zero Android dependencies and zero network usage.
 *
 * Math accuracy on WGS-84 is better than 0.001% (sub-millimeter to sub-meter worldwide),
 * with a deterministic antipodal fallback so nearly-antipodal queries never diverge or yield NaN.
 */
object GeoUtils {

    /** WGS-84 semi-major axis (equatorial radius) in meters. */
    const val WGS84_A_METERS = 6_378_137.0

    /** WGS-84 flattening. */
    const val WGS84_F = 1.0 / 298.257223563

    /** WGS-84 semi-minor axis (polar radius) in meters. */
    const val WGS84_B_METERS = WGS84_A_METERS * (1.0 - WGS84_F)

    /** IUGG / WGS-84 mean Earth radius in meters (used for fast tiny-distance GPS filter checks). */
    const val WGS84_MEAN_RADIUS_METERS = 6_371_008.7714

    private const val MAX_VINCENTY_ITERATIONS = 200
    private const val VINCENTY_CONVERGENCE_RAD = 1e-12

    /**
     * Solves the WGS-84 ellipsoidal geodesic inverse problem (Vincenty 1975) between
     * ([lat1], [lon1]) and ([lat2], [lon2]), returning geodesic distance in meters, initial
     * forward azimuth in `[0, 360)`, and final forward azimuth in `[0, 360)`.
     */
    fun vincentyInverse(
        lat1: Double,
        lon1: Double,
        lat2: Double,
        lon2: Double,
    ): GeodesicResult {
        if (!lat1.isFinite() || !lon1.isFinite() || !lat2.isFinite() || !lon2.isFinite()) {
            return GeodesicResult(0.0, 0.0, 0.0)
        }
        val clampedLat1 = lat1.coerceIn(-90.0, 90.0)
        val clampedLat2 = lat2.coerceIn(-90.0, 90.0)

        var deltaLonDeg = (lon2 - lon1) % 360.0
        if (deltaLonDeg > 180.0) deltaLonDeg -= 360.0
        if (deltaLonDeg < -180.0) deltaLonDeg += 360.0

        // Coincident points
        if (abs(clampedLat1 - clampedLat2) < 1e-12 &&
            (abs(deltaLonDeg) < 1e-12 || abs(clampedLat1) >= 90.0 - 1e-12)
        ) {
            return GeodesicResult(0.0, 0.0, 0.0)
        }

        val phi1 = Math.toRadians(clampedLat1)
        val phi2 = Math.toRadians(clampedLat2)
        val lRad = Math.toRadians(deltaLonDeg)

        val u1 = atan((1.0 - WGS84_F) * tan(phi1))
        val u2 = atan((1.0 - WGS84_F) * tan(phi2))
        val sinU1 = sin(u1)
        val cosU1 = cos(u1)
        val sinU2 = sin(u2)
        val cosU2 = cos(u2)

        var lambda = lRad
        var sinSigma = 0.0
        var cosSigma = 0.0
        var sigma = 0.0
        var sinAlpha = 0.0
        var cos2Alpha = 0.0
        var cos2SigmaM = 0.0
        var converged = false

        for (iter in 0 until MAX_VINCENTY_ITERATIONS) {
            val sinLambda = sin(lambda)
            val cosLambda = cos(lambda)
            val t1 = cosU2 * sinLambda
            val t2 = cosU1 * sinU2 - sinU1 * cosU2 * cosLambda
            sinSigma = sqrt(t1 * t1 + t2 * t2)
            if (sinSigma == 0.0) {
                return GeodesicResult(0.0, 0.0, 0.0)
            }
            cosSigma = sinU1 * sinU2 + cosU1 * cosU2 * cosLambda
            sigma = atan2(sinSigma, cosSigma)
            sinAlpha = (cosU1 * cosU2 * sinLambda) / sinSigma
            cos2Alpha = (1.0 - sinAlpha * sinAlpha).coerceAtLeast(0.0)
            cos2SigmaM = if (cos2Alpha > 1e-15) {
                cosSigma - (2.0 * sinU1 * sinU2) / cos2Alpha
            } else {
                0.0 // Equatorial line
            }
            val c = (WGS84_F / 16.0) * cos2Alpha * (4.0 + WGS84_F * (4.0 - 3.0 * cos2Alpha))
            val lambdaPrev = lambda
            lambda = lRad + (1.0 - c) * WGS84_F * sinAlpha * (
                sigma + c * sinSigma * (
                    cos2SigmaM + c * cosSigma * (-1.0 + 2.0 * cos2SigmaM * cos2SigmaM)
                    )
                )
            if (!lambda.isFinite()) {
                converged = false
                break
            }
            if (abs(lambda - lambdaPrev) < VINCENTY_CONVERGENCE_RAD) {
                converged = true
                break
            }
            if (abs(lambda) > PI) {
                converged = false
                break
            }
        }

        if (!converged) {
            return antipodalFallbackInverse(clampedLat1, lon1, clampedLat2, lon2)
        }

        val uSq = cos2Alpha * (WGS84_A_METERS * WGS84_A_METERS - WGS84_B_METERS * WGS84_B_METERS) /
            (WGS84_B_METERS * WGS84_B_METERS)
        val aCoeff = 1.0 + (uSq / 16384.0) * (4096.0 + uSq * (-768.0 + uSq * (320.0 - 175.0 * uSq)))
        val bCoeff = (uSq / 1024.0) * (256.0 + uSq * (-128.0 + uSq * (74.0 - 47.0 * uSq)))
        val deltaSigma = bCoeff * sinSigma * (
            cos2SigmaM + (bCoeff / 4.0) * (
                cosSigma * (-1.0 + 2.0 * cos2SigmaM * cos2SigmaM) -
                    (bCoeff / 6.0) * cos2SigmaM * (-3.0 + 4.0 * sinSigma * sinSigma) *
                    (-3.0 + 4.0 * cos2SigmaM * cos2SigmaM)
                )
            )

        val distance = WGS84_B_METERS * aCoeff * (sigma - deltaSigma)
        val sinLambda = sin(lambda)
        val cosLambda = cos(lambda)
        val alpha1 = atan2(cosU2 * sinLambda, cosU1 * sinU2 - sinU1 * cosU2 * cosLambda)
        val alpha2 = atan2(cosU1 * sinLambda, -sinU1 * cosU2 + cosU1 * sinU2 * cosLambda)

        if (!distance.isFinite() || !alpha1.isFinite() || !alpha2.isFinite()) {
            return antipodalFallbackInverse(clampedLat1, lon1, clampedLat2, lon2)
        }

        return GeodesicResult(
            distanceMeters = distance.coerceAtLeast(0.0),
            initialBearingDeg = normalizeBearingDeg(Math.toDegrees(alpha1)),
            finalBearingDeg = normalizeBearingDeg(Math.toDegrees(alpha2)),
        )
    }

    /**
     * Solves the WGS-84 ellipsoidal geodesic direct problem (Vincenty 1975):
     * given origin ([latDeg], [lonDeg]), initial True North bearing [bearingDeg], and [distanceMeters],
     * returns destination `(latitudeDeg, longitudeDeg)`.
     */
    fun destinationPoint(
        latDeg: Double,
        lonDeg: Double,
        bearingDeg: Double,
        distanceMeters: Double,
    ): Pair<Double, Double> {
        if (!latDeg.isFinite() || !lonDeg.isFinite() || !bearingDeg.isFinite() || !distanceMeters.isFinite()) {
            return latDeg.coerceIn(-90.0, 90.0) to normalizeLonDeg(lonDeg)
        }
        if (distanceMeters <= 0.0) {
            return latDeg.coerceIn(-90.0, 90.0) to normalizeLonDeg(lonDeg)
        }

        val phi1 = Math.toRadians(latDeg.coerceIn(-90.0, 90.0))
        val lambda1 = Math.toRadians(lonDeg)
        val alpha1 = Math.toRadians(normalizeBearingDeg(bearingDeg))

        val sinAlpha1 = sin(alpha1)
        val cosAlpha1 = cos(alpha1)
        val tanU1 = (1.0 - WGS84_F) * tan(phi1)
        val cosU1 = 1.0 / sqrt(1.0 + tanU1 * tanU1)
        val sinU1 = tanU1 * cosU1

        val sigma1 = atan2(tanU1, cosAlpha1)
        val sinAlpha = cosU1 * sinAlpha1
        val cos2Alpha = (1.0 - sinAlpha * sinAlpha).coerceAtLeast(0.0)
        val uSq = cos2Alpha * (WGS84_A_METERS * WGS84_A_METERS - WGS84_B_METERS * WGS84_B_METERS) /
            (WGS84_B_METERS * WGS84_B_METERS)
        val aCoeff = 1.0 + (uSq / 16384.0) * (4096.0 + uSq * (-768.0 + uSq * (320.0 - 175.0 * uSq)))
        val bCoeff = (uSq / 1024.0) * (256.0 + uSq * (-128.0 + uSq * (74.0 - 47.0 * uSq)))

        var sigma = distanceMeters / (WGS84_B_METERS * aCoeff)
        var sinSigma = 0.0
        var cosSigma = 0.0
        var cos2SigmaM = 0.0
        for (iter in 0 until MAX_VINCENTY_ITERATIONS) {
            cos2SigmaM = cos(2.0 * sigma1 + sigma)
            sinSigma = sin(sigma)
            cosSigma = cos(sigma)
            val deltaSigma = bCoeff * sinSigma * (
                cos2SigmaM + (bCoeff / 4.0) * (
                    cosSigma * (-1.0 + 2.0 * cos2SigmaM * cos2SigmaM) -
                        (bCoeff / 6.0) * cos2SigmaM * (-3.0 + 4.0 * sinSigma * sinSigma) *
                        (-3.0 + 4.0 * cos2SigmaM * cos2SigmaM)
                    )
                )
            val sigmaPrev = sigma
            sigma = distanceMeters / (WGS84_B_METERS * aCoeff) + deltaSigma
            if (abs(sigma - sigmaPrev) < VINCENTY_CONVERGENCE_RAD) break
        }

        val tmp = sinU1 * sinSigma - cosU1 * cosSigma * cosAlpha1
        val phi2 = atan2(
            sinU1 * cosSigma + cosU1 * sinSigma * cosAlpha1,
            (1.0 - WGS84_F) * sqrt(sinAlpha * sinAlpha + tmp * tmp),
        )
        val lambda = atan2(
            sinSigma * sinAlpha1,
            cosU1 * cosSigma - sinU1 * sinSigma * cosAlpha1,
        )
        val c = (WGS84_F / 16.0) * cos2Alpha * (4.0 + WGS84_F * (4.0 - 3.0 * cos2Alpha))
        val lRad = lambda - (1.0 - c) * WGS84_F * sinAlpha * (
            sigma + c * sinSigma * (
                cos2SigmaM + c * cosSigma * (-1.0 + 2.0 * cos2SigmaM * cos2SigmaM)
                )
            )
        val outLat = Math.toDegrees(phi2).coerceIn(-90.0, 90.0)
        val outLon = normalizeLonDeg(Math.toDegrees(lambda1 + lRad))
        return outLat to outLon
    }

    /**
     * Computes the WGS-84 initial geodesic bearing (forward azimuth in `[0.0, 360.0)`, True North)
     * from ([lat1], [lon1]) to ([lat2], [lon2]).
     */
    fun bearingTo(
        lat1: Double,
        lon1: Double,
        lat2: Double,
        lon2: Double,
    ): Double = vincentyInverse(lat1, lon1, lat2, lon2).initialBearingDeg

    /**
     * Computes the WGS-84 final geodesic bearing (azimuth upon arrival in `[0.0, 360.0)`, True North)
     * from ([lat1], [lon1]) to ([lat2], [lon2]).
     */
    fun finalBearingTo(
        lat1: Double,
        lon1: Double,
        lat2: Double,
        lon2: Double,
    ): Double = vincentyInverse(lat1, lon1, lat2, lon2).finalBearingDeg

    /**
     * Computes the WGS-84 ellipsoidal geodesic distance in meters between
     * ([lat1], [lon1]) and ([lat2], [lon2]).
     */
    fun distanceMeters(
        lat1: Double,
        lon1: Double,
        lat2: Double,
        lon2: Double,
    ): Double = vincentyInverse(lat1, lon1, lat2, lon2).distanceMeters

    /**
     * Fast spherical haversine distance in meters, kept strictly for tiny GPS jitter / filter
     * proximity checks (e.g., < 50 m anchor filtering). For all user-facing distances and
     * accumulated paths, use [distanceMeters] (WGS-84 Vincenty).
     */
    fun fastHaversineMeters(
        lat1: Double,
        lon1: Double,
        lat2: Double,
        lon2: Double,
    ): Double {
        if (!lat1.isFinite() || !lon1.isFinite() || !lat2.isFinite() || !lon2.isFinite()) return 0.0
        val phi1 = Math.toRadians(lat1)
        val phi2 = Math.toRadians(lat2)
        val deltaPhi = Math.toRadians(lat2 - lat1)
        val deltaLambda = Math.toRadians(lon2 - lon1)

        val sinHalfPhi = sin(deltaPhi * 0.5)
        val sinHalfLambda = sin(deltaLambda * 0.5)
        val a = (sinHalfPhi * sinHalfPhi + cos(phi1) * cos(phi2) * sinHalfLambda * sinHalfLambda)
            .coerceIn(0.0, 1.0)
        val c = 2.0 * atan2(sqrt(a), sqrt((1.0 - a).coerceAtLeast(0.0)))
        return WGS84_MEAN_RADIUS_METERS * c
    }

    /**
     * Returns true when [headingDegrees] is within ±[toleranceDegrees] of [targetBearingDegrees],
     * safely handling 359° / 0° wraparound.
     */
    fun isFacingBearing(
        headingDegrees: Float,
        targetBearingDegrees: Double,
        toleranceDegrees: Float = 3f,
    ): Boolean {
        val delta = DirectionUtils.shortestAngleDelta(headingDegrees, targetBearingDegrees.toFloat())
        return abs(delta) <= toleranceDegrees
    }

    /**
     * Deterministic fallback for nearly-antipodal point pairs where Vincenty's inverse iteration
     * can fail to converge. Uses Andoyer-Lambert's ellipsoidal first-order correction over the
     * WGS-84 ellipsoid (within ~0.05% even at antipodes) and spherical azimuths so output is
     * always finite and never NaN.
     */
    private fun antipodalFallbackInverse(
        lat1: Double,
        lon1: Double,
        lat2: Double,
        lon2: Double,
    ): GeodesicResult {
        val phi1 = Math.toRadians(lat1)
        val phi2 = Math.toRadians(lat2)
        val lonDiffDeg = if (lon2.isFinite() && lon1.isFinite()) {
            (((lon2 - lon1) % 360.0) + 540.0) % 360.0 - 180.0
        } else {
            0.0
        }
        val deltaLambda = Math.toRadians(if (lonDiffDeg.isFinite()) lonDiffDeg else 0.0)

        val sinHalfPhi = sin((phi2 - phi1) * 0.5)
        val sinHalfLam = sin(deltaLambda * 0.5)
        val h = (sinHalfPhi * sinHalfPhi + cos(phi1) * cos(phi2) * sinHalfLam * sinHalfLam)
            .coerceIn(0.0, 1.0)
        val sigma = 2.0 * atan2(sqrt(h), sqrt((1.0 - h).coerceAtLeast(0.0)))

        // On WGS-84, no shortest geodesic exceeds the half-meridian (~20,003,931.46 m).
        val halfMeridianMeters = 20_003_931.458625
        val polarBound = (halfMeridianMeters - WGS84_MEAN_RADIUS_METERS * (PI - sigma).coerceAtLeast(0.0))
            .coerceAtLeast(0.0)
        val distance = if (abs(PI - sigma) < 1e-4) {
            polarBound
        } else {
            val f1 = (phi1 + phi2) * 0.5
            val g1 = (phi1 - phi2) * 0.5
            val sinF = sin(f1); val cosF = cos(f1)
            val sinG = sin(g1); val cosG = cos(g1)
            val sinHalfS = sin(sigma * 0.5).coerceAtLeast(1e-12)
            val cosHalfS = cos(sigma * 0.5).coerceAtLeast(1e-12)
            val x = (sigma - sin(sigma)) * (sinF * sinF * cosG * cosG) / (cosHalfS * cosHalfS)
            val y = (sigma + sin(sigma)) * (cosF * cosF * sinG * sinG) / (sinHalfS * sinHalfS)
            val corr = WGS84_A_METERS * (sigma - (WGS84_F * 0.5) * (x + y))
            val rawDist = if (corr.isFinite() && corr > 0.0) corr else WGS84_MEAN_RADIUS_METERS * sigma
            minOf(rawDist, polarBound)
        }

        val y1 = sin(deltaLambda) * cos(phi2)
        val x1 = cos(phi1) * sin(phi2) - sin(phi1) * cos(phi2) * cos(deltaLambda)
        val initAz = if (abs(y1) < 1e-12 && abs(x1) < 1e-12) 0.0 else normalizeBearingDeg(Math.toDegrees(atan2(y1, x1)))

        val y2 = sin(-deltaLambda) * cos(phi1)
        val x2 = cos(phi2) * sin(phi1) - sin(phi2) * cos(phi1) * cos(-deltaLambda)
        val revAz = if (abs(y2) < 1e-12 && abs(x2) < 1e-12) 180.0 else normalizeBearingDeg(Math.toDegrees(atan2(y2, x2)) + 180.0)

        return GeodesicResult(
            distanceMeters = distance.coerceAtLeast(0.0),
            initialBearingDeg = initAz,
            finalBearingDeg = revAz,
        )
    }

    private fun normalizeBearingDeg(deg: Double): Double {
        if (!deg.isFinite()) return 0.0
        val r = deg % 360.0
        val norm = if (r < 0.0) r + 360.0 else r
        return if (norm >= 360.0) 0.0 else norm
    }

    private fun normalizeLonDeg(lonDeg: Double): Double {
        if (!lonDeg.isFinite()) return 0.0
        var r = lonDeg % 360.0
        if (r > 180.0) r -= 360.0
        if (r < -180.0) r += 360.0
        return r
    }
}
