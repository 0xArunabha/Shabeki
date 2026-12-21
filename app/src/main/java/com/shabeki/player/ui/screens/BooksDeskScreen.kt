package com.shabeki.player.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import com.shabeki.player.R
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.shabeki.player.data.model.BookItem
import com.shabeki.player.data.model.BookMediaType
import com.shabeki.player.data.model.BookProgress
import com.shabeki.player.data.model.DostoyCatalogFilter
import com.shabeki.player.data.model.HotCatalogState
import com.shabeki.player.data.model.TasteGroup
import com.shabeki.player.data.model.TastePreferences
import com.shabeki.player.data.source.ArchiveBooksProvider
import com.shabeki.player.data.source.ArchiveBooksProvider.Companion.OpenSourceBookGenre
import com.shabeki.player.ui.components.KeyDefaults
import com.shabeki.player.ui.components.KeyFinish
import com.shabeki.player.ui.components.ShabekiIcons
import com.shabeki.player.ui.components.ShabekiKey
import com.shabeki.player.ui.components.currentPartColors
import com.shabeki.player.ui.components.roomSurface
import com.shabeki.player.ui.components.TasteFilterStrip
import com.shabeki.player.ui.components.shabekiTactilePress
import com.shabeki.player.ui.theme.LocalShabekiColors
import com.shabeki.player.ui.theme.LocalShabekiTypography
import com.shabeki.player.ui.theme.NewsreaderFamily
import com.shabeki.player.ui.theme.forScript
import com.shabeki.player.ui.theme.stylizeScriptText
import kotlin.math.roundToInt

@Composable
internal fun DostoyDeskScreen(
    modernBooks: List<BookItem>,
    featuredAudiobooks: List<BookItem>,
    featuredEbooks: List<BookItem>,
    isLoadingFeatured: Boolean,
    savedBooks: List<BookItem>,
    bookProgressMap: Map<String, BookProgress>,
    offlineBookIds: Set<String>,
    onOpenCatalog: (DostoyCatalogFilter) -> Unit,
    onOpenQuickTopic: (String, DostoyCatalogFilter) -> Unit,
    onImportLocalBook: () -> Unit,
    onOpenBookDetail: (BookItem) -> Unit,
    onResumeBook: (BookItem) -> Unit,
    modifier: Modifier = Modifier,
    measuredWpm: Int = 220,
    tastePreferences: TastePreferences = TastePreferences(),
    hotCatalog: HotCatalogState = HotCatalogState(),
    onSelectBookTasteChip: (String) -> Unit = {},
    onEditInterests: () -> Unit = {},
    onOpenHotSeeAll: (String) -> Unit = {},
    introGate: BooleanArray = booleanArrayOf(true)
) {
    // The lamp-on entrance plays once each time the reading room is entered, not on every tab switch.
    val playIntro = remember { introGate[0].also { introGate[0] = false } }
    val colors = LocalShabekiColors.current
    val typo = LocalShabekiTypography.current

    val recentResumeBook = remember(savedBooks, bookProgressMap) {
        val sortedProgress = bookProgressMap.values.sortedByDescending { it.updatedAtMs }
        sortedProgress.firstNotNullOfOrNull { p -> savedBooks.firstOrNull { it.id == p.bookId } }
            ?: savedBooks.firstOrNull()
    }
    val savedById = remember(savedBooks) { savedBooks.associateBy { it.id } }
    val genreOrder = remember(hotCatalog.activeBookChipId) {
        when (hotCatalog.activeBookChipId) {
            "b_poetry" -> listOf(
                OpenSourceBookGenre.POETRY,
                OpenSourceBookGenre.SHORT_STORIES,
                OpenSourceBookGenre.NOVELS,
                OpenSourceBookGenre.PHILOSOPHY_ESSAYS
            )
            "b_philosophy" -> listOf(
                OpenSourceBookGenre.PHILOSOPHY_ESSAYS,
                OpenSourceBookGenre.NOVELS,
                OpenSourceBookGenre.POETRY,
                OpenSourceBookGenre.SHORT_STORIES
            )
            "b_mystery" -> listOf(
                OpenSourceBookGenre.SHORT_STORIES,
                OpenSourceBookGenre.NOVELS,
                OpenSourceBookGenre.POETRY,
                OpenSourceBookGenre.PHILOSOPHY_ESSAYS
            )
            else -> listOf(
                OpenSourceBookGenre.NOVELS,
                OpenSourceBookGenre.POETRY,
                OpenSourceBookGenre.SHORT_STORIES,
                OpenSourceBookGenre.PHILOSOPHY_ESSAYS
            )
        }
    }
    val genreShelves = remember(genreOrder, savedById) {
        genreOrder.map { genre ->
            val hydrated = ArchiveBooksProvider.curatedGenreShelf(genre)
                .map { item -> savedById[item.id] ?: item }
            genre to hydrated
        }
    }
    val audiobooksToShow = remember(hotCatalog.booksAudiobooks.items, featuredAudiobooks, savedById) {
        val raw = hotCatalog.booksAudiobooks.items.map { it.item }.ifEmpty { featuredAudiobooks }
        raw.map { savedById[it.id] ?: it }
    }
    val recentBooksToShow = remember(hotCatalog.booksPersonal.items, savedById) {
        hotCatalog.booksPersonal.items.map { savedById[it.item.id] ?: it.item }
    }

    val heroBook = recentResumeBook
        ?: genreShelves.firstOrNull()?.second?.firstOrNull()
        ?: featuredEbooks.firstOrNull()
        ?: modernBooks.firstOrNull()

    val heroProgress = recentResumeBook?.let { bookProgressMap[it.id] }
    val heroTimeLeft = if (recentResumeBook != null) {
        estimateBookTimeLeftLabel(recentResumeBook, heroProgress, measuredWpm)
    } else {
        null
    }

    val bookCrateCards = remember(
        hotCatalog.activeBookChipId,
        recentResumeBook,
        savedById,
        bookProgressMap,
        genreShelves,
        audiobooksToShow,
        recentBooksToShow,
        featuredEbooks,
        modernBooks
    ) {
        BookCrateBuilder.build(
            activeChipId = hotCatalog.activeBookChipId,
            resumeBook = recentResumeBook,
            savedById = savedById,
            progressMap = bookProgressMap,
            genreShelves = genreShelves,
            audiobooks = audiobooksToShow,
            personalBooks = recentBooksToShow,
            featuredEbooks = featuredEbooks,
            modernBooks = modernBooks
        )
    }
    val listState = rememberLazyListState()
    val leanRangePx = with(LocalDensity.current) { 360.dp.toPx() }

    LazyColumn(
        state = listState,
        modifier = modifier
            .fillMaxSize()
            .roomSurface(),
        contentPadding = PaddingValues(top = 12.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(22.dp)
    ) {
        // 1. Immersive book swap stack (falls back to single 3D book under lamp when < 2 cards).
        item(key = "dostoy_desk_stage") {
            val showBookCrate = bookCrateCards.size >= 2
            AnimatedContent(
                targetState = showBookCrate,
                transitionSpec = { fadeIn(tween(220)) togetherWith fadeOut(tween(150)) },
                label = "dostoyHeroStageSwitch"
            ) { useCrate ->
                if (useCrate && bookCrateCards.isNotEmpty()) {
                    BookCrateStage(
                        cards = bookCrateCards,
                        crateKey = hotCatalog.activeBookChipId,
                        bookProgressMap = bookProgressMap,
                        measuredWpm = measuredWpm,
                        scrollLean = {
                            if (listState.firstVisibleItemIndex > 0) 1f
                            else (listState.firstVisibleItemScrollOffset / leanRangePx).coerceIn(0f, 1f)
                        },
                        onOpenDetail = onOpenBookDetail,
                        onResumeBook = onResumeBook
                    )
                } else {
                    DostoyDeskStage(
                        book = heroBook,
                        progress = heroProgress,
                        isResume = recentResumeBook != null,
                        timeLeft = heroTimeLeft,
                        playIntro = playIntro,
                        onPrimaryAction = {
                            when {
                                recentResumeBook != null -> onResumeBook(recentResumeBook)
                                heroBook != null -> onOpenBookDetail(heroBook)
                                else -> onOpenCatalog(DostoyCatalogFilter.ALL)
                            }
                        },
                        onOpenDetail = {
                            if (heroBook != null) onOpenBookDetail(heroBook) else onOpenCatalog(DostoyCatalogFilter.ALL)
                        }
                    )
                }
            }
        }

        // 2. Most read on this phone: wide reading-progress cards with live ribbon.
        if (recentBooksToShow.isNotEmpty()) {
            item(key = "dostoy_recent_reads") {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    DostoyShelfHeader(
                        title = "Most read",
                        actionLabel = stringResource(R.string.see_all_action),
                        onActionClick = { onOpenHotSeeAll(hotCatalog.booksPersonal.key) }
                    )
                    DeskReadingProgressShelf(
                        books = recentBooksToShow,
                        progressMap = bookProgressMap,
                        measuredWpm = measuredWpm,
                        keyPrefix = "desk_rec",
                        onOpenBook = onOpenBookDetail,
                        dealDelayMs = if (playIntro) 1250 else 150
                    )
                }
            }
        }

        // 3. Taste filter tabs + Edit.
        item(key = "dostoy_taste_strip") {
            TasteFilterStrip(
                selectedIds = tastePreferences.selectedIds,
                group = TasteGroup.BOOKS,
                activeChipId = hotCatalog.activeBookChipId,
                onSelectChip = onSelectBookTasteChip,
                onEditInterests = onEditInterests
            )
        }

        // 4-7. Curated open-source shelves, each with a distinct physical bookcase archetype.
        genreShelves.forEach { (genre, shelfBooks) ->
            item(key = "dostoy_genre_${genre.name}") {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    DostoyShelfHeader(
                        title = genre.title,
                        actionLabel = stringResource(R.string.see_all_action),
                        onActionClick = { onOpenQuickTopic(genre.searchQuery, genre.catalogFilter) }
                    )
                    when (genre) {
                        OpenSourceBookGenre.NOVELS -> DeskLabeledCoverShelf(
                            books = shelfBooks,
                            keyPrefix = "genre_${genre.name}",
                            onOpenBook = onOpenBookDetail
                        )
                        OpenSourceBookGenre.POETRY -> DeskSpineBookcaseShelf(
                            books = shelfBooks,
                            keyPrefix = "genre_${genre.name}",
                            onOpenBook = onOpenBookDetail
                        )
                        OpenSourceBookGenre.SHORT_STORIES -> DeskAnthologyDigestShelf(
                            books = shelfBooks,
                            keyPrefix = "genre_${genre.name}",
                            onOpenBook = onOpenBookDetail
                        )
                        OpenSourceBookGenre.PHILOSOPHY_ESSAYS -> DeskFolioCardsShelf(
                            books = shelfBooks,
                            keyPrefix = "genre_${genre.name}",
                            onOpenBook = onOpenBookDetail
                        )
                    }
                }
            }
        }

        // 8. Spoken word audiobooks: landscape listening plates.
        if (audiobooksToShow.isNotEmpty()) {
            item(key = "dostoy_audiobooks_shelf") {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    DostoyShelfHeader(
                        title = "Audiobooks",
                        actionLabel = stringResource(R.string.see_all_action),
                        onActionClick = { onOpenCatalog(DostoyCatalogFilter.AUDIOBOOK) }
                    )
                    DeskAudiobookPlatesShelf(
                        books = audiobooksToShow,
                        keyPrefix = "desk_ab",
                        onOpenBook = onOpenBookDetail
                    )
                }
            }
        }

        // 9. Import from this phone.
        item(key = "dostoy_import_banner") {
            DeskImportRow(onImport = onImportLocalBook)
        }

        // 10. Quick literary shelves: 2-row linen index cards.
        item(key = "dostoy_quick_topics") {
            DeskTopicBentoRow(
                topics = DOSTOY_TOPICS,
                onSelectTopic = onOpenQuickTopic
            )
        }

        // 11. Modern books: 2-column editorial display grid anchoring the Desk.
        if (isLoadingFeatured || modernBooks.isNotEmpty()) {
            item(key = "dostoy_modern_header") {
                DostoyShelfHeader(
                    title = "Modern books",
                    actionLabel = stringResource(R.string.see_all_action),
                    onActionClick = { onOpenCatalog(DostoyCatalogFilter.MODERN) }
                )
            }
            if (isLoadingFeatured && modernBooks.isEmpty()) {
                item(key = "dostoy_modern_loading") {
                    DostoyLoadingStrip("Loading picks…")
                }
            } else {
                val pairs = modernBooks.take(6).chunked(2)
                itemsIndexed(
                    items = pairs,
                    key = { idx, pair -> "desk_mod_pair_${idx}_${pair.first().id}" }
                ) { _, pair ->
                    DeskModernEditorialPairRow(
                        pair = pair,
                        onOpenBook = onOpenBookDetail
                    )
                }
            }
        }
    }
}

/** A ruled line of print with a cap key: bring in books from this phone. */
@Composable
private fun DeskImportRow(onImport: () -> Unit) {
    val colors = LocalShabekiColors.current
    val typo = LocalShabekiTypography.current
    val parts = currentPartColors()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp)
            .drawBehind {
                val hair = 1.dp.toPx()
                drawRect(colors.outlineVariant, size = androidx.compose.ui.geometry.Size(size.width, hair))
                drawRect(
                    colors.outlineVariant,
                    topLeft = androidx.compose.ui.geometry.Offset(0f, size.height - hair),
                    size = androidx.compose.ui.geometry.Size(size.width, hair)
                )
            }
            .padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(end = 12.dp)
        ) {
            Text(
                text = "Import books from this phone",
                style = typo.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                color = colors.onSurface
            )
            Text(
                text = "Open .epub or .txt files from Files or downloads",
                style = typo.body.copy(fontSize = 12.sp),
                color = colors.onSurfaceVariant
            )
        }
        ShabekiKey(
            onClick = onImport,
            finish = KeyFinish.Cap,
            contentPadding = KeyDefaults.CompactPadding,
            onClickLabel = "Import EPUB or TXT books"
        ) {
            Icon(
                imageVector = ShabekiIcons.Add,
                contentDescription = null,
                tint = parts.capInk,
                modifier = Modifier.size(16.dp)
            )
            Spacer(Modifier.width(6.dp))
            Text(
                text = "Import",
                style = typo.bodyMedium.copy(fontSize = 13.sp, fontWeight = FontWeight.SemiBold),
                color = parts.capInk
            )
        }
    }
}
