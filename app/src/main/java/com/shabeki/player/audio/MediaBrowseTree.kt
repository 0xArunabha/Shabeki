package com.shabeki.player.audio

import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.util.UnstableApi
import com.shabeki.player.data.model.BookItem
import com.shabeki.player.data.model.BookMediaType
import com.shabeki.player.data.model.ShabekiPlaylist
import com.shabeki.player.data.model.Track
import com.shabeki.player.data.source.LosslessRadioProvider

/**
 * Pure hierarchy builder backing Android Auto (`MediaLibraryService`) browsing & search.
 */
object MediaBrowseTree {

    const val ROOT_ID = "shabeki_root"
    const val CATEGORY_RECENT = "shabeki_cat_recent"
    const val CATEGORY_PLAYLISTS = "shabeki_cat_playlists"
    const val CATEGORY_RADIO = "shabeki_cat_radio"
    const val CATEGORY_AUDIOBOOKS = "shabeki_cat_audiobooks"
    const val PREFIX_PLAYLIST = "shabeki_pl:"
    const val PREFIX_AUDIOBOOK = "shabeki_ab:"
    const val PREFIX_TRACK = "shabeki_tr:"

    @OptIn(UnstableApi::class)
    fun browsableFolder(
        id: String,
        title: String,
        subtitle: String = "",
        mediaType: Int = MediaMetadata.MEDIA_TYPE_FOLDER_MIXED
    ): MediaItem {
        val md = MediaMetadata.Builder()
            .setTitle(title)
            .setSubtitle(subtitle.ifBlank { null })
            .setIsBrowsable(true)
            .setIsPlayable(false)
            .setMediaType(mediaType)
            .build()
        return MediaItem.Builder()
            .setMediaId(id)
            .setMediaMetadata(md)
            .build()
    }

    @OptIn(UnstableApi::class)
    fun playableMediaItem(track: Track, itemId: String = "$PREFIX_TRACK${track.id}"): MediaItem {
        val md = MediaMetadata.Builder()
            .setTitle(track.title)
            .setArtist(track.artist)
            .setAlbumTitle(track.album)
            .setArtworkUri(track.artworkUri?.let(Uri::parse))
            .setIsBrowsable(false)
            .setIsPlayable(true)
            .setMediaType(MediaMetadata.MEDIA_TYPE_MUSIC)
            .build()
        return MediaItem.Builder()
            .setMediaId(itemId)
            .setUri(track.mediaUri)
            .setMediaMetadata(md)
            .build()
    }

    fun getRootChildren(
        recentTracks: List<Track>,
        playlists: List<ShabekiPlaylist>,
        radioCount: Int,
        audiobooks: List<BookItem>
    ): List<MediaItem> = listOf(
        browsableFolder(
            id = CATEGORY_RECENT,
            title = "Library & Recent",
            subtitle = "${recentTracks.size} tracks",
            mediaType = MediaMetadata.MEDIA_TYPE_FOLDER_MIXED
        ),
        browsableFolder(
            id = CATEGORY_PLAYLISTS,
            title = "Playlists",
            subtitle = "${playlists.size} playlists",
            mediaType = MediaMetadata.MEDIA_TYPE_FOLDER_PLAYLISTS
        ),
        browsableFolder(
            id = CATEGORY_RADIO,
            title = "Lossless Radio",
            subtitle = "$radioCount live streams",
            mediaType = MediaMetadata.MEDIA_TYPE_FOLDER_RADIO_STATIONS
        ),
        browsableFolder(
            id = CATEGORY_AUDIOBOOKS,
            title = "Audiobooks",
            subtitle = "${audiobooks.size} saved books",
            mediaType = MediaMetadata.MEDIA_TYPE_FOLDER_AUDIO_BOOKS
        )
    )

    fun getChildren(
        parentId: String,
        libraryTracks: List<Track>,
        playlists: List<ShabekiPlaylist>,
        radioStations: List<Track>,
        audiobooks: List<BookItem>
    ): List<MediaItem> = when {
        parentId == ROOT_ID -> getRootChildren(libraryTracks, playlists, radioStations.size, audiobooks)
        parentId == CATEGORY_RECENT -> libraryTracks.take(40).map { playableMediaItem(it) }
        parentId == CATEGORY_PLAYLISTS -> playlists.map { pl ->
            browsableFolder(
                id = "$PREFIX_PLAYLIST${pl.id}",
                title = pl.name,
                subtitle = "${pl.tracks.size} tracks",
                mediaType = MediaMetadata.MEDIA_TYPE_PLAYLIST
            )
        }
        parentId == CATEGORY_RADIO -> (LosslessRadioProvider.BUILTIN_STATIONS + radioStations)
            .distinctBy { it.id }
            .take(40)
            .map { playableMediaItem(it) }
        parentId == CATEGORY_AUDIOBOOKS -> audiobooks
            .filter { it.mediaType == BookMediaType.AUDIOBOOK && it.chapters.isNotEmpty() }
            .map { book ->
                browsableFolder(
                    id = "$PREFIX_AUDIOBOOK${book.id}",
                    title = book.title,
                    subtitle = "${book.author}, ${book.chapters.size} chapters",
                    mediaType = MediaMetadata.MEDIA_TYPE_AUDIO_BOOK
                )
            }
        parentId.startsWith(PREFIX_PLAYLIST) -> {
            val plId = parentId.removePrefix(PREFIX_PLAYLIST)
            playlists.firstOrNull { it.id == plId }?.tracks.orEmpty().map { playableMediaItem(it) }
        }
        parentId.startsWith(PREFIX_AUDIOBOOK) -> {
            val bookId = parentId.removePrefix(PREFIX_AUDIOBOOK)
            val book = audiobooks.firstOrNull { it.id == bookId }
            book?.chapters.orEmpty().map { ch ->
                val tr = com.shabeki.player.data.model.Track(
                    id = "ab_${bookId}_ch_${ch.index}",
                    title = ch.title,
                    artist = book?.author.orEmpty(),
                    album = book?.title.orEmpty(),
                    catalogNumber = bookId,
                    sideCode = "C${ch.index + 1}",
                    durationMs = ch.durationMs,
                    sourceType = com.shabeki.player.data.model.SourceType.AUDIOBOOK,
                    mediaUri = ch.streamUrl,
                    artworkUri = book?.coverUri,
                    codecLabel = "AUDIOBOOK"
                )
                playableMediaItem(tr, "$PREFIX_TRACK${tr.id}")
            }
        }
        else -> emptyList()
    }

    fun searchTracks(
        query: String,
        libraryTracks: List<Track>,
        radioStations: List<Track>,
        playlists: List<ShabekiPlaylist>
    ): List<MediaItem> {
        val q = query.trim().lowercase()
        if (q.isBlank()) return emptyList()
        val combined = (libraryTracks + playlists.flatMap { it.tracks } + LosslessRadioProvider.BUILTIN_STATIONS + radioStations)
            .distinctBy { it.id }
        return combined.filter { t ->
            t.title.lowercase().contains(q) ||
                t.artist.lowercase().contains(q) ||
                t.album.lowercase().contains(q)
        }.take(25).map { playableMediaItem(it) }
    }

    fun resolveTrackByMediaId(
        mediaId: String,
        libraryTracks: List<Track>,
        playlists: List<ShabekiPlaylist>,
        radioStations: List<Track>,
        audiobooks: List<BookItem>
    ): Track? {
        val cleanId = mediaId.removePrefix(PREFIX_TRACK)
        val pool = libraryTracks + playlists.flatMap { it.tracks } + LosslessRadioProvider.BUILTIN_STATIONS + radioStations
        pool.firstOrNull { it.id == cleanId }?.let { return it }

        if (cleanId.startsWith("ab_") && cleanId.contains("_ch_")) {
            val bookId = cleanId.removePrefix("ab_").substringBeforeLast("_ch_")
            val chIdx = cleanId.substringAfterLast("_ch_").toIntOrNull() ?: return null
            val book = audiobooks.firstOrNull { it.id == bookId } ?: return null
            val ch = book.chapters.getOrNull(chIdx) ?: return null
            return Track(
                id = cleanId,
                title = ch.title,
                artist = book.author,
                album = book.title,
                catalogNumber = bookId,
                sideCode = "C${ch.index + 1}",
                durationMs = ch.durationMs,
                sourceType = com.shabeki.player.data.model.SourceType.AUDIOBOOK,
                mediaUri = ch.streamUrl,
                artworkUri = book.coverUri,
                codecLabel = "AUDIOBOOK"
            )
        }
        return null
    }
}
