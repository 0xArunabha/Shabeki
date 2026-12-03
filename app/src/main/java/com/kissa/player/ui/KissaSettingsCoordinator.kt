package com.kissa.player.ui

import com.kissa.player.audio.AcousticsEngine
import com.kissa.player.audio.KissaController
import com.kissa.player.data.KissaRepository
import com.kissa.player.data.model.AcousticsState
import com.kissa.player.data.model.CrateFilter
import com.kissa.player.data.model.CrateSort
import com.kissa.player.data.model.CrateViewMode
import com.kissa.player.data.model.DostoyDestination
import com.kissa.player.data.model.MainDestination
import com.kissa.player.data.model.NavidromeConfig
import com.kissa.player.data.model.OpdsFeedConfig
import com.kissa.player.data.model.PlatterDeckMode
import com.kissa.player.data.model.ReaderPrefs
import com.kissa.player.data.model.ReaderSurfaceTheme
import com.kissa.player.data.model.ReplayGainMode
import com.kissa.player.data.model.ScrobbleConfig
import com.kissa.player.data.model.SettingsSection
import com.kissa.player.data.model.ShabekiRoom
import com.kissa.player.data.model.SourceType
import com.kissa.player.data.model.SurfaceMode
import com.kissa.player.data.source.CacheLimitPolicy
import com.kissa.player.data.source.MonthlyLedgerEngine
import com.kissa.player.data.source.NavidromeProvider
import com.kissa.player.data.source.OpdsBooksProvider
import com.kissa.player.data.source.ScrobbleClient
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

internal class KissaSettingsCoordinator(
    private val scope: CoroutineScope,
    private val uiState: MutableStateFlow<KissaUiState>,
    private val repository: KissaRepository,
    private val controller: KissaController,
    private val acousticsEngine: AcousticsEngine,
    private val acoustics: StateFlow<AcousticsState>,
    private val surfaceMode: StateFlow<SurfaceMode>,
    private val navidromeProvider: NavidromeProvider,
    private val scrobbleClient: ScrobbleClient,
    private val onRefreshFeaturedBooks: () -> Unit
) {
    fun selectTab(tab: MainDestination) {
        uiState.update {
            it.copy(
                activeRoom = ShabekiRoom.MUSIC,
                currentTab = tab,
                isSettingsOpen = false,
                isPlatterExpanded = false,
                isAudiobookDeckExpanded = false,
                selectedBookForDetail = null
            )
        }
    }

    fun selectRoom(room: ShabekiRoom) {
        uiState.update {
            it.copy(
                activeRoom = room,
                isSettingsOpen = false,
                isPlatterExpanded = false,
                isAudiobookDeckExpanded = false,
                selectedBookForDetail = null
            )
        }
        if (room == ShabekiRoom.DOSTOY &&
            (uiState.value.featuredAudiobooks.isEmpty() ||
                uiState.value.featuredEbooks.isEmpty() ||
                uiState.value.modernEssentialBooks.isEmpty()) &&
            !uiState.value.isLoadingFeaturedBooks
        ) {
            onRefreshFeaturedBooks()
        }
    }

    fun selectDostoyTab(tab: DostoyDestination) {
        uiState.update {
            it.copy(
                activeRoom = ShabekiRoom.DOSTOY,
                dostoyTab = tab,
                isSettingsOpen = false,
                isPlatterExpanded = false,
                isAudiobookDeckExpanded = false,
                selectedBookForDetail = null
            )
        }
    }

    fun openActiveDeck(isAudiobookActive: Boolean) {
        if (isAudiobookActive) {
            uiState.update { it.copy(isAudiobookDeckExpanded = true, isPlatterExpanded = false) }
        } else {
            openPlatter()
        }
    }

    fun openPlatter() {
        uiState.update { it.copy(isPlatterExpanded = true, isAudiobookDeckExpanded = false, isSettingsOpen = false) }
    }

    fun closePlatter() {
        uiState.update { it.copy(isPlatterExpanded = false) }
    }

    fun openSettings(section: SettingsSection = SettingsSection.OVERVIEW) {
        uiState.update {
            it.copy(
                isSettingsOpen = true,
                settingsSection = section,
                isPlatterExpanded = false,
                isAudiobookDeckExpanded = false
            )
        }
    }

    fun closeSettings() {
        uiState.update { it.copy(isSettingsOpen = false) }
    }

    fun setSettingsSection(section: SettingsSection) {
        uiState.update { it.copy(settingsSection = section) }
    }

    fun openCrateWith(filter: CrateFilter, viewMode: CrateViewMode = CrateViewMode.SONGS) {
        uiState.update {
            it.copy(
                activeRoom = ShabekiRoom.MUSIC,
                currentTab = MainDestination.CRATE,
                crateFilter = filter,
                crateViewMode = viewMode,
                isSettingsOpen = false,
                isPlatterExpanded = false
            )
        }
    }

    fun toggleDeckMode() {
        uiState.update { state ->
            val next = if (state.deckMode == PlatterDeckMode.TURNTABLE) {
                PlatterDeckMode.SLEEVE
            } else {
                PlatterDeckMode.TURNTABLE
            }
            state.copy(deckMode = next)
        }
    }

    fun cycleSurfaceMode() {
        scope.launch {
            val next = when (surfaceMode.value) {
                SurfaceMode.DAYLIGHT_STONE -> SurfaceMode.KILN_CHARCOAL
                SurfaceMode.KILN_CHARCOAL -> SurfaceMode.DAYLIGHT_STONE
                SurfaceMode.AUTO -> SurfaceMode.KILN_CHARCOAL
            }
            repository.setSurfaceMode(next)
        }
    }

    fun setSurfaceMode(mode: SurfaceMode) {
        scope.launch {
            repository.setSurfaceMode(mode)
        }
    }

    fun cycleCrateSort() {
        uiState.update { state ->
            val values = CrateSort.entries
            val next = values[(values.indexOf(state.crateSort) + 1) % values.size]
            state.copy(crateSort = next)
        }
    }

    fun setEqEnabled(enabled: Boolean) {
        acousticsEngine.setEqEnabled(enabled)
        if (enabled && acoustics.value.usbBitPerfectRequested) {
            scope.launch { repository.setUsbBitPerfect(false) }
        }
    }

    fun setReplayGainMode(mode: ReplayGainMode) {
        acousticsEngine.setReplayGainMode(mode)
        scope.launch { repository.setReplayGainMode(mode) }
    }

    fun setVinylCrackle(enabled: Boolean, volume: Float) {
        val clamped = volume.coerceIn(0f, 1f)
        acousticsEngine.setVinylCrackle(enabled, clamped)
        uiState.update { it.copy(vinylCrackleEnabled = enabled, vinylCrackleVolume = clamped) }
        scope.launch { repository.setVinylCrackle(enabled, clamped) }
    }

    fun saveScrobbleConfig(config: ScrobbleConfig) {
        uiState.update { it.copy(scrobbleConfig = config, scrobbleStatusMessage = null) }
        scope.launch { repository.setScrobbleConfig(config) }
    }

    fun testScrobbleConnection(config: ScrobbleConfig) {
        uiState.update { it.copy(scrobbleConfig = config, scrobbleStatusMessage = "Testing scrobbler...") }
        scope.launch {
            repository.setScrobbleConfig(config)
            val res = scrobbleClient.testConnection(config)
            uiState.update {
                it.copy(
                    scrobbleStatusMessage = res.fold(
                        onSuccess = { msg -> "OK · $msg" },
                        onFailure = { err -> "Failed · ${err.message ?: "Auth error"}" }
                    )
                )
            }
        }
    }

    fun flushPendingScrobbles() {
        val cfg = uiState.value.scrobbleConfig
        if (!cfg.isReady) {
            uiState.update { it.copy(scrobbleStatusMessage = "Enable scrobbling & enter credentials first") }
            return
        }
        scope.launch {
            val items = repository.pendingScrobblesFlow.first()
            if (items.isEmpty()) {
                uiState.update { it.copy(scrobbleStatusMessage = "No pending scrobbles queued") }
                return@launch
            }
            val result = scrobbleClient.submitScrobbles(cfg, items)
            repository.setPendingScrobbles(result.remainingPending)
            uiState.update {
                it.copy(
                    pendingScrobbleCount = result.remainingPending.size,
                    scrobbleStatusMessage = if (result.submittedCount > 0) {
                        "Submitted ${result.submittedCount} pending scrobble(s)"
                    } else {
                        "Failed · ${result.lastError ?: "Network error"}"
                    }
                )
            }
        }
    }

    fun shiftLedgerMonth(deltaMonths: Long) {
        uiState.update {
            it.copy(selectedLedgerMonth = MonthlyLedgerEngine.shiftYearMonth(it.selectedLedgerMonth, deltaMonths))
        }
    }

    fun setStreamCacheLimitMb(limitMb: Int) {
        val normalized = CacheLimitPolicy.normalizeLimitMb(limitMb)
        uiState.update { it.copy(streamCacheLimitMb = normalized) }
        scope.launch { repository.setStreamCacheLimitMb(normalized) }
    }

    fun setWifiOnlyDownloads(enabled: Boolean) {
        uiState.update {
            it.copy(
                wifiOnlyDownloads = enabled,
                statusBanner = if (enabled) {
                    "Wi-Fi-only downloads enabled"
                } else {
                    "Downloads allowed on mobile data & Wi-Fi"
                }
            )
        }
        scope.launch { repository.setWifiOnlyDownloads(enabled) }
    }

    fun setUsbBitPerfectEnabled(enabled: Boolean) {
        acousticsEngine.setUsbBitPerfectEnabled(enabled)
        scope.launch { repository.setUsbBitPerfect(enabled) }
        uiState.update {
            it.copy(
                statusBanner = if (enabled) {
                    if (acoustics.value.usbBitPerfectSupported) {
                        "USB bit-perfect requested, EQ & ReplayGain bypassed. Check output telemetry."
                    } else {
                        "Connect a USB DAC on Android 14+ for hardware bit-perfect output"
                    }
                } else {
                    "Restored standard system audio mixer"
                }
            )
        }
    }

    fun addOpdsFeed(title: String, rawUrl: String) {
        val url = rawUrl.trim()
        if (!url.startsWith("http://", true) && !url.startsWith("https://", true)) {
            uiState.update { it.copy(statusBanner = "OPDS feed URL must start with http:// or https://") }
            return
        }
        val cleanTitle = title.trim().ifBlank { url.substringAfter("://").substringBefore('/') }
        val current = uiState.value.opdsFeeds
        if (current.any { it.url.equals(url, ignoreCase = true) }) {
            uiState.update { it.copy(statusBanner = "OPDS feed '$cleanTitle' is already added") }
            return
        }
        val updated = current + OpdsFeedConfig(
            id = "opds_${url.hashCode().toUInt()}",
            title = cleanTitle,
            url = url,
            enabled = true,
            isPreset = false
        )
        uiState.update { it.copy(opdsFeeds = updated, statusBanner = "Added OPDS feed '$cleanTitle'") }
        scope.launch { repository.setOpdsFeeds(updated) }
    }

    fun toggleOpdsFeed(id: String, enabled: Boolean) {
        val updated = uiState.value.opdsFeeds.map { if (it.id == id) it.copy(enabled = enabled) else it }
        uiState.update { it.copy(opdsFeeds = updated) }
        scope.launch { repository.setOpdsFeeds(updated) }
    }

    fun removeOpdsFeed(id: String) {
        val updated = uiState.value.opdsFeeds.filterNot { it.id == id }
            .ifEmpty { OpdsBooksProvider.DEFAULT_PRESET_FEEDS }
        uiState.update { it.copy(opdsFeeds = updated) }
        scope.launch { repository.setOpdsFeeds(updated) }
    }

    fun saveNavidromeConfig(config: NavidromeConfig) {
        val normalized = config.copy(
            serverUrl = NavidromeProvider.normalizeServerBaseUrl(config.serverUrl),
            username = config.username.trim()
        )
        uiState.update { it.copy(navidromeConfig = normalized, navidromeStatusMessage = null) }
        scope.launch { repository.setNavidromeConfig(normalized) }
    }

    fun testNavidromeConnection(config: NavidromeConfig) {
        val normalized = config.copy(
            serverUrl = NavidromeProvider.normalizeServerBaseUrl(config.serverUrl),
            username = config.username.trim()
        )
        uiState.update { it.copy(navidromeConfig = normalized, navidromeStatusMessage = "Testing connection...") }
        scope.launch {
            repository.setNavidromeConfig(normalized)
            val res = navidromeProvider.pingServer(normalized)
            uiState.update {
                it.copy(
                    navidromeStatusMessage = res.fold(
                        onSuccess = { msg -> "OK · $msg" },
                        onFailure = { err -> "Failed · ${err.message ?: "Connection error"}" }
                    )
                )
            }
        }
    }

    fun setReaderTheme(theme: ReaderSurfaceTheme) {
        scope.launch { repository.setReaderTheme(theme) }
    }

    fun changeReaderFontSize(sizeSp: Int) {
        scope.launch { repository.setReaderFontSizeSp(sizeSp.coerceIn(14, 24)) }
    }

    fun setReaderPrefs(prefs: ReaderPrefs) {
        scope.launch { repository.setReaderPrefs(prefs) }
    }

    fun recordReadingPaceSample(sampleWpm: Int) {
        scope.launch { repository.recordMeasuredReadingPace(sampleWpm) }
    }

    fun resetMeasuredReadingPace() {
        scope.launch { repository.resetMeasuredReadingPace() }
    }

    fun setAudiobookSpeed(speed: Float, currentSourceType: SourceType?) {
        val clamped = speed.coerceIn(0.8f, 2.2f)
        scope.launch { repository.setAudiobookSpeed(clamped) }
        if (currentSourceType == SourceType.AUDIOBOOK) {
            controller.applyVoiceSpeed(clamped)
        }
    }

    fun setCrossfadeSeconds(seconds: Int) {
        controller.setCrossfadeSeconds(seconds)
        scope.launch {
            repository.setCrossfadeSeconds(seconds)
        }
    }

    fun importBackupJson(rawJson: String) {
        scope.launch {
            runCatching { repository.importBackupJson(rawJson) }
                .onSuccess { summary ->
                    uiState.update {
                        it.copy(
                            statusBanner = "Imported ${summary.playlistsRestored} playlists, " +
                                "${summary.favoritesRestored} favorites, ${summary.logsRestored} new logs"
                        )
                    }
                }
                .onFailure { err ->
                    uiState.update {
                        it.copy(statusBanner = "Import failed: ${err.message ?: "Invalid backup JSON"}")
                    }
                }
        }
    }

    fun dismissBanner() {
        controller.clearPlaybackError()
        uiState.update { it.copy(statusBanner = null) }
    }
}
