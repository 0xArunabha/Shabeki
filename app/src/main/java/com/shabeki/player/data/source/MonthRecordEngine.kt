package com.shabeki.player.data.source

import androidx.compose.runtime.Immutable
import com.shabeki.player.data.model.BookItem
import com.shabeki.player.data.model.BookProgress
import com.shabeki.player.data.model.DailyReadingStat
import com.shabeki.player.data.model.ListeningLogEntry
import com.shabeki.player.data.model.MonthlyArtistStat
import com.shabeki.player.data.model.MonthlyLedgerSummary
import com.shabeki.player.data.model.SourceType
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.floor

/** The plays of one month, straight from the listening log. [yearMonth] says which month they belong to. */
@Immutable
data class LedgerMonthLogs(
    val yearMonth: String,
    val logs: List<ListeningLogEntry>,
    /** All the music of the month before, to compare with. */
    val previousListeningMs: Long
)

/** One calendar day of a [MonthRecord]. */
@Immutable
data class MonthDay(
    val dayOfMonth: Int,
    val weekday: String,
    val listeningMs: Long,
    val plays: Int,
    /** Who was played longest that day ("radio" if it was that), and how much of the day's listening it was (0..1). */
    val topArtist: String?,
    val topArtistShare: Float,
    /** Time with a book, read or listened to. */
    val readingSeconds: Long,
    /** The part of it that was listened to. */
    val audiobookSeconds: Long,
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
enum class DayPart(
    val fromHour: Int,
    val hours: Int,
    val phrase: String,
    /** The same, worded to go before a day: "the evening of Sunday 6". */
    val ofDay: String
) {
    SMALL_HOURS(0, 5, "in the small hours", "the small hours of"),
    LATE(21, 6, "after nine at night", "the night of"),
    EVENING(17, 4, "in the evening", "the evening of"),
    AFTERNOON(12, 5, "in the afternoon", "the afternoon of"),
    MORNING(9, 3, "in the morning", "the morning of"),
    EARLY(5, 4, "early in the morning", "the early morning of");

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
    /** Every song of the month, in no particular order; see [MonthSongs] for its lists. */
    val songs: List<MonthSong>,
    val artists: List<MonthArtist>,
    /** When in the day most of the listening happened, and how much of it that was (0..1). */
    val peak: DayPart?,
    val peakShare: Float,
    /** Time with a book, read or listened to, and the part of it that was listened to. */
    val readingSeconds: Long,
    val audiobookSeconds: Long,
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

        // An audiobook runs through the same player as the music, but it belongs on the reading side.
        val (chapters, plays) = logs
            .map { it to Instant.ofEpochMilli(it.playedAtMs).atZone(zoneId) }
            .filter { (_, at) -> YearMonth.from(at) == month }
            .sortedBy { (entry, _) -> entry.playedAtMs }
            .partition { (entry, _) -> entry.sourceType == SourceType.AUDIOBOOK }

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
            dayArtists[index].merge(if (entry.sourceType == SourceType.RADIO) ON_THE_RADIO else artist, ms, Long::plus)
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

        val heardByDay = LongArray(dayCount)
        for ((entry, at) in chapters) heardByDay[at.dayOfMonth - 1] += entry.durationPlayedMs.coerceAtLeast(0L)
        for (index in heardByDay.indices) heardByDay[index] /= 1000L
        val readingByDay = heardByDay.copyOf()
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
                topArtist = top?.key?.let { if (it == ON_THE_RADIO) "radio" else it },
                topArtistShare = if (top == null || dayMs[index] <= 0L) 0f else top.value.toFloat() / dayMs[index],
                readingSeconds = readingByDay[index],
                audiobookSeconds = heardByDay[index],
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

        val byArtist = plays.map { it.first }.groupBy { MonthlyLedgerEngine.creditedArtist(it) }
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
            songs = MonthSongs.gather(
                plays.map { (entry, at) ->
                    entry to (at.dayOfMonth - 1 + at.toLocalTime().toSecondOfDay() / SECONDS_PER_DAY)
                }
            ),
            artists = artists,
            peak = peak,
            peakShare = if (totalMs > 0L) (peakMs.toDouble() / totalMs).toFloat().coerceIn(0f, 1f) else 0f,
            readingSeconds = readingByDay.sum(),
            audiobookSeconds = heardByDay.sum(),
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

    /** Stands in for an artist where the radio was on; no artist is called this. */
    private const val ON_THE_RADIO = "\u0000radio"
}

/** A run of words in the notes under the record; [strong] marks the facts among them. */
@Immutable
data class NotePart(val text: String, val strong: Boolean = false)

/** The sentences the monthly summary speaks in. */
object MonthRecordCopy {

    fun listeningLine(record: MonthRecord): String {
        if (!record.hasListening) {
            return if (record.isCurrentMonth) {
                "No music yet in ${record.monthName}. Play a song to start the record."
            } else {
                "No music was played in ${record.monthName}."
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
        val how = when (record.audiobookSeconds) {
            0L -> "reading"
            record.readingSeconds -> "audiobooks"
            else -> "reading and audiobooks"
        }
        val over = "${total(record.readingSeconds * 1000L)} of $how over ${days(record.daysWithReading)}$soFar"
        return if (finished == null) "$over." else "$over, and $finished."
    }

    /**
     * What is on while the record is played: the song, and when in the month it was heard before. [fits]
     * says whether there is room for a sentence. The hour is the first to go, which the record shows as
     * well, then what a title has in brackets, and last the ends of long names.
     */
    fun playingLine(record: MonthRecord, title: String, artist: String, at: Float, fits: (String) -> Boolean): String {
        val name = title.trim()
        val by = MonthlyLedgerEngine.namedArtist(artist)?.takeUnless { it.equals(name, ignoreCase = true) }
        val day = record.days.getOrNull(at.toInt())
        val hour = ((at - at.toInt()) * 24f).toInt()
        val part = DayPart.entries.first { it.covers(hour) }
        val from = if (day == null) "" else ", from ${dayName(day)}"
        fun said(name: String, by: String?, from: String) = "$name${if (by == null) "" else " by $by"}$from."
        val short = withoutBrackets(name)
        val lines = listOf(
            said(name, by, if (day == null) "" else ", from ${part.ofDay} ${dayName(day)}"),
            said(name, by, from),
            said(short, by, from),
            said(cut(short, 28), by?.let { cut(it, 20) }, from),
            said(cut(short, 20), by?.let { cut(it, 15) }, from)
        )
        return lines.firstOrNull(fits) ?: lines.last()
    }

    /** "Monday 21". */
    fun dayName(day: MonthDay): String = "${day.weekday} ${day.dayOfMonth}"

    private fun cut(text: String, most: Int): String {
        if (text.length <= most) return text
        // A vowel sign at the end of a Bengali word is no letter of its own, but the word is wrong without it.
        return text.take(most - 1).substringBeforeLast(' ').trimEnd { !it.isLetterOrDigit() && it.category !in Signs } + "\u2026"
    }

    private val Signs = setOf(CharCategory.NON_SPACING_MARK, CharCategory.COMBINING_SPACING_MARK)

    /** Without what stands in brackets after the name: the film it is from, who else is on it, which mix it is. */
    private fun withoutBrackets(title: String): String =
        title.replace(BracketsAtTheEnd, "").trim().ifEmpty { title }

    private val BracketsAtTheEnd = Regex("""(\s*[(\[（【][^()\[\]（）【】]*[)\]）】])+\s*$""")

    fun listeningDay(record: MonthRecord, index: Int): String {
        val day = record.days.getOrNull(index) ?: return ""
        val name = dayName(day)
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
        val name = dayName(day)
        if (index >= record.daysBegun) return "$name is still to come."
        val finished = when (day.finishedTitles.size) {
            0 -> ""
            1 -> " You finished ${day.finishedTitles.first()}."
            else -> " You finished ${day.finishedTitles.size} books."
        }
        if (day.readingSeconds <= 0L) return if (finished.isEmpty()) "$name: no reading." else "$name.$finished"
        val read = day.readingSeconds - day.audiobookSeconds
        val spent = listOfNotNull(
            if (read > 0L) "${span(read * 1000L)} of reading" else null,
            if (day.audiobookSeconds > 0L) "${span(day.audiobookSeconds * 1000L)} of audiobooks" else null
        )
        return "$name: ${spent.joinToString(", ")}.$finished"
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

    /** The most days of reading in a row within the month. Like the streak elsewhere, it is about reading alone. */
    private fun longestRun(record: MonthRecord): Int {
        var longest = 0
        var run = 0
        record.days.forEach { day ->
            run = if (day.readingSeconds - day.audiobookSeconds >= 60L) run + 1 else 0
            longest = maxOf(longest, run)
        }
        return longest
    }

    /** "1 play", "12 plays". */
    fun plays(count: Int): String = if (count == 1) "1 play" else "$count plays"

    /** The time of day at a place in the month: "20:14", or "8:14 pm" on a phone set to twelve hours. */
    fun clock(at: Float, twentyFourHours: Boolean): String {
        // A hair on top, so that a whole minute does not come out as the one before.
        val minutes = ((at - floor(at)) * 1440f + 0.02f).toInt().coerceIn(0, 1439)
        val hour = minutes / 60
        val past = (minutes % 60).toString().padStart(2, '0')
        return when {
            twentyFourHours -> "${hour.toString().padStart(2, '0')}:$past"
            else -> "${(hour + 11) % 12 + 1}:$past ${if (hour < 12) "am" else "pm"}"
        }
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
        return "Each shelf is a day, and every spine on it stands for $spine with a book. A brass one marks a book you finished."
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
