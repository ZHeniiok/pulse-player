package com.pulse.player.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pulse.player.DuplicateDownloadPrompt
import com.pulse.player.data.DownloadState
import com.pulse.player.data.DownloadTask
import com.pulse.player.data.Track
import com.pulse.player.download.SearchResultItem
import com.pulse.player.isActiveDownloadState
import com.pulse.player.search.SearchResultVariant
import com.pulse.player.search.TikTokHistoryEntry
import com.pulse.player.search.TikTokHistoryRules
import com.pulse.player.ui.components.IdentifyButton
import com.pulse.player.ui.components.TrackArtwork
import com.pulse.player.ui.i18n.AppLanguage
import com.pulse.player.ui.i18n.CopyText
import com.pulse.player.ui.i18n.LibraryUiStrings
import com.pulse.player.ui.i18n.LocalLanguage
import com.pulse.player.ui.i18n.PulseStrings
import com.pulse.player.ui.i18n.SearchStageStrings
import com.pulse.player.ui.theme.PulseAccent
import com.pulse.player.ui.theme.PulseBackground
import com.pulse.player.ui.theme.PulseCyan
import com.pulse.player.ui.theme.PulsePink
import com.pulse.player.ui.theme.PulseSurface
import com.pulse.player.ui.theme.PulseSurfaceElevated
import com.pulse.player.ui.theme.PulseTextPrimary
import com.pulse.player.ui.theme.PulseTextSecondary
import com.pulse.player.ui.theme.badgeColor
import com.pulse.player.ui.theme.formatDuration

@Composable
internal fun DownloadInputCard(
    language: AppLanguage,
    strings: PulseStrings,
    searchStrings: SearchStageStrings,
    historyCount: Int,
    linkInput: String,
    onInput: (String) -> Unit,
    onDownloadUrl: (String) -> Unit,
    onIdentifyFile: () -> Unit,
    onOpenHistory: () -> Unit
) {
    val clipboard = LocalClipboardManager.current

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(
                Brush.verticalGradient(
                    listOf(
                        PulseSurfaceElevated.copy(alpha = 0.92f),
                        PulseSurface.copy(alpha = 0.96f)
                    )
                )
            )
            .border(
                width = 1.dp,
                brush = Brush.linearGradient(
                    listOf(
                        PulseCyan.copy(alpha = 0.28f),
                        Color.White.copy(alpha = 0.07f)
                    )
                ),
                shape = RoundedCornerShape(20.dp)
            )
            .padding(14.dp)
    ) {
        Text(
            text = strings.findOrDownload,
            color = PulseTextPrimary,
            fontSize = 16.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = strings.sourcesSubtitle,
            color = PulseTextSecondary,
            fontSize = 11.5.sp,
            lineHeight = 15.sp
        )
        Spacer(modifier = Modifier.height(10.dp))

        OutlinedTextField(
            value = linkInput,
            onValueChange = onInput,
            placeholder = {
                Text(
                    strings.queryOrLinkPlaceholder,
                    color = PulseTextSecondary.copy(alpha = 0.7f),
                    fontSize = 13.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            },
            leadingIcon = {
                Icon(
                    Icons.Rounded.Link,
                    contentDescription = null,
                    tint = PulseCyan,
                    modifier = Modifier.size(20.dp)
                )
            },
            trailingIcon = {
                if (linkInput.isNotEmpty()) {
                    IconButton(onClick = { onInput("") }) {
                        Icon(
                            Icons.Rounded.Close,
                            contentDescription = CopyText.Clear.text(LocalLanguage.current),
                            tint = PulseTextSecondary
                        )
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
            shape = RoundedCornerShape(14.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = PulseCyan.copy(alpha = 0.85f),
                unfocusedBorderColor = Color.White.copy(alpha = 0.10f),
                focusedContainerColor = PulseBackground.copy(alpha = 0.55f),
                unfocusedContainerColor = PulseBackground.copy(alpha = 0.42f),
                focusedTextColor = PulseTextPrimary,
                unfocusedTextColor = PulseTextPrimary
            ),
            modifier = Modifier.fillMaxWidth()
        )

        Spacer(modifier = Modifier.height(10.dp))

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
            contentPadding = PaddingValues(horizontal = 12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .height(46.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(
                    Brush.horizontalGradient(
                        listOf(PulseAccent, PulseCyan)
                    )
                )
        ) {
            Icon(
                imageVector = Icons.Rounded.Download,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(19.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = if (linkInput.isBlank()) strings.pasteAndDownload else strings.searchBtn,
                color = Color.White,
                fontWeight = FontWeight.Bold,
                fontSize = 14.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(modifier = Modifier.height(8.dp))
        IdentifyButton(language, onIdentifyFile)
        Spacer(modifier = Modifier.height(6.dp))
        OutlinedButton(
            onClick = onOpenHistory,
            shape = RoundedCornerShape(12.dp),
            border = BorderStroke(1.dp, PulseCyan.copy(alpha = 0.30f)),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
            modifier = Modifier
                .fillMaxWidth()
                .height(42.dp)
        ) {
            Icon(Icons.Rounded.History, contentDescription = null, tint = PulseCyan, modifier = Modifier.size(17.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = if (historyCount > 0) "${searchStrings.historyButton} ($historyCount)" else searchStrings.historyButton,
                color = PulseCyan,
                fontSize = 13.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
internal fun SearchResultRow(
    item: SearchResultItem,
    variant: SearchResultVariant,
    canPreview: Boolean,
    isPreviewActive: Boolean,
    searchStrings: SearchStageStrings,
    onTogglePreview: () -> Unit,
    onSelect: () -> Unit
) {
    val variantLabel = when (variant) {
        SearchResultVariant.ORIGINAL -> searchStrings.variantOriginal
        SearchResultVariant.REMIX -> searchStrings.variantRemix
        SearchResultVariant.SLOWED -> searchStrings.variantSlowed
        SearchResultVariant.SPED_UP -> searchStrings.variantSpedUp
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(PulseSurfaceElevated)
            .border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(16.dp))
            .clickable(onClick = onSelect)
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
            Spacer(modifier = Modifier.height(4.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = variantLabel,
                    color = if (variant == SearchResultVariant.ORIGINAL) PulseTextSecondary else PulsePink,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(
                            if (variant == SearchResultVariant.ORIGINAL) Color.White.copy(alpha = 0.08f)
                            else PulsePink.copy(alpha = 0.16f)
                        )
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                )
                if (!canPreview) {
                    Text(
                        text = "YouTube",
                        color = PulseTextSecondary,
                        fontSize = 11.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
        IconButton(
            onClick = onTogglePreview,
            modifier = Modifier
                .size(38.dp)
                .clip(CircleShape)
                .background(if (canPreview && isPreviewActive) PulsePink.copy(alpha = 0.25f) else PulseCyan.copy(alpha = 0.2f))
        ) {
            Icon(
                imageVector = if (canPreview && isPreviewActive) Icons.Rounded.Stop else Icons.Rounded.PlayArrow,
                contentDescription = when {
                    !canPreview -> "YouTube"
                    isPreviewActive -> searchStrings.previewStop
                    else -> searchStrings.previewPlay
                },
                tint = if (canPreview && isPreviewActive) PulsePink else PulseCyan,
                modifier = Modifier.size(20.dp)
            )
        }
        Spacer(modifier = Modifier.width(6.dp))
        IconButton(
            onClick = onSelect,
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

@Composable
internal fun TikTokHistoryDialog(
    entries: List<TikTokHistoryEntry>,
    searchStrings: SearchStageStrings,
    libraryStrings: LibraryUiStrings,
    onClear: () -> Unit,
    onDismiss: () -> Unit
) {
    var query by remember { mutableStateOf("") }
    val filtered = remember(entries, query) { TikTokHistoryRules.filterByTitle(entries, query) }
    val dateFormat = remember {
        java.text.DateFormat.getDateTimeInstance(java.text.DateFormat.SHORT, java.text.DateFormat.SHORT)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = PulseSurface,
        shape = RoundedCornerShape(24.dp),
        title = {
            Text(
                text = searchStrings.historyTitle,
                color = PulseTextPrimary,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text(searchStrings.historySearchPlaceholder, fontSize = 13.sp) },
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, tint = PulseTextSecondary) },
                    trailingIcon = {
                        if (query.isNotEmpty()) {
                            IconButton(onClick = { query = "" }) {
                                Icon(Icons.Rounded.Close, contentDescription = null, tint = PulseTextSecondary)
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                if (filtered.isEmpty()) {
                    Text(
                        text = searchStrings.historyEmpty,
                        color = PulseTextSecondary,
                        fontSize = 13.sp
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 320.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(filtered, key = { it.id }) { entry ->
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(PulseSurfaceElevated)
                                    .padding(10.dp)
                            ) {
                                Text(
                                    text = entry.title,
                                    color = PulseTextPrimary,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (entry.artist.isNotBlank()) {
                                    Text(
                                        text = entry.artist,
                                        color = PulseCyan,
                                        fontSize = 12.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Text(
                                    text = dateFormat.format(java.util.Date(entry.recognizedAt)),
                                    color = PulseTextSecondary,
                                    fontSize = 11.sp
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            if (entries.isNotEmpty()) {
                TextButton(onClick = onClear) {
                    Text(searchStrings.historyClear, color = PulsePink, fontWeight = FontWeight.SemiBold)
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(libraryStrings.closeAction, color = PulseTextSecondary)
            }
        }
    )
}

@Composable
internal fun DownloadTaskCard(
    task: DownloadTask,
    libraryStrings: LibraryUiStrings,
    onCancel: () -> Unit,
    onDismiss: () -> Unit
) {
    val isActive = isActiveDownloadState(task.state)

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
            if (isActive) {
                IconButton(onClick = onCancel) {
                    Icon(
                        Icons.Rounded.Close,
                        contentDescription = libraryStrings.cancelDownload,
                        tint = PulsePink
                    )
                }
            } else if (task.state == DownloadState.FAILED || task.state == DownloadState.COMPLETED) {
                IconButton(onClick = onDismiss) {
                    Icon(
                        Icons.Rounded.Close,
                        contentDescription = CopyText.Close.text(LocalLanguage.current),
                        tint = PulseTextSecondary
                    )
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
internal fun DeleteTrackConfirmDialog(
    track: Track,
    libraryStrings: LibraryUiStrings,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = PulseSurface,
        shape = RoundedCornerShape(24.dp),
        title = {
            Text(
                text = libraryStrings.confirmDeleteTitle,
                color = PulseTextPrimary,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Text(
                text = libraryStrings.confirmDeleteMessage(track.title),
                color = PulseTextSecondary,
                fontSize = 14.sp
            )
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(containerColor = PulsePink)
            ) {
                Text(libraryStrings.confirmDeleteAction, color = Color.White, fontWeight = FontWeight.SemiBold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(libraryStrings.cancelAction, color = PulseTextSecondary)
            }
        }
    )
}

@Composable
internal fun DuplicateDownloadDialog(
    prompt: DuplicateDownloadPrompt,
    libraryStrings: LibraryUiStrings,
    onPlay: (Track) -> Unit,
    onRestore: (Track) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = PulseSurface,
        shape = RoundedCornerShape(24.dp),
        title = {
            Text(
                text = libraryStrings.duplicateTitle,
                color = PulseTextPrimary,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Text(
                text = if (prompt.inTrash) {
                    libraryStrings.duplicateTrashMessage(prompt.track.title)
                } else {
                    libraryStrings.duplicateLibraryMessage(prompt.track.title)
                },
                color = PulseTextSecondary,
                fontSize = 14.sp
            )
        },
        confirmButton = {
            Button(
                onClick = {
                    if (prompt.inTrash) onRestore(prompt.track) else onPlay(prompt.track)
                },
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(containerColor = PulseAccent)
            ) {
                Text(
                    text = if (prompt.inTrash) libraryStrings.restoreAction else libraryStrings.playExistingAction,
                    color = Color.White,
                    fontWeight = FontWeight.SemiBold
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(libraryStrings.closeAction, color = PulseTextSecondary)
            }
        }
    )
}
