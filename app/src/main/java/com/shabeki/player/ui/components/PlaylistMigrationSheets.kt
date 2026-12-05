package com.shabeki.player.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.FileOpen
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.shabeki.player.data.model.ImportBatchRecord
import com.shabeki.player.data.model.ShabekiPlaylist
import com.shabeki.player.data.model.MigrationPhase
import com.shabeki.player.data.model.MigrationSource
import com.shabeki.player.data.model.PlaylistMigrationUiState
import com.shabeki.player.ui.theme.LocalShabekiColors
import com.shabeki.player.ui.theme.LocalShabekiTypography
import com.shabeki.player.ui.theme.NewsreaderFamily

/**
 * Clean, zero-login Playlist Migration sheet supporting Spotify, Apple Music, YouTube Music,
 * Deezer, and SoundCloud public links, CSV (TuneMyMusic / Exportify / Shabeki), M3U / PLS / JSON
 * files, and pasted text lists with live matching progress and unmatched-song export.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlaylistImportSheet(
    state: PlaylistMigrationUiState,
    onDismiss: () -> Unit,
    onReadLink: (String) -> Unit,
    onPickFile: () -> Unit,
    onReadPlainText: (String, String) -> Unit,
    onUpdateEditableName: (String) -> Unit,
    onConfirmImport: () -> Unit,
    onCancelImport: () -> Unit,
    onResetToInput: () -> Unit,
    onOpenImportedPlaylist: (String) -> Unit
) {
    val colors = LocalShabekiColors.current
    val typo = LocalShabekiTypography.current
    val context = LocalContext.current
    val clipboard = remember(context) { context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var selectedTab by remember { mutableIntStateOf(0) } // 0 = Link, 1 = File, 2 = Text
    var linkInput by remember { mutableStateOf("") }
    var textPlaylistTitle by remember { mutableStateOf("Imported Playlist") }
    var textListInput by remember { mutableStateOf("") }
    var copiedUnmatched by remember(state.notFoundLines) { mutableStateOf(false) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = colors.surface,
        contentColor = colors.onSurface,
        shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Import playlist",
                    style = typo.trackHeadline.copy(fontFamily = NewsreaderFamily, fontSize = 23.sp),
                    color = colors.onSurface
                )
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .clip(CircleShape)
                        .background(colors.surfaceContainerHigh)
                        .clickable(role = Role.Button, onClick = onDismiss),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Close",
                        tint = colors.onSurface,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }

            when (state.phase) {
                MigrationPhase.IDLE, MigrationPhase.ERROR -> {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(colors.surfaceContainerLow)
                            .border(1.dp, colors.outlineVariant.copy(alpha = 0.5f), RoundedCornerShape(10.dp))
                            .padding(4.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        listOf("Link", "File", "Text").forEachIndexed { idx, label ->
                            val selected = selectedTab == idx
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(7.dp))
                                    .background(if (selected) colors.primary else colors.surfaceContainerLow)
                                    .clickable(role = Role.Button) { selectedTab = idx }
                                    .padding(vertical = 8.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = label,
                                    style = typo.bodyMedium.copy(fontWeight = FontWeight.SemiBold, fontSize = 13.sp),
                                    color = if (selected) colors.onPrimary else colors.onSurfaceVariant
                                )
                            }
                        }
                    }

                    if (!state.errorMessage.isNullOrBlank()) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(colors.error.copy(alpha = 0.1f))
                                .border(1.dp, colors.error.copy(alpha = 0.4f), RoundedCornerShape(10.dp))
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = state.errorMessage,
                                style = typo.body.copy(fontSize = 13.sp),
                                color = colors.error
                            )
                        }
                    }

                    when (selectedTab) {
                        0 -> {
                            OutlinedTextField(
                                value = linkInput,
                                onValueChange = { linkInput = it },
                                label = { Text("Playlist or album URL") },
                                singleLine = true,
                                trailingIcon = {
                                    TextButton(onClick = {
                                        val clip = clipboard.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString().orEmpty().trim()
                                        if (clip.isNotEmpty()) linkInput = clip
                                    }) {
                                        Icon(
                                            imageVector = Icons.Rounded.ContentPaste,
                                            contentDescription = "Paste",
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(Modifier.width(4.dp))
                                        Text("Paste", style = typo.bodyMedium.copy(fontSize = 12.sp))
                                    }
                                },
                                modifier = Modifier.fillMaxWidth()
                            )
                            Text(
                                text = "Spotify, Apple Music, YouTube Music, Deezer, SoundCloud (public links)",
                                style = typo.body.copy(fontSize = 12.sp),
                                color = colors.onSurfaceVariant
                            )
                            Button(
                                onClick = { onReadLink(linkInput) },
                                enabled = linkInput.isNotBlank(),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = colors.primary,
                                    contentColor = colors.onPrimary
                                ),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(46.dp)
                            ) {
                                Text("Read link", style = typo.bodyMedium.copy(fontWeight = FontWeight.SemiBold))
                            }
                        }

                        1 -> {
                            Button(
                                onClick = onPickFile,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = colors.primary,
                                    contentColor = colors.onPrimary
                                ),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(46.dp)
                            ) {
                                Icon(Icons.Rounded.FileOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text("Choose file", style = typo.bodyMedium.copy(fontWeight = FontWeight.SemiBold))
                            }
                            Text(
                                text = "CSV (TuneMyMusic, Exportify, Shabeki), M3U, M3U8, PLS, Shabeki JSON",
                                style = typo.body.copy(fontSize = 12.sp),
                                color = colors.onSurfaceVariant
                            )

                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(colors.surfaceContainerLow)
                                    .border(1.dp, colors.outlineVariant.copy(alpha = 0.55f), RoundedCornerShape(10.dp))
                                    .padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = "Private playlists & Liked songs",
                                    style = typo.bodyMedium.copy(fontWeight = FontWeight.SemiBold, fontSize = 13.sp),
                                    color = colors.onSurface
                                )
                                Text(
                                    text = "1. Open TuneMyMusic, choose your source, and export to CSV.\n2. Return here and tap Choose file.",
                                    style = typo.body.copy(fontSize = 12.sp),
                                    color = colors.onSurfaceVariant
                                )
                                OutlinedButton(
                                    onClick = {
                                        runCatching {
                                            context.startActivity(
                                                Intent(Intent.ACTION_VIEW, Uri.parse("https://www.tunemymusic.com/transfer"))
                                                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                            )
                                        }
                                    },
                                    shape = RoundedCornerShape(8.dp)
                                ) {
                                    Text("Open TuneMyMusic", style = typo.bodyMedium.copy(fontSize = 12.sp))
                                    Spacer(Modifier.width(5.dp))
                                    Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = null, modifier = Modifier.size(14.dp))
                                }
                            }
                        }

                        else -> {
                            OutlinedTextField(
                                value = textPlaylistTitle,
                                onValueChange = { textPlaylistTitle = it },
                                label = { Text("Playlist name") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            OutlinedTextField(
                                value = textListInput,
                                onValueChange = { textListInput = it },
                                label = { Text("One song per line (Artist - Title)") },
                                minLines = 5,
                                maxLines = 8,
                                modifier = Modifier.fillMaxWidth()
                            )
                            Button(
                                onClick = { onReadPlainText(textListInput, textPlaylistTitle) },
                                enabled = textListInput.isNotBlank(),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = colors.primary,
                                    contentColor = colors.onPrimary
                                ),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(46.dp)
                            ) {
                                Text("Preview tracks", style = typo.bodyMedium.copy(fontWeight = FontWeight.SemiBold))
                            }
                        }
                    }
                }

                MigrationPhase.READING_SOURCE -> {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 18.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        CircularProgressIndicator(
                            color = colors.primary,
                            strokeWidth = 2.5.dp,
                            modifier = Modifier.size(22.dp)
                        )
                        Text(
                            text = "Reading ${state.sourceLabel}…",
                            style = typo.bodyMedium,
                            color = colors.onSurface
                        )
                    }
                }

                MigrationPhase.PREVIEW_READY -> {
                    val previewCount = state.previewPlaylists.size
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(colors.surfaceContainerLow)
                            .border(1.dp, colors.outlineVariant.copy(alpha = 0.55f), RoundedCornerShape(12.dp))
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = state.sourceLabel.uppercase(),
                                style = typo.monoMicro,
                                color = colors.primary
                            )
                            Text(
                                text = if (previewCount == 1) {
                                    "${state.totalCount} songs"
                                } else {
                                    "$previewCount playlists, ${state.totalCount} songs"
                                },
                                style = typo.monoMicro,
                                color = colors.onSurfaceVariant
                            )
                        }

                        if (previewCount == 1) {
                            OutlinedTextField(
                                value = state.editablePlaylistName,
                                onValueChange = onUpdateEditableName,
                                label = { Text("Playlist name") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }

                        val first = state.previewPlaylists.firstOrNull()
                        if (first != null) {
                            val samples = if (first.alreadyResolvedTracks.isNotEmpty()) {
                                first.alreadyResolvedTracks.take(5).map { "${it.title}, ${it.artist}" }
                            } else {
                                first.candidates.take(5).map {
                                    if (it.artist.isNotBlank()) "${it.title}, ${it.artist}" else it.title
                                }
                            }
                            samples.forEachIndexed { idx, line ->
                                Text(
                                    text = "${(idx + 1).toString().padStart(2, '0')}  $line",
                                    style = typo.body.copy(fontSize = 12.5.sp),
                                    color = colors.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            if (state.totalCount > 5) {
                                Text(
                                    text = "+ ${state.totalCount - 5} more",
                                    style = typo.monoMicro,
                                    color = colors.outline
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = onResetToInput,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(46.dp)
                        ) {
                            Text("Back", style = typo.bodyMedium)
                        }
                        Button(
                            onClick = onConfirmImport,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = colors.primary,
                                contentColor = colors.onPrimary
                            ),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .weight(1.4f)
                                .height(46.dp)
                        ) {
                            Text("Import", style = typo.bodyMedium.copy(fontWeight = FontWeight.SemiBold))
                        }
                    }
                }

                MigrationPhase.MATCHING -> {
                    val progress = if (state.totalCount > 0) {
                        (state.processedCount.toFloat() / state.totalCount.toFloat()).coerceIn(0f, 1f)
                    } else 0f

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(colors.surfaceContainerLow)
                            .border(1.dp, colors.outlineVariant.copy(alpha = 0.55f), RoundedCornerShape(12.dp))
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = "Matching ${state.processedCount} of ${state.totalCount}",
                            style = typo.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = colors.onSurface
                        )
                        LinearProgressIndicator(
                            progress = { progress },
                            color = colors.primary,
                            trackColor = colors.surfaceContainerHigh,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(7.dp)
                                .clip(RoundedCornerShape(99.dp))
                        )
                        Text(
                            text = "On phone: ${state.matchedLocalCount}, YouTube Music: ${state.matchedOnlineCount}",
                            style = typo.monoMicro,
                            color = colors.onSurfaceVariant
                        )
                    }

                    OutlinedButton(
                        onClick = onCancelImport,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(44.dp)
                    ) {
                        Text("Stop", style = typo.bodyMedium)
                    }
                }

                MigrationPhase.DONE -> {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(colors.surfaceContainerLow)
                            .border(1.dp, colors.outlineVariant.copy(alpha = 0.55f), RoundedCornerShape(12.dp))
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(24.dp)
                                    .clip(CircleShape)
                                    .background(colors.primary),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Rounded.Check, contentDescription = null, tint = colors.onPrimary, modifier = Modifier.size(15.dp))
                            }
                            Text(
                                text = "Imported ${state.matchedTotalCount} of ${state.totalCount} songs",
                                style = typo.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = colors.onSurface
                            )
                        }
                        Text(
                            text = "On phone: ${state.matchedLocalCount}, YouTube Music: ${state.matchedOnlineCount}",
                            style = typo.monoMicro,
                            color = colors.onSurfaceVariant
                        )

                        if (state.notFoundLines.isNotEmpty()) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(colors.surfaceContainerLowest)
                                    .border(1.dp, colors.outlineVariant.copy(alpha = 0.45f), RoundedCornerShape(8.dp))
                                    .padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "${state.notFoundLines.size} not found",
                                        style = typo.monoMicro,
                                        color = colors.error
                                    )
                                    Row(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(6.dp))
                                            .background(colors.surfaceContainer)
                                            .clickable(role = Role.Button) {
                                                clipboard.setPrimaryClip(ClipData.newPlainText("Not found tracks", state.notFoundLines.joinToString("\n")))
                                                copiedUnmatched = true
                                            }
                                            .padding(horizontal = 8.dp, vertical = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Icon(Icons.Rounded.ContentCopy, contentDescription = null, tint = colors.primary, modifier = Modifier.size(13.dp))
                                        Text(
                                            text = if (copiedUnmatched) "Copied" else "Copy list",
                                            style = typo.monoMicro,
                                            color = colors.primary
                                        )
                                    }
                                }
                                state.notFoundLines.take(5).forEach { miss ->
                                    Text(
                                        text = miss,
                                        style = typo.body.copy(fontSize = 12.sp),
                                        color = colors.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                if (state.notFoundLines.size > 5) {
                                    Text(
                                        text = "+ ${state.notFoundLines.size - 5} more",
                                        style = typo.monoMicro,
                                        color = colors.outline
                                    )
                                }
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        val targetId = state.importedPlaylistId
                        if (!targetId.isNullOrBlank()) {
                            OutlinedButton(
                                onClick = {
                                    onOpenImportedPlaylist(targetId)
                                    onDismiss()
                                },
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(46.dp)
                            ) {
                                Text("Open playlist", style = typo.bodyMedium)
                            }
                        }
                        Button(
                            onClick = {
                                onResetToInput()
                                onDismiss()
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = colors.primary,
                                contentColor = colors.onPrimary
                            ),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(46.dp)
                        ) {
                            Text("Done", style = typo.bodyMedium.copy(fontWeight = FontWeight.SemiBold))
                        }
                    }
                }
            }
        }
    }
}

/**
 * Manages imported playlists: 1-tap Undo last import, Re-sync link-backed playlists,
 * or cleanly remove imports from a specific source or all sources without touching existing songs.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ManageImportsSheet(
    playlists: List<ShabekiPlaylist>,
    batches: List<ImportBatchRecord>,
    resyncingPlaylistId: String?,
    onDismiss: () -> Unit,
    onResyncPlaylist: (ShabekiPlaylist) -> Unit,
    onResyncAll: () -> Unit,
    onUndoLastImport: () -> Unit,
    onDeletePlatformImports: (String, String) -> Unit,
    onDeleteAllImports: () -> Unit,
    onOpenImportSheet: () -> Unit
) {
    val colors = LocalShabekiColors.current
    val typo = LocalShabekiTypography.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    val importedPlaylists = remember(playlists) { playlists.filter { it.isImported } }
    val syncablePlaylists = remember(importedPlaylists) { importedPlaylists.filter { it.canResync } }
    val platforms = remember(importedPlaylists, batches) {
        (importedPlaylists.map { it.sourcePlatform } + batches.map { it.platform })
            .map { it.trim().lowercase() }
            .filter { it.isNotBlank() }
            .distinct()
    }
    var pendingDeleteConfirm by remember { mutableStateOf<Pair<String, String>?>(null) } // code to label (or "ALL")

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = colors.surface,
        contentColor = colors.onSurface,
        shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Manage imports",
                    style = typo.trackHeadline.copy(fontFamily = NewsreaderFamily, fontSize = 23.sp),
                    color = colors.onSurface
                )
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .clip(CircleShape)
                        .background(colors.surfaceContainerHigh)
                        .clickable(role = Role.Button, onClick = onDismiss),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Rounded.Close, contentDescription = "Close", tint = colors.onSurface, modifier = Modifier.size(16.dp))
                }
            }

            if (importedPlaylists.isEmpty() && batches.isEmpty()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(colors.surfaceContainerLow)
                        .border(1.dp, colors.outlineVariant.copy(alpha = 0.5f), RoundedCornerShape(12.dp))
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "No imported playlists yet",
                        style = typo.bodyMedium,
                        color = colors.onSurfaceVariant
                    )
                    Button(
                        onClick = {
                            onDismiss()
                            onOpenImportSheet()
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = colors.primary, contentColor = colors.onPrimary),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Text("Import playlist", style = typo.bodyMedium.copy(fontWeight = FontWeight.SemiBold))
                    }
                }
            } else {
                batches.lastOrNull()?.let { latest ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(colors.surfaceContainerLow)
                            .border(1.dp, colors.outlineVariant.copy(alpha = 0.55f), RoundedCornerShape(12.dp))
                            .padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = "Last import: ${latest.label}",
                                style = typo.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = colors.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${MigrationSource.labelFor(latest.platform)}, ${latest.playlistIds.size} ${if (latest.playlistIds.size == 1) "playlist" else "playlists"}",
                                style = typo.monoMicro,
                                color = colors.onSurfaceVariant
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        OutlinedButton(onClick = onUndoLastImport, shape = RoundedCornerShape(8.dp)) {
                            Text("Undo", style = typo.bodyMedium.copy(fontSize = 12.sp))
                        }
                    }
                }

                if (syncablePlaylists.isNotEmpty()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Link playlists (${syncablePlaylists.size})",
                            style = typo.monoMicro,
                            color = colors.outline
                        )
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(colors.surfaceContainerHigh)
                                .clickable(enabled = resyncingPlaylistId == null, onClick = onResyncAll)
                                .padding(horizontal = 10.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Icon(Icons.Rounded.Refresh, contentDescription = null, tint = colors.primary, modifier = Modifier.size(14.dp))
                            Text("Re-sync all", style = typo.monoMicro, color = colors.primary)
                        }
                    }

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 260.dp)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        syncablePlaylists.forEach { pl ->
                            val isBusy = resyncingPlaylistId == pl.id
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(colors.surfaceContainerLowest)
                                    .border(1.dp, colors.outlineVariant.copy(alpha = 0.45f), RoundedCornerShape(10.dp))
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(
                                        text = pl.name,
                                        style = typo.bodyMedium.copy(fontWeight = FontWeight.Medium),
                                        color = colors.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "${MigrationSource.labelFor(pl.sourcePlatform)}, ${pl.tracks.size} ${if (pl.tracks.size == 1) "song" else "songs"}",
                                        style = typo.monoMicro,
                                        color = colors.onSurfaceVariant
                                    )
                                }
                                Spacer(Modifier.width(8.dp))
                                if (isBusy) {
                                    CircularProgressIndicator(
                                        color = colors.primary,
                                        strokeWidth = 2.dp,
                                        modifier = Modifier.size(18.dp)
                                    )
                                } else {
                                    OutlinedButton(
                                        onClick = { onResyncPlaylist(pl) },
                                        enabled = resyncingPlaylistId == null,
                                        shape = RoundedCornerShape(8.dp)
                                    ) {
                                        Text("Re-sync", style = typo.bodyMedium.copy(fontSize = 12.sp))
                                    }
                                }
                            }
                        }
                    }
                }

                if (platforms.isNotEmpty()) {
                    Text(
                        text = "Remove by source",
                        style = typo.monoMicro,
                        color = colors.outline
                    )
                    platforms.forEach { code ->
                        val label = MigrationSource.labelFor(code).ifBlank { code }
                        val count = importedPlaylists.count { it.sourcePlatform.equals(code, true) }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(colors.surfaceContainerLow)
                                .border(1.dp, colors.outlineVariant.copy(alpha = 0.45f), RoundedCornerShape(10.dp))
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "$label ($count ${if (count == 1) "playlist" else "playlists"})",
                                style = typo.bodyMedium,
                                color = colors.onSurface
                            )
                            TextButton(onClick = { pendingDeleteConfirm = code to label }) {
                                Icon(Icons.Rounded.DeleteOutline, contentDescription = null, tint = colors.error, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Remove", style = typo.bodyMedium.copy(fontSize = 12.sp), color = colors.error)
                            }
                        }
                    }

                    OutlinedButton(
                        onClick = { pendingDeleteConfirm = "__ALL__" to "all" },
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Delete all imports", color = colors.error, style = typo.bodyMedium)
                    }
                }
            }
        }
    }

    pendingDeleteConfirm?.let { (code, label) ->
        AlertDialog(
            onDismissRequest = { pendingDeleteConfirm = null },
            containerColor = colors.surfaceContainerLowest,
            title = {
                Text(
                    text = if (code == "__ALL__") "Delete all imports?" else "Remove $label imports?",
                    style = typo.editorialSubhead,
                    color = colors.onSurface
                )
            },
            text = {
                Text(
                    text = if (code == "__ALL__") {
                        "Imported playlists and added songs leave your library. Existing songs stay."
                    } else {
                        "Playlists and songs imported from $label leave your library. Existing songs stay."
                    },
                    style = typo.body,
                    color = colors.onSurfaceVariant
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    pendingDeleteConfirm = null
                    if (code == "__ALL__") onDeleteAllImports()
                    else onDeletePlatformImports(code, label)
                }) {
                    Text("Remove", color = colors.error, style = typo.bodyMedium.copy(fontWeight = FontWeight.SemiBold))
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteConfirm = null }) {
                    Text("Cancel", style = typo.bodyMedium)
                }
            }
        )
    }
}
