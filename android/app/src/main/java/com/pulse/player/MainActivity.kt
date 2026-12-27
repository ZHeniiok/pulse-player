package com.pulse.player

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.content.IntentCompat
import com.pulse.player.recognition.TikTokLink
import com.pulse.player.ui.components.RecognitionDialog
import com.pulse.player.ui.components.MiniPlayer
import com.pulse.player.ui.screens.HomeScreen
import com.pulse.player.ui.screens.NowPlayingScreen
import com.pulse.player.ui.screens.PulseTab
import com.pulse.player.ui.theme.PulsePlayerTheme
import com.pulse.player.ui.theme.rememberArtworkPalette
import kotlinx.coroutines.flow.MutableStateFlow

class MainActivity : ComponentActivity() {

    private val viewModel: PulseViewModel by viewModels()
    private val activeTabFlow = MutableStateFlow(PulseTab.MUSIC)

    private val filePicker = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) viewModel.selectClip(uri, shared = false)
    }

    private val notificationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { /* granted or declined */ }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        requestNotificationPermissionIfNeeded()
        if (savedInstanceState == null) {
            handleIncomingIntent(intent)
        } else if (savedInstanceState.getBoolean("downloads")) {
            activeTabFlow.value = PulseTab.DOWNLOADS
        }

        setContent {
            PulsePlayerTheme {
                val tracks by viewModel.filteredTracks.collectAsState()
                val downloads by viewModel.downloads.collectAsState()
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
                val recognition by viewModel.recognition.collectAsState()

                recognition?.let { state ->
                    RecognitionDialog(
                        state, language,
                        onIdentify = viewModel::identifyClip,
                        onPickFile = ::pickAudioOrVideo,
                        onDismiss = viewModel::dismissRecognition
                    )
                }

                var showNowPlaying by rememberSaveable { mutableStateOf(false) }
                val palette = rememberArtworkPalette(currentTrack?.artworkPath)

                LaunchedEffect(toastMessage) {
                    toastMessage?.let {
                        Toast.makeText(this@MainActivity, it, Toast.LENGTH_SHORT).show()
                        viewModel.clearToast()
                    }
                }

                Box(modifier = Modifier.fillMaxSize()) {
                    HomeScreen(
                        selectedTab = selectedTab,
                        onSelectTab = { activeTabFlow.value = it },
                        language = language,
                        onSelectLanguage = viewModel::setLanguage,
                        tracks = tracks,
                        downloads = downloads,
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
                        onDownloadUrl = { viewModel.submitQueryOrUrl(it) },
                        onIdentifyFile = ::pickAudioOrVideo,
                        onSelectSearchResult = { item ->
                            viewModel.enqueueDownload(item.url)
                        },
                        onClearSearchResults = viewModel::clearSearchResults,
                        onDismissDownload = viewModel::dismissDownloadTask,
                        onPlayTrack = { track ->
                            viewModel.playTrack(track)
                        },
                        onToggleFavorite = viewModel::toggleFavorite,
                        onDeleteTrack = viewModel::deleteTrack,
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

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putBoolean("downloads", activeTabFlow.value == PulseTab.DOWNLOADS)
        super.onSaveInstanceState(outState)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIncomingIntent(intent)
    }

    private fun pickAudioOrVideo() {
        filePicker.launch(arrayOf("audio/*", "video/*", "application/ogg"))
    }

    private fun handleIncomingIntent(intent: Intent?) {
        if (intent?.action != Intent.ACTION_SEND) return
        val type = intent.type.orEmpty().substringBefore(';').lowercase()
        val item = intent.clipData?.takeIf { it.itemCount > 0 }?.getItemAt(0)
        val sharedText = intent.getCharSequenceExtra(Intent.EXTRA_TEXT)?.toString()
            ?.takeIf { it.isNotBlank() } ?: item?.text?.toString() ?: item?.uri?.toString()
        if (type.startsWith("audio/") || type.startsWith("video/") || type == "application/ogg") {
            val uri = IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java)
                ?: item?.uri
            activeTabFlow.value = PulseTab.DOWNLOADS
            if (uri?.scheme != "content" && !sharedText.isNullOrBlank() &&
                TikTokLink.fromText(sharedText) != null
            ) {
                viewModel.submitQueryOrUrl(sharedText, shared = true)
            } else {
                viewModel.selectClip(uri, shared = true)
            }
        } else if ((type == "text/plain" || type == "text/uri-list") && !sharedText.isNullOrBlank()) {
            activeTabFlow.value = PulseTab.DOWNLOADS
            viewModel.submitQueryOrUrl(sharedText, shared = true)
        }
    }

    private fun requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }
}
