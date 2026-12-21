package com.shabeki.player

import com.shabeki.player.data.db.BookBookmarkEntity
import com.shabeki.player.data.db.BookHighlightEntity
import com.shabeki.player.data.model.BookItem
import com.shabeki.player.data.model.BookMediaType
import com.shabeki.player.data.model.NotebookEntry
import com.shabeki.player.data.model.NotebookFilter
import com.shabeki.player.data.model.filterAndGroupNotebookEntries
import com.shabeki.player.data.model.formatNotebookChapterLabel
import com.shabeki.player.data.model.formatNotebookExportText
import com.shabeki.player.data.model.notebookColorLabel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NotesNotebookLogicTest {

    private val bookA = BookItem(
        id = "book_a",
        title = "The Idiot",
        author = "Fyodor Dostoevsky",
        mediaType = BookMediaType.EBOOK
    )
    private val bookB = BookItem(
        id = "book_b",
        title = "Gitanjali",
        author = "Rabindranath Tagore",
        mediaType = BookMediaType.EBOOK
    )
    private val booksById = mapOf(bookA.id to bookA, bookB.id to bookB)

    private fun hl(
        id: Long,
        bookId: String,
        chapterIndex: Int = 0,
        itemIndex: Int = 1,
        startChar: Int = 0,
        colorId: String = "YELLOW",
        selectedText: String = "Passage $id",
        note: String = "",
        chapterTitle: String = "Opening",
        createdAtMs: Long = 1000L,
        updatedAtMs: Long = createdAtMs
    ) = BookHighlightEntity(
        id = id,
        bookId = bookId,
        chapterIndex = chapterIndex,
        itemIndex = itemIndex,
        startChar = startChar,
        endChar = startChar + selectedText.length,
        colorId = colorId,
        selectedText = selectedText,
        note = note,
        chapterTitle = chapterTitle,
        createdAtMs = createdAtMs,
        updatedAtMs = updatedAtMs
    )

    private fun bm(
        bookId: String,
        chapterIndex: Int = 0,
        scrollOffset: Int = 0,
        chapterTitle: String = "Opening",
        excerpt: String = "Bookmark excerpt",
        createdAtMs: Long = 1000L
    ) = BookBookmarkEntity(
        bookId = bookId,
        chapterIndex = chapterIndex,
        scrollOffset = scrollOffset,
        chapterTitle = chapterTitle,
        excerpt = excerpt,
        createdAtMs = createdAtMs
    )

    @Test
    fun filterAllReturnsHighlightsAndBookmarks() {
        val groups = filterAndGroupNotebookEntries(
            highlights = listOf(hl(1, "book_a", note = "Key theme", createdAtMs = 2000L)),
            bookmarks = listOf(bm("book_a", scrollOffset = 5, createdAtMs = 1500L)),
            booksById = booksById,
            filter = NotebookFilter.ALL,
            colorFilter = null,
            query = ""
        )
        assertEquals(1, groups.size)
        assertEquals(2, groups.first().entries.size)
        assertTrue(groups.first().entries.any { it is NotebookEntry.HighlightEntry })
        assertTrue(groups.first().entries.any { it is NotebookEntry.BookmarkEntry })
    }

    @Test
    fun filterHighlightsExcludesBookmarks() {
        val groups = filterAndGroupNotebookEntries(
            highlights = listOf(
                hl(1, "book_a", note = ""),
                hl(2, "book_a", note = "With note")
            ),
            bookmarks = listOf(bm("book_a", scrollOffset = 10)),
            booksById = booksById,
            filter = NotebookFilter.HIGHLIGHTS,
            colorFilter = null,
            query = ""
        )
        assertEquals(1, groups.size)
        assertEquals(2, groups.first().entries.size)
        assertTrue(groups.first().entries.all { it is NotebookEntry.HighlightEntry })
    }

    @Test
    fun filterNotesReturnsOnlyHighlightsWithNonBlankNote() {
        val groups = filterAndGroupNotebookEntries(
            highlights = listOf(
                hl(1, "book_a", note = ""),
                hl(2, "book_a", note = "   "),
                hl(3, "book_a", note = "Check motif")
            ),
            bookmarks = listOf(bm("book_a")),
            booksById = booksById,
            filter = NotebookFilter.NOTES,
            colorFilter = null,
            query = ""
        )
        assertEquals(1, groups.size)
        val entries = groups.first().entries
        assertEquals(1, entries.size)
        assertEquals(3L, (entries.first() as NotebookEntry.HighlightEntry).entity.id)
    }

    @Test
    fun filterBookmarksReturnsOnlyBookmarksAndIgnoresColorFilter() {
        val groups = filterAndGroupNotebookEntries(
            highlights = listOf(hl(1, "book_a", colorId = "SAGE", note = "Note")),
            bookmarks = listOf(bm("book_b", excerpt = "Saved page")),
            booksById = booksById,
            filter = NotebookFilter.BOOKMARKS,
            colorFilter = "ROSE",
            query = ""
        )
        assertEquals(1, groups.size)
        assertEquals("book_b", groups.first().bookId)
        assertEquals(1, groups.first().entries.size)
        assertTrue(groups.first().entries.first() is NotebookEntry.BookmarkEntry)
    }

    @Test
    fun colorFilterMatchesCaseInsensitivelyAndExcludesBookmarksOnAll() {
        val groups = filterAndGroupNotebookEntries(
            highlights = listOf(
                hl(1, "book_a", colorId = "YELLOW"),
                hl(2, "book_a", colorId = "SAGE"),
                hl(3, "book_b", colorId = "sage")
            ),
            bookmarks = listOf(bm("book_a", createdAtMs = 9999L)),
            booksById = booksById,
            filter = NotebookFilter.ALL,
            colorFilter = "Sage",
            query = ""
        )
        assertEquals(2, groups.size)
        val ids = groups.flatMap { it.entries }.map { (it as NotebookEntry.HighlightEntry).entity.id }.toSet()
        assertEquals(setOf(2L, 3L), ids)
    }

    @Test
    fun blankColorFilterIsIgnored() {
        val groups = filterAndGroupNotebookEntries(
            highlights = listOf(hl(1, "book_a", colorId = "SKY")),
            bookmarks = listOf(bm("book_a", scrollOffset = 3)),
            booksById = booksById,
            filter = NotebookFilter.ALL,
            colorFilter = "   ",
            query = ""
        )
        assertEquals(2, groups.single().entries.size)
    }

    @Test
    fun searchMatchesPassageNoteBookTitleAndChapterTitleCaseInsensitively() {
        val highlights = listOf(
            hl(1, "book_a", selectedText = "Beauty will save the world", chapterTitle = "Part One"),
            hl(2, "book_a", selectedText = "Quiet room", note = "Compare with WINTER imagery", chapterTitle = "Part Two"),
            hl(3, "book_b", selectedText = "Where the mind is without fear", chapterTitle = "Song XXXV")
        )
        val bookmarks = listOf(
            bm("book_b", chapterTitle = "Epilogue", excerpt = "Silent lamp")
        )

        val byPassage = filterAndGroupNotebookEntries(highlights, bookmarks, booksById, NotebookFilter.ALL, null, "BEAUTY")
        assertEquals(listOf(1L), byPassage.flatMap { it.entries }.map { (it as NotebookEntry.HighlightEntry).entity.id })

        val byNote = filterAndGroupNotebookEntries(highlights, bookmarks, booksById, NotebookFilter.ALL, null, "winter")
        assertEquals(listOf(2L), byNote.flatMap { it.entries }.map { (it as NotebookEntry.HighlightEntry).entity.id })

        val byBookTitle = filterAndGroupNotebookEntries(highlights, bookmarks, booksById, NotebookFilter.ALL, null, "gitanjali")
        assertEquals(1, byBookTitle.size)
        assertEquals("book_b", byBookTitle.first().bookId)
        assertEquals(2, byBookTitle.first().entries.size)

        val byChapterTitle = filterAndGroupNotebookEntries(highlights, bookmarks, booksById, NotebookFilter.ALL, null, "epilogue")
        assertEquals(1, byChapterTitle.size)
        assertTrue(byChapterTitle.first().entries.single() is NotebookEntry.BookmarkEntry)
    }

    @Test
    fun bookGroupsOrderByMostRecentActivityAndEntriesByReadingOrder() {
        val highlights = listOf(
            hl(1, "book_a", chapterIndex = 2, itemIndex = 1, startChar = 0, createdAtMs = 1000L),
            hl(2, "book_a", chapterIndex = 0, itemIndex = 4, startChar = 5, createdAtMs = 5000L),
            hl(3, "book_a", chapterIndex = 0, itemIndex = 4, startChar = 1, createdAtMs = 2000L),
            hl(4, "book_b", chapterIndex = 0, itemIndex = 1, createdAtMs = 3000L, updatedAtMs = 8000L)
        )
        val groups = filterAndGroupNotebookEntries(
            highlights = highlights,
            bookmarks = listOf(bm("book_a", chapterIndex = 1, scrollOffset = 0, createdAtMs = 1500L)),
            booksById = booksById,
            filter = NotebookFilter.ALL,
            colorFilter = null,
            query = ""
        )
        // book_b has updatedAtMs = 8000L, book_a max is 5000L
        assertEquals(listOf("book_b", "book_a"), groups.map { it.bookId })

        val bookAEntries = groups[1].entries
        assertEquals(listOf(0, 0, 1, 2), bookAEntries.map { it.chapterIndex })
        assertEquals(3L, (bookAEntries[0] as NotebookEntry.HighlightEntry).entity.id)
        assertEquals(2L, (bookAEntries[1] as NotebookEntry.HighlightEntry).entity.id)
        assertTrue(bookAEntries[2] is NotebookEntry.BookmarkEntry)
        assertEquals(1L, (bookAEntries[3] as NotebookEntry.HighlightEntry).entity.id)
    }

    @Test
    fun missingBookUsesUnknownBookFallbackAndEmptyInputsReturnEmptyList() {
        val empty = filterAndGroupNotebookEntries(emptyList(), emptyList(), booksById, NotebookFilter.ALL, null, "")
        assertTrue(empty.isEmpty())

        val groups = filterAndGroupNotebookEntries(
            highlights = listOf(hl(1, "orphan_id")),
            bookmarks = emptyList(),
            booksById = booksById,
            filter = NotebookFilter.ALL,
            colorFilter = null,
            query = ""
        )
        assertEquals(1, groups.size)
        assertEquals("Unknown book", groups.first().title)
        assertEquals("", groups.first().author)
    }

    @Test
    fun tieBreakOrdersGroupsAlphabeticallyByTitle() {
        val groups = filterAndGroupNotebookEntries(
            highlights = listOf(
                hl(1, "book_a", createdAtMs = 4000L),
                hl(2, "book_b", createdAtMs = 4000L)
            ),
            bookmarks = emptyList(),
            booksById = booksById,
            filter = NotebookFilter.ALL,
            colorFilter = null,
            query = ""
        )
        assertEquals(listOf("Gitanjali", "The Idiot"), groups.map { it.title })
    }

    @Test
    fun formatExportProducesCleanPlainTextWithoutBannedJargon() {
        assertEquals("", formatNotebookExportText(emptyList()))

        val groups = filterAndGroupNotebookEntries(
            highlights = listOf(
                hl(
                    id = 1,
                    bookId = "book_a",
                    chapterIndex = 0,
                    colorId = "ROSE",
                    selectedText = "Beauty will save the world.",
                    note = "Central motif",
                    chapterTitle = "Prince Myshkin",
                    createdAtMs = 5000L
                )
            ),
            bookmarks = listOf(
                bm(
                    bookId = "book_b",
                    chapterIndex = 2,
                    chapterTitle = "Chapter 3",
                    excerpt = "Into that heaven of freedom",
                    createdAtMs = 3000L
                )
            ),
            booksById = booksById,
            filter = NotebookFilter.ALL,
            colorFilter = null,
            query = ""
        )

        val exported = formatNotebookExportText(groups)
        assertTrue(exported.startsWith("Notes and highlights\n"))
        assertTrue(exported.contains("2 entries across 2 books"))
        assertTrue(exported.contains("The Idiot"))
        assertTrue(exported.contains("by Fyodor Dostoevsky"))
        assertTrue(exported.contains("[Chapter 1, Prince Myshkin]"))
        assertTrue(exported.contains("“Beauty will save the world.”"))
        assertTrue(exported.contains("Note: Central motif"))
        assertTrue(exported.contains("(Terracotta)"))
        assertTrue(exported.contains("[Chapter 3]"))
        assertTrue(exported.contains("Bookmark: “Into that heaven of freedom”"))

        val banned = listOf("Crate", "Platter", "Logbook", "Ledger", "Dostoy", "—", "->", "→", "...")
        banned.forEach { term ->
            assertFalse("Export must not contain '$term'", exported.contains(term, ignoreCase = true))
        }
    }

    @Test
    fun helperLabelsUseSentenceCase() {
        assertEquals("Amber", notebookColorLabel("YELLOW"))
        assertEquals("Sage", notebookColorLabel("sage"))
        assertEquals("Terracotta", notebookColorLabel("ROSE"))
        assertEquals("Slate blue", notebookColorLabel("SKY"))
        assertEquals("Amber", notebookColorLabel("UNKNOWN"))

        assertEquals("Chapter 2", formatNotebookChapterLabel(1, ""))
        assertEquals("Chapter 3", formatNotebookChapterLabel(2, "Chapter 3"))
        assertEquals("Chapter 1, Prologue", formatNotebookChapterLabel(0, "Prologue"))
    }
}
