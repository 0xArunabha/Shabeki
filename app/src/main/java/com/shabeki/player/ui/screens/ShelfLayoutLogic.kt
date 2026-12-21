package com.shabeki.player.ui.screens

internal enum class MusicShelfArchetype {
    SPOTLIGHT_TALL,
    TUNER_DIAL,
    GATEFOLD_LIVE,
    RANKED_COLUMNS,
    QUICK_PICK_COLUMNS,
    VINYL_PEEK,
    WIDE_DUO,
    CIRCULAR_FOCUS,
    RELEASE_JACKETS,
    COMPACT_FILMSTRIP,
    BOX_SET_STACK,
    SPINED_SLEEVE,
    COMPACT_TWO_ROW_LIST,
    SQUARES
}

/**
 * Picks a distinct shelf archetype for dynamic music recommendation rows while preventing two
 * identical layouts from appearing back-to-back.
 */
internal fun selectDynamicMusicShelfArchetype(
    shelfKey: String,
    index: Int,
    previous: MusicShelfArchetype?
): MusicShelfArchetype {
    val preferred = when {
        shelfKey.startsWith("rec_because_") -> MusicShelfArchetype.WIDE_DUO
        shelfKey.startsWith("rec_more_like_") -> MusicShelfArchetype.CIRCULAR_FOCUS
        shelfKey == "rec_new_from_artists" -> MusicShelfArchetype.RELEASE_JACKETS
        index % 2 == 0 -> MusicShelfArchetype.SQUARES
        else -> MusicShelfArchetype.QUICK_PICK_COLUMNS
    }
    if (preferred != previous) return preferred
    return when (preferred) {
        MusicShelfArchetype.SQUARES -> MusicShelfArchetype.QUICK_PICK_COLUMNS
        MusicShelfArchetype.WIDE_DUO -> MusicShelfArchetype.RELEASE_JACKETS
        MusicShelfArchetype.CIRCULAR_FOCUS -> MusicShelfArchetype.WIDE_DUO
        else -> MusicShelfArchetype.SQUARES
    }
}

/**
 * Splits a flat list into vertical columns for multi-row horizontal carousels.
 */
internal fun <T> chunkForColumns(items: List<T>, rowsPerColumn: Int): List<List<T>> =
    if (rowsPerColumn <= 0 || items.isEmpty()) emptyList() else items.chunked(rowsPerColumn)

/**
 * Deterministic physical spine dimensions (widthDp in 34..44, heightDp in 164..188) for standing
 * books on the Poetry bookcase shelf.
 */
internal fun spineDimensionsFor(seedKey: String): Pair<Int, Int> {
    val h = Math.floorMod(seedKey.hashCode(), 100)
    val widthDp = 34 + (h % 11)
    val heightDp = 164 + ((h / 7) % 25)
    return widthDp to heightDp
}
