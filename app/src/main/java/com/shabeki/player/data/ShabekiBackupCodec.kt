package com.shabeki.player.data

import com.shabeki.player.data.db.BookHighlightEntity
import com.shabeki.player.data.db.BookShelfEntity
import com.shabeki.player.data.db.BookShelfItemEntity
import com.shabeki.player.data.db.FavoriteTrackEntity
import com.shabeki.player.data.db.ListeningLogEntity
import com.shabeki.player.data.db.PlaylistEntity
import com.shabeki.player.data.db.PlaylistTrackEntity
import com.shabeki.player.data.db.SavedHiResTrackEntity
import com.shabeki.player.data.db.SavedYtmTrackEntity
import com.shabeki.player.data.model.AcousticsBackupSnapshot
import com.shabeki.player.data.model.AudioGearProfile
import com.shabeki.player.data.model.CrossfeedConfig
import com.shabeki.player.data.model.EightDRotationConfig
import com.shabeki.player.data.model.Surround3DConfig
import com.shabeki.player.data.model.Surround3DOutputMode
import com.shabeki.player.data.model.Surround3DPreset
import com.shabeki.player.data.model.Surround3DRoomSize
import com.shabeki.player.data.model.Surround3DSpeakerSpan
import com.shabeki.player.data.model.EqFilterType
import com.shabeki.player.data.model.ListenerPassTheme
import com.shabeki.player.data.model.ListenerProfile
import com.shabeki.player.data.model.MonoBassConfig
import com.shabeki.player.data.model.ParametricEqBand
import com.shabeki.player.data.model.ParametricEqConfig
import com.shabeki.player.data.model.ReplayGainMode
import com.shabeki.player.data.model.Stage3DConfig
import com.shabeki.player.data.model.Stage3DPreset
import com.shabeki.player.data.model.Stage3DWallMaterial
import com.shabeki.player.data.model.TapeWarmthConfig
import com.shabeki.player.data.model.VoiceClarityConfig
import com.shabeki.player.data.model.WarmthMode
import com.shabeki.player.data.model.normalizeEqPresetName
import com.shabeki.player.data.source.NavidromeProvider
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
    val notRecommendedIds: Set<String> = emptySet(),
    val listenerProfile: ListenerProfile? = null,
    val audioGearProfiles: List<AudioGearProfile> = emptyList(),
    val acousticsSnapshot: AcousticsBackupSnapshot? = null,
    val bookShelves: List<BookShelfEntity> = emptyList(),
    val bookShelfItems: List<BookShelfItemEntity> = emptyList()
)

data class BackupRestoreSummary(
    val playlistsRestored: Int,
    val playlistTracksRestored: Int,
    val favoritesRestored: Int,
    val savedYtmRestored: Int,
    val logsRestored: Int,
    val highlightsRestored: Int = 0,
    val gearProfilesRestored: Int = 0,
    val listenerProfileRestored: Boolean = false,
    val acousticsRestored: Boolean = false,
    val bookShelvesRestored: Int = 0
)

/**
 * Versioned JSON encoder/decoder for exporting and restoring Shabeki playlists, favorites,
 * saved YT Music crate entries, studio listening logs, book highlights/notes, custom book
 * shelves, listener pass profile, audio gear profiles, and acoustics snapshots across installs.
 */
object ShabekiBackupCodec {

    const val FORMAT_VERSION = 4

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
                    if (pl.sourcePlatform.isNotBlank()) put("sourcePlatform", pl.sourcePlatform)
                    if (pl.sourceUrl.isNotBlank()) put("sourceUrl", pl.sourceUrl)
                    if (pl.importBatchId.isNotBlank()) put("importBatchId", pl.importBatchId)
                    if (pl.lastSyncedAtMs > 0L) put("lastSyncedAtMs", pl.lastSyncedAtMs)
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
                                    put("mediaUri", com.shabeki.player.data.source.NavidromeProvider.sanitizeSubsonicMediaUri(t.mediaUri))
                                    putOpt("artworkUri", com.shabeki.player.data.source.NavidromeProvider.sanitizeSubsonicArtUri(t.artworkUri))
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

        val itemsByShelf = payload.bookShelfItems.groupBy { it.shelfId }
        val bookShelvesArr = JSONArray().apply {
            payload.bookShelves.forEach { shelf ->
                put(JSONObject().apply {
                    put("id", shelf.id)
                    put("name", shelf.name)
                    put("note", shelf.note)
                    put("createdAtMs", shelf.createdAtMs)
                    put("updatedAtMs", shelf.updatedAtMs)
                    put("items", JSONArray().apply {
                        (itemsByShelf[shelf.id] ?: emptyList())
                            .sortedWith(compareBy({ it.positionIndex }, { it.addedAtMs }))
                            .forEach { item ->
                                put(JSONObject().apply {
                                    put("bookId", item.bookId)
                                    put("title", item.title)
                                    put("author", item.author)
                                    put("mediaType", item.mediaType)
                                    putOpt("coverUri", item.coverUri)
                                    put("yearLabel", item.yearLabel)
                                    put("language", item.language)
                                    put("sourceFormat", item.sourceFormat)
                                    putOpt("archiveId", item.archiveId)
                                    putOpt("downloadUrl", item.downloadUrl)
                                    put("positionIndex", item.positionIndex)
                                    put("addedAtMs", item.addedAtMs)
                                })
                            }
                    })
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
            put("bookShelves", bookShelvesArr)
            if (tastesArr.length() > 0) {
                put("tastePreferences", tastesArr)
            }
            if (blockedArr.length() > 0) {
                put("notRecommendedIds", blockedArr)
            }
            payload.listenerProfile?.let { profile ->
                put("listenerProfile", encodeListenerProfile(profile))
            }
            if (payload.audioGearProfiles.isNotEmpty()) {
                put("audioGearProfiles", encodeAudioGearProfiles(payload.audioGearProfiles))
            }
            payload.acousticsSnapshot?.let { snapshot ->
                put("acoustics", encodeAcousticsSnapshot(snapshot))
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
                name = obj.optString("name", "Untitled").ifBlank { "Untitled" },
                note = obj.optString("note", ""),
                createdAtMs = obj.optLong("createdAtMs", System.currentTimeMillis()),
                updatedAtMs = obj.optLong("updatedAtMs", System.currentTimeMillis()),
                sourcePlatform = obj.optString("sourcePlatform", ""),
                sourceUrl = obj.optString("sourceUrl", ""),
                importBatchId = obj.optString("importBatchId", ""),
                lastSyncedAtMs = obj.optLong("lastSyncedAtMs", 0L)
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

        val bookShelves = mutableListOf<BookShelfEntity>()
        val bookShelfItems = mutableListOf<BookShelfItemEntity>()
        val shelvesArray = root.optJSONArray("bookShelves") ?: JSONArray()
        for (i in 0 until shelvesArray.length()) {
            val obj = shelvesArray.optJSONObject(i) ?: continue
            val shelfId = obj.optString("id").takeIf { it.isNotBlank() } ?: continue
            bookShelves += BookShelfEntity(
                id = shelfId,
                name = obj.optString("name", "Untitled").ifBlank { "Untitled" },
                note = obj.optString("note", ""),
                createdAtMs = obj.optLong("createdAtMs", System.currentTimeMillis()),
                updatedAtMs = obj.optLong("updatedAtMs", System.currentTimeMillis())
            )
            val itemsArr = obj.optJSONArray("items") ?: JSONArray()
            var nextPos = 0
            for (j in 0 until itemsArr.length()) {
                val item = itemsArr.optJSONObject(j) ?: continue
                val bookId = item.optString("bookId").takeIf { it.isNotBlank() } ?: continue
                val pos = item.optInt("positionIndex", nextPos++)
                bookShelfItems += BookShelfItemEntity(
                    shelfId = shelfId,
                    bookId = bookId,
                    title = item.optString("title", "Untitled"),
                    author = item.optString("author", "Unknown author"),
                    mediaType = item.optString("mediaType", "EBOOK"),
                    coverUri = item.optNullableString("coverUri"),
                    yearLabel = item.optString("yearLabel", ""),
                    language = item.optString("language", ""),
                    sourceFormat = item.optString("sourceFormat", ""),
                    archiveId = item.optNullableString("archiveId"),
                    downloadUrl = item.optNullableString("downloadUrl"),
                    positionIndex = pos,
                    addedAtMs = item.optLong("addedAtMs", System.currentTimeMillis())
                )
            }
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

        val listenerProfile = decodeListenerProfile(root.optJSONObject("listenerProfile"))
        val audioGearProfiles = decodeAudioGearProfiles(root.optJSONArray("audioGearProfiles"))
        val acousticsSnapshot = decodeAcousticsSnapshot(root.optJSONObject("acoustics"))

        return ShabekiBackupPayload(
            playlists = playlists,
            playlistTracks = playlistTracks,
            favorites = favorites,
            savedYtmTracks = savedYtm,
            listeningLogs = logs,
            savedHiResTracks = savedHiRes,
            bookHighlights = highlights,
            tastePreferences = tastePreferences,
            notRecommendedIds = notRecommendedIds,
            listenerProfile = listenerProfile,
            audioGearProfiles = audioGearProfiles,
            acousticsSnapshot = acousticsSnapshot,
            bookShelves = bookShelves,
            bookShelfItems = bookShelfItems
        )
    }

    internal fun encodeListenerProfile(profile: ListenerProfile): JSONObject = JSONObject().apply {
        put("displayName", profile.displayName)
        put("handle", profile.handle)
        put("tagline", profile.tagline)
        put("signatureGear", profile.signatureGear)
        val safeAvatar = profile.avatarUri?.takeIf {
            it.isNotBlank() && !NavidromeProvider.containsSubsonicAuthParams(it)
        }
        putOpt("avatarUri", safeAvatar)
        put("passSerial", profile.passSerial)
        put("passTheme", profile.passTheme.name)
        put("guestModePauseHistory", profile.guestModePauseHistory)
        put("memberSinceMs", profile.memberSinceMs)
        put("updatedAtMs", profile.updatedAtMs)
    }

    internal fun decodeListenerProfile(obj: JSONObject?): ListenerProfile? {
        if (obj == null) return null
        val defaults = ListenerProfile()
        val theme = ListenerPassTheme.entries.firstOrNull { it.name == obj.optString("passTheme") }
            ?: defaults.passTheme
        return ListenerProfile(
            displayName = obj.optString("displayName", defaults.displayName).ifBlank { defaults.displayName },
            handle = obj.optString("handle", ""),
            tagline = obj.optString("tagline", ""),
            signatureGear = obj.optString("signatureGear", ""),
            avatarUri = obj.optNullableString("avatarUri")?.takeIf {
                !NavidromeProvider.containsSubsonicAuthParams(it)
            },
            passSerial = obj.optString("passSerial", defaults.passSerial).ifBlank { defaults.passSerial },
            passTheme = theme,
            guestModePauseHistory = obj.optBoolean("guestModePauseHistory", false),
            memberSinceMs = obj.optLong("memberSinceMs", 0L),
            updatedAtMs = obj.optLong("updatedAtMs", 0L)
        )
    }

    internal fun encodeAudioGearProfiles(profiles: List<AudioGearProfile>): JSONArray = JSONArray().apply {
        profiles.forEach { put(encodeAudioGearProfile(it)) }
    }

    internal fun decodeAudioGearProfiles(arr: JSONArray?): List<AudioGearProfile> {
        if (arr == null) return emptyList()
        return buildList {
            for (i in 0 until arr.length()) {
                decodeAudioGearProfile(arr.optJSONObject(i))?.let(::add)
            }
        }
    }

    internal fun encodeAudioGearProfile(profile: AudioGearProfile): JSONObject = JSONObject().apply {
        put("id", profile.id)
        put("name", profile.name)
        putOpt("outputDeviceType", profile.outputDeviceType)
        put("autoApplyOnConnect", profile.autoApplyOnConnect)
        put("updatedAtMs", profile.updatedAtMs)
        putCommonDspFields(
            eqEnabled = profile.eqEnabled,
            presetName = profile.presetName,
            bandLevelsMb = profile.bandLevelsMb,
            bassBoostStrength = profile.bassBoostStrength,
            parametricEq = profile.parametricEq,
            autoEqName = profile.autoEqName,
            crossfeed = profile.crossfeed,
            voiceClarity = profile.voiceClarity,
            stage3D = profile.stage3D,
            monoBass = profile.monoBass,
            tapeWarmth = profile.tapeWarmth,
            eightD = profile.eightD,
            surround3D = profile.surround3D,
            loudnessBoostDb = profile.loudnessBoostDb,
            replayGainMode = profile.replayGainMode,
            vinylCrackleEnabled = profile.vinylCrackleEnabled,
            vinylCrackleVolume = profile.vinylCrackleVolume
        )
    }

    internal fun decodeAudioGearProfile(obj: JSONObject?): AudioGearProfile? {
        if (obj == null) return null
        val id = obj.optString("id").trim().takeIf { it.isNotEmpty() } ?: return null
        val name = obj.optString("name").trim().ifBlank { "Custom Gear" }
        val common = obj.readCommonDspFields()
        return AudioGearProfile(
            id = id,
            name = name,
            outputDeviceType = obj.optNullableString("outputDeviceType"),
            autoApplyOnConnect = obj.optBoolean("autoApplyOnConnect", false),
            eqEnabled = common.eqEnabled,
            presetName = common.presetName,
            bandLevelsMb = common.bandLevelsMb,
            bassBoostStrength = common.bassBoostStrength,
            parametricEq = common.parametricEq,
            autoEqName = common.autoEqName,
            crossfeed = common.crossfeed,
            voiceClarity = common.voiceClarity,
            stage3D = common.stage3D,
            monoBass = common.monoBass,
            tapeWarmth = common.tapeWarmth,
            eightD = common.eightD,
            surround3D = common.surround3D,
            loudnessBoostDb = common.loudnessBoostDb,
            replayGainMode = common.replayGainMode,
            vinylCrackleEnabled = common.vinylCrackleEnabled,
            vinylCrackleVolume = common.vinylCrackleVolume,
            updatedAtMs = obj.optLong("updatedAtMs", 0L)
        )
    }

    internal fun encodeAcousticsSnapshot(snapshot: AcousticsBackupSnapshot): JSONObject = JSONObject().apply {
        putFiniteDouble("speedMultiplier", snapshot.speedMultiplier.toDouble(), 1.0)
        putFiniteDouble("pitchMultiplier", snapshot.pitchMultiplier.toDouble(), 1.0)
        put("usbBitPerfectRequested", snapshot.usbBitPerfectRequested)
        putOpt("activeGearProfileId", snapshot.activeGearProfileId)
        putCommonDspFields(
            eqEnabled = snapshot.eqEnabled,
            presetName = snapshot.presetName,
            bandLevelsMb = snapshot.bandLevelsMb,
            bassBoostStrength = snapshot.bassBoostStrength,
            parametricEq = snapshot.parametricEq,
            autoEqName = snapshot.autoEqName,
            crossfeed = snapshot.crossfeed,
            voiceClarity = snapshot.voiceClarity,
            stage3D = snapshot.stage3D,
            monoBass = snapshot.monoBass,
            tapeWarmth = snapshot.tapeWarmth,
            eightD = snapshot.eightD,
            surround3D = snapshot.surround3D,
            loudnessBoostDb = snapshot.loudnessBoostDb,
            replayGainMode = snapshot.replayGainMode,
            vinylCrackleEnabled = snapshot.vinylCrackleEnabled,
            vinylCrackleVolume = snapshot.vinylCrackleVolume
        )
    }

    internal fun decodeAcousticsSnapshot(obj: JSONObject?): AcousticsBackupSnapshot? {
        if (obj == null) return null
        val common = obj.readCommonDspFields()
        return AcousticsBackupSnapshot(
            eqEnabled = common.eqEnabled,
            presetName = common.presetName,
            bandLevelsMb = common.bandLevelsMb,
            bassBoostStrength = common.bassBoostStrength,
            speedMultiplier = obj.optFiniteFloat("speedMultiplier", 1.0f).coerceIn(0.75f, 1.45f),
            pitchMultiplier = obj.optFiniteFloat("pitchMultiplier", 1.0f).coerceIn(0.75f, 1.45f),
            usbBitPerfectRequested = obj.optBoolean("usbBitPerfectRequested", false),
            replayGainMode = common.replayGainMode,
            vinylCrackleEnabled = common.vinylCrackleEnabled,
            vinylCrackleVolume = common.vinylCrackleVolume,
            parametricEq = common.parametricEq,
            autoEqName = common.autoEqName,
            crossfeed = common.crossfeed,
            voiceClarity = common.voiceClarity,
            stage3D = common.stage3D,
            monoBass = common.monoBass,
            tapeWarmth = common.tapeWarmth,
            eightD = common.eightD,
            surround3D = common.surround3D,
            loudnessBoostDb = common.loudnessBoostDb,
            activeGearProfileId = obj.optNullableString("activeGearProfileId")
        )
    }

    private data class CommonDspFields(
        val eqEnabled: Boolean,
        val presetName: String,
        val bandLevelsMb: List<Int>,
        val bassBoostStrength: Int,
        val parametricEq: ParametricEqConfig,
        val autoEqName: String?,
        val crossfeed: CrossfeedConfig,
        val voiceClarity: VoiceClarityConfig,
        val stage3D: Stage3DConfig,
        val monoBass: MonoBassConfig,
        val tapeWarmth: TapeWarmthConfig,
        val eightD: EightDRotationConfig,
        val surround3D: Surround3DConfig,
        val loudnessBoostDb: Float,
        val replayGainMode: ReplayGainMode,
        val vinylCrackleEnabled: Boolean,
        val vinylCrackleVolume: Float
    )

    private fun JSONObject.putCommonDspFields(
        eqEnabled: Boolean,
        presetName: String,
        bandLevelsMb: List<Int>,
        bassBoostStrength: Int,
        parametricEq: ParametricEqConfig,
        autoEqName: String?,
        crossfeed: CrossfeedConfig,
        voiceClarity: VoiceClarityConfig,
        stage3D: Stage3DConfig,
        monoBass: MonoBassConfig,
        tapeWarmth: TapeWarmthConfig,
        eightD: EightDRotationConfig,
        surround3D: Surround3DConfig,
        loudnessBoostDb: Float,
        replayGainMode: ReplayGainMode,
        vinylCrackleEnabled: Boolean,
        vinylCrackleVolume: Float
    ) {
        put("eqEnabled", eqEnabled)
        put("presetName", presetName)
        put("bandLevelsMb", JSONArray().apply { bandLevelsMb.forEach { put(it) } })
        put("bassBoostStrength", bassBoostStrength)
        put("parametricEq", JSONObject().apply {
            putFiniteDouble("preampDb", parametricEq.preampDb.toDouble(), 0.0)
            put("bands", JSONArray().apply {
                parametricEq.bands.forEach { b ->
                    put(JSONObject().apply {
                        putFiniteDouble("frequencyHz", b.frequencyHz.toDouble(), 1000.0)
                        putFiniteDouble("gainDb", b.gainDb.toDouble(), 0.0)
                        putFiniteDouble("q", b.q.toDouble(), 1.41)
                        put("filterType", b.filterType.name)
                        put("enabled", b.enabled)
                    })
                }
            })
        })
        putOpt("autoEqName", autoEqName)
        put("crossfeed", JSONObject().apply {
            put("enabled", crossfeed.enabled)
            putFiniteDouble("strength", crossfeed.strength.toDouble(), 0.45)
            putFiniteDouble("cutoffHz", crossfeed.cutoffHz.toDouble(), 700.0)
        })
        put("voiceClarity", JSONObject().apply {
            put("enabled", voiceClarity.enabled)
            put("autoForAudiobooks", voiceClarity.autoForAudiobooks)
            putFiniteDouble("amount", voiceClarity.amount.toDouble(), 0.60)
        })
        put("stage3D", JSONObject().apply {
            put("enabled", stage3D.enabled)
            put("preset", stage3D.preset.name)
            putFiniteDouble("azimuthDeg", stage3D.azimuthDeg.toDouble(), 0.0)
            putFiniteDouble("elevationDeg", stage3D.elevationDeg.toDouble(), 0.0)
            putFiniteDouble("width", stage3D.width.toDouble(), 0.65)
            putFiniteDouble("depth", stage3D.depth.toDouble(), 0.45)
            putFiniteDouble("roomSize", stage3D.roomSize.toDouble(), 0.42)
            putFiniteDouble("roomAmount", stage3D.roomAmount.toDouble(), 0.22)
            put("wallMaterial", stage3D.wallMaterial.name)
            put("speakerSafe", stage3D.speakerSafe)
        })
        put("monoBass", JSONObject().apply {
            put("enabled", monoBass.enabled)
            putFiniteDouble("cutoffHz", monoBass.cutoffHz.toDouble(), 100.0)
        })
        put("tapeWarmth", JSONObject().apply {
            put("enabled", tapeWarmth.enabled)
            putFiniteDouble("amount", tapeWarmth.amount.toDouble(), 0.35)
            put("mode", tapeWarmth.mode.name)
            put("oversample2x", tapeWarmth.oversample2x)
        })
        put("eightD", JSONObject().apply {
            put("enabled", eightD.enabled)
            putFiniteDouble("rateHz", eightD.rateHz.toDouble(), 0.18)
            putFiniteDouble("depth", eightD.depth.toDouble(), 0.75)
        })
        put("surround3D", JSONObject().apply {
            put("enabled", surround3D.enabled)
            put("preset", surround3D.preset.name)
            put("outputMode", surround3D.outputMode.name)
            put("speakerSpan", surround3D.speakerSpan.name)
            putFiniteDouble("intensity", surround3D.intensity.toDouble(), 0.70)
            putFiniteDouble("width", surround3D.width.toDouble(), 0.45)
            putFiniteDouble("surround", surround3D.surround.toDouble(), 0.40)
            putFiniteDouble("vocalFocus", surround3D.vocalFocus.toDouble(), 0.55)
            putFiniteDouble("room", surround3D.room.toDouble(), 0.25)
            put("roomSize", surround3D.roomSize.name)
        })
        putFiniteDouble("loudnessBoostDb", loudnessBoostDb.toDouble(), 0.0)
        put("replayGainMode", replayGainMode.name)
        put("vinylCrackleEnabled", vinylCrackleEnabled)
        putFiniteDouble("vinylCrackleVolume", vinylCrackleVolume.toDouble(), 0.25)
    }

    private fun JSONObject.readCommonDspFields(): CommonDspFields {
        val defaultBands = com.shabeki.player.data.model.EqPresets.WARM_TUBE
        val bandsArr = optJSONArray("bandLevelsMb")
        val bandLevels = if (bandsArr != null && bandsArr.length() > 0) {
            List(bandsArr.length()) { idx -> bandsArr.optInt(idx, 0).coerceIn(-1500, 1500) }
        } else {
            defaultBands
        }

        val peqObj = optJSONObject("parametricEq")
        val peqBandsArr = peqObj?.optJSONArray("bands")
        val peqBands = if (peqBandsArr != null) {
            buildList {
                for (i in 0 until peqBandsArr.length()) {
                    val b = peqBandsArr.optJSONObject(i) ?: continue
                    val freq = b.optFiniteFloat("frequencyHz", 1000f).coerceIn(10f, 24_000f)
                    val gain = b.optFiniteFloat("gainDb", 0f).coerceIn(-24f, 24f)
                    val q = b.optFiniteFloat("q", 1.41f).coerceIn(0.1f, 24f)
                    val ft = EqFilterType.entries.firstOrNull { it.name == b.optString("filterType") }
                        ?: EqFilterType.PK
                    add(
                        ParametricEqBand(
                            frequencyHz = freq,
                            gainDb = gain,
                            q = q,
                            filterType = ft,
                            enabled = b.optBoolean("enabled", true)
                        )
                    )
                }
            }
        } else {
            emptyList()
        }
        val parametricEq = ParametricEqConfig(
            preampDb = (peqObj?.optFiniteFloat("preampDb", 0f) ?: 0f).coerceIn(-24f, 24f),
            bands = peqBands
        )

        val cfObj = optJSONObject("crossfeed")
        val crossfeed = CrossfeedConfig(
            enabled = cfObj?.optBoolean("enabled", false) ?: false,
            strength = (cfObj?.optFiniteFloat("strength", 0.45f) ?: 0.45f).coerceIn(0f, 1f),
            cutoffHz = (cfObj?.optFiniteFloat("cutoffHz", 700f) ?: 700f).coerceIn(300f, 1500f)
        )

        val vcObj = optJSONObject("voiceClarity")
        val voiceClarity = VoiceClarityConfig(
            enabled = vcObj?.optBoolean("enabled", false) ?: false,
            autoForAudiobooks = vcObj?.optBoolean("autoForAudiobooks", true) ?: true,
            amount = (vcObj?.optFiniteFloat("amount", 0.60f) ?: 0.60f).coerceIn(0f, 1f)
        )

        val s3dObj = optJSONObject("stage3D")
        val s3dPreset = Stage3DPreset.entries.firstOrNull { it.name == s3dObj?.optString("preset") }
            ?: Stage3DPreset.STUDIO
        val s3dWall = Stage3DWallMaterial.entries.firstOrNull { it.name == s3dObj?.optString("wallMaterial") }
            ?: Stage3DWallMaterial.WOOD
        val stage3D = Stage3DConfig(
            enabled = s3dObj?.optBoolean("enabled", false) ?: false,
            preset = s3dPreset,
            azimuthDeg = (s3dObj?.optFiniteFloat("azimuthDeg", 0f) ?: 0f).coerceIn(-180f, 180f),
            elevationDeg = (s3dObj?.optFiniteFloat("elevationDeg", 0f) ?: 0f).coerceIn(-45f, 90f),
            width = (s3dObj?.optFiniteFloat("width", 0.65f) ?: 0.65f).coerceIn(0f, 1.8f),
            depth = (s3dObj?.optFiniteFloat("depth", 0.45f) ?: 0.45f).coerceIn(0f, 1.5f),
            roomSize = (s3dObj?.optFiniteFloat("roomSize", 0.42f) ?: 0.42f).coerceIn(0f, 2.0f),
            roomAmount = (s3dObj?.optFiniteFloat("roomAmount", 0.22f) ?: 0.22f).coerceIn(0f, 1f),
            wallMaterial = s3dWall,
            speakerSafe = s3dObj?.optBoolean("speakerSafe", false) ?: false
        )

        val mbObj = optJSONObject("monoBass")
        val monoBass = MonoBassConfig(
            enabled = mbObj?.optBoolean("enabled", false) ?: false,
            cutoffHz = (mbObj?.optFiniteFloat("cutoffHz", 100f) ?: 100f).coerceIn(60f, 160f)
        )

        val twObj = optJSONObject("tapeWarmth")
        val warmthMode = WarmthMode.entries.firstOrNull { it.name == twObj?.optString("mode") }
            ?: WarmthMode.TAPE
        val tapeWarmth = TapeWarmthConfig(
            enabled = twObj?.optBoolean("enabled", false) ?: false,
            amount = (twObj?.optFiniteFloat("amount", 0.35f) ?: 0.35f).coerceIn(0f, 1f),
            mode = warmthMode,
            oversample2x = twObj?.optBoolean("oversample2x", false) ?: false
        )

        val edObj = optJSONObject("eightD")
        val eightD = EightDRotationConfig(
            enabled = edObj?.optBoolean("enabled", false) ?: false,
            rateHz = (edObj?.optFiniteFloat("rateHz", 0.18f) ?: 0.18f).coerceIn(0.02f, 2f),
            depth = (edObj?.optFiniteFloat("depth", 0.75f) ?: 0.75f).coerceIn(0f, 1f)
        )

        val sdObj = optJSONObject("surround3D")
        val surround3D = if (sdObj == null) {
            Surround3DConfig()
        } else {
            Surround3DConfig(
                enabled = sdObj.optBoolean("enabled", false),
                preset = Surround3DPreset.entries.firstOrNull { it.name == sdObj.optString("preset") }
                    ?: Surround3DPreset.NATURAL,
                outputMode = Surround3DOutputMode.entries.firstOrNull { it.name == sdObj.optString("outputMode") }
                    ?: Surround3DOutputMode.AUTO,
                speakerSpan = Surround3DSpeakerSpan.entries.firstOrNull { it.name == sdObj.optString("speakerSpan") }
                    ?: Surround3DSpeakerSpan.PHONE,
                intensity = sdObj.optFiniteFloat("intensity", 0.70f),
                width = sdObj.optFiniteFloat("width", 0.45f),
                surround = sdObj.optFiniteFloat("surround", 0.40f),
                vocalFocus = sdObj.optFiniteFloat("vocalFocus", 0.55f),
                room = sdObj.optFiniteFloat("room", 0.25f),
                roomSize = Surround3DRoomSize.entries.firstOrNull { it.name == sdObj.optString("roomSize") }
                    ?: Surround3DRoomSize.SMALL
            ).sanitized()
        }

        val rgMode = ReplayGainMode.entries.firstOrNull { it.name == optString("replayGainMode") }
            ?: ReplayGainMode.TRACK

        return CommonDspFields(
            eqEnabled = optBoolean("eqEnabled", true),
            presetName = normalizeEqPresetName(optString("presetName", "Warm tube").ifBlank { "Warm tube" }),
            bandLevelsMb = bandLevels,
            bassBoostStrength = optInt("bassBoostStrength", 220).coerceIn(0, 1000),
            parametricEq = parametricEq,
            autoEqName = optNullableString("autoEqName"),
            crossfeed = crossfeed,
            voiceClarity = voiceClarity,
            stage3D = stage3D,
            monoBass = monoBass,
            tapeWarmth = tapeWarmth,
            eightD = eightD,
            surround3D = surround3D,
            loudnessBoostDb = optFiniteFloat("loudnessBoostDb", 0f).coerceIn(0f, 3f),
            replayGainMode = rgMode,
            vinylCrackleEnabled = optBoolean("vinylCrackleEnabled", false),
            vinylCrackleVolume = optFiniteFloat("vinylCrackleVolume", 0.25f).coerceIn(0f, 1f)
        )
    }

    private fun JSONObject.putFiniteDouble(key: String, value: Double, fallback: Double) {
        put(key, if (value.isFinite()) value else fallback)
    }

    private fun JSONObject.optFiniteFloat(key: String, fallback: Float): Float {
        if (!has(key) || isNull(key)) return fallback
        val v = optDouble(key, fallback.toDouble())
        return if (v.isFinite()) v.toFloat() else fallback
    }

    private fun JSONObject.optNullableString(key: String): String? {
        if (!has(key) || isNull(key)) return null
        return optString(key).takeIf { it.isNotEmpty() }
    }
}
