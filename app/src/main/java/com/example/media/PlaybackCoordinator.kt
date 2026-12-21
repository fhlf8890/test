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
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import com.example.data.local.LyricsDatabase
import com.example.data.local.WidgetPreferences
import com.example.data.model.KaraokeTiming
import com.example.data.model.LyricsLoadState
import com.example.data.model.PlaybackSnapshot
import com.example.data.model.ResolvedWidgetColors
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
import java.util.concurrent.atomic.AtomicBoolean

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

    private val _albumArtColors = MutableStateFlow<ResolvedWidgetColors?>(null)
    val albumArtColors: StateFlow<ResolvedWidgetColors?> = _albumArtColors.asStateFlow()

    private val _activeLineIndex = MutableStateFlow(-1)
    val activeLineIndex: StateFlow<Int> = _activeLineIndex.asStateFlow()

    private val _currentPositionMs = MutableStateFlow(0L)
    val currentPositionMs: StateFlow<Long> = _currentPositionMs.asStateFlow()

    private val _settings = MutableStateFlow(WidgetSettings())
    val settings: StateFlow<WidgetSettings> = _settings.asStateFlow()

    private val _hasNotificationAccess = MutableStateFlow(false)
    val hasNotificationAccess: StateFlow<Boolean> = _hasNotificationAccess.asStateFlow()

    private val _isListenerConnected = MutableStateFlow(LyricsNotificationListenerService.isConnected())
    val isListenerConnected: StateFlow<Boolean> = _isListenerConnected.asStateFlow()

    private val mainHandler = Handler(Looper.getMainLooper())
    private var sessionManager: MediaSessionManager? = null
    private var directListenerRegistered: Boolean = false
    @Volatile
    private var directSessionAccessOk: Boolean = false
    @Volatile
    private var lastRebindAttemptMs: Long = 0L

    private val sessionsListener = MediaSessionManager.OnActiveSessionsChangedListener { controllers ->
        attachBestController(controllers, forceNotify = false)
    }

    private val controllerCallback = object : MediaController.Callback() {
        override fun onMetadataChanged(metadata: MediaMetadata?) {
            val pkg = activeController?.packageName.orEmpty()
            this@PlaybackCoordinator.onMetadataChanged(metadata, pkg)
        }

        override fun onPlaybackStateChanged(state: PlaybackState?) {
            val pkg = activeController?.packageName.orEmpty()
            if (state?.state == PlaybackState.STATE_STOPPED || state?.state == PlaybackState.STATE_NONE) {
                attachMediaSessions(forceNotify = true)
            } else {
                this@PlaybackCoordinator.onPlaybackStateChanged(state, pkg)
            }
        }

        override fun onSessionDestroyed() {
            attachMediaSessions(forceNotify = true)
        }
    }

    @Volatile
    private var activeController: MediaController? = null
    private var lastFetchedKey: String = ""
    private var fetchJob: Job? = null
    private var tickerJob: Job? = null
    private var watchdogJob: Job? = null
    private var lastWidgetLineIndex: Int = -999
    private var lastWidgetProgressBucket: Int = -1
    private var lastWidgetSweepBucket: Int = -1
    private var previewTrack: TrackLyrics? = null
    private var lastArtBitmapId: Int = 0
    private val widgetRenderBusy = AtomicBoolean(false)

    init {
        refreshPermissionState()
        if (_hasNotificationAccess.value) {
            attachMediaSessions(forceNotify = true, allowSystemRebind = true, reregister = true)
        }
        startWatchdogIfNeeded()
        scope.launch {
            preferences.settingsFlow.collectLatest { updated ->
                val offsetChanged = updated.syncOffsetMs != _settings.value.syncOffsetMs
                val keepAliveChanged = updated.keepAliveEnabled != _settings.value.keepAliveEnabled
                val enabledChanged = updated.widgetEnabled != _settings.value.widgetEnabled
                val styleChanged = updated.copy(
                    syncOffsetMs = 0L,
                    keepAliveEnabled = true,
                    freeWidthCells = 2,
                    freeHeightCells = 2,
                ) != _settings.value.copy(
                    syncOffsetMs = 0L,
                    keepAliveEnabled = true,
                    freeWidthCells = 2,
                    freeHeightCells = 2,
                )
                _settings.value = updated
                if (enabledChanged) {
                    if (!updated.widgetEnabled) {
                        stopTicker()
                        watchdogJob?.cancel()
                        fetchJob?.cancel()
                        unregisterDirectSessions()
                        LyricsSyncService.stop(appContext)
                        pushFullWidgetUpdate()
                    } else {
                        refreshPermissionState()
                        if (_hasNotificationAccess.value) {
                            attachMediaSessions(forceNotify = true, allowSystemRebind = true, reregister = true)
                        }
                        startWatchdogIfNeeded()
                        ensureBackgroundServiceState()
                        pushFullWidgetUpdate()
                    }
                    return@collectLatest
                }
                if (keepAliveChanged) {
                    ensureBackgroundServiceState()
                    startWatchdogIfNeeded()
                }
                if (offsetChanged && updated.widgetEnabled) {
                    recomputeAndSyncWidget(forceFull = false, forcePartial = true)
                }
                if (styleChanged) {
                    pushFullWidgetUpdate()
                }
            }
        }
    }

    private fun updateConnectionBadge() {
        _isListenerConnected.value = LyricsNotificationListenerService.isConnected() || directSessionAccessOk
    }

    fun refreshPermissionState() {
        val granted = isNotificationListenerEnabled(appContext)
        val changed = _hasNotificationAccess.value != granted
        _hasNotificationAccess.value = granted
        if (!granted) {
            directSessionAccessOk = false
            unregisterDirectSessions()
        }
        updateConnectionBadge()
        if (changed) {
            if (granted) {
                attachMediaSessions(forceNotify = true, allowSystemRebind = true, reregister = true)
            }
            pushFullWidgetUpdate()
        }
        ensureBackgroundServiceState()
        startWatchdogIfNeeded()
    }

    fun setListenerConnected(connected: Boolean) {
        updateConnectionBadge()
        if (connected) {
            ensureBackgroundServiceState()
        }
    }

    /**
     * Attaches directly to MediaSessionManager whenever Notification Access is granted—
     * even if the OS (especially MIUI/HyperOS after clearing Recents) hasn't finished
     * rebinding NotificationListenerService.onListenerConnected() yet.
     */
    fun attachMediaSessions(
        forceNotify: Boolean = false,
        allowSystemRebind: Boolean = false,
        reregister: Boolean = false,
    ) {
        if (!_settings.value.widgetEnabled || !_hasNotificationAccess.value) {
            directSessionAccessOk = false
            unregisterDirectSessions()
            updateConnectionBadge()
            return
        }
        val manager = sessionManager
            ?: (appContext.getSystemService(Context.MEDIA_SESSION_SERVICE) as? MediaSessionManager)
            ?: return
        sessionManager = manager
        val component = ComponentName(appContext, LyricsNotificationListenerService::class.java)
        try {
            if (!directListenerRegistered || reregister) {
                try {
                    manager.removeOnActiveSessionsChangedListener(sessionsListener)
                } catch (_: Exception) {
                }
                manager.addOnActiveSessionsChangedListener(sessionsListener, component, mainHandler)
                directListenerRegistered = true
            }
            val controllers = manager.getActiveSessions(component)
            directSessionAccessOk = true
            updateConnectionBadge()
            attachBestController(controllers, forceNotify = forceNotify)
        } catch (_: SecurityException) {
            directSessionAccessOk = false
            directListenerRegistered = false
            updateConnectionBadge()
            if (allowSystemRebind && !LyricsNotificationListenerService.isConnected()) {
                maybeRequestSystemRebind(force = false)
            }
        } catch (_: Exception) {
            // Transient binder error — watchdog will retry shortly
        }
    }

    private fun unregisterDirectSessions() {
        try {
            sessionManager?.removeOnActiveSessionsChangedListener(sessionsListener)
        } catch (_: Exception) {
        }
        directListenerRegistered = false
        try {
            activeController?.unregisterCallback(controllerCallback)
        } catch (_: Exception) {
        }
    }

    private fun maybeRequestSystemRebind(force: Boolean) {
        if (!isNotificationListenerEnabled(appContext)) return
        val now = SystemClock.elapsedRealtime()
        if (!force && now - lastRebindAttemptMs < 20_000L) return
        lastRebindAttemptMs = now
        LyricsNotificationListenerService.requestSystemRebind(appContext)
    }

    private fun attachBestController(controllers: List<MediaController>?, forceNotify: Boolean) {
        val best = controllers
            ?.sortedWith(
                compareBy<MediaController>(
                    { controller ->
                        when (controller.playbackState?.state) {
                            PlaybackState.STATE_PLAYING -> 0
                            PlaybackState.STATE_BUFFERING -> 1
                            PlaybackState.STATE_PAUSED -> 2
                            PlaybackState.STATE_CONNECTING -> 3
                            else -> 4
                        }
                    },
                    { controller -> if (hasTrackMetadata(controller)) 0 else 1 },
                )
            )
            ?.firstOrNull()

        val sameToken = best != null && best.sessionToken == activeController?.sessionToken
        if (sameToken && !forceNotify) {
            onActiveControllerChanged(best)
            return
        }

        try {
            activeController?.unregisterCallback(controllerCallback)
        } catch (_: Exception) {
        }
        activeController = best
        if (best != null) {
            try {
                best.registerCallback(controllerCallback, mainHandler)
            } catch (_: Exception) {
            }
        }
        onActiveControllerChanged(best)
    }

    private fun hasTrackMetadata(controller: MediaController): Boolean {
        val meta = controller.metadata ?: return false
        val title = meta.getString(MediaMetadata.METADATA_KEY_TITLE)
            ?: meta.getString(MediaMetadata.METADATA_KEY_DISPLAY_TITLE)
        return !title.isNullOrBlank()
    }

    /**
     * Ensures media sessions are attached directly and requests an OS rebind if the
     * notification listener service was dropped after clearing Recents or battery optimization.
     */
    fun forceReconnectAndResync(userInitiated: Boolean = false) {
        refreshPermissionState()
        if (!_settings.value.widgetEnabled) {
            LyricsSyncService.stop(appContext)
            pushFullWidgetUpdate()
            return
        }
        if (_hasNotificationAccess.value) {
            attachMediaSessions(
                forceNotify = true,
                allowSystemRebind = true,
                reregister = true,
            )
            if (!LyricsNotificationListenerService.isConnected()) {
                maybeRequestSystemRebind(force = userInitiated)
            }
            ensureBackgroundServiceState()
        }
        pushFullWidgetUpdate()
    }

    fun ensureBackgroundServiceState() {
        val shouldRun = _settings.value.widgetEnabled &&
            _settings.value.keepAliveEnabled &&
            _hasNotificationAccess.value &&
            (LyricsWidgetRenderer.hasAnyWidgets(appContext) || _playback.value.isPlaying)

        if (shouldRun) {
            val snap = _playback.value
            val showTrack = snap.hasActiveSession && !snap.isPreview
            LyricsSyncService.startOrUpdate(
                context = appContext,
                title = if (showTrack) snap.title else "",
                subtitle = if (showTrack) snap.artist else "",
                isPlaying = showTrack && snap.isPlaying,
            )
        } else {
            LyricsSyncService.stop(appContext)
        }
    }

    private fun startWatchdogIfNeeded() {
        watchdogJob?.cancel()
        if (!_settings.value.widgetEnabled || !_hasNotificationAccess.value) return
        watchdogJob = scope.launch {
            while (isActive) {
                delay(5_000L)
                val serviceConnected = LyricsNotificationListenerService.isConnected()
                // Always try direct MediaSessionManager query if not connected or nothing is playing
                if (!serviceConnected || !directSessionAccessOk || (!_playback.value.isPlaying && previewTrack == null)) {
                    attachMediaSessions(forceNotify = false, allowSystemRebind = true, reregister = !directListenerRegistered)
                }
                if (!serviceConnected && !directSessionAccessOk) {
                    maybeRequestSystemRebind(force = false)
                }
                updateConnectionBadge()
            }
        }
    }

    fun onActiveControllerChanged(controller: MediaController?) {
        activeController = controller
        if (previewTrack != null && controller?.playbackState?.state == PlaybackState.STATE_PLAYING) {
            previewTrack = null
        }
        if (previewTrack != null) return

        if (controller == null) {
            _playback.value = PlaybackSnapshot(hasActiveSession = false)
            _albumArt.value = null
            _albumArtColors.value = null
            com.example.widget.AlbumArtBackgroundRenderer.clearCache()
            lastArtBitmapId = 0
            _lyricsState.value = LyricsLoadState.Idle
            _activeLineIndex.value = -1
            _currentPositionMs.value = 0L
            lastFetchedKey = ""
            stopTicker()
            pushFullWidgetUpdate()
            ensureBackgroundServiceState()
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
        val prevSnapshot = _playback.value
        val position = state?.position?.coerceAtLeast(0L) ?: 0L
        val updatedAt = state?.lastPositionUpdateTime?.takeIf { it > 0L } ?: SystemClock.elapsedRealtime()
        val speed = state?.playbackSpeed?.takeIf { it > 0f } ?: 1f

        if (title.isBlank() && artist.isBlank()) {
            _playback.value = PlaybackSnapshot(hasActiveSession = false, packageName = packageName)
            _albumArt.value = null
            _albumArtColors.value = null
            lastArtBitmapId = 0
            _lyricsState.value = LyricsLoadState.Idle
            _activeLineIndex.value = -1
            _currentPositionMs.value = 0L
            stopTicker()
            pushFullWidgetUpdate()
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
        _currentPositionMs.value = snapshot.estimatedPositionMs(
            SystemClock.elapsedRealtime(),
            offsetMs = _settings.value.syncOffsetMs,
        )

        var artChanged = false
        val trackKey = LrcParser.buildTrackKey(LrcParser.cleanTrackTitle(title), artist)
        val trackChanged = trackKey != lastFetchedKey

        if (rawArt != null) {
            val hash = rawArt.generationId
            if (trackChanged || hash != lastArtBitmapId) {
                // Keep widget bitmap compact (128x128) so Binder IPC stays ultra-fast,
                // while rendering crisp frosted Album Photo backgrounds from the full unrounded rawArt.
                val rounded = createSafeRoundedBitmap(rawArt, 128, 18f)
                com.example.widget.AlbumArtBackgroundRenderer.prepareFromRaw(rawArt, rounded.generationId)
                _albumArt.value = rounded
                _albumArtColors.value = AlbumArtPaletteExtractor.extract(rawArt)
                lastArtBitmapId = hash
                artChanged = true
            }
        } else if (trackChanged && _albumArt.value != null) {
            _albumArt.value = null
            _albumArtColors.value = null
            com.example.widget.AlbumArtBackgroundRenderer.clearCache()
            lastArtBitmapId = 0
            artChanged = true
        }

        val playStateChanged = prevSnapshot.isPlaying != isPlaying
        if (trackChanged) {
            lastFetchedKey = trackKey
            lastWidgetLineIndex = -999
            fetchLyrics(title, artist, album, duration, forceRefresh = false)
            pushFullWidgetUpdate()
            ensureBackgroundServiceState()
        } else if (artChanged || playStateChanged) {
            recomputeActiveLineOnly()
            pushFullWidgetUpdate()
            ensureBackgroundServiceState()
        } else {
            // Position jump / seek event — push lightweight partial update immediately
            recomputeAndSyncWidget(forceFull = false, forcePartial = true)
        }

        if (isPlaying) {
            restartPrecisionTicker()
        } else {
            stopTicker()
        }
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
        pushPartialWidgetUpdate()

        fetchJob = scope.launch {
            when (val result = repository.getLyricsForTrack(title, artist, album, durationMs, forceRefresh)) {
                is LyricsFetchResult.Success -> {
                    _lyricsState.value = LyricsLoadState.Ready(result.lyrics)
                    recomputeAndSyncWidget(forceFull = true, forcePartial = false)
                    if (_playback.value.isPlaying) {
                        restartPrecisionTicker()
                    }
                }
                is LyricsFetchResult.NotFound -> {
                    _lyricsState.value = LyricsLoadState.NotFound(title, artist, result.message)
                    _activeLineIndex.value = -1
                    pushPartialWidgetUpdate()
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
        _albumArtColors.value = null
        lastArtBitmapId = 0
        _lyricsState.value = LyricsLoadState.Ready(track)
        _currentPositionMs.value = 0L
        _activeLineIndex.value = if (track.lines.isNotEmpty()) 0 else -1
        lastWidgetLineIndex = -999
        pushFullWidgetUpdate()
        restartPrecisionTicker()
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
            pushFullWidgetUpdate()
        }
    }

    fun togglePlayPause() {
        val current = _playback.value
        val now = SystemClock.elapsedRealtime()
        if (current.isPreview) {
            val pos = current.estimatedPositionMs(now, offsetMs = 0L)
            val willPlay = !current.isPlaying
            _playback.value = current.copy(
                positionMs = pos,
                isPlaying = willPlay,
                updatedAtElapsedMs = now,
            )
            if (willPlay) restartPrecisionTicker() else stopTicker()
            pushFullWidgetUpdate()
            return
        }

        val controls = activeController?.transportControls ?: return
        val willPlay = !current.isPlaying
        if (willPlay) {
            controls.play()
        } else {
            controls.pause()
        }
        // Optimistic instant visual feedback on widget & UI
        _playback.value = current.copy(
            positionMs = current.estimatedPositionMs(now, offsetMs = 0L),
            isPlaying = willPlay,
            updatedAtElapsedMs = now,
        )
        if (willPlay) restartPrecisionTicker() else stopTicker()
        pushFullWidgetUpdate()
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
        val clamped = if (current.durationMs > 0L) {
            positionMs.coerceIn(0L, current.durationMs)
        } else {
            positionMs.coerceAtLeast(0L)
        }
        val now = SystemClock.elapsedRealtime()
        if (current.isPreview) {
            _playback.value = current.copy(positionMs = clamped, updatedAtElapsedMs = now)
            _currentPositionMs.value = clamped
            recomputeAndSyncWidget(forceFull = false, forcePartial = true)
            restartPrecisionTicker()
            return
        }
        activeController?.transportControls?.seekTo(clamped)
        _playback.value = current.copy(positionMs = clamped, updatedAtElapsedMs = now)
        _currentPositionMs.value = clamped
        recomputeAndSyncWidget(forceFull = false, forcePartial = true)
        if (current.isPlaying) restartPrecisionTicker()
    }

    fun updateSettings(transform: (WidgetSettings) -> WidgetSettings) {
        scope.launch {
            preferences.update(transform)
        }
    }

    fun pushWidgetUpdate() = pushFullWidgetUpdate()

    private fun pushFullWidgetUpdate() {
        val snapshot = _playback.value
        val state = _lyricsState.value
        val pos = _currentPositionMs.value
        val duration = snapshot.durationMs
        lastWidgetLineIndex = _activeLineIndex.value
        lastWidgetProgressBucket = if (duration > 0L) ((pos * 100L) / duration).toInt().coerceIn(0, 100) else 0

        LyricsWidgetRenderer.updateAllWidgets(
            context = appContext,
            playback = snapshot,
            lyricsState = state,
            activeLineIndex = _activeLineIndex.value,
            positionMs = pos,
            settings = _settings.value,
            albumArt = _albumArt.value,
            albumArtColors = _albumArtColors.value,
            hasNotificationAccess = _hasNotificationAccess.value,
        )
    }

    /**
     * Lightweight delta update for lyric line switches and progress bar steps.
     * Skips re-sending the album art Bitmap over Binder IPC so home-screen launchers
     * render the new line with near-zero delay!
     */
    private fun pushPartialWidgetUpdate(allowDropIfBusy: Boolean = false) {
        if (allowDropIfBusy && !widgetRenderBusy.compareAndSet(false, true)) return
        if (!allowDropIfBusy) widgetRenderBusy.set(true)

        val snapshot = _playback.value
        val state = _lyricsState.value
        val lineIdx = _activeLineIndex.value
        val pos = _currentPositionMs.value
        val currentSettings = _settings.value
        val artColors = _albumArtColors.value
        val hasAccess = _hasNotificationAccess.value
        val duration = snapshot.durationMs
        lastWidgetLineIndex = lineIdx
        lastWidgetProgressBucket = if (duration > 0L) ((pos * 100L) / duration).toInt().coerceIn(0, 100) else 0

        scope.launch(Dispatchers.Default) {
            try {
                LyricsWidgetRenderer.partiallyUpdateLyrics(
                    context = appContext,
                    playback = snapshot,
                    lyricsState = state,
                    activeLineIndex = lineIdx,
                    positionMs = pos,
                    settings = currentSettings,
                    albumArtColors = artColors,
                    hasNotificationAccess = hasAccess,
                )
            } finally {
                widgetRenderBusy.set(false)
            }
        }
    }

    /**
     * Precision event-scheduled ticker:
     * Instead of blindly polling every 400ms (which causes noticeable lyric lag),
     * wakes up right at the exact millisecond the NEXT lyric line starts!
     * Progress ticks occur smoothly every ~1000ms without re-sending bitmaps.
     */
    private fun restartPrecisionTicker() {
        tickerJob?.cancel()
        if (!_settings.value.widgetEnabled) return
        tickerJob = scope.launch {
            while (isActive) {
                val snap = _playback.value
                if (!snap.isPlaying || !_settings.value.widgetEnabled) break

                val now = SystemClock.elapsedRealtime()
                val offset = _settings.value.syncOffsetMs
                var pos = snap.estimatedPositionMs(now, offsetMs = offset)

                if (snap.isPreview && snap.durationMs > 0L && snap.estimatedPositionMs(now, 0L) >= snap.durationMs) {
                    _playback.value = snap.copy(positionMs = 0L, updatedAtElapsedMs = now)
                    pos = 0L
                }

                _currentPositionMs.value = pos
                recomputeAndSyncWidget(forceFull = false, forcePartial = false)

                val waitMs = computeDelayToNextEventMs(pos, snap.playbackSpeed)
                delay(waitMs)
            }
        }
    }

    private fun computeDelayToNextEventMs(currentAdjustedPosMs: Long, speed: Float): Long {
        val safeSpeed = speed.coerceAtLeast(0.25f)
        val ready = _lyricsState.value as? LyricsLoadState.Ready
        val maxIdleTickMs = if (_settings.value.karaokeSweepEnabled && ready?.lyrics?.isSynced == true) 100L else 1000L
        if (ready == null || !ready.lyrics.isSynced || ready.lyrics.lines.isEmpty()) {
            return 1000L
        }
        val lines = ready.lyrics.lines
        val currentIdx = LrcParser.findActiveLineIndex(lines, currentAdjustedPosMs)
        val nextLine = lines.getOrNull(currentIdx + 1) ?: return maxIdleTickMs
        val deltaTrackMs = (nextLine.timestampMs - currentAdjustedPosMs).coerceAtLeast(16L)
        val realWaitMs = (deltaTrackMs / safeSpeed).toLong() + 12L
        return realWaitMs.coerceIn(24L, maxIdleTickMs)
    }

    private fun stopTicker() {
        tickerJob?.cancel()
        tickerJob = null
    }

    private fun recomputeActiveLineOnly() {
        val ready = _lyricsState.value as? LyricsLoadState.Ready ?: return
        if (!ready.lyrics.isSynced) {
            _activeLineIndex.value = if (ready.lyrics.lines.isNotEmpty()) 0 else -1
            return
        }
        val pos = _playback.value.estimatedPositionMs(
            SystemClock.elapsedRealtime(),
            offsetMs = _settings.value.syncOffsetMs,
        )
        _currentPositionMs.value = pos
        _activeLineIndex.value = LrcParser.findActiveLineIndex(ready.lyrics.lines, pos)
    }

    private fun recomputeAndSyncWidget(forceFull: Boolean, forcePartial: Boolean) {
        val pos = _playback.value.estimatedPositionMs(
            SystemClock.elapsedRealtime(),
            offsetMs = _settings.value.syncOffsetMs,
        )
        _currentPositionMs.value = pos

        val ready = _lyricsState.value as? LyricsLoadState.Ready
        val newIdx = when {
            ready == null -> -1
            !ready.lyrics.isSynced -> if (ready.lyrics.lines.isNotEmpty()) 0 else -1
            else -> LrcParser.findActiveLineIndex(ready.lyrics.lines, pos)
        }
        val lineChanged = newIdx != _activeLineIndex.value || newIdx != lastWidgetLineIndex
        _activeLineIndex.value = newIdx

        val duration = _playback.value.durationMs
        val progressBucket = if (duration > 0L) ((pos * 100L) / duration).toInt().coerceIn(0, 100) else 0
        val progressStepped = kotlin.math.abs(progressBucket - lastWidgetProgressBucket) >= 2

        val sweepBucket = if (_settings.value.karaokeSweepEnabled && ready?.lyrics?.isSynced == true) {
            val p = KaraokeTiming.lineProgress(_lyricsState.value, _playback.value, newIdx, pos)
            (p * 64f).toInt().coerceIn(0, 64)
        } else {
            -1
        }
        val sweepStepped = sweepBucket != lastWidgetSweepBucket && _settings.value.karaokeSweepEnabled
        lastWidgetSweepBucket = sweepBucket

        when {
            forceFull -> pushFullWidgetUpdate()
            forcePartial || lineChanged -> pushPartialWidgetUpdate(allowDropIfBusy = false)
            progressStepped || sweepStepped -> pushPartialWidgetUpdate(allowDropIfBusy = true)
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
