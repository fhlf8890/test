package com.example.ui.components

import android.graphics.Bitmap
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.model.LyricsLoadState
import com.example.data.model.PlaybackSnapshot
import com.example.data.model.ResolvedWidgetColors
import com.example.data.model.WidgetSettings
import com.example.data.model.WidgetSizePreset
import com.example.data.model.WidgetTextAlign
import com.example.data.parser.LrcParser
import com.example.ui.theme.TimestampMonoFamily
import com.example.ui.theme.resolveFontFamily

@Composable
fun WidgetPreviewCard(
    playback: PlaybackSnapshot,
    lyricsState: LyricsLoadState,
    activeLineIndex: Int,
    positionMs: Long,
    settings: WidgetSettings,
    albumArt: Bitmap?,
    albumArtColors: ResolvedWidgetColors?,
    hasNotificationAccess: Boolean,
    sizePreset: WidgetSizePreset = WidgetSizePreset.MAIN,
    freeWidthCells: Int = 4,
    freeHeightCells: Int = 2,
    onPrevious: () -> Unit,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val backdropTop = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.72f)
    val backdropBottom = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
    val sweepProgress = rememberSmoothLineProgress(
        playback = playback,
        lyricsState = lyricsState,
        activeLineIndex = activeLineIndex,
        positionMs = positionMs,
        syncOffsetMs = settings.syncOffsetMs,
        enabled = settings.karaokeSweepEnabled,
    )

    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(28.dp))
            .background(Brush.linearGradient(colors = listOf(backdropTop, backdropBottom)))
            .padding(horizontal = 16.dp, vertical = 20.dp),
        contentAlignment = Alignment.Center,
    ) {
        when (sizePreset) {
            WidgetSizePreset.COMPACT -> CompactWidgetPreviewBody(
                playback = playback,
                lyricsState = lyricsState,
                activeLineIndex = activeLineIndex,
                settings = settings,
                albumArt = albumArt,
                albumArtColors = albumArtColors,
                hasNotificationAccess = hasNotificationAccess,
                sweepProgress = sweepProgress,
                onPlayPause = onPlayPause,
            )

            WidgetSizePreset.MINI -> MiniWidgetPreviewBody(
                playback = playback,
                lyricsState = lyricsState,
                activeLineIndex = activeLineIndex,
                settings = settings,
                albumArt = albumArt,
                albumArtColors = albumArtColors,
                hasNotificationAccess = hasNotificationAccess,
                sweepProgress = sweepProgress,
                onPlayPause = onPlayPause,
            )

            WidgetSizePreset.MAIN -> MainWidgetPreviewBody(
                playback = playback,
                lyricsState = lyricsState,
                activeLineIndex = activeLineIndex,
                positionMs = positionMs,
                settings = settings,
                albumArt = albumArt,
                albumArtColors = albumArtColors,
                hasNotificationAccess = hasNotificationAccess,
                sweepProgress = sweepProgress,
                onPrevious = onPrevious,
                onPlayPause = onPlayPause,
                onNext = onNext,
            )

            WidgetSizePreset.STAGE -> StageWidgetPreviewBody(
                playback = playback,
                lyricsState = lyricsState,
                activeLineIndex = activeLineIndex,
                positionMs = positionMs,
                settings = settings,
                albumArt = albumArt,
                albumArtColors = albumArtColors,
                hasNotificationAccess = hasNotificationAccess,
                sweepProgress = sweepProgress,
                onPrevious = onPrevious,
                onPlayPause = onPlayPause,
                onNext = onNext,
            )

            WidgetSizePreset.FREE -> {
                val widthFraction = when (freeWidthCells.coerceIn(2, 5)) {
                    2 -> 0.56f
                    3 -> 0.78f
                    4 -> 0.94f
                    else -> 1f
                }
                Box(
                    modifier = Modifier.fillMaxWidth(widthFraction),
                    contentAlignment = Alignment.Center,
                ) {
                    when {
                        freeHeightCells <= 1 && freeWidthCells <= 3 -> CompactWidgetPreviewBody(
                            playback = playback,
                            lyricsState = lyricsState,
                            activeLineIndex = activeLineIndex,
                            settings = settings,
                            albumArt = albumArt,
                            albumArtColors = albumArtColors,
                            hasNotificationAccess = hasNotificationAccess,
                            sweepProgress = sweepProgress,
                            onPlayPause = onPlayPause,
                        )
                        freeHeightCells <= 1 -> MiniWidgetPreviewBody(
                            playback = playback,
                            lyricsState = lyricsState,
                            activeLineIndex = activeLineIndex,
                            settings = settings,
                            albumArt = albumArt,
                            albumArtColors = albumArtColors,
                            hasNotificationAccess = hasNotificationAccess,
                            sweepProgress = sweepProgress,
                            onPlayPause = onPlayPause,
                        )
                        freeHeightCells <= 2 -> MainWidgetPreviewBody(
                            playback = playback,
                            lyricsState = lyricsState,
                            activeLineIndex = activeLineIndex,
                            positionMs = positionMs,
                            settings = settings,
                            albumArt = albumArt,
                            albumArtColors = albumArtColors,
                            hasNotificationAccess = hasNotificationAccess,
                            sweepProgress = sweepProgress,
                            compactCard = freeWidthCells <= 2 && freeHeightCells <= 2,
                            onPrevious = onPrevious,
                            onPlayPause = onPlayPause,
                            onNext = onNext,
                        )
                        else -> StageWidgetPreviewBody(
                            playback = playback,
                            lyricsState = lyricsState,
                            activeLineIndex = activeLineIndex,
                            positionMs = positionMs,
                            settings = settings,
                            albumArt = albumArt,
                            albumArtColors = albumArtColors,
                            hasNotificationAccess = hasNotificationAccess,
                            sweepProgress = sweepProgress,
                            onPrevious = onPrevious,
                            onPlayPause = onPlayPause,
                            onNext = onNext,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CompactWidgetPreviewBody(
    playback: PlaybackSnapshot,
    lyricsState: LyricsLoadState,
    activeLineIndex: Int,
    settings: WidgetSettings,
    albumArt: Bitmap?,
    albumArtColors: ResolvedWidgetColors?,
    hasNotificationAccess: Boolean,
    sweepProgress: Float,
    onPlayPause: () -> Unit,
) {
    val context = LocalContext.current
    val resolved = settings.themePreset.resolve(context, albumArtColors)
    val bgColor = Color(resolved.backgroundColor).copy(alpha = settings.backgroundOpacity.coerceIn(0.45f, 1f))
    val primaryColor = Color(resolved.primaryTextColor)
    val accentColor = Color(resolved.accentColor)
    val onAccentColor = Color(resolved.onAccentColor)
    val previewLines = resolvePreviewLines(playback, lyricsState, activeLineIndex, hasNotificationAccess)
    val photoBg = if (settings.themePreset.usesAlbumPhotoBg && albumArt != null) {
        com.example.widget.AlbumArtBackgroundRenderer.getBackground(albumArt, com.example.widget.AlbumArtBackgroundRenderer.Shape.PILL)
    } else null

    val compactFontSp = if (settings.lockTextSize) settings.fontScaleSp.coerceIn(12f, 22f) else settings.fontScaleSp.coerceIn(12f, 15f)
    Box(
        modifier = Modifier
            .fillMaxWidth(0.76f)
            .clip(RoundedCornerShape(24.dp))
            .background(bgColor)
            .border(1.dp, primaryColor.copy(alpha = if (resolved.isLight) 0.08f else 0.1f), RoundedCornerShape(24.dp))
            .testTag("compact_widget_preview"),
    ) {
        if (photoBg != null) {
            Image(
                bitmap = photoBg.asImageBitmap(),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                alpha = settings.backgroundOpacity.coerceIn(0.45f, 1f),
                modifier = Modifier.matchParentSize(),
            )
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 14.dp, top = 7.dp, bottom = 7.dp, end = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            AnimatedContent(
                targetState = previewLines.current,
                transitionSpec = { fadeIn() togetherWith fadeOut() },
                modifier = Modifier.weight(1f),
                label = "compact_lyric_line",
            ) { line ->
            KaraokeLyricText(
                text = line,
                progress = if (line == previewLines.current) sweepProgress else 0f,
                direction = settings.karaokeDirection,
                litColor = primaryColor,
                style = MaterialTheme.typography.bodyMedium.copy(
                    fontFamily = resolveFontFamily(settings.fontOption),
                    fontSize = compactFontSp.sp,
                    lineHeight = (compactFontSp + 4f).sp,
                    fontWeight = FontWeight.Bold,
                ),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        IconButton(onClick = onPlayPause) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(RoundedCornerShape(11.dp))
                    .background(accentColor),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = if (playback.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                    contentDescription = stringResource(R.string.action_play_pause),
                    tint = onAccentColor,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
        }
    }
}

@Composable
private fun MainWidgetPreviewBody(
    playback: PlaybackSnapshot,
    lyricsState: LyricsLoadState,
    activeLineIndex: Int,
    positionMs: Long,
    settings: WidgetSettings,
    albumArt: Bitmap?,
    albumArtColors: ResolvedWidgetColors?,
    hasNotificationAccess: Boolean,
    sweepProgress: Float,
    compactCard: Boolean = false,
    onPrevious: () -> Unit,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
) {
    val context = LocalContext.current
    val resolved = settings.themePreset.resolve(context, albumArtColors)
    val bgColor = Color(resolved.backgroundColor).copy(alpha = settings.backgroundOpacity.coerceIn(0.45f, 1f))
    val primaryColor = Color(resolved.primaryTextColor)
    val mutedColor = Color(resolved.mutedTextColor)
    val accentColor = Color(resolved.accentColor)
    val onAccentColor = Color(resolved.onAccentColor)
    val textAlign = if (settings.textAlign == WidgetTextAlign.CENTER) TextAlign.Center else TextAlign.Start
    val horizontalAlignment = if (settings.textAlign == WidgetTextAlign.CENTER) Alignment.CenterHorizontally else Alignment.Start
    val previewLines = resolvePreviewLines(playback, lyricsState, activeLineIndex, hasNotificationAccess)
    val lyricFont = resolveFontFamily(settings.fontOption)
    val hideHeaderForLargeText = compactCard && settings.lockTextSize && settings.fontScaleSp >= 18f && settings.showControls
    val previewVisibleLines = when {
        compactCard && !settings.showControls -> 5
        hideHeaderForLargeText -> 1
        else -> settings.visibleLines
    }
    val photoBg = if (settings.themePreset.usesAlbumPhotoBg && albumArt != null) {
        com.example.widget.AlbumArtBackgroundRenderer.getBackground(
            albumArt,
            if (compactCard) com.example.widget.AlbumArtBackgroundRenderer.Shape.SQUARE else com.example.widget.AlbumArtBackgroundRenderer.Shape.CARD,
        )
    } else null

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(28.dp))
            .background(bgColor)
            .border(1.dp, primaryColor.copy(alpha = if (resolved.isLight) 0.08f else 0.1f), RoundedCornerShape(28.dp))
            .testTag("main_widget_preview"),
    ) {
        if (photoBg != null) {
            Image(
                bitmap = photoBg.asImageBitmap(),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                alpha = settings.backgroundOpacity.coerceIn(0.45f, 1f),
                modifier = Modifier.matchParentSize(),
            )
        }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
        ) {
        if (!hideHeaderForLargeText) {
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                if (settings.showAlbumArt && !compactCard) {
                    WidgetAlbumArt(albumArt, Color(resolved.surfaceColor), accentColor, sizeDp = 42, cornerDp = 12)
                    Spacer(modifier = Modifier.width(12.dp))
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (playback.hasActiveSession && playback.title.isNotBlank()) playback.title else stringResource(R.string.widget_idle_title),
                        color = primaryColor,
                        style = MaterialTheme.typography.titleSmall.copy(
                            fontSize = settings.titleSizeSp.sp,
                            fontWeight = FontWeight.SemiBold,
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = when {
                            playback.isPreview -> "${playback.artist} · Preview"
                            playback.hasActiveSession && playback.artist.isNotBlank() -> playback.artist
                            !hasNotificationAccess -> "Tap to allow access"
                            else -> "VerseBar"
                        },
                        color = mutedColor,
                        style = MaterialTheme.typography.bodyMedium.copy(fontSize = settings.artistSizeSp.sp),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (settings.showControls && !compactCard) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = onPrevious, modifier = Modifier.testTag("widget_preview_prev")) {
                            Icon(Icons.Rounded.SkipPrevious, stringResource(R.string.action_previous), tint = primaryColor, modifier = Modifier.size(20.dp))
                        }
                        IconButton(onClick = onPlayPause, modifier = Modifier.testTag("widget_preview_play_pause")) {
                            Box(
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(RoundedCornerShape(13.dp))
                                    .background(accentColor),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = if (playback.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                    contentDescription = stringResource(R.string.action_play_pause),
                                    tint = onAccentColor,
                                    modifier = Modifier.size(21.dp),
                                )
                            }
                        }
                        IconButton(onClick = onNext, modifier = Modifier.testTag("widget_preview_next")) {
                            Icon(Icons.Rounded.SkipNext, stringResource(R.string.action_next), tint = primaryColor, modifier = Modifier.size(20.dp))
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 4.dp),
            horizontalAlignment = horizontalAlignment,
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            if (previewVisibleLines >= 5 && !previewLines.prev2.isNullOrBlank()) {
                Text(previewLines.prev2, color = mutedColor.copy(alpha = 0.45f), fontFamily = lyricFont, fontSize = (settings.fontScaleSp - 4f).coerceAtLeast(10f).sp, textAlign = textAlign, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.fillMaxWidth())
            }
            if (previewVisibleLines >= 3 && !previewLines.prev1.isNullOrBlank()) {
                Text(previewLines.prev1, color = mutedColor.copy(alpha = 0.72f), fontFamily = lyricFont, fontSize = (settings.fontScaleSp - 3f).coerceAtLeast(11f).sp, textAlign = textAlign, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.fillMaxWidth())
            }
            AnimatedContent(
                targetState = previewLines.current,
                transitionSpec = {
                    (fadeIn(spring(stiffness = Spring.StiffnessMedium)) + slideInVertically { it / 4 }) togetherWith
                        (fadeOut(spring(stiffness = Spring.StiffnessMedium)) + slideOutVertically { -it / 4 })
                },
                label = "active_lyric_line",
            ) { currentLine ->
                KaraokeLyricText(
                    text = currentLine,
                    progress = if (currentLine == previewLines.current) sweepProgress else 0f,
                    direction = settings.karaokeDirection,
                    litColor = primaryColor,
                    style = MaterialTheme.typography.bodyLarge.copy(
                        fontFamily = lyricFont,
                        fontSize = settings.fontScaleSp.sp,
                        lineHeight = (settings.fontScaleSp + 5f).sp,
                        fontWeight = FontWeight.Bold,
                    ),
                    textAlign = textAlign,
                    maxLines = if (hideHeaderForLargeText) 3 else 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            if (previewVisibleLines >= 3 && !previewLines.next1.isNullOrBlank()) {
                Text(previewLines.next1, color = mutedColor.copy(alpha = 0.72f), fontFamily = lyricFont, fontSize = (settings.fontScaleSp - 3f).coerceAtLeast(11f).sp, textAlign = textAlign, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.fillMaxWidth())
            }
            if (previewVisibleLines >= 5 && !previewLines.next2.isNullOrBlank()) {
                Text(previewLines.next2, color = mutedColor.copy(alpha = 0.45f), fontFamily = lyricFont, fontSize = (settings.fontScaleSp - 4f).coerceAtLeast(10f).sp, textAlign = textAlign, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.fillMaxWidth())
            }
        }

        if (settings.showProgressBar) {
            Spacer(modifier = Modifier.height(10.dp))
            WidgetProgressTrack(playback, positionMs, primaryColor, accentColor)
        }
        }
    }
}

@Composable
private fun StageWidgetPreviewBody(
    playback: PlaybackSnapshot,
    lyricsState: LyricsLoadState,
    activeLineIndex: Int,
    positionMs: Long,
    settings: WidgetSettings,
    albumArt: Bitmap?,
    albumArtColors: ResolvedWidgetColors?,
    hasNotificationAccess: Boolean,
    sweepProgress: Float,
    onPrevious: () -> Unit,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
) {
    val context = LocalContext.current
    val resolved = settings.themePreset.resolve(context, albumArtColors)
    val bgColor = Color(resolved.backgroundColor).copy(alpha = settings.backgroundOpacity.coerceIn(0.45f, 1f))
    val primaryColor = Color(resolved.primaryTextColor)
    val mutedColor = Color(resolved.mutedTextColor)
    val accentColor = Color(resolved.accentColor)
    val onAccentColor = Color(resolved.onAccentColor)
    val textAlign = if (settings.textAlign == WidgetTextAlign.CENTER) TextAlign.Center else TextAlign.Start
    val horizontalAlignment = if (settings.textAlign == WidgetTextAlign.CENTER) Alignment.CenterHorizontally else Alignment.Start
    val previewLines = resolvePreviewLines(playback, lyricsState, activeLineIndex, hasNotificationAccess)
    val lyricFont = resolveFontFamily(settings.fontOption)
    val stageSize = (settings.fontScaleSp + 3f).coerceIn(15f, 24f)
    val photoBg = if (settings.themePreset.usesAlbumPhotoBg && albumArt != null) {
        com.example.widget.AlbumArtBackgroundRenderer.getBackground(
            albumArt,
            com.example.widget.AlbumArtBackgroundRenderer.Shape.SQUARE,
        )
    } else null

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(28.dp))
            .background(bgColor)
            .border(1.dp, primaryColor.copy(alpha = if (resolved.isLight) 0.08f else 0.1f), RoundedCornerShape(28.dp))
            .testTag("stage_widget_preview"),
    ) {
        if (photoBg != null) {
            Image(
                bitmap = photoBg.asImageBitmap(),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                alpha = settings.backgroundOpacity.coerceIn(0.45f, 1f),
                modifier = Modifier.matchParentSize(),
            )
        }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 18.dp),
        ) {
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            if (settings.showAlbumArt) {
                WidgetAlbumArt(albumArt, Color(resolved.surfaceColor), accentColor, sizeDp = 54, cornerDp = 14)
                Spacer(modifier = Modifier.width(14.dp))
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (playback.hasActiveSession && playback.title.isNotBlank()) playback.title else stringResource(R.string.widget_idle_title),
                    color = primaryColor,
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontSize = settings.titleSizeSp.sp,
                        fontWeight = FontWeight.Bold,
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = when {
                        playback.isPreview -> "${playback.artist} · Preview"
                        playback.hasActiveSession && playback.artist.isNotBlank() -> playback.artist
                        !hasNotificationAccess -> "Tap to allow access"
                        else -> "VerseBar Stage"
                    },
                    color = mutedColor,
                    style = MaterialTheme.typography.bodyMedium.copy(fontSize = settings.artistSizeSp.sp),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = horizontalAlignment,
            verticalArrangement = Arrangement.spacedBy(7.dp),
        ) {
            if (!previewLines.prev2.isNullOrBlank()) {
                Text(previewLines.prev2, color = mutedColor.copy(alpha = 0.42f), fontFamily = lyricFont, fontSize = (stageSize - 6f).coerceAtLeast(11f).sp, textAlign = textAlign, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.fillMaxWidth())
            }
            if (!previewLines.prev1.isNullOrBlank()) {
                Text(previewLines.prev1, color = mutedColor.copy(alpha = 0.72f), fontFamily = lyricFont, fontSize = (stageSize - 4f).coerceAtLeast(12f).sp, textAlign = textAlign, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.fillMaxWidth())
            }
            AnimatedContent(
                targetState = previewLines.current,
                transitionSpec = {
                    (fadeIn(spring(stiffness = Spring.StiffnessMedium)) + slideInVertically { it / 4 }) togetherWith
                        (fadeOut(spring(stiffness = Spring.StiffnessMedium)) + slideOutVertically { -it / 4 })
                },
                label = "stage_lyric_line",
            ) { currentLine ->
                KaraokeLyricText(
                    text = currentLine,
                    progress = if (currentLine == previewLines.current) sweepProgress else 0f,
                    direction = settings.karaokeDirection,
                    litColor = primaryColor,
                    style = MaterialTheme.typography.headlineSmall.copy(
                        fontFamily = lyricFont,
                        fontSize = stageSize.sp,
                        lineHeight = (stageSize + 6f).sp,
                        fontWeight = FontWeight.Bold,
                    ),
                    textAlign = textAlign,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            if (!previewLines.next1.isNullOrBlank()) {
                Text(previewLines.next1, color = mutedColor.copy(alpha = 0.72f), fontFamily = lyricFont, fontSize = (stageSize - 4f).coerceAtLeast(12f).sp, textAlign = textAlign, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.fillMaxWidth())
            }
            if (!previewLines.next2.isNullOrBlank()) {
                Text(previewLines.next2, color = mutedColor.copy(alpha = 0.42f), fontFamily = lyricFont, fontSize = (stageSize - 6f).coerceAtLeast(11f).sp, textAlign = textAlign, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.fillMaxWidth())
            }
        }

        if (settings.showProgressBar) {
            Spacer(modifier = Modifier.height(16.dp))
            WidgetProgressTrack(playback, positionMs, primaryColor, accentColor)
            Spacer(modifier = Modifier.height(4.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(LrcParser.formatTime(positionMs), color = mutedColor, fontFamily = TimestampMonoFamily, fontSize = 11.sp)
                Text(LrcParser.formatTime(playback.durationMs), color = mutedColor, fontFamily = TimestampMonoFamily, fontSize = 11.sp)
            }
        }

        if (settings.showControls) {
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onPrevious) {
                    Icon(Icons.Rounded.SkipPrevious, stringResource(R.string.action_previous), tint = primaryColor, modifier = Modifier.size(26.dp))
                }
                Spacer(modifier = Modifier.width(14.dp))
                IconButton(onClick = onPlayPause) {
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(accentColor),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = if (playback.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = stringResource(R.string.action_play_pause),
                            tint = onAccentColor,
                            modifier = Modifier.size(26.dp),
                        )
                    }
                }
                Spacer(modifier = Modifier.width(14.dp))
                IconButton(onClick = onNext) {
                    Icon(Icons.Rounded.SkipNext, stringResource(R.string.action_next), tint = primaryColor, modifier = Modifier.size(26.dp))
                }
            }
        }
        }
    }
}

@Composable
private fun MiniWidgetPreviewBody(
    playback: PlaybackSnapshot,
    lyricsState: LyricsLoadState,
    activeLineIndex: Int,
    settings: WidgetSettings,
    albumArt: Bitmap?,
    albumArtColors: ResolvedWidgetColors?,
    hasNotificationAccess: Boolean,
    sweepProgress: Float,
    onPlayPause: () -> Unit,
) {
    val context = LocalContext.current
    val resolved = settings.themePreset.resolve(context, albumArtColors)
    val bgColor = Color(resolved.backgroundColor).copy(alpha = settings.backgroundOpacity.coerceIn(0.45f, 1f))
    val primaryColor = Color(resolved.primaryTextColor)
    val mutedColor = Color(resolved.mutedTextColor)
    val accentColor = Color(resolved.accentColor)
    val onAccentColor = Color(resolved.onAccentColor)
    val previewLines = resolvePreviewLines(playback, lyricsState, activeLineIndex, hasNotificationAccess)
    val photoBg = if (settings.themePreset.usesAlbumPhotoBg && albumArt != null) {
        com.example.widget.AlbumArtBackgroundRenderer.getBackground(
            albumArt,
            com.example.widget.AlbumArtBackgroundRenderer.Shape.PILL,
        )
    } else null

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(bgColor)
            .border(1.dp, primaryColor.copy(alpha = if (resolved.isLight) 0.08f else 0.1f), RoundedCornerShape(24.dp))
            .testTag("mini_widget_preview"),
    ) {
        if (photoBg != null) {
            Image(
                bitmap = photoBg.asImageBitmap(),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                alpha = settings.backgroundOpacity.coerceIn(0.45f, 1f),
                modifier = Modifier.matchParentSize(),
            )
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
        if (settings.showAlbumArt) {
            WidgetAlbumArt(albumArt, Color(resolved.surfaceColor), accentColor, sizeDp = 38, cornerDp = 11)
            Spacer(modifier = Modifier.width(10.dp))
        }
        val miniFontSp = if (settings.lockTextSize) settings.fontScaleSp.coerceIn(12f, 22f) else settings.fontScaleSp.coerceIn(12f, 16f)
        val miniHideMeta = settings.lockTextSize && miniFontSp >= 18f
        Column(modifier = Modifier.weight(1f)) {
            AnimatedContent(
                targetState = previewLines.current,
                transitionSpec = { fadeIn() togetherWith fadeOut() },
                label = "mini_lyric_line",
            ) { line ->
                KaraokeLyricText(
                    text = line,
                    progress = if (line == previewLines.current) sweepProgress else 0f,
                    direction = settings.karaokeDirection,
                    litColor = primaryColor,
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontFamily = resolveFontFamily(settings.fontOption),
                        fontSize = miniFontSp.sp,
                        lineHeight = (miniFontSp + 4f).sp,
                        fontWeight = FontWeight.Bold,
                    ),
                    maxLines = if (miniHideMeta) 2 else 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (!miniHideMeta) {
                Text(
                    text = if (playback.hasActiveSession && playback.title.isNotBlank()) {
                        listOf(playback.title, playback.artist).filter { it.isNotBlank() }.joinToString(" · ")
                    } else stringResource(R.string.widget_idle_title),
                    color = mutedColor,
                    fontSize = settings.artistSizeSp.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        IconButton(onClick = onPlayPause, modifier = Modifier.testTag("mini_preview_play_pause")) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(accentColor),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = if (playback.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                    contentDescription = stringResource(R.string.action_play_pause),
                    tint = onAccentColor,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
        }
    }
}

@Composable
private fun WidgetProgressTrack(
    playback: PlaybackSnapshot,
    positionMs: Long,
    primaryColor: Color,
    accentColor: Color,
) {
    val targetProgress = if (playback.hasActiveSession && playback.durationMs > 0L) {
        (positionMs.toFloat() / playback.durationMs.toFloat()).coerceIn(0f, 1f)
    } else 0f
    val animatedProgress by animateFloatAsState(
        targetValue = targetProgress,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "widget_progress",
    )
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(4.dp)
            .clip(RoundedCornerShape(6.dp))
            .background(primaryColor.copy(alpha = 0.14f)),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth(animatedProgress.coerceAtLeast(0.02f))
                .height(4.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(accentColor),
        )
    }
}

@Composable
private fun WidgetAlbumArt(
    albumArt: Bitmap?,
    surfaceColor: Color,
    iconColor: Color,
    sizeDp: Int,
    cornerDp: Int,
) {
    Box(
        modifier = Modifier
            .size(sizeDp.dp)
            .clip(RoundedCornerShape(cornerDp.dp))
            .background(surfaceColor),
        contentAlignment = Alignment.Center,
    ) {
        if (albumArt != null) {
            Image(
                bitmap = albumArt.asImageBitmap(),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            Icon(
                imageVector = Icons.Rounded.MusicNote,
                contentDescription = null,
                tint = iconColor,
                modifier = Modifier.size((sizeDp * 0.5f).dp),
            )
        }
    }
}

private data class PreviewLineWindow(
    val prev2: String? = null,
    val prev1: String? = null,
    val current: String,
    val next1: String? = null,
    val next2: String? = null,
)

@Composable
private fun resolvePreviewLines(
    playback: PlaybackSnapshot,
    lyricsState: LyricsLoadState,
    activeLineIndex: Int,
    hasNotificationAccess: Boolean,
): PreviewLineWindow {
    if (!playback.hasActiveSession) {
        val text = if (!hasNotificationAccess) {
            stringResource(R.string.widget_permission_lyric)
        } else {
            stringResource(R.string.widget_idle_lyric)
        }
        return PreviewLineWindow(
            prev2 = "Choose Compact, Mini, Lyrics, or Stage",
            prev1 = "Synced live from your player",
            current = text,
            next1 = "Colors adapt to wallpaper or album art",
            next2 = "Fine-tune timing with Sync offset",
        )
    }
    return when (lyricsState) {
        is LyricsLoadState.Idle -> PreviewLineWindow(current = stringResource(R.string.widget_idle_lyric))
        is LyricsLoadState.Loading -> PreviewLineWindow(current = stringResource(R.string.widget_loading_lyric))
        is LyricsLoadState.NotFound -> PreviewLineWindow(current = stringResource(R.string.widget_not_found_lyric))
        is LyricsLoadState.Ready -> {
            val lyrics = lyricsState.lyrics
            if (lyrics.instrumental) {
                PreviewLineWindow(current = "Instrumental")
            } else if (lyrics.lines.isEmpty()) {
                PreviewLineWindow(current = stringResource(R.string.widget_not_found_lyric))
            } else {
                val safeIdx = activeLineIndex.coerceIn(0, lyrics.lines.lastIndex)
                PreviewLineWindow(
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
