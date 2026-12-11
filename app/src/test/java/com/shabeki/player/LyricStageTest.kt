package com.shabeki.player

import com.shabeki.player.data.lyrics.LyricsRepository
import com.shabeki.player.data.model.LyricLine
import com.shabeki.player.data.model.LyricWord
import com.shabeki.player.data.model.LyricsResult
import com.shabeki.player.ui.screens.LYRIC_FOCUS_HOLD_MS
import com.shabeki.player.ui.screens.LYRIC_STAGE_ANCHOR
import com.shabeki.player.ui.screens.lyricStageAnchorTop
import com.shabeki.player.ui.screens.lyricStageFocus
import com.shabeki.player.ui.screens.lyricStageFocusStartMs
import com.shabeki.player.ui.screens.lyricStageLines
import com.shabeki.player.ui.screens.lyricVocalEndMs
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/** Which line holds the lyric card's stage, and where word-timed lyrics come from. */
class LyricStageTest {

    private fun wordLine(start: Long, end: Long, text: String) = LyricLine(
        timeMs = start,
        text = text,
        endTimeMs = end,
        words = listOf(LyricWord(startMs = start, endMs = end, text = text))
    )

    @Test
    fun theFirstLineWaitsOnTheStageWhileTheRecordPlaysIn() {
        val lines = lyricStageLines(listOf(wordLine(5_000L, 7_000L, "One"), wordLine(8_000L, 9_000L, "Two")))
        assertEquals(0, lyricStageFocus(lines, 0L))
        assertEquals(0, lyricStageFocus(lines, 7_500L))
        assertEquals(1, lyricStageFocus(lines, 8_000L))
    }

    @Test
    fun aLineKeepsTheStageWhileItsLastWordEnds() {
        // The second line starts at 2 s while the first is still sung until 2.3 s.
        val lines = lyricStageLines(listOf(wordLine(0L, 2_300L, "First"), wordLine(2_000L, 4_000L, "Second")))
        assertEquals(2_300L, lyricStageFocusStartMs(lines, 1))
        assertEquals(0, lyricStageFocus(lines, 2_100L))
        assertEquals(1, lyricStageFocus(lines, 2_300L))
    }

    @Test
    fun aLineKeepsTheStageNoLongerThanTheHold() {
        val lines = lyricStageLines(listOf(wordLine(0L, 5_000L, "Long"), wordLine(2_000L, 6_000L, "Over")))
        assertEquals(2_000L + LYRIC_FOCUS_HOLD_MS, lyricStageFocusStartMs(lines, 1))
    }

    @Test
    fun backgroundVoicesSitUnderTheLineBefore() {
        val main = wordLine(0L, 2_000L, "Lead")
        val voice = wordLine(500L, 1_500L, "(echo)").copy(isBackground = true)
        val lines = lyricStageLines(listOf(main, voice, wordLine(3_000L, 4_000L, "Next")))
        assertEquals(2, lines.size)
        assertSame(voice, lines[0].backing.single())
    }

    @Test
    fun anEndInferredFromTheNextLineIsNotTakenAsWhenTheVoiceStops() {
        val inferred = LyricLine(timeMs = 10_000L, text = "Short words", endTimeMs = 30_000L)
        assertEquals(12_400L, lyricVocalEndMs(inferred, nextLineStartMs = 30_000L))
        val own = LyricLine(timeMs = 10_000L, text = "Short words", endTimeMs = 13_000L)
        assertEquals(13_000L, lyricVocalEndMs(own, nextLineStartMs = 30_000L))
    }

    @Test
    fun unisonLyricsInsideItsDataWrapperAreRead() {
        val ttml = "<tt xmlns=\"http://www.w3.org/ns/ttml\"><body><div>" +
            "<p begin=\"00:01.000\" end=\"00:03.000\">" +
            "<span begin=\"00:01.000\" end=\"00:01.500\">Paper</span> " +
            "<span begin=\"00:01.500\" end=\"00:03.000\">boats</span>" +
            "</p></div></body></tt>"
        val body = JSONObject()
            .put("success", true)
            .put("data", JSONObject().put("lyrics", ttml).put("format", "ttml").put("syncType", "richsync"))
            .toString()
        val result = LyricsRepository.parseUnisonResponse(body)
        assertNotNull(result)
        assertTrue(result!!.isSynced)
        assertEquals(1, result.lines.size)
        assertEquals(2, result.lines[0].words.size)
        assertEquals(1_000L, result.lines[0].timeMs)
        assertNull(LyricsRepository.parseUnisonResponse(JSONObject().put("success", false).toString()))
    }

    @Test
    fun wordTimedLyricsWinOverLineTimedOnes() {
        val lineTimed = LyricsResult(lines = listOf(LyricLine(timeMs = 0L, text = "Line")), isSynced = true, sourceLabel = "LRCLIB Synced")
        val wordTimed = LyricsResult(lines = listOf(wordLine(0L, 900L, "Word")), isSynced = true, sourceLabel = "Unison")
        assertSame(
            wordTimed,
            LyricsRepository.pickWordTimedOrSynced(listOf(null, wordTimed), listOf(lineTimed, wordTimed))
        )
        assertSame(
            lineTimed,
            LyricsRepository.pickWordTimedOrSynced(listOf(null, null), listOf(lineTimed, null))
        )
        assertNull(LyricsRepository.pickWordTimedOrSynced(listOf(null), listOf(null)))
    }

    @Test
    fun stageLineCentersAroundAnchorWithoutLeavingLowerHalfEmpty() {
        val top = lyricStageAnchorTop(
            stageHeight = 1000,
            activeHeight = 200,
            nextHeight = 200,
            gapPx = 55,
            bottomPadPx = 20
        )
        val expectedCenter = kotlin.math.round(1000 * LYRIC_STAGE_ANCHOR).toInt()
        assertEquals(expectedCenter - 100, top)
        assertTrue(top + 200 + 55 + 200 + 20 <= 1000)
    }

    @Test
    fun stageLineReservesBottomRoomForNextLineOnCompactStages() {
        val top = lyricStageAnchorTop(
            stageHeight = 650,
            activeHeight = 200,
            nextHeight = 200,
            gapPx = 55,
            bottomPadPx = 20
        )
        assertEquals(175, top)
        assertEquals(630, top + 200 + 55 + 200)
    }

    @Test
    fun stageLineNeverPushesAboveTopOnVerySmallStages() {
        val top = lyricStageAnchorTop(
            stageHeight = 400,
            activeHeight = 200,
            nextHeight = 200,
            gapPx = 55,
            bottomPadPx = 20
        )
        assertEquals(0, top)
    }

    @Test
    fun stageLastLineCentersWithoutReservingNextLine() {
        val top = lyricStageAnchorTop(
            stageHeight = 1000,
            activeHeight = 120,
            nextHeight = 0,
            gapPx = 55,
            bottomPadPx = 20
        )
        val expectedCenter = kotlin.math.round(1000 * LYRIC_STAGE_ANCHOR).toInt()
        assertEquals(expectedCenter - 60, top)
    }
}
