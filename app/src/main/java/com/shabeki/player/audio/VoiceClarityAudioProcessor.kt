package com.shabeki.player.audio

import androidx.annotation.OptIn
import androidx.media3.common.audio.AudioProcessor.AudioFormat
import androidx.media3.common.util.UnstableApi
import com.shabeki.player.data.model.VoiceClarityConfig
import kotlin.math.abs
import kotlin.math.max

/**
 * Spoken-word & audiobook clarity processor:
 * - 85 Hz Butterworth high-pass filter to clear desk/mic rumble
 * - ~2.8 kHz presence peaking filter for consonant articulation
 * - Channel-linked soft-knee dynamics compressor with gentle makeup gain
 */
@OptIn(UnstableApi::class)
class VoiceClarityAudioProcessor : ShabekiFloatDspProcessor() {

    @Volatile
    var enabled: Boolean = false

    @Volatile
    var amount: Float = 0.65f

    @Volatile
    var highPassHz: Float = 85f

    @Volatile
    var presenceHz: Float = 2800f

    @Volatile
    var gainReductionDb: Float = 0f
        private set

    fun applyConfig(config: VoiceClarityConfig, forceActive: Boolean = false) {
        enabled = config.enabled || forceActive
        amount = config.amount
    }

    private var hpfFilters: Array<BiquadFilter> = emptyArray()
    private var presenceFilters: Array<BiquadFilter> = emptyArray()

    private var appliedSampleRateHz = 0
    private var appliedAmount = -1f
    private var appliedHpfHz = -1f
    private var appliedPresenceHz = -1f

    private var envelope = 0f
    private var attackAlpha = 0f
    private var releaseAlpha = 0f
    private var wasBypassed = false

    override fun isDspActive(): Boolean = enabled

    override fun onFormatConfigured(format: AudioFormat) {
        ensureFilterArrays(format.channelCount)
    }

    override fun onStateReset() {
        for (f in hpfFilters) f.reset()
        for (f in presenceFilters) f.reset()
        envelope = 0f
        gainReductionDb = 0f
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
        ensureFilterArrays(channelCount)
        syncFiltersIfNeeded(sampleRateHz)

        val safeAmount = DspMath.sanitizeFinite(amount).coerceIn(0f, 1f)
        val thresholdDb = -18f - 6f * safeAmount
        val ratio = 1.8f + 1.8f * safeAmount
        val kneeDb = 6f
        val halfKnee = kneeDb * 0.5f
        val slope = (1f / ratio) - 1f
        val makeupDb = 2.4f * safeAmount

        var maxGrDb = 0f

        for (f in 0 until frameCount) {
            val base = f * channelCount
            var framePeak = 0f

            for (ch in 0 until channelCount) {
                var x = hpfFilters[ch].process(buffer[base + ch])
                x = presenceFilters[ch].process(x)
                buffer[base + ch] = x
                framePeak = max(framePeak, abs(x))
            }

            val alpha = if (framePeak > envelope) attackAlpha else releaseAlpha
            envelope += alpha * (framePeak - envelope)
            if (envelope < 1e-12f) envelope = 0f

            val envDb = DspMath.linearToDb(envelope, floorDb = -96f)
            val over = envDb - thresholdDb
            val compressedDb = when {
                2f * over < -kneeDb -> envDb
                2f * abs(over) <= kneeDb -> {
                    val delta = over + halfKnee
                    envDb + slope * (delta * delta) / (2f * kneeDb)
                }
                else -> thresholdDb + over / ratio
            }

            val reductionDb = (envDb - compressedDb).coerceAtLeast(0f)
            if (reductionDb > maxGrDb) maxGrDb = reductionDb

            val totalGain = DspMath.dbToLinear(compressedDb - envDb + makeupDb)
            for (ch in 0 until channelCount) {
                buffer[base + ch] = DspMath.sanitizeFinite(buffer[base + ch] * totalGain)
            }
        }

        gainReductionDb = maxGrDb
    }

    private fun ensureFilterArrays(channels: Int) {
        val safeChannels = channels.coerceAtLeast(1)
        if (hpfFilters.size != safeChannels) {
            hpfFilters = Array(safeChannels) { BiquadFilter() }
            presenceFilters = Array(safeChannels) { BiquadFilter() }
            appliedSampleRateHz = 0
        }
    }

    private fun syncFiltersIfNeeded(sampleRateHz: Int) {
        val safeAmount = DspMath.sanitizeFinite(amount).coerceIn(0f, 1f)
        val safeHpf = DspMath.sanitizeFinite(highPassHz).coerceIn(40f, 200f)
        val safePres = DspMath.sanitizeFinite(presenceHz).coerceIn(1400f, 5000f)

        if (sampleRateHz == appliedSampleRateHz &&
            abs(safeAmount - appliedAmount) < 1e-4f &&
            abs(safeHpf - appliedHpfHz) < 0.5f &&
            abs(safePres - appliedPresenceHz) < 1f
        ) {
            return
        }

        val hpfCoeffs = BiquadDesign.compute(
            type = BiquadType.HIGH_PASS,
            sampleRateHz = sampleRateHz,
            freqHz = safeHpf,
            q = DspMath.INV_SQRT2
        )
        val presenceGainDb = 1.5f + 3.0f * safeAmount
        val presCoeffs = BiquadDesign.compute(
            type = BiquadType.PEAKING,
            sampleRateHz = sampleRateHz,
            freqHz = safePres,
            q = 1.1f,
            gainDb = presenceGainDb
        )

        for (ch in hpfFilters.indices) {
            hpfFilters[ch].coeffs = hpfCoeffs
            presenceFilters[ch].coeffs = presCoeffs
        }

        attackAlpha = DspMath.onePoleAlpha(0.005f, sampleRateHz.toFloat())
        releaseAlpha = DspMath.onePoleAlpha(0.095f, sampleRateHz.toFloat())

        appliedSampleRateHz = sampleRateHz
        appliedAmount = safeAmount
        appliedHpfHz = safeHpf
        appliedPresenceHz = safePres
    }
}
