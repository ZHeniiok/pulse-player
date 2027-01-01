package com.pulse.player.search

import android.content.Context
import android.media.AudioAttributes as PlatformAudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.net.Uri
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File

data class SearchPreviewState(
    val activeItemId: String? = null,
    val isPlaying: Boolean = false,
    val error: String? = null
)

class SearchPreviewController(
    context: Context,
    private val isMainPlaying: () -> Boolean,
    private val pauseMain: () -> Unit,
    private val resumeMain: () -> Unit,
    private val onPreviewError: (String) -> Unit
) {
    private val appContext = context.applicationContext
    private val audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val resumeTracker = PreviewResumeTracker()

    private var player: ExoPlayer? = null
    private var focusRequest: AudioFocusRequest? = null
    private var isReleased = false

    private val _state = MutableStateFlow(SearchPreviewState())
    val state: StateFlow<SearchPreviewState> = _state.asStateFlow()

    private val focusListener = AudioManager.OnAudioFocusChangeListener { change ->
        when (change) {
            AudioManager.AUDIOFOCUS_LOSS,
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT -> {
                if (_state.value.activeItemId != null) {
                    stop(PreviewStopReason.AUDIO_FOCUS_LOSS)
                }
            }
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK -> {
                player?.volume = DUCK_VOLUME
            }
            AudioManager.AUDIOFOCUS_GAIN -> {
                player?.volume = 1f
            }
        }
    }

    private val playerListener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            val activeId = _state.value.activeItemId ?: return
            _state.value = _state.value.copy(activeItemId = activeId, isPlaying = isPlaying)
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            if (playbackState == Player.STATE_ENDED && _state.value.activeItemId != null) {
                stop(PreviewStopReason.ENDED)
            }
        }

        override fun onPlayerError(error: PlaybackException) {
            val message = error.localizedMessage ?: "Preview playback error"
            _state.value = SearchPreviewState(error = message)
            stop(PreviewStopReason.ERROR)
            onPreviewError(message)
        }
    }

    fun toggle(itemId: String, audioPath: String, unavailableMessage: String): Boolean {
        if (isReleased) return false
        if (_state.value.activeItemId == itemId) {
            stop(PreviewStopReason.USER_STOP)
            return true
        }
        val file = File(audioPath)
        if (!file.exists() || !file.canRead() || file.length() <= 0L) {
            _state.value = SearchPreviewState(error = unavailableMessage)
            onPreviewError(unavailableMessage)
            return false
        }

        val switching = _state.value.activeItemId != null
        if (!requestAudioFocus()) {
            _state.value = SearchPreviewState(error = unavailableMessage)
            onPreviewError(unavailableMessage)
            return false
        }

        val mainPlaying = if (switching) false else isMainPlaying()
        resumeTracker.onStart(isSwitchingPreview = switching, mainWasPlaying = mainPlaying)
        if (!switching && mainPlaying) {
            pauseMain()
        }

        return try {
            val exo = ensurePlayer()
            exo.stop()
            exo.clearMediaItems()
            exo.volume = 1f
            val mediaItem = MediaItem.Builder()
                .setMediaId(itemId)
                .setUri(Uri.fromFile(file))
                .setClippingConfiguration(
                    MediaItem.ClippingConfiguration.Builder()
                        .setStartPositionMs(0L)
                        .setEndPositionMs(MAX_PREVIEW_MS)
                        .build()
                )
                .build()
            _state.value = SearchPreviewState(activeItemId = itemId, isPlaying = false, error = null)
            exo.setMediaItem(mediaItem)
            exo.prepare()
            exo.play()
            true
        } catch (err: Throwable) {
            val msg = err.localizedMessage ?: unavailableMessage
            stop(PreviewStopReason.ERROR)
            _state.value = SearchPreviewState(error = msg)
            onPreviewError(msg)
            false
        }
    }

    fun stop(reason: PreviewStopReason = PreviewStopReason.USER_STOP) {
        val hadActive = _state.value.activeItemId != null
        player?.let { exo ->
            runCatching {
                exo.stop()
                exo.clearMediaItems()
            }
        }
        abandonAudioFocus()
        if (hadActive || reason != PreviewStopReason.ERROR) {
            _state.value = if (reason == PreviewStopReason.ERROR) _state.value.copy(activeItemId = null, isPlaying = false)
            else SearchPreviewState()
        }
        val shouldResume = resumeTracker.onStop(reason)
        if (shouldResume && !isReleased) {
            resumeMain()
        }
    }

    fun onHostStop() {
        if (_state.value.activeItemId != null) {
            stop(PreviewStopReason.LIFECYCLE_STOP)
        }
    }

    fun onMainPlaybackStarted() {
        if (_state.value.activeItemId != null) {
            stop(PreviewStopReason.MAIN_TAKEOVER)
        }
    }

    fun release() {
        if (isReleased) return
        isReleased = true
        stop(PreviewStopReason.MAIN_TAKEOVER)
        player?.let { exo ->
            exo.removeListener(playerListener)
            exo.release()
        }
        player = null
    }

    private fun ensurePlayer(): ExoPlayer {
        player?.let { return it }
        val attrs = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
            .build()
        return ExoPlayer.Builder(appContext)
            .setAudioAttributes(attrs, false)
            .build()
            .also {
                it.addListener(playerListener)
                player = it
            }
    }

    private fun requestAudioFocus(): Boolean {
        val existing = focusRequest
        val request = existing ?: AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
            .setAudioAttributes(
                PlatformAudioAttributes.Builder()
                    .setUsage(PlatformAudioAttributes.USAGE_MEDIA)
                    .setContentType(PlatformAudioAttributes.CONTENT_TYPE_MUSIC)
                    .build()
            )
            .setAcceptsDelayedFocusGain(false)
            .setOnAudioFocusChangeListener(focusListener)
            .build()
            .also { focusRequest = it }
        return audioManager.requestAudioFocus(request) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
    }

    private fun abandonAudioFocus() {
        focusRequest?.let {
            runCatching { audioManager.abandonAudioFocusRequest(it) }
        }
    }

    private companion object {
        const val MAX_PREVIEW_MS = 30_000L
        const val DUCK_VOLUME = 0.25f
    }
}
