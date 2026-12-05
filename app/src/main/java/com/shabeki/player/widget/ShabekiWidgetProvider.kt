package com.shabeki.player.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.widget.RemoteViews
import androidx.core.content.edit
import androidx.core.graphics.scale
import androidx.core.net.toUri
import com.shabeki.player.ShabekiApplication
import com.shabeki.player.MainActivity
import com.shabeki.player.R
import com.shabeki.player.data.model.BookItem
import com.shabeki.player.data.model.BookProgress
import com.shabeki.player.data.model.Track
import com.shabeki.player.data.source.SHABEKI_USER_AGENT
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.net.URL
import kotlin.math.roundToInt

/**
 * Home-screen widget showing current track or cover, Play/Pause/Skip controls,
 * and active book reading progress.
 */
class ShabekiWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                pushUpdates(context, appWidgetManager, appWidgetIds)
            } finally {
                pendingResult.finish()
            }
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action
        val app = context.applicationContext as? ShabekiApplication
        if (app != null && (action == ACTION_PLAY_PAUSE || action == ACTION_NEXT || action == ACTION_PREV)) {
            val controller = app.container.controller
            when (action) {
                ACTION_PLAY_PAUSE -> {
                    val snap = controller.snapshot.value
                    if (snap.currentTrack == null) {
                        val pending = goAsync()
                        CoroutineScope(Dispatchers.Main.immediate).launch {
                            try {
                                val saved = app.container.repository.trackResumeStateFlow.first()
                                if (saved != null) {
                                    val idx = saved.queue.indexOfFirst { it.id == saved.currentTrack.id }.coerceAtLeast(0)
                                    controller.playQueue(saved.queue, idx, saved.positionMs)
                                } else {
                                    controller.togglePlayPause()
                                }
                            } finally {
                                pending.finish()
                            }
                        }
                    } else {
                        controller.togglePlayPause()
                    }
                }
                ACTION_NEXT -> controller.skipNext()
                ACTION_PREV -> controller.skipPrevious()
            }
        }
        super.onReceive(context, intent)
    }

    companion object {
        const val ACTION_PLAY_PAUSE = "com.sabeki.player.WIDGET_PLAY_PAUSE"
        const val ACTION_NEXT = "com.sabeki.player.WIDGET_NEXT"
        const val ACTION_PREV = "com.sabeki.player.WIDGET_PREV"

        private const val PREFS_NAME = "shabeki_widget_prefs"
        private const val KEY_TRACK_TITLE = "track_title"
        private const val KEY_TRACK_ARTIST = "track_artist"
        private const val KEY_TRACK_MEDIA_URI = "track_media_uri"
        private const val KEY_TRACK_ARTWORK_URI = "track_artwork_uri"
        private const val KEY_IS_PLAYING = "is_playing"
        private const val KEY_BOOK_LABEL = "book_label"
        private const val KEY_BOOK_PCT = "book_pct"
        private const val KEY_BOOK_COVER = "book_cover"

        fun updateTrackState(context: Context, track: Track?, isPlaying: Boolean) {
            val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            prefs.edit {
                if (track != null) {
                    putString(KEY_TRACK_TITLE, track.title)
                    putString(KEY_TRACK_ARTIST, track.artist)
                    putString(KEY_TRACK_MEDIA_URI, track.mediaUri)
                    putString(KEY_TRACK_ARTWORK_URI, track.artworkUri)
                }
                putBoolean(KEY_IS_PLAYING, isPlaying)
            }
            triggerUpdateAsync(context)
        }

        fun updateBookState(context: Context, book: BookItem?, progress: BookProgress?) {
            val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val pct = ((progress?.progressFraction ?: 0f) * 100f).roundToInt().coerceIn(0, 100)
            val chNum = (progress?.chapterIndex ?: 0) + 1
            val label = when {
                book == null -> "Reading room"
                progress?.isFinished == true -> "${book.title}, Finished"
                pct > 0 -> "${book.title}, $pct%, Ch. $chNum"
                else -> "${book.title}, Ch. $chNum"
            }
            prefs.edit {
                putString(KEY_BOOK_LABEL, label)
                putInt(KEY_BOOK_PCT, pct)
                putString(KEY_BOOK_COVER, book?.coverUri)
            }
            triggerUpdateAsync(context)
        }

        private val widgetScope = CoroutineScope(kotlinx.coroutines.SupervisorJob() + Dispatchers.IO)
        @Volatile
        private var widgetUpdateJob: kotlinx.coroutines.Job? = null

        private fun triggerUpdateAsync(context: Context) {
            val appCtx = context.applicationContext
            widgetUpdateJob?.cancel()
            widgetUpdateJob = widgetScope.launch {
                val manager = AppWidgetManager.getInstance(appCtx)
                val ids = manager.getAppWidgetIds(ComponentName(appCtx, ShabekiWidgetProvider::class.java))
                if (ids.isNotEmpty()) {
                    pushUpdates(appCtx, manager, ids)
                }
            }
        }

        private fun pushUpdates(context: Context, manager: AppWidgetManager, widgetIds: IntArray) {
            val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val title = prefs.getString(KEY_TRACK_TITLE, null) ?: "Shabeki"
            val artist = prefs.getString(KEY_TRACK_ARTIST, null) ?: "Tap play to resume"
            val mediaUri = prefs.getString(KEY_TRACK_MEDIA_URI, null)
            val artworkUri = prefs.getString(KEY_TRACK_ARTWORK_URI, null) ?: prefs.getString(KEY_BOOK_COVER, null)
            val isPlaying = prefs.getBoolean(KEY_IS_PLAYING, false)
            val bookLabel = prefs.getString(KEY_BOOK_LABEL, null) ?: "Reading room"
            val bookPct = prefs.getInt(KEY_BOOK_PCT, 0).coerceIn(0, 100)

            val coverBmp = decodeSmallCoverBitmap(context, artworkUri, mediaUri)

            val launchPi = PendingIntent.getActivity(
                context,
                10,
                Intent(context, MainActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                },
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            widgetIds.forEach { widgetId ->
                val rv = RemoteViews(context.packageName, R.layout.shabeki_widget).apply {
                    setTextViewText(R.id.widget_title, title)
                    setTextViewText(R.id.widget_artist, artist)
                    setTextViewText(R.id.widget_book_label, bookLabel)
                    setProgressBar(R.id.widget_book_progress, 100, bookPct, false)
                    setImageViewResource(
                        R.id.widget_btn_play,
                        if (isPlaying) android.R.drawable.ic_media_pause else android.R.drawable.ic_media_play
                    )
                    if (coverBmp != null) {
                        setImageViewBitmap(R.id.widget_cover, coverBmp)
                    } else {
                        setImageViewResource(R.id.widget_cover, R.mipmap.ic_launcher)
                    }
                    setOnClickPendingIntent(R.id.widget_root, launchPi)
                    setOnClickPendingIntent(R.id.widget_btn_prev, broadcastPi(context, 11, ACTION_PREV))
                    setOnClickPendingIntent(R.id.widget_btn_play, broadcastPi(context, 12, ACTION_PLAY_PAUSE))
                    setOnClickPendingIntent(R.id.widget_btn_next, broadcastPi(context, 13, ACTION_NEXT))
                }
                manager.updateAppWidget(widgetId, rv)
            }
        }

        private fun broadcastPi(context: Context, reqCode: Int, action: String): PendingIntent {
            val intent = Intent(context, ShabekiWidgetProvider::class.java).apply { this.action = action }
            return PendingIntent.getBroadcast(
                context,
                reqCode,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        }

        private const val WIDGET_COVER_PX = 128
        private const val MAX_REMOTE_COVER_BYTES = 2 * 1024 * 1024

        private fun decodeSmallCoverBitmap(context: Context, artworkUri: String?, mediaUri: String?): Bitmap? {
            if (!artworkUri.isNullOrBlank()) {
                val bmp = runCatching {
                    when {
                        artworkUri.startsWith("http", true) -> {
                            val conn = URL(artworkUri).openConnection().apply {
                                setRequestProperty("User-Agent", SHABEKI_USER_AGENT)
                                connectTimeout = 4000
                                readTimeout = 4000
                            }
                            conn.getInputStream().use { stream ->
                                val bytes = readBoundedBytes(stream, MAX_REMOTE_COVER_BYTES)
                                if (bytes != null) decodeSampledBitmapFromBytes(bytes, WIDGET_COVER_PX, WIDGET_COVER_PX) else null
                            }
                        }
                        artworkUri.startsWith("content://", true) -> {
                            val parsedUri = artworkUri.toUri()
                            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                            context.contentResolver.openInputStream(parsedUri)?.use {
                                BitmapFactory.decodeStream(it, null, bounds)
                            }
                            val sampleSize = calculateInSampleSize(bounds, WIDGET_COVER_PX, WIDGET_COVER_PX)
                            val opts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
                            context.contentResolver.openInputStream(parsedUri)?.use {
                                BitmapFactory.decodeStream(it, null, opts)
                            }
                        }
                        artworkUri.startsWith("file://", true) -> {
                            val path = artworkUri.toUri().path ?: return@runCatching null
                            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                            BitmapFactory.decodeFile(path, bounds)
                            val opts = BitmapFactory.Options().apply {
                                inSampleSize = calculateInSampleSize(bounds, WIDGET_COVER_PX, WIDGET_COVER_PX)
                            }
                            BitmapFactory.decodeFile(path, opts)
                        }
                        else -> null
                    }
                }.getOrNull()
                if (bmp != null) return scaleAndRecycleSource(bmp, WIDGET_COVER_PX)
            }
            if (!mediaUri.isNullOrBlank() && mediaUri.startsWith("content://", true)) {
                val embedded = runCatching {
                    val mmr = MediaMetadataRetriever()
                    try {
                        mmr.setDataSource(context, mediaUri.toUri())
                        mmr.embeddedPicture
                    } finally {
                        mmr.release()
                    }
                }.getOrNull()
                if (embedded != null) {
                    decodeSampledBitmapFromBytes(embedded, WIDGET_COVER_PX, WIDGET_COVER_PX)?.let { decoded ->
                        return scaleAndRecycleSource(decoded, WIDGET_COVER_PX)
                    }
                }
            }
            return null
        }

        private fun readBoundedBytes(stream: InputStream, maxBytes: Int): ByteArray? {
            val out = ByteArrayOutputStream()
            val buf = ByteArray(8192)
            var total = 0
            while (true) {
                val read = stream.read(buf)
                if (read <= 0) break
                total += read
                if (total > maxBytes) return null
                out.write(buf, 0, read)
            }
            return out.toByteArray()
        }

        private fun decodeSampledBitmapFromBytes(bytes: ByteArray, reqWidth: Int, reqHeight: Int): Bitmap? {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
            val opts = BitmapFactory.Options().apply {
                inSampleSize = calculateInSampleSize(bounds, reqWidth, reqHeight)
            }
            return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
        }

        private fun calculateInSampleSize(options: BitmapFactory.Options, reqWidth: Int, reqHeight: Int): Int {
            val height = options.outHeight
            val width = options.outWidth
            var inSampleSize = 1
            if (height > reqHeight || width > reqWidth) {
                val halfHeight = height / 2
                val halfWidth = width / 2
                while (halfHeight / inSampleSize >= reqHeight && halfWidth / inSampleSize >= reqWidth) {
                    inSampleSize *= 2
                }
            }
            return inSampleSize.coerceAtLeast(1)
        }

        private fun scaleAndRecycleSource(src: Bitmap, targetPx: Int): Bitmap {
            if (src.width == targetPx && src.height == targetPx) return src
            val scaled = src.scale(targetPx, targetPx)
            if (scaled !== src) src.recycle()
            return scaled
        }
    }
}
