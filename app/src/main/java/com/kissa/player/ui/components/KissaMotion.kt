package com.kissa.player.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

/**
 * Tactile spring compress modifier that observes press state passively on
 * [PointerEventPass.Initial] so existing click and drag handlers keep working normally.
 */
fun Modifier.kissaTactilePress(
    enabled: Boolean = true,
    pressedScale: Float = 0.96f
): Modifier = composed {
    var pressed by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(
        targetValue = if (enabled && pressed) pressedScale else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = 620f
        ),
        label = "kissaTactileScale"
    )
    this
        .graphicsLayer {
            scaleX = scale
            scaleY = scale
        }
        .pointerInput(enabled) {
            if (!enabled) {
                pressed = false
                return@pointerInput
            }
            awaitPointerEventScope {
                while (true) {
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                    val anyPressed = event.changes.any { it.pressed }
                    if (pressed != anyPressed) {
                        pressed = anyPressed
                    }
                }
            }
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
    barCount: Int = 3,
    modifier: Modifier = Modifier.size(width = 16.dp, height = 14.dp)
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
    size: Dp = 20.dp,
    modifier: Modifier = Modifier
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
