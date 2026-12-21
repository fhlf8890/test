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
import com.example.data.model.KaraokeDirection
import com.example.data.model.KaraokeTiming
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
        val sweepProgress = resolveSweepProgress(playback, lyricsState, activeLineIndex, positionMs, settings)

        manager.getAppWidgetIds(ComponentName(context, LyricsWidgetProvider::class.java)).forEach { appWidgetId ->
            val minHeightDp = manager.getAppWidgetOptions(appWidgetId)
                ?.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 120) ?: 120
            manager.updateAppWidget(
                appWidgetId,
                buildMainWidget(
                    context, playback, lyricsState, activeLineIndex, positionMs,
                    settings, colors, albumArt, hasNotificationAccess, minHeightDp, sweepProgress,
                ),
            )
        }

        manager.getAppWidgetIds(ComponentName(context, MiniLyricsWidgetProvider::class.java)).forEach { appWidgetId ->
            manager.updateAppWidget(
                appWidgetId,
                buildMiniWidget(
                    context, playback, lyricsState, activeLineIndex,
                    settings, colors, albumArt, hasNotificationAccess, sweepProgress,
                ),
            )
        }

        manager.getAppWidgetIds(ComponentName(context, CompactLyricsWidgetProvider::class.java)).forEach { appWidgetId ->
            manager.updateAppWidget(
                appWidgetId,
                buildCompactWidget(
                    context, playback, lyricsState, activeLineIndex,
                    settings, colors, albumArt, hasNotificationAccess, sweepProgress,
                ),
            )
        }

        manager.getAppWidgetIds(ComponentName(context, StageLyricsWidgetProvider::class.java)).forEach { appWidgetId ->
            manager.updateAppWidget(
                appWidgetId,
                buildStageWidget(
                    context, playback, lyricsState, activeLineIndex, positionMs,
                    settings, colors, albumArt, hasNotificationAccess, sweepProgress,
                ),
            )
        }

        manager.getAppWidgetIds(ComponentName(context, FreeLyricsWidgetProvider::class.java)).forEach { appWidgetId ->
            val options = manager.getAppWidgetOptions(appWidgetId)
            val widthDp = options?.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 250) ?: 250
            val heightDp = options?.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 140)
                ?.takeIf { it > 0 }
                ?: (options?.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 140) ?: 140)
            manager.updateAppWidget(
                appWidgetId,
                buildFreeWidget(
                    context, playback, lyricsState, activeLineIndex, positionMs,
                    settings, colors, albumArt, hasNotificationAccess, widthDp, heightDp, sweepProgress,
                ),
            )
        }
    }

    fun hasAnyWidgets(context: Context): Boolean {
        val manager = AppWidgetManager.getInstance(context)
        val providers = listOf(
            LyricsWidgetProvider::class.java,
            MiniLyricsWidgetProvider::class.java,
            CompactLyricsWidgetProvider::class.java,
            StageLyricsWidgetProvider::class.java,
            FreeLyricsWidgetProvider::class.java,
        )
        return providers.any { manager.getAppWidgetIds(ComponentName(context, it)).isNotEmpty() }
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
        val sweepProgress = resolveSweepProgress(playback, lyricsState, activeLineIndex, positionMs, settings)
        val window = resolveLyricWindow(context, playback, lyricsState, activeLineIndex, hasNotificationAccess, settings.widgetEnabled)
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
                settings.lockTextSize && currentSize >= 19f && minHeightDp < 150 -> 1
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
                sweepProgress = sweepProgress,
                sweepDirection = settings.karaokeDirection,
            )
            if (settings.showProgressBar && playback.hasActiveSession && playback.durationMs > 0L) {
                partial.setProgressBar(R.id.widget_progress, 100, progress, false)
            }
            manager.partiallyUpdateAppWidget(appWidgetId, partial)
        }

        // 4x1 Mini
        val miniSizeSp = if (settings.lockTextSize) currentSize else currentSize.coerceIn(12f, 16f)
        val miniHideMeta = settings.lockTextSize && miniSizeSp >= 18f
        manager.getAppWidgetIds(ComponentName(context, MiniLyricsWidgetProvider::class.java)).forEach { appWidgetId ->
            val partial = RemoteViews(context.packageName, R.layout.widget_lyrics_mini)
            partial.setViewVisibility(R.id.mini_track_meta, if (miniHideMeta) View.GONE else View.VISIBLE)
            applySingleLineLyric(
                context, partial,
                textId = R.id.mini_lyric_current,
                imageId = R.id.mini_lyric_font_image,
                text = window.current,
                fontOption = settings.fontOption,
                fontSizeSp = miniSizeSp,
                colors = colors,
                sweepProgress = sweepProgress,
                sweepDirection = settings.karaokeDirection,
                maxLines = if (miniHideMeta) 2 else 1,
                targetWidthDp = 205f,
            )
            manager.partiallyUpdateAppWidget(appWidgetId, partial)
        }

        // 3x1 Compact
        val compactSizeSp = if (settings.lockTextSize) currentSize else currentSize.coerceIn(12f, 15f)
        manager.getAppWidgetIds(ComponentName(context, CompactLyricsWidgetProvider::class.java)).forEach { appWidgetId ->
            val partial = RemoteViews(context.packageName, R.layout.widget_lyrics_compact)
            applySingleLineLyric(
                context, partial,
                textId = R.id.compact_lyric_current,
                imageId = R.id.compact_lyric_font_image,
                text = window.current,
                fontOption = settings.fontOption,
                fontSizeSp = compactSizeSp,
                colors = colors,
                sweepProgress = sweepProgress,
                sweepDirection = settings.karaokeDirection,
                maxLines = 2,
                targetWidthDp = 175f,
            )
            manager.partiallyUpdateAppWidget(appWidgetId, partial)
        }

        // 4x4 Stage
        manager.getAppWidgetIds(ComponentName(context, StageLyricsWidgetProvider::class.java)).forEach { appWidgetId ->
            val options = manager.getAppWidgetOptions(appWidgetId)
            val widthDp = options?.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 280) ?: 280
            val heightDp = options?.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 280)
                ?.takeIf { it > 0 }
                ?: (options?.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 280) ?: 280)
            val stageCurrentSize = (currentSize + 4f).coerceIn(16f, 26f)
            val stageNearSize = (stageCurrentSize - 4f).coerceAtLeast(12f)
            val stageFarSize = (stageCurrentSize - 6f).coerceAtLeast(11f)
            val availH = (heightDp - (if (settings.showControls) 168 else 112)).coerceAtLeast(120)
            val stageLines = 5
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
                effectiveVisibleLines = stageLines,
                fontOption = settings.fontOption,
                currentSize = stageCurrentSize,
                nearSize = stageNearSize,
                farSize = stageFarSize,
                textAlign = settings.textAlign,
                gravity = gravity,
                colors = colors,
                sweepProgress = sweepProgress,
                sweepDirection = settings.karaokeDirection,
                targetWidthDp = (widthDp - 36).coerceIn(220, 360).toFloat(),
                targetHeightDp = availH.toFloat(),
            )
            if (settings.showProgressBar && playback.hasActiveSession && playback.durationMs > 0L) {
                partial.setProgressBar(R.id.stage_progress, 100, progress, false)
                partial.setTextViewText(R.id.stage_time_pos, LrcParser.formatTime(positionMs))
                partial.setTextViewText(R.id.stage_time_dur, LrcParser.formatTime(playback.durationMs))
            }
            manager.partiallyUpdateAppWidget(appWidgetId, partial)
        }

        // Free Resize (adapts line count & font size to dragged width/height)
        manager.getAppWidgetIds(ComponentName(context, FreeLyricsWidgetProvider::class.java)).forEach { appWidgetId ->
            val options = manager.getAppWidgetOptions(appWidgetId)
            val widthDp = options?.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 250) ?: 250
            val heightDp = options?.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 140)
                ?.takeIf { it > 0 }
                ?: (options?.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 140) ?: 140)
            val spec = computeFreeLayoutSpec(widthDp, heightDp, settings)
            val partial = RemoteViews(context.packageName, R.layout.widget_lyrics_free)
            applyMultiLineLyrics(
                context, partial,
                containerId = R.id.free_lyrics_container,
                imageId = R.id.free_lyrics_font_image,
                prev2Id = R.id.free_lyric_prev2,
                prev1Id = R.id.free_lyric_prev1,
                currentId = R.id.free_lyric_current,
                next1Id = R.id.free_lyric_next1,
                next2Id = R.id.free_lyric_next2,
                window = window,
                effectiveVisibleLines = spec.visibleLines,
                fontOption = settings.fontOption,
                currentSize = spec.currentSizeSp,
                nearSize = (spec.currentSizeSp - 3.5f).coerceAtLeast(10f),
                farSize = (spec.currentSizeSp - 5f).coerceAtLeast(9.5f),
                textAlign = settings.textAlign,
                gravity = gravity,
                colors = colors,
                sweepProgress = sweepProgress,
                sweepDirection = settings.karaokeDirection,
                targetWidthDp = (widthDp - 24).coerceIn(130, 360).toFloat(),
                targetHeightDp = spec.lyricsHeightDp.toFloat(),
            )
            if (spec.showProgress && settings.showProgressBar && playback.hasActiveSession && playback.durationMs > 0L) {
                partial.setProgressBar(R.id.free_progress, 100, progress, false)
                if (spec.showTimestamps) {
                    partial.setTextViewText(R.id.free_time_pos, LrcParser.formatTime(positionMs))
                    partial.setTextViewText(R.id.free_time_dur, LrcParser.formatTime(playback.durationMs))
                }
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
        sweepProgress: Float,
    ): RemoteViews {
        val views = RemoteViews(context.packageName, R.layout.widget_lyrics_main)
        val alphaInt = (settings.backgroundOpacity.coerceIn(0.45f, 1f) * 255).toInt()

        bindBackground(
            views = views,
            bgViewId = R.id.widget_bg,
            fallbackDrawableRes = R.drawable.widget_bg_rounded,
            settings = settings,
            colors = colors,
            albumArt = albumArt,
            shape = AlbumArtBackgroundRenderer.Shape.CARD,
            alphaInt = alphaInt,
        )
        views.setOnClickPendingIntent(R.id.widget_root, rootClickIntent(context, hasNotificationAccess, playback, 1000))

        bindAlbumArt(views, R.id.widget_album_art, settings.showAlbumArt, albumArt)
        views.setTextViewText(R.id.widget_title, resolveTitle(context, playback, settings.widgetEnabled))
        views.setTextViewText(R.id.widget_artist, resolveSubtitle(context, playback, hasNotificationAccess, settings.widgetEnabled))
        views.setTextColor(R.id.widget_title, colors.primaryTextColor)
        views.setTextColor(R.id.widget_artist, colors.mutedTextColor)
        views.setTextViewTextSize(R.id.widget_title, TypedValue.COMPLEX_UNIT_SP, settings.titleSizeSp.coerceIn(11f, 22f))
        views.setTextViewTextSize(R.id.widget_artist, TypedValue.COMPLEX_UNIT_SP, settings.artistSizeSp.coerceIn(9f, 18f))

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

        val window = resolveLyricWindow(context, playback, lyricsState, activeLineIndex, hasNotificationAccess, settings.widgetEnabled)
        val currentSize = settings.fontScaleSp.coerceIn(12f, 22f)
        val effectiveVisibleLines = when {
            minHeightDp < 100 -> 1
            settings.lockTextSize && currentSize >= 19f && minHeightDp < 150 -> 1
            minHeightDp < 150 -> minOf(settings.visibleLines, 3)
            else -> settings.visibleLines
        }
        val gravity = if (settings.textAlign == WidgetTextAlign.CENTER) Gravity.CENTER_HORIZONTAL else Gravity.START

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
            sweepProgress = sweepProgress,
            sweepDirection = settings.karaokeDirection,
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
        sweepProgress: Float,
    ): RemoteViews {
        val views = RemoteViews(context.packageName, R.layout.widget_lyrics_mini)
        val alphaInt = (settings.backgroundOpacity.coerceIn(0.45f, 1f) * 255).toInt()

        bindBackground(
            views = views,
            bgViewId = R.id.mini_widget_bg,
            fallbackDrawableRes = R.drawable.widget_bg_pill,
            settings = settings,
            colors = colors,
            albumArt = albumArt,
            shape = AlbumArtBackgroundRenderer.Shape.PILL,
            alphaInt = alphaInt,
        )
        views.setOnClickPendingIntent(R.id.mini_widget_root, rootClickIntent(context, hasNotificationAccess, playback, 3000))

        bindAlbumArt(views, R.id.mini_album_art, settings.showAlbumArt, albumArt)

        val window = resolveLyricWindow(context, playback, lyricsState, activeLineIndex, hasNotificationAccess, settings.widgetEnabled)
        val miniSizeSp = if (settings.lockTextSize) settings.fontScaleSp.coerceIn(12f, 22f) else settings.fontScaleSp.coerceIn(12f, 16f)
        val miniHideMeta = settings.lockTextSize && miniSizeSp >= 18f
        applySingleLineLyric(
            context, views, R.id.mini_lyric_current, R.id.mini_lyric_font_image,
            window.current, settings.fontOption, miniSizeSp, colors, sweepProgress, settings.karaokeDirection,
            maxLines = if (miniHideMeta) 2 else 1,
            targetWidthDp = 205f,
        )

        val meta = if (playback.hasActiveSession && playback.title.isNotBlank()) {
            listOf(playback.title, playback.artist).filter { it.isNotBlank() }.joinToString(" · ")
        } else {
            context.getString(R.string.widget_idle_title)
        }
        views.setViewVisibility(R.id.mini_track_meta, if (miniHideMeta) View.GONE else View.VISIBLE)
        views.setTextViewText(R.id.mini_track_meta, meta)
        views.setTextColor(R.id.mini_track_meta, colors.mutedTextColor)
        views.setTextViewTextSize(R.id.mini_track_meta, TypedValue.COMPLEX_UNIT_SP, settings.artistSizeSp.coerceIn(9f, 18f))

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
        albumArt: Bitmap?,
        hasNotificationAccess: Boolean,
        sweepProgress: Float,
    ): RemoteViews {
        val views = RemoteViews(context.packageName, R.layout.widget_lyrics_compact)
        val alphaInt = (settings.backgroundOpacity.coerceIn(0.45f, 1f) * 255).toInt()

        bindBackground(
            views = views,
            bgViewId = R.id.compact_widget_bg,
            fallbackDrawableRes = R.drawable.widget_bg_pill,
            settings = settings,
            colors = colors,
            albumArt = albumArt,
            shape = AlbumArtBackgroundRenderer.Shape.PILL,
            alphaInt = alphaInt,
        )
        views.setOnClickPendingIntent(R.id.compact_widget_root, rootClickIntent(context, hasNotificationAccess, playback, 4000))

        val window = resolveLyricWindow(context, playback, lyricsState, activeLineIndex, hasNotificationAccess, settings.widgetEnabled)
        val compactSizeSp = if (settings.lockTextSize) settings.fontScaleSp.coerceIn(12f, 22f) else settings.fontScaleSp.coerceIn(12f, 15f)
        applySingleLineLyric(
            context, views, R.id.compact_lyric_current, R.id.compact_lyric_font_image,
            window.current, settings.fontOption, compactSizeSp, colors, sweepProgress, settings.karaokeDirection,
            maxLines = 2,
            targetWidthDp = 175f,
        )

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
        sweepProgress: Float,
    ): RemoteViews {
        val views = RemoteViews(context.packageName, R.layout.widget_lyrics_stage)
        val alphaInt = (settings.backgroundOpacity.coerceIn(0.45f, 1f) * 255).toInt()

        bindBackground(
            views = views,
            bgViewId = R.id.stage_widget_bg,
            fallbackDrawableRes = R.drawable.widget_bg_rounded,
            settings = settings,
            colors = colors,
            albumArt = albumArt,
            shape = AlbumArtBackgroundRenderer.Shape.SQUARE,
            alphaInt = alphaInt,
        )
        views.setOnClickPendingIntent(R.id.stage_widget_root, rootClickIntent(context, hasNotificationAccess, playback, 5000))

        bindAlbumArt(views, R.id.stage_album_art, settings.showAlbumArt, albumArt)
        views.setTextViewText(R.id.stage_title, resolveTitle(context, playback, settings.widgetEnabled))
        views.setTextViewText(R.id.stage_artist, resolveSubtitle(context, playback, hasNotificationAccess, settings.widgetEnabled))
        views.setTextColor(R.id.stage_title, colors.primaryTextColor)
        views.setTextColor(R.id.stage_artist, colors.mutedTextColor)
        views.setTextViewTextSize(R.id.stage_title, TypedValue.COMPLEX_UNIT_SP, settings.titleSizeSp.coerceIn(11f, 22f))
        views.setTextViewTextSize(R.id.stage_artist, TypedValue.COMPLEX_UNIT_SP, settings.artistSizeSp.coerceIn(9f, 18f))

        val manager = AppWidgetManager.getInstance(context)
        val stageOptions = manager.getAppWidgetIds(ComponentName(context, StageLyricsWidgetProvider::class.java))
            .firstOrNull()?.let { manager.getAppWidgetOptions(it) }
        val widthDp = stageOptions?.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 280) ?: 280
        val heightDp = stageOptions?.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 280)
            ?.takeIf { it > 0 }
            ?: (stageOptions?.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 280) ?: 280)
        val availH = (heightDp - (if (settings.showControls) 168 else 112)).coerceAtLeast(120)
        val stageLines = 5

        val window = resolveLyricWindow(context, playback, lyricsState, activeLineIndex, hasNotificationAccess, settings.widgetEnabled)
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
            effectiveVisibleLines = stageLines,
            fontOption = settings.fontOption,
            currentSize = stageCurrentSize,
            nearSize = (stageCurrentSize - 4f).coerceAtLeast(12f),
            farSize = (stageCurrentSize - 6f).coerceAtLeast(11f),
            textAlign = settings.textAlign,
            gravity = gravity,
            colors = colors,
            sweepProgress = sweepProgress,
            sweepDirection = settings.karaokeDirection,
            targetWidthDp = (widthDp - 36).coerceIn(220, 360).toFloat(),
            targetHeightDp = availH.toFloat(),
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

    private data class FreeLayoutSpec(
        val showHeader: Boolean,
        val showArt: Boolean,
        val showPillPlay: Boolean,
        val showHeaderPlay: Boolean,
        val showBottomControls: Boolean,
        val showProgress: Boolean,
        val showTimestamps: Boolean,
        val visibleLines: Int,
        val currentSizeSp: Float,
        val lyricsHeightDp: Int,
    )

    private fun computeFreeLayoutSpec(
        widthDp: Int,
        heightDp: Int,
        settings: WidgetSettings,
    ): FreeLayoutSpec {
        val baseSize = settings.fontScaleSp.coerceIn(12f, 22f)
        val largeFixed = settings.lockTextSize && baseSize >= 18f
        return when {
            // 1-row pill mode (e.g., 2x1, 3x1, 4x1, 5x1)
            heightDp < 84 -> FreeLayoutSpec(
                showHeader = false,
                showArt = false,
                showPillPlay = settings.showControls && widthDp >= 120 && !(largeFixed && widthDp < 190),
                showHeaderPlay = false,
                showBottomControls = false,
                showProgress = false,
                showTimestamps = false,
                visibleLines = 1,
                currentSizeSp = if (settings.lockTextSize) baseSize else (baseSize - 2f).coerceIn(12f, 16f),
                lyricsHeightDp = (heightDp - 16).coerceAtLeast(32),
            )
            // Medium compact card (e.g., 2x2, 3x2, 4x2)
            heightDp < 165 -> {
                val showHeader = if (largeFixed && settings.showControls) widthDp >= 195 && heightDp >= 135 else true
                val showArt = if (largeFixed) settings.showAlbumArt && widthDp >= 195 else settings.showAlbumArt && widthDp >= 165
                val availH = (heightDp - (if (showHeader) 58 else 20) - (if (settings.showProgressBar) 14 else 0)).coerceAtLeast(48)
                val visibleLines = when {
                    !settings.showControls -> 5
                    largeFixed && (widthDp < 210 || heightDp < 150) -> 1
                    heightDp >= 145 -> maxOf(settings.visibleLines, 3).coerceAtMost(5)
                    heightDp >= 125 -> minOf(settings.visibleLines, 3)
                    else -> 1
                }
                FreeLayoutSpec(
                    showHeader = showHeader,
                    showArt = showArt,
                    showPillPlay = false,
                    showHeaderPlay = settings.showControls && showHeader && widthDp >= 150,
                    showBottomControls = false,
                    showProgress = settings.showProgressBar,
                    showTimestamps = false,
                    visibleLines = visibleLines,
                    currentSizeSp = if (settings.lockTextSize) baseSize else baseSize.coerceIn(13f, 20f),
                    lyricsHeightDp = availH,
                )
            }
            // Tall / roomy card (e.g., 3x3, 4x3)
            heightDp < 250 -> {
                val availH = (heightDp - 66 - (if (settings.showControls) 56 else 0) - (if (settings.showProgressBar) 26 else 0)).coerceAtLeast(96)
                val lines = if (!settings.showControls || availH >= 100) 5 else 3
                FreeLayoutSpec(
                    showHeader = true,
                    showArt = settings.showAlbumArt && widthDp >= 160,
                    showPillPlay = false,
                    showHeaderPlay = false,
                    showBottomControls = settings.showControls,
                    showProgress = settings.showProgressBar,
                    showTimestamps = settings.showProgressBar && widthDp >= 170,
                    visibleLines = lines,
                    currentSizeSp = if (settings.lockTextSize) (baseSize + 2f).coerceAtMost(24f) else (baseSize + 2f).coerceIn(15f, 24f),
                    lyricsHeightDp = availH,
                )
            }
            // Giant full-stage poster (e.g., 4x4, 4x5, 5x5) — clean 5-line balanced layout
            else -> {
                val availH = (heightDp - 70 - (if (settings.showControls) 58 else 0) - (if (settings.showProgressBar) 28 else 0)).coerceAtLeast(150)
                FreeLayoutSpec(
                    showHeader = true,
                    showArt = settings.showAlbumArt,
                    showPillPlay = false,
                    showHeaderPlay = false,
                    showBottomControls = settings.showControls,
                    showProgress = settings.showProgressBar,
                    showTimestamps = settings.showProgressBar,
                    visibleLines = 5,
                    currentSizeSp = (baseSize + 4f).coerceIn(17f, 26f),
                    lyricsHeightDp = availH,
                )
            }
        }
    }

    private fun buildFreeWidget(
        context: Context,
        playback: PlaybackSnapshot,
        lyricsState: LyricsLoadState,
        activeLineIndex: Int,
        positionMs: Long,
        settings: WidgetSettings,
        colors: ResolvedWidgetColors,
        albumArt: Bitmap?,
        hasNotificationAccess: Boolean,
        widthDp: Int,
        heightDp: Int,
        sweepProgress: Float,
    ): RemoteViews {
        val views = RemoteViews(context.packageName, R.layout.widget_lyrics_free)
        val spec = computeFreeLayoutSpec(widthDp, heightDp, settings)
        val alphaInt = (settings.backgroundOpacity.coerceIn(0.45f, 1f) * 255).toInt()

        val bgShape = when {
            heightDp < 84 -> AlbumArtBackgroundRenderer.Shape.PILL
            heightDp < 190 -> AlbumArtBackgroundRenderer.Shape.CARD
            else -> AlbumArtBackgroundRenderer.Shape.SQUARE
        }
        bindBackground(
            views = views,
            bgViewId = R.id.free_widget_bg,
            fallbackDrawableRes = R.drawable.widget_bg_rounded,
            settings = settings,
            colors = colors,
            albumArt = albumArt,
            shape = bgShape,
            alphaInt = alphaInt,
        )
        views.setOnClickPendingIntent(R.id.free_widget_root, rootClickIntent(context, hasNotificationAccess, playback, 6000))

        // Header
        if (spec.showHeader) {
            views.setViewVisibility(R.id.free_header, View.VISIBLE)
            bindAlbumArt(views, R.id.free_album_art, spec.showArt, albumArt)
            views.setTextViewText(R.id.free_title, resolveTitle(context, playback, settings.widgetEnabled))
            views.setTextViewText(R.id.free_artist, resolveSubtitle(context, playback, hasNotificationAccess, settings.widgetEnabled))
            views.setTextColor(R.id.free_title, colors.primaryTextColor)
            views.setTextColor(R.id.free_artist, colors.mutedTextColor)
            views.setTextViewTextSize(R.id.free_title, TypedValue.COMPLEX_UNIT_SP, settings.titleSizeSp.coerceIn(11f, 22f))
            views.setTextViewTextSize(R.id.free_artist, TypedValue.COMPLEX_UNIT_SP, settings.artistSizeSp.coerceIn(9f, 18f))

            if (spec.showHeaderPlay) {
                views.setViewVisibility(R.id.free_header_play_wrap, View.VISIBLE)
                views.setImageViewResource(R.id.free_header_btn_play, if (playback.isPlaying) R.drawable.ic_widget_pause else R.drawable.ic_widget_play)
                views.setInt(R.id.free_header_play_bg, "setColorFilter", colors.accentColor)
                views.setInt(R.id.free_header_btn_play, "setColorFilter", colors.onAccentColor)
                views.setOnClickPendingIntent(R.id.free_header_btn_play, actionIntent(context, ACTION_PLAY_PAUSE, 6002))
            } else {
                views.setViewVisibility(R.id.free_header_play_wrap, View.GONE)
            }
        } else {
            views.setViewVisibility(R.id.free_header, View.GONE)
        }

        // Inline pill play button (1-row mode)
        if (spec.showPillPlay) {
            views.setViewVisibility(R.id.free_pill_play_wrap, View.VISIBLE)
            views.setImageViewResource(R.id.free_pill_btn_play, if (playback.isPlaying) R.drawable.ic_widget_pause else R.drawable.ic_widget_play)
            views.setInt(R.id.free_pill_play_bg, "setColorFilter", colors.accentColor)
            views.setInt(R.id.free_pill_btn_play, "setColorFilter", colors.onAccentColor)
            views.setOnClickPendingIntent(R.id.free_pill_btn_play, actionIntent(context, ACTION_PLAY_PAUSE, 6003))
        } else {
            views.setViewVisibility(R.id.free_pill_play_wrap, View.GONE)
        }

        // Adaptive lyrics area
        val window = resolveLyricWindow(context, playback, lyricsState, activeLineIndex, hasNotificationAccess, settings.widgetEnabled)
        val gravity = if (settings.textAlign == WidgetTextAlign.CENTER) Gravity.CENTER_HORIZONTAL else Gravity.START
        applyMultiLineLyrics(
            context, views,
            containerId = R.id.free_lyrics_container,
            imageId = R.id.free_lyrics_font_image,
            prev2Id = R.id.free_lyric_prev2,
            prev1Id = R.id.free_lyric_prev1,
            currentId = R.id.free_lyric_current,
            next1Id = R.id.free_lyric_next1,
            next2Id = R.id.free_lyric_next2,
            window = window,
            effectiveVisibleLines = spec.visibleLines,
            fontOption = settings.fontOption,
            currentSize = spec.currentSizeSp,
            nearSize = (spec.currentSizeSp - 3.5f).coerceAtLeast(10f),
            farSize = (spec.currentSizeSp - 5f).coerceAtLeast(9.5f),
            textAlign = settings.textAlign,
            gravity = gravity,
            colors = colors,
            sweepProgress = sweepProgress,
            sweepDirection = settings.karaokeDirection,
            targetWidthDp = (widthDp - 24).coerceIn(130, 360).toFloat(),
            targetHeightDp = spec.lyricsHeightDp.toFloat(),
        )

        // Progress bar + optional timestamps
        if (spec.showProgress && playback.hasActiveSession && playback.durationMs > 0L) {
            views.setViewVisibility(R.id.free_progress_group, View.VISIBLE)
            val progress = ((positionMs * 100L) / playback.durationMs).toInt().coerceIn(0, 100)
            views.setProgressBar(R.id.free_progress, 100, progress, false)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                views.setColorStateList(R.id.free_progress, "setProgressTintList", ColorStateList.valueOf(colors.accentColor))
            }
            if (spec.showTimestamps) {
                views.setViewVisibility(R.id.free_timestamps_row, View.VISIBLE)
                views.setTextViewText(R.id.free_time_pos, LrcParser.formatTime(positionMs))
                views.setTextViewText(R.id.free_time_dur, LrcParser.formatTime(playback.durationMs))
                views.setTextColor(R.id.free_time_pos, colors.mutedTextColor)
                views.setTextColor(R.id.free_time_dur, colors.mutedTextColor)
            } else {
                views.setViewVisibility(R.id.free_timestamps_row, View.GONE)
            }
        } else {
            views.setViewVisibility(R.id.free_progress_group, View.GONE)
        }

        // Bottom full controls bar (tall modes)
        if (spec.showBottomControls) {
            views.setViewVisibility(R.id.free_controls_container, View.VISIBLE)
            views.setImageViewResource(R.id.free_btn_play_pause, if (playback.isPlaying) R.drawable.ic_widget_pause else R.drawable.ic_widget_play)
            views.setInt(R.id.free_play_bg, "setColorFilter", colors.accentColor)
            views.setInt(R.id.free_btn_play_pause, "setColorFilter", colors.onAccentColor)
            views.setInt(R.id.free_btn_prev, "setColorFilter", colors.primaryTextColor)
            views.setInt(R.id.free_btn_next, "setColorFilter", colors.primaryTextColor)
            views.setOnClickPendingIntent(R.id.free_btn_prev, actionIntent(context, ACTION_PREV, 6004))
            views.setOnClickPendingIntent(R.id.free_btn_play_pause, actionIntent(context, ACTION_PLAY_PAUSE, 6005))
            views.setOnClickPendingIntent(R.id.free_btn_next, actionIntent(context, ACTION_NEXT, 6006))
        } else {
            views.setViewVisibility(R.id.free_controls_container, View.GONE)
        }
        return views
    }

    private fun resolveSweepProgress(
        playback: PlaybackSnapshot,
        lyricsState: LyricsLoadState,
        activeLineIndex: Int,
        positionMs: Long,
        settings: WidgetSettings,
    ): Float {
        if (!settings.karaokeSweepEnabled) return 1f
        return KaraokeTiming.lineProgress(lyricsState, playback, activeLineIndex, positionMs)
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
        sweepProgress: Float,
        sweepDirection: KaraokeDirection,
        targetWidthDp: Float = 280f,
        targetHeightDp: Float = 0f,
    ) {
        val needsBitmap = fontOption != AppFontOption.SYSTEM || sweepProgress < 0.995f
        if (!needsBitmap) {
            views.setViewVisibility(containerId, View.VISIBLE)
            views.setViewVisibility(imageId, View.GONE)
            views.setTextViewText(currentId, window.current)
            views.setTextColor(currentId, colors.primaryTextColor)
            views.setTextViewTextSize(currentId, TypedValue.COMPLEX_UNIT_SP, currentSize)
            views.setInt(currentId, "setMaxLines", if (effectiveVisibleLines <= 1) 3 else 2)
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
                sweepProgress = sweepProgress,
                sweepDirection = sweepDirection,
                targetWidthDp = targetWidthDp,
                prevLines = window.prevLines,
                nextLines = window.nextLines,
                targetHeightDp = targetHeightDp,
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
        fontSizeSp: Float,
        colors: ResolvedWidgetColors,
        sweepProgress: Float,
        sweepDirection: KaraokeDirection,
        maxLines: Int = 1,
        targetWidthDp: Float = 200f,
    ) {
        val needsBitmap = fontOption != AppFontOption.SYSTEM || sweepProgress < 0.995f
        if (!needsBitmap) {
            views.setViewVisibility(textId, View.VISIBLE)
            views.setViewVisibility(imageId, View.GONE)
            views.setTextViewText(textId, text)
            views.setTextColor(textId, colors.primaryTextColor)
            views.setTextViewTextSize(textId, TypedValue.COMPLEX_UNIT_SP, fontSizeSp)
            views.setInt(textId, "setMaxLines", maxLines.coerceIn(1, 2))
        } else {
            views.setViewVisibility(textId, View.GONE)
            views.setViewVisibility(imageId, View.VISIBLE)
            val bmp = WidgetFontBitmapRenderer.renderMiniLyricBitmap(
                context = context,
                current = text,
                fontOption = fontOption,
                fontSizeSp = fontSizeSp,
                colors = colors,
                sweepProgress = sweepProgress,
                sweepDirection = sweepDirection,
                maxLines = maxLines,
                targetWidthDp = targetWidthDp,
            )
            views.setImageViewBitmap(imageId, bmp)
        }
    }

    private fun bindBackground(
        views: RemoteViews,
        bgViewId: Int,
        fallbackDrawableRes: Int,
        settings: WidgetSettings,
        colors: ResolvedWidgetColors,
        albumArt: Bitmap?,
        shape: AlbumArtBackgroundRenderer.Shape,
        alphaInt: Int,
    ) {
        val photoBg = if (settings.themePreset.usesAlbumPhotoBg) {
            AlbumArtBackgroundRenderer.getBackground(albumArt, shape)
        } else {
            null
        }
        if (photoBg != null) {
            views.setImageViewBitmap(bgViewId, photoBg)
            views.setInt(bgViewId, "setColorFilter", 0)
            views.setInt(bgViewId, "setImageAlpha", alphaInt)
        } else {
            views.setImageViewResource(bgViewId, fallbackDrawableRes)
            views.setInt(bgViewId, "setColorFilter", colors.backgroundColor)
            views.setInt(bgViewId, "setImageAlpha", alphaInt)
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

    private fun resolveTitle(context: Context, playback: PlaybackSnapshot, widgetEnabled: Boolean): String =
        when {
            !widgetEnabled -> context.getString(R.string.widget_paused_title)
            playback.hasActiveSession && playback.title.isNotBlank() -> playback.title
            else -> context.getString(R.string.widget_idle_title)
        }

    private fun resolveSubtitle(
        context: Context,
        playback: PlaybackSnapshot,
        hasNotificationAccess: Boolean,
        widgetEnabled: Boolean,
    ): String = when {
        !widgetEnabled -> context.getString(R.string.widget_paused_subtitle)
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
        val prevLines: List<String> = emptyList(),
        val nextLines: List<String> = emptyList(),
    )

    private fun resolveLyricWindow(
        context: Context,
        playback: PlaybackSnapshot,
        lyricsState: LyricsLoadState,
        activeLineIndex: Int,
        hasNotificationAccess: Boolean,
        widgetEnabled: Boolean,
    ): LyricWindow {
        if (!widgetEnabled) {
            return LyricWindow(current = context.getString(R.string.widget_paused_lyric))
        }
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
                    val prevStart = (safeIdx - 4).coerceAtLeast(0)
                    val nextEnd = (safeIdx + 5).coerceAtMost(lyrics.lines.size)
                    LyricWindow(
                        prev2 = lyrics.lines.getOrNull(safeIdx - 2)?.text,
                        prev1 = lyrics.lines.getOrNull(safeIdx - 1)?.text,
                        current = lyrics.lines[safeIdx].text,
                        next1 = lyrics.lines.getOrNull(safeIdx + 1)?.text,
                        next2 = lyrics.lines.getOrNull(safeIdx + 2)?.text,
                        prevLines = if (safeIdx > 0) lyrics.lines.subList(prevStart, safeIdx).map { it.text } else emptyList(),
                        nextLines = if (safeIdx + 1 < nextEnd) lyrics.lines.subList(safeIdx + 1, nextEnd).map { it.text } else emptyList(),
                    )
                }
            }
        }
    }
}
