package com.pulse.player.player

import android.content.Context
import android.os.Handler
import android.os.Looper
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.Timeline
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.ShuffleOrder
import java.io.File

/**
 * Service-scoped overlapping local crossfade controller.
 * Promotes the already-playing helper ExoPlayer seamlessly on natural AUTO transitions
 * to eliminate duplicate-decoder seek handoff phase cancellation.
 * Must be released before the current primary ExoPlayer is released.
 */
@OptIn(UnstableApi::class)
class PulseCrossfadeController(
    private val context: Context,
    initialPrimary: ExoPlayer,
    private val onPlayerPromoted: (oldPlayer: ExoPlayer, newPlayer: ExoPlayer) -> Unit = { _, _ -> }
) {
    private var primary: ExoPlayer = initialPrimary
    private val mainHandler = Handler(Looper.getMainLooper())
    private val stateMachine = CrossfadeStateMachine()

    private var helperPlayer: ExoPlayer? = null
    private var helperReady = false
    private var preloadSpeed = 1f
    private var configuredSeconds: Int = CrossfadeMath.DEFAULT_DURATION_SECONDS
    private var released = false

    private val tickRunnable = Runnable { onTick() }

    private val helperListener = object : Player.Listener {
        override fun onPlaybackStateChanged(playbackState: Int) {
            if (playbackState == Player.STATE_READY) {
                helperReady = true
                val helper = helperPlayer ?: return
                if (stateMachine.phase == CrossfadePhase.PRELOADING) {
                    val incomingDuration = helper.duration
                    if (CrossfadeMath.isIncomingTooShort(incomingDuration, stateMachine.fadeMediaMs)) {
                        abortAndRestore(CrossfadeAbortReason.UNAVAILABLE)
                        return
                    }
                    // If primary already reached fade start while helper was preparing, start now.
                    val fadeStart = stateMachine.fadeStartPositionMs
                    if (primary.isPlaying && primary.currentPosition >= fadeStart) {
                        startHelperFadePlayback()
                    }
                }
            } else if (playbackState == Player.STATE_BUFFERING || playbackState == Player.STATE_ENDED) {
                helperReady = false
                if (stateMachine.phase == CrossfadePhase.FADING) {
                    abortAndRestore(CrossfadeAbortReason.UNAVAILABLE)
                }
            }
        }

        override fun onPlayerError(error: PlaybackException) {
            abortAndRestore(CrossfadeAbortReason.ERROR)
        }
    }

    private val primaryListener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            if (isPlaying) {
                if (stateMachine.phase == CrossfadePhase.IDLE) {
                    scheduleNextCheck()
                }
            } else {
                abortAndRestore(CrossfadeAbortReason.PAUSE)
            }
        }

        override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
            if (!playWhenReady) {
                val abortReason = if (reason == Player.PLAY_WHEN_READY_CHANGE_REASON_AUDIO_FOCUS_LOSS) {
                    CrossfadeAbortReason.FOCUS_LOSS
                } else {
                    CrossfadeAbortReason.PAUSE
                }
                abortAndRestore(abortReason)
            }
        }

        override fun onPlaybackSuppressionReasonChanged(playbackSuppressionReason: Int) {
            if (playbackSuppressionReason != Player.PLAYBACK_SUPPRESSION_REASON_NONE) {
                abortAndRestore(CrossfadeAbortReason.FOCUS_LOSS)
            }
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            if (playbackState == Player.STATE_READY) {
                if (stateMachine.phase == CrossfadePhase.IDLE) {
                    scheduleNextCheck()
                }
            } else if (playbackState == Player.STATE_ENDED || playbackState == Player.STATE_IDLE) {
                abortAndRestore(CrossfadeAbortReason.UNAVAILABLE)
            }
        }

        override fun onPositionDiscontinuity(
            oldPosition: Player.PositionInfo,
            newPosition: Player.PositionInfo,
            reason: Int
        ) {
            if (reason == Player.DISCONTINUITY_REASON_SEEK) {
                abortAndRestore(CrossfadeAbortReason.SEEK)
                scheduleNextCheck()
            }
        }

        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            if (reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO) {
                val helper = helperPlayer
                val promoteVolume = if (helper != null) {
                    stateMachine.onAutoTransitionPromote(
                        newIndex = primary.currentMediaItemIndex,
                        newMediaId = mediaItem?.mediaId,
                        helperReady = helperReady && helper.playbackState == Player.STATE_READY,
                        helperIsPlaying = helper.isPlaying,
                        helperCurrentIndex = helper.currentMediaItemIndex,
                        helperCurrentMediaId = helper.currentMediaItem?.mediaId
                    )
                } else {
                    null
                }
                if (promoteVolume != null && helper != null) {
                    promoteHelper(outgoing = primary, incoming = helper, targetVolume = promoteVolume)
                    return
                }
                abortAndRestore(CrossfadeAbortReason.SKIP)
                scheduleNextCheck()
            } else {
                val abortReason = when (reason) {
                    Player.MEDIA_ITEM_TRANSITION_REASON_SEEK -> CrossfadeAbortReason.SKIP
                    Player.MEDIA_ITEM_TRANSITION_REASON_PLAYLIST_CHANGED -> CrossfadeAbortReason.TIMELINE_CHANGED
                    Player.MEDIA_ITEM_TRANSITION_REASON_REPEAT -> CrossfadeAbortReason.REPEAT_CHANGED
                    else -> CrossfadeAbortReason.SKIP
                }
                abortAndRestore(abortReason)
                scheduleNextCheck()
            }
        }

        override fun onTimelineChanged(timeline: Timeline, reason: Int) {
            if (stateMachine.isActive) {
                abortAndRestore(CrossfadeAbortReason.TIMELINE_CHANGED)
            }
            scheduleNextCheck()
        }

        override fun onShuffleModeEnabledChanged(shuffleModeEnabled: Boolean) {
            if (stateMachine.isActive) {
                abortAndRestore(CrossfadeAbortReason.SHUFFLE_CHANGED)
            }
            scheduleNextCheck()
        }

        override fun onRepeatModeChanged(repeatMode: Int) {
            if (stateMachine.isActive) {
                abortAndRestore(CrossfadeAbortReason.REPEAT_CHANGED)
            }
            scheduleNextCheck()
        }

        override fun onPlaybackParametersChanged(playbackParameters: PlaybackParameters) {
            helperPlayer?.playbackParameters = playbackParameters
            when (stateMachine.phase) {
                CrossfadePhase.IDLE -> scheduleNextCheck()
                CrossfadePhase.PRELOADING -> {
                    if (CrossfadeMath.normalizeSpeed(playbackParameters.speed) != preloadSpeed) {
                        abortAndRestore(CrossfadeAbortReason.TIMELINE_CHANGED)
                        scheduleNextCheck()
                    }
                }
                else -> Unit
            }
        }

        override fun onPlayerError(error: PlaybackException) {
            abortAndRestore(CrossfadeAbortReason.ERROR)
        }
    }

    init {
        primary.addListener(primaryListener)
    }

    fun onDurationSecondsChanged(seconds: Int) {
        if (released) return
        val normalized = CrossfadeMath.normalizeSeconds(seconds)
        configuredSeconds = normalized
        if (normalized <= 0) {
            abortAndRestore(CrossfadeAbortReason.DISABLED)
            return
        }
        if (stateMachine.phase == CrossfadePhase.IDLE) {
            scheduleNextCheck()
        } else {
            // Re-evaluate from scratch on next check if user changed duration mid-preload/fade.
            abortAndRestore(CrossfadeAbortReason.DISABLED)
            scheduleNextCheck()
        }
    }

    fun abortForSleepTimer() {
        abortAndRestore(CrossfadeAbortReason.SLEEP_TIMER)
    }

    fun abortAndRestore(reason: CrossfadeAbortReason = CrossfadeAbortReason.RELEASE) {
        mainHandler.removeCallbacks(tickRunnable)
        val result = stateMachine.abort(reason)
        if (result.releaseHelper || helperPlayer != null) {
            releaseHelper()
        }
        val restoreVol = result.restoreVolume
        if (restoreVol != null) {
            primary.volume = restoreVol
        }
    }

    fun release() {
        if (released) return
        released = true
        abortAndRestore(CrossfadeAbortReason.RELEASE)
        primary.removeListener(primaryListener)
    }

    private fun scheduleNextCheck() {
        mainHandler.removeCallbacks(tickRunnable)
        if (released || configuredSeconds <= 0) return
        if (!primary.isPlaying || !primary.playWhenReady || primary.playbackState != Player.STATE_READY) {
            return
        }
        val durationMs = primary.duration
        val speed = primary.playbackParameters.speed
        val fadeMediaMs = CrossfadeMath.computeFadeMediaMs(configuredSeconds, durationMs, speed)
        if (fadeMediaMs <= 0L) return

        val nextTarget = resolveEligibleNextItem() ?: return
        val delayMs = CrossfadeMath.computeNextWakeDelayMs(
            positionMs = primary.currentPosition,
            durationMs = durationMs,
            fadeMediaMs = fadeMediaMs,
            speed = speed,
            isPreloaded = helperPlayer != null && stateMachine.expectedNextIndex == nextTarget.first
        ) ?: return

        mainHandler.postDelayed(tickRunnable, delayMs)
    }

    private fun onTick() {
        if (released) return
        if (configuredSeconds <= 0) {
            abortAndRestore(CrossfadeAbortReason.DISABLED)
            return
        }

        when (stateMachine.phase) {
            CrossfadePhase.IDLE -> handleIdleTick()
            CrossfadePhase.PRELOADING -> handlePreloadingTick()
            CrossfadePhase.FADING -> handleFadingTick()
        }
    }

    private fun handleIdleTick() {
        if (!primary.isPlaying || !primary.playWhenReady || primary.playbackState != Player.STATE_READY) {
            return
        }
        val durationMs = primary.duration
        val speed = primary.playbackParameters.speed
        val fadeMediaMs = CrossfadeMath.computeFadeMediaMs(configuredSeconds, durationMs, speed)
        if (fadeMediaMs <= 0L) return

        val target = resolveEligibleNextItem() ?: return
        val (nextIndex, nextItem) = target
        val fadeStartMs = durationMs - fadeMediaMs
        val preloadStartMs = (fadeStartMs - CrossfadeMath.preloadLeadMediaMs(speed)).coerceAtLeast(0L)
        val currentPos = primary.currentPosition

        if (currentPos < preloadStartMs) {
            scheduleNextCheck()
            return
        }
        if (CrossfadeMath.isStartTooLate(currentPos, fadeStartMs, fadeMediaMs)) {
            return
        }

        val initialVolume = primary.volume
        if (initialVolume <= 0f) return

        if (!stateMachine.beginPreload(
                initialVolume = initialVolume,
                targetIndex = nextIndex,
                targetMediaId = nextItem.mediaId,
                fadeStartPosMs = fadeStartMs,
                fadeMediaDurationMs = fadeMediaMs
            )
        ) {
            return
        }
        preloadSpeed = CrossfadeMath.normalizeSpeed(speed)

        if (!createAndPrepareHelper(nextIndex)) {
            abortAndRestore(CrossfadeAbortReason.UNAVAILABLE)
            return
        }

        val waitMs = CrossfadeMath.remainingWallMs(
            (fadeStartMs - primary.currentPosition).coerceAtLeast(0L),
            speed
        )
        mainHandler.postDelayed(tickRunnable, waitMs.coerceAtLeast(CrossfadeMath.RAMP_TICK_MS))
    }

    private fun handlePreloadingTick() {
        if (!primary.isPlaying || !primary.playWhenReady) {
            abortAndRestore(CrossfadeAbortReason.PAUSE)
            return
        }
        val currentPos = primary.currentPosition
        val fadeStart = stateMachine.fadeStartPositionMs
        if (currentPos >= fadeStart) {
            if (CrossfadeMath.isStartTooLate(currentPos, fadeStart, stateMachine.fadeMediaMs)) {
                abortAndRestore(CrossfadeAbortReason.UNAVAILABLE)
                return
            }
            if (helperReady && helperPlayer != null) {
                startHelperFadePlayback()
            } else {
                // Helper not ready yet: keep waiting briefly until fade start passes too far.
                mainHandler.postDelayed(tickRunnable, CrossfadeMath.RAMP_TICK_MS)
            }
        } else {
            val waitMs = CrossfadeMath.remainingWallMs(fadeStart - currentPos, primary.playbackParameters.speed)
            mainHandler.postDelayed(tickRunnable, waitMs.coerceAtLeast(CrossfadeMath.RAMP_TICK_MS))
        }
    }

    private fun startHelperFadePlayback() {
        val helper = helperPlayer ?: return
        if (!helperReady) return
        if (CrossfadeMath.isStartTooLate(
                currentPositionMs = primary.currentPosition,
                fadeStartPosMs = stateMachine.fadeStartPositionMs,
                fadeMediaMs = stateMachine.fadeMediaMs
            )
        ) {
            abortAndRestore(CrossfadeAbortReason.UNAVAILABLE)
            return
        }
        if (!stateMachine.beginFade()) return
        helper.playbackParameters = primary.playbackParameters
        helper.volume = 0f
        helper.playWhenReady = true
        mainHandler.removeCallbacks(tickRunnable)
        mainHandler.post(tickRunnable)
    }

    private fun handleFadingTick() {
        if (!primary.isPlaying || !primary.playWhenReady) {
            abortAndRestore(CrossfadeAbortReason.PAUSE)
            return
        }
        val helper = helperPlayer
        if (helper == null) {
            abortAndRestore(CrossfadeAbortReason.UNAVAILABLE)
            return
        }
        val progress = CrossfadeMath.computeProgress(
            currentPositionMs = primary.currentPosition,
            fadeStartPosMs = stateMachine.fadeStartPositionMs,
            fadeMediaMs = stateMachine.fadeMediaMs
        )
        val gains = CrossfadeMath.computeGains(progress, stateMachine.baseVolume)
        primary.volume = gains.outgoing
        helper.volume = gains.incoming
        mainHandler.postDelayed(tickRunnable, CrossfadeMath.RAMP_TICK_MS)
    }

    private fun promoteHelper(
        outgoing: ExoPlayer,
        incoming: ExoPlayer,
        targetVolume: Float
    ) {
        mainHandler.removeCallbacks(tickRunnable)
        // Keep incoming playing uninterrupted at baseVolume and mute outgoing immediately.
        incoming.volume = targetVolume
        outgoing.volume = 0f

        // Detach helper listener and clear helper reference before promoting.
        incoming.removeListener(helperListener)
        helperPlayer = null
        helperReady = false

        // Transfer primary listener and mutable primary reference.
        outgoing.removeListener(primaryListener)
        primary = incoming
        incoming.addListener(primaryListener)

        // State machine is already reset to IDLE; invoke service callback synchronously.
        onPlayerPromoted(outgoing, incoming)

        // Guard releasing the outgoing player outside listener execution.
        mainHandler.post {
            safeStopAndRelease(outgoing)
        }

        scheduleNextCheck()
    }

    private fun resolveEligibleNextItem(): Pair<Int, MediaItem>? {
        val currentIndex = primary.currentMediaItemIndex
        val nextIndex = primary.nextMediaItemIndex
        if (nextIndex == C.INDEX_UNSET || nextIndex < 0 || nextIndex >= primary.mediaItemCount) {
            return null
        }
        val currentItem = primary.currentMediaItem
        val nextItem = primary.getMediaItemAt(nextIndex)
        val uri = nextItem.localConfiguration?.uri
        val eligible = CrossfadeMath.isEligibleNextItem(
            currentIndex = currentIndex,
            nextIndex = nextIndex,
            currentMediaId = currentItem?.mediaId,
            nextMediaId = nextItem.mediaId,
            isRepeatOne = primary.repeatMode == Player.REPEAT_MODE_ONE,
            nextUri = uri?.toString()
        )
        if (!eligible) return null
        val path = uri?.path ?: return null
        if (!File(path).isFile) return null
        return nextIndex to nextItem
    }

    private fun createAndPrepareHelper(nextIndex: Int): Boolean {
        releaseHelper()
        val itemCount = primary.mediaItemCount
        if (nextIndex < 0 || nextIndex >= itemCount) return false

        val items = ArrayList<MediaItem>(itemCount)
        for (i in 0 until itemCount) {
            items.add(primary.getMediaItemAt(i))
        }
        val repeatMode = primary.repeatMode
        val shuffleEnabled = primary.shuffleModeEnabled
        val shuffleOrderIndices = if (shuffleEnabled) {
            val timeline = primary.currentTimeline
            if (!timeline.isEmpty && timeline.windowCount == itemCount) {
                val order = IntArray(itemCount)
                val seen = BooleanArray(itemCount)
                var cursor = timeline.getFirstWindowIndex(/* shuffleModeEnabled = */ true)
                var count = 0
                while (cursor != C.INDEX_UNSET && cursor in 0 until itemCount && !seen[cursor] && count < itemCount) {
                    order[count++] = cursor
                    seen[cursor] = true
                    cursor = timeline.getNextWindowIndex(
                        cursor,
                        Player.REPEAT_MODE_OFF,
                        /* shuffleModeEnabled = */ true
                    )
                }
                if (count == itemCount) order else null
            } else {
                null
            }
        } else {
            null
        }

        return try {
            val helper = ExoPlayer.Builder(context)
                .setAudioAttributes(primary.audioAttributes, /* handleAudioFocus = */ false)
                .setHandleAudioBecomingNoisy(false)
                .build()
            helperPlayer = helper
            helperReady = false
            val sessionId = primary.audioSessionId
            if (sessionId != C.AUDIO_SESSION_ID_UNSET && sessionId != 0) {
                helper.audioSessionId = sessionId
            }
            helper.playbackParameters = primary.playbackParameters
            helper.volume = 0f
            helper.playWhenReady = false
            helper.addListener(helperListener)
            helper.setMediaItems(items, /* startIndex = */ nextIndex, /* startPositionMs = */ 0L)
            helper.repeatMode = repeatMode
            helper.shuffleModeEnabled = shuffleEnabled
            if (shuffleOrderIndices != null) {
                helper.setShuffleOrder(ShuffleOrder.DefaultShuffleOrder(shuffleOrderIndices, 0L))
            }
            helper.prepare()
            true
        } catch (_: Throwable) {
            releaseHelper()
            false
        }
    }

    private fun releaseHelper() {
        helperReady = false
        val helper = helperPlayer ?: return
        helperPlayer = null
        safeStopAndRelease(helper)
    }

    private fun safeStopAndRelease(player: ExoPlayer) {
        if (player === primary) return
        try {
            player.removeListener(primaryListener)
            player.removeListener(helperListener)
            player.stop()
            player.release()
        } catch (_: Throwable) {
            // Safe cleanup fallback.
        }
    }
}
