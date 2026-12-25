package com.shabeki.player.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.shabeki.player.BuildConfig
import com.shabeki.player.R
import com.shabeki.player.audio.LiveLyricsNotificationManager
import com.shabeki.player.data.model.AcousticsState
import com.shabeki.player.data.model.AudioGearProfile
import com.shabeki.player.data.model.BookItem
import com.shabeki.player.data.model.BookProgress
import com.shabeki.player.data.model.CacheSummary
import com.shabeki.player.data.model.CachedTrackInfo
import com.shabeki.player.data.model.CrossfeedConfig
import com.shabeki.player.data.model.DailyReadingStat
import com.shabeki.player.data.model.EightDRotationConfig
import com.shabeki.player.data.model.Surround3DConfig
import com.shabeki.player.data.model.ListenerProfile
import com.shabeki.player.data.model.ListeningLogEntry
import com.shabeki.player.data.model.MonoBassConfig
import com.shabeki.player.data.model.NavidromeConfig
import com.shabeki.player.data.model.OpdsFeedConfig
import com.shabeki.player.data.model.ReaderSurfaceTheme
import com.shabeki.player.data.model.ReplayGainMode
import com.shabeki.player.data.model.ScrobbleConfig
import com.shabeki.player.data.model.SettingsSection
import com.shabeki.player.data.model.SleepTimerOption
import com.shabeki.player.data.model.Stage3DPreset
import com.shabeki.player.data.model.Stage3DWallMaterial
import com.shabeki.player.data.model.SurfaceMode
import com.shabeki.player.data.model.TapeWarmthConfig
import com.shabeki.player.data.model.Track
import com.shabeki.player.data.model.VoiceClarityConfig
import com.shabeki.player.data.source.AppUpdatePhase
import com.shabeki.player.data.source.AppUpdateUiState
import com.shabeki.player.data.source.CacheLimitPolicy
import com.shabeki.player.data.source.CrashReportSummary
import com.shabeki.player.data.source.LedgerMonthLogs
import com.shabeki.player.data.source.MonthRecord
import com.shabeki.player.data.source.MonthlyLedgerEngine
import com.shabeki.player.data.source.RecordSession
import com.shabeki.player.ui.components.ShabekiIcons
import com.shabeki.player.ui.components.roomSurface
import com.shabeki.player.ui.components.ShabekiLedgerDivider
import com.shabeki.player.ui.reader.summarizeDailyReading
import com.shabeki.player.ui.theme.LocalShabekiColors
import com.shabeki.player.ui.theme.LocalShabekiTypography
import com.shabeki.player.ui.theme.NewsreaderFamily
import com.shabeki.player.ui.theme.forScript
import com.shabeki.player.ui.theme.stylizeScriptText
import com.shabeki.player.ui.components.PaperDialog
import com.shabeki.player.ui.components.PrintedButton
import com.shabeki.player.ui.components.ShabekiSwitch
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.LocalTextStyle
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import com.shabeki.player.ui.components.LampDot
import com.shabeki.player.ui.components.ShabekiKey
import com.shabeki.player.ui.components.currentPartColors
import com.shabeki.player.ui.components.keyBed
import com.shabeki.player.ui.components.ledgerSection
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.ui.draw.drawWithContent
import com.shabeki.player.ui.components.overlayRiseMotion
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import androidx.compose.animation.ExitTransition
import com.shabeki.player.ui.components.sharedAxisMotion

private val AUDIOBOOK_SPEEDS = listOf(0.85f, 1.0f, 1.25f, 1.5f, 2.0f)

private val BUNDLED_FONT_LICENSES = listOf(
    "Newsreader" to "licenses/Newsreader-OFL.txt",
    "IBM Plex Sans" to "licenses/IBMPlexSans-OFL.txt",
    "Space Mono" to "licenses/SpaceMono-OFL.txt",
    "Noto Serif Bengali" to "licenses/NotoSerifBengali-OFL.txt",
    "Hind Siliguri" to "licenses/HindSiliguri-OFL.txt"
)

private const val HRTF_CREDIT_ASSET = "licenses/MIT-KEMAR-HRTF.txt"

@Composable
fun SettingsScreen(
    section: SettingsSection,
    acoustics: AcousticsState,
    presets: List<String>,
    logs: List<ListeningLogEntry>,
    surfaceMode: SurfaceMode,
    totalLibraryCount: Int,
    localCount: Int,
    ytmCount: Int,
    hiResCount: Int,
    hasAudioPermission: Boolean,
    cacheSummary: CacheSummary,
    cachedTracks: List<CachedTrackInfo>,
    cachedBooksBytes: Long,
    playlistCount: Int,
    favoriteCount: Int,
    crossfadeSeconds: Int,
    sleepTimerOption: SleepTimerOption,
    sleepRemainingSec: Int?,
    readerTheme: ReaderSurfaceTheme,
    readerFontSizeSp: Int,
    measuredWpm: Int,
    dailyReadingStats: List<DailyReadingStat>,
    audiobookSpeed: Float,
    savedBookCount: Int,
    opdsFeeds: List<OpdsFeedConfig>,
    navidromeConfig: NavidromeConfig,
    navidromeStatusMessage: String?,
    streamCacheLimitMb: Int,
    streamCacheUsedBytes: Long,
    onSelectSection: (SettingsSection) -> Unit,
    onClose: () -> Unit,
    onSelectSurfaceMode: (SurfaceMode) -> Unit,
    onToggleEq: (Boolean) -> Unit,
    onToggleUsbBitPerfect: (Boolean) -> Unit,
    onSelectReplayGainMode: (ReplayGainMode) -> Unit,
    onBandLevelChange: (Int, Int) -> Unit,
    onApplyPreset: (String) -> Unit,
    onBassBoostChange: (Int) -> Unit,
    onSpeedAndPitchChange: (Float, Float) -> Unit,
    onRefreshDevices: () -> Unit,
    onCrossfadeChange: (Int) -> Unit,
    onSetSleepTimer: (SleepTimerOption) -> Unit,
    onUpdateLogNote: (Long, String) -> Unit,
    onRescanLocal: () -> Unit,
    onRemoveCachedTrack: (String) -> Unit,
    onClearYtmCache: () -> Unit,
    onClearBookCache: () -> Unit,
    onSetStreamCacheLimitMb: (Int) -> Unit,
    onClearStreamCache: () -> Unit,
    onAddOpdsFeed: (String, String) -> Unit,
    onToggleOpdsFeed: (String, Boolean) -> Unit,
    onRemoveOpdsFeed: (String) -> Unit,
    onSaveNavidrome: (NavidromeConfig) -> Unit,
    onTestNavidrome: (NavidromeConfig) -> Unit,
    onExportBackup: () -> Unit,
    onImportBackup: () -> Unit,
    onSelectReaderTheme: (ReaderSurfaceTheme) -> Unit,
    onChangeReaderFontSize: (Int) -> Unit,
    onResetReadingPace: () -> Unit,
    onSelectAudiobookSpeed: (Float) -> Unit,
    modifier: Modifier = Modifier,
    savedBooks: List<BookItem> = emptyList(),
    bookProgressMap: Map<String, BookProgress> = emptyMap(),
    selectedLedgerMonth: String = MonthlyLedgerEngine.currentYearMonth(),
    ledgerMonthLogs: StateFlow<LedgerMonthLogs?> = NoLedgerLogs,
    ledgerTracks: List<Track> = emptyList(),
    resolveCoverResId: (String?) -> Int = { 0 },
    coverSeed: suspend (Track) -> Color? = { null },
    scrobbleConfig: ScrobbleConfig = ScrobbleConfig(),
    scrobbleStatusMessage: String? = null,
    pendingScrobbleCount: Int = 0,
    onVinylCrackleChange: (Boolean, Float) -> Unit = { _, _ -> },
    onSaveScrobble: (ScrobbleConfig) -> Unit = {},
    onTestScrobble: (ScrobbleConfig) -> Unit = {},
    onFlushScrobbles: () -> Unit = {},
    onShiftLedgerMonth: (Long) -> Unit = {},
    onShareMonth: (MonthRecord, Boolean) -> Unit = { _, _ -> },
    recordSession: RecordSession? = null,
    playingTrack: Track? = null,
    isAudioBuffering: Boolean = false,
    onPlayFromRecord: (RecordSession, List<Track>, Int) -> Unit = { _, _, _ -> },
    onTogglePlayback: () -> Unit = {},
    wifiOnlyDownloads: Boolean = true,
    crashReportSummary: CrashReportSummary? = null,
    onToggleWifiOnlyDownloads: (Boolean) -> Unit = {},
    onClearAllCaches: () -> Unit = {},
    onShareCrashReport: () -> Unit = {},
    onClearCrashReport: () -> Unit = {},
    onReplayWelcome: () -> Unit = {},
    tasteCount: Int = 0,
    onEditInterests: () -> Unit = {},
    appUpdate: AppUpdateUiState = AppUpdateUiState(),
    onCheckForUpdates: () -> Unit = {},
    onOpenUpdateSheet: () -> Unit = {},
    listenerProfile: ListenerProfile = ListenerProfile(),
    audioGearProfiles: List<AudioGearProfile> = emptyList(),
    isAudioPlaying: Boolean = false,
    isVoiceClarityAutoActive: Boolean = false,
    onOpenListenerPassEditor: () -> Unit = {},
    onToggleGuestMode: (Boolean) -> Unit = {},
    onSaveGearProfile: (String, String?, Boolean, String?) -> Unit = { _, _, _, _ -> },
    onApplyGearProfile: (AudioGearProfile) -> Unit = {},
    onToggleGearAutoApply: (String, Boolean) -> Unit = { _, _ -> },
    onDeleteGearProfile: (String) -> Unit = {},
    onLaunchAutoEqPicker: () -> Unit = {},
    onClearAutoEq: () -> Unit = {},
    sampleEqResponseDb: ((FloatArray) -> FloatArray)? = null,
    onSetCrossfeed: (CrossfeedConfig) -> Unit = {},
    onSetVoiceClarity: (VoiceClarityConfig) -> Unit = {},
    onSetStage3DEnabled: (Boolean) -> Unit = {},
    onSelectStage3DPreset: (Stage3DPreset) -> Unit = {},
    onSelectStage3DWallMaterial: (Stage3DWallMaterial) -> Unit = {},
    onUpdateStage3DParams: (
        Float?, Float?, Float?, Float?, Float?, Float?, Stage3DWallMaterial?, Boolean?
    ) -> Unit = { _, _, _, _, _, _, _, _ -> },
    onSetMonoBass: (MonoBassConfig) -> Unit = {},
    onSetTapeWarmth: (TapeWarmthConfig) -> Unit = {},
    onSetEightD: (EightDRotationConfig) -> Unit = {},
    onSetSurround3D: (Surround3DConfig) -> Unit = {},
    onSetLoudnessBoostDb: (Float) -> Unit = {},
    onCompareOriginal: (Boolean) -> Unit = {},
    liveLyricsPillEnabled: Boolean = false,
    floatingLyricsEnabled: Boolean = false,
    hasOverlayPermission: Boolean = false,
    canPostPromotedNotifications: Boolean = false,
    onToggleLiveLyricsPill: (Boolean) -> Unit = {},
    onToggleFloatingLyrics: (Boolean) -> Unit = {}
) {
    val colors = LocalShabekiColors.current
    val typo = LocalShabekiTypography.current

    // The monthly summary fills the screen with a room of its own, laid over the page it was opened from.
    val ledgerOpen = section == SettingsSection.MONTHLY_LEDGER
    val under = remember { PageUnderLedger(if (ledgerOpen) SettingsSection.OVERVIEW else section) }
    if (!ledgerOpen) under.section = section
    val page = under.section
    val ledgerVisibility = remember { MutableTransitionState(ledgerOpen) }
    ledgerVisibility.targetState = ledgerOpen

    Box(
        modifier = modifier
            .fillMaxSize()
            .roomSurface()
    ) {
        // Consume stray taps on blank areas without intercepting child controls or TalkBack focus.
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clearAndSetSemantics {}
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {}
                )
        )
        Column(
            modifier = Modifier
                .fillMaxSize()
                .then(if (ledgerOpen) Modifier.clearAndSetSemantics { } else Modifier)
                .drawWithContent {
                    val covered = ledgerVisibility.currentState && ledgerVisibility.isIdle
                    if (!covered) drawContent()
                }
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
        // Unified top bar for Settings + sub-pages
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(
                        role = Role.Button,
                        onClickLabel = if (page == SettingsSection.OVERVIEW) "Close settings" else "Back to settings overview"
                    ) {
                        if (page == SettingsSection.OVERVIEW) onClose()
                        else onSelectSection(SettingsSection.OVERVIEW)
                    }
                    .padding(horizontal = 6.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = ShabekiIcons.ArrowBack,
                    contentDescription = null,
                    tint = colors.onSurface,
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    text = page.title,
                    style = typo.trackHeadline,
                    color = colors.onSurface
                )
            }
            Text(
                text = "Both rooms",
                style = typo.body.copy(fontSize = 12.sp),
                color = colors.onSurfaceVariant
            )
        }
        ShabekiLedgerDivider()

        // Into a section moves right, back to the overview moves left.
        val settingsForward = page != SettingsSection.OVERVIEW
        AnimatedContent(
            targetState = page,
            transitionSpec = { EnterTransition.None togetherWith ExitTransition.None },
            label = "settingsSection"
        ) { current ->
            Box(modifier = Modifier.fillMaxSize().then(sharedAxisMotion(forward = { settingsForward }))) {
            when (current) {
                SettingsSection.OVERVIEW -> SettingsOverviewBody(
                    acoustics = acoustics,
                    logs = logs,
                    surfaceMode = surfaceMode,
                    cacheSummary = cacheSummary,
                    cachedBooksBytes = cachedBooksBytes,
                    playlistCount = playlistCount,
                    favoriteCount = favoriteCount,
                    readerTheme = readerTheme,
                    readerFontSizeSp = readerFontSizeSp,
                    measuredWpm = measuredWpm,
                    dailyReadingStats = dailyReadingStats,
                    savedBookCount = savedBookCount,
                    opdsFeeds = opdsFeeds,
                    navidromeConfig = navidromeConfig,
                    sleepTimerOption = sleepTimerOption,
                    sleepRemainingSec = sleepRemainingSec,
                    wifiOnlyDownloads = wifiOnlyDownloads,
                    streamCacheUsedBytes = streamCacheUsedBytes,
                    streamCacheLimitMb = streamCacheLimitMb,
                    tasteCount = tasteCount,
                    appUpdate = appUpdate,
                    liveLyricsPillEnabled = liveLyricsPillEnabled,
                    floatingLyricsEnabled = floatingLyricsEnabled,
                    hasOverlayPermission = hasOverlayPermission,
                    canPostPromotedNotifications = canPostPromotedNotifications,
                    onSelectSection = onSelectSection,
                    onSelectSurfaceMode = onSelectSurfaceMode,
                    onSetSleepTimer = onSetSleepTimer,
                    onEditInterests = onEditInterests,
                    onToggleLiveLyricsPill = onToggleLiveLyricsPill,
                    onToggleFloatingLyrics = onToggleFloatingLyrics,
                    onCheckForUpdates = onCheckForUpdates,
                    onOpenUpdateSheet = onOpenUpdateSheet
                )

                SettingsSection.ACOUSTICS -> AcousticsScreen(
                    acoustics = acoustics,
                    presets = presets,
                    onToggleEq = onToggleEq,
                    onBandLevelChange = onBandLevelChange,
                    onApplyPreset = onApplyPreset,
                    onBassBoostChange = onBassBoostChange,
                    onSpeedAndPitchChange = onSpeedAndPitchChange,
                    onRefreshDevices = onRefreshDevices,
                    embeddedHeader = {},
                    bottomPadding = 28.dp,
                    crossfadeSeconds = crossfadeSeconds,
                    onCrossfadeChange = onCrossfadeChange,
                    onToggleUsbBitPerfect = onToggleUsbBitPerfect,
                    onSelectReplayGainMode = onSelectReplayGainMode,
                    onVinylCrackleChange = onVinylCrackleChange,
                    isAudioPlaying = isAudioPlaying,
                    isVoiceClarityAutoActive = isVoiceClarityAutoActive,
                    gearProfiles = audioGearProfiles,
                    onSaveGearProfile = onSaveGearProfile,
                    onApplyGearProfile = onApplyGearProfile,
                    onToggleGearAutoApply = onToggleGearAutoApply,
                    onDeleteGearProfile = onDeleteGearProfile,
                    onLaunchAutoEqPicker = onLaunchAutoEqPicker,
                    onClearAutoEq = onClearAutoEq,
                    sampleEqResponseDb = sampleEqResponseDb,
                    onSetCrossfeed = onSetCrossfeed,
                    onSetVoiceClarity = onSetVoiceClarity,
                    onSetStage3DEnabled = onSetStage3DEnabled,
                    onSelectStage3DPreset = onSelectStage3DPreset,
                    onSelectStage3DWallMaterial = onSelectStage3DWallMaterial,
                    onUpdateStage3DParams = onUpdateStage3DParams,
                    onSetMonoBass = onSetMonoBass,
                    onSetTapeWarmth = onSetTapeWarmth,
                    onSetEightD = onSetEightD,
                    onSetSurround3D = onSetSurround3D,
                    onSetLoudnessBoostDb = onSetLoudnessBoostDb,
                    onCompareOriginal = onCompareOriginal
                )

                SettingsSection.READER -> SettingsReaderBody(
                    readerTheme = readerTheme,
                    readerFontSizeSp = readerFontSizeSp,
                    measuredWpm = measuredWpm,
                    dailyReadingStats = dailyReadingStats,
                    audiobookSpeed = audiobookSpeed,
                    sleepTimerOption = sleepTimerOption,
                    sleepRemainingSec = sleepRemainingSec,
                    savedBookCount = savedBookCount,
                    onSelectReaderTheme = onSelectReaderTheme,
                    onChangeReaderFontSize = onChangeReaderFontSize,
                    onResetReadingPace = onResetReadingPace,
                    onSelectAudiobookSpeed = onSelectAudiobookSpeed,
                    onSetSleepTimer = onSetSleepTimer
                )

                SettingsSection.SOURCES -> SettingsSourcesBody(
                    opdsFeeds = opdsFeeds,
                    navidromeConfig = navidromeConfig,
                    navidromeStatusMessage = navidromeStatusMessage,
                    onAddOpdsFeed = onAddOpdsFeed,
                    onToggleOpdsFeed = onToggleOpdsFeed,
                    onRemoveOpdsFeed = onRemoveOpdsFeed,
                    onSaveNavidrome = onSaveNavidrome,
                    onTestNavidrome = onTestNavidrome,
                    scrobbleConfig = scrobbleConfig,
                    scrobbleStatusMessage = scrobbleStatusMessage,
                    pendingScrobbleCount = pendingScrobbleCount,
                    onSaveScrobble = onSaveScrobble,
                    onTestScrobble = onTestScrobble,
                    onFlushScrobbles = onFlushScrobbles
                )

                SettingsSection.DOWNLOADS -> SettingsDownloadsBody(
                    totalLibraryCount = totalLibraryCount,
                    localCount = localCount,
                    ytmCount = ytmCount,
                    hiResCount = hiResCount,
                    hasAudioPermission = hasAudioPermission,
                    cacheSummary = cacheSummary,
                    cachedTracks = cachedTracks,
                    cachedBooksBytes = cachedBooksBytes,
                    streamCacheLimitMb = streamCacheLimitMb,
                    streamCacheUsedBytes = streamCacheUsedBytes,
                    wifiOnlyDownloads = wifiOnlyDownloads,
                    onToggleWifiOnlyDownloads = onToggleWifiOnlyDownloads,
                    onRescanLocal = onRescanLocal,
                    onRemoveCachedTrack = onRemoveCachedTrack,
                    onClearYtmCache = onClearYtmCache,
                    onClearBookCache = onClearBookCache,
                    onSetStreamCacheLimitMb = onSetStreamCacheLimitMb,
                    onClearStreamCache = onClearStreamCache,
                    onClearAllCaches = onClearAllCaches
                )

                SettingsSection.BACKUP -> SettingsBackupBody(
                    logsCount = logs.size,
                    playlistCount = playlistCount,
                    favoriteCount = favoriteCount,
                    onExportBackup = onExportBackup,
                    onImportBackup = onImportBackup
                )

                SettingsSection.LOGBOOK -> LogbookScreen(
                    logs = logs,
                    onUpdateNote = onUpdateLogNote,
                    embeddedHeader = {},
                    bottomPadding = 28.dp
                )

                // Shown over everything here, see below.
                SettingsSection.MONTHLY_LEDGER -> Unit

                SettingsSection.ABOUT -> SettingsAboutBody(
                    crashReportSummary = crashReportSummary,
                    appUpdate = appUpdate,
                    onCheckForUpdates = onCheckForUpdates,
                    onOpenUpdateSheet = onOpenUpdateSheet,
                    onShareCrashReport = onShareCrashReport,
                    onClearCrashReport = onClearCrashReport,
                    onReplayWelcome = onReplayWelcome
                )
            }
        }
            }
        }
        AnimatedVisibility(
            visibleState = ledgerVisibility,
            enter = EnterTransition.None,
            exit = ExitTransition.None
        ) {
            Box(modifier = Modifier.fillMaxSize().then(overlayRiseMotion())) {
                MonthlyLedgerScreen(
                    yearMonth = selectedLedgerMonth,
                    monthLogs = ledgerMonthLogs,
                    savedBooks = savedBooks,
                    bookProgressMap = bookProgressMap,
                    dailyReadingStats = dailyReadingStats,
                    tracks = ledgerTracks,
                    resolveCoverResId = resolveCoverResId,
                    coverSeed = coverSeed,
                    onBack = { onSelectSection(SettingsSection.OVERVIEW) },
                    onShiftMonth = onShiftLedgerMonth,
                    onShare = onShareMonth,
                    listenerProfile = listenerProfile,
                    onEditProfile = onOpenListenerPassEditor,
                    onToggleGuestMode = onToggleGuestMode,
                    session = recordSession,
                    playing = playingTrack,
                    isPlaying = isAudioPlaying,
                    isBuffering = isAudioBuffering,
                    onPlay = onPlayFromRecord,
                    onTogglePlay = onTogglePlayback
                )
            }
        }
    }
}

/** Remembers which settings page the monthly summary lies over. */
private class PageUnderLedger(var section: SettingsSection)

private val NoLedgerLogs: StateFlow<LedgerMonthLogs?> = MutableStateFlow(null)

@Composable
private fun SettingsOverviewBody(
    acoustics: AcousticsState,
    logs: List<ListeningLogEntry>,
    surfaceMode: SurfaceMode,
    cacheSummary: CacheSummary,
    cachedBooksBytes: Long,
    playlistCount: Int,
    favoriteCount: Int,
    readerTheme: ReaderSurfaceTheme,
    readerFontSizeSp: Int,
    measuredWpm: Int,
    dailyReadingStats: List<DailyReadingStat>,
    savedBookCount: Int,
    opdsFeeds: List<OpdsFeedConfig>,
    navidromeConfig: NavidromeConfig,
    sleepTimerOption: SleepTimerOption,
    sleepRemainingSec: Int?,
    wifiOnlyDownloads: Boolean,
    streamCacheUsedBytes: Long,
    streamCacheLimitMb: Int,
    tasteCount: Int,
    appUpdate: AppUpdateUiState = AppUpdateUiState(),
    liveLyricsPillEnabled: Boolean = false,
    floatingLyricsEnabled: Boolean = false,
    hasOverlayPermission: Boolean = false,
    canPostPromotedNotifications: Boolean = false,
    onSelectSection: (SettingsSection) -> Unit,
    onSelectSurfaceMode: (SurfaceMode) -> Unit,
    onSetSleepTimer: (SleepTimerOption) -> Unit,
    onEditInterests: () -> Unit,
    onToggleLiveLyricsPill: (Boolean) -> Unit = {},
    onToggleFloatingLyrics: (Boolean) -> Unit = {},
    onCheckForUpdates: () -> Unit = {},
    onOpenUpdateSheet: () -> Unit = {}
) {
    val colors = LocalShabekiColors.current
    val typo = LocalShabekiTypography.current
    val readingSummary = remember(dailyReadingStats) { summarizeDailyReading(dailyReadingStats) }
    val totalStorageMb = remember(cacheSummary.usedBytes, cachedBooksBytes, streamCacheUsedBytes) {
        ((cacheSummary.usedBytes + cachedBooksBytes + streamCacheUsedBytes) / (1024f * 1024f))
    }
    val totalListenMin = remember(logs) { logs.sumOf { it.durationPlayedMs } / 60_000L }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {

        item {
            Text(
                text = "Set how Shabeki looks, sounds and stores files.",
                style = typo.body,
                color = colors.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 2.dp)
            )
        }

        // 1. Appearance
        item {
            SettingsGroupSection(label = stringResource(R.string.settings_group_appearance)) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "Theme",
                        style = typo.bodyMedium.copy(fontSize = 14.sp, fontWeight = FontWeight.SemiBold),
                        color = colors.onSurface
                    )
                    // Three keys in a bed, like the deck's Cover / Disc / Lyrics keys: the chosen one
                    // stays down with its lamp lit.
                    val themeParts = currentPartColors()
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .keyBed(themeParts, cornerRadius = 6.dp)
                            .padding(start = 4.dp, end = 4.dp, top = 4.dp, bottom = 7.dp)
                            .selectableGroup(),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        SurfaceMode.entries.forEach { mode ->
                            val active = mode == surfaceMode
                            val label = when (mode) {
                                SurfaceMode.AUTO -> "Auto"
                                SurfaceMode.DAYLIGHT_STONE -> "Day"
                                SurfaceMode.KILN_CHARCOAL -> "Night"
                            }
                            ShabekiKey(
                                onClick = { if (!active) onSelectSurfaceMode(mode) },
                                modifier = Modifier
                                    .weight(1f)
                                    .semantics { selected = active },
                                latched = active,
                                lamp = active,
                                depth = 3.dp,
                                cornerRadius = 3.dp,
                                minFaceHeight = 34.dp,
                                contentPadding = PaddingValues(0.dp),
                                role = Role.RadioButton,
                                onClickLabel = "Set theme to $label"
                            ) {
                                Text(
                                    text = label,
                                    style = LocalTextStyle.current.copy(fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold),
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
                    }

                    if (sleepTimerOption != SleepTimerOption.OFF) {
                        ShabekiLedgerDivider()
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            val rem = if (sleepRemainingSec != null && sleepRemainingSec > 0) {
                                "${sleepRemainingSec / 60}:${(sleepRemainingSec % 60).toString().padStart(2, '0')} left"
                            } else sleepTimerOption.label
                            Text("Sleep timer: $rem", style = typo.body.copy(fontSize = 12.5.sp), color = colors.primary)
                            Text(
                                text = "Turn off",
                                style = typo.bodyMedium.copy(fontSize = 12.sp, fontWeight = FontWeight.SemiBold),
                                color = colors.error,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .clickable(role = Role.Button, onClickLabel = "Turn off sleep timer") {
                                        onSetSleepTimer(SleepTimerOption.OFF)
                                    }
                                    .padding(horizontal = 6.dp, vertical = 4.dp)
                            )
                        }
                    }
                }
                ShabekiLedgerDivider()
                SettingsHubRow(
                    title = "Home interests",
                    subtitle = if (tasteCount > 0) "$tasteCount topics picked" else "Pick music and book genres",
                    icon = ShabekiIcons.Tune,
                    onClick = onEditInterests
                )
                ShabekiLedgerDivider()
                SettingsHubRow(
                    title = "Reading",
                    subtitle = "${readerTheme.label} page, ${readerFontSizeSp}sp, ${readingSummary.todayMinutes} min today",
                    icon = ShabekiIcons.AutoStories,
                    onClick = { onSelectSection(SettingsSection.READER) }
                )
                ShabekiLedgerDivider()
                SettingsSwitchRow(
                    title = "Floating lyrics",
                    subtitle = when {
                        floatingLyricsEnabled && hasOverlayPermission -> "Shows current lyrics over other apps."
                        !hasOverlayPermission -> "Allow display over apps in settings."
                        else -> "Off"
                    },
                    checked = floatingLyricsEnabled && hasOverlayPermission,
                    onCheckedChange = onToggleFloatingLyrics
                )
                if (LiveLyricsNotificationManager.isSupported()) {
                    ShabekiLedgerDivider()
                    SettingsSwitchRow(
                        title = "Status bar lyrics",
                        subtitle = when {
                            liveLyricsPillEnabled && canPostPromotedNotifications -> "Shows current lyric line in the status bar."
                            !canPostPromotedNotifications -> "Allow live updates in system settings."
                            else -> "Off"
                        },
                        checked = liveLyricsPillEnabled && canPostPromotedNotifications,
                        onCheckedChange = onToggleLiveLyricsPill
                    )
                }
            }
        }

        // 2. Library
        item {
            val enabledFeeds = opdsFeeds.count { it.enabled }
            val navidromeLive = navidromeConfig.isConfigured && navidromeConfig.enabled
            val capSuffix = if (CacheLimitPolicy.isUnlimited(streamCacheLimitMb)) "" else " cap"
            val capText = CacheLimitPolicy.formatCapLabel(streamCacheLimitMb) + capSuffix
            val soundSubtitle = buildList {
                add(acoustics.autoEqName?.let { "AutoEQ: $it" } ?: acoustics.presetName)
                if (acoustics.stage3D.isActive && !acoustics.usbBitPerfectActive) {
                    add("3D ${acoustics.stage3D.preset.label}")
                }
                if (acoustics.surround3D.isActive && !acoustics.usbBitPerfectActive) {
                    add("Surround ${acoustics.surround3D.preset.label}")
                }
                add(if (acoustics.eqEnabled && !acoustics.usbBitPerfectActive) "EQ on" else "EQ off")
            }.joinToString(", ")
            val soundBadge = when {
                acoustics.usbBitPerfectActive -> "Direct USB"
                acoustics.stage3D.isActive || acoustics.surround3D.isActive -> "3D"
                acoustics.autoEqName != null -> "AutoEQ"
                acoustics.eqEnabled -> "On"
                else -> "Off"
            }
            SettingsGroupSection(label = stringResource(R.string.settings_group_library)) {
                SettingsHubRow(
                    title = "Sources",
                    subtitle = "$enabledFeeds ${if (enabledFeeds == 1) "source" else "sources"}, ${if (navidromeLive) "server on" else "no server"}",
                    icon = ShabekiIcons.Bookmarks,
                    badge = if (navidromeLive) "Online" else null,
                    onClick = { onSelectSection(SettingsSection.SOURCES) }
                )
                ShabekiLedgerDivider()
                SettingsHubRow(
                    title = "Downloads and storage",
                    subtitle = "${String.format(java.util.Locale.US, "%.1f", totalStorageMb)} MB of $capText, ${if (wifiOnlyDownloads) "Wi-Fi only" else "All networks"}",
                    icon = ShabekiIcons.FileDownload,
                    onClick = { onSelectSection(SettingsSection.DOWNLOADS) }
                )
                ShabekiLedgerDivider()
                SettingsHubRow(
                    title = "Sound",
                    subtitle = soundSubtitle,
                    icon = ShabekiIcons.GraphicEq,
                    badge = soundBadge,
                    onClick = { onSelectSection(SettingsSection.ACOUSTICS) }
                )
                ShabekiLedgerDivider()
                SettingsHubRow(
                    title = "History",
                    subtitle = "${logs.size} plays, ${totalListenMin} min",
                    icon = ShabekiIcons.History,
                    onClick = { onSelectSection(SettingsSection.LOGBOOK) }
                )
                ShabekiLedgerDivider()
                SettingsHubRow(
                    title = "Monthly summary",
                    subtitle = "Your month pressed as a record",
                    icon = ShabekiIcons.LibraryMusic,
                    onClick = { onSelectSection(SettingsSection.MONTHLY_LEDGER) }
                )
            }
        }

        // 3. Backup
        item {
            SettingsGroupSection(label = stringResource(R.string.settings_group_backup)) {
                SettingsHubRow(
                    title = "Backup",
                    subtitle = "$playlistCount playlists, $favoriteCount favorites, saved notes",
                    icon = ShabekiIcons.FileUpload,
                    onClick = { onSelectSection(SettingsSection.BACKUP) }
                )
            }
        }

        // 4. Updates
        item {
            val availableRelease = appUpdate.release
            SettingsGroupSection(label = stringResource(R.string.settings_group_updates)) {
                SettingsHubRow(
                    title = when {
                        appUpdate.phase == AppUpdatePhase.CHECKING -> stringResource(R.string.settings_updates_checking)
                        appUpdate.phase == AppUpdatePhase.DOWNLOADING -> "Downloading update"
                        appUpdate.phase == AppUpdatePhase.READY_TO_INSTALL ||
                            appUpdate.phase == AppUpdatePhase.PERMISSION_REQUIRED ->
                            stringResource(R.string.settings_updates_ready)
                        appUpdate.phase == AppUpdatePhase.ERROR -> stringResource(R.string.settings_updates_failed)
                        availableRelease != null -> "New version v${availableRelease.versionName}"
                        else -> stringResource(R.string.settings_updates_check)
                    },
                    subtitle = when {
                        appUpdate.phase == AppUpdatePhase.DOWNLOADING ->
                            stringResource(R.string.settings_updates_tap_progress)
                        appUpdate.phase == AppUpdatePhase.READY_TO_INSTALL ||
                            appUpdate.phase == AppUpdatePhase.PERMISSION_REQUIRED ->
                            "Tap to install v${availableRelease?.versionName.orEmpty()}"
                        appUpdate.phase == AppUpdatePhase.ERROR ->
                            appUpdate.errorMessage ?: stringResource(R.string.settings_updates_tap_retry)
                        availableRelease != null -> stringResource(R.string.settings_updates_tap_changes)
                        else -> "Version ${BuildConfig.VERSION_NAME}"
                    },
                    icon = ShabekiIcons.Refresh,
                    badge = availableRelease?.let { "v${it.versionName}" },
                    onClick = {
                        if (availableRelease != null ||
                            appUpdate.phase == AppUpdatePhase.DOWNLOADING ||
                            appUpdate.phase == AppUpdatePhase.ERROR
                        ) {
                            onOpenUpdateSheet()
                        } else {
                            onCheckForUpdates()
                        }
                    }
                )
            }
        }

        // 5. About
        item {
            SettingsGroupSection(label = stringResource(R.string.settings_group_about)) {
                SettingsHubRow(
                    title = "About Shabeki",
                    subtitle = "Version ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})",
                    icon = ShabekiIcons.Album,
                    badge = appUpdate.release?.let { "v${it.versionName}" },
                    onClick = { onSelectSection(SettingsSection.ABOUT) }
                )
            }
        }
    }
}

@Composable
private fun SettingsGroupSection(
    label: String,
    content: @Composable () -> Unit
) {
    val colors = LocalShabekiColors.current
    val typo = LocalShabekiTypography.current
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            text = label,
            style = typo.editorialSubhead,
            color = colors.onSurface,
            modifier = Modifier
                .padding(horizontal = 4.dp)
                .semantics { heading() }
        )
        // Ruled like a page of the house ledger rather than boxed in a card.
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .ledgerSection(colors)
                .padding(top = 5.dp)
        ) {
            content()
        }
    }
}

@Composable
private fun SettingsSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    val colors = LocalShabekiColors.current
    val typo = LocalShabekiTypography.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(role = Role.Switch, onClickLabel = title) { onCheckedChange(!checked) }
            .padding(horizontal = 4.dp, vertical = 11.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = title,
                style = typo.bodyMedium.copy(fontSize = 14.sp, fontWeight = FontWeight.SemiBold),
                color = colors.onSurface
            )
            Text(
                text = subtitle,
                style = typo.body.copy(fontSize = 12.sp),
                color = colors.onSurfaceVariant
            )
        }
        Spacer(Modifier.width(10.dp))
        ShabekiSwitch(
            checked = checked,
            onCheckedChange = onCheckedChange
        )
    }
}

@Composable
private fun SettingsHubRow(
    title: String,
    subtitle: String,
    icon: ImageVector? = null,
    badge: String? = null,
    onClick: () -> Unit
) {
    val colors = LocalShabekiColors.current
    val typo = LocalShabekiTypography.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClickLabel = "Open $title", onClick = onClick)
            .padding(horizontal = 4.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (icon != null) {
            // Engraved straight into the page, with no tile behind it.
            Box(modifier = Modifier.size(28.dp), contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = colors.onSurfaceVariant,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = title,
                style = typo.bodyMedium.copy(fontSize = 14.sp, fontWeight = FontWeight.SemiBold),
                color = colors.onSurface
            )
            Text(
                text = subtitle,
                style = typo.body.copy(fontSize = 12.sp),
                color = colors.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        if (badge != null) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                // A badge only shows when something is on or waiting, so its lamp is lit.
                LampDot(on = true, size = 7.dp)
                Text(
                    text = badge,
                    style = typo.monoBold,
                    color = colors.onSurface
                )
                Icon(
                    imageVector = ShabekiIcons.ChevronRight,
                    contentDescription = null,
                    tint = colors.onSurfaceVariant,
                    modifier = Modifier.size(18.dp)
                )
            }
        } else {
            Icon(
                imageVector = ShabekiIcons.ChevronRight,
                contentDescription = null,
                tint = colors.onSurfaceVariant,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

@Composable
private fun SettingsReaderBody(
    readerTheme: ReaderSurfaceTheme,
    readerFontSizeSp: Int,
    measuredWpm: Int,
    dailyReadingStats: List<DailyReadingStat>,
    audiobookSpeed: Float,
    sleepTimerOption: SleepTimerOption,
    sleepRemainingSec: Int?,
    savedBookCount: Int,
    onSelectReaderTheme: (ReaderSurfaceTheme) -> Unit,
    onChangeReaderFontSize: (Int) -> Unit,
    onResetReadingPace: () -> Unit,
    onSelectAudiobookSpeed: (Float) -> Unit,
    onSetSleepTimer: (SleepTimerOption) -> Unit
) {
    val colors = LocalShabekiColors.current
    val typo = LocalShabekiTypography.current
    val summary = remember(dailyReadingStats) { summarizeDailyReading(dailyReadingStats) }
    val maxSec = remember(summary) { (summary.recentDays.maxOfOrNull { it.seconds } ?: 0L).coerceAtLeast(60L) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(colors.surfaceContainerLow)
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Reading log", style = typo.bodyMedium.copy(fontSize = 13.sp, fontWeight = FontWeight.SemiBold), color = colors.onSurface)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("$measuredWpm wpm", style = typo.bodyMedium.copy(fontSize = 12.sp), color = colors.primary)
                        if (measuredWpm != 220) {
                            Text(
                                text = "Reset",
                                style = typo.bodyMedium.copy(fontSize = 12.sp, fontWeight = FontWeight.SemiBold),
                                color = colors.primary,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(4.dp))
                                    .clickable(role = Role.Button, onClickLabel = "Reset reading pace") { onResetReadingPace() }
                                    .padding(horizontal = 4.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    listOf(
                        "Today" to "${summary.todayMinutes} min",
                        "7 days" to "${summary.sevenDayMinutes} min",
                        "Books" to "$savedBookCount"
                    ).forEach { (label, value) ->
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(8.dp))
                                .background(colors.surfaceContainer)
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(label, style = typo.bodyMedium.copy(fontSize = 11.sp), color = colors.outline)
                            Text(value, style = typo.monoBold, color = colors.onSurface)
                        }
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.Bottom
                ) {
                    summary.recentDays.forEach { day ->
                        val frac = (day.seconds.toFloat() / maxSec.toFloat()).coerceIn(0f, 1f)
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .semantics(mergeDescendants = true) {
                                    contentDescription = "${day.dayShort}: ${day.minutes} minutes read"
                                },
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(34.dp)
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(colors.surfaceContainer),
                                contentAlignment = Alignment.BottomCenter
                            ) {
                                if (day.seconds > 0L) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height((6f + 28f * frac).dp)
                                            .background(colors.primary)
                                    )
                                }
                            }
                            Text(
                                text = day.dayShort,
                                style = typo.monoMicro.copy(fontSize = 12.sp),
                                color = colors.onSurfaceVariant,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }

        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(colors.surfaceContainerLow)
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Text size", style = typo.bodyMedium.copy(fontSize = 13.sp, fontWeight = FontWeight.SemiBold), color = colors.onSurface)
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(colors.surfaceContainer)
                                .clickable(role = Role.Button, onClickLabel = "Decrease font size") {
                                    onChangeReaderFontSize((readerFontSizeSp - 1).coerceIn(14, 24))
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(ShabekiIcons.Remove, contentDescription = "Smaller type", tint = colors.onSurface, modifier = Modifier.size(16.dp))
                        }
                        Text("${readerFontSizeSp}sp", style = typo.monoBold.copy(fontSize = 12.sp), color = colors.primary)
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(colors.surfaceContainer)
                                .clickable(role = Role.Button, onClickLabel = "Increase font size") {
                                    onChangeReaderFontSize((readerFontSizeSp + 1).coerceIn(14, 24))
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(ShabekiIcons.Add, contentDescription = "Larger type", tint = colors.onSurface, modifier = Modifier.size(16.dp))
                        }
                    }
                }
                Text(
                    text = "Shabeki ${BuildConfig.VERSION_NAME}",
                    fontFamily = NewsreaderFamily,
                    fontSize = readerFontSizeSp.sp,
                    lineHeight = (readerFontSizeSp * 1.48f).sp,
                    color = colors.onSurface
                )
                Text("Page colour", style = typo.bodyMedium.copy(fontSize = 12.sp), color = colors.outline)
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ReaderSurfaceTheme.entries.forEach { theme ->
                        val selected = theme == readerTheme
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (selected) colors.primary else colors.surfaceContainer)
                                .clickable(role = Role.RadioButton, onClickLabel = "Select ${theme.label} theme") {
                                    onSelectReaderTheme(theme)
                                }
                                .padding(vertical = 9.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = theme.label,
                                style = typo.bodyMedium.copy(fontSize = 12.sp, fontWeight = FontWeight.SemiBold),
                                color = if (selected) colors.onPrimary else colors.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }

        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(colors.surfaceContainerLow)
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Audiobook speed", style = typo.bodyMedium.copy(fontSize = 13.sp, fontWeight = FontWeight.SemiBold), color = colors.onSurface)
                    Text("${audiobookSpeed}×", style = typo.monoBold, color = colors.primary)
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    AUDIOBOOK_SPEEDS.forEach { sp ->
                        val selected = kotlin.math.abs(audiobookSpeed - sp) < 0.03f
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (selected) colors.primary else colors.surfaceContainer)
                                .clickable(role = Role.Button, onClickLabel = "Set speed $sp") { onSelectAudiobookSpeed(sp) }
                                .padding(vertical = 8.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text("${sp}×", style = typo.monoBold.copy(fontSize = 12.sp), color = if (selected) colors.onPrimary else colors.onSurfaceVariant)
                        }
                    }
                }
                ShabekiLedgerDivider()
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(ShabekiIcons.Timer, contentDescription = null, tint = colors.onSurfaceVariant, modifier = Modifier.size(16.dp))
                        Text("Sleep timer", style = typo.bodyMedium.copy(fontSize = 13.sp, fontWeight = FontWeight.SemiBold), color = colors.onSurface)
                    }
                    val remainingLabel = if (sleepRemainingSec != null && sleepRemainingSec > 0) {
                        "${sleepRemainingSec / 60}:${(sleepRemainingSec % 60).toString().padStart(2, '0')}"
                    } else sleepTimerOption.label
                    Text(remainingLabel, style = typo.monoMicro.copy(fontSize = 12.sp), color = colors.primary)
                }
                Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    SleepTimerOption.entries.forEach { opt ->
                        val selected = opt == sleepTimerOption
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (selected) colors.primary else colors.surfaceContainer)
                                .clickable(role = Role.Button, onClickLabel = "Sleep timer ${opt.label}") { onSetSleepTimer(opt) }
                                .padding(horizontal = 12.dp, vertical = 8.dp)
                        ) {
                            Text(opt.label, style = typo.monoBold.copy(fontSize = 12.sp), color = if (selected) colors.onPrimary else colors.onSurfaceVariant)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsDownloadsBody(
    totalLibraryCount: Int,
    localCount: Int,
    ytmCount: Int,
    hiResCount: Int,
    hasAudioPermission: Boolean,
    cacheSummary: CacheSummary,
    cachedTracks: List<CachedTrackInfo>,
    cachedBooksBytes: Long,
    streamCacheLimitMb: Int,
    streamCacheUsedBytes: Long,
    wifiOnlyDownloads: Boolean,
    onToggleWifiOnlyDownloads: (Boolean) -> Unit,
    onRescanLocal: () -> Unit,
    onRemoveCachedTrack: (String) -> Unit,
    onClearYtmCache: () -> Unit,
    onClearBookCache: () -> Unit,
    onSetStreamCacheLimitMb: (Int) -> Unit,
    onClearStreamCache: () -> Unit,
    onClearAllCaches: () -> Unit
) {
    val colors = LocalShabekiColors.current
    val typo = LocalShabekiTypography.current
    var cacheExpanded by remember { mutableStateOf(false) }
    val streamMb = streamCacheUsedBytes / (1024f * 1024f)
    val trackMb = cacheSummary.usedBytes / (1024f * 1024f)
    val bookMb = cachedBooksBytes / (1024f * 1024f)
    val totalUsedBytes = streamCacheUsedBytes + cacheSummary.usedBytes + cachedBooksBytes
    val totalUsedMb = totalUsedBytes / (1024f * 1024f)
    val isUnlimitedCache = com.shabeki.player.data.source.CacheLimitPolicy.isUnlimited(streamCacheLimitMb)
    val unifiedCapMb = streamCacheLimitMb.coerceAtLeast(1)
    val unifiedFraction = if (isUnlimitedCache) 0f else (totalUsedMb / unifiedCapMb).coerceIn(0f, 1f)

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(colors.surfaceContainerLow)
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Library", style = typo.bodyMedium.copy(fontSize = 13.sp, fontWeight = FontWeight.SemiBold), color = colors.onSurface)
                        Text(
                            text = "$totalLibraryCount songs ($localCount on phone, $hiResCount hi-res, $ytmCount saved)",
                            style = typo.body.copy(fontSize = 12.sp),
                            color = colors.onSurfaceVariant
                        )
                    }
                    if (hasAudioPermission) {
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(colors.surfaceContainer)
                                .clickable(role = Role.Button, onClickLabel = "Rescan device audio") { onRescanLocal() }
                                .padding(horizontal = 10.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(ShabekiIcons.Refresh, contentDescription = null, tint = colors.primary, modifier = Modifier.size(16.dp))
                            Text("Rescan", style = typo.bodyMedium.copy(fontSize = 12.sp, fontWeight = FontWeight.SemiBold), color = colors.primary)
                        }
                    }
                }
            }
        }

        // Phase 5: Wi-Fi-only switch for downloads (ON by default)
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(colors.surfaceContainerLow)
                    .border(1.dp, colors.outlineVariant.copy(alpha = 0.45f), RoundedCornerShape(12.dp))
                    .clickable(role = Role.Switch, onClickLabel = "Toggle Wi-Fi-only downloads") {
                        onToggleWifiOnlyDownloads(!wifiOnlyDownloads)
                    }
                    .padding(14.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = ShabekiIcons.Wifi,
                        contentDescription = null,
                        tint = if (wifiOnlyDownloads) colors.primary else colors.onSurfaceVariant,
                        modifier = Modifier.size(20.dp)
                    )
                    Column {
                        Text(
                            text = "Wi-Fi only for downloads",
                            style = typo.bodyMedium.copy(fontSize = 14.sp, fontWeight = FontWeight.SemiBold),
                            color = colors.onSurface
                        )
                        Text(
                            text = if (wifiOnlyDownloads) {
                                "Waits for Wi-Fi before saving songs or books."
                            } else {
                                "Uses Wi-Fi and mobile data for downloads."
                            },
                            style = typo.body.copy(fontSize = 12.sp),
                            color = colors.onSurfaceVariant
                        )
                    }
                }
                Spacer(Modifier.width(8.dp))
                ShabekiSwitch(
                    checked = wifiOnlyDownloads,
                    onCheckedChange = onToggleWifiOnlyDownloads
                )
            }
        }

        // Phase 5: Unified Cache Limit (Streamed + Offline Tracks + Offline Books), oldest removed first + one-button Clear All
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(colors.surfaceContainerLow)
                    .border(1.dp, colors.outlineVariant.copy(alpha = 0.45f), RoundedCornerShape(12.dp))
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Cache limit", style = typo.bodyMedium.copy(fontSize = 13.sp, fontWeight = FontWeight.SemiBold), color = colors.onSurface)
                        val capText = CacheLimitPolicy.formatCapLabel(streamCacheLimitMb)
                        Text(
                            text = if (isUnlimitedCache) {
                                String.format(
                                    java.util.Locale.US,
                                    "%.1f MB used, unlimited",
                                    totalUsedMb
                                )
                            } else {
                                String.format(
                                    java.util.Locale.US,
                                    "%.1f MB of %s used",
                                    totalUsedMb,
                                    capText
                                )
                            },
                            style = typo.body.copy(fontSize = 12.sp),
                            color = colors.onSurfaceVariant
                        )
                    }
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (totalUsedBytes > 0L) colors.primaryContainer else colors.surfaceContainer)
                            .clickable(
                                enabled = totalUsedBytes > 0L,
                                role = Role.Button,
                                onClickLabel = "Clear all streamed and downloaded caches"
                            ) { onClearAllCaches() }
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = ShabekiIcons.DeleteSweep,
                            contentDescription = null,
                            tint = if (totalUsedBytes > 0L) colors.primary else colors.outline,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "Clear all",
                            style = typo.bodyMedium.copy(fontSize = 12.sp, fontWeight = FontWeight.SemiBold),
                            color = if (totalUsedBytes > 0L) colors.primary else colors.outline
                        )
                    }
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(5.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(colors.surfaceContainerHigh)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(unifiedFraction)
                            .height(5.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(colors.primary)
                    )
                }
                Text(
                    text = String.format(
                        java.util.Locale.US,
                        "Streams %.1f MB, offline songs (%d) %.1f MB, books %.1f MB",
                        streamMb,
                        cacheSummary.cachedCount,
                        trackMb,
                        bookMb
                    ),
                    style = typo.body.copy(fontSize = 12.sp),
                    color = colors.onSurfaceVariant
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    CacheLimitPolicy.PRESETS_MB.forEach { capMb ->
                        val selected = streamCacheLimitMb == capMb
                        val capLabel = CacheLimitPolicy.formatCapLabel(capMb)
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (selected) colors.primary else colors.surfaceContainer)
                                .clickable(role = Role.Button, onClickLabel = "Set cache limit to $capLabel") {
                                    onSetStreamCacheLimitMb(capMb)
                                }
                                .padding(horizontal = 12.dp, vertical = 8.dp)
                        ) {
                            Text(
                                text = capLabel,
                                style = typo.monoBold.copy(fontSize = 12.sp),
                                color = if (selected) colors.onPrimary else colors.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }

        if (cachedTracks.isNotEmpty()) {
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(colors.surfaceContainerLow)
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(onClickLabel = "Toggle offline tracks list") { cacheExpanded = !cacheExpanded },
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Offline songs (${cachedTracks.size})", style = typo.bodyMedium.copy(fontSize = 13.sp, fontWeight = FontWeight.SemiBold), color = colors.onSurface)
                            Text(
                                text = String.format(java.util.Locale.US, "%.1f MB. Tap to manage.", trackMb),
                                style = typo.body.copy(fontSize = 12.sp),
                                color = colors.onSurfaceVariant
                            )
                        }
                        Icon(
                            imageVector = if (cacheExpanded) ShabekiIcons.ExpandLess else ShabekiIcons.ExpandMore,
                            contentDescription = if (cacheExpanded) "Collapse offline tracks" else "Expand offline tracks",
                            tint = colors.onSurfaceVariant,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    AnimatedVisibility(visible = cacheExpanded) {
                        Column {
                            cachedTracks.forEach { item ->
                                val sizeMb = item.fileSizeBytes / (1024f * 1024f)
                                ShabekiLedgerDivider()
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = stylizeScriptText(item.title),
                                            style = typo.ledgerTitle.forScript(item.title),
                                            color = colors.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        val cachedMeta = "${item.artist}, ${String.format(java.util.Locale.US, "%.2f", sizeMb)} MB"
                                        Text(
                                            text = stylizeScriptText(cachedMeta),
                                            style = typo.body.copy(fontSize = 12.sp).forScript(cachedMeta),
                                            color = colors.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Box(
                                        modifier = Modifier
                                            .size(38.dp)
                                            .clip(RoundedCornerShape(8.dp))
                                            .clickable(role = Role.Button, onClickLabel = "Remove cached ${item.title}") {
                                                onRemoveCachedTrack(item.videoId)
                                            },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(ShabekiIcons.DeleteOutline, contentDescription = "Remove ${item.title}", tint = colors.onSurfaceVariant, modifier = Modifier.size(18.dp))
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsBackupBody(
    logsCount: Int,
    playlistCount: Int,
    favoriteCount: Int,
    onExportBackup: () -> Unit,
    onImportBackup: () -> Unit
) {
    val colors = LocalShabekiColors.current
    val typo = LocalShabekiTypography.current

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(colors.surfaceContainerLow)
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("Backup file", style = typo.bodyMedium.copy(fontSize = 13.sp, fontWeight = FontWeight.SemiBold), color = colors.onSurface)
                Text(
                    text = "$playlistCount playlists, $favoriteCount favorites, $logsCount history items and book notes.",
                    style = typo.body,
                    color = colors.onSurfaceVariant
                )
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(8.dp))
                            .background(colors.primary)
                            .clickable(role = Role.Button, onClickLabel = "Export backup") { onExportBackup() }
                            .padding(vertical = 11.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(ShabekiIcons.FileUpload, contentDescription = null, tint = colors.onPrimary, modifier = Modifier.size(17.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Export", style = typo.bodyMedium.copy(fontSize = 13.sp, fontWeight = FontWeight.SemiBold), color = colors.onPrimary)
                    }
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(8.dp))
                            .background(colors.surfaceContainer)
                            .clickable(role = Role.Button, onClickLabel = "Import backup") { onImportBackup() }
                            .padding(vertical = 11.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(ShabekiIcons.FileDownload, contentDescription = null, tint = colors.onSurface, modifier = Modifier.size(17.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Import", style = typo.bodyMedium.copy(fontSize = 13.sp, fontWeight = FontWeight.SemiBold), color = colors.onSurface)
                    }
                }
            }
        }
        item {
            var showBackupDetails by remember { mutableStateOf(false) }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(colors.surfaceContainerLow)
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text("Phone backup", style = typo.bodyMedium.copy(fontSize = 13.sp, fontWeight = FontWeight.SemiBold), color = colors.onSurface)
                Text(
                    text = "Cloud backup saves playlists, reading progress, highlights and settings. Downloaded music and books are not included.",
                    style = typo.body.copy(fontSize = 12.sp),
                    color = colors.onSurfaceVariant
                )
                Text(
                    text = if (showBackupDetails) "Hide details" else "Learn more",
                    style = typo.bodyMedium.copy(fontSize = 12.sp, fontWeight = FontWeight.SemiBold),
                    color = colors.primary,
                    modifier = Modifier
                        .clickable(role = Role.Button, onClickLabel = if (showBackupDetails) "Hide details" else "Learn more") {
                            showBackupDetails = !showBackupDetails
                        }
                        .padding(vertical = 2.dp)
                )
                if (showBackupDetails) {
                    Text(
                        text = "Google allows up to 25 MB for cloud app backups. Cable phone-to-phone transfer carries downloaded files as well.",
                        style = typo.body.copy(fontSize = 12.sp),
                        color = colors.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun SettingsAboutBody(
    crashReportSummary: CrashReportSummary?,
    appUpdate: AppUpdateUiState = AppUpdateUiState(),
    onCheckForUpdates: () -> Unit = {},
    onOpenUpdateSheet: () -> Unit = {},
    onShareCrashReport: () -> Unit,
    onClearCrashReport: () -> Unit,
    onReplayWelcome: () -> Unit
) {
    val context = LocalContext.current
    val colors = LocalShabekiColors.current
    val typo = LocalShabekiTypography.current
    var inspectingLicense by remember { mutableStateOf<Pair<String, String>?>(null) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(colors.surfaceContainerLow)
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text("Shabeki", style = typo.trackHeadline, color = colors.onSurface)
                Text(
                    text = "Version ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})",
                    style = typo.monoMicro.copy(fontSize = 12.sp),
                    color = colors.primary
                )
                Text(
                    text = "Music player and book reader.",
                    style = typo.body,
                    color = colors.onSurfaceVariant
                )
            }
        }

        // In-app edition update checker
        item {
            val availableRelease = appUpdate.release
            val hasUpdate = availableRelease != null
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(colors.surfaceContainerLow)
                    .border(
                        width = 1.dp,
                        color = if (hasUpdate) colors.primary.copy(alpha = 0.45f) else colors.outlineVariant.copy(alpha = 0.45f),
                        shape = RoundedCornerShape(12.dp)
                    )
                    .clickable(
                        role = Role.Button,
                        onClickLabel = if (hasUpdate) "Open Shabeki update" else "Check for updates"
                    ) {
                        if (hasUpdate || appUpdate.phase == AppUpdatePhase.DOWNLOADING) {
                            onOpenUpdateSheet()
                        } else {
                            onCheckForUpdates()
                        }
                    }
                    .padding(14.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = ShabekiIcons.Refresh,
                        contentDescription = null,
                        tint = colors.primary,
                        modifier = Modifier.size(18.dp)
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = when {
                                appUpdate.phase == AppUpdatePhase.DOWNLOADING -> "Downloading update"
                                appUpdate.phase == AppUpdatePhase.READY_TO_INSTALL ||
                                    appUpdate.phase == AppUpdatePhase.PERMISSION_REQUIRED -> "Update ready to install"
                                appUpdate.phase == AppUpdatePhase.ERROR -> "Update failed"
                                availableRelease != null -> "New version v${availableRelease.versionName}"
                                else -> "Check for updates"
                            },
                            style = typo.bodyMedium.copy(fontSize = 14.sp, fontWeight = FontWeight.SemiBold),
                            color = colors.onSurface
                        )
                        Text(
                            text = when {
                                appUpdate.phase == AppUpdatePhase.DOWNLOADING -> "Tap to view progress"
                                appUpdate.phase == AppUpdatePhase.READY_TO_INSTALL ||
                                    appUpdate.phase == AppUpdatePhase.PERMISSION_REQUIRED -> "Tap to install v${availableRelease?.versionName.orEmpty()}"
                                appUpdate.phase == AppUpdatePhase.ERROR ->
                                    appUpdate.errorMessage ?: "Tap to try again or download online"
                                availableRelease != null -> "Tap to see what changed"
                                else -> "Version ${BuildConfig.VERSION_NAME}"
                            },
                            style = typo.body.copy(fontSize = 12.sp),
                            color = colors.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                if (appUpdate.phase == AppUpdatePhase.ERROR) {
                    Text(
                        text = "Retry",
                        style = typo.bodyMedium.copy(fontSize = 12.sp, fontWeight = FontWeight.SemiBold),
                        color = colors.error,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(colors.error.copy(alpha = 0.14f))
                            .border(1.dp, colors.error.copy(alpha = 0.35f), RoundedCornerShape(8.dp))
                            .padding(horizontal = 10.dp, vertical = 5.dp)
                    )
                } else if (hasUpdate) {
                    Text(
                        text = if (appUpdate.phase == AppUpdatePhase.READY_TO_INSTALL) "Install" else "Update",
                        style = typo.bodyMedium.copy(fontSize = 12.sp, fontWeight = FontWeight.SemiBold),
                        color = colors.onPrimary,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(colors.primary)
                            .padding(horizontal = 10.dp, vertical = 5.dp)
                    )
                } else {
                    Icon(
                        imageVector = ShabekiIcons.ChevronRight,
                        contentDescription = null,
                        tint = colors.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }

        // Phase 5: Local Crash Report (never sent automatically; share manually only)
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(colors.surfaceContainerLow)
                    .border(1.dp, colors.outlineVariant.copy(alpha = 0.45f), RoundedCornerShape(12.dp))
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = ShabekiIcons.BugReport,
                        contentDescription = null,
                        tint = colors.primary,
                        modifier = Modifier.size(18.dp)
                    )
                    Text("Crash reports", style = typo.bodyMedium.copy(fontSize = 13.sp, fontWeight = FontWeight.SemiBold), color = colors.onSurface)
                }
                Text(
                    text = "If Shabeki crashes, the last report is saved only on this phone.",
                    style = typo.body.copy(fontSize = 12.sp),
                    color = colors.onSurfaceVariant
                )
                if (crashReportSummary != null) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(colors.surfaceContainer)
                            .padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = "Recorded ${crashReportSummary.recordedAtLabel}",
                            style = typo.monoMicro.copy(fontSize = 12.sp),
                            color = colors.primary
                        )
                        Text(
                            text = crashReportSummary.previewLine,
                            style = typo.body.copy(fontSize = 12.sp),
                            color = colors.onSurface,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(8.dp))
                                .background(colors.primary)
                                .clickable(role = Role.Button, onClickLabel = "Share last crash report file") {
                                    onShareCrashReport()
                                }
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            Icon(ShabekiIcons.Share, contentDescription = null, tint = colors.onPrimary, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Share report", style = typo.bodyMedium.copy(fontSize = 12.sp, fontWeight = FontWeight.SemiBold), color = colors.onPrimary)
                        }
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(colors.surfaceContainer)
                                .clickable(role = Role.Button, onClickLabel = "Clear saved crash report") {
                                    onClearCrashReport()
                                }
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            Icon(ShabekiIcons.DeleteOutline, contentDescription = null, tint = colors.error, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Clear", style = typo.bodyMedium.copy(fontSize = 12.sp, fontWeight = FontWeight.SemiBold), color = colors.error)
                        }
                    }
                } else {
                    Text(
                        text = "No crashes recorded.",
                        style = typo.bodyMedium.copy(fontSize = 13.sp),
                        color = colors.primary
                    )
                }
            }
        }

        // Phase 5: Replay Welcome Tour
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(colors.surfaceContainerLow)
                    .border(1.dp, colors.outlineVariant.copy(alpha = 0.45f), RoundedCornerShape(12.dp))
                    .clickable(role = Role.Button, onClickLabel = "Open welcome guide") {
                        onReplayWelcome()
                    }
                    .padding(14.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(ShabekiIcons.Replay, contentDescription = null, tint = colors.primary, modifier = Modifier.size(18.dp))
                    Column {
                        Text("Welcome guide", style = typo.bodyMedium.copy(fontSize = 14.sp, fontWeight = FontWeight.SemiBold), color = colors.onSurface)
                        Text("See how rooms, imports and backup work.", style = typo.body.copy(fontSize = 12.sp), color = colors.onSurfaceVariant)
                    }
                }
                Icon(ShabekiIcons.ChevronRight, contentDescription = null, tint = colors.onSurfaceVariant, modifier = Modifier.size(18.dp))
            }
        }

        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(colors.surfaceContainerLow)
                    .border(1.dp, colors.outlineVariant.copy(alpha = 0.45f), RoundedCornerShape(12.dp))
            ) {
                Text(
                    text = "Font licences (SIL OFL 1.1)",
                    style = typo.bodyMedium.copy(fontSize = 12.sp),
                    color = colors.outline,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                )
                BUNDLED_FONT_LICENSES.forEach { (fontName, assetPath) ->
                    ShabekiLedgerDivider()
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(role = Role.Button, onClickLabel = "Read $fontName licence") {
                                val text = runCatching {
                                    context.assets.open(assetPath).bufferedReader().use { it.readText() }
                                }.getOrElse { "SIL Open Font License 1.1 ($assetPath)" }
                                inspectingLicense = "$fontName (SIL OFL 1.1)" to text
                            }
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(fontName, style = typo.bodyMedium.copy(fontSize = 14.sp), color = colors.onSurface)
                        Icon(ShabekiIcons.ChevronRight, contentDescription = null, tint = colors.onSurfaceVariant, modifier = Modifier.size(18.dp))
                    }
                }
            }
        }

        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(colors.surfaceContainerLow)
                    .border(1.dp, colors.outlineVariant.copy(alpha = 0.45f), RoundedCornerShape(12.dp))
            ) {
                Text(
                    text = "Sound data",
                    style = typo.bodyMedium.copy(fontSize = 12.sp),
                    color = colors.outline,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                )
                ShabekiLedgerDivider()
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(role = Role.Button, onClickLabel = "Read the head measurements credit") {
                            val text = runCatching {
                                context.assets.open(HRTF_CREDIT_ASSET).bufferedReader().use { it.readText() }
                            }.getOrElse { "HRTF Measurements of a KEMAR Dummy-Head Microphone, Bill Gardner and Keith Martin, MIT Media Laboratory, 1994." }
                            inspectingLicense = "MIT KEMAR head measurements" to text
                        }
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("MIT KEMAR head measurements", style = typo.bodyMedium.copy(fontSize = 14.sp), color = colors.onSurface)
                        Text("Behind the headphone render of 3D Surround", style = typo.body.copy(fontSize = 12.sp), color = colors.onSurfaceVariant)
                    }
                    Icon(ShabekiIcons.ChevronRight, contentDescription = null, tint = colors.onSurfaceVariant, modifier = Modifier.size(18.dp))
                }
            }
        }
    }

    inspectingLicense?.let { (name, text) ->
        PaperDialog(
            onDismissRequest = { inspectingLicense = null },
            title = { Text(name, style = typo.editorialSubhead, color = colors.onSurface) },
            text = {
                LazyColumn(modifier = Modifier.height(320.dp)) {
                    item {
                        Text(text, style = typo.body.copy(fontSize = 12.sp), color = colors.onSurfaceVariant)
                    }
                }
            },
            confirmButton = {
                PrintedButton(onClick = { inspectingLicense = null }) {
                    Text("Close", style = typo.bodyMedium.copy(fontSize = 13.sp, fontWeight = FontWeight.SemiBold))
                }
            }
        )
    }
}
