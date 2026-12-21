package com.example.media

import android.app.Notification
import android.content.ComponentName
import android.content.Context
import android.content.Intent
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
        attachBestController(controllers, forceNotify = false)
    }

    private val controllerCallback = object : MediaController.Callback() {
        override fun onMetadataChanged(metadata: MediaMetadata?) {
            val pkg = currentController?.packageName.orEmpty()
            PlaybackCoordinator.getInstance(applicationContext).onMetadataChanged(metadata, pkg)
        }

        override fun onPlaybackStateChanged(state: PlaybackState?) {
            val pkg = currentController?.packageName.orEmpty()
            if (state?.state == PlaybackState.STATE_STOPPED || state?.state == PlaybackState.STATE_NONE) {
                // Re-query in case another player took over before reporting empty state
                queryActiveSessions(forceNotify = true)
            } else {
                PlaybackCoordinator.getInstance(applicationContext).onPlaybackStateChanged(state, pkg)
            }
        }

        override fun onSessionDestroyed() {
            queryActiveSessions(forceNotify = true)
        }
    }

    override fun onListenerConnected() {
        super.onListenerConnected()
        activeInstance = this
        val coordinator = PlaybackCoordinator.getInstance(applicationContext)
        coordinator.setListenerConnected(true)
        coordinator.refreshPermissionState()
        registerSessionListener(forceNotify = true)
        coordinator.ensureBackgroundServiceState()
    }

    override fun onListenerDisconnected() {
        super.onListenerDisconnected()
        if (activeInstance === this) activeInstance = null
        unregisterSessionListener()
        val coordinator = PlaybackCoordinator.getInstance(applicationContext)
        coordinator.setListenerConnected(false)
        coordinator.refreshPermissionState()
        requestSystemRebind(applicationContext)
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        super.onTaskRemoved(rootIntent)
        queryActiveSessions(forceNotify = true)
        PlaybackCoordinator.getInstance(applicationContext).ensureBackgroundServiceState()
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        val extras = sbn?.notification?.extras
        val isMediaNotification = extras?.containsKey(Notification.EXTRA_MEDIA_SESSION) == true ||
            sbn?.notification?.category == Notification.CATEGORY_TRANSPORT

        if (isMediaNotification ||
            currentController == null ||
            currentController?.playbackState?.state != PlaybackState.STATE_PLAYING
        ) {
            queryActiveSessions(forceNotify = isMediaNotification)
        }
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification?) {
        if (sbn?.notification?.extras?.containsKey(Notification.EXTRA_MEDIA_SESSION) == true) {
            queryActiveSessions(forceNotify = false)
        }
    }

    override fun onDestroy() {
        if (activeInstance === this) activeInstance = null
        unregisterSessionListener()
        PlaybackCoordinator.getInstance(applicationContext).setListenerConnected(false)
        super.onDestroy()
    }

    private fun registerSessionListener(forceNotify: Boolean) {
        val manager = getSystemService(Context.MEDIA_SESSION_SERVICE) as? MediaSessionManager ?: return
        sessionManager = manager
        val component = ComponentName(this, LyricsNotificationListenerService::class.java)
        try {
            manager.removeOnActiveSessionsChangedListener(sessionsListener)
            manager.addOnActiveSessionsChangedListener(sessionsListener, component)
            val controllers = manager.getActiveSessions(component)
            attachBestController(controllers, forceNotify = forceNotify)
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

    internal fun queryActiveSessions(forceNotify: Boolean) {
        val manager = sessionManager
            ?: (getSystemService(Context.MEDIA_SESSION_SERVICE) as? MediaSessionManager)
            ?: return
        sessionManager = manager
        val component = ComponentName(this, LyricsNotificationListenerService::class.java)
        try {
            attachBestController(manager.getActiveSessions(component), forceNotify = forceNotify)
        } catch (_: SecurityException) {
            PlaybackCoordinator.getInstance(applicationContext).refreshPermissionState()
        }
    }

    private fun attachBestController(controllers: List<MediaController>?, forceNotify: Boolean) {
        // Ignore completely empty dummy sessions when real sessions with track metadata exist
        val best = controllers
            ?.sortedWith(
                compareBy<MediaController>(
                    { controller ->
                        when (controller.playbackState?.state) {
                            PlaybackState.STATE_PLAYING -> 0
                            PlaybackState.STATE_BUFFERING -> 1
                            PlaybackState.STATE_PAUSED -> 2
                            PlaybackState.STATE_CONNECTING -> 3
                            else -> 4
                        }
                    },
                    { controller -> if (hasTrackMetadata(controller)) 0 else 1 },
                )
            )
            ?.firstOrNull()

        val sameToken = best != null && best.sessionToken == currentController?.sessionToken
        if (sameToken && !forceNotify) {
            PlaybackCoordinator.getInstance(applicationContext).onActiveControllerChanged(best)
            return
        }

        try {
            currentController?.unregisterCallback(controllerCallback)
        } catch (_: Exception) {
        }
        currentController = best
        if (best != null) {
            try {
                best.registerCallback(controllerCallback)
            } catch (_: Exception) {
            }
        }
        PlaybackCoordinator.getInstance(applicationContext).onActiveControllerChanged(best)
    }

    private fun hasTrackMetadata(controller: MediaController): Boolean {
        val meta = controller.metadata ?: return false
        val title = meta.getString(MediaMetadata.METADATA_KEY_TITLE)
            ?: meta.getString(MediaMetadata.METADATA_KEY_DISPLAY_TITLE)
        return !title.isNullOrBlank()
    }

    companion object {
        @Volatile
        private var activeInstance: LyricsNotificationListenerService? = null

        fun isConnected(): Boolean = activeInstance != null

        /**
         * Immediately re-queries active media sessions if bound, or asks the OS to rebind the listener
         * if it was killed/disconnected by Android battery management or task removal.
         */
        fun forceResync(context: Context) {
            val instance = activeInstance
            if (instance != null) {
                instance.registerSessionListener(forceNotify = true)
            } else if (PlaybackCoordinator.isNotificationListenerEnabled(context)) {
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
