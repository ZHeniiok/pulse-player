package com.pulse.player.widget

import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.ListenableFuture
import com.pulse.player.data.Track
import com.pulse.player.data.TrackRepository
import com.pulse.player.data.TrackSource
import com.pulse.player.player.PersistedQueueSnapshot
import com.pulse.player.player.PulsePlaybackService
import com.pulse.player.player.QueueRestorePlanner
import com.pulse.player.ui.i18n.CopyText
import com.pulse.player.ui.i18n.playerLanguage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.guava.await
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import java.io.File

class PulseWidgetActionReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent?) {
        val action = WidgetAction.fromActionString(intent?.action)
        if (action != WidgetAction.PLAY_PAUSE && action != WidgetAction.NEXT) return

        val appContext = context.applicationContext
        val pendingResult = goAsync()

        CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate).launch {
            var controllerFuture: ListenableFuture<MediaController>? = null
            var controller: MediaController? = null
            try {
                val token = SessionToken(
                    appContext,
                    ComponentName(appContext, PulsePlaybackService::class.java)
                )
                val builtFuture = MediaController.Builder(appContext, token).buildAsync()
                controllerFuture = builtFuture
                val mc = withTimeout(CONNECT_TIMEOUT_MS) {
                    builtFuture.await()
                }
                controller = mc

                if (mc.mediaItemCount > 0) {
                    handleLiveAction(mc, action)
                } else {
                    handleColdStartAction(appContext, mc, action)
                }

                if (PulseWidgetUpdater.hasWidgets(appContext)) {
                    val currentItem = mc.currentMediaItem
                    val meta = currentItem?.mediaMetadata
                    val title = meta?.title?.toString()
                    val artist = meta?.artist?.toString()
                    val artworkUri = meta?.artworkUri?.toString()
                    val hasTrack = currentItem != null && !title.isNullOrBlank()
                    val isPlaying = mc.playWhenReady && mc.playbackState != Player.STATE_ENDED && hasTrack
                    val ids = PulseWidgetUpdater.widgetIds(appContext)
                    withContext(Dispatchers.IO) {
                        PulseWidgetUpdater.updateWidgets(
                            context = appContext,
                            appWidgetIds = ids,
                            title = title,
                            artist = artist,
                            artworkUriString = artworkUri,
                            hasTrack = hasTrack,
                            isPlaying = isPlaying
                        )
                    }
                }
            } catch (_: Throwable) {
                if (PulseWidgetUpdater.hasWidgets(appContext)) {
                    val ids = PulseWidgetUpdater.widgetIds(appContext)
                    withContext(Dispatchers.IO) {
                        PulseWidgetUpdater.updateWidgetsFromSnapshot(appContext, ids)
                    }
                }
            } finally {
                val future = controllerFuture
                if (future != null) {
                    runCatching { MediaController.releaseFuture(future) }
                } else {
                    runCatching { controller?.release() }
                }
                pendingResult.finish()
            }
        }
    }

    private fun handleLiveAction(mc: MediaController, action: WidgetAction) {
        when (action) {
            WidgetAction.PLAY_PAUSE -> {
                if (mc.playWhenReady && mc.playbackState != Player.STATE_ENDED) {
                    mc.pause()
                } else {
                    if (mc.playbackState == Player.STATE_ENDED) {
                        mc.seekTo(mc.currentMediaItemIndex, 0L)
                    } else if (mc.playbackState == Player.STATE_IDLE && mc.mediaItemCount > 0) {
                        mc.prepare()
                    }
                    mc.play()
                }
            }
            WidgetAction.NEXT -> {
                if (mc.hasNextMediaItem()) {
                    mc.seekToNextMediaItem()
                } else if (mc.mediaItemCount > 0) {
                    mc.seekTo(0, 0L)
                }
                if (mc.playbackState == Player.STATE_IDLE) {
                    mc.prepare()
                }
            }
            else -> Unit
        }
    }

    private suspend fun handleColdStartAction(
        appContext: Context,
        mc: MediaController,
        action: WidgetAction
    ) {
        val restored = withContext(Dispatchers.IO) {
            val prefs = appContext.getSharedPreferences(QUEUE_PREFS_NAME, Context.MODE_PRIVATE)
            val snapshot = PersistedQueueSnapshot.decode(prefs.getString(KEY_QUEUE_SNAPSHOT, null))
                ?: return@withContext null
            val availableTracks = TrackRepository(appContext).tracks.value.filter { track ->
                val file = File(track.audioPath)
                file.exists() && file.isFile && file.length() > 0L
            }
            val plan = QueueRestorePlanner.planRestore(
                snapshot = snapshot,
                availableTracks = availableTracks,
                hasLivePlayerItems = false,
                hasUserSelection = false,
                alreadyRestored = false
            ) ?: return@withContext null
            val items = plan.tracks.map { buildMediaItem(appContext, it) }
            plan to items
        } ?: return

        val (plan, mediaItems) = restored

        // Recheck live player state on main thread before mutating; live queue takes precedence.
        if (mc.mediaItemCount > 0) {
            handleLiveAction(mc, action)
            return
        }

        val target = WidgetLogic.resolveColdStartTarget(
            startIndex = plan.startIndex,
            positionMs = plan.positionMs,
            trackCount = mediaItems.size,
            isNextAction = action == WidgetAction.NEXT
        ) ?: return

        mc.repeatMode = plan.repeatMode
        mc.shuffleModeEnabled = plan.shuffleEnabled
        mc.playWhenReady = target.shouldPlay
        mc.setMediaItems(mediaItems, target.targetIndex, target.targetPositionMs)
        mc.prepare()
        if (target.shouldPlay) {
            mc.play()
        } else {
            mc.pause()
        }
    }

    private fun buildMediaItem(context: Context, track: Track): MediaItem {
        val metadataBuilder = MediaMetadata.Builder()
            .setTitle(track.title)
            .setArtist(track.artist)
            .setAlbumTitle(
                if (track.source == TrackSource.LOCAL) {
                    CopyText.Local.text(context.playerLanguage)
                } else {
                    track.source.label
                }
            )

        track.artworkPath?.let { path ->
            val file = File(path)
            if (file.exists() && file.isFile && file.length() > 0L) {
                metadataBuilder.setArtworkUri(Uri.fromFile(file))
            }
        }

        return MediaItem.Builder()
            .setMediaId(track.id)
            .setUri(Uri.fromFile(File(track.audioPath)))
            .setMediaMetadata(metadataBuilder.build())
            .build()
    }

    private companion object {
        const val QUEUE_PREFS_NAME = "pulse_playback_queue_prefs"
        const val KEY_QUEUE_SNAPSHOT = "queue_snapshot_v1"
        const val CONNECT_TIMEOUT_MS = 5_000L
    }
}
