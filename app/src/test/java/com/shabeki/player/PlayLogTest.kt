package com.shabeki.player

import com.shabeki.player.audio.PlayLog
import com.shabeki.player.data.model.SourceType
import com.shabeki.player.data.model.Track
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The time that is written down for each play, with a clock that only moves when it is told to. */
class PlayLogTest {

    private val job = Job()
    private val saves = Channel<Unit>()
    private var now = 1_000L

    /** What was written down: the song of each line, and how long it was played. */
    private val songs = mutableListOf<String>()
    private val played = mutableMapOf<Long, Long>()
    private var keeping = true

    /** What was told about how long a play had been heard. */
    private val told = mutableListOf<Pair<String, Long>>()

    private val log = PlayLog(
        scope = CoroutineScope(job + Dispatchers.Unconfined),
        begin = { track -> songs += track.id; if (keeping) songs.size.toLong() else 0L },
        save = { line, ms -> played[line] = ms },
        heard = { track, ms -> told += track.id to ms },
        clock = { now },
        untilNextSave = { saves.receive() }
    )

    private val soWhat = track("so-what")
    private val feather = track("feather")

    private fun track(id: String) = Track(id, id, "", "", "", "", 200_000L, SourceType.LOCAL, "content://$id")

    private fun pass(seconds: Int) {
        now += seconds * 1_000L
    }

    @After
    fun stop() = job.cancel()

    @Test
    fun aLongPlayIsSavedWhileItGoesOn() {
        log.nowPlaying(soWhat)
        pass(10)
        assertTrue(saves.trySend(Unit).isSuccess)
        assertEquals(mapOf(1L to 10_000L), played)
        pass(10)
        assertTrue(saves.trySend(Unit).isSuccess)
        assertEquals(mapOf(1L to 20_000L), played)
    }

    @Test
    fun howLongHasBeenHeardIsToldAsItGoesOn() {
        log.nowPlaying(soWhat)
        pass(10)
        assertTrue(saves.trySend(Unit).isSuccess)
        pass(5)
        log.nowPlaying(null)
        assertEquals(listOf("so-what" to 10_000L, "so-what" to 15_000L), told)
    }

    @Test
    fun whatIsLeftIsSavedWhenTheNextSongComesOn() {
        log.nowPlaying(soWhat)
        pass(3)
        log.nowPlaying(feather)
        pass(4)
        log.nowPlaying(null)
        assertEquals(listOf("so-what", "feather"), songs)
        assertEquals(mapOf(1L to 3_000L, 2L to 4_000L), played)
    }

    @Test
    fun aPauseIsNotCounted() {
        log.nowPlaying(soWhat)
        pass(5)
        log.nowPlaying(null)
        pass(600)
        log.nowPlaying(soWhat)
        pass(5)
        log.nowPlaying(null)
        assertEquals(listOf("so-what"), songs)
        assertEquals(mapOf(1L to 10_000L), played)
    }

    @Test
    fun theNextMorningItIsAnotherPlay() {
        log.nowPlaying(soWhat)
        pass(60)
        log.nowPlaying(null)
        pass(9 * 3600)
        log.nowPlaying(soWhat)
        pass(30)
        log.nowPlaying(null)
        assertEquals(listOf("so-what", "so-what"), songs)
        assertEquals(mapOf(1L to 60_000L, 2L to 30_000L), played)
    }

    @Test
    fun aSongThatComesBackIsAnotherPlay() {
        log.nowPlaying(soWhat)
        pass(60)
        log.nowPlaying(feather)
        pass(60)
        log.nowPlaying(soWhat)
        assertEquals(listOf("so-what", "feather", "so-what"), songs)
    }

    @Test
    fun nothingIsSavedForAGuest() {
        keeping = false
        log.nowPlaying(soWhat)
        pass(10)
        assertTrue(saves.trySend(Unit).isSuccess)
        log.nowPlaying(null)
        assertTrue(played.isEmpty())
        // Scrobbling still hears of it, as it always has.
        assertTrue("so-what" to 10_000L in told)
    }
}
