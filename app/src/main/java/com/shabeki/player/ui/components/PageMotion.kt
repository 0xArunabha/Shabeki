package com.shabeki.player.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.MeasureResult
import androidx.compose.ui.layout.MeasureScope
import androidx.compose.ui.node.LayoutModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.platform.InspectorInfo
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import com.shabeki.player.ui.theme.ShabekiMotion

/*
 * Motion shared by the app's pages: blocks that settle in one after another as a page opens, the
 * move between tabs, and row keys that let a list glide when a row goes or moves.
 */

/** Time between one block of a page starting to settle and the next. */
private const val ENTRANCE_STEP_MS = 40

/** Time one block takes to settle. */
private const val ENTRANCE_BLOCK_MS = 420

/** Blocks past this one settle together with it, so a long page is not kept waiting. */
internal const val ENTRANCE_LAST_ORDER = 8

internal const val ENTRANCE_TOTAL_MS = ENTRANCE_LAST_ORDER * ENTRANCE_STEP_MS + ENTRANCE_BLOCK_MS

/** How far block number [order] has settled, 0 to 1, [elapsedMs] after its page opened. */
internal fun pageEntranceProgress(elapsedMs: Float, order: Int): Float {
    val startMs = order.coerceIn(0, ENTRANCE_LAST_ORDER) * ENTRANCE_STEP_MS
    val linear = ((elapsedMs - startMs) / ENTRANCE_BLOCK_MS).coerceIn(0f, 1f)
    return ShabekiMotion.Emphasized.transform(linear)
}

/**
 * The opening of one page. A single clock moves every block on it, and once it has run out
 * ([playing] is false) blocks are drawn directly: rows met later by scrolling are simply there, and
 * a page at rest pays for no layers.
 */
@Stable
class PageEntrance internal constructor(playing: Boolean) {
    private val clock = Animatable(0f)

    internal var playing by mutableStateOf(playing)
        private set

    internal suspend fun play() {
        if (!playing) return
        clock.animateTo(ENTRANCE_TOTAL_MS.toFloat(), tween(ENTRANCE_TOTAL_MS, easing = LinearEasing))
        playing = false
    }

    internal fun progress(order: Int): Float = pageEntranceProgress(clock.value, order)
}

/** Plays once, when the page is first shown. With system animations off everything is simply there. */
@Composable
fun rememberPageEntrance(): PageEntrance {
    val reduceMotion = rememberReduceMotion()
    val entrance = remember { PageEntrance(playing = !reduceMotion) }
    LaunchedEffect(entrance) { entrance.play() }
    return entrance
}

/** Lifts and fades this block into place as its page opens, after the blocks with a lower [order]. */
fun Modifier.pageEntrance(entrance: PageEntrance, order: Int): Modifier =
    this then PageEntranceElement(entrance, order)

private data class PageEntranceElement(
    val entrance: PageEntrance,
    val order: Int
) : ModifierNodeElement<PageEntranceNode>() {
    override fun create() = PageEntranceNode(entrance, order)

    override fun update(node: PageEntranceNode) {
        node.entrance = entrance
        node.order = order
    }

    override fun InspectorInfo.inspectableProperties() {
        name = "pageEntrance"
        properties["order"] = order
    }
}

private class PageEntranceNode(
    var entrance: PageEntrance,
    var order: Int
) : Modifier.Node(), LayoutModifierNode {

    override fun MeasureScope.measure(
        measurable: Measurable,
        constraints: Constraints
    ): MeasureResult {
        val placeable = measurable.measure(constraints)
        val risePx = 16.dp.toPx()
        return layout(placeable.width, placeable.height) {
            if (entrance.playing) {
                placeable.placeWithLayer(0, 0) {
                    val settled = entrance.progress(order)
                    alpha = settled
                    translationY = (1f - settled) * risePx
                }
            } else {
                placeable.place(0, 0)
            }
        }
    }
}

/**
 * Swaps what a set of tabs shows with the sideways move used between the app's screens: the new
 * content comes from the side its tab lies on. [forward] tells which way the latest change went, see
 * [rememberForward]. The outgoing content keeps the [targetState] it was showing.
 */
@Composable
fun <T> SharedAxisSwap(
    targetState: T,
    forward: () -> Boolean,
    label: String,
    modifier: Modifier = Modifier,
    contentKey: (T) -> Any? = { it },
    content: @Composable (T) -> Unit
) {
    AnimatedContent(
        targetState = targetState,
        modifier = modifier,
        transitionSpec = { EnterTransition.None togetherWith ExitTransition.None },
        contentKey = contentKey,
        label = label
    ) { state ->
        Box(modifier = sharedAxisMotion(forward)) { content(state) }
    }
}

/** Swaps two things that share one spot: the old one fades away first, then the new one fades up. */
@Composable
fun <T> FadeSwap(
    targetState: T,
    label: String,
    modifier: Modifier = Modifier,
    contentKey: (T) -> Any? = { it },
    content: @Composable (T) -> Unit
) {
    AnimatedContent(
        targetState = targetState,
        modifier = modifier,
        transitionSpec = {
            fadeIn(tween(ShabekiMotion.Duration.SETTLE, delayMillis = 80)) togetherWith
                fadeOut(tween(ShabekiMotion.Duration.QUICK)) using SizeTransform(clip = false)
        },
        contentKey = contentKey,
        label = label
    ) { state -> content(state) }
}

private class LatestMove<T>(var position: T) {
    var forward = true
    val read: () -> Boolean = { forward }
}

/** Whether [position] last changed to a later one, as the `forward` that [SharedAxisSwap] asks for. */
@Composable
fun <T : Comparable<T>> rememberForward(position: T): () -> Boolean {
    val move = remember { LatestMove(position) }
    if (position != move.position) {
        move.forward = position > move.position
        move.position = position
    }
    return move.read
}

/**
 * Lets this row glide when rows around it go, come or move. A row that goes fades out quickly, before
 * the rows closing the gap slide over it, so their words are never read through each other. The row
 * needs a key that stays its own, see [stableRowKeys].
 */
fun LazyItemScope.glidingRow(): Modifier = Modifier.animateItem(
    fadeInSpec = tween(ShabekiMotion.Duration.SETTLE, delayMillis = 60),
    placementSpec = tween(ShabekiMotion.Duration.UNHURRIED, easing = ShabekiMotion.Emphasized),
    fadeOutSpec = tween(ShabekiMotion.Duration.QUICK)
)

/**
 * List keys for rows known by [ids]. A row keeps its key when rows around it go, come or move, which
 * is what lets the list glide instead of rebuilding every row below the change. An id that appears
 * more than once is numbered, because a list may not hold the same key twice.
 */
internal fun stableRowKeys(prefix: String, ids: List<String>): List<String> {
    val seen = HashMap<String, Int>()
    return ids.map { id ->
        val nth = seen.getOrElse(id) { 0 }
        seen[id] = nth + 1
        "$prefix$id#$nth"
    }
}
