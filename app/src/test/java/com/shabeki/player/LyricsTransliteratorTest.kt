package com.shabeki.player

import com.shabeki.player.data.lyrics.LyricsTransliterator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class LyricsTransliteratorTest {

    @Test
    fun `latin lines return null without duplicating text`() {
        assertNull(LyricsTransliterator.transliterateLine("Hold me closer in the glow"))
        assertNull(LyricsTransliterator.transliterateLine("   "))
        assertFalse(LyricsTransliterator.hasNonLatinLetters("Chaukhat (Acoustic) 2026!"))
    }

    @Test
    fun `devanagari lyric produces conversational romanization`() {
        val line1 = LyricsTransliterator.transliterateLine("पर फ़िर कभी मिले")
        val line2 = LyricsTransliterator.transliterateLine("हम यहीं")
        assertNotNull(line1)
        assertNotNull(line2)
        assertEquals("par fir kabhee mile", line1)
        assertEquals("ham yaheen", line2)
    }

    @Test
    fun `bengali lyric produces natural romanization`() {
        val result = LyricsTransliterator.transliterateBengali("আমার সোনার বাংলা")
        assertEquals("amar sonar bangla", result)
    }
}
