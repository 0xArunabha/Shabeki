package com.kissa.player.data.source

import com.kissa.player.data.model.BookEdition
import com.kissa.player.data.model.BookItem
import com.kissa.player.data.model.BookLanguageFilter
import com.kissa.player.data.model.BookMediaType
import com.kissa.player.data.model.DostoyCatalogFilter
import java.text.Normalizer
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Pure domain utilities for:
 * - Cross-source book deduplication with format & source preference (EPUB -> readable text -> audio -> preview)
 * - Language & type filtering across merged editions
 * - Reading time estimation and audiobook smart rewind calculation
 */
object BookMergeEngine {

    private val LANGUAGE_CODE_MAP = mapOf(
        "en" to "English",
        "eng" to "English",
        "english" to "English",
        "bn" to "Bengali",
        "ben" to "Bengali",
        "bengali" to "Bengali",
        "bangla" to "Bengali",
        "বাংলা" to "Bengali",
        "hi" to "Hindi",
        "hin" to "Hindi",
        "hindi" to "Hindi",
        "हिन्दी" to "Hindi",
        "ru" to "Russian",
        "rus" to "Russian",
        "russian" to "Russian",
        "русский" to "Russian",
        "fr" to "French",
        "fra" to "French",
        "fre" to "French",
        "french" to "French",
        "français" to "French",
        "es" to "Spanish",
        "spa" to "Spanish",
        "spanish" to "Spanish",
        "español" to "Spanish",
        "de" to "German",
        "deu" to "German",
        "ger" to "German",
        "german" to "German",
        "deutsch" to "German",
        "ja" to "Japanese",
        "jpn" to "Japanese",
        "japanese" to "Japanese",
        "sa" to "Sanskrit",
        "san" to "Sanskrit",
        "sanskrit" to "Sanskrit"
    )

    fun normalizeLanguage(raw: String?): String {
        val clean = raw?.trim().orEmpty()
        if (clean.isEmpty()) return "English"
        val primaryToken = clean.lowercase(Locale.ROOT)
            .substringBefore('-')
            .substringBefore('_')
            .trim()
        return LANGUAGE_CODE_MAP[primaryToken]
            ?: LANGUAGE_CODE_MAP[clean.lowercase(Locale.ROOT)]
            ?: clean.replaceFirstChar { if (it.isLowerCase()) it.titlecase(Locale.ROOT) else it.toString() }
    }

    fun matchesLanguageFilter(book: BookItem, filter: BookLanguageFilter): Boolean {
        if (filter == BookLanguageFilter.ALL) return true
        val candidates = buildList {
            add(book.language)
            book.editions.forEach { add(it.language) }
        }
        return candidates.any { raw ->
            val lower = raw.trim().lowercase(Locale.ROOT)
            val base = lower.substringBefore('-').substringBefore('_').trim()
            lower in filter.isoCodes ||
                base in filter.isoCodes ||
                normalizeLanguage(raw).equals(filter.label, ignoreCase = true)
        }
    }

    fun matchesTypeFilter(book: BookItem, filter: DostoyCatalogFilter): Boolean = when (filter) {
        DostoyCatalogFilter.ALL -> true
        DostoyCatalogFilter.AUDIOBOOK ->
            book.mediaType == BookMediaType.AUDIOBOOK || book.editions.any { it.mediaType == BookMediaType.AUDIOBOOK }
        DostoyCatalogFilter.EBOOK ->
            (book.mediaType == BookMediaType.EBOOK && book.hasInAppContent) ||
                book.editions.any { it.mediaType == BookMediaType.EBOOK && (!it.downloadUrl.isNullOrBlank() || it.archiveId != null) }
        DostoyCatalogFilter.MODERN ->
            book.sourceId == "openlibrary" ||
                book.id.startsWith("ol_") ||
                book.editions.any { it.sourceId == "openlibrary" }
    }

    /**
     * Produces a canonical merge key so identical works across Open Library, Gutendex,
     * Internet Archive, OPDS, and LibriVox combine into one card.
     */
    fun normalizeMergeKey(title: String, author: String): String {
        val cleanTitle = stripTitleNoise(title)
        val cleanAuthor = normalizeAuthor(author)
        return "$cleanTitle|$cleanAuthor"
    }

    fun formatPriorityRank(
        format: String,
        hasInAppContent: Boolean,
        mediaType: BookMediaType,
        preferAudio: Boolean = false
    ): Int {
        val fmt = format.trim().uppercase(Locale.ROOT)
        if (preferAudio && mediaType == BookMediaType.AUDIOBOOK) {
            return when {
                !hasInAppContent -> 10
                fmt == "M4B" || fmt == "FLAC" -> 120
                fmt == "MP3" || fmt == "OGG" -> 110
                else -> 100
            }
        }
        if (mediaType == BookMediaType.AUDIOBOOK) {
            return if (hasInAppContent) 35 else 5
        }
        if (!hasInAppContent || fmt == "PREVIEW") return 10
        return when {
            fmt == "EPUB" -> 100
            fmt == "TXT" || fmt == "TEXT" || fmt == "DJVUTXT" -> 80
            fmt == "HTML" -> 60
            else -> 50
        }
    }

    private fun sourcePriorityRank(sourceId: String): Int = when (sourceId.lowercase(Locale.ROOT)) {
        "local" -> 6
        "opds" -> 5
        "gutendex" -> 4
        "archive" -> 3
        "librivox" -> 2
        "openlibrary" -> 1
        else -> 1
    }

    fun bookToEditions(book: BookItem): List<BookEdition> {
        val baseSourceId = book.sourceId.ifBlank { inferSourceId(book.id) }
        val baseSourceName = book.sourceName.ifBlank { inferSourceName(baseSourceId) }
        val primary = BookEdition(
            id = book.id,
            sourceId = baseSourceId,
            sourceName = baseSourceName,
            mediaType = book.mediaType,
            format = book.sourceFormat.ifBlank { if (book.mediaType == BookMediaType.AUDIOBOOK) "MP3" else "PREVIEW" },
            downloadUrl = book.downloadUrl,
            externalUrl = book.externalUrl,
            language = normalizeLanguage(book.language),
            fileSizeBytes = book.fileSizeBytes,
            archiveId = book.archiveId,
            availabilityNote = book.availabilityNote
        )
        return (listOf(primary) + book.editions)
            .distinctBy { "${it.sourceId}|${it.mediaType}|${it.format}|${it.downloadUrl ?: it.archiveId ?: it.id}" }
    }

    fun selectEdition(book: BookItem, edition: BookEdition): BookItem {
        return book.copy(
            mediaType = edition.mediaType,
            sourceFormat = edition.format,
            downloadUrl = edition.downloadUrl,
            externalUrl = edition.externalUrl ?: book.externalUrl,
            archiveId = edition.archiveId,
            language = edition.language.ifBlank { book.language },
            fileSizeBytes = if (edition.fileSizeBytes > 0L) edition.fileSizeBytes else book.fileSizeBytes,
            availabilityNote = edition.availabilityNote,
            sourceId = edition.sourceId,
            sourceName = edition.sourceName
        )
    }

    /**
     * Merges duplicates by normalized (title, author), collects all available formats & sources
     * into [BookItem.editions], and elevates the highest-priority edition (EPUB -> readable text
     * -> preview; or audiobook when [filter] is AUDIOBOOK).
     */
    fun mergeAndFilter(
        items: List<BookItem>,
        filter: DostoyCatalogFilter = DostoyCatalogFilter.ALL,
        languageFilter: BookLanguageFilter = BookLanguageFilter.ALL
    ): List<BookItem> {
        if (items.isEmpty()) return emptyList()
        val preferAudio = filter == DostoyCatalogFilter.AUDIOBOOK
        val grouped = LinkedHashMap<String, MutableList<BookItem>>()

        items.forEach { raw ->
            val key = normalizeMergeKey(raw.title, raw.author)
            grouped.getOrPut(key) { mutableListOf() }.add(raw)
        }

        val merged = grouped.values.map { group ->
            val sortedCandidates = group.sortedWith(
                compareByDescending<BookItem> { candidate ->
                    formatPriorityRank(
                        format = candidate.sourceFormat,
                        hasInAppContent = candidate.hasInAppContent,
                        mediaType = candidate.mediaType,
                        preferAudio = preferAudio
                    )
                }.thenByDescending { sourcePriorityRank(it.sourceId.ifBlank { inferSourceId(it.id) }) }
                    .thenByDescending { it.description.length }
            )

            val winner = sortedCandidates.first()
            val allEditions = sortedCandidates.flatMap(::bookToEditions)
                .distinctBy { "${it.sourceId}|${it.mediaType}|${it.format}|${it.downloadUrl ?: it.archiveId ?: it.id}" }
                .sortedWith(
                    compareByDescending<BookEdition> { ed ->
                        formatPriorityRank(
                            format = ed.format,
                            hasInAppContent = !ed.downloadUrl.isNullOrBlank() || ed.archiveId != null,
                            mediaType = ed.mediaType,
                            preferAudio = preferAudio
                        )
                    }.thenByDescending { sourcePriorityRank(it.sourceId) }
                )

            val bestDesc = sortedCandidates
                .map { it.description.trim() }
                .filter { it.isNotBlank() }
                .maxByOrNull { it.length }
                .orEmpty()
            val bestCover = sortedCandidates.firstNotNullOfOrNull { it.coverUri?.takeIf(String::isNotBlank) }
            val bestYear = sortedCandidates.firstOrNull {
                it.yearLabel.isNotBlank() && it.yearLabel != "ARCHIVE" && it.yearLabel != "MODERN"
            }?.yearLabel ?: winner.yearLabel
            val bestWords = sortedCandidates.maxOfOrNull { it.wordCountEstimate } ?: 0
            val bestDuration = sortedCandidates.maxOfOrNull { it.totalDurationMs } ?: 0L
            val bestNarrator = sortedCandidates.firstOrNull { it.narrator.isNotBlank() }?.narrator.orEmpty()
            val bestChapters = sortedCandidates.firstOrNull { it.chapters.isNotEmpty() }?.chapters ?: winner.chapters
            val bestExternal = sortedCandidates.firstNotNullOfOrNull { it.externalUrl?.takeIf(String::isNotBlank) }

            winner.copy(
                description = bestDesc,
                coverUri = bestCover,
                yearLabel = bestYear,
                language = normalizeLanguage(winner.language),
                wordCountEstimate = bestWords,
                totalDurationMs = if (winner.totalDurationMs > 0L) winner.totalDurationMs else bestDuration,
                narrator = if (winner.narrator.isNotBlank()) winner.narrator else bestNarrator,
                chapters = if (winner.chapters.isNotEmpty()) winner.chapters else bestChapters,
                externalUrl = winner.externalUrl ?: bestExternal,
                sourceId = winner.sourceId.ifBlank { inferSourceId(winner.id) },
                sourceName = winner.sourceName.ifBlank { inferSourceName(inferSourceId(winner.id)) },
                editions = allEditions
            )
        }

        return merged
            .filter { matchesTypeFilter(it, filter) && matchesLanguageFilter(it, languageFilter) }
    }

    fun estimateReadingMinutes(book: BookItem, measuredWpm: Int = 220): Int {
        if (book.mediaType == BookMediaType.AUDIOBOOK) {
            return if (book.totalDurationMs > 0L) (book.totalDurationMs / 60_000L).toInt().coerceAtLeast(1) else 0
        }
        val words = when {
            book.wordCountEstimate > 0 -> book.wordCountEstimate
            book.fileSizeBytes > 0L -> {
                if (book.sourceFormat.equals("EPUB", ignoreCase = true)) {
                    (book.fileSizeBytes / 10L).toInt().coerceIn(5_000, 350_000)
                } else {
                    (book.fileSizeBytes / 6L).toInt().coerceIn(5_000, 350_000)
                }
            }
            book.isPreviewOnly -> 0
            else -> 65_000
        }
        if (words <= 0) return 0
        val wpm = measuredWpm.coerceIn(80, 650)
        return (words.toFloat() / wpm.toFloat()).roundToInt().coerceAtLeast(1)
    }

    /**
     * Smart rewind when resuming an audiobook after a pause:
     * brief pauses rewind nothing, medium pauses rewind gently so context returns without losing progress.
     */
    fun computeSmartRewindMs(pauseDurationMs: Long): Long = when {
        pauseDurationMs < 15_000L -> 0L
        pauseDurationMs < 120_000L -> 3_000L
        pauseDurationMs < 600_000L -> 8_000L
        pauseDurationMs < 3_600_000L -> 15_000L
        else -> 25_000L
    }

    private fun stripTitleNoise(raw: String): String {
        val decomposed = Normalizer.normalize(raw, Normalizer.Form.NFKC)
        val noBrackets = decomposed
            .replace(Regex("\\([^)]*\\)"), " ")
            .replace(Regex("\\[[^\\]]*]"), " ")
        val mainPart = noBrackets.substringBefore(':').trim()
            .ifBlank { noBrackets.trim() }
        return mainPart
            .lowercase(Locale.ROOT)
            .replace(Regex("^(the|a|an)\\s+"), "")
            .replace(Regex("[\\p{P}\\p{S}\\s]+"), "")
    }

    private fun normalizeAuthor(raw: String): String {
        val cleaned = Normalizer.normalize(raw, Normalizer.Form.NFKC)
            .substringBefore('&')
            .substringBefore(" and ")
            .substringBefore(';')
            .trim()
        val reordered = if (cleaned.contains(',')) {
            val parts = cleaned.split(',').map { it.trim() }.filter { it.isNotBlank() }
            if (parts.size >= 2) "${parts[1]} ${parts[0]}" else cleaned
        } else {
            cleaned
        }
        return reordered
            .lowercase(Locale.ROOT)
            .replace(Regex("[\\p{P}\\p{S}\\s]+"), "")
    }

    private fun inferSourceId(id: String): String = when {
        id.startsWith("ol_") -> "openlibrary"
        id.startsWith("gut_") -> "gutendex"
        id.startsWith("lv_") -> "librivox"
        id.startsWith("opds_") -> "opds"
        id.startsWith("local_") -> "local"
        id.startsWith("eb_") || id.startsWith("ab_") -> "archive"
        else -> "archive"
    }

    private fun inferSourceName(sourceId: String): String = when (sourceId) {
        "openlibrary" -> "Open Library"
        "gutendex" -> "Gutendex"
        "librivox" -> "LibriVox"
        "opds" -> "OPDS"
        "local" -> "Device"
        else -> "Archive.org"
    }
}
