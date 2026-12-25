package com.shabeki.player.audio

import android.os.SystemClock
import com.shabeki.player.data.model.Track
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Writes down what is played and for how long. It follows the player itself and not the app's screen, which is
 * gone once the app is swiped away while the music plays on.
 */
class PlayLog(
    scope: CoroutineScope,
    /** Starts a line for a play and gives its number, or 0 when nothing is to be kept. */
    private val begin: suspend (Track) -> Long,
    private val save: suspend (line: Long, playedMs: Long) -> Unit,
    /** Told how long the current play has been heard, at every save; also when nothing is to be kept. */
    private val heard: (Track, playedMs: Long) -> Unit = { _, _ -> },
    private val clock: () -> Long = { SystemClock.elapsedRealtime() },
    private val untilNextSave: suspend () -> Unit = { delay(SAVE_EVERY_MS) }
) {
    private val playing = MutableStateFlow<Track?>(null)

    private var trackId: String? = null
    private var line = 0L
    private var playedMs = 0L
    private var stoppedAt = 0L

    init {
        scope.launch {
            playing.collectLatest { track -> if (track != null) follow(track) }
        }
    }

    /** Tells what is playing from now on; null while nothing is. */
    fun nowPlaying(track: Track?) {
        playing.value = track
    }

    /** Runs for as long as [track] plays without a pause. */
    private suspend fun follow(track: Track) {
        var since = clock()
        // Going on after a pause is still the same play, but the next morning it is another one.
        if (track.id != trackId || since - stoppedAt > LONG_PAUSE_MS) {
            line = begin(track)
            trackId = track.id
            playedMs = 0L
        }

        suspend fun addUp() {
            val now = clock()
            playedMs += now - since
            since = now
            if (playedMs > 0L) {
                if (line > 0L) save(line, playedMs)
                heard(track, playedMs)
            }
        }

        try {
            while (true) {
                untilNextSave()
                addUp()
            }
        } finally {
            withContext(NonCancellable) { addUp() }
            stoppedAt = since
        }
    }

    companion object {
        /** A station or a chapter can run for hours, and the app can be ended at any moment. */
        private const val SAVE_EVERY_MS = 10_000L

        const val LONG_PAUSE_MS = 60 * 60_000L
    }
}
