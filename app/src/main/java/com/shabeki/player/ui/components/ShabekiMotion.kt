package com.shabeki.player.ui.components

import android.provider.Settings
import androidx.compose.animation.AnimatedContent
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
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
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
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEvent
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.MeasureResult
import androidx.compose.ui.layout.MeasureScope
import androidx.compose.ui.node.CompositionLocalConsumerModifierNode
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.LayoutModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.PointerInputModifierNode
import androidx.compose.ui.node.currentValueOf
import androidx.compose.ui.node.invalidateDraw
import androidx.compose.ui.node.invalidatePlacement
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.platform.InspectorInfo
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.shabeki.player.ui.theme.LocalShabekiColors
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.node.ObserverModifierNode
import androidx.compose.ui.node.observeReads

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
fun Modifier.shabekiTactilePress(
    enabled: Boolean = true,
    pressedScale: Float = 0.97f,
    enableHaptic: Boolean = false
): Modifier = this then ShabekiTactilePressElement(
    enabled = enabled,
    pressedScale = pressedScale,
    enableHaptic = enableHaptic
)

private data class ShabekiTactilePressElement(
    val enabled: Boolean,
    val pressedScale: Float,
    val enableHaptic: Boolean
) : ModifierNodeElement<ShabekiTactilePressNode>() {
    override fun create() = ShabekiTactilePressNode(enabled, pressedScale, enableHaptic)

    override fun update(node: ShabekiTactilePressNode) {
        node.enabled = enabled
        node.pressedScale = pressedScale
        node.enableHaptic = enableHaptic
        if (!enabled) node.resetImmediate()
    }

    override fun InspectorInfo.inspectableProperties() {
        name = "shabekiTactilePress"
        properties["enabled"] = enabled
        properties["pressedScale"] = pressedScale
        properties["enableHaptic"] = enableHaptic
    }
}

private class ShabekiTactilePressNode(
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
            if (pressed || scaleAnim.isRunning || scaleAnim.value != 1f) {
                placeable.placeWithLayer(0, 0) {
                    val s = scaleAnim.value
                    scaleX = s
                    scaleY = s
                }
            } else {
                placeable.place(0, 0)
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
        invalidatePlacement()
        animJob?.cancel()
        val target = if (enabled && nowPressed && !reduceMotion) pressedScale else 1f
        animJob = coroutineScope.launch {
            try {
                if (reduceMotion) {
                    scaleAnim.snapTo(target)
                } else {
                    scaleAnim.animateTo(target, tween(durationMillis = 90))
                }
            } finally {
                if (!pressed) {
                    invalidatePlacement()
                }
            }
        }
    }
}

/**
 * Staggered card entrance (35 ms per item for the first 4 visible cards) backed by [Modifier.Node]
 * so scrolling shelves avoid `composed {}` subcomposition allocations and Compose recompositions.
 */
fun Modifier.shabekiShelfEntrance(index: Int): Modifier =
    if (index !in 0..3) this else this then ShabekiShelfEntranceElement(index)

private data class ShabekiShelfEntranceElement(
    val index: Int
) : ModifierNodeElement<ShabekiShelfEntranceNode>() {
    override fun create() = ShabekiShelfEntranceNode(index)

    override fun update(node: ShabekiShelfEntranceNode) {
        node.index = index
    }

    override fun InspectorInfo.inspectableProperties() {
        name = "shabekiShelfEntrance"
        properties["index"] = index
    }
}

private class ShabekiShelfEntranceNode(
    var index: Int
) : Modifier.Node(),
    LayoutModifierNode,
    CompositionLocalConsumerModifierNode {

    private val progress = Animatable(0f)
    private var animJob: Job? = null

    override fun onAttach() {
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
        animJob?.cancel()
        if (reduceMotion) {
            animJob = coroutineScope.launch {
                progress.snapTo(1f)
                invalidatePlacement()
            }
        } else {
            val staggerMs = index.coerceIn(0, 3) * 35
            animJob = coroutineScope.launch {
                try {
                    progress.animateTo(
                        targetValue = 1f,
                        animationSpec = tween(durationMillis = 180, delayMillis = staggerMs)
                    )
                } finally {
                    invalidatePlacement()
                }
            }
        }
    }

    override fun onDetach() {
        animJob?.cancel()
        animJob = null
    }

    override fun MeasureScope.measure(
        measurable: Measurable,
        constraints: Constraints
    ): MeasureResult {
        val placeable = measurable.measure(constraints)
        val risePx = 10.dp.toPx()
        return layout(placeable.width, placeable.height) {
            if (progress.isRunning || progress.value < 0.999f) {
                placeable.placeWithLayer(0, 0) {
                    val p = progress.value
                    alpha = p
                    translationY = (1f - p) * risePx
                    compositingStrategy = CompositingStrategy.ModulateAlpha
                }
            } else {
                placeable.place(0, 0)
            }
        }
    }
}

/**
 * Card-shaped loading shimmer (1.2s loop) drawn cleanly behind placeholder silhouettes.
 * Displays a static muted wash when system reduced motion is enabled.
 */
fun Modifier.shabekiShimmer(
    cornerRadius: Dp = 8.dp
): Modifier = this then ShabekiShimmerElement(cornerRadius)

private data class ShabekiShimmerElement(
    val cornerRadius: Dp
) : ModifierNodeElement<ShabekiShimmerNode>() {
    override fun create() = ShabekiShimmerNode(cornerRadius)

    override fun update(node: ShabekiShimmerNode) {
        if (node.cornerRadius != cornerRadius) {
            node.cornerRadius = cornerRadius
            node.invalidateDraw()
        }
    }

    override fun InspectorInfo.inspectableProperties() {
        name = "shabekiShimmer"
        properties["cornerRadius"] = cornerRadius
    }
}

private class ShabekiShimmerNode(
    var cornerRadius: Dp
) : Modifier.Node(),
    DrawModifierNode,
    CompositionLocalConsumerModifierNode,
    ObserverModifierNode {

    private var shiftAnim: Animatable<Float, *>? = null
    private var animJob: Job? = null
    private var parked = false

    override fun onAttach() {
        readParked()
        restartSweep()
    }

    // Out of sight (a screen not showing, or a parked Now Playing) the sweep stops; it starts over
    // when the placeholder is seen again.
    override fun onObservedReadsChanged() {
        val was = parked
        readParked()
        if (parked != was) restartSweep()
    }

    private fun readParked() {
        observeReads {
            parked = currentValueOf(LocalScreenParked) || currentValueOf(LocalNowPlayingParked)
        }
    }

    private fun restartSweep() {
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
        animJob?.cancel()
        animJob = null
        if (reduceMotion || parked) return
        val anim = shiftAnim ?: Animatable(-0.6f).also { shiftAnim = it }
        animJob = coroutineScope.launch {
            anim.snapTo(-0.6f)
            anim.animateTo(
                targetValue = 1.6f,
                animationSpec = infiniteRepeatable(
                    animation = tween(durationMillis = 1200, easing = LinearEasing),
                    repeatMode = RepeatMode.Restart
                )
            )
        }
    }

    override fun onDetach() {
        animJob?.cancel()
        animJob = null
    }

    override fun ContentDrawScope.draw() {
        val colors = currentValueOf(LocalShabekiColors)
        val base = colors.surfaceContainerHigh
        val r = cornerRadius.toPx()
        val shift = shiftAnim?.value
        if (cachedReduceMotionPref == true || shift == null) {
            drawRoundRect(color = base, cornerRadius = CornerRadius(r, r))
        } else {
            val highlight = colors.surfaceContainerLowest.copy(alpha = if (colors.isDark) 0.14f else 0.72f)
            val w = size.width.coerceAtLeast(1f)
            val brush = Brush.linearGradient(
                colors = listOf(base, highlight, base),
                start = Offset(w * (shift - 0.5f), 0f),
                end = Offset(w * shift, size.height)
            )
            drawRoundRect(brush = brush, cornerRadius = CornerRadius(r, r))
        }
        drawContent()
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

    // Out of sight (a parked screen or a parked Now Playing) the bars stop moving.
    val parked = LocalScreenParked.current || LocalNowPlayingParked.current
    LaunchedEffect(isPlaying, parked) {
        var last = 0L
        while (isPlaying && !parked) {
            withFrameNanos { now ->
                if (last != 0L) {
                    val dt = ((now - last) / 1_000_000_000f).coerceAtMost(0.05f)
                    phase = (phase + dt * 7.2f) % (2f * PI.toFloat() * 10f)
                }
                last = now
            }
        }
    }

    // Its own layer: the bars redraw every frame, and that must not re-record the row around them.
    Canvas(modifier = modifier.graphicsLayer()) {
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
        imageVector = if (isFavorite) ShabekiIcons.Favorite else ShabekiIcons.FavoriteBorder,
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

private enum class PlayPauseVisualState {
    BUFFERING,
    PLAYING,
    PAUSED
}

/**
 * Shared Play / Pause / Buffering glyph with spring-elastic icon morphs, a subtle "needle-drop"
 * settle bounce when playback locks in, and the signature twin-groove vinyl cue loader.
 */
@Composable
fun ShabekiPlayPauseIcon(
    isPlaying: Boolean,
    isBuffering: Boolean,
    tint: Color,
    modifier: Modifier = Modifier,
    size: Dp = 24.dp,
    labelPrefix: String? = null
) {
    val reduceMotion = rememberReduceMotion()
    val visualState = when {
        isBuffering -> PlayPauseVisualState.BUFFERING
        isPlaying -> PlayPauseVisualState.PLAYING
        else -> PlayPauseVisualState.PAUSED
    }

    var wasBuffering by remember { mutableStateOf(false) }
    val settleScale = remember { Animatable(1f) }

    LaunchedEffect(isBuffering, isPlaying, reduceMotion) {
        if (!reduceMotion && wasBuffering && !isBuffering && isPlaying) {
            settleScale.snapTo(0.84f)
            settleScale.animateTo(
                targetValue = 1.12f,
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioMediumBouncy,
                    stiffness = Spring.StiffnessMedium
                )
            )
            settleScale.animateTo(
                targetValue = 1f,
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioLowBouncy,
                    stiffness = Spring.StiffnessMediumLow
                )
            )
        } else if (settleScale.value != 1f) {
            settleScale.snapTo(1f)
        }
        wasBuffering = isBuffering
    }

    AnimatedContent(
        targetState = visualState,
        transitionSpec = {
            if (reduceMotion) {
                fadeIn(tween(120)) togetherWith fadeOut(tween(100))
            } else {
                (scaleIn(
                    initialScale = 0.68f,
                    animationSpec = spring(
                        dampingRatio = 0.68f,
                        stiffness = 480f
                    )
                ) + fadeIn(tween(160))) togetherWith
                    (scaleOut(targetScale = 0.72f, animationSpec = tween(110)) + fadeOut(tween(110)))
            }
        },
        modifier = modifier.graphicsLayer {
            scaleX = settleScale.value
            scaleY = settleScale.value
        },
        label = labelPrefix ?: "shabekiPlayPauseMorph"
    ) { state ->
        when (state) {
            PlayPauseVisualState.BUFFERING -> ShabekiVinylCueLoader(
                color = tint,
                modifier = Modifier.size((size * 0.90f).coerceAtLeast(15.dp))
            )
            PlayPauseVisualState.PLAYING -> Icon(
                imageVector = ShabekiIcons.Pause,
                contentDescription = "Pause",
                tint = tint,
                modifier = Modifier.size(size)
            )
            PlayPauseVisualState.PAUSED -> Icon(
                imageVector = ShabekiIcons.PlayArrow,
                contentDescription = "Play",
                tint = tint,
                modifier = Modifier.size(size)
            )
        }
    }
}

/**
 * Handcrafted Shabeki buffering animation: tapered clockwise groove with strobe-lit rim dots,
 * orbiting stylus jewel, counter-rotating inner groove, expanding acoustic ripple, and breathing
 * turntable spindle.
 */
@Composable
fun ShabekiVinylCueLoader(
    color: Color,
    modifier: Modifier = Modifier
) {
    val reduceMotion = rememberReduceMotion()
    var elapsedSec by remember { mutableFloatStateOf(0f) }

    val parked = LocalScreenParked.current || LocalNowPlayingParked.current
    LaunchedEffect(reduceMotion, parked) {
        if (reduceMotion || parked) return@LaunchedEffect
        var lastNanos = 0L
        while (true) {
            withFrameNanos { now ->
                if (lastNanos != 0L) {
                    val dt = ((now - lastNanos) / 1_000_000_000f).coerceAtMost(0.05f)
                    elapsedSec = (elapsedSec + dt) % 600f
                }
                lastNanos = now
            }
        }
    }

    Canvas(modifier = modifier) {
        val minDim = size.minDimension.coerceAtLeast(1f)
        val strokeOuter = (minDim * 0.092f).coerceIn(1.5.dp.toPx(), 2.5.dp.toPx())
        val strokeInner = (strokeOuter * 0.76f).coerceAtLeast(1.15.dp.toPx())
        val center = Offset(size.width / 2f, size.height / 2f)

        val outerRadius = (minDim / 2f) - strokeOuter
        val innerRadius = (outerRadius * 0.56f).coerceAtLeast(strokeInner * 1.4f)

        // Faint platter bed ring
        drawCircle(
            color = color.copy(alpha = 0.14f),
            radius = outerRadius,
            center = center,
            style = Stroke(width = (strokeOuter * 0.50f).coerceAtLeast(0.9.dp.toPx()))
        )

        val breath = if (reduceMotion) 0.85f else 0.5f + 0.5f * sin(elapsedSec * 5.0f)
        val outerAngle = if (reduceMotion) -90f else (elapsedSec * 225f) % 360f
        val outerSweep = if (reduceMotion) 200f else 148f + 62f * (0.5f + 0.5f * sin(elapsedSec * 2.9f))
        val innerAngle = if (reduceMotion) 110f else (360f - (elapsedSec * 162f) % 360f)
        val stylusAngleDeg = (outerAngle + outerSweep + 14f) % 360f

        // Direct-drive strobe dots illuminated as the stylus jewel sweeps past (hidden on tiny <=18dp icons)
        if (minDim >= 20.dp.toPx()) {
            val tickCount = 10
            val dotRadius = (strokeOuter * 0.34f).coerceAtLeast(0.85.dp.toPx())
            for (i in 0 until tickCount) {
                val deg = i * (360f / tickCount)
                val rawDiff = abs(((deg - stylusAngleDeg + 540f) % 360f) - 180f)
                val proximity = (1f - (rawDiff / 48f)).coerceIn(0f, 1f)
                val rad = Math.toRadians(deg.toDouble())
                drawCircle(
                    color = color.copy(alpha = 0.15f + 0.58f * proximity),
                    radius = dotRadius * (1f + 0.45f * proximity),
                    center = Offset(
                        x = center.x + (outerRadius * cos(rad)).toFloat(),
                        y = center.y + (outerRadius * sin(rad)).toFloat()
                    )
                )
            }
        }

        // Expanding subtle acoustic groove ripple from the center spindle
        if (!reduceMotion && minDim >= 18.dp.toPx()) {
            val rippleT = (elapsedSec * 0.78f) % 1f
            val eased = 1f - (1f - rippleT) * (1f - rippleT)
            val rippleRadius = outerRadius * (0.24f + 0.72f * eased)
            val rippleAlpha = (1f - rippleT) * (1f - rippleT) * 0.30f
            if (rippleAlpha > 0.01f) {
                drawCircle(
                    color = color.copy(alpha = rippleAlpha),
                    radius = rippleRadius,
                    center = center,
                    style = Stroke(width = (strokeInner * 0.65f).coerceAtLeast(0.9.dp.toPx()))
                )
            }
        }

        // Tapered outer clockwise groove arc (trailing wake + bright leading segment)
        val tailSweep = outerSweep * 0.48f
        val headStart = outerAngle + (outerSweep * 0.35f)
        val headSweep = outerSweep * 0.65f
        drawArc(
            color = color.copy(alpha = 0.34f),
            startAngle = outerAngle,
            sweepAngle = tailSweep,
            useCenter = false,
            topLeft = Offset(center.x - outerRadius, center.y - outerRadius),
            size = Size(outerRadius * 2f, outerRadius * 2f),
            style = Stroke(width = strokeOuter * 0.85f, cap = StrokeCap.Round)
        )
        drawArc(
            color = color.copy(alpha = 0.96f),
            startAngle = headStart,
            sweepAngle = headSweep,
            useCenter = false,
            topLeft = Offset(center.x - outerRadius, center.y - outerRadius),
            size = Size(outerRadius * 2f, outerRadius * 2f),
            style = Stroke(width = strokeOuter, cap = StrokeCap.Round)
        )

        // Orbiting glowing stylus-tip jewel riding just ahead of the outer groove
        val stylusAngleRad = Math.toRadians(stylusAngleDeg.toDouble())
        val stylusPos = Offset(
            x = center.x + (outerRadius * cos(stylusAngleRad)).toFloat(),
            y = center.y + (outerRadius * sin(stylusAngleRad)).toFloat()
        )
        drawCircle(
            color = color.copy(alpha = 0.24f),
            radius = (strokeOuter * 1.45f).coerceAtLeast(2.2.dp.toPx()),
            center = stylusPos
        )
        drawCircle(
            color = color,
            radius = (strokeOuter * 0.76f).coerceAtLeast(1.3.dp.toPx()),
            center = stylusPos
        )

        // Inner counter-rotating harmonic groove arc
        drawArc(
            color = color.copy(alpha = 0.60f),
            startAngle = innerAngle,
            sweepAngle = 118f,
            useCenter = false,
            topLeft = Offset(center.x - innerRadius, center.y - innerRadius),
            size = Size(innerRadius * 2f, innerRadius * 2f),
            style = Stroke(width = strokeInner, cap = StrokeCap.Round)
        )

        // Warm breathing turntable center spindle with subtle halo
        val spindleBase = (minDim * 0.088f).coerceIn(1.3.dp.toPx(), 2.3.dp.toPx())
        drawCircle(
            color = color.copy(alpha = 0.18f * breath),
            radius = spindleBase * (1.55f + 0.35f * breath),
            center = center
        )
        drawCircle(
            color = color.copy(alpha = 0.56f + 0.44f * breath),
            radius = spindleBase * (0.78f + 0.30f * breath),
            center = center
        )
    }
}

/**
 * Dual-wave outward acoustic halo rendered behind Play/Pause buttons while buffering so the
 * control itself breathes cleanly without allocating frames when playback is steady.
 * Place before `.clip(...)` in the modifier chain so the halo expands outside the button edge.
 */
fun Modifier.shabekiBufferingAura(
    isBuffering: Boolean,
    color: Color,
    cornerRadius: Dp
): Modifier = if (!isBuffering) {
    this
} else composed {
    val reduceMotion = rememberReduceMotion()
    if (reduceMotion) {
        return@composed drawBehind {
            val spread = 2.dp.toPx()
            val r = cornerRadius.toPx() + spread
            drawRoundRect(
                color = color.copy(alpha = 0.22f),
                topLeft = Offset(-spread, -spread),
                size = Size(size.width + spread * 2f, size.height + spread * 2f),
                cornerRadius = CornerRadius(r, r),
                style = Stroke(width = 1.5.dp.toPx())
            )
        }
    }

    var pulseTime by remember { mutableFloatStateOf(0f) }
    // Out of sight the halo holds still.
    val parked = LocalScreenParked.current || LocalNowPlayingParked.current
    LaunchedEffect(parked) {
        if (parked) return@LaunchedEffect
        var lastNanos = 0L
        while (true) {
            withFrameNanos { now ->
                if (lastNanos != 0L) {
                    val dt = ((now - lastNanos) / 1_000_000_000f).coerceAtMost(0.05f)
                    pulseTime = (pulseTime + dt) % 600f
                }
                lastNanos = now
            }
        }
    }

    this
        .drawBehind {
            val baseCorner = cornerRadius.toPx()
            val strokeW = 1.5.dp.toPx()
            for (waveIdx in 0..1) {
                val t = ((pulseTime * 0.72f) + waveIdx * 0.5f) % 1f
                val eased = 1f - (1f - t) * (1f - t)
                val spread = (1.dp + 7.dp * eased).toPx()
                val alpha = (1f - t) * (1f - t) * 0.36f
                if (alpha > 0.01f) {
                    val r = baseCorner + spread
                    drawRoundRect(
                        color = color.copy(alpha = alpha),
                        topLeft = Offset(-spread, -spread),
                        size = Size(size.width + spread * 2f, size.height + spread * 2f),
                        cornerRadius = CornerRadius(r, r),
                        style = Stroke(width = strokeW)
                    )
                }
            }
        }
        .graphicsLayer {
            // Read here rather than while composing, so the breathing redraws without recomposing.
            val breathe = 1f + 0.025f * sin(pulseTime * 4.2f)
            scaleX = breathe
            scaleY = breathe
        }
}
