package com.example.ui

import android.app.Application
import android.graphics.Bitmap
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.model.LyricsLoadState
import com.example.data.model.PlaybackSnapshot
import com.example.data.model.ResolvedWidgetColors
import com.example.data.model.TrackLyrics
import com.example.data.model.WidgetSettings
import com.example.data.repository.LyricsRepository
import com.example.media.PlaybackCoordinator
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface SearchUiState {
    data object Idle : SearchUiState
    data object Searching : SearchUiState
    data class Results(val query: String, val tracks: List<TrackLyrics>) : SearchUiState
    data class Error(val message: String) : SearchUiState
}

class VerseBarViewModel(application: Application) : AndroidViewModel(application) {

    private val coordinator = PlaybackCoordinator.getInstance(application)
    private val repository = coordinator.repository

    val playback: StateFlow<PlaybackSnapshot> = coordinator.playback
    val lyricsState: StateFlow<LyricsLoadState> = coordinator.lyricsState
    val albumArt: StateFlow<Bitmap?> = coordinator.albumArt
    val albumArtColors: StateFlow<ResolvedWidgetColors?> = coordinator.albumArtColors
    val activeLineIndex: StateFlow<Int> = coordinator.activeLineIndex
    val currentPositionMs: StateFlow<Long> = coordinator.currentPositionMs
    val settings: StateFlow<WidgetSettings> = coordinator.settings
    val hasNotificationAccess: StateFlow<Boolean> = coordinator.hasNotificationAccess
    val isListenerConnected: StateFlow<Boolean> = coordinator.isListenerConnected

    val cachedLibrary: StateFlow<List<TrackLyrics>> = repository.cachedLibrary
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000L),
            initialValue = emptyList(),
        )

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _searchState = MutableStateFlow<SearchUiState>(SearchUiState.Idle)
    val searchState: StateFlow<SearchUiState> = _searchState.asStateFlow()

    private val _readerTrack = MutableStateFlow<TrackLyrics?>(null)
    val readerTrack: StateFlow<TrackLyrics?> = _readerTrack.asStateFlow()

    private var searchJob: Job? = null

    fun refreshPermissionState() {
        coordinator.refreshPermissionState()
    }

    fun onAppResumed() {
        coordinator.forceReconnectAndResync(userInitiated = false)
    }

    fun reconnectListener() {
        coordinator.forceReconnectAndResync(userInitiated = true)
    }

    fun togglePlayPause() = coordinator.togglePlayPause()

    fun skipNext() = coordinator.skipNext()

    fun skipPrevious() = coordinator.skipPrevious()

    fun seekTo(positionMs: Long) = coordinator.seekTo(positionMs)

    fun retryLyrics() = coordinator.retryCurrentLyrics()

    fun startDemoPreview() {
        coordinator.startPreview(LyricsRepository.buildDemoPreviewTrack())
    }

    fun previewTrackOnWidget(track: TrackLyrics) {
        viewModelScope.launch {
            if (!track.isPreviewSample) {
                repository.saveTrack(track)
            }
        }
        coordinator.startPreview(track)
    }

    fun stopPreview() {
        coordinator.stopPreview()
    }

    fun updateSettings(transform: (WidgetSettings) -> WidgetSettings) {
        coordinator.updateSettings(transform)
    }

    fun onSearchQueryChanged(query: String) {
        _searchQuery.value = query
        searchJob?.cancel()
        if (query.trim().length < 2) {
            _searchState.value = SearchUiState.Idle
            return
        }
        searchJob = viewModelScope.launch {
            delay(420L)
            executeSearch(query)
        }
    }

    fun submitSearch() {
        val query = _searchQuery.value
        if (query.isBlank()) return
        searchJob?.cancel()
        searchJob = viewModelScope.launch {
            executeSearch(query)
        }
    }

    fun clearSearch() {
        searchJob?.cancel()
        _searchQuery.value = ""
        _searchState.value = SearchUiState.Idle
    }

    private suspend fun executeSearch(query: String) {
        _searchState.value = SearchUiState.Searching
        val result = repository.searchTracks(query)
        result.fold(
            onSuccess = { tracks ->
                _searchState.value = SearchUiState.Results(query = query.trim(), tracks = tracks)
            },
            onFailure = { error ->
                _searchState.value = SearchUiState.Error(
                    error.localizedMessage ?: "Couldn't search lyrics right now.",
                )
            },
        )
    }

    fun openReader(track: TrackLyrics) {
        _readerTrack.value = track
    }

    fun closeReader() {
        _readerTrack.value = null
    }

    fun saveTrackOffline(track: TrackLyrics) {
        viewModelScope.launch {
            repository.saveTrack(track)
        }
    }

    fun deleteCachedTrack(trackKey: String) {
        viewModelScope.launch {
            repository.deleteTrack(trackKey)
        }
    }

    fun clearCache() {
        viewModelScope.launch {
            repository.clearCache()
        }
    }
}
