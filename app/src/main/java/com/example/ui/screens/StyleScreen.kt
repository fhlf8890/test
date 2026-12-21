package com.example.ui.screens

import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.Image
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Wallpaper
import androidx.compose.material3.AssistChip
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.AppFontOption
import com.example.data.model.KaraokeDirection
import com.example.data.model.LyricsLoadState
import com.example.data.model.PlaybackSnapshot
import com.example.data.model.ResolvedWidgetColors
import com.example.data.model.WidgetSettings
import com.example.data.model.WidgetSizePreset
import com.example.data.model.WidgetTextAlign
import com.example.data.model.WidgetThemePreset
import com.example.ui.components.WidgetPreviewCard
import com.example.ui.theme.resolveFontFamily
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StyleScreen(
    playback: PlaybackSnapshot,
    lyricsState: LyricsLoadState,
    activeLineIndex: Int,
    positionMs: Long,
    settings: WidgetSettings,
    albumArt: Bitmap?,
    albumArtColors: ResolvedWidgetColors?,
    hasNotificationAccess: Boolean,
    isListenerConnected: Boolean,
    onUpdateSettings: ((WidgetSettings) -> WidgetSettings) -> Unit,
    onToggleKeepAlive: (Boolean) -> Unit,
    onReconnect: () -> Unit,
    onOpenBatterySettings: () -> Unit,
    onPrevious: () -> Unit,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxSize()) {
        TopAppBar(
            title = { Text(stringResource(R.string.nav_style)) },
            colors = TopAppBarDefaults.topAppBarColors(
                containerColor = MaterialTheme.colorScheme.background,
            ),
        )

        // Pinned live preview mirroring Android wallpaper colors
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 4.dp),
        ) {
            WidgetPreviewCard(
                playback = playback,
                lyricsState = lyricsState,
                activeLineIndex = activeLineIndex,
                positionMs = positionMs,
                settings = settings,
                albumArt = albumArt,
                albumArtColors = albumArtColors,
                hasNotificationAccess = hasNotificationAccess,
                sizePreset = WidgetSizePreset.MAIN,
                onPrevious = onPrevious,
                onPlayPause = onPlayPause,
                onNext = onNext,
            )
        }

        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            // Color Presets
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = stringResource(R.string.style_presets_title),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(start = 4.dp),
                    )
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        items(WidgetThemePreset.entries) { preset ->
                            ThemePresetSwatch(
                                preset = preset,
                                albumArt = albumArt,
                                albumArtColors = albumArtColors,
                                selected = preset == settings.themePreset,
                                onClick = {
                                    onUpdateSettings { it.copy(themePreset = preset) }
                                },
                            )
                        }
                    }
                }
            }

            // Sync Timing Group (Android Settings style card)
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = stringResource(R.string.style_sync_title),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(start = 4.dp),
                    )
                    Surface(
                        shape = RoundedCornerShape(24.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                    ) {
                        Column(
                            modifier = Modifier.padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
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
                            Text(
                                text = stringResource(R.string.style_sync_desc),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Slider(
                                value = settings.syncOffsetMs.toFloat(),
                                onValueChange = { value ->
                                    val snapped = ((value / 100f).roundToInt() * 100L).coerceIn(-2000L, 2000L)
                                    onUpdateSettings { it.copy(syncOffsetMs = snapped) }
                                },
                                valueRange = -2000f..2000f,
                                modifier = Modifier.testTag("sync_offset_slider"),
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                AssistChip(
                                    onClick = {
                                        onUpdateSettings {
                                            it.copy(syncOffsetMs = (it.syncOffsetMs - 200L).coerceIn(-2000L, 2000L))
                                        }
                                    },
                                    label = { Text("-0.2s") },
                                )
                                AssistChip(
                                    onClick = { onUpdateSettings { it.copy(syncOffsetMs = 0L) } },
                                    label = { Text(stringResource(R.string.action_reset)) },
                                )
                                AssistChip(
                                    onClick = {
                                        onUpdateSettings {
                                            it.copy(syncOffsetMs = (it.syncOffsetMs + 200L).coerceIn(-2000L, 2000L))
                                        }
                                    },
                                    label = { Text("+0.2s") },
                                )
                            }
                        }
                    }
                }
            }

            // Appearance Group
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = stringResource(R.string.style_appearance_title),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(start = 4.dp),
                    )
                    Surface(
                        shape = RoundedCornerShape(24.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                    ) {
                        Column(
                            modifier = Modifier.padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(16.dp),
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(
                                    text = stringResource(R.string.style_font_family),
                                    style = MaterialTheme.typography.bodyLarge,
                                )
                                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    items(AppFontOption.entries) { option ->
                                        FilterChip(
                                            selected = option == settings.fontOption,
                                            onClick = { onUpdateSettings { it.copy(fontOption = option) } },
                                            label = {
                                                Text(
                                                    text = option.label,
                                                    fontFamily = resolveFontFamily(option),
                                                    fontWeight = if (option == settings.fontOption) {
                                                        FontWeight.SemiBold
                                                    } else {
                                                        FontWeight.Normal
                                                    },
                                                )
                                            },
                                            modifier = Modifier.testTag("font_option_${option.id}"),
                                        )
                                    }
                                }
                            }

                            Column {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Text(
                                        text = stringResource(R.string.style_font_size),
                                        style = MaterialTheme.typography.bodyLarge,
                                    )
                                    Text(
                                        text = "${settings.fontScaleSp.roundToInt()} sp",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.primary,
                                    )
                                }
                                Slider(
                                    value = settings.fontScaleSp,
                                    onValueChange = { value ->
                                        onUpdateSettings { it.copy(fontScaleSp = value) }
                                    },
                                    valueRange = 12f..22f,
                                    steps = 9,
                                    modifier = Modifier.testTag("font_size_slider"),
                                )
                            }

                            AndroidToggleRow(
                                label = stringResource(R.string.style_lock_text_size),
                                description = stringResource(R.string.style_lock_text_size_desc),
                                checked = settings.lockTextSize,
                                onCheckedChange = { v -> onUpdateSettings { it.copy(lockTextSize = v) } },
                                tag = "toggle_lock_text_size",
                            )

                            Column {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Text(
                                        text = stringResource(R.string.style_title_size),
                                        style = MaterialTheme.typography.bodyLarge,
                                    )
                                    Text(
                                        text = "${settings.titleSizeSp.roundToInt()} sp",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.primary,
                                    )
                                }
                                Slider(
                                    value = settings.titleSizeSp,
                                    onValueChange = { value ->
                                        onUpdateSettings { it.copy(titleSizeSp = value) }
                                    },
                                    valueRange = 11f..22f,
                                    steps = 10,
                                    modifier = Modifier.testTag("title_size_slider"),
                                )
                            }

                            Column {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Text(
                                        text = stringResource(R.string.style_artist_size),
                                        style = MaterialTheme.typography.bodyLarge,
                                    )
                                    Text(
                                        text = "${settings.artistSizeSp.roundToInt()} sp",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.primary,
                                    )
                                }
                                Slider(
                                    value = settings.artistSizeSp,
                                    onValueChange = { value ->
                                        onUpdateSettings { it.copy(artistSizeSp = value) }
                                    },
                                    valueRange = 9f..18f,
                                    steps = 8,
                                    modifier = Modifier.testTag("artist_size_slider"),
                                )
                            }

                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(
                                    text = stringResource(R.string.style_visible_lines),
                                    style = MaterialTheme.typography.bodyLarge,
                                )
                                val options = listOf(1, 3, 5)
                                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                                    options.forEachIndexed { idx, count ->
                                        SegmentedButton(
                                            selected = settings.visibleLines == count,
                                            onClick = { onUpdateSettings { it.copy(visibleLines = count) } },
                                            shape = SegmentedButtonDefaults.itemShape(idx, options.size),
                                            modifier = Modifier.testTag("lines_option_$count"),
                                        ) {
                                            Text("$count ${if (count == 1) "line" else "lines"}")
                                        }
                                    }
                                }
                            }

                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(
                                    text = stringResource(R.string.style_alignment),
                                    style = MaterialTheme.typography.bodyLarge,
                                )
                                val alignments = WidgetTextAlign.entries
                                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                                    alignments.forEachIndexed { idx, align ->
                                        SegmentedButton(
                                            selected = settings.textAlign == align,
                                            onClick = { onUpdateSettings { it.copy(textAlign = align) } },
                                            shape = SegmentedButtonDefaults.itemShape(idx, alignments.size),
                                            modifier = Modifier.testTag("align_option_${align.id}"),
                                        ) {
                                            Text(align.label)
                                        }
                                    }
                                }
                            }

                            Column {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Text(
                                        text = stringResource(R.string.style_opacity),
                                        style = MaterialTheme.typography.bodyLarge,
                                    )
                                    Text(
                                        text = "${(settings.backgroundOpacity * 100).roundToInt()}%",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.primary,
                                    )
                                }
                                Slider(
                                    value = settings.backgroundOpacity,
                                    onValueChange = { value ->
                                        onUpdateSettings { it.copy(backgroundOpacity = value) }
                                    },
                                    valueRange = 0.45f..1f,
                                    modifier = Modifier.testTag("opacity_slider"),
                                )
                            }

                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

                            AndroidToggleRow(
                                label = stringResource(R.string.style_karaoke_sweep),
                                checked = settings.karaokeSweepEnabled,
                                onCheckedChange = { v -> onUpdateSettings { it.copy(karaokeSweepEnabled = v) } },
                                tag = "toggle_karaoke_sweep",
                            )

                            if (settings.karaokeSweepEnabled) {
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Text(
                                        text = stringResource(R.string.style_karaoke_direction),
                                        style = MaterialTheme.typography.bodyLarge,
                                    )
                                    val directions = KaraokeDirection.entries
                                    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                                        directions.forEachIndexed { idx, dir ->
                                            SegmentedButton(
                                                selected = settings.karaokeDirection == dir,
                                                onClick = { onUpdateSettings { it.copy(karaokeDirection = dir) } },
                                                shape = SegmentedButtonDefaults.itemShape(idx, directions.size),
                                                modifier = Modifier.testTag("sweep_direction_${dir.id}"),
                                            ) {
                                                Text(dir.label, maxLines = 1)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Elements Toggles (Native Android Switch with thumb icon)
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = stringResource(R.string.style_layout_title),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(start = 4.dp),
                    )
                    Surface(
                        shape = RoundedCornerShape(24.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                    ) {
                        Column(modifier = Modifier.padding(horizontal = 18.dp, vertical = 6.dp)) {
                            AndroidToggleRow(
                                label = stringResource(R.string.style_show_art),
                                checked = settings.showAlbumArt,
                                onCheckedChange = { v -> onUpdateSettings { it.copy(showAlbumArt = v) } },
                                tag = "toggle_album_art",
                            )
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                            AndroidToggleRow(
                                label = stringResource(R.string.style_show_progress),
                                checked = settings.showProgressBar,
                                onCheckedChange = { v -> onUpdateSettings { it.copy(showProgressBar = v) } },
                                tag = "toggle_progress_bar",
                            )
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                            AndroidToggleRow(
                                label = stringResource(R.string.style_show_controls),
                                checked = settings.showControls,
                                onCheckedChange = { v -> onUpdateSettings { it.copy(showControls = v) } },
                                tag = "toggle_controls",
                            )
                        }
                    }
                }
            }

            // Background Sync & Reliability (keeps widget alive after swiping from Recents)
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = stringResource(R.string.style_bg_title),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(start = 4.dp),
                    )
                    Surface(
                        shape = RoundedCornerShape(24.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                    ) {
                        Column(modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp)) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onToggleKeepAlive(!settings.keepAliveEnabled) }
                                    .padding(vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .padding(end = 12.dp),
                                ) {
                                    Text(
                                        text = stringResource(R.string.style_keep_alive),
                                        style = MaterialTheme.typography.bodyLarge,
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                    Text(
                                        text = stringResource(R.string.style_keep_alive_desc),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                Switch(
                                    checked = settings.keepAliveEnabled,
                                    onCheckedChange = onToggleKeepAlive,
                                    thumbContent = {
                                        Icon(
                                            imageVector = if (settings.keepAliveEnabled) Icons.Rounded.Check else Icons.Rounded.Close,
                                            contentDescription = null,
                                            modifier = Modifier.size(SwitchDefaults.IconSize),
                                        )
                                    },
                                    modifier = Modifier.testTag("toggle_keep_alive"),
                                )
                            }

                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .padding(end = 12.dp),
                                ) {
                                    Text(
                                        text = stringResource(R.string.style_listener_status),
                                        style = MaterialTheme.typography.bodyLarge,
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                    Text(
                                        text = when {
                                            !hasNotificationAccess -> stringResource(R.string.style_listener_no_access)
                                            isListenerConnected -> stringResource(R.string.style_listener_connected)
                                            else -> stringResource(R.string.style_listener_reconnecting)
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = if (hasNotificationAccess && isListenerConnected) {
                                            MaterialTheme.colorScheme.primary
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        },
                                    )
                                }
                                FilledTonalButton(
                                    onClick = onReconnect,
                                    modifier = Modifier.testTag("style_reconnect_button"),
                                ) {
                                    Text(stringResource(R.string.action_reconnect), maxLines = 1)
                                }
                            }

                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .padding(end = 12.dp),
                                ) {
                                    Text(
                                        text = stringResource(R.string.style_battery_title),
                                        style = MaterialTheme.typography.bodyLarge,
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                    Text(
                                        text = stringResource(R.string.style_battery_desc),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                AssistChip(
                                    onClick = onOpenBatterySettings,
                                    label = { Text(stringResource(R.string.action_open_battery), maxLines = 1) },
                                    modifier = Modifier.testTag("open_battery_settings_button"),
                                )
                            }
                        }
                    }
                }
            }

            item {
                Text(
                    text = stringResource(R.string.style_saved_hint),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 6.dp),
                )
            }

            item { Spacer(modifier = Modifier.height(12.dp)) }
        }
    }
}

@Composable
private fun ThemePresetSwatch(
    preset: WidgetThemePreset,
    albumArt: Bitmap?,
    albumArtColors: ResolvedWidgetColors?,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val context = LocalContext.current
    val resolved = preset.resolve(context, albumArtColors)
    val bg = Color(resolved.backgroundColor)
    val accent = Color(resolved.accentColor)
    val onAccent = Color(resolved.onAccentColor)
    val borderColor = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
    val photoBg = if (preset.usesAlbumPhotoBg && albumArt != null) {
        com.example.widget.AlbumArtBackgroundRenderer.getBackground(
            albumArt,
            com.example.widget.AlbumArtBackgroundRenderer.Shape.CARD,
        )
    } else null

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
            .padding(2.dp)
            .testTag("theme_preset_${preset.id}"),
    ) {
        Box(
            modifier = Modifier
                .size(width = 82.dp, height = 56.dp)
                .clip(RoundedCornerShape(18.dp))
                .background(bg)
                .border(
                    width = if (selected) 2.5.dp else 1.dp,
                    color = borderColor,
                    shape = RoundedCornerShape(18.dp),
                ),
            contentAlignment = Alignment.Center,
        ) {
            if (photoBg != null) {
                Image(
                    bitmap = photoBg.asImageBitmap(),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            }
            if (selected) {
                Box(
                    modifier = Modifier
                        .size(26.dp)
                        .clip(CircleShape)
                        .background(accent),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Check,
                        contentDescription = null,
                        tint = onAccent,
                        modifier = Modifier.size(16.dp),
                    )
                }
            } else if (preset.usesAlbumPhotoBg) {
                Icon(
                    imageVector = Icons.Rounded.Wallpaper,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(22.dp),
                )
            } else if (preset.isAlbumArt) {
                Icon(
                    imageVector = Icons.Rounded.Album,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(22.dp),
                )
            } else if (preset.isDynamic) {
                Icon(
                    imageVector = Icons.Rounded.AutoAwesome,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(20.dp),
                )
            } else {
                Box(
                    modifier = Modifier
                        .size(width = 28.dp, height = 8.dp)
                        .clip(CircleShape)
                        .background(accent),
                )
            }
        }
        Text(
            text = preset.label,
            style = MaterialTheme.typography.labelLarge.copy(
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            ),
            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun AndroidToggleRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    tag: String,
    description: String? = null,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(end = 12.dp),
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )
            if (!description.isNullOrBlank()) {
                Text(
                    text = description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            thumbContent = {
                Icon(
                    imageVector = if (checked) Icons.Rounded.Check else Icons.Rounded.Close,
                    contentDescription = null,
                    modifier = Modifier.size(SwitchDefaults.IconSize),
                )
            },
            modifier = Modifier.testTag(tag),
        )
    }
}
