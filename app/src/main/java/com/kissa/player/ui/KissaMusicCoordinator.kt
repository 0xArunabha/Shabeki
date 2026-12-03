package com.kissa.player.ui

import android.content.Context
import android.net.Uri
import com.kissa.player.audio.AcousticsEngine
import com.kissa.player.audio.KissaController
import com.kissa.player.data.KissaRepository
import com.kissa.player.data.lyrics.LyricsRepository
import com.kissa.player.data.model.AlbumCrate
import com.kissa.player.data.model.LastSessionMode
import com.kissa.player.data.model.MainDestination
import com.kissa.player.data.model.PendingScrobble
import com.kissa.player.data.model.PlaybackSnapshot
import com.kissa.player.data.model.SearchCatalogSource
import com.kissa.player.data.model.SearchScope
import com.kissa.player.data.model.SourceType
import com.kissa.player.data.model.Track
import com.kissa.player.data.model.TrackResumeState
import com.kissa.player.data.source.ExternalAudioHelper
import com.kissa.player.data.source.NavidromeProvider
import com.kissa.player.data.source.NavidromeSearchResult
import com.kissa.player.data.source.RadioBrowserProvider
import com.kissa.player.data.source.RadioSearchResult
import com.kissa.player.data.source.ScrobbleClient
import com.kissa.player.data.source.YtmCacheManager
import kotlinx.coroutines.flow.first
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

internal class KissaMusicCoordinator(
    private val appContext: Context,
    private val scope: CoroutineScope,
    private val uiState: MutableStateFlow<KissaUiState>,
    private val repository: KissaRepository,
    private val controller: KissaController,
    private val acousticsEngine: AcousticsEngine,
    private val lyricsRepository: LyricsRepository,
    private val ytmCacheManager: YtmCacheManager,
    private val radioBrowserProvider: RadioBrowserProvider,
    private val navidromeProvider: NavidromeProvider,
    private val scrobbleClient: ScrobbleClient,
    private val playback: StateFlow<PlaybackSnapshot>,
    private val rescanTrigger: MutableStateFlow<Int>
) {
    private var lastLoggedTrackId: String? = null
    private var lastScrobbledTrackId: String? = null
    private var ytmSearchJob: Job? = null
    private var activeTrackJob: Job? = null
    private var lastYtmQuery: String? = null
    private var lastArchiveQueryKey: String? = null
    private var lastRadioQuery: String? = null
    private var lastNavidromeQuery: String? = null

    @Volatile
    var hasCustomSessionLoaded: Boolean = false

    fun reloadCrates(
        savedYtm: List<Track> = emptyList(),
        savedHiRes: List<Track> = emptyList()
    ) {
        scope.launch {
            val crates = repository.loadLocalAndSampleCrates(savedYtm, savedHiRes)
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
            if (playback.value.currentTrack == null && !hasCustomSessionLoaded) {
                val firstTracks = crates.firstOrNull()?.tracks.orEmpty()
                if (firstTracks.isNotEmpty()) {
                    stageInitialTrack(firstTracks)
                }
            }
        }
    }

    fun restoreSavedTrackSession(resumeState: TrackResumeState) {
        hasCustomSessionLoaded = true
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

    fun playAndSaveHiResTrack(track: Track, queueContext: List<Track>, openPlatterAfter: Boolean = false) {
        scope.launch {
            repository.saveHiResTrackToCrate(track)
        }
        playTrack(track, queueContext, openPlatterAfter = openPlatterAfter)
    }

    fun saveHiResTrackOnly(track: Track) {
        scope.launch {
            repository.saveHiResTrackToCrate(track)
            uiState.update { it.copy(statusBanner = "Saved '${track.title}' to Hi-Res Crate") }
        }
    }

    fun removeSavedHiResTrack(trackId: String) {
        scope.launch {
            repository.removeSavedHiResTrack(trackId)
        }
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
        hasCustomSessionLoaded = true
        controller.playQueue(crate.tracks, startIndex)
        scope.launch { repository.setLastSessionMode(LastSessionMode.TRACK) }
        uiState.update {
            it.copy(
                selectedCrateId = crate.id,
                isPlatterExpanded = openPlatterAfter,
                statusBanner = null
            )
        }
    }

    fun playWithVinylSides(tracks: List<Track>, startSideB: Boolean = false) {
        if (tracks.isEmpty()) return
        hasCustomSessionLoaded = true
        controller.playWithVinylSides(tracks, startSideB = startSideB)
        scope.launch { repository.setLastSessionMode(LastSessionMode.TRACK) }
        uiState.update {
            it.copy(
                statusBanner = if (startSideB) "Dropping needle on Side B" else "Playing Side A & Side B (with flip pause)"
            )
        }
    }

    fun playTrack(track: Track, queueContext: List<Track>, openPlatterAfter: Boolean = false) {
        hasCustomSessionLoaded = true
        val idx = queueContext.indexOfFirst { it.id == track.id }.takeIf { it >= 0 } ?: 0
        controller.playQueue(queueContext.ifEmpty { listOf(track) }, idx)
        scope.launch { repository.setLastSessionMode(LastSessionMode.TRACK) }
        uiState.update {
            it.copy(
                isPlatterExpanded = if (openPlatterAfter) true else it.isPlatterExpanded,
                statusBanner = null
            )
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
        controller.clearQueue()
        uiState.update { it.copy(statusBanner = "Cleared playback queue") }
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
        queueContext: List<Track> = emptyList()
    ) {
        scope.launch {
            repository.saveYtmTrackToCrate(track)
        }
        val list = queueContext.ifEmpty { uiState.value.ytmResults.ifEmpty { listOf(track) } }
        playTrack(track, list, openPlatterAfter = openPlatterAfter)
    }

    fun saveYtmTrackOnly(track: Track) {
        scope.launch {
            repository.saveYtmTrackToCrate(track)
            uiState.update { it.copy(statusBanner = "Saved '${track.title}' to YT Music Crate") }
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
                    uiState.update { it.copy(statusBanner = "Saving '${track.title}' for offline play...") }
                    when (val result = ytmCacheManager.downloadTrackWithResult(track)) {
                        is YtmCacheManager.DownloadResult.Success -> {
                            uiState.update { it.copy(statusBanner = "Offline Ready · '${track.title}'") }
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
                    it.copy(statusBanner = "Removed ${remoteTracks.size} offline cuts for '$label'")
                }
                return@launch
            }

            val total = remoteTracks.size
            var done = total - uncached.size
            uiState.update {
                it.copy(
                    playlistSyncProgress = it.playlistSyncProgress + (syncKey to (done to total)),
                    statusBanner = "Downloading '$label' offline ($done/$total)..."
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
                            "Offline synced '$label' · $successNew new ($done/$total cached)"
                        } else {
                            "Could not cache tracks for '$label'"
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
        if (track.sourceType == SourceType.AUDIOBOOK) {
            uiState.update {
                it.copy(
                    lyrics = emptyList(),
                    lyricsSynced = false,
                    lyricsSourceLabel = "",
                    isLoadingLyrics = false,
                    lyricOffsetMs = 0L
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
        activeTrackJob = scope.launch {
            val seed = repository.extractAlbumSeedColor(track)
            if (playback.value.currentTrack?.id != track.id) return@launch
            uiState.update {
                it.copy(
                    albumSeedColor = seed,
                    isLoadingLyrics = true,
                    lyricOffsetMs = 0L
                )
            }

            repository.readTechnicalTelemetry(track)?.let { tech ->
                if (playback.value.currentTrack?.id != track.id) return@launch
                controller.updateCurrentTrackCodec(tech)
                val parsedSr = Regex("""(\d+(?:\.\d+)?)\s*KHZ""", RegexOption.IGNORE_CASE)
                    .find(tech)?.groupValues?.getOrNull(1)?.toDoubleOrNull()?.let { (it * 1000).toInt() }
                val parsedBits = Regex("""(\d+)-BIT""", RegexOption.IGNORE_CASE)
                    .find(tech)?.groupValues?.getOrNull(1)?.toIntOrNull()
                val shortCodec = tech.substringBefore(" ·").trim().takeIf { it.isNotBlank() }
                acousticsEngine.updateActiveAudioTelemetry(parsedSr, parsedBits, shortCodec)
            }

            val loadedLyrics = lyricsRepository.getLyricsResultForTrack(track)
            if (playback.value.currentTrack?.id != track.id) return@launch
            uiState.update {
                it.copy(
                    lyrics = loadedLyrics.lines,
                    lyricsSynced = loadedLyrics.isSynced,
                    lyricsSourceLabel = loadedLyrics.sourceLabel,
                    isLoadingLyrics = false
                )
            }
        }
    }

    fun logTrackPlayIfNeeded(track: Track) {
        if (lastLoggedTrackId != track.id) {
            lastLoggedTrackId = track.id
            scope.launch {
                repository.logListeningSession(track, track.durationMs)
            }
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
        internal fun reduceShortDiscoverQuery(state: KissaUiState): KissaUiState {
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
