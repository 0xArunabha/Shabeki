package com.shabeki.player.ui

import android.content.Context
import android.net.Uri
import com.shabeki.player.audio.AcousticsEngine
import com.shabeki.player.audio.ShabekiController
import com.shabeki.player.data.ShabekiRepository
import com.shabeki.player.data.model.AcousticsState
import com.shabeki.player.data.model.AudioGearProfile
import com.shabeki.player.data.model.CrateFilter
import com.shabeki.player.data.model.CrateSort
import com.shabeki.player.data.model.CrateViewMode
import com.shabeki.player.data.model.CrossfeedConfig
import com.shabeki.player.data.model.DostoyDestination
import com.shabeki.player.data.model.EightDRotationConfig
import com.shabeki.player.data.model.Surround3DConfig
import com.shabeki.player.data.model.ListenerProfile
import com.shabeki.player.data.model.MainDestination
import com.shabeki.player.data.model.MonoBassConfig
import com.shabeki.player.data.model.NavidromeConfig
import com.shabeki.player.data.model.OpdsFeedConfig
import com.shabeki.player.data.model.ParametricEqConfig
import com.shabeki.player.data.model.PlatterDeckMode
import com.shabeki.player.data.model.ReaderPrefs
import com.shabeki.player.data.model.ReaderSurfaceTheme
import com.shabeki.player.data.model.ReplayGainMode
import com.shabeki.player.data.model.ScrobbleConfig
import com.shabeki.player.data.model.SettingsSection
import com.shabeki.player.data.model.ShabekiRoom
import com.shabeki.player.data.model.SourceType
import com.shabeki.player.data.model.Stage3DConfig
import com.shabeki.player.data.model.Stage3DPreset
import com.shabeki.player.data.model.Stage3DWallMaterial
import com.shabeki.player.data.model.SurfaceMode
import com.shabeki.player.data.model.TapeWarmthConfig
import com.shabeki.player.data.model.VoiceClarityConfig
import com.shabeki.player.data.source.AppUpdateCheckOutcome
import com.shabeki.player.data.source.AppUpdateManager
import com.shabeki.player.data.source.AppUpdatePhase
import com.shabeki.player.data.source.CacheLimitPolicy
import com.shabeki.player.data.source.InstallerLaunchOutcome
import com.shabeki.player.data.source.MonthlyLedgerEngine
import com.shabeki.player.data.source.NavidromeProvider
import com.shabeki.player.data.source.NonRetryableUpdateDownloadException
import com.shabeki.player.data.source.OpdsBooksProvider
import com.shabeki.player.data.source.ScrobbleClient
import com.shabeki.player.data.source.hasZipMagicHeader
import com.shabeki.player.ui.screens.SURROUND_BUILT_IN_SPEAKER_BANNER
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

internal class ShabekiSettingsCoordinator(
    private val appContext: Context,
    private val scope: CoroutineScope,
    private val uiState: MutableStateFlow<ShabekiUiState>,
    private val repository: ShabekiRepository,
    private val controller: ShabekiController,
    private val acousticsEngine: AcousticsEngine,
    private val acoustics: StateFlow<AcousticsState>,
    private val surfaceMode: StateFlow<SurfaceMode>,
    private val navidromeProvider: NavidromeProvider,
    private val scrobbleClient: ScrobbleClient,
    private val appUpdateManager: AppUpdateManager,
    private val onRefreshFeaturedBooks: () -> Unit
) {
    private var updateCheckJob: Job? = null
    private var autoCheckGateJob: Job? = null
    private var updateDownloadJob: Job? = null
    private var acousticsSaveJob: Job? = null

    @Volatile
    private var coldStartUpdateScheduled: Boolean = false
    @Volatile
    private var hasCompletedAutoCheckThisSession: Boolean = false
    @Volatile
    private var pendingAutoPromptVersion: String? = null
    @Volatile
    private var lastDownloadMissingAsset: Boolean = false

    fun selectTab(tab: MainDestination) {
        uiState.update {
            it.copy(
                activeRoom = ShabekiRoom.MUSIC,
                currentTab = tab,
                isSettingsOpen = false,
                isPlatterExpanded = false,
                isLyricsStageOpen = false,
                isAudiobookDeckExpanded = false,
                selectedBookForDetail = null
            )
        }
    }

    fun selectRoom(room: ShabekiRoom) {
        uiState.update { cur ->
            val wasOnSearch = (cur.activeRoom == ShabekiRoom.MUSIC && cur.currentTab == MainDestination.SEARCH) ||
                (cur.activeRoom == ShabekiRoom.DOSTOY && cur.dostoyTab == DostoyDestination.CATALOG)
            val nextMainTab = if (wasOnSearch && room == ShabekiRoom.MUSIC) MainDestination.SEARCH else cur.currentTab
            val nextDostoyTab = if (wasOnSearch && room == ShabekiRoom.DOSTOY) DostoyDestination.CATALOG else cur.dostoyTab
            cur.copy(
                activeRoom = room,
                currentTab = nextMainTab,
                dostoyTab = nextDostoyTab,
                isSettingsOpen = false,
                isPlatterExpanded = false,
                isLyricsStageOpen = false,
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
                isLyricsStageOpen = false,
                isAudiobookDeckExpanded = false,
                selectedBookForDetail = null
            )
        }
    }

    fun openActiveDeck(isAudiobookActive: Boolean) {
        if (isAudiobookActive) {
            uiState.update { it.copy(isAudiobookDeckExpanded = true, isPlatterExpanded = false, isLyricsStageOpen = false) }
        } else {
            openPlatter()
        }
    }

    fun openPlatter() {
        uiState.update { it.copy(isPlatterExpanded = true, isAudiobookDeckExpanded = false, isSettingsOpen = false) }
    }

    fun closePlatter() {
        uiState.update { it.copy(isPlatterExpanded = false, isLyricsStageOpen = false) }
    }

    fun openSettings(section: SettingsSection = SettingsSection.OVERVIEW) {
        uiState.update {
            it.copy(
                isSettingsOpen = true,
                settingsSection = section,
                isPlatterExpanded = false,
                isLyricsStageOpen = false,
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
                isPlatterExpanded = false,
                isLyricsStageOpen = false
            )
        }
    }

    fun toggleDeckMode() {
        uiState.update { state ->
            val values = PlatterDeckMode.entries
            val next = values[(values.indexOf(state.deckMode) + 1) % values.size]
            state.copy(deckMode = next)
        }
    }

    fun setDeckMode(mode: PlatterDeckMode) {
        uiState.update { state ->
            if (state.deckMode == mode) state else state.copy(deckMode = mode)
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
        persistAcousticsSnapshot(immediate = true)
    }

    fun setBandLevel(index: Int, mb: Int) {
        acousticsEngine.setBandLevel(index, mb)
        persistAcousticsSnapshot(immediate = false)
    }

    fun applyEqPreset(name: String) {
        acousticsEngine.applyPreset(name)
        persistAcousticsSnapshot(immediate = true)
    }

    fun setBassBoost(strength: Int) {
        acousticsEngine.setBassBoost(strength)
        persistAcousticsSnapshot(immediate = false)
    }

    fun setSpeedAndPitch(speed: Float, pitch: Float) {
        controller.setPlaybackSpeedAndPitch(speed, pitch)
        persistAcousticsSnapshot(immediate = false)
    }

    fun setReplayGainMode(mode: ReplayGainMode) {
        acousticsEngine.setReplayGainMode(mode)
        persistAcousticsSnapshot(immediate = true)
    }

    fun setCompareOriginal(active: Boolean) {
        acousticsEngine.setCompareOriginal(active)
    }

    fun setLoudnessBoostDb(db: Float) {
        acousticsEngine.setLoudnessBoostDb(db)
        persistAcousticsSnapshot(immediate = false)
    }

    fun setVinylCrackle(enabled: Boolean, volume: Float) {
        val clamped = volume.coerceIn(0f, 1f)
        acousticsEngine.setVinylCrackle(enabled, clamped)
        uiState.update { it.copy(vinylCrackleEnabled = enabled, vinylCrackleVolume = clamped) }
        persistAcousticsSnapshot(immediate = false)
    }

    fun setCrossfeed(config: CrossfeedConfig) {
        watchSurroundSwitchOff { acousticsEngine.setCrossfeed(config) }
        persistAcousticsSnapshot(immediate = false)
    }

    fun setVoiceClarity(config: VoiceClarityConfig) {
        acousticsEngine.setVoiceClarity(config)
        persistAcousticsSnapshot(immediate = true)
    }

    fun setStage3DConfig(config: Stage3DConfig, immediate: Boolean = false) {
        watchSurroundSwitchOff { acousticsEngine.setStage3DConfig(config) }
        persistAcousticsSnapshot(immediate = immediate)
    }

    fun setStage3DEnabled(enabled: Boolean) {
        watchSurroundSwitchOff { acousticsEngine.setStage3DEnabled(enabled) }
        persistAcousticsSnapshot(immediate = true)
    }

    fun selectStage3DPreset(preset: Stage3DPreset) {
        watchSurroundSwitchOff { acousticsEngine.selectStage3DPreset(preset) }
        persistAcousticsSnapshot(immediate = true)
    }

    fun setStage3DWallMaterial(material: Stage3DWallMaterial) {
        acousticsEngine.setStage3DWallMaterial(material)
        persistAcousticsSnapshot(immediate = true)
    }

    fun updateStage3DParams(
        azimuthDeg: Float? = null,
        elevationDeg: Float? = null,
        width: Float? = null,
        depth: Float? = null,
        roomSize: Float? = null,
        roomAmount: Float? = null,
        wallMaterial: Stage3DWallMaterial? = null,
        speakerSafe: Boolean? = null
    ) {
        acousticsEngine.updateStage3DParams(
            azimuthDeg = azimuthDeg,
            elevationDeg = elevationDeg,
            width = width,
            depth = depth,
            roomSize = roomSize,
            roomAmount = roomAmount,
            wallMaterial = wallMaterial,
            speakerSafe = speakerSafe
        )
        persistAcousticsSnapshot(immediate = false)
    }

    fun setMonoBass(config: MonoBassConfig) {
        acousticsEngine.setMonoBass(config)
        persistAcousticsSnapshot(immediate = false)
    }

    fun setTapeWarmth(config: TapeWarmthConfig) {
        acousticsEngine.setTapeWarmth(config)
        persistAcousticsSnapshot(immediate = false)
    }

    fun setEightD(config: EightDRotationConfig) {
        watchSurroundSwitchOff { acousticsEngine.setEightD(config) }
        persistAcousticsSnapshot(immediate = false)
    }

    /**
     * Sets 3D Surround. Switching it on, picking a preset or changing a device setting saves at
     * once; slider drags are debounced. Tells the user which effects it switched off, if any.
     */
    fun setSurround3D(config: Surround3DConfig) {
        val before = acoustics.value.surround3D
        val turnedOff = acousticsEngine.setSurround3D(config)
        val structural = before.enabled != config.enabled ||
            before.preset != config.preset ||
            before.outputMode != config.outputMode ||
            before.speakerSpan != config.speakerSpan ||
            before.roomSize != config.roomSize
        persistAcousticsSnapshot(immediate = structural)
        val switchedOn = !before.isActive && acoustics.value.surround3D.isActive
        val speakerNote = SURROUND_BUILT_IN_SPEAKER_BANNER
            .takeIf { switchedOn && acoustics.value.outputDeviceType == "INTERNAL" }
        val offNote = if (turnedOff.isEmpty()) {
            null
        } else {
            val names = when (turnedOff.size) {
                1 -> turnedOff[0]
                2 -> "${turnedOff[0]} and ${turnedOff[1]}"
                else -> turnedOff.dropLast(1).joinToString(", ") + " and " + turnedOff.last()
            }
            "${names.replaceFirstChar { it.uppercase() }} turned off for 3D surround"
        }
        val message = listOfNotNull(offNote, speakerNote).joinToString(". ").ifEmpty { null }
        if (message != null) uiState.update { it.copy(statusBanner = message) }
    }

    private inline fun watchSurroundSwitchOff(change: () -> Unit) {
        val wasOn = acoustics.value.surround3D.isActive
        change()
        if (wasOn && !acoustics.value.surround3D.isActive) {
            uiState.update { it.copy(statusBanner = "3D surround turned off") }
        }
    }

    fun importAutoEqText(rawText: String, fileName: String? = null) {
        val res = acousticsEngine.importAutoEqText(rawText, fileName)
        res.onSuccess { cfg ->
            val label = acoustics.value.autoEqName ?: "AutoEQ"
            persistAcousticsSnapshot(immediate = true)
            uiState.update {
                it.copy(statusBanner = "Imported AutoEQ '$label' (${cfg.bands.size} bands)")
            }
        }.onFailure { err ->
            uiState.update {
                it.copy(statusBanner = "AutoEQ import failed: ${err.message ?: "Invalid ParametricEQ.txt"}")
            }
        }
    }

    fun clearAutoEq() {
        acousticsEngine.clearAutoEq()
        persistAcousticsSnapshot(immediate = true)
        uiState.update { it.copy(statusBanner = "Cleared AutoEQ profile") }
    }

    fun saveAudioGearProfile(
        name: String,
        outputDeviceType: String? = acoustics.value.outputDeviceType,
        autoApplyOnConnect: Boolean = true,
        existingId: String? = null
    ) {
        val cleanName = name.trim().ifBlank {
            outputDeviceType?.takeIf { it.isNotBlank() } ?: "Custom Gear"
        }
        val cleanDevType = outputDeviceType?.trim()?.takeIf { it.isNotBlank() }
        val profileId = existingId?.trim()?.takeIf { it.isNotBlank() }
            ?: "gear_${UUID.randomUUID().toString().take(8)}"
        val nowMs = System.currentTimeMillis()
        val newProfile = acousticsEngine.state.value.toGearProfile(
            id = profileId,
            name = cleanName,
            outputDeviceType = cleanDevType,
            autoApplyOnConnect = autoApplyOnConnect,
            nowMs = nowMs
        )
        scope.launch {
            if (autoApplyOnConnect && cleanDevType != null) {
                val existing = repository.audioGearProfilesFlow.first()
                val updatedList = existing
                    .filterNot { it.id == profileId }
                    .map { p ->
                        if (p.outputDeviceType.equals(cleanDevType, ignoreCase = true) && p.autoApplyOnConnect) {
                            p.copy(autoApplyOnConnect = false)
                        } else p
                    } + newProfile
                repository.setAudioGearProfiles(updatedList)
            } else {
                repository.upsertAudioGearProfile(newProfile)
            }
            acousticsEngine.setActiveGearProfileId(profileId)
            repository.saveAcousticsSnapshot(acousticsEngine.state.value.toSnapshot())
            uiState.update {
                it.copy(statusBanner = "Saved gear profile '$cleanName'")
            }
        }
    }

    fun applyAudioGearProfile(profile: AudioGearProfile) {
        acousticsEngine.applyGearProfile(profile)
        persistAcousticsSnapshot(immediate = true)
        uiState.update { it.copy(statusBanner = "Applied gear profile '${profile.name}'") }
    }

    fun toggleAudioGearAutoApply(profileId: String, autoApply: Boolean) {
        scope.launch {
            val profiles = repository.audioGearProfilesFlow.first()
            val target = profiles.firstOrNull { it.id == profileId } ?: return@launch
            val devType = target.outputDeviceType?.takeIf { it.isNotBlank() }
            val updated = profiles.map { p ->
                when {
                    p.id == profileId -> p.copy(autoApplyOnConnect = autoApply, updatedAtMs = System.currentTimeMillis())
                    autoApply && devType != null && p.outputDeviceType.equals(devType, ignoreCase = true) && p.autoApplyOnConnect ->
                        p.copy(autoApplyOnConnect = false)
                    else -> p
                }
            }
            repository.setAudioGearProfiles(updated)
        }
    }

    fun deleteAudioGearProfile(profileId: String) {
        scope.launch {
            repository.deleteAudioGearProfile(profileId)
            if (acoustics.value.activeGearProfileId == profileId) {
                acousticsEngine.setActiveGearProfileId(null)
            }
            uiState.update { it.copy(statusBanner = "Removed gear profile") }
        }
    }

    fun saveListenerProfile(
        profile: ListenerProfile,
        pickedAvatarUri: Uri? = null,
        removeAvatar: Boolean = false
    ) {
        scope.launch {
            val resolvedAvatar = when {
                pickedAvatarUri != null -> copyAvatarUriToInternalFile(pickedAvatarUri) ?: profile.avatarUri
                removeAvatar -> {
                    clearInternalAvatarFiles()
                    null
                }
                else -> profile.avatarUri
            }
            val now = System.currentTimeMillis()
            val finalProfile = profile.copy(
                avatarUri = resolvedAvatar,
                updatedAtMs = now
            )
            repository.setListenerProfile(finalProfile)
            uiState.update {
                it.copy(
                    listenerProfile = finalProfile,
                    statusBanner = "Saved profile card"
                )
            }
        }
    }

    fun updateListenerAvatar(uri: Uri?) {
        scope.launch {
            val current = uiState.value.listenerProfile
            if (uri == null) {
                clearInternalAvatarFiles()
                val updated = current.copy(avatarUri = null, updatedAtMs = System.currentTimeMillis())
                repository.setListenerProfile(updated)
                uiState.update { it.copy(listenerProfile = updated, statusBanner = "Removed photo") }
            } else {
                val copied = copyAvatarUriToInternalFile(uri)
                if (copied != null) {
                    val updated = current.copy(avatarUri = copied, updatedAtMs = System.currentTimeMillis())
                    repository.setListenerProfile(updated)
                    uiState.update { it.copy(listenerProfile = updated, statusBanner = "Updated photo") }
                } else {
                    uiState.update { it.copy(statusBanner = "Could not load selected photo") }
                }
            }
        }
    }

    fun setGuestModePauseHistory(paused: Boolean) {
        scope.launch {
            repository.setGuestModePauseHistory(paused)
            uiState.update {
                it.copy(
                    listenerProfile = it.listenerProfile.copy(guestModePauseHistory = paused),
                    statusBanner = if (paused) {
                        "Guest mode on. History is paused."
                    } else {
                        "Guest mode off. History is on."
                    }
                )
            }
        }
    }

    private suspend fun copyAvatarUriToInternalFile(uri: Uri): String? = withContext(Dispatchers.IO) {
        runCatching {
            val avatarDir = File(appContext.filesDir, AVATAR_DIR_NAME).apply { mkdirs() }
            val mime = appContext.contentResolver.getType(uri).orEmpty().lowercase()
            val ext = when {
                "png" in mime -> "png"
                "webp" in mime -> "webp"
                else -> "jpg"
            }
            val destFile = File(avatarDir, "avatar_${System.currentTimeMillis()}.$ext")
            val opened = appContext.contentResolver.openInputStream(uri) ?: return@withContext null
            var totalBytes = 0L
            opened.use { inp ->
                destFile.outputStream().use { out ->
                    val buf = ByteArray(16_384)
                    while (true) {
                        val read = inp.read(buf)
                        if (read <= 0) break
                        totalBytes += read
                        if (totalBytes > MAX_AVATAR_BYTES) {
                            destFile.delete()
                            return@withContext null
                        }
                        out.write(buf, 0, read)
                    }
                }
            }
            if (totalBytes <= 0L) {
                destFile.delete()
                return@withContext null
            }
            avatarDir.listFiles()?.forEach { f ->
                if (f.absolutePath != destFile.absolutePath) {
                    f.delete()
                }
            }
            Uri.fromFile(destFile).toString()
        }.getOrNull()
    }

    private suspend fun clearInternalAvatarFiles() = withContext(Dispatchers.IO) {
        runCatching {
            val avatarDir = File(appContext.filesDir, AVATAR_DIR_NAME)
            if (avatarDir.exists()) {
                avatarDir.listFiles()?.forEach { it.delete() }
            }
        }
    }

    private fun persistAcousticsSnapshot(immediate: Boolean) {
        acousticsSaveJob?.cancel()
        acousticsSaveJob = scope.launch {
            if (!immediate) {
                delay(220L)
            }
            repository.saveAcousticsSnapshot(acousticsEngine.state.value.toSnapshot())
        }
    }

    fun saveScrobbleConfig(config: ScrobbleConfig) {
        uiState.update { it.copy(scrobbleConfig = config, scrobbleStatusMessage = null) }
        scope.launch { repository.setScrobbleConfig(config) }
    }

    fun testScrobbleConnection(config: ScrobbleConfig) {
        uiState.update { it.copy(scrobbleConfig = config, scrobbleStatusMessage = "Testing connection…") }
        scope.launch {
            repository.setScrobbleConfig(config)
            val res = scrobbleClient.testConnection(config)
            uiState.update {
                it.copy(
                    scrobbleStatusMessage = res.fold(
                        onSuccess = { msg -> "Connected: $msg" },
                        onFailure = { err -> "Failed: ${err.message ?: "Auth error"}" }
                    )
                )
            }
        }
    }

    fun flushPendingScrobbles() {
        val cfg = uiState.value.scrobbleConfig
        if (!cfg.isReady) {
            uiState.update { it.copy(scrobbleStatusMessage = "Turn on scrobbling and enter your keys first.") }
            return
        }
        scope.launch {
            val items = repository.pendingScrobblesFlow.first()
            if (items.isEmpty()) {
                uiState.update { it.copy(scrobbleStatusMessage = "No pending scrobbles") }
                return@launch
            }
            val result = scrobbleClient.submitScrobbles(cfg, items)
            repository.setPendingScrobbles(result.remainingPending)
            uiState.update {
                it.copy(
                    pendingScrobbleCount = result.remainingPending.size,
                    scrobbleStatusMessage = if (result.submittedCount > 0) {
                        "Sent ${result.submittedCount} scrobble(s)"
                    } else {
                        "Failed: ${result.lastError ?: "Network error"}"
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
        persistAcousticsSnapshot(immediate = true)
        uiState.update {
            it.copy(
                statusBanner = if (enabled) {
                    if (acoustics.value.usbBitPerfectSupported) {
                        "Direct USB requested. Sound effects will bypass when DAC connects."
                    } else {
                        "Plug in a USB DAC on Android 14+ to use direct USB."
                    }
                } else {
                    "System audio mixer restored."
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
        uiState.update { it.copy(navidromeConfig = normalized, navidromeStatusMessage = "Testing connection…") }
        scope.launch {
            repository.setNavidromeConfig(normalized)
            val res = navidromeProvider.pingServer(normalized)
            uiState.update {
                it.copy(
                    navidromeStatusMessage = res.fold(
                        onSuccess = { msg -> "Connected: $msg" },
                        onFailure = { err -> "Failed: ${err.message ?: "Connection error"}" }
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
                    if (summary.acousticsRestored) {
                        runCatching { repository.acousticsSnapshotFlow.first() }.getOrNull()?.let { snap ->
                            acousticsEngine.applyBackupSnapshot(snap)
                        }
                    }
                    val extras = buildList {
                        if (summary.gearProfilesRestored > 0) add("${summary.gearProfilesRestored} gear profiles")
                        if (summary.listenerProfileRestored) add("profile card")
                        if (summary.bookShelvesRestored > 0) {
                            add(if (summary.bookShelvesRestored == 1) "1 book shelf" else "${summary.bookShelvesRestored} book shelves")
                        }
                    }
                    val suffix = if (extras.isNotEmpty()) ", ${extras.joinToString(", ")}" else ""
                    uiState.update {
                        it.copy(
                            statusBanner = "Imported ${summary.playlistsRestored} playlists, " +
                                "${summary.favoritesRestored} favorites, ${summary.logsRestored} new logs$suffix"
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
        uiState.update { it.copy(statusBanner = null, undoNotRecommendedTrackId = null) }
    }

    fun markColdStartUpdateScheduled() {
        coldStartUpdateScheduled = true
    }

    fun maybeAutoCheckAppUpdate(forceImmediate: Boolean = false, fromColdStart: Boolean = false) {
        if (fromColdStart) {
            coldStartUpdateScheduled = false
        } else if (!forceImmediate && coldStartUpdateScheduled && !hasCompletedAutoCheckThisSession) {
            // Let ShabekiViewModel's post-restore startup check settle before ON_RESUME runs a duplicate check.
            return
        }
        val current = uiState.value.appUpdate
        if (current.phase == AppUpdatePhase.CHECKING ||
            current.phase == AppUpdatePhase.DOWNLOADING ||
            updateCheckJob?.isActive == true ||
            autoCheckGateJob?.isActive == true
        ) {
            return
        }
        val sessionChecked = hasCompletedAutoCheckThisSession
        autoCheckGateJob = scope.launch {
            if (shouldSkipAutoCheck(
                    forceImmediate = forceImmediate,
                    hasCompletedCheckThisSession = sessionChecked,
                    lastCheckMs = repository.lastUpdateCheckMsFlow.first(),
                    nowMs = System.currentTimeMillis()
                )
            ) {
                maybeRevealPendingUpdatePrompt()
                return@launch
            }
            checkForAppUpdate(userInitiated = false)
        }
    }

    fun checkForAppUpdate(userInitiated: Boolean) {
        val current = uiState.value.appUpdate
        if (current.phase == AppUpdatePhase.DOWNLOADING) {
            if (userInitiated) {
                uiState.update { it.copy(appUpdate = it.appUpdate.copy(isSheetVisible = true)) }
            }
            return
        }
        if (userInitiated) {
            autoCheckGateJob?.cancel()
            coldStartUpdateScheduled = false
        }
        updateCheckJob?.cancel()
        lastDownloadMissingAsset = false
        updateCheckJob = scope.launch {
            if (userInitiated) {
                pendingAutoPromptVersion = null
                uiState.update {
                    it.copy(
                        appUpdate = it.appUpdate.copy(
                            isSheetVisible = true,
                            phase = AppUpdatePhase.CHECKING,
                            errorMessage = null
                        )
                    )
                }
            }
            val outcome = appUpdateManager.checkForUpdate()
            if (outcome !is AppUpdateCheckOutcome.Failed) {
                hasCompletedAutoCheckThisSession = true
                repository.setLastUpdateCheckMs(System.currentTimeMillis())
            }

            when (outcome) {
                is AppUpdateCheckOutcome.UpdateAvailable -> {
                    val release = outcome.release
                    val cached = appUpdateManager.existingDownloadedFile(release.versionName, release.sizeBytes)
                    val canInstall = appUpdateManager.canRequestPackageInstalls()
                    val dismissedVersion = repository.dismissedUpdateVersionFlow.first()
                    val snoozedAtMs = repository.snoozedUpdateAtMsFlow.first()
                    val snap = uiState.value
                    val isBusy = isBusyInDeckOrReader(snap)
                    val canPrompt = shouldAutoPromptRelease(
                        userInitiated = userInitiated,
                        candidateVersion = release.versionName,
                        dismissedVersion = dismissedVersion,
                        snoozedAtMs = snoozedAtMs,
                        nowMs = System.currentTimeMillis(),
                        isBusyInDeckOrReader = isBusy
                    )
                    if (!userInitiated && !canPrompt && isBusy &&
                        !isVersionSnoozed(release.versionName, dismissedVersion, snoozedAtMs, System.currentTimeMillis())
                    ) {
                        // Hold the prompt until onboarding / reader / expanded deck closes instead of dropping it for 4h.
                        pendingAutoPromptVersion = release.versionName
                    } else if (canPrompt) {
                        pendingAutoPromptVersion = null
                    }

                    uiState.update {
                        it.copy(
                            appUpdate = it.appUpdate.copy(
                                isSheetVisible = canPrompt || it.appUpdate.isSheetVisible,
                                phase = when {
                                    cached == null -> AppUpdatePhase.AVAILABLE
                                    canInstall -> AppUpdatePhase.READY_TO_INSTALL
                                    else -> AppUpdatePhase.PERMISSION_REQUIRED
                                },
                                release = release,
                                downloadedBytes = cached?.length() ?: 0L,
                                totalBytes = release.sizeBytes,
                                downloadedFilePath = cached?.absolutePath,
                                errorMessage = null,
                                canInstallUpdates = canInstall,
                                pendingInstallAfterPermission = false
                            )
                        )
                    }
                }
                AppUpdateCheckOutcome.UpToDate -> {
                    pendingAutoPromptVersion = null
                    if (userInitiated) {
                        uiState.update {
                            it.copy(
                                appUpdate = it.appUpdate.copy(
                                    isSheetVisible = true,
                                    phase = AppUpdatePhase.UP_TO_DATE,
                                    release = null,
                                    downloadedBytes = 0L,
                                    totalBytes = 0L,
                                    downloadedFilePath = null,
                                    errorMessage = null
                                )
                            )
                        }
                    }
                }
                is AppUpdateCheckOutcome.Failed -> {
                    if (userInitiated) {
                        uiState.update {
                            it.copy(
                                appUpdate = it.appUpdate.copy(
                                    isSheetVisible = true,
                                    phase = AppUpdatePhase.ERROR,
                                    errorMessage = outcome.message
                                )
                            )
                        }
                    }
                }
            }
        }
    }

    fun maybeRevealPendingUpdatePrompt() {
        val pendingVer = pendingAutoPromptVersion ?: return
        val snap = uiState.value
        val release = snap.appUpdate.release ?: return
        if (release.versionName != pendingVer || snap.appUpdate.isSheetVisible || isBusyInDeckOrReader(snap)) return
        scope.launch {
            val dismissedVersion = repository.dismissedUpdateVersionFlow.first()
            val snoozedAtMs = repository.snoozedUpdateAtMsFlow.first()
            if (!isVersionSnoozed(release.versionName, dismissedVersion, snoozedAtMs, System.currentTimeMillis()) &&
                !isBusyInDeckOrReader(uiState.value)
            ) {
                pendingAutoPromptVersion = null
                uiState.update {
                    it.copy(appUpdate = it.appUpdate.copy(isSheetVisible = true))
                }
            }
        }
    }

    fun openAppUpdateSheet() {
        val current = uiState.value.appUpdate
        val canInstall = appUpdateManager.canRequestPackageInstalls()
        val validFile = validatedDownloadedApk(current.downloadedFilePath, current.release?.sizeBytes ?: 0L)
        when {
            current.phase == AppUpdatePhase.DOWNLOADING -> {
                uiState.update { it.copy(appUpdate = it.appUpdate.copy(isSheetVisible = true)) }
            }
            current.phase == AppUpdatePhase.ERROR && validFile == null -> {
                // Reopening after a check or download failure runs a fresh check instead of trapping on stale ERROR.
                checkForAppUpdate(userInitiated = true)
            }
            current.release != null -> {
                val syncedPhase = phaseOnReopenSheet(
                    currentPhase = current.phase,
                    hasValidCachedApk = validFile != null,
                    hasRelease = true,
                    canInstall = canInstall
                )
                uiState.update {
                    it.copy(
                        appUpdate = it.appUpdate.copy(
                            isSheetVisible = true,
                            phase = syncedPhase,
                            downloadedFilePath = validFile?.absolutePath,
                            downloadedBytes = validFile?.length() ?: 0L,
                            canInstallUpdates = canInstall,
                            errorMessage = null
                        )
                    )
                }
            }
            else -> {
                checkForAppUpdate(userInitiated = true)
            }
        }
    }

    fun dismissAppUpdateSheet(snoozeThisVersion: Boolean = false) {
        val release = uiState.value.appUpdate.release
        pendingAutoPromptVersion = null
        uiState.update {
            it.copy(
                appUpdate = it.appUpdate.copy(
                    isSheetVisible = false,
                    pendingInstallAfterPermission = false
                )
            )
        }
        if (snoozeThisVersion && release != null) {
            scope.launch {
                repository.setDismissedUpdateVersion(release.versionName, System.currentTimeMillis())
            }
        }
    }

    fun startAppUpdateDownload(launcherContext: Context? = null) {
        val release = uiState.value.appUpdate.release ?: return
        if (uiState.value.appUpdate.phase == AppUpdatePhase.DOWNLOADING) return

        lastDownloadMissingAsset = false
        updateDownloadJob?.cancel()
        updateDownloadJob = scope.launch {
            uiState.update {
                it.copy(
                    appUpdate = it.appUpdate.copy(
                        isSheetVisible = true,
                        phase = AppUpdatePhase.DOWNLOADING,
                        downloadedBytes = 0L,
                        totalBytes = release.sizeBytes,
                        errorMessage = null
                    )
                )
            }

            val result = appUpdateManager.downloadReleaseApk(release) { downloaded, total ->
                uiState.update { state ->
                    if (state.appUpdate.phase != AppUpdatePhase.DOWNLOADING) state
                    else state.copy(
                        appUpdate = state.appUpdate.copy(
                            downloadedBytes = downloaded,
                            totalBytes = total.coerceAtLeast(state.appUpdate.totalBytes)
                        )
                    )
                }
            }

            result.onSuccess { file ->
                val canInstall = appUpdateManager.canRequestPackageInstalls()
                uiState.update {
                    it.copy(
                        appUpdate = it.appUpdate.copy(
                            phase = if (canInstall) AppUpdatePhase.READY_TO_INSTALL else AppUpdatePhase.PERMISSION_REQUIRED,
                            downloadedBytes = file.length(),
                            totalBytes = file.length(),
                            downloadedFilePath = file.absolutePath,
                            canInstallUpdates = canInstall,
                            errorMessage = null
                        )
                    )
                }
                if (canInstall) {
                    // Async background completion can hit Android BAL limits if user switched apps;
                    // stay on READY_TO_INSTALL instead of showing a false ERROR screen if auto-open is deferred.
                    appUpdateManager.launchInstallerWithReason(file, launcherContext)
                }
            }.onFailure { err ->
                lastDownloadMissingAsset = (err as? NonRetryableUpdateDownloadException)?.isMissingReleaseAsset == true
                uiState.update {
                    it.copy(
                        appUpdate = it.appUpdate.copy(
                            phase = AppUpdatePhase.ERROR,
                            errorMessage = err.message ?: "Couldn't finish the download. Please try again."
                        )
                    )
                }
            }
        }
    }

    fun cancelAppUpdateDownload() {
        updateDownloadJob?.cancel()
        updateDownloadJob = null
        val release = uiState.value.appUpdate.release
        uiState.update {
            it.copy(
                appUpdate = it.appUpdate.copy(
                    phase = if (release != null) AppUpdatePhase.AVAILABLE else AppUpdatePhase.IDLE,
                    downloadedBytes = 0L,
                    errorMessage = null
                )
            )
        }
    }

    fun installDownloadedUpdate(launcherContext: Context? = null) {
        val state = uiState.value.appUpdate
        val file = validatedDownloadedApk(state.downloadedFilePath, state.release?.sizeBytes ?: 0L)
        if (file == null) {
            uiState.update {
                it.copy(appUpdate = it.appUpdate.copy(downloadedFilePath = null, downloadedBytes = 0L))
            }
            if (state.release != null) {
                startAppUpdateDownload(launcherContext)
            } else {
                checkForAppUpdate(userInitiated = true)
            }
            return
        }
        val canInstall = appUpdateManager.canRequestPackageInstalls()
        if (!canInstall) {
            uiState.update {
                it.copy(
                    appUpdate = it.appUpdate.copy(
                        phase = AppUpdatePhase.PERMISSION_REQUIRED,
                        canInstallUpdates = false,
                        pendingInstallAfterPermission = true,
                        errorMessage = null
                    )
                )
            }
            appUpdateManager.openInstallPermissionSettings()
            return
        }
        uiState.update {
            it.copy(
                appUpdate = it.appUpdate.copy(
                    phase = AppUpdatePhase.READY_TO_INSTALL,
                    canInstallUpdates = true,
                    pendingInstallAfterPermission = false,
                    errorMessage = null
                )
            )
        }
        launchInstallerOrError(file, launcherContext)
    }

    fun retryAppUpdate(launcherContext: Context? = null) {
        val state = uiState.value.appUpdate
        val validFile = validatedDownloadedApk(state.downloadedFilePath, state.release?.sizeBytes ?: 0L)
        when (
            decideRetryAction(
                hasValidCachedApk = validFile != null,
                hasRelease = state.release != null,
                releaseAssetMissing = lastDownloadMissingAsset
            )
        ) {
            RetryUpdateAction.INSTALL_CACHED -> installDownloadedUpdate(launcherContext)
            RetryUpdateAction.REDOWNLOAD_RELEASE -> startAppUpdateDownload(launcherContext)
            RetryUpdateAction.RECHECK_UPDATES -> checkForAppUpdate(userInitiated = true)
        }
    }

    fun openReleaseInBrowser(launcherContext: Context? = null) {
        appUpdateManager.openReleaseInBrowser(uiState.value.appUpdate.release, launcherContext)
    }

    private fun validatedDownloadedApk(path: String?, expectedSizeBytes: Long): File? {
        val file = path?.let(::File)?.takeIf { it.exists() && it.length() > 0L } ?: return null
        if (expectedSizeBytes > 0L && file.length() != expectedSizeBytes) return null
        if (!hasZipMagicHeader(file)) return null
        return file
    }

    fun onAppResumedForUpdate() {
        val state = uiState.value.appUpdate
        if (state.downloadedFilePath == null && state.phase != AppUpdatePhase.PERMISSION_REQUIRED) {
            maybeAutoCheckAppUpdate()
            return
        }
        val canInstall = appUpdateManager.canRequestPackageInstalls()
        if (!canInstall) {
            uiState.update {
                it.copy(appUpdate = it.appUpdate.copy(canInstallUpdates = false))
            }
            return
        }
        val file = validatedDownloadedApk(state.downloadedFilePath, state.release?.sizeBytes ?: 0L)
        val shouldAutoInstall = state.pendingInstallAfterPermission
        uiState.update {
            it.copy(
                appUpdate = it.appUpdate.copy(
                    phase = when {
                        file != null -> AppUpdatePhase.READY_TO_INSTALL
                        state.release != null -> AppUpdatePhase.AVAILABLE
                        else -> AppUpdatePhase.IDLE
                    },
                    downloadedFilePath = file?.absolutePath,
                    downloadedBytes = file?.length() ?: 0L,
                    canInstallUpdates = true,
                    pendingInstallAfterPermission = false,
                    errorMessage = null
                )
            )
        }
        if (shouldAutoInstall && file != null) {
            launchInstallerOrError(file)
        }
    }

    private fun launchInstallerOrError(file: File, launcherContext: Context? = null) {
        val outcome = appUpdateManager.launchInstallerWithReason(file, launcherContext)
        if (outcome is InstallerLaunchOutcome.Failed) {
            uiState.update {
                it.copy(
                    appUpdate = it.appUpdate.copy(
                        isSheetVisible = true,
                        phase = AppUpdatePhase.ERROR,
                        errorMessage = outcome.userMessage
                    )
                )
            }
        }
    }

    internal enum class RetryUpdateAction {
        INSTALL_CACHED,
        REDOWNLOAD_RELEASE,
        RECHECK_UPDATES
    }

    companion object {
        private const val AVATAR_DIR_NAME = "listener_avatars"
        private const val MAX_AVATAR_BYTES = 10L * 1024L * 1024L
        internal const val AUTO_UPDATE_CHECK_INTERVAL_MS = 4L * 60L * 60L * 1000L
        internal const val AUTO_UPDATE_SNOOZE_MS = 24L * 60L * 60L * 1000L

        internal fun shouldSkipAutoCheck(
            forceImmediate: Boolean,
            hasCompletedCheckThisSession: Boolean,
            lastCheckMs: Long,
            nowMs: Long
        ): Boolean {
            if (forceImmediate || !hasCompletedCheckThisSession || lastCheckMs <= 0L) return false
            return (nowMs - lastCheckMs) in 0L until AUTO_UPDATE_CHECK_INTERVAL_MS
        }

        internal fun decideRetryAction(
            hasValidCachedApk: Boolean,
            hasRelease: Boolean,
            releaseAssetMissing: Boolean
        ): RetryUpdateAction = when {
            hasValidCachedApk -> RetryUpdateAction.INSTALL_CACHED
            !hasRelease || releaseAssetMissing -> RetryUpdateAction.RECHECK_UPDATES
            else -> RetryUpdateAction.REDOWNLOAD_RELEASE
        }

        internal fun phaseOnReopenSheet(
            currentPhase: AppUpdatePhase,
            hasValidCachedApk: Boolean,
            hasRelease: Boolean,
            canInstall: Boolean
        ): AppUpdatePhase = when (currentPhase) {
            AppUpdatePhase.DOWNLOADING -> AppUpdatePhase.DOWNLOADING
            AppUpdatePhase.READY_TO_INSTALL, AppUpdatePhase.PERMISSION_REQUIRED, AppUpdatePhase.ERROR -> when {
                hasValidCachedApk -> if (canInstall) AppUpdatePhase.READY_TO_INSTALL else AppUpdatePhase.PERMISSION_REQUIRED
                hasRelease -> AppUpdatePhase.AVAILABLE
                else -> AppUpdatePhase.IDLE
            }
            else -> currentPhase
        }

        internal fun isBusyInDeckOrReader(snap: ShabekiUiState): Boolean =
            snap.showWelcomeOnboarding ||
                snap.activeReadingBook != null ||
                snap.isPlatterExpanded ||
                snap.isAudiobookDeckExpanded

        internal fun isVersionSnoozed(
            candidateVersion: String,
            dismissedVersion: String,
            snoozedAtMs: Long,
            nowMs: Long
        ): Boolean {
            if (dismissedVersion != candidateVersion || candidateVersion.isBlank()) return false
            if (snoozedAtMs <= 0L) return false
            return (nowMs - snoozedAtMs) in 0L until AUTO_UPDATE_SNOOZE_MS
        }

        internal fun shouldAutoPromptRelease(
            userInitiated: Boolean,
            candidateVersion: String,
            dismissedVersion: String,
            snoozedAtMs: Long,
            nowMs: Long,
            isBusyInDeckOrReader: Boolean
        ): Boolean {
            if (userInitiated) return true
            if (isBusyInDeckOrReader) return false
            return !isVersionSnoozed(candidateVersion, dismissedVersion, snoozedAtMs, nowMs)
        }
    }
}
