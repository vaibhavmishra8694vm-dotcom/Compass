package com.compass.app.utils

import androidx.compose.runtime.Immutable
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * 2nd-order Butterworth biquad filter (Direct Form II Transposed) supporting High-Pass and
 * Low-Pass responses with dynamic sampling-rate coefficient updates and smooth first-sample
 * DC steady-state initialization.
 */
class ButterworthBiquad(
    private val isHighPass: Boolean,
    private var cutoffHz: Double,
    sampleRateHz: Double = 200.0,
) {
    private var lastSampleRateHz: Double = sampleRateHz.coerceIn(MIN_SAMPLE_RATE_HZ, MAX_SAMPLE_RATE_HZ)
    private var b0: Double = 1.0
    private var b1: Double = 0.0
    private var b2: Double = 0.0
    private var a1: Double = 0.0
    private var a2: Double = 0.0

    private var z1: Double = 0.0
    private var z2: Double = 0.0
    private var initialized: Boolean = false
    private var bypass: Boolean = false

    init {
        recomputeCoefficients(lastSampleRateHz)
    }

    fun configure(newCutoffHz: Double, sampleRateHz: Double, resetState: Boolean = false) {
        val clampedFs = sampleRateHz.coerceIn(MIN_SAMPLE_RATE_HZ, MAX_SAMPLE_RATE_HZ)
        val cutoffChanged = abs(newCutoffHz - cutoffHz) > CUTOFF_CHANGE_EPSILON
        val fsChangedSignificantly = abs(clampedFs - lastSampleRateHz) / lastSampleRateHz > FS_CHANGE_RATIO
        if (cutoffChanged || fsChangedSignificantly) {
            cutoffHz = newCutoffHz
            lastSampleRateHz = clampedFs
            recomputeCoefficients(clampedFs)
        }
        if (resetState) {
            reset()
        }
    }

    fun reset() {
        z1 = 0.0
        z2 = 0.0
        initialized = false
    }

    fun process(input: Double): Double {
        if (!input.isFinite()) return 0.0
        if (bypass) return input

        if (!initialized) {
            initialized = true
            if (isHighPass) {
                z1 = -b0 * input
                z2 = b2 * input
            } else {
                z1 = (1.0 - b0) * input
                z2 = (b2 - a2) * input
            }
        }

        val y = b0 * input + z1
        z1 = b1 * input - a1 * y + z2
        z2 = b2 * input - a2 * y
        return y
    }

    private fun recomputeCoefficients(fs: Double) {
        val nyquistLimit = NYQUIST_SAFE_FRACTION * fs
        if (!isHighPass && cutoffHz >= nyquistLimit) {
            bypass = true
            b0 = 1.0
            b1 = 0.0
            b2 = 0.0
            a1 = 0.0
            a2 = 0.0
            return
        }
        bypass = false
        val safeFc = cutoffHz.coerceIn(MIN_CUTOFF_HZ, nyquistLimit)
        val w0 = 2.0 * PI * safeFc / fs
        val cosW0 = cos(w0)
        val sinW0 = sin(w0)
        val alpha = sinW0 / SQRT_2

        val rawB0: Double
        val rawB1: Double
        val rawB2: Double
        if (isHighPass) {
            rawB0 = (1.0 + cosW0) * 0.5
            rawB1 = -(1.0 + cosW0)
            rawB2 = (1.0 + cosW0) * 0.5
        } else {
            rawB0 = (1.0 - cosW0) * 0.5
            rawB1 = 1.0 - cosW0
            rawB2 = (1.0 - cosW0) * 0.5
        }
        val a0 = 1.0 + alpha
        b0 = rawB0 / a0
        b1 = rawB1 / a0
        b2 = rawB2 / a0
        a1 = (-2.0 * cosW0) / a0
        a2 = (1.0 - alpha) / a0
    }

    private companion object {
        val SQRT_2 = sqrt(2.0)
        const val MIN_SAMPLE_RATE_HZ = 10.0
        const val MAX_SAMPLE_RATE_HZ = 2000.0
        const val MIN_CUTOFF_HZ = 0.05
        const val NYQUIST_SAFE_FRACTION = 0.45
        const val CUTOFF_CHANGE_EPSILON = 1e-6
        const val FS_CHANGE_RATIO = 0.02
    }
}

/**
 * Pure Kotlin in-place Radix-2 Cooley-Tukey Fast Fourier Transform (power-of-two length).
 */
fun computeRadix2Fft(real: DoubleArray, imag: DoubleArray) {
    val n = real.size
    require(n == imag.size && n > 0 && (n and (n - 1)) == 0) {
        "FFT size must be a positive power of two (got $n)"
    }

    var j = 0
    for (i in 1 until n) {
        var bit = n shr 1
        while (j and bit != 0) {
            j = j xor bit
            bit = bit shr 1
        }
        j = j xor bit
        if (i < j) {
            val tmpR = real[i]
            real[i] = real[j]
            real[j] = tmpR
            val tmpI = imag[i]
            imag[i] = imag[j]
            imag[j] = tmpI
        }
    }

    var len = 2
    while (len <= n) {
        val halfLen = len shr 1
        val ang = -2.0 * PI / len.toDouble()
        val wStepReal = cos(ang)
        val wStepImag = sin(ang)
        var i = 0
        while (i < n) {
            var wReal = 1.0
            var wImag = 0.0
            for (k in 0 until halfLen) {
                val uReal = real[i + k]
                val uImag = imag[i + k]
                val vIdx = i + k + halfLen
                val vReal = real[vIdx] * wReal - imag[vIdx] * wImag
                val vImag = real[vIdx] * wImag + imag[vIdx] * wReal

                real[i + k] = uReal + vReal
                imag[i + k] = uImag + vImag
                real[vIdx] = uReal - vReal
                imag[vIdx] = uImag - vImag

                val nextWReal = wReal * wStepReal - wImag * wStepImag
                wImag = wReal * wStepImag + wImag * wStepReal
                wReal = nextWReal
            }
            i += len
        }
        len = len shl 1
    }
}

@Immutable
data class FftAnalysisResult(
    val dominantFrequencyHz: Float,
    val rmsVelocityMmPerSec: Float,
    val spectrum: List<FftBin>,
)

/**
 * Computes a rotation-invariant 3-axis combined power spectrum using a periodic Hann window
 * and Radix-2 FFT on each signed axis `(ax, ay, az)` so that vector magnitude rectification
 * never doubles the fundamental frequency.
 *
 * Also computes parabolic-interpolated [FftAnalysisResult.dominantFrequencyHz] and
 * Parseval frequency-domain integrated [FftAnalysisResult.rmsVelocityMmPerSec] (ISO 10816 / 20816).
 */
fun computeCombinedAxisSpectrum(
    ax: DoubleArray,
    ay: DoubleArray,
    az: DoubleArray,
    sampleRateHz: Double,
    minFreqHz: Double,
    maxFreqHz: Double = sampleRateHz * 0.5,
): FftAnalysisResult {
    val n = ax.size
    if (n < 16 || (n and (n - 1)) != 0 || ay.size != n || az.size != n || sampleRateHz <= 0.0) {
        return FftAnalysisResult(0f, 0f, emptyList())
    }

    val rx = DoubleArray(n)
    val ix = DoubleArray(n)
    val ry = DoubleArray(n)
    val iy = DoubleArray(n)
    val rz = DoubleArray(n)
    val iz = DoubleArray(n)

    var sumW = 0.0
    var sumW2 = 0.0
    for (i in 0 until n) {
        val w = 0.5 * (1.0 - cos(2.0 * PI * i.toDouble() / n.toDouble()))
        sumW += w
        sumW2 += w * w
        rx[i] = ax[i] * w
        ry[i] = ay[i] * w
        rz[i] = az[i] * w
    }

    computeRadix2Fft(rx, ix)
    computeRadix2Fft(ry, iy)
    computeRadix2Fft(rz, iz)

    val halfN = n / 2
    val binWidthHz = sampleRateHz / n.toDouble()
    val ampScale = 2.0 / sumW
    val parsevalRmsScale = 2.0 / (n.toDouble() * sumW2)

    val amplitudes = DoubleArray(halfN + 1)
    val bins = ArrayList<FftBin>(halfN)
    var bestBin = -1
    var bestAmp = 0.0
    var sumVelRmsSq = 0.0

    for (k in 1 until halfN) {
        val freq = k * binWidthHz
        val powerRaw = (rx[k] * rx[k] + ix[k] * ix[k]) +
            (ry[k] * ry[k] + iy[k] * iy[k]) +
            (rz[k] * rz[k] + iz[k] * iz[k])
        val ampPeak = sqrt(powerRaw) * ampScale
        amplitudes[k] = ampPeak

        if (freq >= minFreqHz && freq <= maxFreqHz) {
            bins.add(FftBin(frequencyHz = freq.toFloat(), amplitudeMps2 = ampPeak.toFloat()))
            if (ampPeak > bestAmp) {
                bestAmp = ampPeak
                bestBin = k
            }
            val aRmsSq = powerRaw * parsevalRmsScale
            val omega = 2.0 * PI * freq
            sumVelRmsSq += aRmsSq / (omega * omega)
        }
    }

    val dominantHz = if (bestBin in 1 until halfN && bestAmp > DOMINANT_MIN_AMPLITUDE_MPS2) {
        val left = amplitudes[bestBin - 1]
        val center = amplitudes[bestBin]
        val right = amplitudes[bestBin + 1]
        val delta = if (left > 1e-9 && center > 1e-9 && right > 1e-9) {
            val l = ln(left)
            val c = ln(center)
            val r = ln(right)
            val denom = l - 2.0 * c + r
            if (abs(denom) > 1e-9) (0.5 * (l - r) / denom).coerceIn(-0.5, 0.5) else 0.0
        } else {
            0.0
        }
        ((bestBin + delta) * binWidthHz).toFloat().coerceAtLeast(0f)
    } else {
        0f
    }

    val rmsVelMmPerSec = (sqrt(sumVelRmsSq) * 1000.0).toFloat()
    return FftAnalysisResult(
        dominantFrequencyHz = dominantHz,
        rmsVelocityMmPerSec = if (rmsVelMmPerSec.isFinite()) rmsVelMmPerSec else 0f,
        spectrum = bins,
    )
}

private const val DOMINANT_MIN_AMPLITUDE_MPS2 = 0.002
