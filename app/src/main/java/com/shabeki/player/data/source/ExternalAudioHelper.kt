package com.shabeki.player.data.source

import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.OpenableColumns
import com.shabeki.player.audio.ReplayGainTagParser
import com.shabeki.player.data.model.SourceType
import com.shabeki.player.data.model.Track
import java.util.Locale

/**
 * Extracts metadata and playable Track entries from external `Open with` / Share audio URIs
 * received from file managers, WhatsApp, or messaging apps without touching remote servers.
 */
object ExternalAudioHelper {

    fun buildTrackFromUri(context: Context, uri: Uri): Track? {
        val resolver = context.contentResolver
        val displayName = runCatching {
            resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) c.getString(0) else null
            }
        }.getOrNull()?.takeIf { it.isNotBlank() }

        val mime = resolver.getType(uri).orEmpty()
        val kind = SessionResumeEngine.classifyExternalMedia(mime, displayName ?: uri.toString())
        if (kind == ExternalIntentKind.BOOK) return null

        var metaTitle: String? = null
        var metaArtist: String? = null
        var metaAlbum: String? = null
        var durationMs = 0L

        runCatching {
            val mmr = MediaMetadataRetriever()
            try {
                mmr.setDataSource(context, uri)
                metaTitle = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE)?.trim()
                metaArtist = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST)?.trim()
                metaAlbum = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUM)?.trim()
                durationMs = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                    ?.toLongOrNull()?.coerceAtLeast(0L) ?: 0L
            } finally {
                mmr.release()
            }
        }

        val replayGain = runCatching {
            resolver.openInputStream(uri)?.use { inp -> ReplayGainTagParser.parseFromStream(inp) }
        }.getOrNull()

        val rawNameNoExt = displayName
            ?.substringBeforeLast('.')
            ?.replace('_', ' ')
            ?.trim()
            ?.takeIf { it.isNotBlank() }
        val ext = (displayName ?: uri.lastPathSegment.orEmpty())
            .substringAfterLast('.', "")
            .uppercase(Locale.ROOT)
            .ifBlank { mime.substringAfter('/', "AUDIO").uppercase(Locale.ROOT) }

        val resolvedTitle = metaTitle?.takeIf { it.isNotBlank() } ?: rawNameNoExt ?: "Shared Audio"
        val resolvedArtist = metaArtist?.takeIf { it.isNotBlank() } ?: "External File"
        val resolvedAlbum = metaAlbum?.takeIf { it.isNotBlank() } ?: "Opened Externally"

        return Track(
            id = "ext_${uri.toString().hashCode().toUInt()}",
            title = resolvedTitle,
            artist = resolvedArtist,
            album = resolvedAlbum,
            catalogNumber = "EXT",
            sideCode = "EXT",
            durationMs = durationMs,
            sourceType = SourceType.LOCAL,
            mediaUri = uri.toString(),
            folderName = "Shared Files",
            codecLabel = ext.take(8),
            formatShort = ext.take(6),
            yearLabel = "EXTERNAL",
            linerNote = "Opened via external file / chat",
            replayGain = replayGain
        )
    }
}
