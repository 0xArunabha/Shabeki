package com.shabeki.player.audio

import androidx.annotation.OptIn
import androidx.media3.common.audio.AudioProcessor.AudioFormat
import androidx.media3.common.util.UnstableApi
import com.shabeki.player.data.model.ParametricEqConfig
import java.util.concurrent.atomic.AtomicInteger
import kotlin.math.abs

/**
 * Pure-Kotlin 32-bit float cascaded biquad Parametric EQ processor supporting:
 * - 5-band manual console (default 60, 230, 910, 3600, 14000 Hz; -15..+15 dB)
 * - Up to 10 imported AutoEQ ParametricEQ.txt bands (LP/HP/LS/HS/PK)
 * - Combined manual + AutoEQ preamp headroom scaling
 */
@OptIn(UnstableApi::class)
class ParametricEqAudioProcessor : ShabekiFloatDspProcessor() {

    private data class EqConfigSnapshot(
        val manualFreqsHz: IntArray,
        val manualLevelsMb: IntArray,
        val bassBoostStrength: Int,
        val autoEqProfile: AutoEqProfile?,
        val hasActiveBands: Boolean
    )

    @Volatile
    var enabled: Boolean = true

    @Volatile
    var manualPreampDb: Float = 0f

    private val configLock = Any()
    private val configVersion = AtomicInteger(1)

    @Volatile
    private var pendingConfig = EqConfigSnapshot(
        manualFreqsHz = DEFAULT_MANUAL_FREQUENCIES_HZ.copyOf(),
        manualLevelsMb = IntArray(MANUAL_BAND_COUNT),
        bassBoostStrength = 0,
        autoEqProfile = null,
        hasActiveBands = false
    )

    private var appliedVersion: Int = -1
    private var appliedSampleRateHz: Int = 0
    private var configuredChannels: Int = 2
    private var activeSlotsCount: Int = 0
    private val activeCoeffs = Array(TOTAL_SLOTS) { BiquadCoeffs.IDENTITY }
    private var filterBank: Array<Array<BiquadFilter>> = emptyArray()
    private var wasBypassed: Boolean = false

    val activeAutoEqName: String?
        get() = pendingConfig.autoEqProfile?.name

    val activeAutoEqPreampDb: Float
        get() = pendingConfig.autoEqProfile?.preampDb ?: 0f

    val activeAutoEqBandCount: Int
        get() = pendingConfig.autoEqProfile?.bands?.size ?: 0

    val totalPreampDb: Float
        get() = (DspMath.sanitizeFinite(manualPreampDb).coerceIn(-24f, 12f) + activeAutoEqPreampDb)
            .coerceIn(-24f, 12f)

    fun setManualBandFrequenciesHz(freqsHz: List<Int>) {
        synchronized(configLock) {
            val prev = pendingConfig
            val nextFreqs = IntArray(MANUAL_BAND_COUNT) { idx ->
                freqsHz.getOrElse(idx) { DEFAULT_MANUAL_FREQUENCIES_HZ[idx] }.coerceIn(20, 20000)
            }
            publishSnapshot(nextFreqs, prev.manualLevelsMb, prev.bassBoostStrength, prev.autoEqProfile)
        }
    }

    fun setManualBandLevelsMb(levelsMb: List<Int>) {
        synchronized(configLock) {
            val prev = pendingConfig
            val nextLevels = IntArray(MANUAL_BAND_COUNT) { idx ->
                levelsMb.getOrElse(idx) { 0 }.coerceIn(-1500, 1500)
            }
            publishSnapshot(prev.manualFreqsHz, nextLevels, prev.bassBoostStrength, prev.autoEqProfile)
        }
    }

    fun setManualBandLevelMb(index: Int, levelMb: Int) {
        if (index !in 0 until MANUAL_BAND_COUNT) return
        synchronized(configLock) {
            val prev = pendingConfig
            val nextLevels = prev.manualLevelsMb.copyOf()
            nextLevels[index] = levelMb.coerceIn(-1500, 1500)
            publishSnapshot(prev.manualFreqsHz, nextLevels, prev.bassBoostStrength, prev.autoEqProfile)
        }
    }

    fun setManualBandLevelsDb(levelsDb: FloatArray) {
        synchronized(configLock) {
            val prev = pendingConfig
            val nextLevels = IntArray(MANUAL_BAND_COUNT) { idx ->
                val db = levelsDb.getOrElse(idx) { 0f }
                (DspMath.sanitizeFinite(db).coerceIn(-15f, 15f) * 100f).toInt()
            }
            publishSnapshot(prev.manualFreqsHz, nextLevels, prev.bassBoostStrength, prev.autoEqProfile)
        }
    }

    fun setBassBoostStrength(strength: Int) {
        synchronized(configLock) {
            val prev = pendingConfig
            val clamped = strength.coerceIn(0, 1000)
            publishSnapshot(prev.manualFreqsHz, prev.manualLevelsMb, clamped, prev.autoEqProfile)
        }
    }

    fun getManualBandLevelsMb(): IntArray = pendingConfig.manualLevelsMb.copyOf()

    fun getManualBandFrequenciesHz(): IntArray = pendingConfig.manualFreqsHz.copyOf()

    fun setAutoEqProfile(profile: AutoEqProfile?) {
        synchronized(configLock) {
            val prev = pendingConfig
            val sanitized = profile?.let { p ->
                p.copy(
                    preampDb = DspMath.sanitizeFinite(p.preampDb).coerceIn(-24f, 12f),
                    bands = p.bands.filter { it.enabled }.take(MAX_AUTO_EQ_BANDS)
                )
            }
            publishSnapshot(prev.manualFreqsHz, prev.manualLevelsMb, prev.bassBoostStrength, sanitized)
        }
    }

    fun applyParametricEqConfig(config: ParametricEqConfig, autoEqName: String? = null) {
        val mappedBands = config.bands.filter { it.enabled }.take(MAX_AUTO_EQ_BANDS).map { b ->
            DspEqBand(
                type = b.filterType.toBiquadType(),
                freqHz = b.frequencyHz.coerceIn(10f, 24000f),
                gainDb = b.gainDb.coerceIn(-24f, 24f),
                q = b.q.coerceIn(0.1f, 20f),
                enabled = true
            )
        }
        if (mappedBands.isEmpty() && abs(config.preampDb) < 0.01f) {
            clearAutoEq()
        } else {
            setAutoEqProfile(
                AutoEqProfile(
                    name = autoEqName?.takeIf { it.isNotBlank() } ?: "AutoEQ",
                    preampDb = config.preampDb,
                    bands = mappedBands
                )
            )
        }
    }

    fun setAutoEqFromText(parametricEqTxt: String?, name: String = "AutoEQ"): AutoEqProfile? {
        val raw = parametricEqTxt?.trim().orEmpty()
        if (raw.isEmpty()) {
            clearAutoEq()
            return null
        }
        val parsed = AutoEqParser.parse(raw, name = name, maxBands = MAX_AUTO_EQ_BANDS)
        if (parsed.bands.isEmpty() && abs(parsed.preampDb) < 0.01f) {
            clearAutoEq()
            return null
        }
        setAutoEqProfile(parsed)
        return parsed
    }

    fun clearAutoEq() {
        setAutoEqProfile(null)
    }

    /**
     * Evaluates the composite magnitude response (preamp + manual + AutoEQ bands) in dB.
     */
    fun sampleFrequencyResponseDb(frequenciesHz: FloatArray, sampleRateHz: Int = 48_000): FloatArray {
        val snap = pendingConfig
        val coeffs = buildCoeffsForConfig(snap, sampleRateHz.coerceAtLeast(8000))
        val preamp = if (enabled) totalPreampDb else 0f
        return FloatArray(frequenciesHz.size) { i ->
            if (!enabled) return@FloatArray 0f
            val f = frequenciesHz[i].toDouble()
            var db = preamp
            for (c in coeffs) {
                if (!c.isIdentity) {
                    db += c.magnitudeDbAt(f, sampleRateHz.toDouble())
                }
            }
            db
        }
    }

    private fun publishSnapshot(
        freqs: IntArray,
        levelsMb: IntArray,
        bassBoostStrength: Int,
        autoEq: AutoEqProfile?
    ) {
        val manualActive = levelsMb.any { abs(it) >= 1 }
        val bassActive = bassBoostStrength > 0
        val autoActive = autoEq?.bands?.any {
            it.enabled && (it.type == BiquadType.LOW_PASS || it.type == BiquadType.HIGH_PASS || abs(it.gainDb) >= 0.01f)
        } == true
        pendingConfig = EqConfigSnapshot(
            manualFreqsHz = freqs.copyOf(),
            manualLevelsMb = levelsMb.copyOf(),
            bassBoostStrength = bassBoostStrength,
            autoEqProfile = autoEq,
            hasActiveBands = manualActive || bassActive || autoActive
        )
        configVersion.incrementAndGet()
    }

    override fun isDspActive(): Boolean {
        if (!enabled) return false
        return pendingConfig.hasActiveBands || abs(totalPreampDb) >= 0.01f
    }

    override fun onFormatConfigured(format: AudioFormat) {
        ensureFilterBank(format.channelCount)
    }

    override fun onStateReset() {
        resetFilters()
    }

    override fun onBypassed() {
        if (!wasBypassed) {
            resetFilters()
            wasBypassed = true
        }
    }

    override fun processFloatBlock(
        buffer: FloatArray,
        frameCount: Int,
        channelCount: Int,
        sampleRateHz: Int
    ) {
        wasBypassed = false
        ensureFilterBank(channelCount)
        syncCoeffsIfNeeded(sampleRateHz)

        val preampLinear = DspMath.dbToLinear(totalPreampDb)
        val applyPreamp = abs(preampLinear - 1f) >= 0.0005f
        val stages = activeSlotsCount

        for (f in 0 until frameCount) {
            val base = f * channelCount
            for (ch in 0 until channelCount) {
                var x = buffer[base + ch]
                if (applyPreamp) {
                    x *= preampLinear
                }
                val chFilters = filterBank[ch]
                for (s in 0 until stages) {
                    x = chFilters[s].process(x)
                }
                buffer[base + ch] = DspMath.sanitizeFinite(x).coerceIn(-16f, 16f)
            }
        }
    }

    private fun syncCoeffsIfNeeded(sampleRateHz: Int) {
        val ver = configVersion.get()
        if (ver == appliedVersion && sampleRateHz == appliedSampleRateHz) return

        val snap = pendingConfig
        val built = buildCoeffsForConfig(snap, sampleRateHz)
        var slot = 0
        for (c in built) {
            if (!c.isIdentity && slot < TOTAL_SLOTS) {
                activeCoeffs[slot++] = c
            }
        }
        for (i in slot until TOTAL_SLOTS) {
            activeCoeffs[i] = BiquadCoeffs.IDENTITY
        }
        activeSlotsCount = slot

        for (ch in filterBank.indices) {
            val chFilters = filterBank[ch]
            for (s in 0 until TOTAL_SLOTS) {
                chFilters[s].coeffs = activeCoeffs[s]
            }
        }

        appliedVersion = ver
        appliedSampleRateHz = sampleRateHz
    }

    private fun buildCoeffsForConfig(snap: EqConfigSnapshot, sampleRateHz: Int): List<BiquadCoeffs> {
        val out = ArrayList<BiquadCoeffs>(TOTAL_SLOTS)
        for (i in 0 until MANUAL_BAND_COUNT) {
            val db = snap.manualLevelsMb[i] / 100f
            if (abs(db) >= 0.01f) {
                out += BiquadDesign.compute(
                    type = BiquadType.PEAKING,
                    sampleRateHz = sampleRateHz,
                    freqHz = snap.manualFreqsHz[i].toFloat(),
                    q = MANUAL_BAND_Q,
                    gainDb = db
                )
            }
        }
        snap.autoEqProfile?.bands?.take(MAX_AUTO_EQ_BANDS)?.forEach { band ->
            if (band.enabled) {
                out += BiquadDesign.compute(
                    type = band.type,
                    sampleRateHz = sampleRateHz,
                    freqHz = band.freqHz,
                    q = band.q,
                    gainDb = band.gainDb
                )
            }
        }
        if (snap.bassBoostStrength > 0) {
            val bassDb = (snap.bassBoostStrength.coerceIn(0, 1000) / 1000f) * 9.0f
            out += BiquadDesign.compute(
                type = BiquadType.LOW_SHELF,
                sampleRateHz = sampleRateHz,
                freqHz = 100f,
                q = DspMath.INV_SQRT2,
                gainDb = bassDb
            )
        }
        return out
    }

    private fun ensureFilterBank(channels: Int) {
        val safeChannels = channels.coerceAtLeast(1)
        if (filterBank.size != safeChannels) {
            filterBank = Array(safeChannels) {
                Array(TOTAL_SLOTS) { BiquadFilter(BiquadCoeffs.IDENTITY) }
            }
            configuredChannels = safeChannels
            appliedVersion = -1
        }
    }

    private fun resetFilters() {
        for (chFilters in filterBank) {
            for (filter in chFilters) {
                filter.reset()
            }
        }
    }

    companion object {
        const val MANUAL_BAND_COUNT = 5
        const val MAX_AUTO_EQ_BANDS = 10
        const val TOTAL_SLOTS = MANUAL_BAND_COUNT + MAX_AUTO_EQ_BANDS + 1
        private const val MANUAL_BAND_Q = 0.85f
        val DEFAULT_MANUAL_FREQUENCIES_HZ = intArrayOf(60, 230, 910, 3600, 14000)
    }
}
