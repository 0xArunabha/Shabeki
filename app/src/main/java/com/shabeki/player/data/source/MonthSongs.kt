package com.shabeki.player.data.source

import androidx.compose.runtime.Immutable
import com.shabeki.player.data.model.ListeningLogEntry
import com.shabeki.player.data.model.SourceType
import com.shabeki.player.data.model.Track

/** What is picked out on the monthly record: a day (from 0), an artist, or with neither the whole month. */
@Immutable
data class RecordPick(val day: Int? = null, val artist: String? = null) {
    val isWholeMonth: Boolean get() = day == null && artist == null
}

/** One time a song was played: when, in days since the month began, and for how long. */
@Immutable
data class SongPlay(val start: Float, val ms: Long) {
    /** The middle of it, which is where the needle is put down. */
    val middle: Float get() = start + ms / 2f / MS_PER_DAY

    private companion object {
        const val MS_PER_DAY = 86_400_000f
    }
}

/** A song of the month, with every time it was played. */
@Immutable
data class MonthSong(
    val title: String,
    /** Who it is credited to, or null when there is nobody to name. */
    val artist: String?,
    val album: String?,
    /** A play from each place it was played from, the latest first: what it can be found again by. */
    val sources: List<ListeningLogEntry>,
    /** Every time it was played, oldest first. */
    val plays: List<SongPlay>
)

/** A song as one of the record's lists has it. */
@Immutable
data class SongLine(
    val song: MonthSong,
    /** How often it was played, that day or all month. */
    val times: Int,
    /** When it was first played there, and where the needle finds it, both in days since the month began. */
    val first: Float,
    val needle: Float
)

/** One of the record's lists, and for each song the track that plays it, or null where that is gone. */
@Immutable
data class SongSheet(
    val yearMonth: String,
    val pick: RecordPick,
    val lines: List<SongLine>,
    val tracks: List<Track?>
) {
    /** What there is to play, in order. */
    val songs: List<Track> get() = tracks.filterNotNull().distinctBy { it.id }

    /** What is under way once [songs] are played. */
    val session: RecordSession
        get() {
            val places = LinkedHashMap<String, Float>()
            lines.forEachIndexed { index, line -> tracks[index]?.let { places.putIfAbsent(it.id, line.needle) } }
            return RecordSession(yearMonth, pick, places)
        }
}

/** The songs being played off a monthly record: which record, which of its lists, and where each song is on it. */
@Immutable
data class RecordSession(
    val yearMonth: String,
    val pick: RecordPick,
    /** Track ids, and where in the month the needle goes for them. */
    val places: Map<String, Float>
)

/** The songs of a month, and the lists they can be played in. */
object MonthSongs {

    /** No list is longer than this; nobody plays more than a hundred songs in one go. */
    const val LONGEST = 100

    /** Shorter than this a song was skipped rather than heard. */
    private const val HEARD_MS = 30_000L

    /**
     * Puts the plays of each song together. [plays] come oldest first, each with its place in the month in
     * days; a station's are passed over. The same song from two places counts as one, as long as somebody is
     * named: two songs called "Track 1" by nobody are not the same.
     */
    fun gather(plays: List<Pair<ListeningLogEntry, Float>>): List<MonthSong> = plays
        .filter { (entry, _) -> entry.sourceType != SourceType.RADIO && entry.sourceType != SourceType.AUDIOBOOK }
        .groupBy { (entry, _) -> entry.trackId }
        .values
        // What a song is called may have been put right since it was first played.
        .groupBy { same -> nameOf(same.last().first) }
        .values
        .map { groups ->
            val all = groups.flatten().sortedBy { (_, start) -> start }
            val latest = all.last().first
            MonthSong(
                title = latest.title.trim().ifEmpty { "Untitled" },
                artist = MonthlyLedgerEngine.creditedArtist(latest),
                album = MonthlyLedgerEngine.creditedAlbum(latest),
                sources = all.asReversed().map { it.first }.distinctBy { it.trackId },
                plays = all.map { (entry, start) -> SongPlay(start, entry.durationPlayedMs.coerceAtLeast(0L)) }
            )
        }

    private fun nameOf(entry: ListeningLogEntry): String {
        val artist = MonthlyLedgerEngine.creditedArtist(entry)
        return if (artist == null || entry.title.isBlank()) {
            entry.trackId
        } else {
            RecommendationEngine.normalizeTrackKey(entry.title, artist)
        }
    }

    /** The songs of [pick], each found again in the library or online. */
    fun sheet(record: MonthRecord, pick: RecordPick, finder: SongFinder): SongSheet {
        val lines = list(record, pick)
        return SongSheet(record.yearMonth, pick, lines, lines.map { finder.find(it.song) })
    }

    /** The songs of [pick]: a day's in the order they were played, any others with the most played first. */
    fun list(record: MonthRecord, pick: RecordPick): List<SongLine> {
        val day = pick.day
        val lines = if (day != null) {
            lines(record.songs) { it.start.toInt() == day }.sortedBy { it.first }
        } else {
            lines(if (pick.artist == null) record.songs else record.songs.filter { it.artist == pick.artist }) { true }
                .sortedWith(
                    compareByDescending<SongLine> { it.times }
                        .thenByDescending { line -> line.song.plays.sumOf { it.ms } }
                        .thenBy { it.song.title }
                )
        }
        return lines.take(LONGEST)
    }

    /** Leaves out what was skipped, unless nothing else is left. */
    private inline fun lines(songs: List<MonthSong>, within: (SongPlay) -> Boolean): List<SongLine> {
        val there = songs.map { song -> song to song.plays.filter(within) }.filter { it.second.isNotEmpty() }
        val heard = there
            .map { (song, plays) -> song to plays.filter { it.ms >= HEARD_MS } }
            .filter { it.second.isNotEmpty() }
        return heard.ifEmpty { there }.map { (song, plays) ->
            SongLine(
                song = song,
                times = plays.size,
                first = plays.first().start,
                // On the ridge it was heard longest on; the first of several alike.
                needle = plays.maxBy { it.ms }.middle
            )
        }
    }
}

/** Finds songs of the listening log again, to play them. */
class SongFinder(library: List<Track>) {
    private val byId = library.associateBy { it.id }
    private val byName = library.associateBy { RecommendationEngine.normalizeTrackKey(it.title, it.artist) }

    /** The library's own copy of [song], or a streamed one; null when it was a file that is gone. */
    fun find(song: MonthSong): Track? =
        song.sources.firstNotNullOfOrNull { byId[it.trackId] }
            ?: song.artist?.let { byName[RecommendationEngine.normalizeTrackKey(song.title, it)] }
            ?: song.sources.firstNotNullOfOrNull(::streamed)

    /** What streams is found by its id alone. */
    private fun streamed(entry: ListeningLogEntry): Track? {
        val id = entry.trackId.substringAfter('_', "").takeIf { it.isNotBlank() } ?: return null
        return when {
            entry.sourceType == SourceType.YTM && VIDEO_ID.matches(entry.trackId) -> track(entry).copy(
                mediaUri = "ytm://$id",
                artworkUri = "https://i.ytimg.com/vi/$id/hq720.jpg",
                formatShort = "YT Music",
                ytmVideoId = id
            )
            entry.sourceType == SourceType.NAVIDROME && entry.trackId.startsWith("nd_") -> track(entry).copy(
                mediaUri = NavidromeProvider.buildSymbolicStreamUri(id),
                formatShort = "Navidrome"
            )
            else -> null
        }
    }

    private fun track(entry: ListeningLogEntry) = Track(
        id = entry.trackId,
        title = entry.title,
        artist = entry.artist,
        album = entry.album,
        catalogNumber = entry.catalogNumber,
        sideCode = "",
        // The player puts in the real length once it has the song.
        durationMs = 210_000L,
        sourceType = entry.sourceType,
        mediaUri = "",
        codecLabel = entry.codecLabel
    )

    private companion object {
        val VIDEO_ID = Regex("ytm_[A-Za-z0-9_-]{11}")
    }
}
