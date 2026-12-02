package com.kissa.player.ui.screens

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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.FileOpen
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.Remove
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kissa.player.data.model.BookItem
import com.kissa.player.data.model.BookMediaType
import com.kissa.player.data.model.BookProgress
import com.kissa.player.data.model.DailyReadingStat
import com.kissa.player.data.model.DostoyCatalogFilter
import com.kissa.player.data.model.DostoyDestination
import com.kissa.player.data.model.ReaderSurfaceTheme
import com.kissa.player.data.model.ShelfFilter
import com.kissa.player.data.model.SleepTimerOption
import com.kissa.player.data.model.SurfaceMode
import com.kissa.player.ui.components.KissaHeaderIconButton
import com.kissa.player.ui.components.KissaLedgerDivider
import com.kissa.player.ui.reader.summarizeDailyReading
import com.kissa.player.ui.theme.LocalKissaColors
import com.kissa.player.ui.theme.LocalKissaTypography
import com.kissa.player.ui.theme.NewsreaderFamily
import kotlin.math.roundToInt

private data class LiteraryTopic(
    val title: String,
    val query: String,
    val tag: String,
    val tint: Color,
    val filter: DostoyCatalogFilter = DostoyCatalogFilter.ALL
)

private val DOSTOY_TOPICS = listOf(
    LiteraryTopic("Mindset & Wealth", "psychology money naval atomic habits", "MODERN ESSENTIALS", Color(0xFF2E544C), DostoyCatalogFilter.MODERN),
    LiteraryTopic("Habits & Power", "think like a monk deep work 48 laws", "CONTEMPORARY", Color(0xFF5A4538), DostoyCatalogFilter.MODERN),
    LiteraryTopic("Fyodor Dostoevsky", "Dostoevsky", "RUSSIAN PROSE", Color(0xFF234D66)),
    LiteraryTopic("Philosophy & Stoicism", "Marcus Aurelius Seneca", "PHILOSOPHY", Color(0xFF4F5D4E)),
    LiteraryTopic("Mystery & Gothic", "Sherlock Holmes Poe", "DETECTIVE", Color(0xFF5D4648)),
    LiteraryTopic("Short Stories", "Chekhov Maupassant stories", "ANTHOLOGY", Color(0xFF6B5842)),
    LiteraryTopic("World Poetry", "Tagore poetry verse", "VERSE", Color(0xFF514B66)),
    LiteraryTopic("Speculative & Sci-Fi", "H.G. Wells Mary Shelley", "CLASSIC SCI-FI", Color(0xFF3E5E63))
)

private val AUDIOBOOK_SPEED_OPTIONS = listOf(0.85f, 1.0f, 1.25f, 1.5f, 2.0f)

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
    surfaceMode: SurfaceMode,
    readerTheme: ReaderSurfaceTheme,
    readerFontSizeSp: Int,
    audiobookSpeed: Float,
    sleepTimerOption: SleepTimerOption,
    sleepRemainingSec: Int?,
    cachedBooksBytes: Long,
    measuredWpm: Int = 220,
    dailyReadingStats: List<DailyReadingStat> = emptyList(),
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
    onSelectSurfaceMode: (SurfaceMode) -> Unit,
    onSelectReaderTheme: (ReaderSurfaceTheme) -> Unit,
    onChangeReaderFontSize: (Int) -> Unit,
    onSelectAudiobookSpeed: (Float) -> Unit,
    onSelectSleepTimer: (SleepTimerOption) -> Unit,
    onClearBookCache: () -> Unit,
    modifier: Modifier = Modifier
) {
    val savedById = remember(savedBooks) { savedBooks.associateBy { it.id } }
    when (destination) {
        DostoyDestination.DESK -> DostoyDeskScreen(
            modernBooks = remember(modernBooks, savedById) { modernBooks.hydrateWith(savedById) },
            featuredAudiobooks = remember(featuredAudiobooks, savedById) { featuredAudiobooks.hydrateWith(savedById) },
            featuredEbooks = remember(featuredEbooks, savedById) { featuredEbooks.hydrateWith(savedById) },
            isLoadingFeatured = isLoadingFeaturedBooks,
            savedBooks = savedBooks,
            bookProgressMap = bookProgressMap,
            offlineBookIds = offlineBookIds,
            measuredWpm = measuredWpm,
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
            modifier = modifier
        )

        DostoyDestination.CATALOG -> DostoyCatalogScreen(
            query = bookSearchQuery,
            filter = bookSearchFilter,
            modernBooks = remember(modernBooks, savedById) { modernBooks.hydrateWith(savedById) },
            results = remember(bookSearchResults, savedById) { bookSearchResults.hydrateWith(savedById) },
            modernResults = remember(modernSearchResults, savedById) { modernSearchResults.hydrateWith(savedById) },
            isSearching = isSearchingBooks,
            savedBookIds = savedBooks.mapTo(HashSet()) { it.id },
            bookProgressMap = bookProgressMap,
            offlineBookIds = offlineBookIds,
            downloadingBookIds = downloadingBookIds,
            measuredWpm = measuredWpm,
            onQueryChange = onQueryChange,
            onSelectFilter = onSelectCatalogFilter,
            onSubmitSearch = onSubmitBookSearch,
            onSelectTopic = onSelectQuickTopic,
            onImportLocalBook = onImportLocalBook,
            onOpenBookDetail = onOpenBookDetail,
            onToggleSaveBook = onToggleSaveBook,
            onToggleOfflineBook = onToggleOfflineBook,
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

        DostoyDestination.STUDY -> DostoyStudyScreen(
            surfaceMode = surfaceMode,
            readerTheme = readerTheme,
            readerFontSizeSp = readerFontSizeSp,
            audiobookSpeed = audiobookSpeed,
            sleepTimerOption = sleepTimerOption,
            sleepRemainingSec = sleepRemainingSec,
            cachedBooksBytes = cachedBooksBytes,
            savedBookCount = savedBooks.size,
            measuredWpm = measuredWpm,
            dailyReadingStats = dailyReadingStats,
            onSelectSurfaceMode = onSelectSurfaceMode,
            onSelectReaderTheme = onSelectReaderTheme,
            onChangeReaderFontSize = onChangeReaderFontSize,
            onSelectAudiobookSpeed = onSelectAudiobookSpeed,
            onSelectSleepTimer = onSelectSleepTimer,
            onClearBookCache = onClearBookCache,
            modifier = modifier
        )
    }
}

@Composable
private fun DostoyDeskScreen(
    modernBooks: List<BookItem>,
    featuredAudiobooks: List<BookItem>,
    featuredEbooks: List<BookItem>,
    isLoadingFeatured: Boolean,
    savedBooks: List<BookItem>,
    bookProgressMap: Map<String, BookProgress>,
    offlineBookIds: Set<String>,
    measuredWpm: Int = 220,
    onOpenCatalog: (DostoyCatalogFilter) -> Unit,
    onOpenQuickTopic: (String, DostoyCatalogFilter) -> Unit,
    onImportLocalBook: () -> Unit,
    onOpenBookDetail: (BookItem) -> Unit,
    onResumeBook: (BookItem) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalKissaColors.current
    val typo = LocalKissaTypography.current

    val recentResumeBook = remember(savedBooks, bookProgressMap) {
        val sortedProgress = bookProgressMap.values.sortedByDescending { it.updatedAtMs }
        sortedProgress.firstNotNullOfOrNull { p -> savedBooks.firstOrNull { it.id == p.bookId } }
            ?: savedBooks.firstOrNull()
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(colors.surface),
        contentPadding = PaddingValues(top = 12.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(22.dp)
    ) {
        item(key = "dostoy_desk_header") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Dostoy",
                    style = typo.crateDisplay,
                    color = colors.onSurface,
                    modifier = Modifier.weight(1f)
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    KissaHeaderIconButton(
                        icon = Icons.Outlined.FileOpen,
                        contentDescription = "Import EPUB or TXT books",
                        onClick = onImportLocalBook
                    )
                    KissaHeaderIconButton(
                        icon = Icons.Rounded.Search,
                        contentDescription = "Search books and audiobooks",
                        onClick = { onOpenCatalog(DostoyCatalogFilter.ALL) }
                    )
                }
            }
        }

        if (recentResumeBook != null) {
            val prog = bookProgressMap[recentResumeBook.id]
            item(key = "dostoy_resume_card") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(colors.surfaceContainerLow)
                        .border(1.dp, colors.outlineVariant.copy(alpha = 0.45f), RoundedCornerShape(12.dp))
                        .clickable { onResumeBook(recentResumeBook) }
                        .padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .width(50.dp)
                            .height(72.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(colors.surfaceContainer)
                    ) {
                        BookCoverArtwork(book = recentResumeBook, modifier = Modifier.fillMaxSize())
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        val timeLeft = estimateBookTimeLeftLabel(recentResumeBook, prog, measuredWpm)
                        val stateTag = when {
                            prog?.isFinished == true -> "FINISHED ✓"
                            recentResumeBook.mediaType == BookMediaType.AUDIOBOOK -> buildString {
                                append("CONTINUE LISTENING · CH. ${(prog?.chapterIndex ?: 0) + 1}")
                                if (timeLeft != null) append(" · $timeLeft")
                            }
                            else -> {
                                val pct = ((prog?.progressFraction ?: 0f) * 100f).roundToInt()
                                buildString {
                                    append(if (pct > 0) "CONTINUE READING · $pct%" else "ON YOUR DESK")
                                    if (timeLeft != null) append(" · $timeLeft")
                                }
                            }
                        }
                        Text(stateTag, style = typo.monoMicro.copy(fontSize = 12.sp), color = colors.primary)
                        Text(
                            text = recentResumeBook.title,
                            style = typo.ledgerTitle,
                            color = colors.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = recentResumeBook.author,
                            style = typo.body.copy(fontSize = 12.sp),
                            color = colors.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(colors.primary),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (recentResumeBook.mediaType == BookMediaType.AUDIOBOOK) {
                                Icons.Rounded.Headphones
                            } else {
                                Icons.AutoMirrored.Rounded.MenuBook
                            },
                            contentDescription = "Continue",
                            tint = colors.onPrimary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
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
                            .clip(CircleShape)
                            .background(colors.surfaceContainer)
                            .border(1.dp, colors.outlineVariant.copy(alpha = 0.5f), CircleShape)
                            .clickable { onOpenQuickTopic(topic.query, topic.filter) }
                            .padding(horizontal = 12.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(6.dp)
                                .clip(CircleShape)
                                .background(topic.tint)
                        )
                        Text(
                            text = topic.title,
                            style = typo.monoMicro,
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
                    actionLabel = "EXPLORE",
                    onActionClick = { onOpenCatalog(DostoyCatalogFilter.MODERN) }
                )
                if (isLoadingFeatured && modernBooks.isEmpty()) {
                    DostoyLoadingStrip("Gathering contemporary bestsellers & Open Library picks...")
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

        // LibriVox Audiobooks Shelf
        item(key = "dostoy_audiobooks_shelf") {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                DostoyShelfHeader(
                    eyebrow = "LIBRIVOX · SPOKEN WORD",
                    title = "Audiobooks",
                    actionLabel = "SEARCH",
                    onActionClick = { onOpenCatalog(DostoyCatalogFilter.AUDIOBOOK) }
                )
                if (isLoadingFeatured && featuredAudiobooks.isEmpty()) {
                    DostoyLoadingStrip("Cataloging LibriVox spoken editions...")
                } else {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 18.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        items(featuredAudiobooks, key = { "desk_ab_${it.id}" }) { book ->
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

        // Open E-Books Shelf
        item(key = "dostoy_ebooks_shelf") {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                DostoyShelfHeader(
                    eyebrow = "INTERNET ARCHIVE · EPUB & TEXT",
                    title = "Literary Editions",
                    actionLabel = "EXPLORE",
                    onActionClick = { onOpenCatalog(DostoyCatalogFilter.EBOOK) }
                )
                if (isLoadingFeatured && featuredEbooks.isEmpty()) {
                    DostoyLoadingStrip("Gathering public-domain EPUB editions...")
                } else {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 18.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        items(featuredEbooks, key = { "desk_eb_${it.id}" }) { book ->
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
private fun DostoyCatalogScreen(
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
    measuredWpm: Int = 220,
    onQueryChange: (String) -> Unit,
    onSelectFilter: (DostoyCatalogFilter) -> Unit,
    onSubmitSearch: () -> Unit,
    onSelectTopic: (String, DostoyCatalogFilter) -> Unit,
    onImportLocalBook: () -> Unit,
    onOpenBookDetail: (BookItem) -> Unit,
    onToggleSaveBook: (BookItem) -> Unit,
    onToggleOfflineBook: (BookItem) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalKissaColors.current
    val typo = LocalKissaTypography.current
    val trimmed = query.trim()

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.surface)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Catalog",
                style = typo.crateDisplay,
                color = colors.onSurface
            )
            Row(
                modifier = Modifier
                    .height(36.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(colors.surfaceContainer)
                    .clickable(onClick = onImportLocalBook)
                    .padding(horizontal = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.FileOpen,
                    contentDescription = "Import EPUB or TXT",
                    tint = colors.primary,
                    modifier = Modifier.size(16.dp)
                )
                Text("IMPORT EPUB/TXT", style = typo.monoBold, color = colors.onSurface)
            }
        }

        // Search input
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp)
                .heightIn(min = 48.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(colors.surfaceContainerLowest)
                .border(1.dp, colors.outlineVariant.copy(alpha = 0.7f), RoundedCornerShape(12.dp))
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Rounded.Search,
                contentDescription = null,
                tint = colors.primary,
                modifier = Modifier.size(19.dp)
            )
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
                    keyboardActions = KeyboardActions(onSearch = { onSubmitSearch() }),
                    modifier = Modifier.fillMaxWidth()
                )
            }
            if (trimmed.length >= 2) {
                Spacer(Modifier.width(6.dp))
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(colors.primary)
                        .clickable(onClick = onSubmitSearch)
                        .padding(horizontal = 9.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = "FIND",
                        style = typo.monoMicro.copy(fontWeight = FontWeight.Bold),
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

        Spacer(Modifier.height(10.dp))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 18.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            DostoyCatalogFilter.entries.forEach { tab ->
                val selected = tab == filter
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(if (selected) colors.primaryContainer else colors.surfaceContainer)
                        .border(
                            1.dp,
                            if (selected) colors.primary else colors.outlineVariant.copy(alpha = 0.55f),
                            CircleShape
                        )
                        .clickable { onSelectFilter(tab) }
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    Text(
                        text = tab.label.uppercase(),
                        style = typo.monoMicro.copy(
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal
                        ),
                        color = if (selected) colors.onPrimaryContainer else colors.onSurfaceVariant,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
        }

        Spacer(Modifier.height(8.dp))

        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 18.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (trimmed.isEmpty()) {
                if (filter == DostoyCatalogFilter.MODERN && modernBooks.isNotEmpty()) {
                    item {
                        Text(
                            text = "MODERN ESSENTIALS (${modernBooks.size})",
                            style = typo.monoMicro,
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
                    item {
                        Text(
                            text = "Subjects & Authors",
                            style = typo.editorialSubhead.copy(fontSize = 20.sp),
                            color = colors.onSurface
                        )
                    }
                    items(DOSTOY_TOPICS.chunked(2), key = { row -> row.joinToString("_") { it.title } }) { pair ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            pair.forEach { topic ->
                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(82.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(colors.surfaceContainerLow)
                                        .background(topic.tint.copy(alpha = 0.11f))
                                        .clickable { onSelectTopic(topic.query, topic.filter) }
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(7.dp)
                                                .clip(CircleShape)
                                                .background(topic.tint)
                                        )
                                        Text(topic.tag, style = typo.monoMicro, color = colors.onSurfaceVariant, maxLines = 1)
                                    }
                                    KissaLedgerDivider()
                                    Text(
                                        text = topic.title,
                                        style = typo.ledgerTitle,
                                        color = colors.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            if (pair.size == 1) Spacer(Modifier.weight(1f))
                        }
                    }
                }
            } else if (isSearching) {
                item {
                    DostoyLoadingStrip("Querying Archive & Open Library for \"$trimmed\"...")
                }
            } else if (results.isEmpty() && modernResults.isEmpty()) {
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
                            text = "No Archive or Open Library editions matched \"$trimmed\".",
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
                            Text("RETRY SEARCH", style = typo.monoBold, color = colors.onPrimary)
                        }
                    }
                }
            } else {
                if (results.isNotEmpty()) {
                    item {
                        Text(
                            text = if (filter == DostoyCatalogFilter.AUDIOBOOK) {
                                "ARCHIVE EDITIONS (${results.size})"
                            } else {
                                "PLAYABLE & READABLE (${results.size})"
                            },
                            style = typo.monoMicro,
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
                            style = typo.monoMicro,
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
            }
        }
    }
}

@Composable
private fun DostoyShelfScreen(
    savedBooks: List<BookItem>,
    bookProgressMap: Map<String, BookProgress>,
    offlineBookIds: Set<String>,
    downloadingBookIds: Set<String>,
    measuredWpm: Int = 220,
    onImportLocalBook: () -> Unit,
    onBrowseCatalog: () -> Unit,
    onOpenBookDetail: (BookItem) -> Unit,
    onToggleSaveBook: (BookItem) -> Unit,
    onToggleOfflineBook: (BookItem) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalKissaColors.current
    val typo = LocalKissaTypography.current
    var filter by remember { mutableStateOf(ShelfFilter.ALL) }

    val filtered = remember(savedBooks, filter, bookProgressMap) {
        when (filter) {
            ShelfFilter.ALL -> savedBooks
            ShelfFilter.READING -> savedBooks.filter { (bookProgressMap[it.id]?.progressFraction ?: 0f) > 0.01f }
            ShelfFilter.AUDIOBOOK -> savedBooks.filter { it.mediaType == BookMediaType.AUDIOBOOK }
            ShelfFilter.EBOOK -> savedBooks.filter { it.mediaType == BookMediaType.EBOOK }
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.surface)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "The Shelf",
                style = typo.crateDisplay,
                color = colors.onSurface
            )
            KissaHeaderIconButton(
                icon = Icons.Outlined.FileOpen,
                contentDescription = "Import EPUB or TXT books",
                onClick = onImportLocalBook
            )
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 18.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            ShelfFilter.entries.forEach { tab ->
                val selected = tab == filter
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(if (selected) colors.primaryContainer else colors.surfaceContainer)
                        .border(
                            1.dp,
                            if (selected) colors.primary else colors.outlineVariant.copy(alpha = 0.55f),
                            CircleShape
                        )
                        .clickable { filter = tab }
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    Text(
                        text = tab.label.uppercase(),
                        style = typo.monoMicro.copy(fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal),
                        color = if (selected) colors.onPrimaryContainer else colors.onSurfaceVariant,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
        }

        Spacer(Modifier.height(8.dp))

        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 18.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (filtered.isEmpty()) {
                item {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(colors.surfaceContainerLow)
                            .border(1.dp, colors.outlineVariant.copy(alpha = 0.45f), RoundedCornerShape(12.dp))
                            .padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = "Your shelf is empty",
                            style = typo.editorialSubhead,
                            color = colors.onSurface
                        )
                        Text(
                            text = "Bookmark classic audiobooks and EPUB editions from Internet Archive, or import a local .epub / .txt file.",
                            style = typo.body,
                            color = colors.onSurfaceVariant
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(colors.primary)
                                    .clickable(onClick = onBrowseCatalog)
                                    .padding(horizontal = 12.dp, vertical = 8.dp)
                            ) {
                                Text("OPEN CATALOG", style = typo.monoBold, color = colors.onPrimary)
                            }
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(colors.surfaceContainerHigh)
                                    .clickable(onClick = onImportLocalBook)
                                    .padding(horizontal = 12.dp, vertical = 8.dp)
                            ) {
                                Text("IMPORT FILE", style = typo.monoBold, color = colors.onSurface)
                            }
                        }
                    }
                }
            } else {
                items(filtered, key = { "sh_${it.id}" }) { book ->
                    DostoyBookLedgerRow(
                        book = book,
                        progress = bookProgressMap[book.id],
                        isSaved = true,
                        isOffline = book.id in offlineBookIds,
                        isDownloading = book.id in downloadingBookIds,
                        measuredWpm = measuredWpm,
                        onOpenDetail = { onOpenBookDetail(book) },
                        onToggleSave = { onToggleSaveBook(book) },
                        onToggleOffline = { onToggleOfflineBook(book) }
                    )
                }
            }
        }
    }
}

@Composable
private fun DostoyStudyScreen(
    surfaceMode: SurfaceMode,
    readerTheme: ReaderSurfaceTheme,
    readerFontSizeSp: Int,
    audiobookSpeed: Float,
    sleepTimerOption: SleepTimerOption,
    sleepRemainingSec: Int?,
    cachedBooksBytes: Long,
    savedBookCount: Int,
    measuredWpm: Int = 220,
    dailyReadingStats: List<DailyReadingStat> = emptyList(),
    onSelectSurfaceMode: (SurfaceMode) -> Unit,
    onSelectReaderTheme: (ReaderSurfaceTheme) -> Unit,
    onChangeReaderFontSize: (Int) -> Unit,
    onSelectAudiobookSpeed: (Float) -> Unit,
    onSelectSleepTimer: (SleepTimerOption) -> Unit,
    onClearBookCache: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalKissaColors.current
    val typo = LocalKissaTypography.current

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(colors.surface),
        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Column {
                Text("Reader Study", style = typo.crateDisplay, color = colors.onSurface)
                Text(
                    text = "$savedBookCount EDITIONS · TYPESETTING & AUDIOBOOK DESK",
                    style = typo.monoMicro,
                    color = colors.onSurfaceVariant
                )
            }
        }

        // Daily Reading Log & Measured Pace
        item {
            val summary = remember(dailyReadingStats) { summarizeDailyReading(dailyReadingStats) }
            val maxSec = remember(summary) { (summary.recentDays.maxOfOrNull { it.seconds } ?: 0L).coerceAtLeast(60L) }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(colors.surfaceContainerLow)
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("READING LOG", style = typo.monoBold.copy(fontSize = 12.sp), color = colors.onSurface)
                    Text("PACE · $measuredWpm WPM", style = typo.monoMicro.copy(fontSize = 12.sp), color = colors.primary)
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    listOf(
                        "TODAY" to "${summary.todayMinutes} min",
                        "LAST 7 DAYS" to "${summary.sevenDayMinutes} min",
                        "ALL TIME" to "${summary.totalMinutes} min"
                    ).forEach { (label, value) ->
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(8.dp))
                                .background(colors.surfaceContainer)
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(label, style = typo.monoMicro.copy(fontSize = 12.sp), color = colors.outline)
                            Text(value, style = typo.monoBold.copy(fontSize = 12.sp), color = colors.onSurface)
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.Bottom
                ) {
                    summary.recentDays.forEach { day ->
                        val frac = (day.seconds.toFloat() / maxSec.toFloat()).coerceIn(0f, 1f)
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .semantics(mergeDescendants = true) {
                                    contentDescription = "${day.dayShort}: ${day.minutes} minutes read"
                                },
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(34.dp)
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(colors.surfaceContainer),
                                contentAlignment = Alignment.BottomCenter
                            ) {
                                if (day.seconds > 0L) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height((6f + 28f * frac).dp)
                                            .background(colors.primary)
                                    )
                                }
                            }
                            Text(
                                text = day.dayShort,
                                style = typo.monoMicro.copy(fontSize = 12.sp),
                                color = colors.onSurfaceVariant,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }

        // Typography & Reader Paper Theme
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(colors.surfaceContainerLow)
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("BOOK TYPOGRAPHY", style = typo.monoBold, color = colors.onSurface)
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(colors.surfaceContainer)
                                .clickable { onChangeReaderFontSize((readerFontSizeSp - 1).coerceIn(14, 24)) },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Rounded.Remove, contentDescription = "Smaller type", tint = colors.onSurface, modifier = Modifier.size(16.dp))
                        }
                        Text("${readerFontSizeSp}sp", style = typo.monoBold, color = colors.primary)
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(colors.surfaceContainer)
                                .clickable { onChangeReaderFontSize((readerFontSizeSp + 1).coerceIn(14, 24)) },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = "Larger type", tint = colors.onSurface, modifier = Modifier.size(16.dp))
                        }
                    }
                }

                // Live specimen block
                Text(
                    text = "“Man is a mystery. It needs to be unravelled, and if you spend your whole life unravelling it, don't say you've wasted time.”",
                    fontFamily = NewsreaderFamily,
                    fontSize = readerFontSizeSp.sp,
                    lineHeight = (readerFontSizeSp * 1.48f).sp,
                    color = colors.onSurface
                )

                Text("READER PAGE FINISH", style = typo.monoMicro, color = colors.outline)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ReaderSurfaceTheme.entries.forEach { theme ->
                        val selected = theme == readerTheme
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (selected) colors.primary else colors.surfaceContainer)
                                .clickable { onSelectReaderTheme(theme) }
                                .padding(vertical = 9.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = theme.label.uppercase(),
                                style = typo.monoBold,
                                color = if (selected) colors.onPrimary else colors.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }

        // Audiobook Speed & Sleep Timer
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(colors.surfaceContainerLow)
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("NARRATION SPEED", style = typo.monoBold, color = colors.onSurface)
                    Text("${audiobookSpeed}×", style = typo.monoBold, color = colors.primary)
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    AUDIOBOOK_SPEED_OPTIONS.forEach { sp ->
                        val selected = kotlin.math.abs(audiobookSpeed - sp) < 0.03f
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (selected) colors.primary else colors.surfaceContainer)
                                .clickable { onSelectAudiobookSpeed(sp) }
                                .padding(vertical = 8.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "${sp}×",
                                style = typo.monoMicro.copy(fontWeight = FontWeight.Bold),
                                color = if (selected) colors.onPrimary else colors.onSurfaceVariant
                            )
                        }
                    }
                }

                KissaLedgerDivider()

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("SLEEP TIMER", style = typo.monoBold, color = colors.onSurface)
                    val remainingLabel = when {
                        sleepRemainingSec != null && sleepRemainingSec > 0 ->
                            "${sleepRemainingSec / 60}:${(sleepRemainingSec % 60).toString().padStart(2, '0')}"
                        else -> sleepTimerOption.label.uppercase()
                    }
                    Text(remainingLabel, style = typo.monoMicro, color = colors.primary)
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    SleepTimerOption.entries.forEach { opt ->
                        val selected = opt == sleepTimerOption
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (selected) colors.primary else colors.surfaceContainer)
                                .clickable { onSelectSleepTimer(opt) }
                                .padding(horizontal = 12.dp, vertical = 8.dp)
                        ) {
                            Text(
                                text = opt.label.uppercase(),
                                style = typo.monoBold,
                                color = if (selected) colors.onPrimary else colors.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }

        // App Surface & Offline Book Cache
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(colors.surfaceContainerLow)
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("APP SURFACE FINISH", style = typo.monoBold, color = colors.onSurface)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    SurfaceMode.entries.forEach { mode ->
                        val selected = mode == surfaceMode
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (selected) colors.primary else colors.surfaceContainer)
                                .clickable { onSelectSurfaceMode(mode) }
                                .padding(vertical = 9.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = mode.label,
                                style = typo.monoBold,
                                color = if (selected) colors.onPrimary else colors.onSurfaceVariant
                            )
                        }
                    }
                }

                KissaLedgerDivider()

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text("OFFLINE BOOKS & CHAPTERS", style = typo.monoBold, color = colors.onSurface)
                        val mb = cachedBooksBytes / (1024f * 1024f)
                        Text(
                            text = String.format(java.util.Locale.US, "%.1f MB cached locally", mb),
                            style = typo.body.copy(fontSize = 12.sp),
                            color = colors.onSurfaceVariant
                        )
                    }
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(colors.surfaceContainer)
                            .clickable(onClick = onClearBookCache)
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(Icons.Outlined.DeleteOutline, contentDescription = "Clear cache", tint = colors.error, modifier = Modifier.size(16.dp))
                        Text("CLEAR", style = typo.monoBold, color = colors.error)
                    }
                }
            }
        }
    }
}

@Composable
private fun DostoyShelfHeader(
    eyebrow: String,
    title: String,
    actionLabel: String,
    onActionClick: () -> Unit
) {
    val colors = LocalKissaColors.current
    val typo = LocalKissaTypography.current

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 18.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Bottom
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(text = eyebrow, style = typo.monoMicro, color = colors.outline)
            Text(
                text = title,
                style = typo.editorialSubhead.copy(fontSize = 20.sp),
                color = colors.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(8.dp))
                .clickable(onClick = onActionClick)
                .padding(horizontal = 6.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(text = actionLabel, style = typo.monoBold, color = colors.primary)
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
private fun DostoyLoadingStrip(message: String) {
    val colors = LocalKissaColors.current
    val typo = LocalKissaTypography.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 18.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(colors.surfaceContainerLow)
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        CircularProgressIndicator(
            color = colors.primary,
            strokeWidth = 2.dp,
            modifier = Modifier.size(16.dp)
        )
        Text(text = message, style = typo.body, color = colors.onSurfaceVariant)
    }
}

private fun List<BookItem>.hydrateWith(savedById: Map<String, BookItem>): List<BookItem> = map { book ->
    val saved = savedById[book.id]
    if (saved != null && (!saved.localFilePath.isNullOrBlank() || saved.chapters.isNotEmpty())) saved else book
}
