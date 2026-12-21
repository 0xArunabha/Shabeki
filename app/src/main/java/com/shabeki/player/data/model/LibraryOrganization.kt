package com.shabeki.player.data.model

/** Pure filtering, sorting, and shared-tab metadata helpers for Music & Books libraries. */
object LibraryOrganization {

    val cratePrimaryPills: List<CrateFilter>
        get() = CrateFilter.entries.filter { it.isPrimaryPill }

    val crateExtraSourceFilters: List<CrateFilter>
        get() = CrateFilter.entries.filterNot { it.isPrimaryPill }

    fun navigationLabelsForRoom(room: ShabekiRoom): List<String> = when (room) {
        ShabekiRoom.MUSIC -> MainDestination.entries.map { it.label }
        ShabekiRoom.DOSTOY -> DostoyDestination.entries.map { it.label }
    }

    fun filterAndSortTracks(
        allTracks: List<Track>,
        historyTracks: List<Track>,
        favoriteIds: Set<String>,
        filter: CrateFilter,
        sort: CrateSort,
        query: String
    ): List<Track> {
        val base = when (filter) {
            CrateFilter.ALL, CrateFilter.PLAYLISTS -> allTracks
            CrateFilter.LOCAL -> allTracks.filter { it.sourceType == SourceType.LOCAL }
            CrateFilter.YTM -> allTracks.filter { it.sourceType == SourceType.YTM }
            CrateFilter.HI_RES -> allTracks.filter { it.sourceType == SourceType.ARCHIVE_ORG }
            CrateFilter.FAVORITES -> allTracks.filter { it.id in favoriteIds }
            CrateFilter.HISTORY -> historyTracks
        }
        val queryLower = query.trim().lowercase()
        val matched = if (queryLower.isEmpty()) {
            base
        } else {
            base.filter {
                it.title.lowercase().contains(queryLower) ||
                    it.artist.lowercase().contains(queryLower) ||
                    it.album.lowercase().contains(queryLower) ||
                    it.folderName.lowercase().contains(queryLower) ||
                    it.catalogNumber.lowercase().contains(queryLower) ||
                    it.sourceType.badge.lowercase().contains(queryLower)
            }
        }
        return when (sort) {
            CrateSort.FILED -> matched
            CrateSort.TITLE -> matched.sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.title })
            CrateSort.ARTIST -> matched.sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.artist })
        }
    }

    fun filterAndSortBooks(
        savedBooks: List<BookItem>,
        progressMap: Map<String, BookProgress>,
        filter: ShelfFilter,
        sort: BookShelfSort,
        measuredWpm: Int = 220
    ): List<BookItem> {
        val filtered = when (filter) {
            ShelfFilter.ALL -> savedBooks
            ShelfFilter.READING -> savedBooks.filter {
                val p = progressMap[it.id]
                p != null && !p.isFinished && p.progressFraction > 0.01f
            }
            ShelfFilter.EBOOK -> savedBooks.filter { it.mediaType == BookMediaType.EBOOK }
            ShelfFilter.AUDIOBOOK -> savedBooks.filter { it.mediaType == BookMediaType.AUDIOBOOK }
            ShelfFilter.SHELVES -> emptyList()
        }
        return when (sort) {
            BookShelfSort.RECENT -> filtered.sortedWith(
                compareByDescending<BookItem> { progressMap[it.id]?.updatedAtMs ?: 0L }
                    .thenByDescending { it.addedAtMs }
            )
            BookShelfSort.TITLE -> filtered.sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.title })
            BookShelfSort.AUTHOR -> filtered.sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.author })
            BookShelfSort.TIME_LEFT -> filtered.sortedBy { estimatedRemainingMinutes(it, progressMap[it.id], measuredWpm) }
            BookShelfSort.FINISHED -> filtered.sortedWith(
                compareByDescending<BookItem> { progressMap[it.id]?.isFinished == true }
                    .thenByDescending { progressMap[it.id]?.progressFraction ?: 0f }
            )
        }
    }

    fun estimatedRemainingMinutes(
        book: BookItem,
        progress: BookProgress?,
        measuredWpm: Int = 220
    ): Int {
        if (progress?.isFinished == true) return 0
        if (book.mediaType == BookMediaType.AUDIOBOOK) {
            val totalMs = book.totalDurationMs.takeIf { it > 0L } ?: return Int.MAX_VALUE
            val frac = (progress?.progressFraction ?: 0f).coerceIn(0f, 1f)
            return ((totalMs * (1f - frac)) / 60_000f).toInt().coerceAtLeast(1)
        }
        val words = progress?.totalWords ?: 0
        if (words <= 0) return Int.MAX_VALUE
        val safeWpm = measuredWpm.coerceIn(60, 1200)
        val frac = (progress?.progressFraction ?: 0f).coerceIn(0f, 1f)
        val remWords = (words * (1f - frac)).toInt().coerceAtLeast(0)
        return ((remWords + safeWpm - 1) / safeWpm).coerceAtLeast(0)
    }
}
