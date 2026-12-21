package com.example

import android.Manifest
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.core.content.ContextCompat
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.WidgetSizePreset
import com.example.ui.VerseBarViewModel
import com.example.ui.screens.LibraryScreen
import com.example.ui.screens.StudioScreen
import com.example.ui.screens.StyleScreen
import com.example.ui.theme.VerseBarTheme
import com.example.widget.CompactLyricsWidgetProvider
import com.example.widget.FreeLyricsWidgetProvider
import com.example.widget.LyricsWidgetProvider
import com.example.widget.MiniLyricsWidgetProvider
import com.example.widget.StageLyricsWidgetProvider
import kotlinx.coroutines.launch

enum class VerseBarTab(
    val route: String,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
) {
    PLAYING("playing", R.string.nav_studio, Icons.Rounded.MusicNote, Icons.Outlined.MusicNote),
    CUSTOMIZE("customize", R.string.nav_style, Icons.Rounded.Tune, Icons.Outlined.Tune),
    SEARCH("search", R.string.nav_library, Icons.Rounded.Search, Icons.Outlined.Search),
}

class MainActivity : ComponentActivity() {

    private val viewModel: VerseBarViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        setContent {
            val settings by viewModel.settings.collectAsStateWithLifecycle()
            VerseBarTheme(fontOption = settings.fontOption) {
                VerseBarApp(
                    viewModel = viewModel,
                    onOpenNotificationSettings = { openNotificationAccessSettings() },
                    onOpenBatterySettings = { openBatterySettings() },
                    onRequestPinWidget = { sizePreset ->
                        requestPinWidget(sizePreset, settings.freeWidthCells, settings.freeHeightCells)
                    },
                )
            }
        }
    }

    private fun openNotificationAccessSettings() {
        val intent = Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        startActivity(intent)
    }

    private fun openBatterySettings() {
        try {
            val intent = Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            startActivity(intent)
        } catch (_: Exception) {
            val fallback = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                data = Uri.fromParts("package", packageName, null)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            startActivity(fallback)
        }
    }

    private fun requestPinWidget(
        sizePreset: WidgetSizePreset,
        freeWidthCells: Int = 2,
        freeHeightCells: Int = 2,
    ): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return false
        val appWidgetManager = AppWidgetManager.getInstance(this)
        if (!appWidgetManager.isRequestPinAppWidgetSupported) return false
        val targetClass = when (sizePreset) {
            WidgetSizePreset.COMPACT -> CompactLyricsWidgetProvider::class.java
            WidgetSizePreset.MINI -> MiniLyricsWidgetProvider::class.java
            WidgetSizePreset.MAIN -> LyricsWidgetProvider::class.java
            WidgetSizePreset.STAGE -> StageLyricsWidgetProvider::class.java
            WidgetSizePreset.FREE -> when {
                freeHeightCells <= 1 && freeWidthCells <= 3 -> CompactLyricsWidgetProvider::class.java
                freeHeightCells <= 1 -> MiniLyricsWidgetProvider::class.java
                freeWidthCells <= 2 -> FreeLyricsWidgetProvider::class.java // 2x2 default
                freeHeightCells <= 2 -> LyricsWidgetProvider::class.java // 4x2 default
                else -> StageLyricsWidgetProvider::class.java // 4x4 default
            }
        }
        return appWidgetManager.requestPinAppWidget(ComponentName(this, targetClass), null, null)
    }
}

@Composable
private fun VerseBarApp(
    viewModel: VerseBarViewModel,
    onOpenNotificationSettings: () -> Unit,
    onOpenBatterySettings: () -> Unit,
    onRequestPinWidget: (WidgetSizePreset) -> Boolean,
) {
    val playback by viewModel.playback.collectAsStateWithLifecycle()
    val lyricsState by viewModel.lyricsState.collectAsStateWithLifecycle()
    val activeLineIndex by viewModel.activeLineIndex.collectAsStateWithLifecycle()
    val positionMs by viewModel.currentPositionMs.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val albumArt by viewModel.albumArt.collectAsStateWithLifecycle()
    val albumArtColors by viewModel.albumArtColors.collectAsStateWithLifecycle()
    val hasNotificationAccess by viewModel.hasNotificationAccess.collectAsStateWithLifecycle()
    val isListenerConnected by viewModel.isListenerConnected.collectAsStateWithLifecycle()
    val cachedLibrary by viewModel.cachedLibrary.collectAsStateWithLifecycle()
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val searchState by viewModel.searchState.collectAsStateWithLifecycle()
    val readerTrack by viewModel.readerTrack.collectAsStateWithLifecycle()

    val notifPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { _ ->
        viewModel.reconnectListener()
    }

    val context = androidx.compose.ui.platform.LocalContext.current
    val handleToggleKeepAlive: (Boolean) -> Unit = { enabled ->
        viewModel.updateSettings { it.copy(keepAliveEnabled = enabled) }
        if (enabled && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    var currentTab by rememberSaveable { mutableStateOf(VerseBarTab.PLAYING) }
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    val pinRequestedMsg = stringResource(R.string.pin_widget_requested)
    val pinUnsupportedMsg = stringResource(R.string.pin_widget_unsupported)

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.onAppResumed()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val handlePin: (WidgetSizePreset) -> Unit = { sizePreset ->
        val started = onRequestPinWidget(sizePreset)
        scope.launch {
            snackbarHostState.showSnackbar(if (started) pinRequestedMsg else pinUnsupportedMsg)
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp

        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = MaterialTheme.colorScheme.background,
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            bottomBar = {
                if (!useRail) {
                    NavigationBar(
                        windowInsets = WindowInsets.navigationBars,
                        containerColor = MaterialTheme.colorScheme.surfaceContainer,
                    ) {
                        VerseBarTab.entries.forEach { tab ->
                            val selected = currentTab == tab
                            NavigationBarItem(
                                selected = selected,
                                onClick = { currentTab = tab },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = stringResource(tab.labelRes),
                                    )
                                },
                                label = { Text(stringResource(tab.labelRes)) },
                                modifier = Modifier.testTag("nav_tab_${tab.route}"),
                            )
                        }
                    }
                }
            },
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
            ) {
                if (useRail) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surfaceContainer,
                        modifier = Modifier
                            .fillMaxHeight()
                            .windowInsetsPadding(WindowInsets.navigationBars),
                    ) {
                        VerseBarTab.entries.forEach { tab ->
                            val selected = currentTab == tab
                            NavigationRailItem(
                                selected = selected,
                                onClick = { currentTab = tab },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = stringResource(tab.labelRes),
                                    )
                                },
                                label = { Text(stringResource(tab.labelRes)) },
                                modifier = Modifier.testTag("rail_tab_${tab.route}"),
                            )
                        }
                    }
                }

                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.TopCenter,
                ) {
                    val contentModifier = Modifier.widthIn(max = 640.dp)
                    when (currentTab) {
                        VerseBarTab.PLAYING -> StudioScreen(
                            playback = playback,
                            lyricsState = lyricsState,
                            activeLineIndex = activeLineIndex,
                            positionMs = positionMs,
                            settings = settings,
                            albumArt = albumArt,
                            albumArtColors = albumArtColors,
                            hasNotificationAccess = hasNotificationAccess,
                            isListenerConnected = isListenerConnected,
                            onGrantAccess = onOpenNotificationSettings,
                            onReconnect = { viewModel.reconnectListener() },
                            onPinWidget = { handlePin(it) },
                            onStartPreview = { viewModel.startDemoPreview() },
                            onStopPreview = { viewModel.stopPreview() },
                            onPrevious = { viewModel.skipPrevious() },
                            onPlayPause = { viewModel.togglePlayPause() },
                            onNext = { viewModel.skipNext() },
                            onSeekTo = { viewModel.seekTo(it) },
                            onRetryLyrics = { viewModel.retryLyrics() },
                            onUpdateSettings = { viewModel.updateSettings(it) },
                            modifier = contentModifier,
                        )

                        VerseBarTab.CUSTOMIZE -> StyleScreen(
                            playback = playback,
                            lyricsState = lyricsState,
                            activeLineIndex = activeLineIndex,
                            positionMs = positionMs,
                            settings = settings,
                            albumArt = albumArt,
                            albumArtColors = albumArtColors,
                            hasNotificationAccess = hasNotificationAccess,
                            isListenerConnected = isListenerConnected,
                            onUpdateSettings = { viewModel.updateSettings(it) },
                            onToggleKeepAlive = handleToggleKeepAlive,
                            onReconnect = { viewModel.reconnectListener() },
                            onOpenBatterySettings = onOpenBatterySettings,
                            onPrevious = { viewModel.skipPrevious() },
                            onPlayPause = { viewModel.togglePlayPause() },
                            onNext = { viewModel.skipNext() },
                            modifier = contentModifier,
                        )

                        VerseBarTab.SEARCH -> LibraryScreen(
                            searchQuery = searchQuery,
                            searchState = searchState,
                            cachedLibrary = cachedLibrary,
                            readerTrack = readerTrack,
                            onSearchQueryChange = { viewModel.onSearchQueryChanged(it) },
                            onSubmitSearch = { viewModel.submitSearch() },
                            onClearSearch = { viewModel.clearSearch() },
                            onOpenReader = { viewModel.openReader(it) },
                            onCloseReader = { viewModel.closeReader() },
                            onPreviewOnWidget = { track ->
                                viewModel.previewTrackOnWidget(track)
                                currentTab = VerseBarTab.PLAYING
                            },
                            onDeleteCached = { viewModel.deleteCachedTrack(it) },
                            modifier = contentModifier,
                        )
                    }
                }
            }
        }
    }
}
