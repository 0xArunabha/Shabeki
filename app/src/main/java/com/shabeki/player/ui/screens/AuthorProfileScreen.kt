package com.shabeki.player.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.shabeki.player.data.model.AuthorProfileState
import com.shabeki.player.data.model.BookItem
import com.shabeki.player.data.model.BookMediaType
import com.shabeki.player.ui.components.PrintedButton
import com.shabeki.player.ui.components.ShabekiBusy
import com.shabeki.player.ui.components.ShabekiIcons
import com.shabeki.player.ui.components.ShabekiLedgerDivider
import com.shabeki.player.ui.components.glidingRow
import com.shabeki.player.ui.components.pageEntrance
import com.shabeki.player.ui.components.rememberPageEntrance
import com.shabeki.player.ui.components.roomSurface
import com.shabeki.player.ui.components.stableRowKeys
import com.shabeki.player.ui.theme.LocalShabekiColors
import com.shabeki.player.ui.theme.LocalShabekiTypography
import com.shabeki.player.ui.theme.NewsreaderFamily
import com.shabeki.player.ui.theme.forScript
import com.shabeki.player.ui.theme.stylizeScriptText

private val AuthorCoverShape = RoundedCornerShape(topStart = 1.dp, bottomStart = 1.dp, topEnd = 3.dp, bottomEnd = 3.dp)

/** Full-screen author profile overlay showing saved library works, e-books, and audiobooks. */
@Composable
fun AuthorProfileScreen(
    state: AuthorProfileState,
    onOpenBook: (BookItem) -> Unit,
    onRetry: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalShabekiColors.current
    val typo = LocalShabekiTypography.current
    val hasOnlineBooks = state.ebooks.isNotEmpty() || state.audiobooks.isNotEmpty()
    val hasAnyBooks = state.localBooks.isNotEmpty() || hasOnlineBooks
    val countLine = remember(state.localBooks, state.ebooks, state.audiobooks) {
        buildAuthorCountLine(state.localBooks, state.ebooks, state.audiobooks)
    }
    val entrance = rememberPageEntrance()
    val ebookRowKeys = remember(state.ebooks) { stableRowKeys("author_eb_", state.ebooks.map { it.id }) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .roomSurface()
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        // Top navigation bar with back action, subtle label, and inline busy indicator
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(role = Role.Button, onClickLabel = "Go back", onClick = onBack)
                    .padding(horizontal = 6.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = ShabekiIcons.ArrowBack,
                    contentDescription = "Back",
                    tint = colors.onSurface,
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    text = "Author",
                    style = typo.uiMicro,
                    color = colors.outline
                )
            }

            if (state.isLoading) {
                Row(
                    modifier = Modifier.padding(end = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ShabekiBusy(
                        color = colors.primary,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = "Loading…",
                        style = typo.body.copy(fontSize = 12.sp),
                        color = colors.onSurfaceVariant
                    )
                }
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .pageEntrance(entrance, 0)
                .padding(start = 20.dp, end = 20.dp, bottom = 14.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = stylizeScriptText(state.authorName, useSerif = true),
                style = typo.crateDisplay.copy(
                    fontFamily = NewsreaderFamily,
                    fontSize = 28.sp,
                    lineHeight = 33.sp
                ).forScript(state.authorName, useSerif = true),
                color = colors.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            if (countLine.isNotBlank()) {
                Text(
                    text = countLine,
                    style = typo.body.copy(fontSize = 13.sp),
                    color = colors.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        ShabekiLedgerDivider()

        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentPadding = PaddingValues(top = 18.dp, bottom = 28.dp)
        ) {
            if (state.localBooks.isNotEmpty()) {
                item(key = "author_hdr_library") {
                    AuthorSectionHeader(
                        title = "In your library",
                        count = state.localBooks.size,
                        modifier = glidingRow()
                            .pageEntrance(entrance, 1)
                    )
                }
                item(key = "author_shelf_library") {
                    // The shelf deals its own covers in; the item only glides when the page above changes.
                    Column(modifier = glidingRow()) {
                        DeskLabeledCoverShelf(
                            books = state.localBooks,
                            keyPrefix = "author_lib",
                            onOpenBook = onOpenBook
                        )
                        Spacer(Modifier.height(22.dp))
                    }
                }
            }

            if (state.errorMessage != null && !hasOnlineBooks) {
                item(key = "author_error_banner") {
                    Column(modifier = glidingRow()) {
                        AuthorErrorBanner(
                            message = state.errorMessage,
                            onRetry = onRetry,
                            modifier = Modifier.padding(horizontal = 20.dp)
                        )
                        Spacer(Modifier.height(20.dp))
                    }
                }
            }

            if (state.ebooks.isNotEmpty()) {
                item(key = "author_hdr_ebooks") {
                    AuthorSectionHeader(
                        title = "E-books",
                        count = state.ebooks.size,
                        modifier = glidingRow()
                            .pageEntrance(entrance, 2)
                    )
                }
                itemsIndexed(
                    items = state.ebooks,
                    key = { idx, _ -> ebookRowKeys[idx] },
                    contentType = { _, _ -> "author_ebook_row" }
                ) { idx, book ->
                    Box(
                        modifier = glidingRow()
                            .pageEntrance(entrance, 3 + idx)
                    ) {
                        AuthorEbookRow(
                            book = book,
                            showDivider = idx < state.ebooks.lastIndex,
                            onClick = { onOpenBook(book) }
                        )
                    }
                }
                item(key = "author_gap_after_ebooks") {
                    Spacer(glidingRow().height(22.dp))
                }
            }

            if (state.audiobooks.isNotEmpty()) {
                item(key = "author_hdr_audiobooks") {
                    AuthorSectionHeader(
                        title = "Audiobooks",
                        count = state.audiobooks.size,
                        modifier = glidingRow()
                            .pageEntrance(entrance, 4)
                    )
                }
                item(key = "author_shelf_audiobooks") {
                    Column(modifier = glidingRow()) {
                        DeskAudiobookPlatesShelf(
                            books = state.audiobooks,
                            keyPrefix = "author_ab",
                            onOpenBook = onOpenBook
                        )
                        Spacer(Modifier.height(16.dp))
                    }
                }
            }

            if (state.isLoading && !hasAnyBooks) {
                item(key = "author_loading_empty") {
                    Row(
                        modifier = glidingRow()
                            .pageEntrance(entrance, 1)
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 32.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        ShabekiBusy(
                            color = colors.primary,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(10.dp))
                        Text(
                            text = "Finding books…",
                            style = typo.body,
                            color = colors.onSurfaceVariant
                        )
                    }
                }
            }

            if (!state.isLoading && state.errorMessage == null && !hasAnyBooks) {
                item(key = "author_empty") {
                    AuthorEmptyState(
                        onRetry = onRetry,
                        modifier = glidingRow()
                            .fillMaxWidth()
                            .padding(horizontal = 28.dp, vertical = 48.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun AuthorSectionHeader(
    title: String,
    count: Int,
    modifier: Modifier = Modifier
) {
    val colors = LocalShabekiColors.current
    val typo = LocalShabekiTypography.current

    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(start = 20.dp, end = 20.dp, bottom = 10.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Bottom
    ) {
        Text(
            text = stylizeScriptText(title, useSerif = true),
            style = typo.trackHeadline.copy(
                fontFamily = NewsreaderFamily,
                fontWeight = FontWeight.Medium,
                fontSize = 20.sp,
                lineHeight = 24.sp
            ).forScript(title, useSerif = true),
            color = colors.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        Text(
            text = count.toString(),
            style = typo.monoMicro,
            color = colors.outline,
            maxLines = 1
        )
    }
}

@Composable
private fun AuthorEbookRow(
    book: BookItem,
    showDivider: Boolean,
    onClick: () -> Unit
) {
    val colors = LocalShabekiColors.current
    val typo = LocalShabekiTypography.current
    val metaLine = remember(book.yearLabel, book.language) {
        listOfNotNull(
            book.yearLabel.takeIf { it.isNotBlank() },
            book.language.takeIf { it.isNotBlank() }
        ).joinToString(", ")
    }
    val sourceLine = remember(book.sourceName, book.isPreviewOnly) {
        when {
            book.isPreviewOnly && book.sourceName.isNotBlank() -> "${book.sourceName}, preview only"
            book.isPreviewOnly -> "Preview only"
            else -> book.sourceName
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(role = Role.Button, onClickLabel = "Open ${book.title}", onClick = onClick)
                .padding(vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(width = 46.dp, height = 68.dp)
                    .clip(AuthorCoverShape)
                    .background(colors.surfaceContainer)
                    .border(0.75.dp, colors.outlineVariant.copy(alpha = 0.45f), AuthorCoverShape)
            ) {
                BookCoverArtwork(book = book, modifier = Modifier.fillMaxSize())
                SpineCrease(
                    Modifier
                        .fillMaxHeight()
                        .width(3.dp)
                )
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = stylizeScriptText(book.title, useSerif = true),
                    style = typo.editorialSubhead.copy(
                        fontFamily = NewsreaderFamily,
                        fontSize = 16.sp,
                        lineHeight = 20.sp
                    ).forScript(book.title, useSerif = true),
                    color = colors.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                if (metaLine.isNotBlank()) {
                    Text(
                        text = metaLine,
                        style = typo.body.copy(fontSize = 12.5.sp),
                        color = colors.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (sourceLine.isNotBlank()) {
                    Text(
                        text = sourceLine,
                        style = typo.monoMicro,
                        color = colors.outline,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Icon(
                imageVector = ShabekiIcons.ChevronRight,
                contentDescription = null,
                tint = colors.outline,
                modifier = Modifier.size(16.dp)
            )
        }
        if (showDivider) {
            ShabekiLedgerDivider()
        }
    }
}

@Composable
private fun AuthorErrorBanner(
    message: String,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalShabekiColors.current
    val typo = LocalShabekiTypography.current

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(colors.surfaceContainerLow)
            .border(0.75.dp, colors.outlineVariant.copy(alpha = 0.6f), RoundedCornerShape(10.dp))
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = ShabekiIcons.Info,
                contentDescription = null,
                tint = colors.primary,
                modifier = Modifier.size(18.dp)
            )
            Text(
                text = message,
                style = typo.body.copy(fontSize = 13.sp),
                color = colors.onSurfaceVariant,
                modifier = Modifier.weight(1f)
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End
        ) {
            PrintedButton(
                onClick = onRetry,
                contentColor = colors.primary
            ) {
                Text("Try again")
            }
        }
    }
}

@Composable
private fun AuthorEmptyState(
    onRetry: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalShabekiColors.current
    val typo = LocalShabekiTypography.current

    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Icon(
            imageVector = ShabekiIcons.MenuBook,
            contentDescription = null,
            tint = colors.outline,
            modifier = Modifier.size(28.dp)
        )
        Text(
            text = "No books found",
            style = typo.editorialSubhead,
            color = colors.onSurface,
            textAlign = TextAlign.Center
        )
        Text(
            text = "Check your connection or try searching again.",
            style = typo.body,
            color = colors.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(4.dp))
        PrintedButton(
            onClick = onRetry,
            contentColor = colors.primary
        ) {
            Text("Try again")
        }
    }
}

private fun buildAuthorCountLine(
    localBooks: List<BookItem>,
    ebooks: List<BookItem>,
    audiobooks: List<BookItem>
): String {
    val unique = (localBooks + ebooks + audiobooks).distinctBy { it.id }
    val bookCount = unique.count { it.mediaType == BookMediaType.EBOOK }
    val audioCount = unique.count { it.mediaType == BookMediaType.AUDIOBOOK }
    return listOfNotNull(
        if (bookCount > 0) "$bookCount ${if (bookCount == 1) "book" else "books"}" else null,
        if (audioCount > 0) "$audioCount ${if (audioCount == 1) "audiobook" else "audiobooks"}" else null
    ).joinToString(", ")
}
