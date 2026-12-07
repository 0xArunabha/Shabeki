package com.shabeki.player.ui.components.lyrics

import com.shabeki.player.data.model.LyricLine
import com.shabeki.player.data.model.LyricWord

/**
 * Pure timing and sync-editing math for lyric stages and word/syllable sweep rendering.
 */
object LyricsTimingEngine {

    private const val DEFAULT_WORD_SPAN_MS = 350L
    private const val DEFAULT_LINE_SPAN_MS = 3500L

    fun findActiveLineIndex(lyrics: List<LyricLine>, positionMs: Long): Int {
        if (lyrics.isEmpty()) return 0
        val idx = lyrics.indexOfLast { it.timeMs in 0L..positionMs }
        return idx.coerceAtLeast(0)
    }

    fun resolveNextLineStartMs(lyrics: List<LyricLine>, index: Int): Long {
        val current = lyrics.getOrNull(index) ?: return -1L
        for (i in (index + 1) until lyrics.size) {
            val candidate = lyrics[i].timeMs
            if (candidate > current.timeMs) return candidate
        }
        return -1L
    }

    fun computeWordProgress(
        word: LyricWord,
        nextWordStartMs: Long,
        lineEndMs: Long,
        positionMs: Long
    ): Float {
        if (positionMs <= word.startMs) return 0f
        val effectiveEnd = when {
            word.endMs > word.startMs -> word.endMs
            nextWordStartMs > word.startMs -> nextWordStartMs
            lineEndMs > word.startMs -> lineEndMs
            else -> word.startMs + DEFAULT_WORD_SPAN_MS
        }
        val span = (effectiveEnd - word.startMs).coerceAtLeast(1L)
        return ((positionMs - word.startMs).toFloat() / span.toFloat()).coerceIn(0f, 1f)
    }

    /**
     * Returns continuous character offset within [line.text] reached by [positionMs], used to
     * place the word sweep head accurately across wrapped lines.
     */
    fun computeActiveCharOffset(
        line: LyricLine,
        nextLineStartMs: Long,
        positionMs: Long
    ): Float {
        if (line.text.isEmpty() || line.timeMs < 0L) return 0f
        if (positionMs < line.timeMs) return 0f

        val resolvedLineEnd = when {
            line.endTimeMs > line.timeMs -> line.endTimeMs
            nextLineStartMs > line.timeMs -> nextLineStartMs
            else -> line.timeMs + DEFAULT_LINE_SPAN_MS
        }

        if (line.words.isEmpty()) {
            val span = (resolvedLineEnd - line.timeMs).coerceAtLeast(1L)
            val frac = ((positionMs - line.timeMs).toFloat() / span.toFloat()).coerceIn(0f, 1f)
            return frac * line.text.length.toFloat()
        }

        var charCursor = 0
        val lastIdx = line.words.lastIndex
        for ((idx, word) in line.words.withIndex()) {
            val len = word.text.length
            if (positionMs <= word.startMs) {
                return charCursor.toFloat()
            }
            val nextStart = line.words.getOrNull(idx + 1)?.startMs ?: -1L
            val wordEnd = when {
                word.endMs > word.startMs -> word.endMs
                nextStart > word.startMs -> nextStart
                resolvedLineEnd > word.startMs -> resolvedLineEnd
                else -> word.startMs + DEFAULT_WORD_SPAN_MS
            }
            if (positionMs < wordEnd) {
                val frac = computeWordProgress(word, nextStart, resolvedLineEnd, positionMs)
                return (charCursor + len * frac).coerceIn(0f, line.text.length.toFloat())
            }
            charCursor += len
            if (idx == lastIdx) {
                return charCursor.toFloat().coerceIn(0f, line.text.length.toFloat())
            }
        }
        return line.text.length.toFloat()
    }

    /**
     * Variant of [computeActiveCharOffset] for Focus lyrics mode that keeps line-synced sweeps
     * paced naturally across vocals instead of stalling over multi-second instrumental breaks.
     */
    fun computeFocusCharOffset(
        line: LyricLine,
        nextLineStartMs: Long,
        positionMs: Long
    ): Float {
        if (line.words.isNotEmpty() || line.text.isEmpty() || line.timeMs < 0L) {
            return computeActiveCharOffset(line, nextLineStartMs, positionMs)
        }
        if (positionMs < line.timeMs) return 0f
        val resolvedLineEnd = when {
            line.endTimeMs > line.timeMs -> line.endTimeMs
            nextLineStartMs > line.timeMs -> nextLineStartMs
            else -> line.timeMs + DEFAULT_LINE_SPAN_MS
        }
        val rawSpan = (resolvedLineEnd - line.timeMs).coerceAtLeast(1L)
        val vocalSpan = if (line.endTimeMs <= line.timeMs && rawSpan > 5_000L) {
            minOf(rawSpan, maxOf(2_400L, line.text.length * 135L))
        } else {
            rawSpan
        }
        val frac = ((positionMs - line.timeMs).toFloat() / vocalSpan.toFloat()).coerceIn(0f, 1f)
        return frac * line.text.length.toFloat()
    }

    fun applyLineTimingShift(lines: List<LyricLine>, deltaMs: Long): List<LyricLine> =
        lines.map { line ->
            if (line.timeMs < 0L) {
                line
            } else {
                val shiftedStart = (line.timeMs + deltaMs).coerceAtLeast(0L)
                val shiftedEnd = if (line.endTimeMs >= 0L) {
                    (line.endTimeMs + deltaMs).coerceAtLeast(shiftedStart)
                } else {
                    -1L
                }
                val shiftedWords = if (line.words.isEmpty()) {
                    emptyList()
                } else {
                    line.words.map { w ->
                        val ws = (w.startMs + deltaMs).coerceAtLeast(0L)
                        val we = (w.endMs + deltaMs).coerceAtLeast(ws)
                        w.copy(startMs = ws, endMs = we)
                    }
                }
                line.copy(
                    timeMs = shiftedStart,
                    endTimeMs = shiftedEnd,
                    words = shiftedWords
                )
            }
        }

    fun stampLineTimestamp(
        lines: List<LyricLine>,
        index: Int,
        timestampMs: Long
    ): List<LyricLine> {
        val target = lines.getOrNull(index) ?: return lines
        val clamped = timestampMs.coerceAtLeast(0L)
        val updated = if (target.timeMs >= 0L && target.words.isNotEmpty()) {
            val delta = clamped - target.timeMs
            val shiftedEnd = if (target.endTimeMs >= 0L) {
                (target.endTimeMs + delta).coerceAtLeast(clamped)
            } else {
                -1L
            }
            target.copy(
                timeMs = clamped,
                endTimeMs = shiftedEnd,
                words = target.words.map { w ->
                    val ws = (w.startMs + delta).coerceAtLeast(0L)
                    w.copy(startMs = ws, endMs = (w.endMs + delta).coerceAtLeast(ws))
                }
            )
        } else {
            target.copy(timeMs = clamped, endTimeMs = -1L)
        }

        val mutable = lines.toMutableList()
        mutable[index] = updated
        if (index > 0) {
            val prev = mutable[index - 1]
            if (prev.timeMs in 0L until clamped && (prev.endTimeMs < 0L || prev.endTimeMs > clamped)) {
                mutable[index - 1] = prev.copy(endTimeMs = clamped)
            }
        }
        return mutable
    }
}
