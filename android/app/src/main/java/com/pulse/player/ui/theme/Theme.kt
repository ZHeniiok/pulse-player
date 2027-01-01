package com.pulse.player.ui.theme

import android.graphics.BitmapFactory
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.palette.graphics.Palette
import com.pulse.player.data.TrackSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

val PulseBackground = Color(0xFF09090E)
val PulseSurface = Color(0xFF13131D)
val PulseSurfaceElevated = Color(0xFF1C1C2B)
val PulseAccent = Color(0xFFA855F7)
val PulsePink = Color(0xFFEC4899)
val PulseCyan = Color(0xFF38BDF8)
val PulseTextPrimary = Color(0xFFF8FAFC)
val PulseTextSecondary = Color(0xFF94A3B8)

val SpotifyGreen = Color(0xFF1DB954)
val SoundCloudOrange = Color(0xFFFF5500)
val YouTubeRed = Color(0xFFFF2E4C)

fun TrackSource.badgeColor(): Color = when (this) {
    TrackSource.SPOTIFY -> SpotifyGreen
    TrackSource.SOUNDCLOUD -> SoundCloudOrange
    TrackSource.YOUTUBE_MUSIC -> YouTubeRed
    TrackSource.LOCAL -> PulseCyan
}

private val PulseDarkColorScheme = darkColorScheme(
    primary = PulseAccent,
    secondary = PulsePink,
    tertiary = PulseCyan,
    background = PulseBackground,
    surface = PulseSurface,
    surfaceVariant = PulseSurfaceElevated,
    onPrimary = Color.White,
    onSecondary = Color.White,
    onBackground = PulseTextPrimary,
    onSurface = PulseTextPrimary,
    onSurfaceVariant = PulseTextSecondary
)

@Composable
fun PulsePlayerTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = PulseDarkColorScheme,
        content = content
    )
}

data class ArtworkPalette(
    val dominant: Color,
    val accent: Color
)

private val DefaultArtworkDominant = Color(0xFF2E1065)
private val DefaultArtworkAccent = PulseAccent
private val DefaultArtworkPalette = ArtworkPalette(DefaultArtworkDominant, DefaultArtworkAccent)

@Composable
fun rememberArtworkPalette(artworkPath: String?): ArtworkPalette {
    val context = LocalContext.current
    remember(context) {
        PulseVisualPreferences.ensureLoaded(context)
        Unit
    }
    val lightweightVisuals by PulseVisualPreferences.lightweightVisuals.collectAsState()
    if (lightweightVisuals) {
        return DefaultArtworkPalette
    }

    var targetDominant by remember { mutableStateOf(DefaultArtworkDominant) }
    var targetAccent by remember { mutableStateOf(DefaultArtworkAccent) }

    LaunchedEffect(artworkPath) {
        if (artworkPath.isNullOrBlank()) {
            targetDominant = DefaultArtworkDominant
            targetAccent = DefaultArtworkAccent
            return@LaunchedEffect
        }
        val extracted = withContext(Dispatchers.IO) {
            runCatching {
                val file = File(artworkPath)
                if (!file.exists()) return@runCatching null
                val opts = BitmapFactory.Options().apply { inSampleSize = 4 }
                val bmp = BitmapFactory.decodeFile(file.absolutePath, opts) ?: return@runCatching null
                val palette = Palette.from(bmp).generate()
                bmp.recycle()
                val dom = palette.getDarkVibrantColor(
                    palette.getDarkMutedColor(
                        palette.getDominantColor(0xFF2E1065.toInt())
                    )
                )
                val vib = palette.getVibrantColor(
                    palette.getLightVibrantColor(0xFFA855F7.toInt())
                )
                Color(dom) to Color(vib)
            }.getOrNull()
        }
        if (extracted != null) {
            targetDominant = extracted.first
            targetAccent = extracted.second
        } else {
            targetDominant = DefaultArtworkDominant
            targetAccent = DefaultArtworkAccent
        }
    }

    if (isSystemAnimatorScaleZero(context)) {
        return ArtworkPalette(targetDominant, targetAccent)
    }

    val animatedDominant by animateColorAsState(
        targetValue = targetDominant,
        animationSpec = tween(durationMillis = 700),
        label = "dominantColor"
    )
    val animatedAccent by animateColorAsState(
        targetValue = targetAccent,
        animationSpec = tween(durationMillis = 700),
        label = "accentColor"
    )

    return ArtworkPalette(animatedDominant, animatedAccent)
}

fun formatDuration(ms: Long): String {
    if (ms <= 0L) return "0:00"
    val totalSeconds = ms / 1000L
    val minutes = totalSeconds / 60L
    val seconds = totalSeconds % 60L
    return "%d:%02d".format(minutes, seconds)
}
