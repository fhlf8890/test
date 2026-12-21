package com.example.data.model

import android.content.Context
import android.graphics.Color as AndroidColor
import android.os.Build
import androidx.annotation.ColorInt
import androidx.core.content.ContextCompat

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
    fun estimatedPositionMs(nowElapsedMs: Long, offsetMs: Long = 0L): Long {
        if (!hasActiveSession && !isPreview) return 0L
        val raw = if (isPlaying && updatedAtElapsedMs > 0L) {
            positionMs + ((nowElapsedMs - updatedAtElapsedMs) * playbackSpeed).toLong().coerceAtLeast(0L) + offsetMs
        } else {
            positionMs + offsetMs
        }
        return if (durationMs > 0L) raw.coerceIn(0L, durationMs) else raw.coerceAtLeast(0L)
    }
}

data class ResolvedWidgetColors(
    @ColorInt val backgroundColor: Int,
    @ColorInt val surfaceColor: Int,
    @ColorInt val primaryTextColor: Int,
    @ColorInt val mutedTextColor: Int,
    @ColorInt val accentColor: Int,
    @ColorInt val onAccentColor: Int,
    val isLight: Boolean,
)

enum class WidgetThemePreset(
    val id: String,
    val label: String,
    @ColorInt val backgroundColor: Int,
    @ColorInt val surfaceColor: Int,
    @ColorInt val primaryTextColor: Int,
    @ColorInt val mutedTextColor: Int,
    @ColorInt val accentColor: Int,
    @ColorInt val onAccentColor: Int,
    val isLight: Boolean = false,
    val isDynamic: Boolean = false,
    val isAlbumArt: Boolean = false,
    val usesAlbumPhotoBg: Boolean = false,
) {
    DYNAMIC(
        id = "dynamic",
        label = "Material You",
        backgroundColor = AndroidColor.parseColor("#E8EDF5"),
        surfaceColor = AndroidColor.parseColor("#DCE4F0"),
        primaryTextColor = AndroidColor.parseColor("#181C22"),
        mutedTextColor = AndroidColor.parseColor("#99181C22"),
        accentColor = AndroidColor.parseColor("#1A73E8"),
        onAccentColor = AndroidColor.parseColor("#FFFFFF"),
        isLight = true,
        isDynamic = true,
    ),
    ALBUM_ART(
        id = "album_art",
        label = "Album Art",
        backgroundColor = AndroidColor.parseColor("#2A1B24"),
        surfaceColor = AndroidColor.parseColor("#3B2633"),
        primaryTextColor = AndroidColor.parseColor("#F7F5F2"),
        mutedTextColor = AndroidColor.parseColor("#B0F7F5F2"),
        accentColor = AndroidColor.parseColor("#F2A2B8"),
        onAccentColor = AndroidColor.parseColor("#281018"),
        isAlbumArt = true,
    ),
    ALBUM_PHOTO(
        id = "album_photo",
        label = "Album Photo",
        backgroundColor = AndroidColor.parseColor("#1B191E"),
        surfaceColor = AndroidColor.parseColor("#2C2731"),
        primaryTextColor = AndroidColor.parseColor("#FFFFFF"),
        mutedTextColor = AndroidColor.parseColor("#CCFFFFFF"),
        accentColor = AndroidColor.parseColor("#F2A2B8"),
        onAccentColor = AndroidColor.parseColor("#1E1117"),
        isAlbumArt = true,
        usesAlbumPhotoBg = true,
    ),
    DARK(
        id = "dark",
        label = "Dark",
        backgroundColor = AndroidColor.parseColor("#1C1E24"),
        surfaceColor = AndroidColor.parseColor("#2A2D36"),
        primaryTextColor = AndroidColor.parseColor("#F1F3F4"),
        mutedTextColor = AndroidColor.parseColor("#A6F1F3F4"),
        accentColor = AndroidColor.parseColor("#8AB4F8"),
        onAccentColor = AndroidColor.parseColor("#0D1B2E"),
    ),
    AMOLED(
        id = "amoled",
        label = "AMOLED",
        backgroundColor = AndroidColor.parseColor("#000000"),
        surfaceColor = AndroidColor.parseColor("#141416"),
        primaryTextColor = AndroidColor.parseColor("#FFFFFF"),
        mutedTextColor = AndroidColor.parseColor("#99FFFFFF"),
        accentColor = AndroidColor.parseColor("#A8C7FA"),
        onAccentColor = AndroidColor.parseColor("#062E6F"),
    ),
    LIGHT(
        id = "light",
        label = "Light",
        backgroundColor = AndroidColor.parseColor("#F8F9FA"),
        surfaceColor = AndroidColor.parseColor("#E8EAED"),
        primaryTextColor = AndroidColor.parseColor("#1F1F1F"),
        mutedTextColor = AndroidColor.parseColor("#991F1F1F"),
        accentColor = AndroidColor.parseColor("#0B57D0"),
        onAccentColor = AndroidColor.parseColor("#FFFFFF"),
        isLight = true,
    ),
    INDIGO(
        id = "indigo",
        label = "Night",
        backgroundColor = AndroidColor.parseColor("#11172A"),
        surfaceColor = AndroidColor.parseColor("#1D2642"),
        primaryTextColor = AndroidColor.parseColor("#ECF1FF"),
        mutedTextColor = AndroidColor.parseColor("#99ECF1FF"),
        accentColor = AndroidColor.parseColor("#93B4FF"),
        onAccentColor = AndroidColor.parseColor("#0B1F4E"),
    ),
    WARM(
        id = "warm",
        label = "Warm",
        backgroundColor = AndroidColor.parseColor("#261D1A"),
        surfaceColor = AndroidColor.parseColor("#382B26"),
        primaryTextColor = AndroidColor.parseColor("#FFF2EC"),
        mutedTextColor = AndroidColor.parseColor("#99FFF2EC"),
        accentColor = AndroidColor.parseColor("#FFB59B"),
        onAccentColor = AndroidColor.parseColor("#4D1E0C"),
    );

    fun resolve(
        context: Context,
        albumArtColors: ResolvedWidgetColors? = null,
    ): ResolvedWidgetColors {
        if (isAlbumArt && albumArtColors != null) {
            return albumArtColors
        }
        if (isDynamic && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val isDarkMode = (context.resources.configuration.uiMode and
                android.content.res.Configuration.UI_MODE_NIGHT_MASK) ==
                android.content.res.Configuration.UI_MODE_NIGHT_YES
            return if (isDarkMode) {
                val bg = ContextCompat.getColor(context, android.R.color.system_neutral1_900)
                val surf = ContextCompat.getColor(context, android.R.color.system_neutral2_800)
                val primary = ContextCompat.getColor(context, android.R.color.system_neutral1_50)
                val muted = withAlpha(primary, 0.68f)
                val accent = ContextCompat.getColor(context, android.R.color.system_accent1_200)
                val onAccent = ContextCompat.getColor(context, android.R.color.system_accent1_800)
                ResolvedWidgetColors(bg, surf, primary, muted, accent, onAccent, isLight = false)
            } else {
                val bg = ContextCompat.getColor(context, android.R.color.system_accent2_50)
                val surf = ContextCompat.getColor(context, android.R.color.system_accent1_100)
                val primary = ContextCompat.getColor(context, android.R.color.system_neutral1_900)
                val muted = withAlpha(primary, 0.66f)
                val accent = ContextCompat.getColor(context, android.R.color.system_accent1_600)
                val onAccent = ContextCompat.getColor(context, android.R.color.system_neutral1_0)
                ResolvedWidgetColors(bg, surf, primary, muted, accent, onAccent, isLight = true)
            }
        }
        return ResolvedWidgetColors(
            backgroundColor = backgroundColor,
            surfaceColor = surfaceColor,
            primaryTextColor = primaryTextColor,
            mutedTextColor = mutedTextColor,
            accentColor = accentColor,
            onAccentColor = onAccentColor,
            isLight = isLight,
        )
    }

    companion object {
        fun fromId(id: String?): WidgetThemePreset =
            entries.firstOrNull { it.id == id } ?: DYNAMIC

        private fun withAlpha(@ColorInt color: Int, alphaFraction: Float): Int {
            val a = (alphaFraction.coerceIn(0f, 1f) * 255).toInt()
            return AndroidColor.argb(
                a,
                AndroidColor.red(color),
                AndroidColor.green(color),
                AndroidColor.blue(color),
            )
        }
    }
}

enum class WidgetTextAlign(val id: String, val label: String) {
    LEFT("left", "Start"),
    CENTER("center", "Center");

    companion object {
        fun fromId(id: String?): WidgetTextAlign =
            entries.firstOrNull { it.id == id } ?: LEFT
    }
}

enum class AppFontOption(val id: String, val label: String) {
    SYSTEM("system", "Android"),
    JAKARTA("jakarta", "Jakarta"),
    POPPINS("poppins", "Poppins"),
    DM_SANS("dm_sans", "DM Sans"),
    SPACE("space", "Space"),
    PLAYFAIR("playfair", "Serif"),
    MONO("mono", "Mono");

    companion object {
        fun fromId(id: String?): AppFontOption =
            entries.firstOrNull { it.id == id } ?: SYSTEM
    }
}

enum class KaraokeDirection(val id: String, val label: String) {
    LTR("ltr", "Left → Right"),
    RTL("rtl", "Right → Left");

    companion object {
        fun fromId(id: String?): KaraokeDirection =
            entries.firstOrNull { it.id == id } ?: LTR
    }
}

enum class WidgetSizePreset(val id: String, val label: String, val dimensions: String) {
    COMPACT("compact", "Compact", "3×1"),
    MINI("mini", "Mini", "4×1"),
    MAIN("main", "Lyrics", "4×2"),
    STAGE("stage", "Stage", "4×4"),
    FREE("free", "Free", "Any"),
}

data class WidgetSettings(
    val themePreset: WidgetThemePreset = WidgetThemePreset.DYNAMIC,
    val fontOption: AppFontOption = AppFontOption.SYSTEM,
    val fontScaleSp: Float = 16f,
    val visibleLines: Int = 3,
    val textAlign: WidgetTextAlign = WidgetTextAlign.LEFT,
    val backgroundOpacity: Float = 0.96f,
    val syncOffsetMs: Long = 0L,
    val showAlbumArt: Boolean = true,
    val showProgressBar: Boolean = true,
    val showControls: Boolean = true,
    val keepAliveEnabled: Boolean = true,
    val karaokeSweepEnabled: Boolean = true,
    val karaokeDirection: KaraokeDirection = KaraokeDirection.LTR,
    val lockTextSize: Boolean = true,
    val titleSizeSp: Float = 14f,
    val artistSizeSp: Float = 11.5f,
    val freeWidthCells: Int = 2,
    val freeHeightCells: Int = 2,
    val widgetEnabled: Boolean = true,
)

object KaraokeTiming {
    /**
     * Returns (lineStartMs, lineDurationMs) for the currently active synced lyric line.
     */
    fun activeLineBoundsMs(
        lyricsState: LyricsLoadState,
        playback: PlaybackSnapshot,
        activeLineIndex: Int,
    ): Pair<Long, Long>? {
        val ready = lyricsState as? LyricsLoadState.Ready ?: return null
        val lyrics = ready.lyrics
        if (!lyrics.isSynced || lyrics.lines.isEmpty()) return null
        val safeIdx = activeLineIndex.coerceIn(0, lyrics.lines.lastIndex)
        val startMs = lyrics.lines[safeIdx].timestampMs
        val nextMs = lyrics.lines.getOrNull(safeIdx + 1)?.timestampMs
            ?: playback.durationMs.takeIf { it > startMs + 300L }
            ?: (startMs + 4_000L)
        val durationMs = (nextMs - startMs).coerceIn(450L, 12_000L)
        return startMs to durationMs
    }

    /**
     * Computes progressive fill ratio [0f..1f] for the active synced lyric line.
     * Returns 1f when the track is unsynced/instrumental/idle so non-synced text stays fully legible.
     */
    fun lineProgress(
        lyricsState: LyricsLoadState,
        playback: PlaybackSnapshot,
        activeLineIndex: Int,
        positionMs: Long,
    ): Float {
        if (!playback.hasActiveSession) return 1f
        val bounds = activeLineBoundsMs(lyricsState, playback, activeLineIndex) ?: return 1f
        val (startMs, durationMs) = bounds
        return ((positionMs - startMs).toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
    }
}
