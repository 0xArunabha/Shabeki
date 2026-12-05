package com.shabeki.player.audio

import androidx.annotation.OptIn
import androidx.media3.common.audio.AudioProcessor.AudioFormat
import androidx.media3.common.util.UnstableApi
import com.shabeki.player.data.model.CrossfeedConfig
import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.roundToInt

/**
 * Analog Bauer / Meier headphone crossfeed processor.
 * Feeds a low-pass filtered + micro-delayed contralateral signal (~700 Hz) and applies
 * matching high-shelf compensation on the ipsilateral path so centered mono signals remain tonally flat.
 */
@OptIn(UnstableApi::class)
class CrossfeedAudioProcessor : ShabekiFloatDspProcessor() {

    @Volatile
    var enabled: Boolean = false

    @Volatile
    var strength: Float = 0.5f

    @Volatile
    var cutoffHz: Float = 700f

    fun applyConfig(config: CrossfeedConfig) {
        enabled = config.enabled
        strength = config.strength
        cutoffHz = config.cutoffHz
    }

    private val crossLpfL = BiquadFilter()
    private val crossLpfR = BiquadFilter()
    private val directHighShelfL = BiquadFilter()
    private val directHighShelfR = BiquadFilter()

    private var delayBufL = FloatArray(64)
    private var delayBufR = FloatArray(64)
    private var delayWritePos = 0
    private var delaySamples = 11

    private var appliedSampleRateHz = 0
    private var appliedStrength = -1f
    private var appliedCutoffHz = -1f
    private var crossGain = 0f
    private var directScale = 1f
    private var wasBypassed = false

    override fun isDspActive(): Boolean = enabled && strength.coerceIn(0f, 1f) > 0.005f

    override fun onFormatConfigured(format: AudioFormat) {
        ensureDelayBuffer(format.sampleRate)
    }

    override fun onStateReset() {
        crossLpfL.reset()
        crossLpfR.reset()
        directHighShelfL.reset()
        directHighShelfR.reset()
        delayBufL.fill(0f)
        delayBufR.fill(0f)
        delayWritePos = 0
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
        if (channelCount < 2) return
        wasBypassed = false
        syncParametersIfNeeded(sampleRateHz)

        val mask = delayBufL.size - 1
        val dSamp = delaySamples
        val dScale = directScale
        val cGain = crossGain

        for (f in 0 until frameCount) {
            val base = f * channelCount
            val inL = buffer[base]
            val inR = buffer[base + 1]

            delayBufL[delayWritePos] = inL
            delayBufR[delayWritePos] = inR
            val readPos = (delayWritePos - dSamp) and mask
            val delayedL = delayBufL[readPos]
            val delayedR = delayBufR[readPos]
            delayWritePos = (delayWritePos + 1) and mask

            val directL = directHighShelfL.process(inL)
            val directR = directHighShelfR.process(inR)
            val feedFromR = crossLpfL.process(delayedR) * cGain
            val feedFromL = crossLpfR.process(delayedL) * cGain

            buffer[base] = DspMath.sanitizeFinite(dScale * (directL + feedFromR))
            buffer[base + 1] = DspMath.sanitizeFinite(dScale * (directR + feedFromL))
        }
    }

    private fun ensureDelayBuffer(sampleRateHz: Int) {
        val sr = sampleRateHz.coerceAtLeast(8000)
        // ~240 microseconds head-transit micro-ITD delay
        val targetDelay = (sr * 0.00024f).roundToInt().coerceAtLeast(1)
        var pow2 = 32
        while (pow2 <= targetDelay + 4) {
            pow2 = pow2 shl 1
        }
        if (delayBufL.size != pow2) {
            delayBufL = FloatArray(pow2)
            delayBufR = FloatArray(pow2)
            delayWritePos = 0
        }
        delaySamples = targetDelay
    }

    private fun syncParametersIfNeeded(sampleRateHz: Int) {
        val safeStrength = DspMath.sanitizeFinite(strength).coerceIn(0f, 1f)
        val safeCutoff = DspMath.sanitizeFinite(cutoffHz).coerceIn(350f, 1500f)
        if (sampleRateHz == appliedSampleRateHz &&
            abs(safeStrength - appliedStrength) < 1e-4f &&
            abs(safeCutoff - appliedCutoffHz) < 0.5f
        ) {
            return
        }

        ensureDelayBuffer(sampleRateHz)

        // Cross-path gain: ~-14 dB at low strength up to ~-4.8 dB at full strength
        crossGain = 0.16f + 0.42f * safeStrength
        directScale = 1f / (1f + crossGain)
        val shelfBoostDb = (20.0 * log10((1f + crossGain).toDouble())).toFloat()

        val lpfCoeffs = BiquadDesign.compute(
            type = BiquadType.LOW_PASS,
            sampleRateHz = sampleRateHz,
            freqHz = safeCutoff,
            q = DspMath.INV_SQRT2
        )
        val shelfCoeffs = BiquadDesign.compute(
            type = BiquadType.HIGH_SHELF,
            sampleRateHz = sampleRateHz,
            freqHz = safeCutoff,
            q = DspMath.INV_SQRT2,
            gainDb = shelfBoostDb
        )

        crossLpfL.coeffs = lpfCoeffs
        crossLpfR.coeffs = lpfCoeffs
        directHighShelfL.coeffs = shelfCoeffs
        directHighShelfR.coeffs = shelfCoeffs

        appliedSampleRateHz = sampleRateHz
        appliedStrength = safeStrength
        appliedCutoffHz = safeCutoff
    }
}
