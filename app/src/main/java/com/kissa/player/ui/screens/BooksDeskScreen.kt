package com.kissa.player.ui.screens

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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.outlined.FileOpen
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kissa.player.data.model.BookItem
import com.kissa.player.data.model.BookMediaType
import com.kissa.player.data.model.BookProgress
import com.kissa.player.data.model.DostoyCatalogFilter
import com.kissa.player.data.model.HotCatalogState
import com.kissa.player.data.model.TasteGroup
import com.kissa.player.data.model.TastePreferences
import com.kissa.player.data.source.ArchiveBooksProvider
import com.kissa.player.data.source.ArchiveBooksProvider.Companion.OpenSourceBookGenre
import com.kissa.player.ui.components.TasteFilterStrip
import com.kissa.player.ui.components.kissaTactilePress
import com.kissa.player.ui.components.paperGrainBackground
import com.kissa.player.ui.components.leatherBindingBackground
import com.kissa.player.ui.theme.LocalKissaColors
import com.kissa.player.ui.theme.LocalKissaTypography
import com.kissa.player.ui.theme.NewsreaderFamily
import com.kissa.player.ui.theme.forScript
import com.kissa.player.ui.theme.stylizeScriptText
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
    onOpenHotSeeAll: (String) -> Unit = {}
) {
    val colors = LocalKissaColors.current
    val typo = LocalKissaTypography.current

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

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(colors.surface),
        contentPadding = PaddingValues(top = 12.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp)
    ) {
        // 1. Hero Continue / Start Reading Card
        item(key = "dostoy_hero_card") {
            val isResume = recentResumeBook != null
            val prog = recentResumeBook?.let { bookProgressMap[it.id] }
            BooksHeroCard(
                book = heroBook,
                isResume = isResume,
                progress = prog,
                measuredWpm = measuredWpm,
                onPrimaryAction = {
                    when {
                        recentResumeBook != null -> onResumeBook(recentResumeBook)
                        heroBook != null -> onOpenBookDetail(heroBook)
                        else -> onOpenCatalog(DostoyCatalogFilter.ALL)
                    }
                },
                onCardClick = {
                    when {
                        heroBook != null -> onOpenBookDetail(heroBook)
                        else -> onOpenCatalog(DostoyCatalogFilter.ALL)
                    }
                }
            )
        }

        // 2. Taste Filter Chips + Edit button
        item(key = "dostoy_taste_strip") {
            TasteFilterStrip(
                selectedIds = tastePreferences.selectedIds,
                group = TasteGroup.BOOKS,
                activeChipId = hotCatalog.activeBookChipId,
                onSelectChip = onSelectBookTasteChip,
                onEditInterests = onEditInterests
            )
        }

        // 3-6. Curated Open-Source Genre Rows (Novels, Poetry, Short Stories, Philosophy & Essays)
        genreShelves.forEach { (genre, shelfBooks) ->
            item(key = "dostoy_genre_${genre.name}") {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    DostoyShelfHeader(
                        eyebrow = "OPEN-SOURCE EPUBS",
                        title = genre.title,
                        actionLabel = "Explore",
                        onActionClick = { onOpenQuickTopic(genre.searchQuery, genre.catalogFilter) }
                    )
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 18.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        items(shelfBooks, key = { "genre_${genre.name}_${it.id}" }) { book ->
                            DostoyBookCard(
                                book = book,
                                progress = bookProgressMap[book.id],
                                isOffline = book.id in offlineBookIds,
                                measuredWpm = measuredWpm,
                                onClick = { onOpenBookDetail(book) }
                            )
                        }
                    }
                }
            }
        }

        // 7. Spoken Word Audiobooks (LibriVox, clean sleeves without pink flame / #rank overlays)
        if (audiobooksToShow.isNotEmpty()) {
            item(key = "dostoy_audiobooks_shelf") {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    DostoyShelfHeader(
                        eyebrow = "LIBRIVOX",
                        title = "Audiobooks",
                        actionLabel = "Explore",
                        onActionClick = { onOpenCatalog(DostoyCatalogFilter.AUDIOBOOK) }
                    )
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 18.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        items(audiobooksToShow, key = { "desk_ab_${it.id}" }) { book ->
                            DostoyBookCard(
                                book = book,
                                progress = bookProgressMap[book.id],
                                isOffline = book.id in offlineBookIds,
                                measuredWpm = measuredWpm,
                                onClick = { onOpenBookDetail(book) }
                            )
                        }
                    }
                }
            }
        }

        // 8. Most Read on This Phone (only when user has reading history)
        if (recentBooksToShow.isNotEmpty()) {
            item(key = "dostoy_recent_reads") {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    DostoyShelfHeader(
                        eyebrow = "ON THIS DEVICE",
                        title = "Most Read",
                        actionLabel = "See all",
                        onActionClick = { onOpenHotSeeAll(hotCatalog.booksPersonal.key) }
                    )
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 18.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        items(recentBooksToShow, key = { "desk_rec_${it.id}" }) { book ->
                            DostoyBookCard(
                                book = book,
                                progress = bookProgressMap[book.id],
                                isOffline = book.id in offlineBookIds,
                                measuredWpm = measuredWpm,
                                onClick = { onOpenBookDetail(book) }
                            )
                        }
                    }
                }
            }
        }

        // 9. Compact Local Import Banner
        item(key = "dostoy_import_banner") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp)
                    .kissaTactilePress(pressedScale = 0.97f)
                    .clip(RoundedCornerShape(12.dp))
                    .background(colors.surfaceContainerLow)
                    .paperGrainBackground(alpha = 0.05f)
                    .border(1.dp, colors.outlineVariant.copy(alpha = 0.6f), RoundedCornerShape(12.dp))
                    .clickable(role = Role.Button, onClickLabel = "Import EPUB or TXT books") {
                        onImportLocalBook()
                    }
                    .padding(horizontal = 14.dp, vertical = 11.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.FileOpen,
                        contentDescription = null,
                        tint = colors.primary,
                        modifier = Modifier.size(19.dp)
                    )
                    Column {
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
                }
                Text(
                    text = "+ Import",
                    style = typo.bodyMedium.copy(fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold),
                    color = colors.primary
                )
            }
        }

        // Quick literary shelves strip
        item(key = "dostoy_quick_topics") {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 18.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(DOSTOY_TOPICS, key = { it.title }) { topic ->
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(colors.surfaceContainer)
                            .paperGrainBackground(alpha = 0.045f)
                            .clickable { onOpenQuickTopic(topic.query, topic.filter) }
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(7.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .width(3.dp)
                                .height(12.dp)
                                .background(topic.tint)
                        )
                        Text(
                            text = topic.title,
                            style = typo.uiMicro,
                            color = colors.onSurface,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }
        }

        // Modern Essentials Shelf (Contemporary Bestsellers + Open Library Trending)
        item(key = "dostoy_modern_shelf") {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                DostoyShelfHeader(
                    eyebrow = "CONTEMPORARY · OPEN LIBRARY",
                    title = "Modern Essentials",
                    actionLabel = "Explore",
                    onActionClick = { onOpenCatalog(DostoyCatalogFilter.MODERN) }
                )
                if (isLoadingFeatured && modernBooks.isEmpty()) {
                    DostoyLoadingStrip("Gathering contemporary picks...")
                } else {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 18.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        items(modernBooks, key = { "desk_mod_${it.id}" }) { book ->
                            DostoyBookCard(
                                book = book,
                                progress = bookProgressMap[book.id],
                                isOffline = book.id in offlineBookIds,
                                measuredWpm = measuredWpm,
                                onClick = { onOpenBookDetail(book) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun BooksHeroCard(
    book: BookItem?,
    isResume: Boolean,
    progress: BookProgress?,
    measuredWpm: Int,
    onPrimaryAction: () -> Unit,
    onCardClick: () -> Unit
) {
    val colors = LocalKissaColors.current
    val typo = LocalKissaTypography.current
    val cardShape = RoundedCornerShape(16.dp)
    val timeLeft = if (book != null) estimateBookTimeLeftLabel(book, progress, measuredWpm) else null
    val pct = ((progress?.progressFraction ?: 0f) * 100f).roundToInt().coerceIn(0, 100)

    val eyebrow = when {
        book == null -> "READING ROOM"
        progress?.isFinished == true -> "FINISHED ✓"
        isResume && book.mediaType == BookMediaType.AUDIOBOOK -> "CONTINUE LISTENING · CH. ${(progress?.chapterIndex ?: 0) + 1}"
        isResume -> if (pct > 0) "CONTINUE READING · $pct%" else "ON YOUR DESK"
        else -> "OPEN-SOURCE CLASSIC"
    }
    val headline = book?.title ?: "Open a book from the catalog"
    val subline = when {
        book == null -> "Browse open-source EPUBs, poetry & audiobooks"
        isResume && timeLeft != null -> "${book.author} · $timeLeft"
        else -> book.author
    }
    val ctaLabel = when {
        book == null -> "Browse Catalog"
        isResume && book.mediaType == BookMediaType.AUDIOBOOK -> "Resume audio"
        isResume -> "Resume"
        else -> "Open book"
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 18.dp)
            .heightIn(min = 184.dp)
            .kissaTactilePress(pressedScale = 0.985f, enableHaptic = true)
            .clip(cardShape)
            .background(
                Brush.linearGradient(
                    colors = listOf(colors.heroGradientStart, colors.heroGradientEnd)
                )
            )
            .leatherBindingBackground(
                cornerRadius = 16.dp,
                stitchColor = colors.heroInk,
                grainStrength = 1.0f
            )
            .border(
                1.2.dp,
                Color.Black.copy(alpha = 0.40f),
                cardShape
            )
            .clickable(role = Role.Button, onClick = onCardClick)
            .padding(horizontal = 20.dp, vertical = 18.dp),
        contentAlignment = Alignment.CenterStart
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = eyebrow,
                    style = typo.uiMicro,
                    color = colors.heroMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(
                        text = stylizeScriptText(headline, useSerif = true),
                        style = typo.trackHeadline.copy(
                            fontFamily = NewsreaderFamily,
                            fontSize = 21.sp,
                            lineHeight = 25.sp
                        ).forScript(headline, useSerif = true),
                        color = colors.heroInk,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = stylizeScriptText(subline),
                        style = typo.body.copy(fontSize = 12.5.sp).forScript(subline),
                        color = colors.heroMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                if (isResume && book != null && book.mediaType == BookMediaType.EBOOK && pct > 0) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(0.75f)
                            .height(3.dp)
                            .clip(CircleShape)
                            .background(colors.heroMuted.copy(alpha = 0.25f))
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth((pct / 100f).coerceIn(0.04f, 1f))
                                .height(3.dp)
                                .clip(CircleShape)
                                .background(colors.heroBtnBg)
                        )
                    }
                }

                Row(
                    modifier = Modifier
                        .kissaTactilePress(pressedScale = 0.94f, enableHaptic = true)
                        .clip(RoundedCornerShape(10.dp))
                        .background(colors.heroBtnBg)
                        .clickable(role = Role.Button, onClick = onPrimaryAction)
                        .padding(horizontal = 14.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = if (book?.mediaType == BookMediaType.AUDIOBOOK) {
                            Icons.Rounded.Headphones
                        } else {
                            Icons.AutoMirrored.Rounded.MenuBook
                        },
                        contentDescription = null,
                        tint = colors.heroBtnFg,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = ctaLabel,
                        style = typo.bodyMedium.copy(fontSize = 13.sp, fontWeight = FontWeight.SemiBold),
                        color = colors.heroBtnFg
                    )
                }
            }

            // Right tilted book cover folio
            Box(
                modifier = Modifier
                    .width(78.dp)
                    .height(114.dp)
                    .graphicsLayer { rotationZ = -3f }
                    .shadow(4.dp, RoundedCornerShape(6.dp))
                    .clip(RoundedCornerShape(6.dp))
                    .background(colors.surfaceContainerHigh)
                    .border(1.dp, colors.heroInk.copy(alpha = 0.25f), RoundedCornerShape(6.dp)),
                contentAlignment = Alignment.Center
            ) {
                if (book != null) {
                    BookCoverArtwork(book = book, modifier = Modifier.fillMaxSize())
                } else {
                    Text(
                        text = "S",
                        fontFamily = NewsreaderFamily,
                        fontSize = 32.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.primary
                    )
                }
            }
        }
    }
}

