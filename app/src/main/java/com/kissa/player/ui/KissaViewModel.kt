package com.kissa.player.ui

import android.app.Application
import androidx.compose.ui.graphics.Color
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.kissa.player.KissaApplication
import com.kissa.player.data.db.BookBookmarkEntity
import com.kissa.player.data.db.BookHighlightEntity
import com.kissa.player.data.source.DictionaryResult
import com.kissa.player.data.source.ModernBooksProvider
import com.kissa.player.ui.reader.ReaderSelection
import com.kissa.player.ui.reader.normalizeWordForLookup
import com.kissa.player.data.model.AcousticsState
import com.kissa.player.data.model.AlbumCrate
import com.kissa.player.data.model.BookChapter
import com.kissa.player.data.model.BookItem
import com.kissa.player.data.model.BookMediaType
import com.kissa.player.data.model.BookProgress
import com.kissa.player.data.model.CacheSummary
import com.kissa.player.data.model.CachedTrackInfo
import com.kissa.player.data.model.CrateFilter
import com.kissa.player.data.model.CrateSort
import com.kissa.player.data.model.CrateViewMode
import com.kissa.player.data.model.DailyReadingStat
import com.kissa.player.data.model.DostoyCatalogFilter
import com.kissa.player.data.model.DostoyDestination
import com.kissa.player.data.model.KissaPlaylist
import com.kissa.player.data.model.ListeningLogEntry
import com.kissa.player.data.model.LyricLine
import com.kissa.player.data.model.MainDestination
import com.kissa.player.data.model.PlaybackSnapshot
import com.kissa.player.data.model.PlatterDeckMode
import com.kissa.player.data.model.ReaderPrefs
import com.kissa.player.data.model.ReaderSurfaceTheme
import com.kissa.player.data.model.ReadingPosition
import com.kissa.player.data.model.SabekiRoom
import com.kissa.player.data.model.SearchCatalogSource
import com.kissa.player.data.model.SettingsSection
import com.kissa.player.data.model.SleepTimerOption
import com.kissa.player.data.model.SourceType
import com.kissa.player.data.model.SurfaceMode
import com.kissa.player.data.model.Track
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChangedBy
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class KissaUiState(
    val activeRoom: SabekiRoom = SabekiRoom.MUSIC,
    val currentTab: MainDestination = MainDestination.LOUNGE,
    val dostoyTab: DostoyDestination = DostoyDestination.DESK,
    val isPlatterExpanded: Boolean = false,
    val isSettingsOpen: Boolean = false,
    val settingsSection: SettingsSection = SettingsSection.OVERVIEW,
    val deckMode: PlatterDeckMode = PlatterDeckMode.SLEEVE,
    val crates: List<AlbumCrate> = emptyList(),
    val allTracks: List<Track> = emptyList(),
    val localTrackCount: Int = 0,
    val ytmTrackCount: Int = 0,
    val hiResTrackCount: Int = 0,
    val selectedCrateId: String = "",
    val crateFilter: CrateFilter = CrateFilter.ALL,
    val crateViewMode: CrateViewMode = CrateViewMode.SONGS,
    val crateSort: CrateSort = CrateSort.FILED,
    val librarySearchQuery: String = "",
    val discoverQuery: String = "",
    val searchSourceTab: SearchCatalogSource = SearchCatalogSource.ALL,
    val ytmResults: List<Track> = emptyList(),
    val archiveOrgResults: List<Track> = emptyList(),
    val radioStations: List<Track> = emptyList(),
    val featuredHiResTracks: List<Track> = emptyList(),
    val isLoadingFeaturedHiRes: Boolean = false,
    val isSearchingYtm: Boolean = false,
    val isSearchingArchiveOrg: Boolean = false,
    val hasAudioPermission: Boolean = false,
    val lyrics: List<LyricLine> = emptyList(),
    val isLoadingLyrics: Boolean = false,
    val lyricOffsetMs: Long = 0L,
    val showLinerNotesSheet: Boolean = false,
    val linerNotesTab: Int = 0,
    val albumSeedColor: Color? = null,
    val statusBanner: String? = null,
    val favoriteIds: Set<String> = emptySet(),
    val playlists: List<KissaPlaylist> = emptyList(),
    val cachedVideoIds: Set<String> = emptySet(),
    val downloadingVideoIds: Set<String> = emptySet(),
    val cachedTracks: List<CachedTrackInfo> = emptyList(),
    val playlistSyncProgress: Map<String, Pair<Int, Int>> = emptyMap(),
    val cacheSummary: CacheSummary = CacheSummary(),
    val crossfadeSeconds: Int = 0,
    val playlistPickerTrack: Track? = null,
    // Dostoy reading room state
    val modernEssentialBooks: List<BookItem> = emptyList(),
    val featuredAudiobooks: List<BookItem> = emptyList(),
    val featuredEbooks: List<BookItem> = emptyList(),
    val isLoadingFeaturedBooks: Boolean = false,
    val bookSearchQuery: String = "",
    val bookSearchFilter: DostoyCatalogFilter = DostoyCatalogFilter.ALL,
    val bookSearchResults: List<BookItem> = emptyList(),
    val modernSearchResults: List<BookItem> = emptyList(),
    val isSearchingBooks: Boolean = false,
    val selectedBookForDetail: BookItem? = null,
    val isLoadingBookForDetail: Boolean = false,
    val cachedBooksBytes: Long = 0L,
    // Stage 4: E-Book Reader
    val activeReadingBook: BookItem? = null,
    val activeReaderChapters: List<BookChapter> = emptyList(),
    val activeReaderTotalWords: Int = 0,
    val activeReaderChapterIndex: Int = 0,
    val activeReaderScrollOffset: Int = 0,
    val activeReaderCharOffset: Int = 0,
    val showCoverTitlePage: Boolean = false,
    val isLoadingBookContent: Boolean = false,
    val readerError: String? = null,
    val dictionaryWord: String? = null,
    val dictionaryResult: DictionaryResult? = null,
    val isLoadingDictionary: Boolean = false,
    // Stage 5: Audiobook Player
    val activeAudiobook: BookItem? = null,
    val isAudiobookDeckExpanded: Boolean = false
)

class KissaViewModel(application: Application) : AndroidViewModel(application) {

    private val container = (application as KissaApplication).container
    private val repository = container.repository
    private val controller = container.controller
    private val acousticsEngine = container.acousticsEngine
    private val lyricsRepository = container.lyricsRepository
    private val ytmCacheManager = container.ytmCacheManager
    private val archiveBooksProvider = container.archiveBooksProvider
    private val modernBooksProvider = container.modernBooksProvider
    private val dictionaryProvider = container.dictionaryProvider
    private val bookCacheManager = container.bookCacheManager
    private val readAloudEngine = container.readAloudEngine

    private val _uiState = MutableStateFlow(KissaUiState())
    val uiState: StateFlow<KissaUiState> = _uiState.asStateFlow()

    val playback: StateFlow<PlaybackSnapshot> = controller.snapshot
    val playbackPositionMs: StateFlow<Long> = controller.positionMs
    val sleepTimerOption: StateFlow<SleepTimerOption> = controller.sleepTimerOption
    val sleepRemainingSec: StateFlow<Int?> = controller.sleepRemainingSec
    val readAloudState: StateFlow<com.kissa.player.audio.ReadAloudState> = readAloudEngine.state
    val acoustics: StateFlow<AcousticsState> = acousticsEngine.state
    val surfaceMode: StateFlow<SurfaceMode> = repository.surfaceModeFlow.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        SurfaceMode.DAYLIGHT_STONE
    )
    val listeningLogs: StateFlow<List<ListeningLogEntry>> = repository.listeningLogsFlow.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        emptyList()
    )
    val savedBooks: StateFlow<List<BookItem>> = repository.savedBooksFlow.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        emptyList()
    )
    val bookProgressMap: StateFlow<Map<String, BookProgress>> = repository.bookProgressFlow.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        emptyMap()
    )
    private val _offlineBookIds = MutableStateFlow<Set<String>>(emptySet())
    val offlineBookIds: StateFlow<Set<String>> = _offlineBookIds.asStateFlow()
    val downloadingBookIds: StateFlow<Set<String>> = bookCacheManager.downloadingBookIds

    @OptIn(ExperimentalCoroutinesApi::class)
    val activeBookBookmarks: StateFlow<List<BookBookmarkEntity>> = _uiState
        .map { it.activeReadingBook?.id ?: it.activeAudiobook?.id }
        .distinctUntilChangedBy { it }
        .flatMapLatest { bookId ->
            if (bookId.isNullOrBlank()) flowOf(emptyList())
            else repository.observeBookmarksForBook(bookId)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    @OptIn(ExperimentalCoroutinesApi::class)
    val activeBookHighlights: StateFlow<List<BookHighlightEntity>> = _uiState
        .map { it.activeReadingBook?.id }
        .distinctUntilChangedBy { it }
        .flatMapLatest { bookId ->
            if (bookId.isNullOrBlank()) flowOf(emptyList())
            else repository.observeHighlightsForBook(bookId)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val readerTheme: StateFlow<ReaderSurfaceTheme> = repository.readerThemeFlow.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        ReaderSurfaceTheme.PAPER
    )
    val readerFontSizeSp: StateFlow<Int> = repository.readerFontSizeFlow.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        18
    )
    val readerPrefs: StateFlow<ReaderPrefs> = repository.readerPrefsFlow.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        ReaderPrefs()
    )
    val audiobookSpeed: StateFlow<Float> = repository.audiobookSpeedFlow.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        1.0f
    )
    val measuredWpm: StateFlow<Int> = repository.measuredWpmFlow.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        220
    )
    val dailyReadingStats: StateFlow<List<DailyReadingStat>> = repository.dailyReadingStatsFlow.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        emptyList()
    )

    private val rescanTrigger = MutableStateFlow(0)
    private var lastLoggedTrackId: String? = null
    private var ytmSearchJob: Job? = null
    private var bookSearchJob: Job? = null
    private var bookDetailJob: Job? = null
    private var openReaderJob: Job? = null
    private var dictionaryJob: Job? = null
    private var lastSavedAudioProgressMs: Long = 0L
    private var lastSavedAudioChapterIdx: Int = -1

    init {
        controller.connect()
        acousticsEngine.refreshOutputDevice()

        controller.onTrackStarted = { track ->
            onActiveTrackChanged(track)
        }
        readAloudEngine.onPositionUpdated = { bookId, pos ->
            _uiState.update { state ->
                if (state.activeReadingBook?.id == bookId) {
                    state.copy(
                        activeReaderChapterIndex = pos.chapter.coerceIn(0, (state.activeReaderChapters.size - 1).coerceAtLeast(0)),
                        activeReaderScrollOffset = pos.item,
                        activeReaderCharOffset = pos.charOffset
                    )
                } else state
            }
        }

        _uiState.update {
            it.copy(
                radioStations = com.kissa.player.data.source.LosslessRadioProvider.BUILTIN_STATIONS,
                isLoadingFeaturedHiRes = true
            )
        }

        viewModelScope.launch {
            val featured = repository.archiveOrgProvider.loadFeaturedHiResPressings()
            _uiState.update {
                it.copy(
                    featuredHiResTracks = featured,
                    isLoadingFeaturedHiRes = false
                )
            }
        }

        viewModelScope.launch {
            combine(
                repository.savedYtmTracksFlow,
                repository.savedHiResTracksFlow,
                rescanTrigger
            ) { savedYtm, savedHiRes, _ ->
                savedYtm to savedHiRes
            }.collect { (savedYtm, savedHiRes) ->
                reloadCrates(savedYtm, savedHiRes)
            }
        }

        viewModelScope.launch {
            playback
                .distinctUntilChangedBy { it.currentTrack?.id }
                .collect { snap ->
                    snap.currentTrack?.let { onActiveTrackChanged(it) }
                }
        }

        viewModelScope.launch {
            playback
                .distinctUntilChangedBy { it.playbackError }
                .collect { snap ->
                    if (!snap.playbackError.isNullOrBlank()) {
                        _uiState.update { it.copy(statusBanner = snap.playbackError) }
                    }
                }
        }

        viewModelScope.launch {
            repository.favoriteTrackIdsFlow.collect { ids ->
                _uiState.update { it.copy(favoriteIds = ids) }
            }
        }

        viewModelScope.launch {
            repository.playlistsFlow.collect { pls ->
                _uiState.update { it.copy(playlists = pls) }
            }
        }

        viewModelScope.launch {
            ytmCacheManager.cachedVideoIdsFlow.collect { cached ->
                _uiState.update { it.copy(cachedVideoIds = cached) }
            }
        }

        viewModelScope.launch {
            ytmCacheManager.downloadingIds.collect { active ->
                _uiState.update { it.copy(downloadingVideoIds = active) }
            }
        }

        viewModelScope.launch {
            ytmCacheManager.cacheSummaryFlow.collect { summary ->
                _uiState.update { it.copy(cacheSummary = summary) }
            }
        }

        viewModelScope.launch {
            ytmCacheManager.cachedTracksFlow.collect { tracks ->
                _uiState.update { it.copy(cachedTracks = tracks) }
            }
        }

        viewModelScope.launch {
            repository.crossfadeSecondsFlow.collect { sec ->
                controller.setCrossfadeSeconds(sec)
                _uiState.update { it.copy(crossfadeSeconds = sec) }
            }
        }

        viewModelScope.launch {
            repository.usbBitPerfectFlow.collect { enabled ->
                acousticsEngine.setUsbBitPerfectEnabled(enabled)
            }
        }

        // Load Dostoy featured audiobooks + ebooks concurrently
        refreshFeaturedBooks()

        // Track offline book IDs from bookCacheManager
        viewModelScope.launch {
            savedBooks.collect { books ->
                refreshOfflineBookSet(books)
            }
        }

        // Persist audiobook progress periodically and on chapter/pause changes
        viewModelScope.launch {
            playbackPositionMs.collect { posMs ->
                val snap = playback.value
                val track = snap.currentTrack
                val book = _uiState.value.activeAudiobook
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
        }

        viewModelScope.launch {
            playback
                .distinctUntilChangedBy { Triple(it.currentTrack?.id, it.isPlaying, it.currentTrack?.sourceType) }
                .collect { snap ->
                    val track = snap.currentTrack
                    val book = _uiState.value.activeAudiobook
                    if (track?.sourceType == SourceType.AUDIOBOOK &&
                        book != null &&
                        track.catalogNumber == book.id
                    ) {
                        val chIdx = extractChapterIndex(track, book)
                        saveAudiobookProgressInternal(book, chIdx, playbackPositionMs.value, snap.durationMs)
                    }
                }
        }
    }

    private fun refreshOfflineBookSet(books: List<BookItem> = savedBooks.value) {
        val offIds = books.filter { bookCacheManager.isBookDownloadedOffline(it) }.mapTo(HashSet()) { it.id }
        _offlineBookIds.value = offIds
        _uiState.update { it.copy(cachedBooksBytes = bookCacheManager.totalCachedBytes()) }
    }

    private fun reloadCrates(
        savedYtm: List<Track> = emptyList(),
        savedHiRes: List<Track> = emptyList()
    ) {
        viewModelScope.launch {
            val crates = repository.loadLocalAndSampleCrates(savedYtm, savedHiRes)
            val flattened = withContext(Dispatchers.Default) {
                crates.flatMap { it.tracks }
            }
            val localCnt = flattened.count { it.sourceType == SourceType.LOCAL }
            val ytmCnt = flattened.count { it.sourceType == SourceType.YTM }
            val hiResCnt = flattened.count { it.sourceType == SourceType.ARCHIVE_ORG }
            _uiState.update { state ->
                val validSelected = crates.firstOrNull { it.id == state.selectedCrateId }?.id
                    ?: crates.firstOrNull()?.id
                    ?: ""
                state.copy(
                    crates = crates,
                    allTracks = flattened,
                    localTrackCount = localCnt,
                    ytmTrackCount = ytmCnt,
                    hiResTrackCount = hiResCnt,
                    selectedCrateId = validSelected
                )
            }
            if (playback.value.currentTrack == null) {
                val firstTracks = crates.firstOrNull()?.tracks.orEmpty()
                if (firstTracks.isNotEmpty()) {
                    stageInitialTrack(firstTracks)
                }
            }
        }
    }

    private fun stageInitialTrack(tracks: List<Track>) {
        controller.stageQueue(tracks, 0)
        onActiveTrackChanged(tracks.first())
    }

    fun onPermissionUpdated(granted: Boolean) {
        _uiState.update { it.copy(hasAudioPermission = granted) }
        if (granted) {
            rescanLocalLibrary()
        }
    }

    fun rescanLocalLibrary() {
        rescanTrigger.update { it + 1 }
    }

    fun selectTab(tab: MainDestination) {
        _uiState.update {
            it.copy(
                activeRoom = SabekiRoom.MUSIC,
                currentTab = tab,
                isSettingsOpen = false,
                isPlatterExpanded = false,
                isAudiobookDeckExpanded = false
            )
        }
    }

    fun selectRoom(room: SabekiRoom) {
        _uiState.update {
            it.copy(
                activeRoom = room,
                isSettingsOpen = false,
                isPlatterExpanded = false,
                isAudiobookDeckExpanded = false
            )
        }
        if (room == SabekiRoom.DOSTOY &&
            (_uiState.value.featuredAudiobooks.isEmpty() ||
                _uiState.value.featuredEbooks.isEmpty() ||
                _uiState.value.modernEssentialBooks.isEmpty()) &&
            !_uiState.value.isLoadingFeaturedBooks
        ) {
            refreshFeaturedBooks()
        }
    }

    fun refreshFeaturedBooks() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingFeaturedBooks = true) }
            coroutineScope {
                val modernJob = async { modernBooksProvider.loadModernEssentials() }
                val abJob = async { archiveBooksProvider.loadFeaturedAudiobooks() }
                val ebJob = async { archiveBooksProvider.loadFeaturedEbooks() }
                val modern = modernJob.await()
                val audiobooks = abJob.await()
                val ebooks = ebJob.await()
                _uiState.update {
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

    fun selectDostoyTab(tab: DostoyDestination) {
        _uiState.update {
            it.copy(
                activeRoom = SabekiRoom.DOSTOY,
                dostoyTab = tab,
                isSettingsOpen = false,
                isPlatterExpanded = false,
                isAudiobookDeckExpanded = false
            )
        }
    }

    fun openActiveDeck() {
        if (playback.value.currentTrack?.sourceType == SourceType.AUDIOBOOK && _uiState.value.activeAudiobook != null) {
            openAudiobookDeck()
        } else {
            openPlatter()
        }
    }

    fun openPlatter() {
        _uiState.update { it.copy(isPlatterExpanded = true, isAudiobookDeckExpanded = false, isSettingsOpen = false) }
    }

    fun closePlatter() {
        _uiState.update { it.copy(isPlatterExpanded = false) }
    }

    fun openSettings(section: SettingsSection = SettingsSection.OVERVIEW) {
        _uiState.update {
            it.copy(
                isSettingsOpen = true,
                settingsSection = section,
                isPlatterExpanded = false,
                isAudiobookDeckExpanded = false
            )
        }
    }

    fun closeSettings() {
        _uiState.update { it.copy(isSettingsOpen = false) }
    }

    fun setSettingsSection(section: SettingsSection) {
        _uiState.update { it.copy(settingsSection = section) }
    }

    fun openCrateWith(filter: CrateFilter, viewMode: CrateViewMode = CrateViewMode.SONGS) {
        _uiState.update {
            it.copy(
                activeRoom = SabekiRoom.MUSIC,
                currentTab = MainDestination.CRATE,
                crateFilter = filter,
                crateViewMode = viewMode,
                isSettingsOpen = false,
                isPlatterExpanded = false
            )
        }
    }

    fun openAcousticsInSettings() {
        openSettings(SettingsSection.ACOUSTICS)
    }

    fun toggleDeckMode() {
        _uiState.update { state ->
            val next = if (state.deckMode == PlatterDeckMode.TURNTABLE) {
                PlatterDeckMode.SLEEVE
            } else {
                PlatterDeckMode.TURNTABLE
            }
            state.copy(deckMode = next)
        }
    }

    fun cycleSurfaceMode() {
        viewModelScope.launch {
            val next = when (surfaceMode.value) {
                SurfaceMode.DAYLIGHT_STONE -> SurfaceMode.KILN_CHARCOAL
                SurfaceMode.KILN_CHARCOAL -> SurfaceMode.DAYLIGHT_STONE
                SurfaceMode.AUTO -> SurfaceMode.KILN_CHARCOAL
            }
            repository.setSurfaceMode(next)
        }
    }

    fun setSurfaceMode(mode: SurfaceMode) {
        viewModelScope.launch {
            repository.setSurfaceMode(mode)
        }
    }

    fun setCrateFilter(filter: CrateFilter) {
        _uiState.update { it.copy(crateFilter = filter) }
    }

    fun setCrateViewMode(mode: CrateViewMode) {
        _uiState.update { it.copy(crateViewMode = mode) }
    }

    fun setCrateSort(sort: CrateSort) {
        _uiState.update { it.copy(crateSort = sort) }
    }

    fun cycleCrateSort() {
        _uiState.update { state ->
            val values = CrateSort.entries
            val next = values[(values.indexOf(state.crateSort) + 1) % values.size]
            state.copy(crateSort = next)
        }
    }

    fun selectCrate(crateId: String) {
        _uiState.update { it.copy(selectedCrateId = crateId) }
    }

    fun updateLibrarySearchQuery(query: String) {
        _uiState.update { it.copy(librarySearchQuery = query) }
    }

    fun setSearchSourceTab(source: SearchCatalogSource) {
        _uiState.update { it.copy(searchSourceTab = source) }
    }

    fun updateDiscoverQuery(query: String) {
        _uiState.update { it.copy(discoverQuery = query) }
        ytmSearchJob?.cancel()
        if (query.trim().length >= 2) {
            ytmSearchJob = viewModelScope.launch {
                delay(420L)
                searchYouTubeMusic(query)
            }
        } else {
            _uiState.update {
                it.copy(
                    ytmResults = emptyList(),
                    archiveOrgResults = emptyList(),
                    isSearchingYtm = false,
                    isSearchingArchiveOrg = false
                )
            }
        }
    }

    fun searchYouTubeMusic(query: String = _uiState.value.discoverQuery) {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return
        ytmSearchJob?.cancel()
        val tab = _uiState.value.searchSourceTab
        val runYtm = tab == SearchCatalogSource.ALL || tab == SearchCatalogSource.YTM
        val runArchive = tab == SearchCatalogSource.ALL || tab == SearchCatalogSource.ARCHIVE_ORG
        _uiState.update {
            it.copy(
                discoverQuery = query,
                isSearchingYtm = runYtm,
                isSearchingArchiveOrg = runArchive
            )
        }
        ytmSearchJob = viewModelScope.launch {
            coroutineScope {
                val ytmJob = if (runYtm) async { repository.ytmProvider.search(trimmed) } else null
                val iaJob = if (runArchive) async { repository.archiveOrgProvider.search(trimmed) } else null
                val ytmList = ytmJob?.await() ?: _uiState.value.ytmResults
                val iaList = iaJob?.await() ?: _uiState.value.archiveOrgResults
                _uiState.update {
                    it.copy(
                        ytmResults = ytmList,
                        archiveOrgResults = iaList,
                        isSearchingYtm = false,
                        isSearchingArchiveOrg = false
                    )
                }
            }
        }
    }

    fun openMoodInSearch(moodQuery: String, source: SearchCatalogSource = SearchCatalogSource.ALL) {
        _uiState.update {
            it.copy(
                currentTab = MainDestination.SEARCH,
                isPlatterExpanded = false,
                searchSourceTab = source,
                discoverQuery = moodQuery
            )
        }
        searchYouTubeMusic(moodQuery)
    }

    fun playAndSaveHiResTrack(track: Track, queueContext: List<Track>, openPlatterAfter: Boolean = false) {
        viewModelScope.launch {
            repository.saveHiResTrackToCrate(track)
        }
        playTrack(track, queueContext, openPlatterAfter = openPlatterAfter)
    }

    fun saveHiResTrackOnly(track: Track) {
        viewModelScope.launch {
            repository.saveHiResTrackToCrate(track)
            _uiState.update { it.copy(statusBanner = "Saved '${track.title}' to Hi-Res Crate") }
        }
    }

    fun removeSavedHiResTrack(trackId: String) {
        viewModelScope.launch {
            repository.removeSavedHiResTrack(trackId)
        }
    }

    fun refreshFeaturedHiRes() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingFeaturedHiRes = true) }
            val featured = repository.archiveOrgProvider.loadFeaturedHiResPressings()
            _uiState.update {
                it.copy(featuredHiResTracks = featured, isLoadingFeaturedHiRes = false)
            }
        }
    }

    fun playCrate(crate: AlbumCrate, startIndex: Int = 0, openPlatterAfter: Boolean = true) {
        if (crate.tracks.isEmpty()) return
        controller.playQueue(crate.tracks, startIndex)
        _uiState.update {
            it.copy(
                selectedCrateId = crate.id,
                isPlatterExpanded = openPlatterAfter,
                statusBanner = null
            )
        }
    }

    fun playTrack(track: Track, queueContext: List<Track>, openPlatterAfter: Boolean = false) {
        val idx = queueContext.indexOfFirst { it.id == track.id }.takeIf { it >= 0 } ?: 0
        controller.playQueue(queueContext.ifEmpty { listOf(track) }, idx)
        _uiState.update {
            it.copy(
                isPlatterExpanded = if (openPlatterAfter) true else it.isPlatterExpanded,
                statusBanner = null
            )
        }
    }

    fun playAndSaveYtmTrack(track: Track, openPlatterAfter: Boolean = true) {
        viewModelScope.launch {
            repository.saveYtmTrackToCrate(track)
        }
        val list = _uiState.value.ytmResults.ifEmpty { listOf(track) }
        playTrack(track, list, openPlatterAfter = openPlatterAfter)
    }

    fun saveYtmTrackOnly(track: Track) {
        viewModelScope.launch {
            repository.saveYtmTrackToCrate(track)
            _uiState.update { it.copy(statusBanner = "Saved '${track.title}' to YT Music Crate") }
        }
    }

    fun removeSavedYtmTrack(trackId: String) {
        viewModelScope.launch {
            repository.removeSavedYtmTrack(trackId)
        }
    }

    fun togglePlayPause() {
        val snap = playback.value
        if (snap.queue.isEmpty()) {
            val activeCrate = _uiState.value.crates.firstOrNull { it.id == _uiState.value.selectedCrateId }
                ?: _uiState.value.crates.firstOrNull()
            if (activeCrate != null && activeCrate.tracks.isNotEmpty()) {
                playCrate(activeCrate, 0)
                return
            }
            val firstRadio = _uiState.value.radioStations.firstOrNull()
            if (firstRadio != null) {
                playTrack(firstRadio, _uiState.value.radioStations, openPlatterAfter = false)
                return
            }
        }
        controller.togglePlayPause()
    }

    fun seekTo(positionMs: Long) = controller.seekTo(positionMs)
    fun skipNext() = controller.skipNext()
    fun skipPrevious() = controller.skipPrevious()
    fun toggleShuffle() = controller.toggleShuffle()
    fun toggleRepeatOne() = controller.toggleRepeatOne()

    fun setLinerNotesVisible(visible: Boolean, initialTab: Int = 0) {
        _uiState.update { it.copy(showLinerNotesSheet = visible, linerNotesTab = initialTab) }
    }

    fun nudgeLyrics(deltaMs: Long) {
        _uiState.update { it.copy(lyricOffsetMs = (it.lyricOffsetMs + deltaMs).coerceIn(-10_000L, 10_000L)) }
    }

    fun resetLyricOffset() {
        _uiState.update { it.copy(lyricOffsetMs = 0L) }
    }

    fun dismissBanner() {
        controller.clearPlaybackError()
        _uiState.update { it.copy(statusBanner = null) }
    }

    fun setEqEnabled(enabled: Boolean) {
        acousticsEngine.setEqEnabled(enabled)
        if (enabled && repository.let { acoustics.value.usbBitPerfectRequested }) {
            viewModelScope.launch { repository.setUsbBitPerfect(false) }
        }
    }

    fun setUsbBitPerfectEnabled(enabled: Boolean) {
        acousticsEngine.setUsbBitPerfectEnabled(enabled)
        viewModelScope.launch { repository.setUsbBitPerfect(enabled) }
        _uiState.update {
            it.copy(
                statusBanner = if (enabled) {
                    if (acoustics.value.usbBitPerfectSupported) {
                        "USB bit-perfect requested, EQ off. The output line shows if it is active."
                    } else {
                        "Connect a USB DAC on Android 14+ for hardware bit-perfect output"
                    }
                } else {
                    "Restored standard system audio mixer"
                }
            )
        }
    }

    fun setBandLevel(index: Int, mb: Int) = acousticsEngine.setBandLevel(index, mb)
    fun applyEqPreset(name: String) = acousticsEngine.applyPreset(name)
    fun setBassBoost(strength: Int) = acousticsEngine.setBassBoost(strength)
    fun setSpeedAndPitch(speed: Float, pitch: Float) = controller.setPlaybackSpeedAndPitch(speed, pitch)
    fun refreshAudioDevices() = acousticsEngine.refreshOutputDevice()

    fun updateLogNote(entryId: Long, note: String) {
        viewModelScope.launch {
            repository.updateLogNote(entryId, note)
        }
    }

    fun toggleFavorite(trackId: String) {
        viewModelScope.launch {
            repository.toggleFavorite(trackId)
        }
    }

    fun requestAddToPlaylist(track: Track) {
        _uiState.update { it.copy(playlistPickerTrack = track) }
    }

    fun dismissPlaylistPicker() {
        _uiState.update { it.copy(playlistPickerTrack = null) }
    }

    fun createPlaylist(name: String, note: String = "", initialTrack: Track? = null) {
        val clean = name.trim()
        if (clean.isEmpty()) return
        viewModelScope.launch {
            val id = repository.createPlaylist(clean, note)
            if (initialTrack != null) {
                repository.addTrackToPlaylist(id, initialTrack)
            }
            _uiState.update {
                it.copy(
                    playlistPickerTrack = null,
                    statusBanner = if (initialTrack != null) {
                        "Added '${initialTrack.title}' to $clean"
                    } else {
                        "Created playlist '$clean'"
                    }
                )
            }
        }
    }

    fun renamePlaylist(id: String, name: String, note: String = "") {
        val clean = name.trim()
        if (clean.isEmpty()) return
        viewModelScope.launch {
            repository.renamePlaylist(id, clean, note)
        }
    }

    fun deletePlaylist(id: String) {
        viewModelScope.launch {
            repository.deletePlaylist(id)
        }
    }

    fun addTrackToPlaylist(playlistId: String, track: Track) {
        viewModelScope.launch {
            repository.addTrackToPlaylist(playlistId, track)
            val targetName = _uiState.value.playlists.firstOrNull { it.id == playlistId }?.name ?: "playlist"
            _uiState.update {
                it.copy(
                    playlistPickerTrack = null,
                    statusBanner = "Added '${track.title}' to $targetName"
                )
            }
        }
    }

    fun removeTrackFromPlaylist(playlistId: String, trackId: String) {
        viewModelScope.launch {
            repository.removeTrackFromPlaylist(playlistId, trackId)
        }
    }

    fun movePlaylistTrack(playlistId: String, fromIndex: Int, toIndex: Int) {
        viewModelScope.launch {
            repository.movePlaylistTrack(playlistId, fromIndex, toIndex)
        }
    }

    fun toggleOfflineYtmTrack(track: Track) {
        val videoId = track.ytmVideoId ?: return
        viewModelScope.launch {
            when {
                ytmCacheManager.isDownloading(videoId) -> {
                    ytmCacheManager.cancelDownload(videoId)
                    _uiState.update { it.copy(statusBanner = "Stopped downloading '${track.title}'") }
                }
                ytmCacheManager.isCached(videoId) -> {
                    ytmCacheManager.removeCachedTrack(videoId)
                    _uiState.update { it.copy(statusBanner = "Removed offline cache for '${track.title}'") }
                }
                else -> {
                    repository.saveYtmTrackToCrate(track)
                    _uiState.update { it.copy(statusBanner = "Saving '${track.title}' for offline play...") }
                    when (val result = ytmCacheManager.downloadTrackWithResult(track)) {
                        is com.kissa.player.data.source.YtmCacheManager.DownloadResult.Success -> {
                            _uiState.update { it.copy(statusBanner = "Offline Ready · '${track.title}'") }
                        }
                        is com.kissa.player.data.source.YtmCacheManager.DownloadResult.Cancelled -> Unit
                        is com.kissa.player.data.source.YtmCacheManager.DownloadResult.Failed -> {
                            _uiState.update {
                                it.copy(statusBanner = "Download failed for '${track.title}': ${result.reason}")
                            }
                        }
                    }
                }
            }
        }
    }

    fun removeCachedYtmTrack(videoId: String) {
        viewModelScope.launch {
            ytmCacheManager.removeCachedTrack(videoId)
            _uiState.update { it.copy(statusBanner = "Removed cached track from offline store") }
        }
    }

    fun toggleOfflineCollection(syncKey: String, tracks: List<Track>, label: String) {
        val ytmTracks = tracks.filter { it.sourceType == SourceType.YTM && !it.ytmVideoId.isNullOrBlank() }
            .distinctBy { it.ytmVideoId }
        if (ytmTracks.isEmpty()) {
            _uiState.update { it.copy(statusBanner = "No YT Music tracks in '$label' — local audio is already offline") }
            return
        }
        if (_uiState.value.playlistSyncProgress.containsKey(syncKey)) return

        viewModelScope.launch {
            val cachedIds = _uiState.value.cachedVideoIds
            val uncached = ytmTracks.filter { it.ytmVideoId !in cachedIds }
            if (uncached.isEmpty()) {
                ytmTracks.forEach { t ->
                    t.ytmVideoId?.let { ytmCacheManager.removeCachedTrack(it) }
                }
                _uiState.update {
                    it.copy(statusBanner = "Removed ${ytmTracks.size} offline cuts for '$label'")
                }
                return@launch
            }

            val total = ytmTracks.size
            var done = total - uncached.size
            _uiState.update {
                it.copy(
                    playlistSyncProgress = it.playlistSyncProgress + (syncKey to (done to total)),
                    statusBanner = "Syncing '$label' offline ($done/$total)..."
                )
            }
            var successNew = 0
            try {
                for (track in uncached) {
                    repository.saveYtmTrackToCrate(track)
                    val ok = ytmCacheManager.downloadTrack(track)
                    if (ok) successNew++
                    done++
                    _uiState.update {
                        it.copy(playlistSyncProgress = it.playlistSyncProgress + (syncKey to (done to total)))
                    }
                }
                _uiState.update {
                    it.copy(
                        statusBanner = if (successNew > 0) {
                            "Offline synced '${label}' · $successNew new ($done/$total cached)"
                        } else {
                            "Could not cache tracks for '$label'"
                        }
                    )
                }
            } finally {
                _uiState.update {
                    it.copy(playlistSyncProgress = it.playlistSyncProgress - syncKey)
                }
            }
        }
    }

    suspend fun exportBackupJson(): String = repository.exportBackupJson()

    fun importBackupJson(rawJson: String) {
        viewModelScope.launch {
            runCatching { repository.importBackupJson(rawJson) }
                .onSuccess { summary ->
                    _uiState.update {
                        it.copy(
                            statusBanner = "Imported ${summary.playlistsRestored} playlists, " +
                                "${summary.favoritesRestored} favorites, ${summary.logsRestored} new logs"
                        )
                    }
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(statusBanner = "Import failed: ${err.message ?: "Invalid backup JSON"}")
                    }
                }
        }
    }

    fun showStatusMessage(message: String) {
        _uiState.update { it.copy(statusBanner = message) }
    }

    fun clearYtmCache() {
        viewModelScope.launch {
            ytmCacheManager.clearCache()
            _uiState.update { it.copy(statusBanner = "Cleared YT Music offline cache") }
        }
    }

    // ── Dostoy reading room methods ──────────────────────────────

    fun updateBookSearchQuery(query: String) {
        _uiState.update { it.copy(bookSearchQuery = query) }
        bookSearchJob?.cancel()
        if (query.trim().length >= 2) {
            bookSearchJob = viewModelScope.launch {
                delay(480L)
                searchBooks()
            }
        } else {
            _uiState.update {
                it.copy(
                    bookSearchResults = emptyList(),
                    modernSearchResults = emptyList(),
                    isSearchingBooks = false
                )
            }
        }
    }

    fun setBookSearchFilter(filter: DostoyCatalogFilter) {
        _uiState.update { it.copy(bookSearchFilter = filter) }
        if (_uiState.value.bookSearchQuery.trim().length >= 2) {
            searchBooks()
        }
    }

    fun searchBooks(query: String = _uiState.value.bookSearchQuery) {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return
        bookSearchJob?.cancel()
        _uiState.update { it.copy(bookSearchQuery = query, isSearchingBooks = true) }
        val activeFilter = _uiState.value.bookSearchFilter
        bookSearchJob = viewModelScope.launch {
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
                _uiState.update {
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
        _uiState.update { it.copy(bookSearchQuery = topicQuery, bookSearchFilter = filter) }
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
        _uiState.update {
            it.copy(
                selectedBookForDetail = hydrated,
                isLoadingBookForDetail = needsArchiveDetails || needsModernDetails
            )
        }
        if (needsArchiveDetails || needsModernDetails) {
            bookDetailJob = viewModelScope.launch {
                val enriched = if (needsArchiveDetails) {
                    archiveBooksProvider.loadItemDetails(hydrated)
                } else {
                    modernBooksProvider.loadModernBookDetails(hydrated)
                }
                _uiState.update { state ->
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
        _uiState.update { it.copy(selectedBookForDetail = null, isLoadingBookForDetail = false) }
    }

    fun toggleSaveBook(book: BookItem) {
        viewModelScope.launch {
            val currentlySaved = savedBooks.value.any { it.id == book.id }
            if (currentlySaved) {
                repository.removeSavedBook(book.id)
                _uiState.update { it.copy(statusBanner = "Removed '${book.title}' from shelf") }
            } else {
                repository.upsertSavedBook(book)
                _uiState.update { it.copy(statusBanner = "Saved '${book.title}' to shelf") }
            }
        }
    }

    fun toggleOfflineBook(book: BookItem) {
        viewModelScope.launch {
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
                _offlineBookIds.update { it - book.id }
                _uiState.update { state ->
                    state.copy(
                        selectedBookForDetail = if (state.selectedBookForDetail?.id == book.id) restoredBook else state.selectedBookForDetail,
                        statusBanner = "Removed offline copy of '${book.title}'",
                        cachedBooksBytes = bookCacheManager.totalCachedBytes()
                    )
                }
            } else {
                if (!book.hasInAppContent) {
                    _uiState.update {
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
                _uiState.update { it.copy(statusBanner = "Downloading '${resolvedBook.title}' for offline...") }
                val result = bookCacheManager.downloadBookOffline(resolvedBook)
                result.onSuccess { localPath ->
                    repository.updateSavedBookLocalPath(resolvedBook.id, localPath)
                    _offlineBookIds.update { ids -> ids + resolvedBook.id }
                    _uiState.update {
                        it.copy(
                            statusBanner = "Offline ready · '${resolvedBook.title}'",
                            cachedBooksBytes = bookCacheManager.totalCachedBytes()
                        )
                    }
                }.onFailure { err ->
                    _uiState.update {
                        it.copy(statusBanner = "Download failed: ${err.message ?: "Unknown error"}")
                    }
                }
            }
        }
    }

    fun setReaderTheme(theme: ReaderSurfaceTheme) {
        viewModelScope.launch { repository.setReaderTheme(theme) }
    }

    fun changeReaderFontSize(sizeSp: Int) {
        viewModelScope.launch { repository.setReaderFontSizeSp(sizeSp.coerceIn(14, 24)) }
    }

    fun setReaderPrefs(prefs: ReaderPrefs) {
        viewModelScope.launch { repository.setReaderPrefs(prefs) }
    }

    fun recordReadingPaceSample(sampleWpm: Int) {
        viewModelScope.launch { repository.recordMeasuredReadingPace(sampleWpm) }
    }

    fun resetMeasuredReadingPace() {
        viewModelScope.launch { repository.resetMeasuredReadingPace() }
    }

    fun setAudiobookSpeed(speed: Float) {
        val clamped = speed.coerceIn(0.8f, 2.2f)
        viewModelScope.launch { repository.setAudiobookSpeed(clamped) }
        if (playback.value.currentTrack?.sourceType == SourceType.AUDIOBOOK) {
            controller.applyVoiceSpeed(clamped)
        }
    }

    fun clearBookCache() {
        bookCacheManager.clearAllCachedBooks()
        _offlineBookIds.value = emptySet()
        _uiState.update {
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

    fun importLocalBook(uri: android.net.Uri, displayName: String?) {
        importLocalBooks(listOf(uri to displayName), openFirstIfSingle = false)
    }

    fun importLocalBooks(
        files: List<Pair<android.net.Uri, String?>>,
        openFirstIfSingle: Boolean = false
    ) {
        if (files.isEmpty()) return
        viewModelScope.launch {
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
                _offlineBookIds.update { it + imported.map { book -> book.id } }
            }
            val banner = com.kissa.player.data.source.formatBatchImportSummary(
                importedTitles = imported.map { it.title },
                skippedCount = skipped
            )
            _uiState.update { state ->
                state.copy(
                    activeRoom = if (imported.isNotEmpty()) SabekiRoom.DOSTOY else state.activeRoom,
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

    fun attachLocalEbookToBook(book: BookItem, uri: android.net.Uri, displayName: String?) {
        viewModelScope.launch {
            val attached = bookCacheManager.attachLocalEbookToBook(book, uri, displayName)
            if (attached != null) {
                commitAttachedBook(attached, "Attached ${attached.sourceFormat} to '${attached.title}'")
            } else {
                _uiState.update { it.copy(statusBanner = "Unsupported file — pick a valid .epub or .txt") }
            }
        }
    }

    fun attachLocalAudioToBook(book: BookItem, files: List<Pair<android.net.Uri, String?>>) {
        viewModelScope.launch {
            val attached = bookCacheManager.attachLocalAudioToBook(book, files)
            if (attached != null) {
                commitAttachedBook(
                    attached,
                    "Attached ${attached.chapters.size} audio chapter(s) to '${attached.title}'"
                )
            } else {
                _uiState.update { it.copy(statusBanner = "Unsupported audio — pick .mp3, .m4b, .m4a, .ogg, or .flac") }
            }
        }
    }

    private suspend fun commitAttachedBook(attached: BookItem, banner: String) {
        repository.upsertSavedBook(attached)
        _offlineBookIds.update { it + attached.id }
        _uiState.update { state ->
            state.copy(
                selectedBookForDetail = if (state.selectedBookForDetail?.id == attached.id) attached else state.selectedBookForDetail,
                cachedBooksBytes = bookCacheManager.totalCachedBytes(),
                statusBanner = banner
            )
        }
    }

    // ── Stage 4: Editorial E-Book Reader (Music keeps playing) ──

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

        _uiState.update {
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

        openReaderJob = viewModelScope.launch {
            runCatching {
                val resolved = if (book.archiveId != null && book.downloadUrl.isNullOrBlank() && book.localFilePath.isNullOrBlank()) {
                    archiveBooksProvider.loadItemDetails(book)
                } else {
                    book
                }
                val parsed = bookCacheManager.parseEbookContent(resolved)
                val extractedCoverUri = if (resolved.coverUri.isNullOrBlank() && !parsed.coverImagePath.isNullOrBlank()) {
                    android.net.Uri.fromFile(java.io.File(parsed.coverImagePath)).toString()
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
                    _uiState.update {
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
                    _uiState.update {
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
                _uiState.update {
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
        _uiState.update { it.copy(showCoverTitlePage = false) }
    }

    fun closeEbookReader() {
        openReaderJob?.cancel()
        val state = _uiState.value
        if (state.activeReadingBook != null && state.activeReaderChapters.isNotEmpty()) {
            saveReaderProgress(
                ReadingPosition(
                    state.activeReaderChapterIndex,
                    state.activeReaderScrollOffset,
                    state.activeReaderCharOffset
                )
            )
        }
        _uiState.update {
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

    /** Records where the reader is, and moves it there if it is somewhere else. */
    fun saveReaderProgress(position: ReadingPosition) {
        val state = _uiState.value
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

        _uiState.update {
            if (it.activeReadingBook?.id == book.id) {
                it.copy(
                    activeReaderChapterIndex = safeCh,
                    activeReaderScrollOffset = item,
                    activeReaderCharOffset = char
                )
            } else it
        }
        viewModelScope.launch {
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
        viewModelScope.launch {
            repository.upsertSavedBook(book)
            repository.setBookFinished(book, finished)
            _uiState.update {
                it.copy(statusBanner = if (finished) "Marked '${book.title}' as finished" else "Marked '${book.title}' as unfinished")
            }
        }
    }

    fun recordActiveReadingSeconds(seconds: Long) {
        if (seconds <= 0L) return
        val today = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(java.util.Date())
        viewModelScope.launch {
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
        viewModelScope.launch {
            repository.toggleBookmark(
                bookId = bookId,
                chapterIndex = chapterIndex,
                scrollOffset = scrollOffset,
                chapterTitle = chapterTitle,
                excerpt = excerpt,
                exists = exists
            )
            _uiState.update {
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
        val book = _uiState.value.activeReadingBook ?: return
        viewModelScope.launch {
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
            _uiState.update {
                it.copy(statusBanner = if (note.isBlank()) "Highlighted passage" else "Saved note")
            }
        }
    }

    fun updateHighlight(highlightId: Long, note: String, colorId: String) {
        viewModelScope.launch {
            repository.updateHighlightNote(highlightId, note)
            repository.updateHighlightColor(highlightId, colorId)
            _uiState.update { it.copy(statusBanner = "Updated note") }
        }
    }

    fun deleteHighlight(highlightId: Long) {
        viewModelScope.launch {
            repository.deleteHighlight(highlightId)
            _uiState.update { it.copy(statusBanner = "Removed highlight") }
        }
    }

    fun lookupDictionaryWord(rawSelection: String) {
        val word = normalizeWordForLookup(rawSelection)
        dictionaryJob?.cancel()
        _uiState.update {
            it.copy(
                dictionaryWord = word.ifBlank { rawSelection.trim() },
                dictionaryResult = null,
                isLoadingDictionary = true
            )
        }
        dictionaryJob = viewModelScope.launch {
            val res = dictionaryProvider.lookupWord(rawSelection)
            _uiState.update {
                it.copy(dictionaryResult = res, isLoadingDictionary = false)
            }
        }
    }

    fun dismissDictionaryLookup() {
        dictionaryJob?.cancel()
        _uiState.update {
            it.copy(dictionaryWord = null, dictionaryResult = null, isLoadingDictionary = false)
        }
    }

    // ── Stage 5: Audiobook Player (Pauses active music cleanly) ──

    fun listenToAudiobook(
        book: BookItem,
        chapterIndex: Int = 0,
        positionMs: Long = 0L,
        openDeckAfter: Boolean = true
    ) {
        if (book.mediaType != BookMediaType.AUDIOBOOK) return

        // Pause any active Sabeki music stream before switching audio engine to spoken-word chapters
        if (playback.value.isPlaying && playback.value.currentTrack?.sourceType != SourceType.AUDIOBOOK) {
            controller.pause()
        }

        _uiState.update {
            it.copy(
                selectedBookForDetail = null,
                isLoadingBookForDetail = false,
                activeAudiobook = book,
                isAudiobookDeckExpanded = openDeckAfter,
                isPlatterExpanded = false,
                statusBanner = if (book.chapters.isEmpty()) "Loading chapters for '${book.title}'..." else null
            )
        }

        viewModelScope.launch {
            val resolved = if (book.chapters.isEmpty() && book.archiveId != null) {
                archiveBooksProvider.loadItemDetails(book)
            } else {
                book
            }

            if (resolved.chapters.isEmpty()) {
                _uiState.update {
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
            _uiState.update {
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

    fun openAudiobookDeck() {
        _uiState.update { it.copy(isAudiobookDeckExpanded = true, isPlatterExpanded = false) }
    }

    fun closeAudiobookDeck() {
        _uiState.update { it.copy(isAudiobookDeckExpanded = false) }
    }

    fun seekAudiobookRelative(deltaMs: Long) {
        controller.seekRelativeMs(deltaMs)
        val snap = playback.value
        val track = snap.currentTrack
        val book = _uiState.value.activeAudiobook
        if (track?.sourceType == SourceType.AUDIOBOOK && book != null && track.catalogNumber == book.id) {
            saveAudiobookProgressInternal(book, extractChapterIndex(track, book), playbackPositionMs.value, snap.durationMs)
        }
    }

    fun selectAudiobookChapter(chapterIndex: Int) {
        val book = _uiState.value.activeAudiobook ?: return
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
        viewModelScope.launch {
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

    fun setSleepTimer(option: SleepTimerOption) {
        controller.setSleepTimer(option)
    }

    fun startReadAloudFromPage(chapterIndex: Int, itemIndex: Int, charOffset: Int) {
        val state = _uiState.value
        val book = state.activeReadingBook ?: return
        val chapters = state.activeReaderChapters
        if (chapters.isEmpty()) return
        readAloudEngine.startFrom(
            book = book,
            chapters = chapters,
            startPosition = ReadingPosition(chapterIndex, itemIndex, charOffset)
        )
    }

    fun toggleReadAloudPlayPause() {
        readAloudEngine.togglePlayPause()
    }

    fun previousReadAloudSentence() {
        readAloudEngine.previousSentence()
    }

    fun nextReadAloudSentence() {
        readAloudEngine.nextSentence()
    }

    fun setReadAloudSpeed(speed: Float) {
        readAloudEngine.setSpeed(speed)
    }

    fun stopReadAloud() {
        readAloudEngine.stop()
    }

    fun setCrossfadeSeconds(seconds: Int) {
        controller.setCrossfadeSeconds(seconds)
        viewModelScope.launch {
            repository.setCrossfadeSeconds(seconds)
        }
    }

    private fun onActiveTrackChanged(track: Track) {
        if (track.sourceType == SourceType.AUDIOBOOK) {
            _uiState.update {
                it.copy(
                    lyrics = emptyList(),
                    isLoadingLyrics = false,
                    lyricOffsetMs = 0L
                )
            }
            return
        }

        viewModelScope.launch {
            val seed = repository.extractAlbumSeedColor(track)
            _uiState.update {
                it.copy(
                    albumSeedColor = seed,
                    isLoadingLyrics = true,
                    lyricOffsetMs = 0L
                )
            }

            repository.readTechnicalTelemetry(track)?.let { tech ->
                controller.updateCurrentTrackCodec(tech)
                val parsedSr = Regex("""(\d+(?:\.\d+)?)\s*KHZ""", RegexOption.IGNORE_CASE)
                    .find(tech)?.groupValues?.getOrNull(1)?.toDoubleOrNull()?.let { (it * 1000).toInt() }
                val parsedBits = Regex("""(\d+)-BIT""", RegexOption.IGNORE_CASE)
                    .find(tech)?.groupValues?.getOrNull(1)?.toIntOrNull()
                val shortCodec = tech.substringBefore(" ·").trim().takeIf { it.isNotBlank() }
                acousticsEngine.updateActiveAudioTelemetry(parsedSr, parsedBits, shortCodec)
            }

            val loadedLyrics = lyricsRepository.getLyricsForTrack(track)
            _uiState.update { it.copy(lyrics = loadedLyrics, isLoadingLyrics = false) }
        }

        if (playback.value.isPlaying && lastLoggedTrackId != track.id) {
            lastLoggedTrackId = track.id
            viewModelScope.launch {
                repository.logListeningSession(track, track.durationMs)
            }
        }
    }

    fun resolveCoverResId(name: String?): Int = repository.resolveCoverResId(name)
}
