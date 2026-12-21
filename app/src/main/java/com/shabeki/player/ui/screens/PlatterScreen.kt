package com.shabeki.player.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.shabeki.player.data.model.AlbumBackdropPalette
import com.shabeki.player.data.model.LyricLine
import com.shabeki.player.data.model.PlaybackSnapshot
import com.shabeki.player.data.model.PlatterDeckMode
import com.shabeki.player.data.model.SleepTimerOption
import com.shabeki.player.data.model.SourceType
import com.shabeki.player.data.model.Track
import com.shabeki.player.ui.components.AnimatedHeartIcon
import com.shabeki.player.ui.components.PaperMenu
import com.shabeki.player.ui.components.ShabekiIcons
import com.shabeki.player.ui.components.ShabekiPlayPauseIcon
import com.shabeki.player.ui.components.ThreadSeekbar
import com.shabeki.player.ui.components.nowPlayingBackdrop
import com.shabeki.player.ui.components.nowPlayingReveal
import com.shabeki.player.ui.components.TurntableDeck
import com.shabeki.player.ui.components.shabekiBufferingAura
import com.shabeki.player.ui.theme.LocalShabekiColors
import com.shabeki.player.ui.theme.KissaNightColors
import com.shabeki.player.ui.theme.withAlbumInk
import com.shabeki.player.ui.theme.LocalShabekiTypography
import com.shabeki.player.ui.theme.forScript
import com.shabeki.player.ui.theme.stylizeScriptText
import kotlinx.coroutines.flow.StateFlow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import com.shabeki.player.ui.components.LocalPartColors
import com.shabeki.player.ui.components.ObiBand
import com.shabeki.player.ui.components.ShabekiHeaderIconButton
import com.shabeki.player.ui.components.ShabekiKey
import com.shabeki.player.ui.components.currentPartColors
import com.shabeki.player.ui.components.keyBed
import com.shabeki.player.ui.components.lampPool
import com.shabeki.player.ui.components.partColorsFor
import com.shabeki.player.ui.theme.NewsreaderFamily
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.draw.shadow
import com.shabeki.player.ui.components.LocalNowPlayingSheet
import com.shabeki.player.ui.components.PilotLamp
import com.shabeki.player.ui.components.nowPlayingObiTarget
import com.shabeki.player.ui.components.nowPlayingSheetDrag
import com.shabeki.player.ui.components.smoothStep

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlatterScreen(
    playback: PlaybackSnapshot,
    deckMode: PlatterDeckMode,
    lyrics: List<LyricLine>,
    lyricOffsetMs: Long,
    speedMultiplier: Float,
    isDarkSurface: Boolean,
    statusBanner: String?,
    resolveCoverResId: (String?) -> Int,
    onToggleSurface: () -> Unit,
    onToggleDeckMode: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onSeekToMs: (Long) -> Unit,
    onSkipPrevious: () -> Unit,
    onSkipNext: () -> Unit,
    onToggleShuffle: () -> Unit,
    onToggleRepeatOne: () -> Unit,
    onOpenCrates: () -> Unit,
    onOpenAcoustics: () -> Unit,
    onOpenLinerNotes: () -> Unit,
    onDismissBanner: () -> Unit,
    modifier: Modifier = Modifier,
    onClosePlatter: (() -> Unit)? = null,
    positionMsFlow: StateFlow<Long>? = null,
    isFavorite: Boolean = false,
    isCachedOffline: Boolean = false,
    isDownloadingOffline: Boolean = false,
    sleepTimerOption: SleepTimerOption = SleepTimerOption.OFF,
    sleepRemainingSec: Int? = null,
    onSetSleepTimer: (SleepTimerOption) -> Unit = {},
    onSetPlaybackSpeed: (Float) -> Unit = {},
    onOpenLyrics: () -> Unit = onOpenLinerNotes,
    onOpenQueue: () -> Unit = onOpenLinerNotes,
    onToggleFavorite: () -> Unit = {},
    onAddToPlaylist: () -> Unit = {},
    onToggleOffline: (() -> Unit)? = null,
    onShareTrackCard: (() -> Unit)? = null,
    onStartRadio: (() -> Unit)? = null,
    onNotRecommended: (() -> Unit)? = null,
    albumSeedColor: Color? = null,
    onSelectDeckMode: (PlatterDeckMode) -> Unit = { onToggleDeckMode() },
    albumBackdropPalette: AlbumBackdropPalette? = null,
    lyricsSynced: Boolean = true,
    isLoadingLyrics: Boolean = false,
    lyricsSourceLabel: String = "",
    romanizationEnabled: Boolean = true,
    smoothMotion: Boolean = true,
    onToggleRomanization: ((Boolean) -> Unit)? = null,
    onRefreshLyrics: () -> Unit = onOpenLyrics,
    surround3DActive: Boolean = false,
    onToggleSurround3D: (() -> Unit)? = null,
    onOpenArtist: ((artistName: String, artistBrowseId: String?) -> Unit)? = null,
    onOpenAlbum: ((Track) -> Unit)? = null
) {
    val colors = LocalShabekiColors.current
    val typo = LocalShabekiTypography.current
    val track = playback.currentTrack
    val safeDuration = playback.durationMs.coerceAtLeast(track?.durationMs ?: 1L).coerceAtLeast(1L)
    val fallbackFraction = (playback.positionMs.toFloat() / safeDuration.toFloat()).coerceIn(0f, 1f)
    var showSleepSheet by remember { mutableStateOf(false) }
    var showSpeedSheet by remember { mutableStateOf(false) }
    val nowPlayingSheet = LocalNowPlayingSheet.current

    val haptic = LocalHapticFeedback.current
    val ambientGlow by animateFloatAsState(
        targetValue = if (playback.isPlaying) 1f else 0.45f,
        animationSpec = tween(500),
        label = "platterAmbientGlow"
    )
    val animatedSeedColor by animateColorAsState(
        targetValue = albumSeedColor ?: colors.lamp,
        animationSpec = tween(480),
        label = "platterSeedTint"
    )
    // The deck is part of the room, a plain surface. The record's colour reaches it only as light
    // falling round the sleeve at night, dimmer while paused. Both are read while drawing.
    val backdropBrush = remember(colors.surface) { SolidColor(colors.surface) }
    val roomIsDark = colors.isDark
    val albumLight: () -> Color = {
        if (roomIsDark) {
            // The light comes up late in the rise, once the jacket is nearly on its stand.
            val rise = nowPlayingSheet?.let { smoothStep(0.35f, 1f, it.progress) } ?: 1f
            animatedSeedColor.copy(alpha = 0.34f * ambientGlow * rise)
        } else {
            Color.Transparent
        }
    }

    // The drawer under the transport, with its tray of sound, timer and queue keys.
    var drawerOpen by remember { mutableStateOf(false) }
    val drawerOpenness = remember { Animatable(0f) }
    LaunchedEffect(drawerOpen) {
        drawerOpenness.animateTo(
            targetValue = if (drawerOpen) 1f else 0f,
            animationSpec = when {
                !smoothMotion -> tween(110)
                drawerOpen -> tween(420, easing = DeckEase)
                // Closing gets out of the way quickly: a short, plain return of the keys.
                else -> tween(200, easing = DeckEase)
            }
        )
    }
    val drawerShown by remember { derivedStateOf { drawerOpen || drawerOpenness.value > 0.001f } }
    BackHandler(enabled = drawerOpen) { drawerOpen = false }
    // It shuts as soon as the sheet starts to close, or the deck changes view.
    LaunchedEffect(nowPlayingSheet) {
        val sheet = nowPlayingSheet ?: return@LaunchedEffect
        snapshotFlow { sheet.progress < 0.98f }.collect { closing -> if (closing) drawerOpen = false }
    }
    LaunchedEffect(deckMode) { drawerOpen = false }

    val sleepOn = sleepTimerOption != SleepTimerOption.OFF
    val speedOn = kotlin.math.abs(speedMultiplier - 1.0f) > 0.02f
    val sleepMinutes = sleepRemainingSec?.takeIf { it > 0 }?.let { (it + 59) / 60 }
    val drawerKeys = listOfNotNull(
        DeckDrawerKey("Sound", ShabekiIcons.Tune, "Open Sound", lamp = null) {
            drawerOpen = false
            onOpenAcoustics()
        },
        onToggleSurround3D?.let { toggle ->
            DeckDrawerKey(
                legend = "3D",
                icon = ShabekiIcons.SurroundSound,
                contentDescription = if (surround3DActive) "Turn off 3D surround" else "Turn on 3D surround",
                lamp = surround3DActive,
                onClick = toggle
            )
        },
        DeckDrawerKey(
            legend = sleepMinutes?.let { "$it min" } ?: "Sleep",
            icon = ShabekiIcons.Bedtime,
            contentDescription = "Sleep timer",
            lamp = sleepOn
        ) { showSleepSheet = true },
        DeckDrawerKey(
            legend = if (speedOn) "${formatSpeed(speedMultiplier)}×" else "Speed",
            icon = ShabekiIcons.Speed,
            contentDescription = "Playback speed",
            lamp = speedOn
        ) { showSpeedSheet = true },
        DeckDrawerKey("Queue", ShabekiIcons.QueueMusic, "Open queue", lamp = null) {
            drawerOpen = false
            onOpenQueue()
        }
    )
    val surroundOn = surround3DActive && onToggleSurround3D != null
    val drawerLit = sleepOn || speedOn || surroundOn
    val drawerStatus = when {
        sleepMinutes != null -> "Sleep in $sleepMinutes min"
        sleepOn -> "Sleep at the end of this track"
        speedOn -> "Playing at ${formatSpeed(speedMultiplier)}×"
        surroundOn -> "3D surround on"
        else -> null
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .clickable(enabled = false, onClick = {})
    ) {
        AnimatedContent(
            targetState = deckMode == PlatterDeckMode.LYRICS,
            transitionSpec = {
                if (smoothMotion) {
                    fadeIn(tween(240)) togetherWith fadeOut(tween(180))
                } else {
                    fadeIn(tween(100)) togetherWith fadeOut(tween(90))
                }
            },
            label = "platterDeckSurfaceSwitch",
            modifier = Modifier.fillMaxSize()
        ) { isLyricsDeck ->
            if (isLyricsDeck) {
                // The record's lyric card, drawn out from under its obi.
                // The lyric stage plays with the lights down: the listening room's night palette, inked by
                // the record, at any hour.
                val stageColors = remember(albumSeedColor) { KissaNightColors.withAlbumInk(albumSeedColor) }
                CompositionLocalProvider(LocalShabekiColors provides stageColors) {
                    LyricCardDeck(
                        playback = playback,
                        deckMode = deckMode,
                        lyrics = lyrics,
                        lyricOffsetMs = lyricOffsetMs,
                        lyricsSynced = lyricsSynced,
                        isLoadingLyrics = isLoadingLyrics,
                        lyricsSourceLabel = lyricsSourceLabel,
                        romanizationEnabled = romanizationEnabled,
                        smoothMotion = smoothMotion,
                        isFavorite = isFavorite,
                        speedMultiplier = speedMultiplier,
                        statusBanner = statusBanner,
                        positionMsFlow = positionMsFlow,
                        resolveCoverResId = resolveCoverResId,
                        onSelectDeckMode = onSelectDeckMode,
                        onClosePlatter = onClosePlatter,
                        onTogglePlayPause = onTogglePlayPause,
                        onSkipPrevious = onSkipPrevious,
                        onSkipNext = onSkipNext,
                        onSeekToMs = onSeekToMs,
                        onToggleFavorite = onToggleFavorite,
                        onRefreshLyrics = onRefreshLyrics,
                        onOpenFullLyrics = onOpenLyrics,
                        onToggleRomanization = onToggleRomanization,
                        onDismissBanner = onDismissBanner
                    )
                }
            } else {
                // The deck fits the screen: the cover or the disc takes whatever height the fixed rows
                // leave it. Pulling down anywhere on the deck drags the whole sheet.
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        // One opaque fill, rounded at the top while the sheet is still rising.
                        .nowPlayingBackdrop(backdropBrush)
                        .nowPlayingSheetDrag()
                        .statusBarsPadding()
                        .navigationBarsPadding()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(start = 24.dp, end = 24.dp, top = 4.dp, bottom = 10.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        // Everything above the transport. While the drawer is out it dims, and a touch on
                        // it closes the drawer.
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                                .deckDrawerScrim(
                                    active = drawerOpen,
                                    openness = { drawerOpenness.value },
                                    dimColor = colors.surface,
                                    onDismiss = { drawerOpen = false }
                                ),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(56.dp)
                                    .nowPlayingReveal(start = 0.30f, end = 0.72f, rise = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                if (onClosePlatter != null) {
                                    ShabekiHeaderIconButton(
                                        icon = ShabekiIcons.KeyboardArrowDown,
                                        contentDescription = "Collapse Now Playing",
                                        onClick = onClosePlatter,
                                        tint = colors.onSurface
                                    )
                                } else {
                                    Spacer(modifier = Modifier.size(44.dp))
                                }
                                PlatterDeckModePill(
                                    deckMode = deckMode,
                                    onSelectMode = onSelectDeckMode
                                )
                            }

                            // The cover or the disc, in a pool of the record's light.
                            BoxWithConstraints(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxWidth()
                                    .padding(top = 6.dp, bottom = 16.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                val discSide = minOf(maxWidth, maxHeight, 352.dp)
                                val jacketCap = maxHeight - SleeveDeckRailAllowance
                                AnimatedContent(
                                    targetState = deckMode,
                                    modifier = Modifier.lampPool(color = albumLight, radius = 230.dp),
                                    contentAlignment = Alignment.Center,
                                    transitionSpec = {
                                        (scaleIn(
                                            initialScale = 0.94f,
                                            animationSpec = spring(dampingRatio = 0.84f, stiffness = 400f)
                                        ) + fadeIn(tween(240))) togetherWith
                                            (scaleOut(targetScale = 0.96f, animationSpec = tween(160)) + fadeOut(tween(160)))
                                    },
                                    label = "deckMode"
                                ) { mode ->
                                    when (mode) {
                                        PlatterDeckMode.TURNTABLE -> TurntableDeck(
                                            track = track,
                                            isPlaying = playback.isPlaying,
                                            progressFraction = fallbackFraction,
                                            positionMsFlow = positionMsFlow,
                                            durationMs = safeDuration,
                                            speedMultiplier = speedMultiplier,
                                            resolveCoverResId = resolveCoverResId,
                                            onTogglePlayPause = onTogglePlayPause,
                                            onScrubDeltaFraction = { deltaFrac ->
                                                val curPos = positionMsFlow?.value ?: playback.positionMs
                                                val targetMs = (curPos + (deltaFrac * safeDuration).toLong())
                                                    .coerceIn(0L, safeDuration)
                                                onSeekToMs(targetMs)
                                            },
                                            albumSeedColor = albumSeedColor,
                                            modifier = Modifier.size(discSide)
                                        )

                                        PlatterDeckMode.SLEEVE, PlatterDeckMode.LYRICS -> MonolithSleeveDeck(
                                            track = track,
                                            resolveCoverResId = resolveCoverResId,
                                            isPlaying = playback.isPlaying,
                                            onSkipPrevious = onSkipPrevious,
                                            onSkipNext = onSkipNext,
                                            queue = playback.queue,
                                            albumSeedColor = albumSeedColor,
                                            onOpenQueue = onOpenQueue,
                                            maxJacketSize = jacketCap
                                        )
                                    }
                                }
                            }

                            // The record's obi, printed in its ink, carries the title. As the sheet opens
                            // the mini player's band flies up to become it, and the title prints on last.
                            val obiInk = animateColorAsState(colors.obiInk, tween(480), label = "platterObiInk")
                            ObiBand(
                                ink = { obiInk.value },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(84.dp)
                                    .nowPlayingObiTarget(),
                                contentPadding = PaddingValues(start = 20.dp, end = 4.dp),
                                contentModifier = Modifier.nowPlayingReveal(start = 0.84f, end = 1f, rise = 6.dp)
                            ) {
                                AnimatedContent(
                                    targetState = track,
                                    contentKey = { it?.id ?: "" },
                                    modifier = Modifier.weight(1f),
                                    transitionSpec = {
                                        (slideInVertically(tween(220)) { it / 5 } + fadeIn(tween(220))) togetherWith
                                            (slideOutVertically(tween(150)) { -it / 6 } + fadeOut(tween(150)))
                                    },
                                    label = "platterMetadataTransition"
                                ) { renderedTrack ->
                                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        val trackTitle = renderedTrack?.title ?: "Nothing playing"
                                        Text(
                                            text = stylizeScriptText(trackTitle, useSerif = true),
                                            style = typo.trackHeadline.copy(
                                                fontFamily = NewsreaderFamily,
                                                fontSize = 28.sp,
                                                lineHeight = 32.sp,
                                                fontStyle = FontStyle.Italic,
                                                fontWeight = FontWeight.Normal
                                            ).forScript(trackTitle, useSerif = true),
                                            color = colors.onObi,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        val artistLine = if (renderedTrack != null) {
                                            listOfNotNull(
                                                renderedTrack.artist.takeIf { it.isNotBlank() },
                                                renderedTrack.album.takeIf { it.isNotBlank() && it != renderedTrack.artist }
                                            ).joinToString(" · ")
                                        } else {
                                            "Shabeki"
                                        }
                                        val fullArtistLine = artistLine + if (playback.isBuffering && renderedTrack?.sourceType != SourceType.LOCAL) ", buffering" else ""
                                        val canViewArtist = renderedTrack != null &&
                                            onOpenArtist != null &&
                                            renderedTrack.artist.isNotBlank() &&
                                            renderedTrack.sourceType != SourceType.AUDIOBOOK
                                        val canViewAlbum = renderedTrack != null &&
                                            onOpenAlbum != null &&
                                            renderedTrack.album.isNotBlank() &&
                                            renderedTrack.album != renderedTrack.artist &&
                                            renderedTrack.sourceType != SourceType.AUDIOBOOK
                                        var showTrackJumpMenu by remember(renderedTrack?.id) { mutableStateOf(false) }
                                        Box {
                                            Text(
                                                text = stylizeScriptText(fullArtistLine),
                                                style = typo.body.copy(
                                                    fontSize = 14.sp,
                                                    lineHeight = 18.sp,
                                                    fontWeight = FontWeight.Medium
                                                ).forScript(fullArtistLine),
                                                color = colors.onObi,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = if (canViewArtist || canViewAlbum) {
                                                    Modifier.clickable(
                                                        interactionSource = null,
                                                        indication = null,
                                                        role = Role.Button,
                                                        onClickLabel = "Artist and album options"
                                                    ) { showTrackJumpMenu = true }
                                                } else {
                                                    Modifier
                                                }
                                            )
                                            PaperMenu(
                                                expanded = showTrackJumpMenu && (canViewArtist || canViewAlbum),
                                                onDismissRequest = { showTrackJumpMenu = false }
                                            ) {
                                                if (canViewArtist && renderedTrack != null) {
                                                    DropdownMenuItem(
                                                        text = {
                                                            Text(
                                                                text = "View artist",
                                                                style = typo.body,
                                                                color = colors.onSurface
                                                            )
                                                        },
                                                        onClick = {
                                                            showTrackJumpMenu = false
                                                            onOpenArtist?.invoke(renderedTrack.artist, renderedTrack.artistBrowseId)
                                                        }
                                                    )
                                                }
                                                if (canViewAlbum && renderedTrack != null) {
                                                    DropdownMenuItem(
                                                        text = {
                                                            Text(
                                                                text = "View album",
                                                                style = typo.body,
                                                                color = colors.onSurface
                                                            )
                                                        },
                                                        onClick = {
                                                            showTrackJumpMenu = false
                                                            onOpenAlbum?.invoke(renderedTrack)
                                                        }
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                                if (track != null) {
                                    Box(
                                        modifier = Modifier
                                            .size(44.dp)
                                            .clickable(
                                                interactionSource = null,
                                                indication = null,
                                                role = Role.Button,
                                                onClickLabel = if (isFavorite) "Remove favorite" else "Favorite",
                                                onClick = {
                                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                    onToggleFavorite()
                                                }
                                            ),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        AnimatedHeartIcon(
                                            isFavorite = isFavorite,
                                            activeTint = colors.onObi,
                                            inactiveTint = colors.onObiMuted,
                                            size = 22.dp
                                        )
                                    }
                                    if (onStartRadio != null || onNotRecommended != null) {
                                        com.shabeki.player.ui.components.ShabekiTrackOverflowMenu(
                                            isFavorite = isFavorite,
                                            onToggleFavorite = onToggleFavorite,
                                            onAddToPlaylist = onAddToPlaylist,
                                            onShareCard = onShareTrackCard,
                                            offlineActionLabel = if (onToggleOffline != null) {
                                                when {
                                                    isDownloadingOffline -> "Stop download"
                                                    isCachedOffline -> "Remove offline file"
                                                    else -> "Download offline"
                                                }
                                            } else null,
                                            onToggleOffline = onToggleOffline,
                                            onStartRadio = if (!track.isLiveStream && track.sourceType != SourceType.AUDIOBOOK) onStartRadio else null,
                                            onNotRecommended = if (track.sourceType != SourceType.AUDIOBOOK) onNotRecommended else null,
                                            iconTint = colors.onObi
                                        )
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.height(18.dp))

                            // Taut Thread seekbar + unified centre track/source metadata
                            val centerMetaText = remember(track?.id, playback.queue, track?.isLiveStream, track?.sourceType) {
                                if (track == null) {
                                    null
                                } else {
                                    val queueIdx = playback.queue.indexOfFirst { it.id == track.id }
                                    val posPart = if (playback.queue.size > 1 && queueIdx >= 0) {
                                        "${queueIdx + 1} OF ${playback.queue.size}"
                                    } else {
                                        null
                                    }
                                    val srcPart = if (track.isLiveStream) "LIVE" else track.sourceType.badge.uppercase()
                                    listOfNotNull(posPart, srcPart).joinToString(" · ")
                                }
                            }
                            ThreadSeekbar(
                                modifier = Modifier.nowPlayingReveal(start = 0.35f, end = 0.84f),
                                positionMs = playback.positionMs,
                                durationMs = safeDuration,
                                onSeekToMs = onSeekToMs,
                                positionMsFlow = positionMsFlow,
                                isLiveStream = track?.isLiveStream == true,
                                centerMetaText = centerMetaText,
                                isPlaying = playback.isPlaying,
                                isBuffering = playback.isBuffering,
                                playbackSpeed = speedMultiplier,
                                trackKey = track?.id
                            )
                        }

                        Spacer(modifier = Modifier.height(18.dp))

                        // The transport: five ivory keys set in a bed, their names printed above them. Play
                        // stays down while the record plays; shuffle and repeat stay down, lamps lit, while
                        // they are on. While the drawer is out its tray takes the transport's place.
                        val repeatActive = playback.repeatOne || playback.repeatMode != 0
                        val deckParts = currentPartColors()
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .nowPlayingReveal(start = 0.43f, end = 0.92f)
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .deckDrawerRecede(covered = drawerOpen, openness = { drawerOpenness.value })
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(start = 7.dp, end = 7.dp, bottom = 6.dp)
                                        .clearAndSetSemantics { },
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    TransportLegend("Shuffle", Modifier.width(46.dp))
                                    TransportLegend("Previous", Modifier.width(60.dp))
                                    TransportLegend("Play", Modifier.weight(1f))
                                    TransportLegend("Next", Modifier.width(60.dp))
                                    TransportLegend("Repeat", Modifier.width(46.dp))
                                }
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .keyBed(deckParts, cornerRadius = 8.dp)
                                        .padding(start = 7.dp, end = 7.dp, top = 7.dp, bottom = 10.dp),
                                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    ShabekiKey(
                                        onClick = onToggleShuffle,
                                        modifier = Modifier.width(46.dp),
                                        latched = playback.shuffleEnabled,
                                        lamp = playback.shuffleEnabled,
                                        depth = TransportKeyDepth,
                                        minFaceHeight = TransportKeyFace,
                                        contentPadding = PaddingValues(0.dp)
                                    ) {
                                        Icon(
                                            imageVector = ShabekiIcons.Shuffle,
                                            contentDescription = if (playback.shuffleEnabled) "Disable shuffle" else "Enable shuffle",
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                    ShabekiKey(
                                        onClick = onSkipPrevious,
                                        modifier = Modifier.width(60.dp),
                                        depth = TransportKeyDepth,
                                        minFaceHeight = TransportKeyFace,
                                        contentPadding = PaddingValues(top = 6.dp)
                                    ) {
                                        Icon(
                                            imageVector = ShabekiIcons.SkipPrevious,
                                            contentDescription = "Previous track",
                                            modifier = Modifier.size(22.dp)
                                        )
                                    }
                                    ShabekiKey(
                                        onClick = onTogglePlayPause,
                                        modifier = Modifier
                                            .weight(1f)
                                            .shabekiBufferingAura(
                                                isBuffering = playback.isBuffering,
                                                color = colors.lamp,
                                                cornerRadius = 4.dp
                                            ),
                                        latched = playback.isPlaying || playback.isBuffering,
                                        lamp = playback.isPlaying,
                                        depth = TransportKeyDepth,
                                        minFaceHeight = TransportKeyFace,
                                        contentPadding = PaddingValues(0.dp),
                                        onClickLabel = when {
                                            playback.isPlaying -> "Pause"
                                            playback.isBuffering -> "Pause buffering"
                                            else -> "Play"
                                        }
                                    ) {
                                        ShabekiPlayPauseIcon(
                                            isPlaying = playback.isPlaying,
                                            isBuffering = playback.isBuffering,
                                            tint = LocalContentColor.current,
                                            size = 26.dp,
                                            labelPrefix = "platterPlayPauseMorph"
                                        )
                                    }
                                    ShabekiKey(
                                        onClick = onSkipNext,
                                        modifier = Modifier.width(60.dp),
                                        depth = TransportKeyDepth,
                                        minFaceHeight = TransportKeyFace,
                                        contentPadding = PaddingValues(top = 6.dp)
                                    ) {
                                        Icon(
                                            imageVector = ShabekiIcons.SkipNext,
                                            contentDescription = "Next track",
                                            modifier = Modifier.size(22.dp)
                                        )
                                    }
                                    ShabekiKey(
                                        onClick = onToggleRepeatOne,
                                        modifier = Modifier.width(46.dp),
                                        latched = repeatActive,
                                        lamp = repeatActive,
                                        depth = TransportKeyDepth,
                                        minFaceHeight = TransportKeyFace,
                                        contentPadding = PaddingValues(0.dp)
                                    ) {
                                        Icon(
                                            imageVector = if (playback.repeatOne || playback.repeatMode == 1) {
                                                ShabekiIcons.RepeatOne
                                            } else {
                                                ShabekiIcons.Repeat
                                            },
                                            contentDescription = "Cycle repeat mode",
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                }
                            }
                            if (drawerShown) {
                                DeckDrawerTray(
                                    keys = drawerKeys,
                                    openness = { drawerOpenness.value },
                                    modifier = Modifier.matchParentSize()
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(12.dp))

                        DeckDrawerFront(
                            open = drawerOpen,
                            anyLit = drawerLit,
                            status = drawerStatus,
                            openness = { drawerOpenness.value },
                            onToggle = { drawerOpen = !drawerOpen },
                            modifier = Modifier
                                .fillMaxWidth()
                                .nowPlayingReveal(start = 0.51f, end = 1f)
                        )
                    }

                    // A status note (a flip pause, an error) drops in over the deck under the header, so
                    // it never pushes the deck about.
                    PlatterStatusSlip(
                        message = playback.flipPauseMessage ?: statusBanner,
                        onDismiss = onDismissBanner,
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .padding(start = 24.dp, end = 24.dp, top = 62.dp)
                    )
                }
            }
        }
    }


    if (showSleepSheet) {
        PlatterSleepTimerSheet(
            sleepTimerOption = sleepTimerOption,
            onSetSleepTimer = onSetSleepTimer,
            onDismiss = { showSleepSheet = false }
        )
    }

    if (showSpeedSheet) {
        PlatterSpeedTrackSheet(
            track = track,
            speedMultiplier = speedMultiplier,
            isCachedOffline = isCachedOffline,
            isDownloadingOffline = isDownloadingOffline,
            onSetPlaybackSpeed = onSetPlaybackSpeed,
            onAddToPlaylist = onAddToPlaylist,
            onToggleOffline = onToggleOffline,
            onShareTrackCard = onShareTrackCard,
            onDismiss = { showSpeedSheet = false }
        )
    }
}

internal val TransportKeyDepth = 5.dp
internal val TransportKeyFace = 54.dp

/** A key's name printed on the deck above it. */
@Composable
internal fun TransportLegend(label: String, modifier: Modifier = Modifier) {
    val colors = LocalShabekiColors.current
    val typo = LocalShabekiTypography.current
    Text(
        text = label,
        style = typo.uiLabel.copy(fontSize = 11.sp, lineHeight = 14.sp, fontWeight = FontWeight.Medium),
        color = colors.onSurfaceVariant,
        textAlign = TextAlign.Center,
        maxLines = 1,
        softWrap = false,
        modifier = modifier
    )
}

/** 1.25 prints as 1.25, 1.5 as 1.5 and 2.0 as 2. */
private fun formatSpeed(speed: Float): String =
    String.format(java.util.Locale.US, "%.2f", speed).trimEnd('0').trimEnd('.')

/**
 * A paper slip with a lit lamp for a short status note. It drops in under the deck's header and lifts
 * away again, keeping its words while it goes.
 */
@Composable
internal fun PlatterStatusSlip(
    message: String?,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalShabekiColors.current
    val typo = LocalShabekiTypography.current
    val parts = currentPartColors()
    val text = message?.takeIf { it.isNotBlank() }
    val lastText = remember { mutableStateOf("") }
    if (text != null) SideEffect { lastText.value = text }
    AnimatedVisibility(
        visible = text != null,
        modifier = modifier,
        enter = fadeIn(tween(180)) + slideInVertically(tween(320, easing = DeckEase)) { -it / 2 },
        exit = fadeOut(tween(160)) + slideOutVertically(tween(200)) { -it / 3 }
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .shadow(
                    elevation = 10.dp,
                    shape = RoundedCornerShape(3.dp),
                    clip = false,
                    ambientColor = parts.shadow,
                    spotColor = Color.Black
                )
                .background(colors.surfaceContainerHigh, RoundedCornerShape(3.dp))
                .padding(start = 12.dp, end = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            PilotLamp(on = true, size = 9.dp)
            Text(
                text = text ?: lastText.value,
                style = typo.uiMicro,
                color = colors.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .weight(1f)
                    .padding(vertical = 10.dp)
            )
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clickable(
                        interactionSource = null,
                        indication = null,
                        role = Role.Button,
                        onClickLabel = "Dismiss",
                        onClick = onDismiss
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = ShabekiIcons.Close,
                    contentDescription = "Dismiss",
                    tint = colors.onSurfaceVariant,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}

/**
 * Cover, Disc and Lyrics: three keys in a bed. The chosen view's key stays down with its lamp lit.
 * Over the lyrics view's dark backdrop the bed is always the night one.
 */
@Composable
internal fun PlatterDeckModePill(
    deckMode: PlatterDeckMode,
    onSelectMode: (PlatterDeckMode) -> Unit,
    modifier: Modifier = Modifier,
    darkOverlay: Boolean = false
) {
    val parts = if (darkOverlay) partColorsFor(dark = true) else currentPartColors()
    val modes = remember {
        listOf(
            PlatterDeckMode.SLEEVE,
            PlatterDeckMode.TURNTABLE,
            PlatterDeckMode.LYRICS
        )
    }
    CompositionLocalProvider(LocalPartColors provides parts) {
        Row(
            modifier = modifier
                .keyBed(parts, cornerRadius = 6.dp)
                .padding(start = 4.dp, end = 4.dp, top = 4.dp, bottom = 7.dp)
                .selectableGroup(),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            modes.forEach { mode ->
                val selected = deckMode == mode
                val shortLabel = when (mode) {
                    PlatterDeckMode.SLEEVE -> "Cover"
                    PlatterDeckMode.TURNTABLE -> "Disc"
                    PlatterDeckMode.LYRICS -> "Lyrics"
                }
                ShabekiKey(
                    onClick = { if (!selected) onSelectMode(mode) },
                    modifier = Modifier
                        .width(62.dp)
                        .semantics { this.selected = selected },
                    latched = selected,
                    lamp = selected,
                    depth = 3.dp,
                    cornerRadius = 3.dp,
                    minFaceHeight = 30.dp,
                    contentPadding = PaddingValues(0.dp),
                    role = Role.Tab,
                    onClickLabel = mode.label
                ) {
                    Text(
                        text = shortLabel,
                        style = LocalTextStyle.current.copy(fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold),
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
        }
    }
}
