package com.shabeki.player.data.lyrics

import com.shabeki.player.data.model.LyricLine
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.roundToLong
import kotlin.math.sin
import kotlin.math.sqrt

data class AutoSyncAnalysisResult(
    val offsetMs: Long,
    val driftScale: Float,
    val confidence: Float,
    val matchedLines: Int,
    val evaluatedLines: Int,
    val isConfident: Boolean
) {
    val requiresDriftAdjustment: Boolean
        get() = abs(driftScale - 1.0f) >= 0.0012f
}

class ResampleCursor(
    var nextSourcePos: Double = 0.0,
    var prevTailMono: Float = 0f,
    var hasPrevTail: Boolean = false
)

class FloatSampleBuffer(initialCapacity: Int = 16_000 * 60) {
    var data: FloatArray = FloatArray(initialCapacity.coerceAtLeast(1024))
        private set
    var size: Int = 0
        private set

    fun add(sample: Float) {
        if (size == data.size) {
            data = data.copyOf(data.size * 2)
        }
        data[size++] = sample
    }

    fun toFloatArray(maxSamples: Int = size): FloatArray =
        data.copyOf(size.coerceIn(0, maxSamples))
}

/**
 * Pure Kotlin audio-to-lyrics alignment engine operating on mono 16 kHz PCM samples.
 * Zero Android runtime dependencies so all FFT, onset, correlation, and confidence math
 * runs deterministically in unit tests and off the main thread on devices.
 */
object LyricsAutoSyncDsp {

    const val TARGET_SAMPLE_RATE = 16_000
    const val FRAME_HOP_SAMPLES = 160 // 10 ms per frame at 16 kHz
    const val FRAME_STEP_MS = 10L
    const val FFT_SIZE = 512

    private const val VOCAL_BIN_START = 10  // ~312.5 Hz
    private const val VOCAL_BIN_END = 109   // ~3406 Hz
    private const val SUB_BIN_END = 8       // <= 250 Hz (kick/sub)
    private const val MAX_LAG_FRAMES = 600  // +/- 6,000 ms search range

    private val hannWindow: FloatArray = FloatArray(FFT_SIZE) { i ->
        (0.5 * (1.0 - cos(2.0 * PI * i / (FFT_SIZE - 1)))).toFloat()
    }

    /**
     * Resamples an interleaved 16-bit PCM short chunk to mono 16 kHz.
     * Pass a shared [cursor] across sequential codec buffers to keep exact sample phase across chunks.
     */
    fun downsampleInterleavedPcm16ToMono16k(
        samples: ShortArray,
        sampleCount: Int,
        sourceSampleRate: Int,
        channelCount: Int,
        outCollector: MutableList<Float>,
        cursor: ResampleCursor? = null
    ) {
        if (sampleCount <= 0 || sourceSampleRate <= 0 || channelCount <= 0) return
        val totalFrames = sampleCount / channelCount
        if (totalFrames <= 0) return
        val monoChunk = FloatArray(totalFrames) { frameIdx ->
            readMonoNormalized(samples, frameIdx, channelCount)
        }
        val activeCursor = cursor ?: ResampleCursor()
        val buf = FloatSampleBuffer(
            initialCapacity = ((totalFrames * TARGET_SAMPLE_RATE.toLong()) / sourceSampleRate.coerceAtLeast(1))
                .toInt()
                .coerceAtLeast(32)
        )
        appendMonoChunkToMono16k(monoChunk, totalFrames, sourceSampleRate, activeCursor, buf)
        for (i in 0 until buf.size) {
            outCollector.add(buf.data[i])
        }
        if (cursor == null && activeCursor.hasPrevTail && activeCursor.nextSourcePos < 0.0) {
            // Single-chunk call: keep exact endpoint parity with prior standalone callers
            outCollector.add(activeCursor.prevTailMono)
        }
    }

    /**
     * Resamples a pre-mixed mono float chunk at [sourceSampleRate] into [outBuffer] at 16 kHz,
     * preserving fractional phase and tail sample continuity across packet boundaries via [cursor].
     */
    fun appendMonoChunkToMono16k(
        monoFrames: FloatArray,
        frameCount: Int,
        sourceSampleRate: Int,
        cursor: ResampleCursor,
        outBuffer: FloatSampleBuffer
    ) {
        if (frameCount <= 0 || sourceSampleRate <= 0) return
        val step = sourceSampleRate.toDouble() / TARGET_SAMPLE_RATE.toDouble()
        var pos = cursor.nextSourcePos
        val limit = (frameCount - 1).toDouble()

        while (pos <= limit) {
            if (pos < 0.0) {
                val frac = (pos + 1.0).toFloat().coerceIn(0f, 1f)
                val s0 = if (cursor.hasPrevTail) cursor.prevTailMono else monoFrames[0]
                val s1 = monoFrames[0]
                outBuffer.add(s0 + (s1 - s0) * frac)
            } else {
                val f0 = pos.toInt().coerceIn(0, frameCount - 1)
                val f1 = (f0 + 1).coerceAtMost(frameCount - 1)
                val frac = (pos - f0).toFloat()
                val s0 = monoFrames[f0]
                val s1 = monoFrames[f1]
                outBuffer.add(s0 + (s1 - s0) * frac)
            }
            pos += step
        }

        cursor.prevTailMono = monoFrames[frameCount - 1]
        cursor.hasPrevTail = true
        cursor.nextSourcePos = pos - frameCount.toDouble()
    }

    private fun readMonoNormalized(samples: ShortArray, frameIndex: Int, channels: Int): Float {
        val base = frameIndex * channels
        if (channels == 1) {
            return samples[base] / 32768f
        }
        var acc = 0f
        for (c in 0 until channels) {
            acc += samples[base + c] / 32768f
        }
        return acc / channels.toFloat()
    }

    /**
     * Extracts a 10 ms-step local-normalized vocal-onset envelope over 300-3400 Hz using a 512-FFT.
     */
    fun extractVocalOnsetEnvelope(mono16k: FloatArray): FloatArray {
        if (mono16k.size < FFT_SIZE) return FloatArray(0)
        val frameCount = ((mono16k.size - FFT_SIZE) / FRAME_HOP_SAMPLES) + 1
        if (frameCount <= 4) return FloatArray(0)

        val vocalEnergy = FloatArray(frameCount)
        val flux = FloatArray(frameCount)
        val prevLogMag = FloatArray(VOCAL_BIN_END - VOCAL_BIN_START + 1)
        val re = FloatArray(FFT_SIZE)
        val im = FloatArray(FFT_SIZE)

        for (frame in 0 until frameCount) {
            val start = frame * FRAME_HOP_SAMPLES
            for (i in 0 until FFT_SIZE) {
                re[i] = mono16k[start + i] * hannWindow[i]
                im[i] = 0f
            }
            fftRadix2(re, im)

            var subEnergy = 0f
            for (b in 1..SUB_BIN_END) {
                subEnergy += re[b] * re[b] + im[b] * im[b]
            }

            var vEnergy = 0f
            var frameFlux = 0f
            for (b in VOCAL_BIN_START..VOCAL_BIN_END) {
                val pwr = re[b] * re[b] + im[b] * im[b]
                vEnergy += pwr
                val logMag = ln(1.0f + sqrt(pwr))
                val idx = b - VOCAL_BIN_START
                val diff = logMag - prevLogMag[idx]
                if (diff > 0f) frameFlux += diff
                prevLogMag[idx] = logMag
            }

            // Attenuate bass-heavy kicks so singing clarity drives the energy curve
            val weighted = vEnergy / (1f + 0.30f * subEnergy)
            vocalEnergy[frame] = ln(1f + weighted * 16f)
            flux[frame] = frameFlux
        }

        // Local adaptive baseline subtraction (+/- 450 ms window) so choruses don't dwarf verses
        val localRadius = 45
        val combined = FloatArray(frameCount)
        val energyMean = computeMovingAverage(vocalEnergy, localRadius)
        val fluxMean = computeMovingAverage(flux, localRadius)

        var maxVal = 0f
        for (i in 0 until frameCount) {
            val ePos = max(0f, vocalEnergy[i] - energyMean[i])
            val fPos = max(0f, flux[i] - fluxMean[i])
            val v = ePos * 0.45f + fPos * 0.55f
            combined[i] = v
            if (v > maxVal) maxVal = v
        }

        if (maxVal <= 1e-6f) return FloatArray(frameCount)
        val invMax = 1f / maxVal
        for (i in 0 until frameCount) {
            combined[i] *= invMax
        }
        return combined
    }

    /**
     * Aligns [lyrics] against 16 kHz mono audio and estimates `(offsetMs, driftScale, confidence)`.
     */
    fun analyzeAlignment(
        mono16k: FloatArray,
        lyrics: List<LyricLine>
    ): AutoSyncAnalysisResult {
        val envelope = extractVocalOnsetEnvelope(mono16k)
        return analyzeEnvelopeAlignment(envelope, lyrics)
    }

    internal fun analyzeEnvelopeAlignment(
        envelope: FloatArray,
        lyrics: List<LyricLine>
    ): AutoSyncAnalysisResult {
        if (envelope.size < 200) {
            return AutoSyncAnalysisResult(0L, 1.0f, 0f, 0, 0, isConfident = false)
        }
        val audioDurationMs = envelope.size * FRAME_STEP_MS
        val inScope = lyrics.filter { line ->
            line.timeMs >= 0L && line.timeMs <= audioDurationMs - 1_500L && line.text.isNotBlank()
        }
        if (inScope.size < 3) {
            return AutoSyncAnalysisResult(0L, 1.0f, 0f, 0, inScope.size, isConfident = false)
        }

        // Sparse expected onset pulses: (lyricFrameIdx, weight)
        val targets = buildSparseOnsetTargets(inScope)
        if (targets.isEmpty()) {
            return AutoSyncAnalysisResult(0L, 1.0f, 0f, 0, inScope.size, isConfident = false)
        }

        // Coarse search at 2-frame (20 ms) resolution over +/- 6.0 s
        val coarseLags = mutableListOf<Pair<Int, Float>>()
        var lag = -MAX_LAG_FRAMES
        while (lag <= MAX_LAG_FRAMES) {
            val score = scoreSparseCorrelation(envelope, targets, lagFrames = lag, driftScale = 1.0f)
            coarseLags += lag to score
            lag += 2
        }

        val scores = coarseLags.map { it.second }
        val meanScore = scores.average().toFloat()
        var variance = 0.0
        for (s in scores) {
            val d = s - meanScore
            variance += d * d
        }
        val stdScore = sqrt(variance / scores.size.coerceAtLeast(1)).toFloat().coerceAtLeast(1e-6f)

        val coarseBestLag = coarseLags.maxByOrNull { it.second }?.first ?: 0

        // Fine search at 1-frame (10 ms) resolution around top coarse lag
        var bestLag = coarseBestLag
        var bestScore = Float.NEGATIVE_INFINITY
        for (fineLag in (coarseBestLag - 6)..(coarseBestLag + 6)) {
            val s = scoreSparseCorrelation(envelope, targets, fineLag, 1.0f)
            if (s > bestScore) {
                bestScore = s
                bestLag = fineLag
            }
        }

        // Linear drift sweep anchored around lyric midpoint with two-stage shift search so real drift is recovered even when unscaled coarse lag locks near an edge
        var bestScale = 1.0f
        val timeSpanMs = (inScope.last().timeMs - inScope.first().timeMs).coerceAtLeast(0L)
        if (timeSpanMs >= 45_000L) {
            val driftAnchorLag = bestLag
            val anchorFrame = ((inScope.first().timeMs + inScope.last().timeMs) / 2L / FRAME_STEP_MS).toInt()
            var bestMidShift = driftAnchorLag
            for (step in -20..20) {
                val scale = 1.0f + step * 0.00075f
                var shift = driftAnchorLag - 30
                while (shift <= driftAnchorLag + 30) {
                    val impliedLag = (scale * shift - anchorFrame * (scale - 1.0f)).roundToInt()
                    val s = scoreSparseCorrelation(envelope, targets, impliedLag, scale)
                    if (s > bestScore) {
                        bestScore = s
                        bestLag = impliedLag
                        bestScale = scale
                        bestMidShift = shift
                    }
                    shift += 3
                }
            }
            val refinedCenterScale = bestScale
            val refinedCenterShift = bestMidShift
            for (ds in -1..1) {
                val scale = (refinedCenterScale + ds * 0.00075f).coerceIn(0.985f, 1.015f)
                for (shift in (refinedCenterShift - 3)..(refinedCenterShift + 3)) {
                    val impliedLag = (scale * shift - anchorFrame * (scale - 1.0f)).roundToInt()
                    val s = scoreSparseCorrelation(envelope, targets, impliedLag, scale)
                    if (s > bestScore) {
                        bestScore = s
                        bestLag = impliedLag
                        bestScale = scale
                    }
                }
            }
        }

        val zScore = ((bestScore - meanScore) / stdScore).coerceAtLeast(0f)

        // Count how many distinct lyric lines show clear vocal energy at the aligned location
        var matchedLines = 0
        val globalMedianFloor = computeMedianFloor(envelope)
        for (line in inScope) {
            val mappedMs = ((line.timeMs.toFloat() - bestLag * FRAME_STEP_MS) / bestScale).roundToInt()
            val centerFrame = mappedMs / FRAME_STEP_MS.toInt()
            var peakAroundLine = 0f
            for (d in -8..18) {
                val idx = centerFrame + d
                if (idx in envelope.indices && envelope[idx] > peakAroundLine) {
                    peakAroundLine = envelope[idx]
                }
            }
            if (peakAroundLine > globalMedianFloor * 1.45f && peakAroundLine > 0.06f) {
                matchedLines++
            }
        }

        val matchRatio = matchedLines.toFloat() / inScope.size.toFloat()
        val confidence = (((zScore - 1.5f) / 6.0f).coerceIn(0f, 1f) * 0.65f + matchRatio * 0.35f)
            .coerceIn(0f, 1f)
        val isConfident = zScore >= 2.3f && confidence >= 0.32f && matchedLines >= 3

        return AutoSyncAnalysisResult(
            offsetMs = bestLag * FRAME_STEP_MS,
            driftScale = bestScale,
            confidence = confidence,
            matchedLines = matchedLines,
            evaluatedLines = inScope.size,
            isConfident = isConfident
        )
    }

    /**
     * Rewrites line and word timestamps when drift scaling is needed; if `driftScale ~ 1.0`,
     * prefer keeping [LyricsResult.offsetMs] untouched and adjusting `offsetMs` directly.
     */
    fun applyDriftAndOffsetToLines(
        lines: List<LyricLine>,
        offsetMs: Long,
        driftScale: Float
    ): List<LyricLine> {
        val safeScale = driftScale.coerceIn(0.95f, 1.05f)
        return lines.map { line ->
            if (line.timeMs < 0L) {
                line
            } else {
                val mappedStart = ((line.timeMs - offsetMs).toDouble() / safeScale).roundToLong().coerceAtLeast(0L)
                val mappedEnd = if (line.endTimeMs > line.timeMs) {
                    ((line.endTimeMs - offsetMs).toDouble() / safeScale).roundToLong().coerceAtLeast(mappedStart)
                } else {
                    -1L
                }
                val mappedWords = line.words.map { w ->
                    val ws = ((w.startMs - offsetMs).toDouble() / safeScale).roundToLong().coerceAtLeast(0L)
                    val we = ((w.endMs - offsetMs).toDouble() / safeScale).roundToLong().coerceAtLeast(ws)
                    w.copy(startMs = ws, endMs = we)
                }
                line.copy(
                    timeMs = mappedStart,
                    endTimeMs = mappedEnd,
                    words = mappedWords
                )
            }
        }
    }

    private fun buildSparseOnsetTargets(lines: List<LyricLine>): Array<Pair<Int, Float>> {
        val pairs = ArrayList<Pair<Int, Float>>(lines.size * 12)
        // Triangular onset pulse around every line entrance (-40ms .. +140ms)
        val lineOffsets = intArrayOf(-4, -2, 0, 2, 4, 6, 9, 12)
        val lineWeights = floatArrayOf(0.25f, 0.55f, 1.0f, 0.9f, 0.72f, 0.55f, 0.35f, 0.2f)
        for (line in lines) {
            val baseFrame = (line.timeMs / FRAME_STEP_MS).toInt()
            for (k in lineOffsets.indices) {
                pairs += (baseFrame + lineOffsets[k]) to lineWeights[k]
            }
            // Add lighter secondary anchors for explicit word spans so sustained phrases help lock sync
            if (line.words.size > 1) {
                line.words.drop(1).forEachIndexed { idx, w ->
                    if (idx % 2 == 0) {
                        val wf = (w.startMs / FRAME_STEP_MS).toInt()
                        pairs += wf to 0.45f
                        pairs += (wf + 2) to 0.30f
                    }
                }
            }
        }
        return pairs.toTypedArray()
    }

    private fun scoreSparseCorrelation(
        envelope: FloatArray,
        targets: Array<Pair<Int, Float>>,
        lagFrames: Int,
        driftScale: Float
    ): Float {
        var sum = 0f
        var count = 0
        for (i in targets.indices) {
            val (lyricFrame, weight) = targets[i]
            val audioFrame = if (driftScale == 1.0f) {
                lyricFrame - lagFrames
            } else {
                ((lyricFrame - lagFrames) / driftScale).roundToInt()
            }
            if (audioFrame in envelope.indices) {
                sum += envelope[audioFrame] * weight
                count++
            }
        }
        return if (count > 0) sum / count.toFloat() else 0f
    }

    private fun computeMovingAverage(data: FloatArray, radius: Int): FloatArray {
        val n = data.size
        val prefix = FloatArray(n + 1)
        for (i in 0 until n) prefix[i + 1] = prefix[i] + data[i]
        return FloatArray(n) { i ->
            val lo = (i - radius).coerceAtLeast(0)
            val hi = (i + radius + 1).coerceAtMost(n)
            (prefix[hi] - prefix[lo]) / (hi - lo).coerceAtLeast(1)
        }
    }

    private fun computeMedianFloor(envelope: FloatArray): Float {
        if (envelope.isEmpty()) return 0f
        var sum = 0f
        for (v in envelope) sum += v
        return sum / envelope.size.toFloat()
    }

    /** Iterative in-place Cooley-Tukey radix-2 FFT (size must be a power of 2). */
    private fun fftRadix2(re: FloatArray, im: FloatArray) {
        val n = re.size
        var j = 0
        for (i in 1 until n) {
            var bit = n shr 1
            while ((j and bit) != 0) {
                j = j xor bit
                bit = bit shr 1
            }
            j = j xor bit
            if (i < j) {
                val tr = re[i]; re[i] = re[j]; re[j] = tr
                val ti = im[i]; im[i] = im[j]; im[j] = ti
            }
        }
        var len = 2
        while (len <= n) {
            val half = len shr 1
            val angleStep = (-2.0 * PI / len)
            for (start in 0 until n step len) {
                for (k in 0 until half) {
                    val angle = angleStep * k
                    val cosA = cos(angle).toFloat()
                    val sinA = sin(angle).toFloat()
                    val even = start + k
                    val odd = even + half
                    val tRe = cosA * re[odd] - sinA * im[odd]
                    val tIm = cosA * im[odd] + sinA * re[odd]
                    re[odd] = re[even] - tRe
                    im[odd] = im[even] - tIm
                    re[even] = re[even] + tRe
                    im[even] = im[even] + tIm
                }
            }
            len = len shl 1
        }
    }
}
