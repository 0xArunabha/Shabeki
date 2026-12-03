package com.kissa.player.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kissa.player.data.model.BookItem
import com.kissa.player.data.model.BookLanguageFilter
import com.kissa.player.data.model.BookProgress
import com.kissa.player.data.model.DostoyCatalogFilter
import com.kissa.player.data.model.HotCatalogState
import com.kissa.player.data.model.SearchScope
import com.kissa.player.data.model.TasteGroup
import com.kissa.player.data.model.TastePreferences
import com.kissa.player.data.model.Track
import com.kissa.player.ui.components.HotSearchBooksGroup
import com.kissa.player.ui.components.HotSearchTracksGroup
import com.kissa.player.ui.components.SearchQuerySuggestion
import com.kissa.player.ui.components.SearchScopeToggleBar
import com.kissa.player.ui.components.SearchTypingSuggestionRow
import com.kissa.player.ui.components.kissaTactilePress
import com.kissa.player.ui.theme.LocalKissaColors
import com.kissa.player.ui.theme.LocalKissaTypography

private val BOOK_DEFAULT_SUGGESTIONS = listOf(
    SearchQuerySuggestion("Fyodor Dostoevsky", "RUSSIAN PROSE"),
    SearchQuerySuggestion("Rabindranath Tagore Gitanjali", "বাংলা / VERSE"),
    SearchQuerySuggestion("Sherlock Holmes complete audiobook", "DETECTIVE"),
    SearchQuerySuggestion("Marcus Aurelius Meditations", "STOICISM"),
    SearchQuerySuggestion("Jane Austen Pride and Prejudice", "CLASSICS"),
    SearchQuerySuggestion("Byomkesh Bakshi Bengali", "বাংলা রহস্য")
)

private enum class BooksSearchBodyMode {
    HOT_BROWSE,
    TYPING_SUGGESTIONS,
    RESULTS
}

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
    resolveCoverResId: (String?) -> Int = { 0 },
    onSelectSearchScope: (SearchScope) -> Unit = {},
    onPlayHotTrack: (Track, List<Track>) -> Unit = { _, _ -> },
    onOpenHotSeeAll: (String) -> Unit = {}
) {
    val colors = LocalKissaColors.current
    val typo = LocalKissaTypography.current
    val focusManager = LocalFocusManager.current
    var isSearchFocused by remember { mutableStateOf(false) }
    val trimmed = query.trim()
    val hasNonDefaultFilters = filter != DostoyCatalogFilter.ALL || language != BookLanguageFilter.ALL
    val headerExpanded = !isSearchFocused && trimmed.isEmpty() && !hasNonDefaultFilters
    val showCatalogFilters = isSearchFocused || trimmed.isNotEmpty() || hasNonDefaultFilters
    val bodyMode = when {
        trimmed.isNotEmpty() || hasNonDefaultFilters -> BooksSearchBodyMode.RESULTS
        isSearchFocused -> BooksSearchBodyMode.TYPING_SUGGESTIONS
        else -> BooksSearchBodyMode.HOT_BROWSE
    }

    BackHandler(enabled = isSearchFocused && trimmed.isEmpty()) {
        focusManager.clearFocus()
    }

    val typingSuggestions = remember(tastePreferences) {
        buildList {
            tastePreferences.interestsFor(TasteGroup.BOOKS).forEach { interest ->
                if (interest.bookQuerySeed.isNotBlank()) {
                    add(
                        SearchQuerySuggestion(
                            query = interest.bookQuerySeed,
                            tag = interest.label.uppercase()
                        )
                    )
                }
            }
            BOOK_DEFAULT_SUGGESTIONS.forEach { fallback ->
                if (none { it.query.equals(fallback.query, ignoreCase = true) }) {
                    add(fallback)
                }
            }
        }.take(8)
    }

    val topScopeSpacing by animateDpAsState(
        targetValue = if (headerExpanded) 0.dp else 8.dp,
        animationSpec = tween(220, easing = FastOutSlowInEasing),
        label = "booksTopScopeSpacing"
    )
    val searchPillBg by animateColorAsState(
        targetValue = if (isSearchFocused) colors.surfaceContainerLow else colors.surfaceContainerLowest,
        animationSpec = tween(180),
        label = "booksSearchPillBg"
    )
    val searchPillBorder by animateColorAsState(
        targetValue = if (isSearchFocused) {
            colors.primary.copy(alpha = 0.85f)
        } else {
            colors.outlineVariant.copy(alpha = 0.7f)
        },
        animationSpec = tween(180),
        label = "booksSearchPillBorder"
    )

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.surface)
    ) {
        AnimatedVisibility(
            visible = headerExpanded,
            enter = expandVertically(tween(220, easing = FastOutSlowInEasing)) + fadeIn(tween(180)),
            exit = shrinkVertically(tween(220, easing = FastOutSlowInEasing)) + fadeOut(tween(140))
        ) {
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
                            .kissaTactilePress(pressedScale = 0.94f)
                            .clip(RoundedCornerShape(8.dp))
                            .background(colors.surfaceContainerHigh)
                            .border(1.dp, colors.outlineVariant.copy(alpha = 0.5f), RoundedCornerShape(8.dp))
                            .clickable(role = Role.Button, onClickLabel = "Manage OPDS catalogs") {
                                onOpenSourcesSettings()
                            }
                            .padding(horizontal = 10.dp, vertical = 6.dp)
                    ) {
                        Text(
                            text = "OPDS Feeds",
                            style = typo.uiLabel.copy(fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold),
                            color = colors.primary
                        )
                    }
                }
                Text(
                    text = "Gutendex, LibriVox, Archive, OPDS & Open Library",
                    style = typo.body,
                    color = colors.onSurfaceVariant
                )
            }
        }

        if (topScopeSpacing > 0.dp) {
            Spacer(Modifier.height(topScopeSpacing))
        }

        SearchScopeToggleBar(
            activeScope = activeSearchScope,
            onSelectScope = onSelectSearchScope
        )
        Spacer(Modifier.height(10.dp))

        // Search input — glides smoothly upward when focused
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp)
                .heightIn(min = 48.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(searchPillBg)
                .border(1.dp, searchPillBorder, RoundedCornerShape(12.dp))
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (isSearchFocused || query.isNotEmpty()) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = "Exit search",
                    tint = colors.primary,
                    modifier = Modifier
                        .size(20.dp)
                        .clickable {
                            if (query.isNotEmpty()) onQueryChange("")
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
                if (query.isEmpty()) {
                    Text(
                        text = "Search titles, authors, LibriVox or Open Library...",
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
            if (query.isNotEmpty()) {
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

        AnimatedVisibility(
            visible = showCatalogFilters,
            enter = expandVertically(tween(210, easing = FastOutSlowInEasing)) + fadeIn(tween(180)),
            exit = shrinkVertically(tween(180, easing = FastOutSlowInEasing)) + fadeOut(tween(140))
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Spacer(Modifier.height(10.dp))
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
                            animationSpec = tween(180),
                            label = "dostoyFilterFg"
                        )
                        Column(
                            modifier = Modifier
                                .kissaTactilePress(pressedScale = 0.95f)
                                .clickable { onSelectFilter(tab) }
                                .padding(top = 4.dp),
                            horizontalAlignment = Alignment.Start
                        ) {
                            Text(
                                text = tab.label.uppercase(),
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

                // Language Filter Row + OPDS shortcut when header is collapsed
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
                            animationSpec = tween(180),
                            label = "dostoyLangBg"
                        )
                        val langFg by animateColorAsState(
                            targetValue = if (selected) colors.onPrimary else colors.onSurfaceVariant,
                            animationSpec = tween(180),
                            label = "dostoyLangFg"
                        )
                        Box(
                            modifier = Modifier
                                .kissaTactilePress(pressedScale = 0.94f)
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
                            .kissaTactilePress(pressedScale = 0.94f)
                            .clip(RoundedCornerShape(8.dp))
                            .background(colors.surfaceContainerHigh)
                            .border(1.dp, colors.outlineVariant.copy(alpha = 0.5f), RoundedCornerShape(8.dp))
                            .clickable(role = Role.Button, onClickLabel = "Manage OPDS catalogs") {
                                focusManager.clearFocus()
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

        Spacer(Modifier.height(8.dp))

        AnimatedContent(
            targetState = bodyMode,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            transitionSpec = {
                when {
                    initialState == BooksSearchBodyMode.HOT_BROWSE &&
                        targetState == BooksSearchBodyMode.TYPING_SUGGESTIONS -> {
                        (fadeIn(tween(230, delayMillis = 50, easing = FastOutSlowInEasing)) +
                            slideInVertically(tween(250, delayMillis = 40, easing = FastOutSlowInEasing)) { it / 5 }) togetherWith
                            fadeOut(tween(160))
                    }
                    initialState == BooksSearchBodyMode.TYPING_SUGGESTIONS &&
                        targetState == BooksSearchBodyMode.HOT_BROWSE -> {
                        fadeIn(tween(220, delayMillis = 40, easing = FastOutSlowInEasing)) togetherWith
                            (fadeOut(tween(160)) + slideOutVertically(tween(190)) { it / 5 })
                    }
                    else -> {
                        fadeIn(tween(190)) togetherWith fadeOut(tween(140))
                    }
                }
            },
            label = "booksSearchBodyMode"
        ) { mode ->
            when (mode) {
                BooksSearchBodyMode.HOT_BROWSE -> {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 6.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        item(key = "cat_hot_ebooks") {
                            HotSearchBooksGroup(
                                shelf = hotCatalog.booksEbooks,
                                onOpenBook = onOpenBookDetail,
                                onSeeAll = { onOpenHotSeeAll(hotCatalog.booksEbooks.key) }
                            )
                        }
                        item(key = "cat_hot_audiobooks") {
                            HotSearchBooksGroup(
                                shelf = hotCatalog.booksAudiobooks,
                                onOpenBook = onOpenBookDetail,
                                onSeeAll = { onOpenHotSeeAll(hotCatalog.booksAudiobooks.key) }
                            )
                        }
                        item(key = "cat_hot_songs") {
                            HotSearchTracksGroup(
                                shelf = hotCatalog.musicMainstream,
                                activeTrackId = activeTrackId,
                                resolvingHotTrackId = resolvingHotTrackId,
                                resolveCoverResId = resolveCoverResId,
                                onPlayTrack = onPlayHotTrack,
                                onSeeAll = { onOpenHotSeeAll(hotCatalog.musicMainstream.key) }
                            )
                        }
                        item(key = "cat_hot_radio") {
                            HotSearchTracksGroup(
                                shelf = hotCatalog.musicRadio,
                                activeTrackId = activeTrackId,
                                resolvingHotTrackId = resolvingHotTrackId,
                                resolveCoverResId = resolveCoverResId,
                                onPlayTrack = onPlayHotTrack,
                                onSeeAll = { onOpenHotSeeAll(hotCatalog.musicRadio.key) }
                            )
                        }
                    }
                }

                BooksSearchBodyMode.TYPING_SUGGESTIONS -> {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 6.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        item(key = "books_typing_pills") {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(
                                    text = "SUBJECTS & AUTHORS",
                                    style = typo.uiMicro.copy(fontWeight = FontWeight.Bold),
                                    color = colors.onSurfaceVariant
                                )
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    DOSTOY_TOPICS.forEach { topic ->
                                        Box(
                                            modifier = Modifier
                                                .kissaTactilePress(pressedScale = 0.94f)
                                                .clip(RoundedCornerShape(10.dp))
                                                .background(colors.surfaceContainer)
                                                .clickable {
                                                    onSelectTopic(topic.query, topic.filter)
                                                    focusManager.clearFocus()
                                                }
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

                        item(key = "books_typing_header") {
                            Text(
                                text = "TRY SEARCHING",
                                style = typo.uiMicro.copy(fontWeight = FontWeight.Bold),
                                color = colors.onSurfaceVariant,
                                modifier = Modifier.padding(top = 4.dp)
                            )
                        }

                        items(
                            items = typingSuggestions,
                            key = { "books_sug_${it.query}" }
                        ) { suggestion ->
                            SearchTypingSuggestionRow(
                                suggestion = suggestion,
                                onRunQuery = { q ->
                                    onSelectTopic(q, filter)
                                    focusManager.clearFocus()
                                },
                                onPrefillQuery = { q -> onQueryChange(q) }
                            )
                        }

                        item(key = "books_typing_modern_jump") {
                            SearchTypingSuggestionRow(
                                suggestion = SearchQuerySuggestion(
                                    query = "Browse Modern Essentials shelf",
                                    tag = "MODERN",
                                    isLiveAction = true
                                ),
                                onRunQuery = {
                                    onSelectFilter(DostoyCatalogFilter.MODERN)
                                    focusManager.clearFocus()
                                },
                                onPrefillQuery = {
                                    onSelectFilter(DostoyCatalogFilter.MODERN)
                                    focusManager.clearFocus()
                                }
                            )
                        }
                    }
                }

                BooksSearchBodyMode.RESULTS -> {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 6.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        if (trimmed.isEmpty()) {
                            if (filter == DostoyCatalogFilter.MODERN && modernBooks.isNotEmpty()) {
                                item {
                                    Text(
                                        text = "MODERN ESSENTIALS (${modernBooks.size})",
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
                                        text = "TRY SEARCHING (${filter.label.uppercase()} · ${language.label.uppercase()})",
                                        style = typo.uiMicro.copy(fontWeight = FontWeight.Bold),
                                        color = colors.onSurfaceVariant,
                                        modifier = Modifier.padding(top = 4.dp)
                                    )
                                }
                                items(
                                    items = typingSuggestions,
                                    key = { "books_res_sug_${it.query}" }
                                ) { suggestion ->
                                    SearchTypingSuggestionRow(
                                        suggestion = suggestion,
                                        onRunQuery = { q ->
                                            onSelectTopic(q, filter)
                                            focusManager.clearFocus()
                                        },
                                        onPrefillQuery = { q -> onQueryChange(q) }
                                    )
                                }
                            }
            } else if (isSearching) {
                item {
                    DostoyLoadingStrip("Querying Gutendex, LibriVox, Archive, OPDS & Open Library for \"$trimmed\"...")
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
                            Text("SOURCE NOTICE", style = typo.uiMicro, color = colors.error)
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
                                text = "No editions matched \"$trimmed\" (${language.label}).",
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
                                Text("RETRY SEARCH", style = typo.uiMicro, color = colors.onPrimary)
                            }
                        }
                    }
                } else {
                    if (results.isNotEmpty()) {
                        item {
                            Text(
                                text = if (filter == DostoyCatalogFilter.AUDIOBOOK) {
                                    "AUDIOBOOK EDITIONS (${results.size})"
                                } else {
                                    "READABLE & PLAYABLE (${results.size})"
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
                                text = "MODERN & LIBRARY CATALOG (${modernResults.size})",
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
                                    CircularProgressIndicator(
                                        color = colors.primary,
                                        strokeWidth = 2.dp,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Text("LOADING MORE...", style = typo.uiMicro, color = colors.primary)
                                } else {
                                    Text("LOAD MORE RESULTS", style = typo.uiMicro, color = colors.primary)
                                }
                            }
                        }
                    }
                }
            }
        }
                }
            }
        }
    }
}

