package com.example.widget

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.example.media.PlaybackCoordinator

class WidgetActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val coordinator = PlaybackCoordinator.getInstance(context)
        if (!coordinator.playback.value.hasActiveSession) {
            coordinator.forceReconnectAndResync()
        }
        when (intent.action) {
            LyricsWidgetRenderer.ACTION_PREV -> coordinator.skipPrevious()
            LyricsWidgetRenderer.ACTION_PLAY_PAUSE -> coordinator.togglePlayPause()
            LyricsWidgetRenderer.ACTION_NEXT -> coordinator.skipNext()
        }
    }
}
