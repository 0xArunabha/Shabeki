package com.kissa.player.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.outlined.FileDownload
import androidx.compose.material.icons.outlined.FileUpload
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material3.AlertDialog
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kissa.player.BuildConfig
import com.kissa.player.data.model.AcousticsState
import com.kissa.player.data.model.CacheSummary
import com.kissa.player.data.model.CachedTrackInfo
import com.kissa.player.data.model.DailyReadingStat
import com.kissa.player.data.model.ListeningLogEntry
import com.kissa.player.data.model.ReaderSurfaceTheme
import com.kissa.player.data.model.SettingsSection
import com.kissa.player.data.model.SleepTimerOption
import com.kissa.player.data.model.SurfaceMode
import com.kissa.player.ui.components.KissaLedgerDivider
import com.kissa.player.ui.reader.summarizeDailyReading
import com.kissa.player.ui.theme.LocalKissaColors
import com.kissa.player.ui.theme.LocalKissaTypography
import com.kissa.player.ui.theme.NewsreaderFamily

private val AUDIOBOOK_SPEEDS = listOf(0.85f, 1.0f, 1.25f, 1.5f, 2.0f)

private val BUNDLED_FONT_LICENSES = listOf(
    "Newsreader" to "licenses/Newsreader-OFL.txt",
    "IBM Plex Sans" to "licenses/IBMPlexSans-OFL.txt",
    "Space Mono" to "licenses/SpaceMono-OFL.txt",
    "Noto Serif Bengali" to "licenses/NotoSerifBengali-OFL.txt",
    "Hind Siliguri" to "licenses/HindSiliguri-OFL.txt"
)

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
    onSelectSection: (SettingsSection) -> Unit,
    onClose: () -> Unit,
    onSelectSurfaceMode: (SurfaceMode) -> Unit,
    onToggleEq: (Boolean) -> Unit,
    onToggleUsbBitPerfect: (Boolean) -> Unit,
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
    onExportBackup: () -> Unit,
    onImportBackup: () -> Unit,
    onSelectReaderTheme: (ReaderSurfaceTheme) -> Unit,
    onChangeReaderFontSize: (Int) -> Unit,
    onResetReadingPace: () -> Unit,
    onSelectAudiobookSpeed: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalKissaColors.current
    val typo = LocalKissaTypography.current

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(colors.surface)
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
                        onClickLabel = if (section == SettingsSection.OVERVIEW) "Close settings" else "Back to settings overview"
                    ) {
                        if (section == SettingsSection.OVERVIEW) onClose()
                        else onSelectSection(SettingsSection.OVERVIEW)
                    }
                    .padding(horizontal = 6.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = null,
                    tint = colors.onSurface,
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    text = section.title,
                    style = typo.bodyMedium.copy(fontSize = 15.sp, fontWeight = FontWeight.SemiBold),
                    color = colors.onSurface
                )
            }
            Text(
                text = "Both Rooms",
                style = typo.body.copy(fontSize = 12.sp),
                color = colors.onSurfaceVariant
            )
        }
        KissaLedgerDivider()

        AnimatedContent(
            targetState = section,
            transitionSpec = { fadeIn() togetherWith fadeOut() },
            label = "settingsSection"
        ) { current ->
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
                    sleepTimerOption = sleepTimerOption,
                    sleepRemainingSec = sleepRemainingSec,
                    onSelectSection = onSelectSection,
                    onSelectSurfaceMode = onSelectSurfaceMode,
                    onSetSleepTimer = onSetSleepTimer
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
                    onToggleUsbBitPerfect = onToggleUsbBitPerfect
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

                SettingsSection.DOWNLOADS -> SettingsDownloadsBody(
                    totalLibraryCount = totalLibraryCount,
                    localCount = localCount,
                    ytmCount = ytmCount,
                    hiResCount = hiResCount,
                    hasAudioPermission = hasAudioPermission,
                    cacheSummary = cacheSummary,
                    cachedTracks = cachedTracks,
                    cachedBooksBytes = cachedBooksBytes,
                    onRescanLocal = onRescanLocal,
                    onRemoveCachedTrack = onRemoveCachedTrack,
                    onClearYtmCache = onClearYtmCache,
                    onClearBookCache = onClearBookCache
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

                SettingsSection.ABOUT -> SettingsAboutBody()
            }
        }
        }
    }
}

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
    sleepTimerOption: SleepTimerOption,
    sleepRemainingSec: Int?,
    onSelectSection: (SettingsSection) -> Unit,
    onSelectSurfaceMode: (SurfaceMode) -> Unit,
    onSetSleepTimer: (SleepTimerOption) -> Unit
) {
    val colors = LocalKissaColors.current
    val typo = LocalKissaTypography.current
    val readingSummary = remember(dailyReadingStats) { summarizeDailyReading(dailyReadingStats) }
    val totalStorageMb = remember(cacheSummary.usedBytes, cachedBooksBytes) {
        ((cacheSummary.usedBytes + cachedBooksBytes) / (1024f * 1024f))
    }
    val totalListenMin = remember(logs) { logs.sumOf { it.durationPlayedMs } / 60_000L }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text("Settings", style = typo.crateDisplay, color = colors.onSurface)
                Text(
                    text = "One quiet place for audio, books & backups",
                    style = typo.body.copy(fontSize = 13.sp),
                    color = colors.onSurfaceVariant
                )
            }
        }

        // Unified Option B card list
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(colors.surfaceContainerLow)
                    .border(1.dp, colors.outlineVariant.copy(alpha = 0.5f), RoundedCornerShape(12.dp))
            ) {
                SettingsHubRow(
                    title = "Acoustics & Equaliser",
                    subtitle = "${acoustics.presetName} · ${acoustics.mixerBehaviorLabel}",
                    badge = if (acoustics.usbBitPerfectActive) "BIT-PERFECT" else if (acoustics.eqEnabled) "EQ ON" else "OFF",
                    onClick = { onSelectSection(SettingsSection.ACOUSTICS) }
                )
                KissaLedgerDivider()
                SettingsHubRow(
                    title = "Reader Defaults",
                    subtitle = "${readerTheme.label} · ${readerFontSizeSp}sp · $measuredWpm wpm · ${readingSummary.todayMinutes}m today",
                    onClick = { onSelectSection(SettingsSection.READER) }
                )
                KissaLedgerDivider()
                SettingsHubRow(
                    title = "Downloads & Storage",
                    subtitle = "${String.format(java.util.Locale.US, "%.1f", totalStorageMb)} MB cached (${cacheSummary.cachedCount} tracks · $savedBookCount books)",
                    onClick = { onSelectSection(SettingsSection.DOWNLOADS) }
                )
                KissaLedgerDivider()
                SettingsHubRow(
                    title = "Backup & Restore",
                    subtitle = "$playlistCount playlists · $favoriteCount favorites · highlights JSON",
                    onClick = { onSelectSection(SettingsSection.BACKUP) }
                )
                KissaLedgerDivider()
                SettingsHubRow(
                    title = "Listening Logbook",
                    subtitle = "${logs.size} spins · ${totalListenMin}m logged",
                    onClick = { onSelectSection(SettingsSection.LOGBOOK) }
                )
                KissaLedgerDivider()
                SettingsHubRow(
                    title = "About Shabeki",
                    subtitle = "Version ${BuildConfig.VERSION_NAME} · SIL OFL font licences",
                    onClick = { onSelectSection(SettingsSection.ABOUT) }
                )
            }
        }

        // App Surface quick switcher right on Overview (Option B)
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
                Text(
                    text = "App Surface",
                    style = typo.bodyMedium.copy(fontSize = 14.sp, fontWeight = FontWeight.SemiBold),
                    color = colors.onSurface
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    SurfaceMode.entries.forEach { mode ->
                        val active = mode == surfaceMode
                        val label = when (mode) {
                            SurfaceMode.AUTO -> "Auto"
                            SurfaceMode.DAYLIGHT_STONE -> "Stoneware"
                            SurfaceMode.KILN_CHARCOAL -> "Kiln Dark"
                        }
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(99.dp))
                                .background(if (active) colors.primary else colors.surfaceContainer)
                                .clickable(role = Role.RadioButton, onClickLabel = "Set surface to $label") {
                                    onSelectSurfaceMode(mode)
                                }
                                .padding(vertical = 8.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = label,
                                style = typo.bodyMedium.copy(fontSize = 12.sp, fontWeight = FontWeight.SemiBold),
                                color = if (active) colors.onPrimary else colors.onSurfaceVariant,
                                maxLines = 1
                            )
                        }
                    }
                }

                if (sleepTimerOption != SleepTimerOption.OFF) {
                    KissaLedgerDivider()
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val rem = if (sleepRemainingSec != null && sleepRemainingSec > 0) {
                            "${sleepRemainingSec / 60}:${(sleepRemainingSec % 60).toString().padStart(2, '0')} remaining"
                        } else sleepTimerOption.label
                        Text("Shared Sleep Timer · $rem", style = typo.body.copy(fontSize = 12.sp), color = colors.primary)
                        Text(
                            text = "TURN OFF",
                            style = typo.monoBold.copy(fontSize = 12.sp),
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
        }
    }
}

@Composable
private fun SettingsHubRow(
    title: String,
    subtitle: String,
    badge: String? = null,
    onClick: () -> Unit
) {
    val colors = LocalKissaColors.current
    val typo = LocalKissaTypography.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClickLabel = "Open $title", onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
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
                color = colors.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        if (badge != null) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(colors.primaryContainer)
                    .padding(horizontal = 8.dp, vertical = 3.dp)
            ) {
                Text(
                    text = badge,
                    style = typo.monoBold.copy(fontSize = 12.sp),
                    color = colors.primary
                )
            }
        } else {
            Icon(
                imageVector = Icons.Rounded.ChevronRight,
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
    val colors = LocalKissaColors.current
    val typo = LocalKissaTypography.current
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
                    Text("READING LOG", style = typo.monoBold.copy(fontSize = 12.sp), color = colors.onSurface)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("PACE · $measuredWpm WPM", style = typo.monoMicro.copy(fontSize = 12.sp), color = colors.primary)
                        if (measuredWpm != 220) {
                            Text(
                                text = "RESET",
                                style = typo.monoBold.copy(fontSize = 12.sp),
                                color = colors.onSurfaceVariant,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(colors.surfaceContainer)
                                    .clickable(role = Role.Button, onClickLabel = "Reset reading pace") { onResetReadingPace() }
                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    listOf(
                        "TODAY" to "${summary.todayMinutes} min",
                        "7 DAYS" to "${summary.sevenDayMinutes} min",
                        "BOOKS" to "$savedBookCount"
                    ).forEach { (label, value) ->
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(8.dp))
                                .background(colors.surfaceContainer)
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(label, style = typo.monoMicro.copy(fontSize = 12.sp), color = colors.outline)
                            Text(value, style = typo.monoBold.copy(fontSize = 12.sp), color = colors.onSurface)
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
                    Text("BOOK TYPOGRAPHY", style = typo.monoBold.copy(fontSize = 12.sp), color = colors.onSurface)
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
                            Icon(Icons.Rounded.Remove, contentDescription = "Smaller type", tint = colors.onSurface, modifier = Modifier.size(16.dp))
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
                            Icon(Icons.Rounded.Add, contentDescription = "Larger type", tint = colors.onSurface, modifier = Modifier.size(16.dp))
                        }
                    }
                }
                Text(
                    text = "“Man is a mystery. It needs to be unravelled, and if you spend your whole life unravelling it, don't say you've wasted time.”",
                    fontFamily = NewsreaderFamily,
                    fontSize = readerFontSizeSp.sp,
                    lineHeight = (readerFontSizeSp * 1.48f).sp,
                    color = colors.onSurface
                )
                Text("READER PAGE FINISH", style = typo.monoMicro.copy(fontSize = 12.sp), color = colors.outline)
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
                    Text("AUDIOBOOK SPEED", style = typo.monoBold.copy(fontSize = 12.sp), color = colors.onSurface)
                    Text("${audiobookSpeed}×", style = typo.monoBold.copy(fontSize = 12.sp), color = colors.primary)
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
                KissaLedgerDivider()
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(Icons.Outlined.Timer, contentDescription = null, tint = colors.onSurfaceVariant, modifier = Modifier.size(16.dp))
                        Text("SLEEP TIMER", style = typo.monoBold.copy(fontSize = 12.sp), color = colors.onSurface)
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
    onRescanLocal: () -> Unit,
    onRemoveCachedTrack: (String) -> Unit,
    onClearYtmCache: () -> Unit,
    onClearBookCache: () -> Unit
) {
    val colors = LocalKissaColors.current
    val typo = LocalKissaTypography.current
    var cacheExpanded by remember { mutableStateOf(true) }
    val usedMb = cacheSummary.usedBytes / (1024f * 1024f)
    val limitMb = (cacheSummary.limitBytes / (1024f * 1024f)).coerceAtLeast(1f)
    val usageFraction = (usedMb / limitMb).coerceIn(0f, 1f)
    val bookMb = cachedBooksBytes / (1024f * 1024f)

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
                        Text("LIBRARY INDEX", style = typo.monoBold.copy(fontSize = 12.sp), color = colors.onSurface)
                        Text(
                            text = "$totalLibraryCount tracks ($localCount local · $hiResCount hi-res · $ytmCount YTM)",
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
                            Icon(Icons.Rounded.Refresh, contentDescription = null, tint = colors.primary, modifier = Modifier.size(16.dp))
                            Text("RESCAN", style = typo.monoBold.copy(fontSize = 12.sp), color = colors.primary)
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
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .clickable(enabled = cachedTracks.isNotEmpty(), onClickLabel = "Toggle cached tracks list") {
                                cacheExpanded = !cacheExpanded
                            }
                    ) {
                        Text("YT MUSIC OFFLINE CACHE", style = typo.monoBold.copy(fontSize = 12.sp), color = colors.onSurface)
                        Text(
                            text = "${cacheSummary.cachedCount} tracks · ${String.format(java.util.Locale.US, "%.1f", usedMb)} MB / ${limitMb.toInt()} MB",
                            style = typo.body.copy(fontSize = 12.sp),
                            color = colors.onSurfaceVariant
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                        if (cachedTracks.isNotEmpty()) {
                            Icon(
                                imageVector = if (cacheExpanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                                contentDescription = if (cacheExpanded) "Collapse cached tracks" else "Expand cached tracks",
                                tint = colors.onSurfaceVariant,
                                modifier = Modifier
                                    .size(32.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable { cacheExpanded = !cacheExpanded }
                                    .padding(6.dp)
                            )
                        }
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (cacheSummary.cachedCount > 0) colors.primaryContainer else colors.surfaceContainer)
                                .clickable(
                                    enabled = cacheSummary.cachedCount > 0 || cacheSummary.usedBytes > 0L,
                                    role = Role.Button,
                                    onClickLabel = "Clear YT Music cache"
                                ) { onClearYtmCache() }
                                .padding(horizontal = 10.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(Icons.Outlined.DeleteSweep, contentDescription = null, tint = if (cacheSummary.cachedCount > 0) colors.primary else colors.outline, modifier = Modifier.size(16.dp))
                            Text("CLEAR", style = typo.monoBold.copy(fontSize = 12.sp), color = if (cacheSummary.cachedCount > 0) colors.primary else colors.outline)
                        }
                    }
                }
                Box(modifier = Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(4.dp)).background(colors.surfaceContainerHigh)) {
                    Box(modifier = Modifier.fillMaxWidth(usageFraction).height(4.dp).clip(RoundedCornerShape(4.dp)).background(colors.primary))
                }
                AnimatedVisibility(visible = cacheExpanded && cachedTracks.isNotEmpty()) {
                    Column {
                        cachedTracks.forEach { item ->
                            val sizeMb = item.fileSizeBytes / (1024f * 1024f)
                            KissaLedgerDivider()
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(item.title, style = typo.ledgerTitle, color = colors.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(
                                        text = "${item.artist} · ${item.codecLabel} · ${String.format(java.util.Locale.US, "%.2f", sizeMb)} MB",
                                        style = typo.body.copy(fontSize = 12.sp),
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
                                    Icon(Icons.Outlined.DeleteOutline, contentDescription = "Remove ${item.title}", tint = colors.onSurfaceVariant, modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }
                }
            }
        }

        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(colors.surfaceContainerLow)
                    .padding(14.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("OFFLINE BOOKS & CHAPTERS", style = typo.monoBold.copy(fontSize = 12.sp), color = colors.onSurface)
                    Text(
                        text = String.format(java.util.Locale.US, "%.1f MB cached locally", bookMb),
                        style = typo.body.copy(fontSize = 12.sp),
                        color = colors.onSurfaceVariant
                    )
                }
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(colors.surfaceContainer)
                        .clickable(role = Role.Button, onClickLabel = "Clear book cache") { onClearBookCache() }
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Icon(Icons.Outlined.DeleteOutline, contentDescription = null, tint = colors.error, modifier = Modifier.size(16.dp))
                    Text("CLEAR", style = typo.monoBold.copy(fontSize = 12.sp), color = colors.error)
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
    val colors = LocalKissaColors.current
    val typo = LocalKissaTypography.current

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
                Text("SHABEKI JSON BACKUP", style = typo.monoBold.copy(fontSize = 12.sp), color = colors.onSurface)
                Text(
                    text = "$playlistCount playlists · $favoriteCount favorites · $logsCount listening logs, plus saved books, reading positions, highlights and notes.",
                    style = typo.body.copy(fontSize = 13.sp),
                    color = colors.onSurfaceVariant
                )
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(8.dp))
                            .background(colors.primaryContainer)
                            .border(1.dp, colors.primary.copy(alpha = 0.45f), RoundedCornerShape(8.dp))
                            .clickable(role = Role.Button, onClickLabel = "Export JSON backup") { onExportBackup() }
                            .padding(vertical = 11.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Outlined.FileUpload, contentDescription = null, tint = colors.primary, modifier = Modifier.size(17.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("EXPORT JSON", style = typo.monoBold.copy(fontSize = 12.sp), color = colors.primary)
                    }
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(8.dp))
                            .background(colors.surfaceContainer)
                            .clickable(role = Role.Button, onClickLabel = "Import JSON backup") { onImportBackup() }
                            .padding(vertical = 11.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Outlined.FileDownload, contentDescription = null, tint = colors.onSurface, modifier = Modifier.size(17.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("IMPORT JSON", style = typo.monoBold.copy(fontSize = 12.sp), color = colors.onSurface)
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
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text("ANDROID PHONE BACKUP", style = typo.monoBold.copy(fontSize = 12.sp), color = colors.onSurface)
                Text(
                    text = "Android cloud backup keeps playlists, reading progress, highlights, and settings. Large downloaded audio and book files stay excluded because of Google's 25 MB quota, while cable phone-to-phone transfer carries everything.",
                    style = typo.body.copy(fontSize = 12.sp),
                    color = colors.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun SettingsAboutBody() {
    val context = LocalContext.current
    val colors = LocalKissaColors.current
    val typo = LocalKissaTypography.current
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
                    text = "Version ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE}) · ${BuildConfig.APPLICATION_ID}",
                    style = typo.monoMicro.copy(fontSize = 12.sp),
                    color = colors.primary
                )
                Text(
                    text = "Quiet Paper & Ceramic audio player, EPUB/TXT reader, and audiobook desk.",
                    style = typo.body.copy(fontSize = 13.sp),
                    color = colors.onSurfaceVariant
                )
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
                    text = "FONT LICENCES (SIL OFL 1.1)",
                    style = typo.monoBold.copy(fontSize = 12.sp),
                    color = colors.outline,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                )
                BUNDLED_FONT_LICENSES.forEach { (fontName, assetPath) ->
                    KissaLedgerDivider()
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(role = Role.Button, onClickLabel = "Read $fontName licence") {
                                val text = runCatching {
                                    context.assets.open(assetPath).bufferedReader().use { it.readText() }
                                }.getOrElse { "SIL Open Font License 1.1 ($assetPath)" }
                                inspectingLicense = fontName to text
                            }
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(fontName, style = typo.bodyMedium.copy(fontSize = 14.sp), color = colors.onSurface)
                        Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = colors.onSurfaceVariant, modifier = Modifier.size(18.dp))
                    }
                }
            }
        }
    }

    inspectingLicense?.let { (name, text) ->
        AlertDialog(
            onDismissRequest = { inspectingLicense = null },
            containerColor = colors.surfaceContainerLow,
            title = { Text("$name · SIL OFL 1.1", style = typo.editorialSubhead, color = colors.onSurface) },
            text = {
                LazyColumn(modifier = Modifier.height(320.dp)) {
                    item {
                        Text(text, style = typo.body.copy(fontSize = 12.sp), color = colors.onSurfaceVariant)
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { inspectingLicense = null }) {
                    Text("CLOSE", style = typo.monoBold.copy(fontSize = 12.sp), color = colors.primary)
                }
            }
        )
    }
}
