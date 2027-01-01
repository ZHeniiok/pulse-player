package com.pulse.player.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.pulse.player.data.Playlist
import com.pulse.player.data.PlaylistLogic
import com.pulse.player.data.PlaylistStorage
import com.pulse.player.data.RECENTLY_ADDED_PLAYLIST_ID
import com.pulse.player.data.Track
import com.pulse.player.player.PlaybackState
import com.pulse.player.ui.components.TrackArtwork
import com.pulse.player.ui.i18n.AppLanguage
import com.pulse.player.ui.i18n.LocalLanguage
import com.pulse.player.ui.theme.PulseAccent
import com.pulse.player.ui.theme.PulseBackground
import com.pulse.player.ui.theme.PulseCyan
import com.pulse.player.ui.theme.PulsePink
import com.pulse.player.ui.theme.PulseSurface
import com.pulse.player.ui.theme.PulseSurfaceElevated
import com.pulse.player.ui.theme.PulseTextPrimary
import com.pulse.player.ui.theme.PulseTextSecondary
import java.io.File
import java.util.UUID

internal data class PlaylistStrings(
    val playlists: String,
    val recentlyAdded: String,
    val builtInHint: String,
    val createPlaylist: String,
    val editPlaylist: String,
    val newPlaylist: String,
    val playlistName: String,
    val tracksCount: (Int) -> String,
    val missingCount: (Int) -> String,
    val emptyPlaylists: String,
    val emptyPlaylistTracks: String,
    val pickCover: String,
    val clearCover: String,
    val searchTracks: String,
    val noMatchingTracks: String,
    val save: String,
    val cancel: String,
    val delete: String,
    val deleteConfirmTitle: String,
    val deleteConfirmBody: (String) -> String,
    val edit: String,
    val moveUp: String,
    val moveDown: String,
    val back: String,
    val close: String
)

internal fun playlistTitleFor(lang: AppLanguage): String = when (lang) {
    AppLanguage.EN -> "Playlists"
    AppLanguage.RU -> "Плейлисты"
    AppLanguage.ES -> "Listas"
    AppLanguage.FR -> "Playlists"
    AppLanguage.DE -> "Playlists"
}

internal fun playlistStringsFor(lang: AppLanguage): PlaylistStrings = when (lang) {
    AppLanguage.EN -> PlaylistStrings(
        playlists = "Playlists",
        recentlyAdded = "Recently added",
        builtInHint = "Latest 50 • Auto",
        createPlaylist = "New",
        editPlaylist = "Edit playlist",
        newPlaylist = "New playlist",
        playlistName = "Playlist name",
        tracksCount = { n -> "$n tracks" },
        missingCount = { n -> "$n missing" },
        emptyPlaylists = "No custom playlists yet",
        emptyPlaylistTracks = "No tracks in this playlist yet",
        pickCover = "Cover",
        clearCover = "Clear",
        searchTracks = "Search tracks...",
        noMatchingTracks = "No matching tracks",
        save = "Save",
        cancel = "Cancel",
        delete = "Delete",
        deleteConfirmTitle = "Delete playlist?",
        deleteConfirmBody = { name -> "Delete \"$name\"? Tracks stay in your library." },
        edit = "Edit",
        moveUp = "Move up",
        moveDown = "Move down",
        back = "Back",
        close = "Close"
    )
    AppLanguage.RU -> PlaylistStrings(
        playlists = "Плейлисты",
        recentlyAdded = "Недавно добавленные",
        builtInHint = "Последние 50 • Авто",
        createPlaylist = "Создать",
        editPlaylist = "Изменить плейлист",
        newPlaylist = "Новый плейлист",
        playlistName = "Название плейлиста",
        tracksCount = { n -> "Треков: $n" },
        missingCount = { n -> "недоступно: $n" },
        emptyPlaylists = "Пока нет своих плейлистов",
        emptyPlaylistTracks = "В этом плейлисте пока нет треков",
        pickCover = "Обложка",
        clearCover = "Сброс",
        searchTracks = "Поиск треков...",
        noMatchingTracks = "Ничего не найдено",
        save = "Сохранить",
        cancel = "Отмена",
        delete = "Удалить",
        deleteConfirmTitle = "Удалить плейлист?",
        deleteConfirmBody = { name -> "Удалить «$name»? Треки останутся в библиотеке." },
        edit = "Изменить",
        moveUp = "Вверх",
        moveDown = "Вниз",
        back = "Назад",
        close = "Закрыть"
    )
    AppLanguage.ES -> PlaylistStrings(
        playlists = "Listas",
        recentlyAdded = "Añadidas recientemente",
        builtInHint = "Últimas 50 • Auto",
        createPlaylist = "Nueva",
        editPlaylist = "Editar lista",
        newPlaylist = "Nueva lista",
        playlistName = "Nombre de la lista",
        tracksCount = { n -> "$n pistas" },
        missingCount = { n -> "$n faltan" },
        emptyPlaylists = "Aún no hay listas propias",
        emptyPlaylistTracks = "Esta lista no tiene pistas",
        pickCover = "Portada",
        clearCover = "Quitar",
        searchTracks = "Buscar pistas...",
        noMatchingTracks = "Sin resultados",
        save = "Guardar",
        cancel = "Cancelar",
        delete = "Eliminar",
        deleteConfirmTitle = "¿Eliminar lista?",
        deleteConfirmBody = { name -> "¿Eliminar \"$name\"? Las pistas siguen en la biblioteca." },
        edit = "Editar",
        moveUp = "Subir",
        moveDown = "Bajar",
        back = "Atrás",
        close = "Cerrar"
    )
    AppLanguage.FR -> PlaylistStrings(
        playlists = "Playlists",
        recentlyAdded = "Ajouts récents",
        builtInHint = "50 derniers • Auto",
        createPlaylist = "Créer",
        editPlaylist = "Modifier la playlist",
        newPlaylist = "Nouvelle playlist",
        playlistName = "Nom de la playlist",
        tracksCount = { n -> "$n titres" },
        missingCount = { n -> "$n manquants" },
        emptyPlaylists = "Aucune playlist personnalisée",
        emptyPlaylistTracks = "Aucun titre dans cette playlist",
        pickCover = "Pochette",
        clearCover = "Effacer",
        searchTracks = "Rechercher des titres...",
        noMatchingTracks = "Aucun résultat",
        save = "Enregistrer",
        cancel = "Annuler",
        delete = "Supprimer",
        deleteConfirmTitle = "Supprimer la playlist ?",
        deleteConfirmBody = { name -> "Supprimer « $name » ? Les titres restent dans la bibliothèque." },
        edit = "Modifier",
        moveUp = "Monter",
        moveDown = "Descendre",
        back = "Retour",
        close = "Fermer"
    )
    AppLanguage.DE -> PlaylistStrings(
        playlists = "Playlists",
        recentlyAdded = "Zuletzt hinzugefügt",
        builtInHint = "Letzte 50 • Auto",
        createPlaylist = "Neu",
        editPlaylist = "Playlist bearbeiten",
        newPlaylist = "Neue Playlist",
        playlistName = "Name der Playlist",
        tracksCount = { n -> "$n Titel" },
        missingCount = { n -> "$n fehlen" },
        emptyPlaylists = "Noch keine eigenen Playlists",
        emptyPlaylistTracks = "Keine Titel in dieser Playlist",
        pickCover = "Cover",
        clearCover = "Entfernen",
        searchTracks = "Titel suchen...",
        noMatchingTracks = "Keine Treffer",
        save = "Speichern",
        cancel = "Abbrechen",
        delete = "Löschen",
        deleteConfirmTitle = "Playlist löschen?",
        deleteConfirmBody = { name -> "\"$name\" löschen? Die Titel bleiben in der Mediathek." },
        edit = "Bearbeiten",
        moveUp = "Nach oben",
        moveDown = "Nach unten",
        back = "Zurück",
        close = "Schließen"
    )
}

private enum class PlaylistDialogMode {
    LIST,
    DETAIL,
    EDIT
}

@Composable
fun PlaylistsDialog(
    allTracks: List<Track>,
    playbackState: PlaybackState,
    onPlayTrack: (Track, List<Track>) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val language = LocalLanguage.current
    val str = remember(language) { playlistStringsFor(language) }
    val storage = remember(context) { PlaylistStorage(context.applicationContext) }

    var playlists by remember { mutableStateOf(storage.load()) }
    var mode by remember { mutableStateOf(PlaylistDialogMode.LIST) }
    var selectedPlaylistId by remember { mutableStateOf<String?>(null) }
    var editingPlaylistId by remember { mutableStateOf<String?>(null) }
    var editName by remember { mutableStateOf("") }
    var editCoverUri by remember { mutableStateOf<String?>(null) }
    var editTrackIds by remember { mutableStateOf<List<String>>(emptyList()) }
    var trackSearchQuery by remember { mutableStateOf("") }
    var playlistPendingDelete by remember { mutableStateOf<Playlist?>(null) }

    val recentlyAddedTracks = remember(allTracks) { PlaylistLogic.recentlyAdded(allTracks) }

    fun persist(next: List<Playlist>) {
        playlists = next
        storage.save(next)
    }

    fun openCreate() {
        editingPlaylistId = null
        editName = ""
        editCoverUri = null
        editTrackIds = emptyList()
        trackSearchQuery = ""
        mode = PlaylistDialogMode.EDIT
    }

    fun openEdit(playlist: Playlist) {
        editingPlaylistId = playlist.id
        editName = playlist.name
        editCoverUri = playlist.coverUri
        editTrackIds = playlist.trackIds
        trackSearchQuery = ""
        mode = PlaylistDialogMode.EDIT
    }

    val coverPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            }
            editCoverUri = uri.toString()
        }
    }

    val selectedCustomPlaylist = remember(playlists, selectedPlaylistId) {
        playlists.firstOrNull { it.id == selectedPlaylistId }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .heightIn(min = 260.dp, max = 640.dp)
                .clip(RoundedCornerShape(24.dp))
                .background(PulseBackground)
                .border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(24.dp))
                .padding(16.dp)
        ) {
            when (mode) {
                PlaylistDialogMode.LIST -> {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = str.playlists,
                                color = PulseTextPrimary,
                                fontSize = 19.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Button(
                                    onClick = ::openCreate,
                                    shape = RoundedCornerShape(12.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = PulseAccent)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Add,
                                        contentDescription = null,
                                        tint = Color.White,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(
                                        text = str.createPlaylist,
                                        color = Color.White,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                                IconButton(onClick = onDismiss) {
                                    Icon(
                                        imageVector = Icons.Rounded.Close,
                                        contentDescription = str.close,
                                        tint = PulseTextSecondary
                                    )
                                }
                            }
                        }

                        LazyColumn(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f, fill = false),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            item(key = RECENTLY_ADDED_PLAYLIST_ID) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(16.dp))
                                        .background(PulseSurfaceElevated)
                                        .border(1.dp, PulseCyan.copy(alpha = 0.25f), RoundedCornerShape(16.dp))
                                        .clickable {
                                            selectedPlaylistId = RECENTLY_ADDED_PLAYLIST_ID
                                            mode = PlaylistDialogMode.DETAIL
                                        }
                                        .padding(10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(46.dp)
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(
                                                Brush.linearGradient(listOf(PulseCyan, PulseAccent))
                                            ),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Schedule,
                                            contentDescription = null,
                                            tint = Color.White,
                                            modifier = Modifier.size(22.dp)
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = str.recentlyAdded,
                                            color = PulseTextPrimary,
                                            fontSize = 14.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "${str.tracksCount(recentlyAddedTracks.size)} • ${str.builtInHint}",
                                            color = PulseTextSecondary,
                                            fontSize = 12.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }

                            if (playlists.isEmpty()) {
                                item(key = "empty_playlists") {
                                    Text(
                                        text = str.emptyPlaylists,
                                        color = PulseTextSecondary,
                                        fontSize = 13.sp,
                                        modifier = Modifier.padding(vertical = 20.dp, horizontal = 6.dp)
                                    )
                                }
                            } else {
                                itemsIndexed(playlists, key = { _, p -> p.id }) { index, playlist ->
                                    val resolved = remember(playlist.trackIds, allTracks) {
                                        PlaylistLogic.resolveTracks(playlist, allTracks)
                                    }
                                    val missing = remember(playlist.trackIds, allTracks) {
                                        PlaylistLogic.missingTrackCount(playlist, allTracks)
                                    }
                                    val fallbackArtwork = resolved.firstOrNull()?.artworkPath
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(16.dp))
                                            .background(PulseSurface)
                                            .border(1.dp, Color.White.copy(alpha = 0.06f), RoundedCornerShape(16.dp))
                                            .clickable {
                                                selectedPlaylistId = playlist.id
                                                mode = PlaylistDialogMode.DETAIL
                                            }
                                            .padding(8.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        PlaylistCover(
                                            coverUri = playlist.coverUri,
                                            fallbackArtworkPath = fallbackArtwork,
                                            size = 46.dp
                                        )
                                        Spacer(modifier = Modifier.width(10.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = playlist.name,
                                                color = PulseTextPrimary,
                                                fontSize = 14.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            val subtitle = if (missing > 0) {
                                                "${str.tracksCount(resolved.size)} • ${str.missingCount(missing)}"
                                            } else {
                                                str.tracksCount(resolved.size)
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
                                            onClick = { persist(PlaylistLogic.movePlaylist(playlists, playlist.id, -1)) },
                                            enabled = index > 0,
                                            modifier = Modifier.size(34.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.ArrowUpward,
                                                contentDescription = str.moveUp,
                                                tint = if (index > 0) PulseTextSecondary else PulseTextSecondary.copy(alpha = 0.25f),
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                        IconButton(
                                            onClick = { persist(PlaylistLogic.movePlaylist(playlists, playlist.id, 1)) },
                                            enabled = index < playlists.lastIndex,
                                            modifier = Modifier.size(34.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.ArrowDownward,
                                                contentDescription = str.moveDown,
                                                tint = if (index < playlists.lastIndex) PulseTextSecondary else PulseTextSecondary.copy(alpha = 0.25f),
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                PlaylistDialogMode.DETAIL -> {
                    val isRecentlyAdded = selectedPlaylistId == RECENTLY_ADDED_PLAYLIST_ID
                    val custom = if (isRecentlyAdded) null else selectedCustomPlaylist
                    val resolvedTracks = remember(isRecentlyAdded, custom, allTracks, recentlyAddedTracks) {
                        if (isRecentlyAdded) recentlyAddedTracks
                        else custom?.let { PlaylistLogic.resolveTracks(it, allTracks) }.orEmpty()
                    }
                    val missingCount = remember(isRecentlyAdded, custom, allTracks) {
                        if (isRecentlyAdded || custom == null) 0
                        else PlaylistLogic.missingTrackCount(custom, allTracks)
                    }
                    val title = if (isRecentlyAdded) str.recentlyAdded else custom?.name.orEmpty()

                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            IconButton(onClick = { mode = PlaylistDialogMode.LIST }) {
                                Icon(
                                    imageVector = Icons.Rounded.ArrowBack,
                                    contentDescription = str.back,
                                    tint = PulseTextPrimary
                                )
                            }
                            PlaylistCover(
                                coverUri = if (isRecentlyAdded) null else custom?.coverUri,
                                fallbackArtworkPath = resolvedTracks.firstOrNull()?.artworkPath,
                                size = 40.dp
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = title,
                                    color = PulseTextPrimary,
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                val subtitle = if (missingCount > 0) {
                                    "${str.tracksCount(resolvedTracks.size)} • ${str.missingCount(missingCount)}"
                                } else {
                                    str.tracksCount(resolvedTracks.size)
                                }
                                Text(
                                    text = subtitle,
                                    color = PulseTextSecondary,
                                    fontSize = 12.sp
                                )
                            }
                            if (custom != null) {
                                IconButton(onClick = { openEdit(custom) }) {
                                    Icon(
                                        imageVector = Icons.Rounded.Edit,
                                        contentDescription = str.edit,
                                        tint = PulseTextPrimary
                                    )
                                }
                                IconButton(onClick = { playlistPendingDelete = custom }) {
                                    Icon(
                                        imageVector = Icons.Rounded.DeleteOutline,
                                        contentDescription = str.delete,
                                        tint = PulsePink
                                    )
                                }
                            }
                            IconButton(onClick = onDismiss) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = str.close,
                                    tint = PulseTextSecondary
                                )
                            }
                        }

                        if (resolvedTracks.isEmpty()) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 28.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Text(
                                    text = str.emptyPlaylistTracks,
                                    color = PulseTextSecondary,
                                    fontSize = 13.sp
                                )
                                if (custom != null) {
                                    OutlinedButton(
                                        onClick = { openEdit(custom) },
                                        shape = RoundedCornerShape(12.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Edit,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(str.edit)
                                    }
                                }
                            }
                        } else {
                            LazyColumn(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .weight(1f, fill = false),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                items(resolvedTracks, key = { it.id }) { track ->
                                    val isCurrent = playbackState.currentTrackId == track.id
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(14.dp))
                                            .background(
                                                if (isCurrent) PulseAccent.copy(alpha = 0.16f)
                                                else PulseSurface
                                            )
                                            .clickable { onPlayTrack(track, resolvedTracks) }
                                            .padding(8.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        TrackArtwork(
                                            artworkPath = track.artworkPath,
                                            modifier = Modifier.size(40.dp),
                                            cornerRadius = 10.dp,
                                            isPlayingOverlay = isCurrent && playbackState.isPlaying
                                        )
                                        Spacer(modifier = Modifier.width(10.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = track.title,
                                                color = PulseTextPrimary,
                                                fontSize = 13.sp,
                                                fontWeight = FontWeight.Medium,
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
                                        Icon(
                                            imageVector = Icons.Rounded.PlayArrow,
                                            contentDescription = null,
                                            tint = if (isCurrent) PulseAccent else PulseTextSecondary,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                PlaylistDialogMode.EDIT -> {
                    val isNew = editingPlaylistId == null
                    val selectableTracks = remember(allTracks, trackSearchQuery) {
                        PlaylistLogic.filterSelectableTracks(allTracks, trackSearchQuery)
                    }
                    val selectedIdSet = remember(editTrackIds) { editTrackIds.toSet() }

                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                IconButton(
                                    onClick = {
                                        mode = if (isNew) PlaylistDialogMode.LIST else PlaylistDialogMode.DETAIL
                                    }
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.ArrowBack,
                                        contentDescription = str.back,
                                        tint = PulseTextPrimary
                                    )
                                }
                                Text(
                                    text = if (isNew) str.newPlaylist else str.editPlaylist,
                                    color = PulseTextPrimary,
                                    fontSize = 17.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            IconButton(onClick = onDismiss) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = str.close,
                                    tint = PulseTextSecondary
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            PlaylistCover(
                                coverUri = editCoverUri,
                                fallbackArtworkPath = null,
                                size = 54.dp
                            )
                            OutlinedButton(
                                onClick = { coverPickerLauncher.launch(arrayOf("image/*")) },
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Image,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(str.pickCover, fontSize = 12.sp)
                            }
                            if (!editCoverUri.isNullOrBlank()) {
                                TextButton(onClick = { editCoverUri = null }) {
                                    Text(str.clearCover, color = PulsePink, fontSize = 12.sp)
                                }
                            }
                        }

                        OutlinedTextField(
                            value = editName,
                            onValueChange = { editName = it },
                            label = { Text(str.playlistName) },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = PulseAccent,
                                unfocusedBorderColor = Color.White.copy(alpha = 0.12f),
                                focusedContainerColor = PulseSurface,
                                unfocusedContainerColor = PulseSurface,
                                focusedTextColor = PulseTextPrimary,
                                unfocusedTextColor = PulseTextPrimary
                            ),
                            modifier = Modifier.fillMaxWidth()
                        )

                        OutlinedTextField(
                            value = trackSearchQuery,
                            onValueChange = { trackSearchQuery = it },
                            placeholder = { Text(str.searchTracks, color = PulseTextSecondary, fontSize = 13.sp) },
                            leadingIcon = {
                                Icon(Icons.Rounded.Search, contentDescription = null, tint = PulseTextSecondary)
                            },
                            trailingIcon = {
                                if (trackSearchQuery.isNotEmpty()) {
                                    IconButton(onClick = { trackSearchQuery = "" }) {
                                        Icon(Icons.Rounded.Close, contentDescription = null, tint = PulseTextSecondary)
                                    }
                                }
                            },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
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

                        if (selectableTracks.isEmpty()) {
                            Text(
                                text = str.noMatchingTracks,
                                color = PulseTextSecondary,
                                fontSize = 13.sp,
                                modifier = Modifier.padding(vertical = 12.dp, horizontal = 4.dp)
                            )
                        } else {
                            LazyColumn(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .weight(1f, fill = false),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                items(selectableTracks, key = { it.id }) { track ->
                                    val checked = track.id in selectedIdSet
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(
                                                if (checked) PulseAccent.copy(alpha = 0.14f)
                                                else PulseSurface
                                            )
                                            .clickable {
                                                editTrackIds = if (checked) {
                                                    editTrackIds.filterNot { it == track.id }
                                                } else {
                                                    (editTrackIds + track.id).distinct()
                                                }
                                            }
                                            .padding(horizontal = 6.dp, vertical = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Checkbox(
                                            checked = checked,
                                            onCheckedChange = { nowChecked ->
                                                editTrackIds = if (nowChecked) {
                                                    (editTrackIds + track.id).distinct()
                                                } else {
                                                    editTrackIds.filterNot { it == track.id }
                                                }
                                            },
                                            colors = CheckboxDefaults.colors(
                                                checkedColor = PulseAccent,
                                                uncheckedColor = PulseTextSecondary
                                            )
                                        )
                                        TrackArtwork(
                                            artworkPath = track.artworkPath,
                                            modifier = Modifier.size(34.dp),
                                            cornerRadius = 8.dp
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = track.title,
                                                color = PulseTextPrimary,
                                                fontSize = 13.sp,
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
                                    }
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            TextButton(
                                onClick = {
                                    mode = if (isNew) PlaylistDialogMode.LIST else PlaylistDialogMode.DETAIL
                                }
                            ) {
                                Text(str.cancel, color = PulseTextSecondary)
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            Button(
                                onClick = {
                                    val trimmed = editName.trim()
                                    if (trimmed.isNotEmpty()) {
                                        val currentId = editingPlaylistId
                                        if (currentId == null) {
                                            val newId = UUID.randomUUID().toString()
                                            persist(
                                                PlaylistLogic.create(
                                                    playlists = playlists,
                                                    name = trimmed,
                                                    id = newId,
                                                    trackIds = editTrackIds,
                                                    coverUri = editCoverUri
                                                )
                                            )
                                            selectedPlaylistId = newId
                                        } else {
                                            var updated = PlaylistLogic.rename(playlists, currentId, trimmed)
                                            updated = PlaylistLogic.setCover(updated, currentId, editCoverUri)
                                            updated = PlaylistLogic.setTracks(updated, currentId, editTrackIds)
                                            persist(updated)
                                            selectedPlaylistId = currentId
                                        }
                                        mode = PlaylistDialogMode.DETAIL
                                    }
                                },
                                enabled = editName.trim().isNotEmpty(),
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = PulseAccent)
                            ) {
                                Text(str.save, color = Color.White, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }
            }
        }
    }

    playlistPendingDelete?.let { target ->
        AlertDialog(
            onDismissRequest = { playlistPendingDelete = null },
            containerColor = PulseSurfaceElevated,
            title = {
                Text(str.deleteConfirmTitle, color = PulseTextPrimary, fontWeight = FontWeight.Bold)
            },
            text = {
                Text(str.deleteConfirmBody(target.name), color = PulseTextSecondary, fontSize = 13.sp)
            },
            confirmButton = {
                Button(
                    onClick = {
                        persist(PlaylistLogic.delete(playlists, target.id))
                        if (selectedPlaylistId == target.id) {
                            selectedPlaylistId = null
                            mode = PlaylistDialogMode.LIST
                        }
                        playlistPendingDelete = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = PulsePink)
                ) {
                    Text(str.delete, color = Color.White)
                }
            },
            dismissButton = {
                TextButton(onClick = { playlistPendingDelete = null }) {
                    Text(str.cancel, color = PulseTextSecondary)
                }
            }
        )
    }
}

@Composable
private fun PlaylistCover(
    coverUri: String?,
    fallbackArtworkPath: String?,
    size: Dp
) {
    Box(
        modifier = Modifier
            .size(size)
            .clip(RoundedCornerShape(12.dp))
            .background(
                Brush.linearGradient(
                    colors = listOf(Color(0xFF2B134F), Color(0xFF15192B))
                )
            ),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = Icons.Rounded.QueueMusic,
            contentDescription = null,
            tint = Color.White.copy(alpha = 0.45f),
            modifier = Modifier.size(size * 0.48f)
        )
        val model: Any? = when {
            !coverUri.isNullOrBlank() -> {
                if (coverUri.startsWith("content://") || coverUri.startsWith("http")) {
                    Uri.parse(coverUri)
                } else {
                    File(coverUri)
                }
            }
            !fallbackArtworkPath.isNullOrBlank() -> {
                if (fallbackArtworkPath.startsWith("http")) fallbackArtworkPath else File(fallbackArtworkPath)
            }
            else -> null
        }
        if (model != null) {
            AsyncImage(
                model = model,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        }
    }
}
