package com.shabeki.player.data.model

import androidx.compose.runtime.Immutable

enum class SourceType(val badge: String) {
    LOCAL("Local"),
    YTM("YT Music"),
    ARCHIVE_ORG("Hi-res"),
    RADIO("Radio"),
    AUDIOBOOK("Audiobook"),
    NAVIDROME("Navidrome")
}

enum class SurfaceMode(val label: String) {
    AUTO("AUTO"),
    DAYLIGHT_STONE("STONE"),
    KILN_CHARCOAL("KILN")
}

enum class CrateFilter(val label: String, val isPrimaryPill: Boolean = false) {
    ALL("All", isPrimaryPill = true),
    LOCAL("Local", isPrimaryPill = true),
    FAVORITES("Favorites", isPrimaryPill = true),
    PLAYLISTS("Playlists", isPrimaryPill = true),
    YTM("YT Music"),
    HI_RES("Hi-Res"),
    HISTORY("Recently Played")
}

enum class CrateSort(val label: String) {
    FILED("Recently Added"),
    TITLE("Title (A–Z)"),
    ARTIST("Artist")
}

enum class SearchCatalogSource(val label: String) {
    ALL("All Sources"),
    YTM("YT Music"),
    ARCHIVE_ORG("Hi-Res Archive"),
    RADIO("Radio"),
    NAVIDROME("Navidrome")
}

enum class MainDestination(val label: String) {
    LOUNGE("Home"),
    SEARCH("Search"),
    CRATE("Library")
}

enum class SettingsSection(val title: String) {
    OVERVIEW("Settings"),
    ACOUSTICS("Sound"),
    READER("Reader"),
    SOURCES("Sources"),
    DOWNLOADS("Downloads and storage"),
    BACKUP("Backup"),
    LOGBOOK("History"),
    MONTHLY_LEDGER("Monthly summary"),
    ABOUT("About Shabeki")
}

enum class PlatterDeckMode(val label: String) {
    TURNTABLE("Turntable"),
    SLEEVE("Cover"),
    LYRICS("Lyrics")
}

enum class CrateViewMode(val label: String) {
    SONGS("Songs"),
    ALBUMS("Albums"),
    ARTISTS("Artists"),
    FOLDERS("Folders"),
    PLAYLISTS("Playlists"),
    DECK("Saved")
}

enum class SleepTimerOption(val label: String, val minutes: Int?) {
    OFF("Off", null),
    MIN_15("15m", 15),
    MIN_30("30m", 30),
    MIN_45("45m", 45),
    MIN_60("60m", 60),
    END_OF_TRACK("Track End", -1)
}

@Immutable
data class ShabekiPlaylist(
    val id: String,
    val name: String,
    val note: String = "",
    val tracks: List<Track> = emptyList(),
    val updatedAtMs: Long = 0L,
    val sourcePlatform: String = "",
    val sourceUrl: String = "",
    val importBatchId: String = "",
    val lastSyncedAtMs: Long = 0L
) {
    val isImported: Boolean
        get() = sourcePlatform.isNotBlank()

    val canResync: Boolean
        get() = sourceUrl.startsWith("http://", ignoreCase = true) ||
            sourceUrl.startsWith("https://", ignoreCase = true)

    val totalDurationMs: Long
        get() = tracks.sumOf { it.durationMs.coerceAtLeast(0L) }
}

@Immutable
data class CacheSummary(
    val cachedCount: Int = 0,
    val usedBytes: Long = 0L,
    val limitBytes: Long = 500L * 1024L * 1024L
)

@Immutable
data class CachedTrackInfo(
    val videoId: String,
    val trackId: String,
    val title: String,
    val artist: String,
    val fileSizeBytes: Long,
    val codecLabel: String,
    val lastAccessedMs: Long
)

@Immutable
data class Track(
    val id: String,
    val title: String,
    val artist: String,
    val album: String,
    val catalogNumber: String,
    val sideCode: String,
    val durationMs: Long,
    val sourceType: SourceType,
    val mediaUri: String,
    val artworkUri: String? = null,
    val localCoverRes: String? = null,
    val albumId: Long? = null,
    val folderName: String = "",
    val codecLabel: String = "FLAC",
    val formatShort: String = "FLAC",
    val yearLabel: String = "",
    val linerNote: String = "",
    val roastPairing: String = "",
    val systemMatch: String = "",
    val ytmVideoId: String? = null,
    val artistBrowseId: String? = null,
    val relatedBrowseId: String? = null,
    val localFilePath: String? = null,
    val isLiveStream: Boolean = false,
    val streamChannelId: String? = null,
    val replayGain: ReplayGainInfo? = null,
    val sampleRateHz: Int? = null,
    val bitDepth: Int? = null
) {
    val offlineCacheKey: String?
        get() = when {
            !ytmVideoId.isNullOrBlank() -> ytmVideoId
            sourceType == SourceType.ARCHIVE_ORG || sourceType == SourceType.NAVIDROME -> id
            else -> null
        }
}

@Immutable
data class AlbumCrate(
    val id: String,
    val catalogNumber: String,
    val title: String,
    val artist: String,
    val year: String,
    val label: String,
    val filedIn: String,
    val catalogTag: String = "",
    val obiPrice: String,
    val description: String,
    val artworkUri: String? = null,
    val localCoverRes: String? = null,
    val tracks: List<Track>
)

@Immutable
data class LyricWord(
    val startMs: Long,
    val endMs: Long,
    val text: String
)

@Immutable
data class LyricLine(
    val timeMs: Long,
    val text: String,
    val endTimeMs: Long = -1L,
    val words: List<LyricWord> = emptyList(),
    val agent: String? = null,
    val isBackground: Boolean = false,
    val transliteration: String? = null
)

@Immutable
data class AlbumBackdropPalette(
    val seed: androidx.compose.ui.graphics.Color,
    val bottomLeft: androidx.compose.ui.graphics.Color,
    val bottomRight: androidx.compose.ui.graphics.Color
)

@Immutable
data class LyricsResult(
    val lines: List<LyricLine> = emptyList(),
    val isSynced: Boolean = false,
    val sourceLabel: String = "",
    val offsetMs: Long = 0L
)

enum class LyricsMotionStyle(val label: String) {
    SMOOTH("Smooth"),
    CLASSIC("Classic"),
    STATIC("Plain")
}

@Immutable
data class ReplayGainInfo(
    val trackGainDb: Float? = null,
    val albumGainDb: Float? = null,
    val trackPeak: Float = 1f,
    val albumPeak: Float = 1f
)

enum class ReplayGainMode(val label: String) {
    TRACK("Track"),
    ALBUM("Album"),
    OFF("Off")
}

@Immutable
data class OpdsFeedConfig(
    val id: String,
    val title: String,
    val url: String,
    val enabled: Boolean = true,
    val isPreset: Boolean = false
)

@Immutable
data class NavidromeConfig(
    val serverUrl: String = "",
    val username: String = "",
    val password: String = "",
    val enabled: Boolean = false
) {
    val isConfigured: Boolean
        get() = serverUrl.isNotBlank() && username.isNotBlank() && password.isNotBlank()
}

@Immutable
data class ListeningLogEntry(
    val id: Long = 0L,
    val trackId: String,
    val title: String,
    val artist: String,
    val album: String,
    val catalogNumber: String,
    val sourceType: SourceType,
    val codecLabel: String,
    val playedAtMs: Long,
    val durationPlayedMs: Long,
    val note: String = ""
)

enum class ListenerPassTheme(val label: String) {
    ESPRESSO("Espresso"),
    OXBLOOD("Oxblood"),
    SLATE("Slate"),
    MOSS("Moss")
}

@Immutable
data class ListenerProfile(
    val displayName: String = "Listener",
    val handle: String = "",
    val tagline: String = "",
    val signatureGear: String = "",
    val avatarUri: String? = null,
    val passSerial: String = "SHB-042",
    val passTheme: ListenerPassTheme = ListenerPassTheme.ESPRESSO,
    val guestModePauseHistory: Boolean = false,
    val memberSinceMs: Long = 0L,
    val updatedAtMs: Long = 0L
)

enum class EqFilterType(val code: String) {
    PK("PK"),
    LS("LS"),
    HS("HS"),
    LP("LP"),
    HP("HP")
}

@Immutable
data class ParametricEqBand(
    val frequencyHz: Float,
    val gainDb: Float = 0f,
    val q: Float = 1.41f,
    val filterType: EqFilterType = EqFilterType.PK,
    val enabled: Boolean = true
)

@Immutable
data class ParametricEqConfig(
    val preampDb: Float = 0f,
    val bands: List<ParametricEqBand> = emptyList()
)

@Immutable
data class CrossfeedConfig(
    val enabled: Boolean = false,
    val strength: Float = 0.45f,
    val cutoffHz: Float = 700f
)

@Immutable
data class VoiceClarityConfig(
    val enabled: Boolean = false,
    val autoForAudiobooks: Boolean = true,
    val amount: Float = 0.60f
)

enum class Stage3DPreset(
    val label: String,
    val defaultAzimuthDeg: Float,
    val defaultElevationDeg: Float,
    val defaultWidth: Float,
    val defaultDepth: Float,
    val defaultRoomSize: Float,
    val defaultRoomAmount: Float,
    val defaultWallMaterial: Stage3DWallMaterial
) {
    OFF("Off", 0f, 0f, 0f, 0f, 0f, 0f, Stage3DWallMaterial.WOOD),
    INTIMATE_CLUB("Intimate club", 0f, 5f, 0.55f, 0.40f, 0.35f, 0.32f, Stage3DWallMaterial.SOFT),
    STUDIO("Studio", 0f, 0f, 0.65f, 0.45f, 0.42f, 0.22f, Stage3DWallMaterial.WOOD),
    CONCERT_HALL("Concert hall", 0f, 12f, 0.90f, 0.85f, 0.88f, 0.52f, Stage3DWallMaterial.CONCRETE),
    FRONT_ROW("Front row", 0f, 4f, 0.78f, 0.28f, 0.52f, 0.26f, Stage3DWallMaterial.WOOD),
    AROUND_STAGE("Around stage", 0f, 8f, 1.00f, 0.70f, 0.68f, 0.40f, Stage3DWallMaterial.SOFT)
}

enum class Stage3DWallMaterial(val label: String) {
    SOFT("Soft"),
    WOOD("Wood"),
    CONCRETE("Concrete")
}

@Immutable
data class Stage3DConfig(
    val enabled: Boolean = false,
    val preset: Stage3DPreset = Stage3DPreset.STUDIO,
    val azimuthDeg: Float = 0f,
    val elevationDeg: Float = 0f,
    val width: Float = 0.65f,
    val depth: Float = 0.45f,
    val roomSize: Float = 0.42f,
    val roomAmount: Float = 0.22f,
    val wallMaterial: Stage3DWallMaterial = Stage3DWallMaterial.WOOD,
    val speakerSafe: Boolean = false
) {
    val isActive: Boolean
        get() = enabled && preset != Stage3DPreset.OFF

    fun withPreset(target: Stage3DPreset): Stage3DConfig = if (target == Stage3DPreset.OFF) {
        copy(enabled = false, preset = Stage3DPreset.OFF)
    } else {
        copy(
            enabled = true,
            preset = target,
            azimuthDeg = target.defaultAzimuthDeg,
            elevationDeg = target.defaultElevationDeg,
            width = target.defaultWidth,
            depth = target.defaultDepth,
            roomSize = target.defaultRoomSize,
            roomAmount = target.defaultRoomAmount,
            wallMaterial = target.defaultWallMaterial
        )
    }
}

@Immutable
data class MonoBassConfig(
    val enabled: Boolean = false,
    val cutoffHz: Float = 100f
)

enum class WarmthMode(val label: String) {
    TUBE("Tube"),
    TAPE("Tape")
}

@Immutable
data class TapeWarmthConfig(
    val enabled: Boolean = false,
    val amount: Float = 0.35f,
    val mode: WarmthMode = WarmthMode.TAPE,
    val oversample2x: Boolean = false
)

@Immutable
data class EightDRotationConfig(
    val enabled: Boolean = false,
    val rateHz: Float = 0.18f,
    val depth: Float = 0.75f
)

/** Where 3D Surround renders to. AUTO follows the current output device. */
enum class Surround3DOutputMode(val label: String) {
    AUTO("Auto"),
    HEADPHONES("Headphones"),
    SPEAKERS("Speakers")
}

/** Speaker geometry for the crosstalk canceller used in Speakers mode. */
enum class Surround3DSpeakerSpan(
    val label: String,
    val crosstalkDelayUs: Float,
    val lowCutHz: Float,
    val highCutHz: Float,
    val maxLoopGain: Float
) {
    PHONE("Phone", 95f, 400f, 7000f, 0.72f),
    LAPTOP("Laptop", 140f, 300f, 6000f, 0.70f),
    DESK("Desk speakers", 230f, 220f, 5000f, 0.62f)
}

/** Early-reflection room used in Headphones mode. */
enum class Surround3DRoomSize(
    val label: String,
    val timeScale: Float,
    val dampingHz: Float,
    val reflectionGain: Float
) {
    SMALL("Small", 1.0f, 5200f, 1.00f),
    MEDIUM("Medium", 1.8f, 4200f, 0.90f),
    LARGE("Large", 3.0f, 3200f, 0.80f)
}

enum class Surround3DPreset(
    val label: String,
    val blurb: String,
    val intensity: Float,
    val width: Float,
    val surround: Float,
    val vocalFocus: Float,
    val room: Float,
    val roomSize: Surround3DRoomSize
) {
    NATURAL("Natural", "Speakers in a quiet room", 0.70f, 0.45f, 0.40f, 0.55f, 0.25f, Surround3DRoomSize.SMALL),
    CINEMA("Cinema", "Voices up front, sound all around", 0.85f, 0.60f, 0.70f, 0.85f, 0.35f, Surround3DRoomSize.MEDIUM),
    CONCERT_HALL("Concert hall", "Big room, lots of air", 0.80f, 0.55f, 0.85f, 0.45f, 0.55f, Surround3DRoomSize.LARGE),
    CLUB("Club", "Close, punchy and tight", 0.75f, 0.40f, 0.35f, 0.40f, 0.45f, Surround3DRoomSize.SMALL),
    WIDE("Wide", "Stretches the stereo image", 0.90f, 1.00f, 0.55f, 0.30f, 0.10f, Surround3DRoomSize.SMALL),
    CUSTOM("Custom", "Your own mix", 0.70f, 0.45f, 0.40f, 0.55f, 0.25f, Surround3DRoomSize.SMALL)
}

/**
 * 3D Surround: upmixes stereo into a virtual 5.1 layout (headphones) or widens it with a
 * mono-safe crosstalk canceller (speakers). Slider edits move [preset] to CUSTOM; [outputMode]
 * and [speakerSpan] are device settings and leave the preset alone.
 */
@Immutable
data class Surround3DConfig(
    val enabled: Boolean = false,
    val preset: Surround3DPreset = Surround3DPreset.NATURAL,
    val outputMode: Surround3DOutputMode = Surround3DOutputMode.AUTO,
    val speakerSpan: Surround3DSpeakerSpan = Surround3DSpeakerSpan.PHONE,
    val intensity: Float = 0.70f,
    val width: Float = 0.45f,
    val surround: Float = 0.40f,
    val vocalFocus: Float = 0.55f,
    val room: Float = 0.25f,
    val roomSize: Surround3DRoomSize = Surround3DRoomSize.SMALL
) {
    val isActive: Boolean
        get() = enabled && intensity > 0.005f

    fun withPreset(target: Surround3DPreset): Surround3DConfig =
        if (target == Surround3DPreset.CUSTOM) {
            copy(enabled = true, preset = target)
        } else {
            copy(
                enabled = true,
                preset = target,
                intensity = target.intensity,
                width = target.width,
                surround = target.surround,
                vocalFocus = target.vocalFocus,
                room = target.room,
                roomSize = target.roomSize
            )
        }

    /** The single source of clamping, shared by the engine, the codec and the processor. */
    fun sanitized(): Surround3DConfig = copy(
        intensity = intensity.surroundFiniteOr(0.70f).coerceIn(0f, 1f),
        width = width.surroundFiniteOr(0.45f).coerceIn(0f, 1f),
        surround = surround.surroundFiniteOr(0.40f).coerceIn(0f, 1f),
        vocalFocus = vocalFocus.surroundFiniteOr(0.55f).coerceIn(0f, 1f),
        room = room.surroundFiniteOr(0.25f).coerceIn(0f, 1f)
    )
}

private fun Float.surroundFiniteOr(fallback: Float): Float = if (isFinite()) this else fallback

/** What the 3D surround processor is doing right now, read from the audio thread. Never persisted. */
enum class Surround3DLive {
    /** Switched off, or bypassed by direct USB. */
    OFF,

    /** On, but nothing is playing. */
    WAITING,

    /** Audio is passing through the effect. */
    PROCESSING,

    /** Playing, but no audio has reached the effect recently. */
    NO_AUDIO,

    /** The current track is mono, so it passes through untouched. */
    MONO_TRACK,

    /** The current track has more than two channels, so it passes through untouched. */
    MULTICHANNEL_TRACK,

    /** The current sample rate is outside what the effect supports. */
    ODD_RATE
}

/**
 * Built-in EQ presets, in millibels for the 60 / 230 / 910 / 3600 / 14000 Hz bands. Earlier versions
 * shipped curves that moved the sound by about two decibels, which most listeners could not tell from
 * no EQ at all, so these are roughly twice as strong.
 */
object EqPresets {
    val WARM_TUBE: List<Int> = listOf(350, 250, -100, 120, 250)
    const val DEFAULT_BASS_BOOST: Int = 220

    val current: Map<String, List<Int>> = linkedMapOf(
        "Warm tube" to WARM_TUBE,
        "Flat studio" to listOf(0, 0, 0, 0, 0),
        "Late night" to listOf(380, 180, 0, -180, -380),
        "Vinyl crackle" to listOf(220, 100, 220, 420, 220),
        "Bass boost" to listOf(600, 400, 80, 0, 0),
        "Bright" to listOf(-50, -50, 0, 300, 550)
    )

    /** What earlier versions saved for these names. */
    private val legacy: Map<String, List<Int>> = mapOf(
        "Warm tube" to listOf(220, 140, -60, 80, 160),
        "Late night" to listOf(260, 80, -120, 60, -80),
        "Vinyl crackle" to listOf(140, 60, 140, 220, 120)
    )

    /** A saved band set that still matches an old built-in curve moves to the new one; anything the user shaped stays. */
    fun upgradeLegacy(presetName: String, bandLevelsMb: List<Int>): List<Int> =
        if (legacy[presetName] == bandLevelsMb) current.getValue(presetName) else bandLevelsMb
}

fun normalizeEqPresetName(raw: String): String = when (raw.trim()) {
    "Kissa Warm Tube" -> "Warm tube"
    "Flat Studio", "Flat" -> "Flat studio"
    "Late Night" -> "Late night"
    "Vinyl Presence" -> "Vinyl crackle"
    else -> raw.ifBlank { "Warm tube" }
}

@Immutable
data class AudioGearProfile(
    val id: String,
    val name: String,
    val outputDeviceType: String? = null,
    val autoApplyOnConnect: Boolean = false,
    val eqEnabled: Boolean = true,
    val presetName: String = "Warm tube",
    val bandLevelsMb: List<Int> = EqPresets.WARM_TUBE,
    val bassBoostStrength: Int = 220,
    val parametricEq: ParametricEqConfig = ParametricEqConfig(),
    val autoEqName: String? = null,
    val crossfeed: CrossfeedConfig = CrossfeedConfig(),
    val voiceClarity: VoiceClarityConfig = VoiceClarityConfig(),
    val stage3D: Stage3DConfig = Stage3DConfig(),
    val monoBass: MonoBassConfig = MonoBassConfig(),
    val tapeWarmth: TapeWarmthConfig = TapeWarmthConfig(),
    val eightD: EightDRotationConfig = EightDRotationConfig(),
    val surround3D: Surround3DConfig = Surround3DConfig(),
    val loudnessBoostDb: Float = 0f,
    val replayGainMode: ReplayGainMode = ReplayGainMode.TRACK,
    val vinylCrackleEnabled: Boolean = false,
    val vinylCrackleVolume: Float = 0.25f,
    val updatedAtMs: Long = 0L
) {
    fun applyToState(current: AcousticsState): AcousticsState = current.copy(
        eqEnabled = eqEnabled,
        presetName = normalizeEqPresetName(presetName),
        bandLevelsMb = EqPresets.upgradeLegacy(normalizeEqPresetName(presetName), bandLevelsMb),
        bassBoostStrength = bassBoostStrength,
        parametricEq = parametricEq,
        autoEqName = autoEqName,
        crossfeed = crossfeed,
        voiceClarity = voiceClarity,
        stage3D = stage3D,
        monoBass = monoBass,
        tapeWarmth = tapeWarmth,
        eightD = eightD,
        surround3D = surround3D,
        loudnessBoostDb = loudnessBoostDb.coerceIn(0f, 3f),
        replayGainMode = replayGainMode,
        vinylCrackleEnabled = vinylCrackleEnabled,
        vinylCrackleVolume = vinylCrackleVolume.coerceIn(0f, 1f),
        activeGearProfileId = id
    )
}

@Immutable
data class AcousticsBackupSnapshot(
    val eqEnabled: Boolean = true,
    val presetName: String = "Warm tube",
    val bandLevelsMb: List<Int> = EqPresets.WARM_TUBE,
    val bassBoostStrength: Int = 220,
    val speedMultiplier: Float = 1.0f,
    val pitchMultiplier: Float = 1.0f,
    val usbBitPerfectRequested: Boolean = false,
    val replayGainMode: ReplayGainMode = ReplayGainMode.TRACK,
    val vinylCrackleEnabled: Boolean = false,
    val vinylCrackleVolume: Float = 0.25f,
    val parametricEq: ParametricEqConfig = ParametricEqConfig(),
    val autoEqName: String? = null,
    val crossfeed: CrossfeedConfig = CrossfeedConfig(),
    val voiceClarity: VoiceClarityConfig = VoiceClarityConfig(),
    val stage3D: Stage3DConfig = Stage3DConfig(),
    val monoBass: MonoBassConfig = MonoBassConfig(),
    val tapeWarmth: TapeWarmthConfig = TapeWarmthConfig(),
    val eightD: EightDRotationConfig = EightDRotationConfig(),
    val surround3D: Surround3DConfig = Surround3DConfig(),
    val loudnessBoostDb: Float = 0f,
    val activeGearProfileId: String? = null
) {
    fun applyToState(current: AcousticsState): AcousticsState = current.copy(
        eqEnabled = eqEnabled,
        presetName = normalizeEqPresetName(presetName),
        bandLevelsMb = bandLevelsMb,
        bassBoostStrength = bassBoostStrength,
        speedMultiplier = speedMultiplier.coerceIn(0.75f, 1.45f),
        pitchMultiplier = pitchMultiplier.coerceIn(0.75f, 1.45f),
        usbBitPerfectRequested = usbBitPerfectRequested,
        replayGainMode = replayGainMode,
        vinylCrackleEnabled = vinylCrackleEnabled,
        vinylCrackleVolume = vinylCrackleVolume.coerceIn(0f, 1f),
        parametricEq = parametricEq,
        autoEqName = autoEqName,
        crossfeed = crossfeed,
        voiceClarity = voiceClarity,
        stage3D = stage3D,
        monoBass = monoBass,
        tapeWarmth = tapeWarmth,
        eightD = eightD,
        surround3D = surround3D,
        loudnessBoostDb = loudnessBoostDb.coerceIn(0f, 3f),
        activeGearProfileId = activeGearProfileId
    )
}

@Immutable
data class AcousticsState(
    val eqEnabled: Boolean = true,
    val eqAvailable: Boolean = true,
    val presetName: String = "Warm tube",
    val bandFrequenciesHz: List<Int> = listOf(60, 230, 910, 3600, 14000),
    val bandLevelsMb: List<Int> = EqPresets.WARM_TUBE,
    val minBandLevelMb: Int = -1500,
    val maxBandLevelMb: Int = 1500,
    val speedMultiplier: Float = 1.0f,
    val pitchMultiplier: Float = 1.0f,
    val bassBoostStrength: Int = 220,
    val outputDeviceName: String = "Built-in speaker",
    val outputDeviceType: String = "INTERNAL",
    val sampleRateLabel: String = "Ready",
    val sinkCapabilitiesLabel: String = "16-bit PCM, 48 kHz",
    val hasUsbDac: Boolean = false,
    val usbBitPerfectSupported: Boolean = false,
    val usbBitPerfectRequested: Boolean = false,
    val usbBitPerfectActive: Boolean = false,
    val mixerBehaviorLabel: String = "System mixer",
    val audioSessionId: Int = 0,
    val replayGainMode: ReplayGainMode = ReplayGainMode.TRACK,
    val replayGainAppliedDb: Float? = null,
    val vinylCrackleEnabled: Boolean = false,
    val vinylCrackleVolume: Float = 0.25f,
    val parametricEq: ParametricEqConfig = ParametricEqConfig(),
    val autoEqName: String? = null,
    val crossfeed: CrossfeedConfig = CrossfeedConfig(),
    val voiceClarity: VoiceClarityConfig = VoiceClarityConfig(),
    val stage3D: Stage3DConfig = Stage3DConfig(),
    val stage3DTelemetryBands: List<Float> = List(6) { 0f },
    val monoBass: MonoBassConfig = MonoBassConfig(),
    val tapeWarmth: TapeWarmthConfig = TapeWarmthConfig(),
    val eightD: EightDRotationConfig = EightDRotationConfig(),
    val surround3D: Surround3DConfig = Surround3DConfig(),
    val loudnessBoostDb: Float = 0f,
    val limiterGrDb: Float = 0f,
    /** What Auto resolved to for the current output device. Derived, never persisted. */
    val surround3DResolvedMode: Surround3DOutputMode = Surround3DOutputMode.HEADPHONES,
    val surround3DLive: Surround3DLive = Surround3DLive.OFF,
    val activeGearProfileId: String? = null,
    /** Hold-to-compare on the Sound page: effects step aside so the original can be heard. Never persisted. */
    val compareOriginal: Boolean = false
) {
    fun toSnapshot(): AcousticsBackupSnapshot = AcousticsBackupSnapshot(
        eqEnabled = eqEnabled,
        presetName = presetName,
        bandLevelsMb = bandLevelsMb,
        bassBoostStrength = bassBoostStrength,
        speedMultiplier = speedMultiplier,
        pitchMultiplier = pitchMultiplier,
        usbBitPerfectRequested = usbBitPerfectRequested,
        replayGainMode = replayGainMode,
        vinylCrackleEnabled = vinylCrackleEnabled,
        vinylCrackleVolume = vinylCrackleVolume,
        parametricEq = parametricEq,
        autoEqName = autoEqName,
        crossfeed = crossfeed,
        voiceClarity = voiceClarity,
        stage3D = stage3D,
        monoBass = monoBass,
        tapeWarmth = tapeWarmth,
        eightD = eightD,
        surround3D = surround3D,
        loudnessBoostDb = loudnessBoostDb,
        activeGearProfileId = activeGearProfileId
    )

    fun toGearProfile(
        id: String,
        name: String,
        outputDeviceType: String? = this.outputDeviceType,
        autoApplyOnConnect: Boolean = false,
        nowMs: Long = System.currentTimeMillis()
    ): AudioGearProfile = AudioGearProfile(
        id = id,
        name = name.trim().ifBlank { "Custom Gear" },
        outputDeviceType = outputDeviceType,
        autoApplyOnConnect = autoApplyOnConnect,
        eqEnabled = eqEnabled,
        presetName = presetName,
        bandLevelsMb = EqPresets.upgradeLegacy(normalizeEqPresetName(presetName), bandLevelsMb),
        bassBoostStrength = bassBoostStrength,
        parametricEq = parametricEq,
        autoEqName = autoEqName,
        crossfeed = crossfeed,
        voiceClarity = voiceClarity,
        stage3D = stage3D,
        monoBass = monoBass,
        tapeWarmth = tapeWarmth,
        eightD = eightD,
        surround3D = surround3D,
        loudnessBoostDb = loudnessBoostDb,
        replayGainMode = replayGainMode,
        vinylCrackleEnabled = vinylCrackleEnabled,
        vinylCrackleVolume = vinylCrackleVolume,
        updatedAtMs = nowMs
    )
}

@Immutable
data class PlaybackSnapshot(
    val currentTrack: Track? = null,
    val queue: List<Track> = emptyList(),
    val isPlaying: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val isBuffering: Boolean = false,
    val shuffleEnabled: Boolean = false,
    val repeatOne: Boolean = false,
    val repeatMode: Int = 0,
    val playbackError: String? = null,
    val flipPauseMessage: String? = null
)

enum class ShabekiRoom(val label: String) {
    MUSIC("SHABEKI"),
    DOSTOY("DOSTOY")
}

enum class DostoyDestination(val label: String) {
    DESK("Home"),
    CATALOG("Search"),
    SHELF("Library")
}

enum class BookMediaType(val badge: String) {
    EBOOK("E-book"),
    AUDIOBOOK("Audiobook")
}

enum class ReaderSurfaceTheme(val label: String) {
    PAPER("Paper"),
    SEPIA("Sepia"),
    NIGHT_INK("Night Ink")
}

enum class DostoyCatalogFilter(val label: String) {
    ALL("All"),
    AUDIOBOOK("Audiobooks"),
    EBOOK("E-Books"),
    MODERN("Modern")
}

enum class BookLanguageFilter(val label: String, val isoCodes: Set<String>) {
    ALL("All Languages", emptySet()),
    ENGLISH("English", setOf("en", "eng", "english")),
    BENGALI("Bengali", setOf("bn", "ben", "bengali", "bangla", "বাংলা")),
    HINDI("Hindi", setOf("hi", "hin", "hindi", "हिन्दी")),
    RUSSIAN("Russian", setOf("ru", "rus", "russian", "русский")),
    FRENCH("French", setOf("fr", "fra", "fre", "french", "français")),
    SPANISH("Spanish", setOf("es", "spa", "spanish", "español")),
    GERMAN("German", setOf("de", "deu", "ger", "german", "deutsch"))
}

enum class ShelfFilter(val label: String) {
    ALL("All"),
    READING("Reading"),
    EBOOK("Books"),
    AUDIOBOOK("Audio"),
    SHELVES("Shelves")
}

enum class BookShelfSort(val label: String) {
    RECENT("Recently Read"),
    TITLE("Title (A–Z)"),
    AUTHOR("Author"),
    TIME_LEFT("Shortest Left"),
    FINISHED("Finished First")
}

enum class BlockKind {
    BODY,
    HEADING,
    QUOTE,
    VERSE,
    /** An ornamental break such as "* * *". */
    SEPARATOR,
    /** A heading that only repeats the chapter title. Kept so paragraph indices stay stable. */
    TITLE_ECHO,
    /** An inline picture extracted from the book file. */
    IMAGE
}

/** Picture metadata for an inline image or cover page. Dimensions may be 0 when unknown (e.g. JVM tests). */
@Immutable
data class BookImage(
    val path: String,
    val altText: String = "",
    val width: Int = 0,
    val height: Int = 0
)

/** A styled run inside one paragraph. [end] is exclusive. */
@Immutable
data class TextEmphasis(
    val start: Int,
    val end: Int,
    val italic: Boolean,
    val bold: Boolean
)

@Immutable
data class BookChapter(
    val index: Int,
    val title: String,
    val bodyParagraphs: List<String>,
    /** Paragraph index to kind. Paragraphs not listed are [BlockKind.BODY]. */
    val kinds: Map<Int, BlockKind> = emptyMap(),
    val emphasis: Map<Int, List<TextEmphasis>> = emptyMap(),
    /** Paragraph indices that start a new scene. */
    val sceneBreaks: Set<Int> = emptySet(),
    /** Paragraph index -> picture metadata for [BlockKind.IMAGE] blocks. */
    val images: Map<Int, BookImage> = emptyMap()
)

enum class ReaderFont(val label: String) {
    SERIF("Serif"),
    SANS("Sans")
}

enum class ReaderSpacing(val label: String, val multiplier: Float) {
    COMPACT("Compact", 1.35f),
    NORMAL("Normal", 1.55f),
    RELAXED("Relaxed", 1.8f)
}

enum class ReaderMargin(val label: String, val horizontalDp: Int) {
    NARROW("Narrow", 18),
    NORMAL("Normal", 28),
    WIDE("Wide", 40)
}

enum class ReaderLayout(val label: String) {
    PAGES("Pages"),
    SCROLL("Scroll")
}

enum class PageTurnStyle(val label: String) {
    FLIP("Book flip"),
    CURL("Page curl"),
    SLIDE("Slide")
}

@Immutable
data class ReaderPrefs(
    val font: ReaderFont = ReaderFont.SERIF,
    val spacing: ReaderSpacing = ReaderSpacing.NORMAL,
    val margin: ReaderMargin = ReaderMargin.NORMAL,
    val layout: ReaderLayout = ReaderLayout.PAGES,
    val turnStyle: PageTurnStyle = PageTurnStyle.CURL,
    val justify: Boolean = true,
    val keepScreenOn: Boolean = true,
    /** -1f uses system brightness; 0.05f..1.0f overrides window screen brightness inside reader. */
    val brightness: Float = -1f,
    /** 0f..1f warm amber night tone filter overlay. */
    val warmth: Float = 0f,
    val volumeKeysTurnPages: Boolean = true,
    val leftHandedTapZones: Boolean = false
)

/**
 * A place in a chapter. [item] 0 is the chapter title and item n is paragraph n - 1,
 * which matches the scroll offset that progress and bookmarks already store.
 */
@Immutable
data class ReadingPosition(
    val chapter: Int,
    val item: Int,
    val charOffset: Int = 0
)

@Immutable
data class AudiobookChapter(
    val index: Int,
    val title: String,
    val streamUrl: String,
    val durationMs: Long,
    val sizeBytes: Long = 0L
)

@Immutable
data class BookEdition(
    val id: String,
    val sourceId: String,
    val sourceName: String,
    val mediaType: BookMediaType,
    val format: String,
    val downloadUrl: String? = null,
    val externalUrl: String? = null,
    val language: String = "English",
    val fileSizeBytes: Long = 0L,
    val archiveId: String? = null,
    val availabilityNote: String = "",
    val bookId: String = "",
    val description: String = "",
    val coverUri: String? = null,
    val yearLabel: String = "",
    val chapterCount: Int = 1,
    val totalDurationMs: Long = 0L,
    val narrator: String = "",
    val chapters: List<AudiobookChapter> = emptyList()
) {
    val label: String
        get() = buildString {
            append(sourceName.ifBlank { sourceId.uppercase() })
            if (format.isNotBlank()) append(" · $format")
            if (mediaType == BookMediaType.AUDIOBOOK && totalDurationMs > 0L) {
                val totalMins = (totalDurationMs / 60_000L).toInt().coerceAtLeast(1)
                val hrs = totalMins / 60
                val mins = totalMins % 60
                val dur = if (hrs > 0) "${hrs}h ${mins}m" else "${mins}m"
                append(" · $dur")
            } else if (mediaType == BookMediaType.AUDIOBOOK && chapterCount > 1) {
                append(" · $chapterCount ch")
            }
            if (narrator.isNotBlank()) {
                append(" · ${narrator.take(16)}")
            }
            if (language.isNotBlank()) append(" · $language")
        }
}

@Immutable
data class BookItem(
    val id: String,
    val archiveId: String? = null,
    val title: String,
    val author: String,
    val mediaType: BookMediaType,
    val description: String = "",
    val coverUri: String? = null,
    val yearLabel: String = "",
    val language: String = "English",
    val sourceFormat: String = "",
    val downloadUrl: String? = null,
    val localFilePath: String? = null,
    val externalUrl: String? = null,
    val availabilityNote: String = "",
    val chapterCount: Int = 1,
    val totalDurationMs: Long = 0L,
    val fileSizeBytes: Long = 0L,
    val narrator: String = "",
    val chapters: List<AudiobookChapter> = emptyList(),
    val addedAtMs: Long = 0L,
    val sourceId: String = "",
    val sourceName: String = "",
    val wordCountEstimate: Int = 0,
    val editions: List<BookEdition> = emptyList()
) {
    val hasInAppContent: Boolean
        get() = !downloadUrl.isNullOrBlank() ||
            !localFilePath.isNullOrBlank() ||
            archiveId != null ||
            chapters.isNotEmpty() ||
            editions.any { !it.downloadUrl.isNullOrBlank() || it.archiveId != null }

    val isPreviewOnly: Boolean
        get() = !hasInAppContent
}

@Immutable
data class BookProgress(
    val bookId: String,
    val chapterIndex: Int = 0,
    val scrollOffset: Int = 0,
    val positionMs: Long = 0L,
    val progressFraction: Float = 0f,
    val isFinished: Boolean = false,
    val totalWords: Int = 0,
    val updatedAtMs: Long = 0L
)

@Immutable
data class BookShelf(
    val id: String,
    val name: String,
    val note: String = "",
    val books: List<BookItem> = emptyList(),
    val createdAtMs: Long = 0L,
    val updatedAtMs: Long = 0L
)

@Immutable
data class DailyReadingStat(
    val dateIso: String,
    val readingSeconds: Long,
    val wordsRead: Long = 0L,
    val updatedAtMs: Long = 0L
)

enum class LastSessionMode {
    NONE,
    TRACK,
    BOOK
}

@Immutable
data class TrackResumeState(
    val currentTrack: Track,
    val queue: List<Track>,
    val positionMs: Long,
    val updatedAtMs: Long = 0L
)

@Immutable
data class VinylSidesSplit(
    val sideATracks: List<Track>,
    val sideBTracks: List<Track>,
    val sideADurationMs: Long,
    val sideBDurationMs: Long
) {
    val allTracks: List<Track>
        get() = sideATracks + sideBTracks
    val sideBStartIndex: Int
        get() = sideATracks.size
}

@Immutable
data class MonthlyArtistStat(
    val artist: String,
    val totalMs: Long,
    val sessionCount: Int
)

@Immutable
data class MonthlyLedgerSummary(
    val yearMonth: String,
    val monthTitle: String,
    val listeningMinutes: Int,
    val listeningSessions: Int,
    val topArtists: List<MonthlyArtistStat>,
    val topAlbum: String,
    val readingMinutes: Int,
    val readingDaysInMonth: Int,
    val booksFinishedCount: Int,
    val finishedBookTitles: List<String>,
    val currentStreakDays: Int,
    val bestStreakDays: Int
)

@Immutable
data class ScrobbleConfig(
    val enabled: Boolean = false,
    val listenBrainzToken: String = "",
    val lastFmApiKey: String = "",
    val lastFmSecret: String = "",
    val lastFmSessionKey: String = ""
) {
    val hasListenBrainz: Boolean
        get() = listenBrainzToken.isNotBlank()
    val hasLastFm: Boolean
        get() = lastFmApiKey.isNotBlank() && lastFmSecret.isNotBlank() && lastFmSessionKey.isNotBlank()
    val isReady: Boolean
        get() = enabled && (hasListenBrainz || hasLastFm)
}

@Immutable
data class PendingScrobble(
    val id: String,
    val title: String,
    val artist: String,
    val album: String,
    val durationSec: Long,
    val timestampEpochSec: Long
)

enum class TasteGroup {
    MUSIC,
    BOOKS,
    RADIO
}

enum class TasteInterest(
    val id: String,
    val group: TasteGroup,
    val label: String,
    val isBengali: Boolean,
    val musicQuerySeed: String = "",
    val bookQuerySeed: String = "",
    val radioTag: String = "",
    val prefersIndia: Boolean = false
) {
    MUSIC_LOFI("m_lofi", TasteGroup.MUSIC, "Lo-fi", false, musicQuerySeed = "lofi chill beats"),
    MUSIC_POP("m_pop", TasteGroup.MUSIC, "Pop", false, musicQuerySeed = "pop hits essential charts"),
    MUSIC_JAZZ("m_jazz", TasteGroup.MUSIC, "Jazz", false, musicQuerySeed = "bill evans modal jazz trio"),
    MUSIC_INDIE("m_indie", TasteGroup.MUSIC, "Indie", false, musicQuerySeed = "indie acoustic live sessions"),
    MUSIC_ROCK("m_rock", TasteGroup.MUSIC, "Rock", false, musicQuerySeed = "classic rock album tracks"),
    MUSIC_HIPHOP("m_hiphop", TasteGroup.MUSIC, "Hip-Hop", false, musicQuerySeed = "hip hop rap essentials"),
    MUSIC_ELECTRONIC("m_electronic", TasteGroup.MUSIC, "Electronic", false, musicQuerySeed = "electronic dance house synth"),
    MUSIC_SOUL("m_soul", TasteGroup.MUSIC, "Soul / R&B", false, musicQuerySeed = "neo soul r&b sessions"),
    MUSIC_AMBIENT("m_ambient", TasteGroup.MUSIC, "Ambient", false, musicQuerySeed = "ambient electronic instrumental"),
    MUSIC_CLASSICAL("m_classical", TasteGroup.MUSIC, "Classical", false, musicQuerySeed = "classical orchestra piano strings"),
    MUSIC_FOLK("m_folk", TasteGroup.MUSIC, "Folk & Acoustic", false, musicQuerySeed = "acoustic folk singer songwriter"),
    MUSIC_BLUES("m_blues", TasteGroup.MUSIC, "Blues", false, musicQuerySeed = "electric acoustic blues classics"),
    MUSIC_METAL("m_metal", TasteGroup.MUSIC, "Metal", false, musicQuerySeed = "classic progressive metal"),
    MUSIC_BOLLYWOOD("m_bollywood", TasteGroup.MUSIC, "Bollywood", false, musicQuerySeed = "bollywood hindi hits essentials", prefersIndia = true),
    MUSIC_KPOP("m_kpop", TasteGroup.MUSIC, "K-Pop", false, musicQuerySeed = "k-pop hits essentials"),
    MUSIC_BENGALI("m_bn", TasteGroup.MUSIC, "বাংলা গান", true, musicQuerySeed = "bengali modern rabindra sangeet", prefersIndia = true),
    MUSIC_OLD_HINDI("m_hindi", TasteGroup.MUSIC, "Old Hindi", false, musicQuerySeed = "kishore kumar lata mangeshkar classics", prefersIndia = true),
    MUSIC_GHAZAL("m_ghazal", TasteGroup.MUSIC, "Ghazal", false, musicQuerySeed = "jagjit singh ghazal classics", prefersIndia = true),

    BOOKS_CLASSICS("b_classics", TasteGroup.BOOKS, "Classics", false, bookQuerySeed = "classics literature"),
    BOOKS_MYSTERY("b_mystery", TasteGroup.BOOKS, "Mystery", false, bookQuerySeed = "mystery detective"),
    BOOKS_POETRY("b_poetry", TasteGroup.BOOKS, "Poetry", false, bookQuerySeed = "poetry"),
    BOOKS_BENGALI("b_bn", TasteGroup.BOOKS, "বাংলা", true, bookQuerySeed = "bengali", prefersIndia = true),
    BOOKS_PHILOSOPHY("b_philosophy", TasteGroup.BOOKS, "Philosophy", false, bookQuerySeed = "philosophy"),
    BOOKS_SCIENCE("b_science", TasteGroup.BOOKS, "Science", false, bookQuerySeed = "science"),

    RADIO_NEWS("r_news", TasteGroup.RADIO, "News", false, radioTag = "news", prefersIndia = true),
    RADIO_TALK("r_talk", TasteGroup.RADIO, "Talk", false, radioTag = "talk"),
    RADIO_RETRO("r_retro", TasteGroup.RADIO, "Retro hits", false, radioTag = "oldies", prefersIndia = true),
    RADIO_CHILL("r_chill", TasteGroup.RADIO, "Chill", false, radioTag = "chillout"),
    RADIO_DEVOTIONAL("r_devotional", TasteGroup.RADIO, "Devotional", false, radioTag = "devotional", prefersIndia = true),
    RADIO_CRICKET("r_cricket", TasteGroup.RADIO, "Cricket", false, radioTag = "sports", prefersIndia = true);

    companion object {
        val DEFAULT_SELECTED_IDS: Set<String> = setOf("m_lofi", "m_jazz", "m_classical", "b_classics", "r_chill")
        val LEGACY_DEFAULT_SELECTED_IDS: Set<String> = setOf("m_lofi", "m_bn", "b_classics", "b_bn", "r_chill")
        fun byGroup(group: TasteGroup): List<TasteInterest> = entries.filter { it.group == group }
        fun fromId(id: String): TasteInterest? = entries.firstOrNull { it.id == id }
    }
}

@Immutable
data class TastePreferences(
    val selectedIds: Set<String> = TasteInterest.DEFAULT_SELECTED_IDS
) {
    fun interestsFor(group: TasteGroup): List<TasteInterest> =
        TasteInterest.byGroup(group).filter { it.id in selectedIds }

    val hasBengaliPreference: Boolean
        get() = TasteInterest.MUSIC_BENGALI.id in selectedIds || TasteInterest.BOOKS_BENGALI.id in selectedIds

    val prefersIndiaCharts: Boolean
        get() = selectedIds.any { TasteInterest.fromId(it)?.prefersIndia == true }
}

enum class SearchScope(val label: String) {
    MUSIC("Music & Radio"),
    BOOKS("Books & Audio")
}

@Immutable
data class RankedHotItem<T>(
    val rank: Int,
    val item: T
)

@Immutable
data class HotShelf<T>(
    val key: String,
    val title: String,
    val sourceLine: String,
    val items: List<RankedHotItem<T>> = emptyList(),
    val isLoading: Boolean = false
)

@Immutable
data class TopChartPlaylist(
    val id: String,
    val regionCode: String,
    val title: String,
    val subtitle: String,
    val sourceLine: String,
    val tracks: List<Track> = emptyList(),
    val accentHex: Long,
    val secondaryHex: Long,
    /** "MOTIF:palette:seed" of the printed series sleeve a recommended playlist wears; blank for the chart editions. */
    val artSpec: String = ""
)

@Immutable
data class HotCatalogState(
    val activeMusicChipId: String = "for_you",
    val activeBookChipId: String = "for_you",
    val topChartsPlaylists: List<TopChartPlaylist> = emptyList(),
    val isLoadingTopCharts: Boolean = false,
    val musicMainstream: HotShelf<Track> = HotShelf(
        key = "hot_music",
        title = "For your taste",
        sourceLine = "Picked around your music genres"
    ),
    val musicRadio: HotShelf<Track> = HotShelf(
        key = "hot_radio",
        title = "Lossless radio",
        sourceLine = "Radio Browser"
    ),
    val musicHiRes: HotShelf<Track> = HotShelf(
        key = "hot_hires",
        title = "Hi-res concerts",
        sourceLine = "Internet Archive"
    ),
    val musicPersonal: HotShelf<Track> = HotShelf(
        key = "hot_own_music",
        title = "Hot for you",
        sourceLine = "On this phone"
    ),
    val booksEbooks: HotShelf<BookItem> = HotShelf(
        key = "hot_ebooks",
        title = "Free classics",
        sourceLine = "Standard Ebooks and Project Gutenberg"
    ),
    val booksAudiobooks: HotShelf<BookItem> = HotShelf(
        key = "hot_audiobooks",
        title = "Audiobooks",
        sourceLine = "LibriVox"
    ),
    val booksPersonal: HotShelf<BookItem> = HotShelf(
        key = "hot_own_books",
        title = "Most read",
        sourceLine = "On this phone"
    ),
    val musicQuickPicks: HotShelf<Track> = HotShelf(
        key = "rec_quick_picks",
        title = "Made for you",
        sourceLine = "Based on what you play"
    ),
    val musicForgotten: HotShelf<Track> = HotShelf(
        key = "rec_forgotten",
        title = "Forgotten favorites",
        sourceLine = "Loved on this phone"
    ),
    val musicRecommendationShelves: List<HotShelf<Track>> = emptyList(),
    /** Mood mixes (late night, deep cuts, live...) for the active genre tab; they fill that tab's crate on Home. */
    val stageMixes: List<HotShelf<Track>> = emptyList(),
    /** The tab [stageMixes] were made for, so a stale set is never shown under another tab. */
    val stageMixesChipId: String = ""
) {
    fun findTrackShelf(shelfKey: String): HotShelf<Track>? = when (shelfKey) {
        musicMainstream.key -> musicMainstream
        musicRadio.key -> musicRadio
        musicHiRes.key -> musicHiRes
        musicPersonal.key -> musicPersonal
        musicQuickPicks.key -> musicQuickPicks
        musicForgotten.key -> musicForgotten
        else -> musicRecommendationShelves.firstOrNull { it.key == shelfKey }
    }
}

@Immutable
data class SearchQuerySuggestion(
    val query: String,
    val tag: String = "",
    val isRecent: Boolean = false,
    val isLiveAction: Boolean = false
)

@Immutable
data class SkipSignal(
    val timestampMs: Long,
    val trackId: String,
    val artist: String
)

enum class MigrationSource(val code: String, val label: String) {
    SPOTIFY("spotify", "Spotify"),
    APPLE_MUSIC("apple", "Apple Music"),
    YOUTUBE_MUSIC("ytm", "YouTube Music"),
    DEEZER("deezer", "Deezer"),
    SOUNDCLOUD("soundcloud", "SoundCloud"),
    CSV("csv", "CSV"),
    M3U("m3u", "M3U / PLS"),
    JSON("json", "Shabeki JSON"),
    TEXT("text", "Text List");

    companion object {
        fun fromCode(raw: String?): MigrationSource? {
            val clean = raw?.trim()?.lowercase().orEmpty()
            if (clean.isEmpty()) return null
            return entries.firstOrNull { it.code == clean }
        }

        fun labelFor(raw: String?): String = fromCode(raw)?.label ?: raw?.trim().orEmpty()
    }
}

@Immutable
data class MigratedTrackCandidate(
    val title: String,
    val artist: String,
    val album: String = "",
    val durationMs: Long = 0L,
    val artworkUri: String? = null,
    val ytmVideoId: String? = null,
    val mediaUri: String = ""
)

@Immutable
data class ParsedExternalPlaylist(
    val name: String,
    val note: String = "",
    val source: MigrationSource,
    val sourceUrl: String = "",
    val candidates: List<MigratedTrackCandidate> = emptyList(),
    val alreadyResolvedTracks: List<Track> = emptyList()
)

@Immutable
data class ImportBatchRecord(
    val batchId: String,
    val platform: String,
    val label: String,
    val timestampMs: Long,
    val playlistIds: List<String>,
    val addedSavedYtmIds: List<String> = emptyList()
)

enum class MigrationPhase {
    IDLE,
    READING_SOURCE,
    PREVIEW_READY,
    MATCHING,
    DONE,
    ERROR
}

@Immutable
data class PlaylistMigrationUiState(
    val isSheetOpen: Boolean = false,
    val phase: MigrationPhase = MigrationPhase.IDLE,
    val sourceLabel: String = "",
    val editablePlaylistName: String = "",
    val sourceUrl: String = "",
    val previewPlaylists: List<ParsedExternalPlaylist> = emptyList(),
    val processedCount: Int = 0,
    val totalCount: Int = 0,
    val matchedLocalCount: Int = 0,
    val matchedOnlineCount: Int = 0,
    val notFoundLines: List<String> = emptyList(),
    val importedPlaylistId: String? = null,
    val errorMessage: String? = null
) {
    val matchedTotalCount: Int
        get() = matchedLocalCount + matchedOnlineCount

    val isRunning: Boolean
        get() = phase == MigrationPhase.READING_SOURCE || phase == MigrationPhase.MATCHING
}

enum class LibraryQuickHub {
    NONE,
    FAVORITES,
    OFFLINE,
    IMPORTED
}

enum class LibraryLayoutMode {
    LIST,
    GRID
}
