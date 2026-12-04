package com.kissa.player.data

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import androidx.room.withTransaction
import androidx.compose.ui.graphics.Color
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import androidx.palette.graphics.Palette
import coil.Coil
import coil.request.ImageRequest
import coil.request.SuccessResult
import com.kissa.player.data.db.BookBookmarkEntity
import com.kissa.player.data.db.BookHighlightEntity
import com.kissa.player.data.db.BookProgressEntity
import com.kissa.player.data.db.DailyReadingEntity
import com.kissa.player.data.db.FavoriteTrackEntity
import com.kissa.player.data.db.KissaDatabase
import com.kissa.player.data.db.ListeningLogEntity
import com.kissa.player.data.db.PlaylistEntity
import com.kissa.player.data.db.PlaylistTrackEntity
import com.kissa.player.data.db.RelatedSongEntity
import com.kissa.player.data.db.SavedBookEntity
import com.kissa.player.data.db.SavedHiResTrackEntity
import com.kissa.player.data.db.SavedYtmTrackEntity
import com.kissa.player.data.model.SkipSignal
import com.kissa.player.data.model.AlbumCrate
import com.kissa.player.data.model.AudiobookChapter
import com.kissa.player.data.model.BookItem
import com.kissa.player.data.model.BookMediaType
import com.kissa.player.data.model.BookProgress
import com.kissa.player.data.model.DailyReadingStat
import com.kissa.player.data.model.KissaPlaylist
import com.kissa.player.data.model.LastSessionMode
import com.kissa.player.data.model.ListeningLogEntry
import com.kissa.player.data.source.CacheLimitPolicy
import com.kissa.player.data.model.NavidromeConfig
import com.kissa.player.data.model.OpdsFeedConfig
import com.kissa.player.data.model.PageTurnStyle
import com.kissa.player.data.model.PendingScrobble
import com.kissa.player.data.model.ReaderFont
import com.kissa.player.data.model.ReaderLayout
import com.kissa.player.data.model.ReaderMargin
import com.kissa.player.data.model.ReaderPrefs
import com.kissa.player.data.model.ReaderSpacing
import com.kissa.player.data.model.ReaderSurfaceTheme
import com.kissa.player.data.model.ReadingPosition
import com.kissa.player.data.model.ReplayGainMode
import com.kissa.player.data.model.ScrobbleConfig
import com.kissa.player.data.model.SourceType
import com.kissa.player.data.model.SurfaceMode
import com.kissa.player.data.model.Track
import com.kissa.player.data.model.TrackResumeState
import com.kissa.player.data.model.TasteInterest
import com.kissa.player.data.model.TastePreferences
import com.kissa.player.data.source.ArchiveBooksProvider
import com.kissa.player.data.source.ArchiveOrgProvider
import com.kissa.player.data.source.CredentialVault
import com.kissa.player.data.source.LocalAudioCoverRequest
import com.kissa.player.data.source.LocalMediaProvider
import com.kissa.player.data.source.LosslessRadioProvider
import com.kissa.player.data.source.OpdsBooksProvider
import com.kissa.player.data.source.ScrobbleClient
import com.kissa.player.data.source.SearchHistoryEngine
import com.kissa.player.data.source.SecretCredentials
import com.kissa.player.data.source.SessionResumeEngine
import com.kissa.player.data.source.YouTubeMusicProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

private val Context.kissaPrefs by preferencesDataStore(name = "kissa_prefs")

class KissaRepository(
    private val context: Context,
    val localProvider: LocalMediaProvider,
    val ytmProvider: YouTubeMusicProvider,
    val archiveOrgProvider: ArchiveOrgProvider,
    val archiveBooksProvider: ArchiveBooksProvider,
    val radioProvider: LosslessRadioProvider,
    private val db: KissaDatabase
) {
    private val credentialVault = CredentialVault(context.noBackupFilesDir)
    private val surfaceModeKey = stringPreferencesKey("surface_mode")
    private val crossfadeSecondsKey = intPreferencesKey("crossfade_seconds")
    private val usbBitPerfectKey = booleanPreferencesKey("usb_bit_perfect")
    private val readerThemeKey = stringPreferencesKey("dostoy_reader_theme")
    private val readerFontSizeKey = intPreferencesKey("dostoy_reader_font_sp")
    private val audiobookSpeedKey = stringPreferencesKey("dostoy_audio_speed")
    private val readAloudSpeedKey = stringPreferencesKey("dostoy_tts_speed")
    private val measuredWpmKey = intPreferencesKey("dostoy_measured_wpm")
    private val readerFontKey = stringPreferencesKey("reader_font")
    private val readerSpacingKey = stringPreferencesKey("reader_spacing")
    private val readerMarginKey = stringPreferencesKey("reader_margin")
    private val readerLayoutKey = stringPreferencesKey("reader_layout")
    private val readerTurnKey = stringPreferencesKey("reader_page_turn")
    private val readerCurlDefaultMigratedKey = booleanPreferencesKey("reader_curl_default_migrated_v1")
    private val readerJustifyKey = booleanPreferencesKey("reader_justify")
    private val readerAwakeKey = booleanPreferencesKey("reader_keep_awake")
    private val readerBrightnessKey = floatPreferencesKey("reader_brightness")
    private val readerWarmthKey = floatPreferencesKey("reader_warmth")
    private val readerVolKeysKey = booleanPreferencesKey("reader_volume_keys")
    private val readerLeftHandedKey = booleanPreferencesKey("reader_left_handed")
    private val replayGainModeKey = stringPreferencesKey("replay_gain_mode")
    private val streamCacheLimitMbKey = intPreferencesKey("stream_cache_limit_mb")
    private val opdsFeedsJsonKey = stringPreferencesKey("opds_feeds_json")
    private val navidromeUrlKey = stringPreferencesKey("navidrome_url")
    private val navidromeUserKey = stringPreferencesKey("navidrome_user")
    private val navidromePassKey = stringPreferencesKey("navidrome_pass")
    private val navidromeEnabledKey = booleanPreferencesKey("navidrome_enabled")
    private val lastSessionModeKey = stringPreferencesKey("last_session_mode")
    private val wifiOnlyDownloadsKey = booleanPreferencesKey("wifi_only_downloads")
    private val onboardingCompletedKey = booleanPreferencesKey("onboarding_completed_v1")
    private val lastUpdateCheckMsKey = longPreferencesKey("last_update_check_ms_v1")
    private val dismissedUpdateVersionKey = stringPreferencesKey("dismissed_update_version_v1")
    private val snoozedUpdateAtMsKey = longPreferencesKey("snoozed_update_at_ms_v1")
    private val tastePreferencesJsonKey = stringPreferencesKey("taste_preferences_v1")
    private val tasteDefaultsMigratedV2Key = booleanPreferencesKey("taste_defaults_v2_migrated")
    private val recentMusicSearchesKey = stringPreferencesKey("recent_music_searches_v1")
    private val recentBookSearchesKey = stringPreferencesKey("recent_book_searches_v1")
    private val trackResumeJsonKey = stringPreferencesKey("track_resume_json")
    private val lastOpenBookIdKey = stringPreferencesKey("last_open_book_id")
    private val bookMusicPairingsKey = stringPreferencesKey("book_music_pairings_json")
    private val vinylCrackleEnabledKey = booleanPreferencesKey("vinyl_crackle_enabled")
    private val vinylCrackleVolumeKey = floatPreferencesKey("vinyl_crackle_volume")
    private val scrobbleEnabledKey = booleanPreferencesKey("scrobble_enabled")
    private val scrobbleLbTokenKey = stringPreferencesKey("scrobble_lb_token")
    private val scrobbleLfmKeyKey = stringPreferencesKey("scrobble_lfm_key")
    private val scrobbleLfmSecretKey = stringPreferencesKey("scrobble_lfm_secret")
    private val scrobbleLfmSessionKey = stringPreferencesKey("scrobble_lfm_session")
    private val pendingScrobblesJsonKey = stringPreferencesKey("pending_scrobbles_json")
    private val skipSignalsJsonKey = stringPreferencesKey("listening_signals_skips_v1")
    private val notRecommendedIdsJsonKey = stringPreferencesKey("not_recommended_songs_v1")
    private val autoplayEnabledKey = booleanPreferencesKey("autoplay_enabled_v1")

    val lastSessionModeFlow: Flow<LastSessionMode> = context.kissaPrefs.data.map { prefs ->
        LastSessionMode.entries.firstOrNull { it.name == prefs[lastSessionModeKey] } ?: LastSessionMode.NONE
    }

    val trackResumeStateFlow: Flow<TrackResumeState?> = context.kissaPrefs.data.map { prefs ->
        prefs[trackResumeJsonKey]?.let(SessionResumeEngine::decodeTrackResume)
    }

    val lastOpenBookIdFlow: Flow<String?> = context.kissaPrefs.data.map { prefs ->
        prefs[lastOpenBookIdKey]?.takeIf { it.isNotBlank() }
    }

    val bookMusicPairingsFlow: Flow<Map<String, String>> = context.kissaPrefs.data.map { prefs ->
        val raw = prefs[bookMusicPairingsKey].orEmpty()
        if (raw.isBlank()) emptyMap()
        else runCatching {
            val obj = JSONObject(raw)
            buildMap {
                val keys = obj.keys()
                while (keys.hasNext()) {
                    val k = keys.next()
                    val v = obj.optString(k)
                    if (k.isNotBlank() && v.isNotBlank()) put(k, v)
                }
            }
        }.getOrDefault(emptyMap())
    }

    val vinylCrackleEnabledFlow: Flow<Boolean> = context.kissaPrefs.data.map { prefs ->
        prefs[vinylCrackleEnabledKey] ?: false
    }

    val vinylCrackleVolumeFlow: Flow<Float> = context.kissaPrefs.data.map { prefs ->
        (prefs[vinylCrackleVolumeKey] ?: 0.25f).coerceIn(0f, 1f)
    }

    val scrobbleConfigFlow: Flow<ScrobbleConfig> = combine(
        context.kissaPrefs.data,
        credentialVault.credentialsFlow
    ) { prefs, creds ->
        ScrobbleConfig(
            enabled = prefs[scrobbleEnabledKey] ?: false,
            listenBrainzToken = creds.listenBrainzToken.ifEmpty { prefs[scrobbleLbTokenKey].orEmpty() },
            lastFmApiKey = creds.lastFmApiKey.ifEmpty { prefs[scrobbleLfmKeyKey].orEmpty() },
            lastFmSecret = creds.lastFmSecret.ifEmpty { prefs[scrobbleLfmSecretKey].orEmpty() },
            lastFmSessionKey = creds.lastFmSessionKey.ifEmpty { prefs[scrobbleLfmSessionKey].orEmpty() }
        )
    }

    val pendingScrobblesFlow: Flow<List<PendingScrobble>> = context.kissaPrefs.data.map { prefs ->
        val raw = prefs[pendingScrobblesJsonKey].orEmpty()
        if (raw.isBlank()) emptyList() else ScrobbleClient.decodePendingScrobbles(raw)
    }

    val skipSignalsFlow: Flow<List<SkipSignal>> = context.kissaPrefs.data.map { prefs ->
        decodeSkipSignals(prefs[skipSignalsJsonKey])
    }

    val notRecommendedIdsFlow: Flow<Set<String>> = context.kissaPrefs.data.map { prefs ->
        decodeStringSet(prefs[notRecommendedIdsJsonKey])
    }

    val autoplayEnabledFlow: Flow<Boolean> = context.kissaPrefs.data.map { prefs ->
        prefs[autoplayEnabledKey] ?: true
    }

    suspend fun setAutoplayEnabled(enabled: Boolean) {
        context.kissaPrefs.edit { it[autoplayEnabledKey] = enabled }
    }

    suspend fun recordSkipSignal(track: Track, nowMs: Long = System.currentTimeMillis()) {
        val nextSignal = SkipSignal(timestampMs = nowMs, trackId = track.id, artist = track.artist)
        context.kissaPrefs.edit { prefs ->
            val current = decodeSkipSignals(prefs[skipSignalsJsonKey])
            val updated = com.kissa.player.data.source.RecommendationEngine.appendSkipSignal(current, nextSignal)
            prefs[skipSignalsJsonKey] = encodeSkipSignals(updated)
        }
    }

    suspend fun markNotRecommended(trackId: String) {
        val clean = trackId.trim()
        if (clean.isEmpty()) return
        context.kissaPrefs.edit { prefs ->
            val updated = decodeStringSet(prefs[notRecommendedIdsJsonKey]).toMutableSet().apply { add(clean) }
            prefs[notRecommendedIdsJsonKey] = encodeStringSet(updated)
        }
    }

    suspend fun unmarkNotRecommended(trackId: String) {
        val clean = trackId.trim()
        if (clean.isEmpty()) return
        context.kissaPrefs.edit { prefs ->
            val updated = decodeStringSet(prefs[notRecommendedIdsJsonKey]).toMutableSet().apply { remove(clean) }
            prefs[notRecommendedIdsJsonKey] = encodeStringSet(updated)
        }
    }

    private fun decodeSkipSignals(raw: String?): List<SkipSignal> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val trackId = o.optString("trackId").takeIf { it.isNotBlank() } ?: continue
                    add(
                        SkipSignal(
                            timestampMs = o.optLong("timestampMs", 0L),
                            trackId = trackId,
                            artist = o.optString("artist", "")
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun encodeSkipSignals(signals: List<SkipSignal>): String {
        val arr = JSONArray()
        signals.takeLast(com.kissa.player.data.source.RecommendationEngine.MAX_SKIP_SIGNALS).forEach { s ->
            arr.put(JSONObject().apply {
                put("timestampMs", s.timestampMs)
                put("trackId", s.trackId)
                put("artist", s.artist)
            })
        }
        return arr.toString()
    }

    private fun decodeStringSet(raw: String?): Set<String> {
        if (raw.isNullOrBlank()) return emptySet()
        return runCatching {
            val arr = JSONArray(raw)
            LinkedHashSet<String>().apply {
                for (i in 0 until arr.length()) {
                    val id = arr.optString(i).trim()
                    if (id.isNotBlank()) add(id)
                }
            }
        }.getOrDefault(emptySet())
    }

    private fun encodeStringSet(items: Set<String>): String {
        val arr = JSONArray()
        items.forEach { if (it.isNotBlank()) arr.put(it) }
        return arr.toString()
    }

    suspend fun setLastSessionMode(mode: LastSessionMode) {
        context.kissaPrefs.edit { it[lastSessionModeKey] = mode.name }
    }

    suspend fun saveTrackResumeState(state: TrackResumeState) {
        val json = SessionResumeEngine.encodeTrackResume(state)
        context.kissaPrefs.edit {
            it[trackResumeJsonKey] = json
            it[lastSessionModeKey] = LastSessionMode.TRACK.name
        }
    }

    suspend fun setLastOpenBookId(bookId: String?) {
        context.kissaPrefs.edit {
            if (bookId.isNullOrBlank()) {
                it.remove(lastOpenBookIdKey)
            } else {
                it[lastOpenBookIdKey] = bookId
                it[lastSessionModeKey] = LastSessionMode.BOOK.name
            }
        }
    }

    suspend fun setBookPlaylistPairing(bookId: String, playlistId: String?) {
        context.kissaPrefs.edit { prefs ->
            val current = runCatching { JSONObject(prefs[bookMusicPairingsKey] ?: "{}") }.getOrElse { JSONObject() }
            if (playlistId.isNullOrBlank()) {
                current.remove(bookId)
            } else {
                current.put(bookId, playlistId)
            }
            prefs[bookMusicPairingsKey] = current.toString()
        }
    }

    suspend fun setVinylCrackle(enabled: Boolean, volume: Float) {
        context.kissaPrefs.edit {
            it[vinylCrackleEnabledKey] = enabled
            it[vinylCrackleVolumeKey] = volume.coerceIn(0f, 1f)
        }
    }

    suspend fun setScrobbleConfig(config: ScrobbleConfig) {
        credentialVault.saveScrobbleSecrets(
            listenBrainzToken = config.listenBrainzToken,
            lastFmApiKey = config.lastFmApiKey,
            lastFmSecret = config.lastFmSecret,
            lastFmSessionKey = config.lastFmSessionKey
        )
        context.kissaPrefs.edit {
            it[scrobbleEnabledKey] = config.enabled
            it.remove(scrobbleLbTokenKey)
            it.remove(scrobbleLfmKeyKey)
            it.remove(scrobbleLfmSecretKey)
            it.remove(scrobbleLfmSessionKey)
        }
    }

    suspend fun migrateSensitiveCredentialsToDeviceOnlyStore() {
        val prefs = context.kissaPrefs.data.first()
        val legacyPass = prefs[navidromePassKey].orEmpty()
        val legacyLb = prefs[scrobbleLbTokenKey].orEmpty()
        val legacyKey = prefs[scrobbleLfmKeyKey].orEmpty()
        val legacySecret = prefs[scrobbleLfmSecretKey].orEmpty()
        val legacySk = prefs[scrobbleLfmSessionKey].orEmpty()
        if (legacyPass.isNotEmpty() || legacyLb.isNotEmpty() ||
            legacyKey.isNotEmpty() || legacySecret.isNotEmpty() || legacySk.isNotEmpty()
        ) {
            credentialVault.migrateLegacyIfMissing(
                SecretCredentials(
                    navidromePassword = legacyPass,
                    listenBrainzToken = legacyLb,
                    lastFmApiKey = legacyKey,
                    lastFmSecret = legacySecret,
                    lastFmSessionKey = legacySk
                )
            )
            context.kissaPrefs.edit {
                it.remove(navidromePassKey)
                it.remove(scrobbleLbTokenKey)
                it.remove(scrobbleLfmKeyKey)
                it.remove(scrobbleLfmSecretKey)
                it.remove(scrobbleLfmSessionKey)
            }
        }
    }

    suspend fun setPendingScrobbles(items: List<PendingScrobble>) {
        context.kissaPrefs.edit {
            it[pendingScrobblesJsonKey] = ScrobbleClient.encodePendingScrobbles(items)
        }
    }

    val replayGainModeFlow: Flow<ReplayGainMode> = context.kissaPrefs.data.map { prefs ->
        val raw = prefs[replayGainModeKey]
        ReplayGainMode.entries.firstOrNull { it.name == raw } ?: ReplayGainMode.TRACK
    }

    val streamCacheLimitMbFlow: Flow<Int> = context.kissaPrefs.data.map { prefs ->
        CacheLimitPolicy.normalizeLimitMb(prefs[streamCacheLimitMbKey] ?: CacheLimitPolicy.DEFAULT_LIMIT_MB)
    }

    val wifiOnlyDownloadsFlow: Flow<Boolean> = context.kissaPrefs.data.map { prefs ->
        prefs[wifiOnlyDownloadsKey] ?: true
    }

    val onboardingCompletedFlow: Flow<Boolean> = context.kissaPrefs.data.map { prefs ->
        prefs[onboardingCompletedKey] ?: false
    }

    val lastUpdateCheckMsFlow: Flow<Long> = context.kissaPrefs.data.map { prefs ->
        prefs[lastUpdateCheckMsKey] ?: 0L
    }

    val dismissedUpdateVersionFlow: Flow<String> = context.kissaPrefs.data.map { prefs ->
        prefs[dismissedUpdateVersionKey].orEmpty()
    }

    val snoozedUpdateAtMsFlow: Flow<Long> = context.kissaPrefs.data.map { prefs ->
        prefs[snoozedUpdateAtMsKey] ?: 0L
    }

    suspend fun setWifiOnlyDownloads(enabled: Boolean) {
        context.kissaPrefs.edit { it[wifiOnlyDownloadsKey] = enabled }
    }

    suspend fun setOnboardingCompleted(completed: Boolean) {
        context.kissaPrefs.edit { it[onboardingCompletedKey] = completed }
    }

    suspend fun setLastUpdateCheckMs(timestampMs: Long) {
        context.kissaPrefs.edit { it[lastUpdateCheckMsKey] = timestampMs }
    }

    suspend fun setDismissedUpdateVersion(versionName: String, snoozedAtMs: Long = System.currentTimeMillis()) {
        context.kissaPrefs.edit {
            if (versionName.isBlank()) {
                it.remove(dismissedUpdateVersionKey)
                it.remove(snoozedUpdateAtMsKey)
            } else {
                it[dismissedUpdateVersionKey] = versionName
                it[snoozedUpdateAtMsKey] = snoozedAtMs
            }
        }
    }

    val tastePreferencesFlow: Flow<TastePreferences> = context.kissaPrefs.data.map { prefs ->
        val raw = prefs[tastePreferencesJsonKey]
        if (raw.isNullOrBlank()) {
            TastePreferences()
        } else {
            runCatching {
                val arr = JSONArray(raw)
                val ids = LinkedHashSet<String>()
                for (i in 0 until arr.length()) {
                    val id = arr.optString(i).trim()
                    if (TasteInterest.fromId(id) != null) ids += id
                }
                val upgraded = if (prefs[tasteDefaultsMigratedV2Key] != true &&
                    ids == TasteInterest.LEGACY_DEFAULT_SELECTED_IDS
                ) {
                    TasteInterest.DEFAULT_SELECTED_IDS
                } else {
                    ids
                }
                TastePreferences(selectedIds = upgraded)
            }.getOrElse { TastePreferences() }
        }
    }

    suspend fun setTastePreferences(selectedIds: Set<String>) {
        val valid = selectedIds.filter { TasteInterest.fromId(it) != null }
        val arr = JSONArray()
        valid.forEach { arr.put(it) }
        context.kissaPrefs.edit {
            it[tastePreferencesJsonKey] = arr.toString()
            it[tasteDefaultsMigratedV2Key] = true
        }
    }

    val recentMusicSearchesFlow: Flow<List<String>> = context.kissaPrefs.data.map { prefs ->
        SearchHistoryEngine.decodeJson(prefs[recentMusicSearchesKey])
    }

    val recentBookSearchesFlow: Flow<List<String>> = context.kissaPrefs.data.map { prefs ->
        SearchHistoryEngine.decodeJson(prefs[recentBookSearchesKey])
    }

    suspend fun recordMusicSearch(query: String) {
        updateSearchHistory(recentMusicSearchesKey) { SearchHistoryEngine.addQuery(it, query) }
    }

    suspend fun removeMusicSearch(query: String) {
        updateSearchHistory(recentMusicSearchesKey) { SearchHistoryEngine.removeQuery(it, query) }
    }

    suspend fun clearMusicSearches() {
        context.kissaPrefs.edit { it.remove(recentMusicSearchesKey) }
    }

    suspend fun recordBookSearch(query: String) {
        updateSearchHistory(recentBookSearchesKey) { SearchHistoryEngine.addQuery(it, query) }
    }

    suspend fun removeBookSearch(query: String) {
        updateSearchHistory(recentBookSearchesKey) { SearchHistoryEngine.removeQuery(it, query) }
    }

    suspend fun clearBookSearches() {
        context.kissaPrefs.edit { it.remove(recentBookSearchesKey) }
    }

    private suspend fun updateSearchHistory(
        key: Preferences.Key<String>,
        transform: (List<String>) -> List<String>
    ) {
        context.kissaPrefs.edit { prefs ->
            val current = SearchHistoryEngine.decodeJson(prefs[key])
            val updated = transform(current)
            if (updated.isEmpty()) prefs.remove(key) else prefs[key] = SearchHistoryEngine.encodeJson(updated)
        }
    }

    val opdsFeedsFlow: Flow<List<OpdsFeedConfig>> = context.kissaPrefs.data.map { prefs ->
        val raw = prefs[opdsFeedsJsonKey]
        if (raw.isNullOrBlank()) {
            OpdsBooksProvider.DEFAULT_PRESET_FEEDS
        } else {
            runCatching { decodeOpdsFeedsJson(raw) }
                .getOrNull()
                ?.takeIf { it.isNotEmpty() }
                ?: OpdsBooksProvider.DEFAULT_PRESET_FEEDS
        }
    }

    val navidromeConfigFlow: Flow<NavidromeConfig> = combine(
        context.kissaPrefs.data,
        credentialVault.credentialsFlow
    ) { prefs, creds ->
        NavidromeConfig(
            serverUrl = prefs[navidromeUrlKey].orEmpty(),
            username = prefs[navidromeUserKey].orEmpty(),
            password = creds.navidromePassword.ifEmpty { prefs[navidromePassKey].orEmpty() },
            enabled = prefs[navidromeEnabledKey] ?: false
        )
    }

    suspend fun setReplayGainMode(mode: ReplayGainMode) {
        context.kissaPrefs.edit { it[replayGainModeKey] = mode.name }
    }

    suspend fun setStreamCacheLimitMb(limitMb: Int) {
        context.kissaPrefs.edit { it[streamCacheLimitMbKey] = CacheLimitPolicy.normalizeLimitMb(limitMb) }
    }

    suspend fun setOpdsFeeds(feeds: List<OpdsFeedConfig>) {
        val arr = JSONArray().apply {
            feeds.forEach { f ->
                put(JSONObject().apply {
                    put("id", f.id)
                    put("title", f.title)
                    put("url", f.url)
                    put("enabled", f.enabled)
                    put("isPreset", f.isPreset)
                })
            }
        }
        context.kissaPrefs.edit { it[opdsFeedsJsonKey] = arr.toString() }
    }

    suspend fun setNavidromeConfig(config: NavidromeConfig) {
        credentialVault.saveNavidromePassword(config.password)
        context.kissaPrefs.edit {
            it[navidromeUrlKey] = config.serverUrl.trim()
            it[navidromeUserKey] = config.username.trim()
            it.remove(navidromePassKey)
            it[navidromeEnabledKey] = config.enabled
        }
    }

    private fun decodeOpdsFeedsJson(raw: String): List<OpdsFeedConfig> {
        val arr = JSONArray(raw)
        val out = mutableListOf<OpdsFeedConfig>()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val url = o.optString("url").trim().takeIf { it.isNotBlank() } ?: continue
            out += OpdsFeedConfig(
                id = o.optString("id").ifBlank { "opds_${url.hashCode().toUInt()}" },
                title = o.optString("title").ifBlank { "OPDS Feed" },
                url = url,
                enabled = o.optBoolean("enabled", true),
                isPreset = o.optBoolean("isPreset", false)
            )
        }
        return out
    }

    val surfaceModeFlow: Flow<SurfaceMode> = context.kissaPrefs.data.map { prefs ->
        val raw = prefs[surfaceModeKey]
        SurfaceMode.entries.firstOrNull { it.name == raw } ?: SurfaceMode.DAYLIGHT_STONE
    }

    val crossfadeSecondsFlow: Flow<Int> = context.kissaPrefs.data.map { prefs ->
        (prefs[crossfadeSecondsKey] ?: 0).coerceIn(0, 6)
    }

    val usbBitPerfectFlow: Flow<Boolean> = context.kissaPrefs.data.map { prefs ->
        prefs[usbBitPerfectKey] ?: false
    }

    val readerThemeFlow: Flow<ReaderSurfaceTheme> = context.kissaPrefs.data.map { prefs ->
        val raw = prefs[readerThemeKey]
        ReaderSurfaceTheme.entries.firstOrNull { it.name == raw } ?: ReaderSurfaceTheme.PAPER
    }

    val readerFontSizeFlow: Flow<Int> = context.kissaPrefs.data.map { prefs ->
        (prefs[readerFontSizeKey] ?: 17).coerceIn(14, 24)
    }

    val audiobookSpeedFlow: Flow<Float> = context.kissaPrefs.data.map { prefs ->
        (prefs[audiobookSpeedKey]?.toFloatOrNull() ?: 1.0f).coerceIn(0.8f, 2.2f)
    }

    val readAloudSpeedFlow: Flow<Float> = context.kissaPrefs.data.map { prefs ->
        (prefs[readAloudSpeedKey]?.toFloatOrNull() ?: 1.0f).coerceIn(0.75f, 2.0f)
    }

    val measuredWpmFlow: Flow<Int> = context.kissaPrefs.data.map { prefs ->
        (prefs[measuredWpmKey] ?: 220).coerceIn(80, 650)
    }

    val readerPrefsFlow: Flow<ReaderPrefs> = context.kissaPrefs.data.map { prefs ->
        val defaults = ReaderPrefs()
        val storedTurn = PageTurnStyle.entries.firstOrNull { it.name == prefs[readerTurnKey] }
        val resolvedTurn = if (prefs[readerCurlDefaultMigratedKey] != true && (storedTurn == null || storedTurn == PageTurnStyle.FLIP)) {
            PageTurnStyle.CURL
        } else {
            storedTurn ?: defaults.turnStyle
        }
        ReaderPrefs(
            font = ReaderFont.entries.firstOrNull { it.name == prefs[readerFontKey] } ?: defaults.font,
            spacing = ReaderSpacing.entries.firstOrNull { it.name == prefs[readerSpacingKey] } ?: defaults.spacing,
            margin = ReaderMargin.entries.firstOrNull { it.name == prefs[readerMarginKey] } ?: defaults.margin,
            layout = ReaderLayout.entries.firstOrNull { it.name == prefs[readerLayoutKey] } ?: defaults.layout,
            turnStyle = resolvedTurn,
            justify = prefs[readerJustifyKey] ?: defaults.justify,
            keepScreenOn = prefs[readerAwakeKey] ?: defaults.keepScreenOn,
            brightness = (prefs[readerBrightnessKey] ?: defaults.brightness),
            warmth = (prefs[readerWarmthKey] ?: defaults.warmth).coerceIn(0f, 1f),
            volumeKeysTurnPages = prefs[readerVolKeysKey] ?: defaults.volumeKeysTurnPages,
            leftHandedTapZones = prefs[readerLeftHandedKey] ?: defaults.leftHandedTapZones
        )
    }

    suspend fun setReaderPrefs(value: ReaderPrefs) {
        context.kissaPrefs.edit {
            it[readerCurlDefaultMigratedKey] = true
            it[readerFontKey] = value.font.name
            it[readerSpacingKey] = value.spacing.name
            it[readerMarginKey] = value.margin.name
            it[readerLayoutKey] = value.layout.name
            it[readerTurnKey] = value.turnStyle.name
            it[readerJustifyKey] = value.justify
            it[readerAwakeKey] = value.keepScreenOn
            it[readerBrightnessKey] = value.brightness
            it[readerWarmthKey] = value.warmth.coerceIn(0f, 1f)
            it[readerVolKeysKey] = value.volumeKeysTurnPages
            it[readerLeftHandedKey] = value.leftHandedTapZones
        }
    }

    /** The exact place in a book, down to the character, which the progress table does not hold. */
    suspend fun exactReaderPosition(bookId: String): ReadingPosition? {
        val raw = context.kissaPrefs.data.first()[stringPreferencesKey("reader_pos_$bookId")] ?: return null
        val parts = raw.split(':').mapNotNull { it.toIntOrNull() }
        return if (parts.size == 3) ReadingPosition(parts[0], parts[1], parts[2]) else null
    }

    suspend fun setExactReaderPosition(bookId: String, position: ReadingPosition) {
        context.kissaPrefs.edit {
            it[stringPreferencesKey("reader_pos_$bookId")] =
                "${position.chapter}:${position.item}:${position.charOffset}"
        }
    }

    suspend fun setSurfaceMode(mode: SurfaceMode) {
        context.kissaPrefs.edit { it[surfaceModeKey] = mode.name }
    }

    suspend fun setCrossfadeSeconds(seconds: Int) {
        context.kissaPrefs.edit { it[crossfadeSecondsKey] = seconds.coerceIn(0, 6) }
    }

    suspend fun setUsbBitPerfect(enabled: Boolean) {
        context.kissaPrefs.edit { it[usbBitPerfectKey] = enabled }
    }

    suspend fun setReaderTheme(theme: ReaderSurfaceTheme) {
        context.kissaPrefs.edit { it[readerThemeKey] = theme.name }
    }

    suspend fun setReaderFontSizeSp(sizeSp: Int) {
        context.kissaPrefs.edit { it[readerFontSizeKey] = sizeSp.coerceIn(14, 24) }
    }

    suspend fun setAudiobookSpeed(speed: Float) {
        context.kissaPrefs.edit { it[audiobookSpeedKey] = speed.coerceIn(0.8f, 2.2f).toString() }
    }

    suspend fun setReadAloudSpeed(speed: Float) {
        context.kissaPrefs.edit { it[readAloudSpeedKey] = speed.coerceIn(0.75f, 2.0f).toString() }
    }

    suspend fun recordMeasuredReadingPace(sampleWpm: Int) {
        val clampedSample = sampleWpm.coerceIn(80, 650)
        context.kissaPrefs.edit { prefs ->
            val current = (prefs[measuredWpmKey] ?: 220).coerceIn(80, 650)
            // Exponential smoothing blends recent measured pages without sudden jumps.
            val blended = ((current * 0.7f) + (clampedSample * 0.3f)).toInt().coerceIn(80, 650)
            prefs[measuredWpmKey] = blended
        }
    }

    suspend fun resetMeasuredReadingPace() {
        context.kissaPrefs.edit { it[measuredWpmKey] = 220 }
    }

    val listeningLogsFlow: Flow<List<ListeningLogEntry>> =
        db.listeningLogDao().observeRecentLogs().map { rows ->
            rows.map {
                ListeningLogEntry(
                    id = it.id,
                    trackId = it.trackId,
                    title = it.title,
                    artist = it.artist,
                    album = it.album,
                    catalogNumber = it.catalogNumber,
                    sourceType = SourceType.entries.firstOrNull { s -> s.name == it.sourceType } ?: SourceType.LOCAL,
                    codecLabel = it.codecLabel,
                    playedAtMs = it.playedAtMs,
                    durationPlayedMs = it.durationPlayedMs,
                    note = it.note
                )
            }
        }

    val savedYtmTracksFlow: Flow<List<Track>> =
        db.savedYtmTrackDao().observeSavedTracks().map { rows ->
            rows.map {
                Track(
                    id = it.id,
                    title = it.title,
                    artist = it.artist,
                    album = it.album,
                    catalogNumber = it.catalogNumber,
                    sideCode = it.sideCode,
                    durationMs = it.durationMs,
                    sourceType = SourceType.YTM,
                    mediaUri = "ytm://${it.videoId}",
                    artworkUri = it.artworkUri,
                    codecLabel = "OPUS / AAC",
                    formatShort = "YTM CRATE",
                    yearLabel = it.album.ifBlank { "YT MUSIC" },
                    linerNote = "Saved to your Shabeki crate from YouTube Music.",
                    ytmVideoId = it.videoId
                )
            }
        }

    val savedHiResTracksFlow: Flow<List<Track>> =
        db.savedHiResTrackDao().observeSavedTracks().map { rows ->
            rows.map {
                Track(
                    id = it.id,
                    title = it.title,
                    artist = it.artist,
                    album = it.album,
                    catalogNumber = it.catalogNumber,
                    sideCode = it.sideCode,
                    durationMs = it.durationMs,
                    sourceType = SourceType.ARCHIVE_ORG,
                    mediaUri = it.mediaUri,
                    artworkUri = it.artworkUri,
                    codecLabel = it.codecLabel,
                    formatShort = it.codecLabel,
                    yearLabel = it.yearLabel,
                    linerNote = it.linerNote
                )
            }
        }

    val favoriteTrackIdsFlow: Flow<Set<String>> =
        db.favoriteTrackDao().observeFavoriteIds().map { it.toHashSet() }

    val savedBooksFlow: Flow<List<BookItem>> =
        db.savedBookDao().observeSavedBooks().map { rows ->
            rows.map { row ->
                val type = BookMediaType.entries.firstOrNull { it.name == row.mediaType } ?: BookMediaType.EBOOK
                val decodedChapters = decodeChaptersJson(row.chaptersJson)
                BookItem(
                    id = row.id,
                    archiveId = row.archiveId,
                    title = row.title,
                    author = row.author,
                    mediaType = type,
                    description = row.description,
                    coverUri = row.coverUri,
                    yearLabel = row.yearLabel,
                    language = row.language,
                    sourceFormat = row.sourceFormat,
                    downloadUrl = row.downloadUrl,
                    localFilePath = row.localFilePath,
                    externalUrl = row.externalUrl,
                    availabilityNote = row.availabilityNote,
                    chapterCount = row.chapterCount.coerceAtLeast(decodedChapters.size),
                    totalDurationMs = row.totalDurationMs,
                    fileSizeBytes = row.fileSizeBytes,
                    narrator = row.narrator,
                    chapters = decodedChapters,
                    addedAtMs = row.addedAtMs
                )
            }
        }

    val bookProgressFlow: Flow<Map<String, BookProgress>> =
        db.bookProgressDao().observeAllProgress().map { rows ->
            rows.associate { row ->
                row.bookId to BookProgress(
                    bookId = row.bookId,
                    chapterIndex = row.chapterIndex,
                    scrollOffset = row.scrollOffset,
                    positionMs = row.positionMs,
                    progressFraction = row.progressFraction,
                    isFinished = row.isFinished,
                    totalWords = row.totalWords,
                    updatedAtMs = row.updatedAtMs
                )
            }
        }

    fun observeBookmarksForBook(bookId: String): Flow<List<BookBookmarkEntity>> =
        db.bookProgressDao().observeBookmarksForBook(bookId)

    fun observeHighlightsForBook(bookId: String): Flow<List<BookHighlightEntity>> =
        db.bookHighlightDao().observeHighlightsForBook(bookId)

    val dailyReadingStatsFlow: Flow<List<DailyReadingStat>> =
        db.dailyReadingDao().observeDailyStats().map { rows ->
            rows.map { row ->
                DailyReadingStat(
                    dateIso = row.dateIso,
                    readingSeconds = row.readingSeconds,
                    wordsRead = row.wordsRead,
                    updatedAtMs = row.updatedAtMs
                )
            }
        }

    suspend fun upsertSavedBook(book: BookItem) {
        db.savedBookDao().upsertBook(
            SavedBookEntity(
                id = book.id,
                archiveId = book.archiveId,
                title = book.title,
                author = book.author,
                mediaType = book.mediaType.name,
                description = book.description,
                coverUri = book.coverUri,
                yearLabel = book.yearLabel,
                language = book.language,
                sourceFormat = book.sourceFormat,
                downloadUrl = book.downloadUrl,
                localFilePath = book.localFilePath,
                externalUrl = book.externalUrl,
                availabilityNote = book.availabilityNote,
                chapterCount = book.chapterCount.coerceAtLeast(book.chapters.size),
                chaptersJson = encodeChaptersJson(book.chapters),
                totalDurationMs = book.totalDurationMs,
                fileSizeBytes = book.fileSizeBytes,
                narrator = book.narrator,
                addedAtMs = book.addedAtMs.takeIf { it > 0L } ?: System.currentTimeMillis()
            )
        )
    }

    suspend fun updateSavedBookLocalPath(bookId: String, localPath: String?) {
        db.savedBookDao().updateLocalPath(bookId, localPath)
    }

    suspend fun removeSavedBook(bookId: String) {
        db.savedBookDao().deleteBook(bookId)
    }

    suspend fun upsertBookProgress(progress: BookProgress) {
        val existing = db.bookProgressDao().getProgressOnce(progress.bookId)
        val totalWords = progress.totalWords.takeIf { it > 0 } ?: (existing?.totalWords ?: 0)
        val finished = progress.isFinished || (existing?.isFinished == true && progress.progressFraction >= 0.98f)
        db.bookProgressDao().upsertProgress(
            BookProgressEntity(
                bookId = progress.bookId,
                chapterIndex = progress.chapterIndex,
                scrollOffset = progress.scrollOffset,
                positionMs = progress.positionMs,
                progressFraction = if (finished) 1f else progress.progressFraction,
                isFinished = finished,
                totalWords = totalWords,
                updatedAtMs = progress.updatedAtMs.takeIf { it > 0L } ?: System.currentTimeMillis()
            )
        )
    }

    suspend fun setBookFinished(book: BookItem, finished: Boolean) {
        val existing = db.bookProgressDao().getProgressOnce(book.id)
        db.bookProgressDao().upsertProgress(
            BookProgressEntity(
                bookId = book.id,
                chapterIndex = existing?.chapterIndex ?: 0,
                scrollOffset = existing?.scrollOffset ?: 0,
                positionMs = existing?.positionMs ?: 0L,
                progressFraction = if (finished) 1f else (existing?.progressFraction?.coerceAtMost(0.95f) ?: 0f),
                isFinished = finished,
                totalWords = existing?.totalWords ?: 0,
                updatedAtMs = System.currentTimeMillis()
            )
        )
    }

    suspend fun addHighlight(
        bookId: String,
        chapterIndex: Int,
        itemIndex: Int,
        startChar: Int,
        endChar: Int,
        endItemIndex: Int,
        colorId: String,
        selectedText: String,
        note: String,
        chapterTitle: String
    ): Long {
        val now = System.currentTimeMillis()
        return db.bookHighlightDao().upsertHighlight(
            BookHighlightEntity(
                bookId = bookId,
                chapterIndex = chapterIndex,
                itemIndex = itemIndex,
                startChar = startChar,
                endChar = endChar,
                endItemIndex = endItemIndex,
                colorId = colorId,
                selectedText = selectedText,
                note = note,
                chapterTitle = chapterTitle,
                createdAtMs = now,
                updatedAtMs = now
            )
        )
    }

    suspend fun updateHighlightNote(id: Long, note: String) {
        db.bookHighlightDao().updateNote(id, note, System.currentTimeMillis())
    }

    suspend fun updateHighlightColor(id: Long, colorId: String) {
        db.bookHighlightDao().updateColor(id, colorId, System.currentTimeMillis())
    }

    suspend fun deleteHighlight(id: Long) {
        db.bookHighlightDao().deleteHighlight(id)
    }

    suspend fun recordDailyReading(dateIso: String, deltaSeconds: Long, deltaWords: Long = 0L) {
        if (deltaSeconds <= 0L && deltaWords <= 0L) return
        val now = System.currentTimeMillis()
        val existing = db.dailyReadingDao().getByDateOnce(dateIso)
        db.dailyReadingDao().upsert(
            DailyReadingEntity(
                dateIso = dateIso,
                readingSeconds = (existing?.readingSeconds ?: 0L) + deltaSeconds.coerceAtLeast(0L),
                wordsRead = (existing?.wordsRead ?: 0L) + deltaWords.coerceAtLeast(0L),
                updatedAtMs = now
            )
        )
    }

    suspend fun toggleBookmark(
        bookId: String,
        chapterIndex: Int,
        scrollOffset: Int,
        chapterTitle: String,
        excerpt: String,
        exists: Boolean
    ) {
        if (exists) {
            db.bookProgressDao().deleteBookmark(bookId, chapterIndex, scrollOffset)
        } else {
            db.bookProgressDao().insertBookmark(
                BookBookmarkEntity(
                    bookId = bookId,
                    chapterIndex = chapterIndex,
                    scrollOffset = scrollOffset,
                    chapterTitle = chapterTitle,
                    excerpt = excerpt.take(140),
                    createdAtMs = System.currentTimeMillis()
                )
            )
        }
    }

    private fun encodeChaptersJson(chapters: List<AudiobookChapter>): String {
        if (chapters.isEmpty()) return ""
        val arr = org.json.JSONArray()
        chapters.forEach { ch ->
            arr.put(
                org.json.JSONObject().apply {
                    put("index", ch.index)
                    put("title", ch.title)
                    put("streamUrl", ch.streamUrl)
                    put("durationMs", ch.durationMs)
                    put("sizeBytes", ch.sizeBytes)
                }
            )
        }
        return arr.toString()
    }

    private fun decodeChaptersJson(raw: String): List<AudiobookChapter> {
        if (raw.isBlank()) return emptyList()
        return runCatching {
            val arr = org.json.JSONArray(raw)
            (0 until arr.length()).mapNotNull { idx ->
                val obj = arr.optJSONObject(idx) ?: return@mapNotNull null
                val url = obj.optString("streamUrl").takeIf { it.isNotBlank() } ?: return@mapNotNull null
                AudiobookChapter(
                    index = obj.optInt("index", idx),
                    title = obj.optString("title", "Chapter ${idx + 1}"),
                    streamUrl = url,
                    durationMs = obj.optLong("durationMs", 300_000L),
                    sizeBytes = obj.optLong("sizeBytes", 0L)
                )
            }
        }.getOrDefault(emptyList())
    }

    val playlistsFlow: Flow<List<KissaPlaylist>> =
        combine(
            db.playlistDao().observePlaylists(),
            db.playlistDao().observeAllPlaylistTracks()
        ) { headers, allItems ->
            val byPlaylist = allItems.groupBy { it.playlistId }
            headers.map { hdr ->
                val tracks = (byPlaylist[hdr.id] ?: emptyList())
                    .sortedWith(compareBy({ it.positionIndex }, { it.addedAtMs }))
                    .map(::playlistEntityToTrack)
                KissaPlaylist(
                    id = hdr.id,
                    name = hdr.name,
                    note = hdr.note,
                    tracks = tracks,
                    updatedAtMs = hdr.updatedAtMs
                )
            }
        }

    suspend fun createPlaylist(name: String, note: String = ""): String {
        val now = System.currentTimeMillis()
        val id = "pl_${UUID.randomUUID().toString().take(8)}"
        db.playlistDao().upsertPlaylist(
            PlaylistEntity(
                id = id,
                name = name.trim().ifBlank { "Untitled Tape" },
                note = note.trim(),
                createdAtMs = now,
                updatedAtMs = now
            )
        )
        return id
    }

    suspend fun createPlaylistWithTracks(name: String, note: String = "", tracks: List<Track>): String {
        val id = UUID.randomUUID().toString()
        val now = System.currentTimeMillis()
        val cleanName = name.trim().ifBlank { "Untitled Tape" }
        db.withTransaction {
            db.playlistDao().upsertPlaylist(
                PlaylistEntity(
                    id = id,
                    name = cleanName,
                    note = note.trim(),
                    createdAtMs = now,
                    updatedAtMs = now
                )
            )
            if (tracks.isNotEmpty()) {
                val entities = tracks.distinctBy { it.id }.mapIndexed { idx, track ->
                    PlaylistTrackEntity(
                        playlistId = id,
                        trackId = track.id,
                        title = track.title,
                        artist = track.artist,
                        album = track.album,
                        catalogNumber = track.catalogNumber,
                        sideCode = track.sideCode,
                        durationMs = track.durationMs,
                        sourceType = track.sourceType.name,
                        mediaUri = com.kissa.player.data.source.NavidromeProvider.sanitizeSubsonicMediaUri(track.mediaUri),
                        artworkUri = com.kissa.player.data.source.NavidromeProvider.sanitizeSubsonicArtUri(track.artworkUri),
                        localCoverRes = track.localCoverRes,
                        albumId = track.albumId,
                        folderName = track.folderName,
                        codecLabel = track.codecLabel,
                        ytmVideoId = track.ytmVideoId,
                        positionIndex = idx,
                        addedAtMs = now
                    )
                }
                db.playlistDao().insertAllPlaylistTracks(entities)
            }
        }
        return id
    }

    suspend fun renamePlaylist(id: String, name: String, note: String = "") {
        val clean = name.trim()
        if (clean.isEmpty()) return
        db.playlistDao().updatePlaylistMeta(id, clean, note.trim(), System.currentTimeMillis())
    }

    suspend fun deletePlaylist(id: String) {
        db.playlistDao().deleteTracksForPlaylist(id)
        db.playlistDao().deletePlaylist(id)
    }

    suspend fun addTrackToPlaylist(playlistId: String, track: Track) {
        val existing = db.playlistDao().getTracksForPlaylistOnce(playlistId)
        val nextIndex = (existing.maxOfOrNull { it.positionIndex } ?: -1) + 1
        db.playlistDao().upsertPlaylistTrack(
            PlaylistTrackEntity(
                playlistId = playlistId,
                trackId = track.id,
                title = track.title,
                artist = track.artist,
                album = track.album,
                catalogNumber = track.catalogNumber,
                sideCode = track.sideCode,
                durationMs = track.durationMs,
                sourceType = track.sourceType.name,
                mediaUri = com.kissa.player.data.source.NavidromeProvider.sanitizeSubsonicMediaUri(track.mediaUri),
                artworkUri = com.kissa.player.data.source.NavidromeProvider.sanitizeSubsonicArtUri(track.artworkUri),
                localCoverRes = track.localCoverRes,
                albumId = track.albumId,
                folderName = track.folderName,
                codecLabel = track.codecLabel,
                ytmVideoId = track.ytmVideoId,
                positionIndex = nextIndex,
                addedAtMs = System.currentTimeMillis()
            )
        )
        db.playlistDao().touchPlaylist(playlistId, System.currentTimeMillis())
    }

    suspend fun removeTrackFromPlaylist(playlistId: String, trackId: String) {
        db.playlistDao().deletePlaylistTrack(playlistId, trackId)
        db.playlistDao().touchPlaylist(playlistId, System.currentTimeMillis())
    }

    suspend fun movePlaylistTrack(playlistId: String, fromIndex: Int, toIndex: Int) {
        val list = db.playlistDao().getTracksForPlaylistOnce(playlistId).toMutableList()
        if (fromIndex !in list.indices || toIndex !in list.indices || fromIndex == toIndex) return
        val item = list.removeAt(fromIndex)
        list.add(toIndex, item)
        val reindexed = list.mapIndexed { idx, row -> row.copy(positionIndex = idx) }
        db.playlistDao().replacePlaylistTracks(playlistId, reindexed)
    }

    suspend fun toggleFavorite(trackId: String): Boolean {
        val currently = db.favoriteTrackDao().isFavorite(trackId)
        if (currently) {
            db.favoriteTrackDao().deleteFavorite(trackId)
            return false
        } else {
            db.favoriteTrackDao().upsertFavorite(
                FavoriteTrackEntity(trackId = trackId, favoritedAtMs = System.currentTimeMillis())
            )
            return true
        }
    }

    suspend fun isFavorite(trackId: String): Boolean = db.favoriteTrackDao().isFavorite(trackId)

    suspend fun loadLocalAndSampleCrates(
        savedYtmTracks: List<Track>,
        savedHiResTracks: List<Track> = emptyList()
    ): List<AlbumCrate> {
        val localTracks = localProvider.loadCatalog()

        val localCrates = localTracks.groupBy { it.album }.entries.mapIndexed { idx, (albumName, tracks) ->
            val first = tracks.first()
            AlbumCrate(
                id = "local_crate_${albumName.hashCode()}",
                catalogNumber = "LOC-${(idx + 1).toString().padStart(3, '0')}",
                title = albumName,
                artist = first.artist,
                year = first.yearLabel.substringBefore(" ·").ifBlank { "LOCAL" },
                label = "LOCAL AUDIO",
                filedIn = "DEVICE STORAGE",
                catalogTag = "DEVICE",
                obiPrice = "${tracks.size} CUTS",
                description = "${tracks.size} local tracks · ${first.codecLabel}",
                artworkUri = first.artworkUri,
                tracks = tracks
            )
        }

        val ytmCrate = if (savedYtmTracks.isNotEmpty()) {
            listOf(
                AlbumCrate(
                    id = "crate_ytm_saved",
                    catalogNumber = "YTM-001",
                    title = "YouTube Music Crate",
                    artist = "Saved Online Streams",
                    year = "2026",
                    label = "INNERTUBE",
                    filedIn = "STREAM ARCHIVE",
                    catalogTag = "STREAM",
                    obiPrice = "${savedYtmTracks.size} CUTS",
                    description = "${savedYtmTracks.size} saved YouTube Music tracks",
                    artworkUri = savedYtmTracks.firstOrNull()?.artworkUri,
                    tracks = savedYtmTracks
                )
            )
        } else emptyList()

        val hiResCrates = if (savedHiResTracks.isNotEmpty()) {
            savedHiResTracks.groupBy { it.album.ifBlank { "Hi-Res FLAC Crate" } }
                .entries.mapIndexed { idx, (albumTitle, tracks) ->
                    val first = tracks.first()
                    AlbumCrate(
                        id = "crate_hires_${albumTitle.hashCode()}",
                        catalogNumber = first.catalogNumber.ifBlank { "HIRES-${idx + 1}" },
                        title = albumTitle,
                        artist = first.artist,
                        year = first.yearLabel.ifBlank { "ARCHIVE" },
                        label = "ARCHIVE.ORG",
                        filedIn = "HI-RES FLAC",
                        catalogTag = "24-BIT",
                        obiPrice = "${tracks.size} CUTS",
                        description = "${tracks.size} saved lossless tracks · ${first.codecLabel}",
                        artworkUri = first.artworkUri,
                        tracks = tracks
                    )
                }
        } else emptyList()

        return localCrates + hiResCrates + ytmCrate
    }

    suspend fun saveHiResTrackToCrate(track: Track) {
        db.savedHiResTrackDao().upsertTrack(
            SavedHiResTrackEntity(
                id = track.id,
                title = track.title,
                artist = track.artist,
                album = track.album,
                catalogNumber = track.catalogNumber,
                sideCode = track.sideCode,
                durationMs = track.durationMs,
                mediaUri = track.mediaUri,
                artworkUri = track.artworkUri,
                codecLabel = track.codecLabel,
                yearLabel = track.yearLabel,
                linerNote = track.linerNote,
                addedAtMs = System.currentTimeMillis()
            )
        )
    }

    suspend fun removeSavedHiResTrack(trackId: String) {
        db.savedHiResTrackDao().deleteTrack(trackId)
    }

    suspend fun saveYtmTrackToCrate(track: Track) {
        val videoId = track.ytmVideoId ?: return
        db.savedYtmTrackDao().upsertTrack(
            SavedYtmTrackEntity(
                id = track.id,
                title = track.title,
                artist = track.artist,
                album = track.album,
                catalogNumber = track.catalogNumber,
                sideCode = track.sideCode,
                durationMs = track.durationMs,
                artworkUri = track.artworkUri,
                videoId = videoId,
                addedAtMs = System.currentTimeMillis()
            )
        )
    }

    suspend fun removeSavedYtmTrack(trackId: String) {
        db.savedYtmTrackDao().deleteTrack(trackId)
    }

    suspend fun readTechnicalTelemetry(track: Track): String? = withContext(Dispatchers.IO) {
        when (track.sourceType) {
            SourceType.LOCAL -> localProvider.readTechnicalTelemetry(track.mediaUri)
            SourceType.YTM -> track.ytmVideoId?.let { ytmProvider.resolvedCodecFor(it) }
            SourceType.ARCHIVE_ORG, SourceType.NAVIDROME, SourceType.RADIO, SourceType.AUDIOBOOK -> track.codecLabel
        }
    }

    suspend fun logListeningSession(track: Track, durationPlayedMs: Long): Long =
        db.listeningLogDao().insertLogReturningId(
            ListeningLogEntity(
                trackId = track.id,
                title = track.title,
                artist = track.artist,
                album = track.album,
                catalogNumber = track.catalogNumber,
                sourceType = track.sourceType.name,
                codecLabel = track.codecLabel,
                playedAtMs = System.currentTimeMillis(),
                durationPlayedMs = durationPlayedMs
            )
        )

    suspend fun updateListeningSessionDuration(logId: Long, durationPlayedMs: Long) {
        if (logId > 0L) {
            db.listeningLogDao().updateDurationPlayed(logId, durationPlayedMs.coerceAtLeast(0L))
        }
    }

    suspend fun getForgottenFavoriteTracks(
        knownTracks: List<Track>,
        nowMs: Long = System.currentTimeMillis(),
        limit: Int = 20
    ): List<Track> = withContext(Dispatchers.IO) {
        val cutoffMs = nowMs - 30L * 86_400_000L
        val rows = db.listeningLogDao().queryForgottenFavorites(cutoffMs = cutoffMs, limit = limit * 2)
        val byId = knownTracks.associateBy { it.id }
        val byPair = knownTracks.associateBy {
            com.kissa.player.data.source.RecommendationEngine.normalizeTrackKey(it.title, it.artist)
        }
        rows.mapNotNull { row ->
            val src = SourceType.entries.firstOrNull { it.name == row.sourceType } ?: SourceType.YTM
            byId[row.trackId]
                ?: byPair[com.kissa.player.data.source.RecommendationEngine.normalizeTrackKey(row.title, row.artist)]
                ?: if (src == SourceType.YTM) {
                    val vid = row.trackId.removePrefix("ytm_").takeIf { it.isNotBlank() }
                    Track(
                        id = row.trackId,
                        title = row.title,
                        artist = row.artist,
                        album = row.album,
                        catalogNumber = "OLD-FAV",
                        sideCode = "FF",
                        durationMs = 210_000L,
                        sourceType = SourceType.YTM,
                        mediaUri = vid?.let { "ytm://$it" } ?: "",
                        codecLabel = "YTM AUDIO",
                        formatShort = "YTM",
                        ytmVideoId = vid
                    )
                } else null
        }.distinctBy { it.id }.take(limit)
    }

    suspend fun getCachedRelatedSongs(seedTrackId: String, limit: Int = 20): List<Track> = withContext(Dispatchers.IO) {
        db.relatedSongDao().getForSeedOnce(seedTrackId, limit).map { row ->
            val src = SourceType.entries.firstOrNull { it.name == row.sourceType } ?: SourceType.YTM
            Track(
                id = row.relatedTrackId,
                title = row.title,
                artist = row.artist,
                album = row.album,
                catalogNumber = "REL",
                sideCode = "REL",
                durationMs = row.durationMs,
                sourceType = src,
                mediaUri = row.mediaUri,
                artworkUri = row.artworkUri,
                codecLabel = src.badge,
                formatShort = src.badge,
                yearLabel = row.album,
                ytmVideoId = row.ytmVideoId,
                artistBrowseId = row.artistBrowseId
            )
        }
    }

    suspend fun cacheRelatedSongs(seedTrackId: String, tracks: List<Track>, nowMs: Long = System.currentTimeMillis()) =
        withContext(Dispatchers.IO) {
            if (tracks.isEmpty()) return@withContext
            val rows = tracks.take(25).map { t ->
                RelatedSongEntity(
                    seedTrackId = seedTrackId,
                    relatedTrackId = t.id,
                    title = t.title,
                    artist = t.artist,
                    album = t.album,
                    durationMs = t.durationMs,
                    sourceType = t.sourceType.name,
                    mediaUri = t.mediaUri,
                    artworkUri = t.artworkUri,
                    ytmVideoId = t.ytmVideoId,
                    artistBrowseId = t.artistBrowseId,
                    cachedAtMs = nowMs
                )
            }
            db.relatedSongDao().insertAllIgnore(rows)
            db.relatedSongDao().pruneOlderThan(nowMs - 14L * 86_400_000L)
        }

    suspend fun updateLogNote(id: Long, note: String) {
        db.listeningLogDao().updateNote(id, note)
    }

    suspend fun extractAlbumSeedColor(track: Track): Color? = withContext(Dispatchers.IO) {
        val bitmap: Bitmap? = when {
            track.sourceType == SourceType.LOCAL && track.mediaUri.isNotBlank() ->
                decodeBitmapViaCoil(
                    LocalAudioCoverRequest(
                        trackContentUri = track.mediaUri,
                        albumArtUri = track.artworkUri,
                        albumId = track.albumId,
                        localFilePath = track.localFilePath
                    )
                )
            !track.artworkUri.isNullOrBlank() ->
                decodeBitmapViaCoil(Uri.parse(track.artworkUri))
            else -> null
        }

        bitmap?.let { bmp ->
            val palette = Palette.from(bmp).generate()
            val rgb = palette.getMutedColor(palette.getDominantColor(0))
            if (rgb != 0) Color(rgb) else null
        }
    }

    private suspend fun decodeBitmapViaCoil(data: Any): Bitmap? {
        val loader = Coil.imageLoader(context)
        val req = ImageRequest.Builder(context)
            .data(data)
            .allowHardware(false)
            .size(160)
            .build()
        val res = loader.execute(req) as? SuccessResult ?: return null
        val drawable = res.drawable
        val bmp = Bitmap.createBitmap(
            drawable.intrinsicWidth.coerceIn(1, 160),
            drawable.intrinsicHeight.coerceIn(1, 160),
            Bitmap.Config.ARGB_8888
        )
        val canvas = android.graphics.Canvas(bmp)
        drawable.setBounds(0, 0, canvas.width, canvas.height)
        drawable.draw(canvas)
        return bmp
    }

    fun resolveCoverResId(name: String?): Int = 0

    suspend fun exportBackupJson(): String = withContext(Dispatchers.IO) {
        val payload = ShabekiBackupPayload(
            playlists = db.playlistDao().getPlaylistsOnce(),
            playlistTracks = db.playlistDao().getAllPlaylistTracksOnce(),
            favorites = db.favoriteTrackDao().getAllFavoritesOnce(),
            savedYtmTracks = db.savedYtmTrackDao().getAllSavedOnce(),
            listeningLogs = db.listeningLogDao().getAllLogsOnce(),
            savedHiResTracks = db.savedHiResTrackDao().getAllSavedOnce(),
            bookHighlights = db.bookHighlightDao().getAllHighlightsOnce(),
            tastePreferences = tastePreferencesFlow.first().selectedIds,
            notRecommendedIds = notRecommendedIdsFlow.first()
        )
        ShabekiBackupCodec.encode(payload)
    }

    suspend fun importBackupJson(rawJson: String): BackupRestoreSummary = withContext(Dispatchers.IO) {
        val payload = ShabekiBackupCodec.decode(rawJson)
        var newLogsInserted = 0
        var newHighlightsInserted = 0
        db.withTransaction {
            payload.playlists.forEach { db.playlistDao().upsertPlaylist(it) }
            if (payload.playlistTracks.isNotEmpty()) {
                db.playlistDao().insertAllPlaylistTracks(payload.playlistTracks)
            }
            if (payload.favorites.isNotEmpty()) {
                db.favoriteTrackDao().upsertAll(payload.favorites)
            }
            if (payload.savedYtmTracks.isNotEmpty()) {
                db.savedYtmTrackDao().upsertAll(payload.savedYtmTracks)
            }
            if (payload.savedHiResTracks.isNotEmpty()) {
                db.savedHiResTrackDao().upsertAll(payload.savedHiResTracks)
            }
            val existingKeys = db.listeningLogDao().getAllLogsOnce()
                .mapTo(HashSet()) { it.trackId to it.playedAtMs }
            val freshLogs = payload.listeningLogs.filter { (it.trackId to it.playedAtMs) !in existingKeys }
            if (freshLogs.isNotEmpty()) {
                db.listeningLogDao().insertAllLogs(freshLogs)
                newLogsInserted = freshLogs.size
            }
            val existingHighlightKeys = db.bookHighlightDao().getAllHighlightsOnce()
                .mapTo(HashSet()) { Triple(it.bookId, it.chapterIndex, it.itemIndex to it.startChar) }
            val freshHighlights = payload.bookHighlights.filter {
                Triple(it.bookId, it.chapterIndex, it.itemIndex to it.startChar) !in existingHighlightKeys
            }
            if (freshHighlights.isNotEmpty()) {
                db.bookHighlightDao().insertAllHighlights(freshHighlights)
                newHighlightsInserted = freshHighlights.size
            }
        }
        if (payload.tastePreferences.isNotEmpty()) {
            setTastePreferences(payload.tastePreferences)
        }
        if (payload.notRecommendedIds.isNotEmpty()) {
            context.kissaPrefs.edit { prefs ->
                val merged = decodeStringSet(prefs[notRecommendedIdsJsonKey]) + payload.notRecommendedIds
                prefs[notRecommendedIdsJsonKey] = encodeStringSet(merged)
            }
        }
        BackupRestoreSummary(
            playlistsRestored = payload.playlists.size,
            playlistTracksRestored = payload.playlistTracks.size,
            favoritesRestored = payload.favorites.size,
            savedYtmRestored = payload.savedYtmTracks.size,
            logsRestored = newLogsInserted,
            highlightsRestored = newHighlightsInserted
        )
    }

    private fun playlistEntityToTrack(row: PlaylistTrackEntity): Track {
        val source = SourceType.entries.firstOrNull { it.name == row.sourceType } ?: SourceType.LOCAL
        return Track(
            id = row.trackId,
            title = row.title,
            artist = row.artist,
            album = row.album,
            catalogNumber = row.catalogNumber,
            sideCode = row.sideCode,
            durationMs = row.durationMs,
            sourceType = source,
            mediaUri = row.mediaUri,
            artworkUri = row.artworkUri,
            localCoverRes = row.localCoverRes,
            albumId = row.albumId,
            folderName = row.folderName,
            codecLabel = row.codecLabel,
            formatShort = row.codecLabel,
            yearLabel = row.album,
            ytmVideoId = row.ytmVideoId,
            isLiveStream = source == SourceType.RADIO,
            streamChannelId = if (source == SourceType.RADIO && row.mediaUri.startsWith("rpradio://")) {
                row.mediaUri.removePrefix("rpradio://")
            } else null
        )
    }
}
