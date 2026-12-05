package com.shabeki.player.data.source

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
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Computes monthly music & reading ledger telemetry using Room listening logs,
 * Phase 1B daily reading minutes, and finished book progress records.
 */
object MonthlyLedgerEngine {

    private val MONTH_FMT = DateTimeFormatter.ofPattern("MMMM yyyy", Locale.US)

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

        val monthLogs = logs.filter { entry ->
            YearMonth.from(Instant.ofEpochMilli(entry.playedAtMs).atZone(zoneId)) == targetYm
        }
        val totalListenMs = monthLogs.sumOf { it.durationPlayedMs.coerceAtLeast(0L) }
        val listeningMinutes = (totalListenMs / 60_000.0).roundToInt()

        val byArtist = monthLogs
            .filter { it.artist.isNotBlank() }
            .groupBy { it.artist.trim() }
            .map { (artist, entries) ->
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
            .filter { it.album.isNotBlank() }
            .groupBy { it.album.trim() }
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
