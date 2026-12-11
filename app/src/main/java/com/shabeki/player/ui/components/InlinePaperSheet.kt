package com.shabeki.player.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import com.shabeki.player.ui.theme.LocalShabekiColors
import com.shabeki.player.ui.theme.ShabekiMotion
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * Whether a sheet let go [offsetPx] below its resting place, moving at [velocityPx] pixels a second (down is
 * positive), is put away rather than set back. A fling decides it either way; a slow let go decides by how far down it
 * is. The distances are Material's own, so the sheet answers the hand as the one it replaces did.
 */
internal fun sheetShouldClose(
    offsetPx: Float,
    velocityPx: Float,
    distanceThresholdPx: Float,
    velocityThresholdPx: Float
): Boolean = when {
    velocityPx >= velocityThresholdPx -> true
    velocityPx <= -velocityThresholdPx -> false
    else -> offsetPx >= distanceThresholdPx
}

/** Where an [InlinePaperSheet] stands, and the means to move it. Hold one per sheet, so its owner can read it too. */
@Stable
class InlineSheetState {
    /** Pixels the sheet stands below the place it rests in. */
    var offsetPx by mutableFloatStateOf(0f)
        internal set

    /** The sheet's own height, once it has been laid out. */
    var heightPx by mutableFloatStateOf(0f)
        internal set

    /** False until the sheet has been laid out and put out of sight below the screen, ready to rise. */
    var placed by mutableStateOf(false)
        internal set

    /**
     * How far down the sheet's layer was last drawn, from the same step that moved it. Whoever reads a position
     * through that layer (the sleeve flying to the sheet's cover) takes this off again to find the place the cover
     * rests in, which does not depend on which frame the layer was last brought up to date in.
     */
    @Volatile
    internal var appliedPx = 0f

    private var job: Job? = null
    private var closing = false
    internal var scope: CoroutineScope? = null
    internal var reduceMotion = false
    internal var closeDistancePx = 0f
    internal var closeVelocityPx = 0f
    internal var onDismiss: () -> Unit = {}

    /** 0 while out of sight, 1 at rest. */
    val progress: Float get() = if (!placed || heightPx <= 0f) 0f else (1f - offsetPx / heightPx).coerceIn(0f, 1f)

    private fun run(target: Float, velocity: Float, spec: AnimationSpec<Float>, then: (() -> Unit)? = null) {
        job?.cancel()
        job = scope?.launch {
            animate(offsetPx, target, velocity, spec) { v, _ -> offsetPx = v }
            then?.invoke()
        }
    }

    /** Brings the sheet up to its resting place. */
    fun rise(velocity: Float = 0f, fromGesture: Boolean = false) {
        closing = false
        when {
            reduceMotion -> { job?.cancel(); offsetPx = 0f }
            fromGesture -> run(0f, velocity, spring(dampingRatio = 1f, stiffness = 520f, visibilityThreshold = 0.5f))
            else -> run(0f, 0f, tween(340, easing = ShabekiMotion.Emphasized))
        }
    }

    /** Sends the sheet back down, then tells its owner it is gone. */
    fun putAway(velocity: Float = 0f) {
        if (closing) return
        closing = true
        if (reduceMotion || heightPx <= 0f) {
            job?.cancel()
            onDismiss()
            return
        }
        val spec: AnimationSpec<Float> =
            if (velocity > closeVelocityPx) spring(dampingRatio = 1f, stiffness = 420f, visibilityThreshold = 1f)
            else tween(230, easing = FastOutLinearInEasing)
        run(heightPx, velocity, spec) { onDismiss() }
    }

    fun requestClose() = putAway()

    internal fun grab() {
        job?.cancel()
        closing = false
    }

    internal fun dragBy(dy: Float) {
        grab()
        offsetPx = (offsetPx + dy).coerceIn(0f, heightPx.coerceAtLeast(0f))
    }

    internal fun settle(velocity: Float) {
        if (sheetShouldClose(offsetPx, velocity, closeDistancePx, closeVelocityPx)) putAway(velocity)
        else rise(velocity, fromGesture = true)
    }
}

/**
 * A bottom sheet cut from the same paper as [PaperSheet], but standing in the window of the screen it covers instead
 * of in a window of its own. A new window costs this phone a long freeze at the tap (two calls to lay it out, its
 * buffers, a first frame of its own), and a thing flying between two windows has to be drawn in a third; here the
 * sheet is one more layer of the same picture, so it appears at once and anything may fly above it.
 *
 * It keeps what [PaperSheet] did for the hand: drag it down by the tab or the paper, pull it down from the top of a
 * list inside it, fling it away, tap the dimmed room or press back to put it away. It rests below the status bar and
 * takes the height of its content up to there. [onDismissRequest] is called once it is out of sight. Place it
 * where it should stand above everything else of the window, as the last of what that window draws.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun InlinePaperSheet(
    onDismissRequest: () -> Unit,
    state: InlineSheetState,
    modifier: Modifier = Modifier,
    containerColor: Color = LocalShabekiColors.current.surfaceContainerLow,
    contentColor: Color = LocalShabekiColors.current.onSurface,
    grain: Boolean = true,
    content: @Composable ColumnScope.() -> Unit
) {
    val parts = currentPartColors()
    val paperParts = partColorsFor(dark = containerColor.luminance() < 0.4f)
    val sheetInsets = BottomSheetDefaults.windowInsets
    val topInset = paperSheetTopInsetPx()
    val reduceMotion = rememberReduceMotion()
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val dismiss by rememberUpdatedState(onDismissRequest)
    SideEffect {
        state.scope = scope
        state.reduceMotion = reduceMotion
        state.closeDistancePx = with(density) { 56.dp.toPx() }
        state.closeVelocityPx = with(density) { 125.dp.toPx() }
        state.onDismiss = { dismiss() }
    }

    // Out of sight below the screen until it has been measured, then it rises.
    LaunchedEffect(state) {
        snapshotFlow { state.heightPx }.first { it > 0f }
        state.offsetPx = state.heightPx
        state.placed = true
        state.rise()
    }

    BackHandler { state.requestClose() }

    val connection = remember(state) {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                // Pulled part of the way down: bring it back up before the list underneath moves.
                if (available.y < 0f && state.offsetPx > 0f) {
                    val used = maxOf(available.y, -state.offsetPx)
                    state.dragBy(used)
                    return Offset(0f, used)
                }
                return Offset.Zero
            }

            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                // The list is at its top and the finger still goes down: the sheet goes with it.
                if (available.y > 0f && source == NestedScrollSource.UserInput) {
                    state.dragBy(available.y)
                    return Offset(0f, available.y)
                }
                return Offset.Zero
            }

            override suspend fun onPreFling(available: Velocity): Velocity {
                if (state.offsetPx > 0f && available.y < 0f) {
                    state.settle(available.y)
                    return available
                }
                return Velocity.Zero
            }

            override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
                if (state.offsetPx > 0f || available.y > 0f) {
                    state.settle(available.y)
                    return available
                }
                return Velocity.Zero
            }
        }
    }
    val dragState = rememberDraggableState { delta -> state.dragBy(delta) }

    Box(modifier.fillMaxSize()) {
        // The room dims as the sheet comes up; a tap on it puts the sheet away. The dim is one flat layer whose
        // transparency follows the sheet, so a frame of the rise does not repaint it.
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    alpha = state.progress
                    compositingStrategy = CompositingStrategy.ModulateAlpha
                }
                .background(parts.scrim)
                .semantics { onClick(label = "Close") { state.requestClose(); true } }
                .pointerInput(Unit) { detectTapGestures { state.requestClose() } }
        )
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                // Never taller than the room below the status bar.
                .layout { measurable, constraints ->
                    val cap = (constraints.maxHeight - topInset).coerceAtLeast(0)
                    val placeable = measurable.measure(constraints.copy(minHeight = 0, maxHeight = cap))
                    layout(placeable.width, placeable.height) { placeable.place(0, 0) }
                }
                .onSizeChanged { state.heightPx = it.height.toFloat() }
                .graphicsLayer {
                    val t = if (state.placed) state.offsetPx else size.height
                    state.appliedPx = t
                    translationY = t
                }
                .nestedScroll(connection)
                .draggable(
                    state = dragState,
                    orientation = Orientation.Vertical,
                    onDragStarted = { state.grab() },
                    onDragStopped = { velocity -> state.settle(velocity) }
                )
        ) {
            PaperSheetTab(paper = containerColor, shadow = parts.shadow)
            CompositionLocalProvider(
                LocalPartColors provides paperParts,
                LocalContentColor provides contentColor
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(containerColor)
                        .then(if (grain) Modifier.paperGrainBackground() else Modifier)
                        .windowInsetsPadding(sheetInsets.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal))
                ) {
                    content()
                }
            }
        }
    }
}
