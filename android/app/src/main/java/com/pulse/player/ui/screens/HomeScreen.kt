package com.pulse.player.ui.screens

import com.pulse.player.ui.i18n.*

import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.SystemUpdateAlt
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import com.pulse.player.download.SearchResultItem
import com.pulse.player.sync.SyncUiState
import com.pulse.player.ui.i18n.AppLanguage
import com.pulse.player.ui.i18n.PulseStrings
import com.pulse.player.ui.i18n.stringsFor
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pulse.player.data.DownloadState
import com.pulse.player.data.DownloadTask
import com.pulse.player.data.Track
import com.pulse.player.player.PlaybackState
import com.pulse.player.ui.components.IdentifyButton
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

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun HomeScreen(
    selectedTab: PulseTab,
    onSelectTab: (PulseTab) -> Unit,
    language: AppLanguage,
    onSelectLanguage: (AppLanguage) -> Unit,
    tracks: List<Track>,
    downloads: List<DownloadTask>,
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
    onClearSearchResults: () -> Unit,
    onDismissDownload: (String) -> Unit,
    onPlayTrack: (Track) -> Unit,
    onToggleFavorite: (String) -> Unit,
    onDeleteTrack: (String) -> Unit,
    onUpdateEngine: () -> Unit,
    onSyncAuth: (String, String, String, Boolean) -> Unit,
    onSyncLogout: () -> Unit,
    onSyncNow: () -> Unit,
    hasMiniPlayer: Boolean
) {
    var showSettings by remember { mutableStateOf(false) }
    val clipboard = LocalClipboardManager.current
    val str = remember(language) { stringsFor(language) }

    val activeDownloadCount = downloads.count {
        it.state == DownloadState.QUEUED ||
            it.state == DownloadState.RESOLVING ||
            it.state == DownloadState.DOWNLOADING
    }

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
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(
                                    Brush.linearGradient(
                                        listOf(PulseAccent, PulsePink, PulseCyan)
                                    )
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.MusicNote,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column {
                            Text(
                                text = "Pulse Player",
                                color = PulseTextPrimary,
                                fontSize = 22.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(
                                    modifier = Modifier
                                        .size(7.dp)
                                        .clip(CircleShape)
                                        .background(if (engineReady) SpotifyGreen else Color(0xFFF59E0B))
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = if (engineReady) str.engineReady else str.engineStarting,
                                    color = PulseTextSecondary,
                                    fontSize = 12.sp
                                )
                            }
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        IconButton(
                            onClick = {
                                if (syncState.isLoggedIn) onSyncNow() else showSettings = true
                            },
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(
                                    if (syncState.isLoggedIn) PulseCyan.copy(alpha = 0.18f)
                                    else Color.White.copy(alpha = 0.07f)
                                )
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Sync,
                                contentDescription = CopyText.Sync.text(LocalLanguage.current),
                                tint = if (syncState.isLoggedIn) PulseCyan else PulseTextPrimary
                            )
                        }
                        IconButton(
                            onClick = { showSettings = true },
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = 0.07f))
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Settings,
                                contentDescription = CopyText.Settings.text(LocalLanguage.current),
                                tint = PulseTextPrimary
                            )
                        }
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
                                fontWeight = FontWeight.Bold
                            )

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
                            onDelete = { onDeleteTrack(track.id) }
                        )
                    }
                }
            } else {
                // ===== TAB 2: DOWNLOADS =====
                item {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(22.dp))
                            .background(PulseSurface.copy(alpha = 0.94f))
                            .border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(22.dp))
                            .padding(18.dp)
                    ) {
                        Text(
                            text = str.findOrDownload,
                            color = PulseTextPrimary,
                            fontSize = 17.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = str.sourcesSubtitle,
                            color = PulseTextSecondary,
                            fontSize = 12.sp
                        )
                        Spacer(modifier = Modifier.height(14.dp))

                        OutlinedTextField(
                            value = linkInput,
                            onValueChange = { onInput(it) },
                            placeholder = {
                                Text(
                                    str.queryOrLinkPlaceholder,
                                    color = PulseTextSecondary.copy(alpha = 0.7f),
                                    fontSize = 14.sp
                                )
                            },
                            leadingIcon = {
                                Icon(
                                    Icons.Rounded.Link,
                                    contentDescription = null,
                                    tint = PulseAccent
                                )
                            },
                            trailingIcon = {
                                if (linkInput.isNotEmpty()) {
                                    IconButton(onClick = { onInput("") }) {
                                        Icon(Icons.Rounded.Close, contentDescription = CopyText.Clear.text(LocalLanguage.current), tint = PulseTextSecondary)
                                    }
                                } else {
                                    IconButton(
                                        onClick = {
                                            val clipText = clipboard.getText()?.text
                                            if (!clipText.isNullOrBlank()) {
                                                onInput(clipText)
                                            }
                                        }
                                    ) {
                                        Icon(
                                            Icons.Rounded.ContentPaste,
                                            contentDescription = CopyText.Paste.text(LocalLanguage.current),
                                            tint = PulseCyan
                                        )
                                    }
                                }
                            },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                            keyboardActions = KeyboardActions(
                                onDone = {
                                    if (linkInput.isNotBlank()) {
                                        onDownloadUrl(linkInput)
                                        onInput("")
                                    }
                                }
                            ),
                            shape = RoundedCornerShape(16.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = PulseAccent,
                                unfocusedBorderColor = Color.White.copy(alpha = 0.12f),
                                focusedContainerColor = PulseSurfaceElevated,
                                unfocusedContainerColor = PulseSurfaceElevated,
                                focusedTextColor = PulseTextPrimary,
                                unfocusedTextColor = PulseTextPrimary
                            ),
                            modifier = Modifier.fillMaxWidth()
                        )

                        Spacer(modifier = Modifier.height(14.dp))

                        Button(
                            onClick = {
                                val toDownload = linkInput.ifBlank { clipboard.getText()?.text.orEmpty() }
                                if (toDownload.isNotBlank()) {
                                    onDownloadUrl(toDownload)
                                    onInput("")
                                }
                            },
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = Color.Transparent
                            ),
                            contentPadding = PaddingValues(),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(
                                    Brush.horizontalGradient(
                                        listOf(PulseAccent, PulsePink)
                                    )
                                )
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Download,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = if (linkInput.isBlank()) str.pasteAndDownload else str.searchBtn,
                                color = Color.White,
                                fontWeight = FontWeight.Bold,
                                fontSize = 15.sp
                            )
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                        IdentifyButton(language, onIdentifyFile)
                    }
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
                                Icon(Icons.Rounded.Close, contentDescription = CopyText.Clear.text(LocalLanguage.current), tint = PulseTextSecondary)
                            }
                        }
                    }
                    items(searchResults, key = { it.id }) { item ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .background(PulseSurfaceElevated)
                                .border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(16.dp))
                                .clickable { onSelectSearchResult(item) }
                                .padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            TrackArtwork(
                                artworkPath = item.artworkUrl,
                                modifier = Modifier.size(50.dp),
                                cornerRadius = 11.dp
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = item.title,
                                    color = PulseTextPrimary,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = "${item.artist} • ${formatDuration(item.durationMs)}",
                                    color = PulseCyan,
                                    fontSize = 12.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            IconButton(
                                onClick = { onSelectSearchResult(item) },
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(CircleShape)
                                    .background(PulseAccent.copy(alpha = 0.22f))
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Download,
                                    contentDescription = CopyText.Download.text(LocalLanguage.current),
                                    tint = PulseAccent,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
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

    if (showSettings) {
        var serverInput by remember(syncState.serverUrl) { mutableStateOf(syncState.serverUrl) }
        var userInput by remember { mutableStateOf(syncState.username) }
        var passInput by remember { mutableStateOf("") }

        ModalBottomSheet(
            onDismissRequest = { showSettings = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = PulseSurface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 22.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Text(
                    text = str.settingsTitle,
                    color = PulseTextPrimary,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold
                )

                // Language Selector (5 popular languages, EN default)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .background(PulseSurfaceElevated)
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = str.languageLabel,
                        color = PulseTextPrimary,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        AppLanguage.entries.forEach { langOption ->
                            FilterChip(
                                selected = language == langOption,
                                onClick = { onSelectLanguage(langOption) },
                                label = { Text(langOption.displayName, fontSize = 13.sp) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = PulseAccent.copy(alpha = 0.28f),
                                    selectedLabelColor = Color.White
                                )
                            )
                        }
                    }
                }

                // Account & PC Sync Card
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .background(PulseSurfaceElevated)
                        .border(1.dp, PulseCyan.copy(alpha = 0.25f), RoundedCornerShape(18.dp))
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = str.accountSyncTitle,
                        color = PulseCyan,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold
                    )

                    if (syncState.isLoggedIn) {
                        Text(
                            text = "${str.accountLabel}: ${syncState.username}\n${str.serverLabel}: ${syncState.serverUrl}",
                            color = PulseTextPrimary,
                            fontSize = 13.sp,
                            lineHeight = 19.sp
                        )
                        if (syncState.statusText.isNotBlank()) {
                            Text(syncState.statusText, color = SpotifyGreen, fontSize = 12.sp)
                        }
                        if (!syncState.errorText.isNullOrBlank()) {
                            Text(syncState.errorText, color = Color(0xFFF87171), fontSize = 12.sp)
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Button(
                                onClick = onSyncNow,
                                enabled = !syncState.isSyncing,
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = PulseCyan),
                                modifier = Modifier.weight(1f)
                            ) {
                                if (syncState.isSyncing) {
                                    CircularProgressIndicator(
                                        color = PulseBackground,
                                        strokeWidth = 2.dp,
                                        modifier = Modifier.size(18.dp)
                                    )
                                } else {
                                    Text(str.syncNowBtn, color = PulseBackground, fontWeight = FontWeight.Bold)
                                }
                            }
                            Button(
                                onClick = onSyncLogout,
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = Color.White.copy(alpha = 0.1f))
                            ) {
                                Text(str.logoutBtn, color = PulseTextPrimary)
                            }
                        }
                    } else {
                        OutlinedTextField(
                            value = serverInput,
                            onValueChange = { serverInput = it },
                            label = { Text(str.serverAddressLabel, fontSize = 12.sp) },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = userInput,
                            onValueChange = { userInput = it },
                            label = { Text(str.usernameLabel, fontSize = 12.sp) },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = passInput,
                            onValueChange = { passInput = it },
                            label = { Text(str.passwordLabel, fontSize = 12.sp) },
                            visualTransformation = PasswordVisualTransformation(),
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        )
                        if (!syncState.errorText.isNullOrBlank()) {
                            Text(syncState.errorText, color = Color(0xFFF87171), fontSize = 12.sp)
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Button(
                                onClick = { onSyncAuth(serverInput, userInput, passInput, false) },
                                enabled = !syncState.isSyncing,
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = PulseAccent),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text(str.loginBtn, color = Color.White, fontWeight = FontWeight.Bold)
                            }
                            Button(
                                onClick = { onSyncAuth(serverInput, userInput, passInput, true) },
                                enabled = !syncState.isSyncing,
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = Color.White.copy(alpha = 0.12f)),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text(str.registerBtn, color = Color.White)
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(PulseSurfaceElevated)
                        .padding(16.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(str.storageUsed, color = PulseTextPrimary, fontWeight = FontWeight.SemiBold)
                        Text(str.storageSubtitle, color = PulseTextSecondary, fontSize = 12.sp)
                    }
                    Text(storageFormatted, color = PulseCyan, fontWeight = FontWeight.Bold)
                }

                Button(
                    onClick = onUpdateEngine,
                    enabled = !isUpdatingEngine,
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = PulseAccent),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                ) {
                    if (isUpdatingEngine) {
                        CircularProgressIndicator(
                            color = Color.White,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(str.updatingYtDlp, color = Color.White)
                    } else {
                        Icon(Icons.Rounded.SystemUpdateAlt, contentDescription = null, tint = Color.White)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(str.updateYtDlpBtn, color = Color.White, fontWeight = FontWeight.SemiBold)
                    }
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(PulseSurfaceElevated)
                        .padding(14.dp)
                ) {
                    Text(
                        text = str.islandTip,
                        color = PulseTextSecondary,
                        fontSize = 12.sp,
                        lineHeight = 18.sp
                    )
                }

                Spacer(modifier = Modifier.height(22.dp))
            }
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
                color = Color.White.copy(alpha = 0.08f)
            )
            .navigationBarsPadding()
            .padding(horizontal = 18.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        PulseTab.entries.forEach { tab ->
            val isSelected = tab == selectedTab
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(
                        if (isSelected) {
                            Brush.horizontalGradient(
                                listOf(PulseAccent.copy(alpha = 0.28f), PulsePink.copy(alpha = 0.24f))
                            )
                        } else {
                            Brush.horizontalGradient(listOf(Color.Transparent, Color.Transparent))
                        }
                    )
                    .border(
                        width = 1.dp,
                        color = if (isSelected) PulseAccent.copy(alpha = 0.55f) else Color.Transparent,
                        shape = RoundedCornerShape(16.dp)
                    )
                    .clickable { onSelectTab(tab) },
                contentAlignment = Alignment.Center
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Icon(
                        imageVector = tab.icon,
                        contentDescription = null,
                        tint = if (isSelected) Color.White else PulseTextSecondary,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    val tabLabel = if (tab == PulseTab.MUSIC) strings.tabMusic else strings.tabDownloads
                    Text(
                        text = tabLabel,
                        color = if (isSelected) Color.White else PulseTextSecondary,
                        fontSize = 14.sp,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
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
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DownloadTaskCard(
    task: DownloadTask,
    onDismiss: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(PulseSurfaceElevated)
            .border(
                1.dp,
                if (task.state == DownloadState.FAILED) Color(0xFFEF4444).copy(alpha = 0.45f)
                else Color.White.copy(alpha = 0.08f),
                RoundedCornerShape(18.dp)
            )
            .padding(12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TrackArtwork(
                artworkPath = task.artworkUrl,
                modifier = Modifier.size(46.dp),
                cornerRadius = 10.dp
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = task.title,
                    color = PulseTextPrimary,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = task.errorMessage ?: task.statusText,
                    color = if (task.state == DownloadState.FAILED) Color(0xFFF87171) else PulseTextSecondary,
                    fontSize = 12.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (task.state == DownloadState.FAILED || task.state == DownloadState.COMPLETED) {
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Rounded.Close, contentDescription = CopyText.Close.text(LocalLanguage.current), tint = PulseTextSecondary)
                }
            }
        }

        AnimatedVisibility(visible = task.state == DownloadState.DOWNLOADING || task.state == DownloadState.RESOLVING) {
            Column {
                Spacer(modifier = Modifier.height(10.dp))
                if (task.state == DownloadState.RESOLVING) {
                    LinearProgressIndicator(
                        color = task.source.badgeColor(),
                        trackColor = Color.White.copy(alpha = 0.1f),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(4.dp)
                            .clip(RoundedCornerShape(4.dp))
                    )
                } else {
                    LinearProgressIndicator(
                        progress = { task.progress },
                        color = task.source.badgeColor(),
                        trackColor = Color.White.copy(alpha = 0.1f),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(4.dp)
                            .clip(RoundedCornerShape(4.dp))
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
    onDelete: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(
                if (isCurrent) PulseAccent.copy(alpha = 0.14f) else PulseSurface.copy(alpha = 0.72f)
            )
            .border(
                width = 1.dp,
                color = if (isCurrent) PulseAccent.copy(alpha = 0.45f) else Color.White.copy(alpha = 0.05f),
                shape = RoundedCornerShape(16.dp)
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        TrackArtwork(
            artworkPath = track.artworkPath,
            modifier = Modifier.size(54.dp),
            cornerRadius = 12.dp,
            isPlayingOverlay = isPlaying
        )

        Spacer(modifier = Modifier.width(12.dp))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = track.title,
                color = if (isCurrent) PulseAccent else PulseTextPrimary,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(2.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(track.source.badgeColor())
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "${track.artist} • ${formatDuration(track.durationMs)}",
                    color = PulseTextSecondary,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        IconButton(onClick = onToggleFavorite) {
            Icon(
                imageVector = if (track.isFavorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                contentDescription = CopyText.Fav.text(LocalLanguage.current),
                tint = if (track.isFavorite) PulsePink else PulseTextSecondary,
                modifier = Modifier.size(21.dp)
            )
        }

        IconButton(onClick = onDelete) {
            Icon(
                imageVector = Icons.Rounded.DeleteOutline,
                contentDescription = CopyText.Delete.text(LocalLanguage.current),
                tint = PulseTextSecondary.copy(alpha = 0.7f),
                modifier = Modifier.size(20.dp)
            )
        }
    }
}
