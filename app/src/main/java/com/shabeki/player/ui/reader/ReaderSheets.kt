package com.shabeki.player.ui.reader

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.shabeki.player.data.db.BookBookmarkEntity
import com.shabeki.player.data.db.BookHighlightEntity
import com.shabeki.player.data.model.BookChapter
import com.shabeki.player.data.model.PageTurnStyle
import com.shabeki.player.data.model.ReaderFont
import com.shabeki.player.data.model.ReaderLayout
import com.shabeki.player.data.model.ReaderMargin
import com.shabeki.player.data.model.ReaderPrefs
import com.shabeki.player.data.model.ReaderSpacing
import com.shabeki.player.data.model.ReaderSurfaceTheme
import com.shabeki.player.data.model.ReadingPosition
import com.shabeki.player.data.source.DictionaryResult
import com.shabeki.player.ui.components.ShabekiIcons
import com.shabeki.player.ui.theme.HindSiliguriFamily
import com.shabeki.player.ui.theme.IbmPlexSansFamily
import com.shabeki.player.ui.theme.NewsreaderFamily
import com.shabeki.player.ui.theme.forScript
import com.shabeki.player.ui.theme.stylizeScriptText
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import com.shabeki.player.ui.components.Fader
import com.shabeki.player.ui.components.LedgerTextField
import com.shabeki.player.ui.components.PaperDialog
import com.shabeki.player.ui.components.PaperSheet
import com.shabeki.player.ui.components.PrintedButton
import com.shabeki.player.ui.components.ShabekiBusy
import com.shabeki.player.ui.components.ShabekiSwitch
import com.shabeki.player.ui.components.SharedAxisSwap
import com.shabeki.player.ui.components.glidingRow
import com.shabeki.player.ui.components.rememberForward

private val LABEL = TextStyle(fontFamily = IbmPlexSansFamily, fontSize = 14.sp)
private val SMALL = TextStyle(fontFamily = IbmPlexSansFamily, fontSize = 12.sp)

@Composable
private fun RowScope.Choice(label: String, selected: Boolean, palette: ReaderPalette, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .weight(1f)
            .clip(RoundedCornerShape(8.dp))
            .background(if (selected) palette.accent else palette.chipBg)
            .semantics { contentDescription = label }
            .clickable(role = Role.Button, onClickLabel = label, onClick = onClick)
            .padding(horizontal = 4.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            label,
            style = LABEL.copy(fontSize = 13.sp),
            color = if (selected) palette.onAccent else palette.inkPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun <T> ChoiceRow(
    title: String,
    options: List<T>,
    selected: T,
    label: (T) -> String,
    palette: ReaderPalette,
    onSelect: (T) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(title, style = SMALL, color = palette.inkMuted)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            options.forEach { option ->
                Choice(label(option), option == selected, palette) { onSelect(option) }
            }
        }
    }
}

@Composable
private fun ToggleRow(title: String, checked: Boolean, palette: ReaderPalette, onChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(title, style = LABEL, color = palette.inkPrimary, modifier = Modifier.weight(1f))
        ShabekiSwitch(
            checked = checked,
            onCheckedChange = onChange,
            modifier = Modifier.semantics { contentDescription = title }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ReaderSettingsSheet(
    prefs: ReaderPrefs,
    theme: ReaderSurfaceTheme,
    fontSizeSp: Int,
    measuredWpm: Int = 220,
    isBookmarked: Boolean = false,
    isReadingAloud: Boolean = false,
    palette: ReaderPalette,
    onOpenContents: ((Int) -> Unit)? = null,
    onToggleBookmark: (() -> Unit)? = null,
    onToggleReadAloud: (() -> Unit)? = null,
    onChangePrefs: (ReaderPrefs) -> Unit,
    onSelectTheme: (ReaderSurfaceTheme) -> Unit,
    onChangeFontSize: (Int) -> Unit,
    onResetMeasuredWpm: () -> Unit = {},
    onDismiss: () -> Unit
) {
    PaperSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = palette.barBg,
        contentColor = palette.inkPrimary
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 580.dp)
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            if (onOpenContents != null || onToggleBookmark != null || onToggleReadAloud != null) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Book & Voice", style = SMALL, color = palette.inkMuted)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (onOpenContents != null) {
                            Choice("Contents", false, palette) { onDismiss(); onOpenContents(0) }
                            Choice("Search", false, palette) { onDismiss(); onOpenContents(2) }
                            Choice("Notes", false, palette) { onDismiss(); onOpenContents(3) }
                        }
                        if (onToggleReadAloud != null) {
                            Choice(if (isReadingAloud) "Pause Voice" else "Read Aloud", isReadingAloud, palette) {
                                onDismiss()
                                onToggleReadAloud()
                            }
                        }
                    }
                }
                HorizontalDivider(color = palette.rule)
            }

            ChoiceRow("Paper", ReaderSurfaceTheme.entries, theme, { it.label }, palette, onSelectTheme)

            // In-reader brightness slider with system-auto reset
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val brightText = if (prefs.brightness < 0f) "System" else "${(prefs.brightness * 100).toInt()}%"
                    Text("Brightness ($brightText)", style = SMALL, color = palette.inkMuted)
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(if (prefs.brightness < 0f) palette.accent else palette.chipBg)
                            .semantics { contentDescription = "Reset brightness to system default" }
                            .clickable(role = Role.Button, onClickLabel = "Use system brightness") {
                                onChangePrefs(prefs.copy(brightness = -1f))
                            }
                            .padding(horizontal = 10.dp, vertical = 5.dp)
                    ) {
                        Text(
                            "Auto",
                            style = SMALL.copy(fontWeight = FontWeight.Medium),
                            color = if (prefs.brightness < 0f) palette.onAccent else palette.inkPrimary
                        )
                    }
                }
                Fader(
                    value = if (prefs.brightness < 0f) 0.5f else prefs.brightness.coerceIn(0.05f, 1f),
                    onValueChange = { onChangePrefs(prefs.copy(brightness = it.coerceIn(0.05f, 1f))) },
                    valueRange = 0.05f..1f,
                    modifier = Modifier.semantics { contentDescription = "Screen brightness slider" }
                )
            }

            // Warm night tone tint slider
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("Warm night tone (${(prefs.warmth * 100).toInt()}%)", style = SMALL, color = palette.inkMuted)
                Fader(
                    value = prefs.warmth.coerceIn(0f, 1f),
                    onValueChange = { onChangePrefs(prefs.copy(warmth = it.coerceIn(0f, 1f))) },
                    valueRange = 0f..1f,
                    modifier = Modifier.semantics { contentDescription = "Warm night tone slider" }
                )
            }

            ChoiceRow("Typeface", ReaderFont.entries, prefs.font, { it.label }, palette) {
                onChangePrefs(prefs.copy(font = it))
            }
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Text size: $fontSizeSp", style = SMALL, color = palette.inkMuted)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Choice("A−", false, palette) { onChangeFontSize((fontSizeSp - 1).coerceIn(14, 24)) }
                    Choice("A+", false, palette) { onChangeFontSize((fontSizeSp + 1).coerceIn(14, 24)) }
                }
            }
            ChoiceRow("Line spacing", ReaderSpacing.entries, prefs.spacing, { it.label }, palette) {
                onChangePrefs(prefs.copy(spacing = it))
            }
            ChoiceRow("Margins", ReaderMargin.entries, prefs.margin, { it.label }, palette) {
                onChangePrefs(prefs.copy(margin = it))
            }
            ChoiceRow("Layout", ReaderLayout.entries, prefs.layout, { it.label }, palette) {
                onChangePrefs(prefs.copy(layout = it))
            }
            if (prefs.layout == ReaderLayout.PAGES) {
                ChoiceRow("Page turn", PageTurnStyle.entries, prefs.turnStyle, { it.label }, palette) {
                    onChangePrefs(prefs.copy(turnStyle = it))
                }
                ToggleRow("Left-handed tap zones", prefs.leftHandedTapZones, palette) {
                    onChangePrefs(prefs.copy(leftHandedTapZones = it))
                }
                ToggleRow("Volume keys turn pages", prefs.volumeKeysTurnPages, palette) {
                    onChangePrefs(prefs.copy(volumeKeysTurnPages = it))
                }
            }
            ToggleRow("Justify text", prefs.justify, palette) { onChangePrefs(prefs.copy(justify = it)) }
            ToggleRow("Keep screen awake", prefs.keepScreenOn, palette) {
                onChangePrefs(prefs.copy(keepScreenOn = it))
            }

            HorizontalDivider(thickness = 1.dp, color = palette.rule)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Reading speed: $measuredWpm wpm", style = SMALL, color = palette.inkMuted)
                if (measuredWpm != 220) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(palette.chipBg)
                            .semantics { contentDescription = "Reset measured reading speed" }
                            .clickable(role = Role.Button, onClickLabel = "Reset reading speed", onClick = onResetMeasuredWpm)
                            .padding(horizontal = 10.dp, vertical = 6.dp)
                    ) {
                        Text("Reset", style = SMALL, color = palette.inkPrimary)
                    }
                }
            }
        }
    }
}

internal fun highlightSwatchColor(color: HighlightColor): Color = when (color) {
    HighlightColor.YELLOW -> Color(0xFFE3B23C)
    HighlightColor.SAGE -> Color(0xFF5D9664)
    HighlightColor.ROSE -> Color(0xFFC85D43)
    HighlightColor.SKY -> Color(0xFF4F82A8)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ReaderContentsSheet(
    bookTitle: String,
    chapters: List<BookChapter>,
    currentChapter: Int,
    bookmarks: List<BookBookmarkEntity>,
    highlights: List<BookHighlightEntity>,
    initialTab: Int,
    query: String,
    onQueryChange: (String) -> Unit,
    palette: ReaderPalette,
    onJump: (ReadingPosition) -> Unit,
    onRemoveBookmark: (BookBookmarkEntity) -> Unit,
    onEditHighlightNote: (BookHighlightEntity) -> Unit,
    onDeleteHighlight: (BookHighlightEntity) -> Unit,
    onExportNotes: () -> Unit,
    onDismiss: () -> Unit
) {
    var tab by remember { mutableIntStateOf(initialTab) }
    val hits by produceState(emptyList<SearchHit>(), query, chapters) {
        delay(250)
        value = withContext(Dispatchers.Default) { searchBook(chapters, query) }
    }

    PaperSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = palette.barBg,
        contentColor = palette.inkPrimary
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 580.dp)
                .navigationBarsPadding()
                .padding(horizontal = 18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                bookTitle,
                style = LABEL.copy(
                    fontSize = 18.sp,
                    fontFamily = if (containsBengaliScript(bookTitle)) HindSiliguriFamily else IbmPlexSansFamily
                ),
                color = palette.inkPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Choice("Chapters", tab == 0, palette) { tab = 0 }
                Choice("Bookmarks", tab == 1, palette) { tab = 1 }
                Choice("Notes", tab == 3, palette) { tab = 3 }
                Choice("Search", tab == 2, palette) { tab = 2 }
            }
            // In the order the tabs stand in the row, so the content comes from its tab's side.
            val tabPlace = when (tab) {
                0 -> 0
                1 -> 1
                3 -> 2
                else -> 3
            }
            SharedAxisSwap(
                targetState = tab,
                forward = rememberForward(tabPlace),
                label = "readerSheetTab"
            ) { shownTab ->
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (shownTab == 2) {
                LedgerTextField(
                    value = query,
                    onValueChange = onQueryChange,
                    placeholder = { Text("Search inside this book", style = LABEL) },
                    singleLine = true,
                    textStyle = LABEL,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = palette.inkPrimary,
                        unfocusedTextColor = palette.inkPrimary,
                        focusedBorderColor = palette.accent,
                        unfocusedBorderColor = palette.rule,
                        cursorColor = palette.accent
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
            }
            if (shownTab == 3 && highlights.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(palette.chipBg)
                        .clickable(role = Role.Button, onClickLabel = "Export all notes as text file", onClick = onExportNotes)
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Icon(
                        ShabekiIcons.Download,
                        contentDescription = "Export all notes as a text file",
                        tint = palette.accent,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        "Export all notes (${highlights.size}) as .txt",
                        style = LABEL.copy(fontSize = 13.sp, fontWeight = FontWeight.Medium),
                        color = palette.accent
                    )
                }
            }
            HorizontalDivider(thickness = 1.dp, color = palette.rule)

            // The chapter list opens at the chapter being read.
            val listState = rememberLazyListState(if (shownTab == 0) (currentChapter - 2).coerceAtLeast(0) else 0)
            LazyColumn(state = listState, modifier = Modifier.fillMaxWidth()) {
                when (shownTab) {
                    0 -> items(chapters) { chapter ->
                        val isCurrent = chapter.index == currentChapter
                        ListRow(
                            overline = "${chapter.index + 1}",
                            text = chapter.title,
                            highlighted = isCurrent,
                            palette = palette
                        ) { onJump(ReadingPosition(chapter.index, 0)) }
                    }
                    1 -> {
                        if (bookmarks.isEmpty()) {
                            item(key = "no_bookmarks") {
                                Box(glidingRow()) {
                                    Hint("Tap the bookmark icon while reading to save your place.", palette)
                                }
                            }
                        }
                        items(bookmarks, key = { "bm_${it.chapterIndex}_${it.scrollOffset}" }) { bookmark ->
                            Row(
                                modifier = glidingRow(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(Modifier.weight(1f)) {
                                    ListRow(
                                        overline = "Chapter ${bookmark.chapterIndex + 1}, ${bookmark.chapterTitle}",
                                        text = bookmark.excerpt,
                                        highlighted = false,
                                        palette = palette
                                    ) { onJump(ReadingPosition(bookmark.chapterIndex, bookmark.scrollOffset)) }
                                }
                                Icon(
                                    ShabekiIcons.DeleteOutline,
                                    contentDescription = "Remove bookmark",
                                    tint = palette.inkMuted,
                                    modifier = Modifier
                                        .clickable(role = Role.Button, onClickLabel = "Remove bookmark") { onRemoveBookmark(bookmark) }
                                        .padding(10.dp)
                                        .size(22.dp)
                                )
                            }
                        }
                    }
                    3 -> {
                        if (highlights.isEmpty()) {
                            item(key = "no_highlights") {
                                Box(glidingRow()) {
                                    Hint("Long-press any passage while reading to highlight text or add a note.", palette)
                                }
                            }
                        }
                        items(highlights, key = { it.id }) { hl ->
                            val swatch = highlightSwatchColor(HighlightColor.fromId(hl.colorId))
                            Row(
                                modifier = glidingRow()
                                    .fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .padding(start = 4.dp, end = 6.dp)
                                        .size(10.dp)
                                        .clip(CircleShape)
                                        .background(swatch)
                                )
                                Box(Modifier.weight(1f)) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(8.dp))
                                            .clickable(role = Role.Button, onClickLabel = "Jump to note") {
                                                onJump(ReadingPosition(hl.chapterIndex, hl.itemIndex, hl.startChar))
                                            }
                                            .padding(horizontal = 8.dp, vertical = 10.dp)
                                    ) {
                                        val chLabel = hl.chapterTitle.ifBlank { "Chapter ${hl.chapterIndex + 1}" }
                                        Text(
                                            text = "Ch. ${hl.chapterIndex + 1}, $chLabel",
                                            style = SMALL.copy(
                                                fontFamily = if (containsBengaliScript(chLabel)) HindSiliguriFamily else IbmPlexSansFamily
                                            ),
                                            color = palette.accent,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Spacer(Modifier.height(2.dp))
                                        Text(
                                            text = "“${hl.selectedText}”",
                                            style = LABEL.copy(
                                                fontFamily = if (containsBengaliScript(hl.selectedText)) HindSiliguriFamily else IbmPlexSansFamily
                                            ),
                                            color = palette.inkPrimary,
                                            maxLines = 3,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        if (hl.note.isNotBlank()) {
                                            Spacer(Modifier.height(4.dp))
                                            Text(
                                                text = hl.note,
                                                style = LABEL.copy(
                                                    fontSize = 13.sp,
                                                    fontStyle = FontStyle.Italic,
                                                    fontFamily = if (containsBengaliScript(hl.note)) HindSiliguriFamily else IbmPlexSansFamily
                                                ),
                                                color = palette.inkMuted,
                                                maxLines = 4,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }
                                Icon(
                                    ShabekiIcons.EditNote,
                                    contentDescription = "Edit note",
                                    tint = palette.inkMuted,
                                    modifier = Modifier
                                        .clickable(role = Role.Button, onClickLabel = "Edit note") { onEditHighlightNote(hl) }
                                        .padding(8.dp)
                                        .size(22.dp)
                                )
                                Icon(
                                    ShabekiIcons.DeleteOutline,
                                    contentDescription = "Delete highlight",
                                    tint = palette.inkMuted,
                                    modifier = Modifier
                                        .clickable(role = Role.Button, onClickLabel = "Delete highlight") { onDeleteHighlight(hl) }
                                        .padding(8.dp)
                                        .size(22.dp)
                                )
                            }
                        }
                    }
                    else -> {
                        if (query.trim().length >= 2 && hits.isEmpty()) {
                            item { Hint("No matches found.", palette) }
                        }
                        items(hits) { hit ->
                            ListRow(
                                overline = chapters.getOrNull(hit.chapter)?.title.orEmpty(),
                                text = hit.snippet,
                                highlighted = false,
                                palette = palette
                            ) { onJump(ReadingPosition(hit.chapter, hit.paragraph + 1, hit.charOffset)) }
                        }
                    }
                }
                item { Spacer(Modifier.height(16.dp)) }
            }
            }
            }
        }
    }
}

@Composable
internal fun NoteEditorDialog(
    selectedQuote: String,
    initialNote: String,
    initialColor: HighlightColor,
    palette: ReaderPalette,
    onSave: (String, HighlightColor) -> Unit,
    onDelete: (() -> Unit)? = null,
    onDismiss: () -> Unit
) {
    var noteText by remember { mutableStateOf(initialNote) }
    var color by remember { mutableStateOf(initialColor) }

    PaperDialog(
        onDismissRequest = onDismiss,
        containerColor = palette.barBg,
        titleContentColor = palette.inkPrimary,
        textContentColor = palette.inkPrimary,
        title = { Text("Note & Highlight", style = LABEL.copy(fontSize = 18.sp, fontWeight = FontWeight.SemiBold)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = "“${selectedQuote.trim()}”",
                    style = LABEL.copy(
                        fontSize = 13.sp,
                        fontStyle = FontStyle.Italic,
                        fontFamily = if (containsBengaliScript(selectedQuote)) HindSiliguriFamily else IbmPlexSansFamily
                    ),
                    color = palette.inkMuted,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis
                )
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    HighlightColor.entries.forEach { opt ->
                        val selected = opt == color
                        Box(
                            modifier = Modifier
                                .size(if (selected) 34.dp else 28.dp)
                                .clip(CircleShape)
                                .background(highlightSwatchColor(opt))
                                .semantics { contentDescription = opt.label }
                                .clickable(role = Role.Button, onClickLabel = opt.label) { color = opt }
                        )
                    }
                }
                LedgerTextField(
                    value = noteText,
                    onValueChange = { noteText = it },
                    placeholder = { Text("Write a short margin note (optional)", style = LABEL) },
                    minLines = 3,
                    maxLines = 6,
                    textStyle = LABEL,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = palette.inkPrimary,
                        unfocusedTextColor = palette.inkPrimary,
                        focusedBorderColor = palette.accent,
                        unfocusedBorderColor = palette.rule,
                        cursorColor = palette.accent
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            PrintedButton(onClick = { onSave(noteText.trim(), color) }) {
                Text("Save", style = LABEL.copy(fontWeight = FontWeight.Bold))
            }
        },
        dismissButton = {
            Row {
                if (onDelete != null) {
                    PrintedButton(onClick = onDelete) {
                        Text("Delete", style = LABEL, color = palette.inkMuted)
                    }
                }
                PrintedButton(onClick = onDismiss) {
                    Text("Cancel", style = LABEL, color = palette.inkMuted)
                }
            }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun DictionaryLookupSheet(
    queryWord: String,
    isLoading: Boolean,
    result: DictionaryResult?,
    palette: ReaderPalette,
    onRetry: () -> Unit,
    onDismiss: () -> Unit
) {
    PaperSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = palette.barBg,
        contentColor = palette.inkPrimary
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 520.dp)
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "Dictionary",
                style = SMALL.copy(fontWeight = FontWeight.Bold),
                color = palette.accent
            )
            when {
                isLoading -> {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.padding(vertical = 18.dp)
                    ) {
                        ShabekiBusy(color = palette.accent, strokeWidth = 2.dp, modifier = Modifier.size(20.dp))
                        Text("Looking up “$queryWord”…", style = LABEL, color = palette.inkMuted)
                    }
                }
                result is DictionaryResult.Success -> {
                    val entry = result.entry
                    Column {
                        Text(
                            text = stylizeScriptText(entry.word, useSerif = true),
                            style = TextStyle(
                                fontFamily = NewsreaderFamily,
                                fontStyle = FontStyle.Italic,
                                fontSize = 24.sp,
                                lineHeight = 30.sp
                            ).forScript(entry.word, useSerif = true),
                            color = palette.inkPrimary
                        )
                        if (!entry.phonetic.isNullOrBlank()) {
                            Text(
                                text = entry.phonetic,
                                style = LABEL.copy(fontSize = 14.sp),
                                color = palette.inkMuted
                            )
                        }
                    }
                    HorizontalDivider(thickness = 1.dp, color = palette.rule)
                    entry.meanings.forEach { meaning ->
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            if (meaning.partOfSpeech.isNotBlank()) {
                                Text(
                                    text = meaning.partOfSpeech,
                                    style = SMALL.copy(fontWeight = FontWeight.Bold),
                                    color = palette.accent
                                )
                            }
                            meaning.definitions.forEachIndexed { idx, def ->
                                Text(
                                    text = "${idx + 1}. ${def.definition}",
                                    style = LABEL.copy(lineHeight = 20.sp),
                                    color = palette.inkPrimary
                                )
                                if (!def.example.isNullOrBlank()) {
                                    Text(
                                        text = "“${def.example}”",
                                        style = LABEL.copy(fontSize = 13.sp, fontStyle = FontStyle.Italic),
                                        color = palette.inkMuted,
                                        modifier = Modifier.padding(start = 12.dp)
                                    )
                                }
                            }
                        }
                    }
                }
                result is DictionaryResult.Offline -> {
                    Text(result.message, style = LABEL.copy(lineHeight = 20.sp), color = palette.inkPrimary)
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(palette.accent)
                            .clickable(role = Role.Button, onClickLabel = "Retry dictionary lookup", onClick = onRetry)
                            .padding(horizontal = 16.dp, vertical = 10.dp)
                    ) {
                        Text("Retry", style = LABEL.copy(fontWeight = FontWeight.Bold), color = palette.onAccent)
                    }
                }
                result is DictionaryResult.NotFound -> {
                    Text(result.message, style = LABEL.copy(lineHeight = 20.sp), color = palette.inkPrimary)
                }
                result is DictionaryResult.UnsupportedScript -> {
                    Text(result.message, style = LABEL.copy(lineHeight = 20.sp), color = palette.inkPrimary)
                }
                result is DictionaryResult.Error -> {
                    Text(result.message, style = LABEL.copy(lineHeight = 20.sp), color = palette.inkPrimary)
                }
            }
        }
    }
}

@Composable
private fun Hint(text: String, palette: ReaderPalette) {
    Text(text, style = LABEL, color = palette.inkMuted, modifier = Modifier.padding(vertical = 16.dp))
}

@Composable
private fun ListRow(
    overline: String,
    text: String,
    highlighted: Boolean,
    palette: ReaderPalette,
    onClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(if (highlighted) palette.chipBg else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 10.dp)
    ) {
        Text(
            stylizeScriptText(overline),
            style = SMALL.forScript(overline),
            color = palette.accent,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(Modifier.width(2.dp))
        Text(
            stylizeScriptText(text),
            style = LABEL.copy(
                fontWeight = if (highlighted) FontWeight.SemiBold else FontWeight.Normal,
                lineHeight = if (containsBengaliScript(text)) 22.sp else 20.sp
            ).forScript(text),
            color = palette.inkPrimary,
            maxLines = 3,
            overflow = TextOverflow.Ellipsis
        )
    }
}
