package com.shabeki.player.ui.screens

import android.os.Build
import android.os.SystemClock
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.runtime.key
import androidx.compose.ui.platform.LocalDensity
import com.shabeki.player.data.model.LyricWord
import kotlin.math.roundToInt
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Constraints
import kotlin.math.ceil
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.statusBars
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.platform.LocalConfiguration
import com.shabeki.player.ui.components.LocalNowPlayingParked
import com.shabeki.player.ui.components.PaperGrainOverlay
import kotlin.math.cos
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.interaction.DragInteraction
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.shabeki.player.data.lyrics.LyricsTransliterator
import com.shabeki.player.data.model.LyricLine
import com.shabeki.player.data.model.LyricsMotionStyle
import com.shabeki.player.data.model.PlaybackSnapshot
import com.shabeki.player.data.model.PlatterDeckMode
import com.shabeki.player.data.model.SourceType
import com.shabeki.player.data.model.Track
import com.shabeki.player.ui.components.AnimatedHeartIcon
import com.shabeki.player.ui.components.KeyDefaults
import com.shabeki.player.ui.components.KeyFinish
import com.shabeki.player.ui.components.LampDot
import com.shabeki.player.ui.components.LocalNowPlayingSheet
import com.shabeki.player.ui.components.ObiBand
import com.shabeki.player.ui.components.ShabekiBusy
import com.shabeki.player.ui.components.ShabekiHeaderIconButton
import com.shabeki.player.ui.components.ShabekiIcons
import com.shabeki.player.ui.components.ShabekiKey
import com.shabeki.player.ui.components.ShabekiPlayPauseIcon
import com.shabeki.player.ui.components.ThreadSeekbar
import com.shabeki.player.ui.components.TrackCoverImage
import com.shabeki.player.ui.components.currentPartColors
import com.shabeki.player.ui.components.keyBed
import com.shabeki.player.ui.components.lyrics.LyricSweepText
import com.shabeki.player.ui.components.lyrics.LyricsTimingEngine
import com.shabeki.player.ui.components.lyrics.prewarmLyricSweepShader
import com.shabeki.player.ui.components.lyrics.rememberSmoothPlayheadProvider
import com.shabeki.player.ui.components.nowPlayingBackdrop
import com.shabeki.player.ui.components.nowPlayingHeroTarget
import com.shabeki.player.ui.components.nowPlayingObiTarget
import com.shabeki.player.ui.components.nowPlayingReveal
import com.shabeki.player.ui.components.nowPlayingSheetDrag
import com.shabeki.player.ui.components.rememberNowPlayingHeroImageReady
import com.shabeki.player.ui.components.shabekiBufferingAura
import com.shabeki.player.ui.components.smoothStep
import com.shabeki.player.ui.theme.LocalShabekiColors
import com.shabeki.player.ui.theme.LocalShabekiTypography
import com.shabeki.player.ui.theme.NewsreaderDisplayBoldFamily
import com.shabeki.player.ui.theme.NewsreaderFamily
import com.shabeki.player.ui.theme.ShabekiColors
import com.shabeki.player.ui.theme.forScript
import com.shabeki.player.ui.theme.stylizeScriptText
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin
import kotlin.math.sqrt

/*
 * The Lyrics view of Now Playing: the record's lyric card.
 *
 * The record stands in its obi at the top, as it does in the mini player, and its lyric card is
 * drawn out from under the band. The line being sung rests in a pool of lamp light and ink runs
 * into its words as they are sung; the rest of the card is printed fainter, lines already sung
 * dried lighter than the lines to come. While the voice rests, three dots fill under the line until
 * it comes back. A new record brings a new card: the old one goes back under the band and the
 * next is drawn out.
 */

private val LyricBandHeight = 56.dp
private val LyricKeyFace = 46.dp
private val LyricLinePadding = 18.dp

/** The mini player's sleeve asks for the same size, so the cover is already in the cache. */
/** The cover over the stage is decoded at the cover deck's size, so both views share one picture. */
private const val LYRIC_ART_PX = 1024
/** One slow drift of the cover over the stage, in ms. */
private const val LYRIC_ART_DRIFT_MS = 28_000
/** How far down the cover (a fraction of its height) the stage of words begins. */
private const val LYRIC_STAGE_TOP_OF_ART = 0.6f
/** The dark the stage's room is taken down towards, under the record's own ink. */
private val LyricStageNight = Color(0xFF0C0A09)
private const val LYRIC_INACTIVE_SCALE = 0.9f
private const val LYRIC_SCROLL_STIFFNESS = 195f

/** How far down the card's page the sung line rests, as a fraction of the page's height. */
private const val LYRIC_READING_LINE = 0.3f

/** A rest in the singing at least this long shows the three dots. */
internal const val LYRIC_MIN_INTERLUDE_MS = 4_500L

/** A playhead move this big between two readings is a seek or a new record, not playing. */
private const val CARD_JUMP_MS = 1_500L

/** How soon after such a jump a card that stops is taken to have stopped because of it. */
private const val CARD_JUMP_HOLD_MS = 400L

/** How soft the lines round the sung one are set, in dp: the next line, lines further on, lines sung. */
private const val LYRIC_BLUR_NEAR_DP = 1.4f
private const val LYRIC_BLUR_FAR_DP = 2.4f
private const val LYRIC_BLUR_PAST_DP = 3.2f

/** Over this long before it is sung, the next line comes into focus. */
private const val LYRIC_FOCUS_LEAD_MS = 700L

/** A word sung at least this long, this slowly for its letters, is held, and swells as it is sung. */
internal const val LYRIC_HELD_WORD_MS = 600L
internal const val LYRIC_HELD_MS_PER_LETTER = 230f

/** A second word of a line swells only if it is held longer and slower still. */
private const val LYRIC_SECOND_HELD_MS = 900L
private const val LYRIC_SECOND_MS_PER_LETTER = 330f

/** How far a held word swells, from just held to held longest: half as big again at most. */
internal const val LYRIC_SWELL_MIN = 0.3f
internal const val LYRIC_SWELL_MAX = 0.5f

/** How much the last word of a line timed only at its start swells as the line closes. */
internal const val LYRIC_PHRASE_END_SWELL = 0.22f

// The stage: the sung line centered on the stage, the next one coming in below it.

/** Vertical center of the sung line as a share of the stage's height. */
internal const val LYRIC_STAGE_ANCHOR = 0.58f
private val LyricStageGap = 22.dp
private val LyricStageBottomClearance = 8.dp

/** How long the lines take to move up when the next line takes the stage, and the sung one to blur away. */
private const val LYRIC_STAGE_SLIDE_MS = 420f
private const val LYRIC_STAGE_EXIT_MS = 320f

/** How long before it is sung the next line starts to come in below, and how long it takes to arrive. */
private const val LYRIC_STAGE_PREROLL_MS = 700L
private const val LYRIC_STAGE_PREROLL_FADE_MS = 520f

/** How soft lines are set, in dp: one blurring away, one arriving, and the next line once it is in. */
private const val LYRIC_STAGE_EXIT_BLUR_DP = 12f
private const val LYRIC_STAGE_ENTER_BLUR_DP = 10f
private const val LYRIC_STAGE_NEXT_BLUR_DP = 2.6f

/** The longest a line keeps the stage into the next line's start while its own last word ends. */
internal const val LYRIC_FOCUS_HOLD_MS = 450L

/**
 * What one card shows. Each card keeps its own copy, so a card going back under the band keeps its
 * words while the next record's card is drawn out.
 */
@Immutable
private data class LyricSheet(
    val trackId: String,
    val lyrics: List<LyricLine>,
    val synced: Boolean,
    val loading: Boolean,
    val sourceLabel: String
)

/** The paper and inks a card is printed in, worked out once per room. */
@Immutable
private data class LyricInk(
    val paper: Color,
    val lit: Color,
    val unlit: Color,
    val past: Color,
    val future: Color,
    val plain: Color,
    val roman: Color,
    val romanLit: Color,
    val lamp: Color,
    val lampAlpha: Float,
    val spotlight: Color,
    val wordGlow: Color,
    val ring: Color,
    val rule: Color,
    val hairline: Color,
    val edge: Color,
    val edgeLight: Color
)

private fun lyricInkFor(colors: ShabekiColors): LyricInk {
    val ink = colors.onSurface
    val dark = colors.isDark
    return LyricInk(
        // Night: a black card a shade lighter than the room. Day: bright paper on the washi.
        paper = if (dark) lerp(colors.surface, colors.surfaceBright, 0.62f) else lerp(colors.surfaceBright, Color.White, 0.4f),
        // Under the lamp the sung words take a little of its warmth.
        lit = if (dark) lerp(ink, colors.lamp, 0.16f) else ink,
        // Words still to be sung wait in a faint grey, easy to read ahead.
        unlit = ink.copy(alpha = if (dark) 0.42f else 0.38f),
        past = ink.copy(alpha = 0.4f),
        future = ink.copy(alpha = if (dark) 0.58f else 0.55f),
        plain = ink.copy(alpha = 0.88f),
        roman = colors.onSurfaceVariant.copy(alpha = 0.6f),
        romanLit = colors.onSurfaceVariant,
        lamp = colors.lamp,
        lampAlpha = if (dark) 0.15f else 0.085f,
        spotlight = if (dark) colors.lamp else Color.Unspecified,
        // At night the lamp warms a held word from behind; by day the word only swells.
        wordGlow = if (dark) colors.lamp.copy(alpha = 0.34f) else Color.Transparent,
        ring = ink.copy(alpha = 0.22f),
        rule = ink.copy(alpha = 0.5f),
        hairline = ink.copy(alpha = 0.2f),
        edge = if (dark) colors.outlineVariant.copy(alpha = 0.55f) else Color.Transparent,
        edgeLight = if (dark) Color(0x1FFFECC8) else Color(0xCCFFFFFF)
    )
}

@Composable
internal fun LyricCardDeck(
    playback: PlaybackSnapshot,
    deckMode: PlatterDeckMode,
    lyrics: List<LyricLine>,
    lyricOffsetMs: Long,
    lyricsSynced: Boolean,
    isLoadingLyrics: Boolean,
    lyricsSourceLabel: String,
    romanizationEnabled: Boolean,
    smoothMotion: Boolean,
    isFavorite: Boolean,
    speedMultiplier: Float,
    statusBanner: String?,
    positionMsFlow: StateFlow<Long>?,
    resolveCoverResId: (String?) -> Int,
    onSelectDeckMode: (PlatterDeckMode) -> Unit,
    onClosePlatter: (() -> Unit)?,
    onTogglePlayPause: () -> Unit,
    onSkipPrevious: () -> Unit,
    onSkipNext: () -> Unit,
    onSeekToMs: (Long) -> Unit,
    onToggleFavorite: () -> Unit,
    onRefreshLyrics: () -> Unit,
    onOpenFullLyrics: () -> Unit,
    onToggleRomanization: ((Boolean) -> Unit)?,
    onDismissBanner: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalShabekiColors.current
    val parked = LocalNowPlayingParked.current
    val track = playback.currentTrack
    val safeDuration = playback.durationMs.coerceAtLeast(track?.durationMs ?: 1L).coerceAtLeast(1L)
    val ink = remember(colors) { lyricInkFor(colors) }

    LaunchedEffect(Unit) {
        withContext(Dispatchers.Default) { prewarmLyricSweepShader() }
    }

    // The playhead, eased onto the display's frames between the player's ticks and moved by the
    // lyric offset. Only drawing reads it, so following the song never recomposes the card.
    val posFlowState = positionMsFlow?.collectAsStateWithLifecycle()
    val latestFallbackPosMs by rememberUpdatedState(playback.positionMs)
    val readRawPosMs: () -> Long = remember(posFlowState) {
        { posFlowState?.value ?: latestFallbackPosMs }
    }
    val smoothPosMs = rememberSmoothPlayheadProvider(
        trackKey = track?.id,
        isPlaying = playback.isPlaying && !parked,
        smoothMotion = smoothMotion,
        rawPositionProvider = readRawPosMs
    )
    val latestOffsetMs by rememberUpdatedState(lyricOffsetMs)
    // Parked between opens, the stage holds its place and reads nothing, so the song going on doesn't
    // redraw it out of sight.
    val lyricPosMs: () -> Long = remember(smoothPosMs, parked) {
        if (parked) {
            val held = Snapshot.withoutReadObservation { smoothPosMs() + latestOffsetMs }
            val heldPos: () -> Long = { held }
            heldPos
        } else {
            { smoothPosMs() + latestOffsetMs }
        }
    }
    // A tapped line is in lyric time; the player itself is not shifted by the offset.
    val seekToLyricMs: (Long) -> Unit = remember(onSeekToMs) {
        { ms -> onSeekToMs((ms - latestOffsetMs).coerceAtLeast(0L)) }
    }

    // The room under the cover: the record's own ink taken down towards black, deepest at the foot.
    val upperInk = animateColorAsState(lerp(colors.obiInk, LyricStageNight, 0.48f), tween(600), label = "stageUpperInk")
    val lowerInk = animateColorAsState(lerp(colors.obiInk, LyricStageNight, 0.8f), tween(600), label = "stageLowerInk")
    val sheet = LyricSheet(
        trackId = track?.id.orEmpty(),
        lyrics = lyrics,
        synced = lyricsSynced,
        loading = isLoadingLyrics,
        sourceLabel = lyricsSourceLabel
    )

    Box(
        modifier = modifier
            .fillMaxSize()
            .nowPlayingBackdrop { Brush.verticalGradient(listOf(upperInk.value, lowerInk.value)) }
            .nowPlayingSheetDrag()
    ) {
        LyricStageArt(
            track = track,
            resolveCoverResId = resolveCoverResId,
            drifting = smoothMotion && playback.isPlaying && !parked
        )
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(start = 24.dp, end = 24.dp, top = 4.dp, bottom = 10.dp)
        ) {
            // The header stands exactly where the cover deck's does, so changing view leaves it still.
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
                PlatterDeckModePill(deckMode = deckMode, onSelectMode = onSelectDeckMode)
            }

            // The words take the floor under the cover: the stage starts well down the art, so the sung
            // line sits where the cover has sunk into the dark.
            val stageTop = LocalConfiguration.current.screenWidthDp.dp * LYRIC_STAGE_TOP_OF_ART -
                WindowInsets.statusBars.asPaddingValues().calculateTopPadding() - 60.dp
            Spacer(modifier = Modifier.height(stageTop.coerceAtLeast(0.dp)))

            LyricCardSlot(
                sheet = sheet,
                liveTrackId = track?.id.orEmpty(),
                ink = ink,
                positionProvider = lyricPosMs,
                isPlaying = playback.isPlaying,
                romanizationEnabled = romanizationEnabled,
                smoothMotion = smoothMotion,
                onSeekToLyricMs = seekToLyricMs,
                onRefreshLyrics = onRefreshLyrics,
                onOpenFullLyrics = onOpenFullLyrics,
                onToggleRomanization = onToggleRomanization,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            )

            Spacer(modifier = Modifier.height(10.dp))

            LyricTitleBand(
                track = track,
                isFavorite = isFavorite,
                isBuffering = playback.isBuffering,
                onToggleFavorite = onToggleFavorite
            )

            Spacer(modifier = Modifier.height(8.dp))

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
                modifier = Modifier.nowPlayingReveal(start = 0.40f, end = 0.88f),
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

            Spacer(modifier = Modifier.height(10.dp))

            LyricTransport(
                isPlaying = playback.isPlaying,
                isBuffering = playback.isBuffering,
                onSkipPrevious = onSkipPrevious,
                onTogglePlayPause = onTogglePlayPause,
                onSkipNext = onSkipNext,
                modifier = Modifier.nowPlayingReveal(start = 0.46f, end = 0.94f)
            )
        }

        // A status note drops in under the header, as it does over the cover.
        PlatterStatusSlip(
            message = playback.flipPauseMessage ?: statusBanner,
            onDismiss = onDismissBanner,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(start = 24.dp, end = 24.dp, top = 62.dp)
        )
    }
}

/**
 * The cover over the stage, edge to edge across the top of the screen. Towards its foot it sinks into
 * the room's dark, so the words below sit on the record's own colour, and while the record plays it
 * drifts very slowly, like a print under a rostrum camera. Picture, grain and fades are drawn once into
 * the layer's own texture, so the drift only moves that texture. The flying cover lands on it as Now
 * Playing opens.
 */
@Composable
private fun LyricStageArt(
    track: Track?,
    resolveCoverResId: (String?) -> Int,
    drifting: Boolean,
    modifier: Modifier = Modifier
) {
    val drift = remember { Animatable(0f) }
    LaunchedEffect(drifting) {
        if (!drifting) return@LaunchedEffect
        while (true) {
            drift.animateTo(drift.value + 1f, tween(LYRIC_ART_DRIFT_MS, easing = LinearEasing))
        }
    }
    Box(
        modifier = modifier
            .fillMaxWidth()
            .aspectRatio(1f)
            .nowPlayingHeroTarget(cornerRadius = 0.dp, targetSizePx = LYRIC_ART_PX)
            .graphicsLayer {
                // Every term starts from rest, so the first open lands the flying cover on the art exactly.
                val t = drift.value * (2f * PI.toFloat())
                val s = 1f + 0.045f * (1f - cos(t)) * 0.5f
                scaleX = s
                scaleY = s
                translationX = size.width * 0.014f * sin(t * 0.5f)
                translationY = size.height * 0.01f * sin(t)
                transformOrigin = TransformOrigin(0.5f, 0.4f)
                compositingStrategy = CompositingStrategy.Offscreen
            }
            .drawWithCache {
                // A shade at the top keeps the header readable on a bright cover.
                val shade = Brush.verticalGradient(
                    0f to Color.Black.copy(alpha = 0.5f),
                    1f to Color.Transparent,
                    endY = 140.dp.toPx()
                )
                // The foot sinks into the room. It is kept as alpha, so wherever the drift takes it the
                // room behind shows through and no edge is ever seen.
                val foot = Brush.verticalGradient(
                    0.3f to Color.Black,
                    0.55f to Color.Black.copy(alpha = 0.62f),
                    0.75f to Color.Black.copy(alpha = 0.2f),
                    0.9f to Color.Black.copy(alpha = 0.05f),
                    1f to Color.Transparent
                )
                onDrawWithContent {
                    drawContent()
                    drawRect(shade)
                    drawRect(foot, blendMode = BlendMode.DstIn)
                }
            }
    ) {
        TrackCoverImage(
            track = track,
            resolveCoverResId = resolveCoverResId,
            contentDescription = track?.album?.takeIf { it.isNotBlank() } ?: "Cover artwork",
            modifier = Modifier.matchParentSize(),
            targetSizePx = LYRIC_ART_PX,
            onImageReady = rememberNowPlayingHeroImageReady()
        )
        PaperGrainOverlay(modifier = Modifier.matchParentSize(), alpha = 0.07f, forceDarkContrast = true)
    }
}

/**
 * The record's obi under the words, as on the mini player: the band carries the title and the heart.
 * As Now Playing opens, the mini player's band flies up to land here, and its sleeve becomes the cover
 * over the stage.
 */
@Composable
private fun LyricTitleBand(
    track: Track?,
    isFavorite: Boolean,
    isBuffering: Boolean,
    onToggleFavorite: () -> Unit
) {
    val colors = LocalShabekiColors.current
    val typo = LocalShabekiTypography.current
    val haptic = LocalHapticFeedback.current
    val obiInk = animateColorAsState(colors.obiInk, tween(480), label = "lyricObiInk")
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(LyricBandHeight)
    ) {
        ObiBand(
            ink = { obiInk.value },
            modifier = Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .height(LyricBandHeight)
                .nowPlayingObiTarget(),
            ruleInset = 4.dp,
            contentPadding = PaddingValues(start = 16.dp, end = 2.dp),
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
                label = "lyricBandTitle"
            ) { shown ->
                Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                    val title = shown?.title?.takeIf { it.isNotBlank() } ?: "Nothing playing"
                    Text(
                        text = stylizeScriptText(title, useSerif = true),
                        style = typo.trackHeadline.copy(
                            fontFamily = NewsreaderFamily,
                            fontSize = 20.sp,
                            lineHeight = 24.sp,
                            fontStyle = FontStyle.Italic,
                            fontWeight = FontWeight.Normal
                        ).forScript(title, useSerif = true),
                        color = colors.onObi,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    val artistLine = if (shown != null) {
                        listOfNotNull(
                            shown.artist.takeIf { it.isNotBlank() },
                            shown.album.takeIf { it.isNotBlank() && it != shown.artist }
                        ).joinToString(" · ")
                    } else {
                        "Shabeki"
                    }
                    val fullArtistLine = artistLine +
                        if (isBuffering && shown?.sourceType != SourceType.LOCAL) ", buffering" else ""
                    Text(
                        text = stylizeScriptText(fullArtistLine),
                        style = typo.body.copy(fontSize = 12.5.sp, lineHeight = 16.sp).forScript(fullArtistLine),
                        color = colors.onObiMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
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
                        size = 20.dp
                    )
                }
            }
        }
    }
}

/**
 * Where the words live, on the stage under the cover. They come up out of the dark each time the view
 * opens: by the clock when the view is chosen on an open deck, and by the sheet itself while Now Playing
 * rises, so dragging the sheet back down sinks them again.
 */
@Composable
private fun LyricCardSlot(
    sheet: LyricSheet,
    liveTrackId: String,
    ink: LyricInk,
    positionProvider: () -> Long,
    isPlaying: Boolean,
    romanizationEnabled: Boolean,
    smoothMotion: Boolean,
    onSeekToLyricMs: (Long) -> Unit,
    onRefreshLyrics: () -> Unit,
    onOpenFullLyrics: () -> Unit,
    onToggleRomanization: ((Boolean) -> Unit)?,
    modifier: Modifier = Modifier
) {
    val nowPlaying = LocalNowPlayingSheet.current
    // While Now Playing rises, the sheet itself draws the card out; the clock only does it when the
    // view is chosen on a deck already open.
    val drawnOut = remember {
        val rising = nowPlaying != null && Snapshot.withoutReadObservation { nowPlaying.progress } < 0.98f
        Animatable(if (!smoothMotion || rising) 1f else 0f)
    }
    LaunchedEffect(Unit) {
        if (drawnOut.value < 1f) {
            drawnOut.animateTo(1f, tween(durationMillis = 600, delayMillis = 60, easing = DeckEase))
        }
    }
    Box(modifier = modifier) {
        AnimatedContent(
            targetState = sheet,
            contentKey = { it.trackId },
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    val rise = nowPlaying?.let { state ->
                        if (state.reduceMotion) 1f else smoothStep(0.5f, 1f, state.progress)
                    } ?: 1f
                    val out = minOf(drawnOut.value, rise)
                    alpha = out
                    translationY = (1f - out) * 28.dp.toPx()
                },
            transitionSpec = {
                if (smoothMotion) {
                    // A new record: the old words lift away into the dark, then the next ones rise into place.
                    ((fadeIn(tween(420, delayMillis = 160)) +
                        slideInVertically(tween(560, delayMillis = 160, easing = DeckEase)) { it / 10 }) togetherWith
                        (fadeOut(tween(200)) + slideOutVertically(tween(260, easing = FastOutLinearInEasing)) { -it / 14 }))
                        .using(SizeTransform(clip = false))
                } else {
                    (fadeIn(tween(90)) togetherWith fadeOut(tween(90))).using(SizeTransform(clip = false))
                }
            },
            label = "lyricCardSwap"
        ) { shown ->
            LyricCard(
                sheet = shown,
                live = shown.trackId == liveTrackId,
                ink = ink,
                positionProvider = positionProvider,
                isPlaying = isPlaying,
                romanizationEnabled = romanizationEnabled,
                smoothMotion = smoothMotion,
                onSeekToLyricMs = onSeekToLyricMs,
                onRefreshLyrics = onRefreshLyrics,
                onOpenFullLyrics = onOpenFullLyrics,
                onToggleRomanization = onToggleRomanization
            )
        }
    }
}

/** One record's words: the lines on the stage, or a note when there are none, over a credit line. */
@Composable
private fun LyricCard(
    sheet: LyricSheet,
    live: Boolean,
    ink: LyricInk,
    positionProvider: () -> Long,
    isPlaying: Boolean,
    romanizationEnabled: Boolean,
    smoothMotion: Boolean,
    onSeekToLyricMs: (Long) -> Unit,
    onRefreshLyrics: () -> Unit,
    onOpenFullLyrics: () -> Unit,
    onToggleRomanization: ((Boolean) -> Unit)?
) {
    // Words on their way out stay on the line they showed instead of following the next record.
    val playhead = remember { CardPlayhead(Snapshot.withoutReadObservation { positionProvider() }) }
    val cardPos: () -> Long = remember(live, positionProvider) {
        if (live) {
            { playhead.follow(positionProvider()) }
        } else {
            val stopped = playhead.stopAt()
            val held: () -> Long = { stopped }
            held
        }
    }
    val synced = remember(sheet.lyrics, sheet.synced) {
        sheet.synced && sheet.lyrics.any { it.timeMs >= 0L }
    }
    val foreignScript = remember(sheet.lyrics) {
        sheet.lyrics.any { it.transliteration != null || LyricsTransliterator.hasNonLatinLetters(it.text) }
    }
    val status = when {
        sheet.lyrics.isEmpty() && sheet.loading -> "Searching"
        sheet.lyrics.isEmpty() -> "None found"
        sheet.sourceLabel.isNotBlank() -> sheet.sourceLabel
        synced -> "Synced"
        else -> "Unsynced"
    }

    // No card any more: the words stand straight on the stage, and the card's head became a credit
    // line under them.
    Column(modifier = Modifier.fillMaxSize()) {
        // Lyrics found after the stage is up are set in over its note.
        AnimatedContent(
            targetState = sheet.lyrics,
            contentKey = { it.isEmpty() },
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            transitionSpec = {
                (fadeIn(tween(260, delayMillis = 80)) togetherWith fadeOut(tween(140)))
                    .using(SizeTransform(clip = false))
            },
            label = "lyricCardPage"
        ) { shownLyrics ->
            if (shownLyrics.isEmpty()) {
                LyricCardNote(searching = sheet.loading, onRefreshLyrics = onRefreshLyrics)
            } else {
                val shownSynced = remember(shownLyrics, sheet.synced) {
                    sheet.synced && shownLyrics.any { it.timeMs >= 0L }
                }
                if (shownSynced) {
                    // Timed lyrics are sung on the stage; untimed ones are a page to read down.
                    LyricStage(
                        lyrics = shownLyrics,
                        live = live,
                        ink = ink,
                        positionProvider = cardPos,
                        isPlaying = isPlaying,
                        romanizationEnabled = romanizationEnabled,
                        smoothMotion = smoothMotion,
                        onSeekToLyricMs = onSeekToLyricMs
                    )
                } else {
                    LyricLines(
                        lyrics = shownLyrics,
                        synced = false,
                        live = live,
                        ink = ink,
                        positionProvider = cardPos,
                        isPlaying = isPlaying,
                        romanizationEnabled = romanizationEnabled,
                        smoothMotion = smoothMotion,
                        onSeekToLyricMs = onSeekToLyricMs
                    )
                }
            }
        }
        LyricCardHead(
            status = status,
            lampOn = synced && live && isPlaying,
            showRomanize = foreignScript && onToggleRomanization != null,
            romanizationEnabled = romanizationEnabled,
            onToggleRomanization = onToggleRomanization,
            onOpenFullLyrics = onOpenFullLyrics
        )
    }
}

/**
 * Follows a card's playhead while its record plays, and says where the card should stop once its
 * record has changed. The next record's start can reach a card a frame or two before the card hears
 * that its record has gone, so a card stopped just after a jump stops where it was before the jump.
 */
private class CardPlayhead(start: Long) {
    private var last = start
    private var beforeJump = start
    private var jumpedAtMs = -1L

    fun follow(positionMs: Long): Long {
        if (abs(positionMs - last) > CARD_JUMP_MS) {
            beforeJump = last
            jumpedAtMs = SystemClock.uptimeMillis()
        }
        last = positionMs
        return positionMs
    }

    fun stopAt(): Long =
        if (jumpedAtMs >= 0L && SystemClock.uptimeMillis() - jumpedAtMs < CARD_JUMP_HOLD_MS) beforeJump else last
}

/** The card's head: a lamp lit while the words follow the music, what the card is, and two actions. */
@Composable
private fun LyricCardHead(
    status: String,
    lampOn: Boolean,
    showRomanize: Boolean,
    romanizationEnabled: Boolean,
    onToggleRomanization: ((Boolean) -> Unit)?,
    onOpenFullLyrics: () -> Unit
) {
    val colors = LocalShabekiColors.current
    val typo = LocalShabekiTypography.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(42.dp)
            .padding(start = 16.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        LampDot(on = lampOn, size = 6.dp)
        Spacer(modifier = Modifier.width(9.dp))
        Text(
            text = "LYRICS",
            style = typo.uiMicro.copy(fontSize = 11.sp, letterSpacing = 1.8.sp),
            color = colors.onSurface,
            maxLines = 1
        )
        Text(
            text = "  ·  " + status.uppercase(),
            style = typo.uiMicro.copy(fontSize = 11.sp, letterSpacing = 1.2.sp, fontWeight = FontWeight.Medium),
            color = colors.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        if (showRomanize && onToggleRomanization != null) {
            CardHeadAction(
                icon = ShabekiIcons.Translate,
                contentDescription = if (romanizationEnabled) "Hide romanized lines" else "Show romanized lines",
                lamp = romanizationEnabled,
                onClick = { onToggleRomanization(!romanizationEnabled) }
            )
        }
        CardHeadAction(
            icon = ShabekiIcons.OpenInFull,
            contentDescription = "Open the full lyrics page",
            lamp = null,
            onClick = onOpenFullLyrics
        )
    }
}

/** A printed icon on the card's head; a non-null [lamp] adds a small lamp under it that lights when true. */
@Composable
private fun CardHeadAction(
    icon: ImageVector,
    contentDescription: String,
    lamp: Boolean?,
    onClick: () -> Unit
) {
    val colors = LocalShabekiColors.current
    val haptic = LocalHapticFeedback.current
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    Box(
        modifier = Modifier
            .size(40.dp)
            .clickable(
                interactionSource = source,
                indication = null,
                role = Role.Button,
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onClick()
                }
            )
            .graphicsLayer { alpha = if (pressed) 0.5f else 1f },
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = colors.onSurfaceVariant,
            modifier = Modifier.size(18.dp)
        )
        if (lamp != null) {
            LampDot(
                on = lamp,
                size = 4.dp,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 4.dp)
            )
        }
    }
}

/** What the card says while its lyrics are being looked for, or when none were found. */
@Composable
private fun LyricCardNote(searching: Boolean, onRefreshLyrics: () -> Unit) {
    val colors = LocalShabekiColors.current
    val typo = LocalShabekiTypography.current
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 22.dp),
        verticalArrangement = Arrangement.Center
    ) {
        if (searching) {
            ShabekiBusy(modifier = Modifier.size(20.dp), color = colors.onSurfaceVariant)
            Spacer(modifier = Modifier.height(14.dp))
            Text(
                text = "Looking for this record's lyrics…",
                style = typo.trackHeadline.copy(fontSize = 21.sp, lineHeight = 27.sp),
                color = colors.onSurface
            )
        } else {
            Text(
                text = "No lyrics came with this record.",
                style = typo.trackHeadline.copy(fontSize = 21.sp, lineHeight = 27.sp),
                color = colors.onSurface
            )
            Spacer(modifier = Modifier.height(16.dp))
            ShabekiKey(
                onClick = onRefreshLyrics,
                finish = KeyFinish.Cap,
                contentPadding = KeyDefaults.CompactPadding
            ) {
                Icon(
                    imageVector = ShabekiIcons.Refresh,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(text = "Search again")
            }
        }
    }
}

/**
 * The card's lines. Synced lines follow the song: the sung line is drawn up to rest under the lamp
 * a third of the way down the page, with the lines just sung above it. A finger reading ahead or back
 * stops that until the list has rested a moment. Unsynced lyrics are a plain page to read.
 */
@Composable
private fun LyricLines(
    lyrics: List<LyricLine>,
    synced: Boolean,
    live: Boolean,
    ink: LyricInk,
    positionProvider: () -> Long,
    isPlaying: Boolean,
    romanizationEnabled: Boolean,
    smoothMotion: Boolean,
    onSeekToLyricMs: (Long) -> Unit
) {
    val typo = LocalShabekiTypography.current
    val haptic = LocalHapticFeedback.current

    val activeIdx by remember(lyrics, synced, positionProvider) {
        derivedStateOf { if (synced) LyricsTimingEngine.findActiveLineIndex(lyrics, positionProvider()) else -1 }
    }
    // It opens on the sung line, so the card comes out from under the band already in place.
    val listState = remember(lyrics) {
        val start = if (synced) {
            Snapshot.withoutReadObservation { LyricsTimingEngine.findActiveLineIndex(lyrics, positionProvider()) }
        } else {
            0
        }
        LazyListState(firstVisibleItemIndex = start.coerceIn(0, lyrics.lastIndex.coerceAtLeast(0)))
    }

    // Only a finger counts as reading: the card's own scrolling is not a drag, so it never stops itself.
    var userBrowsing by remember(listState) { mutableStateOf(false) }
    LaunchedEffect(listState) {
        var resume: Job? = null
        listState.interactionSource.interactions.collect { interaction ->
            when (interaction) {
                is DragInteraction.Start -> {
                    resume?.cancel()
                    userBrowsing = true
                }
                is DragInteraction.Stop, is DragInteraction.Cancel -> {
                    resume?.cancel()
                    resume = launch {
                        snapshotFlow { listState.isScrollInProgress }.first { !it }
                        delay(2_400L)
                        userBrowsing = false
                    }
                }
            }
        }
    }

    val velocity = remember(listState) { FloatArray(1) }
    LaunchedEffect(listState, activeIdx, userBrowsing, synced, live, smoothMotion) {
        if (!synced || !live || userBrowsing || activeIdx < 0 || lyrics.isEmpty()) {
            velocity[0] = 0f
            return@LaunchedEffect
        }
        val target = activeIdx.coerceIn(0, lyrics.lastIndex)
        // A long jump back is a seek, or the next record starting a frame before this card hears it has
        // gone; a moment's wait lets the second kind pass without scrolling a card on its way out.
        if (target < listState.firstVisibleItemIndex - 1) delay(120L)
        val shown = listState.layoutInfo.visibleItemsInfo.firstOrNull { it.index == target }
        if (shown == null) {
            velocity[0] = 0f
            if (!smoothMotion) {
                listState.scrollToItem(target)
                return@LaunchedEffect
            }
            val first = listState.firstVisibleItemIndex
            if (abs(target - first) > 6) {
                listState.scrollToItem((if (target > first) target - 3 else target + 3).coerceIn(0, lyrics.lastIndex))
            }
            listState.animateScrollToItem(target)
            return@LaunchedEffect
        }
        if (!smoothMotion) {
            velocity[0] = 0f
            listState.scrollBy(shown.offset.toFloat())
            return@LaunchedEffect
        }
        // A critically damped spring draws the sung line up under the lamp, and carries its speed on
        // when the next line comes before it has settled.
        val damping = 2f * sqrt(LYRIC_SCROLL_STIFFNESS)
        var lastNanos = 0L
        var stalled = 0
        while (true) {
            val now = withFrameNanos { it }
            val remaining = listState.layoutInfo.visibleItemsInfo
                .firstOrNull { it.index == target }
                ?.offset?.toFloat() ?: break
            val v = velocity[0]
            if (abs(remaining) < 0.6f && abs(v) < 8f) break
            val dt = if (lastNanos == 0L) 0.016f else ((now - lastNanos) / 1_000_000_000f).coerceIn(0.001f, 0.034f)
            lastNanos = now
            val nv = v + (LYRIC_SCROLL_STIFFNESS * remaining - damping * v) * dt
            velocity[0] = nv
            val step = nv * dt
            val consumed = listState.scrollBy(step)
            if (abs(step) > 0.05f && abs(consumed) < 0.01f) {
                if (++stalled > 3) break
            } else {
                stalled = 0
            }
        }
        velocity[0] = 0f
    }

    // The lamp burns low while the record is paused, and on a card that has gone back under the band.
    val lampLevel = animateFloatAsState(
        targetValue = if (isPlaying && live) 1f else 0.45f,
        animationSpec = tween(500),
        label = "lyricLamp"
    )
    val lineStyle = remember(typo, synced) {
        if (synced) {
            typo.editorialSubhead.copy(fontSize = 23.sp, lineHeight = 31.sp, fontWeight = FontWeight.Medium)
        } else {
            typo.editorialSubhead.copy(fontSize = 19.sp, lineHeight = 27.sp, fontWeight = FontWeight.Normal)
        }
    }
    // Background voices are set smaller, in italic.
    val backgroundStyle = remember(lineStyle) {
        lineStyle.copy(
            fontStyle = FontStyle.Italic,
            fontWeight = FontWeight.Normal,
            fontSize = lineStyle.fontSize * 0.8f,
            lineHeight = lineStyle.lineHeight * 0.82f
        )
    }
    val romanStyle = remember(typo) {
        typo.body.copy(fontSize = 13.sp, lineHeight = 18.sp, fontStyle = FontStyle.Italic)
    }
    val motionStyle = if (smoothMotion) LyricsMotionStyle.SMOOTH else LyricsMotionStyle.STATIC
    // Depth of field needs Android 12's blur; a finger reading the card brings every line into focus.
    val blurOn = synced && smoothMotion && !userBrowsing && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            // Its own layer, so the fades at the ends take the lines away over whatever lies behind the
            // stage, rather than paint paper over them.
            .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
            .drawWithCache {
                val w = size.width
                val h = size.height
                val topFade = 18.dp.toPx().coerceAtMost(h * 0.12f)
                val bottomFade = 56.dp.toPx().coerceAtMost(h * 0.3f)
                val topBrush = Brush.verticalGradient(
                    listOf(Color.Black, Color.Transparent),
                    startY = 0f,
                    endY = topFade
                )
                val bottomBrush = Brush.verticalGradient(
                    listOf(Color.Transparent, Color.Black),
                    startY = h - bottomFade,
                    endY = h
                )
                // The lamp is a wide, low pool round the reading line. It stops short of the fades.
                val lampCenter = Offset(w * 0.4f, h * LYRIC_READING_LINE + 16.dp.toPx())
                val lampRadius = (w * 0.64f).coerceAtLeast(1f)
                val squash = (minOf(lampRadius * 0.5f, lampCenter.y - topFade) / lampRadius).coerceIn(0.05f, 1f)
                val lampBrush = Brush.radialGradient(
                    0f to ink.lamp.copy(alpha = ink.lampAlpha),
                    0.5f to ink.lamp.copy(alpha = ink.lampAlpha * 0.4f),
                    1f to ink.lamp.copy(alpha = 0f),
                    center = lampCenter,
                    radius = lampRadius
                )
                onDrawWithContent {
                    if (synced) {
                        val level = lampLevel.value
                        clipRect {
                            scale(scaleX = 1f, scaleY = squash, pivot = lampCenter) {
                                drawCircle(brush = lampBrush, radius = lampRadius, center = lampCenter, alpha = level)
                            }
                        }
                    }
                    drawContent()
                    drawRect(brush = topBrush, size = Size(w, topFade), blendMode = BlendMode.DstOut)
                    drawRect(
                        brush = bottomBrush,
                        topLeft = Offset(0f, h - bottomFade),
                        size = Size(w, bottomFade),
                        blendMode = BlendMode.DstOut
                    )
                }
            }
    ) {
        val readingLine = maxHeight * LYRIC_READING_LINE
        LazyColumn(
            state = listState,
            contentPadding = if (synced) {
                PaddingValues(top = readingLine, bottom = (maxHeight - readingLine - 36.dp).coerceAtLeast(24.dp))
            } else {
                PaddingValues(top = 18.dp, bottom = 48.dp)
            },
            verticalArrangement = Arrangement.spacedBy(if (synced) 6.dp else 0.dp),
            modifier = Modifier.fillMaxSize()
        ) {
            itemsIndexed(items = lyrics, key = { idx, _ -> idx }) { idx, line ->
                LyricRow(
                    line = line,
                    index = idx,
                    lyrics = lyrics,
                    synced = synced,
                    isActive = synced && idx == activeIdx,
                    isPast = synced && idx < activeIdx,
                    isNext = synced && idx == activeIdx + 1,
                    blurOn = blurOn,
                    ink = ink,
                    lineStyle = if (line.isBackground) backgroundStyle else lineStyle,
                    romanStyle = romanStyle,
                    motionStyle = motionStyle,
                    smoothMotion = smoothMotion,
                    romanizationEnabled = romanizationEnabled,
                    positionProvider = positionProvider,
                    onSeek = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        userBrowsing = false
                        onSeekToLyricMs(line.timeMs)
                    }
                )
            }
        }
    }
}

/** One line of the card, with its romanized reading under it when that is on. A tap plays from it. */
@Composable
private fun LyricRow(
    line: LyricLine,
    index: Int,
    lyrics: List<LyricLine>,
    synced: Boolean,
    isActive: Boolean,
    isPast: Boolean,
    isNext: Boolean,
    blurOn: Boolean,
    ink: LyricInk,
    lineStyle: TextStyle,
    romanStyle: TextStyle,
    motionStyle: LyricsMotionStyle,
    smoothMotion: Boolean,
    romanizationEnabled: Boolean,
    positionProvider: () -> Long,
    onSeek: () -> Unit
) {
    val nextStart = remember(lyrics, index) { LyricsTimingEngine.resolveNextLineStartMs(lyrics, index) }
    val romanized = remember(line.text, line.transliteration, romanizationEnabled) {
        if (!romanizationEnabled) null else line.transliteration ?: LyricsTransliterator.transliterateLine(line.text)
    }
    // The sung line steps forward to full size; the others stand back a little.
    val scale = animateFloatAsState(
        targetValue = if (!synced || isActive) 1f else LYRIC_INACTIVE_SCALE,
        animationSpec = if (smoothMotion) spring(dampingRatio = 0.72f, stiffness = 340f) else snap(),
        label = "lyricRowScale"
    )
    // Depth of field: the sung line is sharp, the next comes into focus as it nears, the rest stay soft.
    val focusTarget = when {
        !blurOn || isActive -> 0f
        isNext -> LYRIC_BLUR_NEAR_DP
        isPast -> LYRIC_BLUR_PAST_DP
        else -> LYRIC_BLUR_FAR_DP
    }
    val focus = animateFloatAsState(
        targetValue = focusTarget,
        animationSpec = if (isActive) snap() else tween(if (focusTarget > 0f) 420 else 260, easing = FastOutSlowInEasing),
        label = "lyricRowFocus"
    )
    val secondVoice = line.agent == "v2"
    val textAlign = if (secondVoice) TextAlign.End else TextAlign.Start
    val blank = line.text.isBlank()
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .graphicsLayer {
                val s = scale.value
                scaleX = s
                scaleY = s
                transformOrigin = TransformOrigin(if (secondVoice) 1f else 0f, 0.5f)
                var blurDp = focus.value
                if (isNext && blurDp > 0f && line.timeMs >= 0L) {
                    // The next line comes into focus over the last moments before it is sung.
                    blurDp *= ((line.timeMs - positionProvider()) / LYRIC_FOCUS_LEAD_MS.toFloat()).coerceIn(0f, 1f)
                }
                val radius = blurDp.dp.toPx()
                renderEffect = if (radius >= 0.5f) BlurEffect(radius, radius, TileMode.Decal) else null
            }
            .then(
                if (isActive) {
                    Modifier.lyricInterlude(line, index, nextStart, secondVoice, blank, ink, positionProvider)
                } else {
                    Modifier
                }
            )
            .clickable(
                interactionSource = null,
                indication = null,
                enabled = synced && line.timeMs >= 0L,
                onClickLabel = "Play from this line",
                onClick = onSeek
            )
            .padding(horizontal = LyricLinePadding, vertical = 5.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        if (blank) {
            Spacer(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(if (synced) 14.dp else 8.dp)
            )
        } else {
            LyricSweepText(
                line = line,
                nextLineStartMs = nextStart,
                positionProvider = positionProvider,
                isActive = isActive,
                isPast = isPast,
                motionStyle = motionStyle,
                reduceMotion = !smoothMotion,
                baseStyle = lineStyle,
                litColor = ink.lit,
                unlitActiveColor = ink.unlit,
                inactiveColor = if (synced) ink.future else ink.plain,
                pastColor = ink.past,
                textAlign = textAlign,
                useSerif = true,
                sweepAllSyncedLines = true,
                expressiveWave = false,
                spotlightColor = ink.spotlight,
                modifier = Modifier.fillMaxWidth()
            )
        }
        if (!romanized.isNullOrBlank()) {
            Text(
                text = romanized,
                style = romanStyle,
                color = if (isActive || !synced) ink.romanLit else ink.roman,
                textAlign = textAlign,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

/**
 * Three dots under the sung line while the voice rests, filling one by one until the next line comes
 * (over the first line while the record plays in, and across a blank line). They are drawn in the
 * gap between lines, outside the row, so they never move the card's lines.
 */
private fun Modifier.lyricInterlude(
    line: LyricLine,
    index: Int,
    nextLineStartMs: Long,
    alignEnd: Boolean,
    blank: Boolean,
    ink: LyricInk,
    positionProvider: () -> Long
): Modifier = drawWithContent {
    drawContent()
    val pos = positionProvider()
    val rest = lyricInterludeAt(line, index, nextLineStartMs, pos) ?: return@drawWithContent
    val span = (rest.endMs - rest.startMs).coerceAtLeast(1L).toFloat()
    val progress = ((pos - rest.startMs) / span).coerceIn(0f, 1f)
    val fade = ((pos - rest.startMs) / 320f).coerceIn(0f, 1f) * ((rest.endMs - pos) / 240f).coerceIn(0f, 1f)
    if (fade <= 0.01f) return@drawWithContent
    val radius = 2.6.dp.toPx()
    val step = 11.dp.toPx()
    val inset = LyricLinePadding.toPx() + radius
    val y = when {
        blank -> size.height / 2f
        rest.beforeLine -> -4.dp.toPx()
        else -> size.height + 2.dp.toPx()
    }
    // They breathe gently with the music while they wait.
    val breath = 1f + 0.07f * sin(pos / 560.0 * 2.0 * PI).toFloat()
    for (i in 0 until 3) {
        val x = if (alignEnd) size.width - inset - (2 - i) * step else inset + i * step
        val center = Offset(x, y)
        drawCircle(color = ink.ring, radius = radius, center = center, alpha = fade)
        val fill = (progress * 3f - i).coerceIn(0f, 1f)
        if (fill > 0f) {
            drawCircle(
                color = ink.lamp,
                radius = radius * (0.5f + 0.5f * fill) * breath,
                center = center,
                alpha = fade * fill
            )
        }
    }
}

/** A rest in the singing, [startMs] to [endMs]. [beforeLine] marks the lead-in before the first line. */
internal data class LyricInterlude(val startMs: Long, val endMs: Long, val beforeLine: Boolean)

/**
 * The rest the record is in at [positionMs] around [line], the line being sung at [index], or null
 * while the voice carries on. Before the first line it is the lead-in; after a line it runs from when
 * its words have been sung to when the next line starts. Rests shorter than [LYRIC_MIN_INTERLUDE_MS]
 * are left alone.
 */
internal fun lyricInterludeAt(
    line: LyricLine,
    index: Int,
    nextLineStartMs: Long,
    positionMs: Long
): LyricInterlude? {
    if (line.timeMs < 0L) return null
    if (positionMs < line.timeMs) {
        return if (index == 0 && line.timeMs >= LYRIC_MIN_INTERLUDE_MS) {
            LyricInterlude(startMs = 0L, endMs = line.timeMs, beforeLine = true)
        } else {
            null
        }
    }
    if (nextLineStartMs <= line.timeMs) return null
    val start = if (line.text.isBlank()) line.timeMs else lyricVocalEndMs(line, nextLineStartMs)
    if (nextLineStartMs - start < LYRIC_MIN_INTERLUDE_MS) return null
    if (positionMs < start || positionMs >= nextLineStartMs) return null
    return LyricInterlude(startMs = start, endMs = nextLineStartMs, beforeLine = false)
}

/**
 * When the words of [line] have been sung. Word timing says so outright, and so does an end the line
 * carries before the next line starts. An end reaching the next line was only inferred from it, so a
 * line like that is paced the way its sweep is (see [LyricsTimingEngine.computeFocusCharOffset]).
 */
internal fun lyricVocalEndMs(line: LyricLine, nextLineStartMs: Long): Long {
    val lastWord = line.words.lastOrNull()
    if (lastWord != null) {
        return if (lastWord.endMs > lastWord.startMs) lastWord.endMs else lastWord.startMs + 600L
    }
    if (line.endTimeMs > line.timeMs && (nextLineStartMs <= line.timeMs || line.endTimeMs < nextLineStartMs)) {
        return line.endTimeMs
    }
    val span = nextLineStartMs - line.timeMs
    return line.timeMs + if (span > 5_000L) minOf(span, maxOf(2_400L, line.text.length * 135L)) else span
}

/**
 * One word of a sung line as the card sets it: its text with the space after it, when it is sung, and
 * how far it swells while held. A word timed in syllables keeps each syllable's timing, so its ink runs
 * at the pace it is sung.
 */
internal class LyricToken(
    val text: String,
    val startMs: Long,
    val endMs: Long,
    val swell: Float,
    private val pieceEnds: IntArray = intArrayOf(text.length),
    private val pieceStartsMs: LongArray = longArrayOf(startMs),
    private val pieceEndsMs: LongArray = longArrayOf(endMs)
) {
    /** How much of the word is inked at [positionMs], from 0 to 1, counted in letters. */
    fun inkAt(positionMs: Long): Float {
        if (positionMs <= startMs) return 0f
        if (positionMs >= endMs) return 1f
        var letters = 0f
        var from = 0
        for (i in pieceEnds.indices) {
            val span = (pieceEndsMs[i] - pieceStartsMs[i]).coerceAtLeast(1L)
            letters += (pieceEnds[i] - from) * ((positionMs - pieceStartsMs[i]).toFloat() / span).coerceIn(0f, 1f)
            from = pieceEnds[i]
        }
        return (letters / text.length.coerceAtLeast(1)).coerceIn(0f, 1f)
    }

    /** How far the word has swelled at [positionMs], from 0 to 1. It grows early in the word and stays. */
    fun growAt(positionMs: Long): Float {
        if (swell <= 0f || positionMs <= startMs) return 0f
        val grow = ((endMs - startMs) * 0.45f).coerceIn(260f, 560f)
        val x = 1f - ((positionMs - startMs) / grow).coerceIn(0f, 1f)
        return 1f - x * x * x
    }

    /** How warmly a held word glows at [positionMs]: while it is sung, dying away once it ends. */
    fun glowAt(positionMs: Long): Float {
        if (swell <= 0f || positionMs <= startMs) return 0f
        return growAt(positionMs) * (1f - ((positionMs - endMs) / 380f).coerceIn(0f, 1f))
    }
}

/**
 * Splits [line] into the words the card inks one by one. Word timing is used as given, syllables
 * joined into their words, and held words swell (see [lyricWordSwells]). A line timed only at its start
 * is paced across its words by their length, and its last word swells as the phrase closes. With
 * [swellOn] false nothing swells.
 */
internal fun lyricTokens(line: LyricLine, nextLineStartMs: Long, swellOn: Boolean = true): List<LyricToken> {
    val timed = line.words.filter { it.text.isNotEmpty() }
    if (timed.isNotEmpty()) return wordTimedTokens(timed, swellOn)
    if (line.timeMs < 0L) return emptyList()
    val parts = Regex("\\s*\\S+\\s*").findAll(line.text).map { it.value }.toList()
    if (parts.isEmpty()) return emptyList()
    val start = line.timeMs
    val next = if (nextLineStartMs > start) nextLineStartMs else start + maxOf(2_400L, line.text.length * 135L)
    val end = lyricVocalEndMs(line, next).coerceAtLeast(start + 1L)
    val weights = parts.map { it.trim().length + 1L }
    val total = weights.sum()
    var done = 0L
    return parts.mapIndexed { i, text ->
        val s = start + (end - start) * done / total
        done += weights[i]
        val e = start + (end - start) * done / total
        LyricToken(text, s, e, if (swellOn && i == parts.lastIndex) LYRIC_PHRASE_END_SWELL else 0f)
    }
}

/** Joins timed syllables into words, a word ending where its text ends in a space, and finds the held ones. */
private fun wordTimedTokens(pieces: List<LyricWord>, swellOn: Boolean): List<LyricToken> {
    val texts = ArrayList<String>()
    val ends = ArrayList<IntArray>()
    val starts = ArrayList<LongArray>()
    val stops = ArrayList<LongArray>()
    var i = 0
    while (i < pieces.size) {
        val text = StringBuilder()
        val pieceEnds = ArrayList<Int>()
        val pieceStarts = ArrayList<Long>()
        val pieceStops = ArrayList<Long>()
        var j = i
        while (j < pieces.size) {
            val piece = pieces[j]
            if (j > i && piece.text.first().isWhitespace()) break
            text.append(piece.text)
            pieceEnds += text.length
            pieceStarts += piece.startMs
            pieceStops += if (piece.endMs > piece.startMs) piece.endMs else piece.startMs + 300L
            j++
            if (piece.text.last().isWhitespace()) break
        }
        texts += text.toString()
        ends += pieceEnds.toIntArray()
        starts += pieceStarts.toLongArray()
        stops += pieceStops.toLongArray()
        i = j
    }
    val wordStarts = LongArray(texts.size) { starts[it].first() }
    val wordEnds = LongArray(texts.size) { k -> stops[k].maxOrNull() ?: wordStarts[k] }
    val swells = if (swellOn) {
        lyricWordSwells(wordStarts, wordEnds, IntArray(texts.size) { k -> texts[k].count { !it.isWhitespace() } })
    } else {
        FloatArray(texts.size)
    }
    return texts.indices.map { k ->
        LyricToken(texts[k], wordStarts[k], wordEnds[k], swells[k], ends[k], starts[k], stops[k])
    }
}

/**
 * How far each word of a line swells, from when it is sung ([startsMs] to [endsMs]) and its [letters].
 * The word the singer holds longest for its length swells, the longer the more, and one more word held
 * clearly longer may join it; the rest keep their size. Short or quickly sung words never swell.
 */
internal fun lyricWordSwells(startsMs: LongArray, endsMs: LongArray, letters: IntArray): FloatArray {
    val count = startsMs.size
    val swells = FloatArray(count)
    val pace = FloatArray(count) { (endsMs[it] - startsMs[it]).toFloat() / maxOf(letters[it], 2) }
    fun swellFor(p: Float) = LYRIC_SWELL_MIN +
        (LYRIC_SWELL_MAX - LYRIC_SWELL_MIN) * ((p - LYRIC_HELD_MS_PER_LETTER) / 250f).coerceIn(0f, 1f)
    var first = -1
    for (i in 0 until count) {
        if (letters[i] == 0 || endsMs[i] - startsMs[i] < LYRIC_HELD_WORD_MS || pace[i] < LYRIC_HELD_MS_PER_LETTER) continue
        if (first < 0 || pace[i] > pace[first]) first = i
    }
    if (first < 0) return swells
    swells[first] = swellFor(pace[first])
    var second = -1
    for (i in 0 until count) {
        if (i == first || letters[i] == 0) continue
        if (endsMs[i] - startsMs[i] < LYRIC_SECOND_HELD_MS || pace[i] < LYRIC_SECOND_MS_PER_LETTER) continue
        if (second < 0 || pace[i] > pace[second]) second = i
    }
    if (second >= 0) swells[second] = swellFor(pace[second]) * 0.9f
    return swells
}

/**
 * Whether [text] can be set word by word: scripts that break lines at spaces and run left to right.
 * Others keep the whole-line sweep.
 */
internal fun canSetWordByWord(text: String): Boolean {
    if (text.isBlank()) return false
    var i = 0
    while (i < text.length) {
        val cp = text.codePointAt(i)
        val dir = Character.getDirectionality(cp)
        if (dir == Character.DIRECTIONALITY_RIGHT_TO_LEFT || dir == Character.DIRECTIONALITY_RIGHT_TO_LEFT_ARABIC) return false
        when (Character.UnicodeScript.of(cp)) {
            Character.UnicodeScript.HAN, Character.UnicodeScript.HIRAGANA, Character.UnicodeScript.KATAKANA,
            Character.UnicodeScript.THAI, Character.UnicodeScript.LAO, Character.UnicodeScript.KHMER,
            Character.UnicodeScript.MYANMAR, Character.UnicodeScript.TIBETAN -> return false
            else -> Unit
        }
        i += Character.charCount(cp)
    }
    return true
}

/** Where the words of a word-by-word line sit, measured once for each width. */
private class WordSetting(private val tokens: List<LyricToken>) {
    var layouts: List<TextLayoutResult> = emptyList()
        private set
    var rows = 0
        private set
    var rowStart = IntArray(1)
        private set
    var rowTop = FloatArray(0)
        private set
    var height = 0
        private set
    val x = FloatArray(tokens.size)
    val lit = FloatArray(tokens.size)
    val scale = FloatArray(tokens.size)
    private var measuredWidth = -1

    fun measure(measurer: TextMeasurer, style: TextStyle, maxWidth: Int) {
        if (maxWidth == measuredWidth && layouts.size == tokens.size) return
        measuredWidth = maxWidth
        val constraints = Constraints(maxWidth = maxWidth.coerceAtLeast(1))
        layouts = tokens.map { token ->
            measurer.measure(stylizeScriptText(token.text, useSerif = true), style = style, constraints = constraints)
        }
        // Rows break as if every held word had already swelled, so a swelling word never jumps a row.
        val starts = ArrayList<Int>()
        var used = 0f
        for (i in tokens.indices) {
            val w = layouts[i].size.width * (1f + tokens[i].swell)
            if (i == 0 || (used > 0f && used + w > maxWidth)) {
                starts += i
                used = 0f
            }
            used += w
        }
        rows = starts.size
        rowStart = IntArray(rows + 1) { if (it < rows) starts[it] else tokens.size }
        rowTop = FloatArray(rows)
        var top = 0f
        for (r in 0 until rows) {
            var h = 0
            // A held word grows up from its baseline, so its row keeps that much room above it.
            var lift = 0f
            for (i in rowStart[r] until rowStart[r + 1]) {
                h = maxOf(h, layouts[i].size.height)
                lift = maxOf(lift, tokens[i].swell * layouts[i].firstBaseline * 0.78f)
            }
            top += lift
            rowTop[r] = top
            top += h
        }
        height = ceil(top).toInt()
    }
}

/**
 * A sung line set word by word. Ink runs through each word as it is sung, letter by letter, and a held
 * word swells as it is sung and stays large, pushing the words after it along, warmed from behind by
 * the lamp at night while it is held. Timing is read only while drawing, so following the song never
 * recomposes the line.
 */
@Composable
private fun LyricWordLine(
    tokens: List<LyricToken>,
    style: TextStyle,
    alignEnd: Boolean,
    ink: LyricInk,
    positionProvider: () -> Long,
    modifier: Modifier = Modifier,
    litColor: Color = ink.lit,
    waitingColor: Color = ink.unlit
) {
    val measurer = rememberTextMeasurer(cacheSize = 32)
    val setting = remember(tokens, style) { WordSetting(tokens) }
    Spacer(
        modifier = modifier
            .fillMaxWidth()
            .layout { measurable, constraints ->
                val width = constraints.maxWidth
                setting.measure(measurer, style, width)
                val placeable = measurable.measure(Constraints.fixed(width, setting.height))
                layout(width, setting.height) { placeable.place(0, 0) }
            }
            .drawWithCache {
                val feather = 18.dp.toPx()
                val pad = 10.dp.toPx()
                val glow = ink.wordGlow
                onDrawBehind {
                    val count = setting.layouts.size
                    if (count == 0 || count != tokens.size) return@onDrawBehind
                    val pos = positionProvider()
                    val xs = setting.x
                    val lits = setting.lit
                    val scales = setting.scale
                    for (i in 0 until count) {
                        lits[i] = tokens[i].inkAt(pos)
                        scales[i] = 1f + tokens[i].swell * tokens[i].growAt(pos)
                    }
                    for (row in 0 until setting.rows) {
                        val from = setting.rowStart[row]
                        val to = setting.rowStart[row + 1]
                        var rowWidth = 0f
                        for (i in from until to) rowWidth += setting.layouts[i].size.width * scales[i]
                        var cursor = if (alignEnd) (size.width - rowWidth).coerceAtLeast(0f) else 0f
                        for (i in from until to) {
                            xs[i] = cursor
                            cursor += setting.layouts[i].size.width * scales[i]
                        }
                        val top = setting.rowTop[row]
                        for (i in from until to) {
                            val layout = setting.layouts[i]
                            val sc = scales[i]
                            val baseline = Offset(xs[i], top + layout.firstBaseline)
                            if (glow.alpha > 0f) {
                                val amount = tokens[i].glowAt(pos)
                                if (amount > 0.01f) {
                                    val w = layout.size.width * sc
                                    val c = Offset(xs[i] + w * 0.45f, baseline.y - layout.firstBaseline * 0.36f * sc)
                                    val r = w * 0.6f + pad
                                    withTransform({ scale(1f, 0.5f, c) }) {
                                        drawCircle(
                                            brush = Brush.radialGradient(listOf(glow, glow.copy(alpha = 0f)), center = c, radius = r),
                                            radius = r,
                                            center = c,
                                            alpha = amount
                                        )
                                    }
                                }
                            }
                            val lit = lits[i]
                            val topLeft = Offset(xs[i], top)
                            withTransform({ if (sc != 1f) scale(sc, sc, baseline) }) {
                                when {
                                    lit >= 1f -> drawText(layout, color = litColor, topLeft = topLeft)
                                    lit <= 0f -> drawText(layout, color = waitingColor, topLeft = topLeft)
                                    else -> {
                                        // Ink runs into the word up to the voice, its edge soft over a letter or so.
                                        val head = layout.size.width * lit
                                        drawText(
                                            layout,
                                            brush = Brush.horizontalGradient(
                                                listOf(litColor, waitingColor),
                                                startX = head - feather * 0.5f,
                                                endX = head + feather * 0.5f
                                            ),
                                            topLeft = topLeft,
                                            // A word's paint keeps the alpha of its last solid draw (the faint
                                            // waiting grey) unless told otherwise, which inked the sung letters
                                            // grey until the word ended and snapped to full ink.
                                            alpha = 1f
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
    )
}

/** A line of the stage, with any background voices sung against it set small beneath it. */
@Immutable
internal class StageLine(val line: LyricLine, val backing: List<LyricLine>)

/** The timed lines of a sheet as the stage sings them, each background voice under the line before it. */
internal fun lyricStageLines(lyrics: List<LyricLine>): List<StageLine> {
    val lines = ArrayList<StageLine>(lyrics.size)
    for (line in lyrics) {
        if (line.timeMs < 0L) continue
        if (line.isBackground && lines.isNotEmpty()) {
            val host = lines[lines.lastIndex]
            lines[lines.lastIndex] = StageLine(host.line, host.backing + line)
        } else {
            lines += StageLine(line, emptyList())
        }
    }
    return lines
}

/** When stage line [index] has been sung, its background voices included. */
private fun stageVocalEndMs(lines: List<StageLine>, index: Int): Long {
    val stage = lines[index]
    val next = lines.getOrNull(index + 1)?.line?.timeMs ?: -1L
    var end = lyricVocalEndMs(stage.line, next)
    for (voice in stage.backing) end = maxOf(end, lyricVocalEndMs(voice, next))
    return end
}

/**
 * Which stage line holds the stage at [positionMs]: the line being sung, or the first line while the
 * record plays in. A line keeps the stage a moment into the next line's start while its own last word
 * ends, up to [LYRIC_FOCUS_HOLD_MS], so it is not swept away mid-word.
 */
internal fun lyricStageFocus(lines: List<StageLine>, positionMs: Long): Int {
    if (lines.isEmpty()) return -1
    val sung = lines.indexOfLast { it.line.timeMs <= positionMs }
    if (sung <= 0) return 0
    return if (positionMs < lyricStageFocusStartMs(lines, sung)) sung - 1 else sung
}

/** When stage line [index] takes the stage (see [lyricStageFocus]). */
internal fun lyricStageFocusStartMs(lines: List<StageLine>, index: Int): Long {
    val stage = lines.getOrNull(index) ?: return 0L
    val start = stage.line.timeMs
    if (index == 0) return start
    return start + (stageVocalEndMs(lines, index - 1) - start).coerceIn(0L, LYRIC_FOCUS_HOLD_MS)
}

private fun easeOutCubic(t: Float): Float {
    val x = 1f - t
    return 1f - x * x * x
}

/**
 * Top y-offset of the sung line inside a stage of [stageHeight] px. Centers [activeHeight] around
 * [LYRIC_STAGE_ANCHOR] of the stage so the lower half stays balanced above the credit line, while
 * reserving room below for [nextHeight] (plus [gapPx] and [bottomPadPx]) so neither line clips.
 */
internal fun lyricStageAnchorTop(
    stageHeight: Int,
    activeHeight: Int,
    nextHeight: Int,
    gapPx: Int,
    bottomPadPx: Int
): Int {
    val centered = (stageHeight * LYRIC_STAGE_ANCHOR - activeHeight * 0.5f).roundToInt()
    val needed = activeHeight + (if (nextHeight > 0) gapPx + nextHeight else 0) + bottomPadPx
    val maxTop = (stageHeight - needed).coerceAtLeast(0)
    return centered.coerceIn(0, maxTop)
}

/**
 * A timed sheet sung on the card the way a singer reads it. The sung line stands large on the stage,
 * its words inking in as they are sung, a held word swelling and, at night, glowing under the lamp.
 * The next line comes in soft below just before it is sung; then the lines move up together, the
 * sung one blurring away above while the new one comes into focus in its place. Following the song is
 * read only while drawing, so playing never recomposes the card; only a new line taking the stage does.
 */
@Composable
private fun LyricStage(
    lyrics: List<LyricLine>,
    live: Boolean,
    ink: LyricInk,
    positionProvider: () -> Long,
    isPlaying: Boolean,
    romanizationEnabled: Boolean,
    smoothMotion: Boolean,
    onSeekToLyricMs: (Long) -> Unit
) {
    val typo = LocalShabekiTypography.current
    val haptic = LocalHapticFeedback.current
    val lines = remember(lyrics) { lyricStageLines(lyrics) }
    if (lines.isEmpty()) return
    val focusState = remember(lines, positionProvider) {
        derivedStateOf { lyricStageFocus(lines, positionProvider()) }
    }
    val focus = focusState.value
    // Each line's height and the stage height as last set, for seamless line-to-line transitions.
    val heights = remember(lines) { IntArray(lines.size) }
    val stageHeight = remember { IntArray(1) }
    // Lines that join after the stage is up (after a seek, say) fade in rather than appear.
    val opened = remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { opened.value = true }
    val lampLevel = animateFloatAsState(
        targetValue = if (isPlaying && live) 1f else 0.45f,
        animationSpec = tween(500),
        label = "stageLamp"
    )
    // Sung lines are set in Newsreader bold, the card's own serif cut for display.
    val lineStyle = remember(typo) {
        typo.editorialSubhead.copy(
            fontFamily = NewsreaderDisplayBoldFamily,
            fontSize = 32.sp,
            lineHeight = 41.sp,
            fontWeight = FontWeight.Bold
        )
    }
    val backingStyle = remember(typo) {
        typo.editorialSubhead.copy(
            fontSize = 19.sp,
            lineHeight = 25.sp,
            fontWeight = FontWeight.Normal,
            fontStyle = FontStyle.Italic
        )
    }
    val romanStyle = remember(typo) {
        typo.body.copy(fontSize = 14.sp, lineHeight = 19.sp, fontStyle = FontStyle.Italic)
    }
    val blurOn = smoothMotion && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    val density = LocalDensity.current
    val gapPx = with(density) { LyricStageGap.roundToPx() }
    val bottomPadPx = with(density) { LyricStageBottomClearance.roundToPx() }
    val first = (focus - 2).coerceAtLeast(0)
    val last = (focus + 1).coerceAtMost(lines.lastIndex)

    Layout(
        modifier = Modifier
            .fillMaxSize()
            .drawWithCache {
                val w = size.width
                val h = size.height
                // The lamp is a wide, low pool round the sung line.
                val lampCenter = Offset(w * 0.4f, h * LYRIC_STAGE_ANCHOR)
                val lampRadius = (w * 0.64f).coerceAtLeast(1f)
                val verticalRoom = minOf(
                    lampCenter.y + 24.dp.toPx(),
                    (h - lampCenter.y).coerceAtLeast(0f) + 24.dp.toPx()
                )
                val squash = (minOf(lampRadius * 0.5f, verticalRoom) / lampRadius).coerceIn(0.05f, 1f)
                val lampBrush = Brush.radialGradient(
                    0f to ink.lamp.copy(alpha = ink.lampAlpha),
                    0.5f to ink.lamp.copy(alpha = ink.lampAlpha * 0.4f),
                    1f to ink.lamp.copy(alpha = 0f),
                    center = lampCenter,
                    radius = lampRadius
                )
                onDrawWithContent {
                    scale(scaleX = 1f, scaleY = squash, pivot = lampCenter) {
                        drawCircle(brush = lampBrush, radius = lampRadius, center = lampCenter, alpha = lampLevel.value)
                    }
                    // Only the foot cuts: a sung line lifts off the stage into the cover as it fades,
                    // and nothing past the next line is ever shown.
                    clipRect(left = -w, top = -h, right = 2f * w, bottom = h) {
                        this@onDrawWithContent.drawContent()
                    }
                }
            },
        content = {
            for (k in first..last) {
                key(k) {
                    val appear = remember { Animatable(if (opened.value) 0f else 1f) }
                    LaunchedEffect(Unit) {
                        if (appear.value < 1f) appear.animateTo(1f, tween(240, easing = FastOutSlowInEasing))
                    }
                    StageLineBlock(
                        stage = lines[k],
                        index = k,
                        nextStartMs = lines.getOrNull(k + 1)?.line?.timeMs ?: -1L,
                        isFocus = k == focus,
                        isPast = k < focus,
                        ink = ink,
                        lineStyle = lineStyle,
                        backingStyle = backingStyle,
                        romanStyle = romanStyle,
                        smoothMotion = smoothMotion,
                        romanizationEnabled = romanizationEnabled,
                        positionProvider = positionProvider,
                        onSeek = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onSeekToLyricMs(lines[k].line.timeMs)
                        },
                        modifier = Modifier.graphicsLayer {
                            val f = focusState.value
                            val pos = positionProvider()
                            // The lines move up together as a line takes the stage: they start where they
                            // stood before it, the line leaving still in its place, and settle quickly.
                            val p = if (smoothMotion) {
                                ((pos - lyricStageFocusStartMs(lines, f)) / LYRIC_STAGE_SLIDE_MS).coerceIn(0f, 1f)
                            } else {
                                1f
                            }
                            val rise = if (f >= 1) {
                                val sh = stageHeight[0]
                                val prevTop = lyricStageAnchorTop(sh, heights[f - 1], heights[f], gapPx, bottomPadPx)
                                val curNextH = if (f + 1 < lines.size) heights[f + 1] else 0
                                val curTop = lyricStageAnchorTop(sh, heights[f], curNextH, gapPx, bottomPadPx)
                                (prevTop - curTop + heights[f - 1] + gapPx).toFloat()
                            } else {
                                0f
                            }
                            translationY = rise * (1f - easeOutCubic(p))
                            var fade = appear.value
                            val blurDp: Float
                            when {
                                k == f -> blurDp = LYRIC_STAGE_NEXT_BLUR_DP * (1f - easeOutCubic(p))
                                k < f -> {
                                    // A sung line blurs away above as the next one takes its place.
                                    val gone = ((pos - lyricStageFocusStartMs(lines, k + 1)) / LYRIC_STAGE_EXIT_MS).coerceIn(0f, 1f)
                                    fade *= 1f - gone
                                    blurDp = LYRIC_STAGE_EXIT_BLUR_DP * gone
                                }
                                else -> {
                                    // The next line comes in soft just before it is sung.
                                    val come = ((pos - (lines[k].line.timeMs - LYRIC_STAGE_PREROLL_MS)) / LYRIC_STAGE_PREROLL_FADE_MS)
                                        .coerceIn(0f, 1f)
                                    fade *= come
                                    blurDp = LYRIC_STAGE_ENTER_BLUR_DP + (LYRIC_STAGE_NEXT_BLUR_DP - LYRIC_STAGE_ENTER_BLUR_DP) * come
                                }
                            }
                            alpha = fade
                            val radius = if (blurOn && fade > 0.01f) (blurDp.dp.toPx() * 2f).roundToInt() / 2f else 0f
                            renderEffect = if (radius >= 0.5f) BlurEffect(radius, radius, TileMode.Decal) else null
                        }
                    )
                }
            }
        }
    ) { measurables, constraints ->
        val width = constraints.maxWidth
        val height = constraints.maxHeight
        stageHeight[0] = height
        val child = Constraints(minWidth = width, maxWidth = width)
        val placeables = measurables.map { it.measure(child) }
        for (i in placeables.indices) heights[first + i] = placeables[i].height
        val tops = IntArray(placeables.size)
        if (placeables.isNotEmpty()) {
            // Center the active line around the stage anchor while keeping the next line inside the stage.
            val slot = (focus - first).coerceIn(0, placeables.lastIndex)
            val nextHeight = placeables.getOrNull(slot + 1)?.height ?: 0
            tops[slot] = lyricStageAnchorTop(
                stageHeight = height,
                activeHeight = placeables[slot].height,
                nextHeight = nextHeight,
                gapPx = gapPx,
                bottomPadPx = bottomPadPx
            )
            for (i in slot + 1 until placeables.size) tops[i] = tops[i - 1] + placeables[i - 1].height + gapPx
            for (i in slot - 1 downTo 0) tops[i] = tops[i + 1] - gapPx - placeables[i].height
        }
        layout(width, height) {
            placeables.forEachIndexed { i, placeable -> placeable.place(0, tops[i]) }
        }
    }
}

/** One line on the stage: its words, any background voices under it, and its romanized reading. */
@Composable
private fun StageLineBlock(
    stage: StageLine,
    index: Int,
    nextStartMs: Long,
    isFocus: Boolean,
    isPast: Boolean,
    ink: LyricInk,
    lineStyle: TextStyle,
    backingStyle: TextStyle,
    romanStyle: TextStyle,
    smoothMotion: Boolean,
    romanizationEnabled: Boolean,
    positionProvider: () -> Long,
    onSeek: () -> Unit,
    modifier: Modifier = Modifier
) {
    val line = stage.line
    val blank = line.text.isBlank()
    val secondVoice = line.agent == "v2"
    val textAlign = if (secondVoice) TextAlign.End else TextAlign.Start
    val tokens = remember(line, nextStartMs, smoothMotion) {
        if (!blank && canSetWordByWord(line.text)) lyricTokens(line, nextStartMs, swellOn = smoothMotion) else emptyList()
    }
    val wordStyle = remember(lineStyle, line.text) { lineStyle.forScript(line.text, useSerif = true) }
    val voices = remember(stage.backing, backingStyle) {
        stage.backing.map { voice ->
            Triple(
                voice,
                if (canSetWordByWord(voice.text)) lyricTokens(voice, -1L, swellOn = false) else emptyList(),
                backingStyle.forScript(voice.text, useSerif = true)
            )
        }
    }
    val romanized = remember(line.text, line.transliteration, romanizationEnabled) {
        if (!romanizationEnabled || blank) null else line.transliteration ?: LyricsTransliterator.transliterateLine(line.text)
    }
    Column(
        modifier = modifier
            .fillMaxWidth()
            .then(
                if (isFocus) {
                    Modifier.lyricInterlude(line, index, nextStartMs, secondVoice, blank, ink, positionProvider)
                } else {
                    Modifier
                }
            )
            .clickable(
                interactionSource = null,
                indication = null,
                onClickLabel = "Play from this line",
                onClick = onSeek
            )
            .padding(horizontal = LyricLinePadding),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        when {
            blank -> Spacer(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(28.dp)
            )
            tokens.isNotEmpty() -> LyricWordLine(
                tokens = tokens,
                style = wordStyle,
                alignEnd = secondVoice,
                ink = ink,
                positionProvider = positionProvider
            )
            else -> LyricSweepText(
                line = line,
                nextLineStartMs = nextStartMs,
                positionProvider = positionProvider,
                isActive = isFocus,
                isPast = isPast,
                motionStyle = if (smoothMotion) LyricsMotionStyle.SMOOTH else LyricsMotionStyle.STATIC,
                reduceMotion = !smoothMotion,
                baseStyle = lineStyle,
                litColor = ink.lit,
                unlitActiveColor = ink.unlit,
                inactiveColor = ink.unlit,
                pastColor = ink.lit,
                textAlign = textAlign,
                useSerif = true,
                sweepAllSyncedLines = true,
                expressiveWave = false,
                spotlightColor = ink.spotlight,
                modifier = Modifier.fillMaxWidth()
            )
        }
        for ((voice, voiceTokens, voiceStyle) in voices) {
            if (voiceTokens.isNotEmpty()) {
                LyricWordLine(
                    tokens = voiceTokens,
                    style = voiceStyle,
                    alignEnd = secondVoice,
                    ink = ink,
                    positionProvider = positionProvider
                )
            } else {
                Text(
                    text = voice.text,
                    style = voiceStyle,
                    color = ink.unlit,
                    textAlign = textAlign,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
        if (!romanized.isNullOrBlank()) {
            Text(
                text = romanized,
                style = romanStyle,
                color = ink.romanLit,
                textAlign = textAlign,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

/** Previous, play and next: three ivory keys in a bed, play latched down with its lamp lit while it plays. */
@Composable
private fun LyricTransport(
    isPlaying: Boolean,
    isBuffering: Boolean,
    onSkipPrevious: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onSkipNext: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalShabekiColors.current
    val parts = currentPartColors()
    Row(
        modifier = modifier
            .fillMaxWidth()
            .keyBed(parts, cornerRadius = 8.dp)
            .padding(start = 7.dp, end = 7.dp, top = 6.dp, bottom = 9.dp),
        horizontalArrangement = Arrangement.spacedBy(5.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        ShabekiKey(
            onClick = onSkipPrevious,
            modifier = Modifier.width(76.dp),
            depth = TransportKeyDepth,
            minFaceHeight = LyricKeyFace,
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
                .shabekiBufferingAura(isBuffering = isBuffering, color = colors.lamp, cornerRadius = 4.dp),
            latched = isPlaying || isBuffering,
            lamp = isPlaying,
            depth = TransportKeyDepth,
            minFaceHeight = LyricKeyFace,
            contentPadding = PaddingValues(0.dp),
            onClickLabel = when {
                isPlaying -> "Pause"
                isBuffering -> "Pause buffering"
                else -> "Play"
            }
        ) {
            ShabekiPlayPauseIcon(
                isPlaying = isPlaying,
                isBuffering = isBuffering,
                tint = LocalContentColor.current,
                size = 24.dp,
                labelPrefix = "lyricPlayPauseMorph"
            )
        }
        ShabekiKey(
            onClick = onSkipNext,
            modifier = Modifier.width(76.dp),
            depth = TransportKeyDepth,
            minFaceHeight = LyricKeyFace,
            contentPadding = PaddingValues(top = 6.dp)
        ) {
            Icon(
                imageVector = ShabekiIcons.SkipNext,
                contentDescription = "Next track",
                modifier = Modifier.size(22.dp)
            )
        }
    }
}
