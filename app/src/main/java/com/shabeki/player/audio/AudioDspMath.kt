package com.shabeki.player.audio

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor.AudioFormat
import androidx.media3.common.audio.AudioProcessor.UnhandledAudioFormatException
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import com.shabeki.player.data.model.EqFilterType
import com.shabeki.player.data.model.ParametricEqBand
import com.shabeki.player.data.model.ParametricEqConfig
import java.nio.ByteBuffer
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tanh

enum class BiquadType {
    LOW_PASS,
    HIGH_PASS,
    LOW_SHELF,
    HIGH_SHELF,
    PEAKING,
    BAND_PASS,
    NOTCH,
    ALL_PASS
}

data class BiquadCoeffs(
    val b0: Float,
    val b1: Float,
    val b2: Float,
    val a1: Float,
    val a2: Float,
    val isIdentity: Boolean = false
) {
    /**
     * Exact discrete-time magnitude response |H(e^(jw))| in dB at [freqHz].
     */
    fun magnitudeDbAt(freqHz: Double, sampleRateHz: Double): Float {
        if (isIdentity) return 0f
        val sr = sampleRateHz.coerceAtLeast(1000.0)
        val w = 2.0 * PI * freqHz.coerceIn(1.0, sr * 0.499) / sr
        val cosW = cos(w)
        val sinW = sin(w)
        val cos2W = cos(2.0 * w)
        val sin2W = sin(2.0 * w)

        val numRe = b0.toDouble() + b1.toDouble() * cosW + b2.toDouble() * cos2W
        val numIm = -(b1.toDouble() * sinW + b2.toDouble() * sin2W)
        val denRe = 1.0 + a1.toDouble() * cosW + a2.toDouble() * cos2W
        val denIm = -(a1.toDouble() * sinW + a2.toDouble() * sin2W)

        val numMag = hypot(numRe, numIm)
        val denMag = hypot(denRe, denIm).coerceAtLeast(1e-12)
        val ratio = (numMag / denMag).coerceAtLeast(1e-6)
        return (20.0 * log10(ratio)).toFloat()
    }

    companion object {
        val IDENTITY = BiquadCoeffs(1f, 0f, 0f, 0f, 0f, isIdentity = true)
    }
}

/**
 * Robert Bristow-Johnson bilinear-transform biquad coefficient generator.
 * Computed in 64-bit Double to preserve stability at low frequencies & high sample rates (192 kHz+).
 */
object BiquadDesign {

    fun compute(
        type: BiquadType,
        sampleRateHz: Double,
        freqHz: Double,
        q: Double = 0.70710678,
        gainDb: Double = 0.0
    ): BiquadCoeffs {
        val sr = sampleRateHz.coerceAtLeast(8000.0)
        val fc = freqHz.coerceIn(5.0, sr * 0.492)
        val safeQ = q.coerceIn(0.05, 30.0)
        val safeGain = gainDb.coerceIn(-36.0, 36.0)

        if ((type == BiquadType.PEAKING || type == BiquadType.LOW_SHELF || type == BiquadType.HIGH_SHELF) &&
            abs(safeGain) < 1e-4
        ) {
            return BiquadCoeffs.IDENTITY
        }

        val w0 = 2.0 * PI * fc / sr
        val cosW0 = cos(w0)
        val sinW0 = sin(w0)
        val alpha = sinW0 / (2.0 * safeQ)

        var b0: Double
        var b1: Double
        var b2: Double
        var a0: Double
        var a1: Double
        var a2: Double

        when (type) {
            BiquadType.LOW_PASS -> {
                b0 = (1.0 - cosW0) * 0.5
                b1 = 1.0 - cosW0
                b2 = (1.0 - cosW0) * 0.5
                a0 = 1.0 + alpha
                a1 = -2.0 * cosW0
                a2 = 1.0 - alpha
            }
            BiquadType.HIGH_PASS -> {
                b0 = (1.0 + cosW0) * 0.5
                b1 = -(1.0 + cosW0)
                b2 = (1.0 + cosW0) * 0.5
                a0 = 1.0 + alpha
                a1 = -2.0 * cosW0
                a2 = 1.0 - alpha
            }
            BiquadType.BAND_PASS -> {
                b0 = alpha
                b1 = 0.0
                b2 = -alpha
                a0 = 1.0 + alpha
                a1 = -2.0 * cosW0
                a2 = 1.0 - alpha
            }
            BiquadType.NOTCH -> {
                b0 = 1.0
                b1 = -2.0 * cosW0
                b2 = 1.0
                a0 = 1.0 + alpha
                a1 = -2.0 * cosW0
                a2 = 1.0 - alpha
            }
            BiquadType.ALL_PASS -> {
                b0 = 1.0 - alpha
                b1 = -2.0 * cosW0
                b2 = 1.0 + alpha
                a0 = 1.0 + alpha
                a1 = -2.0 * cosW0
                a2 = 1.0 - alpha
            }
            BiquadType.PEAKING -> {
                val amp = 10.0.pow(safeGain / 40.0)
                b0 = 1.0 + alpha * amp
                b1 = -2.0 * cosW0
                b2 = 1.0 - alpha * amp
                a0 = 1.0 + alpha / amp
                a1 = -2.0 * cosW0
                a2 = 1.0 - alpha / amp
            }
            BiquadType.LOW_SHELF -> {
                val amp = 10.0.pow(safeGain / 40.0)
                val twoSqrtAAlpha = 2.0 * sqrt(amp) * alpha
                b0 = amp * ((amp + 1.0) - (amp - 1.0) * cosW0 + twoSqrtAAlpha)
                b1 = 2.0 * amp * ((amp - 1.0) - (amp + 1.0) * cosW0)
                b2 = amp * ((amp + 1.0) - (amp - 1.0) * cosW0 - twoSqrtAAlpha)
                a0 = (amp + 1.0) + (amp - 1.0) * cosW0 + twoSqrtAAlpha
                a1 = -2.0 * ((amp - 1.0) + (amp + 1.0) * cosW0)
                a2 = (amp + 1.0) + (amp - 1.0) * cosW0 - twoSqrtAAlpha
            }
            BiquadType.HIGH_SHELF -> {
                val amp = 10.0.pow(safeGain / 40.0)
                val twoSqrtAAlpha = 2.0 * sqrt(amp) * alpha
                b0 = amp * ((amp + 1.0) + (amp - 1.0) * cosW0 + twoSqrtAAlpha)
                b1 = -2.0 * amp * ((amp - 1.0) + (amp + 1.0) * cosW0)
                b2 = amp * ((amp + 1.0) + (amp - 1.0) * cosW0 - twoSqrtAAlpha)
                a0 = (amp + 1.0) - (amp - 1.0) * cosW0 + twoSqrtAAlpha
                a1 = 2.0 * ((amp - 1.0) - (amp + 1.0) * cosW0)
                a2 = (amp + 1.0) - (amp - 1.0) * cosW0 - twoSqrtAAlpha
            }
        }

        if (!a0.isFinite() || abs(a0) < 1e-12) return BiquadCoeffs.IDENTITY
        val invA0 = 1.0 / a0
        val nb0 = (b0 * invA0).toFloat()
        val nb1 = (b1 * invA0).toFloat()
        val nb2 = (b2 * invA0).toFloat()
        val na1 = (a1 * invA0).toFloat()
        val na2 = (a2 * invA0).toFloat()

        return if (nb0.isFinite() && nb1.isFinite() && nb2.isFinite() && na1.isFinite() && na2.isFinite()) {
            BiquadCoeffs(nb0, nb1, nb2, na1, na2)
        } else {
            BiquadCoeffs.IDENTITY
        }
    }

    fun compute(
        type: BiquadType,
        sampleRateHz: Int,
        freqHz: Float,
        q: Float = 0.70710677f,
        gainDb: Float = 0f
    ): BiquadCoeffs = compute(
        type = type,
        sampleRateHz = sampleRateHz.toDouble(),
        freqHz = freqHz.toDouble(),
        q = q.toDouble(),
        gainDb = gainDb.toDouble()
    )
}

/**
 * Direct Form II Transposed 32-bit float biquad filter with denormal flush and NaN/Inf guards.
 */
class BiquadFilter(
    @Volatile var coeffs: BiquadCoeffs = BiquadCoeffs.IDENTITY
) {
    private var z1: Float = 0f
    private var z2: Float = 0f

    fun reset() {
        z1 = 0f
        z2 = 0f
    }

    fun process(input: Float): Float {
        val x = DspMath.sanitizeFinite(input)
        val c = coeffs
        if (c.isIdentity) return x
        val y = c.b0 * x + z1
        var nz1 = c.b1 * x - c.a1 * y + z2
        var nz2 = c.b2 * x - c.a2 * y
        if (abs(nz1) < 1e-18f) nz1 = 0f
        if (abs(nz2) < 1e-18f) nz2 = 0f
        z1 = DspMath.sanitizeFinite(nz1)
        z2 = DspMath.sanitizeFinite(nz2)
        return DspMath.sanitizeFinite(y)
    }
}

data class DspEqBand(
    val type: BiquadType,
    val freqHz: Float,
    val gainDb: Float,
    val q: Float,
    val enabled: Boolean = true
)

data class AutoEqProfile(
    val name: String = "AutoEQ",
    val preampDb: Float = 0f,
    val bands: List<DspEqBand> = emptyList()
)

fun EqFilterType.toBiquadType(): BiquadType = when (this) {
    EqFilterType.PK -> BiquadType.PEAKING
    EqFilterType.LS -> BiquadType.LOW_SHELF
    EqFilterType.HS -> BiquadType.HIGH_SHELF
    EqFilterType.LP -> BiquadType.LOW_PASS
    EqFilterType.HP -> BiquadType.HIGH_PASS
}

fun BiquadType.toEqFilterType(): EqFilterType? = when (this) {
    BiquadType.PEAKING -> EqFilterType.PK
    BiquadType.LOW_SHELF -> EqFilterType.LS
    BiquadType.HIGH_SHELF -> EqFilterType.HS
    BiquadType.LOW_PASS -> EqFilterType.LP
    BiquadType.HIGH_PASS -> EqFilterType.HP
    else -> null
}

/**
 * Parses AutoEQ / EqualizerAPO `ParametricEQ.txt` files into structured preamp + biquad bands.
 */
object AutoEqParser {

    private val PREAMP_REGEX = Regex(
        """^\s*Preamp\s*:\s*([+-]?\d+(?:[.,]\d+)?)\s*(?:dB)?\s*$""",
        RegexOption.IGNORE_CASE
    )
    private val FILTER_HEADER_REGEX = Regex(
        """^\s*Filter(?:\s+\d+)?\s*:\s*(ON|OFF)\s+([A-Za-z_]+)\b(.*)$""",
        RegexOption.IGNORE_CASE
    )
    private val FC_REGEX = Regex(
        """\bFc\s+([+-]?\d+(?:[.,]\d+)?)\s*(k?Hz)?\b""",
        RegexOption.IGNORE_CASE
    )
    private val GAIN_REGEX = Regex(
        """\bGain\s+([+-]?\d+(?:[.,]\d+)?)\s*(?:dB)?\b""",
        RegexOption.IGNORE_CASE
    )
    private val Q_REGEX = Regex(
        """\bQ\s+([+-]?\d+(?:[.,]\d+)?)\b""",
        RegexOption.IGNORE_CASE
    )

    fun parseToConfig(text: String, maxBands: Int = 10): ParametricEqConfig {
        val profile = parse(text, name = "AutoEQ", maxBands = maxBands)
        val modelBands = profile.bands.mapNotNull { b ->
            val fType = b.type.toEqFilterType() ?: return@mapNotNull null
            ParametricEqBand(
                frequencyHz = b.freqHz,
                gainDb = b.gainDb,
                q = b.q,
                filterType = fType,
                enabled = b.enabled
            )
        }
        return ParametricEqConfig(
            preampDb = profile.preampDb,
            bands = modelBands
        )
    }

    fun parse(text: String, name: String = "AutoEQ", maxBands: Int = 10): AutoEqProfile {
        val cap = maxBands.coerceIn(1, 32)
        var preampDb = 0f
        val bands = ArrayList<DspEqBand>(cap)

        text.lineSequence().forEach { rawLine ->
            val line = rawLine.substringBefore('#').substringBefore("//").trim()
            if (line.isEmpty()) return@forEach

            PREAMP_REGEX.matchEntire(line)?.let { m ->
                val parsed = m.groupValues[1].replace(',', '.').toFloatOrNull()
                if (parsed != null && parsed.isFinite()) {
                    preampDb = parsed.coerceIn(-24f, 12f)
                }
                return@forEach
            }

            if (bands.size >= cap) return@forEach

            val filterMatch = FILTER_HEADER_REGEX.matchEntire(line) ?: return@forEach
            val isOn = filterMatch.groupValues[1].equals("ON", ignoreCase = true)
            if (!isOn) return@forEach

            val biquadType = parseFilterType(filterMatch.groupValues[2]) ?: return@forEach
            val rest = filterMatch.groupValues[3]

            val fcMatch = FC_REGEX.find(rest) ?: return@forEach
            val rawFc = fcMatch.groupValues[1].replace(',', '.').toFloatOrNull() ?: return@forEach
            val unit = fcMatch.groupValues[2]
            val freqHz = (if (unit.startsWith("k", ignoreCase = true)) rawFc * 1000f else rawFc)
            if (!freqHz.isFinite() || freqHz < 5f || freqHz > 24000f) return@forEach

            val gainDb = GAIN_REGEX.find(rest)
                ?.groupValues?.get(1)
                ?.replace(',', '.')
                ?.toFloatOrNull()
                ?.takeIf { it.isFinite() }
                ?.coerceIn(-24f, 24f)
                ?: 0f

            val defaultQ = when (biquadType) {
                BiquadType.PEAKING -> 1.41f
                else -> DspMath.INV_SQRT2
            }
            val q = Q_REGEX.find(rest)
                ?.groupValues?.get(1)
                ?.replace(',', '.')
                ?.toFloatOrNull()
                ?.takeIf { it.isFinite() && it > 0.05f }
                ?.coerceIn(0.1f, 20f)
                ?: defaultQ

            bands += DspEqBand(
                type = biquadType,
                freqHz = freqHz,
                gainDb = gainDb,
                q = q,
                enabled = true
            )
        }

        return AutoEqProfile(
            name = name.ifBlank { "AutoEQ" },
            preampDb = preampDb,
            bands = bands
        )
    }

    private fun parseFilterType(token: String): BiquadType? = when (token.uppercase()) {
        "PK", "PEAK", "PEAKING" -> BiquadType.PEAKING
        "LS", "LSC", "LOWSHELF", "LOW_SHELF" -> BiquadType.LOW_SHELF
        "HS", "HSC", "HIGHSHELF", "HIGH_SHELF" -> BiquadType.HIGH_SHELF
        "LP", "LPQ", "LOWPASS", "LOW_PASS" -> BiquadType.LOW_PASS
        "HP", "HPQ", "HIGHPASS", "HIGH_PASS" -> BiquadType.HIGH_PASS
        "BP", "BANDPASS", "BAND_PASS" -> BiquadType.BAND_PASS
        "NO", "NOTCH" -> BiquadType.NOTCH
        else -> null
    }
}

object DspMath {
    const val SQRT2 = 1.4142135f
    const val INV_SQRT2 = 0.70710677f

    fun sanitizeFinite(x: Float): Float = if (x.isFinite()) x else 0f

    fun dbToLinear(db: Float): Float {
        if (!db.isFinite()) return 1f
        return 10.0.pow(db.coerceIn(-120f, 48f).toDouble() / 20.0).toFloat()
    }

    fun linearToDb(linear: Float, floorDb: Float = -120f): Float {
        if (!linear.isFinite() || linear <= 1e-6f) return floorDb
        return (20.0 * log10(linear.toDouble())).toFloat().coerceAtLeast(floorDb)
    }

    fun fastTanh(x: Float): Float {
        if (!x.isFinite()) return 0f
        if (x > 10f) return 1f
        if (x < -10f) return -1f
        return tanh(x.toDouble()).toFloat()
    }

    fun onePoleAlpha(timeSec: Float, sampleRateHz: Float): Float {
        val sr = sampleRateHz.coerceAtLeast(1000f).toDouble()
        val t = timeSec.coerceAtLeast(0.0001f).toDouble()
        return (1.0 - exp(-1.0 / (t * sr))).toFloat().coerceIn(0f, 1f)
    }

    fun onePoleLowPassAlpha(cutoffHz: Float, sampleRateHz: Float): Float {
        val sr = sampleRateHz.coerceAtLeast(1000f).toDouble()
        val fc = cutoffHz.toDouble().coerceIn(10.0, sr * 0.45)
        return (1.0 - exp(-2.0 * PI * fc / sr)).toFloat().coerceIn(0f, 1f)
    }

    /**
     * 4-point cubic Catmull-Rom / Hermite interpolation for fractional delay lines.
     */
    fun cubicHermite(ym1: Float, y0: Float, y1: Float, y2: Float, frac: Float): Float {
        val t = frac.coerceIn(0f, 1f)
        val c0 = y0
        val c1 = 0.5f * (y1 - ym1)
        val c2 = ym1 - 2.5f * y0 + 2.0f * y1 - 0.5f * y2
        val c3 = 0.5f * (y2 - ym1) + 1.5f * (y0 - y1)
        val result = ((c3 * t + c2) * t + c1) * t + c0
        return sanitizeFinite(result)
    }
}

/**
 * Shared Media3 BaseAudioProcessor foundation supporting both 16-bit integer PCM and 32-bit float PCM
 * with internal Float32 arithmetic, zero-allocation chunked processing, NaN/Inf sanitization, and
 * bit-identical raw ByteBuffer passthrough when [bitPerfectBypass] is true or DSP is inactive.
 */
@OptIn(UnstableApi::class)
abstract class ShabekiFloatDspProcessor : BaseAudioProcessor() {

    @Volatile
    var bitPerfectBypass: Boolean = false

    /**
     * A/B check. While true the effect keeps running, so its filters stay warm, but its output is
     * faded back to the untouched input over [COMPARE_RAMP_SEC]; clearing it fades the effect back in.
     */
    @Volatile
    var compareBypass: Boolean = false

    /** 1 = fully processed, 0 = the original. Audio thread only. */
    private var wetMix: Float = 1f

    private var workBuffer: FloatArray = FloatArray(WORK_CHUNK_FRAMES * 2)
    private var dryWork: FloatArray = FloatArray(WORK_CHUNK_FRAMES * 2)

    protected abstract fun isDspActive(): Boolean

    protected abstract fun processFloatBlock(
        buffer: FloatArray,
        frameCount: Int,
        channelCount: Int,
        sampleRateHz: Int
    )

    protected open fun processFloatBlockEmitting(
        buffer: FloatArray,
        frameCount: Int,
        channelCount: Int,
        sampleRateHz: Int
    ): Int {
        processFloatBlock(buffer, frameCount, channelCount, sampleRateHz)
        return frameCount
    }

    protected open fun onFormatConfigured(format: AudioFormat) {}

    protected open fun onStateReset() {}

    protected open fun onBypassed() {}

    final override fun onConfigure(inputAudioFormat: AudioFormat): AudioFormat {
        if ((inputAudioFormat.encoding != C.ENCODING_PCM_16BIT &&
                inputAudioFormat.encoding != C.ENCODING_PCM_FLOAT) ||
            inputAudioFormat.channelCount < 1 ||
            inputAudioFormat.sampleRate < 1000
        ) {
            throw UnhandledAudioFormatException(inputAudioFormat)
        }
        ensureWorkBuffer(inputAudioFormat.channelCount)
        onFormatConfigured(inputAudioFormat)
        return inputAudioFormat
    }

    final override fun onFlush() {
        wetMix = if (compareBypass) 0f else 1f
        if (inputAudioFormat.channelCount > 0) {
            ensureWorkBuffer(inputAudioFormat.channelCount)
            onFormatConfigured(inputAudioFormat)
        }
        onStateReset()
    }

    final override fun onReset() {
        wetMix = if (compareBypass) 0f else 1f
        onStateReset()
    }

    final override fun queueInput(inputBuffer: ByteBuffer) {
        val remaining = inputBuffer.remaining()
        if (remaining <= 0) return

        if (bitPerfectBypass || !isDspActive()) {
            val out = replaceOutputBuffer(remaining)
            out.put(inputBuffer)
            out.flip()
            onBypassed()
            return
        }

        val channels = inputAudioFormat.channelCount.coerceAtLeast(1)
        val sampleRate = inputAudioFormat.sampleRate.coerceAtLeast(8000)
        val is16Bit = inputAudioFormat.encoding == C.ENCODING_PCM_16BIT
        val frameBytes = (if (is16Bit) 2 else 4) * channels
        val totalFrames = remaining / frameBytes
        if (totalFrames <= 0) return

        ensureWorkBuffer(channels)
        var out: ByteBuffer? = null
        var framesLeft = totalFrames
        while (framesLeft > 0) {
            val chunkFrames = minOf(framesLeft, WORK_CHUNK_FRAMES)
            val sampleCount = chunkFrames * channels
            if (is16Bit) {
                for (i in 0 until sampleCount) {
                    workBuffer[i] = inputBuffer.getShort().toFloat() / 32768f
                }
            } else {
                for (i in 0 until sampleCount) {
                    workBuffer[i] = DspMath.sanitizeFinite(inputBuffer.getFloat())
                }
            }

            val comparing = compareBypass || wetMix < 0.9999f
            if (comparing) System.arraycopy(workBuffer, 0, dryWork, 0, sampleCount)
            val emittedFrames = processFloatBlockEmitting(workBuffer, chunkFrames, channels, sampleRate)
                .coerceIn(0, chunkFrames)
            if (comparing && emittedFrames == chunkFrames) {
                blendWithDry(chunkFrames, channels, sampleRate)
            }
            if (emittedFrames > 0) {
                val targetOut = out ?: replaceOutputBuffer(totalFrames * frameBytes).also { out = it }
                writeSamples(targetOut, workBuffer, emittedFrames * channels, is16Bit)
            }
            framesLeft -= chunkFrames
        }
        out?.flip()
    }

    protected fun drainFloatFrames(framesData: FloatArray, frameCount: Int, channelCount: Int) {
        if (frameCount <= 0 || channelCount <= 0) return
        val is16Bit = inputAudioFormat.encoding == C.ENCODING_PCM_16BIT
        val frameBytes = (if (is16Bit) 2 else 4) * channelCount
        val out = replaceOutputBuffer(frameCount * frameBytes)
        writeSamples(out, framesData, frameCount * channelCount, is16Bit)
        out.flip()
    }

    private fun writeSamples(
        out: ByteBuffer,
        data: FloatArray,
        sampleCount: Int,
        is16Bit: Boolean
    ) {
        if (is16Bit) {
            for (i in 0 until sampleCount) {
                val clamped = DspMath.sanitizeFinite(data[i]).coerceIn(-1f, 1f)
                val pcm = if (clamped >= 0f) (clamped * 32767f).roundToInt() else (clamped * 32768f).roundToInt()
                out.putShort(pcm.coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort())
            }
        } else {
            for (i in 0 until sampleCount) {
                out.putFloat(DspMath.sanitizeFinite(data[i]))
            }
        }
    }

    private fun ensureWorkBuffer(channels: Int) {
        val needed = WORK_CHUNK_FRAMES * channels.coerceAtLeast(1)
        if (workBuffer.size < needed) {
            workBuffer = FloatArray(needed)
        }
        if (dryWork.size < needed) {
            dryWork = FloatArray(needed)
        }
    }

    /** Moves [wetMix] toward the A/B target a little every frame and mixes the saved input back in. */
    private fun blendWithDry(frames: Int, channels: Int, sampleRate: Int) {
        val target = if (compareBypass) 0f else 1f
        val step = 1f / (COMPARE_RAMP_SEC * sampleRate)
        var w = wetMix
        for (f in 0 until frames) {
            w = if (w < target) minOf(target, w + step) else maxOf(target, w - step)
            val base = f * channels
            for (ch in 0 until channels) {
                val i = base + ch
                val d = dryWork[i]
                workBuffer[i] = d + (workBuffer[i] - d) * w
            }
        }
        wetMix = w
    }

    companion object {
        private const val WORK_CHUNK_FRAMES = 256
        private const val COMPARE_RAMP_SEC = 0.03f
    }
}
