package com.shabeki.player.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.shabeki.player.data.model.BookItem
import com.shabeki.player.data.model.BookLanguageFilter
import com.shabeki.player.data.model.BookProgress
import com.shabeki.player.data.model.DostoyCatalogFilter
import com.shabeki.player.data.model.DostoyDestination
import com.shabeki.player.data.model.HotCatalogState
import com.shabeki.player.data.model.SearchScope
import com.shabeki.player.data.model.TastePreferences
import com.shabeki.player.data.model.Track
import com.shabeki.player.ui.components.shabekiShimmer
import com.shabeki.player.ui.components.shabekiTactilePress
import com.shabeki.player.ui.theme.LocalShabekiColors
import com.shabeki.player.ui.theme.LocalShabekiTypography
import com.shabeki.player.ui.theme.NewsreaderFamily
import com.shabeki.player.ui.theme.forScript
import com.shabeki.player.ui.theme.stylizeScriptText

internal data class LiteraryTopic(
    val title: String,
    val query: String,
    val tag: String,
    val tint: Color,
    val filter: DostoyCatalogFilter = DostoyCatalogFilter.ALL
)

internal val DOSTOY_TOPICS = listOf(
    LiteraryTopic("Mindset & Wealth", "psychology money naval atomic habits", "Essentials", Color(0xFF2E544C), DostoyCatalogFilter.MODERN),
    LiteraryTopic("Habits & Power", "think like a monk deep work 48 laws", "Contemporary", Color(0xFF5A4538), DostoyCatalogFilter.MODERN),
    LiteraryTopic("Fyodor Dostoevsky", "Dostoevsky", "Russian prose", Color(0xFF234D66)),
    LiteraryTopic("Philosophy & Stoicism", "Marcus Aurelius Seneca", "Philosophy", Color(0xFF4F5D4E)),
    LiteraryTopic("Mystery & Gothic", "Sherlock Holmes Poe", "Detective", Color(0xFF5D4648)),
    LiteraryTopic("Short Stories", "Chekhov Maupassant stories", "Anthology", Color(0xFF6B5842)),
    LiteraryTopic("World Poetry", "Tagore poetry verse", "Poetry", Color(0xFF514B66)),
    LiteraryTopic("Speculative & Sci-Fi", "H.G. Wells Mary Shelley", "Classic sci-fi", Color(0xFF3E5E63))
)


@Composable
fun DostoyRoomShell(
    destination: DostoyDestination,
    modernBooks: List<BookItem>,
    featuredAudiobooks: List<BookItem>,
    featuredEbooks: List<BookItem>,
    isLoadingFeaturedBooks: Boolean,
    bookSearchQuery: String,
    bookSearchFilter: DostoyCatalogFilter,
    bookSearchResults: List<BookItem>,
    modernSearchResults: List<BookItem>,
    isSearchingBooks: Boolean,
    savedBooks: List<BookItem>,
    bookProgressMap: Map<String, BookProgress>,
    offlineBookIds: Set<String>,
    downloadingBookIds: Set<String>,
    onSelectDestination: (DostoyDestination) -> Unit,
    onQueryChange: (String) -> Unit,
    onSelectCatalogFilter: (DostoyCatalogFilter) -> Unit,
    onSubmitBookSearch: () -> Unit,
    onSelectQuickTopic: (String, DostoyCatalogFilter) -> Unit,
    onImportLocalBook: () -> Unit,
    onOpenBookDetail: (BookItem) -> Unit,
    onResumeBook: (BookItem) -> Unit,
    onToggleSaveBook: (BookItem) -> Unit,
    onToggleOfflineBook: (BookItem) -> Unit,
    modifier: Modifier = Modifier,
    bookSearchLanguage: BookLanguageFilter = BookLanguageFilter.ALL,
    bookSearchHasMore: Boolean = false,
    isLoadingMoreBooks: Boolean = false,
    bookSearchErrors: List<String> = emptyList(),
    measuredWpm: Int = 220,
    onSelectCatalogLanguage: (BookLanguageFilter) -> Unit = {},
    onLoadMoreBooks: () -> Unit = {},
    onOpenSourcesSettings: () -> Unit = {},
    tastePreferences: TastePreferences = TastePreferences(),
    hotCatalog: HotCatalogState = HotCatalogState(),
    activeSearchScope: SearchScope = SearchScope.BOOKS,
    activeTrackId: String? = null,
    resolvingHotTrackId: String? = null,
    resolveCoverResId: (String?) -> Int = { 0 },
    onSelectBookTasteChip: (String) -> Unit = {},
    onEditInterests: () -> Unit = {},
    onSelectSearchScope: (SearchScope) -> Unit = {},
    onPlayHotTrack: (Track, List<Track>) -> Unit = { _, _ -> },
    onOpenHotSeeAll: (String) -> Unit = {}
) {
    val savedById = remember(savedBooks) { savedBooks.associateBy { it.id } }
    AnimatedContent(
        targetState = destination,
        transitionSpec = {
            val forward = targetState.ordinal > initialState.ordinal
            val enter = slideInHorizontally(tween(240)) { if (forward) it / 10 else -it / 10 } +
                scaleIn(initialScale = 0.98f, animationSpec = tween(240)) +
                fadeIn(tween(220))
            val exit = slideOutHorizontally(tween(180)) { if (forward) -it / 12 else it / 12 } +
                fadeOut(tween(160))
            enter togetherWith exit
        },
        label = "dostoyTabTransition"
    ) { activeDest ->
        when (activeDest) {
            DostoyDestination.DESK -> DostoyDeskScreen(
                modernBooks = remember(modernBooks, savedById) { modernBooks.hydrateWith(savedById) },
                featuredAudiobooks = remember(featuredAudiobooks, savedById) { featuredAudiobooks.hydrateWith(savedById) },
                featuredEbooks = remember(featuredEbooks, savedById) { featuredEbooks.hydrateWith(savedById) },
                isLoadingFeatured = isLoadingFeaturedBooks,
                savedBooks = savedBooks,
                bookProgressMap = bookProgressMap,
                offlineBookIds = offlineBookIds,
                measuredWpm = measuredWpm,
                tastePreferences = tastePreferences,
                hotCatalog = hotCatalog,
                onOpenCatalog = { filter ->
                    onSelectCatalogFilter(filter)
                    onSelectDestination(DostoyDestination.CATALOG)
                },
                onOpenQuickTopic = { q, filter ->
                    onSelectQuickTopic(q, filter)
                    onSelectDestination(DostoyDestination.CATALOG)
                },
                onImportLocalBook = onImportLocalBook,
                onOpenBookDetail = onOpenBookDetail,
                onResumeBook = onResumeBook,
                onSelectBookTasteChip = onSelectBookTasteChip,
                onEditInterests = onEditInterests,
                onOpenHotSeeAll = onOpenHotSeeAll,
                modifier = modifier
            )

            DostoyDestination.CATALOG -> DostoyCatalogScreen(
                query = bookSearchQuery,
                filter = bookSearchFilter,
                language = bookSearchLanguage,
                modernBooks = remember(modernBooks, savedById) { modernBooks.hydrateWith(savedById) },
                results = remember(bookSearchResults, savedById) { bookSearchResults.hydrateWith(savedById) },
                modernResults = remember(modernSearchResults, savedById) { modernSearchResults.hydrateWith(savedById) },
                isSearching = isSearchingBooks,
                hasMore = bookSearchHasMore,
                isLoadingMore = isLoadingMoreBooks,
                sourceErrors = bookSearchErrors,
                savedBookIds = savedBooks.mapTo(HashSet()) { it.id },
                bookProgressMap = bookProgressMap,
                offlineBookIds = offlineBookIds,
                downloadingBookIds = downloadingBookIds,
                measuredWpm = measuredWpm,
                hotCatalog = hotCatalog,
                activeSearchScope = activeSearchScope,
                activeTrackId = activeTrackId,
                resolvingHotTrackId = resolvingHotTrackId,
                tastePreferences = tastePreferences,
                resolveCoverResId = resolveCoverResId,
                onQueryChange = onQueryChange,
                onSelectFilter = onSelectCatalogFilter,
                onSelectLanguage = onSelectCatalogLanguage,
                onSubmitSearch = onSubmitBookSearch,
                onLoadMore = onLoadMoreBooks,
                onSelectTopic = onSelectQuickTopic,
                onOpenBookDetail = onOpenBookDetail,
                onToggleSaveBook = onToggleSaveBook,
                onToggleOfflineBook = onToggleOfflineBook,
                onOpenSourcesSettings = onOpenSourcesSettings,
                onSelectSearchScope = onSelectSearchScope,
                onPlayHotTrack = onPlayHotTrack,
                onOpenHotSeeAll = onOpenHotSeeAll,
                modifier = modifier
            )

            DostoyDestination.SHELF -> DostoyShelfScreen(
                savedBooks = savedBooks,
                bookProgressMap = bookProgressMap,
                offlineBookIds = offlineBookIds,
                downloadingBookIds = downloadingBookIds,
                measuredWpm = measuredWpm,
                onImportLocalBook = onImportLocalBook,
                onBrowseCatalog = { onSelectDestination(DostoyDestination.CATALOG) },
                onOpenBookDetail = onOpenBookDetail,
                onToggleSaveBook = onToggleSaveBook,
                onToggleOfflineBook = onToggleOfflineBook,
                modifier = modifier
            )
        }
    }
}


@Composable
internal fun DostoyShelfHeader(
    title: String,
    actionLabel: String,
    onActionClick: () -> Unit
) {
    val colors = LocalShabekiColors.current
    val typo = LocalShabekiTypography.current

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 18.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = stylizeScriptText(title, useSerif = true),
            style = typo.trackHeadline.copy(fontFamily = NewsreaderFamily, fontSize = 21.sp, lineHeight = 26.sp)
                .forScript(title, useSerif = true),
            color = colors.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .weight(1f)
                .padding(end = 8.dp)
        )
        Row(
            modifier = Modifier
                .shabekiTactilePress(pressedScale = 0.94f)
                .clip(RoundedCornerShape(8.dp))
                .clickable(onClick = onActionClick)
                .padding(horizontal = 6.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = actionLabel,
                style = typo.bodyMedium.copy(fontSize = 12.5.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold),
                color = colors.primary
            )
            Icon(
                imageVector = Icons.Rounded.ChevronRight,
                contentDescription = null,
                tint = colors.primary,
                modifier = Modifier.size(16.dp)
            )
        }
    }
}

@Composable
internal fun DostoyLoadingStrip(
    message: String,
    modifier: Modifier = Modifier,
    horizontalPadding: Dp = 18.dp
) {
    val colors = LocalShabekiColors.current
    val typo = LocalShabekiTypography.current
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = horizontalPadding)
            .clip(RoundedCornerShape(12.dp))
            .background(colors.surfaceContainerLowest)
            .border(1.dp, colors.outlineVariant.copy(alpha = 0.55f), RoundedCornerShape(12.dp))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(
            text = message,
            style = typo.body.copy(fontSize = 12.sp),
            color = colors.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        repeat(3) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(width = 38.dp, height = 54.dp)
                        .shabekiShimmer(cornerRadius = 6.dp)
                )
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(0.68f)
                            .height(13.dp)
                            .shabekiShimmer(cornerRadius = 4.dp)
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(0.46f)
                            .height(11.dp)
                            .shabekiShimmer(cornerRadius = 4.dp)
                    )
                }
            }
        }
    }
}

internal fun List<BookItem>.hydrateWith(savedById: Map<String, BookItem>): List<BookItem> = map { book ->
    val saved = savedById[book.id]
    if (saved != null && (!saved.localFilePath.isNullOrBlank() || saved.chapters.isNotEmpty())) saved else book
}
