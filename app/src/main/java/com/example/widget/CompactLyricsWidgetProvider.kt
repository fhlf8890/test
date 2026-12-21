package com.example.widget

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.os.Bundle
import com.example.media.PlaybackCoordinator

class CompactLyricsWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray,
    ) {
        PlaybackCoordinator.getInstance(context).forceReconnectAndResync()
    }

    override fun onAppWidgetOptionsChanged(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetId: Int,
        newOptions: Bundle,
    ) {
        super.onAppWidgetOptionsChanged(context, appWidgetManager, appWidgetId, newOptions)
        PlaybackCoordinator.getInstance(context).pushWidgetUpdate()
    }

    override fun onDisabled(context: Context) {
        super.onDisabled(context)
        PlaybackCoordinator.getInstance(context).ensureBackgroundServiceState()
    }
}
