package com.shabeki.player

import com.shabeki.player.audio.PlayLog
import com.shabeki.player.data.model.PendingScrobble
import com.shabeki.player.data.model.ScrobbleConfig
import com.shabeki.player.data.model.SourceType
import com.shabeki.player.data.model.Track
import com.shabeki.player.data.source.ScrobbleBatchResult
import com.shabeki.player.data.source.Scrobbler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** What is sent to ListenBrainz or Last.fm as songs are heard. */
class ScrobblerTest {

    private val job = Job()
    private val scope = CoroutineScope(job + Dispatchers.Unconfined)
    private var config = ScrobbleConfig(enabled = true, listenBrainzToken = "token")
    private var waiting = emptyList<PendingScrobble>()
    private var online = true

    /** The titles of each send. */
    private val sends = mutableListOf<List<String>>()

    private val scrobbler = Scrobbler(
        scope = scope,
        config = { config },
        waiting = { waiting },
        keep = { waiting = it },
        submit = { _, items ->
            sends += items.map { it.title }
            if (online) ScrobbleBatchResult(emptyList(), items.size) else ScrobbleBatchResult(items, 0, "offline")
        },
        now = { 5_000_000L }
    )

    /** 200 seconds long, so it counts after 100. */
    private fun track(title: String, source: SourceType = SourceType.LOCAL) =
        Track(title, title, "Nujabes", "", "", "", 200_000L, source, "content://$title")

    @After
    fun stop() = job.cancel()

    @Test
    fun aSongIsSentOnceWhenHalfOfItHasBeenHeard() {
        val feather = track("Feather")
        scrobbler.played(feather, 90_000L)
        assertTrue(sends.isEmpty())
        scrobbler.played(feather, 100_000L)
        scrobbler.played(feather, 110_000L)
        assertEquals(listOf(listOf("Feather")), sends)
        assertEquals("Scrobbled 'Feather'", scrobbler.message.value)
        assertTrue(waiting.isEmpty())
    }

    @Test
    fun whatCouldNotBeSentGoesWithTheNextOne() {
        online = false
        scrobbler.played(track("Feather"), 100_000L)
        assertEquals(listOf("Feather"), waiting.map { it.title })
        assertEquals(5_000L, waiting.single().timestampEpochSec)
        assertEquals("Queued scrobble (offline)", scrobbler.message.value)

        online = true
        scrobbler.played(track("Luv Sic"), 100_000L)
        assertEquals(listOf("Feather", "Luv Sic"), sends.last())
        assertTrue(waiting.isEmpty())
    }

    @Test
    fun nothingIsSentUntilScrobblingIsOn() {
        config = config.copy(enabled = false)
        val feather = track("Feather")
        scrobbler.played(feather, 120_000L)
        assertTrue(sends.isEmpty())
        assertNull(scrobbler.message.value)

        config = config.copy(enabled = true)
        scrobbler.played(feather, 130_000L)
        assertEquals(listOf(listOf("Feather")), sends)
    }

    @Test
    fun radioAndAudiobooksAreNeverSent() {
        scrobbler.played(track("Main Mix", SourceType.RADIO), 900_000L)
        scrobbler.played(track("Chapter 1", SourceType.AUDIOBOOK), 900_000L)
        assertTrue(sends.isEmpty())
    }

    /** The play log follows the player, so no screen has to be there for a song to be sent. */
    @Test
    fun aSongIsSentWhileItPlaysWithNoScreenAtAll() {
        var now = 0L
        val ticks = Channel<Unit>()
        val log = PlayLog(
            scope = scope,
            begin = { 1L },
            save = { _, _ -> },
            heard = scrobbler::played,
            clock = { now },
            untilNextSave = { ticks.receive() }
        )
        log.nowPlaying(track("Feather"))
        now += 100_000L
        assertTrue(ticks.trySend(Unit).isSuccess)
        assertEquals(listOf(listOf("Feather")), sends)
    }
}
