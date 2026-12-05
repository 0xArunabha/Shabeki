package com.shabeki.player.ui.reader

import com.shabeki.player.data.model.BlockKind
import com.shabeki.player.data.model.BookChapter

data class SearchHit(
    val chapter: Int,
    val paragraph: Int,
    val charOffset: Int,
    val snippet: String
)

private const val SNIPPET_PADDING = 40
const val DEFAULT_WORDS_PER_MINUTE = 220
private val WHITESPACE = Regex("\\s+")

fun searchBook(chapters: List<BookChapter>, query: String, limit: Int = 100): List<SearchHit> {
    val needle = query.trim()
    if (needle.length < 2) return emptyList()
    val hits = mutableListOf<SearchHit>()
    chapters.forEachIndexed { chapterIndex, chapter ->
        chapter.bodyParagraphs.forEachIndexed paragraphs@{ paragraphIndex, text ->
            val kind = chapter.kinds[paragraphIndex]
            if (kind == BlockKind.TITLE_ECHO || kind == BlockKind.IMAGE) return@paragraphs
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

fun countWordsInChapter(chapter: BookChapter): Int =
    chapter.bodyParagraphs.indices.sumOf { idx ->
        val kind = chapter.kinds[idx]
        if (kind == BlockKind.IMAGE || kind == BlockKind.TITLE_ECHO) 0
        else chapter.bodyParagraphs[idx].split(WHITESPACE).count { it.isNotEmpty() }
    }

/** Minutes of reading left in [chapter] from paragraph [fromParagraph] and character [fromChar]. */
fun minutesLeft(
    chapter: BookChapter,
    fromParagraph: Int,
    fromChar: Int = 0,
    wordsPerMinute: Int = DEFAULT_WORDS_PER_MINUTE
): Int {
    val wpm = wordsPerMinute.coerceIn(60, 800)
    var words = 0
    for (index in fromParagraph.coerceAtLeast(0) until chapter.bodyParagraphs.size) {
        if (chapter.kinds[index] == BlockKind.IMAGE) continue
        var text = chapter.bodyParagraphs[index]
        if (index == fromParagraph) text = text.drop(fromChar.coerceAtLeast(0))
        words += text.split(WHITESPACE).count { it.isNotEmpty() }
    }
    return if (words == 0) 0 else (words + wpm - 1) / wpm
}

/** Remaining reading minutes across the entire book given total words, fraction [0..1], and WPM. */
fun minutesLeftInBook(totalWords: Int, progressFraction: Float, wordsPerMinute: Int): Int {
    if (totalWords <= 0 || progressFraction >= 0.99f) return 0
    val wpm = wordsPerMinute.coerceIn(60, 800)
    val remaining = (totalWords * (1f - progressFraction.coerceIn(0f, 1f))).toInt()
    return if (remaining <= 0) 0 else (remaining + wpm - 1) / wpm
}

fun countWordsInText(text: String): Int =
    text.split(WHITESPACE).count { it.isNotEmpty() }

/**
 * Computes a single measured page reading speed sample in WPM, filtering out
 * instant skimming (< 4s) or idle desk timeouts (> 4 min) and tiny pages.
 */
fun computeMeasuredSampleWpm(wordsSeen: Int, elapsedMs: Long): Int? {
    if (wordsSeen < 15 || elapsedMs < 4_000L || elapsedMs > 240_000L) return null
    val raw = (wordsSeen * 60_000.0 / elapsedMs.toDouble()).toInt()
    return raw.takeIf { it in 75..650 }
}
