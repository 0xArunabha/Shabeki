package com.shabeki.player.ui.screens

import android.os.Build
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.shabeki.player.data.model.BookItem
import com.shabeki.player.data.model.BookMediaType
import com.shabeki.player.data.model.BookProgress
import com.shabeki.player.ui.components.BrassRail
import com.shabeki.player.ui.components.KeyDefaults
import com.shabeki.player.ui.components.KeyFinish
import com.shabeki.player.ui.components.LocalNowPlayingParked
import com.shabeki.player.ui.components.LocalScreenParked
import com.shabeki.player.ui.components.ObiBand
import com.shabeki.player.ui.components.ShabekiIcons
import com.shabeki.player.ui.components.ShabekiKey
import com.shabeki.player.ui.components.currentPartColors
import com.shabeki.player.ui.components.drawPilotLamp
import com.shabeki.player.ui.components.rememberDeviceTilt
import com.shabeki.player.ui.components.rememberReduceMotion
import com.shabeki.player.ui.theme.LocalShabekiColors
import com.shabeki.player.ui.theme.LocalShabekiTypography
import com.shabeki.player.ui.theme.NewsreaderFamily
import com.shabeki.player.ui.theme.ShabekiMotion
import com.shabeki.player.ui.theme.SpaceMonoFamily
import com.shabeki.player.ui.theme.forScript
import com.shabeki.player.ui.theme.stylizeScriptText
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

private val BookSideInset = 20.dp
private val BookPeekStep = 12.dp
private val BookFolioHeight = 290.dp
private const val BookPeekLevels = 3
private const val BookAutoFlowMs = 7200L
private const val BookWarmMs = 1500
private val FolioPaperInk = Color(0xFFF4EDE0)
private val FolioPaperMuted = Color(0xFFDAD0BC)
private val FolioCardShape = RoundedCornerShape(topStart = 1.dp, bottomStart = 1.dp, topEnd = 3.dp, bottomEnd = 3.dp)

/**
 * The Reading Desk's immersive book swap stack: hardcover folio editions standing on a brass rail,
 * with the next three cloth-bound tops peeking behind the front edition. Mirrors [CrateStage]'s
 * zero-recomposition 120fps physics (single float [position], 3D perspective drag/flick, spring
 * settle with haptic click, gyro parallax & sheen sweep, ambient glow lerp, riffle entrance,
 * auto-flow with lamp warm-up, scroll lean, and rolling shop counter).
 */
@Composable
internal fun BookCrateStage(
    cards: List<BookCrateCard>,
    crateKey: String,
    bookProgressMap: Map<String, BookProgress>,
    measuredWpm: Int,
    scrollLean: () -> Float,
    onOpenDetail: (BookItem) -> Unit,
    onResumeBook: (BookItem) -> Unit,
    modifier: Modifier = Modifier
) {
    val n = cards.size
    if (n == 0) return

    val colors = LocalShabekiColors.current
    val reduceMotion = rememberReduceMotion()
    val parked = LocalScreenParked.current || LocalNowPlayingParked.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()

    val positionState = remember(crateKey) { mutableFloatStateOf(0f) }
    var position by positionState
    var touching by remember { mutableStateOf(false) }
    var interaction by remember { mutableIntStateOf(0) }
    var typesetIndex by remember(crateKey) { mutableIntStateOf(-1) }
    var dragStartIndex by remember(crateKey) { mutableIntStateOf(0) }
    var settlingTarget by remember(crateKey) { mutableStateOf<Int?>(null) }
    val riffle = remember(crateKey) { Animatable(if (reduceMotion) 1f else 0f) }
    val warm = remember { Animatable(0f) }
    val lift = remember { Animatable(0f) }
    var pressed by remember { mutableStateOf(false) }
    val tilt = rememberDeviceTilt(enabled = !reduceMotion && !parked, publishStep = 0.02f)
    val shine = remember { Animatable(1f) }
    val typeProgress = remember { Animatable(1f) }
    val flight = remember { arrayOfNulls<Job>(1) }
    val shineJob = remember { arrayOfNulls<Job>(1) }
    val typesetJob = remember { arrayOfNulls<Job>(1) }
    val frontId = remember(crateKey) { arrayOfNulls<String>(1) }

    val cardsNow by rememberUpdatedState(cards)
    val nNow by rememberUpdatedState(n)
    val leanNow by rememberUpdatedState(scrollLean)
    val front by remember(crateKey) { derivedStateOf { Math.floorMod(positionState.floatValue.roundToInt(), nNow) } }
    val baseRank by remember(crateKey) {
        derivedStateOf { if (nNow <= 2) 0 else floor(positionState.floatValue).toInt() }
    }

    LaunchedEffect(cards.map { it.id }) {
        if (touching) return@LaunchedEffect
        val id = frontId[0] ?: return@LaunchedEffect
        val i = cards.indexOfFirst { it.id == id }
        if (i < 0) {
            flight[0]?.cancel()
            settlingTarget = null
            position = 0f
            frontId[0] = cards.firstOrNull()?.id
            return@LaunchedEffect
        }
        if (flight[0]?.isActive == true) return@LaunchedEffect
        if (Math.floorMod(position.roundToInt(), n) != i) {
            position = i.toFloat()
        }
    }

    LaunchedEffect(pressed, touching, reduceMotion) {
        if (reduceMotion) {
            lift.snapTo(0f)
        } else if (pressed || touching) {
            lift.animateTo(1f, spring(dampingRatio = 0.82f, stiffness = 520f))
        } else {
            lift.animateTo(0f, spring(dampingRatio = 0.52f, stiffness = 200f))
        }
    }

    fun triggerTypeset(index: Int, delayMs: Long) {
        typesetJob[0]?.cancel()
        typesetJob[0] = scope.launch {
            try {
                typesetIndex = index
                typeProgress.snapTo(0f)
                if (delayMs > 0L) delay(delayMs)
                typeProgress.animateTo(1f, tween(460, easing = ShabekiMotion.Emphasized))
            } finally {
                typesetIndex = -1
                withContext(NonCancellable) { typeProgress.snapTo(1f) }
            }
        }
    }

    fun triggerShine() {
        if (reduceMotion) return
        shineJob[0]?.cancel()
        shineJob[0] = scope.launch {
            try {
                shine.snapTo(0f)
                shine.animateTo(1f, tween(680, easing = ShabekiMotion.Standard))
            } finally {
                withContext(NonCancellable) { shine.snapTo(1f) }
            }
        }
    }

    LaunchedEffect(crateKey) {
        frontId[0] = cardsNow.getOrNull(Math.floorMod(position.roundToInt(), nNow))?.id
        if (reduceMotion) {
            riffle.snapTo(1f)
        } else {
            triggerTypeset(Math.floorMod(position.roundToInt(), nNow), 280)
            riffle.animateTo(1f, tween(760, easing = LinearEasing))
        }
        triggerShine()
    }

    val cardPx = remember { floatArrayOf(0f, 0f) }

    fun flyTo(target: Float, velocity: Float, soft: Boolean, typeset: Boolean) {
        flight[0]?.cancel()
        val resolvedTarget = if (nNow == 2) target.roundToInt().coerceIn(0, 1).toFloat() else target
        val targetCardId = cardsNow.getOrNull(Math.floorMod(resolvedTarget.roundToInt(), nNow))?.id
        settlingTarget = resolvedTarget.roundToInt()
        flight[0] = scope.launch {
            try {
                val spec: AnimationSpec<Float> = when {
                    reduceMotion -> tween(140)
                    soft -> spring(dampingRatio = 0.96f, stiffness = 88f, visibilityThreshold = 0.001f)
                    else -> spring(dampingRatio = 0.90f, stiffness = 320f, visibilityThreshold = 0.001f)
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
                if (typeset && !reduceMotion) triggerTypeset(normalized, 40)
                triggerShine()
            } finally {
                settlingTarget = null
            }
        }
    }

    val canAuto = !reduceMotion && !parked && n > 1
    LaunchedEffect(crateKey, n, canAuto, interaction) {
        warm.snapTo(0f)
        if (!canAuto) return@LaunchedEffect
        fun blocked(): Boolean =
            touching || leanNow() > 0.9f || riffle.value < 1f || flight[0]?.isActive == true
        while (true) {
            delay(BookAutoFlowMs - BookWarmMs)
            if (blocked()) {
                delay(BookWarmMs.toLong())
                continue
            }
            warm.animateTo(0.6f, tween(BookWarmMs, easing = LinearEasing))
            if (blocked()) {
                warm.snapTo(0f)
                continue
            }
            val nextTarget = if (nNow == 2) {
                if (position.roundToInt() >= 1) 0f else 1f
            } else {
                position.roundToInt() + 1f
            }
            flyTo(nextTarget, 0f, soft = true, typeset = false)
            warm.animateTo(0f, tween(450, easing = ShabekiMotion.Standard))
        }
    }

    val glowColors = remember(cards) { cards.map { printedCoverFor(it.book.title).board } }

    BoxWithConstraints(modifier = modifier.fillMaxWidth()) {
        val deckHeight = BookPeekStep * BookPeekLevels + BookFolioHeight

        Column(modifier = Modifier.fillMaxWidth()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(deckHeight)
            ) {
                // Soft ambient reading-lamp pool smoothly shifting to the active book's cloth binding colour.
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer()
                        .drawBehind {
                            val count = glowColors.size
                            val p = if (count == 2) position.coerceIn(0f, 1f) else position
                            val whole = floor(p)
                            val a = Math.floorMod(whole.toInt(), count)
                            val frac = p - whole
                            val ink = lerp(glowColors[a], glowColors[(a + 1) % count], frac)
                            val bloom = lift.value.coerceAtLeast(0f)
                            val cx = size.width / 2f
                            val cy = size.height * 0.50f
                            val r = size.width * 0.78f * (1f + 0.08f * bloom)
                            drawCircle(
                                brush = Brush.radialGradient(
                                    0f to ink.copy(alpha = (if (colors.isDark) 0.30f else 0.18f) * (1f + 0.25f * bloom)),
                                    1f to Color.Transparent,
                                    center = Offset(cx, cy),
                                    radius = r
                                ),
                                radius = r,
                                center = Offset(cx, cy)
                            )
                        }
                )

                BookCrateDeck(
                    cards = cards,
                    bookProgressMap = bookProgressMap,
                    measuredWpm = measuredWpm,
                    position = { positionState.floatValue },
                    baseRank = { baseRank },
                    front = front,
                    riffle = { riffle.value },
                    scrollLean = scrollLean,
                    lift = { lift.value },
                    tilt = { tilt.value },
                    typesetIndex = typesetIndex,
                    typeProgress = { typeProgress.value },
                    shineProgress = { shine.value },
                    cardPx = cardPx,
                    onPrimaryKey = { card ->
                        interaction++
                        val p = bookProgressMap[card.book.id]
                        if (p != null && p.progressFraction > 0.001f && !p.isFinished) {
                            onResumeBook(card.book)
                        } else {
                            onOpenDetail(card.book)
                        }
                    },
                    onDrag = { deltaPx ->
                        val unit = cardPx[1].coerceAtLeast(1f)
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
                        if (position.roundToInt() != before) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    },
                    onDragStart = {
                        flight[0]?.cancel()
                        typesetJob[0]?.cancel()
                        shineJob[0]?.cancel()
                        scope.launch { shine.snapTo(1f) }
                        settlingTarget = null
                        dragStartIndex = position.roundToInt()
                        touching = true
                        interaction++
                    },
                    onDragStop = { velocityPx ->
                        touching = false
                        interaction++
                        val unit = cardPx[1].coerceAtLeast(1f)
                        val unitsPerSecond = -velocityPx / unit
                        val target = if (nNow == 2) {
                            when {
                                unitsPerSecond >= 1.35f -> 1
                                unitsPerSecond <= -1.35f -> 0
                                else -> (position + unitsPerSecond * 0.16f).roundToInt().coerceIn(0, 1)
                            }
                        } else {
                            val anchor = if (abs(position - dragStartIndex) > 1.0f) {
                                position.roundToInt()
                            } else {
                                dragStartIndex
                            }
                            if (abs(unitsPerSecond) >= 1.35f && abs(position - anchor) < 0.5f) {
                                anchor + if (unitsPerSecond > 0f) 1 else -1
                            } else {
                                (position + unitsPerSecond * 0.16f).roundToInt().coerceIn(anchor - 1, anchor + 1)
                            }
                        }
                        flyTo(target.toFloat(), unitsPerSecond, soft = false, typeset = false)
                    },
                    onTapFront = {
                        interaction++
                        onOpenDetail(cardsNow[front].book)
                    },
                    onTapPeek = { level ->
                        interaction++
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        val baseTarget = settlingTarget ?: position.roundToInt()
                        val target = if (nNow == 2) (baseTarget + level).coerceIn(0, 1) else baseTarget + level
                        flyTo(target.toFloat(), 0f, soft = false, typeset = true)
                    },
                    onPressFront = { pressed = it },
                    onStep = { step ->
                        interaction++
                        val baseTarget = settlingTarget ?: position.roundToInt()
                        val target = if (nNow == 2) (baseTarget + step).coerceIn(0, 1) else baseTarget + step
                        flyTo(target.toFloat(), 0f, soft = false, typeset = true)
                    }
                )
            }

            BrassRail(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = BookSideInset),
                height = 5.dp
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = BookSideInset + 2.dp)
                    .padding(top = 11.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                BookCrateLamps(count = n, position = { position }, warm = { warm.value })
                BookCrateCounter(front = front, count = n, reduceMotion = reduceMotion)
            }
        }
    }
}

@Composable
private fun BookCrateDeck(
    cards: List<BookCrateCard>,
    bookProgressMap: Map<String, BookProgress>,
    measuredWpm: Int,
    position: () -> Float,
    baseRank: () -> Int,
    front: Int,
    riffle: () -> Float,
    scrollLean: () -> Float,
    lift: () -> Float,
    tilt: () -> Offset,
    typesetIndex: Int,
    typeProgress: () -> Float,
    shineProgress: () -> Float,
    cardPx: FloatArray,
    onPrimaryKey: (BookCrateCard) -> Unit,
    onDrag: (Float) -> Unit,
    onDragStart: () -> Unit,
    onDragStop: (Float) -> Unit,
    onTapFront: () -> Unit,
    onTapPeek: (Int) -> Unit,
    onPressFront: (Boolean) -> Unit,
    onStep: (Int) -> Unit
) {
    val n = cards.size
    val dragState = rememberDraggableState { delta -> if (n > 1) onDrag(delta) }
    val nNow by rememberUpdatedState(n)
    val currentFront by rememberUpdatedState(front)
    val frontTitle = cards.getOrNull(front)?.book?.title.orEmpty()
    val frontNo = front + 1
    val tapFront by rememberUpdatedState(onTapFront)
    val tapPeek by rememberUpdatedState(onTapPeek)
    val pressFront by rememberUpdatedState(onPressFront)

    Layout(
        content = {
            cards.forEachIndexed { i, card ->
                val isFront = front == i
                BookFolioFace(
                    card = card,
                    progress = bookProgressMap[card.book.id],
                    measuredWpm = measuredWpm,
                    isFront = isFront,
                    typeset = typesetIndex == i,
                    typeProgress = typeProgress,
                    shineProgress = shineProgress,
                    dim = { 0.14f * min(max(bookRelOf(i, position(), nNow), 0f), BookPeekLevels.toFloat()) },
                    tilt = tilt,
                    onPrimaryKey = { if (currentFront == i) onPrimaryKey(card) }
                )
            }
        },
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer {
                val l = scrollLean().coerceIn(0f, 1f)
                transformOrigin = TransformOrigin(0.5f, 1f)
                cameraDistance = 20f * density
                rotationX = -8f * l
                scaleX = 1f - 0.04f * l
                scaleY = 1f - 0.04f * l
            }
            .semantics {
                contentDescription = "Featured books. $frontTitle, $frontNo of $n"
                onClick("Open book") { tapFront(); true }
                customActions = listOf(
                    CustomAccessibilityAction("Next book") { onStep(1); true },
                    CustomAccessibilityAction("Previous book") { onStep(-1); true }
                )
            }
            .draggable(
                state = dragState,
                orientation = Orientation.Horizontal,
                enabled = n > 1,
                onDragStarted = { onDragStart() },
                onDragStopped = { velocity -> onDragStop(velocity) }
            )
            .pointerInput(Unit) {
                detectTapGestures(
                    onPress = { down ->
                        val sidePx = BookSideInset.toPx()
                        val frontTop = BookPeekStep.toPx() * BookPeekLevels
                        if (down.x >= sidePx && down.x <= size.width - sidePx && down.y >= frontTop) {
                            pressFront(true)
                            try {
                                tryAwaitRelease()
                            } finally {
                                pressFront(false)
                            }
                        }
                    },
                    onTap = { tap ->
                        val sidePx = BookSideInset.toPx()
                        if (tap.x >= sidePx && tap.x <= size.width - sidePx) {
                            val peek = BookPeekStep.toPx()
                            val frontTop = peek * BookPeekLevels
                            if (tap.y >= frontTop) {
                                tapFront()
                            } else {
                                val activePeeks = if (nNow <= 1) 0 else min(bookVisiblePeeks(nNow), nNow - 1)
                                val level = ((frontTop - tap.y) / peek).toInt() + 1
                                if (level in 1..activePeeks) tapPeek(level)
                            }
                        }
                    }
                )
            }
    ) { measurables, constraints ->
        val w = constraints.maxWidth
        val side = BookSideInset.roundToPx()
        val cardW = (w - side * 2).coerceAtLeast(1)
        val cardH = BookFolioHeight.roundToPx()
        val peek = BookPeekStep.roundToPx()
        cardPx[0] = cardW.toFloat()
        cardPx[1] = (cardW + side).toFloat()
        val placeables = measurables.map { it.measure(Constraints.fixed(cardW, cardH)) }
        val base = baseRank()
        layout(w, constraints.maxHeight) {
            placeables.forEachIndexed { i, p ->
                val z = if (nNow <= 2) {
                    (nNow - i).toFloat()
                } else {
                    (nNow - Math.floorMod(i - base, nNow)).toFloat()
                }
                p.placeWithLayer(side, peek * BookPeekLevels, z) {
                    bookCrateTransform(
                        rel = bookRelOf(i, position(), nNow),
                        n = nNow,
                        riffle = riffle(),
                        cardHeight = cardH.toFloat(),
                        travel = (cardW + side).toFloat(),
                        peek = peek.toFloat(),
                        lift = lift(),
                        tilt = tilt()
                    )
                }
            }
        }
    }
}

/**
 * One hardcover folio edition in the stack: cloth-tinted board backdrop, tilted real book cover on
 * the left, serif editorial copy + live [PageEdgeProgress] on the right, and a bound [ObiBand]
 * carrying status metadata and the ivory action key across the foot.
 */
@Composable
private fun BookFolioFace(
    card: BookCrateCard,
    progress: BookProgress?,
    measuredWpm: Int,
    isFront: Boolean,
    typeset: Boolean,
    typeProgress: () -> Float,
    shineProgress: () -> Float,
    dim: () -> Float,
    tilt: () -> Offset,
    onPrimaryKey: () -> Unit
) {
    val book = card.book
    val typo = LocalShabekiTypography.current
    val parts = currentPartColors()
    val spec = remember(book.title) { printedCoverFor(book.title) }
    val boardColor = spec.board
    val obiInk = remember(boardColor) { lerp(boardColor, Color(0xFF0E0B08), 0.34f) }

    val inProgress = progress != null && progress.progressFraction > 0.001f && !progress.isFinished
    val fraction = if (progress?.isFinished == true) 1f else (progress?.progressFraction ?: 0f).coerceIn(0f, 1f)
    val pct = (fraction * 100f).roundToInt()
    val timeLeft = estimateBookTimeLeftLabel(book, progress, measuredWpm)
    val actionLabel = when {
        inProgress && book.mediaType == BookMediaType.AUDIOBOOK -> "Listen"
        inProgress -> "Resume"
        book.mediaType == BookMediaType.AUDIOBOOK -> "Listen"
        book.isPreviewOnly -> "Preview"
        else -> "Read"
    }
    val subLine = when {
        book.narrator.isNotBlank() -> "Read by ${book.narrator}"
        else -> book.author
    }
    val statusLine = when {
        progress?.isFinished == true -> "Finished"
        inProgress && timeLeft != null -> "$pct%, $timeLeft"
        inProgress -> "$pct% read"
        book.mediaType == BookMediaType.AUDIOBOOK && book.totalDurationMs > 0L -> {
            val totalMin = (book.totalDurationMs / 60_000L).toInt().coerceAtLeast(1)
            if (totalMin >= 60) "${totalMin / 60}h ${totalMin % 60}m audio" else "${totalMin}m audio"
        }
        book.isPreviewOnly -> "Preview edition"
        else -> listOfNotNull(
            book.sourceFormat.takeIf { it.isNotBlank() },
            book.language.takeIf { it.isNotBlank() }
        ).joinToString(", ").ifBlank { "Open edition" }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(boardColor, FolioCardShape)
            .drawWithContent {
                drawContent()
                val cr = CornerRadius(2.dp.toPx(), 2.dp.toPx())
                // Subtle hardcover linen lighting: gilt top edge, spine seam, soft vertical depth.
                drawRoundRect(
                    Brush.verticalGradient(
                        0f to Color.White.copy(alpha = 0.14f),
                        0.28f to Color.Transparent,
                        1f to Color.Black.copy(alpha = 0.24f)
                    ),
                    cornerRadius = cr
                )
                drawRoundRect(
                    Brush.horizontalGradient(
                        0f to Color.Black.copy(alpha = 0.28f),
                        0.03f to Color.White.copy(alpha = 0.10f),
                        0.07f to Color.Transparent
                    ),
                    cornerRadius = cr
                )
                val giltInset = 2.dp.toPx()
                drawRect(
                    Color(0x66E7C888),
                    Offset(giltInset, 0f),
                    Size((size.width - giltInset * 2f).coerceAtLeast(0f), 1.2.dp.toPx())
                )
            }
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Main hardcover display field
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .padding(start = 18.dp, end = 18.dp, top = 20.dp, bottom = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Real standing paperback cover with subtle tilt & gyro parallax
                Box(
                    modifier = Modifier
                        .size(width = 114.dp, height = 170.dp)
                        .graphicsLayer {
                            val k = if (isFront) tilt() else Offset.Zero
                            rotationZ = -2.2f + k.x * 1.6f
                            translationX = k.x * 3.5.dp.toPx()
                            translationY = -k.y * 2.5.dp.toPx()
                        }
                        .drawBehind {
                            val inset = 4.dp.toPx()
                            val drop = 10.dp.toPx()
                            drawRect(
                                Brush.verticalGradient(
                                    listOf(Color.Black.copy(alpha = 0.36f), Color.Transparent),
                                    startY = size.height - 6.dp.toPx(),
                                    endY = size.height + drop
                                ),
                                topLeft = Offset(inset, size.height - 6.dp.toPx()),
                                size = Size(size.width - inset * 2f, drop + 6.dp.toPx())
                            )
                        }
                ) {
                    BookCoverArtwork(book = book, modifier = Modifier.fillMaxSize())
                    SpineCrease(Modifier.fillMaxHeight().width(6.dp))
                    if (book.mediaType == BookMediaType.AUDIOBOOK) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .padding(6.dp)
                                .size(22.dp)
                                .clip(RoundedCornerShape(11.dp))
                                .background(Color(0xBC14100C)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = ShabekiIcons.Headphones,
                                contentDescription = null,
                                tint = FolioPaperInk,
                                modifier = Modifier.size(13.dp)
                            )
                        }
                    }
                }

                // Editorial title, kicker, author, year, and live progress ribbon
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                    verticalArrangement = Arrangement.Center
                ) {
                    Text(
                        text = card.kicker.uppercase(),
                        style = typo.monoMicro.copy(
                            fontFamily = SpaceMonoFamily,
                            fontSize = 10.sp,
                            letterSpacing = 1.2.sp
                        ),
                        color = Color(0xFFE7C888),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.height(6.dp))
                    Box(
                        modifier = Modifier.graphicsLayer {
                            if (typeset) {
                                val p = typeProgress()
                                translationY = (1f - p) * 14.dp.toPx()
                                alpha = p.coerceIn(0f, 1f)
                            }
                        }
                    ) {
                        Text(
                            text = stylizeScriptText(book.title, useSerif = true),
                            style = typo.crateDisplay.copy(
                                fontFamily = NewsreaderFamily,
                                fontStyle = FontStyle.Italic,
                                fontWeight = FontWeight.Normal,
                                fontSize = 23.sp,
                                lineHeight = 27.sp
                            ).forScript(book.title, useSerif = true),
                            color = FolioPaperInk,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Spacer(Modifier.height(5.dp))
                    Text(
                        text = stylizeScriptText(subLine),
                        style = typo.body.copy(fontSize = 13.sp, lineHeight = 17.sp).forScript(subLine),
                        color = FolioPaperMuted,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (book.yearLabel.isNotBlank()) {
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = book.yearLabel,
                            style = typo.monoMicro.copy(fontFamily = SpaceMonoFamily, fontSize = 10.sp),
                            color = FolioPaperMuted.copy(alpha = 0.78f),
                            maxLines = 1
                        )
                    }
                    if (inProgress || progress?.isFinished == true) {
                        Spacer(Modifier.height(12.dp))
                        PageEdgeProgress(
                            fraction = fraction,
                            ribbon = if (fraction < 0.1f) RibbonPale else RibbonGold,
                            height = 6.dp,
                            ribbonLength = 12.dp
                        )
                    }
                }
            }

            // Printed obi band wrapped across the foot of the folio with action key
            ObiBand(
                ink = { obiInk },
                ruleColor = FolioPaperInk.copy(alpha = 0.28f),
                contentPadding = PaddingValues(start = 18.dp, end = 12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(66.dp)
            ) {
                Text(
                    text = statusLine,
                    style = typo.body.copy(fontSize = 13.sp, fontWeight = FontWeight.Medium),
                    color = FolioPaperInk,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 10.dp)
                )
                ShabekiKey(
                    onClick = onPrimaryKey,
                    finish = KeyFinish.Ivory,
                    contentPadding = KeyDefaults.CompactPadding,
                    onClickLabel = "$actionLabel ${book.title}"
                ) {
                    Text(
                        text = actionLabel,
                        style = typo.bodyMedium.copy(fontSize = 13.sp, fontWeight = FontWeight.SemiBold),
                        color = parts.keyInk,
                        maxLines = 1
                    )
                }
            }
        }

        // Glass/foil sheen sweeping across the front edition on settle & tilt
        if (isFront) {
            Canvas(modifier = Modifier.matchParentSize().graphicsLayer()) {
                val w = size.width
                val h = size.height
                val t = shineProgress()
                if (t < 0.999f) {
                    val cx = (t * 1.7f - 0.35f) * w
                    drawRect(
                        brush = Brush.linearGradient(
                            colors = listOf(Color.Transparent, Color.White.copy(alpha = 0.16f), Color.Transparent),
                            start = Offset(cx - w * 0.22f, 0f),
                            end = Offset(cx + w * 0.22f, h * 0.65f)
                        )
                    )
                }
                val k = tilt()
                val lean = bookSmoothStep(max(abs(k.x), abs(k.y)) / 0.55f)
                if (lean > 0.01f) {
                    drawRect(
                        brush = Brush.radialGradient(
                            colors = listOf(Color.White.copy(alpha = 0.14f * lean), Color.Transparent),
                            center = Offset(w * (0.5f - k.x * 0.6f), h * (0.35f - k.y * 0.5f)),
                            radius = w * 0.85f
                        )
                    )
                }
            }
        }

        // Subtle dim strip over peeking cloth edges behind the front edition
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(36.dp)
                .graphicsLayer { alpha = dim() }
                .background(Brush.verticalGradient(listOf(Color(0xFF120C06), Color(0x00120C06))))
        )
    }
}

@Composable
private fun BookCrateCounter(front: Int, count: Int, reduceMotion: Boolean) {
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
                    alpha = 1f - bookSmoothStep(p * 1.5f)
                }
            )
            Text(
                text = two(shown),
                style = style,
                color = colors.onSurfaceVariant,
                modifier = Modifier.graphicsLayer {
                    val p = roll.value
                    translationY = (if (forward) size.height else -size.height) * (1f - p)
                    alpha = bookSmoothStep(p * 1.5f)
                }
            )
        }
        Text(text = " / ${count.toString().padStart(2, '0')}", style = style, color = colors.onSurfaceVariant)
    }
}

@Composable
private fun BookCrateLamps(count: Int, position: () -> Float, warm: () -> Float) {
    val colors = LocalShabekiColors.current
    val parts = currentPartColors()
    val pitch = 15.dp
    Canvas(
        modifier = Modifier
            .size(width = pitch * count, height = 14.dp)
            .graphicsLayer()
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

private fun bookVisiblePeeks(n: Int): Int =
    if (n >= 5) BookPeekLevels else (n - 2).coerceIn(1, BookPeekLevels)

private fun bookRelOf(i: Int, position: Float, n: Int): Float {
    if (n <= 1) return 0f
    if (n == 2) return i - position
    val base = floor(position).toInt()
    val frac = position - base
    val rank = Math.floorMod(i - base, n)
    return rank - frac
}

private fun bookEaseOutBack(t: Float): Float {
    val c1 = 1.70158f
    val c3 = c1 + 1f
    val x = t - 1f
    return 1f + c3 * x * x * x + c1 * x * x
}

private fun bookSmoothStep(t: Float): Float {
    val x = t.coerceIn(0f, 1f)
    return x * x * (3f - 2f * x)
}

private fun GraphicsLayerScope.bookCrateTransform(
    rel: Float,
    n: Int,
    riffle: Float,
    cardHeight: Float,
    travel: Float,
    peek: Float,
    lift: Float,
    tilt: Offset
) {
    val peeks = bookVisiblePeeks(n)
    val fadeEnd = when {
        n >= 5 -> 3.45f
        n == 4 -> 2.85f
        else -> 1.85f
    }
    val fadeStart = fadeEnd - 1.05f
    val d = max(rel, 0f)
    val leave = (-rel).coerceIn(0f, 1f)
    val leaveFade = 1f - bookSmoothStep((leave - 0.56f) / 0.36f)
    var a = (1f - bookSmoothStep((d - fadeStart) / (fadeEnd - fadeStart))) * leaveFade
    val s = 1f - 0.042f * d
    if (riffle < 1f) {
        val order = peeks - rel.coerceIn(0f, peeks.toFloat())
        val e = ((riffle - order * 0.085f) / 0.745f).coerceIn(0f, 1f)
        a *= bookSmoothStep(e * 2.2f)
        if (a <= 0.001f) {
            alpha = 0f
            compositingStrategy = CompositingStrategy.Auto
            return
        }
        val eb = bookEaseOutBack(e)
        translationY = -(cardHeight * (1f - s) + peek * d) + (1f - eb) * cardHeight * 0.5f
        rotationX = (1f - eb) * 22f
    } else {
        if (a <= 0.001f) {
            alpha = 0f
            compositingStrategy = CompositingStrategy.Auto
            return
        }
        translationY = -(cardHeight * (1f - s) + peek * d)
        rotationX = 0f
    }
    transformOrigin = TransformOrigin(0.5f, 1f)
    cameraDistance = 18f * density
    compositingStrategy = if (a < 0.999f) CompositingStrategy.Offscreen else CompositingStrategy.Auto
    val inHand = (1f - abs(rel)).coerceIn(0f, 1f)
    val raise = lift * inHand
    val grow = 1f + 0.017f * raise
    scaleX = s * grow
    scaleY = s * grow
    translationY -= 2.2f * density * raise
    translationX = -leave * travel - tilt.x * 2.4f * density * d
    translationY -= tilt.y * 1.6f * density * d
    rotationZ = -7f * leave
    rotationY = 13f * leave + tilt.x * 4f * inHand
    rotationX -= tilt.y * 3f * inHand
    alpha = a
}
