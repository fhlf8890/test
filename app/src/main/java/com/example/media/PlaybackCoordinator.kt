package com.example.media

import android.content.ComponentName
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.Rect
import android.graphics.RectF
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.PlaybackState
import android.os.SystemClock
import android.provider.Settings
import com.example.data.local.LyricsDatabase
import com.example.data.local.WidgetPreferences
import com.example.data.model.LyricsLoadState
import com.example.data.model.PlaybackSnapshot
import com.example.data.model.TrackLyrics
import com.example.data.model.WidgetSettings
import com.example.data.parser.LrcParser
import com.example.data.repository.LyricsFetchResult
import com.example.data.repository.LyricsRepository
import com.example.widget.LyricsWidgetRenderer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class PlaybackCoordinator private constructor(private val appContext: Context) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    val database: LyricsDatabase = LyricsDatabase.getInstance(appContext)
    val repository: LyricsRepository = LyricsRepository(database.lyricsDao())
    val preferences: WidgetPreferences = WidgetPreferences(appContext)

    private val _playback = MutableStateFlow(PlaybackSnapshot())
    val playback: StateFlow<PlaybackSnapshot> = _playback.asStateFlow()

    private val _lyricsState = MutableStateFlow<LyricsLoadState>(LyricsLoadState.Idle)
    val lyricsState: StateFlow<LyricsLoadState> = _lyricsState.asStateFlow()

    private val _albumArt = MutableStateFlow<Bitmap?>(null)
    val albumArt: StateFlow<Bitmap?> = _albumArt.asStateFlow()

    private val _activeLineIndex = MutableStateFlow(-1)
    val activeLineIndex: StateFlow<Int> = _activeLineIndex.asStateFlow()

    private val _currentPositionMs = MutableStateFlow(0L)
    val currentPositionMs: StateFlow<Long> = _currentPositionMs.asStateFlow()

    private val _settings = MutableStateFlow(WidgetSettings())
    val settings: StateFlow<WidgetSettings> = _settings.asStateFlow()

    private val _hasNotificationAccess = MutableStateFlow(false)
    val hasNotificationAccess: StateFlow<Boolean> = _hasNotificationAccess.asStateFlow()

    @Volatile
    private var activeController: MediaController? = null
    private var lastFetchedKey: String = ""
    private var fetchJob: Job? = null
    private var tickerJob: Job? = null
    private var lastWidgetLineIndex: Int = -999
    private var lastWidgetProgressBucket: Int = -1
    private var previewTrack: TrackLyrics? = null

    init {
        refreshPermissionState()
        scope.launch {
            preferences.settingsFlow.collectLatest { updated ->
                _settings.value = updated
                pushWidgetUpdate()
            }
        }
    }

    fun refreshPermissionState() {
        val granted = isNotificationListenerEnabled(appContext)
        val changed = _hasNotificationAccess.value != granted
        _hasNotificationAccess.value = granted
        if (changed) {
            pushWidgetUpdate()
        }
    }

    fun onActiveControllerChanged(controller: MediaController?) {
        activeController = controller
        if (previewTrack != null && controller?.playbackState?.state == PlaybackState.STATE_PLAYING) {
            // Real music started playing — hand control back from Preview Mode seamlessly
            previewTrack = null
        }
        if (previewTrack != null) return

        if (controller == null) {
            _playback.value = PlaybackSnapshot(hasActiveSession = false)
            _albumArt.value = null
            _lyricsState.value = LyricsLoadState.Idle
            _activeLineIndex.value = -1
            _currentPositionMs.value = 0L
            lastFetchedKey = ""
            stopTicker()
            pushWidgetUpdate()
            return
        }
        updateFromMetadataAndState(controller.metadata, controller.playbackState, controller.packageName)
    }

    fun onMetadataChanged(metadata: MediaMetadata?, packageName: String) {
        if (previewTrack != null) return
        val controller = activeController
        updateFromMetadataAndState(metadata, controller?.playbackState, packageName)
    }

    fun onPlaybackStateChanged(state: PlaybackState?, packageName: String) {
        if (previewTrack != null && state?.state != PlaybackState.STATE_PLAYING) return
        if (previewTrack != null && state?.state == PlaybackState.STATE_PLAYING) {
            previewTrack = null
        }
        val controller = activeController
        updateFromMetadataAndState(controller?.metadata, state, packageName)
    }

    private fun updateFromMetadataAndState(
        metadata: MediaMetadata?,
        state: PlaybackState?,
        packageName: String,
    ) {
        val title = metadata?.getString(MediaMetadata.METADATA_KEY_TITLE)
            ?: metadata?.getString(MediaMetadata.METADATA_KEY_DISPLAY_TITLE)
            ?: ""
        val artist = metadata?.getString(MediaMetadata.METADATA_KEY_ARTIST)
            ?: metadata?.getString(MediaMetadata.METADATA_KEY_ALBUM_ARTIST)
            ?: metadata?.getString(MediaMetadata.METADATA_KEY_DISPLAY_SUBTITLE)
            ?: ""
        val album = metadata?.getString(MediaMetadata.METADATA_KEY_ALBUM) ?: ""
        val duration = metadata?.getLong(MediaMetadata.METADATA_KEY_DURATION)?.coerceAtLeast(0L) ?: 0L
        val rawArt = metadata?.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART)
            ?: metadata?.getBitmap(MediaMetadata.METADATA_KEY_ART)
            ?: metadata?.getBitmap(MediaMetadata.METADATA_KEY_DISPLAY_ICON)

        val isPlaying = state?.state == PlaybackState.STATE_PLAYING
        val position = state?.position?.coerceAtLeast(0L) ?: 0L
        val updatedAt = state?.lastPositionUpdateTime?.takeIf { it > 0L } ?: SystemClock.elapsedRealtime()
        val speed = state?.playbackSpeed?.takeIf { it > 0f } ?: 1f

        if (title.isBlank() && artist.isBlank()) {
            _playback.value = PlaybackSnapshot(hasActiveSession = false, packageName = packageName)
            _albumArt.value = null
            _lyricsState.value = LyricsLoadState.Idle
            _activeLineIndex.value = -1
            _currentPositionMs.value = 0L
            stopTicker()
            pushWidgetUpdate()
            return
        }

        val snapshot = PlaybackSnapshot(
            title = title,
            artist = artist,
            album = album,
            durationMs = duration,
            positionMs = position,
            isPlaying = isPlaying,
            isPreview = false,
            packageName = packageName,
            hasActiveSession = true,
            updatedAtElapsedMs = updatedAt,
            playbackSpeed = speed,
        )
        _playback.value = snapshot
        _currentPositionMs.value = snapshot.estimatedPositionMs(SystemClock.elapsedRealtime())

        if (rawArt != null) {
            _albumArt.value = createSafeRoundedBitmap(rawArt, 192, 22f)
        } else {
            val prevKey = lastFetchedKey
            val newKey = LrcParser.buildTrackKey(LrcParser.cleanTrackTitle(title), artist)
            if (prevKey != newKey) {
                _albumArt.value = null
            }
        }

        val trackKey = LrcParser.buildTrackKey(LrcParser.cleanTrackTitle(title), artist)
        if (trackKey != lastFetchedKey) {
            lastFetchedKey = trackKey
            lastWidgetLineIndex = -999
            fetchLyrics(title, artist, album, duration, forceRefresh = false)
        } else {
            recomputeActiveLine(pushIfChanged = false)
        }

        if (isPlaying) {
            startTicker()
        } else {
            stopTicker()
        }
        pushWidgetUpdate()
    }

    fun retryCurrentLyrics() {
        val current = _playback.value
        if (current.isPreview) return
        if (current.title.isBlank()) return
        fetchLyrics(current.title, current.artist, current.album, current.durationMs, forceRefresh = true)
    }

    private fun fetchLyrics(
        title: String,
        artist: String,
        album: String,
        durationMs: Long,
        forceRefresh: Boolean,
    ) {
        fetchJob?.cancel()
        _lyricsState.value = LyricsLoadState.Loading(title, artist)
        _activeLineIndex.value = -1
        pushWidgetUpdate()

        fetchJob = scope.launch {
            when (val result = repository.getLyricsForTrack(title, artist, album, durationMs, forceRefresh)) {
                is LyricsFetchResult.Success -> {
                    _lyricsState.value = LyricsLoadState.Ready(result.lyrics)
                    recomputeActiveLine(pushIfChanged = false)
                    pushWidgetUpdate()
                }
                is LyricsFetchResult.NotFound -> {
                    _lyricsState.value = LyricsLoadState.NotFound(title, artist, result.message)
                    _activeLineIndex.value = -1
                    pushWidgetUpdate()
                }
            }
        }
    }

    fun startPreview(track: TrackLyrics) {
        fetchJob?.cancel()
        previewTrack = track
        val effectiveDuration = if (track.durationMs > 0L) {
            track.durationMs
        } else {
            ((track.lines.lastOrNull()?.timestampMs ?: 40_000L) + 6_000L)
        }
        val now = SystemClock.elapsedRealtime()
        _playback.value = PlaybackSnapshot(
            title = track.trackName,
            artist = track.artistName,
            album = track.albumName,
            durationMs = effectiveDuration,
            positionMs = 0L,
            isPlaying = true,
            isPreview = true,
            hasActiveSession = true,
            updatedAtElapsedMs = now,
            playbackSpeed = 1f,
        )
        _albumArt.value = null
        _lyricsState.value = LyricsLoadState.Ready(track)
        _currentPositionMs.value = 0L
        _activeLineIndex.value = if (track.lines.isNotEmpty()) 0 else -1
        lastWidgetLineIndex = -999
        startTicker()
        pushWidgetUpdate()
    }

    fun stopPreview() {
        previewTrack = null
        val controller = activeController
        if (controller != null && controller.metadata != null) {
            onActiveControllerChanged(controller)
        } else {
            _playback.value = PlaybackSnapshot(hasActiveSession = false)
            _lyricsState.value = LyricsLoadState.Idle
            _activeLineIndex.value = -1
            _currentPositionMs.value = 0L
            lastFetchedKey = ""
            stopTicker()
            pushWidgetUpdate()
        }
    }

    fun togglePlayPause() {
        val current = _playback.value
        if (current.isPreview) {
            val now = SystemClock.elapsedRealtime()
            val pos = current.estimatedPositionMs(now)
            val willPlay = !current.isPlaying
            _playback.value = current.copy(
                positionMs = pos,
                isPlaying = willPlay,
                updatedAtElapsedMs = now,
            )
            if (willPlay) startTicker() else stopTicker()
            pushWidgetUpdate()
            return
        }

        val controls = activeController?.transportControls ?: return
        if (current.isPlaying) {
            controls.pause()
        } else {
            controls.play()
        }
    }

    fun skipNext() {
        val current = _playback.value
        if (current.isPreview) {
            val lines = (_lyricsState.value as? LyricsLoadState.Ready)?.lyrics?.lines ?: return
            if (lines.isEmpty()) return
            val nextIdx = (_activeLineIndex.value + 1).coerceAtMost(lines.lastIndex)
            seekTo(lines[nextIdx].timestampMs)
            return
        }
        activeController?.transportControls?.skipToNext()
    }

    fun skipPrevious() {
        val current = _playback.value
        if (current.isPreview) {
            val lines = (_lyricsState.value as? LyricsLoadState.Ready)?.lyrics?.lines ?: return
            if (lines.isEmpty()) return
            val prevIdx = (_activeLineIndex.value - 1).coerceAtLeast(0)
            seekTo(lines[prevIdx].timestampMs)
            return
        }
        activeController?.transportControls?.skipToPrevious()
    }

    fun seekTo(positionMs: Long) {
        val current = _playback.value
        val clamped = if (current.durationMs > 0L) positionMs.coerceIn(0L, current.durationMs) else positionMs.coerceAtLeast(0L)
        if (current.isPreview) {
            _playback.value = current.copy(
                positionMs = clamped,
                updatedAtElapsedMs = SystemClock.elapsedRealtime(),
            )
            _currentPositionMs.value = clamped
            recomputeActiveLine(pushIfChanged = true)
            return
        }
        activeController?.transportControls?.seekTo(clamped)
        _currentPositionMs.value = clamped
        recomputeActiveLine(pushIfChanged = true)
    }

    fun updateSettings(transform: (WidgetSettings) -> WidgetSettings) {
        scope.launch {
            preferences.update(transform)
        }
    }

    fun pushWidgetUpdate() {
        val snapshot = _playback.value
        val state = _lyricsState.value
        val pos = _currentPositionMs.value
        val duration = snapshot.durationMs
        val progressBucket = if (duration > 0L) ((pos * 100L) / duration).toInt().coerceIn(0, 100) else 0
        lastWidgetLineIndex = _activeLineIndex.value
        lastWidgetProgressBucket = progressBucket

        LyricsWidgetRenderer.updateAllWidgets(
            context = appContext,
            playback = snapshot,
            lyricsState = state,
            activeLineIndex = _activeLineIndex.value,
            positionMs = pos,
            settings = _settings.value,
            albumArt = _albumArt.value,
            hasNotificationAccess = _hasNotificationAccess.value,
        )
    }

    private fun startTicker() {
        if (tickerJob?.isActive == true) return
        tickerJob = scope.launch {
            while (isActive) {
                val snap = _playback.value
                if (!snap.isPlaying) break
                val now = SystemClock.elapsedRealtime()
                var pos = snap.estimatedPositionMs(now)
                if (snap.isPreview && snap.durationMs > 0L && pos >= snap.durationMs) {
                    // Loop preview smoothly so the widget stays lively while testing
                    _playback.value = snap.copy(positionMs = 0L, updatedAtElapsedMs = now)
                    pos = 0L
                }
                _currentPositionMs.value = pos
                recomputeActiveLine(pushIfChanged = true)
                delay(400L)
            }
        }
    }

    private fun stopTicker() {
        tickerJob?.cancel()
        tickerJob = null
    }

    private fun recomputeActiveLine(pushIfChanged: Boolean) {
        val ready = _lyricsState.value as? LyricsLoadState.Ready ?: return
        if (!ready.lyrics.isSynced) {
            if (_activeLineIndex.value != 0 && ready.lyrics.lines.isNotEmpty()) {
                _activeLineIndex.value = 0
                if (pushIfChanged) pushWidgetUpdate()
            }
            return
        }
        val idx = LrcParser.findActiveLineIndex(ready.lyrics.lines, _currentPositionMs.value)
        val lineChanged = idx != _activeLineIndex.value
        _activeLineIndex.value = idx

        val duration = _playback.value.durationMs
        val progressBucket = if (duration > 0L) ((_currentPositionMs.value * 100L) / duration).toInt().coerceIn(0, 100) else 0
        val progressStepped = kotlin.math.abs(progressBucket - lastWidgetProgressBucket) >= 3

        if (pushIfChanged && (lineChanged || idx != lastWidgetLineIndex || progressStepped)) {
            pushWidgetUpdate()
        }
    }

    private fun createSafeRoundedBitmap(source: Bitmap, maxDim: Int, cornerRadiusPx: Float): Bitmap {
        val scaled = if (source.width > maxDim || source.height > maxDim) {
            val ratio = minOf(maxDim.toFloat() / source.width, maxDim.toFloat() / source.height)
            val w = (source.width * ratio).toInt().coerceAtLeast(1)
            val h = (source.height * ratio).toInt().coerceAtLeast(1)
            Bitmap.createScaledBitmap(source, w, h, true)
        } else {
            source
        }

        val size = minOf(scaled.width, scaled.height)
        val output = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(output)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        val rect = Rect(0, 0, size, size)
        val srcLeft = (scaled.width - size) / 2
        val srcTop = (scaled.height - size) / 2
        val srcRect = Rect(srcLeft, srcTop, srcLeft + size, srcTop + size)

        canvas.drawRoundRect(RectF(rect), cornerRadiusPx, cornerRadiusPx, paint)
        paint.xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC_IN)
        canvas.drawBitmap(scaled, srcRect, rect, paint)
        return output
    }

    companion object {
        @Volatile
        private var INSTANCE: PlaybackCoordinator? = null

        fun getInstance(context: Context): PlaybackCoordinator {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: PlaybackCoordinator(context.applicationContext).also { INSTANCE = it }
            }
        }

        fun isNotificationListenerEnabled(context: Context): Boolean {
            val flat = Settings.Secure.getString(context.contentResolver, "enabled_notification_listeners")
                ?: return false
            val target = ComponentName(context, LyricsNotificationListenerService::class.java).flattenToString()
            return flat.split(":").any { it.equals(target, ignoreCase = true) || it.contains(context.packageName) }
        }
    }
}
