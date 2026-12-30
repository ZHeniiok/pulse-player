package com.pulse.player.player
import com.pulse.player.ui.i18n.playerLanguage

import android.content.ComponentName
import android.content.Context
import android.net.Uri
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.pulse.player.data.Track
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.guava.await
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

data class PlaybackState(
    val currentTrackId: String? = null,
    val isPlaying: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val shuffleEnabled: Boolean = false,
    val repeatMode: Int = Player.REPEAT_MODE_OFF,
    val isConnected: Boolean = false
)

class PlayerController(private val context: Context) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var controller: MediaController? = null
    private var tickerJob: Job? = null

    private val _state = MutableStateFlow(PlaybackState())
    val state: StateFlow<PlaybackState> = _state.asStateFlow()

    private val listener = object : Player.Listener {
        override fun onEvents(player: Player, events: Player.Events) {
            syncFromPlayer(player)
        }
    }

    fun connect() {
        if (controller != null) return
        scope.launch {
            runCatching {
                val token = SessionToken(
                    context,
                    ComponentName(context, PulsePlaybackService::class.java)
                )
                val mc = MediaController.Builder(context, token).buildAsync().await()
                controller = mc
                mc.addListener(listener)
                _state.update { it.copy(isConnected = true) }
                syncFromPlayer(mc)
                startPositionTicker()
            }
        }
    }

    private fun syncFromPlayer(player: Player) {
        val currentId = player.currentMediaItem?.mediaId
        val duration = player.duration.takeIf { it > 0 } ?: 0L
        _state.update {
            it.copy(
                currentTrackId = currentId,
                isPlaying = player.isPlaying,
                positionMs = player.currentPosition.coerceAtLeast(0L),
                durationMs = duration,
                shuffleEnabled = player.shuffleModeEnabled,
                repeatMode = player.repeatMode
            )
        }
    }

    private fun startPositionTicker() {
        tickerJob?.cancel()
        tickerJob = scope.launch {
            while (isActive) {
                val p = controller
                if (p != null && p.isPlaying) {
                    val duration = p.duration.takeIf { it > 0 } ?: _state.value.durationMs
                    _state.update {
                        it.copy(
                            positionMs = p.currentPosition.coerceAtLeast(0L),
                            durationMs = duration
                        )
                    }
                }
                delay(250L)
            }
        }
    }

    fun playTrack(track: Track, playlist: List<Track>) {
        scope.launch {
            val p = controller ?: return@launch
            val startIndex = playlist.indexOfFirst { it.id == track.id }.coerceAtLeast(0)
            val mediaItems = withContext(Dispatchers.IO) {
                playlist.map { buildMediaItem(it) }
            }
            p.setMediaItems(mediaItems, startIndex, 0L)
            p.prepare()
            p.play()
        }
    }

    private fun buildMediaItem(track: Track): MediaItem {
        val metadataBuilder = MediaMetadata.Builder()
            .setTitle(track.title)
            .setArtist(track.artist)
            .setAlbumTitle(if (track.source == com.pulse.player.data.TrackSource.LOCAL) com.pulse.player.ui.i18n.CopyText.Local.text(context.playerLanguage) else track.source.label)

        // Embedding artwork bytes ensures ColorOS 16 Dynamic Island / Live Alerts
        // always displays the album art without URI permission issues.
        track.artworkPath?.let { path ->
            val file = File(path)
            if (file.exists() && file.length() in 1..2_000_000) {
                runCatching {
                    metadataBuilder.setArtworkData(
                        file.readBytes(),
                        MediaMetadata.PICTURE_TYPE_FRONT_COVER
                    )
                }
            }
        }

        return MediaItem.Builder()
            .setMediaId(track.id)
            .setUri(Uri.fromFile(File(track.audioPath)))
            .setMediaMetadata(metadataBuilder.build())
            .build()
    }

    fun togglePlayPause() {
        val p = controller ?: return
        if (p.isPlaying) p.pause() else p.play()
    }

    fun seekTo(positionMs: Long) {
        val p = controller ?: return
        p.seekTo(positionMs)
        _state.update { it.copy(positionMs = positionMs) }
    }

    fun skipNext() {
        val p = controller ?: return
        if (p.hasNextMediaItem()) {
            p.seekToNextMediaItem()
            p.play()
        } else if (p.mediaItemCount > 0) {
            p.seekTo(0, 0L)
            p.play()
        }
    }

    fun skipPrevious() {
        val p = controller ?: return
        if (p.currentPosition > 3000L) {
            p.seekTo(0L)
        } else if (p.hasPreviousMediaItem()) {
            p.seekToPreviousMediaItem()
            p.play()
        } else {
            p.seekTo(0L)
        }
    }

    fun toggleShuffle() {
        val p = controller ?: return
        p.shuffleModeEnabled = !p.shuffleModeEnabled
    }

    fun cycleRepeatMode() {
        val p = controller ?: return
        p.repeatMode = when (p.repeatMode) {
            Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
            Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
            else -> Player.REPEAT_MODE_OFF
        }
    }

    fun release() {
        tickerJob?.cancel()
        controller?.removeListener(listener)
        controller?.release()
        controller = null
    }
}
