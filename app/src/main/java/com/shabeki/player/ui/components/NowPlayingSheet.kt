package com.shabeki.player.ui.components

import android.os.Build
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
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import com.shabeki.player.data.model.Track
import com.shabeki.player.ui.theme.LocalShabekiColors
import com.shabeki.player.ui.theme.ShabekiMotion
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.sin
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.layout.Spacer
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.semantics.clearAndSetSemantics

/** Scale and dim applied to the room behind a fully open Now Playing sheet. */
private const val SHELL_SCALE_AT_FULL = 0.945f
private const val SHELL_ALPHA_AT_FULL = 0.78f

/** Corner radius the room behind the sheet rounds off to as it recedes, like a card sliding back. */
private val ShellCornerRadiusAtFull = 22.dp

/** How much the flying cover swells at the middle of its flight, and the extra shadow it throws. */
private const val HERO_LIFT_SCALE = 0.045f
private val HeroLiftElevation = 14.dp

/** Seconds of coasting added to the sheet's position on release, to judge where it was headed. */
private const val RELEASE_PROJECTION_SEC = 0.16f

/** Corner radius of the mini player's thumbnail, where the flying cover starts and lands. */
private val MiniArtCornerRadius = 6.dp

/** Corner radius of the sheet's top edge while it is partly open. */
private val SheetTopCornerRadius = 20.dp

/** Sheet progress by which the sheet has faded all the way in and is fully opaque. */
private const val SHEET_OPAQUE_AT = 0.22f

/**
 * The part of the room that is still on view while Now Playing covers it: from the top down to
 * [bottom], with the top corners rounded by [corner]. Clipping the room's layer to this lets the GPU
 * skip everything below the sheet's edge, and only the clip's numbers change from frame to frame.
 *
 * The bottom corners are rounded too, so [bottom] is set a corner's radius past the line it is
 * meant to stop at; that keeps the rounded-off bits underneath the sheet.
 */
internal data class RoomWindowShape(val bottom: Float, val corner: Float) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val b = bottom.coerceIn(0f, size.height)
        return if (corner > 0.5f) {
            Outline.Rounded(RoundRect(0f, 0f, size.width, b, CornerRadius(corner, corner)))
        } else {
            Outline.Rectangle(Rect(0f, 0f, size.width, b))
        }
    }
}

/**
 * The flying cover rides on the sheet, a little ahead of the slot the deck's own cover will fill, and
 * closes that gap as the sheet rises. By [HERO_LOCK_END] it sits exactly on the deck's cover, so the
 * hand-over (the flying cover fading out above an already opaque deck cover) cannot be seen, and it
 * is gone by [HERO_FADE_END].
 */
private const val HERO_LOCK_END = 0.88f
private const val HERO_FADE_END = 0.97f

/**
 * The mini player's obi band lifts off it over the first [OBI_LIFT_END] of the rise (the mini player's
 * title fades under it), and trails the cover by [OBI_LAG] on the way up, as a band would that the
 * sleeve pulls along. It lands on the deck's obi with the cover, at [HERO_LOCK_END].
 */
private const val OBI_LIFT_END = 0.1f
private const val OBI_LAG = 0.03f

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
    internal var haptic: HapticFeedback? = null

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

    /**
     * True while the sheet's content is composed and laid out. The first frames of a drag can be
     * spent building it; until it exists nothing about the room or the mini player should move,
     * or the mini player would fade away with nothing arriving in its place.
     */
    internal var sheetUp by mutableStateOf(false)

    /** The progress the room, the mini player and the flying cover are drawn at. */
    private val visualProgress: Float get() = if (sheetUp) clampedProgress else 0f

    /** Scale for the room behind the sheet at the current progress. */
    fun shellScale(): Float =
        if (reduceMotion) 1f else lerpFloat(1f, SHELL_SCALE_AT_FULL, visualProgress)

    /**
     * How strongly the room's own colour is painted over it as the sheet rises. That looks the
     * same as fading the room, without making the GPU copy a whole screen on every frame.
     */
    fun roomDimAlpha(): Float = (1f - SHELL_ALPHA_AT_FULL) * visualProgress

    /** True once the sheet fills the screen: the room behind it can't be seen, so it isn't drawn. */
    internal val coversRoom: Boolean get() = sheetUp && progress >= 0.999f

    /**
     * True while the sheet is up or on its way. The room behind it is then kept as one finished
     * picture, so each frame of the slide only moves, clips and fades that picture.
     */
    internal val roomLayered: Boolean get() = visualProgress > 0f

    /**
     * Screen y (0 at the top, [screenHeightPx] at the bottom) above which the room can still be
     * seen. Once the sheet is opaque it hides everything below its top edge, so anything the room
     * paints down there is wasted GPU work on every frame of the rise. It is [screenHeightPx]
     * (nothing hidden) until the sheet has faded all the way in.
     */
    fun roomVisibleBottomPx(screenHeightPx: Float, density: Density): Float {
        val p = visualProgress
        if (p < SHEET_OPAQUE_AT) return screenHeightPx
        // The sheet's rounded top corners let a little of the room show beside them.
        val corner = with(density) { SheetTopCornerRadius.toPx() } * (1f - p)
        return (collapsedOffsetPx() * (1f - p) + corner).coerceIn(0f, screenHeightPx)
    }

    /**
     * [roomVisibleBottomPx] expressed in the room's own coordinates. The room is drawn scaled
     * about its centre by [roomScale], so a position on the screen maps back through that scale.
     */
    fun roomWindowBottomPx(roomHeightPx: Float, roomScale: Float, density: Density): Float {
        val visible = roomVisibleBottomPx(roomHeightPx, density)
        if (visible >= roomHeightPx) return roomHeightPx
        val centre = roomHeightPx / 2f
        return (centre + (visible - centre) / roomScale.coerceAtLeast(0.01f)).coerceIn(0f, roomHeightPx)
    }

    /** Corner radius for the room behind the sheet: it rounds off as it recedes. */
    fun shellCornerRadius(): Dp =
        if (reduceMotion) 0.dp else ShellCornerRadiusAtFull * smoothStep(0f, 0.6f, visualProgress)

    /** Alpha for the mini player: it gives way quickly as the sheet rises out of it. */
    fun miniStripAlpha(): Float = 1f - smoothStep(0f, 0.25f, visualProgress)

    /**
     * 0 at both ends of the cover's flight and 1 at its middle: how far it has lifted off the
     * page. It is spent before the hand-over to the deck's own cover, so the two always match.
     */
    internal fun heroLift(): Float {
        if (reduceMotion) return 0f
        val t = (clampedProgress / HERO_LOCK_END).coerceIn(0f, 1f)
        return sin(PI.toFloat() * t)
    }

    /** 0 where the flying cover leaves the mini player, 1 once it has settled onto the deck's cover. */
    internal fun heroSettle(): Float = smoothStep(0f, HERO_LOCK_END, clampedProgress)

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
        if (!heroTargetReady) 1f else 1f - smoothStep(HERO_LOCK_END, HERO_FADE_END, clampedProgress)

    /**
     * Alpha of the deck's own cover while the flying cover is in the air. It stays out of sight until
     * the flying cover sits exactly on it, and is then opaque underneath, so the flying cover fading
     * out reveals the identical cover instead of dissolving into it (two covers cross-fading with
     * complementary alphas would dip to three quarters opacity halfway, and read as the cover
     * fading out).
     */
    internal fun heroDeckAlpha(): Float =
        if (heroTargetReady && clampedProgress >= HERO_LOCK_END) 1f else 0f

    /** Called by the deck's cover once its image is showing. */
    internal fun markHeroTargetReady() {
        heroTargetReady = true
    }

    private var deckTrackKey: Any? = Any()

    /**
     * Tells the sheet which track its deck shows. A deck kept built between opens still shows its
     * cover, so the flying cover can hand over to it at once; only a new track while it is parked
     * means its cover has to load, and report in, again.
     */
    internal fun noteDeckTrack(key: Any?) {
        if (key == deckTrackKey) return
        deckTrackKey = key
        if (progress <= 0f) heroTargetReady = false
    }

    /** Moves the sheet with the finger. Positive [deltaYPx] is downward. */
    fun dragBy(deltaYPx: Float) {
        val travel = collapsedOffsetPx()
        if (travel <= 0f) return
        settleJob?.cancel()
        settleJob = null
        isDragging = true
        // A deck that is already built (kept between opens) already shows its cover.
        if (progress <= 0f && deltaYPx < 0f && !sheetUp) heroTargetReady = false
        progress = (progress - deltaYPx / travel).coerceIn(0f, 1f)
    }

    /** Lets go of the sheet. It settles open or closed based on position and fling speed. */
    fun release(velocityYPxPerSec: Float) {
        if (!isDragging) return
        isDragging = false
        val travel = collapsedOffsetPx()
        // Judge by where the sheet was headed, not only where it is: a firm flick that has not
        // yet passed the middle still carries it across, and a slow drag back does not.
        val projected = if (travel > 0f) {
            progress - velocityYPxPerSec / travel * RELEASE_PROJECTION_SEC
        } else {
            progress
        }
        val target = when {
            velocityYPxPerSec < -flingThresholdPx -> 1f
            velocityYPxPerSec > flingThresholdPx -> 0f
            projected >= 0.5f -> 1f
            else -> 0f
        }
        velocity = if (travel > 0f) -velocityYPxPerSec / travel else 0f
        val wantsOpen = target >= 1f
        if (wantsOpen != expanded) {
            commitHaptic()
            if (wantsOpen) onOpen() else onClose()
        }
        animateTo(target)
    }

    /** A light tick at the moment a drag commits the sheet to opening or closing. */
    private fun commitHaptic() {
        val type = if (Build.VERSION.SDK_INT >= 30) {
            HapticFeedbackType.GestureThresholdActivate
        } else {
            HapticFeedbackType.TextHandleMove
        }
        haptic?.performHapticFeedback(type)
    }

    internal fun animateTo(target: Float) {
        settleJob?.cancel()
        val start = progress
        if (start == target) {
            velocity = 0f
            return
        }
        if (start <= 0f && target > 0f && !sheetUp) heroTargetReady = false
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

        val start = inRoomOnScreen(shell, mini)

        // The deck's cover rides on the sheet, so it moves with the sheet's slide. `slot` is where it
        // is right now; `slotAtRest` is where it would be with the sheet fully collapsed.
        val travel = collapsedOffsetPx()
        val rest = sheet.localBoundingBoxOf(target, clipBounds = false)
        val slot = rest.translate(0f, travel * (1f - p))
        val slotAtRest = rest.translate(0f, travel)

        // The flying cover is the slot plus an offset that starts out placing it exactly on the mini
        // player's cover and fades to nothing. It therefore rises at the speed of the sheet, which is
        // the speed of the finger, from the first pixel, and meets the deck's cover where it will land.
        val g = heroSettle()
        val keep = 1f - g
        return Rect(
            left = slot.left + (start.left - slotAtRest.left) * keep,
            top = slot.top + (start.top - slotAtRest.top) * keep,
            right = slot.right + (start.right - slotAtRest.right) * keep,
            bottom = slot.bottom + (start.bottom - slotAtRest.bottom) * keep
        )
    }

    /**
     * Where [part] of the room is drawn right now, in the room's own frame: the room shrinks around its
     * centre as the sheet rises over it.
     */
    private fun inRoomOnScreen(shell: LayoutCoordinates, part: LayoutCoordinates): Rect {
        val rest = shell.localBoundingBoxOf(part, clipBounds = false)
        val scale = shellScale()
        val center = Offset(shell.size.width / 2f, shell.size.height / 2f)
        return Rect(
            offset = center + (rest.topLeft - center) * scale,
            size = Size(rest.width * scale, rest.height * scale)
        )
    }

    // ---- The obi's flight -------------------------------------------------------------------

    /** The deck's obi, which the mini player's band grows into as the sheet rises. */
    internal var obiTargetCoords by mutableStateOf<LayoutCoordinates?>(null)

    /**
     * Whose obi [obiTargetCoords] is: the view shown last. The cover and lyrics views each have an obi,
     * and the one leaving after a change of view must not clear the one arriving.
     */
    internal var obiOwner by mutableStateOf<Any?>(null)

    /** True while the band is travelling between the mini player and the deck's obi. */
    internal val obiInFlight: Boolean
        get() {
            val p = progress
            return !reduceMotion &&
                !heroSuppressed &&
                obiTargetCoords != null &&
                miniStripCoords != null &&
                p > 0.001f && p < 0.999f
        }

    /** 0 where the band leaves the mini player, 1 once it sits on the deck's obi. */
    private fun obiSettle(): Float = smoothStep(OBI_LAG, HERO_LOCK_END, clampedProgress)

    /**
     * Alpha of the flying band. It comes up over the mini player's band quickly, so the mini player's
     * title fades under it rather than the two bands mixing, and goes as it lands on the deck's obi.
     */
    internal fun obiFlightAlpha(): Float {
        val p = clampedProgress
        return smoothStep(0f, OBI_LIFT_END, p) * (1f - smoothStep(HERO_LOCK_END, HERO_FADE_END, p))
    }

    /** Alpha of the deck's own obi while the band is in flight: hidden until the band sits on it. */
    internal fun obiDeckAlpha(): Float = if (clampedProgress >= HERO_LOCK_END) 1f else 0f

    /**
     * Where the flying band is right now, in the coordinates of the app's root box. Like the flying
     * cover it rides on the sheet, starting out exactly on the mini player's band, and the gap closes
     * as the sheet rises; on the way it takes the obi's width and depth.
     */
    internal fun currentObiRect(): Rect? {
        val shell = shellCoords?.takeIf { it.isAttached } ?: return null
        val sheet = sheetContentCoords?.takeIf { it.isAttached } ?: return null
        val band = miniStripCoords?.takeIf { it.isAttached } ?: return null
        val target = obiTargetCoords?.takeIf { it.isAttached } ?: return null
        val p = clampedProgress
        val start = inRoomOnScreen(shell, band)
        val travel = collapsedOffsetPx()
        val rest = sheet.localBoundingBoxOf(target, clipBounds = false)
        val slot = rest.translate(0f, travel * (1f - p))
        val slotAtRest = rest.translate(0f, travel)
        val keep = 1f - obiSettle()
        return Rect(
            left = slot.left + (start.left - slotAtRest.left) * keep,
            top = slot.top + (start.top - slotAtRest.top) * keep,
            right = slot.right + (start.right - slotAtRest.right) * keep,
            bottom = slot.bottom + (start.bottom - slotAtRest.bottom) * keep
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

/**
 * True while the Now Playing content is kept built but parked out of sight between opens (see
 * [NowPlayingSheetHost]). Anything inside it that runs on every frame (the record's spin, the
 * playhead clock, the tilt sensor) waits while it is parked, so a parked deck costs nothing.
 */
val LocalNowPlayingParked = compositionLocalOf { false }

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
    val haptic = LocalHapticFeedback.current
    val state = remember { NowPlayingSheetState(scope, if (expanded) 1f else 0f) }
    SideEffect {
        state.onOpen = onOpen
        state.onClose = onClose
        state.haptic = haptic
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
 * part of the move, and loses its rounded top corners as it reaches the top. While [parked] it
 * stays built for the next open but is moved off the screen: it draws nothing, takes no touches
 * and is hidden from accessibility services.
 */
@Composable
fun NowPlayingSheetHost(
    state: NowPlayingSheetState,
    nestedScrollEnabled: Boolean,
    modifier: Modifier = Modifier,
    parked: () -> Boolean = { false },
    content: @Composable () -> Unit
) {
    val isParked = parked()
    SideEffect { state.nestedScrollEnabled = nestedScrollEnabled }
    // Once the content is gone the room and the mini player go back to their resting look.
    DisposableEffect(state) {
        onDispose { state.sheetUp = false }
    }
    Box(
        modifier = modifier
            .fillMaxSize()
            .graphicsLayer {
                val p = state.progress.coerceIn(0f, 1f)
                translationY = if (isParked) size.height * 2f else state.collapsedOffsetPx() * (1f - p)
                alpha = if (isParked) 0f else smoothStep(0f, SHEET_OPAQUE_AT, p)
                // The fade-in is a short, early part of the rise. Fading each draw by itself looks
                // the same here and spares the GPU a full-screen offscreen pass on those frames.
                compositingStrategy = CompositingStrategy.ModulateAlpha
                // No clip here. The rounded top corners are painted by the deck's own backdrop (see
                // nowPlayingBackdrop): clipping the whole sheet would make the GPU clip everything
                // drawn inside it on every frame, and clipping through a rectangle with unequal
                // corners drew nothing at all on the test phone until it was switched off.
            }
            .then(if (isParked) Modifier.clearAndSetSemantics { } else Modifier)
            .nestedScroll(state.nestedScrollConnection)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .onGloballyPositioned {
                    state.sheetContentCoords = it
                    // The content has been built and laid out, so the room and mini player may start
                    // giving way to it.
                    state.sheetUp = true
                }
        ) {
            CompositionLocalProvider(
                LocalNowPlayingSheet provides state,
                LocalNowPlayingParked provides isParked
            ) {
                content()
            }
        }
    }
}

/**
 * Paints [brush] as the deck's backdrop. While the sheet is rising its top corners are rounded, so
 * it reads as a card sliding up out of the mini player, and they square off as it reaches the top.
 * Outside the Now Playing sheet it is a plain fill.
 */
@Composable
fun Modifier.nowPlayingBackdrop(brush: Brush): Modifier {
    val state = LocalNowPlayingSheet.current
    return this.drawBehind {
        val p = state?.progress?.coerceIn(0f, 1f) ?: 1f
        val r = SheetTopCornerRadius.toPx() * (1f - p)
        if (r < 0.5f) {
            drawRect(brush)
        } else {
            // Drawn taller than the sheet so only the top corners are rounded; the rest is off its end.
            drawRoundRect(
                brush = brush,
                size = Size(size.width, size.height + r),
                cornerRadius = CornerRadius(r, r)
            )
        }
    }
}

/**
 * As [nowPlayingBackdrop], with the brush made while drawing, so a backdrop whose colours move (the
 * lyric stage's, following the record's ink) redraws without recomposing.
 */
@Composable
fun Modifier.nowPlayingBackdrop(brush: () -> Brush): Modifier {
    val state = LocalNowPlayingSheet.current
    return this.drawBehind {
        val fill = brush()
        val p = state?.progress?.coerceIn(0f, 1f) ?: 1f
        val r = SheetTopCornerRadius.toPx() * (1f - p)
        if (r < 0.5f) {
            drawRect(fill)
        } else {
            drawRoundRect(
                brush = fill,
                size = Size(size.width, size.height + r),
                cornerRadius = CornerRadius(r, r)
            )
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
            alpha = if (state.heroOwner === owner && state.heroInFlight) state.heroDeckAlpha() else 1f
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
 * Rises and fades one row of the Now Playing deck in as the sheet opens, so the deck settles
 * into place row by row instead of arriving as one flat slab. [start] and [end] are the sheet
 * progress between which the row appears. It follows the sheet rather than a clock, so
 * dragging the sheet back down plays it exactly in reverse. Does nothing outside the sheet.
 */
@Composable
fun Modifier.nowPlayingReveal(start: Float, end: Float, rise: Dp = 14.dp): Modifier {
    val state = LocalNowPlayingSheet.current ?: return this
    return this.graphicsLayer {
        val t = if (state.reduceMotion) 1f else smoothStep(start, end, state.progress)
        alpha = t
        translationY = (1f - t) * rise.toPx()
        // Fading each draw on its own matches fading the row as a group for a fade this short,
        // and spares the GPU an offscreen copy of every row on every frame of the rise.
        compositingStrategy = CompositingStrategy.ModulateAlpha
    }
}

/**
 * Draws a part out from its middle as the sheet opens: between [start] and [end] of the sheet's
 * progress it widens from [fromScaleX] of its width and fades in. It follows the sheet, so closing
 * plays it back. Does nothing outside the sheet.
 */
@Composable
fun Modifier.nowPlayingGrow(start: Float, end: Float, fromScaleX: Float = 0.4f): Modifier {
    val state = LocalNowPlayingSheet.current ?: return this
    return this.graphicsLayer {
        val t = if (state.reduceMotion) 1f else smoothStep(start, end, state.progress)
        alpha = t
        scaleX = fromScaleX + (1f - fromScaleX) * t
        compositingStrategy = CompositingStrategy.ModulateAlpha
    }
}

/**
 * Marks the deck's obi, which the mini player's band flies up to become (see [NowPlayingObiOverlay]).
 * While the band is in the air the deck's own obi stays hidden; it shows, under the band, once the
 * band sits exactly on it. Does nothing outside the sheet.
 */
@Composable
fun Modifier.nowPlayingObiTarget(): Modifier {
    val state = LocalNowPlayingSheet.current ?: return this
    val owner = remember { Any() }
    DisposableEffect(state) {
        state.obiOwner = owner
        onDispose {
            if (state.obiOwner === owner) {
                state.obiOwner = null
                state.obiTargetCoords = null
            }
        }
    }
    return this
        .onGloballyPositioned { if (state.obiOwner === owner) state.obiTargetCoords = it }
        .graphicsLayer {
            alpha = if (state.obiOwner === owner && state.obiInFlight) state.obiDeckAlpha() else 1f
        }
}

/**
 * The mini player's obi band on its way to becoming the deck's obi. It lifts off the mini player as
 * the sheet starts to rise, takes the obi's shape on the way up and hands over to the deck's own obi
 * where the flying cover lands. Draw it above the sheet and below the flying cover.
 */
@Composable
fun NowPlayingObiOverlay(state: NowPlayingSheetState) {
    // Only recompose when the flight starts or ends; each frame's position is worked out while drawing.
    val inFlight by remember(state) { derivedStateOf { state.obiInFlight } }
    if (!inFlight) return
    val colors = LocalShabekiColors.current
    val ink = animateColorAsState(colors.obiInk, tween(480), label = "flyingObiInk")
    val rule = colors.onObi.copy(alpha = 0.4f)
    Spacer(
        modifier = Modifier
            .fillMaxSize()
            .drawBehind {
                val alpha = state.obiFlightAlpha()
                if (alpha <= 0.004f) return@drawBehind
                val rect = state.currentObiRect() ?: return@drawBehind
                drawObiBand(
                    ink = ink.value,
                    ruleColor = rule,
                    topLeft = rect.topLeft,
                    size = rect.size,
                    alpha = alpha
                )
            }
    )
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
                // Measured once, at the size of the deck's cover, and then moved and scaled by its
                // layer. The flight costs a handful of layer properties per frame and no layout or
                // redraw of the cover.
                val deck = state.heroTargetCoords?.takeIf { it.isAttached }?.size
                val width = (deck?.width ?: (constraints.maxWidth / 2)).coerceAtLeast(1)
                val height = (deck?.height ?: (constraints.maxWidth / 2)).coerceAtLeast(1)
                val placeable = measurable.measure(Constraints.fixed(width, height))
                layout(constraints.maxWidth, constraints.maxHeight) {
                    placeable.placeWithLayer(0, 0) {
                        val rect = state.currentHeroRect()
                        if (rect == null) {
                            alpha = 0f
                            return@placeWithLayer
                        }
                        // How far the cover has settled onto the deck's cover: its corners and
                        // shadow follow that, not the sheet, so they match at the hand-over.
                        val g = state.heroSettle()
                        // The cover lifts off the page on its way up: it swells a little and
                        // throws a deeper shadow at mid-flight, then settles flat to match the
                        // deck's own cover at hand-over.
                        val lift = state.heroLift()
                        val swell = 1f + HERO_LIFT_SCALE * lift
                        transformOrigin = TransformOrigin(0f, 0f)
                        val fitX = rect.width / width * swell
                        val fitY = rect.height / height * swell
                        scaleX = fitX
                        scaleY = fitY
                        translationX = rect.left - (swell - 1f) * rect.width / 2f
                        translationY = rect.top - (swell - 1f) * rect.height / 2f
                        // The corner is set in the layer's own units, so it is divided by the
                        // scale to land at the right size on screen.
                        val endRadius =
                            if (spec.circle) min(rect.width, rect.height) / 2f else spec.cornerRadius.toPx()
                        val onScreenRadius = lerpFloat(MiniArtCornerRadius.toPx(), endRadius, g) * swell
                        shape = RoundedCornerShape(onScreenRadius / ((fitX + fitY) / 2f).coerceAtLeast(0.01f))
                        clip = true
                        shadowElevation = spec.elevation.toPx() * g + HeroLiftElevation.toPx() * lift
                        alpha = state.heroAlpha()
                        // It fades out over an identical cover, so fading each draw by itself looks
                        // the same as fading it as one picture, without an offscreen copy per frame.
                        compositingStrategy = CompositingStrategy.ModulateAlpha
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
