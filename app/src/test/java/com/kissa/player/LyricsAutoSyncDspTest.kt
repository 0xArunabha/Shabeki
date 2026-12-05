package com.kissa.player

import com.kissa.player.data.lyrics.LyricsAutoSyncDsp
import com.kissa.player.data.model.LyricLine
import com.kissa.player.data.model.LyricWord
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

class LyricsAutoSyncDspTest {

    @Test
    fun downsampleInterleavedPcm16ToMono16kHandlesStereo48kHz() {
        val frames = 4_800 // 100 ms at 48 kHz
        val stereo = ShortArray(frames * 2) { 16_384 } // ~0.5f in both channels
        val out = mutableListOf<Float>()

        LyricsAutoSyncDsp.downsampleInterleavedPcm16ToMono16k(
            samples = stereo,
            sampleCount = stereo.size,
            sourceSampleRate = 48_000,
            channelCount = 2,
            outCollector = out
        )

        assertEquals(1_600, out.size)
        assertTrue(out.all { abs(it - 0.5f) < 0.01f })
    }

    @Test
    fun analyzeAlignmentRecoversPositiveAndNegativeConstantOffsets() {
        val trueStartsMs = listOf(4_000L, 7_500L, 11_000L, 15_000L, 19_000L, 23_000L, 27_000L)
        val mono16k = synthesizeVocalPhraseAudio(durationSec = 34, phraseStartsMs = trueStartsMs)

        // Lyrics delayed by +1,600 ms -> expect recovered offsetMs ~ +1,600 ms
        val lateLyrics = trueStartsMs.mapIndexed { idx, t ->
            LyricLine(timeMs = t + 1_600L, text = "Phrase line ${idx + 1}", endTimeMs = t + 3_000L)
        }
        val lateResult = LyricsAutoSyncDsp.analyzeAlignment(mono16k, lateLyrics)
        assertTrue("Expected confident late alignment, got $lateResult", lateResult.isConfident)
        assertTrue(
            "Expected offset near +1600 ms, got ${lateResult.offsetMs}",
            abs(lateResult.offsetMs - 1_600L) <= 80L
        )
        assertTrue(lateResult.matchedLines >= 5)

        // Lyrics early by -1,400 ms -> expect recovered offsetMs ~ -1,400 ms
        val earlyLyrics = trueStartsMs.mapIndexed { idx, t ->
            LyricLine(timeMs = t - 1_400L, text = "Phrase line ${idx + 1}", endTimeMs = t + 100L)
        }
        val earlyResult = LyricsAutoSyncDsp.analyzeAlignment(mono16k, earlyLyrics)
        assertTrue("Expected confident early alignment, got $earlyResult", earlyResult.isConfident)
        assertTrue(
            "Expected offset near -1400 ms, got ${earlyResult.offsetMs}",
            abs(earlyResult.offsetMs - (-1_400L)) <= 80L
        )
    }

    @Test
    fun analyzeAlignmentRejectsSilentOrMismatchedAudio() {
        val silent = FloatArray(16_000 * 20)
        val lyrics = listOf(
            LyricLine(timeMs = 2_000L, text = "One"),
            LyricLine(timeMs = 5_000L, text = "Two"),
            LyricLine(timeMs = 9_000L, text = "Three"),
            LyricLine(timeMs = 13_000L, text = "Four")
        )
        val res = LyricsAutoSyncDsp.analyzeAlignment(silent, lyrics)
        assertFalse(res.isConfident)
    }

    @Test
    fun applyDriftAndOffsetToLinesScalesLineAndWordTimestamps() {
        val lines = listOf(
            LyricLine(
                timeMs = 11_000L,
                text = "Hello world",
                endTimeMs = 13_000L,
                words = listOf(
                    LyricWord(11_000L, 12_000L, "Hello "),
                    LyricWord(12_000L, 13_000L, "world")
                )
            )
        )
        val adjusted = LyricsAutoSyncDsp.applyDriftAndOffsetToLines(
            lines = lines,
            offsetMs = 1_000L,
            driftScale = 1.0f
        )
        assertEquals(10_000L, adjusted[0].timeMs)
        assertEquals(12_000L, adjusted[0].endTimeMs)
        assertEquals(10_000L, adjusted[0].words[0].startMs)
        assertEquals(11_000L, adjusted[0].words[1].startMs)
    }

    private fun synthesizeVocalPhraseAudio(
        durationSec: Int,
        phraseStartsMs: List<Long>
    ): FloatArray {
        val sampleRate = LyricsAutoSyncDsp.TARGET_SAMPLE_RATE
        val out = FloatArray(sampleRate * durationSec)

        // Quiet low-frequency 65 Hz background thump across the track so kick doesn't confuse vocal onset
        for (i in out.indices) {
            val t = i.toDouble() / sampleRate.toDouble()
            out[i] = (0.04 * sin(2.0 * PI * 65.0 * t)).toFloat()
        }

        // Sharp vocal-band formants (880 Hz + 1760 Hz) active for 950 ms at each phrase entrance
        val phraseSamples = (0.95 * sampleRate).toInt()
        for (startMs in phraseStartsMs) {
            val baseIdx = ((startMs / 1000.0) * sampleRate).toInt()
            for (k in 0 until phraseSamples) {
                val idx = baseIdx + k
                if (idx !in out.indices) continue
                val t = k.toDouble() / sampleRate.toDouble()
                val attack = (k.toFloat() / (sampleRate * 0.03f)).coerceIn(0f, 1f)
                val decay = ((phraseSamples - k).toFloat() / (sampleRate * 0.12f)).coerceIn(0f, 1f)
                val vocal = (0.45 * sin(2.0 * PI * 880.0 * t) + 0.30 * sin(2.0 * PI * 1760.0 * t)).toFloat()
                out[idx] += vocal * attack * decay
            }
        }
        return out
    }
}
