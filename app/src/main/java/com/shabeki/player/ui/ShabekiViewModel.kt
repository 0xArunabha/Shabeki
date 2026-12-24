package com.shabeki.player.ui

import android.app.Application
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.shabeki.player.ShabekiApplication
import com.shabeki.player.audio.ReadAloudState
import com.shabeki.player.audio.ShabekiPlaybackService
import com.shabeki.player.data.db.BookBookmarkEntity
import com.shabeki.player.data.db.BookHighlightEntity
import com.shabeki.player.data.model.AcousticsState
import com.shabeki.player.data.model.AlbumCrate
import com.shabeki.player.data.model.ArtistAlbumSummary
import com.shabeki.player.data.model.AudioGearProfile
import com.shabeki.player.data.model.BookEdition
import com.shabeki.player.data.model.BookItem
import com.shabeki.player.data.model.BookLanguageFilter
import com.shabeki.player.data.model.BookMediaType
import com.shabeki.player.data.model.BookProgress
import com.shabeki.player.data.model.BookShelf
import com.shabeki.player.data.model.CrateFilter
import com.shabeki.player.data.model.CrateSort
import com.shabeki.player.data.model.CrateViewMode
import com.shabeki.player.data.model.CrossfeedConfig
import com.shabeki.player.data.model.DailyReadingStat
import com.shabeki.player.data.model.DostoyCatalogFilter
import com.shabeki.player.data.model.DostoyDestination
import com.shabeki.player.data.model.EightDRotationConfig
import com.shabeki.player.data.model.Surround3DConfig
import com.shabeki.player.data.model.Surround3DPreset
import com.shabeki.player.data.model.LastSessionMode
import com.shabeki.player.data.model.LibraryLayoutMode
import com.shabeki.player.data.model.LibraryQuickHub
import com.shabeki.player.data.model.ListenerProfile
import com.shabeki.player.data.model.ListeningLogEntry
import com.shabeki.player.data.model.LyricLine
import com.shabeki.player.data.model.LyricsMotionStyle
import com.shabeki.player.data.model.MainDestination
import com.shabeki.player.data.model.MonoBassConfig
import androidx.compose.ui.graphics.Color
import com.shabeki.player.data.source.LedgerMonthLogs
import com.shabeki.player.data.source.MonthRecord
import com.shabeki.player.ui.components.renderMonthShareCard
import com.shabeki.player.data.model.NavidromeConfig
import com.shabeki.player.data.model.PlaybackSnapshot
import com.shabeki.player.data.model.PlatterDeckMode
import com.shabeki.player.data.model.ReaderPrefs
import com.shabeki.player.data.model.ReaderSurfaceTheme
import com.shabeki.player.data.model.ReadingPosition
import com.shabeki.player.data.model.ReplayGainMode
import com.shabeki.player.data.model.ScrobbleConfig
import com.shabeki.player.data.model.SearchCatalogSource
import com.shabeki.player.data.model.SearchScope
import com.shabeki.player.data.model.SettingsSection
import com.shabeki.player.data.model.ShabekiRoom
import com.shabeki.player.data.model.SleepTimerOption
import com.shabeki.player.data.model.SourceType
import com.shabeki.player.data.model.Stage3DConfig
import com.shabeki.player.data.model.Stage3DPreset
import com.shabeki.player.data.model.Stage3DWallMaterial
import com.shabeki.player.data.model.SurfaceMode
import com.shabeki.player.data.model.TapeWarmthConfig
import com.shabeki.player.data.model.TopChartPlaylist
import com.shabeki.player.data.model.Track
import com.shabeki.player.data.model.TrackResumeState
import com.shabeki.player.data.model.VoiceClarityConfig
import com.shabeki.player.data.model.ShabekiPlaylist
import com.shabeki.player.data.source.CacheLimitPolicy
import com.shabeki.player.data.source.CrashReporter
import com.shabeki.player.data.source.LosslessRadioProvider
import com.shabeki.player.data.source.PlaylistShareCodec
import com.shabeki.player.data.source.SessionResumeEngine
import com.shabeki.player.data.source.ShareCardRenderer
import com.shabeki.player.ui.reader.ReaderSelection
import com.shabeki.player.widget.ShabekiWidgetProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.withContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.distinctUntilChangedBy
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class ShabekiViewModel(application: Application) : AndroidViewModel(application) {
    private val container = (application as ShabekiApplication).container
    private val repository = container.repository
    private val controller = container.controller
    private val acousticsEngine = container.acousticsEngine
    private val lyricsRepository = container.lyricsRepository
    private val ytmCacheManager = container.ytmCacheManager
    private val archiveBooksProvider = container.archiveBooksProvider
    private val modernBooksProvider = container.modernBooksProvider
    private val gutendexProvider = container.gutendexProvider
    private val librivoxProvider = container.librivoxProvider
    private val opdsProvider = container.opdsProvider
    private val radioBrowserProvider = container.radioBrowserProvider
    private val navidromeProvider = container.navidromeProvider
    private val scrobbleClient = container.scrobbleClient
    private val dictionaryProvider = container.dictionaryProvider
    private val bookCacheManager = container.bookCacheManager
    private val readAloudEngine = container.readAloudEngine
    private val hotChartsProvider = container.hotChartsProvider
    private val appUpdateManager = container.appUpdateManager
    private val playlistMigrationEngine = container.playlistMigrationEngine

    private val _uiState = MutableStateFlow(ShabekiUiState())
    val uiState: StateFlow<ShabekiUiState> = _uiState.asStateFlow()

    val playback: StateFlow<PlaybackSnapshot> = controller.snapshot
    val playbackPositionMs: StateFlow<Long> = controller.positionMs
    val sleepTimerOption: StateFlow<SleepTimerOption> = controller.sleepTimerOption
    val sleepRemainingSec: StateFlow<Int?> = controller.sleepRemainingSec
    val readAloudState: StateFlow<ReadAloudState> = readAloudEngine.state
    val acoustics: StateFlow<AcousticsState> = acousticsEngine.state
    private val _surfaceMode = MutableStateFlow(
        repository.peekCachedSurfaceMode() ?: SurfaceMode.DAYLIGHT_STONE
    )
    val surfaceMode: StateFlow<SurfaceMode> = _surfaceMode.asStateFlow()
    val listeningLogs: StateFlow<List<ListeningLogEntry>> = repository.listeningLogsFlow.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        emptyList()
    )

    /** The plays of the month open in the monthly summary; only read while that page is on screen. */
    @OptIn(ExperimentalCoroutinesApi::class)
    val ledgerMonthLogs: StateFlow<LedgerMonthLogs?> = _uiState
        .map { it.selectedLedgerMonth }
        .distinctUntilChanged()
        .flatMapLatest { month -> repository.observeLedgerMonth(month) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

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
    val allBookmarks: StateFlow<List<BookBookmarkEntity>> = repository.allBookmarksFlow.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        emptyList()
    )
    val allHighlights: StateFlow<List<BookHighlightEntity>> = repository.allHighlightsFlow.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        emptyList()
    )
    val bookShelves: StateFlow<List<BookShelf>> = repository.bookShelvesFlow.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        emptyList()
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
    private var startupExternalIntentActive = false
    private var lastSavedResumeMs = 0L
    private var lastSavedResumeTrackId: String? = null
    private var trackedPlayTrackId: String? = null
    private var accumulatedPlayMs = 0L
    private var lastTickWallMs = 0L
    private var previousActiveTrack: Track? = null

    private val musicCoordinator = ShabekiMusicCoordinator(
        appContext = application,
        scope = viewModelScope,
        uiState = _uiState,
        repository = repository,
        controller = controller,
        acousticsEngine = acousticsEngine,
        lyricsRepository = lyricsRepository,
        ytmCacheManager = ytmCacheManager,
        radioBrowserProvider = radioBrowserProvider,
        navidromeProvider = navidromeProvider,
        scrobbleClient = scrobbleClient,
        playback = playback,
        rescanTrigger = rescanTrigger,
        lyricsAutoSyncEngine = container.lyricsAutoSyncEngine,
        listeningLogs = listeningLogs
    )

    private val booksCoordinator = ShabekiBooksCoordinator(
        appContext = application,
        scope = viewModelScope,
        uiState = _uiState,
        offlineBookIds = _offlineBookIds,
        repository = repository,
        controller = controller,
        archiveBooksProvider = archiveBooksProvider,
        modernBooksProvider = modernBooksProvider,
        gutendexProvider = gutendexProvider,
        librivoxProvider = librivoxProvider,
        opdsProvider = opdsProvider,
        dictionaryProvider = dictionaryProvider,
        bookCacheManager = bookCacheManager,
        readAloudEngine = readAloudEngine,
        savedBooks = savedBooks,
        bookProgressMap = bookProgressMap,
        audiobookSpeed = audiobookSpeed,
        playback = playback,
        playbackPositionMs = playbackPositionMs,
        bookShelves = bookShelves
    )

    private val settingsCoordinator = ShabekiSettingsCoordinator(
        appContext = application,
        scope = viewModelScope,
        uiState = _uiState,
        repository = repository,
        controller = controller,
        acousticsEngine = acousticsEngine,
        acoustics = acoustics,
        surfaceMode = surfaceMode,
        navidromeProvider = navidromeProvider,
        scrobbleClient = scrobbleClient,
        appUpdateManager = appUpdateManager,
        onRefreshFeaturedBooks = { booksCoordinator.refreshFeaturedBooks() }
    )

    private val discoveryCoordinator = ShabekiDiscoveryCoordinator(
        scope = viewModelScope,
        uiState = _uiState,
        repository = repository,
        hotChartsProvider = hotChartsProvider,
        ytmProvider = container.ytmProvider,
        listeningLogs = listeningLogs,
        savedBooks = savedBooks,
        bookProgressMap = bookProgressMap,
        musicCoordinator = musicCoordinator
    )

    private val migrationCoordinator by lazy {
        ShabekiPlaylistMigrationCoordinator(
            scope = viewModelScope,
            uiState = _uiState,
            repository = repository,
            migrationEngine = playlistMigrationEngine
        )
    }

    init {
        if (ShabekiPlaybackService.isServiceRunning) {
            controller.connect()
        }

        readAloudEngine.onPositionUpdated = { bookId, pos ->
            booksCoordinator.handleReadAloudPosition(bookId, pos)
        }

        _uiState.update {
            it.copy(
                radioStations = LosslessRadioProvider.BUILTIN_STATIONS,
                isLoadingFeaturedHiRes = true,
                streamCacheLimitMb = container.currentStreamCacheLimitMb
            )
        }

        viewModelScope.launch {
            playback
                .distinctUntilChangedBy { it.currentTrack?.id }
                .collect { snap ->
                    val prev = previousActiveTrack
                    val next = snap.currentTrack
                    if (prev != null && prev.id != next?.id) {
                        val playedMs = if (trackedPlayTrackId == prev.id) accumulatedPlayMs else 0L
                        musicCoordinator.commitTrackPlayProgress(prev.id, playedMs)
                        musicCoordinator.recordSkipIfEligible(prev, playedMs)
                    }
                    previousActiveTrack = next
                    if (trackedPlayTrackId != next?.id) {
                        trackedPlayTrackId = next?.id
                        accumulatedPlayMs = 0L
                        lastTickWallMs = if (snap.isPlaying) System.currentTimeMillis() else 0L
                    }
                    next?.let { active ->
                        musicCoordinator.onActiveTrackChanged(active)
                        val idx = snap.queue.indexOfFirst { it.id == active.id }.coerceAtLeast(0)
                        if (snap.repeatMode == 0 && !snap.repeatOne && snap.queue.isNotEmpty() && idx >= snap.queue.lastIndex - 1) {
                            musicCoordinator.extendQueueWithAutoplayIfNeeded(snap.queue, idx)
                        }
                    } ?: musicCoordinator.onQueueCleared()
                }
        }

        viewModelScope.launch {
            playback
                .map { snap -> snap.currentTrack?.takeIf { snap.isPlaying } }
                .distinctUntilChangedBy { it?.id }
                .collect { playingTrack ->
                    if (playingTrack != null) {
                        musicCoordinator.logTrackPlayIfNeeded(playingTrack)
                    }
                }
        }

        viewModelScope.launch {
            playback
                .distinctUntilChangedBy { it.playbackError }
                .collect { snap ->
                    val err = snap.playbackError
                    if (!err.isNullOrBlank()) {
                        val failedTrack = snap.currentTrack
                        val recovering = failedTrack?.let {
                            booksCoordinator.tryRecoverAudiobookPlayback(it, err)
                        } == true
                        if (!recovering) {
                            _uiState.update { it.copy(statusBanner = err) }
                        }
                    }
                }
        }

        // Persist audiobook progress, track resume state, and scrobble threshold periodically
        viewModelScope.launch {
            playbackPositionMs.collect { posMs ->
                booksCoordinator.onAudiobookPositionTick(posMs)
                val snap = playback.value
                val track = snap.currentTrack
                if (track != null && snap.isPlaying) {
                    val now = System.currentTimeMillis()
                    if (trackedPlayTrackId != track.id) {
                        trackedPlayTrackId = track.id
                        accumulatedPlayMs = 0L
                        lastTickWallMs = now
                    } else if (lastTickWallMs > 0L) {
                        accumulatedPlayMs += (now - lastTickWallMs).coerceIn(0L, 2000L)
                        lastTickWallMs = now
                    } else {
                        lastTickWallMs = now
                    }
                    if (track.sourceType != SourceType.AUDIOBOOK && !track.isLiveStream) {
                        musicCoordinator.maybeScrobbleTrack(track, accumulatedPlayMs)
                        if (lastSavedResumeTrackId != track.id || kotlin.math.abs(posMs - lastSavedResumeMs) >= 4000L) {
                            lastSavedResumeTrackId = track.id
                            lastSavedResumeMs = posMs
                            musicCoordinator.commitTrackPlayProgress(track.id, accumulatedPlayMs)
                            repository.saveTrackResumeState(
                                TrackResumeState(
                                    currentTrack = track,
                                    queue = snap.queue.ifEmpty { listOf(track) },
                                    positionMs = posMs,
                                    updatedAtMs = now
                                )
                            )
                        }
                    }
                } else {
                    lastTickWallMs = 0L
                }
            }
        }

        viewModelScope.launch {
            playback
                .distinctUntilChangedBy { Triple(it.currentTrack?.id, it.isPlaying, it.currentTrack?.sourceType) }
                .collect { snap ->
                    booksCoordinator.onAudiobookStateChanged(snap)
                    val track = snap.currentTrack
                    if (track != null && !snap.isPlaying && track.sourceType != SourceType.AUDIOBOOK && !track.isLiveStream) {
                        val posMs = playbackPositionMs.value
                        if (lastSavedResumeTrackId != track.id || kotlin.math.abs(posMs - lastSavedResumeMs) >= 1500L) {
                            lastSavedResumeTrackId = track.id
                            lastSavedResumeMs = posMs
                            repository.saveTrackResumeState(
                                TrackResumeState(
                                    currentTrack = track,
                                    queue = snap.queue.ifEmpty { listOf(track) },
                                    positionMs = posMs,
                                    updatedAtMs = System.currentTimeMillis()
                                )
                            )
                        }
                    }
                }
        }

        // Fast startup path: resolve surface theme + onboarding + saved track/book from a single cached snapshot
        viewModelScope.launch {
            val snap = container.awaitStartupSnapshot()
            _surfaceMode.value = snap.surfaceMode
            val cachedPalette = if (snap.onboardingCompleted && !startupExternalIntentActive &&
                snap.lastSessionMode != LastSessionMode.BOOK
            ) {
                snap.cachedAlbumBackdrop
            } else null
            _uiState.update {
                it.copy(
                    hasLoadedOnboardingState = true,
                    showWelcomeOnboarding = !snap.onboardingCompleted,
                    albumSeedColor = cachedPalette?.seed ?: it.albumSeedColor,
                    albumBackdropPalette = cachedPalette ?: it.albumBackdropPalette
                )
            }

            var startedInBookRoom = false
            if (snap.onboardingCompleted && !startupExternalIntentActive) {
                val target = SessionResumeEngine.chooseStartupTarget(
                    snap.lastSessionMode,
                    snap.trackResumeState,
                    snap.lastOpenBookId
                )
                when (target) {
                    LastSessionMode.BOOK -> {
                        val allSaved = repository.savedBooksFlow.first()
                        val progressMap = repository.bookProgressFlow.first()
                        val book = allSaved.firstOrNull { it.id == snap.lastOpenBookId }
                        if (book != null) {
                            startedInBookRoom = true
                            ShabekiWidgetProvider.updateBookState(application, book, progressMap[book.id])
                            _uiState.update { it.copy(activeRoom = ShabekiRoom.DOSTOY) }
                            if (book.mediaType == BookMediaType.EBOOK) {
                                booksCoordinator.openEbookInReader(book)
                            } else {
                                val prog = progressMap[book.id]
                                booksCoordinator.listenToAudiobook(
                                    book = book,
                                    chapterIndex = prog?.chapterIndex ?: 0,
                                    positionMs = prog?.positionMs ?: 0L,
                                    openDeckAfter = true
                                )
                            }
                        } else if (snap.trackResumeState != null) {
                            lastSavedResumeTrackId = snap.trackResumeState.currentTrack.id
                            lastSavedResumeMs = snap.trackResumeState.positionMs
                            musicCoordinator.restoreSavedTrackSession(snap.trackResumeState)
                        }
                    }
                    LastSessionMode.TRACK -> {
                        val trackResume = snap.trackResumeState
                        if (trackResume != null &&
                            (!ShabekiPlaybackService.isServiceRunning || controller.snapshot.value.currentTrack == null)
                        ) {
                            lastSavedResumeTrackId = trackResume.currentTrack.id
                            lastSavedResumeMs = trackResume.positionMs
                            musicCoordinator.restoreSavedTrackSession(trackResume)
                        }
                        if (snap.lastOpenBookId != null) {
                            launch {
                                delay(1_400L)
                                val allSaved = repository.savedBooksFlow.first()
                                val progressMap = repository.bookProgressFlow.first()
                                allSaved.firstOrNull { it.id == snap.lastOpenBookId }?.let { book ->
                                    ShabekiWidgetProvider.updateBookState(application, book, progressMap[book.id])
                                }
                            }
                        }
                    }
                    LastSessionMode.NONE -> Unit
                }
            }

            musicCoordinator.finishStartupResumeCheck()
            _uiState.update { it.copy(isStartupStateReady = true) }

            startSecondaryObservers(startedInBookRoom = startedInBookRoom)
        }

        // Quietly check GitHub Releases on every cold launch even if onboarding or external intents bypass resume.
        settingsCoordinator.markColdStartUpdateScheduled()
        viewModelScope.launch {
            delay(2_200L)
            settingsCoordinator.maybeAutoCheckAppUpdate(fromColdStart = true)
        }
    }

    private fun startSecondaryObservers(startedInBookRoom: Boolean) {
        viewModelScope.launch {
            repository.surfaceModeFlow.collect { mode ->
                _surfaceMode.value = mode
            }
        }

        viewModelScope.launch {
            repository.onboardingCompletedFlow.collect { completed ->
                _uiState.update {
                    it.copy(
                        hasLoadedOnboardingState = true,
                        showWelcomeOnboarding = !completed
                    )
                }
            }
        }

        viewModelScope.launch {
            delay(40L)

            discoveryCoordinator.initialize()

            launch(Dispatchers.Default) {
                delay(260L)
                acousticsEngine.refreshOutputDevice()
            }

            launch {
                delay(1_800L)
                val usedBytes = container.currentStreamCacheUsedBytes()
                val summary = CrashReporter.readLastCrashReportAsync(getApplication())
                _uiState.update {
                    it.copy(
                        streamCacheUsedBytes = usedBytes,
                        crashReportSummary = summary
                    )
                }
            }

            launch {
                delay(650L)
                val featured = repository.archiveOrgProvider.loadFeaturedHiResPressings()
                _uiState.update {
                    it.copy(
                        featuredHiResTracks = featured,
                        isLoadingFeaturedHiRes = false
                    )
                }
            }

            if (startedInBookRoom) {
                booksCoordinator.refreshFeaturedBooks()
            } else {
                launch {
                    delay(900L)
                    booksCoordinator.refreshFeaturedBooks()
                }
            }

            launch {
                combine(
                    repository.savedYtmTracksFlow,
                    repository.savedHiResTracksFlow,
                    rescanTrigger
                ) { savedYtm, savedHiRes, _ ->
                    savedYtm to savedHiRes
                }.collect { (savedYtm, savedHiRes) ->
                    musicCoordinator.reloadCrates(savedYtm, savedHiRes)
                }
            }

            launch {
                repository.favoriteTrackIdsFlow.collect { ids ->
                    _uiState.update { it.copy(favoriteIds = ids) }
                }
            }

            launch {
                repository.playlistsFlow.collect { pls ->
                    _uiState.update { it.copy(playlists = pls) }
                }
            }

            launch {
                repository.libraryLayoutModeFlow.collect { mode ->
                    _uiState.update { it.copy(libraryLayoutMode = mode) }
                }
            }

            launch {
                repository.importBatchesFlow.collect { batches ->
                    _uiState.update { it.copy(importBatches = batches) }
                }
            }

            launch {
                ytmCacheManager.cachedVideoIdsFlow.collect { cached ->
                    _uiState.update { it.copy(cachedVideoIds = cached) }
                }
            }

            launch {
                ytmCacheManager.downloadingIds.collect { active ->
                    _uiState.update { it.copy(downloadingVideoIds = active) }
                }
            }

            launch {
                ytmCacheManager.cacheSummaryFlow.collect { summary ->
                    _uiState.update { it.copy(cacheSummary = summary) }
                }
            }

            launch {
                ytmCacheManager.cachedTracksFlow.collect { tracks ->
                    _uiState.update { it.copy(cachedTracks = tracks) }
                }
            }

            launch {
                repository.crossfadeSecondsFlow.collect { sec ->
                    controller.setCrossfadeSeconds(sec)
                    _uiState.update { it.copy(crossfadeSeconds = sec) }
                }
            }

            launch {
                repository.lyricsMotionStyleFlow.collect { style ->
                    _uiState.update { it.copy(lyricsMotionStyle = style) }
                }
            }

            launch {
                repository.lyricsFocusModeFlow.collect { focus ->
                    _uiState.update { it.copy(lyricsFocusMode = focus) }
                }
            }

            launch {
                repository.lyricsRomanizationEnabledFlow.collect { enabled ->
                    _uiState.update { it.copy(lyricsRomanizationEnabled = enabled) }
                }
            }

            launch {
                repository.liveLyricsPillEnabledFlow.collect { enabled ->
                    _uiState.update { it.copy(liveLyricsPillEnabled = enabled) }
                }
            }

            launch {
                repository.floatingLyricsEnabledFlow.collect { enabled ->
                    _uiState.update { it.copy(floatingLyricsEnabled = enabled) }
                }
            }

            launch {
                _uiState
                    .map { it.isPlatterExpanded && it.isLyricsStageOpen }
                    .distinctUntilChanged()
                    .collect { suppressed ->
                        container.setFloatingLyricsSuppressed(suppressed)
                    }
            }

            launch {
                repository.usbBitPerfectFlow.distinctUntilChanged().collect { enabled ->
                    if (acousticsEngine.state.value.usbBitPerfectRequested != enabled) {
                        acousticsEngine.setUsbBitPerfectEnabled(enabled)
                    }
                }
            }

            launch {
                repository.listenerProfileFlow.collect { profile ->
                    _uiState.update { it.copy(listenerProfile = profile) }
                }
            }

            launch {
                repository.audioGearProfilesFlow.collect { profiles ->
                    _uiState.update { it.copy(audioGearProfiles = profiles) }
                }
            }

            launch {
                acousticsEngine.isVoiceClarityAutoActive.collect { autoActive ->
                    _uiState.update { it.copy(isVoiceClarityAutoActive = autoActive) }
                }
            }

            launch {
                acousticsEngine.resolvedTrackSpecs.collect { spec ->
                    musicCoordinator.onTrackAudioSpecResolved(spec)
                }
            }

            @OptIn(ExperimentalCoroutinesApi::class)
            launch {
                combine(
                    _uiState.map { it.isSettingsOpen && it.settingsSection == SettingsSection.ACOUSTICS }
                        .distinctUntilChanged(),
                    playback.map { it.isPlaying }.distinctUntilChanged()
                ) { acousticsVisible, isPlaying -> acousticsVisible && isPlaying }
                    .distinctUntilChanged()
                    .flatMapLatest { active ->
                        if (!active) {
                            acousticsEngine.pollLiveTelemetry(false)
                            flowOf(Unit)
                        } else {
                            kotlinx.coroutines.flow.flow {
                                while (true) {
                                    acousticsEngine.pollLiveTelemetry(true)
                                    emit(Unit)
                                    delay(45L)
                                }
                            }
                        }
                    }
                    .collect {}
            }

            launch {
                repository.streamCacheLimitMbFlow.collect { limitMb ->
                    _uiState.update { it.copy(streamCacheLimitMb = limitMb) }
                }
            }

            launch {
                repository.opdsFeedsFlow.collect { feeds ->
                    _uiState.update { it.copy(opdsFeeds = feeds) }
                }
            }

            launch {
                repository.navidromeConfigFlow.collect { cfg ->
                    _uiState.update { it.copy(navidromeConfig = cfg) }
                }
            }

            launch {
                combine(
                    repository.vinylCrackleEnabledFlow,
                    repository.vinylCrackleVolumeFlow
                ) { en, vol -> en to vol }.collect { (en, vol) ->
                    _uiState.update { it.copy(vinylCrackleEnabled = en, vinylCrackleVolume = vol) }
                }
            }

            launch {
                repository.bookMusicPairingsFlow.collect { pairings ->
                    _uiState.update { it.copy(bookMusicPairings = pairings) }
                }
            }

            launch {
                repository.scrobbleConfigFlow.collect { cfg ->
                    _uiState.update { it.copy(scrobbleConfig = cfg) }
                }
            }

            launch {
                repository.pendingScrobblesFlow.collect { pending ->
                    _uiState.update { it.copy(pendingScrobbleCount = pending.size) }
                }
            }

            launch {
                repository.wifiOnlyDownloadsFlow.collect { wifiOnly ->
                    _uiState.update { it.copy(wifiOnlyDownloads = wifiOnly) }
                }
            }

            launch {
                repository.tastePreferencesFlow.collect { prefs ->
                    discoveryCoordinator.applyTastePreferences(prefs)
                }
            }

            launch {
                repository.recentMusicSearchesFlow.collect { queries ->
                    _uiState.update { it.copy(recentMusicSearches = queries) }
                }
            }

            launch {
                repository.recentBookSearchesFlow.collect { queries ->
                    _uiState.update { it.copy(recentBookSearches = queries) }
                }
            }

            launch {
                repository.skipSignalsFlow.collect { signals ->
                    _uiState.update { it.copy(skipSignals = signals) }
                    discoveryCoordinator.updatePersonalHot()
                }
            }

            launch {
                repository.notRecommendedIdsFlow.collect { blockedIds ->
                    _uiState.update { it.copy(notRecommendedIds = blockedIds) }
                    discoveryCoordinator.updatePersonalHot()
                }
            }

            launch {
                repository.autoplayEnabledFlow.collect { enabled ->
                    _uiState.update { it.copy(autoplayEnabled = enabled) }
                }
            }

            launch {
                _uiState.map { ShabekiSettingsCoordinator.isBusyInDeckOrReader(it) }
                    .distinctUntilChanged()
                    .collect { busy ->
                        if (!busy) {
                            settingsCoordinator.maybeRevealPendingUpdatePrompt()
                        }
                    }
            }

            launch {
                combine(
                    listeningLogs,
                    savedBooks,
                    bookProgressMap,
                    _uiState.map { it.allTracks }.distinctUntilChanged(),
                    _uiState.map { it.favoriteIds }.distinctUntilChanged()
                ) { _, _, _, _, _ -> Unit }
                    .collect {
                        discoveryCoordinator.updatePersonalHot()
                    }
            }

            launch {
                savedBooks.collect { books ->
                    booksCoordinator.refreshOfflineBookSet(books)
                }
            }
        }
    }

    // ── Permissions, Navigation & Surface ──────────────────────

    fun onPermissionUpdated(granted: Boolean) = musicCoordinator.onPermissionUpdated(granted)
    fun rescanLocalLibrary() = musicCoordinator.rescanLocalLibrary()
    fun selectTab(tab: MainDestination) {
        settingsCoordinator.selectTab(tab)
        if (tab == MainDestination.SEARCH) {
            discoveryCoordinator.setSearchScope(SearchScope.MUSIC)
        }
    }
    fun selectRoom(room: ShabekiRoom) {
        settingsCoordinator.selectRoom(room)
        _uiState.update {
            it.copy(
                activeSearchScope = if (room == ShabekiRoom.MUSIC) SearchScope.MUSIC else SearchScope.BOOKS
            )
        }
    }

    fun selectMusicTasteChip(chipId: String) = discoveryCoordinator.selectMusicTasteChip(chipId)
    fun selectBookTasteChip(chipId: String) = discoveryCoordinator.selectBookTasteChip(chipId)
    fun saveTastePreferences(selectedIds: Set<String>) = discoveryCoordinator.saveTastePreferences(selectedIds)
    fun setTasteEditorVisible(visible: Boolean) = discoveryCoordinator.setTasteEditorVisible(visible)
    fun openHotSeeAll(shelfKey: String?) = discoveryCoordinator.openHotSeeAll(shelfKey)
    fun openTopChartPlaylist(playlistId: String?) = discoveryCoordinator.openTopChartPlaylist(playlistId)
    fun playTopChartPlaylist(
        playlist: TopChartPlaylist,
        startIndex: Int = 0,
        shuffle: Boolean = false,
        openPlatterAfter: Boolean = true
    ) = discoveryCoordinator.playTopChartPlaylist(playlist, startIndex, shuffle, openPlatterAfter)
    fun setSearchScope(scope: SearchScope) = discoveryCoordinator.setSearchScope(scope)
    fun playHotTrack(track: Track, queueContext: List<Track>, openPlatterAfter: Boolean = true) =
        discoveryCoordinator.playHotTrack(track, queueContext, openPlatterAfter)
    fun refreshHotCharts(forceRefresh: Boolean = true) = discoveryCoordinator.refreshAllHotCharts(forceRefresh)
    fun selectDostoyTab(tab: DostoyDestination) {
        settingsCoordinator.selectDostoyTab(tab)
        if (tab == DostoyDestination.CATALOG) {
            discoveryCoordinator.setSearchScope(SearchScope.BOOKS)
        }
    }
    // Opening a deck doesn't connect the player in the tap any more. On a cold start, connecting
    // builds the playback service, ExoPlayer and the media session on the main thread (about 55 ms
    // on the test phone), right where the opening move's first frame should be. Now Playing
    // connects once it has risen over the room (connectPlayer), and play connects by itself if it
    // is pressed sooner.
    fun openActiveDeck() {
        val audiobook = playback.value.currentTrack?.sourceType == SourceType.AUDIOBOOK && _uiState.value.activeAudiobook != null
        // The audiobook deck has no sheet to wait for: connect once its opening move is over.
        if (audiobook) {
            viewModelScope.launch {
                delay(600)
                controller.ensureConnected()
            }
        }
        settingsCoordinator.openActiveDeck(audiobook)
    }
    fun openPlatter() = settingsCoordinator.openPlatter()
    /** Called once Now Playing has risen over the room, so play is instant without slowing the rise. */
    fun connectPlayer() = controller.ensureConnected()
    fun closePlatter() = settingsCoordinator.closePlatter()
    fun openSettings(section: SettingsSection = SettingsSection.OVERVIEW) {
        settingsCoordinator.openSettings(section)
        viewModelScope.launch {
            val summary = CrashReporter.readLastCrashReportAsync(getApplication())
            val streamBytes = container.currentStreamCacheUsedBytes()
            val bookBytes = container.bookCacheManager.totalCachedBytes()
            _uiState.update {
                it.copy(
                    crashReportSummary = summary,
                    streamCacheUsedBytes = streamBytes,
                    cachedBooksBytes = bookBytes
                )
            }
        }
    }
    fun closeSettings() = settingsCoordinator.closeSettings()
    fun setSettingsSection(section: SettingsSection) = settingsCoordinator.setSettingsSection(section)
    fun openCrateWith(filter: CrateFilter, viewMode: CrateViewMode = CrateViewMode.SONGS) =
        settingsCoordinator.openCrateWith(filter, viewMode)
    fun openAcousticsInSettings() = settingsCoordinator.openSettings(SettingsSection.ACOUSTICS)
    fun toggleDeckMode() = settingsCoordinator.toggleDeckMode()
    fun setDeckMode(mode: PlatterDeckMode) = settingsCoordinator.setDeckMode(mode)
    fun cycleSurfaceMode() = settingsCoordinator.cycleSurfaceMode()
    fun setSurfaceMode(mode: SurfaceMode) = settingsCoordinator.setSurfaceMode(mode)

    fun setCrateFilter(filter: CrateFilter) {
        _uiState.update {
            it.copy(
                crateFilter = filter,
                libraryQuickHub = when (filter) {
                    CrateFilter.FAVORITES -> if (it.crateViewMode != CrateViewMode.PLAYLISTS) LibraryQuickHub.FAVORITES else LibraryQuickHub.NONE
                    CrateFilter.PLAYLISTS -> if (it.libraryQuickHub == LibraryQuickHub.IMPORTED) LibraryQuickHub.IMPORTED else LibraryQuickHub.NONE
                    else -> LibraryQuickHub.NONE
                }
            )
        }
    }

    fun setCrateViewMode(mode: CrateViewMode) {
        _uiState.update {
            it.copy(
                crateViewMode = mode,
                libraryQuickHub = if (mode != CrateViewMode.PLAYLISTS && it.libraryQuickHub == LibraryQuickHub.IMPORTED) {
                    LibraryQuickHub.NONE
                } else it.libraryQuickHub
            )
        }
    }

    fun setLibraryLayoutMode(mode: LibraryLayoutMode) = migrationCoordinator.setLibraryLayoutMode(mode)
    fun selectLibraryQuickHub(hub: LibraryQuickHub) = migrationCoordinator.selectQuickHub(hub)

    fun setCrateSort(sort: CrateSort) {
        _uiState.update { it.copy(crateSort = sort) }
    }

    fun cycleCrateSort() = settingsCoordinator.cycleCrateSort()

    fun selectCrate(crateId: String) {
        _uiState.update { it.copy(selectedCrateId = crateId) }
    }

    fun updateLibrarySearchQuery(query: String) {
        _uiState.update { it.copy(librarySearchQuery = query) }
    }

    fun setSearchSourceTab(source: SearchCatalogSource) {
        musicCoordinator.setSearchSourceTab(source)
    }

    // ── Music Playback, Search, Playlists & Caching ─────────────

    fun updateDiscoverQuery(query: String) = musicCoordinator.updateDiscoverQuery(query)
    fun searchYouTubeMusic(query: String = _uiState.value.discoverQuery, recordHistory: Boolean = false) =
        musicCoordinator.searchYouTubeMusic(query, recordHistory)
    fun removeRecentMusicSearch(query: String) = musicCoordinator.removeRecentMusicSearch(query)
    fun clearRecentMusicSearches() = musicCoordinator.clearRecentMusicSearches()
    fun openMoodInSearch(moodQuery: String, source: SearchCatalogSource = SearchCatalogSource.ALL) =
        musicCoordinator.openMoodInSearch(moodQuery, source)
    fun playAndSaveHiResTrack(
        track: Track,
        queueContext: List<Track>,
        openPlatterAfter: Boolean = false,
        searchQueryHint: String? = null
    ) = musicCoordinator.playAndSaveHiResTrack(track, queueContext, openPlatterAfter, searchQueryHint)
    fun saveHiResTrackOnly(track: Track) = musicCoordinator.saveHiResTrackOnly(track)
    fun removeSavedHiResTrack(trackId: String) = musicCoordinator.removeSavedHiResTrack(trackId)
    fun refreshFeaturedHiRes() = musicCoordinator.refreshFeaturedHiRes()
    fun playCrate(crate: AlbumCrate, startIndex: Int = 0, openPlatterAfter: Boolean = true) =
        musicCoordinator.playCrate(crate, startIndex, openPlatterAfter)
    fun playTrack(
        track: Track,
        queueContext: List<Track>,
        openPlatterAfter: Boolean = false,
        searchQueryHint: String? = null
    ) = musicCoordinator.playTrack(track, queueContext, openPlatterAfter, searchQueryHint)
    fun playAndSaveYtmTrack(
        track: Track,
        openPlatterAfter: Boolean = true,
        searchQueryHint: String? = null
    ) = musicCoordinator.playAndSaveYtmTrack(track, openPlatterAfter, searchQueryHint = searchQueryHint)
    fun saveYtmTrackOnly(track: Track) = musicCoordinator.saveYtmTrackOnly(track)
    fun removeSavedYtmTrack(trackId: String) = musicCoordinator.removeSavedYtmTrack(trackId)
    fun togglePlayPause() = musicCoordinator.togglePlayPause()
    fun seekTo(positionMs: Long) = controller.seekTo(positionMs)
    fun skipNext() = controller.skipNext()
    fun skipPrevious() = controller.skipPrevious()
    fun toggleShuffle() {
        controller.ensureConnected()
        controller.toggleShuffle()
    }
    fun toggleRepeatOne() {
        controller.ensureConnected()
        controller.toggleRepeatOne()
    }
    fun playNext(track: Track) = musicCoordinator.playNext(track)
    fun addToQueue(track: Track) = musicCoordinator.addToQueue(track)
    fun moveQueueItem(fromIndex: Int, toIndex: Int) = musicCoordinator.moveQueueItem(fromIndex, toIndex)
    fun removeQueueItem(index: Int) = musicCoordinator.removeQueueItem(index)
    fun clearQueue() = musicCoordinator.clearQueue()
    fun saveQueueAsPlaylist(name: String, note: String = "") = musicCoordinator.saveQueueAsPlaylist(name, note)
    fun toggleAutoplay() = musicCoordinator.toggleAutoplay()
    fun startRadio(track: Track, openPlatterAfter: Boolean = false) =
        musicCoordinator.startRadio(track, openPlatterAfter)
    fun markNotRecommended(track: Track) = musicCoordinator.markNotRecommended(track)
    fun undoNotRecommended() = musicCoordinator.undoNotRecommended()
    fun playWithVinylSides(tracks: List<Track>, startSideB: Boolean = false) =
        musicCoordinator.playWithVinylSides(tracks, startSideB)

    fun playExternalAudioUris(uris: List<Uri>) {
        startupExternalIntentActive = true
        musicCoordinator.playExternalAudioUris(uris)
    }

    fun setLinerNotesVisible(visible: Boolean, initialTab: Int = 0) {
        _uiState.update { it.copy(showLinerNotesSheet = visible, linerNotesTab = initialTab) }
    }

    fun openLyricsStage() {
        _uiState.update { it.copy(isLyricsStageOpen = true, showLinerNotesSheet = false) }
    }

    fun closeLyricsStage() {
        _uiState.update { it.copy(isLyricsStageOpen = false) }
    }

    fun setLyricsMotionStyle(style: LyricsMotionStyle) {
        _uiState.update { it.copy(lyricsMotionStyle = style) }
        viewModelScope.launch {
            repository.setLyricsMotionStyle(style)
        }
    }

    fun setLyricsFocusMode(enabled: Boolean) {
        _uiState.update { it.copy(lyricsFocusMode = enabled) }
        viewModelScope.launch {
            repository.setLyricsFocusMode(enabled)
        }
    }

    fun setLyricsRomanizationEnabled(enabled: Boolean) {
        _uiState.update { it.copy(lyricsRomanizationEnabled = enabled) }
        viewModelScope.launch {
            repository.setLyricsRomanizationEnabled(enabled)
        }
    }

    fun setLiveLyricsPillEnabled(enabled: Boolean) {
        _uiState.update { it.copy(liveLyricsPillEnabled = enabled) }
        viewModelScope.launch {
            repository.setLiveLyricsPillEnabled(enabled)
        }
    }

    fun setFloatingLyricsEnabled(enabled: Boolean) {
        _uiState.update { it.copy(floatingLyricsEnabled = enabled) }
        viewModelScope.launch {
            repository.setFloatingLyricsEnabled(enabled)
        }
    }

    fun nudgeLyrics(deltaMs: Long) = musicCoordinator.nudgeLyrics(deltaMs)

    fun resetLyricOffset() = musicCoordinator.resetLyricOffset()

    fun refreshActiveLyrics() = musicCoordinator.refreshActiveLyrics()

    fun saveEditedLyrics(lines: List<LyricLine>, offsetMs: Long) =
        musicCoordinator.saveEditedLyrics(lines, offsetMs)

    fun resetEditedLyrics() = musicCoordinator.resetEditedLyrics()

    fun autoSyncActiveLyrics() = musicCoordinator.autoSyncActiveLyrics()

    fun clearAutoSyncStatus() = musicCoordinator.clearAutoSyncStatus()

    fun dismissBanner() = settingsCoordinator.dismissBanner()
    fun setEqEnabled(enabled: Boolean) = settingsCoordinator.setEqEnabled(enabled)
    fun setReplayGainMode(mode: ReplayGainMode) = settingsCoordinator.setReplayGainMode(mode)
    fun setVinylCrackle(enabled: Boolean, volume: Float) = settingsCoordinator.setVinylCrackle(enabled, volume)
    fun saveScrobbleConfig(config: ScrobbleConfig) = settingsCoordinator.saveScrobbleConfig(config)
    fun testScrobbleConnection(config: ScrobbleConfig) = settingsCoordinator.testScrobbleConnection(config)
    fun flushPendingScrobbles() = settingsCoordinator.flushPendingScrobbles()
    fun shiftLedgerMonth(deltaMonths: Long) = settingsCoordinator.shiftLedgerMonth(deltaMonths)

    /** The main colour of a track's cover, for things printed in it; null when it has no cover. */
    suspend fun coverSeedColor(track: Track): Color? = repository.extractAlbumSeedColor(track)

    fun setBookPlaylistPairing(bookId: String, playlistId: String?) = booksCoordinator.setBookPlaylistPairing(bookId, playlistId)

    fun shareMonthRecord(context: Context, record: MonthRecord, reading: Boolean) {
        viewModelScope.launch {
            renderMonthShareCard(context, record, reading)
                .onSuccess { uri ->
                    val side = if (reading) "in books" else "in music"
                    launchImageShare(context, uri, "My ${record.monthName} ${record.yearLabel} $side")
                }
                .onFailure { err -> showStatusMessage("Share failed: ${err.message ?: "error"}") }
        }
    }

    fun shareTrackCard(context: Context, track: Track) {
        viewModelScope.launch {
            ShareCardRenderer.renderTrackShareCard(context, track)
                .onSuccess { uri -> launchImageShare(context, uri, "${track.title}, ${track.artist}") }
                .onFailure { err -> showStatusMessage("Share failed: ${err.message ?: "error"}") }
        }
    }

    fun shareLyricQuoteCard(context: Context, track: Track, lines: List<String>) {
        viewModelScope.launch {
            ShareCardRenderer.renderLyricShareCard(context, track, lines)
                .onSuccess { uri -> launchImageShare(context, uri, "${track.title}, ${track.artist}") }
                .onFailure { err -> showStatusMessage("Share failed: ${err.message ?: "error"}") }
        }
    }

    fun shareBookCard(context: Context, book: BookItem, progress: BookProgress?) {
        viewModelScope.launch {
            ShareCardRenderer.renderBookShareCard(context, book, progress)
                .onSuccess { uri -> launchImageShare(context, uri, "${book.title}, ${book.author}") }
                .onFailure { err -> showStatusMessage("Share failed: ${err.message ?: "error"}") }
        }
    }

    private fun launchImageShare(context: Context, uri: Uri, title: String) {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "image/png"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_TEXT, "$title, shared from Shabeki")
            // Lets the system's share sheet read the picture too, so it can show it.
            clipData = ClipData.newRawUri(null, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(intent, "Share card").apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(chooser) }
            .onFailure { showStatusMessage("No app available to share image") }
    }
    fun setStreamCacheLimitMb(limitMb: Int) {
        val normalized = CacheLimitPolicy.normalizeLimitMb(limitMb)
        settingsCoordinator.setStreamCacheLimitMb(normalized)
        viewModelScope.launch {
            container.enforceUnifiedCacheLimit(normalized)
            val booksList = repository.savedBooksFlow.first()
            booksCoordinator.refreshOfflineBookSet(booksList)
            _uiState.update {
                it.copy(
                    streamCacheUsedBytes = container.currentStreamCacheUsedBytes(),
                    cachedBooksBytes = container.bookCacheManager.totalCachedBytes()
                )
            }
        }
    }

    fun setWifiOnlyDownloads(enabled: Boolean) = settingsCoordinator.setWifiOnlyDownloads(enabled)

    fun clearAllCaches() {
        viewModelScope.launch {
            container.clearStreamCache()
            ytmCacheManager.clearCache()
            booksCoordinator.clearBookCache()
            hotChartsProvider.clearCache()
            discoveryCoordinator.refreshAllHotCharts(forceRefresh = true)
            _uiState.update {
                it.copy(
                    streamCacheUsedBytes = 0L,
                    cachedBooksBytes = 0L,
                    statusBanner = "Cleared streamed and downloaded offline caches"
                )
            }
        }
    }

    fun clearStreamCache() {
        viewModelScope.launch {
            container.clearStreamCache()
            _uiState.update {
                it.copy(
                    streamCacheUsedBytes = 0L,
                    statusBanner = "Cleared stream buffer cache"
                )
            }
        }
    }

    fun refreshCrashReportSummary() {
        viewModelScope.launch {
            val summary = CrashReporter.readLastCrashReportAsync(getApplication())
            _uiState.update { it.copy(crashReportSummary = summary) }
        }
    }

    fun shareLastCrashReport(context: Context) {
        viewModelScope.launch {
            CrashReporter.buildShareIntentAsync(context)
                .onSuccess { intent ->
                    runCatching { context.startActivity(intent) }
                        .onFailure { showStatusMessage("No app available to share crash report") }
                }
                .onFailure { err ->
                    showStatusMessage(err.message ?: "No crash report recorded")
                }
        }
    }

    fun clearLastCrashReport(context: Context) {
        viewModelScope.launch {
            CrashReporter.clearLastCrashReportAsync(context)
            _uiState.update {
                it.copy(
                    crashReportSummary = null,
                    statusBanner = "Cleared saved crash report"
                )
            }
        }
    }

    fun sharePlaylist(context: Context, playlist: ShabekiPlaylist) {
        viewModelScope.launch {
            PlaylistShareCodec.buildShareIntentAsync(context, playlist)
                .onSuccess { intent ->
                    runCatching { context.startActivity(intent) }
                        .onFailure { showStatusMessage("No app available to share playlist file") }
                }
                .onFailure { err ->
                    showStatusMessage("Share failed: ${err.message ?: "error"}")
                }
        }
    }

    fun exportPlaylistCsv(context: Context, playlist: ShabekiPlaylist) {
        viewModelScope.launch {
            PlaylistShareCodec.buildExportCsvIntentAsync(context, playlist)
                .onSuccess { intent ->
                    runCatching { context.startActivity(intent) }
                        .onFailure { showStatusMessage("No app available to export CSV") }
                }
                .onFailure { err ->
                    showStatusMessage("Export failed: ${err.message ?: "error"}")
                }
        }
    }

    fun openImportPlaylistSheet() = migrationCoordinator.openImportSheet()
    fun closeImportPlaylistSheet() = migrationCoordinator.closeImportSheet()
    fun resetImportPlaylistState() = migrationCoordinator.resetImportState()
    fun updateImportPlaylistName(name: String) = migrationCoordinator.updateEditableName(name)
    fun readPlaylistLinkForImport(url: String) = migrationCoordinator.readLink(url)
    fun readPlaylistFileForImport(rawText: String, fileName: String) = migrationCoordinator.readFile(rawText, fileName)
    fun readPlainTextForImport(rawText: String, playlistName: String) = migrationCoordinator.readPlainText(rawText, playlistName)
    fun confirmPlaylistMigration() = migrationCoordinator.confirmAndStartMigration()
    fun cancelPlaylistMigration() = migrationCoordinator.cancelMigration()
    fun resyncImportedPlaylist(playlist: ShabekiPlaylist) = migrationCoordinator.resyncPlaylist(playlist)
    fun resyncAllImportedPlaylists() = migrationCoordinator.resyncAllImportedPlaylists()
    fun openManageImports() = migrationCoordinator.openManageImports()
    fun closeManageImports() = migrationCoordinator.closeManageImports()
    fun undoLastImport() = migrationCoordinator.undoLastImport()
    fun deleteImportsByPlatform(platform: String, label: String) = migrationCoordinator.deleteImportsByPlatform(platform, label)
    fun deleteAllImports() = migrationCoordinator.deleteAllImports()

    fun importPlaylistJson(rawJson: String) {
        viewModelScope.launch {
            val localTracks = _uiState.value.allTracks
            val decoded = withContext(Dispatchers.Default) {
                PlaylistShareCodec.decodePlaylist(rawJson, localLibrary = localTracks)
            }
            decoded.onSuccess { imported ->
                repository.createPlaylistWithTracks(
                    name = imported.playlist.name,
                    note = imported.playlist.note,
                    tracks = imported.playlist.tracks
                )
                val msg = buildString {
                    append("Imported playlist '${imported.playlist.name}' (${imported.playlist.tracks.size} songs)")
                    if (imported.metadataOnlyLocalTracks > 0) {
                        append(", ${imported.metadataOnlyLocalTracks} local files missing")
                    }
                }
                _uiState.update { it.copy(statusBanner = msg) }
            }.onFailure { err ->
                _uiState.update { it.copy(statusBanner = "Import failed: ${err.message ?: "Invalid file"}") }
            }
        }
    }

    fun completeWelcomeOnboarding() {
        _uiState.update { it.copy(showWelcomeOnboarding = false) }
        viewModelScope.launch { repository.setOnboardingCompleted(true) }
    }

    fun replayWelcomeOnboarding() {
        settingsCoordinator.closeSettings()
        _uiState.update { it.copy(showWelcomeOnboarding = true) }
    }
    fun setUsbBitPerfectEnabled(enabled: Boolean) = settingsCoordinator.setUsbBitPerfectEnabled(enabled)
    fun setBandLevel(index: Int, mb: Int) = settingsCoordinator.setBandLevel(index, mb)
    fun applyEqPreset(name: String) = settingsCoordinator.applyEqPreset(name)
    fun setBassBoost(strength: Int) = settingsCoordinator.setBassBoost(strength)
    fun setSpeedAndPitch(speed: Float, pitch: Float) = settingsCoordinator.setSpeedAndPitch(speed, pitch)
    fun refreshAudioDevices() = acousticsEngine.refreshOutputDevice()

    // ── Listener Pass, Gear Profiles & Pure-Kotlin DSP Controls ──

    fun saveListenerProfile(
        profile: ListenerProfile,
        pickedAvatarUri: Uri? = null,
        removeAvatar: Boolean = false
    ) = settingsCoordinator.saveListenerProfile(profile, pickedAvatarUri, removeAvatar)

    fun updateListenerAvatar(uri: Uri?) = settingsCoordinator.updateListenerAvatar(uri)
    fun setGuestModePauseHistory(paused: Boolean) = settingsCoordinator.setGuestModePauseHistory(paused)

    fun saveAudioGearProfile(
        name: String,
        outputDeviceType: String? = acoustics.value.outputDeviceType,
        autoApplyOnConnect: Boolean = true,
        existingId: String? = null
    ) = settingsCoordinator.saveAudioGearProfile(name, outputDeviceType, autoApplyOnConnect, existingId)

    fun applyAudioGearProfile(profile: AudioGearProfile) = settingsCoordinator.applyAudioGearProfile(profile)
    fun toggleAudioGearAutoApply(profileId: String, autoApply: Boolean) =
        settingsCoordinator.toggleAudioGearAutoApply(profileId, autoApply)
    fun deleteAudioGearProfile(profileId: String) = settingsCoordinator.deleteAudioGearProfile(profileId)

    fun importAutoEqText(rawText: String, fileName: String? = null) =
        settingsCoordinator.importAutoEqText(rawText, fileName)
    fun clearAutoEq() = settingsCoordinator.clearAutoEq()

    fun setCrossfeed(config: CrossfeedConfig) = settingsCoordinator.setCrossfeed(config)
    fun setVoiceClarity(config: VoiceClarityConfig) = settingsCoordinator.setVoiceClarity(config)
    fun setStage3DConfig(config: Stage3DConfig) = settingsCoordinator.setStage3DConfig(config, immediate = false)
    fun setStage3DEnabled(enabled: Boolean) = settingsCoordinator.setStage3DEnabled(enabled)
    fun selectStage3DPreset(preset: Stage3DPreset) = settingsCoordinator.selectStage3DPreset(preset)
    fun setStage3DWallMaterial(material: Stage3DWallMaterial) = settingsCoordinator.setStage3DWallMaterial(material)
    fun updateStage3DParams(
        azimuthDeg: Float? = null,
        elevationDeg: Float? = null,
        width: Float? = null,
        depth: Float? = null,
        roomSize: Float? = null,
        roomAmount: Float? = null,
        wallMaterial: Stage3DWallMaterial? = null,
        speakerSafe: Boolean? = null
    ) = settingsCoordinator.updateStage3DParams(
        azimuthDeg = azimuthDeg,
        elevationDeg = elevationDeg,
        width = width,
        depth = depth,
        roomSize = roomSize,
        roomAmount = roomAmount,
        wallMaterial = wallMaterial,
        speakerSafe = speakerSafe
    )
    fun setMonoBass(config: MonoBassConfig) = settingsCoordinator.setMonoBass(config)
    fun setTapeWarmth(config: TapeWarmthConfig) = settingsCoordinator.setTapeWarmth(config)
    fun setEightD(config: EightDRotationConfig) = settingsCoordinator.setEightD(config)
    fun setSurround3D(config: Surround3DConfig) = settingsCoordinator.setSurround3D(config)

    /** Now Playing quick toggle. Turning on with no level left picks the Natural preset. */
    fun toggleSurround3D() {
        val current = acoustics.value.surround3D
        val next = when {
            current.isActive -> current.copy(enabled = false)
            current.intensity > 0.005f -> current.copy(enabled = true)
            else -> current.withPreset(Surround3DPreset.NATURAL)
        }
        setSurround3D(next)
    }
    fun setLoudnessBoostDb(db: Float) = settingsCoordinator.setLoudnessBoostDb(db)

    fun setCompareOriginal(active: Boolean) = settingsCoordinator.setCompareOriginal(active)
    fun updateLogNote(entryId: Long, note: String) = musicCoordinator.updateLogNote(entryId, note)
    fun toggleFavorite(trackId: String) = musicCoordinator.toggleFavorite(trackId)

    fun requestAddToPlaylist(track: Track) {
        _uiState.update { it.copy(playlistPickerTrack = track) }
    }

    fun dismissPlaylistPicker() {
        _uiState.update { it.copy(playlistPickerTrack = null) }
    }

    fun createPlaylist(name: String, note: String = "", initialTrack: Track? = null) =
        musicCoordinator.createPlaylist(name, note, initialTrack)
    fun renamePlaylist(id: String, name: String, note: String = "") =
        musicCoordinator.renamePlaylist(id, name, note)
    fun deletePlaylist(id: String) = musicCoordinator.deletePlaylist(id)
    fun addTrackToPlaylist(playlistId: String, track: Track) = musicCoordinator.addTrackToPlaylist(playlistId, track)
    fun removeTrackFromPlaylist(playlistId: String, trackId: String) =
        musicCoordinator.removeTrackFromPlaylist(playlistId, trackId)
    fun movePlaylistTrack(playlistId: String, fromIndex: Int, toIndex: Int) =
        musicCoordinator.movePlaylistTrack(playlistId, fromIndex, toIndex)
    fun toggleOfflineYtmTrack(track: Track) = musicCoordinator.toggleOfflineYtmTrack(track)
    fun removeCachedYtmTrack(videoId: String) = musicCoordinator.removeCachedYtmTrack(videoId)
    fun toggleOfflineCollection(syncKey: String, tracks: List<Track>, label: String) =
        musicCoordinator.toggleOfflineCollection(syncKey, tracks, label)
    suspend fun exportBackupJson(): String = repository.exportBackupJson()
    fun importBackupJson(rawJson: String) = settingsCoordinator.importBackupJson(rawJson)

    fun showStatusMessage(message: String) {
        _uiState.update { it.copy(statusBanner = message) }
    }

    fun clearYtmCache() = musicCoordinator.clearYtmCache()

    // ── In-App Updates ──────────────────────────────────────────

    fun checkForAppUpdate() = settingsCoordinator.checkForAppUpdate(userInitiated = true)
    fun openAppUpdateSheet() = settingsCoordinator.openAppUpdateSheet()
    fun dismissAppUpdateSheet(snoozeThisVersion: Boolean = false) =
        settingsCoordinator.dismissAppUpdateSheet(snoozeThisVersion)
    fun startAppUpdateDownload(launcherContext: android.content.Context? = null) =
        settingsCoordinator.startAppUpdateDownload(launcherContext)
    fun cancelAppUpdateDownload() = settingsCoordinator.cancelAppUpdateDownload()
    fun installDownloadedUpdate(launcherContext: android.content.Context? = null) =
        settingsCoordinator.installDownloadedUpdate(launcherContext)
    fun retryAppUpdate(launcherContext: android.content.Context? = null) =
        settingsCoordinator.retryAppUpdate(launcherContext)
    fun openUpdateReleaseInBrowser(launcherContext: android.content.Context? = null) =
        settingsCoordinator.openReleaseInBrowser(launcherContext)
    fun onAppResumedForUpdate() = settingsCoordinator.onAppResumedForUpdate()

    // ── OPDS & Navidrome Sources ────────────────────────────────

    fun addOpdsFeed(title: String, url: String) = settingsCoordinator.addOpdsFeed(title, url)
    fun toggleOpdsFeed(id: String, enabled: Boolean) = settingsCoordinator.toggleOpdsFeed(id, enabled)
    fun removeOpdsFeed(id: String) = settingsCoordinator.removeOpdsFeed(id)
    fun saveNavidromeConfig(config: NavidromeConfig) = settingsCoordinator.saveNavidromeConfig(config)
    fun testNavidromeConnection(config: NavidromeConfig) = settingsCoordinator.testNavidromeConnection(config)

    // ── Dostoy Reading Room & Audiobook Player ──────────────────

    fun refreshFeaturedBooks() = booksCoordinator.refreshFeaturedBooks()
    fun updateBookSearchQuery(query: String) = booksCoordinator.updateBookSearchQuery(query)
    fun setBookSearchFilter(filter: DostoyCatalogFilter) = booksCoordinator.setBookSearchFilter(filter)
    fun setBookSearchLanguage(language: BookLanguageFilter) = booksCoordinator.setBookSearchLanguage(language)
    fun searchBooks(query: String = _uiState.value.bookSearchQuery, recordHistory: Boolean = false) =
        booksCoordinator.searchBooks(query, recordHistory)
    fun removeRecentBookSearch(query: String) = booksCoordinator.removeRecentBookSearch(query)
    fun clearRecentBookSearches() = booksCoordinator.clearRecentBookSearches()
    fun loadMoreBooks() = booksCoordinator.loadMoreBooks()
    fun searchBooksQuickTopic(
        topicQuery: String,
        filter: DostoyCatalogFilter = DostoyCatalogFilter.ALL,
        language: BookLanguageFilter = BookLanguageFilter.ALL
    ) = booksCoordinator.searchBooksQuickTopic(topicQuery, filter, language)
    fun openBookDetail(book: BookItem) = booksCoordinator.openBookDetail(book)
    fun selectBookEdition(book: BookItem, edition: BookEdition) = booksCoordinator.selectBookEdition(book, edition)
    fun dismissBookDetail() = booksCoordinator.dismissBookDetail()
    fun toggleSaveBook(book: BookItem) = booksCoordinator.toggleSaveBook(book)
    fun toggleOfflineBook(book: BookItem) = booksCoordinator.toggleOfflineBook(book)
    fun setReaderTheme(theme: ReaderSurfaceTheme) = settingsCoordinator.setReaderTheme(theme)
    fun changeReaderFontSize(sizeSp: Int) = settingsCoordinator.changeReaderFontSize(sizeSp)
    fun setReaderPrefs(prefs: ReaderPrefs) = settingsCoordinator.setReaderPrefs(prefs)
    fun recordReadingPaceSample(sampleWpm: Int) = settingsCoordinator.recordReadingPaceSample(sampleWpm)
    fun resetMeasuredReadingPace() = settingsCoordinator.resetMeasuredReadingPace()
    fun setAudiobookSpeed(speed: Float) =
        settingsCoordinator.setAudiobookSpeed(speed, playback.value.currentTrack?.sourceType)
    fun clearBookCache() = booksCoordinator.clearBookCache()
    fun resumeBook(book: BookItem) = booksCoordinator.resumeBook(book)

    fun importLocalBook(uri: Uri, displayName: String?) =
        booksCoordinator.importLocalBooks(listOf(uri to displayName), openFirstIfSingle = false)

    fun importLocalBooks(files: List<Pair<Uri, String?>>, openFirstIfSingle: Boolean = false) {
        if (openFirstIfSingle && files.isNotEmpty()) startupExternalIntentActive = true
        booksCoordinator.importLocalBooks(files, openFirstIfSingle)
    }

    fun attachLocalEbookToBook(book: BookItem, uri: Uri, displayName: String?) =
        booksCoordinator.attachLocalEbookToBook(book, uri, displayName)
    fun attachLocalAudioToBook(book: BookItem, files: List<Pair<Uri, String?>>) =
        booksCoordinator.attachLocalAudioToBook(book, files)
    fun openEbookInReader(book: BookItem, targetPosition: ReadingPosition? = null) =
        booksCoordinator.openEbookInReader(book, targetPosition)
    fun dismissCoverTitlePage() = booksCoordinator.dismissCoverTitlePage()
    fun closeEbookReader() = booksCoordinator.closeEbookReader()
    fun saveReaderProgress(position: ReadingPosition) = booksCoordinator.saveReaderProgress(position)
    fun setBookFinished(book: BookItem, finished: Boolean) = booksCoordinator.setBookFinished(book, finished)
    fun recordActiveReadingSeconds(seconds: Long) = booksCoordinator.recordActiveReadingSeconds(seconds)
    fun toggleBookBookmark(
        bookId: String,
        chapterIndex: Int,
        scrollOffset: Int,
        chapterTitle: String,
        excerpt: String,
        exists: Boolean
    ) = booksCoordinator.toggleBookBookmark(bookId, chapterIndex, scrollOffset, chapterTitle, excerpt, exists)

    fun saveHighlight(selection: ReaderSelection, colorId: String, note: String, chapterTitle: String) =
        booksCoordinator.saveHighlight(selection, colorId, note, chapterTitle)
    fun updateHighlight(highlightId: Long, note: String, colorId: String) =
        booksCoordinator.updateHighlight(highlightId, note, colorId)
    fun updateHighlightNote(highlightId: Long, note: String) =
        booksCoordinator.updateHighlightNote(highlightId, note)
    fun updateHighlightColor(highlightId: Long, colorId: String) =
        booksCoordinator.updateHighlightColor(highlightId, colorId)
    fun deleteHighlight(highlightId: Long) = booksCoordinator.deleteHighlight(highlightId)
    fun deleteBookmark(entity: BookBookmarkEntity) = booksCoordinator.deleteBookmark(entity)

    // ── Notes Notebook, Author Profile, Book Shelves, Album & Artist Pages ──

    fun openNotesNotebook() = booksCoordinator.openNotesNotebook()
    fun dismissNotesNotebook() = booksCoordinator.dismissNotesNotebook()
    fun openNotebookHighlight(entity: BookHighlightEntity) = booksCoordinator.openNotebookHighlight(entity)
    fun openNotebookBookmark(entity: BookBookmarkEntity) = booksCoordinator.openNotebookBookmark(entity)

    fun openAuthorProfile(authorName: String, seedBook: BookItem? = null) =
        booksCoordinator.openAuthorProfile(authorName, seedBook)
    fun retryAuthorProfile() = booksCoordinator.retryAuthorProfile()
    fun dismissAuthorProfile() = booksCoordinator.dismissAuthorProfile()

    fun openBookShelf(shelfId: String) = booksCoordinator.openBookShelf(shelfId)
    fun dismissBookShelf() = booksCoordinator.dismissBookShelf()
    fun openBookShelfPicker(book: BookItem) = booksCoordinator.openBookShelfPicker(book)
    fun dismissBookShelfPicker() = booksCoordinator.dismissBookShelfPicker()
    fun createBookShelf(name: String, note: String = "", initialBook: BookItem? = null) =
        booksCoordinator.createBookShelf(name, note, initialBook)
    fun createShelfAndAddBook(name: String, book: BookItem) =
        booksCoordinator.createShelfAndAddBook(name, book)
    fun renameBookShelf(id: String, name: String, note: String = "") =
        booksCoordinator.renameBookShelf(id, name, note)
    fun deleteBookShelf(id: String) = booksCoordinator.deleteBookShelf(id)
    fun toggleBookInShelf(shelfId: String, book: BookItem) =
        booksCoordinator.toggleBookInShelf(shelfId, book)
    fun removeBookFromShelf(shelfId: String, bookId: String) =
        booksCoordinator.removeBookFromShelf(shelfId, bookId)
    fun moveBookInShelf(shelfId: String, fromIndex: Int, toIndex: Int) =
        booksCoordinator.moveBookInShelf(shelfId, fromIndex, toIndex)

    fun openAlbumDetail(seedTrack: Track) = musicCoordinator.openAlbumDetail(seedTrack)
    fun openAlbumDetail(crate: AlbumCrate) = musicCoordinator.openAlbumDetail(crate)
    fun openAlbumDetail(summary: ArtistAlbumSummary) = musicCoordinator.openAlbumDetail(summary)
    fun retryAlbumDetail() = musicCoordinator.retryAlbumDetail()
    fun dismissAlbumDetail() = musicCoordinator.dismissAlbumDetail()

    fun openArtistProfile(artistName: String, artistBrowseId: String? = null, seedTrack: Track? = null) =
        musicCoordinator.openArtistProfile(artistName, artistBrowseId, seedTrack)
    fun retryArtistProfile() = musicCoordinator.retryArtistProfile()
    fun dismissArtistProfile() = musicCoordinator.dismissArtistProfile()
    fun lookupDictionaryWord(rawSelection: String) = booksCoordinator.lookupDictionaryWord(rawSelection)
    fun dismissDictionaryLookup() = booksCoordinator.dismissDictionaryLookup()

    fun listenToAudiobook(
        book: BookItem,
        chapterIndex: Int = 0,
        positionMs: Long = 0L,
        openDeckAfter: Boolean = true
    ) = booksCoordinator.listenToAudiobook(book, chapterIndex, positionMs, openDeckAfter)

    fun openAudiobookDeck() {
        _uiState.update { it.copy(isAudiobookDeckExpanded = true, isPlatterExpanded = false) }
    }

    fun closeAudiobookDeck() {
        _uiState.update { it.copy(isAudiobookDeckExpanded = false) }
    }

    fun seekAudiobookRelative(deltaMs: Long) = booksCoordinator.seekAudiobookRelative(deltaMs)
    fun selectAudiobookChapter(chapterIndex: Int) = booksCoordinator.selectAudiobookChapter(chapterIndex)
    fun setSleepTimer(option: SleepTimerOption) = controller.setSleepTimer(option)
    fun startReadAloudFromPage(chapterIndex: Int, itemIndex: Int, charOffset: Int) =
        booksCoordinator.startReadAloudFromPage(chapterIndex, itemIndex, charOffset)
    fun toggleReadAloudPlayPause() = readAloudEngine.togglePlayPause()
    fun previousReadAloudSentence() = readAloudEngine.previousSentence()
    fun nextReadAloudSentence() = readAloudEngine.nextSentence()
    fun setReadAloudSpeed(speed: Float) = readAloudEngine.setSpeed(speed)
    fun stopReadAloud() = readAloudEngine.stop()
    fun setCrossfadeSeconds(seconds: Int) = settingsCoordinator.setCrossfadeSeconds(seconds)
    fun resolveCoverResId(name: String?): Int = repository.resolveCoverResId(name)
}
