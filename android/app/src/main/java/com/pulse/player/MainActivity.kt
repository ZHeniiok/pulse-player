package com.pulse.player

import android.app.ActivityManager
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.pulse.player.ui.components.MiniPlayer
import com.pulse.player.ui.screens.HomeScreen
import com.pulse.player.ui.screens.NowPlayingScreen
import com.pulse.player.ui.screens.PulseTab
import com.pulse.player.ui.theme.PulsePlayerTheme
import com.pulse.player.ui.theme.rememberArtworkPalette
import kotlinx.coroutines.flow.MutableStateFlow

class MainActivity : RecognitionActivity() {

    override val viewModel: PulseViewModel by viewModels()
    private val activeTabFlow = MutableStateFlow(PulseTab.MUSIC)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        removeInactiveShareCards()
        requestNotificationPermissionIfNeeded()
        if (savedInstanceState == null) {
            routeIntent(intent)
        } else if (savedInstanceState.getBoolean("downloads")) {
            activeTabFlow.value = PulseTab.DOWNLOADS
        }

        setContent {
            PulsePlayerTheme {
                val tracks by viewModel.filteredTracks.collectAsState()
                val allTracks by viewModel.tracks.collectAsState()
                val trashedTracks by viewModel.trashedTracks.collectAsState()
                val recognitionHistory by viewModel.recognitionHistory.collectAsState()
                val previewState by viewModel.previewState.collectAsState()
                val downloads by viewModel.downloads.collectAsState()
                val duplicatePrompt by viewModel.duplicatePrompt.collectAsState()
                val searchResults by viewModel.searchResults.collectAsState()
                val isSearching by viewModel.isSearching.collectAsState()
                val playbackState by viewModel.playbackState.collectAsState()
                val currentTrack by viewModel.currentTrack.collectAsState()
                val searchQuery by viewModel.searchQuery.collectAsState()
                val onlyFavorites by viewModel.onlyFavorites.collectAsState()
                val engineReady by viewModel.engineReady.collectAsState()
                val isUpdatingEngine by viewModel.isUpdatingEngine.collectAsState()
                val toastMessage by viewModel.toastMessage.collectAsState()
                val syncState by viewModel.syncState.collectAsState()
                val language by viewModel.language.collectAsState()
                val selectedTab by activeTabFlow.collectAsState()
                RecognitionPrompt(language)

                var showNowPlaying by rememberSaveable { mutableStateOf(false) }
                val palette = rememberArtworkPalette(currentTrack?.artworkPath)

                LaunchedEffect(toastMessage) {
                    toastMessage?.let {
                        Toast.makeText(this@MainActivity, it, Toast.LENGTH_SHORT).show()
                        viewModel.clearToast()
                    }
                }

                androidx.compose.runtime.CompositionLocalProvider(com.pulse.player.ui.i18n.LocalLanguage provides language) {
                Box(modifier = Modifier.fillMaxSize()) {
                    HomeScreen(
                        selectedTab = selectedTab,
                        onSelectTab = { activeTabFlow.value = it },
                        language = language,
                        onSelectLanguage = viewModel::setLanguage,
                        tracks = tracks,
                        allTracks = allTracks,
                        trashedTracks = trashedTracks,
                        recognitionHistory = recognitionHistory,
                        previewState = previewState,
                        downloads = downloads,
                        duplicatePrompt = duplicatePrompt,
                        searchResults = searchResults,
                        isSearching = isSearching,
                        playbackState = playbackState,
                        palette = palette,
                        searchQuery = searchQuery,
                        onlyFavorites = onlyFavorites,
                        engineReady = engineReady,
                        isUpdatingEngine = isUpdatingEngine,
                        storageFormatted = viewModel.getStorageFormatted(),
                        syncState = syncState,
                        onSearchChange = viewModel::setSearchQuery,
                        onToggleOnlyFavorites = viewModel::toggleOnlyFavorites,
                        linkInput = viewModel.downloadInput.collectAsState().value,
                        onInput = { viewModel.downloadInput.value = it },
                        onDownloadUrl = { viewModel.submitQueryOrUrl(it) },
                        onIdentifyFile = ::pickAudioOrVideo,
                        onSelectSearchResult = { item ->
                            viewModel.enqueueDownload(item.url)
                        },
                        onTogglePreview = viewModel::toggleSearchPreview,
                        onPausePlayback = { viewModel.playerController.pauseForPreview() },
                        onClearRecognitionHistory = viewModel::clearRecognitionHistory,
                        onClearSearchResults = viewModel::clearSearchResults,
                        onCancelDownload = viewModel::cancelDownloadTask,
                        onDismissDownload = viewModel::dismissDownloadTask,
                        onPlayTrack = { track ->
                            viewModel.playTrack(track)
                        },
                        onPlayPlaylistTrack = { track, list ->
                            viewModel.playerController.playTrack(track, list)
                        },
                        onMoveQueueItem = { fromIndex, toIndex, expectedTrackId ->
                            viewModel.playerController.moveQueueItem(fromIndex, toIndex, expectedTrackId)
                        },
                        onToggleFavorite = viewModel::toggleFavorite,
                        onEditTrack = viewModel::editTrack,
                        onDeleteTrack = viewModel::deleteTrack,
                        onRestoreTrack = viewModel::restoreTrack,
                        onDismissDuplicatePrompt = viewModel::dismissDuplicatePrompt,
                        onPlayDuplicateTrack = { track ->
                            viewModel.dismissDuplicatePrompt()
                            viewModel.playTrack(track)
                        },
                        onRestoreDuplicateTrack = { track ->
                            viewModel.dismissDuplicatePrompt()
                            viewModel.restoreTrack(track.id)
                        },
                        onUpdateEngine = viewModel::updateYtDlp,
                        onSyncAuth = viewModel::syncAuth,
                        onSyncLogout = viewModel::syncLogout,
                        onSyncNow = viewModel::syncNow,
                        hasMiniPlayer = currentTrack != null
                    )

                    // Floating Mini-Player positioned neatly above the Bottom Nav Bar
                    val activeTrack = currentTrack
                    if (activeTrack != null && !showNowPlaying) {
                        MiniPlayer(
                            track = activeTrack,
                            playbackState = playbackState,
                            palette = palette,
                            onClick = { showNowPlaying = true },
                            onPlayPause = { viewModel.playerController.togglePlayPause() },
                            onNext = { viewModel.playerController.skipNext() },
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .padding(bottom = 72.dp)
                        )
                    }

                    // Full-screen Now Playing overlay (opaque blurred artwork backdrop)
                    AnimatedVisibility(
                        visible = showNowPlaying && activeTrack != null,
                        enter = slideInVertically(initialOffsetY = { it }),
                        exit = slideOutVertically(targetOffsetY = { it })
                    ) {
                        if (activeTrack != null) {
                            NowPlayingScreen(
                                lyricPosition = viewModel.playerController::lyricPosition,
                                track = activeTrack,
                                playbackState = playbackState,
                                palette = palette,
                                onDismiss = { showNowPlaying = false },
                                onPlayPause = { viewModel.playerController.togglePlayPause() },
                                onNext = { viewModel.playerController.skipNext() },
                                onPrevious = { viewModel.playerController.skipPrevious() },
                                onSeek = { viewModel.playerController.seekTo(it) },
                                onToggleFavorite = { viewModel.toggleFavorite(activeTrack.id) },
                                onToggleShuffle = { viewModel.playerController.toggleShuffle() },
                                onCycleRepeat = { viewModel.playerController.cycleRepeatMode() }
                            )
                        }
                    }
                }
                }
            }
        }
    }

    // Older builds could leave a separate task per share. Keep all running tasks intact.
    private fun removeInactiveShareCards() {
        if (Build.VERSION.SDK_INT < 29) return
        val tasks = runCatching { getSystemService(ActivityManager::class.java).appTasks }.getOrNull() ?: return
        for (task in tasks) {
            runCatching {
                val info = task.taskInfo
                if (!info.isRunning && info.taskId != taskId && info.baseIntent.component == componentName &&
                    info.baseIntent.action == Intent.ACTION_SEND) {
                    task.finishAndRemoveTask()
                }
            }
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putBoolean("downloads", activeTabFlow.value == PulseTab.DOWNLOADS)
        super.onSaveInstanceState(outState)
    }

    private fun routeIntent(intent: Intent) {
        if (intent.action == Intent.ACTION_SEARCH) {
            if (intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY == 0) {
                intent.getStringExtra(android.app.SearchManager.QUERY)?.takeIf { it.isNotBlank() }
                    ?.let(::openSongSearch)
            }
        } else handleIncomingIntent(intent)
    }

    override fun openSongSearch(query: String) {
        viewModel.dismissRecognition()
        activeTabFlow.value = PulseTab.DOWNLOADS
        viewModel.searchMatch(query)
    }

    override fun acceptMusicLink(text: String) {
        activeTabFlow.value = PulseTab.DOWNLOADS
        viewModel.submitQueryOrUrl(text, shared = true)
    }

    override fun onStop() {
        viewModel.stopPreviewOnLifecycleStop()
        super.onStop()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        routeIntent(intent)
    }

}
