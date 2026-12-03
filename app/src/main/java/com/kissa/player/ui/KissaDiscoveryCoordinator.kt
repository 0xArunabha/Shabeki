package com.kissa.player.ui

import com.kissa.player.data.KissaRepository
import com.kissa.player.data.model.BookItem
import com.kissa.player.data.model.BookProgress
import com.kissa.player.data.model.ListeningLogEntry
import com.kissa.player.data.model.SearchScope
import com.kissa.player.data.model.SourceType
import com.kissa.player.data.model.TasteGroup
import com.kissa.player.data.model.TasteInterest
import com.kissa.player.data.model.TastePreferences
import com.kissa.player.data.model.Track
import com.kissa.player.data.source.HotChartsProvider
import com.kissa.player.data.source.YouTubeMusicProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Coordinates Taste Picker customization, offline "Your own hot", and all 6 live "Hot"
 * shelves shared between Listening Home, Reading Home, and Pre-Typing Search.
 */
internal class KissaDiscoveryCoordinator(
    private val scope: CoroutineScope,
    private val uiState: MutableStateFlow<KissaUiState>,
    private val repository: KissaRepository,
    private val hotChartsProvider: HotChartsProvider,
    private val ytmProvider: YouTubeMusicProvider,
    private val listeningLogs: StateFlow<List<ListeningLogEntry>>,
    private val savedBooks: StateFlow<List<BookItem>>,
    private val bookProgressMap: StateFlow<Map<String, BookProgress>>,
    private val musicCoordinator: KissaMusicCoordinator
) {
    private var hotMusicJob: Job? = null
    private var hotRadioJob: Job? = null
    private var hotHiResJob: Job? = null
    private var hotEbooksJob: Job? = null
    private var hotAudiobooksJob: Job? = null
    private var resolveHotJob: Job? = null

    fun initialize() {
        scope.launch {
            hotChartsProvider.warmFromDisk()
            applyCachedSnapshots()
            refreshAllHotCharts(forceRefresh = false)
        }
    }

    fun applyTastePreferences(prefs: TastePreferences, refreshRemote: Boolean = true) {
        uiState.update { state ->
            val currentMusicChip = state.hotCatalog.activeMusicChipId
            val validMusicChip = if (currentMusicChip == "for_you" || currentMusicChip in prefs.selectedIds) {
                currentMusicChip
            } else {
                "for_you"
            }
            val currentBookChip = state.hotCatalog.activeBookChipId
            val validBookChip = if (currentBookChip == "for_you" || currentBookChip in prefs.selectedIds) {
                currentBookChip
            } else {
                "for_you"
            }
            state.copy(
                tastePreferences = prefs,
                hotCatalog = state.hotCatalog.copy(
                    activeMusicChipId = validMusicChip,
                    activeBookChipId = validBookChip
                )
            )
        }
        applyCachedSnapshots()
        if (refreshRemote) {
            refreshAllHotCharts(forceRefresh = false)
        }
    }

    fun updatePersonalHot() {
        val state = uiState.value
        val personalTracks = HotChartsProvider.computePersonalHotTracks(
            logs = listeningLogs.value,
            knownTracks = state.allTracks
        )
        val personalBooks = HotChartsProvider.computePersonalHotBooks(
            savedBooks = savedBooks.value,
            progressMap = bookProgressMap.value
        )
        uiState.update {
            it.copy(
                hotCatalog = it.hotCatalog.copy(
                    musicPersonal = personalTracks,
                    booksPersonal = personalBooks
                )
            )
        }
    }

    fun selectMusicTasteChip(chipId: String) {
        val cleanId = chipId.ifBlank { "for_you" }
        val cachedMain = hotChartsProvider.getCachedMainstreamShelf(cleanId)
        val cachedHiRes = hotChartsProvider.getCachedHiResShelf(cleanId)
        uiState.update { state ->
            state.copy(
                hotCatalog = state.hotCatalog.copy(
                    activeMusicChipId = cleanId,
                    musicMainstream = cachedMain ?: state.hotCatalog.musicMainstream.copy(isLoading = true),
                    musicHiRes = cachedHiRes ?: state.hotCatalog.musicHiRes.copy(isLoading = true)
                )
            )
        }
        refreshHotMainstream()
        refreshHotHiRes()
    }

    fun selectBookTasteChip(chipId: String) {
        val cleanId = chipId.ifBlank { "for_you" }
        val cachedEb = hotChartsProvider.getCachedEbooksShelf(cleanId)
        val cachedAb = hotChartsProvider.getCachedAudiobooksShelf(cleanId)
        uiState.update { state ->
            state.copy(
                hotCatalog = state.hotCatalog.copy(
                    activeBookChipId = cleanId,
                    booksEbooks = cachedEb ?: state.hotCatalog.booksEbooks.copy(isLoading = true),
                    booksAudiobooks = cachedAb ?: state.hotCatalog.booksAudiobooks.copy(isLoading = true)
                )
            )
        }
        refreshHotEbooks()
        refreshHotAudiobooks()
    }

    fun refreshAllHotCharts(forceRefresh: Boolean = false) {
        updatePersonalHot()
        refreshHotMainstream(forceRefresh)
        refreshHotRadio(forceRefresh)
        refreshHotHiRes(forceRefresh)
        refreshHotEbooks(forceRefresh)
        refreshHotAudiobooks(forceRefresh)
    }

    fun saveTastePreferences(selectedIds: Set<String>) {
        val prefs = TastePreferences(selectedIds = selectedIds)
        scope.launch {
            repository.setTastePreferences(selectedIds)
        }
        applyTastePreferences(prefs, refreshRemote = true)
    }

    fun setTasteEditorVisible(visible: Boolean) {
        uiState.update { it.copy(showTasteEditorSheet = visible) }
    }

    fun openHotSeeAll(shelfKey: String?) {
        uiState.update { it.copy(hotSeeAllShelfKey = shelfKey) }
    }

    fun setSearchScope(scopeChoice: SearchScope) {
        uiState.update { it.copy(activeSearchScope = scopeChoice) }
    }

    fun playHotTrack(track: Track, queueContext: List<Track>, openPlatterAfter: Boolean = true) {
        when (track.sourceType) {
            SourceType.RADIO -> musicCoordinator.playTrack(track, queueContext.ifEmpty { listOf(track) }, openPlatterAfter)
            SourceType.ARCHIVE_ORG -> musicCoordinator.playAndSaveHiResTrack(track, queueContext.ifEmpty { listOf(track) }, openPlatterAfter)
            SourceType.LOCAL, SourceType.NAVIDROME -> musicCoordinator.playTrack(track, queueContext.ifEmpty { listOf(track) }, openPlatterAfter)
            SourceType.YTM -> {
                if (track.ytmVideoId != null || track.mediaUri.startsWith("ytm://") || track.mediaUri.startsWith("http")) {
                    musicCoordinator.playAndSaveYtmTrack(track, openPlatterAfter = openPlatterAfter)
                } else {
                    resolveHotJob?.cancel()
                    uiState.update { it.copy(resolvingHotTrackId = track.id) }
                    resolveHotJob = scope.launch {
                        val query = "${track.title} ${track.artist}".trim()
                        val matches = runCatching { ytmProvider.search(query) }.getOrDefault(emptyList())
                        val playable = matches.firstOrNull()?.copy(
                            artworkUri = matches.firstOrNull()?.artworkUri ?: track.artworkUri
                        )
                        uiState.update { it.copy(resolvingHotTrackId = null) }
                        if (playable != null) {
                            musicCoordinator.playAndSaveYtmTrack(playable, openPlatterAfter = openPlatterAfter)
                        } else {
                            uiState.update {
                                it.copy(statusBanner = "Couldn't match \"${track.title}\" on YouTube Music")
                            }
                        }
                    }
                }
            }
            SourceType.AUDIOBOOK -> musicCoordinator.playTrack(track, queueContext.ifEmpty { listOf(track) }, openPlatterAfter)
        }
    }

    private fun applyCachedSnapshots() {
        val state = uiState.value
        val tastes = state.tastePreferences
        val musicChip = state.hotCatalog.activeMusicChipId
        val bookChip = state.hotCatalog.activeBookChipId
        uiState.update { cur ->
            cur.copy(
                hotCatalog = cur.hotCatalog.copy(
                    musicMainstream = hotChartsProvider.getCachedMainstreamShelf(musicChip)
                        ?: cur.hotCatalog.musicMainstream,
                    musicRadio = hotChartsProvider.getCachedRadioShelf(tastes)
                        ?: cur.hotCatalog.musicRadio,
                    musicHiRes = hotChartsProvider.getCachedHiResShelf(musicChip)
                        ?: cur.hotCatalog.musicHiRes,
                    booksEbooks = hotChartsProvider.getCachedEbooksShelf(bookChip)
                        ?: cur.hotCatalog.booksEbooks,
                    booksAudiobooks = hotChartsProvider.getCachedAudiobooksShelf(bookChip)
                        ?: cur.hotCatalog.booksAudiobooks
                )
            )
        }
    }

    private fun refreshHotMainstream(forceRefresh: Boolean = false) {
        val chipId = uiState.value.hotCatalog.activeMusicChipId
        val interest = TasteInterest.fromId(chipId)?.takeIf { it.group == TasteGroup.MUSIC }
        val tastes = uiState.value.tastePreferences
        hotMusicJob?.cancel()
        hotMusicJob = scope.launch {
            if (uiState.value.hotCatalog.musicMainstream.items.isEmpty()) {
                uiState.update { it.copy(hotCatalog = it.hotCatalog.copy(musicMainstream = it.hotCatalog.musicMainstream.copy(isLoading = true))) }
            }
            val loaded = runCatching {
                hotChartsProvider.loadHotMainstream(interest, tastes, forceRefresh)
            }.getOrElse {
                uiState.value.hotCatalog.musicMainstream.copy(isLoading = false)
            }
            uiState.update {
                if (it.hotCatalog.activeMusicChipId == chipId) {
                    it.copy(hotCatalog = it.hotCatalog.copy(musicMainstream = loaded.copy(isLoading = false)))
                } else {
                    it
                }
            }
        }
    }

    private fun refreshHotRadio(forceRefresh: Boolean = false) {
        val tastes = uiState.value.tastePreferences
        hotRadioJob?.cancel()
        hotRadioJob = scope.launch {
            if (uiState.value.hotCatalog.musicRadio.items.isEmpty()) {
                uiState.update { it.copy(hotCatalog = it.hotCatalog.copy(musicRadio = it.hotCatalog.musicRadio.copy(isLoading = true))) }
            }
            val loaded = runCatching {
                hotChartsProvider.loadHotRadio(tastes, forceRefresh)
            }.getOrElse {
                uiState.value.hotCatalog.musicRadio.copy(isLoading = false)
            }
            uiState.update {
                it.copy(hotCatalog = it.hotCatalog.copy(musicRadio = loaded.copy(isLoading = false)))
            }
        }
    }

    private fun refreshHotHiRes(forceRefresh: Boolean = false) {
        val chipId = uiState.value.hotCatalog.activeMusicChipId
        val interest = TasteInterest.fromId(chipId)?.takeIf { it.group == TasteGroup.MUSIC }
        hotHiResJob?.cancel()
        hotHiResJob = scope.launch {
            if (uiState.value.hotCatalog.musicHiRes.items.isEmpty()) {
                uiState.update { it.copy(hotCatalog = it.hotCatalog.copy(musicHiRes = it.hotCatalog.musicHiRes.copy(isLoading = true))) }
            }
            val loaded = runCatching {
                hotChartsProvider.loadHotHiRes(interest, forceRefresh)
            }.getOrElse {
                uiState.value.hotCatalog.musicHiRes.copy(isLoading = false)
            }
            uiState.update {
                if (it.hotCatalog.activeMusicChipId == chipId) {
                    it.copy(hotCatalog = it.hotCatalog.copy(musicHiRes = loaded.copy(isLoading = false)))
                } else {
                    it
                }
            }
        }
    }

    private fun refreshHotEbooks(forceRefresh: Boolean = false) {
        val chipId = uiState.value.hotCatalog.activeBookChipId
        val interest = TasteInterest.fromId(chipId)?.takeIf { it.group == TasteGroup.BOOKS }
        val tastes = uiState.value.tastePreferences
        hotEbooksJob?.cancel()
        hotEbooksJob = scope.launch {
            if (uiState.value.hotCatalog.booksEbooks.items.isEmpty()) {
                uiState.update { it.copy(hotCatalog = it.hotCatalog.copy(booksEbooks = it.hotCatalog.booksEbooks.copy(isLoading = true))) }
            }
            val loaded = runCatching {
                hotChartsProvider.loadHotEbooks(interest, tastes, forceRefresh)
            }.getOrElse {
                uiState.value.hotCatalog.booksEbooks.copy(isLoading = false)
            }
            uiState.update {
                if (it.hotCatalog.activeBookChipId == chipId) {
                    it.copy(hotCatalog = it.hotCatalog.copy(booksEbooks = loaded.copy(isLoading = false)))
                } else {
                    it
                }
            }
        }
    }

    private fun refreshHotAudiobooks(forceRefresh: Boolean = false) {
        val chipId = uiState.value.hotCatalog.activeBookChipId
        val interest = TasteInterest.fromId(chipId)?.takeIf { it.group == TasteGroup.BOOKS }
        val tastes = uiState.value.tastePreferences
        hotAudiobooksJob?.cancel()
        hotAudiobooksJob = scope.launch {
            if (uiState.value.hotCatalog.booksAudiobooks.items.isEmpty()) {
                uiState.update { it.copy(hotCatalog = it.hotCatalog.copy(booksAudiobooks = it.hotCatalog.booksAudiobooks.copy(isLoading = true))) }
            }
            val loaded = runCatching {
                hotChartsProvider.loadHotAudiobooks(interest, tastes, forceRefresh)
            }.getOrElse {
                uiState.value.hotCatalog.booksAudiobooks.copy(isLoading = false)
            }
            uiState.update {
                if (it.hotCatalog.activeBookChipId == chipId) {
                    it.copy(hotCatalog = it.hotCatalog.copy(booksAudiobooks = loaded.copy(isLoading = false)))
                } else {
                    it
                }
            }
        }
    }
}
