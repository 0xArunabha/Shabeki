package com.shabeki.player

import com.shabeki.player.data.model.DailyReadingStat
import com.shabeki.player.data.model.ListeningLogEntry
import com.shabeki.player.data.model.SourceType
import com.shabeki.player.data.model.Track
import com.shabeki.player.data.source.MonthRecord
import com.shabeki.player.data.source.MonthRecordCopy
import com.shabeki.player.data.source.MonthRecordEngine
import com.shabeki.player.data.source.MonthSongs
import com.shabeki.player.data.source.NavidromeProvider
import com.shabeki.player.data.source.RecordPick
import com.shabeki.player.data.source.SongFinder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneOffset

/** The songs of the monthly record: how they are listed, found again and played. */
class MonthSongsTest {

    private fun at(day: Int, hour: Int, minute: Int = 0): Long =
        LocalDateTime.of(2026, 11, day, hour, minute).toInstant(ZoneOffset.UTC).toEpochMilli()

    private fun play(
        whenMs: Long,
        title: String,
        artist: String = "Miles Davis",
        seconds: Int = 240,
        id: String = "local_$title",
        source: SourceType = SourceType.LOCAL,
        album: String = "Kind of Blue"
    ) = ListeningLogEntry(0L, id, title, artist, album, "", source, "FLAC", whenMs, seconds * 1000L)

    private fun month(vararg logs: ListeningLogEntry, reading: List<DailyReadingStat> = emptyList()): MonthRecord =
        MonthRecordEngine.build(
            "2026-11", logs.toList(), 0L, emptyList(), emptyMap(), reading,
            LocalDateTime.of(2026, 12, 24, 12, 0).toInstant(ZoneOffset.UTC).toEpochMilli(), ZoneOffset.UTC
        )

    private fun track(id: String, title: String, artist: String = "Miles Davis") =
        Track(id, title, artist, "", "", "", 200_000L, SourceType.LOCAL, "content://$id")

    private val month = RecordPick()

    /** Days since the month began. */
    private fun place(day: Int, hour: Int, minute: Float = 0f) = day - 1 + (hour * 60f + minute) / 1440f

    // The lists

    @Test
    fun theMostPlayedSongComesFirst() {
        val record = month(
            play(at(2, 21), "Blue in Green", seconds = 330),
            play(at(3, 21), "So What", seconds = 200),
            play(at(5, 20), "So What", seconds = 540),
            play(at(9, 22), "So What", seconds = 200),
            play(at(9, 23), "Freddie Freeloader", seconds = 600)
        )
        val lines = MonthSongs.list(record, month)
        assertEquals(listOf("So What", "Freddie Freeloader", "Blue in Green"), lines.map { it.song.title })
        assertEquals(listOf(3, 1, 1), lines.map { it.times })
        // The needle finds it where it was heard longest, half-way through.
        assertEquals(place(5, 20, 4.5f), lines[0].needle, 0.0001f)
        assertEquals(place(3, 21), lines[0].first, 0.0001f)
    }

    @Test
    fun aDayIsListedTheWayItWasPlayed() {
        val record = month(
            play(at(4, 9), "So What", seconds = 500),
            play(at(5, 20), "Freddie Freeloader"),
            play(at(5, 20, 10), "So What"),
            play(at(5, 20, 20), "Freddie Freeloader", seconds = 600),
            play(at(6, 0), "Blue in Green")
        )
        val lines = MonthSongs.list(record, RecordPick(day = 4))
        assertEquals(listOf("Freddie Freeloader", "So What"), lines.map { it.song.title })
        assertEquals(listOf(2, 1), lines.map { it.times })
        assertEquals(place(5, 20), lines[0].first, 0.0001f)
        // That day's play, not the longer one of the day before.
        assertEquals(place(5, 20, 12f), lines[1].needle, 0.0001f)
        assertEquals(place(5, 20, 25f), lines[0].needle, 0.0001f)
        assertTrue(MonthSongs.list(record, RecordPick(day = 7)).isEmpty())
    }

    @Test
    fun anArtistsListHoldsTheirSongsOnly() {
        val record = month(
            play(at(1, 9), "So What"),
            play(at(1, 10), "Feather", artist = "Nujabes"),
            play(at(2, 10), "Feather", artist = "Nujabes")
        )
        assertEquals(listOf("Feather"), MonthSongs.list(record, RecordPick(artist = "Nujabes")).map { it.song.title })
        assertEquals(listOf("Feather", "So What"), MonthSongs.list(record, month).map { it.song.title })
    }

    @Test
    fun whatWasSkippedIsLeftOutUnlessNothingElseIsLeft() {
        val record = month(
            play(at(1, 9), "Skipped", seconds = 8),
            play(at(1, 10), "So What"),
            play(at(1, 11), "So What", seconds = 12),
            play(at(2, 9), "Skipped", seconds = 9)
        )
        val lines = MonthSongs.list(record, month)
        assertEquals(listOf("So What"), lines.map { it.song.title })
        assertEquals(1, lines[0].times)
        assertEquals(listOf("Skipped"), MonthSongs.list(record, RecordPick(day = 1)).map { it.song.title })
    }

    @Test
    fun theSameSongFromTwoPlacesIsOneSong() {
        val record = month(
            play(at(1, 9), "So What"),
            play(at(2, 9), "So What", id = "ytm_ylXk1LBvIqU", source = SourceType.YTM),
            // Nobody is named here, so nothing says that these two are the same.
            play(at(3, 9), "Track 1", artist = "Unknown Artist", id = "local_7"),
            play(at(3, 10), "Track 1", artist = "Unknown Artist", id = "local_8")
        )
        val lines = MonthSongs.list(record, month)
        assertEquals(3, lines.size)
        assertEquals(2, lines[0].times)
        assertEquals(listOf("ytm_ylXk1LBvIqU", "local_So What"), lines[0].song.sources.map { it.trackId })
        assertNull(lines[1].song.artist)
    }

    @Test
    fun aSongKeepsTheNameItHasNow() {
        val record = month(
            play(at(1, 9), "so what (live)", artist = "Unknown Artist", id = "local_1"),
            play(at(2, 9), "So What", id = "local_1")
        )
        val song = MonthSongs.list(record, month).single()
        assertEquals("So What", song.song.title)
        assertEquals("Miles Davis", song.song.artist)
        assertEquals(2, song.times)
    }

    @Test
    fun theRadioAndAudiobooksAreNotSongs() {
        val record = month(
            play(at(1, 9), "Paradise", artist = "Eclectic mix", seconds = 3600, id = "radio_1", source = SourceType.RADIO),
            play(at(1, 12), "Chapter 1", artist = "A Novelist", seconds = 3600, id = "ab_1_ch_0", source = SourceType.AUDIOBOOK),
            play(at(2, 9), "So What")
        )
        assertEquals(listOf("So What"), MonthSongs.list(record, month).map { it.song.title })
        assertTrue(MonthSongs.list(record, RecordPick(day = 0)).isEmpty())
    }

    @Test
    fun noListIsEndless() {
        val many = (0 until 150).map { play(at(1 + it % 28, 9 + it % 12, it % 60), "Song $it", id = "local_$it") }
        val record = month(*many.toTypedArray())
        assertEquals(150, record.songs.size)
        assertEquals(MonthSongs.LONGEST, MonthSongs.list(record, month).size)
    }

    // Found again

    @Test
    fun aSongIsFoundInTheLibraryOrOnline() {
        val record = month(
            play(at(1, 1), "Same file", id = "local_1"),
            play(at(1, 2), "Now another file", id = "local_2"),
            play(at(1, 3), "Streamed", id = "ytm_a_b-C1d2E3f", source = SourceType.YTM),
            play(at(1, 4), "From the server", id = "nd_abc_12", source = SourceType.NAVIDROME),
            play(at(1, 5), "Gone", id = "local_3"),
            play(at(1, 6), "Track 1", artist = "Unknown Artist", id = "local_4")
        )
        val finder = SongFinder(
            listOf(
                track("local_1", "Same file"),
                track("local_9", "Now Another File"),
                track("local_8", "Track 1", artist = "Unknown Artist")
            )
        )
        val sheet = MonthSongs.sheet(record, RecordPick(day = 0), finder)
        assertEquals(listOf("local_1", "local_9", "ytm_a_b-C1d2E3f", "nd_abc_12", null, null), sheet.tracks.map { it?.id })
        val streamed = sheet.tracks[2]!!
        assertEquals("a_b-C1d2E3f", streamed.ytmVideoId)
        assertEquals("ytm://a_b-C1d2E3f", streamed.mediaUri)
        assertEquals(NavidromeProvider.buildSymbolicStreamUri("abc_12"), sheet.tracks[3]!!.mediaUri)
        assertEquals("nd_abc_12", "nd_" + NavidromeProvider.parseSongIdFromSymbolicUri(sheet.tracks[3]!!.mediaUri))
        assertEquals(4, sheet.songs.size)
    }

    @Test
    fun theNeedleKnowsWhereEachSongIs() {
        val record = month(
            play(at(1, 9), "So What", id = "ytm_ylXk1LBvIqU", source = SourceType.YTM, seconds = 120),
            play(at(2, 9), "So What", id = "ytm_ylXk1LBvIqU", source = SourceType.YTM, seconds = 120),
            play(at(3, 20), "Take One", id = "local_a", seconds = 120),
            play(at(4, 20), "Blue in Green", seconds = 90),
            play(at(5, 20), "Gone", seconds = 60)
        )
        // The file once played as "Take One" has got its right name since, and is the same as the streamed song.
        val library = listOf(track("local_Blue in Green", "Blue in Green"), track("local_a", "So What"))
        val sheet = MonthSongs.sheet(record, month, SongFinder(library))
        assertEquals(listOf("local_a", "local_a", "local_Blue in Green", null), sheet.tracks.map { it?.id })
        assertEquals(listOf("local_a", "local_Blue in Green"), sheet.songs.map { it.id })
        val session = sheet.session
        assertEquals("2026-11", session.yearMonth)
        assertTrue(session.pick.isWholeMonth)
        assertEquals(2, session.places.size)
        // Of several plays alike it is the first.
        assertEquals(place(1, 9, 1f), session.places.getValue("local_a"), 0.0001f)
        assertEquals(place(4, 20, 0.75f), session.places.getValue("local_Blue in Green"), 0.0001f)
    }

    // What is said

    @Test
    fun whatIsPlayingIsToldWithItsDay() {
        val record = month(play(at(6, 19), "So What"))
        fun line(title: String, artist: String, at: Float, room: Int = 62) =
            MonthRecordCopy.playingLine(record, title, artist, at) { it.length <= room }
        assertEquals("So What by Miles Davis, from the evening of Friday 6.", line("So What", "Miles Davis", place(6, 19)))
        assertEquals("So What, from the night of Friday 6.", line("So What", "Unknown Artist", place(6, 23)))
        assertEquals("So What, from the small hours of Saturday 7.", line("So What", "So What", place(7, 1)))
        // Where there is less room the hour goes first, then what the title has in brackets, then the ends of the names.
        assertEquals("So What by Miles Davis, from Friday 6.", line("So What", "Miles Davis", place(6, 19), room = 40))
        assertEquals(
            "Bohemian Rhapsody by Queen and the orchestra, from Friday 6.",
            line("Bohemian Rhapsody", "Queen and the orchestra", place(6, 19))
        )
        assertEquals(
            "Tum Hi Ho by Mithoon & Arijit Singh, from Friday 6.",
            line("Tum Hi Ho (From \"Aashiqui 2\") [Lyrical]", "Mithoon & Arijit Singh", place(6, 19))
        )
        assertEquals(
            "Symphony No. 9 in D minor\u2026 by The Berlin\u2026, from Friday 6.",
            line("Symphony No. 9 in D minor, Op. 125 \"Choral\": Finale", "The Berlin Philharmonic Orchestra and Chorus", place(6, 19))
        )
        // Nothing is left out that says which song it is, even if that does not fit.
        assertEquals("So What by Miles Davis, from Friday 6.", line("So What", "Miles Davis", place(6, 19), room = 10))
    }

    @Test
    fun aShortenedNameIsStillSpelledRight() {
        val record = month(play(at(6, 19), "So What"))
        fun line(title: String, room: Int) = MonthRecordCopy.playingLine(record, title, "", place(6, 19)) { it.length <= room }
        // The vowel sign at the end belongs to the last word that is left.
        assertEquals("যদি তোর ডাক শুনে কেউ না\u2026, from Friday 6.", line("যদি তোর ডাক শুনে কেউ না আসে তবে একলা চলো রে", room = 44))
        // Brackets at the beginning are part of a name, and so are any that are all there is of it.
        assertEquals(
            "(Sittin' On) The Dock of the Bay, from Friday 6.",
            line("(Sittin' On) The Dock of the Bay (Mono Version)", room = 50)
        )
        assertEquals("(You Gotta), from Friday 6.", line("(You Gotta)", room = 30))
    }

    @Test
    fun theTimeOfDayFollowsThePhone() {
        assertEquals("20:14", MonthRecordCopy.clock(place(6, 20, 14f), twentyFourHours = true))
        assertEquals("8:14 pm", MonthRecordCopy.clock(place(6, 20, 14f), twentyFourHours = false))
        assertEquals("00:05", MonthRecordCopy.clock(place(31, 0, 5f), twentyFourHours = true))
        assertEquals("12:05 am", MonthRecordCopy.clock(place(31, 0, 5f), twentyFourHours = false))
        assertEquals("12:00 pm", MonthRecordCopy.clock(place(1, 12), twentyFourHours = false))
        // Every whole minute of the last day comes out as itself.
        for (minute in 0 until 1440) {
            val expected = "%02d:%02d".format(minute / 60, minute % 60)
            assertEquals(expected, MonthRecordCopy.clock(30 + minute / 1440f, twentyFourHours = true))
        }
        assertEquals("1 play", MonthRecordCopy.plays(1))
        assertEquals("12 plays", MonthRecordCopy.plays(12))
    }

    // What counts on which side

    @Test
    fun anAudiobookIsTimeWithABookAndNotMusic() {
        val chapter = play(at(3, 21), "Chapter 1", artist = "A Novelist", seconds = 4800, id = "ab_1_ch_0", source = SourceType.AUDIOBOOK)
        val record = month(play(at(3, 20), "So What", seconds = 600), chapter)
        assertEquals(600_000L, record.listeningMs)
        assertEquals(1, record.summary.listeningSessions)
        assertEquals(1, record.marks.size)
        assertEquals(listOf("Miles Davis"), record.artists.map { it.stat.artist })
        assertEquals("10 minutes of music.", MonthRecordCopy.listeningLine(record))
        assertEquals("Tuesday 3: 10 min, all Miles Davis.", MonthRecordCopy.listeningDay(record, 2))

        assertEquals(4800L, record.readingSeconds)
        assertEquals(1, record.daysWithReading)
        assertEquals("1 h 20 min of audiobooks over 1 day.", MonthRecordCopy.readingLine(record))
        assertEquals("Tuesday 3: 1 h 20 min of audiobooks.", MonthRecordCopy.readingDay(record, 2))

        val both = month(chapter, reading = listOf(DailyReadingStat("2026-11-03", 2400L), DailyReadingStat("2026-11-04", 600L)))
        assertEquals("2 h 10 min of reading and audiobooks over 2 days.", MonthRecordCopy.readingLine(both))
        assertEquals("Tuesday 3: 40 min of reading, 1 h 20 min of audiobooks.", MonthRecordCopy.readingDay(both, 2))
        assertEquals("Wednesday 4: 10 min of reading.", MonthRecordCopy.readingDay(both, 3))
        assertEquals("No music was played in November.", MonthRecordCopy.listeningLine(both))
        // Listening to books is no reading streak.
        val heard = month(*(1..5).map { play(at(it, 21), "Chapter $it", "A Novelist", 900, "ab_1_ch_$it", SourceType.AUDIOBOOK) }.toTypedArray())
        assertTrue(MonthRecordCopy.readingNotes(heard).none { "in a row" in it.text || "streak" in it.text })
    }

    @Test
    fun theRadioIsMusicByNobodyInParticular() {
        val radio = play(at(5, 9), "Paradise", artist = "Eclectic mix", seconds = 3600, id = "radio_1", source = SourceType.RADIO)
        val record = month(radio, play(at(5, 12), "So What", seconds = 1200), play(at(6, 12), "So What", seconds = 1200))
        assertEquals(6_000_000L, record.listeningMs)
        assertEquals(listOf("Miles Davis"), record.artists.map { it.stat.artist })
        assertEquals("Thursday 5: 1 h 20 min, mostly radio.", MonthRecordCopy.listeningDay(record, 4))
        assertEquals("Friday 6: 20 min, all Miles Davis.", MonthRecordCopy.listeningDay(record, 5))
        assertEquals("Thursday 5: 1 h, all radio.", MonthRecordCopy.listeningDay(month(radio), 4))
        assertTrue(month(radio).artists.isEmpty())
        assertTrue(month(radio).songs.isEmpty())
        assertEquals("", record.marks[0].artist)
    }
}
