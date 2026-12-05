package com.shabeki.player.ui

import com.shabeki.player.data.ShabekiRepository
import com.shabeki.player.data.model.CrateFilter
import com.shabeki.player.data.model.CrateViewMode
import com.shabeki.player.data.model.ShabekiPlaylist
import com.shabeki.player.data.model.LibraryLayoutMode
import com.shabeki.player.data.model.LibraryQuickHub
import com.shabeki.player.data.model.MigrationPhase
import com.shabeki.player.data.model.ParsedExternalPlaylist
import com.shabeki.player.data.model.PlaylistMigrationUiState
import com.shabeki.player.data.source.PlaylistMigrationEngine
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID

/**
 * Orchestrates no-login playlist migration (public URLs, CSV/M3U/PLS/JSON files, plain text),
 * track resolution progress/cancellation, 1-tap Re-sync, and undo / batch import management.
 */
internal class ShabekiPlaylistMigrationCoordinator(
    private val scope: CoroutineScope,
    private val uiState: MutableStateFlow<ShabekiUiState>,
    private val repository: ShabekiRepository,
    private val migrationEngine: PlaylistMigrationEngine
) {
    private var migrationJob: Job? = null

    fun setLibraryLayoutMode(mode: LibraryLayoutMode) {
        uiState.update { it.copy(libraryLayoutMode = mode) }
        scope.launch { repository.setLibraryLayoutMode(mode) }
    }

    fun selectQuickHub(hub: LibraryQuickHub) {
        uiState.update { state ->
            val next = if (state.libraryQuickHub == hub) LibraryQuickHub.NONE else hub
            when (next) {
                LibraryQuickHub.FAVORITES -> state.copy(
                    libraryQuickHub = LibraryQuickHub.FAVORITES,
                    crateFilter = CrateFilter.FAVORITES,
                    crateViewMode = if (state.crateViewMode == CrateViewMode.PLAYLISTS) CrateViewMode.SONGS else state.crateViewMode
                )
                LibraryQuickHub.OFFLINE -> state.copy(
                    libraryQuickHub = LibraryQuickHub.OFFLINE,
                    crateFilter = CrateFilter.ALL,
                    crateViewMode = CrateViewMode.SONGS
                )
                LibraryQuickHub.IMPORTED -> state.copy(
                    libraryQuickHub = LibraryQuickHub.IMPORTED,
                    crateFilter = CrateFilter.PLAYLISTS,
                    crateViewMode = CrateViewMode.PLAYLISTS
                )
                LibraryQuickHub.NONE -> state.copy(
                    libraryQuickHub = LibraryQuickHub.NONE,
                    crateFilter = CrateFilter.ALL
                )
            }
        }
    }

    fun openImportSheet() {
        uiState.update { state ->
            val current = state.playlistMigration
            val preserved = if (current.isRunning || current.phase == MigrationPhase.DONE || current.phase == MigrationPhase.PREVIEW_READY) {
                current.copy(isSheetOpen = true)
            } else {
                PlaylistMigrationUiState(isSheetOpen = true)
            }
            state.copy(playlistMigration = preserved)
        }
    }

    fun closeImportSheet() {
        uiState.update { state ->
            state.copy(playlistMigration = state.playlistMigration.copy(isSheetOpen = false))
        }
    }

    fun resetImportState() {
        if (uiState.value.playlistMigration.isRunning) return
        uiState.update { it.copy(playlistMigration = PlaylistMigrationUiState(isSheetOpen = true)) }
    }

    fun updateEditableName(name: String) {
        uiState.update { state ->
            state.copy(playlistMigration = state.playlistMigration.copy(editablePlaylistName = name))
        }
    }

    fun readLink(rawUrl: String) {
        if (uiState.value.playlistMigration.isRunning) {
            uiState.update { it.copy(statusBanner = "An import is already running") }
            return
        }
        val clean = rawUrl.trim()
        if (clean.isEmpty()) return
        val detectedSource = PlaylistMigrationEngine.detectUrlPlatform(clean)?.label ?: "link"
        migrationJob?.cancel()
        migrationJob = scope.launch {
            uiState.update {
                it.copy(
                    playlistMigration = PlaylistMigrationUiState(
                        isSheetOpen = true,
                        phase = MigrationPhase.READING_SOURCE,
                        sourceLabel = detectedSource,
                        sourceUrl = clean
                    )
                )
            }
            migrationEngine.readPlaylistFromLink(clean)
                .onSuccess { playlists -> showPreview(playlists, clean) }
                .onFailure { err ->
                    if (err !is CancellationException) {
                        uiState.update {
                            it.copy(
                                playlistMigration = it.playlistMigration.copy(
                                    phase = MigrationPhase.ERROR,
                                    errorMessage = err.message ?: "Could not read link"
                                )
                            )
                        }
                    }
                }
        }
    }

    fun readFile(rawText: String, fileName: String) {
        if (uiState.value.playlistMigration.isRunning) {
            uiState.update { it.copy(statusBanner = "An import is already running") }
            return
        }
        val localTracks = uiState.value.allTracks
        migrationJob?.cancel()
        migrationJob = scope.launch {
            uiState.update {
                it.copy(
                    playlistMigration = PlaylistMigrationUiState(
                        isSheetOpen = true,
                        phase = MigrationPhase.READING_SOURCE,
                        sourceLabel = fileName
                    )
                )
            }
            val res = migrationEngine.readPlaylistsFromFile(rawText, fileName, localTracks)
            res.onSuccess { playlists -> showPreview(playlists, playlists.firstOrNull()?.sourceUrl.orEmpty()) }
                .onFailure { err ->
                    uiState.update {
                        it.copy(
                            playlistMigration = it.playlistMigration.copy(
                                phase = MigrationPhase.ERROR,
                                errorMessage = err.message ?: "Could not read file"
                            )
                        )
                    }
                }
        }
    }

    fun readPlainText(rawText: String, playlistName: String) {
        if (uiState.value.playlistMigration.isRunning) {
            uiState.update { it.copy(statusBanner = "An import is already running") }
            return
        }
        migrationEngine.readPlaylistFromPlainText(rawText, playlistName)
            .onSuccess { playlists -> showPreview(playlists, "") }
            .onFailure { err ->
                uiState.update {
                    it.copy(
                        playlistMigration = PlaylistMigrationUiState(
                            isSheetOpen = true,
                            phase = MigrationPhase.ERROR,
                            errorMessage = err.message ?: "Could not parse track list"
                        )
                    )
                }
            }
    }

    private fun showPreview(playlists: List<ParsedExternalPlaylist>, url: String) {
        val total = playlists.sumOf { it.candidates.size + it.alreadyResolvedTracks.size }
        val first = playlists.first()
        uiState.update { state ->
            state.copy(
                playlistMigration = PlaylistMigrationUiState(
                    isSheetOpen = state.playlistMigration.isSheetOpen || true,
                    phase = MigrationPhase.PREVIEW_READY,
                    sourceLabel = first.source.label,
                    editablePlaylistName = if (playlists.size == 1) first.name else "${playlists.size} playlists",
                    sourceUrl = url,
                    previewPlaylists = playlists,
                    totalCount = total
                )
            )
        }
    }

    fun confirmAndStartMigration() {
        val current = uiState.value.playlistMigration
        if (current.isRunning || current.previewPlaylists.isEmpty()) return

        val previews = current.previewPlaylists
        val singleOverride = if (previews.size == 1) current.editablePlaylistName.trim().ifBlank { null } else null
        val localLibrary = uiState.value.allTracks
        val grandTotal = previews.sumOf { it.candidates.size + it.alreadyResolvedTracks.size }.coerceAtLeast(1)
        val batchId = "imp_${UUID.randomUUID().toString().take(8)}"

        migrationJob?.cancel()
        migrationJob = scope.launch {
            uiState.update {
                it.copy(
                    playlistMigration = it.playlistMigration.copy(
                        phase = MigrationPhase.MATCHING,
                        processedCount = 0,
                        totalCount = grandTotal,
                        matchedLocalCount = 0,
                        matchedOnlineCount = 0,
                        notFoundLines = emptyList(),
                        errorMessage = null
                    )
                )
            }

            try {
                var baseProcessed = 0
                var totalLocal = 0
                var totalOnline = 0
                val allNotFound = mutableListOf<String>()
                var lastCreatedId: String? = null

                for (parsed in previews) {
                    val itemCount = (parsed.candidates.size + parsed.alreadyResolvedTracks.size).coerceAtLeast(1)
                    val summary = migrationEngine.matchAndResolvePlaylist(
                        parsed = parsed,
                        localLibrary = localLibrary,
                        overrideName = singleOverride
                    ) { processed, _, matchedLocal, matchedOnline ->
                        uiState.update { state ->
                            state.copy(
                                playlistMigration = state.playlistMigration.copy(
                                    processedCount = (baseProcessed + processed).coerceAtMost(grandTotal),
                                    matchedLocalCount = totalLocal + matchedLocal,
                                    matchedOnlineCount = totalOnline + matchedOnline
                                )
                            )
                        }
                    }

                    baseProcessed += itemCount
                    totalLocal += summary.matchedLocalCount
                    totalOnline += summary.matchedOnlineCount
                    allNotFound += summary.notFoundLines

                    if (summary.resolvedTracks.isNotEmpty()) {
                        val (createdId, _) = repository.createMigratedPlaylist(
                            name = summary.playlistName,
                            note = summary.note,
                            tracks = summary.resolvedTracks,
                            sourcePlatform = summary.source.code,
                            sourceUrl = summary.sourceUrl,
                            batchId = batchId
                        )
                        lastCreatedId = createdId
                    }
                }

                uiState.update { state ->
                    state.copy(
                        playlistMigration = state.playlistMigration.copy(
                            phase = MigrationPhase.DONE,
                            processedCount = grandTotal,
                            matchedLocalCount = totalLocal,
                            matchedOnlineCount = totalOnline,
                            notFoundLines = allNotFound,
                            importedPlaylistId = lastCreatedId
                        ),
                        statusBanner = if (previews.size == 1) {
                            "Imported ${totalLocal + totalOnline} of $grandTotal songs"
                        } else {
                            "Imported ${previews.size} playlists, ${totalLocal + totalOnline} songs"
                        }
                    )
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Exception) {
                uiState.update { state ->
                    state.copy(
                        playlistMigration = state.playlistMigration.copy(
                            phase = MigrationPhase.ERROR,
                            errorMessage = e.message ?: "Import failed"
                        )
                    )
                }
            }
        }
    }

    fun cancelMigration() {
        migrationJob?.cancel()
        migrationJob = null
    }

    fun resyncPlaylist(playlist: ShabekiPlaylist) {
        val url = playlist.sourceUrl.trim()
        if (!playlist.canResync || url.isEmpty()) {
            uiState.update { it.copy(statusBanner = "No link saved for this playlist") }
            return
        }
        if (uiState.value.resyncingPlaylistId != null) return
        scope.launch {
            uiState.update { it.copy(resyncingPlaylistId = playlist.id) }
            val result = runCatching {
                val parsed = migrationEngine.readPlaylistFromLink(url).getOrThrow().firstOrNull()
                    ?: error("No tracks found at link.")
                val existingKeys = playlist.tracks.mapTo(HashSet()) {
                    "${it.title.trim().lowercase()}::${it.artist.trim().lowercase()}"
                }
                val filteredCandidates = parsed.candidates.filter {
                    "${it.title.trim().lowercase()}::${it.artist.trim().lowercase()}" !in existingKeys
                }
                val filteredResolved = parsed.alreadyResolvedTracks.filter {
                    "${it.title.trim().lowercase()}::${it.artist.trim().lowercase()}" !in existingKeys
                }
                if (filteredCandidates.isEmpty() && filteredResolved.isEmpty()) {
                    0
                } else {
                    val deltaParsed = parsed.copy(
                        candidates = filteredCandidates,
                        alreadyResolvedTracks = filteredResolved
                    )
                    val summary = migrationEngine.matchAndResolvePlaylist(
                        parsed = deltaParsed,
                        localLibrary = uiState.value.allTracks
                    )
                    repository.appendMigratedTracks(
                        playlistId = playlist.id,
                        incomingTracks = summary.resolvedTracks,
                        sourceUrl = parsed.sourceUrl.ifBlank { url }
                    )
                }
            }
            result.onSuccess { added ->
                uiState.update {
                    it.copy(
                        resyncingPlaylistId = null,
                        statusBanner = if (added > 0) "Added $added songs to \"${playlist.name}\""
                        else "\"${playlist.name}\" is up to date"
                    )
                }
            }.onFailure { err ->
                if (err is CancellationException) throw err
                uiState.update {
                    it.copy(
                        resyncingPlaylistId = null,
                        statusBanner = "Re-sync failed: ${err.message ?: "Check link"}"
                    )
                }
            }
        }
    }

    fun resyncAllImportedPlaylists() {
        if (uiState.value.resyncingPlaylistId != null) return
        val syncable = uiState.value.playlists.filter { it.canResync }
        if (syncable.isEmpty()) {
            uiState.update { it.copy(statusBanner = "No link-imported playlists to re-sync") }
            return
        }
        scope.launch {
            var totalAdded = 0
            var syncedCount = 0
            try {
                syncable.forEach { pl ->
                    uiState.update { it.copy(resyncingPlaylistId = pl.id) }
                    try {
                        val parsed = migrationEngine.readPlaylistFromLink(pl.sourceUrl).getOrThrow().firstOrNull()
                        if (parsed != null) {
                            val summary = migrationEngine.matchAndResolvePlaylist(parsed, uiState.value.allTracks)
                            val added = repository.appendMigratedTracks(pl.id, summary.resolvedTracks, pl.sourceUrl)
                            totalAdded += added
                            syncedCount++
                        }
                    } catch (ce: CancellationException) {
                        throw ce
                    } catch (_: Throwable) {
                    }
                }
                uiState.update {
                    it.copy(
                        resyncingPlaylistId = null,
                        statusBanner = if (totalAdded > 0) {
                            "Updated $syncedCount playlists, added $totalAdded songs"
                        } else {
                            "All $syncedCount playlists are up to date"
                        }
                    )
                }
            } finally {
                uiState.update { it.copy(resyncingPlaylistId = null) }
            }
        }
    }

    fun openManageImports() {
        uiState.update { it.copy(isManageImportsOpen = true) }
    }

    fun closeManageImports() {
        uiState.update { it.copy(isManageImportsOpen = false) }
    }

    fun undoLastImport() {
        scope.launch {
            val result = repository.undoLastImport()
            uiState.update {
                it.copy(
                    statusBanner = if (result != null) {
                        "Removed ${result.first} playlists and ${result.second} imported songs"
                    } else {
                        "Nothing to undo"
                    }
                )
            }
        }
    }

    fun deleteImportsByPlatform(platform: String, label: String) {
        scope.launch {
            val result = repository.deleteImportsByPlatform(platform)
            uiState.update {
                it.copy(
                    statusBanner = "Removed $label imports (${result.first} playlists, ${result.second} songs)"
                )
            }
        }
    }

    fun deleteAllImports() {
        scope.launch {
            val result = repository.deleteAllImports()
            uiState.update {
                it.copy(
                    libraryQuickHub = if (it.libraryQuickHub == LibraryQuickHub.IMPORTED) LibraryQuickHub.NONE else it.libraryQuickHub,
                    statusBanner = "Removed all imports (${result.first} playlists, ${result.second} songs)"
                )
            }
        }
    }
}
