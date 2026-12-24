package com.shabeki.player.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.shabeki.player.data.model.BookItem
import com.shabeki.player.data.model.BookShelf
import com.shabeki.player.ui.components.LedgerTextField
import com.shabeki.player.ui.components.PaperDialog
import com.shabeki.player.ui.components.PrintedButton
import com.shabeki.player.ui.components.ShabekiIcons
import com.shabeki.player.ui.components.ShabekiLedgerDivider
import com.shabeki.player.ui.components.glidingRow
import com.shabeki.player.ui.components.pageEntrance
import com.shabeki.player.ui.components.rememberPageEntrance
import com.shabeki.player.ui.components.roomSurface
import com.shabeki.player.ui.components.shabekiTactilePress
import com.shabeki.player.ui.theme.LocalShabekiColors
import com.shabeki.player.ui.theme.LocalShabekiTypography
import com.shabeki.player.ui.theme.forScript
import com.shabeki.player.ui.theme.stylizeScriptText

private fun bookCountLabel(count: Int): String = if (count == 1) "1 book" else "$count books"

/**
 * Full-screen overlay showing a custom reading shelf with its cover collage, note, edit and
 * delete actions, and ordered list of books.
 */
@Composable
fun BookShelfDetailPage(
    shelf: BookShelf,
    onBack: () -> Unit,
    onOpenBook: (BookItem) -> Unit,
    onRenameShelf: (name: String, note: String) -> Unit,
    onDeleteShelf: () -> Unit,
    onRemoveBook: (bookId: String) -> Unit,
    onMoveBook: (fromIndex: Int, toIndex: Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalShabekiColors.current
    val typo = LocalShabekiTypography.current
    var showEditDialog by remember { mutableStateOf(false) }
    var showDeleteDialog by remember { mutableStateOf(false) }

    BackHandler(onBack = onBack)

    if (showEditDialog) {
        BookShelfEditDialog(
            initialName = shelf.name,
            initialNote = shelf.note,
            onDismiss = { showEditDialog = false },
            onSave = { name, note ->
                onRenameShelf(name.trim(), note.trim())
                showEditDialog = false
            }
        )
    }

    if (showDeleteDialog) {
        PaperDialog(
            onDismissRequest = { showDeleteDialog = false },
            title = { Text("Delete this shelf?", style = typo.editorialSubhead, color = colors.onSurface) },
            text = {
                Text(
                    text = "Books stay saved in your library. Only this shelf is removed.",
                    style = typo.body.copy(fontSize = 13.sp),
                    color = colors.onSurfaceVariant
                )
            },
            confirmButton = {
                PrintedButton(
                    onClick = {
                        showDeleteDialog = false
                        onDeleteShelf()
                    }
                ) {
                    Text(
                        text = "Delete",
                        style = typo.bodyMedium.copy(fontSize = 13.sp, fontWeight = FontWeight.SemiBold),
                        color = colors.error
                    )
                }
            },
            dismissButton = {
                PrintedButton(onClick = { showDeleteDialog = false }) {
                    Text("Cancel", style = typo.bodyMedium.copy(fontSize = 13.sp), color = colors.onSurfaceVariant)
                }
            }
        )
    }

    val entrance = rememberPageEntrance()

    Column(
        modifier = modifier
            .fillMaxSize()
            .roomSurface()
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(role = Role.Button, onClickLabel = "Go back", onClick = onBack)
                    .padding(horizontal = 6.dp, vertical = 6.dp),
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
                    text = "Shelf",
                    style = typo.bodyMedium.copy(fontSize = 15.sp, fontWeight = FontWeight.SemiBold),
                    color = colors.onSurface
                )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(colors.surfaceContainer)
                        .clickable(role = Role.Button, onClickLabel = "Edit shelf") { showEditDialog = true },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = ShabekiIcons.Edit,
                        contentDescription = "Edit shelf",
                        tint = colors.onSurface,
                        modifier = Modifier.size(18.dp)
                    )
                }
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(colors.surfaceContainer)
                        .clickable(role = Role.Button, onClickLabel = "Delete shelf") { showDeleteDialog = true },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = ShabekiIcons.DeleteOutline,
                        contentDescription = "Delete shelf",
                        tint = colors.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
        ShabekiLedgerDivider()

        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 18.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item(key = "shelf_hero") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    Box(
                        modifier = Modifier
                            .pageEntrance(entrance, 0)
                            .width(114.dp)
                            .height(152.dp)
                            .shadow(6.dp, RoundedCornerShape(8.dp))
                            .clip(RoundedCornerShape(8.dp))
                            .background(colors.surfaceContainer)
                            .border(1.dp, colors.outlineVariant.copy(alpha = 0.45f), RoundedCornerShape(8.dp))
                    ) {
                        BookShelfCoverCollage(
                            books = shelf.books,
                            modifier = Modifier.fillMaxSize()
                        )
                    }

                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .pageEntrance(entrance, 1),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = bookCountLabel(shelf.books.size),
                            style = typo.monoMicro,
                            color = colors.primary
                        )
                        Text(
                            text = stylizeScriptText(shelf.name, useSerif = true),
                            style = typo.trackHeadline.forScript(shelf.name, useSerif = true),
                            color = colors.onSurface,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (shelf.note.isNotBlank()) {
                            Text(
                                text = stylizeScriptText(shelf.note),
                                style = typo.body.copy(fontSize = 13.sp, lineHeight = 18.sp).forScript(shelf.note),
                                color = colors.onSurfaceVariant,
                                maxLines = 4,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            item(key = "shelf_divider") {
                ShabekiLedgerDivider()
            }

            if (shelf.books.isEmpty()) {
                item(key = "shelf_empty") {
                    Column(
                        modifier = glidingRow()
                            .pageEntrance(entrance, 2)
                            .fillMaxWidth()
                            .padding(vertical = 36.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = ShabekiIcons.AutoStories,
                            contentDescription = null,
                            tint = colors.outline,
                            modifier = Modifier.size(28.dp)
                        )
                        Text(
                            text = "No books on this shelf yet.",
                            style = typo.bodyMedium,
                            color = colors.onSurface
                        )
                        Text(
                            text = "Open any book to add it here.",
                            style = typo.body.copy(fontSize = 13.sp),
                            color = colors.onSurfaceVariant
                        )
                    }
                }
            } else {
                itemsIndexed(
                    items = shelf.books,
                    key = { _, book -> book.id }
                ) { index, book ->
                    Column(
                        modifier = glidingRow()
                            .pageEntrance(entrance, 2 + index),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        BookShelfEntryRow(
                            position = index + 1,
                            book = book,
                            canMoveUp = index > 0,
                            canMoveDown = index < shelf.books.lastIndex,
                            onOpen = { onOpenBook(book) },
                            onMoveUp = { onMoveBook(index, index - 1) },
                            onMoveDown = { onMoveBook(index, index + 1) },
                            onRemove = { onRemoveBook(book.id) }
                        )
                        if (index < shelf.books.lastIndex) {
                            ShabekiLedgerDivider()
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun BookShelfEntryRow(
    position: Int,
    book: BookItem,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    onOpen: () -> Unit,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onRemove: () -> Unit
) {
    val colors = LocalShabekiColors.current
    val typo = LocalShabekiTypography.current

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .clickable(role = Role.Button, onClickLabel = "Open ${book.title}", onClick = onOpen)
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(
            text = "$position",
            style = typo.monoMicro,
            color = colors.outline,
            modifier = Modifier.width(18.dp)
        )

        Box(
            modifier = Modifier
                .width(44.dp)
                .height(64.dp)
                .clip(RoundedCornerShape(4.dp))
                .background(colors.surfaceContainer)
                .border(0.75.dp, colors.outlineVariant.copy(alpha = 0.45f), RoundedCornerShape(4.dp))
        ) {
            BookCoverArtwork(book = book, modifier = Modifier.fillMaxSize())
        }

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = stylizeScriptText(book.title, useSerif = true),
                style = typo.ledgerTitle.forScript(book.title, useSerif = true),
                color = colors.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            if (book.author.isNotBlank()) {
                Text(
                    text = stylizeScriptText(book.author),
                    style = typo.body.copy(fontSize = 12.5.sp).forScript(book.author),
                    color = colors.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Text(
                text = book.mediaType.badge,
                style = typo.monoMicro,
                color = colors.outline
            )
        }

        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .clickable(enabled = canMoveUp, role = Role.Button, onClickLabel = "Move up", onClick = onMoveUp),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = ShabekiIcons.ArrowUpward,
                    contentDescription = "Move up",
                    tint = if (canMoveUp) colors.onSurfaceVariant else colors.outlineVariant,
                    modifier = Modifier.size(16.dp)
                )
            }
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .clickable(enabled = canMoveDown, role = Role.Button, onClickLabel = "Move down", onClick = onMoveDown),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = ShabekiIcons.ArrowDownward,
                    contentDescription = "Move down",
                    tint = if (canMoveDown) colors.onSurfaceVariant else colors.outlineVariant,
                    modifier = Modifier.size(16.dp)
                )
            }
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .clickable(role = Role.Button, onClickLabel = "Remove from shelf", onClick = onRemove),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = ShabekiIcons.Close,
                    contentDescription = "Remove from shelf",
                    tint = colors.outline,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}

@Composable
private fun BookShelfEditDialog(
    initialName: String,
    initialNote: String,
    onDismiss: () -> Unit,
    onSave: (name: String, note: String) -> Unit
) {
    val colors = LocalShabekiColors.current
    val typo = LocalShabekiTypography.current
    var name by remember(initialName) { mutableStateOf(initialName) }
    var note by remember(initialNote) { mutableStateOf(initialNote) }

    PaperDialog(
        onDismissRequest = onDismiss,
        title = { Text("Edit shelf", style = typo.editorialSubhead, color = colors.onSurface) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                LedgerTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Shelf name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                LedgerTextField(
                    value = note,
                    onValueChange = { note = it },
                    label = { Text("Note (optional)") },
                    maxLines = 3,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            PrintedButton(
                onClick = { if (name.isNotBlank()) onSave(name, note) },
                enabled = name.isNotBlank()
            ) {
                Text("Save", style = typo.bodyMedium.copy(fontSize = 13.sp, fontWeight = FontWeight.SemiBold))
            }
        },
        dismissButton = {
            PrintedButton(onClick = onDismiss) {
                Text("Cancel", style = typo.bodyMedium.copy(fontSize = 13.sp), color = colors.onSurfaceVariant)
            }
        }
    )
}

/**
 * Dialog matching the playlist picker style: inline create-new-shelf row plus checkmarked shelf
 * rows for one-tap add and remove.
 */
@Composable
fun BookShelfPickerDialog(
    book: BookItem,
    shelves: List<BookShelf>,
    onToggleShelf: (shelfId: String) -> Unit,
    onCreateAndAdd: (name: String) -> Unit,
    onDismiss: () -> Unit
) {
    val colors = LocalShabekiColors.current
    val typo = LocalShabekiTypography.current
    var newName by remember { mutableStateOf("") }

    PaperDialog(
        onDismissRequest = onDismiss,
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = "Add to shelf",
                    style = typo.bodyMedium.copy(fontSize = 13.sp, fontWeight = FontWeight.SemiBold),
                    color = colors.primary
                )
                Text(
                    text = stylizeScriptText(book.title, useSerif = true),
                    style = typo.editorialSubhead.forScript(book.title, useSerif = true),
                    color = colors.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    LedgerTextField(
                        value = newName,
                        onValueChange = { newName = it },
                        label = { Text("New shelf name") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    Box(
                        modifier = Modifier
                            .size(42.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (newName.isNotBlank()) colors.primary else colors.surfaceContainer)
                            .clickable(
                                enabled = newName.isNotBlank(),
                                role = Role.Button,
                                onClickLabel = "Create shelf and add book"
                            ) {
                                val trimmed = newName.trim()
                                if (trimmed.isNotEmpty()) {
                                    onCreateAndAdd(trimmed)
                                    newName = ""
                                }
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = ShabekiIcons.Add,
                            contentDescription = "Create and add",
                            tint = if (newName.isNotBlank()) colors.onPrimary else colors.outline,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }

                if (shelves.isEmpty()) {
                    Text(
                        text = "No shelves yet. Type a name above to make one.",
                        style = typo.body.copy(fontSize = 12.sp),
                        color = colors.onSurfaceVariant
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 240.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        items(shelves, key = { it.id }) { shelf ->
                            val alreadyIn = shelf.books.any { it.id == book.id }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .shabekiTactilePress(pressedScale = 0.97f)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(if (alreadyIn) colors.surfaceContainerHigh else colors.surfaceContainer)
                                    .clickable(
                                        role = Role.Checkbox,
                                        onClickLabel = if (alreadyIn) "Remove from ${shelf.name}" else "Add to ${shelf.name}"
                                    ) { onToggleShelf(shelf.id) }
                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    BookShelfCoverCollage(
                                        books = shelf.books,
                                        modifier = Modifier
                                            .size(width = 36.dp, height = 46.dp)
                                            .clip(RoundedCornerShape(4.dp))
                                    )
                                    if (alreadyIn) {
                                        Box(
                                            modifier = Modifier
                                                .size(width = 36.dp, height = 46.dp)
                                                .clip(RoundedCornerShape(4.dp))
                                                .background(colors.primary.copy(alpha = 0.72f)),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                imageVector = ShabekiIcons.Check,
                                                contentDescription = null,
                                                tint = colors.onPrimary,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }
                                }
                                Spacer(Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = stylizeScriptText(shelf.name, useSerif = true),
                                        style = typo.ledgerTitle.forScript(shelf.name, useSerif = true),
                                        color = colors.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = bookCountLabel(shelf.books.size),
                                        style = typo.body.copy(fontSize = 11.5.sp),
                                        color = colors.outline
                                    )
                                }
                                if (alreadyIn) {
                                    Icon(
                                        imageVector = ShabekiIcons.CheckCircle,
                                        contentDescription = "On this shelf",
                                        tint = colors.primary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            PrintedButton(onClick = onDismiss) {
                Text("Done", style = typo.bodyMedium.copy(fontSize = 13.sp, fontWeight = FontWeight.SemiBold))
            }
        }
    )
}

/**
 * Reusable 2-column shelf card for the Library Shelves tab displaying up to 4 book covers, the
 * shelf name, and its book count.
 */
@Composable
fun BookShelfMosaicCard(
    shelf: BookShelf,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalShabekiColors.current
    val typo = LocalShabekiTypography.current

    Column(
        modifier = modifier
            .shabekiTactilePress(pressedScale = 0.97f)
            .clip(RoundedCornerShape(8.dp))
            .clickable(role = Role.Button, onClickLabel = "Open shelf ${shelf.name}", onClick = onClick),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(0.84f)
                .shadow(3.dp, RoundedCornerShape(8.dp))
                .clip(RoundedCornerShape(8.dp))
                .background(colors.surfaceContainer)
                .border(0.75.dp, colors.outlineVariant.copy(alpha = 0.5f), RoundedCornerShape(8.dp))
        ) {
            BookShelfCoverCollage(
                books = shelf.books,
                modifier = Modifier.fillMaxSize()
            )
        }

        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = stylizeScriptText(shelf.name, useSerif = true),
                style = typo.editorialSubhead.copy(fontSize = 16.sp, lineHeight = 20.sp).forScript(shelf.name, useSerif = true),
                color = colors.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = bookCountLabel(shelf.books.size),
                style = typo.monoMicro,
                color = colors.onSurfaceVariant,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun BookShelfCoverCollage(
    books: List<BookItem>,
    modifier: Modifier = Modifier
) {
    val colors = LocalShabekiColors.current
    val covers = remember(books) { books.take(4) }
    val gap = 1.5.dp

    when (covers.size) {
        0 -> {
            Box(
                modifier = modifier.background(colors.surfaceContainerHigh),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = ShabekiIcons.AutoStories,
                    contentDescription = null,
                    tint = colors.outline,
                    modifier = Modifier.size(26.dp)
                )
            }
        }
        1 -> {
            BookCoverArtwork(book = covers[0], modifier = modifier)
        }
        2 -> {
            Row(
                modifier = modifier.background(colors.surfaceContainerHighest),
                horizontalArrangement = Arrangement.spacedBy(gap)
            ) {
                BookCoverArtwork(book = covers[0], modifier = Modifier.weight(1f).fillMaxHeight())
                BookCoverArtwork(book = covers[1], modifier = Modifier.weight(1f).fillMaxHeight())
            }
        }
        3 -> {
            Row(
                modifier = modifier.background(colors.surfaceContainerHighest),
                horizontalArrangement = Arrangement.spacedBy(gap)
            ) {
                BookCoverArtwork(book = covers[0], modifier = Modifier.weight(1f).fillMaxHeight())
                Column(
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                    verticalArrangement = Arrangement.spacedBy(gap)
                ) {
                    BookCoverArtwork(book = covers[1], modifier = Modifier.fillMaxWidth().weight(1f))
                    BookCoverArtwork(book = covers[2], modifier = Modifier.fillMaxWidth().weight(1f))
                }
            }
        }
        else -> {
            Column(
                modifier = modifier.background(colors.surfaceContainerHighest),
                verticalArrangement = Arrangement.spacedBy(gap)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(gap)
                ) {
                    BookCoverArtwork(book = covers[0], modifier = Modifier.weight(1f).fillMaxHeight())
                    BookCoverArtwork(book = covers[1], modifier = Modifier.weight(1f).fillMaxHeight())
                }
                Row(
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(gap)
                ) {
                    BookCoverArtwork(book = covers[2], modifier = Modifier.weight(1f).fillMaxHeight())
                    BookCoverArtwork(book = covers[3], modifier = Modifier.weight(1f).fillMaxHeight())
                }
            }
        }
    }
}
