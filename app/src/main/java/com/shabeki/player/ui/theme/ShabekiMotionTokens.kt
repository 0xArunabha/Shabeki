package com.shabeki.player.ui.theme

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween

/**
 * Shared motion vocabulary for Shabeki.
 *
 * Durations are for things that simply appear or disappear. Anything a finger can grab,
 * interrupt or throw uses a spring, so a reversal mid-flight keeps its momentum instead
 * of restarting a timed curve.
 */
object ShabekiMotion {

    /** Fixed durations, in milliseconds. */
    object Duration {
        /** Small state changes: icons, chips, pressed states. */
        const val QUICK = 120

        /** Content settling into place: fades, swaps, banners. */
        const val SETTLE = 220

        /** Large, calm moves across most of the screen. */
        const val UNHURRIED = 360
    }

    /** Default curve: leaves quickly, lands softly. */
    val Standard: Easing = CubicBezierEasing(0.2f, 0f, 0f, 1f)

    /** For the few moments that should feel deliberate, like a record being lifted. */
    val Emphasized: Easing = CubicBezierEasing(0.22f, 0.85f, 0.30f, 1.0f)

    fun <T> quick(): FiniteAnimationSpec<T> = tween(Duration.QUICK, easing = Standard)

    fun <T> settle(): FiniteAnimationSpec<T> = tween(Duration.SETTLE, easing = Standard)

    fun <T> unhurried(): FiniteAnimationSpec<T> = tween(Duration.UNHURRIED, easing = Emphasized)

    /** Press feedback: fast and lightly springy. */
    fun <T> pressSpring(): SpringSpec<T> = spring(dampingRatio = 0.72f, stiffness = 900f)

    /** Sheets and panels: no visible overshoot, but it carries the speed of a fling. */
    fun <T> sheetSpring(): SpringSpec<T> = spring(dampingRatio = 0.92f, stiffness = 340f)

    /** Heavy things like the platter: a slower spring with a little weight to it. */
    fun <T> platterSpring(): SpringSpec<T> = spring(dampingRatio = 0.86f, stiffness = 260f)
}
