package com.shabeki.player.ui.components

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.os.Build
import androidx.core.content.res.ResourcesCompat
import com.shabeki.player.R
import com.shabeki.player.data.source.MonthRecord
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.sin
import kotlin.math.sqrt

/** A month cut and printed: what the turntable needs to show both sides of its record. */
internal class PressedRecord(
    val record: MonthRecord,
    val groove: Groove,
    val blank: Groove,
    val shelves: Shelves,
    val listeningLabel: Bitmap,
    val readingLabel: Bitmap
) {
    val turns: Int get() = groove.turns

    /** Where the needle rests once the record has been played in: at the label, or today for a month still going. */
    val playedTo: Float get() = when {
        record.isCurrentMonth -> record.daysBegun - 0.5f
        record.daysBegun == 0 -> NEEDLE_PARKED
        else -> turns.toFloat()
    }
}

private val MatRidges = floatArrayOf(0.95f, 0.91f, 0.72f, 0.68f, 0.64f, 0.45f, 0.41f)

/** Off the record's edge, on the arm's rest. */
internal const val NEEDLE_PARKED = -9f

/** Presses [record]: cuts its groove, fills its shelves and prints its two labels. Takes a few milliseconds. */
internal fun pressRecord(context: Context, record: MonthRecord): PressedRecord {
    val turns = record.days.size
    val finished = IntArray(turns)
    record.finishedBooks.forEach { finished[(it.dayOfMonth - 1).coerceIn(0, turns - 1)]++ }
    return PressedRecord(
        record = record,
        groove = cutGroove(turns, record.marks),
        blank = cutGroove(turns, emptyList()),
        shelves = fillShelves(
            minutes = IntArray(turns) { d ->
                val seconds = record.days[d].readingSeconds
                if (seconds <= 0L) 0 else max(1, ((seconds + 30L) / 60L).toInt())
            },
            finished = finished
        ),
        listeningLabel = printLabel(context, record, reading = false),
        readingLabel = printLabel(context, record, reading = true)
    )
}

/** Each month's label is printed in its own ink, so a shelf of them could be told apart. */
private val LabelInks = intArrayOf(
    0x2B3F57, 0x5A2E3A, 0x3F5B3C, 0x6E3F50, 0x2F5E52, 0x1F5663,
    0x8A3B22, 0x855719, 0x5B4A2A, 0x7C3A1D, 0x26405E, 0x7A2326
)
private const val ReadingLabelInk = 0x1E5B47
private const val LabelPaper = 0xECE3D2

internal fun labelInkFor(record: MonthRecord): Int {
    val month = record.yearMonth.substringAfter('-').toIntOrNull() ?: 1
    return LabelInks[(month - 1).coerceIn(0, 11)]
}

private const val LABEL_PX = 440

private fun printLabel(context: Context, record: MonthRecord, reading: Boolean): Bitmap {
    val bitmap = Bitmap.createBitmap(LABEL_PX, LABEL_PX, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    val mid = LABEL_PX / 2f
    val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    paint.color = opaque(if (reading) ReadingLabelInk else labelInkFor(record))
    canvas.drawCircle(mid, mid, mid - 1f, paint)
    paint.style = Paint.Style.STROKE
    paint.strokeWidth = 2.2f
    paint.color = translucent(0.75f, LabelPaper)
    canvas.drawCircle(mid, mid, mid * 0.94f, paint)
    paint.color = translucent(0.45f, LabelPaper)
    canvas.drawCircle(mid, mid, mid * 0.2f, paint)
    paint.style = Paint.Style.FILL
    paint.color = opaque(LabelPaper)
    paint.textAlign = Paint.Align.CENTER

    if (!reading) {
        // The hours, printed where the groove passes them.
        paint.typeface = ResourcesCompat.getFont(context, R.font.ibm_plex_sans_medium) ?: Typeface.SANS_SERIF
        paint.textSize = LABEL_PX * 0.08f
        for (hour in intArrayOf(0, 6, 12, 18)) {
            val angle = (hour - RECORD_FRONT_HOUR) / 24f * 2f * PI.toFloat()
            canvas.drawText(
                hour.toString(),
                mid - sin(angle) * mid * 0.78f,
                mid + cos(angle) * mid * 0.78f + paint.textSize * 0.35f,
                paint
            )
        }
    }
    setDisplayType(context, paint, weight = 600, opticalSize = 24)
    paint.textSize = LABEL_PX * 0.108f
    canvas.drawText(if (reading) "Side B" else "Side A", mid, mid - mid * 0.42f, paint)
    setDisplayType(context, paint, weight = 480, opticalSize = 18)
    paint.textSize = LABEL_PX * 0.076f
    canvas.drawText(record.monthName, mid, mid + mid * 0.48f, paint)
    canvas.drawText(record.yearLabel, mid, mid + mid * 0.66f, paint)

    paint.color = opaque(0x0A0807)
    canvas.drawCircle(mid, mid, mid * 0.055f, paint)
    return bitmap
}

/** Newsreader at any weight and optical size, from its variable font. */
internal fun setDisplayType(context: Context, paint: Paint, weight: Int, opticalSize: Int) {
    paint.typeface = ResourcesCompat.getFont(context, R.font.newsreader_variable) ?: Typeface.SERIF
    paint.fontVariationSettings = "'wght' $weight, 'opsz' $opticalSize"
}

private fun opaque(rgb: Int): Int = 0xFF000000.toInt() or rgb

private fun translucent(alpha: Float, rgb: Int): Int =
    ((alpha * 255f).toInt().coerceIn(0, 255) shl 24) or (rgb and 0xFFFFFF)

/**
 * Draws the turntable: the platter, the record on it (or on its way), and the arm. Everything about the
 * moment is read from [view] and [look]; nothing is kept between frames but the buffers, so it draws
 * on the screen and on the shared picture alike.
 */
internal class RecordScene(private val density: Float) {
    val view = RecordView()
    val look = RecordLook().also { it.density = density }

    /** The size of the canvas, only needed where the mesh has to be drawn through a bitmap. */
    var width = 0f
    var height = 0f

    private val mesh = RecordMesh()
    private val meshPaint = Paint().apply { color = 0xFFFFFFFF.toInt() }
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val picture = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val shadow = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader = RadialGradient(
            0f, 0f, 1f,
            intArrayOf(0xD0000000.toInt(), 0xB8000000.toInt(), 0x4A000000, 0),
            floatArrayOf(0f, 0.72f, 0.87f, 1f),
            Shader.TileMode.CLAMP
        )
    }
    private val glow = Paint(Paint.ANTI_ALIAS_FLAG)
    private var glowColor = 0
    private val outline = Path()
    private val matrix = Matrix()
    private val from = FloatArray(8)
    private val to = FloatArray(8)
    private val fineDots = FloatArray(72 * 2)
    private val hourDots = FloatArray(20 * 2)

    /** Before Android 10: the pictures a frame's meshes are drawn through, in the order they are used. */
    private val sheets = ArrayList<Bitmap>()
    private var sheetsUsed = 0

    /** The day under a point of the screen on the record last drawn, which has to be at rest. */
    fun dayAt(pressed: PressedRecord, reading: Boolean, x: Float, y: Float): Int? {
        val touch = view.touch(x, y) ?: return null
        val drawn = if (reading) {
            mesh.shelfAt(pressed.shelves, x, y, 3f * density) ?: mesh.grooveAt(pressed.blank, x, y, 12f * density)
        } else {
            mesh.grooveAt(pressed.groove, x, y, 12f * density)
        }
        return drawn ?: touch.dayOf(pressed.turns)
    }

    /** Whether a point of the screen is on the record's printed label. */
    fun isOnLabel(x: Float, y: Float): Boolean = (view.touch(x, y)?.radius ?: 9f) < RECORD_LABEL + 0.02f

    /**
     * The platter with its strobe dots: one for every quarter of an hour, a larger one on the hour.
     * It comes first in every frame.
     * [bare] is whether anything of the mat shows, while a record is being changed or turned over.
     */
    fun drawPlatter(canvas: Canvas, tones: RecordTones, other: RecordTones, blend: Float, bare: Boolean) {
        val top = mixRgb(tones.platter, other.platter, blend)
        val side = mixRgb(tones.platterSide, other.platterSide, blend)
        val lamp = mixRgb(tones.lamp, other.lamp, blend)
        sheetsUsed = 0

        canvas.save()
        view.projectDeck(0f, -0.16f, -0.1f)
        canvas.translate(view.x, view.y + 10f * density)
        canvas.scale(view.radius * 1.42f, view.radius * 1.42f * (0.12f + 0.78f * sin(view.elevation)))
        canvas.drawCircle(0f, 0f, 1f, shadow)
        canvas.restore()

        fill.color = opaque(side)
        canvas.drawPath(ellipse(1.06f, -0.1f, deck = true), fill)
        fill.color = opaque(top)
        canvas.drawPath(ellipse(1.06f, -0.045f, deck = true), fill)
        stroke.strokeWidth = 0.7f * density
        stroke.color = translucent(0.16f, tones.quiet)
        canvas.drawPath(outline, stroke)

        var fine = 0
        var hours = 0
        for (i in 0 until 96) {
            if (i % 24 == 0) continue
            val angle = ((i / 4f - RECORD_FRONT_HOUR) / 24f) * 2f * PI.toFloat() + view.turn
            view.projectDeck(-sin(angle) * 1.032f, -cos(angle) * 1.032f, -0.045f)
            if (i % 4 == 0) {
                hourDots[hours++] = view.x
                hourDots[hours++] = view.y
            } else {
                fineDots[fine++] = view.x
                fineDots[fine++] = view.y
            }
        }
        stroke.strokeWidth = 1.7f * density
        stroke.color = translucent(0.22f, tones.quiet)
        canvas.drawPoints(fineDots, 0, fine, stroke)
        stroke.strokeWidth = 2.7f * density
        stroke.color = translucent(0.62f, tones.quiet)
        canvas.drawPoints(hourDots, 0, hours, stroke)
        fill.color = opaque(lamp)
        for (quarter in 0 until 4) {
            val angle = ((quarter * 6f - RECORD_FRONT_HOUR) / 24f) * 2f * PI.toFloat() + view.turn
            view.projectDeck(-sin(angle) * 1.032f, -cos(angle) * 1.032f, -0.045f)
            val across = 2.3f * density * view.scale
            // One cut in half by the edge of the screen would look like a fault.
            if (view.x < across || view.x > width - across) continue
            canvas.drawOval(view.x - across, view.y - across * 0.68f, view.x + across, view.y + across * 0.68f, fill)
        }

        if (!bare) return
        fill.color = opaque(mixRgb(side, 0x000000, 0.35f))
        canvas.drawPath(ellipse(0.99f, -0.03f, deck = true), fill)
        stroke.strokeWidth = density
        stroke.color = translucent(0.07f, tones.quiet)
        for (ridge in MatRidges) canvas.drawPath(ellipse(ridge, -0.03f, deck = true), stroke)
        drawSpindle(canvas, -0.02f)
    }

    /** One record, wherever [view] says it is, with side B up when [reading]. */
    fun drawRecord(canvas: Canvas, pressed: PressedRecord, reading: Boolean, share: FloatArray?) {
        val tones = look.tones
        val inPlace = abs(view.shiftX) < 0.01f && view.raise < 0.01f && abs(view.roll) < 0.01f
        fill.color = opaque(shadeRgb(tones.platter, 0.62f))
        canvas.drawPath(ellipse(1f, -0.018f, deck = false), fill)
        fill.color = opaque(tones.vinyl)
        canvas.drawPath(ellipse(1f, 0f, deck = false), fill)
        stroke.strokeWidth = 0.6f * density
        stroke.color = translucent(0.17f, tones.quiet)
        canvas.drawPath(outline, stroke)

        mesh.sheen(view, look, strength = 0.12f)
        drawMesh(canvas)
        drawLabel(canvas, if (reading) pressed.readingLabel else pressed.listeningLabel)
        if (inPlace) drawSpindle(canvas, 0.03f)
        if (reading) {
            mesh.reading(pressed.blank, pressed.shelves, view, look)
        } else {
            mesh.listening(pressed.groove, view, look, share)
        }
        drawMesh(canvas)
    }

    private fun drawSpindle(canvas: Canvas, z: Float) {
        view.projectDeck(0f, 0f, z)
        val across = 3.6f * density * view.scale
        fill.color = opaque(0x3A332A)
        canvas.drawOval(view.x - across, view.y - across * 0.5f, view.x + across, view.y + across * 0.95f, fill)
        fill.color = opaque(0xE9DFCB)
        canvas.drawOval(view.x - across, view.y - across * 0.8f, view.x + across, view.y + across * 0.62f, fill)
        fill.color = opaque(0xFFFBF2)
        canvas.drawOval(
            view.x - across * 0.62f, view.y - across * 0.6f, view.x + across * 0.05f, view.y - across * 0.18f, fill
        )
    }

    private fun drawLabel(canvas: Canvas, label: Bitmap) {
        if (abs(sin(view.elevation + view.roll)) < 0.03f) return
        val sinT = sin(view.turn)
        val cosT = cos(view.turn)
        for (corner in 0 until 4) {
            val right = corner == 1 || corner == 2
            val near = corner >= 2
            val lx = if (right) RECORD_LABEL else -RECORD_LABEL
            val ly = if (near) -RECORD_LABEL else RECORD_LABEL
            view.project(lx * cosT + ly * sinT, ly * cosT - lx * sinT, 0.004f)
            from[corner * 2] = if (right) label.width.toFloat() else 0f
            from[corner * 2 + 1] = if (near) label.height.toFloat() else 0f
            to[corner * 2] = view.x
            to[corner * 2 + 1] = view.y
        }
        matrix.reset()
        if (matrix.setPolyToPoly(from, 0, to, 0, 4)) canvas.drawBitmap(label, matrix, picture)
    }

    /**
     * The arm, its needle over the groove at [day] days into the month.
     *
     * @param cue how far the needle is lowered: 0 is held clear of the record, 1 in the groove
     * @param lift how high what lies under the needle stands above the record
     * @param playing how brightly the pilot lamp on the headshell burns
     * @param sound how strongly the groove under the needle glows, while it is being played
     */
    fun drawArm(
        canvas: Canvas, day: Float, turns: Int, cue: Float, lift: Float, playing: Float, lamp: Int, sound: Float = 0f
    ) {
        val r = grooveRadius(day, turns)
        val angle = armAngle(r)
        val tipX = r * cos(angle)
        val tipY = r * sin(angle)
        val dx = ARM_PIVOT_X - tipX
        val dy = ARM_PIVOT_Y - tipY
        val length = sqrt(dx * dx + dy * dy)
        val ux = dx / length
        val uy = dy / length
        val clear = 0.075f * (1f - cue) + lift
        // The shadow it throws on the record, softer and further off the higher it is held.
        val away = 0.03f + clear * 0.7f
        view.projectDeck(tipX + ux * 0.04f + away, tipY + uy * 0.04f - away, 0f)
        val sx = view.x
        val sy = view.y
        view.projectDeck(ARM_PIVOT_X + 0.1f, ARM_PIVOT_Y - 0.12f, 0f)
        stroke.strokeCap = Paint.Cap.ROUND
        for (pass in 0 until 4) {
            stroke.strokeWidth = (4f + pass * 3.4f) * density
            stroke.color = translucent(0.13f, 0x000000)
            canvas.drawLine(sx, sy, view.x, view.y, stroke)
        }

        if (glowColor != lamp) {
            glowColor = lamp
            glow.shader = RadialGradient(
                0f, 0f, 1f, intArrayOf(translucent(0.75f, lamp), translucent(0.22f, lamp), translucent(0f, lamp)),
                floatArrayOf(0f, 0.42f, 1f), Shader.TileMode.CLAMP
            )
        }
        view.projectDeck(tipX, tipY, 0.004f + clear)
        val needleX = view.x
        val needleY = view.y
        if (sound > 0.01f) {
            canvas.save()
            canvas.translate(needleX, needleY)
            canvas.scale(46f * density * view.scale, 32f * density * view.scale)
            glow.alpha = (sound * 215f).toInt().coerceIn(0, 255)
            canvas.drawCircle(0f, 0f, 1f, glow)
            canvas.restore()
        }
        view.projectDeck(tipX + ux * 0.045f, tipY + uy * 0.045f, 0.072f + clear)
        val noseX = view.x
        val noseY = view.y
        view.projectDeck(tipX + ux * 0.235f, tipY + uy * 0.235f, 0.094f + clear * 0.9f)
        val collarX = view.x
        val collarY = view.y
        view.projectDeck(tipX + ux * 0.275f, tipY + uy * 0.275f, 0.098f + clear * 0.9f)
        val sleeveX = view.x
        val sleeveY = view.y
        view.projectDeck(ARM_PIVOT_X, ARM_PIVOT_Y, 0.17f)
        val pivotX = view.x
        val pivotY = view.y

        // The tube.
        bar(canvas, collarX, collarY, pivotX, pivotY, 7.6f, 0x120D09, 0f)
        bar(canvas, collarX, collarY, pivotX, pivotY, 6f, 0x7E6440, 0f)
        bar(canvas, collarX, collarY, pivotX, pivotY, 3.5f, 0xC9A56A, -0.8f)
        bar(canvas, collarX, collarY, pivotX, pivotY, 1.1f, 0xFBEBCB, -1.5f)
        // The collar that locks the headshell on.
        stroke.strokeCap = Paint.Cap.BUTT
        bar(canvas, collarX, collarY, sleeveX, sleeveY, 9.4f, 0x1A1510, 0f)
        bar(canvas, collarX, collarY, sleeveX, sleeveY, 8.2f, 0x9C7D4C, 0f)
        bar(canvas, collarX, collarY, sleeveX, sleeveY, 3.4f, 0xE8CB97, -1.6f)

        // The needle, on its cantilever under the headshell.
        stroke.strokeCap = Paint.Cap.ROUND
        bar(canvas, needleX, needleY, noseX, noseY, 1.5f, 0xE9DFCB, 0f)

        val alongX = collarX - noseX
        val alongY = collarY - noseY
        val along = max(0.001f, hypot(alongX, alongY))
        val nx = -alongY / along * density
        val ny = alongX / along * density
        val drop = 3f * density
        // Headshell: a dark cartridge under an ivory plate, tapering to the collar.
        fill.color = opaque(0x17120D)
        plate(canvas, noseX, noseY + drop * 1.5f, noseX + alongX * 0.62f, noseY + alongY * 0.62f + drop * 1.5f, nx, ny, 5.4f, 5.4f)
        fill.color = opaque(0x8C806C)
        plate(canvas, noseX, noseY + drop, collarX, collarY + drop, nx, ny, 7.4f, 5f)
        fill.color = opaque(0xF3EADA)
        plate(canvas, noseX, noseY, collarX, collarY, nx, ny, 7.4f, 5f)
        // The finger lift at its side.
        stroke.strokeWidth = 1.8f * density
        stroke.color = opaque(0xD9CDB0)
        val liftX = noseX + alongX * 0.3f
        val liftY = noseY + alongY * 0.3f
        canvas.drawLine(liftX + nx * 6.6f, liftY + ny * 6.6f, liftX + nx * 13f, liftY + ny * 13f - 2.5f * density, stroke)

        val lampX = noseX + alongX * 0.36f
        val lampY = noseY + alongY * 0.36f
        if (playing > 0.01f) {
            canvas.save()
            canvas.translate(lampX, lampY)
            canvas.scale(9f * density, 9f * density)
            glow.alpha = (playing * 255f).toInt().coerceIn(0, 255)
            canvas.drawCircle(0f, 0f, 1f, glow)
            canvas.restore()
        }
        fill.color = opaque(0x7E6440)
        canvas.drawCircle(lampX, lampY, 3.6f * density, fill)
        fill.color = opaque(mixRgb(0x4B3A25, lamp, playing))
        canvas.drawCircle(lampX, lampY, 2.6f * density, fill)
    }

    private fun bar(canvas: Canvas, x0: Float, y0: Float, x1: Float, y1: Float, dp: Float, rgb: Int, lightward: Float) {
        // The light comes from above and behind: highlights sit on the upper edge of a tube.
        val shift = lightward * density
        stroke.strokeWidth = dp * density
        stroke.color = opaque(rgb)
        canvas.drawLine(x0 + shift * 0.35f, y0 + shift, x1 + shift * 0.35f, y1 + shift, stroke)
    }

    private fun plate(
        canvas: Canvas, x0: Float, y0: Float, x1: Float, y1: Float, nx: Float, ny: Float, wide: Float, narrow: Float
    ) {
        outline.rewind()
        outline.moveTo(x0 - nx * wide, y0 - ny * wide)
        outline.lineTo(x1 - nx * narrow, y1 - ny * narrow)
        outline.lineTo(x1 + nx * narrow, y1 + ny * narrow)
        outline.lineTo(x0 + nx * wide, y0 + ny * wide)
        outline.close()
        canvas.drawPath(outline, fill)
    }

    private fun ellipse(r: Float, z: Float, deck: Boolean): Path {
        outline.rewind()
        for (i in 0 until OUTLINE_STEPS) {
            val x = OutlineSin[i] * r
            val y = OutlineCos[i] * r
            if (deck) view.projectDeck(x, y, z) else view.project(x, y, z)
            if (i == 0) outline.moveTo(view.x, view.y) else outline.lineTo(view.x, view.y)
        }
        outline.close()
        return outline
    }

    private fun drawMesh(canvas: Canvas) {
        if (mesh.indexCount == 0) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q || !canvas.isHardwareAccelerated) {
            draw(canvas)
            return
        }
        // Before Android 10 the GPU canvas ignores drawVertices, so a mesh goes through a picture. Each mesh
        // of a frame needs its own: the GPU only reads them once the whole frame has been recorded.
        val w = (width / 2f).toInt().coerceAtLeast(1)
        val h = (height / 2f).toInt().coerceAtLeast(1)
        val at = sheetsUsed++
        val sheet = sheets.getOrNull(at)?.takeIf { it.width == w && it.height == h }
            ?: Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).also {
                if (at < sheets.size) sheets[at] = it else sheets += it
            }
        sheet.eraseColor(0)
        val soft = Canvas(sheet)
        soft.scale(0.5f, 0.5f)
        draw(soft)
        canvas.drawBitmap(sheet, null, RectF(0f, 0f, width, height), picture)
    }

    private fun draw(canvas: Canvas) {
        canvas.drawVertices(
            Canvas.VertexMode.TRIANGLES,
            mesh.vertexCount * 2, mesh.xy, 0,
            null, 0,
            mesh.argb, 0,
            mesh.index, 0, mesh.indexCount,
            meshPaint
        )
    }

    private companion object {
        const val OUTLINE_STEPS = 120
        val OutlineSin = FloatArray(OUTLINE_STEPS) { sin(it * 2.0 * PI / OUTLINE_STEPS).toFloat() }
        val OutlineCos = FloatArray(OUTLINE_STEPS) { cos(it * 2.0 * PI / OUTLINE_STEPS).toFloat() }
    }
}
