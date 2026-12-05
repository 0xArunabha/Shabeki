package com.shabeki.player

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.AudioProcessor.AudioFormat
import com.shabeki.player.audio.AutoEqParser
import com.shabeki.player.audio.BiquadDesign
import com.shabeki.player.audio.BiquadType
import com.shabeki.player.audio.CrossfeedAudioProcessor
import com.shabeki.player.audio.EightDRotationAudioProcessor
import com.shabeki.player.audio.LookaheadLimiterAudioProcessor
import com.shabeki.player.audio.ParametricEqAudioProcessor
import com.shabeki.player.audio.ReplayGainAudioProcessor
import com.shabeki.player.audio.ReplayGainTagParser
import com.shabeki.player.audio.Stage3DAudioProcessor
import com.shabeki.player.audio.VintageWarmthAudioProcessor
import com.shabeki.player.audio.VoiceClarityAudioProcessor
import com.shabeki.player.data.model.CrossfeedConfig
import com.shabeki.player.data.model.EightDRotationConfig
import com.shabeki.player.data.model.MonoBassConfig
import com.shabeki.player.data.model.ReplayGainInfo
import com.shabeki.player.data.model.ReplayGainMode
import com.shabeki.player.data.model.Stage3DConfig
import com.shabeki.player.data.model.Stage3DPreset
import com.shabeki.player.data.model.Stage3DWallMaterial
import com.shabeki.player.data.model.TapeWarmthConfig
import com.shabeki.player.data.model.VoiceClarityConfig
import com.shabeki.player.data.model.WarmthMode
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

class AudioDspProcessorsTest {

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

    private fun readFloatArray(buf: ByteBuffer): FloatArray {
        val count = buf.remaining() / 4
        return FloatArray(count) { buf.getFloat() }
    }

    private fun readShortArray(buf: ByteBuffer): ShortArray {
        val count = buf.remaining() / 2
        return ShortArray(count) { buf.getShort() }
    }

    private fun copyBytes(buf: ByteBuffer): ByteArray {
        val dup = buf.duplicate()
        val arr = ByteArray(dup.remaining())
        dup.get(arr)
        return arr
    }

    private fun processFloat(
        processor: AudioProcessor,
        samples: FloatArray,
        sampleRateHz: Int = 48_000,
        channels: Int = 2,
        drainEos: Boolean = false
    ): FloatArray {
        processor.configure(AudioFormat(sampleRateHz, channels, C.ENCODING_PCM_FLOAT))
        processor.flush()
        processor.queueInput(floatBuffer(samples))
        val first = readFloatArray(processor.output)
        if (!drainEos) return first
        processor.queueEndOfStream()
        val tail = readFloatArray(processor.output)
        return first + tail
    }

    private fun processShorts(
        processor: AudioProcessor,
        samples: ShortArray,
        sampleRateHz: Int = 48_000,
        channels: Int = 2,
        drainEos: Boolean = false
    ): ShortArray {
        processor.configure(AudioFormat(sampleRateHz, channels, C.ENCODING_PCM_16BIT))
        processor.flush()
        processor.queueInput(shortBuffer(samples))
        val first = readShortArray(processor.output)
        if (!drainEos) return first
        processor.queueEndOfStream()
        val tail = readShortArray(processor.output)
        return first + tail
    }

    private fun generateStereoSine(
        frames: Int,
        sampleRateHz: Int,
        freqHz: Double,
        ampL: Float = 0.5f,
        ampR: Float = 0.5f,
        phaseOffsetR: Double = 0.0
    ): FloatArray = FloatArray(frames * 2).also { out ->
        for (i in 0 until frames) {
            val phase = 2.0 * PI * freqHz * i / sampleRateHz
            out[i * 2] = (sin(phase) * ampL).toFloat()
            out[i * 2 + 1] = (sin(phase + phaseOffsetR) * ampR).toFloat()
        }
    }

    private fun rmsChannel(interleaved: FloatArray, channel: Int, channels: Int = 2, skipFrames: Int = 0): Double {
        var sumSq = 0.0
        var count = 0
        val totalFrames = interleaved.size / channels
        for (f in skipFrames until totalFrames) {
            val v = interleaved[f * channels + channel].toDouble()
            sumSq += v * v
            count++
        }
        return if (count > 0) sqrt(sumSq / count) else 0.0
    }

    private fun assertAllFinite(samples: FloatArray, label: String = "audio") {
        samples.forEachIndexed { idx, v ->
            assertTrue("$label sample[$idx] must be finite but was $v", v.isFinite())
        }
    }

    private fun assertBitPerfectRawPassthrough(
        processor: AudioProcessor,
        sampleRateHz: Int = 48_000,
        channels: Int = 2
    ) {
        // Test PCM_FLOAT including -0.0f and arbitrary exact bit patterns
        val floatInput = floatBuffer(
            floatArrayOf(0.1234567f, -0.9876543f, -0.0f, 0.5f, -0.25f, 0.75f, 0.0001f, -0.0001f)
        )
        val expectedFloatBytes = copyBytes(floatInput)
        processor.configure(AudioFormat(sampleRateHz, channels, C.ENCODING_PCM_FLOAT))
        processor.flush()
        processor.queueInput(floatInput)
        val actualFloatBytes = copyBytes(processor.output)
        assertArrayEquals("PCM_FLOAT bit-perfect bypass failed", expectedFloatBytes, actualFloatBytes)

        // Test PCM_16BIT including Short.MIN_VALUE and Short.MAX_VALUE
        val shortInput = shortBuffer(
            shortArrayOf(0, 1, -1, 12345, -23456, Short.MAX_VALUE, Short.MIN_VALUE, 42)
        )
        val expectedShortBytes = copyBytes(shortInput)
        processor.configure(AudioFormat(sampleRateHz, channels, C.ENCODING_PCM_16BIT))
        processor.flush()
        processor.queueInput(shortInput)
        val actualShortBytes = copyBytes(processor.output)
        assertArrayEquals("PCM_16BIT bit-perfect bypass failed", expectedShortBytes, actualShortBytes)
    }

    // ------------------------------------------------------------------------
    // 1. AudioDspMath: Bilinear Biquads & AutoEQ Parser
    // ------------------------------------------------------------------------

    @Test
    fun bilinearBiquadsMatchExpectedFrequencyResponsesAcrossTypes() {
        val sr = 48_000.0
        val lp = BiquadDesign.compute(BiquadType.LOW_PASS, sr, 1000.0, 0.70710678)
        assertEquals(0f, lp.magnitudeDbAt(80.0, sr), 0.1f)
        assertEquals(-3.01f, lp.magnitudeDbAt(1000.0, sr), 0.25f)
        assertTrue(lp.magnitudeDbAt(10_000.0, sr) < -35f)

        val hp = BiquadDesign.compute(BiquadType.HIGH_PASS, sr, 1000.0, 0.70710678)
        assertTrue(hp.magnitudeDbAt(80.0, sr) < -40f)
        assertEquals(-3.01f, hp.magnitudeDbAt(1000.0, sr), 0.25f)
        assertEquals(0f, hp.magnitudeDbAt(12_000.0, sr), 0.1f)

        val ls = BiquadDesign.compute(BiquadType.LOW_SHELF, sr, 200.0, 0.70710678, 6.0)
        assertEquals(6.0f, ls.magnitudeDbAt(20.0, sr), 0.15f)
        assertEquals(0.0f, ls.magnitudeDbAt(10_000.0, sr), 0.15f)

        val hs = BiquadDesign.compute(BiquadType.HIGH_SHELF, sr, 4000.0, 0.70710678, -6.0)
        assertEquals(0.0f, hs.magnitudeDbAt(100.0, sr), 0.15f)
        assertEquals(-6.0f, hs.magnitudeDbAt(18_000.0, sr), 0.4f)

        val pk = BiquadDesign.compute(BiquadType.PEAKING, sr, 1000.0, 1.41, 6.0)
        assertEquals(6.0f, pk.magnitudeDbAt(1000.0, sr), 0.1f)
        assertEquals(0.0f, pk.magnitudeDbAt(50.0, sr), 0.15f)
        assertEquals(0.0f, pk.magnitudeDbAt(16_000.0, sr), 0.15f)
    }

    @Test
    fun autoEqParserParsesPreampEnabledFiltersKhzAndCapsAtTenBands() {
        val raw = """
            # Sample AutoEQ target
            Preamp: -6.4 dB
            Filter 1: ON LSC Fc 105 Hz Gain 4.8 dB Q 0.70
            Filter 2: ON PK Fc 250 Hz Gain -2.1 dB Q 1.20
            Filter 3: OFF PK Fc 500 Hz Gain 5.0 dB Q 1.00
            Filter 4: ON PK Fc 1.5 kHz Gain 2.4 dB Q 2.10
            Filter 5: ON HSC Fc 10000 Hz Gain -3.0 dB Q 0.71
            Filter 6: ON LP Fc 19000 Hz Q 0.707
            Filter 7: ON HP Fc 24 Hz Q 0.707
            Filter 8: ON PK Fc 3200 Hz Gain -1.2 dB Q 1.8
            Filter 9: ON PK Fc 4800 Hz Gain 1.5 dB Q 2.0
            Filter 10: ON PK Fc 6500 Hz Gain -2.5 dB Q 2.5
            Filter 11: ON PK Fc 8200 Hz Gain 1.1 dB Q 3.0
            Filter 12: ON PK Fc 12000 Hz Gain -1.8 dB Q 1.4
        """.trimIndent()

        val profile = AutoEqParser.parse(raw, name = "HD600 Harman")
        assertEquals("HD600 Harman", profile.name)
        assertEquals(-6.4f, profile.preampDb, 0.01f)
        assertEquals(10, profile.bands.size) // Filter 3 OFF skipped, 12th capped out
        assertEquals(BiquadType.LOW_SHELF, profile.bands[0].type)
        assertEquals(1500f, profile.bands[2].freqHz, 0.5f)
        assertEquals(BiquadType.HIGH_SHELF, profile.bands[3].type)
        assertEquals(BiquadType.LOW_PASS, profile.bands[4].type)
        assertEquals(BiquadType.HIGH_PASS, profile.bands[5].type)

        val modelCfg = AutoEqParser.parseToConfig(raw)
        assertEquals(-6.4f, modelCfg.preampDb, 0.01f)
        assertEquals(10, modelCfg.bands.size)
    }

    // ------------------------------------------------------------------------
    // 2. ParametricEqAudioProcessor
    // ------------------------------------------------------------------------

    @Test
    fun parametricEqBoostsLowEndSupportsAutoEqAndBypassesBitPerfectly() {
        val eq = ParametricEqAudioProcessor()
        eq.setManualBandLevelsMb(listOf(900, 0, 0, 0, 0)) // +9 dB at 60 Hz
        eq.setAutoEqFromText(
            """
            Preamp: -3.0 dB
            Filter 1: ON PK Fc 3600 Hz Gain -6.0 dB Q 1.4
            """.trimIndent(),
            name = "TestCurve"
        )
        assertEquals("TestCurve", eq.activeAutoEqName)
        assertEquals(1, eq.activeAutoEqBandCount)

        val lowSine = generateStereoSine(4096, 48_000, 60.0, ampL = 0.2f, ampR = 0.2f)
        val highSine = generateStereoSine(4096, 48_000, 3600.0, ampL = 0.2f, ampR = 0.2f)

        val lowOut = processFloat(eq, lowSine, sampleRateHz = 48_000)
        eq.flush()
        val highOut = processFloat(eq, highSine, sampleRateHz = 48_000)
        assertAllFinite(lowOut)
        assertAllFinite(highOut)

        val lowRms = rmsChannel(lowOut, 0, skipFrames = 1024)
        val highRms = rmsChannel(highOut, 0, skipFrames = 1024)
        assertTrue("60Hz boosted (+9-3=+6dB) should strongly exceed 3.6kHz cut (-6-3=-9dB)", lowRms > highRms * 3.0)

        // 16-bit PCM support & high sample rate (96 kHz)
        val shorts = ShortArray(2048 * 2) { idx -> (sin(2.0 * PI * 60.0 * (idx / 2) / 96_000) * 6000).toInt().toShort() }
        val shortOut = processShorts(eq, shorts, sampleRateHz = 96_000)
        assertEquals(shorts.size, shortOut.size)

        // Bit-perfect bypass
        eq.bitPerfectBypass = true
        assertBitPerfectRawPassthrough(eq)
    }

    // ------------------------------------------------------------------------
    // 3. Stage3DAudioProcessor
    // ------------------------------------------------------------------------

    @Test
    fun stage3DProcessesPresetsAzimuthDampingTelemetryAndBitPerfectBypass() {
        val stage = Stage3DAudioProcessor()
        // Default OFF -> bit-identical passthrough
        assertBitPerfectRawPassthrough(stage)

        // ConcertHall vs Off + 6-band telemetry
        stage.applyPreset(Stage3DAudioProcessor.Preset.CONCERT_HALL)
        val stereoPing = generateStereoSine(4096, 48_000, 1000.0, ampL = 0.45f, ampR = 0.45f)
        val hallOut = processFloat(stage, stereoPing, sampleRateHz = 48_000)
        assertAllFinite(hallOut, "Stage3D hall")
        val telemetry = stage.getBandTelemetry()
        assertEquals(6, telemetry.size)
        assertTrue("1kHz band telemetry should be active", telemetry[2] > 0.25f)

        // Flush resets telemetry to zero
        stage.flush()
        val flushedTelemetry = FloatArray(6)
        stage.readBandTelemetry(flushedTelemetry)
        assertTrue(flushedTelemetry.all { it == 0f })

        // Azimuth +90 deg shifts energy toward Right channel (Woodworth ITD + ILD + head shadow)
        stage.applyConfig(
            Stage3DConfig(
                enabled = true,
                preset = Stage3DPreset.STUDIO,
                azimuthDeg = 90f,
                elevationDeg = 20f,
                width = 0.65f,
                depth = 0.30f,
                roomSize = 0.45f,
                roomAmount = 0.15f,
                wallMaterial = Stage3DWallMaterial.WOOD,
                speakerSafe = false
            )
        )
        val monoCenter = generateStereoSine(4096, 48_000, 3000.0, ampL = 0.4f, ampR = 0.4f)
        val rightShifted = processFloat(stage, monoCenter, sampleRateHz = 48_000)
        val rmsL = rmsChannel(rightShifted, 0, skipFrames = 1024)
        val rmsR = rmsChannel(rightShifted, 1, skipFrames = 1024)
        assertTrue("Azimuth +90 should make R ($rmsR) clearly louder than shadowed L ($rmsL)", rmsR > rmsL * 1.8)

        // Concrete wall material preserves more high-frequency reflection energy than Soft material
        stage.applyConfig(
            Stage3DConfig(
                enabled = true,
                preset = Stage3DPreset.CONCERT_HALL,
                width = 0.8f,
                depth = 0.6f,
                roomSize = 0.7f,
                roomAmount = 0.8f,
                wallMaterial = Stage3DWallMaterial.SOFT
            )
        )
        val highTone = generateStereoSine(4096, 48_000, 7500.0, ampL = 0.4f, ampR = 0.4f)
        val softOut = processFloat(stage, highTone)
        val softRms = rmsChannel(softOut, 0, skipFrames = 1500)

        stage.setWallMaterial(Stage3DWallMaterial.CONCRETE)
        val concreteOut = processFloat(stage, highTone)
        val concreteRms = rmsChannel(concreteOut, 0, skipFrames = 1500)
        assertTrue("Concrete ($concreteRms) should retain more HF reflection energy than Soft ($softRms)", concreteRms > softRms)

        // 16-bit PCM & NaN/Inf resilience
        val poisoned = FloatArray(1024) { idx -> if (idx % 97 == 0) Float.NaN else if (idx % 131 == 0) Float.POSITIVE_INFINITY else 0.25f }
        assertAllFinite(processFloat(stage, poisoned), "Stage3D poisoned")
        val shortIn = ShortArray(2048) { ((it % 64) * 300 - 9600).toShort() }
        assertEquals(shortIn.size, processShorts(stage, shortIn).size)

        // Bit-perfect bypass
        stage.bitPerfectBypass = true
        assertBitPerfectRawPassthrough(stage)
    }

    // ------------------------------------------------------------------------
    // 4. CrossfeedAudioProcessor
    // ------------------------------------------------------------------------

    @Test
    fun crossfeedFeedsLowFrequenciesAcrossChannelsAndPreservesMonoBalance() {
        val xf = CrossfeedAudioProcessor()
        assertBitPerfectRawPassthrough(xf)

        xf.applyConfig(CrossfeedConfig(enabled = true, strength = 0.8f, cutoffHz = 700f))

        // Hard-panned Left 150 Hz -> leaks into Right
        val leftLow = generateStereoSine(4096, 48_000, 150.0, ampL = 0.6f, ampR = 0.0f)
        val outLow = processFloat(xf, leftLow)
        val leakLowR = rmsChannel(outLow, 1, skipFrames = 1024)

        // Hard-panned Left 8 kHz -> LPF attenuates cross-leak significantly
        val leftHigh = generateStereoSine(4096, 48_000, 8000.0, ampL = 0.6f, ampR = 0.0f)
        val outHigh = processFloat(xf, leftHigh)
        val leakHighR = rmsChannel(outHigh, 1, skipFrames = 1024)

        assertTrue("150Hz cross-leak ($leakLowR) must exceed 8kHz cross-leak ($leakHighR)", leakLowR > leakHighR * 4.0)

        // Centered mono remains tonally balanced across low & high due to high-shelf compensation
        val monoLow = generateStereoSine(4096, 48_000, 150.0, ampL = 0.4f, ampR = 0.4f)
        val monoHigh = generateStereoSine(4096, 48_000, 5000.0, ampL = 0.4f, ampR = 0.4f)
        val monoLowRms = rmsChannel(processFloat(xf, monoLow), 0, skipFrames = 1024)
        val monoHighRms = rmsChannel(processFloat(xf, monoHigh), 0, skipFrames = 1024)
        assertEquals(monoLowRms, monoHighRms, 0.04)

        xf.bitPerfectBypass = true
        assertBitPerfectRawPassthrough(xf)
    }

    // ------------------------------------------------------------------------
    // 5. VoiceClarityAudioProcessor
    // ------------------------------------------------------------------------

    @Test
    fun voiceClarityCutsRumbleBoostsPresenceCompressesPeaksAndBypasses() {
        val vc = VoiceClarityAudioProcessor()
        vc.applyConfig(VoiceClarityConfig(enabled = true, autoForAudiobooks = true, amount = 0.8f))

        // 30 Hz rumble (mono 1ch) should be heavily attenuated by 85 Hz HPF
        val rumble = FloatArray(4096) { i -> (sin(2.0 * PI * 30.0 * i / 48_000) * 0.25).toFloat() }
        val rumbleOut = processFloat(vc, rumble, channels = 1)
        val rumbleInRms = rmsChannel(rumble, 0, channels = 1, skipFrames = 1024)
        val rumbleOutRms = rmsChannel(rumbleOut, 0, channels = 1, skipFrames = 1024)
        assertTrue("85Hz HPF must cut 30Hz rumble ($rumbleOutRms vs $rumbleInRms)", rumbleOutRms < rumbleInRms * 0.30)

        // Loud 2.8 kHz speech signal engages soft-knee compression & reports gainReductionDb > 0
        val loudSpeech = generateStereoSine(4096, 48_000, 2800.0, ampL = 0.7f, ampR = 0.7f)
        val speechOut = processFloat(vc, loudSpeech, channels = 2)
        assertAllFinite(speechOut)
        assertTrue("Compressor GR telemetry must be positive", vc.gainReductionDb > 0.5f)

        vc.flush()
        assertEquals(0f, vc.gainReductionDb, 0.001f)

        vc.bitPerfectBypass = true
        assertBitPerfectRawPassthrough(vc)
    }

    // ------------------------------------------------------------------------
    // 6. VintageWarmthAudioProcessor
    // ------------------------------------------------------------------------

    @Test
    fun vintageWarmthCollapsesSubBassSideAddsHarmonicsAndBypasses() {
        val vw = VintageWarmthAudioProcessor()
        vw.applyConfig(
            MonoBassConfig(enabled = true, cutoffHz = 100f),
            TapeWarmthConfig(enabled = true, amount = 0.75f, mode = WarmthMode.TUBE, oversample2x = true)
        )
        vw.warmthBlend = 0.85f

        // Pure out-of-phase 50 Hz (L = +s, R = -s) -> Mono-Bass must collapse L-R side energy
        val antiPhaseBass = generateStereoSine(8192, 48_000, 50.0, ampL = 0.4f, ampR = 0.4f, phaseOffsetR = PI)
        val monoBassOut = processFloat(vw, antiPhaseBass)
        var sideEnergyOut = 0.0
        for (f in 2048 until 8192) {
            val side = 0.5 * (monoBassOut[f * 2] - monoBassOut[f * 2 + 1])
            sideEnergyOut += side * side
        }
        val sideRmsOut = sqrt(sideEnergyOut / (8192 - 2048))
        assertTrue("Mono-Bass <100Hz must collapse anti-phase 50Hz side energy ($sideRmsOut)", sideRmsOut < 0.06)

        // Tape mode 1x/2x saturation softens high-amplitude peaks without producing NaNs
        vw.monoBassEnabled = false
        vw.warmthMode = VintageWarmthAudioProcessor.WarmthMode.TAPE
        vw.oversamplingFactor = 2
        val hotSine = generateStereoSine(4096, 48_000, 1000.0, ampL = 0.9f, ampR = 0.9f)
        val tapeOut = processFloat(vw, hotSine)
        assertAllFinite(tapeOut)
        val maxAbs = tapeOut.maxOf { abs(it) }
        assertTrue("Tape soft saturation should gently compress 0.9 peak ($maxAbs)", maxAbs < 0.85f)

        vw.bitPerfectBypass = true
        assertBitPerfectRawPassthrough(vw)
    }

    // ------------------------------------------------------------------------
    // 7. EightDRotationAudioProcessor
    // ------------------------------------------------------------------------

    @Test
    fun eightDRotationPansWithConstantPowerAndResetsPhaseCleanly() {
        val rot = EightDRotationAudioProcessor()
        assertBitPerfectRawPassthrough(rot)

        rot.applyConfig(EightDRotationConfig(enabled = true, rateHz = 0.5f, depth = 1.0f)) // 2s full cycle -> 1s half cycle
        val frames = 48_000 // 1.0 second at 48 kHz = half LFO cycle (0 -> +1 -> 0)
        val input = FloatArray(frames * 2) { 0.5f } // constant centered DC/envelope test
        val out = processFloat(rot, input, sampleRateHz = 48_000)
        assertAllFinite(out)

        // At 0.25s (frame 12_000), sin(pi/2) = +1 -> pan right: R > L, while L^2 + R^2 remains constant = 0.5
        val qIdx = 12_000 * 2
        val qL = out[qIdx]
        val qR = out[qIdx + 1]
        assertTrue("At +90deg LFO phase, R ($qR) must exceed L ($qL)", qR > qL + 0.5f)
        assertEquals(0.5f, qL * qL + qR * qR, 0.01f)

        rot.bitPerfectBypass = true
        assertBitPerfectRawPassthrough(rot)
    }

    // ------------------------------------------------------------------------
    // 8. LookaheadLimiterAudioProcessor
    // ------------------------------------------------------------------------

    @Test
    fun lookaheadLimiterCapsPeaksAtMinusHalfDbTpWithoutOvershoot() {
        val limiter = LookaheadLimiterAudioProcessor()
        assertEquals(0.944f, LookaheadLimiterAudioProcessor.MAX_CEILING_LINEAR, 0.0001f)

        // Quiet audio passes under ceiling with 0 dB gain reduction
        val quiet = generateStereoSine(4096, 48_000, 1000.0, ampL = 0.3f, ampR = 0.3f)
        val quietOut = processFloat(limiter, quiet, drainEos = true)
        assertAllFinite(quietOut)
        assertEquals(0f, limiter.gainReductionDb, 0.001f)
        assertEquals(quiet.size, quietOut.size)

        // Sudden +8 dBFS transient burst (2.5f amplitude) must NEVER exceed 0.944f
        val hotBurst = FloatArray(4096 * 2) { idx ->
            val frame = idx / 2
            if (frame in 600 until 2000) 2.5f * sin(2.0 * PI * 440.0 * frame / 48_000).toFloat() else 0.1f
        }
        val limitedOut = processFloat(limiter, hotBurst, sampleRateHz = 48_000, drainEos = true)
        assertAllFinite(limitedOut)
        assertEquals(hotBurst.size, limitedOut.size)
        val peak = limitedOut.maxOf { abs(it) }
        assertTrue("Limiter output peak ($peak) must be <= 0.944f (-0.5 dBTP)", peak <= 0.94401f)
        assertTrue("Limiter output should still preserve program loudness > 0.7f ($peak)", peak > 0.70f)
        assertTrue("Gain reduction telemetry should be > 4 dB", limiter.gainReductionDb > 4.0f)

        limiter.flush()
        assertEquals(0f, limiter.gainReductionDb, 0.001f)

        // PCM_16BIT capped cleanly as well
        val hotShorts = ShortArray(4096 * 2) { Short.MAX_VALUE }
        val shortOut = processShorts(limiter, hotShorts, drainEos = true)
        val maxShort = shortOut.maxOf { abs(it.toInt()) }
        assertTrue("16-bit limiter output max ($maxShort) must stay <= 30940 (~0.944 * 32767)", maxShort <= 30950)

        limiter.bitPerfectBypass = true
        assertBitPerfectRawPassthrough(limiter)
    }

    // ------------------------------------------------------------------------
    // 9. ReplayGainProcessor (bounded 0..+3 dB loudness boost + bitPerfectBypass)
    // ------------------------------------------------------------------------

    @Test
    fun replayGainAppliesBoundedLoudnessBoostAndBitPerfectBypass() {
        val info = ReplayGainInfo(trackGainDb = -6.0f, trackPeak = 0.8f)
        val s0 = ReplayGainTagParser.computeScalar(info, ReplayGainMode.TRACK, loudnessBoostDb = 0f)
        val s3 = ReplayGainTagParser.computeScalar(info, ReplayGainMode.TRACK, loudnessBoostDb = 3f)
        val s9 = ReplayGainTagParser.computeScalar(info, ReplayGainMode.TRACK, loudnessBoostDb = 9f) // must clamp to +3 dB
        assertEquals(s3, s9, 0.0001f)
        assertEquals(10f.pow(-3f / 20f), s3, 0.005f)
        assertTrue(s3 > s0)

        val rg = ReplayGainAudioProcessor()
        rg.gainScalar = 1.0f
        rg.loudnessBoostDb = 10.0f // must clamp at +3 dB
        assertEquals(10f.pow(3f / 20f), rg.effectiveScalar(), 0.001f)

        val inSamples = FloatArray(1024) { 0.5f }
        val boosted = processFloat(rg, inSamples)
        assertAllFinite(boosted)
        assertEquals(0.5f * 10f.pow(3f / 20f), boosted[512], 0.002f) // float headroom preserved above 0.5*1.41

        rg.bitPerfectBypass = true
        assertBitPerfectRawPassthrough(rg)
    }

    // ------------------------------------------------------------------------
    // 10. Full 32-Bit Float DSP Chain Integration & NaN Immunity
    // ------------------------------------------------------------------------

    @Test
    fun fullDspChainProcessesFloatPipelineSafelyUnderExtremeLoad() {
        val replayGain = ReplayGainAudioProcessor().apply { loudnessBoostDb = 3.0f }
        val eq = ParametricEqAudioProcessor().apply { setManualBandLevelsMb(listOf(600, 200, 0, 300, 400)) }
        val crossfeed = CrossfeedAudioProcessor().apply { enabled = true; strength = 0.45f }
        val stage3D = Stage3DAudioProcessor().apply { applyPreset(Stage3DAudioProcessor.Preset.CONCERT_HALL) }
        val voice = VoiceClarityAudioProcessor().apply { enabled = true }
        val warmth = VintageWarmthAudioProcessor().apply {
            monoBassEnabled = true
            warmthEnabled = true
            oversamplingFactor = 2
        }
        val rot = EightDRotationAudioProcessor().apply { enabled = true; rateHz = 0.25f }
        val limiter = LookaheadLimiterAudioProcessor().apply { enabled = true }

        val chain = listOf(replayGain, eq, crossfeed, stage3D, voice, warmth, rot, limiter)
        val fmt = AudioFormat(48_000, 2, C.ENCODING_PCM_FLOAT)
        chain.forEach {
            it.configure(fmt)
            it.flush()
        }

        val input = FloatArray(4096 * 2) { i ->
            when {
                i == 100 -> Float.NaN
                i == 250 -> Float.NEGATIVE_INFINITY
                else -> (0.95 * sin(2.0 * PI * 110.0 * (i / 2) / 48_000)).toFloat()
            }
        }
        var currentBuffer = floatBuffer(input)
        chain.forEach { proc ->
            proc.queueInput(currentBuffer)
            currentBuffer = proc.output
        }
        val finalSamples = readFloatArray(currentBuffer)
        assertAllFinite(finalSamples, "Full DSP Chain")
        val maxPeak = finalSamples.maxOf { abs(it) }
        assertTrue("Full chain output peak ($maxPeak) must be capped <= 0.944f", maxPeak <= 0.94401f)

        // Toggle bitPerfectBypass across the full chain -> bit-identical pass-through
        val rawIn = floatBuffer(floatArrayOf(0.11f, -0.22f, 0.33f, -0.44f, 0.55f, -0.66f, -0.0f, 0.99f))
        val expected = copyBytes(rawIn)
        chain.forEach {
            it.flush()
            when (it) {
                is ReplayGainAudioProcessor -> it.bitPerfectBypass = true
                is ParametricEqAudioProcessor -> it.bitPerfectBypass = true
                is CrossfeedAudioProcessor -> it.bitPerfectBypass = true
                is Stage3DAudioProcessor -> it.bitPerfectBypass = true
                is VoiceClarityAudioProcessor -> it.bitPerfectBypass = true
                is VintageWarmthAudioProcessor -> it.bitPerfectBypass = true
                is EightDRotationAudioProcessor -> it.bitPerfectBypass = true
                is LookaheadLimiterAudioProcessor -> it.bitPerfectBypass = true
            }
        }
        var bypassBuf = rawIn
        chain.forEach { proc ->
            proc.queueInput(bypassBuf)
            bypassBuf = proc.output
        }
        assertArrayEquals("Full DSP chain bitPerfectBypass must preserve exact bytes", expected, copyBytes(bypassBuf))
    }
}
