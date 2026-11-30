package com.kissa.player

import com.kissa.player.data.lyrics.LyricsRepository
import org.junit.Assert.assertEquals
import org.junit.Test

class LyricsParserTest {
    @Test
    fun parseLrcHandlesStandardAndMillisecondFormats() {
        val sample = """
            [01:05.5] Piano chords ring softly
            [00:12.34] Warm rain along Aoyama
            [02:10] End of side A
        """.trimIndent()

        val parsed = LyricsRepository.parseLrc(sample)

        assertEquals(3, parsed.size)
        assertEquals(12_340L, parsed[0].timeMs)
        assertEquals("Warm rain along Aoyama", parsed[0].text)
        assertEquals(65_500L, parsed[1].timeMs)
        assertEquals(130_000L, parsed[2].timeMs)
    }
}
