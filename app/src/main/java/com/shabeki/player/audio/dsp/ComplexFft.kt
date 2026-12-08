package com.shabeki.player.audio.dsp

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * In-place complex FFT on split real/imaginary float arrays, for power-of-two sizes.
 *
 * Decimation in time after a bit-reversal permutation. The first stage (when the number of stages is odd) or
 * the first two stages (when it is even) have twiddle factors of 1 and -i, so they run without a single
 * multiplication. The remaining stages are fused in pairs (radix-2^2): each pass reads and writes every
 * element once instead of twice, and the second stage of a pair needs only a free rotation by -i for half of
 * its outputs. Twiddles are stored contiguously per pass, so the inner loop reads them in order. The result is
 * bit-identical to a plain radix-2 transform with the same float twiddles.
 *
 * Tables are built once in the constructor, so [forward] and [inverse] never allocate and are safe to call
 * from the audio thread. The instance holds no mutable state, so it can be shared as long as every caller owns
 * its buffers.
 */
class ComplexFft(val size: Int) {

    private val oddLevels: Boolean
    private val bitReverse: IntArray

    /** One entry per fused pass: the half-span `h` of its first stage, and where its twiddles start. */
    private val passSpan: IntArray
    private val passOffset: IntArray

    /** Twiddles of the first stage of a pass, `exp(-i*pi*j/h)`, and of the second, `exp(-i*pi*j/(2h))`. */
    private val w1Re: FloatArray
    private val w1Im: FloatArray
    private val w2Re: FloatArray
    private val w2Im: FloatArray

    init {
        require(size >= 2 && (size and (size - 1)) == 0) { "FFT size must be a power of two >= 2, was $size" }
        val levels = Integer.numberOfTrailingZeros(size)
        oddLevels = (levels and 1) == 1
        bitReverse = IntArray(size) { Integer.reverse(it) ushr (32 - levels) }

        val firstSpan = if (oddLevels) 2 else 4
        var passes = 0
        var total = 0
        var h = firstSpan
        while (h < size) {
            passes++
            total += h
            h *= 4
        }
        passSpan = IntArray(passes)
        passOffset = IntArray(passes)
        w1Re = FloatArray(total)
        w1Im = FloatArray(total)
        w2Re = FloatArray(total)
        w2Im = FloatArray(total)

        var pass = 0
        var offset = 0
        h = firstSpan
        while (h < size) {
            passSpan[pass] = h
            passOffset[pass] = offset
            for (j in 0 until h) {
                val a1 = PI * j / h
                val a2 = PI * j / (2.0 * h)
                w1Re[offset + j] = cos(a1).toFloat()
                w1Im[offset + j] = (-sin(a1)).toFloat()
                w2Re[offset + j] = cos(a2).toFloat()
                w2Im[offset + j] = (-sin(a2)).toFloat()
            }
            offset += h
            pass++
            h *= 4
        }
    }

    /** Forward DFT, `X[k] = sum_n x[n] * exp(-2*pi*i*k*n/N)`. Unscaled. */
    fun forward(re: FloatArray, im: FloatArray) {
        val n = size
        val rev = bitReverse
        for (i in 0 until n) {
            val j = rev[i]
            if (j > i) {
                val tr = re[i]; re[i] = re[j]; re[j] = tr
                val ti = im[i]; im[i] = im[j]; im[j] = ti
            }
        }

        if (oddLevels) {
            // One radix-2 stage with twiddle 1.
            var i = 0
            while (i < n) {
                val ar = re[i]
                val ai = im[i]
                val br = re[i + 1]
                val bi = im[i + 1]
                re[i] = ar + br
                im[i] = ai + bi
                re[i + 1] = ar - br
                im[i + 1] = ai - bi
                i += 2
            }
        } else {
            // Two radix-2 stages with twiddles 1 and -i, fused into one multiplication-free pass.
            var i = 0
            while (i < n) {
                val x0r = re[i]
                val x0i = im[i]
                val x1r = re[i + 1]
                val x1i = im[i + 1]
                val x2r = re[i + 2]
                val x2i = im[i + 2]
                val x3r = re[i + 3]
                val x3i = im[i + 3]
                val a0r = x0r + x1r
                val a0i = x0i + x1i
                val a1r = x0r - x1r
                val a1i = x0i - x1i
                val b0r = x2r + x3r
                val b0i = x2i + x3i
                val b1r = x2r - x3r
                val b1i = x2i - x3i
                re[i] = a0r + b0r
                im[i] = a0i + b0i
                re[i + 2] = a0r - b0r
                im[i + 2] = a0i - b0i
                re[i + 1] = a1r + b1i
                im[i + 1] = a1i - b1r
                re[i + 3] = a1r - b1i
                im[i + 3] = a1i + b1r
                i += 4
            }
        }

        for (pass in passSpan.indices) {
            val h = passSpan[pass]
            val offset = passOffset[pass]
            val span = h * 4
            var base = 0
            while (base < n) {
                for (j in 0 until h) {
                    val e0 = base + j
                    val e1 = e0 + h
                    val e2 = e1 + h
                    val e3 = e2 + h
                    val t1r = w1Re[offset + j]
                    val t1i = w1Im[offset + j]
                    val t2r = w2Re[offset + j]
                    val t2i = w2Im[offset + j]

                    // First stage of the pair: (e0, e1) and (e2, e3), twiddle t1.
                    val x1r = re[e1]
                    val x1i = im[e1]
                    val x3r = re[e3]
                    val x3i = im[e3]
                    val pr = x1r * t1r - x1i * t1i
                    val pi = x1r * t1i + x1i * t1r
                    val qr = x3r * t1r - x3i * t1i
                    val qi = x3r * t1i + x3i * t1r
                    val x0r = re[e0]
                    val x0i = im[e0]
                    val x2r = re[e2]
                    val x2i = im[e2]
                    val a0r = x0r + pr
                    val a0i = x0i + pi
                    val a1r = x0r - pr
                    val a1i = x0i - pi
                    val b0r = x2r + qr
                    val b0i = x2i + qi
                    val b1r = x2r - qr
                    val b1i = x2i - qi

                    // Second stage: (e0, e2) with twiddle t2, (e1, e3) with twiddle t2 * -i.
                    val vr = b0r * t2r - b0i * t2i
                    val vi = b0r * t2i + b0i * t2r
                    val wr = b1r * t2r - b1i * t2i
                    val wi = b1r * t2i + b1i * t2r
                    re[e0] = a0r + vr
                    im[e0] = a0i + vi
                    re[e2] = a0r - vr
                    im[e2] = a0i - vi
                    re[e1] = a1r + wi
                    im[e1] = a1i - wr
                    re[e3] = a1r - wi
                    im[e3] = a1i + wr
                }
                base += span
            }
        }
    }

    /**
     * Inverse DFT, `x[n] = sum_k X[k] * exp(+2*pi*i*k*n/N)`. Unscaled: the caller multiplies by `1 / N`.
     * Swapping the real and imaginary arrays turns the forward transform into the inverse.
     */
    fun inverse(re: FloatArray, im: FloatArray) {
        forward(im, re)
    }
}
