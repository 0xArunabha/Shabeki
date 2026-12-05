package com.shabeki.player.audio

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor.AudioFormat
import androidx.media3.common.audio.AudioProcessor.UnhandledAudioFormatException
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import java.nio.ByteBuffer
import kotlin.math.abs

/**
 * Optional analog vinyl surface crackle DSP processor injected into the ExoPlayer sink chain.
 * Off by default and bypassed completely when USB Bit-Perfect mode is active.
 */
@OptIn(UnstableApi::class)
class VinylCrackleAudioProcessor : BaseAudioProcessor() {

    @Volatile
    var enabled: Boolean = false

    @Volatile
    var crackleVolume: Float = 0.25f

    @Volatile
    var bitPerfectBypass: Boolean = false

    private var rngState: Int = 0x6D2B79F5
    private var lpNoiseL: Float = 0f
    private var lpNoiseR: Float = 0f
    private var dustEnv: Float = 0f
    private var dustSign: Float = 1f

    override fun onConfigure(inputAudioFormat: AudioFormat): AudioFormat {
        if (inputAudioFormat.encoding != C.ENCODING_PCM_16BIT &&
            inputAudioFormat.encoding != C.ENCODING_PCM_FLOAT
        ) {
            throw UnhandledAudioFormatException(inputAudioFormat)
        }
        return inputAudioFormat
    }

    override fun onFlush() {
        lpNoiseL = 0f
        lpNoiseR = 0f
        dustEnv = 0f
    }

    override fun onReset() {
        onFlush()
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val remaining = inputBuffer.remaining()
        if (remaining <= 0) return

        val out = replaceOutputBuffer(remaining)
        val vol = crackleVolume.coerceIn(0f, 1f)
        if (!enabled || bitPerfectBypass || vol <= 0.005f) {
            out.put(inputBuffer)
            out.flip()
            return
        }

        val channels = inputAudioFormat.channelCount.coerceAtLeast(1)
        val sampleRate = inputAudioFormat.sampleRate.coerceAtLeast(8000)
        // Sparse dust pop probability calibrated around ~6-10 soft clicks per second
        val clickThreshold = ((sampleRate / 7) and 0x7FFFFFFF).coerceAtLeast(512)
        val hissGain = 0.0045f * vol
        val dustGain = 0.065f * vol

        if (inputAudioFormat.encoding == C.ENCODING_PCM_16BIT) {
            val frames = remaining / (2 * channels)
            for (f in 0 until frames) {
                val (pop, hiss) = nextCracklePair(clickThreshold, hissGain, dustGain)
                for (ch in 0 until channels) {
                    val sampleNorm = inputBuffer.getShort().toFloat() / 32768f
                    val mixed = (sampleNorm + hiss * (if (ch % 2 == 0) 1f else 0.85f) + pop)
                        .coerceIn(-1f, 1f)
                    out.putShort((mixed * 32767f).toInt().toShort())
                }
            }
        } else {
            val frames = remaining / (4 * channels)
            for (f in 0 until frames) {
                val (pop, hiss) = nextCracklePair(clickThreshold, hissGain, dustGain)
                for (ch in 0 until channels) {
                    val sample = inputBuffer.getFloat()
                    val mixed = (sample + hiss * (if (ch % 2 == 0) 1f else 0.85f) + pop)
                        .coerceIn(-1f, 1f)
                    out.putFloat(mixed)
                }
            }
        }
        out.flip()
    }

    private fun nextCracklePair(
        clickModulo: Int,
        hissGain: Float,
        dustGain: Float
    ): Pair<Float, Float> {
        var x = rngState
        x = x xor (x shl 13)
        x = x xor (x ushr 17)
        x = x xor (x shl 5)
        rngState = if (x == 0) 0x51F15E else x

        val white = (x ushr 8) / 8388608f - 1f
        lpNoiseL = lpNoiseL * 0.86f + white * 0.14f
        lpNoiseR = lpNoiseR * 0.92f + lpNoiseL * 0.08f
        val warmHiss = lpNoiseR * hissGain

        val positiveBits = x and 0x7FFFFFFF
        if (dustEnv < 0.004f && (positiveBits % clickModulo) == 0) {
            val amp = 0.35f + 0.65f * (abs(white).coerceIn(0f, 1f))
            dustEnv = amp
            dustSign = if ((x and 1) == 0) 1f else -1f
        }
        val pop = if (dustEnv >= 0.001f) {
            val v = dustEnv * dustSign * dustGain
            dustEnv *= 0.92f
            v
        } else {
            0f
        }
        return pop to warmHiss
    }
}
