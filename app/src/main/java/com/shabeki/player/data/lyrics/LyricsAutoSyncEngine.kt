package com.shabeki.player.data.lyrics

import com.shabeki.player.data.model.LyricsResult
import com.shabeki.player.data.model.SourceType
import com.shabeki.player.data.model.Track
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

sealed interface AutoSyncStatus {
    data object Idle : AutoSyncStatus
    data object Analyzing : AutoSyncStatus
    data class Applied(
        val offsetMs: Long,
        val matchedLines: Int,
        val driftCorrected: Boolean
    ) : AutoSyncStatus
    data class Failed(val message: String) : AutoSyncStatus
}

/**
 * Coordinates PCM audio decoding + vocal-onset DSP alignment and persists the resulting
 * offset or drift-corrected lines to Room.
 */
class LyricsAutoSyncEngine(
    private val decoder: AudioPcmDecoder,
    private val lyricsRepository: LyricsRepository
) {

    suspend fun autoSyncTrack(
        track: Track,
        currentLyrics: LyricsResult
    ): Pair<LyricsResult?, AutoSyncStatus> {
        if (track.isLiveStream || track.sourceType == SourceType.RADIO || track.sourceType == SourceType.AUDIOBOOK) {
            return null to AutoSyncStatus.Failed("Auto sync isn't available for this audio.")
        }
        val timedCount = currentLyrics.lines.count { it.timeMs >= 0L && it.text.isNotBlank() }
        if (!currentLyrics.isSynced || timedCount < 3) {
            return null to AutoSyncStatus.Failed("Synced lyrics are needed before auto sync can run.")
        }

        val decoded = decoder.decodeToMono16k(track)
            ?: return null to AutoSyncStatus.Failed("Could not read audio for this song.")

        val analysis = withContext(Dispatchers.Default) {
            LyricsAutoSyncDsp.analyzeAlignment(decoded.mono16kSamples, currentLyrics.lines)
        }

        if (!analysis.isConfident) {
            return null to AutoSyncStatus.Failed("Couldn't match singing to these lyrics. Try nudging by hand.")
        }

        return if (analysis.requiresDriftAdjustment) {
            val shifted = LyricsAutoSyncDsp.applyDriftAndOffsetToLines(
                lines = currentLyrics.lines,
                offsetMs = analysis.offsetMs,
                driftScale = analysis.driftScale
            )
            val saved = lyricsRepository.saveUserEditedLyrics(track, shifted, offsetMs = 0L)
            saved to AutoSyncStatus.Applied(
                offsetMs = 0L,
                matchedLines = analysis.matchedLines,
                driftCorrected = true
            )
        } else {
            val clampedOffset = analysis.offsetMs.coerceIn(-10_000L, 10_000L)
            lyricsRepository.saveOffset(track, currentLyrics, clampedOffset)
            currentLyrics.copy(offsetMs = clampedOffset) to AutoSyncStatus.Applied(
                offsetMs = clampedOffset,
                matchedLines = analysis.matchedLines,
                driftCorrected = false
            )
        }
    }
}
