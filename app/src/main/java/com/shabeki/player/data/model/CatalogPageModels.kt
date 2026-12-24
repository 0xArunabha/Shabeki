package com.shabeki.player.data.model

import androidx.compose.runtime.Immutable
import java.text.Normalizer
import java.util.Locale

@Immutable
data class AlbumDetailState(
    val key: String,
    val title: String,
    val artist: String,
    val artistBrowseId: String? = null,
    val artworkUri: String? = null,
    val localCoverRes: String? = null,
    val yearLabel: String = "",
    val sourceType: SourceType = SourceType.LOCAL,
    val albumId: String? = null,
    val tracks: List<Track> = emptyList(),
    val isLoading: Boolean = false,
    val errorMessage: String? = null
)

@Immutable
data class ArtistAlbumSummary(
    val id: String,
    val title: String,
    val artist: String,
    val yearLabel: String,
    val artworkUri: String?,
    val localCoverRes: String?,
    val seedTrack: Track,
    val trackCount: Int,
    val browseId: String? = null,
    val isSingle: Boolean = false
) {
    /**
     * The album's ID on the service [seedTrack] plays from. An album you own can also carry a
     * YouTube Music [browseId], which means nothing to a Navidrome server.
     */
    val remoteAlbumId: String?
        get() = when (seedTrack.sourceType) {
            SourceType.NAVIDROME -> seedTrack.folderName
            SourceType.YTM -> browseId
            else -> null
        }?.takeIf { it.isNotBlank() }
}

@Immutable
data class RelatedArtistSummary(
    val browseId: String,
    val name: String,
    val subscriberText: String = "",
    val artworkUri: String? = null
)

@Immutable
data class ArtistProfileState(
    val key: String,
    val artistName: String,
    val artistBrowseId: String? = null,
    val artworkUri: String? = null,
    val localCoverRes: String? = null,
    val description: String? = null,
    val subscriberText: String? = null,
    val topSongs: List<Track> = emptyList(),
    val albums: List<ArtistAlbumSummary> = emptyList(),
    val singles: List<ArtistAlbumSummary> = emptyList(),
    val relatedArtists: List<RelatedArtistSummary> = emptyList(),
    val recentReleases: List<Track> = emptyList(),
    val libraryTracks: List<Track> = emptyList(),
    val historyPlayCount: Int = 0,
    val isLoading: Boolean = false,
    val errorMessage: String? = null
)

/**
 * Pure catalog matching and aggregation helpers for Album Detail and Artist Profile screens.
 */
object CatalogPageAggregator {

    private val ARTIST_SPLIT_REGEX = Regex(
        """\s*(?:,|;|/|&|\bfeat\.?|\bft\.?|\bwith\b|×|\sx\s)\s*""",
        RegexOption.IGNORE_CASE
    )

    private val EDITION_NOISE_REGEX = Regex(
        """\b(?:deluxe|expanded|remastered|remaster|anniversary|legacy|special|collectors?|bonus|track|tracks|mono|stereo|edition|version|explicit|clean|reissue|standard|ep|single)\b"""
    )

    private val YEAR_REGEX = Regex("""\b(19\d\d|20\d\d)\b""")

    private val MULTI_SPACE_REGEX = Regex("""\s+""")

    /**
     * Normalizes catalog text for matching: strips Latin combining diacritics while preserving
     * non-Latin script vowel marks (such as Bengali/Devanagari), lowercases, strips punctuation,
     * and collapses whitespace.
     */
    fun normalizeCatalogText(s: String): String {
        if (s.isBlank()) return ""
        val decomposed = Normalizer.normalize(s, Normalizer.Form.NFD)
        val out = StringBuilder(decomposed.length)
        for (ch in decomposed) {
            if (ch in '\u0300'..'\u036F') continue
            if (ch.isLetterOrDigit() || ch.isWhitespace() || isScriptCombiningMark(ch)) {
                out.append(ch.lowercaseChar())
            } else {
                out.append(' ')
            }
        }
        return MULTI_SPACE_REGEX.replace(out.toString(), " ").trim()
    }

    /**
     * Finds local album tracks across prebuilt [crates] and raw [allTracks], preserving crate order
     * and deduplicating overlapping entries.
     */
    fun findLocalAlbumTracks(
        allTracks: List<Track>,
        crates: List<AlbumCrate>,
        albumTitle: String,
        artistName: String
    ): List<Track> {
        val normAlbum = normalizeCatalogText(albumTitle)
        if (normAlbum.isBlank()) return emptyList()
        val hasArtist = normalizeCatalogText(artistName).isNotBlank()

        val matchedCrates = crates.filter { crate ->
            albumTitlesMatchExact(crate.title, normAlbum) &&
                (!hasArtist || matchesArtistName(crate.artist, artistName))
        }

        val collected = ArrayList<Track>()
        for (crate in matchedCrates) {
            collected.addAll(crate.tracks)
        }

        for (track in allTracks) {
            if (albumTitlesMatchExact(track.album, normAlbum) &&
                (!hasArtist || matchesArtistName(track.artist, artistName))
            ) {
                collected.add(track)
            }
        }

        if (collected.isEmpty()) {
            val strippedTarget = stripEditionNoise(normAlbum)
            if (strippedTarget.isNotBlank()) {
                for (crate in crates) {
                    if (stripEditionNoise(normalizeCatalogText(crate.title)) == strippedTarget &&
                        (!hasArtist || matchesArtistName(crate.artist, artistName))
                    ) {
                        collected.addAll(crate.tracks)
                    }
                }
                for (track in allTracks) {
                    if (stripEditionNoise(normalizeCatalogText(track.album)) == strippedTarget &&
                        (!hasArtist || matchesArtistName(track.artist, artistName))
                    ) {
                        collected.add(track)
                    }
                }
            }
        }

        return deduplicateTracks(collected)
    }

    /**
     * Filters online search fallback [candidates] down to songs belonging to [albumTitle] by
     * [artistName], tolerating edition qualifiers while rejecting mismatched albums and artists.
     */
    fun filterTracksForAlbum(
        candidates: List<Track>,
        albumTitle: String,
        artistName: String
    ): List<Track> {
        val normAlbum = normalizeCatalogText(albumTitle)
        if (candidates.isEmpty() || normAlbum.isBlank()) return emptyList()
        val hasArtist = normalizeCatalogText(artistName).isNotBlank()
        val strippedTarget = stripEditionNoise(normAlbum)

        val exactMatches = candidates.filter { track ->
            val normTrackAlbum = normalizeCatalogText(track.album)
            if (normTrackAlbum.isBlank()) return@filter false
            val albumMatches = normTrackAlbum == normAlbum
            albumMatches && artistMatchesForAlbumFallback(track.artist, artistName, hasArtist)
        }
        if (exactMatches.isNotEmpty()) {
            return deduplicateTracks(exactMatches)
        }

        val relaxedMatches = candidates.filter { track ->
            val normTrackAlbum = normalizeCatalogText(track.album)
            if (normTrackAlbum.isBlank()) return@filter false
            val strippedCandidate = stripEditionNoise(normTrackAlbum)
            val albumMatches = when {
                strippedTarget.isNotBlank() && strippedCandidate == strippedTarget -> true
                normAlbum.length >= 5 && containsWholePhrase(normTrackAlbum, normAlbum) -> true
                normTrackAlbum.length >= 5 && containsWholePhrase(normAlbum, normTrackAlbum) -> true
                else -> false
            }
            albumMatches && artistMatchesForAlbumFallback(track.artist, artistName, hasArtist)
        }
        return deduplicateTracks(relaxedMatches)
    }

    /**
     * Aggregates an [ArtistProfileState] from local library tracks, crates, play history logs,
     * and optional online top songs / recent releases.
     */
    fun buildArtistSnapshot(
        artistName: String,
        artistBrowseId: String?,
        allTracks: List<Track>,
        crates: List<AlbumCrate>,
        logs: List<ListeningLogEntry>,
        onlineTracks: List<Track> = emptyList(),
        recentOnline: List<Track> = emptyList(),
        onlineArtworkUri: String? = null,
        description: String? = null,
        subscriberText: String? = null,
        onlineAlbums: List<ArtistAlbumSummary> = emptyList(),
        onlineSingles: List<ArtistAlbumSummary> = emptyList(),
        onlineRelatedArtists: List<RelatedArtistSummary> = emptyList()
    ): ArtistProfileState {
        val cleanArtist = artistName.trim()
        val normArtist = normalizeCatalogText(cleanArtist)

        val matchingCrates = if (normArtist.isBlank()) {
            emptyList()
        } else {
            crates.filter { matchesArtistName(it.artist, cleanArtist) }
        }

        val localRaw = ArrayList<Track>()
        if (normArtist.isNotBlank()) {
            allTracks.filterTo(localRaw) { matchesArtistName(it.artist, cleanArtist) }
            for (crate in matchingCrates) {
                localRaw.addAll(crate.tracks)
            }
        }
        val libraryTracks = deduplicateTracks(localRaw)
        val dedupedOnline = deduplicateTracks(onlineTracks.filter { it.title.isNotBlank() })
        val dedupedRecent = deduplicateTracks(recentOnline.filter { it.title.isNotBlank() })

        val topSongs = if (dedupedOnline.isNotEmpty()) dedupedOnline else libraryTracks
        val albums = buildAlbumSummaries(
            artistFallback = cleanArtist,
            matchingCrates = matchingCrates,
            trackSources = listOf(libraryTracks, dedupedOnline, dedupedRecent),
            onlineAlbums = onlineAlbums
        )
        val singles = deduplicateReleaseSummaries(onlineSingles)

        val historyPlayCount = if (normArtist.isBlank()) {
            0
        } else {
            logs.count { matchesArtistName(it.artist, cleanArtist) }
        }

        val artworkUri = onlineArtworkUri?.trim()?.takeIf { it.isNotEmpty() } ?: firstNonBlank(
            dedupedOnline.map { it.artworkUri },
            albums.map { it.artworkUri },
            singles.map { it.artworkUri },
            libraryTracks.map { it.artworkUri },
            dedupedRecent.map { it.artworkUri }
        )
        val localCoverRes = firstNonBlank(
            dedupedOnline.map { it.localCoverRes },
            albums.map { it.localCoverRes },
            libraryTracks.map { it.localCoverRes },
            dedupedRecent.map { it.localCoverRes }
        )

        val cleanBrowseId = artistBrowseId?.trim()?.takeIf { it.isNotEmpty() }
        val relatedArtists = onlineRelatedArtists
            .filter { rel ->
                rel.name.isNotBlank() &&
                    (cleanBrowseId == null || rel.browseId != cleanBrowseId) &&
                    normalizeCatalogText(rel.name) != normArtist
            }
            .distinctBy { it.browseId.ifBlank { normalizeCatalogText(it.name) } }
        val key = cleanBrowseId?.let { "artist_id:$it" } ?: "artist:$normArtist"

        return ArtistProfileState(
            key = key,
            artistName = cleanArtist,
            artistBrowseId = cleanBrowseId,
            artworkUri = artworkUri,
            localCoverRes = localCoverRes,
            description = description?.trim()?.takeIf { it.isNotEmpty() },
            subscriberText = subscriberText?.trim()?.takeIf { it.isNotEmpty() },
            topSongs = topSongs,
            albums = albums,
            singles = singles,
            relatedArtists = relatedArtists,
            recentReleases = dedupedRecent,
            libraryTracks = libraryTracks,
            historyPlayCount = historyPlayCount
        )
    }

    /**
     * Normalized deduplication key for comparing song membership across sections (for example,
     * omitting songs in "In your library" that are already shown in "Top songs").
     */
    internal fun trackIdentityKey(track: Track): String {
        val normTitle = normalizeCatalogText(track.title)
        val normArtist = normalizeCatalogText(track.artist)
        if (normTitle.isNotBlank()) return "ta:$normTitle|$normArtist"
        val videoId = track.ytmVideoId?.trim().orEmpty()
        if (videoId.isNotEmpty()) return "ytm:$videoId"
        return "id:${track.id}"
    }

    internal fun matchesArtistName(candidateArtist: String, targetArtist: String): Boolean {
        val normTarget = normalizeCatalogText(targetArtist)
        val normCandidate = normalizeCatalogText(candidateArtist)
        if (normTarget.isBlank() || normCandidate.isBlank()) return false
        if (normCandidate == normTarget) return true

        val candidateTokens = splitArtistTokens(candidateArtist)
        if (candidateTokens.any { it == normTarget }) return true

        val targetTokens = splitArtistTokens(targetArtist)
        if (targetTokens.size > 1 && targetTokens.any { it == normCandidate || it in candidateTokens }) {
            return true
        }

        // Allow multi-word artist phrase containment ("Miles Davis" inside "Miles Davis Quintet")
        // without risking short single-word collisions ("John" vs "John Coltrane").
        if (normTarget.contains(' ') && containsWholePhrase(normCandidate, normTarget)) {
            return true
        }
        return false
    }

    private fun artistMatchesForAlbumFallback(
        candidateArtist: String,
        targetArtist: String,
        hasTargetArtist: Boolean
    ): Boolean {
        if (!hasTargetArtist) return true
        if (candidateArtist.isBlank()) return true
        return matchesArtistName(candidateArtist, targetArtist)
    }

    private fun albumTitlesMatchExact(candidateAlbum: String, normTarget: String): Boolean {
        val normCandidate = normalizeCatalogText(candidateAlbum)
        return normCandidate.isNotBlank() && normCandidate == normTarget
    }

    private fun stripEditionNoise(normalized: String): String {
        if (normalized.isBlank()) return ""
        val stripped = EDITION_NOISE_REGEX.replace(normalized, " ")
        return MULTI_SPACE_REGEX.replace(stripped, " ").trim()
    }

    /**
     * Name to show and match the library with after an artist page loads. Takes [pageName] when it
     * also covers what was asked for ("A & B" to "A"). Otherwise the asked-for name stays, so
     * opening "Bill Evans" on a page titled "Bill Evans Trio" still finds "Bill Evans" songs.
     */
    fun artistNameAfterLoad(requestedName: String, pageName: String?): String =
        pageName?.trim()
            ?.takeIf { it.isNotEmpty() && matchesArtistName(requestedName, it) }
            ?: requestedName

    internal fun splitArtistTokens(raw: String): List<String> =
        ARTIST_SPLIT_REGEX.split(raw)
            .map(::normalizeCatalogText)
            .filter { it.isNotBlank() }

    private fun containsWholePhrase(haystack: String, needle: String): Boolean {
        if (haystack.isBlank() || needle.isBlank()) return false
        return " $haystack ".contains(" $needle ")
    }

    private fun isScriptCombiningMark(ch: Char): Boolean {
        val type = Character.getType(ch)
        return type == Character.NON_SPACING_MARK.toInt() ||
            type == Character.COMBINING_SPACING_MARK.toInt()
    }

    private fun deduplicateTracks(tracks: List<Track>): List<Track> {
        if (tracks.size <= 1) return tracks
        val result = ArrayList<Track>(tracks.size)
        val seenIds = HashSet<String>(tracks.size)
        val seenVideoIds = HashSet<String>(tracks.size)
        val seenTitleArtist = HashSet<String>(tracks.size)

        for (track in tracks) {
            val id = track.id.trim()
            val videoId = track.ytmVideoId?.trim().orEmpty()
            val normTitle = normalizeCatalogText(track.title)
            val normArtist = normalizeCatalogText(track.artist)
            val taKey = if (normTitle.isNotBlank()) "$normTitle|$normArtist" else ""

            val duplicate = (id.isNotEmpty() && id in seenIds) ||
                (videoId.isNotEmpty() && videoId in seenVideoIds) ||
                (taKey.isNotEmpty() && taKey in seenTitleArtist)

            if (!duplicate) {
                if (id.isNotEmpty()) seenIds.add(id)
                if (videoId.isNotEmpty()) seenVideoIds.add(videoId)
                if (taKey.isNotEmpty()) seenTitleArtist.add(taKey)
                result.add(track)
            }
        }
        return result
    }

    private class MutableAlbumGroup(
        val key: String,
        var id: String,
        var title: String,
        var artist: String,
        var yearLabel: String,
        var artworkUri: String?,
        var localCoverRes: String?,
        var browseId: String? = null,
        var fallbackSeed: Track? = null,
        val tracks: MutableList<Track> = ArrayList()
    )

    private fun buildAlbumSummaries(
        artistFallback: String,
        matchingCrates: List<AlbumCrate>,
        trackSources: List<List<Track>>,
        onlineAlbums: List<ArtistAlbumSummary> = emptyList()
    ): List<ArtistAlbumSummary> {
        val groups = LinkedHashMap<String, MutableAlbumGroup>()

        for (crate in matchingCrates) {
            val normTitle = normalizeCatalogText(crate.title)
            if (normTitle.isBlank()) continue
            val group = groups.getOrPut(normTitle) {
                MutableAlbumGroup(
                    key = normTitle,
                    id = crate.id,
                    title = crate.title.trim(),
                    artist = crate.artist.trim().ifBlank { artistFallback },
                    yearLabel = crate.year.trim(),
                    artworkUri = crate.artworkUri?.takeIf { it.isNotBlank() },
                    localCoverRes = crate.localCoverRes?.takeIf { it.isNotBlank() }
                )
            }
            group.tracks.addAll(crate.tracks)
        }

        for (online in onlineAlbums) {
            val normTitle = normalizeCatalogText(online.title)
            if (normTitle.isBlank()) continue
            val group = groups.getOrPut(normTitle) {
                MutableAlbumGroup(
                    key = normTitle,
                    id = online.id,
                    title = online.title.trim(),
                    artist = online.artist.trim().ifBlank { artistFallback },
                    yearLabel = online.yearLabel.trim(),
                    artworkUri = online.artworkUri?.takeIf { it.isNotBlank() },
                    localCoverRes = online.localCoverRes?.takeIf { it.isNotBlank() },
                    browseId = online.browseId,
                    fallbackSeed = online.seedTrack
                )
            }
            if (group.browseId.isNullOrBlank() && !online.browseId.isNullOrBlank()) {
                group.browseId = online.browseId
            }
            if (group.yearLabel.isBlank() && online.yearLabel.isNotBlank()) {
                group.yearLabel = online.yearLabel.trim()
            }
            if (group.artworkUri.isNullOrBlank() && !online.artworkUri.isNullOrBlank()) {
                group.artworkUri = online.artworkUri
            }
            if (group.fallbackSeed == null) {
                group.fallbackSeed = online.seedTrack
            }
        }

        for (source in trackSources) {
            for (track in source) {
                val rawAlbum = track.album.trim()
                val normAlbum = normalizeCatalogText(rawAlbum)
                if (normAlbum.isBlank()) continue
                // YouTube Music song results repeat the album title where the year would go.
                val trackYear = track.yearLabel.trim().takeUnless { it.equals(rawAlbum, ignoreCase = true) }.orEmpty()

                val group = groups.getOrPut(normAlbum) {
                    val normArt = normalizeCatalogText(track.artist.ifBlank { artistFallback })
                    val derivedId = track.albumId?.takeIf { it > 0L }?.let { "local_alb_$it" }
                        ?: "alb_${normAlbum}_$normArt"
                    MutableAlbumGroup(
                        key = normAlbum,
                        id = derivedId,
                        title = rawAlbum,
                        artist = track.artist.trim().ifBlank { artistFallback },
                        yearLabel = trackYear,
                        artworkUri = track.artworkUri?.takeIf { it.isNotBlank() },
                        localCoverRes = track.localCoverRes?.takeIf { it.isNotBlank() }
                    )
                }
                if (group.yearLabel.isBlank()) {
                    group.yearLabel = trackYear
                }
                if (group.artworkUri.isNullOrBlank() && !track.artworkUri.isNullOrBlank()) {
                    group.artworkUri = track.artworkUri
                }
                if (group.localCoverRes.isNullOrBlank() && !track.localCoverRes.isNullOrBlank()) {
                    group.localCoverRes = track.localCoverRes
                }
                group.tracks.add(track)
            }
        }

        return groups.values
            .mapNotNull { group ->
                val uniqueTracks = deduplicateTracks(group.tracks)
                val seed = uniqueTracks.firstOrNull() ?: group.fallbackSeed ?: return@mapNotNull null
                ArtistAlbumSummary(
                    id = group.id,
                    title = group.title,
                    artist = group.artist.ifBlank { seed.artist },
                    yearLabel = group.yearLabel,
                    artworkUri = group.artworkUri ?: seed.artworkUri,
                    localCoverRes = group.localCoverRes ?: seed.localCoverRes,
                    seedTrack = seed,
                    trackCount = uniqueTracks.size,
                    browseId = group.browseId
                )
            }
            .sortedWith(
                compareByDescending<ArtistAlbumSummary> { extractSortYear(it.yearLabel) }
                    .thenBy { normalizeCatalogText(it.title).lowercase(Locale.ROOT) }
            )
    }

    private fun deduplicateReleaseSummaries(releases: List<ArtistAlbumSummary>): List<ArtistAlbumSummary> {
        if (releases.size <= 1) return releases
        val seen = HashSet<String>(releases.size)
        return releases
            .filter { release ->
                val key = release.browseId?.takeIf { it.isNotBlank() } ?: normalizeCatalogText(release.title)
                key.isNotBlank() && seen.add(key)
            }
            .sortedWith(
                compareByDescending<ArtistAlbumSummary> { extractSortYear(it.yearLabel) }
                    .thenBy { normalizeCatalogText(it.title).lowercase(Locale.ROOT) }
            )
    }

    private fun extractSortYear(yearLabel: String): Int =
        YEAR_REGEX.find(yearLabel)?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 0

    private fun firstNonBlank(vararg lists: List<String?>): String? {
        for (list in lists) {
            for (value in list) {
                if (!value.isNullOrBlank()) return value
            }
        }
        return null
    }
}
