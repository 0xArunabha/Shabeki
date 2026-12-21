package com.shabeki.player.ui.components

import android.os.Build
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.LocalContentColor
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
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.CustomAccessibilityAction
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
import com.shabeki.player.ui.theme.LocalShabekiColors
import com.shabeki.player.ui.theme.LocalShabekiTypography
import com.shabeki.player.ui.theme.NewsreaderFamily
import com.shabeki.player.ui.theme.ShabekiMotion
import com.shabeki.player.ui.theme.forScript
import com.shabeki.player.ui.theme.obiInkFor
import com.shabeki.player.ui.theme.stylizeScriptText
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

private val SideInset = 20.dp
private val PeekStep = 13.dp
private const val PeekLevels = 3
private const val AutoFlowMs = 6800L
private const val WarmMs = 1500

/**
 * The Home crate: recommended playlists standing in a record crate, the front sleeve full size and the next
 * ones showing their tops behind it. Pull the front sleeve sideways to flip through (it follows the finger, then
 * a spring settles the next one), tap a sleeve's top to jump to it, tap the front one to open it. Left alone the
 * crate flows by itself, softly, and never while the front sleeve is playing or while the page is off screen.
 *
 * Every move is driven by one number, [position] (the crate's place in sleeves), read only while placing and
 * drawing, so a flip never recomposes anything. Sleeves are flat pictures (the print is drawn once into a
 * bitmap), with no clip inside the 3D layers, which is what keeps them smooth on a GPU-bound phone.
 */
@Composable
fun CrateStage(
    sleeves: List<CrateSleeve>,
    crateKey: String,
    activeTrackId: String?,
    isPlaying: Boolean,
    isBuffering: Boolean,
    resolvingTrackId: String?,
    scrollLean: () -> Float,
    onOpen: (CrateSleeve) -> Unit,
    onPlay: (CrateSleeve) -> Unit,
    onTogglePlayPause: () -> Unit,
    modifier: Modifier = Modifier
) {
    val n = sleeves.size
    if (n == 0) return
    val colors = LocalShabekiColors.current
    val reduceMotion = rememberReduceMotion()
    val parked = LocalScreenParked.current || LocalNowPlayingParked.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    // Opening the front sleeve hands it over to the playlist sheet, which it flies into.
    val handoff = LocalSleeveHandoff.current
    val deckCoords = remember { arrayOfNulls<LayoutCoordinates>(1) }

    // The crate's place, in sleeves: 3.0 has the fourth sleeve at the front, 3.4 is a pull 40% of the way to the fifth.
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
    // Phone tilt (-1..1): slides a light over the front sleeve and sways the crate a little, only while it is on show.
    val tilt = rememberSensorTilt(enabled = !reduceMotion && !parked, publishStep = 0.02f)
    val shine = remember { Animatable(1f) }
    val typeProgress = remember { Animatable(1f) }
    val flight = remember { arrayOfNulls<Job>(1) }
    val shineJob = remember { arrayOfNulls<Job>(1) }
    val typesetJob = remember { arrayOfNulls<Job>(1) }
    val frontId = remember(crateKey) { arrayOfNulls<String>(1) }

    val sleevesNow by rememberUpdatedState(sleeves)
    val nNow by rememberUpdatedState(n)
    val activeIdNow by rememberUpdatedState(activeTrackId)
    val playingNow by rememberUpdatedState(isPlaying)
    val leanNow by rememberUpdatedState(scrollLean)
    val front by remember(crateKey) { derivedStateOf { Math.floorMod(positionState.floatValue.roundToInt(), nNow) } }
    val baseRank by remember(crateKey) {
        derivedStateOf {
            if (nNow <= 2) 0 else floor(positionState.floatValue).toInt()
        }
    }

    // The list can change under a crate that is showing (a shelf finishes loading): keep the same sleeve in front.
    LaunchedEffect(sleeves.map { it.id }) {
        if (touching) return@LaunchedEffect
        val id = frontId[0] ?: return@LaunchedEffect
        val i = sleeves.indexOfFirst { it.id == id }
        val activeFlight = flight[0]?.isActive == true
        if (activeFlight) {
            flight[0]?.cancel()
            settlingTarget = null
        }
        if (i >= 0 && Math.floorMod(position.roundToInt(), n) != i) {
            position = i.toFloat()
        } else if (i < 0) {
            position = 0f
            frontId[0] = sleeves.firstOrNull()?.id
        } else if (activeFlight) {
            position = i.toFloat()
        }
    }

    // Draw the sleeves sequentially off the main thread so flips never land on bare paper; the printed Country Edition
    // covers are decoded here too, so neither a flip nor the flight into a sheet decodes one on the main thread.
    val appResources = LocalContext.current.resources
    LaunchedEffect(sleeves) {
        sleeves.forEach { s ->
            val edition = s.chart?.let { editionCoverRes(it.id) } ?: 0
            if (edition != 0) EditionArt.preload(appResources, edition)
        }
        sleeves.forEach { s -> s.art?.let { SleeveArtRenderer.get(it) } }
    }

    // The front sleeve is picked up under a finger (or a pull) and set back down with a little give.
    LaunchedEffect(pressed, touching, reduceMotion) {
        if (reduceMotion) {
            lift.snapTo(0f)
        } else if (pressed || touching) {
            lift.animateTo(1f, spring(dampingRatio = 0.82f, stiffness = 520f))
        } else {
            lift.animateTo(0f, spring(dampingRatio = 0.52f, stiffness = 200f))
        }
    }

    // Once the sleeve is in the air the crate need not watch it settle: its place is empty, and the spring would only
    // keep the room repainting while the sheet comes up.
    LaunchedEffect(handoff) {
        snapshotFlow { handoff.hiddenId != null }.collect { inTheAir -> if (inTheAir) lift.snapTo(0f) }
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
                withContext(NonCancellable) {
                    typeProgress.snapTo(1f)
                }
            }
        }
    }

    fun triggerShine() {
        if (reduceMotion) return
        shineJob[0]?.cancel()
        shineJob[0] = scope.launch {
            try {
                shine.snapTo(0f)
                shine.animateTo(1f, tween(650, easing = ShabekiMotion.Standard))
            } finally {
                withContext(NonCancellable) {
                    shine.snapTo(1f)
                }
            }
        }
    }

    LaunchedEffect(crateKey) {
        withTimeoutOrNull(180) {
            coroutineScope {
                sleevesNow.take(PeekLevels + 1)
                    .mapNotNull { it.art }
                    .map { spec -> async { SleeveArtRenderer.get(spec) } }
                    .awaitAll()
            }
        }
        frontId[0] = sleevesNow.getOrNull(Math.floorMod(position.roundToInt(), nNow))?.id
        if (reduceMotion) {
            riffle.snapTo(1f)
        } else {
            triggerTypeset(Math.floorMod(position.roundToInt(), nNow), 320)
            riffle.animateTo(1f, tween(760, easing = LinearEasing))
        }
        triggerShine()
    }

    val sleevePx = remember { floatArrayOf(0f, 0f) } // [sleeve width, one step of the pull], set while measuring

    /** Notes where the front sleeve stands on screen, so the sheet it opens can take it into its cover. */
    fun beginHandoff(sleeve: CrateSleeve) {
        if (reduceMotion) return
        // Only a sleeve standing still in the crate is handed over; one caught mid-pull or mid-riffle just opens the sheet.
        if (abs(position - position.roundToInt()) > 0.01f || riffle.value < 0.999f) return
        val coords = deckCoords[0]?.takeIf { it.isAttached } ?: return
        val side = sleevePx[0]
        if (side <= 0f) return
        val deckTopLeft = coords.positionInRoot()
        val raised = lift.value.coerceIn(0f, 1f)
        val grow = 1f + 0.017f * raised
        val width = side * grow
        val centerX = deckTopLeft.x + with(density) { SideInset.toPx() } + side / 2f
        val bottom = deckTopLeft.y + with(density) { PeekStep.toPx() } * PeekLevels + side - 2.2f * density.density * raised
        val here = activeIdNow != null && activeIdNow in sleeve.trackIds
        handoff.begin(
            SleeveOrigin(
                sleeve = sleeve,
                rect = Rect(centerX - width / 2f, bottom - width, centerX + width / 2f, bottom),
                playing = here && playingNow,
                buffering = resolvingTrackId != null && resolvingTrackId in sleeve.trackIds
            )
        )
    }

    fun flyTo(target: Float, velocity: Float, soft: Boolean, typeset: Boolean) {
        flight[0]?.cancel()
        val resolvedTarget = if (nNow == 2) target.roundToInt().coerceIn(0, 1).toFloat() else target
        settlingTarget = resolvedTarget.roundToInt()
        flight[0] = scope.launch {
            try {
                val spec: AnimationSpec<Float> = when {
                    reduceMotion -> tween(140)
                    soft -> spring(dampingRatio = 0.96f, stiffness = 90f, visibilityThreshold = 0.001f)
                    else -> spring(dampingRatio = 0.90f, stiffness = 320f, visibilityThreshold = 0.001f)
                }
                // A pull that travels a way ends with a soft click the moment the sleeve lands.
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
                val normalized = Math.floorMod(resolvedTarget.roundToInt(), nNow)
                position = normalized.toFloat()
                frontId[0] = sleevesNow.getOrNull(normalized)?.id
                if (typeset && !reduceMotion) triggerTypeset(normalized, 40)
                triggerShine()
            } finally {
                settlingTarget = null
            }
        }
    }

    // Left alone the crate turns a page now and then; the next sleeve's lamp warms just before it does.
    val canAuto = !reduceMotion && !parked && n > 1
    LaunchedEffect(crateKey, n, canAuto, interaction) {
        warm.snapTo(0f)
        if (!canAuto) return@LaunchedEffect
        fun blocked(): Boolean {
            val here = sleevesNow.getOrNull(Math.floorMod(position.roundToInt(), nNow))
            val playingHere = playingNow && activeIdNow != null && here != null && activeIdNow in here.trackIds
            return touching || playingHere || leanNow() > 0.9f || riffle.value < 1f || flight[0]?.isActive == true
        }
        while (true) {
            delay(AutoFlowMs - WarmMs)
            if (blocked()) { delay(WarmMs.toLong()); continue }
            warm.animateTo(0.6f, tween(WarmMs, easing = LinearEasing))
            if (blocked()) { warm.snapTo(0f); continue }
            val nextTarget = if (nNow == 2) {
                if (position.roundToInt() >= 1) 0f else 1f
            } else {
                position.roundToInt() + 1f
            }
            flyTo(nextTarget, 0f, soft = true, typeset = false)
            warm.animateTo(0f, tween(450, easing = ShabekiMotion.Standard))
        }
    }

    // The colour of the front sleeve's ink, eased into the light behind the crate as the pull goes.
    val glow = remember(sleeves) { sleeves.map { glowSeed(it) } }

    BoxWithConstraints(modifier = modifier.fillMaxWidth()) {
        val sleeveDp = maxWidth - SideInset * 2
        val deckHeight = PeekStep * PeekLevels + sleeveDp

        Column(modifier = Modifier.fillMaxWidth()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(deckHeight)
                    .onGloballyPositioned { deckCoords[0] = it }
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer()
                        .drawBehind {
                            val count = glow.size
                            val p = if (count == 2) position.coerceIn(0f, 1f) else position
                            val whole = kotlin.math.floor(p)
                            val a = Math.floorMod(whole.toInt(), count)
                            val frac = p - whole
                            val ink = lerp(glow[a], glow[(a + 1) % count], frac)
                            // The light behind swells a little while a sleeve is in hand.
                            val bloom = lift.value.coerceAtLeast(0f)
                            val cx = size.width / 2f
                            val cy = size.height * 0.52f
                            val r = size.width * 0.78f * (1f + 0.09f * bloom)
                            drawCircle(
                                brush = Brush.radialGradient(
                                    0f to ink.copy(alpha = (if (colors.isDark) 0.26f else 0.2f) * (1f + 0.3f * bloom)),
                                    1f to Color.Transparent,
                                    center = Offset(cx, cy),
                                    radius = r
                                ),
                                radius = r,
                                center = Offset(cx, cy)
                            )
                        }
                )

                CrateDeck(
                    sleeves = sleeves,
                    position = { positionState.floatValue },
                    baseRank = { baseRank },
                    front = front,
                    riffle = { riffle.value },
                    scrollLean = scrollLean,
                    lift = { lift.value },
                    tilt = { tilt.value },
                    hiddenId = { handoff.hiddenId },
                    typesetIndex = typesetIndex,
                    typeProgress = { typeProgress.value },
                    shineProgress = { shine.value },
                    activeTrackId = activeTrackId,
                    isPlaying = isPlaying,
                    isBuffering = isBuffering,
                    resolvingTrackId = resolvingTrackId,
                    sleevePx = sleevePx,
                    onKey = { sleeve ->
                        val resolvingHere = resolvingTrackId != null && resolvingTrackId in sleeve.trackIds
                        if (resolvingHere) return@CrateDeck
                        val here = activeTrackId != null && activeTrackId in sleeve.trackIds
                        if (here) onTogglePlayPause() else onPlay(sleeve)
                    },
                    onDrag = { deltaPx ->
                        val unit = sleevePx[1].coerceAtLeast(1f)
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
                        val unit = sleevePx[1].coerceAtLeast(1f)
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
                        val opened = sleevesNow[front]
                        beginHandoff(opened)
                        onOpen(opened)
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

            ShelfLedge()

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = SideInset + 2.dp)
                    .padding(top = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                CrateLamps(count = n, position = { position }, warm = { warm.value })
                CrateCounter(front = front, count = n, reduceMotion = reduceMotion)
            }
        }
    }
}

/** "04 / 08" like a shop counter: the number rolls over to the next one instead of changing in place. */
@Composable
private fun CrateCounter(front: Int, count: Int, reduceMotion: Boolean) {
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
                    alpha = 1f - smoothStep(p * 1.5f)
                }
            )
            Text(
                text = two(shown),
                style = style,
                color = colors.onSurfaceVariant,
                modifier = Modifier.graphicsLayer {
                    val p = roll.value
                    translationY = (if (forward) size.height else -size.height) * (1f - p)
                    alpha = smoothStep(p * 1.5f)
                }
            )
        }
        Text(text = " / ${count.toString().padStart(2, '0')}", style = style, color = colors.onSurfaceVariant)
    }
}

/** Small pilot lamps, one per sleeve: the one in front is lit and the next one warms just before the crate turns. */
@Composable
private fun CrateLamps(count: Int, position: () -> Float, warm: () -> Float) {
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

private fun glowSeed(s: CrateSleeve): Color {
    val art = s.art
    if (art != null) return Color(SleevePalettes[art.palette].inkA)
    return Color(chartObiSeed(s.chart?.id.orEmpty()))
}

/** The colour each printed edition is dominated by, for its obi band and the light behind it. */
private fun chartObiSeed(chartId: String): Long = when (chartId) {
    "top50_gb" -> 0xFF1F6F66
    "top50_in" -> 0xFF2F3E78
    "top50_us" -> 0xFF8C4A1F
    "top50_jp" -> 0xFF2B4C7E
    "top50_world" -> 0xFF2D4F94
    "top50_pop" -> 0xFFB01E5E
    else -> 0xFF3A3A3A
}

private fun visiblePeeks(n: Int): Int =
    if (n >= 5) PeekLevels else (n - 2).coerceIn(1, PeekLevels)

private fun relOf(i: Int, position: Float, n: Int): Float {
    if (n <= 1) return 0f
    if (n == 2) return i - position
    val base = floor(position).toInt()
    val frac = position - base
    val rank = Math.floorMod(i - base, n)
    return rank - frac
}

private fun easeOutBack(t: Float): Float {
    val c1 = 1.70158f
    val c3 = c1 + 1f
    val x = t - 1f
    return 1f + c3 * x * x * x + c1 * x * x
}

private fun smoothStep(t: Float): Float {
    val x = t.coerceIn(0f, 1f)
    return x * x * (3f - 2f * x)
}

/**
 * One sleeve's place in the crate for a given [rel]: 0 is the front, 1, 2, 3 are the ones behind (each a little
 * smaller and a step higher, so their tops show), -1 to 0 is one being pulled out sideways. [riffle] lifts the
 * whole crate in, back sleeves first, when a tab is chosen.
 */
private fun GraphicsLayerScope.crateTransform(
    rel: Float,
    n: Int,
    riffle: Float,
    sleeve: Float,
    travel: Float,
    peek: Float,
    lift: Float,
    tilt: Offset,
    hidden: Boolean
) {
    if (hidden) {
        alpha = 0f
        compositingStrategy = CompositingStrategy.Auto
        return
    }
    val peeks = visiblePeeks(n)
    val fadeEnd = when {
        n >= 5 -> 3.45f
        n == 4 -> 2.85f
        else -> 1.85f
    }
    val fadeStart = fadeEnd - 1.05f
    val d = max(rel, 0f)
    val leave = (-rel).coerceIn(0f, 1f)
    val leaveFade = 1f - smoothStep((leave - 0.56f) / 0.36f)
    var a = (1f - smoothStep((d - fadeStart) / (fadeEnd - fadeStart))) * leaveFade
    val s = 1f - 0.042f * d
    if (riffle < 1f) {
        val order = peeks - rel.coerceIn(0f, peeks.toFloat())
        val e = ((riffle - order * 0.085f) / 0.745f).coerceIn(0f, 1f)
        a *= smoothStep(e * 2.2f)
        if (a <= 0.001f) {
            alpha = 0f
            compositingStrategy = CompositingStrategy.Auto
            return
        }
        val eb = easeOutBack(e)
        translationY = -(sleeve * (1f - s) + peek * d) + (1f - eb) * sleeve * 0.55f
        rotationX = (1f - eb) * 24f
    } else {
        if (a <= 0.001f) {
            alpha = 0f
            compositingStrategy = CompositingStrategy.Auto
            return
        }
        translationY = -(sleeve * (1f - s) + peek * d)
        rotationX = 0f
    }
    transformOrigin = TransformOrigin(0.5f, 1f)
    cameraDistance = 18f * density
    // Fading sleeves composite as one flat group so shadows, art, obi, and dim never bleed through.
    compositingStrategy = if (a < 0.999f) CompositingStrategy.Offscreen else CompositingStrategy.Auto
    // The sleeve in hand comes up toward the viewer a little, and gives a little as it is set back down.
    val inHand = (1f - abs(rel)).coerceIn(0f, 1f)
    val raise = lift * inHand
    val grow = 1f + 0.017f * raise
    scaleX = s * grow
    scaleY = s * grow
    translationY -= 2.2f * density * raise
    // Phone tilt: the sleeve in hand sways with it, the ones behind drift a little the other way (parallax).
    translationX = -leave * travel - tilt.x * 2.4f * density * d
    translationY -= tilt.y * 1.6f * density * d
    rotationZ = -7f * leave
    rotationY = 13f * leave + tilt.x * 4f * inHand
    rotationX -= tilt.y * 3f * inHand
    alpha = a
}

@Composable
private fun CrateDeck(
    sleeves: List<CrateSleeve>,
    position: () -> Float,
    baseRank: () -> Int,
    front: Int,
    riffle: () -> Float,
    scrollLean: () -> Float,
    lift: () -> Float,
    tilt: () -> Offset,
    hiddenId: () -> String?,
    typesetIndex: Int,
    typeProgress: () -> Float,
    shineProgress: () -> Float,
    activeTrackId: String?,
    isPlaying: Boolean,
    isBuffering: Boolean,
    resolvingTrackId: String?,
    sleevePx: FloatArray,
    onKey: (CrateSleeve) -> Unit,
    onDrag: (Float) -> Unit,
    onDragStart: () -> Unit,
    onDragStop: (Float) -> Unit,
    onTapFront: () -> Unit,
    onTapPeek: (Int) -> Unit,
    onPressFront: (Boolean) -> Unit,
    onStep: (Int) -> Unit
) {
    val n = sleeves.size
    val dragState = rememberDraggableState { delta -> if (n > 1) onDrag(delta) }
    val nNow by rememberUpdatedState(n)
    val currentFront by rememberUpdatedState(front)
    val frontTitle = sleeves.getOrNull(front)?.title.orEmpty()
    val frontNo = front + 1
    val tapFront by rememberUpdatedState(onTapFront)
    val tapPeek by rememberUpdatedState(onTapPeek)
    val pressFront by rememberUpdatedState(onPressFront)

    Layout(
        content = {
            sleeves.forEachIndexed { i, sleeve ->
                val isFront = front == i
                val playingHere = activeTrackId != null && activeTrackId in sleeve.trackIds
                SleeveFace(
                    sleeve = sleeve,
                    isFront = isFront,
                    playingHere = playingHere,
                    isPlaying = isPlaying && playingHere,
                    isBuffering = isFront && ((playingHere && isBuffering) || (resolvingTrackId != null && resolvingTrackId in sleeve.trackIds)),
                    typeset = typesetIndex == i,
                    typeProgress = typeProgress,
                    shineProgress = shineProgress,
                    dim = { 0.1f * min(max(relOf(i, position(), nNow), 0f), PeekLevels.toFloat()) },
                    lift = { lift() * (1f - abs(relOf(i, position(), nNow))).coerceIn(0f, 1f) },
                    tilt = tilt,
                    onKey = { if (currentFront == i) onKey(sleeve) }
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
                contentDescription = "Recommended playlists. $frontTitle, $frontNo of $n"
                onClick("Open playlist") { tapFront(); true }
                customActions = listOf(
                    CustomAccessibilityAction("Next playlist") { onStep(1); true },
                    CustomAccessibilityAction("Previous playlist") { onStep(-1); true }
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
                        // A finger on the front sleeve picks it up at once, before it is known to be a tap or a pull.
                        val sidePx = SideInset.toPx()
                        val frontTop = PeekStep.toPx() * PeekLevels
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
                        val sidePx = SideInset.toPx()
                        if (tap.x >= sidePx && tap.x <= size.width - sidePx) {
                            val peek = PeekStep.toPx()
                            val frontTop = peek * PeekLevels
                            if (tap.y >= frontTop) {
                                tapFront()
                            } else {
                                val activePeeks = if (nNow <= 1) 0 else min(visiblePeeks(nNow), nNow - 1)
                                val level = ((frontTop - tap.y) / peek).toInt() + 1
                                if (level in 1..activePeeks) tapPeek(level)
                            }
                        }
                    }
                )
            }
    ) { measurables, constraints ->
        val w = constraints.maxWidth
        val side = SideInset.roundToPx()
        val s = (w - side * 2).coerceAtLeast(1)
        val peek = PeekStep.roundToPx()
        sleevePx[0] = s.toFloat()
        sleevePx[1] = (s + side).toFloat()
        val placeables = measurables.map { it.measure(Constraints.fixed(s, s)) }
        val base = baseRank()
        layout(w, constraints.maxHeight) {
            placeables.forEachIndexed { i, p ->
                val z = if (nNow <= 2) {
                    (nNow - i).toFloat()
                } else {
                    (nNow - Math.floorMod(i - base, nNow)).toFloat()
                }
                p.placeWithLayer(side, peek * PeekLevels, z) {
                    crateTransform(
                        rel = relOf(i, position(), nNow),
                        n = nNow,
                        riffle = riffle(),
                        sleeve = s.toFloat(),
                        travel = (s + side).toFloat(),
                        peek = peek.toFloat(),
                        lift = lift(),
                        tilt = tilt(),
                        // The sleeve that has left for the playlist sheet leaves its place empty.
                        hidden = hiddenId()?.let { it == sleeves.getOrNull(i)?.id } == true
                    )
                }
            }
        }
    }
}

/** A sleeve: the print, a shop tag saying why it is here, and the obi band that carries its name and the play key. */
@Composable
private fun SleeveFace(
    sleeve: CrateSleeve,
    isFront: Boolean,
    playingHere: Boolean,
    isPlaying: Boolean,
    isBuffering: Boolean,
    typeset: Boolean,
    typeProgress: () -> Float,
    shineProgress: () -> Float,
    dim: () -> Float,
    lift: () -> Float,
    tilt: () -> Offset,
    onKey: () -> Unit
) {
    val colors = LocalShabekiColors.current
    val shadowAlpha = if (colors.isDark) 0.075f else 0.055f
    val keyLabel = when {
        isBuffering -> "Loading"
        isPlaying -> "Pause"
        playingHere -> "Resume"
        else -> "Play"
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .then(if (isFront) Modifier else Modifier.clearAndSetSemantics { })
            .drawBehind {
                // Soft widening shadow tucked inside the 8dp shelf ledge at the bottom so it never leaks below it.
                // Four thin gradient strips just outside the edges: a stack of full-size rectangles would cost five
                // full fills per sleeve on a GPU-bound phone. The shadow deepens and widens a little while the
                // sleeve is lifted in a hand.
                val l = lift().coerceAtLeast(0f)
                val g = 2.4.dp.toPx() * (1f + 0.5f * l)
                val ink = Color.Black.copy(alpha = (shadowAlpha * 5f * (1f + 0.4f * l)).coerceAtMost(0.6f))
                val clear = Color.Black.copy(alpha = 0f)
                val lx = g * 4.2f
                val lt = g * 2.7f
                val lb = g * 3.3f
                val w = size.width
                val h = size.height
                drawRect(Brush.horizontalGradient(listOf(clear, ink), startX = -lx, endX = 0f), Offset(-lx, -lt), Size(lx, h + lt + lb))
                drawRect(Brush.horizontalGradient(listOf(ink, clear), startX = w, endX = w + lx), Offset(w, -lt), Size(lx, h + lt + lb))
                drawRect(Brush.verticalGradient(listOf(clear, ink), startY = -lt, endY = 0f), Offset(0f, -lt), Size(w, lt))
                drawRect(Brush.verticalGradient(listOf(ink, clear), startY = h, endY = h + lb), Offset(0f, h), Size(w, lb))
            }
    ) {
        // Static jacket face cached in an offscreen texture so flips/leans only transform the GPU texture.
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                .drawWithContent {
                    drawContent()
                    drawRect(Color.White.copy(alpha = 0.3f), Offset.Zero, Size(size.width, 1.dp.toPx()))
                }
        ) {
            SleeveArt(sleeve = sleeve, modifier = Modifier.fillMaxSize())
            SleeveLabel(
                sleeve = sleeve,
                typeset = typeset,
                typeProgress = typeProgress,
                isPlaying = isPlaying,
                isBuffering = isBuffering,
                keyLabel = keyLabel,
                onKey = onKey
            )
        }

        // Gloss on the front sleeve: a sheen sweeps across as it lands, and a soft light slides over the print as the
        // phone tilts. A layer of its own, so its redraw never touches the cached jacket underneath.
        if (isFront) {
            Canvas(modifier = Modifier.matchParentSize().graphicsLayer()) {
                val w = size.width
                val h = size.height
                val t = shineProgress()
                if (t < 0.999f) {
                    val cx = (t * 1.7f - 0.35f) * w
                    drawRect(
                        brush = Brush.linearGradient(
                            colors = listOf(Color.Transparent, Color.White.copy(alpha = 0.2f), Color.Transparent),
                            start = Offset(cx - w * 0.2f, 0f),
                            end = Offset(cx + w * 0.2f, h * 0.5f)
                        )
                    )
                }
                val k = tilt()
                val lean = smoothStep(max(abs(k.x), abs(k.y)) / 0.55f)
                if (lean > 0.01f) {
                    drawRect(
                        brush = Brush.radialGradient(
                            colors = listOf(Color.White.copy(alpha = 0.16f * lean), Color.Transparent),
                            center = Offset(w * (0.5f - k.x * 0.6f), h * (0.32f - k.y * 0.5f)),
                            radius = w * 0.85f
                        )
                    )
                }
            }
        }

        // Sleeves further back are dimmed a little, in a layer of their own so the dimming costs no redraw. Only the
        // top of a sleeve ever shows behind the front one, so the dim is a strip that fades out, not a full fill.
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .graphicsLayer { alpha = dim() }
                .background(Brush.verticalGradient(listOf(Color(0xFF1A1208), Color(0x001A1208))))
        )
    }
}

/** The printed face of a sleeve: a Country Edition picture, or a series print. Also what flies into the playlist sheet. */
@Composable
internal fun SleeveArt(sleeve: CrateSleeve, modifier: Modifier = Modifier) {
    val edition = sleeve.chart?.let { editionCoverRes(it.id) } ?: 0
    if (edition != 0) {
        Image(
            bitmap = rememberEditionArt(edition),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = modifier
        )
    } else {
        SeriesSleeveArt(
            spec = sleeve.art ?: SleeveArtSpec(SleeveMotif.BLOBS, 0, sleeve.id.hashCode() and 0x7fffffff),
            modifier = modifier
        )
    }
}

/** What is printed over a sleeve's picture: the shop tag, and the obi band with the name and the play key. */
@Composable
internal fun BoxScope.SleeveLabel(
    sleeve: CrateSleeve,
    typeset: Boolean,
    typeProgress: () -> Float,
    isPlaying: Boolean,
    isBuffering: Boolean,
    keyLabel: String,
    onKey: () -> Unit
) {
    val colors = LocalShabekiColors.current
    val typo = LocalShabekiTypography.current
    val obiInk = remember(sleeve.id) { obiInkFor(glowSeed(sleeve)) }

    ShopTag(
        text = sleeve.kicker,
        modifier = Modifier
            .align(Alignment.TopEnd)
            .padding(top = 14.dp, end = 12.dp)
    )

    ObiBand(
        ink = { obiInk },
        modifier = Modifier
            .align(Alignment.BottomCenter)
            .padding(bottom = 58.dp)
            .fillMaxWidth()
            .height(84.dp)
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(end = 12.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            SleeveTitle(title = sleeve.title, typeset = typeset, progress = typeProgress)
            Text(
                text = stylizeScriptText(sleeve.subline),
                style = typo.body.copy(fontSize = 13.sp, lineHeight = 16.sp, fontWeight = FontWeight.Medium)
                    .forScript(sleeve.subline),
                color = colors.onObi,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        ShabekiKey(
            onClick = onKey,
            modifier = Modifier
                .width(52.dp)
                .shabekiBufferingAura(isBuffering = isBuffering, color = colors.onObi, cornerRadius = 4.dp),
            minFaceHeight = 46.dp,
            contentPadding = PaddingValues(0.dp),
            onClickLabel = keyLabel
        ) {
            ShabekiPlayPauseIcon(
                isPlaying = isPlaying,
                isBuffering = isBuffering,
                tint = LocalContentColor.current,
                size = 20.dp,
                labelPrefix = "crateStagePlayMorph"
            )
        }
    }
}

/** The playlist's name in the obi. When a crate lifts in or jumps, the title settles cleanly without layout churn. */
@Composable
private fun SleeveTitle(title: String, typeset: Boolean, progress: () -> Float) {
    val colors = LocalShabekiColors.current
    val typo = LocalShabekiTypography.current
    val sizeSp = when {
        title.length <= 13 -> 28
        title.length <= 17 -> 24
        title.length <= 22 -> 21
        else -> 18
    }
    val style = typo.trackHeadline.copy(
        fontFamily = NewsreaderFamily,
        fontStyle = FontStyle.Italic,
        fontWeight = FontWeight.Normal,
        fontSize = sizeSp.sp,
        lineHeight = (sizeSp + 4).sp
    ).forScript(title, useSerif = true)
    Text(
        text = stylizeScriptText(title, useSerif = true),
        style = style,
        color = colors.onObi,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.graphicsLayer {
            if (!typeset) {
                translationY = 0f
                alpha = 1f
                return@graphicsLayer
            }
            val p = progress().coerceIn(0f, 1f)
            val eb = easeOutBack(p)
            transformOrigin = TransformOrigin(0f, 1f)
            translationY = -(1f - eb) * 10.dp.toPx()
            alpha = smoothStep(p * 2.2f)
        }
    )
}

/** A paper shop tag clipped to the sleeve's corner, typed with why the playlist was picked. */
@Composable
private fun ShopTag(text: String, modifier: Modifier = Modifier) {
    val typo = LocalShabekiTypography.current
    val parts = currentPartColors()
    Box(
        modifier = modifier
            .graphicsLayer {
                transformOrigin = TransformOrigin(1f, 0f)
                rotationZ = 2.4f
            }
            .drawBehind {
                val r = CornerRadius(2.dp.toPx())
                drawRoundRect(Color.Black.copy(alpha = 0.22f), Offset(1.dp.toPx(), 2.dp.toPx()), size, r)
                drawRoundRect(parts.keyTop, Offset.Zero, size, r)
                drawCircle(Color.Black.copy(alpha = 0.5f), 2.dp.toPx(), Offset(8.dp.toPx(), size.height / 2f))
                drawRect(parts.keyInk.copy(alpha = 0.18f), Offset(16.dp.toPx(), size.height - 1.dp.toPx()), Size(size.width - 22.dp.toPx(), 0.6.dp.toPx()))
            }
            .padding(start = 17.dp, end = 9.dp, top = 5.dp, bottom = 6.dp)
    ) {
        Text(
            text = text.uppercase(),
            style = typo.monoMicro.copy(fontSize = 8.5.sp, lineHeight = 11.sp, letterSpacing = 0.6.sp),
            color = parts.keyInk,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.widthIn(max = 124.dp)
        )
    }
}
