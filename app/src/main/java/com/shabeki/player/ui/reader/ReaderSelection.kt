package com.shabeki.player.ui.reader

import com.shabeki.player.data.db.BookHighlightEntity
import com.shabeki.player.data.model.DailyReadingStat
import java.time.LocalDate
import java.time.format.DateTimeFormatter

enum class HighlightColor(val id: String, val label: String) {
    YELLOW("YELLOW", "Amber Highlight"),
    SAGE("SAGE", "Sage Highlight"),
    ROSE("ROSE", "Terracotta Highlight"),
    SKY("SKY", "Slate Blue Highlight");

    companion object {
        fun fromId(raw: String): HighlightColor =
            entries.firstOrNull { it.id.equals(raw, ignoreCase = true) } ?: YELLOW
    }
}

data class ReaderSelection(
    val chapterIndex: Int,
    val startItem: Int,
    val startChar: Int,
    val endItem: Int,
    val endChar: Int,
    val selectedText: String
)

private val COMBINING_MARK_TYPES = setOf(
    Character.NON_SPACING_MARK.toByte(),
    Character.COMBINING_SPACING_MARK.toByte(),
    Character.ENCLOSING_MARK.toByte()
)

private fun isWordChar(ch: Char): Boolean {
    if (Character.isLetterOrDigit(ch)) return true
    if (ch in '\u0981'..'\u09E3' || ch in '\u09E6'..'\u09FF') return true
    return Character.getType(ch).toByte() in COMBINING_MARK_TYPES
}

private fun isInternalConnector(ch: Char): Boolean = ch == '\'' || ch == '’' || ch == '-'

/**
 * Selects the whole word containing [offset] inside [text], preserving Bengali vowel signs,
 * virama conjuncts, and English apostrophes/hyphens cleanly.
 */
fun wordBoundsAt(text: String, offset: Int): IntRange {
    if (text.isEmpty()) return 0 until 0
    var anchor = offset.coerceIn(0, text.lastIndex)
    if (!isWordChar(text[anchor])) {
        if (anchor > 0 && isWordChar(text[anchor - 1])) {
            anchor -= 1
        } else if (anchor + 1 < text.length && isWordChar(text[anchor + 1])) {
            anchor += 1
        } else {
            return anchor..(anchor)
        }
    }
    var start = anchor
    while (start > 0) {
        val prev = text[start - 1]
        if (isWordChar(prev)) {
            start--
        } else if (isInternalConnector(prev) && start >= 2 && isWordChar(text[start - 2])) {
            start--
        } else {
            break
        }
    }
    var end = anchor + 1
    while (end < text.length) {
        val next = text[end]
        if (isWordChar(next)) {
            end++
        } else if (isInternalConnector(next) && end + 1 < text.length && isWordChar(text[end + 1])) {
            end++
        } else {
            break
        }
    }
    return start until end
}

/** Extracts a clean single lookup word from a selected snippet (trimming surrounding quotes/punctuation). */
fun normalizeWordForLookup(selectedText: String): String {
    val firstToken = selectedText.trim()
        .split(Regex("\\s+"))
        .firstOrNull { it.any(::isWordChar) }
        .orEmpty()
    var start = 0
    var end = firstToken.length
    while (start < end && !isWordChar(firstToken[start])) start++
    while (end > start && !isWordChar(firstToken[end - 1])) end--
    return firstToken.substring(start, end)
}

/** Returns the character range inside [itemIndex] (0 = title, n = paragraph n - 1) covered by [highlight]. */
fun highlightRangeForItem(
    highlight: BookHighlightEntity,
    itemIndex: Int,
    itemLength: Int
): IntRange? {
    if (itemLength <= 0) return null
    val low = minOf(highlight.itemIndex, highlight.endItemIndex)
    val high = maxOf(highlight.itemIndex, highlight.endItemIndex)
    if (itemIndex !in low..high) return null
    return when {
        low == high -> {
            val s = highlight.startChar.coerceIn(0, itemLength)
            val e = highlight.endChar.coerceIn(s, itemLength)
            if (e > s) s until e else null
        }
        itemIndex == low -> {
            val s = highlight.startChar.coerceIn(0, itemLength)
            if (itemLength > s) s until itemLength else null
        }
        itemIndex == high -> {
            val e = highlight.endChar.coerceIn(0, itemLength)
            if (e > 0) 0 until e else null
        }
        else -> 0 until itemLength
    }
}

fun formatBookNotesText(
    bookTitle: String,
    author: String,
    highlights: List<BookHighlightEntity>
): String {
    val sb = StringBuilder()
    sb.appendLine(bookTitle.trim())
    if (author.isNotBlank()) sb.appendLine("by ${author.trim()}")
    sb.appendLine("Notes & Highlights (${highlights.size})")
    sb.appendLine("=".repeat(36))
    sb.appendLine()

    val sorted = highlights.sortedWith(compareBy({ it.chapterIndex }, { it.itemIndex }, { it.startChar }))
    var lastChapter = -1
    sorted.forEach { entry ->
        if (entry.chapterIndex != lastChapter) {
            lastChapter = entry.chapterIndex
            val label = entry.chapterTitle.ifBlank { "Chapter ${entry.chapterIndex + 1}" }
            sb.appendLine("[$label]")
            sb.appendLine()
        }
        val colorLabel = HighlightColor.fromId(entry.colorId).label
        sb.appendLine("> \"${entry.selectedText.trim()}\"")
        if (entry.note.isNotBlank()) {
            sb.appendLine("Note: ${entry.note.trim()}")
        }
        sb.appendLine("($colorLabel, Ch.${entry.chapterIndex + 1})")
        sb.appendLine()
    }
    return sb.toString().trimEnd() + "\n"
}

data class DailyReadingDay(
    val dateIso: String,
    val dayShort: String,
    val seconds: Long
) {
    val minutes: Int
        get() = ((seconds + 59L) / 60L).toInt().takeIf { seconds > 0L } ?: 0
}

data class DailyReadingSummary(
    val todayMinutes: Int,
    val sevenDayMinutes: Int,
    val totalMinutes: Int,
    val recentDays: List<DailyReadingDay>
)

private val DAY_SHORT_NAMES = arrayOf("", "Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun")

fun summarizeDailyReading(
    stats: List<DailyReadingStat>,
    today: LocalDate = LocalDate.now()
): DailyReadingSummary {
    val fmt = DateTimeFormatter.ISO_LOCAL_DATE
    val byDate = stats.associate { it.dateIso to it.readingSeconds.coerceAtLeast(0L) }
    val recentDays = (6L downTo 0L).map { offset ->
        val date = today.minusDays(offset)
        val iso = date.format(fmt)
        val sec = byDate[iso] ?: 0L
        val shortName = DAY_SHORT_NAMES.getOrElse(date.dayOfWeek.value) { iso.takeLast(2) }
        DailyReadingDay(dateIso = iso, dayShort = shortName, seconds = sec)
    }
    val todaySec = byDate[today.format(fmt)] ?: 0L
    val sevenDaySec = recentDays.sumOf { it.seconds }
    val totalSec = stats.sumOf { it.readingSeconds.coerceAtLeast(0L) }
    return DailyReadingSummary(
        todayMinutes = secondsToRoundedMinutes(todaySec),
        sevenDayMinutes = secondsToRoundedMinutes(sevenDaySec),
        totalMinutes = secondsToRoundedMinutes(totalSec),
        recentDays = recentDays
    )
}

private fun secondsToRoundedMinutes(seconds: Long): Int =
    if (seconds <= 0L) 0 else ((seconds + 30L) / 60L).toInt().coerceAtLeast(1)
