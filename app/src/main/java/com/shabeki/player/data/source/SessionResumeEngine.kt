package com.shabeki.player.data.source

import com.shabeki.player.data.model.LastSessionMode
import com.shabeki.player.data.model.ReplayGainInfo
import com.shabeki.player.data.model.SourceType
import com.shabeki.player.data.model.Track
import com.shabeki.player.data.model.TrackResumeState
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale

enum class ExternalIntentKind {
    BOOK,
    AUDIO,
    UNKNOWN
}

data class QueueMutationResult(
    val queue: List<Track>,
    val currentIndex: Int
)

/**
 * Pure domain logic for Phase 4 Everyday Basics:
 * - Track/book resume JSON persistence & session selection
 * - Queue mutations (play next, add to queue, move, remove)
 * - External file/MIME classification (audio vs book "Open with")
 */
object SessionResumeEngine {

    private val AUDIO_EXTS = setOf("mp3", "flac", "wav", "m4a", "m4b", "aac", "ogg", "opus", "alac", "wma")
    private val BOOK_EXTS = setOf("epub", "txt")

    fun classifyExternalMedia(mimeType: String?, fileNameOrUri: String?): ExternalIntentKind {
        val mime = mimeType?.trim()?.lowercase(Locale.ROOT).orEmpty()
        val ext = fileNameOrUri?.trim()?.lowercase(Locale.ROOT)
            ?.substringBefore('?')
            ?.substringBefore('#')
            ?.substringAfterLast('.', "")
            .orEmpty()

        return when {
            mime == "application/epub+zip" || mime == "application/x-epub+zip" -> ExternalIntentKind.BOOK
            ext in BOOK_EXTS -> ExternalIntentKind.BOOK
            mime.startsWith("audio/") -> ExternalIntentKind.AUDIO
            ext in AUDIO_EXTS -> ExternalIntentKind.AUDIO
            mime == "application/ogg" -> ExternalIntentKind.AUDIO
            mime == "text/plain" -> ExternalIntentKind.BOOK
            else -> ExternalIntentKind.UNKNOWN
        }
    }

    fun chooseStartupTarget(
        lastMode: LastSessionMode,
        trackResume: TrackResumeState?,
        lastBookId: String?
    ): LastSessionMode = when (lastMode) {
        LastSessionMode.BOOK -> if (!lastBookId.isNullOrBlank()) LastSessionMode.BOOK else if (trackResume != null) LastSessionMode.TRACK else LastSessionMode.NONE
        LastSessionMode.TRACK -> if (trackResume != null) LastSessionMode.TRACK else if (!lastBookId.isNullOrBlank()) LastSessionMode.BOOK else LastSessionMode.NONE
        LastSessionMode.NONE -> if (trackResume != null) LastSessionMode.TRACK else if (!lastBookId.isNullOrBlank()) LastSessionMode.BOOK else LastSessionMode.NONE
    }

    fun encodeTrackResume(state: TrackResumeState): String {
        val boundedQueue = boundedQueueAroundCurrent(state.queue, state.currentTrack.id, maxItems = 60)
        return JSONObject().apply {
            put("currentTrack", trackToJson(state.currentTrack))
            put("positionMs", state.positionMs.coerceAtLeast(0L))
            put("updatedAtMs", state.updatedAtMs)
            put("queue", JSONArray().apply {
                boundedQueue.forEach { put(trackToJson(it)) }
            })
        }.toString()
    }

    fun decodeTrackResume(rawJson: String): TrackResumeState? = runCatching {
        if (rawJson.isBlank()) return null
        val root = JSONObject(rawJson)
        val curr = jsonToTrack(root.optJSONObject("currentTrack") ?: return null) ?: return null
        val pos = root.optLong("positionMs", 0L).coerceAtLeast(0L)
        val updated = root.optLong("updatedAtMs", 0L)
        val arr = root.optJSONArray("queue")
        val queue = buildList {
            if (arr != null) {
                for (i in 0 until arr.length()) {
                    val t = arr.optJSONObject(i)?.let(::jsonToTrack)
                    if (t != null) add(t)
                }
            }
        }.ifEmpty { listOf(curr) }
        TrackResumeState(
            currentTrack = curr,
            queue = queue,
            positionMs = pos,
            updatedAtMs = updated
        )
    }.getOrNull()

    fun boundedQueueAroundCurrent(queue: List<Track>, currentTrackId: String, maxItems: Int = 60): List<Track> {
        if (queue.isEmpty()) return emptyList()
        if (queue.size <= maxItems) return queue
        val idx = queue.indexOfFirst { it.id == currentTrackId }.takeIf { it >= 0 } ?: 0
        val start = (idx - maxItems / 3).coerceIn(0, (queue.size - maxItems).coerceAtLeast(0))
        val end = (start + maxItems).coerceAtMost(queue.size)
        return queue.subList(start, end)
    }

    internal fun trackToJson(track: Track): JSONObject = JSONObject().apply {
        put("id", track.id)
        put("title", track.title)
        put("artist", track.artist)
        put("album", track.album)
        put("catalogNumber", track.catalogNumber)
        put("sideCode", track.sideCode)
        put("durationMs", track.durationMs)
        put("sourceType", track.sourceType.name)
        put("mediaUri", track.mediaUri)
        put("artworkUri", track.artworkUri)
        put("localCoverRes", track.localCoverRes)
        put("albumId", track.albumId)
        put("folderName", track.folderName)
        put("codecLabel", track.codecLabel)
        put("formatShort", track.formatShort)
        put("yearLabel", track.yearLabel)
        put("linerNote", track.linerNote)
        put("ytmVideoId", track.ytmVideoId)
        put("localFilePath", track.localFilePath)
        put("isLiveStream", track.isLiveStream)
        put("streamChannelId", track.streamChannelId)
        track.replayGain?.let { rg ->
            put("rgTrackDb", rg.trackGainDb?.toDouble())
            put("rgAlbumDb", rg.albumGainDb?.toDouble())
            put("rgTrackPeak", rg.trackPeak.toDouble())
            put("rgAlbumPeak", rg.albumPeak.toDouble())
        }
    }

    internal fun jsonToTrack(obj: JSONObject): Track? {
        val id = obj.optString("id").takeIf { it.isNotBlank() } ?: return null
        val mediaUri = obj.optString("mediaUri").takeIf { it.isNotBlank() } ?: return null
        val source = SourceType.entries.firstOrNull { it.name == obj.optString("sourceType") }
            ?: SourceType.LOCAL
        val tg = if (obj.has("rgTrackDb") && !obj.isNull("rgTrackDb")) obj.optDouble("rgTrackDb").toFloat() else null
        val ag = if (obj.has("rgAlbumDb") && !obj.isNull("rgAlbumDb")) obj.optDouble("rgAlbumDb").toFloat() else null
        val tp = obj.optDouble("rgTrackPeak", 1.0).toFloat().takeIf { it > 0f } ?: 1f
        val ap = obj.optDouble("rgAlbumPeak", 1.0).toFloat().takeIf { it > 0f } ?: 1f
        return Track(
            id = id,
            title = obj.optString("title").ifBlank { "Untitled Track" },
            artist = obj.optString("artist").ifBlank { "Unknown Artist" },
            album = obj.optString("album"),
            catalogNumber = obj.optString("catalogNumber"),
            sideCode = obj.optString("sideCode"),
            durationMs = obj.optLong("durationMs", 0L),
            sourceType = source,
            mediaUri = mediaUri,
            artworkUri = obj.optString("artworkUri").takeIf { it.isNotBlank() && it != "null" },
            localCoverRes = obj.optString("localCoverRes").takeIf { it.isNotBlank() && it != "null" },
            albumId = if (obj.has("albumId") && !obj.isNull("albumId")) obj.optLong("albumId") else null,
            folderName = obj.optString("folderName"),
            codecLabel = obj.optString("codecLabel").ifBlank { "AUDIO" },
            formatShort = obj.optString("formatShort").ifBlank { "AUDIO" },
            yearLabel = obj.optString("yearLabel"),
            linerNote = obj.optString("linerNote"),
            ytmVideoId = obj.optString("ytmVideoId").takeIf { it.isNotBlank() && it != "null" },
            localFilePath = obj.optString("localFilePath").takeIf { it.isNotBlank() && it != "null" },
            isLiveStream = obj.optBoolean("isLiveStream", false),
            streamChannelId = obj.optString("streamChannelId").takeIf { it.isNotBlank() && it != "null" },
            replayGain = if (tg != null || ag != null) ReplayGainInfo(tg, ag, tp, ap) else null
        )
    }
}

object QueueManipulator {

    fun playNext(queue: List<Track>, currentIndex: Int, track: Track): QueueMutationResult {
        if (queue.isEmpty()) {
            return QueueMutationResult(listOf(track), 0)
        }
        val safeCur = currentIndex.coerceIn(0, queue.lastIndex)
        val filtered = queue.toMutableList()
        val existingIdx = filtered.indexOfFirst { it.id == track.id }
        var adjustedCur = safeCur
        if (existingIdx >= 0 && existingIdx != safeCur) {
            filtered.removeAt(existingIdx)
            if (existingIdx < safeCur) adjustedCur -= 1
        }
        val insertAt = (adjustedCur + 1).coerceAtMost(filtered.size)
        if (existingIdx != safeCur) {
            filtered.add(insertAt, track)
        }
        return QueueMutationResult(filtered, adjustedCur)
    }

    fun addToQueue(queue: List<Track>, currentIndex: Int, track: Track): QueueMutationResult {
        if (queue.isEmpty()) {
            return QueueMutationResult(listOf(track), 0)
        }
        val safeCur = currentIndex.coerceIn(0, queue.lastIndex)
        if (queue.any { it.id == track.id }) {
            return QueueMutationResult(queue, safeCur)
        }
        return QueueMutationResult(queue + track, safeCur)
    }

    fun moveItem(queue: List<Track>, currentIndex: Int, fromIndex: Int, toIndex: Int): QueueMutationResult {
        if (fromIndex !in queue.indices || toIndex !in queue.indices || fromIndex == toIndex) {
            return QueueMutationResult(queue, currentIndex.coerceIn(0, (queue.size - 1).coerceAtLeast(0)))
        }
        val mutable = queue.toMutableList()
        val moved = mutable.removeAt(fromIndex)
        mutable.add(toIndex, moved)
        val newCur = when {
            currentIndex == fromIndex -> toIndex
            fromIndex < currentIndex && toIndex >= currentIndex -> currentIndex - 1
            fromIndex > currentIndex && toIndex <= currentIndex -> currentIndex + 1
            else -> currentIndex
        }
        return QueueMutationResult(mutable, newCur)
    }

    fun removeAt(queue: List<Track>, currentIndex: Int, removeIndex: Int): QueueMutationResult {
        if (removeIndex !in queue.indices) {
            return QueueMutationResult(queue, currentIndex.coerceIn(0, (queue.size - 1).coerceAtLeast(0)))
        }
        val mutable = queue.toMutableList()
        mutable.removeAt(removeIndex)
        if (mutable.isEmpty()) return QueueMutationResult(emptyList(), -1)
        val nextCur = when {
            removeIndex < currentIndex -> currentIndex - 1
            removeIndex == currentIndex -> currentIndex.coerceAtMost(mutable.lastIndex)
            else -> currentIndex
        }
        return QueueMutationResult(mutable, nextCur)
    }
}
