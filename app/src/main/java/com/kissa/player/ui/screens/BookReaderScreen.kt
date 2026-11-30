package com.kissa.player.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.FormatListBulleted
import androidx.compose.material.icons.outlined.BookmarkAdd
import androidx.compose.material.icons.outlined.BookmarkAdded
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.FormatSize
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kissa.player.data.db.BookBookmarkEntity
import com.kissa.player.data.model.BookChapter
import com.kissa.player.data.model.BookItem
import com.kissa.player.data.model.ReaderSurfaceTheme
import com.kissa.player.data.model.SourceType
import com.kissa.player.data.model.Track
import com.kissa.player.ui.theme.IbmPlexSansFamily
import com.kissa.player.ui.theme.LocalKissaTypography
import com.kissa.player.ui.theme.NewsreaderFamily
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlin.math.roundToInt

private data class ReaderPalette(
    val pageBg: Color,
    val barBg: Color,
    val chipBg: Color,
    val inkPrimary: Color,
    val inkMuted: Color,
    val accent: Color,
    val onAccent: Color,
    val rule: Color
)

private fun paletteFor(theme: ReaderSurfaceTheme): ReaderPalette = when (theme) {
    ReaderSurfaceTheme.PAPER -> ReaderPalette(
        pageBg = Color(0xFFFAF7F0),
        barBg = Color(0xFFF1ECE0),
        chipBg = Color(0xFFE7E0D1),
        inkPrimary = Color(0xFF191D21),
        inkMuted = Color(0xFF56616C),
        accent = Color(0xFF254A63),
        onAccent = Color(0xFFFAF7F0),
        rule = Color(0xFFD5DADF)
    )
    ReaderSurfaceTheme.SEPIA -> ReaderPalette(
        pageBg = Color(0xFFF3EAD7),
        barBg = Color(0xFFE9DDC4),
        chipBg = Color(0xFFDFCFAF),
        inkPrimary = Color(0xFF2A2118),
        inkMuted = Color(0xFF6B5843),
        accent = Color(0xFF8D4B28),
        onAccent = Color(0xFFFBF6EC),
        rule = Color(0xFFD2BE9D)
    )
    ReaderSurfaceTheme.NIGHT_INK -> ReaderPalette(
        pageBg = Color(0xFF121417),
        barBg = Color(0xFF1B1F25),
        chipBg = Color(0xFF242A32),
        inkPrimary = Color(0xFFDFDBD0),
        inkMuted = Color(0xFF93A1AF),
        accent = Color(0xFF7BA4C2),
        onAccent = Color(0xFF0E1216),
        rule = Color(0xFF2B323C)
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BookReaderScreen(
    book: BookItem,
    chapters: List<BookChapter>,
    currentChapterIndex: Int,
    initialScrollOffset: Int,
    isLoadingContent: Boolean,
    errorMessage: String?,
    readerTheme: ReaderSurfaceTheme,
    fontSizeSp: Int,
    bookmarks: List<BookBookmarkEntity>,
    ambientMusicTrack: Track?,
    isAmbientMusicPlaying: Boolean,
    onSelectChapter: (Int, Int) -> Unit,
    onSaveScrollProgress: (Int, Int) -> Unit,
    onToggleBookmark: (Int, Int, String, String, Boolean) -> Unit,
    onSelectReaderTheme: (ReaderSurfaceTheme) -> Unit,
    onChangeFontSize: (Int) -> Unit,
    onRetryLoad: () -> Unit,
    onToggleAmbientMusic: () -> Unit,
    onSkipNextAmbientMusic: () -> Unit,
    onOpenMusicPlatter: () -> Unit,
    onCloseReader: () -> Unit,
    modifier: Modifier = Modifier
) {
    val typo = LocalKissaTypography.current
    val targetPalette = paletteFor(readerTheme)

    val pageBg by animateColorAsState(targetPalette.pageBg, tween(280), label = "readerPageBg")
    val barBg by animateColorAsState(targetPalette.barBg, tween(280), label = "readerBarBg")
    val chipBg by animateColorAsState(targetPalette.chipBg, tween(280), label = "readerChipBg")
    val inkPrimary by animateColorAsState(targetPalette.inkPrimary, tween(280), label = "readerInkPrimary")
    val inkMuted by animateColorAsState(targetPalette.inkMuted, tween(280), label = "readerInkMuted")
    val accent by animateColorAsState(targetPalette.accent, tween(280), label = "readerAccent")
    val onAccent by animateColorAsState(targetPalette.onAccent, tween(280), label = "readerOnAccent")
    val rule by animateColorAsState(targetPalette.rule, tween(280), label = "readerRule")

    var hudVisible by remember { mutableStateOf(true) }
    var showTypographyPanel by remember { mutableStateOf(false) }
    var showTocSheet by remember { mutableStateOf(false) }
    var useSerifFont by remember { mutableStateOf(true) }

    val safeChapterIndex = if (chapters.isNotEmpty()) currentChapterIndex.coerceIn(0, chapters.lastIndex) else 0
    val activeChapter = chapters.getOrNull(safeChapterIndex)

    val listState = rememberLazyListState(
        initialFirstVisibleItemIndex = initialScrollOffset.coerceAtLeast(0)
    )

    // Scroll to initial/target offset when chapter or target offset explicitly changes
    LaunchedEffect(book.id, safeChapterIndex, initialScrollOffset) {
        val maxIdx = (activeChapter?.bodyParagraphs?.size ?: 0) + 1
        val target = initialScrollOffset.coerceIn(0, maxIdx)
        if (listState.firstVisibleItemIndex != target) {
            listState.scrollToItem(target)
        }
    }

    // Persist reading position smoothly when scroll settles
    LaunchedEffect(book.id, safeChapterIndex, activeChapter) {
        if (activeChapter == null) return@LaunchedEffect
        snapshotFlow { listState.firstVisibleItemIndex to listState.isScrollInProgress }
            .distinctUntilChanged()
            .collect { (idx, scrolling) ->
                if (!scrolling) {
                    onSaveScrollProgress(safeChapterIndex, idx)
                }
            }
    }

    val currentParagraphOffset = listState.firstVisibleItemIndex
    val isCurrentBookmarked = remember(bookmarks, safeChapterIndex, currentParagraphOffset) {
        bookmarks.any { it.chapterIndex == safeChapterIndex && kotlin.math.abs(it.scrollOffset - currentParagraphOffset) <= 1 }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(pageBg)
    ) {
        when {
            isLoadingContent -> {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(32.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    CircularProgressIndicator(color = accent, strokeWidth = 2.5.dp, modifier = Modifier.size(32.dp))
                    Spacer(Modifier.height(16.dp))
                    Text(
                        text = book.title,
                        style = typo.trackHeadline.copy(fontSize = 20.sp),
                        color = inkPrimary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = "DOWNLOADING & TYPESETTING EDITION...",
                        style = typo.monoMicro,
                        color = inkMuted
                    )
                }
            }

            errorMessage != null -> {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(28.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Text("UNABLE TO OPEN EDITION", style = typo.monoBold, color = accent)
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = errorMessage,
                        style = typo.body,
                        color = inkMuted
                    )
                    Spacer(Modifier.height(18.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(accent)
                                .clickable(onClick = onRetryLoad)
                                .padding(horizontal = 16.dp, vertical = 10.dp)
                        ) {
                            Text("RETRY", style = typo.monoBold, color = onAccent)
                        }
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(chipBg)
                                .clickable(onClick = onCloseReader)
                                .padding(horizontal = 16.dp, vertical = 10.dp)
                        ) {
                            Text("CLOSE", style = typo.monoBold, color = inkPrimary)
                        }
                    }
                }
            }

            activeChapter != null -> {
                val readingFont = if (useSerifFont) NewsreaderFamily else IbmPlexSansFamily
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(Unit) {
                            detectTapGestures(
                                onTap = {
                                    hudVisible = !hudVisible
                                    if (!hudVisible) showTypographyPanel = false
                                }
                            )
                        },
                    contentPadding = PaddingValues(
                        start = 24.dp,
                        end = 24.dp,
                        top = 128.dp,
                        bottom = if (ambientMusicTrack != null && ambientMusicTrack.sourceType != SourceType.AUDIOBOOK) 190.dp else 132.dp
                    ),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    item(key = "ch_hdr_$safeChapterIndex") {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "CHAPTER ${(safeChapterIndex + 1).toString().padStart(2, '0')} OF ${chapters.size.toString().padStart(2, '0')}",
                                style = typo.monoMicro,
                                color = accent
                            )
                            Text(
                                text = activeChapter.title,
                                fontFamily = NewsreaderFamily,
                                fontStyle = FontStyle.Italic,
                                fontSize = (fontSizeSp + 8).coerceAtLeast(22).sp,
                                lineHeight = ((fontSizeSp + 8).coerceAtLeast(22) * 1.24f).sp,
                                color = inkPrimary
                            )
                            Spacer(Modifier.height(4.dp))
                            HorizontalDivider(thickness = 1.dp, color = rule)
                        }
                    }

                    itemsIndexed(
                        items = activeChapter.bodyParagraphs,
                        key = { idx, _ -> "p_${safeChapterIndex}_$idx" }
                    ) { _, paragraph ->
                        Text(
                            text = paragraph,
                            fontFamily = readingFont,
                            fontSize = fontSizeSp.sp,
                            lineHeight = (fontSizeSp * 1.58f).sp,
                            color = inkPrimary,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    item(key = "ch_footer_$safeChapterIndex") {
                        Spacer(Modifier.height(16.dp))
                        HorizontalDivider(thickness = 1.dp, color = rule)
                        Spacer(Modifier.height(14.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (safeChapterIndex > 0) {
                                Row(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(chipBg)
                                        .clickable { onSelectChapter(safeChapterIndex - 1, 0) }
                                        .padding(horizontal = 12.dp, vertical = 9.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(Icons.Rounded.ChevronLeft, contentDescription = null, tint = inkPrimary, modifier = Modifier.size(16.dp))
                                    Text("PREVIOUS", style = typo.monoBold, color = inkPrimary)
                                }
                            } else {
                                Spacer(Modifier.width(1.dp))
                            }

                            if (safeChapterIndex < chapters.lastIndex) {
                                Row(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(accent)
                                        .clickable { onSelectChapter(safeChapterIndex + 1, 0) }
                                        .padding(horizontal = 14.dp, vertical = 9.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Text("NEXT CHAPTER", style = typo.monoBold, color = onAccent)
                                    Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = onAccent, modifier = Modifier.size(16.dp))
                                }
                            } else {
                                Text("END OF EDITION", style = typo.monoBold, color = accent)
                            }
                        }
                    }
                }
            }
        }

        // Top Reading HUD + Typography Sheet
        AnimatedVisibility(
            visible = hudVisible,
            enter = slideInVertically { -it } + fadeIn(),
            exit = slideOutVertically { -it } + fadeOut(),
            modifier = Modifier.align(Alignment.TopCenter)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(barBg)
                    .statusBarsPadding()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .clickable(onClick = onCloseReader),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Close reader",
                            tint = inkPrimary,
                            modifier = Modifier.size(20.dp)
                        )
                    }

                    Spacer(Modifier.width(6.dp))

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = book.title,
                            style = typo.ledgerTitle,
                            color = inkPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = activeChapter?.title ?: book.author,
                            style = typo.monoMicro,
                            color = inkMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    if (activeChapter != null) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .clickable {
                                    val matchingBm = bookmarks.firstOrNull {
                                        it.chapterIndex == safeChapterIndex &&
                                            kotlin.math.abs(it.scrollOffset - currentParagraphOffset) <= 1
                                    }
                                    val paraIdx = (currentParagraphOffset - 1).coerceAtLeast(0)
                                    val excerpt = activeChapter.bodyParagraphs.getOrNull(paraIdx)
                                        ?: activeChapter.title
                                    onToggleBookmark(
                                        safeChapterIndex,
                                        matchingBm?.scrollOffset ?: currentParagraphOffset,
                                        activeChapter.title,
                                        excerpt,
                                        matchingBm != null
                                    )
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = if (isCurrentBookmarked) Icons.Outlined.BookmarkAdded else Icons.Outlined.BookmarkAdd,
                                contentDescription = "Bookmark passage",
                                tint = if (isCurrentBookmarked) accent else inkPrimary,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                    }

                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (showTypographyPanel) chipBg else Color.Transparent)
                            .clickable { showTypographyPanel = !showTypographyPanel },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.FormatSize,
                            contentDescription = "Typography & theme",
                            tint = if (showTypographyPanel) accent else inkPrimary,
                            modifier = Modifier.size(19.dp)
                        )
                    }

                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { showTocSheet = true },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.FormatListBulleted,
                            contentDescription = "Chapters & bookmarks",
                            tint = inkPrimary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }

                AnimatedVisibility(visible = showTypographyPanel) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(barBg)
                            .padding(horizontal = 18.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        HorizontalDivider(thickness = 1.dp, color = rule)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            // Font family switch
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(if (useSerifFont) accent else chipBg)
                                        .clickable { useSerifFont = true }
                                        .padding(horizontal = 10.dp, vertical = 6.dp)
                                ) {
                                    Text("SERIF", style = typo.monoBold, color = if (useSerifFont) onAccent else inkMuted)
                                }
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(if (!useSerifFont) accent else chipBg)
                                        .clickable { useSerifFont = false }
                                        .padding(horizontal = 10.dp, vertical = 6.dp)
                                ) {
                                    Text("SANS", style = typo.monoBold, color = if (!useSerifFont) onAccent else inkMuted)
                                }
                            }

                            // Font size -/+
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(32.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(chipBg)
                                        .clickable { onChangeFontSize((fontSizeSp - 1).coerceIn(14, 24)) },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(Icons.Rounded.Remove, contentDescription = "Smaller", tint = inkPrimary, modifier = Modifier.size(16.dp))
                                }
                                Text("${fontSizeSp}sp", style = typo.monoBold, color = accent)
                                Box(
                                    modifier = Modifier
                                        .size(32.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(chipBg)
                                        .clickable { onChangeFontSize((fontSizeSp + 1).coerceIn(14, 24)) },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(Icons.Rounded.Add, contentDescription = "Larger", tint = inkPrimary, modifier = Modifier.size(16.dp))
                                }
                            }
                        }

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
                                        .background(if (selected) accent else chipBg)
                                        .clickable { onSelectReaderTheme(theme) }
                                        .padding(vertical = 8.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = theme.label.uppercase(),
                                        style = typo.monoBold,
                                        color = if (selected) onAccent else inkMuted
                                    )
                                }
                            }
                        }
                    }
                }

                HorizontalDivider(thickness = 1.dp, color = rule)
            }
        }

        // Bottom HUD: Chapter Progress + Ambient Sabeki Music Mini-Bar
        AnimatedVisibility(
            visible = hudVisible,
            enter = slideInVertically { it } + fadeIn(),
            exit = slideOutVertically { it } + fadeOut(),
            modifier = Modifier.align(Alignment.BottomCenter)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(barBg)
                    .navigationBarsPadding()
            ) {
                HorizontalDivider(thickness = 1.dp, color = rule)

                // Ambient Sabeki music bar when music track is active or queued (never shown for audiobooks)
                if (ambientMusicTrack != null && ambientMusicTrack.sourceType != SourceType.AUDIOBOOK) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(chipBg.copy(alpha = 0.72f))
                            .clickable(onClick = onOpenMusicPlatter)
                            .padding(horizontal = 16.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = if (isAmbientMusicPlaying) Icons.Rounded.GraphicEq else Icons.Rounded.Album,
                            contentDescription = "Sabeki music",
                            tint = accent,
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "SABEKI AMBIENT · ${ambientMusicTrack.title}",
                                style = typo.monoMicro.copy(fontWeight = FontWeight.Bold),
                                color = inkPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = ambientMusicTrack.artist,
                                style = typo.body.copy(fontSize = 11.sp),
                                color = inkMuted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Box(
                            modifier = Modifier
                                .size(30.dp)
                                .clip(CircleShape)
                                .background(accent)
                                .clickable(onClick = onToggleAmbientMusic),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = if (isAmbientMusicPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                contentDescription = if (isAmbientMusicPlaying) "Pause music" else "Play music",
                                tint = onAccent,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                        Spacer(Modifier.width(6.dp))
                        Box(
                            modifier = Modifier
                                .size(30.dp)
                                .clip(CircleShape)
                                .clickable(onClick = onSkipNextAmbientMusic),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.SkipNext,
                                contentDescription = "Next track",
                                tint = inkMuted,
                                modifier = Modifier.size(17.dp)
                            )
                        }
                    }
                    HorizontalDivider(thickness = 1.dp, color = rule)
                }

                if (chapters.isNotEmpty() && activeChapter != null) {
                    val paraCount = activeChapter.bodyParagraphs.size.coerceAtLeast(1)
                    val withinCh = (currentParagraphOffset.toFloat() / paraCount.toFloat()).coerceIn(0f, 1f)
                    val totalProgress = ((safeChapterIndex.toFloat() + withinCh) / chapters.size.toFloat()).coerceIn(0.01f, 1f)
                    val pct = (totalProgress * 100f).roundToInt().coerceIn(1, 100)

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(3.dp)
                                .clip(CircleShape)
                                .background(chipBg)
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(totalProgress)
                                    .height(3.dp)
                                    .clip(CircleShape)
                                    .background(accent)
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .clickable(enabled = safeChapterIndex > 0) {
                                        onSelectChapter(safeChapterIndex - 1, 0)
                                    }
                                    .padding(horizontal = 6.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    Icons.Rounded.ChevronLeft,
                                    contentDescription = "Prev chapter",
                                    tint = if (safeChapterIndex > 0) inkPrimary else inkMuted.copy(alpha = 0.35f),
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    "PREV",
                                    style = typo.monoMicro,
                                    color = if (safeChapterIndex > 0) inkPrimary else inkMuted.copy(alpha = 0.35f)
                                )
                            }

                            Text(
                                text = "CH. ${safeChapterIndex + 1}/${chapters.size} · $pct%",
                                style = typo.monoBold,
                                color = accent
                            )

                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .clickable(enabled = safeChapterIndex < chapters.lastIndex) {
                                        onSelectChapter(safeChapterIndex + 1, 0)
                                    }
                                    .padding(horizontal = 6.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    "NEXT",
                                    style = typo.monoMicro,
                                    color = if (safeChapterIndex < chapters.lastIndex) inkPrimary else inkMuted.copy(alpha = 0.35f)
                                )
                                Icon(
                                    Icons.Rounded.ChevronRight,
                                    contentDescription = "Next chapter",
                                    tint = if (safeChapterIndex < chapters.lastIndex) inkPrimary else inkMuted.copy(alpha = 0.35f),
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showTocSheet) {
        var selectedTocTab by remember { mutableIntStateOf(0) }
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showTocSheet = false },
            sheetState = sheetState,
            containerColor = barBg,
            contentColor = inkPrimary
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 540.dp)
                    .navigationBarsPadding()
                    .padding(horizontal = 18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = book.title,
                        style = typo.editorialSubhead,
                        color = inkPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Close contents",
                        tint = inkMuted,
                        modifier = Modifier
                            .size(20.dp)
                            .clickable { showTocSheet = false }
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(if (selectedTocTab == 0) accent else chipBg)
                            .clickable { selectedTocTab = 0 }
                            .padding(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Text(
                            text = "CHAPTERS (${chapters.size})",
                            style = typo.monoBold,
                            color = if (selectedTocTab == 0) onAccent else inkMuted
                        )
                    }
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(if (selectedTocTab == 1) accent else chipBg)
                            .clickable { selectedTocTab = 1 }
                            .padding(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Text(
                            text = "BOOKMARKS (${bookmarks.size})",
                            style = typo.monoBold,
                            color = if (selectedTocTab == 1) onAccent else inkMuted
                        )
                    }
                }

                HorizontalDivider(thickness = 1.dp, color = rule)

                LazyColumn(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    if (selectedTocTab == 0) {
                        items(chapters, key = { "toc_${it.index}" }) { ch ->
                            val isCurrent = ch.index == safeChapterIndex
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(if (isCurrent) chipBg else Color.Transparent)
                                    .clickable {
                                        showTocSheet = false
                                        onSelectChapter(ch.index, 0)
                                    }
                                    .padding(horizontal = 10.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = (ch.index + 1).toString().padStart(2, '0'),
                                    style = typo.monoMicro,
                                    color = if (isCurrent) accent else inkMuted,
                                    modifier = Modifier.width(30.dp)
                                )
                                Text(
                                    text = ch.title,
                                    style = typo.ledgerTitle.copy(
                                        fontWeight = if (isCurrent) FontWeight.SemiBold else FontWeight.Normal
                                    ),
                                    color = if (isCurrent) accent else inkPrimary,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            HorizontalDivider(thickness = 0.5.dp, color = rule.copy(alpha = 0.6f))
                        }
                    } else if (bookmarks.isEmpty()) {
                        item {
                            Text(
                                text = "Tap the bookmark ribbon icon in the reader header to save memorable passages.",
                                style = typo.body,
                                color = inkMuted,
                                modifier = Modifier.padding(vertical = 16.dp)
                            )
                        }
                    } else {
                        items(bookmarks, key = { "bm_${it.chapterIndex}_${it.scrollOffset}" }) { bm ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable {
                                        showTocSheet = false
                                        onSelectChapter(bm.chapterIndex, bm.scrollOffset)
                                    }
                                    .padding(horizontal = 10.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(
                                        text = "CH. ${bm.chapterIndex + 1} · ${bm.chapterTitle}",
                                        style = typo.monoMicro,
                                        color = accent,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    if (bm.excerpt.isNotBlank()) {
                                        Text(
                                            text = "“${bm.excerpt}”",
                                            style = typo.body.copy(fontStyle = FontStyle.Italic),
                                            color = inkPrimary,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                                Icon(
                                    imageVector = Icons.Outlined.DeleteOutline,
                                    contentDescription = "Remove bookmark",
                                    tint = inkMuted,
                                    modifier = Modifier
                                        .size(20.dp)
                                        .clickable {
                                            onToggleBookmark(bm.chapterIndex, bm.scrollOffset, bm.chapterTitle, bm.excerpt, true)
                                        }
                                )
                            }
                            HorizontalDivider(thickness = 0.5.dp, color = rule.copy(alpha = 0.6f))
                        }
                    }
                    item { Spacer(Modifier.height(16.dp)) }
                }
            }
        }
    }
}
