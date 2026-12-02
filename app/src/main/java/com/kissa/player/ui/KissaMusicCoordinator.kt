package com.kissa.player.ui

import com.kissa.player.audio.AcousticsEngine
import com.kissa.player.audio.KissaController
import com.kissa.player.data.KissaRepository
import com.kissa.player.data.model.AlbumCrate
import com.kissa.player.data.model.MainDestination
import com.kissa.player.data.model.PlaybackSnapshot
import com.kissa.player.data.model.SearchCatalogSource
import com.kissa.player.data.model.SourceType
import com.kissa.player.data.model.Track
import com.kissa.player.data.lyrics.LyricsRepository
import com.kissa.player.data.source.YtmCacheManager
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
    private val scope: CoroutineScope,
    private val uiState: MutableStateFlow<KissaUiState>,
    private val repository: KissaRepository,
    private val controller: KissaController,
    private val acousticsEngine: AcousticsEngine,
    private val lyricsRepository: LyricsRepository,
    private val ytmCacheManager: YtmCacheManager,
    private val playback: StateFlow<PlaybackSnapshot>,
    private val rescanTrigger: MutableStateFlow<Int>
) {
    private var lastLoggedTrackId: String? = null
    private var ytmSearchJob: Job? = null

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
        uiState.update { it.copy(hasAudioPermission = granted) }
        if (granted) {
            rescanLocalLibrary()
        }
    }

    fun rescanLocalLibrary() {
        rescanTrigger.update { it + 1 }
    }

    fun updateDiscoverQuery(query: String) {
        uiState.update { it.copy(discoverQuery = query) }
        ytmSearchJob?.cancel()
        if (query.trim().length >= 2) {
            ytmSearchJob = scope.launch {
                delay(420L)
                searchYouTubeMusic(query)
            }
        } else {
            uiState.update {
                it.copy(
                    ytmResults = emptyList(),
                    archiveOrgResults = emptyList(),
                    isSearchingYtm = false,
                    isSearchingArchiveOrg = false
                )
            }
        }
    }

    fun searchYouTubeMusic(query: String = uiState.value.discoverQuery) {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return
        ytmSearchJob?.cancel()
        val tab = uiState.value.searchSourceTab
        val runYtm = tab == SearchCatalogSource.ALL || tab == SearchCatalogSource.YTM
        val runArchive = tab == SearchCatalogSource.ALL || tab == SearchCatalogSource.ARCHIVE_ORG
        uiState.update {
            it.copy(
                discoverQuery = query,
                isSearchingYtm = runYtm,
                isSearchingArchiveOrg = runArchive
            )
        }
        ytmSearchJob = scope.launch {
            coroutineScope {
                val ytmJob = if (runYtm) async { repository.ytmProvider.search(trimmed) } else null
                val iaJob = if (runArchive) async { repository.archiveOrgProvider.search(trimmed) } else null
                val ytmList = ytmJob?.await() ?: uiState.value.ytmResults
                val iaList = iaJob?.await() ?: uiState.value.archiveOrgResults
                uiState.update {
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
        uiState.update {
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
        controller.playQueue(crate.tracks, startIndex)
        uiState.update {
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
        uiState.update {
            it.copy(
                isPlatterExpanded = if (openPlatterAfter) true else it.isPlatterExpanded,
                statusBanner = null
            )
        }
    }

    fun playAndSaveYtmTrack(track: Track, openPlatterAfter: Boolean = true) {
        scope.launch {
            repository.saveYtmTrackToCrate(track)
        }
        val list = uiState.value.ytmResults.ifEmpty { listOf(track) }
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
        val videoId = track.ytmVideoId ?: return
        scope.launch {
            when {
                ytmCacheManager.isDownloading(videoId) -> {
                    ytmCacheManager.cancelDownload(videoId)
                    uiState.update { it.copy(statusBanner = "Stopped downloading '${track.title}'") }
                }
                ytmCacheManager.isCached(videoId) -> {
                    ytmCacheManager.removeCachedTrack(videoId)
                    uiState.update { it.copy(statusBanner = "Removed offline cache for '${track.title}'") }
                }
                else -> {
                    repository.saveYtmTrackToCrate(track)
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
        val ytmTracks = tracks.filter { it.sourceType == SourceType.YTM && !it.ytmVideoId.isNullOrBlank() }
            .distinctBy { it.ytmVideoId }
        if (ytmTracks.isEmpty()) {
            uiState.update { it.copy(statusBanner = "No YT Music tracks in '$label' — local audio is already offline") }
            return
        }
        if (uiState.value.playlistSyncProgress.containsKey(syncKey)) return

        scope.launch {
            val cachedIds = uiState.value.cachedVideoIds
            val uncached = ytmTracks.filter { it.ytmVideoId !in cachedIds }
            if (uncached.isEmpty()) {
                ytmTracks.forEach { t ->
                    t.ytmVideoId?.let { ytmCacheManager.removeCachedTrack(it) }
                }
                uiState.update {
                    it.copy(statusBanner = "Removed ${ytmTracks.size} offline cuts for '$label'")
                }
                return@launch
            }

            val total = ytmTracks.size
            var done = total - uncached.size
            uiState.update {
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
                    uiState.update {
                        it.copy(playlistSyncProgress = it.playlistSyncProgress + (syncKey to (done to total)))
                    }
                }
                uiState.update {
                    it.copy(
                        statusBanner = if (successNew > 0) {
                            "Offline synced '${label}' · $successNew new ($done/$total cached)"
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
            uiState.update { it.copy(statusBanner = "Cleared YT Music offline cache") }
        }
    }

    fun onActiveTrackChanged(track: Track) {
        if (track.sourceType == SourceType.AUDIOBOOK) {
            uiState.update {
                it.copy(
                    lyrics = emptyList(),
                    isLoadingLyrics = false,
                    lyricOffsetMs = 0L
                )
            }
            return
        }

        scope.launch {
            val seed = repository.extractAlbumSeedColor(track)
            uiState.update {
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
            uiState.update { it.copy(lyrics = loadedLyrics, isLoadingLyrics = false) }
        }

        if (playback.value.isPlaying && lastLoggedTrackId != track.id) {
            lastLoggedTrackId = track.id
            scope.launch {
                repository.logListeningSession(track, track.durationMs)
            }
        }
    }
}
