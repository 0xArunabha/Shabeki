package com.shabeki.player.ui.reader

import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerDefaults
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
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
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.shabeki.player.data.db.BookHighlightEntity
import com.shabeki.player.data.model.BookChapter
import com.shabeki.player.data.model.BookImage
import com.shabeki.player.data.model.PageTurnStyle
import com.shabeki.player.data.model.ReaderPrefs
import com.shabeki.player.data.model.ReadingPosition
import com.shabeki.player.ui.components.PaperGrainOverlay
import com.shabeki.player.ui.theme.HindSiliguriFamily
import com.shabeki.player.ui.theme.IbmPlexSansFamily
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.yield
import kotlin.math.roundToInt
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.DrawScope
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** What the reader's toolbars need to know about, and ask of, the visible text. */
@Stable
internal class ReaderViewState {
    var pageCount by mutableIntStateOf(0)
    var page by mutableIntStateOf(0)
    var anchorItem by mutableIntStateOf(0)
    var anchorCharOffset by mutableIntStateOf(0)
    var visibleItems by mutableStateOf(0..0)
    var requestedPage by mutableStateOf<Int?>(null)
    var requestedTurnDelta by mutableIntStateOf(0)
}

private class Typeset(
    val layouts: List<TextLayoutResult?>,
    val imageSizes: Map<Int, IntSize>,
    val pages: List<BookPage>
)

private val readerBitmapCache = LruCache<String, ImageBitmap>(10)

internal fun decodeSampledBookBitmap(path: String, reqWidthPx: Int, reqHeightPx: Int): ImageBitmap? {
    val safeW = reqWidthPx.coerceIn(64, 1280)
    val safeH = reqHeightPx.coerceIn(64, 1600)
    val key = "$path|${safeW}x$safeH"
    readerBitmapCache.get(key)?.let { return it }

    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(path, bounds)
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

    var sample = 1
    while ((bounds.outWidth / (sample * 2)) >= safeW && (bounds.outHeight / (sample * 2)) >= safeH) {
        sample *= 2
    }
    val opts = BitmapFactory.Options().apply { inSampleSize = sample }
    val bmp = runCatching { BitmapFactory.decodeFile(path, opts) }.getOrNull() ?: return null
    val img = bmp.asImageBitmap()
    readerBitmapCache.put(key, img)
    return img
}

internal fun fitBookImageSize(image: BookImage, pageWidthPx: Int, maxHeightPx: Int): IntSize {
    if (pageWidthPx <= 0 || maxHeightPx <= 0) return IntSize.Zero
    val srcW = image.width.takeIf { it > 0 } ?: pageWidthPx
    val srcH = image.height.takeIf { it > 0 } ?: (pageWidthPx * 2 / 3)
    // Scale proportionally to fill page width, unless a very tall image exceeds max page height.
    val scale = minOf(pageWidthPx.toFloat() / srcW.toFloat(), maxHeightPx.toFloat() / srcH.toFloat())
    val w = (srcW * scale).roundToInt().coerceIn(32, pageWidthPx)
    val h = (srcH * scale).roundToInt().coerceIn(32, maxHeightPx)
    return IntSize(w, h)
}

private val RUNNING_LINE_HEIGHT = 36.dp
private val RUNNING_STYLE = TextStyle(fontFamily = IbmPlexSansFamily, fontSize = 12.sp)

private fun runningStyleFor(text: String): TextStyle =
    if (containsBengaliScript(text)) RUNNING_STYLE.copy(fontFamily = HindSiliguriFamily) else RUNNING_STYLE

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
    modifier: Modifier = Modifier,
    highlights: List<BookHighlightEntity> = emptyList(),
    activeSelection: ReaderSelection? = null,
    speechHighlight: ReaderSelection? = null,
    wordsPerMinute: Int = 220,
    leftHandedTapZones: Boolean = false,
    onUpdateSelection: (ReaderSelection?) -> Unit = {},
    onTapHighlight: (BookHighlightEntity) -> Unit = {},
    onRecordReadingPace: (Int) -> Unit = {}
) {
    val chapterIndex = position.chapter
    val chapter = chapters[chapterIndex]
    val density = LocalDensity.current
    val measurer = rememberTextMeasurer(cacheSize = 0)
    var area by remember { mutableStateOf(IntSize.Zero) }
    val margin = prefs.margin.horizontalDp.dp

    val chapterBengali = remember(chapter) { isBengaliChapter(chapter) }
    val textMetrics = remember(prefs, chapterBengali) { computeReaderTextMetrics(prefs, chapterBengali) }
    val blocks = remember(chapter, chapterIndex, prefs, fontSizeSp) {
        buildReaderBlocks(chapter, prefs, fontSizeSp)
    }
    var typeset by remember(blocks, area, density) { mutableStateOf<Typeset?>(null) }

    LaunchedEffect(blocks, area, density) {
        if (area.width <= 0 || area.height <= 0) return@LaunchedEffect
        val lineHeightPx = with(density) { (fontSizeSp * textMetrics.spacingMultiplier).sp.toPx() }
        val captionGapPx = with(density) { 8.dp.toPx() }
        val layouts = ArrayList<TextLayoutResult?>(blocks.size)
        val imageSizes = HashMap<Int, IntSize>()
        val measured = ArrayList<MeasuredBlock>(blocks.size)
        blocks.forEachIndexed { index, block ->
            val img = block.image
            if (img != null) {
                val captionLayout = if (block.text.isEmpty()) null else measurer.measure(
                    text = block.text,
                    style = block.style,
                    constraints = Constraints(minWidth = area.width, maxWidth = area.width)
                )
                layouts.add(captionLayout)
                val captionH = captionLayout?.size?.height?.toFloat() ?: 0f
                val maxImgH = (area.height - captionH - if (captionH > 0f) captionGapPx else 0f)
                    .coerceAtLeast(area.height * 0.45f)
                    .toInt()
                val imgSize = fitBookImageSize(img, area.width, maxImgH)
                imageSizes[index] = imgSize
                val blockHeight = imgSize.height.toFloat() + if (captionH > 0f) captionGapPx + captionH else 0f
                val isTall = imgSize.height.toFloat() >= area.height * 0.52f
                measured.add(
                    MeasuredBlock(
                        lineTops = floatArrayOf(0f),
                        lineBottoms = floatArrayOf(blockHeight),
                        lineStarts = intArrayOf(0),
                        textLength = block.text.length,
                        spaceBefore = if (isTall) 0f else lineHeightPx * block.spaceBefore,
                        keepWithNext = false,
                        soloPage = isTall
                    )
                )
            } else {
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
            }
            // Long chapters are typeset in batches so the screen stays responsive.
            if (index % 12 == 11) yield()
        }
        typeset = Typeset(layouts, imageSizes, paginate(measured, area.height.toFloat()))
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
                    highlights = highlights,
                    activeSelection = activeSelection,
                    speechHighlight = speechHighlight,
                    wordsPerMinute = wordsPerMinute,
                    leftHandedTapZones = leftHandedTapZones,
                    onUpdateSelection = onUpdateSelection,
                    onTapHighlight = onTapHighlight,
                    onRecordReadingPace = onRecordReadingPace,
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
    highlights: List<BookHighlightEntity>,
    activeSelection: ReaderSelection?,
    speechHighlight: ReaderSelection?,
    wordsPerMinute: Int,
    leftHandedTapZones: Boolean,
    onUpdateSelection: (ReaderSelection?) -> Unit,
    onTapHighlight: (BookHighlightEntity) -> Unit,
    onRecordReadingPace: (Int) -> Unit,
    onPositionChange: (ReadingPosition) -> Unit,
    onChangeChapter: (ReadingPosition) -> Unit,
    onToggleControls: () -> Unit,
    onReadingStarted: () -> Unit
) {
    val chapterIndex = position.chapter
    val chapter = chapters[chapterIndex]
    val pages = typeset.pages
    val chapterHighlights = remember(highlights, chapterIndex) {
        highlights.filter { it.chapterIndex == chapterIndex }
    }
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
    val latestRecordPace by rememberUpdatedState(onRecordReadingPace)

    // Swiping a page puts the toolbars away.
    val dragged by pagerState.interactionSource.collectIsDraggedAsState()
    LaunchedEffect(dragged) { if (dragged) latestReadingStarted() }

    fun publish(pagerPage: Int) {
        val index = (pagerPage - lead).coerceIn(0, pages.lastIndex)
        val slices = pages[index].slices
        val (anchorItem, anchorChar) = pageAnchor(pages[index])
        state.pageCount = pages.size
        state.page = index
        state.anchorItem = anchorItem
        state.anchorCharOffset = anchorChar
        state.visibleItems = slices.first().block..slices.last().block
    }

    fun report(pagerPage: Int) {
        val (item, char) = pageAnchor(pages[pagerPage - lead])
        latestPositionChange(ReadingPosition(chapterIndex, item, char))
    }

    LaunchedEffect(Unit) {
        var pageEnteredAtMs = System.currentTimeMillis()
        var previousPageIdx = (initialPage - lead).coerceIn(0, pages.lastIndex)
        publish(initialPage)
        // "Open at the end" requests are turned into a real position straight away.
        if (position.charOffset == Int.MAX_VALUE) report(initialPage)
        // Otherwise only report once the reader moves, so re-typesetting never shifts the place.
        snapshotFlow { pagerState.settledPage }
            .distinctUntilChanged()
            .drop(1)
            .collect { settled ->
                onUpdateSelection(null)
                val now = System.currentTimeMillis()
                val newPageIdx = settled - lead
                if (newPageIdx == previousPageIdx + 1 && previousPageIdx in pages.indices) {
                    val words = pages[previousPageIdx].slices.sumOf { s ->
                        val b = blocks[s.block]
                        if (b.image != null) 0 else countWordsInText(b.text.text.substring(s.startChar, s.endChar))
                    }
                    computeMeasuredSampleWpm(words, now - pageEnteredAtMs)?.let(latestRecordPace)
                }
                pageEnteredAtMs = now
                if (newPageIdx in pages.indices) previousPageIdx = newPageIdx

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
            publish(target)
        }
    }

    LaunchedEffect(state.requestedPage) {
        val requested = state.requestedPage ?: return@LaunchedEffect
        val target = lead + requested.coerceIn(0, pages.lastIndex)
        pagerState.scrollToPage(target)
        publish(target)
        state.requestedPage = null
    }

    // Turn pages automatically while Read Aloud follows along across sentences.
    LaunchedEffect(speechHighlight) {
        val speech = speechHighlight ?: return@LaunchedEffect
        if (speech.chapterIndex == chapterIndex) {
            val target = lead + pageIndexFor(pages, speech.startItem, speech.startChar)
            if (!pagerState.isScrollInProgress && target != pagerState.currentPage) {
                pagerState.animateScrollToPage(target, animationSpec = tween(380, easing = FastOutSlowInEasing))
                publish(target)
            }
        }
    }

    var curlAnchorY by remember { mutableFloatStateOf(0.80f) }

    fun turn(step: Int) {
        if (activeSelection != null) onUpdateSelection(null)
        latestReadingStarted()
        val target = (pagerState.currentPage + step).coerceIn(0, total - 1)
        scope.launch {
            pagerState.animateScrollToPage(
                target,
                animationSpec = tween(
                    durationMillis = if (prefs.turnStyle == PageTurnStyle.CURL) 480 else 420,
                    easing = CubicBezierEasing(0.22f, 0.85f, 0.30f, 1.0f)
                )
            )
        }
    }

    LaunchedEffect(state.requestedTurnDelta) {
        val delta = state.requestedTurnDelta
        if (delta != 0) {
            state.requestedTurnDelta = 0
            curlAnchorY = 0.80f
            turn(delta)
        }
    }

    HorizontalPager(
        state = pagerState,
        userScrollEnabled = activeSelection == null,
        beyondViewportPageCount = 1,
        flingBehavior = PagerDefaults.flingBehavior(
            state = pagerState,
            snapAnimationSpec = spring(dampingRatio = 0.90f, stiffness = 360f)
        ),
        modifier = Modifier
            .fillMaxSize()
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        val pt = event.changes.firstOrNull()
                        if (pt != null && size.height > 0 &&
                            (event.type == PointerEventType.Press || event.type == PointerEventType.Move)
                        ) {
                            curlAnchorY = (pt.position.y / size.height.toFloat()).coerceIn(0.14f, 0.86f)
                        }
                    }
                }
            }
    ) { pagerPage ->
        val turnStyle = prefs.turnStyle
        val stacked = turnStyle == PageTurnStyle.FLIP || turnStyle == PageTurnStyle.CURL
        val curlFrontPath = remember { Path() }
        val curlFlapPath = remember { Path() }
        val curlShadowPath = remember { Path() }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .zIndex(if (stacked) -pagerPage.toFloat() else 0f)
                .graphicsLayer {
                    if (!stacked) return@graphicsLayer
                    // Positive while this page is being turned over to the left.
                    val turned = (pagerState.currentPage - pagerPage) + pagerState.currentPageOffsetFraction
                    // Hold every page still, so that they lie stacked like a book.
                    translationX = turned.coerceIn(-1f, 1f) * size.width
                    if (turned >= 1f || turned < -1f) {
                        alpha = 0f
                    } else if (turnStyle == PageTurnStyle.FLIP && turned > 0f) {
                        transformOrigin = TransformOrigin(0f, 0.5f)
                        rotationY = -90f * turned
                        cameraDistance = FLIP_CAMERA_DISTANCE * density
                    }
                }
                .drawWithContent {
                    val turned = (pagerState.currentPage - pagerPage) + pagerState.currentPageOffsetFraction
                    when (turnStyle) {
                        PageTurnStyle.SLIDE -> drawContent()
                        PageTurnStyle.FLIP -> {
                            drawContent()
                            if (turned > 0f && turned < 1f) {
                                drawFlipLeafLight(turned)
                            } else if (turned < 0f && turned > -1f) {
                                drawFlipCastShadow(turned + 1f, FLIP_CAMERA_DISTANCE * density * 72f)
                            }
                        }
                        PageTurnStyle.CURL -> {
                            if (turned > 0f && turned < 1f) {
                                val geom = computePageCurlGeometry(
                                    progress = turned,
                                    width = size.width,
                                    height = size.height,
                                    anchorYFraction = curlAnchorY,
                                    maxCurlWidthPx = 68.dp.toPx()
                                )
                                curlFrontPath.reset()
                                curlFrontPath.moveTo(-size.width, 0f)
                                curlFrontPath.lineTo(geom.topCreaseX, 0f)
                                curlFrontPath.lineTo(geom.bottomCreaseX, size.height)
                                curlFrontPath.lineTo(-size.width, size.height)
                                curlFrontPath.close()

                                clipPath(curlFrontPath) {
                                    this@drawWithContent.drawContent()
                                }

                                // Soft curved underside paper roll along the diagonal peel crease.
                                val wFlap = geom.flapWidth
                                if (wFlap > 1f) {
                                    val bulge = wFlap * 0.24f
                                    val ctrlY = curlAnchorY.coerceIn(0.16f, 0.84f) * size.height
                                    val ctrlCreaseX = geom.topCreaseX +
                                        (geom.bottomCreaseX - geom.topCreaseX) * (ctrlY / size.height.coerceAtLeast(1f))
                                    curlFlapPath.reset()
                                    curlFlapPath.moveTo(geom.topCreaseX, 0f)
                                    curlFlapPath.lineTo(
                                        geom.topCreaseX + geom.normalX * (wFlap * 0.86f),
                                        geom.normalY * (wFlap * 0.86f)
                                    )
                                    curlFlapPath.quadraticTo(
                                        ctrlCreaseX + geom.normalX * (wFlap + bulge),
                                        ctrlY + geom.normalY * (wFlap + bulge),
                                        geom.bottomCreaseX + geom.normalX * (wFlap * 0.86f),
                                        size.height + geom.normalY * (wFlap * 0.86f)
                                    )
                                    curlFlapPath.lineTo(geom.bottomCreaseX, size.height)
                                    curlFlapPath.close()

                                    val midY = size.height * 0.5f
                                    val isBrightPaper = palette.pageBg.luminance() > 0.4f
                                    val backPaper = lerp(
                                        palette.pageBg,
                                        palette.barBg,
                                        if (isBrightPaper) 0.36f else 0.52f
                                    )
                                    // Soft drop shadow cast by the curled outer lip onto the turning front sheet.
                                    val lipShadowPx = 11.dp.toPx() * (0.25f + 0.75f * geom.archFactor)
                                    val outerTopX = geom.topCreaseX + geom.normalX * (wFlap * 0.86f)
                                    val outerTopY = geom.normalY * (wFlap * 0.86f)
                                    val outerBottomX = geom.bottomCreaseX + geom.normalX * (wFlap * 0.86f)
                                    val outerBottomY = size.height + geom.normalY * (wFlap * 0.86f)
                                    val lipPath = Path().apply {
                                        moveTo(outerTopX, outerTopY)
                                        quadraticTo(
                                            ctrlCreaseX + geom.normalX * (wFlap + bulge),
                                            ctrlY + geom.normalY * (wFlap + bulge),
                                            outerBottomX,
                                            outerBottomY
                                        )
                                        lineTo(
                                            outerBottomX + geom.normalX * lipShadowPx,
                                            outerBottomY + geom.normalY * lipShadowPx
                                        )
                                        quadraticTo(
                                            ctrlCreaseX + geom.normalX * (wFlap + bulge + lipShadowPx),
                                            ctrlY + geom.normalY * (wFlap + bulge + lipShadowPx),
                                            outerTopX + geom.normalX * lipShadowPx,
                                            outerTopY + geom.normalY * lipShadowPx
                                        )
                                        close()
                                    }
                                    drawPath(
                                        path = lipPath,
                                        brush = Brush.linearGradient(
                                            0.0f to Color.Black.copy(alpha = if (isBrightPaper) 0.14f else 0.32f),
                                            1.0f to Color.Transparent,
                                            start = Offset(
                                                geom.midCreaseX + geom.normalX * (wFlap + bulge),
                                                midY + geom.normalY * (wFlap + bulge)
                                            ),
                                            end = Offset(
                                                geom.midCreaseX + geom.normalX * (wFlap + bulge + lipShadowPx),
                                                midY + geom.normalY * (wFlap + bulge + lipShadowPx)
                                            )
                                        )
                                    )
                                    // Solid opaque paper back prevents underlying page ink from showing through the curl.
                                    drawPath(path = curlFlapPath, color = backPaper)
                                    val sheen = if (isBrightPaper) {
                                        Color.White.copy(alpha = 0.46f)
                                    } else {
                                        Color.White.copy(alpha = 0.15f)
                                    }
                                    drawPath(
                                        path = curlFlapPath,
                                        brush = Brush.linearGradient(
                                            0.00f to Color.Black.copy(alpha = if (isBrightPaper) 0.10f else 0.24f),
                                            0.18f to Color.Black.copy(alpha = if (isBrightPaper) 0.04f else 0.12f),
                                            0.42f to Color.Transparent,
                                            0.72f to sheen,
                                            0.93f to Color.Black.copy(alpha = if (isBrightPaper) 0.12f else 0.24f),
                                            1.00f to Color.Black.copy(alpha = if (isBrightPaper) 0.26f else 0.40f),
                                            start = Offset(
                                                geom.midCreaseX + geom.normalX * (wFlap + bulge),
                                                midY + geom.normalY * (wFlap + bulge)
                                            ),
                                            end = Offset(geom.midCreaseX, midY)
                                        )
                                    )
                                }
                            } else {
                                drawContent()
                                // Cast shadow onto the next uncovered page right along the diagonal fold.
                                if (turned < 0f && turned > -1f) {
                                    val geom = computePageCurlGeometry(
                                        progress = 1f + turned,
                                        width = size.width,
                                        height = size.height,
                                        anchorYFraction = curlAnchorY,
                                        maxCurlWidthPx = 68.dp.toPx()
                                    )
                                    val shadowW = 40.dp.toPx() * (0.20f + 0.80f * geom.archFactor)
                                    val shadowAlpha = (0.28f * (0.25f + 0.75f * geom.archFactor)).coerceIn(0f, 0.30f)
                                    if (shadowW > 1f && shadowAlpha > 0.01f) {
                                        curlShadowPath.reset()
                                        curlShadowPath.moveTo(geom.topCreaseX - 2f, 0f)
                                        curlShadowPath.lineTo(
                                            geom.topCreaseX - geom.normalX * shadowW,
                                            -geom.normalY * shadowW
                                        )
                                        curlShadowPath.lineTo(
                                            geom.bottomCreaseX - geom.normalX * shadowW,
                                            size.height - geom.normalY * shadowW
                                        )
                                        curlShadowPath.lineTo(geom.bottomCreaseX - 2f, size.height)
                                        curlShadowPath.close()

                                        val midY = size.height * 0.5f
                                        drawPath(
                                            path = curlShadowPath,
                                            brush = Brush.linearGradient(
                                                0.00f to Color.Black.copy(alpha = shadowAlpha),
                                                0.45f to Color.Black.copy(alpha = shadowAlpha * 0.38f),
                                                1.00f to Color.Transparent,
                                                start = Offset(geom.midCreaseX, midY),
                                                end = Offset(
                                                    geom.midCreaseX - geom.normalX * shadowW,
                                                    midY - geom.normalY * shadowW
                                                )
                                            )
                                        )
                                    }
                                }
                            }
                        }
                    }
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
                index < 0 -> NeighbourPage(
                    label = "Previous chapter",
                    title = chapters[chapterIndex - 1].title,
                    palette = palette,
                    leftHandedTapZones = leftHandedTapZones,
                    onTurn = ::turn,
                    onToggleControls = latestToggle
                )
                index >= pages.size -> NeighbourPage(
                    label = "Next chapter",
                    title = chapters[chapterIndex + 1].title,
                    palette = palette,
                    leftHandedTapZones = leftHandedTapZones,
                    onTurn = ::turn,
                    onToggleControls = latestToggle
                )
                else -> TextPage(
                    heading = if (index % 2 == 0) bookTitle else chapter.title,
                    chapterIndex = chapterIndex,
                    page = pages[index],
                    pageNumber = index + 1,
                    pageCount = pages.size,
                    chapter = chapter,
                    blocks = blocks,
                    layouts = typeset.layouts,
                    imageSizes = typeset.imageSizes,
                    margin = prefs.margin.horizontalDp,
                    palette = palette,
                    chapterHighlights = chapterHighlights,
                    activeSelection = activeSelection,
                    speechHighlight = speechHighlight,
                    wordsPerMinute = wordsPerMinute,
                    leftHandedTapZones = leftHandedTapZones,
                    onUpdateSelection = onUpdateSelection,
                    onTapHighlight = onTapHighlight,
                    onTurn = ::turn,
                    onToggleControls = latestToggle
                )
            }
        }
    }
}

@Composable
private fun NeighbourPage(
    label: String,
    title: String,
    palette: ReaderPalette,
    leftHandedTapZones: Boolean,
    onTurn: (Int) -> Unit,
    onToggleControls: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .pointerInput(leftHandedTapZones) {
                detectTapGestures { tap ->
                    when {
                        tap.x < size.width * 0.3f -> onTurn(if (leftHandedTapZones) 1 else -1)
                        tap.x > size.width * 0.7f -> onTurn(if (leftHandedTapZones) -1 else 1)
                        else -> onToggleControls()
                    }
                }
            }
            .padding(40.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(label, style = RUNNING_STYLE, color = palette.inkMuted)
        Spacer(Modifier.height(12.dp))
        Text(title, style = runningStyleFor(title).copy(fontSize = 20.sp), color = palette.inkPrimary, textAlign = TextAlign.Center)
    }
}

private const val FLIP_CAMERA_DISTANCE = 30f
private val MarkerEasing = CubicBezierEasing(0.25f, 0.1f, 0.25f, 1f)

/** The warm wash of the reading lamp over the sentence being read aloud. */
private fun readAloudLampTint(isDark: Boolean): Color =
    if (isDark) Color(0xFFFFB761).copy(alpha = 0.24f) else Color(0xFFF2A93B).copy(alpha = 0.30f)

/**
 * Paints [start] until [end] of [layout] the way a highlighter would: a band over the body of each
 * line with soft ends, laid down in reading order as far as [progress] has got.
 */
private fun DrawScope.drawMarkerStroke(layout: TextLayoutResult, start: Int, end: Int, color: Color, progress: Float) {
    if (progress <= 0f || end <= start) return
    val firstLine = layout.getLineForOffset(start)
    val lastLine = layout.getLineForOffset((end - 1).coerceAtLeast(start))
    // The pen keeps one speed across line breaks, so measure all the ink first.
    var total = 0f
    for (line in firstLine..lastLine) {
        val span = markerSpan(layout, line, start, end) ?: continue
        total += span.second - span.first
    }
    if (total <= 0f) return
    var ink = total * progress.coerceIn(0f, 1f)
    val bleed = 1.5.dp.toPx()
    val radius = CornerRadius(3.dp.toPx())
    for (line in firstLine..lastLine) {
        if (ink <= 0f) break
        val span = markerSpan(layout, line, start, end) ?: continue
        val top = layout.getLineTop(line)
        val h = layout.getLineBottom(line) - top
        val full = span.second - span.first
        val w = minOf(full, ink)
        ink -= full
        drawRoundRect(
            color = color,
            topLeft = Offset(span.first - bleed, top + h * 0.14f),
            size = Size(w + bleed * 2f, h * 0.78f),
            cornerRadius = radius
        )
    }
}

private fun markerSpan(layout: TextLayoutResult, line: Int, start: Int, end: Int): Pair<Float, Float>? {
    val lineStart = layout.getLineStart(line)
    val lineEnd = layout.getLineEnd(line, visibleEnd = true)
    val s = maxOf(start, lineStart)
    val e = minOf(end, lineEnd)
    if (e <= s) return null
    val a = layout.getHorizontalPosition(s, usePrimaryDirection = true)
    val b = if (e >= lineEnd) layout.getLineRight(line) else layout.getHorizontalPosition(e, usePrimaryDirection = true)
    return when {
        b > a -> a to b
        a > b -> b to a
        else -> null
    }
}

/** The turning leaf darkens as it tips away from the lamp, deepest at the spine, with a sheen across it. */
private fun DrawScope.drawFlipLeafLight(p: Float) {
    drawRect(
        Brush.horizontalGradient(
            0f to Color.Black.copy(alpha = 0.12f + 0.34f * p),
            0.3f to Color.Black.copy(alpha = 0.04f + 0.18f * p),
            1f to Color.Black.copy(alpha = 0.06f + 0.22f * p)
        )
    )
    val sheen = sin(p * PI.toFloat()) * 0.11f
    if (sheen > 0.005f) {
        drawRect(
            Brush.horizontalGradient(
                0.36f to Color.Transparent,
                0.62f to Color.White.copy(alpha = sheen),
                0.86f to Color.Transparent
            )
        )
    }
}

/**
 * The page beneath a turning leaf: dim while it is covered, with a soft shadow just past the leaf's
 * edge that spreads and fades as the leaf rises. [cameraPx] matches the leaf layer's perspective so
 * the shadow stays under its projected edge.
 */
private fun DrawScope.drawFlipCastShadow(p: Float, cameraPx: Float) {
    val theta = p * (PI.toFloat() / 2f)
    val w = size.width
    val lift = w * sin(theta)
    val edge = (w * cos(theta) * cameraPx / (cameraPx - lift).coerceAtLeast(1f)).coerceIn(0f, w)
    val reach = 24.dp.toPx() + 72.dp.toPx() * p
    drawRect(Color.Black.copy(alpha = 0.10f * (1f - p)))
    drawRect(
        Brush.horizontalGradient(
            listOf(Color.Black.copy(alpha = 0.34f * (1f - p)), Color.Transparent),
            startX = edge,
            endX = edge + reach
        ),
        topLeft = Offset(edge, 0f),
        size = Size(reach, size.height)
    )
}

private fun highlightTintColor(colorId: String, isDark: Boolean): Color = when (HighlightColor.fromId(colorId)) {
    HighlightColor.YELLOW -> Color(0xFFF3C644).copy(alpha = if (isDark) 0.28f else 0.38f)
    HighlightColor.SAGE -> Color(0xFF6FA975).copy(alpha = if (isDark) 0.28f else 0.34f)
    HighlightColor.ROSE -> Color(0xFFD86747).copy(alpha = if (isDark) 0.28f else 0.28f)
    HighlightColor.SKY -> Color(0xFF5D92BA).copy(alpha = if (isDark) 0.28f else 0.30f)
}

private fun hitTestPageSliceChar(
    pos: Offset,
    page: BookPage,
    blocks: List<ReaderBlock>,
    layouts: List<TextLayoutResult?>
): Pair<Int, Int>? {
    var bestBlock = -1
    var bestLayout: TextLayoutResult? = null
    var bestSlice: PageSlice? = null
    var bestDist = Float.MAX_VALUE

    for (slice in page.slices) {
        if (blocks[slice.block].image != null) continue
        val layout = layouts[slice.block] ?: continue
        val origin = layout.getLineTop(slice.firstLine)
        val height = layout.getLineBottom(slice.endLine - 1) - origin
        val top = slice.top
        val bottom = top + height
        val dist = when {
            pos.y < top -> top - pos.y
            pos.y > bottom -> pos.y - bottom
            else -> 0f
        }
        if (dist < bestDist) {
            bestDist = dist
            bestBlock = slice.block
            bestLayout = layout
            bestSlice = slice
        }
        if (dist == 0f) break
    }

    if (bestBlock < 0 || bestLayout == null || bestSlice == null || bestDist > 64f) return null
    val origin = bestLayout.getLineTop(bestSlice.firstLine)
    val maxLineBottom = bestLayout.getLineBottom(bestSlice.endLine - 1)
    val localY = (pos.y - (bestSlice.top - origin)).coerceIn(origin, (maxLineBottom - 1f).coerceAtLeast(origin))
    val offset = bestLayout.getOffsetForPosition(Offset(pos.x.coerceAtLeast(0f), localY))
        .coerceIn(bestSlice.startChar, bestSlice.endChar.coerceAtLeast(bestSlice.startChar))
    return bestBlock to offset
}

private fun buildSelectionFromEndpoints(
    chapterIndex: Int,
    aItem: Int,
    aStart: Int,
    aEnd: Int,
    bItem: Int,
    bChar: Int,
    blocks: List<ReaderBlock>
): ReaderSelection? {
    if (aItem !in blocks.indices || bItem !in blocks.indices) return null
    val bWord = wordBoundsAt(blocks[bItem].text.text, bChar)
    val forward = bItem > aItem || (bItem == aItem && bWord.last + 1 >= aEnd)
    val startItem = if (forward) aItem else bItem
    val startChar = if (forward) aStart else bWord.first
    val endItem = if (forward) bItem else aItem
    val endChar = if (forward) (bWord.last + 1) else aEnd

    val text = if (startItem == endItem) {
        val raw = blocks[startItem].text.text
        val s = startChar.coerceIn(0, raw.length)
        val e = endChar.coerceIn(s, raw.length)
        raw.substring(s, e)
    } else {
        (startItem..endItem).mapNotNull { idx ->
            if (blocks[idx].image != null) return@mapNotNull null
            val raw = blocks[idx].text.text
            when (idx) {
                startItem -> raw.substring(startChar.coerceIn(0, raw.length))
                endItem -> raw.substring(0, endChar.coerceIn(0, raw.length))
                else -> raw
            }.takeIf { it.isNotBlank() }
        }.joinToString("\n\n")
    }.trim()

    if (text.isEmpty()) return null
    return ReaderSelection(chapterIndex, startItem, startChar, endItem, endChar, text)
}

private fun rangeForSelectionInItem(
    selection: ReaderSelection?,
    chapterIndex: Int,
    itemIndex: Int,
    itemLength: Int
): IntRange? {
    if (selection == null || selection.chapterIndex != chapterIndex || itemLength <= 0) return null
    if (itemIndex !in selection.startItem..selection.endItem) return null
    return when {
        selection.startItem == selection.endItem -> {
            val s = selection.startChar.coerceIn(0, itemLength)
            val e = selection.endChar.coerceIn(s, itemLength)
            if (e > s) s until e else null
        }
        itemIndex == selection.startItem -> {
            val s = selection.startChar.coerceIn(0, itemLength)
            if (itemLength > s) s until itemLength else null
        }
        itemIndex == selection.endItem -> {
            val e = selection.endChar.coerceIn(0, itemLength)
            if (e > 0) 0 until e else null
        }
        else -> 0 until itemLength
    }
}

@Composable
private fun TextPage(
    heading: String,
    chapterIndex: Int,
    page: BookPage,
    pageNumber: Int,
    pageCount: Int,
    chapter: BookChapter,
    blocks: List<ReaderBlock>,
    layouts: List<TextLayoutResult?>,
    imageSizes: Map<Int, IntSize>,
    margin: Int,
    palette: ReaderPalette,
    chapterHighlights: List<BookHighlightEntity>,
    activeSelection: ReaderSelection?,
    speechHighlight: ReaderSelection?,
    wordsPerMinute: Int,
    leftHandedTapZones: Boolean,
    onUpdateSelection: (ReaderSelection?) -> Unit,
    onTapHighlight: (BookHighlightEntity) -> Unit,
    onTurn: (Int) -> Unit,
    onToggleControls: () -> Unit
) {
    val haptic = LocalHapticFeedback.current
    val isDark = palette.pageBg.luminance() < 0.35f
    var canvasOffset by remember { mutableStateOf(Offset.Zero) }

    // The sentence being read aloud is laid down in lamp light, like a marker drawn along the line.
    val speechSweep = remember { Animatable(1f) }
    LaunchedEffect(speechHighlight) {
        if (speechHighlight == null) return@LaunchedEffect
        speechSweep.snapTo(0f)
        speechSweep.animateTo(1f, tween(durationMillis = 460, easing = MarkerEasing))
    }
    // A highlight made a moment ago is stroked on rather than appearing all at once.
    val freshSweeps = remember { mutableStateMapOf<Long, Animatable<Float, AnimationVector1D>>() }
    val knownHighlightIds = remember { arrayOfNulls<Set<Long>>(1) }
    LaunchedEffect(chapterHighlights) {
        val ids = chapterHighlights.mapTo(HashSet()) { it.id }
        val known = knownHighlightIds[0]
        knownHighlightIds[0] = ids
        if (known == null) return@LaunchedEffect
        for (id in ids - known) {
            val sweep = Animatable(0f)
            freshSweeps[id] = sweep
            launch {
                try {
                    sweep.animateTo(1f, tween(durationMillis = 560, easing = MarkerEasing))
                } finally {
                    freshSweeps.remove(id)
                }
            }
        }
    }

    val pageText = remember(page) {
        page.slices.joinToString("\n") {
            val block = blocks[it.block]
            if (block.image != null && block.text.isEmpty()) "Illustration"
            else block.text.text.substring(it.startChar, it.endChar)
        }
    }
    val first = page.slices.first()
    val minutes = remember(page, wordsPerMinute) {
        minutesLeft(chapter, first.block - 1, first.startChar, wordsPerMinute)
    }
    val pageImages by produceState<Map<Int, ImageBitmap>>(emptyMap(), page, imageSizes) {
        val requests = page.slices.mapNotNull { s ->
            val img = blocks[s.block].image ?: return@mapNotNull null
            val targetSize = imageSizes[s.block] ?: return@mapNotNull null
            Triple(s.block, img.path, targetSize)
        }
        value = if (requests.isEmpty()) emptyMap() else withContext(Dispatchers.IO) {
            buildMap {
                requests.forEach { (blockIdx, path, sz) ->
                    decodeSampledBookBitmap(path, sz.width, sz.height)?.let { put(blockIdx, it) }
                }
            }
        }
    }
    val captionGapPx = with(LocalDensity.current) { 8.dp.toPx() }
    val latestSelection by rememberUpdatedState(activeSelection)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = margin.dp)
            .pointerInput(page, chapterHighlights, leftHandedTapZones) {
                detectTapGestures { tap ->
                    if (latestSelection != null) {
                        onUpdateSelection(null)
                        return@detectTapGestures
                    }
                    val canvasPos = tap - canvasOffset
                    if (canvasPos.y >= 0f && canvasPos.x >= 0f) {
                        val hit = hitTestPageSliceChar(canvasPos, page, blocks, layouts)
                        if (hit != null) {
                            val (itemIdx, charIdx) = hit
                            val itemLen = blocks[itemIdx].text.length
                            val touchedHl = chapterHighlights.firstOrNull { hl ->
                                val r = highlightRangeForItem(hl, itemIdx, itemLen) ?: return@firstOrNull false
                                charIdx in r
                            }
                            if (touchedHl != null) {
                                onTapHighlight(touchedHl)
                                return@detectTapGestures
                            }
                        }
                    }
                    when {
                        tap.x < size.width * 0.3f -> onTurn(if (leftHandedTapZones) 1 else -1)
                        tap.x > size.width * 0.7f -> onTurn(if (leftHandedTapZones) -1 else 1)
                        else -> onToggleControls()
                    }
                }
            }
    ) {
        Box(Modifier.fillMaxWidth().height(RUNNING_LINE_HEIGHT), contentAlignment = Alignment.Center) {
            Text(heading, style = runningStyleFor(heading), color = palette.inkMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .onGloballyPositioned { canvasOffset = it.positionInParent() }
                .pointerInput(page, blocks, layouts) {
                    var anchorItem = -1
                    var anchorStart = 0
                    var anchorEnd = 0
                    detectDragGesturesAfterLongPress(
                        onDragStart = { startPos ->
                            val hit = hitTestPageSliceChar(startPos, page, blocks, layouts) ?: return@detectDragGesturesAfterLongPress
                            val (itemIdx, charIdx) = hit
                            val raw = blocks[itemIdx].text.text
                            val word = wordBoundsAt(raw, charIdx)
                            anchorItem = itemIdx
                            anchorStart = word.first
                            anchorEnd = (word.last + 1).coerceAtLeast(word.first + 1).coerceAtMost(raw.length)
                            if (anchorEnd > anchorStart) {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                onUpdateSelection(
                                    ReaderSelection(
                                        chapterIndex = chapterIndex,
                                        startItem = itemIdx,
                                        startChar = anchorStart,
                                        endItem = itemIdx,
                                        endChar = anchorEnd,
                                        selectedText = raw.substring(anchorStart, anchorEnd)
                                    )
                                )
                            }
                        },
                        onDrag = { change, _ ->
                            if (anchorItem < 0) return@detectDragGesturesAfterLongPress
                            change.consume()
                            val hit = hitTestPageSliceChar(change.position, page, blocks, layouts) ?: return@detectDragGesturesAfterLongPress
                            val sel = buildSelectionFromEndpoints(
                                chapterIndex = chapterIndex,
                                aItem = anchorItem,
                                aStart = anchorStart,
                                aEnd = anchorEnd,
                                bItem = hit.first,
                                bChar = hit.second,
                                blocks = blocks
                            )
                            if (sel != null) onUpdateSelection(sel)
                        },
                        onDragEnd = { anchorItem = -1 },
                        onDragCancel = { anchorItem = -1 }
                    )
                }
                .semantics { contentDescription = pageText }
        ) {
            val soloPicture = page.slices.size == 1 && blocks[page.slices[0].block].image != null
            page.slices.forEach { slice ->
                val block = blocks[slice.block]
                if (block.image != null) {
                    val imgSize = imageSizes[slice.block] ?: IntSize.Zero
                    val captionLayout = layouts[slice.block]
                    val totalSliceH = imgSize.height + if (captionLayout != null) captionGapPx + captionLayout.size.height else 0f
                    val drawTop = if (soloPicture) ((size.height - totalSliceH) / 2f).coerceAtLeast(0f) else slice.top
                    val bmp = pageImages[slice.block]
                    if (bmp != null && imgSize.width > 0 && imgSize.height > 0) {
                        val drawLeft = ((size.width - imgSize.width) / 2f).roundToInt().coerceAtLeast(0)
                        drawImage(
                            image = bmp,
                            dstOffset = IntOffset(drawLeft, drawTop.roundToInt()),
                            dstSize = imgSize
                        )
                    }
                    if (captionLayout != null) {
                        drawText(
                            captionLayout,
                            color = palette.inkMuted,
                            topLeft = Offset(0f, drawTop + imgSize.height + captionGapPx)
                        )
                    }
                    return@forEach
                }
                val layout = layouts[slice.block] ?: return@forEach
                val origin = layout.getLineTop(slice.firstLine)
                val height = layout.getLineBottom(slice.endLine - 1) - origin
                val slack = 6.dp.toPx()
                val yOffset = slice.top - origin
                val itemLen = block.text.length

                clipRect(left = -slack, top = slice.top, right = size.width + slack, bottom = slice.top + height) {
                    translate(top = yOffset) {
                        chapterHighlights.forEach { hl ->
                            val r = highlightRangeForItem(hl, slice.block, itemLen) ?: return@forEach
                            val s = maxOf(r.first, slice.startChar)
                            val e = minOf(r.last + 1, slice.endChar)
                            if (e > s) {
                                drawMarkerStroke(layout, s, e, highlightTintColor(hl.colorId, isDark), freshSweeps[hl.id]?.value ?: 1f)
                            }
                        }
                        rangeForSelectionInItem(speechHighlight, chapterIndex, slice.block, itemLen)?.let { r ->
                            val s = maxOf(r.first, slice.startChar)
                            val e = minOf(r.last + 1, slice.endChar)
                            if (e > s) {
                                drawMarkerStroke(layout, s, e, readAloudLampTint(isDark), speechSweep.value)
                            }
                        }
                        rangeForSelectionInItem(activeSelection, chapterIndex, slice.block, itemLen)?.let { r ->
                            val s = maxOf(r.first, slice.startChar)
                            val e = minOf(r.last + 1, slice.endChar)
                            if (e > s) {
                                drawPath(layout.getPathForRange(s, e), color = palette.accent.copy(alpha = 0.34f))
                            }
                        }
                    }
                    drawText(layout, color = palette.inkPrimary, topLeft = Offset(0f, yOffset))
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
    modifier: Modifier = Modifier,
    highlights: List<BookHighlightEntity> = emptyList(),
    activeSelection: ReaderSelection? = null,
    speechHighlight: ReaderSelection? = null,
    onUpdateSelection: (ReaderSelection?) -> Unit = {},
    onTapHighlight: (BookHighlightEntity) -> Unit = {}
) {
    val chapterIndex = position.chapter
    val chapter = chapters[chapterIndex]
    val chapterHighlights = remember(highlights, chapterIndex) {
        highlights.filter { it.chapterIndex == chapterIndex }
    }
    val haptic = LocalHapticFeedback.current
    val isDark = palette.pageBg.luminance() < 0.35f
    val latestSelection by rememberUpdatedState(activeSelection)
    val chapterBengali = remember(chapter) { isBengaliChapter(chapter) }
    val textMetrics = remember(prefs, chapterBengali) { computeReaderTextMetrics(prefs, chapterBengali) }
    val blocks = remember(chapter, chapterIndex, prefs, fontSizeSp) {
        buildReaderBlocks(chapter, prefs, fontSizeSp)
    }
    val lineHeight = with(LocalDensity.current) { (fontSizeSp * textMetrics.spacingMultiplier).sp.toDp() }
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
            itemsIndexed(blocks) { itemIdx, block ->
                if (block.image != null) {
                    val img = block.image
                    val scrollBmp by produceState<ImageBitmap?>(null, img.path) {
                        value = withContext(Dispatchers.IO) { decodeSampledBookBitmap(img.path, 960, 1280) }
                    }
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = lineHeight * block.spaceBefore),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        scrollBmp?.let { bmp ->
                            Image(
                                bitmap = bmp,
                                contentDescription = block.text.text.ifBlank { "Book illustration" },
                                contentScale = ContentScale.Fit,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(max = 520.dp)
                            )
                        }
                        if (block.text.isNotEmpty()) {
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = block.text,
                                style = block.style,
                                color = palette.inkMuted,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                } else if (block.text.isEmpty()) {
                    Spacer(Modifier.height(1.dp))
                } else {
                    val decorated = remember(block.text, chapterHighlights, activeSelection, speechHighlight, isDark) {
                        val len = block.text.length
                        buildAnnotatedString {
                            append(block.text)
                            chapterHighlights.forEach { hl ->
                                val r = highlightRangeForItem(hl, itemIdx, len) ?: return@forEach
                                addStyle(
                                    SpanStyle(
                                        background = highlightTintColor(hl.colorId, isDark),
                                        textDecoration = if (hl.note.isNotBlank()) TextDecoration.Underline else null
                                    ),
                                    r.first,
                                    r.last + 1
                                )
                            }
                            rangeForSelectionInItem(speechHighlight, chapterIndex, itemIdx, len)?.let { r ->
                                addStyle(SpanStyle(background = readAloudLampTint(isDark)), r.first, r.last + 1)
                            }
                            rangeForSelectionInItem(activeSelection, chapterIndex, itemIdx, len)?.let { r ->
                                addStyle(SpanStyle(background = palette.accent.copy(alpha = 0.34f)), r.first, r.last + 1)
                            }
                        }
                    }
                    var layoutRes by remember { mutableStateOf<TextLayoutResult?>(null) }
                    Text(
                        text = decorated,
                        style = block.style,
                        color = palette.inkPrimary,
                        onTextLayout = { layoutRes = it },
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = lineHeight * block.spaceBefore)
                            .pointerInput(itemIdx, block.text, chapterHighlights) {
                                detectTapGestures { pos ->
                                    if (latestSelection != null) {
                                        onUpdateSelection(null)
                                        return@detectTapGestures
                                    }
                                    val lr = layoutRes
                                    if (lr != null) {
                                        val off = lr.getOffsetForPosition(pos).coerceIn(0, block.text.length)
                                        val hl = chapterHighlights.firstOrNull {
                                            val r = highlightRangeForItem(it, itemIdx, block.text.length)
                                            r != null && off in r
                                        }
                                        if (hl != null) {
                                            onTapHighlight(hl)
                                            return@detectTapGestures
                                        }
                                    }
                                    latestToggle()
                                }
                            }
                            .pointerInput(itemIdx, block.text) {
                                var anchorStart = 0
                                var anchorEnd = 0
                                detectDragGesturesAfterLongPress(
                                    onDragStart = { startPos ->
                                        val lr = layoutRes ?: return@detectDragGesturesAfterLongPress
                                        val off = lr.getOffsetForPosition(startPos).coerceIn(0, (block.text.length - 1).coerceAtLeast(0))
                                        val raw = block.text.text
                                        val word = wordBoundsAt(raw, off)
                                        anchorStart = word.first
                                        anchorEnd = (word.last + 1).coerceIn(anchorStart, raw.length)
                                        if (anchorEnd > anchorStart) {
                                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                            onUpdateSelection(
                                                ReaderSelection(
                                                    chapterIndex, itemIdx, anchorStart, itemIdx, anchorEnd,
                                                    raw.substring(anchorStart, anchorEnd)
                                                )
                                            )
                                        }
                                    },
                                    onDrag = { change, _ ->
                                        val lr = layoutRes ?: return@detectDragGesturesAfterLongPress
                                        change.consume()
                                        val raw = block.text.text
                                        val curOff = lr.getOffsetForPosition(change.position).coerceIn(0, (raw.length - 1).coerceAtLeast(0))
                                        val word = wordBoundsAt(raw, curOff)
                                        val s = minOf(anchorStart, word.first).coerceIn(0, raw.length)
                                        val e = maxOf(anchorEnd, word.last + 1).coerceIn(s, raw.length)
                                        if (e > s) {
                                            onUpdateSelection(
                                                ReaderSelection(
                                                    chapterIndex, itemIdx, s, itemIdx, e,
                                                    raw.substring(s, e)
                                                )
                                            )
                                        }
                                    }
                                )
                            }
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

internal data class PageCurlGeometry(
    val topCreaseX: Float,
    val bottomCreaseX: Float,
    val midCreaseX: Float,
    val flapWidth: Float,
    val archFactor: Float,
    val normalX: Float,
    val normalY: Float
)

internal fun computePageCurlGeometry(
    progress: Float,
    width: Float,
    height: Float,
    anchorYFraction: Float,
    maxCurlWidthPx: Float
): PageCurlGeometry {
    val u = progress.coerceIn(0f, 1f)
    val midX = width * (1f - u)
    val arch = kotlin.math.sin(u * Math.PI).toFloat().coerceAtLeast(0f)
    val rawTilt = (anchorYFraction.coerceIn(0.10f, 0.90f) - 0.5f) * 2f
    val biasedTilt = if (kotlin.math.abs(rawTilt) < 0.16f) 0.24f else rawTilt
    val skew = biasedTilt * arch * (width * 0.22f)
    val topX = midX + skew
    val botX = midX - skew
    val dx = botX - topX
    val dy = height.coerceAtLeast(1f)
    val len = kotlin.math.hypot(dx.toDouble(), dy.toDouble()).toFloat().coerceAtLeast(1f)
    val nx = -dy / len
    val ny = dx / len
    val flapW = maxCurlWidthPx * (0.22f + 0.78f * arch)
    return PageCurlGeometry(
        topCreaseX = topX,
        bottomCreaseX = botX,
        midCreaseX = midX,
        flapWidth = flapW,
        archFactor = arch,
        normalX = nx,
        normalY = ny
    )
}
