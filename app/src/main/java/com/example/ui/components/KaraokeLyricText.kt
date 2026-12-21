package com.example.ui.components

import android.os.SystemClock
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import com.example.data.model.KaraokeDirection
import com.example.data.model.KaraokeTiming
import com.example.data.model.LyricsLoadState
import com.example.data.model.PlaybackSnapshot

/**
 * 60fps progressive karaoke-style sweep text.
 * Computes exact progress directly from elapsed realtime so the highlight glides
 * smoothly across every wrapped line in sync with the active track without spamming IPC.
 */
@Composable
fun rememberSmoothLineProgress(
    playback: PlaybackSnapshot,
    lyricsState: LyricsLoadState,
    activeLineIndex: Int,
    positionMs: Long,
    syncOffsetMs: Long,
    enabled: Boolean,
): Float {
    val staticProgress = remember(playback.hasActiveSession, lyricsState, activeLineIndex, positionMs, enabled) {
        if (!enabled) 1f else KaraokeTiming.lineProgress(lyricsState, playback, activeLineIndex, positionMs)
    }

    var smoothProgress by remember(activeLineIndex, lyricsState, enabled) {
        mutableFloatStateOf(staticProgress)
    }

    LaunchedEffect(
        enabled,
        playback.isPlaying,
        playback.positionMs,
        playback.updatedAtElapsedMs,
        playback.playbackSpeed,
        activeLineIndex,
        lyricsState,
        syncOffsetMs,
    ) {
        if (!enabled) {
            smoothProgress = 1f
            return@LaunchedEffect
        }
        val bounds = KaraokeTiming.activeLineBoundsMs(lyricsState, playback, activeLineIndex)
        if (!playback.hasActiveSession || bounds == null) {
            smoothProgress = 1f
            return@LaunchedEffect
        }
        val (lineStartMs, lineDurationMs) = bounds
        if (!playback.isPlaying) {
            smoothProgress = ((positionMs - lineStartMs).toFloat() / lineDurationMs.toFloat()).coerceIn(0f, 1f)
            return@LaunchedEffect
        }
        while (true) {
            val nowPos = playback.estimatedPositionMs(SystemClock.elapsedRealtime(), syncOffsetMs)
            smoothProgress = ((nowPos - lineStartMs).toFloat() / lineDurationMs.toFloat()).coerceIn(0f, 1f)
            withFrameNanos { /* Wait for next display frame */ }
        }
    }

    return smoothProgress
}

@Composable
fun KaraokeLyricText(
    text: String,
    progress: Float,
    direction: KaraokeDirection,
    litColor: Color,
    dimColor: Color = litColor.copy(alpha = 0.36f),
    style: TextStyle,
    textAlign: TextAlign = TextAlign.Start,
    maxLines: Int = 3,
    overflow: TextOverflow = TextOverflow.Ellipsis,
    modifier: Modifier = Modifier,
) {
    val clamped = progress.coerceIn(0f, 1f)
    if (clamped >= 0.995f) {
        Text(
            text = text,
            color = litColor,
            style = style,
            textAlign = textAlign,
            maxLines = maxLines,
            overflow = overflow,
            modifier = modifier,
        )
        return
    }

    var layoutResult by remember(text, style, textAlign, maxLines) {
        mutableStateOf<TextLayoutResult?>(null)
    }

    Box(modifier = modifier) {
        // Base dimmed lyric layer
        Text(
            text = text,
            color = dimColor,
            style = style,
            textAlign = textAlign,
            maxLines = maxLines,
            overflow = overflow,
            onTextLayout = { layoutResult = it },
        )

        // Progressive lit layer clipped per wrapped line with a gentle soft feather step
        val layout = layoutResult
        Text(
            text = text,
            color = litColor,
            style = style,
            textAlign = textAlign,
            maxLines = maxLines,
            overflow = overflow,
            modifier = Modifier.drawWithContent {
                val res = layout
                if (res == null || res.lineCount <= 0) {
                    drawContent()
                    return@drawWithContent
                }
                val lineWidths = FloatArray(res.lineCount) { i ->
                    (res.getLineRight(i) - res.getLineLeft(i)).coerceAtLeast(1f)
                }
                val totalWidth = lineWidths.sum().coerceAtLeast(1f)
                var remaining = totalWidth * clamped

                for (i in 0 until res.lineCount) {
                    if (remaining <= 0f) break
                    val left = res.getLineLeft(i)
                    val right = res.getLineRight(i)
                    val top = res.getLineTop(i)
                    val bottom = res.getLineBottom(i)
                    val lineW = lineWidths[i]
                    val fillW = remaining.coerceIn(0f, lineW)
                    remaining -= lineW

                    val clipLeft = if (direction == KaraokeDirection.LTR) left else (right - fillW)
                    val clipRight = if (direction == KaraokeDirection.LTR) (left + fillW) else right
                    clipRect(left = clipLeft, top = top, right = clipRight, bottom = bottom) {
                        this@drawWithContent.drawContent()
                    }
                }
            },
        )
    }
}
