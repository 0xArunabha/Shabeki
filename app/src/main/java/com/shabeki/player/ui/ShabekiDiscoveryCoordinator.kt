package com.shabeki.player.ui

import com.shabeki.player.data.ShabekiRepository
import com.shabeki.player.data.model.BookItem
import com.shabeki.player.data.model.BookProgress
import com.shabeki.player.data.model.HotShelf
import com.shabeki.player.data.model.ListeningLogEntry
import com.shabeki.player.data.model.RankedHotItem
import com.shabeki.player.data.model.SearchScope
import com.shabeki.player.data.model.SourceType
import com.shabeki.player.data.model.TasteGroup
import com.shabeki.player.data.model.TasteInterest
import com.shabeki.player.data.model.TastePreferences
import com.shabeki.player.data.model.TopChartPlaylist
import com.shabeki.player.data.model.Track
import com.shabeki.player.data.source.HotChartsProvider
import com.shabeki.player.data.source.RecommendationEngine
import com.shabeki.player.data.source.RecommendationEngine.toRankedShelf
import com.shabeki.player.data.source.YouTubeMusicProvider
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.Calendar

/**
 * Coordinates Taste Picker customization, offline "Your own hot", on-device Mochy-style
 * personalized rows (Quick picks, Because you like, More like, Forgotten favorites, Genres,
 * New from your artists), and live "Hot" shelves across Home and Search.
 */
internal class ShabekiDiscoveryCoordinator(
    private val scope: CoroutineScope,
    private val uiState: MutableStateFlow<ShabekiUiState>,
    private val repository: ShabekiRepository,
    private val hotChartsProvider: HotChartsProvider,
    private val ytmProvider: YouTubeMusicProvider,
    private val listeningLogs: StateFlow<List<ListeningLogEntry>>,
    private val savedBooks: StateFlow<List<BookItem>>,
    private val bookProgressMap: StateFlow<Map<String, BookProgress>>,
    private val musicCoordinator: ShabekiMusicCoordinator
) {
    private var hotMusicJob: Job? = null
    private var hotRadioJob: Job? = null
    private var hotHiResJob: Job? = null
    private var hotEbooksJob: Job? = null
    private var hotAudiobooksJob: Job? = null
    private var topChartsJob: Job? = null
    private var personalRecsJob: Job? = null
    private var resolveHotJob: Job? = null
    private var personalHotDebounceJob: Job? = null
    private var initialized = false
    private var lastAppliedPreferences: TastePreferences? = null
    private var lastRecRefreshAtMs: Long = 0L

    fun initialize() {
        scope.launch {
            val initialPrefs = runCatching { repository.tastePreferencesFlow.first() }
                .getOrDefault(TastePreferences())
            hotChartsProvider.warmFromDisk()
            lastAppliedPreferences = initialPrefs
            applyTastePreferencesInternal(initialPrefs)
            initialized = true
            updatePersonalHotImmediate()
            delay(750L)
            refreshAllHotCharts(forceRefresh = false)
            refreshPersonalizedRecommendations(forceRefresh = false)
        }
    }

    fun applyTastePreferences(prefs: TastePreferences, refreshRemote: Boolean = true) {
        if (!initialized || prefs == lastAppliedPreferences) return
        val prevMusicIds = lastAppliedPreferences?.interestsFor(TasteGroup.MUSIC)?.map { it.id }?.toSet()
        val nextMusicIds = prefs.interestsFor(TasteGroup.MUSIC).map { it.id }.toSet()
        lastAppliedPreferences = prefs
        applyTastePreferencesInternal(prefs)
        if (refreshRemote) {
            refreshAllHotCharts(forceRefresh = false)
            if (prevMusicIds != nextMusicIds) {
                refreshHotMainstream(forceRefresh = true)
            }
            refreshPersonalizedRecommendations(forceRefresh = true)
        }
    }

    private fun applyTastePreferencesInternal(prefs: TastePreferences) {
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
    }

    fun updatePersonalHot() {
        personalHotDebounceJob?.cancel()
        personalHotDebounceJob = scope.launch {
            delay(80L)
            updatePersonalHotImmediate()
        }
    }

    private suspend fun updatePersonalHotImmediate() {
        val state = uiState.value
        val logsSnapshot = listeningLogs.value
        val savedBooksSnapshot = savedBooks.value
        val progressSnapshot = bookProgressMap.value
        val computed = withContext(Dispatchers.Default) {
            val profile = currentTasteProfile(state)
            val knownTracks = (state.allTracks + state.radioStations + state.hotCatalog.musicRadio.items.map { it.item })
                .distinctBy { it.id }
            val personalTracks = HotChartsProvider.computePersonalHotTracks(
                logs = logsSnapshot,
                knownTracks = knownTracks,
                notRecommendedIds = profile.excludedTrackIds,
                mutedArtists = profile.mutedArtists
            )
            val personalBooks = HotChartsProvider.computePersonalHotBooks(
                savedBooks = savedBooksSnapshot,
                progressMap = progressSnapshot
            )
            Triple(profile, personalTracks, personalBooks)
        }
        val (profile, personalTracks, personalBooks) = computed
        uiState.update { cur ->
            val cat = cur.hotCatalog
            cur.copy(
                hotCatalog = cat.copy(
                    musicPersonal = personalTracks,
                    booksPersonal = personalBooks,
                    musicMainstream = filterShelf(cat.musicMainstream, profile),
                    musicRadio = filterShelf(cat.musicRadio, profile),
                    musicHiRes = filterShelf(cat.musicHiRes, profile),
                    musicQuickPicks = filterShelf(cat.musicQuickPicks, profile),
                    musicForgotten = filterShelf(cat.musicForgotten, profile),
                    musicRecommendationShelves = cat.musicRecommendationShelves
                        .map { filterShelf(it, profile) }
                        .filter { it.isLoading || it.items.isNotEmpty() }
                )
            )
        }
    }

    /**
     * Generates Mochy-style personalized Home shelves:
     * Quick picks, Forgotten favorites, Because you like <song>, More like <artist>,
     * New from your artists, matched Genres, and global Home shelves.
     */
    fun refreshPersonalizedRecommendations(forceRefresh: Boolean = false) {
        val nowMs = System.currentTimeMillis()
        if (!forceRefresh && (nowMs - lastRecRefreshAtMs) < 3 * 60 * 1000L &&
            uiState.value.hotCatalog.musicQuickPicks.items.isNotEmpty()
        ) {
            return
        }
        lastRecRefreshAtMs = nowMs
        personalRecsJob?.cancel()
        personalRecsJob = scope.launch {
            val state = uiState.value
            val tastes = state.tastePreferences
            val profile = currentTasteProfile(state)

            // 1. Offline Forgotten favorites query (0.2 * oldPlayTime > newPlayTime, >30 days ago)
            val forgottenTracks = runCatching {
                val rawForgotten = repository.getForgottenFavoriteTracks(state.allTracks, limit = 15)
                filterTracksByProfile(rawForgotten, profile)
            }.getOrDefault(emptyList())
            val forgottenShelf = if (forgottenTracks.isNotEmpty()) {
                forgottenTracks.toRankedShelf(
                    key = "rec_forgotten",
                    title = "Forgotten favorites",
                    sourceLine = "Loved on this phone"
                )
            } else {
                HotShelf(key = "rec_forgotten", title = "Forgotten favorites", sourceLine = "Loved on this phone")
            }

            if (uiState.value.hotCatalog.musicQuickPicks.items.isEmpty()) {
                uiState.update { cur ->
                    cur.copy(
                        hotCatalog = cur.hotCatalog.copy(
                            musicQuickPicks = cur.hotCatalog.musicQuickPicks.copy(isLoading = true),
                            musicForgotten = forgottenShelf
                        )
                    )
                }
            } else {
                uiState.update { cur ->
                    cur.copy(hotCatalog = cur.hotCatalog.copy(musicForgotten = forgottenShelf))
                }
            }

            // 2. Concurrent candidate gathering across seeds, sampled artists, genres, and YTM home
            val quickPicksTracks = mutableListOf<Track>()
            val dynamicShelves = mutableListOf<HotShelf<Track>>()

            coroutineScope {
                val seedSongs = profile.recentSeedSongs.take(4)

                // Fetch related tracks for up to top 3 seed songs (using local cache first)
                val seedRelatedJobs = seedSongs.take(3).map { seed ->
                    async { seed to loadAndCacheRelated(seed, limit = 16) }
                }

                // Fetch artist catalogs + current-year releases for sampled artists
                val currentYear = Calendar.getInstance().get(Calendar.YEAR).toString()
                val artistJobs = profile.sampledArtists.take(3).map { seedArtist ->
                    async {
                        val (allSongs, recentYearSongs) = runCatching {
                            ytmProvider.loadArtistCatalog(
                                artistBrowseId = seedArtist.artistBrowseId,
                                artistName = seedArtist.name,
                                targetYear = currentYear,
                                limit = 14
                            )
                        }.getOrDefault(emptyList<Track>() to emptyList())
                        Triple(seedArtist, allSongs, recentYearSongs)
                    }
                }

                // Fetch live mood/genre buttons from FEmusic_moods_and_genres
                val genreButtonsJob = async {
                    runCatching { ytmProvider.loadMusicGenres() }.getOrDefault(emptyList())
                }

                // Fetch global Home shelves from FEmusic_home
                val ytmHomeJob = async {
                    runCatching { ytmProvider.loadHomeShelves(limitPerShelf = 12) }.getOrDefault(emptyList())
                }

                val seedRelatedPairs = seedRelatedJobs.map { it.await() }
                seedRelatedPairs.forEach { (_, relTracks) -> quickPicksTracks += relTracks }

                // Fallback seed queries from active user-selected Music tastes when user has empty history
                if (quickPicksTracks.isEmpty()) {
                    val activeMusicTastes = tastes.interestsFor(TasteGroup.MUSIC)
                        .ifEmpty { listOf(TasteInterest.MUSIC_LOFI, TasteInterest.MUSIC_JAZZ) }
                    val fallbackJobs = activeMusicTastes.take(2).map { interest ->
                        async {
                            runCatching { ytmProvider.search(interest.musicQuerySeed).take(10) }
                                .getOrDefault(emptyList())
                        }
                    }
                    fallbackJobs.forEach { quickPicksTracks += it.await() }
                }

                // "Because you like <Song>" rows (top 2 recent seeds)
                seedRelatedPairs.take(2).forEachIndexed { idx, (seed, relTracks) ->
                    val filtered = RecommendationEngine.mixAndFilterCandidates(
                        discoveryCandidates = relTracks,
                        profile = profile,
                        limit = 14
                    )
                    if (filtered.isNotEmpty()) {
                        dynamicShelves += filtered.toRankedShelf(
                            key = "rec_because_${idx}_${seed.id.hashCode()}",
                            title = "Because you like ${seed.title}",
                            sourceLine = "Related to ${seed.artist}"
                        )
                    }
                }

                // "More like <Artist>" rows + "New from your artists"
                val artistResults = artistJobs.map { it.await() }
                val newReleasePool = mutableListOf<Track>()
                artistResults.take(2).forEachIndexed { idx, (seedArtist, songs, _) ->
                    val filtered = RecommendationEngine.mixAndFilterCandidates(
                        discoveryCandidates = songs,
                        profile = profile,
                        limit = 14,
                        maxPerArtist = 4
                    )
                    if (filtered.isNotEmpty()) {
                        dynamicShelves += filtered.toRankedShelf(
                            key = "rec_more_like_${idx}_${seedArtist.normalizedName.hashCode()}",
                            title = "More like ${seedArtist.name}",
                            sourceLine = "From your recent plays"
                        )
                    }
                }
                artistResults.forEach { (_, _, yearTracks) -> newReleasePool += yearTracks }
                val filteredNewReleases = filterTracksByProfile(newReleasePool, profile)
                    .distinctBy { it.id }
                    .take(15)
                if (filteredNewReleases.isNotEmpty()) {
                    dynamicShelves += filteredNewReleases.toRankedShelf(
                        key = "rec_new_from_artists",
                        title = "New from your artists",
                        sourceLine = "$currentYear releases"
                    )
                }

                // Genres rows ("FEmusic_moods_and_genres" matched to user tastes, or clean Music Taste rows)
                val liveGenres = genreButtonsJob.await()
                val chosenGenres = RecommendationEngine.selectGenreButtonsForUser(
                    availableGenres = liveGenres,
                    tastePreferences = tastes,
                    maxMatched = 2,
                    maxDiscovery = 1
                )
                val genreShelfJobs = chosenGenres.mapIndexed { idx, btn ->
                    async {
                        val tracks = runCatching {
                            ytmProvider.loadBrowseTracks(btn.browseId, btn.params, limit = 16)
                        }.getOrDefault(emptyList())
                        val filtered = RecommendationEngine.mixAndFilterCandidates(tracks, profile, limit = 14)
                        if (filtered.isNotEmpty()) {
                            filtered.toRankedShelf(
                                key = "rec_genre_${idx}_${btn.label.lowercase().hashCode()}",
                                title = btn.label,
                                sourceLine = "YouTube Music"
                            )
                        } else null
                    }
                }
                val loadedGenreShelves = genreShelfJobs.mapNotNull { it.await() }
                if (loadedGenreShelves.isNotEmpty()) {
                    dynamicShelves += loadedGenreShelves
                } else {
                    // Graceful taste-based rows if InnerTube mood buttons are unavailable offline/throttled
                    val fallbackInterests = tastes.interestsFor(TasteGroup.MUSIC)
                        .filter { !it.isBengali || tastes.hasBengaliPreference }
                        .take(3)
                    val tasteRowJobs = fallbackInterests.mapIndexed { idx, interest ->
                        async {
                            val tracks = runCatching {
                                ytmProvider.search(interest.musicQuerySeed).take(14)
                            }.getOrDefault(emptyList())
                            val filtered = RecommendationEngine.mixAndFilterCandidates(tracks, profile, limit = 12)
                            if (filtered.isNotEmpty()) {
                                filtered.toRankedShelf(
                                    key = "rec_taste_${idx}_${interest.id}",
                                    title = "${interest.label} mixes",
                                    sourceLine = "YouTube Music"
                                )
                            } else null
                        }
                    }
                    dynamicShelves += tasteRowJobs.mapNotNull { it.await() }
                }

                // Trending / Community Home shelves from FEmusic_home
                val homeShelves = ytmHomeJob.await()
                homeShelves
                    .filter { shelf ->
                        val low = shelf.title.lowercase()
                        tastes.hasBengaliPreference || (!low.contains("bengali") && !low.contains("bangla"))
                    }
                    .take(2)
                    .forEachIndexed { idx, shelf ->
                        val filtered = RecommendationEngine.mixAndFilterCandidates(shelf.tracks, profile, limit = 14)
                        if (filtered.isNotEmpty()) {
                            dynamicShelves += filtered.toRankedShelf(
                                key = "rec_ytm_home_${idx}_${shelf.title.lowercase().hashCode()}",
                                title = shelf.title,
                                sourceLine = "YouTube Music"
                            )
                        }
                    }
            }

            val mixedQuickPicks = RecommendationEngine.mixAndFilterCandidates(
                discoveryCandidates = quickPicksTracks,
                profile = profile,
                limit = 16
            )
            val quickPicksShelf = mixedQuickPicks.toRankedShelf(
                key = "rec_quick_picks",
                title = "Made for you",
                sourceLine = if (profile.recentSeedSongs.isNotEmpty()) {
                    "Based on what you play"
                } else {
                    "Based on what you picked"
                }
            )

            uiState.update { cur ->
                cur.copy(
                    hotCatalog = cur.hotCatalog.copy(
                        musicQuickPicks = quickPicksShelf,
                        musicForgotten = forgottenShelf,
                        musicRecommendationShelves = dynamicShelves
                            .distinctBy { it.title.lowercase() }
                    )
                )
            }
        }
    }

    private suspend fun loadAndCacheRelated(seed: Track, limit: Int): List<Track> {
        val cached = runCatching { repository.getCachedRelatedSongs(seed.id, limit) }.getOrDefault(emptyList())
        if (cached.isNotEmpty()) return cached

        val vid = seed.ytmVideoId
            ?: runCatching { ytmProvider.search("${seed.title} ${seed.artist}".trim()).firstOrNull()?.ytmVideoId }
                .getOrNull()
            ?: return emptyList()

        val fetched = runCatching {
            ytmProvider.loadRelatedForVideo(vid, seed.relatedBrowseId, limit = limit)
        }.getOrDefault(emptyList())
        if (fetched.isNotEmpty()) {
            runCatching { repository.cacheRelatedSongs(seed.id, fetched) }
        }
        return fetched
    }

    private fun currentTasteProfile(state: ShabekiUiState = uiState.value): RecommendationEngine.TasteProfile {
        val favIds = state.favoriteIds
        val favoriteTracks = state.allTracks.filter { it.id in favIds }
        return RecommendationEngine.buildTasteProfile(
            logs = listeningLogs.value,
            favoriteTracks = favoriteTracks,
            knownLibraryTracks = state.allTracks,
            tastePreferences = state.tastePreferences,
            skipSignals = state.skipSignals,
            notRecommendedIds = state.notRecommendedIds
        )
    }

    private fun filterTracksByProfile(
        tracks: List<Track>,
        profile: RecommendationEngine.TasteProfile
    ): List<Track> = tracks.filter { t ->
        t.id !in profile.excludedTrackIds &&
            (t.ytmVideoId == null || "ytm_${t.ytmVideoId}" !in profile.excludedTrackIds) &&
            RecommendationEngine.parseArtists(t.artist)
                .none { RecommendationEngine.normalizeArtistKey(it) in profile.mutedArtists }
    }

    private fun filterShelf(
        shelf: HotShelf<Track>,
        profile: RecommendationEngine.TasteProfile
    ): HotShelf<Track> {
        if (shelf.items.isEmpty()) return shelf
        val kept = filterTracksByProfile(shelf.items.map { it.item }, profile)
        if (kept.size == shelf.items.size) return shelf
        return shelf.copy(
            items = kept.mapIndexed { idx, track -> RankedHotItem(rank = idx + 1, item = track) }
        )
    }

    fun selectMusicTasteChip(chipId: String) {
        val cleanId = chipId.ifBlank { "for_you" }
        val tastes = uiState.value.tastePreferences
        val interest = TasteInterest.fromId(cleanId)?.takeIf { it.group == TasteGroup.MUSIC }
        val cachedMain = hotChartsProvider.getCachedMainstreamShelf(cleanId, tastes)
        val cachedHiRes = hotChartsProvider.getCachedHiResShelf(cleanId)
        val cachedMixes = interest?.let { hotChartsProvider.getCachedChipMixes(it.id) }
        val loadingMainstream = if (interest != null) {
            HotShelf<Track>(
                key = "hot_music",
                title = "Picked in ${interest.label}",
                sourceLine = "YouTube Music",
                isLoading = true
            )
        } else {
            HotShelf<Track>(
                key = "hot_music",
                title = "For your taste",
                sourceLine = "Loading picks...",
                isLoading = true
            )
        }
        val loadingHiRes = HotShelf<Track>(
            key = "hot_hires",
            title = "Hi-res concerts",
            sourceLine = "Internet Archive",
            isLoading = true
        )
        uiState.update { state ->
            val profile = currentTasteProfile(state)
            val resolvedMixes = if (interest == null) {
                emptyList()
            } else {
                cachedMixes?.map { filterShelf(it, profile) }.orEmpty()
            }
            val resolvedMixesChip = when {
                interest == null -> cleanId
                cachedMixes != null -> cleanId
                else -> ""
            }
            state.copy(
                hotCatalog = state.hotCatalog.copy(
                    activeMusicChipId = cleanId,
                    musicMainstream = cachedMain?.let { filterShelf(it, profile) } ?: loadingMainstream,
                    musicHiRes = cachedHiRes?.let { filterShelf(it, profile) } ?: loadingHiRes,
                    stageMixes = resolvedMixes,
                    stageMixesChipId = resolvedMixesChip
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
        refreshTop50Playlists(forceRefresh)
        refreshHotRadio(forceRefresh)
        refreshHotHiRes(forceRefresh)
        refreshHotEbooks(forceRefresh)
        refreshHotAudiobooks(forceRefresh)
        if (forceRefresh) {
            refreshPersonalizedRecommendations(forceRefresh = true)
        }
    }

    fun openTopChartPlaylist(playlistId: String?) {
        uiState.update { it.copy(selectedTopChartPlaylistId = playlistId) }
    }

    fun playTopChartPlaylist(
        playlist: TopChartPlaylist,
        startIndex: Int = 0,
        shuffle: Boolean = false,
        openPlatterAfter: Boolean = true
    ) {
        if (playlist.tracks.isEmpty()) return
        val ordered = if (shuffle) {
            playlist.tracks.shuffled()
        } else {
            val idx = startIndex.coerceIn(0, playlist.tracks.lastIndex)
            playlist.tracks.drop(idx) + playlist.tracks.take(idx)
        }
        playHotTrack(ordered.first(), ordered, openPlatterAfter = openPlatterAfter)
    }

    fun refreshPersonalizedRecommendationsForTrigger(forceRefresh: Boolean = false) {
        refreshPersonalizedRecommendations(forceRefresh)
    }

    fun saveTastePreferences(selectedIds: Set<String>) {
        val prefs = TastePreferences(selectedIds = selectedIds)
        scope.launch {
            repository.setTastePreferences(selectedIds)
        }
        initialized = true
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
                    val playableQueue = queueContext.filter {
                        it.id == track.id || it.ytmVideoId != null || it.mediaUri.startsWith("http") || it.mediaUri.startsWith("ytm://")
                    }.ifEmpty { listOf(track) }
                    musicCoordinator.playAndSaveYtmTrack(
                        track = track,
                        openPlatterAfter = openPlatterAfter,
                        queueContext = playableQueue
                    )
                } else {
                    resolveHotJob?.cancel()
                    uiState.update { it.copy(resolvingHotTrackId = track.id) }
                    resolveHotJob = scope.launch {
                        try {
                            val query = "${track.title} ${track.artist}".trim()
                            val matches = ytmProvider.search(query)
                            if (!isActive) return@launch
                            val playable = matches.firstOrNull()?.let { found ->
                                val preferredArt = found.artworkUri
                                    ?.takeUnless { it.contains("ytimg.com", ignoreCase = true) && !track.artworkUri.isNullOrBlank() }
                                    ?: track.artworkUri
                                    ?: found.artworkUri
                                found.copy(artworkUri = preferredArt)
                            }
                            if (playable != null) {
                                val playableQueue = queueContext.filter {
                                    it.id != track.id && (
                                        it.ytmVideoId != null ||
                                            it.mediaUri.startsWith("http") ||
                                            it.mediaUri.startsWith("ytm") ||
                                            it.sourceType == SourceType.YTM
                                        )
                                }
                                musicCoordinator.playAndSaveYtmTrack(
                                    track = playable,
                                    openPlatterAfter = openPlatterAfter,
                                    queueContext = listOf(playable) + playableQueue
                                )
                            } else {
                                uiState.update {
                                    it.copy(statusBanner = "Couldn't match \"${track.title}\" on YouTube Music")
                                }
                            }
                        } catch (ce: CancellationException) {
                            throw ce
                        } catch (_: Throwable) {
                            if (isActive) {
                                uiState.update {
                                    it.copy(statusBanner = "Couldn't match \"${track.title}\" on YouTube Music")
                                }
                            }
                        } finally {
                            uiState.update { cur ->
                                if (cur.resolvingHotTrackId == track.id) cur.copy(resolvingHotTrackId = null) else cur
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
        val profile = currentTasteProfile(state)
        val tastes = state.tastePreferences
        val musicChip = state.hotCatalog.activeMusicChipId
        val bookChip = state.hotCatalog.activeBookChipId
        val cachedPlaylists = hotChartsProvider.getCachedTop50Playlists(tastes)
        uiState.update { cur ->
            cur.copy(
                hotCatalog = cur.hotCatalog.copy(
                    topChartsPlaylists = if (cachedPlaylists.isNotEmpty()) cachedPlaylists else cur.hotCatalog.topChartsPlaylists,
                    musicMainstream = (hotChartsProvider.getCachedMainstreamShelf(musicChip, tastes)
                        ?: cur.hotCatalog.musicMainstream).let { filterShelf(it, profile) },
                    musicRadio = (hotChartsProvider.getCachedRadioShelf(tastes)
                        ?: cur.hotCatalog.musicRadio).let { filterShelf(it, profile) },
                    musicHiRes = (hotChartsProvider.getCachedHiResShelf(musicChip)
                        ?: cur.hotCatalog.musicHiRes).let { filterShelf(it, profile) },
                    booksEbooks = hotChartsProvider.getCachedEbooksShelf(bookChip)
                        ?: cur.hotCatalog.booksEbooks,
                    booksAudiobooks = hotChartsProvider.getCachedAudiobooksShelf(bookChip)
                        ?: cur.hotCatalog.booksAudiobooks
                )
            )
        }
    }

    private fun refreshTop50Playlists(forceRefresh: Boolean = false) {
        val tastes = uiState.value.tastePreferences
        topChartsJob?.cancel()
        topChartsJob = scope.launch {
            if (uiState.value.hotCatalog.topChartsPlaylists.isEmpty()) {
                uiState.update { it.copy(hotCatalog = it.hotCatalog.copy(isLoadingTopCharts = true)) }
            }
            val loaded = runCatching {
                hotChartsProvider.loadTop50Playlists(tastes, forceRefresh)
            }.getOrDefault(emptyList())
            uiState.update { cur ->
                cur.copy(
                    hotCatalog = cur.hotCatalog.copy(
                        topChartsPlaylists = if (loaded.isNotEmpty()) loaded else cur.hotCatalog.topChartsPlaylists,
                        isLoadingTopCharts = false
                    )
                )
            }
        }
    }

    private var stageMixesJob: Job? = null

    /** Fills the active genre tab's crate on Home with its mood mixes; the For you tab needs none. */
    private fun refreshStageMixes(forceRefresh: Boolean = false) {
        val chipId = uiState.value.hotCatalog.activeMusicChipId
        val interest = TasteInterest.fromId(chipId)?.takeIf { it.group == TasteGroup.MUSIC }
        stageMixesJob?.cancel()
        if (interest == null) {
            uiState.update { it.copy(hotCatalog = it.hotCatalog.copy(stageMixes = emptyList(), stageMixesChipId = chipId)) }
            return
        }
        stageMixesJob = scope.launch {
            val loaded = runCatching { hotChartsProvider.loadChipMixes(interest, forceRefresh) }
                .getOrDefault(emptyList())
            uiState.update { cur ->
                if (cur.hotCatalog.activeMusicChipId != chipId) {
                    cur
                } else {
                    val prof = currentTasteProfile(cur)
                    cur.copy(
                        hotCatalog = cur.hotCatalog.copy(
                            stageMixes = loaded.map { filterShelf(it, prof) },
                            stageMixesChipId = chipId
                        )
                    )
                }
            }
        }
    }

    private fun refreshHotMainstream(forceRefresh: Boolean = false) {
        val chipId = uiState.value.hotCatalog.activeMusicChipId
        val interest = TasteInterest.fromId(chipId)?.takeIf { it.group == TasteGroup.MUSIC }
        val tastes = uiState.value.tastePreferences
        refreshStageMixes(forceRefresh)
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
                    val prof = currentTasteProfile(it)
                    it.copy(hotCatalog = it.hotCatalog.copy(musicMainstream = filterShelf(loaded.copy(isLoading = false), prof)))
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
                val prof = currentTasteProfile(it)
                it.copy(hotCatalog = it.hotCatalog.copy(musicRadio = filterShelf(loaded.copy(isLoading = false), prof)))
            }
            updatePersonalHot()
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
                    val prof = currentTasteProfile(it)
                    it.copy(hotCatalog = it.hotCatalog.copy(musicHiRes = filterShelf(loaded.copy(isLoading = false), prof)))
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
