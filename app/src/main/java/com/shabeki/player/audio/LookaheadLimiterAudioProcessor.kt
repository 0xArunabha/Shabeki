package com.shabeki.player.audio

import androidx.annotation.OptIn
import androidx.media3.common.audio.AudioProcessor.AudioFormat
import androidx.media3.common.util.UnstableApi
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * ~5 ms lookahead brickwall limiter capped at -0.5 dBTP (0.944f) with volatile gain reduction telemetry.
 * Prevents inter-stage float headroom peaks from clipping at the DAC/AudioTrack output.
 */
@OptIn(UnstableApi::class)
class LookaheadLimiterAudioProcessor : ShabekiFloatDspProcessor() {

    @Volatile
    var enabled: Boolean = true

    @Volatile
    var ceilingLinear: Float = DEFAULT_CEILING_LINEAR

    @Volatile
    var gainReductionDb: Float = 0f
        private set

    private var lookaheadFrames: Int = 240
    private var ringChannels: Int = 2
    private var delayRing = FloatArray(240 * 2)
    private var ringWritePos: Int = 0
    private var framesBuffered: Long = 0L

    // Monotonic decreasing deque for O(1) sliding-window peak detection
    private var dequeIdx = LongArray(248)
    private var dequeVal = FloatArray(248)
    private var dequeHead = 0
    private var dequeSize = 0
    private var inSampleIndex = 0L
    private var outSampleIndex = 0L

    private var currentGain = 1.0f
    private var attackAlpha = 0.05f
    private var releaseAlpha = 0.0004f
    private var grDisplayAlpha = 0.002f
    private var smoothedGrDb = 0f
    private var appliedSampleRateHz = 0
    private var drainScratch = FloatArray(0)
    private var delayedScratch = FloatArray(2)

    override fun isDspActive(): Boolean = enabled

    override fun onFormatConfigured(format: AudioFormat) {
        ensureBuffers(format.sampleRate, format.channelCount)
    }

    override fun onStateReset() {
        resetStreamBuffers()
        smoothedGrDb = 0f
        gainReductionDb = 0f
    }

    private fun resetStreamBuffers() {
        delayRing.fill(0f)
        dequeIdx.fill(0L)
        dequeVal.fill(0f)
        delayedScratch.fill(0f)
        ringWritePos = 0
        framesBuffered = 0L
        dequeHead = 0
        dequeSize = 0
        inSampleIndex = 0L
        outSampleIndex = 0L
        currentGain = 1.0f
    }

    override fun onBypassed() {
        if (framesBuffered > 0L || gainReductionDb != 0f || smoothedGrDb != 0f) {
            onStateReset()
        }
    }

    override fun processFloatBlock(
        buffer: FloatArray,
        frameCount: Int,
        channelCount: Int,
        sampleRateHz: Int
    ) {
        processFloatBlockEmitting(buffer, frameCount, channelCount, sampleRateHz)
    }

    override fun processFloatBlockEmitting(
        buffer: FloatArray,
        frameCount: Int,
        channelCount: Int,
        sampleRateHz: Int
    ): Int {
        ensureBuffers(sampleRateHz, channelCount)
        val ceiling = resolvedCeiling()
        var emittedFrames = 0

        for (f in 0 until frameCount) {
            val inBase = f * channelCount
            val outBase = emittedFrames * channelCount
            if (feedFrameAndMaybeEmit(buffer, inBase, outBase, channelCount, ceiling)) {
                emittedFrames++
            }
        }
        gainReductionDb = smoothedGrDb
        return emittedFrames
    }

    override fun onQueueEndOfStream() {
        if (bitPerfectBypass || !enabled) {
            onStateReset()
            return
        }
        val tailFrames = minOf(framesBuffered, lookaheadFrames.toLong()).toInt()
        if (tailFrames <= 0) {
            resetStreamBuffers()
            return
        }
        val channels = inputAudioFormat.channelCount.coerceAtLeast(1)
        val sampleRate = inputAudioFormat.sampleRate.coerceAtLeast(8000)
        ensureBuffers(sampleRate, channels)
        val needed = tailFrames * channels
        if (drainScratch.size < needed) {
            drainScratch = FloatArray(needed)
        }
        val ceiling = resolvedCeiling()
        var readPos = (ringWritePos - tailFrames + lookaheadFrames) % lookaheadFrames
        for (f in 0 until tailFrames) {
            val outBase = f * channels
            val ringBase = readPos * channels
            for (ch in 0 until channels) {
                delayedScratch[ch] = delayRing[ringBase + ch]
                delayRing[ringBase + ch] = 0f
            }
            limitDelayedFrameAndEmit(drainScratch, outBase, channels, ceiling)
            readPos++
            if (readPos >= lookaheadFrames) readPos = 0
        }
        gainReductionDb = smoothedGrDb
        drainFloatFrames(drainScratch, tailFrames, channels)
        resetStreamBuffers()
    }

    private fun resolvedCeiling(): Float {
        val raw = ceilingLinear
        return if (raw.isFinite()) raw.coerceIn(0.1f, MAX_CEILING_LINEAR) else DEFAULT_CEILING_LINEAR
    }

    private fun feedFrameAndMaybeEmit(
        ioBuf: FloatArray,
        inBase: Int,
        outBase: Int,
        channels: Int,
        ceiling: Float
    ): Boolean {
        var inPeak = 0f
        val ringBase = ringWritePos * channels
        for (ch in 0 until channels) {
            val x = DspMath.sanitizeFinite(ioBuf[inBase + ch])
            delayedScratch[ch] = delayRing[ringBase + ch]
            delayRing[ringBase + ch] = x
            inPeak = max(inPeak, abs(x))
        }

        pushPeakToDeque(inSampleIndex, inPeak)
        inSampleIndex++

        ringWritePos++
        if (ringWritePos >= lookaheadFrames) ringWritePos = 0

        if (framesBuffered < lookaheadFrames) {
            updateGainEnvelope(ceiling)
            framesBuffered++
            return false
        }

        framesBuffered++
        limitDelayedFrameAndEmit(ioBuf, outBase, channels, ceiling)
        return true
    }

    private fun pushPeakToDeque(index: Long, peak: Float) {
        val cap = dequeVal.size
        while (dequeSize > 0) {
            val tailIdx = (dequeHead + dequeSize - 1) % cap
            if (dequeVal[tailIdx] <= peak) {
                dequeSize--
            } else {
                break
            }
        }
        val insertIdx = (dequeHead + dequeSize) % cap
        dequeIdx[insertIdx] = index
        dequeVal[insertIdx] = peak
        dequeSize++
    }

    private fun updateGainEnvelope(ceiling: Float) {
        val windowMaxPeak = if (dequeSize > 0) dequeVal[dequeHead] else 0f
        val requiredGain = if (windowMaxPeak > ceiling) (ceiling / windowMaxPeak) else 1.0f
        currentGain = if (requiredGain < currentGain) {
            currentGain + attackAlpha * (requiredGain - currentGain)
        } else {
            currentGain + releaseAlpha * (requiredGain - currentGain)
        }
        currentGain = currentGain.coerceIn(MIN_GAIN, 1.0f)
    }

    private fun limitDelayedFrameAndEmit(
        outBuf: FloatArray,
        outBase: Int,
        channels: Int,
        ceiling: Float
    ) {
        updateGainEnvelope(ceiling)

        var delayedPeak = 0f
        for (ch in 0 until channels) {
            delayedPeak = max(delayedPeak, abs(delayedScratch[ch]))
        }
        val instantaneousMaxGain = if (delayedPeak > ceiling) (ceiling / delayedPeak) else 1.0f
        val appliedGain = min(currentGain, instantaneousMaxGain).coerceIn(MIN_GAIN, 1.0f)
        if (appliedGain < currentGain) {
            currentGain = appliedGain
        }

        for (ch in 0 until channels) {
            val limited = (delayedScratch[ch] * appliedGain).coerceIn(-ceiling, ceiling)
            outBuf[outBase + ch] = DspMath.sanitizeFinite(limited)
        }

        val instGrDb = if (appliedGain < 0.9999f) (-DspMath.linearToDb(appliedGain)).coerceAtLeast(0f) else 0f
        smoothedGrDb = if (instGrDb >= smoothedGrDb) {
            instGrDb
        } else {
            val decayed = smoothedGrDb - (smoothedGrDb - instGrDb) * grDisplayAlpha
            if (decayed < 0.01f) 0f else decayed
        }

        val cap = dequeVal.size
        while (dequeSize > 0 && dequeIdx[dequeHead] <= outSampleIndex) {
            dequeHead = (dequeHead + 1) % cap
            dequeSize--
        }
        outSampleIndex++
    }

    private fun ensureBuffers(sampleRateHz: Int, channels: Int) {
        val sr = sampleRateHz.coerceAtLeast(8000)
        val ch = channels.coerceAtLeast(1)
        val targetLookahead = (sr * (LOOKAHEAD_MS / 1000f)).roundToInt().coerceIn(16, 4096)

        if (delayedScratch.size < ch) {
            delayedScratch = FloatArray(ch)
        }

        if (sr != appliedSampleRateHz || ch != ringChannels || targetLookahead != lookaheadFrames) {
            lookaheadFrames = targetLookahead
            ringChannels = ch
            delayRing = FloatArray(targetLookahead * ch)
            val dequeCap = targetLookahead + 4
            dequeIdx = LongArray(dequeCap)
            dequeVal = FloatArray(dequeCap)
            attackAlpha = DspMath.onePoleAlpha(0.00045f, sr.toFloat())
            releaseAlpha = DspMath.onePoleAlpha(0.065f, sr.toFloat())
            grDisplayAlpha = DspMath.onePoleAlpha(0.14f, sr.toFloat())
            appliedSampleRateHz = sr
            onStateReset()
        }
    }

    companion object {
        const val DEFAULT_CEILING_LINEAR = 0.944f // -0.5 dBTP
        const val MAX_CEILING_LINEAR = 0.944f
        const val LOOKAHEAD_MS = 5.0f
        private const val MIN_GAIN = 1e-5f
    }
}
