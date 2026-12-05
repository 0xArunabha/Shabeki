package com.shabeki.player

import com.shabeki.player.data.model.SearchQuerySuggestion
import com.shabeki.player.data.model.TasteInterest
import com.shabeki.player.data.model.TastePreferences
import com.shabeki.player.data.source.SearchHistoryEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SearchHistoryEngineTest {

    @Test
    fun addRemoveAndJsonRoundTripRespectBoundsAndCaseDeduplication() {
        var list = SearchHistoryEngine.addQuery(emptyList(), " ")
        assertTrue(list.isEmpty())
        list = SearchHistoryEngine.addQuery(list, "a")
        assertTrue(list.isEmpty())

        list = listOf("Bill Evans", "Miles Davis", "Gitanjali", "Dostoevsky", "Bach", "Coltrane", "Chet Baker", "Tagore")
        val promoted = SearchHistoryEngine.addQuery(list, "  miles davis ")
        assertEquals(SearchHistoryEngine.MAX_HISTORY, promoted.size)
        assertEquals("miles davis", promoted.first())
        assertEquals(1, promoted.count { it.equals("miles davis", ignoreCase = true) })

        val appended = SearchHistoryEngine.addQuery(promoted, "Anupam Roy")
        assertEquals(SearchHistoryEngine.MAX_HISTORY, appended.size)
        assertEquals("Anupam Roy", appended.first())
        assertFalse(appended.contains("Tagore"))

        val removed = SearchHistoryEngine.removeQuery(appended, "MILES DAVIS")
        assertEquals(SearchHistoryEngine.MAX_HISTORY - 1, removed.size)
        assertFalse(removed.any { it.equals("miles davis", ignoreCase = true) })

        val encoded = SearchHistoryEngine.encodeJson(removed)
        assertEquals(removed, SearchHistoryEngine.decodeJson(encoded))
        assertEquals(emptyList<String>(), SearchHistoryEngine.decodeJson("not valid json"))
    }

    @Test
    fun buildMusicSuggestionsSurfacesRecentOnEmptyAndPrefixMatchesWhileTyping() {
        val prefs = TastePreferences(selectedIds = setOf(TasteInterest.MUSIC_JAZZ.id))
        val defaults = listOf(
            SearchQuerySuggestion("late night jazz piano trio", "NOCTURNE"),
            SearchQuerySuggestion("city pop", "JAPAN")
        )
        val localHints = listOf(
            "John Coltrane" to "IN LIBRARY",
            "Debussy" to "IN LIBRARY"
        )

        val idle = SearchHistoryEngine.buildMusicSuggestions(
            query = "",
            recentQueries = listOf("bill evans", "John Coltrane"),
            tastePreferences = prefs,
            localHints = localHints,
            defaults = defaults
        )
        assertTrue(idle[0].isRecent)
        assertEquals("bill evans", idle[0].query)
        assertEquals("John Coltrane", idle[1].query)
        assertFalse(idle.drop(2).any { it.isRecent })

        val typingJ = SearchHistoryEngine.buildMusicSuggestions(
            query = "j",
            recentQueries = listOf("late night jazz piano trio"),
            tastePreferences = prefs,
            localHints = localHints,
            defaults = defaults
        )
        assertTrue(typingJ.isNotEmpty())
        assertEquals("John Coltrane", typingJ.first().query)
        assertTrue(typingJ.any { it.query.contains("jazz", ignoreCase = true) })
        assertFalse(typingJ.any { it.query == "Debussy" })
    }

    @Test
    fun buildBookSuggestionsRanksPrefixAndLocalShelfMatchesFirst() {
        val prefs = TastePreferences(selectedIds = setOf(TasteInterest.BOOKS_CLASSICS.id))
        val defaults = listOf(
            SearchQuerySuggestion("Sherlock Holmes", "DETECTIVE"),
            SearchQuerySuggestion("Fyodor Dostoevsky", "RUSSIAN")
        )
        val localHints = listOf(
            "Demons" to "YOUR SHELF",
            "Meditations" to "YOUR SHELF",
            "Poetics" to "YOUR SHELF"
        )

        val typingD = SearchHistoryEngine.buildBookSuggestions(
            query = "d",
            recentQueries = listOf("Fyodor Dostoevsky"),
            tastePreferences = prefs,
            localHints = localHints,
            defaults = defaults
        )
        assertEquals("Demons", typingD.first().query)
        assertEquals("Fyodor Dostoevsky", typingD[1].query)
        assertTrue(typingD[1].isRecent)
        assertFalse(typingD.any { it.query == "Poetics" })
    }
}
