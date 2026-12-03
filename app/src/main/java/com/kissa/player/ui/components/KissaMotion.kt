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
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.kissa.player.ui.theme.LocalKissaColors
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
 * Tactile 90ms press compress modifier (to 97% with a subtle haptic tick) observing
 * [PointerEventPass.Initial] so existing click and drag handlers keep working normally.
 */
fun Modifier.kissaTactilePress(
    enabled: Boolean = true,
    pressedScale: Float = 0.97f,
    enableHaptic: Boolean = false
): Modifier = composed {
    val reduceMotion = rememberReduceMotion()
    val haptic = LocalHapticFeedback.current
    var pressed by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(
        targetValue = if (enabled && pressed && !reduceMotion) pressedScale else 1f,
        animationSpec = tween(durationMillis = 90),
        label = "kissaTactileScale"
    )
    this
        .graphicsLayer {
            scaleX = scale
            scaleY = scale
        }
        .pointerInput(enabled, enableHaptic, reduceMotion) {
            if (!enabled) {
                pressed = false
                return@pointerInput
            }
            awaitPointerEventScope {
                while (true) {
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                    val anyPressed = event.changes.any { it.pressed }
                    if (pressed != anyPressed) {
                        if (anyPressed && enableHaptic) {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        }
                        pressed = anyPressed
                    }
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
