package com.shabeki.player.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.BookmarkAdded
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Forward30
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.shabeki.player.data.db.BookBookmarkEntity
import com.shabeki.player.data.model.AudiobookChapter
import com.shabeki.player.data.model.BookItem
import com.shabeki.player.data.model.PlaybackSnapshot
import com.shabeki.player.data.model.SleepTimerOption
import com.shabeki.player.data.model.SourceType
import com.shabeki.player.data.model.VoiceClarityConfig
import com.shabeki.player.ui.components.AnimatedEqualizerBars
import com.shabeki.player.ui.components.ShabekiHardwareChip
import com.shabeki.player.ui.components.ShabekiLedgerDivider
import com.shabeki.player.ui.components.ShabekiOfflineActionButton
import com.shabeki.player.ui.components.ShabekiPlayPauseIcon
import com.shabeki.player.ui.components.RulerSeekbar
import com.shabeki.player.ui.components.shabekiBufferingAura
import com.shabeki.player.ui.components.shabekiTactilePress
import com.shabeki.player.ui.theme.LocalShabekiColors
import com.shabeki.player.ui.theme.LocalShabekiTypography
import com.shabeki.player.ui.theme.forScript
import com.shabeki.player.ui.theme.stylizeScriptText
import kotlinx.coroutines.flow.StateFlow
import kotlin.math.abs

private val DECK_SPEED_OPTIONS = listOf(0.85f, 1.0f, 1.25f, 1.5f, 2.0f)

@Composable
fun AudiobookDeckSheet(
    book: BookItem,
    playback: PlaybackSnapshot,
    positionMs: Long,
    audiobookSpeed: Float,
    sleepTimerOption: SleepTimerOption,
    sleepRemainingSec: Int?,
    isOffline: Boolean,
    isDownloading: Boolean,
    bookmarks: List<BookBookmarkEntity>,
    onTogglePlayPause: () -> Unit,
    onSeekToMs: (Long) -> Unit,
    onSeekRelativeMs: (Long) -> Unit,
    onSkipPreviousChapter: () -> Unit,
    onSkipNextChapter: () -> Unit,
    onSelectChapter: (Int) -> Unit,
    onSelectSpeed: (Float) -> Unit,
    onSelectSleepTimer: (SleepTimerOption) -> Unit,
    onToggleOffline: () -> Unit,
    onToggleBookmark: (Int, Int, String, String, Boolean) -> Unit,
    onJumpToBookmark: (Int, Long) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    positionMsFlow: StateFlow<Long>? = null,
    voiceClarityConfig: VoiceClarityConfig = VoiceClarityConfig(),
    isVoiceClarityAutoActive: Boolean = false,
    onToggleVoiceClarity: () -> Unit = {},
    onOpenAcoustics: (() -> Unit)? = null
) {
    val colors = LocalShabekiColors.current
    val typo = LocalShabekiTypography.current

    val currentTrack = playback.currentTrack
    val isThisAudiobookLoaded = currentTrack?.sourceType == SourceType.AUDIOBOOK &&
        currentTrack.catalogNumber == book.id

    val currentChapterIdx = remember(currentTrack?.id, book.chapters.size) {
        if (!isThisAudiobookLoaded) 0
        else currentTrack?.id?.substringAfterLast("_ch_", "")?.toIntOrNull()
            ?.coerceIn(0, (book.chapters.size - 1).coerceAtLeast(0))
            ?: 0
    }
    val currentChapter = book.chapters.getOrNull(currentChapterIdx)
    val safeDurationMs = playback.durationMs.takeIf { isThisAudiobookLoaded && it > 0L }
        ?: currentChapter?.durationMs
        ?: 300_000L
    val safePosMs = if (isThisAudiobookLoaded) positionMs.coerceIn(0L, safeDurationMs) else 0L

    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current
    val dismissThresholdPx = remember(density) { with(density) { 72.dp.toPx() } }
    var sheetPullY by remember { mutableFloatStateOf(0f) }
    val animatedPullY by animateFloatAsState(
        targetValue = sheetPullY,
        animationSpec = spring(dampingRatio = 0.85f, stiffness = 420f),
        label = "audiobookPullDown"
    )
    val isActivelyPlaying = isThisAudiobookLoaded && playback.isPlaying
    val isActivelyBuffering = isThisAudiobookLoaded && playback.isBuffering
    val playCorner by animateDpAsState(
        targetValue = when {
            isActivelyPlaying -> 20.dp
            isActivelyBuffering -> 26.dp
            else -> 32.dp
        },
        animationSpec = spring(dampingRatio = 0.78f, stiffness = 420f),
        label = "audiobookPlayCorner"
    )

    Column(
        modifier = modifier
            .fillMaxSize()
            .graphicsLayer { translationY = animatedPullY }
            .background(colors.surface)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        // Tactile handle bar + header zone (pull down to collapse)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .pointerInput(onClose) {
                    detectVerticalDragGestures(
                        onDragEnd = {
                            if (sheetPullY > dismissThresholdPx) {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                onClose()
                            }
                            sheetPullY = 0f
                        },
                        onDragCancel = { sheetPullY = 0f },
                        onVerticalDrag = { _, dragAmount ->
                            sheetPullY = (sheetPullY + dragAmount).coerceIn(0f, dismissThresholdPx * 2f)
                        }
                    )
                },
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier
                    .padding(top = 6.dp, bottom = 2.dp)
                    .width(36.dp)
                    .height(4.dp)
                    .clip(CircleShape)
                    .background(colors.outlineVariant.copy(alpha = 0.65f))
            )

            // Top header bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .shabekiTactilePress(pressedScale = 0.90f)
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(onClick = onClose),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.KeyboardArrowDown,
                        contentDescription = "Collapse audiobook deck",
                        tint = colors.onSurface,
                        modifier = Modifier.size(24.dp)
                    )
                }

                Column(
                    modifier = Modifier.weight(1f),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        if (isActivelyPlaying) {
                            AnimatedEqualizerBars(
                                isPlaying = true,
                                color = colors.primary,
                                barCount = 3,
                                modifier = Modifier.size(width = 12.dp, height = 10.dp)
                            )
                        }
                        Text(
                            text = if (book.chapters.isNotEmpty()) {
                                "Chapter ${currentChapterIdx + 1} of ${book.chapters.size}"
                            } else {
                                "Audiobook"
                            },
                            style = if (book.chapters.isNotEmpty()) typo.monoBold else typo.uiMicro,
                            color = colors.primary
                        )
                    }
                    AudiobookRemainingHeaderLabel(
                        book = book,
                        currentChapterIdx = currentChapterIdx,
                        isThisAudiobookLoaded = isThisAudiobookLoaded,
                        fallbackPosMs = safePosMs,
                        safeDurationMs = safeDurationMs,
                        positionMsFlow = positionMsFlow
                    )
                }

                if (currentChapter != null) {
                    AudiobookHeaderBookmarkButton(
                        currentChapter = currentChapter,
                        currentChapterIdx = currentChapterIdx,
                        isThisAudiobookLoaded = isThisAudiobookLoaded,
                        fallbackPosMs = safePosMs,
                        safeDurationMs = safeDurationMs,
                        positionMsFlow = positionMsFlow,
                        bookmarks = bookmarks,
                        onToggleBookmark = { chIdx, offsetSec, chTitle, excerpt, exists ->
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onToggleBookmark(chIdx, offsetSec, chTitle, excerpt, exists)
                        }
                    )
                }

                ShabekiOfflineActionButton(
                    isCachedOffline = isOffline,
                    isDownloadingOffline = isDownloading,
                    onClick = onToggleOffline
                )
            }
        }

        ShabekiLedgerDivider()

        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Folio artwork & metadata
            item {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .width(138.dp)
                            .height(198.dp)
                            .shadow(6.dp, RoundedCornerShape(10.dp))
                            .clip(RoundedCornerShape(10.dp))
                            .background(colors.surfaceContainer)
                            .border(1.dp, colors.outlineVariant.copy(alpha = 0.45f), RoundedCornerShape(10.dp))
                    ) {
                        BookCoverArtwork(book = book, modifier = Modifier.fillMaxSize())
                    }

                    Text(
                        text = stylizeScriptText(book.title, useSerif = true),
                        style = typo.trackHeadline.forScript(book.title, useSerif = true),
                        color = colors.onSurface,
                        textAlign = TextAlign.Center,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = stylizeScriptText(book.author),
                        style = typo.bodyMedium.forScript(book.author),
                        color = colors.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (book.narrator.isNotBlank()) {
                        val narratorLine = "Read by ${book.narrator}"
                        Text(
                            text = stylizeScriptText(narratorLine),
                            style = typo.body.copy(fontSize = 12.sp, fontStyle = FontStyle.Italic).forScript(narratorLine),
                            color = colors.secondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (currentChapter != null) {
                        AnimatedContent(
                            targetState = currentChapter.title,
                            transitionSpec = { fadeIn(tween(200)) togetherWith fadeOut(tween(140)) },
                            label = "audiobookChapterLabel"
                        ) { chTitle ->
                            Text(
                                text = stylizeScriptText(chTitle),
                                style = typo.uiMicro.forScript(chTitle),
                                color = colors.primary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            // Ruler seekbar
            item {
                RulerSeekbar(
                    positionMs = safePosMs,
                    durationMs = safeDurationMs,
                    onSeekToMs = onSeekToMs,
                    positionMsFlow = if (isThisAudiobookLoaded) positionMsFlow else null,
                    isLiveStream = false,
                    progressLabel = "Chapter"
                )
            }

            // Transport controls: Prev | -15s | Play/Pause | +30s | Next
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .shabekiTactilePress(pressedScale = 0.90f)
                            .clip(CircleShape)
                            .clickable(onClick = onSkipPreviousChapter),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.SkipPrevious,
                            contentDescription = "Previous chapter",
                            tint = colors.onSurfaceVariant,
                            modifier = Modifier.size(26.dp)
                        )
                    }

                    // -15s button
                    Column(
                        modifier = Modifier
                            .shabekiTactilePress(pressedScale = 0.93f)
                            .clip(RoundedCornerShape(10.dp))
                            .background(colors.surfaceContainer)
                            .clickable {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onSeekRelativeMs(-15_000L)
                            }
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Replay,
                            contentDescription = "Rewind 15 seconds",
                            tint = colors.onSurface,
                            modifier = Modifier.size(20.dp)
                        )
                        Text("-15s", style = typo.monoMicro, color = colors.onSurfaceVariant)
                    }

                    // Main Play/Pause
                    Box(
                        modifier = Modifier
                            .size(64.dp)
                            .shabekiTactilePress(pressedScale = 0.92f)
                            .shabekiBufferingAura(
                                isBuffering = isActivelyBuffering,
                                color = colors.primary,
                                cornerRadius = playCorner
                            )
                            .shadow(4.dp, RoundedCornerShape(playCorner))
                            .clip(RoundedCornerShape(playCorner))
                            .background(colors.primary)
                            .clickable {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                onTogglePlayPause()
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        ShabekiPlayPauseIcon(
                            isPlaying = isActivelyPlaying,
                            isBuffering = isActivelyBuffering,
                            tint = colors.onPrimary,
                            size = 32.dp,
                            labelPrefix = "audiobookPlayMorph"
                        )
                    }

                    // +30s button
                    Column(
                        modifier = Modifier
                            .shabekiTactilePress(pressedScale = 0.93f)
                            .clip(RoundedCornerShape(10.dp))
                            .background(colors.surfaceContainer)
                            .clickable {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onSeekRelativeMs(30_000L)
                            }
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Forward30,
                            contentDescription = "Forward 30 seconds",
                            tint = colors.onSurface,
                            modifier = Modifier.size(20.dp)
                        )
                        Text("+30s", style = typo.monoMicro, color = colors.onSurfaceVariant)
                    }

                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .shabekiTactilePress(pressedScale = 0.90f)
                            .clip(CircleShape)
                            .clickable(onClick = onSkipNextChapter),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.SkipNext,
                            contentDescription = "Next chapter",
                            tint = colors.onSurfaceVariant,
                            modifier = Modifier.size(26.dp)
                        )
                    }
                }
            }

            // Speed & Sleep controls card
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(colors.surfaceContainerLow)
                        .border(1.dp, colors.outlineVariant.copy(alpha = 0.4f), RoundedCornerShape(12.dp))
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Speed", style = typo.uiMicro, color = colors.outline)
                        Text("${audiobookSpeed}×", style = typo.monoBold, color = colors.primary)
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        DECK_SPEED_OPTIONS.forEach { sp ->
                            val selected = abs(audiobookSpeed - sp) < 0.03f
                            val chipBg by animateColorAsState(
                                targetValue = if (selected) colors.primary else colors.surfaceContainer,
                                animationSpec = tween(180),
                                label = "abSpeedBg"
                            )
                            val chipFg by animateColorAsState(
                                targetValue = if (selected) colors.onPrimary else colors.onSurfaceVariant,
                                animationSpec = tween(180),
                                label = "abSpeedFg"
                            )
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .shabekiTactilePress(pressedScale = 0.94f)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(chipBg)
                                    .clickable { onSelectSpeed(sp) }
                                    .padding(vertical = 7.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "${sp}×",
                                    style = typo.monoMicro.copy(fontWeight = FontWeight.Bold),
                                    color = chipFg
                                )
                            }
                        }
                    }

                    ShabekiLedgerDivider()

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Sleep timer", style = typo.uiMicro, color = colors.outline)
                        val timerStatus = when {
                            sleepRemainingSec != null && sleepRemainingSec > 0 ->
                                "${sleepRemainingSec / 60}:${(sleepRemainingSec % 60).toString().padStart(2, '0')}"
                            sleepTimerOption == SleepTimerOption.END_OF_TRACK -> "Chapter end"
                            else -> sleepTimerOption.label
                        }
                        Text(timerStatus, style = typo.monoMicro, color = colors.primary)
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        SleepTimerOption.entries.forEach { opt ->
                            val selected = opt == sleepTimerOption
                            val label = if (opt == SleepTimerOption.END_OF_TRACK) "Ch. end" else opt.label
                            val chipBg by animateColorAsState(
                                targetValue = if (selected) colors.primary else colors.surfaceContainer,
                                animationSpec = tween(180),
                                label = "abSleepBg"
                            )
                            val chipFg by animateColorAsState(
                                targetValue = if (selected) colors.onPrimary else colors.onSurfaceVariant,
                                animationSpec = tween(180),
                                label = "abSleepFg"
                            )
                            Box(
                                modifier = Modifier
                                    .shabekiTactilePress(pressedScale = 0.94f)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(chipBg)
                                    .clickable { onSelectSleepTimer(opt) }
                                    .padding(horizontal = 10.dp, vertical = 6.dp)
                            ) {
                                Text(
                                    text = label,
                                    style = typo.uiMicro,
                                    color = chipFg
                                )
                            }
                        }
                    }

                    ShabekiLedgerDivider()

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                            Text("Voice clarity", style = typo.bodyMedium.copy(fontSize = 13.sp, fontWeight = FontWeight.SemiBold), color = colors.outline)
                            Text(
                                text = when {
                                    isVoiceClarityAutoActive && !voiceClarityConfig.enabled -> "On for this audiobook"
                                    voiceClarityConfig.enabled -> "On"
                                    else -> "Off"
                                },
                                style = typo.body.copy(fontSize = 11.5.sp),
                                color = if (voiceClarityConfig.enabled || isVoiceClarityAutoActive) colors.primary else colors.onSurfaceVariant
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            val clarityActive = voiceClarityConfig.enabled || isVoiceClarityAutoActive
                            ShabekiHardwareChip(
                                label = if (isVoiceClarityAutoActive && !voiceClarityConfig.enabled) "Auto" else if (clarityActive) "On" else "Off",
                                active = clarityActive,
                                onClick = onToggleVoiceClarity
                            )
                            if (onOpenAcoustics != null) {
                                ShabekiHardwareChip(
                                    label = "Sound",
                                    active = false,
                                    onClick = onOpenAcoustics
                                )
                            }
                        }
                    }
                }
            }

            if (bookmarks.isNotEmpty()) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("Bookmarks", style = typo.bodyMedium.copy(fontSize = 12.sp, fontWeight = FontWeight.SemiBold), color = colors.primary)
                        bookmarks.forEach { bm ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(colors.surfaceContainerLow)
                                    .clickable { onJumpToBookmark(bm.chapterIndex, bm.scrollOffset.toLong() * 1000L) }
                                    .padding(horizontal = 12.dp, vertical = 9.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Ch. ${bm.chapterIndex + 1}, ${bm.excerpt}",
                                        style = typo.monoMicro,
                                        color = colors.primary
                                    )
                                    Text(
                                        text = stylizeScriptText(bm.chapterTitle),
                                        style = typo.body.forScript(bm.chapterTitle),
                                        color = colors.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Icon(
                                    imageVector = Icons.Rounded.DeleteOutline,
                                    contentDescription = "Remove bookmark",
                                    tint = colors.outline,
                                    modifier = Modifier
                                        .size(18.dp)
                                        .clickable {
                                            onToggleBookmark(bm.chapterIndex, bm.scrollOffset, bm.chapterTitle, bm.excerpt, true)
                                        }
                                )
                            }
                        }
                    }
                }
            }

            if (book.chapters.isNotEmpty()) {
                item {
                    ShabekiLedgerDivider()
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = "CHAPTERS (${book.chapters.size})",
                        style = typo.uiMicro,
                        color = colors.primary
                    )
                }
                items(book.chapters, key = { "deck_ch_${it.index}" }) { chapter ->
                    AudiobookChapterRow(
                        chapter = chapter,
                        isCurrent = chapter.index == currentChapterIdx,
                        onClick = { onSelectChapter(chapter.index) }
                    )
                }
            }
        }
    }
}

@Composable
private fun AudiobookRemainingHeaderLabel(
    book: BookItem,
    currentChapterIdx: Int,
    isThisAudiobookLoaded: Boolean,
    fallbackPosMs: Long,
    safeDurationMs: Long,
    positionMsFlow: StateFlow<Long>?
) {
    val colors = LocalShabekiColors.current
    val typo = LocalShabekiTypography.current
    val livePosMs = if (isThisAudiobookLoaded && positionMsFlow != null) {
        positionMsFlow.collectAsStateWithLifecycle().value.coerceIn(0L, safeDurationMs)
    } else {
        fallbackPosMs
    }
    val remainingTotalMs = remember(book.chapters, currentChapterIdx, livePosMs, safeDurationMs) {
        if (book.chapters.isEmpty()) 0L
        else {
            val currentLeft = (safeDurationMs - livePosMs).coerceAtLeast(0L)
            val laterMs = book.chapters.drop(currentChapterIdx + 1).sumOf { it.durationMs }
            currentLeft + laterMs
        }
    }
    if (remainingTotalMs > 0L) {
        Text(
            text = "${formatHoursMinutes(remainingTotalMs)} LEFT",
            style = typo.monoMicro,
            color = colors.onSurfaceVariant
        )
    }
}

@Composable
private fun AudiobookHeaderBookmarkButton(
    currentChapter: AudiobookChapter,
    currentChapterIdx: Int,
    isThisAudiobookLoaded: Boolean,
    fallbackPosMs: Long,
    safeDurationMs: Long,
    positionMsFlow: StateFlow<Long>?,
    bookmarks: List<BookBookmarkEntity>,
    onToggleBookmark: (Int, Int, String, String, Boolean) -> Unit
) {
    val colors = LocalShabekiColors.current
    val livePosMs = if (isThisAudiobookLoaded && positionMsFlow != null) {
        positionMsFlow.collectAsStateWithLifecycle().value.coerceIn(0L, safeDurationMs)
    } else {
        fallbackPosMs
    }
    val currentSec = (livePosMs / 1000L).toInt()
    val matchingBookmark = remember(bookmarks, currentChapterIdx, currentSec) {
        bookmarks.firstOrNull { it.chapterIndex == currentChapterIdx && abs(it.scrollOffset - currentSec) <= 5 }
    }
    Box(
        modifier = Modifier
            .size(40.dp)
            .shabekiTactilePress(pressedScale = 0.90f)
            .clip(RoundedCornerShape(8.dp))
            .clickable {
                onToggleBookmark(
                    currentChapterIdx,
                    matchingBookmark?.scrollOffset ?: currentSec,
                    currentChapter.title,
                    "At ${formatHoursMinutesSeconds(livePosMs)}",
                    matchingBookmark != null
                )
            },
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = if (matchingBookmark != null) Icons.Rounded.BookmarkAdded else Icons.Rounded.BookmarkAdd,
            contentDescription = "Bookmark timestamp",
            tint = if (matchingBookmark != null) colors.primary else colors.onSurfaceVariant,
            modifier = Modifier.size(19.dp)
        )
    }
}
