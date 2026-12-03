package com.kissa.player.data

import com.kissa.player.data.db.BookHighlightEntity
import com.kissa.player.data.db.FavoriteTrackEntity
import com.kissa.player.data.db.ListeningLogEntity
import com.kissa.player.data.db.PlaylistEntity
import com.kissa.player.data.db.PlaylistTrackEntity
import com.kissa.player.data.db.SavedHiResTrackEntity
import com.kissa.player.data.db.SavedYtmTrackEntity
import org.json.JSONArray
import org.json.JSONObject

data class ShabekiBackupPayload(
    val playlists: List<PlaylistEntity>,
    val playlistTracks: List<PlaylistTrackEntity>,
    val favorites: List<FavoriteTrackEntity>,
    val savedYtmTracks: List<SavedYtmTrackEntity>,
    val listeningLogs: List<ListeningLogEntity>,
    val savedHiResTracks: List<SavedHiResTrackEntity> = emptyList(),
    val bookHighlights: List<BookHighlightEntity> = emptyList(),
    val tastePreferences: Set<String> = emptySet(),
    val notRecommendedIds: Set<String> = emptySet()
)

data class BackupRestoreSummary(
    val playlistsRestored: Int,
    val playlistTracksRestored: Int,
    val favoritesRestored: Int,
    val savedYtmRestored: Int,
    val logsRestored: Int,
    val highlightsRestored: Int = 0
)

/**
 * Versioned JSON encoder/decoder for exporting and restoring Shabeki playlists, favorites,
 * saved YT Music crate entries, studio listening logs, and book highlights/notes across installs.
 */
object ShabekiBackupCodec {

    private const val FORMAT_VERSION = 2

    fun encode(payload: ShabekiBackupPayload, nowMs: Long = System.currentTimeMillis()): String {
        val tracksByPlaylist = payload.playlistTracks.groupBy { it.playlistId }
        val playlistsArr = JSONArray().apply {
            payload.playlists.forEach { pl ->
                val obj = JSONObject().apply {
                    put("id", pl.id)
                    put("name", pl.name)
                    put("note", pl.note)
                    put("createdAtMs", pl.createdAtMs)
                    put("updatedAtMs", pl.updatedAtMs)
                    put("tracks", JSONArray().apply {
                        (tracksByPlaylist[pl.id] ?: emptyList())
                            .sortedWith(compareBy({ it.positionIndex }, { it.addedAtMs }))
                            .forEach { t ->
                                put(JSONObject().apply {
                                    put("trackId", t.trackId)
                                    put("title", t.title)
                                    put("artist", t.artist)
                                    put("album", t.album)
                                    put("catalogNumber", t.catalogNumber)
                                    put("sideCode", t.sideCode)
                                    put("durationMs", t.durationMs)
                                    put("sourceType", t.sourceType)
                                    put("mediaUri", com.kissa.player.data.source.NavidromeProvider.sanitizeSubsonicMediaUri(t.mediaUri))
                                    putOpt("artworkUri", com.kissa.player.data.source.NavidromeProvider.sanitizeSubsonicArtUri(t.artworkUri))
                                    putOpt("localCoverRes", t.localCoverRes)
                                    putOpt("albumId", t.albumId)
                                    put("folderName", t.folderName)
                                    put("codecLabel", t.codecLabel)
                                    putOpt("ytmVideoId", t.ytmVideoId)
                                    put("positionIndex", t.positionIndex)
                                    put("addedAtMs", t.addedAtMs)
                                })
                            }
                    })
                }
                put(obj)
            }
        }

        val favoritesArr = JSONArray().apply {
            payload.favorites.forEach { fav ->
                put(JSONObject().apply {
                    put("trackId", fav.trackId)
                    put("favoritedAtMs", fav.favoritedAtMs)
                })
            }
        }

        val savedYtmArr = JSONArray().apply {
            payload.savedYtmTracks.forEach { row ->
                put(JSONObject().apply {
                    put("id", row.id)
                    put("title", row.title)
                    put("artist", row.artist)
                    put("album", row.album)
                    put("catalogNumber", row.catalogNumber)
                    put("sideCode", row.sideCode)
                    put("durationMs", row.durationMs)
                    putOpt("artworkUri", row.artworkUri)
                    put("videoId", row.videoId)
                    put("addedAtMs", row.addedAtMs)
                })
            }
        }

        val logsArr = JSONArray().apply {
            payload.listeningLogs.forEach { log ->
                put(JSONObject().apply {
                    put("trackId", log.trackId)
                    put("title", log.title)
                    put("artist", log.artist)
                    put("album", log.album)
                    put("catalogNumber", log.catalogNumber)
                    put("sourceType", log.sourceType)
                    put("codecLabel", log.codecLabel)
                    put("playedAtMs", log.playedAtMs)
                    put("durationPlayedMs", log.durationPlayedMs)
                    put("note", log.note)
                })
            }
        }

        val savedHiResArr = JSONArray().apply {
            payload.savedHiResTracks.forEach { row ->
                put(JSONObject().apply {
                    put("id", row.id)
                    put("title", row.title)
                    put("artist", row.artist)
                    put("album", row.album)
                    put("catalogNumber", row.catalogNumber)
                    put("sideCode", row.sideCode)
                    put("durationMs", row.durationMs)
                    put("mediaUri", row.mediaUri)
                    putOpt("artworkUri", row.artworkUri)
                    put("codecLabel", row.codecLabel)
                    put("yearLabel", row.yearLabel)
                    put("linerNote", row.linerNote)
                    put("addedAtMs", row.addedAtMs)
                })
            }
        }

        val highlightsArr = JSONArray().apply {
            payload.bookHighlights.forEach { hl ->
                put(JSONObject().apply {
                    put("bookId", hl.bookId)
                    put("chapterIndex", hl.chapterIndex)
                    put("itemIndex", hl.itemIndex)
                    put("startChar", hl.startChar)
                    put("endChar", hl.endChar)
                    put("endItemIndex", hl.endItemIndex)
                    put("colorId", hl.colorId)
                    put("selectedText", hl.selectedText)
                    put("note", hl.note)
                    put("chapterTitle", hl.chapterTitle)
                    put("createdAtMs", hl.createdAtMs)
                    put("updatedAtMs", hl.updatedAtMs)
                })
            }
        }

        val tastesArr = JSONArray().apply {
            payload.tastePreferences.forEach { put(it) }
        }
        val blockedArr = JSONArray().apply {
            payload.notRecommendedIds.forEach { put(it) }
        }

        return JSONObject().apply {
            put("app", "Shabeki")
            put("version", FORMAT_VERSION)
            put("exportedAtMs", nowMs)
            put("playlists", playlistsArr)
            put("favorites", favoritesArr)
            put("savedYtmTracks", savedYtmArr)
            put("savedHiResTracks", savedHiResArr)
            put("listeningLogs", logsArr)
            put("bookHighlights", highlightsArr)
            if (tastesArr.length() > 0) {
                put("tastePreferences", tastesArr)
            }
            if (blockedArr.length() > 0) {
                put("notRecommendedIds", blockedArr)
            }
        }.toString(2)
    }

    fun decode(rawJson: String): ShabekiBackupPayload {
        val root = JSONObject(rawJson)
        val version = root.optInt("version", 0)
        require(version in 1..FORMAT_VERSION) { "Unsupported backup version: $version" }

        val playlists = mutableListOf<PlaylistEntity>()
        val playlistTracks = mutableListOf<PlaylistTrackEntity>()
        val plArray = root.optJSONArray("playlists") ?: JSONArray()
        for (i in 0 until plArray.length()) {
            val obj = plArray.optJSONObject(i) ?: continue
            val plId = obj.optString("id").takeIf { it.isNotBlank() } ?: continue
            playlists += PlaylistEntity(
                id = plId,
                name = obj.optString("name", "Untitled Tape").ifBlank { "Untitled Tape" },
                note = obj.optString("note", ""),
                createdAtMs = obj.optLong("createdAtMs", System.currentTimeMillis()),
                updatedAtMs = obj.optLong("updatedAtMs", System.currentTimeMillis())
            )
            val tracksArr = obj.optJSONArray("tracks") ?: JSONArray()
            for (j in 0 until tracksArr.length()) {
                val t = tracksArr.optJSONObject(j) ?: continue
                val trackId = t.optString("trackId").takeIf { it.isNotBlank() } ?: continue
                playlistTracks += PlaylistTrackEntity(
                    playlistId = plId,
                    trackId = trackId,
                    title = t.optString("title", "Untitled"),
                    artist = t.optString("artist", "Unknown Artist"),
                    album = t.optString("album", ""),
                    catalogNumber = t.optString("catalogNumber", ""),
                    sideCode = t.optString("sideCode", ""),
                    durationMs = t.optLong("durationMs", 0L),
                    sourceType = t.optString("sourceType", "YTM"),
                    mediaUri = t.optString("mediaUri", ""),
                    artworkUri = t.optNullableString("artworkUri"),
                    localCoverRes = t.optNullableString("localCoverRes"),
                    albumId = if (t.has("albumId") && !t.isNull("albumId")) t.optLong("albumId") else null,
                    folderName = t.optString("folderName", ""),
                    codecLabel = t.optString("codecLabel", ""),
                    ytmVideoId = t.optNullableString("ytmVideoId"),
                    positionIndex = t.optInt("positionIndex", j),
                    addedAtMs = t.optLong("addedAtMs", System.currentTimeMillis())
                )
            }
        }

        val favorites = mutableListOf<FavoriteTrackEntity>()
        val favArray = root.optJSONArray("favorites") ?: JSONArray()
        for (i in 0 until favArray.length()) {
            val obj = favArray.optJSONObject(i) ?: continue
            val trackId = obj.optString("trackId").takeIf { it.isNotBlank() } ?: continue
            favorites += FavoriteTrackEntity(
                trackId = trackId,
                favoritedAtMs = obj.optLong("favoritedAtMs", System.currentTimeMillis())
            )
        }

        val savedYtm = mutableListOf<SavedYtmTrackEntity>()
        val ytmArray = root.optJSONArray("savedYtmTracks") ?: JSONArray()
        for (i in 0 until ytmArray.length()) {
            val obj = ytmArray.optJSONObject(i) ?: continue
            val id = obj.optString("id").takeIf { it.isNotBlank() } ?: continue
            val vid = obj.optString("videoId").takeIf { it.isNotBlank() } ?: continue
            savedYtm += SavedYtmTrackEntity(
                id = id,
                title = obj.optString("title", vid),
                artist = obj.optString("artist", "Unknown Artist"),
                album = obj.optString("album", ""),
                catalogNumber = obj.optString("catalogNumber", ""),
                sideCode = obj.optString("sideCode", ""),
                durationMs = obj.optLong("durationMs", 0L),
                artworkUri = obj.optNullableString("artworkUri"),
                videoId = vid,
                addedAtMs = obj.optLong("addedAtMs", System.currentTimeMillis())
            )
        }

        val logs = mutableListOf<ListeningLogEntity>()
        val logArray = root.optJSONArray("listeningLogs") ?: JSONArray()
        for (i in 0 until logArray.length()) {
            val obj = logArray.optJSONObject(i) ?: continue
            val trackId = obj.optString("trackId").takeIf { it.isNotBlank() } ?: continue
            logs += ListeningLogEntity(
                id = 0L,
                trackId = trackId,
                title = obj.optString("title", ""),
                artist = obj.optString("artist", ""),
                album = obj.optString("album", ""),
                catalogNumber = obj.optString("catalogNumber", ""),
                sourceType = obj.optString("sourceType", "YTM"),
                codecLabel = obj.optString("codecLabel", ""),
                playedAtMs = obj.optLong("playedAtMs", 0L),
                durationPlayedMs = obj.optLong("durationPlayedMs", 0L),
                note = obj.optString("note", "")
            )
        }

        val savedHiRes = mutableListOf<SavedHiResTrackEntity>()
        val hiResArray = root.optJSONArray("savedHiResTracks") ?: JSONArray()
        for (i in 0 until hiResArray.length()) {
            val obj = hiResArray.optJSONObject(i) ?: continue
            val id = obj.optString("id").takeIf { it.isNotBlank() } ?: continue
            val mediaUri = obj.optString("mediaUri").takeIf { it.isNotBlank() } ?: continue
            savedHiRes += SavedHiResTrackEntity(
                id = id,
                title = obj.optString("title", "Archive Track"),
                artist = obj.optString("artist", "Archive Artist"),
                album = obj.optString("album", ""),
                catalogNumber = obj.optString("catalogNumber", ""),
                sideCode = obj.optString("sideCode", "H1"),
                durationMs = obj.optLong("durationMs", 0L),
                mediaUri = mediaUri,
                artworkUri = obj.optNullableString("artworkUri"),
                codecLabel = obj.optString("codecLabel", "24-BIT FLAC"),
                yearLabel = obj.optString("yearLabel", ""),
                linerNote = obj.optString("linerNote", ""),
                addedAtMs = obj.optLong("addedAtMs", System.currentTimeMillis())
            )
        }

        val highlights = mutableListOf<BookHighlightEntity>()
        val hlArray = root.optJSONArray("bookHighlights") ?: JSONArray()
        for (i in 0 until hlArray.length()) {
            val obj = hlArray.optJSONObject(i) ?: continue
            val bookId = obj.optString("bookId").takeIf { it.isNotBlank() } ?: continue
            val selectedText = obj.optString("selectedText").takeIf { it.isNotBlank() } ?: continue
            val itemIdx = obj.optInt("itemIndex", 0)
            highlights += BookHighlightEntity(
                id = 0L,
                bookId = bookId,
                chapterIndex = obj.optInt("chapterIndex", 0),
                itemIndex = itemIdx,
                startChar = obj.optInt("startChar", 0),
                endChar = obj.optInt("endChar", selectedText.length),
                endItemIndex = obj.optInt("endItemIndex", itemIdx),
                colorId = obj.optString("colorId", "YELLOW"),
                selectedText = selectedText,
                note = obj.optString("note", ""),
                chapterTitle = obj.optString("chapterTitle", ""),
                createdAtMs = obj.optLong("createdAtMs", System.currentTimeMillis()),
                updatedAtMs = obj.optLong("updatedAtMs", System.currentTimeMillis())
            )
        }

        val tastePreferences = LinkedHashSet<String>()
        val tastesArray = root.optJSONArray("tastePreferences")
        if (tastesArray != null) {
            for (i in 0 until tastesArray.length()) {
                val id = tastesArray.optString(i).trim()
                if (id.isNotBlank()) tastePreferences += id
            }
        }

        val notRecommendedIds = LinkedHashSet<String>()
        val blockedArray = root.optJSONArray("notRecommendedIds")
        if (blockedArray != null) {
            for (i in 0 until blockedArray.length()) {
                val id = blockedArray.optString(i).trim()
                if (id.isNotBlank()) notRecommendedIds += id
            }
        }

        return ShabekiBackupPayload(
            playlists = playlists,
            playlistTracks = playlistTracks,
            favorites = favorites,
            savedYtmTracks = savedYtm,
            listeningLogs = logs,
            savedHiResTracks = savedHiRes,
            bookHighlights = highlights,
            tastePreferences = tastePreferences,
            notRecommendedIds = notRecommendedIds
        )
    }

    private fun JSONObject.optNullableString(key: String): String? {
        if (!has(key) || isNull(key)) return null
        return optString(key).takeIf { it.isNotEmpty() }
    }
}
