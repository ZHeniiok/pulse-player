package com.pulse.player.player

import android.app.PendingIntent
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.util.BitmapLoader
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.DefaultMediaNotificationProvider
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import com.google.common.util.concurrent.MoreExecutors
import com.pulse.player.MainActivity
import com.pulse.player.R
import com.pulse.player.stats.PulseListeningStats
import com.pulse.player.widget.PulseWidgetUpdater
import java.io.File
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

/**
 * Media3 MediaSessionService with universal Dynamic Island / Live Capsule support:
 * ColorOS / OxygenOS / Realme UI (Live Alerts / Fluid Cloud),
 * Xiaomi HyperOS (HyperIsland), Samsung One UI 7+ (Now Bar),
 * vivo OriginOS (Atomic Island), Honor MagicOS (Magic Capsule),
 * Android 16+ Live Updates, and third-party island apps (e.g. dynamicSpot).
 */
class PulsePlaybackService : MediaSessionService() {

    private var mediaSession: MediaSession? = null
    private var artworkExecutor: ExecutorService? = null
    private val sleepTimerOwner = Any()
    private val playbackTuningOwner = Any()
    private val equalizerOwner = Any()
    private val crossfadeOwner = Any()
    private val statsOwner = Any()
    private var crossfadeController: PulseCrossfadeController? = null
    private var crossfadeConfiguredSeconds: Int = CrossfadeMath.DEFAULT_DURATION_SECONDS
    private var mediaAudioAttributes: AudioAttributes = AudioAttributes.Builder()
        .setUsage(C.USAGE_MEDIA)
        .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
        .build()

    private val equalizerPlayerListener = object : Player.Listener {
        override fun onAudioSessionIdChanged(audioSessionId: Int) {
            PulseEqualizer.onAudioSessionIdChanged(audioSessionId)
        }
    }

    private val widgetPlayerListener = object : Player.Listener {
        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            notifyWidgetsFromPlayer(mediaSession?.player)
        }

        override fun onMediaMetadataChanged(mediaMetadata: MediaMetadata) {
            notifyWidgetsFromPlayer(mediaSession?.player)
        }

        override fun onIsPlayingChanged(isPlaying: Boolean) {
            notifyWidgetsFromPlayer(mediaSession?.player)
        }

        override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
            notifyWidgetsFromPlayer(mediaSession?.player)
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            notifyWidgetsFromPlayer(mediaSession?.player)
        }
    }

    private fun notifyWidgetsFromPlayer(player: Player?, forceStopped: Boolean = false) {
        if (!PulseWidgetUpdater.hasWidgets(this)) return
        val executor = artworkExecutor ?: return
        val currentItem = player?.currentMediaItem
        val metadata = currentItem?.mediaMetadata
        val title = metadata?.title?.toString()
        val artist = metadata?.artist?.toString()
        val artworkUri = metadata?.artworkUri?.toString()
        val hasTrack = currentItem != null && !title.isNullOrBlank()
        val isPlaying = !forceStopped && (player?.isPlaying == true)
        PulseWidgetUpdater.updateAllFromServiceAsync(
            context = applicationContext,
            executor = executor,
            title = title,
            artist = artist,
            artworkUriString = artworkUri,
            hasTrack = hasTrack,
            isPlaying = isPlaying,
            forceDetachedThread = forceStopped
        )
    }

    private val sleepTimerPlayerListener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            updateSleepTimerWakeMode(mediaSession?.player as? ExoPlayer, PulseSleepTimer.isActive)
            if (isPlaying) {
                PulseSleepTimer.recheck()
            }
        }

        override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
            updateSleepTimerWakeMode(mediaSession?.player as? ExoPlayer, PulseSleepTimer.isActive)
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            updateSleepTimerWakeMode(mediaSession?.player as? ExoPlayer, PulseSleepTimer.isActive)
            if (playbackState == Player.STATE_READY) {
                PulseSleepTimer.recheck()
            }
        }
    }

    @OptIn(UnstableApi::class)
    override fun onCreate() {
        super.onCreate()

        // Dedicated monochrome vector icon ensures crisp rendering in OEM capsules & Now Bar
        val notificationProvider = DefaultMediaNotificationProvider.Builder(this)
            .setChannelId("pulse_media_playback")
            .setChannelName(R.string.notification_channel_name)
            .build()
            .apply {
                setSmallIcon(R.drawable.ic_pulse_notification)
            }
        setMediaNotificationProvider(notificationProvider)

        val audioAttributes = mediaAudioAttributes

        val player = ExoPlayer.Builder(this)
            .setAudioAttributes(audioAttributes, true)
            .setHandleAudioBecomingNoisy(true)
            .build()
        player.addListener(sleepTimerPlayerListener)
        player.addListener(equalizerPlayerListener)
        player.addListener(widgetPlayerListener)
        PulseListeningStats.attach(
            context = applicationContext,
            owner = statsOwner,
            player = player
        )

        val openAppIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val sessionActivityPendingIntent = PendingIntent.getActivity(
            this,
            0,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val executor = Executors.newSingleThreadExecutor { runnable ->
            Thread(runnable, "pulse-artwork-loader").apply { isDaemon = true }
        }
        artworkExecutor = executor

        mediaSession = MediaSession.Builder(this, player)
            .setSessionActivity(sessionActivityPendingIntent)
            .setBitmapLoader(LocalArtworkBitmapLoader(this, executor))
            .build()

        PulseSleepTimer.attach(
            owner = sleepTimerOwner,
            onExpire = { pauseForSleepTimer() },
            onStateChanged = { active ->
                updateSleepTimerWakeMode(mediaSession?.player as? ExoPlayer, active)
            }
        )

        PulsePlaybackTuning.attach(
            context = applicationContext,
            owner = playbackTuningOwner,
            applyToPlayer = { tuning ->
                applyPlaybackTuning(mediaSession?.player as? ExoPlayer, tuning)
            }
        )

        PulseEqualizer.attach(
            context = applicationContext,
            owner = equalizerOwner,
            initialSessionId = player.audioSessionId
        )

        val controller = PulseCrossfadeController(
            context = applicationContext,
            initialPrimary = player,
            onPlayerPromoted = { oldPlayer, newPlayer ->
                handlePromotedPlayer(oldPlayer, newPlayer)
            }
        )
        crossfadeController = controller
        PulseCrossfade.attach(
            context = applicationContext,
            owner = crossfadeOwner,
            onDurationChanged = { seconds ->
                crossfadeConfiguredSeconds = CrossfadeMath.normalizeSeconds(seconds)
                controller.onDurationSecondsChanged(seconds)
                updateSleepTimerWakeMode(mediaSession?.player as? ExoPlayer, PulseSleepTimer.isActive)
            }
        )
    }

    @OptIn(UnstableApi::class)
    private fun handlePromotedPlayer(oldPlayer: ExoPlayer, newPlayer: ExoPlayer) {
        oldPlayer.removeListener(sleepTimerPlayerListener)
        oldPlayer.removeListener(equalizerPlayerListener)
        oldPlayer.removeListener(widgetPlayerListener)
        newPlayer.addListener(sleepTimerPlayerListener)
        newPlayer.addListener(equalizerPlayerListener)
        newPlayer.addListener(widgetPlayerListener)

        oldPlayer.setAudioAttributes(mediaAudioAttributes, /* handleAudioFocus = */ false)
        newPlayer.setAudioAttributes(mediaAudioAttributes, /* handleAudioFocus = */ true)

        oldPlayer.setHandleAudioBecomingNoisy(false)
        newPlayer.setHandleAudioBecomingNoisy(true)

        oldPlayer.setWakeMode(C.WAKE_MODE_NONE)
        updateSleepTimerWakeMode(newPlayer, PulseSleepTimer.isActive)

        mediaSession?.setPlayer(newPlayer)

        PulseListeningStats.attach(
            context = applicationContext,
            owner = statsOwner,
            player = newPlayer
        )
        PulseEqualizer.onAudioSessionIdChanged(newPlayer.audioSessionId)
        notifyWidgetsFromPlayer(newPlayer)
    }

    private fun applyPlaybackTuning(exoPlayer: ExoPlayer?, tuning: PlaybackTuningState) {
        exoPlayer ?: return
        val target = PlaybackParameters(tuning.speed, tuning.pitchRatio)
        if (exoPlayer.playbackParameters != target) {
            exoPlayer.playbackParameters = target
        }
    }

    private fun updateSleepTimerWakeMode(exoPlayer: ExoPlayer?, timerActive: Boolean) {
        exoPlayer ?: return
        val shouldKeepAwake = (timerActive || crossfadeConfiguredSeconds > 0) && exoPlayer.playWhenReady
        exoPlayer.setWakeMode(if (shouldKeepAwake) C.WAKE_MODE_LOCAL else C.WAKE_MODE_NONE)
    }

    private fun pauseForSleepTimer() {
        crossfadeController?.abortForSleepTimer()
        val exoPlayer = mediaSession?.player as? ExoPlayer ?: return
        if (exoPlayer.playWhenReady || exoPlayer.isPlaying) {
            exoPlayer.pause()
        }
        updateSleepTimerWakeMode(exoPlayer, timerActive = false)
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? {
        return mediaSession
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        val player = mediaSession?.player
        if (player == null || !player.playWhenReady || player.mediaItemCount == 0) {
            stopSelf()
        }
    }

    override fun onDestroy() {
        PulseWidgetUpdater.clearLiveState()
        notifyWidgetsFromPlayer(mediaSession?.player, forceStopped = true)
        PulseCrossfade.detach(crossfadeOwner)
        crossfadeController?.release()
        crossfadeController = null
        PulseEqualizer.detach(equalizerOwner)
        PulsePlaybackTuning.detach(playbackTuningOwner)
        PulseSleepTimer.detach(sleepTimerOwner)
        mediaSession?.run {
            PulseListeningStats.detach(owner = statsOwner, player = player)
            player.removeListener(widgetPlayerListener)
            player.removeListener(equalizerPlayerListener)
            player.removeListener(sleepTimerPlayerListener)
            (player as? ExoPlayer)?.setWakeMode(C.WAKE_MODE_NONE)
            player.release()
            release()
            mediaSession = null
        }
        artworkExecutor?.shutdownNow()
        artworkExecutor = null
        super.onDestroy()
    }
}

@OptIn(UnstableApi::class)
private class LocalArtworkBitmapLoader(
    private val service: PulsePlaybackService,
    executor: ExecutorService
) : BitmapLoader {

    private val listeningExecutor = MoreExecutors.listeningDecorator(executor)

    override fun supportsMimeType(mimeType: String): Boolean {
        return mimeType.startsWith("image/")
    }

    override fun decodeBitmap(data: ByteArray): ListenableFuture<Bitmap> {
        return listeningExecutor.submit<Bitmap> {
            decodeSampledBitmapFromBytes(data, MAX_ARTWORK_DIMENSION_PX)
                ?: throw IllegalArgumentException("Unable to decode artwork bytes")
        }
    }

    override fun loadBitmap(uri: Uri): ListenableFuture<Bitmap> {
        return when (uri.scheme?.lowercase()) {
            "file", null -> listeningExecutor.submit<Bitmap> {
                val path = uri.path ?: throw IllegalArgumentException("Missing file path in artwork URI")
                val file = File(path)
                if (!file.exists() || !file.isFile) {
                    throw IllegalArgumentException("Artwork file not found: $path")
                }
                decodeSampledBitmapFromFile(file, MAX_ARTWORK_DIMENSION_PX)
                    ?: throw IllegalArgumentException("Unable to decode artwork file: $path")
            }
            "content" -> listeningExecutor.submit<Bitmap> {
                val bytes = service.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                    ?: throw IllegalArgumentException("Unable to open artwork URI: $uri")
                decodeSampledBitmapFromBytes(bytes, MAX_ARTWORK_DIMENSION_PX)
                    ?: throw IllegalArgumentException("Unable to decode content artwork URI: $uri")
            }
            else -> Futures.immediateFailedFuture(
                UnsupportedOperationException("Unsupported artwork URI scheme: ${uri.scheme}")
            )
        }
    }

    private fun decodeSampledBitmapFromFile(file: File, maxDimension: Int): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        val options = BitmapFactory.Options().apply {
            inSampleSize = calculateInSampleSize(bounds.outWidth, bounds.outHeight, maxDimension)
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        return BitmapFactory.decodeFile(file.absolutePath, options)
    }

    private fun decodeSampledBitmapFromBytes(data: ByteArray, maxDimension: Int): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(data, 0, data.size, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        val options = BitmapFactory.Options().apply {
            inSampleSize = calculateInSampleSize(bounds.outWidth, bounds.outHeight, maxDimension)
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        return BitmapFactory.decodeByteArray(data, 0, data.size, options)
    }

    private fun calculateInSampleSize(width: Int, height: Int, maxDimension: Int): Int {
        var sampleSize = 1
        var halfWidth = width
        var halfHeight = height
        while (halfWidth / 2 >= maxDimension && halfHeight / 2 >= maxDimension) {
            halfWidth /= 2
            halfHeight /= 2
            sampleSize *= 2
        }
        return sampleSize
    }

    private companion object {
        const val MAX_ARTWORK_DIMENSION_PX = 1024
    }
}
