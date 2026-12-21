package com.shabeki.player.ui

import android.content.Context
import android.net.Uri
import com.shabeki.player.audio.ShabekiController
import com.shabeki.player.audio.ReadAloudEngine
import com.shabeki.player.data.ShabekiRepository
import com.shabeki.player.data.db.BookBookmarkEntity
import com.shabeki.player.data.db.BookHighlightEntity
import com.shabeki.player.widget.ShabekiWidgetProvider
import com.shabeki.player.data.model.AuthorProfileState
import com.shabeki.player.data.model.BookEdition
import com.shabeki.player.data.model.BookItem
import com.shabeki.player.data.model.BookLanguageFilter
import com.shabeki.player.data.model.BookMediaType
import com.shabeki.player.data.model.BookProgress
import com.shabeki.player.data.model.BookShelf
import com.shabeki.player.data.model.DostoyCatalogFilter
import com.shabeki.player.data.model.DostoyDestination
import com.shabeki.player.data.model.PlaybackSnapshot
import com.shabeki.player.data.model.ReadingPosition
import com.shabeki.player.data.model.ShabekiRoom
import com.shabeki.player.data.model.SourceType
import com.shabeki.player.data.model.Track
import com.shabeki.player.data.model.matchesAuthor
import com.shabeki.player.data.model.partitionAuthorBooks
import com.shabeki.player.data.source.ArchiveBooksProvider
import com.shabeki.player.data.source.BookCacheManager
import com.shabeki.player.data.source.BookDetailsResult
import com.shabeki.player.data.source.BookMergeEngine
import com.shabeki.player.data.source.BookSearchPage
import com.shabeki.player.data.source.BookSearchRequest
import com.shabeki.player.data.source.BookSourceProvider
import com.shabeki.player.data.source.DictionaryProvider
import com.shabeki.player.data.source.GutendexProvider
import com.shabeki.player.data.source.LibriVoxProvider
import com.shabeki.player.data.source.ModernBooksProvider
import com.shabeki.player.data.source.OpdsBooksProvider
import com.shabeki.player.data.source.formatBatchImportSummary
import com.shabeki.player.ui.reader.ReaderSelection
import com.shabeki.player.ui.reader.normalizeWordForLookup
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal class ShabekiBooksCoordinator(
    private val appContext: Context,
    private val scope: CoroutineScope,
    private val uiState: MutableStateFlow<ShabekiUiState>,
    private val offlineBookIds: MutableStateFlow<Set<String>>,
    private val repository: ShabekiRepository,
    private val controller: ShabekiController,
    private val archiveBooksProvider: ArchiveBooksProvider,
    private val modernBooksProvider: ModernBooksProvider,
    private val gutendexProvider: GutendexProvider,
    private val librivoxProvider: LibriVoxProvider,
    private val opdsProvider: OpdsBooksProvider,
    private val dictionaryProvider: DictionaryProvider,
    private val bookCacheManager: BookCacheManager,
    private val readAloudEngine: ReadAloudEngine,
    private val savedBooks: StateFlow<List<BookItem>>,
    private val bookProgressMap: StateFlow<Map<String, BookProgress>>,
    private val audiobookSpeed: StateFlow<Float>,
    private val playback: StateFlow<PlaybackSnapshot>,
    private val playbackPositionMs: StateFlow<Long>,
    private val bookShelves: StateFlow<List<BookShelf>>? = null
) {
    private val allProviders: List<BookSourceProvider> = listOf(
        gutendexProvider,
        opdsProvider,
        archiveBooksProvider,
        librivoxProvider,
        modernBooksProvider
    )

    private var bookSearchJob: Job? = null
    private var bookDetailJob: Job? = null
    private var openReaderJob: Job? = null
    private var audiobookLoadJob: Job? = null
    private var dictionaryJob: Job? = null
    private var authorSearchJob: Job? = null
    private var previousBookDetailForAuthor: BookItem? = null
    private var authorSeedBook: BookItem? = null
    private var lastSavedAudioProgressMs: Long = 0L
    private var lastSavedAudioChapterIdx: Int = -1

    private var rawSearchItems: MutableList<BookItem> = mutableListOf()
    private var nextPageBySource: MutableMap<String, Int?> = mutableMapOf()
    private var errorsBySource: MutableMap<String, String?> = mutableMapOf()
    private var lastRecoveryAttemptKey: String? = null
    private val searchStateLock = Any()

    fun handleReadAloudPosition(bookId: String, pos: ReadingPosition) {
        uiState.update { state ->
            if (state.activeReadingBook?.id == bookId) {
                state.copy(
                    activeReaderChapterIndex = pos.chapter.coerceIn(0, (state.activeReaderChapters.size - 1).coerceAtLeast(0)),
                    activeReaderScrollOffset = pos.item,
                    activeReaderCharOffset = pos.charOffset
                )
            } else {
                state
            }
        }
    }

    fun onAudiobookPositionTick(posMs: Long) {
        val snap = playback.value
        val track = snap.currentTrack
        val book = uiState.value.activeAudiobook
        if (track?.sourceType == SourceType.AUDIOBOOK &&
            book != null &&
            track.catalogNumber == book.id
        ) {
            val chIdx = extractChapterIndex(track, book)
            val chapterChanged = chIdx != lastSavedAudioChapterIdx
            val timeDelta = kotlin.math.abs(posMs - lastSavedAudioProgressMs)
            if (snap.isPlaying && (chapterChanged || timeDelta >= 3000L)) {
                saveAudiobookProgressInternal(book, chIdx, posMs, snap.durationMs)
            }
        }
    }

    fun onAudiobookStateChanged(snap: PlaybackSnapshot) {
        val track = snap.currentTrack
        val book = uiState.value.activeAudiobook
        if (track?.sourceType == SourceType.AUDIOBOOK &&
            book != null &&
            track.catalogNumber == book.id
        ) {
            val chIdx = extractChapterIndex(track, book)
            saveAudiobookProgressInternal(book, chIdx, playbackPositionMs.value, snap.durationMs)
        }
    }

    suspend fun refreshOfflineBookSet(books: List<BookItem> = savedBooks.value) {
        val (offIds, cachedBytes) = withContext(Dispatchers.IO) {
            val ids = books.filter { bookCacheManager.isBookDownloadedOffline(it) }.mapTo(HashSet()) { it.id }
            val bytes = bookCacheManager.totalCachedBytes()
            ids to bytes
        }
        offlineBookIds.value = offIds
        uiState.update { it.copy(cachedBooksBytes = cachedBytes) }
    }

    fun refreshFeaturedBooks() {
        scope.launch {
            launch { opdsProvider.warmUpFeeds() }
            uiState.update { it.copy(isLoadingFeaturedBooks = true) }
            coroutineScope {
                val modernJob = async { modernBooksProvider.loadModernEssentials() }
                val abJob = async { archiveBooksProvider.loadFeaturedAudiobooks() }
                val ebJob = async { archiveBooksProvider.loadFeaturedEbooks() }
                val modern = modernJob.await()
                val audiobooks = abJob.await()
                val ebooks = ebJob.await()
                uiState.update {
                    it.copy(
                        modernEssentialBooks = modern,
                        featuredAudiobooks = audiobooks,
                        featuredEbooks = ebooks,
                        isLoadingFeaturedBooks = false
                    )
                }
            }
        }
    }

    fun updateBookSearchQuery(query: String) {
        uiState.update { it.copy(bookSearchQuery = query) }
        bookSearchJob?.cancel()
        if (query.trim().length >= 2) {
            bookSearchJob = scope.launch {
                delay(260L)
                searchBooks()
            }
        } else {
            synchronized(searchStateLock) {
                rawSearchItems.clear()
                nextPageBySource.clear()
                errorsBySource.clear()
            }
            uiState.update {
                it.copy(
                    bookSearchResults = emptyList(),
                    modernSearchResults = emptyList(),
                    isSearchingBooks = false,
                    bookSearchHasMore = false,
                    isLoadingMoreBooks = false,
                    bookSearchErrors = emptyList()
                )
            }
        }
    }

    fun setBookSearchFilter(filter: DostoyCatalogFilter) {
        uiState.update { it.copy(bookSearchFilter = filter) }
        if (uiState.value.bookSearchQuery.trim().length >= 2) {
            searchBooks()
        }
    }

    fun setBookSearchLanguage(language: BookLanguageFilter) {
        uiState.update { it.copy(bookSearchLanguage = language) }
        if (uiState.value.bookSearchQuery.trim().length >= 2) {
            searchBooks()
        }
    }

    fun searchBooks(
        query: String = uiState.value.bookSearchQuery,
        recordHistory: Boolean = false
    ) {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return
        if (recordHistory && trimmed.length >= 2) {
            scope.launch { repository.recordBookSearch(trimmed) }
        }
        bookSearchJob?.cancel()

        val activeFilter = uiState.value.bookSearchFilter
        val activeLanguage = uiState.value.bookSearchLanguage
        val instantRequest = BookSearchRequest(
            query = trimmed,
            filter = activeFilter,
            language = activeLanguage,
            page = 1,
            pageSize = 24
        )
        val savedMatches = savedBooks.value.filter { book ->
            book.title.contains(trimmed, ignoreCase = true) ||
                book.author.contains(trimmed, ignoreCase = true)
        }
        val instantCurated = modernBooksProvider.searchInstantMatches(instantRequest)
        val instantSeed = (savedMatches + instantCurated.map(::hydrateWithSavedBook)).distinctBy { it.id }
        val instantMerged = BookMergeEngine.mergeAndFilter(
            items = instantSeed,
            filter = activeFilter,
            languageFilter = activeLanguage
        )

        synchronized(searchStateLock) {
            rawSearchItems.clear()
            rawSearchItems.addAll(instantSeed)
            nextPageBySource.clear()
            errorsBySource.clear()
        }

        val providers = selectProvidersForFilter(activeFilter)
        uiState.update {
            it.copy(
                bookSearchQuery = query,
                bookSearchResults = instantMerged,
                isSearchingBooks = providers.isNotEmpty(),
                isLoadingMoreBooks = false,
                bookSearchHasMore = false,
                bookSearchErrors = emptyList()
            )
        }

        if (providers.isEmpty()) return
        bookSearchJob = scope.launch {
            streamProviderSearchPages(
                providerPages = providers.map { it to 1 },
                query = trimmed,
                filter = activeFilter,
                language = activeLanguage,
                isLoadMore = false
            )
        }
    }

    fun loadMoreBooks() {
        val trimmed = uiState.value.bookSearchQuery.trim()
        if (trimmed.isEmpty() || uiState.value.isSearchingBooks || uiState.value.isLoadingMoreBooks) return
        val activeFilter = uiState.value.bookSearchFilter
        val activeLanguage = uiState.value.bookSearchLanguage
        val providersWithMore = synchronized(searchStateLock) {
            selectProvidersForFilter(activeFilter).mapNotNull { provider ->
                val nextPage = nextPageBySource[provider.sourceId]?.takeIf { it > 1 }
                nextPage?.let { provider to it }
            }
        }
        if (providersWithMore.isEmpty()) {
            uiState.update { it.copy(bookSearchHasMore = false) }
            return
        }

        uiState.update { it.copy(isLoadingMoreBooks = true) }
        bookSearchJob = scope.launch {
            streamProviderSearchPages(
                providerPages = providersWithMore,
                query = trimmed,
                filter = activeFilter,
                language = activeLanguage,
                isLoadMore = true
            )
        }
    }

    private suspend fun streamProviderSearchPages(
        providerPages: List<Pair<BookSourceProvider, Int>>,
        query: String,
        filter: DostoyCatalogFilter,
        language: BookLanguageFilter,
        isLoadMore: Boolean
    ) {
        var remaining = providerPages.size
        coroutineScope {
            providerPages.forEach { (provider, pageNum) ->
                launch {
                    val page = try {
                        provider.search(
                            BookSearchRequest(
                                query = query,
                                filter = filter,
                                language = language,
                                page = pageNum,
                                pageSize = 24
                            )
                        )
                    } catch (ce: kotlinx.coroutines.CancellationException) {
                        throw ce
                    } catch (err: Throwable) {
                        BookSearchPage(
                            sourceId = provider.sourceId,
                            sourceName = provider.sourceName,
                            errorMessage = err.message
                        )
                    }
                    synchronized(searchStateLock) {
                        remaining--
                        applyFetchedPageLocked(
                            page = page,
                            isLoadMore = isLoadMore,
                            filter = filter,
                            language = language,
                            allFinished = remaining <= 0
                        )
                    }
                }
            }
        }
    }

    private fun applyFetchedPageLocked(
        page: BookSearchPage,
        isLoadMore: Boolean,
        filter: DostoyCatalogFilter,
        language: BookLanguageFilter,
        allFinished: Boolean
    ) {
        val freshItems = page.items.map(::hydrateWithSavedBook)
        val seenIds = rawSearchItems.mapTo(HashSet()) { it.id }
        freshItems.forEach { item ->
            if (seenIds.add(item.id)) rawSearchItems.add(item)
        }

        nextPageBySource[page.sourceId] = if (page.hasMore) page.nextPage else null
        errorsBySource[page.sourceId] = page.errorMessage?.takeIf(String::isNotBlank)

        val merged = BookMergeEngine.mergeAndFilter(
            items = rawSearchItems.toList(),
            filter = filter,
            languageFilter = language
        ).map(::hydrateWithSavedBook)

        val playable = merged.filter { it.hasInAppContent }
        val previews = merged.filter { !it.hasInAppContent }
        val hasAnyResults = playable.isNotEmpty() || previews.isNotEmpty()
        val errors = if (allFinished) {
            errorsBySource.values.filterNotNull().distinct()
        } else {
            emptyList()
        }
        val hasMore = nextPageBySource.values.any { it != null }

        uiState.update {
            it.copy(
                bookSearchResults = playable,
                modernSearchResults = previews,
                isSearchingBooks = if (allFinished || hasAnyResults) false else it.isSearchingBooks,
                isLoadingMoreBooks = if (isLoadMore) !allFinished else false,
                bookSearchHasMore = hasMore,
                bookSearchErrors = errors
            )
        }
    }

    private fun selectProvidersForFilter(filter: DostoyCatalogFilter): List<BookSourceProvider> = when (filter) {
        DostoyCatalogFilter.ALL -> allProviders
        DostoyCatalogFilter.AUDIOBOOK -> listOf(librivoxProvider, archiveBooksProvider)
        DostoyCatalogFilter.EBOOK -> listOf(gutendexProvider, opdsProvider, archiveBooksProvider, modernBooksProvider)
        DostoyCatalogFilter.MODERN -> listOf(modernBooksProvider, opdsProvider)
    }

    fun searchBooksQuickTopic(
        topicQuery: String,
        filter: DostoyCatalogFilter = DostoyCatalogFilter.ALL,
        language: BookLanguageFilter = BookLanguageFilter.ALL
    ) {
        uiState.update {
            it.copy(
                bookSearchQuery = topicQuery,
                bookSearchFilter = filter,
                bookSearchLanguage = language
            )
        }
        searchBooks(topicQuery, recordHistory = true)
    }

    fun removeRecentBookSearch(query: String) {
        scope.launch { repository.removeBookSearch(query) }
    }

    fun clearRecentBookSearches() {
        scope.launch { repository.clearBookSearches() }
    }

    private fun hydrateWithSavedBook(book: BookItem): BookItem {
        val saved = savedBooks.value.firstOrNull { it.id == book.id } ?: return book
        if (saved.mediaType != book.mediaType) return book
        val sameArchive = book.archiveId == null || saved.archiveId == null || book.archiveId == saved.archiveId
        if (!sameArchive) return book
        val sameSource = book.sourceId.isBlank() || saved.sourceId.isBlank() || book.sourceId == saved.sourceId
        if (!sameSource) return book

        val mergedEditions = when {
            book.editions.size >= saved.editions.size && book.editions.isNotEmpty() -> book.editions
            saved.editions.isNotEmpty() -> saved.editions
            else -> book.editions
        }
        return if (!saved.localFilePath.isNullOrBlank() || saved.chapters.isNotEmpty()) {
            saved.copy(
                editions = mergedEditions,
                sourceId = saved.sourceId.ifBlank { book.sourceId },
                sourceName = saved.sourceName.ifBlank { book.sourceName }
            )
        } else {
            book.copy(editions = mergedEditions)
        }
    }

    fun openBookDetail(book: BookItem) {
        bookDetailJob?.cancel()
        val hydrated = hydrateWithSavedBook(book)
        val provider = resolveProviderForBook(hydrated)
        val hasArchiveRef = hydrated.archiveId != null ||
            hydrated.id.startsWith("ab_") ||
            hydrated.id.startsWith("eb_")
        val needsArchiveDetails = hasArchiveRef && (
            (hydrated.mediaType == BookMediaType.AUDIOBOOK && hydrated.chapters.isEmpty()) ||
                (hydrated.mediaType == BookMediaType.EBOOK && hydrated.downloadUrl.isNullOrBlank() && hydrated.localFilePath.isNullOrBlank())
            )
        val needsLibriVoxDetails = (hydrated.sourceId == LibriVoxProvider.SOURCE_ID || (hydrated.sourceId.isBlank() && hydrated.id.startsWith("lv_"))) &&
            hydrated.mediaType == BookMediaType.AUDIOBOOK &&
            hydrated.chapters.isEmpty()
        val needsModernDetails = !hasArchiveRef &&
            ModernBooksProvider.extractWorkKey(hydrated.externalUrl) != null &&
            hydrated.description.length < 180
        val needsDetails = needsArchiveDetails || needsLibriVoxDetails || needsModernDetails

        uiState.update {
            it.copy(
                selectedBookForDetail = hydrated,
                isLoadingBookForDetail = needsDetails
            )
        }
        if (needsDetails && provider != null) {
            bookDetailJob = scope.launch {
                val res = resolveBookDetailsWithFallback(hydrated)
                val updatedEditions = syncLoadedBookIntoEditions(hydrated.editions, res.book)
                val mergedBack = res.book.copy(
                    editions = if (updatedEditions.isNotEmpty()) updatedEditions else res.book.editions
                )
                uiState.update { state ->
                    val errBanner = if (res.errorMessage != null && state.statusBanner == null) res.errorMessage else state.statusBanner
                    val curDetail = state.selectedBookForDetail
                    val sameDetail = curDetail != null &&
                        curDetail.id == hydrated.id &&
                        curDetail.mediaType == hydrated.mediaType &&
                        curDetail.sourceId == hydrated.sourceId
                    if (sameDetail) {
                        state.copy(
                            selectedBookForDetail = mergedBack,
                            isLoadingBookForDetail = false,
                            statusBanner = errBanner
                        )
                    } else {
                        state.copy(isLoadingBookForDetail = false)
                    }
                }
            }
        }
    }

    fun selectBookEdition(book: BookItem, edition: BookEdition) {
        val updated = BookMergeEngine.selectEdition(book, edition)
        openBookDetail(updated)
    }

    private fun resolveProviderForBook(book: BookItem): BookSourceProvider? = when (book.sourceId) {
        LibriVoxProvider.SOURCE_ID -> librivoxProvider
        ArchiveBooksProvider.SOURCE_ID -> archiveBooksProvider
        GutendexProvider.SOURCE_ID -> gutendexProvider
        OpdsBooksProvider.SOURCE_ID -> opdsProvider
        ModernBooksProvider.SOURCE_ID -> modernBooksProvider
        else -> when {
            book.id.startsWith("lv_") -> librivoxProvider
            book.archiveId != null || book.id.startsWith("ab_") || book.id.startsWith("eb_") -> archiveBooksProvider
            book.id.startsWith("gut_") -> gutendexProvider
            book.id.startsWith("opds_") -> opdsProvider
            book.id.startsWith("ol_") -> modernBooksProvider
            else -> null
        }
    }

    private fun syncLoadedBookIntoEditions(
        existingEditions: List<BookEdition>,
        loaded: BookItem
    ): List<BookEdition> {
        if (existingEditions.isEmpty()) return loaded.editions
        return existingEditions.map { ed ->
            val matches = (ed.bookId.isNotBlank() && ed.bookId == loaded.id) ||
                (ed.mediaType == loaded.mediaType &&
                    ed.sourceId == loaded.sourceId &&
                    (ed.archiveId == null || ed.archiveId == loaded.archiveId))
            if (matches) {
                ed.copy(
                    downloadUrl = loaded.downloadUrl ?: ed.downloadUrl,
                    description = loaded.description.ifBlank { ed.description },
                    coverUri = loaded.coverUri ?: ed.coverUri,
                    chapterCount = loaded.chapterCount.coerceAtLeast(loaded.chapters.size).coerceAtLeast(ed.chapterCount),
                    totalDurationMs = if (loaded.totalDurationMs > 0L) loaded.totalDurationMs else ed.totalDurationMs,
                    narrator = loaded.narrator.ifBlank { ed.narrator },
                    chapters = if (loaded.chapters.isNotEmpty()) loaded.chapters else ed.chapters
                )
            } else {
                ed
            }
        }
    }

    fun dismissBookDetail() {
        bookDetailJob?.cancel()
        uiState.update { it.copy(selectedBookForDetail = null, isLoadingBookForDetail = false) }
    }

    fun toggleSaveBook(book: BookItem) {
        scope.launch {
            val currentlySaved = savedBooks.value.any { it.id == book.id }
            if (currentlySaved) {
                repository.removeSavedBook(book.id)
                uiState.update { it.copy(statusBanner = "Removed '${book.title}' from shelf") }
            } else {
                repository.upsertSavedBook(book)
                uiState.update { it.copy(statusBanner = "Saved '${book.title}' to shelf") }
            }
        }
    }

    fun toggleOfflineBook(book: BookItem) {
        scope.launch {
            if (bookCacheManager.isBookDownloadedOffline(book)) {
                bookCacheManager.removeOfflineBook(book.id)
                val restoredBook = if (
                    book.downloadUrl.isNullOrBlank() &&
                    book.archiveId == null &&
                    !book.externalUrl.isNullOrBlank()
                ) {
                    val reset = book.copy(
                        mediaType = BookMediaType.EBOOK,
                        sourceFormat = "PREVIEW",
                        localFilePath = null,
                        availabilityNote = ModernBooksProvider.buildAvailabilityNote(null),
                        chapterCount = 1,
                        totalDurationMs = 0L,
                        fileSizeBytes = 0L,
                        chapters = emptyList()
                    )
                    repository.upsertSavedBook(reset)
                    reset
                } else {
                    repository.updateSavedBookLocalPath(book.id, null)
                    book.copy(localFilePath = null)
                }
                offlineBookIds.update { it - book.id }
                uiState.update { state ->
                    state.copy(
                        selectedBookForDetail = if (state.selectedBookForDetail?.id == book.id) restoredBook else state.selectedBookForDetail,
                        statusBanner = "Removed offline copy of '${book.title}'",
                        cachedBooksBytes = bookCacheManager.totalCachedBytes()
                    )
                }
            } else {
                if (!book.hasInAppContent) {
                    uiState.update {
                        it.copy(statusBanner = "Only a preview is free. Open it online or add your own EPUB or audio file.")
                    }
                    return@launch
                }
                val resolvedBook = resolveBookIfNeeded(book)
                if (savedBooks.value.none { it.id == resolvedBook.id }) {
                    repository.upsertSavedBook(resolvedBook)
                }
                uiState.update { it.copy(statusBanner = "Downloading '${resolvedBook.title}'…") }
                val result = bookCacheManager.downloadBookOffline(resolvedBook)
                result.onSuccess { localPath ->
                    repository.updateSavedBookLocalPath(resolvedBook.id, localPath)
                    offlineBookIds.update { ids -> ids + resolvedBook.id }
                    uiState.update { state ->
                        val cur = state.selectedBookForDetail
                        state.copy(
                            selectedBookForDetail = if (cur?.id == resolvedBook.id) resolvedBook.copy(localFilePath = localPath) else cur,
                            statusBanner = "Saved '${resolvedBook.title}' offline",
                            cachedBooksBytes = bookCacheManager.totalCachedBytes()
                        )
                    }
                }.onFailure { err ->
                    uiState.update {
                        it.copy(statusBanner = err.message ?: "Download failed. Please try again.")
                    }
                }
            }
        }
    }

    private suspend fun resolveBookDetailsWithFallback(book: BookItem): BookDetailsResult {
        val primary = resolveProviderForBook(book) ?: return BookDetailsResult(book)
        val first = primary.loadDetails(book)
        if (book.mediaType == BookMediaType.AUDIOBOOK && first.book.chapters.isEmpty()) {
            val hasArchive = book.archiveId != null || book.id.startsWith("ab_")
            if (primary !== archiveBooksProvider && hasArchive) {
                val fallback = archiveBooksProvider.loadDetails(first.book.copy(sourceId = ArchiveBooksProvider.SOURCE_ID))
                if (fallback.book.chapters.isNotEmpty()) {
                    return fallback.copy(
                        book = fallback.book.copy(
                            id = book.id,
                            sourceId = book.sourceId.ifBlank { ArchiveBooksProvider.SOURCE_ID },
                            sourceName = book.sourceName.ifBlank { ArchiveBooksProvider.SOURCE_NAME },
                            editions = book.editions.ifEmpty { fallback.book.editions }
                        )
                    )
                }
            }
            if (primary !== librivoxProvider &&
                first.book.externalUrl?.contains("librivox.org/rss/", ignoreCase = true) == true
            ) {
                val fallback = librivoxProvider.loadDetails(first.book)
                if (fallback.book.chapters.isNotEmpty()) {
                    return fallback.copy(
                        book = fallback.book.copy(editions = book.editions.ifEmpty { fallback.book.editions })
                    )
                }
            }
        }
        return first
    }

    private suspend fun resolveBookIfNeeded(book: BookItem): BookItem {
        val needs = (book.mediaType == BookMediaType.AUDIOBOOK && book.chapters.isEmpty()) ||
            (book.mediaType == BookMediaType.EBOOK && book.downloadUrl.isNullOrBlank() && book.localFilePath.isNullOrBlank())
        return if (needs) resolveBookDetailsWithFallback(book).book else book
    }

    fun clearBookCache() {
        scope.launch {
            bookCacheManager.clearAllCachedBooks()
            offlineBookIds.value = emptySet()
            uiState.update {
                it.copy(
                    cachedBooksBytes = 0L,
                    statusBanner = "Cleared offline books"
                )
            }
        }
    }

    fun resumeBook(book: BookItem) {
        val hydrated = hydrateWithSavedBook(book)
        if (!hydrated.hasInAppContent) {
            openBookDetail(hydrated)
            return
        }
        if (hydrated.mediaType == BookMediaType.EBOOK) {
            openEbookInReader(hydrated)
        } else {
            val savedProg = bookProgressMap.value[hydrated.id]
            listenToAudiobook(
                book = hydrated,
                chapterIndex = savedProg?.chapterIndex ?: 0,
                positionMs = savedProg?.positionMs ?: 0L
            )
        }
    }

    fun importLocalBooks(
        files: List<Pair<Uri, String?>>,
        openFirstIfSingle: Boolean = false
    ) {
        if (files.isEmpty()) return
        scope.launch {
            val imported = mutableListOf<BookItem>()
            var skipped = 0
            files.forEach { (uri, name) ->
                val book = bookCacheManager.importLocalBook(uri, name)
                if (book != null) {
                    repository.upsertSavedBook(book)
                    imported += book
                } else {
                    skipped++
                }
            }
            if (imported.isNotEmpty()) {
                offlineBookIds.update { it + imported.map { book -> book.id } }
            }
            val banner = formatBatchImportSummary(
                importedTitles = imported.map { it.title },
                skippedCount = skipped
            )
            uiState.update { state ->
                state.copy(
                    activeRoom = if (imported.isNotEmpty()) ShabekiRoom.DOSTOY else state.activeRoom,
                    dostoyTab = if (imported.isNotEmpty()) DostoyDestination.SHELF else state.dostoyTab,
                    cachedBooksBytes = bookCacheManager.totalCachedBytes(),
                    statusBanner = banner
                )
            }
            if (openFirstIfSingle && imported.size == 1 && skipped == 0) {
                openEbookInReader(imported.single())
            }
        }
    }

    fun attachLocalEbookToBook(book: BookItem, uri: Uri, displayName: String?) {
        scope.launch {
            val attached = bookCacheManager.attachLocalEbookToBook(book, uri, displayName)
            if (attached != null) {
                commitAttachedBook(attached, "Added ${attached.sourceFormat} to '${attached.title}'")
            } else {
                uiState.update { it.copy(statusBanner = "Pick an EPUB or TXT file.") }
            }
        }
    }

    fun attachLocalAudioToBook(book: BookItem, files: List<Pair<Uri, String?>>) {
        scope.launch {
            val attached = bookCacheManager.attachLocalAudioToBook(book, files)
            if (attached != null) {
                commitAttachedBook(
                    attached,
                    "Added ${attached.chapters.size} audio files to '${attached.title}'"
                )
            } else {
                uiState.update { it.copy(statusBanner = "Pick an MP3, M4B, M4A, OGG or FLAC file.") }
            }
        }
    }

    private suspend fun commitAttachedBook(attached: BookItem, banner: String) {
        repository.upsertSavedBook(attached)
        offlineBookIds.update { it + attached.id }
        uiState.update { state ->
            state.copy(
                selectedBookForDetail = if (state.selectedBookForDetail?.id == attached.id) attached else state.selectedBookForDetail,
                cachedBooksBytes = bookCacheManager.totalCachedBytes(),
                statusBanner = banner
            )
        }
    }

    fun openEbookInReader(book: BookItem, targetPosition: ReadingPosition? = null) {
        val hydrated = hydrateWithSavedBook(book)
        if (hydrated.mediaType != BookMediaType.EBOOK) return
        if (!hydrated.hasInAppContent) {
            openBookDetail(hydrated)
            return
        }
        openReaderJob?.cancel()
        val savedProg = bookProgressMap.value[hydrated.id]
        val isFirstOpen = targetPosition == null && savedProg == null
        val initialChapter = (targetPosition?.chapter ?: savedProg?.chapterIndex ?: 0).coerceAtLeast(0)
        val initialScroll = (targetPosition?.item ?: savedProg?.scrollOffset ?: 0).coerceAtLeast(0)
        val initialChar = (targetPosition?.charOffset ?: 0).coerceAtLeast(0)

        uiState.update {
            it.copy(
                selectedBookForDetail = null,
                isLoadingBookForDetail = false,
                activeReadingBook = hydrated,
                activeReaderChapters = emptyList(),
                activeReaderChapterIndex = initialChapter,
                activeReaderScrollOffset = initialScroll,
                activeReaderCharOffset = initialChar,
                showCoverTitlePage = false,
                isLoadingBookContent = true,
                readerError = null
            )
        }

        openReaderJob = scope.launch {
            runCatching {
                val resolved = resolveBookIfNeeded(hydrated)
                val parsed = bookCacheManager.parseEbookContent(resolved)
                val extractedCoverUri = if (resolved.coverUri.isNullOrBlank() && !parsed.coverImagePath.isNullOrBlank()) {
                    Uri.fromFile(File(parsed.coverImagePath)).toString()
                } else {
                    resolved.coverUri
                }
                val updatedBook = resolved.copy(
                    coverUri = extractedCoverUri,
                    chapterCount = parsed.chapters.size.coerceAtLeast(1),
                    wordCountEstimate = parsed.totalWords
                )
                repository.upsertSavedBook(updatedBook)
                refreshOfflineBookSet()
                Triple(updatedBook, parsed.chapters, parsed.totalWords)
            }.onSuccess { (updatedBook, chapters, totalWords) ->
                if (chapters.isEmpty()) {
                    uiState.update {
                        it.copy(
                            activeReadingBook = updatedBook,
                            activeReaderChapters = emptyList(),
                            activeReaderTotalWords = 0,
                            showCoverTitlePage = false,
                            isLoadingBookContent = false,
                            readerError = "This edition does not contain extractable EPUB or text chapters."
                        )
                    }
                } else {
                    val safeChIdx = initialChapter.coerceIn(0, chapters.lastIndex)
                    val item = if (safeChIdx == initialChapter) initialScroll else 0
                    val char = if (targetPosition != null) {
                        if (safeChIdx == initialChapter) initialChar else 0
                    } else {
                        val exact = repository.exactReaderPosition(updatedBook.id)
                        if (exact != null && exact.chapter == safeChIdx && exact.item == item) {
                            exact.charOffset
                        } else {
                            0
                        }
                    }
                    uiState.update {
                        it.copy(
                            activeReadingBook = updatedBook,
                            activeReaderChapters = chapters,
                            activeReaderTotalWords = totalWords,
                            activeReaderChapterIndex = safeChIdx,
                            activeReaderScrollOffset = item,
                            activeReaderCharOffset = char,
                            showCoverTitlePage = isFirstOpen && !updatedBook.coverUri.isNullOrBlank(),
                            isLoadingBookContent = false,
                            readerError = null
                        )
                    }
                    saveReaderProgress(ReadingPosition(safeChIdx, item, char))
                    repository.setLastOpenBookId(updatedBook.id)
                    maybeStartPairedAmbientPlaylist(updatedBook.id)
                }
            }.onFailure { err ->
                if (err is kotlinx.coroutines.CancellationException) throw err
                uiState.update {
                    it.copy(
                        showCoverTitlePage = false,
                        isLoadingBookContent = false,
                        readerError = err.message ?: "Failed to load EPUB/TXT edition"
                    )
                }
            }
        }
    }

    fun dismissCoverTitlePage() {
        uiState.update { it.copy(showCoverTitlePage = false) }
    }

    fun closeEbookReader() {
        openReaderJob?.cancel()
        val state = uiState.value
        if (state.activeReadingBook != null && state.activeReaderChapters.isNotEmpty()) {
            saveReaderProgress(
                ReadingPosition(
                    state.activeReaderChapterIndex,
                    state.activeReaderScrollOffset,
                    state.activeReaderCharOffset
                )
            )
        }
        uiState.update {
            it.copy(
                activeReadingBook = null,
                activeReaderChapters = emptyList(),
                activeReaderTotalWords = 0,
                showCoverTitlePage = false,
                isLoadingBookContent = false,
                readerError = null
            )
        }
    }

    fun saveReaderProgress(position: ReadingPosition) {
        val state = uiState.value
        val book = state.activeReadingBook ?: return
        val chapters = state.activeReaderChapters
        if (chapters.isEmpty()) return
        val safeCh = position.chapter.coerceIn(0, chapters.lastIndex)
        val paraCount = chapters[safeCh].bodyParagraphs.size
        val item = position.item.coerceIn(0, paraCount)
        val char = position.charOffset.coerceAtLeast(0)
        val atEndOfBook = safeCh == chapters.lastIndex && item >= paraCount
        val withinCh = if (atEndOfBook) 1f else (item.toFloat() / (paraCount + 1)).coerceIn(0f, 0.99f)
        val overall = if (atEndOfBook) 1f else ((safeCh.toFloat() + withinCh) / chapters.size.toFloat()).coerceIn(0.01f, 0.99f)
        val totalWords = state.activeReaderTotalWords

        uiState.update {
            if (it.activeReadingBook?.id == book.id) {
                it.copy(
                    activeReaderChapterIndex = safeCh,
                    activeReaderScrollOffset = item,
                    activeReaderCharOffset = char
                )
            } else it
        }
        scope.launch {
            val progressObj = BookProgress(
                bookId = book.id,
                chapterIndex = safeCh,
                scrollOffset = item,
                positionMs = 0L,
                progressFraction = overall,
                isFinished = atEndOfBook,
                totalWords = totalWords,
                updatedAtMs = System.currentTimeMillis()
            )
            repository.upsertBookProgress(progressObj)
            ShabekiWidgetProvider.updateBookState(appContext, book, progressObj)
            // "Last page" requests are replaced by a real position as soon as the page is shown.
            if (char != Int.MAX_VALUE) {
                repository.setExactReaderPosition(book.id, ReadingPosition(safeCh, item, char))
            }
        }
    }

    fun setBookFinished(book: BookItem, finished: Boolean) {
        scope.launch {
            repository.upsertSavedBook(book)
            repository.setBookFinished(book, finished)
            val existing = bookProgressMap.value[book.id]
            val updated = (existing ?: BookProgress(bookId = book.id)).copy(
                isFinished = finished,
                progressFraction = if (finished) 1f else (existing?.progressFraction?.coerceAtMost(0.95f) ?: 0f),
                updatedAtMs = System.currentTimeMillis()
            )
            ShabekiWidgetProvider.updateBookState(appContext, book, updated)
            uiState.update {
                it.copy(statusBanner = if (finished) "Marked '${book.title}' as finished" else "Marked '${book.title}' as unfinished")
            }
        }
    }

    fun setBookPlaylistPairing(bookId: String, playlistId: String?) {
        val currentMap = uiState.value.bookMusicPairings.toMutableMap()
        if (playlistId.isNullOrBlank()) {
            currentMap.remove(bookId)
        } else {
            currentMap[bookId] = playlistId
        }
        val playlistName = uiState.value.playlists.firstOrNull { it.id == playlistId }?.name
        uiState.update {
            it.copy(
                bookMusicPairings = currentMap,
                statusBanner = if (playlistName != null) {
                    "Paired ambient playlist '$playlistName' with book"
                } else {
                    "Removed music pairing"
                }
            )
        }
        scope.launch {
            repository.setBookPlaylistPairing(bookId, playlistId)
        }
    }

    private fun maybeStartPairedAmbientPlaylist(bookId: String) {
        if (readAloudEngine.state.value.isSpeaking) return
        val pairedPlaylistId = uiState.value.bookMusicPairings[bookId] ?: return
        val playlist = uiState.value.playlists.firstOrNull { it.id == pairedPlaylistId } ?: return
        if (playlist.tracks.isEmpty()) return
        val playingId = playback.value.currentTrack?.id
        if (playback.value.isPlaying && playingId != null && playlist.tracks.any { it.id == playingId }) return
        controller.playQueue(playlist.tracks, 0)
    }

    fun recordActiveReadingSeconds(seconds: Long) {
        if (seconds <= 0L) return
        val today = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
        scope.launch {
            repository.recordDailyReading(today, deltaSeconds = seconds)
        }
    }

    fun toggleBookBookmark(
        bookId: String,
        chapterIndex: Int,
        scrollOffset: Int,
        chapterTitle: String,
        excerpt: String,
        exists: Boolean
    ) {
        scope.launch {
            repository.toggleBookmark(
                bookId = bookId,
                chapterIndex = chapterIndex,
                scrollOffset = scrollOffset,
                chapterTitle = chapterTitle,
                excerpt = excerpt,
                exists = exists
            )
            uiState.update {
                it.copy(
                    statusBanner = if (exists) "Removed bookmark" else "Bookmarked $chapterTitle"
                )
            }
        }
    }

    fun saveHighlight(
        selection: ReaderSelection,
        colorId: String,
        note: String,
        chapterTitle: String
    ) {
        val book = uiState.value.activeReadingBook ?: return
        scope.launch {
            repository.addHighlight(
                bookId = book.id,
                chapterIndex = selection.chapterIndex,
                itemIndex = selection.startItem,
                startChar = selection.startChar,
                endChar = selection.endChar,
                endItemIndex = selection.endItem,
                colorId = colorId,
                selectedText = selection.selectedText,
                note = note,
                chapterTitle = chapterTitle
            )
            uiState.update {
                it.copy(statusBanner = if (note.isBlank()) "Highlighted passage" else "Saved note")
            }
        }
    }

    fun updateHighlight(highlightId: Long, note: String, colorId: String) {
        scope.launch {
            repository.updateHighlightNote(highlightId, note)
            repository.updateHighlightColor(highlightId, colorId)
            uiState.update { it.copy(statusBanner = "Updated note") }
        }
    }

    fun updateHighlightNote(highlightId: Long, note: String) {
        scope.launch {
            repository.updateHighlightNote(highlightId, note)
            uiState.update { it.copy(statusBanner = "Updated note") }
        }
    }

    fun updateHighlightColor(highlightId: Long, colorId: String) {
        scope.launch {
            repository.updateHighlightColor(highlightId, colorId)
        }
    }

    fun deleteHighlight(highlightId: Long) {
        scope.launch {
            repository.deleteHighlight(highlightId)
            uiState.update { it.copy(statusBanner = "Removed highlight") }
        }
    }

    fun deleteBookmark(entity: BookBookmarkEntity) {
        scope.launch {
            repository.deleteBookmark(entity.bookId, entity.chapterIndex, entity.scrollOffset)
            uiState.update { it.copy(statusBanner = "Removed bookmark") }
        }
    }

    // ── Notes Notebook ──────────────────────────────────────────

    fun openNotesNotebook() {
        uiState.update { it.copy(isNotesNotebookOpen = true) }
    }

    fun dismissNotesNotebook() {
        uiState.update { it.copy(isNotesNotebookOpen = false) }
    }

    private fun resolveKnownBook(bookId: String): BookItem? {
        val state = uiState.value
        val candidates = savedBooks.value +
            state.featuredEbooks +
            state.featuredAudiobooks +
            state.modernEssentialBooks +
            state.bookSearchResults +
            state.modernSearchResults +
            bookShelves?.value?.flatMap { it.books }.orEmpty()
        return candidates.firstOrNull { it.id == bookId }?.let(::hydrateWithSavedBook)
    }

    fun openNotebookHighlight(entity: BookHighlightEntity) {
        val book = resolveKnownBook(entity.bookId)
        if (book == null || !book.hasInAppContent) {
            uiState.update { it.copy(statusBanner = "Open or save that book first to jump to this note.") }
            return
        }
        if (book.mediaType == BookMediaType.AUDIOBOOK) {
            listenToAudiobook(
                book = book,
                chapterIndex = entity.chapterIndex,
                positionMs = 0L,
                openDeckAfter = true
            )
        } else {
            openEbookInReader(
                book = book,
                targetPosition = ReadingPosition(
                    chapter = entity.chapterIndex,
                    item = entity.itemIndex,
                    charOffset = entity.startChar
                )
            )
        }
    }

    fun openNotebookBookmark(entity: BookBookmarkEntity) {
        val book = resolveKnownBook(entity.bookId)
        if (book == null || !book.hasInAppContent) {
            uiState.update { it.copy(statusBanner = "Open or save that book first to jump to this bookmark.") }
            return
        }
        if (book.mediaType == BookMediaType.AUDIOBOOK) {
            listenToAudiobook(
                book = book,
                chapterIndex = entity.chapterIndex,
                positionMs = entity.scrollOffset.coerceAtLeast(0) * 1000L,
                openDeckAfter = true
            )
        } else {
            openEbookInReader(
                book = book,
                targetPosition = ReadingPosition(
                    chapter = entity.chapterIndex,
                    item = entity.scrollOffset,
                    charOffset = 0
                )
            )
        }
    }

    // ── Author Profile ──────────────────────────────────────────

    fun openAuthorProfile(authorName: String, seedBook: BookItem? = null) {
        val trimmed = authorName.trim()
        if (trimmed.isEmpty()) return
        authorSearchJob?.cancel()
        if (uiState.value.authorProfileState == null && uiState.value.selectedBookForDetail != null) {
            previousBookDetailForAuthor = uiState.value.selectedBookForDetail
        }
        authorSeedBook = seedBook
        val savedIds = savedBooks.value.mapTo(HashSet()) { it.id }
        val localPool = collectKnownAuthorBooks(trimmed, seedBook)
        val (inLibrary, ebooks, audiobooks) = partitionAuthorBooks(localPool, savedIds)
        uiState.update {
            it.copy(
                selectedBookForDetail = null,
                isLoadingBookForDetail = false,
                authorProfileState = AuthorProfileState(
                    authorName = trimmed,
                    localBooks = inLibrary,
                    ebooks = ebooks,
                    audiobooks = audiobooks,
                    isLoading = true,
                    errorMessage = null
                )
            )
        }
        loadAuthorCatalog(trimmed, localPool)
    }

    fun retryAuthorProfile() {
        val current = uiState.value.authorProfileState ?: return
        val authorName = current.authorName
        val localPool = collectKnownAuthorBooks(authorName, authorSeedBook)
        authorSearchJob?.cancel()
        uiState.update { state ->
            state.copy(
                authorProfileState = state.authorProfileState?.copy(
                    isLoading = true,
                    errorMessage = null
                )
            )
        }
        loadAuthorCatalog(authorName, localPool)
    }

    fun dismissAuthorProfile() {
        authorSearchJob?.cancel()
        val returnBook = previousBookDetailForAuthor
        previousBookDetailForAuthor = null
        authorSeedBook = null
        uiState.update {
            it.copy(
                authorProfileState = null,
                selectedBookForDetail = it.selectedBookForDetail ?: returnBook
            )
        }
    }

    private fun collectKnownAuthorBooks(authorName: String, seedBook: BookItem?): List<BookItem> {
        val state = uiState.value
        val candidates = listOfNotNull(seedBook) +
            savedBooks.value +
            state.featuredEbooks +
            state.featuredAudiobooks +
            state.modernEssentialBooks +
            state.bookSearchResults
        return candidates
            .filter { matchesAuthor(it.author, authorName) }
            .map(::hydrateWithSavedBook)
            .distinctBy { it.id }
    }

    private fun loadAuthorCatalog(authorName: String, seedPool: List<BookItem>) {
        authorSearchJob = scope.launch {
            val request = BookSearchRequest(
                query = authorName,
                filter = DostoyCatalogFilter.ALL,
                language = BookLanguageFilter.ALL,
                page = 1,
                pageSize = 24
            )
            val providers = listOf(
                gutendexProvider,
                archiveBooksProvider,
                librivoxProvider,
                modernBooksProvider,
                opdsProvider
            )
            val pages = coroutineScope {
                providers.map { provider ->
                    async {
                        try {
                            provider.search(request)
                        } catch (ce: CancellationException) {
                            throw ce
                        } catch (err: Throwable) {
                            BookSearchPage(
                                sourceId = provider.sourceId,
                                sourceName = provider.sourceName,
                                errorMessage = err.message ?: "Request failed"
                            )
                        }
                    }
                }.map { it.await() }
            }
            val onlineMatches = pages
                .flatMap { it.items }
                .filter { matchesAuthor(it.author, authorName) }
                .map(::hydrateWithSavedBook)
            val hadError = pages.any { !it.errorMessage.isNullOrBlank() }
            val merged = BookMergeEngine.mergeAndFilter(
                items = (seedPool + onlineMatches).distinctBy { it.id },
                filter = DostoyCatalogFilter.ALL,
                languageFilter = BookLanguageFilter.ALL
            ).map(::hydrateWithSavedBook)
            val savedIds = savedBooks.value.mapTo(HashSet()) { it.id }
            val (inLibrary, ebooks, audiobooks) = partitionAuthorBooks(merged, savedIds)
            val hasOnlineResults = ebooks.isNotEmpty() || audiobooks.isNotEmpty()
            uiState.update { state ->
                if (state.authorProfileState?.authorName != authorName) {
                    state
                } else {
                    state.copy(
                        authorProfileState = AuthorProfileState(
                            authorName = authorName,
                            localBooks = inLibrary,
                            ebooks = ebooks,
                            audiobooks = audiobooks,
                            isLoading = false,
                            errorMessage = if (hadError && !hasOnlineResults) {
                                "Could not reach online catalogs. Check your connection and try again."
                            } else {
                                null
                            }
                        )
                    )
                }
            }
        }
    }

    // ── Custom Book Shelves ─────────────────────────────────────

    fun openBookShelf(shelfId: String) {
        uiState.update { it.copy(selectedBookShelfId = shelfId) }
    }

    fun dismissBookShelf() {
        uiState.update { it.copy(selectedBookShelfId = null) }
    }

    fun openBookShelfPicker(book: BookItem) {
        uiState.update { it.copy(bookShelfPickerBook = hydrateWithSavedBook(book)) }
    }

    fun dismissBookShelfPicker() {
        uiState.update { it.copy(bookShelfPickerBook = null) }
    }

    fun createBookShelf(name: String, note: String = "", initialBook: BookItem? = null) {
        val clean = name.trim()
        if (clean.isEmpty()) return
        scope.launch {
            repository.createBookShelf(clean, note, initialBook)
            uiState.update {
                it.copy(
                    statusBanner = if (initialBook != null) {
                        "Added '${initialBook.title}' to $clean"
                    } else {
                        "Created shelf '$clean'"
                    }
                )
            }
        }
    }

    fun createShelfAndAddBook(name: String, book: BookItem) {
        val clean = name.trim()
        if (clean.isEmpty()) return
        scope.launch {
            repository.createBookShelf(clean, "", book)
            uiState.update {
                it.copy(
                    bookShelfPickerBook = null,
                    statusBanner = "Added '${book.title}' to $clean"
                )
            }
        }
    }

    fun renameBookShelf(id: String, name: String, note: String = "") {
        val clean = name.trim()
        if (clean.isEmpty()) return
        scope.launch {
            repository.renameBookShelf(id, clean, note)
            uiState.update { it.copy(statusBanner = "Updated shelf '$clean'") }
        }
    }

    fun deleteBookShelf(id: String) {
        scope.launch {
            repository.deleteBookShelf(id)
            uiState.update { state ->
                state.copy(
                    selectedBookShelfId = if (state.selectedBookShelfId == id) null else state.selectedBookShelfId,
                    statusBanner = "Deleted shelf"
                )
            }
        }
    }

    fun toggleBookInShelf(shelfId: String, book: BookItem) {
        scope.launch {
            val added = repository.toggleBookInShelf(shelfId, book)
            uiState.update {
                it.copy(
                    statusBanner = if (added) {
                        "Added '${book.title}' to shelf"
                    } else {
                        "Removed '${book.title}' from shelf"
                    }
                )
            }
        }
    }

    fun removeBookFromShelf(shelfId: String, bookId: String) {
        scope.launch {
            repository.removeBookFromShelf(shelfId, bookId)
            uiState.update { it.copy(statusBanner = "Removed book from shelf") }
        }
    }

    fun moveBookInShelf(shelfId: String, fromIndex: Int, toIndex: Int) {
        scope.launch {
            repository.moveBookInShelf(shelfId, fromIndex, toIndex)
        }
    }

    fun lookupDictionaryWord(rawSelection: String) {
        val word = normalizeWordForLookup(rawSelection)
        dictionaryJob?.cancel()
        uiState.update {
            it.copy(
                dictionaryWord = word.ifBlank { rawSelection.trim() },
                dictionaryResult = null,
                isLoadingDictionary = true
            )
        }
        dictionaryJob = scope.launch {
            val res = dictionaryProvider.lookupWord(rawSelection)
            uiState.update {
                it.copy(dictionaryResult = res, isLoadingDictionary = false)
            }
        }
    }

    fun dismissDictionaryLookup() {
        dictionaryJob?.cancel()
        uiState.update {
            it.copy(dictionaryWord = null, dictionaryResult = null, isLoadingDictionary = false)
        }
    }

    fun listenToAudiobook(
        book: BookItem,
        chapterIndex: Int = 0,
        positionMs: Long = 0L,
        openDeckAfter: Boolean = true
    ) {
        if (book.mediaType != BookMediaType.AUDIOBOOK) return

        // Pause any active Shabeki music stream before switching audio engine to spoken-word chapters
        if (playback.value.isPlaying && playback.value.currentTrack?.sourceType != SourceType.AUDIOBOOK) {
            controller.pause()
        }

        uiState.update {
            it.copy(
                selectedBookForDetail = null,
                isLoadingBookForDetail = false,
                activeAudiobook = book,
                isAudiobookDeckExpanded = openDeckAfter,
                isPlatterExpanded = false,
                statusBanner = if (book.chapters.isEmpty()) "Loading chapters for '${book.title}'…" else null
            )
        }

        audiobookLoadJob?.cancel()
        audiobookLoadJob = scope.launch {
            val detailResult = if (book.chapters.isEmpty()) {
                resolveBookDetailsWithFallback(book)
            } else {
                BookDetailsResult(book)
            }
            val resolved = detailResult.book

            if (resolved.chapters.isEmpty()) {
                val detailMsg = detailResult.errorMessage?.takeIf { it.isNotBlank() }?.let { " $it" }.orEmpty()
                uiState.update {
                    it.copy(statusBanner = "No chapters found for '${resolved.title}'.$detailMsg")
                }
                return@launch
            }

            repository.upsertSavedBook(resolved)
            val safeIdx = chapterIndex.coerceIn(0, resolved.chapters.lastIndex)
            val chapterTracks = resolved.chapters.map { ch ->
                val uri = bookCacheManager.resolveChapterPlaybackUri(resolved, ch)
                Track(
                    id = "${resolved.id}_ch_${ch.index}",
                    title = ch.title,
                    artist = if (resolved.narrator.isNotBlank()) "${resolved.author}, read by ${resolved.narrator}" else resolved.author,
                    album = resolved.title,
                    catalogNumber = resolved.id,
                    sideCode = "CH.${(ch.index + 1).toString().padStart(2, '0')}",
                    durationMs = ch.durationMs,
                    sourceType = SourceType.AUDIOBOOK,
                    mediaUri = uri,
                    artworkUri = resolved.coverUri,
                    codecLabel = resolved.sourceFormat.ifBlank { "MP3" },
                    formatShort = "Ch. ${ch.index + 1}",
                    yearLabel = resolved.yearLabel.ifBlank { "LibriVox" },
                    linerNote = resolved.description
                )
            }

            lastSavedAudioChapterIdx = safeIdx
            lastSavedAudioProgressMs = positionMs
            uiState.update {
                it.copy(
                    activeAudiobook = resolved,
                    statusBanner = null
                )
            }
            repository.setLastOpenBookId(resolved.id)
            controller.playQueue(
                tracks = chapterTracks,
                startIndex = safeIdx,
                startPositionMs = positionMs.coerceAtLeast(0L),
                speedOverride = audiobookSpeed.value
            )
            saveAudiobookProgressInternal(resolved, safeIdx, positionMs.coerceAtLeast(0L), resolved.chapters[safeIdx].durationMs)
            val totalDur = resolved.totalDurationMs.coerceAtLeast(1L)
            val progFrac = ((safeIdx.toFloat() / resolved.chapters.size.coerceAtLeast(1)) +
                ((positionMs.toFloat() / resolved.chapters[safeIdx].durationMs.coerceAtLeast(1L)) / resolved.chapters.size.coerceAtLeast(1)))
                .coerceIn(0f, 1f)
            ShabekiWidgetProvider.updateBookState(
                appContext,
                resolved,
                BookProgress(
                    bookId = resolved.id,
                    chapterIndex = safeIdx,
                    positionMs = positionMs.coerceAtLeast(0L),
                    progressFraction = progFrac
                )
            )
        }
    }

    fun seekAudiobookRelative(deltaMs: Long) {
        controller.seekRelativeMs(deltaMs)
        val snap = playback.value
        val track = snap.currentTrack
        val book = uiState.value.activeAudiobook
        if (track?.sourceType == SourceType.AUDIOBOOK && book != null && track.catalogNumber == book.id) {
            saveAudiobookProgressInternal(book, extractChapterIndex(track, book), playbackPositionMs.value, snap.durationMs)
        }
    }

    fun selectAudiobookChapter(chapterIndex: Int) {
        val book = uiState.value.activeAudiobook ?: return
        listenToAudiobook(book = book, chapterIndex = chapterIndex, positionMs = 0L, openDeckAfter = true)
    }

    fun tryRecoverAudiobookPlayback(failedTrack: Track, originalError: String): Boolean {
        if (failedTrack.sourceType != SourceType.AUDIOBOOK) return false
        val book = uiState.value.activeAudiobook ?: return false
        if (failedTrack.catalogNumber != book.id) return false
        val hasArchiveRef = book.archiveId != null || book.id.startsWith("ab_") || book.id.startsWith("lv_")
        if (!hasArchiveRef) return false
        val chIdx = extractChapterIndex(failedTrack, book)
        val attemptKey = "${book.id}:$chIdx"
        if (lastRecoveryAttemptKey == attemptKey) return false
        lastRecoveryAttemptKey = attemptKey

        scope.launch {
            val refreshed = resolveBookDetailsWithFallback(book.copy(chapters = emptyList())).book
            val repaired = if (refreshed.chapters.isNotEmpty() &&
                refreshed.chapters.getOrNull(chIdx)?.streamUrl != book.chapters.getOrNull(chIdx)?.streamUrl
            ) {
                refreshed
            } else {
                val archiveId = book.archiveId ?: book.id.removePrefix("ab_").takeIf { book.id.startsWith("ab_") }
                if (archiveId != null) {
                    val rewritten = book.chapters.map { ch ->
                        val fallbackUrl = ArchiveBooksProvider.canonicalPermalinkUrl(archiveId, ch.streamUrl)
                        if (fallbackUrl != null) ch.copy(streamUrl = fallbackUrl) else ch
                    }
                    book.copy(chapters = rewritten, downloadUrl = rewritten.firstOrNull()?.streamUrl ?: book.downloadUrl)
                } else {
                    book
                }
            }
            if (repaired.chapters != book.chapters && repaired.chapters.isNotEmpty()) {
                controller.clearPlaybackError()
                listenToAudiobook(
                    book = repaired,
                    chapterIndex = chIdx,
                    positionMs = playbackPositionMs.value,
                    openDeckAfter = uiState.value.isAudiobookDeckExpanded
                )
            } else {
                uiState.update { it.copy(statusBanner = originalError) }
            }
        }
        return true
    }

    private fun extractChapterIndex(track: Track, book: BookItem): Int {
        val fromSuffix = track.id.substringAfterLast("_ch_", "").toIntOrNull()
        if (fromSuffix != null && fromSuffix in book.chapters.indices) return fromSuffix
        val byMatch = book.chapters.indexOfFirst { "${book.id}_ch_${it.index}" == track.id }
        return if (byMatch >= 0) byMatch else 0
    }

    private fun saveAudiobookProgressInternal(
        book: BookItem,
        chapterIndex: Int,
        positionMs: Long,
        currentDurationMs: Long
    ) {
        val safeIdx = if (book.chapters.isNotEmpty()) chapterIndex.coerceIn(0, book.chapters.lastIndex) else chapterIndex.coerceAtLeast(0)
        val chDur = currentDurationMs.takeIf { it > 0L }
            ?: book.chapters.getOrNull(safeIdx)?.durationMs
            ?: 300_000L
        val safePos = positionMs.coerceIn(0L, chDur)
        val totalDur = book.totalDurationMs.takeIf { it > 0L }
            ?: book.chapters.sumOf { it.durationMs }.takeIf { it > 0L }
        val fraction = if (totalDur != null && book.chapters.isNotEmpty()) {
            val completedBefore = book.chapters.take(safeIdx).sumOf { it.durationMs }
            ((completedBefore + safePos).toFloat() / totalDur.toFloat()).coerceIn(0.01f, 1f)
        } else {
            0.01f
        }
        lastSavedAudioChapterIdx = safeIdx
        lastSavedAudioProgressMs = safePos
        scope.launch {
            repository.upsertBookProgress(
                BookProgress(
                    bookId = book.id,
                    chapterIndex = safeIdx,
                    scrollOffset = 0,
                    positionMs = safePos,
                    progressFraction = fraction,
                    updatedAtMs = System.currentTimeMillis()
                )
            )
        }
    }

    fun startReadAloudFromPage(chapterIndex: Int, itemIndex: Int, charOffset: Int) {
        val state = uiState.value
        val book = state.activeReadingBook ?: return
        val chapters = state.activeReaderChapters
        if (chapters.isEmpty()) return
        readAloudEngine.startFrom(
            book = book,
            chapters = chapters,
            startPosition = ReadingPosition(chapterIndex, itemIndex, charOffset)
        )
    }
}
