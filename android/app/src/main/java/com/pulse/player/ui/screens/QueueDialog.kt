package com.pulse.player.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.QueueMusic
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.pulse.player.data.Track
import com.pulse.player.player.PlaybackState
import com.pulse.player.ui.components.TrackArtwork
import com.pulse.player.ui.i18n.AppLanguage
import com.pulse.player.ui.i18n.LocalLanguage
import com.pulse.player.ui.theme.PulseAccent
import com.pulse.player.ui.theme.PulseSurface
import com.pulse.player.ui.theme.PulseSurfaceElevated
import com.pulse.player.ui.theme.PulseTextPrimary
import com.pulse.player.ui.theme.PulseTextSecondary

internal data class QueueStrings(
    val title: String,
    val empty: String,
    val unavailableTrack: String,
    val currentLabel: String,
    val moveUp: String,
    val moveDown: String,
    val close: String
)

internal fun queueStringsFor(lang: AppLanguage): QueueStrings = when (lang) {
    AppLanguage.EN -> QueueStrings(
        title = "Queue",
        empty = "Queue is empty",
        unavailableTrack = "Unavailable track",
        currentLabel = "Now playing",
        moveUp = "Move up",
        moveDown = "Move down",
        close = "Close"
    )
    AppLanguage.RU -> QueueStrings(
        title = "Очередь",
        empty = "Очередь пуста",
        unavailableTrack = "Недоступный трек",
        currentLabel = "Сейчас играет",
        moveUp = "Вверх",
        moveDown = "Вниз",
        close = "Закрыть"
    )
    AppLanguage.ES -> QueueStrings(
        title = "Cola",
        empty = "La cola está vacía",
        unavailableTrack = "Pista no disponible",
        currentLabel = "Reproduciendo",
        moveUp = "Subir",
        moveDown = "Bajar",
        close = "Cerrar"
    )
    AppLanguage.DE -> QueueStrings(
        title = "Warteschlange",
        empty = "Warteschlange ist leer",
        unavailableTrack = "Titel nicht verfügbar",
        currentLabel = "Läuft gerade",
        moveUp = "Nach oben",
        moveDown = "Nach unten",
        close = "Schließen"
    )
    AppLanguage.FR -> QueueStrings(
        title = "File d’attente",
        empty = "La file est vide",
        unavailableTrack = "Titre indisponible",
        currentLabel = "En cours",
        moveUp = "Monter",
        moveDown = "Descendre",
        close = "Fermer"
    )
}

@Composable
fun QueueDialog(
    queueIds: List<String>,
    allTracks: List<Track>,
    playbackState: PlaybackState,
    onMoveItem: (fromIndex: Int, toIndex: Int, expectedTrackId: String) -> Unit,
    onDismiss: () -> Unit
) {
    val language = LocalLanguage.current
    val qStr = remember(language) { queueStringsFor(language) }
    val tracksById = remember(allTracks) { allTracks.associateBy { it.id } }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .heightIn(max = 560.dp)
                .clip(RoundedCornerShape(22.dp))
                .background(PulseSurfaceElevated)
                .border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(22.dp))
                .padding(16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.QueueMusic,
                        contentDescription = null,
                        tint = PulseAccent,
                        modifier = Modifier.size(22.dp)
                    )
                    Text(
                        text = "${qStr.title} (${queueIds.size})",
                        color = PulseTextPrimary,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
                IconButton(onClick = onDismiss) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = qStr.close,
                        tint = PulseTextSecondary
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            if (queueIds.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 32.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = qStr.empty,
                        color = PulseTextSecondary,
                        fontSize = 14.sp
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    itemsIndexed(
                        items = queueIds,
                        key = { index, trackId -> "$index:$trackId" }
                    ) { index, trackId ->
                        val track = tracksById[trackId]
                        val isCurrent = trackId.isNotEmpty() && playbackState.currentTrackId == trackId
                        val canMoveUp = index > 0 && trackId.isNotEmpty()
                        val canMoveDown = index < queueIds.lastIndex && trackId.isNotEmpty()
                        val label = track?.title ?: qStr.unavailableTrack

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(
                                    if (isCurrent) PulseAccent.copy(alpha = 0.16f)
                                    else PulseSurface.copy(alpha = 0.78f)
                                )
                                .border(
                                    width = 1.dp,
                                    color = if (isCurrent) PulseAccent.copy(alpha = 0.48f)
                                    else Color.White.copy(alpha = 0.05f),
                                    shape = RoundedCornerShape(14.dp)
                                )
                                .padding(start = 10.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "${index + 1}",
                                color = if (isCurrent) PulseAccent else PulseTextSecondary,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.width(22.dp)
                            )

                            if (track != null) {
                                TrackArtwork(
                                    artworkPath = track.artworkPath,
                                    modifier = Modifier.size(40.dp),
                                    cornerRadius = 8.dp,
                                    isPlayingOverlay = isCurrent && playbackState.isPlaying
                                )
                            } else {
                                Box(
                                    modifier = Modifier
                                        .size(40.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(Color.White.copy(alpha = 0.06f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.MusicNote,
                                        contentDescription = null,
                                        tint = PulseTextSecondary.copy(alpha = 0.6f),
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.width(10.dp))

                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = label,
                                    color = if (isCurrent) PulseAccent
                                    else if (track != null) PulseTextPrimary
                                    else PulseTextSecondary,
                                    fontSize = 14.sp,
                                    fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                val subtitle = when {
                                    isCurrent && track != null -> "${qStr.currentLabel} • ${track.artist}"
                                    isCurrent -> qStr.currentLabel
                                    track != null -> track.artist
                                    else -> trackId.ifEmpty { "#${index + 1}" }
                                }
                                Text(
                                    text = subtitle,
                                    color = PulseTextSecondary,
                                    fontSize = 12.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            IconButton(
                                onClick = { onMoveItem(index, index - 1, trackId) },
                                enabled = canMoveUp,
                                modifier = Modifier
                                    .size(36.dp)
                                    .semantics {
                                        contentDescription = "${qStr.moveUp}: $label"
                                    }
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.ArrowUpward,
                                    contentDescription = null,
                                    tint = if (canMoveUp) PulseTextPrimary
                                    else PulseTextSecondary.copy(alpha = 0.28f),
                                    modifier = Modifier.size(18.dp)
                                )
                            }

                            IconButton(
                                onClick = { onMoveItem(index, index + 1, trackId) },
                                enabled = canMoveDown,
                                modifier = Modifier
                                    .size(36.dp)
                                    .semantics {
                                        contentDescription = "${qStr.moveDown}: $label"
                                    }
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.ArrowDownward,
                                    contentDescription = null,
                                    tint = if (canMoveDown) PulseTextPrimary
                                    else PulseTextSecondary.copy(alpha = 0.28f),
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
