package com.shabeki.player.audio

import android.Manifest
import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.core.content.ContextCompat
import com.shabeki.player.MainActivity
import com.shabeki.player.R

/**
 * Manages the Android 16+ (API 36+) Promoted Ongoing live notification pill for synced lyrics.
 * Cleanly no-ops on Android 15 and below where status bar live updates do not exist.
 */
class LiveLyricsNotificationManager(private val context: Context) {

    private val notificationManager: NotificationManager? =
        context.getSystemService(NotificationManager::class.java)

    private var channelCreated = false
    private var lastPostedKey: String? = null

    fun update(snapshot: LiveLyricsSnapshot?, trackTitle: String) {
        if (Build.VERSION.SDK_INT < 36) return
        val nm = notificationManager ?: return
        if (snapshot == null || snapshot.chipText.isBlank()) {
            cancel()
            return
        }
        if (!hasPostNotificationPermission(context) || !isPromotedAllowedInternal(nm)) {
            cancel()
            return
        }

        ensureChannel(nm)

        val title = snapshot.currentLine.ifBlank { trackTitle }
        val key = "${snapshot.chipText}|$title|${snapshot.secondaryText}"
        if (key == lastPostedKey) return
        lastPostedKey = key

        val notification = buildPromotedNotification(
            chipText = snapshot.chipText,
            titleText = title,
            subtitleText = snapshot.secondaryText
        )
        runCatching { nm.notify(NOTIFICATION_ID, notification) }
    }

    fun cancel() {
        if (lastPostedKey == null) return
        lastPostedKey = null
        runCatching { notificationManager?.cancel(NOTIFICATION_ID) }
    }

    private fun ensureChannel(nm: NotificationManager) {
        if (channelCreated) return
        val channel = NotificationChannel(
            CHANNEL_ID,
            "Live bar lyrics",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "Shows the current lyric line as a status bar pill on Android 16 and newer."
            setShowBadge(false)
            setSound(null, null)
            enableVibration(false)
        }
        runCatching { nm.createNotificationChannel(channel) }
        channelCreated = true
    }

    @SuppressLint("NewApi")
    private fun isPromotedAllowedInternal(nm: NotificationManager): Boolean =
        runCatching { nm.canPostPromotedNotifications() }.getOrDefault(false)

    @SuppressLint("NewApi")
    private fun buildPromotedNotification(
        chipText: String,
        titleText: String,
        subtitleText: String
    ): Notification {
        val launchIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val contentIntent = PendingIntent.getActivity(
            context,
            NOTIFICATION_ID,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val extras = Bundle().apply {
            putBoolean("android.requestPromotedOngoing", true)
        }

        return Notification.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_monochrome)
            .setContentTitle(titleText)
            .setContentText(subtitleText)
            .setShortCriticalText(chipText)
            .setRequestPromotedOngoing(true)
            .addExtras(extras)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setShowWhen(false)
            .setCategory(Notification.CATEGORY_STATUS)
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .setContentIntent(contentIntent)
            .build()
    }

    companion object {
        const val CHANNEL_ID = "shabeki_live_lyrics"
        const val NOTIFICATION_ID = 4108

        fun isSupported(): Boolean = Build.VERSION.SDK_INT >= 36

        fun hasPostNotificationPermission(context: Context): Boolean {
            if (Build.VERSION.SDK_INT < 33) return true
            return ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        }

        @SuppressLint("NewApi")
        fun canPostPromoted(context: Context): Boolean {
            if (Build.VERSION.SDK_INT < 36) return false
            val nm = context.getSystemService(NotificationManager::class.java) ?: return false
            return runCatching { nm.canPostPromotedNotifications() }.getOrDefault(false)
        }

        fun openPromotionSettings(context: Context) {
            val intent = if (Build.VERSION.SDK_INT >= 36) {
                Intent(Settings.ACTION_APP_NOTIFICATION_PROMOTION_SETTINGS).apply {
                    putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                }
            } else {
                Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                    putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                }
            }
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            runCatching { context.startActivity(intent) }.onFailure {
                val fallback = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                    data = Uri.parse("package:${context.packageName}")
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                runCatching { context.startActivity(fallback) }
            }
        }
    }
}
