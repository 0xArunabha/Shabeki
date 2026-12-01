package com.kissa.player.ui.reader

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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kissa.player.data.db.BookBookmarkEntity
import com.kissa.player.data.model.BookChapter
import com.kissa.player.data.model.PageTurnStyle
import com.kissa.player.data.model.ReaderFont
import com.kissa.player.data.model.ReaderLayout
import com.kissa.player.data.model.ReaderMargin
import com.kissa.player.data.model.ReaderPrefs
import com.kissa.player.data.model.ReaderSpacing
import com.kissa.player.data.model.ReaderSurfaceTheme
import com.kissa.player.data.model.ReadingPosition
import com.kissa.player.ui.theme.IbmPlexSansFamily
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

private val LABEL = TextStyle(fontFamily = IbmPlexSansFamily, fontSize = 14.sp)
private val SMALL = TextStyle(fontFamily = IbmPlexSansFamily, fontSize = 12.sp)

@Composable
private fun RowScope.Choice(label: String, selected: Boolean, palette: ReaderPalette, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .weight(1f)
            .clip(RoundedCornerShape(8.dp))
            .background(if (selected) palette.accent else palette.chipBg)
            .clickable(onClick = onClick)
            .padding(vertical = 12.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(label, style = LABEL, color = if (selected) palette.onAccent else palette.inkPrimary, maxLines = 1)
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
        Switch(
            checked = checked,
            onCheckedChange = onChange,
            colors = SwitchDefaults.colors(checkedTrackColor = palette.accent, checkedThumbColor = palette.onAccent)
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ReaderSettingsSheet(
    prefs: ReaderPrefs,
    theme: ReaderSurfaceTheme,
    fontSizeSp: Int,
    palette: ReaderPalette,
    onChangePrefs: (ReaderPrefs) -> Unit,
    onSelectTheme: (ReaderSurfaceTheme) -> Unit,
    onChangeFontSize: (Int) -> Unit,
    onDismiss: () -> Unit
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = palette.barBg,
        contentColor = palette.inkPrimary
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 540.dp)
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            ChoiceRow("Paper", ReaderSurfaceTheme.entries, theme, { it.label }, palette, onSelectTheme)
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
            }
            ToggleRow("Justify text", prefs.justify, palette) { onChangePrefs(prefs.copy(justify = it)) }
            ToggleRow("Keep screen awake", prefs.keepScreenOn, palette) {
                onChangePrefs(prefs.copy(keepScreenOn = it))
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ReaderContentsSheet(
    bookTitle: String,
    chapters: List<BookChapter>,
    currentChapter: Int,
    bookmarks: List<BookBookmarkEntity>,
    initialTab: Int,
    query: String,
    onQueryChange: (String) -> Unit,
    palette: ReaderPalette,
    onJump: (ReadingPosition) -> Unit,
    onRemoveBookmark: (BookBookmarkEntity) -> Unit,
    onDismiss: () -> Unit
) {
    var tab by remember { mutableIntStateOf(initialTab) }
    val hits by produceState(emptyList<SearchHit>(), query, chapters) {
        delay(250)
        value = withContext(Dispatchers.Default) { searchBook(chapters, query) }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = palette.barBg,
        contentColor = palette.inkPrimary
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 560.dp)
                .navigationBarsPadding()
                .padding(horizontal = 18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                bookTitle,
                style = LABEL.copy(fontSize = 18.sp),
                color = palette.inkPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Choice("Chapters", tab == 0, palette) { tab = 0 }
                Choice("Bookmarks", tab == 1, palette) { tab = 1 }
                Choice("Search", tab == 2, palette) { tab = 2 }
            }
            if (tab == 2) {
                OutlinedTextField(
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
            HorizontalDivider(thickness = 1.dp, color = palette.rule)

            // The chapter list opens at the chapter being read.
            val listState = key(tab) {
                rememberLazyListState(if (tab == 0) (currentChapter - 2).coerceAtLeast(0) else 0)
            }
            LazyColumn(state = listState, modifier = Modifier.fillMaxWidth()) {
                when (tab) {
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
                            item { Hint("Tap the bookmark icon while reading to save your place.", palette) }
                        }
                        items(bookmarks) { bookmark ->
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(Modifier.weight(1f)) {
                                    ListRow(
                                        overline = "Chapter ${bookmark.chapterIndex + 1} · ${bookmark.chapterTitle}",
                                        text = bookmark.excerpt,
                                        highlighted = false,
                                        palette = palette
                                    ) { onJump(ReadingPosition(bookmark.chapterIndex, bookmark.scrollOffset)) }
                                }
                                Icon(
                                    Icons.Outlined.DeleteOutline,
                                    contentDescription = "Remove bookmark",
                                    tint = palette.inkMuted,
                                    modifier = Modifier
                                        .clickable { onRemoveBookmark(bookmark) }
                                        .padding(10.dp)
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
        Text(overline, style = SMALL, color = palette.accent, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Spacer(Modifier.width(2.dp))
        Text(
            text,
            style = LABEL.copy(fontWeight = if (highlighted) FontWeight.SemiBold else FontWeight.Normal),
            color = palette.inkPrimary,
            maxLines = 3,
            overflow = TextOverflow.Ellipsis
        )
    }
}
