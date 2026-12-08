package com.compass.app.utils

import kotlin.math.abs
import kotlin.math.sqrt

/**
 * Counts how many of the 8 3D octants around `(centerX, centerY, centerZ)` are covered by
 * samples at least [minRadiusUt] away from the center (so stationary noise does not falsely
 * light up octants).
 */
fun countCoveredOctants(
    samples: List<MagneticSample>,
    centerX: Double,
    centerY: Double,
    centerZ: Double,
    minRadiusUt: Double = MIN_OCTANT_RADIUS_UT,
): Int {
    val minRadiusSq = minRadiusUt * minRadiusUt
    var mask = 0
    for (s in samples) {
        if (!s.xUt.isFinite() || !s.yUt.isFinite() || !s.zUt.isFinite()) continue
        val dx = s.xUt.toDouble() - centerX
        val dy = s.yUt.toDouble() - centerY
        val dz = s.zUt.toDouble() - centerZ
        if (dx * dx + dy * dy + dz * dz < minRadiusSq) continue
        val octant = (if (dx >= 0.0) 1 else 0) or
            (if (dy >= 0.0) 2 else 0) or
            (if (dz >= 0.0) 4 else 0)
        mask = mask or (1 shl octant)
    }
    return Integer.bitCount(mask)
}

/**
 * Estimates live octant coverage during the 8-second guided sensor calibration flow.
 */
fun estimateLiveCoveredOctants(samples: List<MagneticSample>): Int {
    val valid = samples.filter { it.xUt.isFinite() && it.yUt.isFinite() && it.zUt.isFinite() }
    if (valid.size < 4) return 0
    var minX = Double.POSITIVE_INFINITY
    var maxX = Double.NEGATIVE_INFINITY
    var minY = Double.POSITIVE_INFINITY
    var maxY = Double.NEGATIVE_INFINITY
    var minZ = Double.POSITIVE_INFINITY
    var maxZ = Double.NEGATIVE_INFINITY
    for (s in valid) {
        val x = s.xUt.toDouble()
        val y = s.yUt.toDouble()
        val z = s.zUt.toDouble()
        if (x < minX) minX = x
        if (x > maxX) maxX = x
        if (y < minY) minY = y
        if (y > maxY) maxY = y
        if (z < minZ) minZ = z
        if (z > maxZ) maxZ = z
    }
    val cx = (minX + maxX) * 0.5
    val cy = (minY + maxY) * 0.5
    val cz = (minZ + maxZ) * 0.5
    return countCoveredOctants(valid, cx, cy, cz, minRadiusUt = MIN_OCTANT_RADIUS_UT)
}

/**
 * Linear least-squares sphere fit for hard-iron sensor bias calibration:
 *
 * Solves `x^2 + y^2 + z^2 = 2 a x + 2 b y + 2 c z + d` via centered 4x4 normal equations
 * `(A^T A) p = A^T y` with partial-pivoting Gaussian elimination.
 *
 * Acceptance gates:
 * - At least [MIN_SPHERE_SAMPLES] finite samples
 * - At least [MIN_SPHERE_OCTANTS] (6 of 8) octants covered relative to fitted center
 * - Fitted sphere radius within `20..70 µT` (Earth's geomagnetic field range)
 * - Radial RMS fit error `< 1.5 µT`
 */
fun fitSphereBias(samples: List<MagneticSample>): SphereFitResult {
    val valid = samples.filter { it.xUt.isFinite() && it.yUt.isFinite() && it.zUt.isFinite() }
    if (valid.size < MIN_SPHERE_SAMPLES) {
        return SphereFitResult.InsufficientSamples
    }

    val n = valid.size.toDouble()
    var meanX = 0.0
    var meanY = 0.0
    var meanZ = 0.0
    for (s in valid) {
        meanX += s.xUt.toDouble()
        meanY += s.yUt.toDouble()
        meanZ += s.zUt.toDouble()
    }
    meanX /= n
    meanY /= n
    meanZ /= n

    val m = Array(4) { DoubleArray(4) }
    val rhs = DoubleArray(4)
    for (s in valid) {
        val x = s.xUt.toDouble() - meanX
        val y = s.yUt.toDouble() - meanY
        val z = s.zUt.toDouble() - meanZ
        val r2 = x * x + y * y + z * z
        val row = doubleArrayOf(x, y, z, 1.0)
        for (r in 0 until 4) {
            rhs[r] += row[r] * r2
            for (c in 0 until 4) {
                m[r][c] += row[r] * row[c]
            }
        }
    }

    val sol = solveLinearSystem4x4(m, rhs)
        ?: return SphereFitResult.InsufficientCoverage(
            countCoveredOctants(valid, meanX, meanY, meanZ),
        )

    val sa = sol[0] * 0.5
    val sb = sol[1] * 0.5
    val sc = sol[2] * 0.5
    val sd = sol[3]

    val centerX = meanX + sa
    val centerY = meanY + sb
    val centerZ = meanZ + sc
    val radiusSq = sd + sa * sa + sb * sb + sc * sc

    val octants = countCoveredOctants(valid, centerX, centerY, centerZ)
    if (octants < MIN_SPHERE_OCTANTS) {
        return SphereFitResult.InsufficientCoverage(octants)
    }

    if (!radiusSq.isFinite() || radiusSq <= 0.0) {
        return SphereFitResult.AbnormalFieldRadius(0f)
    }
    val radius = sqrt(radiusSq)
    if (!radius.isFinite() || radius < MIN_VALID_FIELD_RADIUS_UT || radius > MAX_VALID_FIELD_RADIUS_UT) {
        return SphereFitResult.AbnormalFieldRadius(radius.toFloat())
    }

    var sumSqErr = 0.0
    for (s in valid) {
        val dx = s.xUt.toDouble() - centerX
        val dy = s.yUt.toDouble() - centerY
        val dz = s.zUt.toDouble() - centerZ
        val err = sqrt(dx * dx + dy * dy + dz * dz) - radius
        sumSqErr += err * err
    }
    val rms = sqrt(sumSqErr / n)
    if (!rms.isFinite() || rms >= MAX_SPHERE_FIT_RMS_UT) {
        return SphereFitResult.HighFitError(rms.toFloat())
    }

    return SphereFitResult.Success(
        bias = SensorBias(
            xUt = centerX.toFloat(),
            yUt = centerY.toFloat(),
            zUt = centerZ.toFloat(),
            isCalibrated = true,
        ),
        radiusUt = radius.toFloat(),
        rmsErrorUt = rms.toFloat(),
        octantsCovered = octants,
    )
}

private fun solveLinearSystem4x4(matrix: Array<DoubleArray>, rhs: DoubleArray): DoubleArray? {
    val a = Array(4) { r -> DoubleArray(5) { c -> if (c < 4) matrix[r][c] else rhs[r] } }
    for (col in 0 until 4) {
        var pivotRow = col
        var maxAbs = abs(a[col][col])
        for (r in col + 1 until 4) {
            val v = abs(a[r][col])
            if (v > maxAbs) {
                maxAbs = v
                pivotRow = r
            }
        }
        if (!maxAbs.isFinite() || maxAbs < 1e-9) return null
        if (pivotRow != col) {
            val tmp = a[col]
            a[col] = a[pivotRow]
            a[pivotRow] = tmp
        }
        val pivot = a[col][col]
        for (c in col until 5) {
            a[col][c] /= pivot
        }
        for (r in 0 until 4) {
            if (r == col) continue
            val factor = a[r][col]
            for (c in col until 5) {
                a[r][c] -= factor * a[col][c]
            }
        }
    }
    return DoubleArray(4) { r -> a[r][4] }
}

private const val MIN_SPHERE_SAMPLES = 24
private const val MIN_SPHERE_OCTANTS = 6
private const val MIN_OCTANT_RADIUS_UT = 10.0
private const val MIN_VALID_FIELD_RADIUS_UT = 20.0
private const val MAX_VALID_FIELD_RADIUS_UT = 70.0
private const val MAX_SPHERE_FIT_RMS_UT = 1.5
