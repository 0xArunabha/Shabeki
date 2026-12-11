package com.shabeki.player.audio

import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import com.shabeki.player.audio.dsp.HeadphoneHrtf
import com.shabeki.player.data.model.Surround3DConfig
import com.shabeki.player.data.model.Surround3DOutputMode
import com.shabeki.player.data.model.Surround3DRoomSize
import com.shabeki.player.data.model.Surround3DSpeakerSpan
import java.util.concurrent.atomic.AtomicInteger
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * 3D Surround: stereo in, stereo out, with two renders.
 *
 * **Headphones** upmixes each frame into Centre, Front L/R and decorrelated Surround L/R, then
 * renders five virtual speakers binaurally through head-related filters measured on a dummy head
 * ([HeadphoneHrtf]): the front pair's angle follows Width, the rear pair sits at 110 degrees with
 * precedence delays, and a small room is added. Above [HeadphoneHrtf.MAX_RATE_HZ] a lighter
 * render stands in: Woodworth delays and complementary ipsi/contra shelves that keep a phantom
 * centre flat.
 *
 * **Speakers** leaves the mid untouched, centres side bass, adds rear ambience, and runs a
 * band-limited recursive crosstalk canceller on the side only. The mono fold-down therefore
 * matches bypass, which matters on phones that play exactly that fold-down.
 *
 * Every filter is a one-pole (stable and well conditioned at any rate), every parameter is a
 * per-sample smoothed gain or delay, and mode/room/span changes dip through dry, so nothing
 * clicks. A slow loudness lock keeps level matched to bypass and a peak guard stops the effect
 * from raising peaks. Zero added latency; nothing is allocated on the audio thread.
 *
 * Mono, multichannel and out-of-range sample rates pass through untouched.
 */
@OptIn(UnstableApi::class)
class Surround3DAudioProcessor : ShabekiFloatDspProcessor() {

    // ---- Writer side (main or IO thread) --------------------------------------------------

    private val writeLock = Any()
    private val version = AtomicInteger(0)

    @Volatile
    private var pending: Targets = Targets.DISABLED

    @Volatile
    private var targetEnabled = false

    /** Current loudness-lock trim, in dB. Written once per block. */
    @Volatile
    var loudnessTrimDb: Float = 0f
        private set

    /** Why the effect is resting for the current format: one of the REST_ constants. */
    @Volatile
    var restReason: Int = REST_NONE
        private set

    @Volatile
    private var lastBlockNs = 0L

    /** Sample rate of the last block the effect processed, 0 before any. For the live status. */
    @Volatile
    var liveRateHz: Int = 0
        private set

    /** True when the audio thread ran the effect on a block within the last [windowMs]. */
    fun processedRecently(windowMs: Long = 1_500L): Boolean {
        val last = lastBlockNs
        return last != 0L && (System.nanoTime() - last) < windowMs * 1_000_000L
    }

    fun applyConfig(config: Surround3DConfig, resolvedMode: Surround3DOutputMode) {
        synchronized(writeLock) {
            val next = Targets.derive(config.sanitized(), resolvedMode)
            pending = next
            targetEnabled = next.enabled
            version.incrementAndGet()
        }
    }

    // ---- Audio thread state ----------------------------------------------------------------

    private var appliedVersion = -1
    private var want: Targets = Targets.DISABLED

    private var activeSpeakers = false
    private var activeSpan = Surround3DSpeakerSpan.PHONE
    private var activeRoom = Surround3DRoomSize.SMALL

    private var appliedRateHz = 0
    private var sr = 48_000f

    // Headphone binaural stage. [hrtfEnabled] exists so tests can set the two renders side by side.
    private val hrtf = HeadphoneHrtf()

    @Volatile
    internal var hrtfEnabled = true

    // Per-rate constants.
    private var a120 = 0f
    private var a1600 = 0f
    private var a2500 = 0f
    private var a300 = 0f
    private var aDamp = 0f
    private var aLo = 0f
    private var aHi = 0f
    private var d1 = 1
    private var d2 = 1
    private var dA = 1
    private var dW = 1
    private var tauS = 0f
    private var dx = 1f
    private var tL1 = 1
    private var tL2 = 1
    private var tL3 = 1
    private var tL4 = 1
    private var oL1 = 1
    private var oL2 = 1
    private var tR1 = 1
    private var tR2 = 1
    private var tR3 = 1
    private var tR4 = 1
    private var oR1 = 1
    private var oR2 = 1
    private var aParam = 0f
    private var aIntensity = 0f
    private var aRoom = 0f
    private var aSteer = 0f
    private var aLamSlow = 0f
    private var aLamFast = 0f
    private var aGuard = 0f
    private var envDecay = 0f
    private var engageUp = 0f
    private var engageDown = 0f

    // Delay lines. Sizes cover 384 kHz; every mask is a sub-mask of MASK_E, so one write
    // position serves all of them.
    private val ringFL = FloatArray(RING_F)
    private val ringFR = FloatArray(RING_F)
    private val ringS = FloatArray(RING_S)
    private val ringEL = FloatArray(RING_E)
    private val ringER = FloatArray(RING_E)
    private val ringX = FloatArray(RING_X)
    private val ringW = FloatArray(RING_S)
    private var pos = 0

    // One-pole filter states.
    private var hpM = 0f
    private var hpS = 0f
    private var shelfRear = 0f
    private var ipsiL = 0f
    private var ipsiR = 0f
    private var contraL = 0f
    private var contraR = 0f
    private var dampL = 0f
    private var dampR = 0f
    private var hpWL = 0f
    private var hpWR = 0f
    private var hpSide2 = 0f
    private var hpSo = 0f
    private var hpSo2 = 0f
    private var hpMd = 0f
    private var xtcHp1 = 0f
    private var xtcHp2 = 0f
    private var xtcLp = 0f

    // Smoothed parameters (current values).
    private var sIntensity = 0f
    private var sGI = 0.7f
    private var sGX = 0.3f
    private var sKI = 1f
    private var sItd = 0f
    private var sAF = 1f
    private var sSigma = 0f
    private var sErG = 0f
    private var sDirG = 1f
    private var sXtcG = 0f
    private var sSigmaSpk = 0f
    private var sASpk = 1f
    private var sSteer = 0f
    private var sWideG = 0f
    private var sPsG = 0f
    private var sWidth = 0.5f

    // Engage, loudness lock, correlation and peak guard.
    private var engage = 0f
    private var dipping = false
    private var snapOnNextBlock = true
    private var lam = 1f
    private var lamTarget = 1f
    private var lamFastSamples = 0
    private var rhoS = 0.5f
    private var rhoHat = 0.4f
    private var pIn = 0f
    private var pOut = 0f
    private var inEnv = 0f
    private var guardGain = 1f
    private var wasBypassed = false

    // Per-block accumulators written by the render loops.
    private var blockSumM2 = 0f
    private var blockSumS2 = 0f
    private var blockSumOut = 0f
    private var blockPoisoned = false

    override fun isDspActive(): Boolean {
        val format = inputAudioFormat
        if (format.channelCount <= 0) {
            restReason = REST_NONE
            return false
        }
        if (format.channelCount != 2) {
            restReason = if (format.channelCount == 1) REST_MONO_SOURCE else REST_MULTICHANNEL_SOURCE
            return false
        }
        if (format.sampleRate !in MIN_RATE_HZ..MAX_RATE_HZ) {
            restReason = REST_UNSUPPORTED_RATE
            return false
        }
        restReason = REST_NONE
        return targetEnabled || engage > 0f || guardGain < 0.999f
    }

    override fun onStateReset() {
        syncWant()
        applyStructure(want, resetLoudness = false)
        snapSmoothers(want)
        engage = if (want.enabled) 1f else 0f
        dipping = false
        guardGain = 1f
        inEnv = 0f
    }

    override fun onBypassed() {
        if (wasBypassed) return
        wasBypassed = true
        zeroRingsAndFilters()
        engage = 0f
        dipping = false
        snapOnNextBlock = true
        lam = 1f
        lamTarget = 1f
        lamFastSamples = if (appliedRateHz > 0) appliedRateHz else 48_000
        rhoS = 0.5f
        pIn = 0f
        pOut = 0f
        guardGain = 1f
        inEnv = 0f
        loudnessTrimDb = 0f
    }

    override fun processFloatBlock(
        buffer: FloatArray,
        frameCount: Int,
        channelCount: Int,
        sampleRateHz: Int
    ) {
        if (channelCount != 2 || frameCount <= 0) return
        wasBypassed = false
        lastBlockNs = System.nanoTime()
        liveRateHz = sampleRateHz
        // Media3 can configure the next format while the old stream drains, so per-rate
        // constants follow each block's own rate rather than onFormatConfigured.
        syncWant()
        if (sampleRateHz != appliedRateHz) recomputeRate(sampleRateHz)
        val target = want
        val structuralMismatch = target.speakers != activeSpeakers ||
            (target.speakers && target.span != activeSpan) ||
            (!target.speakers && target.roomSize != activeRoom)
        if (structuralMismatch) {
            if (engage <= 0f) {
                applyStructure(target, resetLoudness = true)
                snapSmoothers(target)
                dipping = false
            } else {
                dipping = true
            }
        }
        if (snapOnNextBlock) {
            snapSmoothers(target)
            snapOnNextBlock = false
        }
        val engageTarget = if (dipping || !target.enabled) 0f else 1f

        blockPoisoned = false
        if (activeSpeakers) {
            renderSpeakers(buffer, frameCount, target, engageTarget)
        } else {
            renderHeadphones(buffer, frameCount, target, engageTarget)
        }
        finishBlock(frameCount)

        if (dipping && engage <= 0f) {
            applyStructure(want, resetLoudness = true)
            snapSmoothers(want)
            dipping = false
        }
        if (blockPoisoned) {
            zeroRingsAndFilters()
            guardGain = 1f
            inEnv = 0f
            lam = 1f
            lamTarget = 1f
            pIn = 0f
            pOut = 0f
            rhoS = 0.5f
            lamFastSamples = if (appliedRateHz > 0) appliedRateHz else 48_000
        }
    }

    // ---- Renders -------------------------------------------------------------------------

    private fun renderHeadphones(buf: FloatArray, n: Int, t: Targets, engageTarget: Float) {
        val a120 = a120
        val a1600 = a1600
        val a2500 = a2500
        val a300 = a300
        val dW = dW
        val ringW = ringW
        val aDamp = aDamp
        val aP = aParam
        val aI = aIntensity
        val aR = aRoom
        val aSt = aSteer
        val aLam = if (lamFastSamples > 0) aLamFast else aLamSlow
        val aG = aGuard
        val decay = envDecay
        val up = engageUp
        val down = engageDown
        val ringFL = ringFL
        val ringFR = ringFR
        val ringS = ringS
        val ringEL = ringEL
        val ringER = ringER
        val d1 = d1
        val d2 = d2
        val rearX1 = d1 + tauS
        val rearX2 = d2 + tauS
        val tL1 = tL1
        val tL2 = tL2
        val tL3 = tL3
        val tL4 = tL4
        val oL1 = oL1
        val oL2 = oL2
        val tR1 = tR1
        val tR2 = tR2
        val tR3 = tR3
        val tR4 = tR4
        val oR1 = oR1
        val oR2 = oR2

        val tInt = t.intensity
        val tGI = t.gI
        val tGX = t.gX
        val tKI = t.kI
        val tItd = t.itdFrontSec * sr
        val tAF = t.aF
        val tSig = t.sigmaHp
        val tErG = t.erG
        val tDirG = t.dirG
        val tSteer = t.vocalFocus * rhoHat
        val tLam = lamTarget
        val tWide = t.wideG
        val tPs = t.psG
        val tWidth = t.width

        // Head-related filters up to their rate limit, the lighter shelf render above it.
        val hrtfOn = hrtfEnabled && appliedRateHz <= HeadphoneHrtf.MAX_RATE_HZ
        val hrtf = hrtf
        if (hrtfOn) hrtf.setWidth(sWidth)
        val wideScale = if (hrtfOn) HRTF_WIDEN_SCALE else 1f

        var p = pos
        var hpM = hpM
        var hpS = hpS
        var shelfRear = shelfRear
        var ipsiL = ipsiL
        var ipsiR = ipsiR
        var contraL = contraL
        var contraR = contraR
        var dampL = dampL
        var dampR = dampR
        var hpWL = hpWL
        var hpWR = hpWR
        var hpSo = hpSo
        var hpSo2 = hpSo2
        var hpMd = hpMd
        var sWideG = sWideG
        var sPsG = sPsG
        var sWid = sWidth
        var sInt = sIntensity
        var sGI = sGI
        var sGX = sGX
        var sKI = sKI
        var sItd = sItd
        var sAF = sAF
        var sSig = sSigma
        var sErG = sErG
        var sDirG = sDirG
        var sSteer = sSteer
        var lam = lam
        var e = engage
        var gG = guardGain
        var env = inEnv
        var sumM2 = 0f
        var sumS2 = 0f
        var sumOut = 0f
        var poisoned = false
        val roomOn = tErG > 0f || sErG > 1e-6f

        for (f in 0 until n) {
            val i = f shl 1
            val xL = buf[i]
            val xR = buf[i + 1]

            sInt += aI * (tInt - sInt)
            sGI += aP * (tGI - sGI)
            sGX += aP * (tGX - sGX)
            sKI += aP * (tKI - sKI)
            sItd += aP * (tItd - sItd)
            sAF += aP * (tAF - sAF)
            sSig += aP * (tSig - sSig)
            sErG += aR * (tErG - sErG)
            sDirG += aR * (tDirG - sDirG)
            sSteer += aSt * (tSteer - sSteer)
            sWideG += aP * (tWide - sWideG)
            sPsG += aP * (tPs - sPsG)
            sWid += aP * (tWidth - sWid)
            lam += aLam * (tLam - lam)
            e = if (e < engageTarget) min(engageTarget, e + up) else max(engageTarget, e - down)

            val m = 0.5f * (xL + xR)
            val s = 0.5f * (xL - xR)
            hpM += a120 * (m - hpM)
            val mh = m - hpM
            hpS += a120 * (s - hpS)
            val sh = s - hpS
            sumM2 += mh * mh
            sumS2 += sh * sh

            // Upmix: correlated material moves from the phantom pair to the real centre.
            val c = sSteer * m
            val fwd = m - c
            val fl = fwd + sAF * s
            val fr = fwd - sAF * s

            // Rear feed: bass-free side, softened above 2.5 kHz, delayed for precedence.
            shelfRear += a2500 * (sh - shelfRear)
            val rearFeed = shelfRear + K_REAR * (sh - shelfRear)
            ringS[p and MASK_S] = rearFeed
            val sli = sSig * ringS[(p - d1) and MASK_S]
            val sri = -sSig * ringS[(p - d2) and MASK_S]

            var wl: Float
            var wr: Float
            if (hrtfOn) {
                // Five virtual speakers heard through the head-related filters.
                hrtf.process(c, fl, fr, sli, sri)
                wl = hrtf.outL
                wr = hrtf.outR
            } else {
                val slx = sSig * readFrac(ringS, p, rearX1, MASK_S)
                val srx = -sSig * readFrac(ringS, p, rearX2, MASK_S)

                // Fronts: ipsilateral shelf, contralateral ITD plus head shadow.
                val pf = p and MASK_F
                ringFL[pf] = fl
                ringFR[pf] = fr
                val fld = readFrac(ringFL, p, sItd, MASK_F)
                val frd = readFrac(ringFR, p, sItd, MASK_F)
                ipsiL += a1600 * (fl - ipsiL)
                val il = sGI * (ipsiL + sKI * (fl - ipsiL))
                ipsiR += a1600 * (fr - ipsiR)
                val ir = sGI * (ipsiR + sKI * (fr - ipsiR))
                val inXL = sGX * frd + G_XS * srx
                contraL += a1600 * (inXL - contraL)
                val xl = contraL + K_X * (inXL - contraL)
                val inXR = sGX * fld + G_XS * slx
                contraR += a1600 * (inXR - contraR)
                val xr = contraR + K_X * (inXR - contraR)

                wl = c + il + G_IS * sli + xl
                wr = c + ir + G_IS * sri + xr
            }

            // Room: alternating-sign early reflections, so the low end nearly cancels.
            val pe = p and MASK_E
            ringEL[pe] = fl + 0.7f * sli + 0.5f * c
            ringER[pe] = fr + 0.7f * sri + 0.5f * c
            if (roomOn) {
                val erl = 0.42f * ringEL[(p - tL1) and MASK_E] - 0.33f * ringEL[(p - tL2) and MASK_E] +
                    0.27f * ringEL[(p - tL3) and MASK_E] - 0.21f * ringEL[(p - tL4) and MASK_E] +
                    0.30f * ringER[(p - oL1) and MASK_E] - 0.22f * ringER[(p - oL2) and MASK_E]
                val err = 0.42f * ringER[(p - tR1) and MASK_E] - 0.33f * ringER[(p - tR2) and MASK_E] +
                    0.27f * ringER[(p - tR3) and MASK_E] - 0.21f * ringER[(p - tR4) and MASK_E] +
                    0.30f * ringEL[(p - oR1) and MASK_E] - 0.22f * ringEL[(p - oR2) and MASK_E]
                dampL += aDamp * (erl - dampL)
                dampR += aDamp * (err - dampR)
                wl = sDirG * wl + sErG * dampL
                wr = sDirG * wr + sErG * dampR
            } else {
                wl *= sDirG
                wr *= sDirG
            }

            // Widener: boost the side and add a delayed copy of the mid to it. Under HRTF, keep the
            // side boost above 1.6 kHz (2nd-order) so it does not disturb the 300..900 Hz ITD cue.
            // The mid is left alone, so the mono fold-down stays what it was.
            val mo = 0.5f * (wl + wr)
            val so = 0.5f * (wl - wr)
            ringW[p and MASK_S] = mo
            val md = ringW[(p - dW) and MASK_S]
            hpMd += a300 * (md - hpMd)
            val wideHi = if (hrtfOn) {
                hpSo += a1600 * (so - hpSo)
                val h1 = so - hpSo
                hpSo2 += a1600 * (h1 - hpSo2)
                h1 - hpSo2
            } else {
                hpSo += a300 * (so - hpSo)
                so - hpSo
            }
            val sWide = so + wideScale * sWideG * wideHi + sPsG * (md - hpMd)
            wl = mo + sWide
            wr = mo - sWide

            hpWL += a120 * (wl - hpWL)
            hpWR += a120 * (wr - hpWR)
            val hl = wl - hpWL
            val hr = wr - hpWR
            sumOut += 0.5f * (hl * hl + hr * hr)

            val ramp = e * e * (3f - 2f * e)
            val b = sInt * ramp
            var oL = xL + b * (lam * wl - xL)
            var oR = xR + b * (lam * wr - xR)

            // Peak guard: never more than +1.5 dB over the dry peak, never past -0.1 dBFS.
            val inPeak = max(abs(xL), abs(xR))
            env = min(ENV_CAP, max(inPeak, env * decay))
            val threshold = max(env, min(GUARD_CEILING, max(0.25f, 1.19f * env)))
            gG += aG * (1f - gG)
            val outPeak = max(abs(oL), abs(oR))
            if (outPeak * gG > threshold) gG = threshold / outPeak
            oL *= gG
            oR *= gG
            if (!(oL + oR).isFinite()) {
                oL = xL
                oR = xR
                poisoned = true
            }
            buf[i] = oL
            buf[i + 1] = oR
            p = (p + 1) and MASK_E
        }

        pos = p
        this.hpM = hpM
        this.hpS = hpS
        this.shelfRear = shelfRear
        this.ipsiL = ipsiL
        this.ipsiR = ipsiR
        this.contraL = contraL
        this.contraR = contraR
        this.dampL = dampL
        this.dampR = dampR
        this.hpWL = hpWL
        this.hpWR = hpWR
        this.hpSo = hpSo
        this.hpSo2 = hpSo2
        this.hpMd = hpMd
        this.sWideG = sWideG
        this.sPsG = sPsG
        sWidth = sWid
        sIntensity = sInt
        this.sGI = sGI
        this.sGX = sGX
        this.sKI = sKI
        this.sItd = sItd
        this.sAF = sAF
        sSigma = sSig
        this.sErG = sErG
        this.sDirG = sDirG
        this.sSteer = sSteer
        this.lam = lam
        engage = e
        guardGain = gG
        inEnv = env
        blockSumM2 = sumM2
        blockSumS2 = sumS2
        blockSumOut = sumOut
        blockPoisoned = poisoned
    }

    private fun renderSpeakers(buf: FloatArray, n: Int, t: Targets, engageTarget: Float) {
        val a120 = a120
        val a2500 = a2500
        val aLo = aLo
        val aHi = aHi
        val aP = aParam
        val aI = aIntensity
        val aSt = aSteer
        val aLam = if (lamFastSamples > 0) aLamFast else aLamSlow
        val aG = aGuard
        val decay = envDecay
        val up = engageUp
        val down = engageDown
        val ringS = ringS
        val ringX = ringX
        val dA = dA
        val dx = dx

        val tInt = t.intensity
        val tG = t.xtcG
        val tSig = t.sigmaSpk
        val tA = t.aSpk
        val tSteer = 1f - 0.5f * t.vocalFocus * rhoHat
        val tLam = lamTarget

        var p = pos
        var hpM = hpM
        var hpS = hpS
        var hpSide2 = hpSide2
        var shelfRear = shelfRear
        var xtcHp1 = xtcHp1
        var xtcHp2 = xtcHp2
        var xtcLp = xtcLp
        var sInt = sIntensity
        var sG = sXtcG
        var sSig = sSigmaSpk
        var sA = sASpk
        var sSteer = sSteer
        var lam = lam
        var e = engage
        var gG = guardGain
        var env = inEnv
        var sumM2 = 0f
        var sumS2 = 0f
        var sumOut = 0f
        var poisoned = false

        for (f in 0 until n) {
            val i = f shl 1
            val xL = buf[i]
            val xR = buf[i + 1]

            sInt += aI * (tInt - sInt)
            sG += aP * (tG - sG)
            sSig += aP * (tSig - sSig)
            sA += aP * (tA - sA)
            sSteer += aSt * (tSteer - sSteer)
            lam += aLam * (tLam - lam)
            e = if (e < engageTarget) min(engageTarget, e + up) else max(engageTarget, e - down)

            val m = 0.5f * (xL + xR)
            val s = 0.5f * (xL - xR)
            hpM += a120 * (m - hpM)
            val mh = m - hpM
            hpS += a120 * (s - hpS)
            val sh = s - hpS
            sumM2 += mh * mh
            sumS2 += sh * sh

            // Side bass is centred (second high-pass), then rear ambience is mixed in.
            hpSide2 += a120 * (sh - hpSide2)
            val sb = sh - hpSide2
            shelfRear += a2500 * (sb - shelfRear)
            ringS[p and MASK_S] = shelfRear + K_REAR * (sb - shelfRear)
            val amb = ringS[(p - dA) and MASK_S]
            val sIn = sA * sb + sSig * amb

            // Side-only recursive crosstalk canceller, band-limited inside the loop.
            val v = readFrac(ringX, p, dx, MASK_X)
            xtcHp1 += aLo * (v - xtcHp1)
            val h1 = v - xtcHp1
            xtcHp2 += aLo * (h1 - xtcHp2)
            val h2 = h1 - xtcHp2
            xtcLp += aHi * (h2 - xtcLp)
            val fb = sG * sSteer * xtcLp
            var y = sIn + fb
            if (y > 8f) y = 8f else if (y < -8f) y = -8f
            if (abs(y) < 1e-18f) y = 0f
            ringX[p and MASK_X] = y
            val sx = sIn + (1f + XTC_FEED_FORWARD) * fb

            val wl = m + sx
            val wr = m - sx
            sumOut += mh * mh + sx * sx

            val ramp = e * e * (3f - 2f * e)
            val b = sInt * ramp
            var oL = xL + b * (lam * wl - xL)
            var oR = xR + b * (lam * wr - xR)

            val inPeak = max(abs(xL), abs(xR))
            env = min(ENV_CAP, max(inPeak, env * decay))
            val threshold = max(env, min(GUARD_CEILING, max(0.25f, 1.19f * env)))
            gG += aG * (1f - gG)
            val outPeak = max(abs(oL), abs(oR))
            if (outPeak * gG > threshold) gG = threshold / outPeak
            oL *= gG
            oR *= gG
            if (!(oL + oR).isFinite()) {
                oL = xL
                oR = xR
                poisoned = true
            }
            buf[i] = oL
            buf[i + 1] = oR
            p = (p + 1) and MASK_E
        }

        pos = p
        this.hpM = hpM
        this.hpS = hpS
        this.hpSide2 = hpSide2
        this.shelfRear = shelfRear
        this.xtcHp1 = xtcHp1
        this.xtcHp2 = xtcHp2
        this.xtcLp = xtcLp
        sIntensity = sInt
        sXtcG = sG
        sSigmaSpk = sSig
        sASpk = sA
        this.sSteer = sSteer
        this.lam = lam
        engage = e
        guardGain = gG
        inEnv = env
        blockSumM2 = sumM2
        blockSumS2 = sumS2
        blockSumOut = sumOut
        blockPoisoned = poisoned
    }

    // ---- Block bookkeeping -----------------------------------------------------------------

    private fun finishBlock(n: Int) {
        val denom = blockSumM2 + blockSumS2
        // Absurd input (finite but far past full scale) overflows a block's energy or leaves huge
        // residue in the filters. Such a block must never reach the slow trackers: they would take
        // many seconds to forget it. Flag it so the caller resets the state instead.
        val energyFinite = denom.isFinite() && blockSumOut.isFinite() &&
            denom <= n * ABSURD_MEAN_SQUARE && blockSumOut <= n * ABSURD_MEAN_SQUARE
        if (!energyFinite) blockPoisoned = true
        if (energyFinite && denom >= n * 1e-9f) {
            val rhoInstant = (blockSumM2 - blockSumS2) / (denom + 1e-12f)
            rhoS += blockAlpha(n, 0.25f) * (rhoInstant - rhoS)
        }
        rhoHat = ((rhoS - 0.25f) / 0.65f).coerceIn(0f, 1f)

        if (energyFinite) {
            val beta = blockAlpha(n, 0.4f)
            pIn += beta * (denom / n - pIn)
            pOut += beta * (blockSumOut / n - pOut)
        }
        if (pIn > 1e-7f && pOut > 1e-10f) {
            lamTarget = sqrt(pIn / pOut).coerceIn(LAMBDA_MIN, LAMBDA_MAX)
        }
        if (lamFastSamples > 0) lamFastSamples = (lamFastSamples - n).coerceAtLeast(0)
        loudnessTrimDb = (20.0 * log10(lam.coerceAtLeast(1e-6f).toDouble())).toFloat()

        hpM = flushDenormal(hpM)
        hpS = flushDenormal(hpS)
        shelfRear = flushDenormal(shelfRear)
        ipsiL = flushDenormal(ipsiL)
        ipsiR = flushDenormal(ipsiR)
        contraL = flushDenormal(contraL)
        contraR = flushDenormal(contraR)
        dampL = flushDenormal(dampL)
        dampR = flushDenormal(dampR)
        hpWL = flushDenormal(hpWL)
        hpWR = flushDenormal(hpWR)
        hpSide2 = flushDenormal(hpSide2)
        hpSo = flushDenormal(hpSo)
        hpSo2 = flushDenormal(hpSo2)
        hpMd = flushDenormal(hpMd)
        xtcHp1 = flushDenormal(xtcHp1)
        xtcHp2 = flushDenormal(xtcHp2)
        xtcLp = flushDenormal(xtcLp)
        inEnv = flushDenormal(inEnv)
        pIn = flushDenormal(pIn)
        pOut = flushDenormal(pOut)
    }

    private fun syncWant() {
        val v = version.get()
        if (v != appliedVersion) {
            appliedVersion = v
            want = pending
        }
    }

    private fun recomputeRate(rate: Int) {
        appliedRateHz = rate
        val rateF = rate.toFloat()
        sr = rateF
        a120 = DspMath.onePoleLowPassAlpha(120f, rateF)
        a1600 = DspMath.onePoleLowPassAlpha(1600f, rateF)
        a2500 = DspMath.onePoleLowPassAlpha(2500f, rateF)
        a300 = DspMath.onePoleLowPassAlpha(300f, rateF)
        d1 = msToSamples(12.0f)
        d2 = msToSamples(15.7f)
        dA = msToSamples(9.5f)
        dW = msToSamples(9.0f)
        tauS = REAR_ITD_SEC * rateF
        aParam = DspMath.onePoleAlpha(0.060f, rateF)
        aIntensity = DspMath.onePoleAlpha(0.040f, rateF)
        aRoom = DspMath.onePoleAlpha(0.080f, rateF)
        aSteer = DspMath.onePoleAlpha(0.120f, rateF)
        aLamSlow = DspMath.onePoleAlpha(1.5f, rateF)
        aLamFast = DspMath.onePoleAlpha(0.3f, rateF)
        aGuard = DspMath.onePoleAlpha(0.080f, rateF)
        envDecay = exp(-1.0 / (0.25 * rate)).toFloat()
        engageUp = 1f / (0.060f * rateF)
        engageDown = 1f / (0.025f * rateF)
        computeStructureConstants()
        // The ITD smoother runs in samples, so it must follow the new rate at once.
        sItd = want.itdFrontSec * rateF
        if (rate <= HeadphoneHrtf.MAX_RATE_HZ) hrtf.configure(rate)
    }

    private fun computeStructureConstants() {
        if (appliedRateHz <= 0) return
        val room = activeRoom
        aDamp = DspMath.onePoleLowPassAlpha(room.dampingHz, sr)
        val scale = room.timeScale
        tL1 = msToSamples(3.1f * scale)
        tL2 = msToSamples(5.3f * scale)
        tL3 = msToSamples(8.9f * scale)
        tL4 = msToSamples(13.7f * scale)
        oL1 = msToSamples(4.4f * scale)
        oL2 = msToSamples(11.2f * scale)
        tR1 = msToSamples(3.7f * scale)
        tR2 = msToSamples(6.1f * scale)
        tR3 = msToSamples(9.8f * scale)
        tR4 = msToSamples(12.9f * scale)
        oR1 = msToSamples(4.9f * scale)
        oR2 = msToSamples(10.3f * scale)
        val span = activeSpan
        aLo = DspMath.onePoleLowPassAlpha(span.lowCutHz, sr)
        aHi = DspMath.onePoleLowPassAlpha(span.highCutHz, sr)
        val loopDelaySec = span.crosstalkDelayUs * 1e-6f - 1f / (2f * PI.toFloat() * span.highCutHz)
        dx = (loopDelaySec * sr).coerceAtLeast(1f)
    }

    private fun applyStructure(t: Targets, resetLoudness: Boolean) {
        activeSpeakers = t.speakers
        activeSpan = t.span
        activeRoom = t.roomSize
        computeStructureConstants()
        zeroRingsAndFilters()
        if (resetLoudness) {
            lam = 1f
            lamTarget = 1f
            pIn = 0f
            pOut = 0f
            lamFastSamples = if (appliedRateHz > 0) appliedRateHz else 48_000
        }
    }

    private fun snapSmoothers(t: Targets) {
        sIntensity = t.intensity
        sGI = t.gI
        sGX = t.gX
        sKI = t.kI
        sItd = t.itdFrontSec * sr
        sAF = t.aF
        sSigma = t.sigmaHp
        sErG = t.erG
        sDirG = t.dirG
        sXtcG = t.xtcG
        sSigmaSpk = t.sigmaSpk
        sASpk = t.aSpk
        sSteer = if (t.speakers) 1f - 0.5f * t.vocalFocus * rhoHat else t.vocalFocus * rhoHat
        sWideG = t.wideG
        sPsG = t.psG
        sWidth = t.width
    }

    private fun zeroRingsAndFilters() {
        ringFL.fill(0f)
        ringFR.fill(0f)
        ringS.fill(0f)
        ringEL.fill(0f)
        ringER.fill(0f)
        ringX.fill(0f)
        ringW.fill(0f)
        hrtf.reset()
        hpM = 0f
        hpS = 0f
        shelfRear = 0f
        ipsiL = 0f
        ipsiR = 0f
        contraL = 0f
        contraR = 0f
        dampL = 0f
        dampR = 0f
        hpWL = 0f
        hpWR = 0f
        hpSide2 = 0f
        hpSo = 0f
        hpSo2 = 0f
        hpMd = 0f
        xtcHp1 = 0f
        xtcHp2 = 0f
        xtcLp = 0f
    }

    private fun blockAlpha(n: Int, tauSec: Float): Float =
        (1.0 - exp(-n / (tauSec.toDouble() * sr))).toFloat()

    private fun msToSamples(ms: Float): Int = max(1, (ms * sr / 1000f).roundToInt())

    /** Immutable targets built on the writer thread; the audio thread only reads them. */
    private class Targets(
        val enabled: Boolean,
        val speakers: Boolean,
        val span: Surround3DSpeakerSpan,
        val roomSize: Surround3DRoomSize,
        val intensity: Float,
        val vocalFocus: Float,
        val aF: Float,
        val sigmaHp: Float,
        val gI: Float,
        val gX: Float,
        val kI: Float,
        val itdFrontSec: Float,
        val erG: Float,
        val dirG: Float,
        val xtcG: Float,
        val sigmaSpk: Float,
        val aSpk: Float,
        val wideG: Float,
        val psG: Float,
        val width: Float
    ) {
        companion object {
            val DISABLED: Targets = derive(Surround3DConfig(), Surround3DOutputMode.HEADPHONES)

            fun derive(c: Surround3DConfig, resolved: Surround3DOutputMode): Targets {
                val sigma = 0.80f * c.surround
                val gX = 0.12f + 0.10f * c.width
                val gI = 1f - gX
                val sigmaSpk = 0.60f * c.surround
                return Targets(
                    enabled = c.isActive,
                    speakers = resolved == Surround3DOutputMode.SPEAKERS,
                    span = c.speakerSpan,
                    roomSize = c.roomSize,
                    intensity = c.intensity,
                    vocalFocus = c.vocalFocus,
                    aF = sqrt((1f - sigma * sigma).coerceAtLeast(0f)),
                    sigmaHp = sigma,
                    gI = gI,
                    gX = gX,
                    kI = (1f - gX * K_X) / gI,
                    itdFrontSec = woodworthItdSec(22f + 18f * c.width),
                    erG = 0.50f * c.room * c.roomSize.reflectionGain,
                    dirG = 1f - 0.25f * c.room,
                    xtcG = c.speakerSpan.maxLoopGain * c.width,
                    sigmaSpk = sigmaSpk,
                    aSpk = sqrt((1f - sigmaSpk * sigmaSpk).coerceAtLeast(0f)),
                    wideG = WIDEN_BASE + WIDEN_SPAN * c.width,
                    psG = PSEUDO_STEREO_MAX * c.surround,
                    width = c.width
                )
            }
        }
    }

    companion object {
        const val MIN_RATE_HZ = 8_000
        const val MAX_RATE_HZ = 384_000

        const val REST_NONE = 0
        const val REST_MONO_SOURCE = 1
        const val REST_MULTICHANNEL_SOURCE = 2
        const val REST_UNSUPPORTED_RATE = 3

        private const val RING_F = 512
        private const val RING_S = 8192
        private const val RING_E = 16384
        private const val RING_X = 256
        private const val MASK_F = RING_F - 1
        private const val MASK_S = RING_S - 1
        private const val MASK_E = RING_E - 1
        private const val MASK_X = RING_X - 1

        private const val K_X = 0.316f
        private const val K_REAR = 0.50f
        private const val G_IS = 0.72f
        private const val G_XS = 0.48f
        private const val REAR_ITD_SEC = 0.000551f
        private const val XTC_FEED_FORWARD = 0.5f

        // Headphone widener: the side signal above 300 Hz is boosted by 1 + (BASE + SPAN * width),
        // and a delayed, high-passed copy of the mid is fed into the side (pseudo stereo), scaled
        // by PSEUDO_STEREO_MAX * surround. The mid is never touched, so mono playback is unchanged.
        private const val WIDEN_BASE = 0.40f
        private const val WIDEN_SPAN = 1.10f
        private const val PSEUDO_STEREO_MAX = 0.42f

        // The head-related render already carries the interaural level and time differences, so the
        // widener adds only a share of its side boost on top of it.
        private const val HRTF_WIDEN_SCALE = 0.6f
        private const val GUARD_CEILING = 0.989f

        // Caps the guard's input envelope (+18 dBFS) so one absurd sample cannot switch the
        // guard off for many seconds while the envelope decays.
        private const val ENV_CAP = 8f

        // A block whose mean square passes this (RMS 100, +40 dBFS) is treated as corrupt.
        private const val ABSURD_MEAN_SQUARE = 1e4f
        private const val LAMBDA_MIN = 0.631f
        private const val LAMBDA_MAX = 1.413f
        private const val HEAD_RADIUS_M = 0.0875
        private const val SPEED_OF_SOUND = 343.0

        /** Woodworth ITD. Angles past 90 degrees mirror to the front, as the model requires. */
        internal fun woodworthItdSec(azimuthDeg: Float): Float {
            var theta = Math.toRadians(azimuthDeg.toDouble().coerceIn(0.0, 180.0))
            if (theta > PI / 2) theta = PI - theta
            return (HEAD_RADIUS_M / SPEED_OF_SOUND * (theta + sin(theta))).toFloat()
        }

        private fun flushDenormal(x: Float): Float = if (abs(x) < 1e-15f) 0f else x

        /** Linear-interpolated read [delay] samples behind write position [p]. */
        private fun readFrac(ring: FloatArray, p: Int, delay: Float, mask: Int): Float {
            val whole = delay.toInt()
            val frac = delay - whole
            val a = ring[(p - whole) and mask]
            val b = ring[(p - whole - 1) and mask]
            return a + frac * (b - a)
        }
    }
}
