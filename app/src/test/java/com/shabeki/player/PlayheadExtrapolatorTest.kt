package com.shabeki.player

import com.shabeki.player.ui.components.PlayheadExtrapolator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Random
import kotlin.math.abs
import kotlin.math.max

class PlayheadExtrapolatorTest {

    private val frameNs = 16_666_667L // 60 Hz

    @Test
    fun staysMonotonicAndCloseUnderJitteryTicks() {
        val rnd = Random(42)
        val x = PlayheadExtrapolator()
        x.reset(positionMs = 0L, speedHint = 1f)
        var reported = 0L
        var nextTickNs = 300_000_000L
        var last = Long.MIN_VALUE
        var worst = 0L
        for (frame in 0 until 60 * 20) {
            val now = frame * frameNs
            if (now >= nextTickNs) {
                // Ticks arrive every 260..340 ms and lag the audio clock by 0..30 ms.
                reported = now / 1_000_000L - rnd.nextInt(31)
                nextTickNs = now + (260L + rnd.nextInt(81)) * 1_000_000L
            }
            val shown = x.step(now, reported, 1f)
            assertTrue("frame $frame went backwards: $last -> $shown", shown >= last)
            last = shown
            if (frame > 120) worst = max(worst, abs(shown - now / 1_000_000L))
        }
        assertTrue("worst error $worst ms", worst < 90)
    }

    @Test
    fun learnsASpeedTheHintDoesNotKnow() {
        val x = PlayheadExtrapolator()
        x.reset(positionMs = 0L, speedHint = 1f)
        val speed = 1.45
        var reported = 0L
        var last = Long.MIN_VALUE
        val frames = 60 * 8
        for (frame in 0 until frames) {
            val now = frame * frameNs
            if (frame % 18 == 0) reported = (now / 1e6 * speed).toLong() // a tick every 300 ms
            val shown = x.step(now, reported, 1f)
            assertTrue("frame $frame went backwards: $last -> $shown", shown >= last)
            last = shown
        }
        assertEquals(speed, x.currentRate, 0.03)
        val trueMs = (frames - 1) * frameNs / 1e6 * speed
        assertTrue("tracks the true position: $last vs $trueMs", abs(last - trueMs) < 60)
    }

    @Test
    fun firstTickAfterAStartDoesNotSkewTheRate() {
        // The clock starts between two ticks, so the first interval is only part of one.
        val x = PlayheadExtrapolator()
        x.reset(positionMs = 1_000L, speedHint = 1f)
        var now = 200_000_000L
        x.step(now, 1_000L, 1f)
        now += 9 * frameNs // 150 ms later the next tick lands, 300 ms of audio after the last one
        x.step(now, 1_300L, 1f)
        assertEquals("a partial interval must not calibrate", 1.0, x.currentRate, 1e-9)
    }

    @Test
    fun seeksSnapImmediatelyBothWays() {
        val x = PlayheadExtrapolator()
        x.reset(positionMs = 10_000L, speedHint = 1f)
        var now = 0L
        var reported = 10_000L
        repeat(30) {
            x.step(now, reported, 1f)
            now += frameNs
        }
        reported = 95_000L
        assertEquals(95_000L, x.step(now, reported, 1f))
        now += frameNs
        assertTrue(x.step(now, reported, 1f) in 95_000L..95_040L)
        repeat(30) {
            now += frameNs
            x.step(now, reported, 1f)
        }
        reported = 2_000L
        now += frameNs
        assertEquals(2_000L, x.step(now, reported, 1f))
    }

    @Test
    fun stopsAtTheStallCapWhenTicksStop() {
        val x = PlayheadExtrapolator()
        x.reset(positionMs = 5_000L, speedHint = 1f)
        var now = 0L
        var shown = 0L
        repeat(60 * 5) {
            shown = x.step(now, 5_000L, 1f)
            now += frameNs
        }
        assertEquals(5_000L + PlayheadExtrapolator.STALL_MS.toLong(), shown)
        assertEquals("the wave freezes while stalled", 0.0, x.travelDeltaMs, 0.0)
    }

    @Test
    fun speedChangeIsSmoothAndRecalibrates() {
        val x = PlayheadExtrapolator()
        x.reset(positionMs = 0L, speedHint = 1f)
        var reported = 0L
        var last = 0L
        var hint = 1f
        for (frame in 0 until 60 * 6) {
            val nowMs = frame * frameNs / 1e6
            if (frame == 190) hint = 2f
            val trueMs = if (nowMs < 3_166.0) nowMs else 3_166.0 + (nowMs - 3_166.0) * 2
            if (frame % 18 == 0) reported = trueMs.toLong()
            val shown = x.step(frame * frameNs, reported, hint)
            if (frame > 0) assertTrue("frame $frame stepped ${shown - last} ms", shown - last in 0..45)
            last = shown
        }
        assertEquals(2.0, x.currentRate, 0.05)
    }
}
