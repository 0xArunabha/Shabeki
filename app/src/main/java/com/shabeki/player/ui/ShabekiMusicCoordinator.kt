package com.shabeki.player.ui

import android.content.Context
import android.net.Uri
import com.shabeki.player.audio.AcousticsEngine
import com.shabeki.player.audio.ShabekiController
import com.shabeki.player.audio.ResolvedTrackAudioSpec
import com.shabeki.player.data.ShabekiRepository
import com.shabeki.player.data.lyrics.AutoSyncStatus
import com.shabeki.player.data.lyrics.LyricsAutoSyncEngine
import com.shabeki.player.data.lyrics.LyricsRepository
import com.shabeki.player.data.model.AlbumCrate
import com.shabeki.player.data.model.AlbumDetailState
import com.shabeki.player.data.model.ArtistAlbumSummary
import com.shabeki.player.data.model.ArtistProfileState
import com.shabeki.player.data.model.CatalogPageAggregator
import com.shabeki.player.data.model.RelatedArtistSummary
import com.shabeki.player.data.model.LastSessionMode
import com.shabeki.player.data.model.ListeningLogEntry
import com.shabeki.player.data.model.LyricLine
import com.shabeki.player.data.model.LyricsResult
import com.shabeki.player.data.model.MainDestination
import com.shabeki.player.data.model.PendingScrobble
import com.shabeki.player.data.model.PlaybackSnapshot
import com.shabeki.player.data.model.SearchCatalogSource
import com.shabeki.player.data.model.SearchScope
import com.shabeki.player.data.model.SourceType
import com.shabeki.player.data.model.Track
import com.shabeki.player.data.model.TrackResumeState
import com.shabeki.player.data.source.ExternalAudioHelper
import com.shabeki.player.data.source.FlacHeaderProber
import com.shabeki.player.data.source.NavidromeProvider
import com.shabeki.player.data.source.NavidromeSearchResult
import com.shabeki.player.data.source.RadioBrowserProvider
import com.shabeki.player.data.source.RadioSearchResult
import com.shabeki.player.data.source.RecommendationEngine
import com.shabeki.player.data.source.ScrobbleClient
import com.shabeki.player.data.source.YouTubeMusicProvider
import com.shabeki.player.data.source.YtmArtistPage
import com.shabeki.player.data.source.YtmArtistRelease
import com.shabeki.player.data.source.YtmCacheManager
import kotlinx.coroutines.flow.first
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
import java.util.Calendar

internal class ShabekiMusicCoordinator(
    private val appContext: Context,
    private val scope: CoroutineScope,
    private val uiState: MutableStateFlow<ShabekiUiState>,
    private val repository: ShabekiRepository,
    private val controller: ShabekiController,
    private val acousticsEngine: AcousticsEngine,
    private val lyricsRepository: LyricsRepository,
    private val ytmCacheManager: YtmCacheManager,
    private val radioBrowserProvider: RadioBrowserProvider,
    private val navidromeProvider: NavidromeProvider,
    private val scrobbleClient: ScrobbleClient,
    private val playback: StateFlow<PlaybackSnapshot>,
    private val rescanTrigger: MutableStateFlow<Int>,
    private val lyricsAutoSyncEngine: LyricsAutoSyncEngine? = null,
    private val listeningLogs: StateFlow<List<ListeningLogEntry>>? = null
) {
    private sealed interface MusicOverlayEntry {
        data class Album(val state: AlbumDetailState, val seedTrack: Track?) : MusicOverlayEntry
        data class Artist(val state: ArtistProfileState, val seedTrack: Track?) : MusicOverlayEntry
    }

    private var lastLoggedTrackId: String? = null
    private var currentLogRowId: Long = 0L
    private var lastScrobbledTrackId: String? = null
    private var reloadCratesJob: Job? = null
    private var offsetSaveJob: Job? = null
    private var ytmSearchJob: Job? = null
    private var activeTrackJob: Job? = null
    private var lyricsRefreshJob: Job? = null
    private var autoSyncJob: Job? = null
    private var startRadioJob: Job? = null
    private var autoplayJob: Job? = null
    private var albumLoadJob: Job? = null
    private var artistLoadJob: Job? = null
    private var activeAlbumSeedTrack: Track? = null
    private var activeArtistSeedTrack: Track? = null
    private val musicOverlayStack = ArrayDeque<MusicOverlayEntry>()
    private var radioSeedVideoId: String? = null
    private var radioContinuationToken: String? = null
    private var radioRelatedBrowseId: String? = null
    private var searchSeedQuery: String? = null
    private val triedAutoplaySeedIds = HashSet<String>()
    private var lastNotRecommendedIds: Set<String> = emptySet()

    init {
        // Saved lyrics with line timing only are looked up again for word timing in the background;
        // when they arrive for the record that is playing, the lyric card switches over to them.
        scope.launch {
            lyricsRepository.lyricsUpgraded.collect { trackId ->
                if (playback.value.currentTrack?.id != trackId) return@collect
                val upgraded = lyricsRepository.getCachedLyrics(trackId) ?: return@collect
                uiState.update {
                    it.copy(
                        lyrics = upgraded.lines,
                        lyricsSynced = upgraded.isSynced,
                        lyricsSourceLabel = upgraded.sourceLabel,
                        lyricOffsetMs = upgraded.offsetMs
                    )
                }
            }
        }
    }
    private var lastYtmQuery: String? = null
    private var lastArchiveQueryKey: String? = null
    private var lastRadioQuery: String? = null
    private var lastNavidromeQuery: String? = null

    @Volatile
    var hasCustomSessionLoaded: Boolean = false

    @Volatile
    var isStartupResumePending: Boolean = true
    private var lastHandledTrackId: String? = null

    fun finishStartupResumeCheck() {
        isStartupResumePending = false
        if (playback.value.currentTrack == null && !hasCustomSessionLoaded) {
            val firstTracks = uiState.value.crates.firstOrNull()?.tracks.orEmpty()
            if (firstTracks.isNotEmpty()) {
                stageInitialTrack(firstTracks)
            }
        }
    }

    fun reloadCrates(
        savedYtm: List<Track> = emptyList(),
        savedHiRes: List<Track> = emptyList()
    ) {
        reloadCratesJob?.cancel()
        reloadCratesJob = scope.launch {
            val enrichedHiRes = repository.archiveOrgProvider.attachCachedSpecs(savedHiRes)
            val crates = repository.loadLocalAndSampleCrates(savedYtm, enrichedHiRes)
            val flattened = withContext(Dispatchers.Default) {
                crates.flatMap { it.tracks }
            }
            val localCnt = flattened.count { it.sourceType == SourceType.LOCAL }
            val ytmCnt = flattened.count { it.sourceType == SourceType.YTM }
            val hiResCnt = flattened.count { it.sourceType == SourceType.ARCHIVE_ORG }
            uiState.update { state ->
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
            if (playback.value.currentTrack == null && !hasCustomSessionLoaded && !isStartupResumePending) {
                val firstTracks = crates.firstOrNull()?.tracks.orEmpty()
                if (firstTracks.isNotEmpty()) {
                    stageInitialTrack(firstTracks)
                }
            }
        }
    }

    fun restoreSavedTrackSession(resumeState: TrackResumeState) {
        hasCustomSessionLoaded = true
        isStartupResumePending = false
        val idx = resumeState.queue.indexOfFirst { it.id == resumeState.currentTrack.id }.coerceAtLeast(0)
        controller.stageQueue(
            tracks = resumeState.queue,
            startIndex = idx,
            startPositionMs = resumeState.positionMs,
            forceStage = true
        )
        onActiveTrackChanged(resumeState.currentTrack)
    }

    fun playExternalAudioUris(uris: List<Uri>) {
        if (uris.isEmpty()) return
        hasCustomSessionLoaded = true
        scope.launch {
            val tracks = withContext(Dispatchers.IO) {
                uris.mapNotNull { ExternalAudioHelper.buildTrackFromUri(appContext, it) }
            }
            if (tracks.isEmpty()) {
                uiState.update { it.copy(statusBanner = "Could not open the selected audio file") }
                return@launch
            }
            controller.playQueue(tracks, 0)
            repository.saveTrackResumeState(
                TrackResumeState(
                    currentTrack = tracks.first(),
                    queue = tracks,
                    positionMs = 0L,
                    updatedAtMs = System.currentTimeMillis()
                )
            )
            uiState.update {
                it.copy(
                    isPlatterExpanded = true,
                    statusBanner = "Playing '${tracks.first().title}'"
                )
            }
        }
    }

    private fun stageInitialTrack(tracks: List<Track>) {
        controller.stageQueue(tracks, 0)
        onActiveTrackChanged(tracks.first())
    }

    fun onPermissionUpdated(granted: Boolean) {
        uiState.update { it.copy(hasAudioPermission = granted) }
        if (granted) {
            rescanLocalLibrary()
        }
    }

    fun rescanLocalLibrary() {
        rescanTrigger.update { it + 1 }
    }

    fun loadTopRadioBrowser() {
        scope.launch {
            uiState.update { it.copy(isSearchingRadio = true, radioSearchError = null) }
            val res = radioBrowserProvider.loadTopStations()
            uiState.update {
                it.copy(
                    radioBrowserResults = res.tracks,
                    isSearchingRadio = false,
                    radioSearchError = res.errorMessage
                )
            }
        }
    }

    fun updateDiscoverQuery(query: String) {
        uiState.update { it.copy(discoverQuery = query) }
        ytmSearchJob?.cancel()
        val trimmed = query.trim()
        if (trimmed.length >= 2) {
            ytmSearchJob = scope.launch {
                delay(240L)
                searchYouTubeMusic(query)
            }
        } else {
            val activeTab = uiState.value.searchSourceTab
            uiState.update { reduceShortDiscoverQuery(it) }
            if (trimmed.isEmpty()) {
                when (activeTab) {
                    SearchCatalogSource.RADIO -> if (uiState.value.radioBrowserResults.isEmpty()) loadTopRadioBrowser()
                    SearchCatalogSource.NAVIDROME -> if (uiState.value.navidromeResults.isEmpty()) searchYouTubeMusic("")
                    else -> Unit
                }
            }
        }
    }

    fun setSearchSourceTab(source: SearchCatalogSource) {
        uiState.update { it.copy(searchSourceTab = source) }
        val query = uiState.value.discoverQuery
        val trimmed = query.trim()
        if (source == SearchCatalogSource.RADIO && trimmed.isEmpty() && uiState.value.radioBrowserResults.isEmpty()) {
            loadTopRadioBrowser()
        } else if (source == SearchCatalogSource.NAVIDROME && trimmed.isEmpty() && uiState.value.navidromeResults.isEmpty()) {
            searchYouTubeMusic("")
        } else if (trimmed.length >= 2) {
            searchYouTubeMusic(query)
        }
    }

    fun searchYouTubeMusic(
        query: String = uiState.value.discoverQuery,
        recordHistory: Boolean = false
    ) {
        val trimmed = query.trim()
        val tab = uiState.value.searchSourceTab
        if (recordHistory && trimmed.length >= 2) {
            scope.launch { repository.recordMusicSearch(trimmed) }
        }
        if (trimmed.isEmpty()) {
            if (tab == SearchCatalogSource.RADIO) {
                loadTopRadioBrowser()
            } else if (tab == SearchCatalogSource.NAVIDROME) {
                scope.launch {
                    uiState.update { it.copy(isSearchingNavidrome = true, navidromeError = null) }
                    val res = navidromeProvider.loadNewestTracks()
                    uiState.update {
                        it.copy(
                            navidromeResults = res.tracks,
                            isSearchingNavidrome = false,
                            navidromeError = res.errorMessage
                        )
                    }
                }
            }
            return
        }
        ytmSearchJob?.cancel()
        val queryKey = trimmed.lowercase(java.util.Locale.ROOT)
        val archiveMaxItems = if (tab == SearchCatalogSource.ARCHIVE_ORG) 8 else 4
        val archiveKey = "$queryKey:$archiveMaxItems"
        val deepArchiveKey = "$queryKey:8"

        val stateSnapshot = uiState.value
        val needYtm = (tab == SearchCatalogSource.ALL || tab == SearchCatalogSource.YTM) &&
            !(lastYtmQuery == queryKey && stateSnapshot.ytmResults.isNotEmpty())
        val needArchive = (tab == SearchCatalogSource.ALL || tab == SearchCatalogSource.ARCHIVE_ORG) &&
            !((lastArchiveQueryKey == archiveKey || (archiveMaxItems == 4 && lastArchiveQueryKey == deepArchiveKey)) &&
                stateSnapshot.archiveOrgResults.isNotEmpty())
        val needRadio = (tab == SearchCatalogSource.ALL || tab == SearchCatalogSource.RADIO) &&
            !(lastRadioQuery == queryKey && (stateSnapshot.radioBrowserResults.isNotEmpty() || stateSnapshot.radioSearchError == null))
        val ndCfg = stateSnapshot.navidromeConfig
        val needNavidrome = ((tab == SearchCatalogSource.NAVIDROME) ||
            (tab == SearchCatalogSource.ALL && ndCfg.enabled && ndCfg.isConfigured)) &&
            !(lastNavidromeQuery == queryKey && (stateSnapshot.navidromeResults.isNotEmpty() || stateSnapshot.navidromeError == null))

        uiState.update {
            it.copy(
                discoverQuery = query,
                isSearchingYtm = needYtm,
                isSearchingArchiveOrg = needArchive,
                isSearchingRadio = needRadio,
                isSearchingNavidrome = needNavidrome,
                radioSearchError = if (needRadio) null else it.radioSearchError,
                navidromeError = if (needNavidrome) null else it.navidromeError
            )
        }
        if (!needYtm && !needArchive && !needRadio && !needNavidrome) return

        // Launch each source independently so YTM renders immediately (~250-500ms)
        // without blocking on slower Archive.org, Radio Browser, or Navidrome lookups.
        ytmSearchJob = scope.launch {
            if (needYtm) {
                launch {
                    val ytmList = repository.ytmProvider.search(trimmed)
                    if (ytmList.isNotEmpty()) lastYtmQuery = queryKey
                    uiState.update {
                        it.copy(
                            ytmResults = ytmList,
                            isSearchingYtm = false
                        )
                    }
                }
            }
            if (needArchive) {
                launch {
                    val iaList = repository.archiveOrgProvider.search(trimmed, maxItems = archiveMaxItems)
                    if (iaList.isNotEmpty()) lastArchiveQueryKey = archiveKey
                    uiState.update {
                        it.copy(
                            archiveOrgResults = iaList,
                            isSearchingArchiveOrg = false
                        )
                    }
                }
            }
            if (needRadio) {
                launch {
                    val rbRes = radioBrowserProvider.searchWithResult(trimmed)
                    if (rbRes.errorMessage == null) lastRadioQuery = queryKey
                    uiState.update {
                        it.copy(
                            radioBrowserResults = rbRes.tracks,
                            isSearchingRadio = false,
                            radioSearchError = rbRes.errorMessage
                        )
                    }
                }
            }
            if (needNavidrome) {
                launch {
                    val ndRes = navidromeProvider.searchWithResult(trimmed)
                    if (ndRes.errorMessage == null) lastNavidromeQuery = queryKey
                    uiState.update {
                        it.copy(
                            navidromeResults = ndRes.tracks,
                            isSearchingNavidrome = false,
                            navidromeError = ndRes.errorMessage
                        )
                    }
                }
            }
        }
    }

    fun openMoodInSearch(moodQuery: String, source: SearchCatalogSource = SearchCatalogSource.ALL) {
        uiState.update {
            it.copy(
                currentTab = MainDestination.SEARCH,
                activeSearchScope = SearchScope.MUSIC,
                isPlatterExpanded = false,
                searchSourceTab = source,
                discoverQuery = moodQuery
            )
        }
        searchYouTubeMusic(moodQuery, recordHistory = true)
    }

    fun removeRecentMusicSearch(query: String) {
        scope.launch { repository.removeMusicSearch(query) }
    }

    fun clearRecentMusicSearches() {
        scope.launch { repository.clearMusicSearches() }
    }

    fun playAndSaveHiResTrack(
        track: Track,
        queueContext: List<Track>,
        openPlatterAfter: Boolean = false,
        searchQueryHint: String? = null
    ) {
        scope.launch {
            repository.saveHiResTrackToCrate(track)
        }
        playTrack(track, queueContext, openPlatterAfter = openPlatterAfter, searchQueryHint = searchQueryHint)
    }

    fun saveHiResTrackOnly(track: Track) {
        scope.launch {
            repository.saveHiResTrackToCrate(track)
            uiState.update { it.copy(statusBanner = "Saved '${track.title}'") }
        }
    }

    fun removeSavedHiResTrack(trackId: String) {
        scope.launch {
            repository.removeSavedHiResTrack(trackId)
        }
    }

    // ── Album Detail & Artist Profile ───────────────────────────

    fun openAlbumDetail(seedTrack: Track) {
        val albumTitle = seedTrack.album.trim().ifBlank { return }
        val artistName = seedTrack.artist.trim()
        openAlbumDetailInternal(
            albumTitle = albumTitle,
            artistName = artistName,
            seedTrack = seedTrack,
            extraTracks = emptyList(),
            yearLabel = seedTrack.yearLabel,
            albumIdHint = seedTrack.folderName.takeIf { seedTrack.sourceType == SourceType.NAVIDROME && it.isNotBlank() }
        )
    }

    fun openAlbumDetail(crate: AlbumCrate) {
        val seed = crate.tracks.firstOrNull() ?: return
        val albumTitle = crate.title.trim().ifBlank { seed.album.trim() }.ifBlank { return }
        val artistName = crate.artist.trim().ifBlank { seed.artist.trim() }
        openAlbumDetailInternal(
            albumTitle = albumTitle,
            artistName = artistName,
            seedTrack = seed,
            extraTracks = crate.tracks,
            yearLabel = crate.year.ifBlank { seed.yearLabel },
            albumIdHint = seed.folderName.takeIf { seed.sourceType == SourceType.NAVIDROME && it.isNotBlank() }
        )
    }

    fun openAlbumDetail(summary: ArtistAlbumSummary) {
        val albumTitle = summary.title.trim().ifBlank { summary.seedTrack.album.trim() }.ifBlank { return }
        val artistName = summary.artist.trim().ifBlank { summary.seedTrack.artist.trim() }
        openAlbumDetailInternal(
            albumTitle = albumTitle,
            artistName = artistName,
            seedTrack = summary.seedTrack,
            extraTracks = emptyList(),
            yearLabel = summary.yearLabel,
            albumIdHint = summary.remoteAlbumId
        )
    }

    private fun openAlbumDetailInternal(
        albumTitle: String,
        artistName: String,
        seedTrack: Track,
        extraTracks: List<Track>,
        yearLabel: String,
        albumIdHint: String?
    ) {
        albumLoadJob?.cancel()
        val currentState = uiState.value
        val curArtist = currentState.artistProfileState
        if (curArtist != null) {
            musicOverlayStack.addLast(MusicOverlayEntry.Artist(curArtist, activeArtistSeedTrack))
        } else if (currentState.albumDetailState == null) {
            musicOverlayStack.clear()
        }
        activeAlbumSeedTrack = seedTrack
        val localTracks = (extraTracks + CatalogPageAggregator.findLocalAlbumTracks(
            allTracks = currentState.allTracks,
            crates = currentState.crates,
            albumTitle = albumTitle,
            artistName = artistName
        )).distinctBy { it.id }
        val needsRemote = seedTrack.sourceType == SourceType.NAVIDROME ||
            seedTrack.sourceType == SourceType.ARCHIVE_ORG ||
            seedTrack.sourceType == SourceType.YTM
        val key = "${seedTrack.sourceType.name}:${albumIdHint ?: "$artistName|$albumTitle"}"
        val initialState = AlbumDetailState(
            key = key,
            title = albumTitle,
            artist = artistName,
            artistBrowseId = seedTrack.artistBrowseId,
            artworkUri = seedTrack.artworkUri,
            localCoverRes = seedTrack.localCoverRes,
            yearLabel = yearLabel,
            sourceType = seedTrack.sourceType,
            albumId = albumIdHint,
            tracks = localTracks,
            isLoading = needsRemote,
            errorMessage = null
        )
        uiState.update {
            it.copy(
                albumDetailState = initialState,
                artistProfileState = null
            )
        }
        if (needsRemote) {
            loadRemoteAlbumTracks(initialState, seedTrack)
        }
    }

    fun retryAlbumDetail() {
        val current = uiState.value.albumDetailState ?: return
        val seed = activeAlbumSeedTrack ?: current.tracks.firstOrNull() ?: return
        albumLoadJob?.cancel()
        uiState.update { state ->
            state.copy(albumDetailState = state.albumDetailState?.copy(isLoading = true, errorMessage = null))
        }
        loadRemoteAlbumTracks(current, seed)
    }

    fun dismissAlbumDetail() {
        albumLoadJob?.cancel()
        val prev = musicOverlayStack.removeLastOrNull()
        uiState.update {
            when (prev) {
                is MusicOverlayEntry.Artist -> {
                    activeArtistSeedTrack = prev.seedTrack
                    it.copy(albumDetailState = null, artistProfileState = prev.state)
                }
                is MusicOverlayEntry.Album -> {
                    activeAlbumSeedTrack = prev.seedTrack
                    it.copy(albumDetailState = prev.state, artistProfileState = null)
                }
                null -> it.copy(albumDetailState = null, artistProfileState = null)
            }
        }
    }

    private fun loadRemoteAlbumTracks(initial: AlbumDetailState, seed: Track) {
        albumLoadJob = scope.launch {
            var errorMsg: String? = null
            val remoteTracks: List<Track> = try {
                when (seed.sourceType) {
                    SourceType.NAVIDROME -> {
                        val albumId = initial.albumId ?: seed.folderName.takeIf { it.isNotBlank() }
                        if (albumId.isNullOrBlank()) {
                            emptyList()
                        } else {
                            navidromeProvider.loadAlbumTracks(albumId).getOrElse { err ->
                                errorMsg = err.message ?: "Could not load this album."
                                emptyList()
                            }
                        }
                    }
                    SourceType.ARCHIVE_ORG -> {
                        val identifier = extractArchiveIdentifier(seed)
                        if (identifier.isNullOrBlank()) {
                            emptyList()
                        } else {
                            repository.archiveOrgProvider.loadFullAlbum(identifier).getOrElse { err ->
                                errorMsg = err.message ?: "Could not load this album."
                                emptyList()
                            }
                        }
                    }
                    SourceType.YTM -> {
                        val browseId = initial.albumId?.takeIf {
                            it.startsWith("MPRE") || it.startsWith("OLAK")
                        }
                        val browsed = if (browseId != null) {
                            repository.ytmProvider.loadBrowseTracks(browseId, limit = YouTubeMusicProvider.ALBUM_TRACK_LIMIT)
                        } else {
                            emptyList()
                        }
                        if (browsed.isNotEmpty()) {
                            browsed
                        } else {
                            val query = "${initial.artist} ${initial.title}".trim()
                            val candidates = repository.ytmProvider.search(query)
                            CatalogPageAggregator.filterTracksForAlbum(
                                candidates = candidates,
                                albumTitle = initial.title,
                                artistName = initial.artist
                            )
                        }
                    }
                    else -> emptyList()
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (err: Throwable) {
                errorMsg = err.message ?: "Could not load this album."
                emptyList()
            }

            val merged = (remoteTracks + initial.tracks).distinctBy { it.id }
            val resolvedError = when {
                merged.isNotEmpty() -> null
                errorMsg != null -> "Could not load this album. Check your connection and try again."
                else -> "No songs found for this album right now."
            }
            uiState.update { state ->
                if (state.albumDetailState?.key != initial.key) {
                    state
                } else {
                    state.copy(
                        albumDetailState = state.albumDetailState.copy(
                            tracks = if (remoteTracks.isNotEmpty()) {
                                (remoteTracks + initial.tracks.filter { local -> remoteTracks.none { it.id == local.id } })
                            } else {
                                initial.tracks
                            },
                            artworkUri = state.albumDetailState.artworkUri ?: remoteTracks.firstOrNull()?.artworkUri,
                            yearLabel = state.albumDetailState.yearLabel.ifBlank { remoteTracks.firstOrNull()?.yearLabel.orEmpty() },
                            isLoading = false,
                            errorMessage = resolvedError
                        )
                    )
                }
            }
        }
    }

    fun openArtistProfile(
        artistName: String,
        artistBrowseId: String? = null,
        seedTrack: Track? = null
    ) {
        val trimmed = artistName.trim()
        if (trimmed.isEmpty()) return
        artistLoadJob?.cancel()
        val currentState = uiState.value
        val curAlbum = currentState.albumDetailState
        val curArtist = currentState.artistProfileState
        if (curAlbum != null) {
            musicOverlayStack.addLast(MusicOverlayEntry.Album(curAlbum, activeAlbumSeedTrack))
        } else if (curArtist != null) {
            musicOverlayStack.addLast(MusicOverlayEntry.Artist(curArtist, activeArtistSeedTrack))
        } else {
            musicOverlayStack.clear()
        }
        activeArtistSeedTrack = seedTrack
        val effectiveBrowseId = artistBrowseId?.takeIf { it.isNotBlank() } ?: seedTrack?.artistBrowseId
        val snapshot = CatalogPageAggregator.buildArtistSnapshot(
            artistName = trimmed,
            artistBrowseId = effectiveBrowseId,
            allTracks = currentState.allTracks,
            crates = currentState.crates,
            logs = listeningLogs?.value.orEmpty()
        ).copy(
            artworkUri = seedTrack?.artworkUri,
            localCoverRes = seedTrack?.localCoverRes,
            isLoading = true,
            errorMessage = null
        )
        uiState.update {
            it.copy(
                artistProfileState = snapshot,
                albumDetailState = null
            )
        }
        loadRemoteArtistCatalog(trimmed, effectiveBrowseId, snapshot.key, seedTrack)
    }

    fun retryArtistProfile() {
        val current = uiState.value.artistProfileState ?: return
        artistLoadJob?.cancel()
        uiState.update { state ->
            state.copy(artistProfileState = state.artistProfileState?.copy(isLoading = true, errorMessage = null))
        }
        loadRemoteArtistCatalog(current.artistName, current.artistBrowseId, current.key, activeArtistSeedTrack)
    }

    fun dismissArtistProfile() {
        artistLoadJob?.cancel()
        val prev = musicOverlayStack.removeLastOrNull()
        uiState.update {
            when (prev) {
                is MusicOverlayEntry.Album -> {
                    activeAlbumSeedTrack = prev.seedTrack
                    it.copy(artistProfileState = null, albumDetailState = prev.state)
                }
                is MusicOverlayEntry.Artist -> {
                    activeArtistSeedTrack = prev.seedTrack
                    it.copy(artistProfileState = prev.state, albumDetailState = null)
                }
                null -> it.copy(artistProfileState = null, albumDetailState = null)
            }
        }
    }

    private fun loadRemoteArtistCatalog(
        artistName: String,
        artistBrowseId: String?,
        requestKey: String,
        seedTrack: Track?
    ) {
        artistLoadJob = scope.launch {
            val year = Calendar.getInstance().get(Calendar.YEAR).toString()
            var fetchError = false
            val page = try {
                repository.ytmProvider.loadArtistPage(
                    artistBrowseId = artistBrowseId,
                    artistName = artistName,
                    targetYear = year,
                    limit = 20
                )
            } catch (ce: CancellationException) {
                throw ce
            } catch (_: Throwable) {
                fetchError = true
                YtmArtistPage()
            }
            val resolvedBrowseId = page.artistBrowseId ?: artistBrowseId
            val onlineAlbums = page.albums.map { it.toArtistAlbumSummary(resolvedBrowseId) }
            val onlineSingles = page.singles.map { it.toArtistAlbumSummary(resolvedBrowseId) }
            val onlineRelatedArtists = page.relatedArtists.map { rel ->
                RelatedArtistSummary(
                    browseId = rel.browseId,
                    name = rel.name,
                    subscriberText = rel.subscriberText,
                    artworkUri = rel.artworkUri
                )
            }
            val currentState = uiState.value
            val rebuilt = CatalogPageAggregator.buildArtistSnapshot(
                artistName = CatalogPageAggregator.artistNameAfterLoad(artistName, page.artistName),
                artistBrowseId = resolvedBrowseId,
                allTracks = currentState.allTracks,
                crates = currentState.crates,
                logs = listeningLogs?.value.orEmpty(),
                onlineTracks = page.topSongs,
                recentOnline = page.recentReleases,
                onlineArtworkUri = page.artworkUri,
                description = page.description,
                subscriberText = page.subscriberText,
                onlineAlbums = onlineAlbums,
                onlineSingles = onlineSingles,
                onlineRelatedArtists = onlineRelatedArtists
            )
            val hasAnyOnline = page.topSongs.isNotEmpty() ||
                page.recentReleases.isNotEmpty() ||
                onlineAlbums.isNotEmpty() ||
                onlineSingles.isNotEmpty() ||
                onlineRelatedArtists.isNotEmpty()
            uiState.update { state ->
                if (state.artistProfileState?.key != requestKey) {
                    state
                } else {
                    state.copy(
                        artistProfileState = rebuilt.copy(
                            key = requestKey,
                            artworkUri = rebuilt.artworkUri ?: seedTrack?.artworkUri,
                            localCoverRes = rebuilt.localCoverRes ?: seedTrack?.localCoverRes,
                            isLoading = false,
                            errorMessage = if (fetchError && !hasAnyOnline) {
                                "Could not load online songs. Check your connection and try again."
                            } else {
                                null
                            }
                        )
                    )
                }
            }

            // Needs up to two more requests, so the page is shown first and this section follows.
            val recentTracks = try {
                repository.ytmProvider.loadRecentReleaseTracks(page, year)
            } catch (ce: CancellationException) {
                throw ce
            } catch (_: Throwable) {
                emptyList()
            }
            if (recentTracks.isNotEmpty()) {
                uiState.update { state ->
                    val open = state.artistProfileState
                    if (open?.key != requestKey) {
                        state
                    } else {
                        state.copy(artistProfileState = open.copy(recentReleases = recentTracks))
                    }
                }
            }
        }
    }

    private fun YtmArtistRelease.toArtistAlbumSummary(artistBrowseId: String?): ArtistAlbumSummary {
        val seed = Track(
            id = "ytm_rel_$browseId",
            title = title,
            artist = artist,
            album = title,
            catalogNumber = "",
            sideCode = "",
            durationMs = 0L,
            sourceType = SourceType.YTM,
            mediaUri = "",
            artworkUri = artworkUri,
            yearLabel = yearLabel,
            artistBrowseId = artistBrowseId
        )
        return ArtistAlbumSummary(
            id = "ytm_rel_$browseId",
            title = title,
            artist = artist,
            yearLabel = yearLabel,
            artworkUri = artworkUri,
            localCoverRes = null,
            seedTrack = seed,
            trackCount = 0,
            browseId = browseId,
            isSingle = isSingle
        )
    }

    private fun extractArchiveIdentifier(track: Track): String? {
        track.folderName.takeIf { it.isNotBlank() }?.let { return it }
        ARCHIVE_IDENTIFIER_REGEX.find(track.mediaUri)?.groupValues?.getOrNull(1)?.let { return it }
        track.artworkUri?.let { art ->
            ARCHIVE_IMG_REGEX.find(art)?.groupValues?.getOrNull(1)?.let { return it }
        }
        return null
    }

    fun refreshFeaturedHiRes() {
        scope.launch {
            uiState.update { it.copy(isLoadingFeaturedHiRes = true) }
            val featured = repository.archiveOrgProvider.loadFeaturedHiResPressings()
            uiState.update {
                it.copy(featuredHiResTracks = featured, isLoadingFeaturedHiRes = false)
            }
        }
    }

    fun playCrate(crate: AlbumCrate, startIndex: Int = 0, openPlatterAfter: Boolean = true) {
        if (crate.tracks.isEmpty()) return
        resetRadioSession()
        hasCustomSessionLoaded = true
        controller.playQueue(crate.tracks, startIndex)
        scope.launch { repository.setLastSessionMode(LastSessionMode.TRACK) }
        uiState.update {
            it.copy(
                selectedCrateId = crate.id,
                isPlatterExpanded = openPlatterAfter,
                statusBanner = null,
                undoNotRecommendedTrackId = null
            )
        }
    }

    fun playWithVinylSides(tracks: List<Track>, startSideB: Boolean = false) {
        if (tracks.isEmpty()) return
        resetRadioSession()
        hasCustomSessionLoaded = true
        controller.playWithVinylSides(tracks, startSideB = startSideB)
        scope.launch { repository.setLastSessionMode(LastSessionMode.TRACK) }
        uiState.update {
            it.copy(
                statusBanner = if (startSideB) "Playing second half" else "Playing in halves",
                undoNotRecommendedTrackId = null
            )
        }
    }

    fun playTrack(
        track: Track,
        queueContext: List<Track>,
        openPlatterAfter: Boolean = false,
        searchQueryHint: String? = null
    ) {
        resetRadioSession()
        searchSeedQuery = searchQueryHint?.trim()?.takeIf { it.isNotEmpty() }
        hasCustomSessionLoaded = true
        val normalizedQueue = queueContext.ifEmpty { listOf(track) }
        val idx = normalizedQueue.indexOfFirst { it.id == track.id }.takeIf { it >= 0 } ?: 0
        controller.playQueue(normalizedQueue, idx)
        scope.launch { repository.setLastSessionMode(LastSessionMode.TRACK) }
        uiState.update {
            it.copy(
                isPlatterExpanded = if (openPlatterAfter) true else it.isPlatterExpanded,
                statusBanner = null,
                undoNotRecommendedTrackId = null
            )
        }
        val snap = playback.value
        if (normalizedQueue.size == 1 && uiState.value.autoplayEnabled && snap.repeatMode == 0 && !snap.repeatOne) {
            extendQueueWithAutoplayIfNeeded(normalizedQueue, 0)
        }
    }

    fun playNext(track: Track) {
        hasCustomSessionLoaded = true
        controller.playNext(track)
        uiState.update { it.copy(statusBanner = "Playing '${track.title}' next") }
    }

    fun addToQueue(track: Track) {
        hasCustomSessionLoaded = true
        controller.addToQueue(track)
        uiState.update { it.copy(statusBanner = "Added '${track.title}' to queue") }
    }

    fun moveQueueItem(fromIndex: Int, toIndex: Int) {
        controller.moveQueueItem(fromIndex, toIndex)
    }

    fun removeQueueItem(index: Int) {
        controller.removeQueueItem(index)
    }

    fun clearQueue() {
        resetRadioSession()
        controller.clearQueue()
        uiState.update { it.copy(statusBanner = "Cleared playback queue", undoNotRecommendedTrackId = null) }
    }

    fun toggleAutoplay() {
        val next = !uiState.value.autoplayEnabled
        scope.launch { repository.setAutoplayEnabled(next) }
        uiState.update {
            it.copy(
                autoplayEnabled = next,
                statusBanner = if (next) "Autoplay radio enabled" else "Autoplay radio paused",
                undoNotRecommendedTrackId = null
            )
        }
    }

    fun startRadio(seedTrack: Track, openPlatterAfter: Boolean = false) {
        if (seedTrack.sourceType == SourceType.AUDIOBOOK || seedTrack.isLiveStream) return
        resetRadioSession()
        hasCustomSessionLoaded = true
        uiState.update {
            it.copy(
                statusBanner = "Starting radio from '${seedTrack.title}'…",
                undoNotRecommendedTrackId = null
            )
        }
        startRadioJob = scope.launch {
            try {
                val state = uiState.value
                val vid = seedTrack.ytmVideoId
                    ?: runCatching {
                        repository.ytmProvider.search("${seedTrack.title} ${seedTrack.artist}".trim())
                            .firstOrNull()?.ytmVideoId
                    }.getOrNull()

                val radioPage = vid?.let { id ->
                    runCatching { repository.ytmProvider.loadRadioQueue(id, limit = 25) }.getOrNull()
                }
                if (radioPage != null) {
                    radioSeedVideoId = radioPage.seedVideoId
                    radioContinuationToken = radioPage.continuationToken
                    radioRelatedBrowseId = radioPage.relatedBrowseId
                    triedAutoplaySeedIds += radioPage.seedVideoId
                }

                var rawCandidates = radioPage?.tracks.orEmpty()
                if (rawCandidates.isEmpty()) {
                    rawCandidates = runCatching { repository.getCachedRelatedSongs(seedTrack.id, 20) }
                        .getOrDefault(emptyList())
                }
                if (rawCandidates.isEmpty() && state.allTracks.isNotEmpty()) {
                    val primaryArtist = RecommendationEngine.parseArtists(seedTrack.artist)
                        .firstOrNull()?.lowercase().orEmpty()
                    rawCandidates = state.allTracks.filter {
                        it.id != seedTrack.id &&
                            it.sourceType != SourceType.AUDIOBOOK &&
                            (primaryArtist.isNotEmpty() && it.artist.lowercase().contains(primaryArtist))
                    }
                }

                val filtered = filterForPlaybackQueue(rawCandidates, listOf(seedTrack), state)
                if (filtered.isNotEmpty() && seedTrack.id.isNotBlank()) {
                    runCatching { repository.cacheRelatedSongs(seedTrack.id, filtered) }
                }

                val queue = listOf(seedTrack) + filtered
                controller.playQueue(queue, 0)
                scope.launch { repository.setLastSessionMode(LastSessionMode.TRACK) }
                uiState.update {
                    it.copy(
                        isPlatterExpanded = if (openPlatterAfter) true else it.isPlatterExpanded,
                        statusBanner = if (filtered.isNotEmpty()) {
                            "Radio queued (${filtered.size} similar songs)"
                        } else {
                            "Playing '${seedTrack.title}'"
                        },
                        undoNotRecommendedTrackId = null
                    )
                }
            } catch (ce: CancellationException) {
                throw ce
            }
        }
    }

    fun extendQueueWithAutoplayIfNeeded(anchorQueue: List<Track>, anchorIndex: Int) {
        val state = uiState.value
        if (!state.autoplayEnabled) return
        if (anchorQueue.isEmpty() || anchorIndex < (anchorQueue.lastIndex - 1).coerceAtLeast(0)) return
        val current = anchorQueue.getOrNull(anchorIndex) ?: return
        if (current.sourceType == SourceType.AUDIOBOOK || current.isLiveStream) return
        if (autoplayJob?.isActive == true) return

        autoplayJob = scope.launch {
            try {
                val freshBatch = resolveFourStageAutoplayBatch(anchorQueue, anchorIndex, uiState.value)
                if (freshBatch.isNotEmpty()) {
                    controller.appendTracksToQueue(freshBatch)
                }
            } catch (ce: CancellationException) {
                throw ce
            }
        }
    }

    private suspend fun resolveFourStageAutoplayBatch(
        anchorQueue: List<Track>,
        anchorIndex: Int,
        state: ShabekiUiState
    ): List<Track> {
        val mutedArtists = computeMutedArtists(state)
        val recentSkipped = computeRecentSkippedIds(state)

        // Stage 1: Continuation page from active YouTube Radio session
        val activeCont = radioContinuationToken
        if (!activeCont.isNullOrBlank()) {
            val page = runCatching {
                repository.ytmProvider.loadRadioQueue(radioSeedVideoId.orEmpty(), continuation = activeCont, limit = 20)
            }.getOrNull()
            radioContinuationToken = page?.continuationToken
            if (page?.relatedBrowseId != null) radioRelatedBrowseId = page.relatedBrowseId
            val kept = RecommendationEngine.filterQueueCandidates(
                candidates = page?.tracks.orEmpty(),
                existingQueue = anchorQueue,
                notRecommendedIds = state.notRecommendedIds,
                mutedArtists = mutedArtists,
                recentSkippedIds = recentSkipped
            )
            if (kept.isNotEmpty()) return kept.take(15)
        }

        // Stage 2: Walk backward through ExoPlayer queue for untried music seeds (RDAMVM<vid>)
        for (idx in anchorIndex.coerceIn(0, anchorQueue.lastIndex) downTo 0) {
            val candidateSeed = anchorQueue[idx]
            if (candidateSeed.sourceType == SourceType.AUDIOBOOK || candidateSeed.isLiveStream) {
                continue
            }
            val seedKey = candidateSeed.ytmVideoId ?: candidateSeed.id
            if (!triedAutoplaySeedIds.add(seedKey)) continue

            val vid = candidateSeed.ytmVideoId
                ?: runCatching {
                    repository.ytmProvider.search("${candidateSeed.title} ${candidateSeed.artist}".trim())
                        .firstOrNull()?.ytmVideoId
                }.getOrNull()

            if (!vid.isNullOrBlank()) {
                val page = runCatching {
                    repository.ytmProvider.loadRadioQueue(vid, limit = 25)
                }.getOrNull()
                if (page != null) {
                    radioSeedVideoId = page.seedVideoId
                    radioContinuationToken = page.continuationToken
                    if (page.relatedBrowseId != null) radioRelatedBrowseId = page.relatedBrowseId
                    val kept = RecommendationEngine.filterQueueCandidates(
                        candidates = page.tracks,
                        existingQueue = anchorQueue,
                        notRecommendedIds = state.notRecommendedIds,
                        mutedArtists = mutedArtists,
                        recentSkippedIds = recentSkipped
                    )
                    if (kept.isNotEmpty()) {
                        runCatching { repository.cacheRelatedSongs(candidateSeed.id, kept) }
                        return kept.take(15)
                    }
                }
            }
        }

        // Stage 3: Related Browse endpoint extracted from /youtubei/v1/next
        val relBrowseId = radioRelatedBrowseId
        if (!relBrowseId.isNullOrBlank()) {
            val related = runCatching {
                repository.ytmProvider.loadBrowseTracks(relBrowseId, limit = 20)
            }.getOrDefault(emptyList())
            val kept = RecommendationEngine.filterQueueCandidates(
                candidates = related,
                existingQueue = anchorQueue,
                notRecommendedIds = state.notRecommendedIds,
                mutedArtists = mutedArtists,
                recentSkippedIds = recentSkipped
            )
            if (kept.isNotEmpty()) return kept.take(15)
        }

        // Stage 4: Genre/vibe YTM search fallback + artist catalog + ranked same-genre offline library fallback
        val fallbackSeed = anchorQueue.getOrNull(anchorIndex) ?: anchorQueue.lastOrNull()
        if (fallbackSeed != null) {
            val activeHint = searchSeedQuery.orEmpty()
            val genreQuery = RecommendationEngine.buildGenreContinuationQuery(fallbackSeed, activeHint)
            val genreSongs = if (genreQuery.isNotBlank()) {
                runCatching { repository.ytmProvider.search(genreQuery) }.getOrDefault(emptyList())
            } else {
                emptyList()
            }
            val year = Calendar.getInstance().get(Calendar.YEAR).toString()
            val artistSongs = runCatching {
                repository.ytmProvider.loadArtistPage(fallbackSeed.artistBrowseId, fallbackSeed.artist, year, limit = 15).topSongs
            }.getOrDefault(emptyList())
            val cachedRel = runCatching { repository.getCachedRelatedSongs(fallbackSeed.id, 15) }
                .getOrDefault(emptyList())
            val rawLibraryFallback = state.allTracks.filter { it.sourceType != SourceType.AUDIOBOOK && !it.isLiveStream }
            val rankedLibraryFallback = RecommendationEngine.rankSameGenreOrArtistTracks(
                seed = fallbackSeed,
                candidates = rawLibraryFallback,
                searchQuery = activeHint
            )
            val kept = RecommendationEngine.filterQueueCandidates(
                candidates = (genreSongs + artistSongs + cachedRel + rankedLibraryFallback),
                existingQueue = anchorQueue,
                notRecommendedIds = state.notRecommendedIds,
                mutedArtists = mutedArtists,
                recentSkippedIds = recentSkipped
            )
            if (kept.isNotEmpty()) return kept.take(15)
        }
        return emptyList()
    }

    fun markNotRecommended(track: Track) {
        val idsToBlock = buildSet {
            add(track.id)
            track.ytmVideoId?.takeIf { it.isNotBlank() }?.let { add("ytm_$it") }
        }
        lastNotRecommendedIds = idsToBlock
        scope.launch {
            idsToBlock.forEach { repository.markNotRecommended(it) }
        }
        controller.removeTrackIdsFromUpcomingQueue(idsToBlock)
        val currentlyPlaying = playback.value.currentTrack
        if (currentlyPlaying?.id == track.id && playback.value.queue.size > 1) {
            controller.skipNext()
        }
        uiState.update {
            it.copy(
                statusBanner = "Won't recommend '${track.title}'",
                undoNotRecommendedTrackId = track.id
            )
        }
    }

    fun undoNotRecommended() {
        val targetId = uiState.value.undoNotRecommendedTrackId ?: return
        val idsToUnblock = lastNotRecommendedIds.ifEmpty { setOf(targetId) }
        lastNotRecommendedIds = emptySet()
        scope.launch {
            idsToUnblock.forEach { repository.unmarkNotRecommended(it) }
        }
        uiState.update {
            it.copy(
                statusBanner = "Restored to recommendations",
                undoNotRecommendedTrackId = null
            )
        }
    }

    private fun resetRadioSession() {
        startRadioJob?.cancel()
        autoplayJob?.cancel()
        radioSeedVideoId = null
        radioContinuationToken = null
        radioRelatedBrowseId = null
        searchSeedQuery = null
        triedAutoplaySeedIds.clear()
    }

    private fun filterForPlaybackQueue(
        candidates: List<Track>,
        existingQueue: List<Track>,
        state: ShabekiUiState
    ): List<Track> = RecommendationEngine.filterQueueCandidates(
        candidates = candidates,
        existingQueue = existingQueue,
        notRecommendedIds = state.notRecommendedIds,
        mutedArtists = computeMutedArtists(state),
        recentSkippedIds = computeRecentSkippedIds(state)
    )

    private fun computeMutedArtists(state: ShabekiUiState): Set<String> {
        val cutoff = System.currentTimeMillis() - RecommendationEngine.SKIP_WINDOW_DAYS * 86_400_000L
        val counts = HashMap<String, Int>()
        state.skipSignals.filter { it.timestampMs >= cutoff }.forEach { sig ->
            RecommendationEngine.parseArtists(sig.artist).forEach { a ->
                val k = RecommendationEngine.normalizeArtistKey(a)
                counts[k] = (counts[k] ?: 0) + 1
            }
        }
        return counts.filterValues { it >= RecommendationEngine.ARTIST_MUTE_SKIP_THRESHOLD }.keys
    }

    private fun computeRecentSkippedIds(state: ShabekiUiState): Set<String> {
        val cutoff = System.currentTimeMillis() - RecommendationEngine.SKIP_WINDOW_DAYS * 86_400_000L
        return state.skipSignals.asSequence().filter { it.timestampMs >= cutoff }.mapTo(HashSet()) { it.trackId }
    }

    fun saveQueueAsPlaylist(name: String, note: String = "") {
        val clean = name.trim()
        val queue = playback.value.queue
        if (clean.isEmpty() || queue.isEmpty()) return
        scope.launch {
            repository.createPlaylistWithTracks(clean, note, queue)
            uiState.update {
                it.copy(statusBanner = "Saved ${queue.size} queued tracks as '$clean'")
            }
        }
    }

    fun playAndSaveYtmTrack(
        track: Track,
        openPlatterAfter: Boolean = true,
        queueContext: List<Track> = emptyList(),
        searchQueryHint: String? = null
    ) {
        scope.launch {
            repository.saveYtmTrackToCrate(track)
        }
        val list = queueContext.ifEmpty { listOf(track) }
        playTrack(track, list, openPlatterAfter = openPlatterAfter, searchQueryHint = searchQueryHint)
    }

    fun saveYtmTrackOnly(track: Track) {
        scope.launch {
            repository.saveYtmTrackToCrate(track)
            uiState.update { it.copy(statusBanner = "Saved '${track.title}'") }
        }
    }

    fun removeSavedYtmTrack(trackId: String) {
        scope.launch {
            repository.removeSavedYtmTrack(trackId)
        }
    }

    fun togglePlayPause() {
        val snap = playback.value
        if (snap.queue.isEmpty()) {
            val activeCrate = uiState.value.crates.firstOrNull { it.id == uiState.value.selectedCrateId }
                ?: uiState.value.crates.firstOrNull()
            if (activeCrate != null && activeCrate.tracks.isNotEmpty()) {
                playCrate(activeCrate, 0)
                return
            }
            val firstRadio = uiState.value.radioStations.firstOrNull()
            if (firstRadio != null) {
                playTrack(firstRadio, uiState.value.radioStations, openPlatterAfter = false)
                return
            }
        }
        controller.togglePlayPause()
    }

    fun updateLogNote(entryId: Long, note: String) {
        scope.launch {
            repository.updateLogNote(entryId, note)
        }
    }

    fun toggleFavorite(trackId: String) {
        scope.launch {
            repository.toggleFavorite(trackId)
        }
    }

    fun createPlaylist(name: String, note: String = "", initialTrack: Track? = null) {
        val clean = name.trim()
        if (clean.isEmpty()) return
        scope.launch {
            val id = repository.createPlaylist(clean, note)
            if (initialTrack != null) {
                repository.addTrackToPlaylist(id, initialTrack)
            }
            uiState.update {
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
        scope.launch {
            repository.renamePlaylist(id, clean, note)
        }
    }

    fun deletePlaylist(id: String) {
        scope.launch {
            repository.deletePlaylist(id)
        }
    }

    fun addTrackToPlaylist(playlistId: String, track: Track) {
        scope.launch {
            repository.addTrackToPlaylist(playlistId, track)
            val targetName = uiState.value.playlists.firstOrNull { it.id == playlistId }?.name ?: "playlist"
            uiState.update {
                it.copy(
                    playlistPickerTrack = null,
                    statusBanner = "Added '${track.title}' to $targetName"
                )
            }
        }
    }

    fun removeTrackFromPlaylist(playlistId: String, trackId: String) {
        scope.launch {
            repository.removeTrackFromPlaylist(playlistId, trackId)
        }
    }

    fun movePlaylistTrack(playlistId: String, fromIndex: Int, toIndex: Int) {
        scope.launch {
            repository.movePlaylistTrack(playlistId, fromIndex, toIndex)
        }
    }

    fun toggleOfflineYtmTrack(track: Track) {
        val cacheKey = track.offlineCacheKey ?: return
        scope.launch {
            when {
                ytmCacheManager.isDownloading(cacheKey) -> {
                    ytmCacheManager.cancelDownload(cacheKey)
                    uiState.update { it.copy(statusBanner = "Stopped downloading '${track.title}'") }
                }
                ytmCacheManager.isCached(cacheKey) -> {
                    ytmCacheManager.removeCachedTrack(cacheKey)
                    uiState.update { it.copy(statusBanner = "Removed offline cache for '${track.title}'") }
                }
                else -> {
                    if (track.sourceType == SourceType.YTM) {
                        repository.saveYtmTrackToCrate(track)
                    } else if (track.sourceType == SourceType.ARCHIVE_ORG) {
                        repository.saveHiResTrackToCrate(track)
                    }
                    uiState.update { it.copy(statusBanner = "Saving '${track.title}' offline…") }
                    when (val result = ytmCacheManager.downloadTrackWithResult(track)) {
                        is YtmCacheManager.DownloadResult.Success -> {
                            uiState.update { it.copy(statusBanner = "Saved '${track.title}' offline") }
                        }
                        is YtmCacheManager.DownloadResult.Cancelled -> Unit
                        is YtmCacheManager.DownloadResult.Failed -> {
                            uiState.update {
                                it.copy(statusBanner = "Download failed for '${track.title}': ${result.reason}")
                            }
                        }
                    }
                }
            }
        }
    }

    fun removeCachedYtmTrack(videoId: String) {
        scope.launch {
            ytmCacheManager.removeCachedTrack(videoId)
            uiState.update { it.copy(statusBanner = "Removed cached track from offline store") }
        }
    }

    fun toggleOfflineCollection(syncKey: String, tracks: List<Track>, label: String) {
        val remoteTracks = tracks
            .filter { it.offlineCacheKey != null && it.sourceType != SourceType.RADIO && it.sourceType != SourceType.LOCAL }
            .distinctBy { it.offlineCacheKey }
        if (remoteTracks.isEmpty()) {
            uiState.update { it.copy(statusBanner = "All tracks in '$label' are already local or live-only") }
            return
        }
        if (uiState.value.playlistSyncProgress.containsKey(syncKey)) return

        scope.launch {
            val cachedIds = uiState.value.cachedVideoIds
            val uncached = remoteTracks.filter { it.offlineCacheKey !in cachedIds }
            if (uncached.isEmpty()) {
                remoteTracks.forEach { t ->
                    t.offlineCacheKey?.let { ytmCacheManager.removeCachedTrack(it) }
                }
                uiState.update {
                    it.copy(statusBanner = "Removed ${remoteTracks.size} offline songs for '$label'")
                }
                return@launch
            }

            val total = remoteTracks.size
            var done = total - uncached.size
            uiState.update {
                it.copy(
                    playlistSyncProgress = it.playlistSyncProgress + (syncKey to (done to total)),
                    statusBanner = "Downloading '$label' ($done of $total)…"
                )
            }
            var successNew = 0
            try {
                for (track in uncached) {
                    if (track.sourceType == SourceType.YTM) {
                        repository.saveYtmTrackToCrate(track)
                    } else if (track.sourceType == SourceType.ARCHIVE_ORG) {
                        repository.saveHiResTrackToCrate(track)
                    }
                    val ok = ytmCacheManager.downloadTrack(track)
                    if (ok) successNew++
                    done++
                    uiState.update {
                        it.copy(playlistSyncProgress = it.playlistSyncProgress + (syncKey to (done to total)))
                    }
                }
                uiState.update {
                    it.copy(
                        statusBanner = if (successNew > 0) {
                            "Saved '$label' offline ($done of $total)"
                        } else {
                            "Could not download songs for '$label'"
                        }
                    )
                }
            } finally {
                uiState.update {
                    it.copy(playlistSyncProgress = it.playlistSyncProgress - syncKey)
                }
            }
        }
    }

    fun clearYtmCache() {
        scope.launch {
            ytmCacheManager.clearCache()
            uiState.update { it.copy(statusBanner = "Cleared offline track cache") }
        }
    }

    fun onActiveTrackChanged(track: Track) {
        if (lastHandledTrackId == track.id) return
        lastHandledTrackId = track.id
        autoSyncJob?.cancel()
        if (track.sourceType == SourceType.AUDIOBOOK) {
            uiState.update {
                it.copy(
                    lyrics = emptyList(),
                    lyricsSynced = false,
                    lyricsSourceLabel = "",
                    isLoadingLyrics = false,
                    lyricOffsetMs = 0L,
                    autoSyncStatus = AutoSyncStatus.Idle,
                    isLyricsStageOpen = false
                )
            }
            return
        }

        if (track.sourceType == SourceType.RADIO && track.id.startsWith("rb_")) {
            scope.launch(Dispatchers.IO) {
                radioBrowserProvider.registerStationClick(track.id.removePrefix("rb_"))
            }
        }

        activeTrackJob?.cancel()
        lyricsRefreshJob?.cancel()
        autoSyncJob?.cancel()
        uiState.update {
            it.copy(
                lyrics = emptyList(),
                lyricsSynced = false,
                lyricsSourceLabel = "",
                lyricOffsetMs = 0L,
                isLoadingLyrics = true,
                autoSyncStatus = AutoSyncStatus.Idle
            )
        }
        activeTrackJob = scope.launch {
            val backdrop = repository.extractAlbumBackdropPalette(track)
            if (playback.value.currentTrack?.id != track.id) return@launch
            repository.persistActiveAlbumBackdrop(track.id, backdrop)
            if (uiState.value.albumSeedColor != backdrop?.seed ||
                uiState.value.albumBackdropPalette != backdrop
            ) {
                uiState.update {
                    it.copy(
                        albumSeedColor = backdrop?.seed,
                        albumBackdropPalette = backdrop
                    )
                }
            }

            if (track.sourceType == SourceType.ARCHIVE_ORG) {
                val cachedSpec = FlacHeaderProber.getCached(track.mediaUri)
                if (cachedSpec != null) {
                    val spec = ResolvedTrackAudioSpec(
                        trackId = track.id,
                        mediaUri = track.mediaUri,
                        sampleRateHz = cachedSpec.sampleRateHz,
                        bitDepth = cachedSpec.bitDepth,
                        codecLabel = cachedSpec.formatCodecLabel(),
                        formatShort = cachedSpec.formatBitAndRateBadge()
                    )
                    controller.updateCurrentTrackAudioSpec(
                        trackId = track.id,
                        sampleRateHz = spec.sampleRateHz,
                        bitDepth = spec.bitDepth,
                        codecLabel = spec.codecLabel,
                        formatShort = spec.formatShort
                    )
                    acousticsEngine.updateActiveAudioTelemetry(
                        sampleRateHz = spec.sampleRateHz,
                        bitDepthBits = spec.bitDepth,
                        codecLabel = "FLAC",
                        trackId = track.id
                    )
                    onTrackAudioSpecResolved(spec)
                } else {
                    val fallbackBits = track.bitDepth
                    acousticsEngine.updateActiveAudioTelemetry(
                        sampleRateHz = track.sampleRateHz,
                        bitDepthBits = fallbackBits,
                        codecLabel = track.codecLabel,
                        trackId = track.id
                    )
                    // Give ExoPlayer fmt.initializationData STREAMINFO first crack (zero extra HTTP);
                    // lazily probe only if sampleRateHz/bitDepth is still unresolved.
                    launch {
                        delay(850L)
                        val cur = playback.value.currentTrack ?: return@launch
                        if (cur.id != track.id) return@launch
                        if (cur.sampleRateHz != null && cur.bitDepth != null) return@launch
                        val enriched = repository.archiveOrgProvider.probeAndAttachFlacSpec(track)
                        if (playback.value.currentTrack?.id != track.id) return@launch
                        if (enriched.sampleRateHz != null || enriched.bitDepth != null) {
                            val spec = ResolvedTrackAudioSpec(
                                trackId = enriched.id,
                                mediaUri = enriched.mediaUri,
                                sampleRateHz = enriched.sampleRateHz,
                                bitDepth = enriched.bitDepth,
                                codecLabel = enriched.codecLabel,
                                formatShort = enriched.formatShort
                            )
                            controller.updateCurrentTrackAudioSpec(
                                trackId = enriched.id,
                                sampleRateHz = spec.sampleRateHz,
                                bitDepth = spec.bitDepth,
                                codecLabel = spec.codecLabel,
                                formatShort = spec.formatShort
                            )
                            acousticsEngine.updateActiveAudioTelemetry(
                                sampleRateHz = spec.sampleRateHz,
                                bitDepthBits = spec.bitDepth,
                                codecLabel = "FLAC",
                                trackId = enriched.id
                            )
                            onTrackAudioSpecResolved(spec)
                        }
                    }
                }
            } else {
                repository.readTechnicalTelemetry(track)?.let { tech ->
                    if (playback.value.currentTrack?.id != track.id) return@launch
                    val cur = playback.value.currentTrack
                    if (cur?.sampleRateHz == null || cur.bitDepth == null) {
                        controller.updateCurrentTrackCodec(tech)
                    }
                    val parsedSr = Regex("""(\d+(?:\.\d+)?)\s*KHZ""", RegexOption.IGNORE_CASE)
                        .find(tech)?.groupValues?.getOrNull(1)?.toDoubleOrNull()?.let { (it * 1000).toInt() }
                    val parsedBits = Regex("""(\d+)-BIT""", RegexOption.IGNORE_CASE)
                        .find(tech)?.groupValues?.getOrNull(1)?.toIntOrNull()
                    val shortCodec = tech.substringBefore(" ·").trim().takeIf { it.isNotBlank() }
                    acousticsEngine.updateActiveAudioTelemetry(parsedSr, parsedBits, shortCodec, trackId = track.id)
                }
            }

            val loadedLyrics = lyricsRepository.getLyricsResultForTrack(track)
            if (playback.value.currentTrack?.id != track.id) return@launch
            uiState.update {
                it.copy(
                    lyrics = loadedLyrics.lines,
                    lyricsSynced = loadedLyrics.isSynced,
                    lyricsSourceLabel = loadedLyrics.sourceLabel,
                    lyricOffsetMs = loadedLyrics.offsetMs,
                    isLoadingLyrics = false
                )
            }
        }
    }

    fun nudgeLyrics(deltaMs: Long) {
        val newOffset = (uiState.value.lyricOffsetMs + deltaMs).coerceIn(-10_000L, 10_000L)
        uiState.update { it.copy(lyricOffsetMs = newOffset) }
        persistLyricOffset(newOffset)
    }

    fun resetLyricOffset() {
        uiState.update { it.copy(lyricOffsetMs = 0L) }
        persistLyricOffset(0L)
    }

    fun refreshActiveLyrics() {
        val track = playback.value.currentTrack ?: return
        if (track.sourceType == SourceType.AUDIOBOOK) return
        lyricsRefreshJob?.cancel()
        lyricsRefreshJob = scope.launch {
            uiState.update { it.copy(isLoadingLyrics = true) }
            try {
                val refreshed = lyricsRepository.getLyricsResultForTrack(track, forceRefresh = true)
                if (playback.value.currentTrack?.id != track.id) return@launch
                uiState.update {
                    it.copy(
                        lyrics = refreshed.lines,
                        lyricsSynced = refreshed.isSynced,
                        lyricsSourceLabel = refreshed.sourceLabel,
                        lyricOffsetMs = refreshed.offsetMs,
                        isLoadingLyrics = false
                    )
                }
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                if (playback.value.currentTrack?.id == track.id) {
                    uiState.update { it.copy(isLoadingLyrics = false) }
                }
            }
        }
    }

    fun autoSyncActiveLyrics() {
        val engine = lyricsAutoSyncEngine ?: return
        val track = playback.value.currentTrack ?: return
        if (uiState.value.autoSyncStatus is AutoSyncStatus.Analyzing) return
        val currentSnapshot = uiState.value
        val currentLyrics = LyricsResult(
            lines = currentSnapshot.lyrics,
            isSynced = currentSnapshot.lyricsSynced,
            sourceLabel = currentSnapshot.lyricsSourceLabel,
            offsetMs = currentSnapshot.lyricOffsetMs
        )

        autoSyncJob?.cancel()
        autoSyncJob = scope.launch {
            uiState.update { it.copy(autoSyncStatus = AutoSyncStatus.Analyzing) }
            try {
                val (updated, status) = engine.autoSyncTrack(track, currentLyrics)
                if (playback.value.currentTrack?.id != track.id) return@launch
                uiState.update { state ->
                    if (updated != null) {
                        state.copy(
                            lyrics = updated.lines,
                            lyricsSynced = updated.isSynced,
                            lyricsSourceLabel = updated.sourceLabel,
                            lyricOffsetMs = updated.offsetMs,
                            autoSyncStatus = status
                        )
                    } else {
                        state.copy(autoSyncStatus = status)
                    }
                }
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                if (playback.value.currentTrack?.id == track.id) {
                    uiState.update {
                        it.copy(autoSyncStatus = AutoSyncStatus.Failed("Auto sync failed. Try nudging by hand."))
                    }
                }
            }
        }
    }

    fun clearAutoSyncStatus() {
        uiState.update { it.copy(autoSyncStatus = AutoSyncStatus.Idle) }
    }

    fun saveEditedLyrics(lines: List<LyricLine>, offsetMs: Long) {
        val track = playback.value.currentTrack ?: return
        if (track.sourceType == SourceType.AUDIOBOOK) return
        lyricsRefreshJob?.cancel()
        lyricsRefreshJob = scope.launch {
            val saved = lyricsRepository.saveUserEditedLyrics(track, lines, offsetMs)
            if (playback.value.currentTrack?.id != track.id) return@launch
            uiState.update {
                it.copy(
                    lyrics = saved.lines,
                    lyricsSynced = saved.isSynced,
                    lyricsSourceLabel = saved.sourceLabel,
                    lyricOffsetMs = saved.offsetMs,
                    isLoadingLyrics = false
                )
            }
        }
    }

    fun resetEditedLyrics() {
        val track = playback.value.currentTrack ?: return
        if (track.sourceType == SourceType.AUDIOBOOK) return
        lyricsRefreshJob?.cancel()
        lyricsRefreshJob = scope.launch {
            uiState.update { it.copy(isLoadingLyrics = true) }
            try {
                val restored = lyricsRepository.clearUserOverrideAndRefresh(track)
                if (playback.value.currentTrack?.id != track.id) return@launch
                uiState.update {
                    it.copy(
                        lyrics = restored.lines,
                        lyricsSynced = restored.isSynced,
                        lyricsSourceLabel = restored.sourceLabel,
                        lyricOffsetMs = restored.offsetMs,
                        isLoadingLyrics = false
                    )
                }
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                if (playback.value.currentTrack?.id == track.id) {
                    uiState.update { it.copy(isLoadingLyrics = false) }
                }
            }
        }
    }

    fun onQueueCleared() {
        lastHandledTrackId = null
        activeTrackJob?.cancel()
        lyricsRefreshJob?.cancel()
        autoSyncJob?.cancel()
        uiState.update {
            it.copy(
                lyrics = emptyList(),
                lyricsSynced = false,
                lyricsSourceLabel = "",
                lyricOffsetMs = 0L,
                isLoadingLyrics = false,
                autoSyncStatus = AutoSyncStatus.Idle
            )
        }
    }

    private fun persistLyricOffset(offsetMs: Long) {
        val track = playback.value.currentTrack ?: return
        if (track.sourceType == SourceType.AUDIOBOOK) return
        val snapshot = uiState.value
        val currentResult = if (snapshot.lyrics.isNotEmpty() || snapshot.lyricsSourceLabel.isNotBlank()) {
            LyricsResult(
                lines = snapshot.lyrics,
                isSynced = snapshot.lyricsSynced,
                sourceLabel = snapshot.lyricsSourceLabel,
                offsetMs = offsetMs
            )
        } else {
            null
        }
        offsetSaveJob?.cancel()
        offsetSaveJob = scope.launch {
            lyricsRepository.saveOffset(track, currentResult, offsetMs)
        }
    }

    fun onTrackAudioSpecResolved(spec: ResolvedTrackAudioSpec) {
        uiState.update { state ->
            val updatedCrates = state.crates.map { crate ->
                val patched = crate.tracks.applyResolvedSpec(spec)
                if (patched === crate.tracks) crate else crate.copy(tracks = patched)
            }
            val updatedHiResShelf = state.hotCatalog.musicHiRes.let { shelf ->
                val patchedItems = shelf.items.map { ranked ->
                    val patched = listOf(ranked.item).applyResolvedSpec(spec).first()
                    if (patched === ranked.item) ranked else ranked.copy(item = patched)
                }
                if (patchedItems == shelf.items) shelf else shelf.copy(items = patchedItems)
            }
            state.copy(
                crates = updatedCrates,
                allTracks = state.allTracks.applyResolvedSpec(spec),
                featuredHiResTracks = state.featuredHiResTracks.applyResolvedSpec(spec),
                archiveOrgResults = state.archiveOrgResults.applyResolvedSpec(spec),
                hotCatalog = if (updatedHiResShelf === state.hotCatalog.musicHiRes) {
                    state.hotCatalog
                } else {
                    state.hotCatalog.copy(musicHiRes = updatedHiResShelf)
                }
            )
        }
    }

    private fun List<Track>.applyResolvedSpec(spec: ResolvedTrackAudioSpec): List<Track> {
        var changed = false
        val mapped = map { t ->
            val matches = (spec.trackId != null && t.id == spec.trackId) ||
                (spec.mediaUri.isNotBlank() && t.mediaUri == spec.mediaUri)
            if (!matches) {
                t
            } else {
                val nextSr = spec.sampleRateHz ?: t.sampleRateHz
                val nextBits = spec.bitDepth ?: t.bitDepth
                val nextCodec = spec.codecLabel.takeIf { it.isNotBlank() } ?: t.codecLabel
                val nextShort = spec.formatShort.takeIf { it.isNotBlank() } ?: t.formatShort
                if (nextSr == t.sampleRateHz && nextBits == t.bitDepth &&
                    nextCodec == t.codecLabel && nextShort == t.formatShort
                ) {
                    t
                } else {
                    changed = true
                    t.copy(
                        sampleRateHz = nextSr,
                        bitDepth = nextBits,
                        codecLabel = nextCodec,
                        formatShort = nextShort
                    )
                }
            }
        }
        return if (changed) mapped else this
    }

    fun logTrackPlayIfNeeded(track: Track) {
        if (lastLoggedTrackId != track.id) {
            lastLoggedTrackId = track.id
            currentLogRowId = 0L
            scope.launch {
                val insertedId = repository.logListeningSession(track, 0L)
                if (lastLoggedTrackId == track.id) {
                    currentLogRowId = insertedId
                }
            }
        }
    }

    fun commitTrackPlayProgress(trackId: String, playedMs: Long) {
        val rowId = currentLogRowId
        if (lastLoggedTrackId == trackId && rowId > 0L && playedMs > 0L) {
            scope.launch {
                repository.updateListeningSessionDuration(rowId, playedMs)
            }
        }
    }

    fun recordSkipIfEligible(track: Track, playedMs: Long) {
        if (track.sourceType == SourceType.AUDIOBOOK || track.isLiveStream) return
        if (!RecommendationEngine.shouldRecordSkip(playedMs, track.durationMs)) return
        scope.launch {
            repository.recordSkipSignal(track)
        }
    }

    fun maybeScrobbleTrack(track: Track, playedMs: Long) {
        if (lastScrobbledTrackId == track.id) return
        val cfg = uiState.value.scrobbleConfig
        if (!cfg.isReady) return
        if (!ScrobbleClient.isScrobbleEligible(track, playedMs)) return

        lastScrobbledTrackId = track.id
        val pending = PendingScrobble(
            id = "${track.id}_${System.currentTimeMillis()}",
            title = track.title,
            artist = track.artist,
            album = track.album,
            durationSec = (track.durationMs / 1000L).coerceAtLeast(0L),
            timestampEpochSec = System.currentTimeMillis() / 1000L
        )
        scope.launch {
            val currentPending = repository.pendingScrobblesFlow.first()
            val combined = (currentPending + pending).takeLast(100)
            repository.setPendingScrobbles(combined)
            val result = scrobbleClient.submitScrobbles(cfg, combined)
            repository.setPendingScrobbles(result.remainingPending)
            uiState.update {
                it.copy(
                    pendingScrobbleCount = result.remainingPending.size,
                    scrobbleStatusMessage = when {
                        result.submittedCount > 0 -> "Scrobbled '${track.title}'"
                        result.lastError != null -> "Queued scrobble (${result.lastError})"
                        else -> it.scrobbleStatusMessage
                    }
                )
            }
        }
    }

    companion object {
        private val ARCHIVE_IDENTIFIER_REGEX = Regex(
            """archive\.org/(?:download|metadata|details)/([^/?#]+)""",
            RegexOption.IGNORE_CASE
        )
        private val ARCHIVE_IMG_REGEX = Regex(
            """archive\.org/services/img/([^/?#]+)""",
            RegexOption.IGNORE_CASE
        )

        internal fun reduceShortDiscoverQuery(state: ShabekiUiState): ShabekiUiState {
            val activeTab = state.searchSourceTab
            return state.copy(
                ytmResults = emptyList(),
                archiveOrgResults = emptyList(),
                radioBrowserResults = if (activeTab == SearchCatalogSource.RADIO) state.radioBrowserResults else emptyList(),
                navidromeResults = if (activeTab == SearchCatalogSource.NAVIDROME) state.navidromeResults else emptyList(),
                isSearchingYtm = false,
                isSearchingArchiveOrg = false,
                isSearchingRadio = false,
                isSearchingNavidrome = false,
                radioSearchError = if (activeTab == SearchCatalogSource.RADIO) state.radioSearchError else null,
                navidromeError = if (activeTab == SearchCatalogSource.NAVIDROME) state.navidromeError else null
            )
        }
    }
}
