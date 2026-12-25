package com.shabeki.player.data.source

import com.shabeki.player.data.model.PendingScrobble
import com.shabeki.player.data.model.ScrobbleConfig
import com.shabeki.player.data.model.Track
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Sends a play to ListenBrainz or Last.fm once enough of it has been heard. The play log, which follows the
 * player, tells it how far a play has got, so it goes on after the app is swiped away. What could not be sent
 * waits and goes with the next one.
 */
class Scrobbler(
    private val scope: CoroutineScope,
    private val config: suspend () -> ScrobbleConfig,
    private val waiting: suspend () -> List<PendingScrobble>,
    private val keep: suspend (List<PendingScrobble>) -> Unit,
    private val submit: suspend (ScrobbleConfig, List<PendingScrobble>) -> ScrobbleBatchResult,
    private val now: () -> Long = { System.currentTimeMillis() }
) {
    private var lastTrackId: String? = null
    private val oneAtATime = Mutex()
    private val _message = MutableStateFlow<String?>(null)

    /** What became of the latest one, for the settings page. */
    val message: StateFlow<String?> = _message.asStateFlow()

    /** Called as a play goes on, with how long it has been heard so far. */
    fun played(track: Track, playedMs: Long) {
        if (!ScrobbleClient.isScrobbleEligible(track, playedMs)) return
        val heardAt = now()
        scope.launch { oneAtATime.withLock { send(track, heardAt) } }
    }

    private suspend fun send(track: Track, heardAt: Long) {
        if (track.id == lastTrackId) return
        val config = config()
        if (!config.isReady) return
        lastTrackId = track.id
        val heard = PendingScrobble(
            id = "${track.id}_$heardAt",
            title = track.title,
            artist = track.artist,
            album = track.album,
            durationSec = (track.durationMs / 1000L).coerceAtLeast(0L),
            timestampEpochSec = heardAt / 1000L
        )
        val items = (waiting() + heard).takeLast(WAITING_LIMIT)
        keep(items)
        val result = submit(config, items)
        keep(result.remainingPending)
        when {
            result.submittedCount > 0 -> _message.value = "Scrobbled '${track.title}'"
            result.lastError != null -> _message.value = "Queued scrobble (${result.lastError})"
        }
    }

    private companion object {
        const val WAITING_LIMIT = 100
    }
}
