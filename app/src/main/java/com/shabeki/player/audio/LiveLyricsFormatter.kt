package com.shabeki.player.audio

import com.shabeki.player.data.model.LyricsResult
import com.shabeki.player.ui.components.lyrics.LyricsTimingEngine

data class LiveLyricsSnapshot(
    val currentLine: String,
    val nextLine: String,
    val chipText: String,
    val secondaryText: String,
    val hasActiveVocal: Boolean
)

/**
 * Pure formatting logic for system lyrics surfaces (Android 16 status-bar pill & floating bubble).
 */
object LiveLyricsFormatter {

    private const val INTRO_LEAD_MS = 250L
    private const val INTERLUDE_GAP_MS = 6_000L
    private const val INTERLUDE_START_GRACE_MS = 800L
    private const val LINE_DEFAULT_SPAN_MS = 4_000L

    fun formatLineText(raw: String): String =
        raw.replace('\n', ' ')
            .replace('\r', ' ')
            .replace(Regex("""\s+"""), " ")
            .trim()

    fun formatShortChip(lineText: String, maxChars: Int = 12): String {
        val clean = formatLineText(lineText)
        if (clean.length <= maxChars) return clean
        val slice = clean.take((maxChars - 1).coerceAtLeast(1)).trimEnd()
        return "$slice…"
    }

    fun resolveSnapshot(
        result: LyricsResult?,
        positionMs: Long,
        trackTitle: String,
        trackArtist: String
    ): LiveLyricsSnapshot? {
        if (result == null || !result.isSynced || result.lines.isEmpty()) return null
        val timedLines = result.lines.filter { it.timeMs >= 0L && it.text.isNotBlank() }
        if (timedLines.isEmpty()) return null

        val effectivePos = positionMs + result.offsetMs
        val subtitle = listOf(trackTitle, trackArtist)
            .filter { it.isNotBlank() }
            .joinToString(" · ")
            .ifBlank { "Shabeki" }

        val firstLine = timedLines.first()
        if (effectivePos + INTRO_LEAD_MS < firstLine.timeMs) {
            val next = formatLineText(firstLine.text)
            return LiveLyricsSnapshot(
                currentLine = "• • •",
                nextLine = next,
                chipText = "",
                secondaryText = subtitle,
                hasActiveVocal = false
            )
        }

        val idx = timedLines.indexOfLast { it.timeMs <= effectivePos }.coerceAtLeast(0)
        val active = timedLines[idx]
        val nextLineObj = timedLines.drop(idx + 1).firstOrNull { !it.isBackground && formatLineText(it.text).isNotBlank() }
            ?: timedLines.getOrNull(idx + 1)
        val nextStart = nextLineObj?.timeMs ?: -1L
        val lineEnd = if (active.endTimeMs > active.timeMs) {
            active.endTimeMs
        } else {
            active.timeMs + LINE_DEFAULT_SPAN_MS
        }

        val inInterlude = nextStart > lineEnd &&
            (nextStart - lineEnd) >= INTERLUDE_GAP_MS &&
            effectivePos > lineEnd + INTERLUDE_START_GRACE_MS &&
            effectivePos + INTRO_LEAD_MS < nextStart

        if (inInterlude) {
            val upcoming = formatLineText(nextLineObj?.text.orEmpty())
            return LiveLyricsSnapshot(
                currentLine = "• • •",
                nextLine = upcoming,
                chipText = "• • •",
                secondaryText = subtitle,
                hasActiveVocal = false
            )
        }

        val current = formatLineText(active.text)
        val upcoming = formatLineText(nextLineObj?.text.orEmpty())
        return LiveLyricsSnapshot(
            currentLine = current,
            nextLine = upcoming,
            chipText = formatShortChip(current),
            secondaryText = subtitle,
            hasActiveVocal = current.isNotEmpty()
        )
    }
}
