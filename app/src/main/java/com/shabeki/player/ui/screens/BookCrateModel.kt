package com.shabeki.player.ui.screens

import androidx.compose.runtime.Immutable
import com.shabeki.player.data.model.BookItem
import com.shabeki.player.data.model.BookProgress
import com.shabeki.player.data.source.ArchiveBooksProvider.Companion.OpenSourceBookGenre

internal enum class BookCardKind {
    RESUME,
    PERSONAL,
    NOVEL,
    POETRY,
    SHORT_STORIES,
    PHILOSOPHY,
    AUDIOBOOK,
    CLASSIC,
    MODERN
}

@Immutable
internal data class BookCrateCard(
    val id: String,
    val book: BookItem,
    val kind: BookCardKind,
    val kicker: String
)

/**
 * Selects up to [MAX_CARDS] books for the immersive Reading Desk swap stack. The active resume book
 * stays pinned first when present, taste tabs pull matching genres to the front, and neighbouring
 * cards never share the same [BookCardKind] when diverse candidates remain.
 */
internal object BookCrateBuilder {
    const val MAX_CARDS = 8

    private class Candidate(
        val book: BookItem,
        val kind: BookCardKind,
        val kicker: String
    )

    fun build(
        activeChipId: String,
        resumeBook: BookItem?,
        savedById: Map<String, BookItem>,
        progressMap: Map<String, BookProgress>,
        genreShelves: List<Pair<OpenSourceBookGenre, List<BookItem>>>,
        audiobooks: List<BookItem>,
        personalBooks: List<BookItem>,
        featuredEbooks: List<BookItem>,
        modernBooks: List<BookItem>,
        limit: Int = MAX_CARDS
    ): List<BookCrateCard> {
        if (limit <= 0) return emptyList()

        val result = ArrayList<BookCrateCard>(limit)
        val seenIds = HashSet<String>(limit * 2)

        fun hydrate(b: BookItem): BookItem = savedById[b.id] ?: b

        if (resumeBook != null) {
            val h = hydrate(resumeBook)
            val isStarted = progressMap[h.id]?.let { !it.isFinished && it.progressFraction > 0.001f } == true
            seenIds += h.id
            result += BookCrateCard(
                id = h.id,
                book = h,
                kind = BookCardKind.RESUME,
                kicker = if (isStarted) "Continue reading" else "On your desk"
            )
        }

        val pool = ArrayList<Candidate>()
        // Interleave first picks from each genre shelf according to the taste-ordered genreShelves.
        val byGenre = genreShelves.map { (g, items) ->
            val kind = kindForGenre(g)
            val label = kickerForGenre(g)
            items.map { Candidate(hydrate(it), kind, label) }
        }

        val maxGenreRound = byGenre.maxOfOrNull { it.size } ?: 0
        for (round in 0 until maxGenreRound) {
            byGenre.forEach { list ->
                list.getOrNull(round)?.let { pool += it }
            }
            if (round == 0) {
                // Bring audiobooks, classics, personal reads, and modern picks right into the top mix.
                audiobooks.firstOrNull()?.let { pool += Candidate(hydrate(it), BookCardKind.AUDIOBOOK, "Audiobook") }
                personalBooks.firstOrNull()?.let { pool += Candidate(hydrate(it), BookCardKind.PERSONAL, "Most read") }
                modernBooks.firstOrNull()?.let { pool += Candidate(hydrate(it), BookCardKind.MODERN, "Modern pick") }
                featuredEbooks.firstOrNull()?.let { pool += Candidate(hydrate(it), BookCardKind.CLASSIC, "Free classic") }
            }
        }

        // Remaining audiobooks, personal books, modern books, and free classics for depth.
        audiobooks.drop(1).take(4).forEach { pool += Candidate(hydrate(it), BookCardKind.AUDIOBOOK, "Audiobook") }
        personalBooks.drop(1).take(3).forEach { pool += Candidate(hydrate(it), BookCardKind.PERSONAL, "Most read") }
        modernBooks.drop(1).take(3).forEach { pool += Candidate(hydrate(it), BookCardKind.MODERN, "Modern pick") }
        featuredEbooks.drop(1).take(3).forEach { pool += Candidate(hydrate(it), BookCardKind.CLASSIC, "Free classic") }

        val remaining = pool.filter { it.book.id !in seenIds }.distinctBy { it.book.id }.toMutableList()

        // If a specific genre tab is active, promote its first match directly behind resume (or first overall).
        val preferredKind = when (activeChipId) {
            "b_poetry" -> BookCardKind.POETRY
            "b_philosophy" -> BookCardKind.PHILOSOPHY
            "b_mystery" -> BookCardKind.SHORT_STORIES
            else -> null
        }
        if (preferredKind != null) {
            val idx = remaining.indexOfFirst { it.kind == preferredKind }
            if (idx > 0) {
                val chosen = remaining.removeAt(idx)
                remaining.add(0, chosen)
            }
        }

        while (result.size < limit && remaining.isNotEmpty()) {
            val prevKind = result.lastOrNull()?.kind
            val pickIdx = remaining.indexOfFirst { it.kind != prevKind }.let { if (it < 0) 0 else it }
            val picked = remaining.removeAt(pickIdx)
            if (seenIds.add(picked.book.id)) {
                result += BookCrateCard(
                    id = picked.book.id,
                    book = picked.book,
                    kind = picked.kind,
                    kicker = picked.kicker
                )
            }
        }

        return result
    }

    private fun kindForGenre(genre: OpenSourceBookGenre): BookCardKind = when (genre) {
        OpenSourceBookGenre.NOVELS -> BookCardKind.NOVEL
        OpenSourceBookGenre.POETRY -> BookCardKind.POETRY
        OpenSourceBookGenre.SHORT_STORIES -> BookCardKind.SHORT_STORIES
        OpenSourceBookGenre.PHILOSOPHY_ESSAYS -> BookCardKind.PHILOSOPHY
    }

    private fun kickerForGenre(genre: OpenSourceBookGenre): String = when (genre) {
        OpenSourceBookGenre.NOVELS -> "Novel"
        OpenSourceBookGenre.POETRY -> "Poetry"
        OpenSourceBookGenre.SHORT_STORIES -> "Short stories"
        OpenSourceBookGenre.PHILOSOPHY_ESSAYS -> "Philosophy"
    }
}
