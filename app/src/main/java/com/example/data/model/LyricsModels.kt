package com.example.data.model

import androidx.annotation.ColorInt
import android.graphics.Color as AndroidColor

data class LyricLine(
    val timestampMs: Long,
    val text: String,
)

enum class LyricsFormat {
    SYNCED,
    PLAIN,
    INSTRUMENTAL,
    NONE,
}

data class TrackLyrics(
    val key: String,
    val trackName: String,
    val artistName: String,
    val albumName: String = "",
    val durationMs: Long = 0L,
    val syncedLrc: String? = null,
    val plainLyrics: String? = null,
    val lines: List<LyricLine> = emptyList(),
    val instrumental: Boolean = false,
    val format: LyricsFormat = LyricsFormat.NONE,
    val isPreviewSample: Boolean = false,
    val lastUpdatedMs: Long = System.currentTimeMillis(),
) {
    val hasLyrics: Boolean get() = lines.isNotEmpty() || !plainLyrics.isNullOrBlank()
    val isSynced: Boolean get() = format == LyricsFormat.SYNCED && lines.isNotEmpty()
}

sealed interface LyricsLoadState {
    data object Idle : LyricsLoadState
    data class Loading(val trackName: String, val artistName: String) : LyricsLoadState
    data class Ready(val lyrics: TrackLyrics) : LyricsLoadState
    data class NotFound(val trackName: String, val artistName: String, val errorMessage: String? = null) : LyricsLoadState
}

data class PlaybackSnapshot(
    val title: String = "",
    val artist: String = "",
    val album: String = "",
    val durationMs: Long = 0L,
    val positionMs: Long = 0L,
    val isPlaying: Boolean = false,
    val isPreview: Boolean = false,
    val packageName: String = "",
    val hasActiveSession: Boolean = false,
    val updatedAtElapsedMs: Long = 0L,
    val playbackSpeed: Float = 1f,
) {
    fun estimatedPositionMs(nowElapsedMs: Long): Long {
        if (!hasActiveSession && !isPreview) return 0L
        val raw = if (isPlaying && updatedAtElapsedMs > 0L) {
            positionMs + ((nowElapsedMs - updatedAtElapsedMs) * playbackSpeed).toLong().coerceAtLeast(0L)
        } else {
            positionMs
        }
        return if (durationMs > 0L) raw.coerceIn(0L, durationMs) else raw.coerceAtLeast(0L)
    }
}

enum class WidgetThemePreset(
    val id: String,
    val label: String,
    @ColorInt val backgroundColor: Int,
    @ColorInt val surfaceColor: Int,
    @ColorInt val primaryTextColor: Int,
    @ColorInt val mutedTextColor: Int,
    @ColorInt val accentColor: Int,
    val isLight: Boolean = false,
) {
    OBSIDIAN(
        id = "obsidian",
        label = "Obsidian",
        backgroundColor = AndroidColor.parseColor("#111118"),
        surfaceColor = AndroidColor.parseColor("#1D1D28"),
        primaryTextColor = AndroidColor.parseColor("#F5F2ED"),
        mutedTextColor = AndroidColor.parseColor("#99F5F2ED"),
        accentColor = AndroidColor.parseColor("#FF6B4A"),
    ),
    SUNSET(
        id = "sunset",
        label = "Vinyl",
        backgroundColor = AndroidColor.parseColor("#241215"),
        surfaceColor = AndroidColor.parseColor("#351B1F"),
        primaryTextColor = AndroidColor.parseColor("#FFF4EC"),
        mutedTextColor = AndroidColor.parseColor("#99FFF4EC"),
        accentColor = AndroidColor.parseColor("#FF8C61"),
    ),
    INDIGO(
        id = "indigo",
        label = "Midnight",
        backgroundColor = AndroidColor.parseColor("#10162E"),
        surfaceColor = AndroidColor.parseColor("#1A2347"),
        primaryTextColor = AndroidColor.parseColor("#EEF2FF"),
        mutedTextColor = AndroidColor.parseColor("#99EEF2FF"),
        accentColor = AndroidColor.parseColor("#7AA2FF"),
    ),
    FOREST(
        id = "forest",
        label = "Moss",
        backgroundColor = AndroidColor.parseColor("#0F1B17"),
        surfaceColor = AndroidColor.parseColor("#182B25"),
        primaryTextColor = AndroidColor.parseColor("#EFFAF5"),
        mutedTextColor = AndroidColor.parseColor("#99EFFAF5"),
        accentColor = AndroidColor.parseColor("#54D19E"),
    ),
    PAPER(
        id = "paper",
        label = "Paper",
        backgroundColor = AndroidColor.parseColor("#FAF7F2"),
        surfaceColor = AndroidColor.parseColor("#EDE7DE"),
        primaryTextColor = AndroidColor.parseColor("#18161C"),
        mutedTextColor = AndroidColor.parseColor("#8C18161C"),
        accentColor = AndroidColor.parseColor("#D94D2D"),
        isLight = true,
    );

    companion object {
        fun fromId(id: String?): WidgetThemePreset =
            entries.firstOrNull { it.id == id } ?: OBSIDIAN
    }
}

enum class WidgetTextAlign(val id: String, val label: String) {
    LEFT("left", "Left"),
    CENTER("center", "Center");

    companion object {
        fun fromId(id: String?): WidgetTextAlign =
            entries.firstOrNull { it.id == id } ?: LEFT
    }
}

data class WidgetSettings(
    val themePreset: WidgetThemePreset = WidgetThemePreset.OBSIDIAN,
    val fontScaleSp: Float = 16f,
    val visibleLines: Int = 3,
    val textAlign: WidgetTextAlign = WidgetTextAlign.LEFT,
    val backgroundOpacity: Float = 0.94f,
    val showAlbumArt: Boolean = true,
    val showProgressBar: Boolean = true,
    val showControls: Boolean = true,
)
