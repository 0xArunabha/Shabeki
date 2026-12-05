package com.shabeki.player.ui.reader

import com.shabeki.player.data.model.BlockKind
import com.shabeki.player.data.model.BookChapter

/**
 * One spoken sentence inside a [BookChapter]. Uses the same item coordinates as [ReadingPosition]:
 * itemIndex 0 is chapter title (offset 1..title.length+1 inside ReaderBlock 0);
 * itemIndex n is bodyParagraphs[n - 1] (0-based offsets matching TextLayoutResult).
 */
data class SpeechSentence(
    val chapterIndex: Int,
    val itemIndex: Int,
    val startChar: Int,
    val endChar: Int,
    val text: String
)

private val ABBREVIATIONS = setOf(
    "mr", "mrs", "ms", "dr", "prof", "sr", "jr", "st", "vs", "etc", "fig", "vol", "no", "pp"
)

private val CLOSING_QUOTES = setOf('"', '”', '’', '\'', ')', ']', '»')

fun splitChapterIntoSpeechSentences(chapter: BookChapter): List<SpeechSentence> {
    val out = mutableListOf<SpeechSentence>()
    if (chapter.title.isNotBlank()) {
        // In ReaderBlock(0), buildReaderBlocks prefixes 1 '\n' before chapter.title.
        out += SpeechSentence(
            chapterIndex = chapter.index,
            itemIndex = 0,
            startChar = 1,
            endChar = 1 + chapter.title.length,
            text = chapter.title.trim()
        )
    }

    chapter.bodyParagraphs.forEachIndexed { pIndex, raw ->
        val kind = chapter.kinds[pIndex] ?: BlockKind.BODY
        if (kind == BlockKind.TITLE_ECHO || kind == BlockKind.SEPARATOR) return@forEachIndexed
        if (kind == BlockKind.IMAGE && raw.isBlank()) return@forEachIndexed

        val itemIdx = pIndex + 1
        splitTextIntoSentenceRanges(raw).forEach { range ->
            val spoken = raw.substring(range.first, range.last + 1).trim()
            if (spoken.any { !it.isWhitespace() && it != '—' }) {
                out += SpeechSentence(
                    chapterIndex = chapter.index,
                    itemIndex = itemIdx,
                    startChar = range.first,
                    endChar = range.last + 1,
                    text = spoken
                )
            }
        }
    }
    return out
}

internal fun splitTextIntoSentenceRanges(text: String): List<IntRange> {
    if (text.isBlank()) return emptyList()
    val ranges = mutableListOf<IntRange>()
    var segStart = 0
    while (segStart < text.length && text[segStart].isWhitespace()) segStart++

    var i = segStart
    while (i < text.length) {
        val ch = text[i]
        val isSentenceBreak = when (ch) {
            '!', '?', '।', '॥', '\n' -> true
            '.' -> !isDecimalOrAbbreviation(text, i)
            else -> false
        }
        if (isSentenceBreak) {
            var end = i
            // Absorb repeated punctuation like "..." or "?!" plus trailing closing quotes.
            while (end + 1 < text.length && (text[end + 1] == ch || text[end + 1] in CLOSING_QUOTES)) {
                end++
            }
            val candidate = text.substring(segStart, end + 1)
            if (candidate.isNotBlank()) {
                ranges += segStart..end
            }
            var next = end + 1
            while (next < text.length && text[next].isWhitespace()) next++
            segStart = next
            i = next
            continue
        }
        i++
    }
    if (segStart < text.length) {
        var trimEnd = text.lastIndex
        while (trimEnd > segStart && text[trimEnd].isWhitespace()) trimEnd--
        if (trimEnd >= segStart && text.substring(segStart, trimEnd + 1).isNotBlank()) {
            ranges += segStart..trimEnd
        }
    }
    return ranges
}

private fun isDecimalOrAbbreviation(text: String, dotIndex: Int): Boolean {
    if (dotIndex > 0 && dotIndex + 1 < text.length &&
        text[dotIndex - 1].isDigit() && text[dotIndex + 1].isDigit()
    ) {
        return true
    }
    var wordStart = dotIndex - 1
    while (wordStart >= 0 && text[wordStart].isLetter()) wordStart--
    val prevWord = text.substring(wordStart + 1, dotIndex).lowercase()
    if (prevWord in ABBREVIATIONS) return true
    // Single-letter initials like "J. K. Rowling"
    if (prevWord.length == 1 && dotIndex + 2 < text.length && text[dotIndex + 1] == ' ' && text[dotIndex + 2].isUpperCase()) {
        return true
    }
    return false
}

/** Finds the first sentence on or after ([itemIndex], [charOffset]) within [sentences]. */
fun findSentenceIndexForPosition(
    sentences: List<SpeechSentence>,
    chapterIndex: Int,
    itemIndex: Int,
    charOffset: Int
): Int {
    if (sentences.isEmpty()) return 0
    val found = sentences.indexOfFirst { s ->
        s.chapterIndex > chapterIndex ||
            (s.chapterIndex == chapterIndex && (s.itemIndex > itemIndex || (s.itemIndex == itemIndex && s.endChar > charOffset)))
    }
    return if (found >= 0) found else 0
}
