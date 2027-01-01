package com.pulse.player.ui.screens

import android.content.ContentResolver
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.StartOffset
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pulse.player.data.Track
import com.pulse.player.lyrics.Lyrics
import com.pulse.player.lyrics.LyricsOverrideStore
import com.pulse.player.lyrics.LyricsStore
import com.pulse.player.player.PlaybackTuningMath
import com.pulse.player.ui.components.TrackArtwork
import com.pulse.player.ui.i18n.AppLanguage
import com.pulse.player.ui.i18n.CopyText
import com.pulse.player.ui.i18n.LocalLanguage
import com.pulse.player.ui.i18n.recognitionStrings
import com.pulse.player.ui.theme.PulseBackground
import com.pulse.player.ui.theme.PulseCyan
import com.pulse.player.ui.theme.PulseSurfaceElevated
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException

private class LrcTooLargeException : IllegalArgumentException("Lyrics override exceeds 1 MiB limit")

private data class LyricsUiStrings(
    val importLrc: String,
    val removeLocal: String,
    val removeTitle: String,
    val removeBody: String,
    val cancel: String,
    val karaoke: String,
    val localTag: String,
    val follow: String,
    val errTooLarge: String,
    val errInvalid: String,
    val errRead: String,
    val importing: String
)

private fun lyricsUiStrings(lang: AppLanguage): LyricsUiStrings = when (lang) {
    AppLanguage.EN -> LyricsUiStrings(
        importLrc = "Import LRC",
        removeLocal = "Remove local",
        removeTitle = "Remove local lyrics?",
        removeBody = "The imported LRC file for this track will be deleted.",
        cancel = "Cancel",
        karaoke = "Karaoke",
        localTag = "Local",
        follow = "Resume follow",
        errTooLarge = "File is larger than 1 MiB",
        errInvalid = "Invalid or untimed LRC file",
        errRead = "Couldn’t read file",
        importing = "Importing…"
    )
    AppLanguage.RU -> LyricsUiStrings(
        importLrc = "Импорт LRC",
        removeLocal = "Удалить локальный",
        removeTitle = "Удалить локальный текст?",
        removeBody = "Импортированный LRC-файл для этого трека будет удалён.",
        cancel = "Отмена",
        karaoke = "Караоке",
        localTag = "Локально",
        follow = "Следовать за текстом",
        errTooLarge = "Файл больше 1 МБ",
        errInvalid = "Неверный или несинхронизированный LRC",
        errRead = "Не удалось прочитать файл",
        importing = "Импорт…"
    )
    AppLanguage.DE -> LyricsUiStrings(
        importLrc = "LRC importieren",
        removeLocal = "Lokal entfernen",
        removeTitle = "Lokalen Songtext entfernen?",
        removeBody = "Die importierte LRC-Datei für diesen Titel wird gelöscht.",
        cancel = "Abbrechen",
        karaoke = "Karaoke",
        localTag = "Lokal",
        follow = "Folgen fortsetzen",
        errTooLarge = "Datei ist größer als 1 MiB",
        errInvalid = "Ungültige oder unsynchronisierte LRC-Datei",
        errRead = "Datei konnte nicht gelesen werden",
        importing = "Wird importiert…"
    )
    AppLanguage.ES -> LyricsUiStrings(
        importLrc = "Importar LRC",
        removeLocal = "Quitar local",
        removeTitle = "¿Quitar la letra local?",
        removeBody = "Se eliminará el archivo LRC importado para esta pista.",
        cancel = "Cancelar",
        karaoke = "Karaoke",
        localTag = "Local",
        follow = "Seguir letra",
        errTooLarge = "El archivo supera 1 MiB",
        errInvalid = "Archivo LRC inválido o sin tiempos",
        errRead = "No se pudo leer el archivo",
        importing = "Importando…"
    )
    AppLanguage.FR -> LyricsUiStrings(
        importLrc = "Importer LRC",
        removeLocal = "Supprimer local",
        removeTitle = "Supprimer les paroles locales ?",
        removeBody = "Le fichier LRC importé pour ce titre sera supprimé.",
        cancel = "Annuler",
        karaoke = "Karaoké",
        localTag = "Local",
        follow = "Reprendre le suivi",
        errTooLarge = "Le fichier dépasse 1 Mio",
        errInvalid = "Fichier LRC invalide ou sans minutage",
        errRead = "Lecture du fichier impossible",
        importing = "Importation…"
    )
}

private fun readUriBounded(resolver: ContentResolver, uri: Uri, maxBytes: Int): Result<ByteArray> = runCatching {
    resolver.openInputStream(uri)?.use { input ->
        val output = ByteArrayOutputStream()
        val buffer = ByteArray(8192)
        var total = 0
        while (true) {
            val read = input.read(buffer)
            if (read == -1) break
            total += read
            if (total > maxBytes) {
                throw LrcTooLargeException()
            }
            output.write(buffer, 0, read)
        }
        output.toByteArray()
    } ?: throw IOException("Unable to open input stream")
}

private fun mapImportError(error: Throwable, strings: LyricsUiStrings): String = when {
    error is LrcTooLargeException || error.message?.contains("1 MiB", ignoreCase = true) == true -> strings.errTooLarge
    error is IllegalArgumentException -> strings.errInvalid
    else -> strings.errRead
}

@Composable
internal fun LyricsPanel(
    track: Track,
    position: Long,
    duration: Long,
    onSeek: (Long) -> Unit,
    modifier: Modifier,
    playing: Boolean,
    lyricPosition: () -> Long,
    playbackSpeed: Float = 1f,
    nightMode: Boolean = false,
    reducedMotion: Boolean = false,
    accentColor: Color = PulseCyan
) {
    val context = LocalContext.current
    val cache = context.cacheDir
    val overrideDir = remember(context) { File(context.filesDir, "lyrics") }
    val lang = LocalLanguage.current
    val ui = remember(lang) { lyricsUiStrings(lang) }
    val isCompactWidth = LocalConfiguration.current.screenWidthDp < 380
    val scope = rememberCoroutineScope()

    var retry by remember { mutableIntStateOf(0) }
    var failed by remember { mutableStateOf(false) }
    var data by remember { mutableStateOf<Lyrics?>(null) }
    var hasLocalOverride by remember(track.id) { mutableStateOf(false) }
    var importBusy by remember(track.id) { mutableStateOf(false) }
    var importError by remember(track.id) { mutableStateOf<String?>(null) }
    var showRemoveConfirm by remember(track.id) { mutableStateOf(false) }
    var pendingImportTrackId by rememberSaveable { mutableStateOf<String?>(null) }
    var loadGeneration by remember { mutableIntStateOf(0) }
    val currentTrackId by rememberUpdatedState(track.id)

    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        val targetTrackId = pendingImportTrackId
        pendingImportTrackId = null
        if (uri == null || targetTrackId == null || targetTrackId != currentTrackId) {
            return@rememberLauncherForActivityResult
        }
        importBusy = true
        importError = null
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                readUriBounded(
                    resolver = context.contentResolver,
                    uri = uri,
                    maxBytes = LyricsOverrideStore.MAX_OVERRIDE_BYTES
                ).fold(
                    onSuccess = { bytes -> LyricsOverrideStore.saveBytes(overrideDir, targetTrackId, bytes) },
                    onFailure = { err -> Result.failure(err) }
                )
            }
            if (targetTrackId == currentTrackId) {
                importBusy = false
                result.fold(
                    onSuccess = { saved ->
                        loadGeneration++
                        data = saved
                        hasLocalOverride = true
                        failed = false
                        importError = null
                    },
                    onFailure = { err ->
                        importError = mapImportError(err, ui)
                    }
                )
            }
        }
    }

    LaunchedEffect(track.id, retry) {
        failed = false
        data = null
        val targetTrackId = track.id
        val generation = loadGeneration
        try {
            val local = withContext(Dispatchers.IO) {
                LyricsOverrideStore.load(overrideDir, targetTrackId)
            }
            if (generation != loadGeneration || targetTrackId != currentTrackId) return@LaunchedEffect
            if (local != null) {
                data = local
                hasLocalOverride = true
            } else {
                hasLocalOverride = false
                val loaded = LyricsStore.load(cache, track.title, track.artist, duration)
                if (generation != loadGeneration || targetTrackId != currentTrackId) return@LaunchedEffect
                data = loaded
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            if (generation == loadGeneration && targetTrackId == currentTrackId) {
                failed = true
            }
        }
    }

    val lyrics = data
    val hasTimedWords = remember(lyrics) {
        lyrics?.timed == true && lyrics.lines.any { it.words.isNotEmpty() }
    }

    if (showRemoveConfirm) {
        AlertDialog(
            onDismissRequest = { showRemoveConfirm = false },
            containerColor = PulseSurfaceElevated,
            titleContentColor = Color.White,
            textContentColor = Color.White.copy(alpha = 0.85f),
            title = { Text(ui.removeTitle, fontWeight = FontWeight.Bold) },
            text = { Text(ui.removeBody) },
            confirmButton = {
                TextButton(
                    onClick = {
                        val targetTrackId = track.id
                        showRemoveConfirm = false
                        importError = null
                        scope.launch {
                            withContext(Dispatchers.IO) {
                                LyricsOverrideStore.remove(overrideDir, targetTrackId)
                            }
                            if (targetTrackId == currentTrackId) {
                                hasLocalOverride = false
                                retry++
                            }
                        }
                    }
                ) {
                    Text(CopyText.Delete.text(lang), color = Color(0xFFF87171), fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showRemoveConfirm = false }) {
                    Text(ui.cancel, color = Color.White)
                }
            }
        )
    }

    Column(modifier) {
        if (!nightMode) {
            // Header
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = if (isCompactWidth) 6.dp else 10.dp, bottom = 6.dp)
            ) {
                TrackArtwork(track.artworkPath, Modifier.size(if (isCompactWidth) 44.dp else 50.dp), 10.dp)
                Column(
                    Modifier
                        .padding(start = if (isCompactWidth) 10.dp else 14.dp)
                        .weight(1f)
                ) {
                    Text(
                        text = track.title,
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        fontSize = if (isCompactWidth) 16.sp else 18.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = track.artist,
                            color = Color.White.copy(alpha = 0.75f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            fontSize = if (isCompactWidth) 12.sp else 13.sp,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        if (hasTimedWords) {
                            StatusChip(label = ui.karaoke, tint = accentColor)
                        }
                        if (hasLocalOverride) {
                            StatusChip(label = ui.localTag, tint = Color.White.copy(alpha = 0.9f))
                        }
                    }
                }
            }

            // Always-visible LRC import / remove bar (available even on empty or error)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(50),
                    color = Color.White.copy(alpha = 0.12f),
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .clickable(enabled = !importBusy) {
                            pendingImportTrackId = track.id
                            importError = null
                            importLauncher.launch(arrayOf("*/*"))
                        }
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = if (isCompactWidth) 10.dp else 12.dp, vertical = 6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.UploadFile,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = if (importBusy) ui.importing else ui.importLrc,
                            color = Color.White,
                            fontSize = if (isCompactWidth) 11.sp else 12.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                if (hasLocalOverride) {
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = Color.White.copy(alpha = 0.08f),
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .clickable(enabled = !importBusy) { showRemoveConfirm = true }
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = if (isCompactWidth) 10.dp else 12.dp, vertical = 6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.DeleteOutline,
                                contentDescription = null,
                                tint = Color(0xFFFCA5A5),
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = ui.removeLocal,
                                color = Color(0xFFFCA5A5),
                                fontSize = if (isCompactWidth) 11.sp else 12.sp,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            importError?.let { msg ->
                Text(
                    text = msg,
                    color = Color(0xFFFCA5A5),
                    fontSize = 12.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(bottom = 6.dp)
                )
            }
        }

        if (lyrics == null || lyrics.lines.isEmpty()) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                if (lyrics == null && !failed) {
                    CircularProgressIndicator(color = Color.White)
                } else {
                    Text(
                        text = (if (failed) CopyText.LyricsError else CopyText.LyricsEmpty).text(lang),
                        color = Color.White,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.height(4.dp))
                    TextButton(onClick = { retry++ }) {
                        Text(recognitionStrings(lang).retry, color = Color.White)
                    }
                }
            }
        } else {
            val list = rememberLazyListState()
            val prefs = remember(context) { context.getSharedPreferences("lyric_timing", 0) }
            var advance by remember(track.id) { mutableIntStateOf(prefs.getInt(track.id, 0)) }
            if (lyrics.timed && !nightMode) {
                TimingControls(advance, isCompactWidth) { newValue ->
                    advance = newValue.coerceIn(-10000, 10000)
                    prefs.edit().putInt(track.id, advance).apply()
                }
            }

            var liveLine by remember(lyrics) { mutableIntStateOf(lyrics.highlighted(position, advance)) }
            var livePosition by remember(lyrics) { mutableLongStateOf(position) }
            val clock by rememberUpdatedState(lyricPosition)

            LaunchedEffect(lyrics, playing, advance, playbackSpeed, hasTimedWords) {
                if (playing && lyrics.timed) {
                    while (true) {
                        val ms = clock()
                        livePosition = ms
                        liveLine = lyrics.highlighted(ms, advance)
                        val delayMs = if (hasTimedWords) {
                            val safeSpeed = playbackSpeed.coerceAtLeast(0.25f)
                            (30L / safeSpeed).toLong().coerceIn(16L, 50L)
                        } else {
                            val next = lyrics.lines.getOrNull(liveLine + 1)?.time
                            PlaybackTuningMath.lyricDelayMs(next, ms, advance, playbackSpeed)
                        }
                        delay(delayMs)
                    }
                }
            }

            val effectivePosition = if (playing && lyrics.timed) livePosition else position
            val current = if (playing && lyrics.timed) liveLine else lyrics.highlighted(position, advance)
            val anchor = if (current < 0) 0 else current + 1

            var autoFollow by remember(lyrics) { mutableStateOf(true) }
            val isDragged by list.interactionSource.collectIsDraggedAsState()
            LaunchedEffect(isDragged) {
                if (isDragged && lyrics.timed) {
                    autoFollow = false
                }
            }

            LaunchedEffect(anchor, autoFollow, reducedMotion) {
                if (lyrics.timed && autoFollow && !reducedMotion) {
                    list.animateScrollToItem(anchor, -48)
                } else if (lyrics.timed && autoFollow && reducedMotion) {
                    list.scrollToItem(anchor, -48)
                }
            }

            val lineFontSize = when {
                nightMode && isCompactWidth -> 26.sp
                nightMode -> 30.sp
                isCompactWidth -> 23.sp
                else -> 27.sp
            }
            val lineHeightSp = when {
                nightMode && isCompactWidth -> 34.sp
                nightMode -> 40.sp
                isCompactWidth -> 30.sp
                else -> 35.sp
            }

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
                LazyColumn(
                    state = list,
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                        .drawWithContent {
                            drawContent()
                            drawRect(
                                Brush.verticalGradient(
                                    0f to Color.Transparent,
                                    0.08f to Color.Black,
                                    0.84f to Color.Black,
                                    1f to Color.Transparent
                                ),
                                blendMode = BlendMode.DstIn
                            )
                        },
                    contentPadding = PaddingValues(top = 24.dp, bottom = 120.dp)
                ) {
                    item {
                        if (lyrics.timed && current < 0) IntroDots(reducedMotion)
                    }
                    itemsIndexed(lyrics.lines) { index, line ->
                        val active = !lyrics.timed || index == current
                        val targetOpacity = if (active) 1f else if (index < current) 0.32f else 0.49f
                        val opacity = if (reducedMotion) {
                            targetOpacity
                        } else {
                            animateFloatAsState(
                                targetValue = targetOpacity,
                                animationSpec = tween(if (active) 60 else 140),
                                label = "line"
                            ).value
                        }
                        val scale = if (reducedMotion) {
                            1f
                        } else {
                            animateFloatAsState(
                                targetValue = if (active) 1f else 0.94f,
                                animationSpec = tween(120),
                                label = "emphasis"
                            ).value
                        }
                        if (line.text.isEmpty() && active) {
                            IntroDots(reducedMotion)
                        } else {
                            val baseColor = Color.White.copy(alpha = opacity)
                            val wordIndex = if (lyrics.timed && index == current && line.words.isNotEmpty()) {
                                lyrics.highlightedWord(index, effectivePosition, advance)
                            } else {
                                -1
                            }
                            val annotated = if (wordIndex in line.words.indices) {
                                val word = line.words[wordIndex]
                                if (word.start >= 0 && word.end <= line.text.length && word.start < word.end) {
                                    buildAnnotatedString {
                                        append(line.text)
                                        addStyle(
                                            style = SpanStyle(color = accentColor),
                                            start = word.start,
                                            end = word.end
                                        )
                                    }
                                } else {
                                    null
                                }
                            } else {
                                null
                            }

                            val textModifier = Modifier
                                .fillMaxWidth()
                                .graphicsLayer {
                                    transformOrigin = TransformOrigin(0f, 0.5f)
                                    scaleX = scale
                                    scaleY = scale
                                }
                                .clickable(enabled = lyrics.timed) {
                                    onSeek(lyrics.seekTime(index, advance))
                                }
                                .padding(vertical = if (nightMode) 9.dp else 7.dp)

                            if (annotated != null) {
                                Text(
                                    text = annotated,
                                    fontSize = lineFontSize,
                                    lineHeight = lineHeightSp,
                                    fontWeight = FontWeight.Bold,
                                    color = baseColor,
                                    modifier = textModifier
                                )
                            } else {
                                Text(
                                    text = AnnotatedString(line.text),
                                    fontSize = lineFontSize,
                                    lineHeight = lineHeightSp,
                                    fontWeight = FontWeight.Bold,
                                    color = baseColor,
                                    modifier = textModifier
                                )
                            }
                        }
                    }
                }

                if (lyrics.timed && !autoFollow) {
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = if (nightMode) Color(0xFF141414) else PulseSurfaceElevated.copy(alpha = 0.94f),
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(bottom = 12.dp)
                            .border(1.dp, accentColor.copy(alpha = 0.6f), RoundedCornerShape(50))
                            .clip(RoundedCornerShape(50))
                            .clickable {
                                autoFollow = true
                                scope.launch {
                                    if (reducedMotion) {
                                        list.scrollToItem(anchor, -48)
                                    } else {
                                        list.animateScrollToItem(anchor, -48)
                                    }
                                }
                            }
                    ) {
                        Text(
                            text = ui.follow,
                            color = accentColor,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun StatusChip(label: String, tint: Color) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(tint.copy(alpha = 0.16f))
            .border(1.dp, tint.copy(alpha = 0.45f), RoundedCornerShape(50))
            .padding(horizontal = 7.dp, vertical = 1.dp)
    ) {
        Text(
            text = label,
            color = tint,
            fontSize = 10.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun IntroDots(reducedMotion: Boolean = false) {
    if (reducedMotion) {
        Row(Modifier.padding(vertical = 15.dp), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
            repeat(3) {
                Box(
                    Modifier
                        .size(10.dp)
                        .alpha(0.55f)
                        .background(Color.White, CircleShape)
                )
            }
        }
        return
    }
    val pulse = rememberInfiniteTransition(label = "intro")
    Row(Modifier.padding(vertical = 15.dp), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
        repeat(3) { i ->
            val alpha by pulse.animateFloat(
                initialValue = 0.3f,
                targetValue = 1f,
                animationSpec = infiniteRepeatable(tween(520), RepeatMode.Reverse, StartOffset(i * 160)),
                label = "dot"
            )
            Box(
                Modifier
                    .size(10.dp)
                    .alpha(alpha)
                    .background(Color.White, CircleShape)
            )
        }
    }
}

@Composable
private fun TimingControls(advance: Int, isCompactWidth: Boolean, change: (Int) -> Unit) {
    val lang = LocalLanguage.current
    Row(
        Modifier
            .fillMaxWidth()
            .background(Color.White.copy(alpha = 0.08f), CircleShape),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceEvenly
    ) {
        TextButton(
            onClick = { change(advance + 100) },
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(horizontal = if (isCompactWidth) 4.dp else 8.dp, vertical = 4.dp)
        ) {
            Text(
                text = CopyText.Earlier.text(lang),
                color = Color.White,
                fontSize = if (isCompactWidth) 12.sp else 13.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Column(
            Modifier
                .clickable { change(0) }
                .padding(horizontal = 6.dp, vertical = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            val unit = if (lang == AppLanguage.RU) "мс" else "ms"
            Text(
                text = (if (advance > 0) "+" else "") + "$advance $unit",
                color = Color.White,
                fontSize = if (isCompactWidth) 13.sp else 14.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1
            )
            Text(
                text = CopyText.ResetTiming.text(lang),
                color = Color.White.copy(alpha = 0.75f),
                fontSize = 10.sp,
                maxLines = 1
            )
        }
        TextButton(
            onClick = { change(advance - 100) },
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(horizontal = if (isCompactWidth) 4.dp else 8.dp, vertical = 4.dp)
        ) {
            Text(
                text = CopyText.Later.text(lang),
                color = Color.White,
                fontSize = if (isCompactWidth) 12.sp else 13.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
