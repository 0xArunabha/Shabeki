package com.shabeki.player

import com.shabeki.player.ui.screens.MusicShelfArchetype
import com.shabeki.player.ui.screens.chunkForColumns
import com.shabeki.player.ui.screens.selectDynamicMusicShelfArchetype
import com.shabeki.player.ui.screens.spineDimensionsFor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ShelfLayoutLogicTest {

    @Test
    fun selectDynamicMusicShelfArchetypeRoutesKnownKeys() {
        assertEquals(
            MusicShelfArchetype.WIDE_DUO,
            selectDynamicMusicShelfArchetype("rec_because_0_123", index = 0, previous = null)
        )
        assertEquals(
            MusicShelfArchetype.CIRCULAR_FOCUS,
            selectDynamicMusicShelfArchetype("rec_more_like_0_456", index = 1, previous = MusicShelfArchetype.WIDE_DUO)
        )
        assertEquals(
            MusicShelfArchetype.RELEASE_JACKETS,
            selectDynamicMusicShelfArchetype("rec_new_from_artists", index = 2, previous = MusicShelfArchetype.CIRCULAR_FOCUS)
        )
        assertEquals(
            MusicShelfArchetype.SQUARES,
            selectDynamicMusicShelfArchetype("rec_genre_0_jazz", index = 0, previous = MusicShelfArchetype.RELEASE_JACKETS)
        )
        assertEquals(
            MusicShelfArchetype.QUICK_PICK_COLUMNS,
            selectDynamicMusicShelfArchetype("rec_ytm_home_1_evening", index = 1, previous = MusicShelfArchetype.SQUARES)
        )
    }

    @Test
    fun selectDynamicMusicShelfArchetypePreventsAdjacentDuplicates() {
        val first = selectDynamicMusicShelfArchetype("rec_because_0_a", index = 0, previous = null)
        val second = selectDynamicMusicShelfArchetype("rec_because_1_b", index = 1, previous = first)
        assertNotEquals(first, second)

        val third = selectDynamicMusicShelfArchetype("rec_more_like_0_c", index = 2, previous = MusicShelfArchetype.CIRCULAR_FOCUS)
        assertNotEquals(MusicShelfArchetype.CIRCULAR_FOCUS, third)

        val fourth = selectDynamicMusicShelfArchetype("rec_genre_1_d", index = 2, previous = MusicShelfArchetype.SQUARES)
        assertNotEquals(MusicShelfArchetype.SQUARES, fourth)

        val fifth = selectDynamicMusicShelfArchetype("rec_taste_1_e", index = 3, previous = MusicShelfArchetype.QUICK_PICK_COLUMNS)
        assertNotEquals(MusicShelfArchetype.QUICK_PICK_COLUMNS, fifth)
    }

    @Test
    fun chunkForColumnsHandlesEmptyPartialAndInvalidSizes() {
        assertEquals(emptyList<List<Int>>(), chunkForColumns(emptyList<Int>(), 3))
        assertEquals(emptyList<List<Int>>(), chunkForColumns(listOf(1, 2, 3), 0))
        assertEquals(emptyList<List<Int>>(), chunkForColumns(listOf(1, 2, 3), -2))
        assertEquals(
            listOf(listOf(1, 2, 3), listOf(4, 5, 6), listOf(7)),
            chunkForColumns((1..7).toList(), 3)
        )
        assertEquals(
            listOf(listOf("a", "b"), listOf("c", "d")),
            chunkForColumns(listOf("a", "b", "c", "d"), 2)
        )
    }

    @Test
    fun spineDimensionsAreDeterministicAndWithinBounds() {
        val sampleKeys = listOf("eb_gitanjali", "eb_whitman", "eb_blake", "eb_keats", "eb_yeats", "eb_poe", "eb_shakespeare", "")
        sampleKeys.forEach { key ->
            val first = spineDimensionsFor(key)
            val second = spineDimensionsFor(key)
            assertEquals("Dimensions must be deterministic for $key", first, second)
            assertTrue("Spine width ${first.first} out of 34..44 for $key", first.first in 34..44)
            assertTrue("Spine height ${first.second} out of 164..188 for $key", first.second in 164..188)
        }
    }
}
