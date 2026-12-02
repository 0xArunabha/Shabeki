package com.kissa.player.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.outlined.BookmarkAdd
import androidx.compose.material.icons.outlined.BookmarkAdded
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.FileOpen
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.DownloadForOffline
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.kissa.player.data.model.AudiobookChapter
import com.kissa.player.data.model.BookItem
import com.kissa.player.data.model.BookMediaType
import com.kissa.player.ui.components.AnimatedEqualizerBars
import com.kissa.player.ui.components.kissaTactilePress
import com.kissa.player.data.model.BookProgress
import com.kissa.player.ui.components.KissaLedgerDivider
import com.kissa.player.ui.components.KissaOfflineActionButton
import com.kissa.player.ui.theme.LocalKissaColors
import com.kissa.player.ui.theme.LocalKissaTypography
import com.kissa.player.ui.theme.forScript
import com.kissa.player.ui.theme.stylizeScriptText
import kotlin.math.roundToInt

/** Portrait folio cover art renderer with a calm book-spine fallback when cover is absent. */
@Composable
fun BookCoverArtwork(
    book: BookItem,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var failed by remember(book.id, book.coverUri) { mutableStateOf(false) }
    var showFallback by remember(book.id, book.coverUri) { mutableStateOf(true) }

    Box(modifier = modifier) {
        if (showFallback || book.coverUri.isNullOrBlank() || failed) {
            BookSpineFallback(book = book, modifier = Modifier.fillMaxSize())
        }
        if (!book.coverUri.isNullOrBlank() && !failed) {
            AsyncImage(
                model = remember(book.coverUri) {
                    ImageRequest.Builder(context)
                        .data(book.coverUri)
                        .size(280)
                        .crossfade(false)
                        .build()
                },
                contentDescription = book.title,
                contentScale = ContentScale.Crop,
                onSuccess = { showFallback = false },
                onError = { failed = true },
                modifier = Modifier.fillMaxSize()
            )
        }
    }
}

@Composable
private fun BookSpineFallback(
    book: BookItem,
    modifier: Modifier = Modifier
) {
    val colors = LocalKissaColors.current
    val typo = LocalKissaTypography.current
    Row(
        modifier = modifier
            .background(colors.surfaceContainerHigh)
    ) {
        Box(
            modifier = Modifier
                .width(8.dp)
                .fillMaxHeight()
                .background(colors.primary.copy(alpha = 0.85f))
        )
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 8.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = book.mediaType.badge,
                style = typo.monoMicro,
                color = colors.primary,
                maxLines = 1
            )
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = book.title,
                    style = typo.ledgerTitle.copy(
                        fontFamily = if (com.kissa.player.ui.reader.containsBengaliScript(book.title)) {
                            com.kissa.player.ui.theme.NotoSerifBengaliFamily
                        } else {
                            com.kissa.player.ui.theme.NewsreaderFamily
                        },
                        fontSize = 13.sp,
                        lineHeight = 16.sp
                    ),
                    color = colors.onSurface,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = book.author,
                    style = typo.body.copy(fontSize = 12.sp),
                    color = colors.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

fun estimateBookTimeLeftLabel(
    book: BookItem,
    progress: BookProgress?,
    measuredWpm: Int = 220
): String? {
    if (progress?.isFinished == true) return "FINISHED"
    if (book.mediaType == BookMediaType.AUDIOBOOK) {
        val totalMs = book.totalDurationMs.takeIf { it > 0L } ?: return null
        val frac = (progress?.progressFraction ?: 0f).coerceIn(0f, 1f)
        val remMs = (totalMs * (1f - frac)).toLong()
        if (remMs < 60_000L && frac > 0.98f) return "FINISHED"
        return "${formatHoursMinutes(remMs)} left"
    }
    val words = progress?.totalWords ?: 0
    if (words <= 0) return null
    val mins = com.kissa.player.ui.reader.minutesLeftInBook(
        totalWords = words,
        progressFraction = progress?.progressFraction ?: 0f,
        wordsPerMinute = measuredWpm
    )
    return if (mins <= 0) "About 1m left" else "${formatMinutesHours(mins)} left"
}

private fun formatMinutesHours(totalMinutes: Int): String {
    val safe = totalMinutes.coerceAtLeast(1)
    val hrs = safe / 60
    val mins = safe % 60
    return if (hrs > 0) "~${hrs}h ${mins}m" else "~${mins}m"
}

/** Vertical paperback sleeve card used in horizontal Dostoy Desk shelves. */
@Composable
fun DostoyBookCard(
    book: BookItem,
    progress: BookProgress?,
    isOffline: Boolean,
    measuredWpm: Int = 220,
    onClick: () -> Unit
) {
    val colors = LocalKissaColors.current
    val typo = LocalKissaTypography.current
    val isFinished = progress?.isFinished == true
    val timeLeftLabel = estimateBookTimeLeftLabel(book, progress, measuredWpm)

    Column(
        modifier = Modifier
            .width(116.dp)
            .clickable(onClick = onClick)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(0.68f)
                .shadow(2.dp, RoundedCornerShape(8.dp))
                .clip(RoundedCornerShape(8.dp))
                .background(colors.surfaceContainer)
                .border(1.dp, colors.outlineVariant.copy(alpha = 0.45f), RoundedCornerShape(8.dp))
        ) {
            BookCoverArtwork(
                book = book,
                modifier = Modifier.fillMaxSize()
            )
            val pillLabel = when {
                isFinished -> "DONE"
                isOffline -> "OFFLINE"
                book.isPreviewOnly -> "PREVIEW"
                book.mediaType == BookMediaType.AUDIOBOOK ->
                    if (book.totalDurationMs > 0L) formatHoursMinutes(book.totalDurationMs) else "${book.chapterCount} CH"
                else -> book.sourceFormat.ifBlank { "EPUB" }
            }
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(5.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(if (isFinished) colors.primary else colors.inverseSurface.copy(alpha = 0.82f))
                    .padding(horizontal = 5.dp, vertical = 2.dp)
            ) {
                Text(
                    text = pillLabel,
                    style = typo.monoMicro.copy(fontSize = 12.sp),
                    color = if (isFinished) colors.onPrimary else colors.surfaceContainerLowest
                )
            }
            if (progress != null && progress.progressFraction > 0.01f) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .fillMaxWidth()
                        .height(3.dp)
                        .background(colors.surfaceContainerHighest.copy(alpha = 0.85f))
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(if (isFinished) 1f else progress.progressFraction.coerceIn(0.02f, 1f))
                            .height(3.dp)
                            .background(colors.primary)
                    )
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(
            text = stylizeScriptText(book.title),
            style = typo.ledgerTitle.copy(fontSize = 14.sp).forScript(book.title),
            color = colors.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = stylizeScriptText(book.author),
            style = typo.body.copy(fontSize = 12.sp).forScript(book.author),
            color = colors.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        if (timeLeftLabel != null) {
            val pct = ((progress?.progressFraction ?: 0f) * 100f).roundToInt().coerceIn(0, 100)
            val statusLine = when {
                isFinished -> "Finished"
                pct > 0 -> "$pct% · $timeLeftLabel"
                else -> timeLeftLabel
            }
            Text(
                text = statusLine,
                style = typo.body.copy(fontSize = 12.sp),
                color = colors.primary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/** Borderless hairline ledger row for Catalog search results and Saved Shelf works. */
@Composable
fun DostoyBookLedgerRow(
    book: BookItem,
    progress: BookProgress?,
    isSaved: Boolean,
    isOffline: Boolean,
    isDownloading: Boolean,
    measuredWpm: Int = 220,
    onOpenDetail: () -> Unit,
    onToggleSave: () -> Unit,
    onToggleOffline: (() -> Unit)? = null
) {
    val colors = LocalKissaColors.current
    val typo = LocalKissaTypography.current
    val isFinished = progress?.isFinished == true
    val timeLeftLabel = estimateBookTimeLeftLabel(book, progress, measuredWpm)

    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onOpenDetail)
                .padding(horizontal = 4.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .width(44.dp)
                    .height(62.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(colors.surfaceContainer)
                    .border(0.75.dp, colors.outlineVariant.copy(alpha = 0.4f), RoundedCornerShape(6.dp))
            ) {
                BookCoverArtwork(
                    book = book,
                    modifier = Modifier.fillMaxSize()
                )
            }

            Spacer(Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = stylizeScriptText(book.title),
                    style = typo.ledgerTitle.forScript(book.title),
                    color = colors.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = stylizeScriptText(book.author),
                    style = typo.body.copy(fontSize = 12.sp).forScript(book.author),
                    color = colors.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                val metaText = buildString {
                    append(book.mediaType.badge)
                    if (book.mediaType == BookMediaType.AUDIOBOOK) {
                        if (book.chapterCount > 0) append(" · ${book.chapterCount} CH")
                        if (book.totalDurationMs > 0L) append(" · ${formatHoursMinutes(book.totalDurationMs)}")
                    } else {
                        if (book.sourceFormat.isNotBlank()) append(" · ${book.sourceFormat}")
                        if (book.editions.any { it.mediaType == BookMediaType.AUDIOBOOK }) append(" · AUDIOBOOK")
                        if (book.editions.size > 1) append(" · +${book.editions.size - 1} ED")
                        else if (book.sourceName.isNotBlank()) append(" · ${book.sourceName}")
                        if (book.yearLabel.isNotBlank() && book.yearLabel != "ARCHIVE") append(" · ${book.yearLabel}")
                    }
                    when {
                        isFinished -> append(" · FINISHED ✓")
                        progress != null && progress.progressFraction > 0.01f -> {
                            val pct = (progress.progressFraction * 100f).roundToInt().coerceIn(1, 100)
                            append(" · $pct%")
                            if (timeLeftLabel != null) append(" · $timeLeftLabel")
                        }
                        timeLeftLabel != null -> append(" · $timeLeftLabel")
                    }
                    if (isOffline) append(" · OFFLINE")
                }
                Text(
                    text = metaText,
                    style = typo.monoMicro.copy(fontSize = 12.sp),
                    color = if (isFinished || isOffline || (progress != null && progress.progressFraction > 0.01f)) colors.primary else colors.outline,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (onToggleOffline != null && book.hasInAppContent) {
                KissaOfflineActionButton(
                    isCachedOffline = isOffline,
                    isDownloadingOffline = isDownloading,
                    onClick = onToggleOffline
                )
            }

            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(if (isSaved) colors.primaryContainer.copy(alpha = 0.8f) else Color.Transparent)
                    .clickable(onClick = onToggleSave),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (isSaved) Icons.Outlined.BookmarkAdded else Icons.Outlined.BookmarkAdd,
                    contentDescription = if (isSaved) "Remove from shelf" else "Save to shelf",
                    tint = if (isSaved) colors.primary else colors.onSurfaceVariant,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
        KissaLedgerDivider()
    }
}

/** Edition detail sheet with synopsis, chapters (for audiobooks), Read/Listen CTA, Save & Offline cache. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BookEditionSheet(
    book: BookItem,
    progress: BookProgress?,
    isSaved: Boolean,
    isOffline: Boolean,
    isDownloading: Boolean,
    isLoadingBook: Boolean,
    measuredWpm: Int = 220,
    onReadEbook: (BookItem) -> Unit,
    onListenAudiobook: (BookItem, Int, Long) -> Unit,
    onOpenExternalSample: (BookItem) -> Unit,
    onAttachLocalEbook: (BookItem) -> Unit,
    onAttachLocalAudio: (BookItem) -> Unit,
    onToggleSave: (BookItem) -> Unit,
    onToggleOffline: (BookItem) -> Unit,
    onToggleFinished: (BookItem, Boolean) -> Unit = { _, _ -> },
    onDismiss: () -> Unit
) {
    val colors = LocalKissaColors.current
    val typo = LocalKissaTypography.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = colors.surfaceContainerLow,
        contentColor = colors.onSurface,
        shape = RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp)
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 600.dp)
                .navigationBarsPadding()
                .padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    Box(
                        modifier = Modifier
                            .width(86.dp)
                            .height(124.dp)
                            .shadow(4.dp, RoundedCornerShape(8.dp))
                            .clip(RoundedCornerShape(8.dp))
                            .background(colors.surfaceContainer)
                    ) {
                        BookCoverArtwork(book = book, modifier = Modifier.fillMaxSize())
                    }
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = buildString {
                                append(book.mediaType.badge)
                                if (book.sourceFormat.isNotBlank()) append(" · ${book.sourceFormat}")
                                if (book.yearLabel.isNotBlank()) append(" · ${book.yearLabel}")
                            },
                            style = typo.monoMicro,
                            color = colors.primary
                        )
                        Text(
                            text = stylizeScriptText(book.title, useSerif = true),
                            style = typo.trackHeadline.forScript(book.title, useSerif = true),
                            color = colors.onSurface,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = stylizeScriptText(book.author),
                            style = typo.bodyMedium.forScript(book.author),
                            color = colors.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (book.narrator.isNotBlank()) {
                            val readBy = "Read by ${book.narrator}"
                            Text(
                                text = stylizeScriptText(readBy),
                                style = typo.body.copy(fontSize = 12.sp, fontStyle = FontStyle.Italic).forScript(readBy),
                                color = colors.secondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        if (book.mediaType == BookMediaType.AUDIOBOOK && book.totalDurationMs > 0L) {
                            Text(
                                text = "${book.chapters.size.coerceAtLeast(book.chapterCount)} chapters · ${formatHoursMinutes(book.totalDurationMs)}",
                                style = typo.monoMicro.copy(fontSize = 12.sp),
                                color = colors.outline
                            )
                        }
                        val detailTimeLeft = estimateBookTimeLeftLabel(book, progress, measuredWpm)
                        if (detailTimeLeft != null || progress?.isFinished == true) {
                            val isDone = progress?.isFinished == true
                            val pct = ((progress?.progressFraction ?: 0f) * 100f).roundToInt().coerceIn(0, 100)
                            val wpmNote = if (book.mediaType == BookMediaType.EBOOK) " ($measuredWpm wpm)" else ""
                            Text(
                                text = when {
                                    isDone -> "Completed ✓"
                                    pct > 0 -> "$pct% read · $detailTimeLeft$wpmNote"
                                    else -> "${detailTimeLeft.orEmpty()}$wpmNote"
                                },
                                style = typo.body.copy(fontSize = 12.sp, fontWeight = FontWeight.Medium),
                                color = colors.primary
                            )
                        }
                    }
                }
            }

            if (book.isPreviewOnly) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(colors.surfaceContainer)
                                .border(0.75.dp, colors.outlineVariant.copy(alpha = 0.55f), RoundedCornerShape(8.dp))
                                .padding(horizontal = 12.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Info,
                                contentDescription = null,
                                tint = colors.primary,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = book.availabilityNote.ifBlank {
                                    "Under copyright — full edition isn't bundled free. Preview online or attach your EPUB/audio."
                                },
                                style = typo.body.copy(fontSize = 12.sp, lineHeight = 16.sp),
                                color = colors.onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            val hasSampleUrl = !book.externalUrl.isNullOrBlank()
                            Row(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(44.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(if (hasSampleUrl) colors.primary else colors.surfaceContainerHigh)
                                    .clickable(enabled = hasSampleUrl) { onOpenExternalSample(book) }
                                    .padding(horizontal = 14.dp),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                                    contentDescription = null,
                                    tint = if (hasSampleUrl) colors.onPrimary else colors.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = "READ SAMPLE / BORROW",
                                    style = typo.uiMicro,
                                    color = if (hasSampleUrl) colors.onPrimary else colors.onSurfaceVariant
                                )
                            }

                            Box(
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(if (isSaved) colors.primaryContainer else colors.surfaceContainer)
                                    .clickable { onToggleSave(book) },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = if (isSaved) Icons.Outlined.BookmarkAdded else Icons.Outlined.BookmarkAdd,
                                    contentDescription = if (isSaved) "Remove from shelf" else "Save to shelf",
                                    tint = if (isSaved) colors.primary else colors.onSurfaceVariant,
                                    modifier = Modifier.size(20.dp)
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
                                    .height(40.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(colors.surfaceContainer)
                                    .border(0.75.dp, colors.outlineVariant.copy(alpha = 0.6f), RoundedCornerShape(8.dp))
                                    .clickable { onAttachLocalEbook(book) }
                                    .padding(horizontal = 10.dp),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.FileOpen,
                                    contentDescription = null,
                                    tint = colors.primary,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = "ATTACH EPUB/TXT",
                                    style = typo.monoMicro.copy(fontWeight = FontWeight.Bold),
                                    color = colors.onSurface,
                                    maxLines = 1
                                )
                            }

                            Row(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(40.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(colors.surfaceContainer)
                                    .border(0.75.dp, colors.outlineVariant.copy(alpha = 0.6f), RoundedCornerShape(8.dp))
                                    .clickable { onAttachLocalAudio(book) }
                                    .padding(horizontal = 10.dp),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Headphones,
                                    contentDescription = null,
                                    tint = colors.primary,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = "ATTACH AUDIO",
                                    style = typo.monoMicro.copy(fontWeight = FontWeight.Bold),
                                    color = colors.onSurface,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
            } else {
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val hasProgress = progress != null && (progress.chapterIndex > 0 || progress.positionMs > 3000L || progress.progressFraction > 0.02f)
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .height(44.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(colors.primary)
                                .clickable(enabled = !isLoadingBook) {
                                    if (book.mediaType == BookMediaType.EBOOK) {
                                        onReadEbook(book)
                                    } else {
                                        val chIdx = progress?.chapterIndex ?: 0
                                        val posMs = progress?.positionMs ?: 0L
                                        onListenAudiobook(book, chIdx, posMs)
                                    }
                                }
                                .padding(horizontal = 14.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (isLoadingBook) {
                                CircularProgressIndicator(
                                    color = colors.onPrimary,
                                    strokeWidth = 2.dp,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(8.dp))
                                Text("LOADING EDITION...", style = typo.uiMicro, color = colors.onPrimary)
                            } else {
                                Icon(
                                    imageVector = if (book.mediaType == BookMediaType.EBOOK) {
                                        Icons.AutoMirrored.Rounded.MenuBook
                                    } else {
                                        Icons.Rounded.Headphones
                                    },
                                    contentDescription = null,
                                    tint = colors.onPrimary,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = when {
                                        book.mediaType == BookMediaType.EBOOK && hasProgress -> "CONTINUE READING"
                                        book.mediaType == BookMediaType.EBOOK -> "OPEN READER"
                                        hasProgress -> "RESUME CH. ${(progress?.chapterIndex ?: 0) + 1}"
                                        else -> "LISTEN CHAPTER 1"
                                    },
                                    style = typo.uiMicro,
                                    color = colors.onPrimary
                                )
                            }
                        }

                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (isSaved) colors.primaryContainer else colors.surfaceContainer)
                                .clickable { onToggleSave(book) },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = if (isSaved) Icons.Outlined.BookmarkAdded else Icons.Outlined.BookmarkAdd,
                                contentDescription = if (isSaved) "Remove from shelf" else "Save to shelf",
                                tint = if (isSaved) colors.primary else colors.onSurfaceVariant,
                                modifier = Modifier.size(20.dp)
                            )
                        }

                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (isOffline || isDownloading) colors.primaryContainer else colors.surfaceContainer)
                                .clickable { onToggleOffline(book) },
                            contentAlignment = Alignment.Center
                        ) {
                            if (isDownloading) {
                                CircularProgressIndicator(
                                    color = colors.primary,
                                    strokeWidth = 2.dp,
                                    modifier = Modifier.size(18.dp)
                                )
                            } else {
                                Icon(
                                    imageVector = if (isOffline) Icons.Rounded.DownloadDone else Icons.Rounded.DownloadForOffline,
                                    contentDescription = if (isOffline) "Remove offline copy" else "Download offline",
                                    tint = if (isOffline) colors.primary else colors.onSurfaceVariant,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                        val isFinished = progress?.isFinished == true
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (isFinished) colors.primary else colors.surfaceContainer)
                                .clickable { onToggleFinished(book, !isFinished) },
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

            if (book.description.isNotBlank()) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("EDITION NOTES", style = typo.uiMicro, color = colors.outline)
                        Text(
                            text = stylizeScriptText(book.description),
                            style = typo.body.forScript(book.description),
                            color = colors.onSurfaceVariant,
                            maxLines = 6,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            if (book.mediaType == BookMediaType.AUDIOBOOK && book.chapters.isNotEmpty()) {
                item {
                    KissaLedgerDivider()
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = "CHAPTERS (${book.chapters.size})",
                        style = typo.uiMicro,
                        color = colors.primary
                    )
                }
                items(book.chapters, key = { "dlg_ch_${it.index}" }) { chapter ->
                    val isCurrent = progress?.chapterIndex == chapter.index
                    AudiobookChapterRow(
                        chapter = chapter,
                        isCurrent = isCurrent,
                        onClick = { onListenAudiobook(book, chapter.index, if (isCurrent) progress?.positionMs ?: 0L else 0L) }
                    )
                }
            }

            item { Spacer(Modifier.height(16.dp)) }
        }
    }
}

@Composable
fun AudiobookChapterRow(
    chapter: AudiobookChapter,
    isCurrent: Boolean,
    onClick: () -> Unit
) {
    val colors = LocalKissaColors.current
    val typo = LocalKissaTypography.current

    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .kissaTactilePress(pressedScale = 0.98f)
                .clip(RoundedCornerShape(8.dp))
                .background(if (isCurrent) colors.primaryContainer.copy(alpha = 0.35f) else Color.Transparent)
                .clickable(onClick = onClick)
                .padding(horizontal = 6.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (isCurrent) {
                AnimatedEqualizerBars(
                    isPlaying = true,
                    color = colors.primary,
                    barCount = 3,
                    modifier = Modifier
                        .padding(end = 6.dp)
                        .size(width = 14.dp, height = 11.dp)
                )
            } else {
                Text(
                    text = (chapter.index + 1).toString().padStart(2, '0'),
                    style = typo.monoMicro,
                    color = colors.outline,
                    modifier = Modifier.width(28.dp)
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stylizeScriptText(chapter.title),
                    style = typo.ledgerTitle.copy(
                        fontWeight = if (isCurrent) FontWeight.SemiBold else FontWeight.Normal
                    ).forScript(chapter.title),
                    color = if (isCurrent) colors.primary else colors.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(Modifier.width(8.dp))
            Text(
                text = formatHoursMinutesSeconds(chapter.durationMs),
                style = typo.monoMicro,
                color = if (isCurrent) colors.primary else colors.onSurfaceVariant
            )
            Spacer(Modifier.width(6.dp))
            Icon(
                imageVector = if (isCurrent) Icons.Rounded.CheckCircle else Icons.Rounded.PlayArrow,
                contentDescription = "Play chapter",
                tint = if (isCurrent) colors.primary else colors.onSurfaceVariant,
                modifier = Modifier.size(18.dp)
            )
        }
        KissaLedgerDivider()
    }
}

fun formatHoursMinutes(ms: Long): String {
    val totalMin = (ms / 60_000L).coerceAtLeast(1L)
    val hrs = totalMin / 60L
    val mins = totalMin % 60L
    return if (hrs > 0L) "${hrs}h ${mins}m" else "${mins}m"
}

fun formatHoursMinutesSeconds(ms: Long): String {
    val totalSec = (ms / 1000L).coerceAtLeast(0L)
    val hrs = totalSec / 3600L
    val mins = (totalSec % 3600L) / 60L
    val secs = totalSec % 60L
    return if (hrs > 0L) {
        "$hrs:${mins.toString().padStart(2, '0')}:${secs.toString().padStart(2, '0')}"
    } else {
        "${mins.toString().padStart(2, '0')}:${secs.toString().padStart(2, '0')}"
    }
}
