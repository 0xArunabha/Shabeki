package com.shabeki.player.ui.components

import android.os.SystemClock
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layoutId
import androidx.compose.ui.semantics.clearAndSetSemantics
import com.shabeki.player.ui.theme.ShabekiMotion
import kotlinx.coroutines.delay
import androidx.activity.OnBackPressedDispatcher
import androidx.activity.OnBackPressedDispatcherOwner
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.compose.ui.unit.Constraints
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner

/**
 * True inside a screen that [KeptScreens] keeps built but is not showing, from the moment another
 * screen is chosen. Loops that only matter on screen (level meters, loaders) stop while it is true,
 * and the screen gives up keyboard focus. Back presses never reach it.
 */
val LocalScreenParked = compositionLocalOf { false }

/** How long a screen takes to come on, and to get out of the way. */
private const val ENTER_MS = 340
private const val EXIT_MS = 200

private class KeptScreenSlot(shown: Boolean) {
    /** 1 when fully on screen, 0 when out of sight. */
    val progress = Animatable(if (shown) 1f else 0f)
    val visible by derivedStateOf { progress.value > 0f }
    /** What the screen was last laid out at; it keeps that while another screen is showing. */
    var constraints: Constraints? = null
}

/**
 * While content moves it is drawn once into a layer of its own, and each frame then only slides and
 * fades that picture: this phone's GPU cannot redraw every card of two screens each frame at 90 Hz.
 * At rest it is drawn directly again, so scrolling never pays for a layer.
 */
private fun movingLayer(progress: Float): CompositingStrategy =
    if (progress > 0f && progress < 1f) CompositingStrategy.Offscreen else CompositingStrategy.Auto

/**
 * The shared horizontal move between screens. The screen coming on slides in a short way from the
 * side it lies on and fades up; the one leaving drifts half as far the other way, so the two seem to
 * sit at different depths, and fades out quickly.
 */
private fun GraphicsLayerScope.sharedAxisFrame(progress: Float, entering: Boolean, forward: Boolean) {
    val dir = if (forward) 1f else -1f
    if (entering) {
        translationX = (1f - progress) * dir * size.width * 0.08f
        alpha = ((progress - 0.1f) / 0.6f).coerceIn(0f, 1f)
    } else {
        translationX = -(1f - progress) * dir * size.width * 0.04f
        alpha = progress * progress
    }
    compositingStrategy = movingLayer(progress)
}

/**
 * Hosts the app's main screens and moves between them. A screen stays built after its first visit,
 * parked out of sight (laid out, so its lists stay ready, but neither placed nor drawn), so a move
 * never rebuilds a whole screen in its first frame and each screen keeps its scroll position.
 * Screens in [prewarm] are built ahead of time, one at a time, once nobody has touched the screen
 * for a moment and [prewarmAllowed] says it is a quiet time, so even the first move to them is
 * smooth. [forward] tells which way the latest move went.
 */
@Composable
fun <K : Any> KeptScreens(
    current: K,
    forward: () -> Boolean,
    modifier: Modifier = Modifier,
    prewarm: List<K> = emptyList(),
    prewarmAllowed: () -> Boolean = { true },
    /** A sheet stands over the room: what loops on the screen showing stops, as if it were parked, until it goes. */
    covered: Boolean = false,
    content: @Composable (K) -> Unit
) {
    val reduceMotion = rememberReduceMotion()
    val first = remember { current }
    val kept = remember { mutableStateListOf<K>(current) }
    val slots = remember { HashMap<Any, KeptScreenSlot>() }
    val keys = if (current in kept) kept.toList() else kept.toList() + current
    SideEffect { if (current !in kept) kept.add(current) }

    // Screens not showing get a back dispatcher nobody presses, so their Back handlers (a folder left
    // open, a search filter) never act behind the screen that is showing.
    val lifecycleOwner = LocalLifecycleOwner.current
    val realBack = LocalOnBackPressedDispatcherOwner.current
    val idleBack = remember(lifecycleOwner) {
        object : OnBackPressedDispatcherOwner {
            override val onBackPressedDispatcher = OnBackPressedDispatcher()
            override val lifecycle: Lifecycle get() = lifecycleOwner.lifecycle
        }
    }

    val lastTouch = remember { longArrayOf(SystemClock.uptimeMillis()) }
    val allowed by rememberUpdatedState(prewarmAllowed)
    LaunchedEffect(prewarm) {
        for (next in prewarm) {
            while (true) {
                delay(400)
                val idleMs = SystemClock.uptimeMillis() - lastTouch[0]
                val moving = slots.values.any { it.progress.isRunning }
                if (idleMs > 1500 && !moving && allowed()) break
            }
            if (next !in kept) kept.add(next)
            delay(1200)
        }
    }

    Layout(
        modifier = modifier.pointerInput(Unit) {
            // Only watches for touches (to keep prewarming out of the way); consumes nothing.
            awaitPointerEventScope {
                while (true) {
                    awaitPointerEvent(PointerEventPass.Initial)
                    lastTouch[0] = SystemClock.uptimeMillis()
                }
            }
        },
        content = {
            keys.forEach { screen ->
                key(screen) {
                    val slot = remember { KeptScreenSlot(shown = screen == first) }
                    slots[screen] = slot
                    val shown = screen == current
                    LaunchedEffect(shown) {
                        when {
                            reduceMotion -> slot.progress.snapTo(if (shown) 1f else 0f)
                            shown -> slot.progress.animateTo(1f, tween(ENTER_MS, easing = ShabekiMotion.Emphasized))
                            else -> slot.progress.animateTo(0f, tween(EXIT_MS, easing = FastOutLinearInEasing))
                        }
                    }
                    val parked = !shown
                    Box(
                        modifier = Modifier
                            .layoutId(screen)
                            .graphicsLayer { sharedAxisFrame(slot.progress.value, entering = shown, forward = forward()) }
                            .then(if (parked) Modifier.clearAndSetSemantics { } else Modifier)
                    ) {
                        CompositionLocalProvider(
                            LocalScreenParked provides (parked || covered),
                            LocalOnBackPressedDispatcherOwner provides (if (parked || realBack == null) idleBack else realBack)
                        ) {
                            content(screen)
                        }
                    }
                }
            }
        }
    ) { measurables, constraints ->
        val measured = measurables.map { measurable ->
            val id = measurable.layoutId
            val slot = slots[id]
            // Only the screen showing follows the room's size. One on its way out or out of sight
            // keeps the size it had, so a change around it (the masthead folding away, the keyboard,
            // the mini player) does not lay it out again every frame; it catches up when next shown.
            val held = slot?.constraints
            val given = if (id == current || held == null) constraints else held
            slot?.constraints = given
            Triple(id, measurable.measure(given), id == current || slot?.visible == true)
        }
        val width = if (constraints.hasBoundedWidth) constraints.maxWidth else measured.maxOfOrNull { it.second.width } ?: 0
        val height = if (constraints.hasBoundedHeight) constraints.maxHeight else measured.maxOfOrNull { it.second.height } ?: 0
        layout(width, height) {
            measured.forEach { (id, placeable, onScreen) ->
                if (onScreen) placeable.place(0, 0, zIndex = if (id == current) 1f else 0f)
            }
        }
    }
}

/**
 * The same shared horizontal move for content swapped by an AnimatedContent, whose transitionSpec
 * should be `EnterTransition.None togetherWith ExitTransition.None` so this modifier alone moves and
 * fades the two.
 */
@Composable
fun AnimatedVisibilityScope.sharedAxisMotion(forward: () -> Boolean): Modifier {
    val reduceMotion = rememberReduceMotion()
    val progress by transition.animateFloat(
        transitionSpec = {
            when {
                reduceMotion -> tween(0)
                targetState == EnterExitState.Visible -> tween(ENTER_MS, easing = ShabekiMotion.Emphasized)
                else -> tween(EXIT_MS, easing = FastOutLinearInEasing)
            }
        },
        label = "sharedAxisMotion"
    ) { if (it == EnterExitState.Visible) 1f else 0f }
    val entering = transition.targetState == EnterExitState.Visible
    return Modifier.graphicsLayer { sharedAxisFrame(progress, entering, forward()) }
}

/**
 * For a full-screen overlay shown by an AnimatedVisibility whose enter is `EnterTransition.None` and
 * exit `ExitTransition.None`: it rises a short way into place as it fades up, and sinks back as it
 * fades on the way out.
 */
@Composable
fun AnimatedVisibilityScope.overlayRiseMotion(): Modifier {
    val reduceMotion = rememberReduceMotion()
    val progress by transition.animateFloat(
        transitionSpec = {
            when {
                reduceMotion -> tween(0)
                targetState == EnterExitState.Visible -> tween(380, easing = ShabekiMotion.Emphasized)
                else -> tween(EXIT_MS, easing = FastOutLinearInEasing)
            }
        },
        label = "overlayRiseMotion"
    ) { if (it == EnterExitState.Visible) 1f else 0f }
    return Modifier.graphicsLayer {
        translationY = (1f - progress) * size.height * 0.14f
        alpha = (progress / 0.7f).coerceIn(0f, 1f)
        compositingStrategy = movingLayer(progress)
    }
}
