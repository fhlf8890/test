package com.example.media

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/**
 * Rebinds the media listener and refreshes home-screen widgets after device reboot
 * or APK update so live lyrics resume automatically without opening VerseBar.
 */
class SystemRestartReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        if (action == Intent.ACTION_BOOT_COMPLETED || action == Intent.ACTION_MY_PACKAGE_REPLACED) {
            val coordinator = PlaybackCoordinator.getInstance(context.applicationContext)
            coordinator.forceReconnectAndResync()
        }
    }
}
