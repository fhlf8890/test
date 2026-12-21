package com.example.media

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
import androidx.core.app.NotificationCompat
import com.example.MainActivity
import com.example.R
import com.example.widget.LyricsWidgetRenderer

/**
 * Lightweight foreground sync service (mediaPlayback) that keeps the VerseBar process alive
 * after the user swipes the app away from Recents so home-screen lyrics keep ticking smoothly.
 */
class LyricsSyncService : Service() {

    override fun onCreate() {
        super.onCreate()
        ensureChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                stopForegroundCompat()
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_UPDATE_NOTIFICATION -> {
                val title = intent.getStringExtra(EXTRA_TITLE).orEmpty()
                val subtitle = intent.getStringExtra(EXTRA_SUBTITLE).orEmpty()
                val isPlaying = intent.getBooleanExtra(EXTRA_IS_PLAYING, false)
                promoteToForeground(title, subtitle, isPlaying)
            }
            else -> {
                val coordinator = PlaybackCoordinator.getInstance(applicationContext)
                val snap = coordinator.playback.value
                promoteToForeground(
                    title = if (snap.hasActiveSession) snap.title else "",
                    subtitle = if (snap.hasActiveSession) snap.artist else "",
                    isPlaying = snap.isPlaying,
                )
                coordinator.forceReconnectAndResync()
            }
        }
        return START_STICKY
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        super.onTaskRemoved(rootIntent)
        val coordinator = PlaybackCoordinator.getInstance(applicationContext)
        // Rebind notification listener and push current widget snapshot immediately
        if (PlaybackCoordinator.isNotificationListenerEnabled(applicationContext)) {
            LyricsNotificationListenerService.requestSystemRebind(applicationContext)
            coordinator.attachMediaSessions(forceNotify = true, allowSystemRebind = true)
        }
        coordinator.pushWidgetUpdate()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun promoteToForeground(title: String, subtitle: String, isPlaying: Boolean) {
        val notification = buildNotification(title, subtitle, isPlaying)
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(
                    NOTIFICATION_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK,
                )
            } else {
                startForeground(NOTIFICATION_ID, notification)
            }
        } catch (_: Exception) {
            // Safely ignore ForegroundServiceStartNotAllowedException on restricted OEM states
        }
    }

    private fun buildNotification(title: String, subtitle: String, isPlaying: Boolean): Notification {
        val openIntent = PendingIntent.getActivity(
            this,
            9001,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val contentTitle = when {
            title.isNotBlank() && isPlaying -> title
            title.isNotBlank() -> "$title (Paused)"
            else -> getString(R.string.sync_notif_idle_title)
        }
        val contentText = when {
            subtitle.isNotBlank() && isPlaying -> "$subtitle · ${getString(R.string.sync_notif_live)}"
            subtitle.isNotBlank() -> subtitle
            else -> getString(R.string.sync_notif_idle_body)
        }

        val builder = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_widget_play)
            .setContentTitle(contentTitle)
            .setContentText(contentText)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setContentIntent(openIntent)

        if (title.isNotBlank()) {
            val playPauseIntent = PendingIntent.getBroadcast(
                this,
                9002,
                Intent(this, com.example.widget.WidgetActionReceiver::class.java).apply {
                    action = LyricsWidgetRenderer.ACTION_PLAY_PAUSE
                },
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            builder.addAction(
                if (isPlaying) R.drawable.ic_widget_pause else R.drawable.ic_widget_play,
                getString(R.string.action_play_pause),
                playPauseIntent,
            )
        }

        return builder.build()
    }

    private fun ensureChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            if (manager.getNotificationChannel(CHANNEL_ID) != null) return
            val channel = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.sync_notif_channel_name),
                NotificationManager.IMPORTANCE_LOW,
            ).apply {
                description = getString(R.string.sync_notif_channel_desc)
                setShowBadge(false)
                enableLights(false)
                enableVibration(false)
                setSound(null, null)
            }
            manager.createNotificationChannel(channel)
        }
    }

    @Suppress("DEPRECATION")
    private fun stopForegroundCompat() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            stopForeground(STOP_FOREGROUND_REMOVE)
        } else {
            stopForeground(true)
        }
    }

    companion object {
        private const val CHANNEL_ID = "versebar_live_sync"
        private const val NOTIFICATION_ID = 4101

        const val ACTION_START = "com.example.versebar.SYNC_START"
        const val ACTION_UPDATE_NOTIFICATION = "com.example.versebar.SYNC_UPDATE"
        const val ACTION_STOP = "com.example.versebar.SYNC_STOP"

        const val EXTRA_TITLE = "extra_title"
        const val EXTRA_SUBTITLE = "extra_subtitle"
        const val EXTRA_IS_PLAYING = "extra_is_playing"

        fun startOrUpdate(
            context: Context,
            title: String,
            subtitle: String,
            isPlaying: Boolean,
        ) {
            val intent = Intent(context, LyricsSyncService::class.java).apply {
                action = ACTION_UPDATE_NOTIFICATION
                putExtra(EXTRA_TITLE, title)
                putExtra(EXTRA_SUBTITLE, subtitle)
                putExtra(EXTRA_IS_PLAYING, isPlaying)
            }
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    context.startForegroundService(intent)
                } else {
                    context.startService(intent)
                }
            } catch (_: Exception) {
                // Background start restricted on some OEM states — NotificationListenerService continues running
            }
        }

        fun stop(context: Context) {
            try {
                context.stopService(Intent(context, LyricsSyncService::class.java))
            } catch (_: Exception) {
            }
        }
    }
}
