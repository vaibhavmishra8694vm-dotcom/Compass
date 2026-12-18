package com.compass.app.utils

import androidx.compose.runtime.Immutable
import com.compass.app.data.HeadingSmoothing
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Pure-Kotlin, singularity-free 3D orientation math for Sky Map Point-at-Sky, AR Sky overlay,
 * and Manual touch panning. Zero Android dependencies so all orientation, quaternion smoothing,
 * yaw-offset freezing, and screen-rotation remapping can be deterministically unit tested.
 *
 * World coordinate convention matches Android's sensor ENU frame:
 *   +X = East, +Y = North, +Z = Up (Zenith)
 * Device coordinate convention matches Android's natural portrait frame:
 *   +X = screen right, +Y = screen top, +Z = out of screen (-Z = back camera look direction)
 */
@Immutable
data class EnuVec3(
    val e: Double,
    val n: Double,
    val u: Double,
) {
    operator fun unaryMinus(): EnuVec3 = EnuVec3(-e, -n, -u)

    operator fun plus(other: EnuVec3): EnuVec3 = EnuVec3(e + other.e, n + other.n, u + other.u)

    operator fun minus(other: EnuVec3): EnuVec3 = EnuVec3(e - other.e, n - other.n, u - other.u)

    operator fun times(scale: Double): EnuVec3 = EnuVec3(e * scale, n * scale, u * scale)

    fun dot(other: EnuVec3): Double = e * other.e + n * other.n + u * other.u

    fun cross(other: EnuVec3): EnuVec3 = EnuVec3(
        e = n * other.u - u * other.n,
        n = u * other.e - e * other.u,
        u = e * other.n - n * other.e,
    )

    fun norm(): Double = sqrt(e * e + n * n + u * u)

    fun normalized(fallback: EnuVec3 = NORTH): EnuVec3 {
        val len = norm()
        return if (len > 1e-12 && len.isFinite()) EnuVec3(e / len, n / len, u / len) else fallback
    }

    /** Elevation (altitude) in degrees in `[-90, +90]`, singularity-free everywhere. */
    fun elevationDeg(): Double = Math.toDegrees(asin(u.coerceIn(-1.0, 1.0)))

    /** Display azimuth in degrees `[0, 360)` (0=N, 90=E). Used for HUD readout only, never projection. */
    fun displayAzimuthDeg(): Double {
        if (hypot(e, n) < 1e-9) return 0.0
        return SkyAstronomyMath.normalizeDeg360(Math.toDegrees(atan2(e, n)))
    }

    /** Rodrigues' rotation of this vector around a unit [axis] by [angleRad] (right-handed). */
    fun rotateAroundAxis(axis: EnuVec3, angleRad: Double): EnuVec3 {
        val k = axis.normalized(UP)
        val c = cos(angleRad)
        val s = sin(angleRad)
        val kv = k.cross(this)
        val kDotV = k.dot(this)
        val oneMinusC = 1.0 - c
        return EnuVec3(
            e = e * c + kv.e * s + k.e * kDotV * oneMinusC,
            n = n * c + kv.n * s + k.n * kDotV * oneMinusC,
            u = u * c + kv.u * s + k.u * kDotV * oneMinusC,
        )
    }

    /** Rotates clockwise in azimuth (about World Up +Z) by [yawDeg] so North rotates toward East. */
    fun rotateYawClockwiseDeg(yawDeg: Double): EnuVec3 {
        val rad = yawDeg * SkyAstronomyMath.DEG_TO_RAD
        val c = cos(rad)
        val s = sin(rad)
        return EnuVec3(
            e = c * e + s * n,
            n = -s * e + c * n,
            u = u,
        )
    }

    companion object {
        val EAST = EnuVec3(1.0, 0.0, 0.0)
        val NORTH = EnuVec3(0.0, 1.0, 0.0)
        val UP = EnuVec3(0.0, 0.0, 1.0)

        /** Converts horizontal (azDeg: 0=N, 90=E; altDeg: -90..+90) to a unit ENU vector. */
        fun fromAzAlt(azDeg: Double, altDeg: Double): EnuVec3 {
            val azRad = azDeg * SkyAstronomyMath.DEG_TO_RAD
            val altRad = altDeg * SkyAstronomyMath.DEG_TO_RAD
            val cAlt = cos(altRad)
            return EnuVec3(
                e = cAlt * sin(azRad),
                n = cAlt * cos(azRad),
                u = sin(altRad),
            )
        }
    }
}

/**
 * Pure screen-rotation constants matching `android.view.Surface.ROTATION_*` without Android imports.
 */
object SkyDisplayRotation {
    const val ROTATION_0 = 0
    const val ROTATION_90 = 1
    const val ROTATION_180 = 2
    const val ROTATION_270 = 3
}

/**
 * Orthonormal camera basis in world ENU coordinates:
 * - [right]: screen +X (right edge)
 * - [up]: screen +Y (top edge)
 * - [forward]: back-camera look direction (device -Z)
 */
@Immutable
data class SkyCameraBasisEnu(
    val right: EnuVec3,
    val up: EnuVec3,
    val forward: EnuVec3,
) {
    /**
     * Singularity-free display azimuth in `[0, 360)` for HUD readouts.
     *
     * Below 80° elevation this matches `forward.displayAzimuthDeg()`. Between 80° and 88° it
     * smoothly blends toward the horizontal direction of `-up` (near zenith) or `+up` (near nadir),
     * so pointing straight up at 85°–95° never causes the HUD compass direction to spin or flip 180°.
     */
    fun displayAzimuthDeg(): Double {
        val altDeg = forward.elevationDeg()
        val absAlt = abs(altDeg)
        val fwdHoriz = hypot(forward.e, forward.n)
        if (absAlt <= 80.0 && fwdHoriz >= 1e-4) {
            return SkyAstronomyMath.normalizeDeg360(Math.toDegrees(atan2(forward.e, forward.n)))
        }

        // Near zenith (+90°), screen top (+up) tilts opposite the viewer's facing azimuth,
        // so -up preserves the continuous facing azimuth; near nadir (-90°), +up preserves it.
        val upSign = if (altDeg >= 0.0) -1.0 else 1.0
        val refE = up.e * upSign
        val refN = up.n * upSign
        val refHoriz = hypot(refE, refN)

        val blend = ((absAlt - 80.0) / 8.0).coerceIn(0.0, 1.0)
        val fE = if (fwdHoriz >= 1e-6) forward.e / fwdHoriz else 0.0
        val fN = if (fwdHoriz >= 1e-6) forward.n / fwdHoriz else 0.0
        val rE = if (refHoriz >= 1e-6) refE / refHoriz else fE
        val rN = if (refHoriz >= 1e-6) refN / refHoriz else fN

        // When tilted past vertical (forward and -up point in opposite horizontal half-planes),
        // avoid cancellation: hold -up within 5° of zenith, then show forward azimuth cleanly.
        val fDotR = fE * rE + fN * rN
        if (fwdHoriz >= 1e-6 && refHoriz >= 1e-6 && fDotR < 0.0) {
            return if (absAlt >= 85.0) {
                SkyAstronomyMath.normalizeDeg360(Math.toDegrees(atan2(refE, refN)))
            } else {
                SkyAstronomyMath.normalizeDeg360(Math.toDegrees(atan2(forward.e, forward.n)))
            }
        }

        val mixE = fE * (1.0 - blend) + rE * blend
        val mixN = fN * (1.0 - blend) + rN * blend
        if (hypot(mixE, mixN) < 1e-6) {
            return if (refHoriz >= 1e-6) {
                SkyAstronomyMath.normalizeDeg360(Math.toDegrees(atan2(refE, refN)))
            } else {
                0.0
            }
        }
        return SkyAstronomyMath.normalizeDeg360(Math.toDegrees(atan2(mixE, mixN)))
    }

    /**
     * Computes camera-relative `(turnRightDeg, tiltUpDeg)` angles toward [targetEnu] without Euler
     * singularities, matching the on-screen Find-It arrow direction at all elevations including zenith.
     */
    fun relativeTargetAnglesDeg(targetEnu: EnuVec3): Pair<Double, Double> {
        val xCam = targetEnu.dot(right)
        val yCam = targetEnu.dot(up)
        val zCam = targetEnu.dot(forward)
        val turnRightDeg = Math.toDegrees(atan2(xCam, zCam))
        val tiltUpDeg = Math.toDegrees(asin(yCam.coerceIn(-1.0, 1.0)))
        return turnRightDeg to tiltUpDeg
    }
}

/**
 * Unit quaternion representing a 3D rotation (device frame -> world ENU frame).
 * Eliminates Euler gimbal lock at the zenith/nadir and supports shortest-path SLERP smoothing.
 */
@Immutable
data class SkyQuaternion(
    val w: Double,
    val x: Double,
    val y: Double,
    val z: Double,
) {
    operator fun unaryMinus(): SkyQuaternion = SkyQuaternion(-w, -x, -y, -z)

    fun dot(other: SkyQuaternion): Double =
        w * other.w + x * other.x + y * other.y + z * other.z

    fun normalized(): SkyQuaternion {
        val len = sqrt(w * w + x * x + y * y + z * z)
        return if (len > 1e-12 && len.isFinite()) {
            SkyQuaternion(w / len, x / len, y / len, z / len)
        } else {
            IDENTITY
        }
    }

    /** Hamilton quaternion product `this * other`. */
    operator fun times(other: SkyQuaternion): SkyQuaternion = SkyQuaternion(
        w = w * other.w - x * other.x - y * other.y - z * other.z,
        x = w * other.x + x * other.w + y * other.z - z * other.y,
        y = w * other.y - x * other.z + y * other.w + z * other.x,
        z = w * other.z + x * other.y - y * other.x + z * other.w,
    ).normalized()

    /** Converts this unit quaternion to a row-major 3x3 rotation matrix (device -> world ENU). */
    fun toRotationMatrix(out: DoubleArray = DoubleArray(9)): DoubleArray {
        val q = normalized()
        val xx = q.x * q.x
        val yy = q.y * q.y
        val zz = q.z * q.z
        val xy = q.x * q.y
        val xz = q.x * q.z
        val yz = q.y * q.z
        val wx = q.w * q.x
        val wy = q.w * q.y
        val wz = q.w * q.z

        out[0] = 1.0 - 2.0 * (yy + zz)
        out[1] = 2.0 * (xy - wz)
        out[2] = 2.0 * (xz + wy)
        out[3] = 2.0 * (xy + wz)
        out[4] = 1.0 - 2.0 * (xx + zz)
        out[5] = 2.0 * (yz - wx)
        out[6] = 2.0 * (xz - wy)
        out[7] = 2.0 * (yz + wx)
        out[8] = 1.0 - 2.0 * (xx + yy)
        return out
    }

    /**
     * Extracts the screen-aligned camera basis `(right, up, forward)` in world ENU by applying
     * [displayRotation] axis swaps/negations on device X and Y (never via Euler angles).
     */
    fun toCameraBasisEnu(displayRotation: Int = SkyDisplayRotation.ROTATION_0): SkyCameraBasisEnu {
        val m = toRotationMatrix()
        return basisFromRotationMatrixEnu(m, displayRotation)
    }

    companion object {
        val IDENTITY = SkyQuaternion(1.0, 0.0, 0.0, 0.0)

        /**
         * Pure clockwise azimuth rotation about World Up (+Z) by [yawDeg]
         * (North rotates toward East when yawDeg > 0).
         */
        fun fromYawClockwiseDeg(yawDeg: Double): SkyQuaternion {
            val halfRad = -0.5 * yawDeg * SkyAstronomyMath.DEG_TO_RAD
            return SkyQuaternion(cos(halfRad), 0.0, 0.0, sin(halfRad))
        }

        /** Right-handed rotation about a unit [axis] by [angleRad]. */
        fun fromAxisAngle(axis: EnuVec3, angleRad: Double): SkyQuaternion {
            val u = axis.normalized(EnuVec3.UP)
            val half = angleRad * 0.5
            val s = sin(half)
            return SkyQuaternion(cos(half), u.e * s, u.n * s, u.u * s).normalized()
        }

        /**
         * Shepperd's method: numerically stable 3x3 row-major rotation matrix -> unit quaternion.
         */
        fun fromRotationMatrix(m: DoubleArray): SkyQuaternion {
            if (m.size < 9) return IDENTITY
            val r00 = m[0]; val r01 = m[1]; val r02 = m[2]
            val r10 = m[3]; val r11 = m[4]; val r12 = m[5]
            val r20 = m[6]; val r21 = m[7]; val r22 = m[8]
            val trace = r00 + r11 + r22

            val q = when {
                trace > 0.0 -> {
                    val s = 2.0 * sqrt((trace + 1.0).coerceAtLeast(1e-12))
                    SkyQuaternion(
                        w = 0.25 * s,
                        x = (r21 - r12) / s,
                        y = (r02 - r20) / s,
                        z = (r10 - r01) / s,
                    )
                }
                r00 > r11 && r00 > r22 -> {
                    val s = 2.0 * sqrt((1.0 + r00 - r11 - r22).coerceAtLeast(1e-12))
                    SkyQuaternion(
                        w = (r21 - r12) / s,
                        x = 0.25 * s,
                        y = (r01 + r10) / s,
                        z = (r02 + r20) / s,
                    )
                }
                r11 > r22 -> {
                    val s = 2.0 * sqrt((1.0 + r11 - r00 - r22).coerceAtLeast(1e-12))
                    SkyQuaternion(
                        w = (r02 - r20) / s,
                        x = (r01 + r10) / s,
                        y = 0.25 * s,
                        z = (r12 + r21) / s,
                    )
                }
                else -> {
                    val s = 2.0 * sqrt((1.0 + r22 - r00 - r11).coerceAtLeast(1e-12))
                    SkyQuaternion(
                        w = (r10 - r01) / s,
                        x = (r02 + r20) / s,
                        y = (r12 + r21) / s,
                        z = 0.25 * s,
                    )
                }
            }
            return q.normalized()
        }

        fun fromRotationMatrix(m: FloatArray): SkyQuaternion {
            if (m.size < 9) return IDENTITY
            val d = DoubleArray(9) { i -> m[i].toDouble() }
            return fromRotationMatrix(d)
        }

        /**
         * Builds the camera basis `(right, up, forward)` in world ENU directly from a 3x3
         * row-major device-to-world rotation matrix [m] and [displayRotation] by swapping/negating
         * device X and Y axes. Back camera looks along device -Z (`-col2`).
         */
        fun basisFromRotationMatrixEnu(
            m: DoubleArray,
            displayRotation: Int = SkyDisplayRotation.ROTATION_0,
        ): SkyCameraBasisEnu {
            val col0 = EnuVec3(m[0], m[3], m[6]) // Device +X in ENU
            val col1 = EnuVec3(m[1], m[4], m[7]) // Device +Y in ENU
            val col2 = EnuVec3(m[2], m[5], m[8]) // Device +Z in ENU
            val forward = (-col2).normalized(EnuVec3.NORTH)

            val (rightRaw, upRaw) = when (displayRotation) {
                SkyDisplayRotation.ROTATION_90 -> (-col1) to col0
                SkyDisplayRotation.ROTATION_180 -> (-col0) to (-col1)
                SkyDisplayRotation.ROTATION_270 -> col1 to (-col0)
                else -> col0 to col1
            }
            val right = rightRaw.normalized(EnuVec3.EAST)
            val up = upRaw.normalized(EnuVec3.UP)
            return SkyCameraBasisEnu(right = right, up = up, forward = forward)
        }

        /**
         * Computes the exact clockwise azimuth yaw offset (in degrees `[-180, 180]`) that rotates
         * [gameRotationMatrix] around World Up (+Z) onto [magneticRotationMatrix]:
         *   `R_mag ≈ R_z_cw(yawDeg) * R_game  ==>  M = R_mag * R_game^T ≈ R_z_cw(yawDeg)`.
         *
         * Completely independent of Euler angles, phone posture (flat vs upright), and display
         * rotation, and remains well-conditioned even at 90° zenith.
         *
         * Returns `null` if either matrix is malformed or if their gravity (World Up in device
         * space) rows disagree by more than ~16° (which catches stale/desynchronized sensor frames).
         */
        fun relativeYawClockwiseDeg(
            gameRotationMatrix: DoubleArray,
            magneticRotationMatrix: DoubleArray,
            minGravityCosAgreement: Double = 0.96,
        ): Double? {
            if (gameRotationMatrix.size < 9 || magneticRotationMatrix.size < 9) return null
            // Row 2 of each device-to-world matrix is World Up (+Z) expressed in device coordinates.
            val gUpE = gameRotationMatrix[6]
            val gUpN = gameRotationMatrix[7]
            val gUpU = gameRotationMatrix[8]
            val mUpE = magneticRotationMatrix[6]
            val mUpN = magneticRotationMatrix[7]
            val mUpU = magneticRotationMatrix[8]
            val gravDot = gUpE * mUpE + gUpN * mUpN + gUpU * mUpU
            if (!gravDot.isFinite() || gravDot < minGravityCosAgreement) return null

            // Upper-left 2x2 block of M = R_mag * R_game^T
            val m00 = magneticRotationMatrix[0] * gameRotationMatrix[0] +
                magneticRotationMatrix[1] * gameRotationMatrix[1] +
                magneticRotationMatrix[2] * gameRotationMatrix[2]
            val m01 = magneticRotationMatrix[0] * gameRotationMatrix[3] +
                magneticRotationMatrix[1] * gameRotationMatrix[4] +
                magneticRotationMatrix[2] * gameRotationMatrix[5]
            val m10 = magneticRotationMatrix[3] * gameRotationMatrix[0] +
                magneticRotationMatrix[4] * gameRotationMatrix[1] +
                magneticRotationMatrix[5] * gameRotationMatrix[2]
            val m11 = magneticRotationMatrix[3] * gameRotationMatrix[3] +
                magneticRotationMatrix[4] * gameRotationMatrix[4] +
                magneticRotationMatrix[5] * gameRotationMatrix[5]

            val sinTerm = m01 - m10
            val cosTerm = m00 + m11
            if (!sinTerm.isFinite() || !cosTerm.isFinite() || hypot(sinTerm, cosTerm) < 1e-4) {
                return null
            }
            return SkyAstronomyMath.normalizeDeg180(Math.toDegrees(atan2(sinTerm, cosTerm)))
        }

        /**
         * Shortest-path angular distance in degrees `[0, 180]` between two unit quaternions,
         * treating `q` and `-q` as the same 3D rotation.
         */
        fun angularDistanceDeg(a: SkyQuaternion, b: SkyQuaternion): Double {
            val dot = abs(a.normalized().dot(b.normalized())).coerceIn(0.0, 1.0)
            return Math.toDegrees(2.0 * acos(dot))
        }

        /**
         * Shortest-path spherical linear interpolation (with NLERP fallback for tiny angles).
         * Negates [to] whenever `from.dot(to) < 0` so interpolation never takes the long way around.
         */
        fun slerpShortestPath(from: SkyQuaternion, to: SkyQuaternion, t: Double): SkyQuaternion {
            val a = from.normalized()
            val bRaw = to.normalized()
            var dot = a.dot(bRaw)
            val b = if (dot < 0.0) {
                dot = -dot
                -bRaw
            } else {
                bRaw
            }
            dot = dot.coerceIn(0.0, 1.0)
            val clampedT = t.coerceIn(0.0, 1.0)

            if (dot > 0.9995) {
                return SkyQuaternion(
                    w = a.w + (b.w - a.w) * clampedT,
                    x = a.x + (b.x - a.x) * clampedT,
                    y = a.y + (b.y - a.y) * clampedT,
                    z = a.z + (b.z - a.z) * clampedT,
                ).normalized()
            }

            val theta = acos(dot)
            val sinTheta = sin(theta)
            val w1 = sin((1.0 - clampedT) * theta) / sinTheta
            val w2 = sin(clampedT * theta) / sinTheta
            return SkyQuaternion(
                w = a.w * w1 + b.w * w2,
                x = a.x * w1 + b.x * w2,
                y = a.y * w1 + b.y * w2,
                z = a.z * w1 + b.z * w2,
            ).normalized()
        }

        /**
         * Builds a valid upright-facing portrait device-to-world ENU rotation matrix where the
         * back camera (`-Z_device`) looks at `(azDeg, altDeg)` with zero roll (screen top pointing
         * toward the zenith along the meridian when `altDeg < 90`, or South when `azDeg = 0, altDeg = 90`).
         * Useful for fallback initialization and deterministic unit tests.
         */
        fun fromUprightLookAzAlt(azDeg: Double, altDeg: Double): SkyQuaternion {
            val azRad = azDeg * SkyAstronomyMath.DEG_TO_RAD
            val altRad = altDeg * SkyAstronomyMath.DEG_TO_RAD
            val cAz = cos(azRad)
            val sAz = sin(azRad)
            val cAlt = cos(altRad)
            val sAlt = sin(altRad)

            // Back camera forward = -col2 = (cAlt*sAz, cAlt*cAz, sAlt)
            val col2 = EnuVec3(-cAlt * sAz, -cAlt * cAz, -sAlt)
            // Device right (+X) stays horizontal perpendicular to az: (cAz, -sAz, 0)
            val col0 = EnuVec3(cAz, -sAz, 0.0)
            // Device up (+Y) = col2 × col0 = (-sAlt*sAz, -sAlt*cAz, cAlt)
            val col1 = EnuVec3(-sAlt * sAz, -sAlt * cAz, cAlt)

            val m = doubleArrayOf(
                col0.e, col1.e, col2.e,
                col0.n, col1.n, col2.n,
                col0.u, col1.u, col2.u,
            )
            return fromRotationMatrix(m)
        }
    }
}

/**
 * Adaptive quaternion smoother: calm when the phone is held steady, responsive when panning.
 * Always interpolates along the shortest quaternion arc (negating target when dot < 0).
 */
class SkyQuaternionSmoother {
    private var current: SkyQuaternion? = null

    fun reset() {
        current = null
    }

    fun update(
        target: SkyQuaternion,
        smoothing: HeadingSmoothing,
        deltaTimeMs: Long = 20L,
    ): SkyQuaternion {
        val normTarget = target.normalized()
        val prev = current
        if (prev == null) {
            current = normTarget
            return normTarget
        }

        val angleDeg = SkyQuaternion.angularDistanceDeg(prev, normTarget)
        val baseAlpha = smoothing.stillAlpha.toDouble().coerceIn(0.04, 0.35)
        val rawAlpha = when {
            angleDeg >= 15.0 -> 0.65
            angleDeg >= 5.0 -> baseAlpha + (0.65 - baseAlpha) * ((angleDeg - 5.0) / 10.0)
            else -> baseAlpha
        }
        val dtRatio = deltaTimeMs.coerceIn(1L, 250L) / 20.0
        val effectiveAlpha = (1.0 - (1.0 - rawAlpha).pow(dtRatio)).coerceIn(0.01, 0.98)
        val next = SkyQuaternion.slerpShortestPath(prev, normTarget, effectiveAlpha)
        current = next
        return next
    }
}

/**
 * Tracks the slow True-North yaw offset between `TYPE_GAME_ROTATION_VECTOR` (which has arbitrary
 * yaw) and the app's True-North compass heading pipeline.
 *
 * - Updates smoothly while `|cameraElevation| <= 60°`.
 * - Smoothly tapers update gain between `60°` and `70°`.
 * - STRICTLY FREEZES the yaw offset above `70°` so unstable zenith magnetic headings never spin
 *   or flip the sky view.
 * - Smoothly re-converges when the phone tilts back below `70°`.
 */
class SkyYawAlignmentTracker(
    private val fullUpdateMaxAltDeg: Double = DEFAULT_FULL_UPDATE_MAX_ALT_DEG,
    private val freezeMinAltDeg: Double = DEFAULT_FREEZE_MIN_ALT_DEG,
    private val baseAlpha: Double = DEFAULT_BASE_ALPHA,
) {
    private var initialized: Boolean = false
    var yawOffsetDeg: Double = 0.0
        private set
    var isYawFrozen: Boolean = false
        private set

    fun reset() {
        initialized = false
        yawOffsetDeg = 0.0
        isYawFrozen = false
    }

    /**
     * Updates the yaw offset from a raw device-to-world rotation matrix [gameRotationMatrix]
     * (row-major 3x3) and optional True-North [compassAzimuthDeg], returning the current offset
     * in degrees `[-180, 180]`.
     */
    fun update(
        gameRotationMatrix: DoubleArray,
        compassAzimuthDeg: Double?,
    ): Double {
        if (gameRotationMatrix.size < 9) return yawOffsetDeg
        // Back-camera forward vector in the game rotation frame is -col2
        val fx = -gameRotationMatrix[2]
        val fy = -gameRotationMatrix[5]
        val fz = -gameRotationMatrix[8]

        val absElevDeg = abs(Math.toDegrees(asin(fz.coerceIn(-1.0, 1.0))))
        if (absElevDeg >= freezeMinAltDeg) {
            isYawFrozen = true
            return yawOffsetDeg
        }

        isYawFrozen = false
        if (compassAzimuthDeg == null || !compassAzimuthDeg.isFinite()) {
            return yawOffsetDeg
        }
        if (hypot(fx, fy) < 1e-4) {
            return yawOffsetDeg
        }

        val gameAzDeg = SkyAstronomyMath.normalizeDeg360(Math.toDegrees(atan2(fx, fy)))
        val measuredOffset = SkyAstronomyMath.normalizeDeg180(compassAzimuthDeg - gameAzDeg)

        val weight = when {
            absElevDeg <= fullUpdateMaxAltDeg -> 1.0
            else -> ((freezeMinAltDeg - absElevDeg) / (freezeMinAltDeg - fullUpdateMaxAltDeg)).coerceIn(0.0, 1.0)
        }

        if (!initialized) {
            if (weight > 0.0) {
                yawOffsetDeg = measuredOffset
                initialized = true
            }
        } else {
            val delta = SkyAstronomyMath.normalizeDeg180(measuredOffset - yawOffsetDeg)
            val alpha = (baseAlpha * weight).coerceIn(0.0, 1.0)
            yawOffsetDeg = SkyAstronomyMath.normalizeDeg180(yawOffsetDeg + delta * alpha)
        }
        return yawOffsetDeg
    }

    /**
     * Posture-independent 3D yaw alignment using a Magnetic-North rotation matrix
     * [magneticRotationMatrix] (`TYPE_ROTATION_VECTOR` or `getRotationMatrix(gravity, mag)`) plus
     * optional [declinationDeg] (True North correction).
     *
     * Never depends on `PhonePosture` (flat vs upright), `displayRotation`, or Euler angles, so it
     * cannot jump 180° when tilting past 55° elevation. Still tapers between 60° and 70° and
     * strictly freezes once initialized at `>= 70°` elevation.
     */
    fun updateWithMagneticMatrix(
        gameRotationMatrix: DoubleArray,
        magneticRotationMatrix: DoubleArray?,
        declinationDeg: Double = 0.0,
    ): Double {
        if (gameRotationMatrix.size < 9) return yawOffsetDeg
        val fz = -gameRotationMatrix[8]
        val absElevDeg = abs(Math.toDegrees(asin(fz.coerceIn(-1.0, 1.0))))
        val safeDecl = if (declinationDeg.isFinite()) declinationDeg else 0.0

        if (absElevDeg >= freezeMinAltDeg) {
            isYawFrozen = true
            // If opened/resumed while already pointing straight up, lock initial yaw ONCE from
            // the full-rank 3D matrix difference, then remain strictly frozen above 70°.
            if (!initialized && magneticRotationMatrix != null) {
                val relYaw = SkyQuaternion.relativeYawClockwiseDeg(gameRotationMatrix, magneticRotationMatrix)
                if (relYaw != null) {
                    yawOffsetDeg = SkyAstronomyMath.normalizeDeg180(relYaw + safeDecl)
                    initialized = true
                }
            }
            return yawOffsetDeg
        }

        isYawFrozen = false
        if (magneticRotationMatrix == null) return yawOffsetDeg

        val relYaw = SkyQuaternion.relativeYawClockwiseDeg(gameRotationMatrix, magneticRotationMatrix)
            ?: return yawOffsetDeg
        val measuredOffset = SkyAstronomyMath.normalizeDeg180(relYaw + safeDecl)

        val weight = when {
            absElevDeg <= fullUpdateMaxAltDeg -> 1.0
            else -> ((freezeMinAltDeg - absElevDeg) / (freezeMinAltDeg - fullUpdateMaxAltDeg)).coerceIn(0.0, 1.0)
        }

        if (!initialized) {
            if (weight > 0.0) {
                yawOffsetDeg = measuredOffset
                initialized = true
            }
        } else {
            val delta = SkyAstronomyMath.normalizeDeg180(measuredOffset - yawOffsetDeg)
            val alpha = (baseAlpha * weight).coerceIn(0.0, 1.0)
            yawOffsetDeg = SkyAstronomyMath.normalizeDeg180(yawOffsetDeg + delta * alpha)
        }
        return yawOffsetDeg
    }

    companion object {
        const val DEFAULT_FULL_UPDATE_MAX_ALT_DEG = 60.0
        const val DEFAULT_FREEZE_MIN_ALT_DEG = 70.0
        const val DEFAULT_BASE_ALPHA = 0.04
    }
}

/**
 * Pure-Kotlin combined orientation pipeline: takes raw 3x3 rotation matrices from
 * `TYPE_GAME_ROTATION_VECTOR` (or `TYPE_ROTATION_VECTOR`), tracks True-North yaw alignment
 * (freezing above 70° elevation), applies the yaw offset as a world-Up quaternion rotation,
 * and smooths the result in quaternion space without Euler angles.
 */
class SkyOrientationPipeline(
    private val yawTracker: SkyYawAlignmentTracker = SkyYawAlignmentTracker(),
    private val smoother: SkyQuaternionSmoother = SkyQuaternionSmoother(),
) {
    data class Output(
        val worldQuaternion: SkyQuaternion,
        val displayAzimuthDeg: Double,
        val displayAltitudeDeg: Double,
        val displayRollDeg: Double,
        val yawOffsetDeg: Double,
        val isYawFrozen: Boolean,
    )

    fun reset() {
        yawTracker.reset()
        smoother.reset()
    }

    fun update(
        rawRotationMatrix: DoubleArray,
        compassAzimuthDeg: Double?,
        smoothing: HeadingSmoothing,
        displayRotation: Int = SkyDisplayRotation.ROTATION_0,
    ): Output = update3D(
        primaryRotationMatrix = rawRotationMatrix,
        primaryIsMagneticAligned = false,
        magneticReferenceMatrix = null,
        fallbackCompassAzimuthDeg = compassAzimuthDeg,
        declinationDeg = 0.0,
        smoothing = smoothing,
        displayRotation = displayRotation,
    )

    /**
     * Full 3D posture-independent orientation update:
     * - When [primaryIsMagneticAligned] is `false` (`TYPE_GAME_ROTATION_VECTOR`), prefers
     *   [magneticReferenceMatrix] (`R_mag * R_game^T`) + [declinationDeg] so yaw alignment never
     *   depends on posture-switching 2D compass headings; falls back to [fallbackCompassAzimuthDeg]
     *   only when no 3D magnetic matrix is available.
     * - When [primaryIsMagneticAligned] is `true` (`TYPE_ROTATION_VECTOR` or `getRotationMatrix`),
     *   the matrix is already aligned to Magnetic North, so only constant [declinationDeg] is
     *   applied (never double-corrected by a 2D heading).
     */
    fun update3D(
        primaryRotationMatrix: DoubleArray,
        primaryIsMagneticAligned: Boolean,
        magneticReferenceMatrix: DoubleArray?,
        fallbackCompassAzimuthDeg: Double?,
        declinationDeg: Double,
        smoothing: HeadingSmoothing,
        displayRotation: Int = SkyDisplayRotation.ROTATION_0,
    ): Output {
        val safeDecl = if (declinationDeg.isFinite()) declinationDeg else 0.0
        val yawOffset: Double
        val frozen: Boolean
        if (primaryIsMagneticAligned) {
            val fz = if (primaryRotationMatrix.size >= 9) -primaryRotationMatrix[8] else 0.0
            val absElevDeg = abs(Math.toDegrees(asin(fz.coerceIn(-1.0, 1.0))))
            yawOffset = safeDecl
            frozen = absElevDeg >= SkyYawAlignmentTracker.DEFAULT_FREEZE_MIN_ALT_DEG
        } else if (magneticReferenceMatrix != null) {
            yawOffset = yawTracker.updateWithMagneticMatrix(
                gameRotationMatrix = primaryRotationMatrix,
                magneticRotationMatrix = magneticReferenceMatrix,
                declinationDeg = safeDecl,
            )
            frozen = yawTracker.isYawFrozen
        } else {
            yawOffset = yawTracker.update(primaryRotationMatrix, fallbackCompassAzimuthDeg)
            frozen = yawTracker.isYawFrozen
        }

        val rawQuat = SkyQuaternion.fromRotationMatrix(primaryRotationMatrix)
        val alignedQuat = SkyQuaternion.fromYawClockwiseDeg(yawOffset) * rawQuat
        val smoothedQuat = smoother.update(alignedQuat, smoothing)

        val basis = smoothedQuat.toCameraBasisEnu(displayRotation)
        val displayAz = basis.displayAzimuthDeg()
        val displayAlt = basis.forward.elevationDeg()
        // Approximate screen roll relative to world up (purely informational for legacy callers)
        val displayRoll = Math.toDegrees(atan2(-basis.right.u, basis.up.u)).coerceIn(-180.0, 180.0)

        return Output(
            worldQuaternion = smoothedQuat,
            displayAzimuthDeg = displayAz,
            displayAltitudeDeg = displayAlt,
            displayRollDeg = displayRoll,
            yawOffsetDeg = yawOffset,
            isYawFrozen = frozen,
        )
    }
}

/**
 * Singularity-free manual (touch) camera state represented by a unit [forward] direction vector
 * and an orthogonal unit [up] vector in world ENU coordinates.
 *
 * Clamps elevation strictly to `[-90°, +90°]` and never recomputes the camera frame from an
 * azimuth angle near the poles, preventing flips when panning across or resting on the zenith.
 */
@Immutable
data class ManualSkyCameraState(
    val forward: EnuVec3,
    val up: EnuVec3,
) {
    val right: EnuVec3
        get() = forward.cross(up).normalized(EnuVec3.EAST)

    val elevationDeg: Double
        get() = forward.elevationDeg()

    val displayAzimuthDeg: Double
        get() = forward.displayAzimuthDeg()

    fun toBasisEnu(): SkyCameraBasisEnu {
        val f = forward.normalized(EnuVec3.NORTH)
        val uOrtho = (up - f * up.dot(f)).normalized(
            if (abs(f.u) < 0.99) EnuVec3.UP else EnuVec3(0.0, -1.0, 0.0),
        )
        val r = f.cross(uOrtho).normalized(EnuVec3.EAST)
        val u = r.cross(f).normalized(uOrtho)
        return SkyCameraBasisEnu(right = r, up = u, forward = f)
    }

    /**
     * Applies touch pan deltas (`deltaAzDeg` clockwise around world Up, `deltaAltDeg` pitch around
     * camera right axis) while clamping elevation strictly to `[-90°, +90°]` and preserving smooth
     * handoffs even if entered from a slightly over-zenith sensor orientation.
     */
    fun pan(deltaAzDeg: Double, deltaAltDeg: Double): ManualSkyCameraState {
        val basis = toBasisEnu()
        val curAlt = basis.forward.elevationDeg()
        val appliedAltDeg = if (basis.up.u >= -1e-6) {
            (curAlt + deltaAltDeg).coerceIn(-90.0, 90.0) - curAlt
        } else {
            // Entered from an over-zenith sensor pitch (screen slightly past vertical, up.u < 0):
            // positive deltaAltDeg tilts along +up (decreasing elevation), negative moves back toward zenith.
            if (deltaAltDeg > 0.0) {
                val maxDown = (curAlt + 90.0).coerceAtLeast(0.0)
                deltaAltDeg.coerceAtMost(maxDown)
            } else {
                deltaAltDeg
            }
        }
        val appliedAltRad = appliedAltDeg * SkyAstronomyMath.DEG_TO_RAD

        // 1. Pitch around camera right axis (smooth right through +-90 deg)
        val pitchedForward = basis.forward.rotateAroundAxis(basis.right, appliedAltRad)
        val pitchedUp = basis.up.rotateAroundAxis(basis.right, appliedAltRad)

        // 2. Yaw around World Up (+Z) — at the zenith this spins the view smoothly without flipping
        val yawedForward = pitchedForward.rotateYawClockwiseDeg(deltaAzDeg).normalized(pitchedForward)
        val yawedUpRaw = pitchedUp.rotateYawClockwiseDeg(deltaAzDeg)
        val yawedUp = (yawedUpRaw - yawedForward * yawedUpRaw.dot(yawedForward)).normalized(pitchedUp)

        return ManualSkyCameraState(forward = yawedForward, up = yawedUp)
    }

    companion object {
        fun fromAzAlt(azDeg: Double, altDeg: Double): ManualSkyCameraState {
            val clampedAlt = altDeg.coerceIn(-90.0, 90.0)
            val azRad = azDeg * SkyAstronomyMath.DEG_TO_RAD
            val altRad = clampedAlt * SkyAstronomyMath.DEG_TO_RAD
            val cAz = cos(azRad)
            val sAz = sin(azRad)
            val cAlt = cos(altRad)
            val sAlt = sin(altRad)

            val forward = EnuVec3(cAlt * sAz, cAlt * cAz, sAlt).normalized(EnuVec3.NORTH)
            val up = EnuVec3(-sAlt * sAz, -sAlt * cAz, cAlt).normalized(EnuVec3.UP)
            return ManualSkyCameraState(forward = forward, up = up)
        }

        fun fromBasis(basis: SkyCameraBasisEnu): ManualSkyCameraState =
            ManualSkyCameraState(forward = basis.forward, up = basis.up)
    }
}

/**
 * Pure geometry for the small screen-edge "N" pointer that shows the direction of True North
 * whenever North is off-screen (especially useful when pointing straight up near the zenith).
 */
@Immutable
data class NorthEdgeIndicator(
    val x: Float,
    val y: Float,
    val angleRad: Float,
    val visible: Boolean,
)

object SkyNorthEdgeMath {

    /**
     * Computes where a small "N" pointer should sit on the inset screen border so it always points
     * toward True North (`EnuVec3.NORTH`) in Look-Around mode.
     *
     * Returns `visible = false` when True North on the horizon is already comfortably inside the
     * visible viewport (where the horizon "N" cardinal label itself is shown).
     */
    fun computeNorthEdgeIndicator(
        basis: SkyCameraBasisEnu,
        fovDeg: Double,
        width: Float,
        height: Float,
        insetLeft: Float = 36f,
        insetTop: Float = 130f,
        insetRight: Float = 36f,
        insetBottom: Float = 160f,
    ): NorthEdgeIndicator {
        if (width <= 0f || height <= 0f) {
            return NorthEdgeIndicator(0f, 0f, 0f, false)
        }
        val cx = width * 0.5f
        val cy = height * 0.5f
        val left = insetLeft.coerceIn(16f, cx - 8f)
        val right = (width - insetRight).coerceIn(cx + 8f, width - 16f)
        val top = insetTop.coerceIn(16f, cy - 8f)
        val bottom = (height - insetBottom).coerceIn(cy + 8f, height - 16f)

        val nxCam = EnuVec3.NORTH.dot(basis.right)
        val nyCam = EnuVec3.NORTH.dot(basis.up)
        val nzCam = EnuVec3.NORTH.dot(basis.forward)

        // Check if North horizon is already clearly visible on screen
        if (nzCam > 0.0) {
            val clampedFov = fovDeg.coerceIn(10.0, 120.0)
            val halfFovRad = (clampedFov * 0.5) * SkyAstronomyMath.DEG_TO_RAD
            val denom = 2.0 * kotlin.math.tan(halfFovRad * 0.5)
            val halfSpan = min(width, height) * 0.5
            val scale = if (denom > 1e-6) halfSpan / denom else halfSpan
            val k = 2.0 / (1.0 + nzCam)
            val sx = (cx + nxCam * k * scale).toFloat()
            val sy = (cy - nyCam * k * scale).toFloat()
            if (sx in left..right && sy in top..bottom) {
                return NorthEdgeIndicator(sx, sy, 0f, false)
            }
        }

        // Direction in screen space (+x right, +y down)
        val rawDx = nxCam
        val rawDy = -nyCam
        val mag = hypot(rawDx, rawDy)
        val dirX: Double
        val dirY: Double
        if (mag > 1e-5) {
            dirX = rawDx / mag
            dirY = rawDy / mag
        } else {
            // Exact antipode (looking straight South at horizon): point toward top (via zenith)
            dirX = 0.0
            dirY = -1.0
        }

        // Ray-box intersection from (cx, cy) along (dirX, dirY) to inset rectangle
        var tMin = Double.POSITIVE_INFINITY
        if (dirX > 1e-6) tMin = min(tMin, (right - cx) / dirX)
        else if (dirX < -1e-6) tMin = min(tMin, (left - cx) / dirX)
        if (dirY > 1e-6) tMin = min(tMin, (bottom - cy) / dirY)
        else if (dirY < -1e-6) tMin = min(tMin, (top - cy) / dirY)

        if (!tMin.isFinite() || tMin <= 0.0) {
            return NorthEdgeIndicator(cx, top, (-Math.PI * 0.5).toFloat(), true)
        }
        val ex = (cx + dirX * tMin).toFloat().coerceIn(left, right)
        val ey = (cy + dirY * tMin).toFloat().coerceIn(top, bottom)
        val angleRad = atan2(dirY, dirX).toFloat()
        return NorthEdgeIndicator(x = ex, y = ey, angleRad = angleRad, visible = true)
    }
}
