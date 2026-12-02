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
import androidx.compose.material.icons.outlined.FileOpen
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.semantics.Role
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
import com.kissa.player.data.model.BookShelfSort
import com.kissa.player.data.model.DostoyCatalogFilter
import com.kissa.player.data.model.DostoyDestination
import com.kissa.player.data.model.LibraryOrganization
import com.kissa.player.data.model.ShelfFilter
import com.kissa.player.ui.components.KissaLedgerDivider
import com.kissa.player.ui.theme.LocalKissaColors
import com.kissa.player.ui.theme.LocalKissaTypography
import com.kissa.player.ui.theme.forScript
import com.kissa.player.ui.theme.stylizeScriptText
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
    measuredWpm: Int = 220,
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
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = "Desk",
                        style = typo.crateDisplay,
                        color = colors.onSurface
                    )
                    Text(
                        text = "Continue reading & curated picks",
                        style = typo.body,
                        color = colors.onSurfaceVariant
                    )
                }
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(colors.surfaceContainerHigh)
                        .border(1.dp, colors.outlineVariant.copy(alpha = 0.5f), RoundedCornerShape(8.dp))
                        .clickable(role = Role.Button, onClickLabel = "Import EPUB or TXT books") { onImportLocalBook() }
                        .padding(horizontal = 11.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.FileOpen,
                        contentDescription = null,
                        tint = colors.primary,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = "+ Import",
                        style = typo.bodyMedium.copy(fontSize = 12.sp, fontWeight = FontWeight.SemiBold),
                        color = colors.onSurface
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
                        Text(stateTag, style = typo.uiMicro, color = colors.primary)
                        Text(
                            text = stylizeScriptText(recentResumeBook.title),
                            style = typo.ledgerTitle.forScript(recentResumeBook.title),
                            color = colors.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = stylizeScriptText(recentResumeBook.author),
                            style = typo.body.copy(fontSize = 12.sp).forScript(recentResumeBook.author),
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
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = "Catalog",
                style = typo.crateDisplay,
                color = colors.onSurface
            )
            Text(
                text = "Find e-books, audiobooks & modern titles",
                style = typo.body,
                color = colors.onSurfaceVariant
            )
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
                        style = typo.uiMicro.copy(
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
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
                                        Text(topic.tag, style = typo.uiMicro, color = colors.onSurfaceVariant, maxLines = 1)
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
                            Text("RETRY SEARCH", style = typo.uiMicro, color = colors.onPrimary)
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
    var sort by remember { mutableStateOf(BookShelfSort.RECENT) }
    var showSortMenu by remember { mutableStateOf(false) }

    val filtered = remember(savedBooks, filter, sort, bookProgressMap, measuredWpm) {
        LibraryOrganization.filterAndSortBooks(
            savedBooks = savedBooks,
            progressMap = bookProgressMap,
            filter = filter,
            sort = sort,
            measuredWpm = measuredWpm
        )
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
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = "Shelf",
                    style = typo.crateDisplay,
                    color = colors.onSurface
                )
                Text(
                    text = "Offline books & reading progress",
                    style = typo.body,
                    color = colors.onSurfaceVariant
                )
            }
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(colors.primary)
                    .clickable(role = Role.Button, onClickLabel = "Import EPUB or TXT books") { onImportLocalBook() }
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.FileOpen,
                    contentDescription = null,
                    tint = colors.onPrimary,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = "+ Import",
                    style = typo.bodyMedium.copy(fontSize = 12.sp, fontWeight = FontWeight.SemiBold),
                    color = colors.onPrimary,
                    maxLines = 1,
                    softWrap = false
                )
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                ShelfFilter.entries.forEach { tab ->
                    val selected = tab == filter
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(if (selected) colors.primary else colors.surfaceContainer)
                            .border(
                                1.dp,
                                if (selected) colors.primary else colors.outlineVariant.copy(alpha = 0.55f),
                                CircleShape
                            )
                            .clickable(role = Role.Tab, onClickLabel = "Filter ${tab.label}") { filter = tab }
                            .padding(horizontal = 11.dp, vertical = 6.dp)
                    ) {
                        Text(
                            text = tab.label,
                            style = typo.bodyMedium.copy(
                                fontSize = 12.sp,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
                            ),
                            color = if (selected) colors.onPrimary else colors.onSurfaceVariant,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }

            Spacer(Modifier.width(8.dp))

            Box {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(colors.surfaceContainerHigh)
                        .border(1.dp, colors.outlineVariant.copy(alpha = 0.5f), RoundedCornerShape(8.dp))
                        .clickable(role = Role.Button, onClickLabel = "Open shelf sort menu") {
                            showSortMenu = true
                        }
                        .padding(horizontal = 10.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (sort == BookShelfSort.RECENT) "Sort ▾" else "${sort.label} ▾",
                        style = typo.bodyMedium.copy(fontSize = 12.sp, fontWeight = FontWeight.SemiBold),
                        color = colors.onSurface,
                        maxLines = 1,
                        softWrap = false
                    )
                }

                DropdownMenu(
                    expanded = showSortMenu,
                    onDismissRequest = { showSortMenu = false },
                    containerColor = colors.surfaceContainerLow
                ) {
                    Text(
                        text = "SORT SHELF BY",
                        style = typo.uiMicro,
                        color = colors.outline,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 4.dp)
                    )
                    BookShelfSort.entries.forEach { sortOpt ->
                        val active = sortOpt == sort
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = sortOpt.label,
                                    style = typo.body,
                                    color = if (active) colors.primary else colors.onSurface
                                )
                            },
                            trailingIcon = if (active) {
                                { Icon(Icons.Rounded.Check, contentDescription = null, tint = colors.primary, modifier = Modifier.size(16.dp)) }
                            } else null,
                            onClick = {
                                sort = sortOpt
                                showSortMenu = false
                            }
                        )
                    }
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
                                Text("OPEN CATALOG", style = typo.uiMicro, color = colors.onPrimary)
                            }
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(colors.surfaceContainerHigh)
                                    .clickable(onClick = onImportLocalBook)
                                    .padding(horizontal = 12.dp, vertical = 8.dp)
                            ) {
                                Text("IMPORT FILE", style = typo.uiMicro, color = colors.onSurface)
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
                if (savedBooks.size <= 3) {
                    item(key = "shelf_import_tip") {
                        Text(
                            text = "Tip: Open any .epub or .txt from Files, WhatsApp, or Chrome using Open with Shabeki.",
                            style = typo.body.copy(fontSize = 12.sp),
                            color = colors.onSurfaceVariant,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 6.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(colors.surfaceContainerLow)
                                .padding(12.dp)
                        )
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
            Text(text = eyebrow, style = typo.uiMicro, color = colors.outline)
            Text(
                text = stylizeScriptText(title, useSerif = true),
                style = typo.editorialSubhead.copy(fontSize = 20.sp).forScript(title, useSerif = true),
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
            Text(text = actionLabel, style = typo.uiMicro, color = colors.primary)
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
