package com.shabeki.player.data.source

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.net.Uri
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.text.TextUtils
import androidx.core.content.FileProvider
import androidx.core.content.res.ResourcesCompat
import com.shabeki.player.R
import com.shabeki.player.data.model.BookItem
import com.shabeki.player.data.model.BookProgress
import com.shabeki.player.data.model.Track
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.net.URL

/**
 * Renders magazine-grade Share Cards (PNG) in the Shabeki ceramic/paper aesthetic for
 * individual Tracks, Lyrics and Books, returning a FileProvider content URI. A month's record has a
 * picture of its own, see renderMonthShareCard.
 */
object ShareCardRenderer {

    private const val CARD_W = 1080
    private const val CARD_H = 1350

    suspend fun renderTrackShareCard(
        context: Context,
        track: Track
    ): Result<Uri> = withContext(Dispatchers.IO) {
        runCatching {
            val bmp = Bitmap.createBitmap(CARD_W, CARD_H, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bmp)
            val serifItalic = loadTypeface(context, R.font.newsreader_italic, Typeface.SERIF, Typeface.ITALIC)
            val sansBold = loadTypeface(context, R.font.ibm_plex_sans_semibold, Typeface.SANS_SERIF, Typeface.BOLD)
            val sans = loadTypeface(context, R.font.ibm_plex_sans_regular, Typeface.SANS_SERIF, Typeface.NORMAL)
            val mono = loadTypeface(context, R.font.space_mono_bold, Typeface.MONOSPACE, Typeface.BOLD)

            drawCardFrame(canvas, mono, "Now playing", track.sourceType.badge)

            val artBox = RectF(190f, 210f, 890f, 910f)
            val artBg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFE6DFD3.toInt() }
            canvas.drawRoundRect(artBox, 28f, 28f, artBg)

            val coverBmp = loadTrackBitmap(context, track)
            if (coverBmp != null) {
                canvas.save()
                val clipPath = android.graphics.Path().apply { addRoundRect(artBox, 28f, 28f, android.graphics.Path.Direction.CW) }
                canvas.clipPath(clipPath)
                drawCenterCrop(canvas, coverBmp, artBox)
                canvas.restore()
            } else {
                val monogram = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = 0xFFB04A2A.toInt()
                    textSize = 180f
                    typeface = serifItalic
                }
                val ch = track.title.firstOrNull()?.uppercase() ?: "S"
                val w = monogram.measureText(ch)
                canvas.drawText(ch, artBox.centerX() - w / 2f, artBox.centerY() + 60f, monogram)
            }

            val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = 0xFF1E1B18.toInt()
                textSize = 54f
                typeface = serifItalic
            }
            val artistPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = 0xFFB04A2A.toInt()
                textSize = 36f
                typeface = sansBold
            }
            val albumPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = 0xFF6B655D.toInt()
                textSize = 30f
                typeface = sans
            }

            val tText = TextUtils.ellipsize(track.title, titlePaint, CARD_W - 168f, TextUtils.TruncateAt.END).toString()
            val aText = TextUtils.ellipsize(track.artist, artistPaint, CARD_W - 168f, TextUtils.TruncateAt.END).toString()
            val albText = TextUtils.ellipsize(track.album, albumPaint, CARD_W - 168f, TextUtils.TruncateAt.END).toString()

            canvas.drawText(tText, 84f, 1005f, titlePaint)
            canvas.drawText(aText, 84f, 1068f, artistPaint)
            canvas.drawText(albText, 84f, 1122f, albumPaint)

            drawFooter(canvas, mono, "Listening room")
            saveBitmapToShareUri(context, bmp, "shabeki_track_${track.id.hashCode().toUInt()}")
        }
    }

    suspend fun renderLyricShareCard(
        context: Context,
        track: Track,
        lines: List<String>
    ): Result<Uri> = withContext(Dispatchers.IO) {
        runCatching {
            val cleanedLines = lines.map { it.trim() }.filter { it.isNotEmpty() }.take(5)
            val bmp = Bitmap.createBitmap(CARD_W, CARD_H, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bmp)
            val serifItalic = loadTypeface(context, R.font.newsreader_italic, Typeface.SERIF, Typeface.ITALIC)
            val sansBold = loadTypeface(context, R.font.ibm_plex_sans_semibold, Typeface.SANS_SERIF, Typeface.BOLD)
            val sans = loadTypeface(context, R.font.ibm_plex_sans_regular, Typeface.SANS_SERIF, Typeface.NORMAL)
            val mono = loadTypeface(context, R.font.space_mono_bold, Typeface.MONOSPACE, Typeface.BOLD)

            drawCardFrame(canvas, mono, "Lyrics", track.sourceType.badge)

            // Header track strip with compact square cover thumbnail
            val artRect = RectF(84f, 180f, 224f, 320f)
            val artBg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFE6DFD3.toInt() }
            canvas.drawRoundRect(artRect, 18f, 18f, artBg)
            val coverBmp = loadTrackBitmap(context, track)
            if (coverBmp != null) {
                canvas.save()
                val clipPath = android.graphics.Path().apply { addRoundRect(artRect, 18f, 18f, android.graphics.Path.Direction.CW) }
                canvas.clipPath(clipPath)
                drawCenterCrop(canvas, coverBmp, artRect)
                canvas.restore()
            }

            val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = 0xFF1E1B18.toInt()
                textSize = 42f
                typeface = sansBold
            }
            val artistPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = 0xFF7E5E2C.toInt()
                textSize = 30f
                typeface = sans
            }
            val tText = TextUtils.ellipsize(track.title, titlePaint, CARD_W - 340f, TextUtils.TruncateAt.END).toString()
            val aText = TextUtils.ellipsize(track.artist, artistPaint, CARD_W - 340f, TextUtils.TruncateAt.END).toString()
            canvas.drawText(tText, 252f, 240f, titlePaint)
            canvas.drawText(aText, 252f, 290f, artistPaint)

            val quoteBlockTop = 385f
            val quoteBlockHeight = 760f
            val joinedQuote = cleanedLines.joinToString("\n")
            val fontSize = when {
                joinedQuote.length > 220 -> 40f
                joinedQuote.length > 130 -> 48f
                else -> 56f
            }
            val quotePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = 0xFF26211C.toInt()
                textSize = fontSize
                typeface = serifItalic
            }
            val widthPx = CARD_W - 196
            val staticLayout = StaticLayout.Builder
                .obtain(joinedQuote, 0, joinedQuote.length, quotePaint, widthPx)
                .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                .setLineSpacing(10f, 1.15f)
                .setIncludePad(false)
                .build()

            val accentBar = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF7E5E2C.toInt() }
            val drawnH = staticLayout.height.toFloat().coerceAtMost(quoteBlockHeight)
            val startY = quoteBlockTop + ((quoteBlockHeight - drawnH) * 0.42f).coerceAtLeast(0f)
            canvas.drawRoundRect(RectF(84f, startY, 92f, startY + drawnH), 4f, 4f, accentBar)

            canvas.save()
            canvas.translate(116f, startY)
            canvas.clipRect(0f, 0f, widthPx.toFloat(), quoteBlockHeight)
            staticLayout.draw(canvas)
            canvas.restore()

            drawFooter(canvas, mono, "Listening room")
            saveBitmapToShareUri(context, bmp, "shabeki_lyrics_${track.id.hashCode().toUInt()}")
        }
    }

    suspend fun renderBookShareCard(
        context: Context,
        book: BookItem,
        progress: BookProgress?
    ): Result<Uri> = withContext(Dispatchers.IO) {
        runCatching {
            val bmp = Bitmap.createBitmap(CARD_W, CARD_H, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bmp)
            val serifItalic = loadTypeface(context, R.font.newsreader_italic, Typeface.SERIF, Typeface.ITALIC)
            val sansBold = loadTypeface(context, R.font.ibm_plex_sans_semibold, Typeface.SANS_SERIF, Typeface.BOLD)
            val sans = loadTypeface(context, R.font.ibm_plex_sans_regular, Typeface.SANS_SERIF, Typeface.NORMAL)
            val mono = loadTypeface(context, R.font.space_mono_bold, Typeface.MONOSPACE, Typeface.BOLD)

            drawCardFrame(canvas, mono, "Reading room", book.mediaType.badge)

            val coverBox = RectF(270f, 200f, 810f, 860f)
            val coverBg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFE6DFD3.toInt() }
            canvas.drawRoundRect(coverBox, 22f, 22f, coverBg)

            val coverBmp = loadBitmapFromUrlOrPath(book.coverUri, book.localFilePath)
            if (coverBmp != null) {
                canvas.save()
                val clipPath = android.graphics.Path().apply { addRoundRect(coverBox, 22f, 22f, android.graphics.Path.Direction.CW) }
                canvas.clipPath(clipPath)
                drawCenterCrop(canvas, coverBmp, coverBox)
                canvas.restore()
            }

            val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = 0xFF1E1B18.toInt()
                textSize = 52f
                typeface = serifItalic
            }
            val authorPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = 0xFFB04A2A.toInt()
                textSize = 34f
                typeface = sansBold
            }
            val metaPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = 0xFF6B655D.toInt()
                textSize = 28f
                typeface = sans
            }

            val tText = TextUtils.ellipsize(book.title, titlePaint, CARD_W - 168f, TextUtils.TruncateAt.END).toString()
            val aText = TextUtils.ellipsize(book.author, authorPaint, CARD_W - 168f, TextUtils.TruncateAt.END).toString()
            val pct = ((progress?.progressFraction ?: 0f) * 100f).toInt().coerceIn(0, 100)
            val progLine = when {
                progress?.isFinished == true -> "Finished, ${book.language}"
                pct > 0 -> "$pct% read, ${book.language}"
                else -> "${book.mediaType.badge}, ${book.language}"
            }

            canvas.drawText(tText, 84f, 955f, titlePaint)
            canvas.drawText(aText, 84f, 1018f, authorPaint)
            canvas.drawText(progLine, 84f, 1072f, metaPaint)

            drawFooter(canvas, mono, book.sourceName.ifBlank { "Reading room" })
            saveBitmapToShareUri(context, bmp, "shabeki_book_${book.id.hashCode().toUInt()}")
        }
    }

    private fun drawCardFrame(canvas: Canvas, mono: Typeface, header: String, badge: String) {
        canvas.drawColor(0xFFF4EFE6.toInt())
        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFFD5CCB9.toInt()
            style = Paint.Style.STROKE
            strokeWidth = 3f
        }
        canvas.drawRoundRect(RectF(36f, 36f, CARD_W - 36f, CARD_H - 36f), 28f, 28f, borderPaint)

        val headPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFFB04A2A.toInt()
            textSize = 26f
            typeface = mono
            letterSpacing = 0.10f
        }
        canvas.drawText(header, 84f, 114f, headPaint)

        val badgePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFF6B655D.toInt()
            textSize = 26f
            typeface = mono
        }
        val bw = badgePaint.measureText(badge)
        canvas.drawText(badge, CARD_W - 84f - bw, 114f, badgePaint)
    }

    private fun drawFooter(canvas: Canvas, mono: Typeface, rightNote: String) {
        val rulePaint = Paint().apply { color = 0xFFD9D1C4.toInt(); strokeWidth = 2f }
        canvas.drawLine(84f, CARD_H - 130f, CARD_W - 84f, CARD_H - 130f, rulePaint)
        val footPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFF6B655D.toInt()
            textSize = 24f
            typeface = mono
        }
        canvas.drawText("Shabeki", 84f, CARD_H - 80f, footPaint)
        val trimmed = TextUtils.ellipsize(rightNote, footPaint, 580f, TextUtils.TruncateAt.END).toString()
        val rw = footPaint.measureText(trimmed)
        canvas.drawText(trimmed, CARD_W - 84f - rw, CARD_H - 80f, footPaint)
    }

    private fun loadTypeface(context: Context, fontRes: Int, fallbackFamily: Typeface, style: Int): Typeface =
        runCatching { ResourcesCompat.getFont(context, fontRes) }.getOrNull()
            ?: Typeface.create(fallbackFamily, style)

    private fun loadTrackBitmap(context: Context, track: Track): Bitmap? {
        track.artworkUri?.let { url ->
            val upgraded = resolveArtworkDisplayUrl(url, 1024) ?: url
            loadBitmapFromUrlOrPath(upgraded, null)?.let { return it }
            if (upgraded != url) {
                loadBitmapFromUrlOrPath(url, null)?.let { return it }
            }
        }
        if (track.mediaUri.startsWith("content://", true)) {
            val embedded = runCatching {
                val mmr = android.media.MediaMetadataRetriever()
                try {
                    mmr.setDataSource(context, Uri.parse(track.mediaUri))
                    mmr.embeddedPicture
                } finally {
                    mmr.release()
                }
            }.getOrNull()
            if (embedded != null) {
                return BitmapFactory.decodeByteArray(embedded, 0, embedded.size)
            }
        }
        return null
    }

    private fun loadBitmapFromUrlOrPath(url: String?, fallbackFilePath: String?): Bitmap? {
        if (!url.isNullOrBlank()) {
            val loaded = runCatching {
                when {
                    url.startsWith("http", ignoreCase = true) -> {
                        val conn = URL(url).openConnection().apply {
                            setRequestProperty("User-Agent", SHABEKI_USER_AGENT)
                            connectTimeout = 5000
                            readTimeout = 5000
                        }
                        conn.getInputStream().use { BitmapFactory.decodeStream(it) }
                    }
                    url.startsWith("file://", ignoreCase = true) -> {
                        BitmapFactory.decodeFile(Uri.parse(url).path)
                    }
                    else -> null
                }
            }.getOrNull()
            if (loaded != null) return loaded
        }
        if (!fallbackFilePath.isNullOrBlank()) {
            val f = File(fallbackFilePath)
            if (f.exists() && (f.extension.equals("jpg", true) || f.extension.equals("png", true))) {
                return runCatching { BitmapFactory.decodeFile(f.absolutePath) }.getOrNull()
            }
        }
        return null
    }

    private fun drawCenterCrop(canvas: Canvas, src: Bitmap, dst: RectF) {
        val scale = maxOf(dst.width() / src.width, dst.height() / src.height)
        val drawW = src.width * scale
        val drawH = src.height * scale
        val left = dst.centerX() - drawW / 2f
        val top = dst.centerY() - drawH / 2f
        canvas.drawBitmap(src, null, RectF(left, top, left + drawW, top + drawH), Paint(Paint.FILTER_BITMAP_FLAG))
    }

    internal fun saveBitmapToShareUri(context: Context, bmp: Bitmap, baseName: String): Uri {
        val dir = File(context.cacheDir, "share_cards").apply { mkdirs() }
        // Clean old generated cards beyond last 10
        dir.listFiles()?.sortedByDescending { it.lastModified() }?.drop(10)?.forEach { it.delete() }
        val file = File(dir, "$baseName.png")
        FileOutputStream(file).use { out ->
            bmp.compress(Bitmap.CompressFormat.PNG, 95, out)
        }
        bmp.recycle()
        return FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    }
}
