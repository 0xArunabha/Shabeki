package com.kissa.player.ui

import android.content.Context
import android.net.Uri
import com.kissa.player.audio.KissaController
import com.kissa.player.audio.ReadAloudEngine
import com.kissa.player.data.KissaRepository
import com.kissa.player.widget.ShabekiWidgetProvider
import com.kissa.player.data.model.BookEdition
import com.kissa.player.data.model.BookItem
import com.kissa.player.data.model.BookLanguageFilter
import com.kissa.player.data.model.BookMediaType
import com.kissa.player.data.model.BookProgress
import com.kissa.player.data.model.DostoyCatalogFilter
import com.kissa.player.data.model.DostoyDestination
import com.kissa.player.data.model.PlaybackSnapshot
import com.kissa.player.data.model.ReadingPosition
import com.kissa.player.data.model.ShabekiRoom
import com.kissa.player.data.model.SourceType
import com.kissa.player.data.model.Track
import com.kissa.player.data.source.ArchiveBooksProvider
import com.kissa.player.data.source.BookCacheManager
import com.kissa.player.data.source.BookMergeEngine
import com.kissa.player.data.source.BookSearchPage
import com.kissa.player.data.source.BookSearchRequest
import com.kissa.player.data.source.BookSourceProvider
import com.kissa.player.data.source.DictionaryProvider
import com.kissa.player.data.source.GutendexProvider
import com.kissa.player.data.source.LibriVoxProvider
import com.kissa.player.data.source.ModernBooksProvider
import com.kissa.player.data.source.OpdsBooksProvider
import com.kissa.player.data.source.formatBatchImportSummary
import com.kissa.player.ui.reader.ReaderSelection
import com.kissa.player.ui.reader.normalizeWordForLookup
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

internal class KissaBooksCoordinator(
    private val appContext: Context,
    private val scope: CoroutineScope,
    private val uiState: MutableStateFlow<KissaUiState>,
    private val offlineBookIds: MutableStateFlow<Set<String>>,
    private val repository: KissaRepository,
    private val controller: KissaController,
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
    private val playbackPositionMs: StateFlow<Long>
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
    private var dictionaryJob: Job? = null
    private var lastSavedAudioProgressMs: Long = 0L
    private var lastSavedAudioChapterIdx: Int = -1

    private var rawSearchItems: MutableList<BookItem> = mutableListOf()
    private var nextPageBySource: MutableMap<String, Int?> = mutableMapOf()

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

    fun refreshOfflineBookSet(books: List<BookItem> = savedBooks.value) {
        val offIds = books.filter { bookCacheManager.isBookDownloadedOffline(it) }.mapTo(HashSet()) { it.id }
        offlineBookIds.value = offIds
        uiState.update { it.copy(cachedBooksBytes = bookCacheManager.totalCachedBytes()) }
    }

    fun refreshFeaturedBooks() {
        scope.launch {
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
                delay(480L)
                searchBooks()
            }
        } else {
            rawSearchItems.clear()
            nextPageBySource.clear()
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

    fun searchBooks(query: String = uiState.value.bookSearchQuery) {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return
        bookSearchJob?.cancel()
        rawSearchItems.clear()
        nextPageBySource.clear()

        val activeFilter = uiState.value.bookSearchFilter
        val activeLanguage = uiState.value.bookSearchLanguage
        uiState.update {
            it.copy(
                bookSearchQuery = query,
                isSearchingBooks = true,
                isLoadingMoreBooks = false,
                bookSearchHasMore = false,
                bookSearchErrors = emptyList()
            )
        }

        val providers = selectProvidersForFilter(activeFilter)
        bookSearchJob = scope.launch {
            coroutineScope {
                val pages = providers.map { provider ->
                    async {
                        provider.search(
                            BookSearchRequest(
                                query = trimmed,
                                filter = activeFilter,
                                language = activeLanguage,
                                page = 1,
                                pageSize = 24
                            )
                        )
                    }
                }.awaitAll()
                applyFetchedPages(pages, append = false, filter = activeFilter, language = activeLanguage)
            }
        }
    }

    fun loadMoreBooks() {
        val trimmed = uiState.value.bookSearchQuery.trim()
        if (trimmed.isEmpty() || uiState.value.isSearchingBooks || uiState.value.isLoadingMoreBooks) return
        val activeFilter = uiState.value.bookSearchFilter
        val activeLanguage = uiState.value.bookSearchLanguage
        val providersWithMore = selectProvidersForFilter(activeFilter).filter { provider ->
            (nextPageBySource[provider.sourceId] ?: 0) > 1
        }
        if (providersWithMore.isEmpty()) {
            uiState.update { it.copy(bookSearchHasMore = false) }
            return
        }

        uiState.update { it.copy(isLoadingMoreBooks = true) }
        bookSearchJob = scope.launch {
            coroutineScope {
                val pages = providersWithMore.map { provider ->
                    val nextPage = nextPageBySource[provider.sourceId] ?: 2
                    async {
                        provider.search(
                            BookSearchRequest(
                                query = trimmed,
                                filter = activeFilter,
                                language = activeLanguage,
                                page = nextPage,
                                pageSize = 24
                            )
                        )
                    }
                }.awaitAll()
                applyFetchedPages(pages, append = true, filter = activeFilter, language = activeLanguage)
            }
        }
    }

    private fun applyFetchedPages(
        pages: List<BookSearchPage>,
        append: Boolean,
        filter: DostoyCatalogFilter,
        language: BookLanguageFilter
    ) {
        val freshItems = pages.flatMap { it.items }.map(::hydrateWithSavedBook)
        if (append) {
            val seenIds = rawSearchItems.mapTo(HashSet()) { it.id }
            freshItems.forEach { item ->
                if (seenIds.add(item.id)) rawSearchItems.add(item)
            }
        } else {
            rawSearchItems = freshItems.toMutableList()
        }

        pages.forEach { p ->
            nextPageBySource[p.sourceId] = if (p.hasMore) p.nextPage else null
        }

        val merged = BookMergeEngine.mergeAndFilter(
            items = rawSearchItems,
            filter = filter,
            languageFilter = language
        ).map(::hydrateWithSavedBook)

        val playable = merged.filter { it.hasInAppContent }
        val previews = merged.filter { !it.hasInAppContent }
        val errors = pages.mapNotNull { it.errorMessage?.takeIf(String::isNotBlank) }.distinct()
        val hasMore = nextPageBySource.values.any { it != null }

        uiState.update {
            it.copy(
                bookSearchResults = playable,
                modernSearchResults = previews,
                isSearchingBooks = false,
                isLoadingMoreBooks = false,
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
        searchBooks(topicQuery)
    }

    private fun hydrateWithSavedBook(book: BookItem): BookItem {
        val saved = savedBooks.value.firstOrNull { it.id == book.id } ?: return book
        val withSaved = if (!saved.localFilePath.isNullOrBlank() || saved.chapters.isNotEmpty()) {
            saved.copy(
                editions = if (saved.editions.isNotEmpty()) saved.editions else book.editions,
                sourceId = saved.sourceId.ifBlank { book.sourceId },
                sourceName = saved.sourceName.ifBlank { book.sourceName }
            )
        } else {
            book
        }
        return withSaved
    }

    fun openBookDetail(book: BookItem) {
        bookDetailJob?.cancel()
        val hydrated = hydrateWithSavedBook(book)
        val provider = resolveProviderForBook(hydrated)
        val needsArchiveDetails = hydrated.archiveId != null && (
            (hydrated.mediaType == BookMediaType.AUDIOBOOK && hydrated.chapters.isEmpty()) ||
                (hydrated.mediaType == BookMediaType.EBOOK && hydrated.downloadUrl.isNullOrBlank() && hydrated.localFilePath.isNullOrBlank())
            )
        val needsLibriVoxDetails = hydrated.sourceId == LibriVoxProvider.SOURCE_ID &&
            hydrated.mediaType == BookMediaType.AUDIOBOOK &&
            hydrated.chapters.isEmpty()
        val needsModernDetails = hydrated.archiveId == null &&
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
                val res = provider.loadDetails(hydrated)
                val mergedBack = res.book.copy(
                    editions = if (hydrated.editions.isNotEmpty() && res.book.editions.size <= hydrated.editions.size) {
                        hydrated.editions
                    } else {
                        res.book.editions
                    }
                )
                uiState.update { state ->
                    val errBanner = if (res.errorMessage != null && state.statusBanner == null) res.errorMessage else state.statusBanner
                    if (state.selectedBookForDetail?.id == book.id) {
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

    private fun resolveProviderForBook(book: BookItem): BookSourceProvider? = when {
        book.sourceId == LibriVoxProvider.SOURCE_ID || book.id.startsWith("lv_") -> librivoxProvider
        book.archiveId != null -> archiveBooksProvider
        book.sourceId == GutendexProvider.SOURCE_ID || book.id.startsWith("gut_") -> gutendexProvider
        book.sourceId == OpdsBooksProvider.SOURCE_ID || book.id.startsWith("opds_") -> opdsProvider
        book.sourceId == ModernBooksProvider.SOURCE_ID || book.id.startsWith("ol_") -> modernBooksProvider
        else -> null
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
                        it.copy(statusBanner = "Preview-only edition — open online or attach your EPUB/audio.")
                    }
                    return@launch
                }
                val resolvedBook = resolveBookIfNeeded(book)
                if (savedBooks.value.none { it.id == resolvedBook.id }) {
                    repository.upsertSavedBook(resolvedBook)
                }
                uiState.update { it.copy(statusBanner = "Downloading '${resolvedBook.title}' for offline...") }
                val result = bookCacheManager.downloadBookOffline(resolvedBook)
                result.onSuccess { localPath ->
                    repository.updateSavedBookLocalPath(resolvedBook.id, localPath)
                    offlineBookIds.update { ids -> ids + resolvedBook.id }
                    uiState.update { state ->
                        val cur = state.selectedBookForDetail
                        state.copy(
                            selectedBookForDetail = if (cur?.id == resolvedBook.id) resolvedBook.copy(localFilePath = localPath) else cur,
                            statusBanner = "Offline ready · '${resolvedBook.title}'",
                            cachedBooksBytes = bookCacheManager.totalCachedBytes()
                        )
                    }
                }.onFailure { err ->
                    uiState.update {
                        it.copy(statusBanner = "Download failed: ${err.message ?: "Unknown error"}")
                    }
                }
            }
        }
    }

    private suspend fun resolveBookIfNeeded(book: BookItem): BookItem {
        val provider = resolveProviderForBook(book) ?: return book
        val needs = (book.mediaType == BookMediaType.AUDIOBOOK && book.chapters.isEmpty()) ||
            (book.mediaType == BookMediaType.EBOOK && book.downloadUrl.isNullOrBlank() && book.localFilePath.isNullOrBlank())
        return if (needs) provider.loadDetails(book).book else book
    }

    fun clearBookCache() {
        bookCacheManager.clearAllCachedBooks()
        offlineBookIds.value = emptySet()
        uiState.update {
            it.copy(
                cachedBooksBytes = 0L,
                statusBanner = "Cleared all offline books and audiobook chapters"
            )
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
                commitAttachedBook(attached, "Attached ${attached.sourceFormat} to '${attached.title}'")
            } else {
                uiState.update { it.copy(statusBanner = "Unsupported file — pick a valid .epub or .txt") }
            }
        }
    }

    fun attachLocalAudioToBook(book: BookItem, files: List<Pair<Uri, String?>>) {
        scope.launch {
            val attached = bookCacheManager.attachLocalAudioToBook(book, files)
            if (attached != null) {
                commitAttachedBook(
                    attached,
                    "Attached ${attached.chapters.size} audio chapter(s) to '${attached.title}'"
                )
            } else {
                uiState.update { it.copy(statusBanner = "Unsupported audio — pick .mp3, .m4b, .m4a, .ogg, or .flac") }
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

    fun openEbookInReader(book: BookItem) {
        val hydrated = hydrateWithSavedBook(book)
        if (hydrated.mediaType != BookMediaType.EBOOK) return
        if (!hydrated.hasInAppContent) {
            openBookDetail(hydrated)
            return
        }
        openReaderJob?.cancel()
        val savedProg = bookProgressMap.value[hydrated.id]
        val isFirstOpen = savedProg == null
        val initialChapter = savedProg?.chapterIndex?.coerceAtLeast(0) ?: 0
        val initialScroll = savedProg?.scrollOffset?.coerceAtLeast(0) ?: 0

        uiState.update {
            it.copy(
                selectedBookForDetail = null,
                isLoadingBookForDetail = false,
                activeReadingBook = hydrated,
                activeReaderChapters = emptyList(),
                activeReaderChapterIndex = initialChapter,
                activeReaderScrollOffset = initialScroll,
                activeReaderCharOffset = 0,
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
                    val exact = repository.exactReaderPosition(updatedBook.id)
                    val char = if (exact != null && exact.chapter == safeChIdx && exact.item == item) {
                        exact.charOffset
                    } else {
                        0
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
                    statusBanner = if (exists) "Removed bookmark" else "Bookmarked · $chapterTitle"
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

    fun deleteHighlight(highlightId: Long) {
        scope.launch {
            repository.deleteHighlight(highlightId)
            uiState.update { it.copy(statusBanner = "Removed highlight") }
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
                statusBanner = if (book.chapters.isEmpty()) "Loading chapters for '${book.title}'..." else null
            )
        }

        scope.launch {
            val resolved = resolveBookIfNeeded(book)

            if (resolved.chapters.isEmpty()) {
                uiState.update {
                    it.copy(statusBanner = "No playable audio chapters found for '${resolved.title}'")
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
                    artist = if (resolved.narrator.isNotBlank()) "${resolved.author} · Read by ${resolved.narrator}" else resolved.author,
                    album = resolved.title,
                    catalogNumber = resolved.id,
                    sideCode = "CH.${(ch.index + 1).toString().padStart(2, '0')}",
                    durationMs = ch.durationMs,
                    sourceType = SourceType.AUDIOBOOK,
                    mediaUri = uri,
                    artworkUri = resolved.coverUri,
                    codecLabel = resolved.sourceFormat.ifBlank { "MP3" },
                    formatShort = "CH.${ch.index + 1}",
                    yearLabel = resolved.yearLabel.ifBlank { "LIBRIVOX" },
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
