package com.shabeki.player.data.source

import com.shabeki.player.data.model.Track
import com.shabeki.player.data.model.VinylSidesSplit
import kotlin.math.abs

/**
 * Splits a long album or playlist into balanced Side A and Side B sequences,
 * mimicking flipping a physical LP or cassette with a brief pause between sides.
 */
object SideSplitEngine {

    private const val FALLBACK_TRACK_MS = 210_000L

    fun shouldOfferSplit(tracks: List<Track>): Boolean {
        if (tracks.size < 2) return false
        val totalMs = tracks.sumOf { effectiveDuration(it) }
        return tracks.size >= 4 || totalMs >= 16 * 60_000L
    }

    fun splitIntoSides(tracks: List<Track>): VinylSidesSplit? {
        if (tracks.size < 2) return null
        val durations = tracks.map(::effectiveDuration)
        val totalMs = durations.sum()

        var bestSplitIdx = tracks.size / 2
        var bestDiff = Long.MAX_VALUE
        var prefix = 0L

        for (i in 0 until tracks.lastIndex) {
            prefix += durations[i]
            val suffix = totalMs - prefix
            val diff = abs(prefix - suffix)
            if (diff < bestDiff) {
                bestDiff = diff
                bestSplitIdx = i + 1
            }
        }

        val sideA = tracks.subList(0, bestSplitIdx).mapIndexed { idx, t ->
            t.copy(sideCode = "A${idx + 1}")
        }
        val sideB = tracks.subList(bestSplitIdx, tracks.size).mapIndexed { idx, t ->
            t.copy(sideCode = "B${idx + 1}")
        }
        val aMs = sideA.sumOf(::effectiveDuration)
        val bMs = sideB.sumOf(::effectiveDuration)

        return VinylSidesSplit(
            sideATracks = sideA,
            sideBTracks = sideB,
            sideADurationMs = aMs,
            sideBDurationMs = bMs
        )
    }

    private fun effectiveDuration(track: Track): Long =
        if (track.durationMs > 0L) track.durationMs else FALLBACK_TRACK_MS
}
