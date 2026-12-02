package com.kissa.player.audio

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import com.kissa.player.KissaApplication
import com.kissa.player.MainActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

class ReadAloudService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var collectorJob: Job? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private var isInForeground = false
    private lateinit var engine: ReadAloudEngine

    override fun onCreate() {
        super.onCreate()
        engine = (application as KissaApplication).container.readAloudEngine
        ensureChannel()
        collectorJob = scope.launch {
            engine.state.collect { state ->
                syncWakeLock(state.isSpeaking)
                if (!state.isActive) {
                    stopForegroundSafely()
                    stopSelf()
                } else {
                    postForegroundNotification(state)
                }
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_TOGGLE_PLAY -> engine.togglePlayPause()
            ACTION_PREV -> engine.previousSentence()
            ACTION_NEXT -> engine.nextSentence()
            ACTION_STOP, ACTION_STOP_SERVICE -> {
                engine.stop()
                if (!isInForeground) {
                    postForegroundNotification(engine.state.value)
                }
                stopForegroundSafely()
                stopSelf()
                return START_NOT_STICKY
            }
        }
        val state = engine.state.value
        if (state.isActive) {
            postForegroundNotification(state)
        } else {
            if (!isInForeground) {
                postForegroundNotification(state)
            }
            stopForegroundSafely()
            stopSelf()
        }
        return START_NOT_STICKY
    }

    private fun stopForegroundSafely() {
        if (isInForeground) {
            runCatching { stopForeground(STOP_FOREGROUND_REMOVE) }
            isInForeground = false
        }
    }

    private fun postForegroundNotification(state: ReadAloudState) {
        val notification = buildNotification(state)
        val started = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(
                    NOTIFICATION_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
                )
            } else {
                startForeground(NOTIFICATION_ID, notification)
            }
            true
        }.getOrDefault(false)
        if (started) {
            isInForeground = true
        }
    }

    private fun buildNotification(state: ReadAloudState): Notification {
        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val contentPending = PendingIntent.getActivity(
            this,
            200,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val playPauseAction = NotificationCompat.Action.Builder(
            if (state.isSpeaking) android.R.drawable.ic_media_pause else android.R.drawable.ic_media_play,
            if (state.isSpeaking) "Pause" else "Play",
            actionPendingIntent(ACTION_TOGGLE_PLAY, 201)
        ).build()

        val prevAction = NotificationCompat.Action.Builder(
            android.R.drawable.ic_media_previous,
            "Previous",
            actionPendingIntent(ACTION_PREV, 202)
        ).build()

        val nextAction = NotificationCompat.Action.Builder(
            android.R.drawable.ic_media_next,
            "Next",
            actionPendingIntent(ACTION_NEXT, 203)
        ).build()

        val stopAction = NotificationCompat.Action.Builder(
            android.R.drawable.ic_menu_close_clear_cancel,
            "Stop",
            actionPendingIntent(ACTION_STOP, 204)
        ).build()

        val excerpt = state.currentSentence?.text?.take(140)
            ?: state.statusMessage
            ?: "Reading aloud"

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setContentTitle(state.bookTitle.ifBlank { "Shabeki Read Aloud" })
            .setContentText(
                buildString {
                    if (state.currentChapterTitle.isNotBlank()) {
                        append(state.currentChapterTitle)
                        append(" · ")
                    }
                    append(excerpt)
                }
            )
            .setStyle(NotificationCompat.BigTextStyle().bigText(excerpt))
            .setContentIntent(contentPending)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setOnlyAlertOnce(true)
            .setOngoing(state.isSpeaking)
            .addAction(prevAction)
            .addAction(playPauseAction)
            .addAction(nextAction)
            .addAction(stopAction)
            .build()
    }

    private fun actionPendingIntent(action: String, reqCode: Int): PendingIntent {
        val intent = Intent(this, ReadAloudService::class.java).apply { this.action = action }
        return PendingIntent.getService(
            this,
            reqCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun ensureChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Read Aloud",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Controls for reading books aloud"
                setShowBadge(false)
            }
            nm.createNotificationChannel(channel)
        }
    }

    private fun syncWakeLock(active: Boolean) {
        if (active) {
            if (wakeLock == null) {
                val pm = getSystemService(Context.POWER_SERVICE) as? PowerManager
                wakeLock = pm?.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "shabeki:ReadAloudWake")?.apply {
                    setReferenceCounted(false)
                }
            }
            if (wakeLock?.isHeld == false) {
                runCatching { wakeLock?.acquire(4 * 60 * 60 * 1000L) }
            }
        } else if (wakeLock?.isHeld == true) {
            runCatching { wakeLock?.release() }
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        collectorJob?.cancel()
        syncWakeLock(false)
        scope.cancel()
        super.onDestroy()
    }

    companion object {
        private const val CHANNEL_ID = "shabeki_read_aloud"
        private const val NOTIFICATION_ID = 4102
        const val ACTION_UPDATE = "com.sabeki.player.READ_ALOUD_UPDATE"
        const val ACTION_TOGGLE_PLAY = "com.sabeki.player.READ_ALOUD_TOGGLE"
        const val ACTION_PREV = "com.sabeki.player.READ_ALOUD_PREV"
        const val ACTION_NEXT = "com.sabeki.player.READ_ALOUD_NEXT"
        const val ACTION_STOP = "com.sabeki.player.READ_ALOUD_STOP"
        const val ACTION_STOP_SERVICE = "com.sabeki.player.READ_ALOUD_STOP_SERVICE"
    }
}
