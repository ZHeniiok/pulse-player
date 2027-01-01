package com.pulse.player.ui.screens

import com.pulse.player.ui.i18n.*
import androidx.compose.material.icons.rounded.Subtitles

import androidx.activity.compose.BackHandler
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.Player
import com.pulse.player.data.Track
import com.pulse.player.player.PlaybackState
import com.pulse.player.player.PulseEqualizer
import com.pulse.player.player.PulsePlaybackTuning
import com.pulse.player.player.PulseSleepTimer
import com.pulse.player.ui.ArtworkSwipeDirection
import com.pulse.player.ui.ArtworkSwipeGesture
import com.pulse.player.ui.NightModeContrast
import com.pulse.player.ui.NightModeNavigation
import com.pulse.player.ui.NowPlayingSurface
import com.pulse.player.ui.components.EqualizerButton
import com.pulse.player.ui.components.EqualizerDialog
import com.pulse.player.ui.components.PlaybackTuningChip
import com.pulse.player.ui.components.PlaybackTuningDialog
import com.pulse.player.ui.components.SleepTimerDialog
import com.pulse.player.ui.components.SleepTimerTopButton
import com.pulse.player.ui.components.TrackArtwork
import com.pulse.player.ui.theme.ArtworkPalette
import com.pulse.player.ui.theme.PulseBackground
import com.pulse.player.ui.theme.PulsePink
import com.pulse.player.ui.theme.PulseTextPrimary
import com.pulse.player.ui.theme.PulseTextSecondary
import com.pulse.player.ui.theme.PulseVisualPreferences
import com.pulse.player.ui.theme.badgeColor
import com.pulse.player.ui.theme.formatDuration
import com.pulse.player.ui.theme.isSystemAnimatorScaleZero
import kotlinx.coroutines.launch
import kotlin.math.abs

private data class NightModeStrings(
    val enterNight: String,
    val exitNight: String,
    val showLyrics: String,
    val hideLyrics: String
)

private fun nightModeStrings(lang: AppLanguage): NightModeStrings = when (lang) {
    AppLanguage.EN -> NightModeStrings(
        enterNight = "Night mode",
        exitNight = "Exit night mode",
        showLyrics = "Show lyrics",
        hideLyrics = "Hide lyrics"
    )
    AppLanguage.RU -> NightModeStrings(
        enterNight = "Ночной режим",
        exitNight = "Выйти из ночного режима",
        showLyrics = "Показать текст",
        hideLyrics = "Скрыть текст"
    )
    AppLanguage.ES -> NightModeStrings(
        enterNight = "Modo nocturno",
        exitNight = "Salir del modo nocturno",
        showLyrics = "Mostrar letra",
        hideLyrics = "Ocultar letra"
    )
    AppLanguage.DE -> NightModeStrings(
        enterNight = "Nachtmodus",
        exitNight = "Nachtmodus beenden",
        showLyrics = "Songtext anzeigen",
        hideLyrics = "Songtext ausblenden"
    )
    AppLanguage.FR -> NightModeStrings(
        enterNight = "Mode nuit",
        exitNight = "Quitter le mode nuit",
        showLyrics = "Afficher les paroles",
        hideLyrics = "Masquer les paroles"
    )
}

@Composable
fun NowPlayingScreen(
    lyricPosition: () -> Long,
    track: Track,
    playbackState: PlaybackState,
    palette: ArtworkPalette,
    onDismiss: () -> Unit,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    onSeek: (Long) -> Unit,
    onToggleFavorite: () -> Unit,
    onToggleShuffle: () -> Unit,
    onCycleRepeat: () -> Unit
) {
    var surfaceName by rememberSaveable { mutableStateOf(NowPlayingSurface.REGULAR.name) }
    val surface = remember(surfaceName) {
        runCatching { NowPlayingSurface.valueOf(surfaceName) }.getOrDefault(NowPlayingSurface.REGULAR)
    }
    fun setSurface(next: NowPlayingSurface) {
        surfaceName = next.name
    }
    val showLyrics = surface == NowPlayingSurface.LYRICS
    val nightMode = NightModeNavigation.isNight(surface)
    val nightShowLyrics = surface == NowPlayingSurface.NIGHT_LYRICS

    var showSleepTimerDialog by remember { mutableStateOf(false) }
    var showTuningDialog by remember { mutableStateOf(false) }
    var showEqualizerDialog by remember { mutableStateOf(false) }
    val sleepDeadlineElapsedMs by PulseSleepTimer.deadlineElapsedMs.collectAsState()
    val playbackTuning by PulsePlaybackTuning.state.collectAsState()
    val equalizerState by PulseEqualizer.state.collectAsState()
    val lang = LocalLanguage.current
    val nightStrings = remember(lang) { nightModeStrings(lang) }
    BackHandler {
        val next = NightModeNavigation.handleBack(surface)
        if (next == null) onDismiss() else setSurface(next)
    }

    val context = LocalContext.current
    LaunchedEffect(context) { PulseVisualPreferences.ensureLoaded(context) }
    val lightweightVisuals by PulseVisualPreferences.lightweightVisuals.collectAsState()
    val systemAnimatorScaleZero = remember(context) { isSystemAnimatorScaleZero(context) }
    val reducedMotion = lightweightVisuals || systemAnimatorScaleZero

    val artworkScale = if (reducedMotion) {
        1f
    } else {
        val animated by animateFloatAsState(
            targetValue = if (playbackState.isPlaying) 1f else 0.92f,
            animationSpec = spring(
                dampingRatio = Spring.DampingRatioMediumBouncy,
                stiffness = Spring.StiffnessLow
            ),
            label = "artworkScale"
        )
        animated
    }

    val swipeOffset = remember { Animatable(0f) }
    val swipeScope = rememberCoroutineScope()
    var artworkWidthPx by remember { mutableFloatStateOf(0f) }
    val touchSlopPx = LocalViewConfiguration.current.touchSlop
    LaunchedEffect(track.id, reducedMotion) {
        swipeOffset.snapTo(0f)
    }

    val durationMs = playbackState.durationMs.takeIf { it > 0L } ?: track.durationMs.coerceAtLeast(1L)
    var isDragging by remember { mutableStateOf(false) }
    var dragProgress by remember { mutableFloatStateOf(0f) }

    val sliderValue = if (isDragging) {
        dragProgress
    } else {
        (playbackState.positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
    }

    // 100% opaque base so the underlying screen never bleeds through
    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(if (nightMode) Color.Black else PulseBackground)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {}
            )
    ) {
        val compact = maxHeight < 740.dp
        val horizontalPadding = if (compact) 20.dp else 24.dp
        val verticalPadding = if (compact) 8.dp else 12.dp
        val playButtonSize = if (compact) 68.dp else 74.dp
        val skipButtonSize = if (compact) 48.dp else 54.dp

        if (nightMode) {
            val nightAccent = remember(palette.accent) {
                Color(NightModeContrast.accessibleAccent(palette.accent.toArgb()))
            }
            val nightTitleSize = if (compact) 26.sp else 32.sp
            val nightArtistSize = if (compact) 15.sp else 18.sp
            val nightPlaySize = if (compact) 64.dp else 74.dp
            val nightSkipSize = if (compact) 48.dp else 56.dp

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black)
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .padding(horizontal = horizontalPadding, vertical = verticalPadding),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // Minimal top bar: compact track context + exit button
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .padding(end = 8.dp)
                    ) {
                        if (nightShowLyrics) {
                            Text(
                                text = track.title,
                                color = Color.White.copy(alpha = 0.90f),
                                fontSize = if (compact) 14.sp else 15.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = track.artist,
                                color = nightAccent.copy(alpha = 0.85f),
                                fontSize = 12.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        } else {
                            Text(
                                text = nightStrings.enterNight,
                                color = nightAccent.copy(alpha = 0.78f),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium,
                                letterSpacing = 0.8.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    IconButton(
                        onClick = { setSurface(NightModeNavigation.exitNight()) },
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.08f))
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = nightStrings.exitNight,
                            tint = Color.White.copy(alpha = 0.88f),
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }

                // Content area: centered title/artist by default, NO lyrics load until toggled
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentAlignment = Alignment.Center
                ) {
                    if (reducedMotion) {
                        if (nightShowLyrics) {
                            androidx.compose.runtime.key(track.id) {
                                LyricsPanel(
                                    track = track,
                                    position = if (isDragging) (dragProgress * durationMs).toLong() else playbackState.positionMs,
                                    duration = durationMs,
                                    onSeek = onSeek,
                                    modifier = Modifier.fillMaxSize(),
                                    playing = playbackState.isPlaying && !isDragging,
                                    lyricPosition = lyricPosition,
                                    playbackSpeed = playbackTuning.speed,
                                    nightMode = true,
                                    reducedMotion = true,
                                    accentColor = nightAccent
                                )
                            }
                        } else {
                            NightTrackCenter(
                                title = track.title,
                                artist = track.artist,
                                accent = nightAccent,
                                titleSize = nightTitleSize,
                                artistSize = nightArtistSize,
                                compact = compact
                            )
                        }
                    } else {
                        Crossfade(
                            targetState = nightShowLyrics,
                            animationSpec = tween(durationMillis = 220),
                            label = "nightContent"
                        ) { lyricsVisible ->
                            if (lyricsVisible) {
                                androidx.compose.runtime.key(track.id) {
                                    LyricsPanel(
                                        track = track,
                                        position = if (isDragging) (dragProgress * durationMs).toLong() else playbackState.positionMs,
                                        duration = durationMs,
                                        onSeek = onSeek,
                                        modifier = Modifier.fillMaxSize(),
                                        playing = playbackState.isPlaying && !isDragging,
                                        lyricPosition = lyricPosition,
                                        playbackSpeed = playbackTuning.speed,
                                        nightMode = true,
                                        reducedMotion = false,
                                        accentColor = nightAccent
                                    )
                                }
                            } else {
                                Box(
                                    modifier = Modifier.fillMaxSize(),
                                    contentAlignment = Alignment.Center
                                ) {
                                    NightTrackCenter(
                                        title = track.title,
                                        artist = track.artist,
                                        accent = nightAccent,
                                        titleSize = nightTitleSize,
                                        artistSize = nightArtistSize,
                                        compact = compact
                                    )
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(if (compact) 8.dp else 14.dp))

                // Minimal large night controls
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = if (compact) 4.dp else 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    IconButton(
                        onClick = onPrevious,
                        modifier = Modifier.size(nightSkipSize)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.SkipPrevious,
                            contentDescription = CopyText.Previous.text(lang),
                            tint = Color.White.copy(alpha = 0.90f),
                            modifier = Modifier.size(if (compact) 34.dp else 38.dp)
                        )
                    }

                    IconButton(
                        onClick = onPlayPause,
                        modifier = Modifier
                            .size(nightPlaySize)
                            .clip(CircleShape)
                            .background(Color(0xFF141414))
                            .border(1.5.dp, nightAccent.copy(alpha = 0.72f), CircleShape)
                    ) {
                        Icon(
                            imageVector = if (playbackState.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = CopyText.Play.text(lang),
                            tint = Color.White.copy(alpha = 0.95f),
                            modifier = Modifier.size(if (compact) 36.dp else 42.dp)
                        )
                    }

                    IconButton(
                        onClick = onNext,
                        modifier = Modifier.size(nightSkipSize)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.SkipNext,
                            contentDescription = CopyText.Next.text(lang),
                            tint = Color.White.copy(alpha = 0.90f),
                            modifier = Modifier.size(if (compact) 34.dp else 38.dp)
                        )
                    }

                    IconButton(
                        onClick = { setSurface(NightModeNavigation.toggleNightLyrics(surface)) },
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(
                                if (nightShowLyrics) nightAccent.copy(alpha = 0.22f)
                                else Color.White.copy(alpha = 0.08f)
                            )
                            .border(
                                width = 1.dp,
                                color = if (nightShowLyrics) nightAccent.copy(alpha = 0.70f)
                                else Color.Transparent,
                                shape = CircleShape
                            )
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Subtitles,
                            contentDescription = if (nightShowLyrics) nightStrings.hideLyrics else nightStrings.showLyrics,
                            tint = if (nightShowLyrics) nightAccent else Color.White.copy(alpha = 0.85f),
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
            }
            return@BoxWithConstraints
        }

        if (reducedMotion) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                palette.dominant.copy(alpha = if (showLyrics) 0.22f else 0.30f),
                                PulseBackground,
                                PulseBackground
                            )
                        )
                    )
            )
        } else {
            // Original dark Pulse aurora layered gradient using animated ArtworkPalette
            Canvas(modifier = Modifier.fillMaxSize()) {
                val width = size.width
                val height = size.height
                drawRect(color = PulseBackground)
                drawRect(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            palette.dominant.copy(alpha = if (showLyrics) 0.42f else 0.62f),
                            palette.dominant.copy(alpha = 0.16f),
                            Color.Transparent
                        ),
                        center = Offset(width * 0.20f, height * 0.18f),
                        radius = width * 1.15f
                    )
                )
                drawRect(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            palette.accent.copy(alpha = if (showLyrics) 0.24f else 0.34f),
                            palette.accent.copy(alpha = 0.08f),
                            Color.Transparent
                        ),
                        center = Offset(width * 0.85f, height * 0.32f),
                        radius = width * 0.95f
                    )
                )
                drawRect(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            palette.dominant.copy(alpha = 0.24f),
                            Color.Transparent
                        ),
                        center = Offset(width * 0.50f, height * 0.88f),
                        radius = width * 0.90f
                    )
                )
            }

            // Dark contrast scrim for crisp legibility
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                PulseBackground.copy(alpha = if (showLyrics) 0.24f else 0.14f),
                                PulseBackground.copy(alpha = if (showLyrics) 0.56f else 0.48f),
                                PulseBackground.copy(alpha = 0.92f)
                            )
                        )
                    )
            )
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = horizontalPadding, vertical = verticalPadding),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            if (showLyrics) {
                androidx.compose.runtime.key(track.id) {
                    LyricsPanel(
                        track = track,
                        position = if (isDragging) (dragProgress * durationMs).toLong() else playbackState.positionMs,
                        duration = durationMs,
                        onSeek = onSeek,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                        playing = playbackState.isPlaying && !isDragging,
                        lyricPosition = lyricPosition,
                        playbackSpeed = playbackTuning.speed
                    )
                }

                Spacer(modifier = Modifier.height(6.dp))

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    IconButton(
                        onClick = { setSurface(NowPlayingSurface.REGULAR) },
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.14f))
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.KeyboardArrowDown,
                            contentDescription = CopyText.Close.text(LocalLanguage.current),
                            tint = Color.White,
                            modifier = Modifier.size(28.dp)
                        )
                    }

                    IconButton(
                        onClick = onPlayPause,
                        modifier = Modifier
                            .size(if (compact) 56.dp else 62.dp)
                            .clip(CircleShape)
                            .background(Color.White)
                    ) {
                        Icon(
                            imageVector = if (playbackState.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = CopyText.Play.text(LocalLanguage.current),
                            tint = PulseBackground,
                            modifier = Modifier.size(if (compact) 32.dp else 36.dp)
                        )
                    }

                    IconButton(
                        onClick = onNext,
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.14f))
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.SkipNext,
                            contentDescription = CopyText.Next.text(LocalLanguage.current),
                            tint = Color.White,
                            modifier = Modifier.size(28.dp)
                        )
                    }
                }

                return@Column
            }

            // Top bar
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                IconButton(onClick = onDismiss) {
                    Icon(
                        imageVector = Icons.Rounded.KeyboardArrowDown,
                        contentDescription = CopyText.Collapse.text(LocalLanguage.current),
                        tint = Color.White,
                        modifier = Modifier.size(30.dp)
                    )
                }

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = CopyText.Playing.text(LocalLanguage.current),
                        color = Color.White.copy(alpha = 0.65f),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.6.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(track.source.badgeColor().copy(alpha = 0.22f))
                            .border(
                                1.dp,
                                track.source.badgeColor().copy(alpha = 0.5f),
                                RoundedCornerShape(50)
                            )
                            .padding(horizontal = 10.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = if (track.source == com.pulse.player.data.TrackSource.LOCAL) CopyText.Local.text(LocalLanguage.current) else track.source.label,
                            color = track.source.badgeColor(),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                SleepTimerTopButton(
                    deadlineElapsedMs = sleepDeadlineElapsedMs,
                    onClick = { showSleepTimerDialog = true }
                )
            }

            if (showSleepTimerDialog) {
                SleepTimerDialog(
                    deadlineElapsedMs = sleepDeadlineElapsedMs,
                    onDismiss = { showSleepTimerDialog = false }
                )
            }

            if (showTuningDialog) {
                PlaybackTuningDialog(
                    tuning = playbackTuning,
                    accent = palette.accent,
                    onDismiss = { showTuningDialog = false }
                )
            }

            if (showEqualizerDialog) {
                EqualizerDialog(
                    state = equalizerState,
                    accent = palette.accent,
                    onDismiss = { showEqualizerDialog = false }
                )
            }

            // Constrained artwork area so short screens (360x792) never clip controls
            BoxWithConstraints(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(vertical = if (compact) 8.dp else 14.dp),
                contentAlignment = Alignment.Center
            ) {
                val artSize = minOf(maxWidth * 0.90f, maxHeight * 0.96f)

                if (!reducedMotion) {
                    Box(
                        modifier = Modifier
                            .size((artSize * 1.16f).coerceAtMost(maxWidth))
                            .background(
                                Brush.radialGradient(
                                    colors = listOf(
                                        palette.accent.copy(alpha = 0.24f),
                                        palette.dominant.copy(alpha = 0.10f),
                                        Color.Transparent
                                    )
                                )
                            )
                    )
                }

                val artworkCorner = if (compact) 22.dp else 28.dp
                val artworkBaseModifier = Modifier
                    .size(artSize)
                    .onSizeChanged { artworkWidthPx = it.width.toFloat() }
                    .graphicsLayer {
                        translationX = if (reducedMotion) 0f else swipeOffset.value
                    }
                    .scale(artworkScale)
                    .pointerInput(track.id, reducedMotion, artworkWidthPx, touchSlopPx) {
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false)
                            var totalDragX = 0f
                            var totalDragY = 0f
                            var cancelled = false
                            var triggered = false

                            while (true) {
                                val event = awaitPointerEvent()
                                val change = event.changes.firstOrNull { it.id == down.id }
                                if (change == null) {
                                    cancelled = true
                                    break
                                }
                                if (!change.pressed) {
                                    val direction = ArtworkSwipeGesture.decideDirection(
                                        totalDragX = totalDragX,
                                        totalDragY = totalDragY,
                                        containerWidthPx = artworkWidthPx,
                                        alreadyTriggered = triggered,
                                        cancelled = cancelled
                                    )
                                    if (direction != ArtworkSwipeDirection.NONE) {
                                        triggered = true
                                        if (direction == ArtworkSwipeDirection.NEXT) {
                                            onNext()
                                        } else {
                                            onPrevious()
                                        }
                                    }
                                    swipeScope.launch {
                                        if (reducedMotion) {
                                            swipeOffset.snapTo(0f)
                                        } else {
                                            swipeOffset.animateTo(
                                                targetValue = 0f,
                                                animationSpec = spring(
                                                    dampingRatio = Spring.DampingRatioNoBouncy,
                                                    stiffness = Spring.StiffnessMediumLow
                                                )
                                            )
                                        }
                                    }
                                    break
                                }

                                if (change.isConsumed) {
                                    cancelled = true
                                    break
                                }

                                val delta = change.positionChange()
                                totalDragX += delta.x
                                totalDragY += delta.y

                                if (!cancelled && ArtworkSwipeGesture.shouldCancelHorizontalGesture(
                                        totalDragX = totalDragX,
                                        totalDragY = totalDragY,
                                        touchSlopPx = touchSlopPx
                                    )
                                ) {
                                    cancelled = true
                                }

                                if (!cancelled && abs(totalDragX) > touchSlopPx * 0.5f && abs(totalDragX) >= abs(totalDragY)) {
                                    change.consume()
                                    if (!reducedMotion) {
                                        val clamped = ArtworkSwipeGesture.clampDragOffsetX(totalDragX, artworkWidthPx)
                                        swipeScope.launch { swipeOffset.snapTo(clamped) }
                                    }
                                }
                            }

                            if (cancelled) {
                                swipeScope.launch {
                                    if (reducedMotion) {
                                        swipeOffset.snapTo(0f)
                                    } else {
                                        swipeOffset.animateTo(
                                            targetValue = 0f,
                                            animationSpec = spring(
                                                dampingRatio = Spring.DampingRatioNoBouncy,
                                                stiffness = Spring.StiffnessMediumLow
                                            )
                                        )
                                    }
                                }
                            }
                        }
                    }

                val artworkStyledModifier = if (reducedMotion) {
                    artworkBaseModifier.border(
                        width = 1.dp,
                        color = Color.White.copy(alpha = 0.08f),
                        shape = RoundedCornerShape(artworkCorner)
                    )
                } else {
                    artworkBaseModifier
                        .shadow(
                            elevation = 18.dp,
                            shape = RoundedCornerShape(artworkCorner),
                            ambientColor = palette.accent.copy(alpha = 0.5f),
                            spotColor = palette.accent.copy(alpha = 0.6f)
                        )
                        .border(
                            width = 1.dp,
                            color = Color.White.copy(alpha = 0.10f),
                            shape = RoundedCornerShape(artworkCorner)
                        )
                }

                Box(modifier = artworkStyledModifier) {
                    TrackArtwork(
                        artworkPath = track.artworkPath,
                        modifier = Modifier.fillMaxSize(),
                        cornerRadius = artworkCorner
                    )
                }
            }

            // Title, Artist, Favorite
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = track.title,
                        color = PulseTextPrimary,
                        fontSize = if (compact) 20.sp else 23.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = (-0.2).sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(if (compact) 2.dp else 4.dp))
                    Text(
                        text = track.artist,
                        color = PulseTextSecondary,
                        fontSize = if (compact) 14.sp else 16.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Spacer(modifier = Modifier.width(12.dp))

                IconButton(onClick = onToggleFavorite) {
                    Icon(
                        imageVector = if (track.isFavorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                        contentDescription = CopyText.Fav.text(LocalLanguage.current),
                        tint = if (track.isFavorite) PulsePink else Color.White.copy(alpha = 0.75f),
                        modifier = Modifier.size(if (compact) 26.dp else 28.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(if (compact) 6.dp else 12.dp))
            // Seekbar
            Slider(
                value = sliderValue,
                onValueChange = {
                    isDragging = true
                    dragProgress = it
                },
                onValueChangeFinished = {
                    onSeek((dragProgress * durationMs).toLong())
                    isDragging = false
                },
                colors = SliderDefaults.colors(
                    thumbColor = Color.White,
                    activeTrackColor = Color.White,
                    inactiveTrackColor = Color.White.copy(alpha = 0.22f)
                ),
                modifier = Modifier.fillMaxWidth()
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                val displayedPos = if (isDragging) (dragProgress * durationMs).toLong() else playbackState.positionMs
                Text(
                    text = formatDuration(displayedPos),
                    color = PulseTextSecondary,
                    fontSize = 12.sp
                )
                Text(
                    text = formatDuration(durationMs),
                    color = PulseTextSecondary,
                    fontSize = 12.sp
                )
            }

            Spacer(modifier = Modifier.height(if (compact) 10.dp else 18.dp))

            // Playback controls
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                IconButton(onClick = onToggleShuffle) {
                    Icon(
                        imageVector = Icons.Rounded.Shuffle,
                        contentDescription = CopyText.Shuffle.text(LocalLanguage.current),
                        tint = if (playbackState.shuffleEnabled) palette.accent else Color.White.copy(alpha = 0.55f),
                        modifier = Modifier.size(24.dp)
                    )
                }

                IconButton(
                    onClick = onPrevious,
                    modifier = Modifier.size(skipButtonSize)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.SkipPrevious,
                        contentDescription = CopyText.Previous.text(LocalLanguage.current),
                        tint = Color.White,
                        modifier = Modifier.size(if (compact) 34.dp else 38.dp)
                    )
                }

                val playButtonModifier = Modifier
                    .size(playButtonSize)
                    .let { base ->
                        if (reducedMotion) {
                            base
                        } else {
                            base.shadow(12.dp, CircleShape, spotColor = palette.accent.copy(alpha = 0.7f))
                        }
                    }
                    .clip(CircleShape)
                    .background(Color.White)

                IconButton(
                    onClick = onPlayPause,
                    modifier = playButtonModifier
                ) {
                    Icon(
                        imageVector = if (playbackState.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = CopyText.Play.text(LocalLanguage.current),
                        tint = PulseBackground,
                        modifier = Modifier.size(if (compact) 38.dp else 42.dp)
                    )
                }

                IconButton(
                    onClick = onNext,
                    modifier = Modifier.size(skipButtonSize)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.SkipNext,
                        contentDescription = CopyText.Next.text(LocalLanguage.current),
                        tint = Color.White,
                        modifier = Modifier.size(if (compact) 34.dp else 38.dp)
                    )
                }

                IconButton(onClick = onCycleRepeat) {
                    val isRepeatActive = playbackState.repeatMode != Player.REPEAT_MODE_OFF
                    Icon(
                        imageVector = if (playbackState.repeatMode == Player.REPEAT_MODE_ONE) {
                            Icons.Rounded.RepeatOne
                        } else {
                            Icons.Rounded.Repeat
                        },
                        contentDescription = CopyText.Repeat.text(LocalLanguage.current),
                        tint = if (isRepeatActive) palette.accent else Color.White.copy(alpha = 0.55f),
                        modifier = Modifier.size(24.dp)
                    )
                }
            }

            Row(Modifier.fillMaxWidth().padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { setSurface(NowPlayingSurface.LYRICS) },
                    modifier = Modifier.size(48.dp).clip(CircleShape)
                        .background(Color.White.copy(alpha = .14f))) {
                    Icon(androidx.compose.material.icons.Icons.Rounded.Subtitles,
                        contentDescription = CopyText.LyricsLabel.text(LocalLanguage.current),
                        tint = Color.White)
                }
                Spacer(Modifier.width(8.dp))
                IconButton(
                    onClick = { setSurface(NightModeNavigation.openNight()) },
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.14f))
                ) {
                    Icon(
                        imageVector = Icons.Rounded.DarkMode,
                        contentDescription = nightStrings.enterNight,
                        tint = Color.White
                    )
                }
                Spacer(Modifier.width(8.dp))
                Row(
                    modifier = Modifier.weight(1f),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    EqualizerButton(
                        state = equalizerState,
                        accent = palette.accent,
                        onClick = { showEqualizerDialog = true }
                    )
                    Spacer(Modifier.width(8.dp))
                    PlaybackTuningChip(
                        tuning = playbackTuning,
                        accent = palette.accent,
                        onClick = { showTuningDialog = true },
                        modifier = Modifier.weight(1f, fill = false)
                    )
                }
            }
        }
    }
}

@Composable
private fun NightTrackCenter(
    title: String,
    artist: String,
    accent: Color,
    titleSize: androidx.compose.ui.unit.TextUnit,
    artistSize: androidx.compose.ui.unit.TextUnit,
    compact: Boolean
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = if (compact) 8.dp else 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Box(
            modifier = Modifier
                .width(36.dp)
                .height(3.dp)
                .clip(RoundedCornerShape(50))
                .background(accent.copy(alpha = 0.80f))
        )
        Spacer(modifier = Modifier.height(if (compact) 16.dp else 22.dp))
        Text(
            text = title,
            color = Color.White.copy(alpha = 0.94f),
            fontSize = titleSize,
            lineHeight = (titleSize.value + 6f).sp,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
            maxLines = 3,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(modifier = Modifier.height(if (compact) 8.dp else 12.dp))
        Text(
            text = artist,
            color = Color.White.copy(alpha = 0.68f),
            fontSize = artistSize,
            lineHeight = (artistSize.value + 5f).sp,
            fontWeight = FontWeight.Medium,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(modifier = Modifier.height(if (compact) 16.dp else 22.dp))
        Box(
            modifier = Modifier
                .size(5.dp)
                .clip(CircleShape)
                .background(accent.copy(alpha = 0.55f))
        )
    }
}
