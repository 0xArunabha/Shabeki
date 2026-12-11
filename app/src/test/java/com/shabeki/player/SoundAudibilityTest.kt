package com.shabeki.player

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.AudioProcessor.AudioFormat
import com.shabeki.player.audio.CrossfeedAudioProcessor
import com.shabeki.player.audio.EightDRotationAudioProcessor
import com.shabeki.player.audio.ParametricEqAudioProcessor
import com.shabeki.player.audio.ReplayGainAudioProcessor
import com.shabeki.player.audio.Stage3DAudioProcessor
import com.shabeki.player.audio.Surround3DAudioProcessor
import com.shabeki.player.audio.VintageWarmthAudioProcessor
import com.shabeki.player.audio.VinylCrackleAudioProcessor
import com.shabeki.player.audio.VoiceClarityAudioProcessor
import com.shabeki.player.data.model.CrossfeedConfig
import com.shabeki.player.data.model.EightDRotationConfig
import com.shabeki.player.data.model.EqPresets
import com.shabeki.player.data.model.MonoBassConfig
import com.shabeki.player.data.model.Stage3DConfig
import com.shabeki.player.data.model.Stage3DPreset
import com.shabeki.player.data.model.Surround3DConfig
import com.shabeki.player.data.model.Surround3DOutputMode
import com.shabeki.player.data.model.Surround3DPreset
import com.shabeki.player.data.model.TapeWarmthConfig
import com.shabeki.player.data.model.VoiceClarityConfig
import com.shabeki.player.data.model.WarmthMode
import com.shabeki.player.data.model.normalizeEqPresetName
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.Random
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Audibility floors for the Sound page. The first tests fail if a tone preset or warmth is tuned so
 * gently that a listener could not tell it from no effect, or if hold-to-compare stops returning the
 * original. [printEveryEffectAtDefaultAndMaximum] is a measurement probe (run it by removing @Ignore):
 * it prints how much each effect changes a test mix, per octave band, in the middle and side channels.
 */
class SoundAudibilityTest {

    private val rate = 48_000
    private val seconds = 8
    private val bandCenters = intArrayOf(63, 125, 250, 500, 1000, 2000, 4000, 8000, 16000)

    // ------------------------------------------------------------------ test signal

    private fun bandNoise(rnd: Random, n: Int, lowHz: Float, highHz: Float): FloatArray {
        // Two cascaded one-pole high-passes and low-passes on white noise: crude but steady band limiting.
        val out = FloatArray(n)
        val aLp = (1.0 - Math.exp(-2.0 * PI * highHz / rate)).toFloat()
        val aHp = (1.0 - Math.exp(-2.0 * PI * lowHz / rate)).toFloat()
        var lp1 = 0f; var lp2 = 0f; var hpLp1 = 0f; var hpLp2 = 0f
        for (i in 0 until n) {
            val x = (rnd.nextFloat() * 2f - 1f)
            lp1 += aLp * (x - lp1); lp2 += aLp * (lp1 - lp2)
            hpLp1 += aHp * (lp2 - hpLp1); hpLp2 += aHp * (hpLp1 - hpLp2)
            out[i] = lp2 - hpLp2
        }
        var sum = 0.0
        for (v in out) sum += v * v
        val rms = sqrt(sum / n).toFloat().coerceAtLeast(1e-9f)
        for (i in 0 until n) out[i] /= rms
        return out
    }

    /** About a minute of "typical pop mix" in miniature: centred bass, centred vocal band, a hard-left and a hard-right part, wide air. */
    private fun musicLike(): FloatArray {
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
            val l = bass + 0.070f * vocal[i] + 0.060f * guitarL[i] + 0.012f * airL[i] + 0.035f * roomL[i]
            val r = bass + 0.070f * vocal[i] + 0.055f * synthR[i] + 0.012f * airR[i] + 0.035f * roomR[i]
            out[2 * i] = l
            out[2 * i + 1] = r
        }
        return out
    }

    // ------------------------------------------------------------------ running a processor

    private fun floatBuffer(samples: FloatArray, from: Int, to: Int): ByteBuffer =
        ByteBuffer.allocateDirect((to - from) * 4).order(ByteOrder.nativeOrder()).apply {
            for (i in from until to) putFloat(samples[i])
            flip()
        }

    private fun run(p: AudioProcessor, input: FloatArray): FloatArray {
        p.configure(AudioFormat(rate, 2, C.ENCODING_PCM_FLOAT))
        p.flush()
        val out = ArrayList<FloatArray>()
        var total = 0
        val step = 4096 * 2
        var o = 0
        while (o < input.size) {
            val end = minOf(input.size, o + step)
            p.queueInput(floatBuffer(input, o, end))
            val ob = p.output
            val chunk = FloatArray(ob.remaining() / 4) { ob.getFloat() }
            out += chunk; total += chunk.size
            o = end
        }
        val all = FloatArray(total)
        var k = 0
        for (c in out) { c.copyInto(all, k); k += c.size }
        return all
    }

    // ------------------------------------------------------------------ analysis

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
            val wr = cos(ang); val wi = sin(ang)
            var i = 0
            while (i < n) {
                var cr = 1.0; var ci = 0.0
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

    private class Spectrum(val mid: DoubleArray, val side: DoubleArray, val corr: Double, val rmsDb: Double)

    /** Octave-band energy (dB) of mid and side over the last six seconds, plus L/R correlation and overall level. */
    private fun analyse(stereo: FloatArray): Spectrum {
        val frames = stereo.size / 2
        val start = (frames - 6 * rate).coerceAtLeast(0)
        val nfft = 16384
        val win = DoubleArray(nfft) { 0.5 - 0.5 * cos(2 * PI * it / nfft) }
        val bandE = Array(2) { DoubleArray(bandCenters.size) }
        var count = 0
        var pos = start
        while (pos + nfft <= frames) {
            for (which in 0..1) {
                val re = DoubleArray(nfft); val im = DoubleArray(nfft)
                for (i in 0 until nfft) {
                    val l = stereo[2 * (pos + i)]; val r = stereo[2 * (pos + i) + 1]
                    re[i] = (if (which == 0) (l + r) * 0.5 else (l - r) * 0.5) * win[i]
                }
                fft(re, im)
                for (b in bandCenters.indices) {
                    val lo = bandCenters[b] / 1.4142; val hi = bandCenters[b] * 1.4142
                    val k0 = (lo * nfft / rate).toInt().coerceAtLeast(1)
                    val k1 = (hi * nfft / rate).toInt().coerceAtMost(nfft / 2 - 1)
                    var e = 0.0
                    for (k in k0..k1) e += re[k] * re[k] + im[k] * im[k]
                    bandE[which][b] += e
                }
            }
            count++
            pos += nfft / 2
        }
        var ll = 0.0; var rr = 0.0; var lr = 0.0
        for (i in start until frames) {
            val l = stereo[2 * i].toDouble(); val r = stereo[2 * i + 1].toDouble()
            ll += l * l; rr += r * r; lr += l * r
        }
        val corr = lr / sqrt((ll * rr).coerceAtLeast(1e-18))
        val rms = 10 * log10(((ll + rr) / (2.0 * (frames - start))).coerceAtLeast(1e-18))
        fun db(x: Double) = 10 * log10(x.coerceAtLeast(1e-18))
        return Spectrum(
            DoubleArray(bandCenters.size) { db(bandE[0][it] / count) },
            DoubleArray(bandCenters.size) { db(bandE[1][it] / count) },
            corr, rms
        )
    }

    private val dryInput by lazy { musicLike() }
    private val dry by lazy { analyse(dryInput) }
    private val lines = ArrayList<String>()

    private fun fmt(v: Double) = String.format("%+5.1f", v)

    private fun report(name: String, p: AudioProcessor) {
        val wet = analyse(run(p, dryInput))
        val dm = DoubleArray(bandCenters.size) { wet.mid[it] - dry.mid[it] }
        val ds = DoubleArray(bandCenters.size) { wet.side[it] - dry.side[it] }
        val maxM = dm.maxOf { abs(it) }
        val maxS = ds.maxOf { abs(it) }
        lines += String.format(
            "%-44s  level %s dB | corr %.2f->%.2f | maxMid %4.1f  maxSide %4.1f | mid %s | side %s",
            name, fmt(wet.rmsDb - dry.rmsDb), dry.corr, wet.corr, maxM, maxS,
            dm.joinToString(" ") { String.format("%+4.1f", it) },
            ds.joinToString(" ") { String.format("%+4.1f", it) }
        )
    }

    // ------------------------------------------------------------------ the probe

    private fun maxBandChange(p: AudioProcessor): Pair<Double, Double> {
        val wet = analyse(run(p, dryInput))
        return Pair(
            bandCenters.indices.maxOf { abs(wet.mid[it] - dry.mid[it]) },
            wet.rmsDb - dry.rmsDb
        )
    }

    @Test
    fun everyTonePresetIsClearlyAudibleAgainstFlat() {
        for ((name, levels) in EqPresets.current) {
            if (name == "Flat studio") continue
            val eq = ParametricEqAudioProcessor().apply { enabled = true; setManualBandLevelsMb(levels) }
            val (maxBand, _) = maxBandChange(eq)
            assertTrue("$name changes the sound by only ${"%.1f".format(maxBand)} dB in its biggest band", maxBand >= 3.5)
        }
    }

    @Test
    fun tonePresetsSoundDifferentFromEachOther() {
        val freqs = FloatArray(bandCenters.size) { bandCenters[it].toFloat() }
        val curves = EqPresets.current.mapValues { (_, levels) ->
            ParametricEqAudioProcessor().apply { enabled = true; setManualBandLevelsMb(levels) }
                .sampleFrequencyResponseDb(freqs, rate)
        }
        val names = curves.keys.toList()
        for (i in names.indices) for (j in i + 1 until names.size) {
            val a = curves.getValue(names[i]); val b = curves.getValue(names[j])
            val apart = a.indices.maxOf { abs(a[it] - b[it]) }
            assertTrue("${names[i]} and ${names[j]} are only ${"%.1f".format(apart)} dB apart", apart >= 2.5f)
        }
    }

    @Test
    fun warmthChangesTheToneAtItsDefaultAmount() {
        for (mode in WarmthMode.entries) {
            val vw = VintageWarmthAudioProcessor().apply {
                applyConfig(MonoBassConfig(), TapeWarmthConfig(enabled = true, mode = mode))
            }
            val (maxBand, level) = maxBandChange(vw)
            assertTrue("$mode warmth changes the tone by only ${"%.1f".format(maxBand)} dB", maxBand >= 1.8)
            assertTrue("$mode warmth moved the level by ${"%.1f".format(level)} dB", abs(level) <= 4.0)
        }
    }

    @Test
    fun legacyPresetsMoveToTheStrongerCurvesButCustomBandsStay() {
        assertEquals(EqPresets.WARM_TUBE, EqPresets.upgradeLegacy("Warm tube", listOf(220, 140, -60, 80, 160)))
        assertEquals(EqPresets.current.getValue("Late night"), EqPresets.upgradeLegacy("Late night", listOf(260, 80, -120, 60, -80)))
        val custom = listOf(220, 141, -60, 80, 160)
        assertEquals(custom, EqPresets.upgradeLegacy("Warm tube", custom))
        assertEquals(custom, EqPresets.upgradeLegacy("Custom", custom))
        assertEquals("Flat studio", normalizeEqPresetName("Flat"))
    }

    @Test
    fun holdToCompareReturnsTheOriginalWithoutClicksAndFadesTheEffectBackIn() {
        val eq = ParametricEqAudioProcessor().apply { enabled = true; setManualBandLevelsMb(EqPresets.current.getValue("Bass boost")) }
        eq.configure(AudioFormat(rate, 2, C.ENCODING_PCM_FLOAT)); eq.flush()
        val block = rate / 2 * 2 // half a second of stereo samples
        val x = dryInput
        fun pass(from: Int): FloatArray {
            eq.queueInput(floatBuffer(x, from, from + block))
            val ob = eq.output
            return FloatArray(ob.remaining() / 4) { ob.getFloat() }
        }
        val processed = pass(0)
        assertTrue("the preset should change the audio", diffRms(processed, x, 0) > 0.02)

        eq.compareBypass = true
        val fading = pass(block)               // the 30 ms fade happens in here
        val settled = pass(2 * block)          // fully original by now
        assertTrue("original should be bit-close to the input once settled", diffRms(settled, x, 2 * block) < 1e-5)

        // No click: while it fades, no sample-to-sample step is bigger than the steepest step of either
        // steady state (a hard switch would add the whole wet-minus-dry difference on top of that).
        fun steepest(a: FloatArray): Float {
            var m = 0f
            for (i in 2 until a.size) m = max(m, abs(a[i] - a[i - 2]))
            return m
        }
        val allowed = max(steepest(processed), steepest(settled)) * 1.25f
        assertTrue("fade step ${steepest(fading)} vs allowed $allowed", steepest(fading) <= allowed)

        eq.compareBypass = false
        pass(3 * block)                        // fade back in
        val back = pass(4 * block)
        assertTrue("the effect should be back after release", diffRms(back, x, 4 * block) > 0.02)
    }

    private fun diffRms(out: FloatArray, input: FloatArray, inputOffset: Int): Double {
        var sum = 0.0
        val n = minOf(out.size, input.size - inputOffset)
        for (i in 0 until n) { val d = out[i] - input[inputOffset + i]; sum += d * d }
        return sqrt(sum / n)
    }

    @org.junit.Ignore("Measurement probe: remove @Ignore to print the table")
    @Test
    fun printEveryEffectAtDefaultAndMaximum() {
        lines += "bands (Hz): ${bandCenters.joinToString(" ")}; dry corr ${String.format("%.2f", dry.corr)}; dry level ${String.format("%.1f", dry.rmsDb)} dBFS"

        // EQ presets and bass boost, the way the Sound page applies them.
        for ((n, l) in EqPresets.current) {
            report("EQ preset $n", ParametricEqAudioProcessor().apply { enabled = true; setManualBandLevelsMb(l) })
        }
        report("EQ bass boost 220 (default)", ParametricEqAudioProcessor().apply { enabled = true; setBassBoostStrength(220) })
        report("EQ bass boost 1000 (max)", ParametricEqAudioProcessor().apply { enabled = true; setBassBoostStrength(1000) })
        report("EQ one band +6 dB at 60 Hz", ParametricEqAudioProcessor().apply { enabled = true; setManualBandLevelsMb(listOf(600, 0, 0, 0, 0)) })
        report("EQ max all +15 dB at 910 Hz", ParametricEqAudioProcessor().apply { enabled = true; setManualBandLevelsMb(listOf(0, 0, 1500, 0, 0)) })

        // Crossfeed.
        report("Crossfeed default 0.45/700", CrossfeedAudioProcessor().apply { applyConfig(CrossfeedConfig(enabled = true)) })
        report("Crossfeed max 1.0/700", CrossfeedAudioProcessor().apply { applyConfig(CrossfeedConfig(enabled = true, strength = 1f)) })

        // Voice clarity.
        report("Voice clarity default 0.60", VoiceClarityAudioProcessor().apply { applyConfig(VoiceClarityConfig(enabled = true)) })
        report("Voice clarity max 1.0", VoiceClarityAudioProcessor().apply { applyConfig(VoiceClarityConfig(enabled = true, amount = 1f)) })

        // Warmth and mono bass.
        report("Tape warmth default 0.35", VintageWarmthAudioProcessor().apply { applyConfig(MonoBassConfig(), TapeWarmthConfig(enabled = true)) })
        report("Tape warmth max 1.0", VintageWarmthAudioProcessor().apply { applyConfig(MonoBassConfig(), TapeWarmthConfig(enabled = true, amount = 1f)) })
        report("Tube warmth default 0.35", VintageWarmthAudioProcessor().apply { applyConfig(MonoBassConfig(), TapeWarmthConfig(enabled = true, mode = WarmthMode.TUBE)) })
        report("Tube warmth max 1.0", VintageWarmthAudioProcessor().apply { applyConfig(MonoBassConfig(), TapeWarmthConfig(enabled = true, amount = 1f, mode = WarmthMode.TUBE)) })
        report("Mono bass 100 Hz", VintageWarmthAudioProcessor().apply { applyConfig(MonoBassConfig(enabled = true), TapeWarmthConfig()) })

        // 3D soundstage (older binaural stage).
        for (preset in listOf(Stage3DPreset.STUDIO, Stage3DPreset.CONCERT_HALL, Stage3DPreset.AROUND_STAGE, Stage3DPreset.INTIMATE_CLUB, Stage3DPreset.FRONT_ROW)) {
            report("Stage3D ${preset.label}", Stage3DAudioProcessor().apply { applyConfig(Stage3DConfig().withPreset(preset)) })
        }

        // 3D Surround presets, headphones and speakers.
        for (preset in Surround3DPreset.entries.filter { it != Surround3DPreset.CUSTOM }) {
            val cfg = Surround3DConfig().withPreset(preset)
            report("Surround ${preset.label} (headphones)", Surround3DAudioProcessor().apply { applyConfig(cfg, Surround3DOutputMode.HEADPHONES) })
            report("Surround ${preset.label} (speakers)", Surround3DAudioProcessor().apply { applyConfig(cfg, Surround3DOutputMode.SPEAKERS) })
        }

        // 8D, crackle and loudness.
        report("8D default", EightDRotationAudioProcessor().apply { applyConfig(EightDRotationConfig(enabled = true)) })
        report("Vinyl crackle default 0.25", VinylCrackleAudioProcessor().apply { enabled = true; crackleVolume = 0.25f })
        report("Loudness boost +3 dB", ReplayGainAudioProcessor().apply { loudnessBoostDb = 3f })

        val text = lines.joinToString("\n")
        println("=====SOUND PROBE=====\n$text\n=====END PROBE=====")
        java.io.File(System.getProperty("java.io.tmpdir"), "sound_probe.txt").writeText(text)
    }
}
