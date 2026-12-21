package com.example.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Bitmap
import android.os.Build
import android.provider.Settings
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.RemoteViews
import com.example.MainActivity
import com.example.R
import com.example.data.model.AppFontOption
import com.example.data.model.LyricsLoadState
import com.example.data.model.PlaybackSnapshot
import com.example.data.model.ResolvedWidgetColors
import com.example.data.model.WidgetSettings
import com.example.data.model.WidgetTextAlign
import com.example.data.parser.LrcParser

object LyricsWidgetRenderer {

    const val ACTION_PREV = "com.example.versebar.ACTION_PREV"
    const val ACTION_PLAY_PAUSE = "com.example.versebar.ACTION_PLAY_PAUSE"
    const val ACTION_NEXT = "com.example.versebar.ACTION_NEXT"

    /**
     * Full widget render — called only when track, album art, play state, or style changes.
     */
    fun updateAllWidgets(
        context: Context,
        playback: PlaybackSnapshot,
        lyricsState: LyricsLoadState,
        activeLineIndex: Int,
        positionMs: Long,
        settings: WidgetSettings,
        albumArt: Bitmap?,
        hasNotificationAccess: Boolean,
    ) {
        val manager = AppWidgetManager.getInstance(context)
        val colors = settings.themePreset.resolve(context)

        val mainIds = manager.getAppWidgetIds(ComponentName(context, LyricsWidgetProvider::class.java))
        mainIds.forEach { appWidgetId ->
            val options = manager.getAppWidgetOptions(appWidgetId)
            val minHeightDp = options?.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 120) ?: 120
            val views = buildMainWidget(
                context = context,
                playback = playback,
                lyricsState = lyricsState,
                activeLineIndex = activeLineIndex,
                positionMs = positionMs,
                settings = settings,
                colors = colors,
                albumArt = albumArt,
                hasNotificationAccess = hasNotificationAccess,
                minHeightDp = minHeightDp,
            )
            manager.updateAppWidget(appWidgetId, views)
        }

        val miniIds = manager.getAppWidgetIds(ComponentName(context, MiniLyricsWidgetProvider::class.java))
        miniIds.forEach { appWidgetId ->
            val views = buildMiniWidget(
                context = context,
                playback = playback,
                lyricsState = lyricsState,
                activeLineIndex = activeLineIndex,
                settings = settings,
                colors = colors,
                albumArt = albumArt,
                hasNotificationAccess = hasNotificationAccess,
            )
            manager.updateAppWidget(appWidgetId, views)
        }
    }

    /**
     * Ultra-fast partial delta update — sends ONLY lyric text strings and progress integer
     * via [AppWidgetManager.partiallyUpdateAppWidget] without re-sending album art bitmaps.
     */
    fun partiallyUpdateLyrics(
        context: Context,
        playback: PlaybackSnapshot,
        lyricsState: LyricsLoadState,
        activeLineIndex: Int,
        positionMs: Long,
        settings: WidgetSettings,
        hasNotificationAccess: Boolean,
    ) {
        val manager = AppWidgetManager.getInstance(context)
        val colors = settings.themePreset.resolve(context)
        val window = resolveLyricWindow(context, playback, lyricsState, activeLineIndex, hasNotificationAccess)
        val gravity = if (settings.textAlign == WidgetTextAlign.CENTER) {
            Gravity.CENTER_HORIZONTAL
        } else {
            Gravity.START
        }
        val currentSize = settings.fontScaleSp.coerceIn(12f, 22f)
        val nearSize = (currentSize - 3f).coerceAtLeast(10f)
        val farSize = (currentSize - 4f).coerceAtLeast(9.5f)

        val mainIds = manager.getAppWidgetIds(ComponentName(context, LyricsWidgetProvider::class.java))
        mainIds.forEach { appWidgetId ->
            val options = manager.getAppWidgetOptions(appWidgetId)
            val minHeightDp = options?.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 120) ?: 120
            val effectiveVisibleLines = when {
                minHeightDp < 100 -> 1
                minHeightDp < 150 -> minOf(settings.visibleLines, 3)
                else -> settings.visibleLines
            }
            val partial = RemoteViews(context.packageName, R.layout.widget_lyrics_main)
            if (settings.fontOption == AppFontOption.SYSTEM) {
                partial.setViewVisibility(R.id.widget_lyrics_container, View.VISIBLE)
                partial.setViewVisibility(R.id.widget_lyrics_font_image, View.GONE)
                partial.setTextViewText(R.id.widget_lyric_current, window.current)
                partial.setTextColor(R.id.widget_lyric_current, colors.primaryTextColor)
                partial.setTextViewTextSize(R.id.widget_lyric_current, TypedValue.COMPLEX_UNIT_SP, currentSize)
                partial.setInt(R.id.widget_lyric_current, "setGravity", gravity)

                bindOptionalLine(partial, R.id.widget_lyric_prev1, window.prev1, effectiveVisibleLines >= 3, colors.mutedTextColor, nearSize, gravity)
                bindOptionalLine(partial, R.id.widget_lyric_next1, window.next1, effectiveVisibleLines >= 3, colors.mutedTextColor, nearSize, gravity)
                bindOptionalLine(partial, R.id.widget_lyric_prev2, window.prev2, effectiveVisibleLines >= 5, colors.mutedTextColor, farSize, gravity)
                bindOptionalLine(partial, R.id.widget_lyric_next2, window.next2, effectiveVisibleLines >= 5, colors.mutedTextColor, farSize, gravity)
            } else {
                partial.setViewVisibility(R.id.widget_lyrics_container, View.GONE)
                partial.setViewVisibility(R.id.widget_lyrics_font_image, View.VISIBLE)
                val bmp = WidgetFontBitmapRenderer.renderMainLyricsBitmap(
                    context = context,
                    prev2 = window.prev2,
                    prev1 = window.prev1,
                    current = window.current,
                    next1 = window.next1,
                    next2 = window.next2,
                    visibleLines = effectiveVisibleLines,
                    fontOption = settings.fontOption,
                    fontSizeSp = currentSize,
                    align = settings.textAlign,
                    colors = colors,
                )
                partial.setImageViewBitmap(R.id.widget_lyrics_font_image, bmp)
            }

            if (settings.showProgressBar && playback.hasActiveSession && playback.durationMs > 0L) {
                val progress = ((positionMs * 100L) / playback.durationMs).toInt().coerceIn(0, 100)
                partial.setProgressBar(R.id.widget_progress, 100, progress, false)
            }
            manager.partiallyUpdateAppWidget(appWidgetId, partial)
        }

        val miniIds = manager.getAppWidgetIds(ComponentName(context, MiniLyricsWidgetProvider::class.java))
        miniIds.forEach { appWidgetId ->
            val partial = RemoteViews(context.packageName, R.layout.widget_lyrics_mini)
            if (settings.fontOption == AppFontOption.SYSTEM) {
                partial.setViewVisibility(R.id.mini_lyric_current, View.VISIBLE)
                partial.setViewVisibility(R.id.mini_lyric_font_image, View.GONE)
                partial.setTextViewText(R.id.mini_lyric_current, window.current)
                partial.setTextColor(R.id.mini_lyric_current, colors.primaryTextColor)
            } else {
                partial.setViewVisibility(R.id.mini_lyric_current, View.GONE)
                partial.setViewVisibility(R.id.mini_lyric_font_image, View.VISIBLE)
                val bmp = WidgetFontBitmapRenderer.renderMiniLyricBitmap(
                    context = context,
                    current = window.current,
                    fontOption = settings.fontOption,
                    colors = colors,
                )
                partial.setImageViewBitmap(R.id.mini_lyric_font_image, bmp)
            }
            manager.partiallyUpdateAppWidget(appWidgetId, partial)
        }
    }

    private fun buildMainWidget(
        context: Context,
        playback: PlaybackSnapshot,
        lyricsState: LyricsLoadState,
        activeLineIndex: Int,
        positionMs: Long,
        settings: WidgetSettings,
        colors: ResolvedWidgetColors,
        albumArt: Bitmap?,
        hasNotificationAccess: Boolean,
        minHeightDp: Int,
    ): RemoteViews {
        val views = RemoteViews(context.packageName, R.layout.widget_lyrics_main)
        val alphaInt = (settings.backgroundOpacity.coerceIn(0.45f, 1f) * 255).toInt()

        views.setInt(R.id.widget_bg, "setColorFilter", colors.backgroundColor)
        views.setInt(R.id.widget_bg, "setImageAlpha", alphaInt)

        val rootIntent = if (!hasNotificationAccess && !playback.hasActiveSession) {
            PendingIntent.getActivity(
                context,
                1001,
                Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
        } else {
            openAppIntent(context, 1000)
        }
        views.setOnClickPendingIntent(R.id.widget_root, rootIntent)

        if (settings.showAlbumArt) {
            views.setViewVisibility(R.id.widget_album_art, View.VISIBLE)
            if (albumArt != null) {
                views.setImageViewBitmap(R.id.widget_album_art, albumArt)
            } else {
                views.setImageViewResource(R.id.widget_album_art, R.drawable.img_vinyl_placeholder)
            }
        } else {
            views.setViewVisibility(R.id.widget_album_art, View.GONE)
        }

        val titleText = if (playback.hasActiveSession && playback.title.isNotBlank()) {
            playback.title
        } else {
            context.getString(R.string.widget_idle_title)
        }
        val artistText = when {
            playback.isPreview -> "${playback.artist} · Preview"
            playback.hasActiveSession && playback.artist.isNotBlank() -> playback.artist
            !hasNotificationAccess -> "Tap to enable access"
            else -> "VerseBar"
        }
        views.setTextViewText(R.id.widget_title, titleText)
        views.setTextViewText(R.id.widget_artist, artistText)
        views.setTextColor(R.id.widget_title, colors.primaryTextColor)
        views.setTextColor(R.id.widget_artist, colors.mutedTextColor)

        if (settings.showControls) {
            views.setViewVisibility(R.id.widget_controls_container, View.VISIBLE)
            views.setImageViewResource(
                R.id.widget_btn_play_pause,
                if (playback.isPlaying) R.drawable.ic_widget_pause else R.drawable.ic_widget_play,
            )
            views.setInt(R.id.widget_play_bg, "setColorFilter", colors.accentColor)
            views.setInt(R.id.widget_btn_play_pause, "setColorFilter", colors.onAccentColor)
            views.setInt(R.id.widget_btn_prev, "setColorFilter", colors.primaryTextColor)
            views.setInt(R.id.widget_btn_next, "setColorFilter", colors.primaryTextColor)

            views.setOnClickPendingIntent(R.id.widget_btn_prev, actionIntent(context, ACTION_PREV, 2001))
            views.setOnClickPendingIntent(R.id.widget_btn_play_pause, actionIntent(context, ACTION_PLAY_PAUSE, 2002))
            views.setOnClickPendingIntent(R.id.widget_btn_next, actionIntent(context, ACTION_NEXT, 2003))
        } else {
            views.setViewVisibility(R.id.widget_controls_container, View.GONE)
        }

        val window = resolveLyricWindow(context, playback, lyricsState, activeLineIndex, hasNotificationAccess)
        val effectiveVisibleLines = when {
            minHeightDp < 100 -> 1
            minHeightDp < 150 -> minOf(settings.visibleLines, 3)
            else -> settings.visibleLines
        }

        val gravity = if (settings.textAlign == WidgetTextAlign.CENTER) {
            Gravity.CENTER_HORIZONTAL
        } else {
            Gravity.START
        }

        val currentSize = settings.fontScaleSp.coerceIn(12f, 22f)
        val nearSize = (currentSize - 3f).coerceAtLeast(10f)
        val farSize = (currentSize - 4f).coerceAtLeast(9.5f)

        if (settings.fontOption == AppFontOption.SYSTEM) {
            views.setViewVisibility(R.id.widget_lyrics_container, View.VISIBLE)
            views.setViewVisibility(R.id.widget_lyrics_font_image, View.GONE)
            views.setTextViewText(R.id.widget_lyric_current, window.current)
            views.setTextColor(R.id.widget_lyric_current, colors.primaryTextColor)
            views.setTextViewTextSize(R.id.widget_lyric_current, TypedValue.COMPLEX_UNIT_SP, currentSize)
            views.setInt(R.id.widget_lyric_current, "setGravity", gravity)

            bindOptionalLine(views, R.id.widget_lyric_prev1, window.prev1, effectiveVisibleLines >= 3, colors.mutedTextColor, nearSize, gravity)
            bindOptionalLine(views, R.id.widget_lyric_next1, window.next1, effectiveVisibleLines >= 3, colors.mutedTextColor, nearSize, gravity)
            bindOptionalLine(views, R.id.widget_lyric_prev2, window.prev2, effectiveVisibleLines >= 5, colors.mutedTextColor, farSize, gravity)
            bindOptionalLine(views, R.id.widget_lyric_next2, window.next2, effectiveVisibleLines >= 5, colors.mutedTextColor, farSize, gravity)
        } else {
            views.setViewVisibility(R.id.widget_lyrics_container, View.GONE)
            views.setViewVisibility(R.id.widget_lyrics_font_image, View.VISIBLE)
            val bmp = WidgetFontBitmapRenderer.renderMainLyricsBitmap(
                context = context,
                prev2 = window.prev2,
                prev1 = window.prev1,
                current = window.current,
                next1 = window.next1,
                next2 = window.next2,
                visibleLines = effectiveVisibleLines,
                fontOption = settings.fontOption,
                fontSizeSp = currentSize,
                align = settings.textAlign,
                colors = colors,
            )
            views.setImageViewBitmap(R.id.widget_lyrics_font_image, bmp)
        }

        if (settings.showProgressBar && playback.hasActiveSession && playback.durationMs > 0L) {
            views.setViewVisibility(R.id.widget_progress, View.VISIBLE)
            val progress = ((positionMs * 100L) / playback.durationMs).toInt().coerceIn(0, 100)
            views.setProgressBar(R.id.widget_progress, 100, progress, false)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                views.setColorStateList(
                    R.id.widget_progress,
                    "setProgressTintList",
                    ColorStateList.valueOf(colors.accentColor),
                )
            }
        } else {
            views.setViewVisibility(R.id.widget_progress, View.GONE)
        }

        return views
    }

    private fun buildMiniWidget(
        context: Context,
        playback: PlaybackSnapshot,
        lyricsState: LyricsLoadState,
        activeLineIndex: Int,
        settings: WidgetSettings,
        colors: ResolvedWidgetColors,
        albumArt: Bitmap?,
        hasNotificationAccess: Boolean,
    ): RemoteViews {
        val views = RemoteViews(context.packageName, R.layout.widget_lyrics_mini)
        val alphaInt = (settings.backgroundOpacity.coerceIn(0.45f, 1f) * 255).toInt()

        views.setInt(R.id.mini_widget_bg, "setColorFilter", colors.backgroundColor)
        views.setInt(R.id.mini_widget_bg, "setImageAlpha", alphaInt)
        views.setOnClickPendingIntent(R.id.mini_widget_root, openAppIntent(context, 3000))

        if (settings.showAlbumArt) {
            views.setViewVisibility(R.id.mini_album_art, View.VISIBLE)
            if (albumArt != null) {
                views.setImageViewBitmap(R.id.mini_album_art, albumArt)
            } else {
                views.setImageViewResource(R.id.mini_album_art, R.drawable.img_vinyl_placeholder)
            }
        } else {
            views.setViewVisibility(R.id.mini_album_art, View.GONE)
        }

        val window = resolveLyricWindow(context, playback, lyricsState, activeLineIndex, hasNotificationAccess)
        val meta = if (playback.hasActiveSession && playback.title.isNotBlank()) {
            listOf(playback.title, playback.artist).filter { it.isNotBlank() }.joinToString(" · ")
        } else {
            context.getString(R.string.widget_idle_title)
        }

        if (settings.fontOption == AppFontOption.SYSTEM) {
            views.setViewVisibility(R.id.mini_lyric_current, View.VISIBLE)
            views.setViewVisibility(R.id.mini_lyric_font_image, View.GONE)
            views.setTextViewText(R.id.mini_lyric_current, window.current)
            views.setTextColor(R.id.mini_lyric_current, colors.primaryTextColor)
        } else {
            views.setViewVisibility(R.id.mini_lyric_current, View.GONE)
            views.setViewVisibility(R.id.mini_lyric_font_image, View.VISIBLE)
            val bmp = WidgetFontBitmapRenderer.renderMiniLyricBitmap(
                context = context,
                current = window.current,
                fontOption = settings.fontOption,
                colors = colors,
            )
            views.setImageViewBitmap(R.id.mini_lyric_font_image, bmp)
        }
        views.setTextViewText(R.id.mini_track_meta, meta)
        views.setTextColor(R.id.mini_track_meta, colors.mutedTextColor)

        views.setImageViewResource(
            R.id.mini_btn_play_pause,
            if (playback.isPlaying) R.drawable.ic_widget_pause else R.drawable.ic_widget_play,
        )
        views.setInt(R.id.mini_play_bg, "setColorFilter", colors.accentColor)
        views.setInt(R.id.mini_btn_play_pause, "setColorFilter", colors.onAccentColor)
        views.setOnClickPendingIntent(R.id.mini_btn_play_pause, actionIntent(context, ACTION_PLAY_PAUSE, 3001))

        return views
    }

    private fun bindOptionalLine(
        views: RemoteViews,
        viewId: Int,
        text: String?,
        shouldShow: Boolean,
        color: Int,
        sizeSp: Float,
        gravity: Int,
    ) {
        if (shouldShow && !text.isNullOrBlank()) {
            views.setViewVisibility(viewId, View.VISIBLE)
            views.setTextViewText(viewId, text)
            views.setTextColor(viewId, color)
            views.setTextViewTextSize(viewId, TypedValue.COMPLEX_UNIT_SP, sizeSp)
            views.setInt(viewId, "setGravity", gravity)
        } else {
            views.setViewVisibility(viewId, View.GONE)
        }
    }

    private data class LyricWindow(
        val prev2: String? = null,
        val prev1: String? = null,
        val current: String,
        val next1: String? = null,
        val next2: String? = null,
    )

    private fun resolveLyricWindow(
        context: Context,
        playback: PlaybackSnapshot,
        lyricsState: LyricsLoadState,
        activeLineIndex: Int,
        hasNotificationAccess: Boolean,
    ): LyricWindow {
        if (!playback.hasActiveSession) {
            return if (!hasNotificationAccess) {
                LyricWindow(current = context.getString(R.string.widget_permission_lyric))
            } else {
                LyricWindow(current = context.getString(R.string.widget_idle_lyric))
            }
        }

        return when (lyricsState) {
            is LyricsLoadState.Idle -> LyricWindow(current = context.getString(R.string.widget_idle_lyric))
            is LyricsLoadState.Loading -> LyricWindow(current = context.getString(R.string.widget_loading_lyric))
            is LyricsLoadState.NotFound -> LyricWindow(current = context.getString(R.string.widget_not_found_lyric))
            is LyricsLoadState.Ready -> {
                val lyrics = lyricsState.lyrics
                if (lyrics.instrumental) {
                    LyricWindow(current = "Instrumental")
                } else if (lyrics.lines.isEmpty()) {
                    LyricWindow(current = context.getString(R.string.widget_not_found_lyric))
                } else {
                    val safeIdx = activeLineIndex.coerceIn(0, lyrics.lines.lastIndex)
                    LyricWindow(
                        prev2 = lyrics.lines.getOrNull(safeIdx - 2)?.text,
                        prev1 = lyrics.lines.getOrNull(safeIdx - 1)?.text,
                        current = lyrics.lines[safeIdx].text,
                        next1 = lyrics.lines.getOrNull(safeIdx + 1)?.text,
                        next2 = lyrics.lines.getOrNull(safeIdx + 2)?.text,
                    )
                }
            }
        }
    }

    private fun openAppIntent(context: Context, requestCode: Int): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        return PendingIntent.getActivity(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    private fun actionIntent(context: Context, action: String, requestCode: Int): PendingIntent {
        val intent = Intent(context, WidgetActionReceiver::class.java).apply {
            this.action = action
        }
        return PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    fun formatDurationLabel(positionMs: Long, durationMs: Long): String =
        "${LrcParser.formatTime(positionMs)} / ${LrcParser.formatTime(durationMs)}"
}
