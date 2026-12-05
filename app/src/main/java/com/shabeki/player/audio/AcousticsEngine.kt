package com.shabeki.player.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioDeviceInfo
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioMixerAttributes
import android.os.Build
import androidx.annotation.OptIn
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.util.UnstableApi
import com.shabeki.player.data.model.AcousticsBackupSnapshot
import com.shabeki.player.data.model.AcousticsState
import com.shabeki.player.data.model.AudioGearProfile
import com.shabeki.player.data.model.CrossfeedConfig
import com.shabeki.player.data.model.EightDRotationConfig
import com.shabeki.player.data.model.MonoBassConfig
import com.shabeki.player.data.model.ParametricEqConfig
import com.shabeki.player.data.model.ReplayGainInfo
import com.shabeki.player.data.model.ReplayGainMode
import com.shabeki.player.data.model.Stage3DConfig
import com.shabeki.player.data.model.Stage3DPreset
import com.shabeki.player.data.model.Stage3DWallMaterial
import com.shabeki.player.data.model.TapeWarmthConfig
import com.shabeki.player.data.model.VoiceClarityConfig
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlin.math.abs
import kotlin.math.roundToInt

data class ResolvedTrackAudioSpec(
    val trackId: String?,
    val mediaUri: String,
    val sampleRateHz: Int?,
    val bitDepth: Int?,
    val codecLabel: String,
    val formatShort: String
)

@OptIn(UnstableApi::class)
class AcousticsEngine(private val context: Context) {

    @Volatile
    private var currentSessionId: Int = 0
    @Volatile
    private var currentTelemetryTrackId: String? = null
    @Volatile
    private var currentSourceSampleRateHz: Int = 0
    @Volatile
    private var currentSourceBitDepth: Int? = null
    @Volatile
    private var currentReplayGainInfo: ReplayGainInfo? = null
    @Volatile
    private var isAudiobookPlaybackActive: Boolean = false
    @Volatile
    private var lastConnectedOutputDeviceType: String? = null
    private var lastAppliedStage3DConfig: Stage3DConfig? = null

    @Volatile
    private var gearProfiles: List<AudioGearProfile> = emptyList()

    @Volatile
    private var negotiatedUsbBitPerfectEncoding: Int? = null

    val replayGainProcessor = ReplayGainAudioProcessor()
    val voiceClarityProcessor = VoiceClarityAudioProcessor()
    val parametricEqProcessor = ParametricEqAudioProcessor()
    val vintageWarmthProcessor = VintageWarmthAudioProcessor()
    val crossfeedProcessor = CrossfeedAudioProcessor()
    val stage3DProcessor = Stage3DAudioProcessor()
    val eightDRotationProcessor = EightDRotationAudioProcessor()
    val vinylCrackleProcessor = VinylCrackleAudioProcessor()
    val lookaheadLimiterProcessor = LookaheadLimiterAudioProcessor()

    private val _state = MutableStateFlow(AcousticsState())
    val state: StateFlow<AcousticsState> = _state.asStateFlow()

    private val _isVoiceClarityAutoActive = MutableStateFlow(false)
    val isVoiceClarityAutoActive: StateFlow<Boolean> = _isVoiceClarityAutoActive.asStateFlow()

    private val _resolvedTrackSpecs = MutableSharedFlow<ResolvedTrackAudioSpec>(extraBufferCapacity = 8)
    val resolvedTrackSpecs: SharedFlow<ResolvedTrackAudioSpec> = _resolvedTrackSpecs.asSharedFlow()

    var onGearProfileAutoApplied: ((AudioGearProfile) -> Unit)? = null

    val presets: Map<String, List<Int>> = mapOf(
        "Warm tube" to listOf(220, 140, -60, 80, 160),
        "Flat studio" to listOf(0, 0, 0, 0, 0),
        "Late night" to listOf(260, 80, -120, 60, -80),
        "Vinyl crackle" to listOf(140, 60, 140, 220, 120)
    )

    private val musicAudioAttributes: AudioAttributes = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_MEDIA)
        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
        .build()

    init {
        syncAllProcessors(forceEqUpdate = true, forceStageUpdate = true)
    }

    fun buildOrderedAudioProcessors(): Array<AudioProcessor> = arrayOf(
        replayGainProcessor,
        voiceClarityProcessor,
        parametricEqProcessor,
        vintageWarmthProcessor,
        crossfeedProcessor,
        stage3DProcessor,
        eightDRotationProcessor,
        vinylCrackleProcessor,
        lookaheadLimiterProcessor
    )

    fun setAvailableGearProfiles(profiles: List<AudioGearProfile>) {
        gearProfiles = profiles
    }

    fun setActiveGearProfileId(profileId: String?) {
        _state.update { it.copy(activeGearProfileId = profileId?.trim()?.takeIf { s -> s.isNotEmpty() }) }
    }

    fun applyGearProfile(profile: AudioGearProfile) {
        _state.update { current ->
            val applied = profile.applyToState(current)
            applied.copy(
                mixerBehaviorLabel = computeDefaultMixerLabel(applied)
            )
        }
        syncAllProcessors(forceEqUpdate = true, forceStageUpdate = true)
        recomputeReplayGain()
        if (_state.value.hasUsbDac) {
            refreshOutputDevice()
        }
    }

    fun applyBackupSnapshot(snapshot: AcousticsBackupSnapshot) {
        _state.update { current ->
            val applied = snapshot.applyToState(current)
            applied.copy(
                mixerBehaviorLabel = computeDefaultMixerLabel(applied)
            )
        }
        syncAllProcessors(forceEqUpdate = true, forceStageUpdate = true)
        recomputeReplayGain()
        refreshOutputDevice()
    }

    fun refreshOutputDevice() {
        val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return
        val outputs = am.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
        val priority = buildList {
            add(AudioDeviceInfo.TYPE_USB_DEVICE to "USB DAC")
            add(AudioDeviceInfo.TYPE_USB_HEADSET to "USB AUDIO")
            add(AudioDeviceInfo.TYPE_WIRED_HEADPHONES to "WIRED")
            add(AudioDeviceInfo.TYPE_WIRED_HEADSET to "WIRED")
            add(AudioDeviceInfo.TYPE_BLUETOOTH_A2DP to "BLUETOOTH")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                add(AudioDeviceInfo.TYPE_BLE_HEADSET to "BLE AUDIO")
            }
            add(AudioDeviceInfo.TYPE_BUILTIN_SPEAKER to "INTERNAL")
        }
        var pickedDevice: AudioDeviceInfo? = null
        var pickedName = "Built-in speaker"
        var pickedType = "INTERNAL"
        for ((type, label) in priority) {
            val match = outputs.firstOrNull { it.type == type }
            if (match != null) {
                pickedDevice = match
                pickedName = match.productName?.toString()?.takeIf { it.isNotBlank() } ?: label
                pickedType = label
                break
            }
        }

        val usbDevice = outputs.firstOrNull {
            it.type == AudioDeviceInfo.TYPE_USB_DEVICE ||
                it.type == AudioDeviceInfo.TYPE_USB_HEADSET ||
                it.type == AudioDeviceInfo.TYPE_USB_ACCESSORY
        }
        val hasUsbDac = usbDevice != null
        val activeSinkForCaps = pickedDevice ?: usbDevice

        val sinkCaps = formatSinkCapabilities(am, activeSinkForCaps)
        var bitPerfectSupported = false
        var bitPerfectActive = false
        var mixerLabel = computeDefaultMixerLabel(_state.value)
        var chosenEncoding: Int? = null

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE && usbDevice != null) {
            val supportedAttrs = runCatching { am.getSupportedMixerAttributes(usbDevice) }.getOrDefault(emptyList())
            val bitPerfectChoices = supportedAttrs.filter {
                it.mixerBehavior == AudioMixerAttributes.MIXER_BEHAVIOR_BIT_PERFECT
            }
            bitPerfectSupported = bitPerfectChoices.isNotEmpty()
            if (_state.value.usbBitPerfectRequested && bitPerfectChoices.isNotEmpty()) {
                val chosen = pickBestBitPerfectAttributes(
                    choices = bitPerfectChoices,
                    targetSampleRateHz = currentSourceSampleRateHz,
                    targetBitDepth = currentSourceBitDepth
                )
                if (chosen != null) {
                    val applied = runCatching {
                        am.setPreferredMixerAttributes(musicAudioAttributes, usbDevice, chosen)
                    }.getOrDefault(false)
                    if (applied) {
                        val fmt = chosen.format
                        chosenEncoding = fmt.encoding
                        val srK = formatKhz(fmt.sampleRate)
                        val bits = pcmEncodingBits(fmt.encoding) ?: 24
                        val sourceRate = currentSourceSampleRateHz
                        val sourceBits = currentSourceBitDepth
                        when {
                            sourceRate <= 0 -> mixerLabel = "Direct USB ($bits-bit, $srK)"
                            sourceRate != fmt.sampleRate ->
                                mixerLabel = "System mixer (no ${formatKhz(sourceRate)} mode)"
                            sourceBits != null && bits < sourceBits ->
                                mixerLabel = "System mixer (DAC is $bits-bit)"
                            else -> {
                                bitPerfectActive = true
                                mixerLabel = "Direct USB ($bits-bit, $srK)"
                            }
                        }
                    }
                }
            } else if (!_state.value.usbBitPerfectRequested && bitPerfectSupported) {
                runCatching { am.clearPreferredMixerAttributes(musicAudioAttributes, usbDevice) }
            }
        }
        negotiatedUsbBitPerfectEncoding = chosenEncoding

        val prevType = lastConnectedOutputDeviceType
        lastConnectedOutputDeviceType = pickedType

        _state.update {
            it.copy(
                outputDeviceName = pickedName,
                outputDeviceType = pickedType,
                sinkCapabilitiesLabel = sinkCaps,
                hasUsbDac = hasUsbDac,
                usbBitPerfectSupported = bitPerfectSupported,
                usbBitPerfectActive = bitPerfectActive,
                mixerBehaviorLabel = mixerLabel
            )
        }

        if (prevType != null && prevType != pickedType) {
            findMatchingAutoGearProfile(pickedType)?.let { matchedProfile ->
                if (matchedProfile.id != _state.value.activeGearProfileId) {
                    _state.update { cur ->
                        val next = matchedProfile.applyToState(cur)
                        next.copy(
                            mixerBehaviorLabel = if (bitPerfectActive) cur.mixerBehaviorLabel else computeDefaultMixerLabel(next)
                        )
                    }
                    syncAllProcessors(forceEqUpdate = true, forceStageUpdate = true)
                    recomputeReplayGain()
                    onGearProfileAutoApplied?.invoke(matchedProfile)
                    return
                }
            }
        }

        syncAllBitPerfectBypass()
        recomputeReplayGain()
        syncVoiceClarity()
        syncVinylCrackleProcessor()
    }

    fun shouldPreferIntegerOutputForBitPerfect(sampleRateHz: Int): Boolean {
        val st = _state.value
        if (!st.usbBitPerfectRequested || !st.hasUsbDac || !st.usbBitPerfectSupported) return false
        val enc = negotiatedUsbBitPerfectEncoding
        if (enc != null) {
            return enc != AudioFormat.ENCODING_PCM_FLOAT
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return false
            val usbDevice = am.getDevices(AudioManager.GET_DEVICES_OUTPUTS).firstOrNull {
                it.type == AudioDeviceInfo.TYPE_USB_DEVICE ||
                    it.type == AudioDeviceInfo.TYPE_USB_HEADSET ||
                    it.type == AudioDeviceInfo.TYPE_USB_ACCESSORY
            } ?: return false
            val choices = runCatching { am.getSupportedMixerAttributes(usbDevice) }
                .getOrDefault(emptyList())
                .filter { it.mixerBehavior == AudioMixerAttributes.MIXER_BEHAVIOR_BIT_PERFECT }
            val chosen = pickBestBitPerfectAttributes(choices, sampleRateHz, currentSourceBitDepth)
            if (chosen != null) {
                return chosen.format.encoding != AudioFormat.ENCODING_PCM_FLOAT
            }
        }
        return false
    }

    private fun findMatchingAutoGearProfile(outputDeviceType: String): AudioGearProfile? {
        val autoProfiles = gearProfiles.filter { it.autoApplyOnConnect && !it.outputDeviceType.isNullOrBlank() }
        if (autoProfiles.isEmpty()) return null
        val exact = autoProfiles.firstOrNull { it.outputDeviceType.equals(outputDeviceType, ignoreCase = true) }
        if (exact != null) return exact
        if (outputDeviceType.startsWith("USB", ignoreCase = true)) {
            return autoProfiles.firstOrNull { it.outputDeviceType?.startsWith("USB", ignoreCase = true) == true }
        }
        return null
    }

    fun beginTrackTelemetry(
        trackId: String?,
        sampleRateHz: Int? = null,
        bitDepthBits: Int? = null,
        codecLabel: String? = null
    ) {
        currentTelemetryTrackId = trackId
        currentSourceSampleRateHz = sampleRateHz?.takeIf { it > 0 } ?: 0
        currentSourceBitDepth = bitDepthBits
        if (sampleRateHz != null || bitDepthBits != null || !codecLabel.isNullOrBlank()) {
            updateActiveAudioTelemetry(sampleRateHz, bitDepthBits, codecLabel, trackId = trackId)
        } else {
            _state.update { it.copy(sampleRateLabel = "Ready") }
        }
    }

    fun updateActiveAudioTelemetry(
        sampleRateHz: Int?,
        bitDepthBits: Int?,
        codecLabel: String?,
        trackId: String? = null
    ) {
        val isNewTrack = trackId != null && trackId != currentTelemetryTrackId
        if (trackId != null) {
            currentTelemetryTrackId = trackId
        }

        val incomingSr = sampleRateHz?.takeIf { it > 0 }
        val effectiveSr = incomingSr ?: if (!isNewTrack) currentSourceSampleRateHz.takeIf { it > 0 } else null
        val effectiveBits = bitDepthBits ?: if (!isNewTrack) currentSourceBitDepth else null

        val rateChanged = (effectiveSr ?: 0) != currentSourceSampleRateHz || effectiveBits != currentSourceBitDepth
        currentSourceSampleRateHz = effectiveSr ?: 0
        currentSourceBitDepth = effectiveBits

        if (rateChanged && _state.value.usbBitPerfectRequested) {
            refreshOutputDevice()
        }

        val bitsText = effectiveBits?.let { "$it-bit" }
        val srText = effectiveSr?.let(::formatKhz)
        val normalizedCodec = codecLabel?.trim()?.takeIf { it.isNotBlank() }?.let { raw ->
            if (bitsText != null && raw.contains("-BIT", ignoreCase = true)) {
                raw.substringAfter("·").trim().ifBlank { "FLAC" }
            } else {
                raw
            }
        }
        val combined = listOfNotNull(normalizedCodec, bitsText, srText)
            .joinToString(", ")
            .ifBlank { "Ready" }

        _state.update { it.copy(sampleRateLabel = combined) }
    }

    fun publishResolvedTrackSpec(spec: ResolvedTrackAudioSpec) {
        _resolvedTrackSpecs.tryEmit(spec)
    }

    fun setReplayGainMode(mode: ReplayGainMode) {
        _state.update { it.copy(replayGainMode = mode) }
        recomputeReplayGain()
    }

    fun setLoudnessBoostDb(db: Float) {
        val clamped = db.coerceIn(0f, ReplayGainTagParser.MAX_LOUDNESS_BOOST_DB)
        _state.update { it.copy(loudnessBoostDb = clamped) }
        syncLoudnessBoost()
    }

    fun setVinylCrackle(enabled: Boolean, volume: Float) {
        val clampedVol = volume.coerceIn(0f, 1f)
        _state.update { it.copy(vinylCrackleEnabled = enabled, vinylCrackleVolume = clampedVol) }
        syncVinylCrackleProcessor()
    }

    fun setCrossfeed(config: CrossfeedConfig) {
        val clean = config.copy(
            strength = config.strength.coerceIn(0f, 1f),
            cutoffHz = config.cutoffHz.coerceIn(350f, 1500f)
        )
        _state.update { it.copy(crossfeed = clean) }
        crossfeedProcessor.applyConfig(clean)
        crossfeedProcessor.bitPerfectBypass = _state.value.usbBitPerfectActive
    }

    fun setVoiceClarity(config: VoiceClarityConfig) {
        val clean = config.copy(amount = config.amount.coerceIn(0f, 1f))
        _state.update { it.copy(voiceClarity = clean) }
        syncVoiceClarity()
    }

    fun setAudiobookPlaybackActive(active: Boolean) {
        if (isAudiobookPlaybackActive == active) return
        isAudiobookPlaybackActive = active
        syncVoiceClarity()
    }

    fun setStage3DConfig(config: Stage3DConfig) {
        val clean = sanitizeStage3DConfig(config)
        _state.update {
            it.copy(
                stage3D = clean,
                stage3DTelemetryBands = if (clean.isActive) it.stage3DTelemetryBands else ZERO_TELEMETRY_BANDS
            )
        }
        syncStage3DProcessor(force = true)
    }

    fun selectStage3DPreset(preset: Stage3DPreset) {
        val next = _state.value.stage3D.withPreset(preset)
        setStage3DConfig(next)
    }

    fun setStage3DEnabled(enabled: Boolean) {
        val cur = _state.value.stage3D
        val next = if (enabled && cur.preset == Stage3DPreset.OFF) {
            cur.withPreset(Stage3DPreset.STUDIO)
        } else {
            cur.copy(enabled = enabled)
        }
        setStage3DConfig(next)
    }

    fun setStage3DWallMaterial(material: Stage3DWallMaterial) {
        setStage3DConfig(_state.value.stage3D.copy(wallMaterial = material))
    }

    fun updateStage3DParams(
        azimuthDeg: Float? = null,
        elevationDeg: Float? = null,
        width: Float? = null,
        depth: Float? = null,
        roomSize: Float? = null,
        roomAmount: Float? = null,
        wallMaterial: Stage3DWallMaterial? = null,
        speakerSafe: Boolean? = null
    ) {
        val cur = _state.value.stage3D
        val next = cur.copy(
            azimuthDeg = azimuthDeg ?: cur.azimuthDeg,
            elevationDeg = elevationDeg ?: cur.elevationDeg,
            width = width ?: cur.width,
            depth = depth ?: cur.depth,
            roomSize = roomSize ?: cur.roomSize,
            roomAmount = roomAmount ?: cur.roomAmount,
            wallMaterial = wallMaterial ?: cur.wallMaterial,
            speakerSafe = speakerSafe ?: cur.speakerSafe
        )
        setStage3DConfig(next)
    }

    fun setMonoBass(config: MonoBassConfig) {
        val clean = config.copy(cutoffHz = config.cutoffHz.coerceIn(60f, 160f))
        _state.update { it.copy(monoBass = clean) }
        syncWarmthProcessor()
    }

    fun setTapeWarmth(config: TapeWarmthConfig) {
        val clean = config.copy(amount = config.amount.coerceIn(0f, 1f))
        _state.update { it.copy(tapeWarmth = clean) }
        syncWarmthProcessor()
    }

    fun setEightD(config: EightDRotationConfig) {
        val clean = config.copy(
            rateHz = config.rateHz.coerceIn(0.03f, 2.0f),
            depth = config.depth.coerceIn(0f, 1f)
        )
        _state.update { it.copy(eightD = clean) }
        eightDRotationProcessor.applyConfig(clean)
        eightDRotationProcessor.bitPerfectBypass = _state.value.usbBitPerfectActive
    }

    fun importAutoEqText(rawText: String, fileName: String? = null): Result<ParametricEqConfig> {
        val cleanText = rawText.trim()
        if (cleanText.isEmpty()) {
            return Result.failure(IllegalArgumentException("AutoEQ file is empty"))
        }
        val cleanName = fileName
            ?.substringAfterLast('/')
            ?.substringAfterLast('\\')
            ?.replace(Regex("""\.txt$""", RegexOption.IGNORE_CASE), "")
            ?.trim()
            ?.takeIf { it.isNotBlank() }
            ?: "AutoEQ"

        val parsed = AutoEqParser.parse(
            text = cleanText,
            name = cleanName,
            maxBands = ParametricEqAudioProcessor.MAX_AUTO_EQ_BANDS
        )
        if (parsed.bands.isEmpty() && abs(parsed.preampDb) < 0.01f) {
            return Result.failure(IllegalArgumentException("No valid ParametricEQ filter bands found"))
        }
        val modelConfig = AutoEqParser.parseToConfig(cleanText, maxBands = ParametricEqAudioProcessor.MAX_AUTO_EQ_BANDS)
        _state.update { cur ->
            cur.copy(
                eqEnabled = true,
                usbBitPerfectRequested = false,
                parametricEq = modelConfig,
                autoEqName = cleanName,
                mixerBehaviorLabel = "32-bit DSP, EQ on"
            )
        }
        parametricEqProcessor.enabled = true
        parametricEqProcessor.applyParametricEqConfig(modelConfig, cleanName)
        if (_state.value.hasUsbDac || _state.value.usbBitPerfectActive) {
            refreshOutputDevice()
        } else {
            syncAllBitPerfectBypass()
        }
        return Result.success(modelConfig)
    }

    fun clearAutoEq() {
        _state.update {
            it.copy(
                parametricEq = ParametricEqConfig(),
                autoEqName = null
            )
        }
        parametricEqProcessor.clearAutoEq()
    }

    fun updateActiveTrackReplayGain(info: ReplayGainInfo?) {
        currentReplayGainInfo = info
        recomputeReplayGain()
    }

    fun setUsbBitPerfectEnabled(enabled: Boolean) {
        if (enabled == _state.value.usbBitPerfectRequested && !enabled) {
            return
        }
        _state.update {
            it.copy(usbBitPerfectRequested = enabled)
        }
        if (enabled) {
            setEqEnabled(false)
        }
        refreshOutputDevice()
    }

    fun attachAudioSession(sessionId: Int) {
        if (sessionId <= 0 || sessionId == currentSessionId) return
        currentSessionId = sessionId
        _state.update {
            it.copy(
                eqAvailable = true,
                audioSessionId = sessionId
            )
        }
        refreshOutputDevice()
    }

    fun setEqEnabled(enabled: Boolean) {
        parametricEqProcessor.enabled = enabled
        _state.update {
            val newReq = if (enabled) false else it.usbBitPerfectRequested
            it.copy(
                eqEnabled = enabled,
                usbBitPerfectRequested = newReq,
                mixerBehaviorLabel = when {
                    it.usbBitPerfectActive && !enabled -> it.mixerBehaviorLabel
                    enabled -> "32-bit DSP, EQ on"
                    else -> "32-bit DSP, EQ off"
                }
            )
        }
        if (enabled && (_state.value.hasUsbDac || _state.value.usbBitPerfectActive)) {
            refreshOutputDevice()
        }
    }

    fun setBandLevel(bandIndex: Int, levelMb: Int) {
        val st = _state.value
        if (bandIndex !in st.bandLevelsMb.indices) return
        val clamped = levelMb.coerceIn(st.minBandLevelMb, st.maxBandLevelMb)
        val updated = st.bandLevelsMb.toMutableList().apply {
            set(bandIndex, clamped)
        }
        parametricEqProcessor.setManualBandLevelMb(bandIndex, clamped)
        _state.update { it.copy(bandLevelsMb = updated, presetName = "Custom") }
    }

    fun applyPreset(name: String) {
        val canonical = com.shabeki.player.data.model.normalizeEqPresetName(name)
        val target = presets[canonical] ?: return
        val st = _state.value
        val updated = st.bandFrequenciesHz.indices.map { idx ->
            target.getOrElse(idx) { 0 }.coerceIn(st.minBandLevelMb, st.maxBandLevelMb)
        }
        parametricEqProcessor.setManualBandLevelsMb(updated)
        _state.update { it.copy(bandLevelsMb = updated, presetName = canonical) }
    }

    fun setBassBoost(strength: Int) {
        val clamped = strength.coerceIn(0, 1000)
        parametricEqProcessor.setBassBoostStrength(clamped)
        _state.update { it.copy(bassBoostStrength = clamped) }
    }

    fun updateSpeedAndPitch(speed: Float, pitch: Float) {
        _state.update {
            it.copy(
                speedMultiplier = ((speed * 100f).roundToInt() / 100f).coerceIn(0.75f, 1.45f),
                pitchMultiplier = ((pitch * 100f).roundToInt() / 100f).coerceIn(0.75f, 1.45f)
            )
        }
    }

    fun pollLiveTelemetry(isPlaying: Boolean) {
        val st = _state.value
        val gr = if (isPlaying && !st.usbBitPerfectActive) {
            lookaheadLimiterProcessor.gainReductionDb.coerceAtLeast(0f)
        } else {
            0f
        }
        val bands = if (isPlaying && !st.usbBitPerfectActive && st.stage3D.isActive) {
            stage3DProcessor.getBandTelemetry().toList()
        } else {
            ZERO_TELEMETRY_BANDS
        }
        val grChanged = abs(gr - st.limiterGrDb) >= 0.02f || (gr == 0f && st.limiterGrDb != 0f)
        val bandsChanged = bands != st.stage3DTelemetryBands
        if (grChanged || bandsChanged) {
            _state.update {
                it.copy(
                    limiterGrDb = gr,
                    stage3DTelemetryBands = bands
                )
            }
        }
    }

    fun releaseEffects() {
        currentSessionId = 0
        isAudiobookPlaybackActive = false
        syncVoiceClarity()
        pollLiveTelemetry(false)
    }

    private fun syncAllProcessors(forceEqUpdate: Boolean, forceStageUpdate: Boolean) {
        val st = _state.value
        syncAllBitPerfectBypass()

        if (forceEqUpdate) {
            parametricEqProcessor.enabled = st.eqEnabled
            parametricEqProcessor.setManualBandFrequenciesHz(st.bandFrequenciesHz)
            parametricEqProcessor.setManualBandLevelsMb(st.bandLevelsMb)
            parametricEqProcessor.setBassBoostStrength(st.bassBoostStrength)
            parametricEqProcessor.applyParametricEqConfig(st.parametricEq, st.autoEqName)
        }
        crossfeedProcessor.applyConfig(st.crossfeed)
        syncVoiceClarity()
        syncStage3DProcessor(force = forceStageUpdate)
        syncWarmthProcessor()
        eightDRotationProcessor.applyConfig(st.eightD)
        syncVinylCrackleProcessor()
        syncLoudnessBoost()
    }

    private fun syncAllBitPerfectBypass() {
        val bypass = _state.value.usbBitPerfectActive
        replayGainProcessor.bitPerfectBypass = bypass
        voiceClarityProcessor.bitPerfectBypass = bypass
        parametricEqProcessor.bitPerfectBypass = bypass
        vintageWarmthProcessor.bitPerfectBypass = bypass
        crossfeedProcessor.bitPerfectBypass = bypass
        stage3DProcessor.bitPerfectBypass = bypass
        eightDRotationProcessor.bitPerfectBypass = bypass
        vinylCrackleProcessor.bitPerfectBypass = bypass
        lookaheadLimiterProcessor.bitPerfectBypass = bypass
        lookaheadLimiterProcessor.enabled = !bypass
    }

    private fun syncVoiceClarity() {
        val st = _state.value
        val autoActive = isAudiobookPlaybackActive && st.voiceClarity.autoForAudiobooks && !st.usbBitPerfectActive
        _isVoiceClarityAutoActive.value = autoActive
        voiceClarityProcessor.applyConfig(
            config = st.voiceClarity,
            forceActive = isAudiobookPlaybackActive && st.voiceClarity.autoForAudiobooks
        )
        voiceClarityProcessor.bitPerfectBypass = st.usbBitPerfectActive
    }

    private fun syncStage3DProcessor(force: Boolean) {
        val st = _state.value
        if (force || lastAppliedStage3DConfig != st.stage3D) {
            stage3DProcessor.applyConfig(st.stage3D)
            lastAppliedStage3DConfig = st.stage3D
        }
        stage3DProcessor.bitPerfectBypass = st.usbBitPerfectActive
    }

    private fun syncWarmthProcessor() {
        val st = _state.value
        vintageWarmthProcessor.applyConfig(st.monoBass, st.tapeWarmth)
        vintageWarmthProcessor.bitPerfectBypass = st.usbBitPerfectActive
    }

    private fun syncVinylCrackleProcessor() {
        val st = _state.value
        vinylCrackleProcessor.enabled = st.vinylCrackleEnabled
        vinylCrackleProcessor.crackleVolume = st.vinylCrackleVolume
        vinylCrackleProcessor.bitPerfectBypass = st.usbBitPerfectActive
    }

    private fun syncLoudnessBoost() {
        val st = _state.value
        replayGainProcessor.loudnessBoostDb = if (st.usbBitPerfectActive) {
            0f
        } else {
            st.loudnessBoostDb.coerceIn(0f, ReplayGainTagParser.MAX_LOUDNESS_BOOST_DB)
        }
        replayGainProcessor.bitPerfectBypass = st.usbBitPerfectActive
    }

    private fun recomputeReplayGain() {
        val st = _state.value
        val effectiveMode = if (st.usbBitPerfectActive) ReplayGainMode.OFF else st.replayGainMode
        val scalar = ReplayGainTagParser.computeScalar(currentReplayGainInfo, effectiveMode)
        replayGainProcessor.gainScalar = scalar
        syncLoudnessBoost()
        val activeDb = when (effectiveMode) {
            ReplayGainMode.OFF -> null
            ReplayGainMode.TRACK -> currentReplayGainInfo?.trackGainDb ?: currentReplayGainInfo?.albumGainDb
            ReplayGainMode.ALBUM -> currentReplayGainInfo?.albumGainDb ?: currentReplayGainInfo?.trackGainDb
        }
        _state.update { it.copy(replayGainAppliedDb = activeDb) }
    }

    private fun sanitizeStage3DConfig(config: Stage3DConfig): Stage3DConfig = config.copy(
        azimuthDeg = config.azimuthDeg.coerceIn(-180f, 180f),
        elevationDeg = config.elevationDeg.coerceIn(-45f, 90f),
        width = config.width.coerceIn(0f, 1.8f),
        depth = config.depth.coerceIn(0f, 1f),
        roomSize = config.roomSize.coerceIn(0.1f, 2.0f),
        roomAmount = config.roomAmount.coerceIn(0f, 1f)
    )

    private fun computeDefaultMixerLabel(st: AcousticsState): String =
        if (st.eqEnabled) "32-bit DSP, EQ on" else "32-bit DSP, EQ off"

    private fun pickBestBitPerfectAttributes(
        choices: List<AudioMixerAttributes>,
        targetSampleRateHz: Int,
        targetBitDepth: Int?
    ): AudioMixerAttributes? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) return null
        if (choices.isEmpty()) return null
        val exactRate = if (targetSampleRateHz > 0) {
            choices.filter { it.format.sampleRate == targetSampleRateHz }
        } else emptyList()
        val pool = exactRate.ifEmpty { choices }
        return pool.maxByOrNull { attr ->
            val bits = pcmEncodingBits(attr.format.encoding) ?: 16
            val bitScore = if (targetBitDepth != null && bits == targetBitDepth) 1000 else bits * 10
            bitScore * 1_000_000L + attr.format.sampleRate
        }
    }

    private fun formatSinkCapabilities(am: AudioManager, device: AudioDeviceInfo?): String {
        val rates = device?.sampleRates?.filter { it > 0 }?.sorted().orEmpty()
        val maxRate = rates.lastOrNull()
            ?: am.getProperty(AudioManager.PROPERTY_OUTPUT_SAMPLE_RATE)?.toIntOrNull()
            ?: 48_000
        val encodings = device?.encodings?.toSet().orEmpty()
        val maxBits = when {
            AudioFormat.ENCODING_PCM_FLOAT in encodings || AudioFormat.ENCODING_PCM_32BIT in encodings -> 32
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && AudioFormat.ENCODING_PCM_24BIT_PACKED in encodings -> 24
            else -> 16
        }
        val minRate = rates.firstOrNull()
        val rangeLabel = if (minRate != null && minRate != maxRate) {
            "${formatKhz(minRate)}–${formatKhz(maxRate)}"
        } else {
            formatKhz(maxRate)
        }
        return "$maxBits-bit PCM, $rangeLabel"
    }

    private fun formatKhz(hz: Int): String {
        val khz = hz / 1000.0
        return if (khz % 1.0 == 0.0) "${khz.toInt()} kHz" else "${"%.1f".format(khz)} kHz"
    }

    private fun pcmEncodingBits(encoding: Int): Int? = when (encoding) {
        AudioFormat.ENCODING_PCM_16BIT -> 16
        AudioFormat.ENCODING_PCM_FLOAT, AudioFormat.ENCODING_PCM_32BIT -> 32
        AudioFormat.ENCODING_PCM_8BIT -> 8
        else -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
            encoding == AudioFormat.ENCODING_PCM_24BIT_PACKED
        ) 24 else null
    }

    companion object {
        private val ZERO_TELEMETRY_BANDS = List(Stage3DAudioProcessor.TELEMETRY_BAND_COUNT) { 0f }
    }
}
