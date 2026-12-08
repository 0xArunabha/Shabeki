package com.shabeki.player

import com.shabeki.player.audio.dsp.ComplexFft
import com.shabeki.player.audio.dsp.PartitionedConvolver
import java.lang.management.ManagementFactory
import java.util.Random
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ConvolutionTest {

    private val block = 128

    // ---- FFT -----------------------------------------------------------------------------------

    @Test
    fun fftMatchesNaiveDft() {
        // Odd and even numbers of stages take different first passes, so cover both.
        for (n in intArrayOf(2, 4, 8, 16, 32, 64, 128, 256, 512)) {
            val rnd = Random(n.toLong())
            val re = FloatArray(n) { rnd.nextFloat() * 2f - 1f }
            val im = FloatArray(n) { rnd.nextFloat() * 2f - 1f }
            val expectedRe = DoubleArray(n)
            val expectedIm = DoubleArray(n)
            for (k in 0 until n) {
                var sr = 0.0
                var si = 0.0
                for (t in 0 until n) {
                    val angle = -2.0 * PI * ((k.toLong() * t) % n) / n
                    sr += re[t] * cos(angle) - im[t] * sin(angle)
                    si += re[t] * sin(angle) + im[t] * cos(angle)
                }
                expectedRe[k] = sr
                expectedIm[k] = si
            }
            ComplexFft(n).forward(re, im)
            var worst = 0.0
            for (k in 0 until n) {
                worst = max(worst, abs(re[k] - expectedRe[k]))
                worst = max(worst, abs(im[k] - expectedIm[k]))
            }
            assertTrue("n=$n error $worst", worst < 2e-4)
        }
    }

    @Test
    fun fftInverseRoundTrips() {
        for (n in intArrayOf(2, 8, 64, 512, 1024)) {
            val rnd = Random(7)
            val re = FloatArray(n) { rnd.nextFloat() * 2f - 1f }
            val im = FloatArray(n) { rnd.nextFloat() * 2f - 1f }
            val origRe = re.copyOf()
            val origIm = im.copyOf()
            val fft = ComplexFft(n)
            fft.forward(re, im)
            fft.inverse(re, im)
            for (i in 0 until n) {
                assertEquals("n=$n re[$i]", origRe[i], re[i] / n, 1e-5f)
                assertEquals("n=$n im[$i]", origIm[i], im[i] / n, 1e-5f)
            }
        }
    }

    @Test
    fun fftRejectsSizesThatAreNotPowersOfTwo() {
        for (n in intArrayOf(0, 1, 3, 6, 100)) {
            var rejected = false
            try {
                ComplexFft(n)
            } catch (_: IllegalArgumentException) {
                rejected = true
            }
            assertTrue("size $n accepted", rejected)
        }
    }

    // ---- Convolver -----------------------------------------------------------------------------

    @Test
    fun matchesDirectConvolutionForEverySourceCountAndLength() {
        for (sources in intArrayOf(1, 2, 3, 5)) {
            for (taps in intArrayOf(1, block - 1, block, block + 1, 5 * block + 3)) {
                val parts = (taps + block - 1) / block
                assertMatchesDirect(sources, taps, parts, intArrayOf(512))
            }
        }
    }

    @Test
    fun spareDelayLineSlotsDoNotChangeTheOutput() {
        // Capacity sized once for the longest response, fewer partitions loaded: what happens when the sample
        // rate, and with it the response length, changes between tracks. The delay line must wrap at its
        // capacity, not at the number of partitions in use, and be streamed past one full lap.
        for (sources in intArrayOf(2, 3, 5)) {
            for (taps in intArrayOf(1, block + 1, 3 * block)) {
                val parts = (taps + block - 1) / block
                assertMatchesDirect(sources, taps, parts + 3, intArrayOf(100, 333, 7))
            }
        }
    }

    @Test
    fun earsMayHaveDifferentLengths() {
        val rnd = Random(23)
        val longIr = FloatArray(300) { rnd.nextFloat() - 0.5f }
        val shortIr = FloatArray(40) { rnd.nextFloat() - 0.5f }
        for (swap in intArrayOf(0, 1)) {
            val conv = PartitionedConvolver(block, 1, 4)
            conv.setImpulse(0, swap, longIr)
            conv.setImpulse(0, 1 - swap, shortIr)
            val total = 3000
            val x = FloatArray(total) { rnd.nextFloat() * 2f - 1f }
            val (left, right) = run(conv, arrayOf(x), intArrayOf(200))
            val expectedLong = direct(x, longIr, total)
            val expectedShort = direct(x, shortIr, total)
            val actualLong = if (swap == 0) left else right
            val actualShort = if (swap == 0) right else left
            for (i in 0 until total - block) {
                assertEquals("long ear, frame $i", expectedLong[i].toFloat(), actualLong[i + block], 3e-5f * 8f)
                assertEquals("short ear, frame $i", expectedShort[i].toFloat(), actualShort[i + block], 3e-5f * 8f)
            }
        }
    }

    @Test
    fun impulseInGivesImpulseResponseOutAfterTheLatency() {
        val rnd = Random(99)
        val taps = 3 * block + 10
        val ir = FloatArray(taps) { rnd.nextFloat() - 0.5f }
        val conv = PartitionedConvolver(block, 1, 4)
        conv.setImpulse(0, 0, ir)
        conv.setImpulse(0, 1, ir, gain = 0.5f)
        val input = FloatArray(2000)
        input[0] = 1f
        val (left, right) = run(conv, arrayOf(input), intArrayOf(300))
        for (m in 0 until taps) {
            assertEquals("left tap $m", ir[m], left[block + m], 1e-5f)
            assertEquals("right tap $m", ir[m] * 0.5f, right[block + m], 1e-5f)
        }
        assertEquals(0f, left[block + taps + 5], 1e-5f)
        assertEquals(0f, left[block - 1], 0f)
    }

    @Test
    fun chunkSizeDoesNotChangeTheOutput() {
        val rnd = Random(5)
        val taps = 2 * block + 17
        val irs = Array(3) { Array(2) { FloatArray(taps) { rnd.nextFloat() - 0.5f } } }
        val total = 4000
        val inputs = Array(3) { FloatArray(total) { rnd.nextFloat() * 2f - 1f } }

        fun render(chunks: IntArray): Pair<FloatArray, FloatArray> {
            val conv = PartitionedConvolver(block, 3, 3)
            for (s in 0 until 3) for (e in 0 until 2) conv.setImpulse(s, e, irs[s][e])
            return run(conv, inputs, chunks)
        }

        val (refL, refR) = render(intArrayOf(total))
        for (chunks in listOf(intArrayOf(1), intArrayOf(7), intArrayOf(block), intArrayOf(block + 1), intArrayOf(1000, 3, 64))) {
            val (l, r) = render(chunks)
            assertArrayEquals("left, chunks ${chunks.toList()}", refL, l, 0f)
            assertArrayEquals("right, chunks ${chunks.toList()}", refR, r, 0f)
        }
    }

    @Test
    fun zeroFramesLeavesTheStreamUntouched() {
        val rnd = Random(13)
        val ir = FloatArray(200) { rnd.nextFloat() - 0.5f }
        val total = 2000
        val inputs = Array(2) { FloatArray(total) { rnd.nextFloat() * 2f - 1f } }

        fun render(withEmptyCalls: Boolean): Pair<FloatArray, FloatArray> {
            val conv = PartitionedConvolver(block, 2, 2)
            for (s in 0 until 2) for (e in 0 until 2) conv.setImpulse(s, e, ir)
            val left = FloatArray(total)
            val right = FloatArray(total)
            var done = 0
            while (done < total) {
                if (withEmptyCalls) conv.process(Array(2) { FloatArray(0) }, FloatArray(0), FloatArray(0), 0)
                val n = minOf(97, total - done)
                val l = FloatArray(n)
                val r = FloatArray(n)
                conv.process(Array(2) { s -> inputs[s].copyOfRange(done, done + n) }, l, r, n)
                System.arraycopy(l, 0, left, done, n)
                System.arraycopy(r, 0, right, done, n)
                done += n
            }
            return left to right
        }

        val (plainL, plainR) = render(false)
        val (emptyL, emptyR) = render(true)
        assertArrayEquals(plainL, emptyL, 0f)
        assertArrayEquals(plainR, emptyR, 0f)
    }

    @Test
    fun outputMayBeTheSameArrayAsAnInput() {
        val rnd = Random(31)
        val ir = FloatArray(200) { rnd.nextFloat() - 0.5f }
        val total = 1500
        val inputs = Array(2) { FloatArray(total) { rnd.nextFloat() * 2f - 1f } }

        val reference = PartitionedConvolver(block, 2, 2)
        for (s in 0 until 2) for (e in 0 until 2) reference.setImpulse(s, e, ir)
        val (refL, refR) = run(reference, inputs, intArrayOf(300))

        val aliased = PartitionedConvolver(block, 2, 2)
        for (s in 0 until 2) for (e in 0 until 2) aliased.setImpulse(s, e, ir)
        val left = FloatArray(total)
        val right = FloatArray(total)
        var done = 0
        while (done < total) {
            val n = minOf(300, total - done)
            val a = inputs[0].copyOfRange(done, done + n)
            val b = inputs[1].copyOfRange(done, done + n)
            // Left output overwrites source 0 and right output overwrites source 1.
            aliased.process(arrayOf(a, b), a, b, n)
            System.arraycopy(a, 0, left, done, n)
            System.arraycopy(b, 0, right, done, n)
            done += n
        }
        assertArrayEquals(refL, left, 0f)
        assertArrayEquals(refR, right, 0f)
    }

    @Test
    fun reloadingAShorterImpulseMidStreamLeavesNoTailOfTheOldOne() {
        val rnd = Random(17)
        val longIr = FloatArray(4 * block) { rnd.nextFloat() - 0.5f }
        val shortIr = FloatArray(block / 2) { rnd.nextFloat() - 0.5f }
        val conv = PartitionedConvolver(block, 1, 4)
        conv.setImpulse(0, 0, longIr)
        conv.setImpulse(0, 1, longIr)
        val total = 14 * block
        val x = FloatArray(total) { rnd.nextFloat() * 2f - 1f }
        val left = FloatArray(total)
        val right = FloatArray(total)

        val reloadAt = 7 * block
        feed(conv, x, left, right, 0, reloadAt)
        conv.setImpulse(0, 0, shortIr)
        conv.setImpulse(0, 1, shortIr)
        feed(conv, x, left, right, reloadAt, total)

        // Spectra of the input history are kept, not outputs, so the first block computed after the reload
        // already equals the short response applied to everything that came before.
        val expected = direct(x, shortIr, total)
        for (i in reloadAt until total - block) {
            assertEquals("left frame $i", expected[i].toFloat(), left[i + block], 3e-5f * 4f)
            assertEquals("right frame $i", expected[i].toFloat(), right[i + block], 3e-5f * 4f)
        }
    }

    @Test
    fun flushFramesDrainsTheWholeRingOut() {
        val rnd = Random(41)
        val taps = 348
        val ir = FloatArray(taps) { rnd.nextFloat() - 0.5f }
        val conv = PartitionedConvolver(block, 1, 5)
        assertEquals("nothing loaded: only the latency", block, conv.flushFrames)
        conv.setImpulse(0, 0, ir)
        conv.setImpulse(0, 1, ir)
        assertEquals(block * (3 + 1), conv.flushFrames)

        val real = 1000
        val x = FloatArray(real + conv.flushFrames) { if (it < real) rnd.nextFloat() * 2f - 1f else 0f }
        val (left, _) = run(conv, arrayOf(x), intArrayOf(512))
        val expected = direct(x, ir, x.size)
        for (i in 0 until real + taps - 1) {
            assertEquals("frame $i", expected[i].toFloat(), left[i + block], 3e-5f * 8f)
        }
        // Past the last tap of the ring-out nothing but rounding noise remains.
        for (i in real + taps - 1 until x.size - block) {
            assertEquals("frame $i after the tail", 0f, left[i + block], 1e-5f)
        }
    }

    @Test
    fun resetForgetsHistoryButKeepsImpulses() {
        val rnd = Random(11)
        val ir = FloatArray(200) { rnd.nextFloat() - 0.5f }
        val conv = PartitionedConvolver(block, 2, 2)
        for (s in 0 until 2) for (e in 0 until 2) conv.setImpulse(s, e, ir)

        run(conv, Array(2) { FloatArray(1000) { rnd.nextFloat() * 2f - 1f } }, intArrayOf(256))
        conv.reset()

        val (silentL, silentR) = run(conv, Array(2) { FloatArray(4 * block) }, intArrayOf(100))
        assertTrue("left not silent after reset", silentL.all { it == 0f })
        assertTrue("right not silent after reset", silentR.all { it == 0f })

        conv.reset()
        val impulse = FloatArray(1000)
        impulse[0] = 1f
        val (l, _) = run(conv, arrayOf(impulse, FloatArray(1000)), intArrayOf(256))
        for (m in 0 until ir.size) assertEquals("tap $m", ir[m], l[block + m], 1e-5f)
    }

    @Test
    fun clearedImpulseIsSilent() {
        // One partition, and three partitions on the other ear: the cleared ear must not borrow its
        // neighbour's length or leave old spectra behind.
        for (taps in intArrayOf(1, 3 * block - 5)) {
            for (cleared in intArrayOf(0, 1)) {
                val rnd = Random(taps.toLong())
                val ir = FloatArray(taps) { rnd.nextFloat() - 0.5f }
                val conv = PartitionedConvolver(block, 1, 3)
                conv.setImpulse(0, 0, ir)
                conv.setImpulse(0, 1, ir)
                conv.clearImpulse(0, cleared)
                assertEquals(0, conv.partitionCount(0, cleared))
                val input = FloatArray(1500) { rnd.nextFloat() * 2f - 1f }
                val (l, r) = run(conv, arrayOf(input), intArrayOf(500))
                val live = if (cleared == 0) r else l
                val silent = if (cleared == 0) l else r
                val expected = direct(input, ir, input.size)
                for (i in 0 until input.size - block) {
                    assertEquals("taps=$taps live ear, frame $i", expected[i].toFloat(), live[i + block], 3e-5f * 8f)
                }
                // Both ears share one inverse FFT, so rounding noise (about 1e-8) may leak into a silent ear.
                assertTrue("taps=$taps silent ear leaks ${silent.maxOf { abs(it) }}", silent.all { abs(it) < 1e-6f })
            }
        }
    }

    @Test
    fun overCapacityImpulseIsRejected() {
        val conv = PartitionedConvolver(block, 1, 2)
        var rejected = false
        try {
            conv.setImpulse(0, 0, FloatArray(2 * block + 1))
        } catch (_: IllegalArgumentException) {
            rejected = true
        }
        assertTrue(rejected)
    }

    @Test
    fun processDoesNotAllocateAfterWarmUp() {
        val bean = try {
            ManagementFactory.getThreadMXBean() as com.sun.management.ThreadMXBean
        } catch (_: Throwable) {
            return
        }
        if (!bean.isThreadAllocatedMemorySupported) return
        val rnd = Random(3)
        val conv = PartitionedConvolver(block, 5, 3)
        for (s in 0 until 5) for (e in 0 until 2) conv.setImpulse(s, e, FloatArray(300) { rnd.nextFloat() - 0.5f })
        val inputs = Array(5) { FloatArray(480) { rnd.nextFloat() } }
        val l = FloatArray(480)
        val r = FloatArray(480)
        repeat(300) { conv.process(inputs, l, r, 480) }

        val id = Thread.currentThread().id
        val before = bean.getThreadAllocatedBytes(id)
        repeat(1000) { conv.process(inputs, l, r, 480) }
        val after = bean.getThreadAllocatedBytes(id)
        assertTrue("allocated ${after - before} bytes in process()", after - before < 16 * 1024)
    }

    /**
     * Prints a host-side cost estimate for the planned HRTF workload (5 sources, 2 ears, 348-tap
     * responses, 96 kHz). The phone needs its own check; this only guards against a pathological slowdown.
     */
    @Test
    fun benchmarkFiveSourcesAtNinetySixKilohertz() {
        val rate = 96_000
        val rnd = Random(21)
        val conv = PartitionedConvolver(block, 5, 3)
        for (s in 0 until 5) for (e in 0 until 2) conv.setImpulse(s, e, FloatArray(348) { rnd.nextFloat() - 0.5f })
        val chunk = 480
        val inputs = Array(5) { FloatArray(chunk) { rnd.nextFloat() * 2f - 1f } }
        val l = FloatArray(chunk)
        val r = FloatArray(chunk)

        repeat(rate * 2 / chunk) { conv.process(inputs, l, r, chunk) }

        val seconds = 4
        val calls = rate * seconds / chunk
        val start = System.nanoTime()
        repeat(calls) { conv.process(inputs, l, r, chunk) }
        val elapsedSec = (System.nanoTime() - start) / 1e9
        val realtime = seconds / elapsedSec
        println(
            "BENCH 5 sources x 2 ears x 348 taps @96 kHz: %.1fx realtime, %.2f%% of one host core"
                .format(realtime, 100.0 / realtime)
        )
        assertTrue("only ${"%.1f".format(realtime)}x realtime", realtime > 4.0)
    }

    // ---- Helpers -------------------------------------------------------------------------------

    /**
     * Builds a convolver with [maxPartitions] of capacity, loads random responses of [taps] taps for every
     * (source, ear) pair, streams random input through it in chunks cycling through [chunks], and compares
     * both ears with a direct double-precision convolution.
     */
    private fun assertMatchesDirect(sources: Int, taps: Int, maxPartitions: Int, chunks: IntArray) {
        val rnd = Random(sources * 1000L + taps)
        val conv = PartitionedConvolver(block, sources, maxPartitions)
        val irs = Array(sources) { Array(2) { FloatArray(taps) { rnd.nextFloat() - 0.5f } } }
        for (s in 0 until sources) for (e in 0 until 2) conv.setImpulse(s, e, irs[s][e])

        val total = 6000
        val inputs = Array(sources) { FloatArray(total) { rnd.nextFloat() * 2f - 1f } }
        val (left, right) = run(conv, inputs, chunks)

        for (ear in 0 until 2) {
            val expected = DoubleArray(total)
            for (s in 0 until sources) {
                val y = direct(inputs[s], irs[s][ear], total)
                for (i in 0 until total) expected[i] += y[i]
            }
            val actual = if (ear == 0) left else right
            var worst = 0.0
            var peak = 1.0
            for (i in 0 until total - block) {
                worst = max(worst, abs(actual[i + block] - expected[i]))
                peak = max(peak, abs(expected[i]))
            }
            assertTrue(
                "sources=$sources taps=$taps capacity=$maxPartitions ear=$ear error $worst (peak $peak)",
                worst <= 3e-5 * peak
            )
        }
    }

    /** Streams every source through [conv] in chunks that cycle through [chunks]. */
    private fun run(conv: PartitionedConvolver, inputs: Array<FloatArray>, chunks: IntArray): Pair<FloatArray, FloatArray> {
        val total = inputs[0].size
        val left = FloatArray(total)
        val right = FloatArray(total)
        var done = 0
        var c = 0
        while (done < total) {
            val n = minOf(chunks[c % chunks.size], total - done)
            c++
            val slice = Array(inputs.size) { s -> inputs[s].copyOfRange(done, done + n) }
            val l = FloatArray(n)
            val r = FloatArray(n)
            conv.process(slice, l, r, n)
            System.arraycopy(l, 0, left, done, n)
            System.arraycopy(r, 0, right, done, n)
            done += n
        }
        return left to right
    }

    /** Feeds frames `[from, to)` of a single source and stores the outputs at the same positions. */
    private fun feed(conv: PartitionedConvolver, x: FloatArray, left: FloatArray, right: FloatArray, from: Int, to: Int) {
        val n = to - from
        val l = FloatArray(n)
        val r = FloatArray(n)
        conv.process(arrayOf(x.copyOfRange(from, to)), l, r, n)
        System.arraycopy(l, 0, left, from, n)
        System.arraycopy(r, 0, right, from, n)
    }

    private fun direct(x: FloatArray, h: FloatArray, length: Int): DoubleArray {
        val y = DoubleArray(length)
        for (n in 0 until length) {
            var acc = 0.0
            for (m in 0..minOf(n, h.size - 1)) acc += h[m].toDouble() * x[n - m].toDouble()
            y[n] = acc
        }
        return y
    }
}
