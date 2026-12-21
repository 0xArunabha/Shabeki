package com.shabeki.player.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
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
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.shabeki.player.data.model.BookItem
import com.shabeki.player.data.model.BookLanguageFilter
import com.shabeki.player.data.model.BookProgress
import com.shabeki.player.data.model.DostoyCatalogFilter
import com.shabeki.player.data.model.HotCatalogState
import com.shabeki.player.data.model.SearchCatalogSource
import com.shabeki.player.data.model.SearchScope
import com.shabeki.player.data.model.TastePreferences
import com.shabeki.player.data.model.Track
import com.shabeki.player.data.source.SearchHistoryEngine
import com.shabeki.player.ui.components.SearchMotionShell
import com.shabeki.player.ui.components.ShabekiIcons
import com.shabeki.player.ui.components.shabekiTactilePress
import com.shabeki.player.ui.components.rememberSearchScrollDismissConnection
import com.shabeki.player.ui.theme.LocalShabekiColors
import com.shabeki.player.ui.theme.LocalShabekiTypography
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.PaddingValues
import com.shabeki.player.ui.components.KeyFinish
import com.shabeki.player.ui.components.ShabekiKey
import com.shabeki.player.ui.components.currentPartColors
import com.shabeki.player.ui.components.requestSlip
import androidx.compose.foundation.text.selection.LocalTextSelectionColors
import androidx.compose.foundation.text.selection.TextSelectionColors
import androidx.compose.runtime.CompositionLocalProvider
import com.shabeki.player.ui.components.LocalScreenParked
import androidx.compose.runtime.LaunchedEffect

/**
 * Shared Search surface hosting one anchored [SearchScopeToggleBar] and Search Pill while
 * smoothly crossfading Music & Radio and Books & Audio filters, suggestions, and results below.
 */
@Composable
fun UnifiedSearchScreen(
    activeSearchScope: SearchScope,
    onSelectSearchScope: (SearchScope) -> Unit,
    onOpenSourcesSettings: () -> Unit,
    hotCatalog: HotCatalogState,
    activeTrackId: String?,
    resolvingHotTrackId: String?,
    tastePreferences: TastePreferences,
    resolveCoverResId: (String?) -> Int,
    onPlayHotTrack: (Track, List<Track>) -> Unit,
    onOpenHotSeeAll: (String) -> Unit,
    // Music & Radio
    discoverQuery: String,
    allTracks: List<Track>,
    ytmResults: List<Track>,
    isSearchingYtm: Boolean,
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
    favoriteIds: Set<String>,
    cachedVideoIds: Set<String>,
    downloadingVideoIds: Set<String>,
    recentMusicSearches: List<String>,
    onMusicQueryChange: (String) -> Unit,
    onSubmitMusicSearch: () -> Unit,
    onSelectQuickMusicQuery: (String) -> Unit,
    onSelectSourceTab: (SearchCatalogSource) -> Unit,
    onPlayLibraryTrack: (Track, List<Track>) -> Unit,
    onPlayYtmTrack: (Track) -> Unit,
    onSaveYtmTrack: (Track) -> Unit,
    onRemoveSavedYtmTrack: (String) -> Unit,
    onPlayHiResTrack: (Track, List<Track>) -> Unit,
    onSaveHiResTrack: (Track) -> Unit,
    onRemoveSavedHiResTrack: (String) -> Unit,
    onDownloadAlbum: (String, List<Track>, String) -> Unit,
    onPlayRadioStation: (Track) -> Unit,
    onToggleFavorite: (String) -> Unit,
    onAddToPlaylist: (Track) -> Unit,
    onToggleOfflineYtm: (Track) -> Unit,
    onPlayNext: (Track) -> Unit,
    onAddToQueue: (Track) -> Unit,
    onShareTrackCard: (Track) -> Unit,
    onPlayWithVinylSides: (List<Track>) -> Unit,
    onRemoveRecentMusicSearch: (String) -> Unit,
    onClearRecentMusicSearches: () -> Unit,
    // Books & Audiobooks
    bookSearchQuery: String,
    bookSearchFilter: DostoyCatalogFilter,
    bookSearchLanguage: BookLanguageFilter,
    modernBooks: List<BookItem>,
    bookSearchResults: List<BookItem>,
    modernSearchResults: List<BookItem>,
    isSearchingBooks: Boolean,
    bookSearchHasMore: Boolean,
    isLoadingMoreBooks: Boolean,
    bookSearchErrors: List<String>,
    savedBooks: List<BookItem>,
    savedBookIds: Set<String>,
    bookProgressMap: Map<String, BookProgress>,
    offlineBookIds: Set<String>,
    downloadingBookIds: Set<String>,
    measuredWpm: Int,
    recentBookSearches: List<String>,
    onBookQueryChange: (String) -> Unit,
    onSelectBookFilter: (DostoyCatalogFilter) -> Unit,
    onSelectBookLanguage: (BookLanguageFilter) -> Unit,
    onSubmitBookSearch: () -> Unit,
    onLoadMoreBooks: () -> Unit,
    onSelectBookTopic: (String, DostoyCatalogFilter) -> Unit,
    onOpenBookDetail: (BookItem) -> Unit,
    onToggleSaveBook: (BookItem) -> Unit,
    onToggleOfflineBook: (BookItem) -> Unit,
    onRemoveRecentBookSearch: (String) -> Unit,
    onClearRecentBookSearches: () -> Unit,
    modifier: Modifier = Modifier,
    allowBackHandling: Boolean = true,
    isPlaying: Boolean = false,
    onStartRadio: ((Track) -> Unit)? = null,
    onNotRecommended: ((Track) -> Unit)? = null
) {
    val colors = LocalShabekiColors.current
    val typo = LocalShabekiTypography.current
    val focusManager = LocalFocusManager.current
    // Kept built while another screen is shown: let go of the keyboard.
    val screenParked = LocalScreenParked.current
    LaunchedEffect(screenParked) {
        if (screenParked) focusManager.clearFocus()
    }
    val searchFocusRequester = remember { FocusRequester() }
    val pillInteractionSource = remember { MutableInteractionSource() }
    var isSearchFocused by remember { mutableStateOf(false) }

    val musicHotListState = rememberLazyListState()
    val booksHotListState = rememberLazyListState()
    val musicSuggestionsListState = rememberLazyListState()
    val booksSuggestionsListState = rememberLazyListState()
    val musicResultsListState = rememberLazyListState()
    val booksResultsListState = rememberLazyListState()

    val suggestionsScrollDismiss = rememberSearchScrollDismissConnection(hideKeyboardOnly = true)
    val resultsScrollDismiss = rememberSearchScrollDismissConnection(hideKeyboardOnly = false)

    val isBooks = activeSearchScope == SearchScope.BOOKS
    val activeQuery = if (isBooks) bookSearchQuery else discoverQuery
    val activeTrimmed = activeQuery.trim()
    val hasMusicNonDefault = searchSourceTab != SearchCatalogSource.ALL
    val hasBooksNonDefault = bookSearchFilter != DostoyCatalogFilter.ALL || bookSearchLanguage != BookLanguageFilter.ALL
    val hasActiveScopeFilter = if (isBooks) hasBooksNonDefault else hasMusicNonDefault
    val showResults = activeTrimmed.length >= 2 || hasActiveScopeFilter
    val isFocusedVisual = isSearchFocused || showResults || activeTrimmed.isNotEmpty()

    BackHandler(enabled = allowBackHandling && isSearchFocused && activeTrimmed.isEmpty()) {
        focusManager.clearFocus()
    }
    BackHandler(enabled = allowBackHandling && !isSearchFocused && activeTrimmed.isEmpty() && hasActiveScopeFilter) {
        if (isBooks) {
            if (bookSearchFilter != DostoyCatalogFilter.ALL) onSelectBookFilter(DostoyCatalogFilter.ALL)
            if (bookSearchLanguage != BookLanguageFilter.ALL) onSelectBookLanguage(BookLanguageFilter.ALL)
        } else {
            onSelectSourceTab(SearchCatalogSource.ALL)
        }
    }

    val musicLocalHints = rememberMusicLocalHints(allTracks)
    val musicSuggestions = remember(
        discoverQuery,
        recentMusicSearches,
        tastePreferences,
        musicLocalHints
    ) {
        SearchHistoryEngine.buildMusicSuggestions(
            query = discoverQuery,
            recentQueries = recentMusicSearches,
            tastePreferences = tastePreferences,
            localHints = musicLocalHints,
            defaults = MUSIC_DEFAULT_SUGGESTIONS
        )
    }

    val booksLocalHints = rememberBooksLocalHints(savedBooks = savedBooks, modernBooks = modernBooks)
    val bookSuggestions = remember(
        bookSearchQuery,
        recentBookSearches,
        tastePreferences,
        booksLocalHints
    ) {
        SearchHistoryEngine.buildBookSuggestions(
            query = bookSearchQuery,
            recentQueries = recentBookSearches,
            tastePreferences = tastePreferences,
            localHints = booksLocalHints,
            defaults = BOOK_DEFAULT_SUGGESTIONS
        )
    }

    // The search box is a request slip; it lifts off the table while it is being written on.
    val slipLift by animateFloatAsState(
        targetValue = if (isSearchFocused) 1f else 0f,
        animationSpec = tween(180),
        label = "requestSlipLift"
    )
    val slipParts = currentPartColors()
    // Amber like the lamps, so the handles show on the ivory slip and on the dark room under it.
    val slipSelection = remember(colors.lamp) {
        TextSelectionColors(handleColor = colors.lamp, backgroundColor = colors.lamp.copy(alpha = 0.35f))
    }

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
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Search",
                        style = typo.crateDisplay,
                        color = colors.onSurface
                    )
                    AnimatedVisibility(
                        visible = isBooks,
                        enter = fadeIn(tween(150)),
                        exit = fadeOut(tween(120))
                    ) {
                        Box(
                            modifier = Modifier
                                .shabekiTactilePress(pressedScale = 0.94f)
                                .clip(RoundedCornerShape(8.dp))
                                .background(colors.surfaceContainerHigh)
                                .border(1.dp, colors.outlineVariant.copy(alpha = 0.5f), RoundedCornerShape(8.dp))
                                .clickable(role = Role.Button, onClickLabel = "Manage OPDS catalogs") {
                                    onOpenSourcesSettings()
                                }
                                .padding(horizontal = 10.dp, vertical = 6.dp)
                        ) {
                            Text(
                                text = "OPDS",
                                style = typo.uiLabel.copy(fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold),
                                color = colors.primary
                            )
                        }
                    }
                }
                AnimatedContent(
                    targetState = isBooks,
                    transitionSpec = { fadeIn(tween(160)) togetherWith fadeOut(tween(120)) },
                    label = "searchSubtitleScope"
                ) { booksActive ->
                    Text(
                        text = if (booksActive) {
                            "Free e-books, audiobooks and Open Library"
                        } else {
                            "YouTube Music, hi-res, radio and playlists"
                        },
                        style = typo.body,
                        color = colors.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        },
        topChromeContent = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 8.dp)
            ) {
                // Stationary pill synced with the top room switch (Shabeki Listening vs Dostoy Reading)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp)
                        .heightIn(min = 48.dp)
                        .requestSlip(slipParts, lift = { slipLift })
                        .clickable(
                            interactionSource = pillInteractionSource,
                            indication = null
                        ) { searchFocusRequester.requestFocus() }
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (isFocusedVisual) {
                        Icon(
                            imageVector = ShabekiIcons.ArrowBack,
                            contentDescription = "Exit search",
                            tint = slipParts.keyInk,
                            modifier = Modifier
                                .size(20.dp)
                                .clickable {
                                    if (isBooks) {
                                        if (bookSearchQuery.isNotEmpty()) onBookQueryChange("")
                                        if (bookSearchFilter != DostoyCatalogFilter.ALL) {
                                            onSelectBookFilter(DostoyCatalogFilter.ALL)
                                        }
                                        if (bookSearchLanguage != BookLanguageFilter.ALL) {
                                            onSelectBookLanguage(BookLanguageFilter.ALL)
                                        }
                                    } else {
                                        if (discoverQuery.isNotEmpty()) onMusicQueryChange("")
                                        if (hasMusicNonDefault) onSelectSourceTab(SearchCatalogSource.ALL)
                                    }
                                    focusManager.clearFocus()
                                }
                        )
                    } else {
                        Icon(
                            imageVector = ShabekiIcons.Search,
                            contentDescription = null,
                            tint = slipParts.keyInk,
                            modifier = Modifier.size(19.dp)
                        )
                    }
                    Spacer(Modifier.width(10.dp))
                    Box(modifier = Modifier.weight(1f)) {
                        if (activeQuery.isEmpty()) {
                            Text(
                                text = if (isBooks) {
                                    "Search books, authors, LibriVox or Open Library…"
                                } else {
                                    when (searchSourceTab) {
                                        SearchCatalogSource.RADIO -> "Search radio stations…"
                                        SearchCatalogSource.ARCHIVE_ORG -> "Search hi-res albums…"
                                        SearchCatalogSource.YTM -> "Search YouTube Music…"
                                        SearchCatalogSource.NAVIDROME -> if (navidromeConfigured) "Search Navidrome…" else "Add your Navidrome server in Settings."
                                        SearchCatalogSource.ALL -> "Search YouTube Music, hi-res or radio…"
                                    }
                                },
                                style = typo.body,
                                color = slipParts.keyInk.copy(alpha = 0.5f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        CompositionLocalProvider(LocalTextSelectionColors provides slipSelection) {
                        BasicTextField(
                            value = activeQuery,
                            onValueChange = { value ->
                                if (isBooks) onBookQueryChange(value) else onMusicQueryChange(value)
                            },
                            singleLine = true,
                            textStyle = typo.body.copy(color = slipParts.keyInk),
                            cursorBrush = SolidColor(slipParts.keyInk),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                            keyboardActions = KeyboardActions(onSearch = {
                                if (isBooks) onSubmitBookSearch() else onSubmitMusicSearch()
                                focusManager.clearFocus()
                            }),
                            modifier = Modifier
                                .fillMaxWidth()
                                .focusRequester(searchFocusRequester)
                                .onFocusChanged { isSearchFocused = it.isFocused }
                        )
                        }
                    }
                    if (activeTrimmed.length >= 2) {
                        Spacer(Modifier.width(6.dp))
                        ShabekiKey(
                            onClick = {
                                if (isBooks) onSubmitBookSearch() else onSubmitMusicSearch()
                                focusManager.clearFocus()
                            },
                            finish = KeyFinish.Cap,
                            depth = 2.dp,
                            cornerRadius = 3.dp,
                            minFaceHeight = 26.dp,
                            contentPadding = PaddingValues(horizontal = 10.dp),
                            onClickLabel = "Find"
                        ) {
                            Text(text = "Find", style = typo.uiMicro)
                        }
                    }
                    if (activeQuery.isNotEmpty()) {
                        Spacer(Modifier.width(8.dp))
                        Icon(
                            imageVector = ShabekiIcons.Close,
                            contentDescription = "Clear search",
                            tint = slipParts.keyInk.copy(alpha = 0.55f),
                            modifier = Modifier
                                .size(18.dp)
                                .clickable {
                                    if (isBooks) onBookQueryChange("") else onMusicQueryChange("")
                                }
                        )
                    }
                }
            }
        },
        resultFiltersContent = {
            AnimatedContent(
                targetState = activeSearchScope,
                transitionSpec = { fadeIn(tween(150)) togetherWith fadeOut(tween(110)) },
                label = "unifiedResultFiltersScope"
            ) { scope ->
                if (scope == SearchScope.BOOKS) {
                    BooksSearchFilterStrip(
                        filter = bookSearchFilter,
                        language = bookSearchLanguage,
                        onSelectFilter = onSelectBookFilter,
                        onSelectLanguage = onSelectBookLanguage,
                        onOpenSourcesSettings = {
                            focusManager.clearFocus()
                            onOpenSourcesSettings()
                        }
                    )
                } else {
                    MusicSearchFilterStrip(
                        searchSourceTab = searchSourceTab,
                        onSelectSourceTab = onSelectSourceTab
                    )
                }
            }
        },
        hotBrowseContent = {
            AnimatedContent(
                targetState = activeSearchScope,
                transitionSpec = {
                    val toBooks = targetState == SearchScope.BOOKS
                    (slideInHorizontally(tween(200)) { if (toBooks) it / 14 else -it / 14 } + fadeIn(tween(180))) togetherWith
                        (slideOutHorizontally(tween(160)) { if (toBooks) -it / 14 else it / 14 } + fadeOut(tween(130)))
                },
                label = "unifiedHotBrowseScope"
            ) { scope ->
                if (scope == SearchScope.BOOKS) {
                    BooksHotBrowsePane(
                        hotCatalog = hotCatalog,
                        activeTrackId = activeTrackId,
                        resolvingHotTrackId = resolvingHotTrackId,
                        resolveCoverResId = resolveCoverResId,
                        listState = booksHotListState,
                        onOpenBookDetail = onOpenBookDetail,
                        onPlayHotTrack = onPlayHotTrack,
                        onOpenHotSeeAll = onOpenHotSeeAll,
                        onSelectTopic = { q, f ->
                            onSelectBookTopic(q, f)
                            focusManager.clearFocus()
                        }
                    )
                } else {
                    MusicHotBrowsePane(
                        hotCatalog = hotCatalog,
                        activeTrackId = activeTrackId,
                        isPlaying = isPlaying,
                        resolvingHotTrackId = resolvingHotTrackId,
                        resolveCoverResId = resolveCoverResId,
                        listState = musicHotListState,
                        onPlayHotTrack = onPlayHotTrack,
                        onOpenHotBook = onOpenBookDetail,
                        onOpenHotSeeAll = onOpenHotSeeAll
                    )
                }
            }
        },
        typingSuggestionsContent = {
            AnimatedContent(
                targetState = activeSearchScope,
                transitionSpec = { fadeIn(tween(150)) togetherWith fadeOut(tween(100)) },
                label = "unifiedSuggestionsScope"
            ) { scope ->
                if (scope == SearchScope.BOOKS) {
                    BooksTypingSuggestionsPane(
                        trimmedQuery = bookSearchQuery.trim(),
                        filter = bookSearchFilter,
                        suggestions = bookSuggestions,
                        hasRecentHistory = recentBookSearches.isNotEmpty(),
                        listState = booksSuggestionsListState,
                        modifier = Modifier.nestedScroll(suggestionsScrollDismiss),
                        onSelectFilter = { tab ->
                            onSelectBookFilter(tab)
                            if (tab == DostoyCatalogFilter.MODERN) focusManager.clearFocus()
                        },
                        onSelectLanguage = onSelectBookLanguage,
                        onOpenSourcesSettings = {
                            focusManager.clearFocus()
                            onOpenSourcesSettings()
                        },
                        onRunTopic = { q, f ->
                            onSelectBookTopic(q, f)
                            focusManager.clearFocus()
                        },
                        onPrefillQuery = onBookQueryChange,
                        onRemoveRecent = onRemoveRecentBookSearch,
                        onClearHistory = onClearRecentBookSearches
                    )
                } else {
                    MusicTypingSuggestionsPane(
                        trimmedQuery = discoverQuery.trim(),
                        searchSourceTab = searchSourceTab,
                        suggestions = musicSuggestions,
                        hasRecentHistory = recentMusicSearches.isNotEmpty(),
                        listState = musicSuggestionsListState,
                        modifier = Modifier.nestedScroll(suggestionsScrollDismiss),
                        onSelectSourceTab = { src ->
                            onSelectSourceTab(src)
                            if (src == SearchCatalogSource.RADIO || src == SearchCatalogSource.NAVIDROME) {
                                focusManager.clearFocus()
                            }
                        },
                        onRunQuery = { q ->
                            onSelectQuickMusicQuery(q)
                            focusManager.clearFocus()
                        },
                        onPrefillQuery = onMusicQueryChange,
                        onRemoveRecent = onRemoveRecentMusicSearch,
                        onClearHistory = onClearRecentMusicSearches
                    )
                }
            }
        },
        resultsContent = {
            AnimatedContent(
                targetState = activeSearchScope,
                transitionSpec = {
                    val toBooks = targetState == SearchScope.BOOKS
                    (slideInHorizontally(tween(200)) { if (toBooks) it / 14 else -it / 14 } + fadeIn(tween(180))) togetherWith
                        (slideOutHorizontally(tween(160)) { if (toBooks) -it / 14 else it / 14 } + fadeOut(tween(130)))
                },
                label = "unifiedResultsScope"
            ) { scope ->
                if (scope == SearchScope.BOOKS) {
                    BooksSearchResultsPane(
                        query = bookSearchQuery,
                        filter = bookSearchFilter,
                        modernBooks = modernBooks,
                        results = bookSearchResults,
                        modernResults = modernSearchResults,
                        isSearching = isSearchingBooks,
                        savedBookIds = savedBookIds,
                        bookProgressMap = bookProgressMap,
                        offlineBookIds = offlineBookIds,
                        downloadingBookIds = downloadingBookIds,
                        onQueryChange = onBookQueryChange,
                        onSubmitSearch = onSubmitBookSearch,
                        onSelectTopic = { q, f ->
                            onSelectBookTopic(q, f)
                            focusManager.clearFocus()
                        },
                        onOpenBookDetail = onOpenBookDetail,
                        onToggleSaveBook = onToggleSaveBook,
                        onToggleOfflineBook = onToggleOfflineBook,
                        language = bookSearchLanguage,
                        hasMore = bookSearchHasMore,
                        isLoadingMore = isLoadingMoreBooks,
                        sourceErrors = bookSearchErrors,
                        measuredWpm = measuredWpm,
                        onLoadMore = onLoadMoreBooks,
                        typingSuggestions = bookSuggestions,
                        onRemoveRecentBookSearch = onRemoveRecentBookSearch,
                        listState = booksResultsListState,
                        modifier = Modifier.nestedScroll(resultsScrollDismiss)
                    )
                } else {
                    MusicSearchResultsPane(
                        discoverQuery = discoverQuery,
                        allTracks = allTracks,
                        ytmResults = ytmResults,
                        isSearchingYtm = isSearchingYtm,
                        activeTrackId = activeTrackId,
                        resolveCoverResId = resolveCoverResId,
                        onQueryChange = onMusicQueryChange,
                        onSubmitSearch = onSubmitMusicSearch,
                        onSelectQuickQuery = { q ->
                            onSelectQuickMusicQuery(q)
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
                        typingSuggestions = musicSuggestions,
                        onRemoveRecentMusicSearch = onRemoveRecentMusicSearch,
                        listState = musicResultsListState,
                        onStartRadio = onStartRadio,
                        onNotRecommended = onNotRecommended,
                        modifier = Modifier.nestedScroll(resultsScrollDismiss)
                    )
                }
            }
        }
    )
}
