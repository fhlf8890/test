package com.example.media

import android.content.ComponentName
import android.content.Context
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.Build
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification

class LyricsNotificationListenerService : NotificationListenerService() {

    private var sessionManager: MediaSessionManager? = null
    private var currentController: MediaController? = null

    private val sessionsListener = MediaSessionManager.OnActiveSessionsChangedListener { controllers ->
        attachBestController(controllers)
    }

    private val controllerCallback = object : MediaController.Callback() {
        override fun onMetadataChanged(metadata: MediaMetadata?) {
            val pkg = currentController?.packageName.orEmpty()
            PlaybackCoordinator.getInstance(applicationContext).onMetadataChanged(metadata, pkg)
        }

        override fun onPlaybackStateChanged(state: PlaybackState?) {
            val pkg = currentController?.packageName.orEmpty()
            PlaybackCoordinator.getInstance(applicationContext).onPlaybackStateChanged(state, pkg)
        }

        override fun onSessionDestroyed() {
            queryActiveSessions()
        }
    }

    override fun onListenerConnected() {
        super.onListenerConnected()
        PlaybackCoordinator.getInstance(applicationContext).refreshPermissionState()
        registerSessionListener()
    }

    override fun onListenerDisconnected() {
        super.onListenerDisconnected()
        unregisterSessionListener()
        PlaybackCoordinator.getInstance(applicationContext).refreshPermissionState()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            try {
                requestRebind(ComponentName(this, LyricsNotificationListenerService::class.java))
            } catch (_: Exception) {
            }
        }
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        // Re-check sessions if a media app starts posting notifications or controller became stale
        if (currentController == null || currentController?.playbackState?.state != PlaybackState.STATE_PLAYING) {
            queryActiveSessions()
        }
    }

    override fun onDestroy() {
        unregisterSessionListener()
        super.onDestroy()
    }

    private fun registerSessionListener() {
        val manager = getSystemService(Context.MEDIA_SESSION_SERVICE) as? MediaSessionManager ?: return
        sessionManager = manager
        val component = ComponentName(this, LyricsNotificationListenerService::class.java)
        try {
            manager.removeOnActiveSessionsChangedListener(sessionsListener)
            manager.addOnActiveSessionsChangedListener(sessionsListener, component)
            val controllers = manager.getActiveSessions(component)
            attachBestController(controllers)
        } catch (_: SecurityException) {
            PlaybackCoordinator.getInstance(applicationContext).refreshPermissionState()
        }
    }

    private fun unregisterSessionListener() {
        try {
            sessionManager?.removeOnActiveSessionsChangedListener(sessionsListener)
        } catch (_: Exception) {
        }
        try {
            currentController?.unregisterCallback(controllerCallback)
        } catch (_: Exception) {
        }
        currentController = null
    }

    private fun queryActiveSessions() {
        val manager = sessionManager ?: (getSystemService(Context.MEDIA_SESSION_SERVICE) as? MediaSessionManager) ?: return
        val component = ComponentName(this, LyricsNotificationListenerService::class.java)
        try {
            attachBestController(manager.getActiveSessions(component))
        } catch (_: SecurityException) {
        }
    }

    private fun attachBestController(controllers: List<MediaController>?) {
        val best = controllers
            ?.sortedWith(
                compareBy<MediaController>(
                    {
                        when (it.playbackState?.state) {
                            PlaybackState.STATE_PLAYING -> 0
                            PlaybackState.STATE_BUFFERING -> 1
                            PlaybackState.STATE_PAUSED -> 2
                            else -> 3
                        }
                    },
                    { if (it.metadata != null) 0 else 1 },
                )
            )
            ?.firstOrNull()

        if (best?.sessionToken == currentController?.sessionToken && best != null) {
            PlaybackCoordinator.getInstance(applicationContext).onActiveControllerChanged(best)
            return
        }

        try {
            currentController?.unregisterCallback(controllerCallback)
        } catch (_: Exception) {
        }
        currentController = best
        best?.registerCallback(controllerCallback)
        PlaybackCoordinator.getInstance(applicationContext).onActiveControllerChanged(best)
    }
}
