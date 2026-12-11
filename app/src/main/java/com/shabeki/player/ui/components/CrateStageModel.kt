package com.shabeki.player.ui.components

import androidx.compose.runtime.Immutable
import com.shabeki.player.data.model.HotCatalogState
import com.shabeki.player.data.model.HotShelf
import com.shabeki.player.data.model.TasteGroup
import com.shabeki.player.data.model.TasteInterest
import com.shabeki.player.data.model.TastePreferences
import com.shabeki.player.data.model.TopChartPlaylist
import com.shabeki.player.data.model.Track
import java.util.Locale

/** The print designs a series sleeve can wear; each is drawn in [SeriesSleeveArt]. */
enum class SleeveMotif(val code: String) {
    HALFTONE("HT"),
    ARCHES("AR"),
    MOON("MN"),
    TRUCHET("TR"),
    STRIPES("ST"),
    SUNBANDS("SN"),
    RINGS("RG"),
    WAVES("WV"),
    BLOBS("BL"),
    DIAMONDS("DM"),
    CHECKER("CK")
}

/** Where a playlist in the crate comes from; neighbours in the crate are never of the same kind. */
enum class SleeveKind { CHART, PERSONAL, ARTIST, MOOD, GENRE, DISCOVERY }

/** One print run: the paper stock and three inks (the last one dark), as ARGB. */
class SleevePalette(val paper: Long, val inkA: Long, val inkB: Long, val inkC: Long)

val SleevePalettes: List<SleevePalette> = listOf(
    SleevePalette(0xFFEFE6D2, 0xFF1F6F6A, 0xFFD9A23C, 0xFF2A2724), // teal and marigold
    SleevePalette(0xFFEDE3CF, 0xFFC4452B, 0xFF1F3A5F, 0xFF241F1C), // vermilion and navy
    SleevePalette(0xFFECE4D0, 0xFF6E7C3B, 0xFFC9777F, 0xFF2B2823), // olive and rose
    SleevePalette(0xFFF0E8D6, 0xFF2B4B9B, 0xFFE2742B, 0xFF1D1C1B), // cobalt and orange
    SleevePalette(0xFFEAE0CC, 0xFF5A2B56, 0xFFD5A02E, 0xFF231D22), // plum and mustard
    SleevePalette(0xFFEDE5D2, 0xFF1F4D3A, 0xFFE0674A, 0xFF1F2420), // forest and coral
    SleevePalette(0xFFEDE6D3, 0xFFB8372B, 0xFF1E1E1E, 0xFF3E4A3B), // red and black
    SleevePalette(0xFFEFE7D4, 0xFF4E86A8, 0xFFD8A66A, 0xFF1F3347)  // sky and sand
)

/** Which design, in which print run, with which seed for the details nobody should see twice. */
@Immutable
data class SleeveArtSpec(val motif: SleeveMotif, val palette: Int, val seed: Int) {
    fun encode(): String = "${motif.name}:$palette:$seed"

    companion object {
        fun parse(spec: String): SleeveArtSpec? {
            val parts = spec.split(':')
            if (parts.size != 3) return null
            val motif = SleeveMotif.entries.firstOrNull { it.name == parts[0] } ?: return null
            val palette = parts[1].toIntOrNull() ?: return null
            val seed = parts[2].toIntOrNull() ?: return null
            return SleeveArtSpec(motif, palette.mod(SleevePalettes.size), seed)
        }
    }
}

/** One playlist in the Home crate: a chart edition, or a recommendation wearing a series sleeve. */
@Immutable
class CrateSleeve(
    val id: String,
    val kind: SleeveKind,
    val title: String,
    /** The tag clipped to the sleeve: why this one is in the crate. */
    val kicker: String,
    val tracks: List<Track>,
    /** The chart this sleeve is, when it wears a printed Country Edition. */
    val chart: TopChartPlaylist?,
    val art: SleeveArtSpec?
) {
    val trackIds: Set<String> = tracks.mapTo(HashSet(tracks.size * 2)) { it.id }

    /** "12 songs · Blur, Pulp" for the line under the title. */
    val subline: String = run {
        val artists = tracks.asSequence()
            .map { it.artist.trim() }
            .filter { it.isNotBlank() }
            .distinct()
            .take(2)
            .joinToString(", ")
        if (artists.isBlank()) "${tracks.size} songs" else "${tracks.size} songs · $artists"
    }

    /** The playlist the sheet shows for this sleeve: the chart itself, or a made one that carries its sleeve. */
    fun toPlaylist(): TopChartPlaylist = chart ?: run {
        val spec = art
        val palette = SleevePalettes[(spec?.palette ?: 0).mod(SleevePalettes.size)]
        TopChartPlaylist(
            id = id,
            regionCode = "",
            title = title,
            subtitle = kicker,
            sourceLine = kicker,
            tracks = tracks,
            accentHex = palette.inkA,
            secondaryHex = palette.inkB,
            artSpec = spec?.encode().orEmpty()
        )
    }
}

/** Marks the playlists the crate makes up, so the sheet can tell them from the charts. */
const val CRATE_PLAYLIST_PREFIX = "crate_"

/**
 * Chooses the playlists of the Home crate. The For you tab mixes what the listener plays, the charts and the
 * genre rows; a genre tab holds that genre's own picks and moods. Priority order decides who gets in, then
 * neighbours of the same kind are pulled apart, so the crate reads as a mix rather than a run of one thing.
 */
object CrateStageBuilder {
    const val MAX_SLEEVES = 8
    private const val MIN_TRACKS = 4

    private class Candidate(
        val key: String,
        val kind: SleeveKind,
        val title: String,
        val kicker: String,
        val tracks: List<Track>,
        val chart: TopChartPlaylist? = null,
        val motif: SleeveMotif? = null
    )

    fun build(
        catalog: HotCatalogState,
        tastes: TastePreferences,
        hour: Int,
        country: String = Locale.getDefault().country,
        limit: Int = MAX_SLEEVES
    ): List<CrateSleeve> {
        val chipId = catalog.activeMusicChipId
        val interest = TasteInterest.fromId(chipId)?.takeIf { it.group == TasteGroup.MUSIC }
        val pool = if (interest == null) forYou(catalog, tastes, hour, country) else genre(catalog, interest, tastes, hour, country)

        val chosen = ArrayList<Candidate>(limit)
        val left = pool.filter { it.tracks.size >= MIN_TRACKS }.distinctBy { it.key }.toMutableList()
        while (chosen.size < limit && left.isNotEmpty()) {
            val last = chosen.lastOrNull()?.kind
            val next = left.indexOfFirst { it.kind != last }.let { if (it < 0) 0 else it }
            chosen += left.removeAt(next)
        }

        // Keep tracking the latest procedural palette/motif across printed Country Edition covers
        // so series sleeves on either side of a chart never end up sharing the same design.
        var lastPalette = -1
        var lastMotif: SleeveMotif? = null
        val specs = arrayOfNulls<SleeveArtSpec>(chosen.size)
        var firstSeriesIdx = -1
        var lastSeriesIdx = -1

        chosen.forEachIndexed { idx, c ->
            if (c.chart != null && editionCoverRes(c.chart.id) != 0) {
                specs[idx] = null
            } else {
                val hash = stableHash(c.key)
                var palette = hash % SleevePalettes.size
                if (palette == lastPalette) palette = (palette + 1) % SleevePalettes.size
                var motif = if (c.chart != null) SleeveMotif.HALFTONE else (c.motif ?: motifForKind(c.kind, hash))
                if (motif == lastMotif) motif = SleeveMotif.entries[(motif.ordinal + 1) % SleeveMotif.entries.size]
                lastPalette = palette
                lastMotif = motif
                specs[idx] = SleeveArtSpec(motif, palette, hash)
                if (firstSeriesIdx < 0) firstSeriesIdx = idx
                lastSeriesIdx = idx
            }
        }

        // Also avoid a palette/motif repeat where the circular crate wraps from last back to first.
        if (firstSeriesIdx >= 0 && lastSeriesIdx > firstSeriesIdx) {
            val firstSpec = specs[firstSeriesIdx]!!
            val lastSpec = specs[lastSeriesIdx]!!
            var prevPalette = -1
            var prevMotif: SleeveMotif? = null
            for (k in (lastSeriesIdx - 1) downTo 0) {
                val s = specs[k]
                if (s != null) {
                    prevPalette = s.palette
                    prevMotif = s.motif
                    break
                }
            }
            var adjPalette = lastSpec.palette
            while (adjPalette == firstSpec.palette || adjPalette == prevPalette) {
                adjPalette = (adjPalette + 1) % SleevePalettes.size
            }
            var adjMotif = lastSpec.motif
            while (adjMotif == firstSpec.motif || adjMotif == prevMotif) {
                adjMotif = SleeveMotif.entries[(adjMotif.ordinal + 1) % SleeveMotif.entries.size]
            }
            if (adjPalette != lastSpec.palette || adjMotif != lastSpec.motif) {
                specs[lastSeriesIdx] = lastSpec.copy(palette = adjPalette, motif = adjMotif)
            }
        }

        return chosen.mapIndexed { idx, c ->
            val spec = specs[idx]
            if (c.chart != null) {
                CrateSleeve(c.chart.id, c.kind, c.title, c.kicker, c.tracks, c.chart, spec)
            } else {
                CrateSleeve(
                    id = CRATE_PLAYLIST_PREFIX + c.key,
                    kind = c.kind,
                    title = c.title,
                    kicker = c.kicker,
                    tracks = c.tracks,
                    chart = null,
                    art = spec
                )
            }
        }
    }

    private fun forYou(catalog: HotCatalogState, tastes: TastePreferences, hour: Int, country: String): List<Candidate> {
        val out = ArrayList<Candidate>()
        val charts = orderedCharts(catalog.topChartsPlaylists, tastes, country)
        val shelves = catalog.musicRecommendationShelves

        out += shelf(catalog.musicQuickPicks, SleeveKind.PERSONAL, "Made for you", madeFor(hour), SleeveMotif.RINGS)
        shelves.filter { it.key.startsWith("rec_because_") }.forEach {
            out += shelf(it, SleeveKind.ARTIST, "If you like " + it.title.removePrefix("Because you like ").trim(), "Picked from your plays", SleeveMotif.DIAMONDS)
        }
        charts.getOrNull(0)?.let { out += chart(it) }
        shelves.filter { it.key.startsWith("rec_more_like_") }.forEach {
            out += shelf(it, SleeveKind.ARTIST, it.title, "From your recent plays", SleeveMotif.STRIPES)
        }
        out += shelf(catalog.musicPersonal, SleeveKind.PERSONAL, "On repeat", "Most played this month", SleeveMotif.BLOBS)
        shelves.filter { it.key.startsWith("rec_genre_") || it.key.startsWith("rec_taste_") }.forEach {
            out += shelf(it, SleeveKind.GENRE, it.title, "For your taste", genreMotif(it.title))
        }
        charts.getOrNull(1)?.let { out += chart(it) }
        shelves.filter { it.key == "rec_new_from_artists" }.forEach {
            out += shelf(it, SleeveKind.DISCOVERY, "New from your artists", "New this year", SleeveMotif.TRUCHET)
        }
        out += shelf(catalog.musicForgotten, SleeveKind.PERSONAL, "Forgotten favorites", "Not played in a while", SleeveMotif.MOON)
        shelves.filter { it.key.startsWith("rec_ytm_home_") }.forEach {
            out += shelf(it, SleeveKind.DISCOVERY, it.title, "Trending now", SleeveMotif.SUNBANDS)
        }
        out += shelf(catalog.musicMainstream, SleeveKind.GENRE, "For your taste", "Picked around your genres", SleeveMotif.WAVES)
        charts.drop(2).forEach { out += chart(it) }
        return out
    }

    private fun genre(
        catalog: HotCatalogState,
        interest: TasteInterest,
        tastes: TastePreferences,
        hour: Int,
        country: String
    ): List<Candidate> {
        val out = ArrayList<Candidate>()
        val label = interest.label
        out += shelf(catalog.musicMainstream, SleeveKind.GENRE, label, "Picked in $label", interestMotif(interest))
        if (catalog.stageMixesChipId == interest.id) {
            catalog.stageMixes.forEach { mix ->
                val slug = mix.key.substringAfterLast('_')
                out += shelf(mix, SleeveKind.MOOD, mix.title, "$label · ${moodWord(slug)}", moodMotif(slug))
            }
        }
        chartForInterest(interest)?.let { id ->
            catalog.topChartsPlaylists.firstOrNull { it.id == id }?.let { out += chart(it) }
        }
        out += shelf(catalog.musicQuickPicks, SleeveKind.PERSONAL, "Made for you", madeFor(hour), SleeveMotif.RINGS)
        out += shelf(catalog.musicPersonal, SleeveKind.PERSONAL, "On repeat", "Most played this month", SleeveMotif.BLOBS)
        orderedCharts(catalog.topChartsPlaylists, tastes, country).forEach { out += chart(it) }
        return out
    }

    private fun shelf(
        shelf: HotShelf<Track>,
        kind: SleeveKind,
        title: String,
        kicker: String,
        motif: SleeveMotif
    ) = Candidate(shelf.key, kind, title, kicker, shelf.items.map { it.item }, motif = motif)

    private fun chart(p: TopChartPlaylist) = Candidate(
        key = p.id,
        kind = SleeveKind.CHART,
        title = p.title,
        kicker = p.subtitle.ifBlank { "Top 50" },
        tracks = p.tracks,
        chart = p
    )

    /** The charts worth showing, the listener's own country and taste first. */
    private fun orderedCharts(all: List<TopChartPlaylist>, tastes: TastePreferences, country: String): List<TopChartPlaylist> {
        val usable = all.filter { it.tracks.size >= MIN_TRACKS }
        val first = when {
            tastes.prefersIndiaCharts -> "top50_in"
            country.equals("IN", true) -> "top50_in"
            country.equals("GB", true) || country.equals("UK", true) -> "top50_gb"
            country.equals("US", true) -> "top50_us"
            country.equals("JP", true) -> "top50_jp"
            else -> "top50_world"
        }
        val rank = listOf(first, "top50_world", "top50_pop", "top50_gb", "top50_us", "top50_in", "top50_jp")
        return usable.sortedBy { p -> rank.indexOf(p.id).let { if (it < 0) rank.size else it } }
    }

    private fun chartForInterest(i: TasteInterest): String? = when (i) {
        TasteInterest.MUSIC_POP -> "top50_pop"
        TasteInterest.MUSIC_ROCK, TasteInterest.MUSIC_INDIE, TasteInterest.MUSIC_FOLK -> "top50_gb"
        TasteInterest.MUSIC_HIPHOP, TasteInterest.MUSIC_SOUL, TasteInterest.MUSIC_BLUES -> "top50_us"
        TasteInterest.MUSIC_BOLLYWOOD, TasteInterest.MUSIC_BENGALI, TasteInterest.MUSIC_OLD_HINDI, TasteInterest.MUSIC_GHAZAL -> "top50_in"
        TasteInterest.MUSIC_KPOP, TasteInterest.MUSIC_ELECTRONIC -> "top50_world"
        else -> null
    }

    private fun interestMotif(i: TasteInterest): SleeveMotif = when (i) {
        TasteInterest.MUSIC_LOFI, TasteInterest.MUSIC_AMBIENT -> SleeveMotif.MOON
        TasteInterest.MUSIC_POP, TasteInterest.MUSIC_HIPHOP, TasteInterest.MUSIC_KPOP -> SleeveMotif.HALFTONE
        TasteInterest.MUSIC_JAZZ, TasteInterest.MUSIC_SOUL, TasteInterest.MUSIC_GHAZAL -> SleeveMotif.ARCHES
        TasteInterest.MUSIC_INDIE, TasteInterest.MUSIC_ELECTRONIC -> SleeveMotif.TRUCHET
        TasteInterest.MUSIC_ROCK, TasteInterest.MUSIC_BLUES -> SleeveMotif.STRIPES
        TasteInterest.MUSIC_METAL -> SleeveMotif.CHECKER
        TasteInterest.MUSIC_CLASSICAL -> SleeveMotif.RINGS
        TasteInterest.MUSIC_FOLK, TasteInterest.MUSIC_OLD_HINDI -> SleeveMotif.SUNBANDS
        TasteInterest.MUSIC_BOLLYWOOD -> SleeveMotif.DIAMONDS
        TasteInterest.MUSIC_BENGALI -> SleeveMotif.WAVES
        else -> SleeveMotif.BLOBS
    }

    private fun moodMotif(slug: String): SleeveMotif = when (slug) {
        "late" -> SleeveMotif.MOON
        "deep" -> SleeveMotif.WAVES
        "live" -> SleeveMotif.CHECKER
        "new" -> SleeveMotif.BLOBS
        else -> SleeveMotif.STRIPES
    }

    private fun moodWord(slug: String): String = when (slug) {
        "late" -> "late night"
        "deep" -> "deep cuts"
        "live" -> "live"
        "new" -> "new this year"
        else -> "essentials"
    }

    private fun genreMotif(title: String): SleeveMotif {
        val t = title.lowercase(Locale.ROOT)
        return when {
            "jazz" in t || "soul" in t -> SleeveMotif.ARCHES
            "classical" in t || "piano" in t || "orchestra" in t -> SleeveMotif.RINGS
            "lofi" in t || "lo-fi" in t || "chill" in t || "ambient" in t || "night" in t || "sleep" in t -> SleeveMotif.MOON
            "rock" in t || "metal" in t || "blues" in t -> SleeveMotif.STRIPES
            "pop" in t || "hip" in t || "rap" in t -> SleeveMotif.HALFTONE
            "electronic" in t || "dance" in t || "house" in t -> SleeveMotif.TRUCHET
            "folk" in t || "acoustic" in t || "morning" in t -> SleeveMotif.SUNBANDS
            else -> SleeveMotif.WAVES
        }
    }

    private fun motifForKind(kind: SleeveKind, hash: Int): SleeveMotif {
        val options = when (kind) {
            SleeveKind.PERSONAL -> listOf(SleeveMotif.RINGS, SleeveMotif.BLOBS)
            SleeveKind.ARTIST -> listOf(SleeveMotif.DIAMONDS, SleeveMotif.STRIPES)
            SleeveKind.DISCOVERY -> listOf(SleeveMotif.BLOBS, SleeveMotif.TRUCHET)
            SleeveKind.MOOD, SleeveKind.GENRE, SleeveKind.CHART -> listOf(SleeveMotif.WAVES, SleeveMotif.ARCHES)
        }
        return options[hash % options.size]
    }

    private fun madeFor(hour: Int): String = when {
        hour < 5 || hour >= 22 -> "Made for tonight"
        hour < 11 -> "Made for your morning"
        hour < 17 -> "Made for your afternoon"
        else -> "Made for your evening"
    }

    /** The same string always gives the same number, so a playlist keeps its sleeve from one visit to the next. */
    fun stableHash(key: String): Int = key.fold(7) { h, c -> h * 31 + c.code } and 0x7fffffff
}

/** The playlist behind a crate sleeve, found again by its id when the sheet opens. */
fun HotCatalogState.findCratePlaylist(
    id: String,
    tastes: TastePreferences,
    hour: Int
): TopChartPlaylist? = CrateStageBuilder.build(this, tastes, hour)
    .firstOrNull { it.id == id }
    ?.toPlaylist()
