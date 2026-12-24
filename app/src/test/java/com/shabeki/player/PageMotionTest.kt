package com.shabeki.player

import com.shabeki.player.data.db.BookBookmarkEntity
import com.shabeki.player.data.db.BookHighlightEntity
import com.shabeki.player.data.model.NotebookFilter
import com.shabeki.player.data.model.filterAndGroupNotebookEntries
import com.shabeki.player.ui.components.ENTRANCE_LAST_ORDER
import com.shabeki.player.ui.components.ENTRANCE_TOTAL_MS
import com.shabeki.player.ui.components.pageEntranceProgress
import com.shabeki.player.ui.components.stableRowKeys
import com.shabeki.player.ui.screens.notebookEntryKey
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PageMotionTest {

    @Test
    fun everyBlockStartsHiddenAndHasSettledWhenTheClockRunsOut() {
        for (order in listOf(0, 3, ENTRANCE_LAST_ORDER, ENTRANCE_LAST_ORDER + 40)) {
            assertEquals(0f, pageEntranceProgress(0f, order), 0.001f)
            assertEquals(1f, pageEntranceProgress(ENTRANCE_TOTAL_MS.toFloat(), order), 0.001f)
        }
    }

    @Test
    fun blocksSettleInOrderAndNeverMoveBack() {
        val times = (0..ENTRANCE_TOTAL_MS step 20).map { it.toFloat() }
        for (order in 0..ENTRANCE_LAST_ORDER) {
            val steps = times.map { pageEntranceProgress(it, order) }
            assertTrue(steps.zipWithNext().all { (a, b) -> b >= a - 0.0001f })
            if (order > 0) {
                times.forEach { t ->
                    assertTrue(pageEntranceProgress(t, order) <= pageEntranceProgress(t, order - 1) + 0.0001f)
                }
            }
        }
    }

    @Test
    fun rowKeepsItsKeyWhenAnotherRowGoes() {
        val before = stableRowKeys("t_", listOf("a", "b", "c", "d"))
        val after = stableRowKeys("t_", listOf("a", "c", "d"))
        assertEquals(before - "t_b#0", after)
    }

    @Test
    fun repeatedIdsStillGetDifferentKeys() {
        val keys = stableRowKeys("t_", listOf("a", "b", "a", "a"))
        assertEquals(4, keys.toSet().size)
        assertEquals(listOf("t_a#0", "t_b#0", "t_a#1", "t_a#2"), keys)
    }

    @Test
    fun deletingANoteLeavesEveryOtherNotebookRowInPlace() {
        val highlights = (1L..4L).map { highlight(it, "book-a", chapter = it.toInt()) } + highlight(5L, "book-b", 0)
        val bookmarks = listOf(
            bookmark("book-a", chapter = 1, offset = 0),
            bookmark("book-a", chapter = 1, offset = 40),
            bookmark("book-b", chapter = 1, offset = 0)
        )

        val before = keysOf(highlights, bookmarks)
        val afterHighlight = keysOf(highlights.filterNot { it.id == 1L }, bookmarks)
        val afterBookmark = keysOf(highlights, bookmarks.drop(1))

        assertEquals("keys must be unique", before.size, before.toSet().size)
        assertEquals(8, before.size)
        assertEquals(before - "hl_1", afterHighlight)
        assertEquals(before - "bm_book-a_1_0", afterBookmark)
    }

    private fun keysOf(highlights: List<BookHighlightEntity>, bookmarks: List<BookBookmarkEntity>): List<String> =
        filterAndGroupNotebookEntries(
            highlights = highlights,
            bookmarks = bookmarks,
            booksById = emptyMap(),
            filter = NotebookFilter.ALL,
            colorFilter = null,
            query = ""
        ).flatMap { it.entries }.map(::notebookEntryKey)

    private fun highlight(id: Long, bookId: String, chapter: Int) = BookHighlightEntity(
        id = id,
        bookId = bookId,
        chapterIndex = chapter,
        itemIndex = 1,
        startChar = 0,
        endChar = 5,
        selectedText = "words",
        chapterTitle = "Chapter",
        createdAtMs = id,
        updatedAtMs = id
    )

    private fun bookmark(bookId: String, chapter: Int, offset: Int) = BookBookmarkEntity(
        bookId = bookId,
        chapterIndex = chapter,
        scrollOffset = offset,
        chapterTitle = "Chapter",
        excerpt = "words",
        createdAtMs = offset.toLong()
    )
}
