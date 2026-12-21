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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.LyricsLoadState
import com.example.data.model.PlaybackSnapshot
import com.example.data.model.WidgetSettings
import com.example.data.model.WidgetTextAlign
import com.example.data.model.WidgetThemePreset
import com.example.ui.components.WidgetPreviewCard
import kotlin.math.roundToInt

@Composable
fun StyleScreen(
    playback: PlaybackSnapshot,
    lyricsState: LyricsLoadState,
    activeLineIndex: Int,
    positionMs: Long,
    settings: WidgetSettings,
    albumArt: Bitmap?,
    hasNotificationAccess: Boolean,
    onUpdateSettings: ((WidgetSettings) -> WidgetSettings) -> Unit,
    onPrevious: () -> Unit,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxSize()) {
        // Pinned live preview at top so every tweak gives instant visual feedback
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = stringResource(R.string.nav_style),
                style = MaterialTheme.typography.displaySmall,
                color = MaterialTheme.colorScheme.onBackground,
            )
            WidgetPreviewCard(
                playback = playback,
                lyricsState = lyricsState,
                activeLineIndex = activeLineIndex,
                positionMs = positionMs,
                settings = settings,
                albumArt = albumArt,
                hasNotificationAccess = hasNotificationAccess,
                showMini = false,
                onPrevious = onPrevious,
                onPlayPause = onPlayPause,
                onNext = onNext,
            )
        }

        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            // Theme Presets
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = stringResource(R.string.style_presets_title),
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onBackground,
                    )
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        items(WidgetThemePreset.entries) { preset ->
                            ThemePresetSwatch(
                                preset = preset,
                                selected = preset == settings.themePreset,
                                onClick = {
                                    onUpdateSettings { it.copy(themePreset = preset) }
                                },
                            )
                        }
                    }
                }
            }

            // Typography & Layout Card
            item {
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    tonalElevation = 1.dp,
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.style_typography_title),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )

                        // Lyric Font Size
                        Column {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    text = stringResource(R.string.style_font_size),
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = MaterialTheme.colorScheme.onSurface,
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

                        // Visible Lines
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                text = stringResource(R.string.style_visible_lines),
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurface,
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
                                        Text("$count ${if (count == 1) "Line" else "Lines"}")
                                    }
                                }
                            }
                        }

                        // Text Alignment
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                text = stringResource(R.string.style_alignment),
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurface,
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

                        // Opacity
                        Column {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    text = stringResource(R.string.style_opacity),
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = MaterialTheme.colorScheme.onSurface,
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
                    }
                }
            }

            // Display Toggles Card
            item {
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    tonalElevation = 1.dp,
                ) {
                    Column(modifier = Modifier.padding(horizontal = 18.dp, vertical = 14.dp)) {
                        Text(
                            text = stringResource(R.string.style_layout_title),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.padding(bottom = 6.dp),
                        )

                        ToggleRow(
                            label = stringResource(R.string.style_show_art),
                            checked = settings.showAlbumArt,
                            onCheckedChange = { v -> onUpdateSettings { it.copy(showAlbumArt = v) } },
                            tag = "toggle_album_art",
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        ToggleRow(
                            label = stringResource(R.string.style_show_progress),
                            checked = settings.showProgressBar,
                            onCheckedChange = { v -> onUpdateSettings { it.copy(showProgressBar = v) } },
                            tag = "toggle_progress_bar",
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        ToggleRow(
                            label = stringResource(R.string.style_show_controls),
                            checked = settings.showControls,
                            onCheckedChange = { v -> onUpdateSettings { it.copy(showControls = v) } },
                            tag = "toggle_controls",
                        )
                    }
                }
            }

            item {
                Text(
                    text = stringResource(R.string.style_saved_hint),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp),
                )
            }

            item { Spacer(modifier = Modifier.height(12.dp)) }
        }
    }
}

@Composable
private fun ThemePresetSwatch(
    preset: WidgetThemePreset,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val bg = Color(preset.backgroundColor)
    val accent = Color(preset.accentColor)
    val borderColor = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
            .padding(4.dp)
            .testTag("theme_preset_${preset.id}"),
    ) {
        Box(
            modifier = Modifier
                .size(width = 78.dp, height = 54.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(bg)
                .border(width = if (selected) 2.5.dp else 1.dp, color = borderColor, shape = RoundedCornerShape(16.dp)),
            contentAlignment = Alignment.Center,
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(width = 22.dp, height = 6.dp)
                        .clip(CircleShape)
                        .background(accent),
                )
                if (selected) {
                    Box(
                        modifier = Modifier
                            .size(18.dp)
                            .clip(CircleShape)
                            .background(accent),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Check,
                            contentDescription = null,
                            tint = Color(preset.backgroundColor),
                            modifier = Modifier.size(12.dp),
                        )
                    }
                }
            }
        }
        Text(
            text = preset.label,
            style = MaterialTheme.typography.labelLarge.copy(
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            ),
            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun ToggleRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    tag: String,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.testTag(tag),
        )
    }
}
