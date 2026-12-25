package com.shabeki.player

import com.shabeki.player.data.model.BookItem
import com.shabeki.player.data.model.BookMediaType
import com.shabeki.player.data.model.BookProgress
import com.shabeki.player.data.model.DailyReadingStat
import com.shabeki.player.data.model.ListeningLogEntry
import com.shabeki.player.data.model.SourceType
import com.shabeki.player.data.source.DayPart
import com.shabeki.player.data.source.MonthRecord
import com.shabeki.player.data.source.MonthRecordCopy
import com.shabeki.player.data.source.MonthRecordEngine
import com.shabeki.player.data.source.PlayMark
import com.shabeki.player.ui.components.Groove
import com.shabeki.player.ui.components.ListeningTones
import com.shabeki.player.ui.components.MAX_SAMPLES
import com.shabeki.player.ui.components.MAX_SPINES
import com.shabeki.player.ui.components.RECORD_FRONT_HOUR
import com.shabeki.player.ui.components.RecordLook
import com.shabeki.player.ui.components.RecordMesh
import com.shabeki.player.ui.components.RecordView
import com.shabeki.player.ui.components.armAngle
import com.shabeki.player.ui.components.cutGroove
import com.shabeki.player.ui.components.fillShelves
import com.shabeki.player.ui.components.grooveRadius
import com.shabeki.player.ui.components.hourUnder
import com.shabeki.player.ui.components.settleAfter
import com.shabeki.player.ui.components.turnUnder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

class MonthRecordTest {

    private val utc = ZoneOffset.UTC

    private fun at(month: Int, day: Int, hour: Int, minute: Int = 0, year: Int = 2026, zone: ZoneId = utc): Long =
        LocalDateTime.of(year, month, day, hour, minute).atZone(zone).toInstant().toEpochMilli()

    private fun play(
        whenMs: Long,
        minutes: Int,
        artist: String = "Miles Davis",
        track: String = "t-$artist",
        album: String = "Kind of Blue"
    ) = ListeningLogEntry(0L, track, "Title", artist, album, "", SourceType.LOCAL, "FLAC", whenMs, minutes * 60_000L)

    private fun month(
        logs: List<ListeningLogEntry>,
        yearMonth: String = "2026-11",
        before: Long = 0L,
        books: List<BookItem> = emptyList(),
        progress: Map<String, BookProgress> = emptyMap(),
        reading: List<DailyReadingStat> = emptyList(),
        now: Long = at(12, 24, 12),
        zone: ZoneId = utc
    ): MonthRecord = MonthRecordEngine.build(yearMonth, logs, before, books, progress, reading, now, zone)

    // The month itself

    @Test
    fun everyPlayLandsOnItsDayAndHour() {
        val record = month(
            listOf(
                play(at(11, 1, 0), 30),
                play(at(11, 13, 12), 60),
                play(at(11, 30, 23, 30), 90),
                play(at(10, 31, 23, 59), 45),
                play(at(12, 1, 0), 45)
            )
        )
        assertEquals(30, record.days.size)
        assertEquals(3, record.marks.size)
        assertEquals(0f, record.marks[0].start, 0.0001f)
        assertEquals(12.5f, record.marks[1].start, 0.0001f)
        assertEquals(1f / 24f, record.marks[1].length, 0.0001f)
        // Begun on the last evening, so it is the 30th's even though it ran on past midnight.
        assertEquals(90 * 60_000L, record.days[29].listeningMs)
        assertEquals("Friday", record.days[12].weekday)
        assertEquals(3, record.daysWithMusic)
        assertEquals(180 * 60_000L, record.listeningMs)
        assertEquals("October", record.previousMonthName)
        assertFalse(record.isCurrentMonth)
        assertEquals(30, record.daysBegun)
    }

    @Test
    fun theListenersOwnClockDecidesTheDay() {
        val kolkata = ZoneId.of("Asia/Kolkata")
        // Half past eight in the evening of the 30th in London is two in the morning of the 1st in Kolkata.
        val late = at(11, 30, 20, 30)
        assertEquals(0, month(listOf(play(late, 10)), zone = kolkata).marks.size)
        assertEquals(1, month(listOf(play(late, 10)), yearMonth = "2026-12", zone = kolkata).days[0].plays)
        val (from, to) = MonthRecordEngine.monthBounds("2026-12", kolkata)!!
        assertTrue(late in from until to)
        assertNull(MonthRecordEngine.monthBounds("not a month"))
    }

    @Test
    fun thePartOfTheDayFollowsTheMusicPastTheHour() {
        // Two hours from half past eight: half an hour of evening, an hour and a half after nine.
        val late = month(listOf(play(at(11, 3, 20, 30), 120)))
        assertEquals(DayPart.LATE, late.peak)
        assertEquals(0.75f, late.peakShare, 0.001f)
        assertEquals(DayPart.SMALL_HOURS, month(listOf(play(at(11, 3, 1), 60))).peak)
        assertEquals(DayPart.EARLY, month(listOf(play(at(11, 3, 6), 60))).peak)
        assertNull(month(emptyList()).peak)
    }

    @Test
    fun anArtistIsShownByTheSongHeardLongest() {
        val record = month(
            listOf(
                play(at(11, 2, 21), 5, track = "short"),
                play(at(11, 2, 22), 5, track = "short"),
                play(at(11, 3, 21), 30, track = "long"),
                play(at(11, 3, 9), 12, artist = "Nujabes")
            )
        )
        assertEquals(listOf("Miles Davis", "Nujabes"), record.artists.map { it.stat.artist })
        assertEquals("long", record.artists[0].cover.trackId)
        assertEquals(2, record.artists[0].days)
        assertEquals("Miles Davis", record.days[2].topArtist)
        assertEquals(30f / 42f, record.days[2].topArtistShare, 0.001f)
    }

    @Test
    fun finishedBooksAndReadingFindTheirDays() {
        val book = BookItem(id = "b1", title = "Pather Panchali", author = "Bibhutibhushan", mediaType = BookMediaType.EBOOK)
        val record = month(
            emptyList(),
            books = listOf(book),
            progress = mapOf(
                "b1" to BookProgress("b1", isFinished = true, updatedAtMs = at(11, 12, 22)),
                "gone" to BookProgress("gone", isFinished = true, updatedAtMs = at(11, 4, 8)),
                "open" to BookProgress("open", isFinished = false, updatedAtMs = at(11, 5, 8)),
                "older" to BookProgress("older", isFinished = true, updatedAtMs = at(10, 5, 8))
            ),
            reading = listOf(
                DailyReadingStat("2026-11-12", 4_920L),
                DailyReadingStat("2026-11-20", 600L),
                DailyReadingStat("2026-10-20", 900L),
                DailyReadingStat("garbled", 900L)
            )
        )
        assertEquals(listOf("gone", "Pather Panchali"), record.finishedBooks.map { it.title })
        assertEquals(12, record.finishedBooks[1].dayOfMonth)
        assertEquals(5_520L, record.readingSeconds)
        assertEquals(2, record.daysWithReading)
        assertTrue(record.hasReading)
        assertFalse(record.hasListening)
    }

    // What it says

    @Test
    fun theMonthIsSummedUpInOneSentence() {
        val evenings = (1..20).map { play(at(11, it, 21, 30), 120) }
        assertEquals(
            "40 hours of music, most of it after nine at night.",
            MonthRecordCopy.listeningLine(month(evenings))
        )
        assertEquals(
            "40 hours of music so far, most of it after nine at night.",
            MonthRecordCopy.listeningLine(month(evenings, now = at(11, 24, 12)))
        )
        // A handful of minutes says nothing about habits.
        assertEquals("12 minutes of music.", MonthRecordCopy.listeningLine(month(listOf(play(at(11, 1, 9), 12)))))
        assertEquals("No music was played in November.", MonthRecordCopy.listeningLine(month(emptyList())))
        assertEquals(
            "No music yet in November. Play a song to start the record.",
            MonthRecordCopy.listeningLine(month(emptyList(), now = at(11, 2, 9)))
        )
    }

    @Test
    fun aPlayWithNobodyToNameCountsButNamesNobody() {
        val untagged = listOf("Unknown Artist", "unknown artist", "Archive Artist").mapIndexed { i, name ->
            play(at(11, 1, 10 + i), 20, artist = name, track = "u$i", album = "Device Folder")
        }
        val record = month(untagged + play(at(11, 1, 15), 30) + play(at(11, 2, 15), 30))
        assertEquals(120L * 60_000L, record.listeningMs)
        assertEquals(5, record.marks.size)
        assertEquals(listOf("Miles Davis"), record.artists.map { it.stat.artist })
        // An hour of songs without a name outweighs half an hour of his.
        assertEquals("Sunday 1: 1 h 30 min, 4 plays.", MonthRecordCopy.listeningDay(record, 0))
        assertEquals("Monday 2: 30 min, all Miles Davis.", MonthRecordCopy.listeningDay(record, 1))
        assertTrue(month(untagged).artists.isEmpty())
    }

    @Test
    fun onlyARealAlbumIsNamedAsTheOnePlayedLongest() {
        fun longest(vararg albums: Pair<String, Int>) = month(
            albums.mapIndexed { i, (album, minutes) -> play(at(11, 1 + i, 9), minutes, "Netsky", "t$i", album) }
        ).summary.topAlbum
        for (standIn in listOf("Netsky", "2024", "YTM", "Device Folder", "Spotify", "US Top Chart", "")) {
            assertEquals("Second Nature", longest(standIn to 90, "Second Nature" to 10))
            assertEquals("\u2014", longest(standIn to 90))
        }
    }

    @Test
    fun aDayIsToldInPlainWords() {
        val record = month(
            listOf(
                play(at(11, 13, 20), 100),
                play(at(11, 13, 22), 42, artist = "Nujabes"),
                play(at(11, 14, 10), 30),
                play(at(11, 15, 10), 20), play(at(11, 15, 11), 20, artist = "A"), play(at(11, 15, 12), 21, artist = "B")
            ),
            now = at(11, 20, 12)
        )
        assertEquals("Friday 13: 2 h 22 min, mostly Miles Davis.", MonthRecordCopy.listeningDay(record, 12))
        assertEquals("Saturday 14: 30 min, all Miles Davis.", MonthRecordCopy.listeningDay(record, 13))
        assertEquals("Sunday 15: 1 h 1 min, 3 plays, B most of all.", MonthRecordCopy.listeningDay(record, 14))
        assertEquals("Monday 16: no music.", MonthRecordCopy.listeningDay(record, 15))
        assertEquals("Friday 27 is still to come.", MonthRecordCopy.listeningDay(record, 26))
        assertEquals("", MonthRecordCopy.listeningDay(record, 99))
        assertEquals(
            "Miles Davis: 2 h 30 min over 3 plays, on 3 days.",
            MonthRecordCopy.artistLine(record.artists.first())
        )
    }

    @Test
    fun readingIsToldTheSameWay() {
        val record = month(
            emptyList(),
            progress = mapOf(
                "Pather Panchali" to BookProgress("Pather Panchali", isFinished = true, updatedAtMs = at(11, 12, 22)),
                "The Hungry Tide" to BookProgress("The Hungry Tide", isFinished = true, updatedAtMs = at(11, 25, 22))
            ),
            reading = listOf(DailyReadingStat("2026-11-12", 4_920L), DailyReadingStat("2026-11-20", 1_200L))
        )
        assertEquals("1 h 42 min of reading over 2 days, and two books finished.", MonthRecordCopy.readingLine(record))
        assertEquals("Thursday 12: 1 h 22 min of reading. You finished Pather Panchali.", MonthRecordCopy.readingDay(record, 11))
        assertEquals("Wednesday 25. You finished The Hungry Tide.", MonthRecordCopy.readingDay(record, 24))
        assertEquals("Friday 13: no reading.", MonthRecordCopy.readingDay(record, 12))
        assertEquals("Nothing was read in November.", MonthRecordCopy.readingLine(month(emptyList())))
        assertEquals(
            "No reading yet in November. Open a book to fill this side.",
            MonthRecordCopy.readingLine(month(emptyList(), now = at(11, 2, 9)))
        )
    }

    @Test
    fun aStreakBelongsToTheMonthItIsShownIn() {
        val reading = (4..9).map { DailyReadingStat("2026-11-%02d".format(it), 1_200L) } +
            listOf(DailyReadingStat("2026-11-20", 600L), DailyReadingStat("2026-12-24", 900L))
        fun notes(yearMonth: String) =
            MonthRecordCopy.readingNotes(month(emptyList(), yearMonth = yearMonth, reading = reading)).joinToString("") { it.text }
        assertTrue(notes("2026-11"), notes("2026-11").endsWith("At best you read 6 days in a row."))
        assertEquals("Your reading streak stands at 1 day; your longest is 6 days.", notes("2026-12"))
        assertEquals("", notes("2026-10"))
    }

    @Test
    fun aNumberStaysWithWhatItCounts() {
        val nb = '\u00A0'
        assertEquals("Sunday${nb}1: 1${nb}h${nb}48${nb}min of reading.", MonthRecordCopy.unbroken("Sunday 1: 1 h 48 min of reading."))
        assertEquals("13${nb}hours of reading over 17${nb}days", MonthRecordCopy.unbroken("13 hours of reading over 17 days"))
        assertEquals("Take 5 hours-long", MonthRecordCopy.unbroken("Take 5 hours-long").replace(nb, ' '))
    }

    @Test
    fun lengthsOfTimeReadWell() {
        fun minutes(n: Int) = n * 60_000L
        assertEquals("under a minute", MonthRecordCopy.span(20_000L))
        assertEquals("38 min", MonthRecordCopy.span(minutes(38)))
        assertEquals("2 h", MonthRecordCopy.span(minutes(120)))
        assertEquals("1 h 1 min", MonthRecordCopy.span(minutes(61)))
        assertEquals("1 minute", MonthRecordCopy.total(minutes(1)))
        assertEquals("1 hour", MonthRecordCopy.total(minutes(60)))
        assertEquals("6 h 40 min", MonthRecordCopy.total(minutes(400)))
        assertEquals("41 hours", MonthRecordCopy.total(minutes(41 * 60 + 12)))
        assertEquals(
            listOf("1st", "2nd", "3rd", "4th", "11th", "12th", "13th", "21st", "22nd", "23rd", "30th", "31st"),
            listOf(1, 2, 3, 4, 11, 12, 13, 21, 22, 23, 30, 31).map(MonthRecordCopy::ordinal)
        )
    }

    @Test
    fun theNotesCompareWithTheMonthBefore() {
        val evenings = (1..20).map { play(at(11, it, 21, 30), 120) }
        fun notes(before: Long, now: Long = at(12, 24, 12)) =
            MonthRecordCopy.listeningNotes(month(evenings, before = before, now = now)).joinToString("") { it.text }

        val more = notes(34 * 3_600_000L)
        assertTrue(more, more.startsWith("You pressed play 20 times on 20 days."))
        assertTrue(more, more.contains("The album played longest was Kind of Blue."))
        assertTrue(more, more.endsWith("Altogether you listened 6 hours more than in October."))
        assertTrue(notes(60 * 3_600_000L).endsWith("Altogether you listened 20 hours less than in October."))
        assertTrue(notes(40 * 3_600_000L).endsWith("Altogether you listened about as much as in October."))
        // Half a month is not measured against a whole one.
        assertTrue(notes(34 * 3_600_000L, now = at(11, 24, 12)).endsWith("October came to 34 hours."))
        // Nothing to compare with.
        assertTrue(notes(0L).endsWith("Kind of Blue."))
        assertTrue(MonthRecordCopy.listeningNotes(month(emptyList())).isEmpty())
    }

    // Its shape

    private fun busyMonth(days: Int, hoursADay: Int): List<PlayMark> = buildList {
        for (d in 0 until days) {
            for (n in 0 until hoursADay * 15) {
                add(PlayMark(start = d + n * 4f / 1440f, length = 3.6f / 1440f, seed = n * 31 + d, artist = "A${n % 4}"))
            }
        }
    }

    @Test
    fun theGrooveRisesOnlyWhereMusicWasPlaying() {
        val groove = cutGroove(30, listOf(PlayMark(start = 12.5f, length = 1f / 24f, seed = 7, artist = "A")))
        val loud = (0 until groove.size).filter { groove.peak[it] > 0.3f }.map { groove.day[it] }
        assertTrue(loud.isNotEmpty())
        assertTrue(loud.first() > 12.48f && loud.last() < 12.56f)
        assertEquals(0f, groove.peak[0], 0f)
        assertEquals(30f, groove.day[groove.size - 1], 0.0001f)
        // Silence is sampled every twelve minutes, so a quiet month stays light.
        assertTrue("${groove.size}", groove.size in 30 * 120..30 * 120 + 200)
        assertTrue((1 until groove.size).all { groove.radius[it] < groove.radius[it - 1] })
    }

    @Test
    fun evenAMonthOfUnbrokenMusicFits() {
        val groove = cutGroove(31, busyMonth(31, 24))
        assertTrue("${groove.size}", groove.size <= MAX_SAMPLES)
        assertTrue(groove.peak.all { it in 0f..1.1f })
        checkMesh(groove, RecordView().apply { radius = 600f; centerX = 540f; centerY = 700f })
        // Low over the record, and tipped on its way to the other side.
        checkMesh(groove, RecordView().apply { radius = 900f; elevation = 0.24f; distance = 2.1f; turn = 1.3f })
        checkMesh(groove, RecordView().apply { radius = 600f; roll = -1.9f; raise = 0.5f; shiftX = 1.4f })
    }

    private fun checkMesh(groove: Groove, view: RecordView) {
        val mesh = RecordMesh()
        val look = RecordLook().apply { density = 3f; pick = 12f; pickAmount = 1f; shareAmount = 1f }
        mesh.listening(groove, view, look, groove.shareOf(busyMonth(31, 24), "A1"))
        check(mesh)
        assertTrue(mesh.indexCount > groove.size * 18)

        val shelves = fillShelves(IntArray(31) { 40 + it * 6 }, IntArray(31) { if (it % 9 == 0) 1 else 0 })
        mesh.reading(cutGroove(31, emptyList()), shelves, view, look.apply { tones = ListeningTones })
        check(mesh)
        assertTrue(mesh.indexCount > shelves.size * 30)
        mesh.sheen(view, look, 0.1f)
        check(mesh)
    }

    private fun check(mesh: RecordMesh) {
        assertTrue("${mesh.vertexCount}", mesh.vertexCount in 1..65_535)
        assertEquals(0, mesh.indexCount % 3)
        for (i in 0 until mesh.indexCount) {
            assertTrue((mesh.index[i].toInt() and 0xFFFF) < mesh.vertexCount)
        }
        for (i in 0 until mesh.vertexCount * 2) assertTrue(mesh.xy[i].isFinite())
    }

    @Test
    fun aTouchFindsTheDayAndHourUnderIt() {
        val view = RecordView().apply { centerX = 540f; centerY = 740f; radius = 600f; turn = 0.8f }
        for (day in intArrayOf(0, 7, 15, 29)) {
            for (hour in intArrayOf(3, 9, 15, 21)) {
                val along = day + hour / 24f
                val angle = (hour - RECORD_FRONT_HOUR) / 24f * 2f * PI.toFloat() + view.turn
                val r = grooveRadius(along, 30)
                view.project(-sin(angle) * r, -cos(angle) * r, 0f)
                val touched = view.touch(view.x, view.y)
                assertNotNull(touched)
                assertEquals(r, touched!!.radius, 0.002f)
                assertTrue(abs(touched.dayFraction - hour / 24f) < 0.002f)
                assertEquals(day, touched.dayOf(30))
            }
        }
        view.project(0f, 0f, 0f)
        assertNull(view.touch(view.x, view.y)!!.dayOf(30))
    }

    @Test
    fun aTouchOnARidgeFindsItsDay() {
        val groove = cutGroove(30, listOf(PlayMark(start = 9.85f, length = 0.06f, seed = 7, artist = "A")))
        val view = RecordView().apply { centerX = 540f; centerY = 740f; radius = 600f }
        val mesh = RecordMesh()
        mesh.listening(groove, view, RecordLook().apply { density = 3f })
        // Half-way up the ridge on the 10th, which covers the lines of the days behind it.
        val angle = (0.88f * 24f - RECORD_FRONT_HOUR) / 24f * 2f * PI.toFloat()
        val r = grooveRadius(9.88f, 30)
        view.project(-sin(angle) * r, -cos(angle) * r, 0.1f)
        assertEquals(9, mesh.grooveAt(groove, view.x, view.y, 36f))
    }

    @Test
    fun theNeedleComesDownWhereASongWasPlayed() {
        for (turns in listOf(28, 31)) {
            for (day in listOf(0.02f, 3.4f, 12.875f, 20.5f, turns - 0.03f)) {
                val turn = turnUnder(day, turns)
                val r = grooveRadius(day, turns)
                val hour = day - day.toInt()
                // Where the turned record has that point of its groove, and where the arm has its needle.
                val angle = (hour * 24f - RECORD_FRONT_HOUR) / 24f * 2f * PI.toFloat() + turn
                assertEquals(-sin(angle) * r, cos(armAngle(r)) * r, 0.001f)
                assertEquals(-cos(angle) * r, sin(armAngle(r)) * r, 0.001f)
                assertEquals(hour, hourUnder(day, turns, turn), 0.001f)
                // Turned on by a quarter, what lies there was played six hours earlier.
                val earlier = hourUnder(day, turns, turn + PI.toFloat() / 2f)
                assertEquals((hour + 0.75f) % 1f, earlier, 0.001f)
            }
        }
    }

    @Test
    fun theNeedleRidesOnTheRidges() {
        val groove = cutGroove(30, listOf(PlayMark(12.5f, 2f / 24f, 0, "Miles Davis")))
        for (i in 0 until groove.size) assertEquals(groove.peak[i], groove.peakAt(groove.day[i]), 0.0001f)
        assertEquals(0f, groove.peakAt(4.2f), 0f)
        assertTrue(groove.peakAt(12.54f) > 0.2f)
        for (i in 1 until groove.size) {
            val between = groove.peakAt((groove.day[i - 1] + groove.day[i]) / 2f)
            assertEquals((groove.peak[i - 1] + groove.peak[i]) / 2f, between, 0.01f)
        }
        assertEquals(0f, groove.peakAt(-1f), 0f)
        assertEquals(0f, groove.peakAt(31f), 0f)
    }

    @Test
    fun oneArtistsPartOfTheGroove() {
        val marks = listOf(
            PlayMark(start = 2.5f, length = 0.05f, seed = 1, artist = "A"),
            PlayMark(start = 8.5f, length = 0.05f, seed = 2, artist = "B")
        )
        val groove = cutGroove(30, marks)
        val share = groove.shareOf(marks, "A")
        for (i in 0 until groove.size) {
            if (groove.peak[i] > 0.2f) assertEquals(if (groove.day[i] < 5f) 1f else 0f, share[i], 0.01f)
        }
    }

    @Test
    fun aMinuteIsASpineUntilTheShelvesAreFull() {
        val light = fillShelves(intArrayOf(0, 30, 90) + IntArray(27), IntArray(30).also { it[1] = 1 })
        assertEquals(1, light.minutesPerSpine)
        assertEquals(121, light.size)
        assertEquals(31, light.firstOfDay[2] - light.firstOfDay[1])
        val heavy = fillShelves(IntArray(31) { 180 }, IntArray(31))
        assertTrue("${heavy.size}", heavy.size <= MAX_SPINES)
        assertTrue(heavy.minutesPerSpine > 1)
        // One very long day stays on its own turn.
        val marathon = fillShelves(IntArray(30).also { it[4] = 700 }, IntArray(30))
        assertEquals(700, marathon.size)
        assertEquals(0, fillShelves(IntArray(30), IntArray(30)).size)
    }

    @Test
    fun whatTheNeedlePassesSpringsUpAndSettles() {
        assertEquals(0f, settleAfter(0f), 0f)
        assertEquals(0f, settleAfter(-2f), 0f)
        assertEquals(1f, settleAfter(3f), 0f)
        val highest = (0..300).maxOf { settleAfter(it / 100f) }
        assertTrue("$highest", highest in 1.02f..1.25f)
    }
}
