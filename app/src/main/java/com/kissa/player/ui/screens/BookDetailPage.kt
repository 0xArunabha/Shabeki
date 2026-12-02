package com.kissa.player.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.outlined.BookmarkAdd
import androidx.compose.material.icons.outlined.BookmarkAdded
import androidx.compose.material.icons.outlined.FileOpen
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.DownloadForOffline
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kissa.player.data.model.BookEdition
import com.kissa.player.data.model.BookItem
import com.kissa.player.data.model.BookMediaType
import com.kissa.player.data.model.BookProgress
import com.kissa.player.data.model.KissaPlaylist
import com.kissa.player.data.source.BookMergeEngine
import com.kissa.player.ui.components.KissaLedgerDivider
import com.kissa.player.ui.theme.LocalKissaColors
import com.kissa.player.ui.theme.LocalKissaTypography
import com.kissa.player.ui.theme.forScript
import com.kissa.player.ui.theme.stylizeScriptText
import kotlin.math.roundToInt

/** Dedicated full-screen book details page with cover, synopsis, reading time, and edition/source picker. */
@Composable
fun BookDetailPage(
    book: BookItem,
    progress: BookProgress?,
    isSaved: Boolean,
    isOffline: Boolean,
    isDownloading: Boolean,
    isLoadingBook: Boolean,
    measuredWpm: Int = 220,
    playlists: List<KissaPlaylist> = emptyList(),
    pairedPlaylistId: String? = null,
    onSelectEdition: (BookEdition) -> Unit,
    onReadEbook: (BookItem) -> Unit,
    onListenAudiobook: (BookItem, Int, Long) -> Unit,
    onOpenExternalSample: (BookItem) -> Unit,
    onAttachLocalEbook: (BookItem) -> Unit,
    onAttachLocalAudio: (BookItem) -> Unit,
    onToggleSave: (BookItem) -> Unit,
    onToggleOffline: (BookItem) -> Unit,
    onToggleFinished: (BookItem, Boolean) -> Unit,
    onPairPlaylist: (String?) -> Unit = {},
    onShareBookCard: () -> Unit = {},
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalKissaColors.current
    val typo = LocalKissaTypography.current
    var showPairingDialog by remember { mutableStateOf(false) }
    val pairedPlaylist = remember(playlists, pairedPlaylistId) {
        playlists.firstOrNull { it.id == pairedPlaylistId }
    }
    val estimatedMins = remember(book, measuredWpm) {
        BookMergeEngine.estimateReadingMinutes(book, measuredWpm)
    }
    val detailTimeLeft = remember(book, progress, measuredWpm) {
        estimateBookTimeLeftLabel(book, progress, measuredWpm)
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.surface)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        // Top navigation bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(role = Role.Button, onClickLabel = "Go back", onClick = onBack)
                    .padding(horizontal = 6.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = "Back",
                    tint = colors.onSurface,
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    text = "Book Details",
                    style = typo.bodyMedium.copy(fontSize = 15.sp, fontWeight = FontWeight.SemiBold),
                    color = colors.onSurface
                )
            }

            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (book.sourceName.isNotBlank()) {
                    Text(
                        text = book.sourceName.uppercase(),
                        style = typo.monoMicro,
                        color = colors.primary
                    )
                }
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(colors.surfaceContainer)
                        .clickable(role = Role.Button, onClickLabel = "Share book card", onClick = onShareBookCard),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Outlined.Share, contentDescription = "Share book card", tint = colors.onSurface, modifier = Modifier.size(18.dp))
                }
            }
        }
        KissaLedgerDivider()

        if (showPairingDialog) {
            AlertDialog(
                onDismissRequest = { showPairingDialog = false },
                title = { Text("Pair Ambient Playlist", style = typo.editorialSubhead) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "Plays automatically when you open '${book.title}'.",
                            style = typo.body.copy(fontSize = 13.sp),
                            color = colors.onSurfaceVariant
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (pairedPlaylistId == null) colors.primaryContainer else colors.surfaceContainer)
                                .clickable {
                                    onPairPlaylist(null)
                                    showPairingDialog = false
                                }
                                .padding(horizontal = 12.dp, vertical = 10.dp)
                        ) {
                            Text("None (Silent Reading)", style = typo.bodyMedium, color = colors.onSurface)
                        }
                        if (playlists.isEmpty()) {
                            Text(
                                text = "Create a playlist in Music Library first to pair it here.",
                                style = typo.body.copy(fontSize = 12.sp),
                                color = colors.outline
                            )
                        } else {
                            playlists.forEach { pl ->
                                val selected = pl.id == pairedPlaylistId
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(if (selected) colors.primaryContainer else colors.surfaceContainer)
                                        .clickable {
                                            onPairPlaylist(pl.id)
                                            showPairingDialog = false
                                        }
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(pl.name, style = typo.bodyMedium, color = colors.onSurface, modifier = Modifier.weight(1f))
                                    Text("${pl.tracks.size} trk", style = typo.monoMicro, color = colors.onSurfaceVariant)
                                }
                            }
                        }
                    }
                },
                confirmButton = {
                    TextButton(onClick = { showPairingDialog = false }) { Text("DONE") }
                }
            )
        }

        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 18.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item(key = "hero") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    Box(
                        modifier = Modifier
                            .width(114.dp)
                            .height(166.dp)
                            .shadow(6.dp, RoundedCornerShape(8.dp))
                            .clip(RoundedCornerShape(8.dp))
                            .background(colors.surfaceContainer)
                            .border(1.dp, colors.outlineVariant.copy(alpha = 0.45f), RoundedCornerShape(8.dp))
                    ) {
                        BookCoverArtwork(book = book, modifier = Modifier.fillMaxSize())
                    }

                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = buildString {
                                append(book.mediaType.badge)
                                if (book.sourceFormat.isNotBlank()) append(" · ${book.sourceFormat}")
                                if (book.language.isNotBlank()) append(" · ${book.language}")
                                if (book.yearLabel.isNotBlank()) append(" · ${book.yearLabel}")
                            },
                            style = typo.monoMicro,
                            color = colors.primary
                        )

                        Text(
                            text = stylizeScriptText(book.title, useSerif = true),
                            style = typo.trackHeadline.forScript(book.title, useSerif = true),
                            color = colors.onSurface,
                            maxLines = 4,
                            overflow = TextOverflow.Ellipsis
                        )

                        Text(
                            text = stylizeScriptText(book.author),
                            style = typo.bodyMedium.copy(fontSize = 15.sp).forScript(book.author),
                            color = colors.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )

                        if (book.narrator.isNotBlank()) {
                            val readBy = "Read by ${book.narrator}"
                            Text(
                                text = stylizeScriptText(readBy),
                                style = typo.body.copy(fontSize = 13.sp, fontStyle = FontStyle.Italic).forScript(readBy),
                                color = colors.secondary,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        // Reading time / progress telemetry
                        val isDone = progress?.isFinished == true
                        val pct = ((progress?.progressFraction ?: 0f) * 100f).roundToInt().coerceIn(0, 100)
                        val timeText = when {
                            isDone -> "Finished ✓"
                            detailTimeLeft != null && pct > 0 -> "$pct% · $detailTimeLeft"
                            book.mediaType == BookMediaType.AUDIOBOOK && book.totalDurationMs > 0L ->
                                "${book.chapters.size.coerceAtLeast(book.chapterCount)} ch · ${formatHoursMinutes(book.totalDurationMs)}"
                            estimatedMins > 0 -> {
                                val hrs = estimatedMins / 60
                                val mins = estimatedMins % 60
                                val span = if (hrs > 0) "~${hrs}h ${mins}m" else "~${mins}m"
                                "Est. reading time: $span ($measuredWpm wpm)"
                            }
                            else -> null
                        }
                        if (timeText != null) {
                            Text(
                                text = timeText,
                                style = typo.body.copy(fontSize = 12.sp, fontWeight = FontWeight.Medium),
                                color = colors.primary
                            )
                        }

                        if (isLoadingBook) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                CircularProgressIndicator(
                                    color = colors.primary,
                                    strokeWidth = 2.dp,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = "Fetching full edition metadata...",
                                    style = typo.body.copy(fontSize = 12.sp),
                                    color = colors.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }

            // Merged Editions & Source Choice
            if (book.editions.size > 1) {
                item(key = "editions") {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "EDITIONS & FORMATS (${book.editions.size})",
                            style = typo.uiMicro,
                            color = colors.outline
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            book.editions.forEach { edition ->
                                val selected = if (edition.bookId.isNotBlank()) {
                                    edition.bookId == book.id &&
                                        edition.mediaType == book.mediaType &&
                                        edition.format.equals(book.sourceFormat, ignoreCase = true)
                                } else {
                                    edition.sourceId == book.sourceId &&
                                        edition.format.equals(book.sourceFormat, ignoreCase = true) &&
                                        edition.downloadUrl == book.downloadUrl
                                }
                                Row(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(if (selected) colors.primaryContainer else colors.surfaceContainer)
                                        .border(
                                            1.dp,
                                            if (selected) colors.primary else colors.outlineVariant.copy(alpha = 0.55f),
                                            RoundedCornerShape(8.dp)
                                        )
                                        .clickable(
                                            role = Role.RadioButton,
                                            onClickLabel = "Switch to ${edition.label}"
                                        ) { onSelectEdition(edition) }
                                        .padding(horizontal = 11.dp, vertical = 7.dp)
                                ) {
                                    Text(
                                        text = edition.label,
                                        style = typo.bodyMedium.copy(
                                            fontSize = 12.sp,
                                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                        ),
                                        color = if (selected) colors.onPrimaryContainer else colors.onSurfaceVariant,
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Primary Actions (Read / Listen + Download + Add to Shelf)
            item(key = "actions") {
                if (book.isPreviewOnly) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(colors.surfaceContainerLow)
                                .border(0.75.dp, colors.outlineVariant.copy(alpha = 0.55f), RoundedCornerShape(8.dp))
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Info,
                                contentDescription = null,
                                tint = colors.primary,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = book.availabilityNote.ifBlank {
                                    "Preview edition — open online sample or attach a local EPUB/audio copy."
                                },
                                style = typo.body.copy(fontSize = 13.sp),
                                color = colors.onSurfaceVariant
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            val hasSample = !book.externalUrl.isNullOrBlank()
                            Row(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(46.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (hasSample) colors.primary else colors.surfaceContainerHigh)
                                    .clickable(
                                        enabled = hasSample,
                                        role = Role.Button,
                                        onClickLabel = "Open online sample"
                                    ) { onOpenExternalSample(book) }
                                    .padding(horizontal = 14.dp),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                                    contentDescription = null,
                                    tint = if (hasSample) colors.onPrimary else colors.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = "READ SAMPLE / BORROW",
                                    style = typo.uiMicro,
                                    color = if (hasSample) colors.onPrimary else colors.onSurfaceVariant
                                )
                            }

                            Row(
                                modifier = Modifier
                                    .height(46.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (isSaved) colors.primaryContainer else colors.surfaceContainer)
                                    .clickable(
                                        role = Role.Button,
                                        onClickLabel = if (isSaved) "Remove from shelf" else "Add to shelf"
                                    ) { onToggleSave(book) }
                                    .padding(horizontal = 14.dp),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = if (isSaved) Icons.Outlined.BookmarkAdded else Icons.Outlined.BookmarkAdd,
                                    contentDescription = null,
                                    tint = if (isSaved) colors.primary else colors.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = if (isSaved) "ON SHELF" else "ADD TO SHELF",
                                    style = typo.uiMicro,
                                    color = if (isSaved) colors.primary else colors.onSurface
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(42.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(colors.surfaceContainer)
                                    .border(0.75.dp, colors.outlineVariant.copy(alpha = 0.6f), RoundedCornerShape(8.dp))
                                    .clickable(role = Role.Button, onClickLabel = "Attach EPUB or TXT") {
                                        onAttachLocalEbook(book)
                                    }
                                    .padding(horizontal = 10.dp),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Outlined.FileOpen, contentDescription = null, tint = colors.primary, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("ATTACH EPUB/TXT", style = typo.monoMicro.copy(fontWeight = FontWeight.Bold), color = colors.onSurface)
                            }
                            Row(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(42.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(colors.surfaceContainer)
                                    .border(0.75.dp, colors.outlineVariant.copy(alpha = 0.6f), RoundedCornerShape(8.dp))
                                    .clickable(role = Role.Button, onClickLabel = "Attach audio chapters") {
                                        onAttachLocalAudio(book)
                                    }
                                    .padding(horizontal = 10.dp),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Rounded.Headphones, contentDescription = null, tint = colors.primary, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("ATTACH AUDIO", style = typo.monoMicro.copy(fontWeight = FontWeight.Bold), color = colors.onSurface)
                            }
                        }
                    }
                } else {
                    val hasProgress = progress != null &&
                        (progress.chapterIndex > 0 || progress.positionMs > 3000L || progress.progressFraction > 0.02f)
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(colors.primary)
                                .clickable(
                                    role = Role.Button,
                                    onClickLabel = if (book.mediaType == BookMediaType.EBOOK) "Open in reader" else "Play audiobook"
                                ) {
                                    if (book.mediaType == BookMediaType.EBOOK) {
                                        onReadEbook(book)
                                    } else {
                                        onListenAudiobook(book, progress?.chapterIndex ?: 0, progress?.positionMs ?: 0L)
                                    }
                                },
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = if (book.mediaType == BookMediaType.EBOOK) Icons.AutoMirrored.Rounded.MenuBook else Icons.Rounded.Headphones,
                                contentDescription = null,
                                tint = colors.onPrimary,
                                modifier = Modifier.size(19.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = when {
                                    book.mediaType == BookMediaType.EBOOK && hasProgress -> "RESUME READING"
                                    book.mediaType == BookMediaType.EBOOK -> "READ BOOK"
                                    hasProgress -> "RESUME AUDIOBOOK"
                                    else -> "LISTEN TO AUDIOBOOK"
                                },
                                style = typo.uiMicro,
                                color = colors.onPrimary
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            // Download offline button
                            Row(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(42.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (isOffline || isDownloading) colors.primaryContainer else colors.surfaceContainer)
                                    .clickable(
                                        role = Role.Button,
                                        onClickLabel = if (isOffline) "Remove offline copy" else "Download offline"
                                    ) { onToggleOffline(book) }
                                    .padding(horizontal = 10.dp),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (isDownloading) {
                                    CircularProgressIndicator(
                                        color = colors.primary,
                                        strokeWidth = 2.dp,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text("SAVING...", style = typo.uiMicro, color = colors.primary)
                                } else {
                                    Icon(
                                        imageVector = if (isOffline) Icons.Rounded.DownloadDone else Icons.Rounded.DownloadForOffline,
                                        contentDescription = null,
                                        tint = if (isOffline) colors.primary else colors.onSurfaceVariant,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        text = if (isOffline) "OFFLINE" else "DOWNLOAD",
                                        style = typo.uiMicro,
                                        color = if (isOffline) colors.primary else colors.onSurface
                                    )
                                }
                            }

                            // Add to Shelf button
                            Row(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(42.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (isSaved) colors.primaryContainer else colors.surfaceContainer)
                                    .clickable(
                                        role = Role.Button,
                                        onClickLabel = if (isSaved) "Remove from shelf" else "Add to shelf"
                                    ) { onToggleSave(book) }
                                    .padding(horizontal = 10.dp),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = if (isSaved) Icons.Outlined.BookmarkAdded else Icons.Outlined.BookmarkAdd,
                                    contentDescription = null,
                                    tint = if (isSaved) colors.primary else colors.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = if (isSaved) "ON SHELF" else "ADD SHELF",
                                    style = typo.uiMicro,
                                    color = if (isSaved) colors.primary else colors.onSurface
                                )
                            }

                            val isFinished = progress?.isFinished == true
                            Box(
                                modifier = Modifier
                                    .size(42.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (isFinished) colors.primary else colors.surfaceContainer)
                                    .clickable(
                                        role = Role.Button,
                                        onClickLabel = if (isFinished) "Mark unfinished" else "Mark finished"
                                    ) { onToggleFinished(book, !isFinished) },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.CheckCircle,
                                    contentDescription = if (isFinished) "Mark as unfinished" else "Mark as finished",
                                    tint = if (isFinished) colors.onPrimary else colors.onSurfaceVariant,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }
                }
            }

            if (book.mediaType == BookMediaType.EBOOK) {
                item(key = "pairing") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(colors.surfaceContainerLow)
                            .border(1.dp, colors.outlineVariant.copy(alpha = 0.5f), RoundedCornerShape(12.dp))
                            .clickable(role = Role.Button, onClickLabel = "Pair ambient music playlist") {
                                showPairingDialog = true
                            }
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Outlined.MusicNote, contentDescription = null, tint = colors.primary, modifier = Modifier.size(18.dp))
                            Column {
                                Text("AMBIENT MUSIC PAIRING", style = typo.uiMicro, color = colors.onSurface)
                                Text(
                                    text = pairedPlaylist?.let { "${it.name} (${it.tracks.size} tracks) · starts on open" }
                                        ?: "None — tap to attach a playlist when reading",
                                    style = typo.body.copy(fontSize = 12.sp),
                                    color = if (pairedPlaylist != null) colors.primary else colors.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        Text(
                            text = if (pairedPlaylist != null) "CHANGE" else "PAIR",
                            style = typo.uiMicro,
                            color = colors.primary
                        )
                    }
                }
            }

            if (book.description.isNotBlank()) {
                item(key = "synopsis") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(colors.surfaceContainerLow)
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text("SYNOPSIS & EDITION NOTES", style = typo.uiMicro, color = colors.outline)
                        Text(
                            text = stylizeScriptText(book.description),
                            style = typo.body.forScript(book.description),
                            color = colors.onSurfaceVariant
                        )
                    }
                }
            }

            if (book.mediaType == BookMediaType.AUDIOBOOK && book.chapters.isNotEmpty()) {
                item(key = "chapters_hdr") {
                    KissaLedgerDivider()
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = "CHAPTERS (${book.chapters.size})",
                        style = typo.uiMicro,
                        color = colors.primary
                    )
                }
                items(book.chapters, key = { "page_ch_${it.index}" }) { chapter ->
                    val isCurrent = progress?.chapterIndex == chapter.index
                    AudiobookChapterRow(
                        chapter = chapter,
                        isCurrent = isCurrent,
                        onClick = {
                            onListenAudiobook(
                                book,
                                chapter.index,
                                if (isCurrent) progress?.positionMs ?: 0L else 0L
                            )
                        }
                    )
                }
            }
        }
    }
}
