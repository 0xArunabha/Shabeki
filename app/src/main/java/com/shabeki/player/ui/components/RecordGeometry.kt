package com.shabeki.player.ui.components

import com.shabeki.player.data.source.PlayMark
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.atan2
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/*
 * The month's record, as shapes. One groove winds a full turn for every day, from the 1st at the rim
 * to the last day at the label, so the angle is the hour. On the listening side the groove stands up
 * out of the vinyl wherever music was playing; on the reading side every minute with a book is a
 * spine on that day's shelf.
 *
 * It is a scene in three dimensions, flattened here into one list of triangles ordered from back to
 * front, which the canvas then draws in a single call. That is what lets the whole landscape turn
 * under a finger: a frame is some thousands of small sums, not hundreds of paths.
 *
 * Lengths are in record radii. x runs right, y away from the viewer, z up; the angle 0 faces the
 * viewer and grows clockwise, the way time goes round.
 */

internal const val RECORD_RIM = 0.945f
internal const val RECORD_RUNOUT = 0.35f
internal const val RECORD_LABEL = 0.295f

/** The hour that faces the viewer: evenings are when most records are played. */
internal const val RECORD_FRONT_HOUR = 21f

/** How far the loudest passage rises, and how far a picked day is lifted out of the record. */
internal const val RECORD_PEAK = 0.2f
internal const val RECORD_PICK_LIFT = 0.19f

internal const val RECORD_ELEVATION = 0.663f
internal const val RECORD_DISTANCE = 3f

private const val TAU = (2.0 * PI).toFloat()
private const val SILENCE = 0.004f

private const val VERTS_PER_SAMPLE = 6
private const val VERTS_PER_SPINE = 22
internal const val MAX_SAMPLES = 10_800
internal const val MAX_SPINES = 1_400
internal const val MAX_VERTICES = 65_535
internal const val MAX_INDICES = 262_000

/** The groove's radius at a point [day] days into a month of [turns] days. */
internal fun grooveRadius(day: Float, turns: Int): Float =
    RECORD_RIM - day / turns * (RECORD_RIM - RECORD_RUNOUT)

/**
 * Where the arm turns, and how long it is from there to its needle. The record is wider than a phone, and
 * the arm's whole head has to be seen on its first grooves too.
 */
internal const val ARM_PIVOT_X = 1.38f
internal const val ARM_PIVOT_Y = 0.46f
internal const val ARM_LENGTH = 1.42f

/** Which way from the middle of the record the needle lies once the arm has put it down on a groove of [radius]. */
internal fun armAngle(radius: Float): Float {
    val reach = hypot(ARM_PIVOT_X, ARM_PIVOT_Y)
    val spread = (radius * radius + reach * reach - ARM_LENGTH * ARM_LENGTH) / (2f * radius * reach)
    return atan2(ARM_PIVOT_Y, ARM_PIVOT_X) - acos(spread.coerceIn(-1f, 1f))
}

/** The same, measured the way the hours are. */
private fun needleAngle(day: Float, turns: Int): Float {
    val angle = armAngle(grooveRadius(day, turns))
    return atan2(-cos(angle), -sin(angle))
}

/** How far the record has to be turned for the groove at [day] days into the month to lie under the needle. */
internal fun turnUnder(day: Float, turns: Int): Float =
    needleAngle(day, turns) - (day - floor(day) - RECORD_FRONT_HOUR / 24f) * TAU

/** The hour under a needle that stands on turn [day] of a record turned by [turn], as a fraction of a day. */
internal fun hourUnder(day: Float, turns: Int, turn: Float): Float {
    val hour = (needleAngle(day, turns) - turn) / TAU + RECORD_FRONT_HOUR / 24f
    return hour - floor(hour)
}

/** The groove, sampled finely where there is music and sparsely where there is none. */
internal class Groove(
    val turns: Int,
    val perTurn: Int,
    val slot: IntArray,
    val day: FloatArray,
    val radius: FloatArray,
    val sin: FloatArray,
    val cos: FloatArray,
    /** How high the groove stands, 0 (silence) to about 1.1. */
    val peak: FloatArray,
    private val sound: FloatArray
) {
    val size: Int get() = day.size

    /** How high the groove stands at any point, [along] days into the month. */
    fun peakAt(along: Float): Float {
        val found = day.binarySearch(along)
        if (found >= 0) return peak[found]
        val after = -found - 1
        if (after <= 0 || after >= size) return 0f
        val part = (along - day[after - 1]) / (day[after] - day[after - 1])
        return peak[after - 1] + (peak[after] - peak[after - 1]) * part
    }

    /** How much of the sound at each sample is by [artist], 0..1. */
    fun shareOf(marks: List<PlayMark>, artist: String): FloatArray {
        val theirs = soundAlongGroove(turns, marks.filter { it.artist == artist }, perTurn)
        return FloatArray(size) { i ->
            val all = sound[slot[i]]
            if (all <= SILENCE) 0f else (theirs[slot[i]] / all).coerceIn(0f, 1f)
        }
    }
}

/** Cuts the plays of a month into a groove of [turns] turns. */
internal fun cutGroove(turns: Int, marks: List<PlayMark>, maxSamples: Int = MAX_SAMPLES): Groove {
    var perTurn = 480
    while (true) {
        val sound = soundAlongGroove(turns, marks, perTurn)
        val stride = perTurn / 120
        val slots = IntArray(sound.size)
        var kept = 0
        for (k in sound.indices) {
            val near = sound[k] > SILENCE ||
                (k > 0 && sound[k - 1] > SILENCE) ||
                (k < sound.size - 1 && sound[k + 1] > SILENCE)
            if (near || k % stride == 0 || k == sound.size - 1) slots[kept++] = k
        }
        if (kept <= maxSamples || perTurn <= 240) return sampleGroove(turns, perTurn, slots.copyOf(kept), sound)
        // A month of nearly unbroken music: a little coarser, and still smooth.
        perTurn -= 120
    }
}

private fun sampleGroove(turns: Int, perTurn: Int, slots: IntArray, sound: FloatArray): Groove {
    val n = slots.size
    val day = FloatArray(n) { slots[it].toFloat() / perTurn }
    val radius = FloatArray(n) { grooveRadius(day[it], turns) }
    val sines = FloatArray(n)
    val cosines = FloatArray(n)
    for (i in 0 until n) {
        val angle = ((slots[i] % perTurn).toFloat() / perTurn - RECORD_FRONT_HOUR / 24f) * TAU
        sines[i] = sin(angle)
        cosines[i] = cos(angle)
    }
    val peak = FloatArray(n) { i ->
        val s = sound[slots[i]]
        if (s <= SILENCE) 0f else min(1.1f, s * 1.05f).pow(0.8f)
    }
    return Groove(turns, perTurn, slots, day, radius, sines, cosines, peak, sound)
}

/**
 * How much music there is around each point of the groove: every play, softened by a few minutes on
 * either side, so one song leaves a small bump and an evening of them a ridge.
 */
private fun soundAlongGroove(turns: Int, marks: List<PlayMark>, perTurn: Int): FloatArray {
    val total = turns * perTurn
    val sound = FloatArray(total + 1)
    val soft = SOFTEN_MINUTES / 1440f * perTurn
    for (mark in marks) {
        val from = mark.start * perTurn
        val to = (mark.start + mark.length) * perTurn
        val loudness = 0.62f + 0.38f * hash01(mark.seed)
        val first = max(0, floor(from - 3.8f * soft).toInt())
        val last = min(total, ceil(to + 3.8f * soft).toInt())
        for (k in first..last) {
            sound[k] += loudness * (step((k - from) / soft) - step((k - to) / soft))
        }
    }
    return sound
}

private const val SOFTEN_MINUTES = 7.5f

/** A soft step from 0 to 1 around zero (the logistic stand-in for a Gaussian's). */
private fun step(x: Float): Float = 1f / (1f + exp(-1.702f * x))

internal fun hash01(seed: Int): Float {
    var h = seed * -1640531527
    h = h xor (h ushr 15)
    h *= -2048144789
    h = h xor (h ushr 13)
    return (h ushr 8) / 16_777_216f
}

/** The reading side: each day's minutes as a row of spines standing along that day's turn. */
internal class Shelves(
    val turns: Int,
    val minutesPerSpine: Int,
    /** The spines of day d are [firstOfDay][d] until [firstOfDay][d + 1]. */
    val firstOfDay: IntArray,
    val startSin: FloatArray,
    val startCos: FloatArray,
    val endSin: FloatArray,
    val endCos: FloatArray,
    val radius: FloatArray,
    val height: FloatArray,
    val cloth: IntArray,
    val gilt: BooleanArray,
    /** When the spine comes up as the record is played in, in days. */
    val order: FloatArray
) {
    val size: Int get() = radius.size
}

private val ClothColors = intArrayOf(
    0x2C5748, 0x5E2D29, 0x74582F, 0x2A3E55, 0xA79C82, 0x3C4E3B, 0x24473B, 0x4B2F3C
)
private const val BrassCloth = 0xD8B57B

/**
 * @param minutes minutes read on each day
 * @param finished how many books were finished on each day; each adds a brass spine
 */
internal fun fillShelves(minutes: IntArray, finished: IntArray): Shelves {
    val turns = minutes.size
    val total = minutes.sum()
    val brass = finished.sum()
    val perSpine = max(1, ceil(total / (MAX_SPINES - brass - turns).coerceAtLeast(1).toFloat()).toInt())
    val perDay = IntArray(turns) { d ->
        if (minutes[d] <= 0) 0 else max(1, (minutes[d] / perSpine.toFloat()).roundToInt())
    }
    val longest = (0 until turns).maxOfOrNull { perDay[it] + finished[it] } ?: 0
    // A full turn holds two hours, or the longest day if that ran on for longer.
    val perTurn = max(ceil(120f / perSpine).toInt(), longest + 4)
    val count = (0 until turns).sumOf { perDay[it] + finished[it] }

    val first = IntArray(turns + 1)
    val startSin = FloatArray(count)
    val startCos = FloatArray(count)
    val endSin = FloatArray(count)
    val endCos = FloatArray(count)
    val radius = FloatArray(count)
    val height = FloatArray(count)
    val cloth = IntArray(count)
    val gilt = BooleanArray(count)
    val order = FloatArray(count)
    val from = -62f / 360f * TAU
    var j = 0
    for (d in 0 until turns) {
        first[d] = j
        val here = perDay[d] + finished[d]
        for (b in 0 until here) {
            val a0 = from + b * TAU / perTurn
            val a1 = a0 + 0.88f * TAU / perTurn
            val chance = hash01(d * 131 + b * 7 + 11)
            val isBrass = b >= perDay[d]
            startSin[j] = sin(a0)
            startCos[j] = cos(a0)
            endSin[j] = sin(a1)
            endCos[j] = cos(a1)
            radius[j] = grooveRadius(d + 0.5f, turns)
            height[j] = if (isBrass) 0.185f else 0.1f + 0.05f * chance
            cloth[j] = if (isBrass) {
                BrassCloth
            } else {
                shadeRgb(ClothColors[(hash01(d * 17 + b * 3 + 5) * ClothColors.size).toInt()], 0.86f + 0.28f * chance)
            }
            gilt[j] = !isBrass && hash01(d * 41 + b * 13 + 3) < 0.42f
            order[j] = d + b * 0.02f
            j++
        }
    }
    first[turns] = j
    return Shelves(turns, perSpine, first, startSin, startCos, endSin, endCos, radius, height, cloth, gilt, order)
}

internal fun shadeRgb(rgb: Int, by: Float): Int {
    val r = (((rgb shr 16) and 0xFF) * by).toInt().coerceIn(0, 255)
    val g = (((rgb shr 8) and 0xFF) * by).toInt().coerceIn(0, 255)
    val b = ((rgb and 0xFF) * by).toInt().coerceIn(0, 255)
    return (r shl 16) or (g shl 8) or b
}

internal fun mixRgb(from: Int, to: Int, by: Float): Int {
    val t = by.coerceIn(0f, 1f)
    val r = ((from shr 16) and 0xFF) + (((to shr 16) and 0xFF) - ((from shr 16) and 0xFF)) * t
    val g = ((from shr 8) and 0xFF) + (((to shr 8) and 0xFF) - ((from shr 8) and 0xFF)) * t
    val b = (from and 0xFF) + ((to and 0xFF) - (from and 0xFF)) * t
    return (r.toInt() shl 16) or (g.toInt() shl 8) or b.toInt()
}

private fun argb(alpha: Float, rgb: Int): Int =
    ((alpha * 255f).toInt().coerceIn(0, 255) shl 24) or (rgb and 0xFFFFFF)

/** Where the record is seen from, and where it is held. */
internal class RecordView {
    var centerX = 0f
    var centerY = 0f

    /** The record's radius on screen, in pixels, at the spindle's distance. */
    var radius = 1f
    var distance = RECORD_DISTANCE

    // Worked out once for each view instead of for each of the thousands of points in it.
    private var sinSeen = sin(RECORD_ELEVATION)
    private var cosSeen = cos(RECORD_ELEVATION)
    private var sinTipped = sinSeen
    private var cosTipped = cosSeen

    /** How high above the record the eye is: 0 is level with it, a quarter turn right above it. */
    var elevation = RECORD_ELEVATION
        set(value) {
            field = value
            sinSeen = sin(value)
            cosSeen = cos(value)
            aim()
        }

    /** The record's turn on its spindle. */
    var turn = 0f

    /** How far it is tipped over its left-right axis, as when it is turned to its other side. */
    var roll = 0f
        set(value) {
            field = value
            aim()
        }

    private fun aim() {
        sinTipped = sin(elevation + roll)
        cosTipped = cos(elevation + roll)
    }

    /** Off the spindle: sideways, and up. */
    var shiftX = 0f
    var raise = 0f

    /** The last projected point, and how much closer than the spindle it is. */
    var x = 0f
        private set
    var y = 0f
        private set
    var scale = 0f
        private set

    /** Projects a point of the record, after its turn: [px] and [py] are where it has turned to. */
    fun project(px: Float, py: Float, pz: Float) {
        place(px + shiftX, py * cosTipped - pz * sinTipped, py * sinTipped + pz * cosTipped, raise)
    }

    /** Projects a point of the deck, which neither turns nor is lifted. */
    fun projectDeck(px: Float, py: Float, pz: Float) {
        place(px, py * cosSeen - pz * sinSeen, py * sinSeen + pz * cosSeen, 0f)
    }

    private fun place(px: Float, depth: Float, up: Float, lifted: Float) {
        val away = depth - lifted * sinSeen
        val high = up + lifted * cosSeen
        scale = distance / (distance + away)
        x = centerX + px * radius * scale
        y = centerY - high * radius * scale
    }

    /**
     * What lies under a point of the screen on a record at rest: its distance from the spindle and the
     * hour there, as a fraction of a day.
     */
    fun touch(screenX: Float, screenY: Float): TouchedGroove? {
        val across = (screenX - centerX) / radius
        val high = (centerY - screenY) / radius
        val toward = sinSeen * distance - high * cosSeen
        if (toward <= 0.05f) return null
        val py = high * distance / toward
        val px = across * (distance + py * cosSeen) / distance
        val angle = kotlin.math.atan2(-px, -py) - turn
        val fraction = angle / TAU + RECORD_FRONT_HOUR / 24f
        return TouchedGroove(hypot(px, py), fraction - floor(fraction))
    }
}

internal class TouchedGroove(val radius: Float, val dayFraction: Float) {
    /** The day whose turn passes here, or null beside the grooves. */
    fun dayOf(turns: Int): Int? {
        if (radius !in (RECORD_RUNOUT - 0.02f)..(RECORD_RIM + 0.03f)) return null
        val along = (RECORD_RIM - radius) / (RECORD_RIM - RECORD_RUNOUT) * turns
        return (along - dayFraction).roundToInt().coerceIn(0, turns - 1)
    }
}

/** The colours one side of the record is lit in. */
internal class RecordTones(
    /** A groove with nothing on it. */
    val quiet: Int,
    low: Int,
    mid: Int,
    high: Int,
    val vinyl: Int,
    val lamp: Int,
    val platter: Int,
    val platterSide: Int
) {
    val ramp = IntArray(RAMP) { i ->
        val t = i / (RAMP - 1f)
        if (t < 0.55f) mixRgb(low, mid, t / 0.55f) else mixRgb(mid, high, (t - 0.55f) / 0.45f)
    }

    fun toned(t: Float): Int = ramp[(t * (RAMP - 1)).toInt().coerceIn(0, RAMP - 1)]

    private companion object {
        const val RAMP = 64
    }
}

internal val ListeningTones = RecordTones(
    quiet = 0xECE3D2, low = 0x965422, mid = 0xFFB058, high = 0xFFE8C4,
    vinyl = 0x0F0D0B, lamp = 0xFFB761, platter = 0x352C24, platterSide = 0x221C16
)

internal val ReadingTones = RecordTones(
    quiet = 0xE2EAE0, low = 0x225C4A, mid = 0x74C2A6, high = 0xE2F6EC,
    vinyl = 0x0B100D, lamp = 0x8FD9BD, platter = 0x24322B, platterSide = 0x16211C
)

/** How the record looks in one frame. */
internal class RecordLook {
    var density = 1f
    var tones = ListeningTones

    /** Where the lamp's reflection lies across the grooves. */
    var lampAngle = RECORD_LAMP_ANGLE

    /** How far the record has been played in, in days. */
    var front = Float.MAX_VALUE

    /** Lowers everything standing on the record, 1 (up) to 0 (flat). */
    var rise = 1f

    /** The day held up, and how far up it is, 0..1. Between two whole numbers it is on its way. */
    var pick = 0f
    var pickAmount = 0f

    /** How strongly one artist's plays are picked out, 0..1. */
    var shareAmount = 0f
}

internal const val RECORD_LAMP_ANGLE = 2.93f

/** How high something stands a while after the needle has passed it: up, a little over, and back. */
internal fun settleAfter(days: Float): Float = when {
    days <= 0f -> 0f
    days >= SETTLE_DAYS -> 1f
    else -> {
        val at = days / SETTLE_DAYS * (SettleCurve.size - 1)
        val i = at.toInt().coerceAtMost(SettleCurve.size - 2)
        SettleCurve[i] + (SettleCurve[i + 1] - SettleCurve[i]) * (at - i)
    }
}

private const val SETTLE_DAYS = 3f
private val SettleCurve = FloatArray(97) { i ->
    val x = i / 96f * SETTLE_DAYS
    if (i == 96) 1f else 1f - exp(-2.6f * x) * cos(3.4f * x)
}

/** The triangles of one side of the record, back to front. */
internal class RecordMesh {
    val xy = FloatArray(MAX_VERTICES * 2)
    val argb = IntArray(MAX_VERTICES)
    val index = ShortArray(MAX_INDICES)
    var vertexCount = 0
        private set
    var indexCount = 0
        private set

    private val topX = FloatArray(MAX_SAMPLES)
    private val topY = FloatArray(MAX_SAMPLES)
    private val footX = FloatArray(MAX_SAMPLES)
    private val footY = FloatArray(MAX_SAMPLES)
    private val halfWidth = FloatArray(MAX_SAMPLES)
    private val color = IntArray(MAX_SAMPLES)
    private val stands = BooleanArray(MAX_SAMPLES)
    private val held = BooleanArray(MAX_SAMPLES)
    private val quarter = ByteArray(MAX_SAMPLES)
    private val runStart = IntArray(MAX_RUNS)
    private val runEnd = IntArray(MAX_RUNS)
    private val runQuarter = ByteArray(MAX_RUNS)
    private var runs = 0
    private var samples = 0
    private var firstSpine = 0
    private val spineQuarter = ByteArray(MAX_SPINES)

    private fun reset() {
        vertexCount = 0
        indexCount = 0
    }

    /** The listening side. [share] picks out one artist's plays, see [Groove.shareOf]. */
    fun listening(groove: Groove, view: RecordView, look: RecordLook, share: FloatArray? = null) {
        reset()
        placeGroove(groove, view, look, share, flat = false)
        // Behind the label from the rim inwards, then in front of it from the label out.
        for (r in 0 until runs) if (isBack(runQuarter[r])) emitRun(r, onlyHeld = null)
        for (r in runs - 1 downTo 0) if (!isBack(runQuarter[r])) emitRun(r, onlyHeld = null)
    }

    /** The reading side: [blank] is a groove with nothing cut into it, for the vinyl under the shelves. */
    fun reading(blank: Groove, shelves: Shelves, view: RecordView, look: RecordLook) {
        reset()
        placeGroove(blank, view, look, share = null, flat = true)
        for (r in 0 until runs) emitRun(r, onlyHeld = false)
        val firstVertex = vertexCount
        firstSpine = firstVertex
        placeSpines(shelves, view, look)
        val heldDay = if (look.pickAmount > 0.01f) look.pick.roundToInt().coerceIn(0, shelves.turns - 1) else -1
        for (d in 0 until shelves.turns) emitShelf(shelves, d, firstVertex, back = true)
        if (heldDay >= 0) for (r in 0 until runs) if (isBack(runQuarter[r])) emitRun(r, onlyHeld = true)
        for (d in shelves.turns - 1 downTo 0) {
            if (d == heldDay) for (r in 0 until runs) if (!isBack(runQuarter[r])) emitRun(r, onlyHeld = true)
            emitShelf(shelves, d, firstVertex, back = false)
        }
    }

    /**
     * The day whose groove was last drawn under a point of the screen. A ridge standing there wins, the
     * one in front if several do; without one it is the nearest line within [reach] pixels.
     */
    fun grooveAt(groove: Groove, x: Float, y: Float, reach: Float): Int? {
        var ridge = -1
        var ridgeFoot = 0f
        var line = -1
        var nearest = reach * reach
        for (i in 0 until min(samples, groove.size)) {
            val dx = topX[i] - x
            if (abs(dx) > reach) continue
            if (stands[i] && abs(dx) < reach * 0.4f && y >= topY[i] - reach * 0.25f && y <= footY[i]) {
                if (ridge < 0 || footY[i] > ridgeFoot) {
                    ridge = i
                    ridgeFoot = footY[i]
                }
            }
            val dy = topY[i] - y
            val apart = dx * dx + dy * dy
            if (apart < nearest) {
                nearest = apart
                line = i
            }
        }
        val at = if (ridge >= 0) ridge else line
        return if (at < 0) null else min(groove.day[at].toInt(), groove.turns - 1)
    }

    /** The day whose shelf was last drawn under a point of the screen, the one in front if several are. */
    fun shelfAt(shelves: Shelves, x: Float, y: Float, reach: Float): Int? {
        var found: Int? = null
        var foot = 0f
        for (d in 0 until shelves.turns) {
            for (j in shelves.firstOfDay[d] until shelves.firstOfDay[d + 1]) {
                val v = (firstSpine + j * VERTS_PER_SPINE) * 2
                if (v + 7 >= vertexCount * 2) return found
                val left = min(xy[v], xy[v + 2]) - reach
                val right = max(xy[v], xy[v + 2]) + reach
                val bottom = max(xy[v + 1], xy[v + 3])
                val top = min(xy[v + 5], xy[v + 7]) - reach
                if (x in left..right && y in top..(bottom + reach) && (found == null || bottom > foot)) {
                    found = d
                    foot = bottom
                }
            }
        }
        return found
    }

    /** The lamp's reflection on the vinyl: two wedges that stay put while the record turns. */
    fun sheen(view: RecordView, look: RecordLook, strength: Float) {
        reset()
        for (i in 0..SHEEN_STEPS) {
            val angle = i.toFloat() / SHEEN_STEPS * TAU
            val shine = shineAt(cos(angle), sin(angle), cos(look.lampAngle), sin(look.lampAngle)) * strength
            view.project(-sin(angle) * 0.985f, -cos(angle) * 0.985f, 0f)
            vertex(view.x, view.y, argb(shine * 0.85f, LAMPLIGHT))
            view.project(-sin(angle) * 0.32f, -cos(angle) * 0.32f, 0f)
            vertex(view.x, view.y, argb(shine, LAMPLIGHT))
            if (i > 0) quad(2 * i - 2, 2 * i - 1, 2 * i + 1, 2 * i)
        }
    }

    private fun placeGroove(g: Groove, view: RecordView, look: RecordLook, share: FloatArray?, flat: Boolean) {
        val n = min(g.size, MAX_SAMPLES)
        samples = n
        val sinT = sin(view.turn)
        val cosT = cos(view.turn)
        val tipped = view.elevation + view.roll
        val sinE = sin(tipped)
        val cosE = cos(tipped)
        val raiseUp = view.raise * cos(view.elevation)
        val raiseNear = view.raise * sin(view.elevation)
        val distance = view.distance
        val size = view.radius
        val lampCos = cos(look.lampAngle)
        val lampSin = sin(look.lampAngle)
        val density = look.density
        val picked = look.pickAmount
        val pick = look.pick
        val shared = if (share == null) 0f else look.shareAmount
        val tones = look.tones
        runs = 0
        var lastQuarter: Byte = -1
        for (i in 0 until n) {
            val s = g.sin[i] * cosT + g.cos[i] * sinT
            val c = g.cos[i] * cosT - g.sin[i] * sinT
            val r = g.radius[i]
            val x = -s * r + view.shiftX
            val y = -c * r

            var on = 0f
            if (picked > 0f) {
                val off = max(max(pick - g.day[i], g.day[i] - pick - 1f), 0f) / 0.22f
                if (off < 2.6f) on = exp(-off * off) * picked
            }
            val since = look.front - g.day[i]
            val peak = if (flat) 0f else g.peak[i]
            val up = if (peak > 0f) settleAfter(since) * look.rise else 0f
            val z = peak * RECORD_PEAK * up * (1f + 0.25f * on)
            val lift = on * RECORD_PICK_LIFT

            val footDepth = y * cosE - lift * sinE - raiseNear
            val footScale = distance / (distance + footDepth)
            footX[i] = view.centerX + x * size * footScale
            footY[i] = view.centerY - (y * sinE + lift * cosE + raiseUp) * size * footScale
            val topScale: Float
            if (z > 0.0015f) {
                topScale = distance / (distance + footDepth - z * sinE)
                topX[i] = view.centerX + x * size * topScale
                topY[i] = view.centerY - (y * sinE + (lift + z) * cosE + raiseUp) * size * topScale
                stands[i] = true
            } else {
                topScale = footScale
                topX[i] = footX[i]
                topY[i] = footY[i]
                stands[i] = false
            }
            held[i] = on > 0.02f

            // A groove just cut is still hot from the needle.
            val spark = if (since > 0f && since < 2.6f) exp(-1.9f * since) else 0f
            val tone = min(1f, peak * min(1f, up) + if (peak > 0f) spark * 0.4f else 0f)
            var dim = 1f - 0.8f * (picked - on)
            if (shared > 0f) dim *= 1f - 0.82f * shared * (1f - share!![i])
            val shine = shineAt(c, s, lampCos, lampSin)
            val quietAlpha = min(1f, (0.085f + 0.3f * shine + 0.1f * spark) * (0.45f + 0.55f * dim) + 0.62f * on)
            if (tone < 0.012f) {
                color[i] = argb(quietAlpha, tones.quiet)
            } else {
                val loud = min(1f, tone / 0.07f)
                val alpha = quietAlpha + (min(1f, 0.45f + 1.1f * tone) * dim - quietAlpha) * loud
                color[i] = argb(alpha, if (loud >= 1f) tones.toned(tone) else mixRgb(tones.quiet, tones.toned(tone), loud))
            }
            halfWidth[i] = (0.36f + 0.29f * tone + 0.2f * on) * density * topScale

            val q: Byte = if (c > 0f) (if (s > 0f) 0 else 3) else (if (s > 0f) 1 else 2)
            quarter[i] = q
            if (q != lastQuarter && runs < MAX_RUNS) {
                if (runs > 0) runEnd[runs - 1] = i
                runStart[runs] = i
                runQuarter[runs] = q
                runs++
                lastQuarter = q
            }
        }
        if (runs > 0) runEnd[runs - 1] = n

        val low = argb(1f, tones.vinyl)
        val high = argb(1f, mixRgb(tones.vinyl, tones.toned(0.35f), 0.13f))
        for (i in 0 until n) {
            val before = max(0, i - 1)
            val after = min(n - 1, i + 1)
            val dx = topX[after] - topX[before]
            val dy = topY[after] - topY[before]
            val length = sqrt(dx * dx + dy * dy)
            val nx = if (length > 0.0001f) -dy / length else 0f
            val ny = if (length > 0.0001f) dx / length else 1f
            val solid = max(0.12f, halfWidth[i] - 0.4f)
            val soft = halfWidth[i] + 0.7f
            val clear = color[i] and 0xFFFFFF
            vertex(topX[i] + nx * soft, topY[i] + ny * soft, clear)
            vertex(topX[i] + nx * solid, topY[i] + ny * solid, color[i])
            vertex(topX[i] - nx * solid, topY[i] - ny * solid, color[i])
            vertex(topX[i] - nx * soft, topY[i] - ny * soft, clear)
            vertex(topX[i], topY[i], high)
            vertex(footX[i], footY[i], low)
        }
    }

    /**
     * One quarter of one turn, its far end first. The line follows a few steps behind the wall it crowns:
     * drawn together, each new piece of wall would bite into the line just before it where the ridge is
     * steep. For the same reason the line runs on a little into the quarters on either side.
     */
    private fun emitRun(run: Int, onlyHeld: Boolean?) {
        val start = runStart[run]
        val count = min(runEnd[run], samples - 1) - start
        if (count <= 0) return
        val q = runQuarter[run].toInt()
        val first = if (q == 0 || q == 1) start + count - 1 else start
        val step = if (q == 0 || q == 1) -1 else 1
        for (k in 0 until count + LINE_BEHIND + LINE_OVERLAP) {
            if (k < count) emitWall(first + k * step, onlyHeld)
            if (k == 0) {
                for (before in LINE_OVERLAP downTo 1) emitLine(first - before * step, onlyHeld, onlyBright = true)
            }
            val l = k - LINE_BEHIND
            if (l >= 0) emitLine(first + l * step, onlyHeld, onlyBright = l >= count)
        }
    }

    private fun emitWall(i: Int, onlyHeld: Boolean?) {
        if (onlyHeld != null && held[i] != onlyHeld) return
        val a = i * VERTS_PER_SAMPLE
        val b = a + VERTS_PER_SAMPLE
        if (stands[i] || stands[i + 1]) quad(a + 4, a + 5, b + 5, b + 4)
    }

    /** [onlyBright] is for a stretch drawn twice, which would show where the line is still faint. */
    private fun emitLine(i: Int, onlyHeld: Boolean?, onlyBright: Boolean) {
        if (i < 0 || i + 1 >= samples) return
        if (onlyHeld != null && held[i] != onlyHeld) return
        if (onlyBright && (!isBright(i) || !isBright(i + 1))) return
        val a = i * VERTS_PER_SAMPLE
        val b = a + VERTS_PER_SAMPLE
        quad(a, a + 1, b + 1, b)
        quad(a + 1, a + 2, b + 2, b + 1)
        quad(a + 2, a + 3, b + 3, b + 2)
    }

    private fun placeSpines(shelves: Shelves, view: RecordView, look: RecordLook) {
        val sinT = sin(view.turn)
        val cosT = cos(view.turn)
        val picked = look.pickAmount
        val soft = 0.75f
        for (d in 0 until shelves.turns) {
            var on = 0f
            if (picked > 0f) {
                val off = abs(look.pick - d) / 0.42f
                if (off < 2.6f) on = exp(-off * off) * picked
            }
            val lift = on * RECORD_PICK_LIFT
            val dim = 1f - 0.68f * (picked - on)
            for (j in shelves.firstOfDay[d] until shelves.firstOfDay[d + 1]) {
                val s0 = shelves.startSin[j] * cosT + shelves.startCos[j] * sinT
                val c0 = shelves.startCos[j] * cosT - shelves.startSin[j] * sinT
                val s1 = shelves.endSin[j] * cosT + shelves.endCos[j] * sinT
                val c1 = shelves.endCos[j] * cosT - shelves.endSin[j] * sinT
                val front = c0 + c1 > 0f
                spineQuarter[j] = if (front) (if (s0 + s1 > 0f) 0 else 3) else (if (s0 + s1 > 0f) 1 else 2)
                val r = shelves.radius[j]
                val up = settleAfter(look.front - shelves.order[j]) * look.rise
                val top = lift + shelves.height[j] * up
                // Pages lie behind the spine: towards the label in front, towards the rim at the back.
                val behind = if (front) r - PAGE_DEPTH else r + PAGE_DEPTH

                view.project(-s0 * r, -c0 * r, lift)
                val ax = view.x
                val ay = view.y
                view.project(-s1 * r, -c1 * r, lift)
                val bx = view.x
                val by = view.y
                view.project(-s0 * r, -c0 * r, top)
                val cx = view.x
                val cy = view.y
                view.project(-s1 * r, -c1 * r, top)
                val dx = view.x
                val dy = view.y
                view.project(-s0 * behind, -c0 * behind, top)
                val ex = view.x
                val ey = view.y
                view.project(-s1 * behind, -c1 * behind, top)
                val fx = view.x
                val fy = view.y

                val shown = if (up <= 0.002f) 0f else 1f
                val facing = (0.5f + 0.5f * abs(c0)) * dim
                val cloth = shadeRgb(shelves.cloth[j], facing)
                val paper = argb(shown, shadeRgb(PAPER_EDGE, (0.42f + 0.5f * abs(c0)) * dim))
                val lit = argb(shown, cloth)
                val foot = argb(shown, shadeRgb(cloth, 0.42f))
                // The outline is softened by half a pixel on the three sides that show against the dark.
                val along = max(0.001f, sqrt((bx - ax) * (bx - ax) + (by - ay) * (by - ay)))
                val ox = (bx - ax) / along * soft
                val oy = (by - ay) / along * soft
                vertex(ax, ay, foot)
                vertex(bx, by, foot)
                vertex(cx, cy, lit)
                vertex(dx, dy, lit)
                vertex(cx, cy, paper)
                vertex(dx, dy, paper)
                vertex(ex, ey, paper)
                vertex(fx, fy, paper)
                vertex(ex, ey - soft, paper and 0xFFFFFF)
                vertex(fx, fy - soft, paper and 0xFFFFFF)
                vertex(ax - ox, ay - oy, foot and 0xFFFFFF)
                vertex(cx - ox, cy - oy, lit and 0xFFFFFF)
                vertex(bx + ox, by + oy, foot and 0xFFFFFF)
                vertex(dx + ox, dy + oy, lit and 0xFFFFFF)
                val band = argb(if (shelves.gilt[j]) shown * 0.85f else 0f, shadeRgb(BrassCloth, facing))
                vertex(ax + (cx - ax) * 0.74f, ay + (cy - ay) * 0.74f, band)
                vertex(bx + (dx - bx) * 0.74f, by + (dy - by) * 0.74f, band)
                vertex(ax + (cx - ax) * 0.8f, ay + (cy - ay) * 0.8f, band)
                vertex(bx + (dx - bx) * 0.8f, by + (dy - by) * 0.8f, band)

                // Between two books it is dark, whatever lies behind the shelf.
                var s2 = s1
                var c2 = c1
                if (j + 1 < shelves.firstOfDay[d + 1]) {
                    s2 = shelves.startSin[j + 1] * cosT + shelves.startCos[j + 1] * sinT
                    c2 = shelves.startCos[j + 1] * cosT - shelves.startSin[j + 1] * sinT
                }
                val gap = argb(shown, GAP)
                val gapTop = lift + shelves.height[j] * up * 0.86f
                vertex(ax, ay, gap)
                view.project(-s2 * r, -c2 * r, lift)
                vertex(view.x, view.y, gap)
                view.project(-s0 * r, -c0 * r, gapTop)
                vertex(view.x, view.y, gap)
                view.project(-s2 * r, -c2 * r, gapTop)
                vertex(view.x, view.y, gap)
            }
        }
    }

    private fun emitShelf(shelves: Shelves, day: Int, firstVertex: Int, back: Boolean) {
        val first = shelves.firstOfDay[day]
        val last = shelves.firstOfDay[day + 1] - 1
        val left: Byte = if (back) 1 else 0
        val right: Byte = if (back) 2 else 3
        for (j in last downTo first) if (spineQuarter[j] == left) emitSpine(firstVertex + j * VERTS_PER_SPINE, shelves.gilt[j])
        for (j in first..last) if (spineQuarter[j] == right) emitSpine(firstVertex + j * VERTS_PER_SPINE, shelves.gilt[j])
    }

    private fun emitSpine(v: Int, gilt: Boolean) {
        quad(v + 18, v + 19, v + 21, v + 20)
        quad(v + 6, v + 7, v + 9, v + 8)
        quad(v + 4, v + 5, v + 7, v + 6)
        quad(v + 10, v, v + 2, v + 11)
        quad(v + 1, v + 12, v + 13, v + 3)
        quad(v, v + 1, v + 3, v + 2)
        if (gilt) quad(v + 14, v + 15, v + 17, v + 16)
    }

    private fun shineAt(c: Float, s: Float, lampCos: Float, lampSin: Float): Float {
        val along = c * lampCos + s * lampSin
        val two = along * along
        val four = two * two
        val twelve = four * four * four
        return if (along > 0f) twelve else twelve * four * 0.75f
    }

    private fun isBright(i: Int): Boolean = stands[i] && (color[i] ushr 24) > 200

    private fun isBack(quarter: Byte): Boolean = quarter.toInt() == 1 || quarter.toInt() == 2

    private fun vertex(x: Float, y: Float, color: Int) {
        val v = vertexCount
        if (v >= MAX_VERTICES) return
        xy[v * 2] = x
        xy[v * 2 + 1] = y
        argb[v] = color
        vertexCount = v + 1
    }

    private fun quad(a: Int, b: Int, c: Int, d: Int) {
        var i = indexCount
        if (i + 6 > MAX_INDICES || max(max(a, b), max(c, d)) >= vertexCount) return
        index[i++] = a.toShort()
        index[i++] = b.toShort()
        index[i++] = c.toShort()
        index[i++] = a.toShort()
        index[i++] = c.toShort()
        index[i++] = d.toShort()
        indexCount = i
    }

    private companion object {
        const val MAX_RUNS = 200
        const val SHEEN_STEPS = 120
        const val LAMPLIGHT = 0xFFE2BE
        const val PAPER_EDGE = 0xD9CDB0
        const val PAGE_DEPTH = 0.0165f
        const val GAP = 0x090807
        const val LINE_BEHIND = 4
        const val LINE_OVERLAP = 2
    }
}
