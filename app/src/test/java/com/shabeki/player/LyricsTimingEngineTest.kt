package com.shabeki.player

import com.shabeki.player.data.model.LyricLine
import com.shabeki.player.data.model.LyricWord
import com.shabeki.player.ui.components.lyrics.LyricsTimingEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LyricsTimingEngineTest {

    @Test
    fun computeWordProgressInterpolatesAndFallsBackCleanly() {
        val word = LyricWord(startMs = 2_000L, endMs = 3_000L, text = "Hello")
        assertEquals(0f, LyricsTimingEngine.computeWordProgress(word, -1L, -1L, 1_900L), 0.001f)
        assertEquals(0.5f, LyricsTimingEngine.computeWordProgress(word, -1L, -1L, 2_500L), 0.001f)
        assertEquals(1f, LyricsTimingEngine.computeWordProgress(word, -1L, -1L, 3_200L), 0.001f)

        val openWord = LyricWord(startMs = 4_000L, endMs = 0L, text = "World")
        assertEquals(0.5f, LyricsTimingEngine.computeWordProgress(openWord, 4_800L, 6_000L, 4_400L), 0.001f)
        assertEquals(0.5f, LyricsTimingEngine.computeWordProgress(openWord, -1L, 5_000L, 4_500L), 0.001f)
    }

    @Test
    fun computeActiveCharOffsetTracksWordAndLineProgress() {
        val wordLine = LyricLine(
            timeMs = 1_000L,
            text = "Hello world",
            endTimeMs = 2_500L,
            words = listOf(
                LyricWord(1_000L, 1_600L, "Hello "),
                LyricWord(1_600L, 2_100L, "world")
            )
        )
        assertEquals(0f, LyricsTimingEngine.computeActiveCharOffset(wordLine, 3_000L, 900L), 0.01f)
        assertEquals(3f, LyricsTimingEngine.computeActiveCharOffset(wordLine, 3_000L, 1_300L), 0.01f)
        assertEquals(8.5f, LyricsTimingEngine.computeActiveCharOffset(wordLine, 3_000L, 1_850L), 0.01f)
        assertEquals(11f, LyricsTimingEngine.computeActiveCharOffset(wordLine, 3_000L, 2_300L), 0.01f)

        val lineOnly = LyricLine(timeMs = 5_000L, text = "Midnight rain")
        val midOffset = LyricsTimingEngine.computeActiveCharOffset(lineOnly, 9_000L, 7_000L)
        assertEquals(lineOnly.text.length / 2f, midOffset, 0.01f)
    }

    @Test
    fun applyLineTimingShiftAndStampWorkMonotonically() {
        val initial = listOf(
            LyricLine(
                timeMs = 1_000L,
                text = "Line one",
                endTimeMs = 3_000L,
                words = listOf(LyricWord(1_000L, 2_000L, "Line "), LyricWord(2_000L, 3_000L, "one"))
            ),
            LyricLine(timeMs = -1L, text = "Line two")
        )

        val shiftedForward = LyricsTimingEngine.applyLineTimingShift(initial, 500L)
        assertEquals(1_500L, shiftedForward[0].timeMs)
        assertEquals(3_500L, shiftedForward[0].endTimeMs)
        assertEquals(1_500L, shiftedForward[0].words[0].startMs)
        assertEquals(-1L, shiftedForward[1].timeMs)

        val clamped = LyricsTimingEngine.applyLineTimingShift(initial, -5_000L)
        assertEquals(0L, clamped[0].timeMs)
        assertEquals(0L, clamped[0].words[0].endMs)

        val stamped = LyricsTimingEngine.stampLineTimestamp(initial, 1, 2_600L)
        assertEquals(2_600L, stamped[1].timeMs)
        assertEquals(2_600L, stamped[0].endTimeMs)

        val reStampedWordLine = LyricsTimingEngine.stampLineTimestamp(stamped, 0, 1_400L)
        assertEquals(1_400L, reStampedWordLine[0].timeMs)
        assertEquals(1_400L, reStampedWordLine[0].words[0].startMs)
        assertEquals(2_400L, reStampedWordLine[0].words[0].endMs)
        assertTrue(reStampedWordLine[0].endTimeMs >= reStampedWordLine[0].timeMs)
    }

    @Test
    fun findActiveLineIndexAndResolveNextStart() {
        val lyrics = listOf(
            LyricLine(timeMs = 2_000L, text = "A"),
            LyricLine(timeMs = 2_000L, text = "(ooh)", isBackground = true),
            LyricLine(timeMs = 6_500L, text = "B")
        )
        assertEquals(0, LyricsTimingEngine.findActiveLineIndex(lyrics, 1_000L))
        assertEquals(1, LyricsTimingEngine.findActiveLineIndex(lyrics, 3_000L))
        assertEquals(2, LyricsTimingEngine.findActiveLineIndex(lyrics, 7_000L))
        assertEquals(6_500L, LyricsTimingEngine.resolveNextLineStartMs(lyrics, 0))
        assertEquals(-1L, LyricsTimingEngine.resolveNextLineStartMs(lyrics, 2))
    }

    @Test
    fun computeFocusCharOffsetPacesLongInstrumentalBreaks() {
        val longGapLine = LyricLine(timeMs = 1_000L, text = "Short chorus")
        // Next line is 12s away, so 12-char line paces smoothly within ~2.4s instead of stalling.
        val pacedAtTwoFourSec = LyricsTimingEngine.computeFocusCharOffset(longGapLine, 13_000L, 3_400L)
        assertEquals(longGapLine.text.length.toFloat(), pacedAtTwoFourSec, 0.01f)

        val normalLine = LyricLine(timeMs = 1_000L, text = "Short chorus")
        val halfwayNormal = LyricsTimingEngine.computeFocusCharOffset(normalLine, 4_000L, 2_500L)
        assertEquals(normalLine.text.length / 2f, halfwayNormal, 0.01f)
    }
}
