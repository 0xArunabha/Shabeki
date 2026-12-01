package com.kissa.player.ui.reader

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.collectIsDraggedAsState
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.kissa.player.data.model.BookChapter
import com.kissa.player.data.model.PageTurnStyle
import com.kissa.player.data.model.ReaderPrefs
import com.kissa.player.data.model.ReadingPosition
import com.kissa.player.ui.components.PaperGrainOverlay
import com.kissa.player.ui.theme.IbmPlexSansFamily
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch
import kotlinx.coroutines.yield

/** What the reader's toolbars need to know about, and ask of, the visible text. */
@Stable
internal class ReaderViewState {
    var pageCount by mutableIntStateOf(0)
    var page by mutableIntStateOf(0)
    var anchorItem by mutableIntStateOf(0)
    var visibleItems by mutableStateOf(0..0)
    var requestedPage by mutableStateOf<Int?>(null)
}

private class Typeset(
    val layouts: List<TextLayoutResult?>,
    val pages: List<BookPage>
)

private val RUNNING_LINE_HEIGHT = 36.dp
private val RUNNING_STYLE = TextStyle(fontFamily = IbmPlexSansFamily, fontSize = 12.sp)

@Composable
internal fun PagedChapter(
    bookTitle: String,
    chapters: List<BookChapter>,
    position: ReadingPosition,
    prefs: ReaderPrefs,
    fontSizeSp: Int,
    palette: ReaderPalette,
    state: ReaderViewState,
    onPositionChange: (ReadingPosition) -> Unit,
    onChangeChapter: (ReadingPosition) -> Unit,
    onToggleControls: () -> Unit,
    onReadingStarted: () -> Unit,
    modifier: Modifier = Modifier
) {
    val chapterIndex = position.chapter
    val chapter = chapters[chapterIndex]
    val density = LocalDensity.current
    val measurer = rememberTextMeasurer(cacheSize = 0)
    var area by remember { mutableStateOf(IntSize.Zero) }
    val margin = prefs.margin.horizontalDp.dp

    val blocks = remember(chapter, chapterIndex, prefs, fontSizeSp) {
        buildReaderBlocks(chapter, prefs, fontSizeSp)
    }
    var typeset by remember(blocks, area, density) { mutableStateOf<Typeset?>(null) }

    LaunchedEffect(blocks, area, density) {
        if (area.width <= 0 || area.height <= 0) return@LaunchedEffect
        val lineHeightPx = with(density) { (fontSizeSp * prefs.spacing.multiplier).sp.toPx() }
        val layouts = ArrayList<TextLayoutResult?>(blocks.size)
        val measured = ArrayList<MeasuredBlock>(blocks.size)
        blocks.forEachIndexed { index, block ->
            val layout = if (block.text.isEmpty()) null else measurer.measure(
                text = block.text,
                style = block.style,
                constraints = Constraints(minWidth = area.width, maxWidth = area.width)
            )
            layouts.add(layout)
            val lines = layout?.lineCount ?: 0
            measured.add(
                MeasuredBlock(
                    lineTops = FloatArray(lines) { layout!!.getLineTop(it) },
                    lineBottoms = FloatArray(lines) { layout!!.getLineBottom(it) },
                    lineStarts = IntArray(lines) { layout!!.getLineStart(it) },
                    textLength = block.text.length,
                    spaceBefore = block.spaceBefore * lineHeightPx,
                    keepWithNext = block.keepWithNext
                )
            )
            // Long chapters are typeset in batches so the screen stays responsive.
            if (index % 12 == 11) yield()
        }
        typeset = Typeset(layouts, paginate(measured, area.height.toFloat()))
    }

    Box(modifier = modifier.fillMaxSize().background(palette.pageBg)) {
        // An invisible frame with the same padding as a page, to learn the size of the text area.
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = margin)
        ) {
            Spacer(Modifier.height(RUNNING_LINE_HEIGHT))
            Box(Modifier.fillMaxWidth().weight(1f).onSizeChanged { area = it })
            Spacer(Modifier.height(RUNNING_LINE_HEIGHT))
        }

        val ready = typeset
        if (ready != null && ready.pages.isNotEmpty()) {
            key(ready) {
                TurningPages(
                    bookTitle = bookTitle,
                    chapters = chapters,
                    position = position,
                    blocks = blocks,
                    typeset = ready,
                    prefs = prefs,
                    palette = palette,
                    state = state,
                    onPositionChange = onPositionChange,
                    onChangeChapter = onChangeChapter,
                    onToggleControls = onToggleControls,
                    onReadingStarted = onReadingStarted
                )
            }
        }
    }
}

@Composable
private fun TurningPages(
    bookTitle: String,
    chapters: List<BookChapter>,
    position: ReadingPosition,
    blocks: List<ReaderBlock>,
    typeset: Typeset,
    prefs: ReaderPrefs,
    palette: ReaderPalette,
    state: ReaderViewState,
    onPositionChange: (ReadingPosition) -> Unit,
    onChangeChapter: (ReadingPosition) -> Unit,
    onToggleControls: () -> Unit,
    onReadingStarted: () -> Unit
) {
    val chapterIndex = position.chapter
    val chapter = chapters[chapterIndex]
    val pages = typeset.pages
    // One extra page at either end stands for the neighbouring chapter.
    val lead = if (chapterIndex > 0) 1 else 0
    val trail = if (chapterIndex < chapters.lastIndex) 1 else 0
    val total = lead + pages.size + trail

    val initialPage = remember { lead + pageIndexFor(pages, position.item, position.charOffset) }
    val pagerState = rememberPagerState(initialPage = initialPage) { total }
    val scope = rememberCoroutineScope()
    val latestPositionChange by rememberUpdatedState(onPositionChange)
    val latestChapterChange by rememberUpdatedState(onChangeChapter)
    val latestToggle by rememberUpdatedState(onToggleControls)
    val latestReadingStarted by rememberUpdatedState(onReadingStarted)

    // Swiping a page puts the toolbars away.
    val dragged by pagerState.interactionSource.collectIsDraggedAsState()
    LaunchedEffect(dragged) { if (dragged) latestReadingStarted() }

    fun publish(pagerPage: Int) {
        val index = (pagerPage - lead).coerceIn(0, pages.lastIndex)
        val slices = pages[index].slices
        state.pageCount = pages.size
        state.page = index
        state.anchorItem = pageAnchor(pages[index]).first
        state.visibleItems = slices.first().block..slices.last().block
    }

    fun report(pagerPage: Int) {
        val (item, char) = pageAnchor(pages[pagerPage - lead])
        latestPositionChange(ReadingPosition(chapterIndex, item, char))
    }

    LaunchedEffect(Unit) {
        publish(initialPage)
        // "Open at the end" requests are turned into a real position straight away.
        if (position.charOffset == Int.MAX_VALUE) report(initialPage)
        // Otherwise only report once the reader moves, so re-typesetting never shifts the place.
        snapshotFlow { pagerState.settledPage }
            .distinctUntilChanged()
            .drop(1)
            .collect { settled ->
                when {
                    settled < lead -> latestChapterChange(
                        ReadingPosition(chapterIndex - 1, Int.MAX_VALUE, Int.MAX_VALUE)
                    )
                    settled >= lead + pages.size -> latestChapterChange(ReadingPosition(chapterIndex + 1, 0, 0))
                    else -> {
                        publish(settled)
                        report(settled)
                    }
                }
            }
    }

    // Jumps from contents, bookmarks or search within the same chapter.
    LaunchedEffect(position.item, position.charOffset) {
        val target = lead + pageIndexFor(pages, position.item, position.charOffset)
        if (!pagerState.isScrollInProgress && target != pagerState.currentPage) {
            pagerState.scrollToPage(target)
        }
    }

    LaunchedEffect(state.requestedPage) {
        val requested = state.requestedPage ?: return@LaunchedEffect
        pagerState.scrollToPage(lead + requested.coerceIn(0, pages.lastIndex))
        state.requestedPage = null
    }

    fun turn(step: Int) {
        latestReadingStarted()
        val target = (pagerState.currentPage + step).coerceIn(0, total - 1)
        scope.launch {
            pagerState.animateScrollToPage(target, animationSpec = tween(450, easing = FastOutSlowInEasing))
        }
    }

    HorizontalPager(
        state = pagerState,
        beyondViewportPageCount = 1,
        modifier = Modifier
            .fillMaxSize()
            .pointerInput(pagerState) {
                detectTapGestures { tap ->
                    when {
                        tap.x < size.width * 0.3f -> turn(-1)
                        tap.x > size.width * 0.7f -> turn(1)
                        else -> latestToggle()
                    }
                }
            }
    ) { pagerPage ->
        val flip = prefs.turnStyle == PageTurnStyle.FLIP
        Box(
            modifier = Modifier
                .fillMaxSize()
                .zIndex(if (flip) -pagerPage.toFloat() else 0f)
                .graphicsLayer {
                    if (!flip) return@graphicsLayer
                    // Positive while this page is being turned over to the left.
                    val turned = (pagerState.currentPage - pagerPage) + pagerState.currentPageOffsetFraction
                    // Hold every page still, so that they lie stacked like a book.
                    translationX = turned.coerceIn(-1f, 1f) * size.width
                    if (turned >= 1f || turned < -1f) {
                        alpha = 0f
                    } else if (turned > 0f) {
                        transformOrigin = TransformOrigin(0f, 0.5f)
                        rotationY = -90f * turned
                        cameraDistance = 20f * density
                    }
                }
                .drawWithContent {
                    drawContent()
                    if (!flip) return@drawWithContent
                    // The page darkens a little as it lifts.
                    val turned = (pagerState.currentPage - pagerPage) + pagerState.currentPageOffsetFraction
                    if (turned > 0f && turned < 1f) drawRect(Color.Black, alpha = 0.22f * turned)
                }
                .background(palette.pageBg)
        ) {
            PaperGrainOverlay()
            // Shading along the spine.
            Box(
                Modifier
                    .fillMaxHeight()
                    .width(22.dp)
                    .background(Brush.horizontalGradient(listOf(Color.Black.copy(alpha = 0.10f), Color.Transparent)))
            )
            val index = pagerPage - lead
            when {
                index < 0 -> NeighbourPage("Previous chapter", chapters[chapterIndex - 1].title, palette)
                index >= pages.size -> NeighbourPage("Next chapter", chapters[chapterIndex + 1].title, palette)
                else -> TextPage(
                    heading = if (index % 2 == 0) bookTitle else chapter.title,
                    page = pages[index],
                    pageNumber = index + 1,
                    pageCount = pages.size,
                    chapter = chapter,
                    blocks = blocks,
                    layouts = typeset.layouts,
                    margin = prefs.margin.horizontalDp,
                    palette = palette
                )
            }
        }
    }
}

@Composable
private fun NeighbourPage(label: String, title: String, palette: ReaderPalette) {
    Column(
        modifier = Modifier.fillMaxSize().padding(40.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(label.uppercase(), style = RUNNING_STYLE, color = palette.inkMuted)
        Spacer(Modifier.height(12.dp))
        Text(title, style = RUNNING_STYLE.copy(fontSize = 20.sp), color = palette.inkPrimary, textAlign = TextAlign.Center)
    }
}

@Composable
private fun TextPage(
    heading: String,
    page: BookPage,
    pageNumber: Int,
    pageCount: Int,
    chapter: BookChapter,
    blocks: List<ReaderBlock>,
    layouts: List<TextLayoutResult?>,
    margin: Int,
    palette: ReaderPalette
) {
    val pageText = remember(page) {
        page.slices.joinToString("\n") { blocks[it.block].text.text.substring(it.startChar, it.endChar) }
    }
    val first = page.slices.first()
    val minutes = remember(page) { minutesLeft(chapter, first.block - 1, first.startChar) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = margin.dp)
    ) {
        Box(Modifier.fillMaxWidth().height(RUNNING_LINE_HEIGHT), contentAlignment = Alignment.Center) {
            Text(heading, style = RUNNING_STYLE, color = palette.inkMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .semantics { contentDescription = pageText }
        ) {
            page.slices.forEach { slice ->
                val layout = layouts[slice.block] ?: return@forEach
                // Draw the whole measured paragraph, clipped to the lines that belong on this page.
                val origin = layout.getLineTop(slice.firstLine)
                val height = layout.getLineBottom(slice.endLine - 1) - origin
                val slack = 6.dp.toPx()
                clipRect(left = -slack, top = slice.top, right = size.width + slack, bottom = slice.top + height) {
                    drawText(layout, color = palette.inkPrimary, topLeft = Offset(0f, slice.top - origin))
                }
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth().height(RUNNING_LINE_HEIGHT),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("$pageNumber of $pageCount", style = RUNNING_STYLE, color = palette.inkMuted)
            Text(
                if (minutes <= 1) "About a minute left" else "$minutes min left in chapter",
                style = RUNNING_STYLE,
                color = palette.inkMuted
            )
        }
    }
}

/** The continuous scrolling alternative to pages. */
@Composable
internal fun ScrollingChapter(
    chapters: List<BookChapter>,
    position: ReadingPosition,
    prefs: ReaderPrefs,
    fontSizeSp: Int,
    palette: ReaderPalette,
    state: ReaderViewState,
    bottomPadding: Int,
    onPositionChange: (ReadingPosition) -> Unit,
    onChangeChapter: (ReadingPosition) -> Unit,
    onToggleControls: () -> Unit,
    onReadingStarted: () -> Unit,
    modifier: Modifier = Modifier
) {
    val chapterIndex = position.chapter
    val chapter = chapters[chapterIndex]
    val blocks = remember(chapter, chapterIndex, prefs, fontSizeSp) {
        buildReaderBlocks(chapter, prefs, fontSizeSp)
    }
    val lineHeight = with(LocalDensity.current) { (fontSizeSp * prefs.spacing.multiplier).sp.toDp() }
    val latestPositionChange by rememberUpdatedState(onPositionChange)
    val latestToggle by rememberUpdatedState(onToggleControls)
    val latestReadingStarted by rememberUpdatedState(onReadingStarted)

    key(chapterIndex) {
        val listState = rememberLazyListState(position.item.coerceIn(0, blocks.lastIndex))

        val dragged by listState.interactionSource.collectIsDraggedAsState()
        LaunchedEffect(dragged) { if (dragged) latestReadingStarted() }

        LaunchedEffect(position.item) {
            val target = position.item.coerceIn(0, blocks.lastIndex)
            if (!listState.isScrollInProgress && listState.firstVisibleItemIndex != target &&
                (listState.canScrollForward || target < listState.firstVisibleItemIndex)
            ) {
                listState.scrollToItem(target)
            }
        }

        LaunchedEffect(listState) {
            snapshotFlow { listState.firstVisibleItemIndex to listState.isScrollInProgress }
                .distinctUntilChanged()
                .collect { (index, scrolling) ->
                    val item = index.coerceIn(0, blocks.lastIndex)
                    state.pageCount = 0
                    state.anchorItem = item
                    state.visibleItems = item..item
                    if (!scrolling) latestPositionChange(ReadingPosition(chapterIndex, item, 0))
                }
        }

        LazyColumn(
            state = listState,
            modifier = modifier
                .fillMaxSize()
                .background(palette.pageBg)
                .pointerInput(Unit) { detectTapGestures { latestToggle() } },
            contentPadding = PaddingValues(
                start = prefs.margin.horizontalDp.dp,
                end = prefs.margin.horizontalDp.dp,
                top = 112.dp,
                bottom = bottomPadding.dp
            )
        ) {
            itemsIndexed(blocks) { _, block ->
                if (block.text.isEmpty()) {
                    Spacer(Modifier.height(1.dp))
                } else {
                    Text(
                        text = block.text,
                        style = block.style,
                        color = palette.inkPrimary,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = lineHeight * block.spaceBefore)
                    )
                }
            }
            item {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(top = 28.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    if (chapterIndex > 0) {
                        ChapterButton("Previous", palette) { onChangeChapter(ReadingPosition(chapterIndex - 1, 0)) }
                    } else {
                        Spacer(Modifier.width(1.dp))
                    }
                    if (chapterIndex < chapters.lastIndex) {
                        ChapterButton("Next chapter", palette) { onChangeChapter(ReadingPosition(chapterIndex + 1, 0)) }
                    } else {
                        Text("The end", style = RUNNING_STYLE, color = palette.accent)
                    }
                }
            }
        }
    }
}

@Composable
private fun ChapterButton(label: String, palette: ReaderPalette, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(palette.chipBg)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp)
    ) {
        Text(label, style = RUNNING_STYLE.copy(fontSize = 14.sp), color = palette.inkPrimary)
    }
}
