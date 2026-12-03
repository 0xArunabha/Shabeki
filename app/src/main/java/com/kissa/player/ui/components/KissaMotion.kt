package com.kissa.player.ui.components

import android.provider.Settings
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEvent
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.MeasureResult
import androidx.compose.ui.layout.MeasureScope
import androidx.compose.ui.node.CompositionLocalConsumerModifierNode
import androidx.compose.ui.node.LayoutModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.PointerInputModifierNode
import androidx.compose.ui.node.currentValueOf
import androidx.compose.ui.platform.InspectorInfo
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.kissa.player.ui.theme.LocalKissaColors
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

@Volatile
private var cachedReduceMotionPref: Boolean? = null

/** Checks OS animator scale once per process so staggered entrances and shimmer stay IPC-free. */
@Composable
fun rememberReduceMotion(): Boolean {
    cachedReduceMotionPref?.let { return it }
    val appContext = LocalContext.current.applicationContext
    return remember(appContext) {
        val resolved = runCatching {
            Settings.Global.getFloat(
                appContext.contentResolver,
                Settings.Global.ANIMATOR_DURATION_SCALE,
                1f
            ) == 0f
        }.getOrDefault(false)
        cachedReduceMotionPref = resolved
        resolved
    }
}

/**
 * Tactile 90ms press compress modifier (to 97% with optional haptic tick) backed by [Modifier.Node]
 * so scrolling lists avoid per-item `composed {}` subcomposition allocations.
 */
fun Modifier.kissaTactilePress(
    enabled: Boolean = true,
    pressedScale: Float = 0.97f,
    enableHaptic: Boolean = false
): Modifier = this then KissaTactilePressElement(
    enabled = enabled,
    pressedScale = pressedScale,
    enableHaptic = enableHaptic
)

private data class KissaTactilePressElement(
    val enabled: Boolean,
    val pressedScale: Float,
    val enableHaptic: Boolean
) : ModifierNodeElement<KissaTactilePressNode>() {
    override fun create() = KissaTactilePressNode(enabled, pressedScale, enableHaptic)

    override fun update(node: KissaTactilePressNode) {
        node.enabled = enabled
        node.pressedScale = pressedScale
        node.enableHaptic = enableHaptic
        if (!enabled) node.resetImmediate()
    }

    override fun InspectorInfo.inspectableProperties() {
        name = "kissaTactilePress"
        properties["enabled"] = enabled
        properties["pressedScale"] = pressedScale
        properties["enableHaptic"] = enableHaptic
    }
}

private class KissaTactilePressNode(
    var enabled: Boolean,
    var pressedScale: Float,
    var enableHaptic: Boolean
) : Modifier.Node(),
    LayoutModifierNode,
    PointerInputModifierNode,
    CompositionLocalConsumerModifierNode {

    private val scaleAnim = Animatable(1f)
    private var pressed = false
    private var animJob: Job? = null

    override fun MeasureScope.measure(
        measurable: Measurable,
        constraints: Constraints
    ): MeasureResult {
        val placeable = measurable.measure(constraints)
        return layout(placeable.width, placeable.height) {
            placeable.placeWithLayer(0, 0) {
                val s = scaleAnim.value
                scaleX = s
                scaleY = s
            }
        }
    }

    override fun onPointerEvent(
        pointerEvent: PointerEvent,
        pass: PointerEventPass,
        bounds: IntSize
    ) {
        if (pass != PointerEventPass.Initial) return
        if (!enabled) {
            updatePressed(false)
            return
        }
        val anyPressed = pointerEvent.type != PointerEventType.Exit &&
            pointerEvent.changes.any { it.pressed }
        updatePressed(anyPressed)
    }

    override fun onCancelPointerInput() {
        updatePressed(false)
    }

    override fun onDetach() {
        pressed = false
        animJob?.cancel()
        animJob = null
    }

    fun resetImmediate() {
        updatePressed(false)
    }

    private fun updatePressed(nowPressed: Boolean) {
        if (pressed == nowPressed) return
        pressed = nowPressed
        if (!isAttached) return
        val reduceMotion = cachedReduceMotionPref ?: run {
            val ctx = currentValueOf(LocalContext).applicationContext
            val resolved = runCatching {
                Settings.Global.getFloat(
                    ctx.contentResolver,
                    Settings.Global.ANIMATOR_DURATION_SCALE,
                    1f
                ) == 0f
            }.getOrDefault(false)
            cachedReduceMotionPref = resolved
            resolved
        }
        if (nowPressed && enableHaptic) {
            currentValueOf(LocalHapticFeedback).performHapticFeedback(HapticFeedbackType.TextHandleMove)
        }
        animJob?.cancel()
        val target = if (enabled && nowPressed && !reduceMotion) pressedScale else 1f
        animJob = coroutineScope.launch {
            if (reduceMotion) {
                scaleAnim.snapTo(target)
            } else {
                scaleAnim.animateTo(target, tween(durationMillis = 90))
            }
        }
    }
}

/**
 * Staggered card entrance (40 ms per item, 12 dp upward rise + fade).
 * Falls back to a simple gentle fade under reduced motion.
 */
fun Modifier.kissaShelfEntrance(index: Int): Modifier = composed {
    val reduceMotion = rememberReduceMotion()
    val progress = remember { Animatable(0f) }
    LaunchedEffect(index, reduceMotion) {
        if (reduceMotion) {
            progress.animateTo(1f, animationSpec = tween(durationMillis = 160))
        } else {
            val staggerMs = if (index in 0..3) index * 40 else 0
            progress.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 200, delayMillis = staggerMs)
            )
        }
    }
    graphicsLayer {
        alpha = progress.value
        translationY = if (reduceMotion || index > 3) 0f else (1f - progress.value) * 12.dp.toPx()
    }
}

/**
 * Card-shaped loading shimmer (1.2s loop) drawn cleanly behind placeholder silhouettes.
 * Displays a static muted wash when system reduced motion is enabled.
 */
fun Modifier.kissaShimmer(
    cornerRadius: Dp = 8.dp
): Modifier = composed {
    val colors = LocalKissaColors.current
    val reduceMotion = rememberReduceMotion()
    val base = colors.surfaceContainerHigh
    val highlight = colors.surfaceContainerLowest.copy(alpha = if (colors.isDark) 0.14f else 0.72f)
    if (reduceMotion) {
        return@composed drawBehind {
            val r = cornerRadius.toPx()
            drawRoundRect(color = base, cornerRadius = CornerRadius(r, r))
        }
    }
    val transition = rememberInfiniteTransition(label = "kissaShimmer")
    val shift by transition.animateFloat(
        initialValue = -0.6f,
        targetValue = 1.6f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "shimmerShift"
    )
    drawBehind {
        val r = cornerRadius.toPx()
        val w = size.width.coerceAtLeast(1f)
        val brush = Brush.linearGradient(
            colors = listOf(base, highlight, base),
            start = Offset(w * (shift - 0.5f), 0f),
            end = Offset(w * shift, size.height)
        )
        drawRoundRect(
            brush = brush,
            cornerRadius = CornerRadius(r, r)
        )
    }
}

/**
 * Compact analog signal bar meter that animates fluidly when playing and settles cleanly at rest.
 * Consumes zero animation frames while paused.
 */
@Composable
fun AnimatedEqualizerBars(
    isPlaying: Boolean,
    color: Color,
    modifier: Modifier = Modifier,
    barCount: Int = 3
) {
    var phase by remember { mutableFloatStateOf(0f) }
    val activityLevel by animateFloatAsState(
        targetValue = if (isPlaying) 1f else 0f,
        animationSpec = tween(durationMillis = 260),
        label = "eqActivity"
    )

    LaunchedEffect(isPlaying) {
        var last = 0L
        while (isPlaying) {
            withFrameNanos { now ->
                if (last != 0L) {
                    val dt = ((now - last) / 1_000_000_000f).coerceAtMost(0.05f)
                    phase = (phase + dt * 7.2f) % (2f * PI.toFloat() * 10f)
                }
                last = now
            }
        }
    }

    Canvas(modifier = modifier) {
        val count = barCount.coerceIn(2, 5)
        val gap = size.width * 0.14f
        val barWidth = ((size.width - gap * (count - 1)) / count).coerceAtLeast(1.5f)
        val corner = CornerRadius(barWidth / 2f, barWidth / 2f)

        for (i in 0 until count) {
            val waveA = 0.5f + 0.5f * sin(phase + i * 1.45f)
            val waveB = 0.5f + 0.5f * sin(phase * 1.63f + i * 2.3f)
            val dynamicFrac = (0.28f + 0.72f * (waveA * 0.62f + waveB * 0.38f)).coerceIn(0.22f, 1f)
            val frac = 0.22f + (dynamicFrac - 0.22f) * activityLevel
            val h = (size.height * frac).coerceAtLeast(barWidth)
            val left = i * (barWidth + gap)
            drawRoundRect(
                color = color.copy(alpha = 0.45f + 0.55f * abs(activityLevel)),
                topLeft = Offset(left, size.height - h),
                size = Size(barWidth, h),
                cornerRadius = corner
            )
        }
    }
}

/** Favorite heart button icon with spring pop on activation. */
@Composable
fun AnimatedHeartIcon(
    isFavorite: Boolean,
    activeTint: Color,
    inactiveTint: Color,
    modifier: Modifier = Modifier,
    size: Dp = 20.dp
) {
    val popScale = remember { Animatable(1f) }
    var initialized by remember { mutableStateOf(false) }

    LaunchedEffect(isFavorite) {
        if (!initialized) {
            initialized = true
            return@LaunchedEffect
        }
        if (isFavorite) {
            popScale.snapTo(0.84f)
            popScale.animateTo(
                targetValue = 1.28f,
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioMediumBouncy,
                    stiffness = Spring.StiffnessHigh
                )
            )
            popScale.animateTo(
                targetValue = 1f,
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioLowBouncy,
                    stiffness = Spring.StiffnessMediumLow
                )
            )
        } else {
            popScale.animateTo(
                targetValue = 1f,
                animationSpec = tween(160)
            )
        }
    }

    val tint by animateColorAsState(
        targetValue = if (isFavorite) activeTint else inactiveTint,
        animationSpec = tween(220),
        label = "heartTint"
    )

    Icon(
        imageVector = if (isFavorite) Icons.Rounded.Favorite else Icons.Outlined.FavoriteBorder,
        contentDescription = if (isFavorite) "Remove from favorites" else "Favorite",
        tint = tint,
        modifier = modifier
            .size(size)
            .graphicsLayer {
                scaleX = popScale.value
                scaleY = popScale.value
            }
    )
}
