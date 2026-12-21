package com.shabeki.player

import com.shabeki.player.data.model.BookItem
import com.shabeki.player.data.model.BookMediaType
import com.shabeki.player.data.model.BookProgress
import com.shabeki.player.data.source.ArchiveBooksProvider.Companion.OpenSourceBookGenre
import com.shabeki.player.ui.screens.BookCardKind
import com.shabeki.player.ui.screens.BookCrateBuilder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BookCrateBuilderTest {

    private fun fakeBook(
        id: String,
        title: String = "Book $id",
        author: String = "Author $id",
        type: BookMediaType = BookMediaType.EBOOK,
        localPath: String? = null
    ) = BookItem(
        id = id,
        title = title,
        author = author,
        mediaType = type,
        localFilePath = localPath
    )

    @Test
    fun resumeBookIsPinnedFirstWithCorrectKickerAndHydratedCopy() {
        val resumeStub = fakeBook("b_res", "The Idiot")
        val resumeHydrated = fakeBook("b_res", "The Idiot", localPath = "/books/idiot.epub")
        val cards = BookCrateBuilder.build(
            activeChipId = "for_you",
            resumeBook = resumeStub,
            savedById = mapOf("b_res" to resumeHydrated),
            progressMap = mapOf("b_res" to BookProgress("b_res", progressFraction = 0.42f)),
            genreShelves = listOf(OpenSourceBookGenre.NOVELS to listOf(fakeBook("n1"), fakeBook("n2"))),
            audiobooks = listOf(fakeBook("a1", type = BookMediaType.AUDIOBOOK)),
            personalBooks = emptyList(),
            featuredEbooks = emptyList(),
            modernBooks = emptyList()
        )
        assertEquals("b_res", cards.first().id)
        assertEquals(BookCardKind.RESUME, cards.first().kind)
        assertEquals("Continue reading", cards.first().kicker)
        assertEquals("/books/idiot.epub", cards.first().book.localFilePath)
    }

    @Test
    fun cardsAreDeduplicatedCappedAndSeparateAdjacentKinds() {
        val shared = fakeBook("shared")
        val genres = listOf(
            OpenSourceBookGenre.NOVELS to listOf(shared, fakeBook("n1"), fakeBook("n2"), fakeBook("n3")),
            OpenSourceBookGenre.POETRY to listOf(fakeBook("p1"), fakeBook("p2"), fakeBook("p3")),
            OpenSourceBookGenre.SHORT_STORIES to listOf(fakeBook("s1"), fakeBook("s2")),
            OpenSourceBookGenre.PHILOSOPHY_ESSAYS to listOf(fakeBook("ph1"), fakeBook("ph2"))
        )
        val cards = BookCrateBuilder.build(
            activeChipId = "for_you",
            resumeBook = null,
            savedById = emptyMap(),
            progressMap = emptyMap(),
            genreShelves = genres,
            audiobooks = listOf(fakeBook("a1", type = BookMediaType.AUDIOBOOK), fakeBook("a2", type = BookMediaType.AUDIOBOOK)),
            personalBooks = listOf(shared, fakeBook("r1")),
            featuredEbooks = listOf(fakeBook("c1"), fakeBook("c2")),
            modernBooks = listOf(fakeBook("m1"), fakeBook("m2"))
        )
        assertEquals(BookCrateBuilder.MAX_CARDS, cards.size)
        assertEquals(cards.size, cards.map { it.id }.distinct().size)
        for (i in 1 until cards.size) {
            assertNotEquals(
                "Adjacent cards at ${i - 1} and $i must differ in kind",
                cards[i - 1].kind,
                cards[i].kind
            )
        }
    }

    @Test
    fun tasteChipPromotesMatchingGenreBehindResume() {
        val genres = listOf(
            OpenSourceBookGenre.NOVELS to listOf(fakeBook("n1")),
            OpenSourceBookGenre.POETRY to listOf(fakeBook("p1")),
            OpenSourceBookGenre.PHILOSOPHY_ESSAYS to listOf(fakeBook("ph1"))
        )
        val poetryCards = BookCrateBuilder.build(
            activeChipId = "b_poetry",
            resumeBook = fakeBook("res"),
            savedById = emptyMap(),
            progressMap = emptyMap(),
            genreShelves = genres,
            audiobooks = listOf(fakeBook("a1", type = BookMediaType.AUDIOBOOK)),
            personalBooks = emptyList(),
            featuredEbooks = emptyList(),
            modernBooks = emptyList()
        )
        assertTrue(poetryCards.size >= 3)
        assertEquals(BookCardKind.RESUME, poetryCards[0].kind)
        assertEquals(BookCardKind.POETRY, poetryCards[1].kind)
    }
}
