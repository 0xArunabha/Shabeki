package com.shabeki.player.ui.components

import android.content.Context
import android.os.Build
import android.provider.Settings
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.sin

/**
 * A sleeve taken out of the Home crate that flies into the playlist sheet it opens, and lands on the sheet's cover.
 *
 * The crate notes where the sleeve stood ([SleeveOrigin]) and starts the hand-off; the sheet says where its cover
 * is ([SleeveHandoff.target]); the flight, drawn above the sheet in the same window, carries the sleeve across.
 * Until it lands the crate leaves the sleeve's place empty and the sheet keeps its cover out of sight, so there is
 * only ever one sleeve to see. Everything is in root pixels: the room, the sheet and the flight share one window.
 */
@Immutable
class SleeveOrigin(
    val sleeve: CrateSleeve,
    /** Where the sleeve stood, in root pixels, as it was lifted out. */
    val rect: Rect,
    val playing: Boolean,
    val buffering: Boolean
)

/** Where the sheet's cover is, in root pixels: where it will rest, and where it is now while the sheet is still rising. */
@Immutable
class SleeveTarget(val rest: Rect, val live: Rect)

@Stable
class SleeveHandoff(
    /** A monotonic clock in milliseconds; tests bring their own. */
    private val clockMs: () -> Long = { System.nanoTime() / 1_000_000L }
) {
    var origin by mutableStateOf<SleeveOrigin?>(null)
        private set
    var stage by mutableIntStateOf(IDLE)
        private set

    /** Set by the sheet that will take the sleeve, asked for every frame by the flight. Null until it is laid out. */
    @Volatile
    var target: (() -> SleeveTarget?)? = null

    /** The sleeve that is in the air: the crate leaves its place empty. */
    val hiddenId: String? get() = if (stage == COVERED) origin?.sleeve?.id else null

    /** The sheet's cover stays out of sight until the sleeve has landed on it. */
    val heroHidden: Boolean get() = stage == BEGUN || stage == COVERED

    val flightActive: Boolean get() = stage in BEGUN..LANDED

    private var beganAt = 0L

    fun begin(from: SleeveOrigin) {
        origin = from
        target = null
        beganAt = clockMs()
        stage = BEGUN
    }

    /**
     * True for the sheet of [playlistId] that opens right after the tap. A hand-off that was started and never met a
     * sheet (the shelf changed under the tap) is not taken up by a sheet that opens later from somewhere else.
     */
    fun claims(playlistId: String): Boolean =
        stage == BEGUN && origin?.sleeve?.id == playlistId && clockMs() - beganAt < CLAIM_WINDOW_MS

    internal fun cover() {
        if (stage == BEGUN) stage = COVERED
    }

    internal fun land() {
        if (stage == BEGUN || stage == COVERED) stage = LANDED
    }

    internal fun finish() {
        if (stage == LANDED) stage = DONE
    }

    fun clear() {
        origin = null
        target = null
        stage = IDLE
    }

    companion object {
        const val IDLE = 0
        /** Tapped: the flight is about to start. */
        const val BEGUN = 1
        /** The flight has been drawn and the crate has let go of its copy. */
        const val COVERED = 2
        /** The sleeve is on the sheet's cover, and the flight is fading out over it. */
        const val LANDED = 3
        const val DONE = 4
    }
}

val LocalSleeveHandoff = staticCompositionLocalOf { SleeveHandoff() }

private const val CLAIM_WINDOW_MS = 2000L
private const val FLIGHT_MS = 520f
private const val WAIT_MS = 450f
private const val SETTLE_MS = 600f
private const val FADE_MS = 160f

// The sleeve rises out of the crate first and swings to the left after, so it travels on a curve, not a straight line.
private val RiseEase = CubicBezierEasing(0.18f, 0f, 0.12f, 1f)
private val SideEase = CubicBezierEasing(0.42f, 0f, 0.14f, 1f)
private val SizeEase = CubicBezierEasing(0.26f, 0f, 0.10f, 1f)

/** Mounts the flight while a sleeve from the crate is on its way into the sheet of [playlistId]. Compose it after the sheet. */
@Composable
fun SleeveFlightHost(playlistId: String) {
    val handoff = LocalSleeveHandoff.current
    val origin = handoff.origin
    // Decided once, when the sheet opens: a hand-off left over from an earlier tap is not flown later.
    val mine = remember(origin, playlistId) { handoff.claims(playlistId) }
    if (origin != null && mine && handoff.flightActive) {
        FlightLayer(handoff, origin)
    }
}

internal fun animatorScale(context: Context): Float = runCatching {
    Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f)
}.getOrDefault(1f).coerceIn(0.1f, 10f)

// The sleeve tilts early in the flight and is flat again before its corners start to round: a clip that follows
// a turning layer costs this phone far more than one that only moves and scales.
private const val TILT_END = 0.55f
private const val CORNER_START = 0.55f

/** Where the sleeve is, in root pixels, at a point of its flight. Each drawing step keeps one of its own. */
private class FlightPose {
    var centerX = 0f
    var centerY = 0f
    var width = 0f
    var height = 0f
    /** Degrees; the sleeve is carried, not slid. */
    var tilt = 0f
    /** The corner radius it should show, in pixels on screen. */
    var corner = 0f
    /** 0 in the hand, 1 at mid-flight, 0 on the cover: how far it is in the air. */
    var carried = 0f

    fun update(k: Float, src: Rect, target: SleeveTarget?, density: Float) {
        val rest = target?.rest ?: src
        val live = target?.live ?: rest
        // The cover is aimed at where it will rest; as the sleeve arrives it follows the real one.
        val follow = smoothStep(0.72f, 1f, k)
        val left = lerpFloat(rest.left, live.left, follow)
        val top = lerpFloat(rest.top, live.top, follow)
        val right = lerpFloat(rest.right, live.right, follow)
        val bottom = lerpFloat(rest.bottom, live.bottom, follow)
        val sizeK = SizeEase.transform(k)
        val w = lerpFloat(src.width, right - left, sizeK)
        val h = lerpFloat(src.height, bottom - top, sizeK)
        carried = sin(PI.toFloat() * k)
        // It swells a little at mid-flight, and rises off the crate a little further than it travels.
        val swell = 1f + 0.035f * carried
        width = w * swell
        height = h * swell
        centerX = lerpFloat(src.center.x, (left + right) / 2f, SideEase.transform(k))
        centerY = lerpFloat(src.center.y, (top + bottom) / 2f, RiseEase.transform(k)) - 9f * density * carried
        tilt = -3f * sin(PI.toFloat() * min(k / TILT_END, 1f))
        corner = 12f * density * smoothStep(CORNER_START, 1f, k)
    }
}

/**
 * The sleeve in the air: a layer over the whole window that never takes a touch, with the sleeve moving in it.
 * It shares the sheet's window, so the sheet's cover is read off the same frame and nothing waits for a window.
 */
@Composable
private fun FlightLayer(handoff: SleeveHandoff, origin: SleeveOrigin) {
    val density = LocalDensity.current
    val haptic = LocalHapticFeedback.current
    val context = LocalContext.current
    var rootOrigin by remember { mutableStateOf(Offset.Zero) }
    // 0 while the sleeve is in the hand, 1 when it is on the sheet's cover.
    var progress by remember { mutableFloatStateOf(0f) }
    // Counts frames, so the layer below follows the sheet's cover even when nothing else is moving.
    var tick by remember { mutableIntStateOf(0) }
    var fade by remember { mutableFloatStateOf(1f) }
    val layerPose = remember { FlightPose() }
    val clipPose = remember { FlightPose() }
    val shadowPose = remember { FlightPose() }

    LaunchedEffect(handoff, origin) {
        val speed = animatorScale(context)
        // The first frame of the flight is drawn over the crate's own copy of the sleeve, exactly on it; the copy
        // gives way once that frame has been drawn.
        var now = withFrame()
        handoff.cover()

        // The sleeve waits in the hand until the sheet has laid its cover out.
        val waitStart = now
        while (handoff.target?.invoke() == null && (now - waitStart) / 1e6f < WAIT_MS * speed) {
            now = withFrame()
            tick++
        }
        if (handoff.target?.invoke() != null) {
            val flyStart = now
            while (progress < 1f) {
                now = withFrame()
                progress = ((now - flyStart) / 1e6f / (FLIGHT_MS * speed)).coerceIn(0f, 1f)
            }
            // The sheet may still be arriving: follow its cover until it has stopped.
            val settleStart = now
            var steady = 0
            var last: Rect? = null
            while (steady < 3 && (now - settleStart) / 1e6f < SETTLE_MS * speed) {
                now = withFrame()
                tick++
                val here = handoff.target?.invoke()?.live
                val still = here != null && last != null &&
                    abs(here.left - last.left) < 0.6f && abs(here.top - last.top) < 0.6f
                steady = if (still) steady + 1 else 0
                last = here
            }
        }
        handoff.land()
        haptic.performHapticFeedback(
            if (Build.VERSION.SDK_INT >= 30) HapticFeedbackType.GestureEnd else HapticFeedbackType.TextHandleMove
        )
        val fadeStart = now
        while (fade > 0f) {
            now = withFrame()
            fade = (1f - (now - fadeStart) / 1e6f / (FADE_MS * speed)).coerceIn(0f, 1f)
        }
        handoff.finish()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            // Its own layer, so what moves in it re-records only this and not the window's whole picture.
            .graphicsLayer()
            .clearAndSetSemantics { }
            .onGloballyPositioned { rootOrigin = it.positionInRoot() }
    ) {
        // The shadow it casts on the sheet, a few soft rounded rectangles stacked under it: a real elevation shadow
        // on a layer that moves, turns and changes size every frame is far dearer than this on this phone.
        Box(
            modifier = Modifier
                .fillMaxSize()
                .drawBehind {
                    if (tick < 0) return@drawBehind
                    val pose = shadowPose
                    pose.update(progress, origin.rect, handoff.target?.invoke(), this.density)
                    val strength = pose.carried * fade
                    if (strength < 0.02f) return@drawBehind
                    val fall = 10.dp.toPx() * pose.carried
                    val steps = 5
                    for (i in 0 until steps) {
                        val grow = (i + 1) * 3.4.dp.toPx() * pose.carried
                        drawRoundRect(
                            color = Color.Black.copy(alpha = 0.05f * strength * (1f - i * 0.14f)),
                            topLeft = Offset(
                                pose.centerX - rootOrigin.x - pose.width / 2f - grow,
                                pose.centerY - rootOrigin.y - pose.height / 2f - grow * 0.5f + fall
                            ),
                            size = Size(pose.width + 2f * grow, pose.height + 2f * grow),
                            cornerRadius = CornerRadius(pose.corner + grow)
                        )
                    }
                }
        )
        Box(
            modifier = Modifier
                .size(
                    with(density) { origin.rect.width.toDp() },
                    with(density) { origin.rect.height.toDp() }
                )
                .graphicsLayer {
                    if (tick < 0) return@graphicsLayer
                    val pose = layerPose
                    pose.update(progress, origin.rect, handoff.target?.invoke(), this.density)
                    transformOrigin = TransformOrigin.Center
                    scaleX = pose.width / size.width
                    scaleY = pose.height / size.height
                    translationX = pose.centerX - rootOrigin.x - size.width / 2f
                    translationY = pose.centerY - rootOrigin.y - size.height / 2f
                    rotationZ = pose.tilt
                    alpha = fade
                    compositingStrategy = CompositingStrategy.ModulateAlpha
                }
        ) {
            // The picture is cut to the cover's rounded corners inside the layer above, in the layer's own units, so
            // the radius is divided by the scale to come out right on screen when it lands.
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        if (tick < 0) return@graphicsLayer
                        val pose = clipPose
                        pose.update(progress, origin.rect, handoff.target?.invoke(), this.density)
                        val fit = (pose.width / size.width).coerceAtLeast(0.05f)
                        if (pose.corner > 0.5f) {
                            shape = RoundedCornerShape(pose.corner / fit)
                            clip = true
                        } else {
                            clip = false
                        }
                    }
            ) {
                SleeveArt(sleeve = origin.sleeve, modifier = Modifier.fillMaxSize())
                // The tag and the obi band belong to the sleeve in the crate: they fade as it shrinks toward the cover.
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .graphicsLayer {
                            alpha = 1f - smoothStep(0f, 0.34f, progress)
                            compositingStrategy = CompositingStrategy.ModulateAlpha
                        }
                ) {
                    SleeveLabel(
                        sleeve = origin.sleeve,
                        typeset = false,
                        typeProgress = { 1f },
                        isPlaying = origin.playing,
                        isBuffering = origin.buffering,
                        keyLabel = "Play",
                        onKey = {}
                    )
                }
            }
        }
    }
}

private suspend fun withFrame(): Long = androidx.compose.runtime.withFrameNanos { it }
