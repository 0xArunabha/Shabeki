package com.kissa.player.data.source

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import com.kissa.player.data.model.KissaPlaylist
import com.kissa.player.data.model.SourceType
import com.kissa.player.data.model.Track
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.Locale

data class ImportedPlaylistResult(
    val playlist: KissaPlaylist,
    val resolvedLocalMatches: Int,
    val metadataOnlyLocalTracks: Int
)

/**
 * Serializes and imports portable playlists containing only track sources and metadata —
 * never audio binary files or private device file paths.
 */
object PlaylistShareCodec {

    private const val SCHEMA = "shabeki-playlist"
    private const val VERSION = 1
    private const val SHARE_DIR = "shared_playlists"

    fun encodePlaylist(
        playlist: KissaPlaylist,
        nowMs: Long = System.currentTimeMillis()
    ): String {
        val tracksArr = JSONArray().apply {
            playlist.tracks.forEach { t ->
                val obj = JSONObject().apply {
                    put("id", t.id)
                    put("title", t.title)
                    put("artist", t.artist)
                    put("album", t.album)
                    put("catalogNumber", t.catalogNumber)
                    put("sideCode", t.sideCode)
                    put("durationMs", t.durationMs)
                    put("sourceType", t.sourceType.name)
                    put("codecLabel", t.codecLabel)
                    put("formatShort", t.formatShort)
                    put("yearLabel", t.yearLabel)
                    put("ytmVideoId", t.ytmVideoId ?: "")
                    put("isLiveStream", t.isLiveStream)
                    // Share streamable/public source URIs only; strip private local paths/content URIs
                    val publicMediaUri = t.mediaUri.takeIf { isShareableRemoteUri(it) } ?: ""
                    val publicArtUri = t.artworkUri?.takeIf { isShareableRemoteUri(it) } ?: ""
                    put("mediaUri", publicMediaUri)
                    put("artworkUri", publicArtUri)
                }
                put(obj)
            }
        }
        return JSONObject().apply {
            put("schema", SCHEMA)
            put("version", VERSION)
            put("name", playlist.name)
            put("note", playlist.note)
            if (playlist.sourcePlatform.isNotBlank()) put("sourcePlatform", playlist.sourcePlatform)
            if (playlist.sourceUrl.isNotBlank()) put("sourceUrl", playlist.sourceUrl)
            if (playlist.lastSyncedAtMs > 0L) put("lastSyncedAtMs", playlist.lastSyncedAtMs)
            put("exportedAtMs", nowMs)
            put("tracks", tracksArr)
        }.toString(2)
    }

    fun decodePlaylist(
        rawJson: String,
        localLibrary: List<Track> = emptyList(),
        newPlaylistId: String = "pl_share_${System.currentTimeMillis()}",
        nowMs: Long = System.currentTimeMillis()
    ): Result<ImportedPlaylistResult> = runCatching {
        val root = JSONObject(rawJson)
        val schema = root.optString("schema")
        if (schema.isNotBlank() && schema != SCHEMA) {
            error("Not a Shabeki shared playlist file ($schema)")
        }
        val arr = root.optJSONArray("tracks") ?: error("Playlist file has no tracks list")
        val name = root.optString("name").trim().ifBlank { "Shared Playlist" }
        val note = root.optString("note").trim()

        val localIndex = localLibrary.associateBy {
            normalizeMatchKey(it.title, it.artist)
        }

        val parsedTracks = mutableListOf<Track>()
        var localMatches = 0
        var metadataOnlyLocals = 0

        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val title = o.optString("title").trim().ifBlank { continue }
            val artist = o.optString("artist").trim().ifBlank { "Unknown Artist" }
            val sourceType = SourceType.entries.firstOrNull { it.name == o.optString("sourceType") }
                ?: SourceType.YTM
            val mediaUri = o.optString("mediaUri").trim().takeIf { isShareableRemoteUri(it) }
            val ytmVideoId = o.optString("ytmVideoId").trim().ifBlank { null }

            if (sourceType == SourceType.LOCAL && mediaUri == null) {
                val matchedLocal = localIndex[normalizeMatchKey(title, artist)]
                if (matchedLocal != null) {
                    parsedTracks += matchedLocal
                    localMatches++
                } else {
                    parsedTracks += Track(
                        id = o.optString("id").ifBlank { "shared_local_${i}_${title.hashCode()}" },
                        title = title,
                        artist = artist,
                        album = o.optString("album"),
                        catalogNumber = o.optString("catalogNumber").ifBlank { "SH-IMP" },
                        sideCode = o.optString("sideCode").ifBlank { "A1" },
                        durationMs = o.optLong("durationMs", 0L),
                        sourceType = SourceType.LOCAL,
                        mediaUri = "",
                        codecLabel = o.optString("codecLabel").ifBlank { "LOCAL" },
                        formatShort = o.optString("formatShort").ifBlank { "REF" },
                        yearLabel = o.optString("yearLabel"),
                        linerNote = "Shared from a friend's list. Find the song on your phone, or search for it."
                    )
                    metadataOnlyLocals++
                }
            } else {
                val id = o.optString("id").ifBlank {
                    ytmVideoId?.let { "ytm_$it" } ?: "shared_${i}_${title.hashCode()}"
                }
                val fallbackUri = mediaUri
                    ?: ytmVideoId?.let { "https://music.youtube.com/watch?v=$it" }
                    ?: ""
                parsedTracks += Track(
                    id = id,
                    title = title,
                    artist = artist,
                    album = o.optString("album"),
                    catalogNumber = o.optString("catalogNumber").ifBlank { "SH-IMP" },
                    sideCode = o.optString("sideCode").ifBlank { "A1" },
                    durationMs = o.optLong("durationMs", 0L),
                    sourceType = sourceType,
                    mediaUri = fallbackUri,
                    artworkUri = o.optString("artworkUri").trim().takeIf { isShareableRemoteUri(it) },
                    codecLabel = o.optString("codecLabel").ifBlank { sourceType.badge },
                    formatShort = o.optString("formatShort").ifBlank { "AUDIO" },
                    yearLabel = o.optString("yearLabel"),
                    ytmVideoId = ytmVideoId,
                    isLiveStream = o.optBoolean("isLiveStream", false)
                )
            }
        }

        if (parsedTracks.isEmpty()) {
            error("No valid tracks found in shared playlist.")
        }

        ImportedPlaylistResult(
            playlist = KissaPlaylist(
                id = newPlaylistId,
                name = name,
                note = note,
                updatedAtMs = nowMs,
                tracks = parsedTracks,
                sourcePlatform = root.optString("sourcePlatform").trim().ifBlank { "json" },
                sourceUrl = root.optString("sourceUrl").trim(),
                lastSyncedAtMs = root.optLong("lastSyncedAtMs", 0L)
            ),
            resolvedLocalMatches = localMatches,
            metadataOnlyLocalTracks = metadataOnlyLocals
        )
    }

    suspend fun buildShareIntentAsync(context: Context, playlist: KissaPlaylist): Result<Intent> =
        withContext(Dispatchers.IO) { buildShareIntent(context, playlist) }

    fun encodePlaylistCsv(playlist: KissaPlaylist): String {
        val sb = StringBuilder()
        sb.appendLine("Track name,Artist name,Album,Duration (ms),Source,YouTube Video ID,Playlist name")
        playlist.tracks.forEach { t ->
            sb.append(csvEscape(t.title)).append(',')
                .append(csvEscape(t.artist)).append(',')
                .append(csvEscape(t.album)).append(',')
                .append(t.durationMs.coerceAtLeast(0L)).append(',')
                .append(csvEscape(t.sourceType.name)).append(',')
                .append(csvEscape(t.ytmVideoId.orEmpty())).append(',')
                .appendLine(csvEscape(playlist.name))
        }
        return sb.toString()
    }

    suspend fun buildExportCsvIntentAsync(context: Context, playlist: KissaPlaylist): Result<Intent> =
        withContext(Dispatchers.IO) { buildExportCsvIntent(context, playlist) }

    fun buildExportCsvIntent(context: Context, playlist: KissaPlaylist): Result<Intent> = runCatching {
        val dir = File(context.cacheDir, SHARE_DIR).apply { mkdirs() }
        val slug = playlist.name
            .lowercase(Locale.ROOT)
            .replace(Regex("[^a-z0-9]+"), "-")
            .trim('-')
            .ifBlank { "playlist" }
        val outFile = File(dir, "$slug.csv")
        outFile.writeText(encodePlaylistCsv(playlist), Charsets.UTF_8)

        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            outFile
        )
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/csv"
            putExtra(Intent.EXTRA_SUBJECT, "${playlist.name}.csv")
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        Intent.createChooser(intent, "Export playlist CSV").apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }

    private fun csvEscape(value: String): String {
        val needsQuote = value.contains(',') || value.contains('"') || value.contains('\n') || value.contains('\r')
        if (!needsQuote) return value
        return "\"${value.replace("\"", "\"\"")}\""
    }

    fun buildShareIntent(context: Context, playlist: KissaPlaylist): Result<Intent> = runCatching {
        val dir = File(context.cacheDir, SHARE_DIR).apply { mkdirs() }
        val slug = playlist.name
            .lowercase(Locale.ROOT)
            .replace(Regex("[^a-z0-9]+"), "-")
            .trim('-')
            .ifBlank { "playlist" }
        val outFile = File(dir, "$slug.shabeki-playlist.json")
        outFile.writeText(encodePlaylist(playlist), Charsets.UTF_8)

        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            outFile
        )
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "application/json"
            putExtra(Intent.EXTRA_SUBJECT, "Shabeki Playlist: ${playlist.name}")
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(
                Intent.EXTRA_TEXT,
                "Import '${playlist.name}' (${playlist.tracks.size} songs) in Shabeki. Go to Library, Playlists, then Import."
            )
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        Intent.createChooser(intent, "Share playlist").apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }

    private fun isShareableRemoteUri(raw: String): Boolean {
        val clean = raw.trim()
        val lower = clean.lowercase(Locale.ROOT)
        if (!lower.startsWith("https://") && !lower.startsWith("http://")) return false
        return !NavidromeProvider.containsSubsonicAuthParams(clean)
    }

    private fun normalizeMatchKey(title: String, artist: String): String =
        "${title.trim().lowercase(Locale.ROOT)}::${artist.trim().lowercase(Locale.ROOT)}"
}
