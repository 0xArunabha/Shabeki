package com.shabeki.player

import com.shabeki.player.data.model.LyricLine
import com.shabeki.player.data.model.LyricWord
import com.shabeki.player.ui.screens.LYRIC_PHRASE_END_SWELL
import com.shabeki.player.ui.screens.LYRIC_SWELL_MAX
import com.shabeki.player.ui.screens.LYRIC_SWELL_MIN
import com.shabeki.player.ui.screens.canSetWordByWord
import com.shabeki.player.ui.screens.lyricTokens
import com.shabeki.player.ui.screens.lyricWordSwells
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** How the lyric card splits a sung line into words, and which words swell. */
class LyricTokenTest {

    @Test
    fun aLineTimedOnlyAtItsStartIsPacedAcrossItsWords() {
        // 11 letters pace out to the 2.4 s floor; each word's share is its length plus its space.
        val tokens = lyricTokens(LyricLine(timeMs = 10_000L, text = "Short words"), nextLineStartMs = 30_000L)
        assertEquals(listOf("Short ", "words"), tokens.map { it.text })
        assertEquals(10_000L, tokens[0].startMs)
        assertEquals(11_200L, tokens[0].endMs)
        assertEquals(11_200L, tokens[1].startMs)
        assertEquals(12_400L, tokens[1].endMs)
        assertEquals(0f, tokens[0].swell, 0f)
        assertEquals(LYRIC_PHRASE_END_SWELL, tokens[1].swell, 0f)
    }

    @Test
    fun theLastLineIsPacedByItsLength() {
        val tokens = lyricTokens(LyricLine(timeMs = 100_000L, text = "The end"), nextLineStartMs = -1L)
        assertEquals(102_400L, tokens.last().endMs)
    }

    @Test
    fun aHeldWordSwellsAndAQuickOneDoesNot() {
        val line = LyricLine(
            timeMs = 5_000L,
            text = "laau tere",
            words = listOf(
                LyricWord(startMs = 5_000L, endMs = 6_400L, text = "laau "),
                LyricWord(startMs = 6_400L, endMs = 6_700L, text = "tere")
            )
        )
        val tokens = lyricTokens(line, nextLineStartMs = 9_000L)
        assertTrue(tokens[0].swell in LYRIC_SWELL_MIN..LYRIC_SWELL_MAX)
        assertEquals(0f, tokens[1].swell, 0f)
        assertEquals(6_400L, tokens[0].endMs)
    }

    @Test
    fun syllablesAreJoinedIntoWordsAndInkedAtTheirOwnPace() {
        val line = LyricLine(
            timeMs = 1_000L,
            text = "Paper boat",
            words = listOf(
                LyricWord(startMs = 1_000L, endMs = 1_400L, text = "Pa"),
                LyricWord(startMs = 1_400L, endMs = 2_000L, text = "per "),
                LyricWord(startMs = 2_000L, endMs = 2_300L, text = "boat")
            )
        )
        val tokens = lyricTokens(line, nextLineStartMs = 5_000L)
        assertEquals(listOf("Paper ", "boat"), tokens.map { it.text })
        assertEquals(1_000L, tokens[0].startMs)
        assertEquals(2_000L, tokens[0].endMs)
        // Halfway through "Pa" one of the word's six letters is inked.
        assertEquals(1f / 6f, tokens[0].inkAt(1_200L), 0.001f)
        // With "Pa" sung and "per " half sung, four of six.
        assertEquals(4f / 6f, tokens[0].inkAt(1_700L), 0.001f)
        assertEquals(0f, tokens[1].inkAt(1_999L), 0f)
        assertEquals(1f, tokens[1].inkAt(2_300L), 0f)
    }

    @Test
    fun theMostHeldWordSwellsAndASecondOnlyWhenHeldLonger() {
        // Four words: a slow one, a quick one, a medium one and the slowest.
        val starts = longArrayOf(0L, 1_400L, 2_900L, 4_080L)
        val ends = longArrayOf(1_400L, 2_450L, 4_080L, 5_530L)
        val letters = intArrayOf(4, 5, 4, 4)
        val swells = lyricWordSwells(starts, ends, letters)
        assertTrue(swells[3] in LYRIC_SWELL_MIN..LYRIC_SWELL_MAX)
        assertTrue(swells[0] > 0f && swells[0] < swells[3])
        assertEquals(0f, swells[1], 0f)
        assertEquals(0f, swells[2], 0f)
    }

    @Test
    fun quickWordsNeverSwell() {
        val swells = lyricWordSwells(longArrayOf(0L, 400L, 800L), longArrayOf(400L, 800L, 1_200L), intArrayOf(3, 4, 2))
        assertTrue(swells.all { it == 0f })
    }

    @Test
    fun aGrownWordStaysGrownAndOnlyGlowsWhileHeld() {
        val line = LyricLine(
            timeMs = 0L,
            text = "Hold",
            words = listOf(LyricWord(startMs = 0L, endMs = 1_600L, text = "Hold"))
        )
        val held = lyricTokens(line, nextLineStartMs = 4_000L).single()
        assertTrue(held.swell > 0f)
        assertEquals(0f, held.growAt(0L), 0f)
        assertEquals(1f, held.growAt(1_000L), 0f)
        assertEquals(1f, held.growAt(3_000L), 0f)
        assertTrue(held.glowAt(1_000L) > 0.9f)
        assertEquals(0f, held.glowAt(3_000L), 0f)
        assertEquals(0f, lyricTokens(line, nextLineStartMs = 4_000L, swellOn = false).single().swell, 0f)
    }

    @Test
    fun onlyScriptsThatBreakAtSpacesAreSetWordByWord() {
        assertTrue(canSetWordByWord("Kaagaz ke phool"))
        assertTrue(canSetWordByWord("तेरी हँसी को"))
        assertFalse(canSetWordByWord("君の名は"))
        assertFalse(canSetWordByWord("حبيبي يا نور العين"))
        assertFalse(canSetWordByWord("   "))
    }
}
