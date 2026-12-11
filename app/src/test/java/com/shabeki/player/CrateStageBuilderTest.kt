package com.shabeki.player

import com.shabeki.player.data.model.HotCatalogState
import com.shabeki.player.data.model.HotShelf
import com.shabeki.player.data.model.RankedHotItem
import com.shabeki.player.data.model.SourceType
import com.shabeki.player.data.model.TastePreferences
import com.shabeki.player.data.model.TopChartPlaylist
import com.shabeki.player.data.model.Track
import com.shabeki.player.ui.components.CRATE_PLAYLIST_PREFIX
import com.shabeki.player.ui.components.CrateStageBuilder
import com.shabeki.player.ui.components.SleeveArtSpec
import com.shabeki.player.ui.components.SleeveKind
import com.shabeki.player.ui.components.SleeveMotif
import com.shabeki.player.ui.components.SleevePalettes
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CrateStageBuilderTest {

    private fun track(id: String, artist: String = "Artist $id") = Track(
        id = id, title = "Song $id", artist = artist, album = "Album", catalogNumber = "", sideCode = "",
        durationMs = 1000, sourceType = SourceType.YTM, mediaUri = ""
    )

    private fun shelf(key: String, title: String, count: Int = 10) = HotShelf(
        key = key,
        title = title,
        sourceLine = "",
        items = (1..count).map { RankedHotItem(it, track("$key-$it")) }
    )

    private fun chart(id: String, title: String) = TopChartPlaylist(
        id = id, regionCode = "X", title = title, subtitle = "$title chart", sourceLine = "",
        tracks = (1..20).map { track("$id-$it") }, accentHex = 0xFF102030, secondaryHex = 0xFF304050
    )

    private fun richCatalog(chip: String = "for_you") = HotCatalogState(
        activeMusicChipId = chip,
        topChartsPlaylists = listOf(
            chart("top50_world", "World Top 50"), chart("top50_gb", "UK Top 50"), chart("top50_us", "USA Top 50"),
            chart("top50_in", "India Top 50"), chart("top50_pop", "Pop Top 50"), chart("top50_jp", "Japan Top 50")
        ),
        musicMainstream = shelf("hot_music", "For your taste"),
        musicPersonal = shelf("hot_own_music", "Hot for you"),
        musicQuickPicks = shelf("rec_quick_picks", "Made for you"),
        musicForgotten = shelf("rec_forgotten", "Forgotten favorites"),
        musicRecommendationShelves = listOf(
            shelf("rec_because_0_1", "Because you like Song 2"),
            shelf("rec_because_1_2", "Because you like Parklife"),
            shelf("rec_more_like_0_3", "More like Blur"),
            shelf("rec_new_from_artists", "New from your artists"),
            shelf("rec_genre_0_4", "Jazz")
        )
    )

    @Test
    fun forYouFillsEightSleevesAndNeverRepeatsAKindBackToBack() {
        val sleeves = CrateStageBuilder.build(richCatalog(), TastePreferences(), hour = 21, country = "GB")
        assertEquals(CrateStageBuilder.MAX_SLEEVES, sleeves.size)
        sleeves.zipWithNext().forEach { (a, b) -> assertNotEquals("${a.title} / ${b.title}", a.kind, b.kind) }
        assertEquals(sleeves.size, sleeves.map { it.id }.toSet().size)
    }

    @Test
    fun yourOwnCountryChartComesFirstAmongTheCharts() {
        val sleeves = CrateStageBuilder.build(richCatalog(), TastePreferences(), hour = 12, country = "GB")
        val firstChart = sleeves.first { it.kind == SleeveKind.CHART }
        assertEquals("top50_gb", firstChart.id)
        assertNotNull(firstChart.chart)
        assertNull(firstChart.art)
    }

    @Test
    fun recommendationsWearASeriesSleeveAndKeepTheirIdBetweenBuilds() {
        val a = CrateStageBuilder.build(richCatalog(), TastePreferences(), hour = 9, country = "US")
        val b = CrateStageBuilder.build(richCatalog(), TastePreferences(), hour = 23, country = "US")
        val made = a.filter { it.chart == null }
        assertTrue(made.isNotEmpty())
        made.forEach {
            assertTrue(it.id.startsWith(CRATE_PLAYLIST_PREFIX))
            assertNotNull(it.art)
            val again = b.first { other -> other.id == it.id }
            assertEquals(it.art, again.art)
        }
    }

    @Test
    fun neighbouringSleevesDifferInPaletteAndDesign() {
        listOf("IN", "GB", "US", "JP", "BR").forEach { country ->
            val sleeves = CrateStageBuilder.build(richCatalog(), TastePreferences(), hour = 15, country = country)
            val series = sleeves.mapNotNull { it.art }
            series.zipWithNext().forEach { (a, b) ->
                assertNotEquals("$country adjacent palette", a.palette, b.palette)
                assertNotEquals("$country adjacent motif", a.motif, b.motif)
            }
            if (series.size >= 2) {
                assertNotEquals("$country wrap palette", series.first().palette, series.last().palette)
                assertNotEquals("$country wrap motif", series.first().motif, series.last().motif)
            }
        }
    }

    @Test
    fun madePlaylistCarriesItsSleeveSoTheSheetCanShowIt() {
        val sleeve = CrateStageBuilder.build(richCatalog(), TastePreferences(), hour = 10, country = "US")
            .first { it.chart == null }
        val playlist = sleeve.toPlaylist()
        assertEquals(sleeve.id, playlist.id)
        assertEquals(sleeve.art, SleeveArtSpec.parse(playlist.artSpec))
        assertEquals(sleeve.tracks.size, playlist.tracks.size)
    }

    @Test
    fun aGenreTabShowsItsMoodsOnlyWhenTheyWereMadeForThatTab() {
        val moods = listOf(
            shelf("stage_mix_m_jazz_late", "Late night Jazz"),
            shelf("stage_mix_m_jazz_deep", "Jazz deep cuts"),
            shelf("stage_mix_m_jazz_live", "Jazz live")
        )
        val ready = richCatalog("m_jazz").copy(stageMixes = moods, stageMixesChipId = "m_jazz")
        val stale = richCatalog("m_jazz").copy(stageMixes = moods, stageMixesChipId = "m_lofi")
        val withMoods = CrateStageBuilder.build(ready, TastePreferences(), hour = 22, country = "GB")
        val without = CrateStageBuilder.build(stale, TastePreferences(), hour = 22, country = "GB")
        assertTrue(withMoods.any { it.kind == SleeveKind.MOOD })
        assertTrue(without.none { it.kind == SleeveKind.MOOD })
        assertEquals("Jazz", withMoods.first().title)
    }

    @Test
    fun thinCatalogStillMakesAShortCrateAndNothingElseMakesNone() {
        val few = HotCatalogState(topChartsPlaylists = listOf(chart("top50_world", "World Top 50")))
        assertEquals(1, CrateStageBuilder.build(few, TastePreferences(), hour = 8, country = "US").size)
        assertTrue(CrateStageBuilder.build(HotCatalogState(), TastePreferences(), hour = 8, country = "US").isEmpty())
    }

    @Test
    fun sleevesNeedAFewSongsToBeWorthShowing() {
        val sparse = HotCatalogState(musicQuickPicks = shelf("rec_quick_picks", "Made for you", count = 2))
        assertTrue(CrateStageBuilder.build(sparse, TastePreferences(), hour = 8, country = "US").isEmpty())
    }

    @Test
    fun specSurvivesBeingWrittenAndReadBack() {
        val spec = SleeveArtSpec(SleeveMotif.MOON, 5, 123456)
        assertEquals(spec, SleeveArtSpec.parse(spec.encode()))
        assertNull(SleeveArtSpec.parse("nonsense"))
        assertEquals(SleevePalettes.size, 8)
    }
}
