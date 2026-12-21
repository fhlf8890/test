package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.data.model.AppFontOption
import com.example.data.model.KaraokeDirection
import com.example.data.model.WidgetSettings
import com.example.data.model.WidgetTextAlign
import com.example.data.model.WidgetThemePreset
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.widgetDataStore: DataStore<Preferences> by preferencesDataStore(name = "versebar_widget_prefs")

class WidgetPreferences(private val context: Context) {

    private object Keys {
        val THEME_PRESET = stringPreferencesKey("theme_preset")
        val FONT_OPTION = stringPreferencesKey("font_option")
        val FONT_SCALE = floatPreferencesKey("font_scale")
        val VISIBLE_LINES = intPreferencesKey("visible_lines")
        val TEXT_ALIGN = stringPreferencesKey("text_align")
        val BG_OPACITY = floatPreferencesKey("bg_opacity")
        val SYNC_OFFSET_MS = longPreferencesKey("sync_offset_ms")
        val SHOW_ALBUM_ART = booleanPreferencesKey("show_album_art")
        val SHOW_PROGRESS = booleanPreferencesKey("show_progress")
        val SHOW_CONTROLS = booleanPreferencesKey("show_controls")
        val KEEP_ALIVE_ENABLED = booleanPreferencesKey("keep_alive_enabled")
        val KARAOKE_SWEEP_ENABLED = booleanPreferencesKey("karaoke_sweep_enabled")
        val KARAOKE_DIRECTION = stringPreferencesKey("karaoke_direction")
        val LOCK_TEXT_SIZE = booleanPreferencesKey("lock_text_size")
        val TITLE_SIZE_SP = floatPreferencesKey("title_size_sp")
        val ARTIST_SIZE_SP = floatPreferencesKey("artist_size_sp")
        val FREE_WIDTH_CELLS = intPreferencesKey("free_width_cells")
        val FREE_HEIGHT_CELLS = intPreferencesKey("free_height_cells")
        val WIDGET_ENABLED = booleanPreferencesKey("widget_enabled")
    }

    val settingsFlow: Flow<WidgetSettings> = context.widgetDataStore.data.map { prefs ->
        WidgetSettings(
            themePreset = WidgetThemePreset.fromId(prefs[Keys.THEME_PRESET]),
            fontOption = AppFontOption.fromId(prefs[Keys.FONT_OPTION]),
            fontScaleSp = (prefs[Keys.FONT_SCALE] ?: 16f).coerceIn(12f, 22f),
            visibleLines = (prefs[Keys.VISIBLE_LINES] ?: 3).coerceIn(1, 5),
            textAlign = WidgetTextAlign.fromId(prefs[Keys.TEXT_ALIGN]),
            backgroundOpacity = (prefs[Keys.BG_OPACITY] ?: 0.96f).coerceIn(0.45f, 1.0f),
            syncOffsetMs = (prefs[Keys.SYNC_OFFSET_MS] ?: 0L).coerceIn(-2000L, 2000L),
            showAlbumArt = prefs[Keys.SHOW_ALBUM_ART] ?: true,
            showProgressBar = prefs[Keys.SHOW_PROGRESS] ?: true,
            showControls = prefs[Keys.SHOW_CONTROLS] ?: true,
            keepAliveEnabled = prefs[Keys.KEEP_ALIVE_ENABLED] ?: true,
            karaokeSweepEnabled = prefs[Keys.KARAOKE_SWEEP_ENABLED] ?: true,
            karaokeDirection = KaraokeDirection.fromId(prefs[Keys.KARAOKE_DIRECTION]),
            lockTextSize = prefs[Keys.LOCK_TEXT_SIZE] ?: true,
            titleSizeSp = (prefs[Keys.TITLE_SIZE_SP] ?: 14f).coerceIn(11f, 22f),
            artistSizeSp = (prefs[Keys.ARTIST_SIZE_SP] ?: 11.5f).coerceIn(9f, 18f),
            freeWidthCells = (prefs[Keys.FREE_WIDTH_CELLS] ?: 2).coerceIn(2, 5),
            freeHeightCells = (prefs[Keys.FREE_HEIGHT_CELLS] ?: 2).coerceIn(1, 5),
            widgetEnabled = prefs[Keys.WIDGET_ENABLED] ?: true,
        )
    }

    suspend fun currentSettings(): WidgetSettings = settingsFlow.first()

    suspend fun update(transform: (WidgetSettings) -> WidgetSettings) {
        context.widgetDataStore.edit { prefs ->
            val current = WidgetSettings(
                themePreset = WidgetThemePreset.fromId(prefs[Keys.THEME_PRESET]),
                fontOption = AppFontOption.fromId(prefs[Keys.FONT_OPTION]),
                fontScaleSp = (prefs[Keys.FONT_SCALE] ?: 16f).coerceIn(12f, 22f),
                visibleLines = (prefs[Keys.VISIBLE_LINES] ?: 3).coerceIn(1, 5),
                textAlign = WidgetTextAlign.fromId(prefs[Keys.TEXT_ALIGN]),
                backgroundOpacity = (prefs[Keys.BG_OPACITY] ?: 0.96f).coerceIn(0.45f, 1.0f),
                syncOffsetMs = (prefs[Keys.SYNC_OFFSET_MS] ?: 0L).coerceIn(-2000L, 2000L),
                showAlbumArt = prefs[Keys.SHOW_ALBUM_ART] ?: true,
                showProgressBar = prefs[Keys.SHOW_PROGRESS] ?: true,
                showControls = prefs[Keys.SHOW_CONTROLS] ?: true,
                keepAliveEnabled = prefs[Keys.KEEP_ALIVE_ENABLED] ?: true,
                karaokeSweepEnabled = prefs[Keys.KARAOKE_SWEEP_ENABLED] ?: true,
                karaokeDirection = KaraokeDirection.fromId(prefs[Keys.KARAOKE_DIRECTION]),
                lockTextSize = prefs[Keys.LOCK_TEXT_SIZE] ?: true,
                titleSizeSp = (prefs[Keys.TITLE_SIZE_SP] ?: 14f).coerceIn(11f, 22f),
                artistSizeSp = (prefs[Keys.ARTIST_SIZE_SP] ?: 11.5f).coerceIn(9f, 18f),
                freeWidthCells = (prefs[Keys.FREE_WIDTH_CELLS] ?: 2).coerceIn(2, 5),
                freeHeightCells = (prefs[Keys.FREE_HEIGHT_CELLS] ?: 2).coerceIn(1, 5),
                widgetEnabled = prefs[Keys.WIDGET_ENABLED] ?: true,
            )
            val updated = transform(current)
            prefs[Keys.THEME_PRESET] = updated.themePreset.id
            prefs[Keys.FONT_OPTION] = updated.fontOption.id
            prefs[Keys.FONT_SCALE] = updated.fontScaleSp.coerceIn(12f, 22f)
            prefs[Keys.VISIBLE_LINES] = updated.visibleLines.coerceIn(1, 5)
            prefs[Keys.TEXT_ALIGN] = updated.textAlign.id
            prefs[Keys.BG_OPACITY] = updated.backgroundOpacity.coerceIn(0.45f, 1.0f)
            prefs[Keys.SYNC_OFFSET_MS] = updated.syncOffsetMs.coerceIn(-2000L, 2000L)
            prefs[Keys.SHOW_ALBUM_ART] = updated.showAlbumArt
            prefs[Keys.SHOW_PROGRESS] = updated.showProgressBar
            prefs[Keys.SHOW_CONTROLS] = updated.showControls
            prefs[Keys.KEEP_ALIVE_ENABLED] = updated.keepAliveEnabled
            prefs[Keys.KARAOKE_SWEEP_ENABLED] = updated.karaokeSweepEnabled
            prefs[Keys.KARAOKE_DIRECTION] = updated.karaokeDirection.id
            prefs[Keys.LOCK_TEXT_SIZE] = updated.lockTextSize
            prefs[Keys.TITLE_SIZE_SP] = updated.titleSizeSp.coerceIn(11f, 22f)
            prefs[Keys.ARTIST_SIZE_SP] = updated.artistSizeSp.coerceIn(9f, 18f)
            prefs[Keys.FREE_WIDTH_CELLS] = updated.freeWidthCells.coerceIn(2, 5)
            prefs[Keys.FREE_HEIGHT_CELLS] = updated.freeHeightCells.coerceIn(1, 5)
            prefs[Keys.WIDGET_ENABLED] = updated.widgetEnabled
        }
    }
}
