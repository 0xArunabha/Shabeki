package com.shabeki.player.ui.components

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import android.net.Uri
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.text.TextUtils
import androidx.core.content.res.ResourcesCompat
import com.shabeki.player.R
import com.shabeki.player.data.source.MonthRecord
import com.shabeki.player.data.source.MonthRecordCopy
import com.shabeki.player.data.source.ShareCardRenderer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.min

private const val CARD_W = 1080
private const val CARD_H = 1350
private const val MARGIN = 72f

private const val Ivory = 0xFFECE3D2.toInt()

/**
 * A month's record as a picture to send: the month's name behind the record, as on the page, and the
 * sentence that sums it up. It is drawn by the same [RecordScene], on a canvas of its own.
 */
internal suspend fun renderMonthShareCard(context: Context, record: MonthRecord, reading: Boolean): Result<Uri> =
    withContext(Dispatchers.Default) {
        runCatching {
            val picture = drawMonthCard(context, pressRecord(context, record), reading)
            withContext(Dispatchers.IO) {
                val side = if (reading) "reading" else "listening"
                ShareCardRenderer.saveBitmapToShareUri(context, picture, "shabeki_${record.yearMonth}_$side")
            }
        }
    }

internal fun drawMonthCard(context: Context, pressed: PressedRecord, reading: Boolean): Bitmap {
    val record = pressed.record
    val bitmap = Bitmap.createBitmap(CARD_W, CARD_H, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    val radius = 510f
    val baseline = 332f
    val centerY = baseline + 228f
    val room = if (reading) 0xFF0E1411.toInt() else 0xFF15120F.toInt()
    val lamp = if (reading) 0x74C2A6 else 0xFFB761
    val muted = if (reading) 0xFFA1B2A9.toInt() else 0xFFA3978A.toInt()

    canvas.drawColor(room)
    canvas.drawPaint(
        Paint().apply {
            isDither = true
            shader = RadialGradient(
                CARD_W / 2f, centerY, 900f,
                intArrayOf((0x24 shl 24) or lamp, lamp), floatArrayOf(0f, 1f), Shader.TileMode.CLAMP
            )
        }
    )

    val small = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        setDisplayType(context, this, weight = 480, opticalSize = 24)
        textSize = 46f
        color = muted
    }
    canvas.drawText(record.yearLabel, MARGIN, 108f, small)
    small.textAlign = Paint.Align.RIGHT
    canvas.drawText("Shabeki", CARD_W - MARGIN, 108f, small)

    val name = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        setDisplayType(context, this, weight = 650, opticalSize = 72)
        letterSpacing = -0.035f
        textAlign = Paint.Align.CENTER
        color = Ivory
        textSize = 100f
    }
    name.textSize = min(236f, 100f * 960f / name.measureText(record.monthName))
    canvas.drawText(record.monthName, CARD_W / 2f, baseline, name)

    val scene = RecordScene(density = radius / 200f)
    scene.width = CARD_W.toFloat()
    scene.height = CARD_H.toFloat()
    scene.view.apply {
        centerX = CARD_W / 2f
        this.centerY = centerY
        this.radius = radius
    }
    scene.look.tones = if (reading) ReadingTones else ListeningTones
    scene.drawPlatter(canvas, scene.look.tones, scene.look.tones, 0f, bare = false)
    scene.drawRecord(canvas, pressed, reading, share = null)
    scene.drawArm(
        canvas, day = pressed.playedTo, turns = pressed.turns, cue = 1f, lift = 0f, playing = 1f,
        lamp = scene.look.tones.lamp
    )

    val line = MonthRecordCopy.unbroken(
        if (reading) MonthRecordCopy.readingLine(record) else MonthRecordCopy.listeningLine(record)
    )
    val words = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = ResourcesCompat.getFont(context, R.font.newsreader_regular)
        textSize = 58f
        letterSpacing = -0.006f
        color = Ivory
    }
    fun set(most: Int): StaticLayout = StaticLayout.Builder
        .obtain(line, 0, line.length, words, (CARD_W - 2 * MARGIN).toInt())
        .setAlignment(Layout.Alignment.ALIGN_NORMAL)
        .setLineSpacing(0f, 1.06f)
        .setBreakStrategy(Layout.BREAK_STRATEGY_BALANCED)
        .setIncludePad(false)
        .setMaxLines(most)
        .setEllipsize(TextUtils.TruncateAt.END)
        .build()
    // A longer sentence is set a little smaller before any of it is cut off.
    while (words.textSize > 46f && set(3).lineCount > 2) words.textSize -= 4f
    val sentence = set(2)
    canvas.save()
    canvas.translate(MARGIN, 1108f)
    sentence.draw(canvas)
    canvas.restore()

    val names = if (reading) {
        record.finishedBooks.map { it.title }
    } else {
        record.artists.map { it.stat.artist }
    }
    if (names.isNotEmpty()) {
        val list = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = ResourcesCompat.getFont(context, R.font.ibm_plex_sans_regular)
            textSize = 33f
            color = muted
        }
        val room = CARD_W - 2 * MARGIN
        // As many as fit whole: a name cut short is worse than one left out.
        val lines = (names.size.coerceAtMost(5) downTo 1).map { count ->
            (if (reading) "Finished: " else "Played most: ") + names.take(count).joinToString(", ")
        }
        val text = lines.firstOrNull { list.measureText(it) <= room } ?: lines.last()
        val fitted = TextUtils.ellipsize(text, list, room, TextUtils.TruncateAt.END)
        canvas.drawText(fitted, 0, fitted.length, MARGIN, 1108f + sentence.height + 56f, list)
    }
    return bitmap
}
