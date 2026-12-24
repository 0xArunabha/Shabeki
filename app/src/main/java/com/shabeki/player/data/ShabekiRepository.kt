package com.shabeki.player.data

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.util.LruCache
import androidx.room.withTransaction
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.datastore.core.DataStore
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
import com.shabeki.player.data.db.BookBookmarkEntity
import com.shabeki.player.data.db.BookHighlightEntity
import com.shabeki.player.data.db.BookProgressEntity
import com.shabeki.player.data.db.BookShelfEntity
import com.shabeki.player.data.db.BookShelfItemEntity
import com.shabeki.player.data.db.DailyReadingEntity
import com.shabeki.player.data.db.FavoriteTrackEntity
import com.shabeki.player.data.db.ShabekiDatabase
import com.shabeki.player.data.db.ListeningLogDao
import com.shabeki.player.data.db.ListeningLogEntity
import com.shabeki.player.data.db.PlaylistEntity
import com.shabeki.player.data.db.PlaylistTrackEntity
import com.shabeki.player.data.db.RelatedSongEntity
import com.shabeki.player.data.db.SavedBookEntity
import com.shabeki.player.data.db.SavedHiResTrackEntity
import com.shabeki.player.data.db.SavedYtmTrackEntity
import com.shabeki.player.data.model.AcousticsBackupSnapshot
import com.shabeki.player.data.model.AlbumBackdropPalette
import com.shabeki.player.data.model.AudioGearProfile
import com.shabeki.player.data.model.ListenerProfile
import com.shabeki.player.data.model.SkipSignal
import com.shabeki.player.data.model.AlbumCrate
import com.shabeki.player.data.model.AudiobookChapter
import com.shabeki.player.data.model.BookItem
import com.shabeki.player.data.model.BookMediaType
import com.shabeki.player.data.model.BookProgress
import com.shabeki.player.data.model.BookShelf
import com.shabeki.player.data.model.DailyReadingStat
import com.shabeki.player.data.model.ImportBatchRecord
import com.shabeki.player.data.model.ShabekiPlaylist
import com.shabeki.player.data.model.LastSessionMode
import com.shabeki.player.data.model.LibraryLayoutMode
import com.shabeki.player.data.model.LyricsMotionStyle
import com.shabeki.player.data.model.ListeningLogEntry
import com.shabeki.player.data.source.CacheLimitPolicy
import com.shabeki.player.data.model.NavidromeConfig
import com.shabeki.player.data.model.OpdsFeedConfig
import com.shabeki.player.data.model.PageTurnStyle
import com.shabeki.player.data.model.PendingScrobble
import com.shabeki.player.data.model.ReaderFont
import com.shabeki.player.data.model.ReaderLayout
import com.shabeki.player.data.model.ReaderMargin
import com.shabeki.player.data.model.ReaderPrefs
import com.shabeki.player.data.model.ReaderSpacing
import com.shabeki.player.data.model.ReaderSurfaceTheme
import com.shabeki.player.data.model.ReadingPosition
import com.shabeki.player.data.model.ReplayGainMode
import com.shabeki.player.data.model.ScrobbleConfig
import com.shabeki.player.data.model.SourceType
import com.shabeki.player.data.model.SurfaceMode
import com.shabeki.player.data.model.Track
import com.shabeki.player.data.model.TrackResumeState
import com.shabeki.player.data.model.TasteInterest
import com.shabeki.player.data.model.TastePreferences
import com.shabeki.player.data.source.ArchiveBooksProvider
import com.shabeki.player.data.source.ArchiveOrgProvider
import com.shabeki.player.data.source.CredentialVault
import com.shabeki.player.data.source.LocalAudioCoverRequest
import com.shabeki.player.data.source.LedgerMonthLogs
import com.shabeki.player.data.source.LocalMediaProvider
import com.shabeki.player.data.source.LosslessRadioProvider
import com.shabeki.player.data.source.MonthRecordEngine
import com.shabeki.player.data.source.MonthlyLedgerEngine
import com.shabeki.player.data.source.OpdsBooksProvider
import com.shabeki.player.data.source.ScrobbleClient
import com.shabeki.player.data.source.SearchHistoryEngine
import com.shabeki.player.data.source.SecretCredentials
import com.shabeki.player.data.source.SessionResumeEngine
import com.shabeki.player.data.source.YouTubeMusicProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.transform
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

private val Context.shabekiPrefs by preferencesDataStore(name = "kissa_prefs")
private const val STARTUP_CACHE_PREFS = "kissa_startup_cache"
private const val KEY_CACHED_SURFACE_MODE = "cached_surface_mode"
private const val KEY_CACHED_ALBUM_TRACK_ID = "cached_album_track_id"
private const val KEY_CACHED_ALBUM_SEED_ARGB = "cached_album_seed_argb"
private const val KEY_CACHED_ALBUM_BL_ARGB = "cached_album_bl_argb"
private const val KEY_CACHED_ALBUM_BR_ARGB = "cached_album_br_argb"

data class StartupSnapshot(
    val surfaceMode: SurfaceMode,
    val onboardingCompleted: Boolean,
    val lastSessionMode: LastSessionMode,
    val trackResumeState: TrackResumeState?,
    val lastOpenBookId: String?,
    val cachedAlbumBackdrop: AlbumBackdropPalette? = null
)

internal object ShabekiPrefKeys {
    val usbBitPerfectKey = booleanPreferencesKey("usb_bit_perfect")
    val replayGainModeKey = stringPreferencesKey("replay_gain_mode")
    val vinylCrackleEnabledKey = booleanPreferencesKey("vinyl_crackle_enabled")
    val vinylCrackleVolumeKey = floatPreferencesKey("vinyl_crackle_volume")
    val skipSignalsJsonKey = stringPreferencesKey("listening_signals_skips_v1")
    val listenerProfileJsonKey = stringPreferencesKey("listener_profile_v1")
    val guestModePauseHistoryKey = booleanPreferencesKey("guest_mode_pause_history_v1")
    val audioGearProfilesJsonKey = stringPreferencesKey("audio_gear_profiles_v1")
    val acousticsSnapshotJsonKey = stringPreferencesKey("acoustics_snapshot_v1")
}

/**
 * Pure DataStore + DAO persistence layer for ListenerProfile, AudioGearProfiles,
 * expanded Acoustics prefs, and guest-mode history gating.
 */
internal class ProfileAndAcousticsStore(
    private val dataStore: DataStore<Preferences>,
    private val listeningLogDao: ListeningLogDao
) {
    val listenerProfileFlow: Flow<ListenerProfile> = dataStore.data.map { prefs ->
        decodeProfileFromPrefs(prefs)
    }

    val guestModePauseHistoryFlow: Flow<Boolean> = listenerProfileFlow.map { it.guestModePauseHistory }

    val audioGearProfilesFlow: Flow<List<AudioGearProfile>> = dataStore.data.map { prefs ->
        decodeGearProfiles(prefs[ShabekiPrefKeys.audioGearProfilesJsonKey])
    }

    val acousticsSnapshotFlow: Flow<AcousticsBackupSnapshot> = dataStore.data.map { prefs ->
        decodeAcousticsFromPrefs(prefs)
    }

    val skipSignalsFlow: Flow<List<SkipSignal>> = dataStore.data.map { prefs ->
        decodeSkipSignals(prefs[ShabekiPrefKeys.skipSignalsJsonKey])
    }

    suspend fun isGuestModeActive(): Boolean {
        val prefs = dataStore.data.first()
        return isGuestModeInPrefs(prefs)
    }

    suspend fun setListenerProfile(profile: ListenerProfile, nowMs: Long = System.currentTimeMillis()) {
        val normalized = profile.copy(
            displayName = profile.displayName.trim().ifBlank { "Studio Member" },
            handle = profile.handle.trim(),
            tagline = profile.tagline.trim(),
            signatureGear = profile.signatureGear.trim(),
            passSerial = profile.passSerial.trim().ifBlank { "SHB-042" },
            memberSinceMs = profile.memberSinceMs.takeIf { it > 0L } ?: nowMs,
            updatedAtMs = profile.updatedAtMs.takeIf { it > 0L } ?: nowMs
        )
        dataStore.edit { prefs ->
            prefs[ShabekiPrefKeys.listenerProfileJsonKey] = ShabekiBackupCodec.encodeListenerProfile(normalized).toString()
            prefs[ShabekiPrefKeys.guestModePauseHistoryKey] = normalized.guestModePauseHistory
        }
    }

    suspend fun setGuestModePauseHistory(paused: Boolean, nowMs: Long = System.currentTimeMillis()) {
        dataStore.edit { prefs ->
            val current = decodeProfileFromPrefs(prefs)
            val updated = current.copy(
                guestModePauseHistory = paused,
                memberSinceMs = current.memberSinceMs.takeIf { it > 0L } ?: nowMs,
                updatedAtMs = nowMs
            )
            prefs[ShabekiPrefKeys.listenerProfileJsonKey] = ShabekiBackupCodec.encodeListenerProfile(updated).toString()
            prefs[ShabekiPrefKeys.guestModePauseHistoryKey] = paused
        }
    }

    suspend fun upsertAudioGearProfile(profile: AudioGearProfile, nowMs: Long = System.currentTimeMillis()) {
        val normalized = profile.copy(
            id = profile.id.trim().ifBlank { "gear_${UUID.randomUUID().toString().take(8)}" },
            name = profile.name.trim().ifBlank { "Custom Gear" },
            updatedAtMs = profile.updatedAtMs.takeIf { it > 0L } ?: nowMs
        )
        dataStore.edit { prefs ->
            val current = decodeGearProfiles(prefs[ShabekiPrefKeys.audioGearProfilesJsonKey]).toMutableList()
            val idx = current.indexOfFirst { it.id == normalized.id }
            if (idx >= 0) {
                current[idx] = normalized
            } else {
                current.add(normalized)
            }
            prefs[ShabekiPrefKeys.audioGearProfilesJsonKey] = ShabekiBackupCodec.encodeAudioGearProfiles(current).toString()
        }
    }

    suspend fun deleteAudioGearProfile(profileId: String) {
        val clean = profileId.trim()
        if (clean.isEmpty()) return
        dataStore.edit { prefs ->
            val current = decodeGearProfiles(prefs[ShabekiPrefKeys.audioGearProfilesJsonKey])
            val updated = current.filterNot { it.id == clean }
            prefs[ShabekiPrefKeys.audioGearProfilesJsonKey] = ShabekiBackupCodec.encodeAudioGearProfiles(updated).toString()
            val snap = decodeAcousticsFromPrefs(prefs)
            if (snap.activeGearProfileId == clean) {
                prefs[ShabekiPrefKeys.acousticsSnapshotJsonKey] =
                    ShabekiBackupCodec.encodeAcousticsSnapshot(snap.copy(activeGearProfileId = null)).toString()
            }
        }
    }

    suspend fun setAudioGearProfiles(profiles: List<AudioGearProfile>) {
        val deduped = profiles.distinctBy { it.id }
        dataStore.edit { prefs ->
            prefs[ShabekiPrefKeys.audioGearProfilesJsonKey] = ShabekiBackupCodec.encodeAudioGearProfiles(deduped).toString()
        }
    }

    suspend fun mergeAudioGearProfiles(incoming: List<AudioGearProfile>) {
        if (incoming.isEmpty()) return
        dataStore.edit { prefs ->
            val existing = decodeGearProfiles(prefs[ShabekiPrefKeys.audioGearProfilesJsonKey]).toMutableList()
            incoming.forEach { profile ->
                val idx = existing.indexOfFirst { it.id == profile.id }
                if (idx >= 0) existing[idx] = profile else existing.add(profile)
            }
            prefs[ShabekiPrefKeys.audioGearProfilesJsonKey] = ShabekiBackupCodec.encodeAudioGearProfiles(existing).toString()
        }
    }

    suspend fun saveAcousticsSnapshot(snapshot: AcousticsBackupSnapshot) {
        dataStore.edit { prefs ->
            prefs[ShabekiPrefKeys.acousticsSnapshotJsonKey] = ShabekiBackupCodec.encodeAcousticsSnapshot(snapshot).toString()
            prefs[ShabekiPrefKeys.usbBitPerfectKey] = snapshot.usbBitPerfectRequested
            prefs[ShabekiPrefKeys.replayGainModeKey] = snapshot.replayGainMode.name
            prefs[ShabekiPrefKeys.vinylCrackleEnabledKey] = snapshot.vinylCrackleEnabled
            prefs[ShabekiPrefKeys.vinylCrackleVolumeKey] = snapshot.vinylCrackleVolume.coerceIn(0f, 1f)
        }
    }

    suspend fun setActiveGearProfileId(profileId: String?) {
        dataStore.edit { prefs ->
            val current = decodeAcousticsFromPrefs(prefs)
            val updated = current.copy(activeGearProfileId = profileId?.trim()?.takeIf { it.isNotEmpty() })
            prefs[ShabekiPrefKeys.acousticsSnapshotJsonKey] = ShabekiBackupCodec.encodeAcousticsSnapshot(updated).toString()
        }
    }

    suspend fun recordSkipSignal(track: Track, nowMs: Long = System.currentTimeMillis()): Boolean {
        val nextSignal = SkipSignal(timestampMs = nowMs, trackId = track.id, artist = track.artist)
        var recorded = false
        dataStore.edit { prefs ->
            if (isGuestModeInPrefs(prefs)) return@edit
            val current = decodeSkipSignals(prefs[ShabekiPrefKeys.skipSignalsJsonKey])
            val updated = com.shabeki.player.data.source.RecommendationEngine.appendSkipSignal(current, nextSignal)
            prefs[ShabekiPrefKeys.skipSignalsJsonKey] = encodeSkipSignals(updated)
            recorded = true
        }
        return recorded
    }

    suspend fun logListeningSession(track: Track, durationPlayedMs: Long, playedAtMs: Long = System.currentTimeMillis()): Long {
        if (isGuestModeActive()) return 0L
        return listeningLogDao.insertLogReturningId(
            ListeningLogEntity(
                trackId = track.id,
                title = track.title,
                artist = track.artist,
                album = track.album,
                catalogNumber = track.catalogNumber,
                sourceType = track.sourceType.name,
                codecLabel = track.codecLabel,
                playedAtMs = playedAtMs,
                durationPlayedMs = durationPlayedMs
            )
        )
    }

    suspend fun updateListeningSessionDuration(logId: Long, durationPlayedMs: Long) {
        if (logId > 0L && !isGuestModeActive()) {
            listeningLogDao.updateDurationPlayed(logId, durationPlayedMs.coerceAtLeast(0L))
        }
    }

    private fun isGuestModeInPrefs(prefs: Preferences): Boolean {
        prefs[ShabekiPrefKeys.guestModePauseHistoryKey]?.let { return it }
        val raw = prefs[ShabekiPrefKeys.listenerProfileJsonKey] ?: return false
        return runCatching {
            ShabekiBackupCodec.decodeListenerProfile(JSONObject(raw))?.guestModePauseHistory
        }.getOrNull() ?: false
    }

    private fun decodeProfileFromPrefs(prefs: Preferences): ListenerProfile {
        val decoded = prefs[ShabekiPrefKeys.listenerProfileJsonKey]?.let { raw ->
            runCatching { ShabekiBackupCodec.decodeListenerProfile(JSONObject(raw)) }.getOrNull()
        } ?: ListenerProfile()
        val guestOverride = prefs[ShabekiPrefKeys.guestModePauseHistoryKey]
        return if (guestOverride != null) decoded.copy(guestModePauseHistory = guestOverride) else decoded
    }

    private fun decodeGearProfiles(raw: String?): List<AudioGearProfile> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            ShabekiBackupCodec.decodeAudioGearProfiles(JSONArray(raw))
        }.getOrDefault(emptyList())
    }

    private fun decodeAcousticsFromPrefs(prefs: Preferences): AcousticsBackupSnapshot {
        val base = prefs[ShabekiPrefKeys.acousticsSnapshotJsonKey]?.let { raw ->
            runCatching { ShabekiBackupCodec.decodeAcousticsSnapshot(JSONObject(raw)) }.getOrNull()
        } ?: AcousticsBackupSnapshot()
        val usb = prefs[ShabekiPrefKeys.usbBitPerfectKey]
        val rg = prefs[ShabekiPrefKeys.replayGainModeKey]?.let { name ->
            ReplayGainMode.entries.firstOrNull { it.name == name }
        }
        val crackleEn = prefs[ShabekiPrefKeys.vinylCrackleEnabledKey]
        val crackleVol = prefs[ShabekiPrefKeys.vinylCrackleVolumeKey]?.coerceIn(0f, 1f)
        return base.copy(
            usbBitPerfectRequested = usb ?: base.usbBitPerfectRequested,
            replayGainMode = rg ?: base.replayGainMode,
            vinylCrackleEnabled = crackleEn ?: base.vinylCrackleEnabled,
            vinylCrackleVolume = crackleVol ?: base.vinylCrackleVolume
        )
    }

    companion object {
        fun decodeSkipSignals(raw: String?): List<SkipSignal> {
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

        fun encodeSkipSignals(signals: List<SkipSignal>): String {
            val arr = JSONArray()
            signals.takeLast(com.shabeki.player.data.source.RecommendationEngine.MAX_SKIP_SIGNALS).forEach { s ->
                arr.put(JSONObject().apply {
                    put("timestampMs", s.timestampMs)
                    put("trackId", s.trackId)
                    put("artist", s.artist)
                })
            }
            return arr.toString()
        }
    }
}

class ShabekiRepository(
    private val context: Context,
    val localProvider: LocalMediaProvider,
    val ytmProvider: YouTubeMusicProvider,
    val archiveOrgProvider: ArchiveOrgProvider,
    val archiveBooksProvider: ArchiveBooksProvider,
    val radioProvider: LosslessRadioProvider,
    private val db: ShabekiDatabase
) {
    private val profileAndAcousticsStore = ProfileAndAcousticsStore(context.shabekiPrefs, db.listeningLogDao())
    private val credentialVault = CredentialVault(context.noBackupFilesDir)
    private val startupCachePrefs by lazy {
        context.getSharedPreferences(STARTUP_CACHE_PREFS, Context.MODE_PRIVATE)
    }
    private val albumPaletteCache = LruCache<String, AlbumBackdropPalette>(64)

    fun peekCachedSurfaceMode(): SurfaceMode? {
        val raw = startupCachePrefs.getString(KEY_CACHED_SURFACE_MODE, null) ?: return null
        return SurfaceMode.entries.firstOrNull { it.name == raw }
    }

    private fun cacheSurfaceMode(mode: SurfaceMode) {
        startupCachePrefs.edit().putString(KEY_CACHED_SURFACE_MODE, mode.name).apply()
    }

    fun persistActiveAlbumBackdrop(trackId: String, palette: AlbumBackdropPalette?) {
        val editor = startupCachePrefs.edit()
        if (palette == null) {
            if (startupCachePrefs.getString(KEY_CACHED_ALBUM_TRACK_ID, null) == trackId) {
                editor.remove(KEY_CACHED_ALBUM_TRACK_ID)
                    .remove(KEY_CACHED_ALBUM_SEED_ARGB)
                    .remove(KEY_CACHED_ALBUM_BL_ARGB)
                    .remove(KEY_CACHED_ALBUM_BR_ARGB)
                    .apply()
            }
            return
        }
        albumPaletteCache.put(trackId, palette)
        editor.putString(KEY_CACHED_ALBUM_TRACK_ID, trackId)
            .putInt(KEY_CACHED_ALBUM_SEED_ARGB, palette.seed.toArgb())
            .putInt(KEY_CACHED_ALBUM_BL_ARGB, palette.bottomLeft.toArgb())
            .putInt(KEY_CACHED_ALBUM_BR_ARGB, palette.bottomRight.toArgb())
            .apply()
    }

    suspend fun readStartupSnapshot(): StartupSnapshot = withContext(Dispatchers.IO) {
        val prefs = context.shabekiPrefs.data.first()
        val surfaceMode = SurfaceMode.entries.firstOrNull {
            it.name == prefs[surfaceModeKey]
        } ?: SurfaceMode.DAYLIGHT_STONE
        cacheSurfaceMode(surfaceMode)
        val trackResume = prefs[trackResumeJsonKey]?.let(SessionResumeEngine::decodeTrackResume)
        val cachedBackdrop = trackResume?.currentTrack?.id?.let { resumeTrackId ->
            if (startupCachePrefs.getString(KEY_CACHED_ALBUM_TRACK_ID, null) == resumeTrackId &&
                startupCachePrefs.contains(KEY_CACHED_ALBUM_SEED_ARGB)
            ) {
                val seed = Color(startupCachePrefs.getInt(KEY_CACHED_ALBUM_SEED_ARGB, 0))
                val bl = Color(startupCachePrefs.getInt(KEY_CACHED_ALBUM_BL_ARGB, 0))
                val br = Color(startupCachePrefs.getInt(KEY_CACHED_ALBUM_BR_ARGB, 0))
                AlbumBackdropPalette(seed = seed, bottomLeft = bl, bottomRight = br).also {
                    albumPaletteCache.put(resumeTrackId, it)
                }
            } else {
                null
            }
        }
        StartupSnapshot(
            surfaceMode = surfaceMode,
            onboardingCompleted = prefs[onboardingCompletedKey] ?: false,
            lastSessionMode = LastSessionMode.entries.firstOrNull {
                it.name == prefs[lastSessionModeKey]
            } ?: LastSessionMode.NONE,
            trackResumeState = trackResume,
            lastOpenBookId = prefs[lastOpenBookIdKey]?.takeIf { it.isNotBlank() },
            cachedAlbumBackdrop = cachedBackdrop
        )
    }
    private val surfaceModeKey = stringPreferencesKey("surface_mode")
    private val crossfadeSecondsKey = intPreferencesKey("crossfade_seconds")
    private val usbBitPerfectKey = ShabekiPrefKeys.usbBitPerfectKey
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
    private val replayGainModeKey = ShabekiPrefKeys.replayGainModeKey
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
    private val vinylCrackleEnabledKey = ShabekiPrefKeys.vinylCrackleEnabledKey
    private val vinylCrackleVolumeKey = ShabekiPrefKeys.vinylCrackleVolumeKey
    private val scrobbleEnabledKey = booleanPreferencesKey("scrobble_enabled")
    private val scrobbleLbTokenKey = stringPreferencesKey("scrobble_lb_token")
    private val importBatchesJsonKey = stringPreferencesKey("import_batches_json_v1")
    private val libraryLayoutModeKey = stringPreferencesKey("library_layout_mode_v1")
    private val lyricsMotionStyleKey = stringPreferencesKey("lyrics_motion_style_v1")
    private val lyricsFocusModeKey = booleanPreferencesKey("lyrics_focus_mode_v1")
    private val lyricsRomanizationEnabledKey = booleanPreferencesKey("lyrics_romanization_enabled_v1")
    private val liveLyricsPillEnabledKey = booleanPreferencesKey("live_lyrics_pill_enabled_v1")
    private val floatingLyricsEnabledKey = booleanPreferencesKey("floating_lyrics_enabled_v1")
    private val scrobbleLfmKeyKey = stringPreferencesKey("scrobble_lfm_key")
    private val scrobbleLfmSecretKey = stringPreferencesKey("scrobble_lfm_secret")
    private val scrobbleLfmSessionKey = stringPreferencesKey("scrobble_lfm_session")
    private val pendingScrobblesJsonKey = stringPreferencesKey("pending_scrobbles_json")
    private val skipSignalsJsonKey = ShabekiPrefKeys.skipSignalsJsonKey
    private val notRecommendedIdsJsonKey = stringPreferencesKey("not_recommended_songs_v1")
    private val autoplayEnabledKey = booleanPreferencesKey("autoplay_enabled_v1")

    val listenerProfileFlow: Flow<ListenerProfile> = profileAndAcousticsStore.listenerProfileFlow

    val guestModePauseHistoryFlow: Flow<Boolean> = profileAndAcousticsStore.guestModePauseHistoryFlow

    val audioGearProfilesFlow: Flow<List<AudioGearProfile>> = profileAndAcousticsStore.audioGearProfilesFlow

    val acousticsSnapshotFlow: Flow<AcousticsBackupSnapshot> = profileAndAcousticsStore.acousticsSnapshotFlow

    suspend fun isGuestModePauseHistoryActive(): Boolean = profileAndAcousticsStore.isGuestModeActive()

    suspend fun setListenerProfile(profile: ListenerProfile) =
        profileAndAcousticsStore.setListenerProfile(profile)

    suspend fun setGuestModePauseHistory(paused: Boolean) =
        profileAndAcousticsStore.setGuestModePauseHistory(paused)

    suspend fun upsertAudioGearProfile(profile: AudioGearProfile) =
        profileAndAcousticsStore.upsertAudioGearProfile(profile)

    suspend fun deleteAudioGearProfile(profileId: String) =
        profileAndAcousticsStore.deleteAudioGearProfile(profileId)

    suspend fun setAudioGearProfiles(profiles: List<AudioGearProfile>) =
        profileAndAcousticsStore.setAudioGearProfiles(profiles)

    suspend fun saveAcousticsSnapshot(snapshot: AcousticsBackupSnapshot) =
        profileAndAcousticsStore.saveAcousticsSnapshot(snapshot)

    suspend fun setActiveGearProfileId(profileId: String?) =
        profileAndAcousticsStore.setActiveGearProfileId(profileId)

    val lastSessionModeFlow: Flow<LastSessionMode> = context.shabekiPrefs.data.map { prefs ->
        LastSessionMode.entries.firstOrNull { it.name == prefs[lastSessionModeKey] } ?: LastSessionMode.NONE
    }

    val trackResumeStateFlow: Flow<TrackResumeState?> = context.shabekiPrefs.data.map { prefs ->
        prefs[trackResumeJsonKey]?.let(SessionResumeEngine::decodeTrackResume)
    }

    val lastOpenBookIdFlow: Flow<String?> = context.shabekiPrefs.data.map { prefs ->
        prefs[lastOpenBookIdKey]?.takeIf { it.isNotBlank() }
    }

    val bookMusicPairingsFlow: Flow<Map<String, String>> = context.shabekiPrefs.data.map { prefs ->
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

    val vinylCrackleEnabledFlow: Flow<Boolean> = context.shabekiPrefs.data.map { prefs ->
        prefs[vinylCrackleEnabledKey] ?: false
    }

    val vinylCrackleVolumeFlow: Flow<Float> = context.shabekiPrefs.data.map { prefs ->
        (prefs[vinylCrackleVolumeKey] ?: 0.25f).coerceIn(0f, 1f)
    }

    val scrobbleConfigFlow: Flow<ScrobbleConfig> = combine(
        context.shabekiPrefs.data,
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

    val pendingScrobblesFlow: Flow<List<PendingScrobble>> = context.shabekiPrefs.data.map { prefs ->
        val raw = prefs[pendingScrobblesJsonKey].orEmpty()
        if (raw.isBlank()) emptyList() else ScrobbleClient.decodePendingScrobbles(raw)
    }

    val skipSignalsFlow: Flow<List<SkipSignal>> = profileAndAcousticsStore.skipSignalsFlow

    val notRecommendedIdsFlow: Flow<Set<String>> = context.shabekiPrefs.data.map { prefs ->
        decodeStringSet(prefs[notRecommendedIdsJsonKey])
    }

    val autoplayEnabledFlow: Flow<Boolean> = context.shabekiPrefs.data.map { prefs ->
        prefs[autoplayEnabledKey] ?: true
    }

    val libraryLayoutModeFlow: Flow<LibraryLayoutMode> = context.shabekiPrefs.data.map { prefs ->
        LibraryLayoutMode.entries.firstOrNull { it.name == prefs[libraryLayoutModeKey] }
            ?: LibraryLayoutMode.LIST
    }

    val importBatchesFlow: Flow<List<ImportBatchRecord>> = context.shabekiPrefs.data.map { prefs ->
        decodeImportBatches(prefs[importBatchesJsonKey])
    }

    suspend fun setLibraryLayoutMode(mode: LibraryLayoutMode) {
        context.shabekiPrefs.edit { it[libraryLayoutModeKey] = mode.name }
    }

    suspend fun setAutoplayEnabled(enabled: Boolean) {
        context.shabekiPrefs.edit { it[autoplayEnabledKey] = enabled }
    }

    suspend fun recordSkipSignal(track: Track, nowMs: Long = System.currentTimeMillis()) {
        profileAndAcousticsStore.recordSkipSignal(track, nowMs)
    }

    suspend fun markNotRecommended(trackId: String) {
        val clean = trackId.trim()
        if (clean.isEmpty()) return
        context.shabekiPrefs.edit { prefs ->
            val updated = decodeStringSet(prefs[notRecommendedIdsJsonKey]).toMutableSet().apply { add(clean) }
            prefs[notRecommendedIdsJsonKey] = encodeStringSet(updated)
        }
    }

    suspend fun unmarkNotRecommended(trackId: String) {
        val clean = trackId.trim()
        if (clean.isEmpty()) return
        context.shabekiPrefs.edit { prefs ->
            val updated = decodeStringSet(prefs[notRecommendedIdsJsonKey]).toMutableSet().apply { remove(clean) }
            prefs[notRecommendedIdsJsonKey] = encodeStringSet(updated)
        }
    }

    private fun decodeSkipSignals(raw: String?): List<SkipSignal> =
        ProfileAndAcousticsStore.decodeSkipSignals(raw)

    private fun encodeSkipSignals(signals: List<SkipSignal>): String =
        ProfileAndAcousticsStore.encodeSkipSignals(signals)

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

    private fun decodeImportBatches(raw: String?): List<ImportBatchRecord> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val batchId = o.optString("batchId").takeIf { it.isNotBlank() } ?: continue
                    val plIdsArr = o.optJSONArray("playlistIds") ?: JSONArray()
                    val ytmIdsArr = o.optJSONArray("addedSavedYtmIds") ?: JSONArray()
                    add(
                        ImportBatchRecord(
                            batchId = batchId,
                            platform = o.optString("platform", ""),
                            label = o.optString("label", "Imported"),
                            timestampMs = o.optLong("timestampMs", 0L),
                            playlistIds = List(plIdsArr.length()) { idx -> plIdsArr.optString(idx) }.filter { it.isNotBlank() },
                            addedSavedYtmIds = List(ytmIdsArr.length()) { idx -> ytmIdsArr.optString(idx) }.filter { it.isNotBlank() }
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun encodeImportBatches(items: List<ImportBatchRecord>): String {
        val arr = JSONArray()
        items.takeLast(40).forEach { b ->
            arr.put(JSONObject().apply {
                put("batchId", b.batchId)
                put("platform", b.platform)
                put("label", b.label)
                put("timestampMs", b.timestampMs)
                put("playlistIds", JSONArray(b.playlistIds))
                put("addedSavedYtmIds", JSONArray(b.addedSavedYtmIds))
            })
        }
        return arr.toString()
    }

    suspend fun setLastSessionMode(mode: LastSessionMode) {
        context.shabekiPrefs.edit { it[lastSessionModeKey] = mode.name }
    }

    suspend fun saveTrackResumeState(state: TrackResumeState) {
        val json = SessionResumeEngine.encodeTrackResume(state)
        context.shabekiPrefs.edit {
            it[trackResumeJsonKey] = json
            it[lastSessionModeKey] = LastSessionMode.TRACK.name
        }
    }

    suspend fun setLastOpenBookId(bookId: String?) {
        context.shabekiPrefs.edit {
            if (bookId.isNullOrBlank()) {
                it.remove(lastOpenBookIdKey)
            } else {
                it[lastOpenBookIdKey] = bookId
                it[lastSessionModeKey] = LastSessionMode.BOOK.name
            }
        }
    }

    suspend fun setBookPlaylistPairing(bookId: String, playlistId: String?) {
        context.shabekiPrefs.edit { prefs ->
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
        val clampedVol = volume.coerceIn(0f, 1f)
        context.shabekiPrefs.edit { prefs ->
            prefs[vinylCrackleEnabledKey] = enabled
            prefs[vinylCrackleVolumeKey] = clampedVol
            prefs[ShabekiPrefKeys.acousticsSnapshotJsonKey]?.let { raw ->
                runCatching { ShabekiBackupCodec.decodeAcousticsSnapshot(JSONObject(raw)) }.getOrNull()?.let { snap ->
                    prefs[ShabekiPrefKeys.acousticsSnapshotJsonKey] = ShabekiBackupCodec.encodeAcousticsSnapshot(
                        snap.copy(vinylCrackleEnabled = enabled, vinylCrackleVolume = clampedVol)
                    ).toString()
                }
            }
        }
    }

    suspend fun setScrobbleConfig(config: ScrobbleConfig) {
        credentialVault.saveScrobbleSecrets(
            listenBrainzToken = config.listenBrainzToken,
            lastFmApiKey = config.lastFmApiKey,
            lastFmSecret = config.lastFmSecret,
            lastFmSessionKey = config.lastFmSessionKey
        )
        context.shabekiPrefs.edit {
            it[scrobbleEnabledKey] = config.enabled
            it.remove(scrobbleLbTokenKey)
            it.remove(scrobbleLfmKeyKey)
            it.remove(scrobbleLfmSecretKey)
            it.remove(scrobbleLfmSessionKey)
        }
    }

    suspend fun migrateSensitiveCredentialsToDeviceOnlyStore() {
        val prefs = context.shabekiPrefs.data.first()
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
            context.shabekiPrefs.edit {
                it.remove(navidromePassKey)
                it.remove(scrobbleLbTokenKey)
                it.remove(scrobbleLfmKeyKey)
                it.remove(scrobbleLfmSecretKey)
                it.remove(scrobbleLfmSessionKey)
            }
        }
    }

    suspend fun setPendingScrobbles(items: List<PendingScrobble>) {
        context.shabekiPrefs.edit {
            it[pendingScrobblesJsonKey] = ScrobbleClient.encodePendingScrobbles(items)
        }
    }

    val replayGainModeFlow: Flow<ReplayGainMode> = context.shabekiPrefs.data.map { prefs ->
        val raw = prefs[replayGainModeKey]
        ReplayGainMode.entries.firstOrNull { it.name == raw } ?: ReplayGainMode.TRACK
    }

    val lyricsMotionStyleFlow: Flow<LyricsMotionStyle> = context.shabekiPrefs.data.map { prefs ->
        val raw = prefs[lyricsMotionStyleKey]
        LyricsMotionStyle.entries.firstOrNull { it.name == raw } ?: LyricsMotionStyle.SMOOTH
    }

    suspend fun setLyricsMotionStyle(style: LyricsMotionStyle) {
        context.shabekiPrefs.edit { it[lyricsMotionStyleKey] = style.name }
    }

    val lyricsFocusModeFlow: Flow<Boolean> = context.shabekiPrefs.data.map { prefs ->
        prefs[lyricsFocusModeKey] ?: false
    }

    suspend fun setLyricsFocusMode(enabled: Boolean) {
        context.shabekiPrefs.edit { it[lyricsFocusModeKey] = enabled }
    }

    val lyricsRomanizationEnabledFlow: Flow<Boolean> = context.shabekiPrefs.data.map { prefs ->
        prefs[lyricsRomanizationEnabledKey] ?: true
    }

    suspend fun setLyricsRomanizationEnabled(enabled: Boolean) {
        context.shabekiPrefs.edit { it[lyricsRomanizationEnabledKey] = enabled }
    }

    val liveLyricsPillEnabledFlow: Flow<Boolean> = context.shabekiPrefs.data.map { prefs ->
        prefs[liveLyricsPillEnabledKey] ?: (android.os.Build.VERSION.SDK_INT >= 36)
    }

    suspend fun setLiveLyricsPillEnabled(enabled: Boolean) {
        context.shabekiPrefs.edit { it[liveLyricsPillEnabledKey] = enabled }
    }

    val floatingLyricsEnabledFlow: Flow<Boolean> = context.shabekiPrefs.data.map { prefs ->
        prefs[floatingLyricsEnabledKey] ?: false
    }

    suspend fun setFloatingLyricsEnabled(enabled: Boolean) {
        context.shabekiPrefs.edit { it[floatingLyricsEnabledKey] = enabled }
    }

    val streamCacheLimitMbFlow: Flow<Int> = context.shabekiPrefs.data.map { prefs ->
        CacheLimitPolicy.normalizeLimitMb(prefs[streamCacheLimitMbKey] ?: CacheLimitPolicy.DEFAULT_LIMIT_MB)
    }

    val wifiOnlyDownloadsFlow: Flow<Boolean> = context.shabekiPrefs.data.map { prefs ->
        prefs[wifiOnlyDownloadsKey] ?: true
    }

    val onboardingCompletedFlow: Flow<Boolean> = context.shabekiPrefs.data.map { prefs ->
        prefs[onboardingCompletedKey] ?: false
    }

    val lastUpdateCheckMsFlow: Flow<Long> = context.shabekiPrefs.data.map { prefs ->
        prefs[lastUpdateCheckMsKey] ?: 0L
    }

    val dismissedUpdateVersionFlow: Flow<String> = context.shabekiPrefs.data.map { prefs ->
        prefs[dismissedUpdateVersionKey].orEmpty()
    }

    val snoozedUpdateAtMsFlow: Flow<Long> = context.shabekiPrefs.data.map { prefs ->
        prefs[snoozedUpdateAtMsKey] ?: 0L
    }

    suspend fun setWifiOnlyDownloads(enabled: Boolean) {
        context.shabekiPrefs.edit { it[wifiOnlyDownloadsKey] = enabled }
    }

    suspend fun setOnboardingCompleted(completed: Boolean) {
        context.shabekiPrefs.edit { it[onboardingCompletedKey] = completed }
    }

    suspend fun setLastUpdateCheckMs(timestampMs: Long) {
        context.shabekiPrefs.edit { it[lastUpdateCheckMsKey] = timestampMs }
    }

    suspend fun setDismissedUpdateVersion(versionName: String, snoozedAtMs: Long = System.currentTimeMillis()) {
        context.shabekiPrefs.edit {
            if (versionName.isBlank()) {
                it.remove(dismissedUpdateVersionKey)
                it.remove(snoozedUpdateAtMsKey)
            } else {
                it[dismissedUpdateVersionKey] = versionName
                it[snoozedUpdateAtMsKey] = snoozedAtMs
            }
        }
    }

    val tastePreferencesFlow: Flow<TastePreferences> = context.shabekiPrefs.data.map { prefs ->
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
        context.shabekiPrefs.edit {
            it[tastePreferencesJsonKey] = arr.toString()
            it[tasteDefaultsMigratedV2Key] = true
        }
    }

    val recentMusicSearchesFlow: Flow<List<String>> = context.shabekiPrefs.data.map { prefs ->
        SearchHistoryEngine.decodeJson(prefs[recentMusicSearchesKey])
    }

    val recentBookSearchesFlow: Flow<List<String>> = context.shabekiPrefs.data.map { prefs ->
        SearchHistoryEngine.decodeJson(prefs[recentBookSearchesKey])
    }

    suspend fun recordMusicSearch(query: String) {
        updateSearchHistory(recentMusicSearchesKey) { SearchHistoryEngine.addQuery(it, query) }
    }

    suspend fun removeMusicSearch(query: String) {
        updateSearchHistory(recentMusicSearchesKey) { SearchHistoryEngine.removeQuery(it, query) }
    }

    suspend fun clearMusicSearches() {
        context.shabekiPrefs.edit { it.remove(recentMusicSearchesKey) }
    }

    suspend fun recordBookSearch(query: String) {
        updateSearchHistory(recentBookSearchesKey) { SearchHistoryEngine.addQuery(it, query) }
    }

    suspend fun removeBookSearch(query: String) {
        updateSearchHistory(recentBookSearchesKey) { SearchHistoryEngine.removeQuery(it, query) }
    }

    suspend fun clearBookSearches() {
        context.shabekiPrefs.edit { it.remove(recentBookSearchesKey) }
    }

    private suspend fun updateSearchHistory(
        key: Preferences.Key<String>,
        transform: (List<String>) -> List<String>
    ) {
        context.shabekiPrefs.edit { prefs ->
            val current = SearchHistoryEngine.decodeJson(prefs[key])
            val updated = transform(current)
            if (updated.isEmpty()) prefs.remove(key) else prefs[key] = SearchHistoryEngine.encodeJson(updated)
        }
    }

    val opdsFeedsFlow: Flow<List<OpdsFeedConfig>> = context.shabekiPrefs.data.map { prefs ->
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
        context.shabekiPrefs.data,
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
        context.shabekiPrefs.edit { prefs ->
            prefs[replayGainModeKey] = mode.name
            prefs[ShabekiPrefKeys.acousticsSnapshotJsonKey]?.let { raw ->
                runCatching { ShabekiBackupCodec.decodeAcousticsSnapshot(JSONObject(raw)) }.getOrNull()?.let { snap ->
                    prefs[ShabekiPrefKeys.acousticsSnapshotJsonKey] = ShabekiBackupCodec.encodeAcousticsSnapshot(
                        snap.copy(replayGainMode = mode)
                    ).toString()
                }
            }
        }
    }

    suspend fun setStreamCacheLimitMb(limitMb: Int) {
        context.shabekiPrefs.edit { it[streamCacheLimitMbKey] = CacheLimitPolicy.normalizeLimitMb(limitMb) }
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
        context.shabekiPrefs.edit { it[opdsFeedsJsonKey] = arr.toString() }
    }

    suspend fun setNavidromeConfig(config: NavidromeConfig) {
        credentialVault.saveNavidromePassword(config.password)
        context.shabekiPrefs.edit {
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

    val surfaceModeFlow: Flow<SurfaceMode> = context.shabekiPrefs.data.map { prefs ->
        val raw = prefs[surfaceModeKey]
        SurfaceMode.entries.firstOrNull { it.name == raw } ?: SurfaceMode.DAYLIGHT_STONE
    }

    val crossfadeSecondsFlow: Flow<Int> = context.shabekiPrefs.data.map { prefs ->
        (prefs[crossfadeSecondsKey] ?: 0).coerceIn(0, 6)
    }

    val usbBitPerfectFlow: Flow<Boolean> = context.shabekiPrefs.data.map { prefs ->
        prefs[usbBitPerfectKey] ?: false
    }

    val readerThemeFlow: Flow<ReaderSurfaceTheme> = context.shabekiPrefs.data.map { prefs ->
        val raw = prefs[readerThemeKey]
        ReaderSurfaceTheme.entries.firstOrNull { it.name == raw } ?: ReaderSurfaceTheme.PAPER
    }

    val readerFontSizeFlow: Flow<Int> = context.shabekiPrefs.data.map { prefs ->
        (prefs[readerFontSizeKey] ?: 17).coerceIn(14, 24)
    }

    val audiobookSpeedFlow: Flow<Float> = context.shabekiPrefs.data.map { prefs ->
        (prefs[audiobookSpeedKey]?.toFloatOrNull() ?: 1.0f).coerceIn(0.8f, 2.2f)
    }

    val readAloudSpeedFlow: Flow<Float> = context.shabekiPrefs.data.map { prefs ->
        (prefs[readAloudSpeedKey]?.toFloatOrNull() ?: 1.0f).coerceIn(0.75f, 2.0f)
    }

    val measuredWpmFlow: Flow<Int> = context.shabekiPrefs.data.map { prefs ->
        (prefs[measuredWpmKey] ?: 220).coerceIn(80, 650)
    }

    val readerPrefsFlow: Flow<ReaderPrefs> = context.shabekiPrefs.data.map { prefs ->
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
        context.shabekiPrefs.edit {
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
        val raw = context.shabekiPrefs.data.first()[stringPreferencesKey("reader_pos_$bookId")] ?: return null
        val parts = raw.split(':').mapNotNull { it.toIntOrNull() }
        return if (parts.size == 3) ReadingPosition(parts[0], parts[1], parts[2]) else null
    }

    suspend fun setExactReaderPosition(bookId: String, position: ReadingPosition) {
        context.shabekiPrefs.edit {
            it[stringPreferencesKey("reader_pos_$bookId")] =
                "${position.chapter}:${position.item}:${position.charOffset}"
        }
    }

    suspend fun setSurfaceMode(mode: SurfaceMode) {
        cacheSurfaceMode(mode)
        context.shabekiPrefs.edit { it[surfaceModeKey] = mode.name }
    }

    suspend fun setCrossfadeSeconds(seconds: Int) {
        context.shabekiPrefs.edit { it[crossfadeSecondsKey] = seconds.coerceIn(0, 6) }
    }

    suspend fun setUsbBitPerfect(enabled: Boolean) {
        context.shabekiPrefs.edit { prefs ->
            prefs[usbBitPerfectKey] = enabled
            prefs[ShabekiPrefKeys.acousticsSnapshotJsonKey]?.let { raw ->
                runCatching { ShabekiBackupCodec.decodeAcousticsSnapshot(JSONObject(raw)) }.getOrNull()?.let { snap ->
                    prefs[ShabekiPrefKeys.acousticsSnapshotJsonKey] = ShabekiBackupCodec.encodeAcousticsSnapshot(
                        snap.copy(usbBitPerfectRequested = enabled)
                    ).toString()
                }
            }
        }
    }

    suspend fun setReaderTheme(theme: ReaderSurfaceTheme) {
        context.shabekiPrefs.edit { it[readerThemeKey] = theme.name }
    }

    suspend fun setReaderFontSizeSp(sizeSp: Int) {
        context.shabekiPrefs.edit { it[readerFontSizeKey] = sizeSp.coerceIn(14, 24) }
    }

    suspend fun setAudiobookSpeed(speed: Float) {
        context.shabekiPrefs.edit { it[audiobookSpeedKey] = speed.coerceIn(0.8f, 2.2f).toString() }
    }

    suspend fun setReadAloudSpeed(speed: Float) {
        context.shabekiPrefs.edit { it[readAloudSpeedKey] = speed.coerceIn(0.75f, 2.0f).toString() }
    }

    suspend fun recordMeasuredReadingPace(sampleWpm: Int) {
        val clampedSample = sampleWpm.coerceIn(80, 650)
        context.shabekiPrefs.edit { prefs ->
            val current = (prefs[measuredWpmKey] ?: 220).coerceIn(80, 650)
            // Exponential smoothing blends recent measured pages without sudden jumps.
            val blended = ((current * 0.7f) + (clampedSample * 0.3f)).toInt().coerceIn(80, 650)
            prefs[measuredWpmKey] = blended
        }
    }

    suspend fun resetMeasuredReadingPace() {
        context.shabekiPrefs.edit { it[measuredWpmKey] = 220 }
    }

    val listeningLogsFlow: Flow<List<ListeningLogEntry>> =
        db.listeningLogDao().observeRecentLogs().map { rows -> rows.map { it.toEntry() } }

    /**
     * Every play of [yearMonth]; [listeningLogsFlow] only holds the latest hundred. A song that is
     * playing saves its progress every few seconds, so after the first answer a new one comes at
     * most every fifteen.
     */
    fun observeLedgerMonth(yearMonth: String): Flow<LedgerMonthLogs> {
        val (startMs, endMs) = MonthRecordEngine.monthBounds(yearMonth)
            ?: return flowOf(LedgerMonthLogs(yearMonth, emptyList(), 0L))
        val previousMs = MonthRecordEngine.monthBounds(MonthlyLedgerEngine.shiftYearMonth(yearMonth, -1L))
        return db.listeningLogDao().observeLogsBetween(startMs, endMs)
            .conflate()
            .transform { rows ->
                val before = previousMs?.let { (from, to) -> db.listeningLogDao().listeningMsBetween(from, to) } ?: 0L
                emit(LedgerMonthLogs(yearMonth, rows.map { it.toEntry() }, before))
                delay(15_000L)
            }
            .flowOn(Dispatchers.Default)
    }

    private fun ListeningLogEntity.toEntry() = ListeningLogEntry(
        id = id,
        trackId = trackId,
        title = title,
        artist = artist,
        album = album,
        catalogNumber = catalogNumber,
        sourceType = SourceType.entries.firstOrNull { it.name == sourceType } ?: SourceType.LOCAL,
        codecLabel = codecLabel,
        playedAtMs = playedAtMs,
        durationPlayedMs = durationPlayedMs,
        note = note
    )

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
                    formatShort = "YT Music",
                    yearLabel = it.album.ifBlank { "YT Music" },
                    linerNote = "Saved from YouTube Music.",
                    ytmVideoId = it.videoId
                )
            }
        }

    val savedHiResTracksFlow: Flow<List<Track>> =
        db.savedHiResTrackDao().observeSavedTracks().map { rows ->
            rows.map {
                ArchiveOrgProvider.attachCachedFlacSpec(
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

    val allBookmarksFlow: Flow<List<BookBookmarkEntity>> =
        db.bookProgressDao().observeAllBookmarks()

    val allHighlightsFlow: Flow<List<BookHighlightEntity>> =
        db.bookHighlightDao().observeAllHighlights()

    val bookShelvesFlow: Flow<List<BookShelf>> =
        combine(
            db.bookShelfDao().observeShelves(),
            db.bookShelfDao().observeAllShelfItems(),
            savedBooksFlow
        ) { headers, allItems, savedBooks ->
            val savedById = savedBooks.associateBy { it.id }
            val itemsByShelf = allItems.groupBy { it.shelfId }
            headers.map { hdr ->
                val books = (itemsByShelf[hdr.id] ?: emptyList())
                    .sortedWith(compareBy({ it.positionIndex }, { it.addedAtMs }))
                    .map { item ->
                        savedById[item.bookId] ?: shelfItemEntityToBook(item)
                    }
                BookShelf(
                    id = hdr.id,
                    name = hdr.name,
                    note = hdr.note,
                    books = books,
                    createdAtMs = hdr.createdAtMs,
                    updatedAtMs = hdr.updatedAtMs
                )
            }
        }

    suspend fun createBookShelf(
        name: String,
        note: String = "",
        initialBook: BookItem? = null
    ): String {
        val now = System.currentTimeMillis()
        val id = "bshelf_${UUID.randomUUID().toString().take(8)}"
        val cleanName = name.trim().ifBlank { "Untitled shelf" }
        db.withTransaction {
            db.bookShelfDao().upsertShelf(
                BookShelfEntity(
                    id = id,
                    name = cleanName,
                    note = note.trim(),
                    createdAtMs = now,
                    updatedAtMs = now
                )
            )
            if (initialBook != null) {
                db.bookShelfDao().upsertItem(toBookShelfItemEntity(id, initialBook, 0, now))
            }
        }
        return id
    }

    suspend fun renameBookShelf(id: String, name: String, note: String = "") {
        val clean = name.trim()
        if (clean.isEmpty()) return
        db.bookShelfDao().updateShelfMeta(id, clean, note.trim(), System.currentTimeMillis())
    }

    suspend fun deleteBookShelf(id: String) {
        db.bookShelfDao().deleteShelf(id)
    }

    suspend fun toggleBookInShelf(shelfId: String, book: BookItem): Boolean {
        val now = System.currentTimeMillis()
        return db.withTransaction {
            val existing = db.bookShelfDao().getItemsForShelfOnce(shelfId)
            val alreadyIn = existing.any { it.bookId == book.id }
            if (alreadyIn) {
                db.bookShelfDao().deleteItem(shelfId, book.id)
                db.bookShelfDao().touchShelf(shelfId, now)
                false
            } else {
                val nextIndex = (existing.maxOfOrNull { it.positionIndex } ?: -1) + 1
                db.bookShelfDao().upsertItem(toBookShelfItemEntity(shelfId, book, nextIndex, now))
                db.bookShelfDao().touchShelf(shelfId, now)
                true
            }
        }
    }

    suspend fun removeBookFromShelf(shelfId: String, bookId: String) {
        db.withTransaction {
            db.bookShelfDao().deleteItem(shelfId, bookId)
            db.bookShelfDao().touchShelf(shelfId, System.currentTimeMillis())
        }
    }

    suspend fun moveBookInShelf(shelfId: String, fromIndex: Int, toIndex: Int) {
        val now = System.currentTimeMillis()
        db.withTransaction {
            val list = db.bookShelfDao().getItemsForShelfOnce(shelfId).toMutableList()
            if (fromIndex !in list.indices || toIndex !in list.indices || fromIndex == toIndex) return@withTransaction
            val moved = list.removeAt(fromIndex)
            list.add(toIndex, moved)
            list.forEachIndexed { idx, row ->
                db.bookShelfDao().updateItemPosition(shelfId, row.bookId, idx)
            }
            db.bookShelfDao().touchShelf(shelfId, now)
        }
    }

    private fun toBookShelfItemEntity(
        shelfId: String,
        book: BookItem,
        positionIndex: Int,
        addedAtMs: Long
    ): BookShelfItemEntity = BookShelfItemEntity(
        shelfId = shelfId,
        bookId = book.id,
        title = book.title,
        author = book.author,
        mediaType = book.mediaType.name,
        coverUri = book.coverUri,
        yearLabel = book.yearLabel,
        language = book.language,
        sourceFormat = book.sourceFormat,
        archiveId = book.archiveId,
        downloadUrl = book.downloadUrl,
        positionIndex = positionIndex,
        addedAtMs = addedAtMs
    )

    private fun shelfItemEntityToBook(item: BookShelfItemEntity): BookItem {
        val type = BookMediaType.entries.firstOrNull { it.name == item.mediaType } ?: BookMediaType.EBOOK
        return BookItem(
            id = item.bookId,
            archiveId = item.archiveId,
            title = item.title,
            author = item.author,
            mediaType = type,
            coverUri = item.coverUri,
            yearLabel = item.yearLabel,
            language = item.language,
            sourceFormat = item.sourceFormat,
            downloadUrl = item.downloadUrl,
            addedAtMs = item.addedAtMs
        )
    }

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

    suspend fun deleteBookmark(bookId: String, chapterIndex: Int, scrollOffset: Int) {
        db.bookProgressDao().deleteBookmark(bookId, chapterIndex, scrollOffset)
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

    val playlistsFlow: Flow<List<ShabekiPlaylist>> =
        combine(
            db.playlistDao().observePlaylists(),
            db.playlistDao().observeAllPlaylistTracks()
        ) { headers, allItems ->
            val byPlaylist = allItems.groupBy { it.playlistId }
            headers.map { hdr ->
                val tracks = (byPlaylist[hdr.id] ?: emptyList())
                    .sortedWith(compareBy({ it.positionIndex }, { it.addedAtMs }))
                    .map(::playlistEntityToTrack)
                ShabekiPlaylist(
                    id = hdr.id,
                    name = hdr.name,
                    note = hdr.note,
                    tracks = tracks,
                    updatedAtMs = hdr.updatedAtMs,
                    sourcePlatform = hdr.sourcePlatform,
                    sourceUrl = hdr.sourceUrl,
                    importBatchId = hdr.importBatchId,
                    lastSyncedAtMs = hdr.lastSyncedAtMs
                )
            }
        }

    suspend fun createPlaylist(name: String, note: String = ""): String {
        val now = System.currentTimeMillis()
        val id = "pl_${UUID.randomUUID().toString().take(8)}"
        db.playlistDao().upsertPlaylist(
            PlaylistEntity(
                id = id,
                name = name.trim().ifBlank { "Untitled" },
                note = note.trim(),
                createdAtMs = now,
                updatedAtMs = now
            )
        )
        return id
    }

    suspend fun createPlaylistWithTracks(
        name: String,
        note: String = "",
        tracks: List<Track>,
        sourcePlatform: String = "",
        sourceUrl: String = "",
        importBatchId: String = "",
        lastSyncedAtMs: Long = 0L
    ): String {
        val id = UUID.randomUUID().toString()
        val now = System.currentTimeMillis()
        val cleanName = name.trim().ifBlank { "Untitled" }
        db.withTransaction {
            db.playlistDao().upsertPlaylist(
                PlaylistEntity(
                    id = id,
                    name = cleanName,
                    note = note.trim(),
                    createdAtMs = now,
                    updatedAtMs = now,
                    sourcePlatform = sourcePlatform,
                    sourceUrl = sourceUrl,
                    importBatchId = importBatchId,
                    lastSyncedAtMs = lastSyncedAtMs
                )
            )
            if (tracks.isNotEmpty()) {
                val entities = tracks.distinctBy { it.id }.mapIndexed { idx, track ->
                    toPlaylistTrackEntity(id, track, idx, now)
                }
                db.playlistDao().insertAllPlaylistTracks(entities)
            }
        }
        return id
    }

    suspend fun createMigratedPlaylist(
        name: String,
        note: String = "",
        tracks: List<Track>,
        sourcePlatform: String,
        sourceUrl: String = "",
        batchId: String = "imp_${UUID.randomUUID().toString().take(8)}",
        saveMatchedYtmToLibrary: Boolean = true,
        nowMs: Long = System.currentTimeMillis()
    ): Pair<String, ImportBatchRecord> {
        val cleanName = name.trim().ifBlank { "Imported Playlist" }
        val existingYtmIds = if (saveMatchedYtmToLibrary) {
            db.savedYtmTrackDao().getAllSavedOnce().mapTo(HashSet()) { it.id }
        } else emptySet()
        val newYtmTracks = if (saveMatchedYtmToLibrary) {
            tracks.filter {
                it.sourceType == SourceType.YTM &&
                    !it.ytmVideoId.isNullOrBlank() &&
                    it.id !in existingYtmIds
            }.distinctBy { it.id }
        } else emptyList()

        val playlistId = UUID.randomUUID().toString()
        db.withTransaction {
            db.playlistDao().upsertPlaylist(
                PlaylistEntity(
                    id = playlistId,
                    name = cleanName,
                    note = note.trim(),
                    createdAtMs = nowMs,
                    updatedAtMs = nowMs,
                    sourcePlatform = sourcePlatform,
                    sourceUrl = sourceUrl,
                    importBatchId = batchId,
                    lastSyncedAtMs = if (sourceUrl.isNotBlank()) nowMs else 0L
                )
            )
            if (tracks.isNotEmpty()) {
                val entities = tracks.distinctBy { it.id }.mapIndexed { idx, track ->
                    toPlaylistTrackEntity(playlistId, track, idx, nowMs)
                }
                db.playlistDao().insertAllPlaylistTracks(entities)
            }
            if (newYtmTracks.isNotEmpty()) {
                db.savedYtmTrackDao().upsertAll(newYtmTracks.map { t ->
                    SavedYtmTrackEntity(
                        id = t.id,
                        title = t.title,
                        artist = t.artist,
                        album = t.album,
                        catalogNumber = t.catalogNumber,
                        sideCode = t.sideCode,
                        durationMs = t.durationMs,
                        artworkUri = t.artworkUri,
                        videoId = t.ytmVideoId.orEmpty(),
                        addedAtMs = nowMs
                    )
                })
            }
        }
        val batch = ImportBatchRecord(
            batchId = batchId,
            platform = sourcePlatform,
            label = cleanName,
            timestampMs = nowMs,
            playlistIds = listOf(playlistId),
            addedSavedYtmIds = newYtmTracks.map { it.id }
        )
        context.shabekiPrefs.edit { prefs ->
            val current = decodeImportBatches(prefs[importBatchesJsonKey])
            prefs[importBatchesJsonKey] = encodeImportBatches(current + batch)
        }
        return playlistId to batch
    }

    suspend fun appendMigratedTracks(
        playlistId: String,
        incomingTracks: List<Track>,
        sourceUrl: String,
        syncedAtMs: Long = System.currentTimeMillis()
    ): Int {
        val existing = db.playlistDao().getTracksForPlaylistOnce(playlistId)
        val existingKeys = existing.mapTo(HashSet()) {
            "${it.title.trim().lowercase()}::${it.artist.trim().lowercase()}"
        }
        val existingIds = existing.mapTo(HashSet()) { it.trackId }
        val existingYtmIds = db.savedYtmTrackDao().getAllSavedOnce().mapTo(HashSet()) { it.id }

        val toAppend = incomingTracks.filter { track ->
            val key = "${track.title.trim().lowercase()}::${track.artist.trim().lowercase()}"
            track.id !in existingIds && key !in existingKeys
        }.distinctBy { it.id }

        var nextIndex = (existing.maxOfOrNull { it.positionIndex } ?: -1) + 1
        db.withTransaction {
            if (toAppend.isNotEmpty()) {
                val entities = toAppend.map { track ->
                    toPlaylistTrackEntity(playlistId, track, nextIndex++, syncedAtMs)
                }
                db.playlistDao().insertAllPlaylistTracks(entities)
                val newYtm = toAppend.filter {
                    it.sourceType == SourceType.YTM &&
                        !it.ytmVideoId.isNullOrBlank() &&
                        it.id !in existingYtmIds
                }
                if (newYtm.isNotEmpty()) {
                    db.savedYtmTrackDao().upsertAll(newYtm.map { t ->
                        SavedYtmTrackEntity(
                            id = t.id,
                            title = t.title,
                            artist = t.artist,
                            album = t.album,
                            catalogNumber = t.catalogNumber,
                            sideCode = t.sideCode,
                            durationMs = t.durationMs,
                            artworkUri = t.artworkUri,
                            videoId = t.ytmVideoId.orEmpty(),
                            addedAtMs = syncedAtMs
                        )
                    })
                }
            }
            db.playlistDao().updatePlaylistSyncMeta(
                id = playlistId,
                sourceUrl = sourceUrl,
                lastSyncedAtMs = syncedAtMs,
                updatedAtMs = syncedAtMs
            )
        }
        return toAppend.size
    }

    suspend fun updatePlaylistSyncSource(playlistId: String, sourcePlatform: String, sourceUrl: String) {
        val pl = db.playlistDao().getPlaylistsOnce().firstOrNull { it.id == playlistId } ?: return
        db.playlistDao().upsertPlaylist(
            pl.copy(
                sourcePlatform = sourcePlatform.ifBlank { pl.sourcePlatform },
                sourceUrl = sourceUrl.trim(),
                updatedAtMs = System.currentTimeMillis()
            )
        )
    }

    suspend fun undoLastImport(): Pair<Int, Int>? {
        val prefs = context.shabekiPrefs.data.first()
        val batches = decodeImportBatches(prefs[importBatchesJsonKey])
        val last = batches.lastOrNull() ?: return null
        val batchPlaylists = db.playlistDao().getPlaylistsByBatchOnce(last.batchId).map { it.id }
        val targetPlaylistIds = (last.playlistIds + batchPlaylists).distinct()
        val deletedStats = removeImportedPlaylistsAndTracks(targetPlaylistIds, last.addedSavedYtmIds)
        context.shabekiPrefs.edit {
            it[importBatchesJsonKey] = encodeImportBatches(batches.dropLast(1))
        }
        return deletedStats
    }

    suspend fun deleteImportsByPlatform(platform: String): Pair<Int, Int> {
        val prefs = context.shabekiPrefs.data.first()
        val batches = decodeImportBatches(prefs[importBatchesJsonKey])
        val matchingBatches = batches.filter { it.platform.equals(platform, ignoreCase = true) }
        val dbPlaylists = db.playlistDao().getPlaylistsBySourceOnce(platform).map { it.id }
        val playlistIds = (matchingBatches.flatMap { it.playlistIds } + dbPlaylists).distinct()
        val ytmIds = matchingBatches.flatMap { it.addedSavedYtmIds }.distinct()
        val stats = removeImportedPlaylistsAndTracks(playlistIds, ytmIds)
        context.shabekiPrefs.edit {
            it[importBatchesJsonKey] = encodeImportBatches(batches.filterNot { b -> b.platform.equals(platform, ignoreCase = true) })
        }
        return stats
    }

    suspend fun deleteAllImports(): Pair<Int, Int> {
        val prefs = context.shabekiPrefs.data.first()
        val batches = decodeImportBatches(prefs[importBatchesJsonKey])
        val dbPlaylists = db.playlistDao().getImportedPlaylistsOnce().map { it.id }
        val playlistIds = (batches.flatMap { it.playlistIds } + dbPlaylists).distinct()
        val ytmIds = batches.flatMap { it.addedSavedYtmIds }.distinct()
        val stats = removeImportedPlaylistsAndTracks(playlistIds, ytmIds)
        context.shabekiPrefs.edit {
            it[importBatchesJsonKey] = "[]"
        }
        return stats
    }

    private suspend fun removeImportedPlaylistsAndTracks(
        playlistIds: List<String>,
        candidateYtmIds: List<String>
    ): Pair<Int, Int> {
        if (playlistIds.isEmpty() && candidateYtmIds.isEmpty()) return 0 to 0
        var removedPlaylists = 0
        var removedYtm = 0
        db.withTransaction {
            playlistIds.forEach { pid ->
                if (db.playlistDao().getPlaylistsOnce().any { it.id == pid }) {
                    removedPlaylists++
                }
                db.playlistDao().deleteTracksForPlaylist(pid)
                db.playlistDao().deletePlaylist(pid)
            }
            if (candidateYtmIds.isNotEmpty()) {
                val stillReferenced = db.playlistDao().getAllPlaylistTracksOnce().mapTo(HashSet()) { it.trackId }
                candidateYtmIds.distinct().forEach { ytmId ->
                    if (ytmId !in stillReferenced) {
                        db.savedYtmTrackDao().deleteTrack(ytmId)
                        removedYtm++
                    }
                }
            }
        }
        return removedPlaylists to removedYtm
    }

    private fun toPlaylistTrackEntity(
        playlistId: String,
        track: Track,
        positionIndex: Int,
        addedAtMs: Long
    ): PlaylistTrackEntity = PlaylistTrackEntity(
        playlistId = playlistId,
        trackId = track.id,
        title = track.title,
        artist = track.artist,
        album = track.album,
        catalogNumber = track.catalogNumber,
        sideCode = track.sideCode,
        durationMs = track.durationMs,
        sourceType = track.sourceType.name,
        mediaUri = com.shabeki.player.data.source.NavidromeProvider.sanitizeSubsonicMediaUri(track.mediaUri),
        artworkUri = com.shabeki.player.data.source.NavidromeProvider.sanitizeSubsonicArtUri(track.artworkUri),
        localCoverRes = track.localCoverRes,
        albumId = track.albumId,
        folderName = track.folderName,
        codecLabel = track.codecLabel,
        ytmVideoId = track.ytmVideoId,
        positionIndex = positionIndex,
        addedAtMs = addedAtMs
    )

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
                mediaUri = com.shabeki.player.data.source.NavidromeProvider.sanitizeSubsonicMediaUri(track.mediaUri),
                artworkUri = com.shabeki.player.data.source.NavidromeProvider.sanitizeSubsonicArtUri(track.artworkUri),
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
                year = first.yearLabel.substringBefore(" ·").ifBlank { "Local" },
                label = "Local",
                filedIn = "On this phone",
                catalogTag = "Local",
                obiPrice = "${tracks.size} songs",
                description = "${tracks.size} songs on this phone",
                artworkUri = first.artworkUri,
                tracks = tracks
            )
        }

        val ytmCrate = if (savedYtmTracks.isNotEmpty()) {
            listOf(
                AlbumCrate(
                    id = "crate_ytm_saved",
                    catalogNumber = "YTM-001",
                    title = "YouTube Music",
                    artist = "Saved songs",
                    year = "2026",
                    label = "YouTube Music",
                    filedIn = "YT Music",
                    catalogTag = "YT Music",
                    obiPrice = "${savedYtmTracks.size} songs",
                    description = "${savedYtmTracks.size} saved YouTube Music songs",
                    artworkUri = savedYtmTracks.firstOrNull()?.artworkUri,
                    tracks = savedYtmTracks
                )
            )
        } else emptyList()

        val hiResCrates = if (savedHiResTracks.isNotEmpty()) {
            savedHiResTracks.groupBy { it.album.ifBlank { "Hi-res albums" } }
                .entries.mapIndexed { idx, (albumTitle, tracks) ->
                    val first = tracks.first()
                    AlbumCrate(
                        id = "crate_hires_${albumTitle.hashCode()}",
                        catalogNumber = first.catalogNumber.ifBlank { "HIRES-${idx + 1}" },
                        title = albumTitle,
                        artist = first.artist,
                        year = first.yearLabel.ifBlank { "Archive" },
                        label = "Internet Archive",
                        filedIn = "Hi-res albums",
                        catalogTag = "Hi-res",
                        obiPrice = "${tracks.size} songs",
                        description = "${tracks.size} saved hi-res songs",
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
        profileAndAcousticsStore.logListeningSession(track, durationPlayedMs)

    suspend fun updateListeningSessionDuration(logId: Long, durationPlayedMs: Long) {
        profileAndAcousticsStore.updateListeningSessionDuration(logId, durationPlayedMs)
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
            com.shabeki.player.data.source.RecommendationEngine.normalizeTrackKey(it.title, it.artist)
        }
        rows.mapNotNull { row ->
            val src = SourceType.entries.firstOrNull { it.name == row.sourceType } ?: SourceType.YTM
            byId[row.trackId]
                ?: byPair[com.shabeki.player.data.source.RecommendationEngine.normalizeTrackKey(row.title, row.artist)]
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

    suspend fun extractAlbumSeedColor(track: Track): Color? = extractAlbumBackdropPalette(track)?.seed

    suspend fun extractAlbumBackdropPalette(track: Track): AlbumBackdropPalette? = withContext(Dispatchers.IO) {
        albumPaletteCache.get(track.id)?.let { return@withContext it }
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
            val w = bmp.width.coerceAtLeast(1)
            val h = bmp.height.coerceAtLeast(1)
            val palette = Palette.from(bmp).maximumColorCount(10).generate()
            val seedRgb = palette.getMutedColor(palette.getDominantColor(0))
            if (seedRgb == 0) return@let null
            val seedColor = Color(seedRgb)

            val blRgb = if (w >= 4 && h >= 4) {
                val p = Palette.from(bmp).setRegion(0, h / 2, w / 2, h).maximumColorCount(8).generate()
                p.getDarkMutedColor(p.getMutedColor(p.getDominantColor(seedRgb)))
            } else seedRgb

            val brRgb = if (w >= 4 && h >= 4) {
                val p = Palette.from(bmp).setRegion(w / 2, h / 2, w, h).maximumColorCount(8).generate()
                p.getDarkMutedColor(p.getMutedColor(p.getDominantColor(seedRgb)))
            } else seedRgb

            AlbumBackdropPalette(
                seed = seedColor,
                bottomLeft = if (blRgb != 0) Color(blRgb) else seedColor,
                bottomRight = if (brRgb != 0) Color(brRgb) else seedColor
            ).also { albumPaletteCache.put(track.id, it) }
        }
    }

    private suspend fun decodeBitmapViaCoil(data: Any): Bitmap? {
        val loader = Coil.imageLoader(context)
        val req = ImageRequest.Builder(context)
            .data(data)
            .allowHardware(false)
            .size(96)
            .build()
        val res = loader.execute(req) as? SuccessResult ?: return null
        val drawable = res.drawable
        val bmp = Bitmap.createBitmap(
            drawable.intrinsicWidth.coerceIn(1, 96),
            drawable.intrinsicHeight.coerceIn(1, 96),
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
            notRecommendedIds = notRecommendedIdsFlow.first(),
            listenerProfile = listenerProfileFlow.first(),
            audioGearProfiles = audioGearProfilesFlow.first(),
            acousticsSnapshot = acousticsSnapshotFlow.first(),
            bookShelves = db.bookShelfDao().getShelvesOnce(),
            bookShelfItems = db.bookShelfDao().getAllShelfItemsOnce()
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
            if (payload.bookShelves.isNotEmpty()) {
                db.bookShelfDao().upsertAllShelves(payload.bookShelves)
            }
            if (payload.bookShelfItems.isNotEmpty()) {
                db.bookShelfDao().upsertAllItems(payload.bookShelfItems)
            }
        }
        if (payload.tastePreferences.isNotEmpty()) {
            setTastePreferences(payload.tastePreferences)
        }
        if (payload.notRecommendedIds.isNotEmpty()) {
            context.shabekiPrefs.edit { prefs ->
                val merged = decodeStringSet(prefs[notRecommendedIdsJsonKey]) + payload.notRecommendedIds
                prefs[notRecommendedIdsJsonKey] = encodeStringSet(merged)
            }
        }
        var listenerRestored = false
        payload.listenerProfile?.let { profile ->
            setListenerProfile(profile)
            listenerRestored = true
        }
        if (payload.audioGearProfiles.isNotEmpty()) {
            profileAndAcousticsStore.mergeAudioGearProfiles(payload.audioGearProfiles)
        }
        var acousticsRestored = false
        payload.acousticsSnapshot?.let { snapshot ->
            saveAcousticsSnapshot(snapshot)
            acousticsRestored = true
        }
        BackupRestoreSummary(
            playlistsRestored = payload.playlists.size,
            playlistTracksRestored = payload.playlistTracks.size,
            favoritesRestored = payload.favorites.size,
            savedYtmRestored = payload.savedYtmTracks.size,
            logsRestored = newLogsInserted,
            highlightsRestored = newHighlightsInserted,
            gearProfilesRestored = payload.audioGearProfiles.size,
            listenerProfileRestored = listenerRestored,
            acousticsRestored = acousticsRestored,
            bookShelvesRestored = payload.bookShelves.size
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
