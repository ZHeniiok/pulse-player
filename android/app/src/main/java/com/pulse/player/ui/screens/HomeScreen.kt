package com.pulse.player.ui.screens

import android.annotation.SuppressLint
import android.net.Uri
import android.view.ViewGroup
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.view.doOnLayout
import com.pulse.player.ui.i18n.*

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import coil.compose.AsyncImage
import com.pulse.player.CoverEditAction
import com.pulse.player.DuplicateDownloadPrompt
import kotlinx.coroutines.launch
import com.pulse.player.data.DownloadTask
import com.pulse.player.data.Track
import com.pulse.player.download.SearchResultItem
import com.pulse.player.isActiveDownloadState
import com.pulse.player.player.PlaybackState
import com.pulse.player.player.PulseSleepTimer
import com.pulse.player.search.SearchPreviewState
import com.pulse.player.search.TikTokHistoryEntry
import com.pulse.player.search.YouTubePreviewUrl
import com.pulse.player.search.classifySearchResultVariant
import com.pulse.player.search.matchLocalTrackForPreview
import com.pulse.player.sync.SyncUiState
import com.pulse.player.ui.components.SleepTimerDialog
import com.pulse.player.ui.components.SleepTimerStatusBadge
import com.pulse.player.ui.components.TrackArtwork
import com.pulse.player.ui.theme.ArtworkPalette
import com.pulse.player.ui.theme.PulseAccent
import com.pulse.player.ui.theme.PulseBackground
import com.pulse.player.ui.theme.PulseCyan
import com.pulse.player.ui.theme.PulsePink
import com.pulse.player.ui.theme.PulseSurface
import com.pulse.player.ui.theme.PulseSurfaceElevated
import com.pulse.player.ui.theme.PulseTextPrimary
import com.pulse.player.ui.theme.PulseTextSecondary
import com.pulse.player.ui.theme.SpotifyGreen
import com.pulse.player.ui.theme.badgeColor
import com.pulse.player.ui.theme.formatDuration

enum class PulseTab(val icon: ImageVector) {
    MUSIC(Icons.Rounded.LibraryMusic),
    DOWNLOADS(Icons.Rounded.Download)
}

@Composable
fun HomeScreen(
    selectedTab: PulseTab,
    onSelectTab: (PulseTab) -> Unit,
    language: AppLanguage,
    onSelectLanguage: (AppLanguage) -> Unit,
    tracks: List<Track>,
    allTracks: List<Track>,
    trashedTracks: List<Track>,
    recognitionHistory: List<TikTokHistoryEntry>,
    previewState: SearchPreviewState,
    downloads: List<DownloadTask>,
    duplicatePrompt: DuplicateDownloadPrompt?,
    searchResults: List<SearchResultItem>,
    isSearching: Boolean,
    playbackState: PlaybackState,
    palette: ArtworkPalette,
    searchQuery: String,
    onlyFavorites: Boolean,
    engineReady: Boolean,
    isUpdatingEngine: Boolean,
    storageFormatted: String,
    syncState: SyncUiState,
    onSearchChange: (String) -> Unit,
    onToggleOnlyFavorites: () -> Unit,
    linkInput: String,
    onInput: (String) -> Unit,
    onDownloadUrl: (String) -> Unit,
    onIdentifyFile: () -> Unit,
    onSelectSearchResult: (SearchResultItem) -> Unit,
    onTogglePreview: (SearchResultItem) -> Unit,
    onPausePlayback: () -> Unit = {},
    onClearRecognitionHistory: () -> Unit,
    onClearSearchResults: () -> Unit,
    onCancelDownload: (String) -> Unit,
    onDismissDownload: (String) -> Unit,
    onPlayTrack: (Track) -> Unit,
    onPlayPlaylistTrack: (Track, List<Track>) -> Unit,
    onMoveQueueItem: (Int, Int, String) -> Unit = { _, _, _ -> },
    onToggleFavorite: (String) -> Unit,
    onEditTrack: suspend (Track, String, String, CoverEditAction) -> String? = { _, _, _, _ -> null },
    onDeleteTrack: (String) -> Unit,
    onRestoreTrack: (String) -> Unit,
    onDismissDuplicatePrompt: () -> Unit,
    onPlayDuplicateTrack: (Track) -> Unit,
    onRestoreDuplicateTrack: (Track) -> Unit,
    onUpdateEngine: () -> Unit,
    onSyncAuth: (String, String, String, Boolean) -> Unit,
    onSyncLogout: () -> Unit,
    onSyncNow: () -> Unit,
    hasMiniPlayer: Boolean
) {
    var showSettings by remember { mutableStateOf(false) }
    var showSleepTimerDialog by remember { mutableStateOf(false) }
    val sleepDeadlineElapsedMs by PulseSleepTimer.deadlineElapsedMs.collectAsState()
    var showPlaylistsDialog by remember { mutableStateOf(false) }
    var showQueueDialog by remember { mutableStateOf(false) }
    var showStatsDialog by remember { mutableStateOf(false) }
    var showHistoryDialog by remember { mutableStateOf(false) }
    var trackPendingDelete by remember { mutableStateOf<Track?>(null) }
    var trackPendingEdit by remember { mutableStateOf<Track?>(null) }
    var previewDialog by remember { mutableStateOf<Pair<String, String>?>(null) }
    val context = LocalContext.current
    val str = remember(language) { stringsFor(language) }
    val libStr = remember(language) { libraryStringsFor(language) }
    val searchStr = remember(language) { searchStageStringsFor(language) }

    val activeDownloadCount = downloads.count { isActiveDownloadState(it.state) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        palette.dominant.copy(alpha = 0.35f),
                        PulseBackground,
                        PulseBackground
                    )
                )
            )
            .statusBarsPadding()
    ) {
        val listBottomPadding = if (hasMiniPlayer) 182.dp else 104.dp

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = 18.dp,
                end = 18.dp,
                top = 14.dp,
                bottom = listBottomPadding
            ),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Top Header
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        modifier = Modifier.weight(1f).padding(end = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(
                                    Brush.linearGradient(
                                        listOf(PulseAccent, PulsePink)
                                    )
                                )
                                .border(
                                    width = 0.8.dp,
                                    color = Color.White.copy(alpha = 0.18f),
                                    shape = RoundedCornerShape(12.dp)
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(2.5.dp)
                            ) {
                                listOf(8.dp, 15.dp, 22.dp, 13.dp, 9.dp).forEach { barHeight ->
                                    Box(
                                        modifier = Modifier
                                            .width(2.8.dp)
                                            .height(barHeight)
                                            .clip(RoundedCornerShape(50))
                                            .background(Color.White)
                                    )
                                }
                            }
                        }
                        Spacer(modifier = Modifier.width(11.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Pulse Player",
                                color = PulseTextPrimary,
                                fontSize = 20.sp,
                                fontWeight = FontWeight.ExtraBold,
                                letterSpacing = (-0.3).sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(modifier = Modifier.height(1.dp))
                            if (sleepDeadlineElapsedMs != null) {
                                SleepTimerStatusBadge(
                                    deadlineElapsedMs = sleepDeadlineElapsedMs,
                                    onClick = { showSleepTimerDialog = true }
                                )
                            } else {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Box(
                                        modifier = Modifier
                                            .size(6.dp)
                                            .clip(CircleShape)
                                            .background(if (engineReady) SpotifyGreen else Color(0xFFF59E0B))
                                    )
                                    Spacer(modifier = Modifier.width(5.dp))
                                    Text(
                                        text = if (engineReady) str.engineReady else str.engineStarting,
                                        color = PulseTextSecondary,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Medium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        IconButton(
                            onClick = {
                                if (syncState.isLoggedIn) onSyncNow() else showSettings = true
                            },
                            modifier = Modifier
                                .size(40.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(
                                    if (syncState.isLoggedIn) PulseCyan.copy(alpha = 0.16f)
                                    else Color.White.copy(alpha = 0.07f)
                                )
                                .border(
                                    width = 0.8.dp,
                                    color = if (syncState.isLoggedIn) PulseCyan.copy(alpha = 0.35f)
                                    else Color.White.copy(alpha = 0.09f),
                                    shape = RoundedCornerShape(12.dp)
                                )
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Sync,
                                contentDescription = CopyText.Sync.text(LocalLanguage.current),
                                tint = if (syncState.isLoggedIn) PulseCyan else PulseTextPrimary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        IconButton(
                            onClick = { showSettings = true },
                            modifier = Modifier
                                .size(40.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(Color.White.copy(alpha = 0.07f))
                                .border(
                                    width = 0.8.dp,
                                    color = Color.White.copy(alpha = 0.09f),
                                    shape = RoundedCornerShape(12.dp)
                                )
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Settings,
                                contentDescription = CopyText.Settings.text(LocalLanguage.current),
                                tint = PulseTextPrimary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                    if (showSleepTimerDialog) {
                        SleepTimerDialog(
                            deadlineElapsedMs = sleepDeadlineElapsedMs,
                            onDismiss = { showSleepTimerDialog = false }
                        )
                    }
                }
            }

            if (selectedTab == PulseTab.MUSIC) {
                // ===== TAB 1: MUSIC LIBRARY =====
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "${str.myMusic} (${tracks.size})",
                                color = PulseTextPrimary,
                                fontSize = 19.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(end = 8.dp)
                            )
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                IconButton(
                                    onClick = { showStatsDialog = true },
                                    modifier = Modifier
                                        .size(36.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(PulseSurfaceElevated)
                                        .border(
                                            1.dp,
                                            Color.White.copy(alpha = 0.1f),
                                            RoundedCornerShape(12.dp)
                                        )
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.BarChart,
                                        contentDescription = statsButtonLabelFor(LocalLanguage.current),
                                        tint = PulseCyan,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                if (playbackState.queueIds.isNotEmpty()) {
                                    val queueStrings = remember(language) { queueStringsFor(language) }
                                    Row(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(PulseSurfaceElevated)
                                            .border(
                                                1.dp,
                                                Color.White.copy(alpha = 0.1f),
                                                RoundedCornerShape(12.dp)
                                            )
                                            .clickable { showQueueDialog = true }
                                            .padding(horizontal = 10.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.QueueMusic,
                                            contentDescription = queueStrings.title,
                                            tint = PulseAccent,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Text(
                                            text = playbackState.queueIds.size.toString(),
                                            color = PulseTextPrimary,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            FilterChip(
                                selected = onlyFavorites,
                                onClick = onToggleOnlyFavorites,
                                label = { Text(str.favorites, fontSize = 13.sp) },
                                leadingIcon = {
                                    Icon(
                                        imageVector = if (onlyFavorites) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = PulsePink.copy(alpha = 0.22f),
                                    selectedLabelColor = PulsePink,
                                    selectedLeadingIconColor = PulsePink
                                )
                            )

                            FilterChip(
                                selected = showPlaylistsDialog,
                                onClick = { showPlaylistsDialog = true },
                                label = { Text(playlistTitleFor(LocalLanguage.current), fontSize = 13.sp) },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Rounded.QueueMusic,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = PulseAccent.copy(alpha = 0.22f),
                                    selectedLabelColor = PulseAccent,
                                    selectedLeadingIconColor = PulseAccent
                                )
                            )
                        }

                        if (tracks.isNotEmpty() || searchQuery.isNotEmpty()) {
                            OutlinedTextField(
                                value = searchQuery,
                                onValueChange = onSearchChange,
                                placeholder = {
                                    Text(str.searchTracksPlaceholder, color = PulseTextSecondary, fontSize = 14.sp)
                                },
                                leadingIcon = {
                                    Icon(Icons.Rounded.Search, contentDescription = null, tint = PulseTextSecondary)
                                },
                                trailingIcon = {
                                    if (searchQuery.isNotEmpty()) {
                                        IconButton(onClick = { onSearchChange("") }) {
                                            Icon(Icons.Rounded.Close, contentDescription = null, tint = PulseTextSecondary)
                                        }
                                    }
                                },
                                singleLine = true,
                                shape = RoundedCornerShape(16.dp),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = PulseAccent.copy(alpha = 0.7f),
                                    unfocusedBorderColor = Color.White.copy(alpha = 0.08f),
                                    focusedContainerColor = PulseSurface,
                                    unfocusedContainerColor = PulseSurface,
                                    focusedTextColor = PulseTextPrimary,
                                    unfocusedTextColor = PulseTextPrimary
                                ),
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }

                if (tracks.isEmpty()) {
                    item {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 48.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(76.dp)
                                    .clip(CircleShape)
                                    .background(PulseSurfaceElevated),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.LibraryMusic,
                                    contentDescription = null,
                                    tint = PulseAccent,
                                    modifier = Modifier.size(36.dp)
                                )
                            }
                            Spacer(modifier = Modifier.height(16.dp))
                            Text(
                                text = if (onlyFavorites) str.noFavorites else str.libraryEmpty,
                                color = PulseTextPrimary,
                                fontSize = 18.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = str.libraryEmptyHint,
                                color = PulseTextSecondary,
                                fontSize = 13.sp,
                                modifier = Modifier.padding(horizontal = 24.dp)
                            )
                            Spacer(modifier = Modifier.height(18.dp))
                            if (!onlyFavorites) {
                                Button(
                                    onClick = { onSelectTab(PulseTab.DOWNLOADS) },
                                    shape = RoundedCornerShape(14.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = PulseAccent)
                                ) {
                                    Icon(Icons.Rounded.Download, contentDescription = null, tint = Color.White)
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(str.downloadFirstTrack, color = Color.White, fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }
                    }
                } else {
                    items(tracks, key = { it.id }) { track ->
                        val isCurrent = playbackState.currentTrackId == track.id
                        TrackRow(
                            track = track,
                            isCurrent = isCurrent,
                            isPlaying = isCurrent && playbackState.isPlaying,
                            onClick = { onPlayTrack(track) },
                            onToggleFavorite = { onToggleFavorite(track.id) },
                            onEdit = { trackPendingEdit = track },
                            onDelete = { trackPendingDelete = track }
                        )
                    }
                }
            } else {
                // ===== TAB 2: DOWNLOADS =====
                item {
                    DownloadInputCard(
                        language = language,
                        strings = str,
                        searchStrings = searchStr,
                        historyCount = recognitionHistory.size,
                        linkInput = linkInput,
                        onInput = onInput,
                        onDownloadUrl = onDownloadUrl,
                        onIdentifyFile = onIdentifyFile,
                        onOpenHistory = { showHistoryDialog = true }
                    )
                }

                // Multi-result track search results
                if (isSearching) {
                    item {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .background(PulseSurfaceElevated)
                                .padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            CircularProgressIndicator(
                                color = PulseAccent,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Text(str.searchingVariants, color = PulseTextSecondary, fontSize = 14.sp)
                        }
                    }
                } else if (searchResults.isNotEmpty()) {
                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "${str.searchResults} (${searchResults.size})",
                                color = PulseTextPrimary,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold
                            )
                            IconButton(onClick = onClearSearchResults) {
                                Icon(
                                    Icons.Rounded.Close,
                                    contentDescription = CopyText.Clear.text(LocalLanguage.current),
                                    tint = PulseTextSecondary
                                )
                            }
                        }
                    }
                    items(searchResults, key = { it.id }) { item ->
                        val variant = remember(item.title) { classifySearchResultVariant(item.title) }
                        val canPreview = remember(item, allTracks) { matchLocalTrackForPreview(item, allTracks) != null }
                        SearchResultRow(
                            item = item,
                            variant = variant,
                            canPreview = canPreview,
                            isPreviewActive = canPreview && previewState.activeItemId == item.id,
                            searchStrings = searchStr,
                            onTogglePreview = {
                                if (canPreview) {
                                    onTogglePreview(item)
                                } else {
                                    val videoId = YouTubePreviewUrl.resolveVideoId(item)
                                    if (videoId != null) {
                                        onPausePlayback()
                                        previewDialog = item.title to videoId
                                    } else {
                                        Toast.makeText(context, searchStr.previewUnavailable, Toast.LENGTH_SHORT).show()
                                    }
                                }
                            },
                            onSelect = { onSelectSearchResult(item) }
                        )
                    }
                }

                item {
                    Text(
                        text = if (downloads.isNotEmpty()) "${str.activeDownloads} (${downloads.size})" else str.downloadQueue,
                        color = PulseTextPrimary,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                if (downloads.isEmpty()) {
                    item {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(18.dp))
                                .background(PulseSurface.copy(alpha = 0.7f))
                                .border(1.dp, Color.White.copy(alpha = 0.06f), RoundedCornerShape(18.dp))
                                .padding(20.dp)
                        ) {
                            Text(
                                text = str.noActiveDownloadsHint,
                                color = PulseTextSecondary,
                                fontSize = 13.sp,
                                lineHeight = 19.sp
                            )
                        }
                    }
                } else {
                    items(downloads, key = { it.id }) { task ->
                        DownloadTaskCard(
                            task = task,
                            libraryStrings = libStr,
                            onCancel = { onCancelDownload(task.id) },
                            onDismiss = { onDismissDownload(task.id) }
                        )
                    }
                }
            }
        }

        // Bottom Navigation Bar
        PulseBottomNavBar(
            selectedTab = selectedTab,
            strings = str,
            activeDownloadCount = activeDownloadCount,
            onSelectTab = onSelectTab,
            modifier = Modifier.align(Alignment.BottomCenter)
        )
    }

    trackPendingEdit?.let { track ->
        EditTrackDialog(
            track = track,
            onSave = { title, artist, coverAction ->
                val error = onEditTrack(track, title, artist, coverAction)
                if (error == null) {
                    trackPendingEdit = null
                }
                error
            },
            onDismiss = { trackPendingEdit = null }
        )
    }

    trackPendingDelete?.let { track ->
        DeleteTrackConfirmDialog(
            track = track,
            libraryStrings = libStr,
            onConfirm = {
                onDeleteTrack(track.id)
                trackPendingDelete = null
            },
            onDismiss = { trackPendingDelete = null }
        )
    }

    duplicatePrompt?.let { prompt ->
        DuplicateDownloadDialog(
            prompt = prompt,
            libraryStrings = libStr,
            onPlay = onPlayDuplicateTrack,
            onRestore = onRestoreDuplicateTrack,
            onDismiss = onDismissDuplicatePrompt
        )
    }

    if (showHistoryDialog) {
        TikTokHistoryDialog(
            entries = recognitionHistory,
            searchStrings = searchStr,
            libraryStrings = libStr,
            onClear = onClearRecognitionHistory,
            onDismiss = { showHistoryDialog = false }
        )
    }

    previewDialog?.let { (title, videoId) ->
        YouTubePreviewDialog(
            title = title,
            videoId = videoId,
            onDismiss = { previewDialog = null }
        )
    }

    if (showPlaylistsDialog) {
        PlaylistsDialog(
            allTracks = allTracks,
            playbackState = playbackState,
            onPlayTrack = onPlayPlaylistTrack,
            onDismiss = { showPlaylistsDialog = false }
        )
    }

    if (showQueueDialog) {
        QueueDialog(
            queueIds = playbackState.queueIds,
            allTracks = allTracks,
            playbackState = playbackState,
            onMoveItem = onMoveQueueItem,
            onDismiss = { showQueueDialog = false }
        )
    }

    if (showStatsDialog) {
        ListeningStatsDialog(
            allTracks = allTracks,
            onDismiss = { showStatsDialog = false }
        )
    }

    if (showSettings) {
        HomeSettingsSheet(
            language = language,
            strings = str,
            libraryStrings = libStr,
            onSelectLanguage = onSelectLanguage,
            syncState = syncState,
            trashedTracks = trashedTracks,
            storageFormatted = storageFormatted,
            isUpdatingEngine = isUpdatingEngine,
            onSyncAuth = onSyncAuth,
            onSyncLogout = onSyncLogout,
            onSyncNow = onSyncNow,
            onRestoreTrack = onRestoreTrack,
            onUpdateEngine = onUpdateEngine,
            onDismiss = { showSettings = false }
        )
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun YouTubePreviewDialog(
    title: String,
    videoId: String,
    onDismiss: () -> Unit
) {
    val embedHtml = remember(videoId) { YouTubePreviewUrl.buildEmbedHtml(videoId) }
    if (embedHtml == null) {
        onDismiss()
        return
    }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    val lifecycleOwner = LocalLifecycleOwner.current

    fun disposeWebView() {
        webViewRef?.let { wv ->
            wv.stopLoading()
            wv.loadUrl("about:blank")
            wv.clearHistory()
            wv.removeAllViews()
            wv.destroy()
            webViewRef = null
        }
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP) {
                disposeWebView()
                onDismiss()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            disposeWebView()
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            dismissOnBackPress = true,
            dismissOnClickOutside = true,
            usePlatformDefaultWidth = false
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .clip(RoundedCornerShape(20.dp))
                .background(PulseSurfaceElevated)
                .border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(20.dp))
                .padding(12.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = title,
                    color = PulseTextPrimary,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 8.dp)
                )
                IconButton(onClick = onDismiss) {
                    Icon(
                        Icons.Rounded.Close,
                        contentDescription = CopyText.Clear.text(LocalLanguage.current),
                        tint = PulseTextSecondary
                    )
                }
            }
            AndroidView(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(220.dp)
                    .background(Color.Black),
                factory = { ctx ->
                    WebView(ctx).apply {
                        layoutParams = ViewGroup.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT
                        )
                        setBackgroundColor(android.graphics.Color.BLACK)
                        settings.apply {
                            javaScriptEnabled = true
                            domStorageEnabled = true
                            mediaPlaybackRequiresUserGesture = true
                            allowFileAccess = false
                            allowContentAccess = false
                            @Suppress("DEPRECATION")
                            allowFileAccessFromFileURLs = false
                            @Suppress("DEPRECATION")
                            allowUniversalAccessFromFileURLs = false
                            cacheMode = WebSettings.LOAD_NO_CACHE
                            javaScriptCanOpenWindowsAutomatically = false
                            setSupportMultipleWindows(false)
                            mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                        }
                        webChromeClient = WebChromeClient()
                        webViewClient = object : WebViewClient() {
                            override fun shouldOverrideUrlLoading(
                                view: WebView?,
                                request: WebResourceRequest?
                            ): Boolean {
                                if (request == null) return true
                                if (request.isForMainFrame) return true
                                return request.url?.scheme?.lowercase() != "https"
                            }
                        }
                        webViewRef = this
                        doOnLayout {
                            if (webViewRef === this && width > 0 && height > 0) {
                                loadDataWithBaseURL(
                                    YouTubePreviewUrl.EMBED_REFERRER,
                                    embedHtml,
                                    "text/html",
                                    "UTF-8",
                                    null
                                )
                            }
                        }
                    }
                }
            )
        }
    }
}

@Composable
private fun PulseBottomNavBar(
    selectedTab: PulseTab,
    strings: PulseStrings,
    activeDownloadCount: Int,
    onSelectTab: (PulseTab) -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(PulseBackground.copy(alpha = 0.96f))
            .border(
                width = 0.8.dp,
                color = Color.White.copy(alpha = 0.07f)
            )
            .navigationBarsPadding()
            .padding(horizontal = 14.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        PulseTab.entries.forEach { tab ->
            val isSelected = tab == selectedTab
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(46.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(
                        if (isSelected) {
                            Brush.horizontalGradient(
                                listOf(PulseCyan.copy(alpha = 0.16f), PulseAccent.copy(alpha = 0.22f))
                            )
                        } else {
                            Brush.horizontalGradient(listOf(Color.Transparent, Color.Transparent))
                        }
                    )
                    .border(
                        width = 0.8.dp,
                        color = if (isSelected) PulseCyan.copy(alpha = 0.38f) else Color.Transparent,
                        shape = RoundedCornerShape(14.dp)
                    )
                    .clickable { onSelectTab(tab) },
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                    modifier = Modifier.padding(horizontal = 8.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            imageVector = tab.icon,
                            contentDescription = null,
                            tint = if (isSelected) PulseCyan else PulseTextSecondary,
                            modifier = Modifier.size(19.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        val tabLabel = if (tab == PulseTab.MUSIC) strings.tabMusic else strings.tabDownloads
                        Text(
                            text = tabLabel,
                            color = if (isSelected) PulseTextPrimary else PulseTextSecondary,
                            fontSize = 13.sp,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        if (tab == PulseTab.DOWNLOADS && activeDownloadCount > 0) {
                            Spacer(modifier = Modifier.width(6.dp))
                            Box(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(PulsePink)
                                    .padding(horizontal = 6.dp, vertical = 1.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = activeDownloadCount.toString(),
                                    color = Color.White,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(3.dp))
                    Box(
                        modifier = Modifier
                            .width(22.dp)
                            .height(2.5.dp)
                            .clip(CircleShape)
                            .background(
                                if (isSelected) {
                                    Brush.horizontalGradient(listOf(PulseCyan, PulseAccent))
                                } else {
                                    Brush.horizontalGradient(listOf(Color.Transparent, Color.Transparent))
                                }
                            )
                    )
                }
            }
        }
    }
}

@Composable
private fun TrackRow(
    track: Track,
    isCurrent: Boolean,
    isPlaying: Boolean,
    onClick: () -> Unit,
    onToggleFavorite: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(
                if (isCurrent) PulseAccent.copy(alpha = 0.14f) else PulseSurface.copy(alpha = 0.78f)
            )
            .border(
                width = 0.8.dp,
                color = if (isCurrent) PulseAccent.copy(alpha = 0.45f) else Color.White.copy(alpha = 0.06f),
                shape = RoundedCornerShape(16.dp)
            )
            .clickable(onClick = onClick)
            .padding(start = 8.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        TrackArtwork(
            artworkPath = track.artworkPath,
            modifier = Modifier.size(50.dp),
            cornerRadius = 11.dp,
            isPlayingOverlay = isPlaying
        )

        Spacer(modifier = Modifier.width(10.dp))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = track.title,
                color = if (isCurrent) PulseCyan else PulseTextPrimary,
                fontSize = 14.5.sp,
                lineHeight = 18.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(2.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(track.source.badgeColor())
                )
                Spacer(modifier = Modifier.width(5.dp))
                Text(
                    text = "${track.artist} • ${formatDuration(track.durationMs)}",
                    color = PulseTextSecondary,
                    fontSize = 11.5.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        Spacer(modifier = Modifier.width(2.dp))

        IconButton(
            onClick = onToggleFavorite,
            modifier = Modifier.size(48.dp)
        ) {
            Icon(
                imageVector = if (track.isFavorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                contentDescription = CopyText.Fav.text(LocalLanguage.current),
                tint = if (track.isFavorite) PulsePink else PulseTextSecondary,
                modifier = Modifier.size(20.dp)
            )
        }

        IconButton(
            onClick = onEdit,
            modifier = Modifier.size(48.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.Edit,
                contentDescription = trackEditStringsFor(LocalLanguage.current).editAction,
                tint = PulseTextSecondary.copy(alpha = 0.85f),
                modifier = Modifier.size(20.dp)
            )
        }

        IconButton(
            onClick = onDelete,
            modifier = Modifier.size(48.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.DeleteOutline,
                contentDescription = CopyText.Delete.text(LocalLanguage.current),
                tint = PulseTextSecondary.copy(alpha = 0.72f),
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

private data class TrackEditStrings(
    val dialogTitle: String,
    val editAction: String,
    val titleLabel: String,
    val artistLabel: String,
    val titleRequired: String,
    val chooseCover: String,
    val replaceCover: String,
    val removeCover: String,
    val cancel: String,
    val save: String
)

private fun trackEditStringsFor(lang: AppLanguage): TrackEditStrings = when (lang) {
    AppLanguage.RU -> TrackEditStrings(
        dialogTitle = "Редактировать трек",
        editAction = "Редактировать трек",
        titleLabel = "Название",
        artistLabel = "Исполнитель (необязательно)",
        titleRequired = "Введите название трека",
        chooseCover = "Выбрать обложку",
        replaceCover = "Заменить",
        removeCover = "Убрать",
        cancel = "Отмена",
        save = "Сохранить"
    )
    AppLanguage.ES -> TrackEditStrings(
        dialogTitle = "Editar canción",
        editAction = "Editar canción",
        titleLabel = "Título",
        artistLabel = "Artista (opcional)",
        titleRequired = "Introduce un título",
        chooseCover = "Elegir portada",
        replaceCover = "Cambiar",
        removeCover = "Quitar",
        cancel = "Cancelar",
        save = "Guardar"
    )
    AppLanguage.DE -> TrackEditStrings(
        dialogTitle = "Titel bearbeiten",
        editAction = "Titel bearbeiten",
        titleLabel = "Titel",
        artistLabel = "Interpret (optional)",
        titleRequired = "Titel eingeben",
        chooseCover = "Cover wählen",
        replaceCover = "Ersetzen",
        removeCover = "Entfernen",
        cancel = "Abbrechen",
        save = "Speichern"
    )
    AppLanguage.FR -> TrackEditStrings(
        dialogTitle = "Modifier le titre",
        editAction = "Modifier le titre",
        titleLabel = "Titre",
        artistLabel = "Artiste (facultatif)",
        titleRequired = "Saisis un titre",
        chooseCover = "Choisir une pochette",
        replaceCover = "Remplacer",
        removeCover = "Retirer",
        cancel = "Annuler",
        save = "Enregistrer"
    )
    AppLanguage.EN -> TrackEditStrings(
        dialogTitle = "Edit track",
        editAction = "Edit track",
        titleLabel = "Title",
        artistLabel = "Artist (optional)",
        titleRequired = "Enter a track title",
        chooseCover = "Choose cover",
        replaceCover = "Replace",
        removeCover = "Remove",
        cancel = "Cancel",
        save = "Save"
    )
}

@Composable
private fun EditTrackDialog(
    track: Track,
    onSave: suspend (String, String, CoverEditAction) -> String?,
    onDismiss: () -> Unit
) {
    val str = trackEditStringsFor(LocalLanguage.current)
    val scope = rememberCoroutineScope()

    var title by remember(track.id) { mutableStateOf(track.title) }
    var artist by remember(track.id) { mutableStateOf(track.artist) }
    var coverAction by remember(track.id) { mutableStateOf<CoverEditAction>(CoverEditAction.Keep) }
    var isSaving by remember(track.id) { mutableStateOf(false) }
    var errorMessage by remember(track.id) { mutableStateOf<String?>(null) }

    val imagePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        if (uri != null) {
            coverAction = CoverEditAction.Replace(uri)
            errorMessage = null
        }
    }

    val hasCover = when (coverAction) {
        CoverEditAction.Keep -> !track.artworkPath.isNullOrBlank()
        CoverEditAction.Remove -> false
        is CoverEditAction.Replace -> true
    }

    Dialog(
        onDismissRequest = { if (!isSaving) onDismiss() },
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 24.dp)
                .imePadding()
                .clip(RoundedCornerShape(24.dp))
                .background(PulseSurfaceElevated)
                .border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(24.dp))
                .verticalScroll(rememberScrollState())
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = str.dialogTitle,
                    color = PulseTextPrimary,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold
                )
                IconButton(
                    onClick = onDismiss,
                    enabled = !isSaving,
                    modifier = Modifier.size(32.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = CopyText.Close.text(LocalLanguage.current),
                        tint = PulseTextSecondary,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                when (val action = coverAction) {
                    CoverEditAction.Keep -> {
                        TrackArtwork(
                            artworkPath = track.artworkPath,
                            modifier = Modifier.size(76.dp),
                            cornerRadius = 14.dp
                        )
                    }
                    CoverEditAction.Remove -> {
                        TrackArtwork(
                            artworkPath = null,
                            modifier = Modifier.size(76.dp),
                            cornerRadius = 14.dp
                        )
                    }
                    is CoverEditAction.Replace -> {
                        Box(
                            modifier = Modifier
                                .size(76.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(PulseSurface),
                            contentAlignment = Alignment.Center
                        ) {
                            AsyncImage(
                                model = action.uri,
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                    }
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = { imagePicker.launch("image/*") },
                        enabled = !isSaving,
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Image,
                            contentDescription = null,
                            tint = PulseAccent,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (hasCover) str.replaceCover else str.chooseCover,
                            color = PulseTextPrimary,
                            fontSize = 13.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    if (hasCover) {
                        TextButton(
                            onClick = {
                                coverAction = CoverEditAction.Remove
                                errorMessage = null
                            },
                            enabled = !isSaving,
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                            modifier = Modifier.align(Alignment.Start)
                        ) {
                            Text(
                                text = str.removeCover,
                                color = PulsePink,
                                fontSize = 13.sp
                            )
                        }
                    }
                }
            }

            OutlinedTextField(
                value = title,
                onValueChange = {
                    title = it
                    if (errorMessage != null) errorMessage = null
                },
                label = { Text(str.titleLabel) },
                singleLine = true,
                enabled = !isSaving,
                isError = title.isBlank() && errorMessage != null,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = PulseAccent,
                    unfocusedBorderColor = Color.White.copy(alpha = 0.16f),
                    focusedTextColor = PulseTextPrimary,
                    unfocusedTextColor = PulseTextPrimary,
                    focusedLabelColor = PulseAccent,
                    unfocusedLabelColor = PulseTextSecondary,
                    cursorColor = PulseAccent
                ),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            )

            OutlinedTextField(
                value = artist,
                onValueChange = {
                    artist = it
                    if (errorMessage != null) errorMessage = null
                },
                label = { Text(str.artistLabel) },
                singleLine = true,
                enabled = !isSaving,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = PulseAccent,
                    unfocusedBorderColor = Color.White.copy(alpha = 0.16f),
                    focusedTextColor = PulseTextPrimary,
                    unfocusedTextColor = PulseTextPrimary,
                    focusedLabelColor = PulseAccent,
                    unfocusedLabelColor = PulseTextSecondary,
                    cursorColor = PulseAccent
                ),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            )

            if (!errorMessage.isNullOrBlank()) {
                Text(
                    text = errorMessage.orEmpty(),
                    color = PulsePink,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.End),
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(
                    onClick = onDismiss,
                    enabled = !isSaving
                ) {
                    Text(str.cancel, color = PulseTextSecondary)
                }

                Button(
                    onClick = {
                        val trimmedTitle = title.trim()
                        if (trimmedTitle.isBlank()) {
                            errorMessage = str.titleRequired
                            return@Button
                        }
                        if (isSaving) return@Button
                        isSaving = true
                        errorMessage = null
                        scope.launch {
                            val err = onSave(trimmedTitle, artist.trim(), coverAction)
                            isSaving = false
                            if (err != null) {
                                errorMessage = err
                            }
                        }
                    },
                    enabled = !isSaving,
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = PulseAccent)
                ) {
                    if (isSaving) {
                        CircularProgressIndicator(
                            color = Color.White,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                    }
                    Text(
                        text = str.save,
                        color = Color.White,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }
}
