package com.shabeki.player.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.runtime.withFrameNanos
import kotlinx.coroutines.delay
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToLong

/** Playback time, in ms, that moves the seekbar wave forward by one full wavelength. */
internal const val PLAYHEAD_WAVE_PERIOD_MS = 2000f

/** The travel accumulator wraps at a whole number of wave periods so float precision never degrades. */
private const val TRAVEL_WRAP_MS = PLAYHEAD_WAVE_PERIOD_MS * 500.0

/**
 * Turns the player's coarse position ticks (about every 300 ms) into a smooth, monotonic playhead.
 *
 * Between ticks it extrapolates at the playback rate. When a tick arrives, small errors are
 * slewed away over [SLEW_MS] instead of snapping, so the head never steps backwards. Seeks and
 * other discontinuities snap at once. The rate starts from the speed hint and then calibrates
 * itself from the ticks, so a playback-speed override the UI doesn't know about still looks right.
 *
 * Pure Kotlin so it can be unit tested without Compose.
 */
internal class PlayheadExtrapolator {

    private var anchorMs = 0.0
    private var anchorNs = 0L
    private var rate = 1.0
    private var hintSeen = Float.NaN
    private var correction = 0.0
    private var correctionStartNs = 0L
    private var lastReported = 0L
    private var lastReportNs = 0L
    private var lastFrameNs = 0L
    private var displayed = 0.0
    private var started = false

    // True once a normal tick has been seen since the last start, seek or speed change, so the
    // next interval runs between two real ticks and can calibrate the rate.
    private var rateSampleValid = false

    /** Playback time that passed during the last [step]; 0 while stalled. Drives the wave phase. */
    var travelDeltaMs: Double = 0.0
        private set

    val currentRate: Double get() = rate

    fun reset(positionMs: Long, speedHint: Float) {
        started = false
        anchorMs = positionMs.toDouble()
        displayed = anchorMs
        lastReported = positionMs
        rate = hintRate(speedHint)
        hintSeen = speedHint
        correction = 0.0
        travelDeltaMs = 0.0
        rateSampleValid = false
    }

    fun step(nowNs: Long, reportedMs: Long, speedHint: Float): Long {
        if (!started) {
            started = true
            anchorMs = reportedMs.toDouble()
            anchorNs = nowNs
            lastReported = reportedMs
            lastReportNs = nowNs
            lastFrameNs = nowNs
            displayed = anchorMs
            correction = 0.0
            correctionStartNs = nowNs
            travelDeltaMs = 0.0
            rateSampleValid = false
            if (speedHint != hintSeen) {
                rate = hintRate(speedHint)
                hintSeen = speedHint
            }
            return reportedMs
        }
        if (speedHint != hintSeen) {
            anchorMs = displayed
            anchorNs = nowNs
            correction = 0.0
            rate = hintRate(speedHint)
            hintSeen = speedHint
            rateSampleValid = false
        }
        val scale = max(1.0, rate)
        val slew = ((nowNs - correctionStartNs) / 1e6 / SLEW_MS).coerceIn(0.0, 1.0)
        var p = anchorMs + (nowNs - anchorNs) / 1e6 * rate + correction * slew
        // Never run away from a ticker that stopped reporting.
        val cap = lastReported + STALL_MS * scale
        val stalled = p >= cap
        if (stalled) p = cap

        if (reportedMs != lastReported) {
            val err = reportedMs - p
            if (err < -BACK_TOLERANCE_MS * rate || abs(err) > JUMP_MS * scale + JUMP_PAD_MS) {
                // A seek or a real discontinuity: snap to it.
                anchorMs = reportedMs.toDouble()
                anchorNs = nowNs
                correction = 0.0
                p = anchorMs
                rateSampleValid = false
            } else {
                val dtWall = (nowNs - lastReportNs) / 1e6
                val dPos = (reportedMs - lastReported).toDouble()
                if (rateSampleValid && dtWall in RATE_WINDOW_MIN_MS..RATE_WINDOW_MAX_MS && dPos > 0.0) {
                    rate += RATE_EMA * ((dPos / dtWall).coerceIn(MIN_RATE, MAX_RATE) - rate)
                }
                // Re-anchor at what is on screen and slew the remaining error in.
                anchorMs = p
                anchorNs = nowNs
                correction = err
                correctionStartNs = nowNs
                rateSampleValid = true
            }
            lastReported = reportedMs
            lastReportNs = nowNs
        }
        travelDeltaMs = if (stalled) 0.0 else ((nowNs - lastFrameNs) / 1e6 * rate).coerceAtLeast(0.0)
        displayed = p
        lastFrameNs = nowNs
        return p.roundToLong()
    }

    private fun hintRate(speedHint: Float): Double =
        if (speedHint.isFinite() && speedHint > 0f) speedHint.toDouble().coerceIn(0.1, 4.0) else 1.0

    companion object {
        const val SLEW_MS = 250.0
        const val BACK_TOLERANCE_MS = 160.0
        const val JUMP_MS = 420.0
        const val JUMP_PAD_MS = 60.0
        const val STALL_MS = 600.0
        const val RATE_EMA = 0.25
        const val RATE_WINDOW_MIN_MS = 120.0
        const val RATE_WINDOW_MAX_MS = 1200.0
        const val MIN_RATE = 0.5
        const val MAX_RATE = 2.5
    }
}

/**
 * A smooth playhead for drawing. Read [positionMs] and [travelMs] only inside draw, layout,
 * graphicsLayer or derivedStateOf blocks, so the frame-by-frame updates never recompose.
 */
@Stable
internal class PlayheadClock(initialMs: Long) {
    private val pos = mutableLongStateOf(initialMs)
    private val travel = mutableFloatStateOf(0f)
    private var travelAccumulator = 0.0
    internal val extrapolator = PlayheadExtrapolator()

    val positionMs: Long get() = pos.longValue

    /** Monotonic playback time used for the wave phase. Frozen while paused or stalled. */
    val travelMs: Float get() = travel.floatValue

    internal fun set(ms: Long) {
        pos.longValue = ms
    }

    internal fun publish(ms: Long, travelDeltaMs: Double) {
        pos.longValue = ms
        if (travelDeltaMs > 0.0) {
            travelAccumulator = (travelAccumulator + travelDeltaMs) % TRAVEL_WRAP_MS
            travel.floatValue = travelAccumulator.toFloat()
        }
    }
}

/**
 * Runs a [PlayheadClock]. While [isRunning] it publishes an extrapolated position every frame,
 * or less often when [frameBudgetMs] says a frame would not move anything. Otherwise it simply
 * follows the raw position, so seeks while paused still show, and requests no frames at all.
 */
@Composable
internal fun rememberPlayheadClock(
    resetKey: Any?,
    rawPositionMs: () -> Long,
    isRunning: Boolean,
    speedHint: Float,
    frameBudgetMs: () -> Long = { 0L }
): PlayheadClock {
    val latestRaw by rememberUpdatedState(rawPositionMs)
    val latestHint by rememberUpdatedState(speedHint)
    val latestBudget by rememberUpdatedState(frameBudgetMs)
    // withoutReadObservation: this one read must not subscribe composition to every position tick.
    val clock = remember(resetKey) {
        PlayheadClock(Snapshot.withoutReadObservation { rawPositionMs() })
    }
    LaunchedEffect(clock, isRunning) {
        if (!isRunning) {
            snapshotFlow { latestRaw() }.collect { clock.set(it) }
        } else {
            val extrapolator = clock.extrapolator
            extrapolator.reset(Snapshot.withoutReadObservation { latestRaw() }, latestHint)
            while (true) {
                val budget = latestBudget()
                if (budget > 0L) delay(budget)
                withFrameNanos { now ->
                    clock.publish(
                        extrapolator.step(now, latestRaw(), latestHint),
                        extrapolator.travelDeltaMs
                    )
                }
            }
        }
    }
    return clock
}
