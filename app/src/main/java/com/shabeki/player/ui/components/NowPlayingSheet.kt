package com.shabeki.player.ui.components

import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import com.shabeki.player.data.model.Track
import com.shabeki.player.ui.theme.LocalShabekiColors
import com.shabeki.player.ui.theme.ShabekiMotion
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.roundToInt

/** Scale and dim applied to the room behind a fully open Now Playing sheet. */
private const val SHELL_SCALE_AT_FULL = 0.945f
private const val SHELL_ALPHA_AT_FULL = 0.78f

/** Corner radius of the mini player's thumbnail, where the flying cover starts and lands. */
private val MiniArtCornerRadius = 6.dp

/** Corner radius of the sheet's top edge while it is partly open. */
private val SheetTopCornerRadius = 20.dp

/** Where the flying cover hands over to the real one: it fades out across this progress window. */
private const val HERO_HANDOFF_START = 0.82f

/** Longest the flying cover waits on the open deck for the deck's own cover to load. */
private const val HERO_LANDING_TIMEOUT_MS = 700L

/** How the cover on the Now Playing deck wants the flying cover to land. */
data class NowPlayingHeroSpec(
    val cornerRadius: Dp,
    val targetSizePx: Int,
    val circle: Boolean = false,
    val elevation: Dp = 0.dp
)

/**
 * Drives the Now Playing sheet from a single progress value: 0 shows only the mini player,
 * 1 fills the screen. Fingers move that value directly, and letting go hands it to a spring
 * that keeps the speed of the fling, so the sheet can be grabbed and reversed at any point.
 *
 * The view model's `isPlatterExpanded` stays the source of truth for whether the sheet is
 * open: the sheet follows it, and a drag that settles on the other side asks it to change.
 */
@Stable
class NowPlayingSheetState internal constructor(
    private val scope: CoroutineScope,
    initialProgress: Float
) {
    /** 0 = collapsed into the mini player, 1 = fully open. */
    var progress by mutableFloatStateOf(initialProgress)
        private set

    var isDragging by mutableStateOf(false)
        private set

    internal var expanded = initialProgress >= 1f
    internal var reduceMotion by mutableStateOf(false)
    internal var heroSuppressed by mutableStateOf(false)
    internal var nestedScrollEnabled by mutableStateOf(true)
    internal var containerHeightPx by mutableFloatStateOf(0f)
    internal var flingThresholdPx = 1000f
    internal var onOpen: () -> Unit = {}
    internal var onClose: () -> Unit = {}

    private var settleJob: Job? = null
    private var velocity = 0f

    // Layout handles used to fly the cover between the mini player and the deck.
    internal var shellCoords: LayoutCoordinates? = null
    internal var sheetContentCoords: LayoutCoordinates? = null
    internal var miniStripCoords: LayoutCoordinates? = null
    internal var miniArtCoords by mutableStateOf<LayoutCoordinates?>(null)
    internal var heroTargetCoords by mutableStateOf<LayoutCoordinates?>(null)
    internal var heroSpec by mutableStateOf<NowPlayingHeroSpec?>(null)
    internal var heroOwner by mutableStateOf<Any?>(null)

    /**
     * Whether the deck's cover has its image. A fast open can reach the deck before that
     * image loads; until it does, the flying cover stays on top instead of fading into the
     * deck's placeholder. Reset each time the sheet starts opening from closed.
     */
    internal var heroTargetReady by mutableStateOf(true)

    private val clampedProgress: Float get() = progress.coerceIn(0f, 1f)

    /** Vertical distance between the sheet's open and collapsed positions. */
    internal fun collapsedOffsetPx(): Float {
        val shell = shellCoords?.takeIf { it.isAttached }
        val strip = miniStripCoords?.takeIf { it.isAttached }
        if (shell != null && strip != null) {
            val top = shell.localPositionOf(strip, Offset.Zero).y
            if (top > 0f) return top
        }
        return containerHeightPx
    }

    /** Scale for the room behind the sheet at the current progress. */
    fun shellScale(): Float =
        if (reduceMotion) 1f else lerpFloat(1f, SHELL_SCALE_AT_FULL, clampedProgress)

    /** Alpha for the room behind the sheet at the current progress. */
    fun shellAlpha(): Float = lerpFloat(1f, SHELL_ALPHA_AT_FULL, clampedProgress)

    /** Alpha for the mini player: it gives way quickly as the sheet rises out of it. */
    fun miniStripAlpha(): Float = 1f - smoothStep(0f, 0.25f, clampedProgress)

    /** True while the cover is flying between the mini player and the deck. */
    internal val heroInFlight: Boolean
        get() {
            val p = progress
            return !reduceMotion &&
                !heroSuppressed &&
                heroSpec != null &&
                miniArtCoords != null &&
                heroTargetCoords != null &&
                p > 0.001f && (p < 0.999f || !heroTargetReady)
        }

    /**
     * Alpha of the flying cover: fully drawn in flight, fading into the real cover at the end.
     * It stays fully drawn while the deck's cover is still loading.
     */
    internal fun heroAlpha(): Float =
        if (!heroTargetReady) 1f else 1f - smoothStep(HERO_HANDOFF_START, 1f, clampedProgress)

    /** Called by the deck's cover once its image is showing. */
    internal fun markHeroTargetReady() {
        heroTargetReady = true
    }

    /** Moves the sheet with the finger. Positive [deltaYPx] is downward. */
    fun dragBy(deltaYPx: Float) {
        val travel = collapsedOffsetPx()
        if (travel <= 0f) return
        settleJob?.cancel()
        settleJob = null
        isDragging = true
        if (progress <= 0f && deltaYPx < 0f) heroTargetReady = false
        progress = (progress - deltaYPx / travel).coerceIn(0f, 1f)
    }

    /** Lets go of the sheet. It settles open or closed based on position and fling speed. */
    fun release(velocityYPxPerSec: Float) {
        if (!isDragging) return
        isDragging = false
        val travel = collapsedOffsetPx()
        val target = when {
            velocityYPxPerSec < -flingThresholdPx -> 1f
            velocityYPxPerSec > flingThresholdPx -> 0f
            progress >= 0.5f -> 1f
            else -> 0f
        }
        velocity = if (travel > 0f) -velocityYPxPerSec / travel else 0f
        val wantsOpen = target >= 1f
        if (wantsOpen != expanded) {
            if (wantsOpen) onOpen() else onClose()
        }
        animateTo(target)
    }

    internal fun animateTo(target: Float) {
        settleJob?.cancel()
        val start = progress
        if (start == target) {
            velocity = 0f
            return
        }
        if (start <= 0f && target > 0f) heroTargetReady = false
        val initialVelocity = velocity
        val spec = if (reduceMotion) {
            tween<Float>(durationMillis = 150, easing = ShabekiMotion.Standard)
        } else {
            ShabekiMotion.sheetSpring()
        }
        settleJob = scope.launch {
            animate(start, target, initialVelocity, spec) { value, v ->
                progress = value.coerceIn(0f, 1f)
                velocity = v
            }
            progress = target
            velocity = 0f
        }
    }

    /**
     * Lets scrolling content inside the sheet hand its leftover pull to the sheet: once the
     * content is at its top, pulling further down drags the sheet, and pushing back up
     * restores the sheet before the content scrolls again.
     */
    internal val nestedScrollConnection = object : NestedScrollConnection {
        override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
            if (!nestedScrollEnabled || source != NestedScrollSource.UserInput) return Offset.Zero
            if (available.y < 0f && isDragging && progress < 1f) {
                return Offset(0f, consumeDrag(available.y))
            }
            return Offset.Zero
        }

        override fun onPostScroll(
            consumed: Offset,
            available: Offset,
            source: NestedScrollSource
        ): Offset {
            if (!nestedScrollEnabled || source != NestedScrollSource.UserInput) return Offset.Zero
            if (available.y > 0f && expanded) {
                return Offset(0f, consumeDrag(available.y))
            }
            return Offset.Zero
        }

        override suspend fun onPreFling(available: Velocity): Velocity {
            if (!isDragging) return Velocity.Zero
            release(available.y)
            return available
        }
    }

    private fun consumeDrag(deltaY: Float): Float {
        val travel = collapsedOffsetPx()
        if (travel <= 0f) return 0f
        val before = progress
        dragBy(deltaY)
        return (before - progress) * travel
    }

    /** Where the flying cover sits right now, in the coordinates of the app's root box. */
    internal fun currentHeroRect(): Rect? {
        val shell = shellCoords?.takeIf { it.isAttached } ?: return null
        val sheet = sheetContentCoords?.takeIf { it.isAttached } ?: return null
        val mini = miniArtCoords?.takeIf { it.isAttached } ?: return null
        val target = heroTargetCoords?.takeIf { it.isAttached } ?: return null
        val p = clampedProgress

        // The mini player lives in the room behind the sheet, which shrinks around its centre.
        val miniRest = shell.localBoundingBoxOf(mini, clipBounds = false)
        val scale = shellScale()
        val center = Offset(shell.size.width / 2f, shell.size.height / 2f)
        val start = Rect(
            offset = center + (miniRest.topLeft - center) * scale,
            size = Size(miniRest.width * scale, miniRest.height * scale)
        )

        // The deck's cover rides on the sheet, so it moves with the sheet's slide.
        val end = sheet.localBoundingBoxOf(target, clipBounds = false)
            .translate(0f, collapsedOffsetPx() * (1f - p))

        return Rect(
            left = lerpFloat(start.left, end.left, p),
            top = lerpFloat(start.top, end.top, p),
            right = lerpFloat(start.right, end.right, p),
            bottom = lerpFloat(start.bottom, end.bottom, p)
        )
    }

    internal fun registerHeroTarget(owner: Any, spec: NowPlayingHeroSpec) {
        heroOwner = owner
        heroSpec = spec
    }

    internal fun unregisterHeroTarget(owner: Any) {
        if (heroOwner === owner) {
            heroOwner = null
            heroSpec = null
            heroTargetCoords = null
        }
    }
}

/**
 * The sheet state for content inside the Now Playing sheet. It is null everywhere else,
 * so shared components (like the lyrics view on the Lyrics stage) stay unaffected.
 */
val LocalNowPlayingSheet = staticCompositionLocalOf<NowPlayingSheetState?> { null }

@Composable
fun rememberNowPlayingSheetState(
    expanded: Boolean,
    heroSuppressed: Boolean,
    onOpen: () -> Unit,
    onClose: () -> Unit
): NowPlayingSheetState {
    val scope = rememberCoroutineScope()
    val reduceMotion = rememberReduceMotion()
    val density = LocalDensity.current
    val state = remember { NowPlayingSheetState(scope, if (expanded) 1f else 0f) }
    SideEffect {
        state.onOpen = onOpen
        state.onClose = onClose
        state.reduceMotion = reduceMotion
        state.heroSuppressed = heroSuppressed
        state.flingThresholdPx = with(density) { 600.dp.toPx() }
    }
    LaunchedEffect(expanded) {
        state.expanded = expanded
        if (!state.isDragging) {
            state.animateTo(if (expanded) 1f else 0f)
        }
    }
    return state
}

/**
 * Hosts the Now Playing screen. It slides up out of the mini player, fades in over the first
 * part of the move, and loses its rounded top corners as it reaches the top.
 */
@Composable
fun NowPlayingSheetHost(
    state: NowPlayingSheetState,
    nestedScrollEnabled: Boolean,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    SideEffect { state.nestedScrollEnabled = nestedScrollEnabled }
    Box(
        modifier = modifier
            .fillMaxSize()
            .graphicsLayer {
                val p = state.progress.coerceIn(0f, 1f)
                translationY = state.collapsedOffsetPx() * (1f - p)
                alpha = smoothStep(0f, 0.22f, p)
                if (p < 1f) {
                    val corner = SheetTopCornerRadius.toPx() * (1f - p)
                    shape = RoundedCornerShape(topStart = corner, topEnd = corner)
                    clip = true
                } else {
                    clip = false
                }
            }
            .nestedScroll(state.nestedScrollConnection)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .onGloballyPositioned { state.sheetContentCoords = it }
        ) {
            CompositionLocalProvider(LocalNowPlayingSheet provides state) {
                content()
            }
        }
    }
}

/** Records the app's root size, which the sheet uses when there is no mini player to rise from. */
fun Modifier.nowPlayingSheetContainer(state: NowPlayingSheetState): Modifier =
    this.onSizeChanged { state.containerHeightPx = it.height.toFloat() }

/** Marks the room behind the sheet. Place it after the room's scale layer. */
fun Modifier.nowPlayingShell(state: NowPlayingSheetState): Modifier =
    this.onGloballyPositioned { state.shellCoords = it }

/** Marks the mini player strip, so the sheet knows where to rise from. */
@Composable
fun Modifier.nowPlayingMiniStrip(state: NowPlayingSheetState?): Modifier {
    if (state == null) return this
    DisposableEffect(state) {
        onDispose { state.miniStripCoords = null }
    }
    return this.onGloballyPositioned { state.miniStripCoords = it }
}

/** Marks the mini player's cover, where the flying cover starts and lands. */
@Composable
fun Modifier.nowPlayingHeroSource(state: NowPlayingSheetState?): Modifier {
    if (state == null) return this
    DisposableEffect(state) {
        onDispose { state.miniArtCoords = null }
    }
    return this
        .onGloballyPositioned { state.miniArtCoords = it }
        .graphicsLayer { alpha = if (state.heroInFlight) 0f else 1f }
}

/**
 * Marks the cover on the Now Playing deck that the flying cover lands on. Does nothing
 * outside the Now Playing sheet.
 */
@Composable
fun Modifier.nowPlayingHeroTarget(
    cornerRadius: Dp,
    targetSizePx: Int,
    circle: Boolean = false,
    elevation: Dp = 0.dp
): Modifier {
    val state = LocalNowPlayingSheet.current ?: return this
    val owner = remember { Any() }
    val spec = remember(cornerRadius, targetSizePx, circle, elevation) {
        NowPlayingHeroSpec(cornerRadius, targetSizePx, circle, elevation)
    }
    DisposableEffect(state, spec) {
        state.registerHeroTarget(owner, spec)
        onDispose { state.unregisterHeroTarget(owner) }
    }
    return this
        .onGloballyPositioned { if (state.heroOwner === owner) state.heroTargetCoords = it }
        .graphicsLayer {
            alpha = if (state.heroOwner === owner && state.heroInFlight) 1f - state.heroAlpha() else 1f
        }
}

/**
 * Pass to the deck cover's `TrackCoverImage(onImageReady = ...)`, so the flying cover knows
 * when it can hand over. Null outside the Now Playing sheet.
 */
@Composable
fun rememberNowPlayingHeroImageReady(): (() -> Unit)? {
    val state = LocalNowPlayingSheet.current ?: return null
    return remember(state) { { state.markHeroTargetReady() } }
}

/**
 * Lets a non-scrolling area inside the sheet (like the lyrics deck's cover) be pulled down
 * to close it. Does nothing outside the Now Playing sheet.
 */
@Composable
fun Modifier.nowPlayingSheetDrag(): Modifier {
    val state = LocalNowPlayingSheet.current ?: return this
    val draggableState = rememberDraggableState { delta -> state.dragBy(delta) }
    return this.draggable(
        state = draggableState,
        orientation = Orientation.Vertical,
        onDragStopped = { velocity -> state.release(velocity) }
    )
}

/**
 * The cover that flies between the mini player and the deck. Draw it above the sheet.
 * It only exists while the sheet is between its two resting positions.
 */
@Composable
fun NowPlayingHeroOverlay(
    state: NowPlayingSheetState,
    track: Track?,
    resolveCoverResId: (String?) -> Int
) {
    // Only recompose when the flight starts or ends; the per-frame movement happens in layout.
    val inFlight by remember(state) { derivedStateOf { state.heroInFlight } }
    if (track == null || !inFlight) return
    val spec = state.heroSpec ?: return

    // Don't wait forever on a deck cover that never reports in.
    val awaitingLanding by remember(state) {
        derivedStateOf { state.progress >= 0.999f && !state.heroTargetReady }
    }
    LaunchedEffect(awaitingLanding) {
        if (awaitingLanding) {
            delay(HERO_LANDING_TIMEOUT_MS)
            state.markHeroTargetReady()
        }
    }

    val colors = LocalShabekiColors.current
    Box(
        modifier = Modifier
            .fillMaxSize()
            .layout { measurable, constraints ->
                val rect = state.currentHeroRect()
                val width = (rect?.width ?: 0f).roundToInt().coerceAtLeast(1)
                val height = (rect?.height ?: 0f).roundToInt().coerceAtLeast(1)
                val placeable = measurable.measure(Constraints.fixed(width, height))
                layout(constraints.maxWidth, constraints.maxHeight) {
                    if (rect == null) return@layout
                    val x = rect.left.roundToInt()
                    val y = rect.top.roundToInt()
                    placeable.placeWithLayer(x, y) {
                        translationX = rect.left - x
                        translationY = rect.top - y
                        val p = state.progress.coerceIn(0f, 1f)
                        val endRadius = if (spec.circle) min(width, height) / 2f else spec.cornerRadius.toPx()
                        val radius = lerpFloat(MiniArtCornerRadius.toPx(), endRadius, p)
                        shape = RoundedCornerShape(radius)
                        clip = true
                        shadowElevation = spec.elevation.toPx() * p
                        alpha = state.heroAlpha()
                    }
                }
            }
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(colors.surfaceContainerHigh)
        ) {
            // The small cover is already cached by the mini player, so it shows at once.
            TrackCoverImage(
                track = track,
                resolveCoverResId = resolveCoverResId,
                contentDescription = null,
                targetSizePx = 160
            )
            // The sharp cover matches the deck's request, so it comes from the same cache entry.
            TrackCoverImage(
                track = track,
                resolveCoverResId = resolveCoverResId,
                contentDescription = null,
                targetSizePx = spec.targetSizePx,
                showPlaceholder = false
            )
        }
    }
}

internal fun lerpFloat(start: Float, stop: Float, fraction: Float): Float =
    start + (stop - start) * fraction

internal fun smoothStep(edge0: Float, edge1: Float, x: Float): Float {
    if (abs(edge1 - edge0) < 1e-6f) return if (x < edge0) 0f else 1f
    val t = ((x - edge0) / (edge1 - edge0)).coerceIn(0f, 1f)
    return t * t * (3f - 2f * t)
}
