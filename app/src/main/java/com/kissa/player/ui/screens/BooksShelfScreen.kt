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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.FileOpen
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kissa.player.data.model.BookItem
import com.kissa.player.data.model.BookProgress
import com.kissa.player.data.model.BookShelfSort
import com.kissa.player.data.model.LibraryOrganization
import com.kissa.player.data.model.ShelfFilter
import com.kissa.player.ui.components.kissaTactilePress
import com.kissa.player.ui.theme.LocalKissaColors
import com.kissa.player.ui.theme.LocalKissaTypography

@Composable
internal fun DostoyShelfScreen(
    savedBooks: List<BookItem>,
    bookProgressMap: Map<String, BookProgress>,
    offlineBookIds: Set<String>,
    downloadingBookIds: Set<String>,
    onImportLocalBook: () -> Unit,
    onBrowseCatalog: () -> Unit,
    onOpenBookDetail: (BookItem) -> Unit,
    onToggleSaveBook: (BookItem) -> Unit,
    onToggleOfflineBook: (BookItem) -> Unit,
    modifier: Modifier = Modifier,
    measuredWpm: Int = 220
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
                    text = "Library",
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
                    .kissaTactilePress(pressedScale = 0.95f)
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

