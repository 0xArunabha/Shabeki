package com.shabeki.player

import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.unit.sp
import com.shabeki.player.data.model.BookItem
import com.shabeki.player.data.model.BookMediaType
import com.shabeki.player.data.model.BookProgress
import com.shabeki.player.data.model.BookShelfSort
import com.shabeki.player.data.model.CrateFilter
import com.shabeki.player.data.model.CrateSort
import com.shabeki.player.data.model.LibraryOrganization
import com.shabeki.player.data.model.ShabekiRoom
import com.shabeki.player.data.model.ShelfFilter
import com.shabeki.player.data.model.SourceType
import com.shabeki.player.data.model.Track
import com.shabeki.player.ui.theme.HindSiliguriFamily
import com.shabeki.player.ui.theme.IbmPlexSansFamily
import com.shabeki.player.ui.theme.ShabekiTypography
import com.shabeki.player.ui.theme.NewsreaderFamily
import com.shabeki.player.ui.theme.NotoSerifBengaliFamily
import com.shabeki.player.ui.theme.SpaceMonoFamily
import com.shabeki.player.ui.theme.containsBengaliUnicode
import com.shabeki.player.ui.theme.forScript
import com.shabeki.player.ui.theme.splitBengaliScriptRuns
import com.shabeki.player.ui.theme.stylizeScriptText
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class Phase2NavigationAndSortTest {

    private fun sampleTrack(
        id: String,
        title: String,
        artist: String,
        source: SourceType,
        folder: String = ""
    ) = Track(
        id = id,
        title = title,
        artist = artist,
        album = "Album $title",
        catalogNumber = "CAT-$id",
        sideCode = "A1",
        durationMs = 200_000L,
        sourceType = source,
        mediaUri = "file:///$id.flac",
        folderName = folder
    )

    @Test
    fun bothRoomsExposeSharedHomeSearchLibraryTabsAndFourCratePills() {
        assertEquals(
            listOf("Home", "Search", "Library"),
            LibraryOrganization.navigationLabelsForRoom(ShabekiRoom.MUSIC)
        )
        assertEquals(
            listOf("Home", "Search", "Library"),
            LibraryOrganization.navigationLabelsForRoom(ShabekiRoom.DOSTOY)
        )
        assertEquals(
            listOf(CrateFilter.ALL, CrateFilter.LOCAL, CrateFilter.FAVORITES, CrateFilter.PLAYLISTS),
            LibraryOrganization.cratePrimaryPills
        )
        assertEquals(
            listOf(CrateFilter.YTM, CrateFilter.HI_RES, CrateFilter.HISTORY),
            LibraryOrganization.crateExtraSourceFilters
        )
    }

    @Test
    fun musicCrateFilteringAndSortingWorksOffline() {
        val localB = sampleTrack("1", "Blue in Green", "Miles Davis", SourceType.LOCAL, folder = "Jazz")
        val localA = sampleTrack("2", "Autumn Leaves", "Bill Evans", SourceType.LOCAL, folder = "Piano")
        val ytm = sampleTrack("3", "Waltz for Debby", "Chet Baker", SourceType.YTM)
        val hires = sampleTrack("4", "Kind of Blue", "John Coltrane", SourceType.ARCHIVE_ORG)
        val all = listOf(localB, localA, ytm, hires)
        val history = listOf(hires, localB)
        val favs = setOf("2", "4")

        assertEquals(
            listOf(localA, localB),
            LibraryOrganization.filterAndSortTracks(all, history, favs, CrateFilter.LOCAL, CrateSort.TITLE, "")
        )
        assertEquals(
            listOf(localA, hires),
            LibraryOrganization.filterAndSortTracks(all, history, favs, CrateFilter.FAVORITES, CrateSort.ARTIST, "")
        )
        assertEquals(
            listOf(ytm),
            LibraryOrganization.filterAndSortTracks(all, history, favs, CrateFilter.YTM, CrateSort.FILED, "")
        )
        assertEquals(
            listOf(hires, localB),
            LibraryOrganization.filterAndSortTracks(all, history, favs, CrateFilter.HISTORY, CrateSort.FILED, "")
        )
        assertEquals(
            listOf(localA),
            LibraryOrganization.filterAndSortTracks(all, history, favs, CrateFilter.ALL, CrateSort.FILED, "piano")
        )
    }

    @Test
    fun booksShelfFiltersAndSortsByRecentTitleAuthorTimeLeftAndFinished() {
        val b1 = BookItem(id = "b1", title = "Gitanjali", author = "Tagore", mediaType = BookMediaType.EBOOK, addedAtMs = 100L)
        val b2 = BookItem(id = "b2", title = "Brothers Karamazov", author = "Dostoevsky", mediaType = BookMediaType.AUDIOBOOK, totalDurationMs = 120 * 60_000L, addedAtMs = 200L)
        val b3 = BookItem(id = "b3", title = "Almanack", author = "Jorgenson", mediaType = BookMediaType.EBOOK, addedAtMs = 300L)
        val books = listOf(b1, b2, b3)
        val progress = mapOf(
            "b1" to BookProgress("b1", progressFraction = 0.5f, isFinished = false, totalWords = 6000, updatedAtMs = 900L), // ~15m at 200 wpm
            "b2" to BookProgress("b2", progressFraction = 0.25f, isFinished = false, updatedAtMs = 500L),                  // 90m left
            "b3" to BookProgress("b3", progressFraction = 1.0f, isFinished = true, totalWords = 10000, updatedAtMs = 700L)  // finished = 0m
        )

        // Reading excludes unfinished untouched or finished books
        assertEquals(
            listOf("b1", "b2"),
            LibraryOrganization.filterAndSortBooks(books, progress, ShelfFilter.READING, BookShelfSort.RECENT).map { it.id }
        )
        assertEquals(
            listOf("b3", "b1"),
            LibraryOrganization.filterAndSortBooks(books, progress, ShelfFilter.EBOOK, BookShelfSort.TITLE).map { it.id }
        )
        assertEquals(
            listOf("b2", "b3", "b1"),
            LibraryOrganization.filterAndSortBooks(books, progress, ShelfFilter.ALL, BookShelfSort.AUTHOR).map { it.id }
        )
        assertEquals(
            listOf("b3", "b1", "b2"),
            LibraryOrganization.filterAndSortBooks(books, progress, ShelfFilter.ALL, BookShelfSort.TIME_LEFT, measuredWpm = 200).map { it.id }
        )
        assertEquals(
            listOf("b3", "b1", "b2"),
            LibraryOrganization.filterAndSortBooks(books, progress, ShelfFilter.ALL, BookShelfSort.FINISHED).map { it.id }
        )
    }

    @Test
    fun typographyEnforcesRoleFamilies14SpBodyAnd12SpFloor() {
        val typo = ShabekiTypography()
        assertEquals(NewsreaderFamily, typo.crateDisplay.fontFamily)
        assertEquals(FontStyle.Italic, typo.crateDisplay.fontStyle)
        assertEquals(NewsreaderFamily, typo.trackHeadline.fontFamily)
        assertEquals(FontStyle.Italic, typo.trackHeadline.fontStyle)
        assertEquals(NewsreaderFamily, typo.editorialSubhead.fontFamily)

        assertEquals(IbmPlexSansFamily, typo.ledgerTitle.fontFamily)
        assertEquals(IbmPlexSansFamily, typo.body.fontFamily)
        assertEquals(14.sp, typo.body.fontSize)
        assertEquals(14.sp, typo.bodyMedium.fontSize)
        assertEquals(IbmPlexSansFamily, typo.uiLabel.fontFamily)
        assertEquals(IbmPlexSansFamily, typo.uiMicro.fontFamily)
        assertEquals(IbmPlexSansFamily, typo.monoLabel.fontFamily)
        assertEquals(IbmPlexSansFamily, typo.monoMicro.fontFamily)
        assertEquals(IbmPlexSansFamily, typo.monoBold.fontFamily)
        assertEquals("tnum", typo.monoLabel.fontFeatureSettings)
        assertEquals("tnum", typo.monoMicro.fontFeatureSettings)
        assertEquals("tnum", typo.monoBold.fontFeatureSettings)
        assertTrue(SpaceMonoFamily.toString().isNotEmpty())

        val allTokens = listOf(
            typo.crateDisplay,
            typo.trackHeadline,
            typo.editorialSubhead,
            typo.ledgerTitle,
            typo.body,
            typo.bodyMedium,
            typo.uiLabel,
            typo.uiMicro,
            typo.monoLabel,
            typo.monoMicro,
            typo.monoBold
        )
        assertTrue(allTokens.all { it.fontSize >= 12.sp })
    }

    @Test
    fun bengaliScriptHelpersSelectBundledFontsAndSplitMixedRuns() {
        assertFalse(containsBengaliUnicode("Radio Paradise"))
        assertTrue(containsBengaliUnicode("গীতাঞ্জলি"))

        val typo = ShabekiTypography()
        val headingBen = typo.trackHeadline.forScript("গীতাঞ্জলি", useSerif = true)
        assertEquals(NotoSerifBengaliFamily, headingBen.fontFamily)
        assertEquals(FontStyle.Normal, headingBen.fontStyle)
        assertEquals(0.sp, headingBen.letterSpacing)

        val uiBen = typo.body.forScript("আমার সোনার বাংলা", useSerif = false)
        assertEquals(HindSiliguriFamily, uiBen.fontFamily)
        assertEquals(0.sp, uiBen.letterSpacing)

        val runs = splitBengaliScriptRuns("01 · সোনার তরী (Sonar Tori)")
        assertEquals(3, runs.size)
        assertFalse(runs[0].isBengali)
        assertTrue(runs[1].isBengali)
        assertTrue(runs[1].text.contains("সোনার তরী"))
        assertFalse(runs[2].isBengali)
        assertTrue(runs[2].text.contains("Sonar Tori"))

        val styled = stylizeScriptText("Tagore — গীতাঞ্জলি", useSerif = true)
        assertTrue(styled.spanStyles.any { it.item.fontFamily == NotoSerifBengaliFamily })
    }
}
