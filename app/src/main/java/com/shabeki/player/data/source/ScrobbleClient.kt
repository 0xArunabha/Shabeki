package com.shabeki.player.data.source

import com.shabeki.player.data.model.PendingScrobble
import com.shabeki.player.data.model.ScrobbleConfig
import com.shabeki.player.data.model.SourceType
import com.shabeki.player.data.model.Track
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.FormBody
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.security.MessageDigest
import java.util.TreeMap
import java.util.concurrent.TimeUnit

data class ScrobbleBatchResult(
    val remainingPending: List<PendingScrobble>,
    val submittedCount: Int,
    val lastError: String? = null
)

/**
 * Optional, disabled-by-default scrobbling client supporting ListenBrainz and Last.fm 2.0.
 * Never transmits anything while [ScrobbleConfig.enabled] is false.
 */
class ScrobbleClient(
    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .build()
) {
    suspend fun testConnection(config: ScrobbleConfig): Result<String> = withContext(Dispatchers.IO) {
        val notes = mutableListOf<String>()
        if (config.hasListenBrainz) {
            val req = Request.Builder()
                .url("https://api.listenbrainz.org/1/validate-token")
                .header("Authorization", "Token ${config.listenBrainzToken.trim()}")
                .header("User-Agent", SHABEKI_USER_AGENT)
                .get()
                .build()
            val res = runCatching {
                httpClient.newCall(req).execute().use { resp ->
                    val body = resp.body?.string().orEmpty()
                    if (!resp.isSuccessful) error("ListenBrainz HTTP ${resp.code}")
                    val valid = JSONObject(body).optBoolean("valid", false)
                    val user = JSONObject(body).optString("user_name").ifBlank { "valid" }
                    if (!valid) error("ListenBrainz token rejected")
                    "ListenBrainz ($user)"
                }
            }
            if (res.isFailure) return@withContext Result.failure(res.exceptionOrNull()!!)
            notes += res.getOrThrow()
        }
        if (config.hasLastFm) {
            val userInfoParams = mapOf(
                "method" to "user.getInfo",
                "api_key" to config.lastFmApiKey.trim(),
                "sk" to config.lastFmSessionKey.trim()
            )
            val sig = buildLastFmApiSig(userInfoParams, config.lastFmSecret.trim())
            val form = FormBody.Builder()
                .add("method", "user.getInfo")
                .add("api_key", config.lastFmApiKey.trim())
                .add("sk", config.lastFmSessionKey.trim())
                .add("api_sig", sig)
                .add("format", "json")
                .build()
            val req = Request.Builder()
                .url("https://ws.audioscrobbler.com/2.0/")
                .header("User-Agent", SHABEKI_USER_AGENT)
                .post(form)
                .build()
            val res = runCatching {
                httpClient.newCall(req).execute().use { resp ->
                    val body = resp.body?.string().orEmpty()
                    if (!resp.isSuccessful) error("Last.fm HTTP ${resp.code}")
                    val obj = JSONObject(body)
                    if (obj.has("error")) error(obj.optString("message", "Last.fm error"))
                    val name = obj.optJSONObject("user")?.optString("name")?.ifBlank { "OK" } ?: "OK"
                    "Last.fm ($name)"
                }
            }
            if (res.isFailure) return@withContext Result.failure(res.exceptionOrNull()!!)
            notes += res.getOrThrow()
        }
        if (notes.isEmpty()) {
            Result.failure(IllegalStateException("Enter a ListenBrainz token or Last.fm keys first"))
        } else {
            Result.success("Connected: ${notes.joinToString(" + ")}")
        }
    }

    suspend fun submitScrobbles(
        config: ScrobbleConfig,
        items: List<PendingScrobble>
    ): ScrobbleBatchResult = withContext(Dispatchers.IO) {
        if (!config.isReady || items.isEmpty()) {
            return@withContext ScrobbleBatchResult(
                remainingPending = items,
                submittedCount = 0
            )
        }
        var submitted = 0
        val failed = mutableListOf<PendingScrobble>()
        var lastErr: String? = null

        val lbOk = if (config.hasListenBrainz) {
            val payload = buildListenBrainzPayload(items).toString()
            val req = Request.Builder()
                .url("https://api.listenbrainz.org/1/submit-listens")
                .header("Authorization", "Token ${config.listenBrainzToken.trim()}")
                .header("User-Agent", SHABEKI_USER_AGENT)
                .post(payload.toRequestBody("application/json; charset=utf-8".toMediaType()))
                .build()
            runCatching {
                httpClient.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) error("ListenBrainz HTTP ${resp.code}")
                }
            }.onFailure { lastErr = it.message }.isSuccess
        } else true

        val lastFmOk = if (config.hasLastFm) {
            var allGood = true
            for (scrobble in items) {
                val formFields = buildLastFmScrobbleParams(
                    apiKey = config.lastFmApiKey.trim(),
                    secret = config.lastFmSecret.trim(),
                    sessionKey = config.lastFmSessionKey.trim(),
                    scrobble = scrobble
                )
                val body = FormBody.Builder().apply {
                    formFields.forEach { (k, v) -> add(k, v) }
                }.build()
                val req = Request.Builder()
                    .url("https://ws.audioscrobbler.com/2.0/")
                    .header("User-Agent", SHABEKI_USER_AGENT)
                    .post(body)
                    .build()
                val ok = runCatching {
                    httpClient.newCall(req).execute().use { resp ->
                        if (!resp.isSuccessful) error("Last.fm HTTP ${resp.code}")
                        val txt = resp.body?.string().orEmpty()
                        val json = runCatching { JSONObject(txt) }.getOrNull()
                        if (json != null && json.has("error")) {
                            error(json.optString("message", "Last.fm error"))
                        }
                    }
                }.onFailure { lastErr = it.message }.isSuccess
                if (!ok) allGood = false
            }
            allGood
        } else true

        if (lbOk && lastFmOk) {
            submitted = items.size
        } else {
            failed.addAll(items)
        }
        ScrobbleBatchResult(
            remainingPending = failed,
            submittedCount = submitted,
            lastError = lastErr
        )
    }

    companion object {
        fun isScrobbleEligible(track: Track, playedMs: Long): Boolean {
            if (track.sourceType == SourceType.AUDIOBOOK || track.sourceType == SourceType.RADIO) return false
            if (track.isLiveStream) return false
            if (track.title.isBlank() || track.artist.isBlank()) return false
            val minThresholdMs = if (track.durationMs > 0L) {
                minOf(track.durationMs / 2L, 240_000L).coerceAtLeast(30_000L)
            } else {
                30_000L
            }
            return playedMs >= minThresholdMs
        }

        fun buildListenBrainzPayload(items: List<PendingScrobble>): JSONObject {
            val listens = JSONArray()
            items.forEach { s ->
                val trackMeta = JSONObject().apply {
                    put("artist_name", s.artist)
                    put("track_name", s.title)
                    if (s.album.isNotBlank()) put("release_name", s.album)
                    if (s.durationSec > 0L) {
                        put("additional_info", JSONObject().apply {
                            put("duration_ms", s.durationSec * 1000L)
                            put("submission_client", "Shabeki")
                        })
                    }
                }
                listens.put(JSONObject().apply {
                    put("listened_at", s.timestampEpochSec)
                    put("track_metadata", trackMeta)
                })
            }
            return JSONObject().apply {
                put("listen_type", "import")
                put("payload", listens)
            }
        }

        fun buildLastFmApiSig(params: Map<String, String>, secret: String): String {
            val sorted = TreeMap<String, String>()
            params.forEach { (k, v) ->
                if (k != "format" && k != "callback") {
                    sorted[k] = v
                }
            }
            val concat = buildString {
                sorted.forEach { (k, v) -> append(k).append(v) }
                append(secret)
            }
            val digest = MessageDigest.getInstance("MD5").digest(concat.toByteArray(Charsets.UTF_8))
            return digest.joinToString("") { "%02x".format(it) }
        }

        fun buildLastFmScrobbleParams(
            apiKey: String,
            secret: String,
            sessionKey: String,
            scrobble: PendingScrobble
        ): Map<String, String> {
            val base = linkedMapOf(
                "method" to "track.scrobble",
                "artist" to scrobble.artist,
                "track" to scrobble.title,
                "timestamp" to scrobble.timestampEpochSec.toString(),
                "api_key" to apiKey,
                "sk" to sessionKey
            )
            if (scrobble.album.isNotBlank()) base["album"] = scrobble.album
            if (scrobble.durationSec > 0L) base["duration"] = scrobble.durationSec.toString()
            val sig = buildLastFmApiSig(base, secret)
            base["api_sig"] = sig
            base["format"] = "json"
            return base
        }

        fun encodePendingScrobbles(items: List<PendingScrobble>): String = JSONArray().apply {
            items.takeLast(100).forEach { s ->
                put(JSONObject().apply {
                    put("id", s.id)
                    put("title", s.title)
                    put("artist", s.artist)
                    put("album", s.album)
                    put("durationSec", s.durationSec)
                    put("timestampEpochSec", s.timestampEpochSec)
                })
            }
        }.toString()

        fun decodePendingScrobbles(raw: String): List<PendingScrobble> = runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val id = o.optString("id").takeIf { it.isNotBlank() } ?: continue
                    val title = o.optString("title").takeIf { it.isNotBlank() } ?: continue
                    val artist = o.optString("artist").takeIf { it.isNotBlank() } ?: continue
                    add(
                        PendingScrobble(
                            id = id,
                            title = title,
                            artist = artist,
                            album = o.optString("album"),
                            durationSec = o.optLong("durationSec", 0L),
                            timestampEpochSec = o.optLong("timestampEpochSec", 0L)
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }
}
