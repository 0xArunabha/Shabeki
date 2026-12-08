package com.shabeki.player.audio.dsp

import java.util.Arrays

/**
 * Uniform-partition overlap-save FFT convolver that mixes several mono sources into two outputs.
 *
 * Built for binaural rendering. Every source is transformed once per block, every (source, ear) pair owns
 * an impulse response cut into [blockSize]-tap partitions, and the products are summed in the frequency
 * domain, so only the two ear signals need an inverse transform. Pairs of real signals share one complex
 * FFT: two sources on the way in, both ears on the way out.
 *
 * Latency is exactly [blockSize] frames. [process] returns the convolution of everything pushed before the
 * previous block boundary, and zeros during the first block after construction or [reset]. The ring-out of
 * the responses is not emitted by the real input alone: to flush it at end of stream, push [flushFrames]
 * frames of silence per source and keep the output (the first [blockSize] output frames of a stream are the
 * initial latency, and the rest is the convolution, tail included).
 *
 * [process] allocates nothing. [setImpulse], [clearImpulse] and [reset] share scratch buffers with
 * [process], so call them from the same thread (the audio thread, at a safe point such as an engage dip)
 * or while the audio thread is stopped.
 *
 * Uniform partitioning suits short responses (HRIRs are a few partitions). Long room responses need a
 * second, larger-block stage and are out of scope here.
 */
class PartitionedConvolver(
    val blockSize: Int,
    val sourceCount: Int,
    val maxPartitions: Int
) {

    init {
        require(blockSize >= 2 && (blockSize and (blockSize - 1)) == 0) { "blockSize must be a power of two >= 2" }
        require(sourceCount >= 1) { "sourceCount must be >= 1" }
        require(maxPartitions >= 1) { "maxPartitions must be >= 1" }
    }

    /** Frames of delay between input and output. */
    val latencyFrames: Int get() = blockSize

    /**
     * Frames of silence to push per source after the last real frame so that the whole ring-out of the loaded
     * responses comes out: one block of latency plus one block per partition of the longest response.
     */
    val flushFrames: Int
        get() {
            var longest = 0
            for (s in 0 until sourceCount) {
                for (ear in 0 until EARS) longest = maxOf(longest, partitions[s][ear])
            }
            return blockSize * (longest + 1)
        }

    private val fftSize = blockSize * 2
    private val bins = blockSize + 1
    private val fft = ComplexFft(fftSize)
    private val invScale = 1f / fftSize

    /** Per source: previous block in [0, blockSize), current block in [blockSize, fftSize). */
    private val window = Array(sourceCount) { FloatArray(fftSize) }

    /**
     * Frequency-domain delay line, one flat array per component. The spectrum of source `s` in slot `j` starts
     * at `(s * maxPartitions + j) * bins`. The newest spectrum is at slot [newest], older ones at increasing
     * slots, wrapping.
     */
    private val delayRe = FloatArray(sourceCount * maxPartitions * bins)
    private val delayIm = FloatArray(sourceCount * maxPartitions * bins)

    /**
     * Partition spectra per ear, flat like the delay line: partition `p` of source `s` starts at
     * `(s * maxPartitions + p) * bins`. Everything past the loaded partitions is zero.
     */
    private val leftRe = FloatArray(sourceCount * maxPartitions * bins)
    private val leftIm = FloatArray(sourceCount * maxPartitions * bins)
    private val rightRe = FloatArray(sourceCount * maxPartitions * bins)
    private val rightIm = FloatArray(sourceCount * maxPartitions * bins)
    private val partitions = Array(sourceCount) { IntArray(EARS) }

    /** Per block: where each (source, partition) tap starts in the delay line and in the filter arrays. */
    private val tapDelay = IntArray(sourceCount * maxPartitions)
    private val tapFilter = IntArray(sourceCount * maxPartitions)

    private val scratchRe = FloatArray(fftSize)
    private val scratchIm = FloatArray(fftSize)
    private val blockOut = Array(EARS) { FloatArray(blockSize) }

    private var newest = 0
    private var fill = 0

    /** Number of partitions currently loaded for a (source, ear) pair. */
    fun partitionCount(source: Int, ear: Int): Int = partitions[source][ear]

    /**
     * Loads [length] taps of [impulse] (scaled by [gain]) for one (source, ear) pair. The tail past
     * `maxPartitions * blockSize` taps is rejected, not silently cut.
     */
    fun setImpulse(source: Int, ear: Int, impulse: FloatArray, length: Int = impulse.size, gain: Float = 1f) {
        require(source in 0 until sourceCount) { "source $source out of range" }
        require(ear in 0 until EARS) { "ear $ear out of range" }
        require(length in 0..impulse.size) { "length $length out of range" }
        val parts = (length + blockSize - 1) / blockSize
        require(parts <= maxPartitions) { "impulse needs $parts partitions, capacity is $maxPartitions" }

        val re = if (ear == 0) leftRe else rightRe
        val im = if (ear == 0) leftIm else rightIm
        val base = source * maxPartitions * bins
        Arrays.fill(re, base, base + maxPartitions * bins, 0f)
        Arrays.fill(im, base, base + maxPartitions * bins, 0f)
        for (p in 0 until parts) {
            val from = p * blockSize
            val count = minOf(blockSize, length - from)
            Arrays.fill(scratchRe, 0f)
            Arrays.fill(scratchIm, 0f)
            for (i in 0 until count) scratchRe[i] = impulse[from + i] * gain
            fft.forward(scratchRe, scratchIm)
            val offset = base + p * bins
            System.arraycopy(scratchRe, 0, re, offset, bins)
            System.arraycopy(scratchIm, 0, im, offset, bins)
        }
        partitions[source][ear] = parts
    }

    /** Makes a (source, ear) pair silent. */
    fun clearImpulse(source: Int, ear: Int) {
        require(source in 0 until sourceCount) { "source $source out of range" }
        require(ear in 0 until EARS) { "ear $ear out of range" }
        val re = if (ear == 0) leftRe else rightRe
        val im = if (ear == 0) leftIm else rightIm
        val base = source * maxPartitions * bins
        Arrays.fill(re, base, base + maxPartitions * bins, 0f)
        Arrays.fill(im, base, base + maxPartitions * bins, 0f)
        partitions[source][ear] = 0
    }

    /** Forgets all signal history. Loaded impulses stay. */
    fun reset() {
        for (s in 0 until sourceCount) Arrays.fill(window[s], 0f)
        Arrays.fill(delayRe, 0f)
        Arrays.fill(delayIm, 0f)
        for (e in 0 until EARS) Arrays.fill(blockOut[e], 0f)
        newest = 0
        fill = 0
    }

    /**
     * Convolves [frames] frames. Every array in [inputs] holds one source starting at index 0, and the
     * outputs are written from index 0. An output array may be the same array as an input.
     */
    fun process(inputs: Array<FloatArray>, outLeft: FloatArray, outRight: FloatArray, frames: Int) {
        var done = 0
        while (done < frames) {
            val n = minOf(frames - done, blockSize - fill)
            for (s in 0 until sourceCount) {
                System.arraycopy(inputs[s], done, window[s], blockSize + fill, n)
            }
            System.arraycopy(blockOut[0], fill, outLeft, done, n)
            System.arraycopy(blockOut[1], fill, outRight, done, n)
            fill += n
            done += n
            if (fill == blockSize) {
                computeBlock()
                fill = 0
            }
        }
    }

    private fun computeBlock() {
        newest = if (newest == 0) maxPartitions - 1 else newest - 1

        var s = 0
        while (s < sourceCount) {
            val paired = s + 1 < sourceCount
            System.arraycopy(window[s], 0, scratchRe, 0, fftSize)
            if (paired) {
                System.arraycopy(window[s + 1], 0, scratchIm, 0, fftSize)
            } else {
                Arrays.fill(scratchIm, 0f)
            }
            fft.forward(scratchRe, scratchIm)
            splitSpectra(s, if (paired) s + 1 else -1)
            s += 2
        }
        for (source in 0 until sourceCount) {
            System.arraycopy(window[source], blockSize, window[source], 0, blockSize)
        }

        accumulateAndPack()
        fft.inverse(scratchRe, scratchIm)
        val left = blockOut[0]
        val right = blockOut[1]
        for (i in 0 until blockSize) {
            // Overlap-save keeps the last blockSize samples, which are free of wrap-around.
            left[i] = scratchRe[blockSize + i] * invScale
            right[i] = scratchIm[blockSize + i] * invScale
        }
    }

    /**
     * Separates the spectra of two real signals that shared one complex FFT (`z = a + i*b`):
     * `A[k] = (Z[k] + conj(Z[N-k])) / 2` and `B[k] = (Z[k] - conj(Z[N-k])) / 2i`, and stores them in the
     * newest delay-line slot of sources [a] and [b]. A [b] of -1 means [a] had the transform to itself.
     */
    private fun splitSpectra(a: Int, b: Int) {
        val baseA = (a * maxPartitions + newest) * bins
        if (b < 0) {
            System.arraycopy(scratchRe, 0, delayRe, baseA, bins)
            System.arraycopy(scratchIm, 0, delayIm, baseA, bins)
            return
        }
        val baseB = (b * maxPartitions + newest) * bins
        val mask = fftSize - 1
        for (k in 0 until bins) {
            val m = (fftSize - k) and mask
            val zr = scratchRe[k]
            val zi = scratchIm[k]
            val cr = scratchRe[m]
            val ci = scratchIm[m]
            delayRe[baseA + k] = 0.5f * (zr + cr)
            delayIm[baseA + k] = 0.5f * (zi - ci)
            delayRe[baseB + k] = 0.5f * (zi + ci)
            delayIm[baseB + k] = 0.5f * (cr - zr)
        }
    }

    /**
     * Multiply-accumulates every (source, partition) tap against the delay line for both ears at once, bin by
     * bin, and packs the result as the spectrum of `L + i*R` for the single inverse transform. Two bins per
     * pass keep eight independent accumulators in flight; nothing is written until a bin is finished.
     */
    private fun accumulateAndPack() {
        var taps = 0
        for (s in 0 until sourceCount) {
            val count = maxOf(partitions[s][0], partitions[s][1])
            for (p in 0 until count) {
                var slot = newest + p
                if (slot >= maxPartitions) slot -= maxPartitions
                tapDelay[taps] = (s * maxPartitions + slot) * bins
                tapFilter[taps] = (s * maxPartitions + p) * bins
                taps++
            }
        }

        val xRe = delayRe
        val xIm = delayIm
        val lRe = leftRe
        val lIm = leftIm
        val rRe = rightRe
        val rIm = rightIm
        val xAt = tapDelay
        val hAt = tapFilter

        accumulateBin(0, taps)
        var k = 1
        while (k + 1 < blockSize) {
            var lr0 = 0f
            var li0 = 0f
            var rr0 = 0f
            var ri0 = 0f
            var lr1 = 0f
            var li1 = 0f
            var rr1 = 0f
            var ri1 = 0f
            var q = 0
            while (q < taps) {
                val xo = xAt[q] + k
                val ho = hAt[q] + k
                val ar = xRe[xo]
                val ai = xIm[xo]
                val ur = lRe[ho]
                val ui = lIm[ho]
                val vr = rRe[ho]
                val vi = rIm[ho]
                lr0 += ar * ur - ai * ui
                li0 += ar * ui + ai * ur
                rr0 += ar * vr - ai * vi
                ri0 += ar * vi + ai * vr
                val br = xRe[xo + 1]
                val bi = xIm[xo + 1]
                val wr = lRe[ho + 1]
                val wi = lIm[ho + 1]
                val zr = rRe[ho + 1]
                val zi = rIm[ho + 1]
                lr1 += br * wr - bi * wi
                li1 += br * wi + bi * wr
                rr1 += br * zr - bi * zi
                ri1 += br * zi + bi * zr
                q++
            }
            packBin(k, lr0, li0, rr0, ri0)
            packBin(k + 1, lr1, li1, rr1, ri1)
            k += 2
        }
        while (k <= blockSize) {
            accumulateBin(k, taps)
            k++
        }
    }

    /** Single-bin version of [accumulateAndPack]'s inner loop, for the bins the paired loop does not cover. */
    private fun accumulateBin(k: Int, taps: Int) {
        var lr = 0f
        var li = 0f
        var rr = 0f
        var ri = 0f
        var q = 0
        while (q < taps) {
            val xo = tapDelay[q] + k
            val ho = tapFilter[q] + k
            val ar = delayRe[xo]
            val ai = delayIm[xo]
            val ur = leftRe[ho]
            val ui = leftIm[ho]
            val vr = rightRe[ho]
            val vi = rightIm[ho]
            lr += ar * ur - ai * ui
            li += ar * ui + ai * ur
            rr += ar * vr - ai * vi
            ri += ar * vi + ai * vr
            q++
        }
        packBin(k, lr, li, rr, ri)
    }

    /**
     * Writes bin [k] of the ears' spectra `L = lr + i*li` and `R = rr + i*ri` into the inverse transform's
     * input as `L + i*R`, together with its Hermitian mirror `conj(L) + i*conj(R)` at `N - k`. Both ears come
     * out of one inverse FFT: the left ear in the real part and the right ear in the imaginary part.
     */
    private fun packBin(k: Int, lr: Float, li: Float, rr: Float, ri: Float) {
        if (k == 0 || k == blockSize) {
            // DC and Nyquist bins of a real signal are real: drop rounding noise so the ears cannot leak.
            scratchRe[k] = lr
            scratchIm[k] = rr
        } else {
            scratchRe[k] = lr - ri
            scratchIm[k] = li + rr
            scratchRe[fftSize - k] = lr + ri
            scratchIm[fftSize - k] = rr - li
        }
    }

    companion object {
        /** Output signals: left ear and right ear. */
        const val EARS = 2
    }
}
