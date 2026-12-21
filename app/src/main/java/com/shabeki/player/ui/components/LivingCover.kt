package com.shabeki.player.ui.components

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Handler
import android.os.HandlerThread
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.input.pointer.util.addPointerInputChange
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.shabeki.player.data.model.SourceType
import com.shabeki.player.data.model.Track
import com.shabeki.player.ui.theme.LocalShabekiColors
import com.shabeki.player.ui.theme.LocalShabekiTypography
import com.shabeki.player.ui.theme.forScript
import com.shabeki.player.ui.theme.stylizeScriptText
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import androidx.compose.ui.unit.Dp

private const val JACKET_CORNER_DP = 8
private const val RECORD_DEG_PER_SEC = 66f
private const val CAMERA_DISTANCE = 14f

/** Smallest change in the phone-tilt reading that is worth redrawing the jacket for (of a -1..1 range). */
private const val TILT_PUBLISH_STEP = 0.004f

/** The shake-it-once hint plays the first time the deck opens in a process, then never again. */
private var jacketTeaserShown = false

/**
 * The Cover deck of Now playing: a jacket you can hold.
 *
 * - The jacket leans toward your finger (and drifts with the phone), with a catchlight that slides
 *   across the gloss and layers inside the art that move at different depths.
 * - Tap it to turn it over: the back cover lists the queue like a printed tracklist.
 * - Swipe it away to skip; the next jacket drops in from the side like flipping through a crate.
 * - The record slides out of the sleeve while music plays and tucks back in on pause. Its label
 *   carries the album art, and the light on the vinyl stays put while the disc turns beneath it.
 */
@Composable
fun LivingCoverDeck(
    track: Track?,
    queue: List<Track>,
    isPlaying: Boolean,
    resolveCoverResId: (String?) -> Int,
    albumSeedColor: Color?,
    onSkipPrevious: () -> Unit,
    onSkipNext: () -> Unit,
    onOpenQueue: () -> Unit,
    modifier: Modifier = Modifier,
    maxJacketSize: Dp = 292.dp
) {
    val colors = LocalShabekiColors.current
    val uiDensity = LocalDensity.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val reduceMotion = rememberReduceMotion()
    val heroReady = rememberNowPlayingHeroImageReady()

    // Latest values for the long-lived gesture and effect coroutines below.
    val trackIdState = rememberUpdatedState(track?.id)
    val queueState = rememberUpdatedState(queue)
    val playingState = rememberUpdatedState(isPlaying)
    val nextState = rememberUpdatedState(onSkipNext)
    val prevState = rememberUpdatedState(onSkipPrevious)
    val reduceState = rememberUpdatedState(reduceMotion)

    val slide = remember { Animatable(if (isPlaying) 1f else 0f) } // record emergence, 0..1
    val flip = remember { Animatable(0f) } // degrees, 0 front .. 180 back
    val press = remember { Animatable(0f) } // finger-down depth
    val pressTilt = remember { Animatable(Offset.Zero, Offset.VectorConverter) }
    val dragX = remember { Animatable(0f) } // swipe offset in px
    val swap = remember { Animatable(1f) } // incoming jacket progress
    val pulse = remember { Animatable(0f) } // same-album track change nudge
    var flipped by remember { mutableStateOf(false) }
    var shown by remember { mutableStateOf(track) }
    var leaving by remember { mutableStateOf<Track?>(null) }
    var swapDir by remember { mutableIntStateOf(1) }
    val pendingSwipeDir = remember { intArrayOf(0) }

    // Parked (kept built behind Home between opens of Now Playing): nothing below runs per frame.
    val parked = LocalNowPlayingParked.current
    val parkedState = rememberUpdatedState(parked)
    val sensorTilt = rememberSensorTilt(enabled = !reduceMotion && !parked)
    var clock by remember { mutableFloatStateOf(0f) }
    var recordAngle by remember { mutableFloatStateOf(0f) }
    val recordVelocity = remember { floatArrayOf(0f) }
    val floatAmp = animateFloatAsState(
        targetValue = if (isPlaying && !reduceMotion) 1f else 0f,
        animationSpec = tween(700),
        label = "jacketFloat"
    )

    // Everything that can lean the jacket, folded into one -1..1 vector read in draw phases only.
    val tilt: () -> Offset = remember {
        {
            val a = floatAmp.value
            val s = sensorTilt.value
            val p = pressTilt.value
            Offset(
                (p.x + s.x * 0.7f + sin(clock * 0.85f) * 0.20f * a).coerceIn(-1f, 1f),
                (p.y + s.y * 0.7f + cos(clock * 0.65f + 1.1f) * 0.16f * a).coerceIn(-1f, 1f)
            )
        }
    }

    // Record turntable physics: spins up and coasts down; the loop ends once it is at rest.
    LaunchedEffect(isPlaying, parked) {
        // Parked: the record waits, and carries on at its speed on the next open.
        if (parked) return@LaunchedEffect
        var last = 0L
        while (true) {
            val target = if (isPlaying) RECORD_DEG_PER_SEC else 0f
            withFrameNanos { now ->
                if (last != 0L) {
                    val dt = ((now - last) / 1_000_000_000f).coerceIn(0f, 0.05f)
                    val k = if (target > recordVelocity[0]) 2.4f else 1.5f
                    recordVelocity[0] += (target - recordVelocity[0]) * (dt * k).coerceAtMost(1f)
                    if (!isPlaying && recordVelocity[0] < 0.25f) recordVelocity[0] = 0f
                    recordAngle = (recordAngle + recordVelocity[0] * dt) % 360f
                    clock = (clock + dt) % 3600f
                }
                last = now
            }
            if (!isPlaying && recordVelocity[0] == 0f) break
        }
    }

    // The record glides out of the sleeve on play and tucks back in on pause.
    LaunchedEffect(isPlaying) {
        slide.animateTo(
            targetValue = if (isPlaying) 1f else 0f,
            animationSpec = if (reduceState.value) {
                tween(180)
            } else {
                spring(dampingRatio = 0.74f, stiffness = if (isPlaying) 120f else 170f)
            }
        )
    }

    // A new track: the old jacket leaves, the new one drops in, the record re-seats.
    LaunchedEffect(track?.id) {
        val incoming = track
        val outgoing = shown
        if (incoming?.id == outgoing?.id) {
            shown = incoming
            return@LaunchedEffect
        }
        val swiped = pendingSwipeDir[0] != 0
        val dir = if (swiped) pendingSwipeDir[0] else directionBetween(outgoing, incoming, queueState.value)
        pendingSwipeDir[0] = 0
        val sameCover = coverIdentity(outgoing) == coverIdentity(incoming)
        shown = incoming
        if (reduceState.value || parkedState.value || flipped || flip.isRunning) {
            leaving = null
            dragX.snapTo(0f)
            swap.snapTo(1f)
            return@LaunchedEffect
        }
        if (sameCover && !swiped) {
            leaving = null
            pulse.snapTo(0f)
            pulse.animateTo(1f, tween(620))
            return@LaunchedEffect
        }
        swapDir = dir
        leaving = if (swiped) null else outgoing
        dragX.snapTo(0f)
        swap.snapTo(0f)
        if (playingState.value) {
            launch {
                slide.animateTo(0.28f, tween(150))
                slide.animateTo(1f, spring(dampingRatio = 0.7f, stiffness = 130f))
            }
        }
        swap.animateTo(1f, spring(dampingRatio = 0.8f, stiffness = 190f))
        leaving = null
    }

    // One gentle sway the first time the deck opens, so the tilt is discoverable.
    LaunchedEffect(Unit) {
        if (!jacketTeaserShown && !reduceState.value) {
            delay(1200)
            jacketTeaserShown = true
            pressTilt.animateTo(Offset(0.85f, -0.25f), spring(dampingRatio = 0.9f, stiffness = 70f))
            pressTilt.animateTo(Offset.Zero, spring(dampingRatio = 0.38f, stiffness = 110f))
        }
    }

    // Only the latest turn may run: a quick second tap must not be overtaken by the first one's launch.
    val flipJob = remember { arrayOfNulls<Job>(1) }

    // A parked deck comes back showing its front, at rest: that is what the flying cover lands on.
    LaunchedEffect(parked) {
        if (!parked) return@LaunchedEffect
        flipJob[0]?.cancel()
        flipped = false
        flip.snapTo(0f)
        press.snapTo(0f)
        pressTilt.snapTo(Offset.Zero)
        dragX.snapTo(0f)
    }

    fun toggleFlip() {
        flipped = !flipped
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        val target = if (flipped) 180f else 0f
        flipJob[0]?.cancel()
        flipJob[0] = scope.launch {
            if (reduceState.value) {
                flip.snapTo(target)
            } else {
                // Turning to the back builds the back first (a tracklist of text). Starting the spring
                // only after that frame keeps the build from eating the first frames of the turn, which
                // showed as a stutter at the start.
                if (target > 0f) {
                    withFrameNanos { }
                    withFrameNanos { }
                }
                flip.animateTo(target, spring(dampingRatio = 0.7f, stiffness = 95f))
            }
        }
    }

    fun commitSwipe(dir: Int, widthPx: Float) {
        scope.launch {
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            pendingSwipeDir[0] = dir
            val startId = trackIdState.value
            dragX.animateTo(-dir * widthPx * 1.15f, tween(150, easing = FastOutLinearInEasing))
            if (dir > 0) nextState.value() else prevState.value()
            val changed = withTimeoutOrNull(900L) {
                snapshotFlow { trackIdState.value }.first { it != startId }
            } != null
            if (!changed) {
                pendingSwipeDir[0] = 0
                dragX.animateTo(0f, spring(dampingRatio = 0.7f, stiffness = 260f))
            }
        }
    }

    BoxWithConstraints(modifier = modifier.fillMaxWidth()) {
        val jacketDp = (maxWidth * 0.74f).coerceAtMost(maxJacketSize.coerceIn(120.dp, 292.dp))
        val recordDp = jacketDp * 0.94f
        val jacketPx = with(uiDensity) { jacketDp.toPx() }
        val recordPx = with(uiDensity) { recordDp.toPx() }
        val restPx = with(uiDensity) { 12.dp.toPx() }
        val bleedPx = with(uiDensity) { 14.dp.toPx() }
        val containerPx = constraints.maxWidth.toFloat()
        // Half the record slides out from behind the jacket, enough to show its label. On narrow phones
        // the pair may lean a little into the screen margins so the jacket keeps its size.
        val maxOutPx = min(
            recordPx * 0.5f,
            (containerPx + bleedPx * 2f - jacketPx).coerceAtLeast(restPx)
        )
        val outPx: () -> Float = { restPx + (maxOutPx - restPx) * slide.value }
        val isDark = colors.isDark

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(jacketDp + 14.dp)
        ) {
            VinylRecord(
                track = shown,
                resolveCoverResId = resolveCoverResId,
                angle = { recordAngle },
                tilt = tilt,
                modifier = Modifier
                    .size(recordDp)
                    .align(Alignment.CenterStart)
                    .offset {
                        IntOffset(((containerPx + jacketPx + outPx()) / 2f - recordPx).roundToInt(), 0)
                    }
                    .graphicsLayer {
                        val t = tilt()
                        translationX = -t.x * 7.dp.toPx()
                        translationY = -t.y * 4.dp.toPx()
                    }
            )

            Box(
                modifier = Modifier
                    .size(jacketDp)
                    .align(Alignment.CenterStart)
                    .offset { IntOffset(((containerPx - jacketPx - outPx()) / 2f).roundToInt(), 0) }
                    .nowPlayingHeroTarget(cornerRadius = JACKET_CORNER_DP.dp, targetSizePx = 1024, elevation = 24.dp)
                    .pointerInput(Unit) {
                        val slop = viewConfiguration.touchSlop
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false)
                            val w = size.width.toFloat()
                            val h = size.height.toFloat()
                            fun norm(pos: Offset) = Offset(
                                ((pos.x / w) * 2f - 1f).coerceIn(-1f, 1f),
                                ((pos.y / h) * 2f - 1f).coerceIn(-1f, 1f)
                            )
                            scope.launch { press.animateTo(1f, spring(dampingRatio = 0.7f, stiffness = 520f)) }
                            scope.launch {
                                pressTilt.animateTo(norm(down.position), spring(dampingRatio = 0.85f, stiffness = 380f))
                            }
                            val tracker = VelocityTracker()
                            tracker.addPointerInputChange(down)
                            var mode = 0 // 0 undecided, 1 horizontal swipe, 2 handed to a parent
                            var totalDx = 0f
                            var totalDy = 0f
                            var released = false
                            var cancelled = false
                            var lastChange: PointerInputChange = down
                            while (!released && !cancelled) {
                                val event = awaitPointerEvent()
                                val change = event.changes.firstOrNull { it.id == down.id }
                                if (change == null) {
                                    cancelled = true
                                } else {
                                    lastChange = change
                                    if (change.isConsumed && mode != 1) {
                                        cancelled = true
                                    } else {
                                        tracker.addPointerInputChange(change)
                                        if (!change.pressed) {
                                            released = true
                                        } else {
                                            val delta = change.positionChange()
                                            if (mode == 0) {
                                                totalDx += delta.x
                                                totalDy += delta.y
                                                if (abs(totalDx) > slop && abs(totalDx) > abs(totalDy) && !flipped) {
                                                    mode = 1
                                                } else if (abs(totalDy) > slop) {
                                                    mode = 2
                                                }
                                            }
                                            when (mode) {
                                                1 -> {
                                                    change.consume()
                                                    scope.launch {
                                                        dragX.snapTo((dragX.value + delta.x * 0.85f).coerceIn(-w, w))
                                                    }
                                                }
                                                2 -> cancelled = true
                                                else -> scope.launch {
                                                    pressTilt.animateTo(
                                                        norm(change.position),
                                                        spring(dampingRatio = 0.9f, stiffness = 420f)
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                            val moved = lastChange.position - down.position
                            // A short tap that stays put turns the jacket over (below).
                            val isTap = released && mode == 0 &&
                                lastChange.uptimeMillis - down.uptimeMillis < 380L &&
                                moved.getDistance() <= slop
                            scope.launch { press.animateTo(0f, spring(dampingRatio = 0.5f, stiffness = 300f)) }
                            // Letting go of a drag springs the jacket back with a little wobble; a tap is about
                            // to turn it over, and the wobble would shake the jacket as it turns.
                            scope.launch {
                                pressTilt.animateTo(
                                    Offset.Zero,
                                    if (isTap) {
                                        spring(dampingRatio = 0.9f, stiffness = 260f)
                                    } else {
                                        spring(dampingRatio = 0.42f, stiffness = 140f)
                                    }
                                )
                            }
                            // A very quick flick can arrive as little more than a down and an up, so judge it
                            // by where the finger ended rather than by the moves in between.
                            var flickDx = 0f
                            if (released && mode == 0 && !flipped &&
                                abs(moved.x) > slop * 2f && abs(moved.x) > abs(moved.y) * 1.2f
                            ) {
                                mode = 1
                                flickDx = (moved.x * 0.85f).coerceIn(-w, w)
                            }
                            if (mode == 1) {
                                val vx = tracker.calculateVelocity().x
                                val d = if (flickDx != 0f) flickDx else dragX.value
                                val commit = released && !flipped && (
                                    abs(d) > w * 0.24f || (abs(vx) > 1100f && vx * d > 0f && abs(d) > w * 0.05f)
                                    )
                                if (commit) {
                                    commitSwipe(if (d < 0f) 1 else -1, w)
                                } else {
                                    scope.launch { dragX.animateTo(0f, spring(dampingRatio = 0.62f, stiffness = 320f)) }
                                }
                            } else if (isTap) {
                                toggleFlip()
                            }
                        }
                    }
                    .semantics {
                        contentDescription = track?.let { "Cover of ${it.album.ifBlank { it.title }}" } ?: "Cover"
                        onClick(label = if (flipped) "Show the front" else "Turn the cover over") {
                            toggleFlip()
                            true
                        }
                    }
            ) {
                // Everything that leans and turns lives in this one layer.
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            val t = tilt()
                            val f = flip.value
                            val lift = sin(f * (PI.toFloat() / 180f)).coerceAtLeast(0f)
                            val s = 1f + 0.06f * lift - 0.014f * press.value +
                                0.022f * sin(pulse.value * PI.toFloat())
                            rotationY = t.x * 10f + f
                            rotationX = -t.y * 8f
                            scaleX = s
                            scaleY = s
                            cameraDistance = CAMERA_DISTANCE * density
                        }
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            // The faces swap when the jacket is edge-on, which includes the lean the phone's
                            // tilt adds to the turn; swapping at 90 degrees of the turn alone would flash the
                            // wrong face, back to front, for a few frames at the middle.
                            .graphicsLayer { alpha = if (flip.value + tilt().x * 10f <= 90f) 1f else 0f }
                    ) {
                        leaving?.let { old ->
                            JacketCard(
                                track = old,
                                resolveCoverResId = resolveCoverResId,
                                tilt = tilt,
                                isDark = isDark,
                                onImageReady = null,
                                onFlip = ::toggleFlip,
                                transform = {
                                    val w = size.width
                                    val p = swap.value.coerceIn(0f, 1f)
                                    val d = swapDir.toFloat()
                                    translationX = -d * p * w * 0.5f
                                    rotationY = d * p * 36f
                                    val sc = 1f - 0.08f * p
                                    scaleX = sc
                                    scaleY = sc
                                    alpha = 1f - smoothStep(0.1f, 0.8f, p)
                                    cameraDistance = CAMERA_DISTANCE * density
                                }
                            )
                        }
                        JacketCard(
                            track = shown,
                            resolveCoverResId = resolveCoverResId,
                            tilt = tilt,
                            isDark = isDark,
                            onImageReady = heroReady,
                            onFlip = ::toggleFlip,
                            transform = {
                                val w = size.width
                                val p = swap.value
                                val d = swapDir.toFloat()
                                val drag = dragX.value
                                val enter = 1f - p.coerceIn(0f, 1f)
                                translationX = d * enter * w * 0.55f + drag
                                rotationY = -d * enter * 34f - (drag / w) * 18f
                                rotationZ = (drag / w) * 7f
                                val sc = 0.9f + 0.1f * p.coerceIn(0f, 1f)
                                scaleX = sc
                                scaleY = sc
                                alpha = smoothStep(0f, 0.45f, p) *
                                    (1f - smoothStep(0.62f, 1.1f, abs(drag) / w))
                                cameraDistance = CAMERA_DISTANCE * density
                            }
                        )
                    }
                    if (flipped || flip.isRunning) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .graphicsLayer {
                                    rotationY = 180f
                                    alpha = if (flip.value + tilt().x * 10f > 90f) 1f else 0f
                                }
                                .jacketShadow(NoTilt, isDark)
                        ) {
                            JacketBack(
                                track = shown,
                                queue = queue,
                                isPlaying = isPlaying,
                                seed = albumSeedColor,
                                onOpenQueue = onOpenQueue,
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Draws a face of the jacket (the front art or the printed back) into a texture of its own first.
 * Turning or leaning the jacket then only moves that texture. Clipping the live content to rounded
 * corners while it is tilted in 3D made the GPU rebuild the clip for every frame, which cost about
 * 35 ms a frame on the test phone and was the whole stutter of turning the cover over. Place it
 * before the face's own clip, so the clip is applied flat inside the texture.
 */
private fun Modifier.faceTexture(): Modifier =
    graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }

/** One jacket in the front stack: carries its own soft shadow so the shadow travels with it. */
@Composable
private fun JacketCard(
    track: Track?,
    resolveCoverResId: (String?) -> Int,
    tilt: () -> Offset,
    isDark: Boolean,
    onImageReady: (() -> Unit)?,
    onFlip: () -> Unit,
    transform: GraphicsLayerScope.() -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer(transform)
            .jacketShadow(tilt, isDark)
    ) {
        JacketFront(
            track = track,
            resolveCoverResId = resolveCoverResId,
            tilt = tilt,
            onImageReady = onImageReady,
            onFlip = onFlip,
            modifier = Modifier.fillMaxSize()
        )
    }
}

@Composable
private fun JacketFront(
    track: Track?,
    resolveCoverResId: (String?) -> Int,
    tilt: () -> Offset,
    onImageReady: (() -> Unit)?,
    onFlip: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalShabekiColors.current
    val typo = LocalShabekiTypography.current
    val shape = RoundedCornerShape(JACKET_CORNER_DP.dp)
    val editionTag = remember(track?.sourceType, track?.catalogNumber) {
        if (track?.sourceType == SourceType.ARCHIVE_ORG) {
            track.catalogNumber.takeIf { it.isNotBlank() } ?: "HI-RES"
        } else {
            null
        }
    }

    Box(modifier = modifier.faceTexture().clip(shape).background(colors.surfaceContainer)) {
        // The art sits slightly behind the glass: it shifts against the frame as the jacket leans.
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    val t = tilt()
                    val lean = maxOf(abs(t.x), abs(t.y))
                    val s = 1f + 0.06f * lean
                    scaleX = s
                    scaleY = s
                    translationX = -t.x * size.width * 0.028f
                    translationY = -t.y * size.height * 0.028f
                }
        ) {
            TrackCoverImage(
                track = track,
                resolveCoverResId = resolveCoverResId,
                contentDescription = track?.album ?: "Cover",
                targetSizePx = 1024,
                onImageReady = onImageReady,
                richFallback = true,
                richParallax = tilt
            )
        }

        // Gloss catchlight, a slim moving sheen band, the spine crease, and a hairline edge. In a
        // layer of its own, so its per-frame redraw never re-records the art and type beneath it.
        Canvas(modifier = Modifier.fillMaxSize().graphicsLayer()) {
            val t = tilt()
            val w = size.width
            val h = size.height
            drawRect(
                brush = Brush.radialGradient(
                    colors = listOf(Color.White.copy(alpha = 0.20f), Color.Transparent),
                    center = Offset(w * (0.5f - t.x * 0.55f), h * (0.30f - t.y * 0.45f)),
                    radius = w * 0.9f
                )
            )
            val bandX = w * (0.5f - t.x * 1.1f)
            drawRect(
                brush = Brush.linearGradient(
                    0f to Color.Transparent,
                    0.5f to Color.White.copy(alpha = 0.085f),
                    1f to Color.Transparent,
                    start = Offset(bandX - w * 0.32f, 0f),
                    end = Offset(bandX + w * 0.32f, h)
                )
            )
            val spine = 14.dp.toPx()
            drawRect(
                brush = Brush.horizontalGradient(
                    colors = listOf(Color.Black.copy(alpha = 0.24f), Color.Transparent),
                    startX = 0f,
                    endX = spine
                ),
                size = Size(spine, h)
            )
            drawLine(
                color = Color.White.copy(alpha = 0.06f),
                start = Offset(spine * 0.9f, 0f),
                end = Offset(spine * 0.9f, h),
                strokeWidth = 1.dp.toPx()
            )
            drawRect(color = Color.White.copy(alpha = 0.10f), style = Stroke(width = 1.dp.toPx()))
        }

        // Obi strip, only for archival hi-res pressings.
        if (!editionTag.isNullOrBlank()) {
            Box(
                modifier = Modifier
                    .fillMaxHeight()
                    .width(24.dp)
                    .background(Color(0xFF141B1A).copy(alpha = 0.90f))
                    .padding(vertical = 12.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = editionTag.uppercase(),
                    color = colors.primary,
                    style = typo.monoMicro.copy(fontSize = 8.sp, letterSpacing = 1.4.sp),
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier.graphicsLayer { rotationZ = -90f }
                )
            }
        }

        // Top corner: the generated jackets print their catalogue tag in the bottom one.
        Box(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(8.dp)
                .shabekiTactilePress(pressedScale = 0.9f)
                .size(30.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(Color.Black.copy(alpha = 0.40f))
                .clickable(role = Role.Button, onClickLabel = "Turn the cover over", onClick = onFlip),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = ShabekiIcons.Flip,
                contentDescription = null,
                tint = Color.White.copy(alpha = 0.92f),
                modifier = Modifier.size(17.dp)
            )
        }
    }
}

/** The printed back of the jacket: the queue as a tracklist, or liner notes for a lone track. */
@Composable
private fun JacketBack(
    track: Track?,
    queue: List<Track>,
    isPlaying: Boolean,
    seed: Color?,
    onOpenQueue: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalShabekiColors.current
    val typo = LocalShabekiTypography.current
    val shape = RoundedCornerShape(JACKET_CORNER_DP.dp)
    val paper = remember(colors.surfaceContainerHigh, seed) {
        if (seed != null) lerp(colors.surfaceContainerHigh, seed, 0.08f) else colors.surfaceContainerHigh
    }
    val title = track?.title.orEmpty()
    val artist = track?.artist.orEmpty()

    BoxWithConstraints(
        modifier = modifier
            .faceTexture()
            .clip(shape)
            .background(paper)
            .border(1.dp, colors.outlineVariant.copy(alpha = 0.6f), shape)
    ) {
        val rowHeight = 22.dp
        val currentIdx = remember(queue, track?.id) { queue.indexOfFirst { it.id == track?.id } }
        val showList = queue.size > 1 && currentIdx >= 0

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 14.dp, vertical = 12.dp)
        ) {
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "Now playing",
                    style = typo.monoMicro.copy(fontSize = 11.sp, letterSpacing = 0.6.sp),
                    color = colors.primary,
                    maxLines = 1
                )
                Spacer(modifier = Modifier.weight(1f))
                val catalog = track?.catalogNumber.orEmpty()
                if (catalog.isNotBlank()) {
                    Text(
                        text = catalog,
                        style = typo.monoMicro.copy(fontSize = 11.sp, letterSpacing = 0.6.sp),
                        color = colors.outline,
                        maxLines = 1
                    )
                }
            }
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = stylizeScriptText(title, useSerif = true),
                style = typo.trackHeadline.copy(
                    fontSize = 20.sp,
                    lineHeight = 24.sp,
                    fontStyle = FontStyle.Italic
                ).forScript(title, useSerif = true),
                color = colors.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            if (artist.isNotBlank()) {
                Text(
                    text = stylizeScriptText(artist),
                    style = typo.body.copy(fontSize = 13.sp, lineHeight = 18.sp).forScript(artist),
                    color = colors.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            HorizontalDivider(thickness = 1.dp, color = colors.outlineVariant.copy(alpha = 0.7f))
            Spacer(modifier = Modifier.height(4.dp))

            // Whatever room is left between the header and the footer; the tracklist and the liner
            // note size themselves to it, so tall script text or large fonts never crowd the footer.
            BoxWithConstraints(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .clipToBounds()
            ) {
                // Read once here: inside the Columns below this scope is no longer the implicit receiver.
                val areaHeight = maxHeight
                if (showList) {
                    val rows = ((areaHeight - 22.dp) / rowHeight).toInt().coerceIn(1, 8)
                    val start = (currentIdx - 1).coerceIn(0, (queue.size - rows).coerceAtLeast(0))
                    val window = queue.subList(start, min(queue.size, start + rows))
                    Column {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(4.dp))
                                .clickable(role = Role.Button, onClickLabel = "Open queue", onClick = onOpenQueue)
                        ) {
                            window.forEachIndexed { i, item ->
                                BackTrackRow(
                                    number = start + i + 1,
                                    item = item,
                                    isCurrent = item.id == track?.id,
                                    isPlaying = isPlaying,
                                    modifier = Modifier.height(rowHeight)
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = "${currentIdx + 1} of ${queue.size} in the queue",
                            style = typo.monoMicro.copy(fontSize = 12.sp),
                            color = colors.onSurfaceVariant,
                            maxLines = 1
                        )
                    }
                } else {
                    Column {
                        val album = track?.album.orEmpty()
                        val hasAlbum = album.isNotBlank() && album != title
                        if (hasAlbum) {
                            Text(
                                text = stylizeScriptText(album),
                                style = typo.body.copy(fontSize = 13.sp).forScript(album),
                                color = colors.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        val note = track?.linerNote.orEmpty()
                        if (note.isNotBlank()) {
                            Spacer(modifier = Modifier.height(6.dp))
                            val noteLines = ((areaHeight - if (hasAlbum) 28.dp else 6.dp) / 19.dp)
                                .toInt()
                                .coerceIn(1, 5)
                            Text(
                                text = note,
                                style = typo.editorialSubhead.copy(
                                    fontSize = 14.sp,
                                    lineHeight = 19.sp,
                                    fontStyle = FontStyle.Italic,
                                    fontWeight = FontWeight.Normal
                                ),
                                color = colors.onSurfaceVariant,
                                maxLines = noteLines,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
                Column {
                    val year = track?.yearLabel.orEmpty()
                    if (year.isNotBlank()) {
                        Text(
                            text = year,
                            style = typo.monoMicro.copy(fontSize = 12.sp),
                            color = colors.onSurfaceVariant,
                            maxLines = 1
                        )
                    }
                    Text(
                        text = sourceLabel(track?.sourceType),
                        style = typo.monoMicro.copy(fontSize = 12.sp),
                        color = colors.onSurfaceVariant,
                        maxLines = 1
                    )
                }
                Spacer(modifier = Modifier.weight(1f))
                Barcode(
                    seed = track?.id.orEmpty(),
                    color = colors.onSurface.copy(alpha = 0.6f),
                    modifier = Modifier.size(width = 54.dp, height = 20.dp)
                )
            }
        }
    }
}

@Composable
private fun BackTrackRow(
    number: Int,
    item: Track,
    isCurrent: Boolean,
    isPlaying: Boolean,
    modifier: Modifier = Modifier
) {
    val colors = LocalShabekiColors.current
    val typo = LocalShabekiTypography.current
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(modifier = Modifier.width(24.dp), contentAlignment = Alignment.CenterStart) {
            if (isCurrent) {
                AnimatedEqualizerBars(
                    isPlaying = isPlaying,
                    color = colors.primary,
                    modifier = Modifier.size(width = 12.dp, height = 11.dp)
                )
            } else {
                Text(
                    text = number.toString().padStart(2, '0'),
                    style = typo.monoMicro.copy(fontSize = 12.sp),
                    color = colors.outline,
                    maxLines = 1
                )
            }
        }
        Text(
            text = stylizeScriptText(item.title),
            style = typo.body.copy(
                fontSize = 13.sp,
                lineHeight = 18.sp,
                fontWeight = if (isCurrent) FontWeight.SemiBold else FontWeight.Normal
            ).forScript(item.title),
            color = if (isCurrent) colors.primary else colors.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        if (item.durationMs > 0L && !item.isLiveStream) {
            Text(
                text = formatTimecode(item.durationMs),
                style = typo.monoMicro.copy(fontSize = 12.sp),
                color = colors.onSurfaceVariant,
                maxLines = 1,
                modifier = Modifier.padding(start = 8.dp)
            )
        }
    }
}

@Composable
private fun Barcode(seed: String, color: Color, modifier: Modifier = Modifier) {
    val bars = remember(seed) {
        var h = seed.hashCode().toLong() xor 0x5DEECE66DL
        List(26) {
            h = h * 6364136223846793005L + 1442695040888963407L
            1 + ((h ushr 33) % 3).toInt()
        }
    }
    Canvas(modifier = modifier) {
        val unit = size.width / (bars.sum() + bars.size)
        var x = 0f
        bars.forEach { units ->
            drawRect(color = color, topLeft = Offset(x, 0f), size = Size(units * unit, size.height))
            x += (units + 1) * unit
        }
    }
}

/**
 * Black vinyl with a cover-art label. The disc turns, but its light does not: the highlight wedges
 * are drawn in a separate layer that only responds to tilt, which is how real vinyl behaves.
 */
@Composable
private fun VinylRecord(
    track: Track?,
    resolveCoverResId: (String?) -> Int,
    angle: () -> Float,
    tilt: () -> Offset,
    modifier: Modifier = Modifier
) {
    val colors = LocalShabekiColors.current
    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        // The grooves never change, so they are drawn once into a layer of their own that the GPU
        // keeps; the moving light above redraws every frame without touching them.
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
        ) { drawRecordBody() }
        Canvas(modifier = Modifier.fillMaxSize().graphicsLayer()) { drawRecordSheen(tilt()) }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer { rotationZ = angle() },
            contentAlignment = Alignment.Center
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) { drawRecordScuffs() }
            Box(
                modifier = Modifier
                    .fillMaxSize(0.38f)
                    .clip(CircleShape)
                    .background(colors.surfaceContainerHigh)
            ) {
                AnimatedContent(
                    targetState = track,
                    contentKey = { coverIdentity(it) },
                    transitionSpec = { fadeIn(tween(300)) togetherWith fadeOut(tween(220)) },
                    label = "recordLabelArt"
                ) { labelTrack ->
                    TrackCoverImage(
                        track = labelTrack,
                        resolveCoverResId = resolveCoverResId,
                        contentDescription = null,
                        targetSizePx = 240,
                        showPlaceholder = false,
                        richFallback = true
                    )
                }
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val r = size.minDimension / 2f
                    drawCircle(color = Color.Black.copy(alpha = 0.10f))
                    drawCircle(
                        color = Color.White.copy(alpha = 0.22f),
                        radius = r - 1.dp.toPx(),
                        style = Stroke(width = 1.dp.toPx())
                    )
                    drawCircle(
                        color = Color.Black.copy(alpha = 0.22f),
                        radius = r * 0.68f,
                        style = Stroke(width = 0.6.dp.toPx())
                    )
                    drawCircle(color = colors.surface, radius = r * 0.07f)
                    drawCircle(
                        color = Color.Black.copy(alpha = 0.5f),
                        radius = r * 0.07f,
                        style = Stroke(width = 0.8.dp.toPx())
                    )
                }
            }
        }
    }
}

private fun DrawScope.drawRecordBody() {
    val c = center
    val r = size.minDimension / 2f
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(Color(0xFF1A1E1D), Color(0xFF0B0E0D), Color(0xFF040606)),
            center = c,
            radius = r
        ),
        radius = r,
        center = c
    )
    val hair = 0.6.dp.toPx()
    val step = 2.6.dp.toPx()
    var ring = r * 0.46f
    var index = 0
    while (ring < r * 0.965f) {
        drawCircle(
            color = Color.White.copy(alpha = if (index % 4 == 0) 0.10f else 0.04f),
            radius = ring,
            center = c,
            style = Stroke(width = hair)
        )
        ring += step
        index++
    }
    for (gap in floatArrayOf(0.60f, 0.74f, 0.86f)) {
        drawCircle(
            color = Color.Black.copy(alpha = 0.55f),
            radius = r * gap,
            center = c,
            style = Stroke(width = 2.2.dp.toPx())
        )
        drawCircle(
            color = Color.White.copy(alpha = 0.06f),
            radius = r * gap + 1.6.dp.toPx(),
            center = c,
            style = Stroke(width = 0.5.dp.toPx())
        )
    }
    drawCircle(
        color = Color.White.copy(alpha = 0.05f),
        radius = r * 0.975f,
        center = c,
        style = Stroke(width = 1.dp.toPx())
    )
    drawCircle(
        color = Color.White.copy(alpha = 0.14f),
        radius = r - 0.5.dp.toPx(),
        center = c,
        style = Stroke(width = 1.dp.toPx())
    )
}

private fun DrawScope.drawRecordSheen(t: Offset) {
    val c = center
    val r = size.minDimension / 2f
    rotate(degrees = 24f + t.x * 34f + t.y * 16f, pivot = c) {
        drawCircle(
            brush = Brush.sweepGradient(
                0.00f to Color.Transparent,
                0.05f to Color.White.copy(alpha = 0.11f),
                0.11f to Color.Transparent,
                0.50f to Color.Transparent,
                0.55f to Color.White.copy(alpha = 0.085f),
                0.61f to Color.Transparent,
                1.00f to Color.Transparent,
                center = c
            ),
            radius = r * 0.97f,
            center = c
        )
    }
}

/** A few faint scuffs: the only marks on the black that show the disc is turning. */
private fun DrawScope.drawRecordScuffs() {
    val c = center
    val r = size.minDimension / 2f
    val scuffs = listOf(
        Triple(0.54f, 18f, 34f),
        Triple(0.67f, 140f, 22f),
        Triple(0.80f, 232f, 40f),
        Triple(0.91f, 306f, 26f),
        Triple(0.72f, 70f, 12f)
    )
    scuffs.forEach { (radiusFraction, start, sweep) ->
        val rr = r * radiusFraction
        drawArc(
            color = Color.White.copy(alpha = 0.07f),
            startAngle = start,
            sweepAngle = sweep,
            useCenter = false,
            topLeft = c - Offset(rr, rr),
            size = Size(rr * 2f, rr * 2f),
            style = Stroke(width = 0.8.dp.toPx(), cap = StrokeCap.Round)
        )
    }
}

private val NoTilt: () -> Offset = { Offset.Zero }

private const val SHADOW_FADE_STEPS = 12

/** Alpha multipliers for a Gaussian-shaped fall-off that reaches exactly zero at the far end. */
private val SHADOW_FALL_OFF = FloatArray(SHADOW_FADE_STEPS + 1) { i ->
    val t = i / SHADOW_FADE_STEPS.toFloat()
    val tail = exp(-4f)
    (exp(-4f * t * t) - tail) / (1f - tail)
}

/**
 * A rounded shadow that fades out with gradients: a solid core, four edge strips and four corner arcs
 * on a pixel-snapped grid. No blur pass and no visible bands. Build once per size, draw every frame.
 *
 * @param inset how far inside the jacket's edge the full-strength core starts
 * @param fade distance over which the shadow fades to nothing beyond that core
 * @param radius corner radius of the core
 */
private class SoftShadow(
    width: Float,
    height: Float,
    inset: Float,
    fade: Float,
    radius: Float,
    private val color: Color
) {
    private val reach = (radius + fade).roundToInt().toFloat()
    private val left = (inset + radius).roundToInt().toFloat()
    private val top = left
    private val right = maxOf(left, (width - inset - radius).roundToInt().toFloat())
    private val bottom = maxOf(top, (height - inset - radius).roundToInt().toFloat())

    private val stops: Array<Pair<Float, Color>> = run {
        val solid = (radius / reach).coerceIn(0f, 0.9f)
        val list = ArrayList<Pair<Float, Color>>(SHADOW_FADE_STEPS + 2)
        list += 0f to color
        if (solid > 0f) list += solid to color
        for (i in 1..SHADOW_FADE_STEPS) {
            list += (solid + (1f - solid) * i / SHADOW_FADE_STEPS) to
                color.copy(alpha = color.alpha * SHADOW_FALL_OFF[i])
        }
        list.toTypedArray()
    }

    private val topBrush = Brush.linearGradient(*stops, start = Offset(0f, top), end = Offset(0f, top - reach))
    private val bottomBrush = Brush.linearGradient(*stops, start = Offset(0f, bottom), end = Offset(0f, bottom + reach))
    private val leftBrush = Brush.linearGradient(*stops, start = Offset(left, 0f), end = Offset(left - reach, 0f))
    private val rightBrush = Brush.linearGradient(*stops, start = Offset(right, 0f), end = Offset(right + reach, 0f))
    private val topLeftBrush = Brush.radialGradient(*stops, center = Offset(left, top), radius = reach)
    private val topRightBrush = Brush.radialGradient(*stops, center = Offset(right, top), radius = reach)
    private val bottomLeftBrush = Brush.radialGradient(*stops, center = Offset(left, bottom), radius = reach)
    private val bottomRightBrush = Brush.radialGradient(*stops, center = Offset(right, bottom), radius = reach)

    fun draw(scope: DrawScope) = with(scope) {
        val coreSize = Size(right - left, bottom - top)
        drawRect(color, Offset(left, top), coreSize)
        drawRect(topBrush, Offset(left, top - reach), Size(coreSize.width, reach))
        drawRect(bottomBrush, Offset(left, bottom), Size(coreSize.width, reach))
        drawRect(leftBrush, Offset(left - reach, top), Size(reach, coreSize.height))
        drawRect(rightBrush, Offset(right, top), Size(reach, coreSize.height))
        drawRect(topLeftBrush, Offset(left - reach, top - reach), Size(reach, reach))
        drawRect(topRightBrush, Offset(right, top - reach), Size(reach, reach))
        drawRect(bottomLeftBrush, Offset(left - reach, bottom), Size(reach, reach))
        drawRect(bottomRightBrush, Offset(right, bottom), Size(reach, reach))
    }
}

/**
 * Two-layer soft shadow (a wide ambient fall-off plus a tight contact edge) that leans away from the
 * light as the jacket tilts. It is part of the jacket's own layer, so it turns with it.
 */
private fun Modifier.jacketShadow(tilt: () -> Offset, isDark: Boolean): Modifier = drawWithCache {
    val ambient = SoftShadow(
        width = size.width,
        height = size.height,
        inset = 16.dp.toPx(),
        fade = 40.dp.toPx(),
        radius = 6.dp.toPx(),
        color = Color.Black.copy(alpha = if (isDark) 0.55f else 0.30f)
    )
    val contact = SoftShadow(
        width = size.width,
        height = size.height,
        inset = 1.dp.toPx(),
        fade = 7.dp.toPx(),
        radius = 3.dp.toPx(),
        color = Color.Black.copy(alpha = if (isDark) 0.45f else 0.24f)
    )
    val lean = 7.dp.toPx()
    val drop = 12.dp.toPx()
    val contactDrop = 1.5.dp.toPx()
    onDrawBehind {
        val t = tilt()
        translate(
            left = (-t.x * lean).roundToInt().toFloat(),
            top = (drop - t.y * lean * 0.55f).roundToInt().toFloat()
        ) { ambient.draw(this) }
        translate(
            left = (-t.x * contactDrop).roundToInt().toFloat(),
            top = contactDrop.roundToInt().toFloat()
        ) { contact.draw(this) }
    }
}

/** Public entry point for gentle phone-tilt input (-1..1 on each axis) outside this package. */
@Composable
fun rememberDeviceTilt(enabled: Boolean, publishStep: Float = 0.02f): State<Offset> =
    rememberSensorTilt(enabled = enabled, publishStep = publishStep)

/**
 * Gentle phone-tilt input, -1..1 on each axis, measured against a slowly adapting resting pose so it
 * works however the phone is held. Only listens while the screen is in the foreground.
 */
@Composable
internal fun rememberSensorTilt(enabled: Boolean, publishStep: Float = TILT_PUBLISH_STEP): State<Offset> {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val tilt = remember { mutableStateOf(Offset.Zero) }
    DisposableEffect(enabled, lifecycleOwner, context) {
        val manager = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
        val sensor = manager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        if (!enabled || manager == null || sensor == null) {
            tilt.value = Offset.Zero
            return@DisposableEffect onDispose { }
        }
        // Readings arrive about fifty times a second. They are filtered on a thread of their own, and
        // only a change big enough to move the jacket is published, so a phone lying still costs the
        // main thread nothing. Registering with the sensor service is slow and the thread's looper may
        // not be ready yet, so both are left to a worker: the open of Now Playing never waits on them.
        val listener = object : SensorEventListener {
            private var ready = false
            private var lastTs = 0L
            private var gx = 0f
            private var gy = 0f
            private var bx = 0f
            private var by = 0f

            override fun onSensorChanged(event: SensorEvent) {
                val x = event.values[0]
                val y = event.values[1]
                val dt = if (lastTs == 0L) 0.02f else ((event.timestamp - lastTs) / 1e9f).coerceIn(0.005f, 0.2f)
                lastTs = event.timestamp
                if (!ready) {
                    gx = x; gy = y; bx = x; by = y
                    ready = true
                }
                val fast = 1f - exp(-dt / 0.12f)
                val slow = 1f - exp(-dt / 3.5f)
                gx += (x - gx) * fast
                gy += (y - gy) * fast
                bx += (gx - bx) * slow
                by += (gy - by) * slow
                val nx = ((gx - bx) / 3.2f).coerceIn(-1f, 1f)
                val ny = (-(gy - by) / 3.2f).coerceIn(-1f, 1f)
                val shown = tilt.value
                if (abs(nx - shown.x) > publishStep || abs(ny - shown.y) > publishStep) {
                    tilt.value = Offset(nx, ny)
                }
            }

            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
        }
        var registered = false
        fun register() {
            if (!registered) {
                registered = true
                TiltSensorWorker.run {
                    manager.registerListener(
                        listener,
                        sensor,
                        SensorManager.SENSOR_DELAY_GAME,
                        Handler(TiltSensorWorker.callbackLooper)
                    )
                }
            }
        }
        fun unregister() {
            if (registered) {
                registered = false
                TiltSensorWorker.run { manager.unregisterListener(listener) }
            }
        }
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> register()
                Lifecycle.Event.ON_PAUSE -> unregister()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            unregister()
        }
    }
    return tilt
}

/**
 * Where the tilt sensor is registered and where its readings are delivered. One worker thread does
 * the (blocking) registration calls in order; a second thread with a looper receives the readings.
 * Both live for the process, so opening and closing Now Playing never starts or waits on a thread.
 */
private object TiltSensorWorker {
    private val setup = java.util.concurrent.Executors.newSingleThreadExecutor { r ->
        Thread(r, "shabeki-tilt-setup").apply { isDaemon = true }
    }
    private val callbackThread: HandlerThread by lazy {
        HandlerThread("shabeki-tilt").also { it.start() }
    }

    /** Only read from [run] blocks, which are on the setup thread, so waiting on the looper is harmless. */
    val callbackLooper: android.os.Looper get() = callbackThread.looper

    fun run(block: () -> Unit) {
        setup.execute(block)
    }
}

/** Two tracks share a cover when they would load the same artwork, so the jacket need not swap. */
private fun coverIdentity(track: Track?): String = when {
    track == null -> ""
    track.localCoverRes != null -> "res:${track.localCoverRes}"
    track.albumId != null && track.albumId > 0L -> "album:${track.albumId}"
    !track.artworkUri.isNullOrBlank() -> "art:${track.artworkUri}"
    track.album.isNotBlank() -> "alb:${track.album}|${track.artist}"
    else -> "id:${track.id}"
}

/** +1 when [to] comes later in the queue than [from] (including wrapping past the end), else -1. */
private fun directionBetween(from: Track?, to: Track?, queue: List<Track>): Int {
    if (from == null || to == null || queue.size < 2) return 1
    val a = queue.indexOfFirst { it.id == from.id }
    val b = queue.indexOfFirst { it.id == to.id }
    if (a < 0 || b < 0) return 1
    return when {
        a == queue.lastIndex && b == 0 -> 1
        a == 0 && b == queue.lastIndex -> -1
        b < a -> -1
        else -> 1
    }
}

private fun sourceLabel(type: SourceType?): String = when (type) {
    SourceType.LOCAL -> "On this phone"
    SourceType.YTM -> "YouTube Music"
    SourceType.ARCHIVE_ORG -> "Hi-res"
    SourceType.RADIO -> "Radio"
    SourceType.AUDIOBOOK -> "Audiobook"
    SourceType.NAVIDROME -> "Navidrome"
    null -> "Shabeki"
}
