package com.shabeki.player

import com.shabeki.player.audio.LiveLyricsFormatter
import com.shabeki.player.data.model.LyricLine
import com.shabeki.player.data.model.LyricsResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LiveLyricsFormatterTest {

    @Test
    fun resolveSnapshotReturnsNullForMissingOrUnsyncedLyrics() {
        assertNull(LiveLyricsFormatter.resolveSnapshot(null, 5_000L, "Song", "Artist"))
        val unsynced = LyricsResult(
            lines = listOf(LyricLine(timeMs = -1L, text = "Plain text")),
            isSynced = false,
            sourceLabel = "LRCLIB Plain"
        )
        assertNull(LiveLyricsFormatter.resolveSnapshot(unsynced, 5_000L, "Song", "Artist"))
    }

    @Test
    fun resolveSnapshotHandlesIntroActiveLineBackgroundSkipAndInterlude() {
        val synced = LyricsResult(
            lines = listOf(
                LyricLine(timeMs = 5_000L, text = "Opening\nverse line\tis super long for chip", endTimeMs = 8_000L),
                LyricLine(timeMs = 8_200L, text = "(ooh)", endTimeMs = 9_200L, isBackground = true),
                LyricLine(timeMs = 18_000L, text = "Second verse arrives", endTimeMs = 21_000L)
            ),
            isSynced = true,
            sourceLabel = "Apple Music",
            offsetMs = 500L
        )

        // Intro at 2000ms (+500ms offset = 2500ms < 4750ms)
        val intro = LiveLyricsFormatter.resolveSnapshot(synced, 2_000L, "Track", "Singer")
        assertNotNull(intro)
        assertFalse(intro!!.hasActiveVocal)
        assertEquals("• • •", intro.currentLine)
        assertEquals("", intro.chipText)
        assertEquals("Opening verse line is super long for chip", intro.nextLine)
        assertEquals("Track · Singer", intro.secondaryText)

        // Active line at 4800ms (+500ms offset = 5300ms) skips background "(ooh)" for nextLine preview
        val active = LiveLyricsFormatter.resolveSnapshot(synced, 4_800L, "Track", "Singer")
        assertNotNull(active)
        assertTrue(active!!.hasActiveVocal)
        assertEquals("Opening verse line is super long for chip", active.currentLine)
        assertEquals("Second verse arrives", active.nextLine)
        assertTrue(active.chipText.length <= 26)
        assertTrue(active.chipText.endsWith("…"))

        // Instrumental interlude between 8000ms and 18000ms (10s gap >= 6s)
        val interlude = LiveLyricsFormatter.resolveSnapshot(synced, 11_000L, "Track", "Singer")
        assertNotNull(interlude)
        assertFalse(interlude!!.hasActiveVocal)
        assertEquals("• • •", interlude.currentLine)
        assertEquals("• • •", interlude.chipText)
        assertEquals("Second verse arrives", interlude.nextLine)
    }

    @Test
    fun formatShortChipPreservesShortTextAndTruncatesLongText() {
        assertEquals("Short line", LiveLyricsFormatter.formatShortChip("  Short\nline "))
        val truncated = LiveLyricsFormatter.formatShortChip("This is an extraordinarily long lyric line", maxChars = 12)
        assertTrue(truncated.length <= 12)
        assertTrue(truncated.endsWith("…"))
    }
}
