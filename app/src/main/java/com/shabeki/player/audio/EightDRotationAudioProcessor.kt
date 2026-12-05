package com.shabeki.player.audio

import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import com.shabeki.player.data.model.EightDRotationConfig
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Pure-Kotlin 8D constant-power sine LFO stereo autopanner.
 * Uses zero Android platform PresetReverb effects.
 */
@OptIn(UnstableApi::class)
class EightDRotationAudioProcessor : ShabekiFloatDspProcessor() {

    @Volatile
    var enabled: Boolean = false

    @Volatile
    var rateHz: Float = 0.125f

    var cycleSeconds: Float
        get() = 1.0f / DspMath.sanitizeFinite(rateHz).coerceIn(0.03f, 2.0f)
        set(value) {
            val safe = DspMath.sanitizeFinite(value).coerceIn(0.5f, 33.0f)
            rateHz = (1.0f / safe).coerceIn(0.03f, 2.0f)
        }

    @Volatile
    var depth: Float = 0.85f

    fun applyConfig(config: EightDRotationConfig) {
        enabled = config.enabled
        rateHz = config.rateHz.coerceIn(0.03f, 2.0f)
        depth = config.depth
    }

    private var phaseRad: Double = 0.0

    override fun isDspActive(): Boolean = enabled && depth.coerceIn(0f, 1f) > 0.005f

    override fun onStateReset() {
        phaseRad = 0.0
    }

    override fun onBypassed() {
        phaseRad = 0.0
    }

    override fun processFloatBlock(
        buffer: FloatArray,
        frameCount: Int,
        channelCount: Int,
        sampleRateHz: Int
    ) {
        if (channelCount < 2) return
        val safeDepth = DspMath.sanitizeFinite(depth).coerceIn(0f, 1f)
        val safeRateHz = DspMath.sanitizeFinite(rateHz).coerceIn(0.03f, 2.0f)
        val phaseStep = (2.0 * PI * safeRateHz.toDouble()) / sampleRateHz.toDouble()
        val twoPi = 2.0 * PI
        val quarterPi = PI * 0.25

        for (f in 0 until frameCount) {
            val base = f * channelCount
            val l = buffer[base]
            val r = buffer[base + 1]

            val panNorm = sin(phaseRad).toFloat() * safeDepth // -1 (L) .. +1 (R)
            val theta = (panNorm + 1.0) * quarterPi
            val gainL = DspMath.SQRT2 * cos(theta).toFloat()
            val gainR = DspMath.SQRT2 * sin(theta).toFloat()

            val mid = 0.5f * (l + r)
            val side = 0.5f * (l - r)
            val sideKeep = side * cos(panNorm.toDouble() * PI * 0.425).toFloat()

            buffer[base] = DspMath.sanitizeFinite(mid * gainL + sideKeep)
            buffer[base + 1] = DspMath.sanitizeFinite(mid * gainR - sideKeep)

            phaseRad += phaseStep
            if (phaseRad >= twoPi) {
                phaseRad -= twoPi
            }
        }
    }
}
