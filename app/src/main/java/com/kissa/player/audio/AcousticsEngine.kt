package com.kissa.player.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioDeviceInfo
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioMixerAttributes
import android.media.audiofx.BassBoost
import android.media.audiofx.Equalizer
import android.os.Build
import com.kissa.player.data.model.AcousticsState
import com.kissa.player.data.model.ReplayGainInfo
import com.kissa.player.data.model.ReplayGainMode
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlin.math.roundToInt

class AcousticsEngine(private val context: Context) {

    private var equalizer: Equalizer? = null
    private var bassBoost: BassBoost? = null
    private var currentSessionId: Int = 0
    private var currentSourceSampleRateHz: Int = 0
    private var currentSourceBitDepth: Int? = null
    private var currentReplayGainInfo: ReplayGainInfo? = null

    val replayGainProcessor = ReplayGainAudioProcessor()
    val vinylCrackleProcessor = VinylCrackleAudioProcessor()

    private val _state = MutableStateFlow(AcousticsState())
    val state: StateFlow<AcousticsState> = _state.asStateFlow()

    val presets: Map<String, List<Int>> = mapOf(
        "Kissa Warm Tube" to listOf(220, 140, -60, 80, 160),
        "Flat Studio" to listOf(0, 0, 0, 0, 0),
        "Late Night" to listOf(260, 80, -120, 60, -80),
        "Vinyl Presence" to listOf(140, 60, 140, 220, 120)
    )

    private val musicAudioAttributes: AudioAttributes = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_MEDIA)
        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
        .build()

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
        var pickedName = "Built-in Speaker"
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
        var mixerLabel = if (_state.value.eqEnabled) "SYSTEM MIXER · EQ" else "SYSTEM MIXER · EQ OFF"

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
                        val srK = formatKhz(fmt.sampleRate)
                        val bits = pcmEncodingBits(fmt.encoding) ?: 24
                        val sourceRate = currentSourceSampleRateHz
                        val sourceBits = currentSourceBitDepth
                        // The DAC may have no mode matching the track: say so rather than claim it.
                        when {
                            sourceRate <= 0 -> mixerLabel = "BIT-PERFECT SET · ${bits}-BIT / $srK"
                            sourceRate != fmt.sampleRate ->
                                mixerLabel = "NOT BIT-PERFECT · NO ${formatKhz(sourceRate)} MODE"
                            sourceBits != null && bits < sourceBits ->
                                mixerLabel = "NOT BIT-PERFECT · DAC IS ${bits}-BIT"
                            else -> {
                                bitPerfectActive = true
                                mixerLabel = "USB BIT-PERFECT · ${bits}-BIT / $srK"
                            }
                        }
                    }
                }
            } else if (!_state.value.usbBitPerfectRequested && bitPerfectSupported) {
                runCatching { am.clearPreferredMixerAttributes(musicAudioAttributes, usbDevice) }
            }
        }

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
        recomputeReplayGain()
        syncVinylCrackleProcessor()
    }

    fun setReplayGainMode(mode: ReplayGainMode) {
        _state.update { it.copy(replayGainMode = mode) }
        recomputeReplayGain()
    }

    fun setVinylCrackle(enabled: Boolean, volume: Float) {
        val clampedVol = volume.coerceIn(0f, 1f)
        _state.update { it.copy(vinylCrackleEnabled = enabled, vinylCrackleVolume = clampedVol) }
        syncVinylCrackleProcessor()
    }

    private fun syncVinylCrackleProcessor() {
        val st = _state.value
        vinylCrackleProcessor.enabled = st.vinylCrackleEnabled
        vinylCrackleProcessor.crackleVolume = st.vinylCrackleVolume
        vinylCrackleProcessor.bitPerfectBypass = st.usbBitPerfectActive
    }

    fun updateActiveTrackReplayGain(info: ReplayGainInfo?) {
        currentReplayGainInfo = info
        recomputeReplayGain()
    }

    private fun recomputeReplayGain() {
        val st = _state.value
        val effectiveMode = if (st.usbBitPerfectActive) ReplayGainMode.OFF else st.replayGainMode
        val scalar = ReplayGainTagParser.computeScalar(currentReplayGainInfo, effectiveMode)
        replayGainProcessor.gainScalar = scalar
        val activeDb = when (effectiveMode) {
            ReplayGainMode.OFF -> null
            ReplayGainMode.TRACK -> currentReplayGainInfo?.trackGainDb ?: currentReplayGainInfo?.albumGainDb
            ReplayGainMode.ALBUM -> currentReplayGainInfo?.albumGainDb ?: currentReplayGainInfo?.trackGainDb
        }
        _state.update { it.copy(replayGainAppliedDb = activeDb) }
    }

    fun setUsbBitPerfectEnabled(enabled: Boolean) {
        _state.update {
            it.copy(usbBitPerfectRequested = enabled)
        }
        if (enabled) {
            // Hardware bit-perfect bypasses Android AudioEffect graph; mirror cleanly in EQ switch
            setEqEnabled(false)
        }
        refreshOutputDevice()
    }

    fun updateActiveAudioTelemetry(sampleRateHz: Int?, bitDepthBits: Int?, codecLabel: String?) {
        val sr = sampleRateHz?.takeIf { it > 0 }
        if (sr != null) {
            val rateChanged = sr != currentSourceSampleRateHz || bitDepthBits != currentSourceBitDepth
            currentSourceSampleRateHz = sr
            currentSourceBitDepth = bitDepthBits
            if (rateChanged && _state.value.usbBitPerfectRequested) {
                refreshOutputDevice()
            }
        }
        val bitsText = bitDepthBits?.let { "$it-BIT" }
        val srText = sr?.let(::formatKhz)
        val combined = listOfNotNull(codecLabel?.takeIf { it.isNotBlank() }, bitsText, srText)
            .joinToString(" · ")
            .ifBlank { "STANDBY · —" }

        _state.update { it.copy(sampleRateLabel = combined) }
    }

    fun attachAudioSession(sessionId: Int) {
        if (sessionId <= 0 || sessionId == currentSessionId) return
        releaseEffects()
        currentSessionId = sessionId

        runCatching {
            val eq = Equalizer(0, sessionId)
            val bands = eq.numberOfBands.toInt().coerceAtLeast(1)
            val minMb = eq.bandLevelRange[0].toInt()
            val maxMb = eq.bandLevelRange[1].toInt()
            val freqs = (0 until bands).map { band ->
                (eq.getCenterFreq(band.toShort()) / 1000).coerceAtLeast(20)
            }
            val currentLevels = _state.value.bandLevelsMb
            val mappedLevels = (0 until bands).map { idx ->
                currentLevels.getOrElse(idx) { 0 }.coerceIn(minMb, maxMb)
            }
            mappedLevels.forEachIndexed { idx, level ->
                eq.setBandLevel(idx.toShort(), level.toShort())
            }
            eq.enabled = _state.value.eqEnabled
            equalizer = eq

            val bass = runCatching {
                BassBoost(0, sessionId).apply {
                    if (strengthSupported) {
                        setStrength(_state.value.bassBoostStrength.toShort())
                    }
                    enabled = _state.value.eqEnabled
                }
            }.getOrNull()
            bassBoost = bass

            _state.update {
                it.copy(
                    eqAvailable = true,
                    bandFrequenciesHz = freqs,
                    bandLevelsMb = mappedLevels,
                    minBandLevelMb = minMb,
                    maxBandLevelMb = maxMb,
                    audioSessionId = sessionId
                )
            }
        }.onFailure {
            _state.update { it.copy(eqAvailable = false, audioSessionId = sessionId) }
        }
        refreshOutputDevice()
    }

    fun setEqEnabled(enabled: Boolean) {
        runCatching { equalizer?.enabled = enabled }
        runCatching { bassBoost?.enabled = enabled }
        _state.update {
            val newReq = if (enabled) false else it.usbBitPerfectRequested
            it.copy(
                eqEnabled = enabled,
                usbBitPerfectRequested = newReq,
                mixerBehaviorLabel = when {
                    it.usbBitPerfectActive && !enabled -> it.mixerBehaviorLabel
                    enabled -> "SYSTEM MIXER · EQ"
                    else -> "SYSTEM MIXER · EQ OFF"
                }
            )
        }
        if (enabled && _state.value.hasUsbDac) {
            refreshOutputDevice()
        }
    }

    fun setBandLevel(bandIndex: Int, levelMb: Int) {
        val st = _state.value
        val clamped = levelMb.coerceIn(st.minBandLevelMb, st.maxBandLevelMb)
        val updated = st.bandLevelsMb.toMutableList().apply {
            if (bandIndex in indices) set(bandIndex, clamped)
        }
        runCatching { equalizer?.setBandLevel(bandIndex.toShort(), clamped.toShort()) }
        _state.update { it.copy(bandLevelsMb = updated, presetName = "Custom") }
    }

    fun applyPreset(name: String) {
        val target = presets[name] ?: return
        val st = _state.value
        val updated = st.bandFrequenciesHz.indices.map { idx ->
            target.getOrElse(idx) { 0 }.coerceIn(st.minBandLevelMb, st.maxBandLevelMb)
        }
        updated.forEachIndexed { idx, mb ->
            runCatching { equalizer?.setBandLevel(idx.toShort(), mb.toShort()) }
        }
        _state.update { it.copy(bandLevelsMb = updated, presetName = name) }
    }

    fun setBassBoost(strength: Int) {
        val clamped = strength.coerceIn(0, 1000)
        runCatching {
            bassBoost?.let { bb ->
                if (bb.strengthSupported) bb.setStrength(clamped.toShort())
            }
        }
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

    fun releaseEffects() {
        runCatching { equalizer?.release() }
        runCatching { bassBoost?.release() }
        equalizer = null
        bassBoost = null
    }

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
        return "PCM ${maxBits}-BIT · $rangeLabel"
    }

    private fun formatKhz(hz: Int): String {
        val khz = hz / 1000.0
        return if (khz % 1.0 == 0.0) "${khz.toInt()} KHZ" else "${"%.1f".format(khz)} KHZ"
    }

    private fun pcmEncodingBits(encoding: Int): Int? = when (encoding) {
        AudioFormat.ENCODING_PCM_16BIT -> 16
        AudioFormat.ENCODING_PCM_FLOAT, AudioFormat.ENCODING_PCM_32BIT -> 32
        AudioFormat.ENCODING_PCM_8BIT -> 8
        else -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
            encoding == AudioFormat.ENCODING_PCM_24BIT_PACKED
        ) 24 else null
    }
}
