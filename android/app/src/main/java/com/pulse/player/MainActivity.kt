package com.pulse.player

import android.Manifest
import android.app.ActivityManager
import android.content.Intent
import android.content.pm.PackageManager
import android.media.projection.MediaProjectionManager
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
import com.pulse.player.recognition.PlaybackRecognitionService
import com.pulse.player.recognition.PlaybackSession
import com.pulse.player.recognition.Recognition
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

    private var permissionSession = -1L

    private val projectionRequest = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (permissionSession != PlaybackSession.id) return@registerForActivityResult
        val data = result.data
        val link = viewModel.playbackLink()
        if (Build.VERSION.SDK_INT >= 29 && data != null && result.resultCode == RESULT_OK && link != null) {
            val installed = PlaybackSession.installed(this)
            val target = installed.keys.firstOrNull { name ->
                Intent(Intent.ACTION_VIEW, link).setPackage(name).resolveActivity(packageManager) != null
            } ?: installed.keys.firstOrNull()
            if (target != null) {
                val service = Intent(this, PlaybackRecognitionService::class.java)
                    .putExtra("session", permissionSession)
                    .putExtra("grant", data).putExtra("uid", installed.getValue(target))
                PlaybackSession.state.value = Recognition.Listening
                try {
                    ContextCompat.startForegroundService(this, service)
                    // Sharing already left the clip open. Reloading the short URL can restart the feed.
                    if (viewModel.fromShareSheet()) {
                        moveTaskToBack(true)
                    } else {
                        runCatching {
                            startActivity(Intent(Intent.ACTION_VIEW, link).setPackage(target)
                                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                        }
                    }
                } catch (_: RuntimeException) {
                    PlaybackSession.state.value = Recognition.CaptureFailed
                }
            } else PlaybackSession.state.value = Recognition.CaptureFailed
        } else PlaybackSession.state.value = Recognition.CaptureFailed
    }

    private val audioPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (permissionSession != PlaybackSession.id) return@registerForActivityResult
        if (granted) requestPlaybackAccess() else PlaybackSession.state.value = Recognition.CaptureFailed
    }

    private fun requestPlaybackAccess() {
        if (Build.VERSION.SDK_INT < 29 || PlaybackSession.installed(this).isEmpty()) {
            PlaybackSession.state.value = Recognition.CaptureFailed
        } else if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            audioPermission.launch(Manifest.permission.RECORD_AUDIO)
        } else {
            val manager = getSystemService(MediaProjectionManager::class.java)
            projectionRequest.launch(manager.createScreenCaptureIntent())
        }
    }

    private val notificationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { /* granted or declined */ }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        permissionSession = savedInstanceState?.getLong("permissionSession", -1L) ?: -1L
        enableEdgeToEdge()
        removeInactiveShareCards()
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

                val live by PlaybackSession.state.collectAsState()
                (live ?: recognition)?.let { state ->
                    RecognitionDialog(
                        state, language,
                        onIdentify = { key ->
                            PlaybackSession.clear(this@MainActivity)
                            viewModel.identifyClip(key)
                        },
                        onListen = if (Build.VERSION.SDK_INT >= 29 && viewModel.playbackLink() != null) {
                            { key ->
                                PlaybackSession.clear(this@MainActivity)
                                permissionSession = PlaybackSession.id
                                PlaybackSession.token = viewModel.playbackToken(key)
                                requestPlaybackAccess()
                            }
                        } else null,
                        liveResult = live != null,
                        onPickFile = ::pickAudioOrVideo,
                        onDismiss = {
                            PlaybackSession.clear(this@MainActivity)
                            viewModel.dismissRecognition()
                        }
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
        outState.putLong("permissionSession", permissionSession)
        outState.putBoolean("downloads", activeTabFlow.value == PulseTab.DOWNLOADS)
        super.onSaveInstanceState(outState)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingIntent(intent)
    }

    private fun pickAudioOrVideo() {
        filePicker.launch(arrayOf("audio/*", "video/*", "application/ogg"))
    }

    private fun handleIncomingIntent(intent: Intent?) {
        if (intent?.action != Intent.ACTION_SEND ||
            intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY != 0) return
        PlaybackSession.clear(this)
        viewModel.dismissRecognition()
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
