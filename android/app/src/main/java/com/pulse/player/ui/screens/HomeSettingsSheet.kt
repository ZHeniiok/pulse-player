package com.pulse.player.ui.screens

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.RestoreFromTrash
import androidx.compose.material.icons.rounded.SystemUpdateAlt
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pulse.player.data.Track
import com.pulse.player.player.CrossfadeMath
import com.pulse.player.player.PulseCrossfade
import kotlin.math.roundToInt
import com.pulse.player.sync.SyncUiState
import com.pulse.player.ui.components.TrackArtwork
import com.pulse.player.ui.i18n.AppLanguage
import com.pulse.player.ui.i18n.CopyText
import com.pulse.player.ui.i18n.LibraryUiStrings
import com.pulse.player.ui.i18n.LocalLanguage
import com.pulse.player.ui.i18n.PulseStrings
import com.pulse.player.ui.theme.PulseAccent
import com.pulse.player.ui.theme.PulseBackground
import com.pulse.player.ui.theme.PulseCyan
import com.pulse.player.ui.theme.PulseSurface
import com.pulse.player.ui.theme.PulseSurfaceElevated
import com.pulse.player.ui.theme.PulseTextPrimary
import com.pulse.player.ui.theme.PulseTextSecondary
import com.pulse.player.ui.theme.PulseVisualPreferences
import com.pulse.player.ui.theme.SpotifyGreen

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
internal fun HomeSettingsSheet(
    language: AppLanguage,
    strings: PulseStrings,
    libraryStrings: LibraryUiStrings,
    onSelectLanguage: (AppLanguage) -> Unit,
    syncState: SyncUiState,
    trashedTracks: List<Track>,
    storageFormatted: String,
    isUpdatingEngine: Boolean,
    onSyncAuth: (String, String, String, Boolean) -> Unit,
    onSyncLogout: () -> Unit,
    onSyncNow: () -> Unit,
    onRestoreTrack: (String) -> Unit,
    onUpdateEngine: () -> Unit,
    onDismiss: () -> Unit
) {
    var serverInput by remember(syncState.serverUrl) { mutableStateOf(syncState.serverUrl) }
    var userInput by remember { mutableStateOf(syncState.username) }
    var passInput by remember { mutableStateOf("") }
    val crossfadeSeconds by PulseCrossfade.durationSeconds.collectAsState()
    val context = LocalContext.current
    val uiLanguage = LocalLanguage.current
    LaunchedEffect(context) { PulseVisualPreferences.ensureLoaded(context) }
    val lightweightVisuals by PulseVisualPreferences.lightweightVisuals.collectAsState()

    ModalBottomSheet(
        onDismissRequest = onDismiss,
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
                text = strings.settingsTitle,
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
                    text = strings.languageLabel,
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

            // Crossfade Slider (0 = off, 1..12 seconds)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(PulseSurfaceElevated)
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = strings.crossfadeTitle,
                        color = PulseTextPrimary,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = if (crossfadeSeconds == 0) {
                            strings.crossfadeOff
                        } else {
                            strings.crossfadeSecondsFormat.replace("%d", crossfadeSeconds.toString())
                        },
                        color = if (crossfadeSeconds == 0) PulseTextSecondary else PulseAccent,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                Slider(
                    value = crossfadeSeconds.toFloat(),
                    onValueChange = { PulseCrossfade.setDurationSeconds(it.roundToInt()) },
                    valueRange = CrossfadeMath.MIN_DURATION_SECONDS.toFloat()..CrossfadeMath.MAX_DURATION_SECONDS.toFloat(),
                    steps = CrossfadeMath.MAX_DURATION_SECONDS - CrossfadeMath.MIN_DURATION_SECONDS - 1,
                    colors = SliderDefaults.colors(
                        thumbColor = PulseAccent,
                        activeTrackColor = PulseAccent,
                        inactiveTrackColor = Color.White.copy(alpha = 0.14f)
                    )
                )
            }

            // Lightweight visuals toggle
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(PulseSurfaceElevated)
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = CopyText.LightweightVisuals.text(uiLanguage),
                        color = PulseTextPrimary,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = CopyText.LightweightVisualsDesc.text(uiLanguage),
                        color = PulseTextSecondary,
                        fontSize = 12.sp,
                        lineHeight = 16.sp
                    )
                }
                Switch(
                    checked = lightweightVisuals,
                    onCheckedChange = { PulseVisualPreferences.setLightweightVisuals(context, it) },
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = Color.White,
                        checkedTrackColor = PulseAccent,
                        uncheckedThumbColor = PulseTextSecondary,
                        uncheckedTrackColor = Color.White.copy(alpha = 0.12f)
                    )
                )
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
                    text = strings.accountSyncTitle,
                    color = PulseCyan,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold
                )

                if (syncState.isLoggedIn) {
                    Text(
                        text = "${strings.accountLabel}: ${syncState.username}\n${strings.serverLabel}: ${syncState.serverUrl}",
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
                                Text(strings.syncNowBtn, color = PulseBackground, fontWeight = FontWeight.Bold)
                            }
                        }
                        Button(
                            onClick = onSyncLogout,
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = Color.White.copy(alpha = 0.1f))
                        ) {
                            Text(strings.logoutBtn, color = PulseTextPrimary)
                        }
                    }
                } else {
                    OutlinedTextField(
                        value = serverInput,
                        onValueChange = { serverInput = it },
                        label = { Text(strings.serverAddressLabel, fontSize = 12.sp) },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = userInput,
                        onValueChange = { userInput = it },
                        label = { Text(strings.usernameLabel, fontSize = 12.sp) },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = passInput,
                        onValueChange = { passInput = it },
                        label = { Text(strings.passwordLabel, fontSize = 12.sp) },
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
                            Text(strings.loginBtn, color = Color.White, fontWeight = FontWeight.Bold)
                        }
                        Button(
                            onClick = { onSyncAuth(serverInput, userInput, passInput, true) },
                            enabled = !syncState.isSyncing,
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = Color.White.copy(alpha = 0.12f)),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(strings.registerBtn, color = Color.White)
                        }
                    }
                }
            }

            // Trash & Restore Card
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(PulseSurfaceElevated)
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.RestoreFromTrash,
                        contentDescription = null,
                        tint = PulseAccent,
                        modifier = Modifier.size(19.dp)
                    )
                    Text(
                        text = if (trashedTracks.isNotEmpty()) {
                            "${libraryStrings.trashTitle} (${trashedTracks.size})"
                        } else {
                            libraryStrings.trashTitle
                        },
                        color = PulseTextPrimary,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                if (trashedTracks.isEmpty()) {
                    Text(
                        text = libraryStrings.trashEmpty,
                        color = PulseTextSecondary,
                        fontSize = 12.sp
                    )
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        trashedTracks.forEach { track ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(PulseSurface.copy(alpha = 0.8f))
                                    .border(
                                        width = 1.dp,
                                        color = Color.White.copy(alpha = 0.06f),
                                        shape = RoundedCornerShape(12.dp)
                                    )
                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                TrackArtwork(
                                    artworkPath = track.artworkPath,
                                    modifier = Modifier.size(40.dp),
                                    cornerRadius = 8.dp
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = track.title,
                                        color = PulseTextPrimary,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = track.artist,
                                        color = PulseTextSecondary,
                                        fontSize = 11.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                TextButton(
                                    onClick = { onRestoreTrack(track.id) },
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                                ) {
                                    Text(
                                        text = libraryStrings.restoreAction,
                                        color = PulseCyan,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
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
                    Text(strings.storageUsed, color = PulseTextPrimary, fontWeight = FontWeight.SemiBold)
                    Text(strings.storageSubtitle, color = PulseTextSecondary, fontSize = 12.sp)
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
                    Text(strings.updatingYtDlp, color = Color.White)
                } else {
                    Icon(Icons.Rounded.SystemUpdateAlt, contentDescription = null, tint = Color.White)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(strings.updateYtDlpBtn, color = Color.White, fontWeight = FontWeight.SemiBold)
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
                    text = strings.islandTip,
                    color = PulseTextSecondary,
                    fontSize = 12.sp,
                    lineHeight = 18.sp
                )
            }

            Spacer(modifier = Modifier.height(22.dp))
        }
    }
}
