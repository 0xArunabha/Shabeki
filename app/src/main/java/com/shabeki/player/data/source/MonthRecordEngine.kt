package com.shabeki.player.data.source

import androidx.compose.runtime.Immutable
import com.shabeki.player.data.model.BookItem
import com.shabeki.player.data.model.BookProgress
import com.shabeki.player.data.model.DailyReadingStat
import com.shabeki.player.data.model.ListeningLogEntry
import com.shabeki.player.data.model.MonthlyArtistStat
import com.shabeki.player.data.model.MonthlyLedgerSummary
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.TextStyle
import java.util.Locale

/** The plays of one month, straight from the listening log. [yearMonth] says which month they belong to. */
@Immutable
data class LedgerMonthLogs(
    val yearMonth: String,
    val logs: List<ListeningLogEntry>,
    /** Everything listened to in the month before, to compare with. */
    val previousListeningMs: Long
)

/** One calendar day of a [MonthRecord]. */
@Immutable
data class MonthDay(
    val dayOfMonth: Int,
    val weekday: String,
    val listeningMs: Long,
    val plays: Int,
    /** Who was played longest that day, and how much of the day's listening that was (0..1). */
    val topArtist: String?,
    val topArtistShare: Float,
    val readingSeconds: Long,
    val finishedTitles: List<String>
)

/** One play's place in the month, in days since it began: 12.5 is noon on the 13th. */
@Immutable
data class PlayMark(
    val start: Float,
    val length: Float,
    /** Stays the same for a song, so a song always leaves the same shape. */
    val seed: Int,
    val artist: String
)

@Immutable
data class MonthArtist(
    val stat: MonthlyArtistStat,
    val days: Int,
    /** The play that stands for the artist: the song of theirs heard longest. Its cover is shown. */
    val cover: ListeningLogEntry
)

@Immutable
data class FinishedBook(
    val bookId: String,
    val title: String,
    val author: String,
    val book: BookItem?,
    val dayOfMonth: Int
)

/** A part of the day, worded to follow "most of it". */
enum class DayPart(val fromHour: Int, val hours: Int, val phrase: String) {
    SMALL_HOURS(0, 5, "in the small hours"),
    LATE(21, 6, "after nine at night"),
    EVENING(17, 4, "in the evening"),
    AFTERNOON(12, 5, "in the afternoon"),
    MORNING(9, 3, "in the morning"),
    EARLY(5, 4, "early in the morning");

    fun covers(hour: Int): Boolean = Math.floorMod(hour - fromHour, 24) < hours
}

/** Everything the monthly summary shows: its totals, each of its days, and every play's place in it. */
@Immutable
data class MonthRecord(
    val summary: MonthlyLedgerSummary,
    val monthName: String,
    val yearLabel: String,
    val previousMonthName: String,
    val listeningMs: Long,
    val previousListeningMs: Long,
    val days: List<MonthDay>,
    val marks: List<PlayMark>,
    val artists: List<MonthArtist>,
    /** When in the day most of the listening happened, and how much of it that was (0..1). */
    val peak: DayPart?,
    val peakShare: Float,
    val readingSeconds: Long,
    val finishedBooks: List<FinishedBook>,
    /** How many days have begun: all of a past month's, up to today for this month, none of a later one's. */
    val daysBegun: Int,
    val isCurrentMonth: Boolean
) {
    val yearMonth: String get() = summary.yearMonth
    val hasListening: Boolean get() = listeningMs > 0L || summary.listeningSessions > 0
    val hasReading: Boolean get() = readingSeconds > 0L || finishedBooks.isNotEmpty()
    val daysWithMusic: Int get() = days.count { it.plays > 0 }
    val daysWithReading: Int get() = days.count { it.readingSeconds > 0L }
}

/** Turns a month of listening and reading into a [MonthRecord]. */
object MonthRecordEngine {

    fun build(
        yearMonth: String,
        logs: List<ListeningLogEntry>,
        previousListeningMs: Long,
        savedBooks: List<BookItem>,
        bookProgressMap: Map<String, BookProgress>,
        dailyReadingStats: List<DailyReadingStat>,
        nowMs: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault()
    ): MonthRecord {
        val today = Instant.ofEpochMilli(nowMs).atZone(zoneId).toLocalDate()
        val month = runCatching { YearMonth.parse(yearMonth) }.getOrElse { YearMonth.from(today) }
        val summary = MonthlyLedgerEngine.computeMonthlyLedger(
            yearMonth = month.toString(),
            logs = logs,
            savedBooks = savedBooks,
            bookProgressMap = bookProgressMap,
            dailyReadingStats = dailyReadingStats,
            nowMs = nowMs,
            zoneId = zoneId
        )

        val plays = logs
            .map { it to Instant.ofEpochMilli(it.playedAtMs).atZone(zoneId) }
            .filter { (_, at) -> YearMonth.from(at) == month }
            .sortedBy { (entry, _) -> entry.playedAtMs }

        val dayCount = month.lengthOfMonth()
        val dayMs = LongArray(dayCount)
        val dayPlays = IntArray(dayCount)
        val dayArtists = Array(dayCount) { HashMap<String, Long>() }
        val hourMs = LongArray(24)
        val marks = ArrayList<PlayMark>(plays.size)
        for ((entry, at) in plays) {
            val index = at.dayOfMonth - 1
            val ms = entry.durationPlayedMs.coerceAtLeast(0L)
            val artist = MonthlyLedgerEngine.creditedArtist(entry).orEmpty()
            dayMs[index] += ms
            dayPlays[index]++
            // Plays with nobody to name go together under "", so that nobody is said to lead a day they did not.
            dayArtists[index].merge(artist, ms, Long::plus)
            spreadOverHours(at, ms, hourMs)
            if (ms > 0L) {
                marks += PlayMark(
                    start = index + at.toLocalTime().toSecondOfDay() / SECONDS_PER_DAY,
                    length = (ms / 1000f) / SECONDS_PER_DAY,
                    seed = entry.trackId.hashCode(),
                    artist = artist
                )
            }
        }

        val readingByDay = LongArray(dayCount)
        for (stat in dailyReadingStats) {
            val date = runCatching { LocalDate.parse(stat.dateIso) }.getOrNull() ?: continue
            if (YearMonth.from(date) == month) {
                readingByDay[date.dayOfMonth - 1] += stat.readingSeconds.coerceAtLeast(0L)
            }
        }

        val booksById = savedBooks.associateBy { it.id }
        val finished = bookProgressMap.values
            .filter { it.isFinished && it.updatedAtMs > 0L }
            .map { it to Instant.ofEpochMilli(it.updatedAtMs).atZone(zoneId) }
            .filter { (_, at) -> YearMonth.from(at) == month }
            .sortedBy { (progress, _) -> progress.updatedAtMs }
            .map { (progress, at) ->
                val book = booksById[progress.bookId]
                FinishedBook(
                    bookId = progress.bookId,
                    title = book?.title ?: progress.bookId,
                    author = book?.author.orEmpty(),
                    book = book,
                    dayOfMonth = at.dayOfMonth
                )
            }

        val days = List(dayCount) { index ->
            val top = dayArtists[index].entries
                .sortedWith(compareByDescending<Map.Entry<String, Long>> { it.value }.thenBy { it.key })
                .firstOrNull()
                ?.takeIf { it.key.isNotEmpty() }
            MonthDay(
                dayOfMonth = index + 1,
                weekday = month.atDay(index + 1).dayOfWeek.getDisplayName(TextStyle.FULL, Locale.US),
                listeningMs = dayMs[index],
                plays = dayPlays[index],
                topArtist = top?.key,
                topArtistShare = if (top == null || dayMs[index] <= 0L) 0f else top.value.toFloat() / dayMs[index],
                readingSeconds = readingByDay[index],
                finishedTitles = finished.filter { it.dayOfMonth == index + 1 }.map { it.title }
            )
        }

        val totalMs = dayMs.sum()
        // The first of two equal parts wins, so listening only between midnight and three is
        // "in the small hours" rather than "after nine at night".
        var peak: DayPart? = null
        var peakMs = 0L
        for (part in DayPart.entries) {
            val ms = hourMs.indices.sumOf { hour -> if (part.covers(hour)) hourMs[hour] else 0L }
            if (ms > peakMs) {
                peak = part
                peakMs = ms
            }
        }

        val byArtist = plays.map { it.first }.groupBy { it.artist.trim() }
        val artists = summary.topArtists.mapNotNull { stat ->
            val theirs = byArtist[stat.artist].orEmpty()
            val cover = theirs.groupBy { it.trackId }.values
                .maxWithOrNull(compareBy({ song -> song.sumOf { it.durationPlayedMs } }, { song -> song.size }))
                ?.last()
                ?: return@mapNotNull null
            MonthArtist(
                stat = stat,
                days = theirs.distinctBy { Instant.ofEpochMilli(it.playedAtMs).atZone(zoneId).dayOfMonth }.size,
                cover = cover
            )
        }

        val thisMonth = YearMonth.from(today)
        return MonthRecord(
            summary = summary,
            monthName = month.month.getDisplayName(TextStyle.FULL, Locale.US),
            yearLabel = month.year.toString(),
            previousMonthName = month.minusMonths(1).month.getDisplayName(TextStyle.FULL, Locale.US),
            listeningMs = totalMs,
            previousListeningMs = previousListeningMs.coerceAtLeast(0L),
            days = days,
            marks = marks,
            artists = artists,
            peak = peak,
            peakShare = if (totalMs > 0L) (peakMs.toDouble() / totalMs).toFloat().coerceIn(0f, 1f) else 0f,
            readingSeconds = readingByDay.sum(),
            finishedBooks = finished,
            daysBegun = when {
                month < thisMonth -> dayCount
                month == thisMonth -> today.dayOfMonth
                else -> 0
            },
            isCurrentMonth = month == thisMonth
        )
    }

    /** The first moment of [yearMonth] and of the month after it, in epoch milliseconds. */
    fun monthBounds(yearMonth: String, zoneId: ZoneId = ZoneId.systemDefault()): Pair<Long, Long>? {
        val month = runCatching { YearMonth.parse(yearMonth) }.getOrNull() ?: return null
        return month.atDay(1).atStartOfDay(zoneId).toInstant().toEpochMilli() to
            month.plusMonths(1).atDay(1).atStartOfDay(zoneId).toInstant().toEpochMilli()
    }

    private fun spreadOverHours(at: ZonedDateTime, ms: Long, into: LongArray) {
        var hour = at.hour
        var left = ms
        var room = 3_600_000L - (at.minute * 60_000L + at.second * 1000L)
        while (left > 0L) {
            val here = minOf(left, room)
            into[hour] += here
            left -= here
            hour = (hour + 1) % 24
            room = 3_600_000L
        }
    }

    private const val SECONDS_PER_DAY = 86_400f
}

/** A run of words in the notes under the record; [strong] marks the facts among them. */
@Immutable
data class NotePart(val text: String, val strong: Boolean = false)

/** The sentences the monthly summary speaks in. */
object MonthRecordCopy {

    fun listeningLine(record: MonthRecord): String {
        if (!record.hasListening) {
            return if (record.isCurrentMonth) {
                "Nothing played yet in ${record.monthName}. Play a song to start the record."
            } else {
                "Nothing was played in ${record.monthName}."
            }
        }
        val soFar = if (record.isCurrentMonth) " so far" else ""
        val total = "${total(record.listeningMs)} of music$soFar"
        val when_ = record.peak
            ?.takeIf { record.listeningMs >= 30 * MINUTE_MS && record.summary.listeningSessions >= 5 }
            ?.let { part ->
                when {
                    record.peakShare >= 0.5f -> ", most of it ${part.phrase}"
                    record.peakShare >= 0.34f -> ", much of it ${part.phrase}"
                    else -> ", at all hours of the day"
                }
            }
            .orEmpty()
        return "$total$when_."
    }

    fun readingLine(record: MonthRecord): String {
        if (!record.hasReading) {
            return if (record.isCurrentMonth) {
                "No reading yet in ${record.monthName}. Open a book to fill this side."
            } else {
                "Nothing was read in ${record.monthName}."
            }
        }
        val books = record.finishedBooks.size
        val finished = when (books) {
            0 -> null
            1 -> "one book finished"
            else -> "${count(books)} books finished"
        }
        if (record.readingSeconds < 60L) return (finished ?: "Under a minute of reading").sentence()
        val soFar = if (record.isCurrentMonth) " so far" else ""
        val over = "${total(record.readingSeconds * 1000L)} of reading over ${days(record.daysWithReading)}$soFar"
        return if (finished == null) "$over." else "$over, and $finished."
    }

    fun listeningDay(record: MonthRecord, index: Int): String {
        val day = record.days.getOrNull(index) ?: return ""
        val name = "${day.weekday} ${day.dayOfMonth}"
        if (index >= record.daysBegun) return "$name is still to come."
        if (day.plays == 0) return "$name: no music."
        val plays = if (day.plays == 1) "one play" else "${day.plays} plays"
        val artist = day.topArtist
        return when {
            artist == null || day.listeningMs <= 0L -> "$name: ${span(day.listeningMs)}, $plays."
            day.topArtistShare >= 0.995f -> "$name: ${span(day.listeningMs)}, all $artist."
            day.topArtistShare >= 0.5f -> "$name: ${span(day.listeningMs)}, mostly $artist."
            else -> "$name: ${span(day.listeningMs)}, $plays, $artist most of all."
        }
    }

    fun readingDay(record: MonthRecord, index: Int): String {
        val day = record.days.getOrNull(index) ?: return ""
        val name = "${day.weekday} ${day.dayOfMonth}"
        if (index >= record.daysBegun) return "$name is still to come."
        val finished = when (day.finishedTitles.size) {
            0 -> ""
            1 -> " You finished ${day.finishedTitles.first()}."
            else -> " You finished ${day.finishedTitles.size} books."
        }
        if (day.readingSeconds <= 0L) return if (finished.isEmpty()) "$name: no reading." else "$name.$finished"
        return "$name: ${span(day.readingSeconds * 1000L)} of reading.$finished"
    }

    fun artistLine(artist: MonthArtist): String {
        val plays = if (artist.stat.sessionCount == 1) "one play" else "${artist.stat.sessionCount} plays"
        return "${artist.stat.artist}: ${span(artist.stat.totalMs)} over $plays, on ${days(artist.days)}."
    }

    /** What the listening side leaves to say once the record and the sleeves have had their turn. */
    fun listeningNotes(record: MonthRecord): List<NotePart> = buildNotes {
        if (!record.hasListening) return@buildNotes
        val plays = record.summary.listeningSessions
        say("You pressed play ")
        fact(if (plays == 1) "once" else "$plays times")
        if (record.daysWithMusic > 1) {
            say(" on ")
            fact(days(record.daysWithMusic))
        }
        say(".")
        val busiest = record.days.maxByOrNull { it.listeningMs }
        if (busiest != null && busiest.listeningMs > 0L && record.daysWithMusic > 1) {
            say(" The busiest was ")
            fact("${busiest.weekday} ${busiest.dayOfMonth}")
            say(", with ")
            fact(span(busiest.listeningMs))
            say(".")
        }
        val album = record.summary.topAlbum
        if (album.isNotBlank() && album != "—") {
            say(" The album played longest was ")
            fact(album)
            say(".")
        }
        val before = record.previousListeningMs
        if (before >= 10 * MINUTE_MS) {
            if (record.isCurrentMonth) {
                say(" ${record.previousMonthName} came to ")
                fact(total(before))
                say(".")
            } else {
                val change = record.listeningMs - before
                val size = kotlin.math.abs(change)
                say(" Altogether you listened ")
                if (size < maxOf(15 * MINUTE_MS, before / 20)) {
                    fact("about as much")
                    say(" as in ${record.previousMonthName}.")
                } else {
                    fact("${total(size)} ${if (change > 0) "more" else "less"}")
                    say(" than in ${record.previousMonthName}.")
                }
            }
        }
    }

    fun readingNotes(record: MonthRecord): List<NotePart> = buildNotes {
        val best = record.days.maxByOrNull { it.readingSeconds }
        if (best != null && best.readingSeconds > 0L && record.daysWithReading > 1) {
            say("The longest day with a book was ")
            fact("${best.weekday} ${best.dayOfMonth}")
            say(", for ")
            fact(span(best.readingSeconds * 1000L))
            say(". ")
        }
        if (!record.isCurrentMonth) {
            // Today's streak has nothing to do with a month gone by.
            val run = longestRun(record)
            if (run > 1) {
                say("At best you read ")
                fact(days(run))
                say(" in a row.")
            }
            return@buildNotes
        }
        val streak = record.summary.currentStreakDays
        val longest = record.summary.bestStreakDays
        if (streak > 0) {
            say("Your reading streak stands at ")
            fact(days(streak))
            if (longest > streak) {
                say("; your longest is ")
                fact(days(longest))
            }
            say(".")
        } else if (longest > 0) {
            say("Your longest reading streak is ")
            fact(days(longest))
            say(".")
        }
    }

    /** The most days with a book in a row within the month. */
    private fun longestRun(record: MonthRecord): Int {
        var longest = 0
        var run = 0
        record.days.forEach { day ->
            run = if (day.readingSeconds >= 60L) run + 1 else 0
            longest = maxOf(longest, run)
        }
        return longest
    }

    /** Keeps a number on the same line as what it counts, for text that is set in lines. */
    fun unbroken(text: String): String = text
        .replace(HoursAndMinutes, "$1\u00A0h\u00A0$2")
        .replace(NumberAndUnit, "$1\u00A0$2")
        .replace(WeekdayAndNumber, "$1\u00A0$2")

    private val HoursAndMinutes = Regex("(\\d) h (\\d)")
    private val WeekdayAndNumber = Regex("(day) (\\d)")
    private val NumberAndUnit = Regex("(\\d) (h|min|hours?|minutes?|days?|times|plays|books)\\b")

    /** How to read the record, in one breath. */
    fun listeningKey(record: MonthRecord): String =
        "Each turn of the groove is a day, from the 1st at the rim to the ${ordinal(record.days.size)} at the " +
            "label. It rises wherever music was playing, and the numbers on the label are the hours."

    fun readingKey(minutesPerSpine: Int): String {
        val spine = if (minutesPerSpine <= 1) "a minute" else "$minutesPerSpine minutes"
        return "Each shelf is a day, and every spine on it stands for $spine of reading. A brass one marks a book you finished."
    }

    /** "2 h 14 min", "38 min". */
    fun span(ms: Long): String {
        val minutes = (ms + MINUTE_MS / 2) / MINUTE_MS
        val hours = minutes / 60
        val rest = minutes % 60
        return when {
            ms < MINUTE_MS -> "under a minute"
            hours == 0L -> "$rest min"
            rest == 0L -> "$hours h"
            else -> "$hours h $rest min"
        }
    }

    /** Longer totals are rounded to the hour: "38 minutes", "6 h 40 min", "41 hours". */
    fun total(ms: Long): String {
        val minutes = (ms + MINUTE_MS / 2) / MINUTE_MS
        return when {
            ms < MINUTE_MS -> "Under a minute"
            minutes == 1L -> "1 minute"
            minutes < 60L -> "$minutes minutes"
            minutes < 600L -> span(ms).let { if (minutes % 60L == 0L) hours(minutes / 60L) else it }
            else -> hours((ms + HOUR_MS / 2) / HOUR_MS)
        }
    }

    fun ordinal(day: Int): String {
        val suffix = when {
            day % 100 in 11..13 -> "th"
            day % 10 == 1 -> "st"
            day % 10 == 2 -> "nd"
            day % 10 == 3 -> "rd"
            else -> "th"
        }
        return "$day$suffix"
    }

    private fun hours(count: Long): String = if (count == 1L) "1 hour" else "$count hours"

    private fun days(count: Int): String = if (count == 1) "1 day" else "$count days"

    private fun count(n: Int): String =
        listOf("no", "one", "two", "three", "four", "five", "six", "seven", "eight", "nine").getOrElse(n) { "$n" }

    private fun String.sentence(): String = replaceFirstChar { it.uppercase(Locale.US) } + "."

    private class NoteBuilder {
        val parts = ArrayList<NotePart>()
        fun say(text: String) {
            parts += NotePart(text)
        }

        fun fact(text: String) {
            parts += NotePart(text, strong = true)
        }
    }

    private inline fun buildNotes(write: NoteBuilder.() -> Unit): List<NotePart> =
        NoteBuilder().apply(write).parts

    private const val MINUTE_MS = 60_000L
    private const val HOUR_MS = 3_600_000L
}
