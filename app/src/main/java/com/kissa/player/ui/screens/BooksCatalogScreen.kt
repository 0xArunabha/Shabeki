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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kissa.player.data.model.BookItem
import com.kissa.player.data.model.BookProgress
import com.kissa.player.data.model.DostoyCatalogFilter
import com.kissa.player.ui.components.KissaLedgerDivider
import com.kissa.player.ui.theme.LocalKissaColors
import com.kissa.player.ui.theme.LocalKissaTypography

@Composable
internal fun DostoyCatalogScreen(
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

