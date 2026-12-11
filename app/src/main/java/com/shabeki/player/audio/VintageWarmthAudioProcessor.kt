package com.shabeki.player.audio

import androidx.annotation.OptIn
import androidx.media3.common.audio.AudioProcessor.AudioFormat
import androidx.media3.common.util.UnstableApi
import com.shabeki.player.data.model.MonoBassConfig
import com.shabeki.player.data.model.TapeWarmthConfig
import kotlin.math.abs

/**
 * Analog vinyl & tube warmth processor:
 * - Phase-coherent Mono-Bass (< 80–120 Hz) via 24 dB/oct Linkwitz-style HPF on the stereo Side channel
 * - 1x / 2x oversampled Tube (asymmetric 2nd+3rd harmonic + DC blocker) or Tape (symmetric odd harmonic) saturation
 * - Parallel dry/wet warmth blend
 */
@OptIn(UnstableApi::class)
class VintageWarmthAudioProcessor : ShabekiFloatDspProcessor() {

    enum class WarmthMode {
        TUBE,
        TAPE
    }

    @Volatile
    var monoBassEnabled: Boolean = false

    @Volatile
    var monoBassCutoffHz: Float = 100f

    @Volatile
    var warmthEnabled: Boolean = false

    @Volatile
    var warmthMode: WarmthMode = WarmthMode.TUBE

    @Volatile
    var warmthAmount: Float = 0.35f

    @Volatile
    var warmthBlend: Float = 0.75f

    @Volatile
    var oversamplingFactor: Int = 2

    fun applyConfig(monoBass: MonoBassConfig, warmth: TapeWarmthConfig) {
        monoBassEnabled = monoBass.enabled
        monoBassCutoffHz = monoBass.cutoffHz
        warmthEnabled = warmth.enabled
        warmthAmount = warmth.amount
        warmthMode = when (warmth.mode) {
            com.shabeki.player.data.model.WarmthMode.TUBE -> WarmthMode.TUBE
            com.shabeki.player.data.model.WarmthMode.TAPE -> WarmthMode.TAPE
        }
        oversamplingFactor = if (warmth.oversample2x) 2 else 1
    }

    private val sideHpf1 = BiquadFilter()
    private val sideHpf2 = BiquadFilter()

    private var prevIn = FloatArray(0)
    private var upLpf = emptyArray<BiquadFilter>()
    private var downLpf = emptyArray<BiquadFilter>()
    private var dcBlocker = emptyArray<BiquadFilter>()
    private var toneHigh = emptyArray<BiquadFilter>()
    private var toneLow = emptyArray<BiquadFilter>()

    private var appliedSampleRateHz = 0
    private var appliedMonoCutoffHz = -1f
    private var appliedWarmthAmount = -1f
    private var appliedWarmthMode: WarmthMode? = null
    private var wasBypassed = false

    override fun isDspActive(): Boolean {
        val warmthActive = warmthEnabled &&
            warmthAmount.coerceIn(0f, 1f) > 0.005f &&
            warmthBlend.coerceIn(0f, 1f) > 0.005f
        return monoBassEnabled || warmthActive
    }

    override fun onFormatConfigured(format: AudioFormat) {
        ensureChannelStates(format.channelCount)
    }

    override fun onStateReset() {
        sideHpf1.reset()
        sideHpf2.reset()
        prevIn.fill(0f)
        for (f in upLpf) f.reset()
        for (f in downLpf) f.reset()
        for (f in dcBlocker) f.reset()
        for (f in toneHigh) f.reset()
        for (f in toneLow) f.reset()
    }

    override fun onBypassed() {
        if (!wasBypassed) {
            onStateReset()
            wasBypassed = true
        }
    }

    override fun processFloatBlock(
        buffer: FloatArray,
        frameCount: Int,
        channelCount: Int,
        sampleRateHz: Int
    ) {
        wasBypassed = false
        ensureChannelStates(channelCount)
        syncFiltersIfNeeded(sampleRateHz)

        val applyMonoBass = monoBassEnabled && channelCount >= 2
        val safeAmount = DspMath.sanitizeFinite(warmthAmount).coerceIn(0f, 1f)
        val safeBlend = DspMath.sanitizeFinite(warmthBlend).coerceIn(0f, 1f)
        val applyWarmth = warmthEnabled && safeAmount > 0.005f && safeBlend > 0.005f
        val mode = warmthMode
        val os2x = oversamplingFactor >= 2
        val drive = if (mode == WarmthMode.TUBE) 1f + safeAmount * 4.2f else 1f + safeAmount * 3.6f
        val bias = if (mode == WarmthMode.TUBE) 0.16f * safeAmount else 0f
        val tBias = if (bias > 0f) DspMath.fastTanh(bias) else 0f
        val invGain = 1f / (drive * (1f - tBias * tBias).coerceAtLeast(0.5f))

        for (f in 0 until frameCount) {
            val base = f * channelCount
            if (applyMonoBass) {
                val l = buffer[base]
                val r = buffer[base + 1]
                val mid = 0.5f * (l + r)
                val side = 0.5f * (l - r)
                val filteredSide = sideHpf2.process(sideHpf1.process(side))
                buffer[base] = mid + filteredSide
                buffer[base + 1] = mid - filteredSide
            }

            if (applyWarmth) {
                for (ch in 0 until channelCount) {
                    val x = buffer[base + ch]
                    var wet = if (os2x) {
                        val interp = 0.5f * (prevIn[ch] + x)
                        prevIn[ch] = x
                        val up = upLpf[ch]
                        val u0 = up.process(interp)
                        val u1 = up.process(x)
                        val s0 = shapeSample(u0, drive, bias, tBias, invGain)
                        val s1 = shapeSample(u1, drive, bias, tBias, invGain)
                        val down = downLpf[ch]
                        down.process(s0)
                        down.process(s1)
                    } else {
                        prevIn[ch] = x
                        shapeSample(x, drive, bias, tBias, invGain)
                    }

                    wet = dcBlocker[ch].process(wet)
                    // The colour comes from the tone shelves, which act on the whole mix. Saturation alone only
                    // squashes peaks, which is far too quiet a change to hear on ordinary music.
                    val mixed = x * (1f - safeBlend) + wet * safeBlend
                    buffer[base + ch] = DspMath.sanitizeFinite(toneHigh[ch].process(toneLow[ch].process(mixed)))
                }
            }
        }
    }

    private fun shapeSample(
        x: Float,
        drive: Float,
        bias: Float,
        tBias: Float,
        invGain: Float
    ): Float {
        return if (bias > 0f) {
            (DspMath.fastTanh(x * drive + bias) - tBias) * invGain
        } else {
            DspMath.fastTanh(x * drive) * invGain
        }
    }

    private fun ensureChannelStates(channels: Int) {
        val safeChannels = channels.coerceAtLeast(1)
        if (prevIn.size != safeChannels) {
            prevIn = FloatArray(safeChannels)
            upLpf = Array(safeChannels) { BiquadFilter() }
            downLpf = Array(safeChannels) { BiquadFilter() }
            dcBlocker = Array(safeChannels) { BiquadFilter() }
            toneHigh = Array(safeChannels) { BiquadFilter() }
            toneLow = Array(safeChannels) { BiquadFilter() }
            appliedSampleRateHz = 0
        }
    }

    private fun syncFiltersIfNeeded(sampleRateHz: Int) {
        val safeCutoff = DspMath.sanitizeFinite(monoBassCutoffHz).coerceIn(60f, 160f)
        val safeAmount = DspMath.sanitizeFinite(warmthAmount).coerceIn(0f, 1f)
        val mode = warmthMode

        if (sampleRateHz == appliedSampleRateHz &&
            abs(safeCutoff - appliedMonoCutoffHz) < 0.5f &&
            abs(safeAmount - appliedWarmthAmount) < 1e-3f &&
            mode == appliedWarmthMode
        ) {
            return
        }

        val sideCoeffs = BiquadDesign.compute(
            type = BiquadType.HIGH_PASS,
            sampleRateHz = sampleRateHz,
            freqHz = safeCutoff,
            q = DspMath.INV_SQRT2
        )
        sideHpf1.coeffs = sideCoeffs
        sideHpf2.coeffs = sideCoeffs

        val osRate = sampleRateHz * 2
        val aaCoeffs = BiquadDesign.compute(
            type = BiquadType.LOW_PASS,
            sampleRateHz = osRate,
            freqHz = sampleRateHz * 0.43f,
            q = DspMath.INV_SQRT2
        )
        val dcCoeffs = BiquadDesign.compute(
            type = BiquadType.HIGH_PASS,
            sampleRateHz = sampleRateHz,
            freqHz = 12f,
            q = DspMath.INV_SQRT2
        )
        // Tape: fuller low end ("head bump") and a softer top. Tube: a warm lower mid and a gentler top roll-off.
        val tape = mode == WarmthMode.TAPE
        val lowCoeffs = BiquadDesign.compute(
            type = BiquadType.LOW_SHELF,
            sampleRateHz = sampleRateHz,
            freqHz = if (tape) 110f else 140f,
            q = DspMath.INV_SQRT2,
            gainDb = (if (tape) 6.0f else 5.0f) * safeAmount
        )
        val highCoeffs = BiquadDesign.compute(
            type = BiquadType.HIGH_SHELF,
            sampleRateHz = sampleRateHz,
            freqHz = if (tape) 7_500f else 10_000f,
            q = DspMath.INV_SQRT2,
            gainDb = (if (tape) -7.0f else -3.5f) * safeAmount
        )

        for (ch in upLpf.indices) {
            upLpf[ch].coeffs = aaCoeffs
            downLpf[ch].coeffs = aaCoeffs
            dcBlocker[ch].coeffs = dcCoeffs
            toneLow[ch].coeffs = lowCoeffs
            toneHigh[ch].coeffs = highCoeffs
        }

        appliedSampleRateHz = sampleRateHz
        appliedMonoCutoffHz = safeCutoff
        appliedWarmthAmount = safeAmount
        appliedWarmthMode = mode
    }
}
