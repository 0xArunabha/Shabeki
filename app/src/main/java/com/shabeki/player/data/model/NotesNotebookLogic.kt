package com.shabeki.player.data.model

import androidx.compose.runtime.Immutable
import com.shabeki.player.data.db.BookBookmarkEntity
import com.shabeki.player.data.db.BookHighlightEntity
import java.util.Locale

enum class NotebookFilter(val label: String) {
    ALL("All"),
    HIGHLIGHTS("Highlights"),
    NOTES("Notes"),
    BOOKMARKS("Bookmarks")
}

@Immutable
sealed interface NotebookEntry {
    val bookId: String
    val chapterIndex: Int
    val chapterTitle: String
    val timestampMs: Long
    val searchableText: String

    @Immutable
    data class HighlightEntry(
        val entity: BookHighlightEntity,
        val book: BookItem?
    ) : NotebookEntry {
        override val bookId: String
            get() = entity.bookId

        override val chapterIndex: Int
            get() = entity.chapterIndex

        override val chapterTitle: String
            get() = entity.chapterTitle

        override val timestampMs: Long
            get() = maxOf(entity.updatedAtMs, entity.createdAtMs)

        override val searchableText: String
            get() = listOfNotNull(
                entity.selectedText,
                entity.note,
                entity.chapterTitle,
                book?.title,
                book?.author
            )
                .filter { it.isNotBlank() }
                .joinToString(" ")
    }

    @Immutable
    data class BookmarkEntry(
        val entity: BookBookmarkEntity,
        val book: BookItem?
    ) : NotebookEntry {
        override val bookId: String
            get() = entity.bookId

        override val chapterIndex: Int
            get() = entity.chapterIndex

        override val chapterTitle: String
            get() = entity.chapterTitle

        override val timestampMs: Long
            get() = entity.createdAtMs

        override val searchableText: String
            get() = listOfNotNull(
                entity.excerpt,
                entity.chapterTitle,
                book?.title,
                book?.author
            )
                .filter { it.isNotBlank() }
                .joinToString(" ")
    }
}

@Immutable
data class NotebookBookGroup(
    val bookId: String,
    val book: BookItem?,
    val title: String,
    val author: String,
    val entries: List<NotebookEntry>
)

fun notebookColorLabel(colorId: String): String = when (colorId.trim().uppercase(Locale.ROOT)) {
    "SAGE" -> "Sage"
    "ROSE" -> "Terracotta"
    "SKY" -> "Slate blue"
    else -> "Amber"
}

fun formatNotebookChapterLabel(chapterIndex: Int, chapterTitle: String): String {
    val trimmed = chapterTitle.trim()
    val chapterNum = (chapterIndex + 1).coerceAtLeast(1)
    return when {
        trimmed.isBlank() -> "Chapter $chapterNum"
        trimmed.startsWith("chapter", ignoreCase = true) -> trimmed
        else -> "Chapter $chapterNum, $trimmed"
    }
}

fun filterAndGroupNotebookEntries(
    highlights: List<BookHighlightEntity>,
    bookmarks: List<BookBookmarkEntity>,
    booksById: Map<String, BookItem>,
    filter: NotebookFilter,
    colorFilter: String?,
    query: String
): List<NotebookBookGroup> {
    val normalizedColor = colorFilter?.trim()?.takeIf { it.isNotEmpty() }?.uppercase(Locale.ROOT)
    val needle = query.trim()

    val entries = ArrayList<NotebookEntry>(highlights.size + bookmarks.size)

    if (filter != NotebookFilter.BOOKMARKS) {
        highlights.forEach { hl ->
            if (filter == NotebookFilter.NOTES && hl.note.isBlank()) return@forEach
            if (normalizedColor != null && !hl.colorId.trim().equals(normalizedColor, ignoreCase = true)) {
                return@forEach
            }
            entries += NotebookEntry.HighlightEntry(hl, booksById[hl.bookId])
        }
    }

    if (filter == NotebookFilter.ALL || filter == NotebookFilter.BOOKMARKS) {
        // Bookmarks have no highlight color, so hide them when a specific color is active on All.
        if (filter == NotebookFilter.BOOKMARKS || normalizedColor == null) {
            bookmarks.forEach { bm ->
                entries += NotebookEntry.BookmarkEntry(bm, booksById[bm.bookId])
            }
        }
    }

    val filtered = if (needle.isEmpty()) {
        entries
    } else {
        entries.filter { it.searchableText.contains(needle, ignoreCase = true) }
    }

    if (filtered.isEmpty()) return emptyList()

    val entryComparator = compareBy<NotebookEntry>(
        { it.chapterIndex },
        { entry ->
            when (entry) {
                is NotebookEntry.HighlightEntry -> entry.entity.itemIndex
                is NotebookEntry.BookmarkEntry -> entry.entity.scrollOffset
            }
        },
        { entry ->
            when (entry) {
                is NotebookEntry.HighlightEntry -> entry.entity.startChar
                is NotebookEntry.BookmarkEntry -> 0
            }
        },
        { entry ->
            when (entry) {
                is NotebookEntry.HighlightEntry -> 0
                is NotebookEntry.BookmarkEntry -> 1
            }
        },
        { -it.timestampMs }
    )

    return filtered
        .groupBy { it.bookId }
        .map { (bookId, groupEntries) ->
            val book = booksById[bookId]
            val title = book?.title?.trim()?.takeIf { it.isNotEmpty() } ?: "Unknown book"
            val author = book?.author?.trim().orEmpty()
            NotebookBookGroup(
                bookId = bookId,
                book = book,
                title = title,
                author = author,
                entries = groupEntries.sortedWith(entryComparator)
            )
        }
        .sortedWith(
            compareByDescending<NotebookBookGroup> { group ->
                group.entries.maxOfOrNull { it.timestampMs } ?: Long.MIN_VALUE
            }
                .thenBy { it.title.lowercase(Locale.ROOT) }
                .thenBy { it.bookId }
        )
}

fun formatNotebookExportText(groups: List<NotebookBookGroup>): String {
    if (groups.isEmpty()) return ""
    val totalEntries = groups.sumOf { it.entries.size }
    if (totalEntries == 0) return ""

    val entryWord = if (totalEntries == 1) "entry" else "entries"
    val bookWord = if (groups.size == 1) "book" else "books"
    val sb = StringBuilder()
    sb.appendLine("Notes and highlights")
    sb.appendLine("$totalEntries $entryWord across ${groups.size} $bookWord")
    sb.appendLine("=".repeat(36))

    groups.forEach { group ->
        sb.appendLine()
        sb.appendLine(group.title)
        if (group.author.isNotBlank()) {
            sb.appendLine("by ${group.author}")
        }
        sb.appendLine("-".repeat(28))

        var lastChapter = Int.MIN_VALUE
        group.entries.forEach { entry ->
            if (entry.chapterIndex != lastChapter) {
                lastChapter = entry.chapterIndex
                sb.appendLine()
                sb.appendLine("[${formatNotebookChapterLabel(entry.chapterIndex, entry.chapterTitle)}]")
            }
            when (entry) {
                is NotebookEntry.HighlightEntry -> {
                    val quote = entry.entity.selectedText.trim()
                    sb.appendLine("“$quote”")
                    val note = entry.entity.note.trim()
                    if (note.isNotEmpty()) {
                        sb.appendLine("Note: $note")
                    }
                    sb.appendLine("(${notebookColorLabel(entry.entity.colorId)})")
                }
                is NotebookEntry.BookmarkEntry -> {
                    val excerpt = entry.entity.excerpt.trim()
                    if (excerpt.isNotEmpty()) {
                        sb.appendLine("Bookmark: “$excerpt”")
                    } else {
                        sb.appendLine("Bookmark")
                    }
                }
            }
            sb.appendLine()
        }
    }

    return sb.toString().trimEnd() + "\n"
}
