package com.shabeki.player.ui.components.lyrics

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin

private const val BACKDROP_LOOP_MS = 26_000

/**
 * Slow loop phase for the stage glow. One unit is one full drift cycle, and every motion in
 * [stageGlow] is periodic in whole units, so the loop has no seam. It only runs while [running],
 * and the value is read in the draw phase, so it never recomposes anything.
 */
@Composable
fun rememberStageBackdropPhase(running: Boolean): State<Float> {
    val phase = remember { Animatable(0f) }
    LaunchedEffect(running) {
        if (running) {
            while (true) {
                phase.animateTo(
                    targetValue = phase.value + 1f,
                    animationSpec = tween(durationMillis = BACKDROP_LOOP_MS, easing = LinearEasing)
                )
                // If animations are scaled to zero, animateTo returns at once; wait for a frame so
                // this loop can never spin the main thread.
                withFrameNanos { }
            }
        }
    }
    return phase.asState()
}

/**
 * Two soft cover-coloured glows drifting behind the lyrics. Cheap on purpose: two radial
 * gradients per frame, no shader, no offscreen layer. The static backdrop gradient stays
 * underneath, so a frozen frame (paused) still looks finished.
 */
fun Modifier.stageGlow(
    primary: Color,
    secondary: Color,
    isDark: Boolean,
    phase: () -> Float
): Modifier = drawBehind {
    val t = phase() * (2f * PI.toFloat())
    val w = size.width
    val h = size.height
    if (w <= 0f || h <= 0f) return@drawBehind
    val radius = max(w, h) * 0.66f
    val strength = if (isDark) 0.20f else 0.11f

    val a = Offset(
        x = w * (0.28f + 0.20f * cos(t)),
        y = h * (0.20f + 0.10f * sin(t))
    )
    val b = Offset(
        x = w * (0.74f + 0.16f * sin(t + 1.7f)),
        y = h * (0.78f + 0.12f * cos(t + 0.6f))
    )
    drawRect(
        brush = Brush.radialGradient(
            colors = listOf(primary.copy(alpha = strength), Color.Transparent),
            center = a,
            radius = radius
        )
    )
    drawRect(
        brush = Brush.radialGradient(
            colors = listOf(secondary.copy(alpha = strength * 0.85f), Color.Transparent),
            center = b,
            radius = radius * 0.9f
        )
    )
}
