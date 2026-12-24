package com.shabeki.player.ui.screens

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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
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
import com.shabeki.player.data.model.BookItem
import com.shabeki.player.data.model.BookLanguageFilter
import com.shabeki.player.data.model.BookProgress
import com.shabeki.player.data.model.DostoyCatalogFilter
import com.shabeki.player.data.model.HotCatalogState
import com.shabeki.player.data.model.SearchQuerySuggestion
import com.shabeki.player.data.model.SearchScope
import com.shabeki.player.data.model.TastePreferences
import com.shabeki.player.data.model.Track
import com.shabeki.player.data.source.SearchHistoryEngine
import com.shabeki.player.ui.components.HotSearchBooksGroup
import com.shabeki.player.ui.components.SearchMotionShell
import com.shabeki.player.ui.components.SearchTypingSuggestionRow
import com.shabeki.player.ui.components.ShabekiIcons
import com.shabeki.player.ui.components.glidingRow
import com.shabeki.player.ui.components.shabekiTactilePress
import com.shabeki.player.ui.components.rememberSearchScrollDismissConnection
import com.shabeki.player.ui.theme.LocalShabekiColors
import com.shabeki.player.ui.theme.LocalShabekiTypography
import com.shabeki.player.ui.components.ShabekiBusy

internal val BOOK_DEFAULT_SUGGESTIONS = listOf(
    SearchQuerySuggestion("Fyodor Dostoevsky", "Russian prose"),
    SearchQuerySuggestion("Rabindranath Tagore Gitanjali", "বাংলা / Verse"),
    SearchQuerySuggestion("Sherlock Holmes complete audiobook", "Detective"),
    SearchQuerySuggestion("Marcus Aurelius Meditations", "Philosophy"),
    SearchQuerySuggestion("Jane Austen Pride and Prejudice", "Classics"),
    SearchQuerySuggestion("Byomkesh Bakshi Bengali", "বাংলা রহস্য")
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DostoyCatalogScreen(
    query: String,
    filter: DostoyCatalogFilter,
    modernBooks: List<BookItem>,
    results: List<BookItem>,
    modernResults: List<BookItem>,
    isSearching: Boolean,
    savedBookIds: Set<String>,
    bookProgressMap: Map<String, BookProgress>,
    offlineBookIds: Set<String>,
    downloadingBookIds: Set<String>,
    onQueryChange: (String) -> Unit,
    onSelectFilter: (DostoyCatalogFilter) -> Unit,
    onSubmitSearch: () -> Unit,
    onSelectTopic: (String, DostoyCatalogFilter) -> Unit,
    onOpenBookDetail: (BookItem) -> Unit,
    onToggleSaveBook: (BookItem) -> Unit,
    onToggleOfflineBook: (BookItem) -> Unit,
    modifier: Modifier = Modifier,
    language: BookLanguageFilter = BookLanguageFilter.ALL,
    hasMore: Boolean = false,
    isLoadingMore: Boolean = false,
    sourceErrors: List<String> = emptyList(),
    measuredWpm: Int = 220,
    onSelectLanguage: (BookLanguageFilter) -> Unit = {},
    onLoadMore: () -> Unit = {},
    onOpenSourcesSettings: () -> Unit = {},
    hotCatalog: HotCatalogState = HotCatalogState(),
    activeSearchScope: SearchScope = SearchScope.BOOKS,
    activeTrackId: String? = null,
    resolvingHotTrackId: String? = null,
    tastePreferences: TastePreferences = TastePreferences(),
    savedBooks: List<BookItem> = emptyList(),
    recentBookSearches: List<String> = emptyList(),
    onRemoveRecentBookSearch: (String) -> Unit = {},
    onClearRecentBookSearches: () -> Unit = {},
    resolveCoverResId: (String?) -> Int = { 0 },
    onSelectSearchScope: (SearchScope) -> Unit = {},
    onPlayHotTrack: (Track, List<Track>) -> Unit = { _, _ -> },
    onOpenHotSeeAll: (String) -> Unit = {}
) {
    val colors = LocalShabekiColors.current
    val typo = LocalShabekiTypography.current
    val focusManager = LocalFocusManager.current
    val searchFocusRequester = remember { FocusRequester() }
    val pillInteractionSource = remember { MutableInteractionSource() }
    var isSearchFocused by remember { mutableStateOf(false) }
    val hotListState = rememberLazyListState()
    val suggestionsListState = rememberLazyListState()
    val resultsListState = rememberLazyListState()
    val suggestionsScrollDismiss = rememberSearchScrollDismissConnection(hideKeyboardOnly = true)
    val resultsScrollDismiss = rememberSearchScrollDismissConnection(hideKeyboardOnly = false)

    val trimmed = query.trim()
    val hasNonDefaultFilters = filter != DostoyCatalogFilter.ALL || language != BookLanguageFilter.ALL
    val showResults = trimmed.length >= 2 || hasNonDefaultFilters
    val isFocusedVisual = isSearchFocused || showResults || trimmed.isNotEmpty()

    BackHandler(enabled = isSearchFocused && trimmed.isEmpty()) {
        focusManager.clearFocus()
    }
    BackHandler(enabled = !isSearchFocused && hasNonDefaultFilters && trimmed.isEmpty()) {
        if (filter != DostoyCatalogFilter.ALL) onSelectFilter(DostoyCatalogFilter.ALL)
        if (language != BookLanguageFilter.ALL) onSelectLanguage(BookLanguageFilter.ALL)
    }

    val bookLocalHints = rememberBooksLocalHints(savedBooks = savedBooks, modernBooks = modernBooks)
    val typingSuggestions = remember(trimmed, recentBookSearches, tastePreferences, bookLocalHints) {
        SearchHistoryEngine.buildBookSuggestions(
            query = trimmed,
            recentQueries = recentBookSearches,
            tastePreferences = tastePreferences,
            localHints = bookLocalHints,
            defaults = BOOK_DEFAULT_SUGGESTIONS
        )
    }

    val searchPillBg by animateColorAsState(
        targetValue = if (isSearchFocused) colors.surfaceContainerLow else colors.surfaceContainerLowest,
        animationSpec = tween(160),
        label = "booksSearchPillBg"
    )
    val searchPillBorder by animateColorAsState(
        targetValue = if (isSearchFocused) {
            colors.primary.copy(alpha = 0.85f)
        } else {
            colors.outlineVariant.copy(alpha = 0.7f)
        },
        animationSpec = tween(160),
        label = "booksSearchPillBorder"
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
                Text(
                    text = "Free e-books, audiobooks and Open Library",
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
                // Entire pill captures focus immediately on tap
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
                            imageVector = ShabekiIcons.ArrowBack,
                            contentDescription = "Exit search",
                            tint = colors.primary,
                            modifier = Modifier
                                .size(20.dp)
                                .clickable {
                                    if (query.isNotEmpty()) onQueryChange("")
                                    if (filter != DostoyCatalogFilter.ALL) onSelectFilter(DostoyCatalogFilter.ALL)
                                    if (language != BookLanguageFilter.ALL) onSelectLanguage(BookLanguageFilter.ALL)
                                    focusManager.clearFocus()
                                }
                        )
                    } else {
                        Icon(
                            imageVector = ShabekiIcons.Search,
                            contentDescription = null,
                            tint = colors.primary,
                            modifier = Modifier.size(19.dp)
                        )
                    }
                    Spacer(Modifier.width(10.dp))
                    Box(modifier = Modifier.weight(1f)) {
                        if (query.isEmpty()) {
                            Text(
                                text = "Search books, authors, LibriVox or Open Library…",
                                style = typo.body,
                                color = colors.outline,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        BasicTextField(
                            value = query,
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
                                text = "Find",
                                style = typo.uiMicro,
                                color = colors.onPrimary
                            )
                        }
                    }
                    if (query.isNotEmpty()) {
                        Spacer(Modifier.width(8.dp))
                        Icon(
                            imageVector = ShabekiIcons.Close,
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
            BooksSearchFilterStrip(
                filter = filter,
                language = language,
                onSelectFilter = onSelectFilter,
                onSelectLanguage = onSelectLanguage,
                onOpenSourcesSettings = {
                    focusManager.clearFocus()
                    onOpenSourcesSettings()
                }
            )
        },
        hotBrowseContent = {
            BooksHotBrowsePane(
                hotCatalog = hotCatalog,
                activeTrackId = activeTrackId,
                resolvingHotTrackId = resolvingHotTrackId,
                resolveCoverResId = resolveCoverResId,
                listState = hotListState,
                onOpenBookDetail = onOpenBookDetail,
                onPlayHotTrack = onPlayHotTrack,
                onOpenHotSeeAll = onOpenHotSeeAll,
                onSelectTopic = { q, f ->
                    onSelectTopic(q, f)
                    focusManager.clearFocus()
                }
            )
        },
        typingSuggestionsContent = {
            BooksTypingSuggestionsPane(
                trimmedQuery = trimmed,
                filter = filter,
                suggestions = typingSuggestions,
                hasRecentHistory = recentBookSearches.isNotEmpty(),
                listState = suggestionsListState,
                modifier = Modifier.nestedScroll(suggestionsScrollDismiss),
                onSelectFilter = { tab ->
                    onSelectFilter(tab)
                    if (tab == DostoyCatalogFilter.MODERN) focusManager.clearFocus()
                },
                onSelectLanguage = onSelectLanguage,
                onOpenSourcesSettings = {
                    focusManager.clearFocus()
                    onOpenSourcesSettings()
                },
                onRunTopic = { q, f ->
                    onSelectTopic(q, f)
                    focusManager.clearFocus()
                },
                onPrefillQuery = onQueryChange,
                onRemoveRecent = onRemoveRecentBookSearch,
                onClearHistory = onClearRecentBookSearches
            )
        },
        resultsContent = {
            BooksSearchResultsPane(
                query = query,
                filter = filter,
                modernBooks = modernBooks,
                results = results,
                modernResults = modernResults,
                isSearching = isSearching,
                savedBookIds = savedBookIds,
                bookProgressMap = bookProgressMap,
                offlineBookIds = offlineBookIds,
                downloadingBookIds = downloadingBookIds,
                onQueryChange = onQueryChange,
                onSubmitSearch = onSubmitSearch,
                onSelectTopic = { q, f ->
                    onSelectTopic(q, f)
                    focusManager.clearFocus()
                },
                onOpenBookDetail = onOpenBookDetail,
                onToggleSaveBook = onToggleSaveBook,
                onToggleOfflineBook = onToggleOfflineBook,
                language = language,
                hasMore = hasMore,
                isLoadingMore = isLoadingMore,
                sourceErrors = sourceErrors,
                measuredWpm = measuredWpm,
                onLoadMore = onLoadMore,
                typingSuggestions = typingSuggestions,
                onRemoveRecentBookSearch = onRemoveRecentBookSearch,
                listState = resultsListState,
                modifier = Modifier.nestedScroll(resultsScrollDismiss)
            )
        }
    )
}

@Composable
internal fun rememberBooksLocalHints(
    savedBooks: List<BookItem>,
    modernBooks: List<BookItem>
): List<Pair<String, String>> =
    remember(savedBooks, modernBooks) {
        buildList {
            val seen = HashSet<String>()
            savedBooks.forEach { b ->
                val title = b.title.trim()
                if (title.length >= 2 && seen.add(title.lowercase())) {
                    add(title to "Saved")
                }
                val author = b.author.trim()
                if (author.length >= 2 && seen.add(author.lowercase())) {
                    add(author to "Saved author")
                }
            }
            modernBooks.forEach { b ->
                val title = b.title.trim()
                if (title.length >= 2 && seen.add(title.lowercase())) {
                    add(title to "Modern")
                }
            }
        }
    }

@Composable
internal fun BooksSearchFilterStrip(
    filter: DostoyCatalogFilter,
    language: BookLanguageFilter,
    onSelectFilter: (DostoyCatalogFilter) -> Unit,
    onSelectLanguage: (BookLanguageFilter) -> Unit,
    onOpenSourcesSettings: () -> Unit
) {
    val colors = LocalShabekiColors.current
    val typo = LocalShabekiTypography.current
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
            DostoyCatalogFilter.entries.forEach { tab ->
                val selected = tab == filter
                val tabFg by animateColorAsState(
                    targetValue = if (selected) colors.primary else colors.onSurfaceVariant,
                    animationSpec = tween(160),
                    label = "dostoyFilterFg"
                )
                Column(
                    modifier = Modifier
                        .clickable { onSelectFilter(tab) }
                        .padding(top = 4.dp),
                    horizontalAlignment = Alignment.Start
                ) {
                    Text(
                        text = tab.label,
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

        Spacer(Modifier.height(8.dp))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 18.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            BookLanguageFilter.entries.forEach { lang ->
                val selected = lang == language
                val langBg by animateColorAsState(
                    targetValue = if (selected) colors.primary else colors.surfaceContainer,
                    animationSpec = tween(160),
                    label = "dostoyLangBg"
                )
                val langFg by animateColorAsState(
                    targetValue = if (selected) colors.onPrimary else colors.onSurfaceVariant,
                    animationSpec = tween(160),
                    label = "dostoyLangFg"
                )
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(langBg)
                        .clickable(
                            role = Role.RadioButton,
                            onClickLabel = "Filter language ${lang.label}"
                        ) { onSelectLanguage(lang) }
                        .padding(horizontal = 11.dp, vertical = 6.dp)
                ) {
                    Text(
                        text = lang.label,
                        style = typo.bodyMedium.copy(
                            fontSize = 12.sp,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
                        ),
                        color = langFg,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
            Box(
                modifier = Modifier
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
                    style = typo.uiMicro.copy(fontWeight = FontWeight.SemiBold),
                    color = colors.primary,
                    maxLines = 1,
                    softWrap = false
                )
            }
        }
    }
}

@Composable
internal fun BooksHotBrowsePane(
    hotCatalog: HotCatalogState,
    activeTrackId: String?,
    resolvingHotTrackId: String?,
    resolveCoverResId: (String?) -> Int,
    listState: LazyListState,
    onOpenBookDetail: (BookItem) -> Unit,
    onPlayHotTrack: (Track, List<Track>) -> Unit,
    onOpenHotSeeAll: (String) -> Unit,
    modifier: Modifier = Modifier,
    onSelectTopic: (String, DostoyCatalogFilter) -> Unit = { _, _ -> }
) {
    LazyColumn(
        state = listState,
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(top = 6.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        if (hotCatalog.booksEbooks.isLoading || hotCatalog.booksEbooks.items.isNotEmpty()) {
            item(key = "cat_hot_ebooks") {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    MusicShelfHeader(
                        title = hotCatalog.booksEbooks.title,
                        sourceLine = hotCatalog.booksEbooks.sourceLine,
                        canSeeAll = hotCatalog.booksEbooks.items.isNotEmpty(),
                        onSeeAll = { onOpenHotSeeAll(hotCatalog.booksEbooks.key) },
                        horizontalPadding = 18.dp
                    )
                    if (hotCatalog.booksEbooks.isLoading && hotCatalog.booksEbooks.items.isEmpty()) {
                        DostoyLoadingStrip("Loading classics…", horizontalPadding = 18.dp)
                    } else {
                        DeskLabeledCoverShelf(
                            books = hotCatalog.booksEbooks.items.take(10).map { it.item },
                            keyPrefix = "search_ebooks",
                            onOpenBook = onOpenBookDetail,
                            coverWidth = 104.dp,
                            horizontalPadding = 18.dp
                        )
                    }
                }
            }
        }
        if (hotCatalog.booksAudiobooks.isLoading || hotCatalog.booksAudiobooks.items.isNotEmpty()) {
            item(key = "cat_hot_audiobooks") {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    MusicShelfHeader(
                        title = hotCatalog.booksAudiobooks.title,
                        sourceLine = hotCatalog.booksAudiobooks.sourceLine,
                        canSeeAll = hotCatalog.booksAudiobooks.items.isNotEmpty(),
                        onSeeAll = { onOpenHotSeeAll(hotCatalog.booksAudiobooks.key) },
                        horizontalPadding = 18.dp
                    )
                    if (hotCatalog.booksAudiobooks.isLoading && hotCatalog.booksAudiobooks.items.isEmpty()) {
                        DostoyLoadingStrip("Loading audiobooks…", horizontalPadding = 18.dp)
                    } else {
                        DeskAudiobookPlatesShelf(
                            books = hotCatalog.booksAudiobooks.items.take(10).map { it.item },
                            keyPrefix = "search_ab",
                            onOpenBook = onOpenBookDetail,
                            horizontalPadding = 18.dp
                        )
                    }
                }
            }
        }
        item(key = "cat_browse_topics") {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                MusicShelfHeader(
                    title = "Browse by shelf",
                    sourceLine = "Curated reading topics",
                    horizontalPadding = 18.dp
                )
                DeskTopicBentoRow(
                    topics = DOSTOY_TOPICS,
                    onSelectTopic = onSelectTopic,
                    horizontalPadding = 18.dp
                )
            }
        }
        item(key = "cat_hot_own_books") {
            Box(modifier = Modifier.padding(horizontal = 18.dp)) {
                HotSearchBooksGroup(
                    shelf = hotCatalog.booksPersonal,
                    onOpenBook = onOpenBookDetail,
                    onSeeAll = { onOpenHotSeeAll(hotCatalog.booksPersonal.key) }
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun BooksTypingSuggestionsPane(
    trimmedQuery: String,
    filter: DostoyCatalogFilter,
    suggestions: List<SearchQuerySuggestion>,
    hasRecentHistory: Boolean,
    listState: LazyListState,
    onSelectFilter: (DostoyCatalogFilter) -> Unit,
    onSelectLanguage: (BookLanguageFilter) -> Unit,
    onOpenSourcesSettings: () -> Unit,
    onRunTopic: (String, DostoyCatalogFilter) -> Unit,
    onPrefillQuery: (String) -> Unit,
    onRemoveRecent: (String) -> Unit,
    onClearHistory: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalShabekiColors.current
    val typo = LocalShabekiTypography.current

    LazyColumn(
        state = listState,
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item(key = "books_typing_quick_filters") {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(
                    DostoyCatalogFilter.entries.filter { it != DostoyCatalogFilter.ALL },
                    key = { "b_flt_${it.name}" }
                ) { tab ->
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(colors.surfaceContainerHigh)
                            .border(1.dp, colors.outlineVariant.copy(alpha = 0.55f), RoundedCornerShape(10.dp))
                            .clickable { onSelectFilter(tab) }
                            .padding(horizontal = 11.dp, vertical = 6.dp)
                    ) {
                        Text(
                            text = tab.label,
                            style = typo.uiMicro.copy(fontWeight = FontWeight.SemiBold),
                            color = colors.primary,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
                items(
                    BookLanguageFilter.entries.filter { it != BookLanguageFilter.ALL },
                    key = { "b_lng_${it.name}" }
                ) { lang ->
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(colors.surfaceContainerHigh)
                            .border(1.dp, colors.outlineVariant.copy(alpha = 0.55f), RoundedCornerShape(10.dp))
                            .clickable { onSelectLanguage(lang) }
                            .padding(horizontal = 11.dp, vertical = 6.dp)
                    ) {
                        Text(
                            text = lang.label,
                            style = typo.uiMicro.copy(fontWeight = FontWeight.SemiBold),
                            color = colors.onSurfaceVariant,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
                item(key = "b_opds_chip") {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(colors.surfaceContainerHigh)
                            .border(1.dp, colors.outlineVariant.copy(alpha = 0.55f), RoundedCornerShape(10.dp))
                            .clickable { onOpenSourcesSettings() }
                            .padding(horizontal = 11.dp, vertical = 6.dp)
                    ) {
                        Text(
                            text = "OPDS",
                            style = typo.uiMicro.copy(fontWeight = FontWeight.SemiBold),
                            color = colors.primary,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }
        }

        if (trimmedQuery.isEmpty()) {
            item(key = "books_typing_pills") {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Subjects and authors",
                        style = typo.uiMicro.copy(fontWeight = FontWeight.Bold),
                        color = colors.onSurfaceVariant
                    )
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(DOSTOY_TOPICS, key = { "b_topic_${it.title}" }) { topic ->
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(colors.surfaceContainer)
                                    .clickable { onRunTopic(topic.query, topic.filter) }
                                    .padding(horizontal = 12.dp, vertical = 7.dp)
                            ) {
                                Text(
                                    text = topic.title,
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

        item(key = "books_typing_header") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 2.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = when {
                        trimmedQuery.isNotEmpty() -> "Suggestions for \"$trimmedQuery\""
                        hasRecentHistory -> "Recent searches"
                        else -> "Try searching"
                    },
                    style = typo.uiMicro.copy(fontWeight = FontWeight.Bold),
                    color = colors.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                if (trimmedQuery.isEmpty() && hasRecentHistory) {
                    Text(
                        text = "Clear",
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
            key = { "books_sug_${it.query}_${it.isRecent}" }
        ) { suggestion ->
            SearchTypingSuggestionRow(
                suggestion = suggestion,
                onRunQuery = { q -> onRunTopic(q, filter) },
                onPrefillQuery = onPrefillQuery,
                onRemoveRecent = if (suggestion.isRecent) onRemoveRecent else null,
                // While typing, the suggestions change with every letter; only the resting list glides.
                modifier = if (trimmedQuery.isEmpty()) glidingRow() else Modifier
            )
        }

        item(key = "books_typing_ime_pad") {
            Spacer(Modifier.windowInsetsBottomHeight(WindowInsets.ime))
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun BooksSearchResultsPane(
    query: String,
    filter: DostoyCatalogFilter,
    modernBooks: List<BookItem>,
    results: List<BookItem>,
    modernResults: List<BookItem>,
    isSearching: Boolean,
    savedBookIds: Set<String>,
    bookProgressMap: Map<String, BookProgress>,
    offlineBookIds: Set<String>,
    downloadingBookIds: Set<String>,
    onQueryChange: (String) -> Unit,
    onSubmitSearch: () -> Unit,
    onSelectTopic: (String, DostoyCatalogFilter) -> Unit,
    onOpenBookDetail: (BookItem) -> Unit,
    onToggleSaveBook: (BookItem) -> Unit,
    onToggleOfflineBook: (BookItem) -> Unit,
    language: BookLanguageFilter,
    hasMore: Boolean,
    isLoadingMore: Boolean,
    sourceErrors: List<String>,
    measuredWpm: Int,
    onLoadMore: () -> Unit,
    typingSuggestions: List<SearchQuerySuggestion>,
    onRemoveRecentBookSearch: (String) -> Unit,
    listState: LazyListState,
    modifier: Modifier = Modifier
) {
    val colors = LocalShabekiColors.current
    val typo = LocalShabekiTypography.current
    val trimmed = query.trim()

    LazyColumn(
        state = listState,
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
                        if (trimmed.isEmpty()) {
                            if (filter == DostoyCatalogFilter.MODERN && modernBooks.isNotEmpty()) {
                                item {
                                    Text(
                                        text = "Modern (${modernBooks.size})",
                                        style = typo.uiMicro,
                                        color = colors.primary
                                    )
                                }
                                items(modernBooks, key = { "cat_mod_cur_${it.id}" }) { book ->
                                    DostoyBookLedgerRow(
                                        book = book,
                                        progress = bookProgressMap[book.id],
                                        isSaved = book.id in savedBookIds,
                                        isOffline = book.id in offlineBookIds,
                                        isDownloading = book.id in downloadingBookIds,
                                        measuredWpm = measuredWpm,
                                        onOpenDetail = { onOpenBookDetail(book) },
                                        onToggleSave = { onToggleSaveBook(book) },
                                        onToggleOffline = { onToggleOfflineBook(book) }
                                    )
                                }
                            } else {
                                item(key = "books_filter_empty_hint") {
                                    Text(
                                        text = "Try searching (${filter.label}, ${language.label})",
                                        style = typo.uiMicro.copy(fontWeight = FontWeight.Bold),
                                        color = colors.onSurfaceVariant,
                                        modifier = Modifier.padding(top = 4.dp)
                                    )
                                }
                                items(
                                    items = typingSuggestions,
                                    key = { "books_res_sug_${it.query}_${it.isRecent}" }
                                ) { suggestion ->
                                    SearchTypingSuggestionRow(
                                        suggestion = suggestion,
                                        onRunQuery = { q -> onSelectTopic(q, filter) },
                                        onPrefillQuery = { q -> onQueryChange(q) },
                                        onRemoveRecent = if (suggestion.isRecent) onRemoveRecentBookSearch else null,
                                        modifier = glidingRow()
                                    )
                                }
                            }
            } else if (isSearching) {
                item {
                    DostoyLoadingStrip(
                        message = "Searching for \"$trimmed\"…",
                        horizontalPadding = 0.dp
                    )
                }
            } else {
                if (sourceErrors.isNotEmpty()) {
                    item(key = "cat_errors") {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(colors.surfaceContainerLow)
                                .border(1.dp, colors.error.copy(alpha = 0.45f), RoundedCornerShape(10.dp))
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text("Notice", style = typo.uiMicro, color = colors.error)
                            sourceErrors.forEach { msg ->
                                Text(
                                    text = msg,
                                    style = typo.body.copy(fontSize = 12.sp),
                                    color = colors.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
                if (results.isEmpty() && modernResults.isEmpty()) {
                    item {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(colors.surfaceContainerLow)
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "No books matched \"$trimmed\" (${language.label}).",
                                style = typo.body,
                                color = colors.onSurfaceVariant
                            )
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(colors.primary)
                                    .clickable(onClick = onSubmitSearch)
                                    .padding(horizontal = 12.dp, vertical = 7.dp)
                            ) {
                                Text("Try again", style = typo.uiMicro, color = colors.onPrimary)
                            }
                        }
                    }
                } else {
                    if (results.isNotEmpty()) {
                        item {
                            Text(
                                text = if (filter == DostoyCatalogFilter.AUDIOBOOK) {
                                    "Audiobooks (${results.size})"
                                } else {
                                    "Readable and playable (${results.size})"
                                },
                                style = typo.uiMicro,
                                color = colors.primary
                            )
                        }
                        items(results, key = { "cat_bk_${it.id}" }) { book ->
                            DostoyBookLedgerRow(
                                book = book,
                                progress = bookProgressMap[book.id],
                                isSaved = book.id in savedBookIds,
                                isOffline = book.id in offlineBookIds,
                                isDownloading = book.id in downloadingBookIds,
                                measuredWpm = measuredWpm,
                                onOpenDetail = { onOpenBookDetail(book) },
                                onToggleSave = { onToggleSaveBook(book) },
                                onToggleOffline = { onToggleOfflineBook(book) }
                            )
                        }
                    }
                    if (modernResults.isNotEmpty()) {
                        item {
                            Spacer(Modifier.height(if (results.isNotEmpty()) 6.dp else 0.dp))
                            Text(
                                text = "Modern (${modernResults.size})",
                                style = typo.uiMicro,
                                color = colors.outline
                            )
                        }
                        items(modernResults, key = { "cat_mod_${it.id}" }) { book ->
                            DostoyBookLedgerRow(
                                book = book,
                                progress = bookProgressMap[book.id],
                                isSaved = book.id in savedBookIds,
                                isOffline = book.id in offlineBookIds,
                                isDownloading = book.id in downloadingBookIds,
                                measuredWpm = measuredWpm,
                                onOpenDetail = { onOpenBookDetail(book) },
                                onToggleSave = { onToggleSaveBook(book) },
                                onToggleOffline = null
                            )
                        }
                    }
                    if (hasMore) {
                        item(key = "cat_load_more") {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 8.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(colors.surfaceContainerHigh)
                                    .clickable(
                                        enabled = !isLoadingMore,
                                        role = Role.Button,
                                        onClickLabel = "Load more books"
                                    ) { onLoadMore() }
                                    .padding(vertical = 12.dp),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (isLoadingMore) {
                                    ShabekiBusy(
                                        color = colors.primary,
                                        strokeWidth = 2.dp,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Text("Loading more…", style = typo.uiMicro, color = colors.primary)
                                } else {
                                    Text("Load more", style = typo.uiMicro, color = colors.primary)
                                }
                            }
                        }
                    }
                }
            }
            item(key = "books_results_ime_pad") {
                Spacer(Modifier.windowInsetsBottomHeight(WindowInsets.ime))
            }
        }
    }

