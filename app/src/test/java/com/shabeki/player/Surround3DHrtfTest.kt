package com.shabeki.player

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.AudioProcessor.AudioFormat
import com.shabeki.player.audio.Surround3DAudioProcessor
import com.shabeki.player.audio.dsp.HeadphoneHrtf
import com.shabeki.player.audio.dsp.HrtfTables
import com.shabeki.player.data.model.Surround3DConfig
import com.shabeki.player.data.model.Surround3DOutputMode
import com.shabeki.player.data.model.Surround3DPreset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.Random
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * The headphone render of 3D Surround through the baked head-related filters. Nobody can hear a unit
 * test, so these measure what the ear would use: which ear gets a sound first and louder, whether a
 * centred mix stays centred and keeps its tone, whether the filters survive every stream rate, and
 * how the result compares with the lighter shelf-and-delay render at the same rate.
 */
class Surround3DHrtfTest {

    private val headphones = Surround3DOutputMode.HEADPHONES
    private val rate = 48_000

    // ------------------------------------------------------------------ helpers

    private fun custom(
        width: Float = 0.25f,
        surround: Float = 0f,
        vocalFocus: Float = 0f,
        room: Float = 0f,
        intensity: Float = 1f
    ) = Surround3DConfig(
        enabled = true,
        preset = Surround3DPreset.CUSTOM,
        outputMode = headphones,
        intensity = intensity,
        width = width,
        surround = surround,
        vocalFocus = vocalFocus,
        room = room
    )

    private fun processor(config: Surround3DConfig, hrtf: Boolean = true) =
        Surround3DAudioProcessor().apply {
            hrtfEnabled = hrtf
            applyConfig(config, headphones)
        }

    private fun floatBuffer(samples: FloatArray, from: Int, to: Int): ByteBuffer =
        ByteBuffer.allocateDirect((to - from) * 4).order(ByteOrder.nativeOrder()).apply {
            for (i in from until to) putFloat(samples[i])
            flip()
        }

    private fun run(p: AudioProcessor, input: FloatArray, sampleRate: Int = rate): FloatArray {
        p.configure(AudioFormat(sampleRate, 2, C.ENCODING_PCM_FLOAT))
        p.flush()
        val out = FloatArray(input.size)
        val step = 4_096 * 2
        var o = 0
        while (o < input.size) {
            val end = minOf(input.size, o + step)
            p.queueInput(floatBuffer(input, o, end))
            val ob = p.output
            val n = ob.remaining() / 4
            assertEquals("every frame must come back", end - o, n)
            for (i in 0 until n) out[o + i] = ob.getFloat()
            o = end
        }
        return out
    }

    private class Ears(val left: FloatArray, val right: FloatArray)

    /** Left and right output to a unit impulse fed to the chosen inputs, scaled back to unit size. */
    private fun impulse(config: Surround3DConfig, inL: Float, inR: Float, hrtf: Boolean = true, at: Int = 512): Ears {
        val frames = 2_560
        val amp = 0.05f
        val x = FloatArray(frames * 2)
        x[at * 2] = inL * amp
        x[at * 2 + 1] = inR * amp
        val out = run(processor(config, hrtf), x)
        val len = frames - at
        return Ears(
            FloatArray(len) { out[(at + it) * 2] / amp },
            FloatArray(len) { out[(at + it) * 2 + 1] / amp }
        )
    }

    private fun spectrumAt(ir: FloatArray, f: Double, sampleRate: Int = rate): DoubleArray {
        var re = 0.0
        var im = 0.0
        val w = 2 * PI * f / sampleRate
        for (k in ir.indices) {
            re += ir[k] * cos(w * k)
            im -= ir[k] * sin(w * k)
        }
        return doubleArrayOf(re, im)
    }

    private fun levelDb(ir: FloatArray, f: Double, sampleRate: Int = rate): Double {
        val s = spectrumAt(ir, f, sampleRate)
        return 20 * log10(sqrt(s[0] * s[0] + s[1] * s[1]).coerceAtLeast(1e-9))
    }

    /** How much later the right ear's copy arrives than the left's, from the phase slope at 300..900 Hz. */
    private fun rightLagMs(e: Ears): Double {
        var num = 0.0
        var den = 0.0
        var f = 300.0
        while (f < 900.0) {
            fun cross(at: Double): DoubleArray {
                val l = spectrumAt(e.left, at)
                val r = spectrumAt(e.right, at)
                return doubleArrayOf(r[0] * l[0] + r[1] * l[1], r[1] * l[0] - r[0] * l[1])
            }
            val a = cross(f)
            val b = cross(f + 50.0)
            val dPhi = atan2(b[1] * a[0] - b[0] * a[1], b[0] * a[0] + b[1] * a[1])
            val weight = sqrt((a[0] * a[0] + a[1] * a[1]) * (b[0] * b[0] + b[1] * b[1]))
            num += weight * (-dPhi / (2 * PI * 50.0))
            den += weight
            f += 50.0
        }
        return 1000.0 * num / den
    }

    private fun fft(re: DoubleArray, im: DoubleArray) {
        val n = re.size
        var j = 0
        for (i in 1 until n) {
            var bit = n shr 1
            while (j and bit != 0) { j = j xor bit; bit = bit shr 1 }
            j = j xor bit
            if (i < j) { val tr = re[i]; re[i] = re[j]; re[j] = tr; val ti = im[i]; im[i] = im[j]; im[j] = ti }
        }
        var len = 2
        while (len <= n) {
            val ang = -2 * PI / len
            val wr = cos(ang)
            val wi = sin(ang)
            var i = 0
            while (i < n) {
                var cr = 1.0
                var ci = 0.0
                for (k in 0 until len / 2) {
                    val ur = re[i + k]; val ui = im[i + k]
                    val vr = re[i + k + len / 2] * cr - im[i + k + len / 2] * ci
                    val vi = re[i + k + len / 2] * ci + im[i + k + len / 2] * cr
                    re[i + k] = ur + vr; im[i + k] = ui + vi
                    re[i + k + len / 2] = ur - vr; im[i + k + len / 2] = ui - vi
                    val ncr = cr * wr - ci * wi; ci = cr * wi + ci * wr; cr = ncr
                }
                i += len
            }
            len = len shl 1
        }
    }

    private val bands = intArrayOf(125, 250, 500, 1000, 2000, 4000, 8000)

    /** Octave-band energy in dB of the middle (or side) channel over the last six seconds. */
    private fun bandsDb(stereo: FloatArray, mid: Boolean): DoubleArray {
        val frames = stereo.size / 2
        val start = (frames - 6 * rate).coerceAtLeast(0)
        val nfft = 16_384
        val win = DoubleArray(nfft) { 0.5 - 0.5 * cos(2 * PI * it / nfft) }
        val e = DoubleArray(bands.size)
        var count = 0
        var pos = start
        while (pos + nfft <= frames) {
            val re = DoubleArray(nfft)
            val im = DoubleArray(nfft)
            for (i in 0 until nfft) {
                val l = stereo[2 * (pos + i)]
                val r = stereo[2 * (pos + i) + 1]
                re[i] = (if (mid) (l + r) * 0.5 else (l - r) * 0.5) * win[i]
            }
            fft(re, im)
            for (b in bands.indices) {
                val k0 = (bands[b] / 1.4142 * nfft / rate).toInt().coerceAtLeast(1)
                val k1 = (bands[b] * 1.4142 * nfft / rate).toInt().coerceAtMost(nfft / 2 - 1)
                for (k in k0..k1) e[b] += re[k] * re[k] + im[k] * im[k]
            }
            count++
            pos += nfft / 2
        }
        return DoubleArray(bands.size) { 10 * log10((e[it] / count).coerceAtLeast(1e-18)) }
    }

    private fun bandNoise(rnd: Random, n: Int, lowHz: Float, highHz: Float): FloatArray {
        val out = FloatArray(n)
        val aLp = (1.0 - Math.exp(-2.0 * PI * highHz / rate)).toFloat()
        val aHp = (1.0 - Math.exp(-2.0 * PI * lowHz / rate)).toFloat()
        var lp1 = 0f; var lp2 = 0f; var hp1 = 0f; var hp2 = 0f
        for (i in 0 until n) {
            val x = rnd.nextFloat() * 2f - 1f
            lp1 += aLp * (x - lp1); lp2 += aLp * (lp1 - lp2)
            hp1 += aHp * (lp2 - hp1); hp2 += aHp * (hp1 - hp2)
            out[i] = lp2 - hp2
        }
        var sum = 0.0
        for (v in out) sum += v * v
        val rms = sqrt(sum / n).toFloat().coerceAtLeast(1e-9f)
        for (i in 0 until n) out[i] /= rms
        return out
    }

    /** A pop mix in miniature: centred bass and vocal, hard-left and hard-right parts, wide air and room. */
    private fun musicLike(seconds: Int = 8): FloatArray {
        val n = rate * seconds
        val rnd = Random(11)
        val vocal = bandNoise(rnd, n, 250f, 3500f)
        val guitarL = bandNoise(rnd, n, 180f, 2400f)
        val synthR = bandNoise(rnd, n, 700f, 6000f)
        val airL = bandNoise(rnd, n, 5000f, 15000f)
        val airR = bandNoise(rnd, n, 5000f, 15000f)
        val roomL = bandNoise(rnd, n, 90f, 9000f)
        val roomR = bandNoise(rnd, n, 90f, 9000f)
        val out = FloatArray(n * 2)
        for (i in 0 until n) {
            val t = i.toDouble() / rate
            val bass = (0.16 * sin(2 * PI * 55 * t) + 0.09 * sin(2 * PI * 110 * t) * (0.5 + 0.5 * sin(2 * PI * 1.5 * t))).toFloat()
            out[2 * i] = bass + 0.070f * vocal[i] + 0.060f * guitarL[i] + 0.012f * airL[i] + 0.035f * roomL[i]
            out[2 * i + 1] = bass + 0.070f * vocal[i] + 0.055f * synthR[i] + 0.012f * airR[i] + 0.035f * roomR[i]
        }
        return out
    }

    private class Image(val sideOverMidDb: Double, val corr: Double, val levelDb: Double)

    private fun imageOf(x: FloatArray): Image {
        val from = (x.size / 2 - 4 * rate).coerceAtLeast(0)
        var m = 0.0; var s = 0.0; var ll = 0.0; var rr = 0.0; var lr = 0.0
        for (f in from until x.size / 2) {
            val l = x[f * 2].toDouble(); val r = x[f * 2 + 1].toDouble()
            m += (l + r) * (l + r) / 4; s += (l - r) * (l - r) / 4
            ll += l * l; rr += r * r; lr += l * r
        }
        val n = (x.size / 2 - from).toDouble()
        return Image(
            10 * log10((s / m).coerceAtLeast(1e-12)),
            lr / sqrt((ll * rr).coerceAtLeast(1e-18)),
            10 * log10(((ll + rr) / (2 * n)).coerceAtLeast(1e-18))
        )
    }

    // ------------------------------------------------------------------ the baked filters

    @Test
    fun tablesAreFiniteAndBuiltAsDesigned() {
        fun finite(a: FloatArray, name: String) = a.forEachIndexed { i, v -> assertTrue("$name[$i] = $v", v.isFinite()) }
        finite(HrtfTables.CENTRE, "centre")
        finite(HrtfTables.REAR_SUM, "rearSum")
        finite(HrtfTables.REAR_DIFF, "rearDiff")
        assertEquals(5, HrtfTables.FRONT_AZIMUTH_DEG.size)
        assertEquals(HrtfTables.FRONT_AZIMUTH_DEG.size, HrtfTables.FRONT_SUM.size)
        assertEquals(HrtfTables.FRONT_AZIMUTH_DEG.size, HrtfTables.FRONT_DIFF.size)
        for (i in HrtfTables.FRONT_SUM.indices) {
            finite(HrtfTables.FRONT_SUM[i], "frontSum$i")
            finite(HrtfTables.FRONT_DIFF[i], "frontDiff$i")
            if (i > 0) assertTrue(HrtfTables.FRONT_AZIMUTH_DEG[i] > HrtfTables.FRONT_AZIMUTH_DEG[i - 1])
            // A phantom centre keeps its level at the bottom of the spectrum.
            val dc = HrtfTables.FRONT_SUM[i].sum()
            assertTrue("front sum $i dc gain $dc", dc in 0.9f..1.1f)
            // The difference path keeps a bass floor: not empty, well under the sum.
            val dd = HrtfTables.FRONT_DIFF[i].sum()
            assertTrue("front diff $i dc gain $dd", dd in 0.05f..0.5f)
        }
        // Minimum phase: the near ear is not delayed, the energy starts at the first tap.
        assertTrue("centre onset ${HrtfTables.CENTRE[0]}", abs(HrtfTables.CENTRE[0]) > 0.5f)
        assertTrue("centre dc ${HrtfTables.CENTRE.sum()}", HrtfTables.CENTRE.sum() in 0.85f..1.15f)
    }

    @Test
    fun resamplingKeepsTheGainAndTheShapeAtEveryRate() {
        val tables = mapOf(
            "centre" to HrtfTables.CENTRE,
            "frontSum" to HrtfTables.FRONT_SUM[2],
            "frontDiff" to HrtfTables.FRONT_DIFF[2],
            "rearSum" to HrtfTables.REAR_SUM,
            "rearDiff" to HrtfTables.REAR_DIFF
        )
        for ((name, src) in tables) {
            val ref = FloatArray(400).also { HeadphoneHrtf.resample(src, it, HrtfTables.RATE_HZ) }
            for (r in intArrayOf(16_000, 22_050, 32_000, 44_100, 48_000, 88_200, 96_000, HeadphoneHrtf.MAX_RATE_HZ)) {
                val dst = FloatArray(400)
                val n = HeadphoneHrtf.resample(src, dst, r)
                assertTrue("$name at $r Hz needs $n taps, the stage holds 192", n <= 192)
                val taps = dst.copyOf(n)
                val dc = taps.sum() / src.sum()
                assertTrue("$name dc gain at $r Hz is $dc", abs(dc - 1.0) < 0.04)
                for (f in doubleArrayOf(500.0, 1_000.0, 3_000.0)) {
                    val a = levelDb(ref, f, HrtfTables.RATE_HZ)
                    val b = levelDb(taps, f, r)
                    assertTrue("$name at $r Hz, ${f.toInt()} Hz: ${"%.2f".format(b - a)} dB off", abs(b - a) < 0.6)
                }
            }
        }
    }

    // ------------------------------------------------------------------ what the ears get

    @Test
    fun aLeftOnlySoundArrivesInTheLeftEarFirstAndLouder() {
        val e = impulse(custom(width = 0.25f), 1f, 0f)
        val lag = rightLagMs(e)
        assertTrue("right ear lags the left by $lag ms, the head model says about 0.25", lag in 0.12..0.45)
        for (f in doubleArrayOf(2_000.0, 4_000.0, 6_000.0)) {
            val ild = levelDb(e.left, f) - levelDb(e.right, f)
            assertTrue("level difference at ${f.toInt()} Hz is only ${"%.1f".format(ild)} dB", ild > 5.0)
        }
        val low = levelDb(e.left, 250.0) - levelDb(e.right, 250.0)
        assertTrue("bass level difference ${"%.1f".format(low)} dB must stay modest", low in 0.0..9.0)

        // The mirror image: a right-only sound is the same thing the other way round.
        val m = impulse(custom(width = 0.25f), 0f, 1f)
        assertTrue("mirror lag ${rightLagMs(m)} ms", rightLagMs(m) < -0.12)
        for (f in doubleArrayOf(250.0, 1_000.0, 4_000.0)) {
            assertEquals(levelDb(e.left, f), levelDb(m.right, f), 0.3)
            assertEquals(levelDb(e.right, f), levelDb(m.left, f), 0.3)
        }
    }

    @Test
    fun widthPlacesTheFrontPairFurtherOut() {
        val narrow = rightLagMs(impulse(custom(width = 0f), 1f, 0f))
        val wideLag = rightLagMs(impulse(custom(width = 1f), 1f, 0f))
        assertTrue("delay $narrow ms at width 0 and $wideLag ms at width 1 must grow", wideLag > narrow + 0.06)
    }

    @Test
    fun aCentredSoundStaysCentredAndKeepsItsTone() {
        for (focus in floatArrayOf(0f, 1f)) {
            val e = impulse(custom(width = 0.45f, vocalFocus = focus), 1f, 1f)
            for (k in e.left.indices) {
                assertEquals("focus $focus: frame $k must be identical in both ears", e.left[k], e.right[k], 1e-6f)
            }
            var sum = 0.0
            var count = 0
            for (f in doubleArrayOf(250.0, 500.0, 1_000.0, 2_000.0, 4_000.0, 8_000.0)) {
                val d = levelDb(e.left, f)
                assertTrue("focus $focus: tone moves ${"%.1f".format(d)} dB at ${f.toInt()} Hz", abs(d) < 5.0)
                sum += d
                count++
            }
            assertTrue("focus $focus: average tone shift ${"%.1f".format(sum / count)} dB", abs(sum / count) < 1.5)
            assertEquals("focus $focus: the bass keeps its level", 0.0, levelDb(e.left, 100.0), 1.0)
        }
    }

    @Test
    fun nothingStartsBeforeTheSoundDoes() {
        val e = impulse(custom(width = 0.45f, vocalFocus = 0.6f, surround = 0.5f), 1f, 0.3f)
        // impulse() puts the click at frame 0 of the returned arrays; the render must not need a lead-in.
        assertTrue("the near ear answers at once: ${e.left[0]}", abs(e.left[0]) > 0.15f)
    }

    // ------------------------------------------------------------------ over a whole mix

    @Test
    fun bothRendersWidenTheImageInEveryPresetAndHoldTheLevel() {
        val input = musicLike()
        val dry = imageOf(input)
        for (hrtf in booleanArrayOf(true, false)) {
            for (preset in Surround3DPreset.entries.filter { it != Surround3DPreset.CUSTOM }) {
                val config = Surround3DConfig().withPreset(preset).copy(outputMode = headphones)
                val out = imageOf(run(processor(config, hrtf), input))
                val label = "${if (hrtf) "head-related" else "shelf"} ${preset.name}"
                assertTrue("$label: side/mid ${"%.1f".format(dry.sideOverMidDb)} -> ${"%.1f".format(out.sideOverMidDb)} dB", out.sideOverMidDb > dry.sideOverMidDb + 1.0)
                assertTrue("$label: correlation ${"%.2f".format(dry.corr)} -> ${"%.2f".format(out.corr)}", out.corr < dry.corr - 0.04)
                assertTrue("$label: level moved ${"%.1f".format(out.levelDb - dry.levelDb)} dB", abs(out.levelDb - dry.levelDb) < 1.5)
            }
        }
    }

    @Test
    fun theMiddleOfAMixKeepsItsToneUnderEveryPreset() {
        val input = musicLike()
        val dryMid = bandsDb(input, mid = true)
        for (preset in Surround3DPreset.entries.filter { it != Surround3DPreset.CUSTOM }) {
            val config = Surround3DConfig().withPreset(preset).copy(outputMode = headphones)
            val outMid = bandsDb(run(processor(config), input), mid = true)
            for (b in bands.indices) {
                val d = outMid[b] - dryMid[b]
                assertTrue("${preset.name}: middle moves ${"%.1f".format(d)} dB in the ${bands[b]} Hz band", abs(d) < 4.5)
            }
        }
    }

    @Test
    fun movingWidthWhilePlayingDoesNotClick() {
        val seconds = 3
        val n = rate * seconds
        val x = FloatArray(n * 2)
        for (i in 0 until n) {
            val v = (0.2 * sin(2 * PI * 330.0 * i / rate) + 0.08 * sin(2 * PI * 2_700.0 * i / rate)).toFloat()
            x[2 * i] = v
            x[2 * i + 1] = 0.6f * v
        }
        val p = processor(custom(width = 0f, surround = 0.4f, vocalFocus = 0.4f))
        p.configure(AudioFormat(rate, 2, C.ENCODING_PCM_FLOAT))
        p.flush()
        val out = FloatArray(x.size)
        val half = n / 2
        var o = 0
        while (o < x.size) {
            if (o == half * 2) p.applyConfig(custom(width = 1f, surround = 0.4f, vocalFocus = 0.4f), headphones)
            val end = minOf(x.size, o + 2 * 512)
            p.queueInput(floatBuffer(x, o, end))
            val ob = p.output
            for (i in 0 until ob.remaining() / 4) out[o + i] = ob.getFloat()
            o = end
        }
        fun steepest(from: Int, to: Int): Float {
            var m = 0f
            for (f in from + 1 until to) {
                m = max(m, abs(out[2 * f] - out[2 * (f - 1)]))
                m = max(m, abs(out[2 * f + 1] - out[2 * (f - 1) + 1]))
            }
            return m
        }
        val steady = steepest(rate / 2, half - rate / 10)
        val across = steepest(half - rate / 20, half + rate)
        assertTrue("steepest step across the width change $across against $steady in steady state", across < steady * 1.25f)
    }

    // ------------------------------------------------------------------ the two renders side by side

    @Test
    fun printHeadphoneRenderComparison() {
        val input = musicLike()
        val dry = imageOf(input)
        val dryMid = bandsDb(input, true)
        val drySide = bandsDb(input, false)
        val sb = StringBuilder()
        sb.appendLine("dry: side/mid ${"%.1f".format(dry.sideOverMidDb)} dB, corr ${"%.2f".format(dry.corr)}, level ${"%.1f".format(dry.levelDb)} dB")
        sb.appendLine("bands: ${bands.joinToString(" ")}")
        for (preset in Surround3DPreset.entries.filter { it != Surround3DPreset.CUSTOM }) {
            for (hrtf in booleanArrayOf(false, true)) {
                val config = Surround3DConfig().withPreset(preset).copy(outputMode = headphones)
                val t0 = System.nanoTime()
                val out = run(processor(config, hrtf), input)
                val ms = (System.nanoTime() - t0) / 1e6
                val img = imageOf(out)
                val mid = bandsDb(out, true)
                val side = bandsDb(out, false)
                sb.appendLine(
                    "%-12s %-6s side/mid %+5.1f corr %.2f level %+4.1f | mid %s | side %s | %.0f ms".format(
                        preset.name, if (hrtf) "HRTF" else "shelf", img.sideOverMidDb - dry.sideOverMidDb, img.corr,
                        img.levelDb - dry.levelDb,
                        bands.indices.joinToString(" ") { "%+4.1f".format(mid[it] - dryMid[it]) },
                        bands.indices.joinToString(" ") { "%+4.1f".format(side[it] - drySide[it]) },
                        ms
                    )
                )
            }
        }
        val e = impulse(custom(width = 0.25f), 1f, 0f)
        sb.appendLine("left-only click at 30 deg: right ear lag %.3f ms; level difference dB: %s".format(
            rightLagMs(e),
            doubleArrayOf(250.0, 500.0, 1_000.0, 2_000.0, 4_000.0, 6_000.0, 8_000.0).joinToString(" ") {
                "${it.toInt()}:%+.1f".format(levelDb(e.left, it) - levelDb(e.right, it))
            }
        ))
        val c = impulse(custom(width = 0.45f), 1f, 1f)
        sb.appendLine("centred click: tone dB vs dry: %s".format(
            doubleArrayOf(100.0, 250.0, 500.0, 1_000.0, 2_000.0, 3_000.0, 4_000.0, 6_000.0, 8_000.0, 12_000.0).joinToString(" ") {
                "${it.toInt()}:%+.1f".format(levelDb(c.left, it))
            }
        ))
        println(sb.toString())
        java.io.File(System.getProperty("java.io.tmpdir"), "hrtf_probe.txt").writeText(sb.toString())
    }
}
