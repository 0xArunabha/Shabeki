package com.shabeki.player.ui.screens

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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.shabeki.player.data.db.BookBookmarkEntity
import com.shabeki.player.data.db.BookHighlightEntity
import com.shabeki.player.data.model.BookItem
import com.shabeki.player.data.model.BookMediaType
import com.shabeki.player.data.model.NotebookBookGroup
import com.shabeki.player.data.model.NotebookEntry
import com.shabeki.player.data.model.NotebookFilter
import com.shabeki.player.data.model.filterAndGroupNotebookEntries
import com.shabeki.player.data.model.formatNotebookChapterLabel
import com.shabeki.player.data.model.formatNotebookExportText
import com.shabeki.player.data.model.notebookColorLabel
import com.shabeki.player.ui.components.DividerTab
import com.shabeki.player.ui.components.FadeSwap
import com.shabeki.player.ui.components.KeyDefaults
import com.shabeki.player.ui.components.KeyFinish
import com.shabeki.player.ui.components.LedgerTextField
import com.shabeki.player.ui.components.PaperDialog
import com.shabeki.player.ui.components.PrintedButton
import com.shabeki.player.ui.components.ShabekiIcons
import com.shabeki.player.ui.components.ShabekiKey
import com.shabeki.player.ui.components.ShabekiLedgerDivider
import com.shabeki.player.ui.components.currentPartColors
import com.shabeki.player.ui.components.dividerTabsRule
import com.shabeki.player.ui.components.glidingRow
import com.shabeki.player.ui.components.pageEntrance
import com.shabeki.player.ui.components.rememberPageEntrance
import com.shabeki.player.ui.components.roomSurface
import com.shabeki.player.ui.reader.HighlightColor
import com.shabeki.player.ui.reader.highlightSwatchColor
import com.shabeki.player.ui.theme.LocalShabekiColors
import com.shabeki.player.ui.theme.LocalShabekiTypography
import com.shabeki.player.ui.theme.forScript
import com.shabeki.player.ui.theme.stylizeScriptText

/**
 * Full-screen cross-book notebook showing highlights, margin notes, and bookmarks across all books.
 */
@Composable
fun NotesNotebookScreen(
    highlights: List<BookHighlightEntity>,
    bookmarks: List<BookBookmarkEntity>,
    booksById: Map<String, BookItem>,
    onOpenHighlight: (BookHighlightEntity) -> Unit,
    onOpenBookmark: (BookBookmarkEntity) -> Unit,
    onUpdateHighlightNote: (highlightId: Long, note: String) -> Unit,
    onUpdateHighlightColor: (highlightId: Long, colorId: String) -> Unit,
    onDeleteHighlight: (BookHighlightEntity) -> Unit,
    onDeleteBookmark: (BookBookmarkEntity) -> Unit,
    onExportText: (String) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalShabekiColors.current
    val typo = LocalShabekiTypography.current
    val parts = currentPartColors()

    var filterName by rememberSaveable { mutableStateOf(NotebookFilter.ALL.name) }
    val filter = remember(filterName) {
        NotebookFilter.entries.firstOrNull { it.name == filterName } ?: NotebookFilter.ALL
    }
    var colorFilter by rememberSaveable { mutableStateOf<String?>(null) }
    var query by rememberSaveable { mutableStateOf("") }
    var editingHighlight by remember { mutableStateOf<BookHighlightEntity?>(null) }

    val groups = remember(highlights, bookmarks, booksById, filter, colorFilter, query) {
        filterAndGroupNotebookEntries(
            highlights = highlights,
            bookmarks = bookmarks,
            booksById = booksById,
            filter = filter,
            colorFilter = colorFilter,
            query = query
        )
    }
    val visibleCount = remember(groups) { groups.sumOf { it.entries.size } }
    val hasAnySaved = highlights.isNotEmpty() || bookmarks.isNotEmpty()
    val hasActiveQueryOrColor = query.isNotBlank() || colorFilter != null
    val showColorDots = filter != NotebookFilter.BOOKMARKS && (highlights.isNotEmpty() || colorFilter != null)
    val entrance = rememberPageEntrance()

    if (editingHighlight != null) {
        val target = editingHighlight!!
        NotebookNoteEditorDialog(
            highlight = target,
            onSave = { newNote, newColor ->
                if (newNote != target.note.trim()) {
                    onUpdateHighlightNote(target.id, newNote)
                }
                if (!newColor.equals(target.colorId, ignoreCase = true)) {
                    onUpdateHighlightColor(target.id, newColor)
                }
                editingHighlight = null
            },
            onDelete = {
                onDeleteHighlight(target)
                editingHighlight = null
            },
            onDismiss = { editingHighlight = null }
        )
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .roomSurface()
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        // Top navigation bar matching BookDetailPage
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                modifier = Modifier
                    .weight(1f, fill = false)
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
                    text = "Notes and highlights",
                    style = typo.bodyMedium.copy(fontSize = 15.sp, fontWeight = FontWeight.SemiBold),
                    color = colors.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Spacer(Modifier.width(12.dp))

            ShabekiKey(
                onClick = {
                    val exported = formatNotebookExportText(groups)
                    if (exported.isNotBlank()) onExportText(exported)
                },
                enabled = visibleCount > 0,
                contentPadding = KeyDefaults.CompactPadding,
                minFaceHeight = 36.dp,
                onClickLabel = "Export notes and highlights"
            ) {
                Icon(
                    imageVector = ShabekiIcons.Download,
                    contentDescription = null,
                    tint = parts.keyInk,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = "Export",
                    style = typo.bodyMedium.copy(fontSize = 13.sp, fontWeight = FontWeight.SemiBold),
                    color = parts.keyInk
                )
            }
        }

        // Filter divider tab strip
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .pageEntrance(entrance, 0)
                .height(44.dp)
                .dividerTabsRule(colors.outlineVariant)
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 18.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.Bottom
        ) {
            NotebookFilter.entries.forEach { tab ->
                DividerTab(
                    label = AnnotatedString(tab.label),
                    selected = tab == filter,
                    onClick = { filterName = tab.name }
                )
            }
        }

        // Search and color filter controls
        if (hasAnySaved || hasActiveQueryOrColor) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .pageEntrance(entrance, 1)
                    .padding(horizontal = 18.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                LedgerTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = {
                        Text(
                            text = "Search passages, notes, or books",
                            style = typo.body.copy(fontSize = 14.sp),
                            color = colors.onSurfaceVariant
                        )
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = ShabekiIcons.Search,
                            contentDescription = null,
                            tint = colors.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                    },
                    trailingIcon = if (query.isNotEmpty()) {
                        {
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .clickable(role = Role.Button, onClickLabel = "Clear search") {
                                        query = ""
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = ShabekiIcons.Close,
                                    contentDescription = "Clear search",
                                    tint = colors.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    } else {
                        null
                    },
                    singleLine = true,
                    textStyle = typo.body.forScript(query),
                    modifier = Modifier.fillMaxWidth()
                )

                if (showColorDots) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            HighlightColor.entries.forEach { colorOption ->
                                val isSelected = colorFilter.equals(colorOption.id, ignoreCase = true)
                                val label = notebookColorLabel(colorOption.id)
                                Box(
                                    modifier = Modifier
                                        .size(36.dp)
                                        .clip(CircleShape)
                                        .semantics {
                                            contentDescription = label
                                            selected = isSelected
                                        }
                                        .clickable(role = Role.Button, onClickLabel = "Filter by $label") {
                                            colorFilter = if (isSelected) null else colorOption.id
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (isSelected) {
                                        Box(
                                            modifier = Modifier
                                                .size(28.dp)
                                                .clip(CircleShape)
                                                .border(1.75.dp, colors.onSurface, CircleShape),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(20.dp)
                                                    .clip(CircleShape)
                                                    .background(highlightSwatchColor(colorOption))
                                            )
                                        }
                                    } else {
                                        Box(
                                            modifier = Modifier
                                                .size(20.dp)
                                                .clip(CircleShape)
                                                .background(highlightSwatchColor(colorOption))
                                                .border(0.75.dp, colors.outlineVariant.copy(alpha = 0.6f), CircleShape)
                                        )
                                    }
                                }
                            }

                            if (colorFilter != null) {
                                Text(
                                    text = "Clear",
                                    style = typo.uiMicro,
                                    color = colors.primary,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .clickable(role = Role.Button, onClickLabel = "Clear color filter") {
                                            colorFilter = null
                                        }
                                        .padding(horizontal = 8.dp, vertical = 6.dp)
                                )
                            }
                        }

                        if (visibleCount > 0) {
                            val entryLabel = if (visibleCount == 1) "1 entry" else "$visibleCount entries"
                            Text(
                                text = entryLabel,
                                style = typo.monoMicro,
                                color = colors.outline
                            )
                        }
                    }
                } else if (visibleCount > 0) {
                    val entryLabel = if (visibleCount == 1) "1 entry" else "$visibleCount entries"
                    Text(
                        text = entryLabel,
                        style = typo.monoMicro,
                        color = colors.outline,
                        modifier = Modifier.align(Alignment.End)
                    )
                }
            }
            ShabekiLedgerDivider()
        }

        FadeSwap(
            targetState = groups.isEmpty(),
            label = "notebookList",
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) { nothingToShow ->
            if (nothingToShow) {
                NotebookEmptyState(
                    hasAnySaved = hasAnySaved,
                    filter = filter,
                    hasActiveQueryOrColor = hasActiveQueryOrColor,
                    onClearFilters = {
                        query = ""
                        colorFilter = null
                    },
                    modifier = Modifier
                        .fillMaxSize()
                        .pageEntrance(entrance, 2)
                )
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = 18.dp, vertical = 14.dp)
                ) {
                    var rowsAbove = 0
                    groups.forEachIndexed { groupIndex, group ->
                        val groupOrder = 2 + rowsAbove
                        rowsAbove += 1 + group.entries.size

                        item(key = "book_hdr_${group.bookId}") {
                            NotebookBookHeader(
                                group = group,
                                modifier = glidingRow()
                                    .pageEntrance(entrance, groupOrder)
                                    .fillMaxWidth()
                                    .padding(top = if (groupIndex == 0) 2.dp else 18.dp, bottom = 6.dp)
                            )
                        }

                        itemsIndexed(
                            items = group.entries,
                            key = { _, entry -> notebookEntryKey(entry) }
                        ) { idx, entry ->
                            Box(
                                modifier = glidingRow()
                                    .pageEntrance(entrance, groupOrder + 1 + idx)
                            ) {
                                when (entry) {
                                    is NotebookEntry.HighlightEntry -> NotebookHighlightRow(
                                        entry = entry,
                                        onOpen = { onOpenHighlight(entry.entity) },
                                        onEdit = { editingHighlight = entry.entity },
                                        onDelete = { onDeleteHighlight(entry.entity) }
                                    )
                                    is NotebookEntry.BookmarkEntry -> NotebookBookmarkRow(
                                        entry = entry,
                                        onOpen = { onOpenBookmark(entry.entity) },
                                        onDelete = { onDeleteBookmark(entry.entity) }
                                    )
                                }
                            }
                        }
                    }

                    item(key = "notebook_bottom_spacer") {
                        Spacer(Modifier.height(24.dp))
                    }
                }
            }
        }
    }
}

/**
 * A row's place-independent list key, built from what identifies the entry in the database. Were the
 * row's position part of it, deleting one entry would rebuild every row under it.
 */
internal fun notebookEntryKey(entry: NotebookEntry): String = when (entry) {
    is NotebookEntry.HighlightEntry -> "hl_${entry.entity.id}"
    is NotebookEntry.BookmarkEntry ->
        "bm_${entry.entity.bookId}_${entry.entity.chapterIndex}_${entry.entity.scrollOffset}"
}

@Composable
private fun NotebookBookHeader(
    group: NotebookBookGroup,
    modifier: Modifier = Modifier
) {
    val colors = LocalShabekiColors.current
    val typo = LocalShabekiTypography.current
    val coverBook = remember(group.book, group.bookId, group.title, group.author) {
        group.book ?: BookItem(
            id = group.bookId,
            title = group.title,
            author = group.author,
            mediaType = BookMediaType.EBOOK
        )
    }
    val countLabel = if (group.entries.size == 1) "1 entry" else "${group.entries.size} entries"

    Column(modifier = modifier) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .width(34.dp)
                    .height(50.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(colors.surfaceContainer)
                    .border(0.75.dp, colors.outlineVariant.copy(alpha = 0.45f), RoundedCornerShape(4.dp))
            ) {
                BookCoverArtwork(
                    book = coverBook,
                    modifier = Modifier.fillMaxSize()
                )
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = stylizeScriptText(group.title, useSerif = true),
                    style = typo.editorialSubhead.copy(fontSize = 17.sp, lineHeight = 22.sp)
                        .forScript(group.title, useSerif = true),
                    color = colors.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                if (group.author.isNotBlank()) {
                    Text(
                        text = stylizeScriptText(group.author),
                        style = typo.body.copy(fontSize = 12.sp).forScript(group.author),
                        color = colors.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Text(
                text = countLabel,
                style = typo.monoMicro,
                color = colors.outline,
                maxLines = 1
            )
        }
        Spacer(Modifier.height(8.dp))
        ShabekiLedgerDivider()
    }
}

@Composable
private fun NotebookHighlightRow(
    entry: NotebookEntry.HighlightEntry,
    onOpen: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    val colors = LocalShabekiColors.current
    val typo = LocalShabekiTypography.current
    val hl = entry.entity
    val swatch = highlightSwatchColor(HighlightColor.fromId(hl.colorId))
    val chapterLabel = formatNotebookChapterLabel(hl.chapterIndex, hl.chapterTitle)
    val quoteText = "“${hl.selectedText.trim()}”"
    val noteText = hl.note.trim()

    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 8.dp),
            verticalAlignment = Alignment.Top
        ) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(6.dp))
                    .clickable(role = Role.Button, onClickLabel = "Open passage", onClick = onOpen)
                    .padding(end = 6.dp, top = 4.dp, bottom = 4.dp),
                verticalAlignment = Alignment.Top
            ) {
                Box(
                    modifier = Modifier
                        .padding(top = 3.dp, end = 10.dp)
                        .width(3.dp)
                        .height(if (noteText.isNotEmpty()) 52.dp else 36.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(swatch)
                )
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = stylizeScriptText(chapterLabel),
                        style = typo.monoMicro.forScript(chapterLabel),
                        color = colors.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = stylizeScriptText(quoteText),
                        style = typo.body.forScript(quoteText),
                        color = colors.onSurface,
                        maxLines = 4,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (noteText.isNotEmpty()) {
                        Text(
                            text = stylizeScriptText(noteText),
                            style = typo.body.copy(
                                fontSize = 13.sp,
                                lineHeight = 19.sp,
                                fontStyle = FontStyle.Italic
                            ).forScript(noteText),
                            color = colors.onSurfaceVariant,
                            maxLines = 4,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Top
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(role = Role.Button, onClickLabel = "Edit note", onClick = onEdit),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = ShabekiIcons.EditNote,
                        contentDescription = "Edit note",
                        tint = colors.onSurfaceVariant,
                        modifier = Modifier.size(19.dp)
                    )
                }
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(role = Role.Button, onClickLabel = "Delete highlight", onClick = onDelete),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = ShabekiIcons.DeleteOutline,
                        contentDescription = "Delete highlight",
                        tint = colors.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
        ShabekiLedgerDivider()
    }
}

@Composable
private fun NotebookBookmarkRow(
    entry: NotebookEntry.BookmarkEntry,
    onOpen: () -> Unit,
    onDelete: () -> Unit
) {
    val colors = LocalShabekiColors.current
    val typo = LocalShabekiTypography.current
    val bm = entry.entity
    val chapterLabel = formatNotebookChapterLabel(bm.chapterIndex, bm.chapterTitle)
    val excerpt = bm.excerpt.trim()

    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(6.dp))
                    .clickable(role = Role.Button, onClickLabel = "Open bookmark", onClick = onOpen)
                    .padding(end = 6.dp, top = 4.dp, bottom = 4.dp),
                verticalAlignment = Alignment.Top
            ) {
                Icon(
                    imageVector = ShabekiIcons.Bookmarks,
                    contentDescription = null,
                    tint = colors.primary,
                    modifier = Modifier
                        .padding(top = 2.dp, end = 8.dp)
                        .size(16.dp)
                )
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = stylizeScriptText(chapterLabel),
                        style = typo.monoMicro.forScript(chapterLabel),
                        color = colors.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (excerpt.isNotEmpty()) {
                        Text(
                            text = stylizeScriptText(excerpt),
                            style = typo.body.forScript(excerpt),
                            color = colors.onSurface,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis
                        )
                    } else {
                        Text(
                            text = "Saved place",
                            style = typo.body.copy(fontStyle = FontStyle.Italic),
                            color = colors.onSurfaceVariant
                        )
                    }
                }
            }

            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(role = Role.Button, onClickLabel = "Remove bookmark", onClick = onDelete),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = ShabekiIcons.DeleteOutline,
                    contentDescription = "Remove bookmark",
                    tint = colors.onSurfaceVariant,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
        ShabekiLedgerDivider()
    }
}

@Composable
private fun NotebookNoteEditorDialog(
    highlight: BookHighlightEntity,
    onSave: (note: String, colorId: String) -> Unit,
    onDelete: () -> Unit,
    onDismiss: () -> Unit
) {
    val colors = LocalShabekiColors.current
    val typo = LocalShabekiTypography.current
    var noteText by remember(highlight.id) { mutableStateOf(highlight.note) }
    var selectedColor by remember(highlight.id) { mutableStateOf(HighlightColor.fromId(highlight.colorId)) }
    val quoteText = "“${highlight.selectedText.trim()}”"

    PaperDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = "Edit note",
                style = typo.editorialSubhead
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = stylizeScriptText(quoteText),
                    style = typo.body.copy(fontSize = 13.sp, fontStyle = FontStyle.Italic).forScript(quoteText),
                    color = colors.onSurfaceVariant,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis
                )

                Row(
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    HighlightColor.entries.forEach { colorOption ->
                        val isSelected = colorOption == selectedColor
                        val label = notebookColorLabel(colorOption.id)
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .semantics {
                                    contentDescription = label
                                    selected = isSelected
                                }
                                .clickable(role = Role.Button, onClickLabel = "Use $label") {
                                    selectedColor = colorOption
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            if (isSelected) {
                                Box(
                                    modifier = Modifier
                                        .size(32.dp)
                                        .clip(CircleShape)
                                        .border(2.dp, colors.onSurface, CircleShape),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(24.dp)
                                            .clip(CircleShape)
                                            .background(highlightSwatchColor(colorOption))
                                    )
                                }
                            } else {
                                Box(
                                    modifier = Modifier
                                        .size(24.dp)
                                        .clip(CircleShape)
                                        .background(highlightSwatchColor(colorOption))
                                )
                            }
                        }
                    }
                }

                LedgerTextField(
                    value = noteText,
                    onValueChange = { noteText = it },
                    placeholder = {
                        Text(
                            text = "Add a note",
                            style = typo.body,
                            color = colors.onSurfaceVariant
                        )
                    },
                    minLines = 3,
                    maxLines = 6,
                    textStyle = typo.body.forScript(noteText),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            PrintedButton(onClick = { onSave(noteText.trim(), selectedColor.id) }) {
                Text("Save")
            }
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                PrintedButton(onClick = onDelete) {
                    Text("Delete", color = colors.error)
                }
                PrintedButton(onClick = onDismiss) {
                    Text("Cancel", color = colors.onSurfaceVariant)
                }
            }
        }
    )
}

@Composable
private fun NotebookEmptyState(
    hasAnySaved: Boolean,
    filter: NotebookFilter,
    hasActiveQueryOrColor: Boolean,
    onClearFilters: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalShabekiColors.current
    val typo = LocalShabekiTypography.current
    val parts = currentPartColors()

    val (title, body) = when {
        !hasAnySaved -> "No notes yet" to "Long-press text while reading to highlight or add a note."
        hasActiveQueryOrColor -> "No matches found" to "Try another search term or clear your filters."
        filter == NotebookFilter.NOTES -> "No notes yet" to "Add a note to any highlight to see it here."
        filter == NotebookFilter.HIGHLIGHTS -> "No highlights yet" to "Long-press a passage while reading to highlight it."
        filter == NotebookFilter.BOOKMARKS -> "No bookmarks yet" to "Tap the bookmark icon while reading to save your place."
        else -> "No notes yet" to "Long-press text while reading to highlight or add a note."
    }

    Column(
        modifier = modifier.padding(horizontal = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(
            imageVector = if (filter == NotebookFilter.BOOKMARKS) ShabekiIcons.Bookmarks else ShabekiIcons.EditNote,
            contentDescription = null,
            tint = colors.outline,
            modifier = Modifier.size(32.dp)
        )
        Spacer(Modifier.height(12.dp))
        Text(
            text = title,
            style = typo.trackHeadline.copy(fontSize = 22.sp),
            color = colors.onSurface,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = body,
            style = typo.body,
            color = colors.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
        if (hasActiveQueryOrColor) {
            Spacer(Modifier.height(16.dp))
            ShabekiKey(
                onClick = onClearFilters,
                finish = KeyFinish.Cap,
                contentPadding = KeyDefaults.CompactPadding,
                minFaceHeight = 38.dp
            ) {
                Text(
                    text = "Clear filters",
                    style = typo.bodyMedium.copy(fontSize = 13.sp, fontWeight = FontWeight.SemiBold),
                    color = parts.capInk
                )
            }
        }
    }
}
