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
     * Full widget render across all 4 widget sizes (Compact 3×1, Mini 4×1, Lyrics 4×2, Stage 4×4).
     */
    fun updateAllWidgets(
        context: Context,
        playback: PlaybackSnapshot,
        lyricsState: LyricsLoadState,
        activeLineIndex: Int,
        positionMs: Long,
        settings: WidgetSettings,
        albumArt: Bitmap?,
        albumArtColors: ResolvedWidgetColors?,
        hasNotificationAccess: Boolean,
    ) {
        val manager = AppWidgetManager.getInstance(context)
        val colors = settings.themePreset.resolve(context, albumArtColors)

        manager.getAppWidgetIds(ComponentName(context, LyricsWidgetProvider::class.java)).forEach { appWidgetId ->
            val minHeightDp = manager.getAppWidgetOptions(appWidgetId)
                ?.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 120) ?: 120
            manager.updateAppWidget(
                appWidgetId,
                buildMainWidget(
                    context, playback, lyricsState, activeLineIndex, positionMs,
                    settings, colors, albumArt, hasNotificationAccess, minHeightDp,
                ),
            )
        }

        manager.getAppWidgetIds(ComponentName(context, MiniLyricsWidgetProvider::class.java)).forEach { appWidgetId ->
            manager.updateAppWidget(
                appWidgetId,
                buildMiniWidget(
                    context, playback, lyricsState, activeLineIndex,
                    settings, colors, albumArt, hasNotificationAccess,
                ),
            )
        }

        manager.getAppWidgetIds(ComponentName(context, CompactLyricsWidgetProvider::class.java)).forEach { appWidgetId ->
            manager.updateAppWidget(
                appWidgetId,
                buildCompactWidget(
                    context, playback, lyricsState, activeLineIndex,
                    settings, colors, hasNotificationAccess,
                ),
            )
        }

        manager.getAppWidgetIds(ComponentName(context, StageLyricsWidgetProvider::class.java)).forEach { appWidgetId ->
            manager.updateAppWidget(
                appWidgetId,
                buildStageWidget(
                    context, playback, lyricsState, activeLineIndex, positionMs,
                    settings, colors, albumArt, hasNotificationAccess,
                ),
            )
        }
    }

    /**
     * Ultra-fast partial delta update for lyric line flips and progress ticks across all 4 sizes.
     */
    fun partiallyUpdateLyrics(
        context: Context,
        playback: PlaybackSnapshot,
        lyricsState: LyricsLoadState,
        activeLineIndex: Int,
        positionMs: Long,
        settings: WidgetSettings,
        albumArtColors: ResolvedWidgetColors?,
        hasNotificationAccess: Boolean,
    ) {
        val manager = AppWidgetManager.getInstance(context)
        val colors = settings.themePreset.resolve(context, albumArtColors)
        val window = resolveLyricWindow(context, playback, lyricsState, activeLineIndex, hasNotificationAccess)
        val gravity = if (settings.textAlign == WidgetTextAlign.CENTER) Gravity.CENTER_HORIZONTAL else Gravity.START
        val currentSize = settings.fontScaleSp.coerceIn(12f, 22f)
        val nearSize = (currentSize - 3f).coerceAtLeast(10f)
        val farSize = (currentSize - 4f).coerceAtLeast(9.5f)
        val progress = if (playback.durationMs > 0L) ((positionMs * 100L) / playback.durationMs).toInt().coerceIn(0, 100) else 0

        // 4x2 Main
        manager.getAppWidgetIds(ComponentName(context, LyricsWidgetProvider::class.java)).forEach { appWidgetId ->
            val minHeightDp = manager.getAppWidgetOptions(appWidgetId)
                ?.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 120) ?: 120
            val effectiveVisibleLines = when {
                minHeightDp < 100 -> 1
                minHeightDp < 150 -> minOf(settings.visibleLines, 3)
                else -> settings.visibleLines
            }
            val partial = RemoteViews(context.packageName, R.layout.widget_lyrics_main)
            applyMultiLineLyrics(
                context, partial,
                containerId = R.id.widget_lyrics_container,
                imageId = R.id.widget_lyrics_font_image,
                prev2Id = R.id.widget_lyric_prev2,
                prev1Id = R.id.widget_lyric_prev1,
                currentId = R.id.widget_lyric_current,
                next1Id = R.id.widget_lyric_next1,
                next2Id = R.id.widget_lyric_next2,
                window = window,
                effectiveVisibleLines = effectiveVisibleLines,
                fontOption = settings.fontOption,
                currentSize = currentSize,
                nearSize = nearSize,
                farSize = farSize,
                textAlign = settings.textAlign,
                gravity = gravity,
                colors = colors,
            )
            if (settings.showProgressBar && playback.hasActiveSession && playback.durationMs > 0L) {
                partial.setProgressBar(R.id.widget_progress, 100, progress, false)
            }
            manager.partiallyUpdateAppWidget(appWidgetId, partial)
        }

        // 4x1 Mini
        manager.getAppWidgetIds(ComponentName(context, MiniLyricsWidgetProvider::class.java)).forEach { appWidgetId ->
            val partial = RemoteViews(context.packageName, R.layout.widget_lyrics_mini)
            applySingleLineLyric(
                context, partial,
                textId = R.id.mini_lyric_current,
                imageId = R.id.mini_lyric_font_image,
                text = window.current,
                fontOption = settings.fontOption,
                colors = colors,
            )
            manager.partiallyUpdateAppWidget(appWidgetId, partial)
        }

        // 3x1 Compact
        manager.getAppWidgetIds(ComponentName(context, CompactLyricsWidgetProvider::class.java)).forEach { appWidgetId ->
            val partial = RemoteViews(context.packageName, R.layout.widget_lyrics_compact)
            applySingleLineLyric(
                context, partial,
                textId = R.id.compact_lyric_current,
                imageId = R.id.compact_lyric_font_image,
                text = window.current,
                fontOption = settings.fontOption,
                colors = colors,
            )
            manager.partiallyUpdateAppWidget(appWidgetId, partial)
        }

        // 4x4 Stage
        manager.getAppWidgetIds(ComponentName(context, StageLyricsWidgetProvider::class.java)).forEach { appWidgetId ->
            val stageCurrentSize = (currentSize + 4f).coerceIn(16f, 26f)
            val stageNearSize = (stageCurrentSize - 4f).coerceAtLeast(12f)
            val stageFarSize = (stageCurrentSize - 6f).coerceAtLeast(11f)
            val partial = RemoteViews(context.packageName, R.layout.widget_lyrics_stage)
            applyMultiLineLyrics(
                context, partial,
                containerId = R.id.stage_lyrics_container,
                imageId = R.id.stage_lyrics_font_image,
                prev2Id = R.id.stage_lyric_prev2,
                prev1Id = R.id.stage_lyric_prev1,
                currentId = R.id.stage_lyric_current,
                next1Id = R.id.stage_lyric_next1,
                next2Id = R.id.stage_lyric_next2,
                window = window,
                effectiveVisibleLines = 5,
                fontOption = settings.fontOption,
                currentSize = stageCurrentSize,
                nearSize = stageNearSize,
                farSize = stageFarSize,
                textAlign = settings.textAlign,
                gravity = gravity,
                colors = colors,
            )
            if (settings.showProgressBar && playback.hasActiveSession && playback.durationMs > 0L) {
                partial.setProgressBar(R.id.stage_progress, 100, progress, false)
                partial.setTextViewText(R.id.stage_time_pos, LrcParser.formatTime(positionMs))
                partial.setTextViewText(R.id.stage_time_dur, LrcParser.formatTime(playback.durationMs))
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
        views.setOnClickPendingIntent(R.id.widget_root, rootClickIntent(context, hasNotificationAccess, playback, 1000))

        bindAlbumArt(views, R.id.widget_album_art, settings.showAlbumArt, albumArt)
        views.setTextViewText(R.id.widget_title, resolveTitle(context, playback))
        views.setTextViewText(R.id.widget_artist, resolveSubtitle(playback, hasNotificationAccess))
        views.setTextColor(R.id.widget_title, colors.primaryTextColor)
        views.setTextColor(R.id.widget_artist, colors.mutedTextColor)

        if (settings.showControls) {
            views.setViewVisibility(R.id.widget_controls_container, View.VISIBLE)
            views.setImageViewResource(R.id.widget_btn_play_pause, if (playback.isPlaying) R.drawable.ic_widget_pause else R.drawable.ic_widget_play)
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
        val gravity = if (settings.textAlign == WidgetTextAlign.CENTER) Gravity.CENTER_HORIZONTAL else Gravity.START
        val currentSize = settings.fontScaleSp.coerceIn(12f, 22f)

        applyMultiLineLyrics(
            context, views,
            containerId = R.id.widget_lyrics_container,
            imageId = R.id.widget_lyrics_font_image,
            prev2Id = R.id.widget_lyric_prev2,
            prev1Id = R.id.widget_lyric_prev1,
            currentId = R.id.widget_lyric_current,
            next1Id = R.id.widget_lyric_next1,
            next2Id = R.id.widget_lyric_next2,
            window = window,
            effectiveVisibleLines = effectiveVisibleLines,
            fontOption = settings.fontOption,
            currentSize = currentSize,
            nearSize = (currentSize - 3f).coerceAtLeast(10f),
            farSize = (currentSize - 4f).coerceAtLeast(9.5f),
            textAlign = settings.textAlign,
            gravity = gravity,
            colors = colors,
        )

        bindProgress(views, R.id.widget_progress, settings.showProgressBar, playback, positionMs, colors)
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
        views.setOnClickPendingIntent(R.id.mini_widget_root, rootClickIntent(context, hasNotificationAccess, playback, 3000))

        bindAlbumArt(views, R.id.mini_album_art, settings.showAlbumArt, albumArt)

        val window = resolveLyricWindow(context, playback, lyricsState, activeLineIndex, hasNotificationAccess)
        applySingleLineLyric(context, views, R.id.mini_lyric_current, R.id.mini_lyric_font_image, window.current, settings.fontOption, colors)

        val meta = if (playback.hasActiveSession && playback.title.isNotBlank()) {
            listOf(playback.title, playback.artist).filter { it.isNotBlank() }.joinToString(" · ")
        } else {
            context.getString(R.string.widget_idle_title)
        }
        views.setTextViewText(R.id.mini_track_meta, meta)
        views.setTextColor(R.id.mini_track_meta, colors.mutedTextColor)

        views.setImageViewResource(R.id.mini_btn_play_pause, if (playback.isPlaying) R.drawable.ic_widget_pause else R.drawable.ic_widget_play)
        views.setInt(R.id.mini_play_bg, "setColorFilter", colors.accentColor)
        views.setInt(R.id.mini_btn_play_pause, "setColorFilter", colors.onAccentColor)
        views.setOnClickPendingIntent(R.id.mini_btn_play_pause, actionIntent(context, ACTION_PLAY_PAUSE, 3001))
        return views
    }

    private fun buildCompactWidget(
        context: Context,
        playback: PlaybackSnapshot,
        lyricsState: LyricsLoadState,
        activeLineIndex: Int,
        settings: WidgetSettings,
        colors: ResolvedWidgetColors,
        hasNotificationAccess: Boolean,
    ): RemoteViews {
        val views = RemoteViews(context.packageName, R.layout.widget_lyrics_compact)
        val alphaInt = (settings.backgroundOpacity.coerceIn(0.45f, 1f) * 255).toInt()

        views.setInt(R.id.compact_widget_bg, "setColorFilter", colors.backgroundColor)
        views.setInt(R.id.compact_widget_bg, "setImageAlpha", alphaInt)
        views.setOnClickPendingIntent(R.id.compact_widget_root, rootClickIntent(context, hasNotificationAccess, playback, 4000))

        val window = resolveLyricWindow(context, playback, lyricsState, activeLineIndex, hasNotificationAccess)
        applySingleLineLyric(context, views, R.id.compact_lyric_current, R.id.compact_lyric_font_image, window.current, settings.fontOption, colors)

        views.setImageViewResource(R.id.compact_btn_play_pause, if (playback.isPlaying) R.drawable.ic_widget_pause else R.drawable.ic_widget_play)
        views.setInt(R.id.compact_play_bg, "setColorFilter", colors.accentColor)
        views.setInt(R.id.compact_btn_play_pause, "setColorFilter", colors.onAccentColor)
        views.setOnClickPendingIntent(R.id.compact_btn_play_pause, actionIntent(context, ACTION_PLAY_PAUSE, 4001))
        return views
    }

    private fun buildStageWidget(
        context: Context,
        playback: PlaybackSnapshot,
        lyricsState: LyricsLoadState,
        activeLineIndex: Int,
        positionMs: Long,
        settings: WidgetSettings,
        colors: ResolvedWidgetColors,
        albumArt: Bitmap?,
        hasNotificationAccess: Boolean,
    ): RemoteViews {
        val views = RemoteViews(context.packageName, R.layout.widget_lyrics_stage)
        val alphaInt = (settings.backgroundOpacity.coerceIn(0.45f, 1f) * 255).toInt()

        views.setInt(R.id.stage_widget_bg, "setColorFilter", colors.backgroundColor)
        views.setInt(R.id.stage_widget_bg, "setImageAlpha", alphaInt)
        views.setOnClickPendingIntent(R.id.stage_widget_root, rootClickIntent(context, hasNotificationAccess, playback, 5000))

        bindAlbumArt(views, R.id.stage_album_art, settings.showAlbumArt, albumArt)
        views.setTextViewText(R.id.stage_title, resolveTitle(context, playback))
        views.setTextViewText(R.id.stage_artist, resolveSubtitle(playback, hasNotificationAccess))
        views.setTextColor(R.id.stage_title, colors.primaryTextColor)
        views.setTextColor(R.id.stage_artist, colors.mutedTextColor)

        val window = resolveLyricWindow(context, playback, lyricsState, activeLineIndex, hasNotificationAccess)
        val gravity = if (settings.textAlign == WidgetTextAlign.CENTER) Gravity.CENTER_HORIZONTAL else Gravity.START
        val stageCurrentSize = (settings.fontScaleSp + 4f).coerceIn(16f, 26f)

        applyMultiLineLyrics(
            context, views,
            containerId = R.id.stage_lyrics_container,
            imageId = R.id.stage_lyrics_font_image,
            prev2Id = R.id.stage_lyric_prev2,
            prev1Id = R.id.stage_lyric_prev1,
            currentId = R.id.stage_lyric_current,
            next1Id = R.id.stage_lyric_next1,
            next2Id = R.id.stage_lyric_next2,
            window = window,
            effectiveVisibleLines = 5,
            fontOption = settings.fontOption,
            currentSize = stageCurrentSize,
            nearSize = (stageCurrentSize - 4f).coerceAtLeast(12f),
            farSize = (stageCurrentSize - 6f).coerceAtLeast(11f),
            textAlign = settings.textAlign,
            gravity = gravity,
            colors = colors,
        )

        if (settings.showProgressBar && playback.hasActiveSession && playback.durationMs > 0L) {
            views.setViewVisibility(R.id.stage_progress_group, View.VISIBLE)
            val progress = ((positionMs * 100L) / playback.durationMs).toInt().coerceIn(0, 100)
            views.setProgressBar(R.id.stage_progress, 100, progress, false)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                views.setColorStateList(R.id.stage_progress, "setProgressTintList", ColorStateList.valueOf(colors.accentColor))
            }
            views.setTextViewText(R.id.stage_time_pos, LrcParser.formatTime(positionMs))
            views.setTextViewText(R.id.stage_time_dur, LrcParser.formatTime(playback.durationMs))
            views.setTextColor(R.id.stage_time_pos, colors.mutedTextColor)
            views.setTextColor(R.id.stage_time_dur, colors.mutedTextColor)
        } else {
            views.setViewVisibility(R.id.stage_progress_group, View.GONE)
        }

        if (settings.showControls) {
            views.setViewVisibility(R.id.stage_controls_container, View.VISIBLE)
            views.setImageViewResource(R.id.stage_btn_play_pause, if (playback.isPlaying) R.drawable.ic_widget_pause else R.drawable.ic_widget_play)
            views.setInt(R.id.stage_play_bg, "setColorFilter", colors.accentColor)
            views.setInt(R.id.stage_btn_play_pause, "setColorFilter", colors.onAccentColor)
            views.setInt(R.id.stage_btn_prev, "setColorFilter", colors.primaryTextColor)
            views.setInt(R.id.stage_btn_next, "setColorFilter", colors.primaryTextColor)
            views.setOnClickPendingIntent(R.id.stage_btn_prev, actionIntent(context, ACTION_PREV, 5001))
            views.setOnClickPendingIntent(R.id.stage_btn_play_pause, actionIntent(context, ACTION_PLAY_PAUSE, 5002))
            views.setOnClickPendingIntent(R.id.stage_btn_next, actionIntent(context, ACTION_NEXT, 5003))
        } else {
            views.setViewVisibility(R.id.stage_controls_container, View.GONE)
        }
        return views
    }

    private fun applyMultiLineLyrics(
        context: Context,
        views: RemoteViews,
        containerId: Int,
        imageId: Int,
        prev2Id: Int,
        prev1Id: Int,
        currentId: Int,
        next1Id: Int,
        next2Id: Int,
        window: LyricWindow,
        effectiveVisibleLines: Int,
        fontOption: AppFontOption,
        currentSize: Float,
        nearSize: Float,
        farSize: Float,
        textAlign: WidgetTextAlign,
        gravity: Int,
        colors: ResolvedWidgetColors,
    ) {
        if (fontOption == AppFontOption.SYSTEM) {
            views.setViewVisibility(containerId, View.VISIBLE)
            views.setViewVisibility(imageId, View.GONE)
            views.setTextViewText(currentId, window.current)
            views.setTextColor(currentId, colors.primaryTextColor)
            views.setTextViewTextSize(currentId, TypedValue.COMPLEX_UNIT_SP, currentSize)
            views.setInt(currentId, "setGravity", gravity)

            bindOptionalLine(views, prev1Id, window.prev1, effectiveVisibleLines >= 3, colors.mutedTextColor, nearSize, gravity)
            bindOptionalLine(views, next1Id, window.next1, effectiveVisibleLines >= 3, colors.mutedTextColor, nearSize, gravity)
            bindOptionalLine(views, prev2Id, window.prev2, effectiveVisibleLines >= 5, colors.mutedTextColor, farSize, gravity)
            bindOptionalLine(views, next2Id, window.next2, effectiveVisibleLines >= 5, colors.mutedTextColor, farSize, gravity)
        } else {
            views.setViewVisibility(containerId, View.GONE)
            views.setViewVisibility(imageId, View.VISIBLE)
            val bmp = WidgetFontBitmapRenderer.renderMainLyricsBitmap(
                context = context,
                prev2 = window.prev2,
                prev1 = window.prev1,
                current = window.current,
                next1 = window.next1,
                next2 = window.next2,
                visibleLines = effectiveVisibleLines,
                fontOption = fontOption,
                fontSizeSp = currentSize,
                align = textAlign,
                colors = colors,
            )
            views.setImageViewBitmap(imageId, bmp)
        }
    }

    private fun applySingleLineLyric(
        context: Context,
        views: RemoteViews,
        textId: Int,
        imageId: Int,
        text: String,
        fontOption: AppFontOption,
        colors: ResolvedWidgetColors,
    ) {
        if (fontOption == AppFontOption.SYSTEM) {
            views.setViewVisibility(textId, View.VISIBLE)
            views.setViewVisibility(imageId, View.GONE)
            views.setTextViewText(textId, text)
            views.setTextColor(textId, colors.primaryTextColor)
        } else {
            views.setViewVisibility(textId, View.GONE)
            views.setViewVisibility(imageId, View.VISIBLE)
            val bmp = WidgetFontBitmapRenderer.renderMiniLyricBitmap(
                context = context,
                current = text,
                fontOption = fontOption,
                colors = colors,
            )
            views.setImageViewBitmap(imageId, bmp)
        }
    }

    private fun bindAlbumArt(views: RemoteViews, viewId: Int, show: Boolean, albumArt: Bitmap?) {
        if (show) {
            views.setViewVisibility(viewId, View.VISIBLE)
            if (albumArt != null) {
                views.setImageViewBitmap(viewId, albumArt)
            } else {
                views.setImageViewResource(viewId, R.drawable.img_vinyl_placeholder)
            }
        } else {
            views.setViewVisibility(viewId, View.GONE)
        }
    }

    private fun bindProgress(
        views: RemoteViews,
        viewId: Int,
        show: Boolean,
        playback: PlaybackSnapshot,
        positionMs: Long,
        colors: ResolvedWidgetColors,
    ) {
        if (show && playback.hasActiveSession && playback.durationMs > 0L) {
            views.setViewVisibility(viewId, View.VISIBLE)
            val progress = ((positionMs * 100L) / playback.durationMs).toInt().coerceIn(0, 100)
            views.setProgressBar(viewId, 100, progress, false)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                views.setColorStateList(viewId, "setProgressTintList", ColorStateList.valueOf(colors.accentColor))
            }
        } else {
            views.setViewVisibility(viewId, View.GONE)
        }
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

    private fun resolveTitle(context: Context, playback: PlaybackSnapshot): String =
        if (playback.hasActiveSession && playback.title.isNotBlank()) {
            playback.title
        } else {
            context.getString(R.string.widget_idle_title)
        }

    private fun resolveSubtitle(playback: PlaybackSnapshot, hasNotificationAccess: Boolean): String = when {
        playback.isPreview -> "${playback.artist} · Preview"
        playback.hasActiveSession && playback.artist.isNotBlank() -> playback.artist
        !hasNotificationAccess -> "Tap to enable access"
        else -> "VerseBar"
    }

    private fun rootClickIntent(
        context: Context,
        hasNotificationAccess: Boolean,
        playback: PlaybackSnapshot,
        requestCode: Int,
    ): PendingIntent {
        return if (!hasNotificationAccess && !playback.hasActiveSession) {
            PendingIntent.getActivity(
                context,
                requestCode + 1,
                Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
        } else {
            PendingIntent.getActivity(
                context,
                requestCode,
                Intent(context, MainActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                },
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
        }
    }

    private fun actionIntent(context: Context, action: String, requestCode: Int): PendingIntent {
        val intent = Intent(context, WidgetActionReceiver::class.java).apply { this.action = action }
        return PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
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
}
