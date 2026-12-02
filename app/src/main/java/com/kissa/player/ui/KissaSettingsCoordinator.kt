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
import com.kissa.player.data.model.PlatterDeckMode
import com.kissa.player.data.model.ReaderPrefs
import com.kissa.player.data.model.ReaderSurfaceTheme
import com.kissa.player.data.model.ShabekiRoom
import com.kissa.player.data.model.SettingsSection
import com.kissa.player.data.model.SourceType
import com.kissa.player.data.model.SurfaceMode
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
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
    private val onRefreshFeaturedBooks: () -> Unit
) {
    fun selectTab(tab: MainDestination) {
        uiState.update {
            it.copy(
                activeRoom = ShabekiRoom.MUSIC,
                currentTab = tab,
                isSettingsOpen = false,
                isPlatterExpanded = false,
                isAudiobookDeckExpanded = false
            )
        }
    }

    fun selectRoom(room: ShabekiRoom) {
        uiState.update {
            it.copy(
                activeRoom = room,
                isSettingsOpen = false,
                isPlatterExpanded = false,
                isAudiobookDeckExpanded = false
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
                isAudiobookDeckExpanded = false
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
        if (enabled && repository.let { acoustics.value.usbBitPerfectRequested }) {
            scope.launch { repository.setUsbBitPerfect(false) }
        }
    }

    fun setUsbBitPerfectEnabled(enabled: Boolean) {
        acousticsEngine.setUsbBitPerfectEnabled(enabled)
        scope.launch { repository.setUsbBitPerfect(enabled) }
        uiState.update {
            it.copy(
                statusBanner = if (enabled) {
                    if (acoustics.value.usbBitPerfectSupported) {
                        "USB bit-perfect requested, EQ off. The output line shows if it is active."
                    } else {
                        "Connect a USB DAC on Android 14+ for hardware bit-perfect output"
                    }
                } else {
                    "Restored standard system audio mixer"
                }
            )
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
