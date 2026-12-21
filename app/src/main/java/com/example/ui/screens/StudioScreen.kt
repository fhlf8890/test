package com.example.ui.screens

import android.graphics.Bitmap
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.SyncProblem
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.FastForward
import androidx.compose.material.icons.rounded.FastRewind
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LargeTopAppBar
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.LyricsLoadState
import com.example.data.model.PlaybackSnapshot
import com.example.data.model.ResolvedWidgetColors
import com.example.data.model.WidgetSettings
import com.example.data.model.WidgetSizePreset
import com.example.data.parser.LrcParser
import com.example.ui.components.KaraokeLyricText
import com.example.ui.components.WidgetPreviewCard
import com.example.ui.components.rememberSmoothLineProgress
import com.example.ui.theme.StatusGreen
import java.util.Locale
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StudioScreen(
    playback: PlaybackSnapshot,
    lyricsState: LyricsLoadState,
    activeLineIndex: Int,
    positionMs: Long,
    settings: WidgetSettings,
    albumArt: Bitmap?,
    albumArtColors: ResolvedWidgetColors?,
    hasNotificationAccess: Boolean,
    isListenerConnected: Boolean,
    onGrantAccess: () -> Unit,
    onReconnect: () -> Unit,
    onPinWidget: (WidgetSizePreset) -> Unit,
    onStartPreview: () -> Unit,
    onStopPreview: () -> Unit,
    onPrevious: () -> Unit,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onRetryLyrics: () -> Unit,
    onUpdateSettings: ((WidgetSettings) -> WidgetSettings) -> Unit,
    modifier: Modifier = Modifier,
) {
    var selectedSize by remember { mutableStateOf(WidgetSizePreset.MAIN) }
    val freeWidthCells = settings.freeWidthCells.coerceIn(2, 5)
    val freeHeightCells = settings.freeHeightCells.coerceIn(1, 5)
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    val sweepProgress = rememberSmoothLineProgress(
        playback = playback,
        lyricsState = lyricsState,
        activeLineIndex = activeLineIndex,
        positionMs = positionMs,
        syncOffsetMs = settings.syncOffsetMs,
        enabled = settings.karaokeSweepEnabled,
    )

    Column(
        modifier = modifier
            .fillMaxSize()
            .nestedScroll(scrollBehavior.nestedScrollConnection),
    ) {
        LargeTopAppBar(
            title = {
                Text(
                    text = stringResource(R.string.app_name),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            },
            actions = {
                StatusBadge(
                    isEnabled = settings.widgetEnabled,
                    isConnected = hasNotificationAccess,
                    isBound = isListenerConnected,
                    isPreview = playback.isPreview,
                    isPlaying = playback.isPlaying,
                    modifier = Modifier.padding(end = 16.dp),
                )
            },
            scrollBehavior = scrollBehavior,
            colors = TopAppBarDefaults.largeTopAppBarColors(
                containerColor = MaterialTheme.colorScheme.background,
                scrolledContainerColor = MaterialTheme.colorScheme.surfaceContainer,
            ),
        )

        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // Master On/Off Battery-Saving Switch
            item {
                LiveSyncPowerCard(
                    enabled = settings.widgetEnabled,
                    onToggle = { enabled ->
                        onUpdateSettings { it.copy(widgetEnabled = enabled) }
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            // Permission Banner (Android Settings Style)
            item {
                AnimatedVisibility(visible = !hasNotificationAccess && settings.widgetEnabled) {
                    PermissionBanner(
                        onGrantAccess = onGrantAccess,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }

            // Reconnect banner if access is granted but OS temporarily detached the listener
            item {
                AnimatedVisibility(visible = settings.widgetEnabled && hasNotificationAccess && !isListenerConnected && !playback.isPreview) {
                    ReconnectBanner(
                        onReconnect = onReconnect,
                        onOpenSettings = onGrantAccess,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }

            // 5-size widget switcher (Compact, Mini, Lyrics, Stage, Free)
            item {
                LazyRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("widget_size_switcher"),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(WidgetSizePreset.entries) { preset ->
                        FilterChip(
                            selected = selectedSize == preset,
                            onClick = { selectedSize = preset },
                            label = {
                                Text(
                                    text = if (preset == WidgetSizePreset.FREE) preset.label else preset.dimensions,
                                    maxLines = 1,
                                )
                            },
                            modifier = Modifier.testTag("preview_toggle_${preset.id}"),
                        )
                    }
                }
            }

            // Live Material You / Album Art Widget Preview
            item {
                WidgetPreviewCard(
                    playback = playback,
                    lyricsState = lyricsState,
                    activeLineIndex = activeLineIndex,
                    positionMs = positionMs,
                    settings = settings,
                    albumArt = albumArt,
                    albumArtColors = albumArtColors,
                    hasNotificationAccess = hasNotificationAccess,
                    sizePreset = selectedSize,
                    freeWidthCells = freeWidthCells,
                    freeHeightCells = freeHeightCells,
                    onPrevious = onPrevious,
                    onPlayPause = onPlayPause,
                    onNext = onNext,
                )
            }

            // Interactive Width/Height sliders when previewing the Free Resize widget
            if (selectedSize == WidgetSizePreset.FREE) {
                item {
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    text = stringResource(R.string.free_width_label),
                                    style = MaterialTheme.typography.labelLarge,
                                )
                                Text(
                                    text = "$freeWidthCells cells",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                            }
                            Slider(
                                value = freeWidthCells.toFloat(),
                                onValueChange = { v ->
                                    val snapped = v.roundToInt().coerceIn(2, 5)
                                    onUpdateSettings { it.copy(freeWidthCells = snapped) }
                                },
                                valueRange = 2f..5f,
                                steps = 2,
                                modifier = Modifier.testTag("free_width_slider"),
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    text = stringResource(R.string.free_height_label),
                                    style = MaterialTheme.typography.labelLarge,
                                )
                                Text(
                                    text = "$freeHeightCells cells",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                            }
                            Slider(
                                value = freeHeightCells.toFloat(),
                                onValueChange = { v ->
                                    val snapped = v.roundToInt().coerceIn(1, 5)
                                    onUpdateSettings { it.copy(freeHeightCells = snapped) }
                                },
                                valueRange = 1f..5f,
                                steps = 3,
                                modifier = Modifier.testTag("free_height_slider"),
                            )
                            Text(
                                text = stringResource(R.string.free_resize_hint),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }

            // Primary Action Pills
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Button(
                        onClick = { onPinWidget(selectedSize) },
                        modifier = Modifier
                            .weight(1f)
                            .height(50.dp)
                            .testTag("pin_widget_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Add,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (selectedSize == WidgetSizePreset.FREE) {
                                "Add $freeWidthCells×$freeHeightCells"
                            } else {
                                "Add ${selectedSize.label}"
                            },
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }

                    if (playback.isPreview) {
                        FilledTonalButton(
                            onClick = onStopPreview,
                            modifier = Modifier
                                .height(50.dp)
                                .testTag("stop_preview_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Stop,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(stringResource(R.string.action_stop_preview), maxLines = 1)
                        }
                    } else {
                        FilledTonalButton(
                            onClick = onStartPreview,
                            modifier = Modifier
                                .height(50.dp)
                                .testTag("try_preview_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.PlayArrow,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(stringResource(R.string.action_try_preview), maxLines = 1)
                        }
                    }
                }
            }

            // Quick Live Sync Nudge Strip (fixes Bluetooth / player delay right from Home)
            if (playback.hasActiveSession) {
                item {
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Column {
                                Text(
                                    text = stringResource(R.string.style_sync_offset),
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                Text(
                                    text = formatOffset(settings.syncOffsetMs),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                            }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(2.dp),
                            ) {
                                IconButton(
                                    onClick = {
                                        onUpdateSettings {
                                            it.copy(syncOffsetMs = (it.syncOffsetMs - 200L).coerceIn(-2000L, 2000L))
                                        }
                                    },
                                    modifier = Modifier.testTag("quick_offset_minus"),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.FastRewind,
                                        contentDescription = "Delay lyrics slightly",
                                    )
                                }
                                AssistChip(
                                    onClick = { onUpdateSettings { it.copy(syncOffsetMs = 0L) } },
                                    label = { Text(stringResource(R.string.action_reset)) },
                                    modifier = Modifier.testTag("quick_offset_reset"),
                                )
                                IconButton(
                                    onClick = {
                                        onUpdateSettings {
                                            it.copy(syncOffsetMs = (it.syncOffsetMs + 200L).coerceIn(-2000L, 2000L))
                                        }
                                    },
                                    modifier = Modifier.testTag("quick_offset_plus"),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.FastForward,
                                        contentDescription = "Advance lyrics slightly",
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Section Header
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 4.dp, end = 4.dp, top = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = stringResource(R.string.studio_synced_sheet),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    if (playback.hasActiveSession && playback.durationMs > 0L) {
                        Text(
                            text = "${LrcParser.formatTime(positionMs)} / ${LrcParser.formatTime(playback.durationMs)}",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            // Lyrics Card / List
            when (lyricsState) {
                is LyricsLoadState.Idle -> {
                    item {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(24.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(24.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(52.dp)
                                        .clip(CircleShape)
                                        .background(MaterialTheme.colorScheme.secondaryContainer),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.GraphicEq,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                        modifier = Modifier.size(26.dp),
                                    )
                                }
                                Text(
                                    text = stringResource(R.string.widget_idle_lyric),
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                Text(
                                    text = stringResource(R.string.studio_no_lyrics_body),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }

                is LyricsLoadState.Loading -> {
                    item {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(24.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(20.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(14.dp),
                            ) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(22.dp),
                                    strokeWidth = 2.5.dp,
                                )
                                Column {
                                    Text(
                                        text = stringResource(R.string.widget_loading_lyric),
                                        style = MaterialTheme.typography.titleSmall,
                                    )
                                    Text(
                                        text = listOf(lyricsState.trackName, lyricsState.artistName)
                                            .filter { it.isNotBlank() }
                                            .joinToString(" · "),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                    }
                }

                is LyricsLoadState.NotFound -> {
                    item {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(24.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(20.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Text(
                                    text = stringResource(R.string.widget_not_found_lyric),
                                    style = MaterialTheme.typography.titleMedium,
                                )
                                if (!lyricsState.errorMessage.isNullOrBlank()) {
                                    Text(
                                        text = lyricsState.errorMessage,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                OutlinedButton(
                                    onClick = onRetryLyrics,
                                    modifier = Modifier.testTag("retry_lyrics_button"),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Refresh,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp),
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(stringResource(R.string.action_retry_lyrics))
                                }
                            }
                        }
                    }
                }

                is LyricsLoadState.Ready -> {
                    val track = lyricsState.lyrics
                    if (track.lines.isEmpty()) {
                        item {
                            Text(
                                text = if (track.instrumental) "Instrumental track" else stringResource(R.string.widget_not_found_lyric),
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    } else {
                        itemsIndexed(
                            items = track.lines,
                            key = { index, line -> "${track.key}_${index}_${line.timestampMs}" },
                        ) { index, line ->
                            val isActive = index == activeLineIndex
                            val rowBg = if (isActive) {
                                MaterialTheme.colorScheme.primaryContainer
                            } else {
                                Color.Transparent
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(rowBg)
                                    .clickable(enabled = track.isSynced) { onSeekTo(line.timestampMs) }
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                if (track.isSynced) {
                                    Text(
                                        text = LrcParser.formatTime(line.timestampMs),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = if (isActive) {
                                            MaterialTheme.colorScheme.onPrimaryContainer
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        },
                                    )
                                }
                                if (isActive) {
                                    KaraokeLyricText(
                                        text = line.text,
                                        progress = sweepProgress,
                                        direction = settings.karaokeDirection,
                                        litColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                        dimColor = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.38f),
                                        style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
                                        modifier = Modifier.weight(1f),
                                    )
                                } else {
                                    Text(
                                        text = line.text,
                                        style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Normal),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.weight(1f),
                                    )
                                }
                            }
                        }
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(12.dp)) }
        }
    }
}

@Composable
private fun LiveSyncPowerCard(
    enabled: Boolean,
    onToggle: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier
            .clip(RoundedCornerShape(22.dp))
            .clickable { onToggle(!enabled) },
        shape = RoundedCornerShape(22.dp),
        color = if (enabled) {
            MaterialTheme.colorScheme.surfaceContainerLow
        } else {
            MaterialTheme.colorScheme.surfaceContainerHigh
        },
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(
                        if (enabled) MaterialTheme.colorScheme.primaryContainer
                        else MaterialTheme.colorScheme.surfaceVariant,
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.PowerSettingsNew,
                    contentDescription = null,
                    tint = if (enabled) MaterialTheme.colorScheme.onPrimaryContainer
                    else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp),
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.live_sync_title),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = stringResource(
                        if (enabled) R.string.live_sync_on_desc else R.string.live_sync_off_desc,
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Switch(
                checked = enabled,
                onCheckedChange = onToggle,
                modifier = Modifier.testTag("master_power_switch"),
            )
        }
    }
}

@Composable
private fun StatusBadge(
    isEnabled: Boolean,
    isConnected: Boolean,
    isBound: Boolean,
    isPreview: Boolean,
    isPlaying: Boolean,
    modifier: Modifier = Modifier,
) {
    val label = when {
        !isEnabled -> stringResource(R.string.badge_paused)
        isPreview -> stringResource(R.string.badge_preview)
        !isConnected -> "Setup"
        isConnected && !isBound -> stringResource(R.string.status_reconnecting)
        isPlaying -> stringResource(R.string.badge_live)
        else -> "Ready"
    }
    val containerColor = when {
        !isEnabled -> MaterialTheme.colorScheme.surfaceVariant
        isPreview -> MaterialTheme.colorScheme.secondaryContainer
        !isConnected -> MaterialTheme.colorScheme.errorContainer
        isConnected && !isBound -> MaterialTheme.colorScheme.tertiaryContainer
        isPlaying -> StatusGreen.copy(alpha = 0.16f)
        else -> MaterialTheme.colorScheme.primaryContainer
    }
    val dotColor = when {
        !isEnabled -> MaterialTheme.colorScheme.onSurfaceVariant
        isPreview -> MaterialTheme.colorScheme.secondary
        !isConnected -> MaterialTheme.colorScheme.error
        isConnected && !isBound -> MaterialTheme.colorScheme.tertiary
        isPlaying -> StatusGreen
        else -> MaterialTheme.colorScheme.primary
    }
    val contentColor = when {
        !isEnabled -> MaterialTheme.colorScheme.onSurfaceVariant
        isPreview -> MaterialTheme.colorScheme.onSecondaryContainer
        !isConnected -> MaterialTheme.colorScheme.onErrorContainer
        isConnected && !isBound -> MaterialTheme.colorScheme.onTertiaryContainer
        isPlaying -> MaterialTheme.colorScheme.onSurface
        else -> MaterialTheme.colorScheme.onPrimaryContainer
    }

    Row(
        modifier = modifier
            .clip(CircleShape)
            .background(containerColor)
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(
            modifier = Modifier
                .size(7.dp)
                .clip(CircleShape)
                .background(dotColor),
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            color = contentColor,
        )
    }
}

@Composable
private fun PermissionBanner(
    onGrantAccess: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.primaryContainer,
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Outlined.NotificationsActive,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.size(20.dp),
                    )
                }
                Text(
                    text = stringResource(R.string.status_permission_needed),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                )
            }
            Text(
                text = stringResource(R.string.status_permission_desc),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f),
            )
            Button(
                onClick = onGrantAccess,
                modifier = Modifier
                    .height(48.dp)
                    .testTag("grant_notification_access_button"),
            ) {
                Text(stringResource(R.string.action_grant_access))
            }
        }
    }
}

@Composable
private fun ReconnectBanner(
    onReconnect: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.tertiaryContainer,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Icon(
                    imageVector = Icons.Outlined.SyncProblem,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onTertiaryContainer,
                    modifier = Modifier.size(22.dp),
                )
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        text = stringResource(R.string.style_listener_reconnecting),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onTertiaryContainer,
                    )
                    Text(
                        text = stringResource(R.string.reconnect_banner_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onTertiaryContainer.copy(alpha = 0.85f),
                    )
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                FilledTonalButton(
                    onClick = onReconnect,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("studio_reconnect_button"),
                ) {
                    Text(stringResource(R.string.action_reconnect), maxLines = 1)
                }
                OutlinedButton(
                    onClick = onOpenSettings,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("studio_open_access_button"),
                ) {
                    Text(stringResource(R.string.action_open_access), maxLines = 1)
                }
            }
        }
    }
}

internal fun formatOffset(offsetMs: Long): String {
    if (offsetMs == 0L) return "0.0 s (Default)"
    val sign = if (offsetMs > 0L) "+" else ""
    val seconds = offsetMs / 1000.0
    val hint = if (offsetMs > 0L) "earlier" else "later"
    return String.format(Locale.US, "%s%.1f s (%s)", sign, seconds, hint)
}
