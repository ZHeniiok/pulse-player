package com.pulse.player.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.pulse.player.data.Track
import com.pulse.player.stats.ArtistStatTotal
import com.pulse.player.stats.ListeningStatsSummary
import com.pulse.player.stats.PulseListeningStats
import com.pulse.player.stats.StatsChartBucket
import com.pulse.player.stats.StatsDisplay
import com.pulse.player.stats.StatsRange
import com.pulse.player.stats.TrackLibraryMeta
import com.pulse.player.stats.TrackStatTotal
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
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

private const val STATS_TOP_LIMIT = 10
private const val STATS_MAX_CHART_BUCKETS = 12

internal data class StatsStrings(
    val title: String,
    val openButton: String,
    val close: String,
    val clearAll: String,
    val range7: String,
    val range30: String,
    val range365: String,
    val totalTime: String,
    val favoritesTime: String,
    val dailyActivity: String,
    val topTracks: String,
    val topArtists: String,
    val topFavorites: String,
    val loading: String,
    val emptyTitle: String,
    val emptySubtitle: String,
    val noFavoriteStats: String,
    val loadError: String,
    val clearError: String,
    val retry: String,
    val confirmClearTitle: String,
    val confirmClearBody: String,
    val cancel: String,
    val confirmClearAction: String,
    val unknownArtist: String,
    val peak: String
)

internal fun statsStringsFor(language: AppLanguage): StatsStrings = when (language) {
    AppLanguage.EN -> StatsStrings(
        title = "Listening stats",
        openButton = "Open listening statistics",
        close = "Close statistics",
        clearAll = "Clear all statistics",
        range7 = "7 days",
        range30 = "30 days",
        range365 = "365 days",
        totalTime = "Total time",
        favoritesTime = "Favorites time",
        dailyActivity = "Daily activity",
        topTracks = "Top 10 tracks",
        topArtists = "Top 10 artists",
        topFavorites = "Top 10 favorites",
        loading = "Loading statistics…",
        emptyTitle = "No listening data yet",
        emptySubtitle = "Play tracks to see your listening time, daily chart, and top lists.",
        noFavoriteStats = "No listening time for favorite tracks in this period.",
        loadError = "Couldn’t load statistics.",
        clearError = "Couldn’t clear statistics.",
        retry = "Retry",
        confirmClearTitle = "Clear all statistics?",
        confirmClearBody = "This deletes all listening statistics only. Your tracks, playlists, and favorites stay untouched.",
        cancel = "Cancel",
        confirmClearAction = "Clear all",
        unknownArtist = "Unknown artist",
        peak = "Peak"
    )
    AppLanguage.RU -> StatsStrings(
        title = "Статистика",
        openButton = "Открыть статистику прослушиваний",
        close = "Закрыть статистику",
        clearAll = "Очистить всю статистику",
        range7 = "7 дней",
        range30 = "30 дней",
        range365 = "365 дней",
        totalTime = "Всего",
        favoritesTime = "Избранное",
        dailyActivity = "По дням",
        topTracks = "Топ-10 треков",
        topArtists = "Топ-10 артистов",
        topFavorites = "Топ-10 избранного",
        loading = "Загрузка статистики…",
        emptyTitle = "Данных пока нет",
        emptySubtitle = "Включай треки, чтобы увидеть время прослушивания, график и топы.",
        noFavoriteStats = "Нет прослушиваний избранных треков за этот период.",
        loadError = "Не удалось загрузить статистику.",
        clearError = "Не удалось очистить статистику.",
        retry = "Повторить",
        confirmClearTitle = "Очистить всю статистику?",
        confirmClearBody = "Будет удалена только статистика прослушиваний. Треки, плейлисты и избранное останутся на месте.",
        cancel = "Отмена",
        confirmClearAction = "Очистить",
        unknownArtist = "Неизвестный исполнитель",
        peak = "Пик"
    )
    AppLanguage.ES -> StatsStrings(
        title = "Estadísticas",
        openButton = "Abrir estadísticas de escucha",
        close = "Cerrar estadísticas",
        clearAll = "Borrar todas las estadísticas",
        range7 = "7 días",
        range30 = "30 días",
        range365 = "365 días",
        totalTime = "Tiempo total",
        favoritesTime = "Favoritos",
        dailyActivity = "Actividad diaria",
        topTracks = "Top 10 canciones",
        topArtists = "Top 10 artistas",
        topFavorites = "Top 10 favoritos",
        loading = "Cargando estadísticas…",
        emptyTitle = "Sin datos todavía",
        emptySubtitle = "Reproduce canciones para ver tu tiempo, el gráfico diario y los tops.",
        noFavoriteStats = "Sin escucha de favoritos en este periodo.",
        loadError = "No se pudieron cargar las estadísticas.",
        clearError = "No se pudieron borrar las estadísticas.",
        retry = "Reintentar",
        confirmClearTitle = "¿Borrar todas las estadísticas?",
        confirmClearBody = "Esto elimina solo las estadísticas de escucha. Tus canciones, listas y favoritos no se borran.",
        cancel = "Cancelar",
        confirmClearAction = "Borrar todo",
        unknownArtist = "Artista desconocido",
        peak = "Pico"
    )
    AppLanguage.DE -> StatsStrings(
        title = "Statistik",
        openButton = "Hörstatistik öffnen",
        close = "Statistik schließen",
        clearAll = "Alle Statistiken löschen",
        range7 = "7 Tage",
        range30 = "30 Tage",
        range365 = "365 Tage",
        totalTime = "Gesamtzeit",
        favoritesTime = "Favoriten",
        dailyActivity = "Tagesaktivität",
        topTracks = "Top 10 Titel",
        topArtists = "Top 10 Interpreten",
        topFavorites = "Top 10 Favoriten",
        loading = "Statistik wird geladen…",
        emptyTitle = "Noch keine Hördaten",
        emptySubtitle = "Spiele Titel ab, um Hörzeit, Diagramm und Top-Listen zu sehen.",
        noFavoriteStats = "Keine Hörzeit für Favoriten in diesem Zeitraum.",
        loadError = "Statistik konnte nicht geladen werden.",
        clearError = "Statistik konnte nicht gelöscht werden.",
        retry = "Erneut versuchen",
        confirmClearTitle = "Alle Statistiken löschen?",
        confirmClearBody = "Es werden nur alle Hörstatistiken gelöscht. Deine Titel, Playlists und Favoriten bleiben erhalten.",
        cancel = "Abbrechen",
        confirmClearAction = "Alles löschen",
        unknownArtist = "Unbekannter Interpret",
        peak = "Maximum"
    )
    AppLanguage.FR -> StatsStrings(
        title = "Statistiques",
        openButton = "Ouvrir les statistiques d’écoute",
        close = "Fermer les statistiques",
        clearAll = "Effacer toutes les statistiques",
        range7 = "7 jours",
        range30 = "30 jours",
        range365 = "365 jours",
        totalTime = "Temps total",
        favoritesTime = "Favoris",
        dailyActivity = "Activité par jour",
        topTracks = "Top 10 titres",
        topArtists = "Top 10 artistes",
        topFavorites = "Top 10 favoris",
        loading = "Chargement des statistiques…",
        emptyTitle = "Aucune donnée d’écoute",
        emptySubtitle = "Écoute des titres pour voir ton temps total, le graphique et les tops.",
        noFavoriteStats = "Aucune écoute de favoris sur cette période.",
        loadError = "Impossible de charger les statistiques.",
        clearError = "Impossible d’effacer les statistiques.",
        retry = "Réessayer",
        confirmClearTitle = "Effacer toutes les statistiques ?",
        confirmClearBody = "Seules les statistiques d’écoute seront supprimées. Tes titres, playlists et favoris restent intacts.",
        cancel = "Annuler",
        confirmClearAction = "Tout effacer",
        unknownArtist = "Artiste inconnu",
        peak = "Pic"
    )
}

internal fun statsButtonLabelFor(language: AppLanguage): String = statsStringsFor(language).openButton

@Composable
fun ListeningStatsDialog(
    allTracks: List<Track>,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val language = LocalLanguage.current
    val str = remember(language) { statsStringsFor(language) }

    var selectedRange by remember { mutableStateOf(StatsRange.LAST_7_DAYS) }
    var summary by remember { mutableStateOf<ListeningStatsSummary?>(null) }
    var isLoading by remember { mutableStateOf(true) }
    var isClearing by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var showClearConfirm by remember { mutableStateOf(false) }
    var reloadNonce by remember { mutableIntStateOf(0) }

    val latestRequestId = remember { AtomicInteger(0) }
    val isMounted = remember { AtomicBoolean(true) }

    DisposableEffect(Unit) {
        onDispose {
            isMounted.set(false)
            latestRequestId.incrementAndGet()
        }
    }

    val activeTracks = remember(allTracks) {
        allTracks.filter { it.deletedAt == 0L }
    }
    val libraryMetaById = remember(activeTracks) {
        activeTracks.associate { track ->
            track.id to TrackLibraryMeta(
                id = track.id,
                title = track.title,
                artist = track.artist
            )
        }
    }
    val favoriteTrackIds = remember(activeTracks) {
        activeTracks.asSequence()
            .filter { it.isFavorite }
            .map { it.id }
            .toSet()
    }

    LaunchedEffect(selectedRange, libraryMetaById, favoriteTrackIds, reloadNonce) {
        val requestId = latestRequestId.incrementAndGet()
        isLoading = true
        errorMessage = null

        PulseListeningStats.loadStatsAsync(
            context = context,
            range = selectedRange,
            libraryMetaById = libraryMetaById,
            favoriteTrackIds = favoriteTrackIds,
            topLimit = STATS_TOP_LIMIT
        ) { result ->
            if (!isMounted.get() || requestId != latestRequestId.get()) return@loadStatsAsync
            isLoading = false
            result.onSuccess { loaded ->
                summary = loaded
                errorMessage = null
            }.onFailure {
                errorMessage = str.loadError
            }
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnBackPress = true,
            dismissOnClickOutside = false,
            decorFitsSystemWindows = false
        )
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            Color(0xFF1A1033),
                            PulseBackground,
                            PulseBackground
                        )
                    )
                )
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Header
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 16.dp, end = 12.dp, top = 12.dp, bottom = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(RoundedCornerShape(11.dp))
                            .background(
                                Brush.linearGradient(
                                    listOf(PulseCyan.copy(alpha = 0.25f), PulseAccent.copy(alpha = 0.28f))
                                )
                            )
                            .border(
                                width = 0.8.dp,
                                color = PulseCyan.copy(alpha = 0.35f),
                                shape = RoundedCornerShape(11.dp)
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.BarChart,
                            contentDescription = null,
                            tint = PulseCyan,
                            modifier = Modifier.size(20.dp)
                        )
                    }

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = str.title,
                            color = PulseTextPrimary,
                            fontSize = 19.sp,
                            fontWeight = FontWeight.ExtraBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        val activeSummary = summary
                        if (activeSummary != null && activeSummary.range == selectedRange) {
                            Text(
                                text = "${StatsDisplay.formatDayLabel(activeSummary.startDayKey)} – ${StatsDisplay.formatDayLabel(activeSummary.endDayKey)}",
                                color = PulseTextSecondary,
                                fontSize = 11.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    IconButton(
                        onClick = { showClearConfirm = true },
                        enabled = !isClearing,
                        modifier = Modifier
                            .size(40.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color.White.copy(alpha = 0.06f))
                            .border(
                                width = 0.8.dp,
                                color = Color.White.copy(alpha = 0.09f),
                                shape = RoundedCornerShape(12.dp)
                            )
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteOutline,
                            contentDescription = str.clearAll,
                            tint = PulsePink,
                            modifier = Modifier.size(19.dp)
                        )
                    }

                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .size(40.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color.White.copy(alpha = 0.06f))
                            .border(
                                width = 0.8.dp,
                                color = Color.White.copy(alpha = 0.09f),
                                shape = RoundedCornerShape(12.dp)
                            )
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = str.close,
                            tint = PulseTextPrimary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }

                // Range tabs
                StatsRangeTabs(
                    selectedRange = selectedRange,
                    strings = str,
                    enabled = !isClearing,
                    onSelectRange = { range ->
                        if (range != selectedRange && !isClearing) {
                            selectedRange = range
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp)
                )

                if ((isLoading && summary != null) || isClearing) {
                    LinearProgressIndicator(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 4.dp)
                            .height(2.dp)
                            .clip(CircleShape),
                        color = PulseCyan,
                        trackColor = Color.White.copy(alpha = 0.08f)
                    )
                } else {
                    Spacer(modifier = Modifier.height(6.dp))
                }

                // Main body
                val currentSummary = summary
                when {
                    isLoading && currentSummary == null -> {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth(),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                CircularProgressIndicator(
                                    color = PulseCyan,
                                    strokeWidth = 2.5.dp,
                                    modifier = Modifier.size(30.dp)
                                )
                                Text(
                                    text = str.loading,
                                    color = PulseTextSecondary,
                                    fontSize = 13.sp
                                )
                            }
                        }
                    }

                    errorMessage != null && currentSummary == null -> {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                                .padding(20.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            StatsErrorCard(
                                message = errorMessage.orEmpty(),
                                retryLabel = str.retry,
                                onRetry = { reloadNonce++ }
                            )
                        }
                    }

                    currentSummary != null && currentSummary.totalListenedMs <= 0L -> {
                        LazyColumn(
                            modifier = Modifier.weight(1f),
                            contentPadding = PaddingValues(
                                start = 16.dp,
                                end = 16.dp,
                                top = 8.dp,
                                bottom = 24.dp
                            ),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            if (errorMessage != null) {
                                item {
                                    StatsErrorCard(
                                        message = errorMessage.orEmpty(),
                                        retryLabel = str.retry,
                                        onRetry = { reloadNonce++ }
                                    )
                                }
                            }
                            item {
                                StatsHeroRow(
                                    totalMs = 0L,
                                    favoriteMs = 0L,
                                    strings = str
                                )
                            }
                            item {
                                StatsEmptyCard(strings = str)
                            }
                        }
                    }

                    currentSummary != null -> {
                        val buckets = remember(currentSummary.dailyTotals) {
                            StatsDisplay.groupDailyTotals(
                                dailyTotals = currentSummary.dailyTotals,
                                maxBuckets = STATS_MAX_CHART_BUCKETS
                            )
                        }
                        LazyColumn(
                            modifier = Modifier.weight(1f),
                            contentPadding = PaddingValues(
                                start = 16.dp,
                                end = 16.dp,
                                top = 6.dp,
                                bottom = 24.dp
                            ),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            if (errorMessage != null) {
                                item {
                                    StatsErrorCard(
                                        message = errorMessage.orEmpty(),
                                        retryLabel = str.retry,
                                        onRetry = { reloadNonce++ }
                                    )
                                }
                            }

                            item {
                                StatsHeroRow(
                                    totalMs = currentSummary.totalListenedMs,
                                    favoriteMs = currentSummary.favoriteTotalListenedMs,
                                    strings = str
                                )
                            }

                            item {
                                StatsDailyChartCard(
                                    buckets = buckets,
                                    strings = str
                                )
                            }

                            item {
                                StatsTrackListCard(
                                    title = str.topTracks,
                                    icon = Icons.Rounded.MusicNote,
                                    accentColor = PulseCyan,
                                    items = currentSummary.topTracks.take(STATS_TOP_LIMIT),
                                    unknownArtist = str.unknownArtist,
                                    emptyText = null
                                )
                            }

                            item {
                                StatsArtistListCard(
                                    title = str.topArtists,
                                    items = currentSummary.topArtists.take(STATS_TOP_LIMIT),
                                    unknownArtist = str.unknownArtist
                                )
                            }

                            item {
                                StatsTrackListCard(
                                    title = str.topFavorites,
                                    icon = Icons.Rounded.Favorite,
                                    accentColor = PulsePink,
                                    items = currentSummary.favoriteTopTracks.take(STATS_TOP_LIMIT),
                                    unknownArtist = str.unknownArtist,
                                    emptyText = str.noFavoriteStats
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showClearConfirm) {
        ClearStatsConfirmDialog(
            strings = str,
            isClearing = isClearing,
            onConfirm = {
                showClearConfirm = false
                if (isClearing) return@ClearStatsConfirmDialog
                isClearing = true
                errorMessage = null
                val clearToken = latestRequestId.incrementAndGet()
                PulseListeningStats.clearStatsAsync(context) { result ->
                    if (!isMounted.get()) return@clearStatsAsync
                    isClearing = false
                    if (clearToken != latestRequestId.get()) return@clearStatsAsync
                    result.onSuccess {
                        summary = null
                        reloadNonce++
                    }.onFailure {
                        errorMessage = str.clearError
                    }
                }
            },
            onDismiss = { showClearConfirm = false }
        )
    }
}

@Composable
private fun StatsRangeTabs(
    selectedRange: StatsRange,
    strings: StatsStrings,
    enabled: Boolean,
    onSelectRange: (StatsRange) -> Unit,
    modifier: Modifier = Modifier
) {
    val options = remember(strings) {
        listOf(
            StatsRange.LAST_7_DAYS to strings.range7,
            StatsRange.LAST_30_DAYS to strings.range30,
            StatsRange.LAST_365_DAYS to strings.range365
        )
    }
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(PulseSurface)
            .border(0.8.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(14.dp))
            .padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        options.forEach { (range, label) ->
            val isSelected = range == selectedRange
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(36.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(
                        if (isSelected) {
                            Brush.horizontalGradient(
                                listOf(PulseCyan.copy(alpha = 0.28f), PulseAccent.copy(alpha = 0.34f))
                            )
                        } else {
                            Brush.horizontalGradient(listOf(Color.Transparent, Color.Transparent))
                        }
                    )
                    .border(
                        width = if (isSelected) 0.8.dp else 0.dp,
                        color = if (isSelected) PulseCyan.copy(alpha = 0.45f) else Color.Transparent,
                        shape = RoundedCornerShape(10.dp)
                    )
                    .semantics {
                        role = Role.Tab
                        selected = isSelected
                    }
                    .clickable(enabled = enabled) { onSelectRange(range) }
                    .padding(horizontal = 6.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = label,
                    color = if (isSelected) PulseTextPrimary else PulseTextSecondary,
                    fontSize = 12.sp,
                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun StatsHeroRow(
    totalMs: Long,
    favoriteMs: Long,
    strings: StatsStrings
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        StatsMetricCard(
            label = strings.totalTime,
            value = StatsDisplay.formatDurationWithSeconds(totalMs),
            accentColor = PulseCyan,
            modifier = Modifier.weight(1f)
        )
        StatsMetricCard(
            label = strings.favoritesTime,
            value = StatsDisplay.formatDurationWithSeconds(favoriteMs),
            accentColor = PulsePink,
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
private fun StatsMetricCard(
    label: String,
    value: String,
    accentColor: Color,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(18.dp))
            .background(
                Brush.linearGradient(
                    listOf(
                        accentColor.copy(alpha = 0.14f),
                        PulseSurface
                    )
                )
            )
            .border(
                width = 0.8.dp,
                color = accentColor.copy(alpha = 0.28f),
                shape = RoundedCornerShape(18.dp)
            )
            .padding(horizontal = 14.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(accentColor)
            )
            Text(
                text = label,
                color = PulseTextSecondary,
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Text(
            text = value,
            color = PulseTextPrimary,
            fontSize = 21.sp,
            fontWeight = FontWeight.ExtraBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun StatsDailyChartCard(
    buckets: List<StatsChartBucket>,
    strings: StatsStrings
) {
    val peakMs = remember(buckets) { buckets.maxOfOrNull { it.listenedMs } ?: 0L }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(PulseSurface)
            .border(0.8.dp, Color.White.copy(alpha = 0.07f), RoundedCornerShape(18.dp))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = strings.dailyActivity,
                color = PulseTextPrimary,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            if (peakMs > 0L) {
                Text(
                    text = "${strings.peak}: ${StatsDisplay.formatDurationWithSeconds(peakMs)}",
                    color = PulseCyan,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1
                )
            }
        }

        if (buckets.isNotEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(112.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(bottom = 1.dp),
                    verticalAlignment = Alignment.Bottom,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    buckets.forEach { bucket ->
                        val ratio = if (peakMs > 0L) {
                            (bucket.listenedMs.toFloat() / peakMs.toFloat()).coerceIn(0f, 1f)
                        } else {
                            0f
                        }
                        val barFraction = if (bucket.listenedMs > 0L) ratio.coerceAtLeast(0.08f) else 0.03f
                        val bucketDesc = "${StatsDisplay.formatDayLabel(bucket.startDayKey)}: ${StatsDisplay.formatDurationWithSeconds(bucket.listenedMs)}"
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .semantics { contentDescription = bucketDesc },
                            contentAlignment = Alignment.BottomCenter
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .fillMaxHeight(barFraction)
                                    .clip(RoundedCornerShape(topStart = 6.dp, topEnd = 6.dp, bottomStart = 2.dp, bottomEnd = 2.dp))
                                    .background(
                                        if (bucket.listenedMs > 0L) {
                                            Brush.verticalGradient(listOf(PulseCyan, PulseAccent))
                                        } else {
                                            Brush.verticalGradient(
                                                listOf(
                                                    Color.White.copy(alpha = 0.08f),
                                                    Color.White.copy(alpha = 0.05f)
                                                )
                                            )
                                        }
                                    )
                            )
                        }
                    }
                }
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .height(1.dp)
                        .background(Color.White.copy(alpha = 0.1f))
                )
            }

            // Sparse axis labels so 360dp stays readable with zero collisions
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                val firstLabel = StatsDisplay.formatDayLabel(buckets.first().startDayKey)
                val midLabel = if (buckets.size >= 3) {
                    StatsDisplay.formatDayLabel(buckets[buckets.size / 2].startDayKey)
                } else {
                    ""
                }
                val lastLabel = StatsDisplay.formatDayLabel(buckets.last().endDayKey)

                Text(
                    text = firstLabel,
                    color = PulseTextSecondary,
                    fontSize = 10.sp,
                    maxLines = 1
                )
                if (midLabel.isNotEmpty()) {
                    Text(
                        text = midLabel,
                        color = PulseTextSecondary,
                        fontSize = 10.sp,
                        maxLines = 1
                    )
                }
                Text(
                    text = lastLabel,
                    color = PulseTextSecondary,
                    fontSize = 10.sp,
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
private fun StatsTrackListCard(
    title: String,
    icon: ImageVector,
    accentColor: Color,
    items: List<TrackStatTotal>,
    unknownArtist: String,
    emptyText: String?
) {
    val maxMs = remember(items) { items.maxOfOrNull { it.listenedMs } ?: 0L }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(PulseSurface)
            .border(0.8.dp, Color.White.copy(alpha = 0.07f), RoundedCornerShape(18.dp))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        StatsSectionHeader(title = title, icon = icon, accentColor = accentColor)

        if (items.isEmpty()) {
            if (!emptyText.isNullOrBlank()) {
                Text(
                    text = emptyText,
                    color = PulseTextSecondary,
                    fontSize = 12.sp,
                    lineHeight = 18.sp
                )
            }
        } else {
            items.forEachIndexed { index, item ->
                val ratio = if (maxMs > 0L) (item.listenedMs.toFloat() / maxMs.toFloat()).coerceIn(0f, 1f) else 0f
                StatsRankedRow(
                    rank = index + 1,
                    primary = item.title.ifBlank { item.trackId },
                    secondary = item.artist.ifBlank { unknownArtist },
                    durationText = StatsDisplay.formatDurationWithSeconds(item.listenedMs),
                    progress = ratio,
                    accentColor = accentColor
                )
            }
        }
    }
}

@Composable
private fun StatsArtistListCard(
    title: String,
    items: List<ArtistStatTotal>,
    unknownArtist: String
) {
    val maxMs = remember(items) { items.maxOfOrNull { it.listenedMs } ?: 0L }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(PulseSurface)
            .border(0.8.dp, Color.White.copy(alpha = 0.07f), RoundedCornerShape(18.dp))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        StatsSectionHeader(
            title = title,
            icon = Icons.Rounded.Person,
            accentColor = PulseAccent
        )

        items.forEachIndexed { index, item ->
            val ratio = if (maxMs > 0L) (item.listenedMs.toFloat() / maxMs.toFloat()).coerceIn(0f, 1f) else 0f
            StatsRankedRow(
                rank = index + 1,
                primary = item.artist.ifBlank { unknownArtist },
                secondary = null,
                durationText = StatsDisplay.formatDurationWithSeconds(item.listenedMs),
                progress = ratio,
                accentColor = PulseAccent
            )
        }
    }
}

@Composable
private fun StatsSectionHeader(
    title: String,
    icon: ImageVector,
    accentColor: Color
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = accentColor,
            modifier = Modifier.size(17.dp)
        )
        Text(
            text = title,
            color = PulseTextPrimary,
            fontSize = 14.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun StatsRankedRow(
    rank: Int,
    primary: String,
    secondary: String?,
    durationText: String,
    progress: Float,
    accentColor: Color
) {
    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(22.dp)
                    .clip(CircleShape)
                    .background(
                        if (rank <= 3) accentColor.copy(alpha = 0.2f)
                        else Color.White.copy(alpha = 0.06f)
                    ),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = rank.toString(),
                    color = if (rank <= 3) accentColor else PulseTextSecondary,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = primary,
                    color = PulseTextPrimary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (!secondary.isNullOrBlank()) {
                    Text(
                        text = secondary,
                        color = PulseTextSecondary,
                        fontSize = 11.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Text(
                text = durationText,
                color = PulseTextPrimary,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1
            )
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(3.dp)
                .clip(CircleShape)
                .background(Color.White.copy(alpha = 0.06f))
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(progress.coerceIn(0f, 1f))
                    .fillMaxHeight()
                    .clip(CircleShape)
                    .background(
                        Brush.horizontalGradient(listOf(PulseCyan, accentColor))
                    )
            )
        }
    }
}

@Composable
private fun StatsEmptyCard(strings: StatsStrings) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(PulseSurface)
            .border(0.8.dp, Color.White.copy(alpha = 0.07f), RoundedCornerShape(18.dp))
            .padding(horizontal = 20.dp, vertical = 28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Box(
            modifier = Modifier
                .size(48.dp)
                .clip(CircleShape)
                .background(
                    Brush.linearGradient(
                        listOf(PulseCyan.copy(alpha = 0.18f), PulseAccent.copy(alpha = 0.22f))
                    )
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Rounded.BarChart,
                contentDescription = null,
                tint = PulseCyan,
                modifier = Modifier.size(24.dp)
            )
        }
        Text(
            text = strings.emptyTitle,
            color = PulseTextPrimary,
            fontSize = 15.sp,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center
        )
        Text(
            text = strings.emptySubtitle,
            color = PulseTextSecondary,
            fontSize = 12.sp,
            lineHeight = 18.sp,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
private fun StatsErrorCard(
    message: String,
    retryLabel: String,
    onRetry: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(PulsePink.copy(alpha = 0.10f))
            .border(0.8.dp, PulsePink.copy(alpha = 0.32f), RoundedCornerShape(18.dp))
            .padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(
            text = message,
            color = PulseTextPrimary,
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium,
            textAlign = TextAlign.Center
        )
        Button(
            onClick = onRetry,
            shape = RoundedCornerShape(12.dp),
            colors = ButtonDefaults.buttonColors(containerColor = PulseAccent)
        ) {
            Icon(
                imageVector = Icons.Rounded.Refresh,
                contentDescription = null,
                modifier = Modifier.size(16.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = retryLabel,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}

@Composable
private fun ClearStatsConfirmDialog(
    strings: StatsStrings,
    isClearing: Boolean,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            dismissOnBackPress = !isClearing,
            dismissOnClickOutside = !isClearing
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(20.dp))
                .background(PulseSurfaceElevated)
                .border(0.8.dp, Color.White.copy(alpha = 0.10f), RoundedCornerShape(20.dp))
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = strings.confirmClearTitle,
                color = PulseTextPrimary,
                fontSize = 17.sp,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = strings.confirmClearBody,
                color = PulseTextSecondary,
                fontSize = 13.sp,
                lineHeight = 19.sp
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(
                    onClick = onDismiss,
                    enabled = !isClearing
                ) {
                    Text(
                        text = strings.cancel,
                        color = PulseTextSecondary
                    )
                }
                Button(
                    onClick = onConfirm,
                    enabled = !isClearing,
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = PulsePink)
                ) {
                    Text(
                        text = strings.confirmClearAction,
                        color = Color.White,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }
}
