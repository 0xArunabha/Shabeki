package com.shabeki.player.audio

import androidx.annotation.OptIn
import androidx.media3.common.audio.AudioProcessor.AudioFormat
import androidx.media3.common.util.UnstableApi
import com.shabeki.player.data.model.Stage3DConfig
import com.shabeki.player.data.model.Stage3DPreset
import com.shabeki.player.data.model.Stage3DWallMaterial
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sign
import kotlin.math.sin

/**
 * Pure-Kotlin 32-bit float 3D Binaural Soundstage Engine:
 * - Woodworth spherical-head fractional ITD delay (cubic Hermite interpolated)
 * - Azimuth/elevation head-shadow & pinna dual-shelf IIR filters + front/back Blauert cues
 * - 4-wall image-source early-reflection multi-tap delay network with Soft/Wood/Concrete damping
 * - Orthogonal 4-channel Hadamard FDN decorrelated room tail
 * - Presets: IntimateClub / Studio / ConcertHall / FrontRow / AroundStage / Off
 * - Live smooth parameters + lock-free atomic 6-band frequency telemetry float[]
 */
@OptIn(UnstableApi::class)
class Stage3DAudioProcessor : ShabekiFloatDspProcessor() {

    enum class Preset {
        INTIMATE_CLUB,
        STUDIO,
        CONCERT_HALL,
        FRONT_ROW,
        AROUND_STAGE,
        OFF
    }

    enum class WallMaterial {
        SOFT,
        WOOD,
        CONCRETE
    }

    private data class StageParamsSnapshot(
        val preset: Preset = Preset.OFF,
        val wallMaterial: WallMaterial = WallMaterial.WOOD,
        val azimuthDeg: Float = 0f,
        val elevationDeg: Float = 0f,
        val width: Float = 1.0f,
        val depth: Float = 0.30f,
        val roomSize: Float = 1.0f,
        val roomAmount: Float = 0.30f,
        val speakerSafe: Boolean = false
    )

    @Volatile
    var enabled: Boolean = false

    @Volatile
    var preset: Preset = Preset.OFF
        private set

    @Volatile
    var wallMaterial: WallMaterial = WallMaterial.WOOD
        private set

    @Volatile
    var azimuthDeg: Float = 0f
        private set

    @Volatile
    var elevationDeg: Float = 0f
        private set

    @Volatile
    var width: Float = 1.0f
        private set

    @Volatile
    var depth: Float = 0.30f
        private set

    @Volatile
    var roomSize: Float = 1.0f
        private set

    @Volatile
    var roomAmount: Float = 0.30f
        private set

    @Volatile
    var speakerSafe: Boolean = false
        private set

    private val paramLock = Any()
    private val paramVersion = AtomicInteger(1)

    @Volatile
    private var pendingParams = StageParamsSnapshot()

    // Lock-free double-buffered 6-band telemetry
    private val telemetryBuffers = arrayOf(
        FloatArray(TELEMETRY_BAND_COUNT),
        FloatArray(TELEMETRY_BAND_COUNT)
    )
    private var activeTelemetryBufIdx = 0
    private val telemetryRef = AtomicReference(telemetryBuffers[0])
    private val telemetryAnalyzers = Array(TELEMETRY_BAND_COUNT) { BiquadFilter() }
    private val telemetryEnvelopes = FloatArray(TELEMETRY_BAND_COUNT)
    private var telemetryAttackAlpha = 0.01f
    private var telemetryReleaseAlpha = 0.0002f

    // Binaural ITD fractional delay rings (L and R virtual sources)
    private var itdRingL = FloatArray(512)
    private var itdRingR = FloatArray(512)
    private var itdWritePos = 0

    // Smoothed live binaural targets (zipper-free modulation)
    private var curDelayLL = MIN_ITD_OFFSET
    private var curDelayLR = MIN_ITD_OFFSET
    private var curDelayRL = MIN_ITD_OFFSET
    private var curDelayRR = MIN_ITD_OFFSET
    private var tgtDelayLL = MIN_ITD_OFFSET
    private var tgtDelayLR = MIN_ITD_OFFSET
    private var tgtDelayRL = MIN_ITD_OFFSET
    private var tgtDelayRR = MIN_ITD_OFFSET

    private var curGainLL = 1f
    private var curGainLR = 0f
    private var curGainRL = 0f
    private var curGainRR = 1f
    private var tgtGainLL = 1f
    private var tgtGainLR = 0f
    private var tgtGainRL = 0f
    private var tgtGainRR = 1f

    // Head-shadow per path & pinna dual-shelf + rear cue per ear
    private val hsLL = BiquadFilter()
    private val hsLR = BiquadFilter()
    private val hsRL = BiquadFilter()
    private val hsRR = BiquadFilter()

    private val pinnaLowShelfL = BiquadFilter()
    private val pinnaHighShelfL = BiquadFilter()
    private val pinnaRearPeakL = BiquadFilter()
    private val pinnaLowShelfR = BiquadFilter()
    private val pinnaHighShelfR = BiquadFilter()
    private val pinnaRearPeakR = BiquadFilter()

    // 4-wall early-reflection multi-tap delay network
    private var erRingL = FloatArray(8192)
    private var erRingR = FloatArray(8192)
    private var erWritePos = 0
    private val erTapDelaysL = IntArray(ER_TAP_COUNT) { 200 }
    private val erTapDelaysR = IntArray(ER_TAP_COUNT) { 240 }
    private val erTapGainsL = FloatArray(ER_TAP_COUNT)
    private val erTapGainsR = FloatArray(ER_TAP_COUNT)
    private val erTapCrossGains = FloatArray(ER_TAP_COUNT)
    private val erWallLpfL = BiquadFilter()
    private val erWallLpfR = BiquadFilter()
    private val erHpfL = BiquadFilter()
    private val erHpfR = BiquadFilter()

    // 4-channel Hadamard FDN decorrelated room tail
    private var fdnLines = Array(FDN_ORDER) { FloatArray(4096) }
    private val fdnLengths = IntArray(FDN_ORDER) { 1024 }
    private val fdnPos = IntArray(FDN_ORDER)
    private val fdnDampState = FloatArray(FDN_ORDER)
    private var fdnDampAlpha = 0.5f
    private var fdnFeedbackGain = 0.45f
    private val tailHpfL = BiquadFilter()
    private val tailHpfR = BiquadFilter()

    private var appliedVersion = -1
    private var appliedSampleRateHz = 0
    private var wasBypassed = false
    private var paramSmoothAlpha = 0.002f

    fun applyConfig(config: Stage3DConfig) {
        synchronized(paramLock) {
            val mappedPreset = config.preset.toLocalPreset()
            val mappedMaterial = config.wallMaterial.toLocalMaterial()
            enabled = config.enabled && mappedPreset != Preset.OFF
            commitSnapshot(
                StageParamsSnapshot(
                    preset = mappedPreset,
                    wallMaterial = mappedMaterial,
                    azimuthDeg = DspMath.sanitizeFinite(config.azimuthDeg).coerceIn(-180f, 180f),
                    elevationDeg = DspMath.sanitizeFinite(config.elevationDeg).coerceIn(-45f, 90f),
                    width = DspMath.sanitizeFinite(config.width).coerceIn(0f, 1.8f),
                    depth = DspMath.sanitizeFinite(config.depth).coerceIn(0f, 1f),
                    roomSize = DspMath.sanitizeFinite(config.roomSize).coerceIn(0.1f, 2.0f),
                    roomAmount = DspMath.sanitizeFinite(config.roomAmount).coerceIn(0f, 1f),
                    speakerSafe = config.speakerSafe
                )
            )
        }
    }

    fun applyPreset(preset: Stage3DPreset) = applyPreset(preset.toLocalPreset())

    fun setWallMaterial(material: Stage3DWallMaterial) = setWallMaterial(material.toLocalMaterial())

    fun applyPreset(preset: Preset) {
        synchronized(paramLock) {
            val next = when (preset) {
                Preset.INTIMATE_CLUB -> StageParamsSnapshot(
                    preset = Preset.INTIMATE_CLUB,
                    wallMaterial = WallMaterial.WOOD,
                    azimuthDeg = 0f,
                    elevationDeg = 6f,
                    width = 1.08f,
                    depth = 0.35f,
                    roomSize = 0.72f,
                    roomAmount = 0.34f,
                    speakerSafe = pendingParams.speakerSafe
                )
                Preset.STUDIO -> StageParamsSnapshot(
                    preset = Preset.STUDIO,
                    wallMaterial = WallMaterial.SOFT,
                    azimuthDeg = 0f,
                    elevationDeg = 0f,
                    width = 1.00f,
                    depth = 0.22f,
                    roomSize = 0.65f,
                    roomAmount = 0.18f,
                    speakerSafe = pendingParams.speakerSafe
                )
                Preset.CONCERT_HALL -> StageParamsSnapshot(
                    preset = Preset.CONCERT_HALL,
                    wallMaterial = WallMaterial.WOOD,
                    azimuthDeg = 0f,
                    elevationDeg = 14f,
                    width = 1.24f,
                    depth = 0.62f,
                    roomSize = 1.55f,
                    roomAmount = 0.48f,
                    speakerSafe = pendingParams.speakerSafe
                )
                Preset.FRONT_ROW -> StageParamsSnapshot(
                    preset = Preset.FRONT_ROW,
                    wallMaterial = WallMaterial.SOFT,
                    azimuthDeg = 0f,
                    elevationDeg = 4f,
                    width = 1.18f,
                    depth = 0.12f,
                    roomSize = 0.85f,
                    roomAmount = 0.20f,
                    speakerSafe = pendingParams.speakerSafe
                )
                Preset.AROUND_STAGE -> StageParamsSnapshot(
                    preset = Preset.AROUND_STAGE,
                    wallMaterial = WallMaterial.CONCRETE,
                    azimuthDeg = 0f,
                    elevationDeg = 18f,
                    width = 1.42f,
                    depth = 0.45f,
                    roomSize = 1.15f,
                    roomAmount = 0.40f,
                    speakerSafe = pendingParams.speakerSafe
                )
                Preset.OFF -> pendingParams.copy(preset = Preset.OFF)
            }
            enabled = preset != Preset.OFF
            commitSnapshot(next)
        }
    }

    fun applyPresetByName(name: String) {
        val clean = name.trim().replace("_", "").replace(" ", "").lowercase()
        val match = when (clean) {
            "intimateclub", "club" -> Preset.INTIMATE_CLUB
            "studio" -> Preset.STUDIO
            "concerthall", "hall" -> Preset.CONCERT_HALL
            "frontrow" -> Preset.FRONT_ROW
            "aroundstage", "surround" -> Preset.AROUND_STAGE
            "off", "none" -> Preset.OFF
            else -> Preset.STUDIO
        }
        applyPreset(match)
    }

    fun updateParameters(
        azimuthDeg: Float = this.azimuthDeg,
        elevationDeg: Float = this.elevationDeg,
        width: Float = this.width,
        depth: Float = this.depth,
        roomSize: Float = this.roomSize,
        roomAmount: Float = this.roomAmount,
        wallMaterial: WallMaterial = this.wallMaterial,
        speakerSafe: Boolean = this.speakerSafe
    ) {
        synchronized(paramLock) {
            val activePreset = if (pendingParams.preset == Preset.OFF && enabled) {
                Preset.STUDIO
            } else {
                pendingParams.preset
            }
            commitSnapshot(
                StageParamsSnapshot(
                    preset = activePreset,
                    wallMaterial = wallMaterial,
                    azimuthDeg = DspMath.sanitizeFinite(azimuthDeg).coerceIn(-180f, 180f),
                    elevationDeg = DspMath.sanitizeFinite(elevationDeg).coerceIn(-45f, 90f),
                    width = DspMath.sanitizeFinite(width).coerceIn(0f, 1.8f),
                    depth = DspMath.sanitizeFinite(depth).coerceIn(0f, 1f),
                    roomSize = DspMath.sanitizeFinite(roomSize).coerceIn(0.1f, 2.0f),
                    roomAmount = DspMath.sanitizeFinite(roomAmount).coerceIn(0f, 1f),
                    speakerSafe = speakerSafe
                )
            )
        }
    }

    fun setWallMaterial(material: WallMaterial) = updateParameters(wallMaterial = material)

    fun setWallMaterialByName(name: String) {
        val clean = name.trim().lowercase()
        val mat = when {
            "soft" in clean -> WallMaterial.SOFT
            "concrete" in clean || "stone" in clean -> WallMaterial.CONCRETE
            else -> WallMaterial.WOOD
        }
        setWallMaterial(mat)
    }

    fun setAzimuth(deg: Float) = updateParameters(azimuthDeg = deg)
    fun setElevation(deg: Float) = updateParameters(elevationDeg = deg)
    fun setWidth(value: Float) = updateParameters(width = value)
    fun setDepth(value: Float) = updateParameters(depth = value)
    fun setRoomSize(value: Float) = updateParameters(roomSize = value)
    fun setRoomAmount(value: Float) = updateParameters(roomAmount = value)
    fun setSpeakerSafe(safe: Boolean) = updateParameters(speakerSafe = safe)

    fun getBandTelemetry(): FloatArray = telemetryRef.get().copyOf()

    fun readBandTelemetry(dest: FloatArray) {
        val snap = telemetryRef.get()
        val count = minOf(dest.size, snap.size)
        for (i in 0 until count) {
            dest[i] = snap[i]
        }
    }

    private fun commitSnapshot(next: StageParamsSnapshot) {
        pendingParams = next
        preset = next.preset
        wallMaterial = next.wallMaterial
        azimuthDeg = next.azimuthDeg
        elevationDeg = next.elevationDeg
        width = next.width
        depth = next.depth
        roomSize = next.roomSize
        roomAmount = next.roomAmount
        speakerSafe = next.speakerSafe
        paramVersion.incrementAndGet()
    }

    override fun isDspActive(): Boolean = enabled && preset != Preset.OFF

    override fun onFormatConfigured(format: AudioFormat) {
        ensureBuffersForSampleRate(format.sampleRate)
    }

    override fun onStateReset() {
        itdRingL.fill(0f)
        itdRingR.fill(0f)
        itdWritePos = 0

        erRingL.fill(0f)
        erRingR.fill(0f)
        erWritePos = 0

        for (line in fdnLines) line.fill(0f)
        fdnPos.fill(0)
        fdnDampState.fill(0f)

        hsLL.reset()
        hsLR.reset()
        hsRL.reset()
        hsRR.reset()
        pinnaLowShelfL.reset()
        pinnaHighShelfL.reset()
        pinnaRearPeakL.reset()
        pinnaLowShelfR.reset()
        pinnaHighShelfR.reset()
        pinnaRearPeakR.reset()
        erWallLpfL.reset()
        erWallLpfR.reset()
        erHpfL.reset()
        erHpfR.reset()
        tailHpfL.reset()
        tailHpfR.reset()

        for (band in telemetryAnalyzers) band.reset()
        telemetryEnvelopes.fill(0f)
        publishTelemetryZero()
    }

    override fun onBypassed() {
        if (!wasBypassed) {
            onStateReset()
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
        ensureBuffersForSampleRate(sampleRateHz)
        syncDspIfNeeded(sampleRateHz)

        val snap = pendingParams
        val erMask = erRingL.size - 1
        val itdMask = itdRingL.size - 1
        val smooth = paramSmoothAlpha

        val roomAmt = snap.roomAmount
        val erMix = 0.36f * roomAmt * (0.65f + 0.50f * snap.depth)
        val tailMix = 0.22f * roomAmt * (0.50f + 0.65f * snap.depth)
        val directMix = 1.0f - 0.14f * roomAmt

        val effWidth = if (snap.speakerSafe) snap.width.coerceIn(0.2f, 1.15f) else snap.width.coerceIn(0f, 1.8f)
        val sideMatrixGain = (0.35f + 0.90f * effWidth).coerceIn(0.15f, 1.45f)

        for (f in 0 until frameCount) {
            val base = f * channelCount
            val inL = buffer[base]
            val inR = if (channelCount >= 2) buffer[base + 1] else inL

            // Width matrix
            val mid = 0.5f * (inL + inR)
            val side = 0.5f * (inL - inR) * sideMatrixGain
            val vL = mid + side
            val vR = mid - side

            // Smooth ITD delays & ear gains
            curDelayLL += smooth * (tgtDelayLL - curDelayLL)
            curDelayLR += smooth * (tgtDelayLR - curDelayLR)
            curDelayRL += smooth * (tgtDelayRL - curDelayRL)
            curDelayRR += smooth * (tgtDelayRR - curDelayRR)
            curGainLL += smooth * (tgtGainLL - curGainLL)
            curGainLR += smooth * (tgtGainLR - curGainLR)
            curGainRL += smooth * (tgtGainRL - curGainRL)
            curGainRR += smooth * (tgtGainRR - curGainRR)

            // Write virtual sources to fractional ITD rings
            itdRingL[itdWritePos] = vL
            itdRingR[itdWritePos] = vR

            val tapLL = readFractional(itdRingL, itdWritePos, itdMask, curDelayLL)
            val tapLR = readFractional(itdRingL, itdWritePos, itdMask, curDelayLR)
            val tapRL = readFractional(itdRingR, itdWritePos, itdMask, curDelayRL)
            val tapRR = readFractional(itdRingR, itdWritePos, itdMask, curDelayRR)
            itdWritePos = (itdWritePos + 1) and itdMask

            // Head-shadow per path + Pinna dual-shelf per ear
            val directL = hsLL.process(tapLL) * curGainLL + hsRL.process(tapRL) * curGainRL
            val directR = hsRR.process(tapRR) * curGainRR + hsLR.process(tapLR) * curGainLR

            var earL = pinnaLowShelfL.process(directL)
            earL = pinnaHighShelfL.process(earL)
            earL = pinnaRearPeakL.process(earL)

            var earR = pinnaLowShelfR.process(directR)
            earR = pinnaHighShelfR.process(earR)
            earR = pinnaRearPeakR.process(earR)

            // 4-Wall Early Reflections
            erRingL[erWritePos] = vL
            erRingR[erWritePos] = vR

            var rawErL = 0f
            var rawErR = 0f
            for (t in 0 until ER_TAP_COUNT) {
                val tapSampleL = erRingL[(erWritePos - erTapDelaysL[t]) and erMask]
                val tapSampleR = erRingR[(erWritePos - erTapDelaysR[t]) and erMask]
                val gL = erTapGainsL[t]
                val gR = erTapGainsR[t]
                val c = erTapCrossGains[t]
                rawErL += tapSampleL * gL + tapSampleR * c
                rawErR += tapSampleR * gR + tapSampleL * c
            }
            erWritePos = (erWritePos + 1) and erMask

            val dampedErL = erHpfL.process(erWallLpfL.process(rawErL))
            val dampedErR = erHpfR.process(erWallLpfR.process(rawErR))

            // 4-Channel Hadamard FDN decorrelated room tail
            val d0 = fdnLines[0][fdnPos[0]]
            val d1 = fdnLines[1][fdnPos[1]]
            val d2 = fdnLines[2][fdnPos[2]]
            val d3 = fdnLines[3][fdnPos[3]]

            // Wall damping inside feedback loop
            fdnDampState[0] += fdnDampAlpha * (d0 - fdnDampState[0])
            fdnDampState[1] += fdnDampAlpha * (d1 - fdnDampState[1])
            fdnDampState[2] += fdnDampAlpha * (d2 - fdnDampState[2])
            fdnDampState[3] += fdnDampAlpha * (d3 - fdnDampState[3])

            val x0 = fdnDampState[0]
            val x1 = fdnDampState[1]
            val x2 = fdnDampState[2]
            val x3 = fdnDampState[3]

            // Normalized 4x4 Hadamard orthogonal mix
            val hScale = 0.5f * fdnFeedbackGain
            val fb0 = (x0 + x1 + x2 + x3) * hScale
            val fb1 = (x0 - x1 + x2 - x3) * hScale
            val fb2 = (x0 + x1 - x2 - x3) * hScale
            val fb3 = (x0 - x1 - x2 + x3) * hScale

            val feedInL = dampedErL * 0.45f + directL * 0.15f
            val feedInR = dampedErR * 0.45f + directR * 0.15f
            fdnLines[0][fdnPos[0]] = DspMath.sanitizeFinite(fb0 + feedInL)
            fdnLines[1][fdnPos[1]] = DspMath.sanitizeFinite(fb1 + feedInR)
            fdnLines[2][fdnPos[2]] = DspMath.sanitizeFinite(fb2 + feedInL * 0.7f - feedInR * 0.3f)
            fdnLines[3][fdnPos[3]] = DspMath.sanitizeFinite(fb3 + feedInR * 0.7f - feedInL * 0.3f)

            for (i in 0 until FDN_ORDER) {
                var p = fdnPos[i] + 1
                if (p >= fdnLengths[i]) p = 0
                fdnPos[i] = p
            }

            val tailL = tailHpfL.process((d0 - d1 + d2 - d3) * 0.5f)
            val tailR = tailHpfR.process((d0 + d1 - d2 - d3) * 0.5f)

            val outL = DspMath.sanitizeFinite(earL * directMix + dampedErL * erMix + tailL * tailMix)
            val outR = DspMath.sanitizeFinite(earR * directMix + dampedErR * erMix + tailR * tailMix)

            if (channelCount >= 2) {
                buffer[base] = outL
                buffer[base + 1] = outR
            } else {
                buffer[base] = 0.5f * (outL + outR)
            }

            // 6-band telemetry analyzer on output mono sum
            val monoOut = 0.5f * (outL + outR)
            for (b in 0 until TELEMETRY_BAND_COUNT) {
                val bandSample = abs(telemetryAnalyzers[b].process(monoOut))
                val env = telemetryEnvelopes[b]
                val alpha = if (bandSample > env) telemetryAttackAlpha else telemetryReleaseAlpha
                var nextEnv = env + alpha * (bandSample - env)
                if (nextEnv < 1e-9f) nextEnv = 0f
                telemetryEnvelopes[b] = nextEnv
            }
        }

        publishTelemetryEnvelopes()
    }

    private fun readFractional(
        ring: FloatArray,
        writePos: Int,
        mask: Int,
        delaySamples: Float
    ): Float {
        val safeDelay = delaySamples.coerceIn(MIN_ITD_OFFSET, (ring.size - 8).toFloat())
        val intDelay = floor(safeDelay).toInt()
        val frac = safeDelay - intDelay
        val baseIdx = writePos - intDelay
        val ym1 = ring[(baseIdx + 1) and mask]
        val y0 = ring[baseIdx and mask]
        val y1 = ring[(baseIdx - 1) and mask]
        val y2 = ring[(baseIdx - 2) and mask]
        return DspMath.cubicHermite(ym1, y0, y1, y2, frac)
    }

    private fun ensureBuffersForSampleRate(sampleRateHz: Int) {
        val sr = sampleRateHz.coerceAtLeast(8000)
        // ITD buffer needs only ~10 ms
        val minItd = (sr * 0.015f).roundToInt().coerceAtLeast(128)
        var itdPow2 = 256
        while (itdPow2 < minItd) itdPow2 = itdPow2 shl 1
        if (itdRingL.size != itdPow2) {
            itdRingL = FloatArray(itdPow2)
            itdRingR = FloatArray(itdPow2)
            itdWritePos = 0
        }

        // Early reflection buffer needs ~120 ms
        val minEr = (sr * 0.130f).roundToInt().coerceAtLeast(2048)
        var erPow2 = 4096
        while (erPow2 < minEr) erPow2 = erPow2 shl 1
        if (erRingL.size != erPow2) {
            erRingL = FloatArray(erPow2)
            erRingR = FloatArray(erPow2)
            erWritePos = 0
        }

        // FDN buffers up to ~120 ms per line
        val maxFdnLen = (sr * 0.12f).roundToInt().coerceAtLeast(2048)
        if (fdnLines[0].size < maxFdnLen) {
            fdnLines = Array(FDN_ORDER) { FloatArray(maxFdnLen + 64) }
            fdnPos.fill(0)
        }
    }

    private fun syncDspIfNeeded(sampleRateHz: Int) {
        val ver = paramVersion.get()
        if (ver == appliedVersion && sampleRateHz == appliedSampleRateHz) return

        val snap = pendingParams
        val sr = sampleRateHz.toDouble()
        paramSmoothAlpha = DspMath.onePoleAlpha(0.018f, sampleRateHz.toFloat())
        telemetryAttackAlpha = DspMath.onePoleAlpha(0.008f, sampleRateHz.toFloat())
        telemetryReleaseAlpha = DspMath.onePoleAlpha(0.140f, sampleRateHz.toFloat())

        // 1. Virtual speaker azimuth geometry
        val effWidth = if (snap.speakerSafe) snap.width.coerceIn(0.2f, 1.15f) else snap.width.coerceIn(0f, 1.8f)
        val spreadDeg = (46f * effWidth).coerceIn(0f, 68f)
        val thetaL = wrapAngleRad((snap.azimuthDeg - spreadDeg) * DEG_TO_RAD)
        val thetaR = wrapAngleRad((snap.azimuthDeg + spreadDeg) * DEG_TO_RAD)

        val itdScale = if (snap.speakerSafe) 0.20 else 1.0
        val signedItdL = woodworthItdSec(thetaL) * itdScale * sr
        val signedItdR = woodworthItdSec(thetaR) * itdScale * sr

        tgtDelayLL = MIN_ITD_OFFSET + maxOf(0.0, signedItdL).toFloat()
        tgtDelayRL = MIN_ITD_OFFSET + maxOf(0.0, signedItdR).toFloat()
        tgtDelayLR = MIN_ITD_OFFSET + maxOf(0.0, -signedItdL).toFloat()
        tgtDelayRR = MIN_ITD_OFFSET + maxOf(0.0, -signedItdR).toFloat()

        // Smooth C1 ear-level + ILD panning
        val sL = sin(thetaL).toFloat()
        val sR = sin(thetaR).toFloat()
        val contraAtten = if (snap.speakerSafe) 0.14f else 1.0f

        val gLLRaw = earPresenceGain(-sL)
        val gLRRaw = earPresenceGain(sL) * contraAtten
        val gRLRaw = earPresenceGain(-sR) * contraAtten
        val gRRRaw = earPresenceGain(sR)

        // Normalize direct loudness slightly so extreme angles stay balanced
        val directDepthAtten = 1.0f - 0.12f * snap.depth
        tgtGainLL = gLLRaw * directDepthAtten
        tgtGainLR = gLRRaw * directDepthAtten
        tgtGainRL = gRLRaw * directDepthAtten
        tgtGainRR = gRRRaw * directDepthAtten

        if (appliedSampleRateHz == 0) {
            curDelayLL = tgtDelayLL
            curDelayLR = tgtDelayLR
            curDelayRL = tgtDelayRL
            curDelayRR = tgtDelayRR
            curGainLL = tgtGainLL
            curGainLR = tgtGainLR
            curGainRL = tgtGainRL
            curGainRR = tgtGainRR
        }

        // 2. Head-shadow shelves per binaural path
        val shadowScale = if (snap.speakerSafe) 0.25f else 1.0f
        hsLL.coeffs = headShadowShelf(sampleRateHz, maxOf(0f, sL) * shadowScale)
        hsLR.coeffs = headShadowShelf(sampleRateHz, maxOf(0f, -sL) * shadowScale)
        hsRL.coeffs = headShadowShelf(sampleRateHz, maxOf(0f, sR) * shadowScale)
        hsRR.coeffs = headShadowShelf(sampleRateHz, maxOf(0f, -sR) * shadowScale)

        // 3. Pinna Dual-Shelf + Front/Back Blauert cues
        val avgCosFront = (cos(thetaL) + cos(thetaR)) * 0.5
        val rearFactor = maxOf(0.0, -avgCosFront).toFloat()
        val elevNorm = if (snap.elevationDeg >= 0f) {
            (snap.elevationDeg / 90f).coerceIn(0f, 1f)
        } else {
            (snap.elevationDeg / 45f).coerceIn(-1f, 0f)
        }
        val depthAirDb = -1.8f * snap.depth
        val highShelfGainL = (3.4f * elevNorm - 4.4f * rearFactor + depthAirDb - 0.8f * maxOf(0f, (sL + sR) * 0.5f)).coerceIn(-10f, 6f)
        val highShelfGainR = (3.4f * elevNorm - 4.4f * rearFactor + depthAirDb - 0.8f * maxOf(0f, -(sL + sR) * 0.5f)).coerceIn(-10f, 6f)
        val lowShelfGain = (-1.3f * elevNorm + 0.6f * rearFactor).coerceIn(-4f, 4f)

        val lowPinna = BiquadDesign.compute(BiquadType.LOW_SHELF, sampleRateHz, 450f, DspMath.INV_SQRT2, lowShelfGain)
        pinnaLowShelfL.coeffs = lowPinna
        pinnaLowShelfR.coeffs = lowPinna

        pinnaHighShelfL.coeffs = BiquadDesign.compute(BiquadType.HIGH_SHELF, sampleRateHz, 5800f, DspMath.INV_SQRT2, highShelfGainL)
        pinnaHighShelfR.coeffs = BiquadDesign.compute(BiquadType.HIGH_SHELF, sampleRateHz, 5800f, DspMath.INV_SQRT2, highShelfGainR)

        val rearPeak = BiquadDesign.compute(BiquadType.PEAKING, sampleRateHz, 1100f, 1.3f, 1.8f * rearFactor)
        pinnaRearPeakL.coeffs = rearPeak
        pinnaRearPeakR.coeffs = rearPeak

        // 4. 4-Wall Room Dimensions & Early-Reflection Multi-Tap Delay Network
        val rSize = snap.roomSize.coerceIn(0.1f, 2.0f)
        val roomW = 3.6f + rSize * 11.5f
        val roomD = 4.5f + rSize * 15.0f
        val roomH = 2.6f + rSize * 5.2f
        val speedOfSound = 343.0f
        val maxErTap = erRingL.size - 8

        val wallGain: Float
        val wallCutoffHz: Float
        val tailFb: Float
        when (snap.wallMaterial) {
            WallMaterial.SOFT -> {
                wallGain = 0.52f
                wallCutoffHz = 2400f
                tailFb = 0.36f
            }
            WallMaterial.WOOD -> {
                wallGain = 0.70f
                wallCutoffHz = 4800f
                tailFb = 0.50f
            }
            WallMaterial.CONCRETE -> {
                wallGain = 0.86f
                wallCutoffHz = 9500f
                tailFb = 0.62f
            }
        }

        // Physical wall bounce times (ms) with subtle L/R asymmetry to avoid comb-filtering
        val delayMsL = floatArrayOf(
            ((roomW * 0.48f) / speedOfSound * 1000f).coerceIn(3.5f, 80f),                 // Left wall
            ((roomW * 0.54f) / speedOfSound * 1000f + 1.4f).coerceIn(4.5f, 82f),          // Right wall cross
            (((1.2f + snap.depth * 2.1f) * roomD * 0.14f) / speedOfSound * 1000f).coerceIn(5.0f, 75f), // Front stage wall
            ((roomD * 0.58f) / speedOfSound * 1000f).coerceIn(11f, 92f),                  // Rear wall
            ((roomH * 1.15f) / speedOfSound * 1000f).coerceIn(7f, 78f),                   // Ceiling bounce
            (((roomW + roomD) * 0.36f) / speedOfSound * 1000f).coerceIn(14f, 96f)         // Diagonal 2nd order
        )
        val delayMsR = floatArrayOf(
            delayMsL[0] + 1.3f,
            delayMsL[1] - 0.9f,
            delayMsL[2] + 1.7f,
            delayMsL[3] + 2.1f,
            delayMsL[4] + 1.1f,
            delayMsL[5] + 2.4f
        )

        val baseErWeightsL = floatArrayOf(0.42f, 0.22f, 0.31f, -0.24f, 0.27f, -0.18f)
        val baseErWeightsR = floatArrayOf(0.22f, 0.42f, 0.31f, 0.24f, -0.25f, 0.19f)
        val baseCrossWeights = floatArrayOf(0.14f, 0.14f, 0.10f, 0.16f, 0.12f, 0.15f)

        for (t in 0 until ER_TAP_COUNT) {
            erTapDelaysL[t] = (delayMsL[t] * 0.001f * sampleRateHz).roundToInt().coerceIn(8, maxErTap)
            erTapDelaysR[t] = (delayMsR[t] * 0.001f * sampleRateHz).roundToInt().coerceIn(8, maxErTap)
            erTapGainsL[t] = baseErWeightsL[t] * wallGain
            erTapGainsR[t] = baseErWeightsR[t] * wallGain
            erTapCrossGains[t] = baseCrossWeights[t] * wallGain
        }

        val erLpf = BiquadDesign.compute(BiquadType.LOW_PASS, sampleRateHz, wallCutoffHz, DspMath.INV_SQRT2)
        val erHpf = BiquadDesign.compute(BiquadType.HIGH_PASS, sampleRateHz, 115f, DspMath.INV_SQRT2)
        erWallLpfL.coeffs = erLpf
        erWallLpfR.coeffs = erLpf
        erHpfL.coeffs = erHpf
        erHpfR.coeffs = erHpf

        val tailHpf = BiquadDesign.compute(BiquadType.HIGH_PASS, sampleRateHz, 140f, DspMath.INV_SQRT2)
        tailHpfL.coeffs = tailHpf
        tailHpfR.coeffs = tailHpf

        // 5. Hadamard FDN prime delay lengths scaled cleanly to sampleRate & roomSize
        val sizeScale = 0.65f + 0.45f * rSize
        val srScale = sampleRateHz.toFloat() / 48000f
        val basePrimes = intArrayOf(1381, 1777, 2069, 2543)
        for (i in 0 until FDN_ORDER) {
            val len = (basePrimes[i] * srScale * sizeScale).roundToInt().coerceIn(64, fdnLines[i].size - 1)
            fdnLengths[i] = len
            if (fdnPos[i] >= len) fdnPos[i] = 0
        }
        fdnDampAlpha = DspMath.onePoleLowPassAlpha(wallCutoffHz, sampleRateHz.toFloat())
        fdnFeedbackGain = (tailFb * (0.85f + 0.15f * (rSize / 2f))).coerceIn(0.15f, 0.68f)

        // 6. 6-Band Telemetry Filters
        for (b in 0 until TELEMETRY_BAND_COUNT) {
            telemetryAnalyzers[b].coeffs = BiquadDesign.compute(
                type = BiquadType.BAND_PASS,
                sampleRateHz = sampleRateHz,
                freqHz = TELEMETRY_BAND_FREQS_HZ[b],
                q = 1.4f
            )
        }

        appliedVersion = ver
        appliedSampleRateHz = sampleRateHz
    }

    private fun headShadowShelf(sampleRateHz: Int, shadowAmount: Float): BiquadCoeffs {
        val s = shadowAmount.coerceIn(0f, 1f)
        if (s < 0.02f) return BiquadCoeffs.IDENTITY
        return BiquadDesign.compute(
            type = BiquadType.HIGH_SHELF,
            sampleRateHz = sampleRateHz,
            freqHz = 1750f,
            q = DspMath.INV_SQRT2,
            gainDb = -8.5f * s
        )
    }

    private fun earPresenceGain(signedSine: Float): Float {
        // C1 smooth curve across [-1..+1]: ~0.17 on far contralateral side, ~0.62 at +30 deg, ~0.84 at +90 deg
        val t = ((signedSine + 1.0f) * 0.5f).coerceIn(0f, 1f)
        return 0.17f + 0.67f * t.pow(1.35f)
    }

    private fun woodworthItdSec(thetaRad: Double): Double {
        val sinTheta = sin(thetaRad).coerceIn(-1.0, 1.0)
        val phi = abs(asin(sinTheta))
        val magnitude = (HEAD_RADIUS_M / SPEED_OF_SOUND_MPS) * (phi + sin(phi))
        return sign(sinTheta) * magnitude
    }

    private fun wrapAngleRad(rad: Float): Double {
        var r = rad.toDouble() % (2.0 * PI)
        if (r > PI) r -= 2.0 * PI
        if (r < -PI) r += 2.0 * PI
        return r
    }

    private fun publishTelemetryEnvelopes() {
        val nextIdx = activeTelemetryBufIdx xor 1
        val outArr = telemetryBuffers[nextIdx]
        for (b in 0 until TELEMETRY_BAND_COUNT) {
            val db = DspMath.linearToDb(telemetryEnvelopes[b], floorDb = -60f)
            outArr[b] = ((db + 54f) / 54f).coerceIn(0f, 1f)
        }
        activeTelemetryBufIdx = nextIdx
        telemetryRef.set(outArr)
    }

    private fun publishTelemetryZero() {
        val nextIdx = activeTelemetryBufIdx xor 1
        telemetryBuffers[nextIdx].fill(0f)
        activeTelemetryBufIdx = nextIdx
        telemetryRef.set(telemetryBuffers[nextIdx])
    }

    private fun Stage3DPreset.toLocalPreset(): Preset = when (this) {
        Stage3DPreset.OFF -> Preset.OFF
        Stage3DPreset.INTIMATE_CLUB -> Preset.INTIMATE_CLUB
        Stage3DPreset.STUDIO -> Preset.STUDIO
        Stage3DPreset.CONCERT_HALL -> Preset.CONCERT_HALL
        Stage3DPreset.FRONT_ROW -> Preset.FRONT_ROW
        Stage3DPreset.AROUND_STAGE -> Preset.AROUND_STAGE
    }

    private fun Stage3DWallMaterial.toLocalMaterial(): WallMaterial = when (this) {
        Stage3DWallMaterial.SOFT -> WallMaterial.SOFT
        Stage3DWallMaterial.WOOD -> WallMaterial.WOOD
        Stage3DWallMaterial.CONCRETE -> WallMaterial.CONCRETE
    }

    companion object {
        const val TELEMETRY_BAND_COUNT = 6
        val TELEMETRY_BAND_FREQS_HZ = floatArrayOf(60f, 250f, 1000f, 3000f, 8000f, 14000f)
        private const val ER_TAP_COUNT = 6
        private const val FDN_ORDER = 4
        private const val HEAD_RADIUS_M = 0.0875
        private const val SPEED_OF_SOUND_MPS = 343.0
        private const val DEG_TO_RAD = (PI / 180.0).toFloat()
        private const val MIN_ITD_OFFSET = 2.0f
    }
}
