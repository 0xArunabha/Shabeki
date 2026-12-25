package com.shabeki.player.ui.components

import android.os.Build
import android.os.SystemClock
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationState
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateDecay
import androidx.compose.animation.core.exponentialDecay
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.shabeki.player.ui.theme.LocalShabekiTypography
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sign
import kotlin.math.sin

/*
 * The turntable of the monthly summary, and the tuning dial under it. One state holds both: the
 * needle, the raised day and the dial's pointer are three views of the same thing.
 */

/** Where things stand around the record, for a screen [width] wide. */
@Immutable
internal class TableLayout(width: Dp) {
    private val scale = (width.value / 360f).coerceIn(0.8f, 1.5f)

    /** The foot of the month's name, from the top of the table. The record's far rim hides a sliver of it. */
    val baseline: Dp = 68.dp * scale
    val radius: Dp = 200.dp * scale
    val centerY: Dp = baseline + 90.dp * scale
    val height: Dp = centerY + 198.dp * scale

    /** The room the month's name has, and the size it is never set larger than. */
    val nameWidth: Dp = min(width.value * 0.92f, 480f).dp
    val nameSize: Dp = 90.dp * scale
}

private const val PIf = PI.toFloat()

/** Nothing has been played in yet: the needle stands just outside the first groove. */
private const val NOT_PLAYED = -0.5f

/** How many days the needle runs on, so what it passed last has come to rest too. */
private const val RUN_ON = 3.2f

private val CameraEasing: Easing = CubicBezierEasing(0.5f, 0f, 0.14f, 1f)
private val NeedleEasing: Easing = CubicBezierEasing(0.32f, 0.04f, 0.34f, 1f)
private val SlowingEasing: Easing = CubicBezierEasing(0.12f, 0.6f, 0.2f, 1f)
private val LandingEasing: Easing = CubicBezierEasing(0.16f, 0.84f, 0.26f, 1f)
private val TakeOffEasing: Easing = CubicBezierEasing(0.5f, 0f, 0.86f, 0.62f)
private val TurnOverEasing: Easing = CubicBezierEasing(0.44f, 0f, 0.16f, 1f)
private val SpinEasing: Easing = CubicBezierEasing(0.4f, 0f, 0.12f, 1f)

private const val WHOLE_TURN = 2f * PIf

/** How high the needle is held while the record moves under it: over the tallest ridge. */
private const val ALOFT = RECORD_PEAK + 0.07f

private fun mix(from: Float, to: Float, by: Float): Float = from + (to - from) * by

private fun smooth(x: Float): Float {
    val t = x.coerceIn(0f, 1f)
    return t * t * (3f - 2f * t)
}

/** The record on the platter, or one on its way to or from it. */
@Stable
internal class TableRecord(pressed: PressedRecord, place: Float) {
    var pressed by mutableStateOf(pressed)

    /** 0 on the platter, 1 out of sight to the right, -1 to the left. */
    val place = Animatable(place)

    private val listened = Animatable(NOT_PLAYED)
    private val read = Animatable(NOT_PLAYED)

    /** How far the needle has played this side in, in days. */
    fun front(reading: Boolean) = if (reading) read else listened
}

/** One artist's part in the groove and in each day, on its way from one choice to the next. */
private class Spotlight(
    val groove: Groove,
    val alongFrom: FloatArray,
    val alongTo: FloatArray,
    val daysFrom: FloatArray,
    val daysTo: FloatArray
)

@Stable
internal class MonthTableState(
    private val scope: CoroutineScope,
    private val haptic: HapticFeedback,
    density: Float,
    /** With system animations off everything is simply where it belongs. */
    private val still: Boolean,
    reading: Boolean
) {
    private val scene = RecordScene(density)

    var record: TableRecord? by mutableStateOf(null)
        private set
    private val leaving = mutableStateListOf<TableRecord>()

    /** Which side is up: the listening one, or the reading one. */
    var reading by mutableStateOf(reading)
        private set

    /** The day held up out of the record, or null for the whole month. */
    var day: Int? by mutableStateOf(null)
        private set

    /** The artist whose plays are picked out, if any. */
    var artist: String? by mutableStateOf(null)
        private set

    /** The room's lamp, from dark to lit. */
    val lamp = Animatable(if (still) 1f else 0f)

    /** The words under the record, which wait for the needle at the opening. */
    val words = Animatable(if (still) 1f else 0f)

    /** Side A up at 0, side B at 1. */
    val flip = Animatable(if (reading) 1f else 0f)

    private val camera = Animatable(if (still) 1f else 0f)
    private val park = Animatable(1f)
    private var turn by mutableFloatStateOf(0f)
    private val pickAt = Animatable(0f)
    private val pickAmount = Animatable(0f)
    private val dialRest = Animatable(0f)
    private val dialUp = Animatable(1f)
    private val lit = Animatable(1f)
    private var spotlight: Spotlight? by mutableStateOf(null)
    private var blended = FloatArray(0)

    private var opened = false
    private var opening = false
    private var stageJob: Job? = null
    private var pickJob: Job? = null
    private var litJob: Job? = null
    private var spinJob: Job? = null
    private var farHalf = false
    private var lastTickMs = 0L

    /** The record the arm last played, which it stays with until it is back on its rest. */
    private var underArm: TableRecord? = null

    // The song played off the record

    /** Its place in the month in days, null while nothing is, and the place the needle was last brought to. */
    private var playingAt: Float? = null
    private var broughtTo: Float? = null

    /** The needle has left its usual place for [songAt]; the dial's pointer goes with it. */
    private var onSong by mutableStateOf(false)
    private val songAt = Animatable(0f)
    private val songDay = Animatable(0f)
    private val dialSong = Animatable(0f)

    /** The needle down on the record at 0, held clear of it at 1. */
    private val aloft = Animatable(0f)

    /** The glow under the needle, while there is something to hear. */
    private val sound = Animatable(0f)
    private var sounding = false
    private var soundJob: Job? = null

    /** The needle's way to a song or back, while it is under way. */
    private var trip: Any? = null
    private val seeking get() = trip != null

    /** A finger holds the record. */
    private var gripped = false
    private var askedAtMs = 0L

    /** How high the needle rode when the arm was last down, which the arm keeps as it is taken up. */
    private var rode = 0f

    val month: String? get() = record?.pressed?.record?.yearMonth

    // Changing the record

    /** Lifts the record off, because the month has changed; the next one follows once it is pressed. */
    fun takeOff(later: Boolean) {
        val old = record ?: return
        letGo()
        record = null
        if (still) return
        while (leaving.size > 1) leaving.removeAt(0)
        leaving += old
        scope.launch {
            dialUp.animateTo(0f, tween(180))
        }
        scope.launch {
            delay(70)
            old.place.animateTo(if (later) -1f else 1f, tween(430, easing = TakeOffEasing))
            leaving -= old
        }
        stage { parkArm() }
    }

    /** Puts [pressed] on: the first opens the page, a new month is laid on, and the same month is only brought up to date. */
    suspend fun putOn(pressed: PressedRecord, later: Boolean) {
        val current = record
        if (current != null && current.pressed.record.yearMonth == pressed.record.yearMonth) {
            val name = artist
            val lights = name?.let { withContext(Dispatchers.Default) { spotlightFor(pressed, it, null) } }
            current.pressed = pressed
            spotlight = lights
            return
        }
        val next = TableRecord(pressed, place = if (opened && !still) (if (later) 1f else -1f) else 0f)
        record = next
        when {
            still -> {
                underArm = next
                next.front(false).snapTo(pressed.turns + RUN_ON)
                next.front(true).snapTo(pressed.turns + RUN_ON)
                park.snapTo(0f)
                dialRest.snapTo(1f)
                dialUp.snapTo(1f)
                leaveSong()
                keepUp()
            }
            opened -> {
                dialRest.snapTo(0f)
                stage {
                    launch { parkArm() }
                    launch { turnHome(300) }
                    next.place.animateTo(0f, tween(560, easing = LandingEasing))
                    tick(HapticFeedbackType.VirtualKey)
                    playIn(next, millis = 1150)
                }
            }
            else -> open(next)
        }
        opened = true
    }

    /**
     * The opening: the lamp comes on low over the grooves, the needle runs in from the rim with the
     * month rising behind it, and the view climbs until the whole record lies there.
     */
    private fun open(first: TableRecord) {
        opening = true
        stageJob?.cancel()
        stageJob = scope.launch {
            launch { lamp.animateTo(1f, tween(620)) }
            launch { camera.animateTo(1f, tween(2700, delayMillis = 260, easing = CameraEasing)) }
            launch {
                animate(-2.5f, 0f, animationSpec = tween(2900, easing = SlowingEasing)) { value, _ -> turn = value }
            }
            launch { words.animateTo(1f, tween(700, delayMillis = 1500)) }
            delay(160)
            playIn(first, millis = 2150)
            opening = false
            keepUp()
        }
    }

    /** A touch while the page is still opening: everything goes straight to where it belongs. */
    fun hurry() {
        if (!opening) return
        opening = false
        val on = record ?: return
        stage {
            launch { turnHome(360) }
            playIn(on, millis = 320)
        }
    }

    /** Turns the record over to its other side. */
    fun show(reading: Boolean) {
        if (this.reading == reading) return
        this.reading = reading
        letGo()
        val on = record
        if (still || on == null) {
            scope.launch {
                flip.snapTo(if (reading) 1f else 0f)
                leaveSong()
                keepUp()
            }
            return
        }
        stage(turningOver = true) {
            launch { finish(on, !reading) }
            launch { turnHome(700) }
            launch { parkArm() }
            delay(150)
            dialRest.snapTo(0f)
            flip.animateTo(if (reading) 1f else 0f, tween(920, easing = TurnOverEasing))
            tick(HapticFeedbackType.VirtualKey)
            playIn(on, millis = 1250)
        }
    }

    /** One thing at a time happens on the table; a new one takes over from wherever the last had got to. */
    private fun stage(turningOver: Boolean = false, block: suspend CoroutineScope.() -> Unit) {
        opening = false
        stageJob?.cancel()
        stageJob = scope.launch {
            // A record caught half-way over still comes to lie on the side that was asked for.
            if (!turningOver) launch { flip.animateTo(if (reading) 1f else 0f, tween(420, easing = LandingEasing)) }
            launch { lamp.animateTo(1f, tween(200)) }
            launch { words.animateTo(1f, tween(260)) }
            launch { camera.animateTo(1f, tween(460, easing = LandingEasing)) }
            block()
            keepUp()
        }
    }

    // Playing songs off the record

    /** The next song was asked for by hand, so the needle is felt as it comes down. */
    fun expectTouch() {
        askedAtMs = SystemClock.uptimeMillis()
    }

    /**
     * Keeps the needle with the song that is played off this record. [at] is that song's place in the month,
     * in days, or null when there is none; [sounding] is false while it is paused.
     */
    fun follow(at: Float?, sounding: Boolean) {
        if (sounding != this.sounding) {
            this.sounding = sounding
            soundJob?.cancel()
            soundJob = scope.launch { sound.animateTo(if (sounding) 1f else 0f, tween(if (sounding) 700 else 320)) }
        }
        if (at == playingAt) return
        playingAt = at
        if (!gripped) catchUp()
    }

    /** Whatever else is happening on the table is finished first, and looks after the needle when it is. */
    private fun catchUp() {
        if (stageJob?.isActive != true || seeking) stage { }
    }

    /** Brings the needle to the song that is on, however often that has changed meanwhile. */
    private suspend fun keepUp() {
        while (true) {
            val on = record ?: return
            // The songs are on the other side, and a record is not turned away from under a finger.
            if (reading || gripped) return
            val at = playingAt
            if (at == broughtTo) return
            val mine = Any()
            trip = mine
            try {
                if (at != null) toSong(on, at) else toRest(on)
            } finally {
                // One that was called off ends after the next has begun.
                if (trip === mine) trip = null
            }
            broughtTo = at
        }
    }

    /** The needle is lifted, the record comes round with the song's ridge, and the needle is lowered on it. */
    private suspend fun toSong(on: TableRecord, at: Float) = coroutineScope {
        val there = placeOf(on, at)
        spinJob?.cancel()
        aloft.animateTo(1f, tween(190))
        if (!onSong) {
            songAt.snapTo(needleDay())
            onSong = true
        }
        if (dialSong.value == 0f) songDay.snapTo(floor(there))
        // Onwards the way a record turns, however short the way back would be.
        turn -= floor(turn / WHOLE_TURN) * WHOLE_TURN
        var by = turnUnder(there, on.pressed.turns) - turn
        by -= floor(by / WHOLE_TURN) * WHOLE_TURN
        if (by < 0.6f) by += WHOLE_TURN
        val millis = (580 + 860 * by / WHOLE_TURN).roundToInt()
        launch { songAt.animateTo(there, tween(millis * 4 / 5, easing = CameraEasing)) }
        launch { songDay.animateTo(floor(there), tween(millis / 2, easing = CameraEasing)) }
        launch { dialSong.animateTo(1f, spring(dampingRatio = 0.82f, stiffness = 260f)) }
        animate(turn, turn + by, animationSpec = tween(millis, easing = SpinEasing)) { value, _ -> turn = value }
        aloft.animateTo(0f, tween(280, easing = LandingEasing))
        if (SystemClock.uptimeMillis() - askedAtMs < 6_000L) tick(HapticFeedbackType.VirtualKey)
        askedAtMs = 0L
    }

    private suspend fun toRest(on: TableRecord) = coroutineScope {
        aloft.animateTo(1f, tween(190))
        launch { dialSong.animateTo(0f, spring(dampingRatio = 0.82f, stiffness = 260f)) }
        launch { turnHome(900) }
        songAt.animateTo(restingDay(on), tween(760, easing = CameraEasing))
        onSong = false
        aloft.animateTo(0f, tween(280, easing = LandingEasing))
    }

    /** The arm is on its rest again, wherever a song had taken it. */
    private suspend fun leaveSong() {
        onSong = false
        broughtTo = null
        rode = 0f
        aloft.snapTo(0f)
        dialSong.snapTo(0f)
    }

    private fun placeOf(on: TableRecord, at: Float) = at.coerceIn(0f, on.pressed.turns - 0.01f)

    /** After a spin, or once a day is laid back: the record comes round to the song again, the short way. */
    private suspend fun comeBack() {
        val on = record ?: return
        val at = broughtTo ?: return
        if (!onSong || reading || seeking || (day != null && day != at.toInt())) return
        val off = turnUnder(placeOf(on, at), on.pressed.turns) - turn
        val by = off - (off / WHOLE_TURN).roundToInt() * WHOLE_TURN
        if (abs(by) < 0.01f) return
        animate(turn, turn + by, animationSpec = tween(900, easing = TurnOverEasing)) { value, _ -> turn = value }
    }

    private suspend fun parkArm() {
        park.animateTo(1f, tween(230))
    }

    /** Lets the record come round to where nine in the evening faces the viewer, the short way. */
    private suspend fun turnHome(millis: Int) {
        spinJob?.cancel()
        turn -= (turn / WHOLE_TURN).roundToInt() * WHOLE_TURN
        animate(turn, 0f, animationSpec = tween(millis, easing = SlowingEasing)) { value, _ -> turn = value }
    }

    /** Lowers the needle, and has it play the side in if it never has. */
    private suspend fun playIn(on: TableRecord, millis: Int) = coroutineScope {
        underArm = on
        leaveSong()
        val front = on.front(reading)
        val to = on.pressed.playedTo + RUN_ON
        dialUp.snapTo(1f)
        launch { park.animateTo(0f, tween(380, easing = LandingEasing)) }
        if (front.value < to) {
            dialRest.snapTo(0f)
            if (front.value <= NOT_PLAYED) delay(210)
            // A month that has only begun is not made to last as long as a whole one.
            val part = 0.45f + 0.55f * (on.pressed.playedTo / on.pressed.turns).coerceIn(0f, 1f)
            front.animateTo(to, tween((millis * part).roundToInt(), easing = NeedleEasing))
        }
        front.snapTo(on.pressed.turns + RUN_ON)
        dialRest.animateTo(1f, spring(dampingRatio = 0.78f, stiffness = 210f))
    }

    private suspend fun finish(on: TableRecord, side: Boolean) {
        val front = on.front(side)
        if (front.value > NOT_PLAYED) front.animateTo(on.pressed.turns + RUN_ON, tween(200))
    }

    // Picking things out

    /** Holds one day up out of the record, or lays it back for null. */
    fun pick(index: Int?) {
        if (index == day) return
        if (index != null) light(null)
        day = index
        pickJob?.cancel()
        pickJob = scope.launch {
            when {
                still -> {
                    if (index != null) pickAt.snapTo(index.toFloat())
                    pickAmount.snapTo(if (index == null) 0f else 1f)
                }
                index == null -> {
                    if (spinJob?.isActive != true) spinJob = scope.launch { comeBack() }
                    pickAmount.animateTo(0f, spring(dampingRatio = 0.86f, stiffness = 300f))
                }
                else -> {
                    if (pickAmount.value < 0.03f) pickAt.snapTo(index.toFloat())
                    launch { pickAt.animateTo(index.toFloat(), spring(dampingRatio = 0.82f, stiffness = 760f)) }
                    pickAmount.animateTo(1f, spring(dampingRatio = 0.62f, stiffness = 330f))
                }
            }
        }
    }

    /** Leaves only [name]'s plays lit, or everything again for null. */
    fun light(name: String?) {
        if (name == artist) return
        if (name != null) pick(null)
        artist = name
        val pressed = record?.pressed ?: return
        litJob?.cancel()
        litJob = scope.launch {
            val before = spotlight?.takeIf { it.groove === pressed.groove }
            val at = lit.value
            val next = withContext(Dispatchers.Default) { spotlightFor(pressed, name, before, at) }
            lit.snapTo(if (still) 1f else 0f)
            spotlight = next
            lit.animateTo(1f, tween(560))
            if (name == null) spotlight = null
        }
    }

    private fun letGo() {
        pick(null)
        light(null)
    }

    private fun spotlightFor(pressed: PressedRecord, name: String?, before: Spotlight?, at: Float = 1f): Spotlight {
        val groove = pressed.groove
        val days = pressed.record.days
        val along = if (name == null) ones(groove.size) else groove.shareOf(pressed.record.marks, name)
        val inDays = if (name == null) {
            ones(days.size)
        } else {
            val theirs = FloatArray(days.size)
            pressed.record.marks.forEach { mark ->
                if (mark.artist == name) theirs[mark.start.toInt().coerceIn(0, days.size - 1)] += mark.length
            }
            FloatArray(days.size) { d ->
                val all = days[d].listeningMs / 86_400_000f
                if (all <= 0f) 0f else (theirs[d] / all).coerceIn(0f, 1f)
            }
        }
        // Going from one artist to another starts from what is lit right now, half-way or not.
        return Spotlight(
            groove = groove,
            alongFrom = before?.let { blend(it.alongFrom, it.alongTo, at) } ?: ones(groove.size),
            alongTo = along,
            daysFrom = before?.let { blend(it.daysFrom, it.daysTo, at) } ?: ones(days.size),
            daysTo = inDays
        )
    }

    private fun ones(size: Int) = FloatArray(size) { 1f }

    private fun blend(from: FloatArray, to: FloatArray, by: Float) = FloatArray(to.size) { mix(from[it], to[it], by) }

    /** How much of [index]'s listening is lit, 0 to 1. */
    internal fun litShareOf(index: Int): Float {
        val lights = spotlight ?: return 1f
        return if (index in lights.daysTo.indices) mix(lights.daysFrom[index], lights.daysTo[index], lit.value) else 1f
    }

    // Under the finger

    fun tapAt(x: Float, y: Float) {
        val on = record ?: return
        if (on.place.value != 0f || (flip.value != 0f && flip.value != 1f)) return
        val pressed = on.pressed
        if (scene.isOnLabel(x, y)) {
            if (day != null || artist != null) tick(HapticFeedbackType.VirtualKey)
            letGo()
            return
        }
        val touched = scene.dayAt(pressed, reading, x, y)
        tick(HapticFeedbackType.VirtualKey)
        if (touched == null || touched == day) letGo() else pick(touched)
    }

    /** Takes hold of the record: its far half moves the other way under a finger than its near one. */
    fun grab(y: Float) {
        spinJob?.cancel()
        gripped = true
        farHalf = y < scene.view.centerY
        // Taken hold of on the way to a song: the needle waits above it until the record is let go.
        if (seeking) stage { }
    }

    fun spinBy(pixels: Float) {
        spinTo(turn + radiansFor(pixels))
    }

    /** Let go of, a platter runs on for a while: it is a heavy thing on a good bearing. */
    fun release(pixelsPerSecond: Float) {
        gripped = false
        spinJob?.cancel()
        // With system animations off it stays where the finger left it.
        if (still) return catchUp()
        spinJob = scope.launch {
            AnimationState(turn, radiansFor(pixelsPerSecond).coerceIn(-14f, 14f))
                .animateDecay(exponentialDecay(frictionMultiplier = 0.42f, absVelocityThreshold = 0.05f)) { spinTo(value) }
            if (playingAt != broughtTo) {
                catchUp()
            } else if (onSong) {
                delay(500)
                comeBack()
            }
        }
    }

    private fun radiansFor(pixels: Float): Float {
        val across = scene.view.radius * 0.78f
        return if (across <= 0f) 0f else (if (farHalf) pixels else -pixels) / across
    }

    /** Every hour that passes the front is felt, as long as they can be told apart. */
    private fun spinTo(value: Float) {
        val hour = PIf / 12f
        val before = floor(turn / hour)
        turn = value
        if (floor(value / hour) != before) {
            val now = SystemClock.uptimeMillis()
            if (now - lastTickMs >= 45L) {
                lastTickMs = now
                tick(if (Build.VERSION.SDK_INT >= 34) HapticFeedbackType.SegmentFrequentTick else HapticFeedbackType.TextHandleMove)
            }
        }
    }

    fun tick(type: HapticFeedbackType) = haptic.performHapticFeedback(type)

    // Drawing

    /** Draws the table. [lowered] (0 to 1) brings the eye down towards the record as the page scrolls. */
    fun draw(
        canvas: android.graphics.Canvas,
        width: Float,
        height: Float,
        radius: Float,
        centerY: Float,
        tilt: Offset,
        lowered: Float
    ) {
        val c = camera.value
        val view = scene.view
        scene.width = width
        scene.height = height
        view.centerX = width / 2f
        view.centerY = centerY + radius * (0.17f * (1f - c) + 0.13f * lowered)
        view.radius = radius * mix(1.62f, 1f, c)
        view.distance = mix(2.1f, RECORD_DISTANCE, c)
        view.elevation = mix(0.24f, RECORD_ELEVATION, c) - 0.24f * lowered + 0.03f * tilt.y
        view.turn = turn
        view.roll = 0f
        view.shiftX = 0f
        view.raise = 0f
        scene.look.lampAngle = RECORD_LAMP_ANGLE + 0.3f * tilt.x

        val over = flip.value
        val lying = record?.place?.value == 0f && (over == 0f || over == 1f)
        scene.drawPlatter(canvas, ListeningTones, ReadingTones, over, bare = !lying)
        val swing = smooth((park.value - 0.12f) / 0.88f)
        val needle = mix(needleDay(), NEEDLE_PARKED, swing)
        val turns = underArm?.pressed?.turns ?: 30
        val clearOfRecord = grooveRadius(needle, turns) > 1.005f
        if (clearOfRecord) drawArm(canvas, needle, turns, swing, over)
        for (old in leaving) drawRecord(canvas, old, over, null)
        record?.let { drawRecord(canvas, it, over, spotlight) }
        if (!clearOfRecord) drawArm(canvas, needle, turns, swing, over)
    }

    private fun drawArm(canvas: android.graphics.Canvas, needle: Float, turns: Int, swing: Float, over: Float) {
        if (park.value == 0f) rode = if (over == 0f) mix(ridgeUnder(needle, turns), ALOFT, aloft.value) else 0f
        // On a day held up that is not the song's, the needle only shows the day.
        val here = if (onSong && over == 0f) 1f - pickAmount.value.coerceIn(0f, 1f) * (1f - songHeld()) else 0f
        scene.drawArm(
            canvas = canvas,
            day = needle,
            turns = turns,
            cue = 1f - smooth(park.value / 0.26f),
            lift = (RECORD_PICK_LIFT * pickAmount.value + rode) * (1f - swing),
            playing = lamp.value * (1f - 0.75f * swing),
            lamp = mixRgb(ListeningTones.lamp, ReadingTones.lamp, over),
            sound = sound.value * here * (1f - aloft.value) * (1f - swing)
        )
    }

    /**
     * How high the groove stands under the needle, which rides on it. While the record is first played in,
     * the needle runs too fast for that and keeps its height.
     */
    private fun ridgeUnder(needle: Float, turns: Int): Float {
        val on = underArm ?: return 0f
        val hour = hourUnder(needle, turns, turn)
        val front = on.front(false).value
        fun at(day: Int): Float {
            if (day !in 0 until turns) return 0f
            return on.pressed.groove.peakAt(day + hour) * settleAfter(front - day - hour)
        }
        fun between(day: Float): Float {
            val first = floor(day).toInt()
            return mix(at(first), at(first + 1), day - first)
        }
        val held = pickAmount.value.coerceIn(0f, 1f)
        val steady = if (onSong) 1f else dialRest.value.coerceIn(0f, 1f)
        return RECORD_PEAK * steady * mix(between(needle - hour), 1.25f * between(pickAt.value), held)
    }

    /** The day the needle stands on when no song has called it away: where the record has been played to. */
    private fun restingDay(on: TableRecord): Float =
        min(on.front(reading).value, on.pressed.playedTo).coerceAtLeast(NOT_PLAYED)

    /** The day under the needle: the song that is on, the end of what has been played, or the day held up. */
    private fun needleDay(): Float {
        val on = underArm ?: return NOT_PLAYED
        val from = if (onSong) songAt.value else restingDay(on)
        // On the day held up it stays with the song, if that is where the song is.
        return mix(from, mix(pickAt.value + 0.5f, songAt.value, songHeld()), pickAmount.value.coerceIn(0f, 1f))
    }

    /** Whether the day held up is the one the song that is on was found on, 0 to 1. */
    private fun songHeld(): Float =
        if (onSong) (1f - abs(pickAt.value - floor(songAt.value))).coerceIn(0f, 1f) else 0f

    private fun drawRecord(canvas: android.graphics.Canvas, on: TableRecord, over: Float, lights: Spotlight?) {
        val view = scene.view
        val look = scene.look
        val place = on.place.value
        val away = abs(place)
        if (away > 0.995f) return
        val size = view.radius
        val hop = sin(PIf * over)
        // Past the edge the other side shows, right way up again.
        val back = sin(view.elevation - over * PIf) < 0f
        view.roll = (if (back) (1f - over) * PIf else -over * PIf) + 0.22f * away
        view.shiftX = sign(place) * 2.7f * away.pow(1.7f)
        view.raise = 0.55f * hop + 0.3f * smooth(away * 2.6f)
        view.radius = size * (1f - 0.2f * hop)
        look.tones = if (back) ReadingTones else ListeningTones
        look.front = on.front(back).value
        look.rise = (if (back) smooth((over - 0.74f) / 0.26f) else 1f - smooth(over / 0.17f)) * (1f - smooth(away * 3f))
        look.pick = pickAt.value
        look.pickAmount = pickAmount.value
        look.shareAmount = 0f
        var share: FloatArray? = null
        if (!back && lights != null && lights.groove === on.pressed.groove) {
            val t = lit.value
            val n = lights.alongTo.size
            if (blended.size < n) blended = FloatArray(n)
            for (i in 0 until n) blended[i] = mix(lights.alongFrom[i], lights.alongTo[i], t)
            share = blended
            look.shareAmount = 1f
        }
        scene.drawRecord(canvas, on.pressed, back, share)
        view.roll = 0f
        view.shiftX = 0f
        view.raise = 0f
        view.radius = size
    }

    // For the dial

    /** How far day [index]'s bar has come up, 0 to 1 and a little over on the way. */
    internal fun barRise(index: Int): Float {
        val front = record?.front(reading)?.value ?: return 0f
        return settleAfter(front - index) * dialUp.value
    }

    /** Where the pointer stands, in days; [all] is the place of the whole month. */
    internal fun pointer(all: Float): Float {
        val on = record
        val front = on?.front(reading)?.value ?: 0f
        val running = min(front, on?.pressed?.playedTo ?: 0f).coerceIn(0f, ((on?.pressed?.turns ?: 30) - 1).toFloat())
        val rest = mix(mix(running, all, dialRest.value), songDay.value, dialSong.value)
        return mix(rest, pickAt.value, pickAmount.value.coerceIn(0f, 1f))
    }

    internal val held: Float get() = pickAmount.value.coerceIn(0f, 1f)
    internal val heldAt: Float get() = pickAt.value
}

@Composable
internal fun rememberMonthTable(reading: Boolean): MonthTableState {
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current.density
    val still = rememberReduceMotion()
    return remember(density) { MonthTableState(scope, haptic, density, still, reading) }
}

/**
 * The record on its platter. It is drawn over whatever stands behind it in the same box and may reach
 * past its own edges while it is turned over. [scrolled] is how far the page has moved, in pixels.
 */
@Composable
internal fun MonthTurntable(
    table: MonthTableState,
    layout: TableLayout,
    scrolled: () -> Float,
    modifier: Modifier = Modifier
) {
    val still = rememberReduceMotion()
    // In coarser steps than elsewhere: each one has the whole record drawn again.
    val tilt = rememberDeviceTilt(enabled = !still, publishStep = 0.04f)
    Box(modifier = modifier.fillMaxWidth().height(layout.height)) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val gone = scrolled()
            // Out of sight above the page: nothing to work out.
            if (gone > size.height + 120.dp.toPx()) return@Canvas
            drawIntoCanvas {
                table.draw(
                    canvas = it.nativeCanvas,
                    width = size.width,
                    height = size.height,
                    radius = layout.radius.toPx(),
                    centerY = layout.centerY.toPx(),
                    tilt = tilt.value,
                    lowered = smooth(gone / size.height)
                )
            }
        }
        // Touches count on the record only, so the month's name and the keys above it stay free.
        val top = layout.baseline + 6.dp
        val topPx = with(LocalDensity.current) { top.toPx() }
        Box(
            modifier = Modifier
                .padding(top = top)
                .fillMaxSize()
                .pointerInput(table) { detectTapGestures { table.tapAt(it.x, it.y + topPx) } }
                .draggable(
                    state = rememberDraggableState { table.spinBy(it) },
                    orientation = Orientation.Horizontal,
                    onDragStarted = { table.grab(it.y + topPx) },
                    onDragStopped = { table.release(it) }
                )
        )
    }
}

private val DialInk = Color(0xFFECE3D2)
private val DialMuted = Color(0xFFA3978A)
private val DialNumbers = intArrayOf(1, 5, 10, 15, 20, 25, 30)

/**
 * The month as a tuning scale: a bar for every day, a pointer to move along them, and a place at the
 * end for the whole month. [spoken] is what the pointer has tuned in, for screen readers.
 */
@Composable
internal fun MonthDial(
    table: MonthTableState,
    pressed: PressedRecord,
    spoken: String,
    modifier: Modifier = Modifier
) {
    val typo = LocalShabekiTypography.current
    val measurer = rememberTextMeasurer(cacheSize = 12)
    val record = pressed.record
    val count = record.days.size
    val latest by rememberUpdatedState(pressed)
    val listening = remember(record) {
        val most = max(record.days.maxOf { it.listeningMs }, 3_600_000L).toFloat()
        FloatArray(count) { record.days[it].listeningMs / most }
    }
    val reading = remember(record) {
        val most = max(record.days.maxOf { it.readingSeconds }, 1_800L).toFloat()
        FloatArray(count) { record.days[it].readingSeconds / most }
    }

    fun tune(x: Float, width: Float, density: Float) {
        val scale = DialScale(width, density, latest.record.days.size)
        val index = scale.dayAt(x)
        if (index != table.day || (index == null && table.artist != null)) {
            table.tick(if (Build.VERSION.SDK_INT >= 34) HapticFeedbackType.SegmentTick else HapticFeedbackType.TextHandleMove)
        }
        if (index == null) table.light(null)
        table.pick(index)
    }

    var dragX by remember { mutableFloatStateOf(0f) }
    var widthPx by remember { mutableFloatStateOf(1f) }
    val density = LocalDensity.current.density
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(76.dp)
            .onSizeChanged { widthPx = it.width.toFloat() }
            .semantics(mergeDescendants = true) {
                contentDescription = "Day of the month"
                stateDescription = spoken
                progressBarRangeInfo = ProgressBarRangeInfo(
                    current = (table.day?.plus(1) ?: 0).toFloat(),
                    range = 0f..count.toFloat(),
                    steps = count - 1
                )
                setProgress { target ->
                    val at = target.roundToInt().coerceIn(0, count)
                    if (at == 0) table.light(null)
                    table.pick(if (at == 0) null else at - 1)
                    true
                }
            }
            .pointerInput(table) { detectTapGestures { tune(it.x, size.width.toFloat(), density) } }
            .draggable(
                state = rememberDraggableState {
                    dragX += it
                    tune(dragX, widthPx, density)
                },
                orientation = Orientation.Horizontal,
                onDragStarted = {
                    dragX = it.x
                    tune(dragX, widthPx, density)
                }
            )
            .drawWithCache {
                val scale = DialScale(size.width, density, count)
                val style = typo.monoMicro.copy(color = DialMuted)
                val numbers = DialNumbers.map { it to measurer.measure(it.toString(), style) }
                val all = measurer.measure("All", style)
                val foot = 46.dp.toPx()
                val low = 4.dp.toPx()
                val tall = 31.dp.toPx()
                val wide = 3.dp.toPx()
                val thin = 1.2.dp.toPx()
                val numbersTop = 55.dp.toPx()
                onDrawBehind {
                    val over = table.flip.value
                    val held = table.held
                    val lampColor = lerp(Color(0xFFFFB761), Color(0xFF8FD9BD), over)
                    for (d in 0 until count) {
                        val x = scale.x(d.toFloat())
                        val share = mix(listening[d], reading[d], over)
                        val on = 1f - min(1f, abs(table.heldAt - d))
                        val dim = 1f - 0.62f * held * (1f - on)
                        if (share <= 0f) {
                            val quiet = if (d < record.daysBegun) 0.3f else 0.13f
                            drawRect(
                                DialInk.copy(alpha = mix(quiet, 0.95f, held * on)),
                                topLeft = Offset(x - thin / 2f, foot - low),
                                size = Size(thin, low)
                            )
                            continue
                        }
                        val up = low + tall * share * table.barRise(d)
                        val theirs = mix(table.litShareOf(d), 1f, over)
                        drawRect(
                            lampColor.copy(alpha = dim * mix(0.26f, 1f, theirs)),
                            topLeft = Offset(x - wide / 2f, foot - up),
                            size = Size(wide, up)
                        )
                        if (theirs in 0.001f..0.999f) {
                            val part = low + (up - low) * theirs
                            drawRect(
                                lampColor.copy(alpha = dim),
                                topLeft = Offset(x - wide / 2f, foot - part),
                                size = Size(wide, part)
                            )
                        }
                    }
                    for ((number, layout) in numbers) {
                        if (number > count) continue
                        drawText(
                            layout,
                            topLeft = Offset(scale.x(number - 1f) - layout.size.width / 2f, numbersTop)
                        )
                    }
                    drawText(
                        all,
                        color = lerp(DialInk, DialMuted, held),
                        topLeft = Offset(scale.all - all.size.width / 2f, numbersTop)
                    )

                    val at = scale.x(table.pointer(scale.allDay))
                    val stem = 1.6.dp.toPx()
                    val knob = 3.2.dp.toPx()
                    drawRect(
                        Color(0x66000000),
                        topLeft = Offset(at + stem * 0.6f, knob * 2f),
                        size = Size(stem, foot + 5.dp.toPx() - knob * 2f)
                    )
                    drawRoundRect(
                        DialInk,
                        topLeft = Offset(at - stem / 2f, knob),
                        size = Size(stem, foot + 5.dp.toPx() - knob),
                        cornerRadius = CornerRadius(stem / 2f)
                    )
                    drawCircle(DialInk, radius = knob, center = Offset(at, knob))
                }
            }
    )
}

/** Where the days lie along a dial [width] pixels wide. */
private class DialScale(width: Float, density: Float, private val days: Int) {
    private val first = 7f * density
    private val last = width - 46f * density
    val all = width - 11f * density

    fun x(day: Float): Float = first + (last - first) * day / (days - 1)

    /** The whole month's place, counted in days like everything else on the dial. */
    val allDay: Float get() = (all - first) / (last - first) * (days - 1)

    /** The day at [x], or null at the end where the whole month is. */
    fun dayAt(x: Float): Int? {
        if (x > (last + all) / 2f) return null
        return ((x - first) / (last - first) * (days - 1)).roundToInt().coerceIn(0, days - 1)
    }
}
