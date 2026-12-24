package com.shabeki.player.ui.screens

import android.graphics.drawable.BitmapDrawable
import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.palette.graphics.Palette
import coil.imageLoader
import coil.request.ImageRequest
import com.shabeki.player.data.model.BookItem
import com.shabeki.player.data.model.BookMediaType
import com.shabeki.player.data.model.BookProgress
import com.shabeki.player.data.model.BookShelf
import com.shabeki.player.data.model.BookShelfSort
import com.shabeki.player.data.model.LibraryOrganization
import com.shabeki.player.data.model.ShelfFilter
import com.shabeki.player.ui.components.BrassRail
import com.shabeki.player.ui.components.DividerTab
import com.shabeki.player.ui.components.FadeSwap
import com.shabeki.player.ui.components.KeyDefaults
import com.shabeki.player.ui.components.KeyFinish
import com.shabeki.player.ui.components.LedgerTextField
import com.shabeki.player.ui.components.ObiBand
import com.shabeki.player.ui.components.PaperDialog
import com.shabeki.player.ui.components.PaperMenu
import com.shabeki.player.ui.components.PrintedButton
import com.shabeki.player.ui.components.ShabekiIcons
import com.shabeki.player.ui.components.ShabekiKey
import com.shabeki.player.ui.components.currentPartColors
import com.shabeki.player.ui.components.dividerTabsRule
import com.shabeki.player.ui.components.glidingRow
import com.shabeki.player.ui.components.roomSurface
import com.shabeki.player.ui.theme.IbmPlexSansFamily
import com.shabeki.player.ui.theme.LocalShabekiColors
import com.shabeki.player.ui.theme.LocalShabekiTypography
import com.shabeki.player.ui.theme.NewsreaderFamily
import com.shabeki.player.ui.theme.obiInkFor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

private val ObiPaperInk = Color(0xFFF3ECDD)
private val ObiPaperMuted = Color(0xFFE6DCCB)

/**
 * The Dostoy library: divider tabs over a shelf. Books you are reading sit in ruled rows with a
 * page-edge bar; everything else stands in a cover grid on brass rails. Picking a tab deals the
 * shelf again, and tapping a cover pulls it out and slides its obi band up with what you can do.
 */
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
    measuredWpm: Int = 220,
    onResumeBook: ((BookItem) -> Unit)? = null,
    shelves: List<BookShelf> = emptyList(),
    notesCount: Int = 0,
    onOpenNotesNotebook: () -> Unit = {},
    onOpenBookShelf: (String) -> Unit = {},
    onCreateBookShelf: (name: String, note: String) -> Unit = { _, _ -> }
) {
    val colors = LocalShabekiColors.current
    val typo = LocalShabekiTypography.current
    val parts = currentPartColors()
    var filter by remember { mutableStateOf(ShelfFilter.ALL) }
    var sort by remember { mutableStateOf(BookShelfSort.RECENT) }
    var showSortMenu by remember { mutableStateOf(false) }
    var showCreateShelfDialog by remember { mutableStateOf(false) }
    var pulledId by remember { mutableStateOf<String?>(null) }
    var sheetBook by remember { mutableStateOf<BookItem?>(null) }

    val filtered = remember(savedBooks, filter, sort, bookProgressMap, measuredWpm) {
        LibraryOrganization.filterAndSortBooks(
            savedBooks = savedBooks,
            progressMap = bookProgressMap,
            filter = filter,
            sort = sort,
            measuredWpm = measuredWpm
        )
    }
    val rows = remember(filtered, filter, bookProgressMap) {
        when (filter) {
            ShelfFilter.ALL -> filtered.filter { b ->
                bookProgressMap[b.id]?.let { !it.isFinished && it.progressFraction > 0.001f } == true
            }
            ShelfFilter.READING -> filtered
            else -> emptyList()
        }
    }
    val allTabAudiobooks = remember(filtered, rows, filter, bookProgressMap) {
        if (filter == ShelfFilter.ALL) {
            val inRows = rows.mapTo(HashSet()) { it.id }
            val candidates = filtered.filter {
                it.id !in inRows &&
                    it.mediaType == BookMediaType.AUDIOBOOK &&
                    bookProgressMap[it.id]?.isFinished != true
            }
            if (candidates.size >= 2) candidates else emptyList()
        } else {
            emptyList()
        }
    }
    val finishedRows = remember(filtered, rows, allTabAudiobooks, filter, bookProgressMap) {
        when (filter) {
            ShelfFilter.ALL, ShelfFilter.EBOOK -> {
                val excluded = rows.mapTo(HashSet()) { it.id }
                allTabAudiobooks.forEach { excluded += it.id }
                filtered.filter { it.id !in excluded && bookProgressMap[it.id]?.isFinished == true }
            }
            else -> emptyList()
        }
    }
    val gridBooks = remember(filtered, rows, allTabAudiobooks, finishedRows, filter) {
        when (filter) {
            ShelfFilter.READING, ShelfFilter.AUDIOBOOK -> emptyList()
            else -> {
                val excluded = rows.mapTo(HashSet()) { it.id }
                allTabAudiobooks.forEach { excluded += it.id }
                finishedRows.forEach { excluded += it.id }
                filtered.filterNot { it.id in excluded }
            }
        }
    }
    val audiobookRows = remember(filtered, filter) {
        if (filter == ShelfFilter.AUDIOBOOK) filtered else emptyList()
    }

    fun pick(book: BookItem) {
        if (pulledId == book.id) {
            pulledId = null
        } else {
            pulledId = book.id
            sheetBook = book
        }
    }

    BackHandler(enabled = pulledId != null) { pulledId = null }

    Box(modifier = modifier.fillMaxSize().roomSurface()) {
        Column(modifier = Modifier.fillMaxSize()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 20.dp, end = 20.dp, top = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                    Text(
                        text = "Library",
                        style = TextStyle(fontFamily = NewsreaderFamily, fontWeight = FontWeight.Medium, fontSize = 28.sp, lineHeight = 32.sp),
                        color = colors.onSurface
                    )
                    Text(
                        text = "Downloads and reading progress",
                        style = typo.body.copy(fontSize = 13.sp, lineHeight = 17.sp),
                        color = colors.onSurfaceVariant,
                        modifier = Modifier.padding(top = 2.dp)
                    )
                }
                Row(
                    modifier = Modifier.padding(top = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    ShabekiKey(
                        onClick = onOpenNotesNotebook,
                        finish = KeyFinish.Cap,
                        contentPadding = KeyDefaults.CompactPadding,
                        onClickLabel = if (notesCount > 0) "Open notes, $notesCount saved" else "Open notes"
                    ) {
                        Icon(ShabekiIcons.EditNote, contentDescription = null, tint = parts.capInk, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(5.dp))
                        Text(
                            text = if (notesCount > 0) "Notes ($notesCount)" else "Notes",
                            style = typo.bodyMedium.copy(fontSize = 13.sp, fontWeight = FontWeight.SemiBold),
                            color = parts.capInk,
                            maxLines = 1
                        )
                    }
                    ShabekiKey(
                        onClick = onImportLocalBook,
                        finish = KeyFinish.Ivory,
                        contentPadding = KeyDefaults.CompactPadding,
                        onClickLabel = "Import EPUB or TXT books"
                    ) {
                        Icon(ShabekiIcons.Add, contentDescription = null, tint = parts.keyInk, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(5.dp))
                        Text(
                            text = "Import",
                            style = typo.bodyMedium.copy(fontSize = 13.sp, fontWeight = FontWeight.SemiBold),
                            color = parts.keyInk,
                            maxLines = 1
                        )
                    }
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp)
                    .height(48.dp)
                    .dividerTabsRule(colors.outlineVariant)
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.Bottom
            ) {
                ShelfFilter.entries.forEach { tab ->
                    DividerTab(
                        label = AnnotatedString(tab.label),
                        selected = tab == filter,
                        onClick = {
                            if (tab != filter) {
                                filter = tab
                                pulledId = null
                            }
                        }
                    )
                }
            }

            FadeSwap(targetState = filter == ShelfFilter.SHELVES, label = "shelfControls") { onShelvesTab ->
            if (onShelvesTab) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    ShabekiKey(
                        onClick = { showCreateShelfDialog = true },
                        finish = KeyFinish.Ivory,
                        contentPadding = KeyDefaults.CompactPadding,
                        onClickLabel = "New shelf"
                    ) {
                        Icon(ShabekiIcons.Add, contentDescription = null, tint = parts.keyInk, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(5.dp))
                        Text(
                            text = "New shelf",
                            style = typo.bodyMedium.copy(fontSize = 13.sp, fontWeight = FontWeight.SemiBold),
                            color = parts.keyInk
                        )
                    }
                    Text(
                        text = if (shelves.size == 1) "1 shelf" else "${shelves.size} shelves",
                        style = typo.body.copy(fontSize = 13.sp),
                        color = colors.onSurfaceVariant
                    )
                }
            } else {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(44.dp)
                    .padding(start = 12.dp, end = 20.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box {
                    Row(
                        modifier = Modifier
                            .height(44.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .clickable(role = Role.Button, onClickLabel = "Change sort order") { showSortMenu = true }
                            .padding(horizontal = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = buildAnnotatedString {
                                append("Sort by ")
                                withStyle(SpanStyle(fontWeight = FontWeight.SemiBold, color = colors.onSurface)) { append(sort.label) }
                            },
                            style = typo.body.copy(fontSize = 13.sp),
                            color = colors.onSurfaceVariant,
                            maxLines = 1
                        )
                        Icon(
                            imageVector = ShabekiIcons.KeyboardArrowDown,
                            contentDescription = null,
                            tint = colors.onSurfaceVariant,
                            modifier = Modifier.padding(start = 2.dp).size(16.dp)
                        )
                    }
                    PaperMenu(
                        expanded = showSortMenu,
                        onDismissRequest = { showSortMenu = false }
                    ) {
                        Text(
                            text = "Sort by",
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
                                    { Icon(ShabekiIcons.Check, contentDescription = null, tint = colors.primary, modifier = Modifier.size(16.dp)) }
                                } else null,
                                onClick = {
                                    sort = sortOpt
                                    showSortMenu = false
                                }
                            )
                        }
                    }
                }
                Text(
                    text = if (filtered.size == 1) "1 book" else "${filtered.size} books",
                    style = typo.body.copy(fontSize = 13.sp),
                    color = colors.onSurfaceVariant
                )
            }
            }
            }

            // Keyed by tab, so a new tab lays the shelf out and deals it again.
            key(filter) {
                var dealt by remember { mutableStateOf(false) }
                LaunchedEffect(Unit) {
                    delay(1600L)
                    dealt = true
                }
                LazyColumn(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentPadding = PaddingValues(bottom = 132.dp)
                ) {
                    if (filter == ShelfFilter.SHELVES) {
                        if (shelves.isEmpty()) {
                            item(key = "shelves_empty") {
                                Column(
                                    modifier = Modifier
                                        .dostoyRise(delayMs = 60, enabled = !dealt, durationMs = 520)
                                        .fillMaxWidth()
                                        .padding(start = 20.dp, end = 20.dp, top = 24.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Text(
                                        text = "No shelves yet",
                                        style = TextStyle(fontFamily = NewsreaderFamily, fontWeight = FontWeight.Medium, fontSize = 22.sp, lineHeight = 27.sp),
                                        color = colors.onSurface
                                    )
                                    Text(
                                        text = "Group books into reading lists you want to keep.",
                                        style = typo.body,
                                        color = colors.onSurfaceVariant
                                    )
                                    ShabekiKey(
                                        onClick = { showCreateShelfDialog = true },
                                        finish = KeyFinish.Ivory,
                                        modifier = Modifier.padding(top = 6.dp),
                                        onClickLabel = "New shelf"
                                    ) {
                                        Text(
                                            text = "New shelf",
                                            style = typo.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                            color = parts.keyInk
                                        )
                                    }
                                }
                            }
                        } else {
                            val pairs = shelves.chunked(2)
                            itemsIndexed(pairs, key = { _, pair -> "bshelf_pair_${pair.first().id}" }) { pairIndex, pair ->
                                Row(
                                    modifier = glidingRow()
                                        .dostoyDealIn(
                                            index = pairIndex,
                                            enabled = !dealt && pairIndex < 5,
                                            baseDelayMs = 60,
                                            fromX = (-20).dp,
                                            turn = 0f
                                        )
                                        .fillMaxWidth()
                                        .padding(horizontal = 20.dp, vertical = 7.dp),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    pair.forEach { shelf ->
                                        BookShelfMosaicCard(
                                            shelf = shelf,
                                            onClick = { onOpenBookShelf(shelf.id) },
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                    if (pair.size == 1) Spacer(Modifier.weight(1f))
                                }
                            }
                        }
                    } else {
                    if (filtered.isEmpty()) {
                        item(key = "shelf_empty") {
                            Box(modifier = Modifier.dostoyRise(delayMs = 60, enabled = !dealt, durationMs = 520)) {
                                EmptyShelf(onBrowseCatalog = onBrowseCatalog, onImportLocalBook = onImportLocalBook)
                            }
                        }
                    }
                    if (rows.isNotEmpty()) {
                        item(key = "h_rows") { ShelfHeading("Reading now", topPadding = 10.dp) }
                        itemsIndexed(rows, key = { _, b -> "row_${b.id}" }) { index, book ->
                            Box(modifier = glidingRow()) {
                                ReadingRow(
                                    book = book,
                                    progress = bookProgressMap[book.id],
                                    index = index,
                                    animate = !dealt && index < 6,
                                    onClick = { onOpenBookDetail(book) }
                                )
                            }
                        }
                    }
                    if (allTabAudiobooks.isNotEmpty()) {
                        item(key = "h_all_audio") {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                ShelfHeading("Audiobooks", topPadding = 14.dp)
                                DeskAudiobookPlatesShelf(
                                    books = allTabAudiobooks,
                                    keyPrefix = "shelf_all_ab",
                                    onOpenBook = onOpenBookDetail,
                                    horizontalPadding = 20.dp
                                )
                            }
                        }
                    }
                    if (audiobookRows.isNotEmpty()) {
                        item(key = "h_audio_list") { ShelfHeading("Audiobooks", topPadding = 10.dp) }
                        itemsIndexed(audiobookRows, key = { _, b -> "ab_row_${b.id}" }) { index, book ->
                            Box(modifier = glidingRow()) {
                                AudiobookShelfRow(
                                    book = book,
                                    progress = bookProgressMap[book.id],
                                    isOffline = book.id in offlineBookIds,
                                    index = index,
                                    animate = !dealt && index < 6,
                                    onClick = { onOpenBookDetail(book) }
                                )
                            }
                        }
                    }
                    if (gridBooks.isNotEmpty()) {
                        item(key = "h_grid") {
                            ShelfHeading(
                                text = "Saved",
                                topPadding = 14.dp
                            )
                        }
                        val shelves = gridBooks.chunked(4)
                        shelves.forEachIndexed { shelfIndex, shelf ->
                            item(key = "shelf_$shelfIndex") {
                                CoverGridShelf(
                                    books = shelf,
                                    firstIndex = shelfIndex * 4,
                                    pulledId = pulledId,
                                    animate = !dealt && shelfIndex < 3,
                                    firstShelf = shelfIndex == 0,
                                    onPick = ::pick
                                )
                            }
                        }
                    }
                    if (finishedRows.isNotEmpty()) {
                        item(key = "h_finished_list") { ShelfHeading("Finished", topPadding = 18.dp) }
                        itemsIndexed(finishedRows, key = { _, b -> "fin_row_${b.id}" }) { index, book ->
                            Box(modifier = glidingRow()) {
                                FinishedBookIndexRow(
                                    book = book,
                                    index = index,
                                    animate = !dealt && index < 8,
                                    onClick = { onOpenBookDetail(book) }
                                )
                            }
                        }
                    }
                    }
                }
            }
        }

        if (showCreateShelfDialog) {
            var newShelfName by remember { mutableStateOf("") }
            var newShelfNote by remember { mutableStateOf("") }
            PaperDialog(
                onDismissRequest = { showCreateShelfDialog = false },
                title = {
                    Text(
                        text = "New shelf",
                        style = typo.editorialSubhead,
                        color = colors.onSurface
                    )
                },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        LedgerTextField(
                            value = newShelfName,
                            onValueChange = { newShelfName = it },
                            label = { Text("Shelf name") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        LedgerTextField(
                            value = newShelfNote,
                            onValueChange = { newShelfNote = it },
                            label = { Text("Note (optional)") },
                            maxLines = 3,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                },
                confirmButton = {
                    PrintedButton(
                        enabled = newShelfName.isNotBlank(),
                        onClick = {
                            onCreateBookShelf(newShelfName, newShelfNote)
                            showCreateShelfDialog = false
                        }
                    ) {
                        Text("Create")
                    }
                },
                dismissButton = {
                    PrintedButton(onClick = { showCreateShelfDialog = false }) {
                        Text("Cancel")
                    }
                }
            )
        }

        // Scrim: tapping anywhere off the band puts the book back.
        if (pulledId != null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clickable(
                        interactionSource = rememberQuietInteraction(),
                        indication = null,
                        onClickLabel = "Put the book back"
                    ) { pulledId = null }
            )
        }

        PulledBookBand(
            book = sheetBook,
            shown = pulledId != null,
            progress = sheetBook?.let { bookProgressMap[it.id] },
            isOffline = sheetBook?.id in offlineBookIds,
            isDownloading = sheetBook?.id in downloadingBookIds,
            onPrimary = { book ->
                pulledId = null
                val p = bookProgressMap[book.id]
                if (onResumeBook != null && p != null && p.progressFraction > 0.001f && !p.isFinished) onResumeBook(book) else onOpenBookDetail(book)
            },
            onDetails = { book ->
                pulledId = null
                onOpenBookDetail(book)
            },
            onToggleOffline = onToggleOfflineBook,
            onRemove = { book ->
                pulledId = null
                onToggleSaveBook(book)
            },
            onClose = { pulledId = null },
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(start = 12.dp, end = 12.dp, bottom = 12.dp)
        )
    }
}

@Composable
private fun ShelfHeading(text: String, topPadding: androidx.compose.ui.unit.Dp) {
    val colors = LocalShabekiColors.current
    Text(
        text = text,
        style = TextStyle(fontFamily = NewsreaderFamily, fontWeight = FontWeight.Medium, fontSize = 18.sp, lineHeight = 22.sp),
        color = colors.onSurface,
        modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = topPadding, bottom = 4.dp)
    )
}

/** A book in progress: its cover, where you are, and the page edge with your ribbon in it. */
@Composable
private fun ReadingRow(
    book: BookItem,
    progress: BookProgress?,
    index: Int,
    animate: Boolean,
    onClick: () -> Unit
) {
    val colors = LocalShabekiColors.current
    val fraction = if (progress?.isFinished == true) 1f else (progress?.progressFraction ?: 0f).coerceIn(0f, 1f)
    val pct = (fraction * 100f).roundToInt()
    val chapters = book.chapterCount
    val place = when {
        progress?.isFinished == true -> "Finished"
        chapters > 0 && progress != null -> "Chapter ${(progress.chapterIndex + 1).coerceAtMost(chapters)} of $chapters"
        book.mediaType == BookMediaType.AUDIOBOOK -> "Audiobook"
        else -> "In progress"
    }
    val fill = remember { Animatable(if (animate) 0f else 1f) }
    LaunchedEffect(Unit) {
        if (fill.value < 1f) fill.animateTo(1f, tween(900, delayMillis = 380 + index * 90, easing = CubicBezierEasing(0.2f, 0f, 0f, 1f)))
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(104.dp)
            .dostoyDealIn(index = index, enabled = animate, baseDelayMs = 100, fromX = (-24).dp, turn = 0f, staggerMs = 90, durationMs = 620)
            .clickable(role = Role.Button, onClickLabel = "Open ${book.title}", onClick = onClick)
            .semantics(mergeDescendants = true) { contentDescription = "${book.title} by ${book.author}, $pct% read" }
            .drawBehind {
                val hair = 1.dp.toPx()
                drawRect(colors.outlineVariant, topLeft = Offset(20.dp.toPx(), size.height - hair), size = Size(size.width - 40.dp.toPx(), hair))
            }
            .padding(horizontal = 20.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Box(
            modifier = Modifier
                .size(width = 60.dp, height = 90.dp)
                .drawBehind {
                    drawRect(
                        Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.3f), Color.Transparent), startY = size.height - 6.dp.toPx(), endY = size.height + 6.dp.toPx()),
                        topLeft = Offset(3.dp.toPx(), size.height - 6.dp.toPx()),
                        size = Size(size.width - 6.dp.toPx(), 12.dp.toPx())
                    )
                }
                .clip(RoundedCornerShape(topStart = 1.dp, bottomStart = 1.dp, topEnd = 2.dp, bottomEnd = 2.dp))
        ) {
            BookCoverArtwork(book = book, modifier = Modifier.fillMaxSize())
            SpineCrease(Modifier.fillMaxHeight().width(4.dp))
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = book.title,
                style = TextStyle(fontFamily = NewsreaderFamily, fontWeight = FontWeight.Medium, fontSize = 18.sp, lineHeight = 22.sp),
                color = colors.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = book.author,
                style = TextStyle(fontFamily = IbmPlexSansFamily, fontSize = 13.sp, lineHeight = 17.sp),
                color = colors.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 2.dp)
            )
            PageEdgeProgress(
                fraction = fraction,
                modifier = Modifier.padding(top = 12.dp),
                ribbon = if (fraction < 0.1f) RibbonPale else RibbonGold,
                height = 6.dp,
                ribbonLength = 13.dp,
                reveal = { fill.value }
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 9.dp),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = place,
                    style = TextStyle(fontFamily = IbmPlexSansFamily, fontSize = 12.sp, lineHeight = 15.sp),
                    color = colors.onSurfaceVariant
                )
                Text(
                    text = "$pct%",
                    style = TextStyle(fontFamily = IbmPlexSansFamily, fontWeight = FontWeight.SemiBold, fontSize = 12.sp, lineHeight = 15.sp),
                    color = colors.onSurface
                )
            }
        }
    }
}

/** Listening row tailored for saved audiobooks: square cover, narrator, duration, and progress ribbon. */
@Composable
private fun AudiobookShelfRow(
    book: BookItem,
    progress: BookProgress?,
    isOffline: Boolean,
    index: Int,
    animate: Boolean,
    onClick: () -> Unit
) {
    val colors = LocalShabekiColors.current
    val typo = LocalShabekiTypography.current
    val fraction = if (progress?.isFinished == true) 1f else (progress?.progressFraction ?: 0f).coerceIn(0f, 1f)
    val voiceLine = book.narrator.takeIf { it.isNotBlank() }?.let { "Read by $it" } ?: book.author
    val meta = listOfNotNull(
        if (progress?.isFinished == true) "Finished" else null,
        if (book.totalDurationMs > 0L) formatHoursMinutes(book.totalDurationMs) else null,
        if (book.chapterCount > 1) "${book.chapterCount} ch" else null,
        if (isOffline) "On this phone" else null
    ).joinToString(", ")

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .dostoyDealIn(index = index, enabled = animate, baseDelayMs = 80, fromX = (-20).dp, turn = 0f, staggerMs = 70, durationMs = 520)
            .clickable(role = Role.Button, onClickLabel = "Open audiobook ${book.title}", onClick = onClick)
            .drawBehind {
                val hair = 1.dp.toPx()
                drawRect(colors.outlineVariant, topLeft = Offset(20.dp.toPx(), size.height - hair), size = Size(size.width - 40.dp.toPx(), hair))
            }
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Box(
            modifier = Modifier
                .size(66.dp)
                .clip(RoundedCornerShape(4.dp))
        ) {
            BookCoverArtwork(book = book, modifier = Modifier.fillMaxSize())
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(4.dp)
                    .size(20.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .drawBehind { drawRect(Color(0xB814100C)) },
                contentAlignment = Alignment.Center
            ) {
                Icon(ShabekiIcons.Headphones, contentDescription = null, tint = ObiPaperInk, modifier = Modifier.size(12.dp))
            }
        }
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(
                text = book.title,
                style = TextStyle(fontFamily = NewsreaderFamily, fontWeight = FontWeight.Medium, fontSize = 17.sp, lineHeight = 21.sp),
                color = colors.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = voiceLine,
                style = typo.body.copy(fontSize = 12.5.sp),
                color = colors.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (meta.isNotBlank()) {
                Text(
                    text = meta,
                    style = typo.monoMicro.copy(fontSize = 10.5.sp),
                    color = colors.outline,
                    maxLines = 1
                )
            }
            if (fraction > 0.01f) {
                PageEdgeProgress(
                    fraction = fraction,
                    modifier = Modifier.padding(top = 4.dp),
                    ribbon = if (fraction < 0.1f) RibbonPale else RibbonGold,
                    height = 5.dp,
                    ribbonLength = 10.dp
                )
            }
        }
        Icon(ShabekiIcons.ChevronRight, contentDescription = null, tint = colors.outline, modifier = Modifier.size(18.dp))
    }
}

/** Quiet archival index row for finished books. */
@Composable
private fun FinishedBookIndexRow(
    book: BookItem,
    index: Int,
    animate: Boolean,
    onClick: () -> Unit
) {
    val colors = LocalShabekiColors.current
    val typo = LocalShabekiTypography.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .dostoyDealIn(index = index, enabled = animate, baseDelayMs = 60, fromX = (-14).dp, turn = 0f, staggerMs = 55, durationMs = 460)
            .clickable(role = Role.Button, onClickLabel = "Open finished book ${book.title}", onClick = onClick)
            .drawBehind {
                val hair = 1.dp.toPx()
                drawRect(colors.outlineVariant, topLeft = Offset(20.dp.toPx(), size.height - hair), size = Size(size.width - 40.dp.toPx(), hair))
            }
            .padding(horizontal = 20.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(
            modifier = Modifier
                .size(width = 40.dp, height = 58.dp)
                .clip(RoundedCornerShape(topStart = 1.dp, bottomStart = 1.dp, topEnd = 2.dp, bottomEnd = 2.dp))
        ) {
            BookCoverArtwork(book = book, modifier = Modifier.fillMaxSize())
            SpineCrease(Modifier.fillMaxHeight().width(3.dp))
        }
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = book.title,
                style = TextStyle(fontFamily = NewsreaderFamily, fontWeight = FontWeight.Medium, fontSize = 16.sp, lineHeight = 20.sp),
                color = colors.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = book.author,
                style = typo.body.copy(fontSize = 12.5.sp),
                color = colors.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(ShabekiIcons.Check, contentDescription = null, tint = colors.primary, modifier = Modifier.size(15.dp))
            Text(
                text = "Finished",
                style = typo.monoMicro.copy(fontSize = 10.5.sp),
                color = colors.primary
            )
        }
    }
}

/** Four covers standing on one brass rail. The picked one lifts out of the row. */
@Composable
private fun CoverGridShelf(
    books: List<BookItem>,
    firstIndex: Int,
    pulledId: String?,
    animate: Boolean,
    firstShelf: Boolean,
    onPick: (BookItem) -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth().padding(top = if (firstShelf) 8.dp else 14.dp)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            for (slot in 0 until 4) {
                val book = books.getOrNull(slot)
                if (book == null) {
                    Spacer(Modifier.weight(1f))
                } else key(book.id) {
                val pulled = book.id == pulledId
                val dimmed = pulledId != null && !pulled
                val liftState = animateFloatAsState(
                    targetValue = if (pulled) 1f else 0f,
                    animationSpec = spring(dampingRatio = 0.55f, stiffness = 520f),
                    label = "coverLift"
                )
                val fadeState = animateFloatAsState(
                    targetValue = if (dimmed) 0.4f else 1f,
                    animationSpec = tween(300),
                    label = "coverDim"
                )
                // Stays raised over its neighbours until it has settled back into the row.
                val raised by remember { derivedStateOf { liftState.value > 0.01f } }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .aspectRatio(2f / 3f)
                        .zIndex(if (pulled || raised) 2f else 0f)
                        .dostoyDealIn(
                            index = firstIndex + slot,
                            enabled = animate,
                            baseDelayMs = 240,
                            fromX = 0.dp,
                            fromY = (-18).dp,
                            turn = -3f,
                            staggerMs = 55,
                            durationMs = 560,
                            easing = SnapDealEasing
                        )
                        .graphicsLayer {
                            val lift = liftState.value
                            translationY = -14.dp.toPx() * lift
                            val s = 1f + 0.08f * lift
                            scaleX = s
                            scaleY = s
                            rotationZ = -2f * lift
                            alpha = fadeState.value
                        }
                        .drawBehind {
                            val l = liftState.value.coerceIn(0f, 1.2f)
                            val drop = (10f + 18f * l) * density
                            drawRect(
                                Brush.verticalGradient(
                                    listOf(Color.Black.copy(alpha = 0.28f + 0.2f * l), Color.Transparent),
                                    startY = size.height - 8.dp.toPx(),
                                    endY = size.height + drop
                                ),
                                topLeft = Offset(3.dp.toPx(), size.height - 8.dp.toPx()),
                                size = Size(size.width - 6.dp.toPx(), 8.dp.toPx() + drop)
                            )
                        }
                        .clip(RoundedCornerShape(topStart = 1.dp, bottomStart = 1.dp, topEnd = 2.dp, bottomEnd = 2.dp))
                        .clickable(
                            role = Role.Button,
                            onClickLabel = if (pulled) "Put ${book.title} back" else "Pull out ${book.title}"
                        ) { onPick(book) }
                ) {
                    BookCoverArtwork(book = book, modifier = Modifier.fillMaxSize())
                    SpineCrease(Modifier.fillMaxHeight().width(5.dp))
                    if (book.mediaType == BookMediaType.AUDIOBOOK) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .padding(6.dp)
                                .size(22.dp)
                                .clip(RoundedCornerShape(11.dp))
                                .drawBehind { drawRect(Color(0x9E14100C)) },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(ShabekiIcons.Headphones, contentDescription = "Audiobook", tint = ObiPaperInk, modifier = Modifier.size(13.dp))
                        }
                    }
                }
                }
            }
        }
        BrassRail(
            modifier = Modifier
                .fillMaxWidth()
                .dostoyDrawRail(enabled = animate, delayMs = 160),
            height = 4.dp
        )
    }
}

/**
 * The obi band of the pulled book, slid up from the foot of the shelf: what it is, where you are
 * in it, and a key to open it. The band is printed in an ink taken from the cover.
 */
@Composable
private fun PulledBookBand(
    book: BookItem?,
    shown: Boolean,
    progress: BookProgress?,
    isOffline: Boolean,
    isDownloading: Boolean,
    onPrimary: (BookItem) -> Unit,
    onDetails: (BookItem) -> Unit,
    onToggleOffline: (BookItem) -> Unit,
    onRemove: (BookItem) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    val parts = currentPartColors()
    val typo = LocalShabekiTypography.current
    val slide = animateFloatAsState(
        targetValue = if (shown) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.72f, stiffness = 420f),
        label = "obiBand"
    )
    val away by remember { derivedStateOf { slide.value <= 0.001f } }
    if (book == null || (away && !shown)) return
    val ink by animateColorAsState(rememberCoverObiInk(book), animationSpec = tween(300), label = "obiInk")
    var menu by remember { mutableStateOf(false) }

    val inProgress = progress != null && progress.progressFraction > 0.001f && !progress.isFinished
    val pct = ((progress?.progressFraction ?: 0f) * 100f).roundToInt()
    val kind = if (book.mediaType == BookMediaType.AUDIOBOOK) "Audiobook" else book.sourceFormat.ifBlank { "EPUB" }
    val state = when {
        progress?.isFinished == true -> "finished"
        inProgress -> "$pct% read"
        book.mediaType == BookMediaType.AUDIOBOOK && book.totalDurationMs > 0L -> "about ${formatHoursMinutes(book.totalDurationMs)}"
        else -> "not started"
    }
    val meta = buildString {
        append(kind).append(", ").append(state)
        if (isOffline) append(", on this phone")
    }
    val action = when {
        inProgress && book.mediaType == BookMediaType.AUDIOBOOK -> "Listen"
        inProgress -> "Resume"
        else -> "Open"
    }

    ObiBand(
        ink = { ink },
        modifier = modifier
            .fillMaxWidth()
            .height(92.dp)
            .graphicsLayer {
                val t = slide.value
                translationY = (1f - t) * (size.height + 120.dp.toPx())
                shadowElevation = 10.dp.toPx() * t
                shape = RoundedCornerShape(3.dp)
                clip = false
            },
        ruleColor = ObiPaperInk.copy(alpha = 0.32f),
        contentPadding = PaddingValues(start = 12.dp, end = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(
            modifier = Modifier
                .size(width = 46.dp, height = 69.dp)
                .clip(RoundedCornerShape(topStart = 1.dp, bottomStart = 1.dp, topEnd = 2.dp, bottomEnd = 2.dp))
        ) {
            BookCoverArtwork(book = book, modifier = Modifier.fillMaxSize())
        }
        Column(
            modifier = Modifier
                .weight(1f)
                .clickable(role = Role.Button, onClickLabel = "Book details") { onDetails(book) }
        ) {
            Text(
                text = book.title,
                style = TextStyle(fontFamily = NewsreaderFamily, fontWeight = FontWeight.Medium, fontSize = 16.sp, lineHeight = 19.sp),
                color = ObiPaperInk,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = book.author,
                style = TextStyle(fontFamily = IbmPlexSansFamily, fontSize = 12.5.sp, lineHeight = 16.sp),
                color = ObiPaperMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = meta,
                style = TextStyle(fontFamily = IbmPlexSansFamily, fontSize = 12.sp, lineHeight = 15.sp),
                color = ObiPaperMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 2.dp)
            )
        }
        ShabekiKey(
            onClick = { onPrimary(book) },
            finish = KeyFinish.Ivory,
            contentPadding = KeyDefaults.CompactPadding,
            onClickLabel = "$action ${book.title}"
        ) {
            Text(
                text = action,
                style = typo.bodyMedium.copy(fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold),
                color = parts.keyInk
            )
        }
        Box {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(22.dp))
                    .clickable(role = Role.Button, onClickLabel = "More for ${book.title}") { menu = true },
                contentAlignment = Alignment.Center
            ) {
                Icon(ShabekiIcons.MoreVert, contentDescription = "More", tint = ObiPaperInk, modifier = Modifier.size(20.dp))
            }
            PaperMenu(expanded = menu, onDismissRequest = { menu = false }) {
                DropdownMenuItem(
                    text = { Text("Book details", style = typo.body) },
                    onClick = {
                        menu = false
                        onDetails(book)
                    }
                )
                if (book.mediaType != BookMediaType.AUDIOBOOK || isOffline || isDownloading) {
                    DropdownMenuItem(
                        text = {
                            Text(
                                text = when {
                                    isDownloading -> "Downloading…"
                                    isOffline -> "Remove from this phone"
                                    else -> "Keep on this phone"
                                },
                                style = typo.body
                            )
                        },
                        enabled = !isDownloading,
                        onClick = {
                            menu = false
                            onToggleOffline(book)
                        }
                    )
                }
                DropdownMenuItem(
                    text = { Text("Remove from library", style = typo.body) },
                    onClick = {
                        menu = false
                        onRemove(book)
                    }
                )
                DropdownMenuItem(
                    text = { Text("Put it back", style = typo.body) },
                    onClick = {
                        menu = false
                        onClose()
                    }
                )
            }
        }
    }
}

/** The obi ink for a book: from its cover image when it has one, else its printed cover's binding. */
@Composable
private fun rememberCoverObiInk(book: BookItem): Color {
    val fallback = remember(book.title) { printedCoverFor(book.title).board }
    var ink by remember(book.id) { mutableStateOf<Color?>(null) }
    val context = LocalContext.current
    LaunchedEffect(book.id, book.coverUri) {
        val uri = book.coverUri?.takeIf { it.isNotBlank() } ?: return@LaunchedEffect
        val result = runCatching {
            context.imageLoader.execute(
                ImageRequest.Builder(context).data(uri).size(160).allowHardware(false).build()
            )
        }.getOrNull() ?: return@LaunchedEffect
        val bitmap = (result.drawable as? BitmapDrawable)?.bitmap ?: return@LaunchedEffect
        ink = withContext(Dispatchers.Default) {
            runCatching {
                val palette = Palette.from(bitmap).maximumColorCount(12).generate()
                val rgb = palette.getDarkVibrantColor(palette.getVibrantColor(palette.getDominantColor(0)))
                if (rgb == 0) null else obiInkFor(Color(rgb))
            }.getOrNull()
        }
    }
    return ink ?: fallback
}

@Composable
private fun EmptyShelf(onBrowseCatalog: () -> Unit, onImportLocalBook: () -> Unit) {
    val colors = LocalShabekiColors.current
    val typo = LocalShabekiTypography.current
    val parts = currentPartColors()
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 20.dp, end = 20.dp, top = 24.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(
            text = "The shelf is empty",
            style = TextStyle(fontFamily = NewsreaderFamily, fontWeight = FontWeight.Medium, fontSize = 22.sp, lineHeight = 27.sp),
            color = colors.onSurface
        )
        Text(
            text = "Save books from Search, or add an EPUB or TXT file from this phone.",
            style = typo.body,
            color = colors.onSurfaceVariant
        )
        Row(
            modifier = Modifier.padding(top = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            ShabekiKey(onClick = onBrowseCatalog, finish = KeyFinish.Ivory, onClickLabel = "Browse books") {
                Text("Browse books", style = typo.bodyMedium.copy(fontWeight = FontWeight.SemiBold), color = parts.keyInk)
            }
            ShabekiKey(onClick = onImportLocalBook, finish = KeyFinish.Cap, onClickLabel = "Add a file") {
                Text("Add a file", style = typo.bodyMedium.copy(fontWeight = FontWeight.SemiBold), color = parts.capInk)
            }
        }
    }
}
