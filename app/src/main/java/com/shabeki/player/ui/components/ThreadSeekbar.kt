package com.shabeki.player.ui.components

import android.os.Build
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.takeOrElse
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.input.pointer.util.addPointerInputChange
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.shabeki.player.ui.theme.LocalShabekiColors
import com.shabeki.player.ui.theme.LocalShabekiTypography
import com.shabeki.player.ui.theme.ShabekiMotion
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.roundToLong
import kotlin.math.sin

/**
 * Taut Thread: the Now Playing progress bar.
 *
 * At rest it is a slim glaze line. While music plays, the played part carries a shallow wave
 * that travels only as fast as the audio does, and lies flat when paused. Touching the bar pulls
 * the thread taut: it swells into a band, the stylus stretches, 10% detents and a "you were here"
 * notch appear, and a timecode tag rises above the stylus. Letting go snaps it back with an
 * elastic bounce and plucks the wave again.
 *
 * Frame-by-frame values are read only in draw, layout and graphicsLayer blocks, so playback
 * never recomposes the bar. Labels recompose at most once a second.
 */
@Composable
fun ThreadSeekbar(
    positionMs: Long,
    durationMs: Long,
    onSeekToMs: (Long) -> Unit,
    modifier: Modifier = Modifier,
    positionMsFlow: StateFlow<Long>? = null,
    isLiveStream: Boolean = false,
    progressLabel: String = "Played",
    centerMetaText: String? = null,
    isPlaying: Boolean = false,
    isBuffering: Boolean = false,
    playbackSpeed: Float = 1f,
    trackKey: Any? = null,
    enabled: Boolean = true,
    accentColor: Color = Color.Unspecified,
    wavy: Boolean = true,
    reduceMotion: Boolean = rememberReduceMotion()
) {
    val colors = LocalShabekiColors.current
    val typo = LocalShabekiTypography.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()

    // The raw position is read only inside lambdas, never during composition.
    val rawState = positionMsFlow?.collectAsStateWithLifecycle()
    val latestPositionParam = rememberUpdatedState(positionMs)
    val rawProvider: () -> Long = remember(rawState) { { rawState?.value ?: latestPositionParam.value } }

    val hasDuration = durationMs >= 1_000L
    val interactive = enabled && !isLiveStream && hasDuration
    val config = rememberUpdatedState(
        ThreadSeekConfig(
            durationMs = durationMs.coerceAtLeast(1L),
            hasDuration = hasDuration,
            isLive = isLiveStream,
            reduceMotion = reduceMotion,
            enabled = enabled,
            isBuffering = isBuffering
        )
    )
    val onSeekState = rememberUpdatedState(onSeekToMs)
    val hapticState = rememberUpdatedState(haptic)
    val rawProviderState = rememberUpdatedState(rawProvider)
    val baseWaveWanted = wavy && !reduceMotion && enabled && (hasDuration || isLiveStream) &&
        isPlaying && !isBuffering

    val state = remember {
        ThreadSeekState(
            scope = scope,
            configState = config,
            onSeekState = onSeekState,
            hapticState = hapticState,
            rawProviderState = rawProviderState,
            initialWave = if (baseWaveWanted) 1f else 0f
        )
    }
    val clock = rememberPlayheadClock(
        resetKey = trackKey,
        rawPositionMs = rawProvider,
        // Parked behind Home between opens of Now Playing: it follows the position ticks without
        // running every frame.
        isRunning = isPlaying && !isBuffering && enabled && !LocalNowPlayingParked.current,
        speedHint = playbackSpeed,
        frameBudgetMs = { state.frameBudgetMs() }
    )
    state.clockState = rememberUpdatedState(clock)

    // A track change sweeps the head home like a returning tonearm. SideEffect runs before this
    // frame draws, so the new clock never shows for a frame before the sweep starts.
    SideEffect {
        val previous = state.lastTrackKey
        state.lastTrackKey = trackKey
        if (previous !== UnsetTrackKey && previous != trackKey) state.onTrackChanged()
    }

    val waveTarget = if (baseWaveWanted && !state.isScrubbing && !state.pressed) 1f else 0f
    LaunchedEffect(waveTarget) {
        state.waveWanted = waveTarget > 0f
        val spec = when {
            waveTarget == 0f -> TautSpec
            System.nanoTime() - state.releasedAtNs < PLUCK_WINDOW_NS -> PluckSpec
            else -> WakeSpec
        }
        state.waveAmp.animateTo(waveTarget, spec)
    }

    val cometOn = isBuffering && !reduceMotion && enabled && !LocalNowPlayingParked.current
    LaunchedEffect(cometOn) {
        if (!cometOn) {
            state.shimmer.floatValue = 0f
            return@LaunchedEffect
        }
        val start = withFrameNanos { it }
        while (true) {
            withFrameNanos { now ->
                state.shimmer.floatValue = ((now - start) / 1_000_000L % COMET_PERIOD_MS) / COMET_PERIOD_MS.toFloat()
            }
        }
    }

    // Optimistic seek hold: keep showing the target until the playhead actually lands there.
    val pending = state.pending
    LaunchedEffect(pending) {
        val p = pending ?: return@LaunchedEffect
        val landed = kotlinx.coroutines.withTimeoutOrNull(SEEK_HOLD_TIMEOUT_MS) {
            snapshotFlow { state.clock.positionMs }.first { abs(it - p.targetMs) <= SEEK_LAND_TOLERANCE_MS }
        }
        if (state.pending !== p) return@LaunchedEffect
        if (landed == null) {
            // The seek was ignored or clamped: glide home softly instead of snapping.
            val d = state.dur.toFloat()
            state.glideFrom(p.targetMs / d, state.clock.positionMs / d, GlideSpec)
        }
        state.pending = null
    }
    LaunchedEffect(interactive) {
        if (!interactive) state.pending = null
    }

    val accent = accentColor.takeOrElse { colors.primary }
    val inactive = colors.surfaceContainerHighest
    val dotOnActive = colors.onPrimary
    val dotOnInactive = colors.onSurfaceVariant
    val notchOnInactive = colors.onSurface

    Box(modifier = modifier.fillMaxWidth()) {
        ThreadLabelRow(
            state = state,
            centerMetaText = centerMetaText,
            progressLabel = progressLabel,
            isLive = isLiveStream,
            hasDuration = hasDuration,
            accent = accent,
            modifier = Modifier.padding(top = ThreadDims.LabelTop)
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(ThreadDims.BandHeight)
        ) {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .graphicsLayer { alpha = if (enabled) 1f else 0.38f }
                    .pointerInput(interactive) {
                        if (!interactive) return@pointerInput
                        val metrics = ThreadGestureMetrics(
                            insetPx = ThreadDims.Inset.toPx(),
                            magnetPx = ThreadDims.OriginMagnet.toPx(),
                            stretchMaxPx = ThreadDims.EdgeStretchMax.toPx(),
                            stretchScalePx = ThreadDims.EdgeStretchScale.toPx(),
                            density = density
                        )
                        awaitEachGesture {
                            val down = awaitFirstDown()
                            val generation = state.generation
                            var last = down.position
                            val pressJob = scope.launch {
                                delay(PRESS_DELAY_MS)
                                state.pressed = true
                                state.focusTo(0.3f, ShabekiMotion.pressSpring())
                            }
                            var accumulated = Offset.Zero
                            val slop = viewConfiguration.touchSlop
                            val outcome = withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
                                var result: ThreadSeekGesture? = null
                                while (result == null) {
                                    val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id }
                                    result = when {
                                        change == null -> ThreadSeekGesture.Cancel
                                        change.changedToUpIgnoreConsumed() -> {
                                            if (change.isConsumed) {
                                                ThreadSeekGesture.Cancel
                                            } else {
                                                change.consume()
                                                ThreadSeekGesture.Tap(change.position.x)
                                            }
                                        }
                                        change.isConsumed -> ThreadSeekGesture.Cancel
                                        else -> {
                                            accumulated += change.positionChange()
                                            last = change.position
                                            when {
                                                // Vertical drags are never consumed, so they still pull the sheet down.
                                                abs(accumulated.y) > slop && abs(accumulated.y) >= abs(accumulated.x) ->
                                                    ThreadSeekGesture.Cancel
                                                abs(accumulated.x) > slop -> {
                                                    change.consume()
                                                    ThreadSeekGesture.Scrub(change.id, change.position.x)
                                                }
                                                else -> null
                                            }
                                        }
                                    }
                                }
                                result
                            } ?: ThreadSeekGesture.Scrub(down.id, last.x) // Held still: scrub in place.
                            pressJob.cancel()
                            state.pressed = false
                            val width = size.width.toFloat()
                            when (outcome) {
                                ThreadSeekGesture.Cancel -> state.focusTo(0f, ReleaseBoingSpec)
                                is ThreadSeekGesture.Tap -> state.tapSeek(outcome.x, width, metrics)
                                is ThreadSeekGesture.Scrub -> {
                                    state.beginScrub(outcome.x, width, metrics)
                                    var completed = false
                                    try {
                                        completed = drag(outcome.pointerId) { change ->
                                            state.updateScrub(change, width, metrics)
                                            change.consume()
                                        }
                                    } finally {
                                        state.endScrub(
                                            commit = completed && generation == state.generation && !state.snappedToOrigin
                                        )
                                    }
                                }
                            }
                        }
                    }
                    .drawWithCache {
                        val cache = ThreadDrawCache()
                        state.widthPx = size.width
                        onDrawBehind {
                            drawThread(state, cache, accent, inactive, dotOnActive, dotOnInactive, notchOnInactive)
                        }
                    }
            )
            ThreadSemantics(
                state = state,
                enabled = enabled,
                isLive = isLiveStream,
                hasDuration = hasDuration,
                isBuffering = isBuffering
            )
            if (state.loupeMounted) {
                ThreadLoupe(state = state)
            }
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Dimensions, springs and small types
// ---------------------------------------------------------------------------------------------

private object ThreadDims {
    val BandHeight = 48.dp
    val LabelTop = 40.dp
    val Inset = 2.dp
    val OriginMagnet = 6.dp
    val EdgeStretchMax = 10.dp
    val EdgeStretchScale = 56.dp
    const val WAVELENGTH_DP = 30f
    const val WAVE_AMP_DP = 2.2f
    const val WAVE_STEP_DP = 1.5f
}

private const val PRESS_DELAY_MS = 60L
private const val PLUCK_WINDOW_NS = 250_000_000L
private const val COMET_PERIOD_MS = 1100L
private const val SEEK_HOLD_TIMEOUT_MS = 1_000L
private const val SEEK_LAND_TOLERANCE_MS = 600L
private const val DETENT_MIN_GAP_NS = 35_000_000L

private val GrabSpec = spring<Float>(dampingRatio = 0.74f, stiffness = 520f)
private val ReleaseBoingSpec = spring<Float>(dampingRatio = 0.42f, stiffness = 480f)
private val TautSpec = spring<Float>(dampingRatio = 0.95f, stiffness = 520f)
private val PluckSpec = spring<Float>(dampingRatio = 0.36f, stiffness = 170f)
private val WakeSpec = spring<Float>(dampingRatio = 0.62f, stiffness = 240f)
private val GlideSpec = spring<Float>(dampingRatio = 0.78f, stiffness = 420f)
private val SwoopSpec = spring<Float>(dampingRatio = 0.85f, stiffness = 1400f)
private val LoupeInSpec = spring<Float>(dampingRatio = 0.62f, stiffness = 520f)
private val SwingSpec = spring<Float>(dampingRatio = 0.55f, stiffness = 380f)
private val StretchReturnSpec = spring<Float>(dampingRatio = 0.45f, stiffness = 600f)

private val UnsetTrackKey = Any()

@Immutable
private data class ThreadSeekConfig(
    val durationMs: Long,
    val hasDuration: Boolean,
    val isLive: Boolean,
    val reduceMotion: Boolean,
    val enabled: Boolean,
    val isBuffering: Boolean
)

/** A fresh instance per seek, so two seeks to the same spot are still two holds. */
private class ThreadPendingSeek(val targetMs: Long)

private sealed interface ThreadSeekGesture {
    data object Cancel : ThreadSeekGesture
    data class Tap(val x: Float) : ThreadSeekGesture
    data class Scrub(val pointerId: PointerId, val x: Float) : ThreadSeekGesture
}

private class ThreadGestureMetrics(
    val insetPx: Float,
    val magnetPx: Float,
    val stretchMaxPx: Float,
    val stretchScalePx: Float,
    val density: Float
)

private enum class ThreadSeekHaptic { Tap, Start, Detent, Mark, End }

private class ThreadDrawCache {
    val wavePath = Path()
    private var stroke: Stroke? = null
    private var strokeWidth = -1f

    fun strokeFor(width: Float): Stroke {
        val cached = stroke
        if (cached != null && abs(strokeWidth - width) < 0.25f) return cached
        return Stroke(width = width, cap = StrokeCap.Round, join = StrokeJoin.Round).also {
            stroke = it
            strokeWidth = width
        }
    }
}

// ---------------------------------------------------------------------------------------------
// State holder
// ---------------------------------------------------------------------------------------------

@Stable
private class ThreadSeekState(
    private val scope: CoroutineScope,
    private val configState: State<ThreadSeekConfig>,
    private val onSeekState: State<(Long) -> Unit>,
    private val hapticState: State<HapticFeedback>,
    private val rawProviderState: State<() -> Long>,
    initialWave: Float
) {
    lateinit var clockState: State<PlayheadClock>

    var isScrubbing by mutableStateOf(false)
    var pressed by mutableStateOf(false)
    var loupeMounted by mutableStateOf(false)
    var snappedToOrigin by mutableStateOf(false)
    var pending by mutableStateOf<ThreadPendingSeek?>(null)
    val scrubFraction = mutableFloatStateOf(0f)
    val originFraction = mutableFloatStateOf(0f)
    var originMs = 0L
        private set

    val focus = Animatable(0f)
    val waveAmp = Animatable(initialWave)
    val loupe = Animatable(0f)
    val swing = Animatable(0f)
    val glide = mutableFloatStateOf(0f)
    val stretchLeft = mutableFloatStateOf(0f)
    val stretchRight = mutableFloatStateOf(0f)
    val shimmer = mutableFloatStateOf(0f)

    var generation = 0
        private set
    var lastTrackKey: Any? = UnsetTrackKey
    var lastDrawnFraction = 0f
    var widthPx = 0f
    var releasedAtNs = 0L
        private set
    var waveWanted = initialWave > 0f

    private var glideJob: Job? = null
    private var glideVelocity = 0f
    private var stretchJob: Job? = null
    private var swingTarget = 0f
    private var lastBucket = -1
    private var lastDetentNs = 0L
    private var edgeMarked = false
    private val velocityTracker = VelocityTracker()

    val config: ThreadSeekConfig get() = configState.value
    val dur: Long get() = configState.value.durationMs
    val clock: PlayheadClock get() = clockState.value

    fun rawProvider(): Long = rawProviderState.value()

    // --- Position --------------------------------------------------------------------------

    fun baseFraction(): Float {
        val c = configState.value
        return when {
            c.isLive -> 1f
            !c.hasDuration -> 0f
            isScrubbing -> scrubFraction.floatValue
            else -> {
                val ms = pending?.targetMs ?: clock.positionMs
                (ms.toFloat() / c.durationMs.toFloat()).coerceIn(0f, 1f)
            }
        }
    }

    fun displayFraction(): Float = (baseFraction() + glide.floatValue).coerceIn(0f, 1f)

    fun shownPositionMs(): Long {
        val p = pending
        return when {
            isScrubbing -> (scrubFraction.floatValue * dur).roundToLong()
            p != null -> p.targetMs
            else -> clock.positionMs
        }
    }

    private fun clockFraction(): Float =
        if (!config.hasDuration) 0f else (clock.positionMs.toFloat() / dur.toFloat()).coerceIn(0f, 1f)

    private fun fracAt(x: Float, width: Float, m: ThreadGestureMetrics): Float =
        ((x - m.insetPx) / (width - 2f * m.insetPx).coerceAtLeast(1f)).coerceIn(0f, 1f)

    /** How long the clock may wait between frames without the head visibly skipping. */
    fun frameBudgetMs(): Long {
        if (waveWanted || waveAmp.value > 0.001f || glide.floatValue != 0f) return 0L
        val c = configState.value
        val rate = clock.extrapolator.currentRate.coerceAtLeast(0.1)
        val toNextSecond = ((1000L - clock.positionMs.mod(1000L)) / rate).toLong().coerceAtLeast(16L)
        val w = widthPx
        if (c.isLive || !c.hasDuration || w <= 0f) return min(toNextSecond, 250L)
        val halfPixelMs = c.durationMs / w / rate / 2.0
        if (halfPixelMs < 12.0) return 0L
        return minOf(halfPixelMs.toLong(), 250L, toNextSecond)
    }

    // --- Motion helpers ----------------------------------------------------------------------

    fun focusTo(target: Float, spec: AnimationSpec<Float>) {
        val chosen: AnimationSpec<Float> = if (config.reduceMotion) tween(ShabekiMotion.Duration.QUICK, easing = ShabekiMotion.Standard) else spec
        scope.launch { focus.animateTo(target, chosen) }
    }

    /** Shows the head at [from] right now, then lets it settle at [to]. The snap is synchronous. */
    fun glideFrom(from: Float, to: Float, spec: AnimationSpec<Float>) {
        glideJob?.cancel()
        val start = from - to
        if (config.reduceMotion || abs(start) < 0.0005f) {
            glide.floatValue = 0f
            glideVelocity = 0f
            return
        }
        glide.floatValue = start
        val initialVelocity = glideVelocity
        glideJob = scope.launch {
            animate(start, 0f, initialVelocity, spec) { value, velocity ->
                glide.floatValue = value
                glideVelocity = velocity
            }
            glideVelocity = 0f
        }
    }

    private fun haptic(kind: ThreadSeekHaptic) {
        val type = when (kind) {
            ThreadSeekHaptic.Tap -> HapticFeedbackType.TextHandleMove
            ThreadSeekHaptic.Start ->
                if (Build.VERSION.SDK_INT >= 30) HapticFeedbackType.GestureThresholdActivate else HapticFeedbackType.TextHandleMove
            ThreadSeekHaptic.Detent ->
                if (Build.VERSION.SDK_INT >= 34) HapticFeedbackType.SegmentFrequentTick else HapticFeedbackType.TextHandleMove
            ThreadSeekHaptic.Mark ->
                if (Build.VERSION.SDK_INT >= 34) HapticFeedbackType.SegmentTick else HapticFeedbackType.TextHandleMove
            ThreadSeekHaptic.End ->
                if (Build.VERSION.SDK_INT >= 30) HapticFeedbackType.GestureEnd else HapticFeedbackType.TextHandleMove
        }
        hapticState.value.performHapticFeedback(type)
    }

    // --- Seeking -----------------------------------------------------------------------------

    fun commitSeek(fraction: Float, withGlide: Boolean) {
        val d = dur
        val target = (fraction * d).roundToLong().coerceIn(0L, d)
        val from = displayFraction()
        pending = ThreadPendingSeek(target)
        onSeekState.value(target)
        if (withGlide) glideFrom(from, target.toFloat() / d.toFloat(), GlideSpec)
    }

    fun seekBy(deltaMs: Long) {
        val target = (shownPositionMs() + deltaMs).coerceIn(0L, dur)
        commitSeek(target.toFloat() / dur.toFloat(), withGlide = true)
    }

    fun tapSeek(x: Float, width: Float, m: ThreadGestureMetrics) {
        haptic(ThreadSeekHaptic.Tap)
        commitSeek(fracAt(x, width, m), withGlide = true)
        focusTo(0f, ReleaseBoingSpec)
        releasedAtNs = System.nanoTime()
    }

    fun beginScrub(x: Float, width: Float, m: ThreadGestureMetrics) {
        val shown = shownPositionMs()
        originMs = shown
        originFraction.floatValue = (shown.toFloat() / dur.toFloat()).coerceIn(0f, 1f)
        val from = displayFraction()
        val target = fracAt(x, width, m)
        scrubFraction.floatValue = target
        snappedToOrigin = false
        lastBucket = floor(target * 10f).toInt()
        edgeMarked = false
        swingTarget = 0f
        velocityTracker.resetTracking()
        isScrubbing = true
        loupeMounted = true
        // The head swoops to the finger instead of jumping there.
        glideFrom(from, target, SwoopSpec)
        focusTo(1f, GrabSpec)
        scope.launch {
            if (config.reduceMotion) {
                loupe.animateTo(1f, tween(ShabekiMotion.Duration.QUICK))
            } else {
                if (loupe.value < 0.05f) loupe.snapTo(0f)
                loupe.animateTo(1f, LoupeInSpec)
            }
        }
        haptic(ThreadSeekHaptic.Start)
    }

    fun updateScrub(change: PointerInputChange, width: Float, m: ThreadGestureMetrics) {
        velocityTracker.addPointerInputChange(change)
        val x = change.position.x
        val usable = (width - 2f * m.insetPx).coerceAtLeast(1f)
        val originX = m.insetPx + originFraction.floatValue * usable
        var fraction = fracAt(x, width, m)

        // Origin magnet: dragging back onto where you started snaps there and cancels the seek.
        if (abs(x - originX) <= m.magnetPx) {
            fraction = originFraction.floatValue
            if (!snappedToOrigin) {
                snappedToOrigin = true
                haptic(ThreadSeekHaptic.Mark)
            }
        } else if (snappedToOrigin) {
            snappedToOrigin = false
        }
        scrubFraction.floatValue = fraction

        if (!config.reduceMotion) {
            stretchJob?.cancel()
            stretchLeft.floatValue = rubberBand((-x).coerceAtLeast(0f), m)
            stretchRight.floatValue = rubberBand((x - width).coerceAtLeast(0f), m)
        }

        val atEdge = fraction <= 0f || fraction >= 1f
        if (atEdge) {
            if (!edgeMarked) {
                edgeMarked = true
                haptic(ThreadSeekHaptic.Mark)
            }
        } else {
            edgeMarked = false
        }
        val bucket = floor(fraction * 10f).toInt().coerceIn(0, 10)
        if (bucket != lastBucket) {
            lastBucket = bucket
            val now = System.nanoTime()
            if (!atEdge && !snappedToOrigin && now - lastDetentNs > DETENT_MIN_GAP_NS) {
                lastDetentNs = now
                haptic(ThreadSeekHaptic.Detent)
            }
        }

        if (!config.reduceMotion) {
            // The tag leans against the motion, like a flag on a stylus.
            val vxDpPerSecond = velocityTracker.calculateVelocity().x / m.density
            val target = (-vxDpPerSecond / 1000f * 4f).coerceIn(-5f, 5f)
            if (abs(target - swingTarget) > 0.15f) {
                swingTarget = target
                scope.launch { swing.animateTo(target, SwingSpec) }
            }
        }
    }

    fun endScrub(commit: Boolean) {
        if (!isScrubbing) return
        if (commit) {
            commitSeek(scrubFraction.floatValue, withGlide = false)
            haptic(ThreadSeekHaptic.End)
            isScrubbing = false
        } else {
            val from = displayFraction()
            isScrubbing = false
            glideFrom(from, baseFraction(), GlideSpec)
        }
        settleAfterScrub()
    }

    private fun settleAfterScrub() {
        focusTo(0f, ReleaseBoingSpec)
        releasedAtNs = System.nanoTime()
        swingTarget = 0f
        scope.launch {
            loupe.animateTo(0f, tween(ShabekiMotion.Duration.QUICK, easing = ShabekiMotion.Standard))
            if (!isScrubbing) loupeMounted = false
        }
        scope.launch { swing.animateTo(0f, SwingSpec) }
        returnStretch()
    }

    private fun returnStretch() {
        stretchJob?.cancel()
        val left = stretchLeft.floatValue
        val right = stretchRight.floatValue
        if (left == 0f && right == 0f) return
        if (config.reduceMotion) {
            stretchLeft.floatValue = 0f
            stretchRight.floatValue = 0f
            return
        }
        stretchJob = scope.launch {
            animate(1f, 0f, 0f, StretchReturnSpec) { t, _ ->
                stretchLeft.floatValue = left * t
                stretchRight.floatValue = right * t
            }
        }
    }

    private fun rubberBand(over: Float, m: ThreadGestureMetrics): Float =
        if (over <= 0f) 0f else m.stretchMaxPx * (1f - exp(-over / m.stretchScalePx))

    fun onTrackChanged() {
        generation++
        pending = null
        if (isScrubbing) {
            isScrubbing = false
            settleAfterScrub()
        }
        glideFrom(lastDrawnFraction, clockFraction(), ShabekiMotion.platterSpring())
    }
}

// ---------------------------------------------------------------------------------------------
// Drawing
// ---------------------------------------------------------------------------------------------

private fun mix(a: Float, b: Float, t: Float): Float = a + (b - a) * t

private fun smoothstep(edge0: Float, edge1: Float, x: Float): Float {
    val t = ((x - edge0) / (edge1 - edge0)).coerceIn(0f, 1f)
    return t * t * (3f - 2f * t)
}

/** A round-capped line that stays inside [x0, x1]. */
private fun DrawScope.segment(x0: Float, x1: Float, cy: Float, color: Color, thickness: Float) {
    if (x1 - x0 >= thickness) {
        drawLine(color, Offset(x0 + thickness / 2f, cy), Offset(x1 - thickness / 2f, cy), thickness, StrokeCap.Round)
    } else if (x1 > x0) {
        drawCircle(color, (x1 - x0) / 2f, Offset((x0 + x1) / 2f, cy))
    }
}

private fun DrawScope.drawThread(
    s: ThreadSeekState,
    cache: ThreadDrawCache,
    accent: Color,
    inactive: Color,
    dotOnActive: Color,
    dotOnInactive: Color,
    notchOnInactive: Color
) {
    val cfg = s.config
    val w = size.width
    val cy = size.height / 2f
    val f = s.focus.value
    val fp = f.coerceIn(0f, 1f)
    val thickness = mix(4f, 14f, f).coerceAtLeast(2.5f).dp.toPx()
    val inset = ThreadDims.Inset.toPx()
    val left = -s.stretchLeft.floatValue
    val right = w + s.stretchRight.floatValue
    val usable = (right - left) - 2f * inset
    val lambda = ThreadDims.WAVELENGTH_DP.dp.toPx()
    val amp = s.waveAmp.value * (1f - fp) * ThreadDims.WAVE_AMP_DP.dp.toPx()

    if (cfg.isLive) {
        val baseEnd = right - 12.dp.toPx()
        segment(left, baseEnd, cy, accent.copy(alpha = 0.28f), thickness)
        if (amp > 0.05.dp.toPx()) {
            drawWave(s, cache, left, baseEnd - 2.dp.toPx(), cy, amp, lambda, thickness, accent, rampStart = true)
        }
        val dot = Offset(right - 6.dp.toPx(), cy)
        drawCircle(accent.copy(alpha = 0.18f), 6.dp.toPx(), dot)
        drawCircle(accent, 3.dp.toPx(), dot)
        s.lastDrawnFraction = 1f
        return
    }
    if (!cfg.hasDuration) {
        segment(left, right, cy, inactive, thickness)
        if (cfg.isBuffering && !cfg.reduceMotion) {
            drawComet(left, min(left + 96.dp.toPx(), right), cy, thickness, s.shimmer.floatValue, accent)
        }
        s.lastDrawnFraction = 0f
        return
    }

    val fraction = s.displayFraction()
    s.lastDrawnFraction = fraction
    val buffering = cfg.isBuffering
    val handleW = (mix(4f, 3f, fp) + if (buffering) 2f else 0f).dp.toPx()
    val handleH = mix(16f, 30f, f).coerceAtLeast(10f).dp.toPx()
    val gap = mix(3f, 5f, fp).dp.toPx()
    val hx = left + inset + fraction * usable
    val inactiveStart = hx + handleW / 2f + gap
    val activeEnd = hx - handleW / 2f - gap

    // 1. Unplayed track, and the buffering comet running ahead of the stylus.
    segment(inactiveStart, right, cy, inactive, thickness)
    if (buffering && !cfg.reduceMotion) {
        drawComet(inactiveStart, min(inactiveStart + 96.dp.toPx(), right), cy, thickness, s.shimmer.floatValue, accent)
    }

    // 2. Played track: a travelling wave while playing, otherwise a straight line.
    if (amp > 0.05.dp.toPx() && activeEnd - left > lambda) {
        drawWave(s, cache, left, activeEnd, cy, amp, lambda, thickness, accent, rampStart = true)
    } else {
        segment(left, activeEnd, cy, accent, thickness)
    }

    // 3. Stop dot at the very end. It fades as the stylus reaches it.
    val stopX = right - thickness / 2f
    val stopAlpha = ((stopX - (hx + handleW / 2f + gap)) / 12.dp.toPx()).coerceIn(0f, 1f)
    if (stopAlpha > 0f) drawCircle(accent.copy(alpha = stopAlpha), 2.dp.toPx(), Offset(stopX, cy))

    // 4. While grabbed: 10% detents and the "you were here" notch.
    if (fp > 0.01f) {
        val dotRadius = 1.5.dp.toPx() * fp
        val keepOut = handleW / 2f + gap + thickness / 2f
        for (i in 1..9) {
            val dx = left + inset + (i / 10f) * usable
            if (abs(dx - hx) < keepOut) continue
            val color = if (dx < hx) dotOnActive.copy(alpha = 0.55f * fp) else dotOnInactive.copy(alpha = 0.40f * fp)
            drawCircle(color, dotRadius, Offset(dx, cy))
        }
        if (s.isScrubbing) {
            val ox = left + inset + s.originFraction.floatValue * usable
            if (abs(ox - hx) > handleW / 2f + gap) {
                val notchH = (thickness - 4.dp.toPx()).coerceAtLeast(0f)
                if (notchH > 0.5f) {
                    val notchW = 2.dp.toPx()
                    val color = if (ox < hx) dotOnActive.copy(alpha = 0.85f * fp) else notchOnInactive.copy(alpha = 0.55f * fp)
                    drawRoundRect(
                        color = color,
                        topLeft = Offset(ox - notchW / 2f, cy - notchH / 2f),
                        size = Size(notchW, notchH),
                        cornerRadius = CornerRadius(notchW / 2f)
                    )
                }
            }
        }
    }

    // 5. The stylus. Hollow and breathing while buffering.
    if (buffering) {
        val breath = if (cfg.reduceMotion) 1f else 1f + 0.12f * sin(PI.toFloat() * s.shimmer.floatValue)
        val h = handleH * breath
        val topLeft = Offset(hx - handleW / 2f, cy - h / 2f)
        val handleSize = Size(handleW, h)
        drawRoundRect(accent.copy(alpha = 0.20f), topLeft, handleSize, CornerRadius(handleW / 2f))
        drawRoundRect(
            color = accent,
            topLeft = topLeft,
            size = handleSize,
            cornerRadius = CornerRadius(handleW / 2f),
            style = Stroke(width = 1.5.dp.toPx())
        )
    } else {
        drawRoundRect(
            color = accent,
            topLeft = Offset(hx - handleW / 2f, cy - handleH / 2f),
            size = Size(handleW, handleH),
            cornerRadius = CornerRadius(handleW / 2f)
        )
    }
}

private fun DrawScope.drawWave(
    s: ThreadSeekState,
    cache: ThreadDrawCache,
    start: Float,
    end: Float,
    cy: Float,
    amp: Float,
    lambda: Float,
    thickness: Float,
    color: Color,
    rampStart: Boolean
) {
    val x0 = start + thickness / 2f
    val x1 = end - thickness / 2f
    if (x1 <= x0) return
    val path = cache.wavePath
    path.rewind()
    val step = ThreadDims.WAVE_STEP_DP.dp.toPx()
    val phase = s.clock.travelMs / PLAYHEAD_WAVE_PERIOD_MS
    val twoPi = (2.0 * PI).toFloat()
    val rampIn = 0.5f * lambda
    val rampOut = 0.6f * lambda
    var x = x0
    var first = true
    while (true) {
        val xx = min(x, x1)
        val envelope = (if (rampStart) smoothstep(0f, rampIn, xx - start) else 1f) * smoothstep(0f, rampOut, end - xx)
        // Crests travel right, into the stylus.
        val y = cy + envelope * amp * sin(twoPi * (xx / lambda - phase))
        if (first) {
            path.moveTo(xx, y)
            first = false
        } else {
            path.lineTo(xx, y)
        }
        if (xx >= x1) break
        x += step
    }
    drawPath(path, color, style = cache.strokeFor(thickness))
}

private fun DrawScope.drawComet(from: Float, limit: Float, cy: Float, thickness: Float, t: Float, accent: Color) {
    if (limit - from < 8.dp.toPx()) return
    val lead = from + (limit - from) * t
    val fade = (t / 0.15f).coerceIn(0f, 1f) * ((1f - t) / 0.25f).coerceIn(0f, 1f)
    if (fade <= 0f) return
    segment(max(from, lead - 24.dp.toPx()), lead, cy, accent.copy(alpha = 0.10f * fade), thickness)
    segment(max(from, lead - 14.dp.toPx()), lead, cy, accent.copy(alpha = 0.18f * fade), thickness)
    segment(max(from, lead - 6.dp.toPx()), lead, cy, accent.copy(alpha = 0.30f * fade), thickness)
}

// ---------------------------------------------------------------------------------------------
// Loupe, labels and semantics
// ---------------------------------------------------------------------------------------------

@Composable
private fun ThreadLoupe(state: ThreadSeekState) {
    val colors = LocalShabekiColors.current
    val typo = LocalShabekiTypography.current
    val tailX = remember { mutableFloatStateOf(0f) }
    val targetSec by remember(state) {
        derivedStateOf { (state.scrubFraction.floatValue * state.dur / 1000f).toLong() }
    }
    val withHours = state.dur >= 3_600_000L
    val secondary = if (state.snappedToOrigin) {
        "Cancel"
    } else {
        formatSignedDelta(targetSec * 1000L - (state.originMs / 1000L) * 1000L)
    }
    val bodyColor = colors.inverseSurface
    val ink = colors.surfaceContainerLowest
    val reduceMotion = state.config.reduceMotion

    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .layout { measurable, constraints ->
                val placeable = measurable.measure(Constraints())
                val width = constraints.maxWidth
                layout(width, constraints.maxHeight) {
                    val w = width.toFloat()
                    val inset = ThreadDims.Inset.toPx()
                    val left = -state.stretchLeft.floatValue
                    val right = w + state.stretchRight.floatValue
                    val hx = left + inset + state.displayFraction() * ((right - left) - 2f * inset)
                    val x = (hx - placeable.width / 2f).coerceIn(0f, (w - placeable.width).coerceAtLeast(0f))
                    val tailTipY = 5.dp.toPx()
                    val tailH = 6.dp.toPx()
                    val y = tailTipY - tailH - placeable.height
                    tailX.floatValue = hx - x
                    placeable.placeWithLayer(x.roundToInt(), y.roundToInt()) {
                        val l = state.loupe.value
                        if (reduceMotion) {
                            alpha = l.coerceIn(0f, 1f)
                        } else {
                            alpha = (l / 0.4f).coerceIn(0f, 1f)
                            val scale = 0.55f + 0.45f * l
                            scaleX = scale
                            scaleY = scale
                            translationY = (1f - l) * 12.dp.toPx()
                            rotationZ = state.swing.value
                        }
                        transformOrigin = TransformOrigin(
                            (tailX.floatValue / placeable.width.coerceAtLeast(1)).coerceIn(0f, 1f),
                            1f + tailH / placeable.height.coerceAtLeast(1)
                        )
                        shadowElevation = 6.dp.toPx() * l.coerceIn(0f, 1f)
                        shape = RoundedCornerShape(14.dp)
                        clip = false
                    }
                }
            }
            .drawBehind {
                val radius = 14.dp.toPx()
                drawRoundRect(bodyColor, cornerRadius = CornerRadius(radius))
                val tailW = 10.dp.toPx()
                val tailH = 6.dp.toPx()
                val minX = radius + tailW / 2f
                val maxX = (size.width - radius - tailW / 2f).coerceAtLeast(minX)
                val tx = tailX.floatValue.coerceIn(minX, maxX)
                val tail = Path().apply {
                    moveTo(tx - tailW / 2f, size.height - 0.5f)
                    lineTo(tx + tailW / 2f, size.height - 0.5f)
                    lineTo(tx, size.height + tailH)
                    close()
                }
                drawPath(tail, bodyColor)
            }
            .clearAndSetSemantics {}
            .padding(horizontal = 14.dp, vertical = 6.dp)
    ) {
        Text(
            text = formatTimecodeAdaptive(targetSec * 1000L, withHours),
            style = typo.monoBold.copy(
                fontSize = 24.sp,
                lineHeight = 28.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = (-0.2).sp
            ),
            color = ink,
            maxLines = 1,
            softWrap = false
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = secondary,
            style = typo.monoMicro,
            color = ink.copy(alpha = 0.68f),
            maxLines = 1,
            softWrap = false
        )
    }
}

@Composable
private fun ThreadLabelRow(
    state: ThreadSeekState,
    centerMetaText: String?,
    progressLabel: String,
    isLive: Boolean,
    hasDuration: Boolean,
    accent: Color,
    modifier: Modifier = Modifier
) {
    val colors = LocalShabekiColors.current
    val typo = LocalShabekiTypography.current
    val shownSec by remember(state) { derivedStateOf { state.shownPositionMs() / 1000L } }
    val durMs = state.dur
    val withHours = durMs >= 3_600_000L
    val durSec = durMs / 1000L
    val elapsed = formatTimecodeAdaptive(shownSec * 1000L, withHours)
    val remaining = if (isLive || !hasDuration) {
        "--:--"
    } else {
        "-" + formatTimecodeAdaptive((durSec - shownSec).coerceAtLeast(0L) * 1000L, withHours)
    }
    val explicitCenter = centerMetaText?.takeIf { it.isNotBlank() }
    val center = when {
        explicitCenter != null -> explicitCenter
        isLive -> "LIVE"
        !hasDuration -> ""
        else -> {
            val percent by remember(state) {
                derivedStateOf { (state.displayFraction() * 100f).roundToInt().coerceIn(0, 100) }
            }
            "$progressLabel $percent%"
        }
    }

    Layout(
        modifier = modifier.fillMaxWidth(),
        content = {
            Text(
                text = elapsed,
                style = typo.monoBold,
                color = accent,
                maxLines = 1,
                softWrap = false,
                modifier = Modifier.clearAndSetSemantics {}
            )
            Text(
                text = center,
                style = typo.monoMicro.copy(letterSpacing = 0.8.sp),
                color = colors.onSurfaceVariant.copy(alpha = 0.72f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.graphicsLayer {
                    alpha = mix(1f, 0.35f, state.focus.value.coerceIn(0f, 1f))
                }
            )
            Text(
                text = remaining,
                style = typo.monoLabel,
                color = colors.onSurfaceVariant,
                maxLines = 1,
                softWrap = false,
                modifier = Modifier.clearAndSetSemantics {}
            )
        }
    ) { measurables, constraints ->
        val loose = constraints.copy(minWidth = 0, minHeight = 0)
        val start = measurables[0].measure(loose)
        val end = measurables[2].measure(loose)
        val side = max(start.width, end.width)
        val gap = 12.dp.roundToPx()
        val centerMax = constraints.maxWidth - 2 * (side + gap)
        val middle = if (centerMax >= 40.dp.roundToPx()) {
            measurables[1].measure(Constraints(maxWidth = centerMax))
        } else {
            null
        }
        val height = maxOf(start.height, end.height, middle?.height ?: 0)
        layout(constraints.maxWidth, height) {
            start.placeRelative(0, (height - start.height) / 2)
            end.placeRelative(constraints.maxWidth - end.width, (height - end.height) / 2)
            middle?.placeRelative((constraints.maxWidth - middle.width) / 2, (height - middle.height) / 2)
        }
    }
}

@Composable
private fun BoxScope.ThreadSemantics(
    state: ThreadSeekState,
    enabled: Boolean,
    isLive: Boolean,
    hasDuration: Boolean,
    isBuffering: Boolean
) {
    val shownSec by remember(state) { derivedStateOf { state.shownPositionMs() / 1000L } }
    val durSec = state.dur / 1000L
    Box(
        modifier = Modifier
            .matchParentSize()
            .semantics {
                when {
                    !enabled -> {
                        disabled()
                        contentDescription = "Playback position, not playing"
                    }
                    isLive -> {
                        contentDescription = "Live stream, ${spokenDuration(shownSec * 1000L)} played"
                        stateDescription = if (isBuffering) "Buffering" else "Live"
                        progressBarRangeInfo = ProgressBarRangeInfo.Indeterminate
                    }
                    !hasDuration -> {
                        contentDescription =
                            "Playback position, ${spokenDuration(shownSec * 1000L)} elapsed, duration unknown"
                        if (isBuffering) stateDescription = "Buffering"
                        progressBarRangeInfo = ProgressBarRangeInfo.Indeterminate
                    }
                    else -> {
                        val remainingSec = (durSec - shownSec).coerceAtLeast(0L)
                        contentDescription = "Playback position, ${spokenDuration(shownSec * 1000L)} elapsed, " +
                            "${spokenDuration(remainingSec * 1000L)} remaining"
                        if (isBuffering) stateDescription = "Buffering"
                        progressBarRangeInfo = ProgressBarRangeInfo(
                            current = shownSec.toFloat().coerceIn(0f, durSec.toFloat()),
                            range = 0f..durSec.toFloat()
                        )
                        setProgress(label = "Seek") { value ->
                            state.commitSeek((value * 1000f / state.dur.toFloat()).coerceIn(0f, 1f), withGlide = true)
                            true
                        }
                        customActions = listOf(
                            CustomAccessibilityAction("Back 10 seconds") {
                                state.seekBy(-10_000L)
                                true
                            },
                            CustomAccessibilityAction("Forward 10 seconds") {
                                state.seekBy(10_000L)
                                true
                            }
                        )
                    }
                }
            }
    )
}

// ---------------------------------------------------------------------------------------------
// Time formatting
// ---------------------------------------------------------------------------------------------

private fun Long.pad2(): String = toString().padStart(2, '0')

/** "MM:SS", or "H:MM:SS" when [withHours] is true. */
private fun formatTimecodeAdaptive(ms: Long, withHours: Boolean): String {
    if (!withHours) return formatTimecode(ms)
    val total = (ms / 1000L).coerceAtLeast(0L)
    return "${total / 3600L}:${((total % 3600L) / 60L).pad2()}:${(total % 60L).pad2()}"
}

/** "+0:38", "-1:10", "+1:02:05". */
private fun formatSignedDelta(ms: Long): String {
    val sign = if (ms < 0L) "-" else "+"
    val total = abs(ms) / 1000L
    val hours = total / 3600L
    val minutes = (total % 3600L) / 60L
    val seconds = total % 60L
    return if (hours > 0L) "$sign$hours:${minutes.pad2()}:${seconds.pad2()}" else "$sign$minutes:${seconds.pad2()}"
}

/** "1 hour 2 minutes 5 seconds", "1 minute 42 seconds", "0 seconds". */
private fun spokenDuration(ms: Long): String {
    val total = (ms / 1000L).coerceAtLeast(0L)
    if (total == 0L) return "0 seconds"
    val hours = total / 3600L
    val minutes = (total % 3600L) / 60L
    val seconds = total % 60L
    val parts = ArrayList<String>(3)
    if (hours > 0L) parts += spokenUnit(hours, "hour")
    if (minutes > 0L) parts += spokenUnit(minutes, "minute")
    if (seconds > 0L) parts += spokenUnit(seconds, "second")
    return parts.joinToString(" ")
}

private fun spokenUnit(count: Long, word: String): String = if (count == 1L) "1 $word" else "$count ${word}s"

