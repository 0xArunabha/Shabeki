package com.shabeki.player.audio.dsp

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * The binaural stage of the 3D Surround headphone render: five virtual speakers (a centre, a front
 * pair whose angle follows the Width control, and a rear pair at 110 degrees) heard through the
 * baked head-related filters in [HrtfTables].
 *
 * The stage is left/right symmetric, so each pair needs only two filters, one on the sum of its two
 * feeds and one on their difference: the left ear hears `(sum + difference) / 2` and the right ear
 * `(sum - difference) / 2`, plus the centre. That is five filters per frame instead of nine. Every
 * filter is minimum phase for the near ear, so nothing is delayed; the far ear's delay is inside the
 * difference and sum taps.
 *
 * The tables are made at 44.1 kHz. [configure] resamples them (windowed sinc, low-passed when the
 * stream is slower) to the stream's rate and keeps their DC gain. Nothing allocates after
 * construction, and [process] is meant to run on the audio thread only.
 */
internal class HeadphoneHrtf {

    private val centre = FloatArray(CAPACITY)
    private val frontSum = Array(HrtfTables.FRONT_SUM.size) { FloatArray(CAPACITY) }
    private val frontDiff = Array(HrtfTables.FRONT_DIFF.size) { FloatArray(CAPACITY) }
    private val rearSum = FloatArray(CAPACITY)
    private val rearDiff = FloatArray(CAPACITY)
    private val liveFrontSum = FloatArray(CAPACITY)
    private val liveFrontDiff = FloatArray(CAPACITY)

    private var lenCentre = 0
    private var lenFront = 0
    private var lenRear = 0
    private var blendPosition = Float.NaN

    // Each history is written twice, at w and at w + RING, so a filter reads one contiguous run.
    private val histCentre = FloatArray(2 * RING)
    private val histFrontSum = FloatArray(2 * RING)
    private val histFrontDiff = FloatArray(2 * RING)
    private val histRearSum = FloatArray(2 * RING)
    private val histRearDiff = FloatArray(2 * RING)
    private var w = 0

    /** Left ear output of the last [process] call. */
    var outL = 0f
        private set

    /** Right ear output of the last [process] call. */
    var outR = 0f
        private set

    /** Fills the filters for [rateHz]. Not for the audio thread's hot path: it runs once per rate. */
    fun configure(rateHz: Int) {
        lenCentre = resample(HrtfTables.CENTRE, centre, rateHz)
        for (i in frontSum.indices) {
            lenFront = resample(HrtfTables.FRONT_SUM[i], frontSum[i], rateHz)
            resample(HrtfTables.FRONT_DIFF[i], frontDiff[i], rateHz)
        }
        lenRear = resample(HrtfTables.REAR_SUM, rearSum, rateHz)
        resample(HrtfTables.REAR_DIFF, rearDiff, rateHz)
        blendPosition = Float.NaN
        reset()
    }

    /**
     * Moves the front pair to the angle for [width] (0..1: the narrowest to the widest set) by
     * blending the two nearest tables. Cheap enough to call every block; it only works when the
     * position changed.
     */
    fun setWidth(width: Float) {
        val sets = frontSum.size
        val u = width.coerceIn(0f, 1f) * (sets - 1)
        if (u == blendPosition) return
        blendPosition = u
        val j = min(u.toInt(), sets - 2)
        val a = u - j
        val s0 = frontSum[j]
        val s1 = frontSum[j + 1]
        val d0 = frontDiff[j]
        val d1 = frontDiff[j + 1]
        for (k in 0 until lenFront) {
            liveFrontSum[k] = s0[k] + a * (s1[k] - s0[k])
            liveFrontDiff[k] = d0[k] + a * (d1[k] - d0[k])
        }
    }

    fun reset() {
        histCentre.fill(0f)
        histFrontSum.fill(0f)
        histFrontDiff.fill(0f)
        histRearSum.fill(0f)
        histRearDiff.fill(0f)
        w = 0
        outL = 0f
        outR = 0f
    }

    /** Renders one frame of the five virtual speakers; read the result from [outL] and [outR]. */
    fun process(centreIn: Float, frontL: Float, frontR: Float, rearL: Float, rearR: Float) {
        w = (w + 1) and RING_MASK
        val base = w + RING
        histCentre[w] = centreIn
        histCentre[base] = centreIn
        val fs = frontL + frontR
        val fd = frontL - frontR
        val rs = rearL + rearR
        val rd = rearL - rearR
        histFrontSum[w] = fs
        histFrontSum[base] = fs
        histFrontDiff[w] = fd
        histFrontDiff[base] = fd
        histRearSum[w] = rs
        histRearSum[base] = rs
        histRearDiff[w] = rd
        histRearDiff[base] = rd

        val yc = dot(centre, lenCentre, histCentre, base)
        val sum = dot(liveFrontSum, lenFront, histFrontSum, base) + dot(rearSum, lenRear, histRearSum, base)
        val dif = dot(liveFrontDiff, lenFront, histFrontDiff, base) + dot(rearDiff, lenRear, histRearDiff, base)
        outL = yc + 0.5f * (sum + dif)
        outR = yc + 0.5f * (sum - dif)
    }

    companion object {
        /** Highest stream rate the stage runs at; above it the caller uses its lighter render. */
        const val MAX_RATE_HZ = 100_000

        // Longest resampled table: 80 source taps at MAX_RATE_HZ is 181, plus the kernel's edge.
        private const val CAPACITY = 192
        private const val RING = 256
        private const val RING_MASK = RING - 1
        private const val KERNEL_HALF_WIDTH = 8.0

        /** Dot product of [h] with the newest [n] history samples, newest first. */
        private fun dot(h: FloatArray, n: Int, x: FloatArray, base: Int): Float {
            var a0 = 0f
            var a1 = 0f
            var a2 = 0f
            var a3 = 0f
            var k = 0
            val n4 = n and 3.inv()
            while (k < n4) {
                a0 += h[k] * x[base - k]
                a1 += h[k + 1] * x[base - k - 1]
                a2 += h[k + 2] * x[base - k - 2]
                a3 += h[k + 3] * x[base - k - 3]
                k += 4
            }
            while (k < n) {
                a0 += h[k] * x[base - k]
                k++
            }
            return (a0 + a1) + (a2 + a3)
        }

        /**
         * Band-limited resampling of a causal impulse response from [HrtfTables.RATE_HZ] to [rate].
         * The scale keeps the DC gain, and a slower target low-passes at its own Nyquist. Pre-zero
         * lobes of the symmetric sinc kernel are folded onto tap 0 so causal filters starting at
         * index 0 preserve their onset energy and DC sum without adding latency. Returns the number
         * of taps written to [dst]; the rest of [dst] is cleared.
         */
        internal fun resample(src: FloatArray, dst: FloatArray, rate: Int): Int {
            val ratio = rate.toDouble() / HrtfTables.RATE_HZ
            val n = min(dst.size, ceil((src.size - 1) * ratio).toInt() + 1)
            val cutoff = min(1.0, ratio)
            val half = KERNEL_HALF_WIDTH / cutoff
            val scale = cutoff / ratio
            var d0 = 0.0
            val jMin = -ceil(half * ratio).toInt() - 1
            for (j in jMin until n) {
                val t = j / ratio
                val k0 = max(0, ceil(t - half).toInt())
                val k1 = min(src.size - 1, floor(t + half).toInt())
                var acc = 0.0
                for (k in k0..k1) {
                    val x = t - k
                    val arg = PI * cutoff * x
                    val sinc = if (abs(arg) < 1e-9) 1.0 else sin(arg) / arg
                    acc += src[k] * sinc * (0.5 * (1.0 + cos(PI * x / half)))
                }
                val v = acc * scale
                if (j <= 0) {
                    d0 += v
                } else {
                    dst[j] = v.toFloat()
                }
            }
            if (n > 0) dst[0] = d0.toFloat()
            for (j in n until dst.size) dst[j] = 0f
            return n
        }
    }
}
