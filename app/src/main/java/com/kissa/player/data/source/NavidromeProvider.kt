package com.kissa.player.data.source

import com.kissa.player.data.model.NavidromeConfig
import com.kissa.player.data.model.ReplayGainInfo
import com.kissa.player.data.model.SourceType
import com.kissa.player.data.model.Track
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Locale
import java.util.concurrent.TimeUnit

data class NavidromeSearchResult(
    val tracks: List<Track> = emptyList(),
    val errorMessage: String? = null
)

/**
 * Self-hosted music server provider implementing the OpenSubsonic / Subsonic REST API
 * (Navidrome compatible: token+salt MD5 auth, ping, search3, album listings, coverArt,
 * lossless streaming/downloading, and server ReplayGain metadata).
 */
class NavidromeProvider(
    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .build(),
    @Volatile var configProvider: () -> NavidromeConfig = { NavidromeConfig() }
) : MusicProvider {

    override val sourceType: SourceType = SourceType.NAVIDROME

    suspend fun pingServer(config: NavidromeConfig = configProvider()): Result<String> = withContext(Dispatchers.IO) {
        if (!config.isConfigured) {
            return@withContext Result.failure(IllegalStateException("Enter server URL, username, and password first"))
        }
        val url = buildEndpointUrl(config, "ping.view")
        val bodyRes = executePoliteHttpGet(httpClient, url, SOURCE_NAME)
        val body = bodyRes.getOrNull() ?: return@withContext Result.failure(
            bodyRes.exceptionOrNull() ?: IllegalStateException("Navidrome unreachable")
        )
        runCatching {
            val sub = JSONObject(body).getJSONObject("subsonic-response")
            val status = sub.optString("status")
            if (status != "ok") {
                val msg = sub.optJSONObject("error")?.optString("message").orEmpty()
                    .ifBlank { "Authentication or server error" }
                error(msg)
            }
            val serverVer = sub.optString("serverVersion").ifBlank { sub.optString("version", "Subsonic") }
            "Connected ($serverVer)"
        }
    }

    override suspend fun loadCatalog(): List<Track> = loadNewestTracks().tracks

    suspend fun loadNewestTracks(limit: Int = 20): NavidromeSearchResult = withContext(Dispatchers.IO) {
        val cfg = configProvider()
        if (!cfg.enabled || !cfg.isConfigured) return@withContext NavidromeSearchResult()
        val url = buildEndpointUrl(cfg, "getAlbumList2.view", mapOf("type" to "newest", "size" to limit.toString()))
        val bodyRes = executePoliteHttpGet(httpClient, url, SOURCE_NAME)
        val body = bodyRes.getOrNull()
            ?: return@withContext NavidromeSearchResult(errorMessage = bodyRes.exceptionOrNull()?.message)
        runCatching {
            val sub = JSONObject(body).getJSONObject("subsonic-response")
            ensureOk(sub)
            val albums = sub.optJSONObject("albumList2")?.optJSONArray("album") ?: return@runCatching emptyList<Track>()
            val out = mutableListOf<Track>()
            val count = minOf(albums.length(), 4)
            for (i in 0 until count) {
                val albId = albums.optJSONObject(i)?.optString("id")?.takeIf { it.isNotBlank() } ?: continue
                loadAlbumTracks(albId).getOrNull()?.let { out.addAll(it) }
            }
            out
        }.fold(
            onSuccess = { NavidromeSearchResult(tracks = it) },
            onFailure = { NavidromeSearchResult(errorMessage = it.message ?: "Navidrome error") }
        )
    }

    override suspend fun search(query: String): List<Track> = searchWithResult(query).tracks

    suspend fun searchWithResult(query: String): NavidromeSearchResult = withContext(Dispatchers.IO) {
        val cfg = configProvider()
        if (!cfg.enabled || !cfg.isConfigured) {
            return@withContext NavidromeSearchResult(
                errorMessage = if (cfg.enabled) "Configure Navidrome server URL & login in Settings" else null
            )
        }
        val clean = query.trim()
        if (clean.isEmpty()) return@withContext loadNewestTracks()

        val url = buildEndpointUrl(
            config = cfg,
            view = "search3.view",
            extraParams = mapOf(
                "query" to clean,
                "songCount" to "35",
                "albumCount" to "12",
                "artistCount" to "6"
            )
        )
        val bodyRes = executePoliteHttpGet(httpClient, url, SOURCE_NAME)
        val body = bodyRes.getOrNull()
            ?: return@withContext NavidromeSearchResult(errorMessage = bodyRes.exceptionOrNull()?.message)

        runCatching {
            parseSearch3Response(JSONObject(body), cfg)
        }.fold(
            onSuccess = { NavidromeSearchResult(tracks = it) },
            onFailure = { NavidromeSearchResult(errorMessage = it.message ?: "Navidrome search failed") }
        )
    }

    suspend fun loadAlbumTracks(albumId: String): Result<List<Track>> = withContext(Dispatchers.IO) {
        val cfg = configProvider()
        if (!cfg.isConfigured) return@withContext Result.failure(IllegalStateException("Navidrome not configured"))
        val cleanId = albumId.removePrefix("nd_alb_").trim()
        val url = buildEndpointUrl(cfg, "getAlbum.view", mapOf("id" to cleanId))
        val bodyRes = executePoliteHttpGet(httpClient, url, SOURCE_NAME)
        val body = bodyRes.getOrNull()
            ?: return@withContext Result.failure(bodyRes.exceptionOrNull() ?: IllegalStateException("Navidrome unreachable"))
        runCatching { parseAlbumResponse(JSONObject(body), cfg) }
    }

    override suspend fun resolveStreamUri(track: Track): String? {
        if (track.mediaUri.startsWith("http://", true) || track.mediaUri.startsWith("https://", true)) {
            return track.mediaUri
        }
        val cfg = configProvider()
        if (!cfg.isConfigured) return null
        val songId = track.id.removePrefix("nd_")
        return buildStreamUrl(cfg, songId)
    }

    companion object {
        const val SOURCE_NAME = "Navidrome"
        private const val API_VERSION = "1.16.1"
        private const val CLIENT_NAME = "Shabeki"
        private val random = SecureRandom()

        fun generateSalt(length: Int = 8): String {
            val bytes = ByteArray(length)
            random.nextBytes(bytes)
            return bytes.joinToString("") { "%02x".format(it) }.take(length)
        }

        fun md5Hex(input: String): String {
            val digest = MessageDigest.getInstance("MD5").digest(input.toByteArray(Charsets.UTF_8))
            return digest.joinToString("") { "%02x".format(it) }
        }

        fun buildAuthParams(username: String, password: String, salt: String = generateSalt()): Map<String, String> = mapOf(
            "u" to username,
            "s" to salt,
            "t" to md5Hex("$password$salt"),
            "v" to API_VERSION,
            "c" to CLIENT_NAME,
            "f" to "json"
        )

        fun normalizeServerBaseUrl(rawUrl: String): String {
            val clean = rawUrl.trim().trimEnd('/')
            return when {
                clean.startsWith("http://", true) || clean.startsWith("https://", true) -> clean
                clean.isNotBlank() -> {
                    val hostOnly = clean.substringBefore('/').substringBefore(':').lowercase(Locale.ROOT)
                    val isLocalHost = hostOnly == "localhost" ||
                        hostOnly.endsWith(".local") ||
                        hostOnly.endsWith(".lan") ||
                        hostOnly.endsWith(".home.arpa") ||
                        isPrivateOrLoopbackIp(hostOnly)
                    if (isLocalHost) "http://$clean" else "https://$clean"
                }
                else -> ""
            }
        }

        private fun isPrivateOrLoopbackIp(host: String): Boolean {
            val parts = host.split('.')
            if (parts.size != 4) return false
            val octets = parts.map { it.toIntOrNull() ?: return false }
            if (octets.any { it !in 0..255 }) return false
            val (a, b) = octets[0] to octets[1]
            return a == 127 || a == 10 || (a == 192 && b == 168) || (a == 172 && b in 16..31)
        }

        fun buildEndpointUrl(
            config: NavidromeConfig,
            view: String,
            extraParams: Map<String, String> = emptyMap(),
            salt: String = generateSalt()
        ): String {
            val base = normalizeServerBaseUrl(config.serverUrl)
            val allParams = LinkedHashMap<String, String>()
            allParams.putAll(buildAuthParams(config.username, config.password, salt))
            allParams.putAll(extraParams)
            val qs = allParams.entries.joinToString("&") { (k, v) ->
                "${URLEncoder.encode(k, "UTF-8")}=${URLEncoder.encode(v, "UTF-8")}"
            }
            return "$base/rest/$view?$qs"
        }

        fun buildStreamUrl(config: NavidromeConfig, songId: String): String =
            buildEndpointUrl(config, "stream.view", mapOf("id" to songId, "maxBitRate" to "0"))

        fun buildCoverArtUrl(config: NavidromeConfig, coverArtId: String?): String? {
            val id = coverArtId?.trim()?.takeIf { it.isNotBlank() } ?: return null
            return buildEndpointUrl(config, "getCoverArt.view", mapOf("id" to id, "size" to "600"))
        }

        private fun ensureOk(subsonicResponse: JSONObject) {
            if (subsonicResponse.optString("status") != "ok") {
                val msg = subsonicResponse.optJSONObject("error")?.optString("message").orEmpty()
                    .ifBlank { "Subsonic API error" }
                error(msg)
            }
        }

        fun parseSearch3Response(root: JSONObject, config: NavidromeConfig): List<Track> {
            val sub = root.getJSONObject("subsonic-response")
            ensureOk(sub)
            val sr = sub.optJSONObject("searchResult3") ?: return emptyList()
            val songs = sr.optJSONArray("song") ?: return emptyList()
            return parseSongArray(songs, config)
        }

        fun parseAlbumResponse(root: JSONObject, config: NavidromeConfig): List<Track> {
            val sub = root.getJSONObject("subsonic-response")
            ensureOk(sub)
            val alb = sub.optJSONObject("album") ?: return emptyList()
            val songs = alb.optJSONArray("song") ?: return emptyList()
            return parseSongArray(songs, config)
        }

        private fun parseSongArray(songs: JSONArray, config: NavidromeConfig): List<Track> {
            val out = mutableListOf<Track>()
            for (i in 0 until songs.length()) {
                val s = songs.optJSONObject(i) ?: continue
                val id = s.optString("id").trim().takeIf { it.isNotBlank() } ?: continue
                val title = s.optString("title").trim().ifBlank { id }
                val artist = s.optString("artist").trim().ifBlank { "Navidrome Artist" }
                val album = s.optString("album").trim().ifBlank { "Navidrome Library" }
                val albumId = s.optString("albumId").trim()
                val durSec = s.optLong("duration", 0L)
                val suffix = s.optString("suffix").trim().uppercase(Locale.ROOT).ifBlank { "AUDIO" }
                val bitRate = s.optInt("bitRate", 0)
                val bitDepth = s.optInt("bitDepth", 0)
                val samplingRate = s.optInt("samplingRate", 0)
                val trackNum = s.optInt("track", i + 1)
                val year = s.optInt("year", 0)
                val coverId = s.optString("coverArt").trim().ifBlank { albumId }
                val coverUrl = buildCoverArtUrl(config, coverId)

                val rgObj = s.optJSONObject("replayGain")
                val replayGain = if (rgObj != null) {
                    val tg = if (rgObj.has("trackGain")) rgObj.optDouble("trackGain").toFloat().takeIf { !it.isNaN() } else null
                    val ag = if (rgObj.has("albumGain")) rgObj.optDouble("albumGain").toFloat().takeIf { !it.isNaN() } else null
                    val tp = rgObj.optDouble("trackPeak", 1.0).toFloat().takeIf { !it.isNaN() && it > 0f } ?: 1f
                    val ap = rgObj.optDouble("albumPeak", 1.0).toFloat().takeIf { !it.isNaN() && it > 0f } ?: 1f
                    if (tg != null || ag != null) ReplayGainInfo(tg, ag, tp, ap) else null
                } else null

                val codecLabel = buildString {
                    if (bitDepth > 0 && samplingRate > 0) {
                        val khz = samplingRate / 1000.0
                        val khzStr = if (khz % 1.0 == 0.0) khz.toInt().toString() else "%.1f".format(Locale.US, khz)
                        append("$bitDepth-BIT · $khzStr KHZ ")
                    }
                    append(suffix)
                    if (bitDepth == 0 && bitRate > 0) append(" · ${bitRate}K")
                }

                out += Track(
                    id = "nd_$id",
                    title = title,
                    artist = artist,
                    album = album,
                    catalogNumber = albumId.takeIf { it.isNotBlank() }?.let { "ND-${it.take(6).uppercase(Locale.ROOT)}" } ?: "NAVIDROME",
                    sideCode = "T${trackNum.toString().padStart(2, '0')}",
                    durationMs = durSec * 1000L,
                    sourceType = SourceType.NAVIDROME,
                    mediaUri = buildStreamUrl(config, id),
                    artworkUri = coverUrl,
                    folderName = albumId,
                    codecLabel = codecLabel,
                    formatShort = suffix,
                    yearLabel = if (year > 0) year.toString() else "NAVIDROME",
                    linerNote = "Navidrome · ${album} (${codecLabel})",
                    replayGain = replayGain
                )
            }
            return out
        }
    }
}
