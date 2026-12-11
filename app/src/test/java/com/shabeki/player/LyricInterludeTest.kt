package com.shabeki.player

import com.shabeki.player.data.model.LyricLine
import com.shabeki.player.data.model.LyricWord
import com.shabeki.player.ui.screens.LyricInterlude
import com.shabeki.player.ui.screens.lyricInterludeAt
import com.shabeki.player.ui.screens.lyricVocalEndMs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** The rests in the singing that the lyric card marks with three filling dots. */
class LyricInterludeTest {

    @Test
    fun leadInBeforeTheFirstLine() {
        val first = LyricLine(timeMs = 12_000L, text = "Hello there")
        assertEquals(
            LyricInterlude(startMs = 0L, endMs = 12_000L, beforeLine = true),
            lyricInterludeAt(first, index = 0, nextLineStartMs = 15_000L, positionMs = 3_000L)
        )
    }

    @Test
    fun noLeadInWhenTheVoiceComesInSoon() {
        val first = LyricLine(timeMs = 2_000L, text = "Hello there")
        assertNull(lyricInterludeAt(first, index = 0, nextLineStartMs = 6_000L, positionMs = 500L))
    }

    @Test
    fun aLaterLineHasNoLeadIn() {
        val line = LyricLine(timeMs = 30_000L, text = "Later on")
        assertNull(lyricInterludeAt(line, index = 4, nextLineStartMs = 40_000L, positionMs = 20_000L))
    }

    @Test
    fun restAfterALineTimedOnlyAtItsStart() {
        // 11 letters pace out to the 2.4 s floor, and the next line is 20 s away.
        val line = LyricLine(timeMs = 10_000L, text = "Short words")
        assertEquals(12_400L, lyricVocalEndMs(line, nextLineStartMs = 30_000L))
        assertNull(lyricInterludeAt(line, index = 3, nextLineStartMs = 30_000L, positionMs = 11_000L))
        assertEquals(
            LyricInterlude(startMs = 12_400L, endMs = 30_000L, beforeLine = false),
            lyricInterludeAt(line, index = 3, nextLineStartMs = 30_000L, positionMs = 20_000L)
        )
        assertNull(lyricInterludeAt(line, index = 3, nextLineStartMs = 30_000L, positionMs = 30_000L))
    }

    @Test
    fun shortRestsAreLeftAlone() {
        // Sung by 12.4 s, next line at 16 s: a 3.6 s rest is too short to mark.
        val line = LyricLine(timeMs = 10_000L, text = "Short words")
        assertNull(lyricInterludeAt(line, index = 3, nextLineStartMs = 16_000L, positionMs = 14_000L))
    }

    @Test
    fun wordTimingSaysWhenTheVoiceStops() {
        val line = LyricLine(
            timeMs = 10_000L,
            text = "two words",
            words = listOf(
                LyricWord(startMs = 10_000L, endMs = 11_000L, text = "two "),
                LyricWord(startMs = 11_000L, endMs = 13_000L, text = "words")
            )
        )
        assertEquals(13_000L, lyricVocalEndMs(line, nextLineStartMs = 20_000L))
        assertEquals(
            LyricInterlude(startMs = 13_000L, endMs = 20_000L, beforeLine = false),
            lyricInterludeAt(line, index = 2, nextLineStartMs = 20_000L, positionMs = 15_000L)
        )
    }

    @Test
    fun aBlankLineRestsFromItsStart() {
        val blank = LyricLine(timeMs = 40_000L, text = "")
        assertEquals(
            LyricInterlude(startMs = 40_000L, endMs = 52_000L, beforeLine = false),
            lyricInterludeAt(blank, index = 9, nextLineStartMs = 52_000L, positionMs = 41_000L)
        )
    }

    @Test
    fun theLastLineHasNoRestAfterIt() {
        val last = LyricLine(timeMs = 180_000L, text = "The end")
        assertNull(lyricInterludeAt(last, index = 30, nextLineStartMs = -1L, positionMs = 200_000L))
    }

    @Test
    fun anUntimedLineHasNoRest() {
        val untimed = LyricLine(timeMs = -1L, text = "Plain words")
        assertNull(lyricInterludeAt(untimed, index = 0, nextLineStartMs = -1L, positionMs = 5_000L))
    }
}
