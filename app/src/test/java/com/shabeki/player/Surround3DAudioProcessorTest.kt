package com.shabeki.player

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.AudioProcessor.AudioFormat
import com.shabeki.player.audio.Surround3DAudioProcessor
import com.shabeki.player.audio.resolveSurround3DMode
import com.shabeki.player.data.ShabekiBackupCodec
import com.shabeki.player.data.ShabekiBackupPayload
import com.shabeki.player.data.model.AcousticsState
import com.shabeki.player.data.model.Surround3DConfig
import com.shabeki.player.data.model.Surround3DOutputMode
import com.shabeki.player.data.model.Surround3DPreset
import com.shabeki.player.data.model.Surround3DRoomSize
import com.shabeki.player.data.model.Surround3DSpeakerSpan
import org.json.JSONObject
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.Random
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.sin
import kotlin.math.sqrt

class Surround3DAudioProcessorTest {

    private val headphones = Surround3DOutputMode.HEADPHONES
    private val speakers = Surround3DOutputMode.SPEAKERS

    private val cinema = Surround3DConfig().withPreset(Surround3DPreset.CINEMA).copy(outputMode = headphones)
    private val wide = Surround3DConfig().withPreset(Surround3DPreset.WIDE).copy(outputMode = speakers)

    // ------------------------------------------------------------------------
    // Helpers
    // ------------------------------------------------------------------------

    private fun floatBuffer(samples: FloatArray): ByteBuffer =
        ByteBuffer.allocateDirect(samples.size * 4).order(ByteOrder.nativeOrder()).apply {
            samples.forEach { putFloat(it) }
            flip()
        }

    private fun shortBuffer(samples: ShortArray): ByteBuffer =
        ByteBuffer.allocateDirect(samples.size * 2).order(ByteOrder.nativeOrder()).apply {
            samples.forEach { putShort(it) }
            flip()
        }

    private fun readFloats(buf: ByteBuffer): FloatArray {
        val count = buf.remaining() / 4
        return FloatArray(count) { buf.getFloat() }
    }

    private fun copyBytes(buf: ByteBuffer): ByteArray {
        val dup = buf.duplicate()
        return ByteArray(dup.remaining()).also { dup.get(it) }
    }

    private fun processor(config: Surround3DConfig, mode: Surround3DOutputMode) =
        Surround3DAudioProcessor().apply { applyConfig(config, mode) }

    private fun start(
        p: AudioProcessor,
        rate: Int = 48_000,
        channels: Int = 2,
        encoding: Int = C.ENCODING_PCM_FLOAT
    ) {
        p.configure(AudioFormat(rate, channels, encoding))
        p.flush()
    }

    /** Feeds [samples] in player-sized buffers and returns every output frame. */
    private fun feed(p: AudioProcessor, samples: FloatArray, bufferFrames: Int = 4_096): FloatArray {
        val out = FloatArray(samples.size)
        val step = bufferFrames * 2
        var offset = 0
        while (offset < samples.size) {
            val end = minOf(samples.size, offset + step)
            p.queueInput(floatBuffer(samples.copyOfRange(offset, end)))
            val chunk = readFloats(p.output)
            assertEquals("processor must emit every frame it is given", end - offset, chunk.size)
            chunk.copyInto(out, offset)
            offset = end
        }
        return out
    }

    /** Partly correlated stereo program above the 120 Hz analysis corner, peak about [amplitude]. */
    private fun program(frames: Int, rate: Int, amplitude: Float, seed: Long = 7L): FloatArray {
        val rnd = Random(seed)
        val out = FloatArray(frames * 2)
        for (f in 0 until frames) {
            val t = f.toDouble() / rate
            val common = 0.55 * sin(2 * PI * 440.0 * t) + 0.25 * sin(2 * PI * 1_320.0 * t)
            val left = 0.35 * sin(2 * PI * 660.0 * t) + 0.06 * rnd.nextGaussian()
            val right = 0.35 * sin(2 * PI * 885.0 * t + 1.1) + 0.06 * rnd.nextGaussian()
            out[f * 2] = (amplitude * (common + left) / 1.2).toFloat()
            out[f * 2 + 1] = (amplitude * (common + right) / 1.2).toFloat()
        }
        return out
    }

    /** Pure side (L = -R) white noise: the hardest case for the crosstalk canceller. */
    private fun sideNoise(frames: Int, amplitude: Float, seed: Long): FloatArray {
        val rnd = Random(seed)
        val out = FloatArray(frames * 2)
        for (f in 0 until frames) {
            val v = (amplitude * rnd.nextGaussian() / 3.0).toFloat()
            out[f * 2] = v
            out[f * 2 + 1] = -v
        }
        return out
    }

    private fun rms(x: FloatArray, fromFrame: Int, toFrame: Int = x.size / 2): Double {
        var sum = 0.0
        for (i in fromFrame * 2 until toFrame * 2) sum += x[i].toDouble() * x[i]
        return sqrt(sum / ((toFrame - fromFrame) * 2))
    }

    private fun peak(x: FloatArray, fromFrame: Int = 0): Float {
        var m = 0f
        for (i in fromFrame * 2 until x.size) m = max(m, abs(x[i]))
        return m
    }

    private fun maxAbsDiff(a: FloatArray, b: FloatArray, fromFrame: Int = 0): Float {
        var m = 0f
        for (i in fromFrame * 2 until a.size) m = max(m, abs(a[i] - b[i]))
        return m
    }

    private fun db(ratio: Double): Double = 20.0 * log10(ratio)

    private fun assertAllFinite(samples: FloatArray, label: String) {
        samples.forEachIndexed { i, v -> assertTrue("$label: sample $i must be finite but was $v", v.isFinite()) }
    }

    private fun assertRawPassthrough(label: String, p: AudioProcessor, channels: Int, rate: Int = 48_000) {
        val floats = floatBuffer(
            floatArrayOf(0.1234567f, -0.9876543f, -0.0f, 0.5f, -0.25f, 0.75f, 1.5f, -0.0001f, 0.3f, -0.3f, 0.2f, 0.1f)
        )
        val expectedFloats = copyBytes(floats)
        start(p, rate, channels, C.ENCODING_PCM_FLOAT)
        p.queueInput(floats)
        assertArrayEquals("$label: float passthrough", expectedFloats, copyBytes(p.output))

        val shorts = shortBuffer(
            shortArrayOf(0, 1, -1, 12_345, -23_456, Short.MAX_VALUE, Short.MIN_VALUE, 42, 7, -7, 300, -300)
        )
        val expectedShorts = copyBytes(shorts)
        start(p, rate, channels, C.ENCODING_PCM_16BIT)
        p.queueInput(shorts)
        assertArrayEquals("$label: 16-bit passthrough", expectedShorts, copyBytes(p.output))
    }

    // ------------------------------------------------------------------------
    // Bypass and resting formats
    // ------------------------------------------------------------------------

    @Test
    fun offZeroIntensityAndBitPerfectAreBitIdentical() {
        assertRawPassthrough("off", processor(Surround3DConfig(), headphones), channels = 2)
        assertRawPassthrough("zero intensity", processor(cinema.copy(intensity = 0f), headphones), channels = 2)
        val bitPerfect = processor(cinema, headphones).apply { bitPerfectBypass = true }
        assertRawPassthrough("bit-perfect", bitPerfect, channels = 2)
        assertRawPassthrough("bit-perfect speakers", processor(wide, speakers).apply { bitPerfectBypass = true }, 2)
    }

    @Test
    fun monoMultichannelAndOddRatesRestUntouched() {
        val p = processor(cinema, headphones)
        assertRawPassthrough("mono", p, channels = 1)
        assertEquals(Surround3DAudioProcessor.REST_MONO_SOURCE, p.restReason)
        assertRawPassthrough("5.1", p, channels = 6)
        assertEquals(Surround3DAudioProcessor.REST_MULTICHANNEL_SOURCE, p.restReason)
        assertRawPassthrough("4 kHz", p, channels = 2, rate = 4_000)
        assertEquals(Surround3DAudioProcessor.REST_UNSUPPORTED_RATE, p.restReason)

        // Back on a normal stereo stream the effect wakes up again.
        start(p)
        val input = program(4_800, 48_000, amplitude = 0.1f)
        val out = feed(p, input)
        assertEquals(Surround3DAudioProcessor.REST_NONE, p.restReason)
        assertTrue("stereo 48 kHz must be processed", maxAbsDiff(input, out) > 1e-3f)
    }

    // ------------------------------------------------------------------------
    // Headphones render
    // ------------------------------------------------------------------------

    @Test
    fun headphonesClickHasNoLatency() {
        val config = Surround3DConfig(
            enabled = true,
            preset = Surround3DPreset.CUSTOM,
            outputMode = headphones,
            intensity = 1f,
            width = 0.45f,
            surround = 0f,
            vocalFocus = 0f,
            room = 0f
        )
        val p = processor(config, headphones)
        start(p)
        val frames = 4_800
        val at = 1_000
        val input = FloatArray(frames * 2).also { it[at * 2] = 0.5f } // left-only click
        val out = feed(p, input)
        assertAllFinite(out, "click")
        for (f in 0 until at) {
            assertEquals("silence before the click (L $f)", 0f, out[f * 2], 0f)
            assertEquals("silence before the click (R $f)", 0f, out[f * 2 + 1], 0f)
        }
        assertTrue("the near ear hears the click at once: ${out[at * 2]}", abs(out[at * 2]) > 0.1f)
    }

    @Test
    fun woodworthItdFollowsTheHeadModel() {
        assertEquals(0f, Surround3DAudioProcessor.woodworthItdSec(0f), 1e-9f)
        val ninety = (0.0875 / 343.0 * (PI / 2 + 1.0)).toFloat()
        assertEquals(ninety, Surround3DAudioProcessor.woodworthItdSec(90f), 1e-7f)
        // Past 90 degrees the source mirrors to the front, so 120 degrees equals 60.
        assertEquals(
            Surround3DAudioProcessor.woodworthItdSec(60f),
            Surround3DAudioProcessor.woodworthItdSec(120f),
            1e-7f
        )
        assertTrue(
            Surround3DAudioProcessor.woodworthItdSec(40f) > Surround3DAudioProcessor.woodworthItdSec(22f)
        )
    }

    /** Side-to-mid energy ratio in dB, and the left/right correlation, of an interleaved signal. */
    private fun imageOf(x: FloatArray, fromFrame: Int): Pair<Double, Double> {
        var m = 0.0
        var s = 0.0
        var ll = 0.0
        var rr = 0.0
        var lr = 0.0
        for (f in fromFrame until x.size / 2) {
            val l = x[f * 2].toDouble()
            val r = x[f * 2 + 1].toDouble()
            m += (l + r) * (l + r) / 4
            s += (l - r) * (l - r) / 4
            ll += l * l
            rr += r * r
            lr += l * r
        }
        return db(sqrt(s / m)) to lr / sqrt(ll * rr)
    }

    @Test
    fun headphonesWidenTheStereoImageInEveryPreset() {
        val frames = 96_000 * 3
        val input = program(frames, 96_000, amplitude = 0.3f, seed = 31)
        val from = 96_000 * 2
        val (inRatio, inCorr) = imageOf(input, from)
        for (preset in Surround3DPreset.entries.filter { it != Surround3DPreset.CUSTOM }) {
            val config = Surround3DConfig().withPreset(preset).copy(outputMode = headphones)
            val p = processor(config, headphones)
            start(p, 96_000)
            val out = feed(p, input, bufferFrames = 8_192)
            val (ratio, corr) = imageOf(out, from)
            assertTrue("${preset.name}: side/mid ${"%.1f".format(inRatio)} -> ${"%.1f".format(ratio)} dB must widen", ratio > inRatio + 1.0)
            assertTrue("${preset.name}: correlation ${"%.2f".format(inCorr)} -> ${"%.2f".format(corr)} must fall", corr < inCorr - 0.04)
        }
        // Wide is the widest on this signal, and by a clear margin.
        val wide = processor(Surround3DConfig().withPreset(Surround3DPreset.WIDE).copy(outputMode = headphones), headphones)
        start(wide, 96_000)
        val wideRatio = imageOf(feed(wide, input, bufferFrames = 8_192), from).first
        assertTrue("Wide must add at least 3 dB of width (${"%.1f".format(wideRatio - inRatio)})", wideRatio > inRatio + 3.0)
    }

    @Test
    fun headphonesKeepTheMonoFoldDownAndGiveMonoSourcesWidth() {
        val frames = 96_000 * 3
        val mono = FloatArray(frames * 2)
        for (f in 0 until frames) {
            val v = (0.2 * sin(2 * PI * 440.0 * f / 96_000) + 0.1 * sin(2 * PI * 1_760.0 * f / 96_000) +
                0.06 * sin(2 * PI * 3_100.0 * f / 96_000)).toFloat()
            mono[f * 2] = v
            mono[f * 2 + 1] = v
        }
        val config = Surround3DConfig().withPreset(Surround3DPreset.CINEMA).copy(outputMode = headphones)
        val p = processor(config, headphones)
        start(p, 96_000)
        val out = feed(p, mono, bufferFrames = 8_192)
        val from = 96_000 * 2
        var dot = 0.0
        var eIn = 0.0
        var eOut = 0.0
        var side = 0.0
        for (f in from until frames) {
            val mi = (mono[f * 2] + mono[f * 2 + 1]).toDouble()
            val mo = (out[f * 2] + out[f * 2 + 1]).toDouble()
            dot += mi * mo
            eIn += mi * mi
            eOut += mo * mo
            val so = (out[f * 2] - out[f * 2 + 1]).toDouble()
            side += so * so
        }
        assertTrue("fold-down must stay the source's (correlation ${dot / sqrt(eIn * eOut)})", dot / sqrt(eIn * eOut) > 0.98)
        assertTrue("a mono source must gain a side signal", sqrt(side / eOut) > 0.1)
    }

    @Test
    fun headphonesChangeTheImageButHoldLoudness() {
        val p = processor(cinema, headphones)
        start(p)
        val frames = 48_000 * 4
        val input = program(frames, 48_000, amplitude = 0.1f)
        val out = feed(p, input)
        assertAllFinite(out, "cinema")
        assertTrue("the effect must be audible", maxAbsDiff(input, out) > 0.01f)
        val from = 48_000 * 3
        val ratioDb = db(rms(out, from) / rms(input, from))
        assertTrue("loudness lock keeps level within 1.5 dB (was $ratioDb dB)", abs(ratioDb) < 1.5)
        assertTrue("trim stays in range: ${p.loudnessTrimDb}", abs(p.loudnessTrimDb) <= 3.02f)
    }

    // ------------------------------------------------------------------------
    // Speakers render
    // ------------------------------------------------------------------------

    @Test
    fun speakersLeaveAMonoSourceExactlyAlone() {
        for (span in Surround3DSpeakerSpan.entries) {
            val p = processor(wide.copy(speakerSpan = span), speakers)
            start(p)
            val frames = 48_000
            val input = FloatArray(frames * 2)
            for (f in 0 until frames) {
                val v = (0.4 * sin(2 * PI * 440.0 * f / 48_000) + 0.2 * sin(2 * PI * 2_900.0 * f / 48_000)).toFloat()
                input[f * 2] = v
                input[f * 2 + 1] = v
            }
            val out = feed(p, input)
            for (i in input.indices) assertEquals("${span.name} sample $i", input[i], out[i], 1e-6f)
        }
    }

    @Test
    fun speakersKeepTheMonoFoldDownIntact() {
        // Phones often play exactly L+R, so the side-only canceller must leave the fold-down
        // equal to the input's, give or take the slowly moving loudness gain.
        val p = processor(wide, speakers)
        start(p)
        val frames = 96_000
        val input = program(frames, 48_000, amplitude = 0.1f)
        val out = feed(p, input)
        assertTrue("the effect must be audible", maxAbsDiff(input, out) > 1e-3f)
        var dot = 0.0
        var energyIn = 0.0
        var energyOut = 0.0
        for (f in 48_000 until frames) {
            val mi = (input[f * 2] + input[f * 2 + 1]).toDouble()
            val mo = (out[f * 2] + out[f * 2 + 1]).toDouble()
            dot += mi * mo
            energyIn += mi * mi
            energyOut += mo * mo
        }
        val correlation = dot / sqrt(energyIn * energyOut)
        assertTrue("fold-down must stay the input's (correlation $correlation)", correlation > 0.995)
    }

    @Test
    fun speakerCancellerIsStableForEverySpanAndRate() {
        for (rate in intArrayOf(8_000, 44_100, 48_000, 96_000, 192_000, 384_000)) {
            for (span in Surround3DSpeakerSpan.entries) {
                val config = wide.copy(intensity = 1f, width = 1f, surround = 1f, speakerSpan = span)
                val p = processor(config, speakers)
                start(p, rate)
                val frames = rate * 2
                val input = sideNoise(frames, amplitude = 0.1f, seed = rate.toLong() * 7 + span.ordinal)
                val out = feed(p, input, bufferFrames = 8_192)
                val label = "${span.name} @ $rate Hz"
                assertAllFinite(out, label)
                val quarter = frames / 4
                val early = rms(out, quarter, quarter * 2)
                val late = rms(out, quarter * 3)
                assertTrue("$label must not grow: $early -> $late", late < early * 1.5)
                val levelDb = db(late / rms(input, quarter * 3))
                assertTrue("$label level $levelDb dB", abs(levelDb) < 9.0)
            }
        }
    }

    // ------------------------------------------------------------------------
    // Safety: peaks, rates, broken input, ramps
    // ------------------------------------------------------------------------

    @Test
    fun neverPushesPeaksPastTheCeiling() {
        val cases = listOf(
            cinema to headphones,
            Surround3DConfig(
                enabled = true,
                preset = Surround3DPreset.CUSTOM,
                intensity = 1f,
                width = 1f,
                surround = 1f,
                vocalFocus = 1f,
                room = 1f,
                roomSize = Surround3DRoomSize.LARGE
            ) to headphones,
            wide.copy(intensity = 1f, surround = 1f, speakerSpan = Surround3DSpeakerSpan.DESK) to speakers
        )
        for ((config, mode) in cases) {
            for (input in listOf(program(96_000, 48_000, amplitude = 0.85f), sideNoise(96_000, 0.98f, seed = 3))) {
                val p = processor(config, mode)
                start(p)
                val out = feed(p, input)
                val inPeak = peak(input)
                val outPeak = peak(out)
                assertTrue(
                    "$mode ${config.preset}: out peak $outPeak vs in peak $inPeak",
                    outPeak <= max(0.989f, inPeak) + 1e-5f
                )
            }
        }
    }

    @Test
    fun everySampleRateStaysFiniteBoundedAndActive() {
        val rates = intArrayOf(
            8_000, 11_025, 16_000, 22_050, 32_000, 44_100, 48_000,
            88_200, 96_000, 176_400, 192_000, 352_800, 384_000
        )
        val headphonesMax = Surround3DConfig(
            enabled = true,
            preset = Surround3DPreset.CUSTOM,
            intensity = 1f,
            width = 1f,
            surround = 1f,
            vocalFocus = 1f,
            room = 1f,
            roomSize = Surround3DRoomSize.LARGE
        )
        val speakersMax = wide.copy(intensity = 1f, surround = 1f, speakerSpan = Surround3DSpeakerSpan.DESK)
        for (rate in rates) {
            for ((config, mode) in listOf(headphonesMax to headphones, speakersMax to speakers)) {
                val p = processor(config, mode)
                start(p, rate)
                val input = program(rate / 2, rate, amplitude = 0.5f, seed = rate.toLong())
                val out = feed(p, input, bufferFrames = 8_192)
                val label = "$mode @ $rate Hz"
                assertAllFinite(out, label)
                assertTrue("$label peak ${peak(out)}", peak(out) <= max(0.989f, peak(input)) + 1e-5f)
                assertTrue("$label must be processed", maxAbsDiff(input, out) > 1e-3f)
            }
        }
    }

    @Test
    fun brokenSamplesNeverPoisonTheEffect() {
        val glitches = listOf<Pair<String, (FloatArray) -> Unit>>(
            "NaN and Inf" to { b ->
                b[200] = Float.NaN
                b[201] = Float.POSITIVE_INFINITY
                b[301] = Float.NEGATIVE_INFINITY
            },
            "huge finite" to { b ->
                b[600] = 1e30f
                b[601] = -1e30f
            },
            "overflowing" to { b ->
                b[600] = 3e38f
                b[601] = 3e38f
                b[803] = -3e38f
            }
        )
        for ((config, mode) in listOf(cinema to headphones, wide to speakers)) {
            for ((kind, corrupt) in glitches) {
                val label = "$mode, $kind"
                val p = processor(config, mode)
                start(p)
                feed(p, program(24_000, 48_000, amplitude = 0.1f, seed = 11))
                val broken = program(1_024, 48_000, amplitude = 0.1f, seed = 12).also(corrupt)
                assertAllFinite(feed(p, broken), "$label (glitch)")

                val after = program(48_000 * 3, 48_000, amplitude = 0.1f, seed = 13)
                val out = feed(p, after)
                assertAllFinite(out, "$label (after)")
                assertTrue("$label: trim must stay finite", p.loudnessTrimDb.isFinite())
                val from = 48_000 * 2
                assertTrue("$label: effect must still run", maxAbsDiff(after, out, from) > 1e-3f)
                val levelDb = db(rms(out, from) / rms(after, from))
                assertTrue("$label: level after the glitch $levelDb dB", abs(levelDb) < 2.0)
                assertTrue("$label: peak guard must re-arm", peak(out, from) <= 0.25f + 1e-5f)
            }
        }
    }

    @Test
    fun turningOffRampsOutThenReturnsToBitExactBypass() {
        for ((config, mode) in listOf(cinema to headphones, wide to speakers)) {
            val p = processor(config, mode)
            start(p)
            val first = program(24_000, 48_000, amplitude = 0.1f, seed = 1)
            assertTrue("$mode must be processed", maxAbsDiff(first, feed(p, first)) > 1e-3f)

            p.applyConfig(config.copy(enabled = false), mode)
            val second = program(9_600, 48_000, amplitude = 0.1f, seed = 2)
            val fading = feed(p, second, bufferFrames = 9_600)
            // The ramp down takes 25 ms; from 50 ms on the output is the input, exactly.
            for (i in 2_400 * 2 until second.size) assertEquals("$mode sample $i", second[i], fading[i], 0f)

            val third = floatBuffer(program(4_800, 48_000, amplitude = 0.1f, seed = 3))
            val expected = copyBytes(third)
            p.queueInput(third)
            assertArrayEquals("$mode: an idle processor is a raw copy", expected, copyBytes(p.output))
        }
    }

    @Test
    fun switchingModeWhilePlayingDipsThroughDryWithoutClicks() {
        val p = processor(cinema, headphones)
        start(p)
        val input = program(48_000 * 2, 48_000, amplitude = 0.1f, seed = 21)
        val firstHalf = input.copyOfRange(0, 48_000 * 2)
        val secondHalf = input.copyOfRange(48_000 * 2, input.size)
        val a = feed(p, firstHalf, bufferFrames = 1_024)
        p.applyConfig(cinema.copy(outputMode = speakers), speakers)
        val b = feed(p, secondHalf, bufferFrames = 1_024)
        val out = a + b
        assertAllFinite(out, "mode switch")
        // A click shows up as a sample-to-sample jump well above what either mode does when steady.
        fun worstJump(fromFrame: Int, toFrame: Int): Float {
            var worst = 0f
            for (f in fromFrame until toFrame) {
                for (c in 0..1) worst = max(worst, abs(out[f * 2 + c] - out[(f - 1) * 2 + c]))
            }
            return worst
        }
        val steady = max(worstJump(24_000, 47_000), worstJump(72_000, 95_000))
        val switching = worstJump(47_000, 56_000)
        assertTrue("switch jump $switching vs steady $steady", switching < steady * 1.5f)
        assertTrue("speakers must be running after the switch", maxAbsDiff(secondHalf, b, 24_000) > 1e-3f)
    }

    // ------------------------------------------------------------------------
    // Config, auto mode and backup
    // ------------------------------------------------------------------------

    @Test
    fun autoModePicksSpeakersOnlyForTheBuiltInSpeaker() {
        val auto = Surround3DOutputMode.AUTO
        assertEquals(speakers, resolveSurround3DMode(auto, "INTERNAL"))
        assertEquals(headphones, resolveSurround3DMode(auto, "WIRED"))
        assertEquals(headphones, resolveSurround3DMode(auto, "BLUETOOTH"))
        assertEquals(speakers, resolveSurround3DMode(speakers, "WIRED"))
        assertEquals(headphones, resolveSurround3DMode(headphones, "INTERNAL"))
    }

    @Test
    fun configSanitisesAndPresetsApply() {
        val broken = Surround3DConfig(
            enabled = true,
            intensity = Float.NaN,
            width = 7f,
            surround = -1f,
            vocalFocus = Float.POSITIVE_INFINITY,
            room = 0.5f
        ).sanitized()
        assertEquals(0.70f, broken.intensity, 0f)
        assertEquals(1f, broken.width, 0f)
        assertEquals(0f, broken.surround, 0f)
        assertEquals(0.55f, broken.vocalFocus, 0f)
        assertEquals(0.5f, broken.room, 0f)

        val hall = Surround3DConfig().withPreset(Surround3DPreset.CONCERT_HALL)
        assertTrue(hall.enabled)
        assertTrue(hall.isActive)
        assertEquals(Surround3DPreset.CONCERT_HALL.intensity, hall.intensity, 0f)
        assertEquals(Surround3DPreset.CONCERT_HALL.surround, hall.surround, 0f)
        assertEquals(Surround3DRoomSize.LARGE, hall.roomSize)
        assertFalse("zero intensity is off", hall.copy(intensity = 0f).isActive)
        assertFalse("disabled is off", hall.copy(enabled = false).isActive)

        val custom = hall.copy(width = 0.9f).withPreset(Surround3DPreset.CUSTOM)
        assertEquals("custom keeps the sliders", 0.9f, custom.width, 0f)
        assertEquals(Surround3DPreset.CUSTOM, custom.preset)
    }

    @Test
    fun backupKeepsSurroundAndOldBackupsGetDefaults() {
        val surround = Surround3DConfig(
            enabled = true,
            preset = Surround3DPreset.CONCERT_HALL,
            outputMode = speakers,
            speakerSpan = Surround3DSpeakerSpan.DESK,
            intensity = 0.8f,
            width = 0.55f,
            surround = 0.85f,
            vocalFocus = 0.45f,
            room = 0.55f,
            roomSize = Surround3DRoomSize.LARGE
        )
        val payload = ShabekiBackupPayload(
            playlists = emptyList(),
            playlistTracks = emptyList(),
            favorites = emptyList(),
            savedYtmTracks = emptyList(),
            listeningLogs = emptyList(),
            acousticsSnapshot = AcousticsState().copy(surround3D = surround).toSnapshot()
        )
        val encoded = ShabekiBackupCodec.encode(payload, nowMs = 1_750_000_000_000L)
        assertEquals(surround, ShabekiBackupCodec.decode(encoded).acousticsSnapshot?.surround3D)

        val legacy = JSONObject(encoded).apply { getJSONObject("acoustics").remove("surround3D") }.toString()
        assertEquals(Surround3DConfig(), ShabekiBackupCodec.decode(legacy).acousticsSnapshot?.surround3D)
    }
}
