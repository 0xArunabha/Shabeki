package com.kissa.player.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsBottomHeight
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kissa.player.data.model.BookItem
import com.kissa.player.data.model.HotCatalogState
import com.kissa.player.data.model.SearchCatalogSource
import com.kissa.player.data.model.SearchQuerySuggestion
import com.kissa.player.data.model.SearchScope
import com.kissa.player.data.model.SourceType
import com.kissa.player.data.model.TasteGroup
import com.kissa.player.data.model.TasteInterest
import com.kissa.player.data.model.TastePreferences
import com.kissa.player.data.model.Track
import com.kissa.player.data.source.SearchHistoryEngine
import com.kissa.player.ui.components.HotSearchTracksGroup
import com.kissa.player.ui.components.SearchMotionShell
import com.kissa.player.ui.components.SearchTypingSuggestionRow
import com.kissa.player.ui.components.formatTimecode
import com.kissa.player.ui.components.kissaTactilePress
import com.kissa.player.ui.components.rememberSearchScrollDismissConnection
import com.kissa.player.ui.theme.LocalKissaColors
import com.kissa.player.ui.theme.LocalKissaTypography
import com.kissa.player.ui.theme.forScript

internal val MUSIC_QUICK_PILLS = listOf(
    "Jazz Piano",
    "Ambient",
    "Lo-Fi Beats",
    "City Pop",
    "Bossa Nova",
    "Modal Jazz",
    "Post-Rock"
)

internal val MUSIC_DEFAULT_SUGGESTIONS = listOf(
    SearchQuerySuggestion("late night jazz piano trio", "NOCTURNE"),
    SearchQuerySuggestion("24bit concert", "HI-RES FLAC"),
    SearchQuerySuggestion("chill lofi beats instrumental", "STUDY"),
    SearchQuerySuggestion("bossa nova acoustic trio", "LOUNGE"),
    SearchQuerySuggestion("modal jazz quartet", "JAZZ"),
    SearchQuerySuggestion("ambient electronic", "ATMOS")
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SearchScreen(
    discoverQuery: String,
    allTracks: List<Track>,
    ytmResults: List<Track>,
    isSearchingYtm: Boolean,
    activeTrackId: String?,
    isDarkSurface: Boolean,
    resolveCoverResId: (String?) -> Int,
    onToggleSurface: () -> Unit,
    onQueryChange: (String) -> Unit,
    onSubmitSearch: () -> Unit,
    onSelectQuickQuery: (String) -> Unit,
    onPlayLibraryTrack: (Track, List<Track>) -> Unit,
    onPlayYtmTrack: (Track) -> Unit,
    onSaveYtmTrack: (Track) -> Unit,
    onRemoveSavedYtmTrack: (String) -> Unit,
    modifier: Modifier = Modifier,
    searchSourceTab: SearchCatalogSource = SearchCatalogSource.ALL,
    archiveOrgResults: List<Track> = emptyList(),
    isSearchingArchiveOrg: Boolean = false,
    radioStations: List<Track> = emptyList(),
    radioBrowserResults: List<Track> = emptyList(),
    navidromeResults: List<Track> = emptyList(),
    isSearchingRadio: Boolean = false,
    isSearchingNavidrome: Boolean = false,
    radioSearchError: String? = null,
    navidromeError: String? = null,
    navidromeConfigured: Boolean = false,
    onSelectSourceTab: (SearchCatalogSource) -> Unit = {},
    onPlayHiResTrack: (Track, List<Track>) -> Unit = { _, _ -> },
    onSaveHiResTrack: (Track) -> Unit = {},
    onRemoveSavedHiResTrack: (String) -> Unit = {},
    onDownloadAlbum: (String, List<Track>, String) -> Unit = { _, _, _ -> },
    onPlayRadioStation: (Track) -> Unit = {},
    onOpenSourcesSettings: () -> Unit = {},
    favoriteIds: Set<String> = emptySet(),
    cachedVideoIds: Set<String> = emptySet(),
    downloadingVideoIds: Set<String> = emptySet(),
    onToggleFavorite: (String) -> Unit = {},
    onAddToPlaylist: (Track) -> Unit = {},
    onToggleOfflineYtm: (Track) -> Unit = {},
    onPlayNext: (Track) -> Unit = {},
    onAddToQueue: (Track) -> Unit = {},
    onShareTrackCard: (Track) -> Unit = {},
    onPlayWithVinylSides: (List<Track>) -> Unit = {},
    hotCatalog: HotCatalogState = HotCatalogState(),
    activeSearchScope: SearchScope = SearchScope.MUSIC,
    resolvingHotTrackId: String? = null,
    tastePreferences: TastePreferences = TastePreferences(),
    recentMusicSearches: List<String> = emptyList(),
    onRemoveRecentMusicSearch: (String) -> Unit = {},
    onClearRecentMusicSearches: () -> Unit = {},
    onSelectSearchScope: (SearchScope) -> Unit = {},
    onPlayHotTrack: (Track, List<Track>) -> Unit = { _, _ -> },
    onOpenHotBook: (BookItem) -> Unit = {},
    onOpenHotSeeAll: (String) -> Unit = {}
) {
    val colors = LocalKissaColors.current
    val typo = LocalKissaTypography.current
    val focusManager = LocalFocusManager.current
    val searchFocusRequester = remember { FocusRequester() }
    val pillInteractionSource = remember { MutableInteractionSource() }
    var isSearchFocused by remember { mutableStateOf(false) }
    val hotListState = rememberLazyListState()
    val suggestionsListState = rememberLazyListState()
    val resultsListState = rememberLazyListState()
    val suggestionsScrollDismiss = rememberSearchScrollDismissConnection(hideKeyboardOnly = true)
    val resultsScrollDismiss = rememberSearchScrollDismissConnection(hideKeyboardOnly = false)

    val trimmed = discoverQuery.trim()
    val hasNonDefaultSource = searchSourceTab != SearchCatalogSource.ALL
    val showResults = trimmed.length >= 2 || hasNonDefaultSource
    val isFocusedVisual = isSearchFocused || showResults || trimmed.isNotEmpty()

    BackHandler(enabled = isSearchFocused && trimmed.isEmpty()) {
        focusManager.clearFocus()
    }
    BackHandler(enabled = !isSearchFocused && hasNonDefaultSource && trimmed.isEmpty()) {
        onSelectSourceTab(SearchCatalogSource.ALL)
    }

    val musicLocalHints = rememberMusicLocalHints(allTracks)
    val typingSuggestions = remember(trimmed, recentMusicSearches, tastePreferences, musicLocalHints) {
        SearchHistoryEngine.buildMusicSuggestions(
            query = trimmed,
            recentQueries = recentMusicSearches,
            tastePreferences = tastePreferences,
            localHints = musicLocalHints,
            defaults = MUSIC_DEFAULT_SUGGESTIONS
        )
    }

    val searchPillBg by animateColorAsState(
        targetValue = if (isSearchFocused) colors.surfaceContainerLow else colors.surfaceContainerLowest,
        animationSpec = tween(160),
        label = "searchPillBg"
    )
    val searchPillBorder by animateColorAsState(
        targetValue = if (isSearchFocused) {
            colors.primary.copy(alpha = 0.85f)
        } else {
            colors.outlineVariant.copy(alpha = 0.7f)
        },
        animationSpec = tween(160),
        label = "searchPillBorder"
    )

    SearchMotionShell(
        isFocusedVisual = isFocusedVisual,
        showResults = showResults,
        modifier = modifier,
        headerContent = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = "Search",
                    style = typo.crateDisplay,
                    color = colors.onSurface
                )
                Text(
                    text = "Find songs, live radio, ebooks & audiobooks",
                    style = typo.body,
                    color = colors.onSurfaceVariant
                )
            }
        },
        topChromeContent = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 8.dp)
            ) {

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp)
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(searchPillBg)
                        .border(1.dp, searchPillBorder, RoundedCornerShape(12.dp))
                        .clickable(
                            interactionSource = pillInteractionSource,
                            indication = null
                        ) { searchFocusRequester.requestFocus() }
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (isFocusedVisual) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Exit search",
                            tint = colors.primary,
                            modifier = Modifier
                                .size(20.dp)
                                .clickable {
                                    if (discoverQuery.isNotEmpty()) onQueryChange("")
                                    if (hasNonDefaultSource) onSelectSourceTab(SearchCatalogSource.ALL)
                                    focusManager.clearFocus()
                                }
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.Search,
                            contentDescription = null,
                            tint = colors.primary,
                            modifier = Modifier.size(19.dp)
                        )
                    }
                    Spacer(Modifier.width(10.dp))
                    Box(modifier = Modifier.weight(1f)) {
                        if (discoverQuery.isEmpty()) {
                            Text(
                                text = when (searchSourceTab) {
                                    SearchCatalogSource.RADIO -> "Search Radio Browser or live FLAC radio..."
                                    SearchCatalogSource.ARCHIVE_ORG -> "Search Hi-Res 24-bit / 16-bit FLAC albums..."
                                    SearchCatalogSource.YTM -> "Search YouTube Music catalog..."
                                    SearchCatalogSource.NAVIDROME -> if (navidromeConfigured) "Search your Navidrome server..." else "Configure Navidrome in Settings -> Sources"
                                    SearchCatalogSource.ALL -> "Search YT Music 1st, Hi-Res FLAC, or Radio..."
                                },
                                style = typo.body,
                                color = colors.outline,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        BasicTextField(
                            value = discoverQuery,
                            onValueChange = onQueryChange,
                            singleLine = true,
                            textStyle = typo.body.copy(color = colors.onSurface),
                            cursorBrush = SolidColor(colors.primary),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                            keyboardActions = KeyboardActions(onSearch = {
                                onSubmitSearch()
                                focusManager.clearFocus()
                            }),
                            modifier = Modifier
                                .fillMaxWidth()
                                .focusRequester(searchFocusRequester)
                                .onFocusChanged { isSearchFocused = it.isFocused }
                        )
                    }
                    if (trimmed.length >= 2) {
                        Spacer(Modifier.width(6.dp))
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(colors.primary)
                                .clickable {
                                    onSubmitSearch()
                                    focusManager.clearFocus()
                                }
                                .padding(horizontal = 9.dp, vertical = 4.dp)
                        ) {
                            Text(
                                text = "FIND",
                                style = typo.uiMicro,
                                color = colors.onPrimary
                            )
                        }
                    }
                    if (discoverQuery.isNotEmpty()) {
                        Spacer(Modifier.width(8.dp))
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Clear search",
                            tint = colors.outline,
                            modifier = Modifier
                                .size(18.dp)
                                .clickable { onQueryChange("") }
                        )
                    }
                }
            }
        },
        resultFiltersContent = {
            MusicSearchFilterStrip(
                searchSourceTab = searchSourceTab,
                onSelectSourceTab = onSelectSourceTab
            )
        },
        hotBrowseContent = {
            MusicHotBrowsePane(
                hotCatalog = hotCatalog,
                activeTrackId = activeTrackId,
                resolvingHotTrackId = resolvingHotTrackId,
                resolveCoverResId = resolveCoverResId,
                listState = hotListState,
                onPlayHotTrack = onPlayHotTrack,
                onOpenHotBook = onOpenHotBook,
                onOpenHotSeeAll = onOpenHotSeeAll
            )
        },
        typingSuggestionsContent = {
            MusicTypingSuggestionsPane(
                trimmedQuery = trimmed,
                searchSourceTab = searchSourceTab,
                suggestions = typingSuggestions,
                hasRecentHistory = recentMusicSearches.isNotEmpty(),
                listState = suggestionsListState,
                modifier = Modifier.nestedScroll(suggestionsScrollDismiss),
                onSelectSourceTab = { src ->
                    onSelectSourceTab(src)
                    if (src == SearchCatalogSource.RADIO || src == SearchCatalogSource.NAVIDROME) {
                        focusManager.clearFocus()
                    }
                },
                onRunQuery = { q ->
                    onSelectQuickQuery(q)
                    focusManager.clearFocus()
                },
                onPrefillQuery = onQueryChange,
                onRemoveRecent = onRemoveRecentMusicSearch,
                onClearHistory = onClearRecentMusicSearches
            )
        },
        resultsContent = {
            MusicSearchResultsPane(
                discoverQuery = discoverQuery,
                allTracks = allTracks,
                ytmResults = ytmResults,
                isSearchingYtm = isSearchingYtm,
                activeTrackId = activeTrackId,
                resolveCoverResId = resolveCoverResId,
                onQueryChange = onQueryChange,
                onSubmitSearch = onSubmitSearch,
                onSelectQuickQuery = { q ->
                    onSelectQuickQuery(q)
                    focusManager.clearFocus()
                },
                onPlayLibraryTrack = onPlayLibraryTrack,
                onPlayYtmTrack = onPlayYtmTrack,
                onSaveYtmTrack = onSaveYtmTrack,
                onRemoveSavedYtmTrack = onRemoveSavedYtmTrack,
                searchSourceTab = searchSourceTab,
                archiveOrgResults = archiveOrgResults,
                isSearchingArchiveOrg = isSearchingArchiveOrg,
                radioStations = radioStations,
                radioBrowserResults = radioBrowserResults,
                navidromeResults = navidromeResults,
                isSearchingRadio = isSearchingRadio,
                isSearchingNavidrome = isSearchingNavidrome,
                radioSearchError = radioSearchError,
                navidromeError = navidromeError,
                navidromeConfigured = navidromeConfigured,
                onSelectSourceTab = onSelectSourceTab,
                onPlayHiResTrack = onPlayHiResTrack,
                onSaveHiResTrack = onSaveHiResTrack,
                onRemoveSavedHiResTrack = onRemoveSavedHiResTrack,
                onDownloadAlbum = onDownloadAlbum,
                onPlayRadioStation = onPlayRadioStation,
                onOpenSourcesSettings = onOpenSourcesSettings,
                favoriteIds = favoriteIds,
                cachedVideoIds = cachedVideoIds,
                downloadingVideoIds = downloadingVideoIds,
                onToggleFavorite = onToggleFavorite,
                onAddToPlaylist = onAddToPlaylist,
                onToggleOfflineYtm = onToggleOfflineYtm,
                onPlayNext = onPlayNext,
                onAddToQueue = onAddToQueue,
                onShareTrackCard = onShareTrackCard,
                onPlayWithVinylSides = onPlayWithVinylSides,
                typingSuggestions = typingSuggestions,
                onRemoveRecentMusicSearch = onRemoveRecentMusicSearch,
                listState = resultsListState,
                modifier = Modifier.nestedScroll(resultsScrollDismiss)
            )
        }
    )
}

@Composable
internal fun rememberMusicLocalHints(allTracks: List<Track>): List<Pair<String, String>> =
    remember(allTracks) {
        buildList {
            val seen = HashSet<String>()
            allTracks.forEach { t ->
                val artist = t.artist.trim()
                if (artist.length >= 2 && seen.add(artist.lowercase())) {
                    add(artist to "IN LIBRARY")
                }
                val album = t.album.trim()
                if (album.length >= 2 && seen.add(album.lowercase())) {
                    add(album to "ALBUM · LIBRARY")
                }
            }
        }
    }

@Composable
internal fun MusicSearchFilterStrip(
    searchSourceTab: SearchCatalogSource,
    onSelectSourceTab: (SearchCatalogSource) -> Unit
) {
    val colors = LocalKissaColors.current
    val typo = LocalKissaTypography.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 8.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 18.dp),
            horizontalArrangement = Arrangement.spacedBy(20.dp)
        ) {
            SearchCatalogSource.entries.forEach { source ->
                val selected = source == searchSourceTab
                val tabFg by animateColorAsState(
                    targetValue = if (selected) colors.primary else colors.onSurfaceVariant,
                    animationSpec = tween(160),
                    label = "searchSrcFg"
                )
                Column(
                    modifier = Modifier
                        .clickable { onSelectSourceTab(source) }
                        .padding(top = 4.dp),
                    horizontalAlignment = Alignment.Start
                ) {
                    Text(
                        text = source.label.uppercase(),
                        style = typo.uiMicro.copy(
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                        ),
                        color = tabFg,
                        maxLines = 1,
                        softWrap = false
                    )
                    Spacer(Modifier.height(6.dp))
                    Box(
                        modifier = Modifier
                            .width(20.dp)
                            .height(2.dp)
                            .background(if (selected) colors.primary else Color.Transparent)
                    )
                }
            }
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp)
                .height(1.dp)
                .background(colors.outlineVariant.copy(alpha = 0.45f))
        )
    }
}

@Composable
internal fun MusicHotBrowsePane(
    hotCatalog: HotCatalogState,
    activeTrackId: String?,
    resolvingHotTrackId: String?,
    resolveCoverResId: (String?) -> Int,
    listState: LazyListState,
    onPlayHotTrack: (Track, List<Track>) -> Unit,
    onOpenHotBook: (BookItem) -> Unit,
    onOpenHotSeeAll: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    LazyColumn(
        state = listState,
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 4.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item(key = "discover_hot_songs") {
            HotSearchTracksGroup(
                shelf = hotCatalog.musicMainstream,
                activeTrackId = activeTrackId,
                resolvingHotTrackId = resolvingHotTrackId,
                resolveCoverResId = resolveCoverResId,
                onPlayTrack = onPlayHotTrack,
                onSeeAll = { onOpenHotSeeAll(hotCatalog.musicMainstream.key) }
            )
        }
        item(key = "discover_rec_quick_picks") {
            HotSearchTracksGroup(
                shelf = hotCatalog.musicQuickPicks,
                activeTrackId = activeTrackId,
                resolvingHotTrackId = resolvingHotTrackId,
                resolveCoverResId = resolveCoverResId,
                onPlayTrack = onPlayHotTrack,
                onSeeAll = { onOpenHotSeeAll(hotCatalog.musicQuickPicks.key) }
            )
        }
        item(key = "discover_hot_hires") {
            HotSearchTracksGroup(
                shelf = hotCatalog.musicHiRes,
                activeTrackId = activeTrackId,
                resolvingHotTrackId = resolvingHotTrackId,
                resolveCoverResId = resolveCoverResId,
                onPlayTrack = onPlayHotTrack,
                onSeeAll = { onOpenHotSeeAll(hotCatalog.musicHiRes.key) }
            )
        }
        item(key = "discover_hot_radio") {
            HotSearchTracksGroup(
                shelf = hotCatalog.musicRadio,
                activeTrackId = activeTrackId,
                resolvingHotTrackId = resolvingHotTrackId,
                resolveCoverResId = resolveCoverResId,
                onPlayTrack = onPlayHotTrack,
                onSeeAll = { onOpenHotSeeAll(hotCatalog.musicRadio.key) }
            )
        }
        item(key = "discover_rec_forgotten") {
            HotSearchTracksGroup(
                shelf = hotCatalog.musicForgotten,
                activeTrackId = activeTrackId,
                resolvingHotTrackId = resolvingHotTrackId,
                resolveCoverResId = resolveCoverResId,
                onPlayTrack = onPlayHotTrack,
                onSeeAll = { onOpenHotSeeAll(hotCatalog.musicForgotten.key) }
            )
        }
        item(key = "discover_hot_own") {
            HotSearchTracksGroup(
                shelf = hotCatalog.musicPersonal,
                activeTrackId = activeTrackId,
                resolvingHotTrackId = resolvingHotTrackId,
                resolveCoverResId = resolveCoverResId,
                onPlayTrack = onPlayHotTrack,
                onSeeAll = { onOpenHotSeeAll(hotCatalog.musicPersonal.key) }
            )
        }
        items(
            items = hotCatalog.musicRecommendationShelves.take(4),
            key = { shelf -> "discover_rec_dyn_${shelf.key}" }
        ) { shelf ->
            HotSearchTracksGroup(
                shelf = shelf,
                activeTrackId = activeTrackId,
                resolvingHotTrackId = resolvingHotTrackId,
                resolveCoverResId = resolveCoverResId,
                onPlayTrack = onPlayHotTrack,
                onSeeAll = { onOpenHotSeeAll(shelf.key) }
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun MusicTypingSuggestionsPane(
    trimmedQuery: String,
    searchSourceTab: SearchCatalogSource,
    suggestions: List<SearchQuerySuggestion>,
    hasRecentHistory: Boolean,
    listState: LazyListState,
    onSelectSourceTab: (SearchCatalogSource) -> Unit,
    onRunQuery: (String) -> Unit,
    onPrefillQuery: (String) -> Unit,
    onRemoveRecent: (String) -> Unit,
    onClearHistory: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalKissaColors.current
    val typo = LocalKissaTypography.current

    LazyColumn(
        state = listState,
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 4.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item(key = "music_typing_sources") {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(SearchCatalogSource.entries, key = { "m_src_chip_${it.name}" }) { src ->
                    val selected = src == searchSourceTab
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (selected) colors.primary else colors.surfaceContainerHigh)
                            .border(
                                1.dp,
                                colors.outlineVariant.copy(alpha = if (selected) 0f else 0.55f),
                                RoundedCornerShape(10.dp)
                            )
                            .clickable { onSelectSourceTab(src) }
                            .padding(horizontal = 11.dp, vertical = 6.dp)
                    ) {
                        Text(
                            text = src.label,
                            style = typo.uiMicro.copy(fontWeight = FontWeight.SemiBold),
                            color = if (selected) colors.onPrimary else colors.primary,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }
        }

        if (trimmedQuery.isEmpty()) {
            item(key = "music_typing_pills") {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "QUICK GENRES",
                        style = typo.uiMicro.copy(fontWeight = FontWeight.Bold),
                        color = colors.onSurfaceVariant
                    )
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(MUSIC_QUICK_PILLS, key = { "m_pill_$it" }) { genre ->
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(colors.surfaceContainer)
                                    .clickable { onRunQuery(genre) }
                                    .padding(horizontal = 12.dp, vertical = 7.dp)
                            ) {
                                Text(
                                    text = genre,
                                    style = typo.uiMicro.copy(fontWeight = FontWeight.Medium),
                                    color = colors.onSurface,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
                    }
                }
            }
        }

        item(key = "music_typing_header") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 2.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = when {
                        trimmedQuery.isNotEmpty() -> "MATCHING SUGGESTIONS FOR \"$trimmedQuery\""
                        hasRecentHistory -> "RECENT & TRY SEARCHING"
                        else -> "TRY SEARCHING"
                    },
                    style = typo.uiMicro.copy(fontWeight = FontWeight.Bold),
                    color = colors.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                if (trimmedQuery.isEmpty() && hasRecentHistory) {
                    Text(
                        text = "CLEAR",
                        style = typo.uiMicro.copy(fontWeight = FontWeight.SemiBold),
                        color = colors.primary,
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .clickable { onClearHistory() }
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
            }
        }

        items(
            items = suggestions,
            key = { "music_sug_${it.query}_${it.isRecent}" }
        ) { suggestion ->
            SearchTypingSuggestionRow(
                suggestion = suggestion,
                onRunQuery = onRunQuery,
                onPrefillQuery = onPrefillQuery,
                onRemoveRecent = if (suggestion.isRecent) onRemoveRecent else null
            )
        }

        item(key = "music_typing_ime_pad") {
            Spacer(Modifier.windowInsetsBottomHeight(WindowInsets.ime))
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun MusicSearchResultsPane(
    discoverQuery: String,
    allTracks: List<Track>,
    ytmResults: List<Track>,
    isSearchingYtm: Boolean,
    activeTrackId: String?,
    resolveCoverResId: (String?) -> Int,
    onQueryChange: (String) -> Unit,
    onSubmitSearch: () -> Unit,
    onSelectQuickQuery: (String) -> Unit,
    onPlayLibraryTrack: (Track, List<Track>) -> Unit,
    onPlayYtmTrack: (Track) -> Unit,
    onSaveYtmTrack: (Track) -> Unit,
    onRemoveSavedYtmTrack: (String) -> Unit,
    searchSourceTab: SearchCatalogSource,
    archiveOrgResults: List<Track>,
    isSearchingArchiveOrg: Boolean,
    radioStations: List<Track>,
    radioBrowserResults: List<Track>,
    navidromeResults: List<Track>,
    isSearchingRadio: Boolean,
    isSearchingNavidrome: Boolean,
    radioSearchError: String?,
    navidromeError: String?,
    navidromeConfigured: Boolean,
    onSelectSourceTab: (SearchCatalogSource) -> Unit,
    onPlayHiResTrack: (Track, List<Track>) -> Unit,
    onSaveHiResTrack: (Track) -> Unit,
    onRemoveSavedHiResTrack: (String) -> Unit,
    onDownloadAlbum: (String, List<Track>, String) -> Unit,
    onPlayRadioStation: (Track) -> Unit,
    onOpenSourcesSettings: () -> Unit,
    favoriteIds: Set<String>,
    cachedVideoIds: Set<String>,
    downloadingVideoIds: Set<String>,
    onToggleFavorite: (String) -> Unit,
    onAddToPlaylist: (Track) -> Unit,
    onToggleOfflineYtm: (Track) -> Unit,
    onPlayNext: (Track) -> Unit,
    onAddToQueue: (Track) -> Unit,
    onShareTrackCard: (Track) -> Unit,
    onPlayWithVinylSides: (List<Track>) -> Unit,
    typingSuggestions: List<SearchQuerySuggestion>,
    onRemoveRecentMusicSearch: (String) -> Unit,
    listState: LazyListState,
    modifier: Modifier = Modifier,
    onStartRadio: ((Track) -> Unit)? = null,
    onNotRecommended: ((Track) -> Unit)? = null
) {
    val colors = LocalKissaColors.current
    val typo = LocalKissaTypography.current
    val trimmed = discoverQuery.trim()

    val savedYtmIds = remember(allTracks) {
        allTracks.filter { it.sourceType == SourceType.YTM }.mapTo(HashSet()) { it.id }
    }
    val savedHiResIds = remember(allTracks) {
        allTracks.filter { it.sourceType == SourceType.ARCHIVE_ORG || it.sourceType == SourceType.NAVIDROME }
            .mapTo(HashSet()) { it.id }
    }
    val archiveAlbums = remember(archiveOrgResults) {
        archiveOrgResults.groupBy { it.folderName.ifBlank { it.catalogNumber } }.entries.toList()
    }
    val libraryMatches = remember(allTracks, trimmed) {
        if (trimmed.isEmpty()) emptyList()
        else allTracks.filter {
            it.title.contains(trimmed, ignoreCase = true) ||
                it.artist.contains(trimmed, ignoreCase = true) ||
                it.album.contains(trimmed, ignoreCase = true)
        }
    }
    val filteredRadioStations = remember(radioStations, trimmed) {
        if (trimmed.isEmpty()) radioStations
        else radioStations.filter {
            it.title.contains(trimmed, ignoreCase = true) ||
                it.artist.contains(trimmed, ignoreCase = true) ||
                it.album.contains(trimmed, ignoreCase = true) ||
                it.linerNote.contains(trimmed, ignoreCase = true)
        }
    }

    LazyColumn(
        state = listState,
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 4.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
            if (searchSourceTab == SearchCatalogSource.RADIO) {
                item(key = "search_radio_tab_header") {
                    Text(
                        text = "DIRECT HTTPS FLAC RADIO · LIVE CHANNELS (${filteredRadioStations.size})",
                        style = typo.uiMicro,
                        color = colors.primary
                    )
                }
                if (filteredRadioStations.isNotEmpty()) {
                    items(
                        items = filteredRadioStations,
                        key = { "s_rad_tab_${it.id}" }
                    ) { station ->
                        SearchRadioResultRow(
                            track = station,
                            isActive = station.id == activeTrackId,
                            resolveCoverResId = resolveCoverResId,
                            onSpin = { onPlayRadioStation(station) }
                        )
                    }
                }
                item(key = "search_rb_tab_header") {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = "RADIO BROWSER · WORLDWIDE DIRECTORY (${radioBrowserResults.size})",
                        style = typo.uiMicro,
                        color = colors.primary
                    )
                }
                when {
                    isSearchingRadio -> item(key = "search_rb_loading") {
                        SearchLoadingCard(message = "Searching Radio Browser stations...")
                    }
                    !radioSearchError.isNullOrBlank() -> item(key = "search_rb_error") {
                        SearchPromptCard(
                            message = radioSearchError,
                            actionLabel = "RETRY",
                            onAction = onSubmitSearch
                        )
                    }
                    radioBrowserResults.isEmpty() -> item(key = "search_rb_empty") {
                        SearchPromptCard(
                            message = "Search live stations worldwide (e.g. jazz, classical, ambient) or load top-voted streams.",
                            actionLabel = "LOAD STATIONS",
                            onAction = onSubmitSearch
                        )
                    }
                    else -> items(
                        items = radioBrowserResults,
                        key = { "s_rb_tab_${it.id}" }
                    ) { station ->
                        SearchRadioResultRow(
                            track = station,
                            isActive = station.id == activeTrackId,
                            resolveCoverResId = resolveCoverResId,
                            onSpin = { onPlayRadioStation(station) }
                        )
                    }
                }
            } else if (searchSourceTab == SearchCatalogSource.NAVIDROME) {
                item(key = "search_nd_tab_header") {
                    Text(
                        text = "NAVIDROME / SUBSONIC PERSONAL SERVER (${navidromeResults.size})",
                        style = typo.uiMicro,
                        color = colors.primary
                    )
                }
                when {
                    !navidromeConfigured -> item(key = "search_nd_unconfigured") {
                        SearchPromptCard(
                            message = "Connect your personal Navidrome / Subsonic music server in Settings -> Catalogs & Servers.",
                            actionLabel = "CONFIGURE",
                            onAction = onOpenSourcesSettings
                        )
                    }
                    isSearchingNavidrome -> item(key = "search_nd_loading") {
                        SearchLoadingCard(message = "Querying Navidrome server...")
                    }
                    !navidromeError.isNullOrBlank() -> item(key = "search_nd_error") {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            SearchPromptCard(
                                message = navidromeError,
                                actionLabel = "RETRY",
                                onAction = onSubmitSearch
                            )
                            SearchPromptCard(
                                message = "Check server URL, username, or password in Catalogs & Servers.",
                                actionLabel = "SETTINGS",
                                onAction = onOpenSourcesSettings
                            )
                        }
                    }
                    navidromeResults.isEmpty() -> item(key = "search_nd_empty") {
                        SearchPromptCard(
                            message = if (trimmed.isEmpty()) "Tap REFRESH to list newest albums from your server."
                            else "No Navidrome tracks matched \"$trimmed\".",
                            actionLabel = if (trimmed.isEmpty()) "REFRESH" else "SEARCH",
                            onAction = onSubmitSearch
                        )
                    }
                    else -> items(
                        items = navidromeResults,
                        key = { "s_nd_tab_${it.id}" }
                    ) { track ->
                        val isSaved = savedHiResIds.contains(track.id)
                        val cacheKey = track.offlineCacheKey
                        val isCached = cacheKey != null && cacheKey in cachedVideoIds
                        val isDownloading = cacheKey != null && cacheKey in downloadingVideoIds
                        SearchCatalogResultRow(
                            track = track,
                            metaLabel = buildString {
                                if (track.durationMs > 0L) {
                                    append(formatTimecode(track.durationMs))
                                    append(" · ")
                                }
                                append(track.codecLabel.ifBlank { "NAVIDROME" })
                                if (isCached) append(" · OFFLINE")
                            },
                            isSaved = isSaved,
                            isActive = track.id == activeTrackId,
                            showOfflineAction = cacheKey != null,
                            isCachedOffline = isCached,
                            isDownloadingOffline = isDownloading,
                            resolveCoverResId = resolveCoverResId,
                            onSaveToggle = {
                                if (isSaved) onRemoveSavedHiResTrack(track.id) else onSaveHiResTrack(track)
                            },
                            onOfflineToggle = { onToggleOfflineYtm(track) },
                            onAddToPlaylist = { onAddToPlaylist(track) },
                            isFavorite = track.id in favoriteIds,
                            onToggleFavorite = { onToggleFavorite(track.id) },
                            onPlayNext = { onPlayNext(track) },
                            onAddToQueue = { onAddToQueue(track) },
                            onShareCard = { onShareTrackCard(track) },
                            onSpin = { onPlayHiResTrack(track, navidromeResults) }
                        )
                    }
                }
            } else {
                if (trimmed.isEmpty()) {
                    item(key = "discover_filter_empty_hint") {
                        Text(
                            text = "TYPE TO SEARCH ${searchSourceTab.label.uppercase()}",
                            style = typo.uiMicro.copy(fontWeight = FontWeight.Bold),
                            color = colors.onSurfaceVariant,
                            modifier = Modifier.padding(top = 4.dp)
                        )
                    }
                    items(
                        items = typingSuggestions,
                        key = { "music_res_sug_${it.query}_${it.isRecent}" }
                    ) { suggestion ->
                        SearchTypingSuggestionRow(
                            suggestion = suggestion,
                            onRunQuery = onSelectQuickQuery,
                            onPrefillQuery = onQueryChange,
                            onRemoveRecent = if (suggestion.isRecent) onRemoveRecentMusicSearch else null
                        )
                    }
                } else {
                    // Instant local Library matches first, then YTM, Hi-Res Archive (FLAC), Navidrome, and Radio
                    if (searchSourceTab == SearchCatalogSource.ALL && libraryMatches.isNotEmpty()) {
                        item(key = "search_local_header") {
                            Text(
                                text = "IN YOUR LIBRARY (${libraryMatches.size})",
                                style = typo.uiMicro,
                                color = colors.primary
                            )
                        }
                        items(
                            items = libraryMatches.take(8),
                            key = { "lib_${it.id}" }
                        ) { track ->
                            SearchLibraryRow(
                                track = track,
                                isActive = track.id == activeTrackId,
                                isFavorite = track.id in favoriteIds,
                                resolveCoverResId = resolveCoverResId,
                                onToggleFavorite = { onToggleFavorite(track.id) },
                                onAddToPlaylist = { onAddToPlaylist(track) },
                                onPlayNext = { onPlayNext(track) },
                                onAddToQueue = { onAddToQueue(track) },
                                onShareCard = { onShareTrackCard(track) },
                                onStartRadio = onStartRadio?.let { fn -> { fn(track) } },
                                onNotRecommended = onNotRecommended?.let { fn -> { fn(track) } },
                                onClick = { onPlayLibraryTrack(track, libraryMatches) }
                            )
                        }
                    }

                    if (searchSourceTab == SearchCatalogSource.ALL || searchSourceTab == SearchCatalogSource.YTM) {
                        item(key = "search_ytm_header") {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 2.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = if (searchSourceTab == SearchCatalogSource.ALL) {
                                        "YOUTUBE MUSIC CATALOG · TOP MATCHES"
                                    } else {
                                        "YOUTUBE MUSIC CATALOG"
                                    },
                                    style = typo.uiMicro,
                                    color = colors.primary
                                )
                                if (searchSourceTab == SearchCatalogSource.ALL) {
                                    Text(
                                        text = "HI-RES FLAC →",
                                        style = typo.uiMicro.copy(fontWeight = FontWeight.Bold),
                                        color = colors.primary,
                                        modifier = Modifier
                                            .kissaTactilePress(pressedScale = 0.95f)
                                            .clip(RoundedCornerShape(6.dp))
                                            .background(colors.primary.copy(alpha = 0.12f))
                                            .clickable { onSelectSourceTab(SearchCatalogSource.ARCHIVE_ORG) }
                                            .padding(horizontal = 8.dp, vertical = 4.dp)
                                    )
                                }
                            }
                        }
                        when {
                            isSearchingYtm -> item(key = "search_ytm_loading") {
                                SearchLoadingCard(message = "Searching YouTube Music...")
                            }
                            ytmResults.isEmpty() -> item(key = "search_ytm_empty") {
                                SearchPromptCard(
                                    message = "Tap FIND to query InnerTube for \"$trimmed\".",
                                    actionLabel = "SEARCH",
                                    onAction = onSubmitSearch
                                )
                            }
                            else -> items(
                                items = ytmResults,
                                key = { "s_ytm_${it.id}" }
                            ) { track ->
                                val isSaved = savedYtmIds.contains(track.id)
                                val vid = track.ytmVideoId
                                val isCached = vid != null && vid in cachedVideoIds
                                val isDownloading = vid != null && vid in downloadingVideoIds
                                SearchCatalogResultRow(
                                    track = track,
                                    metaLabel = buildString {
                                        append(formatTimecode(track.durationMs))
                                        append(" · YT MUSIC")
                                        if (isCached) append(" · OFFLINE")
                                    },
                                    isSaved = isSaved,
                                    isActive = track.id == activeTrackId,
                                    showOfflineAction = true,
                                    isCachedOffline = isCached,
                                    isDownloadingOffline = isDownloading,
                                    resolveCoverResId = resolveCoverResId,
                                    onSaveToggle = {
                                        if (isSaved) onRemoveSavedYtmTrack(track.id) else onSaveYtmTrack(track)
                                    },
                                    onOfflineToggle = { onToggleOfflineYtm(track) },
                                    onAddToPlaylist = { onAddToPlaylist(track) },
                                    isFavorite = track.id in favoriteIds,
                                    onToggleFavorite = { onToggleFavorite(track.id) },
                                    onPlayNext = { onPlayNext(track) },
                                    onAddToQueue = { onAddToQueue(track) },
                                    onShareCard = { onShareTrackCard(track) },
                                    onStartRadio = onStartRadio?.let { fn -> { fn(track) } },
                                    onNotRecommended = onNotRecommended?.let { fn -> { fn(track) } },
                                    onSpin = { onPlayYtmTrack(track) }
                                )
                            }
                        }
                    }

                    if (searchSourceTab == SearchCatalogSource.ALL || searchSourceTab == SearchCatalogSource.ARCHIVE_ORG) {
                        item(key = "search_hires_header") {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 2.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "OPEN HI-RES ARCHIVE · ALBUMS & 24-BIT / 16-BIT FLAC",
                                    style = typo.uiMicro,
                                    color = colors.primary
                                )
                                if (searchSourceTab == SearchCatalogSource.ALL) {
                                    Text(
                                        text = "MORE HI-RES →",
                                        style = typo.uiMicro.copy(fontWeight = FontWeight.Bold),
                                        color = colors.primary,
                                        modifier = Modifier
                                            .kissaTactilePress(pressedScale = 0.95f)
                                            .clip(RoundedCornerShape(6.dp))
                                            .background(colors.primary.copy(alpha = 0.12f))
                                            .clickable { onSelectSourceTab(SearchCatalogSource.ARCHIVE_ORG) }
                                            .padding(horizontal = 8.dp, vertical = 4.dp)
                                    )
                                }
                            }
                        }
                        when {
                            isSearchingArchiveOrg -> item(key = "search_hires_loading") {
                                SearchLoadingCard(message = "Searching Archive.org albums & full tracklists...")
                            }
                            archiveAlbums.isEmpty() -> item(key = "search_hires_empty") {
                                SearchPromptCard(
                                    message = "Tap FIND to query Internet Archive full albums & FLAC for \"$trimmed\".",
                                    actionLabel = "SEARCH",
                                    onAction = onSubmitSearch
                                )
                            }
                            else -> itemsIndexed(
                                items = archiveAlbums,
                                key = { _, entry -> "ia_alb_${entry.key}" }
                            ) { idx, (albumKey, albumTracks) ->
                                val lead = albumTracks.first()
                                val albumTitle = lead.album.ifBlank { albumKey }
                                SearchArchiveAlbumCard(
                                    albumTitle = albumTitle,
                                    albumArtist = lead.artist,
                                    tracks = albumTracks,
                                    activeTrackId = activeTrackId,
                                    savedTrackIds = savedHiResIds,
                                    cachedKeys = cachedVideoIds,
                                    downloadingKeys = downloadingVideoIds,
                                    resolveCoverResId = resolveCoverResId,
                                    onPlayAlbum = { onPlayHiResTrack(lead, albumTracks) },
                                    onPlayTrack = { track -> onPlayHiResTrack(track, albumTracks) },
                                    onDownloadAlbum = { onDownloadAlbum("ia_$albumKey", albumTracks, albumTitle) },
                                    onSaveTrack = onSaveHiResTrack,
                                    onRemoveSavedTrack = onRemoveSavedHiResTrack,
                                    onToggleOfflineTrack = onToggleOfflineYtm,
                                    onAddToPlaylist = onAddToPlaylist,
                                    favoriteIds = favoriteIds,
                                    onToggleFavorite = onToggleFavorite,
                                    onPlayWithVinylSides = { onPlayWithVinylSides(albumTracks) },
                                    onPlayNext = onPlayNext,
                                    onAddToQueue = onAddToQueue,
                                    onShareTrackCard = onShareTrackCard,
                                    initiallyExpanded = idx == 0
                                )
                            }
                        }
                    }

                    if (searchSourceTab == SearchCatalogSource.ALL && navidromeConfigured &&
                        (navidromeResults.isNotEmpty() || !navidromeError.isNullOrBlank())
                    ) {
                        item(key = "search_nd_inline_header") {
                            Text(
                                text = "NAVIDROME SERVER (${navidromeResults.size})",
                                style = typo.uiMicro,
                                color = colors.primary
                            )
                        }
                        if (!navidromeError.isNullOrBlank()) {
                            item(key = "search_nd_inline_err") {
                                SearchPromptCard(
                                    message = navidromeError,
                                    actionLabel = "SETTINGS",
                                    onAction = onOpenSourcesSettings
                                )
                            }
                        } else {
                            items(
                                items = navidromeResults.take(8),
                                key = { "s_nd_in_${it.id}" }
                            ) { track ->
                                val isSaved = savedHiResIds.contains(track.id)
                                val cacheKey = track.offlineCacheKey
                                val isCached = cacheKey != null && cacheKey in cachedVideoIds
                                val isDownloading = cacheKey != null && cacheKey in downloadingVideoIds
                                SearchCatalogResultRow(
                                    track = track,
                                    metaLabel = "${track.codecLabel} · NAVIDROME${if (isCached) " · OFFLINE" else ""}",
                                    isSaved = isSaved,
                                    isActive = track.id == activeTrackId,
                                    showOfflineAction = cacheKey != null,
                                    isCachedOffline = isCached,
                                    isDownloadingOffline = isDownloading,
                                    resolveCoverResId = resolveCoverResId,
                                    onSaveToggle = {
                                        if (isSaved) onRemoveSavedHiResTrack(track.id) else onSaveHiResTrack(track)
                                    },
                                    onOfflineToggle = { onToggleOfflineYtm(track) },
                                    onAddToPlaylist = { onAddToPlaylist(track) },
                                    isFavorite = track.id in favoriteIds,
                                    onToggleFavorite = { onToggleFavorite(track.id) },
                                    onPlayNext = { onPlayNext(track) },
                                    onAddToQueue = { onAddToQueue(track) },
                                    onShareCard = { onShareTrackCard(track) },
                                    onSpin = { onPlayHiResTrack(track, navidromeResults) }
                                )
                            }
                        }
                    }

                    if (searchSourceTab == SearchCatalogSource.ALL && (filteredRadioStations.isNotEmpty() || radioBrowserResults.isNotEmpty())) {
                        item(key = "search_radio_inline_header") {
                            Text(
                                text = "RADIO BROWSER & FLAC RADIO (${filteredRadioStations.size + radioBrowserResults.size})",
                                style = typo.uiMicro,
                                color = colors.outline
                            )
                        }
                        items(
                            items = (filteredRadioStations + radioBrowserResults).take(6),
                            key = { "s_rad_in_${it.id}" }
                        ) { station ->
                            SearchRadioResultRow(
                                track = station,
                                isActive = station.id == activeTrackId,
                                resolveCoverResId = resolveCoverResId,
                                onSpin = { onPlayRadioStation(station) }
                            )
                        }
                    }
                }
            }
            item(key = "music_results_ime_pad") {
                Spacer(Modifier.windowInsetsBottomHeight(WindowInsets.ime))
            }
        }
    }
