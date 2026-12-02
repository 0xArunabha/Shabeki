package com.kissa.player.ui

import android.net.Uri
import com.kissa.player.audio.KissaController
import com.kissa.player.audio.ReadAloudEngine
import com.kissa.player.data.KissaRepository
import com.kissa.player.data.model.BookItem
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
import com.kissa.player.data.source.DictionaryProvider
import com.kissa.player.data.source.ModernBooksProvider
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
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

internal class KissaBooksCoordinator(
    private val scope: CoroutineScope,
    private val uiState: MutableStateFlow<KissaUiState>,
    private val offlineBookIds: MutableStateFlow<Set<String>>,
    private val repository: KissaRepository,
    private val controller: KissaController,
    private val archiveBooksProvider: ArchiveBooksProvider,
    private val modernBooksProvider: ModernBooksProvider,
    private val dictionaryProvider: DictionaryProvider,
    private val bookCacheManager: BookCacheManager,
    private val readAloudEngine: ReadAloudEngine,
    private val savedBooks: StateFlow<List<BookItem>>,
    private val bookProgressMap: StateFlow<Map<String, BookProgress>>,
    private val audiobookSpeed: StateFlow<Float>,
    private val playback: StateFlow<PlaybackSnapshot>,
    private val playbackPositionMs: StateFlow<Long>
) {
    private var bookSearchJob: Job? = null
    private var bookDetailJob: Job? = null
    private var openReaderJob: Job? = null
    private var dictionaryJob: Job? = null
    private var lastSavedAudioProgressMs: Long = 0L
    private var lastSavedAudioChapterIdx: Int = -1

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
            uiState.update {
                it.copy(
                    bookSearchResults = emptyList(),
                    modernSearchResults = emptyList(),
                    isSearchingBooks = false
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

    fun searchBooks(query: String = uiState.value.bookSearchQuery) {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return
        bookSearchJob?.cancel()
        uiState.update { it.copy(bookSearchQuery = query, isSearchingBooks = true) }
        val activeFilter = uiState.value.bookSearchFilter
        bookSearchJob = scope.launch {
            coroutineScope {
                val (playableRaw, modernRaw) = when (activeFilter) {
                    DostoyCatalogFilter.ALL -> {
                        val archiveJob = async { archiveBooksProvider.searchBooks(trimmed, DostoyCatalogFilter.ALL) }
                        val modernJob = async { modernBooksProvider.searchModernBooks(trimmed) }
                        val archiveList = archiveJob.await()
                        val modernList = modernJob.await().map(::hydrateWithSavedBook)
                        val openModern = modernList.filter { it.hasInAppContent }
                        val previewModern = modernList.filter { !it.hasInAppContent }
                        (archiveList + openModern) to previewModern
                    }
                    DostoyCatalogFilter.AUDIOBOOK -> {
                        archiveBooksProvider.searchBooks(trimmed, DostoyCatalogFilter.AUDIOBOOK) to emptyList()
                    }
                    DostoyCatalogFilter.EBOOK -> {
                        val archiveList = archiveBooksProvider.searchBooks(trimmed, DostoyCatalogFilter.EBOOK)
                        val openModern = modernBooksProvider.searchOpenModernBooks(trimmed).map(::hydrateWithSavedBook)
                        (archiveList + openModern) to emptyList()
                    }
                    DostoyCatalogFilter.MODERN -> {
                        val modernList = modernBooksProvider.searchModernBooks(trimmed).map(::hydrateWithSavedBook)
                        val openModern = modernList.filter { it.hasInAppContent }
                        val previewModern = modernList.filter { !it.hasInAppContent }
                        openModern to previewModern
                    }
                }
                val playable = playableRaw.map(::hydrateWithSavedBook).distinctBy { it.id }
                val playableIds = playable.mapTo(HashSet()) { it.id }
                val modernCatalog = modernRaw.distinctBy { it.id }.filter { it.id !in playableIds }
                uiState.update {
                    it.copy(
                        bookSearchResults = playable,
                        modernSearchResults = modernCatalog,
                        isSearchingBooks = false
                    )
                }
            }
        }
    }

    fun searchBooksQuickTopic(
        topicQuery: String,
        filter: DostoyCatalogFilter = DostoyCatalogFilter.ALL
    ) {
        uiState.update { it.copy(bookSearchQuery = topicQuery, bookSearchFilter = filter) }
        searchBooks(topicQuery)
    }

    private fun hydrateWithSavedBook(book: BookItem): BookItem {
        val saved = savedBooks.value.firstOrNull { it.id == book.id } ?: return book
        return if (!saved.localFilePath.isNullOrBlank() || saved.chapters.isNotEmpty()) saved else book
    }

    fun openBookDetail(book: BookItem) {
        bookDetailJob?.cancel()
        val hydrated = hydrateWithSavedBook(book)
        val needsArchiveDetails = hydrated.archiveId != null && (
            (hydrated.mediaType == BookMediaType.AUDIOBOOK && hydrated.chapters.isEmpty()) ||
                (hydrated.mediaType == BookMediaType.EBOOK && hydrated.downloadUrl.isNullOrBlank() && hydrated.localFilePath.isNullOrBlank())
            )
        val needsModernDetails = hydrated.archiveId == null &&
            ModernBooksProvider.extractWorkKey(hydrated.externalUrl) != null &&
            hydrated.description.length < 180
        uiState.update {
            it.copy(
                selectedBookForDetail = hydrated,
                isLoadingBookForDetail = needsArchiveDetails || needsModernDetails
            )
        }
        if (needsArchiveDetails || needsModernDetails) {
            bookDetailJob = scope.launch {
                val enriched = if (needsArchiveDetails) {
                    archiveBooksProvider.loadItemDetails(hydrated)
                } else {
                    modernBooksProvider.loadModernBookDetails(hydrated)
                }
                uiState.update { state ->
                    if (state.selectedBookForDetail?.id == book.id) {
                        state.copy(selectedBookForDetail = enriched, isLoadingBookForDetail = false)
                    } else {
                        state.copy(isLoadingBookForDetail = false)
                    }
                }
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
                        it.copy(statusBanner = "Preview-only edition — open online or attach your EPUB/audio.")
                    }
                    return@launch
                }
                val resolvedBook = if (book.archiveId != null &&
                    ((book.mediaType == BookMediaType.AUDIOBOOK && book.chapters.isEmpty()) ||
                        (book.mediaType == BookMediaType.EBOOK && book.downloadUrl.isNullOrBlank() && book.localFilePath.isNullOrBlank()))
                ) {
                    archiveBooksProvider.loadItemDetails(book)
                } else {
                    book
                }
                if (savedBooks.value.none { it.id == resolvedBook.id }) {
                    repository.upsertSavedBook(resolvedBook)
                }
                uiState.update { it.copy(statusBanner = "Downloading '${resolvedBook.title}' for offline...") }
                val result = bookCacheManager.downloadBookOffline(resolvedBook)
                result.onSuccess { localPath ->
                    repository.updateSavedBookLocalPath(resolvedBook.id, localPath)
                    offlineBookIds.update { ids -> ids + resolvedBook.id }
                    uiState.update {
                        it.copy(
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
                val resolved = if (book.archiveId != null && book.downloadUrl.isNullOrBlank() && book.localFilePath.isNullOrBlank()) {
                    archiveBooksProvider.loadItemDetails(book)
                } else {
                    book
                }
                val parsed = bookCacheManager.parseEbookContent(resolved)
                val extractedCoverUri = if (resolved.coverUri.isNullOrBlank() && !parsed.coverImagePath.isNullOrBlank()) {
                    Uri.fromFile(File(parsed.coverImagePath)).toString()
                } else {
                    resolved.coverUri
                }
                val updatedBook = resolved.copy(
                    coverUri = extractedCoverUri,
                    chapterCount = parsed.chapters.size.coerceAtLeast(1)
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
                            readerError = "This Archive edition does not contain extractable EPUB or text chapters."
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
            repository.upsertBookProgress(
                BookProgress(
                    bookId = book.id,
                    chapterIndex = safeCh,
                    scrollOffset = item,
                    positionMs = 0L,
                    progressFraction = overall,
                    isFinished = atEndOfBook,
                    totalWords = totalWords,
                    updatedAtMs = System.currentTimeMillis()
                )
            )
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
            uiState.update {
                it.copy(statusBanner = if (finished) "Marked '${book.title}' as finished" else "Marked '${book.title}' as unfinished")
            }
        }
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
            val resolved = if (book.chapters.isEmpty() && book.archiveId != null) {
                archiveBooksProvider.loadItemDetails(book)
            } else {
                book
            }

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
            controller.playQueue(
                tracks = chapterTracks,
                startIndex = safeIdx,
                startPositionMs = positionMs.coerceAtLeast(0L),
                speedOverride = audiobookSpeed.value
            )
            saveAudiobookProgressInternal(resolved, safeIdx, positionMs.coerceAtLeast(0L), resolved.chapters[safeIdx].durationMs)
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
