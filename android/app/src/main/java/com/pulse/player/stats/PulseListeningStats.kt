package com.pulse.player.stats

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import java.time.LocalDate
import java.time.ZoneId
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

/**
 * Process singleton managing listening statistics tracking, serialized SQLite persistence,
 * and asynchronous reads/clears for UI consumers.
 */
object PulseListeningStats {
    private const val TAG = "PulseListeningStats"

    private val lock = Any()
    private val mainHandler = Handler(Looper.getMainLooper())
    private val ioExecutor: ExecutorService = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "pulse-listening-stats-io").apply { isDaemon = true }
    }

    private val tracker = ListeningStatsTracker(
        elapsedClock = { SystemClock.elapsedRealtime() },
        wallClock = { System.currentTimeMillis() },
        zoneIdProvider = { ZoneId.systemDefault() }
    )

    @Volatile
    private var database: ListeningStatsDatabase? = null

    private var attachedOwner: Any? = null
    private var attachedPlayer: Player? = null
    private var checkpointScheduled: Boolean = false

    private val checkpointRunnable = object : Runnable {
        override fun run() {
            val active = synchronized(lock) {
                checkpointScheduled = false
                if (attachedOwner == null || attachedPlayer == null) {
                    false
                } else {
                    val deltas = tracker.checkpoint()
                    enqueueWriteLocked(deltas)
                    tracker.isActive
                }
            }
            if (active) {
                scheduleCheckpointIfNeeded()
            }
        }
    }

    private val playerListener = object : Player.Listener {
        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            handleEvent { player ->
                tracker.onMediaItemTransition(
                    nextTrack = mediaItem.toSnapshot(),
                    isPlaying = player.isPlaying
                )
            }
        }

        override fun onMediaMetadataChanged(mediaMetadata: MediaMetadata) {
            handleEvent { player ->
                tracker.onMetadataChanged(
                    updatedTrack = player.currentMediaItem.toSnapshot(),
                    isPlaying = player.isPlaying
                )
            }
        }

        override fun onIsPlayingChanged(isPlaying: Boolean) {
            handleEvent { player ->
                tracker.syncState(
                    isPlaying = isPlaying,
                    track = player.currentMediaItem.toSnapshot()
                )
            }
        }

        override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
            handleEvent { player ->
                tracker.syncState(
                    isPlaying = player.isPlaying,
                    track = player.currentMediaItem.toSnapshot()
                )
            }
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            handleEvent { player ->
                tracker.syncState(
                    isPlaying = player.isPlaying,
                    track = player.currentMediaItem.toSnapshot()
                )
            }
        }

        override fun onPositionDiscontinuity(
            oldPosition: Player.PositionInfo,
            newPosition: Player.PositionInfo,
            reason: Int
        ) {
            handleEvent { player ->
                tracker.onPositionDiscontinuity(
                    isPlaying = player.isPlaying,
                    track = player.currentMediaItem.toSnapshot()
                )
            }
        }

        override fun onPlaybackParametersChanged(playbackParameters: PlaybackParameters) {
            handleEvent { player ->
                tracker.onPlaybackParametersChanged(
                    isPlaying = player.isPlaying,
                    track = player.currentMediaItem.toSnapshot()
                )
            }
        }
    }

    fun attach(context: Context, owner: Any, player: Player) {
        val db = ensureDatabase(context)
        val shouldSchedule = synchronized(lock) {
            database = db
            val previousPlayer = attachedPlayer
            if (previousPlayer != null && previousPlayer !== player) {
                previousPlayer.removeListener(playerListener)
                val flushed = tracker.detach()
                enqueueWriteLocked(flushed)
            }
            attachedOwner = owner
            attachedPlayer = player
            val flushed = tracker.syncState(
                isPlaying = player.isPlaying,
                track = player.currentMediaItem.toSnapshot()
            )
            enqueueWriteLocked(flushed)
            tracker.isActive
        }
        player.addListener(playerListener)
        if (shouldSchedule) {
            scheduleCheckpointIfNeeded()
        } else {
            cancelCheckpoint()
        }
    }

    fun detach(owner: Any, player: Player? = null) {
        val toRemoveListener: Player?
        synchronized(lock) {
            if (attachedOwner !== owner) return
            toRemoveListener = player ?: attachedPlayer
            attachedOwner = null
            attachedPlayer = null
            val flushed = tracker.detach()
            enqueueWriteLocked(flushed)
        }
        cancelCheckpoint()
        toRemoveListener?.removeListener(playerListener)
    }

    /**
     * Asynchronously loads fresh aggregated stats for [range], flushing any active
     * in-memory listening interval first so the read includes up-to-the-moment playback.
     */
    fun loadStatsAsync(
        context: Context,
        range: StatsRange,
        libraryMetaById: Map<String, TrackLibraryMeta> = emptyMap(),
        favoriteTrackIds: Set<String> = emptySet(),
        topLimit: Int = 50,
        todayProvider: () -> LocalDate = { LocalDate.now(ZoneId.systemDefault()) },
        onResult: (Result<ListeningStatsSummary>) -> Unit
    ) {
        val db = ensureDatabase(context)
        val today = todayProvider()
        val startDayKey = today.minusDays((range.days - 1).toLong()).toString()
        val endDayKey = today.toString()

        synchronized(lock) {
            // Checkpoint and enqueue write BEFORE the read on the same single-thread executor
            // so the active interval is included with zero double-counting.
            val flushed = tracker.checkpoint()
            enqueueWriteLocked(flushed)
            ioExecutor.execute {
                val result = runCatching {
                    val rows = db.queryRange(startDayKey, endDayKey)
                    ListeningStatsAggregator.aggregate(
                        records = rows,
                        range = range,
                        today = today,
                        libraryMetaById = libraryMetaById,
                        favoriteTrackIds = favoriteTrackIds,
                        topLimit = topLimit
                    )
                }
                mainHandler.post { onResult(result) }
            }
        }
    }

    /**
     * Clears only listening statistics. Resets the active playback baseline synchronously
     * and orders the SQLite wipe strictly after prior queued writes and before new ones.
     */
    fun clearStatsAsync(
        context: Context,
        onResult: (Result<Unit>) -> Unit = {}
    ) {
        val db = ensureDatabase(context)
        synchronized(lock) {
            tracker.resetBaseline()
            ioExecutor.execute {
                val result = runCatching { db.clearAll() }
                mainHandler.post { onResult(result) }
            }
        }
    }

    private fun handleEvent(update: (Player) -> List<DailyTrackStat>) {
        val shouldSchedule = synchronized(lock) {
            val player = attachedPlayer ?: return@synchronized false
            val flushed = update(player)
            enqueueWriteLocked(flushed)
            tracker.isActive
        }
        if (shouldSchedule) {
            scheduleCheckpointIfNeeded()
        } else {
            cancelCheckpoint()
        }
    }

    private fun enqueueWriteLocked(deltas: List<DailyTrackStat>) {
        if (deltas.isEmpty()) return
        val db = database ?: return
        ioExecutor.execute {
            try {
                db.addDeltas(deltas)
            } catch (error: Throwable) {
                Log.e(TAG, "Failed to persist listening stats deltas", error)
            }
        }
    }

    private fun scheduleCheckpointIfNeeded() {
        synchronized(lock) {
            if (checkpointScheduled || attachedOwner == null || !tracker.isActive) return
            checkpointScheduled = true
            mainHandler.postDelayed(checkpointRunnable, ListeningStatsTracker.CHECKPOINT_INTERVAL_MS)
        }
    }

    private fun cancelCheckpoint() {
        synchronized(lock) {
            checkpointScheduled = false
        }
        mainHandler.removeCallbacks(checkpointRunnable)
    }

    private fun ensureDatabase(context: Context): ListeningStatsDatabase {
        database?.let { return it }
        synchronized(lock) {
            database?.let { return it }
            return ListeningStatsDatabase(context.applicationContext).also {
                database = it
            }
        }
    }

    private fun MediaItem?.toSnapshot(): TrackSnapshot? {
        this ?: return null
        return TrackSnapshot.fromRaw(
            id = mediaId,
            title = mediaMetadata.title,
            artist = mediaMetadata.artist
        )
    }
}
