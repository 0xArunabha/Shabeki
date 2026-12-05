package com.shabeki.player.data.source

import com.shabeki.player.data.model.BookEdition
import com.shabeki.player.data.model.BookItem
import com.shabeki.player.data.model.BookLanguageFilter
import com.shabeki.player.data.model.BookMediaType
import com.shabeki.player.data.model.DostoyCatalogFilter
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
            availabilityNote = book.availabilityNote,
            bookId = book.id,
            description = book.description,
            coverUri = book.coverUri,
            yearLabel = book.yearLabel,
            chapterCount = book.chapterCount.coerceAtLeast(book.chapters.size),
            totalDurationMs = book.totalDurationMs,
            narrator = book.narrator,
            chapters = book.chapters
        )
        val normalizedChildren = book.editions.map { ed ->
            val sameEditionTrack = ed.mediaType == book.mediaType &&
                (ed.sourceId.isBlank() || ed.sourceId == baseSourceId) &&
                (ed.archiveId == null || book.archiveId == null || ed.archiveId == book.archiveId)
            ed.copy(
                bookId = ed.bookId.ifBlank { book.id },
                description = ed.description.ifBlank { if (sameEditionTrack) book.description else "" },
                coverUri = ed.coverUri ?: if (sameEditionTrack) book.coverUri else null,
                yearLabel = ed.yearLabel.ifBlank { book.yearLabel },
                chapterCount = if (ed.chapterCount > 1 || ed.chapters.isNotEmpty()) {
                    ed.chapterCount.coerceAtLeast(ed.chapters.size)
                } else if (sameEditionTrack) {
                    book.chapterCount.coerceAtLeast(book.chapters.size)
                } else {
                    1
                },
                totalDurationMs = if (ed.totalDurationMs > 0L) ed.totalDurationMs else if (sameEditionTrack) book.totalDurationMs else 0L,
                narrator = ed.narrator.ifBlank { if (sameEditionTrack) book.narrator else "" },
                chapters = if (ed.chapters.isNotEmpty()) ed.chapters else if (sameEditionTrack) book.chapters else emptyList()
            )
        }
        return (listOf(primary) + normalizedChildren)
            .sortedWith(
                compareByDescending<BookEdition> { it.chapters.size }
                    .thenByDescending { it.fileSizeBytes }
            )
            .distinctBy { "${it.sourceId}|${it.mediaType}|${it.format}|${it.archiveId.orEmpty()}|${it.downloadUrl ?: it.bookId.ifBlank { it.id }}" }
    }

    fun selectEdition(book: BookItem, edition: BookEdition): BookItem {
        val nextId = edition.bookId.ifBlank { book.id }
        val sameIdentity = nextId == book.id && edition.mediaType == book.mediaType
        return book.copy(
            id = nextId,
            mediaType = edition.mediaType,
            sourceFormat = edition.format,
            downloadUrl = edition.downloadUrl,
            localFilePath = if (sameIdentity) book.localFilePath else null,
            externalUrl = edition.externalUrl ?: book.externalUrl,
            archiveId = edition.archiveId,
            language = edition.language.ifBlank { book.language },
            fileSizeBytes = if (edition.fileSizeBytes > 0L) edition.fileSizeBytes else 0L,
            availabilityNote = edition.availabilityNote,
            description = edition.description.ifBlank { book.description },
            coverUri = edition.coverUri ?: book.coverUri,
            yearLabel = edition.yearLabel.ifBlank { book.yearLabel },
            chapterCount = if (edition.mediaType == BookMediaType.AUDIOBOOK) {
                edition.chapterCount.coerceAtLeast(edition.chapters.size).coerceAtLeast(1)
            } else {
                1
            },
            totalDurationMs = if (edition.mediaType == BookMediaType.AUDIOBOOK) edition.totalDurationMs else 0L,
            narrator = if (edition.mediaType == BookMediaType.AUDIOBOOK) edition.narrator else "",
            chapters = if (edition.mediaType == BookMediaType.AUDIOBOOK) edition.chapters else emptyList(),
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
                    .thenByDescending { it.chapters.size }
                    .thenByDescending { it.description.length }
            )

            val winner = sortedCandidates.first()
            val allEditions = sortedCandidates.flatMap(::bookToEditions)
                .distinctBy { "${it.sourceId}|${it.mediaType}|${it.format}|${it.archiveId.orEmpty()}|${it.downloadUrl ?: it.bookId.ifBlank { it.id }}" }
                .sortedWith(
                    compareByDescending<BookEdition> { ed ->
                        formatPriorityRank(
                            format = ed.format,
                            hasInAppContent = !ed.downloadUrl.isNullOrBlank() || ed.archiveId != null,
                            mediaType = ed.mediaType,
                            preferAudio = preferAudio
                        )
                    }.thenByDescending { sourcePriorityRank(it.sourceId) }
                        .thenByDescending { it.chapters.size }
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
            val bestExternal = sortedCandidates.firstNotNullOfOrNull { it.externalUrl?.takeIf(String::isNotBlank) }

            winner.copy(
                description = bestDesc,
                coverUri = bestCover,
                yearLabel = bestYear,
                language = normalizeLanguage(winner.language),
                wordCountEstimate = bestWords,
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
