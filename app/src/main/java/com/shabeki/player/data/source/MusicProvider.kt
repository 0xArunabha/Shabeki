package com.shabeki.player.data.source

import com.shabeki.player.data.model.SourceType
import com.shabeki.player.data.model.Track

/**
 * Modular source contract so local MediaStore, bundled Shabeki pressings,
 * YouTube Music (InnerTube), or future providers (Navidrome/Subsonic, Bandcamp)
 * share one clean interface.
 */
interface MusicProvider {
    val sourceType: SourceType
    suspend fun loadCatalog(): List<Track>
    suspend fun search(query: String): List<Track>
    suspend fun resolveStreamUri(track: Track): String? = track.mediaUri
}
