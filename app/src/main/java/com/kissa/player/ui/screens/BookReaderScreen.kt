package com.kissa.player.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.FormatListBulleted
import androidx.compose.material.icons.outlined.BookmarkAdd
import androidx.compose.material.icons.outlined.BookmarkAdded
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.FormatSize
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kissa.player.data.db.BookBookmarkEntity
import com.kissa.player.data.model.BlockKind
import com.kissa.player.data.model.BookChapter
import com.kissa.player.data.model.BookItem
import com.kissa.player.data.model.ReaderLayout
import com.kissa.player.data.model.ReaderPrefs
import com.kissa.player.data.model.ReaderSurfaceTheme
import com.kissa.player.data.model.ReadingPosition
import com.kissa.player.data.model.SourceType
import com.kissa.player.data.model.Track
import com.kissa.player.ui.reader.PagedChapter
import com.kissa.player.ui.reader.ReaderContentsSheet
import com.kissa.player.ui.reader.ReaderSettingsSheet
import com.kissa.player.ui.reader.ReaderViewState
import com.kissa.player.ui.reader.ScrollingChapter
import com.kissa.player.ui.reader.paletteFor
import com.kissa.player.ui.theme.LocalKissaTypography
import kotlin.math.roundToInt

@Composable
private fun BarButton(icon: ImageVector, label: String, tint: Color, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .size(40.dp)
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(imageVector = icon, contentDescription = label, tint = tint, modifier = Modifier.size(20.dp))
    }
}

@Composable
fun BookReaderScreen(
    book: BookItem,
    chapters: List<BookChapter>,
    position: ReadingPosition,
    isLoadingContent: Boolean,
    errorMessage: String?,
    readerTheme: ReaderSurfaceTheme,
    fontSizeSp: Int,
    prefs: ReaderPrefs,
    bookmarks: List<BookBookmarkEntity>,
    ambientMusicTrack: Track?,
    isAmbientMusicPlaying: Boolean,
    onChangePosition: (ReadingPosition) -> Unit,
    onToggleBookmark: (Int, Int, String, String, Boolean) -> Unit,
    onSelectReaderTheme: (ReaderSurfaceTheme) -> Unit,
    onChangeFontSize: (Int) -> Unit,
    onChangePrefs: (ReaderPrefs) -> Unit,
    onRetryLoad: () -> Unit,
    onToggleAmbientMusic: () -> Unit,
    onSkipNextAmbientMusic: () -> Unit,
    onOpenMusicPlatter: () -> Unit,
    onCloseReader: () -> Unit,
    modifier: Modifier = Modifier
) {
    val typo = LocalKissaTypography.current
    val target = paletteFor(readerTheme)

    val pageBg by animateColorAsState(target.pageBg, tween(280), label = "readerPageBg")
    val barBg by animateColorAsState(target.barBg, tween(280), label = "readerBarBg")
    val chipBg by animateColorAsState(target.chipBg, tween(280), label = "readerChipBg")
    val inkPrimary by animateColorAsState(target.inkPrimary, tween(280), label = "readerInkPrimary")
    val inkMuted by animateColorAsState(target.inkMuted, tween(280), label = "readerInkMuted")
    val accent by animateColorAsState(target.accent, tween(280), label = "readerAccent")
    val onAccent by animateColorAsState(target.onAccent, tween(280), label = "readerOnAccent")
    val rule by animateColorAsState(target.rule, tween(280), label = "readerRule")
    val palette = target.copy(
        pageBg = pageBg,
        barBg = barBg,
        chipBg = chipBg,
        inkPrimary = inkPrimary,
        inkMuted = inkMuted,
        accent = accent,
        onAccent = onAccent,
        rule = rule
    )

    var hudVisible by remember { mutableStateOf(true) }
    var showSettings by remember { mutableStateOf(false) }
    var contentsTab by remember { mutableStateOf<Int?>(null) }
    var searchQuery by remember { mutableStateOf("") }
    val viewState = remember { ReaderViewState() }

    val view = LocalView.current
    DisposableEffect(prefs.keepScreenOn) {
        view.keepScreenOn = prefs.keepScreenOn
        onDispose { view.keepScreenOn = false }
    }

    val safeChapterIndex = if (chapters.isNotEmpty()) position.chapter.coerceIn(0, chapters.lastIndex) else 0
    val activeChapter = chapters.getOrNull(safeChapterIndex)
    val safePosition = position.copy(chapter = safeChapterIndex)
    val hasMusicBar = ambientMusicTrack != null && ambientMusicTrack.sourceType != SourceType.AUDIOBOOK

    val pageBookmark = bookmarks.firstOrNull {
        it.chapterIndex == safeChapterIndex && it.scrollOffset in viewState.visibleItems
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
                if (prefs.layout == ReaderLayout.PAGES) {
                    PagedChapter(
                        bookTitle = book.title,
                        chapters = chapters,
                        position = safePosition,
                        prefs = prefs,
                        fontSizeSp = fontSizeSp,
                        palette = palette,
                        state = viewState,
                        onPositionChange = onChangePosition,
                        onChangeChapter = onChangePosition,
                        onToggleControls = { hudVisible = !hudVisible },
                        onReadingStarted = { hudVisible = false }
                    )
                } else {
                    ScrollingChapter(
                        chapters = chapters,
                        position = safePosition,
                        prefs = prefs,
                        fontSizeSp = fontSizeSp,
                        palette = palette,
                        state = viewState,
                        bottomPadding = if (hasMusicBar) 190 else 132,
                        onPositionChange = onChangePosition,
                        onChangeChapter = onChangePosition,
                        onToggleControls = { hudVisible = !hudVisible },
                        onReadingStarted = { hudVisible = false }
                    )
                }
            }
        }

        // Top bar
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
                    // Taps on the bar must not fall through and turn the page underneath.
                    .pointerInput(Unit) { detectTapGestures { } }
                    .statusBarsPadding()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    BarButton(Icons.AutoMirrored.Rounded.ArrowBack, "Close reader", inkPrimary, onCloseReader)
                    Spacer(Modifier.width(4.dp))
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
                            style = typo.body.copy(fontSize = 12.sp),
                            color = inkMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (activeChapter != null) {
                        BarButton(Icons.Rounded.Search, "Search inside book", inkPrimary) { contentsTab = 2 }
                        BarButton(
                            if (pageBookmark != null) Icons.Outlined.BookmarkAdded else Icons.Outlined.BookmarkAdd,
                            if (pageBookmark != null) "Remove bookmark" else "Bookmark this page",
                            if (pageBookmark != null) accent else inkPrimary
                        ) {
                            val item = pageBookmark?.scrollOffset ?: viewState.anchorItem
                            val from = (item - 1).coerceAtLeast(0)
                            val excerpt = (from until activeChapter.bodyParagraphs.size)
                                .firstOrNull { activeChapter.kinds[it] != BlockKind.TITLE_ECHO }
                                ?.let { activeChapter.bodyParagraphs[it] }
                                ?: activeChapter.title
                            onToggleBookmark(safeChapterIndex, item, activeChapter.title, excerpt, pageBookmark != null)
                        }
                        BarButton(Icons.Rounded.FormatSize, "Reading settings", inkPrimary) { showSettings = true }
                        BarButton(Icons.AutoMirrored.Rounded.FormatListBulleted, "Contents and bookmarks", inkPrimary) {
                            contentsTab = 0
                        }
                    }
                }
                HorizontalDivider(thickness = 1.dp, color = rule)
            }
        }

        // Bottom bar: music and progress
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
                    .pointerInput(Unit) { detectTapGestures { } }
                    .navigationBarsPadding()
            ) {
                HorizontalDivider(thickness = 1.dp, color = rule)

                // Ambient Shabeki music bar when music track is active or queued (never shown for audiobooks)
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
                            contentDescription = "Shabeki music",
                            tint = accent,
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "SHABEKI AMBIENT · ${ambientMusicTrack.title}",
                                style = typo.body.copy(fontSize = 12.sp, fontWeight = FontWeight.Bold),
                                color = inkPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = ambientMusicTrack.artist,
                                style = typo.body.copy(fontSize = 12.sp),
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
                    val withinCh = (viewState.anchorItem.toFloat() / (paraCount + 1)).coerceIn(0f, 1f)
                    val progress = ((safeChapterIndex + withinCh) / chapters.size).coerceIn(0f, 1f)
                    val pct = (progress * 100f).roundToInt()

                    Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp)) {
                        if (prefs.layout == ReaderLayout.PAGES && viewState.pageCount > 1) {
                            var dragged by remember { mutableStateOf<Float?>(null) }
                            Slider(
                                value = dragged ?: viewState.page.toFloat(),
                                onValueChange = { dragged = it },
                                onValueChangeFinished = {
                                    dragged?.let { viewState.requestedPage = it.roundToInt() }
                                    dragged = null
                                },
                                valueRange = 0f..(viewState.pageCount - 1).toFloat(),
                                colors = SliderDefaults.colors(
                                    thumbColor = accent,
                                    activeTrackColor = accent,
                                    inactiveTrackColor = chipBg
                                )
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            val canGoBack = safeChapterIndex > 0
                            val canGoOn = safeChapterIndex < chapters.lastIndex
                            BarButton(
                                Icons.Rounded.ChevronLeft,
                                "Previous chapter",
                                if (canGoBack) inkPrimary else inkMuted.copy(alpha = 0.35f)
                            ) { if (canGoBack) onChangePosition(ReadingPosition(safeChapterIndex - 1, 0)) }
                            Text(
                                text = "Chapter ${safeChapterIndex + 1} of ${chapters.size} · $pct%",
                                style = typo.body.copy(fontSize = 13.sp),
                                color = accent
                            )
                            BarButton(
                                Icons.Rounded.ChevronRight,
                                "Next chapter",
                                if (canGoOn) inkPrimary else inkMuted.copy(alpha = 0.35f)
                            ) { if (canGoOn) onChangePosition(ReadingPosition(safeChapterIndex + 1, 0)) }
                        }
                    }
                }
            }
        }
    }

    if (showSettings) {
        ReaderSettingsSheet(
            prefs = prefs,
            theme = readerTheme,
            fontSizeSp = fontSizeSp,
            palette = palette,
            onChangePrefs = onChangePrefs,
            onSelectTheme = onSelectReaderTheme,
            onChangeFontSize = onChangeFontSize,
            onDismiss = { showSettings = false }
        )
    }

    contentsTab?.let { tab ->
        ReaderContentsSheet(
            bookTitle = book.title,
            chapters = chapters,
            currentChapter = safeChapterIndex,
            bookmarks = bookmarks,
            initialTab = tab,
            query = searchQuery,
            onQueryChange = { searchQuery = it },
            palette = palette,
            onJump = {
                contentsTab = null
                onChangePosition(it)
            },
            onRemoveBookmark = {
                onToggleBookmark(it.chapterIndex, it.scrollOffset, it.chapterTitle, it.excerpt, true)
            },
            onDismiss = { contentsTab = null }
        )
    }
}
