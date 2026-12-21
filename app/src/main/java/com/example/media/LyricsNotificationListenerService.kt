package com.example.media

import android.app.Notification
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification

/**
 * Lightweight NotificationListenerService bridge.
 *
 * All MediaSessionManager tracking and MediaController callbacks live centrally in
 * [PlaybackCoordinator] so song detection keeps working directly even when MIUI/HyperOS
 * delays or drops [onListenerConnected] after clearing recent apps.
 */
class LyricsNotificationListenerService : NotificationListenerService() {

    override fun onListenerConnected() {
        super.onListenerConnected()
        activeInstance = this
        val coordinator = PlaybackCoordinator.getInstance(applicationContext)
        coordinator.setListenerConnected(true)
        coordinator.refreshPermissionState()
        if (coordinator.settings.value.widgetEnabled) {
            coordinator.attachMediaSessions(forceNotify = true, reregister = true)
            coordinator.ensureBackgroundServiceState()
        }
    }

    override fun onListenerDisconnected() {
        super.onListenerDisconnected()
        if (activeInstance === this) activeInstance = null
        val coordinator = PlaybackCoordinator.getInstance(applicationContext)
        coordinator.setListenerConnected(false)
        coordinator.refreshPermissionState()
        if (coordinator.settings.value.widgetEnabled) {
            requestSystemRebind(applicationContext)
        }
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        super.onTaskRemoved(rootIntent)
        val coordinator = PlaybackCoordinator.getInstance(applicationContext)
        if (!coordinator.settings.value.widgetEnabled) return
        coordinator.attachMediaSessions(forceNotify = true, allowSystemRebind = true)
        coordinator.ensureBackgroundServiceState()
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        val coordinator = PlaybackCoordinator.getInstance(applicationContext)
        if (!coordinator.settings.value.widgetEnabled) return
        val extras = sbn?.notification?.extras
        val isMediaNotification = extras?.containsKey(Notification.EXTRA_MEDIA_SESSION) == true ||
            sbn?.notification?.category == Notification.CATEGORY_TRANSPORT

        if (isMediaNotification || !coordinator.playback.value.isPlaying) {
            coordinator.attachMediaSessions(forceNotify = isMediaNotification)
        }
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification?) {
        val coordinator = PlaybackCoordinator.getInstance(applicationContext)
        if (!coordinator.settings.value.widgetEnabled) return
        if (sbn?.notification?.extras?.containsKey(Notification.EXTRA_MEDIA_SESSION) == true) {
            coordinator.attachMediaSessions(forceNotify = false)
        }
    }

    override fun onDestroy() {
        if (activeInstance === this) activeInstance = null
        PlaybackCoordinator.getInstance(applicationContext).setListenerConnected(false)
        super.onDestroy()
    }

    companion object {
        @Volatile
        private var activeInstance: LyricsNotificationListenerService? = null

        fun isConnected(): Boolean = activeInstance != null

        fun forceResync(context: Context) {
            val coordinator = PlaybackCoordinator.getInstance(context.applicationContext)
            coordinator.attachMediaSessions(
                forceNotify = true,
                allowSystemRebind = true,
                reregister = true,
            )
            if (activeInstance == null && PlaybackCoordinator.isNotificationListenerEnabled(context)) {
                requestSystemRebind(context)
            }
        }

        fun requestSystemRebind(context: Context) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                try {
                    requestRebind(
                        ComponentName(
                            context.applicationContext,
                            LyricsNotificationListenerService::class.java,
                        )
                    )
                } catch (_: Exception) {
                }
            }
        }
    }
}
