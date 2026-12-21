package com.shabeki.player.ui.screens

import android.graphics.drawable.BitmapDrawable
import android.os.Build
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp as colorLerp
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp
import androidx.compose.ui.zIndex
import androidx.palette.graphics.Palette
import coil.compose.AsyncImagePainter
import coil.compose.rememberAsyncImagePainter
import coil.request.ImageRequest
import com.shabeki.player.data.model.BookItem
import com.shabeki.player.data.model.BookMediaType
import com.shabeki.player.data.model.BookProgress
import com.shabeki.player.ui.components.KeyFinish
import com.shabeki.player.ui.components.LocalNowPlayingParked
import com.shabeki.player.ui.components.LocalScreenParked
import com.shabeki.player.ui.components.ShabekiIcons
import com.shabeki.player.ui.components.ShabekiKey
import com.shabeki.player.ui.components.currentPartColors
import com.shabeki.player.ui.components.drawPilotLamp
import com.shabeki.player.ui.components.rememberDeviceTilt
import com.shabeki.player.ui.components.rememberReduceMotion
import com.shabeki.player.ui.theme.IbmPlexSansFamily
import com.shabeki.player.ui.theme.LocalShabekiColors
import com.shabeki.player.ui.theme.LocalShabekiTypography
import com.shabeki.player.ui.theme.NewsreaderFamily
import com.shabeki.player.ui.theme.ShabekiMotion
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt
import android.graphics.Matrix as NativeMatrix

/*
 * The Reading Desk hero: one hovering 3D hardcover book under a warm reading lamp.
 *
 * The book is drawn as a real 3D object in a canvas (board, page block edges, first page, three
 * loose leaves, hinged hardcover). When multiple books are supplied, horizontal drag/flick (and
 * gentle auto-flow) swaps books straight through the lamp beam: the outgoing book tilts, drifts,
 * and fades out of the spotlight with its shadow while the incoming 3D book glides into the light
 * and the lamp's color pool smoothly lerps to the new cover. Tapping the front book swings its
 * cover and leaves open just as before.
 */

private val BookW = 140.dp
private val BookH = 210.dp
private val BookT = 18.dp
private val StageHeight = 236.dp
private val CameraDistance = 1100.dp

private const val BookAutoFlowMs = 7600L
private const val BookWarmMs = 1500

private val SwingEasing = CubicBezierEasing(0.3f, 0.75f, 0.2f, 1f)
private val LeafEasing = CubicBezierEasing(0.35f, 0.7f, 0.2f, 1f)
private val DropEasing = CubicBezierEasing(0.3f, 1.25f, 0.45f, 1f)

private const val DEG = (PI / 180.0).toFloat()

/** Everything that moves the hovering book and lamp, read at draw time so motion never recomposes. */
private class HeroBookMotion(intro: Boolean) {
    val cover = Animatable(0f)
    val leaf1 = Animatable(0f)
    val leaf2 = Animatable(0f)
    val leaf3 = Animatable(0f)
    val pose = Animatable(0f)
    val lamp = Animatable(if (intro) 0f else 1f)
    val glow = Animatable(if (intro) 0f else 1f)
    val drop = Animatable(if (intro) 0f else 1f)

    /** Opens the cover first and lets the leaves riffle after it; closes in the reverse order. */
    suspend fun swing(open: Boolean) {
        val to = if (open) 1f else 0f
        coroutineScope {
            launch { pose.animateTo(to, tween(900, easing = SwingEasing)) }
            launch { cover.animateTo(to, tween(900, delayMillis = if (open) 0 else 210, easing = SwingEasing)) }
            launch { leaf1.animateTo(to, tween(760, delayMillis = 140, easing = LeafEasing)) }
            launch { leaf2.animateTo(to, tween(760, delayMillis = if (open) 230 else 70, easing = LeafEasing)) }
            launch { leaf3.animateTo(to, tween(760, delayMillis = if (open) 320 else 0, easing = LeafEasing)) }
        }
    }
}

/** A point in book space: x right, y down, z toward the reader. */
private class P3(var x: Float, var y: Float, var z: Float) {
    fun rotateY(deg: Float): P3 {
        val c = cos(deg * DEG)
        val s = sin(deg * DEG)
        val nx = x * c + z * s
        val nz = -x * s + z * c
        x = nx
        z = nz
        return this
    }

    fun rotateX(deg: Float): P3 {
        val c = cos(deg * DEG)
        val s = sin(deg * DEG)
        val ny = y * c - z * s
        val nz = y * s + z * c
        y = ny
        z = nz
        return this
    }
}

/** What the cover face shows. */
private class CoverArt(
    val painter: Painter?,
    val printed: PrintedCoverSpec,
    val title: TextLayoutResult?,
    val author: TextLayoutResult?,
    val chapter: TextLayoutResult?,
    val board: Color
)

private enum class Part { Board, Bottom, Edge, Page, Leaf, Cover }

private class Quad(val part: Part, val corners: Array<P3>, val w: Float, val h: Float, val depth: Float)

@Composable
internal fun DostoyDeskStage(
    book: BookItem?,
    progress: BookProgress?,
    isResume: Boolean,
    timeLeft: String?,
    playIntro: Boolean,
    onPrimaryAction: () -> Unit,
    onOpenDetail: () -> Unit,
    modifier: Modifier = Modifier,
    cards: List<BookCrateCard> = emptyList(),
    crateKey: String = "default",
    bookProgressMap: Map<String, BookProgress> = emptyMap(),
    measuredWpm: Int = 220,
    scrollLean: () -> Float = { 0f },
    onResumeBook: (BookItem) -> Unit = { onPrimaryAction() },
    onOpenBookDetail: (BookItem) -> Unit = { onOpenDetail() }
) {
    val colors = LocalShabekiColors.current
    val parts = currentPartColors()
    val night = colors.isDark
    val density = LocalDensity.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val reduceMotion = rememberReduceMotion()
    val parked = LocalScreenParked.current || LocalNowPlayingParked.current

    val effectiveCards = remember(cards, book) {
        if (cards.isNotEmpty()) cards
        else if (book != null) listOf(BookCrateCard(book.id, book, BookCardKind.CLASSIC, ""))
        else emptyList()
    }
    val n = effectiveCards.size
    val canSwipe = n > 1

    val positionState = remember(crateKey) { mutableFloatStateOf(0f) }
    var position by positionState
    var touching by remember { mutableStateOf(false) }
    var interaction by remember { mutableIntStateOf(0) }
    var dragStartIndex by remember(crateKey) { mutableIntStateOf(0) }
    var settlingTarget by remember(crateKey) { mutableStateOf<Int?>(null) }
    val warm = remember { Animatable(0f) }
    val flight = remember { arrayOfNulls<Job>(1) }
    val swingJob = remember { arrayOfNulls<Job>(1) }
    val frontId = remember(crateKey) { arrayOfNulls<String>(1) }
    val stageWidthPx = remember { floatArrayOf(1f) }

    val cardsNow by rememberUpdatedState(effectiveCards)
    val nNow by rememberUpdatedState(n)
    val leanNow by rememberUpdatedState(scrollLean)
    val front by remember(crateKey, n) {
        derivedStateOf {
            if (nNow <= 0) 0 else Math.floorMod(positionState.floatValue.roundToInt(), nNow)
        }
    }

    val tilt = rememberDeviceTilt(enabled = !reduceMotion && !parked, publishStep = 0.02f)

    // Cache decoded cover tints by URI so the lamp's color pool smoothly lerps with zero cold flashes.
    val coverTints = remember { mutableStateMapOf<String, Color>() }

    // Keep the active book index aligned if the backing list updates in the background.
    LaunchedEffect(effectiveCards.map { it.id }) {
        if (n == 0 || touching) return@LaunchedEffect
        val id = frontId[0] ?: run {
            frontId[0] = effectiveCards.firstOrNull()?.id
            return@LaunchedEffect
        }
        val i = effectiveCards.indexOfFirst { it.id == id }
        if (i < 0) {
            flight[0]?.cancel()
            settlingTarget = null
            position = 0f
            frontId[0] = effectiveCards.firstOrNull()?.id
            return@LaunchedEffect
        }
        if (flight[0]?.isActive == true) return@LaunchedEffect
        if (Math.floorMod(position.roundToInt(), n) != i) {
            position = i.toFloat()
        }
    }

    // The entrance plays when the desk opens, not again when the list scrolls back up or when swiping.
    var entered by rememberSaveable { mutableStateOf(false) }
    val entrance = remember { !entered }
    val intro = playIntro && entrance
    var entranceActive by remember { mutableStateOf(entrance) }
    LaunchedEffect(Unit) {
        entered = true
        if (entrance) {
            delay(if (intro) 1400L else 600L)
            entranceActive = false
        }
    }

    val motion = remember { HeroBookMotion(intro = entrance) }
    var open by remember { mutableStateOf(false) }
    var openBookId by remember { mutableStateOf<String?>(null) }
    val frameNanos = remember { mutableLongStateOf(0L) }
    val startNanos = remember { System.nanoTime() }

    LaunchedEffect(Unit) {
        if (!entrance) return@LaunchedEffect
        if (intro) {
            launch {
                motion.lamp.animateTo(1f, keyframes {
                    durationMillis = 1200
                    delayMillis = 150
                    0f at 0
                    0.75f at 84
                    0.1f at 132
                    0.9f at 228
                    0.3f at 300
                    1f at 456
                })
            }
            launch { motion.glow.animateTo(1f, tween(1500, delayMillis = 500, easing = LinearOutSlowInEasing)) }
            launch { motion.drop.animateTo(1f, tween(1150, delayMillis = 300, easing = DropEasing)) }
        } else {
            launch { motion.lamp.animateTo(1f, tween(260)) }
            launch { motion.glow.animateTo(1f, tween(420)) }
            launch { motion.drop.animateTo(1f, tween(520, easing = DealEasing)) }
        }
    }

    LaunchedEffect(reduceMotion, parked) {
        if (reduceMotion || parked) return@LaunchedEffect
        while (true) withFrameNanos { frameNanos.longValue = it }
    }

    fun seconds(): Float = ((frameNanos.longValue - startNanos).coerceAtLeast(0L) / 1_000_000_000.0).toFloat()
    // The book bobs on a 6.5 s breath; 0 at rest, 1 at the top.
    fun bob(): Float = if (reduceMotion) 0f else (1f - cos(seconds() * 2f * PI.toFloat() / 6.5f)) / 2f

    fun setOpen(target: Boolean, targetBookId: String? = null) {
        if (target && targetBookId != null) {
            openBookId = targetBookId
        }
        open = target
        swingJob[0]?.cancel()
        swingJob[0] = scope.launch {
            motion.swing(target)
            if (!target && !open) {
                openBookId = null
            }
        }
    }

    fun flyTo(target: Float, velocity: Float, soft: Boolean) {
        if (nNow <= 1) return
        flight[0]?.cancel()
        val resolvedTarget = if (nNow == 2) target.roundToInt().coerceIn(0, 1).toFloat() else target
        val targetCardId = cardsNow.getOrNull(Math.floorMod(resolvedTarget.roundToInt(), nNow))?.id
        settlingTarget = resolvedTarget.roundToInt()
        flight[0] = scope.launch {
            try {
                val spec: AnimationSpec<Float> = when {
                    reduceMotion -> tween(140)
                    soft -> spring(dampingRatio = 0.94f, stiffness = 92f, visibilityThreshold = 0.001f)
                    else -> spring(dampingRatio = 0.88f, stiffness = 310f, visibilityThreshold = 0.001f)
                }
                var landed = soft || reduceMotion || abs(position - resolvedTarget) <= 0.25f
                animate(position, resolvedTarget, velocity, spec) { v, _ ->
                    position = v
                    if (!landed && abs(v - resolvedTarget) < 0.04f) {
                        landed = true
                        haptic.performHapticFeedback(
                            if (Build.VERSION.SDK_INT >= 30) HapticFeedbackType.GestureEnd else HapticFeedbackType.TextHandleMove
                        )
                    }
                }
                val liveIdx = if (targetCardId != null) cardsNow.indexOfFirst { it.id == targetCardId } else -1
                val normalized = if (liveIdx >= 0) liveIdx else Math.floorMod(resolvedTarget.roundToInt(), nNow)
                position = normalized.toFloat()
                frontId[0] = cardsNow.getOrNull(normalized)?.id
            } finally {
                settlingTarget = null
            }
        }
    }

    // Close an open cover cleanly if the user switches to a different book.
    LaunchedEffect(front, n) {
        val currentId = effectiveCards.getOrNull(front)?.id
        if (open && openBookId != null && openBookId != currentId) {
            setOpen(false)
        }
    }

    // Gentle auto-advance under the lamp when idle, closed, visible, and motion is allowed.
    val canAuto = canSwipe && !reduceMotion && !parked
    LaunchedEffect(crateKey, n, canAuto, interaction) {
        warm.snapTo(0f)
        if (!canAuto) return@LaunchedEffect
        fun blocked(): Boolean =
            touching || open || leanNow() > 0.85f || flight[0]?.isActive == true
        while (true) {
            delay(BookAutoFlowMs - BookWarmMs)
            if (blocked()) {
                delay(BookWarmMs.toLong())
                continue
            }
            warm.animateTo(0.65f, tween(BookWarmMs, easing = LinearEasing))
            if (blocked()) {
                warm.snapTo(0f)
                continue
            }
            val nextTarget = if (nNow == 2) {
                if (position.roundToInt() >= 1) 0f else 1f
            } else {
                position.roundToInt() + 1f
            }
            flyTo(nextTarget, 0f, soft = true)
            warm.animateTo(0f, tween(450, easing = ShabekiMotion.Standard))
        }
    }

    val activeCard = effectiveCards.getOrNull(front)
    val activeBook = activeCard?.book ?: book

    val visibleIndices = remember(front, n) {
        when {
            n <= 0 -> emptyList()
            n == 1 -> listOf(0)
            n == 2 -> listOf(0, 1)
            else -> listOf(
                Math.floorMod(front - 1, n),
                front,
                Math.floorMod(front + 1, n)
            ).distinct().sorted()
        }
    }

    val dragState = rememberDraggableState { deltaPx ->
        if (nNow <= 1) return@rememberDraggableState
        val unit = (stageWidthPx[0] * 0.72f).coerceAtLeast(1f)
        val before = position.roundToInt()
        val step = -deltaPx / unit
        val next = position + step
        position = if (nNow == 2) {
            when {
                next < 0f -> position + step * 0.25f
                next > 1f -> position + step * 0.25f
                else -> next
            }.coerceIn(-0.28f, 1.28f)
        } else {
            next
        }
        if (position.roundToInt() != before) {
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        }
    }

    fun tintFor(b: BookItem): Color {
        val uri = b.coverUri?.takeIf { it.isNotBlank() }
        if (uri != null) coverTints[uri]?.let { return it }
        return printedCoverFor(b.title).board
    }

    fun interpolatedTint(): Color {
        if (n <= 0) return printedCoverFor("Open a book").board
        if (n == 1) return tintFor(effectiveCards[0].book)
        val p = if (n == 2) position.coerceIn(0f, 1f) else position
        val whole = floor(p)
        val a = Math.floorMod(whole.toInt(), n)
        val b = (a + 1) % n
        val frac = (p - whole).coerceIn(0f, 1f)
        return colorLerp(tintFor(effectiveCards[a].book), tintFor(effectiveCards[b].book), frac)
    }

    fun stepBy(delta: Int) {
        if (nNow <= 1) return
        interaction++
        if (open) setOpen(false)
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        val baseTarget = settlingTarget ?: position.roundToInt()
        val target = if (nNow == 2) (baseTarget + delta).coerceIn(0, 1) else baseTarget + delta
        flyTo(target.toFloat(), 0f, soft = false)
    }

    val title = activeBook?.title ?: "Open a book"
    val author = activeBook?.author.orEmpty()

    Column(modifier = modifier.fillMaxWidth().padding(horizontal = 20.dp)) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(StageHeight)
                .semantics {
                    contentDescription = if (canSwipe) {
                        if (author.isBlank()) "$title, ${front + 1} of $n" else "$title by $author, ${front + 1} of $n"
                    } else {
                        if (author.isBlank()) title else "$title by $author"
                    }
                    if (canSwipe) {
                        customActions = listOf(
                            CustomAccessibilityAction("Next book") { stepBy(1); true },
                            CustomAccessibilityAction("Previous book") { stepBy(-1); true }
                        )
                    }
                }
                .draggable(
                    state = dragState,
                    orientation = Orientation.Horizontal,
                    enabled = canSwipe,
                    onDragStarted = {
                        flight[0]?.cancel()
                        settlingTarget = null
                        dragStartIndex = position.roundToInt()
                        touching = true
                        interaction++
                        if (open) setOpen(false)
                    },
                    onDragStopped = { velocityPx ->
                        touching = false
                        interaction++
                        val unit = (stageWidthPx[0] * 0.72f).coerceAtLeast(1f)
                        val unitsPerSecond = -velocityPx / unit
                        val target = if (nNow == 2) {
                            when {
                                unitsPerSecond >= 1.25f -> 1
                                unitsPerSecond <= -1.25f -> 0
                                else -> (position + unitsPerSecond * 0.16f).roundToInt().coerceIn(0, 1)
                            }
                        } else {
                            val anchor = if (abs(position - dragStartIndex) > 1.0f) {
                                position.roundToInt()
                            } else {
                                dragStartIndex
                            }
                            if (abs(unitsPerSecond) >= 1.25f && abs(position - anchor) < 0.5f) {
                                anchor + if (unitsPerSecond > 0f) 1 else -1
                            } else {
                                (position + unitsPerSecond * 0.16f).roundToInt().coerceIn(anchor - 1, anchor + 1)
                            }
                        }
                        flyTo(target.toFloat(), unitsPerSecond, soft = false)
                    }
                )
                .clickable(
                    interactionSource = rememberQuietInteraction(),
                    indication = null,
                    role = Role.Button,
                    onClickLabel = if (open) "Close the book" else "Open the book"
                ) {
                    if (activeBook == null) {
                        onPrimaryAction()
                    } else {
                        interaction++
                        setOpen(!open, activeBook.id)
                    }
                }
        ) {
            // Lamp light, its beam, drifting dust motes, and cover-tinted glow pool that lerps as you swipe.
            Spacer(
                modifier = Modifier
                    .matchParentSize()
                    .drawBehind {
                        stageWidthPx[0] = size.width.coerceAtLeast(1f)
                        drawDeskLight(
                            night = night,
                            tint = interpolatedTint(),
                            lamp = motion.lamp.value,
                            glow = motion.glow.value,
                            hot = motion.pose.value,
                            seconds = seconds()
                        )
                    }
            )

            if (effectiveCards.isEmpty()) {
                val emptyArt = rememberHeroCoverArt(
                    book = null,
                    chapterNumber = 1,
                    onTintResolved = { _, _ -> }
                )
                HoveringBookSlot(
                    art = emptyArt,
                    motion = motion,
                    isOpenHost = true,
                    night = night,
                    bob = ::bob,
                    rel = { 0f },
                    tilt = { tilt.value },
                    modifier = Modifier.matchParentSize()
                )
            } else {
                visibleIndices.forEach { idx ->
                    val card = effectiveCards[idx]
                    val cardProgress = bookProgressMap[card.book.id]
                        ?: if (card.book.id == book?.id) progress else null
                    val cardIsResume = (cardProgress != null && !cardProgress.isFinished && cardProgress.progressFraction > 0.001f) ||
                        (card.book.id == book?.id && isResume)
                    val chapterNo = if (cardIsResume) (cardProgress?.chapterIndex ?: 0) + 1 else 1
                    key(card.id) {
                        val art = rememberHeroCoverArt(
                            book = card.book,
                            chapterNumber = chapterNo,
                            cachedTint = card.book.coverUri?.let { coverTints[it] },
                            onTintResolved = { uri, color -> coverTints[uri] = color }
                        )
                        HoveringBookSlot(
                            art = art,
                            motion = motion,
                            isOpenHost = card.id == openBookId || (openBookId == null && idx == front),
                            night = night,
                            bob = ::bob,
                            rel = { signedBookRel(idx, positionState.floatValue, nNow) },
                            tilt = { if (idx == front) tilt.value else Offset.Zero },
                            modifier = Modifier
                                .matchParentSize()
                                .zIndex(if (idx == front) 2f else 1f)
                        )
                    }
                }
            }
        }

        // Pilot lamps + rolling shop counter right beneath the lamp stage when multiple books can swap.
        if (canSwipe) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp)
                    .padding(top = 6.dp)
                    .dostoyRise(delayMs = if (intro) 560 else 100, enabled = entrance),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                DeskStageLamps(
                    count = n,
                    position = { positionState.floatValue },
                    warm = { warm.value },
                    onTapIndex = { tapped ->
                        if (tapped != front) stepBy(tapped - front)
                    }
                )
                DeskStageCounter(front = front, count = n, reduceMotion = reduceMotion)
            }
        }

        // Title, author, live progress ribbon, and ivory key roll smoothly in the swipe direction.
        AnimatedContent(
            targetState = activeBook?.id ?: "empty",
            modifier = Modifier
                .fillMaxWidth()
                .dostoyRise(delayMs = if (intro) 650 else 120, enabled = entrance),
            transitionSpec = {
                val fromIdx = effectiveCards.indexOfFirst { it.id == initialState }.coerceAtLeast(0)
                val toIdx = effectiveCards.indexOfFirst { it.id == targetState }.coerceAtLeast(0)
                val forward = n <= 2 || Math.floorMod(toIdx - fromIdx, n) <= n / 2
                if (reduceMotion) {
                    fadeIn(tween(150)) togetherWith fadeOut(tween(120))
                } else {
                    (slideInHorizontally(tween(260, easing = ShabekiMotion.Emphasized)) { if (forward) it / 8 else -it / 8 } +
                        fadeIn(tween(220))) togetherWith
                        (slideOutHorizontally(tween(180)) { if (forward) -it / 8 else it / 8 } +
                            fadeOut(tween(140)))
                }
            },
            label = "dostoyDeskMeta"
        ) { targetId ->
            val metaBook = effectiveCards.firstOrNull { it.id == targetId }?.book ?: activeBook
            val metaTitle = metaBook?.title ?: "Open a book"
            val metaAuthor = metaBook?.author.orEmpty()
            val metaProgress = metaBook?.let {
                bookProgressMap[it.id] ?: if (it.id == book?.id) progress else null
            }
            val metaIsResume = metaBook != null && (
                (metaProgress != null && !metaProgress.isFinished && metaProgress.progressFraction > 0.001f) ||
                    (metaBook.id == book?.id && isResume)
                )
            val metaTimeLeft = metaBook?.let {
                if (it.id == book?.id && timeLeft != null) timeLeft
                else estimateBookTimeLeftLabel(it, metaProgress, measuredWpm)
            }
            val metaKeyLabel = when {
                metaBook == null -> "Browse books"
                metaIsResume && metaBook.mediaType == BookMediaType.AUDIOBOOK -> "Resume audio"
                metaIsResume -> "Resume"
                else -> "Open book"
            }

            Column(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = if (canSwipe) 10.dp else 16.dp)
                        .clickable(
                            interactionSource = rememberQuietInteraction(),
                            indication = null,
                            role = Role.Button,
                            onClickLabel = "Book details"
                        ) {
                            if (metaBook == null) onPrimaryAction()
                            else {
                                interaction++
                                onOpenBookDetail(metaBook)
                            }
                        },
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = metaTitle,
                        style = TextStyle(
                            fontFamily = NewsreaderFamily,
                            fontWeight = FontWeight.Medium,
                            fontSize = 26.sp,
                            lineHeight = 30.sp,
                            letterSpacing = (-0.2).sp,
                            textAlign = TextAlign.Center
                        ),
                        color = colors.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = if (metaBook == null) "Free e-books, poetry and audiobooks" else metaAuthor,
                        style = TextStyle(fontFamily = IbmPlexSansFamily, fontSize = 13.5.sp, lineHeight = 18.sp, textAlign = TextAlign.Center),
                        color = colors.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(top = 4.dp)
                    )
                }

                if (metaBook != null && metaIsResume && metaProgress != null) {
                    val fraction = if (metaProgress.isFinished) 1f else metaProgress.progressFraction.coerceIn(0f, 1f)
                    val pct = (fraction * 100f).roundToInt()
                    val chapters = metaBook.chapterCount
                    val place = when {
                        metaProgress.isFinished -> "Finished"
                        chapters > 0 -> "Chapter ${(metaProgress.chapterIndex + 1).coerceAtMost(chapters)} of $chapters"
                        else -> "$pct% read"
                    }
                    val riffle = remember(metaBook.id) { Animatable(if (entranceActive) 0f else 1f) }
                    LaunchedEffect(metaBook.id) {
                        if (riffle.value < 1f) {
                            riffle.animateTo(
                                1f,
                                tween(
                                    durationMillis = if (intro && entranceActive) 1000 else 520,
                                    delayMillis = if (intro && entranceActive) 1050 else 80,
                                    easing = CubicBezierEasing(0.2f, 0f, 0f, 1f)
                                )
                            )
                        }
                    }
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 16.dp)
                    ) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(
                                text = place,
                                style = TextStyle(fontFamily = IbmPlexSansFamily, fontSize = 12.5.sp, lineHeight = 16.sp),
                                color = colors.onSurfaceVariant
                            )
                            Text(
                                text = "$pct%",
                                style = TextStyle(fontFamily = IbmPlexSansFamily, fontWeight = FontWeight.SemiBold, fontSize = 12.5.sp, lineHeight = 16.sp),
                                color = colors.onSurface
                            )
                        }
                        PageEdgeProgress(
                            fraction = fraction,
                            modifier = Modifier
                                .padding(top = 8.dp)
                                .semantics { contentDescription = "$pct% read" },
                            reveal = { riffle.value }
                        )
                    }
                }

                ShabekiKey(
                    onClick = {
                        interaction++
                        if (metaBook == null) {
                            onPrimaryAction()
                        } else {
                            val wasOpen = open && openBookId == metaBook.id
                            if (!wasOpen) setOpen(true, metaBook.id)
                            scope.launch {
                                // Let the cover swing most of the way before the reader takes over.
                                delay(if (wasOpen) 60L else 420L)
                                if (metaIsResume) onResumeBook(metaBook) else onOpenBookDetail(metaBook)
                                delay(900L)
                                setOpen(false)
                            }
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = if (metaBook != null && metaIsResume && metaProgress != null) 22.dp else 18.dp),
                    finish = KeyFinish.Ivory,
                    minFaceHeight = 48.dp,
                    contentPadding = PaddingValues(start = 16.dp, end = 18.dp),
                    onClickLabel = metaKeyLabel
                ) {
                    Icon(
                        imageVector = if (metaBook?.mediaType == BookMediaType.AUDIOBOOK) ShabekiIcons.Headphones else ShabekiIcons.MenuBook,
                        contentDescription = null,
                        tint = parts.keyInk,
                        modifier = Modifier.size(19.dp)
                    )
                    Spacer(Modifier.width(10.dp))
                    Text(
                        text = metaKeyLabel,
                        style = TextStyle(fontFamily = IbmPlexSansFamily, fontWeight = FontWeight.SemiBold, fontSize = 15.sp),
                        color = parts.keyInk,
                        modifier = Modifier.weight(1f)
                    )
                    if (metaTimeLeft != null) {
                        Text(
                            text = metaTimeLeft,
                            style = TextStyle(fontFamily = IbmPlexSansFamily, fontSize = 13.sp),
                            color = parts.keyInk.copy(alpha = 0.72f),
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun rememberHeroCoverArt(
    book: BookItem?,
    chapterNumber: Int,
    cachedTint: Color? = null,
    onTintResolved: (String, Color) -> Unit
): CoverArt {
    val context = LocalContext.current
    val density = LocalDensity.current
    val measurer = rememberTextMeasurer()
    val title = book?.title ?: "Open a book"
    val author = book?.author.orEmpty()
    val printed = remember(title) { printedCoverFor(title) }

    // Decoded in software so it can be drawn through a perspective matrix and sampled for lamp light.
    val coverUri = book?.coverUri?.takeIf { it.isNotBlank() }
    val painter = rememberAsyncImagePainter(
        model = remember(coverUri) {
            coverUri?.let { ImageRequest.Builder(context).data(it).size(560).allowHardware(false).build() }
        }
    )
    val painterState = painter.state
    val loadedPainter = if (painterState is AsyncImagePainter.State.Success) painter else null
    var localTint by remember(coverUri) { mutableStateOf(cachedTint) }
    LaunchedEffect(painterState, coverUri) {
        if (coverUri == null) return@LaunchedEffect
        val bitmap = ((painterState as? AsyncImagePainter.State.Success)?.result?.drawable as? BitmapDrawable)?.bitmap
            ?: return@LaunchedEffect
        val resolved = withContext(Dispatchers.Default) {
            runCatching {
                val palette = Palette.from(bitmap).maximumColorCount(12).generate()
                val rgb = palette.getVibrantColor(palette.getDominantColor(0))
                if (rgb == 0) null else Color(rgb)
            }.getOrNull()
        }
        if (resolved != null) {
            localTint = resolved
            onTintResolved(coverUri, resolved)
        }
    }
    val tint = localTint ?: cachedTint ?: printed.board

    return remember(title, author, loadedPainter, chapterNumber, density, tint) {
        with(density) {
            val titleSize = 19.dp.toSp()
            CoverArt(
                painter = loadedPainter,
                printed = printed,
                title = if (loadedPainter == null) measurer.measure(
                    AnnotatedString(title),
                    style = TextStyle(fontFamily = NewsreaderFamily, fontWeight = FontWeight.Medium, fontSize = titleSize, lineHeight = 21.dp.toSp(), color = printed.ink),
                    overflow = TextOverflow.Ellipsis,
                    maxLines = 5,
                    constraints = Constraints(maxWidth = (BookW - 27.dp).roundToPx())
                ) else null,
                author = if (loadedPainter == null && author.isNotBlank()) measurer.measure(
                    AnnotatedString(author),
                    style = TextStyle(fontFamily = IbmPlexSansFamily, fontSize = 10.dp.toSp(), lineHeight = 13.dp.toSp(), color = printed.subInk),
                    overflow = TextOverflow.Ellipsis,
                    maxLines = 2,
                    constraints = Constraints(maxWidth = (BookW - 27.dp).roundToPx())
                ) else null,
                chapter = measurer.measure(
                    AnnotatedString("Chapter $chapterNumber"),
                    style = TextStyle(fontFamily = NewsreaderFamily, fontSize = 11.dp.toSp(), color = Color(0xFF3A332A), textAlign = TextAlign.Center),
                    constraints = Constraints.fixedWidth((BookW - 4.dp).roundToPx())
                ),
                board = darkenBoard(tint)
            )
        }
    }
}

@Composable
private fun HoveringBookSlot(
    art: CoverArt,
    motion: HeroBookMotion,
    isOpenHost: Boolean,
    night: Boolean,
    bob: () -> Float,
    rel: () -> Float,
    tilt: () -> Offset,
    modifier: Modifier = Modifier
) {
    Box(modifier = modifier) {
        // The book's shadow on the desk breathes with the float, widens as it opens, and tracks the book sideways.
        Spacer(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 196.dp)
                .size(width = 220.dp, height = 32.dp)
                .graphicsLayer {
                    val r = rel()
                    val dist = abs(r).coerceIn(0f, 1.3f)
                    val fade = 1f - deskSmoothStep((dist - 0.16f) / 0.78f)
                    val b = bob()
                    val drop = motion.drop.value.coerceIn(0f, 1f)
                    val poseVal = if (isOpenHost) motion.pose.value else 0f
                    translationX = r * (size.width * 1.15f)
                    val s = lerp(1f, 0.74f, deskSmoothStep(dist))
                    scaleX = lerp(0.35f, 1f, drop) * lerp(1f, 1.6f, poseVal) * (1f - 0.12f * b) * s
                    scaleY = s
                    alpha = drop * (1f - 0.3f * b) * fade
                }
                .drawBehind {
                    scale(scaleX = size.width / size.height, scaleY = 1f) {
                        drawCircle(
                            Brush.radialGradient(
                                listOf(Color.Black.copy(alpha = if (night) 0.8f else 0.4f), Color.Transparent),
                                center = center,
                                radius = size.height / 2f
                            ),
                            radius = size.height / 2f
                        )
                    }
                }
        )

        // The 3D hovering book itself: sweeps, rotates gently in yaw, and fades as it enters/leaves the beam.
        Spacer(
            modifier = Modifier
                .matchParentSize()
                .graphicsLayer {
                    val r = rel()
                    val dist = abs(r).coerceIn(0f, 1.3f)
                    val d = motion.drop.value
                    val fade = 1f - deskSmoothStep((dist - 0.18f) / 0.76f)
                    val s = lerp(0.94f, 1f, d) * lerp(1f, 0.78f, deskSmoothStep(dist))
                    translationX = r * (size.width * 0.72f)
                    translationY = -46.dp.toPx() * (1f - d) - 6.dp.toPx() * bob() + dist * 14.dp.toPx()
                    scaleX = s
                    scaleY = s
                    alpha = d.coerceIn(0f, 1f) * fade
                }
                .drawBehind {
                    val r = rel()
                    if (abs(r) > 1.15f) return@drawBehind
                    val k = tilt()
                    drawHeroBook(
                        m = motion,
                        art = art,
                        isOpenHost = isOpenHost,
                        extraRy = r * 24f + k.x * 3.5f,
                        extraRx = -k.y * 2.5f
                    )
                }
        )
    }
}

@Composable
private fun DeskStageCounter(front: Int, count: Int, reduceMotion: Boolean) {
    val typo = LocalShabekiTypography.current
    val colors = LocalShabekiColors.current
    val style = typo.monoMicro.copy(fontSize = 11.sp, letterSpacing = 1.sp)
    var shown by remember { mutableIntStateOf(front) }
    var from by remember { mutableIntStateOf(front) }
    var forward by remember { mutableStateOf(true) }
    val roll = remember { Animatable(1f) }
    LaunchedEffect(front, count) {
        if (front == shown) return@LaunchedEffect
        if (reduceMotion || count < 2) {
            shown = front
            from = front
            return@LaunchedEffect
        }
        forward = Math.floorMod(front - shown, count) <= count / 2
        from = shown
        shown = front
        roll.snapTo(0f)
        roll.animateTo(1f, tween(300, easing = ShabekiMotion.Emphasized))
    }
    fun two(i: Int) = (i + 1).toString().padStart(2, '0')
    Row(modifier = Modifier.clearAndSetSemantics { }, verticalAlignment = Alignment.CenterVertically) {
        Box(modifier = Modifier.clipToBounds()) {
            Text(
                text = two(from),
                style = style,
                color = colors.onSurfaceVariant,
                modifier = Modifier.graphicsLayer {
                    val p = roll.value
                    translationY = (if (forward) -size.height else size.height) * p
                    alpha = 1f - deskSmoothStep(p * 1.5f)
                }
            )
            Text(
                text = two(shown),
                style = style,
                color = colors.onSurfaceVariant,
                modifier = Modifier.graphicsLayer {
                    val p = roll.value
                    translationY = (if (forward) size.height else -size.height) * (1f - p)
                    alpha = deskSmoothStep(p * 1.5f)
                }
            )
        }
        Text(text = " / ${count.toString().padStart(2, '0')}", style = style, color = colors.onSurfaceVariant)
    }
}

@Composable
private fun DeskStageLamps(
    count: Int,
    position: () -> Float,
    warm: () -> Float,
    onTapIndex: (Int) -> Unit
) {
    val colors = LocalShabekiColors.current
    val parts = currentPartColors()
    val pitch = 15.dp
    val latestOnTap by rememberUpdatedState(onTapIndex)
    Canvas(
        modifier = Modifier
            .size(width = pitch * count, height = 20.dp)
            .graphicsLayer()
            .pointerInput(count) {
                detectTapGestures { offset ->
                    val idx = (offset.x / pitch.toPx()).toInt().coerceIn(0, count - 1)
                    latestOnTap(idx)
                }
            }
    ) {
        val p = position()
        val pitchPx = pitch.toPx()
        val nearest = Math.floorMod(p.roundToInt(), count)
        for (i in 0 until count) {
            val raw = abs(i - p) % count
            val distance = min(raw, count - raw)
            var level = (1f - distance).coerceIn(0f, 1f)
            if (i == (nearest + 1) % count) level = max(level, warm())
            drawPilotLamp(
                center = Offset(pitchPx * i + pitchPx / 2f, size.height / 2f),
                lampRadius = 2.6.dp.toPx(),
                level = level,
                lampOn = colors.lamp,
                lampOff = colors.lampOff,
                bezel = parts.bezel,
                bezelRadius = 4.6.dp.toPx()
            )
        }
    }
}

private fun signedBookRel(i: Int, position: Float, n: Int): Float {
    if (n <= 1) return 0f
    if (n == 2) return i - position
    val raw = ((i - position) % n + n) % n
    return if (raw > n / 2f) raw - n else raw
}

private fun deskSmoothStep(t: Float): Float {
    val x = t.coerceIn(0f, 1f)
    return x * x * (3f - 2f * x)
}

/** The board is the cover colour taken down, so the inside of the cover reads as cloth. */
private fun darkenBoard(c: Color): Color = Color(
    red = c.red * 0.62f,
    green = c.green * 0.62f,
    blue = c.blue * 0.62f,
    alpha = 1f
)

// ---------------------------------------------------------------------------------------------
// Light
// ---------------------------------------------------------------------------------------------

private class Mote(val x: Float, val y: Float, val d: Float, val dx: Float, val dur: Float, val delay: Float)

private val Motes = listOf(
    Mote(62f, 262f, 3f, 20f, 12f, -2f),
    Mote(112f, 284f, 2f, -16f, 9f, -6f),
    Mote(150f, 246f, 2.5f, 12f, 14f, -9f),
    Mote(186f, 272f, 2f, -22f, 10f, -3f),
    Mote(96f, 214f, 1.5f, 14f, 13f, -11f),
    Mote(132f, 296f, 3f, -10f, 15f, -4f),
    Mote(170f, 224f, 1.5f, 18f, 11f, -7f),
    Mote(44f, 292f, 2f, 10f, 16f, -13f)
)

private fun DrawScope.drawDeskLight(night: Boolean, tint: Color, lamp: Float, glow: Float, hot: Float, seconds: Float) {
    val cx = size.width / 2f
    val dp = density

    // The cover's colour, lit by the lamp, pooled around the book; brighter while it is open.
    if (glow > 0.01f) {
        val coverLight = tint.copy(alpha = (if (night) 0.34f else 0.12f) * glow)
        ellipseGlow(Offset(cx, 99f * dp), 172f * dp, 144f * dp, coverLight)
        if (night) ellipseGlow(Offset(cx, 128f * dp), 273f * dp, 221f * dp, Color(0xFFFFCD8C).copy(alpha = 0.08f * glow))
        if (hot > 0.01f) {
            val hotLight = if (night) Color(0xFFFFD296).copy(alpha = 0.2f * hot * glow) else Color(0xFFFFFCF0).copy(alpha = 0.9f * hot * glow)
            ellipseGlow(Offset(cx, 108f * dp), 187f * dp, 144f * dp, hotLight)
        }
    }

    // The beam: a soft-edged cone from the lamp down over the book.
    if (lamp > 0.01f) {
        val top = -14f * dp
        val height = 290f * dp
        val beamTop = if (night) Color(0xFFFFD696) else Color.White
        val strength = (if (night) 0.16f else 0.55f) * lamp * (1f + 0.6f * hot)
        val layers = floatArrayOf(1f, 1.14f, 1.3f)
        val weights = floatArrayOf(0.5f, 0.3f, 0.2f)
        for (i in layers.indices) {
            val half = 120f * dp * layers[i]
            val neck = 19f * dp * layers[i]
            val cone = Path().apply {
                moveTo(cx - neck, top)
                lineTo(cx + neck, top)
                lineTo(cx + half, top + height)
                lineTo(cx - half, top + height)
                close()
            }
            drawPath(
                cone,
                Brush.verticalGradient(
                    0f to beamTop.copy(alpha = strength * weights[i] * 2f),
                    0.7f to beamTop.copy(alpha = strength * weights[i] * 0.5f),
                    1f to Color.Transparent,
                    startY = top,
                    endY = top + height
                )
            )
        }

        // Dust drifting up through the light.
        val moteColor = if (night) Color(0xFFFFE2B4).copy(alpha = 0.85f) else Color(0xFF967640).copy(alpha = 0.45f)
        val left = cx - 120f * dp
        for (m in Motes) {
            val phase = (((seconds - m.delay) / m.dur) % 1f + 1f) % 1f
            val a = when {
                phase < 0.12f -> phase / 0.12f
                phase < 0.8f -> 1f - 0.4f * (phase - 0.12f) / 0.68f
                else -> 0.6f * (1f - (phase - 0.8f) / 0.2f)
            } * lamp
            if (a <= 0.01f) continue
            val p = Offset(left + (m.x + m.dx * phase) * dp, -14f * dp + (m.y - 170f * phase) * dp)
            val r = m.d / 2f * dp
            drawCircle(moteColor.copy(alpha = moteColor.alpha * a * 0.35f), radius = r + 2f * dp, center = p)
            drawCircle(moteColor.copy(alpha = moteColor.alpha * a), radius = r, center = p)
        }
    }
}

private fun DrawScope.ellipseGlow(center: Offset, rx: Float, ry: Float, color: Color) {
    if (color.alpha <= 0.004f) return
    scale(scaleX = rx / ry, scaleY = 1f, pivot = center) {
        drawCircle(
            Brush.radialGradient(0f to color, 0.72f to color.copy(alpha = 0f), center = center, radius = ry),
            radius = ry,
            center = center
        )
    }
}

// ---------------------------------------------------------------------------------------------
// The book
// ---------------------------------------------------------------------------------------------

private val faceMatrix = NativeMatrix()
private val faceSrc = FloatArray(8)
private val faceDst = FloatArray(8)

private fun DrawScope.drawHeroBook(
    m: HeroBookMotion,
    art: CoverArt,
    isOpenHost: Boolean,
    extraRy: Float = 0f,
    extraRx: Float = 0f
) {
    val w = BookW.toPx()
    val h = BookH.toPx()
    val t = BookT.toPx()
    val dp = density
    val pose = if (isOpenHost) m.pose.value else 0f
    val coverVal = if (isOpenHost) m.cover.value else 0f
    val leaf1Val = if (isOpenHost) m.leaf1.value else 0f
    val leaf2Val = if (isOpenHost) m.leaf2.value else 0f
    val leaf3Val = if (isOpenHost) m.leaf3.value else 0f
    val ry = lerp(-26f, -4f, pose) + extraRy
    val rx = lerp(5f, 8f, pose) + extraRx
    val shift = lerp(0f, 66f * dp, pose)
    val left = (size.width - w) / 2f
    val cy = h / 2f
    val camera = CameraDistance.toPx()

    fun place(p: P3): P3 {
        p.x -= w / 2f
        p.rotateX(rx)
        p.rotateY(ry)
        p.x += w / 2f + shift
        return p
    }

    fun flat(x: Float, y: Float, z: Float) = place(P3(x, y, z))
    fun hinged(u: Float, v: Float, angle: Float, z0: Float): P3 {
        val p = P3(u, v, 0f).rotateY(angle)
        p.z += z0
        return place(p)
    }

    val top = -h / 2f
    val bottom = h / 2f
    val pageTop = top + 3f * dp
    val pageBottom = bottom - 3f * dp
    val pageW = w - 4f * dp
    val front = t / 2f - 1f * dp
    val back = -t / 2f + 1f * dp

    val statics = listOf(
        Quad(Part.Board, arrayOf(flat(0f, top, -t / 2f), flat(w, top, -t / 2f), flat(w, bottom, -t / 2f), flat(0f, bottom, -t / 2f)), w, h, 0f),
        Quad(Part.Bottom, arrayOf(flat(0f, pageBottom, front), flat(pageW, pageBottom, front), flat(pageW, pageBottom, back), flat(0f, pageBottom, back)), pageW, t - 2f * dp, 0f),
        Quad(Part.Edge, arrayOf(flat(pageW, pageTop, front), flat(pageW, pageTop, back), flat(pageW, pageBottom, back), flat(pageW, pageBottom, front)), t - 2f * dp, pageBottom - pageTop, 0f),
        Quad(Part.Page, arrayOf(flat(0f, pageTop, t / 2f - 1.2f * dp), flat(pageW, pageTop, t / 2f - 1.2f * dp), flat(pageW, pageBottom, t / 2f - 1.2f * dp), flat(0f, pageBottom, t / 2f - 1.2f * dp)), pageW, pageBottom - pageTop, 0f)
    )

    fun hingedQuad(part: Part, width: Float, y0: Float, y1: Float, angle: Float, z0: Float): Quad {
        // Depth before the book's own pose decides which hinged piece lies on top.
        val depth = -width / 2f * sin(angle * DEG) + z0
        return Quad(
            part,
            arrayOf(hinged(0f, y0, angle, z0), hinged(width, y0, angle, z0), hinged(width, y1, angle, z0), hinged(0f, y1, angle, z0)),
            width,
            y1 - y0,
            depth
        )
    }

    val hingedPieces = listOf(
        hingedQuad(Part.Leaf, pageW, pageTop, pageBottom, -157f * leaf3Val, t / 2f - 0.9f * dp),
        hingedQuad(Part.Leaf, pageW, pageTop, pageBottom, -159.5f * leaf2Val, t / 2f - 0.6f * dp),
        hingedQuad(Part.Leaf, pageW, pageTop, pageBottom, -162f * leaf1Val, t / 2f - 0.3f * dp),
        hingedQuad(Part.Cover, w, top, bottom, -165f * coverVal, t / 2f)
    ).sortedBy { it.depth }

    for (q in statics) drawFace(q, art, left, cy, w, camera)
    for (q in hingedPieces) drawFace(q, art, left, cy, w, camera)
}

private fun DrawScope.drawFace(q: Quad, art: CoverArt, left: Float, cy: Float, bookW: Float, camera: Float) {
    for (i in 0 until 4) {
        val p = q.corners[i]
        val s = camera / (camera - p.z)
        faceDst[i * 2] = left + bookW / 2f + (p.x - bookW / 2f) * s
        faceDst[i * 2 + 1] = cy + p.y * s
    }
    var area = 0f
    for (i in 0 until 4) {
        val j = (i + 1) % 4
        area += faceDst[i * 2] * faceDst[j * 2 + 1] - faceDst[j * 2] * faceDst[i * 2 + 1]
    }
    if (abs(area) < 2f) return
    val facing = area > 0f
    if (!facing && (q.part == Part.Edge || q.part == Part.Bottom || q.part == Part.Page)) return

    // Light from the lamp, above and in front.
    val a = q.corners[0]
    val b = q.corners[1]
    val d = q.corners[3]
    var nx = (b.y - a.y) * (d.z - a.z) - (b.z - a.z) * (d.y - a.y)
    var ny = (b.z - a.z) * (d.x - a.x) - (b.x - a.x) * (d.z - a.z)
    var nz = (b.x - a.x) * (d.y - a.y) - (b.y - a.y) * (d.x - a.x)
    val len = sqrt(nx * nx + ny * ny + nz * nz).coerceAtLeast(0.0001f)
    nx /= len; ny /= len; nz /= len
    if (!facing) { nx = -nx; ny = -ny; nz = -nz }
    val lit = (nx * 0.15f + ny * -0.65f + nz * 0.745f).coerceIn(0f, 1f)
    val shade = (1f - (0.7f + 0.3f * lit)).coerceIn(0f, 0.5f)

    faceSrc[0] = 0f; faceSrc[1] = 0f
    faceSrc[2] = q.w; faceSrc[3] = 0f
    faceSrc[4] = q.w; faceSrc[5] = q.h
    faceSrc[6] = 0f; faceSrc[7] = q.h
    if (!faceMatrix.setPolyToPoly(faceSrc, 0, faceDst, 0, 4)) return

    drawIntoCanvas { canvas ->
        val native = canvas.nativeCanvas
        val saved = native.save()
        native.concat(faceMatrix)
        when (q.part) {
            Part.Board -> drawRect(art.board, size = Size(q.w, q.h))
            Part.Edge -> drawPageEdge(q.w, q.h, alongX = true)
            Part.Bottom -> drawPageEdge(q.w, q.h, alongX = false)
            Part.Page -> drawPaper(q.w, q.h, art.chapter)
            Part.Leaf -> drawPaper(q.w, q.h, null)
            Part.Cover -> if (facing) drawCoverFront(q.w, q.h, art) else drawCoverInside(q.w, q.h, art)
        }
        if (shade > 0.01f) drawRect(Color.Black.copy(alpha = shade), size = Size(q.w, q.h))
        native.restoreToCount(saved)
    }
}

private fun DrawScope.drawPageEdge(w: Float, h: Float, alongX: Boolean) {
    val base = if (alongX) {
        Brush.horizontalGradient(listOf(Color(0xFFE6DCC6), Color(0xFFF3ECDC), Color(0xFFDCD1B8)), startX = 0f, endX = w)
    } else {
        Brush.verticalGradient(listOf(Color(0xFFE6DCC6), Color(0xFFF3ECDC), Color(0xFFDCD1B8)), startY = 0f, endY = h)
    }
    drawRect(base, size = Size(w, h))
    val line = Color(0x52786446)
    val step = 1.6f * density
    val stroke = 0.6f * density
    if (alongX) {
        var x = step
        while (x < w) { drawRect(line, topLeft = Offset(x, 0f), size = Size(stroke, h)); x += step }
    } else {
        var y = step
        while (y < h) { drawRect(line, topLeft = Offset(0f, y), size = Size(w, stroke)); y += step }
    }
}

private fun DrawScope.drawPaper(w: Float, h: Float, chapter: TextLayoutResult?) {
    val dp = density
    drawRect(
        Brush.horizontalGradient(listOf(Color(0xFFE4DBC7), Color(0xFFF7F1E3), Color(0xFFEFE7D5)), startX = 0f, endX = w),
        size = Size(w, h)
    )
    val ink = Color(0xFF3A332A).copy(alpha = if (chapter != null) 0.2f else 0.13f)
    var y = if (chapter != null) 50f * dp else 26f * dp
    if (chapter != null) drawText(chapter, topLeft = Offset(0f, 22f * dp))
    var line = 0
    val x0 = 16f * dp
    val full = w - 32f * dp
    while (y < h - 16f * dp) {
        // Every fifth line ends a paragraph a little short.
        val len = if (line % 5 == 4) full * 0.58f else full
        drawRect(ink, topLeft = Offset(x0, y), size = Size(len, 1.5f * dp))
        y += 8.5f * dp
        line++
    }
}

private fun DrawScope.drawCoverFront(w: Float, h: Float, art: CoverArt) {
    val dp = density
    val painter = art.painter
    clipRect(0f, 0f, w, h) {
        if (painter != null && painter.intrinsicSize.isSpecifiedSize()) {
            val iw = painter.intrinsicSize.width
            val ih = painter.intrinsicSize.height
            val s = max(w / iw, h / ih)
            val dw = iw * s
            val dh = ih * s
            translate((w - dw) / 2f, (h - dh) / 2f) {
                with(painter) { draw(Size(dw, dh)) }
            }
        } else {
            drawPrintedCoverArt(art.printed, w, h)
            art.title?.let { drawText(it, topLeft = Offset(15f * dp, 14f * dp)) }
            art.author?.let { a ->
                val titleBottom = (art.title?.size?.height ?: 0).toFloat()
                drawText(a, topLeft = Offset(15f * dp, 14f * dp + titleBottom + 6f * dp))
            }
        }
        // The spine fold and a faint sheen from the lamp.
        drawRect(
            Brush.horizontalGradient(
                0f to Color.Black.copy(alpha = 0.2f),
                0.55f to Color.White.copy(alpha = 0.18f),
                1f to Color.Transparent,
                startX = 0f,
                endX = 8f * dp
            ),
            size = Size(8f * dp, h)
        )
        drawRect(
            Brush.linearGradient(
                listOf(Color.White.copy(alpha = 0.10f), Color.Transparent, Color.Black.copy(alpha = 0.06f)),
                start = Offset(0f, 0f),
                end = Offset(w, h)
            ),
            size = Size(w, h)
        )
        drawRect(Color.Black.copy(alpha = 0.08f), size = Size(w, h), style = Stroke(1f * dp))
    }
}

private fun DrawScope.drawCoverInside(w: Float, h: Float, art: CoverArt) {
    val dp = density
    drawRect(art.board, size = Size(w, h))
    // The endpaper glued to the board, leaving a margin of cloth at the outer edges.
    drawRect(
        Color(0xFFE9DFC8),
        topLeft = Offset(0f, 4f * dp),
        size = Size(w - 4f * dp, h - 8f * dp)
    )
}

private fun Size.isSpecifiedSize(): Boolean =
    width.isFinite() && height.isFinite() && width > 0f && height > 0f
