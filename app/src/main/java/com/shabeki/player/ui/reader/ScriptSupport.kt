package com.shabeki.player.ui.reader

import com.shabeki.player.data.model.BookChapter
import com.shabeki.player.data.model.ReaderPrefs

private const val BENGALI_RANGE_START = '\u0980'
private const val BENGALI_RANGE_END = '\u09FF'
private const val BENGALI_EXTRA_SPACING = 0.30f

data class ReaderTextMetrics(
    val spacingMultiplier: Float,
    val enableHyphens: Boolean,
    val isBengali: Boolean
)

fun containsBengaliScript(text: String): Boolean {
    for (ch in text) {
        if (ch in BENGALI_RANGE_START..BENGALI_RANGE_END) return true
    }
    return false
}

fun isBengaliChapter(chapter: BookChapter): Boolean {
    if (containsBengaliScript(chapter.title)) return true
    var hits = 0
    for (paragraph in chapter.bodyParagraphs.take(12)) {
        for (ch in paragraph) {
            if (ch in BENGALI_RANGE_START..BENGALI_RANGE_END) {
                hits++
                if (hits >= 6) return true
            }
        }
    }
    return false
}

fun isBengaliBook(title: String, language: String, chapters: List<BookChapter>): Boolean {
    if (language.contains("bengali", ignoreCase = true) ||
        language.contains("bangla", ignoreCase = true) ||
        language.equals("bn", ignoreCase = true)
    ) {
        return true
    }
    if (containsBengaliScript(title)) return true
    return chapters.take(3).any(::isBengaliChapter)
}

fun computeReaderTextMetrics(prefs: ReaderPrefs, isBengali: Boolean): ReaderTextMetrics =
    if (isBengali) {
        ReaderTextMetrics(
            spacingMultiplier = prefs.spacing.multiplier + BENGALI_EXTRA_SPACING,
            enableHyphens = false,
            isBengali = true
        )
    } else {
        ReaderTextMetrics(
            spacingMultiplier = prefs.spacing.multiplier,
            enableHyphens = true,
            isBengali = false
        )
    }
