package com.shabeki.player.data.source

import com.shabeki.player.data.model.BookItem
import com.shabeki.player.data.model.BookProgress
import com.shabeki.player.data.model.DailyReadingStat
import com.shabeki.player.data.model.ListeningLogEntry
import com.shabeki.player.data.model.MigrationSource
import com.shabeki.player.data.model.MonthlyArtistStat
import com.shabeki.player.data.model.MonthlyLedgerSummary
import com.shabeki.player.data.model.SourceType
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Computes monthly music & reading ledger telemetry using Room listening logs,
 * Phase 1B daily reading minutes, and finished book progress records.
 */
object MonthlyLedgerEngine {

    private val MONTH_FMT = DateTimeFormatter.ofPattern("MMMM yyyy", Locale.US)

    /** What the app writes when a song comes without an artist. */
    private val NO_ARTIST = setOf("unknown artist", "<unknown>", "archive artist", "youtube music")

    /** What it writes in place of an album: the folder, the service or the kind of list a song came from. */
    private val NO_ALBUM = setOf(
        "unknown album", "<unknown>", "device folder", "device audio", "opened externally",
        "navidrome library", "yt music", "ytm"
    ) + MigrationSource.entries.map { it.label.lowercase(Locale.ROOT) }
    private val YEAR_ONLY = Regex("(19|20)\\d{2}")

    /**
     * Who a play is credited to, or null when there is nobody to name. Its time counts all the same. Where a
     * song has its artist, a radio station has a line about itself and an audiobook its author.
     */
    fun creditedArtist(entry: ListeningLogEntry): String? {
        if (entry.sourceType == SourceType.RADIO || entry.sourceType == SourceType.AUDIOBOOK) return null
        return namedArtist(entry.artist)
    }

    /** [artist] as it is, or null where the app only filled in that there is none. */
    fun namedArtist(artist: String): String? =
        artist.trim().takeUnless { it.isEmpty() || it.lowercase(Locale.ROOT) in NO_ARTIST }

    /**
     * The album a play came from, or null when there is none to name. A streamed song without one carries its
     * artist, its year or its chart instead, so an album truly called that is passed over along with them.
     */
    fun creditedAlbum(entry: ListeningLogEntry): String? {
        if (entry.sourceType == SourceType.RADIO || entry.sourceType == SourceType.AUDIOBOOK) return null
        val album = entry.album.trim()
        val name = album.lowercase(Locale.ROOT)
        val standsIn = name.isEmpty() || name in NO_ALBUM || name.endsWith(" top chart") ||
            YEAR_ONLY.matches(name) || name == entry.artist.trim().lowercase(Locale.ROOT)
        return album.takeUnless { standsIn }
    }

    fun currentYearMonth(
        nowMs: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault()
    ): String = YearMonth.from(Instant.ofEpochMilli(nowMs).atZone(zoneId)).toString()

    fun shiftYearMonth(yearMonth: String, deltaMonths: Long): String = runCatching {
        YearMonth.parse(yearMonth).plusMonths(deltaMonths).toString()
    }.getOrDefault(yearMonth)

    fun formatMonthTitle(yearMonth: String): String = runCatching {
        YearMonth.parse(yearMonth).format(MONTH_FMT)
    }.getOrDefault(yearMonth)

    fun computeMonthlyLedger(
        yearMonth: String,
        logs: List<ListeningLogEntry>,
        savedBooks: List<BookItem>,
        bookProgressMap: Map<String, BookProgress>,
        dailyReadingStats: List<DailyReadingStat>,
        nowMs: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault()
    ): MonthlyLedgerSummary {
        val targetYm = runCatching { YearMonth.parse(yearMonth) }
            .getOrElse { YearMonth.from(Instant.ofEpochMilli(nowMs).atZone(zoneId)) }
        val targetYmPrefix = "${targetYm}-"

        // An audiobook is time with a book, not music.
        val monthLogs = logs.filter { entry ->
            entry.sourceType != SourceType.AUDIOBOOK &&
                YearMonth.from(Instant.ofEpochMilli(entry.playedAtMs).atZone(zoneId)) == targetYm
        }
        val totalListenMs = monthLogs.sumOf { it.durationPlayedMs.coerceAtLeast(0L) }
        val listeningMinutes = (totalListenMs / 60_000.0).roundToInt()

        val byArtist = monthLogs
            .groupBy(::creditedArtist)
            .mapNotNull { (artist, entries) ->
                if (artist == null) return@mapNotNull null
                MonthlyArtistStat(
                    artist = artist,
                    totalMs = entries.sumOf { it.durationPlayedMs.coerceAtLeast(0L) },
                    sessionCount = entries.size
                )
            }
            .sortedWith(
                compareByDescending<MonthlyArtistStat> { it.totalMs }
                    .thenByDescending { it.sessionCount }
                    .thenBy { it.artist.lowercase(Locale.ROOT) }
            )
            .take(5)

        val topAlbum = monthLogs
            .groupBy(::creditedAlbum)
            .filterKeys { it != null }
            .maxByOrNull { (_, entries) -> entries.sumOf { it.durationPlayedMs.coerceAtLeast(1L) } }
            ?.key
            ?: "—"

        val monthReadingStats = dailyReadingStats.filter { it.dateIso.startsWith(targetYmPrefix) }
        val monthReadingSeconds = monthReadingStats.sumOf { it.readingSeconds.coerceAtLeast(0L) }
        val readingMinutes = (monthReadingSeconds / 60.0).roundToInt()
        val readingDaysInMonth = monthReadingStats.count { it.readingSeconds > 0L }

        val booksById = savedBooks.associateBy { it.id }
        val finishedInMonth = bookProgressMap.values.filter { prog ->
            if (!prog.isFinished) return@filter false
            if (prog.updatedAtMs <= 0L) return@filter false
            YearMonth.from(Instant.ofEpochMilli(prog.updatedAtMs).atZone(zoneId)) == targetYm
        }
        val finishedTitles = finishedInMonth.map { prog ->
            booksById[prog.bookId]?.title ?: prog.bookId
        }

        val (currentStreak, bestStreak) = computeReadingStreaks(dailyReadingStats, nowMs, zoneId)

        return MonthlyLedgerSummary(
            yearMonth = targetYm.toString(),
            monthTitle = targetYm.format(MONTH_FMT),
            listeningMinutes = listeningMinutes,
            listeningSessions = monthLogs.size,
            topArtists = byArtist,
            topAlbum = topAlbum,
            readingMinutes = readingMinutes,
            readingDaysInMonth = readingDaysInMonth,
            booksFinishedCount = finishedInMonth.size,
            finishedBookTitles = finishedTitles,
            currentStreakDays = currentStreak,
            bestStreakDays = bestStreak
        )
    }

    /**
     * Returns (currentStreakDays, bestStreakDays) computed from positive daily reading dates.
     */
    fun computeReadingStreaks(
        dailyReadingStats: List<DailyReadingStat>,
        nowMs: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault()
    ): Pair<Int, Int> {
        val activeDates = dailyReadingStats
            .filter { it.readingSeconds >= 60L }
            .mapNotNull { runCatching { LocalDate.parse(it.dateIso) }.getOrNull() }
            .toSortedSet()
        if (activeDates.isEmpty()) return 0 to 0

        var best = 0
        var run = 0
        var prev: LocalDate? = null
        activeDates.forEach { d ->
            run = if (prev != null && prev!!.plusDays(1L) == d) run + 1 else 1
            if (run > best) best = run
            prev = d
        }

        val today = Instant.ofEpochMilli(nowMs).atZone(zoneId).toLocalDate()
        var current = 0
        var probe = when {
            today in activeDates -> today
            today.minusDays(1L) in activeDates -> today.minusDays(1L)
            else -> null
        }
        while (probe != null && probe in activeDates) {
            current++
            probe = probe.minusDays(1L)
        }
        return current to best
    }
}
