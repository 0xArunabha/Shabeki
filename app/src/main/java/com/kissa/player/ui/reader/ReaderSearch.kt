package com.kissa.player.ui.reader

import com.kissa.player.data.model.BlockKind
import com.kissa.player.data.model.BookChapter

data class SearchHit(
    val chapter: Int,
    val paragraph: Int,
    val charOffset: Int,
    val snippet: String
)

private const val SNIPPET_PADDING = 40
private const val WORDS_PER_MINUTE = 220
private val WHITESPACE = Regex("\\s+")

fun searchBook(chapters: List<BookChapter>, query: String, limit: Int = 100): List<SearchHit> {
    val needle = query.trim()
    if (needle.length < 2) return emptyList()
    val hits = mutableListOf<SearchHit>()
    chapters.forEachIndexed { chapterIndex, chapter ->
        chapter.bodyParagraphs.forEachIndexed paragraphs@{ paragraphIndex, text ->
            if (chapter.kinds[paragraphIndex] == BlockKind.TITLE_ECHO) return@paragraphs
            var from = 0
            while (hits.size < limit) {
                val at = text.indexOf(needle, from, ignoreCase = true)
                if (at < 0) break
                val start = (at - SNIPPET_PADDING).coerceAtLeast(0)
                val end = (at + needle.length + SNIPPET_PADDING).coerceAtMost(text.length)
                val snippet = buildString {
                    if (start > 0) append('…')
                    append(text.substring(start, end).replace('\n', ' ').trim())
                    if (end < text.length) append('…')
                }
                hits += SearchHit(chapterIndex, paragraphIndex, at, snippet)
                from = at + needle.length
            }
        }
        if (hits.size >= limit) return hits
    }
    return hits
}

/** Minutes of reading left in [chapter] from paragraph [fromParagraph] and character [fromChar]. */
fun minutesLeft(chapter: BookChapter, fromParagraph: Int, fromChar: Int = 0): Int {
    var words = 0
    for (index in fromParagraph.coerceAtLeast(0) until chapter.bodyParagraphs.size) {
        var text = chapter.bodyParagraphs[index]
        if (index == fromParagraph) text = text.drop(fromChar.coerceAtLeast(0))
        words += text.split(WHITESPACE).count { it.isNotEmpty() }
    }
    return if (words == 0) 0 else (words + WORDS_PER_MINUTE - 1) / WORDS_PER_MINUTE
}
